package com.nosih.vdisplay

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.view.Display
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.nosih.agent.AgentActionPolicy
import com.nosih.agent.AgentActionRequest
import com.nosih.agent.PolicyDecisionKind
import com.nosih.core.cap.phone.GesturePacing
import com.nosih.core.cap.phone.WheelMath
import com.nosih.core.device.access.AppAccessDenied
import com.nosih.core.device.access.AppAccessPolicy
import com.nosih.core.device.access.AppAccessState
import com.nosih.core.model.takeWhole
import com.nosih.core.screen.uistate.ActionResult
import com.nosih.core.screen.uistate.AfterTaskMarks
import com.nosih.core.screen.uistate.BackAffordance
import com.nosih.core.screen.uistate.DEFAULT_SWIPE_MS
import com.nosih.core.screen.uistate.ElementLocator
import com.nosih.core.screen.uistate.OpenedElsewhere
import com.nosih.core.screen.uistate.Relocation
import com.nosih.core.screen.uistate.ScreenCheck
import com.nosih.core.screen.uistate.ScreenDiagnosis
import com.nosih.core.screen.uistate.ScreenEvent
import com.nosih.core.screen.uistate.ScreenFacts
import com.nosih.core.screen.uistate.ScreenPort
import com.nosih.core.screen.uistate.ScreenSnapshot
import com.nosih.core.screen.uistate.SkipScan
import com.nosih.core.screen.uistate.SplashMemory
import com.nosih.core.screen.uistate.SystemAction
import com.nosih.core.screen.uistate.SystemActionResult
import com.nosih.core.screen.uistate.SystemCommandResult
import com.nosih.core.screen.uistate.UiElement
import com.nosih.core.screen.uistate.UiStates
import com.nosih.core.screen.uistate.UiTreeNode
import com.nosih.core.screen.uistate.UiWindowTree
import com.nosih.core.screen.uistate.WheelOutcome
import com.nosih.core.screen.uistate.ambiguousFieldReadback
import com.nosih.core.screen.uistate.normalize
import com.nosih.core.screen.uistate.relocate
import com.nosih.core.screen.visual.FrameGrid
import com.nosih.memory.MemorySecrets
import com.nosih.privacy.PrivacyGuardian
import com.nosih.service.NosihAccessibilityService
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicLong

/**
 * Lightweight display-scoped accessibility event bus.
 *
 * Wire `VirtualDisplayEventBus.onAccessibilityEvent(this, event)` inside
 * `NosihAccessibilityService.onAccessibilityEvent` (1-line hook) to stream per-display UI changes,
 * main-screen user interaction counters (for [ScreenSpillGuard]), and notification events.
 */
object VirtualDisplayEventBus {
    data class DisplayEventSnapshot(
        val displayId: Int,
        val eventType: Int,
        val eventTime: Long,
        val packageName: String?,
        val className: String?,
        val text: String,
    )

    private const val EVENT_BUFFER = 64

    private val events = MutableSharedFlow<DisplayEventSnapshot>(
        extraBufferCapacity = EVENT_BUFFER,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    private val notifications = MutableSharedFlow<ScreenEvent>(
        extraBufferCapacity = EVENT_BUFFER,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    private val windowChanges = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    private val mainInteractions = AtomicLong(0L)
    private val windowGeneration = AtomicLong(0L)

    private val MAIN_INTERACTION_TYPES = setOf(
        AccessibilityEvent.TYPE_VIEW_CLICKED,
        AccessibilityEvent.TYPE_VIEW_LONG_CLICKED,
        AccessibilityEvent.TYPE_VIEW_SCROLLED,
        AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED,
        AccessibilityEvent.TYPE_TOUCH_INTERACTION_START,
    )

    fun mainInteractionCount(): Long = mainInteractions.get()
    fun windowGeneration(): Long = windowGeneration.get()
    fun eventsFor(displayId: Int): Flow<DisplayEventSnapshot> = events.filter { it.displayId == displayId }
    fun notifications(): Flow<ScreenEvent> = notifications
    fun windowChanges(): Flow<Unit> = windowChanges

    /** Called from `NosihAccessibilityService.onAccessibilityEvent(event)`. */
    fun onAccessibilityEvent(service: NosihAccessibilityService, event: AccessibilityEvent) {
        val displayId = resolveDisplayId(service, event)
        val type = event.eventType
        if (type in MAIN_INTERACTION_TYPES && displayId == Display.DEFAULT_DISPLAY) {
            mainInteractions.incrementAndGet()
        }
        if (type == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            windowChanges.tryEmit(Unit)
        }
        if (type == AccessibilityEvent.TYPE_WINDOWS_CHANGED || type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            windowGeneration.incrementAndGet()
        }
        if (type == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED && notifications.subscriptionCount.value > 0) {
            val n = event.parcelableData as? Notification
            val title = n?.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            val body = n?.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            val text = listOfNotNull(title, body).joinToString(" ").ifBlank { event.text.joinToString(" ") }
            val safeText = if (MemorySecrets.refusal(text) != null) "[redacted]" else text.take(2_000)
            notifications.tryEmit(ScreenEvent("notification", event.packageName?.toString(), safeText))
        }
        if (events.subscriptionCount.value == 0 || displayId == Display.INVALID_DISPLAY) return
        val rawText = event.text.joinToString(" ").take(2_000)
        val safeText = if (MemorySecrets.refusal(rawText) != null) "[redacted]" else rawText
        events.tryEmit(
            DisplayEventSnapshot(
                displayId = displayId,
                eventType = type,
                eventTime = event.eventTime,
                packageName = event.packageName?.toString(),
                className = event.className?.toString(),
                text = safeText,
            ),
        )
    }

    private fun resolveDisplayId(service: NosihAccessibilityService, event: AccessibilityEvent): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return event.displayId
        val windowId = event.windowId
        if (windowId == -1) return Display.INVALID_DISPLAY
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val all = runCatching { service.windowsOnAllDisplays }.getOrNull() ?: return Display.INVALID_DISPLAY
            for (i in 0 until all.size()) {
                if (all.valueAt(i).any { it.id == windowId }) return all.keyAt(i)
            }
            return Display.INVALID_DISPLAY
        }
        val main = runCatching { service.windows }.getOrDefault(emptyList())
        return if (main.any { it.id == windowId }) Display.DEFAULT_DISPLAY else Display.INVALID_DISPLAY
    }
}

// ---------- Per-display Accessibility tree reader with NOSIH sensitive-field redaction ----------

internal class VirtualScreenRead(
    val entries: List<NodeEntry>,
    val hash: Long,
    val texts: List<String>,
    val passwordField: Boolean,
    val hasAppWindow: Boolean,
    val topPackage: String?,
    val windows: List<UiWindowTree> = emptyList(),
    val anyAppWindow: Boolean = hasAppWindow,
)

/**
 * Traverses [AccessibilityWindowInfo] trees scoped strictly to a target `displayId` (`windowsOnAllDisplays[displayId]`).
 * Automatically redacts password fields and PII/OTP/UPI/card patterns flagged by [MemorySecrets].
 */
internal object VirtualScreenReader {
    private const val MIN_SIZE = 5
    private const val MAX_DEPTH = 80
    private const val AGGREGATE_MAX = 60
    private const val REDACTED = "[redacted]"

    private val SKIPPED_TYPES = setOf(
        AccessibilityWindowInfo.TYPE_INPUT_METHOD,
        AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY,
        AccessibilityWindowInfo.TYPE_MAGNIFICATION_OVERLAY,
        AccessibilityWindowInfo.TYPE_SPLIT_SCREEN_DIVIDER,
    )

    fun windowsOn(service: NosihAccessibilityService?, displayId: Int): List<AccessibilityWindowInfo> {
        if (service == null) return emptyList()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val byDisplay = runCatching { service.windowsOnAllDisplays[displayId] }.getOrNull()
            if (byDisplay != null) return byDisplay
            if (displayId != Display.DEFAULT_DISPLAY) return emptyList()
        }
        if (displayId != Display.DEFAULT_DISPLAY) return emptyList()
        return runCatching { service.windows }.getOrDefault(emptyList())
    }

    fun contentWindows(windows: List<AccessibilityWindowInfo>): List<AccessibilityWindowInfo> =
        windows.filter { it.type !in SKIPPED_TYPES }.sortedByDescending { it.layer }

    fun topPackage(windows: List<AccessibilityWindowInfo>): String? =
        contentWindows(windows)
            .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            .firstNotNullOfOrNull { it.root?.packageName?.toString() }

    fun read(
        windows: List<AccessibilityWindowInfo>,
        width: Int,
        height: Int,
        redactSensitive: Boolean = true,
    ): VirtualScreenRead {
        val content = contentWindows(windows)
        val entries = mutableListOf<NodeEntry>()
        val texts = mutableListOf<String>()
        val seen = HashSet<String>()
        var hash = FNV_OFFSET
        var password = false
        var lastLabel: String? = null
        val rect = Rect()

        fun scrub(raw: String?, isSecret: Boolean): String? {
            if (raw.isNullOrBlank()) return null
            if (isSecret) return null
            if (redactSensitive && MemorySecrets.refusal(raw) != null) return REDACTED
            return raw
        }

        fun visit(n: AccessibilityNodeInfo, depth: Int, inList: Boolean): List<UiTreeNode> {
            if (depth > MAX_DEPTH) return emptyList()
            val visible = n.isVisibleToUser
            val editable = visible && canSetText(n)
            var ref: String? = null
            var clippedBounds = listOf(0, 0, 0, 0)
            if (visible) {
                n.getBoundsInScreen(rect)
                hash = mixNode(hash, n, rect)
                val isSecret = n.isPassword
                if (isSecret) password = true
                val rawOwn = if (isSecret) n.hintText?.toString()?.trim()?.ifEmpty { null } else ownLabel(n)
                val own = scrub(rawOwn, isSecret = false)
                own?.let(texts::add)
                clip(rect, width, height)
                clippedBounds = listOf(
                    normalize(rect.left, width),
                    normalize(rect.top, height),
                    normalize(rect.right, width),
                    normalize(rect.bottom, height),
                )
                val usable = rect.width() >= MIN_SIZE && rect.height() >= MIN_SIZE
                val interactive = n.isClickable || n.isLongClickable || editable || n.isScrollable
                if (usable && (own != null || interactive)) {
                    val label = scrub(labelOf(n, own), isSecret = isSecret).orEmpty()
                    val role = roleOf(n)
                    if (seen.add("$role|$label|${rect.flattenToString()}")) {
                        val id = "@e${entries.size + 1}"
                        ref = id
                        val rid = n.viewIdResourceName
                        val element = UiElement(
                            ref = id,
                            role = role,
                            name = label,
                            centerX = rect.centerX(),
                            centerY = rect.centerY(),
                            bounds = clippedBounds,
                            resourceId = if (label.isEmpty() || editable) readableResourceId(rid) else null,
                            clickable = n.isClickable,
                            editable = editable,
                            scrollable = n.isScrollable,
                            longClickable = n.isLongClickable,
                            hint = own != null && showingHint(n),
                            focused = n.isFocused,
                            secret = isSecret,
                            placeholder = if (editable) n.hintText?.toString()?.trim()?.ifEmpty { null } else null,
                            searchField = editable && n.className?.toString()?.contains("Search", ignoreCase = true) == true,
                            states = uiStates(n),
                        )
                        val locator = ElementLocator(
                            role = role,
                            name = label,
                            resourceId = rid,
                            centerX = rect.centerX(),
                            centerY = rect.centerY(),
                            context = lastLabel,
                            hint = element.hint,
                            inList = inList,
                        )
                        entries += NodeEntry(element, locator, n)
                        if (label.isNotEmpty()) lastLabel = label
                    }
                }
            }
            val childrenInList = inList || isList(n)
            val children = buildList {
                for (i in 0 until n.childCount) {
                    n.getChild(i)?.let { addAll(visit(it, depth + 1, childrenInList)) }
                }
            }
            if (!visible) return children
            return listOf(
                UiTreeNode(
                    role = roleOf(n),
                    bounds = clippedBounds,
                    ref = ref,
                    text = scrub(n.text?.toString(), n.isPassword),
                    description = scrub(n.contentDescription?.toString(), n.isPassword),
                    hintText = n.hintText?.toString()?.takeUnless { it.isBlank() },
                    resourceId = n.viewIdResourceName,
                    clickable = n.isClickable,
                    editable = editable,
                    scrollable = n.isScrollable,
                    longClickable = n.isLongClickable,
                    checkable = n.isCheckable,
                    checked = n.isChecked,
                    selected = n.isSelected,
                    enabled = n.isEnabled,
                    focused = n.isFocused,
                    secret = n.isPassword,
                    wheel = isWheel(n),
                    children = children,
                ),
            )
        }

        val trees = content.map { w ->
            val root = w.root
            UiWindowTree(
                id = w.id,
                type = when (w.type) {
                    AccessibilityWindowInfo.TYPE_APPLICATION -> "application"
                    AccessibilityWindowInfo.TYPE_SYSTEM -> "system"
                    else -> "other"
                },
                layer = w.layer,
                title = w.title?.toString(),
                packageName = root?.packageName?.toString(),
                active = w.isActive,
                focused = w.isFocused,
                nodes = root?.let { visit(it, 0, false) }.orEmpty(),
            )
        }
        return VirtualScreenRead(
            entries = entries,
            hash = hash,
            texts = texts,
            passwordField = password,
            hasAppWindow = content.any { it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.root != null },
            anyAppWindow = content.any { it.type == AccessibilityWindowInfo.TYPE_APPLICATION },
            topPackage = topPackage(windows),
            windows = trees,
        )
    }

    fun hash(windows: List<AccessibilityWindowInfo>): Long {
        var hash = FNV_OFFSET
        val rect = Rect()
        fun visit(n: AccessibilityNodeInfo, depth: Int) {
            if (depth > MAX_DEPTH) return
            if (n.isVisibleToUser) {
                n.getBoundsInScreen(rect)
                hash = mixNode(hash, n, rect)
            }
            for (i in 0 until n.childCount) n.getChild(i)?.let { visit(it, depth + 1) }
        }
        for (w in contentWindows(windows)) w.root?.let { visit(it, 0) }
        return hash
    }

    fun isWheel(n: AccessibilityNodeInfo): Boolean {
        if (n.className?.toString()?.endsWith("NumberPicker") == true) return true
        if (!n.isScrollable || n.childCount !in 3..12) return false
        val box = Rect().also(n::getBoundsInScreen)
        val r = Rect()
        val items = mutableListOf<WheelMath.Item>()
        for (i in 0 until n.childCount) {
            val c = n.getChild(i) ?: continue
            if (!c.isVisibleToUser) continue
            val label = ownLabel(c) ?: c.takeIf { it.childCount == 1 }?.getChild(0)?.let(::ownLabel) ?: return false
            c.getBoundsInScreen(r)
            items += WheelMath.Item(label, r.centerX(), r.centerY())
        }
        return WheelMath.looksLikeWheel(items.sortedBy { it.centerY }, box.left, box.right)
    }

    fun ownLabel(n: AccessibilityNodeInfo): String? {
        val text = n.text?.toString()?.trim()
        if (!text.isNullOrEmpty()) return text
        val desc = n.contentDescription?.toString()?.trim()
        if (!desc.isNullOrEmpty()) return desc
        return n.hintText?.toString()?.trim()?.ifEmpty { null }
    }

    fun labelOf(n: AccessibilityNodeInfo, own: String? = ownLabel(n)): String =
        own ?: if (n.isClickable) descendantLabel(n) else ""

    fun canSetText(n: AccessibilityNodeInfo): Boolean =
        n.isEditable || n.actionList.any { it.id == AccessibilityNodeInfo.ACTION_SET_TEXT }

    fun placeholderOf(n: AccessibilityNodeInfo): String? =
        if (showingHint(n)) n.text?.toString()?.trim()?.ifEmpty { null } ?: n.hintText?.toString()?.trim() else null

    fun fieldText(n: AccessibilityNodeInfo, placeholder: String? = null, typing: String? = null): String? {
        if (n.isPassword) return null
        if (n.isShowingHintText) return ""
        val text = n.text?.toString() ?: return ""
        val shown = text.trim()
        if (typing != null && shown == typing.trim()) return text
        if (showingHint(n) || (placeholder != null && shown == placeholder)) return ""
        if (ambiguousFieldReadback(shown, placeholder, typing)) return null
        return text
    }

    private fun showingHint(n: AccessibilityNodeInfo): Boolean {
        if (n.isShowingHintText) return true
        val hint = n.hintText?.toString()?.trim()
        if (hint.isNullOrEmpty()) return false
        val text = n.text?.toString()?.trim()
        return if (text.isNullOrEmpty()) n.contentDescription.isNullOrBlank() else text == hint
    }

    private fun descendantLabel(n: AccessibilityNodeInfo): String {
        val parts = mutableListOf<String>()
        fun walk(c: AccessibilityNodeInfo, depth: Int) {
            if (depth > 6 || parts.joinToString(" ").length > AGGREGATE_MAX) return
            for (i in 0 until c.childCount) {
                val child = c.getChild(i) ?: continue
                if (!child.isVisibleToUser) continue
                ownLabel(child)?.let { if (it !in parts) parts += it }
                walk(child, depth + 1)
            }
        }
        walk(n, 0)
        val joined = parts.joinToString(" ")
        return if (joined.length > AGGREGATE_MAX) joined.takeWhole(AGGREGATE_MAX) + "…" else joined
    }

    private fun isList(n: AccessibilityNodeInfo): Boolean {
        if (n.collectionInfo != null) return true
        val cls = n.className?.toString() ?: return false
        return cls.endsWith("RecyclerView") || cls.endsWith("ListView") || cls.endsWith("GridView")
    }

    private fun clip(rect: Rect, width: Int, height: Int) {
        if (!rect.intersect(0, 0, width, height)) rect.setEmpty()
    }

    private fun roleOf(n: AccessibilityNodeInfo): String =
        n.className?.toString()?.substringAfterLast('.')?.ifEmpty { null } ?: "View"

    @Suppress("DEPRECATION")
    private fun uiStates(n: AccessibilityNodeInfo): Set<String> = buildSet {
        if (n.isChecked) add(UiStates.CHECKED)
        if (n.isSelected) add(UiStates.SELECTED)
        if (!n.isEnabled) add(UiStates.DISABLED)
    }

    @Suppress("DEPRECATION")
    private fun mixNode(h0: Long, n: AccessibilityNodeInfo, rect: Rect): Long {
        var h = mix(h0, n.className)
        h = mix(h, n.text)
        h = mix(h, n.contentDescription)
        h = mixInt(h, rect.left)
        h = mixInt(h, rect.top)
        h = mixInt(h, rect.right)
        h = mixInt(h, rect.bottom)
        h = mixBool(h, n.isChecked)
        h = mixBool(h, n.isSelected)
        h = mixBool(h, n.isEnabled)
        h = mixBool(h, n.isFocused)
        h = mixInt(h, n.textSelectionStart)
        return mixInt(h, n.textSelectionEnd)
    }

    private val ID_WORD = Regex("^[A-Za-z0-9_]{4,}$")
    private val ID_LETTERS = Regex("[A-Za-z]{3}")

    private fun readableResourceId(id: String?): String? {
        val short = id?.substringAfterLast('/') ?: return null
        return short.takeIf { ID_WORD.matches(it) && ID_LETTERS.containsMatchIn(it) }
    }

    private const val FNV_OFFSET = -0x340d631b7bdddcdbL
    private const val FNV_PRIME = 0x100000001b3L

    private fun end(h: Long) = (h xor 0x1f) * FNV_PRIME

    private fun mix(h0: Long, s: CharSequence?): Long {
        if (s == null) return end(h0 * FNV_PRIME)
        var h = h0
        for (i in 0 until s.length) h = (h xor s[i].code.toLong()) * FNV_PRIME
        return end(h)
    }

    private fun mixInt(h0: Long, v: Int): Long {
        var h = h0
        for (shift in 0 until 32 step 8) h = (h xor ((v ushr shift) and 0xff).toLong()) * FNV_PRIME
        return end(h)
    }

    private fun mixBool(h: Long, b: Boolean) = end((h xor if (b) 1L else 2L) * FNV_PRIME)
}

// ---------- VirtualScreenPort (implements com.nosih.core.screen.uistate.ScreenPort) ----------

/**
 * Unified NOSIH [ScreenPort] implementation uniting:
 * - Dedicated hidden VirtualDisplay ([NosihVirtualDisplayEngine] via [LazyVirtualDisplay])
 * - Per-display Accessibility traversal (`NosihAccessibilityService.windowsOnAllDisplays[displayId]`)
 * - `ImageReader` screenshot & `FrameGrid` visual verification
 * - `FLAG_SECURE` / black-frame protected window detection
 * - [ScreenSpillGuard] & [UserAppHandoff]
 * - [VirtualTouchInjector], [VirtualTextInput], [VirtualWheelDriver], and [SplashScan]
 * - Strict NOSIH [PrivacyGuardian] & [AgentActionPolicy] enforcement on every read and write!
 */
class VirtualScreenPort(
    private val context: Context,
    val display: LazyVirtualDisplay,
    val backend: NosihDisplayBackend,
    private val privacyGuardian: PrivacyGuardian,
    private val actionPolicy: AgentActionPolicy? = null,
    private val serviceProvider: () -> NosihAccessibilityService? = { NosihAccessibilityService.instance },
    private val pacingProvider: () -> GesturePacing = { GesturePacing.human() },
    private val isHandedOver: () -> Boolean = { false },
    override val splashMemory: SplashMemory = InMemorySplashMemory(),
) : ScreenPort {

    private val appContext: Context = context.applicationContext
    private val ids = NodeIds()
    private val touch = VirtualTouchInjector(backend, serviceProvider, pacingProvider)
    private val textInput = VirtualTextInput(appContext, backend, touch)
    override val afterTask: AfterTaskMarks = AfterTaskMarks()

    @Volatile private var targetPackage: String? = null
    @Volatile private var targetTaskId: Int = -1
    @Volatile private var frameGuardSinceNanos: Long? = null

    /** Live [AppAccessPolicy] backed directly by NOSIH's [PrivacyGuardian] rules & protected defaults. */
    override val appAccess: AppAccessPolicy = AppAccessPolicy {
        val rules = runCatching { privacyGuardian.listAppRules() }.getOrDefault(emptyList())
        val explicitlyAllowed = rules.filter { it.allowReadContext && it.allowUiControl }
            .mapTo(HashSet()) { it.packageName }
        val explicitlyBlocked = rules.filter { !it.allowReadContext || !it.allowUiControl }
            .mapTo(HashSet()) { it.packageName }
        val defaultBlocked = PrivacyGuardian.DEFAULT_BLOCKED_LEARNING_PACKAGES - explicitlyAllowed
        AppAccessState(blocked = explicitlyBlocked + defaultBlocked)
    }

    val spillGuard: ScreenSpillGuard = ScreenSpillGuard(
        context = appContext,
        backend = backend,
        display = display,
        appAccess = appAccess,
        mainWindowsProvider = { VirtualScreenReader.windowsOn(serviceProvider(), Display.DEFAULT_DISPLAY) },
        isHandedOver = isHandedOver,
        waitStable = { waitStable(it) },
    )

    val handoff: UserAppHandoff = UserAppHandoff(
        context = appContext,
        backend = backend,
        display = display,
        appAccess = appAccess,
        openAppFallback = { pkg -> openApp(pkg, cold = false) },
        waitStable = { waitStable(it) },
        onTargetChanged = { pkg, taskId ->
            targetPackage = pkg
            targetTaskId = taskId
            display.current?.setActivePackage(pkg)
        },
        currentTargetProvider = { targetPackage to targetTaskId },
    )

    private val splashScan = SplashScan(
        windows = { if (hasDisplay) displayWindows() else null },
        size = { screenWidth to screenHeight },
        clickNode = { node -> touch.clickNode(activeDisplayId, node, screenWidth, screenHeight) },
    )

    private val hasDisplay: Boolean get() = display.isCreated
    private val activeDisplayId: Int get() = display.current?.displayId ?: Display.DEFAULT_DISPLAY
    private val screenWidth: Int get() = display.width.coerceAtLeast(1)
    private val screenHeight: Int get() = display.height.coerceAtLeast(1)

    /** Verifies every application window on NOSIH's display against [PrivacyGuardian] before reading or acting. */
    override suspend fun checkAppAccess() = withContext(Dispatchers.IO) {
        if (!hasDisplay) return@withContext
        val policy = appAccess.current()
        val appWindows = displayWindows().filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        val packages = appWindows.map { it.root?.packageName?.toString() }
            .ifEmpty { listOfNotNull(foregroundTaskPackage()) }
        for (pkg in packages) {
            policy.denial(pkg)?.let { throw it }
        }
    }

    private fun enforcePackageAllowed(pkg: String?, actionName: String, isWrite: Boolean) {
        if (pkg.isNullOrBlank()) return
        // 1. PrivacyGuardian hard check
        val rule = runCatching { privacyGuardian.queryRule(pkg) }.getOrNull()
        val blockedByRule = if (rule != null) {
            if (isWrite) !rule.allowUiControl else !rule.allowReadContext
        } else {
            pkg in PrivacyGuardian.DEFAULT_BLOCKED_LEARNING_PACKAGES
        }
        if (blockedByRule) {
            throw AppAccessDenied("app_blocked", pkg)
        }
        // 2. AgentActionPolicy hard takeover check for financial/UPI/credential actions
        if (isWrite && actionPolicy != null) {
            val decision = actionPolicy.evaluate(
                AgentActionRequest(
                    actionName = actionName,
                    targetPackage = pkg,
                    description = "VirtualDisplay action $actionName on $pkg",
                ),
            )
            if (decision.kind == PolicyDecisionKind.BLOCK_USER_TAKEOVER_REQUIRED) {
                throw AppAccessDenied("app_blocked", pkg)
            }
        }
    }

    private fun displayWindows(): List<AccessibilityWindowInfo> =
        VirtualScreenReader.windowsOn(serviceProvider(), activeDisplayId)

    private fun foregroundTaskPackage(): String? {
        if (!hasDisplay) return null
        val task = runCatching { backend.topTaskId(activeDisplayId) }.getOrDefault(-1)
        if (task < 0) return targetPackage
        return runCatching { backend.packageOfTask(task) }.getOrNull()?.takeIf { it.isNotBlank() } ?: targetPackage
    }

    private fun frameServable(): Boolean =
        when (FrameFreshness.serve({ display.current?.lastFrameAt() }, frameGuardSinceNanos)) {
            FrameFreshness.Serve.Guarded -> false
            FrameFreshness.Serve.Fresh -> {
                frameGuardSinceNanos = null
                true
            }
        }

    // ---------- Observation & Diagnostics ----------

    override suspend fun snapshot(): ScreenSnapshot = capture(register = true)

    override suspend fun peek(): ScreenSnapshot = capture(register = false)

    private suspend fun capture(register: Boolean): ScreenSnapshot = withContext(Dispatchers.IO) {
        if (!hasDisplay) {
            return@withContext ScreenSnapshot(
                snapshotId = nextPhoneSnapshotId(),
                packageName = null,
                elements = emptyList(),
                width = screenWidth,
                height = screenHeight,
                hasWindow = false,
            )
        }
        checkAppAccess()
        val late = if (register) spillGuard.lateSpill() else null
        val windows = displayWindows()
        val read = VirtualScreenReader.read(windows, screenWidth, screenHeight, redactSensitive = true)
        val afterHash = VirtualScreenReader.hash(displayWindows())
        val foreground = if (read.topPackage == null) foregroundTaskPackage() else null
        val activePkg = read.topPackage ?: foreground
        enforcePackageAllowed(activePkg, "observe", isWrite = false)
        display.current?.setActivePackage(activePkg)

        val snap = NodeSnapshot(nextPhoneSnapshotId(), read.entries)
        if (register) ids.put(snap)

        val black = frameServable() && display.current?.isFrameBlack() == true
        val secureDetected = black && (read.passwordField || !read.hasAppWindow && read.anyAppWindow)
        ScreenSnapshot(
            snapshotId = snap.id,
            packageName = read.topPackage,
            elements = read.entries.map { it.element },
            width = screenWidth,
            height = screenHeight,
            changedDuringRead = afterHash != read.hash,
            protected = secureDetected,
            hasWindow = read.anyAppWindow,
            unreadableApp = foreground,
            windows = read.windows,
            opened = late?.opened ?: spillGuard.userPick.value?.let {
                OpenedElsewhere(it.packageName, it.app, pulledBack = false, picker = true)
            },
            captureError = if ((read.anyAppWindow || foreground != null) && black && !secureDetected) {
                ScreenDiagnosis.DISPLAY_CAPTURE_UNAVAILABLE
            } else {
                null
            },
        )
    }

    override suspend fun screenshotPng(): ByteArray? = withContext(Dispatchers.IO) {
        if (!hasDisplay) return@withContext null
        checkAppAccess()
        if (!frameServable() || display.current?.isFrameBlack() == true) return@withContext null
        display.current?.latestFramePng()
    }

    override suspend fun frameGrid(): FrameGrid? = withContext(Dispatchers.IO) {
        if (!hasDisplay || !frameServable()) return@withContext null
        display.current?.sampleFrameGrid()
    }

    override suspend fun checkScreen(): ScreenCheck = withContext(Dispatchers.IO) {
        if (!hasDisplay) {
            return@withContext ScreenDiagnosis.classify(
                ScreenFacts(
                    currentApp = null,
                    hasWindow = false,
                    readableElements = 0,
                    changing = false,
                    blackFrames = emptyList(),
                    texts = emptyList(),
                    passwordField = false,
                ),
            )
        }
        checkAppAccess()
        val quiet = waitStable(CHECK_CAP_MS)
        val black = mutableListOf<Boolean>()
        display.current?.isFrameBlack()?.let(black::add)
        if (quiet) {
            delay(SECOND_LOOK_QUIET_MS)
            display.current?.isFrameBlack()?.let(black::add)
        }
        val read = VirtualScreenReader.read(displayWindows(), screenWidth, screenHeight, redactSensitive = true)
        ScreenDiagnosis.classify(
            ScreenFacts(
                currentApp = read.topPackage,
                hasWindow = read.hasAppWindow,
                anyWindow = read.anyAppWindow,
                readableElements = read.entries.count { it.element.meaningful },
                changing = !quiet,
                blackFrames = black,
                texts = read.texts,
                passwordField = read.passwordField,
                foregroundApp = if (read.topPackage == null) foregroundTaskPackage() else null,
            ),
        )
    }

    override suspend fun isProtected(): Boolean = withContext(Dispatchers.IO) {
        if (!hasDisplay) return@withContext false
        val read = VirtualScreenReader.read(displayWindows(), screenWidth, screenHeight, redactSensitive = true)
        if (read.passwordField) return@withContext true
        val black = display.current?.isFrameBlack() == true
        black && read.anyAppWindow && !read.hasAppWindow
    }

    // ---------- Touch, Gesture, Scroll & Key Actions ----------

    override suspend fun tapRef(ref: String, snapshotId: String): ActionResult = withContext(Dispatchers.IO) {
        if (!hasDisplay) return@withContext NO_APP_OPEN
        checkWriteAllowed("tap")
        val (node, relocatedTo) = resolveRef(ref, snapshotId) ?: return@withContext ActionResult.Failed("ref_expired")
        val target = ancestorOrSelf(node) { isClickableTarget(it) }
        val rect = Rect().also(node::getBoundsInScreen)
        val spot = rect.centerX() to rect.centerY()
        val touchFallback: suspend () -> Boolean = {
            touch.touch(activeDisplayId, pacingProvider().within(rect.left, rect.top, rect.right, rect.bottom), screenWidth, screenHeight)
        }
        if (target == null) {
            return@withContext verifiedAction(relocatedTo = relocatedTo, spot = spot) { touchFallback() }
        }
        val outward = ClickFallback.mayBeOutward(VirtualScreenReader.labelOf(node), node.viewIdResourceName) ||
            ClickFallback.mayBeOutward(VirtualScreenReader.labelOf(target), target.viewIdResourceName)
        verifiedAction(
            relocatedTo = relocatedTo,
            fallback = if (outward) null else touchFallback,
            spot = spot,
        ) {
            target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }
    }

    override suspend fun tapXY(x: Int, y: Int): ActionResult = withContext(Dispatchers.IO) {
        if (!hasDisplay) return@withContext NO_APP_OPEN
        checkWriteAllowed("tap")
        verifiedAction(
            fallback = { touch.clickNodeAt(displayWindows(), x, y, screenWidth, screenHeight) },
            spot = x to y,
        ) {
            touch.tapAt(activeDisplayId, x, y, screenWidth, screenHeight)
        }
    }

    override suspend fun doubleTapRef(ref: String, snapshotId: String): ActionResult = withContext(Dispatchers.IO) {
        if (!hasDisplay) return@withContext NO_APP_OPEN
        checkWriteAllowed("double_tap")
        val (node, relocatedTo) = resolveRef(ref, snapshotId) ?: return@withContext ActionResult.Failed("ref_expired")
        val rect = Rect().also(node::getBoundsInScreen)
        val pt = pacingProvider().within(rect.left, rect.top, rect.right, rect.bottom)
        verifiedAction(relocatedTo = relocatedTo, spot = pt) {
            touch.doubleTapAt(activeDisplayId, pt.first, pt.second)
        }
    }

    override suspend fun doubleTapXY(x: Int, y: Int): ActionResult = withContext(Dispatchers.IO) {
        if (!hasDisplay) return@withContext NO_APP_OPEN
        checkWriteAllowed("double_tap")
        verifiedAction(spot = x to y) {
            touch.doubleTapAt(activeDisplayId, x, y)
        }
    }

    override suspend fun longPressRef(ref: String, snapshotId: String, holdMs: Long): ActionResult = withContext(Dispatchers.IO) {
        if (!hasDisplay) return@withContext NO_APP_OPEN
        checkWriteAllowed("long_press")
        val (node, relocatedTo) = resolveRef(ref, snapshotId) ?: return@withContext ActionResult.Failed("ref_expired")
        val rect = Rect().also(node::getBoundsInScreen)
        val pt = pacingProvider().within(rect.left, rect.top, rect.right, rect.bottom)
        val target = ancestorOrSelf(node) { isLongClickableTarget(it) }
        if (target == null) {
            return@withContext verifiedAction(relocatedTo = relocatedTo, spot = pt) {
                touch.holdAt(activeDisplayId, pt.first, pt.second, holdMs, screenWidth, screenHeight)
            }
        }
        verifiedAction(
            relocatedTo = relocatedTo,
            fallback = { touch.holdAt(activeDisplayId, pt.first, pt.second, holdMs, screenWidth, screenHeight) },
            spot = pt,
        ) {
            target.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)
        }
    }

    override suspend fun longPressXY(x: Int, y: Int, holdMs: Long): ActionResult = withContext(Dispatchers.IO) {
        if (!hasDisplay) return@withContext NO_APP_OPEN
        checkWriteAllowed("long_press")
        verifiedAction(spot = x to y) {
            touch.holdAt(activeDisplayId, x, y, holdMs, screenWidth, screenHeight)
        }
    }

    override suspend fun typeText(ref: String?, snapshotId: String?, text: String): ActionResult = withContext(Dispatchers.IO) {
        if (!hasDisplay) return@withContext NO_APP_OPEN
        checkWriteAllowed("type_text")
        val resolved = if (ref != null && snapshotId != null) {
            val pair = resolveRef(ref, snapshotId) ?: return@withContext ActionResult.Failed("ref_expired")
            val editable = ancestorOrSelf(pair.first) { VirtualScreenReader.canSetText(it) }
                ?: return@withContext ActionResult.Failed("not_editable")
            editable to pair.second
        } else {
            val focused = textInput.findFocusedEditable(displayWindows())
                ?: return@withContext ActionResult.Failed("no_focused_input")
            focused to null
        }
        textInput.typeIntoNode(
            displayId = activeDisplayId,
            node = resolved.first,
            text = text,
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            windowsProvider = ::displayWindows,
            settle = { waitStable(READBACK_CAP_MS) },
            relocatedTo = resolved.second,
        )
    }

    override suspend fun clearText(ref: String?, snapshotId: String?): ActionResult = withContext(Dispatchers.IO) {
        if (!hasDisplay) return@withContext NO_APP_OPEN
        checkWriteAllowed("clear_text")
        val resolved = if (ref != null && snapshotId != null) {
            val pair = resolveRef(ref, snapshotId) ?: return@withContext ActionResult.Failed("ref_expired")
            val editable = ancestorOrSelf(pair.first) { VirtualScreenReader.canSetText(it) }
                ?: return@withContext ActionResult.Failed("not_editable")
            editable to pair.second
        } else {
            val focused = textInput.findFocusedEditable(displayWindows())
                ?: return@withContext ActionResult.Failed("no_focused_input")
            focused to null
        }
        textInput.clearNode(
            displayId = activeDisplayId,
            node = resolved.first,
            settle = { waitStable(READBACK_CAP_MS) },
            relocatedTo = resolved.second,
        )
    }

    override suspend fun typeAt(x: Int, y: Int, text: String): ActionResult = withContext(Dispatchers.IO) {
        if (!hasDisplay) return@withContext NO_APP_OPEN
        checkWriteAllowed("type_at")
        val tapped = tapXY(x, y)
        if (tapped !is ActionResult.Ok) return@withContext tapped
        if (tapped.opened != null) return@withContext tapped
        typeText(null, null, text)
    }

    override suspend fun clearAt(x: Int, y: Int): ActionResult = withContext(Dispatchers.IO) {
        if (!hasDisplay) return@withContext NO_APP_OPEN
        checkWriteAllowed("clear_at")
        val tapped = tapXY(x, y)
        if (tapped !is ActionResult.Ok) return@withContext tapped
        clearText(null, null)
    }

    override suspend fun scroll(ref: String?, snapshotId: String?, down: Boolean): ActionResult = withContext(Dispatchers.IO) {
        if (!hasDisplay) return@withContext NO_APP_OPEN
        checkWriteAllowed("scroll")
        var relocatedTo: String? = null
        val start = if (ref != null && snapshotId != null) {
            val resolved = resolveRef(ref, snapshotId) ?: return@withContext ActionResult.Failed("ref_expired")
            relocatedTo = resolved.second
            resolved.first
        } else {
            VirtualScreenReader.read(displayWindows(), screenWidth, screenHeight)
                .entries.firstOrNull { it.element.scrollable }?.node
        }
        val scrollable = start?.let { ancestorOrSelf(it) { n -> n.isScrollable } }
        if (scrollable == null) {
            val cx = screenWidth / 2
            val (fromY, toY) = if (down) screenHeight * 3 / 4 to screenHeight / 4 else screenHeight / 4 to screenHeight * 3 / 4
            val swiped = swipe(cx, fromY, cx, toY, DEFAULT_SWIPE_MS)
            return@withContext if (swiped is ActionResult.Ok && relocatedTo != null) {
                swiped.copy(relocated = true, relocatedTo = relocatedTo)
            } else {
                swiped
            }
        }
        val action = if (down) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        verifiedAction(relocatedTo = relocatedTo) { scrollable.performAction(action) }
    }

    override suspend fun swipe(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Long): ActionResult = withContext(Dispatchers.IO) {
        if (!hasDisplay) return@withContext NO_APP_OPEN
        checkWriteAllowed("swipe")
        verifiedAction {
            touch.drag(activeDisplayId, listOf(x1 to y1, x2 to y2), durationMs, bow = true, screenWidth, screenHeight)
        }
    }

    override suspend fun idleScroll(fraction: Double): Boolean = withContext(Dispatchers.IO) {
        if (!hasDisplay) return@withContext false
        val windows = displayWindows()
        if (textInput.imeBounds(windows) != null || textInput.findFocusedEditable(windows) != null) {
            return@withContext false
        }
        if (VirtualScreenReader.contentWindows(windows).count { it.type == AccessibilityWindowInfo.TYPE_APPLICATION } > 1) {
            return@withContext false
        }
        val area = VirtualScreenReader.read(windows, screenWidth, screenHeight).entries
            .filter { it.element.scrollable }
            .map { e -> Rect().also { e.node.getBoundsInScreen(it) } }
            .maxByOrNull { it.width().toLong() * it.height() } ?: return@withContext false
        if (area.width().toLong() * area.height() < screenWidth.toLong() * screenHeight * IDLE_MIN_AREA) {
            return@withContext false
        }
        val dist = (screenHeight * kotlin.math.abs(fraction)).toInt().coerceAtMost(area.height() / 2)
        if (dist < IDLE_MIN_PX) return@withContext false
        val cx = area.centerX()
        val mid = area.centerY()
        val (fromY, toY) = if (fraction > 0) mid + dist / 2 to mid - dist / 2 else mid - dist / 2 to mid + dist / 2
        touch.drag(activeDisplayId, listOf(cx to fromY, cx to toY), IDLE_SCROLL_MS, bow = true, screenWidth, screenHeight)
    }

    override suspend fun gesture(paths: List<List<Pair<Int, Int>>>, durationMs: Long): ActionResult = withContext(Dispatchers.IO) {
        if (!hasDisplay) return@withContext NO_APP_OPEN
        checkWriteAllowed("gesture")
        if (paths.isEmpty() || paths.size > 2 || paths.any { it.size < 2 || it.size > 32 }) {
            return@withContext ActionResult.Failed("invalid_gesture")
        }
        verifiedAction {
            touch.multiPathGesture(activeDisplayId, paths, durationMs, screenWidth, screenHeight)
        }
    }

    override suspend fun back(): ActionResult = withContext(Dispatchers.IO) {
        if (!hasDisplay) return@withContext NO_APP_OPEN
        checkWriteAllowed("back")
        verifiedAction(fallback = { tapBackControl() }) {
            touch.injectKey(activeDisplayId, KeyEvent.KEYCODE_BACK)
        }
    }

    private suspend fun tapBackControl(): Boolean {
        val snap = peek()
        val c = BackAffordance.find(snap.elements, screenWidth, screenHeight) ?: return false
        return touch.tapAt(activeDisplayId, c.centerX, c.centerY, screenWidth, screenHeight)
    }

    override suspend fun pressKey(keyCode: Int): ActionResult = withContext(Dispatchers.IO) {
        if (!hasDisplay) return@withContext NO_APP_OPEN
        checkWriteAllowed("press_key")
        verifiedAction { touch.injectKey(activeDisplayId, keyCode) }
    }

    override suspend fun setWheel(ref: String, snapshotId: String, value: String): WheelOutcome = withContext(Dispatchers.IO) {
        if (!hasDisplay) return@withContext WheelOutcome(false, null, null, 0, "none", error = "no_app_open")
        checkWriteAllowed("set_wheel")
        val (node, _) = resolveRef(ref, snapshotId)
            ?: return@withContext WheelOutcome(false, null, null, 0, "none", error = "ref_expired")
        val driver = VirtualWheelDriver(
            width = screenWidth,
            height = screenHeight,
            quiet = { _, capMs -> waitStable(capMs) },
            drag = { pts, slow ->
                val dur = if (slow) WHEEL_SLOW_DRAG_MS else WHEEL_FAST_DRAG_MS
                touch.drag(activeDisplayId, pts, dur, bow = false, screenWidth, screenHeight)
            },
            imeShown = { textInput.imeBounds(displayWindows()) != null },
            dismissIme = { touch.injectKey(activeDisplayId, KeyEvent.KEYCODE_BACK) },
        )
        driver.set(node, value)
    }

    // ---------- App Launch, Share, System Actions & Handoff ----------

    override suspend fun openApp(packageName: String, cold: Boolean): ActionResult = withContext(Dispatchers.IO) {
        enforcePackageAllowed(packageName, "open_app", isWrite = true)
        if (backend.visibleOnMainScreen(packageName)) {
            return@withContext ActionResult.Failed(
                "app_in_use_by_user",
                "The user is actively using $packageName on the main screen; do not interrupt them.",
            )
        }
        val engine = display.get()
        val startedNanos = SystemClock.elapsedRealtimeNanos()
        frameGuardSinceNanos = startedNanos
        val status = backend.startApp(engine.displayId, packageName, cold)
        when (status) {
            DisplayLaunchStatus.OK, DisplayLaunchStatus.RESTARTED_WARM -> {
                targetPackage = packageName
                engine.setActivePackage(packageName)
                ids.clear()
                FrameFreshness.awaitNewFrame(
                    nowMs = SystemClock::uptimeMillis,
                    sleep = ::delay,
                    frameAtNanos = { engine.lastFrameAt() },
                    sinceNanos = startedNanos,
                )
                frameGuardSinceNanos = null
                waitStable(SETTLE_CAP_MS)
                targetTaskId = backend.topTaskId(engine.displayId)
                ActionResult.Ok(
                    changed = true,
                    hint = if (engine.isForegroundFallback) {
                        "Running on foreground display (OEM policy restricted hidden VirtualDisplay launch)."
                    } else {
                        null
                    },
                )
            }
            DisplayLaunchStatus.IN_USE_BY_USER -> ActionResult.Failed("app_in_use_by_user")
            DisplayLaunchStatus.NO_LAUNCHER -> ActionResult.Failed("app_not_launchable")
            DisplayLaunchStatus.POLICY_DENIED -> throw AppAccessDenied("app_blocked", packageName)
            else -> ActionResult.Failed("launch_failed")
        }
    }

    override suspend fun openAppCopy(packageName: String, userId: Int, cold: Boolean): ActionResult = withContext(Dispatchers.IO) {
        enforcePackageAllowed(packageName, "open_app_copy", isWrite = true)
        val engine = display.get()
        val status = backend.startAppInUser(engine.displayId, packageName, userId, cold)
        when (status) {
            DisplayLaunchStatus.OK, DisplayLaunchStatus.RESTARTED_WARM -> {
                targetPackage = packageName
                engine.setActivePackage(packageName)
                ids.clear()
                waitStable(SETTLE_CAP_MS)
                ActionResult.Ok(changed = true, requestedUser = userId)
            }
            DisplayLaunchStatus.COPY_NOT_FOUND -> ActionResult.Failed("copy_not_found")
            DisplayLaunchStatus.IN_USE_BY_USER -> ActionResult.Failed("app_in_use_by_user")
            else -> ActionResult.Failed("launch_failed")
        }
    }

    override suspend fun openLink(action: String?, uri: String?, packageName: String?): ActionResult = withContext(Dispatchers.IO) {
        if (!packageName.isNullOrBlank()) enforcePackageAllowed(packageName, "open_link", isWrite = true)
        val engine = display.get()
        val status = backend.startView(engine.displayId, action, uri, packageName)
        when (status) {
            DisplayLaunchStatus.OK -> {
                ids.clear()
                waitStable(SETTLE_CAP_MS)
                ActionResult.Ok(changed = true)
            }
            DisplayLaunchStatus.NOT_RESOLVED -> ActionResult.Failed("link_unresolved")
            DisplayLaunchStatus.INVALID_LINK -> ActionResult.Failed("invalid_link")
            DisplayLaunchStatus.IN_USE_BY_USER -> ActionResult.Failed("app_in_use_by_user")
            else -> ActionResult.Failed("launch_failed")
        }
    }

    override suspend fun shareText(packageName: String, text: String): ActionResult = withContext(Dispatchers.IO) {
        enforcePackageAllowed(packageName, "share_text", isWrite = true)
        val engine = display.get()
        val status = backend.startShareText(engine.displayId, packageName, text)
        when (status) {
            DisplayLaunchStatus.OK -> {
                targetPackage = packageName
                engine.setActivePackage(packageName)
                ids.clear()
                waitStable(SETTLE_CAP_MS)
                ActionResult.Ok(changed = true)
            }
            DisplayLaunchStatus.NOT_RESOLVED -> ActionResult.Failed("cannot_share")
            DisplayLaunchStatus.IN_USE_BY_USER -> ActionResult.Failed("app_in_use_by_user")
            else -> ActionResult.Failed("launch_failed")
        }
    }

    override suspend fun systemAction(action: SystemAction): SystemActionResult = withContext(Dispatchers.IO) {
        val intent = when (action) {
            is SystemAction.SetAlarm -> Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, action.hour)
                putExtra(AlarmClock.EXTRA_MINUTES, action.minute)
                action.label?.let { putExtra(AlarmClock.EXTRA_MESSAGE, it) }
                if (action.days.isNotEmpty()) putExtra(AlarmClock.EXTRA_DAYS, ArrayList(action.days))
                action.vibrate?.let { putExtra(AlarmClock.EXTRA_VIBRATE, it) }
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            }
            is SystemAction.SetTimer -> Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, action.seconds)
                action.label?.let { putExtra(AlarmClock.EXTRA_MESSAGE, it) }
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            }
            SystemAction.ShowAlarms -> Intent(AlarmClock.ACTION_SHOW_ALARMS)
            is SystemAction.AddCalendarEvent -> Intent(Intent.ACTION_INSERT).apply {
                data = CalendarContract.Events.CONTENT_URI
                putExtra(CalendarContract.Events.TITLE, action.title)
                putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, action.beginMs)
                action.endMs?.let { putExtra(CalendarContract.EXTRA_EVENT_END_TIME, it) }
                putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, action.allDay)
                action.location?.let { putExtra(CalendarContract.Events.EVENT_LOCATION, it) }
                action.description?.let { putExtra(CalendarContract.Events.DESCRIPTION, it) }
            }
        }
        val engine = display.get()
        val resolvedPkg = appContext.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName
        if (resolvedPkg != null) enforcePackageAllowed(resolvedPkg, "system_action", isWrite = true)
        val status = backend.startSystemIntent(engine.displayId, intent)
        val result = when (status) {
            DisplayLaunchStatus.OK -> ActionResult.Ok(changed = !action.silent)
            DisplayLaunchStatus.NOT_RESOLVED -> ActionResult.Failed(SystemActionResult.NOT_SUPPORTED)
            DisplayLaunchStatus.IN_USE_BY_USER -> ActionResult.Failed("app_in_use_by_user")
            else -> ActionResult.Failed("launch_failed")
        }
        SystemActionResult(result = result, handledBy = resolvedPkg, showing = !action.silent && status == DisplayLaunchStatus.OK)
    }

    override suspend fun takeUserApp(): ActionResult = handoff.adopt()

    override suspend fun presentToUser(): ActionResult = handoff.present()

    // ---------- Events, Waiting & Splash Skip ----------

    override suspend fun waitStable(timeoutMs: Long): Boolean = withContext(Dispatchers.IO) {
        if (!hasDisplay) return@withContext true
        val start = SystemClock.uptimeMillis()
        val deadline = start + timeoutMs.coerceAtLeast(0L)
        var lastEventAt = start
        val collector = launch(start = CoroutineStart.UNDISPATCHED) {
            VirtualDisplayEventBus.eventsFor(activeDisplayId).collect {
                if ((it.eventType and IGNORED_EVENTS) == 0) {
                    lastEventAt = SystemClock.uptimeMillis()
                }
            }
        }
        try {
            while (true) {
                val now = SystemClock.uptimeMillis()
                val quietFor = now - lastEventAt
                if (quietFor >= QUIET_MS) return@withContext true
                if (now >= deadline) return@withContext false
                delay(minOf(POLL_MS, (QUIET_MS - quietFor).coerceAtLeast(10L), (deadline - now).coerceAtLeast(10L)))
            }
            @Suppress("UNREACHABLE_CODE") false
        } finally {
            collector.cancel()
        }
    }

    override suspend fun awaitChange(timeoutMs: Long): Boolean = withContext(Dispatchers.IO) {
        if (!hasDisplay) {
            delay(timeoutMs.coerceAtLeast(0L))
            return@withContext false
        }
        withTimeoutOrNull(timeoutMs.coerceAtLeast(0L)) {
            VirtualDisplayEventBus.eventsFor(activeDisplayId).first { (it.eventType and IGNORED_EVENTS) == 0 }
        } != null
    }

    override suspend fun waitFor(condition: String, value: String?, timeoutMs: Long): Boolean = withContext(Dispatchers.IO) {
        if (!hasDisplay) return@withContext false
        if (condition == "stable") return@withContext waitStable(timeoutMs)
        if (condition !in setOf("appear", "disappear", "activity") || value.isNullOrBlank()) return@withContext false
        coroutineScope {
            val changed = Channel<Boolean>(Channel.CONFLATED)
            val job = launch(start = CoroutineStart.UNDISPATCHED) {
                VirtualDisplayEventBus.eventsFor(activeDisplayId).collect { event ->
                    if (condition == "activity" &&
                        event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
                        event.className?.contains(value, ignoreCase = true) == true
                    ) {
                        changed.trySend(true)
                    } else if (condition != "activity") {
                        changed.trySend(false)
                    }
                }
            }
            try {
                fun matched(): Boolean = when (condition) {
                    "activity" -> backend.topActivity(activeDisplayId)?.contains(value, ignoreCase = true) == true
                    else -> {
                        val read = VirtualScreenReader.read(displayWindows(), screenWidth, screenHeight)
                        val exists = read.windows.any { w ->
                            w.title?.contains(value, ignoreCase = true) == true || w.nodes.any { containsText(it, value) }
                        } || read.texts.any { it.contains(value, ignoreCase = true) }
                        exists == (condition == "appear")
                    }
                }
                if (matched()) return@coroutineScope true
                withTimeoutOrNull(timeoutMs.coerceAtLeast(0L)) {
                    while (true) {
                        val activityEvent = changed.receive()
                        if (condition == "activity") {
                            if (activityEvent) return@withTimeoutOrNull true
                        } else if (matched()) {
                            return@withTimeoutOrNull true
                        }
                    }
                    @Suppress("UNREACHABLE_CODE") false
                } ?: false
            } finally {
                job.cancel()
                changed.close()
            }
        }
    }

    override suspend fun nextEvent(kind: String, packageName: String?, timeoutMs: Long): ScreenEvent? = withContext(Dispatchers.IO) {
        if (kind == "notification") {
            return@withContext withTimeoutOrNull(timeoutMs.coerceAtLeast(0L)) {
                VirtualDisplayEventBus.notifications().first { packageName == null || it.packageName == packageName }
            }
        }
        if (!hasDisplay) return@withContext null
        withTimeoutOrNull(timeoutMs.coerceAtLeast(0L)) {
            val event = VirtualDisplayEventBus.eventsFor(activeDisplayId).first { e ->
                (packageName == null || e.packageName == packageName) && matchesEventKind(kind, e.eventType)
            }
            ScreenEvent(AccessibilityEvent.eventTypeToString(event.eventType), event.packageName, event.text)
        }
    }

    override suspend fun watchEvents(
        kind: String,
        packageName: String?,
        durationMs: Long,
        maxEvents: Int,
    ): List<ScreenEvent> = withContext(Dispatchers.IO) {
        if (kind != "notification" && !hasDisplay) return@withContext emptyList()
        val collected = mutableListOf<ScreenEvent>()
        val stream = if (kind == "notification") {
            VirtualDisplayEventBus.notifications().filter { packageName == null || it.packageName == packageName }
        } else {
            VirtualDisplayEventBus.eventsFor(activeDisplayId)
                .filter { e -> (packageName == null || e.packageName == packageName) && matchesEventKind(kind, e.eventType) }
                .map { e ->
                    ScreenEvent(
                        AccessibilityEvent.eventTypeToString(e.eventType),
                        e.packageName,
                        e.text.ifBlank { e.className.orEmpty() },
                    )
                }
        }
        withTimeoutOrNull(durationMs.coerceAtLeast(0L)) {
            stream.take(maxEvents.coerceAtLeast(1)).collect { collected += it }
        }
        collected
    }

    override suspend fun systemCommand(command: String): SystemCommandResult? = withContext(Dispatchers.IO) {
        if (!hasDisplay || !backend.capabilities.supportsShellCommands) return@withContext null
        backend.runSystemCommand(activeDisplayId, command)
    }

    override suspend fun listApps(): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        val pm = appContext.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        runCatching {
            pm.queryIntentActivities(launcher, 0)
                .mapNotNull { ri ->
                    val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
                    val label = ri.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
                    pkg to label
                }
                .distinctBy { it.first }
                .sortedBy { it.second.lowercase() }
        }.getOrDefault(emptyList())
    }

    override suspend fun skipScan(thorough: Boolean, ids: List<String>): SkipScan? =
        splashScan.scan(thorough, ids)

    override suspend fun pageContent(cap: Int): Int? = splashScan.content(cap)

    override suspend fun clickSkip(key: Int): Boolean = splashScan.click(key)

    override suspend fun tapSkip(x: Int, y: Int): Boolean =
        hasDisplay && touch.tapAt(activeDisplayId, x, y, screenWidth, screenHeight)

    override fun uiChanges(): Flow<Unit> =
        VirtualDisplayEventBus.eventsFor(activeDisplayId)
            .filter { (it.eventType and IGNORED_EVENTS) == 0 }
            .map { Unit }

    // ---------- Internal helpers ----------

    private suspend fun checkWriteAllowed(actionName: String) {
        checkAppAccess()
        val pkg = VirtualScreenReader.topPackage(displayWindows()) ?: foregroundTaskPackage()
        enforcePackageAllowed(pkg, actionName, isWrite = true)
    }

    private fun resolveRef(ref: String, snapshotId: String): Pair<AccessibilityNodeInfo, String?>? {
        return when (val found = ids.lookup(ref, snapshotId)) {
            is NodeIds.Lookup.Current -> {
                if (found.entry.node.refresh() && found.entry.node.isVisibleToUser) {
                    found.entry.node to null
                } else {
                    relocateFrom(found.entry, found.snapshot)
                }
            }
            is NodeIds.Lookup.Old -> relocateFrom(found.entry, found.snapshot)
            NodeIds.Lookup.Unknown -> null
        }
    }

    private fun relocateFrom(entry: NodeEntry, oldSnap: NodeSnapshot): Pair<AccessibilityNodeInfo, String?>? {
        val fresh = VirtualScreenReader.read(displayWindows(), screenWidth, screenHeight)
        val result = relocate(
            previous = entry.locator,
            before = oldSnap.locators,
            after = fresh.entries.map { it.locator },
            shortSide = minOf(screenWidth, screenHeight),
        )
        val idx = (result as? Relocation.Found)?.index ?: return null
        val match = fresh.entries.getOrNull(idx) ?: return null
        return match.node to match.element.name.ifBlank { null }
    }

    private suspend fun verifiedAction(
        relocatedTo: String? = null,
        fallback: (suspend () -> Boolean)? = null,
        spot: Pair<Int, Int>? = null,
        perform: suspend () -> Boolean,
    ): ActionResult = coroutineScope {
        val beforeHash = VirtualScreenReader.hash(displayWindows())
        val beforeFrame = display.current?.frameSignature()
        val beforeSpot = spot?.let { (sx, sy) -> display.current?.spotSample(sx, sy) }
        val watch = spillGuard.armWatch()
        var lastEventAt = SystemClock.uptimeMillis()

        val collector = launch(start = CoroutineStart.UNDISPATCHED) {
            VirtualDisplayEventBus.eventsFor(activeDisplayId).collect {
                if ((it.eventType and IGNORED_EVENTS) == 0) {
                    lastEventAt = SystemClock.uptimeMillis()
                }
            }
        }
        try {
            val sent = perform()
            if (!sent) {
                val fallbackSent = fallback?.invoke() ?: false
                if (!fallbackSent) return@coroutineScope ActionResult.Failed("action_failed")
            }
            var changed = ChangeWait.awaitStableChange(
                now = SystemClock::uptimeMillis,
                sleep = ::delay,
                frame = { display.current?.frameSignature() },
                quietForMs = { SystemClock.uptimeMillis() - lastEventAt },
                treeChanged = { VirtualScreenReader.hash(displayWindows()) != beforeHash },
                beforeFrame = beforeFrame,
                fallback = fallback,
            )
            if (!changed && spot != null && beforeSpot != null) {
                val afterSpot1 = display.current?.spotSample(spot.first, spot.second)
                delay(SPOT_RECHECK_MS)
                val afterSpot2 = display.current?.spotSample(spot.first, spot.second)
                if (FrameMath.spotSettled(beforeSpot, afterSpot1, afterSpot2)) {
                    changed = true
                }
            }
            val spill = spillGuard.takeSpill(watch)
            val afterPkg = VirtualScreenReader.topPackage(displayWindows())
            val switched = if (targetPackage != null && afterPkg != null && afterPkg != targetPackage) afterPkg else null
            ActionResult.Ok(
                changed = changed || spill != null,
                appSwitched = switched,
                relocated = relocatedTo != null,
                relocatedTo = relocatedTo,
                chooser = spill?.chooser,
                opened = spill?.opened,
                hint = spill?.opened?.let { spillGuard.hintForSpill(it) },
            )
        } finally {
            collector.cancel()
        }
    }

    private fun containsText(node: UiTreeNode, text: String): Boolean =
        (!node.secret && (node.text?.contains(text, ignoreCase = true) == true ||
            node.description?.contains(text, ignoreCase = true) == true)) ||
            node.children.any { containsText(it, text) }

    private fun matchesEventKind(kind: String, eventType: Int): Boolean = when (kind) {
        "window" -> eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED
        "content" -> eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
            eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED
        else -> true
    }

    fun release() {
        spillGuard.close()
        display.release()
    }

    companion object {
        private val NO_APP_OPEN = ActionResult.Failed(
            "no_app_open",
            "No app is open on NOSIH's hidden display yet. Launch an app first.",
        )
        private const val QUIET_MS = 400L
        private const val POLL_MS = 100L
        private const val CHECK_CAP_MS = 2_000L
        private const val SECOND_LOOK_QUIET_MS = 350L
        private const val READBACK_CAP_MS = 900L
        private const val SETTLE_CAP_MS = 1_500L
        private const val SPOT_RECHECK_MS = 140L
        private const val IDLE_MIN_AREA = 0.25
        private const val IDLE_MIN_PX = 60
        private const val IDLE_SCROLL_MS = 650L
        private const val WHEEL_SLOW_DRAG_MS = 620L
        private const val WHEEL_FAST_DRAG_MS = 220L
        private const val IGNORED_EVENTS =
            AccessibilityEvent.TYPE_VIEW_HOVER_ENTER or
                AccessibilityEvent.TYPE_VIEW_HOVER_EXIT or
                AccessibilityEvent.TYPE_ANNOUNCEMENT
    }
}
