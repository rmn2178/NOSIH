package com.nosih.takeover

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import com.nosih.agent.ActionRiskLevel
import com.nosih.agent.AgentActionPolicy
import com.nosih.agent.AgentActionRequest
import com.nosih.agent.AutonomyMode
import com.nosih.agent.PolicyDecisionKind
import com.nosih.core.action.ActionRisk
import com.nosih.core.action.Approval
import com.nosih.core.action.ApprovalPolicy
import com.nosih.core.action.ConfirmChoice
import com.nosih.core.action.Risk
import com.nosih.core.run.RunProvenance
import com.nosih.core.safety.gate.ConfirmationGate
import com.nosih.core.safety.gate.ConfirmationRequest
import com.nosih.core.safety.gate.DeclareResult
import com.nosih.core.safety.gate.IrrevAction
import com.nosih.core.safety.gate.Irreversible
import com.nosih.core.safety.gate.IrreversibleDetector
import com.nosih.core.safety.gate.Permit
import com.nosih.core.screen.uistate.ScreenSnapshot
import com.nosih.core.tool.HandBack
import com.nosih.core.tool.HandBackOutcome
import com.nosih.privacy.PrivacyGuardian
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import java.util.LinkedHashMap
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/**
 * Execution safety mode for NOSIH background automation.
 *
 * - [ASK_BEFORE_SENSITIVE]: Default safe mode — asks before payments, OTP/login, sends, deletes,
 *   and sensitive account actions while letting low-risk navigation proceed.
 * - [AUTONOMOUS]: Allows routine non-payment actions automatically, but STILL enforces hard
 *   human takeover for payments/UPI, OTP/2FA/captcha, and blocked privacy apps.
 * - [STRICT_ASK_ALL]: Requires explicit user approval before every mutating or external action.
 */
enum class ExecutionSafetyMode {
    ASK_BEFORE_SENSITIVE,
    AUTONOMOUS,
    STRICT_ASK_ALL,
}

/** High-level risk category shown to the user on confirmation and takeover cards. */
enum class TakeoverRiskCategory(val displayLabel: String) {
    PAYMENT_OR_UPI("Payment / UPI"),
    OTP_OR_LOGIN("OTP / Sign-In"),
    IRREVERSIBLE_SEND("Send / Publish"),
    IRREVERSIBLE_DELETE("Delete / Reset"),
    ACCOUNT_OR_SYSTEM("Account / Security"),
    PRIVACY_PROTECTED_APP("Protected App"),
    UNTRUSTED_CONTENT("External Prompt Guard"),
    GENERAL_CONFIRMATION("Action Confirmation"),
}

/**
 * Active interaction waiting on the human user while a background task is suspended.
 */
sealed interface PendingInteraction {
    val requestId: String
    val taskId: String
    val goal: String
    val reason: String
    val riskCategory: TakeoverRiskCategory
    val targetPackage: String?
    val targetAppLabel: String
    val createdAtMs: Long
    val timeoutMs: Long

    /** Quick decision card: Approve Once, Approve for Task (if allowed), or Deny. */
    data class PendingApproval(
        override val requestId: String,
        override val taskId: String,
        override val goal: String,
        override val reason: String,
        override val riskCategory: TakeoverRiskCategory,
        override val targetPackage: String?,
        override val targetAppLabel: String,
        val actionSummary: String,
        val confirmationRequest: ConfirmationRequest,
        val allowTaskWide: Boolean,
        val amount: String? = confirmationRequest.amount,
        override val createdAtMs: Long = System.currentTimeMillis(),
        override val timeoutMs: Long = HumanTakeoverController.DEFAULT_APPROVAL_TIMEOUT_MS,
    ) : PendingInteraction

    /** Full human takeover card: open target app, complete step manually, then hand back to NOSIH. */
    data class PendingTakeover(
        override val requestId: String,
        override val taskId: String,
        override val goal: String,
        override val reason: String,
        val takeoverCode: String,
        override val riskCategory: TakeoverRiskCategory,
        override val targetPackage: String?,
        override val targetAppLabel: String,
        val instructions: String,
        val item: String? = null,
        val amount: String? = null,
        val address: String? = null,
        val userOpenedApp: Boolean = false,
        override val createdAtMs: Long = System.currentTimeMillis(),
        override val timeoutMs: Long = HumanTakeoverController.DEFAULT_TAKEOVER_TIMEOUT_MS,
    ) : PendingInteraction
}

/** Emitted whenever a confirmation or takeover starts, updates, or resolves (consumed by notifications/UI). */
sealed interface TakeoverEvent {
    data class Requested(val interaction: PendingInteraction) : TakeoverEvent
    data class ApprovalResolved(val requestId: String, val taskId: String, val choice: ConfirmChoice) : TakeoverEvent
    data class TakeoverResolved(val requestId: String, val taskId: String, val handBack: HandBack) : TakeoverEvent
}

/** Result of evaluating a proposed agent action before executing it. */
sealed interface SafetyEvaluation {
    data object Allow : SafetyEvaluation
    data class RequireApproval(
        val riskCategory: TakeoverRiskCategory,
        val reason: String,
        val confirmationRequest: ConfirmationRequest,
        val allowTaskWide: Boolean,
    ) : SafetyEvaluation

    data class RequireTakeover(
        val riskCategory: TakeoverRiskCategory,
        val takeoverCode: String,
        val reason: String,
        val instructions: String,
        val item: String? = null,
        val amount: String? = null,
        val address: String? = null,
    ) : SafetyEvaluation
}

/**
 * Counts user interaction events and elapsed hand-over duration while the human operates a target app.
 *
 * NOSIH handover activity counter tracking human input events during takeover.
 */
class HandoverActivityCounter {
    private val inputEvents = AtomicInteger(0)
    @Volatile private var startedElapsedMs: Long = 0L
    @Volatile private var tracking: Boolean = false
    @Volatile private var lastObservedScreen: String? = null

    fun start() {
        inputEvents.set(0)
        startedElapsedMs = SystemClock.elapsedRealtime()
        lastObservedScreen = null
        tracking = true
    }

    fun recordUserInput(screenHint: String? = null) {
        if (!tracking) return
        inputEvents.incrementAndGet()
        if (!screenHint.isNullOrBlank()) {
            lastObservedScreen = screenHint
        }
    }

    fun snapshotAndStop(): Triple<Long, Int, String?> {
        val elapsed = if (startedElapsedMs > 0L) {
            (SystemClock.elapsedRealtime() - startedElapsedMs).coerceAtLeast(0L)
        } else {
            0L
        }
        val count = inputEvents.get()
        val stoppedAt = lastObservedScreen
        tracking = false
        startedElapsedMs = 0L
        return Triple(elapsed, count, stoppedAt)
    }

    /** Captures current handover metrics without stopping tracking (used while sibling takeovers remain active). */
    fun snapshot(): Triple<Long, Int, String?> {
        val elapsed = if (tracking && startedElapsedMs > 0L) {
            (SystemClock.elapsedRealtime() - startedElapsedMs).coerceAtLeast(0L)
        } else {
            0L
        }
        return Triple(elapsed, inputEvents.get(), lastObservedScreen)
    }

    fun currentDurationMs(): Long =
        if (!tracking || startedElapsedMs <= 0L) 0L
        else (SystemClock.elapsedRealtime() - startedElapsedMs).coerceAtLeast(0L)

    fun currentInputCount(): Int = inputEvents.get()
}

/**
 * Central coordinator for human-in-the-loop approvals and interactive human takeover.
 *
 * Unifies:
 * - NOSIH Takeover & HandoverActivityCounter
 * - `:nosih-core`'s [ConfirmationGate], [IrreversibleDetector], [ApprovalPolicy], [HandBack]
 * - NOSIH's [AgentActionPolicy] & [PrivacyGuardian]
 * - Explicit [ExecutionSafetyMode] (`ASK_BEFORE_SENSITIVE`, `AUTONOMOUS`, `STRICT_ASK_ALL`)
 */
class HumanTakeoverController(
    context: Context,
    private val actionPolicy: AgentActionPolicy,
    private val privacyGuardian: PrivacyGuardian,
    private val onTakeoverActiveChanged: (Boolean) -> Unit = {},
) {
    private val appContext = context.applicationContext
    private val gateLock = Any()
    private val confirmationGates = HashMap<String, ConfirmationGate>()
    private val pendingLock = Any()
    private val pendingQueue = LinkedHashMap<String, PendingInteraction>()
    private val approvalDeferreds = HashMap<String, CompletableDeferred<ConfirmChoice>>()
    private val takeoverDeferreds = HashMap<String, CompletableDeferred<HandBack>>()
    private val activeTakeoverIds = HashSet<String>()
    val handoverCounter = HandoverActivityCounter()

    private fun gateForTask(taskId: String?): ConfirmationGate {
        val key = taskId?.takeIf { it.isNotBlank() } ?: DEFAULT_TASK_ID
        return confirmationGates.getOrPut(key) { ConfirmationGate() }
    }

    private val _safetyMode = MutableStateFlow(
        when (actionPolicy.mode.value) {
            AutonomyMode.ASK -> ExecutionSafetyMode.ASK_BEFORE_SENSITIVE
            AutonomyMode.AUTONOMOUS -> ExecutionSafetyMode.AUTONOMOUS
        },
    )
    val safetyMode: StateFlow<ExecutionSafetyMode> = _safetyMode.asStateFlow()

    private val _pendingInteraction = MutableStateFlow<PendingInteraction?>(null)
    val pendingInteraction: StateFlow<PendingInteraction?> = _pendingInteraction.asStateFlow()

    private val _pendingInteractions = MutableStateFlow<List<PendingInteraction>>(emptyList())
    val pendingInteractions: StateFlow<List<PendingInteraction>> = _pendingInteractions.asStateFlow()

    private val _events = MutableSharedFlow<TakeoverEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<TakeoverEvent> = _events.asSharedFlow()

    private fun publishHeadLocked() {
        val snapshot = pendingQueue.values.toList()
        _pendingInteractions.value = snapshot
        _pendingInteraction.value = snapshot.firstOrNull()
    }

    /** Looks up a specific pending interaction by [requestId], or returns the queue head when null/blank. */
    fun findPending(requestId: String?): PendingInteraction? = synchronized(pendingLock) {
        if (!requestId.isNullOrBlank()) {
            pendingQueue[requestId]
        } else {
            pendingQueue.values.firstOrNull()
        }
    }

    /** Returns the first pending approval or takeover interaction belonging to [taskId]. */
    fun findPendingForTask(taskId: String): PendingInteraction? = synchronized(pendingLock) {
        pendingQueue.values.firstOrNull { it.taskId == taskId }
    }

    init {
        activeController = this
    }

    /** Updates safety mode and syncs NOSIH's underlying [AgentActionPolicy]. */
    fun setSafetyMode(mode: ExecutionSafetyMode) {
        _safetyMode.value = mode
        val policyMode = when (mode) {
            ExecutionSafetyMode.AUTONOMOUS -> AutonomyMode.AUTONOMOUS
            ExecutionSafetyMode.ASK_BEFORE_SENSITIVE,
            ExecutionSafetyMode.STRICT_ASK_ALL,
            -> AutonomyMode.ASK
        }
        actionPolicy.setMode(policyMode)
    }

    /** Resets per-task confirmation grants scoped to [taskId] (or default scope when null). */
    fun resetForTask(taskId: String? = null) {
        synchronized(gateLock) {
            val key = taskId?.takeIf { it.isNotBlank() }
            if (key != null) {
                confirmationGates.remove(key)?.reset()
            } else {
                confirmationGates[DEFAULT_TASK_ID]?.reset()
            }
        }
    }

    /**
     * Evaluates a proposed agent action against PrivacyGuardian, AgentActionPolicy,
     * `:nosih-core`'s IrreversibleDetector + ConfirmationGate + ApprovalPolicy, and the active
     * [ExecutionSafetyMode].
     */
    fun evaluateAction(
        actionName: String,
        targetPackage: String?,
        description: String,
        targetLabel: String = "",
        content: String = "",
        amount: String? = null,
        screen: ScreenSnapshot? = null,
        triggeredFromUntrustedContent: Boolean = false,
        provenance: RunProvenance = RunProvenance(),
        stepIndex: Int = 0,
        taskId: String? = null,
    ): SafetyEvaluation {
        val pkg = targetPackage?.trim().orEmpty()
        val combinedText = "$actionName $description $targetLabel $content".lowercase()

        // 1. Hard privacy / blocked UI control check via PrivacyGuardian.
        if (pkg.isNotEmpty()) {
            val rule = privacyGuardian.queryRule(pkg)
            if (rule != null && !rule.allowUiControl) {
                return SafetyEvaluation.RequireTakeover(
                    riskCategory = TakeoverRiskCategory.PRIVACY_PROTECTED_APP,
                    takeoverCode = "access_blocked",
                    reason = "UI control is disabled for ${resolveAppLabel(pkg)} in Privacy Guardian.",
                    instructions = "Open ${resolveAppLabel(pkg)} and complete this step manually, then hand control back to NOSIH.",
                )
            }
        }

        // 2. Payment / UPI / Checkout detection (ALWAYS requires human takeover — never auto-approved).
        val paymentHitFromScreen = screen?.let { IrreversibleDetector.paymentPage(it) }
        val hasPayable = screen?.let { IrreversibleDetector.hasPayableAmount(it) } == true
        val matchedIrrev = IrreversibleDetector.matchName(targetLabel.ifBlank { actionName }, screen)
        val isProtectedFinanceApp = pkg.isNotEmpty() && pkg in PrivacyGuardian.DEFAULT_BLOCKED_LEARNING_PACKAGES
        val mentionsPayment = PAYMENT_KEYWORDS.any { it in combinedText } ||
            matchedIrrev == IrrevAction.pay ||
            paymentHitFromScreen != null ||
            (hasPayable && matchedIrrev == IrrevAction.order)

        if (mentionsPayment || (isProtectedFinanceApp && !isReadOnlyAction(actionName))) {
            val detail = paymentHitFromScreen ?: amount?.let { "Amount: $it" } ?: description
            return SafetyEvaluation.RequireTakeover(
                riskCategory = TakeoverRiskCategory.PAYMENT_OR_UPI,
                takeoverCode = "payment",
                reason = "Payment, UPI, or financial checkout always requires your direct confirmation.",
                instructions = "Review the payment details in ${resolveAppLabel(pkg)} and complete the checkout yourself.",
                item = targetLabel.ifBlank { detail }.take(120),
                amount = amount,
            )
        }

        // 3. OTP / 2FA / Login / Captcha detection (ALWAYS requires human takeover).
        if (AUTH_KEYWORDS.any { it in combinedText }) {
            val code = if ("captcha" in combinedText) "captcha" else "login"
            return SafetyEvaluation.RequireTakeover(
                riskCategory = TakeoverRiskCategory.OTP_OR_LOGIN,
                takeoverCode = code,
                reason = "Sign-in, OTP, biometric, or captcha verification requires human input.",
                instructions = "Complete verification in ${resolveAppLabel(pkg)}, then tap Done — Resume NOSIH.",
            )
        }

        // 4. NOSIH AgentActionPolicy evaluation.
        val policyRequest = AgentActionRequest(
            actionName = actionName,
            targetPackage = targetPackage,
            description = description,
            triggeredFromUntrustedContent = triggeredFromUntrustedContent,
        )
        val policyDecision = actionPolicy.evaluate(policyRequest)

        if (policyDecision.kind == PolicyDecisionKind.BLOCK_USER_TAKEOVER_REQUIRED) {
            return SafetyEvaluation.RequireTakeover(
                riskCategory = mapPolicyRisk(policyDecision.risk, triggeredFromUntrustedContent),
                takeoverCode = if (policyDecision.risk == ActionRiskLevel.FINANCIAL_OR_PAYMENT) "payment" else "decision",
                reason = policyDecision.reason,
                instructions = "Review and complete this sensitive action directly in ${resolveAppLabel(pkg)}.",
                amount = amount,
            )
        }

        // 5. Core IrreversibleDetector + ConfirmationGate check.
        val irrevAction = matchedIrrev ?: inferIrrevAction(combinedText, policyDecision.risk)
        if (irrevAction != null) {
            val confirmationReq = ConfirmationRequest(
                action = irrevAction,
                target = targetLabel.ifBlank { actionName }.take(200),
                content = content.ifBlank { description }.take(200),
                amount = amount,
                app = pkg.ifBlank { "com.nosih.ai" },
            )
            val alreadyPermitted = synchronized(gateLock) {
                val gate = gateForTask(taskId)
                gate.allowsForTask(confirmationReq) ||
                    gate.permits(
                        hit = Irreversible(irrevAction, targetLabel.ifBlank { actionName }),
                        screen = screen,
                        step = stepIndex,
                        typing = content.takeIf { it.isNotBlank() },
                    ) is Permit.Allowed
            }
            if (alreadyPermitted) {
                return SafetyEvaluation.Allow
            }

            val coreRisk = Risk(
                level = when (irrevAction) {
                    IrrevAction.delete, IrrevAction.order, IrrevAction.pay -> ActionRisk.Irreversible
                    IrrevAction.send, IrrevAction.submit, IrrevAction.other -> ActionRisk.External
                },
                payment = false,
                ask = confirmationReq,
            )
            val coreApproval = ApprovalPolicy.decide(coreRisk, provenance)

            val requiresAsk = when (_safetyMode.value) {
                ExecutionSafetyMode.STRICT_ASK_ALL -> true
                ExecutionSafetyMode.ASK_BEFORE_SENSITIVE ->
                    coreApproval is Approval.Ask ||
                        policyDecision.kind == PolicyDecisionKind.REQUIRE_USER_CONFIRMATION ||
                        irrevAction in setOf(IrrevAction.delete, IrrevAction.order, IrrevAction.send)
                ExecutionSafetyMode.AUTONOMOUS ->
                    triggeredFromUntrustedContent ||
                        irrevAction == IrrevAction.delete ||
                        irrevAction == IrrevAction.order
            }

            if (requiresAsk) {
                val category = when {
                    triggeredFromUntrustedContent -> TakeoverRiskCategory.UNTRUSTED_CONTENT
                    irrevAction == IrrevAction.delete -> TakeoverRiskCategory.IRREVERSIBLE_DELETE
                    irrevAction == IrrevAction.send -> TakeoverRiskCategory.IRREVERSIBLE_SEND
                    irrevAction == IrrevAction.order -> TakeoverRiskCategory.PAYMENT_OR_UPI
                    else -> mapPolicyRisk(policyDecision.risk, false)
                }
                val allowTaskWide = !triggeredFromUntrustedContent &&
                    irrevAction != IrrevAction.delete &&
                    irrevAction != IrrevAction.order
                return SafetyEvaluation.RequireApproval(
                    riskCategory = category,
                    reason = policyDecision.reason.ifBlank { "Confirm ${irrevAction.name} action before NOSIH proceeds." },
                    confirmationRequest = confirmationReq,
                    allowTaskWide = allowTaskWide,
                )
            }
        }

        // 6. Strict ask-all catches remaining mutating actions.
        if (_safetyMode.value == ExecutionSafetyMode.STRICT_ASK_ALL && !isReadOnlyAction(actionName)) {
            val confirmationReq = ConfirmationRequest(
                action = IrrevAction.other,
                target = targetLabel.ifBlank { actionName }.take(200),
                content = description.take(200),
                amount = amount,
                app = pkg.ifBlank { "com.nosih.ai" },
            )
            return SafetyEvaluation.RequireApproval(
                riskCategory = TakeoverRiskCategory.GENERAL_CONFIRMATION,
                reason = "Strict confirmation mode is enabled — approve this step to continue.",
                confirmationRequest = confirmationReq,
                allowTaskWide = true,
            )
        }

        if (policyDecision.kind == PolicyDecisionKind.REQUIRE_USER_CONFIRMATION) {
            val confirmationReq = ConfirmationRequest(
                action = IrrevAction.submit,
                target = targetLabel.ifBlank { actionName }.take(200),
                content = description.take(200),
                amount = amount,
                app = pkg.ifBlank { "com.nosih.ai" },
            )
            return SafetyEvaluation.RequireApproval(
                riskCategory = mapPolicyRisk(policyDecision.risk, triggeredFromUntrustedContent),
                reason = policyDecision.reason,
                confirmationRequest = confirmationReq,
                allowTaskWide = !triggeredFromUntrustedContent,
            )
        }

        return SafetyEvaluation.Allow
    }

    /**
     * Suspends the calling background agent until the user approves or denies the action
     * (or until [timeoutMs] expires, which defaults safely to [ConfirmChoice.Deny]).
     */
    suspend fun requestApproval(
        taskId: String,
        goal: String,
        riskCategory: TakeoverRiskCategory,
        reason: String,
        request: ConfirmationRequest,
        allowTaskWide: Boolean = false,
        stepIndex: Int = 0,
        timeoutMs: Long = DEFAULT_APPROVAL_TIMEOUT_MS,
    ): ConfirmChoice {
        synchronized(gateLock) {
            val gate = gateForTask(taskId)
            if (gate.allowsForTask(request)) {
                return ConfirmChoice.Task
            }
            val declared = gate.declare(request, request.app, taskWide = allowTaskWide)
            if (declared == DeclareResult.Declined || declared == DeclareResult.Unsupported) {
                return ConfirmChoice.Deny
            }
        }

        val requestId = "appr_${UUID.randomUUID().toString().take(8)}"
        val pending = PendingInteraction.PendingApproval(
            requestId = requestId,
            taskId = taskId,
            goal = goal,
            reason = reason,
            riskCategory = riskCategory,
            targetPackage = request.app.takeIf { it.isNotBlank() },
            targetAppLabel = resolveAppLabel(request.app),
            actionSummary = "${request.action.name.uppercase()}: ${request.target}" +
                request.content.takeIf { it.isNotBlank() }?.let { " — $it" }.orEmpty(),
            confirmationRequest = request,
            allowTaskWide = allowTaskWide,
            timeoutMs = timeoutMs,
        )

        val deferred = CompletableDeferred<ConfirmChoice>()
        synchronized(pendingLock) {
            approvalDeferreds[requestId] = deferred
            pendingQueue[requestId] = pending
            publishHeadLocked()
        }
        _events.tryEmit(TakeoverEvent.Requested(pending))

        val choice = try {
            withTimeoutOrNull(timeoutMs) { deferred.await() } ?: ConfirmChoice.Deny
        } finally {
            synchronized(pendingLock) {
                approvalDeferreds.remove(requestId)
                pendingQueue.remove(requestId)
                publishHeadLocked()
            }
        }

        synchronized(gateLock) {
            gateForTask(taskId).decide(choice, stepIndex)
        }
        _events.tryEmit(TakeoverEvent.ApprovalResolved(requestId, taskId, choice))
        return choice
    }

    /**
     * Suspends the calling background agent for full human takeover (e.g., UPI/checkout, OTP,
     * login, captcha, or privacy-restricted app) and resumes immediately once the user hands back.
     */
    suspend fun requestTakeover(
        taskId: String,
        goal: String,
        takeoverCode: String,
        riskCategory: TakeoverRiskCategory,
        reason: String,
        instructions: String,
        targetPackage: String? = null,
        item: String? = null,
        amount: String? = null,
        address: String? = null,
        timeoutMs: Long = DEFAULT_TAKEOVER_TIMEOUT_MS,
    ): HandBack {
        val requestId = "tkov_${UUID.randomUUID().toString().take(8)}"
        val pending = PendingInteraction.PendingTakeover(
            requestId = requestId,
            taskId = taskId,
            goal = goal,
            reason = reason,
            takeoverCode = takeoverCode,
            riskCategory = riskCategory,
            targetPackage = targetPackage?.takeIf { it.isNotBlank() },
            targetAppLabel = resolveAppLabel(targetPackage.orEmpty()),
            instructions = instructions,
            item = item,
            amount = amount,
            address = address,
            timeoutMs = timeoutMs,
        )

        val deferred = CompletableDeferred<HandBack>()
        val becameActive = synchronized(pendingLock) {
            takeoverDeferreds[requestId] = deferred
            pendingQueue[requestId] = pending
            val wasEmpty = activeTakeoverIds.isEmpty()
            activeTakeoverIds.add(requestId)
            publishHeadLocked()
            wasEmpty
        }
        if (becameActive) {
            handoverCounter.start()
            onTakeoverActiveChanged(true)
        }
        _events.tryEmit(TakeoverEvent.Requested(pending))

        val result = try {
            withTimeoutOrNull(timeoutMs) { deferred.await() }
                ?: run {
                    val becameInactiveOnTimeout = synchronized(pendingLock) {
                        activeTakeoverIds.remove(requestId)
                        activeTakeoverIds.isEmpty()
                    }
                    val (dur, count, stoppedAt) = if (becameInactiveOnTimeout) {
                        handoverCounter.snapshotAndStop()
                    } else {
                        handoverCounter.snapshot()
                    }
                    HandBack(
                        outcome = HandBackOutcome.timeout,
                        durationMs = dur,
                        inputCount = count,
                        stoppedAt = stoppedAt,
                    )
                }
        } finally {
            val becameInactive = synchronized(pendingLock) {
                takeoverDeferreds.remove(requestId)
                pendingQueue.remove(requestId)
                activeTakeoverIds.remove(requestId)
                publishHeadLocked()
                activeTakeoverIds.isEmpty()
            }
            if (!deferred.isCompleted && becameInactive) {
                handoverCounter.snapshotAndStop()
            }
            if (becameInactive) {
                onTakeoverActiveChanged(false)
            }
        }

        _events.tryEmit(TakeoverEvent.TakeoverResolved(requestId, taskId, result))
        return result
    }

    /** Resolves an active [PendingInteraction.PendingApproval] from UI or notification actions. */
    fun submitApproval(requestId: String? = null, choice: ConfirmChoice): Boolean {
        val target = synchronized(pendingLock) {
            val id = requestId ?: pendingQueue.values
                .firstOrNull { it is PendingInteraction.PendingApproval }
                ?.requestId
                ?: return false
            val deferred = approvalDeferreds.remove(id) ?: return false
            pendingQueue.remove(id)
            publishHeadLocked()
            deferred
        }
        return target.complete(choice)
    }

    /** Marks that the user tapped "Open App for Human Takeover" so the UI transitions to active handover. */
    fun markUserOpenedTargetApp(requestId: String? = null) {
        synchronized(pendingLock) {
            val id = requestId ?: (pendingQueue.values.firstOrNull() as? PendingInteraction.PendingTakeover)?.requestId
                ?: return
            val current = pendingQueue[id] as? PendingInteraction.PendingTakeover ?: return
            pendingQueue[id] = current.copy(userOpenedApp = true)
            publishHeadLocked()
        }
    }

    /** Completes an active takeover and hands execution control back to NOSIH. */
    fun submitHandBack(
        requestId: String? = null,
        userFinished: Boolean = false,
        note: String? = null,
        stoppedAt: String? = null,
        outcome: HandBackOutcome = HandBackOutcome.complete,
    ): Boolean {
        val (target, becameInactive) = synchronized(pendingLock) {
            val id = requestId ?: pendingQueue.values
                .firstOrNull { it is PendingInteraction.PendingTakeover }
                ?.requestId
                ?: return false
            val deferred = takeoverDeferreds.remove(id) ?: return false
            pendingQueue.remove(id)
            activeTakeoverIds.remove(id)
            publishHeadLocked()
            deferred to activeTakeoverIds.isEmpty()
        }
        val (durationMs, inputCount, observedStop) = if (becameInactive) {
            handoverCounter.snapshotAndStop()
        } else {
            handoverCounter.snapshot()
        }
        val handBack = HandBack(
            outcome = outcome,
            userFinished = userFinished,
            durationMs = durationMs,
            inputCount = inputCount,
            stoppedAt = stoppedAt ?: observedStop,
            note = note?.trim()?.takeIf { it.isNotEmpty() },
        )
        return target.complete(handBack)
    }

    /** Cancels or aborts all pending approvals or takeovers belonging to [taskId]. */
    fun cancelForTask(taskId: String) {
        val matching = synchronized(pendingLock) {
            pendingQueue.values.filter { it.taskId == taskId }.toList()
        }
        matching.forEach { interaction ->
            when (interaction) {
                is PendingInteraction.PendingApproval -> submitApproval(interaction.requestId, ConfirmChoice.Deny)
                is PendingInteraction.PendingTakeover -> submitHandBack(
                    requestId = interaction.requestId,
                    outcome = HandBackOutcome.aborted,
                )
            }
        }
        resetForTask(taskId)
    }

    fun resolveAppLabel(packageName: String): String {
        if (packageName.isBlank()) return "Current App"
        return runCatching {
            val pm = appContext.packageManager
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            pm.getApplicationLabel(appInfo).toString()
        }.getOrElse {
            packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }
    }

    private fun clearIfCurrent(requestId: String) {
        synchronized(pendingLock) {
            pendingQueue.remove(requestId)
            publishHeadLocked()
        }
    }

    private fun isReadOnlyAction(actionName: String): Boolean {
        val lower = actionName.lowercase()
        return lower.startsWith("read") ||
            lower.startsWith("get") ||
            lower.startsWith("list") ||
            lower.startsWith("search") ||
            lower.startsWith("observe") ||
            lower.startsWith("view") ||
            lower.startsWith("scroll")
    }

    private fun inferIrrevAction(combinedLower: String, risk: ActionRiskLevel): IrrevAction? = when {
        risk == ActionRiskLevel.FINANCIAL_OR_PAYMENT -> IrrevAction.pay
        DELETE_KEYWORDS.any { it in combinedLower } ||
            risk == ActionRiskLevel.DESTRUCTIVE_OR_SYSTEM -> IrrevAction.delete
        ORDER_KEYWORDS.any { it in combinedLower } -> IrrevAction.order
        SEND_KEYWORDS.any { it in combinedLower } ||
            risk == ActionRiskLevel.COMMUNICATION -> IrrevAction.send
        ACCOUNT_MOD_KEYWORDS.any { it in combinedLower } -> IrrevAction.submit
        else -> null
    }

    private fun mapPolicyRisk(
        risk: ActionRiskLevel,
        untrusted: Boolean,
    ): TakeoverRiskCategory = when {
        untrusted -> TakeoverRiskCategory.UNTRUSTED_CONTENT
        risk == ActionRiskLevel.FINANCIAL_OR_PAYMENT -> TakeoverRiskCategory.PAYMENT_OR_UPI
        risk == ActionRiskLevel.DESTRUCTIVE_OR_SYSTEM -> TakeoverRiskCategory.IRREVERSIBLE_DELETE
        risk == ActionRiskLevel.COMMUNICATION -> TakeoverRiskCategory.IRREVERSIBLE_SEND
        else -> TakeoverRiskCategory.ACCOUNT_OR_SYSTEM
    }

    companion object {
        private const val DEFAULT_TASK_ID = "__default__"
        const val DEFAULT_APPROVAL_TIMEOUT_MS = 5 * 60_000L
        const val DEFAULT_TAKEOVER_TIMEOUT_MS = 10 * 60_000L

        @Volatile
        var activeController: HumanTakeoverController? = null

        private val PAYMENT_KEYWORDS = listOf(
            "upi", "pay now", "checkout", "place order", "confirm payment", "transfer money",
            "send money", "debit", "credit card", "netbanking", "razorpay", "gpay", "phonepe",
            "paytm", "bhim", "wallet pay", "purchase", "buy now", "subscribe", "auto-pay",
        )
        private val AUTH_KEYWORDS = listOf(
            "otp", "one-time password", "2fa", "two-factor", "sign in", "log in", "login",
            "password", "passkey", "biometric", "fingerprint", "captcha", "verify identity",
            "mpin", "upi pin", "cvv",
        )
        private val DELETE_KEYWORDS = listOf(
            "delete", "remove", "erase", "wipe", "uninstall", "factory reset", "close account",
            "deactivate", "revoke", "clear all",
        )
        private val ORDER_KEYWORDS = listOf(
            "place order", "confirm booking", "book ticket", "confirm ride", "reserve now",
        )
        private val SEND_KEYWORDS = listOf(
            "send message", "send email", "send sms", "post ", "publish", "tweet", "reply",
            "call ", "dial", "forward",
        )
        private val ACCOUNT_MOD_KEYWORDS = listOf(
            "change email", "change phone", "change password", "grant permission", "share publicly",
            "export key", "add admin", "transfer ownership",
        )
    }
}
