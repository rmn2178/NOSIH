package com.nosih.vdisplay

import android.accounts.AccountManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.SystemClock
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import com.nosih.core.device.access.AppAccessPolicy
import com.nosih.core.screen.uistate.ActionResult
import com.nosih.core.screen.uistate.LaunchChoice
import com.nosih.core.screen.uistate.LaunchChooser
import com.nosih.core.screen.uistate.OpenedElsewhere
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedDeque

/**
 * Pure decision logic for detecting when an app started by NOSIH on the hidden VirtualDisplay
 * escapes onto the user's main screen (`Display.DEFAULT_DISPLAY`).
 *
 * Never steals an app the user is actively interacting with or launched themselves from the home
 * screen / notification shade / recents.
 */
object MainScreenSpill {
    const val MAIN = 0
    const val NEW = -1

    data class Arrival(
        val taskId: Int,
        val packageName: String?,
        val userId: Int,
        val at: Long,
        val from: Int,
        val sameTask: Boolean,
        val standard: Boolean,
        val now: Int,
        val topActivity: String? = null,
    )

    data class Tap(val at: Long, val packageName: String?)

    sealed interface Verdict {
        val arrival: Arrival
    }

    /** App spilled onto the main screen from the agent action: pull it back to NOSIH's VirtualDisplay. */
    data class PullBack(override val arrival: Arrival) : Verdict

    /** App landed inside an app the user is actively using on the main screen: leave it untouched. */
    data class InUse(override val arrival: Arrival) : Verdict

    enum class Handling {
        /** Relocate the task back to NOSIH's VirtualDisplay. */
        Move,

        /** System chooser/picker asking the user which app/profile to use: keep on main screen and wait. */
        LeaveForUser,
    }

    data class LastStart(val packageName: String, val launchedFrom: String?)

    fun isUserTap(eventType: Int): Boolean = when (eventType) {
        AccessibilityEvent.TYPE_VIEW_CLICKED,
        AccessibilityEvent.TYPE_VIEW_LONG_CLICKED,
        AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED,
        AccessibilityEvent.TYPE_TOUCH_INTERACTION_START,
        -> true
        else -> false
    }

    fun userActive(userActiveBefore: Boolean, baselineInteractions: Long, currentInteractions: Long): Boolean =
        userActiveBefore || (baselineInteractions >= 0L && currentInteractions != baselineInteractions)

    fun decide(
        arrivals: List<Arrival>,
        since: Long,
        windowMs: Long,
        topBefore: Int,
        excluded: Set<String>,
        userTaps: List<Tap>,
        homePackages: Set<String> = emptySet(),
        userActiveBefore: Boolean = false,
    ): List<Verdict> {
        val ordered = arrivals.sortedBy { it.at }
        val navReturns = ordered
            .filter { (it.packageName in homePackages || !it.standard) && (it.from == NEW || it.from == MAIN) }
            .map { it.at }
        val out = LinkedHashMap<Int, Verdict>()
        for (a in ordered) {
            val v = verdict(a, since, windowMs, topBefore, excluded, userTaps, navReturns, userActiveBefore) ?: continue
            out.remove(a.taskId)
            out[a.taskId] = v
        }
        return out.values.toList()
    }

    fun handling(systemPackage: Boolean, systemPicker: Boolean, optionsMatch: Boolean): Handling =
        if (systemPackage && (systemPicker || optionsMatch)) Handling.LeaveForUser else Handling.Move

    fun picked(
        arrivals: List<Arrival>,
        chooserTask: Int,
        gone: Long,
        slackMs: Long,
        waitMs: Long,
        topBefore: Int,
        excluded: Set<String>,
        homePackages: Set<String> = emptySet(),
    ): Arrival? = decide(
        arrivals = arrivals.filter { it.taskId != chooserTask },
        since = gone - slackMs,
        windowMs = waitMs + slackMs,
        topBefore = topBefore,
        excluded = excluded,
        userTaps = emptyList(),
        homePackages = homePackages,
    ).filterIsInstance<PullBack>().lastOrNull()?.arrival

    fun needsUser(passwordField: Boolean, readable: Boolean, secureWindow: Boolean): Boolean =
        passwordField || (!readable && secureWindow)

    fun authenticatorUi(pkg: String, authenticators: Set<String>, hasLauncher: Boolean): Boolean =
        pkg in authenticators && !hasLauncher

    fun lastStart(dump: String): LastStart? {
        val block = dump.substringAfter("mLastStarter:", "").substringAfter("mStartActivity:", "")
        if (block.isEmpty()) return null
        val pkg = Regex("""\bpackageName=(\S+)""").find(block)?.groupValues?.get(1) ?: return null
        val from = Regex("""\blaunchedFromPackage=(\S+)""").find(block)?.groupValues?.get(1)?.takeIf { it != "null" }
        return LastStart(pkg, from)
    }

    fun userLaunched(pkg: String, last: LastStart?, launchSurfaces: Set<String>): Boolean =
        last != null && last.packageName == pkg && last.launchedFrom in launchSurfaces

    private fun verdict(
        a: Arrival,
        since: Long,
        windowMs: Long,
        topBefore: Int,
        excluded: Set<String>,
        userTaps: List<Tap>,
        homeReturns: List<Long>,
        userActiveBefore: Boolean,
    ): Verdict? {
        if (a.at < since || a.at > since + windowMs) return null
        val pkg = a.packageName ?: return null
        if (!a.standard || pkg in excluded) return null
        if (a.from != NEW && a.from != MAIN) return null
        if (a.now != MAIN) return null
        if (homeReturns.any { it in since..a.at }) return null
        if (userTaps.any { it.at in since..a.at }) return null
        if (userActiveBefore) return InUse(a)
        if (userTaps.any { it.at >= a.at && it.packageName == pkg }) return InUse(a)
        if (a.taskId == topBefore) return if (a.sameTask) InUse(a) else null
        return PullBack(a)
    }
}

/** Pending system chooser/picker shown on the user's main screen awaiting user selection. */
data class UserPick(
    val taskId: Int,
    val packageName: String,
    val app: String?,
    val topBefore: Int,
    val agentTop: Int,
    val since: Long,
)

/** Outcome of awaiting a main-screen system picker selection. */
sealed interface PickResult {
    data object Settled : PickResult
    data class NeedsUser(
        val taskId: Int,
        val packageName: String,
        val app: String?,
        val userId: Int,
    ) : PickResult
}

/**
 * Monitors the user's main screen before/after VirtualDisplay actions, distinguishes system pickers
 * and sensitive auth/payment popups (`OpenedElsewhere(needsUser = true)`), and either relocates
 * unintentional app spills back to the hidden VirtualDisplay or triggers Human Takeover.
 */
class ScreenSpillGuard(
    private val context: Context,
    private val backend: NosihDisplayBackend,
    private val display: LazyVirtualDisplay,
    private val appAccess: AppAccessPolicy,
    private val mainWindowsProvider: () -> List<AccessibilityWindowInfo>,
    private val isHandedOver: () -> Boolean = { false },
    private val waitStable: suspend (Long) -> Boolean = { true },
    private val otherProfilesProvider: suspend () -> Map<String, List<String>> = { emptyMap() },
    private val takeMainScreenshotSecureCheck: suspend () -> Boolean = { false },
) {
    data class Watch(
        val since: Long,
        val topBefore: Int,
        val agentTopBefore: Int,
        val userActiveBefore: Boolean,
    )

    data class Spill(
        val opened: OpenedElsewhere,
        val chooser: LaunchChoice?,
    )

    @Volatile var watch: Watch? = null
        private set

    @Volatile private var consumed = 0L
    @Volatile private var lastInteractions = -1L
    @Volatile private var pendingReport: Spill? = null
    @Volatile private var tapWatch: Job? = null
    @Volatile private var tapWatchUntil = 0L

    val adoptedTasks: MutableSet<Int> = ConcurrentHashMap.newKeySet()

    private val _userPick = MutableStateFlow<UserPick?>(null)
    val userPick: StateFlow<UserPick?> = _userPick.asStateFlow()

    private val userTaps = ConcurrentLinkedDeque<MainScreenSpill.Tap>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val homeApps: Set<String> by lazy {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        runCatching {
            context.packageManager.queryIntentActivities(home, 0).mapNotNull { it.activityInfo?.packageName }
        }.getOrDefault(emptyList()).toSet()
    }

    private val notSpills: Set<String> by lazy { homeApps + context.packageName }
    private val launchSurfaces: Set<String> by lazy { homeApps + SYSTEM_UI_PACKAGE }

    private val systemPickers: Set<String> by lazy {
        val resolveIntents = listOf(
            Intent(Intent.ACTION_CHOOSER),
            Intent(Intent.ACTION_SEND).apply { type = "text/plain" },
        )
        resolveIntents.flatMap { intent ->
            runCatching {
                context.packageManager.queryIntentActivities(intent, 0).mapNotNull { it.activityInfo?.packageName }
            }.getOrDefault(emptyList())
        }.toSet() + setOf("android", "com.android.intentresolver")
    }

    /** Arms a spill watch before an agent action executes. Returns `null` when display is inactive or handed over. */
    fun armWatch(): Watch? {
        val engine = display.current ?: return null
        if (engine.isForegroundFallback || isHandedOver() || !backend.capabilities.supportsMainScreenWatch) {
            return null
        }
        val count = VirtualDisplayEventBus.mainInteractionCount()
        val userActiveBefore = MainScreenSpill.userActive(false, lastInteractions, count)
        lastInteractions = count
        val since = SystemClock.uptimeMillis()
        watchUserTaps(since + SPILL_WINDOW_MS)
        val top = runCatching { backend.watchMainScreen(SPILL_WINDOW_MS.toInt()) }.getOrDefault(-1)
        val agentTop = runCatching { backend.topTaskId(engine.displayId) }.getOrDefault(-1)
        return Watch(since, top, agentTop, userActiveBefore).also { watch = it }
    }

    private fun watchUserTaps(until: Long) {
        tapWatchUntil = maxOf(tapWatchUntil, until)
        if (tapWatch?.isActive == true) return
        tapWatch = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val collector = launch(start = CoroutineStart.UNDISPATCHED) {
                VirtualDisplayEventBus.eventsFor(Display.DEFAULT_DISPLAY).collect { e ->
                    val systemTouch = e.eventType == AccessibilityEvent.TYPE_TOUCH_INTERACTION_START
                    if (MainScreenSpill.isUserTap(e.eventType) &&
                        (systemTouch || e.packageName != context.packageName)
                    ) {
                        val at = if (systemTouch) e.eventTime else SystemClock.uptimeMillis()
                        userTaps.addLast(MainScreenSpill.Tap(at, e.packageName))
                        while (userTaps.size > MAX_USER_TAPS) userTaps.pollFirst()
                    }
                }
            }
            while (true) {
                val left = tapWatchUntil - SystemClock.uptimeMillis()
                if (left <= 0L) break
                delay(left)
            }
            collector.cancel()
        }
    }

    /** Inspects main-screen arrivals immediately after an action and pulls back unintended spills. */
    suspend fun takeSpill(w: Watch?, userActiveBefore: Boolean = w?.userActiveBefore == true): Spill? {
        if (w == null || isHandedOver()) return null
        val arrivals = runCatching { backend.mainArrivals(maxOf(w.since, consumed + 1L)) }
            .getOrDefault(emptyList())
        arrivals.maxOfOrNull { it.at }?.let { consumed = maxOf(consumed, it) }
        var last: Spill? = null
        val verdicts = MainScreenSpill.decide(
            arrivals = arrivals,
            since = w.since,
            windowMs = SPILL_WINDOW_MS,
            topBefore = w.topBefore,
            excluded = notSpills,
            userTaps = userTaps.toList(),
            homePackages = homeApps,
            userActiveBefore = userActiveBefore,
        )
        for (v in verdicts) {
            val a = v.arrival
            val pkg = a.packageName ?: continue
            if (v is MainScreenSpill.PullBack && userLaunched(pkg)) {
                Log.i(TAG, "Task ${a.taskId} ($pkg) was launched by user from launch surface; leaving on main screen")
                continue
            }
            // Enforce PrivacyGuardian / AppAccessPolicy before reading or moving a spilled package.
            appAccess.current().denial(pkg)?.let { throw it }
            last = when (v) {
                is MainScreenSpill.PullBack ->
                    leaveForUser(a, pkg, w) ?: leavePopup(a, pkg) ?: pullBack(a, pkg) ?: last
                is MainScreenSpill.InUse -> Spill(
                    opened = OpenedElsewhere(
                        packageName = pkg,
                        app = appLabel(pkg),
                        pulledBack = false,
                        inProfile = inProfileOf(pkg, a.userId),
                    ),
                    chooser = null,
                )
            }
        }
        return last
    }

    /** Checks for delayed spills before the next screen observation. */
    suspend fun lateSpill(): Spill? {
        pendingReport?.let {
            pendingReport = null
            return it
        }
        val w = watch ?: return null
        val userActive = MainScreenSpill.userActive(
            w.userActiveBefore,
            lastInteractions,
            VirtualDisplayEventBus.mainInteractionCount(),
        )
        val spill = takeSpill(w, userActive)
        if (SystemClock.uptimeMillis() > w.since + SPILL_WINDOW_MS) watch = null
        return spill
    }

    /** Checks whether a spilled main-screen window requires Human Takeover (login, payment, auth popup). */
    suspend fun needsUserWindow(a: MainScreenSpill.Arrival, pkg: String): Boolean {
        if (isAuthenticatorUi(pkg)) return true
        val activity = a.topActivity?.let {
            runCatching { context.packageManager.getActivityInfo(ComponentName(pkg, it), 0) }.getOrNull()
        }
        if (activity != null && (activity.flags and ActivityInfo.FLAG_EXCLUDE_FROM_RECENTS) != 0) return true
        val metrics = context.resources.displayMetrics
        var window = topMainWindowOf(pkg)
        if (window == null) {
            delay(POPUP_SETTLE_MS)
            window = topMainWindowOf(pkg) ?: return false
        }
        if (isNarrow(window, metrics)) {
            delay(POPUP_SETTLE_MS)
            val settled = topMainWindowOf(pkg) ?: return false
            if (isNarrow(settled, metrics)) return true
            window = settled
        }
        return VirtualScreenReader.read(listOf(window), metrics.widthPixels, metrics.heightPixels).passwordField
    }

    private suspend fun leavePopup(a: MainScreenSpill.Arrival, pkg: String): Spill? =
        if (needsUserWindow(a, pkg)) {
            Spill(
                opened = OpenedElsewhere(
                    packageName = pkg,
                    app = appLabel(pkg),
                    pulledBack = false,
                    inProfile = inProfileOf(pkg, a.userId),
                    needsUser = true,
                ),
                chooser = null,
            )
        } else {
            null
        }

    private suspend fun leaveForUser(a: MainScreenSpill.Arrival, pkg: String, w: Watch): Spill? {
        val system = isSystemPackage(pkg)
        val choice = if (system) mainChooser(pkg) else null
        if (MainScreenSpill.handling(system, pkg in systemPickers, choice != null) != MainScreenSpill.Handling.LeaveForUser) {
            return null
        }
        val app = choice?.options?.firstOrNull()?.label ?: appLabel(pkg)
        _userPick.value = UserPick(a.taskId, pkg, app, w.topBefore, w.agentTopBefore, a.at)
        return Spill(
            opened = OpenedElsewhere(pkg, app, pulledBack = false, picker = true),
            chooser = choice,
        )
    }

    suspend fun pullBack(a: MainScreenSpill.Arrival, pkg: String, byUser: Boolean = false): Spill? {
        val engine = display.current ?: return null
        if (engine.isForegroundFallback) return null
        if (!runCatching { backend.moveTask(a.taskId, engine.displayId) }.getOrDefault(false)) {
            Log.w(TAG, "Could not move task ${a.taskId} ($pkg) back from main screen")
            return null
        }
        adoptedTasks += a.taskId
        val deadline = SystemClock.uptimeMillis() + LAUNCH_WAIT_MS
        while (runCatching { backend.topTaskId(engine.displayId) }.getOrDefault(-1) != a.taskId &&
            SystemClock.uptimeMillis() < deadline
        ) {
            delay(POLL_MS)
        }
        waitStable(SETTLE_CAP_MS)
        val profile = if (isSystemPackage(pkg)) null else inProfileOf(pkg, a.userId)
        return Spill(
            opened = OpenedElsewhere(
                packageName = pkg,
                app = appLabel(pkg),
                pulledBack = true,
                inProfile = profile,
                byUser = byUser,
            ),
            chooser = null,
        )
    }

    suspend fun awaitUserPick(): PickResult? = withContext(Dispatchers.IO) {
        val pick = _userPick.value ?: return@withContext null
        val engine = display.current
        try {
            while (runCatching { backend.displayOfTask(pick.taskId) }.getOrDefault(-1) == Display.DEFAULT_DISPLAY) {
                runCatching { backend.watchMainScreen(SPILL_WINDOW_MS.toInt()) }
                delay(PICK_POLL_MS)
            }
            val gone = SystemClock.uptimeMillis()
            runCatching { backend.watchMainScreen(SPILL_WINDOW_MS.toInt()) }
            val deadline = gone + PICK_WAIT_MS
            while (true) {
                val arrivals = runCatching { backend.mainArrivals(pick.since) }.getOrDefault(emptyList())
                val opened = MainScreenSpill.picked(
                    arrivals = arrivals,
                    chooserTask = pick.taskId,
                    gone = gone,
                    slackMs = PICK_SLACK_MS,
                    waitMs = PICK_WAIT_MS,
                    topBefore = pick.topBefore,
                    excluded = notSpills,
                    homePackages = homeApps,
                )
                arrivals.maxOfOrNull { it.at }?.let { consumed = maxOf(consumed, it) }
                if (opened != null) {
                    val pkg = opened.packageName ?: break
                    if (needsUserOnMain(pkg) || needsUserWindow(opened, pkg)) {
                        return@withContext PickResult.NeedsUser(opened.taskId, pkg, appLabel(pkg) ?: pick.app, opened.userId)
                    }
                    pendingReport = pullBack(opened, pkg)
                    return@withContext PickResult.Settled
                }
                if (engine != null) {
                    val top = runCatching { backend.topTaskId(engine.displayId) }.getOrDefault(-1)
                    if (top >= 0 && top != pick.agentTop && top !in adoptedTasks) {
                        adoptedTasks += top
                        waitStable(SETTLE_CAP_MS)
                        val pkg = runCatching { backend.packageOfTask(top) }.getOrNull() ?: pick.packageName
                        val profile = inProfileOf(pkg, runCatching { backend.userOfTask(top) }.getOrDefault(-1))
                        pendingReport = Spill(OpenedElsewhere(pkg, appLabel(pkg), pulledBack = true, inProfile = profile), null)
                        return@withContext PickResult.Settled
                    }
                }
                if (SystemClock.uptimeMillis() >= deadline) break
                delay(POLL_MS)
            }
            pendingReport = Spill(
                OpenedElsewhere(pick.packageName, pick.app, pulledBack = false, picker = true, closed = true),
                null,
            )
            PickResult.Settled
        } finally {
            _userPick.value = null
        }
    }

    suspend fun afterUserStep(r: PickResult.NeedsUser) = withContext(Dispatchers.IO) {
        val still = runCatching { backend.displayOfTask(r.taskId) }.getOrDefault(-1) == Display.DEFAULT_DISPLAY
        val moved = if (still) {
            pullBack(
                MainScreenSpill.Arrival(
                    taskId = r.taskId,
                    packageName = r.packageName,
                    userId = r.userId,
                    at = 0L,
                    from = Display.DEFAULT_DISPLAY,
                    sameTask = false,
                    standard = true,
                    now = Display.DEFAULT_DISPLAY,
                ),
                r.packageName,
                byUser = true,
            )
        } else {
            null
        }
        pendingReport = moved ?: Spill(OpenedElsewhere(r.packageName, r.app, pulledBack = false, byUser = true), null)
    }

    private suspend fun needsUserOnMain(pkg: String): Boolean {
        appAccess.current().denial(pkg)?.let { throw it }
        val deadline = SystemClock.uptimeMillis() + PICK_READ_MS
        while (true) {
            val mine = VirtualScreenReader.contentWindows(mainWindowsProvider())
                .filter { it.root?.packageName?.toString() == pkg }
            val r = mine.takeIf { it.isNotEmpty() }?.let {
                VirtualScreenReader.read(it, display.width, display.height)
            }
            val readable = r?.entries?.any { it.element.meaningful } == true
            if (r?.passwordField == true || readable) {
                return MainScreenSpill.needsUser(r?.passwordField == true, readable, secureWindow = false)
            }
            if (SystemClock.uptimeMillis() >= deadline) {
                val secure = try {
                    takeMainScreenshotSecureCheck()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    false
                }
                return MainScreenSpill.needsUser(passwordField = false, readable = false, secureWindow = secure)
            }
            delay(POLL_MS * 2)
        }
    }

    private suspend fun mainChooser(pkg: String): LaunchChoice? {
        val window = topMainWindowOf(pkg) ?: return null
        val elements = VirtualScreenReader.read(listOf(window), display.width, display.height).entries.map { it.element }
        for ((app, names) in otherProfilesProvider()) {
            val label = appLabel(app) ?: continue
            LaunchChooser.options(label, elements, names)?.let { return LaunchChoice(pkg, it) }
        }
        return null
    }

    private fun topMainWindowOf(pkg: String): AccessibilityWindowInfo? =
        VirtualScreenReader.contentWindows(mainWindowsProvider())
            .firstOrNull { it.root?.packageName?.toString() == pkg }

    private fun userLaunched(pkg: String): Boolean {
        val dump = backend.runCommand("dumpsys activity starter")?.output ?: return false
        return MainScreenSpill.userLaunched(pkg, MainScreenSpill.lastStart(dump), launchSurfaces)
    }

    private fun isAuthenticatorUi(pkg: String): Boolean {
        val authenticators = runCatching {
            AccountManager.get(context).authenticatorTypes.mapNotNull { it.packageName }.toSet()
        }.getOrDefault(emptySet())
        if (pkg !in authenticators) return false
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg)
        val hasLauncher = runCatching {
            context.packageManager.queryIntentActivities(launcher, 0).isNotEmpty()
        }.getOrDefault(true)
        return MainScreenSpill.authenticatorUi(pkg, authenticators, hasLauncher)
    }

    private fun isNarrow(window: AccessibilityWindowInfo, metrics: DisplayMetrics): Boolean {
        val bounds = Rect()
        window.getBoundsInScreen(bounds)
        return bounds.width() < metrics.widthPixels * FULL_SCREEN_SHARE ||
            bounds.height() < metrics.heightPixels * FULL_SCREEN_SHARE
    }

    private fun isSystemPackage(pkg: String): Boolean = runCatching {
        val info = context.packageManager.getApplicationInfo(pkg, 0)
        (info.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
    }.getOrDefault(false)

    private fun appLabel(pkg: String): String? = runCatching {
        val info = context.packageManager.getApplicationInfo(pkg, 0)
        context.packageManager.getApplicationLabel(info).toString().takeIf { it.isNotBlank() }
    }.getOrNull()

    private suspend fun inProfileOf(pkg: String, userId: Int): String? {
        if (userId < 0 || pkg !in otherProfilesProvider()) return null
        val myUser = android.os.Process.myUserHandle().hashCode()
        return if (userId == myUser) OpenedElsewhere.MAIN_PROFILE else OpenedElsewhere.OTHER_PROFILE
    }

    fun hintForSpill(o: OpenedElsewhere): String {
        val name = "${o.app ?: o.packageName} (${o.packageName})"
        val copy = when (o.inProfile) {
            OpenedElsewhere.OTHER_PROFILE ->
                " It is the secondary profile/clone copy of the app."
            OpenedElsewhere.MAIN_PROFILE ->
                " It is the primary copy of the app."
            else -> ""
        }
        return when {
            o.closed -> "The user dismissed the system picker on their screen without choosing."
            o.byUser && !o.pulledBack -> "$name needed user input; the user completed it and closed it."
            o.byUser -> "$name needed user input; the user completed it and it is now active on NOSIH's display."
            o.needsUser && o.onUserScreen ->
                "$name opened a login, verification, or payment prompt on the user's screen. Hand over control to the user."
            o.pulledBack -> "$name opened on the main screen and was pulled back onto NOSIH's hidden display.$copy"
            else -> "$name is actively in use on the user's main screen and was left untouched."
        }
    }

    fun close() {
        tapWatch?.cancel()
        tapWatch = null
        scope.coroutineContext.cancelChildren()
    }

    companion object {
        private const val TAG = "NosihSpillGuard"
        private const val SYSTEM_UI_PACKAGE = "com.android.systemui"
        const val SPILL_WINDOW_MS = 4_500L
        const val POPUP_SETTLE_MS = 350L
        const val LAUNCH_WAIT_MS = 3_500L
        const val SETTLE_CAP_MS = 1_500L
        const val PICK_POLL_MS = 250L
        const val PICK_WAIT_MS = 3_000L
        const val PICK_SLACK_MS = 500L
        const val PICK_READ_MS = 1_200L
        const val POLL_MS = 120L
        const val MAX_USER_TAPS = 24
        const val FULL_SCREEN_SHARE = 0.85f
    }
}

/**
 * Bidirectional handoff between the user's foreground screen (`Display.DEFAULT_DISPLAY`) and
 * NOSIH's hidden VirtualDisplay.
 *
 * - [adopt] moves the user's currently open app onto NOSIH's hidden display (preserving page state)
 *   or falls back to opening it cleanly on the hidden display.
 * - [present] moves NOSIH's active background task onto the user's foreground screen for Human Takeover.
 */
class UserAppHandoff(
    private val context: Context,
    private val backend: NosihDisplayBackend,
    private val display: LazyVirtualDisplay,
    private val appAccess: AppAccessPolicy,
    private val openAppFallback: suspend (String) -> ActionResult,
    private val waitStable: suspend (Long) -> Boolean,
    private val onTargetChanged: (packageName: String?, taskId: Int) -> Unit,
    private val currentTargetProvider: () -> Pair<String?, Int>,
) {
    @Volatile
    private var adoptedTaskId: Int = -1

    private fun launchers(): Set<String> = setOfNotNull(
        context.packageManager.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            PackageManager.MATCH_DEFAULT_ONLY,
        )?.activityInfo?.packageName,
        "android",
    )

    suspend fun adopt(): ActionResult = withContext(Dispatchers.IO) {
        val task = runCatching { backend.topTaskId(Display.DEFAULT_DISPLAY) }.getOrDefault(-1)
        val pkg = if (task >= 0) runCatching { backend.packageOfTask(task) }.getOrNull() else null
        if (pkg == null || pkg == context.packageName || pkg in launchers() || pkg == "com.android.systemui") {
            return@withContext ActionResult.Failed(
                NO_USER_APP,
                "No user app is currently open on the main screen. Specify which app to open.",
            )
        }
        appAccess.current().denial(pkg)?.let { throw it }
        val engine = display.get()
        if (engine.isForegroundFallback || !backend.capabilities.supportsTaskMove) {
            return@withContext when (val r = openAppFallback(pkg)) {
                is ActionResult.Ok -> r.copy(
                    hint = "Opened $pkg on NOSIH's workspace display (task move unavailable on standard backend).",
                )
                else -> r
            }
        }
        val moved = runCatching { backend.moveTask(task, engine.displayId) }.getOrDefault(false)
        if (!moved) {
            return@withContext when (val r = openAppFallback(pkg)) {
                is ActionResult.Ok -> r.copy(
                    hint = "Could not relocate the user's task directly; opened $pkg fresh on NOSIH's hidden display.",
                )
                else -> r
            }
        }
        val deadline = SystemClock.uptimeMillis() + ScreenSpillGuard.LAUNCH_WAIT_MS
        while (runCatching { backend.topTaskId(engine.displayId) }.getOrDefault(-1) != task &&
            SystemClock.uptimeMillis() < deadline
        ) {
            delay(ScreenSpillGuard.POLL_MS)
        }
        waitStable(ScreenSpillGuard.SETTLE_CAP_MS)
        adoptedTaskId = task
        onTargetChanged(pkg, task)
        val label = runCatching {
            val info = context.packageManager.getApplicationInfo(pkg, 0)
            context.packageManager.getApplicationLabel(info).toString()
        }.getOrNull() ?: pkg
        ActionResult.Ok(
            changed = true,
            hint = "Adopted $label ($pkg) onto NOSIH's hidden display at its current screen.",
        )
    }

    suspend fun present(): ActionResult = withContext(Dispatchers.IO) {
        val (targetPkg, targetTask) = currentTargetProvider()
        val task = targetTask.takeIf { it >= 0 } ?: adoptedTaskId.takeIf { it >= 0 }
        val engine = display.current
        if (task == null && targetPkg == null) {
            return@withContext ActionResult.Failed(
                NOTHING_TO_PRESENT,
                "No app is open on NOSIH's hidden display to hand back to the user.",
            )
        }
        onTargetChanged(null, -1)
        if (task != null && backend.capabilities.supportsTaskMove) {
            val moved = runCatching { backend.moveTask(task, Display.DEFAULT_DISPLAY) }.getOrDefault(false)
            if (moved) {
                adoptedTaskId = -1
                return@withContext ActionResult.Ok(
                    changed = true,
                    hint = "${targetPkg ?: "The app"} has been handed back to the user's main screen.",
                )
            }
        }
        // Fallback for standard VirtualDisplay backend: launch the target package cleanly onto Display.DEFAULT_DISPLAY
        if (targetPkg != null) {
            val status = backend.startApp(Display.DEFAULT_DISPLAY, targetPkg, cold = false)
            if (status == DisplayLaunchStatus.OK) {
                adoptedTaskId = -1
                return@withContext ActionResult.Ok(
                    changed = true,
                    hint = "$targetPkg is now open in front on the user's main screen for Human Takeover.",
                )
            }
        }
        if (targetPkg != null && engine != null) {
            onTargetChanged(targetPkg, task ?: -1)
        }
        ActionResult.Failed(
            PRESENT_FAILED,
            "Android did not move the app to the main screen. Open it directly from Recent Apps.",
        )
    }

    companion object {
        const val NO_USER_APP = "no_user_app"
        const val NOTHING_TO_PRESENT = "nothing_to_present"
        const val PRESENT_FAILED = "present_failed"
    }
}
