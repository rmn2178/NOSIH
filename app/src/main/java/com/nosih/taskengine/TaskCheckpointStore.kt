package com.nosih.taskengine

import com.nosih.core.run.RunId
import com.nosih.core.run.RunPhase
import com.nosih.core.run.RunStore
import com.nosih.core.run.StoredRun
import com.nosih.core.run.neverStartedScheduled
import com.nosih.core.run.putTakingOver
import com.nosih.core.workspace.AtomicFiles
import com.nosih.privacy.EncryptedStorageCodec
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Canonical 6-state persistent task lifecycle model for NOSIH long-running AI agents (Feature 6).
 * Persisted inside encrypted [NosihTaskCheckpoint] records across process kills and reboots.
 */
@Serializable
enum class PersistentTaskState {
    PENDING,
    RUNNING,
    WAITING_FOR_PERMISSION,
    PAUSED,
    COMPLETED,
    FAILED;

    fun isTerminal(): Boolean = this == COMPLETED || this == FAILED

    fun isResumable(): Boolean = this == PENDING || this == PAUSED || this == WAITING_FOR_PERMISSION || this == FAILED

    /** Validates legal persistent task state-machine transitions (Feature 6). */
    fun canTransitionTo(next: PersistentTaskState): Boolean = when (this) {
        PENDING -> next in setOf(PENDING, RUNNING, WAITING_FOR_PERMISSION, PAUSED, FAILED)
        RUNNING -> next in setOf(RUNNING, WAITING_FOR_PERMISSION, PAUSED, COMPLETED, FAILED)
        WAITING_FOR_PERMISSION -> next in setOf(WAITING_FOR_PERMISSION, RUNNING, PAUSED, FAILED)
        PAUSED -> next in setOf(PAUSED, PENDING, RUNNING, FAILED)
        COMPLETED -> next == COMPLETED
        FAILED -> next in setOf(FAILED, PENDING, RUNNING)
    }

    companion object {
        /** Backwards-compatible alias for earlier checkpoint callers. */
        @Deprecated("Use WAITING_FOR_PERMISSION", ReplaceWith("WAITING_FOR_PERMISSION"))
        val WAITING_PERMISSION: PersistentTaskState = WAITING_FOR_PERMISSION
    }
}

/** Granular persistent lifecycle status of a NOSIH task checkpoint. */
@Serializable
enum class CheckpointStatus {
    QUEUED,
    RUNNING,
    PAUSED,
    WAITING_APPROVAL,
    WAITING_TAKEOVER,
    STOPPED,
    INTERRUPTED,
    COMPLETED,
    FAILED;

    fun isTerminal(): Boolean = this == COMPLETED || this == FAILED

    fun isResumable(): Boolean = this == PAUSED ||
        this == WAITING_APPROVAL ||
        this == WAITING_TAKEOVER ||
        this == STOPPED ||
        this == INTERRUPTED ||
        this == FAILED

    /** Maps this granular status onto the canonical 6-state [PersistentTaskState] contract. */
    fun toPersistentTaskState(): PersistentTaskState = when (this) {
        QUEUED -> PersistentTaskState.PENDING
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

/** Single recorded progress milestone stored inside a checkpoint for clean task continuation. */
@Serializable
data class CheckpointProgressEntry(
    val stepIndex: Int,
    val summary: String,
    val packageName: String? = null,
    val succeeded: Boolean = true,
    val timestampMs: Long = System.currentTimeMillis(),
)

/**
 * Structured snapshot of an active, paused, stopped, or interrupted NOSIH task.
 *
 * Persisted on disk inside an AES-256-GCM encrypted envelope via [EncryptedStorageCodec]
 * so any stopped, interrupted, or process-killed task can cleanly resume where it left off.
 */
@Serializable
data class NosihTaskCheckpoint(
    val taskId: String,
    val threadId: String,
    val goal: String,
    val status: CheckpointStatus,
    val persistentState: PersistentTaskState = status.toPersistentTaskState(),
    val stepIndex: Int = 0,
    val maxSteps: Int = 40,
    val serializedHistory: String = "",
    val progressHistory: List<CheckpointProgressEntry> = emptyList(),
    val activePackage: String? = null,
    val stopReason: String? = null,
    val canResume: Boolean = false,
    val unattended: Boolean = false,
    val triggerWindowKey: String? = null,
    val lastReply: String? = null,
    val userText: String? = null,
    val followUpId: String? = null,
    val recordId: String? = null,
    val epoch: Long = 0L,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
) {
    fun toStoredRun(): StoredRun = StoredRun(
        id = RunId(taskId),
        threadId = threadId,
        goal = goal,
        phase = status.toRunPhase(stopReason),
        reply = lastReply,
        roundInProgress = status == CheckpointStatus.RUNNING,
        triggerWindowKey = triggerWindowKey,
        runSucceeded = when (status) {
            CheckpointStatus.COMPLETED -> true
            CheckpointStatus.FAILED -> false
            else -> null
        },
        userText = userText,
        followUpId = followUpId,
        recordId = recordId,
        epoch = epoch,
    )
}

/** Outcome of running startup/service-restart recovery over stored checkpoints. */
data class TaskRecoveryReport(
    val interruptedTasks: List<NosihTaskCheckpoint>,
    val resumableTasks: List<NosihTaskCheckpoint>,
    val neverStartedScheduledTasks: List<NosihTaskCheckpoint>,
)

@Serializable
private data class EncryptedCheckpointEnvelope(
    val version: Int = 1,
    val encryptedPayload: String,
)

@Serializable
private data class CheckpointFileState(
    val checkpoints: List<NosihTaskCheckpoint> = emptyList(),
)

/**
 * Encrypted, crash-safe checkpoint and run-state store for NOSIH background tasks.
 *
 * Encrypted run-state, checkpoint, and crash-recovery store built with NOSIH's
 * [EncryptedStorageCodec] (AES-256-GCM at rest) and [AtomicFiles] atomic replacement.
 * Implements `:nosih-core`'s [RunStore] so core run recovery and trigger handoff work seamlessly.
 */
class TaskCheckpointStore(
    private val file: File,
    private val codec: EncryptedStorageCodec = EncryptedStorageCodec(),
    private val maxRetainedCompleted: Int = MAX_RETAINED_COMPLETED,
    private val nowMs: () -> Long = System::currentTimeMillis,
) : RunStore {

    private val lock = Any()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val checkpoints = linkedMapOf<String, NosihTaskCheckpoint>()
    private val coreRuns = linkedMapOf<RunId, StoredRun>()

    init {
        loadFromDisk()
    }

    /** Saves or updates a rich [NosihTaskCheckpoint] atomically and encrypted on disk. */
    fun saveCheckpoint(checkpoint: NosihTaskCheckpoint) {
        synchronized(lock) {
            val stamped = checkpoint.copy(
                persistentState = checkpoint.status.toPersistentTaskState(),
                updatedAtMs = nowMs(),
            )
            checkpoints[stamped.taskId] = stamped
            coreRuns.putTakingOver(stamped.toStoredRun())
            pruneOldCompletedLocked()
            persistLocked()
        }
    }

    /**
     * Atomically transitions a stored task checkpoint to [status] (and its mapped
     * [PersistentTaskState]) and persists the encrypted snapshot to disk.
     */
    fun updateStatus(
        taskId: String,
        status: CheckpointStatus,
        stopReason: String? = null,
        activePackage: String? = null,
        canResume: Boolean? = null,
    ): NosihTaskCheckpoint? = synchronized(lock) {
        val current = checkpoints[taskId] ?: return null
        val updated = current.copy(
            status = status,
            persistentState = status.toPersistentTaskState(),
            stopReason = stopReason,
            activePackage = activePackage ?: current.activePackage,
            canResume = canResume ?: current.canResume,
            updatedAtMs = nowMs(),
        )
        checkpoints[taskId] = updated
        coreRuns[RunId(taskId)] = updated.toStoredRun()
        pruneOldCompletedLocked()
        persistLocked()
        updated
    }

    /** Returns all persisted checkpoints currently in the given canonical [PersistentTaskState]. */
    fun checkpointsByPersistentState(state: PersistentTaskState): List<NosihTaskCheckpoint> = synchronized(lock) {
        checkpoints.values
            .filter { it.status.toPersistentTaskState() == state }
            .sortedByDescending { it.updatedAtMs }
    }

    /** Appends a step milestone and updates stepIndex/activePackage/serializedHistory atomically. */
    fun recordStep(
        taskId: String,
        stepIndex: Int,
        summary: String,
        activePackage: String? = null,
        serializedHistory: String? = null,
        succeeded: Boolean = true,
    ): NosihTaskCheckpoint? = synchronized(lock) {
        val current = checkpoints[taskId] ?: return null
        val entry = CheckpointProgressEntry(
            stepIndex = stepIndex,
            summary = summary.take(MAX_SUMMARY_CHARS),
            packageName = activePackage,
            succeeded = succeeded,
            timestampMs = nowMs(),
        )
        val nextHistory = (current.progressHistory + entry).takeLast(MAX_PROGRESS_ENTRIES)
        val updated = current.copy(
            stepIndex = maxOf(current.stepIndex, stepIndex),
            activePackage = activePackage ?: current.activePackage,
            serializedHistory = serializedHistory ?: current.serializedHistory,
            progressHistory = nextHistory,
            updatedAtMs = nowMs(),
        )
        checkpoints[taskId] = updated
        coreRuns[RunId(taskId)] = updated.toStoredRun()
        persistLocked()
        updated
    }

    fun getCheckpoint(taskId: String): NosihTaskCheckpoint? = synchronized(lock) {
        checkpoints[taskId]
    }

    fun allCheckpoints(): List<NosihTaskCheckpoint> = synchronized(lock) {
        checkpoints.values.sortedByDescending { it.updatedAtMs }
    }

    /** Returns all stopped, paused, or interrupted tasks that can be cleanly resumed. */
    fun resumableCheckpoints(threadId: String? = null): List<NosihTaskCheckpoint> = synchronized(lock) {
        checkpoints.values
            .filter { cp ->
                cp.canResume &&
                    cp.status.isResumable() &&
                    (threadId == null || cp.threadId == threadId)
            }
            .sortedByDescending { it.updatedAtMs }
    }

    fun deleteCheckpoint(taskId: String): Boolean = synchronized(lock) {
        val removed = checkpoints.remove(taskId) != null
        coreRuns.remove(RunId(taskId))
        if (removed) persistLocked()
        removed
    }

    /**
     * NOSIH Process-Kill & Reboot Checkpoint Recovery:
     * On process restart or service recreation, marks any unfinished tasks not in [liveTaskIds]
     * as [CheckpointStatus.INTERRUPTED] with `canResume = true`, while preserving
     * never-started scheduled runs so [NosihTriggerRuntime] can re-dispatch their slot cleanly.
     */
    fun recoverAfterProcessRestart(liveTaskIds: Set<String> = emptySet()): TaskRecoveryReport {
        synchronized(lock) {
            val interrupted = mutableListOf<NosihTaskCheckpoint>()
            val neverStartedScheduled = mutableListOf<NosihTaskCheckpoint>()
            var dirty = false
            val now = nowMs()

            for (cp in checkpoints.values.toList()) {
                if (cp.taskId in liveTaskIds) continue
                val stored = cp.toStoredRun()
                if (stored.neverStartedScheduled) {
                    neverStartedScheduled += cp
                    continue
                }
                if (cp.status == CheckpointStatus.RUNNING ||
                    cp.status == CheckpointStatus.QUEUED ||
                    cp.status == CheckpointStatus.WAITING_APPROVAL ||
                    cp.status == CheckpointStatus.WAITING_TAKEOVER
                ) {
                    val updated = cp.copy(
                        status = CheckpointStatus.INTERRUPTED,
                        persistentState = CheckpointStatus.INTERRUPTED.toPersistentTaskState(),
                        stopReason = cp.stopReason ?: "Interrupted by system restart or background stop",
                        canResume = true,
                        updatedAtMs = now,
                    )
                    checkpoints[cp.taskId] = updated
                    coreRuns[RunId(cp.taskId)] = updated.toStoredRun()
                    interrupted += updated
                    dirty = true
                }
            }

            if (dirty) {
                persistLocked()
            }

            val resumable = checkpoints.values
                .filter { it.canResume && it.status.isResumable() }
                .sortedByDescending { it.updatedAtMs }

            return TaskRecoveryReport(
                interruptedTasks = interrupted,
                resumableTasks = resumable,
                neverStartedScheduledTasks = neverStartedScheduled,
            )
        }
    }

    /**
     * Builds a structured continuation prompt from a saved checkpoint so the agent loop
     * resumes cleanly from [NosihTaskCheckpoint.stepIndex] without repeating completed steps.
     */
    fun buildResumeContext(checkpoint: NosihTaskCheckpoint): String = buildString {
        appendLine("Resuming previously paused/interrupted task from step ${checkpoint.stepIndex}.")
        appendLine("Original goal: ${checkpoint.goal}")
        checkpoint.activePackage?.takeIf { it.isNotBlank() }?.let {
            appendLine("Last active app package: $it")
        }
        checkpoint.stopReason?.takeIf { it.isNotBlank() }?.let {
            appendLine("Previous stop reason: $it")
        }
        if (checkpoint.progressHistory.isNotEmpty()) {
            appendLine("Completed steps so far (verify current screen before repeating any side effect):")
            checkpoint.progressHistory.takeLast(12).forEach { entry ->
                val tag = if (entry.succeeded) "OK" else "FAILED"
                val pkgPart = entry.packageName?.let { " [$it]" }.orEmpty()
                appendLine("- Step ${entry.stepIndex} ($tag)$pkgPart: ${entry.summary}")
            }
        }
        if (checkpoint.serializedHistory.isNotBlank()) {
            appendLine("Prior serialized context:")
            appendLine(checkpoint.serializedHistory.takeLast(MAX_RESUME_HISTORY_CHARS))
        }
        append("Continue cleanly from the current screen state toward completing the original goal.")
    }

    // --- :nosih-core RunStore implementation ---

    override fun save(record: StoredRun) {
        synchronized(lock) {
            coreRuns.putTakingOver(record)
            val existing = checkpoints[record.id.value]
            val nextStatus = record.phase.toCheckpointStatus(record.runSucceeded, existing?.status ?: CheckpointStatus.QUEUED)
            val merged = if (existing != null) {
                existing.copy(
                    threadId = record.threadId,
                    goal = record.goal,
                    status = nextStatus,
                    persistentState = nextStatus.toPersistentTaskState(),
                    stopReason = (record.phase as? RunPhase.Paused)?.reason ?: existing.stopReason,
                    canResume = record.phase == RunPhase.Interrupted ||
                        record.phase is RunPhase.Paused ||
                        existing.canResume,
                    triggerWindowKey = record.triggerWindowKey ?: existing.triggerWindowKey,
                    lastReply = record.reply ?: existing.lastReply,
                    userText = record.userText ?: existing.userText,
                    followUpId = record.followUpId ?: existing.followUpId,
                    recordId = record.recordId ?: existing.recordId,
                    epoch = record.epoch,
                    updatedAtMs = nowMs(),
                )
            } else {
                NosihTaskCheckpoint(
                    taskId = record.id.value,
                    threadId = record.threadId,
                    goal = record.goal,
                    status = nextStatus,
                    persistentState = nextStatus.toPersistentTaskState(),
                    stopReason = (record.phase as? RunPhase.Paused)?.reason,
                    canResume = record.phase == RunPhase.Interrupted || record.phase is RunPhase.Paused,
                    triggerWindowKey = record.triggerWindowKey,
                    lastReply = record.reply,
                    userText = record.userText,
                    followUpId = record.followUpId,
                    recordId = record.recordId,
                    epoch = record.epoch,
                    createdAtMs = nowMs(),
                    updatedAtMs = nowMs(),
                )
            }
            checkpoints[merged.taskId] = merged
            pruneOldCompletedLocked()
            persistLocked()
        }
    }

    override fun get(id: RunId): StoredRun? = synchronized(lock) {
        coreRuns[id] ?: checkpoints[id.value]?.toStoredRun()
    }

    override fun all(): List<StoredRun> = synchronized(lock) {
        coreRuns.values.toList()
    }

    private fun loadFromDisk() {
        synchronized(lock) {
            if (!file.exists() || file.length() == 0L) return
            val parsed = runCatching {
                val rawText = file.readText(Charsets.UTF_8).trim()
                if (rawText.isEmpty()) return@runCatching CheckpointFileState()
                val decryptedJson = if (rawText.startsWith("{") && "\"encryptedPayload\"" in rawText) {
                    val envelope = json.decodeFromString<EncryptedCheckpointEnvelope>(rawText)
                    codec.decryptField(envelope.encryptedPayload)
                } else if (codec.isEncrypted(rawText)) {
                    codec.decryptField(rawText)
                } else {
                    // Graceful migration if a plaintext file ever existed.
                    rawText
                }
                // Backwards-compatible migration for checkpoints persisted with legacy "WAITING_PERMISSION"
                val migratedJson = decryptedJson.replace("\"WAITING_PERMISSION\"", "\"WAITING_FOR_PERMISSION\"")
                json.decodeFromString<CheckpointFileState>(migratedJson)
            }.onFailure {
                runCatching { AtomicFiles.quarantine(file, AtomicFiles.Quarantine.RenameCorrupt) }
            }.getOrNull() ?: return

            checkpoints.clear()
            coreRuns.clear()
            parsed.checkpoints.forEach { cp ->
                checkpoints[cp.taskId] = cp
                coreRuns[RunId(cp.taskId)] = cp.toStoredRun()
            }
        }
    }

    private fun persistLocked() {
        val stateJson = json.encodeToString(CheckpointFileState(checkpoints.values.toList()))
        val encrypted = codec.encryptField(stateJson)
        val envelopeJson = json.encodeToString(EncryptedCheckpointEnvelope(encryptedPayload = encrypted))
        file.parentFile?.mkdirs()
        AtomicFiles.write(
            target = file,
            text = envelopeJson,
            durable = true,
            move = AtomicFiles.Move.AtomicThenRename,
            fallback = AtomicFiles.Fallback.WriteDirect,
        )
    }

    private fun pruneOldCompletedLocked() {
        val completed = checkpoints.values
            .filter { it.status == CheckpointStatus.COMPLETED && !it.canResume }
            .sortedByDescending { it.updatedAtMs }
        if (completed.size <= maxRetainedCompleted) return
        completed.drop(maxRetainedCompleted).forEach { old ->
            checkpoints.remove(old.taskId)
            coreRuns.remove(RunId(old.taskId))
        }
    }

    companion object {
        private const val MAX_RETAINED_COMPLETED = 80
        private const val MAX_PROGRESS_ENTRIES = 64
        private const val MAX_SUMMARY_CHARS = 320
        private const val MAX_RESUME_HISTORY_CHARS = 4_000
    }
}

private fun CheckpointStatus.toRunPhase(stopReason: String?): RunPhase = when (this) {
    CheckpointStatus.QUEUED -> RunPhase.Queued
    CheckpointStatus.RUNNING -> RunPhase.Running
    CheckpointStatus.PAUSED -> RunPhase.Paused(stopReason ?: "paused")
    CheckpointStatus.WAITING_APPROVAL -> RunPhase.WaitingUser("approval")
    CheckpointStatus.WAITING_TAKEOVER -> RunPhase.WaitingUser("takeover")
    CheckpointStatus.STOPPED,
    CheckpointStatus.INTERRUPTED,
    -> RunPhase.Interrupted
    CheckpointStatus.COMPLETED,
    CheckpointStatus.FAILED,
    -> RunPhase.Ended
}

private fun RunPhase.toCheckpointStatus(
    runSucceeded: Boolean?,
    fallback: CheckpointStatus,
): CheckpointStatus = when (this) {
    RunPhase.Queued -> CheckpointStatus.QUEUED
    RunPhase.Preparing,
    RunPhase.Running,
    RunPhase.Finishing,
    RunPhase.Aftercare,
    -> CheckpointStatus.RUNNING
    is RunPhase.WaitingUser -> if (askId?.startsWith("tkov") == true) {
        CheckpointStatus.WAITING_TAKEOVER
    } else {
        CheckpointStatus.WAITING_APPROVAL
    }
    is RunPhase.Parked -> CheckpointStatus.PAUSED
    is RunPhase.Paused -> CheckpointStatus.PAUSED
    RunPhase.Interrupted -> CheckpointStatus.INTERRUPTED
    RunPhase.Ended -> when (runSucceeded) {
        true -> CheckpointStatus.COMPLETED
        false -> CheckpointStatus.FAILED
        null -> fallback.takeIf { it.isTerminal() } ?: CheckpointStatus.COMPLETED
    }
}
