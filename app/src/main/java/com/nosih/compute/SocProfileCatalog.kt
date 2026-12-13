package com.nosih.compute

import android.content.Context
import org.json.JSONObject
import java.util.Locale

/**
 * Hardware-calibrated SoC inference profile parsed from `app/src/main/assets/nosih_soc_profiles.json`.
 *
 * Provides deterministic SoC alias resolution, per-chip thermal ceilings, memory bandwidth budgets,
 * and exact hybrid LFM2.5-8B-A1B KV-cache sizing across flagship and mid-range Android handsets.
 */
data class SocHardwareProfile(
    val socId: String,
    val marketingName: String,
    val memoryBandwidthGbps: Double,
    val npuTops: Double,
    val prefillBackend: String,
    val decodeBackend: String,
    val recommendedGpuLayers: Int,
    val bigCoreThreads: Int,
    val kvCacheQuant: KvCacheQuantType,
    val flashAttention: Boolean,
    val optimalContextTokens: Int,
    val maxSafeContextTokens: Int,
    val thermalThrottleC: Float,
    val thermalHardCutoffC: Float,
    val targetPrefillTps: Double,
    val targetDecodeTps: Double,
    val recommendedQuant: String,
    val fallbackModelId: String,
    val extraLlamaFlags: List<String>,
    val envVars: Map<String, String>,
)

/**
 * Exact hybrid KV-cache & active-weight parameters for the target flagship model (`LFM2.5-8B-A1B`),
 * loaded from `target_flagship_model` in `nosih_soc_profiles.json`.
 */
data class FlagshipModelSpec(
    val modelId: String = "lfm2.5-8b-a1b-q4_k_m",
    val totalLayers: Int = 24,
    val convLivLayers: Int = 18,
    val gqaAttentionLayers: Int = 6,
    val kvBytesPerTokenFp16: Int = 12_288,
    val kvBytesPerTokenQ8: Int = 6_528,
    val kvBytesPerTokenQ4: Int = 3_456,
    val activeWeightReadMbPerTokenQ4KM: Int = 1_085,
) {
    /**
     * Exact bytes-per-token for the 6 GQA attention layers under GGML block-32 quantization
     * (`12,288` FP16, `6,528` Q8_0, `3,456` Q4_0).
     */
    fun kvBytesPerToken(quant: KvCacheQuantType): Int = when (quant) {
        KvCacheQuantType.FP16 -> kvBytesPerTokenFp16
        KvCacheQuantType.Q8_0 -> kvBytesPerTokenQ8
        KvCacheQuantType.Q4_0 -> kvBytesPerTokenQ4
    }

    /**
     * Computes total KV-cache + LIV-convolution recurrent state RAM in MiB for [contextTokens].
     */
    fun estimateKvCacheRamMb(contextTokens: Int, quant: KvCacheQuantType): Long {
        val safeCtx = contextTokens.coerceAtLeast(512).toLong()
        val kvBytes = safeCtx * kvBytesPerToken(quant).toLong()
        val kvMb = (kvBytes + (1024L * 1024L - 1L)) / (1024L * 1024L)
        // 18 LIV-conv layers hold constant O(1) recurrent state (~4 MiB regardless of sequence length)
        return (kvMb + 4L).coerceAtLeast(8L)
    }
}

/**
 * Runtime loader and pure-JVM parser for `assets/nosih_soc_profiles.json`.
 *
 * Bridges the static SoC calibration JSON with [AdaptiveComputeOrchestrator] and
 * [NpuAcceleratorBackend] so thermal thresholds, decode throughput targets, and KV-cache math
 * stay single-sourced across Android runtime, JVM unit tests, and verification scripts.
 */
object SocProfileCatalog {
    const val ASSET_FILE_NAME = "nosih_soc_profiles.json"

    @Volatile
    private var cachedCatalog: LoadedCatalog? = null

    data class LoadedCatalog(
        val schemaVersion: String,
        val defaultFallbackProfileId: String,
        val flagshipModelSpec: FlagshipModelSpec,
        val aliases: Map<String, String>,
        val profiles: Map<String, SocHardwareProfile>,
    ) {
        /**
         * Resolves a raw `Build.SOC_MODEL` / `Build.HARDWARE` / `Build.MODEL` string to its
         * calibrated [SocHardwareProfile], falling back cleanly to [defaultFallbackProfileId].
         */
        fun resolve(socModel: String?): SocHardwareProfile? {
            if (!socModel.isNullOrBlank()) {
                val normalized = socModel.trim().uppercase(Locale.US)
                aliases[normalized]?.let { target ->
                    profiles[target]?.let { return it }
                }
                profiles[normalized]?.let { return it }
                // Substring alias match ordered by longest key first (avoids IQOO 16 matching IQOO 16S)
                val sortedAliases = aliases.entries.sortedByDescending { it.key.length }
                for ((alias, target) in sortedAliases) {
                    if (alias.length >= 4 && normalized.contains(alias)) {
                        if (alias == "IQOO 16" && normalized.contains("IQOO 16S")) continue
                        profiles[target]?.let { return it }
                    }
                }
            }
            return profiles[defaultFallbackProfileId]
        }
    }

    /**
     * Loads and caches `nosih_soc_profiles.json` from Android [Context.getAssets].
     * Safe to call repeatedly; returns `null` cleanly if running without Android assets.
     */
    fun loadFromAssets(context: Context): LoadedCatalog? {
        cachedCatalog?.let { return it }
        val json = runCatching {
            context.applicationContext.assets.open(ASSET_FILE_NAME).bufferedReader().use { it.readText() }
        }.getOrNull() ?: return null
        val parsed = runCatching { parseJson(json) }.getOrNull() ?: return null
        cachedCatalog = parsed
        return parsed
    }

    /** Returns the already-cached catalog if loaded, or `null` if not yet initialized. */
    fun currentOrNull(): LoadedCatalog? = cachedCatalog

    /** Installs a parsed catalog explicitly (useful in JVM unit tests or headless benchmarks). */
    fun installForTesting(catalog: LoadedCatalog?) {
        cachedCatalog = catalog
    }

    /**
     * Pure parser for `nosih_soc_profiles.json` content. Safe on Android runtime and JVM tests
     * with `org.json`.
     */
    fun parseJson(rawJson: String): LoadedCatalog {
        val root = JSONObject(rawJson)
        val schemaVersion = root.optString("schema_version", "1.0.0")
        val fallbackId = root.optString("default_fallback_profile", "GENERIC_8GB_ARM64")

        val modelObj = root.optJSONObject("target_flagship_model")
        val flagshipSpec = if (modelObj != null) {
            FlagshipModelSpec(
                modelId = modelObj.optString("id", "lfm2.5-8b-a1b-q4_k_m"),
                totalLayers = modelObj.optInt("total_layers", 24).coerceAtLeast(1),
                convLivLayers = modelObj.optInt("conv_liv_layers", 18).coerceAtLeast(0),
                gqaAttentionLayers = modelObj.optInt("gqa_attention_layers", 6).coerceAtLeast(1),
                kvBytesPerTokenFp16 = modelObj.optInt("kv_bytes_per_token_fp16", 12_288).coerceAtLeast(256),
                kvBytesPerTokenQ8 = modelObj.optInt("kv_bytes_per_token_q8_0", 6_528).coerceAtLeast(256),
                kvBytesPerTokenQ4 = modelObj.optInt("kv_bytes_per_token_q4_0", 3_456).coerceAtLeast(256),
                activeWeightReadMbPerTokenQ4KM = modelObj.optInt("active_weight_read_mb_per_token_q4_k_m", 1_085),
            )
        } else {
            FlagshipModelSpec()
        }

        val aliases = linkedMapOf<String, String>()
        root.optJSONObject("soc_aliases")?.let { aliasObj ->
            val keys = aliasObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = aliasObj.optString(key, "").trim()
                if (key.isNotBlank() && value.isNotBlank()) {
                    aliases[key.trim().uppercase(Locale.US)] = value.uppercase(Locale.US)
                }
            }
        }

        val profiles = linkedMapOf<String, SocHardwareProfile>()
        root.optJSONObject("profiles")?.let { profilesObj ->
            val keys = profilesObj.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val obj = profilesObj.optJSONObject(id) ?: continue
                val quantStr = obj.optString("kv_cache_quant", "q8_0").lowercase(Locale.US)
                val kvQuant = when (quantStr) {
                    "f16", "fp16" -> KvCacheQuantType.FP16
                    "q4_0", "q4" -> KvCacheQuantType.Q4_0
                    else -> KvCacheQuantType.Q8_0
                }
                val flags = buildList {
                    val arr = obj.optJSONArray("llama_cpp_extra_flags")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val item = arr.optString(i, "")
                            if (item.isNotBlank()) add(item)
                        }
                    }
                }
                val envMap = linkedMapOf<String, String>()
                obj.optJSONObject("env_vars")?.let { envObj ->
                    val envKeys = envObj.keys()
                    while (envKeys.hasNext()) {
                        val k = envKeys.next()
                        envMap[k] = envObj.optString(k, "")
                    }
                }
                val throttleC = obj.optDouble("thermal_throttle_c", 38.0).toFloat()
                val hardCutoffC = obj.optDouble("thermal_hard_cutoff_c", 42.0).toFloat()
                    .coerceAtLeast(throttleC + 1.0f)

                profiles[id.uppercase(Locale.US)] = SocHardwareProfile(
                    socId = obj.optString("soc_id", id).uppercase(Locale.US),
                    marketingName = obj.optString("marketing_name", id),
                    memoryBandwidthGbps = obj.optDouble("memory_bandwidth_gbps", 44.0),
                    npuTops = obj.optDouble("npu_tops", 0.0),
                    prefillBackend = obj.optString("prefill_backend", "CPU_KLEIDIAI_DOTPROD"),
                    decodeBackend = obj.optString("decode_backend", "CPU_KLEIDIAI_DOTPROD"),
                    recommendedGpuLayers = obj.optInt("recommended_gpu_layers", 0).coerceAtLeast(0),
                    bigCoreThreads = obj.optInt("big_core_threads", 4).coerceAtLeast(1),
                    kvCacheQuant = kvQuant,
                    flashAttention = obj.optBoolean("flash_attention", true),
                    optimalContextTokens = obj.optInt("optimal_context_tokens", 16_384).coerceAtLeast(1_024),
                    maxSafeContextTokens = obj.optInt("max_safe_context_tokens", 32_768).coerceAtLeast(1_024),
                    thermalThrottleC = throttleC,
                    thermalHardCutoffC = hardCutoffC,
                    targetPrefillTps = obj.optDouble("target_prefill_tps", 145.0),
                    targetDecodeTps = obj.optDouble("target_decode_tps", 16.5),
                    recommendedQuant = obj.optString("recommended_quant", "Q4_K_M"),
                    fallbackModelId = obj.optString("fallback_model_id", "qwen2.5-1.5b-instruct-q4_k_m"),
                    extraLlamaFlags = flags,
                    envVars = envMap,
                )
            }
        }

        return LoadedCatalog(
            schemaVersion = schemaVersion,
            defaultFallbackProfileId = fallbackId.uppercase(Locale.US),
            flagshipModelSpec = flagshipSpec,
            aliases = aliases,
            profiles = profiles,
        )
    }

    /** Resolves a profile from the cached catalog if initialized. */
    fun resolveCached(socModel: String?): SocHardwareProfile? = cachedCatalog?.resolve(socModel)
}
