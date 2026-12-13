/**
 * Floating Picture-in-Picture preview overlay with damped-velocity drag physics and live touch forwarding for hidden VirtualDisplay tasks.
 */
package com.nosih.vdisplay

import android.content.Context
import android.graphics.Bitmap
import android.hardware.display.DisplayManager
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.Display
import android.view.MotionEvent
import android.view.ViewTreeObserver
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nosih.core.run.ManualControl
import com.nosih.ui.theme.PuIcons
import com.nosih.ui.theme.pu
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

// ---------- PiP Physics (Velocity-projected corner snapping + critically damped spring) ----------

/**
 * Pure gesture physics for the floating Picture-in-Picture preview window.
 * Projects release velocity with exponential deceleration, selects the nearest corner, and settles
 * via a critically damped spring (`dampingRatio = 1f`, `response = 0.4s`) that never overshoots.
 */
object PipPhysics {
    enum class Corner { TopStart, TopEnd, BottomStart, BottomEnd }

    data class Bounds(
        val width: Float,
        val height: Float,
        val pipWidth: Float,
        val pipHeight: Float,
        val margin: Float,
        val top: Float,
        val bottom: Float,
    ) {
        fun position(c: Corner): Pair<Float, Float> {
            val left = margin
            val right = maxOf(left, width - pipWidth - margin)
            val upper = top + margin
            val lower = maxOf(upper, height - pipHeight - bottom - margin)
            return when (c) {
                Corner.TopStart -> left to upper
                Corner.TopEnd -> right to upper
                Corner.BottomStart -> left to lower
                Corner.BottomEnd -> right to lower
            }
        }
    }

    private const val DECELERATION = 0.998f
    private const val MAX_DT = 0.032f
    private const val REST_DISTANCE = 0.5f
    private const val REST_VELOCITY = 5f

    fun restingInsets(
        collapsedTop: Float,
        collapsedBottom: Float,
        safeTop: Float,
        safeBottom: Float,
        collapsedShare: Float,
    ): Pair<Float, Float> {
        val s = collapsedShare.coerceIn(0f, 1f)
        fun at(safe: Float, collapsed: Float) = safe + (collapsed - safe) * s
        return at(safeTop, collapsedTop) to at(safeBottom, collapsedBottom)
    }

    fun project(velocity: Float): Float = (velocity / 1000f) * DECELERATION / (1f - DECELERATION)

    fun snapCorner(x: Float, y: Float, vx: Float, vy: Float, bounds: Bounds): Corner {
        val px = x + project(vx)
        val py = y + project(vy)
        return Corner.entries.minBy { c ->
            val (cx, cy) = bounds.position(c)
            hypot(cx - px, cy - py)
        }
    }

    data class Motion(val position: Float, val velocity: Float)

    class Spring(response: Float = 0.4f, dampingRatio: Float = 1f) {
        private val stiffness = (2 * PI / response).pow(2).toFloat()
        private val damping = (4 * PI * dampingRatio / response).toFloat()

        fun step(m: Motion, target: Float, dt: Float): Motion {
            val t = dt.coerceIn(0f, MAX_DT)
            val v = m.velocity + (-stiffness * (m.position - target) - damping * m.velocity) * t
            return Motion(m.position + v * t, v)
        }

        fun settled(m: Motion, target: Float): Boolean =
            abs(m.position - target) < REST_DISTANCE && abs(m.velocity) < REST_VELOCITY
    }
}

// ---------- PiP Sizing (aspect-preserving pinch scale) ----------

object PipSizing {
    const val MIN_SCALE = 0.65f
    const val MAX_SCALE = 1.8f

    fun scale(value: Float): Float = if (value.isFinite()) value.coerceIn(MIN_SCALE, MAX_SCALE) else 1f

    data class Size(val width: Float, val height: Float)

    fun fit(
        baseWidth: Float,
        aspect: Float,
        availableWidth: Float,
        availableHeight: Float,
        inset: Float,
    ): Size {
        val ratio = aspect.takeIf { it.isFinite() && it > 0f } ?: 2.2f
        val width = availableWidth.coerceAtLeast(1f)
        val height = availableHeight.coerceAtLeast(1f)
        val padding = min(inset.coerceAtLeast(0f), min(width / 2f, height / 2f))
        val content = min((baseWidth - padding).coerceAtLeast(0.1f), min(width - padding, (height - padding) / ratio))
        return Size(content + padding, content * ratio + padding)
    }
}

// ---------- VirtualScreenTouch (Focus-Safe Deferred Down + Multi-touch Stream) ----------

internal const val MAX_STREAM_POINTERS = 5
internal const val HOLD_FLUSH_MS = 95L
internal const val FOCUS_SETTLE_MIN_MS = 65L
internal const val FOCUS_SETTLE_MAX_MS = 110L
internal const val POST_FOCUS_GAIN_MARGIN_MS = 25L
internal const val TAP_HOLD_MS = 45L
internal const val MIN_INTER_GESTURE_GAP_MS = 42L
internal const val MIN_TAP_DURATION_MS = 45L

internal class TouchEventPacket(
    val controlVersion: Long,
    val action: Int,
    val downTime: Long,
    val eventTime: Long,
    val pointerIds: IntArray,
    val normXs: FloatArray,
    val normYs: FloatArray,
    val movedBeyondSlop: Boolean = false,
    val isDeferredTap: Boolean = false,
)

internal data class PointerSample(
    val id: Long,
    val x: Float,
    val y: Float,
    val pressed: Boolean,
    val canceled: Boolean = false,
)

internal class ActivePointerSlot(
    val slot: Int,
    var normX: Float,
    var normY: Float,
)

/**
 * Focus-safe deferred-down + touch-slop deadzone clamping state machine for streaming interactive
 * touches from the floating PiP preview onto the hidden VirtualDisplay.
 */
internal class StreamTouchTracker(
    private val touchSlop: Float,
    private val controlVersion: Long,
) {
    private val active = LinkedHashMap<Long, ActivePointerSlot>()
    private var downTime: Long = 0L
    private var primaryId: Long = 0L
    private var startX: Float = 0f
    private var startY: Float = 0f
    private var slopUnlocked: Boolean = false
    private var downFlushed: Boolean = false

    val hasActivePointers: Boolean get() = active.isNotEmpty()
    val isDownFlushed: Boolean get() = downFlushed

    private fun allocSlot(): Int? {
        val used = active.values.mapTo(HashSet()) { it.slot }
        return (0 until MAX_STREAM_POINTERS).firstOrNull { it !in used }
    }

    private fun snapshotArrays(): Triple<IntArray, FloatArray, FloatArray> {
        val ordered = active.values.sortedBy { it.slot }
        val n = ordered.size
        return Triple(
            IntArray(n) { ordered[it].slot },
            FloatArray(n) { ordered[it].normX },
            FloatArray(n) { ordered[it].normY },
        )
    }

    private fun indexOfSlot(slot: Int): Int =
        active.values.sortedBy { it.slot }.indexOfFirst { it.slot == slot }

    fun onDown(id: Long, x: Float, y: Float, width: Int, height: Int, downTimeMs: Long) {
        active.clear()
        downTime = downTimeMs
        primaryId = id
        startX = x
        startY = y
        slopUnlocked = false
        downFlushed = false
        active[id] = ActivePointerSlot(
            slot = 0,
            normX = normalizeTouchCoord(x, width),
            normY = normalizeTouchCoord(y, height),
        )
    }

    fun flushPendingDown(flushTimeMs: Long): TouchEventPacket? {
        if (active.isEmpty() || downFlushed) return null
        downFlushed = true
        downTime = maxOf(downTime, flushTimeMs)
        val (ids, xs, ys) = snapshotArrays()
        return TouchEventPacket(
            controlVersion = controlVersion,
            action = MotionEvent.ACTION_DOWN,
            downTime = downTime,
            eventTime = downTime,
            pointerIds = ids,
            normXs = xs,
            normYs = ys,
            movedBeyondSlop = slopUnlocked,
        )
    }

    fun onPointerEvent(
        changes: List<PointerSample>,
        width: Int,
        height: Int,
        eventTimeMs: Long,
    ): List<TouchEventPacket> {
        if (active.isEmpty()) return emptyList()
        if (changes.any { it.canceled }) {
            return listOfNotNull(cancelRemaining(eventTimeMs))
        }
        val out = ArrayList<TouchEventPacket>(4)

        if (!slopUnlocked) {
            if (changes.any { it.pressed && it.id !in active }) {
                slopUnlocked = true
            } else {
                val primary = changes.firstOrNull { it.id == primaryId }
                if (primary != null && primary.pressed && hypot(primary.x - startX, primary.y - startY) > touchSlop) {
                    slopUnlocked = true
                }
            }
        }

        // Flush deferred ACTION_DOWN immediately when drag/multi-touch unlocks slop
        if (slopUnlocked && !downFlushed) {
            flushPendingDown(eventTimeMs)?.let(out::add)
        }

        // Handle newly pressed secondary pointers
        for (c in changes) {
            if (c.pressed && c.id !in active) {
                val slot = allocSlot() ?: continue
                active[c.id] = ActivePointerSlot(
                    slot = slot,
                    normX = normalizeTouchCoord(c.x, width),
                    normY = normalizeTouchCoord(c.y, height),
                )
                val idx = indexOfSlot(slot)
                val (ids, xs, ys) = snapshotArrays()
                val action = MotionEvent.ACTION_POINTER_DOWN or (idx shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
                out += TouchEventPacket(controlVersion, action, downTime, eventTimeMs, ids, xs, ys, movedBeyondSlop = true)
            }
        }

        // Update active pointer positions if slop is unlocked
        var anyMoved = false
        if (slopUnlocked) {
            for (c in changes) {
                val entry = active[c.id] ?: continue
                if (!c.pressed) continue
                val nx = normalizeTouchCoord(c.x, width)
                val ny = normalizeTouchCoord(c.y, height)
                if (nx != entry.normX || ny != entry.normY) {
                    entry.normX = nx
                    entry.normY = ny
                    anyMoved = true
                }
            }
            if (anyMoved && downFlushed) {
                val (ids, xs, ys) = snapshotArrays()
                out += TouchEventPacket(controlVersion, MotionEvent.ACTION_MOVE, downTime, eventTimeMs, ids, xs, ys, movedBeyondSlop = true)
            }
        }

        // Handle pointer lifts
        val lifted = changes.filter { !it.pressed && it.id in active }
        for (c in lifted) {
            val entry = active[c.id] ?: continue
            if (active.size == 1) {
                val (ids, xs, ys) = snapshotArrays()
                active.remove(c.id)
                if (!downFlushed) {
                    // Quick tap inside slop before HOLD_FLUSH_MS -> emit atomic deferred tap at exact start point
                    out += TouchEventPacket(
                        controlVersion = controlVersion,
                        action = MotionEvent.ACTION_UP,
                        downTime = downTime,
                        eventTime = eventTimeMs,
                        pointerIds = ids,
                        normXs = xs,
                        normYs = ys,
                        movedBeyondSlop = false,
                        isDeferredTap = true,
                    )
                } else {
                    out += TouchEventPacket(
                        controlVersion = controlVersion,
                        action = MotionEvent.ACTION_UP,
                        downTime = downTime,
                        eventTime = maxOf(eventTimeMs, downTime + MIN_TAP_DURATION_MS),
                        pointerIds = ids,
                        normXs = xs,
                        normYs = ys,
                        movedBeyondSlop = slopUnlocked,
                    )
                }
            } else {
                val idx = indexOfSlot(entry.slot)
                val (ids, xs, ys) = snapshotArrays()
                val action = MotionEvent.ACTION_POINTER_UP or (idx shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
                active.remove(c.id)
                out += TouchEventPacket(controlVersion, action, downTime, eventTimeMs, ids, xs, ys, movedBeyondSlop = true)
            }
        }
        return out
    }

    fun cancelRemaining(eventTimeMs: Long): TouchEventPacket? {
        if (active.isEmpty()) return null
        val (ids, xs, ys) = snapshotArrays()
        active.clear()
        if (!downFlushed) return null
        return TouchEventPacket(
            controlVersion = controlVersion,
            action = MotionEvent.ACTION_CANCEL,
            downTime = downTime,
            eventTime = eventTimeMs,
            pointerIds = ids,
            normXs = xs,
            normYs = ys,
        )
    }
}

/**
 * Interactive touch passthrough modifier for the expanded VirtualDisplay preview pane.
 * Streams multi-touch events when supported by the backend, falling back cleanly to `tap` / `swipe`.
 */
@Composable
internal fun Modifier.virtualScreenTouch(
    pipInput: NosihPipInput,
    enabled: Boolean,
    imageWidth: Int,
    imageHeight: Int,
): Modifier {
    val currentInput by rememberUpdatedState(pipInput)
    val currentEnabled by rememberUpdatedState(enabled)
    val hostView = LocalView.current
    val hostFocusGainAt = remember { AtomicLong(0L) }

    DisposableEffect(hostView) {
        val listener = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            if (hasFocus) hostFocusGainAt.set(SystemClock.uptimeMillis())
        }
        val vto = hostView.viewTreeObserver
        if (vto.isAlive) {
            vto.addOnWindowFocusChangeListener(listener)
        }
        onDispose {
            val currentVto = hostView.viewTreeObserver
            if (currentVto.isAlive) {
                currentVto.removeOnWindowFocusChangeListener(listener)
            }
        }
    }

    if (!enabled) return this

    return this.pointerInput(imageWidth, imageHeight) {
        val touchSlop = viewConfiguration.touchSlop
        coroutineScope {
            val channel = Channel<TouchEventPacket>(capacity = 64)
            val consumer = launch(Dispatchers.IO) {
                consumeTouchStream(channel, { currentInput }, hostFocusGainAt)
            }
            try {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!currentEnabled) return@awaitEachGesture
                    val mapped = previewPoint(
                        x = down.position.x,
                        y = down.position.y,
                        viewWidth = size.width,
                        viewHeight = size.height,
                        imageWidth = imageWidth.coerceAtLeast(1),
                        imageHeight = imageHeight.coerceAtLeast(1),
                    ) ?: return@awaitEachGesture

                    val version = currentInput.controlVersion
                    val tracker = StreamTouchTracker(touchSlop, version)
                    val downTime = SystemClock.uptimeMillis()
                    tracker.onDown(down.id.value, mapped.first.toFloat(), mapped.second.toFloat(), imageWidth, imageHeight, downTime)
                    down.consume()

                    val flushJob: Job = launch {
                        delay(HOLD_FLUSH_MS)
                        tracker.flushPendingDown(SystemClock.uptimeMillis())?.let { channel.trySend(it) }
                    }

                    val trail = ArrayList<Pair<Float, Float>>(16).apply {
                        add(normalizeTouchCoord(mapped.first.toFloat(), imageWidth) to normalizeTouchCoord(mapped.second.toFloat(), imageHeight))
                    }

                    try {
                        while (tracker.hasActivePointers) {
                            val event = awaitPointerEvent()
                            val now = SystemClock.uptimeMillis()
                            val samples = event.changes.map { ch ->
                                val pt = previewPoint(
                                    x = ch.position.x,
                                    y = ch.position.y,
                                    viewWidth = size.width,
                                    viewHeight = size.height,
                                    imageWidth = imageWidth.coerceAtLeast(1),
                                    imageHeight = imageHeight.coerceAtLeast(1),
                                )
                                val px = pt?.first?.toFloat() ?: ch.position.x.coerceIn(0f, imageWidth.toFloat())
                                val py = pt?.second?.toFloat() ?: ch.position.y.coerceIn(0f, imageHeight.toFloat())
                                if (ch.pressed && ch.id == down.id) {
                                    trail.add(normalizeTouchCoord(px, imageWidth) to normalizeTouchCoord(py, imageHeight))
                                }
                                ch.consume()
                                PointerSample(ch.id.value, px, py, ch.pressed, canceled = false)
                            }
                            for (pkt in tracker.onPointerEvent(samples, imageWidth, imageHeight, now)) {
                                if (pkt.action == MotionEvent.ACTION_UP && pkt.movedBeyondSlop && trail.size >= 2) {
                                    // Stream packet handles privileged mode; fallback swipe handles standard mode
                                    val sent = channel.trySend(pkt).isSuccess
                                    if (!sent) {
                                        launch(Dispatchers.IO) {
                                            currentInput.swipe(version, trail.toList(), (now - downTime).coerceIn(80L, 1200L))
                                        }
                                    }
                                } else {
                                    channel.trySend(pkt)
                                }
                            }
                        }
                    } finally {
                        flushJob.cancel()
                        tracker.cancelRemaining(SystemClock.uptimeMillis())?.let { channel.trySend(it) }
                    }
                }
            } finally {
                withContext(NonCancellable) {
                    channel.close()
                    consumer.cancel()
                }
            }
        }
    }
}

private suspend fun consumeTouchStream(
    channel: ReceiveChannel<TouchEventPacket>,
    inputProvider: () -> NosihPipInput,
    hostFocusGainAt: AtomicLong,
) {
    var lastGestureEndAt = 0L
    val dragPoints = ArrayList<Pair<Float, Float>>()
    var dragStartMs = 0L
    var streamSupported = true

    for (pkt in channel) {
        val input = inputProvider()
        if (pkt.isDeferredTap) {
            val now = SystemClock.uptimeMillis()
            val sinceFocus = now - hostFocusGainAt.get()
            val focusWait = if (sinceFocus in 0 until FOCUS_SETTLE_MAX_MS) {
                (POST_FOCUS_GAIN_MARGIN_MS).coerceAtMost(FOCUS_SETTLE_MAX_MS - sinceFocus)
            } else {
                FOCUS_SETTLE_MIN_MS
            }
            val gapWait = (lastGestureEndAt + MIN_INTER_GESTURE_GAP_MS - now).coerceAtLeast(0L)
            val wait = maxOf(focusWait, gapWait)
            if (wait > 0L) delay(wait)
            val tapDown = SystemClock.uptimeMillis()
            val streamed = streamSupported && input.injectTouch(
                pkt.controlVersion, MotionEvent.ACTION_DOWN, tapDown, tapDown,
                pkt.pointerIds, pkt.normXs, pkt.normYs,
            )
            if (streamed) {
                delay(TAP_HOLD_MS)
                input.injectTouch(
                    pkt.controlVersion, MotionEvent.ACTION_UP, tapDown, SystemClock.uptimeMillis(),
                    pkt.pointerIds, pkt.normXs, pkt.normYs,
                )
            } else {
                streamSupported = false
                if (pkt.normXs.isNotEmpty() && pkt.normYs.isNotEmpty()) {
                    input.tap(pkt.controlVersion, pkt.normXs[0], pkt.normYs[0])
                }
            }
            lastGestureEndAt = SystemClock.uptimeMillis()
            continue
        }

        if (pkt.action == MotionEvent.ACTION_DOWN) {
            dragPoints.clear()
            dragStartMs = pkt.downTime
            if (pkt.normXs.isNotEmpty() && pkt.normYs.isNotEmpty()) {
                dragPoints += pkt.normXs[0] to pkt.normYs[0]
            }
        } else if (pkt.action == MotionEvent.ACTION_MOVE && pkt.normXs.isNotEmpty() && pkt.normYs.isNotEmpty()) {
            dragPoints += pkt.normXs[0] to pkt.normYs[0]
        }

        val ok = streamSupported && input.injectTouch(
            pkt.controlVersion, pkt.action, pkt.downTime, pkt.eventTime,
            pkt.pointerIds, pkt.normXs, pkt.normYs,
        )
        if (!ok) {
            streamSupported = false
            if (pkt.action == MotionEvent.ACTION_UP) {
                if (pkt.movedBeyondSlop && dragPoints.size >= 2) {
                    val dur = (pkt.eventTime - dragStartMs).coerceIn(80L, 1200L)
                    input.swipe(pkt.controlVersion, dragPoints.toList(), dur)
                } else if (pkt.normXs.isNotEmpty() && pkt.normYs.isNotEmpty()) {
                    input.tap(pkt.controlVersion, pkt.normXs[0], pkt.normYs[0])
                }
            }
        }
        if (pkt.action == MotionEvent.ACTION_UP || pkt.action == MotionEvent.ACTION_CANCEL) {
            lastGestureEndAt = SystemClock.uptimeMillis()
            dragPoints.clear()
        }
    }
}

// ---------- PiP UI State & Local Vector Icons ----------

enum class NosihPipMode {
    WORKING,
    INTERACTIVE,
    PAUSED,
    NEEDS_USER,
    PROTECTED,
    DONE,
}

data class NosihPipUiState(
    val visible: Boolean = false,
    val expanded: Boolean = false,
    val minimized: Boolean = false,
    val mode: NosihPipMode = NosihPipMode.WORKING,
    val statusLabel: String? = null,
    val activeAppName: String? = null,
)

private object PipLocalIcons {
    private fun stroke(name: String, width: Float, vararg paths: String): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        for (d in paths) {
            b.addPath(
                pathData = addPathNodes(d),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return b.build()
    }

    val Pause by lazy { stroke("pip_pause", 2.2f, "M8 5v14M16 5v14") }
    val Play by lazy { stroke("pip_play", 2.2f, "M7 5l12 7-12 7z") }
    val Stop by lazy { stroke("pip_stop", 2.2f, "M6 6h12v12H6z") }
    val Hand by lazy { stroke("pip_hand", 2f, "M12 3v9M9 5v7M15 5v7M18 8v6a6 6 0 0 1-12 0v-3") }
    val Takeover by lazy { stroke("pip_takeover", 2.1f, "M15 3h6v6M10 14 21 3M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6") }
}

private val CollapsedWidth: Dp = 84.dp
private val ExpandedWidth: Dp = 236.dp
private val PipButtonSize: Dp = 28.dp
private val PipExpandedInset: Dp = 6.dp
private const val DEFAULT_ASPECT = 2.2f
private val PipEase = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

private fun mainScreenAspect(context: Context): Float {
    val m = DisplayMetrics()
    @Suppress("DEPRECATION")
    context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)?.getRealMetrics(m)
    return if (m.widthPixels > 0 && m.heightPixels > 0) m.heightPixels.toFloat() / m.widthPixels else DEFAULT_ASPECT
}

// ---------- NosihAgentPipOverlay Composable ----------

/**
 * Floating draggable, edge-snapping Picture-in-Picture live preview showing NOSIH's hidden
 * VirtualDisplay in real time.
 *
 * Capabilities:
 * - 1:1 finger drag + velocity-projected critically damped spring snap to nearest screen corner.
 * - Pinch-to-resize when expanded (`0.65x` .. `1.8x`).
 * - Toggle interactive touch passthrough (`Control` <-> `Watch`) with dynamic 720p@30fps upgrade.
 * - Pause / Resume, Stop agent, Virtual Back, and one-tap **Human Takeover** (brings app to main screen).
 */
@Composable
fun NosihAgentPipOverlay(
    pip: NosihPipUiState,
    frame: Bitmap?,
    pipInput: NosihPipInput? = null,
    reduceMotion: Boolean = false,
    topInsetPx: Float = 0f,
    bottomInsetPx: Float = 0f,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
    onMinimize: () -> Unit = {},
    onReopen: () -> Unit = {},
    onTogglePause: () -> Unit = {},
    onStop: () -> Unit = {},
    onHumanTakeover: () -> Unit = {},
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val fade = if (reduceMotion) tween<Float>(150) else tween(260)

        // Minimized floating pill in top-right
        AnimatedVisibility(
            visible = pip.visible && pip.minimized && pip.mode != NosihPipMode.DONE,
            modifier = Modifier.align(Alignment.TopEnd),
            enter = fadeIn(fade),
            exit = fadeOut(fade),
        ) {
            val topDp = with(LocalDensity.current) { topInsetPx.toDp() }
            MinimizedPipPill(
                needsUser = pip.mode == NosihPipMode.NEEDS_USER,
                reduceMotion = reduceMotion,
                modifier = Modifier.padding(end = 12.dp, top = topDp + 8.dp),
                onReopen = onReopen,
                onHumanTakeover = onHumanTakeover,
            )
        }

        // Scrim behind expanded PiP so tapping outside collapses
        AnimatedVisibility(
            visible = pip.visible && !pip.minimized && pip.expanded,
            enter = fadeIn(fade),
            exit = fadeOut(fade),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(pu.scrim.copy(alpha = 0.28f))
                    .pointerInput(Unit) { detectTapGestures { onCollapse() } },
            )
        }

        // Active draggable PiP window
        AnimatedVisibility(
            visible = pip.visible && !pip.minimized,
            enter = fadeIn(fade),
            exit = fadeOut(if (reduceMotion) tween(150) else tween(350)),
        ) {
            NosihPipWindow(
                pip = pip,
                frame = frame,
                pipInput = pipInput,
                reduceMotion = reduceMotion,
                areaWidth = constraints.maxWidth.toFloat(),
                areaHeight = constraints.maxHeight.toFloat(),
                topInsetPx = topInsetPx,
                bottomInsetPx = bottomInsetPx,
                onExpand = onExpand,
                onCollapse = onCollapse,
                onMinimize = onMinimize,
                onTogglePause = onTogglePause,
                onStop = onStop,
                onHumanTakeover = onHumanTakeover,
            )
        }
    }
}

@Composable
private fun MinimizedPipPill(
    needsUser: Boolean,
    reduceMotion: Boolean,
    modifier: Modifier,
    onReopen: () -> Unit,
    onHumanTakeover: () -> Unit,
) {
    val c = pu
    val shape = RoundedCornerShape(999.dp)
    val breath = if (needsUser && !reduceMotion) {
        rememberInfiniteTransition(label = "pipMinBreath").animateFloat(
            initialValue = 1f,
            targetValue = 0.45f,
            animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
            label = "pipMinAlpha",
        ).value
    } else {
        1f
    }
    val label = if (needsUser) "Take Over" else "Live View"
    Row(
        modifier = modifier
            .shadow(8.dp, shape)
            .background(c.surface, shape)
            .border(
                width = if (needsUser) 2.dp else 1.dp,
                color = if (needsUser) c.accent.copy(alpha = breath) else c.line,
                shape = shape,
            )
            .clip(shape)
            .clickable(role = Role.Button) {
                if (needsUser) onHumanTakeover() else onReopen()
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (needsUser) {
            Box(Modifier.size(8.dp).alpha(breath).background(c.accent, CircleShape))
        } else {
            Icon(PuIcons.Screen, contentDescription = null, modifier = Modifier.size(14.dp), tint = c.text2)
        }
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = if (needsUser) c.accentText else c.text,
        )
    }
}

@Composable
private fun NosihPipWindow(
    pip: NosihPipUiState,
    frame: Bitmap?,
    pipInput: NosihPipInput?,
    reduceMotion: Boolean,
    areaWidth: Float,
    areaHeight: Float,
    topInsetPx: Float,
    bottomInsetPx: Float,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
    onMinimize: () -> Unit,
    onTogglePause: () -> Unit,
    onStop: () -> Unit,
    onHumanTakeover: () -> Unit,
) {
    val c = pu
    val density = LocalDensity.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var expandedScale by rememberSaveable { mutableFloatStateOf(1f) }
    var pinching by remember { mutableStateOf(false) }
    var interactiveControl by remember { mutableStateOf(false) }
    var controlSession by remember { mutableStateOf<ManualControl.Session?>(null) }
    var requestingControl by remember { mutableStateOf(false) }

    val fallbackControl = remember { MutableStateFlow(ManualControl.State.Automatic) }
    val controlState by (pipInput?.controlState ?: fallbackControl).collectAsState()
    val touchActive = pip.expanded && interactiveControl && controlState == ManualControl.State.Manual

    // Upgrade frame rate & resolution when interactive control is active; release cleanly on collapse/dispose
    LaunchedEffect(touchActive, pipInput) {
        pipInput?.onInteractiveChanged(touchActive)
    }
    LaunchedEffect(pip.expanded) {
        if (!pip.expanded && interactiveControl) {
            interactiveControl = false
            controlSession?.let { pipInput?.releaseControl(it) }
            controlSession = null
        }
    }
    var springJob by remember { mutableStateOf<Job?>(null) }

    DisposableEffect(pipInput) {
        onDispose {
            springJob?.cancel()
            controlSession?.let { pipInput?.releaseControl(it) }
            pipInput?.onInteractiveChanged(false)
        }
    }

    val liveFrame = frame?.takeUnless { it.isRecycled }
    val screenAspect = remember { mainScreenAspect(context) }
    val aspect = liveFrame?.let { it.height.toFloat() / it.width.coerceAtLeast(1) } ?: screenAspect
    val sizeSpec = if (reduceMotion || pinching) snap() else tween<Dp>(300, easing = PipEase)

    val marginPx = with(density) { 12.dp.toPx() }
    val safeTopPx = WindowInsets.statusBars.getTop(density).toFloat()
    val safeBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
    val (restTop, restBottom) = PipPhysics.restingInsets(
        collapsedTop = maxOf(topInsetPx, safeTopPx),
        collapsedBottom = maxOf(bottomInsetPx, safeBottomPx),
        safeTop = safeTopPx,
        safeBottom = safeBottomPx,
        collapsedShare = if (pip.expanded) 0f else 1f,
    )

    val baseTargetWidthPx = with(density) {
        if (pip.expanded) (ExpandedWidth * expandedScale).toPx() else CollapsedWidth.toPx()
    }
    val toolbarReservePx = with(density) { if (pip.expanded) 44.dp.toPx() else 0f }
    val fitted = PipSizing.fit(
        baseWidth = baseTargetWidthPx,
        aspect = aspect,
        availableWidth = (areaWidth - marginPx * 2f).coerceAtLeast(120f),
        availableHeight = (areaHeight - restTop - restBottom - marginPx * 2f - toolbarReservePx).coerceAtLeast(160f),
        inset = with(density) { PipExpandedInset.toPx() },
    )
    val animatedWidth by animateDpAsState(with(density) { fitted.width.toDp() }, sizeSpec, label = "pipW")
    val animatedHeight by animateDpAsState(with(density) { (fitted.height + toolbarReservePx).toDp() }, sizeSpec, label = "pipH")

    val currentW = with(density) { animatedWidth.toPx() }
    val currentH = with(density) { animatedHeight.toPx() }
    val bounds = PipPhysics.Bounds(
        width = areaWidth,
        height = areaHeight,
        pipWidth = currentW,
        pipHeight = currentH,
        margin = marginPx,
        top = restTop,
        bottom = restBottom,
    )

    var corner by remember { mutableStateOf(PipPhysics.Corner.TopEnd) }
    var posX by remember { mutableFloatStateOf(bounds.position(PipPhysics.Corner.TopEnd).first) }
    var posY by remember { mutableFloatStateOf(bounds.position(PipPhysics.Corner.TopEnd).second) }
    var dragging by remember { mutableStateOf(false) }
    val spring = remember { PipPhysics.Spring() }

    fun animateToCorner(targetCorner: PipPhysics.Corner, vx: Float = 0f, vy: Float = 0f) {
        springJob?.cancel()
        val (tx, ty) = bounds.position(targetCorner)
        if (reduceMotion) {
            posX = tx
            posY = ty
            return
        }
        springJob = scope.launch {
            var mx = PipPhysics.Motion(posX, vx)
            var my = PipPhysics.Motion(posY, vy)
            var lastNanos = 0L
            while (!spring.settled(mx, tx) || !spring.settled(my, ty)) {
                withFrameNanos { nanos ->
                    val dt = if (lastNanos == 0L) 0.016f else (nanos - lastNanos) / 1_000_000_000f
                    lastNanos = nanos
                    mx = spring.step(mx, tx, dt)
                    my = spring.step(my, ty, dt)
                    posX = mx.position
                    posY = my.position
                }
            }
            posX = tx
            posY = ty
        }
    }

    LaunchedEffect(corner, pip.expanded, areaWidth, areaHeight, fitted.width, fitted.height) {
        if (!dragging) {
            val target = if (pip.expanded) {
                ((areaWidth - currentW) / 2f).coerceAtLeast(marginPx) to
                    ((areaHeight - currentH) / 2f).coerceAtLeast(restTop + marginPx)
            } else {
                bounds.position(corner)
            }
            if (reduceMotion) {
                posX = target.first
                posY = target.second
            } else {
                springJob?.cancel()
                springJob = launch {
                    var mx = PipPhysics.Motion(posX, 0f)
                    var my = PipPhysics.Motion(posY, 0f)
                    var lastNanos = 0L
                    while (!spring.settled(mx, target.first) || !spring.settled(my, target.second)) {
                        withFrameNanos { nanos ->
                            val dt = if (lastNanos == 0L) 0.016f else (nanos - lastNanos) / 1_000_000_000f
                            lastNanos = nanos
                            mx = spring.step(mx, target.first, dt)
                            my = spring.step(my, target.second, dt)
                            posX = mx.position
                            posY = my.position
                        }
                    }
                    posX = target.first
                    posY = target.second
                }
            }
        }
    }

    val needsUser = pip.mode == NosihPipMode.NEEDS_USER
    val isProtected = pip.mode == NosihPipMode.PROTECTED
    val pulseTransition = rememberInfiniteTransition(label = "pipPulse")
    val animatedPulseAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.45f,
        animationSpec = infiniteRepeatable(tween(950), RepeatMode.Reverse),
        label = "pipPulseVal",
    )
    val pulseAlpha = if (!reduceMotion && (pip.mode == NosihPipMode.WORKING || needsUser)) {
        animatedPulseAlpha
    } else {
        1f
    }

    val borderColor = when (pip.mode) {
        NosihPipMode.NEEDS_USER -> c.accent.copy(alpha = pulseAlpha)
        NosihPipMode.INTERACTIVE -> Color(0xFF10B981)
        NosihPipMode.PROTECTED -> c.danger
        NosihPipMode.PAUSED -> c.textSub
        else -> c.accent.copy(alpha = 0.72f)
    }

    val shape = RoundedCornerShape(if (pip.expanded) 18.dp else 14.dp)

    val dragModifier = if (!touchActive) {
        Modifier.pointerInput(pip.expanded, areaWidth, areaHeight) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                springJob?.cancel()
                val velocityTracker = VelocityTracker()
                var moved = false
                var totalDelta = Offset.Zero
                dragging = true
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        if (pip.expanded && pressed.size >= 2) {
                            val zoom = event.calculateZoom()
                            if (zoom != 1f) {
                                pinching = true
                                expandedScale = PipSizing.scale(expandedScale * zoom)
                                pressed.forEach { it.consume() }
                                continue
                            }
                        }
                        val change = event.changes.firstOrNull { it.id == down.id } ?: pressed.first()
                        val delta = change.positionChange()
                        if (delta != Offset.Zero) {
                            totalDelta += delta
                            if (hypot(totalDelta.x, totalDelta.y) > viewConfiguration.touchSlop) {
                                moved = true
                            }
                            if (moved) {
                                posX = (posX + delta.x).coerceIn(0f, (areaWidth - currentW).coerceAtLeast(0f))
                                posY = (posY + delta.y).coerceIn(restTop, (areaHeight - currentH - restBottom).coerceAtLeast(restTop))
                                velocityTracker.addPosition(change.uptimeMillis, Offset(posX, posY))
                                change.consume()
                            }
                        }
                    }
                } finally {
                    dragging = false
                    pinching = false
                }
                if (!moved) {
                    if (!pip.expanded) {
                        if (needsUser) onHumanTakeover() else onExpand()
                    }
                } else if (!pip.expanded) {
                    val vel = velocityTracker.calculateVelocity()
                    corner = PipPhysics.snapCorner(posX, posY, vel.x, vel.y, bounds)
                    animateToCorner(corner, vel.x, vel.y)
                }
            }
        }
    } else {
        Modifier
    }

    Column(
        modifier = Modifier
            .offset { IntOffset(posX.roundToInt(), posY.roundToInt()) }
            .size(width = animatedWidth, height = animatedHeight)
            .shadow(if (pip.expanded) 16.dp else 8.dp, shape)
            .background(c.surface, shape)
            .border(if (needsUser || touchActive) 2.dp else 1.dp, borderColor, shape)
            .clip(shape)
            .then(dragModifier),
    ) {
        // Live VirtualDisplay frame viewport
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color(0xFF0D0F12))
                .let { mod ->
                    if (pipInput != null && touchActive && liveFrame != null && !liveFrame.isRecycled) {
                        mod.virtualScreenTouch(pipInput, enabled = true, imageWidth = liveFrame.width, imageHeight = liveFrame.height)
                    } else {
                        mod
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            if (isProtected) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(12.dp),
                ) {
                    Icon(PuIcons.Shield, contentDescription = null, modifier = Modifier.size(22.dp), tint = c.danger)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Protected Screen",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            } else if (liveFrame != null) {
                val bitmap = remember(liveFrame) {
                    if (!liveFrame.isRecycled) runCatching { liveFrame.asImageBitmap() }.getOrNull() else null
                }
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = "NOSIH Live Virtual Display",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                    )
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(if (pip.expanded) 24.dp else 16.dp),
                        strokeWidth = 2.dp,
                        color = c.accent,
                    )
                    if (pip.expanded) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = pip.statusLabel ?: "Starting hidden display…",
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Top overlay status badge
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .background(Color.Black.copy(alpha = 0.62f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    Modifier
                        .size(6.dp)
                        .alpha(pulseAlpha)
                        .background(
                            when {
                                touchActive -> Color(0xFF10B981)
                                needsUser -> c.accent
                                pip.mode == NosihPipMode.PAUSED -> Color(0xFF9CA3AF)
                                else -> c.accent
                            },
                            CircleShape,
                        ),
                )
                Text(
                    text = when {
                        touchActive -> "Controlling"
                        needsUser -> "Needs You"
                        pip.mode == NosihPipMode.PAUSED -> "Paused"
                        else -> pip.activeAppName ?: "NOSIH"
                    },
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = if (pip.expanded) 120.dp else 52.dp),
                )
            }

            // Expanded quick close/minimize corner button
            if (pip.expanded) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    PipMiniIconButton(
                        icon = PuIcons.Close,
                        contentDescription = "Minimize preview",
                        bgColor = Color.Black.copy(alpha = 0.62f),
                        tint = Color.White,
                        onClick = onMinimize,
                    )
                }
            }
        }

        // Expanded interactive control toolbar
        if (pip.expanded) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(c.surface)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                // Toggle Interactive Touch Passthrough
                if (pipInput != null) {
                    PipMiniIconButton(
                        icon = PipLocalIcons.Hand,
                        contentDescription = if (interactiveControl) "Hand back to NOSIH" else "Control screen",
                        bgColor = if (touchActive) Color(0xFF10B981) else c.chip,
                        tint = if (touchActive) Color.White else c.text,
                        onClick = {
                            if (requestingControl) return@PipMiniIconButton
                            if (interactiveControl) {
                                interactiveControl = false
                                controlSession?.let { pipInput.releaseControl(it) }
                                controlSession = null
                                pipInput.endControl()
                            } else {
                                requestingControl = true
                                val session = ManualControl.Session()
                                controlSession = session
                                scope.launch {
                                    try {
                                        val acquired = pipInput.beginControl(session)
                                        interactiveControl = acquired
                                        if (!acquired && controlSession === session) {
                                            controlSession = null
                                        }
                                    } finally {
                                        requestingControl = false
                                    }
                                }
                            }
                        },
                    )
                }

                // Virtual Back button (active during interactive control)
                if (pipInput != null && touchActive) {
                    PipMiniIconButton(
                        icon = PuIcons.Back,
                        contentDescription = "Virtual Back",
                        bgColor = c.chip,
                        tint = c.text,
                        onClick = {
                            scope.launch(Dispatchers.IO) {
                                pipInput.back(pipInput.controlVersion)
                            }
                        },
                    )
                }

                // Pause / Resume agent
                PipMiniIconButton(
                    icon = if (pip.mode == NosihPipMode.PAUSED) PipLocalIcons.Play else PipLocalIcons.Pause,
                    contentDescription = if (pip.mode == NosihPipMode.PAUSED) "Resume" else "Pause",
                    bgColor = c.chip,
                    tint = c.text,
                    onClick = onTogglePause,
                )

                // Instant Human Takeover (moves app to main screen)
                PipMiniIconButton(
                    icon = PipLocalIcons.Takeover,
                    contentDescription = "Human Takeover",
                    bgColor = if (needsUser) c.accent else c.accentSoft,
                    tint = if (needsUser) Color.White else c.accentText,
                    onClick = onHumanTakeover,
                )

                // Stop task
                PipMiniIconButton(
                    icon = PipLocalIcons.Stop,
                    contentDescription = "Stop agent",
                    bgColor = c.dangerSoft,
                    tint = c.danger,
                    onClick = onStop,
                )

                // Collapse back to corner PiP
                PipMiniIconButton(
                    icon = PuIcons.Expand,
                    contentDescription = "Collapse preview",
                    bgColor = c.chip,
                    tint = c.text2,
                    onClick = onCollapse,
                )
            }
        }
    }
}

@Composable
private fun PipMiniIconButton(
    icon: ImageVector,
    contentDescription: String,
    bgColor: Color,
    tint: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(PipButtonSize)
            .clip(CircleShape)
            .background(bgColor)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(15.dp),
            tint = tint,
        )
    }
}
