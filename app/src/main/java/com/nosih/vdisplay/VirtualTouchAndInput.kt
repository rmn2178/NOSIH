/**
 * Accessibility node traversal utilities and snapshot history buffer supporting touch dispatch and stale element relocation on virtual displays.
 */
package com.nosih.vdisplay

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import android.util.Log
import android.view.Display
import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.nosih.core.cap.phone.GesturePacing
import com.nosih.core.cap.phone.PHONE_SNAPSHOT_PREFIX
import com.nosih.core.cap.phone.TypingPacing
import com.nosih.core.cap.phone.WheelDrags
import com.nosih.core.cap.phone.WheelMath
import com.nosih.core.cap.phone.WheelSteps
import com.nosih.core.safety.gate.IrreversibleDetector
import com.nosih.core.screen.uistate.ActionResult
import com.nosih.core.screen.uistate.ElementLocator
import com.nosih.core.screen.uistate.Hant
import com.nosih.core.screen.uistate.SkipNode
import com.nosih.core.screen.uistate.SkipScan
import com.nosih.core.screen.uistate.SplashMemory
import com.nosih.core.screen.uistate.TextField
import com.nosih.core.screen.uistate.UiElement
import com.nosih.core.screen.uistate.VisibleTextLine
import com.nosih.core.screen.uistate.WheelOutcome
import com.nosih.core.screen.uistate.normalize
import com.nosih.core.screen.uistate.typeAndVerify
import com.nosih.service.NosihAccessibilityService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

// ---------- Accessibility node traversal helpers ----------

internal fun AccessibilityNodeInfo.ancestors(max: Int): Sequence<AccessibilityNodeInfo> =
    generateSequence(parent) { it.parent }.take(max)

internal fun AccessibilityNodeInfo.selfAndAncestors(maxUp: Int): Sequence<AccessibilityNodeInfo> =
    generateSequence(this) { it.parent }.take(maxUp + 1)

internal fun AccessibilityNodeInfo.breadthFirst(max: Int): Sequence<AccessibilityNodeInfo> = sequence {
    val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(this@breadthFirst) }
    var visited = 0
    while (queue.isNotEmpty() && visited++ < max) {
        val n = queue.removeFirst()
        yield(n)
        for (i in 0 until n.childCount) n.getChild(i)?.let(queue::add)
    }
}

internal fun ancestorOrSelf(
    node: AccessibilityNodeInfo,
    maxUp: Int = 8,
    predicate: (AccessibilityNodeInfo) -> Boolean,
): AccessibilityNodeInfo? = node.selfAndAncestors(maxUp).firstOrNull(predicate)

internal fun isClickableTarget(node: AccessibilityNodeInfo): Boolean =
    node.isEnabled && (node.isClickable || node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_CLICK })

internal fun isLongClickableTarget(node: AccessibilityNodeInfo): Boolean =
    node.isEnabled && (node.isLongClickable || node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_LONG_CLICK })

// ---------- System callback timeout guard ----------

internal const val SYSTEM_CALLBACK_GRACE_MS = 5_000L

internal suspend fun <T> awaitSystemCallback(
    timeoutMs: Long,
    start: (complete: (T) -> Boolean) -> Unit,
): T? = withTimeoutOrNull(timeoutMs) {
    suspendCancellableCoroutine { cont ->
        start { value ->
            if (cont.isActive) {
                cont.resume(value)
                true
            } else {
                false
            }
        }
    }
}

internal fun gestureResultWaitMs(strokes: List<Pair<Long, Long>>): Long =
    (strokes.maxOfOrNull { (startAt, duration) -> startAt + duration } ?: 0L) + SYSTEM_CALLBACK_GRACE_MS

// ---------- Snapshot ref registry ----------

internal fun nextPhoneSnapshotId(): String = PHONE_SNAPSHOT_PREFIX + UUID.randomUUID()

internal class NodeEntry(
    val element: UiElement,
    val locator: ElementLocator,
    val node: AccessibilityNodeInfo,
)

internal class NodeSnapshot(
    val id: String,
    val entries: List<NodeEntry>,
) {
    val locators: List<ElementLocator> get() = entries.map { it.locator }
}

/** Keeps the last [keep] UI snapshots so stale refs can be safely relocated via [com.nosih.core.screen.uistate.relocate]. */
internal class NodeIds(private val keep: Int = 4) {
    sealed interface Lookup {
        class Current(val entry: NodeEntry, val snapshot: NodeSnapshot) : Lookup
        class Old(val entry: NodeEntry, val snapshot: NodeSnapshot) : Lookup
        data object Unknown : Lookup
    }

    private val history = ArrayDeque<NodeSnapshot>()

    @Synchronized
    fun put(snapshot: NodeSnapshot) {
        history.addFirst(snapshot)
        while (history.size > keep) history.removeLast()
    }

    @Synchronized
    fun clear() {
        history.clear()
    }

    @Synchronized
    fun current(): NodeSnapshot? = history.firstOrNull()

    @Synchronized
    fun lookup(ref: String, snapshotId: String): Lookup {
        val index = ref.removePrefix("@e").toIntOrNull()?.minus(1) ?: return Lookup.Unknown
        val i = history.indexOfFirst { it.id == snapshotId }
        if (i < 0) return Lookup.Unknown
        val snap = history[i]
        val entry = snap.entries.getOrNull(index) ?: return Lookup.Unknown
        return if (i == 0) Lookup.Current(entry, snap) else Lookup.Old(entry, snap)
    }
}

// ---------- ClickFallback (outward & stateful safety guard) ----------

/**
 * Pure safety heuristics preventing accidental double-execution on irreversible/outward or toggle
 * controls when falling back between accessibility click and coordinate gesture injection.
 */
object ClickFallback {
    const val MAX_AREA_SHARE = 0.35
    const val MAX_HEIGHT_SHARE = 0.50
    private const val MAX_BUTTON_LABEL_LEN = 24

    private val CONFIRM_WORDS = setOf(
        "确认", "确定", "完成", "好", "好的", "允许", "同意",
        "ok", "okay", "confirm", "done", "yes", "allow", "agree",
    )
    private val OUTWARD_ID_WORDS = setOf(
        "send", "submit", "pay", "payment", "checkout", "order",
        "delete", "remove", "confirm", "post", "publish", "reply",
    )
    private val STATEFUL_CJK = setOf("关注", "订阅", "收藏", "点赞", "喜欢", "静音", "接听", "拨打", "挂断")
    private val STATEFUL_EN = setOf(
        "follow", "following", "unfollow", "like", "liked", "favorite", "favourite",
        "subscribe", "subscribed", "mute", "muted",
    )
    private val ID_SPLIT = Regex("(?=[A-Z])|[/_\\-.:]+")

    data class Candidate<T>(
        val item: T,
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
        val label: String? = null,
        val resourceId: String? = null,
        val scrollable: Boolean = false,
        val webView: Boolean = false,
    ) {
        val width: Int get() = (right - left).coerceAtLeast(0)
        val height: Int get() = (bottom - top).coerceAtLeast(0)
        val area: Long get() = width.toLong() * height
        val centerX: Int get() = (left + right) / 2
        val centerY: Int get() = (top + bottom) / 2
        fun contains(x: Int, y: Int): Boolean = x in left until right && y in top until bottom
    }

    fun mayBeOutward(label: String?, resourceId: String?, clickable: Boolean = true): Boolean {
        val trimmed = label?.trim().orEmpty()
        val short = trimmed.isNotEmpty() && trimmed.length <= MAX_BUTTON_LABEL_LEN
        if ((short || (clickable && trimmed.isNotEmpty())) && IrreversibleDetector.matchName(trimmed) != null) {
            return true
        }
        if (short) {
            val norm = Hant.fold(trimmed).filterNot(Char::isWhitespace).lowercase().trimEnd { !it.isLetterOrDigit() }
            if (norm in CONFIRM_WORDS) return true
            if (STATEFUL_CJK.any { it in norm } || norm in STATEFUL_EN) return true
        }
        if (!resourceId.isNullOrBlank()) {
            val tail = resourceId.substringAfterLast('/')
            val words = tail.split(ID_SPLIT).map { it.lowercase() }.filter { it.isNotEmpty() }
            if (words.any { it in OUTWARD_ID_WORDS || it in STATEFUL_EN }) return true
        }
        return false
    }

    fun <T> pickTarget(
        x: Int,
        y: Int,
        screenWidth: Int,
        screenHeight: Int,
        candidates: Iterable<Candidate<T>>,
    ): T? {
        if (screenWidth <= 0 || screenHeight <= 0) return null
        val maxArea = (screenWidth.toLong() * screenHeight * MAX_AREA_SHARE).toLong()
        val maxHeight = (screenHeight * MAX_HEIGHT_SHARE).toInt()
        return candidates
            .filter { c ->
                !c.scrollable && !c.webView &&
                    c.width > 0 && c.height in 1..maxHeight &&
                    c.area in 1..maxArea &&
                    c.contains(x, y) &&
                    !mayBeOutward(c.label, c.resourceId)
            }
            .minWithOrNull(
                compareBy<Candidate<T>> { it.area }
                    .thenBy { hypot((it.centerX - x).toDouble(), (it.centerY - y).toDouble()) },
            )?.item
    }
}

// ---------- ChangeWait (post-action settle wait) ----------

/**
 * Waits after an action until both the Accessibility tree and VirtualDisplay frame luma grid
 * settle, optionally firing a single fallback channel if the screen stays completely quiet past [PROBE_MS].
 */
object ChangeWait {
    const val POLL_MS = 150L
    const val QUIET_MS = 400L
    const val SETTLED_QUIET_MS = 200L
    const val PROBE_MS = 550L
    const val CAP_MS = 2_500L
    private const val MIN_SLEEP_MS = 10L

    suspend fun awaitStableChange(
        now: () -> Long,
        sleep: suspend (Long) -> Unit,
        frame: () -> IntArray?,
        quietForMs: () -> Long,
        treeChanged: () -> Boolean,
        beforeFrame: IntArray?,
        fallback: (suspend () -> Boolean)? = null,
    ): Boolean {
        val start = now()
        var deadline = start + CAP_MS
        val probeDeadline = start + PROBE_MS
        var probePending = fallback != null
        var prev = frame()
        var wait = POLL_MS
        while (true) {
            val wake = if (probePending) minOf(deadline, probeDeadline) else deadline
            sleep(minOf(wait, (wake - now()).coerceAtLeast(0L)))
            val cur = frame()
            val quietFor = quietForMs()
            val quiet = quietFor >= QUIET_MS
            val treeDiff = treeChanged()
            if (quiet && treeDiff) return true
            val stable = if (prev == null || cur == null) prev == null && cur == null else !FrameMath.differs(prev, cur)
            val frameChanged = FrameMath.differs(beforeFrame, cur)
            if (treeDiff && frameChanged && stable && cur != null && quietFor >= SETTLED_QUIET_MS) return true
            if (quiet && stable && frameChanged) return true
            if (treeDiff || frameChanged) probePending = false
            if (probePending && now() >= probeDeadline) {
                probePending = false
                if (quiet && stable && fallback != null && fallback()) {
                    deadline = now() + CAP_MS
                    prev = frame()
                    wait = POLL_MS
                    continue
                }
            }
            if (now() >= deadline) return frameChanged || treeDiff
            val target = if (treeDiff && frameChanged && quietFor < SETTLED_QUIET_MS) SETTLED_QUIET_MS else QUIET_MS
            wait = if (quiet) POLL_MS else minOf(POLL_MS, target - quietFor).coerceAtLeast(MIN_SLEEP_MS)
            prev = cur
        }
    }
}

// ---------- VirtualTouchInjector ----------

/**
 * Executes taps, double-taps, long-presses, swipes, and multi-finger gestures on NOSIH's hidden
 * VirtualDisplay (or foreground accessibility display fallback) with human-like [GesturePacing].
 *
 * Uses Android 11+ (API 30+) `GestureDescription.Builder.setDisplayId(displayId)` first and falls
 * back to privileged [NosihDisplayBackend] stroke/tap injection when needed.
 */
class VirtualTouchInjector(
    private val backend: NosihDisplayBackend,
    private val serviceProvider: () -> NosihAccessibilityService? = { NosihAccessibilityService.instance },
    private val pacingProvider: () -> GesturePacing = { GesturePacing.human() },
) {
    private val pacing: GesturePacing get() = pacingProvider()

    suspend fun clickNode(
        displayId: Int,
        node: AccessibilityNodeInfo,
        screenWidth: Int,
        screenHeight: Int,
    ): Boolean {
        val target = ancestorOrSelf(node) { isClickableTarget(it) }
        if (target != null && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        val rect = Rect().also { node.getBoundsInScreen(it) }
        val pt = pacing.within(rect.left, rect.top, rect.right, rect.bottom)
        return touch(displayId, pt, screenWidth, screenHeight)
    }

    suspend fun tapAt(displayId: Int, x: Int, y: Int, screenWidth: Int, screenHeight: Int): Boolean =
        touch(displayId, pacing.near(x, y), screenWidth, screenHeight)

    suspend fun doubleTapAt(displayId: Int, x: Int, y: Int): Boolean {
        val at = pacing.near(x, y)
        delay(pacing.approach())
        return dispatchTaps(
            displayId = displayId,
            x = at.first.toFloat(),
            y = at.second.toFloat(),
            count = 2,
            holdMs = pacing.doublePress(),
            gapMs = pacing.doubleGap(),
        )
    }

    suspend fun holdAt(
        displayId: Int,
        x: Int,
        y: Int,
        holdMs: Long,
        screenWidth: Int,
        screenHeight: Int,
    ): Boolean {
        val pt = pacing.near(x, y)
        return drag(displayId, listOf(pt, pt), holdMs.coerceAtLeast(1L), bow = false, screenWidth, screenHeight)
    }

    suspend fun touch(
        displayId: Int,
        at: Pair<Int, Int>,
        screenWidth: Int,
        screenHeight: Int,
    ): Boolean {
        val (x, y) = at.first.coerceIn(0, (screenWidth - 1).coerceAtLeast(0)) to
            at.second.coerceIn(0, (screenHeight - 1).coerceAtLeast(0))
        delay(pacing.approach())
        val press = pacing.press()
        if (dispatchSingleGesture(displayId, Path().apply { moveTo(x.toFloat(), y.toFloat()) }, press)) {
            return true
        }
        if (pacing.paced && injectStroke(
                displayId,
                listOf(
                    GesturePacing.Point(x.toDouble(), y.toDouble(), 0L),
                    GesturePacing.Point(x.toDouble(), y.toDouble(), press),
                ),
            )
        ) {
            return true
        }
        return backend.injectTap(displayId, x, y)
    }

    suspend fun drag(
        displayId: Int,
        points: List<Pair<Int, Int>>,
        durationMs: Long,
        bow: Boolean,
        screenWidth: Int,
        screenHeight: Int,
    ): Boolean {
        if (points.size < 2) return false
        if (!pacing.paced) {
            return dispatchSingleGesture(displayId, pathOf(points), durationMs)
        }
        delay(pacing.approach())
        val stroke = pacing.stroke(
            path = points.map { it.first.toDouble() to it.second.toDouble() },
            durationMs = durationMs,
            bow = bow,
            bounds = screenWidth to screenHeight,
        )
        if (backend.capabilities.supportsInputInjection && injectStroke(displayId, stroke.points)) {
            return true
        }
        val rounded = stroke.points.map { it.x.roundToInt() to it.y.roundToInt() }
        return dispatchSingleGesture(displayId, pathOf(rounded), stroke.durationMs)
    }

    suspend fun multiPathGesture(
        displayId: Int,
        paths: List<List<Pair<Int, Int>>>,
        durationMs: Long,
        screenWidth: Int,
        screenHeight: Int,
    ): Boolean {
        if (paths.isEmpty() || paths.size > 2 || paths.any { it.size < 2 || it.size > 32 }) return false
        if (paths.size == 1) {
            return drag(displayId, paths.single(), durationMs, bow = false, screenWidth, screenHeight)
        }
        delay(pacing.approach())
        val actualDuration = pacing.duration(durationMs).coerceAtLeast(1L)
        val strokes = paths.map { pts ->
            GestureDescription.StrokeDescription(pathOf(pts), 0L, actualDuration)
        }
        return dispatchStrokes(displayId, strokes)
    }

    /** Reverse-looks up the smallest clickable node at `(x, y)` if a coordinate tap produced no reaction. */
    fun clickNodeAt(
        windows: List<AccessibilityWindowInfo>,
        x: Int,
        y: Int,
        screenWidth: Int,
        screenHeight: Int,
    ): Boolean {
        val window = VirtualScreenReader.contentWindows(windows).firstOrNull {
            Rect().also(it::getBoundsInScreen).contains(x, y)
        }?.takeIf { it.type == AccessibilityWindowInfo.TYPE_APPLICATION } ?: return false
        val entries = VirtualScreenReader.read(listOf(window), screenWidth, screenHeight).entries
        val rect = Rect()
        val hitEntries = entries.filter { entry ->
            entry.node.getBoundsInScreen(rect)
            rect.intersect(0, 0, screenWidth, screenHeight) && rect.contains(x, y)
        }
        if (hitEntries.isEmpty()) return false
        if (hitEntries.any { ClickFallback.mayBeOutward(it.element.name, it.locator.resourceId, clickable = it.element.clickable) }) {
            return false
        }
        val seen = HashSet<AccessibilityNodeInfo>()
        val candidates = mutableListOf<ClickFallback.Candidate<AccessibilityNodeInfo>>()
        for (entry in hitEntries) {
            val target = ancestorOrSelf(entry.node) { isClickableTarget(it) } ?: continue
            if (!seen.add(target) || !target.isVisibleToUser) continue
            target.getBoundsInScreen(rect)
            if (!rect.intersect(0, 0, screenWidth, screenHeight) || rect.isEmpty) continue
            candidates += ClickFallback.Candidate(
                item = target,
                left = rect.left,
                top = rect.top,
                right = rect.right,
                bottom = rect.bottom,
                label = VirtualScreenReader.labelOf(target).ifBlank { entry.element.name.ifBlank { null } },
                resourceId = target.viewIdResourceName ?: entry.locator.resourceId,
                scrollable = target.isScrollable,
                webView = target.className?.toString() == WEB_VIEW_CLASS,
            )
        }
        val picked = ClickFallback.pickTarget(x, y, screenWidth, screenHeight, candidates) ?: return false
        return picked.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    fun injectKey(displayId: Int, keyCode: Int): Boolean {
        if (backend.injectKey(displayId, keyCode)) return true
        // Only invoke global BACK on the default display so we never pop the user's main app while working hidden
        if (keyCode == KeyEvent.KEYCODE_BACK && displayId == Display.DEFAULT_DISPLAY) {
            return serviceProvider()?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK) == true
        }
        return false
    }

    private fun injectStroke(displayId: Int, points: List<GesturePacing.Point>): Boolean = runCatching {
        backend.injectStroke(
            displayId = displayId,
            xs = IntArray(points.size) { points[it].x.roundToInt() },
            ys = IntArray(points.size) { points[it].y.roundToInt() },
            timesMs = LongArray(points.size) { points[it].t },
        )
    }.getOrDefault(false)

    private suspend fun dispatchSingleGesture(displayId: Int, path: Path, durationMs: Long): Boolean =
        dispatchStrokes(displayId, listOf(GestureDescription.StrokeDescription(path, 0L, durationMs.coerceAtLeast(1L))))

    private suspend fun dispatchTaps(
        displayId: Int,
        x: Float,
        y: Float,
        count: Int,
        holdMs: Long,
        gapMs: Long,
    ): Boolean {
        val at = Path().apply { moveTo(x, y) }
        val strokes = (0 until count).map { i ->
            GestureDescription.StrokeDescription(at, i * (holdMs + gapMs), holdMs.coerceAtLeast(1L))
        }
        return dispatchStrokes(displayId, strokes)
    }

    private suspend fun dispatchStrokes(
        displayId: Int,
        strokes: List<GestureDescription.StrokeDescription>,
    ): Boolean {
        val service = serviceProvider() ?: return false
        val builder = GestureDescription.Builder()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setDisplayId(displayId)
        } else if (displayId != Display.DEFAULT_DISPLAY) {
            return false
        }
        strokes.forEach(builder::addStroke)
        val gesture = builder.build()
        val waitMs = gestureResultWaitMs(strokes.map { it.startTime to it.duration })
        val result = awaitSystemCallback(waitMs) { done ->
            val callback = object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription) {
                    done(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription) {
                    done(false)
                }
            }
            if (!service.dispatchGesture(gesture, callback, null)) done(false)
        }
        if (result != null) return result
        Log.w(TAG, "Gesture callback timed out after ${waitMs}ms on display $displayId; continuing as delivered")
        return true
    }

    private fun pathOf(points: List<Pair<Int, Int>>): Path = Path().apply {
        moveTo(points.first().first.toFloat(), points.first().second.toFloat())
        points.drop(1).forEach { (x, y) -> lineTo(x.toFloat(), y.toFloat()) }
    }

    companion object {
        private const val TAG = "NosihTouch"
        const val WEB_VIEW_CLASS = "android.webkit.WebView"
    }
}

// ---------- VirtualTextInput ----------

/**
 * Handles text entry and clearing on the hidden VirtualDisplay:
 * 1. Resolves target editable node (or focused editable node).
 * 2. Focuses field via `ACTION_FOCUS` (falling back to tap-to-focus).
 * 3. Writes with human-like [TypingPacing] lead-in + [typeAndVerify] readback verification.
 * 4. Falls back to safe clipboard paste (`ACTION_PASTE` or Ctrl+V) for WebViews / custom editors,
 *    strictly never placing password/secret content into the system clipboard.
 */
class VirtualTextInput(
    private val context: Context,
    private val backend: NosihDisplayBackend,
    private val touchInjector: VirtualTouchInjector,
    private val typingPacing: TypingPacing = TypingPacing.Instant,
) {
    fun setText(node: AccessibilityNodeInfo, text: String): Boolean {
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun inWebView(node: AccessibilityNodeInfo): Boolean =
        node.selfAndAncestors(16).any { it.className?.toString() == VirtualTouchInjector.WEB_VIEW_CLASS }

    fun findFocusedEditable(windows: List<AccessibilityWindowInfo>): AccessibilityNodeInfo? {
        for (w in VirtualScreenReader.contentWindows(windows)) {
            val focused = w.root?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            if (focused != null && VirtualScreenReader.canSetText(focused) && focused.isVisibleToUser) {
                return focused
            }
        }
        for (w in VirtualScreenReader.contentWindows(windows)) {
            val root = w.root ?: continue
            val match = root.breadthFirst(200).firstOrNull {
                it.isVisibleToUser && it.isFocused && VirtualScreenReader.canSetText(it)
            }
            if (match != null) return match
        }
        return null
    }

    fun imeBounds(windows: List<AccessibilityWindowInfo>): Rect? {
        val ime = windows.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD } ?: return null
        val rect = Rect()
        ime.getBoundsInScreen(rect)
        return rect.takeIf { !it.isEmpty }
    }

    suspend fun typeIntoNode(
        displayId: Int,
        node: AccessibilityNodeInfo,
        text: String,
        screenWidth: Int,
        screenHeight: Int,
        windowsProvider: () -> List<AccessibilityWindowInfo>,
        settle: suspend () -> Unit,
        relocatedTo: String? = null,
    ): ActionResult = withContext(Dispatchers.IO) {
        var field = node
        var focusUncertain = false
        if (!field.isFocused) {
            field.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            field.refresh()
            if (!field.isFocused) {
                touchInjector.clickNode(displayId, field, screenWidth, screenHeight)
                settle()
                val refreshedFocused = findFocusedEditable(windowsProvider())
                if (refreshedFocused != null && refreshedFocused.packageName == field.packageName) {
                    field = refreshedFocused
                }
            }
            focusUncertain = !field.isFocused
        }

        val web = inWebView(field)
        val secret = field.isPassword
        val placeholder = VirtualScreenReader.placeholderOf(field)
        val textsBefore = VirtualScreenReader.read(windowsProvider(), screenWidth, screenHeight).texts.toSet()

        val textField = object : TextField {
            override fun read(): String? {
                if (field.refresh() && field.isVisibleToUser) {
                    return VirtualScreenReader.fieldText(field, placeholder, text)
                }
                val now = findFocusedEditable(windowsProvider()) ?: return null
                field = now
                return VirtualScreenReader.fieldText(now, placeholder, text)
            }

            override fun write(value: String): Boolean {
                if (!web || secret) return setText(field, value)
                return pasteIntoField(displayId, field, value) || setText(field, value)
            }

            override fun retry(value: String): Boolean {
                if (secret) return setText(field, value)
                return pasteIntoField(displayId, field, value) || setText(field, value)
            }
        }

        if (!web && !secret && typingPacing.paced) {
            typingPacing.leadIn(textField, text)
        }

        var frozen = false
        val verification = typeAndVerify(
            field = textField,
            text = text,
            attempts = TYPE_ATTEMPTS,
            settle = settle,
            reacted = {
                val clean = text.filterNot { it.isWhitespace() }
                val afterTexts = VirtualScreenReader.read(windowsProvider(), screenWidth, screenHeight).texts.toSet()
                (afterTexts - textsBefore).any { clean in it.filterNot { c -> c.isWhitespace() } }
                    .also { frozen = it }
            },
            secret = secret,
        )

        val hints = listOfNotNull(
            "Input focus was not confirmed via accessibility.".takeIf { focusUncertain },
            "Field readback stayed unchanged but matching text appeared on screen.".takeIf { frozen },
        ).joinToString(" ").ifEmpty { null }

        ActionResult.Ok(
            changed = true,
            relocated = relocatedTo != null,
            relocatedTo = relocatedTo,
            verification = verification,
            hint = hints,
            secret = secret,
        )
    }

    suspend fun clearNode(
        displayId: Int,
        node: AccessibilityNodeInfo,
        settle: suspend () -> Unit,
        relocatedTo: String? = null,
    ): ActionResult = withContext(Dispatchers.IO) {
        val ok = if (inWebView(node)) {
            selectAllAndClear(displayId, node) || setText(node, "")
        } else {
            setText(node, "") || selectAllAndClear(displayId, node)
        }
        if (!ok) return@withContext ActionResult.Failed("action_failed")
        settle()
        ActionResult.Ok(
            changed = true,
            relocated = relocatedTo != null,
            relocatedTo = relocatedTo,
        )
    }

    private fun pasteIntoField(displayId: Int, field: AccessibilityNodeInfo, text: String): Boolean {
        if (field.isPassword) return false
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
        val previous = runCatching { clipboard.primaryClip }.getOrNull()
        return try {
            val clip = ClipData.newPlainText("nosih_input", text).apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    description.extras = PersistableBundle().apply {
                        putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                    }
                }
            }
            clipboard.setPrimaryClip(clip)
            selectAll(displayId, field)
            field.performAction(AccessibilityNodeInfo.ACTION_PASTE) ||
                backend.injectCtrlKey(displayId, KeyEvent.KEYCODE_V) == 1
        } catch (_: Throwable) {
            false
        } finally {
            if (previous != null) {
                runCatching { clipboard.setPrimaryClip(previous) }
            } else {
                runCatching { clipboard.clearPrimaryClip() }
            }
        }
    }

    private fun selectAllAndClear(displayId: Int, field: AccessibilityNodeInfo): Boolean {
        selectAll(displayId, field)
        return backend.injectKey(displayId, KeyEvent.KEYCODE_DEL) || setText(field, "")
    }

    private fun selectAll(displayId: Int, field: AccessibilityNodeInfo) {
        val currentLen = field.text?.length ?: 0
        if (currentLen > 0) {
            val args = Bundle().apply {
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 0)
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, currentLen)
            }
            field.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, args)
        } else {
            backend.injectCtrlKey(displayId, KeyEvent.KEYCODE_A)
        }
    }

    companion object {
        private const val TYPE_ATTEMPTS = 2
    }
}

// ---------- VirtualWheelDriver ----------

/**
 * Drives native and custom Android picker wheels (time, date, region) to a target value in a
 * single tool call using direct text input, accessibility scroll actions, or calibrated drags.
 */
class VirtualWheelDriver(
    private val width: Int,
    private val height: Int,
    private val quiet: suspend (quietMs: Long, capMs: Long) -> Unit,
    private val drag: suspend (points: List<Pair<Int, Int>>, slow: Boolean) -> Boolean,
    private val ocr: suspend () -> List<VisibleTextLine>? = { null },
    private val imeShown: () -> Boolean = { false },
    private val dismissIme: () -> Boolean = { false },
) {
    private var attempts = 0

    private class Reading(val current: String?, val items: List<WheelMath.Item>, val selected: Int) {
        val texts: List<String> get() = items.map { it.text }
    }

    private class Column(
        val root: AccessibilityNodeInfo,
        val box: Rect,
        val left: Int,
        val right: Int,
        val mid: Int,
        val rowHeight: Int,
    )

    suspend fun set(start: AccessibilityNodeInfo, value: String): WheelOutcome {
        val startBox = Rect().also(start::getBoundsInScreen)
        if (startBox.isEmpty) return outcome(false, null, null, "none", "not_a_wheel")
        val wheel = scrollableWheel(start, startBox)
        val col = columnOf(start, startBox, wheel)
        var now = read(col)
        val from = now.current
        if (from == null && now.items.size < 2) {
            val scrollable = wheel != null || start.isScrollable
            return outcome(false, null, null, "none", if (scrollable) "unknown_value" else "not_a_wheel")
        }
        if (WheelMath.matches(from, value)) return outcome(true, from, from, "none")

        // 1. Direct text edit (e.g. Android NumberPicker EditText child)
        editableOf(wheel ?: start)?.let { field ->
            if (typeInto(field, value)) {
                now = settled(col)
                if (WheelMath.matches(now.current, value)) return outcome(true, now.current, from, "text")
            }
        }

        // 2. Accessibility scroll stepping
        if (wheel != null && canStep(wheel)) {
            val steps = WheelSteps(value, cap = MAX_STEPS)
            var stopped: String? = null
            var rechecks = 0
            loop@ while (true) {
                when (val s = steps.next(now.current, now.texts)) {
                    WheelSteps.Step.Done -> {
                        now = settled(col)
                        if (WheelMath.matches(now.current, value)) return outcome(true, now.current, from, "actions")
                        if (++rechecks > MAX_RECHECKS) {
                            stopped = "not_reached"
                            break@loop
                        }
                    }
                    is WheelSteps.Step.Stop -> {
                        stopped = s.reason
                        break@loop
                    }
                    is WheelSteps.Step.Act -> {
                        val action = if (s.forward) {
                            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                        } else {
                            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                        }
                        var done = 0
                        repeat(s.count) { if (wheel.performAction(action)) done++ }
                        attempts += s.count
                        quiet(STEP_QUIET_MS, STEP_CAP_MS)
                        wheel.refresh()
                        now = settled(col)
                        if (done == 0 && !WheelMath.matches(now.current, value)) {
                            stopped = "at_end"
                            break@loop
                        }
                    }
                }
            }
            if (stopped == "at_end" || stopped == "unknown_value") {
                return outcome(false, now.current, from, "actions", stopped)
            }
        }

        // 3. Calibrated slow drag
        return dragTo(col, value, from, now)
    }

    private suspend fun dragTo(col: Column, value: String, from: String?, first: Reading): WheelOutcome {
        var now = first
        val plan = WheelDrags(value, rowHeight = col.rowHeight)
        var dragged = 0
        var rechecks = 0
        while (true) {
            when (val s = plan.next(now.texts, now.selected, now.items.map { it.centerY }, dragged)) {
                WheelDrags.Step.Done -> {
                    now = settled(col)
                    if (WheelMath.matches(now.current, value)) return outcome(true, now.current, from, "drag")
                    if (++rechecks > MAX_RECHECKS) return outcome(false, now.current, from, "drag", "not_reached")
                }
                is WheelDrags.Step.Stop -> return outcome(false, now.current, from, "drag", s.reason)
                is WheelDrags.Step.Drag -> {
                    dragged = dragSteps(col, now, s.steps, plan.itemHeight, s.boost, s.slow)
                        ?: return outcome(false, now.current, from, "drag", "not_reached")
                    now = settled(col)
                }
            }
        }
    }

    private suspend fun dragSteps(
        col: Column,
        r: Reading,
        steps: Int,
        itemHeight: Int,
        boost: Double,
        slow: Boolean,
    ): Int? {
        val h = itemHeight.coerceAtLeast(1)
        val x = r.items.map { it.centerX }.sorted().getOrNull(r.items.size / 2) ?: (col.left + col.right) / 2
        val top = r.items.minOfOrNull { it.centerY - h / 2 } ?: (col.mid - h / 2)
        val bottom = r.items.maxOfOrNull { it.centerY + h / 2 } ?: (col.mid + h / 2)
        val maxDrag = maxOf(bottom - top - h, h * MIN_DRAG_ROWS)
        var dragged = 0
        for (piece in WheelMath.drags(steps, h, maxDrag)) {
            val len = maxOf((abs(piece) * boost).roundToInt(), MIN_DRAG_PX)
            val up = piece > 0
            val minY = maxOf(top + 1, 1)
            val maxY = minOf(bottom - 1, height - 2).coerceAtLeast(minY)
            val y0 = (if (up) bottom - h / 2 else top + h / 2).coerceIn(minY, maxY)
            val y1 = (if (up) y0 - len else y0 + len).coerceIn(1, (height - 2).coerceAtLeast(1))
            val clampedX = x.coerceIn(0, (width - 1).coerceAtLeast(0))
            if (!drag(listOf(clampedX to y0, clampedX to y1), slow)) return null
            attempts++
            dragged += y0 - y1
            quiet(DRAG_QUIET_MS, DRAG_CAP_MS)
        }
        return dragged
    }

    private suspend fun typeInto(field: AccessibilityNodeInfo, value: String): Boolean {
        val imeBefore = imeShown()
        field.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        }
        val set = field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        attempts++
        field.performAction(AccessibilityNodeInfo.ACTION_CLEAR_FOCUS)
        quiet(STEP_QUIET_MS, STEP_CAP_MS)
        if (!imeBefore && imeShown()) {
            dismissIme()
            quiet(STEP_QUIET_MS, STEP_CAP_MS)
        }
        return set
    }

    private suspend fun settled(col: Column): Reading {
        var last = read(col)
        repeat(MAX_SETTLE_READS - 1) {
            delay(SETTLE_MS)
            val again = read(col)
            if (again.current == last.current) return again
            last = again
        }
        return last
    }

    private suspend fun read(col: Column): Reading {
        col.root.refresh()
        col.root.getBoundsInScreen(col.box)
        val found = treeItems(col)
        if (found.isNotEmpty()) {
            val h = WheelMath.itemHeight(found.map { it.centerY })
            val anchor = WheelMath.selectedIndex(found, col.mid, h)
            val items = if (anchor >= 0) WheelMath.column(found, anchor) else found
            val i = WheelMath.selectedIndex(items, col.mid, WheelMath.itemHeight(items.map { it.centerY }) ?: h)
            if (i >= 0) return Reading(items[i].text, items, i)
            val below = items.indexOfFirst { it.centerY > col.mid }
            val mid = (if (below > 0) WheelMath.between(items[below - 1].text, items[below].text) else null) ?: run {
                val j = WheelMath.selected(items.map { it.centerY }, col.mid, WheelMath.itemHeight(items.map { it.centerY }) ?: h)
                return Reading(items.getOrNull(j)?.text, items, j)
            }
            val withMid = items.toMutableList().apply {
                add(below, WheelMath.Item(mid, (items[below - 1].centerX + items[below].centerX) / 2, col.mid, selected = true))
            }
            return Reading(mid, withMid, below)
        }
        val lines = ocr().orEmpty().mapNotNull { l ->
            if (l.bounds.size != 4) return@mapNotNull null
            val cx = normalizedToPixel((l.bounds[0] + l.bounds[2]) / 2, width)
            val cy = normalizedToPixel((l.bounds[1] + l.bounds[3]) / 2, height)
            if (!col.box.contains(cx, cy) || cx !in col.left..col.right || l.text.isBlank() || l.text.trim().length > MAX_ITEM_CHARS) {
                null
            } else {
                WheelMath.Item(l.text.trim(), cx, cy)
            }
        }.sortedBy { it.centerY }
        val i = WheelMath.selected(lines.map { it.centerY }, col.mid, WheelMath.itemHeight(lines.map { it.centerY }))
        return Reading(lines.getOrNull(i)?.text, lines, i)
    }

    private fun treeItems(col: Column): List<WheelMath.Item> {
        val out = mutableListOf<WheelMath.Item>()
        val r = Rect()
        fun add(n: AccessibilityNodeInfo): Boolean {
            val label = itemLabel(n) ?: return false
            n.getBoundsInScreen(r)
            if (r.isEmpty || !col.box.contains(r.centerX(), r.centerY()) || r.centerX() !in col.left..col.right) return false
            if (out.none { it.text == label && abs(it.centerY - r.centerY()) < 4 }) {
                out += WheelMath.Item(label, r.centerX(), r.centerY(), n.isSelected, r.height())
            }
            return true
        }
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            for (i in 0 until n.childCount) {
                val c = n.getChild(i) ?: continue
                if (!c.isVisibleToUser) continue
                if (!add(c) && depth < MAX_DOWN) walk(c, depth + 1)
            }
        }
        if (col.root.childCount == 0) add(col.root) else walk(col.root, 0)
        return out.sortedBy { it.centerY }
    }

    private fun itemLabel(n: AccessibilityNodeInfo): String? {
        var label = VirtualScreenReader.ownLabel(n) ?: return null
        val state = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) n.stateDescription?.toString()?.trim() else null
        if (!state.isNullOrEmpty() && label != state && label.contains(state)) {
            label = label.replace(state, "").trim(' ', ',', '，', '、', ':', '：', '-', '·')
        }
        return label.takeIf { it.isNotEmpty() && it.length <= MAX_ITEM_CHARS }
    }

    private fun scrollableWheel(start: AccessibilityNodeInfo, startBox: Rect): AccessibilityNodeInfo? {
        if (start.isScrollable || start.className?.toString()?.endsWith("NumberPicker") == true) return start
        val r = Rect()
        return start.ancestors(4).firstOrNull { a ->
            if (!a.isScrollable && a.className?.toString()?.endsWith("NumberPicker") != true) return@firstOrNull false
            a.getBoundsInScreen(r)
            r.height() >= startBox.height() * 2
        }
    }

    private fun columnOf(start: AccessibilityNodeInfo, startBox: Rect, wheel: AccessibilityNodeInfo?): Column {
        val root = wheel ?: start.parent ?: start
        val box = Rect().also(root::getBoundsInScreen)
        val narrow = startBox.width() < box.width() * 0.7f
        val left = if (narrow) startBox.left else box.left
        val right = if (narrow) startBox.right else box.right
        val mid = if (wheel === start) box.centerY() else startBox.centerY()
        val rowHeight = if (wheel === start) (box.height() / 5).coerceAtLeast(24) else startBox.height().coerceAtLeast(24)
        return Column(root, box, left, right, mid, rowHeight)
    }

    private fun editableOf(root: AccessibilityNodeInfo): AccessibilityNodeInfo? =
        root.breadthFirst(24).firstOrNull { it.isVisibleToUser && VirtualScreenReader.canSetText(it) }

    private fun canStep(wheel: AccessibilityNodeInfo): Boolean =
        wheel.actionList.any {
            it.id == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ||
                it.id == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }

    private fun outcome(
        reached: Boolean,
        value: String?,
        from: String?,
        method: String,
        error: String? = null,
    ): WheelOutcome = WheelOutcome(
        reached = reached,
        value = WheelMath.clean(value),
        from = WheelMath.clean(from),
        attempts = attempts,
        method = method,
        error = error,
    )

    companion object {
        private const val MAX_STEPS = 80
        private const val MAX_RECHECKS = 2
        private const val MAX_DOWN = 4
        private const val MAX_ITEM_CHARS = 32
        private const val MIN_DRAG_ROWS = 2
        private const val MIN_DRAG_PX = 24
        private const val STEP_QUIET_MS = 180L
        private const val STEP_CAP_MS = 600L
        private const val DRAG_QUIET_MS = 220L
        private const val DRAG_CAP_MS = 900L
        private const val SETTLE_MS = 160L
        private const val MAX_SETTLE_READS = 3
    }
}

// ---------- SplashScan (fast ad skip detection) ----------

/**
 * Targeted splash-ad skip detector using `findAccessibilityNodeInfosByViewId` / `ByText` directly
 * inside the app process so full accessibility tree traversal is avoided during app launch.
 */
class SplashScan(
    private val windows: () -> List<AccessibilityWindowInfo>?,
    private val size: () -> Pair<Int, Int>,
    private val clickNode: suspend (AccessibilityNodeInfo) -> Boolean,
) {
    private val found = ConcurrentHashMap<Int, AccessibilityNodeInfo>()

    private fun roots(all: List<AccessibilityWindowInfo>): Pair<String?, List<AccessibilityNodeInfo>> {
        val roots = VirtualScreenReader.contentWindows(all)
            .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            .mapNotNull { it.root }
        val pkg = roots.firstOrNull()?.packageName?.toString() ?: return null to emptyList()
        return pkg to roots.filter { it.packageName?.toString() == pkg }
    }

    suspend fun scan(thorough: Boolean, ids: List<String> = emptyList()): SkipScan? = withContext(Dispatchers.IO) {
        val all = windows() ?: return@withContext null
        val (w, h) = size()
        val (pkg, mine) = roots(all)
        var visible = emptyList<AccessibilityNodeInfo>()
        if (pkg != null && ids.isNotEmpty()) {
            val known = LinkedHashSet<AccessibilityNodeInfo>()
            for (root in mine) {
                ids.forEach { known += root.findAccessibilityNodeInfosByViewId(it).orEmpty() }
            }
            visible = known.filter { it.isVisibleToUser }
        }
        if (visible.isEmpty()) {
            val hits = LinkedHashSet<AccessibilityNodeInfo>()
            if (pkg != null) {
                for (root in mine) {
                    TEXTS.forEach { hits += root.findAccessibilityNodeInfosByText(it).orEmpty() }
                    if (thorough) {
                        MORE_TEXTS.forEach { hits += root.findAccessibilityNodeInfosByText(it).orEmpty() }
                        IDS.map { "$pkg:id/$it" }
                            .filter { it !in ids }
                            .forEach { hits += root.findAccessibilityNodeInfosByViewId(it).orEmpty() }
                    }
                }
            }
            visible = hits.filter { it.isVisibleToUser }
        }
        val rect = Rect()
        found.clear()
        val nodes = visible.mapIndexed { i, n ->
            n.getBoundsInScreen(rect)
            found[i] = n
            SkipNode(
                key = i,
                text = (n.text ?: n.contentDescription)?.toString().orEmpty(),
                id = n.viewIdResourceName,
                bounds = listOf(
                    normalize(rect.left, w),
                    normalize(rect.top, h),
                    normalize(rect.right, w),
                    normalize(rect.bottom, h),
                ),
                centerX = rect.centerX(),
                centerY = rect.centerY(),
            )
        }
        SkipScan(pkg, nodes, w, h)
    }

    suspend fun click(key: Int): Boolean {
        val node = found[key] ?: return false
        return withContext(Dispatchers.IO) { node.refresh() && clickNode(node) }
    }

    suspend fun content(cap: Int): Int? = withContext(Dispatchers.IO) {
        val (pkg, mine) = roots(windows() ?: return@withContext null)
        if (pkg == null) return@withContext 0
        var n = 0
        for (root in mine) {
            if (n >= cap) break
            n += root.breadthFirst(MAX_VISIT).filter {
                it.isVisibleToUser && (it.isClickable || !it.text.isNullOrBlank() || !it.contentDescription.isNullOrBlank())
            }.take(cap - n).count()
        }
        n
    }

    companion object {
        val TEXTS = listOf("skip", "跳过")
        val MORE_TEXTS = listOf("close ad", "skip ad", "跳過", "关闭广告")
        val IDS = listOf(
            "tt_splash_skip_btn", "skip", "skip_view", "skip_btn",
            "btn_skip", "tv_skip", "splash_skip", "ksad_splash_skip_view",
        )
        const val MAX_VISIT = 300
    }
}

/** In-memory LRU [SplashMemory] remembering per-package skip button view IDs. */
class InMemorySplashMemory(private val maxPerPackage: Int = 4) : SplashMemory {
    private val map = ConcurrentHashMap<String, MutableList<String>>()

    override fun ids(pkg: String): List<String> = synchronized(map) {
        map[pkg]?.toList().orEmpty()
    }

    override fun remember(pkg: String, id: String) {
        if (pkg.isBlank() || id.isBlank()) return
        synchronized(map) {
            val list = map.getOrPut(pkg) { mutableListOf() }
            list.remove(id)
            list.add(0, id)
            while (list.size > maxPerPackage) list.removeAt(list.lastIndex)
        }
    }
}
