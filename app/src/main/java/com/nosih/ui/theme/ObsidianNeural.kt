package com.nosih.ui.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Signature NOSIH "Obsidian Neural" metallic gradient border brush.
 * Uses a precision diagonal metallic silver-to-slate sheen by default, or an Ice-Cyan -> Silver -> Neural-Violet
 * stroke when [accentRim] is enabled.
 */
@Composable
fun nosihMetallicBorderBrush(accentRim: Boolean = false): Brush {
    val c = pu
    return if (accentRim) {
        Brush.linearGradient(
            colors = listOf(
                c.haloStart.copy(alpha = if (c.dark) 0.78f else 0.65f),
                c.silver.copy(alpha = if (c.dark) 0.52f else 0.75f),
                c.haloEnd.copy(alpha = if (c.dark) 0.72f else 0.58f),
            ),
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                c.cardRimStart.copy(alpha = if (c.dark) 0.85f else 0.95f),
                c.line,
                c.cardRimEnd.copy(alpha = if (c.dark) 0.9f else 0.85f),
            ),
        )
    }
}

/**
 * Precision rounded-squircle metallic-rimmed card modifier (`20.dp` default radius, `1.dp` metallic gradient stroke).
 */
fun Modifier.nosihMetallicCard(
    radius: Dp = 20.dp,
    accentRim: Boolean = false,
    containerColor: Color? = null,
): Modifier = composed {
    val c = pu
    val shape = RoundedCornerShape(radius)
    val fill = containerColor ?: c.surface
    this
        .clip(shape)
        .background(fill)
        .border(1.dp, nosihMetallicBorderBrush(accentRim = accentRim), shape)
}

/**
 * Elevated obsidian-silver pill bar modifier (`28.dp` default radius, `1.dp` gradient metallic border stroke).
 */
fun Modifier.nosihPillBar(
    radius: Dp = 28.dp,
    active: Boolean = false,
    containerColor: Color? = null,
): Modifier = composed {
    val c = pu
    val shape = RoundedCornerShape(radius)
    val fill = containerColor ?: if (c.dark) c.glass else c.surface
    this
        .clip(shape)
        .background(fill)
        .border(1.dp, nosihMetallicBorderBrush(accentRim = active), shape)
}

/**
 * Subtle animated neural status pulse indicator for hero headers, telemetry HUDs, and active model pills.
 */
@Composable
fun NosihNeuralPulseDot(
    modifier: Modifier = Modifier,
    color: Color = pu.accent,
    size: Dp = 8.dp,
    active: Boolean = true,
) {
    val pulseState: State<Float>? = if (active) {
        val transition = rememberInfiniteTransition(label = "nosihNeuralPulse")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "pulseWave",
        )
    } else {
        null
    }
    Canvas(modifier = modifier.size(size * 2.1f)) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val coreRadius = this.size.minDimension * 0.24f
        if (pulseState != null) {
            val pulse = pulseState.value
            val ringRadius = coreRadius + (this.size.minDimension * 0.26f) * pulse
            val ringAlpha = (1f - pulse) * 0.45f
            drawCircle(
                color = color.copy(alpha = ringAlpha),
                radius = ringRadius,
                center = center,
            )
        }
        drawCircle(color = color, radius = coreRadius, center = center)
    }
}

/**
 * Bespoke NOSIH "Obsidian Neural" metallic-silver-on-obsidian emblem with a subtle breathing Ice-Cyan
 * and Neural-Violet halo. Used on hero headers and the NOSIH Intelligence Hub identity badge.
 */
@Composable
fun NosihNeuralHalo(
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
    active: Boolean = true,
) {
    val c = pu
    val glowAlphaState: State<Float>? = if (active) {
        val transition = rememberInfiniteTransition(label = "nosihNeuralHalo")
        transition.animateFloat(
            initialValue = 0.24f,
            targetValue = 0.52f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "haloBreath",
        )
    } else {
        null
    }
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size)) {
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val center = Offset(cx, cy)
            val radius = this.size.minDimension / 2f

            // Ambient radial Ice-Cyan -> Neural-Violet halo (read inside Canvas draw scope to avoid recomposition)
            val haloFactor = glowAlphaState?.value ?: 0.18f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        c.haloStart.copy(alpha = haloFactor),
                        c.haloEnd.copy(alpha = haloFactor * 0.45f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
            )

            // Obsidian core disc with metallic rim
            val discRadius = radius * 0.78f
            drawCircle(
                color = if (c.dark) Color(0xFF0D1017) else Color(0xFFFFFFFF),
                radius = discRadius,
                center = center,
            )
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(c.silver, c.haloStart, c.haloEnd),
                    start = Offset(cx - discRadius, cy - discRadius),
                    end = Offset(cx + discRadius, cy + discRadius),
                ),
                radius = discRadius,
                center = center,
                style = Stroke(width = 1.25.dp.toPx()),
            )

            // Metallic neural node lattice (6 orbital nodes + central Ice-Cyan core)
            val orbit = discRadius * 0.52f
            val nodeRadius = (discRadius * 0.11f).coerceAtLeast(1.3f)
            val strokePx = (discRadius * 0.08f).coerceAtLeast(1.1f)
            val metallicStroke = if (c.dark) c.silver.copy(alpha = 0.85f) else Color(0xFF2B3545).copy(alpha = 0.85f)
            val pts = List(6) { i ->
                val angle = (i * 60.0 - 90.0) * PI / 180.0
                Offset(cx + (orbit * cos(angle)).toFloat(), cy + (orbit * sin(angle)).toFloat())
            }
            for (i in pts.indices) {
                val p = pts[i]
                val next = pts[(i + 1) % pts.size]
                drawLine(
                    color = metallicStroke.copy(alpha = 0.45f),
                    start = p,
                    end = next,
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round,
                )
                if (i % 2 == 0) {
                    drawLine(
                        color = c.haloStart.copy(alpha = 0.65f),
                        start = center,
                        end = p,
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round,
                    )
                }
                drawCircle(
                    color = if (i % 2 == 0) c.haloStart else metallicStroke,
                    radius = nodeRadius,
                    center = p,
                )
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White, c.haloStart),
                    center = center,
                    radius = nodeRadius * 1.8f,
                ),
                radius = nodeRadius * 1.55f,
                center = center,
            )
        }
    }
}
