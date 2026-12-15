package com.nosih.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.nosih.NosihRuntime
import com.nosih.compute.ComputeTier
import com.nosih.privacy.NosihOperatingMode
import com.nosih.taskengine.SustainedSoakTier
import com.nosih.ui.theme.MonoStyle
import com.nosih.ui.theme.NosihNeuralPulseDot
import com.nosih.ui.theme.nosihMetallicBorderBrush
import com.nosih.ui.theme.pu
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

/**
 * Live Hardware Telemetry HUD strip rendered at the top of the NOSIH Chat screen.
 * Displays real-time Privacy Operating Mode lock, Global Kill-Switch status,
 * Flagship LFM2.5-8B-A1B MoE status, active NPU/GPU/CPU accelerator, thermal & battery state,
 * free RAM, native inference tok/s, active sensor indicator, and active LoRA adapter checkpoint.
 */
@Composable
fun TelemetryHudBar(modifier: Modifier = Modifier) {
    if (!NosihRuntime.isReady) return
    val c = pu
    val localOnly by NosihRuntime.localOnlyMode.collectAsState()
    val operatingMode by NosihRuntime.privacyGuardian.operatingMode.collectAsState()
    val allPaused by NosihRuntime.privacyGuardian.allSensorsAndAgentsPaused.collectAsState()
    val sensorsPaused by NosihRuntime.sensorEngine.allSensorsPaused.collectAsState()
    val agentsPaused by NosihRuntime.taskCoordinator.globalPaused.collectAsState()
    val sensorBanner by NosihRuntime.sensorEngine.activeSensorBanner.collectAsState()
    val hud by NosihRuntime.orchestrator.hudState.collectAsState()
    val adpf by NosihRuntime.adpfBridge.adpfState.collectAsState()

    val globalKillActive = allPaused || (sensorsPaused && agentsPaused)
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(localOnly, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                withContext(Dispatchers.IO) {
                    runCatching { NosihRuntime.orchestrator.evaluate(localOnly = localOnly) }
                        .onFailure { if (it is CancellationException) throw it }
                }
                delay(3_000L)
            }
        }
    }

    val statusColor = when {
        globalKillActive || hud.computeTier == ComputeTier.THERMAL_GUARD -> c.danger
        operatingMode == NosihOperatingMode.FULLY_OFFLINE -> c.secure
        else -> c.accentSecondary
    }
    val modeLabel = when (operatingMode) {
        NosihOperatingMode.FULLY_OFFLINE -> "OFFLINE · 0-CLOUD"
        NosihOperatingMode.LOCAL_PLUS_INTERNET -> "LOCAL AI + WEB"
        NosihOperatingMode.EXTERNAL_API_AUTHORIZED -> "EXT API (AUTH)"
    }
    val speedLabel = if (hud.tokensPerSec > 0.0) {
        String.format(Locale.US, "%.1f tok/s", hud.tokensPerSec)
    } else {
        String.format(Locale.US, "~%.0f tok/s", hud.estimatedDecodeTokPerSec)
    }
    val freeRamGb = String.format(Locale.US, "%.1fGB free", hud.availableRamMb / 1024.0)
    val tempLabel = String.format(Locale.US, "%.1f°C · %d%%", hud.tempCelsius, hud.batteryPercent)

    Column(modifier = modifier.fillMaxWidth().background(c.surface)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Privacy Operating Mode pill with animated NOSIH neural pulse indicator
            val pillShape = RoundedCornerShape(10.dp)
            Row(
                modifier = Modifier
                    .clip(pillShape)
                    .background(if (operatingMode == NosihOperatingMode.FULLY_OFFLINE) c.secureSoft else c.accentSoft)
                    .border(
                        1.dp,
                        nosihMetallicBorderBrush(accentRim = !globalKillActive),
                        pillShape,
                    )
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NosihNeuralPulseDot(
                    color = statusColor,
                    size = 6.dp,
                    active = !globalKillActive,
                )
                Text(
                    text = modeLabel,
                    style = MonoStyle,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (operatingMode == NosihOperatingMode.FULLY_OFFLINE) c.secure else c.accentText,
                )
            }

            if (globalKillActive) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.dangerSoft)
                        .border(1.dp, c.dangerBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(c.danger),
                    )
                    Text(
                        text = "PAUSED · KILL-SWITCH",
                        style = MonoStyle,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.danger,
                    )
                }
            } else if (sensorsPaused) {
                HudChip(label = "SENSORS PAUSED")
            }

            sensorBanner?.let { banner ->
                HudChip(label = banner)
            }
            HudChip(label = "${hud.activeModelProfile} (${hud.moeActiveParamsLabel})")
            HudChip(label = hud.activeAccelerator)
            HudChip(label = tempLabel)
            if (adpf.bypassChargingActive) {
                HudChip(label = "BYPASS")
            }
            if (adpf.soakTier != SustainedSoakTier.NOMINAL || abs(adpf.thermalSlopeCPerMin) >= 0.05f) {
                val slopeStr = String.format(Locale.US, "%+.2f°C/m", adpf.thermalSlopeCPerMin)
                val soakStr = if (adpf.soakTier != SustainedSoakTier.NOMINAL) {
                    "${adpf.soakTier.displayName} ($slopeStr)"
                } else {
                    slopeStr
                }
                HudChip(label = soakStr)
            }
            HudChip(label = freeRamGb)
            HudChip(label = speedLabel)
            HudChip(label = "LoRA:${hud.activeLoraAdapter}")
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(nosihMetallicBorderBrush(accentRim = false)),
        )
    }
}

@Composable
private fun HudChip(label: String) {
    val c = pu
    val shape = RoundedCornerShape(8.dp)
    Text(
        text = label,
        style = MonoStyle,
        fontSize = 10.5.sp,
        color = c.textSub,
        modifier = Modifier
            .clip(shape)
            .background(c.glass)
            .border(0.75.dp, c.line, shape)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    )
}
