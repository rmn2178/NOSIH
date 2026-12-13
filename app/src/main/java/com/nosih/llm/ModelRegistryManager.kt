package com.nosih.llm

import android.content.Context
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/**
 * The 8 specialized local model slots in the NOSIH On-Device AI Ecosystem.
 * Each slot runs strictly on-device with zero mandatory cloud dependency.
 */
enum class SpecializedModelRole(
    val slotIndex: Int,
    val displayName: String,
) {
    MAIN_LLM(1, "Main LLM (Flagship MoE + Fallbacks)"),
    VISION_VLM(2, "Vision Model (Visual QA & Screen Understanding)"),
    OCR_ENGINE(3, "OCR Model (ML Kit Latin + Chinese)"),
    SPEECH_TO_TEXT(4, "Speech-to-Text (Offline Sherpa-ONNX ASR)"),
    TEXT_TO_SPEECH(5, "Text-to-Speech (Local Android / Neural TTS)"),
    EMBEDDING(6, "Embedding Model (128-dim LocalEmbedder)"),
    CLASSIFIER(7, "Classification Model (Intent / Urgency / Triage)"),
    LORA_ADAPTER(8, "Specialized LoRA Adapters (NSL1 C++17)"),
}

/**
 * Quantized mobile LLM profile descriptor used by [ModelRegistryManager],
 * [LocalLlmConfig], [ContextBudgetAdvisor], and [com.nosih.compute.AdaptiveComputeOrchestrator].
 */
data class LlmModelProfile(
    val id: String,
    val artifactFileName: String,
    val displayName: String,
    val architecture: String,
    val quantization: String,
    val totalParamsBillions: Double,
    val activeParamsBillions: Double,
    val isMoe: Boolean,
    val ramFootprintGb: Double,
    val minTotalRamGb: Int,
    val minFreeRamGb: Double,
    val targetDecodeTokPerSecMin: Double,
    val targetDecodeTokPerSecMax: Double,
    val optimalContextTokens: Int,
    val maxContextTokens: Int,
    val aggressiveCompressionBeyondOptimal: Boolean = true,
    val isFlagship: Boolean = false,
) {
    val activeParamsLabel: String
        get() = if (isMoe) {
            "${formatBillions(activeParamsBillions)} / ${formatBillions(totalParamsBillions)}"
        } else {
            "${formatBillions(activeParamsBillions)} Dense"
        }

    val activeParamsDetailedLabel: String
        get() = if (isMoe) "$activeParamsLabel MoE" else activeParamsLabel

    val activeSparsityPercent: Double
        get() = if (totalParamsBillions > 0.0) {
            (activeParamsBillions / totalParamsBillions) * 100.0
        } else {
            100.0
        }

    val targetDecodeTokPerSecMid: Double
        get() = (targetDecodeTokPerSecMin + targetDecodeTokPerSecMax) / 2.0

    val ramFootprintMb: Long
        get() = (ramFootprintGb * 1024.0).toLong()

    /**
     * Checks whether the handset meets either the RAM-class tier (e.g., >= 8 GB total RAM)
     * or free RAM headroom (e.g., >= 6.0 GB free) required to host this quantized weight file safely.
     */
    fun fitsMemory(totalRamMb: Long, availableRamMb: Long): Boolean {
        if (totalRamMb <= 0L && availableRamMb <= 0L) return true
        val minTotalMb = minTotalRamGb * 1024L
        val minFreeMb = (minFreeRamGb * 1024.0).toLong()
        return totalRamMb >= minTotalMb || availableRamMb >= minFreeMb
    }

    private companion object {
        fun formatBillions(value: Double): String =
            if (value < 0.1) {
                String.format(Locale.US, "%.0fM", value * 1000.0)
            } else {
                String.format(Locale.US, "%.1fB", value)
            }
    }
}

/**
 * Declarative slot entry in the 8-model [NosihModelEcosystem] catalog.
 */
data class SpecializedModelSlot(
    val role: SpecializedModelRole,
    val primaryModelId: String,
    val displayName: String,
    val runtimeEngine: String,
    val artifactPattern: String,
    val estimatedFootprintMb: Int,
    val notes: String,
    val fallbackModelIds: List<String> = emptyList(),
    val isBuiltInReady: Boolean = false,
)

/**
 * Live installation/readiness audit for a single [SpecializedModelSlot].
 */
data class SpecializedModelSlotStatus(
    val slot: SpecializedModelSlot,
    val installed: Boolean,
    val activeArtifact: String?,
    val detail: String,
)

/**
 * Canonical catalog of NOSIH's 8 specialized local AI models and flagship/fallback LLM profiles.
 */
object NosihModelEcosystem {
    /**
     * Primary Flagship Mobile LLM:
     * LFM2.5-8B-A1B Q4_K_M GGUF Mixture-of-Experts — 8.3B total / ~1.5B active parameters per token,
     * ~4.7 GB RAM footprint (4.5–4.8 GB band), ~28–32 tok/s mobile decode, 16k optimal context window
     * with aggressive context compression beyond 16k to prevent KV-bandwidth decode slowdown.
     */
    val FLAGSHIP_LLM: LlmModelProfile = LlmModelProfile(
        id = "lfm2.5-8b-a1b-q4_k_m",
        artifactFileName = "lfm2.5-8b-a1b-q4_k_m.gguf",
        displayName = "LFM2.5-8B-A1B Q4_K_M",
        architecture = "Hybrid MoE Transformer (GGUF Q4_K_M)",
        quantization = "Q4_K_M",
        totalParamsBillions = 8.3,
        activeParamsBillions = 1.5,
        isMoe = true,
        ramFootprintGb = 4.7,
        minTotalRamGb = 8,
        minFreeRamGb = 6.0,
        targetDecodeTokPerSecMin = 28.0,
        targetDecodeTokPerSecMax = 32.0,
        optimalContextTokens = 16_384,
        maxContextTokens = 32_768,
        aggressiveCompressionBeyondOptimal = true,
        isFlagship = true,
    )

    val QWEN_2_5_1_5B_Q4: LlmModelProfile = LlmModelProfile(
        id = "qwen2.5-1.5b-instruct-q4_k_m",
        artifactFileName = "qwen2.5-1.5b-instruct-q4_k_m.gguf",
        displayName = "Qwen 2.5 1.5B Instruct Q4_K_M",
        architecture = "Dense Transformer (GGUF Q4_K_M)",
        quantization = "Q4_K_M",
        totalParamsBillions = 1.5,
        activeParamsBillions = 1.5,
        isMoe = false,
        ramFootprintGb = 1.1,
        minTotalRamGb = 4,
        minFreeRamGb = 2.0,
        targetDecodeTokPerSecMin = 32.0,
        targetDecodeTokPerSecMax = 40.0,
        optimalContextTokens = 8_192,
        maxContextTokens = 16_384,
        aggressiveCompressionBeyondOptimal = true,
        isFlagship = false,
    )

    val GEMMA_3_1B_Q4: LlmModelProfile = LlmModelProfile(
        id = "gemma-3-1b-it-q4_k_m",
        artifactFileName = "gemma-3-1b-it-q4_k_m.gguf",
        displayName = "Gemma 3 1B Instruct Q4_K_M",
        architecture = "Dense Transformer (GGUF / SafeTensors)",
        quantization = "Q4_K_M",
        totalParamsBillions = 1.0,
        activeParamsBillions = 1.0,
        isMoe = false,
        ramFootprintGb = 0.85,
        minTotalRamGb = 4,
        minFreeRamGb = 1.5,
        targetDecodeTokPerSecMin = 38.0,
        targetDecodeTokPerSecMax = 46.0,
        optimalContextTokens = 8_192,
        maxContextTokens = 16_384,
        aggressiveCompressionBeyondOptimal = true,
        isFlagship = false,
    )

    val TINY_GEMMA3_BOOTSTRAP: LlmModelProfile = LlmModelProfile(
        id = "tiny_gemma3_bootstrap",
        artifactFileName = "config.json",
        displayName = "NOSIH Tiny-Gemma3 Bootstrap (C++17)",
        architecture = "Embedded Native C++17 LoRA Bootstrap",
        quantization = "FP32/LoRA",
        totalParamsBillions = 0.01,
        activeParamsBillions = 0.01,
        isMoe = false,
        ramFootprintGb = 0.05,
        minTotalRamGb = 2,
        minFreeRamGb = 0.25,
        targetDecodeTokPerSecMin = 60.0,
        targetDecodeTokPerSecMax = 120.0,
        optimalContextTokens = 256,
        maxContextTokens = 512,
        aggressiveCompressionBeyondOptimal = true,
        isFlagship = false,
    )

    /**
     * Optional Speculative Draft Helper Profile (`LFM2-350M-Q4_K_M`, ~240 MB RAM).
     * Shares the LFM2 tokenizer family with [FLAGSHIP_LLM] and activates when free RAM >= 6.2 GB
     * and battery/skin temperature < 39.0°C for 1.35x–1.75x structured tool-call decode speedup.
     */
    val DRAFT_SPECULATIVE: LlmModelProfile = LlmModelProfile(
        id = GpuKvCacheOptimizer.DRAFT_LFM2_350M_ID,
        artifactFileName = GpuKvCacheOptimizer.DRAFT_LFM2_350M_FILE,
        displayName = "LFM2-350M-Q4_K_M (Speculative Draft)",
        architecture = "Hybrid Draft Model (GGUF Q4_K_M)",
        quantization = "Q4_K_M",
        totalParamsBillions = 0.35,
        activeParamsBillions = 0.35,
        isMoe = false,
        ramFootprintGb = 0.234,
        minTotalRamGb = 8,
        minFreeRamGb = 6.2,
        targetDecodeTokPerSecMin = 140.0,
        targetDecodeTokPerSecMax = 180.0,
        optimalContextTokens = 16_384,
        maxContextTokens = 32_768,
        aggressiveCompressionBeyondOptimal = true,
        isFlagship = false,
    )

    /**
     * Optional Gemma-family Speculative Draft Helper Profile (`Gemma-3-270M-Q4_K_M`, ~235 MB RAM).
     */
    val DRAFT_SPECULATIVE_GEMMA: LlmModelProfile = LlmModelProfile(
        id = GpuKvCacheOptimizer.DRAFT_GEMMA3_270M_ID,
        artifactFileName = GpuKvCacheOptimizer.DRAFT_GEMMA3_270M_FILE,
        displayName = "Gemma-3-270M-Q4_K_M (Speculative Draft)",
        architecture = "Dense Draft Transformer (GGUF Q4_K_M)",
        quantization = "Q4_K_M",
        totalParamsBillions = 0.27,
        activeParamsBillions = 0.27,
        isMoe = false,
        ramFootprintGb = 0.23,
        minTotalRamGb = 8,
        minFreeRamGb = 6.2,
        targetDecodeTokPerSecMin = 155.0,
        targetDecodeTokPerSecMax = 195.0,
        optimalContextTokens = 16_384,
        maxContextTokens = 32_768,
        aggressiveCompressionBeyondOptimal = true,
        isFlagship = false,
    )

    /**
     * Ultra-compact DSpark Speculative Draft Helper Profile (`LFM2.5-8B-A1B-DSpark-Q4_K_M`, ~191 MB RAM),
     * trained specifically for high acceptance on flagship LFM2.5-8B-A1B MoE.
     */
    val DRAFT_SPECULATIVE_DSPARK: LlmModelProfile = LlmModelProfile(
        id = GpuKvCacheOptimizer.DRAFT_DSPARK_Q4_K_M_ID,
        artifactFileName = GpuKvCacheOptimizer.DRAFT_DSPARK_Q4_K_M_FILE,
        displayName = "LFM2.5-8B-A1B-DSpark-Q4_K_M (Speculative Draft)",
        architecture = "Distilled MoE Speculative Draft (GGUF Q4_K_M)",
        quantization = "Q4_K_M",
        totalParamsBillions = 0.25,
        activeParamsBillions = 0.25,
        isMoe = false,
        ramFootprintGb = GpuKvCacheOptimizer.DRAFT_DSPARK_Q4_K_M_RAM_MB / 1024.0,
        minTotalRamGb = 8,
        minFreeRamGb = 6.2,
        targetDecodeTokPerSecMin = 175.0,
        targetDecodeTokPerSecMax = 220.0,
        optimalContextTokens = 16_384,
        maxContextTokens = 32_768,
        aggressiveCompressionBeyondOptimal = true,
        isFlagship = false,
    )

    val SPECULATIVE_DRAFT_PROFILES: List<LlmModelProfile> = listOf(
        DRAFT_SPECULATIVE_DSPARK,
        DRAFT_SPECULATIVE,
        DRAFT_SPECULATIVE_GEMMA,
    )

    val FALLBACK_LLMS: List<LlmModelProfile> = listOf(
        QWEN_2_5_1_5B_Q4,
        GEMMA_3_1B_Q4,
        TINY_GEMMA3_BOOTSTRAP,
    )

    val ALL_LLM_PROFILES: List<LlmModelProfile> = listOf(FLAGSHIP_LLM) + FALLBACK_LLMS

    /** All 8 specialized local models from the NOSIH Project Concept. */
    val SPECIALIZED_SLOTS: List<SpecializedModelSlot> = listOf(
        SpecializedModelSlot(
            role = SpecializedModelRole.MAIN_LLM,
            primaryModelId = FLAGSHIP_LLM.artifactFileName,
            displayName = "LFM2.5-8B-A1B (Q4_K_M GGUF MoE)",
            runtimeEngine = "Loopback GGUF / llama.cpp + C++17 Native",
            artifactPattern = "lfm2.5-8b-a1b*.gguf",
            estimatedFootprintMb = 4_812,
            notes = "8.3B total / 1.5B active MoE, ~4.7 GB RAM, 28–32 tok/s decode, 16k optimal ctx with aggressive pruning beyond 16k.",
            fallbackModelIds = listOf(
                QWEN_2_5_1_5B_Q4.artifactFileName,
                GEMMA_3_1B_Q4.artifactFileName,
                TINY_GEMMA3_BOOTSTRAP.id,
            ),
            isBuiltInReady = false,
        ),
        SpecializedModelSlot(
            role = SpecializedModelRole.VISION_VLM,
            primaryModelId = "lfm2.5-vl-1.6b-q4_k_m.gguf",
            displayName = "Lightweight Mobile VLM (Visual QA)",
            runtimeEngine = "Loopback Multimodal GGUF / Vision Projector",
            artifactPattern = "*vl*.gguf / *mmproj*.gguf",
            estimatedFootprintMb = 1_150,
            notes = "Compact on-device VLM for screenshot QA, UI disambiguation, and photo captioning.",
            fallbackModelIds = listOf("qwen2.5-vl-3b-q4_k_m.gguf", "moondream2-q4_k_m.gguf"),
            isBuiltInReady = false,
        ),
        SpecializedModelSlot(
            role = SpecializedModelRole.OCR_ENGINE,
            primaryModelId = "mlkit-ocr-latin-chinese",
            displayName = "ML Kit On-Device OCR (Latin + Chinese)",
            runtimeEngine = "Google ML Kit Text Recognition v2 (Bundled)",
            artifactPattern = "com.google.mlkit.vision.text",
            estimatedFootprintMb = 45,
            notes = "Zero-network screen & document text extraction supporting Latin and Chinese scripts.",
            fallbackModelIds = listOf("accessibility-node-text"),
            isBuiltInReady = true,
        ),
        SpecializedModelSlot(
            role = SpecializedModelRole.SPEECH_TO_TEXT,
            primaryModelId = "sherpa-onnx-sensevoice-int8",
            displayName = "Offline Sherpa-ONNX ASR (SenseVoice / Whisper / Dolphin)",
            runtimeEngine = "libsherpa-onnx-jni.so (arm64-v8a)",
            artifactPattern = "*sensevoice* / *whisper* / *dolphin*.onnx",
            estimatedFootprintMb = 230,
            notes = "Fully offline multilingual speech recognition bundled via native arm64-v8a Sherpa-ONNX.",
            fallbackModelIds = listOf("sherpa-onnx-whisper-tiny-int8", "sherpa-onnx-dolphin-small-int8"),
            isBuiltInReady = false,
        ),
        SpecializedModelSlot(
            role = SpecializedModelRole.TEXT_TO_SPEECH,
            primaryModelId = "android-local-neural-tts",
            displayName = "Local Android / Neural TTS",
            runtimeEngine = "Android TextToSpeech + VoiceAccessibilityBridge",
            artifactPattern = "android.speech.tts.TextToSpeech",
            estimatedFootprintMb = 35,
            notes = "Low-latency local spoken briefings and multilingual accessibility voice output.",
            fallbackModelIds = listOf("sherpa-onnx-vits-tts"),
            isBuiltInReady = true,
        ),
        SpecializedModelSlot(
            role = SpecializedModelRole.EMBEDDING,
            primaryModelId = "nosih-local-embedder-128d",
            displayName = "128-dim LocalEmbedder (PKG + Hybrid RRF)",
            runtimeEngine = "com.nosih.kg.LocalEmbedder (In-Process Kotlin)",
            artifactPattern = "built-in-128d-float32",
            estimatedFootprintMb = 2,
            notes = "Sub-millisecond 128-dim semantic embeddings fused with SQLite FTS4 & 2-hop PKG BFS.",
            fallbackModelIds = emptyList(),
            isBuiltInReady = true,
        ),
        SpecializedModelSlot(
            role = SpecializedModelRole.CLASSIFIER,
            primaryModelId = "nosih-triage-intent-classifier",
            displayName = "On-Device Intent / Urgency / Triage Classifier",
            runtimeEngine = "NOSIH PrivacyGuardian + ProactiveTriage + RiskGuard",
            artifactPattern = "built-in-triage-classifier",
            estimatedFootprintMb = 4,
            notes = "Real-time on-device notification urgency triage, intent routing, and financial risk gating.",
            fallbackModelIds = emptyList(),
            isBuiltInReady = true,
        ),
        SpecializedModelSlot(
            role = SpecializedModelRole.LORA_ADAPTER,
            primaryModelId = "nosih_lora_latest.nsl1",
            displayName = "Specialized LoRA Adapters (NSL1 C++17)",
            runtimeEngine = "NosihFineTuner C++17 MobileFineTuner JNI",
            artifactPattern = "files/nosih/lora/nosih_lora_*.nsl1",
            estimatedFootprintMb = 16,
            notes = "Overnight personalized Q/K/V/O attention LoRA adapters with holdout validation & 1-tap rollback.",
            fallbackModelIds = listOf("base-no-adapter"),
            isBuiltInReady = false,
        ),
    )

    fun slotFor(role: SpecializedModelRole): SpecializedModelSlot =
        SPECIALIZED_SLOTS.first { it.role == role }

    /**
     * Resolves the highest-capability quantized LLM profile that safely fits within the device's
     * memory class (`>= 8 GB` total or `>= 6.0 GB` free for LFM2.5-8B-A1B Q4_K_M).
     */
    fun selectBestLlmProfile(totalRamMb: Long, availableRamMb: Long): LlmModelProfile {
        if (FLAGSHIP_LLM.fitsMemory(totalRamMb, availableRamMb)) {
            return FLAGSHIP_LLM
        }
        if (QWEN_2_5_1_5B_Q4.fitsMemory(totalRamMb, availableRamMb)) {
            return QWEN_2_5_1_5B_Q4
        }
        if (GEMMA_3_1B_Q4.fitsMemory(totalRamMb, availableRamMb)) {
            return GEMMA_3_1B_Q4
        }
        return TINY_GEMMA3_BOOTSTRAP
    }

    /** Looks up a known LLM profile by profile ID, artifact filename, or directory name. */
    fun profileById(idOrFileName: String?): LlmModelProfile? {
        val norm = idOrFileName?.trim()?.lowercase(Locale.US).orEmpty()
        if (norm.isEmpty()) return null
        return ALL_LLM_PROFILES.firstOrNull { profile ->
            norm == profile.id.lowercase(Locale.US) ||
                norm == profile.artifactFileName.lowercase(Locale.US) ||
                norm.contains("lfm2.5-8b") && profile.isFlagship ||
                norm.contains("lfm2_5_8b") && profile.isFlagship ||
                norm.contains("qwen2.5-1.5b") && profile.id == QWEN_2_5_1_5B_Q4.id ||
                norm.contains("gemma-3-1b") && profile.id == GEMMA_3_1B_Q4.id ||
                norm.contains("tiny_gemma3") && profile.id == TINY_GEMMA3_BOOTSTRAP.id
        } ?: SPECULATIVE_DRAFT_PROFILES.firstOrNull { draft ->
            norm == draft.id.lowercase(Locale.US) ||
                norm == draft.artifactFileName.lowercase(Locale.US) ||
                norm.contains("dspark") && draft.id == DRAFT_SPECULATIVE_DSPARK.id ||
                norm.contains("lfm2-350m") && draft.id == DRAFT_SPECULATIVE.id ||
                norm.contains("gemma-3-270m") && draft.id == DRAFT_SPECULATIVE_GEMMA.id
        }
    }
}

data class LocalModelEntry(
    val id: String,
    val displayName: String,
    val directory: File,
    val format: String,
    val sizeBytes: Long,
    val hasConfigJson: Boolean,
    val hasTokenizer: Boolean,
    val hasWeights: Boolean,
    val isActive: Boolean,
    val profile: LlmModelProfile? = null,
) {
    val sizeMb: Double get() = sizeBytes / (1024.0 * 1024.0)
    val isReadyForNativeTraining: Boolean get() = hasConfigJson
    val isFlagshipMoe: Boolean get() = profile?.isFlagship == true
}

data class LoraAdapterSnapshot(
    val file: File,
    val name: String,
    val sizeBytes: Long,
    val modifiedAtMs: Long,
    val isCurrentLatest: Boolean,
)

/**
 * NOSIH On-Device Model & LoRA Adapter Version Manager.
 * Manages local safetensors/GGUF model directories under `filesDir/nosih/models/`,
 * catalogs the 8-slot [NosihModelEcosystem] led by flagship **LFM2.5-8B-A1B Q4_K_M MoE**,
 * archives nightly `NSL1` LoRA adapter versions under `filesDir/nosih/lora/history/`,
 * and supports atomic one-tap rollback to any previous night's LoRA checkpoint.
 */
class ModelRegistryManager(context: Context) {
    private val appContext: Context = context.applicationContext ?: context
    private val rootDir = File(appContext.filesDir, "nosih")
    private val modelsDir = File(rootDir, "models")
    private val loraDir = File(rootDir, "lora")
    private val loraHistoryDir = File(loraDir, "history")
    private val activeModelMarker = File(modelsDir, ".active_model_id")
    private val registryLock = Any()
    private val archiveCounter = AtomicInteger(0)

    fun ensureDirectories() {
        synchronized(registryLock) {
            modelsDir.mkdirs()
            loraDir.mkdirs()
            loraHistoryDir.mkdirs()
        }
    }

    /** Returns the primary flagship LLM profile (`LFM2.5-8B-A1B Q4_K_M` MoE). */
    fun flagshipProfile(): LlmModelProfile = NosihModelEcosystem.FLAGSHIP_LLM

    /** Returns fallback quantized LLM profiles (Qwen 2.5 1.5B, Gemma 3 1B, Tiny-Gemma3 bootstrap). */
    fun fallbackProfiles(): List<LlmModelProfile> = NosihModelEcosystem.FALLBACK_LLMS

    /** Returns all 8 specialized local model slots defined in the NOSIH Project Concept. */
    fun ecosystemSlots(): List<SpecializedModelSlot> = NosihModelEcosystem.SPECIALIZED_SLOTS

    /** Picks the optimal local LLM profile for the handset's RAM tier. */
    fun resolvePreferredProfile(totalRamMb: Long, availableRamMb: Long): LlmModelProfile =
        NosihModelEcosystem.selectBestLlmProfile(totalRamMb, availableRamMb)

    /** Returns the optional speculative draft helper profile (`LFM2-350M-Q4_K_M` or `Gemma-3-270M-Q4_K_M`, ~240 MB RAM). */
    fun draftSpeculativeProfile(
        targetProfile: LlmModelProfile = NosihModelEcosystem.FLAGSHIP_LLM,
    ): LlmModelProfile = if (targetProfile.id.contains("gemma", ignoreCase = true)) {
        NosihModelEcosystem.DRAFT_SPECULATIVE_GEMMA
    } else {
        NosihModelEcosystem.DRAFT_SPECULATIVE
    }

    /** Searches `filesDir/nosih/models/` for an installed optional speculative draft GGUF. */
    fun detectInstalledDraftGguf(): File? {
        ensureDirectories()
        return findMatchingFile(modelsDir) { file ->
            val lower = file.name.lowercase(Locale.US)
            lower.endsWith(".gguf") && (lower.contains("dspark") || lower.contains("lfm2-350m") || lower.contains("gemma-3-270m"))
        }
    }

    /**
     * Recommends optimal GPU layer offload (`0..24`), KV-cache quantization (`Q8_0`/`Q4_0`),
     * and Vulkan/OpenCL backend settings for flagship LFM2.5-8B-A1B Q4_K_M.
     */
    fun recommendGpuOffload(
        freeRamMb: Long,
        totalRamMb: Long,
        tempCelsius: Float,
        contextTokens: Int = NosihModelEcosystem.FLAGSHIP_LLM.optimalContextTokens,
        hasVulkanGpu: Boolean = true,
        hasOpenClGpu: Boolean = false,
        socModel: String = "",
    ): GpuOffloadRecommendation = GpuKvCacheOptimizer.recommendGpuOffload(
        freeRamMb = freeRamMb,
        totalRamMb = totalRamMb,
        tempCelsius = tempCelsius,
        modelFootprintGb = NosihModelEcosystem.FLAGSHIP_LLM.ramFootprintGb,
        contextTokens = contextTokens,
        totalLayers = GpuKvCacheOptimizer.FLAGSHIP_TOTAL_LAYERS,
        hasVulkanGpu = hasVulkanGpu,
        hasOpenClGpu = hasOpenClGpu,
        socModel = socModel,
    )

    /** Plans optional speculative draft decoding (`k = 4`, free RAM >= 6.2 GB, thermal < 39.0°C). */
    fun recommendSpeculativeDraft(
        freeRamMb: Long,
        tempCelsius: Float,
        targetProfile: LlmModelProfile = NosihModelEcosystem.FLAGSHIP_LLM,
        baseDecodeTokPerSec: Double = targetProfile.targetDecodeTokPerSecMid,
    ): SpeculativeDraftPlan = GpuKvCacheOptimizer.planSpeculativeDraft(
        freeRamMb = freeRamMb,
        tempCelsius = tempCelsius,
        targetModelId = targetProfile.id,
        baseDecodeTokPerSec = baseDecodeTokPerSec,
    )

    /** Searches `filesDir/nosih/models/` for an installed `lfm2.5-8b-a1b*.gguf` weight file. */
    fun detectInstalledFlagshipGguf(): File? {
        ensureDirectories()
        return findMatchingFile(modelsDir) { file ->
            val lower = file.name.lowercase(Locale.US)
            lower.endsWith(".gguf") && (lower.contains("lfm2.5-8b") || lower.contains("lfm2_5_8b"))
        }
    }

    /** Audits live on-device readiness across all 8 [SpecializedModelSlot] entries. */
    fun inspectEcosystemStatus(): List<SpecializedModelSlotStatus> {
        ensureDirectories()
        val flagshipGguf = detectInstalledFlagshipGguf()
        val anyGgufOrSafe = findMatchingFile(modelsDir) { f ->
            val n = f.name.lowercase(Locale.US)
            n.endsWith(".gguf") || n.endsWith(".safetensors") || n == "pytorch_model.bin"
        }
        val visionFile = findMatchingFile(modelsDir) { f ->
            val n = f.name.lowercase(Locale.US)
            n.endsWith(".gguf") && (n.contains("-vl-") || n.contains("mmproj") || n.contains("moondream"))
        }
        val asrModelFile = findMatchingFile(rootDir) { f ->
            val n = f.name.lowercase(Locale.US)
            n.endsWith(".onnx") && (n.contains("sensevoice") || n.contains("whisper") || n.contains("dolphin"))
        }
        val nativeLibDir = appContext.applicationInfo?.nativeLibraryDir?.let(::File)
        val hasSherpaLib = nativeLibDir?.let { File(it, "libsherpa-onnx-jni.so").isFile } == true
        val latestLora = File(loraDir, "nosih_lora_latest.nsl1").takeIf { it.isFile && it.length() > 0L }

        return NosihModelEcosystem.SPECIALIZED_SLOTS.map { slot ->
            when (slot.role) {
                SpecializedModelRole.MAIN_LLM -> when {
                    flagshipGguf != null -> SpecializedModelSlotStatus(
                        slot = slot,
                        installed = true,
                        activeArtifact = flagshipGguf.name,
                        detail = "Flagship LFM2.5-8B-A1B MoE ready (${formatMb(flagshipGguf.length())}, 1.5B/8.3B active, 16k ctx)",
                    )
                    anyGgufOrSafe != null -> SpecializedModelSlotStatus(
                        slot = slot,
                        installed = true,
                        activeArtifact = anyGgufOrSafe.name,
                        detail = "Fallback local weights installed (${formatMb(anyGgufOrSafe.length())}); flagship LFM2.5-8B-A1B Q4_K_M pending push",
                    )
                    else -> SpecializedModelSlotStatus(
                        slot = slot,
                        installed = false,
                        activeArtifact = null,
                        detail = "Awaiting lfm2.5-8b-a1b-q4_k_m.gguf (4.7 GB) or Gemma/Qwen fallback; offline KG synthesis active",
                    )
                }

                SpecializedModelRole.VISION_VLM -> if (visionFile != null) {
                    SpecializedModelSlotStatus(
                        slot = slot,
                        installed = true,
                        activeArtifact = visionFile.name,
                        detail = "Local VLM weights present (${formatMb(visionFile.length())})",
                    )
                } else {
                    SpecializedModelSlotStatus(
                        slot = slot,
                        installed = false,
                        activeArtifact = null,
                        detail = "Optional lightweight VLM weights not pushed yet; accessibility tree + OCR active",
                    )
                }

                SpecializedModelRole.SPEECH_TO_TEXT -> if (asrModelFile != null || hasSherpaLib) {
                    SpecializedModelSlotStatus(
                        slot = slot,
                        installed = true,
                        activeArtifact = asrModelFile?.name ?: "libsherpa-onnx-jni.so",
                        detail = if (asrModelFile != null) {
                            "Offline Sherpa-ONNX ASR model ready (${formatMb(asrModelFile.length())})"
                        } else {
                            "Native Sherpa-ONNX runtime bundled (download SenseVoice/Whisper/Dolphin ONNX pack)"
                        },
                    )
                } else {
                    SpecializedModelSlotStatus(
                        slot = slot,
                        installed = false,
                        activeArtifact = null,
                        detail = "Offline Sherpa-ONNX SenseVoice/Whisper/Dolphin pack not staged yet",
                    )
                }

                SpecializedModelRole.LORA_ADAPTER -> if (latestLora != null) {
                    val snapshots = listAdapterSnapshots().count { !it.isCurrentLatest }
                    SpecializedModelSlotStatus(
                        slot = slot,
                        installed = true,
                        activeArtifact = latestLora.name,
                        detail = "Active NSL1 LoRA (${latestLora.length() / 1024} KB, $snapshots archived rollback snapshot(s))",
                    )
                } else {
                    SpecializedModelSlotStatus(
                        slot = slot,
                        installed = false,
                        activeArtifact = null,
                        detail = "No NSL1 checkpoint yet — run Night Evolution to train personalized LoRA",
                    )
                }

                SpecializedModelRole.OCR_ENGINE,
                SpecializedModelRole.TEXT_TO_SPEECH,
                SpecializedModelRole.EMBEDDING,
                SpecializedModelRole.CLASSIFIER,
                -> SpecializedModelSlotStatus(
                    slot = slot,
                    installed = true,
                    activeArtifact = slot.primaryModelId,
                    detail = "Built-in on-device engine ready (${slot.runtimeEngine})",
                )
            }
        }
    }

    fun activeModelDir(): File {
        ensureDirectories()
        synchronized(registryLock) {
            val activeId = readActiveModelIdLocked()
            if (activeId.isNotEmpty() && isSafeModelId(activeId)) {
                val chosen = File(modelsDir, activeId)
                if (chosen.isDirectory && isDirectChildOf(chosen, modelsDir)) {
                    return chosen
                }
            }
            return File(modelsDir, "active")
        }
    }

    fun setActiveModel(modelId: String): Boolean {
        val cleanId = modelId.trim()
        if (!isSafeModelId(cleanId)) return false
        ensureDirectories()
        synchronized(registryLock) {
            val dir = File(modelsDir, cleanId)
            if (!dir.isDirectory || !isDirectChildOf(dir, modelsDir)) return false
            return runCatching {
                activeModelMarker.writeText(cleanId)
                true
            }.getOrDefault(false)
        }
    }

    fun listInstalledModels(): List<LocalModelEntry> {
        ensureDirectories()
        val activeId = synchronized(registryLock) {
            readActiveModelIdLocked().ifBlank { "active" }
        }
        val dirs = modelsDir.listFiles()?.filter { it.isDirectory } ?: emptyList()
        val out = mutableListOf<LocalModelEntry>()
        for (dir in dirs.sortedBy { it.name }) {
            val allFiles = collectFiles(dir)
            val hasCfg = File(dir, "config.json").isFile
            val hasTok = File(dir, "tokenizer.json").isFile || File(dir, "tokenizer.model").isFile
            val hasSafe = allFiles.any {
                val n = it.name.lowercase(Locale.US)
                n.endsWith(".safetensors") || n == "pytorch_model.bin"
            }
            val ggufFiles = allFiles.filter { it.name.endsWith(".gguf", ignoreCase = true) }
            val hasGguf = ggufFiles.isNotEmpty()
            val matchedProfile = ggufFiles.firstNotNullOfOrNull { NosihModelEcosystem.profileById(it.name) }
                ?: NosihModelEcosystem.profileById(dir.name)
            val totalSize = allFiles.sumOf { it.length() }
            val fmt = when {
                matchedProfile?.isFlagship == true && hasGguf ->
                    "GGUF MoE (${matchedProfile.displayName} · ${matchedProfile.activeParamsLabel})"
                hasSafe -> "SafeTensors (C++17 LoRA + Gen)"
                hasGguf -> "GGUF (${matchedProfile?.displayName ?: "Loopback Engine"})"
                hasCfg -> "Bootstrap Tiny-Gemma3 (C++17)"
                else -> "Incomplete"
            }
            out += LocalModelEntry(
                id = dir.name,
                displayName = matchedProfile?.displayName ?: prettifyModelName(dir.name),
                directory = dir,
                format = fmt,
                sizeBytes = totalSize,
                hasConfigJson = hasCfg,
                hasTokenizer = hasTok,
                hasWeights = hasSafe || hasGguf,
                isActive = dir.name == activeId,
                profile = matchedProfile,
            )
        }
        return out
    }

    /** Archives a timestamped copy of `nosih_lora_latest.nsl1` before overwriting so users can roll back any night. */
    fun archiveLatestAdapter(): File? {
        ensureDirectories()
        synchronized(registryLock) {
            val latest = File(loraDir, "nosih_lora_latest.nsl1")
            if (!latest.isFile || latest.length() == 0L) return null
            val now = System.currentTimeMillis()
            var snap = File(loraHistoryDir, "nosih_lora_${now}.nsl1")
            if (snap.exists()) {
                val seq = archiveCounter.incrementAndGet()
                snap = File(loraHistoryDir, "nosih_lora_${now}_${seq}.nsl1")
            }
            val copied = runCatching {
                latest.copyTo(snap, overwrite = true)
                true
            }.getOrDefault(false)
            if (!copied) return null
            // Retain last 10 nightly snapshots (.nsl1 only)
            val old = loraHistoryDir.listFiles()
                ?.filter { it.isFile && it.name.endsWith(".nsl1") }
                ?.sortedByDescending { it.lastModified() }
                ?.drop(10)
                .orEmpty()
            old.forEach { runCatching { it.delete() } }
            return snap
        }
    }

    fun listAdapterSnapshots(): List<LoraAdapterSnapshot> {
        ensureDirectories()
        synchronized(registryLock) {
            val out = mutableListOf<LoraAdapterSnapshot>()
            val latest = File(loraDir, "nosih_lora_latest.nsl1")
            if (latest.isFile && latest.length() > 0L) {
                out += LoraAdapterSnapshot(
                    file = latest,
                    name = "Active (nosih_lora_latest.nsl1)",
                    sizeBytes = latest.length(),
                    modifiedAtMs = latest.lastModified(),
                    isCurrentLatest = true,
                )
            }
            val hist = loraHistoryDir.listFiles()
                ?.filter { it.isFile && it.name.endsWith(".nsl1") && it.length() > 0L }
                ?.sortedByDescending { it.lastModified() }
                .orEmpty()
            for (f in hist) {
                out += LoraAdapterSnapshot(
                    file = f,
                    name = f.name,
                    sizeBytes = f.length(),
                    modifiedAtMs = f.lastModified(),
                    isCurrentLatest = false,
                )
            }
            return out
        }
    }

    fun rollbackToSnapshot(snapshotFile: File): Boolean {
        if (!snapshotFile.isFile || snapshotFile.length() == 0L) return false
        ensureDirectories()
        synchronized(registryLock) {
            val latest = File(loraDir, "nosih_lora_latest.nsl1")
            val sameFile = runCatching {
                snapshotFile.canonicalFile == latest.canonicalFile
            }.getOrDefault(false)
            if (sameFile) return true

            val tmp = File(loraDir, "nosih_lora_latest.nsl1.tmp")
            return runCatching {
                snapshotFile.copyTo(tmp, overwrite = true)
                if (!tmp.renameTo(latest)) {
                    tmp.copyTo(latest, overwrite = true)
                    tmp.delete()
                }
                latest.isFile && latest.length() > 0L
            }.getOrElse {
                runCatching { tmp.delete() }
                false
            }
        }
    }

    fun totalStorageBytes(): Long {
        return dirSize(modelsDir) + dirSize(loraDir)
    }

    private fun readActiveModelIdLocked(): String =
        runCatching {
            activeModelMarker.takeIf { it.isFile }?.readText()?.trim().orEmpty()
        }.getOrDefault("")

    private fun dirSize(f: File): Long = when {
        !f.exists() -> 0L
        f.isFile -> f.length()
        else -> f.listFiles()?.sumOf { dirSize(it) } ?: 0L
    }

    private fun collectFiles(dir: File): List<File> {
        val out = mutableListOf<File>()
        fun walk(node: File) {
            val children = node.listFiles() ?: return
            for (child in children) {
                if (child.isFile) out += child else if (child.isDirectory) walk(child)
            }
        }
        walk(dir)
        return out
    }

    private fun findMatchingFile(root: File, predicate: (File) -> Boolean): File? {
        if (!root.exists()) return null
        if (root.isFile) return root.takeIf(predicate)
        val children = root.listFiles() ?: return null
        for (child in children.sortedBy { it.name }) {
            if (child.isFile && predicate(child)) return child
            if (child.isDirectory) {
                val found = findMatchingFile(child, predicate)
                if (found != null) return found
            }
        }
        return null
    }

    private fun isDirectChildOf(child: File, parent: File): Boolean =
        runCatching { child.canonicalFile.parentFile == parent.canonicalFile }.getOrDefault(false)

    private fun isSafeModelId(id: String): Boolean {
        if (id.isEmpty() || id == "." || id == "..") return false
        if (id.contains('/') || id.contains('\\') || id.contains("..")) return false
        return true
    }

    private fun formatMb(bytes: Long): String =
        String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))

    companion object {
        private fun prettifyModelName(id: String): String = when (id.lowercase(Locale.US)) {
            "active" -> "Active On-Device Model"
            "lfm2.5-8b-a1b", "lfm2.5-8b-a1b-q4_k_m" -> NosihModelEcosystem.FLAGSHIP_LLM.displayName
            "qwen2.5-1.5b-instruct", "qwen2.5-1.5b-instruct-q4_k_m" -> NosihModelEcosystem.QWEN_2_5_1_5B_Q4.displayName
            "gemma-3-1b-it", "gemma-3-1b-it-q4_k_m" -> NosihModelEcosystem.GEMMA_3_1B_Q4.displayName
            "tiny_gemma3_bootstrap" -> NosihModelEcosystem.TINY_GEMMA3_BOOTSTRAP.displayName
            "lfm2-350m", "lfm2-350m-q4_k_m" -> NosihModelEcosystem.DRAFT_SPECULATIVE.displayName
            "gemma-3-270m", "gemma-3-270m-q4_k_m" -> NosihModelEcosystem.DRAFT_SPECULATIVE_GEMMA.displayName
            else -> id.replace('_', ' ').replace('-', ' ')
                .split(' ')
                .filter { it.isNotBlank() }
                .joinToString(" ") { it.replaceFirstChar { ch -> ch.uppercase(Locale.US) } }
        }
    }
}
