package com.nosih.compute

import com.nosih.llm.KvCacheBudget
import com.nosih.llm.KvCacheQuantType
import com.nosih.ui.HeterogeneousComputeUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToLong

/**
 * Pure JVM JUnit4 verification suite for NOSIH heterogeneous NPU/GPU/CPU compute math:
 *  1. KV-cache RAM footprint & quantization savings (`FP16` vs `Q8_0` ~50% vs `Q4_0` ~72%).
 *  2. Heterogeneous NPU/GPU/CPU split percentage invariants summing to 100% across all modes.
 *  3. ARM big.LITTLE / tri-cluster CPU big-core affinity bitmask generation.
 *  4. Thermal hysteresis state machine smoothly downgrading NPU+GPU -> GPU+CPU -> Eco CPU
 *     without oscillation, plus [AdaptiveComputeOrchestrator.decide] thermal progression.
 */
class HeterogeneousComputeTest {

    // -------------------------------------------------------------------------
    // Reference pure-JVM models for KV-cache, split allocation, affinity & thermal hysteresis
    // -------------------------------------------------------------------------

    private enum class KvQuantFormat(val bytesPerElement: Double) {
        FP16(2.0),
        /** GGML Q8_0: 32 int8 weights + 2-byte FP16 scale = 34 bytes / 32 elements (~46.9-50% savings vs FP16). */
        Q8_0(34.0 / 32.0),
        /** GGML Q4_0: 32 4-bit weights (16B) + 2-byte FP16 scale = 18 bytes / 32 elements (~71.9% savings vs FP16). */
        Q4_0(18.0 / 32.0),
    }

    private data class SplitAllocation(
        val npuPercent: Int,
        val gpuPercent: Int,
        val cpuPercent: Int,
    ) {
        val total: Int get() = npuPercent + gpuPercent + cpuPercent
    }

    private enum class ThermalExecutionRoute {
        NPU_GPU_HYBRID,
        GPU_CPU_HYBRID,
        ECO_CPU,
    }

    private class ThermalHysteresisController(
        initialRoute: ThermalExecutionRoute = ThermalExecutionRoute.NPU_GPU_HYBRID,
    ) {
        var currentRoute: ThermalExecutionRoute = initialRoute
            private set

        /**
         * Updates the active heterogeneous execution route using asymmetric hysteresis thresholds:
         *  - Downgrade NPU+GPU -> GPU+CPU at >= 39.0 C (recover only below 37.0 C)
         *  - Downgrade GPU+CPU -> Eco CPU at >= 42.0 C (recover only below 40.0 C)
         *  - Stepwise downgrade (at most 1 tier per sample) ensures smooth transitions.
         */
        fun update(tempCelsius: Float, headroomScore: Float = 1.0f): ThermalExecutionRoute {
            currentRoute = when (currentRoute) {
                ThermalExecutionRoute.NPU_GPU_HYBRID -> {
                    if (tempCelsius >= 39.0f || headroomScore < 0.70f) {
                        ThermalExecutionRoute.GPU_CPU_HYBRID
                    } else {
                        ThermalExecutionRoute.NPU_GPU_HYBRID
                    }
                }
                ThermalExecutionRoute.GPU_CPU_HYBRID -> {
                    when {
                        tempCelsius >= 42.0f || headroomScore < 0.40f -> ThermalExecutionRoute.ECO_CPU
                        tempCelsius <= 37.0f && headroomScore >= 0.80f -> ThermalExecutionRoute.NPU_GPU_HYBRID
                        else -> ThermalExecutionRoute.GPU_CPU_HYBRID
                    }
                }
                ThermalExecutionRoute.ECO_CPU -> {
                    if (tempCelsius <= 40.0f && headroomScore >= 0.55f) {
                        ThermalExecutionRoute.GPU_CPU_HYBRID
                    } else {
                        ThermalExecutionRoute.ECO_CPU
                    }
                }
            }
            return currentRoute
        }
    }

    private fun computeKvCacheBytes(
        numLayers: Int,
        numKvHeads: Int,
        headDim: Int,
        contextTokens: Int,
        quant: KvQuantFormat,
    ): Long {
        // Factor of 2 accounts for both Key (K) and Value (V) tensors per attention layer.
        val elements = 2.0 * numLayers * numKvHeads * headDim * contextTokens
        return (elements * quant.bytesPerElement).roundToLong()
    }

    private fun computeKvSavingsPercent(fp16Bytes: Long, quantizedBytes: Long): Double {
        require(fp16Bytes > 0L)
        return (1.0 - (quantizedBytes.toDouble() / fp16Bytes.toDouble())) * 100.0
    }

    private fun computeHeterogeneousSplit(
        mode: String,
        hasNpu: Boolean,
        hasGpu: Boolean,
    ): SplitAllocation = when (mode.uppercase()) {
        "AUTO" -> when {
            hasNpu && hasGpu -> SplitAllocation(npuPercent = 45, gpuPercent = 35, cpuPercent = 20)
            hasGpu -> SplitAllocation(npuPercent = 0, gpuPercent = 70, cpuPercent = 30)
            hasNpu -> SplitAllocation(npuPercent = 65, gpuPercent = 0, cpuPercent = 35)
            else -> SplitAllocation(npuPercent = 0, gpuPercent = 0, cpuPercent = 100)
        }
        "NPU" -> when {
            hasNpu && hasGpu -> SplitAllocation(npuPercent = 75, gpuPercent = 15, cpuPercent = 10)
            hasNpu -> SplitAllocation(npuPercent = 80, gpuPercent = 0, cpuPercent = 20)
            hasGpu -> SplitAllocation(npuPercent = 0, gpuPercent = 75, cpuPercent = 25)
            else -> SplitAllocation(npuPercent = 0, gpuPercent = 0, cpuPercent = 100)
        }
        "GPU" -> when {
            hasGpu -> SplitAllocation(npuPercent = 0, gpuPercent = 80, cpuPercent = 20)
            else -> SplitAllocation(npuPercent = 0, gpuPercent = 0, cpuPercent = 100)
        }
        "CPU" -> SplitAllocation(npuPercent = 0, gpuPercent = 0, cpuPercent = 100)
        "ECO" -> SplitAllocation(npuPercent = 0, gpuPercent = 0, cpuPercent = 100)
        else -> SplitAllocation(npuPercent = 0, gpuPercent = 0, cpuPercent = 100)
    }

    /**
     * Builds a Linux `sched_setaffinity` big/performance-core bitmask from per-core max frequencies (kHz or MHz).
     * Excludes LITTLE efficiency cores whenever the SoC has distinct heterogeneous frequency clusters.
     */
    private fun buildBigCoreAffinityMask(coreMaxFreqs: IntArray): Int {
        require(coreMaxFreqs.isNotEmpty() && coreMaxFreqs.size <= 31)
        val minFreq = coreMaxFreqs.min()
        val maxFreq = coreMaxFreqs.max()
        // Symmetric cluster: enable all cores
        if (maxFreq <= (minFreq * 1.10).toInt()) {
            return (1 shl coreMaxFreqs.size) - 1
        }
        // Threshold above LITTLE cluster ceiling (midpoint biased toward performance/prime cores)
        val threshold = minFreq + ((maxFreq - minFreq) * 0.35).toInt()
        var mask = 0
        for (coreIndex in coreMaxFreqs.indices) {
            if (coreMaxFreqs[coreIndex] >= threshold) {
                mask = mask or (1 shl coreIndex)
            }
        }
        return if (mask != 0) mask else (1 shl coreMaxFreqs.indices.maxBy { coreMaxFreqs[it] })
    }

    // -------------------------------------------------------------------------
    // Tests
    // -------------------------------------------------------------------------

    @Test
    fun kvCacheQuantizationSavesExpectedRamAcrossContexts() {
        val contexts = listOf(4_096, 8_192, 16_384, 32_768)
        for (ctx in contexts) {
            val fp16 = computeKvCacheBytes(
                numLayers = 24,
                numKvHeads = 8,
                headDim = 128,
                contextTokens = ctx,
                quant = KvQuantFormat.FP16,
            )
            val q8 = computeKvCacheBytes(
                numLayers = 24,
                numKvHeads = 8,
                headDim = 128,
                contextTokens = ctx,
                quant = KvQuantFormat.Q8_0,
            )
            val q4 = computeKvCacheBytes(
                numLayers = 24,
                numKvHeads = 8,
                headDim = 128,
                contextTokens = ctx,
                quant = KvQuantFormat.Q4_0,
            )

            val q8Savings = computeKvSavingsPercent(fp16, q8)
            val q4Savings = computeKvSavingsPercent(fp16, q4)

            assertTrue("Q8_0 savings ($q8Savings%) should be ~47-50% vs FP16 at ctx=$ctx", q8Savings in 46.5..50.5)
            assertTrue("Q4_0 savings ($q4Savings%) should be ~72% vs FP16 at ctx=$ctx", q4Savings in 71.0..73.0)
            assertTrue("Q4_0 RAM must be strictly smaller than Q8_0 at ctx=$ctx", q4 < q8)
            assertTrue("Q8_0 RAM must be strictly smaller than FP16 at ctx=$ctx", q8 < fp16)
        }

        // Verify exact linear scaling from 4k -> 16k (4x) and 16k -> 32k (2x)
        val fp16At4k = computeKvCacheBytes(24, 8, 128, 4_096, KvQuantFormat.FP16)
        val fp16At16k = computeKvCacheBytes(24, 8, 128, 16_384, KvQuantFormat.FP16)
        val fp16At32k = computeKvCacheBytes(24, 8, 128, 32_768, KvQuantFormat.FP16)
        assertEquals(fp16At4k * 4L, fp16At16k)
        assertEquals(fp16At16k * 2L, fp16At32k)
    }

    @Test
    fun heterogeneousSplitPercentagesSumTo100AcrossAllModesAndTopologies() {
        val modes = listOf("AUTO", "NPU", "GPU", "CPU", "ECO")
        val topologies = listOf(
            true to true,   // Flagship NPU + GPU + CPU (Snapdragon 8 Elite / Dimensity 9400)
            false to true,  // Mid-range GPU + CPU
            true to false,  // Dedicated NPU + CPU
            false to false, // CPU-only fallback
        )

        for ((hasNpu, hasGpu) in topologies) {
            for (mode in modes) {
                val split = computeHeterogeneousSplit(mode = mode, hasNpu = hasNpu, hasGpu = hasGpu)
                assertEquals(
                    "Split must sum to 100% for mode=$mode (npu=$hasNpu, gpu=$hasGpu): $split",
                    100,
                    split.total,
                )
                assertTrue("npuPercent in 0..100", split.npuPercent in 0..100)
                assertTrue("gpuPercent in 0..100", split.gpuPercent in 0..100)
                assertTrue("cpuPercent in 0..100", split.cpuPercent in 0..100)
                if (!hasNpu) assertEquals(0, split.npuPercent)
                if (!hasGpu) assertEquals(0, split.gpuPercent)
            }
        }

        // Flagship AUTO must utilize all three compute domains
        val flagshipAuto = computeHeterogeneousSplit("AUTO", hasNpu = true, hasGpu = true)
        assertTrue(flagshipAuto.npuPercent > 0 && flagshipAuto.gpuPercent > 0 && flagshipAuto.cpuPercent > 0)

        // Default UI state also maintains exact 100% invariant
        val defaultUi = HeterogeneousComputeUiState()
        assertEquals(100, defaultUi.npuPercent + defaultUi.gpuPercent + defaultUi.cpuPercent)
    }

    @Test
    fun bigCoreAffinityBitmaskSelectsPerformanceAndPrimeCores() {
        // Snapdragon 8 Gen 3 (2x LITTLE @ 2.27 GHz, 5x Perf @ 3.15 GHz, 1x Prime @ 3.30 GHz)
        val sd8Gen3 = intArrayOf(2270, 2270, 3150, 3150, 3150, 3150, 3150, 3300)
        val maskGen3 = buildBigCoreAffinityMask(sd8Gen3)
        assertEquals(0b11111100, maskGen3)
        assertEquals(6, Integer.bitCount(maskGen3))

        // Snapdragon 8 Gen 2 (3x LITTLE @ 2.02 GHz, 4x Perf @ 2.80 GHz, 1x Prime @ 3.19 GHz)
        val sd8Gen2 = intArrayOf(2020, 2020, 2020, 2800, 2800, 2800, 2800, 3190)
        val maskGen2 = buildBigCoreAffinityMask(sd8Gen2)
        assertEquals(0b11111000, maskGen2)
        assertEquals(5, Integer.bitCount(maskGen2))

        // Snapdragon 8 Elite (6x Perf @ 3.53 GHz + 2x Oryon Prime @ 4.32 GHz)
        val sd8Elite = intArrayOf(3530, 3530, 3530, 3530, 3530, 3530, 4320, 4320)
        val maskElite = buildBigCoreAffinityMask(sd8Elite)
        assertEquals(0b11000000, maskElite)
        assertEquals(2, Integer.bitCount(maskElite))

        // Symmetric 4-core emulator/device falls back to all cores enabled
        val symmetric4 = intArrayOf(2000, 2000, 2000, 2000)
        assertEquals(0b1111, buildBigCoreAffinityMask(symmetric4))
    }

    @Test
    fun thermalHysteresisDowngradesSmoothlyWithoutOscillation() {
        val controller = ThermalHysteresisController()
        assertEquals(ThermalExecutionRoute.NPU_GPU_HYBRID, controller.currentRoute)

        // Cool operating point stays on NPU+GPU hybrid
        assertEquals(ThermalExecutionRoute.NPU_GPU_HYBRID, controller.update(34.5f, headroomScore = 0.92f))

        // Crosses 39.0 C -> smoothly downgrades 1 tier to GPU+CPU hybrid
        assertEquals(ThermalExecutionRoute.GPU_CPU_HYBRID, controller.update(39.4f, headroomScore = 0.65f))

        // Hysteresis check: slight dip to 38.2 C must NOT bounce back to NPU+GPU (recovery threshold <= 37.0 C)
        assertEquals(ThermalExecutionRoute.GPU_CPU_HYBRID, controller.update(38.2f, headroomScore = 0.72f))

        // Continues heating past 42.0 C -> downgrades smoothly to Eco CPU
        assertEquals(ThermalExecutionRoute.ECO_CPU, controller.update(42.5f, headroomScore = 0.35f))

        // Hysteresis check: slight dip to 41.2 C stays in Eco CPU until <= 40.0 C
        assertEquals(ThermalExecutionRoute.ECO_CPU, controller.update(41.2f, headroomScore = 0.45f))

        // Sustained cooling recovers stepwise: Eco CPU -> GPU+CPU -> NPU+GPU
        assertEquals(ThermalExecutionRoute.GPU_CPU_HYBRID, controller.update(39.5f, headroomScore = 0.62f))
        assertEquals(ThermalExecutionRoute.NPU_GPU_HYBRID, controller.update(36.4f, headroomScore = 0.86f))
    }

    @Test
    fun adaptiveComputeOrchestratorThermalProgressionMatchesEnvelope() {
        val flagshipCaps = HardwareCapabilities(
            hasQualcommQnnNpu = true,
            hasNnapi = true,
            hasVulkanGpu = true,
            hasOpenClGpu = true,
            hasArmDotProd = true,
            hasArmFp16 = true,
            cpuCores = 8,
        )
        val base = DeviceTelemetry(
            batteryPercent = 85f,
            isCharging = true,
            batteryTempCelsius = 33.0f,
            thermalStatus = 0,
            availableRamMb = 7200L,
            totalRamMb = 12288L,
            isPowerSaveMode = false,
            socModel = "SM8750",
            timestampMs = 1000L,
        )

        val cool = AdaptiveComputeOrchestrator.decide(base, caps = flagshipCaps)
        val warm = AdaptiveComputeOrchestrator.decide(base.copy(batteryTempCelsius = 40.2f, thermalStatus = 2), caps = flagshipCaps)
        val hot = AdaptiveComputeOrchestrator.decide(base.copy(batteryTempCelsius = 43.8f, thermalStatus = 3), caps = flagshipCaps)

        assertEquals(ComputeTier.TURBO_NIGHT, cool.tier)
        assertEquals(ComputeTier.BALANCED_NIGHT, warm.tier)
        assertEquals(ComputeTier.THERMAL_GUARD, hot.tier)
        assertTrue(cool.allowHeavyInference)
        assertTrue(warm.allowHeavyInference)
        assertFalse(hot.allowHeavyInference)
        assertTrue(cool.estimatedDecodeTokPerSec > warm.estimatedDecodeTokPerSec)
        assertEquals(0.0, hot.estimatedDecodeTokPerSec, 1e-6)
    }

    @Test
    fun iqoo16Sm8975AndBypassChargingUnlockSustainedFlagshipEnvelope() {
        val sm8975Caps = HardwareCapabilities(
            hasQualcommQnnNpu = true,
            hasHexagonV81Npu = true,
            hasNnapi = true,
            hasVulkanGpu = true,
            hasOpenClGpu = true,
            hasArmDotProd = true,
            hasArmFp16 = true,
            cpuCores = 8,
        )
        val sm8975Bypass = DeviceTelemetry(
            batteryPercent = 45f,
            isCharging = false,
            batteryTempCelsius = 43.2f, // Above standard 43.0 C cutoff, below SM8975 43.5 C cutoff
            thermalStatus = 1,
            availableRamMb = 9600L,
            totalRamMb = 16384L,
            isPowerSaveMode = false,
            socModel = "SM8975",
            timestampMs = 2000L,
            isPluggedIn = true,
            isBypassCharging = true,
        )

        assertEquals(43.5f, AdaptiveComputeOrchestrator.effectiveHardCutoffCelsius(sm8975Bypass), 1e-4f)
        assertEquals(
            43.0f,
            AdaptiveComputeOrchestrator.effectiveHardCutoffCelsius(sm8975Bypass.copy(socModel = "SM8750")),
            1e-4f,
        )
        assertEquals(
            "8.5K VC Ice Dome (iQOO 16)",
            AdaptiveComputeOrchestrator.classifyCoolingClass("SM8975"),
        )

        // At 43.2 C, SM8975 with Bypass Charging stays active (BALANCED_NIGHT), whereas SM8750 hits THERMAL_GUARD.
        val sm8975Decision = AdaptiveComputeOrchestrator.decide(sm8975Bypass, caps = sm8975Caps)
        val sm8750Decision = AdaptiveComputeOrchestrator.decide(
            sm8975Bypass.copy(socModel = "SM8750"),
            caps = sm8975Caps,
        )
        assertEquals(ComputeTier.BALANCED_NIGHT, sm8975Decision.tier)
        assertTrue(sm8975Decision.allowHeavyInference)
        assertTrue(sm8975Decision.isBypassCharging)
        assertTrue(sm8975Decision.sustainedRunReady)
        assertEquals(ComputeTier.THERMAL_GUARD, sm8750Decision.tier)
        assertFalse(sm8750Decision.allowHeavyInference)

        // Cool Bypass Charging with 20% battery still unlocks TURBO_NIGHT (direct SoC power bypasses 35% charging floor).
        val coolBypassLowBatt = sm8975Bypass.copy(batteryPercent = 20f, batteryTempCelsius = 34.0f, thermalStatus = 0)
        val turboBypass = AdaptiveComputeOrchestrator.decide(coolBypassLowBatt, caps = sm8975Caps)
        assertEquals(ComputeTier.TURBO_NIGHT, turboBypass.tier)
        assertTrue(turboBypass.sustainedRunReady)
        assertEquals(6, turboBypass.recommendedThreads)
        assertTrue(turboBypass.estimatedDecodeTokPerSec > 50.0)

        // Verify SM8975 NPU probe & Adreno 850 18 MB GMEM execution plan
        val probe = NpuAcceleratorBackend.probeNpu("SM8975")
        assertTrue(probe.htpArchLabel.contains("v81", ignoreCase = true))
        assertTrue(probe.hasElementAccelerator)
        assertTrue(probe.hasAdrenoMatrixAlu)
        assertEquals("1.4", probe.vulkanApiVersion)

        val plan = NpuAcceleratorBackend.buildExecutionPlan(
            caps = sm8975Caps,
            telemetry = coolBypassLowBatt,
            tier = ComputeTier.TURBO_NIGHT,
            preference = AcceleratorPreference.AUTO_HETEROGENEOUS,
            kvQuant = com.nosih.compute.KvCacheQuantType.Q8_0,
            freeRamMb = coolBypassLowBatt.availableRamMb,
            npuProbe = probe,
            cpuTopology = NpuAcceleratorBackend.probeCpuTopology("SM8975"),
            isBypassCharging = true,
        )
        assertTrue(plan.bypassChargingActive)
        assertEquals(100, plan.npuOffloadRatioPercent + plan.gpuOffloadRatioPercent + plan.cpuOffloadRatioPercent)
        assertTrue(plan.adrenoMatrixAluEnabled)
    }

    @Test
    fun kvCacheBudgetComputeHandlesNonFiniteDecodeRateSafely() {
        val budget = KvCacheBudget.compute(
            contextTokens = 16_384,
            quantType = KvCacheQuantType.Q8_0,
            decodeTokPerSec = Double.NaN,
            gpuGmemMb = 18,
        )
        assertTrue(budget.totalCacheMb > 0.0)
        assertTrue(budget.kvReadBandwidthGbPerSec.isFinite())
        assertTrue(budget.gmemResidencyFitPct >= 100.0)
    }
}
