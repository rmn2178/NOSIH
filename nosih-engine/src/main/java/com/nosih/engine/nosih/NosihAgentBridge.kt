package com.nosih.engine.nosih

import com.nosih.core.device.access.AppAccessDenied
import com.nosih.core.model.ChatModel
import com.nosih.core.model.ModelRole
import com.nosih.core.model.ModelSession
import com.nosih.core.screen.uistate.ActionResult
import com.nosih.core.screen.uistate.AppWait
import com.nosih.core.screen.uistate.ScreenCheck
import com.nosih.core.screen.uistate.ScreenEvent
import com.nosih.core.screen.uistate.ScreenPort
import com.nosih.core.screen.uistate.ScreenSnapshot
import com.nosih.core.screen.uistate.SkipScan
import com.nosih.core.screen.uistate.SystemAction
import com.nosih.core.screen.uistate.SystemActionResult
import com.nosih.core.screen.uistate.SystemCommandResult
import com.nosih.core.screen.uistate.VisibleTextLine
import com.nosih.core.screen.uistate.WheelOutcome
import com.nosih.core.screen.visual.FrameGrid
import com.nosih.core.tool.ExternalAgentTool
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import java.net.URI
import java.util.concurrent.atomic.AtomicReference

/**
 * Snapshot of the active on-device inference hardware and KV-cache tuning profile
 * reported by `:app`'s `AdaptiveComputeOrchestrator` / `LocalOnDeviceModelClient` into
 * `:nosih-engine` without introducing a reverse module dependency.
 */
data class LocalInferenceTuningSnapshot(
    val activeBackendLabel: String = "QNN-NPU + Vulkan-GPU + BigCore-CPU",
    val contextWindowTokens: Int = 16_384,
    val kvCacheQuant: String = "q8_0",
    val cachePromptEnabled: Boolean = true,
    val gpuOffloadLayers: Int = 24,
    val decodeThreads: Int = 4,
    val maxOutputTokens: Int = 1024,
)

/**
 * Thread-safe, zero-dependency SPI singleton inside `:nosih-engine` that `:app`'s `NosihRuntime`
 * attaches on startup via [attach].
 *
 * Bridges NOSIH's on-device brain into `:nosih-engine`'s task execution pipeline without introducing
 * any reverse module dependency from `:nosih-engine` -> `:app`:
 *  1. [localChatModelProvider] + [preferLocalOnDeviceModel]: supplies NOSIH's strictly on-device
 *     `LocalOnDeviceModelClient` + active Night-LoRA checkpoint + `AdaptiveComputeOrchestrator`
 *     (`NosihCoreChatModelBridge`) as a first-class [ChatModel] in local-first mode or when no
 *     cloud/Ollama provider is configured.
 *  2. [externalToolsProvider] (+ optional [externalPromptSectionsProvider]): injects NOSIH's 5
 *     Personal Knowledge Graph, Context Intelligence, Privacy Guardian, and Night Evolution tools
 *     into every NOSIH `TaskRun` `ToolDispatcher`.
 *  3. [privacyAppGuard]: enforces `PrivacyGuardian` per-app automation blocks across phone screen
 *     reads and actions via [NosihPrivacyGuardedScreenPort].
 *  4. [onTaskTrajectoryCompleted]: forwards completed NOSIH task trajectories into NOSIH's
 *     `SkillCrystallizationBridge` + encrypted PKG + Night-LoRA training queue.
 *  5. [localInferenceTuningProvider]: exposes the active hardware backend, KV-cache quantization,
 *     context window, thread budget, and output token cap so `:nosih-engine` model factories,
 *     Sherpa-ONNX ASR, and vision capture helpers coordinate RAM and CPU budgets cleanly.
 */
object NosihAgentBridge {

    private data class Attachment(
        val attached: Boolean = false,
        val localChatModelProvider: ((ModelRole, ModelSession) -> ChatModel?)? = null,
        val externalToolsProvider: (() -> List<ExternalAgentTool>)? = null,
        val externalPromptSectionsProvider: (() -> List<String>)? = null,
        val privacyAppGuard: ((packageName: String, action: String) -> String?)? = null,
        val onTaskTrajectoryCompleted: ((goal: String, finalAnswer: String?, succeeded: Boolean, stepsJson: String) -> Unit)? = null,
        val preferLocalOnDeviceModel: () -> Boolean = { false },
        val localInferenceTuningProvider: (() -> LocalInferenceTuningSnapshot)? = null,
        val allowExternalNetwork: () -> Boolean = { true },
    )

    private val state = AtomicReference(Attachment())

    /** True once `:app`'s `NosihRuntime` has attached its hooks. */
    val isAttached: Boolean
        get() = state.get().attached

    /**
     * Supplies NOSIH's on-device [ChatModel] (`NosihCoreChatModelBridge`) for the requested
     * [ModelRole] and [ModelSession], or `null` if unavailable for that role (e.g. text-only
     * local model asked for [ModelRole.Vision]).
     */
    val localChatModelProvider: ((ModelRole, ModelSession) -> ChatModel?)?
        get() = state.get().localChatModelProvider

    /** Supplies NOSIH's host-provided [ExternalAgentTool] list for each NOSIH `ToolDispatcher`. */
    val externalToolsProvider: (() -> List<ExternalAgentTool>)?
        get() = state.get().externalToolsProvider

    /** Optional system-prompt sections describing NOSIH's attached external tools. */
    val externalPromptSectionsProvider: (() -> List<String>)?
        get() = state.get().externalPromptSectionsProvider

    /**
     * Returns a non-null human-readable block reason when `PrivacyGuardian` blocks automation
     * against [packageName] for [action], or `null` when allowed.
     */
    val privacyAppGuard: ((packageName: String, action: String) -> String?)?
        get() = state.get().privacyAppGuard

    /**
     * Callback invoked after a NOSIH task completes so NOSIH can crystallize reusable skills,
     * update the encrypted Personal Knowledge Graph, and enqueue Night-LoRA training data.
     */
    val onTaskTrajectoryCompleted: ((goal: String, finalAnswer: String?, succeeded: Boolean, stepsJson: String) -> Unit)?
        get() = state.get().onTaskTrajectoryCompleted

    /**
     * Controlled by NOSIH Settings / Privacy Guardian: when `true`, `:nosih-engine` prioritizes NOSIH's
     * local on-device LLM over cloud providers and suppresses cloud fallback chains.
     */
    val preferLocalOnDeviceModel: () -> Boolean
        get() = state.get().preferLocalOnDeviceModel

    /**
     * Optional provider returning NOSIH's current [LocalInferenceTuningSnapshot] (active NPU/GPU/CPU
     * backend label, context window, KV-cache quantization, thread count, and output token cap).
     */
    val localInferenceTuningProvider: (() -> LocalInferenceTuningSnapshot)?
        get() = state.get().localInferenceTuningProvider

    /**
     * Controlled by NOSIH Privacy Guardian (`FULLY_OFFLINE` vs `LOCAL_ONLY` / `HYBRID`):
     * when `false`, `:nosih-engine` blocks all non-loopback outbound network traffic (web fetch,
     * web search, browser navigation/downloads, remote MCP, channel bots, OTLP export, updates,
     * and sandbox networking) cleanly without silent fallback.
     */
    val allowExternalNetwork: () -> Boolean
        get() = state.get().allowExternalNetwork

    /**
     * Atomically attaches NOSIH runtime providers into `:nosih-engine`.
     * Safe to call multiple times (replaces previous attachment cleanly).
     */
    fun attach(
        localChatModelProvider: ((ModelRole, ModelSession) -> ChatModel?)? = null,
        externalToolsProvider: (() -> List<ExternalAgentTool>)? = null,
        externalPromptSectionsProvider: (() -> List<String>)? = null,
        privacyAppGuard: ((packageName: String, action: String) -> String?)? = null,
        onTaskTrajectoryCompleted: ((goal: String, finalAnswer: String?, succeeded: Boolean, stepsJson: String) -> Unit)? = null,
        preferLocalOnDeviceModel: () -> Boolean = { false },
        localInferenceTuningProvider: (() -> LocalInferenceTuningSnapshot)? = null,
        allowExternalNetwork: () -> Boolean = { true },
    ) {
        state.set(
            Attachment(
                attached = true,
                localChatModelProvider = localChatModelProvider,
                externalToolsProvider = externalToolsProvider,
                externalPromptSectionsProvider = externalPromptSectionsProvider,
                privacyAppGuard = privacyAppGuard,
                onTaskTrajectoryCompleted = onTaskTrajectoryCompleted,
                preferLocalOnDeviceModel = preferLocalOnDeviceModel,
                localInferenceTuningProvider = localInferenceTuningProvider,
                allowExternalNetwork = allowExternalNetwork,
            ),
        )
    }

    /** Detaches all NOSIH hooks and restores default no-op behavior (useful in unit tests). */
    fun detach() {
        state.set(Attachment())
    }

    /** Evaluates [preferLocalOnDeviceModel] safely without propagating host exceptions. */
    fun shouldPreferLocalModel(): Boolean {
        val current = state.get()
        if (!current.attached) return false
        return runCatching { current.preferLocalOnDeviceModel() }.getOrDefault(false)
    }

    /**
     * Returns `true` when NOSIH is in `FULLY_OFFLINE` mode (`allowExternalNetwork` returned `false`).
     * Fails closed (`true`) if the attached host callback throws unexpectedly.
     */
    fun isFullyOffline(): Boolean {
        val current = state.get()
        if (!current.attached) return false
        return !runCatching { current.allowExternalNetwork() }.getOrDefault(false)
    }

    /** True when [url] targets a loopback host (`127.0.0.1`, `localhost`, or `::1`). */
    fun isLoopbackUrl(url: String?): Boolean {
        val trimmed = url?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        val host = runCatching {
            val candidate = if ("://" in trimmed) trimmed else "http://$trimmed"
            URI(candidate).host
        }.getOrNull()?.removePrefix("[")?.removeSuffix("]") ?: return false
        return host == "127.0.0.1" || host.equals("localhost", ignoreCase = true) || host == "::1"
    }

    /**
     * True when outbound network access to [url] must be blocked (`FULLY_OFFLINE` mode).
     * Loopback endpoints (`127.0.0.1`, `localhost`, `::1`) remain permitted for local IPC/LLM servers.
     */
    fun isExternalNetworkBlocked(url: String? = null): Boolean {
        if (!isFullyOffline()) return false
        if (url != null && isLoopbackUrl(url)) return false
        return true
    }

    /**
     * True when calling an external cloud AI API at [url] must be blocked (`LOCAL_ONLY` or
     * `FULLY_OFFLINE` mode). Loopback local inference endpoints remain permitted.
     */
    fun isExternalAiBlocked(url: String? = null): Boolean {
        if (url != null && isLoopbackUrl(url)) return false
        return isFullyOffline() || shouldPreferLocalModel()
    }

    /** Resolves NOSIH's on-device [ChatModel] safely for [role] and [session]. */
    fun resolveLocalModel(role: ModelRole, session: ModelSession): ChatModel? {
        val provider = state.get().localChatModelProvider ?: return null
        return runCatching { provider(role, session) }.getOrNull()
    }

    /** Returns NOSIH's current [LocalInferenceTuningSnapshot] safely, or `null` if unattached/unset. */
    fun resolveLocalInferenceTuning(): LocalInferenceTuningSnapshot? {
        val provider = state.get().localInferenceTuningProvider ?: return null
        return runCatching { provider() }.getOrNull()
    }

    /**
     * True when an on-device LLM is actively resident/prioritized via this bridge, allowing
     * co-resident subsystems (Sherpa-ONNX ASR, screenshot capture scaling) to avoid CPU thread
     * contention and RAM pressure.
     */
    fun isLocalLlmResident(): Boolean {
        val current = state.get()
        if (!current.attached) return false
        if (current.localInferenceTuningProvider != null) return true
        return current.localChatModelProvider != null &&
            runCatching { current.preferLocalOnDeviceModel() }.getOrDefault(false)
    }

    /** Returns NOSIH's current [ExternalAgentTool] list safely, or an empty list if unattached. */
    fun externalTools(): List<ExternalAgentTool> {
        val provider = state.get().externalToolsProvider ?: return emptyList()
        return runCatching { provider() }.getOrDefault(emptyList())
    }

    /** Returns NOSIH's optional prompt sections for its external tools, or an empty list. */
    fun externalPromptSections(): List<String> {
        val provider = state.get().externalPromptSectionsProvider ?: return emptyList()
        return runCatching { provider() }.getOrDefault(emptyList())
    }

    /**
     * Checks whether automation on [packageName] for [action] is permitted by NOSIH's
     * `PrivacyGuardian`. Returns a non-null block reason when denied, or `null` when allowed.
     */
    fun checkAppAutomationAllowed(packageName: String, action: String): String? {
        val guard = state.get().privacyAppGuard ?: return null
        if (packageName.isBlank()) return null
        return try {
            guard(packageName, action)?.takeIf { it.isNotBlank() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // Fail closed if the privacy guard callback throws unexpectedly.
            "Privacy guard check failed"
        }
    }

    /** Forwards a completed task trajectory into NOSIH safely without interrupting teardown. */
    fun notifyTaskTrajectoryCompleted(
        goal: String,
        finalAnswer: String?,
        succeeded: Boolean,
        stepsJson: String,
    ) {
        val callback = state.get().onTaskTrajectoryCompleted ?: return
        runCatching { callback(goal, finalAnswer, succeeded, stepsJson) }
    }
}

/**
 * Fail-closed [ScreenPort] decorator that enforces [NosihAgentBridge.privacyAppGuard] across all
 * screen reads, diagnostics, wait/event streams, handoffs, target-package launches/shares, and
 * foreground UI interactions, throwing [AppAccessDenied] with code `"app_blocked"` so
 * `:nosih-core`'s `ActionExecutor` and `AgentLoop` surface a structured non-fatal refusal.
 *
 * Snapshot checks inspect [ScreenSnapshot.packageName], [ScreenSnapshot.unreadableApp],
 * [ScreenSnapshot.opened], and every `"application"` entry in [ScreenSnapshot.windows]; event
 * listeners verify both target filters and emitted [ScreenEvent.packageName] payloads so blocked
 * apps cannot leak via wildcard notification or window subscriptions.
 *
 * When [NosihAgentBridge.privacyAppGuard] is `null`, every call passes straight through to [inner]
 * with zero IPC or allocation overhead.
 */
class NosihPrivacyGuardedScreenPort(
    private val inner: ScreenPort,
    private val foregroundPackages: suspend () -> List<String?>,
) : ScreenPort by inner {

    private fun enforcePackage(packageName: String?, action: String) {
        val pkg = packageName?.takeIf { it.isNotBlank() } ?: return
        if (NosihAgentBridge.checkAppAutomationAllowed(pkg, action) != null) {
            throw AppAccessDenied("app_blocked", pkg)
        }
    }

    private suspend fun enforceForeground(action: String) {
        if (NosihAgentBridge.privacyAppGuard == null) return
        for (pkg in foregroundPackages()) {
            enforcePackage(pkg, action)
        }
    }

    private fun enforceSnapshot(snap: ScreenSnapshot, action: String): ScreenSnapshot {
        if (NosihAgentBridge.privacyAppGuard == null) return snap
        enforcePackage(snap.packageName, action)
        enforcePackage(snap.unreadableApp, action)
        enforcePackage(snap.opened?.packageName, action)
        for (window in snap.windows) {
            enforcePackage(window.packageName, action)
        }
        return snap
    }

    override suspend fun checkAppAccess() {
        inner.checkAppAccess()
        enforceForeground("check_app_access")
    }

    override suspend fun snapshot(): ScreenSnapshot {
        enforceForeground("read_screen")
        return enforceSnapshot(inner.snapshot(), "read_screen")
    }

    override suspend fun peek(): ScreenSnapshot {
        enforceForeground("read_screen")
        return enforceSnapshot(inner.peek(), "read_screen")
    }

    override suspend fun screenshotPng(): ByteArray? {
        enforceForeground("read_screen")
        val png = inner.screenshotPng()
        enforceForeground("read_screen")
        return png
    }

    override suspend fun readVisibleText(): List<VisibleTextLine>? {
        enforceForeground("read_screen")
        val lines = inner.readVisibleText()
        enforceForeground("read_screen")
        return lines
    }

    override suspend fun frameGrid(): FrameGrid? {
        enforceForeground("read_screen")
        val grid = inner.frameGrid()
        enforceForeground("read_screen")
        return grid
    }

    override suspend fun skipScan(thorough: Boolean, ids: List<String>): SkipScan? {
        enforceForeground("read_screen")
        val result = inner.skipScan(thorough, ids)
        enforcePackage(result?.packageName, "read_screen")
        enforceForeground("read_screen")
        return result
    }

    override suspend fun pageContent(cap: Int): Int? {
        enforceForeground("read_screen")
        val count = inner.pageContent(cap)
        enforceForeground("read_screen")
        return count
    }

    override suspend fun isProtected(): Boolean {
        enforceForeground("read_screen")
        val protected = inner.isProtected()
        enforceForeground("read_screen")
        return protected
    }

    override suspend fun checkScreen(): ScreenCheck? {
        enforceForeground("read_screen")
        val check = inner.checkScreen()
        enforceForeground("read_screen")
        return check
    }

    override suspend fun takeUserApp(): ActionResult {
        enforceForeground("take_user_app")
        val result = inner.takeUserApp()
        enforceForeground("take_user_app")
        return result
    }

    override suspend fun waitStable(timeoutMs: Long): Boolean {
        enforceForeground("read_screen")
        val stable = inner.waitStable(timeoutMs)
        enforceForeground("read_screen")
        return stable
    }

    override suspend fun awaitChange(timeoutMs: Long): Boolean {
        enforceForeground("read_screen")
        val changed = inner.awaitChange(timeoutMs)
        enforceForeground("read_screen")
        return changed
    }

    override suspend fun waitFor(condition: String, value: String?, timeoutMs: Long): Boolean {
        enforceForeground("read_screen")
        val matched = inner.waitFor(condition, value, timeoutMs)
        enforceForeground("read_screen")
        return matched
    }

    override suspend fun openApp(packageName: String, cold: Boolean): ActionResult {
        enforcePackage(packageName, "open_app")
        return inner.openApp(packageName, cold)
    }

    override suspend fun openAppCopy(packageName: String, userId: Int, cold: Boolean): ActionResult {
        enforcePackage(packageName, "open_app_copy")
        return inner.openAppCopy(packageName, userId, cold)
    }

    override suspend fun shareText(packageName: String, text: String): ActionResult {
        enforcePackage(packageName, "share_text")
        return inner.shareText(packageName, text)
    }

    override suspend fun shareAudio(packageName: String, path: String, text: String?): ActionResult {
        enforcePackage(packageName, "share_audio")
        return inner.shareAudio(packageName, path, text)
    }

    override suspend fun shareImage(packageName: String, path: String, text: String?): ActionResult {
        enforcePackage(packageName, "share_image")
        return inner.shareImage(packageName, path, text)
    }

    override suspend fun shareVideo(packageName: String, path: String, text: String?): ActionResult {
        enforcePackage(packageName, "share_video")
        return inner.shareVideo(packageName, path, text)
    }

    override suspend fun openLink(action: String?, uri: String?, packageName: String?): ActionResult {
        enforcePackage(packageName, "open_link")
        enforceForeground("open_link")
        if (NosihAgentBridge.privacyAppGuard != null && !uri.isNullOrBlank()) {
            val trimmed = uri.trim()
            val scheme = trimmed.substringBefore(':', missingDelimiterValue = "").lowercase()
            if (scheme == "intent") {
                val embeddedPkg = INTENT_PACKAGE_REGEX.find(trimmed)?.groupValues?.get(1)
                enforcePackage(embeddedPkg, "open_link")
                val embeddedScheme = INTENT_SCHEME_REGEX.find(trimmed)?.groupValues?.get(1)?.lowercase()
                if (embeddedScheme != null && embeddedScheme in PAYMENT_URI_SCHEMES && packageName.isNullOrBlank() && embeddedPkg.isNullOrBlank()) {
                    throw AppAccessDenied("app_blocked", embeddedScheme)
                }
            } else if (scheme in PAYMENT_URI_SCHEMES && packageName.isNullOrBlank()) {
                throw AppAccessDenied("app_blocked", scheme)
            }
        }
        return inner.openLink(action, uri, packageName)
    }

    override suspend fun systemAction(action: SystemAction): SystemActionResult {
        enforceForeground("system_action")
        val result = inner.systemAction(action)
        enforceForeground("system_action")
        return result
    }

    override suspend fun bulkCalendarInsert(events: List<SystemAction.AddCalendarEvent>): SystemActionResult {
        enforceForeground("bulk_calendar_insert")
        return inner.bulkCalendarInsert(events)
    }

    override suspend fun systemCommand(command: String): SystemCommandResult? {
        enforceForeground("system_command")
        return inner.systemCommand(command)
    }

    override suspend fun presentToUser(): ActionResult {
        enforceForeground("present_to_user")
        return inner.presentToUser()
    }

    override fun uiChanges(): Flow<Unit> = inner.uiChanges()
        .onStart { enforceForeground("read_screen") }
        .onEach { enforceForeground("read_screen") }

    override suspend fun awaitAppFree(packageName: String, userId: Int?, timeoutMs: Long): AppWait {
        enforcePackage(packageName, "await_app_free")
        return inner.awaitAppFree(packageName, userId, timeoutMs)
    }

    override suspend fun tapRef(ref: String, snapshotId: String): ActionResult {
        enforceForeground("tap")
        return inner.tapRef(ref, snapshotId)
    }

    override suspend fun tapXY(x: Int, y: Int): ActionResult {
        enforceForeground("tap")
        return inner.tapXY(x, y)
    }

    override suspend fun doubleTapRef(ref: String, snapshotId: String): ActionResult {
        enforceForeground("double_tap")
        return inner.doubleTapRef(ref, snapshotId)
    }

    override suspend fun doubleTapXY(x: Int, y: Int): ActionResult {
        enforceForeground("double_tap")
        return inner.doubleTapXY(x, y)
    }

    override suspend fun longPressRef(ref: String, snapshotId: String, holdMs: Long): ActionResult {
        enforceForeground("long_press")
        return inner.longPressRef(ref, snapshotId, holdMs)
    }

    override suspend fun longPressXY(x: Int, y: Int, holdMs: Long): ActionResult {
        enforceForeground("long_press")
        return inner.longPressXY(x, y, holdMs)
    }

    override suspend fun typeText(ref: String?, snapshotId: String?, text: String): ActionResult {
        enforceForeground("type_text")
        return inner.typeText(ref, snapshotId, text)
    }

    override suspend fun clearText(ref: String?, snapshotId: String?): ActionResult {
        enforceForeground("clear_text")
        return inner.clearText(ref, snapshotId)
    }

    override suspend fun typeAt(x: Int, y: Int, text: String): ActionResult {
        enforceForeground("type_text")
        return inner.typeAt(x, y, text)
    }

    override suspend fun clearAt(x: Int, y: Int): ActionResult {
        enforceForeground("clear_text")
        return inner.clearAt(x, y)
    }

    override suspend fun scroll(ref: String?, snapshotId: String?, down: Boolean): ActionResult {
        enforceForeground("scroll")
        return inner.scroll(ref, snapshotId, down)
    }

    override suspend fun swipe(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Long): ActionResult {
        enforceForeground("swipe")
        return inner.swipe(x1, y1, x2, y2, durationMs)
    }

    override suspend fun gesture(paths: List<List<Pair<Int, Int>>>, durationMs: Long): ActionResult {
        enforceForeground("gesture")
        return inner.gesture(paths, durationMs)
    }

    override suspend fun idleScroll(fraction: Double): Boolean {
        enforceForeground("scroll")
        return inner.idleScroll(fraction)
    }

    override suspend fun back(): ActionResult {
        enforceForeground("back")
        return inner.back()
    }

    override suspend fun pressKey(keyCode: Int): ActionResult {
        enforceForeground("press_key")
        return inner.pressKey(keyCode)
    }

    override suspend fun clickSkip(key: Int): Boolean {
        enforceForeground("tap")
        return inner.clickSkip(key)
    }

    override suspend fun tapSkip(x: Int, y: Int): Boolean {
        enforceForeground("tap")
        return inner.tapSkip(x, y)
    }

    override suspend fun nextEvent(kind: String, packageName: String?, timeoutMs: Long): ScreenEvent? {
        enforcePackage(packageName, "read_screen")
        enforceForeground("read_screen")
        val event = inner.nextEvent(kind, packageName, timeoutMs)
        enforcePackage(event?.packageName, "read_screen")
        return event
    }

    override suspend fun watchEvents(kind: String, packageName: String?, durationMs: Long, maxEvents: Int): List<ScreenEvent> {
        enforcePackage(packageName, "read_screen")
        enforceForeground("read_screen")
        val events = inner.watchEvents(kind, packageName, durationMs, maxEvents)
        if (NosihAgentBridge.privacyAppGuard != null) {
            for (event in events) {
                enforcePackage(event.packageName, "read_screen")
            }
        }
        return events
    }

    override suspend fun setWheel(ref: String, snapshotId: String, value: String): WheelOutcome {
        enforceForeground("set_wheel")
        return inner.setWheel(ref, snapshotId, value)
    }

    private companion object {
        val PAYMENT_URI_SCHEMES = setOf(
            "upi", "tez", "phonepe", "paytmmp", "gpay", "bhim",
            "cred", "mobikwik", "amazonpay", "freecharge", "payzapp",
        )
        val INTENT_PACKAGE_REGEX = Regex(";package=([^;\\s]+)")
        val INTENT_SCHEME_REGEX = Regex(";scheme=([^;\\s]+)")
    }
}
