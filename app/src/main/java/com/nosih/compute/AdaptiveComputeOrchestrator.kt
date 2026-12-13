/**
 * NOSIH Adaptive Compute Orchestrator & Live Telemetry Governance Engine.
 *
 * Probes Android NPU/GPU/CPU silicon capabilities (including Qualcomm Hexagon v81+/v79/v75/v73,
 * Adreno 850 Matrix ALU + Vulkan 1.4 / OpenCL 3.0 FP, MediaTek NeuroPilot, and ARMv9/Oryon
 * ISA extensions), monitors live BatteryManager power & Bypass Charging state, PowerManager
 * thermal status, chassis/battery temperature, and ActivityManager RAM headroom, and synthesizes
 * concrete [ComputeDecision], [HeterogeneousExecutionPlan], and [TelemetryHudState] snapshots.
 *
 * Calibrated for flagship iQOO 16 (`SM8975`, 8.5K VC Ice Dome Cooling, Bypass Charging, Android 17),
 * iQOO 15 (`SM8850`, 8K VC Cooling), iQOO 16s (`SM8735`, 7,650 mAh), iQOO 13 (`SM8750`), and
 * broad 8 GB-16 GB ARM64 Android handsets.
 */
package com.nosih.compute

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import com.nosih.llm.LlmModelProfile
import com.nosih.llm.NosihModelEcosystem
import com.nosih.mft.NosihFineTuner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.util.Locale
import kotlin.math.abs

/**
 * Hardware-aware execution tier computed from live thermal, battery, charging/bypass, and memory state.
 * Designed for flagship Snapdragon / iQOO devices as well as constrained mid-range hardware.
 */
enum class ComputeTier(
    val displayName: String,
    val maxLoraRank: Int,
    val maxNightSteps: Int,
    val maxSeqLen: Int,
    val allowLoraTraining: Boolean,
    val preferredBackend: String,
) {
    /** Plugged in (or Bypass Charging), cool, plenty of RAM: full NPU/GPU + C++17 LoRA rank-8 overnight fine-tuning. */
    TURBO_NIGHT(
        displayName = "Turbo Night (LoRA r=8)",
        maxLoraRank = 8,
        maxNightSteps = 24,
        maxSeqLen = 128,
        allowLoraTraining = true,
        preferredBackend = "QNN-NPU/Vulkan",
    ),

    /** Charging/Bypass or warm: rank-4 LoRA with aggressive PowerMonitor sleep throttling. */
    BALANCED_NIGHT(
        displayName = "Balanced Night (LoRA r=4)",
        maxLoraRank = 4,
        maxNightSteps = 12,
        maxSeqLen = 96,
        allowLoraTraining = true,
        preferredBackend = "CPU-NEON-Throttled",
    ),

    /** On battery or moderately warm: KG consolidation + embedding refresh only, skip LoRA backprop. */
    ECO_CONSOLIDATION(
        displayName = "Eco Consolidation (KG Only)",
        maxLoraRank = 0,
        maxNightSteps = 0,
        maxSeqLen = 64,
        allowLoraTraining = false,
        preferredBackend = "CPU-Little",
    ),

    /** Critical thermal status or low battery: defer all heavy training & inference immediately. */
    THERMAL_GUARD(
        displayName = "Thermal Guard (Deferred)",
        maxLoraRank = 0,
        maxNightSteps = 0,
        maxSeqLen = 0,
        allowLoraTraining = false,
        preferredBackend = "Suspended",
    ),
}

data class HardwareCapabilities(
    val hasQualcommQnnNpu: Boolean,
    val hasNnapi: Boolean,
    val hasVulkanGpu: Boolean,
    val hasOpenClGpu: Boolean,
    val hasArmDotProd: Boolean,
    val hasArmFp16: Boolean,
    val cpuCores: Int,
    val hasHexagonV81Npu: Boolean = false,
    val hasAdrenoMatrixAlu: Boolean = false,
    val hasVulkan14: Boolean = false,
    val hasOpenCl30: Boolean = false,
) {
    fun selectAccelerator(tier: ComputeTier): String = when (tier) {
        ComputeTier.THERMAL_GUARD -> "Suspended"
        ComputeTier.ECO_CONSOLIDATION -> if (hasArmDotProd) "CPU-Little (NEON)" else "CPU-Little"
        ComputeTier.BALANCED_NIGHT -> when {
            hasAdrenoMatrixAlu && hasVulkan14 -> "Adreno 850 (Vk1.4/CL3.0)"
            hasVulkanGpu -> "Vulkan-GPU / CPU"
            hasArmDotProd -> "ARMv8.2-DotProd"
            else -> "CPU-FP32"
        }
        ComputeTier.TURBO_NIGHT -> when {
            hasHexagonV81Npu && hasAdrenoMatrixAlu -> "Hexagon v81+ Element / Adreno 850"
            hasHexagonV81Npu -> "Hexagon-QNN v81 NPU"
            hasQualcommQnnNpu -> "Hexagon-QNN NPU"
            hasNnapi -> "NNAPI-NPU"
            hasVulkanGpu -> "Vulkan-GPU"
            hasOpenClGpu -> "OpenCL-GPU"
            hasArmDotProd -> "ARMv8.2-DotProd"
            else -> "CPU-FP32"
        }
    }
}

data class DeviceTelemetry(
    val batteryPercent: Float,
    val isCharging: Boolean,
    val batteryTempCelsius: Float,
    val thermalStatus: Int,
    val availableRamMb: Long,
    val totalRamMb: Long,
    val isPowerSaveMode: Boolean,
    val socModel: String,
    val timestampMs: Long,
    val isPluggedIn: Boolean = isCharging,
    val isBypassCharging: Boolean = false,
)

data class ComputeDecision(
    val tier: ComputeTier,
    val reason: String,
    val telemetry: DeviceTelemetry,
    val powerPolicy: NosihFineTuner.PowerPolicyConfig,
    val recommendedThreads: Int,
    val activeAccelerator: String,
    val activeModelProfile: String = AdaptiveComputeOrchestrator.DEFAULT_ACTIVE_MODEL_PROFILE,
    val moeActiveParamsLabel: String = AdaptiveComputeOrchestrator.DEFAULT_MOE_ACTIVE_PARAMS_LABEL,
    val estimatedDecodeTokPerSec: Double = AdaptiveComputeOrchestrator.DEFAULT_ESTIMATED_DECODE_TPS,
    val contextWindowLimit: Int = AdaptiveComputeOrchestrator.OPTIMAL_CONTEXT_WINDOW_TOKENS,
    val allowHeavyInference: Boolean = tier != ComputeTier.THERMAL_GUARD,
    val ramHeadroomOkForFlagship: Boolean = true,
    val isBypassCharging: Boolean = telemetry.isBypassCharging,
    val sustainedRunReady: Boolean = telemetry.isBypassCharging && tier != ComputeTier.THERMAL_GUARD,
)

/** Live state rendered in the Chat Screen Telemetry HUD and NOSIH Intelligence Hub. */
data class TelemetryHudState(
    val computeTier: ComputeTier = ComputeTier.ECO_CONSOLIDATION,
    val activeAccelerator: String = "CPU-NEON",
    val socModel: String = "Android",
    val batteryPercent: Int = 80,
    val isCharging: Boolean = false,
    val tempCelsius: Float = 32.0f,
    val availableRamMb: Long = 2048L,
    val totalRamMb: Long = 8192L,
    val tokensPerSec: Double = 0.0,
    val lastTtftMs: Double = 0.0,
    val activeLoraAdapter: String = "base",
    val engineLabel: String = "LFM2.5-8B-A1B Q4_K_M MoE",
    val localOnlyEnforced: Boolean = true,
    val updatedAtMs: Long = 0L,
    val activeModelProfile: String = AdaptiveComputeOrchestrator.DEFAULT_ACTIVE_MODEL_PROFILE,
    val moeActiveParamsLabel: String = AdaptiveComputeOrchestrator.DEFAULT_MOE_ACTIVE_PARAMS_LABEL,
    val estimatedDecodeTokPerSec: Double = AdaptiveComputeOrchestrator.DEFAULT_ESTIMATED_DECODE_TPS,
    val contextWindowLimit: Int = AdaptiveComputeOrchestrator.OPTIMAL_CONTEXT_WINDOW_TOKENS,
    val lastPromptTokens: Int = 0,
    val contextCompressionActive: Boolean = false,
    val inferencePausedByThermal: Boolean = false,
    val ramHeadroomStatus: String = "Flagship 8GB+ MoE Ready",
    val prefillBackend: String = "ARMv9 Big-Core CPU (i8mm/DotProd)",
    val decodeBackend: String = "ARMv9 Prime/Big-Core CPU",
    val gpuOffloadPercent: Int = 0,
    val kvCacheQuantLabel: String = KvCacheQuantType.Q8_0.label,
    val bigCoreCount: Int = 4,
    val estimatedPrefillTokPerSec: Double = 176.0,
    val isBypassCharging: Boolean = false,
    val sustainedRunReady: Boolean = false,
    val flagshipCoolingClass: String = "Standard",
)

/**
 * NOSIH Adaptive Compute Orchestrator.
 * Probes device NPU/GPU/CPU capabilities, inspects Android BatteryManager (including Bypass Charging
 * direct power supply on iQOO 16), PowerManager thermal status, skin/battery thermal zones, and
 * ActivityManager memory info, manages the flagship **LFM2.5-8B-A1B Q4_K_M MoE** (`1.5B / 8.3B`,
 * 16k optimal ctx) execution envelope, enforces thermal/battery-aware pauses for heavy training &
 * inference, synthesizes live [HeterogeneousExecutionPlan] schedules via [NpuAcceleratorBackend],
 * and publishes atomic [TelemetryHudState] updates.
 */
class AdaptiveComputeOrchestrator(context: Context) {
    private val appContext: Context = context.applicationContext ?: context

    val capabilities: HardwareCapabilities by lazy { probeHardware() }

    /** Alias retained for diagnostics callers such as [com.nosih.diagnostics.DeviceSelfCheckEngine]. */
    val hardwareCapabilities: HardwareCapabilities get() = capabilities

    private val defaultSocModel: String by lazy { resolveSocModel() }

    val cpuTopology: CpuCoreTopology by lazy { NpuAcceleratorBackend.probeCpuTopology(defaultSocModel) }

    val npuProbe: NpuProbeResult by lazy { NpuAcceleratorBackend.probeNpu(defaultSocModel) }

    private val _acceleratorPreference = MutableStateFlow(AcceleratorPreference.AUTO_HETEROGENEOUS)
    val acceleratorPreference: StateFlow<AcceleratorPreference> = _acceleratorPreference.asStateFlow()

    private val _kvCacheQuant = MutableStateFlow(KvCacheQuantType.Q8_0)
    val kvCacheQuant: StateFlow<KvCacheQuantType> = _kvCacheQuant.asStateFlow()

    private val _latestExecutionPlan = MutableStateFlow(NpuAcceleratorBackend.defaultExecutionPlan())
    val latestExecutionPlan: StateFlow<HeterogeneousExecutionPlan> = _latestExecutionPlan.asStateFlow()

    private val _hudState = MutableStateFlow(TelemetryHudState())
    val hudState: StateFlow<TelemetryHudState> = _hudState.asStateFlow()

    private val evalLock = Any()

    @Volatile
    private var lastTelemetry: DeviceTelemetry? = null

    @Volatile
    private var lastLocalOnly: Boolean = true

    /** Live active flagship/fallback model profile name (defaults to `LFM2.5-8B-A1B Q4_K_M`). */
    val activeModelProfile: String get() = _hudState.value.activeModelProfile

    /** Live MoE active/total parameter label (defaults to `1.5B / 8.3B`). */
    val moeActiveParamsLabel: String get() = _hudState.value.moeActiveParamsLabel

    /** Live estimated mobile decode throughput (tok/s) for the current thermal/hardware envelope. */
    val estimatedDecodeTokPerSec: Double get() = _hudState.value.estimatedDecodeTokPerSec

    /** Live context window ceiling (16,384 sweet spot; tightened under thermal/RAM pressure). */
    val contextWindowLimit: Int get() = _hudState.value.contextWindowLimit

    /** Updates heterogeneous accelerator routing preference and refreshes the live execution plan. */
    fun setAcceleratorPreference(preference: AcceleratorPreference) {
        _acceleratorPreference.value = preference
        refreshExecutionPlan()
    }

    /** Updates KV-cache quantization (`FP16`, `Q8_0`, `Q4_0`) and refreshes the live execution plan. */
    fun setKvCacheQuant(quant: KvCacheQuantType) {
        _kvCacheQuant.value = quant
        refreshExecutionPlan()
    }

    private fun refreshExecutionPlan() {
        synchronized(evalLock) {
            val telemetry = lastTelemetry ?: runCatching { sampleTelemetry() }.getOrNull()
            if (telemetry != null) {
                evaluate(telemetry = telemetry, localOnly = lastLocalOnly)
                return
            }
            val currentHud = _hudState.value
            val fallbackTelemetry = DeviceTelemetry(
                batteryPercent = currentHud.batteryPercent.toFloat(),
                isCharging = currentHud.isCharging,
                batteryTempCelsius = currentHud.tempCelsius,
                thermalStatus = PowerManager.THERMAL_STATUS_NONE,
                availableRamMb = currentHud.availableRamMb,
                totalRamMb = currentHud.totalRamMb,
                isPowerSaveMode = false,
                socModel = currentHud.socModel,
                timestampMs = System.currentTimeMillis(),
                isPluggedIn = currentHud.isCharging || currentHud.isBypassCharging,
                isBypassCharging = currentHud.isBypassCharging,
            )
            evaluate(telemetry = fallbackTelemetry, localOnly = lastLocalOnly)
        }
    }

    private fun resolveSocModel(): String = runCatching {
        val rawSoc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MODEL?.takeIf { it.isNotBlank() } ?: Build.HARDWARE.orEmpty()
        } else {
            Build.HARDWARE.orEmpty()
        }
        val model = Build.MODEL.orEmpty()
        when {
            rawSoc.isNotBlank() && !rawSoc.equals("unknown", ignoreCase = true) -> rawSoc
            model.isNotBlank() -> model
            else -> "Android"
        }
    }.getOrDefault("Android")

    private fun npuProbeFor(socModel: String): NpuProbeResult =
        if (socModel.equals(defaultSocModel, ignoreCase = true)) {
            npuProbe
        } else {
            NpuAcceleratorBackend.probeNpu(socModel)
        }

    fun sampleTelemetry(nowMs: Long = System.currentTimeMillis()): DeviceTelemetry {
        SocProfileCatalog.loadFromAssets(appContext)
        val batteryIntent = runCatching {
            appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, 80) ?: 80
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.coerceAtLeast(1) ?: 100
        val batteryPct = ((level * 100f) / scale).coerceIn(0f, 100f)

        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val plugged = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val isPluggedIn = plugged != 0
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val bm = runCatching {
            appContext.getSystemService(BatteryManager::class.java)
        }.getOrNull()
        val currentNowUa = runCatching {
            bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        }.getOrNull()
        val isBypassCharging = detectBypassCharging(
            isPluggedIn = isPluggedIn,
            batteryStatus = status,
            currentNowUa = currentNowUa,
            sysfsBypassFlag = readSysfsBypassChargingActive(),
        )

        // Prefer Android BatteryManager skin/battery temperature over raw CPU die thermal zones
        // (Snapdragon/iQOO thermal_zone0 is often a 55-65C CPU die sensor, not battery/chassis temp).
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
        val tempC = when {
            tempTenths in 50..900 -> tempTenths / 10f
            else -> readBatteryOrSkinThermalZoneTempC() ?: 31.0f
        }

        val pm = appContext.getSystemService(PowerManager::class.java)
        val thermalStatus = pm?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE
        val isPowerSave = pm?.isPowerSaveMode ?: false

        val am = appContext.getSystemService(ActivityManager::class.java)
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val availMb = (memInfo.availMem / (1024L * 1024L)).coerceAtLeast(0L)
        val totalMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(0L)

        val soc = resolveSocModel()

        return DeviceTelemetry(
            batteryPercent = batteryPct,
            isCharging = isCharging,
            batteryTempCelsius = tempC,
            thermalStatus = thermalStatus,
            availableRamMb = availMb,
            totalRamMb = totalMb,
            isPowerSaveMode = isPowerSave,
            socModel = soc,
            timestampMs = nowMs,
            isPluggedIn = isPluggedIn,
            isBypassCharging = isBypassCharging,
        )
    }

    fun evaluate(
        telemetry: DeviceTelemetry = sampleTelemetry(),
        forceManualDemo: Boolean = false,
        localOnly: Boolean = true,
    ): ComputeDecision = synchronized(evalLock) {
        lastTelemetry = telemetry
        lastLocalOnly = localOnly

        val decision = decide(telemetry, forceManualDemo, capabilities)
        val ramStatus = ramHeadroomLabel(telemetry)
        val topology = cpuTopology
        val executionPlan = NpuAcceleratorBackend.buildExecutionPlan(
            caps = capabilities,
            telemetry = telemetry,
            tier = decision.tier,
            preference = _acceleratorPreference.value,
            kvQuant = _kvCacheQuant.value,
            freeRamMb = telemetry.availableRamMb,
            npuProbe = npuProbeFor(telemetry.socModel),
            cpuTopology = topology,
            isBypassCharging = telemetry.isBypassCharging,
        )
        _latestExecutionPlan.value = executionPlan

        _hudState.update { current ->
            current.copy(
                computeTier = decision.tier,
                activeAccelerator = decision.activeAccelerator,
                socModel = telemetry.socModel,
                batteryPercent = telemetry.batteryPercent.toInt(),
                isCharging = telemetry.isCharging,
                tempCelsius = telemetry.batteryTempCelsius,
                availableRamMb = telemetry.availableRamMb,
                totalRamMb = telemetry.totalRamMb,
                localOnlyEnforced = localOnly,
                updatedAtMs = telemetry.timestampMs,
                activeModelProfile = decision.activeModelProfile,
                moeActiveParamsLabel = decision.moeActiveParamsLabel,
                estimatedDecodeTokPerSec = decision.estimatedDecodeTokPerSec,
                contextWindowLimit = decision.contextWindowLimit,
                inferencePausedByThermal = !decision.allowHeavyInference,
                ramHeadroomStatus = ramStatus,
                prefillBackend = executionPlan.prefillBackend,
                decodeBackend = executionPlan.decodeBackend,
                gpuOffloadPercent = executionPlan.gpuOffloadRatioPercent,
                kvCacheQuantLabel = executionPlan.kvCacheQuant.label,
                bigCoreCount = topology.bigCoreCount,
                estimatedPrefillTokPerSec = executionPlan.estimatedPrefillTokPerSec,
                isBypassCharging = telemetry.isBypassCharging,
                sustainedRunReady = decision.sustainedRunReady,
                flagshipCoolingClass = classifyCoolingClass(telemetry.socModel),
            )
        }
        return decision
    }

    fun recordInferenceMetrics(
        tokensPerSec: Double,
        ttftMs: Double,
        activeLoraAdapter: String,
        engineLabel: String,
        activeModelProfile: String? = null,
        moeActiveParamsLabel: String? = null,
        promptTokens: Int? = null,
        contextCompressionActive: Boolean? = null,
    ) = synchronized(evalLock) {
        val decision = evaluate()
        _hudState.update { current ->
            current.copy(
                computeTier = decision.tier,
                activeAccelerator = decision.activeAccelerator,
                tokensPerSec = tokensPerSec,
                lastTtftMs = ttftMs,
                activeLoraAdapter = activeLoraAdapter,
                engineLabel = engineLabel,
                activeModelProfile = activeModelProfile ?: decision.activeModelProfile,
                moeActiveParamsLabel = moeActiveParamsLabel ?: decision.moeActiveParamsLabel,
                lastPromptTokens = promptTokens ?: current.lastPromptTokens,
                contextCompressionActive = contextCompressionActive ?: current.contextCompressionActive,
                updatedAtMs = System.currentTimeMillis(),
            )
        }
    }

    /** Publishes live MoE context budget telemetry from [com.nosih.llm.ContextBudgetAdvisor]. */
    fun recordContextBudget(
        modelProfileName: String,
        moeActiveParamsLabel: String,
        promptTokens: Int,
        contextWindowLimit: Int,
        estimatedDecodeTokPerSec: Double,
        estimatedTtftMs: Double,
        compressionTriggered: Boolean,
        ramHeadroomStatus: String,
    ) {
        _hudState.update { current ->
            current.copy(
                activeModelProfile = modelProfileName,
                moeActiveParamsLabel = moeActiveParamsLabel,
                lastPromptTokens = promptTokens,
                contextWindowLimit = contextWindowLimit,
                estimatedDecodeTokPerSec = estimatedDecodeTokPerSec,
                lastTtftMs = if (current.lastTtftMs <= 0.0) estimatedTtftMs else current.lastTtftMs,
                contextCompressionActive = compressionTriggered,
                ramHeadroomStatus = ramHeadroomStatus,
                updatedAtMs = System.currentTimeMillis(),
            )
        }
    }

    private fun readBatteryOrSkinThermalZoneTempC(): Float? {
        val thermalRoot = File("/sys/class/thermal")
        val zones = thermalRoot.listFiles { f -> f.isDirectory && f.name.startsWith("thermal_zone") }
            ?.sortedBy { it.name }
            .orEmpty()
        val preferredTypes = listOf("battery", "bms", "skin", "quiet", "xo_therm", "shell")
        for (zone in zones) {
            val typeFile = File(zone, "type")
            val tempFile = File(zone, "temp")
            if (!tempFile.canRead()) continue
            val zoneType = runCatching {
                if (typeFile.canRead()) typeFile.readText().trim().lowercase(Locale.US) else ""
            }.getOrDefault("")
            if (zoneType.isNotEmpty() && preferredTypes.none { zoneType.contains(it) }) continue
            val raw = runCatching { tempFile.readText().trim().toFloatOrNull() }.getOrNull() ?: continue
            val celsius = if (raw > 200f) raw / 1000f else raw
            if (celsius in 10f..75f) return celsius
        }
        return null
    }

    /**
     * Checks common OEM sysfs nodes for Direct-Drive / Bypass Charging (e.g. vivo/iQOO OriginOS 7
     * and Qualcomm PMIC `input_suspend` / `charging_enabled` paths) safely under SELinux.
     */
    private fun readSysfsBypassChargingActive(): Boolean {
        val positivePaths = listOf(
            "/sys/class/power_supply/battery/bypass_charging",
            "/sys/class/power_supply/battery/direct_charging_bypass",
            "/sys/class/power_supply/cms/bypass_charging",
        )
        for (path in positivePaths) {
            val value = runCatching {
                val f = File(path)
                if (f.canRead()) f.readText().trim() else null
            }.getOrNull()
            if (value == "1" || value.equals("true", ignoreCase = true) || value.equals("enabled", ignoreCase = true)) {
                return true
            }
        }
        return false
    }

    private fun probeHardware(): HardwareCapabilities {
        val libDirs = listOf(
            "/vendor/lib64",
            "/system/lib64",
            "/system/vendor/lib64",
            "/odm/lib64",
            "/vendor/lib64/rfsa/adsp",
        )
        fun hasLib(name: String): Boolean = libDirs.any { runCatching { File(it, name).exists() }.getOrDefault(false) }
        val cpuInfo = runCatching { File("/proc/cpuinfo").readText().lowercase(Locale.US) }.getOrDefault("")
        val soc = resolveSocModel()
        val isSm8975 = NpuAcceleratorBackend.isSm8975OrIqoo16(soc)
        val isSm8850 = NpuAcceleratorBackend.isSm8850OrIqoo15(soc)
        val isSm8735 = NpuAcceleratorBackend.isSm8735OrIqoo16s(soc)

        val hasV81Stub = hasLib("libQnnHtpV81Stub.so") || hasLib("libQnnHtpV81Skel.so")
        val hasQnn = hasLib("libQnnHtp.so") ||
            hasV81Stub ||
            hasLib("libQnnHtpV79Stub.so") ||
            hasLib("libQnnHtpV75Stub.so") ||
            hasLib("libQnnHtpV73Stub.so") ||
            hasLib("libcdsprpc.so")
        val hasVulkan = hasLib("libvulkan.so")
        val hasOpenCl = hasLib("libOpenCL.so") || hasLib("libOpenCL-pixel.so")

        return HardwareCapabilities(
            hasQualcommQnnNpu = hasQnn,
            hasNnapi = hasLib("libneuralnetworks.so"),
            hasVulkanGpu = hasVulkan,
            hasOpenClGpu = hasOpenCl,
            hasArmDotProd = cpuInfo.contains("asimddp") || cpuInfo.contains("i8mm") || isSm8975 || isSm8850 || isSm8735,
            hasArmFp16 = cpuInfo.contains("fphp") || cpuInfo.contains("asimdhp") || isSm8975 || isSm8850 || isSm8735,
            cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(2),
            hasHexagonV81Npu = hasV81Stub || (hasQnn && (isSm8975 || isSm8850)),
            hasAdrenoMatrixAlu = isSm8975 && (hasVulkan || hasOpenCl),
            hasVulkan14 = hasVulkan && (isSm8975 || isSm8850 || isSm8735),
            hasOpenCl30 = hasOpenCl && (isSm8975 || isSm8850 || isSm8735),
        )
    }

    companion object {
        const val HARD_THERMAL_CUTOFF_C = 43.0f
        const val SM8975_HARD_THERMAL_CUTOFF_C = 43.5f
        const val SOFT_THERMAL_THROTTLE_C = 39.0f
        const val SM8975_SOFT_THERMAL_THROTTLE_C = 40.5f
        const val BYPASS_CHARGING_THERMAL_BONUS_C = 1.5f
        const val MIN_CHARGING_BATTERY_PCT = 30.0f
        const val MIN_DEMO_BATTERY_PCT = 20.0f
        const val CRITICAL_INFERENCE_BATTERY_PCT = 10.0f
        const val MIN_LORA_RAM_MB = 900L

        // Flagship LFM2.5-8B-A1B Q4_K_M MoE operating envelope
        const val DEFAULT_ACTIVE_MODEL_PROFILE = "LFM2.5-8B-A1B Q4_K_M"
        const val DEFAULT_MOE_ACTIVE_PARAMS_LABEL = "1.5B / 8.3B"
        const val DEFAULT_ESTIMATED_DECODE_TPS = 30.0
        const val OPTIMAL_CONTEXT_WINDOW_TOKENS = 16_384
        const val HARD_CONTEXT_CEILING_TOKENS = 32_768
        const val FLAGSHIP_MODEL_RAM_GB = 4.7
        const val FLAGSHIP_MIN_TOTAL_RAM_MB = 8_192L
        const val FLAGSHIP_MIN_FREE_RAM_MB = 6_144L

        /**
         * Pure detector for Bypass Charging (Direct Drive Power Supply on iQOO 16 / OriginOS 7 /
         * Android 17), where external power drives the SoC directly without pushing current into the
         * battery cell, eliminating battery charging heat during multi-hour autonomous runs.
         */
        fun detectBypassCharging(
            isPluggedIn: Boolean,
            batteryStatus: Int,
            currentNowUa: Int? = null,
            sysfsBypassFlag: Boolean = false,
        ): Boolean {
            if (!isPluggedIn) return false
            if (sysfsBypassFlag) return true
            if (batteryStatus == BatteryManager.BATTERY_STATUS_NOT_CHARGING) return true
            if (batteryStatus == BatteryManager.BATTERY_STATUS_FULL &&
                currentNowUa != null &&
                abs(currentNowUa) <= 150_000
            ) {
                return true
            }
            return false
        }

        /** Classifies the thermal cooling hardware tier for telemetry HUD reporting. */
        fun classifyCoolingClass(socModel: String): String = when {
            NpuAcceleratorBackend.isSm8975OrIqoo16(socModel) -> "8.5K VC Ice Dome (iQOO 16)"
            NpuAcceleratorBackend.isSm8850OrIqoo15(socModel) -> "8K VC Vapor Chamber (iQOO 15)"
            NpuAcceleratorBackend.isSm8735OrIqoo16s(socModel) -> "High-Endurance VC (iQOO 16s)"
            socModel.uppercase(Locale.US).contains("SM8750") -> "7K VC Flagship (iQOO 13)"
            else -> "Standard"
        }

        /** Computes per-SoC effective soft thermal throttle threshold, including Bypass Charging bonus. */
        fun effectiveSoftThrottleCelsius(telemetry: DeviceTelemetry): Float {
            val base = when {
                NpuAcceleratorBackend.isSm8975OrIqoo16(telemetry.socModel) -> SM8975_SOFT_THERMAL_THROTTLE_C
                NpuAcceleratorBackend.isSm8850OrIqoo15(telemetry.socModel) -> 40.0f
                else -> SOFT_THERMAL_THROTTLE_C
            }
            return base + if (telemetry.isBypassCharging) BYPASS_CHARGING_THERMAL_BONUS_C else 0.0f
        }

        /** Computes per-SoC hard thermal cutoff threshold (`43.5°C` on iQOO 16 8.5K VC, `43.0°C` elsewhere). */
        fun effectiveHardCutoffCelsius(telemetry: DeviceTelemetry): Float =
            if (NpuAcceleratorBackend.isSm8975OrIqoo16(telemetry.socModel)) {
                SM8975_HARD_THERMAL_CUTOFF_C
            } else {
                HARD_THERMAL_CUTOFF_C
            }

        /**
         * Returns true when the device meets the 8 GB RAM tier or >= 6.0 GB free headroom
         * required to load the ~4.7 GB LFM2.5-8B-A1B Q4_K_M GGUF weights comfortably.
         */
        fun hasFlagshipRamHeadroom(telemetry: DeviceTelemetry): Boolean =
            NosihModelEcosystem.FLAGSHIP_LLM.fitsMemory(telemetry.totalRamMb, telemetry.availableRamMb)

        fun ramHeadroomLabel(telemetry: DeviceTelemetry): String = when {
            telemetry.totalRamMb <= 0L && telemetry.availableRamMb <= 0L -> "Flagship 8GB+ MoE Ready"
            telemetry.totalRamMb >= FLAGSHIP_MIN_TOTAL_RAM_MB && telemetry.availableRamMb >= FLAGSHIP_MIN_FREE_RAM_MB ->
                "Optimal (${String.format(Locale.US, "%.1f", telemetry.availableRamMb / 1024.0)}GB free / ${telemetry.totalRamMb / 1024}GB class)"
            hasFlagshipRamHeadroom(telemetry) ->
                "8GB+ Tier OK (${String.format(Locale.US, "%.1f", telemetry.availableRamMb / 1024.0)}GB free — 16k ctx compression active)"
            else ->
                "Tight RAM (${telemetry.totalRamMb / 1024}GB class, ${String.format(Locale.US, "%.1f", telemetry.availableRamMb / 1024.0)}GB free — Gemma/Qwen fallback)"
        }

        /**
         * Returns true when heavy on-device LLM inference must pause to prevent overheating
         * or draining the handset below critical battery reserve.
         */
        fun shouldPauseHeavyInference(
            telemetry: DeviceTelemetry,
            forceManualDemo: Boolean = false,
        ): Boolean {
            if (!telemetry.batteryTempCelsius.isFinite() || !telemetry.batteryPercent.isFinite()) {
                return true
            }
            val hardCutoffC = effectiveHardCutoffCelsius(telemetry)
            if (telemetry.thermalStatus >= PowerManager.THERMAL_STATUS_SEVERE ||
                telemetry.batteryTempCelsius >= hardCutoffC
            ) {
                return true
            }
            val externalPower = telemetry.isCharging || telemetry.isBypassCharging
            if (!forceManualDemo && !externalPower && telemetry.batteryPercent < CRITICAL_INFERENCE_BATTERY_PCT) {
                return true
            }
            return false
        }

        /**
         * Computes the active context window ceiling.
         * Targets the 16k (`16384`) LFM2.5-8B-A1B sweet spot on cool 8 GB+ devices and tightens
         * gracefully under thermal pressure or lower RAM tiers.
         */
        fun recommendedContextWindowLimit(
            telemetry: DeviceTelemetry,
            tier: ComputeTier,
            profile: LlmModelProfile = NosihModelEcosystem.selectBestLlmProfile(
                telemetry.totalRamMb,
                telemetry.availableRamMb,
            ),
        ): Int {
            if (tier == ComputeTier.THERMAL_GUARD) {
                return 4_096.coerceAtMost(profile.optimalContextTokens)
            }
            val baseLimit = profile.optimalContextTokens
            val softThrottleC = effectiveSoftThrottleCelsius(telemetry)
            return when {
                !profile.isFlagship -> baseLimit
                !telemetry.batteryTempCelsius.isFinite() ||
                    telemetry.batteryTempCelsius >= softThrottleC ||
                    telemetry.thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE ->
                    12_288.coerceAtMost(baseLimit)
                telemetry.availableRamMb in 1L until 4_096L ->
                    12_288.coerceAtMost(baseLimit)
                else -> baseLimit
            }
        }

        /**
         * Estimates mobile decode throughput (tok/s) for the selected LLM profile given live
         * hardware capabilities, thermal/battery state, SoC calibration (`SM8975`, `SM8850`,
         * `SM8750`, `SM8735`), and active prompt token length.
         * Explicitly models the LFM2.5-8B-A1B Q4_K_M MoE sweet spot and KV-cache bandwidth
         * degradation beyond 16k tokens.
         */
        fun estimateDecodeTokPerSec(
            telemetry: DeviceTelemetry,
            caps: HardwareCapabilities,
            tier: ComputeTier,
            promptTokens: Int = 2_048,
            profile: LlmModelProfile = NosihModelEcosystem.selectBestLlmProfile(
                telemetry.totalRamMb,
                telemetry.availableRamMb,
            ),
        ): Double {
            if (shouldPauseHeavyInference(telemetry) || tier == ComputeTier.THERMAL_GUARD) {
                return 0.0
            }
            val socUpper = telemetry.socModel.uppercase(Locale.US)
            val catalogProfile = SocProfileCatalog.resolveCached(telemetry.socModel)
            val hwBase = if (profile.isFlagship) {
                when {
                    NpuAcceleratorBackend.isSm8975OrIqoo16(socUpper) &&
                        (caps.hasQualcommQnnNpu || caps.hasHexagonV81Npu || caps.hasVulkanGpu) -> 62.0
                    NpuAcceleratorBackend.isSm8850OrIqoo15(socUpper) &&
                        (caps.hasQualcommQnnNpu || caps.hasHexagonV81Npu || caps.hasVulkanGpu) -> 54.0
                    socUpper.contains("SM8750") &&
                        (caps.hasQualcommQnnNpu || (caps.hasVulkanGpu && caps.hasArmDotProd)) -> 42.0
                    (socUpper.contains("MT6991") || socUpper.contains("DIMENSITY 9400")) &&
                        (caps.hasNnapi || caps.hasVulkanGpu || caps.hasArmDotProd) -> 40.0
                    NpuAcceleratorBackend.isSm8735OrIqoo16s(socUpper) &&
                        (caps.hasQualcommQnnNpu || caps.hasVulkanGpu || caps.hasArmDotProd) -> 35.0
                    (socUpper.contains("SM8650") || socUpper.contains("PINEAPPLE")) &&
                        (caps.hasQualcommQnnNpu || caps.hasVulkanGpu || caps.hasArmDotProd) -> 34.0
                    (socUpper.contains("MT6989") || socUpper.contains("DIMENSITY 9300")) &&
                        (caps.hasNnapi || caps.hasVulkanGpu || caps.hasArmDotProd) -> 31.0
                    (socUpper.contains("SM8635") || socUpper.contains("CLIFFS")) &&
                        (caps.hasQualcommQnnNpu || caps.hasVulkanGpu || caps.hasArmDotProd) -> 26.0
                    socUpper.contains("SM7675") &&
                        (caps.hasQualcommQnnNpu || caps.hasVulkanGpu || caps.hasArmDotProd) -> 22.0
                    catalogProfile != null && catalogProfile.socId != "GENERIC_8GB_ARM64" -> catalogProfile.targetDecodeTps
                    caps.hasQualcommQnnNpu || (caps.hasVulkanGpu && caps.hasArmDotProd) -> 31.2
                    caps.hasVulkanGpu || caps.hasNnapi || caps.hasArmDotProd -> 29.4
                    else -> 24.5
                }
            } else {
                profile.targetDecodeTokPerSecMid
            }

            val softThrottleC = effectiveSoftThrottleCelsius(telemetry)
            val hardCutoffC = effectiveHardCutoffCelsius(telemetry)
            val heavyThrottleC = minOf(softThrottleC + 2.0f, hardCutoffC - 0.5f)
            val thermalFactor = when {
                !telemetry.batteryTempCelsius.isFinite() ||
                    telemetry.batteryTempCelsius >= heavyThrottleC ||
                    telemetry.thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE -> 0.76
                telemetry.batteryTempCelsius >= softThrottleC -> 0.85
                telemetry.batteryTempCelsius >= softThrottleC - 2.0f -> 0.94
                else -> 1.0
            }
            val powerFactor = when {
                telemetry.isPowerSaveMode -> 0.82
                !telemetry.isCharging && !telemetry.isBypassCharging && telemetry.batteryPercent < 25.0f -> 0.88
                else -> 1.0
            }

            // MoE KV-cache bandwidth pressure beyond the 16k optimal sweet spot (16k -> 32k degrades ~38%)
            val optimalCtx = profile.optimalContextTokens.coerceAtLeast(1)
            val contextFactor = if (promptTokens <= optimalCtx) {
                1.0 - (0.04 * (promptTokens.toDouble() / optimalCtx.toDouble())).coerceIn(0.0, 0.04)
            } else {
                val overflowRatio = ((promptTokens - optimalCtx).toDouble() / optimalCtx.toDouble()).coerceIn(0.0, 1.5)
                (0.96 - 0.36 * overflowRatio).coerceAtLeast(0.45)
            }

            return (hwBase * thermalFactor * powerFactor * contextFactor).coerceAtLeast(4.0)
        }

        /** Pure decision engine, fully unit-testable on JVM without Android framework mocks. */
        fun decide(
            telemetry: DeviceTelemetry,
            forceManualDemo: Boolean = false,
            caps: HardwareCapabilities = HardwareCapabilities(
                hasQualcommQnnNpu = false,
                hasNnapi = true,
                hasVulkanGpu = true,
                hasOpenClGpu = false,
                hasArmDotProd = true,
                hasArmFp16 = true,
                cpuCores = 8,
            ),
        ): ComputeDecision {
            val safeCores = caps.cpuCores.coerceAtLeast(2)
            val ramOkForFlagship = hasFlagshipRamHeadroom(telemetry)
            val selectedProfile = NosihModelEcosystem.selectBestLlmProfile(
                totalRamMb = telemetry.totalRamMb,
                availableRamMb = telemetry.availableRamMb,
            )
            val isSm8975 = NpuAcceleratorBackend.isSm8975OrIqoo16(telemetry.socModel)
            val softThrottleC = effectiveSoftThrottleCelsius(telemetry)
            val hardCutoffC = effectiveHardCutoffCelsius(telemetry)

            fun buildDecision(
                tier: ComputeTier,
                reason: String,
                powerPolicy: NosihFineTuner.PowerPolicyConfig,
                recommendedThreads: Int,
            ): ComputeDecision {
                val pauseInference = shouldPauseHeavyInference(telemetry, forceManualDemo) ||
                    tier == ComputeTier.THERMAL_GUARD
                val ctxLimit = recommendedContextWindowLimit(telemetry, tier, selectedProfile)
                val estTps = if (pauseInference) {
                    0.0
                } else {
                    estimateDecodeTokPerSec(telemetry, caps, tier, promptTokens = 2_048, profile = selectedProfile)
                }
                return ComputeDecision(
                    tier = tier,
                    reason = reason,
                    telemetry = telemetry,
                    powerPolicy = powerPolicy,
                    recommendedThreads = recommendedThreads,
                    activeAccelerator = caps.selectAccelerator(tier),
                    activeModelProfile = selectedProfile.displayName,
                    moeActiveParamsLabel = selectedProfile.activeParamsLabel,
                    estimatedDecodeTokPerSec = estTps,
                    contextWindowLimit = ctxLimit,
                    allowHeavyInference = !pauseInference,
                    ramHeadroomOkForFlagship = ramOkForFlagship,
                    isBypassCharging = telemetry.isBypassCharging,
                    sustainedRunReady = telemetry.isBypassCharging && !pauseInference,
                )
            }

            if (!telemetry.batteryTempCelsius.isFinite() ||
                !telemetry.batteryPercent.isFinite() ||
                telemetry.thermalStatus >= PowerManager.THERMAL_STATUS_SEVERE ||
                telemetry.batteryTempCelsius >= hardCutoffC
            ) {
                val tempDisplay = if (telemetry.batteryTempCelsius.isFinite()) {
                    String.format(Locale.US, "%.1f°C", telemetry.batteryTempCelsius)
                } else {
                    "invalid-sensor"
                }
                return buildDecision(
                    tier = ComputeTier.THERMAL_GUARD,
                    reason = "Thermal guard engaged ($tempDisplay, status=${telemetry.thermalStatus}) — pausing heavy training & inference",
                    powerPolicy = NosihFineTuner.PowerPolicyConfig(1, 35.0f, 38.0f, 1.0f, 0.25f),
                    recommendedThreads = 1,
                )
            }

            // On battery below MIN_DEMO_BATTERY_PCT or under Android Power Save mode, engage battery guard.
            // If plugged in & actively charging (10..19%) without Power Save, fall through to ECO_CONSOLIDATION instead of hard-blocking.
            val lowUnpluggedBattery = !telemetry.isCharging && !telemetry.isBypassCharging &&
                telemetry.batteryPercent < MIN_DEMO_BATTERY_PCT
            val criticallyLowEvenCharging = telemetry.batteryPercent < CRITICAL_INFERENCE_BATTERY_PCT &&
                !telemetry.isBypassCharging
            if (!forceManualDemo && !telemetry.isBypassCharging &&
                (telemetry.isPowerSaveMode || lowUnpluggedBattery || criticallyLowEvenCharging)
            ) {
                return buildDecision(
                    tier = ComputeTier.THERMAL_GUARD,
                    reason = "Battery protection active (${telemetry.batteryPercent.toInt()}%, charging=${telemetry.isCharging}, powerSave=${telemetry.isPowerSaveMode}) — pausing heavy workloads",
                    powerPolicy = NosihFineTuner.PowerPolicyConfig(1, 35.0f, 38.0f, 1.0f, 0.25f),
                    recommendedThreads = 1,
                )
            }

            val enoughRamForLora = telemetry.availableRamMb == 0L || telemetry.availableRamMb >= MIN_LORA_RAM_MB
            val canTrainBattery = telemetry.isCharging && telemetry.batteryPercent >= MIN_CHARGING_BATTERY_PCT
            val canTrainBypass = telemetry.isBypassCharging && telemetry.batteryPercent >= MIN_DEMO_BATTERY_PCT
            val canTrainDemo = forceManualDemo && telemetry.batteryPercent >= MIN_DEMO_BATTERY_PCT

            val turboThreads = if (isSm8975) {
                6.coerceAtMost(safeCores)
            } else {
                (safeCores / 2).coerceIn(2, 4)
            }

            if ((canTrainBattery || canTrainBypass || canTrainDemo) && enoughRamForLora &&
                telemetry.batteryTempCelsius < softThrottleC &&
                telemetry.thermalStatus <= PowerManager.THERMAL_STATUS_LIGHT
            ) {
                return buildDecision(
                    tier = ComputeTier.TURBO_NIGHT,
                    reason = when {
                        canTrainBypass ->
                            "Bypass Charging sustained mode (${String.format(Locale.US, "%.1f", telemetry.batteryTempCelsius)}°C, ${telemetry.batteryPercent.toInt()}% battery, direct SoC power)"
                        forceManualDemo ->
                            "Manual demo approved (${String.format(Locale.US, "%.1f", telemetry.batteryTempCelsius)}°C, ${telemetry.batteryPercent.toInt()}% battery)"
                        else ->
                            "Charging & cool (${String.format(Locale.US, "%.1f", telemetry.batteryTempCelsius)}°C, ${telemetry.batteryPercent.toInt()}% battery, ${telemetry.availableRamMb}MB free RAM)"
                    },
                    powerPolicy = NosihFineTuner.PowerPolicyConfig(
                        2,
                        30.0f,
                        if (isSm8975 || telemetry.isBypassCharging) 41.0f else 40.0f,
                        2.0f,
                        0.5f,
                    ),
                    recommendedThreads = turboThreads,
                )
            }

            if ((canTrainBattery || canTrainBypass || canTrainDemo) && enoughRamForLora) {
                return buildDecision(
                    tier = ComputeTier.BALANCED_NIGHT,
                    reason = if (telemetry.isBypassCharging) {
                        "Bypass Charging warm soak (${String.format(Locale.US, "%.1f", telemetry.batteryTempCelsius)}°C) — running rank-4 LoRA with sustained pacing"
                    } else {
                        "Warm or moderate thermal state (${String.format(Locale.US, "%.1f", telemetry.batteryTempCelsius)}°C) — running rank-4 LoRA with PowerMonitor pacing"
                    },
                    powerPolicy = NosihFineTuner.PowerPolicyConfig(1, 30.0f, if (telemetry.isBypassCharging) 39.5f else 38.5f, 1.2f, 0.4f),
                    recommendedThreads = if (isSm8975 && telemetry.isBypassCharging) 4 else 2,
                )
            }

            return buildDecision(
                tier = ComputeTier.ECO_CONSOLIDATION,
                reason = "Running lightweight KG & memory consolidation only (charging=${telemetry.isCharging}, bypass=${telemetry.isBypassCharging}, freeRam=${telemetry.availableRamMb}MB)",
                powerPolicy = NosihFineTuner.PowerPolicyConfig(1, 35.0f, 38.0f, 1.0f, 0.3f),
                recommendedThreads = 2,
            )
        }
    }
}
