package com.nosih.vdisplay

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.net.Uri
import android.os.Build
import android.util.Log
import android.view.Display
import android.view.Surface
import com.nosih.core.screen.uistate.SystemCommandResult
import java.util.concurrent.ConcurrentHashMap

/** Execution tier backing NOSIH's hidden display and multi-display automation. */
enum class BackendMode {
    /** Privileged shell/Shizuku multi-display bridge with full task move & input injection. */
    PRIVILEGED_SHIZUKU,

    /** Standard zero-root Android API 30+ `DisplayManager.createVirtualDisplay` + `setLaunchDisplayId`. */
    STANDARD_VIRTUAL_DISPLAY,

    /** Graceful fallback to foreground default display (`Display.DEFAULT_DISPLAY`) when OEM blocks virtual displays. */
    FOREGROUND_FALLBACK,
}

/** Result codes for launching an app or intent onto the agent display. */
enum class DisplayLaunchStatus(val code: Int) {
    OK(0),
    IN_USE_BY_USER(1),
    NO_LAUNCHER(2),
    FAILED(3),
    RESTARTED_WARM(4),
    NOT_RESOLVED(5),
    INVALID_LINK(6),
    POLICY_DENIED(7),
    COPY_NOT_FOUND(8),
    ;

    companion object {
        fun fromCode(code: Int): DisplayLaunchStatus =
            entries.firstOrNull { it.code == code } ?: FAILED
    }
}

/**
 * Capability flags advertised by a [NosihDisplayBackend] so higher layers can pick the right
 * strategy (e.g., Accessibility gesture dispatch vs. privileged stroke injection).
 */
data class DisplayBackendCapabilities(
    val supportsHiddenDisplay: Boolean,
    val supportsTaskMove: Boolean,
    val supportsInputInjection: Boolean,
    val supportsMainScreenWatch: Boolean,
    val supportsShellCommands: Boolean,
    val supportsAudioMute: Boolean,
)

/**
 * Unified backend contract for creating/resizing a hidden VirtualDisplay, launching apps onto it,
 * inspecting tasks across displays, and optionally injecting privileged input events.
 */
interface NosihDisplayBackend {
    val mode: BackendMode
    val capabilities: DisplayBackendCapabilities

    /** Creates a VirtualDisplay outputting to [surface]. Returns `displayId` (>= 0) or `-1` on failure. */
    fun createDisplay(name: String, surface: Surface, width: Int, height: Int, dpi: Int): Int

    /** Dynamically resizes [displayId] and swaps its output [surface] without dropping running tasks. */
    fun resizeDisplay(displayId: Int, surface: Surface, width: Int, height: Int, dpi: Int): Boolean

    /** Releases a previously created VirtualDisplay. */
    fun releaseDisplay(displayId: Int)

    /** Launches [packageName] onto [displayId]. If [cold] is true, stops background process when supported. */
    fun startApp(displayId: Int, packageName: String, cold: Boolean = false): DisplayLaunchStatus

    /** Launches [packageName] inside a secondary user/work profile [userId] onto [displayId]. */
    fun startAppInUser(displayId: Int, packageName: String, userId: Int, cold: Boolean = false): DisplayLaunchStatus =
        DisplayLaunchStatus.COPY_NOT_FOUND

    /** Opens an explicit action/URI (or VIEW intent) onto [displayId]. */
    fun startView(displayId: Int, action: String?, uri: String?, packageName: String?): DisplayLaunchStatus

    /** Opens `ACTION_SEND` text share sheet targeting [packageName] on [displayId]. */
    fun startShareText(displayId: Int, packageName: String, text: String): DisplayLaunchStatus

    /** Opens `ACTION_SEND` file/media share targeting [packageName] on [displayId]. */
    fun startShareFile(displayId: Int, packageName: String, uri: Uri, mime: String, text: String?): DisplayLaunchStatus

    /** Launches an Android system action intent (alarm, timer, calendar) onto [displayId]. */
    fun startSystemIntent(displayId: Int, intent: Intent): DisplayLaunchStatus

    /** Returns the top task ID on [displayId], or `-1` if unavailable. */
    fun topTaskId(displayId: Int): Int = -1

    /** Returns the top Activity class name on [displayId], or `null` if unavailable. */
    fun topActivity(displayId: Int): String? = null

    /** Returns the package owning [taskId], or `null`. */
    fun packageOfTask(taskId: Int): String? = null

    /** Returns the Android user ID owning [taskId], or `-1`. */
    fun userOfTask(taskId: Int): Int = -1

    /** Returns the displayId currently hosting [taskId], or `-1`. */
    fun displayOfTask(taskId: Int): Int = -1

    /** Moves an existing Android task [taskId] to [targetDisplayId]. */
    fun moveTask(taskId: Int, targetDisplayId: Int): Boolean = false

    /** True if [packageName] is currently visible on the user's main display (`Display.DEFAULT_DISPLAY`). */
    fun visibleOnMainScreen(packageName: String, userId: Int = 0): Boolean = false

    /** Arms a watch window on the main screen and returns the current top main task ID, or `-1`. */
    fun watchMainScreen(windowMs: Int): Int = -1

    /** Returns main-screen task arrivals recorded at or after [sinceUptimeMs]. */
    fun mainArrivals(sinceUptimeMs: Long): List<MainScreenSpill.Arrival> = emptyList()

    /** Injects a single tap at `(x, y)` on [displayId]. */
    fun injectTap(displayId: Int, x: Int, y: Int): Boolean = false

    /** Injects a timed single-finger stroke on [displayId]. */
    fun injectStroke(displayId: Int, xs: IntArray, ys: IntArray, timesMs: LongArray): Boolean = false

    /** Injects a live streaming MotionEvent on [displayId]. */
    fun injectTouchEvent(
        displayId: Int,
        action: Int,
        downTime: Long,
        eventTime: Long,
        pointerIds: IntArray,
        xs: FloatArray,
        ys: FloatArray,
    ): Boolean = false

    /** Injects a hardware/navigation KeyEvent [keyCode] on [displayId]. */
    fun injectKey(displayId: Int, keyCode: Int): Boolean = false

    /** Injects Ctrl+[keyCode] (e.g. Ctrl+A, Ctrl+V) on [displayId]. Returns 0=not sent, 1=dispatched, 2=unconfirmed. */
    fun injectCtrlKey(displayId: Int, keyCode: Int): Int = 0

    /** Injects printable ASCII text directly into [taskId]/[packageName] on [displayId]. */
    fun injectAsciiText(displayId: Int, taskId: Int, packageName: String, text: String): Int = 0

    /** Mutes/unmutes audio playback for [packageName] while running on the hidden display. */
    fun setAudioMuted(packageName: String, muted: Boolean): Boolean = false

    /** Executes a diagnostic or automation shell command when privileged bridge is active. */
    fun runCommand(command: String): SystemCommandResult? = null

    /** Executes a shell command scoped to [displayId] when privileged bridge is active. */
    fun runSystemCommand(displayId: Int, command: String): SystemCommandResult? = runCommand(command)
}

/**
 * Zero-root Android 11+ (API 30+) display backend powered by `DisplayManager.createVirtualDisplay`
 * and `ActivityOptions.setLaunchDisplayId`.
 *
 * If an OEM policy blocks virtual display creation or refuses launching third-party activities on
 * app-owned virtual displays, this backend degrades cleanly to [BackendMode.FOREGROUND_FALLBACK]
 * (`Display.DEFAULT_DISPLAY`) so NOSIH never crashes or stalls.
 */
open class StandardVirtualDisplayBackend(
    private val context: Context,
) : NosihDisplayBackend {
    private val appContext: Context = context.applicationContext
    private val displayManager: DisplayManager =
        appContext.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
    private val activeDisplays = ConcurrentHashMap<Int, VirtualDisplay>()

    @Volatile
    private var foregroundFallbackActive = false

    override val mode: BackendMode
        get() = if (foregroundFallbackActive) BackendMode.FOREGROUND_FALLBACK else BackendMode.STANDARD_VIRTUAL_DISPLAY

    override val capabilities: DisplayBackendCapabilities
        get() = DisplayBackendCapabilities(
            supportsHiddenDisplay = !foregroundFallbackActive,
            supportsTaskMove = false,
            supportsInputInjection = false,
            supportsMainScreenWatch = false,
            supportsShellCommands = false,
            supportsAudioMute = false,
        )

    override fun createDisplay(name: String, surface: Surface, width: Int, height: Int, dpi: Int): Int {
        val flagCandidates = listOf(
            DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY or
                DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY or
                DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY,
        )
        for (flags in flagCandidates) {
            val vd = runCatching {
                displayManager.createVirtualDisplay(name, width, height, dpi, surface, flags)
            }.onFailure { err ->
                Log.w(TAG, "createVirtualDisplay failed with flags=$flags: ${err.message}")
            }.getOrNull()
            if (vd != null) {
                val id = vd.display?.displayId ?: Display.INVALID_DISPLAY
                if (id != Display.INVALID_DISPLAY && id != Display.DEFAULT_DISPLAY) {
                    activeDisplays[id] = vd
                    foregroundFallbackActive = false
                    Log.i(TAG, "Created standard VirtualDisplay id=$id (${width}x$height @ ${dpi}dpi, flags=$flags)")
                    return id
                }
                runCatching { vd.release() }
            }
        }
        Log.w(TAG, "OEM restricted VirtualDisplay creation; falling back to foreground accessibility display")
        foregroundFallbackActive = true
        return Display.DEFAULT_DISPLAY
    }

    override fun resizeDisplay(displayId: Int, surface: Surface, width: Int, height: Int, dpi: Int): Boolean {
        if (displayId == Display.DEFAULT_DISPLAY) return true
        val vd = activeDisplays[displayId] ?: return false
        return runCatching {
            vd.surface = surface
            vd.resize(width, height, dpi)
            true
        }.onFailure { err ->
            Log.w(TAG, "resizeDisplay($displayId) failed: ${err.message}")
        }.getOrDefault(false)
    }

    override fun releaseDisplay(displayId: Int) {
        val vd = activeDisplays.remove(displayId) ?: return
        runCatching { vd.release() }
        Log.i(TAG, "Released VirtualDisplay id=$displayId")
    }

    override fun startApp(displayId: Int, packageName: String, cold: Boolean): DisplayLaunchStatus {
        val launchIntent = appContext.packageManager.getLaunchIntentForPackage(packageName)
            ?: return DisplayLaunchStatus.NO_LAUNCHER
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        if (cold) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        return launchIntentOnDisplay(displayId, launchIntent)
    }

    override fun startView(
        displayId: Int,
        action: String?,
        uri: String?,
        packageName: String?,
    ): DisplayLaunchStatus {
        val resolvedAction = action?.takeIf { it.isNotBlank() } ?: Intent.ACTION_VIEW
        val parsedUri = uri?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { Uri.parse(raw) }.getOrNull() ?: return DisplayLaunchStatus.INVALID_LINK
        }
        val intent = Intent(resolvedAction, parsedUri).apply {
            if (!packageName.isNullOrBlank()) setPackage(packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val resolvable = runCatching {
            appContext.packageManager.queryIntentActivities(intent, 0).isNotEmpty()
        }.getOrDefault(false)
        if (!resolvable) return DisplayLaunchStatus.NOT_RESOLVED
        return launchIntentOnDisplay(displayId, intent)
    }

    override fun startShareText(displayId: Int, packageName: String, text: String): DisplayLaunchStatus {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            setPackage(packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val resolvable = runCatching {
            appContext.packageManager.queryIntentActivities(intent, 0).isNotEmpty()
        }.getOrDefault(false)
        if (!resolvable) return DisplayLaunchStatus.NOT_RESOLVED
        return launchIntentOnDisplay(displayId, intent)
    }

    override fun startShareFile(
        displayId: Int,
        packageName: String,
        uri: Uri,
        mime: String,
        text: String?,
    ): DisplayLaunchStatus {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            if (!text.isNullOrBlank()) putExtra(Intent.EXTRA_TEXT, text)
            setPackage(packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val resolvable = runCatching {
            appContext.packageManager.queryIntentActivities(intent, 0).isNotEmpty()
        }.getOrDefault(false)
        if (!resolvable) return DisplayLaunchStatus.NOT_RESOLVED
        return launchIntentOnDisplay(displayId, intent)
    }

    override fun startSystemIntent(displayId: Int, intent: Intent): DisplayLaunchStatus {
        val copy = Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val resolvable = runCatching {
            appContext.packageManager.queryIntentActivities(copy, 0).isNotEmpty()
        }.getOrDefault(false)
        if (!resolvable) return DisplayLaunchStatus.NOT_RESOLVED
        return launchIntentOnDisplay(displayId, copy)
    }

    private fun launchIntentOnDisplay(displayId: Int, intent: Intent): DisplayLaunchStatus {
        if (displayId != Display.DEFAULT_DISPLAY && displayId != Display.INVALID_DISPLAY) {
            val options = ActivityOptions.makeBasic().apply {
                setLaunchDisplayId(displayId)
            }
            val targeted = runCatching {
                appContext.startActivity(intent, options.toBundle())
                true
            }.onFailure { err ->
                Log.w(TAG, "Targeted launch on display $displayId denied (${err.javaClass.simpleName}: ${err.message}); falling back")
            }.getOrDefault(false)
            if (targeted) return DisplayLaunchStatus.OK
            // Graceful fallback to foreground default display if OEM restricts secondary display activity launch
            foregroundFallbackActive = true
        }
        return runCatching {
            val fallbackOptions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ActivityOptions.makeBasic().apply { setLaunchDisplayId(Display.DEFAULT_DISPLAY) }.toBundle()
            } else {
                null
            }
            appContext.startActivity(intent, fallbackOptions)
            DisplayLaunchStatus.OK
        }.onFailure { err ->
            Log.e(TAG, "Foreground fallback launch failed: ${err.message}")
        }.getOrDefault(DisplayLaunchStatus.FAILED)
    }

    companion object {
        private const val TAG = "NosihStdDisplay"
    }
}

/**
 * Optional privileged shell / Shizuku bridge contract.
 * When granted (e.g. via Shizuku or wireless ADB daemon), implementing this bridge upgrades NOSIH
 * to full multi-display task relocation, hardware-level touch/key injection, and main-screen spill monitoring.
 */
interface PrivilegedShellBridge {
    val isConnected: Boolean
    fun createDisplay(surface: Surface, width: Int, height: Int, dpi: Int): Int
    fun resizeDisplay(displayId: Int, surface: Surface, width: Int, height: Int, dpi: Int): Boolean
    fun releaseDisplay(displayId: Int)
    fun startApp(displayId: Int, packageName: String, cold: Boolean): Int
    fun startAppInUser(displayId: Int, packageName: String, userId: Int, cold: Boolean): Int
    fun startView(displayId: Int, action: String?, uri: String?, packageName: String?): Int
    fun startShareText(displayId: Int, packageName: String, text: String): Int
    fun startShareFile(displayId: Int, packageName: String, uri: String, mime: String, text: String?): Int
    fun startSystemIntent(displayId: Int, intent: Intent): Int
    fun topTaskId(displayId: Int): Int
    fun topActivity(displayId: Int): String?
    fun packageOfTask(taskId: Int): String?
    fun userOfTask(taskId: Int): Int
    fun displayOfTask(taskId: Int): Int
    fun moveTask(taskId: Int, targetDisplayId: Int): Boolean
    fun visibleOnMainScreen(packageName: String, userId: Int): Boolean
    fun watchMainScreen(windowMs: Int): Int
    fun mainArrivals(sinceUptimeMs: Long): List<MainScreenSpill.Arrival>
    fun injectTap(displayId: Int, x: Int, y: Int): Boolean
    fun injectStroke(displayId: Int, xs: IntArray, ys: IntArray, timesMs: LongArray): Boolean
    fun injectTouchEvent(
        displayId: Int,
        action: Int,
        downTime: Long,
        eventTime: Long,
        pointerIds: IntArray,
        xs: FloatArray,
        ys: FloatArray,
    ): Boolean
    fun injectKey(displayId: Int, keyCode: Int): Boolean
    fun injectCtrlKey(displayId: Int, keyCode: Int): Int
    fun injectAsciiText(displayId: Int, taskId: Int, packageName: String, text: String): Int
    fun setAudioMuted(packageName: String, muted: Boolean): Boolean
    fun runCommand(command: String): SystemCommandResult?
    fun runSystemCommand(displayId: Int, command: String): SystemCommandResult?
}

/**
 * Privileged/Shizuku display backend with automatic graceful fallback to [StandardVirtualDisplayBackend]
 * whenever the privileged bridge is unavailable or disconnects mid-session.
 */
class PrivilegedDisplayBackend(
    private val bridgeProvider: () -> PrivilegedShellBridge?,
    private val fallback: StandardVirtualDisplayBackend,
) : NosihDisplayBackend {

    private fun activeBridge(): PrivilegedShellBridge? =
        bridgeProvider()?.takeIf { it.isConnected }

    override val mode: BackendMode
        get() = if (activeBridge() != null) BackendMode.PRIVILEGED_SHIZUKU else fallback.mode

    override val capabilities: DisplayBackendCapabilities
        get() = if (activeBridge() != null) {
            DisplayBackendCapabilities(
                supportsHiddenDisplay = true,
                supportsTaskMove = true,
                supportsInputInjection = true,
                supportsMainScreenWatch = true,
                supportsShellCommands = true,
                supportsAudioMute = true,
            )
        } else {
            fallback.capabilities
        }

    override fun createDisplay(name: String, surface: Surface, width: Int, height: Int, dpi: Int): Int {
        val bridge = activeBridge()
        if (bridge != null) {
            val id = runCatching { bridge.createDisplay(surface, width, height, dpi) }.getOrDefault(-1)
            if (id >= 0) return id
            Log.w(TAG, "Privileged createDisplay failed; falling back to StandardVirtualDisplayBackend")
        }
        return fallback.createDisplay(name, surface, width, height, dpi)
    }

    override fun resizeDisplay(displayId: Int, surface: Surface, width: Int, height: Int, dpi: Int): Boolean {
        val bridge = activeBridge()
        if (bridge != null) {
            val ok = runCatching { bridge.resizeDisplay(displayId, surface, width, height, dpi) }.getOrDefault(false)
            if (ok) return true
        }
        return fallback.resizeDisplay(displayId, surface, width, height, dpi)
    }

    override fun releaseDisplay(displayId: Int) {
        activeBridge()?.let { runCatching { it.releaseDisplay(displayId) } }
        fallback.releaseDisplay(displayId)
    }

    override fun startApp(displayId: Int, packageName: String, cold: Boolean): DisplayLaunchStatus {
        val bridge = activeBridge()
        if (bridge != null) {
            val code = runCatching { bridge.startApp(displayId, packageName, cold) }.getOrNull()
            if (code != null) return DisplayLaunchStatus.fromCode(code)
        }
        return fallback.startApp(displayId, packageName, cold)
    }

    override fun startAppInUser(
        displayId: Int,
        packageName: String,
        userId: Int,
        cold: Boolean,
    ): DisplayLaunchStatus {
        val bridge = activeBridge() ?: return DisplayLaunchStatus.COPY_NOT_FOUND
        val code = runCatching { bridge.startAppInUser(displayId, packageName, userId, cold) }.getOrDefault(8)
        return DisplayLaunchStatus.fromCode(code)
    }

    override fun startView(
        displayId: Int,
        action: String?,
        uri: String?,
        packageName: String?,
    ): DisplayLaunchStatus {
        val bridge = activeBridge()
        if (bridge != null) {
            val code = runCatching { bridge.startView(displayId, action, uri, packageName) }.getOrNull()
            if (code != null) return DisplayLaunchStatus.fromCode(code)
        }
        return fallback.startView(displayId, action, uri, packageName)
    }

    override fun startShareText(displayId: Int, packageName: String, text: String): DisplayLaunchStatus {
        val bridge = activeBridge()
        if (bridge != null) {
            val code = runCatching { bridge.startShareText(displayId, packageName, text) }.getOrNull()
            if (code != null) return DisplayLaunchStatus.fromCode(code)
        }
        return fallback.startShareText(displayId, packageName, text)
    }

    override fun startShareFile(
        displayId: Int,
        packageName: String,
        uri: Uri,
        mime: String,
        text: String?,
    ): DisplayLaunchStatus {
        val bridge = activeBridge()
        if (bridge != null) {
            val code = runCatching {
                bridge.startShareFile(displayId, packageName, uri.toString(), mime, text)
            }.getOrNull()
            if (code != null) return DisplayLaunchStatus.fromCode(code)
        }
        return fallback.startShareFile(displayId, packageName, uri, mime, text)
    }

    override fun startSystemIntent(displayId: Int, intent: Intent): DisplayLaunchStatus {
        val bridge = activeBridge()
        if (bridge != null) {
            val code = runCatching { bridge.startSystemIntent(displayId, intent) }.getOrNull()
            if (code != null) return DisplayLaunchStatus.fromCode(code)
        }
        return fallback.startSystemIntent(displayId, intent)
    }

    override fun topTaskId(displayId: Int): Int =
        activeBridge()?.let { runCatching { it.topTaskId(displayId) }.getOrDefault(-1) } ?: -1

    override fun topActivity(displayId: Int): String? =
        activeBridge()?.let { runCatching { it.topActivity(displayId) }.getOrNull() }

    override fun packageOfTask(taskId: Int): String? =
        activeBridge()?.let { runCatching { it.packageOfTask(taskId) }.getOrNull() }

    override fun userOfTask(taskId: Int): Int =
        activeBridge()?.let { runCatching { it.userOfTask(taskId) }.getOrDefault(-1) } ?: -1

    override fun displayOfTask(taskId: Int): Int =
        activeBridge()?.let { runCatching { it.displayOfTask(taskId) }.getOrDefault(-1) } ?: -1

    override fun moveTask(taskId: Int, targetDisplayId: Int): Boolean =
        activeBridge()?.let { runCatching { it.moveTask(taskId, targetDisplayId) }.getOrDefault(false) } ?: false

    override fun visibleOnMainScreen(packageName: String, userId: Int): Boolean =
        activeBridge()?.let { runCatching { it.visibleOnMainScreen(packageName, userId) }.getOrDefault(false) } ?: false

    override fun watchMainScreen(windowMs: Int): Int =
        activeBridge()?.let { runCatching { it.watchMainScreen(windowMs) }.getOrDefault(-1) } ?: -1

    override fun mainArrivals(sinceUptimeMs: Long): List<MainScreenSpill.Arrival> =
        activeBridge()?.let { runCatching { it.mainArrivals(sinceUptimeMs) }.getOrDefault(emptyList()) } ?: emptyList()

    override fun injectTap(displayId: Int, x: Int, y: Int): Boolean =
        activeBridge()?.let { runCatching { it.injectTap(displayId, x, y) }.getOrDefault(false) } ?: false

    override fun injectStroke(displayId: Int, xs: IntArray, ys: IntArray, timesMs: LongArray): Boolean =
        activeBridge()?.let { runCatching { it.injectStroke(displayId, xs, ys, timesMs) }.getOrDefault(false) } ?: false

    override fun injectTouchEvent(
        displayId: Int,
        action: Int,
        downTime: Long,
        eventTime: Long,
        pointerIds: IntArray,
        xs: FloatArray,
        ys: FloatArray,
    ): Boolean = activeBridge()?.let {
        runCatching { it.injectTouchEvent(displayId, action, downTime, eventTime, pointerIds, xs, ys) }.getOrDefault(false)
    } ?: false

    override fun injectKey(displayId: Int, keyCode: Int): Boolean =
        activeBridge()?.let { runCatching { it.injectKey(displayId, keyCode) }.getOrDefault(false) } ?: false

    override fun injectCtrlKey(displayId: Int, keyCode: Int): Int =
        activeBridge()?.let { runCatching { it.injectCtrlKey(displayId, keyCode) }.getOrDefault(0) } ?: 0

    override fun injectAsciiText(displayId: Int, taskId: Int, packageName: String, text: String): Int =
        activeBridge()?.let { runCatching { it.injectAsciiText(displayId, taskId, packageName, text) }.getOrDefault(0) } ?: 0

    override fun setAudioMuted(packageName: String, muted: Boolean): Boolean =
        activeBridge()?.let { runCatching { it.setAudioMuted(packageName, muted) }.getOrDefault(false) } ?: false

    override fun runCommand(command: String): SystemCommandResult? =
        activeBridge()?.let { runCatching { it.runCommand(command) }.getOrNull() }

    override fun runSystemCommand(displayId: Int, command: String): SystemCommandResult? =
        activeBridge()?.let { runCatching { it.runSystemCommand(displayId, command) }.getOrNull() }

    companion object {
        private const val TAG = "NosihPrivDisplay"
    }
}

/** Factory selecting the best display backend available on the current device. */
object NosihDisplayBackendFactory {
    fun create(
        context: Context,
        privilegedBridgeProvider: () -> PrivilegedShellBridge? = { null },
    ): NosihDisplayBackend {
        val standard = StandardVirtualDisplayBackend(context.applicationContext)
        return PrivilegedDisplayBackend(privilegedBridgeProvider, standard)
    }
}
