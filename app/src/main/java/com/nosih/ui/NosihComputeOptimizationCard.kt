package com.nosih.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nosih.ui.theme.MonoStyle
import com.nosih.ui.theme.PuIcons
import com.nosih.ui.theme.pu
import java.util.Locale

/**
 * Pure, decoupled UI state for the Heterogeneous Compute Optimization Card.
 * Designed so `NosihDashboardScreen` can bind live orchestrator telemetry without tight compile coupling.
 */
@Immutable
data class HeterogeneousComputeUiState(
    val socLabel: String = "Snapdragon 8 Elite (SM8750)",
    val npuLabel: String = "Hexagon HTP QNN",
    val gpuLabel: String = "Adreno 830 Vulkan",
    val cpuBigCoresLabel: String = "2x Prime + 6x Perf",
    val selectedMode: String = "AUTO",
    val selectedKvQuant: String = "Q8_0",
    val prefillBackend: String = "Hexagon NPU + Vulkan GPU",
    val decodeBackend: String = "Vulkan GPU + ARMv9 NEON",
    val npuPercent: Int = 45,
    val gpuPercent: Int = 35,
    val cpuPercent: Int = 20,
    val gpuOffloadLayers: Int = 24,
    val totalLayers: Int = 24,
    val kvCacheRamMb: Long = 288L,
    val kvSavingsPercent: Int = 50,
    val prefixCacheHitRatePercent: Int = 84,
    val adpfHeadroomLabel: String = "Nominal (0.92)",
    val estimatedPrefillTps: Double = 320.0,
    val estimatedDecodeTps: Double = 31.4,
    val lastMicrobenchSummary: String? = null,
    val busy: Boolean = false,
)

/**
 * Pure callback contract for heterogeneous compute controls and native SIMD micro-benchmarking.
 */
interface HeterogeneousComputeActions {
    fun onSelectAcceleratorMode(mode: String) {}
    fun onSelectKvQuant(quant: String) {}
    fun onRunNativeSimdMicrobench() {}
}

private val ACCELERATOR_MODE_OPTIONS: List<Pair<String, String>> = listOf(
    "AUTO" to "Auto",
    "NPU" to "NPU",
    "GPU" to "GPU",
    "CPU" to "CPU",
    "ECO" to "Eco",
)

private val KV_QUANT_OPTIONS: List<Pair<String, String>> = listOf(
    "FP16" to "Baseline",
    "Q8_0" to "-50% RAM",
    "Q4_0" to "-72% RAM",
)

/**
 * Self-contained Compose card visualizing live NPU / GPU / CPU heterogeneous workload split,
 * prefill vs. decode backend routing, KV-cache quantization, ADPF thermal headroom,
 * and interactive accelerator / native C++17 SIMD micro-benchmark controls.
 */
@Composable
fun NosihComputeOptimizationCard(
    state: HeterogeneousComputeUiState,
    actions: HeterogeneousComputeActions,
    modifier: Modifier = Modifier,
) {
    val c = pu
    val npuColor = c.accent
    val gpuColor = if (c.dark) Color(0xFF4C9AFF) else Color(0xFF1D6FE2)
    val cpuColor = if (c.dark) Color(0xFF34C77B) else Color(0xFF1A8E52)

    val safeNpu = state.npuPercent.coerceIn(0, 100)
    val safeGpu = state.gpuPercent.coerceIn(0, 100)
    val safeCpu = state.cpuPercent.coerceIn(0, 100)
    val splitTotal = (safeNpu + safeGpu + safeCpu).coerceAtLeast(1)

    val isThermalWarning = state.adpfHeadroomLabel.contains("throttl", ignoreCase = true) ||
        state.adpfHeadroomLabel.contains("severe", ignoreCase = true) ||
        state.adpfHeadroomLabel.contains("critical", ignoreCase = true) ||
        state.adpfHeadroomLabel.contains("hot", ignoreCase = true)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.surface)
            .border(1.dp, c.line, RoundedCornerShape(16.dp))
            .padding(14.dp),
    ) {
        // Header Row: Title + SoC + Active Mode Pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.accentSoft)
                        .border(1.dp, c.accentBorder, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = PuIcons.Bolt,
                        contentDescription = null,
                        tint = c.accentText,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Heterogeneous NPU · GPU · CPU",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = state.socLabel,
                        style = MonoStyle.copy(fontSize = 11.sp, color = c.textSub),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            ComputeStatusPill(
                text = state.selectedMode.uppercase(Locale.US),
                bg = c.liveBg,
                fg = c.liveText,
                border = c.liveBorder,
            )
        }

        Spacer(Modifier.height(10.dp))

        // Hardware Topology Chips (NPU / GPU / CPU Big Cores)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            HardwareUnitChip(
                tag = "NPU",
                label = state.npuLabel,
                dotColor = npuColor,
                modifier = Modifier.weight(1f),
            )
            HardwareUnitChip(
                tag = "GPU",
                label = state.gpuLabel,
                dotColor = gpuColor,
                modifier = Modifier.weight(1f),
            )
            HardwareUnitChip(
                tag = "CPU",
                label = state.cpuBigCoresLabel,
                dotColor = cpuColor,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(12.dp))

        // Live 3-Segment Horizontal Workload Split Bar (NPU % | GPU % | CPU %)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Live Compute Split",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = c.text2,
            )
            Text(
                text = "NPU $safeNpu% · GPU $safeGpu% · CPU $safeCpu%",
                style = MonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = c.text),
            )
        }

        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(c.sunken)
                .border(1.dp, c.lineSoft, RoundedCornerShape(999.dp)),
        ) {
            if (safeNpu + safeGpu + safeCpu == 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .background(c.line),
                )
            } else {
                if (safeNpu > 0) {
                    Box(
                        modifier = Modifier
                            .weight(safeNpu.toFloat() / splitTotal.toFloat())
                            .fillMaxHeight()
                            .background(npuColor),
                    )
                }
                if (safeGpu > 0) {
                    Box(
                        modifier = Modifier
                            .weight(safeGpu.toFloat() / splitTotal.toFloat())
                            .fillMaxHeight()
                            .background(gpuColor),
                    )
                }
                if (safeCpu > 0) {
                    Box(
                        modifier = Modifier
                            .weight(safeCpu.toFloat() / splitTotal.toFloat())
                            .fillMaxHeight()
                            .background(cpuColor),
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SplitLegendItem(label = "NPU", percent = safeNpu, color = npuColor)
            SplitLegendItem(label = "GPU", percent = safeGpu, color = gpuColor)
            SplitLegendItem(label = "CPU", percent = safeCpu, color = cpuColor)
        }

        Spacer(Modifier.height(12.dp))

        // Prefill vs Decode Backend Routing Panel
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(c.sunken)
                .border(1.dp, c.lineSoft, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PipelineRoutingRow(
                stage = "Prefill",
                backend = state.prefillBackend,
                tps = state.estimatedPrefillTps,
                accentColor = npuColor,
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(c.lineSoft),
            )
            PipelineRoutingRow(
                stage = "Decode",
                backend = state.decodeBackend,
                tps = state.estimatedDecodeTps,
                accentColor = gpuColor,
            )
        }

        Spacer(Modifier.height(10.dp))

        // 2x2 Key Telemetry Grid: GPU Offload, KV-Cache RAM, Prefix Hit Rate, ADPF Thermal Headroom
        val kvSavingsSuffix = if (state.kvSavingsPercent > 0) {
            "${state.selectedKvQuant} -${state.kvSavingsPercent}%"
        } else {
            "${state.selectedKvQuant} 0%"
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ComputeMetricTile(
                label = "GPU Layer Offload",
                value = "${state.gpuOffloadLayers}/${state.totalLayers} layers",
                modifier = Modifier.weight(1f),
            )
            ComputeMetricTile(
                label = "KV-Cache RAM",
                value = "${state.kvCacheRamMb} MB ($kvSavingsSuffix)",
                valueColor = if (state.kvSavingsPercent > 0) cpuColor else c.text,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ComputeMetricTile(
                label = "Prefix-Cache Hit Rate",
                value = "${state.prefixCacheHitRatePercent.coerceIn(0, 100)}%",
                modifier = Modifier.weight(1f),
            )
            ComputeMetricTile(
                label = "ADPF Thermal Headroom",
                value = state.adpfHeadroomLabel,
                valueColor = if (isThermalWarning) c.danger else c.text,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(12.dp))

        // Interactive 5-Pill Accelerator Mode Selector
        Text(
            text = "Accelerator Mode",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = c.textSub,
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(c.segmentBg)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for ((modeCode, label) in ACCELERATOR_MODE_OPTIONS) {
                val selected = state.selectedMode.equals(modeCode, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) c.segmentOn else Color.Transparent)
                        .then(
                            if (selected) {
                                Modifier.border(1.dp, c.accentBorder, RoundedCornerShape(9.dp))
                            } else {
                                Modifier
                            },
                        )
                        .clickable(
                            enabled = !state.busy,
                            role = Role.RadioButton,
                            onClick = { actions.onSelectAcceleratorMode(modeCode) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) c.accentText else c.text2,
                        maxLines = 1,
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Interactive 3-Pill KV-Cache Quantization Selector
        Text(
            text = "KV-Cache Quantization",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = c.textSub,
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(c.segmentBg)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for ((quantCode, hint) in KV_QUANT_OPTIONS) {
                val selected = state.selectedKvQuant.equals(quantCode, ignoreCase = true)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) c.segmentOn else Color.Transparent)
                        .then(
                            if (selected) {
                                Modifier.border(1.dp, c.accentBorder, RoundedCornerShape(9.dp))
                            } else {
                                Modifier
                            },
                        )
                        .clickable(
                            enabled = !state.busy,
                            role = Role.RadioButton,
                            onClick = { actions.onSelectKvQuant(quantCode) },
                        )
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = quantCode,
                        style = MonoStyle.copy(
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) c.accentText else c.text,
                        ),
                        maxLines = 1,
                    )
                    Text(
                        text = hint,
                        fontSize = 10.sp,
                        color = if (selected) c.text2 else c.textSub,
                        maxLines = 1,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Native C++17 SIMD Micro-Benchmark Action Button
        Button(
            onClick = actions::onRunNativeSimdMicrobench,
            enabled = !state.busy,
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = c.primary,
                contentColor = c.onPrimary,
                disabledContainerColor = c.primary.copy(alpha = 0.45f),
                disabledContentColor = c.onPrimary.copy(alpha = 0.8f),
            ),
        ) {
            if (state.busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = c.onPrimary,
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Running C++17 SIMD Micro-Benchmark…",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Text(
                    text = "Run Native C++17 SIMD Q8/FP32 Micro-Benchmark",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (!state.lastMicrobenchSummary.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.sunken)
                    .border(1.dp, c.lineSoft, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(
                    text = "Last SIMD Micro-Benchmark",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.textSub,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = state.lastMicrobenchSummary,
                    style = MonoStyle.copy(fontSize = 11.sp, color = c.text),
                )
            }
        }
    }
}

@Composable
private fun ComputeStatusPill(
    text: String,
    bg: Color,
    fg: Color,
    border: Color,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(999.dp))
            .padding(horizontal = 9.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            style = MonoStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = fg),
            maxLines = 1,
        )
    }
}

@Composable
private fun HardwareUnitChip(
    tag: String,
    label: String,
    dotColor: Color,
    modifier: Modifier = Modifier,
) {
    val c = pu
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(c.chip)
            .border(1.dp, c.lineSoft, RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                text = tag,
                style = MonoStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = c.textSub),
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = c.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SplitLegendItem(
    label: String,
    percent: Int,
    color: Color,
) {
    val c = pu
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = "$label $percent%",
            style = MonoStyle.copy(fontSize = 11.sp, color = c.text2),
        )
    }
}

@Composable
private fun PipelineRoutingRow(
    stage: String,
    backend: String,
    tps: Double,
    accentColor: Color,
) {
    val c = pu
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(accentColor.copy(alpha = 0.16f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = stage,
                    style = MonoStyle.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accentColor,
                    ),
                )
            }
            Text(
                text = backend,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = c.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = formatTokPerSec(tps),
            style = MonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.text),
            maxLines = 1,
        )
    }
}

@Composable
private fun ComputeMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = pu.text,
) {
    val c = pu
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(c.sunken)
            .border(1.dp, c.lineSoft, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            fontSize = 10.5.sp,
            color = c.textSub,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = valueColor),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun formatTokPerSec(tps: Double): String {
    val clamped = if (tps.isFinite() && tps >= 0.0) tps else 0.0
    return if (clamped >= 100.0) {
        String.format(Locale.US, "%.0f tok/s", clamped)
    } else {
        String.format(Locale.US, "%.1f tok/s", clamped)
    }
}
