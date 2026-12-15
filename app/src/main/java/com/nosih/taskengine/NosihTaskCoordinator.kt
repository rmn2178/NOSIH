package com.nosih.taskengine

import com.nosih.compute.AdaptiveComputeOrchestrator
import com.nosih.compute.ComputeDecision
import com.nosih.compute.ComputeTier
import com.nosih.core.action.ConfirmChoice
import com.nosih.core.run.InputReceipt
import com.nosih.core.run.PauseFlag
import com.nosih.core.run.ResourceScope
import com.nosih.core.run.RunInbox
import com.nosih.core.run.RunProvenance
import com.nosih.core.screen.uistate.ScreenSnapshot
import com.nosih.core.tool.HandBack
import com.nosih.core.tool.HandBackOutcome
import com.nosih.takeover.HumanTakeoverController
import com.nosih.takeover.SafetyEvaluation
import com.nosih.takeover.TakeoverRiskCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** High-level execution phase surfaced to NOSIH UI, notifications, and home-screen widgets. */
enum class NosihTaskPhase {
    QUEUED,
    PREPARING,
    RUNNING,
    PAUSED,
    WAITING_APPROVAL,
    WAITING_TAKEOVER,
    COMPLETED,
    STOPPED,
    FAILED,
    INTERRUPTED;

    fun isActive(): Boolean = this == QUEUED ||
        this == PREPARING ||
        this == RUNNING ||
        this == PAUSED ||
        this == WAITING_APPROVAL ||
        this == WAITING_TAKEOVER

    /** Maps this UI phase onto the canonical 6-state [PersistentTaskState] contract. */
    fun toPersistentTaskState(): PersistentTaskState = when (this) {
        QUEUED,
        PREPARING,
        -> PersistentTaskState.PENDING
        RUNNING -> PersistentTaskState.RUNNING
        WAITING_APPROVAL,
        WAITING_TAKEOVER,
        -> PersistentTaskState.WAITING_FOR_PERMISSION
        PAUSED,
        STOPPED,
        INTERRUPTED,
        -> PersistentTaskState.PAUSED
        COMPLETED -> PersistentTaskState.COMPLETED
        FAILED -> PersistentTaskState.FAILED
    }
}

/** UI- and widget-ready state snapshot for a single NOSIH task. */
data class NosihTaskState(
    val taskId: String,
    val threadId: String,
    val goal: String,
    val phase: NosihTaskPhase,
    val stepIndex: Int = 0,
    val maxSteps: Int = 40,
    val statusLine: String = "",
    val activePackage: String? = null,
    val canResume: Boolean = false,
    val unattended: Boolean = false,
    val stopReason: String? = null,
    val lastReply: String? = null,
    val pendingSteerCount: Int = 0,
    val queuedFollowUps: Int = 0,
    val computeTier: ComputeTier? = null,
    val triggerWindowKey: String? = null,
    val startedAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
) {
    /** Canonical 6-state persistent lifecycle state (`PENDING`, `RUNNING`, `WAITING_FOR_PERMISSION`, `PAUSED`, `COMPLETED`, `FAILED`). */
    val persistentState: PersistentTaskState
        get() = phase.toPersistentTaskState()
}

/** Request parameters to launch or enqueue a task in [NosihTaskCoordinator]. */
data class NosihTaskRequest(
    val goal: String,
    val threadId: String = DEFAULT_THREAD_ID,
    val taskId: String = "task_${UUID.randomUUID().toString().take(10)}",
    val unattended: Boolean = false,
    val maxSteps: Int = 40,
    val triggerWindowKey: String? = null,
    val resumeFromCheckpoint: NosihTaskCheckpoint? = null,
    val requiresUiSlot: Boolean = true,
    val allowDuringThermalGuard: Boolean = false,
    val provenance: RunProvenance = RunProvenance(),
) {
    companion object {
        const val DEFAULT_THREAD_ID = "default"
    }
}

/**
 * Canonical Feature 6 long-running persistent agent presets supported by NOSIH:
 * - Task A: [PERSONAL_RESEARCH]
 * - Task B: [EVENING_MESSAGE_SUMMARY]
 * - Task C: [PROJECT_DEADLINE_TRACKER]
 */
enum class PersistentTaskPreset(
    val workflowId: String,
    val displayTitle: String,
    val defaultMaxSteps: Int,
    val requiresUiSlot: Boolean,
) {
    /** Task A: Autonomous multi-step personal research with local report generation and PKG memory extraction. */
    PERSONAL_RESEARCH(
        workflowId = "builtin_autonomous_research",
        displayTitle = "Personal Research Task",
        defaultMaxSteps = 32,
        requiresUiSlot = false,
    ),

    /** Task B: Evening message management summary — prioritizes unanswered authorized messages and drafts style-matched replies. */
    EVENING_MESSAGE_SUMMARY(
        workflowId = "builtin_message_intelligence",
        displayTitle = "Evening Message Management Summary",
        defaultMaxSteps = 28,
        requiresUiSlot = false,
    ),

    /** Task C: Personal project progress & deadline tracker — reconciles PKG milestones, overdue commitments, and reminders. */
    PROJECT_DEADLINE_TRACKER(
        workflowId = "builtin_project_commitment_tracker",
        displayTitle = "Personal Project Progress & Deadline Tracker",
        defaultMaxSteps = 20,
        requiresUiSlot = false,
    );

    fun buildGoal(subject: String = ""): String {
        val clean = subject.trim()
        return when (this) {
            PERSONAL_RESEARCH -> if (clean.isNotEmpty()) {
                "Execute NOSIH Autonomous Research Workflow ($workflowId) for topic: $clean. Plan subtasks, inspect local PKG first, respect PrivacyGuardian Operating Mode (explain clearly if offline), compare and summarize locally, save a Markdown report locally, extract durable findings to PKG, and notify the user."
            } else {
                "Execute NOSIH Autonomous Research Workflow ($workflowId) using local PKG priorities, respecting PrivacyGuardian Operating Mode, saving a local Markdown report, and extracting findings to PKG."
            }
            EVENING_MESSAGE_SUMMARY -> if (clean.isNotEmpty()) {
                "Execute NOSIH Evening Message Management Summary ($workflowId) focused on $clean. Access authorized messages, classify urgency/intent locally, link PKG context, prioritize unanswered threads, draft style-matched replies, wait for explicit user approval or automation rule before sending, and remember commitments."
            } else {
                "Execute NOSIH Evening Message Management Summary ($workflowId). Access authorized unread messages, classify topic/urgency/intent locally, connect prior PKG context, prioritize unanswered messages, draft style-matched replies, require user approval before sending, and remember commitments."
            }
            PROJECT_DEADLINE_TRACKER -> if (clean.isNotEmpty()) {
                "Execute NOSIH Personal Project Progress & Deadline Tracker ($workflowId) for project: $clean. Track PKG project milestones, detect overdue or approaching commitments, update project memory, and remind the user with actionable next steps."
            } else {
                "Execute NOSIH Personal Project Progress & Deadline Tracker ($workflowId). Inspect active personal projects in PKG, flag overdue or approaching deadlines and incomplete commitments, and deliver a concise local reminder."
            }
        }
    }
}

/** Result returned by a pluggable [NosihTaskExecutor] after finishing a task run. */
data class NosihTaskResult(
    val succeeded: Boolean,
    val reply: String,
    val stopReason: String? = null,
    val canResume: Boolean = !succeeded,
    val activePackage: String? = null,
    val serializedHistory: String? = null,
)

/** Queued follow-up request waiting behind an active task on the same thread. */
data class QueuedFollowUp(
    val id: String,
    val threadId: String,
    val goal: String,
    val enqueuedAtMs: Long = System.currentTimeMillis(),
)

/** Lifecycle events emitted by [NosihTaskCoordinator] for services, triggers, and notifications. */
sealed interface TaskCoordinatorEvent {
    data class TaskStarted(val state: NosihTaskState) : TaskCoordinatorEvent
    data class TaskUpdated(val state: NosihTaskState) : TaskCoordinatorEvent
    data class TaskFinished(val state: NosihTaskState) : TaskCoordinatorEvent
    data class SteerAccepted(val taskId: String, val message: String) : TaskCoordinatorEvent
    data class ThermalDeferred(val taskId: String, val reason: String) : TaskCoordinatorEvent
}

/**
 * Live mid-task user steer buffer for NOSIH tasks.
 * Mirrors user interjections into `:nosih-core`'s [RunInbox] so [com.nosih.core.run.SteerSignal]
 * wakes waiting loops while providing a public thread-safe drain queue for NOSIH executors.
 */
class SteerCoordinator(val inbox: RunInbox = RunInbox()) {
    private val lock = Any()
    private val pendingSteers = ArrayDeque<RunInbox.UserSteer>()

    fun steer(messageId: String, text: String): InputReceipt {
        val receipt = inbox.steer(messageId, text)
        if (receipt == InputReceipt.Accepted) {
            synchronized(lock) {
                pendingSteers.addLast(RunInbox.UserSteer(messageId = messageId, text = text))
            }
        }
        return receipt
    }

    fun hasPending(): Boolean = synchronized(lock) { pendingSteers.isNotEmpty() }

    fun drain(): List<RunInbox.UserSteer> = synchronized(lock) {
        if (pendingSteers.isEmpty()) return emptyList()
        pendingSteers.toList().also { pendingSteers.clear() }
    }

    fun cancel(): InputReceipt = inbox.cancel()
}

/**
 * Execution handle passed into [NosihTaskExecutor.execute] so the agent loop can checkpoint steps,
 * consume live user steer messages, obey pause/stop signals, check thermal/battery budgets,
 * and route sensitive actions through [HumanTakeoverController].
 */
class TaskExecutionContext internal constructor(
    val request: NosihTaskRequest,
    val resumePrompt: String?,
    val resourceScope: ResourceScope,
    private val steerCoordinator: SteerCoordinator,
    private val checkpointStore: TaskCheckpointStore,
    private val takeoverController: HumanTakeoverController,
    private val orchestrator: AdaptiveComputeOrchestrator,
    private val pauseGate: suspend () -> Unit,
    private val isStopRequested: () -> Boolean,
    private val onStateMutation: ((NosihTaskState) -> NosihTaskState) -> Unit,
    private val adpfBridge: AdpfThermalPerformanceBridge? = null,
) {
    val taskId: String get() = request.taskId
    val threadId: String get() = request.threadId
    val goal: String get() = request.goal

    @Volatile private var currentStep: Int = request.resumeFromCheckpoint?.stepIndex ?: 0
    @Volatile private var currentPackage: String? = request.resumeFromCheckpoint?.activePackage

    fun isStopped(): Boolean = isStopRequested()

    /**
     * Suspends cleanly if the user paused this task or paused NOSIH globally, and applies
     * predictive ADPF thermal pacing between autonomous steps when 10s thermal headroom >= 0.90f.
     */
    suspend fun awaitIfPaused() {
        pauseGate()
        applyThermalPacingIfNeeded()
    }

    /**
     * Applies a predictive ADPF cool-down delay between autonomous agent steps whenever
     * `thermalHeadroom10s >= 0.90f` (or OS thermal status is SEVERE+), preventing hard OS
     * thermal throttling during long-running agent tasks.
     *
     * @return the pacing delay actually applied in milliseconds (`0L` if thermal headroom is safe).
     */
    suspend fun applyThermalPacingIfNeeded(): Long {
        val bridge = adpfBridge ?: return 0L
        if (isStopRequested()) return 0L
        val delayMs = bridge.evaluatePredictivePacingDelayMs()
        if (delayMs <= 0L) return 0L
        val headroomPct = bridge.adpfState.value.thermalHeadroom10s?.let { (it * 100f).toInt() }
        val pacingNote = if (headroomPct != null) {
            "Thermal pacing (${headroomPct}% headroom) — cooling ${delayMs}ms…"
        } else {
            "Thermal pacing — cooling ${delayMs}ms…"
        }
        onStateMutation { state ->
            if (state.phase == NosihTaskPhase.RUNNING) {
                state.copy(statusLine = pacingNote)
            } else {
                state
            }
        }
        delay(delayMs)
        return delayMs
    }

    /** Returns the latest ADPF thermal & hint-session telemetry snapshot, if an ADPF bridge is attached. */
    fun adpfSnapshot(): AdpfTelemetrySnapshot? = adpfBridge?.adpfState?.value

    /** Opens or updates a short-lived ADPF performance hint session for an active LLM inference burst. */
    fun beginInferenceBurst(
        targetWorkDurationNs: Long = AdpfThermalPerformanceBridge.DEFAULT_TARGET_WORK_DURATION_NS,
        workerTids: IntArray? = null,
    ): Boolean {
        val bridge = adpfBridge ?: return false
        return if (workerTids != null) {
            bridge.beginInferenceBurst(targetWorkDurationNs, workerTids)
        } else {
            bridge.beginInferenceBurst(targetWorkDurationNs)
        }
    }

    /** Reports actual LLM inference work duration in nanoseconds to the active ADPF hint session. */
    fun reportActualWorkDuration(actualNs: Long): Boolean =
        adpfBridge?.reportActualWorkDuration(actualNs) ?: false

    /** Closes any active ADPF performance hint session after an LLM inference burst completes. */
    fun endInferenceBurst() {
        adpfBridge?.endInferenceBurst()
    }

    /** Returns true if the user sent a live mid-task steer instruction ("actually pick the cheaper one"). */
    fun hasPendingSteer(): Boolean = steerCoordinator.hasPending()

    /** Drains all live mid-task steer instructions queued so far and updates state badge count. */
    fun drainSteers(): List<RunInbox.UserSteer> {
        val drained = steerCoordinator.drain()
        if (drained.isNotEmpty()) {
            onStateMutation { it.copy(pendingSteerCount = 0) }
        }
        return drained
    }

    /** Records a structured checkpoint on disk (encrypted) and refreshes live UI state. */
    fun checkpoint(
        stepIndex: Int,
        statusLine: String,
        activePackage: String? = currentPackage,
        serializedHistory: String? = null,
        succeeded: Boolean = true,
    ) {
        currentStep = stepIndex
        currentPackage = activePackage
        checkpointStore.recordStep(
            taskId = taskId,
            stepIndex = stepIndex,
            summary = statusLine,
            activePackage = activePackage,
            serializedHistory = serializedHistory,
            succeeded = succeeded,
        )
        adpfBridge?.getThermalHeadroom()
        onStateMutation {
            it.copy(
                phase = NosihTaskPhase.RUNNING,
                stepIndex = stepIndex,
                statusLine = statusLine,
                activePackage = activePackage,
            )
        }
    }

    /** Evaluates current thermal/battery budget via [AdaptiveComputeOrchestrator]. */
    fun checkComputeBudget(localOnly: Boolean = true): ComputeDecision {
        val decision = orchestrator.evaluate(localOnly = localOnly)
        onStateMutation { it.copy(computeTier = decision.tier) }
        return decision
    }

    /**
     * Evaluates a proposed sensitive action and — if required — suspends cleanly for user approval
     * or full human takeover, resuming immediately once the user responds.
     */
    suspend fun gateAction(
        actionName: String,
        targetPackage: String?,
        description: String,
        targetLabel: String = "",
        content: String = "",
        amount: String? = null,
        screen: ScreenSnapshot? = null,
        triggeredFromUntrustedContent: Boolean = false,
    ): GateOutcome {
        awaitIfPaused()
        val evaluation = takeoverController.evaluateAction(
            actionName = actionName,
            targetPackage = targetPackage,
            description = description,
            targetLabel = targetLabel,
            content = content,
            amount = amount,
            screen = screen,
            triggeredFromUntrustedContent = triggeredFromUntrustedContent,
            provenance = request.provenance,
            stepIndex = currentStep,
            taskId = taskId,
        )
        return when (evaluation) {
            SafetyEvaluation.Allow -> GateOutcome.Allowed
            is SafetyEvaluation.RequireApproval -> {
                val waitReason = "Waiting for approval: ${evaluation.riskCategory.displayLabel}"
                checkpointStore.updateStatus(
                    taskId = taskId,
                    status = CheckpointStatus.WAITING_APPROVAL,
                    stopReason = waitReason,
                    activePackage = targetPackage ?: currentPackage,
                    canResume = true,
                )
                onStateMutation {
                    it.copy(
                        phase = NosihTaskPhase.WAITING_APPROVAL,
                        statusLine = waitReason,
                        activePackage = targetPackage ?: it.activePackage,
                    )
                }
                val choice = takeoverController.requestApproval(
                    taskId = taskId,
                    goal = goal,
                    riskCategory = evaluation.riskCategory,
                    reason = evaluation.reason,
                    request = evaluation.confirmationRequest,
                    allowTaskWide = evaluation.allowTaskWide,
                    stepIndex = currentStep,
                )
                // Respect any user/global pause requested while awaiting approval before returning to RUNNING.
                awaitIfPaused()
                checkpointStore.updateStatus(
                    taskId = taskId,
                    status = CheckpointStatus.RUNNING,
                    stopReason = null,
                    activePackage = targetPackage ?: currentPackage,
                    canResume = false,
                )
                onStateMutation {
                    it.copy(
                        phase = NosihTaskPhase.RUNNING,
                        statusLine = if (choice.approved) "Approved — continuing" else "Action denied by user",
                    )
                }
                if (choice.approved) GateOutcome.Approved(choice) else GateOutcome.Denied(evaluation.reason)
            }
            is SafetyEvaluation.RequireTakeover -> {
                val waitReason = "Human takeover needed: ${evaluation.riskCategory.displayLabel}"
                checkpointStore.updateStatus(
                    taskId = taskId,
                    status = CheckpointStatus.WAITING_TAKEOVER,
                    stopReason = waitReason,
                    activePackage = targetPackage ?: currentPackage,
                    canResume = true,
                )
                onStateMutation {
                    it.copy(
                        phase = NosihTaskPhase.WAITING_TAKEOVER,
                        statusLine = waitReason,
                        activePackage = targetPackage ?: it.activePackage,
                    )
                }
                val handBack = takeoverController.requestTakeover(
                    taskId = taskId,
                    goal = goal,
                    takeoverCode = evaluation.takeoverCode,
                    riskCategory = evaluation.riskCategory,
                    reason = evaluation.reason,
                    instructions = evaluation.instructions,
                    targetPackage = targetPackage,
                    item = evaluation.item,
                    amount = evaluation.amount,
                    address = evaluation.address,
                )
                // Respect any pause requested while the user was in takeover mode.
                awaitIfPaused()
                checkpointStore.updateStatus(
                    taskId = taskId,
                    status = CheckpointStatus.RUNNING,
                    stopReason = null,
                    activePackage = targetPackage ?: currentPackage,
                    canResume = false,
                )
                onStateMutation {
                    it.copy(
                        phase = NosihTaskPhase.RUNNING,
                        statusLine = when (handBack.outcome) {
                            HandBackOutcome.complete -> "Control handed back — resuming"
                            HandBackOutcome.aborted -> "Takeover aborted"
                            HandBackOutcome.timeout -> "Takeover timed out"
                            HandBackOutcome.skipped -> "Takeover skipped"
                        },
                    )
                }
                GateOutcome.HandedBack(handBack)
            }
        }
    }

    /** Explicitly requests human takeover (e.g., captcha or login wall discovered on screen). */
    suspend fun requestTakeover(
        takeoverCode: String,
        riskCategory: TakeoverRiskCategory,
        reason: String,
        instructions: String,
        targetPackage: String? = currentPackage,
        item: String? = null,
        amount: String? = null,
        address: String? = null,
    ): HandBack {
        val waitReason = "Waiting for human takeover: ${riskCategory.displayLabel}"
        checkpointStore.updateStatus(
            taskId = taskId,
            status = CheckpointStatus.WAITING_TAKEOVER,
            stopReason = waitReason,
            activePackage = targetPackage ?: currentPackage,
            canResume = true,
        )
        onStateMutation {
            it.copy(
                phase = NosihTaskPhase.WAITING_TAKEOVER,
                statusLine = waitReason,
                activePackage = targetPackage ?: it.activePackage,
            )
        }
        val result = takeoverController.requestTakeover(
            taskId = taskId,
            goal = goal,
            takeoverCode = takeoverCode,
            riskCategory = riskCategory,
            reason = reason,
            instructions = instructions,
            targetPackage = targetPackage,
            item = item,
            amount = amount,
            address = address,
        )
        awaitIfPaused()
        checkpointStore.updateStatus(
            taskId = taskId,
            status = CheckpointStatus.RUNNING,
            stopReason = null,
            activePackage = targetPackage ?: currentPackage,
            canResume = false,
        )
        onStateMutation {
            it.copy(
                phase = NosihTaskPhase.RUNNING,
                statusLine = "Resuming after takeover",
            )
        }
        return result
    }
}

sealed interface GateOutcome {
    data object Allowed : GateOutcome
    data class Approved(val choice: ConfirmChoice) : GateOutcome
    data class Denied(val reason: String) : GateOutcome
    data class HandedBack(val handBack: HandBack) : GateOutcome
}

/** Pluggable execution callback connecting [NosihTaskCoordinator] to NOSIH's agent loop / multi-step engine. */
fun interface NosihTaskExecutor {
    suspend fun execute(context: TaskExecutionContext): NosihTaskResult
}

/**
 * Per-thread follow-up queue for NOSIH background tasks.
 * Queues follow-up user requests while a task is active and dispatches them sequentially once free.
 */
class FollowUpQueue {
    private val lock = Any()
    private val byThread = linkedMapOf<String, ArrayDeque<QueuedFollowUp>>()

    fun enqueue(threadId: String, goal: String): QueuedFollowUp = synchronized(lock) {
        val item = QueuedFollowUp(
            id = "fu_${UUID.randomUUID().toString().take(8)}",
            threadId = threadId,
            goal = goal.trim(),
        )
        byThread.getOrPut(threadId) { ArrayDeque() }.addLast(item)
        item
    }

    fun poll(threadId: String): QueuedFollowUp? = synchronized(lock) {
        val queue = byThread[threadId] ?: return null
        val item = queue.removeFirstOrNull()
        if (queue.isEmpty()) byThread.remove(threadId)
        item
    }

    fun countFor(threadId: String): Int = synchronized(lock) {
        byThread[threadId]?.size ?: 0
    }

    fun listFor(threadId: String): List<QueuedFollowUp> = synchronized(lock) {
        byThread[threadId]?.toList().orEmpty()
    }

    fun remove(threadId: String, id: String): Boolean = synchronized(lock) {
        val queue = byThread[threadId] ?: return false
        val removed = queue.removeIf { it.id == id }
        if (queue.isEmpty()) byThread.remove(threadId)
        removed
    }

    fun clear(threadId: String) = synchronized(lock) {
        byThread.remove(threadId)
    }
}

/**
 * Central task lifecycle coordinator for NOSIH.
 *
 * Unifies NOSIH's task run registry, execution gates, live steering, follow-up queuing, and resource scheduling:
 * - Manages concurrent & queued task execution (single UI-automation slot + parallel background slots).
 * - Supports live mid-task user steering (`steerActiveTask`) via `:nosih-core`'s [RunInbox].
 * - Supports instant Pause, Resume, Stop, and Checkpoint-based Continue (`resumeTask`).
 * - Enforces thermal/battery guard budgets via [AdaptiveComputeOrchestrator].
 * - Exposes [tasks] (`StateFlow<List<NosihTaskState>>`) and [activeTask] (`StateFlow<NosihTaskState?>`)
 *   for Compose UI, notifications, and home-screen widgets.
 */
class NosihTaskCoordinator(
    private val checkpointStore: TaskCheckpointStore,
    private val takeoverController: HumanTakeoverController,
    private val orchestrator: AdaptiveComputeOrchestrator,
    private val executor: NosihTaskExecutor,
    private val maxConcurrentBackgroundTasks: Int = 2,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val onForegroundStateNeeded: (hasActiveTasks: Boolean, primaryTask: NosihTaskState?) -> Unit = { _, _ -> },
    private val onTaskPocketLifecycle: (taskId: String, started: Boolean, unattended: Boolean) -> Unit = { _, _, _ -> },
    private val onTriggerCompleted: (triggerWindowKey: String, succeeded: Boolean, reason: String?) -> Unit = { _, _, _ -> },
    private val adpfBridge: AdpfThermalPerformanceBridge? = null,
) : PauseFlag {

    private class ActiveSlot(
        val taskId: String,
        val threadId: String,
        val steerCoordinator: SteerCoordinator = SteerCoordinator(),
        val resourceScope: ResourceScope = ResourceScope(),
        @Volatile var paused: Boolean = false,
        @Volatile var stopRequested: Boolean = false,
        @Volatile var stopReason: String? = null,
        @Volatile var pauseGateDeferred: CompletableDeferred<Unit>? = null,
        @Volatile var job: Job? = null,
    )

    private val uiAutomationSlot = Semaphore(permits = 1)
    private val backgroundSlots = Semaphore(permits = maxConcurrentBackgroundTasks.coerceAtLeast(1))
    private val followUpQueue = FollowUpQueue()
    private val activeSlots = ConcurrentHashMap<String, ActiveSlot>()
    private val stateLock = Any()
    private val taskMap = linkedMapOf<String, NosihTaskState>()

    private val _tasks = MutableStateFlow<List<NosihTaskState>>(emptyList())
    val tasks: StateFlow<List<NosihTaskState>> = _tasks.asStateFlow()

    private val _activeTask = MutableStateFlow<NosihTaskState?>(null)
    val activeTask: StateFlow<NosihTaskState?> = _activeTask.asStateFlow()

    private val _globalPaused = MutableStateFlow(false)
    val globalPaused: StateFlow<Boolean> = _globalPaused.asStateFlow()

    private val _events = MutableSharedFlow<TaskCoordinatorEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<TaskCoordinatorEvent> = _events.asSharedFlow()

    /** Optional live ADPF thermal & hint-session telemetry when an [AdpfThermalPerformanceBridge] is attached. */
    val adpfState: StateFlow<AdpfTelemetrySnapshot>?
        get() = adpfBridge?.adpfState

    @Volatile private var globalPauseDeferred: CompletableDeferred<Unit>? = null

    init {
        hydrateFromCheckpoints()
    }

    /** `:nosih-core` [PauseFlag] hook used by [NosihTriggerRuntime]. */
    override fun paused(): Boolean = _globalPaused.value

    /** Returns true when no active running/waiting/queued task slot is occupying the coordinator. */
    fun isIdle(): Boolean = synchronized(stateLock) {
        taskMap.values.none { isForegroundActiveSlotLocked(it) }
    }

    /** Recovers tasks interrupted by an OS kill or crash and marks them resumable for UI. */
    fun recoverInterruptedTasks(): TaskRecoveryReport {
        val report = checkpointStore.recoverAfterProcessRestart(activeSlots.keys.toSet())
        hydrateFromCheckpoints()
        return report
    }

    /**
     * Submits a new task for execution. Respects global pause and thermal/battery budgets
     * from [AdaptiveComputeOrchestrator].
     */
    fun submitTask(request: NosihTaskRequest): String {
        // Guard against duplicate concurrent launches for an already-live taskId.
        if (activeSlots.containsKey(request.taskId)) {
            return request.taskId
        }

        val computeDecision = orchestrator.evaluate(localOnly = true)
        if (request.unattended &&
            !request.allowDuringThermalGuard &&
            computeDecision.tier == ComputeTier.THERMAL_GUARD
        ) {
            val priorCp = request.resumeFromCheckpoint ?: checkpointStore.getCheckpoint(request.taskId)
            val deferredState = NosihTaskState(
                taskId = request.taskId,
                threadId = request.threadId,
                goal = request.goal,
                phase = NosihTaskPhase.PAUSED,
                stepIndex = priorCp?.stepIndex ?: 0,
                maxSteps = request.maxSteps,
                statusLine = "Deferred by thermal/battery guard: ${computeDecision.reason}",
                activePackage = priorCp?.activePackage,
                canResume = true,
                unattended = true,
                stopReason = computeDecision.reason,
                computeTier = computeDecision.tier,
                triggerWindowKey = request.triggerWindowKey,
            )
            // Preserve all prior checkpoint history/metadata when deferring under THERMAL_GUARD.
            val deferredCp = priorCp?.copy(
                status = CheckpointStatus.PAUSED,
                stopReason = computeDecision.reason,
                canResume = true,
                unattended = true,
                triggerWindowKey = request.triggerWindowKey ?: priorCp.triggerWindowKey,
                updatedAtMs = System.currentTimeMillis(),
            ) ?: NosihTaskCheckpoint(
                taskId = request.taskId,
                threadId = request.threadId,
                goal = request.goal,
                status = CheckpointStatus.PAUSED,
                stepIndex = deferredState.stepIndex,
                maxSteps = request.maxSteps,
                activePackage = deferredState.activePackage,
                stopReason = computeDecision.reason,
                canResume = true,
                unattended = true,
                triggerWindowKey = request.triggerWindowKey,
            )
            checkpointStore.saveCheckpoint(deferredCp)
            putState(deferredState)
            _events.tryEmit(TaskCoordinatorEvent.ThermalDeferred(request.taskId, computeDecision.reason))
            return request.taskId
        }

        val initialStep = request.resumeFromCheckpoint?.stepIndex ?: 0
        val initialPkg = request.resumeFromCheckpoint?.activePackage
        val initialState = NosihTaskState(
            taskId = request.taskId,
            threadId = request.threadId,
            goal = request.goal,
            phase = NosihTaskPhase.QUEUED,
            stepIndex = initialStep,
            maxSteps = request.maxSteps,
            statusLine = if (request.resumeFromCheckpoint != null) "Resuming from step $initialStep…" else "Queued…",
            activePackage = initialPkg,
            canResume = false,
            unattended = request.unattended,
            queuedFollowUps = followUpQueue.countFor(request.threadId),
            computeTier = computeDecision.tier,
            triggerWindowKey = request.triggerWindowKey,
        )

        val checkpoint = request.resumeFromCheckpoint?.copy(
            status = CheckpointStatus.QUEUED,
            stopReason = null,
            canResume = false,
            updatedAtMs = System.currentTimeMillis(),
        ) ?: NosihTaskCheckpoint(
            taskId = request.taskId,
            threadId = request.threadId,
            goal = request.goal,
            status = CheckpointStatus.QUEUED,
            stepIndex = initialStep,
            maxSteps = request.maxSteps,
            activePackage = initialPkg,
            unattended = request.unattended,
            triggerWindowKey = request.triggerWindowKey,
        )

        val slot = ActiveSlot(taskId = request.taskId, threadId = request.threadId)
        if (activeSlots.putIfAbsent(request.taskId, slot) != null) {
            return request.taskId
        }

        checkpointStore.saveCheckpoint(checkpoint)
        putState(initialState)

        slot.job = scope.launch {
            runTaskInSlot(request, slot)
        }
        return request.taskId
    }

    /**
     * Submits one of NOSIH's canonical Feature 6 persistent long-running agent tasks:
     * - [PersistentTaskPreset.PERSONAL_RESEARCH] (Task A: autonomous research & local report)
     * - [PersistentTaskPreset.EVENING_MESSAGE_SUMMARY] (Task B: evening message management summary)
     * - [PersistentTaskPreset.PROJECT_DEADLINE_TRACKER] (Task C: personal project progress & deadline tracker)
     */
    fun submitPersistentPreset(
        preset: PersistentTaskPreset,
        subject: String = "",
        threadId: String = NosihTaskRequest.DEFAULT_THREAD_ID,
        unattended: Boolean = true,
    ): String = submitTask(
        NosihTaskRequest(
            goal = preset.buildGoal(subject),
            threadId = threadId,
            unattended = unattended,
            maxSteps = preset.defaultMaxSteps,
            requiresUiSlot = preset.requiresUiSlot,
        ),
    )

    /**
     * Resumes a paused, stopped, or process-interrupted task right where it left off!
     * - If the task is currently live-paused in memory, unpauses it immediately.
     * - If the task is already live and NOT paused (e.g. RUNNING / WAITING_APPROVAL), returns false
     *   instead of launching a duplicate concurrent slot.
     * - Otherwise reloads its encrypted [NosihTaskCheckpoint] and re-launches with full resume context.
     */
    fun resumeTask(taskId: String): Boolean {
        val liveSlot = activeSlots[taskId]
        if (liveSlot != null) {
            return if (liveSlot.paused) unpauseLiveSlot(liveSlot) else false
        }

        val checkpoint = checkpointStore.getCheckpoint(taskId) ?: return false
        if (!checkpoint.canResume && !checkpoint.status.isResumable()) return false

        submitTask(
            NosihTaskRequest(
                goal = checkpoint.goal,
                threadId = checkpoint.threadId,
                taskId = checkpoint.taskId,
                unattended = checkpoint.unattended,
                maxSteps = checkpoint.maxSteps,
                triggerWindowKey = checkpoint.triggerWindowKey,
                resumeFromCheckpoint = checkpoint,
            ),
        )
        return true
    }

    /**
     * Sends a live mid-task steering instruction ("actually pick the cheaper one") to the active task.
     * Routes live instructions through [SteerCoordinator] and `:nosih-core`'s [RunInbox].
     */
    fun steerActiveTask(message: String, taskId: String? = null): InputReceipt {
        val clean = message.trim()
        if (clean.isEmpty()) return InputReceipt.Closed
        val targetId = taskId ?: _activeTask.value?.taskId ?: return InputReceipt.NextTask
        val slot = activeSlots[targetId] ?: return InputReceipt.NextTask
        val receipt = slot.steerCoordinator.steer("steer_${UUID.randomUUID().toString().take(8)}", clean)
        if (receipt == InputReceipt.Accepted) {
            mutateState(targetId) {
                it.copy(
                    pendingSteerCount = it.pendingSteerCount + 1,
                    statusLine = "Steer queued: ${clean.take(60)}",
                )
            }
            _events.tryEmit(TaskCoordinatorEvent.SteerAccepted(targetId, clean))
        }
        return receipt
    }

    /**
     * Queues a follow-up goal for [threadId]. If no task is active on that thread, starts it immediately;
     * otherwise runs it automatically as soon as the current task finishes.
     */
    fun enqueueFollowUp(threadId: String, goal: String): String {
        val clean = goal.trim()
        val hasActiveOnThread = activeSlots.values.any { it.threadId == threadId }
        if (!hasActiveOnThread && !_globalPaused.value) {
            return submitTask(NosihTaskRequest(goal = clean, threadId = threadId))
        }
        val queued = followUpQueue.enqueue(threadId, clean)
        refreshFollowUpCount(threadId)
        return queued.id
    }

    /** Pauses a specific running task (or the current active task) cleanly between steps. */
    fun pauseTask(taskId: String? = null, reason: String = "Paused by user"): Boolean {
        val targetId = taskId ?: _activeTask.value?.taskId ?: return false
        val slot = activeSlots[targetId] ?: return false
        if (slot.paused) return true
        slot.paused = true
        slot.pauseGateDeferred = CompletableDeferred()
        adpfBridge?.endInferenceBurst()
        mutateState(targetId) {
            it.copy(
                phase = NosihTaskPhase.PAUSED,
                statusLine = reason,
                stopReason = reason,
                canResume = true,
            )
        }
        checkpointStore.getCheckpoint(targetId)?.let { cp ->
            checkpointStore.saveCheckpoint(
                cp.copy(status = CheckpointStatus.PAUSED, stopReason = reason, canResume = true),
            )
        }
        return true
    }

    /** Stops an active or paused task cleanly, saving a resumable checkpoint so the user can tap Continue later. */
    fun stopTask(taskId: String? = null, reason: String = "Stopped by user"): Boolean {
        val targetId = taskId ?: _activeTask.value?.taskId ?: return false
        val slot = activeSlots[targetId]
        if (slot != null) {
            slot.stopRequested = true
            slot.stopReason = reason
            slot.pauseGateDeferred?.complete(Unit)
            slot.steerCoordinator.cancel()
            takeoverController.cancelForTask(targetId)
            slot.job?.cancel(CancellationException(reason))
            return true
        }
        val stoppedState = synchronized(stateLock) {
            val current = taskMap[targetId] ?: return false
            if (current.phase != NosihTaskPhase.PAUSED) return false
            val updated = current.copy(
                phase = NosihTaskPhase.STOPPED,
                statusLine = reason,
                stopReason = reason,
                canResume = true,
                updatedAtMs = System.currentTimeMillis(),
            )
            taskMap[targetId] = updated
            publishFlowsLocked()
            updated
        }
        takeoverController.cancelForTask(targetId)
        checkpointStore.getCheckpoint(targetId)?.let { cp ->
            checkpointStore.saveCheckpoint(
                cp.copy(
                    status = CheckpointStatus.STOPPED,
                    stopReason = reason,
                    canResume = true,
                    updatedAtMs = stoppedState.updatedAtMs,
                ),
            )
        }
        _events.tryEmit(TaskCoordinatorEvent.TaskFinished(stoppedState))
        notifyForegroundObserver()
        return true
    }

    /** Pauses all running NOSIH tasks and blocks new scheduled triggers from firing until resumed. */
    fun pauseAll(reason: String = "NOSIH paused by user") {
        if (_globalPaused.value) return
        _globalPaused.value = true
        globalPauseDeferred = CompletableDeferred()
        activeSlots.keys.forEach { pauseTask(it, reason) }
    }

    /** Resumes global execution and unpauses any paused live slots. */
    fun resumeAll() {
        _globalPaused.value = false
        globalPauseDeferred?.complete(Unit)
        globalPauseDeferred = null
        activeSlots.values.forEach { slot ->
            if (slot.paused) unpauseLiveSlot(slot)
        }
    }

    fun getQueuedFollowUps(threadId: String): List<QueuedFollowUp> = followUpQueue.listFor(threadId)

    /** Clean shutdown on service destroy: marks running tasks interrupted and resumable. */
    fun shutdown() {
        activeSlots.values.forEach { slot ->
            slot.stopRequested = true
            slot.stopReason = "Background task service stopped"
            slot.pauseGateDeferred?.complete(Unit)
            takeoverController.cancelForTask(slot.taskId)
            slot.job?.cancel(CancellationException("Service destroyed"))
        }
        adpfBridge?.endInferenceBurst()
        checkpointStore.recoverAfterProcessRestart(emptySet())
        hydrateFromCheckpoints()
    }

    /** Cancels all active tasks, queued follow-ups, and coordinator coroutine jobs prior to hard wipe. */
    fun cancelAllForWipe() {
        activeSlots.values.forEach { slot ->
            slot.stopRequested = true
            slot.stopReason = "Wiped by user"
            slot.pauseGateDeferred?.complete(Unit)
            takeoverController.cancelForTask(slot.taskId)
            slot.job?.cancel(CancellationException("Wiped by user"))
        }
        activeSlots.clear()
        scope.coroutineContext.cancelChildren()
        adpfBridge?.endInferenceBurst()
        _tasks.value = emptyList()
        _activeTask.value = null
    }

    private suspend fun runTaskInSlot(request: NosihTaskRequest, slot: ActiveSlot) {
        val primarySemaphore = if (request.requiresUiSlot) uiAutomationSlot else backgroundSlots
        var finishedState: NosihTaskState? = null
        var adpfNotifiedStarted = false
        var cancelled = false
        try {
            primarySemaphore.withPermit {
                takeoverController.resetForTask(request.taskId)
                onTaskPocketLifecycle(request.taskId, true, request.unattended)
                adpfBridge?.onTaskStarted(request.taskId)
                adpfNotifiedStarted = true

                val runningState = mutateState(request.taskId) {
                    it.copy(
                        phase = NosihTaskPhase.RUNNING,
                        statusLine = if (request.resumeFromCheckpoint != null) {
                            "Continuing from step ${it.stepIndex}…"
                        } else {
                            "Running…"
                        },
                        stopReason = null,
                        canResume = false,
                    )
                }
                checkpointStore.getCheckpoint(request.taskId)?.let { cp ->
                    checkpointStore.saveCheckpoint(cp.copy(status = CheckpointStatus.RUNNING, stopReason = null))
                }
                if (runningState != null) {
                    _events.tryEmit(TaskCoordinatorEvent.TaskStarted(runningState))
                }

                val resumePrompt = request.resumeFromCheckpoint?.let { checkpointStore.buildResumeContext(it) }
                val execContext = TaskExecutionContext(
                    request = request,
                    resumePrompt = resumePrompt,
                    resourceScope = slot.resourceScope,
                    steerCoordinator = slot.steerCoordinator,
                    checkpointStore = checkpointStore,
                    takeoverController = takeoverController,
                    orchestrator = orchestrator,
                    pauseGate = {
                        while (slot.paused || _globalPaused.value) {
                            if (slot.stopRequested) throw CancellationException(slot.stopReason ?: "Stopped")
                            val localGate = slot.pauseGateDeferred
                            val globalGate = globalPauseDeferred
                            when {
                                localGate != null -> localGate.await()
                                globalGate != null -> globalGate.await()
                                else -> delay(150L)
                            }
                        }
                    },
                    isStopRequested = { slot.stopRequested },
                    onStateMutation = { transform ->
                        val updated = mutateState(request.taskId, transform)
                        if (updated != null) {
                            _events.tryEmit(TaskCoordinatorEvent.TaskUpdated(updated))
                        }
                    },
                    adpfBridge = adpfBridge,
                )

                execContext.awaitIfPaused()
                execContext.applyThermalPacingIfNeeded()
                val result = executor.execute(execContext)
                finishedState = finalizeSuccessOrFailure(request, result)
            }
        } catch (ce: CancellationException) {
            cancelled = true
            val reason = slot.stopReason ?: ce.message ?: "Stopped by user"
            finishedState = finalizeStopped(request, reason)
            throw ce
        } catch (t: Throwable) {
            val reason = t.message ?: t::class.simpleName ?: "Unexpected task failure"
            finishedState = finalizeFailure(request, reason)
        } finally {
            slot.resourceScope.close()
            takeoverController.resetForTask(request.taskId)
            activeSlots.remove(request.taskId, slot)
            if (adpfNotifiedStarted) {
                adpfBridge?.onTaskStopped(request.taskId)
            }
            onTaskPocketLifecycle(request.taskId, false, request.unattended)
            notifyForegroundObserver()

            finishedState?.let { st ->
                _events.tryEmit(TaskCoordinatorEvent.TaskFinished(st))
                request.triggerWindowKey?.let { key ->
                    onTriggerCompleted(key, st.phase == NosihTaskPhase.COMPLETED, st.stopReason)
                }
            }

            // Automatically drain next follow-up queued on this thread if not globally paused or cancelled.
            if (!_globalPaused.value && !slot.stopRequested && !cancelled) {
                val nextFollowUp = followUpQueue.poll(request.threadId)
                refreshFollowUpCount(request.threadId)
                if (nextFollowUp != null) {
                    submitTask(
                        NosihTaskRequest(
                            goal = nextFollowUp.goal,
                            threadId = nextFollowUp.threadId,
                            unattended = request.unattended,
                        ),
                    )
                }
            }
        }
    }

    private fun finalizeSuccessOrFailure(
        request: NosihTaskRequest,
        result: NosihTaskResult,
    ): NosihTaskState {
        val nextPhase = if (result.succeeded) NosihTaskPhase.COMPLETED else NosihTaskPhase.FAILED
        val nextStatus = if (result.succeeded) CheckpointStatus.COMPLETED else CheckpointStatus.FAILED
        val existingCp = checkpointStore.getCheckpoint(request.taskId)
        checkpointStore.saveCheckpoint(
            (existingCp ?: NosihTaskCheckpoint(
                taskId = request.taskId,
                threadId = request.threadId,
                goal = request.goal,
                status = nextStatus,
                unattended = request.unattended,
                triggerWindowKey = request.triggerWindowKey,
            )).copy(
                status = nextStatus,
                activePackage = result.activePackage ?: existingCp?.activePackage,
                serializedHistory = result.serializedHistory ?: existingCp?.serializedHistory.orEmpty(),
                stopReason = result.stopReason,
                canResume = result.canResume,
                lastReply = result.reply,
            ),
        )
        return mutateState(request.taskId) {
            it.copy(
                phase = nextPhase,
                statusLine = result.reply.ifBlank { if (result.succeeded) "Completed" else "Failed" },
                activePackage = result.activePackage ?: it.activePackage,
                stopReason = result.stopReason,
                canResume = result.canResume,
                lastReply = result.reply,
            )
        } ?: _tasks.value.firstOrNull { it.taskId == request.taskId } ?: NosihTaskState(
            taskId = request.taskId,
            threadId = request.threadId,
            goal = request.goal,
            phase = nextPhase,
            statusLine = result.reply.ifBlank { if (result.succeeded) "Completed" else "Failed" },
            activePackage = result.activePackage,
            stopReason = result.stopReason,
            canResume = result.canResume,
            unattended = request.unattended,
            lastReply = result.reply,
            triggerWindowKey = request.triggerWindowKey,
        )
    }

    private fun finalizeStopped(request: NosihTaskRequest, reason: String): NosihTaskState {
        val existingCp = checkpointStore.getCheckpoint(request.taskId)
        checkpointStore.saveCheckpoint(
            (existingCp ?: NosihTaskCheckpoint(
                taskId = request.taskId,
                threadId = request.threadId,
                goal = request.goal,
                status = CheckpointStatus.STOPPED,
                unattended = request.unattended,
                triggerWindowKey = request.triggerWindowKey,
            )).copy(
                status = CheckpointStatus.STOPPED,
                stopReason = reason,
                canResume = true,
            ),
        )
        return mutateState(request.taskId) {
            it.copy(
                phase = NosihTaskPhase.STOPPED,
                statusLine = "$reason — tap Continue to resume",
                stopReason = reason,
                canResume = true,
            )
        } ?: _tasks.value.firstOrNull { it.taskId == request.taskId } ?: NosihTaskState(
            taskId = request.taskId,
            threadId = request.threadId,
            goal = request.goal,
            phase = NosihTaskPhase.STOPPED,
            statusLine = "$reason — tap Continue to resume",
            stopReason = reason,
            canResume = true,
            unattended = request.unattended,
            triggerWindowKey = request.triggerWindowKey,
        )
    }

    private fun finalizeFailure(request: NosihTaskRequest, reason: String): NosihTaskState {
        val existingCp = checkpointStore.getCheckpoint(request.taskId)
        checkpointStore.saveCheckpoint(
            (existingCp ?: NosihTaskCheckpoint(
                taskId = request.taskId,
                threadId = request.threadId,
                goal = request.goal,
                status = CheckpointStatus.FAILED,
                unattended = request.unattended,
                triggerWindowKey = request.triggerWindowKey,
            )).copy(
                status = CheckpointStatus.FAILED,
                stopReason = reason,
                canResume = true,
            ),
        )
        return mutateState(request.taskId) {
            it.copy(
                phase = NosihTaskPhase.FAILED,
                statusLine = "Failed: $reason",
                stopReason = reason,
                canResume = true,
            )
        } ?: _tasks.value.firstOrNull { it.taskId == request.taskId } ?: NosihTaskState(
            taskId = request.taskId,
            threadId = request.threadId,
            goal = request.goal,
            phase = NosihTaskPhase.FAILED,
            statusLine = "Failed: $reason",
            stopReason = reason,
            canResume = true,
            unattended = request.unattended,
            triggerWindowKey = request.triggerWindowKey,
        )
    }

    private fun unpauseLiveSlot(slot: ActiveSlot): Boolean {
        slot.paused = false
        slot.pauseGateDeferred?.complete(Unit)
        slot.pauseGateDeferred = null
        mutateState(slot.taskId) {
            it.copy(
                phase = NosihTaskPhase.RUNNING,
                statusLine = "Resumed",
                stopReason = null,
                canResume = false,
            )
        }
        checkpointStore.getCheckpoint(slot.taskId)?.let { cp ->
            checkpointStore.saveCheckpoint(cp.copy(status = CheckpointStatus.RUNNING, stopReason = null))
        }
        return true
    }

    private fun hydrateFromCheckpoints() {
        synchronized(stateLock) {
            checkpointStore.allCheckpoints().forEach { cp ->
                if (!activeSlots.containsKey(cp.taskId)) {
                    taskMap[cp.taskId] = cp.toTaskState(followUpQueue.countFor(cp.threadId))
                }
            }
            publishFlowsLocked()
        }
        notifyForegroundObserver()
    }

    private fun putState(state: NosihTaskState) {
        synchronized(stateLock) {
            taskMap[state.taskId] = state.copy(updatedAtMs = System.currentTimeMillis())
            publishFlowsLocked()
        }
        notifyForegroundObserver()
    }

    private fun mutateState(
        taskId: String,
        transform: (NosihTaskState) -> NosihTaskState,
    ): NosihTaskState? {
        val updated = synchronized(stateLock) {
            val current = taskMap[taskId] ?: return null
            val next = transform(current).copy(updatedAtMs = System.currentTimeMillis())
            taskMap[taskId] = next
            publishFlowsLocked()
            next
        }
        notifyForegroundObserver()
        return updated
    }

    private fun refreshFollowUpCount(threadId: String) {
        val count = followUpQueue.countFor(threadId)
        synchronized(stateLock) {
            taskMap.values.filter { it.threadId == threadId }.forEach { st ->
                taskMap[st.taskId] = st.copy(queuedFollowUps = count)
            }
            publishFlowsLocked()
        }
    }

    private fun isForegroundActiveSlotLocked(state: NosihTaskState): Boolean {
        if (!activeSlots.containsKey(state.taskId)) return false
        return state.phase == NosihTaskPhase.QUEUED ||
            state.phase == NosihTaskPhase.PREPARING ||
            state.phase == NosihTaskPhase.RUNNING ||
            state.phase == NosihTaskPhase.WAITING_APPROVAL ||
            state.phase == NosihTaskPhase.WAITING_TAKEOVER
    }

    private fun phasePriority(phase: NosihTaskPhase): Int = when (phase) {
        NosihTaskPhase.WAITING_TAKEOVER -> 6
        NosihTaskPhase.WAITING_APPROVAL -> 5
        NosihTaskPhase.RUNNING -> 4
        NosihTaskPhase.PREPARING -> 3
        NosihTaskPhase.QUEUED -> 2
        NosihTaskPhase.PAUSED -> 1
        else -> 0
    }

    private fun publishFlowsLocked() {
        val ordered = taskMap.values.sortedWith(
            compareByDescending<NosihTaskState> { isForegroundActiveSlotLocked(it) }
                .thenByDescending { phasePriority(it.phase) }
                .thenByDescending { it.updatedAtMs },
        )
        _tasks.value = ordered
        _activeTask.value = ordered.firstOrNull { isForegroundActiveSlotLocked(it) }
    }

    private fun notifyForegroundObserver() {
        val primary = _activeTask.value
        onForegroundStateNeeded(primary != null, primary)
    }

    private fun NosihTaskCheckpoint.toTaskState(queuedFollowUps: Int): NosihTaskState = NosihTaskState(
        taskId = taskId,
        threadId = threadId,
        goal = goal,
        phase = when (status) {
            CheckpointStatus.QUEUED -> NosihTaskPhase.QUEUED
            CheckpointStatus.RUNNING -> NosihTaskPhase.RUNNING
            CheckpointStatus.PAUSED -> NosihTaskPhase.PAUSED
            CheckpointStatus.WAITING_APPROVAL -> NosihTaskPhase.WAITING_APPROVAL
            CheckpointStatus.WAITING_TAKEOVER -> NosihTaskPhase.WAITING_TAKEOVER
            CheckpointStatus.STOPPED -> NosihTaskPhase.STOPPED
            CheckpointStatus.INTERRUPTED -> NosihTaskPhase.INTERRUPTED
            CheckpointStatus.COMPLETED -> NosihTaskPhase.COMPLETED
            CheckpointStatus.FAILED -> NosihTaskPhase.FAILED
        },
        stepIndex = stepIndex,
        maxSteps = maxSteps,
        statusLine = when {
            !lastReply.isNullOrBlank() && status == CheckpointStatus.COMPLETED -> lastReply
            !stopReason.isNullOrBlank() -> stopReason
            progressHistory.isNotEmpty() -> progressHistory.last().summary
            else -> status.name.lowercase().replaceFirstChar { it.uppercase() }
        },
        activePackage = activePackage,
        canResume = canResume,
        unattended = unattended,
        stopReason = stopReason,
        lastReply = lastReply,
        queuedFollowUps = queuedFollowUps,
        triggerWindowKey = triggerWindowKey,
        startedAtMs = createdAtMs,
        updatedAtMs = updatedAtMs,
    )
}
