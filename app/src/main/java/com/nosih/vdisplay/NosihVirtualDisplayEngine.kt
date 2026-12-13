package com.nosih.vdisplay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import android.view.KeyEvent
import android.view.Surface
import com.nosih.core.run.ManualControl
import com.nosih.core.screen.visual.FrameGrid
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlin.math.roundToInt

/** Lifecycle & operational states of NOSIH's hidden VirtualDisplay. */
enum class VirtualDisplayState {
    IDLE,
    CREATING,
    ACTIVE,
    INTERACTIVE,
    PAUSED,
    FALLBACK_FOREGROUND,
    ERROR,
    RELEASED,
}

/** Live telemetry published for PiP preview chrome, diagnostics, and runtime monitoring. */
data class VirtualDisplayTelemetry(
    val state: VirtualDisplayState = VirtualDisplayState.IDLE,
    val displayId: Int = Display.INVALID_DISPLAY,
    val backendMode: BackendMode = BackendMode.STANDARD_VIRTUAL_DISPLAY,
    val width: Int = 0,
    val height: Int = 0,
    val dpi: Int = 0,
    val rotation: Int = Surface.ROTATION_0,
    val fps: Float = 0f,
    val activePackage: String? = null,
    val frameTimestampNanos: Long = 0L,
    val interactiveQuality: Boolean = false,
    val isForegroundFallback: Boolean = false,
    val lastError: String? = null,
)

/**
 * Dedicated hidden VirtualDisplay + throttled [ImageReader] frame pipeline for NOSIH background
 * agent automation.
 *
 * - Outputs RGBA_8888 frames directly into an in-process [ImageReader] without touching the user's
 *   main screen or requiring Accessibility screenshot quotas.
 * - Uses adaptive frame-capture throttling so hidden-display automation never competes with
 *   the on-device 4.7 GB LLM (`LFM2.5-8B-A1B`) for GPU/memory bandwidth: defaults to 2fps (500ms
 *   interval, 360px short-side) while idle/waiting on LLM reasoning, smoothly steps up to 10fps
 *   (100ms interval) during active UI actions or PiP viewing via [setHighActivityWindow], and
 *   upgrades to ~30fps (33ms interval, 720px short-side) during interactive PiP control.
 * - Immediately closes skipped/throttled `ImageReader` frames in `try/finally` so zero Surface
 *   buffer stalls occur.
 * - Supports live [resize] on the frame thread without dropping [displayId] or running app tasks.
 */
class NosihVirtualDisplayEngine(
    private val backend: NosihDisplayBackend,
    @Volatile private var bufferWidth: Int,
    @Volatile private var bufferHeight: Int,
    @Volatile private var dpi: Int,
    private val displayManager: DisplayManager,
    displayName: String = DEFAULT_DISPLAY_NAME,
) {
    private val thread = HandlerThread("nosih-vdisplay").apply { start() }
    private val handler = Handler(thread.looper)
    private var reader: ImageReader = ImageReader.newInstance(bufferWidth, bufferHeight, PixelFormat.RGBA_8888, 2)

    val displayId: Int
    val isForegroundFallback: Boolean

    private val geometry: DisplayFrameGeometry
        get() = DisplayFrameGeometry(
            bufferWidth = bufferWidth,
            bufferHeight = bufferHeight,
            rotation = displayManager.getDisplay(displayId)?.rotation ?: Surface.ROTATION_0,
        )

    val width: Int get() = geometry.width
    val height: Int get() = geometry.height

    private val _frames = MutableStateFlow<Bitmap?>(null)

    /** Live upright preview frames: 2fps idle, 10fps active/PiP (360px), up to 30fps (720px) interactively. */
    val frames: StateFlow<Bitmap?> = _frames.asStateFlow()

    private val _telemetry = MutableStateFlow(
        VirtualDisplayTelemetry(
            state = VirtualDisplayState.CREATING,
            backendMode = backend.mode,
            width = bufferWidth,
            height = bufferHeight,
            dpi = dpi,
        ),
    )

    /** Live display telemetry for PiP UI and diagnostics. */
    val telemetry: StateFlow<VirtualDisplayTelemetry> = _telemetry.asStateFlow()

    private val frameLock = Any()
    private var fullFrame: Bitmap? = null
    private var scratch: ByteBuffer? = null
    private var hasFrame = false
    private var frameGeometry = DisplayFrameGeometry(bufferWidth, bufferHeight, Surface.ROTATION_0)
    private var lastProcessedAt = 0L
    private var pending = false
    private var frameTimestampNanos = 0L
    private var fpsWindowStartMs = 0L
    private var fpsWindowFrames = 0

    private val releasedFlag = AtomicBoolean(false)
    private val released: Boolean get() = releasedFlag.get()
    private val localClosed = AtomicBoolean(false)
    @Volatile private var paused = false
    @Volatile private var previewLimit = PREVIEW_SHORT_SIDE
    @Volatile private var interactive = false
    @Volatile private var pipViewing = false
    @Volatile private var highActivityUntilUptimeMs = 0L
    @Volatile private var activeFrameIntervalMs = IDLE_FRAME_INTERVAL_MS

    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

    private fun effectivePreviewLimit(): Int =
        if (interactive) maxOf(previewLimit, INTERACTIVE_SHORT_SIDE) else previewLimit

    private fun computeEffectiveFrameIntervalMs(nowUptimeMs: Long = SystemClock.uptimeMillis()): Long = when {
        interactive -> INTERACTIVE_FRAME_INTERVAL_MS
        pipViewing || nowUptimeMs < highActivityUntilUptimeMs -> ACTIVE_FRAME_INTERVAL_MS
        else -> IDLE_FRAME_INTERVAL_MS
    }

    internal val previewWidth: Int
        get() = geometry.let { it.previewSize(it.previewWidth(effectivePreviewLimit())).first }

    internal val previewHeight: Int
        get() = geometry.let { it.previewSize(it.previewWidth(effectivePreviewLimit())).second }

    private val processRunnable = Runnable {
        pending = false
        processLatest(allowThrottleSkip = false)
    }

    private val highActivityDecayRunnable: Runnable = object : Runnable {
        override fun run() {
            if (released) return
            val nowMs = SystemClock.uptimeMillis()
            val remainingMs = highActivityUntilUptimeMs - nowMs
            if (remainingMs > 0L) {
                handler.postDelayed(this, remainingMs)
                return
            }
            activeFrameIntervalMs = computeEffectiveFrameIntervalMs(nowMs)
        }
    }

    private val refreshPreviewRunnable = Runnable {
        if (released) return@Runnable
        refreshPreviewFrame()
        if (pending) {
            handler.removeCallbacks(processRunnable)
            pending = false
            val nowMs = SystemClock.uptimeMillis()
            val wait = (lastProcessedAt + computeEffectiveFrameIntervalMs(nowMs) - nowMs).coerceAtLeast(0L)
            schedule(wait)
        }
    }

    init {
        val createdId = try {
            backend.createDisplay(displayName, reader.surface, bufferWidth, bufferHeight, dpi)
        } catch (t: Throwable) {
            _telemetry.update { it.copy(state = VirtualDisplayState.ERROR, lastError = t.message) }
            closeLocal()
            throw t
        }
        if (createdId < 0) {
            _telemetry.update { it.copy(state = VirtualDisplayState.ERROR, lastError = "createDisplay returned $createdId") }
            closeLocal()
            throw IllegalStateException("VirtualDisplay creation failed (id=$createdId)")
        }
        displayId = createdId
        isForegroundFallback = createdId == Display.DEFAULT_DISPLAY || backend.mode == BackendMode.FOREGROUND_FALLBACK
        val initialState = if (isForegroundFallback) {
            VirtualDisplayState.FALLBACK_FOREGROUND
        } else {
            VirtualDisplayState.ACTIVE
        }
        _telemetry.value = VirtualDisplayTelemetry(
            state = initialState,
            displayId = displayId,
            backendMode = backend.mode,
            width = width,
            height = height,
            dpi = dpi,
            rotation = geometry.rotation,
            isForegroundFallback = isForegroundFallback,
        )
        if (!isForegroundFallback) {
            reader.setOnImageAvailableListener({ onImageAvailable() }, handler)
            handler.post { schedule() }
        } else {
            // Foreground fallback renders directly on DEFAULT_DISPLAY; close unused ImageReader/HandlerThread immediately.
            closeLocalResources()
        }
    }

    /**
     * Dynamically resizes the hidden VirtualDisplay and swaps its [ImageReader] on the frame thread
     * without dropping [displayId] or terminating running tasks.
     */
    suspend fun resize(newWidth: Int, newHeight: Int, newDpi: Int): Boolean = suspendCoroutine { cont ->
        if (released) {
            cont.resume(false)
            return@suspendCoroutine
        }
        if (isForegroundFallback) {
            cont.resume(true)
            return@suspendCoroutine
        }
        val posted = handler.post {
            if (released) {
                cont.resume(false)
                return@post
            }
            val target = geometry.resized(newWidth, newHeight)
            if (bufferWidth == target.bufferWidth && bufferHeight == target.bufferHeight && dpi == newDpi) {
                cont.resume(true)
                return@post
            }
            var nextReader: ImageReader? = null
            val resized = try {
                nextReader = ImageReader.newInstance(
                    target.bufferWidth,
                    target.bufferHeight,
                    PixelFormat.RGBA_8888,
                    2,
                )
                if (!backend.resizeDisplay(displayId, nextReader.surface, target.bufferWidth, target.bufferHeight, newDpi)) {
                    false
                } else {
                    reader.setOnImageAvailableListener(null, null)
                    reader.close()
                    synchronized(frameLock) {
                        previewLimit = INTERACTIVE_SHORT_SIDE
                        bufferWidth = target.bufferWidth
                        bufferHeight = target.bufferHeight
                        dpi = newDpi
                        fullFrame?.recycle()
                        fullFrame = null
                        hasFrame = false
                        frameTimestampNanos = 0L
                        _frames.value = null
                    }
                    reader = nextReader
                    nextReader = null
                    reader.setOnImageAvailableListener({ onImageAvailable() }, handler)
                    _telemetry.update {
                        it.copy(
                            width = width,
                            height = height,
                            dpi = dpi,
                            rotation = geometry.rotation,
                        )
                    }
                    schedule()
                    true
                }
            } catch (e: Exception) {
                Log.w(TAG, "resize($newWidth x $newHeight @ $newDpi) failed: ${e.message}")
                false
            } finally {
                nextReader?.close()
            }
            cont.resume(resized)
        }
        if (!posted) cont.resume(false)
    }

    /**
     * Opens or extends a temporary high-activity capture window at 10fps (100ms interval) during
     * active UI automation steps or PiP interactions, then smoothly decays back to 2fps (500ms
     * interval) once [durationMs] elapses so LLM decode keeps maximum GPU/memory bandwidth.
     */
    fun setHighActivityWindow(durationMs: Long = DEFAULT_HIGH_ACTIVITY_WINDOW_MS) {
        if (released || isForegroundFallback) return
        val nowMs = SystemClock.uptimeMillis()
        if (durationMs <= 0L) {
            highActivityUntilUptimeMs = 0L
            activeFrameIntervalMs = computeEffectiveFrameIntervalMs(nowMs)
            handler.post {
                if (!released) handler.removeCallbacks(highActivityDecayRunnable)
            }
            return
        }
        val clampedMs = durationMs.coerceIn(ACTIVE_FRAME_INTERVAL_MS, MAX_HIGH_ACTIVITY_WINDOW_MS)
        val targetDeadline = nowMs + clampedMs
        val currentDeadline = highActivityUntilUptimeMs
        val effectiveDeadline = if (targetDeadline > currentDeadline) {
            highActivityUntilUptimeMs = targetDeadline
            targetDeadline
        } else {
            currentDeadline
        }
        val previousInterval = activeFrameIntervalMs
        val nextInterval = computeEffectiveFrameIntervalMs(nowMs)
        activeFrameIntervalMs = nextInterval
        val upgraded = nextInterval < previousInterval
        handler.post {
            if (released) return@post
            val handlerNow = SystemClock.uptimeMillis()
            val remainingWindowMs = (effectiveDeadline - handlerNow).coerceAtLeast(0L)
            handler.removeCallbacks(highActivityDecayRunnable)
            handler.postDelayed(highActivityDecayRunnable, remainingWindowMs)
            if (upgraded && pending) {
                handler.removeCallbacks(processRunnable)
                pending = false
                val wait = (lastProcessedAt + nextInterval - handlerNow).coerceAtLeast(0L)
                schedule(wait)
            }
        }
    }

    /**
     * Toggles PiP preview viewing mode: maintains 10fps (100ms) while PiP preview is visible and
     * drops back to 2fps (500ms) when hidden/idle (unless interactive control is enabled).
     */
    fun setPipViewing(viewing: Boolean) {
        pipViewing = viewing
        val nowMs = SystemClock.uptimeMillis()
        val previousInterval = activeFrameIntervalMs
        val nextInterval = computeEffectiveFrameIntervalMs(nowMs)
        activeFrameIntervalMs = nextInterval
        if (nextInterval < previousInterval && !released && !isForegroundFallback) {
            handler.post(refreshPreviewRunnable)
        }
    }

    /**
     * Switches between adaptive background mode (2fps idle / 10fps active @ 360p) and interactive
     * PiP mode (~30fps @ 720p) when the user expands and controls the live preview.
     */
    fun setInteractiveQuality(enabled: Boolean) {
        val previousInterval = activeFrameIntervalMs
        val wasInteractive = interactive
        interactive = enabled
        val nextInterval = computeEffectiveFrameIntervalMs()
        val upgraded = (enabled && !wasInteractive) || nextInterval < previousInterval
        activeFrameIntervalMs = nextInterval
        _telemetry.update { current ->
            val nextState = when {
                released -> VirtualDisplayState.RELEASED
                paused -> VirtualDisplayState.PAUSED
                isForegroundFallback -> VirtualDisplayState.FALLBACK_FOREGROUND
                enabled -> VirtualDisplayState.INTERACTIVE
                else -> VirtualDisplayState.ACTIVE
            }
            current.copy(state = nextState, interactiveQuality = enabled)
        }
        if (upgraded && !released && !isForegroundFallback) {
            handler.post(refreshPreviewRunnable)
        }
    }

    fun setActivePackage(packageName: String?) {
        _telemetry.update { it.copy(activePackage = packageName) }
    }

    fun setPaused(isPaused: Boolean) {
        paused = isPaused
        _telemetry.update { current ->
            val nextState = when {
                released -> VirtualDisplayState.RELEASED
                isPaused -> VirtualDisplayState.PAUSED
                isForegroundFallback -> VirtualDisplayState.FALLBACK_FOREGROUND
                interactive -> VirtualDisplayState.INTERACTIVE
                else -> VirtualDisplayState.ACTIVE
            }
            current.copy(state = nextState)
        }
    }

    private fun onImageAvailable() {
        if (released) {
            drainAndCloseLatestImage()
            return
        }
        processLatest(allowThrottleSkip = true)
    }

    private fun schedule(explicitDelayMs: Long? = null) {
        if (pending || released) return
        pending = true
        val wait = explicitDelayMs ?: (lastProcessedAt + computeEffectiveFrameIntervalMs() - SystemClock.uptimeMillis())
        if (wait > 0L) handler.postDelayed(processRunnable, wait) else handler.post(processRunnable)
    }

    private fun drainAndCloseLatestImage() {
        val image = try {
            reader.acquireLatestImage()
        } catch (t: Throwable) {
            Log.w(TAG, "acquireLatestImage(drain) failed: ${t.javaClass.simpleName}", t)
            null
        } ?: return
        try {
            // Intentionally discard frame without copying pixels so Surface buffers never stall.
        } finally {
            image.close()
        }
    }

    private fun processLatest(allowThrottleSkip: Boolean = false) {
        if (released) {
            drainAndCloseLatestImage()
            return
        }
        val image = try {
            reader.acquireLatestImage()
        } catch (t: Throwable) {
            Log.w(TAG, "acquireLatestImage failed: ${t.javaClass.simpleName}", t)
            null
        } ?: return
        try {
            // Always close skipped/paused/throttled frames immediately in finally to prevent
            // VirtualDisplay BufferQueue stalls without wasting CPU/GPU pixel-copy bandwidth.
            if (released || paused) {
                return
            }
            val nowMs = SystemClock.uptimeMillis()
            val intervalMs = computeEffectiveFrameIntervalMs(nowMs)
            activeFrameIntervalMs = intervalMs
            if (allowThrottleSkip && hasFrame) {
                val elapsedMs = nowMs - lastProcessedAt
                if (elapsedMs < intervalMs) {
                    schedule(intervalMs - elapsedMs)
                    return
                }
            }
            handler.removeCallbacks(processRunnable)
            pending = false
            lastProcessedAt = nowMs
            val plane = image.planes[0]
            val strideWidth = plane.rowStride / plane.pixelStride
            val capturedGeometry = geometry
            synchronized(frameLock) {
                val existing = fullFrame
                val targetBmp = if (existing == null || existing.width != strideWidth || existing.height != bufferHeight) {
                    existing?.recycle()
                    Bitmap.createBitmap(strideWidth, bufferHeight, Bitmap.Config.ARGB_8888).also {
                        fullFrame = it
                    }
                } else {
                    existing
                }
                scratch = copyStridedFrame(targetBmp, plane.buffer, scratch)
                hasFrame = true
                frameTimestampNanos = image.timestamp
                frameGeometry = capturedGeometry
                val preview = uprightDisplayFrame(
                    buffer = targetBmp,
                    geometry = capturedGeometry,
                    maxWidth = capturedGeometry.previewWidth(effectivePreviewLimit()),
                    paint = paint,
                )
                _frames.value = preview
            }
            updateFpsTelemetry(nowMs, capturedGeometry, image.timestamp)
        } finally {
            image.close()
        }
    }

    private fun updateFpsTelemetry(nowMs: Long, capturedGeometry: DisplayFrameGeometry, tsNanos: Long) {
        if (fpsWindowStartMs == 0L) fpsWindowStartMs = nowMs
        fpsWindowFrames++
        val elapsed = nowMs - fpsWindowStartMs
        if (elapsed >= 1_000L) {
            val measuredFps = (fpsWindowFrames * 1_000f) / elapsed.coerceAtLeast(1L)
            fpsWindowStartMs = nowMs
            fpsWindowFrames = 0
            _telemetry.update {
                it.copy(
                    fps = (measuredFps * 10f).roundToInt() / 10f,
                    width = capturedGeometry.width,
                    height = capturedGeometry.height,
                    rotation = capturedGeometry.rotation,
                    frameTimestampNanos = tsNanos,
                )
            }
        } else {
            _telemetry.update {
                it.copy(
                    width = capturedGeometry.width,
                    height = capturedGeometry.height,
                    rotation = capturedGeometry.rotation,
                    frameTimestampNanos = tsNanos,
                )
            }
        }
    }

    /** Encodes the latest upright full-resolution frame as PNG bytes, or `null` if no frame yet. */
    fun latestFramePng(): ByteArray? {
        val crop = latestFrameBitmap() ?: return null
        return try {
            ByteArrayOutputStream().also { crop.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        } finally {
            crop.recycle()
        }
    }

    /** Monotonic nanosecond timestamp of the latest published frame, or `null`. */
    fun lastFrameAt(): Long? = synchronized(frameLock) {
        frameTimestampNanos.takeIf { !released && it > 0L }
    }

    /** Returns an upright full-resolution bitmap copy (caller must call `recycle()`). */
    fun latestFrameBitmap(): Bitmap? = synchronized(frameLock) {
        val bmp = fullFrame
        if (!hasFrame || bmp == null) null else uprightDisplayFrame(bmp, frameGeometry, paint = paint)
    }

    /** Samples the current preview bitmap into a lightweight luma grid for change detection. */
    fun frameSignature(): IntArray? {
        val bmp = _frames.value ?: return null
        return runCatching { FrameMath.lumaGrid(bmp.width, bmp.height, bmp::getPixel) }.getOrNull()
    }

    /** Returns true if the latest preview frame is solid black (secure flag or blank surface). */
    fun isFrameBlack(): Boolean? {
        val bmp = _frames.value ?: return null
        return runCatching { FrameMath.isBlack(bmp.width, bmp.height, bmp::getPixel) }.getOrNull()
    }

    /** Samples a 5x5 local luma patch around logical pixel `(x, y)` mapped into preview coordinates. */
    fun spotSample(logicalX: Int, logicalY: Int): IntArray? {
        val bmp = _frames.value ?: return null
        val lw = width.coerceAtLeast(1)
        val lh = height.coerceAtLeast(1)
        val px = (logicalX.toLong() * bmp.width / lw).toInt().coerceIn(0, bmp.width - 1)
        val py = (logicalY.toLong() * bmp.height / lh).toInt().coerceIn(0, bmp.height - 1)
        return runCatching { FrameMath.spot(bmp.width, bmp.height, bmp::getPixel, px, py) }.getOrNull()
    }

    /** Samples a [FrameGrid] from the latest preview bitmap without PNG encoding. */
    fun sampleFrameGrid(): FrameGrid? {
        val bmp = _frames.value ?: return null
        return runCatching { FrameGrid.sample(bmp.width, bmp.height, bmp::getPixel) }.getOrNull()
    }

    private fun refreshPreviewFrame(): Bitmap? = synchronized(frameLock) {
        val bmp = fullFrame
        if (released || !hasFrame || bmp == null) return null
        uprightDisplayFrame(
            buffer = bmp,
            geometry = frameGeometry,
            maxWidth = frameGeometry.previewWidth(effectivePreviewLimit()),
            paint = paint,
        ).also { _frames.value = it }
    }

    fun release() {
        if (!releasedFlag.compareAndSet(false, true)) return
        runCatching { backend.releaseDisplay(displayId) }
        closeLocalResources()
        _frames.value = null
        _telemetry.update { it.copy(state = VirtualDisplayState.RELEASED, fps = 0f) }
    }

    private fun closeLocal() {
        releasedFlag.set(true)
        closeLocalResources()
    }

    private fun closeLocalResources() {
        if (!localClosed.compareAndSet(false, true)) return
        handler.removeCallbacks(processRunnable)
        handler.removeCallbacks(highActivityDecayRunnable)
        handler.removeCallbacks(refreshPreviewRunnable)
        val posted = handler.post {
            runCatching { reader.setOnImageAvailableListener(null, null) }
            runCatching { reader.close() }
            synchronized(frameLock) {
                fullFrame?.recycle()
                fullFrame = null
                hasFrame = false
                frameTimestampNanos = 0L
            }
        }
        if (!posted) {
            runCatching { reader.setOnImageAvailableListener(null, null) }
            runCatching { reader.close() }
            synchronized(frameLock) {
                fullFrame?.recycle()
                fullFrame = null
                hasFrame = false
                frameTimestampNanos = 0L
            }
        }
        thread.quitSafely()
    }

    companion object {
        private const val TAG = "NosihVDisplay"
        const val DEFAULT_DISPLAY_NAME = "NOSIH-Agent-Display"
        const val PREVIEW_SHORT_SIDE = 360
        const val IDLE_FRAME_INTERVAL_MS = 500L
        const val ACTIVE_FRAME_INTERVAL_MS = 100L
        const val FRAME_INTERVAL_MS = ACTIVE_FRAME_INTERVAL_MS
        const val INTERACTIVE_SHORT_SIDE = 720
        const val INTERACTIVE_FRAME_INTERVAL_MS = 33L
        const val DEFAULT_HIGH_ACTIVITY_WINDOW_MS = 3_000L
        const val MAX_HIGH_ACTIVITY_WINDOW_MS = 30_000L

        /** Computes a default hidden VirtualDisplay viewport matching the main screen's aspect ratio. */
        fun defaultViewport(context: Context): PhoneViewport {
            val dm = context.applicationContext.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            dm?.getDisplay(Display.DEFAULT_DISPLAY)?.getRealMetrics(metrics)
            val w = metrics.widthPixels.takeIf { it > 0 } ?: 1080
            val h = metrics.heightPixels.takeIf { it > 0 } ?: 2400
            val dpi = metrics.densityDpi.takeIf { it > 0 } ?: 420
            return phoneViewport(w, h, dpi)
        }
    }
}

/**
 * Lazy, Mutex-guarded VirtualDisplay holder so pure chat conversations never allocate a hidden
 * VirtualDisplay until the first phone/app tool actually needs one.
 */
class LazyVirtualDisplay(
    private val initialWidth: Int,
    private val initialHeight: Int,
    private val create: suspend () -> NosihVirtualDisplayEngine,
) {
    private val lock = Mutex()

    @Volatile
    private var made: NosihVirtualDisplayEngine? = null

    val width: Int get() = made?.width ?: initialWidth
    val height: Int get() = made?.height ?: initialHeight

    /** Currently allocated display, or `null` if not yet created. Does not trigger allocation. */
    val current: NosihVirtualDisplayEngine? get() = made

    val isCreated: Boolean get() = made != null

    /** Returns the existing display or allocates it once under [lock]. Retries if creation throws. */
    suspend fun get(): NosihVirtualDisplayEngine = made ?: lock.withLock {
        made ?: create().also { made = it }
    }

    fun release() {
        val existing = made
        made = null
        existing?.release()
    }
}

/**
 * Input channel connecting the floating PiP preview overlay to the hidden VirtualDisplay.
 * Coordinates mutual exclusion with autonomous agent steps through [ManualControl].
 */
interface NosihPipInput {
    val controlState: StateFlow<ManualControl.State>
    val controlVersion: Long

    suspend fun beginControl(session: ManualControl.Session): Boolean
    fun endControl(): Deferred<Unit>
    fun releaseControl(session: ManualControl.Session)
    suspend fun tap(version: Long, fx: Float, fy: Float)
    suspend fun swipe(version: Long, points: List<Pair<Float, Float>>, durationMs: Long)
    suspend fun back(version: Long)
    suspend fun injectTouch(
        version: Long,
        action: Int,
        downTime: Long,
        eventTime: Long,
        pointerIds: IntArray,
        normXs: FloatArray,
        normYs: FloatArray,
    ): Boolean

    suspend fun cancelTouch(version: Long, downTime: Long)
    fun onInteractiveChanged(interactive: Boolean)
}

/**
 * Default [NosihPipInput] implementation routing normalized PiP preview touches to the hidden
 * [NosihVirtualDisplayEngine] via [NosihDisplayBackend] or [VirtualTouchInjector].
 */
class VirtualDisplayPipInput(
    private val display: LazyVirtualDisplay,
    private val backend: NosihDisplayBackend,
    private val manualControl: ManualControl = ManualControl(),
    private val touchFallback: suspend (displayId: Int, x: Int, y: Int) -> Boolean = { _, _, _ -> false },
    private val swipeFallback: suspend (displayId: Int, points: List<Pair<Int, Int>>, durationMs: Long) -> Boolean = { _, _, _ -> false },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : NosihPipInput {

    override val controlState: StateFlow<ManualControl.State> = manualControl.state
    override val controlVersion: Long get() = manualControl.version

    override suspend fun beginControl(session: ManualControl.Session): Boolean =
        manualControl.begin(session = session)

    override fun endControl(): Deferred<Unit> {
        val deferred = CompletableDeferred<Unit>()
        scope.launch {
            try {
                manualControl.end()
            } finally {
                deferred.complete(Unit)
            }
        }
        return deferred
    }

    override fun releaseControl(session: ManualControl.Session) {
        session.cancel()
        scope.launch { manualControl.end(session = session) }
    }

    override suspend fun tap(version: Long, fx: Float, fy: Float) {
        if (version != manualControl.version) return
        val engine = display.current ?: return
        engine.setHighActivityWindow()
        manualControl.userInput {
            val x = scaleTouchToDisplay(fx, engine.width).roundToInt()
            val y = scaleTouchToDisplay(fy, engine.height).roundToInt()
            if (!backend.injectTap(engine.displayId, x, y)) {
                touchFallback(engine.displayId, x, y)
            }
        }
    }

    override suspend fun swipe(version: Long, points: List<Pair<Float, Float>>, durationMs: Long) {
        if (version != manualControl.version || points.size < 2) return
        val engine = display.current ?: return
        engine.setHighActivityWindow((durationMs + NosihVirtualDisplayEngine.DEFAULT_HIGH_ACTIVITY_WINDOW_MS))
        manualControl.userInput {
            val scaled = points.map { (fx, fy) ->
                scaleTouchToDisplay(fx, engine.width).roundToInt() to
                    scaleTouchToDisplay(fy, engine.height).roundToInt()
            }
            val xs = IntArray(scaled.size) { scaled[it].first }
            val ys = IntArray(scaled.size) { scaled[it].second }
            val step = durationMs.coerceAtLeast(16L) / (scaled.size - 1).coerceAtLeast(1)
            val times = LongArray(scaled.size) { it * step }
            if (!backend.injectStroke(engine.displayId, xs, ys, times)) {
                swipeFallback(engine.displayId, scaled, durationMs)
            }
        }
    }

    override suspend fun back(version: Long) {
        if (version != manualControl.version) return
        val engine = display.current ?: return
        engine.setHighActivityWindow()
        manualControl.userInput {
            backend.injectKey(engine.displayId, KeyEvent.KEYCODE_BACK)
        }
    }

    override suspend fun injectTouch(
        version: Long,
        action: Int,
        downTime: Long,
        eventTime: Long,
        pointerIds: IntArray,
        normXs: FloatArray,
        normYs: FloatArray,
    ): Boolean {
        if (version != manualControl.version || !backend.capabilities.supportsInputInjection) return false
        val engine = display.current ?: return false
        engine.setHighActivityWindow()
        return manualControl.userInput {
            val xs = FloatArray(normXs.size) { scaleTouchToDisplay(normXs[it], engine.width) }
            val ys = FloatArray(normYs.size) { scaleTouchToDisplay(normYs[it], engine.height) }
            backend.injectTouchEvent(engine.displayId, action, downTime, eventTime, pointerIds, xs, ys)
        } ?: false
    }

    override suspend fun cancelTouch(version: Long, downTime: Long) {
        if (version != manualControl.version || !backend.capabilities.supportsInputInjection) return
        val engine = display.current ?: return
        manualControl.userInput {
            backend.injectTouchEvent(
                displayId = engine.displayId,
                action = android.view.MotionEvent.ACTION_CANCEL,
                downTime = downTime,
                eventTime = SystemClock.uptimeMillis(),
                pointerIds = intArrayOf(0),
                xs = floatArrayOf(0f),
                ys = floatArrayOf(0f),
            )
        }
    }

    override fun onInteractiveChanged(interactive: Boolean) {
        display.current?.setInteractiveQuality(interactive)
    }

    /** Cancels pending input coroutines when the PiP overlay detaches. */
    fun close() {
        scope.cancel()
    }
}
