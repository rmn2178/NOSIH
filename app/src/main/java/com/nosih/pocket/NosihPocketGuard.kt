package com.nosih.pocket

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.core.content.ContextCompat
import android.widget.FrameLayout
import com.nosih.service.NosihAccessibilityService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

/** Lifecycle state of NOSIH's pocket protection and unattended lock guard. */
enum class PocketGuardState {
    INACTIVE,
    MONITORING,
    ACTIVE_IN_POCKET,
    PAUSED_FOR_TAKEOVER,
    LOCKING_ON_COMPLETION,
}

/** Diagnostic snapshot of the current sensor and guard state. */
data class PocketGuardSnapshot(
    val state: PocketGuardState,
    val inPocket: Boolean,
    val proximityNear: Boolean,
    val orientationPocketLike: Boolean,
    val lowLight: Boolean,
    val shieldAttached: Boolean,
    val activeUnattendedTasks: Int,
    val pausedForTakeover: Boolean,
    val lastChangeAtMs: Long,
)

/**
 * Policy deciding whether NOSIH should lock the screen after a background task completes.
 *
 * NOSIH lock-trigger policy: only locks when the task ran unattended or pocket protection
 * actually engaged, and never locks while the user is actively interacting or taking over.
 */
object LockTriggerPolicy {
    /** Grace window after a direct user unlock/touch during which we will not auto-lock. */
    const val USER_ACTIVITY_GRACE_MS = 12_000L

    fun shouldLockOnCompletion(
        wasUnattendedTask: Boolean,
        wasInPocketDuringRun: Boolean,
        hasRemainingTasks: Boolean,
        inTakeover: Boolean,
        screenInteractive: Boolean,
        lastUserPresentElapsedMs: Long,
        nowElapsedMs: Long = SystemClock.elapsedRealtime(),
    ): Boolean {
        if (hasRemainingTasks || inTakeover) return false
        if (!screenInteractive) return false
        if (!wasUnattendedTask && !wasInPocketDuringRun) return false
        val sinceUser = nowElapsedMs - lastUserPresentElapsedMs
        if (lastUserPresentElapsedMs > 0L && sinceUser in 0L until USER_ACTIVITY_GRACE_MS) {
            return false
        }
        return true
    }
}

/**
 * Sensor fusion detector for in-pocket state using proximity + accelerometer (+ optional ambient light).
 *
 * NOSIH PocketDetector with hysteresis so brief hand passes over the proximity sensor
 * do not trigger false positives.
 */
class PocketDetector(
    private val context: Context,
    private val mainHandler: Handler = Handler(Looper.getMainLooper()),
    private val onStateChanged: (Boolean) -> Unit = {},
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val proximitySensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
    private val accelerometerSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val lightSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)

    private val _inPocket = MutableStateFlow(false)
    val inPocket: StateFlow<Boolean> = _inPocket.asStateFlow()

    @Volatile private var listening = false
    @Volatile private var proximityNear = false
    @Volatile private var orientationPocketLike = true
    @Volatile private var lowLight = true
    @Volatile private var hasLightReading = false

    private val pendingLock = Any()
    private var pendingConfirmRunnable: Runnable? = null

    val isProximityNear: Boolean get() = proximityNear
    val isOrientationPocketLike: Boolean get() = orientationPocketLike
    val isLowLight: Boolean get() = lowLight

    fun start() {
        if (listening) return
        val sm = sensorManager ?: return
        listening = true
        proximityNear = false
        orientationPocketLike = true
        lowLight = true
        hasLightReading = false

        proximitySensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        accelerometerSensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        lightSensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
    }

    fun stop() {
        if (!listening) return
        listening = false
        cancelPending()
        sensorManager?.unregisterListener(this)
        updatePocketState(false)
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_PROXIMITY -> {
                val maxRange = event.sensor.maximumRange.coerceAtLeast(1f)
                val threshold = minOf(PROXIMITY_NEAR_CM, maxRange)
                proximityNear = event.values.firstOrNull()?.let { it < threshold } ?: false
                evaluate()
            }
            Sensor.TYPE_ACCELEROMETER -> {
                if (event.values.size >= 3) {
                    val ax = event.values[0]
                    val ay = event.values[1]
                    val az = event.values[2]
                    // Pocket-like: upright/inverted vertical in trouser pocket OR face-down on table/bag.
                    val uprightOrInverted = abs(ay) >= POCKET_VERTICAL_MIN_G || abs(ax) >= POCKET_VERTICAL_MIN_G
                    val faceDown = az <= FACE_DOWN_Z_THRESHOLD
                    orientationPocketLike = uprightOrInverted || faceDown
                    evaluate()
                }
            }
            Sensor.TYPE_LIGHT -> {
                hasLightReading = true
                val lux = event.values.firstOrNull() ?: Float.MAX_VALUE
                lowLight = lux <= POCKET_MAX_LUX
                evaluate()
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun evaluate() {
        val lightAgrees = !hasLightReading || lowLight
        val candidateInPocket = proximityNear && orientationPocketLike && lightAgrees

        if (candidateInPocket == _inPocket.value) {
            cancelPending()
            return
        }

        val delayMs = if (candidateInPocket) ENTER_DEBOUNCE_MS else EXIT_DEBOUNCE_MS
        synchronized(pendingLock) {
            pendingConfirmRunnable?.let(mainHandler::removeCallbacks)
            val runnable = Runnable {
                synchronized(pendingLock) {
                    pendingConfirmRunnable = null
                }
                if (listening) {
                    updatePocketState(candidateInPocket)
                }
            }
            pendingConfirmRunnable = runnable
            mainHandler.postDelayed(runnable, delayMs)
        }
    }

    private fun updatePocketState(value: Boolean) {
        if (_inPocket.value != value) {
            _inPocket.value = value
            onStateChanged(value)
        }
    }

    private fun cancelPending() {
        synchronized(pendingLock) {
            pendingConfirmRunnable?.let(mainHandler::removeCallbacks)
            pendingConfirmRunnable = null
        }
    }

    companion object {
        private const val PROXIMITY_NEAR_CM = 3.5f
        private const val POCKET_VERTICAL_MIN_G = 5.5f
        private const val FACE_DOWN_Z_THRESHOLD = -6.0f
        private const val POCKET_MAX_LUX = 25f
        private const val ENTER_DEBOUNCE_MS = 450L
        private const val EXIT_DEBOUNCE_MS = 250L
    }
}

/**
 * Coordinates locking the screen cleanly after an unattended task finishes and releasing wake-locks.
 *
 * NOSIH CompletionLockGate using NOSIH's AccessibilityService global lock action.
 */
class CompletionLockGate(
    private val context: Context,
    private val mainHandler: Handler = Handler(Looper.getMainLooper()),
    private val lockAction: () -> Boolean = {
        NosihAccessibilityService.instance?.performGlobalAction(
            AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN,
        ) == true
    },
) {
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private var pendingLockRunnable: Runnable? = null

    fun scheduleLockAfterCompletion(
        delayMs: Long = COMPLETION_LOCK_DELAY_MS,
        shouldStillLock: () -> Boolean,
        onBeforeLock: () -> Unit = {},
        onCompleted: (Boolean) -> Unit = {},
    ) {
        cancelPendingLock()
        val task = Runnable {
            pendingLockRunnable = null
            val interactive = powerManager?.isInteractive == true
            if (!interactive || !shouldStillLock()) {
                onCompleted(false)
                return@Runnable
            }
            onBeforeLock()
            val locked = runCatching { lockAction() }.getOrDefault(false)
            onCompleted(locked)
        }
        pendingLockRunnable = task
        mainHandler.postDelayed(task, delayMs.coerceAtLeast(0L))
    }

    fun cancelPendingLock() {
        pendingLockRunnable?.let(mainHandler::removeCallbacks)
        pendingLockRunnable = null
    }

    fun isScreenInteractive(): Boolean = powerManager?.isInteractive == true

    companion object {
        private const val COMPLETION_LOCK_DELAY_MS = 1_200L
    }
}

/**
 * Internal lifecycle tracker for active tasks, user presence, takeover pauses, and the
 * accessibility touch-shield overlay that blocks accidental wake-touch leaks in a pocket.
 *
 * NOSIH pocket-guard lifecycle coordinator.
 */
class GuardLifecycle(
    private val mainHandler: Handler = Handler(Looper.getMainLooper()),
) {
    private val lock = Any()
    private val activeTasks = linkedMapOf<String, Boolean>() // taskId -> unattended
    private var inPocketDuringActiveRun = false
    private var pausedForTakeover = false
    private var lastUserPresentElapsedMs = 0L

    private var shieldView: View? = null
    private var shieldWindowManager: WindowManager? = null

    fun onTaskStarted(taskId: String, unattended: Boolean): Int = synchronized(lock) {
        if (activeTasks.isEmpty()) {
            inPocketDuringActiveRun = false
        }
        activeTasks[taskId] = unattended
        activeTasks.size
    }

    fun onTaskFinished(taskId: String): Pair<Boolean, Int> = synchronized(lock) {
        val wasUnattended = activeTasks.remove(taskId) ?: false
        val remaining = activeTasks.size
        wasUnattended to remaining
    }

    /** Removes [taskId] if currently tracked; returns null if already finished/unknown (idempotent guard). */
    fun onTaskFinishedIfTracked(taskId: String): Pair<Boolean, Int>? = synchronized(lock) {
        val wasUnattended = activeTasks.remove(taskId) ?: return@synchronized null
        wasUnattended to activeTasks.size
    }

    fun markInPocketSeen() = synchronized(lock) {
        if (activeTasks.isNotEmpty()) {
            inPocketDuringActiveRun = true
        }
    }

    fun wasInPocketDuringRun(): Boolean = synchronized(lock) { inPocketDuringActiveRun }

    fun resetPocketSeenFlag() = synchronized(lock) {
        inPocketDuringActiveRun = false
    }

    fun setTakeoverPaused(paused: Boolean) = synchronized(lock) {
        pausedForTakeover = paused
    }

    fun isTakeoverPaused(): Boolean = synchronized(lock) { pausedForTakeover }

    fun noteUserPresent(elapsedMs: Long = SystemClock.elapsedRealtime()) = synchronized(lock) {
        lastUserPresentElapsedMs = elapsedMs
    }

    fun lastUserPresentAt(): Long = synchronized(lock) { lastUserPresentElapsedMs }

    fun activeTaskCount(): Int = synchronized(lock) { activeTasks.size }

    fun activeUnattendedCount(): Int = synchronized(lock) { activeTasks.values.count { it } }

    fun isShieldAttached(): Boolean = synchronized(lock) { shieldView != null }

    fun setTouchShieldEnabled(enabled: Boolean) {
        mainHandler.post {
            if (enabled) attachTouchShield() else detachTouchShield()
        }
    }

    private fun attachTouchShield() {
        synchronized(lock) {
            if (shieldView != null) return
            val service = NosihAccessibilityService.instance ?: return
            val wm = service.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
            val shield = FrameLayout(service).apply {
                setBackgroundColor(Color.argb(190, 0, 0, 0))
                isClickable = true
                isFocusable = false
                setOnTouchListener { _, event ->
                    // Swallow stray pocket touches completely.
                    event.action != MotionEvent.ACTION_OUTSIDE
                }
            }
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.START
            }
            runCatching {
                wm.addView(shield, params)
                shieldView = shield
                shieldWindowManager = wm
            }
        }
    }

    private fun detachTouchShield() {
        synchronized(lock) {
            val view = shieldView ?: return
            val wm = shieldWindowManager
            shieldView = null
            shieldWindowManager = null
            runCatching { wm?.removeViewImmediate(view) }
        }
    }

    fun clearAll() {
        synchronized(lock) {
            activeTasks.clear()
            inPocketDuringActiveRun = false
            pausedForTakeover = false
        }
        setTouchShieldEnabled(false)
    }
}

/**
 * Unified Pocket Guard manager for NOSIH background automation.
 *
 * NOSIH PocketGuardManager + PocketDetector + CompletionLockGate + GuardLifecycle + LockTriggerPolicy:
 * - Monitors proximity + accelerometer (+ light) sensors while background automation runs.
 * - Attaches an accessibility touch-shield overlay when the device is in a pocket to prevent accidental touches.
 * - Automatically pauses protection during human takeover or direct user interaction.
 * - Cleanly releases wake-locks and locks the screen upon unattended task completion.
 */
class NosihPocketGuard(
    context: Context,
    private val mainHandler: Handler = Handler(Looper.getMainLooper()),
    private val lockGate: CompletionLockGate = CompletionLockGate(context.applicationContext, mainHandler),
) {
    private val appContext = context.applicationContext
    private val lifecycle = GuardLifecycle(mainHandler)
    private val detector = PocketDetector(appContext, mainHandler) { inPocket ->
        handlePocketChanged(inPocket)
    }

    private val _state = MutableStateFlow(PocketGuardState.INACTIVE)
    val state: StateFlow<PocketGuardState> = _state.asStateFlow()

    val isInPocket: StateFlow<Boolean> = detector.inPocket

    @Volatile private var receiverRegistered = false
    @Volatile private var lastChangeAtMs = System.currentTimeMillis()

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_USER_PRESENT -> onUserPresent()
                Intent.ACTION_SCREEN_OFF -> {
                    lockGate.cancelPendingLock()
                    lifecycle.setTouchShieldEnabled(false)
                }
            }
        }
    }

    /** Call when a background or unattended task starts executing. */
    fun onTaskStarted(taskId: String, unattended: Boolean) {
        lockGate.cancelPendingLock()
        val count = lifecycle.onTaskStarted(taskId, unattended)
        if (count == 1) {
            registerScreenReceiver()
            detector.start()
        }
        refreshState()
    }

    /**
     * Call when a task completes, fails, or is cancelled.
     *
     * Invokes [releaseWakeLock] immediately before locking or stopping sensors so wake-locks
     * are never leaked after automation finishes.
     */
    fun onTaskCompleted(
        taskId: String,
        releaseWakeLock: () -> Unit = {},
    ) {
        // Idempotent guard: both NosihTaskCoordinator and NosihTaskService may notify completion for
        // the same taskId. A duplicate callback must never clobber LOCKING_ON_COMPLETION back to INACTIVE.
        val finished = lifecycle.onTaskFinishedIfTracked(taskId)
        if (finished == null) {
            if (lifecycle.activeTaskCount() == 0 && _state.value != PocketGuardState.LOCKING_ON_COMPLETION) {
                runCatching { releaseWakeLock() }
            }
            return
        }
        val (wasUnattended, remaining) = finished
        val wasInPocket = lifecycle.wasInPocketDuringRun()

        if (remaining > 0) {
            refreshState()
            return
        }

        // No tasks left: stop touch shield and sensors, release wake-lock, and optionally lock screen.
        lifecycle.setTouchShieldEnabled(false)
        detector.stop()
        unregisterScreenReceiver()

        val shouldLock = LockTriggerPolicy.shouldLockOnCompletion(
            wasUnattendedTask = wasUnattended,
            wasInPocketDuringRun = wasInPocket,
            hasRemainingTasks = false,
            inTakeover = lifecycle.isTakeoverPaused(),
            screenInteractive = lockGate.isScreenInteractive(),
            lastUserPresentElapsedMs = lifecycle.lastUserPresentAt(),
        )

        if (shouldLock) {
            setState(PocketGuardState.LOCKING_ON_COMPLETION)
            lockGate.scheduleLockAfterCompletion(
                shouldStillLock = {
                    lifecycle.activeTaskCount() == 0 && !lifecycle.isTakeoverPaused()
                },
                onBeforeLock = releaseWakeLock,
                onCompleted = {
                    lifecycle.resetPocketSeenFlag()
                    setState(PocketGuardState.INACTIVE)
                },
            )
        } else {
            runCatching { releaseWakeLock() }
            lifecycle.resetPocketSeenFlag()
            setState(PocketGuardState.INACTIVE)
        }
    }

    /** Pause pocket blocking while the user explicitly takes over the screen. */
    fun onTakeoverStarted() {
        lockGate.cancelPendingLock()
        lifecycle.setTakeoverPaused(true)
        lifecycle.setTouchShieldEnabled(false)
        refreshState()
    }

    /** Resume pocket monitoring after the user hands control back to NOSIH. */
    fun onTakeoverEnded() {
        lifecycle.setTakeoverPaused(false)
        refreshState()
    }

    /** Note that the user intentionally unlocked or interacted with the phone. */
    fun onUserPresent() {
        lifecycle.noteUserPresent()
        lockGate.cancelPendingLock()
        if (!detector.inPocket.value) {
            lifecycle.setTouchShieldEnabled(false)
        }
        refreshState()
    }

    /** Immediately disarm sensors, remove any overlay, and cancel pending locks. */
    fun shutdown() {
        lockGate.cancelPendingLock()
        detector.stop()
        unregisterScreenReceiver()
        lifecycle.clearAll()
        setState(PocketGuardState.INACTIVE)
    }

    fun diagnostics(): PocketGuardSnapshot = PocketGuardSnapshot(
        state = _state.value,
        inPocket = detector.inPocket.value,
        proximityNear = detector.isProximityNear,
        orientationPocketLike = detector.isOrientationPocketLike,
        lowLight = detector.isLowLight,
        shieldAttached = lifecycle.isShieldAttached(),
        activeUnattendedTasks = lifecycle.activeUnattendedCount(),
        pausedForTakeover = lifecycle.isTakeoverPaused(),
        lastChangeAtMs = lastChangeAtMs,
    )

    private fun handlePocketChanged(inPocket: Boolean) {
        if (inPocket) {
            lifecycle.markInPocketSeen()
        }
        refreshState()
    }

    private fun refreshState() {
        val activeCount = lifecycle.activeTaskCount()
        if (activeCount == 0) {
            lifecycle.setTouchShieldEnabled(false)
            if (_state.value != PocketGuardState.LOCKING_ON_COMPLETION) {
                setState(PocketGuardState.INACTIVE)
            }
            return
        }

        if (lifecycle.isTakeoverPaused()) {
            lifecycle.setTouchShieldEnabled(false)
            setState(PocketGuardState.PAUSED_FOR_TAKEOVER)
            return
        }

        if (detector.inPocket.value) {
            lifecycle.setTouchShieldEnabled(true)
            setState(PocketGuardState.ACTIVE_IN_POCKET)
        } else {
            lifecycle.setTouchShieldEnabled(false)
            setState(PocketGuardState.MONITORING)
        }
    }

    private fun setState(next: PocketGuardState) {
        if (_state.value != next) {
            _state.value = next
            lastChangeAtMs = System.currentTimeMillis()
        }
    }

    private fun registerScreenReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                screenReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            receiverRegistered = true
        }
    }

    private fun unregisterScreenReceiver() {
        if (!receiverRegistered) return
        receiverRegistered = false
        runCatching { appContext.unregisterReceiver(screenReceiver) }
    }
}
