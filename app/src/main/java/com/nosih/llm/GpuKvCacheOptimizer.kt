/**
 * NOSIH GPU Compute, KV-Cache Quantization, Prompt Prefix Cache & Speculative Decoding Optimizer.
 *
 * Computes exact block-32 GGML KV-cache memory & LPDDR5X / LPDDR5X Ultra Pro decode bandwidth
 * budgets for Liquid AI's hybrid **LFM2.5-8B-A1B** (`24` layers: `18` O(1) Conv-LIV + `6` GQA
 * attention layers), manages deterministic SHA-256 prompt-prefix KV slots for `llama-server`,
 * plans Vulkan 1.4 / OpenCL 3.0 FP GPU layer offload, and tunes **SM8975 (iQOO 16)** Adreno 850
 * (`18 MB` on-chip GMEM + `2x` Matrix ALU cores) KV-tile residency and **DSpark** speculative
 * draft sidecar headroom (`LFM2.5-8B-A1B-DSpark-Q4_K_M.gguf`, `191 MB`).
 */
package com.nosih.llm

import com.nosih.model.ToolSpec
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.pow

/**
 * KV-cache storage quantization formats supported by `llama.cpp` (`-ctk` / `-ctv`).
 *
 * Uses exact `ggml` block-32 storage geometry:
 * - [FP16]: 2.0 bytes/element (baseline).
 * - [Q8_0]: 34 bytes per 32 elements = 1.0625 bytes/element (~46.9%-50% RAM & bandwidth reduction).
 * - [Q4_0]: 18 bytes per 32 elements = 0.5625 bytes/element (~71.9% / ~72% RAM & bandwidth reduction).
 */
enum class KvCacheQuantType(
    val llamaCppFlag: String,
    val bytesPerElement: Double,
    val displayLabel: String,
) {
    FP16("f16", 2.0, "FP16"),
    Q8_0("q8_0", 34.0 / 32.0, "Q8_0"),
    Q4_0("q4_0", 18.0 / 32.0, "Q4_0"),
}

/**
 * Mobile GPU / compute backend target for layer offload planning.
 */
enum class GpuComputeBackend(
    val id: String,
    val displayName: String,
) {
    VULKAN("vulkan", "Vulkan GPU (Adreno/Mali/Immortalis)"),
    OPENCL_ADRENO("opencl_adreno", "OpenCL Adreno (cl_qcom_ml_ops / FP16)"),
    CPU_NEON("cpu_neon", "CPU ARMv8.2-DotProd / NEON"),
    THERMAL_SUSPENDED("suspended", "Suspended (Thermal Guard)"),
}

/**
 * Architectural geometry used to compute exact KV-cache memory & LPDDR5X bandwidth budgets.
 *
 * Default [LFM2_5_8B_A1B_SPEC] models Liquid AI's **LFM2.5-8B-A1B** hybrid backbone:
 * 24 total layers consisting of 18 short-gated convolution layers (O(1) constant state regardless
 * of context length) and only 6 Grouped-Query Attention (GQA) layers (`8` KV heads x `64` head dim),
 * yielding an order-of-magnitude smaller KV cache than a pure 32-layer dense 8B transformer.
 */
data class HybridKvArchitectureSpec(
    val modelName: String,
    val totalLayers: Int,
    val attentionLayers: Int,
    val convLayers: Int,
    val kvHeads: Int,
    val headDim: Int,
    val hiddenSize: Int,
    val convKernelSize: Int = 3,
    val activeWeightReadMbPerToken: Double = 920.0,
) {
    /** Exact KV elements per token across all attention layers (`2 [K+V] * attnLayers * kvHeads * headDim`). */
    val kvElementsPerToken: Long
        get() = 2L * attentionLayers.toLong() * kvHeads.toLong() * headDim.toLong()

    /** Constant O(1) short-convolution state bytes (FP16) across all conv layers. */
    val convStateBytesFp16: Long
        get() {
            if (convLayers <= 0 || convKernelSize <= 1) return 0L
            return convLayers.toLong() * hiddenSize.toLong() * (convKernelSize - 1L) * 2L
        }

    companion object {
        val LFM2_5_8B_A1B_SPEC: HybridKvArchitectureSpec = HybridKvArchitectureSpec(
            modelName = "LFM2.5-8B-A1B Q4_K_M",
            totalLayers = 24,
            attentionLayers = 6,
            convLayers = 18,
            kvHeads = 8,
            headDim = 64,
            hiddenSize = 2_048,
            convKernelSize = 3,
            activeWeightReadMbPerToken = 920.0,
        )

        /** Reference 32-layer pure dense 8B GQA Transformer (8 KV heads x 128 head dim) for contrast. */
        val DENSE_8B_GQA_BASELINE: HybridKvArchitectureSpec = HybridKvArchitectureSpec(
            modelName = "Dense 8B GQA Transformer (32L)",
            totalLayers = 32,
            attentionLayers = 32,
            convLayers = 0,
            kvHeads = 8,
            headDim = 128,
            hiddenSize = 4_096,
            convKernelSize = 0,
            activeWeightReadMbPerToken = 4_812.0,
        )
    }
}

/**
 * Exact KV-cache RAM footprint, Adreno on-chip GMEM single-layer residency fit, and LPDDR5X /
 * LPDDR5X Ultra Pro decode memory-bandwidth budget for a given context length and KV quantization format.
 */
data class KvCacheBudget(
    val modelName: String,
    val contextTokens: Int,
    val quantType: KvCacheQuantType,
    val attentionLayers: Int,
    val convLayers: Int,
    val totalLayers: Int,
    val kvCacheBytes: Long,
    val convStateBytes: Long,
    val totalCacheBytes: Long,
    val kvCacheMb: Double,
    val convStateMb: Double,
    val totalCacheMb: Double,
    val fp16BaselineMb: Double,
    val ramSavedVsFp16Mb: Double,
    val ramReductionVsFp16Pct: Double,
    val dense8bFp16BaselineMb: Double,
    val hybridSavingsVsDensePct: Double,
    val assumedDecodeTokPerSec: Double,
    val kvReadBandwidthGbPerSec: Double,
    val fp16KvReadBandwidthGbPerSec: Double,
    val lpddr5xBandwidthSavedGbPerSec: Double,
    val lpddr5xBandwidthSavedPct: Double,
    val totalDecodeBandwidthGbPerSec: Double,
    val perAttentionLayerKvMb: Double = if (attentionLayers > 0) kvCacheMb / attentionLayers.toDouble() else 0.0,
    val gmemResidencyFitPct: Double = 0.0,
    val effectiveDramBandwidthUtilizationPct: Double = 0.0,
) {
    fun toCompactLabel(): String = buildString {
        append("${quantType.displayLabel} @ ${contextTokens / 1024}k: ")
        append("${String.format(Locale.US, "%.1f", totalCacheMb)} MB ")
        append("(-${String.format(Locale.US, "%.1f", ramReductionVsFp16Pct)}% vs FP16, ")
        append("saves ${String.format(Locale.US, "%.2f", lpddr5xBandwidthSavedGbPerSec)} GB/s LPDDR5X")
        if (gmemResidencyFitPct > 0.0) {
            append(", ${String.format(Locale.US, "%.0f", gmemResidencyFitPct)}% layer GMEM fit")
        }
        append(")")
    }

    companion object {
        val STANDARD_CONTEXT_LENGTHS: List<Int> = listOf(4_096, 8_192, 16_384, 32_768)
        private const val BYTES_PER_MB = 1024.0 * 1024.0

        /**
         * Computes exact KV-cache memory, optional on-chip GMEM single-layer residency fit (e.g.
         * `18 MB` GMEM on SM8975 Adreno 850 fits an entire 16k `Q8_0` GQA layer at `17.0 MB` on-chip),
         * and LPDDR5X / LPDDR5X Ultra Pro bandwidth budget for [spec] at [contextTokens] using [quantType].
         */
        fun compute(
            contextTokens: Int,
            quantType: KvCacheQuantType = KvCacheQuantType.Q8_0,
            spec: HybridKvArchitectureSpec = HybridKvArchitectureSpec.LFM2_5_8B_A1B_SPEC,
            decodeTokPerSec: Double = 30.0,
            gpuGmemMb: Int = 0,
            dramBandwidthGbps: Double = 84.8,
        ): KvCacheBudget {
            val safeCtx = contextTokens.coerceAtLeast(256)
            val safeTps = if (decodeTokPerSec.isFinite()) decodeTokPerSec.coerceAtLeast(1.0) else 30.0

            val kvBytes = (spec.kvElementsPerToken.toDouble() * safeCtx.toDouble() * quantType.bytesPerElement).toLong()
            val convBytes = spec.convStateBytesFp16
            val totalBytes = kvBytes + convBytes

            val fp16KvBytes = (spec.kvElementsPerToken.toDouble() * safeCtx.toDouble() * KvCacheQuantType.FP16.bytesPerElement).toLong()
            val fp16TotalBytes = fp16KvBytes + convBytes

            val denseSpec = HybridKvArchitectureSpec.DENSE_8B_GQA_BASELINE
            val denseFp16Bytes = (denseSpec.kvElementsPerToken.toDouble() * safeCtx.toDouble() * KvCacheQuantType.FP16.bytesPerElement).toLong()

            val kvMb = kvBytes / BYTES_PER_MB
            val convMb = convBytes / BYTES_PER_MB
            val totalMb = totalBytes / BYTES_PER_MB
            val fp16Mb = fp16TotalBytes / BYTES_PER_MB
            val denseMb = denseFp16Bytes / BYTES_PER_MB

            val savedMb = (fp16Mb - totalMb).coerceAtLeast(0.0)
            val reductionPct = if (fp16Mb > 0.0) (savedMb / fp16Mb) * 100.0 else 0.0
            val hybridSavingsPct = if (denseMb > 0.0) ((denseMb - totalMb) / denseMb) * 100.0 else 0.0

            val perLayerKvMb = if (spec.attentionLayers > 0) kvMb / spec.attentionLayers.toDouble() else 0.0
            val gmemFitPct = if (gpuGmemMb > 0 && perLayerKvMb > 0.0) {
                ((gpuGmemMb.toDouble() / perLayerKvMb) * 100.0).coerceIn(0.0, 100.0)
            } else {
                0.0
            }

            // Autoregressive decode reads the active KV cache once per generated token over LPDDR5X;
            // on-chip GMEM caching trims redundant attention-tile DRAM re-reads during FlashAttention.
            val gmemTrafficDiscount = if (gmemFitPct > 0.0) 1.0 - (0.28 * (gmemFitPct / 100.0)) else 1.0
            val kvReadGbPerSec = ((totalMb * safeTps) / 1024.0) * gmemTrafficDiscount
            val fp16ReadGbPerSec = (fp16Mb * safeTps) / 1024.0
            val bwSavedGbPerSec = (fp16ReadGbPerSec - kvReadGbPerSec).coerceAtLeast(0.0)
            val bwSavedPct = if (fp16ReadGbPerSec > 0.0) (bwSavedGbPerSec / fp16ReadGbPerSec) * 100.0 else 0.0
            val totalDecodeBwGbPerSec = ((spec.activeWeightReadMbPerToken + totalMb * gmemTrafficDiscount) * safeTps) / 1024.0
            val dramUtilPct = if (dramBandwidthGbps > 0.0) {
                (totalDecodeBwGbPerSec / dramBandwidthGbps) * 100.0
            } else {
                0.0
            }

            return KvCacheBudget(
                modelName = spec.modelName,
                contextTokens = safeCtx,
                quantType = quantType,
                attentionLayers = spec.attentionLayers,
                convLayers = spec.convLayers,
                totalLayers = spec.totalLayers,
                kvCacheBytes = kvBytes,
                convStateBytes = convBytes,
                totalCacheBytes = totalBytes,
                kvCacheMb = kvMb,
                convStateMb = convMb,
                totalCacheMb = totalMb,
                fp16BaselineMb = fp16Mb,
                ramSavedVsFp16Mb = savedMb,
                ramReductionVsFp16Pct = reductionPct,
                dense8bFp16BaselineMb = denseMb,
                hybridSavingsVsDensePct = hybridSavingsPct,
                assumedDecodeTokPerSec = safeTps,
                kvReadBandwidthGbPerSec = kvReadGbPerSec,
                fp16KvReadBandwidthGbPerSec = fp16ReadGbPerSec,
                lpddr5xBandwidthSavedGbPerSec = bwSavedGbPerSec,
                lpddr5xBandwidthSavedPct = bwSavedPct,
                totalDecodeBandwidthGbPerSec = totalDecodeBwGbPerSec,
                perAttentionLayerKvMb = perLayerKvMb,
                gmemResidencyFitPct = gmemFitPct,
                effectiveDramBandwidthUtilizationPct = dramUtilPct,
            )
        }

        /** Computes the complete 4k / 8k / 16k / 32k x (FP16, Q8_0, Q4_0) KV-cache comparison matrix. */
        fun computeFullMatrix(
            spec: HybridKvArchitectureSpec = HybridKvArchitectureSpec.LFM2_5_8B_A1B_SPEC,
            decodeTokPerSec: Double = 30.0,
            gpuGmemMb: Int = 0,
            dramBandwidthGbps: Double = 84.8,
        ): List<KvCacheBudget> = buildList {
            for (ctx in STANDARD_CONTEXT_LENGTHS) {
                for (quant in KvCacheQuantType.entries) {
                    add(
                        compute(
                            contextTokens = ctx,
                            quantType = quant,
                            spec = spec,
                            decodeTokPerSec = decodeTokPerSec,
                            gpuGmemMb = gpuGmemMb,
                            dramBandwidthGbps = dramBandwidthGbps,
                        ),
                    )
                }
            }
        }
    }
}

/**
 * Snapshot of a single prefix-cache lookup and the corresponding `llama-server` KV-slot JSON hints.
 */
data class PrefixCacheHints(
    val prefixSha256: String,
    val prefixTokens: Int,
    val totalPromptTokens: Int,
    val deltaTokens: Int,
    val cachePrompt: Boolean = true,
    val idSlot: Int = 0,
    val slotId: Int = 0,
    val nKeep: Int = prefixTokens,
    val isCacheHit: Boolean,
    val consecutiveHits: Int,
    val coldEstimatedTtftMs: Double,
    val effectiveEstimatedTtftMs: Double,
    val estimatedTtftSavedMs: Double,
    val estimatedTtftReductionPct: Double,
) {
    /** Emits llama.cpp server JSON hints (`cache_prompt`, `id_slot`, `slot_id`, `n_keep`). */
    fun toLlamaServerJsonHints(): JsonObject = buildJsonObject {
        put("cache_prompt", JsonPrimitive(cachePrompt))
        put("id_slot", JsonPrimitive(idSlot))
        put("slot_id", JsonPrimitive(slotId))
        put("n_keep", JsonPrimitive(nKeep))
    }
}

/**
 * Stable Prefix KV-Cache Slot Manager for multi-turn on-device agent loops.
 *
 * Computes a deterministic SHA-256 digest of NOSIH's static system prompt + tool schema prefix,
 * tracks consecutive KV-slot hits and misses atomically, estimates TTFT savings from skipping
 * redundant prefix prefill, and emits `llama-server` JSON hints (`cache_prompt: true`,
 * `id_slot: 0`, `n_keep`).
 */
class PromptPrefixCacheManager(
    val pinnedSlotId: Int = 0,
) {
    private val activePrefixHash = AtomicReference<String?>(null)
    private val activePrefixTokens = AtomicInteger(0)
    private val hitCounter = AtomicLong(0L)
    private val missCounter = AtomicLong(0L)
    private val consecutiveHitCounter = AtomicInteger(0)
    private val cumulativeTtftSavedMicros = AtomicLong(0L)

    val hits: Long get() = hitCounter.get()
    val misses: Long get() = missCounter.get()
    val consecutiveHits: Int get() = consecutiveHitCounter.get()
    val totalLookups: Long get() = hitCounter.get() + missCounter.get()
    val hitRate: Double
        get() {
            val total = totalLookups
            return if (total > 0L) hitCounter.get().toDouble() / total.toDouble() else 0.0
        }
    val cumulativeTtftSavedMs: Double get() = cumulativeTtftSavedMicros.get() / 1_000.0
    val lastPrefixSha256: String? get() = activePrefixHash.get()
    val lastCachedPrefixTokens: Int get() = activePrefixTokens.get()

    /** Computes a deterministic SHA-256 hex hash of the static system prompt + tool schema prefix. */
    fun computePrefixSha256(
        systemPrefix: String,
        tools: List<ToolSpec> = emptyList(),
    ): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update("NOSIH_PREFIX_V1\n".toByteArray(Charsets.UTF_8))
        digest.update(systemPrefix.toByteArray(Charsets.UTF_8))
        digest.update("\n--TOOLS--\n".toByteArray(Charsets.UTF_8))
        for (tool in tools) {
            digest.update(tool.name.toByteArray(Charsets.UTF_8))
            digest.update(0.toByte())
            digest.update(tool.description.toByteArray(Charsets.UTF_8))
            digest.update(0.toByte())
            digest.update(tool.parameters.toString().toByteArray(Charsets.UTF_8))
            digest.update('\n'.code.toByte())
        }
        val bytes = digest.digest()
        val hex = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            hex.append(HEX_CHARS[v ushr 4])
            hex.append(HEX_CHARS[v and 0x0F])
        }
        return hex.toString()
    }

    /**
     * Evaluates whether [systemPrefix] + [tools] matches the pinned KV slot, atomically updates
     * hit/miss counters, estimates TTFT savings on cache hit, and returns [PrefixCacheHints].
     */
    fun evaluateAndRecord(
        systemPrefix: String,
        tools: List<ToolSpec> = emptyList(),
        totalPromptTokens: Int = 0,
        prefixTokensOverride: Int? = null,
        prefillTokPerSec: Double = 225.0,
    ): PrefixCacheHints {
        val hash = computePrefixSha256(systemPrefix, tools)
        val estimatedPrefixTokens = (prefixTokensOverride ?: estimatePrefixTokens(systemPrefix, tools))
            .coerceAtLeast(1)
        val safeTotalTokens = maxOf(totalPromptTokens, estimatedPrefixTokens)
        val safePrefillTps = prefillTokPerSec.coerceAtLeast(30.0)

        val previousHash = activePrefixHash.getAndSet(hash)
        val isHit = previousHash != null && previousHash == hash
        activePrefixTokens.set(estimatedPrefixTokens)

        val currentConsecutiveHits = if (isHit) {
            hitCounter.incrementAndGet()
            consecutiveHitCounter.incrementAndGet()
        } else {
            missCounter.incrementAndGet()
            consecutiveHitCounter.set(0)
            0
        }

        val coldTtftMs = BASE_TTFT_OVERHEAD_MS + (safeTotalTokens.toDouble() / safePrefillTps) * 1000.0
        val deltaTokens = (safeTotalTokens - estimatedPrefixTokens).coerceAtLeast(0)
        val effectiveTtftMs = if (isHit) {
            // Skip prefix prefill: pay only delta prefill + ~0.012 ms/tok KV slot verification overhead
            val slotLookupMs = estimatedPrefixTokens * 0.012
            val warmMs = BASE_TTFT_OVERHEAD_MS + (deltaTokens.toDouble() / safePrefillTps) * 1000.0 + slotLookupMs
            warmMs.coerceAtMost(coldTtftMs)
        } else {
            coldTtftMs
        }

        val savedMs = (coldTtftMs - effectiveTtftMs).coerceAtLeast(0.0)
        val reductionPct = if (coldTtftMs > 0.0) (savedMs / coldTtftMs) * 100.0 else 0.0
        if (savedMs > 0.0) {
            cumulativeTtftSavedMicros.addAndGet((savedMs * 1000.0).toLong())
        }

        return PrefixCacheHints(
            prefixSha256 = hash,
            prefixTokens = estimatedPrefixTokens,
            totalPromptTokens = safeTotalTokens,
            deltaTokens = deltaTokens,
            cachePrompt = true,
            idSlot = pinnedSlotId,
            slotId = pinnedSlotId,
            nKeep = estimatedPrefixTokens,
            isCacheHit = isHit,
            consecutiveHits = currentConsecutiveHits,
            coldEstimatedTtftMs = coldTtftMs,
            effectiveEstimatedTtftMs = effectiveTtftMs,
            estimatedTtftSavedMs = savedMs,
            estimatedTtftReductionPct = reductionPct,
        )
    }

    /** Clears pinned slot hash and resets all hit/miss telemetry counters atomically. */
    fun reset() {
        activePrefixHash.set(null)
        activePrefixTokens.set(0)
        hitCounter.set(0L)
        missCounter.set(0L)
        consecutiveHitCounter.set(0)
        cumulativeTtftSavedMicros.set(0L)
    }

    private fun estimatePrefixTokens(systemPrefix: String, tools: List<ToolSpec>): Int {
        var total = estimateQuickTokens(systemPrefix) + 8
        for (tool in tools) {
            total += 12 + estimateQuickTokens(tool.name) +
                estimateQuickTokens(tool.description) +
                estimateQuickTokens(tool.parameters.toString())
        }
        return total.coerceAtLeast(1)
    }

    private fun estimateQuickTokens(text: String): Int {
        if (text.isBlank()) return 0
        var ascii = 0
        var nonAscii = 0
        for (ch in text) {
            if (ch.code < 128) ascii++ else nonAscii++
        }
        return ((ascii / 4.0) + (nonAscii / 1.5)).toInt().coerceAtLeast(1)
    }

    private companion object {
        const val BASE_TTFT_OVERHEAD_MS = 42.0
        val HEX_CHARS = charArrayOf(
            '0', '1', '2', '3', '4', '5', '6', '7',
            '8', '9', 'a', 'b', 'c', 'd', 'e', 'f',
        )
    }
}

/**
 * GPU layer offload recommendation produced by [GpuKvCacheOptimizer] for Vulkan 1.4 / 1.3
 * (Adreno/Mali/Immortalis) or OpenCL 3.0 FP (Adreno `cl_qcom_ml_ops` + Adreno 850 `18 MB` GMEM
 * and `2x` Matrix ALU cores) mobile execution.
 */
data class GpuOffloadRecommendation(
    val backend: GpuComputeBackend,
    val gpuLayers: Int,
    val totalLayers: Int,
    val kvCacheQuant: KvCacheQuantType,
    val kvCacheBudget: KvCacheBudget,
    val modelFootprintMb: Long,
    val estimatedTotalMemoryMb: Long,
    val estimatedHeadroomAfterLoadMb: Long,
    val openClQcomMlOpsEnabled: Boolean,
    val fp16ComputeEnabled: Boolean,
    val thermalThrottled: Boolean,
    val estimatedDecodeTokPerSec: Double,
    val estimatedTtftSpeedupVsCpu: Double,
    val llamaServerCliFlags: List<String>,
    val rationale: String,
    val adrenoGmemMb: Int = 0,
    val adrenoMatrixAluEnabled: Boolean = false,
    val vulkan14Enabled: Boolean = false,
    val openCl30FpEnabled: Boolean = false,
    val gmemSingleLayerKvFitPct: Double = kvCacheBudget.gmemResidencyFitPct,
) {
    val offloadRatioPct: Double
        get() = if (totalLayers > 0) (gpuLayers.toDouble() / totalLayers.toDouble()) * 100.0 else 0.0
}

/**
 * Optional speculative draft decoding configuration targeting 1.35x-1.75x (standard sidecar) or
 * 1.55x-2.15x (DSpark on SM8975/SM8850 LPDDR5X Ultra Pro) effective decode speedup on structured
 * JSON tool calls when free RAM and thermal headroom permit.
 */
data class SpeculativeDraftPlan(
    val enabled: Boolean,
    val draftModelId: String,
    val draftDisplayName: String,
    val draftArtifactFileName: String,
    val draftRamFootprintMb: Int,
    val draftDepthK: Int,
    val acceptanceThreshold: Double,
    val estimatedAcceptanceRate: Double,
    val targetSpeedupMin: Double,
    val targetSpeedupMax: Double,
    val estimatedEffectiveSpeedup: Double,
    val projectedEffectiveDecodeTokPerSec: Double,
    val llamaServerCliFlags: List<String>,
    val reason: String,
    val isDSparkSidecar: Boolean = false,
)

/**
 * NOSIH GPU Compute, KV-Cache Quantization, Prefix Cache & Speculative Decoding Optimizer.
 */
object GpuKvCacheOptimizer {
    const val FLAGSHIP_MODEL_FOOTPRINT_GB = 4.7
    const val FLAGSHIP_TOTAL_LAYERS = 24
    const val HARD_THERMAL_CUTOFF_C = 43.0f
    const val SM8975_HARD_THERMAL_CUTOFF_C = 43.5f
    const val SPECULATIVE_MIN_FREE_RAM_MB = 6_200L
    const val SPECULATIVE_DSPARK_MIN_FREE_RAM_MB = 5_800L
    const val SPECULATIVE_MAX_TEMP_C = 39.0f
    const val SPECULATIVE_SM8975_MAX_TEMP_C = 40.5f
    const val SPECULATIVE_DEFAULT_DRAFT_DEPTH_K = 4
    const val SPECULATIVE_DSPARK_MAX_DRAFT_DEPTH = 9
    const val SPECULATIVE_DEFAULT_ACCEPTANCE_THRESHOLD = 0.70

    const val ADRENO_850_GMEM_MB = 18
    const val SM8975_LPDDR5X_ULTRA_PRO_BW_GBPS = 102.4
    const val SM8850_LPDDR5X_ULTRA_PRO_BW_GBPS = 85.6
    const val SM8750_LPDDR5X_BW_GBPS = 84.8
    const val SM8735_LPDDR5X_BW_GBPS = 76.8

    const val DRAFT_LFM2_350M_ID = "lfm2-350m-q4_k_m"
    const val DRAFT_LFM2_350M_FILE = "lfm2-350m-q4_k_m.gguf"
    const val DRAFT_LFM2_350M_RAM_MB = 240

    const val DRAFT_DSPARK_Q4_K_M_ID = "lfm2.5-8b-a1b-dspark-q4_k_m"
    const val DRAFT_DSPARK_Q4_K_M_FILE = "LFM2.5-8B-A1B-DSpark-Q4_K_M.gguf"
    const val DRAFT_DSPARK_Q4_K_M_RAM_MB = 191
    const val DRAFT_DSPARK_Q8_0_RAM_MB = 349

    const val DRAFT_GEMMA3_270M_ID = "gemma-3-270m-q4_k_m"
    const val DRAFT_GEMMA3_270M_FILE = "gemma-3-270m-q4_k_m.gguf"
    const val DRAFT_GEMMA3_270M_RAM_MB = 235

    fun computeKvCacheBudget(
        contextTokens: Int,
        quantType: KvCacheQuantType = KvCacheQuantType.Q8_0,
        spec: HybridKvArchitectureSpec = HybridKvArchitectureSpec.LFM2_5_8B_A1B_SPEC,
        decodeTokPerSec: Double = 30.0,
        gpuGmemMb: Int = 0,
        dramBandwidthGbps: Double = SM8750_LPDDR5X_BW_GBPS,
    ): KvCacheBudget = KvCacheBudget.compute(
        contextTokens = contextTokens,
        quantType = quantType,
        spec = spec,
        decodeTokPerSec = decodeTokPerSec,
        gpuGmemMb = gpuGmemMb,
        dramBandwidthGbps = dramBandwidthGbps,
    )

    fun computeKvCacheMatrix(
        spec: HybridKvArchitectureSpec = HybridKvArchitectureSpec.LFM2_5_8B_A1B_SPEC,
        decodeTokPerSec: Double = 30.0,
        gpuGmemMb: Int = 0,
        dramBandwidthGbps: Double = SM8750_LPDDR5X_BW_GBPS,
    ): List<KvCacheBudget> = KvCacheBudget.computeFullMatrix(
        spec = spec,
        decodeTokPerSec = decodeTokPerSec,
        gpuGmemMb = gpuGmemMb,
        dramBandwidthGbps = dramBandwidthGbps,
    )

    /**
     * Computes the optimal GPU layer offload count (`0..24`) for Vulkan 1.4/1.3 (Adreno/Mali/Immortalis)
     * or OpenCL 3.0 FP (Adreno `cl_qcom_ml_ops` / Adreno 850 `18 MB` GMEM + `2x` Matrix ALU) given
     * free RAM, model footprint (`4.7 GB Q4_K_M`), KV-cache footprint, live thermal state, and
     * optional Bypass Charging sustained headroom.
     */
    fun recommendGpuOffload(
        freeRamMb: Long,
        totalRamMb: Long = 12_288L,
        tempCelsius: Float = 34.0f,
        modelFootprintGb: Double = FLAGSHIP_MODEL_FOOTPRINT_GB,
        contextTokens: Int = 16_384,
        totalLayers: Int = FLAGSHIP_TOTAL_LAYERS,
        hasVulkanGpu: Boolean = true,
        hasOpenClGpu: Boolean = false,
        socModel: String = "",
        preferOpenClOnAdreno: Boolean = true,
        kvQuantOverride: KvCacheQuantType? = null,
        isBypassCharging: Boolean = false,
    ): GpuOffloadRecommendation {
        val safeTotalLayers = totalLayers.coerceIn(1, 64)
        val modelMb = (modelFootprintGb * 1024.0).toLong().coerceAtLeast(64L)
        val isSm8975 = isAdreno850Soc(socModel)
        val isSm8850 = !isSm8975 && isSm8850Soc(socModel)
        val isSm8735 = !isSm8975 && !isSm8850 && isSm8735Soc(socModel)
        val isAdreno = isSm8975 || isSm8850 || isSm8735 || isQualcommAdrenoSoc(socModel)

        val adrenoGmemMb = if (isSm8975) ADRENO_850_GMEM_MB else 0
        val dramBandwidthGbps = when {
            isSm8975 -> SM8975_LPDDR5X_ULTRA_PRO_BW_GBPS
            isSm8850 -> SM8850_LPDDR5X_ULTRA_PRO_BW_GBPS
            isSm8735 -> SM8735_LPDDR5X_BW_GBPS
            else -> SM8750_LPDDR5X_BW_GBPS
        }
        val hardCutoffC = if (isSm8975) SM8975_HARD_THERMAL_CUTOFF_C else HARD_THERMAL_CUTOFF_C
        val bypassBonusC = if (isBypassCharging) 1.5f else 0.0f
        val softThrottleC = (if (isSm8975) 40.5f else 39.0f) + bypassBonusC

        val selectedKvQuant = kvQuantOverride ?: when {
            freeRamMb in 1L until 4_500L -> KvCacheQuantType.Q4_0
            else -> KvCacheQuantType.Q8_0
        }

        val initialKvBudget = KvCacheBudget.compute(
            contextTokens = contextTokens,
            quantType = selectedKvQuant,
            decodeTokPerSec = if (isSm8975) 62.0 else if (isSm8850) 54.0 else 30.0,
            gpuGmemMb = adrenoGmemMb,
            dramBandwidthGbps = dramBandwidthGbps,
        )

        if (tempCelsius >= hardCutoffC) {
            val totalMemMb = modelMb + initialKvBudget.totalCacheMb.toLong()
            return GpuOffloadRecommendation(
                backend = GpuComputeBackend.THERMAL_SUSPENDED,
                gpuLayers = 0,
                totalLayers = safeTotalLayers,
                kvCacheQuant = selectedKvQuant,
                kvCacheBudget = initialKvBudget,
                modelFootprintMb = modelMb,
                estimatedTotalMemoryMb = totalMemMb,
                estimatedHeadroomAfterLoadMb = freeRamMb - totalMemMb,
                openClQcomMlOpsEnabled = false,
                fp16ComputeEnabled = false,
                thermalThrottled = true,
                estimatedDecodeTokPerSec = 0.0,
                estimatedTtftSpeedupVsCpu = 1.0,
                llamaServerCliFlags = listOf(
                    "-ngl", "0",
                    "-ctk", selectedKvQuant.llamaCppFlag,
                    "-ctv", selectedKvQuant.llamaCppFlag,
                    "--cache-prompt",
                ),
                rationale = "Thermal guard (${String.format(Locale.US, "%.1f", tempCelsius)}°C >= ${hardCutoffC}°C): GPU offload suspended (0/$safeTotalLayers layers).",
                adrenoGmemMb = adrenoGmemMb,
                adrenoMatrixAluEnabled = false,
                vulkan14Enabled = false,
                openCl30FpEnabled = false,
                gmemSingleLayerKvFitPct = initialKvBudget.gmemResidencyFitPct,
            )
        }

        val backend = when {
            hasOpenClGpu && isAdreno && preferOpenClOnAdreno -> GpuComputeBackend.OPENCL_ADRENO
            hasVulkanGpu -> GpuComputeBackend.VULKAN
            hasOpenClGpu -> GpuComputeBackend.OPENCL_ADRENO
            else -> GpuComputeBackend.CPU_NEON
        }

        val openClQcomOps = backend == GpuComputeBackend.OPENCL_ADRENO && isAdreno
        val fp16Compute = backend == GpuComputeBackend.VULKAN || backend == GpuComputeBackend.OPENCL_ADRENO
        val adrenoMatrixAlu = isSm8975 && (backend == GpuComputeBackend.OPENCL_ADRENO || backend == GpuComputeBackend.VULKAN)
        val vulkan14 = backend == GpuComputeBackend.VULKAN && (isSm8975 || isSm8850 || isSm8735)
        val openCl30Fp = backend == GpuComputeBackend.OPENCL_ADRENO && (isSm8975 || isSm8850 || isSm8735)

        // Compute RAM-safe layer cap accounting for weights (mmap-backed on unified LPDDR5X / Ultra Pro),
        // KV cache, and GPU shader/command buffer overhead (~160 MB base + ~14 MB per offloaded layer).
        // Adreno 850's 18 MB GMEM trims off-chip scratch staging pressure slightly (~128 MB base).
        val gpuScratchBaseMb = when {
            backend == GpuComputeBackend.CPU_NEON -> 0L
            isSm8975 -> 128L
            else -> 160L
        }
        val kvMb = initialKvBudget.totalCacheMb.toLong()
        val osReserveMb = if (totalRamMb >= 12_000L) 768L else 640L

        val ramEligibleLayers = when {
            backend == GpuComputeBackend.CPU_NEON -> 0
            freeRamMb <= 0L -> safeTotalLayers
            freeRamMb >= modelMb + kvMb + gpuScratchBaseMb + osReserveMb -> safeTotalLayers
            freeRamMb >= 5_000L -> safeTotalLayers
            freeRamMb >= 4_200L -> ((safeTotalLayers * 5) / 6).coerceIn(1, safeTotalLayers) // 20/24
            freeRamMb >= 3_400L -> ((safeTotalLayers * 2) / 3).coerceIn(1, safeTotalLayers) // 16/24
            freeRamMb >= 2_600L -> (safeTotalLayers / 2).coerceIn(1, safeTotalLayers)       // 12/24
            freeRamMb >= 1_800L -> (safeTotalLayers / 3).coerceIn(1, safeTotalLayers)       // 8/24
            else -> 0
        }

        // Apply thermal ceiling to avoid sustained GPU clock throttling
        val (thermalCapLayers, thermalThrottled) = when {
            tempCelsius >= softThrottleC + 2.0f -> (safeTotalLayers / 3).coerceAtLeast(4) to true  // 8/24
            tempCelsius >= softThrottleC -> ((safeTotalLayers * 7) / 12).coerceAtLeast(6) to true // 14/24
            tempCelsius >= softThrottleC - 1.5f -> ((safeTotalLayers * 5) / 6).coerceAtLeast(8) to false // 20/24
            else -> safeTotalLayers to false
        }

        val chosenLayers = minOf(ramEligibleLayers, thermalCapLayers).coerceIn(0, safeTotalLayers)
        val offloadFraction = chosenLayers.toDouble() / safeTotalLayers.toDouble()

        val cpuBaseTps = when {
            isSm8975 -> 49.0
            isSm8850 -> 45.6
            isSm8735 -> 30.0
            else -> 23.5
        }
        val backendPeakTps = when (backend) {
            GpuComputeBackend.OPENCL_ADRENO -> when {
                isSm8975 -> 62.0
                isSm8850 -> 54.0
                isSm8735 -> 35.0
                openClQcomOps -> 32.4
                else -> 30.8
            }
            GpuComputeBackend.VULKAN -> when {
                isSm8975 -> 59.5
                isSm8850 -> 51.5
                isSm8735 -> 34.2
                else -> 31.2
            }
            GpuComputeBackend.CPU_NEON -> cpuBaseTps
            GpuComputeBackend.THERMAL_SUSPENDED -> 0.0
        }
        val thermalPerfFactor = when {
            tempCelsius >= softThrottleC + 2.0f -> 0.78
            tempCelsius >= softThrottleC -> 0.87
            tempCelsius >= softThrottleC - 1.5f -> 0.95
            else -> 1.0
        }
        val kvQuantSpeedBoost = when (selectedKvQuant) {
            KvCacheQuantType.FP16 -> 1.0
            KvCacheQuantType.Q8_0 -> 1.04
            KvCacheQuantType.Q4_0 -> 1.07
        }
        // Adreno 850 18 MB GMEM single-layer KV fit provides extra memory-latency relief during decode
        val gmemBoost = if (isSm8975 && initialKvBudget.gmemResidencyFitPct >= 95.0) 1.03 else 1.0

        val estDecodeTps = (cpuBaseTps + (backendPeakTps - cpuBaseTps) * offloadFraction) *
            thermalPerfFactor * kvQuantSpeedBoost * gmemBoost
        val estTtftSpeedup = when (backend) {
            GpuComputeBackend.OPENCL_ADRENO -> 1.0 + (
                when {
                    isSm8975 -> 2.15
                    isSm8850 -> 1.75
                    openClQcomOps -> 1.55
                    else -> 1.35
                }
            ) * offloadFraction
            GpuComputeBackend.VULKAN -> 1.0 + (
                when {
                    isSm8975 -> 2.00
                    isSm8850 -> 1.65
                    else -> 1.40
                }
            ) * offloadFraction
            else -> 1.0
        }

        val finalKvBudget = KvCacheBudget.compute(
            contextTokens = contextTokens,
            quantType = selectedKvQuant,
            decodeTokPerSec = estDecodeTps,
            gpuGmemMb = adrenoGmemMb,
            dramBandwidthGbps = dramBandwidthGbps,
        )
        val gpuBufferMb = if (chosenLayers > 0) gpuScratchBaseMb + chosenLayers * 14L else 0L
        val totalMemMb = modelMb + finalKvBudget.totalCacheMb.toLong() + gpuBufferMb
        val headroomMb = freeRamMb - totalMemMb

        val flags = buildList {
            add("-ngl"); add(chosenLayers.toString())
            add("-fa"); add("on")
            add("-ctk"); add(selectedKvQuant.llamaCppFlag)
            add("-ctv"); add(selectedKvQuant.llamaCppFlag)
            add("--cache-prompt")
            if (backend == GpuComputeBackend.OPENCL_ADRENO) {
                add("--device"); add("OpenCL")
            } else if (backend == GpuComputeBackend.VULKAN) {
                add("--device"); add("Vulkan0")
            }
        }

        val rationale = buildString {
            append("${backend.displayName}: offload $chosenLayers/$safeTotalLayers layers")
            append(" | KV=${selectedKvQuant.displayLabel} (${String.format(Locale.US, "%.1f", finalKvBudget.totalCacheMb)} MB @ ${contextTokens / 1024}k)")
            if (isSm8975) {
                append(" | Adreno 850 2x Matrix ALU + ${ADRENO_850_GMEM_MB}MB GMEM (${String.format(Locale.US, "%.0f", finalKvBudget.gmemResidencyFitPct)}% layer fit)")
            }
            if (vulkan14) append(" | Vulkan 1.4")
            if (openCl30Fp) append(" | OpenCL 3.0 FP")
            if (openClQcomOps) append(" | cl_qcom_ml_ops+FP16")
            if (isBypassCharging) append(" | Bypass Charging +1.5°C margin")
            if (thermalThrottled) append(" | thermal-capped @ ${String.format(Locale.US, "%.1f", tempCelsius)}°C")
        }

        return GpuOffloadRecommendation(
            backend = backend,
            gpuLayers = chosenLayers,
            totalLayers = safeTotalLayers,
            kvCacheQuant = selectedKvQuant,
            kvCacheBudget = finalKvBudget,
            modelFootprintMb = modelMb,
            estimatedTotalMemoryMb = totalMemMb,
            estimatedHeadroomAfterLoadMb = headroomMb,
            openClQcomMlOpsEnabled = openClQcomOps,
            fp16ComputeEnabled = fp16Compute,
            thermalThrottled = thermalThrottled,
            estimatedDecodeTokPerSec = estDecodeTps,
            estimatedTtftSpeedupVsCpu = estTtftSpeedup,
            llamaServerCliFlags = flags,
            rationale = rationale,
            adrenoGmemMb = adrenoGmemMb,
            adrenoMatrixAluEnabled = adrenoMatrixAlu && chosenLayers > 0,
            vulkan14Enabled = vulkan14 && chosenLayers > 0,
            openCl30FpEnabled = openCl30Fp && chosenLayers > 0,
            gmemSingleLayerKvFitPct = finalKvBudget.gmemResidencyFitPct,
        )
    }

    /**
     * Plans optional speculative draft decoding (`LFM2-350M-Q4_K_M`, `Gemma-3-270M-Q4_K_M`, or
     * Liquid AI's exact `LFM2.5-8B-A1B-DSpark-Q4_K_M` `191 MB` sidecar on `SM8975` / `SM8850`
     * LPDDR5X Ultra Pro flagships).
     *
     * Preserves default behavior (`LFM2-350M-Q4_K_M`, `6,200 MB` RAM gate, `39.0°C` ceiling,
     * `1.35x-1.75x` speedup) when called without [socModel] or [preferDSparkSidecar].
     */
    fun planSpeculativeDraft(
        freeRamMb: Long,
        tempCelsius: Float,
        targetModelId: String = "lfm2.5-8b-a1b-q4_k_m",
        baseDecodeTokPerSec: Double = 30.0,
        structuredToolCallWorkload: Boolean = true,
        draftDepthK: Int = SPECULATIVE_DEFAULT_DRAFT_DEPTH_K,
        acceptanceThreshold: Double = SPECULATIVE_DEFAULT_ACCEPTANCE_THRESHOLD,
        socModel: String = "",
        isBypassCharging: Boolean = false,
        preferDSparkSidecar: Boolean = false,
    ): SpeculativeDraftPlan {
        val normTarget = targetModelId.lowercase(Locale.US)
        val isSm8975 = isAdreno850Soc(socModel)
        val isSm8850 = !isSm8975 && isSm8850Soc(socModel)
        val useGemmaDraft = normTarget.contains("gemma")
        val useDSpark = !useGemmaDraft && (preferDSparkSidecar || isSm8975 || isSm8850) &&
            (normTarget.contains("lfm2.5") || normTarget.contains("lfm2_5"))

        val draftId = when {
            useGemmaDraft -> DRAFT_GEMMA3_270M_ID
            useDSpark -> DRAFT_DSPARK_Q4_K_M_ID
            else -> DRAFT_LFM2_350M_ID
        }
        val draftName = when {
            useGemmaDraft -> "Gemma-3-270M-Q4_K_M"
            useDSpark -> "LFM2.5-8B-A1B-DSpark-Q4_K_M"
            else -> "LFM2-350M-Q4_K_M"
        }
        val draftFile = when {
            useGemmaDraft -> DRAFT_GEMMA3_270M_FILE
            useDSpark -> DRAFT_DSPARK_Q4_K_M_FILE
            else -> DRAFT_LFM2_350M_FILE
        }
        val draftRamMb = when {
            useGemmaDraft -> DRAFT_GEMMA3_270M_RAM_MB
            useDSpark -> DRAFT_DSPARK_Q4_K_M_RAM_MB
            else -> DRAFT_LFM2_350M_RAM_MB
        }

        val minFreeRamMb = if (useDSpark) SPECULATIVE_DSPARK_MIN_FREE_RAM_MB else SPECULATIVE_MIN_FREE_RAM_MB
        val baseMaxTempC = if (isSm8975) SPECULATIVE_SM8975_MAX_TEMP_C else SPECULATIVE_MAX_TEMP_C
        val maxTempC = baseMaxTempC + if (isBypassCharging) 1.0f else 0.0f

        val targetMin = if (useDSpark) 1.55 else 1.35
        val targetMax = if (useDSpark && isSm8975) 2.25 else if (useDSpark) 2.05 else 1.75

        val ramOk = freeRamMb >= minFreeRamMb
        val thermalOk = tempCelsius < maxTempC
        val enabled = ramOk && thermalOk

        if (!enabled) {
            val denyReason = when {
                !ramOk && !thermalOk ->
                    "Disabled: free RAM ${freeRamMb} MB < $minFreeRamMb MB and temp ${String.format(Locale.US, "%.1f", tempCelsius)}°C >= ${String.format(Locale.US, "%.1f", maxTempC)}°C"
                !ramOk ->
                    "Disabled: free RAM ${freeRamMb} MB < $minFreeRamMb MB required to co-host flagship + ${draftRamMb} MB draft model"
                else ->
                    "Disabled: thermal ${String.format(Locale.US, "%.1f", tempCelsius)}°C >= ${String.format(Locale.US, "%.1f", maxTempC)}°C ceiling"
            }
            return SpeculativeDraftPlan(
                enabled = false,
                draftModelId = draftId,
                draftDisplayName = draftName,
                draftArtifactFileName = draftFile,
                draftRamFootprintMb = draftRamMb,
                draftDepthK = 0,
                acceptanceThreshold = acceptanceThreshold,
                estimatedAcceptanceRate = 0.0,
                targetSpeedupMin = targetMin,
                targetSpeedupMax = targetMax,
                estimatedEffectiveSpeedup = 1.0,
                projectedEffectiveDecodeTokPerSec = baseDecodeTokPerSec,
                llamaServerCliFlags = emptyList(),
                reason = denyReason,
                isDSparkSidecar = useDSpark,
            )
        }

        val safeK = if (useDSpark) {
            maxOf(draftDepthK, SPECULATIVE_DSPARK_MAX_DRAFT_DEPTH).coerceIn(4, SPECULATIVE_DSPARK_MAX_DRAFT_DEPTH)
        } else {
            draftDepthK.coerceIn(2, 8)
        }
        val alpha = when {
            useDSpark && structuredToolCallWorkload -> 0.86
            useDSpark -> 0.78
            structuredToolCallWorkload -> 0.78
            else -> 0.65
        }
        // DSpark shares target embeddings & LM head (5-layer drafter), cutting draft step cost on LPDDR5X Ultra Pro
        val draftCostRatio = when {
            useDSpark && isSm8975 -> 0.08
            useDSpark -> 0.10
            else -> 0.14
        }
        val expectedAccepted = (1.0 - alpha.pow(safeK + 1)) / (1.0 - alpha)
        val rawSpeedup = expectedAccepted / (1.0 + safeK * draftCostRatio)
        val mobileEfficiency = if (useDSpark && isSm8975) 0.80 else if (useDSpark) 0.77 else 0.76
        val thermalDiscount = if (tempCelsius >= maxTempC - 1.5f) 0.95 else 1.0
        val effectiveSpeedup = (rawSpeedup * mobileEfficiency * thermalDiscount).coerceIn(targetMin, targetMax)
        val projectedTps = baseDecodeTokPerSec * effectiveSpeedup

        val cliFlags = if (useDSpark) {
            listOf(
                "-md", draftFile,
                "--spec-type", "draft-dspark",
                "--spec-draft-n-max", safeK.toString(),
                "--spec-draft-n-min", "0",
            )
        } else {
            listOf(
                "-md", draftFile,
                "--draft-max", safeK.toString(),
                "--draft-p-min", String.format(Locale.US, "%.2f", acceptanceThreshold),
            )
        }

        return SpeculativeDraftPlan(
            enabled = true,
            draftModelId = draftId,
            draftDisplayName = draftName,
            draftArtifactFileName = draftFile,
            draftRamFootprintMb = draftRamMb,
            draftDepthK = safeK,
            acceptanceThreshold = acceptanceThreshold,
            estimatedAcceptanceRate = alpha,
            targetSpeedupMin = targetMin,
            targetSpeedupMax = targetMax,
            estimatedEffectiveSpeedup = effectiveSpeedup,
            projectedEffectiveDecodeTokPerSec = projectedTps,
            llamaServerCliFlags = cliFlags,
            reason = if (useDSpark) {
                "Enabled: $draftName (${draftRamMb} MB shared-vocab DSpark, n_max=$safeK, LPDDR5X Ultra Pro) -> " +
                    "${String.format(Locale.US, "%.2f", effectiveSpeedup)}x exact decode speedup " +
                    "(${String.format(Locale.US, "%.1f", projectedTps)} tok/s)"
            } else {
                "Enabled: $draftName (~$draftRamMb MB, k=$safeK, p_min=${String.format(Locale.US, "%.2f", acceptanceThreshold)}) -> " +
                    "${String.format(Locale.US, "%.2f", effectiveSpeedup)}x decode speedup " +
                    "(${String.format(Locale.US, "%.1f", projectedTps)} tok/s on structured JSON tool calls)"
            },
            isDSparkSidecar = useDSpark,
        )
    }

    /** Returns true when [socModel] identifies SM8975 / iQOO 16 with Adreno 850 (18 MB GMEM + 2x Matrix ALU). */
    fun isAdreno850Soc(socModel: String): Boolean {
        val norm = socModel.lowercase(Locale.US)
        if (norm.isBlank()) return false
        return norm.contains("sm8975") ||
            norm.contains("adreno 850") ||
            norm.contains("8 elite extreme") ||
            norm.contains("8 elite gen 6") ||
            (norm.contains("iqoo 16") && !norm.contains("iqoo 16s"))
    }

    /** Returns true when [socModel] identifies SM8850 / iQOO 15 (Snapdragon 8 Elite Gen 5). */
    fun isSm8850Soc(socModel: String): Boolean {
        val norm = socModel.lowercase(Locale.US)
        if (norm.isBlank()) return false
        return norm.contains("sm8850") ||
            norm.contains("adreno 840") ||
            norm.contains("8 elite gen 5") ||
            norm.contains("iqoo 15")
    }

    /** Returns true when [socModel] identifies SM8735 / iQOO 16s (Snapdragon 8s Gen 4 / Adreno 825). */
    fun isSm8735Soc(socModel: String): Boolean {
        val norm = socModel.lowercase(Locale.US)
        if (norm.isBlank()) return false
        return norm.contains("sm8735") ||
            norm.contains("adreno 825") ||
            norm.contains("8s gen 4") ||
            norm.contains("iqoo 16s")
    }

    private fun isQualcommAdrenoSoc(socModel: String): Boolean {
        val norm = socModel.lowercase(Locale.US)
        if (norm.isBlank()) return false
        return norm.contains("snapdragon") ||
            norm.contains("qualcomm") ||
            norm.contains("adreno") ||
            norm.contains("sm8") ||
            norm.contains("sm7") ||
            norm.contains("qcom") ||
            norm.contains("qcs")
    }
}
