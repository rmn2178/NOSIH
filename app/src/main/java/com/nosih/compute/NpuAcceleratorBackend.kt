/**
 * NOSIH Heterogeneous NPU / GPU / Big-Core CPU Discovery and Execution Planner.
 *
 * Calibrated for on-device **LFM2.5-8B-A1B Q4_K_M MoE** (`8.3B` total / `1.5B` active, 24 hybrid
 * layers: 18 gated short-conv LIV + 6 GQA attention, 16,384-token optimal context window) across
 * flagship Android silicon including:
 * - **iQOO 16 (`SM8975`, Snapdragon 8 Elite Extreme Gen 6, 2nm TSMC)**: All-big-core tri-cluster
 *   Oryon `2x 5.01 GHz + 3x 4.03 GHz + 3x 3.74 GHz` (16 MB shared L2, 8 MB SLC), Hexagon HTP v81+
 *   with Element Accelerator (+50% shared memory), Adreno 850 (2x Matrix ALU, 18 MB GMEM,
 *   Vulkan 1.4 / OpenCL 3.0 FP), 8.5K VC Ice Dome Cooling, and Bypass Charging direct power path.
 * - **iQOO 15 (`SM8850`, Snapdragon 8 Elite Gen 5, 3nm)**: 3rd-gen Oryon up to 4.74 GHz, Hexagon
 *   HTP v81 (+37% NPU uplift), Adreno 840, 10.7 Gbps LPDDR5X Ultra Pro.
 * - **iQOO 16s (`SM8735`, Snapdragon 8s Gen 4, 4nm)**: All-big Cortex-X4/A720, Adreno 825, 12 GB
 *   LPDDR5X, 7,650 mAh cell.
 * - **Legacy & MediaTek Flagships**: `SM8750` (iQOO 13), `SM8650` (iQOO 12), `SM8635`, `SM8550`,
 *   `MT6991` (Dimensity 9400), `MT6989` (Dimensity 9300/9300+), Tensor TPU, Exynos NPU, and NNAPI.
 */
package com.nosih.compute

import android.os.PowerManager
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * User-selectable or policy-driven heterogeneous compute routing preference for on-device
 * LFM2.5-8B-A1B Q4_K_M MoE (8.3B total / 1.5B active, ~4.7 GB RAM, 16k optimal context) execution.
 */
enum class AcceleratorPreference(
    val displayName: String,
    val description: String,
) {
    AUTO_HETEROGENEOUS(
        displayName = "Auto Heterogeneous",
        description = "NPU prompt prefill + GPU/Big-Core hybrid MoE decode",
    ),
    NPU_PRIORITY(
        displayName = "NPU Priority",
        description = "Maximize Hexagon HTP / NeuroPilot APU offload for lowest prefill latency",
    ),
    GPU_PRIORITY(
        displayName = "GPU Priority",
        description = "Maximize Vulkan / OpenCL Adreno layer offload within RAM & thermal envelope",
    ),
    BIG_CORE_CPU(
        displayName = "Big-Core CPU",
        description = "Pin ARMv9 / Oryon prime & performance cores with i8mm/DotProd; zero GPU overhead",
    ),
    ULTRA_ECO(
        displayName = "Ultra Eco",
        description = "Low-power paced decode with minimal thermals and battery draw",
    ),
}

/**
 * KV-cache quantization format passed to llama.cpp (`-ctk` / `-ctv`) to keep 16k context
 * comfortably inside 8 GB-16 GB mobile RAM envelopes.
 */
enum class KvCacheQuantType(
    val label: String,
    val ramSavingsPercent: Int,
    val llamaCppFlag: String,
) {
    FP16(label = "FP16", ramSavingsPercent = 0, llamaCppFlag = "f16"),
    Q8_0(label = "Q8_0", ramSavingsPercent = 50, llamaCppFlag = "q8_0"),
    Q4_0(label = "Q4_0", ramSavingsPercent = 72, llamaCppFlag = "q4_0");

    fun formattedBadge(): String =
        if (ramSavingsPercent > 0) "$label (-$ramSavingsPercent% RAM)" else "$label (Baseline)"
}

/** Detected mobile NPU / AI accelerator silicon family. */
enum class NpuVendor(val displayName: String) {
    QUALCOMM_HEXAGON_HTP("Qualcomm Hexagon HTP"),
    MEDIATEK_NEUROPILOT_APU("MediaTek NeuroPilot APU"),
    GOOGLE_TENSOR_TPU("Google Tensor TPU"),
    SAMSUNG_EXYNOS_NPU("Samsung Exynos NPU"),
    GENERIC_NNAPI("Android NNAPI"),
    NONE("None"),
}

/**
 * Discovered big.LITTLE / DynamIQ / Oryon CPU core topology used to build `--cpu-mask`
 * so decode threads execute exclusively on Prime + Performance cores without stalling on E-cores.
 *
 * On all-big-core tri-cluster Oryon (`SM8975` 2+3+3 at `5.01 / 4.03 / 3.74 GHz`), all 8 cores
 * qualify as big cores (`bigCoreAffinityMaskHex = "0xFF"`), while [sustainedBigCoreMaskHex]
 * reserves 2 mid-performance cores for Android 17 / OriginOS 7 UI responsiveness during multi-hour
 * autonomous runs.
 */
data class CpuCoreTopology(
    val totalCores: Int,
    val primeCoreIds: List<Int>,
    val performanceCoreIds: List<Int>,
    val efficiencyCoreIds: List<Int>,
    val bigCoreAffinityMaskHex: String,
    val maxFreqMhz: Int,
    val midPerfCoreIds: List<Int> = emptyList(),
    val isAllBigCoreTriCluster: Boolean = false,
    val sustainedBigCoreMaskHex: String = bigCoreAffinityMaskHex,
) {
    val bigCoreIds: List<Int>
        get() = (primeCoreIds + performanceCoreIds).distinct().sorted()

    val bigCoreCount: Int
        get() = bigCoreIds.size.coerceAtLeast(1)
}

/** Result of probing vendor NPU runtime libraries and Android SoC silicon capabilities. */
data class NpuProbeResult(
    val vendor: NpuVendor,
    val htpArchLabel: String,
    val qnnHtpAvailable: Boolean,
    val qnnLibraryPath: String?,
    val neuroPilotAvailable: Boolean,
    val nnapiAvailable: Boolean,
    val supportsInt8W4A16: Boolean,
    val recommendedPowerMode: String,
    val hasElementAccelerator: Boolean = false,
    val hasAdrenoMatrixAlu: Boolean = false,
    val vulkanApiVersion: String = "1.3",
    val openClApiVersion: String = "3.0",
)

/**
 * Concrete heterogeneous NPU / GPU / Big-Core CPU execution plan for LFM2.5-8B-A1B Q4_K_M MoE,
 * directly translatable into `llama-server` / `llama-cli` CLI flags and runtime environment variables.
 */
data class HeterogeneousExecutionPlan(
    val prefillBackend: String,
    val decodeBackend: String,
    val gpuOffloadLayers: Int,
    val totalModelLayers: Int,
    val npuOffloadRatioPercent: Int,
    val gpuOffloadRatioPercent: Int,
    val cpuOffloadRatioPercent: Int,
    val decodeThreads: Int,
    val prefillBatchThreads: Int,
    val cpuAffinityMaskHex: String,
    val kvCacheQuant: KvCacheQuantType,
    val flashAttentionEnabled: Boolean,
    val mmapEnabled: Boolean,
    val contextSizeTokens: Int,
    val batchSize: Int,
    val ubatchSize: Int,
    val estimatedPrefillTokPerSec: Double,
    val estimatedDecodeTokPerSec: Double,
    val estimatedRamFootprintMb: Long,
    val kvCacheRamMb: Long,
    val acceleratorPreference: AcceleratorPreference = AcceleratorPreference.AUTO_HETEROGENEOUS,
    val powerMode: String = "balanced",
    val cacheReuseTokens: Int = 256,
    val useAdrenoOpenClKernels: Boolean = false,
    val openClOnlyGpu: Boolean = false,
    val qnnLibraryPath: String? = null,
    val bypassChargingActive: Boolean = false,
    val adrenoMatrixAluEnabled: Boolean = false,
    val vulkan14Enabled: Boolean = false,
    val openCl30FpEnabled: Boolean = false,
    val hexagonMultiSessionDevices: String? = null,
) {
    init {
        require(npuOffloadRatioPercent + gpuOffloadRatioPercent + cpuOffloadRatioPercent == 100) {
            "Offload ratios must sum to 100 (npu=$npuOffloadRatioPercent, gpu=$gpuOffloadRatioPercent, cpu=$cpuOffloadRatioPercent)"
        }
    }

    /**
     * Generates concrete `llama-server` / `llama-cli` CLI arguments implementing this execution plan.
     */
    fun toLlamaCppCliArgs(modelPath: String): List<String> {
        val args = mutableListOf(
            "-m", modelPath,
            "-ngl", gpuOffloadLayers.coerceIn(0, totalModelLayers).toString(),
            "-t", decodeThreads.coerceAtLeast(1).toString(),
            "-tb", prefillBatchThreads.coerceAtLeast(1).toString(),
        )
        if (!hexagonMultiSessionDevices.isNullOrBlank() && npuOffloadRatioPercent > 0) {
            args += listOf("--device", hexagonMultiSessionDevices)
        }
        if (cpuAffinityMaskHex.isNotBlank() && !cpuAffinityMaskHex.equals("0x0", ignoreCase = true)) {
            args += listOf("--cpu-mask", cpuAffinityMaskHex)
        }
        args += listOf(
            "-c", contextSizeTokens.coerceAtLeast(512).toString(),
            "-b", batchSize.coerceAtLeast(32).toString(),
            "-ub", ubatchSize.coerceAtLeast(16).toString(),
        )
        if (flashAttentionEnabled) {
            args += listOf("-fa", "on")
        }
        args += listOf(
            "-ctk", kvCacheQuant.llamaCppFlag,
            "-ctv", kvCacheQuant.llamaCppFlag,
        )
        if (cacheReuseTokens > 0) {
            args += listOf("--cache-reuse", cacheReuseTokens.toString())
        }
        if (!mmapEnabled) {
            args += "--no-mmap"
        }
        return args
    }

    /**
     * Generates runtime environment variables for QNN HTP (v81/v79/v75/v73), Adreno 850 Matrix ALU,
     * Vulkan 1.4 / OpenCL 3.0 FP, Bypass Charging sustained pacing, and OpenMP affinity.
     */
    fun toRuntimeEnvMap(): Map<String, String> {
        val env = linkedMapOf(
            "QNN_HTP_POWER_MODE" to powerMode,
            "GGML_VK_VISIBLE_DEVICES" to if (gpuOffloadLayers > 0 && !openClOnlyGpu) "0" else "",
            "GGML_OPENCL_USE_ADRENO_KERNELS" to if (useAdrenoOpenClKernels) "1" else "0",
            "OMP_NUM_THREADS" to decodeThreads.coerceAtLeast(1).toString(),
            "OMP_PROC_BIND" to if (cpuAffinityMaskHex.isNotBlank() && !cpuAffinityMaskHex.equals("0x0", ignoreCase = true)) {
                "close"
            } else {
                "true"
            },
        )
        if (!qnnLibraryPath.isNullOrBlank()) {
            env["QNN_HTP_LIB_PATH"] = qnnLibraryPath
        }
        if (!hexagonMultiSessionDevices.isNullOrBlank() && npuOffloadRatioPercent > 0) {
            env["GGML_HEXAGON_DEVICES"] = hexagonMultiSessionDevices
            env["GGML_HEXAGON_HOSTBUF"] = "1"
            env["GGML_HEXAGON_POWER_MODE"] = powerMode
        }
        if (adrenoMatrixAluEnabled) {
            env["GGML_ADRENO_MATRIX_ALU"] = "1"
        }
        if (vulkan14Enabled) {
            env["GGML_VK_API_VERSION"] = "1.4"
            env["GGML_VK_DISABLE_F16"] = "0"
        }
        if (openCl30FpEnabled) {
            env["GGML_OPENCL_FP_PROFILE"] = "3.0"
        }
        if (bypassChargingActive) {
            env["NOSIH_BYPASS_CHARGING_SUSTAINED"] = "1"
        }
        return env
    }
}

/**
 * Android SoC NPU/GPU/CPU heterogeneous discovery and execution planner tuned for
 * **LFM2.5-8B-A1B Q4_K_M MoE** (8.3B total / 1.5B active, ~4.7 GB weights, 24 transformer/hybrid layers,
 * 16,384-token optimal context window).
 */
object NpuAcceleratorBackend {
    const val LFM25_TOTAL_LAYERS = 24
    const val LFM25_WEIGHTS_RAM_MB = 4_812L // ~4.7 GB Q4_K_M GGUF weights
    const val LFM25_OPTIMAL_CONTEXT_TOKENS = 16_384
    /**
     * Exact hybrid FP16 KV footprint at 16,384 tokens for LFM2.5-8B-A1B:
     * 6 GQA attention layers × 2 (K+V) × 8 kv_heads × 64 head_dim × 2 B = 12,288 B/tok × 16,384 = 192 MiB.
     * (18 LIV-conv layers keep constant O(1) recurrent state ~4 MiB.)
     */
    const val LFM25_FP16_KV_CACHE_16K_MB = 192L
    const val LFM25_KV_BYTES_PER_TOKEN_FP16 = 12_288
    const val LFM25_KV_BYTES_PER_TOKEN_Q8_0 = 6_528
    const val LFM25_KV_BYTES_PER_TOKEN_Q4_0 = 3_456
    const val LFM25_CONV_STATE_MB = 4L
    const val LFM25_COMPUTE_SCRATCH_MB = 192L

    const val HEXAGON_DUAL_SESSION_DEVICES = "HTP0:0,HTP0:1"
    const val BYPASS_CHARGING_THERMAL_BONUS_C = 1.5f

    private val DEFAULT_LIB_SEARCH_DIRS = listOf(
        "/vendor/lib64",
        "/system/vendor/lib64",
        "/odm/lib64",
        "/system/lib64",
        "/vendor/lib64/rfsa/adsp",
    )

    private const val ALL_BIG_CORE_FREQ_THRESHOLD_MHZ = 2_800

    /** Returns true when [socModel] identifies the iQOO 16 flagship (`SM8975`, Snapdragon 8 Elite Extreme Gen 6). */
    fun isSm8975OrIqoo16(socModel: String): Boolean {
        val norm = socModel.trim().uppercase(Locale.US)
        return norm.contains("SM8975") ||
            norm.contains("8 ELITE EXTREME") ||
            norm.contains("8 ELITE GEN 6") ||
            (norm.contains("IQOO 16") && !norm.contains("IQOO 16S"))
    }

    /** Returns true when [socModel] identifies the iQOO 15 (`SM8850`, Snapdragon 8 Elite Gen 5). */
    fun isSm8850OrIqoo15(socModel: String): Boolean {
        val norm = socModel.trim().uppercase(Locale.US)
        return norm.contains("SM8850") ||
            norm.contains("8 ELITE GEN 5") ||
            norm.contains("IQOO 15")
    }

    /** Returns true when [socModel] identifies the iQOO 16s (`SM8735`, Snapdragon 8s Gen 4). */
    fun isSm8735OrIqoo16s(socModel: String): Boolean {
        val norm = socModel.trim().uppercase(Locale.US)
        return norm.contains("SM8735") ||
            norm.contains("8S GEN 4") ||
            norm.contains("IQOO 16S")
    }

    /**
     * Probes vendor NPU shared libraries (`/vendor/lib64/libQnnHtp.so`, versioned HTP v81/v79/v75/v73
     * stubs, `libQnnSystem.so`, MediaTek `libneuron_adapter.so`, Android `libneuralnetworks.so`) and
     * classifies the Android SoC string (`SM8975` / iQOO 16, `SM8850` / iQOO 15, `SM8750`, `SM8735` /
     * iQOO 16s, `SM8650`, `SM8635`, `SM8550`, `MT6991`, `MT6989`, etc.).
     */
    fun probeNpu(socModel: String): NpuProbeResult = probeNpu(socModel, DEFAULT_LIB_SEARCH_DIRS)

    internal fun probeNpu(
        socModel: String,
        libSearchDirs: List<String>,
    ): NpuProbeResult {
        fun findLib(filename: String): String? {
            for (dir in libSearchDirs) {
                val candidate = File(dir, filename)
                val exists = runCatching { candidate.exists() }.getOrDefault(false)
                if (exists) return candidate.absolutePath
            }
            return null
        }

        val qnnHtpPath = findLib("libQnnHtp.so")
        val qnnV81Path = findLib("libQnnHtpV81Stub.so") ?: findLib("libQnnHtpV81Skel.so")
        val qnnV79Path = findLib("libQnnHtpV79Stub.so") ?: findLib("libQnnHtpV79Skel.so")
        val qnnV75Path = findLib("libQnnHtpV75Stub.so")
        val qnnV73Path = findLib("libQnnHtpV73Stub.so")
        val qnnSystemPath = findLib("libQnnSystem.so")
        val cdspRpcPath = findLib("libcdsprpc.so")
        val neuroPilotPath = findLib("libneuron_adapter.so")
            ?: findLib("libneuronusdk_adapter.mtk.so")
            ?: findLib("libapuwareapusys.so")
        val edgeTpuPath = findLib("libedgetpu_client.google.so") ?: findLib("libdarwinn_runtime.so")
        val exynosNpuPath = findLib("libeden_rt.so") ?: findLib("libenn_user.so")
        val nnapiAvailable = findLib("libneuralnetworks.so") != null

        val resolvedQnnPath = qnnHtpPath ?: qnnV81Path ?: qnnV79Path ?: qnnV75Path ?: qnnV73Path ?: qnnSystemPath
        val qnnHtpAvailable = qnnHtpPath != null ||
            qnnV81Path != null ||
            qnnV79Path != null ||
            qnnV75Path != null ||
            qnnV73Path != null ||
            (qnnSystemPath != null && cdspRpcPath != null)
        val neuroPilotAvailable = neuroPilotPath != null

        val normSoc = socModel.trim().uppercase(Locale.US)

        return when {
            // Qualcomm Snapdragon 8 Elite Extreme Gen 6 (SM8975 / iQOO 16 / Hexagon v81+ Element Accelerator)
            isSm8975OrIqoo16(normSoc) -> NpuProbeResult(
                vendor = NpuVendor.QUALCOMM_HEXAGON_HTP,
                htpArchLabel = "Hexagon HTP v81+ Element (Snapdragon 8 Elite Extreme Gen 6 / iQOO 16)",
                qnnHtpAvailable = qnnHtpAvailable,
                qnnLibraryPath = resolvedQnnPath,
                neuroPilotAvailable = neuroPilotAvailable,
                nnapiAvailable = nnapiAvailable,
                supportsInt8W4A16 = true,
                recommendedPowerMode = "sustained_high_performance",
                hasElementAccelerator = true,
                hasAdrenoMatrixAlu = true,
                vulkanApiVersion = "1.4",
                openClApiVersion = "3.0 FP",
            )

            // Qualcomm Snapdragon 8 Elite Gen 5 (SM8850 / iQOO 15 / Hexagon v81)
            isSm8850OrIqoo15(normSoc) || qnnV81Path != null -> NpuProbeResult(
                vendor = NpuVendor.QUALCOMM_HEXAGON_HTP,
                htpArchLabel = "Hexagon HTP v81 (Snapdragon 8 Elite Gen 5 / iQOO 15)",
                qnnHtpAvailable = qnnHtpAvailable,
                qnnLibraryPath = resolvedQnnPath,
                neuroPilotAvailable = neuroPilotAvailable,
                nnapiAvailable = nnapiAvailable,
                supportsInt8W4A16 = true,
                recommendedPowerMode = "sustained_high_performance",
                hasElementAccelerator = false,
                hasAdrenoMatrixAlu = false,
                vulkanApiVersion = "1.4",
                openClApiVersion = "3.0",
            )

            // Qualcomm Snapdragon 8s Gen 4 (SM8735 / iQOO 16s / Adreno 825)
            isSm8735OrIqoo16s(normSoc) -> NpuProbeResult(
                vendor = NpuVendor.QUALCOMM_HEXAGON_HTP,
                htpArchLabel = "Hexagon HTP v75/v79 (Snapdragon 8s Gen 4 / iQOO 16s)",
                qnnHtpAvailable = qnnHtpAvailable,
                qnnLibraryPath = resolvedQnnPath,
                neuroPilotAvailable = neuroPilotAvailable,
                nnapiAvailable = nnapiAvailable,
                supportsInt8W4A16 = true,
                recommendedPowerMode = "balanced",
                hasElementAccelerator = false,
                hasAdrenoMatrixAlu = false,
                vulkanApiVersion = "1.4",
                openClApiVersion = "3.0",
            )

            // Qualcomm Snapdragon 8 Elite (SM8750 / Oryon / HTP v79)
            normSoc.contains("SM8750") || normSoc.contains("8 ELITE") || normSoc.contains("ORYON") ||
                qnnV79Path != null -> NpuProbeResult(
                vendor = NpuVendor.QUALCOMM_HEXAGON_HTP,
                htpArchLabel = "Hexagon HTP v79 (Snapdragon 8 Elite)",
                qnnHtpAvailable = qnnHtpAvailable,
                qnnLibraryPath = resolvedQnnPath,
                neuroPilotAvailable = neuroPilotAvailable,
                nnapiAvailable = nnapiAvailable,
                supportsInt8W4A16 = true,
                recommendedPowerMode = "burst",
                vulkanApiVersion = "1.3",
                openClApiVersion = "3.0",
            )

            // Qualcomm Snapdragon 8 Gen 3 (SM8650 / HTP v75)
            normSoc.contains("SM8650") || normSoc.contains("8 GEN 3") || normSoc.contains("PINEAPPLE") ||
                qnnV75Path != null -> NpuProbeResult(
                vendor = NpuVendor.QUALCOMM_HEXAGON_HTP,
                htpArchLabel = "Hexagon HTP v75 (Snapdragon 8 Gen 3)",
                qnnHtpAvailable = qnnHtpAvailable,
                qnnLibraryPath = resolvedQnnPath,
                neuroPilotAvailable = neuroPilotAvailable,
                nnapiAvailable = nnapiAvailable,
                supportsInt8W4A16 = true,
                recommendedPowerMode = "sustained_high_performance",
            )

            // Qualcomm Snapdragon 8s Gen 3 (SM8635 / HTP v73)
            normSoc.contains("SM8635") || normSoc.contains("8S GEN 3") || normSoc.contains("CLIFFS") -> NpuProbeResult(
                vendor = NpuVendor.QUALCOMM_HEXAGON_HTP,
                htpArchLabel = "Hexagon HTP v73 (Snapdragon 8s Gen 3)",
                qnnHtpAvailable = qnnHtpAvailable,
                qnnLibraryPath = resolvedQnnPath,
                neuroPilotAvailable = neuroPilotAvailable,
                nnapiAvailable = nnapiAvailable,
                supportsInt8W4A16 = true,
                recommendedPowerMode = "sustained_high_performance",
            )

            // Qualcomm Snapdragon 8 Gen 2 (SM8550 / HTP v73)
            normSoc.contains("SM8550") || normSoc.contains("8 GEN 2") || normSoc.contains("KALAMA") ||
                qnnV73Path != null -> NpuProbeResult(
                vendor = NpuVendor.QUALCOMM_HEXAGON_HTP,
                htpArchLabel = "Hexagon HTP v73 (Snapdragon 8 Gen 2)",
                qnnHtpAvailable = qnnHtpAvailable,
                qnnLibraryPath = resolvedQnnPath,
                neuroPilotAvailable = neuroPilotAvailable,
                nnapiAvailable = nnapiAvailable,
                supportsInt8W4A16 = true,
                recommendedPowerMode = "sustained_high_performance",
            )

            // MediaTek Dimensity 9400 (MT6991 / APU 890)
            normSoc.contains("MT6991") || normSoc.contains("DIMENSITY 9400") -> NpuProbeResult(
                vendor = NpuVendor.MEDIATEK_NEUROPILOT_APU,
                htpArchLabel = "NeuroPilot APU 890 (Dimensity 9400)",
                qnnHtpAvailable = false,
                qnnLibraryPath = null,
                neuroPilotAvailable = neuroPilotAvailable,
                nnapiAvailable = nnapiAvailable,
                supportsInt8W4A16 = true,
                recommendedPowerMode = "sustained_high_performance",
            )

            // MediaTek Dimensity 9300 (MT6989 / APU 790)
            normSoc.contains("MT6989") || normSoc.contains("DIMENSITY 9300") -> NpuProbeResult(
                vendor = NpuVendor.MEDIATEK_NEUROPILOT_APU,
                htpArchLabel = "NeuroPilot APU 790 (Dimensity 9300)",
                qnnHtpAvailable = false,
                qnnLibraryPath = null,
                neuroPilotAvailable = neuroPilotAvailable,
                nnapiAvailable = nnapiAvailable,
                supportsInt8W4A16 = true,
                recommendedPowerMode = "sustained_high_performance",
            )

            // Other Qualcomm Snapdragon platforms or detected QNN runtime
            qnnHtpAvailable || normSoc.startsWith("SM8") || normSoc.startsWith("SM7") ||
                normSoc.contains("SNAPDRAGON") || normSoc.contains("QUALCOMM") || normSoc.contains("QCOM") -> NpuProbeResult(
                vendor = NpuVendor.QUALCOMM_HEXAGON_HTP,
                htpArchLabel = "Hexagon HTP (Qualcomm QNN)",
                qnnHtpAvailable = qnnHtpAvailable,
                qnnLibraryPath = resolvedQnnPath,
                neuroPilotAvailable = neuroPilotAvailable,
                nnapiAvailable = nnapiAvailable,
                supportsInt8W4A16 = qnnHtpAvailable,
                recommendedPowerMode = "balanced",
            )

            // Other MediaTek Dimensity platforms or detected NeuroPilot runtime
            neuroPilotAvailable || normSoc.startsWith("MT69") || normSoc.startsWith("MT68") ||
                normSoc.contains("DIMENSITY") || normSoc.contains("MEDIATEK") -> NpuProbeResult(
                vendor = NpuVendor.MEDIATEK_NEUROPILOT_APU,
                htpArchLabel = "MediaTek NeuroPilot APU",
                qnnHtpAvailable = false,
                qnnLibraryPath = null,
                neuroPilotAvailable = neuroPilotAvailable,
                nnapiAvailable = nnapiAvailable,
                supportsInt8W4A16 = neuroPilotAvailable,
                recommendedPowerMode = "balanced",
            )

            // Google Tensor TPU
            edgeTpuPath != null || normSoc.contains("TENSOR") || normSoc.contains("GS101") ||
                normSoc.contains("GS201") || normSoc.contains("ZUMA") -> NpuProbeResult(
                vendor = NpuVendor.GOOGLE_TENSOR_TPU,
                htpArchLabel = "Google Tensor Edge TPU",
                qnnHtpAvailable = false,
                qnnLibraryPath = null,
                neuroPilotAvailable = false,
                nnapiAvailable = nnapiAvailable,
                supportsInt8W4A16 = true,
                recommendedPowerMode = "balanced",
            )

            // Samsung Exynos NPU
            exynosNpuPath != null || normSoc.contains("EXYNOS") || normSoc.contains("S5E99") -> NpuProbeResult(
                vendor = NpuVendor.SAMSUNG_EXYNOS_NPU,
                htpArchLabel = "Samsung Exynos NPU",
                qnnHtpAvailable = false,
                qnnLibraryPath = null,
                neuroPilotAvailable = false,
                nnapiAvailable = nnapiAvailable,
                supportsInt8W4A16 = true,
                recommendedPowerMode = "balanced",
            )

            // Generic Android NNAPI delegate
            nnapiAvailable -> NpuProbeResult(
                vendor = NpuVendor.GENERIC_NNAPI,
                htpArchLabel = "Android NNAPI Delegate",
                qnnHtpAvailable = false,
                qnnLibraryPath = null,
                neuroPilotAvailable = false,
                nnapiAvailable = true,
                supportsInt8W4A16 = false,
                recommendedPowerMode = "balanced",
            )

            else -> NpuProbeResult(
                vendor = NpuVendor.NONE,
                htpArchLabel = "CPU/GPU Only (No Dedicated NPU)",
                qnnHtpAvailable = false,
                qnnLibraryPath = null,
                neuroPilotAvailable = false,
                nnapiAvailable = false,
                supportsInt8W4A16 = false,
                recommendedPowerMode = "low_power_saver",
            )
        }
    }

    /**
     * Reads `/sys/devices/system/cpu/cpu[0..N]/cpufreq/cpuinfo_max_freq` safely (with graceful fallback
     * if SELinux restricts sysfs reads) to classify prime, performance, and efficiency cores
     * and compute a hex `--cpu-mask` pinning decode threads onto big cores only.
     */
    fun probeCpuTopology(): CpuCoreTopology = probeCpuTopology("")

    /**
     * SoC-aware overload of [probeCpuTopology] that synthesizes the calibrated all-big-core
     * `2+3+3` Oryon topology (`5.01 / 4.03 / 3.74 GHz`) on `SM8975` / iQOO 16 if SELinux restricts
     * sysfs frequency reads.
     */
    fun probeCpuTopology(socModel: String): CpuCoreTopology {
        val availableCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(2)
        val freqMapMhz = linkedMapOf<Int, Int>()

        runCatching {
            val cpuRoot = File("/sys/devices/system/cpu")
            val cpuDirs = cpuRoot.listFiles { file ->
                file.isDirectory &&
                    file.name.startsWith("cpu") &&
                    file.name.length > 3 &&
                    file.name.drop(3).all { it.isDigit() }
            }.orEmpty()

            for (cpuDir in cpuDirs) {
                val coreId = cpuDir.name.drop(3).toIntOrNull() ?: continue
                val maxFreqKhz = readFirstReadableLong(
                    File(cpuDir, "cpufreq/cpuinfo_max_freq"),
                    File(cpuDir, "cpufreq/scaling_max_freq"),
                ) ?: continue
                val mhz = (maxFreqKhz / 1_000L).toInt()
                if (mhz in 300..7_000) {
                    freqMapMhz[coreId] = mhz
                }
            }
        }

        if (freqMapMhz.isEmpty() && availableCores >= 8 && isSm8975OrIqoo16(socModel)) {
            val syntheticSm8975 = mapOf(
                0 to 3_740, 1 to 3_740, 2 to 3_740,
                3 to 4_030, 4 to 4_030, 5 to 4_030,
                6 to 5_010, 7 to 5_010,
            )
            return classifyCoreFrequencies(syntheticSm8975, availableCores)
        }

        val discoveredCores = maxOf(availableCores, (freqMapMhz.keys.maxOrNull() ?: -1) + 1)
        return classifyCoreFrequencies(freqMapMhz, discoveredCores)
    }

    /**
     * Pure CPU core clustering helper (unit-testable on JVM without sysfs access).
     * Separates prime/performance cores from efficiency cores and generates the hex affinity mask.
     *
     * Handles all-big-core tri-cluster flagships such as **SM8975 (iQOO 16)** (`5.01 GHz x 2 Prime +
     * 4.03 GHz x 3 Perf + 3.74 GHz x 3 Perf/Mid`), where every cluster exceeds
     * [ALL_BIG_CORE_FREQ_THRESHOLD_MHZ]: all 8 cores are recognized as big cores (`0xFF`), while
     * [CpuCoreTopology.sustainedBigCoreMaskHex] reserves 2 lowest-cluster mid-perf cores (`0xFC`)
     * for Android 17 / OriginOS 7 compositor headroom during sustained multi-hour execution.
     */
    fun classifyCoreFrequencies(
        coreFreqMhz: Map<Int, Int>,
        fallbackTotalCores: Int = Runtime.getRuntime().availableProcessors().coerceAtLeast(2),
    ): CpuCoreTopology {
        val totalCores = maxOf(fallbackTotalCores.coerceAtLeast(2), (coreFreqMhz.keys.maxOrNull() ?: -1) + 1)

        if (coreFreqMhz.isEmpty()) {
            // SELinux-safe fallback assuming standard ARM64 little-first core numbering
            val (prime, perf, eff, estMaxMhz) = when {
                totalCores >= 8 -> Quad(
                    listOf(totalCores - 1),
                    ((totalCores - 4) until (totalCores - 1)).toList(),
                    (0 until (totalCores - 4)).toList(),
                    3_000,
                )
                totalCores >= 6 -> Quad(
                    listOf(totalCores - 1),
                    listOf(totalCores - 2),
                    (0 until (totalCores - 2)).toList(),
                    2_500,
                )
                else -> Quad(
                    emptyList(),
                    (0 until totalCores).toList(),
                    emptyList(),
                    2_200,
                )
            }
            val bigIds = (prime + perf).ifEmpty { (0 until totalCores).toList() }
            val maskHex = buildAffinityMaskHex(bigIds, totalCores)
            return CpuCoreTopology(
                totalCores = totalCores,
                primeCoreIds = prime,
                performanceCoreIds = perf,
                efficiencyCoreIds = eff,
                bigCoreAffinityMaskHex = maskHex,
                maxFreqMhz = estMaxMhz,
                sustainedBigCoreMaskHex = maskHex,
            )
        }

        val distinctFreqsDesc = coreFreqMhz.values.distinct().sortedDescending()
        val maxFreqMhz = distinctFreqsDesc.first()

        val prime = mutableListOf<Int>()
        val perf = mutableListOf<Int>()
        val midPerf = mutableListOf<Int>()
        val eff = mutableListOf<Int>()
        var isAllBigTriCluster = false

        when {
            distinctFreqsDesc.size >= 3 -> {
                val topFreq = distinctFreqsDesc.first()
                val lowestFreq = distinctFreqsDesc.last()
                if (lowestFreq >= ALL_BIG_CORE_FREQ_THRESHOLD_MHZ) {
                    // All-big-core tri-cluster flagship (e.g. SM8975 iQOO 16 2x 5.01 + 3x 4.03 + 3x 3.74 GHz)
                    isAllBigTriCluster = true
                    for ((coreId, freq) in coreFreqMhz.entries.sortedBy { it.key }) {
                        when (freq) {
                            topFreq -> prime += coreId
                            lowestFreq -> {
                                perf += coreId
                                midPerf += coreId
                            }
                            else -> perf += coreId
                        }
                    }
                } else {
                    for ((coreId, freq) in coreFreqMhz.entries.sortedBy { it.key }) {
                        when (freq) {
                            topFreq -> prime += coreId
                            lowestFreq -> eff += coreId
                            else -> perf += coreId
                        }
                    }
                }
            }
            distinctFreqsDesc.size == 2 -> {
                val topFreq = distinctFreqsDesc[0]
                val lowerFreq = distinctFreqsDesc[1]
                val topCores = coreFreqMhz.filterValues { it == topFreq }.keys.sorted()
                val lowerCores = coreFreqMhz.filterValues { it == lowerFreq }.keys.sorted()
                if (lowerFreq >= ALL_BIG_CORE_FREQ_THRESHOLD_MHZ) {
                    // All-big-core dual-cluster flagship (e.g. Snapdragon 8 Elite 2+6 Oryon, SM8850)
                    prime += topCores
                    perf += lowerCores
                } else {
                    if (topCores.size <= 2) {
                        prime += topCores
                    } else {
                        perf += topCores
                    }
                    eff += lowerCores
                }
            }
            else -> {
                // Homogeneous CPU (or emulator / single-policy sysfs)
                val allIds = coreFreqMhz.keys.sorted()
                if (allIds.size <= 4) {
                    perf += allIds
                } else {
                    val splitIndex = allIds.size / 2
                    eff += allIds.subList(0, splitIndex)
                    perf += allIds.subList(splitIndex, allIds.size)
                }
            }
        }

        val bigIds = (prime + perf).distinct().sorted().ifEmpty { (0 until totalCores).toList() }
        val fullBigMaskHex = buildAffinityMaskHex(bigIds, totalCores)
        val sustainedMaskHex = if (isAllBigTriCluster && bigIds.size >= 8 && midPerf.size >= 2) {
            // Reserve the 2 lowest mid-perf cores for Android 17 / OriginOS 7 compositor & Q4 chip I/O
            val reservedForUi = midPerf.sorted().take(2).toSet()
            val sustainedIds = bigIds.filterNot { it in reservedForUi }
            buildAffinityMaskHex(sustainedIds, totalCores)
        } else {
            fullBigMaskHex
        }

        return CpuCoreTopology(
            totalCores = totalCores,
            primeCoreIds = prime.sorted(),
            performanceCoreIds = perf.sorted(),
            efficiencyCoreIds = eff.sorted(),
            bigCoreAffinityMaskHex = fullBigMaskHex,
            maxFreqMhz = maxFreqMhz,
            midPerfCoreIds = midPerf.sorted(),
            isAllBigCoreTriCluster = isAllBigTriCluster,
            sustainedBigCoreMaskHex = sustainedMaskHex,
        )
    }

    /**
     * Builds a concrete heterogeneous execution plan for LFM2.5-8B-A1B Q4_K_M MoE given live
     * hardware capabilities, telemetry, active compute tier, user accelerator preference,
     * KV-cache quantization, free RAM headroom, and optional Bypass Charging direct power state.
     */
    fun buildExecutionPlan(
        caps: HardwareCapabilities,
        telemetry: DeviceTelemetry,
        tier: ComputeTier,
        preference: AcceleratorPreference = AcceleratorPreference.AUTO_HETEROGENEOUS,
        kvQuant: KvCacheQuantType = KvCacheQuantType.Q8_0,
        freeRamMb: Long = telemetry.availableRamMb,
        npuProbe: NpuProbeResult = probeNpu(telemetry.socModel),
        cpuTopology: CpuCoreTopology = probeCpuTopology(telemetry.socModel),
        totalModelLayers: Int = LFM25_TOTAL_LAYERS,
        isBypassCharging: Boolean = telemetry.isBypassCharging,
    ): HeterogeneousExecutionPlan {
        val safeLayers = totalModelLayers.coerceAtLeast(1)
        val effectiveFreeRamMb = if (freeRamMb > 0L) freeRamMb else telemetry.availableRamMb
        val bigCoreCount = cpuTopology.bigCoreCount.coerceAtLeast(1)

        val isSm8975 = isSm8975OrIqoo16(telemetry.socModel) || npuProbe.hasElementAccelerator
        val isSm8850 = !isSm8975 && (isSm8850OrIqoo15(telemetry.socModel) || npuProbe.htpArchLabel.contains("v81", ignoreCase = true))
        val isSm8735 = !isSm8975 && !isSm8850 && isSm8735OrIqoo16s(telemetry.socModel)
        val isSm8750 = !isSm8975 && !isSm8850 && !isSm8735 &&
            (telemetry.socModel.uppercase(Locale.US).contains("SM8750") || npuProbe.htpArchLabel.contains("v79", ignoreCase = true))

        // On SM8975 all-big 2+3+3 Oryon, use 6-core sustained mask (0xFC) to leave 2x 3.74 GHz cores
        // free for Android 17 / OriginOS 7 UI during sustained/bypass runs, and full 0xFF only in turbo burst.
        val affinityMask = if (cpuTopology.isAllBigCoreTriCluster &&
            (tier != ComputeTier.TURBO_NIGHT || isBypassCharging || preference == AcceleratorPreference.ULTRA_ECO)
        ) {
            cpuTopology.sustainedBigCoreMaskHex
        } else {
            cpuTopology.bigCoreAffinityMaskHex
        }

        // Effective soft thermal throttle includes iQOO 16 8.5K VC Ice Dome & Bypass Charging thermal margin
        val baseSoftThrottleC = when {
            isSm8975 -> 40.5f
            isSm8850 || isSm8750 -> 40.0f
            else -> AdaptiveComputeOrchestrator.SOFT_THERMAL_THROTTLE_C
        }
        val effectiveSoftThrottleC = baseSoftThrottleC + if (isBypassCharging) BYPASS_CHARGING_THERMAL_BONUS_C else 0.0f

        // Suspended thermal/battery guard plan
        if (tier == ComputeTier.THERMAL_GUARD) {
            val ctx = 4_096
            val kvMb = estimateKvCacheRamMb(ctx, kvQuant)
            return HeterogeneousExecutionPlan(
                prefillBackend = "Suspended (Thermal/Battery Guard)",
                decodeBackend = "Suspended (Thermal/Battery Guard)",
                gpuOffloadLayers = 0,
                totalModelLayers = safeLayers,
                npuOffloadRatioPercent = 0,
                gpuOffloadRatioPercent = 0,
                cpuOffloadRatioPercent = 100,
                decodeThreads = 1,
                prefillBatchThreads = 1,
                cpuAffinityMaskHex = affinityMask,
                kvCacheQuant = kvQuant,
                flashAttentionEnabled = false,
                mmapEnabled = true,
                contextSizeTokens = ctx,
                batchSize = 128,
                ubatchSize = 64,
                estimatedPrefillTokPerSec = 0.0,
                estimatedDecodeTokPerSec = 0.0,
                estimatedRamFootprintMb = LFM25_WEIGHTS_RAM_MB + kvMb + 96L,
                kvCacheRamMb = kvMb,
                acceleratorPreference = preference,
                powerMode = "low_power_saver",
                cacheReuseTokens = 0,
                useAdrenoOpenClKernels = false,
                openClOnlyGpu = false,
                qnnLibraryPath = npuProbe.qnnLibraryPath,
                bypassChargingActive = isBypassCharging,
                adrenoMatrixAluEnabled = false,
                vulkan14Enabled = false,
                openCl30FpEnabled = false,
                hexagonMultiSessionDevices = null,
            )
        }

        val isQualcomm = npuProbe.vendor == NpuVendor.QUALCOMM_HEXAGON_HTP ||
            caps.hasQualcommQnnNpu ||
            caps.hasHexagonV81Npu ||
            isSm8975 || isSm8850 || isSm8735 ||
            telemetry.socModel.uppercase(Locale.US).let {
                it.contains("SM8") || it.contains("SM7") || it.contains("SNAPDRAGON") || it.contains("QCOM")
            }
        val hasQnnNpu = npuProbe.qnnHtpAvailable || ((caps.hasQualcommQnnNpu || caps.hasHexagonV81Npu) && isQualcomm)
        val hasNeuroPilot = npuProbe.neuroPilotAvailable ||
            (npuProbe.vendor == NpuVendor.MEDIATEK_NEUROPILOT_APU && (npuProbe.nnapiAvailable || caps.hasNnapi))
        val hasAnyNpu = hasQnnNpu || hasNeuroPilot ||
            (npuProbe.vendor != NpuVendor.NONE && (npuProbe.nnapiAvailable || caps.hasNnapi))
        val hasVulkan = caps.hasVulkanGpu
        val hasOpenCl = caps.hasOpenClGpu
        val hasGpu = hasVulkan || hasOpenCl

        val adrenoMatrixAluActive = (isSm8975 || caps.hasAdrenoMatrixAlu || npuProbe.hasAdrenoMatrixAlu) && hasGpu
        val vulkan14Active = hasVulkan && (isSm8975 || isSm8850 || isSm8735 || caps.hasVulkan14 || npuProbe.vulkanApiVersion == "1.4")
        val openCl30FpActive = hasOpenCl && isQualcomm && (isSm8975 || isSm8850 || isSm8735 || caps.hasOpenCl30)
        val hexagonMultiSession = if (hasQnnNpu && isQualcomm) HEXAGON_DUAL_SESSION_DEVICES else null

        // Determine context size balancing 16k LFM2.5 sweet spot with KV quant savings & RAM/thermal headroom
        val contextSizeTokens = selectContextSize(
            telemetry = telemetry,
            tier = tier,
            preference = preference,
            kvQuant = kvQuant,
            freeRamMb = effectiveFreeRamMb,
            effectiveSoftThrottleC = effectiveSoftThrottleC,
        )
        val kvCacheRamMb = estimateKvCacheRamMb(contextSizeTokens, kvQuant)
        val mmapEnabled = !(effectiveFreeRamMb >= 10_240L && tier == ComputeTier.TURBO_NIGHT && preference != AcceleratorPreference.ULTRA_ECO)
        val flashAttentionEnabled = hasGpu || caps.hasArmFp16 || caps.hasArmDotProd

        // Compute dynamic GPU layer ceiling based on free RAM and thermal tier
        val maxFeasibleGpuLayers = computeMaxGpuLayers(
            totalLayers = safeLayers,
            tier = tier,
            freeRamMb = effectiveFreeRamMb,
            kvCacheRamMb = kvCacheRamMb,
            batteryTempC = telemetry.batteryTempCelsius,
            effectiveSoftThrottleC = effectiveSoftThrottleC,
            isBypassCharging = isBypassCharging,
        )

        val npuPrefillLabel = when {
            hasQnnNpu && isSm8975 -> "Hexagon HTP v81+ Element NPU (W4A16)"
            hasQnnNpu && isSm8850 -> "Hexagon HTP v81 NPU (W4A16)"
            hasQnnNpu -> "Qualcomm QNN HTP NPU (W4A16)"
            hasNeuroPilot -> "MediaTek NeuroPilot APU (W4A16)"
            npuProbe.vendor == NpuVendor.GOOGLE_TENSOR_TPU -> "Google Tensor TPU (INT8)"
            npuProbe.vendor == NpuVendor.SAMSUNG_EXYNOS_NPU -> "Samsung Exynos NPU (INT8)"
            hasAnyNpu -> "Android NNAPI NPU"
            else -> null
        }

        val gpuPrefillLabel = when {
            adrenoMatrixAluActive && vulkan14Active && openCl30FpActive ->
                "Adreno 850 Matrix ALU (Vulkan 1.4 / OpenCL 3.0 FP)"
            adrenoMatrixAluActive && vulkan14Active ->
                "Adreno 850 Matrix ALU (Vulkan 1.4 FP16)"
            adrenoMatrixAluActive && openCl30FpActive ->
                "Adreno 850 Matrix ALU (OpenCL 3.0 FP)"
            hasVulkan && isSm8735 -> "Adreno 825 Vulkan 1.4 GPU (FP16)"
            hasVulkan && isQualcomm -> "Vulkan Adreno GPU (FP16)"
            hasVulkan -> "Vulkan Mobile GPU (FP16)"
            hasOpenCl && isQualcomm -> "OpenCL Adreno GPU (FP16)"
            hasOpenCl -> "OpenCL Mobile GPU (FP16)"
            else -> null
        }

        val gpuHybridDecodeLabel = when {
            adrenoMatrixAluActive && vulkan14Active && openCl30FpActive ->
                "Adreno 850 Matrix ALU (Vk1.4/CL3.0) + Oryon 2+3+3 Hybrid"
            adrenoMatrixAluActive && vulkan14Active ->
                "Adreno 850 Matrix ALU (Vulkan 1.4) + Oryon Hybrid"
            adrenoMatrixAluActive && openCl30FpActive ->
                "Adreno 850 Matrix ALU (OpenCL 3.0 FP) + Oryon Hybrid"
            hasVulkan && isSm8850 -> "Adreno 840 Vulkan 1.4 + Oryon Gen 5 Hybrid"
            hasVulkan && isSm8735 -> "Adreno 825 Vulkan 1.4 + Big-Core CPU Hybrid"
            hasVulkan -> "Vulkan GPU + Big-Core CPU Hybrid"
            isQualcomm -> "OpenCL Adreno GPU"
            else -> "OpenCL GPU + Big-Core CPU Hybrid"
        }

        val cpuPrefillLabel = when {
            isSm8975 -> "Oryon Gen 6 All-Big 2+3+3 CPU (i8mm/DotProd)"
            isSm8850 -> "Oryon Gen 5 Big-Core CPU (i8mm/DotProd)"
            caps.hasArmDotProd -> "ARMv9 Big-Core CPU (i8mm/DotProd)"
            else -> "ARM64 Big-Core CPU (NEON)"
        }
        val cpuDecodeLabel = when {
            isSm8975 -> "Oryon Gen 6 Prime/Perf CPU (16MB L2)"
            isSm8850 -> "Oryon Gen 5 Prime/Big-Core CPU"
            caps.hasArmDotProd -> "ARMv9 Prime/Big-Core CPU"
            else -> "ARM64 Big-Core CPU (NEON)"
        }

        val socUpper = telemetry.socModel.uppercase(Locale.US)
        val catalogProfile = SocProfileCatalog.resolveCached(telemetry.socModel)
        val flagshipDecodeBase = when {
            isSm8975 -> 62.0
            isSm8850 -> 54.0
            isSm8750 -> 42.0
            socUpper.contains("MT6991") || socUpper.contains("DIMENSITY 9400") -> 40.0
            isSm8735 -> 35.0
            socUpper.contains("SM8650") || socUpper.contains("PINEAPPLE") -> 34.0
            socUpper.contains("MT6989") || socUpper.contains("DIMENSITY 9300") -> 31.0
            socUpper.contains("SM8635") || socUpper.contains("CLIFFS") -> 26.0
            socUpper.contains("SM7675") -> 22.0
            catalogProfile != null && catalogProfile.socId != "GENERIC_8GB_ARM64" -> catalogProfile.targetDecodeTps
            else -> null
        }

        val route: RouteAllocation = when (preference) {
            AcceleratorPreference.ULTRA_ECO -> {
                if (hasAnyNpu) {
                    RouteAllocation(
                        prefillBackend = "${npuPrefillLabel ?: "NPU"} (Eco)",
                        decodeBackend = "$cpuDecodeLabel (Eco Paced)",
                        gpuLayers = 0,
                        npuPct = 35,
                        gpuPct = 0,
                        cpuPct = 65,
                        useAdrenoOpenCl = false,
                        openClOnly = false,
                        basePrefillTps = when {
                            isSm8975 -> 560.0
                            isSm8850 -> 430.0
                            hasQnnNpu -> 290.0
                            else -> 220.0
                        },
                        baseDecodeTps = when {
                            isSm8975 -> 36.0
                            isSm8850 -> 31.0
                            caps.hasArmDotProd -> 22.5
                            else -> 17.5
                        },
                    )
                } else {
                    RouteAllocation(
                        prefillBackend = "$cpuPrefillLabel (Eco)",
                        decodeBackend = "$cpuDecodeLabel (Eco Paced)",
                        gpuLayers = 0,
                        npuPct = 0,
                        gpuPct = 0,
                        cpuPct = 100,
                        useAdrenoOpenCl = false,
                        openClOnly = false,
                        basePrefillTps = if (caps.hasArmDotProd) 115.0 else 75.0,
                        baseDecodeTps = if (caps.hasArmDotProd) 21.0 else 16.0,
                    )
                }
            }

            AcceleratorPreference.BIG_CORE_CPU -> {
                RouteAllocation(
                    prefillBackend = cpuPrefillLabel,
                    decodeBackend = cpuDecodeLabel,
                    gpuLayers = 0,
                    npuPct = 0,
                    gpuPct = 0,
                    cpuPct = 100,
                    useAdrenoOpenCl = false,
                    openClOnly = false,
                    basePrefillTps = when {
                        isSm8975 -> 340.0
                        isSm8850 -> 285.0
                        isSm8735 -> 210.0
                        caps.hasArmDotProd -> 178.0
                        else -> 108.0
                    },
                    baseDecodeTps = when {
                        isSm8975 -> 51.0
                        isSm8850 -> 45.6
                        isSm8735 -> 31.5
                        caps.hasArmDotProd -> 29.8
                        else -> 22.4
                    },
                )
            }

            AcceleratorPreference.GPU_PRIORITY -> {
                if (hasGpu && maxFeasibleGpuLayers > 0) {
                    val gpuLayers = maxFeasibleGpuLayers
                    val gpuPct = ((gpuLayers * 100.0) / safeLayers).roundToInt().coerceIn(15, 92)
                    val cpuPct = 100 - gpuPct
                    val openClOnly = !hasVulkan && hasOpenCl
                    RouteAllocation(
                        prefillBackend = gpuPrefillLabel ?: cpuPrefillLabel,
                        decodeBackend = gpuHybridDecodeLabel,
                        gpuLayers = gpuLayers,
                        npuPct = 0,
                        gpuPct = gpuPct,
                        cpuPct = cpuPct,
                        useAdrenoOpenCl = isQualcomm && hasOpenCl,
                        openClOnly = openClOnly,
                        basePrefillTps = when {
                            adrenoMatrixAluActive -> 740.0
                            isSm8850 -> 520.0
                            isSm8735 -> 360.0
                            hasVulkan -> if (isQualcomm) 345.0 else 285.0
                            else -> 245.0
                        },
                        baseDecodeTps = when {
                            adrenoMatrixAluActive -> 59.5
                            isSm8850 -> 51.0
                            isSm8735 -> 34.2
                            hasVulkan -> 33.4
                            else -> 30.8
                        },
                    )
                } else {
                    RouteAllocation(
                        prefillBackend = cpuPrefillLabel,
                        decodeBackend = cpuDecodeLabel,
                        gpuLayers = 0,
                        npuPct = 0,
                        gpuPct = 0,
                        cpuPct = 100,
                        useAdrenoOpenCl = false,
                        openClOnly = false,
                        basePrefillTps = if (caps.hasArmDotProd) 172.0 else 105.0,
                        baseDecodeTps = if (caps.hasArmDotProd) 29.2 else 22.0,
                    )
                }
            }

            AcceleratorPreference.NPU_PRIORITY -> {
                if (hasAnyNpu) {
                    val gpuLayers = if (hasGpu && (tier == ComputeTier.TURBO_NIGHT || isBypassCharging)) {
                        (maxFeasibleGpuLayers / 3).coerceIn(0, safeLayers / 3)
                    } else {
                        0
                    }
                    val gpuPct = if (gpuLayers > 0) 15 else 0
                    val npuPct = if (hasQnnNpu || hasNeuroPilot) (75 - gpuPct) else (60 - gpuPct)
                    val cpuPct = 100 - npuPct - gpuPct
                    RouteAllocation(
                        prefillBackend = npuPrefillLabel ?: cpuPrefillLabel,
                        decodeBackend = when {
                            gpuLayers > 0 -> gpuHybridDecodeLabel
                            npuProbe.supportsInt8W4A16 -> "NPU HTP + Big-Core CPU Hybrid"
                            else -> cpuDecodeLabel
                        },
                        gpuLayers = gpuLayers,
                        npuPct = npuPct,
                        gpuPct = gpuPct,
                        cpuPct = cpuPct,
                        useAdrenoOpenCl = isQualcomm && (!hasVulkan || adrenoMatrixAluActive) && hasOpenCl && gpuLayers > 0,
                        openClOnly = !hasVulkan && hasOpenCl && gpuLayers > 0,
                        basePrefillTps = estimateNpuBasePrefillTps(npuProbe),
                        baseDecodeTps = flagshipDecodeBase
                            ?: if (hasQnnNpu || hasNeuroPilot) 34.5 else 30.5,
                    )
                } else if (hasGpu && maxFeasibleGpuLayers > 0) {
                    val gpuLayers = (maxFeasibleGpuLayers * 0.75).roundToInt().coerceIn(1, safeLayers)
                    val gpuPct = ((gpuLayers * 100.0) / safeLayers).roundToInt().coerceIn(20, 80)
                    RouteAllocation(
                        prefillBackend = gpuPrefillLabel ?: cpuPrefillLabel,
                        decodeBackend = gpuHybridDecodeLabel,
                        gpuLayers = gpuLayers,
                        npuPct = 0,
                        gpuPct = gpuPct,
                        cpuPct = 100 - gpuPct,
                        useAdrenoOpenCl = isQualcomm && hasOpenCl,
                        openClOnly = !hasVulkan && hasOpenCl,
                        basePrefillTps = if (adrenoMatrixAluActive) 700.0 else 310.0,
                        baseDecodeTps = if (adrenoMatrixAluActive) 58.0 else 32.0,
                    )
                } else {
                    RouteAllocation(
                        prefillBackend = cpuPrefillLabel,
                        decodeBackend = cpuDecodeLabel,
                        gpuLayers = 0,
                        npuPct = 0,
                        gpuPct = 0,
                        cpuPct = 100,
                        useAdrenoOpenCl = false,
                        openClOnly = false,
                        basePrefillTps = if (caps.hasArmDotProd) 175.0 else 105.0,
                        baseDecodeTps = if (caps.hasArmDotProd) 29.5 else 22.0,
                    )
                }
            }

            AcceleratorPreference.AUTO_HETEROGENEOUS -> {
                when {
                    hasAnyNpu && hasGpu && maxFeasibleGpuLayers > 0 -> {
                        val targetGpuScale = when {
                            tier == ComputeTier.TURBO_NIGHT -> if (adrenoMatrixAluActive) 0.85 else 0.75
                            isBypassCharging && tier == ComputeTier.BALANCED_NIGHT -> 0.70
                            tier == ComputeTier.BALANCED_NIGHT -> 0.55
                            tier == ComputeTier.ECO_CONSOLIDATION -> 0.30
                            else -> 0.0
                        }
                        val gpuLayers = (maxFeasibleGpuLayers * targetGpuScale).roundToInt().coerceIn(0, safeLayers)
                        val npuPct = when {
                            hasQnnNpu || hasNeuroPilot -> 45
                            else -> 35
                        }
                        val gpuPct = if (gpuLayers > 0) {
                            ((gpuLayers * 100.0) / safeLayers).roundToInt().coerceIn(15, 45)
                        } else {
                            0
                        }
                        val rawCpuPct = (100 - npuPct - gpuPct).coerceAtLeast(10)
                        val normalizedGpuPct = (100 - npuPct - rawCpuPct).coerceAtLeast(0)
                        val normalizedCpuPct = 100 - npuPct - normalizedGpuPct
                        val openClOnly = !hasVulkan && hasOpenCl
                        RouteAllocation(
                            prefillBackend = npuPrefillLabel ?: cpuPrefillLabel,
                            decodeBackend = if (gpuLayers > 0) gpuHybridDecodeLabel else cpuDecodeLabel,
                            gpuLayers = gpuLayers,
                            npuPct = npuPct,
                            gpuPct = normalizedGpuPct,
                            cpuPct = normalizedCpuPct,
                            useAdrenoOpenCl = isQualcomm && hasOpenCl && gpuLayers > 0,
                            openClOnly = openClOnly && gpuLayers > 0,
                            basePrefillTps = estimateNpuBasePrefillTps(npuProbe),
                            baseDecodeTps = flagshipDecodeBase
                                ?: if (hasQnnNpu || hasNeuroPilot) 35.6 else 32.8,
                        )
                    }

                    hasAnyNpu -> {
                        val npuPct = if (hasQnnNpu || hasNeuroPilot) 55 else 40
                        RouteAllocation(
                            prefillBackend = npuPrefillLabel ?: cpuPrefillLabel,
                            decodeBackend = cpuDecodeLabel,
                            gpuLayers = 0,
                            npuPct = npuPct,
                            gpuPct = 0,
                            cpuPct = 100 - npuPct,
                            useAdrenoOpenCl = false,
                            openClOnly = false,
                            basePrefillTps = estimateNpuBasePrefillTps(npuProbe),
                            baseDecodeTps = when {
                                isSm8975 -> 56.0
                                isSm8850 -> 49.0
                                caps.hasArmDotProd -> 31.4
                                else -> 25.0
                            },
                        )
                    }

                    hasGpu && maxFeasibleGpuLayers > 0 -> {
                        val targetGpuScale = when (tier) {
                            ComputeTier.TURBO_NIGHT -> 0.85
                            ComputeTier.BALANCED_NIGHT -> 0.60
                            ComputeTier.ECO_CONSOLIDATION -> 0.35
                            ComputeTier.THERMAL_GUARD -> 0.0
                        }
                        val gpuLayers = (maxFeasibleGpuLayers * targetGpuScale).roundToInt().coerceIn(0, safeLayers)
                        val gpuPct = if (gpuLayers > 0) {
                            ((gpuLayers * 100.0) / safeLayers).roundToInt().coerceIn(15, 85)
                        } else {
                            0
                        }
                        val openClOnly = !hasVulkan && hasOpenCl
                        RouteAllocation(
                            prefillBackend = gpuPrefillLabel ?: cpuPrefillLabel,
                            decodeBackend = if (gpuLayers > 0) gpuHybridDecodeLabel else cpuDecodeLabel,
                            gpuLayers = gpuLayers,
                            npuPct = 0,
                            gpuPct = gpuPct,
                            cpuPct = 100 - gpuPct,
                            useAdrenoOpenCl = isQualcomm && hasOpenCl && gpuLayers > 0,
                            openClOnly = openClOnly && gpuLayers > 0,
                            basePrefillTps = when {
                                adrenoMatrixAluActive -> 710.0
                                hasVulkan -> if (isQualcomm) 330.0 else 275.0
                                else -> 235.0
                            },
                            baseDecodeTps = when {
                                adrenoMatrixAluActive -> 58.5
                                isSm8850 -> 50.0
                                isSm8735 -> 33.8
                                hasVulkan -> 32.6
                                else -> 30.2
                            },
                        )
                    }

                    else -> RouteAllocation(
                        prefillBackend = cpuPrefillLabel,
                        decodeBackend = cpuDecodeLabel,
                        gpuLayers = 0,
                        npuPct = 0,
                        gpuPct = 0,
                        cpuPct = 100,
                        useAdrenoOpenCl = false,
                        openClOnly = false,
                        basePrefillTps = if (caps.hasArmDotProd) 176.0 else 108.0,
                        baseDecodeTps = if (caps.hasArmDotProd) 29.6 else 22.2,
                    )
                }
            }
        }

        // Thread sizing pinned strictly inside Prime + Performance cores (never spilling onto E-cores)
        val maxSustainedDecodeThreads = when {
            cpuTopology.isAllBigCoreTriCluster || isSm8975 || isSm8850 -> 6
            isSm8735 -> 5
            else -> 4
        }
        val maxTurboPrefillThreads = if (cpuTopology.isAllBigCoreTriCluster || isSm8975 || isSm8850) 8 else 6

        val decodeThreads = when {
            preference == AcceleratorPreference.ULTRA_ECO -> 2.coerceAtMost(bigCoreCount)
            tier == ComputeTier.TURBO_NIGHT -> bigCoreCount.coerceIn(1, maxSustainedDecodeThreads)
            tier == ComputeTier.BALANCED_NIGHT -> bigCoreCount.coerceIn(1, if (isBypassCharging) maxSustainedDecodeThreads else 4)
            else -> 2.coerceAtMost(bigCoreCount)
        }
        val prefillBatchThreads = when {
            preference == AcceleratorPreference.ULTRA_ECO -> 2.coerceAtMost(bigCoreCount)
            tier == ComputeTier.TURBO_NIGHT -> bigCoreCount.coerceIn(1, maxTurboPrefillThreads)
            tier == ComputeTier.BALANCED_NIGHT -> bigCoreCount.coerceIn(1, if (isBypassCharging) 6 else 4)
            else -> bigCoreCount.coerceIn(1, 3)
        }

        val (batchSize, ubatchSize) = when {
            preference == AcceleratorPreference.ULTRA_ECO -> 256 to 64
            (tier == ComputeTier.TURBO_NIGHT || isBypassCharging) && (route.npuPct > 0 || route.gpuLayers >= safeLayers / 2) -> 1_024 to 256
            tier == ComputeTier.TURBO_NIGHT -> 512 to 256
            tier == ComputeTier.BALANCED_NIGHT -> 512 to 128
            else -> 256 to 64
        }

        // Thermal, power, context-window, and KV-cache bandwidth scaling for throughput estimates
        val effectiveHardCutoffC = AdaptiveComputeOrchestrator.effectiveHardCutoffCelsius(telemetry)
        val heavyThrottleC = minOf(effectiveSoftThrottleC + 2.0f, effectiveHardCutoffC - 0.5f)
        val tempFinite = telemetry.batteryTempCelsius.isFinite()
        val thermalFactor = when {
            !tempFinite ||
                telemetry.batteryTempCelsius >= heavyThrottleC ||
                telemetry.thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE -> 0.76
            telemetry.batteryTempCelsius >= effectiveSoftThrottleC -> 0.86
            telemetry.batteryTempCelsius >= effectiveSoftThrottleC - 2.0f -> 0.94
            else -> 1.0
        }
        val powerFactor = when {
            preference == AcceleratorPreference.ULTRA_ECO -> 0.78
            telemetry.isPowerSaveMode -> 0.82
            !telemetry.isCharging && !isBypassCharging &&
                (!telemetry.batteryPercent.isFinite() || telemetry.batteryPercent < 25f) -> 0.88
            else -> 1.0
        }
        val kvBandwidthBoost = when (kvQuant) {
            KvCacheQuantType.FP16 -> 1.00
            KvCacheQuantType.Q8_0 -> 1.04
            KvCacheQuantType.Q4_0 -> 1.08
        }
        val contextScaling = if (contextSizeTokens > LFM25_OPTIMAL_CONTEXT_TOKENS) {
            val overflowRatio = ((contextSizeTokens - LFM25_OPTIMAL_CONTEXT_TOKENS).toDouble() /
                LFM25_OPTIMAL_CONTEXT_TOKENS.toDouble()).coerceIn(0.0, 1.5)
            (1.0 - 0.30 * overflowRatio).coerceAtLeast(0.55)
        } else {
            1.0
        }

        val estPrefillTps = roundOneDecimal((route.basePrefillTps * thermalFactor * powerFactor).coerceAtLeast(18.0))
        val estDecodeTps = roundOneDecimal((route.baseDecodeTps * thermalFactor * powerFactor * kvBandwidthBoost * contextScaling).coerceAtLeast(6.0))

        // GPU offload adds minor Vulkan/OpenCL staging buffers (~4 MB per offloaded layer)
        val gpuStagingMb = route.gpuLayers * 4L
        val totalRamFootprintMb = LFM25_WEIGHTS_RAM_MB + kvCacheRamMb + LFM25_COMPUTE_SCRATCH_MB + gpuStagingMb

        val powerMode = when {
            preference == AcceleratorPreference.ULTRA_ECO -> "low_power_saver"
            tier == ComputeTier.ECO_CONSOLIDATION -> "power_saver"
            isBypassCharging && telemetry.batteryTempCelsius < effectiveSoftThrottleC -> "sustained_high_performance"
            tier == ComputeTier.BALANCED_NIGHT -> "balanced"
            telemetry.batteryTempCelsius >= effectiveSoftThrottleC -> "balanced"
            else -> npuProbe.recommendedPowerMode
        }

        return HeterogeneousExecutionPlan(
            prefillBackend = route.prefillBackend,
            decodeBackend = route.decodeBackend,
            gpuOffloadLayers = route.gpuLayers,
            totalModelLayers = safeLayers,
            npuOffloadRatioPercent = route.npuPct,
            gpuOffloadRatioPercent = route.gpuPct,
            cpuOffloadRatioPercent = route.cpuPct,
            decodeThreads = decodeThreads,
            prefillBatchThreads = prefillBatchThreads,
            cpuAffinityMaskHex = affinityMask,
            kvCacheQuant = kvQuant,
            flashAttentionEnabled = flashAttentionEnabled,
            mmapEnabled = mmapEnabled,
            contextSizeTokens = contextSizeTokens,
            batchSize = batchSize,
            ubatchSize = ubatchSize,
            estimatedPrefillTokPerSec = estPrefillTps,
            estimatedDecodeTokPerSec = estDecodeTps,
            estimatedRamFootprintMb = totalRamFootprintMb,
            kvCacheRamMb = kvCacheRamMb,
            acceleratorPreference = preference,
            powerMode = powerMode,
            cacheReuseTokens = if (contextSizeTokens >= 8_192) 256 else 128,
            useAdrenoOpenClKernels = route.useAdrenoOpenCl,
            openClOnlyGpu = route.openClOnly,
            qnnLibraryPath = npuProbe.qnnLibraryPath,
            bypassChargingActive = isBypassCharging,
            adrenoMatrixAluEnabled = adrenoMatrixAluActive && route.gpuLayers > 0,
            vulkan14Enabled = vulkan14Active && route.gpuLayers > 0 && !route.openClOnly,
            openCl30FpEnabled = openCl30FpActive && route.gpuLayers > 0 && route.useAdrenoOpenCl,
            hexagonMultiSessionDevices = hexagonMultiSession,
        )
    }

    /**
     * Pure zero-I/O baseline plan used for initial [kotlinx.coroutines.flow.StateFlow] state before
     * the first live `evaluate()` call runs on device.
     */
    fun defaultExecutionPlan(): HeterogeneousExecutionPlan {
        val kvMb = estimateKvCacheRamMb(LFM25_OPTIMAL_CONTEXT_TOKENS, KvCacheQuantType.Q8_0)
        return HeterogeneousExecutionPlan(
            prefillBackend = "ARMv9 Big-Core CPU (i8mm/DotProd)",
            decodeBackend = "ARMv9 Prime/Big-Core CPU",
            gpuOffloadLayers = 0,
            totalModelLayers = LFM25_TOTAL_LAYERS,
            npuOffloadRatioPercent = 0,
            gpuOffloadRatioPercent = 0,
            cpuOffloadRatioPercent = 100,
            decodeThreads = 4,
            prefillBatchThreads = 4,
            cpuAffinityMaskHex = "0xF0",
            kvCacheQuant = KvCacheQuantType.Q8_0,
            flashAttentionEnabled = true,
            mmapEnabled = true,
            contextSizeTokens = LFM25_OPTIMAL_CONTEXT_TOKENS,
            batchSize = 512,
            ubatchSize = 256,
            estimatedPrefillTokPerSec = 176.0,
            estimatedDecodeTokPerSec = 30.8,
            estimatedRamFootprintMb = LFM25_WEIGHTS_RAM_MB + kvMb + LFM25_COMPUTE_SCRATCH_MB,
            kvCacheRamMb = kvMb,
            acceleratorPreference = AcceleratorPreference.AUTO_HETEROGENEOUS,
            powerMode = "balanced",
        )
    }

    internal fun estimateKvCacheRamMb(contextSizeTokens: Int, kvQuant: KvCacheQuantType): Long {
        val catalogSpec = SocProfileCatalog.currentOrNull()?.flagshipModelSpec
        if (catalogSpec != null) {
            return catalogSpec.estimateKvCacheRamMb(contextSizeTokens, kvQuant)
        }
        val safeCtx = contextSizeTokens.coerceAtLeast(512).toLong()
        val bytesPerTok = when (kvQuant) {
            KvCacheQuantType.FP16 -> LFM25_KV_BYTES_PER_TOKEN_FP16.toLong()
            KvCacheQuantType.Q8_0 -> LFM25_KV_BYTES_PER_TOKEN_Q8_0.toLong()
            KvCacheQuantType.Q4_0 -> LFM25_KV_BYTES_PER_TOKEN_Q4_0.toLong()
        }
        val kvMb = (safeCtx * bytesPerTok + (1024L * 1024L - 1L)) / (1024L * 1024L)
        return (kvMb + LFM25_CONV_STATE_MB).coerceAtLeast(8L)
    }

    private fun selectContextSize(
        telemetry: DeviceTelemetry,
        tier: ComputeTier,
        preference: AcceleratorPreference,
        kvQuant: KvCacheQuantType,
        freeRamMb: Long,
        effectiveSoftThrottleC: Float = AdaptiveComputeOrchestrator.SOFT_THERMAL_THROTTLE_C,
    ): Int {
        if (preference == AcceleratorPreference.ULTRA_ECO) {
            return if (freeRamMb in 1L until 3_072L) 4_096 else 8_192
        }
        val warmOrThrottled = !telemetry.batteryTempCelsius.isFinite() ||
            telemetry.batteryTempCelsius >= effectiveSoftThrottleC ||
            telemetry.thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE

        val ramThresholdFor16kMb = when (kvQuant) {
            KvCacheQuantType.FP16 -> 5_400L
            KvCacheQuantType.Q8_0 -> 4_500L
            KvCacheQuantType.Q4_0 -> 4_000L
        }

        return when {
            freeRamMb in 1L until 2_400L -> 4_096
            freeRamMb in 2_400L until 3_500L -> 8_192
            warmOrThrottled -> 12_288
            freeRamMb in 1L until ramThresholdFor16kMb -> 12_288
            tier == ComputeTier.ECO_CONSOLIDATION && freeRamMb in 1L until 4_200L -> 12_288
            else -> LFM25_OPTIMAL_CONTEXT_TOKENS
        }
    }

    private fun computeMaxGpuLayers(
        totalLayers: Int,
        tier: ComputeTier,
        freeRamMb: Long,
        kvCacheRamMb: Long,
        batteryTempC: Float,
        effectiveSoftThrottleC: Float = AdaptiveComputeOrchestrator.SOFT_THERMAL_THROTTLE_C,
        isBypassCharging: Boolean = false,
    ): Int {
        val ramScaledLayers = when {
            freeRamMb <= 0L -> (totalLayers * 0.75).roundToInt() // Unknown RAM (headless/test default)
            freeRamMb >= 6_144L + (kvCacheRamMb / 2L) -> totalLayers
            freeRamMb >= 5_120L -> (totalLayers * 0.75).roundToInt()
            freeRamMb >= 4_096L -> (totalLayers * 0.50).roundToInt()
            freeRamMb >= 3_072L -> (totalLayers * 0.25).roundToInt()
            else -> 0
        }
        val heavyCapC = minOf(effectiveSoftThrottleC + 2.0f, AdaptiveComputeOrchestrator.SM8975_HARD_THERMAL_CUTOFF_C - 0.5f)
        val thermalCap = when {
            tier == ComputeTier.THERMAL_GUARD || !batteryTempC.isFinite() -> 0
            batteryTempC >= heavyCapC -> (totalLayers * 0.25).roundToInt()
            batteryTempC >= effectiveSoftThrottleC -> (totalLayers * 0.50).roundToInt()
            tier == ComputeTier.ECO_CONSOLIDATION -> (totalLayers * 0.35).roundToInt()
            tier == ComputeTier.BALANCED_NIGHT -> (totalLayers * if (isBypassCharging) 0.80 else 0.67).roundToInt()
            else -> totalLayers
        }
        return minOf(ramScaledLayers, thermalCap).coerceIn(0, totalLayers)
    }

    private fun estimateNpuBasePrefillTps(npuProbe: NpuProbeResult): Double = when (npuProbe.vendor) {
        NpuVendor.QUALCOMM_HEXAGON_HTP -> when {
            npuProbe.hasElementAccelerator || npuProbe.htpArchLabel.contains("v81+", ignoreCase = true) -> 1_180.0
            npuProbe.htpArchLabel.contains("v81", ignoreCase = true) -> 890.0
            npuProbe.htpArchLabel.contains("8s Gen 4", ignoreCase = true) -> 480.0
            npuProbe.htpArchLabel.contains("v79", ignoreCase = true) -> 650.0
            npuProbe.htpArchLabel.contains("v75", ignoreCase = true) -> 520.0
            npuProbe.htpArchLabel.contains("v73", ignoreCase = true) -> 430.0
            else -> 390.0
        }
        NpuVendor.MEDIATEK_NEUROPILOT_APU -> when {
            npuProbe.htpArchLabel.contains("890") -> 580.0
            npuProbe.htpArchLabel.contains("790") -> 460.0
            else -> 380.0
        }
        NpuVendor.GOOGLE_TENSOR_TPU -> 340.0
        NpuVendor.SAMSUNG_EXYNOS_NPU -> 330.0
        NpuVendor.GENERIC_NNAPI -> 260.0
        NpuVendor.NONE -> 175.0
    }

    private fun buildAffinityMaskHex(coreIds: List<Int>, totalCores: Int): String {
        var mask = 0L
        for (id in coreIds) {
            if (id in 0..62) {
                mask = mask or (1L shl id)
            }
        }
        if (mask == 0L) {
            val capped = totalCores.coerceIn(1, 62)
            mask = (1L shl capped) - 1L
        }
        return "0x${mask.toString(16).uppercase(Locale.US)}"
    }

    private fun readFirstReadableLong(vararg files: File): Long? {
        for (file in files) {
            val parsed = runCatching {
                if (file.canRead()) file.readText().trim().toLongOrNull() else null
            }.getOrNull()
            if (parsed != null && parsed > 0L) return parsed
        }
        return null
    }

    private fun roundOneDecimal(value: Double): Double =
        if (!value.isFinite()) 0.0 else (value.coerceIn(-1e7, 1e7) * 10.0).roundToInt() / 10.0

    private data class RouteAllocation(
        val prefillBackend: String,
        val decodeBackend: String,
        val gpuLayers: Int,
        val npuPct: Int,
        val gpuPct: Int,
        val cpuPct: Int,
        val useAdrenoOpenCl: Boolean,
        val openClOnly: Boolean,
        val basePrefillTps: Double,
        val baseDecodeTps: Double,
    )

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}
