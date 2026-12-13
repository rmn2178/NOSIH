package com.nosih.taskengine

import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.nosih.NosihRuntime
import com.nosih.app.AppGraph
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

/**
 * WorkManager boundary for NOSIH persistent long-running AI agents (Feature 6).
 *
 * Clear separation of responsibilities:
 * - [NosihTaskService] (Foreground Service): owns live active execution, WakeLock,
 *   silent VirtualDisplay audio muting, and real-time approval/takeover notifications.
 * - [NosihTaskRecoveryWorker] (WorkManager): owns cold-boot, reboot, timezone/clock-change,
 *   and OS process-kill recovery when the process is not yet alive in memory.
 *
 * Reconciles encrypted [TaskCheckpointStore] snapshots across all 6 [PersistentTaskState]
 * states (`PENDING`, `RUNNING`, `WAITING_FOR_PERMISSION`, `PAUSED`, `COMPLETED`, `FAILED`),
 * ensures interrupted tasks are marked resumable, and re-arms/dispatches scheduled triggers.
 */
class NosihTaskRecoveryWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val triggerAction = inputData.getString(KEY_TRIGGER_ACTION)

        val runtimeInitialized = runCatching {
            // Ensure AppGraph is bootstrapped first on cold boot / WorkManager process start
            // because NosihRuntime.init reads AppGraph.memories and AppGraph.http.
            AppGraph.init(applicationContext)
            NosihRuntime.init(applicationContext)
            NosihRuntime.isReady
        }.onFailure { if (it is CancellationException) throw it }.getOrDefault(false)

        if (runtimeInitialized) {
            val report = runCatching { NosihRuntime.taskCoordinator.recoverInterruptedTasks() }
                .onFailure { if (it is CancellationException) throw it }
                .getOrNull()
            // Surface a clean resumable notification if an active task survived a reboot/OS kill.
            if (report != null && report.interruptedTasks.isNotEmpty()) {
                runCatching {
                    val notifier = ConfirmationNotifier(applicationContext)
                    val latest = report.interruptedTasks.first()
                    NosihRuntime.taskCoordinator.tasks.value
                        .firstOrNull { it.taskId == latest.taskId }
                        ?.let { notifier.showCompletionAlert(it) }
                }.onFailure { if (it is CancellationException) throw it }
            }
            runCatching {
                when (triggerAction) {
                    NosihTriggerRuntime.ACTION_TRIGGER_ALARM,
                    Intent.ACTION_POWER_CONNECTED,
                    -> {
                        NosihRuntime.triggerRuntime.startOrRearm()
                        NosihRuntime.triggerRuntime.onAlarmFired()
                    }
                    else -> {
                        NosihRuntime.triggerRuntime.startOrRearm()
                    }
                }
            }.onFailure { if (it is CancellationException) throw it }
            return Result.success()
        }

        // Fallback when full runtime cannot initialize (e.g., direct-boot or isolated test context):
        // reconcile encrypted checkpoints directly on disk so state remains consistent.
        return runCatching {
            val store = TaskCheckpointStore(
                file = File(applicationContext.filesDir, CHECKPOINTS_REL_PATH),
            )
            store.recoverAfterProcessRestart(emptySet())
            Result.success()
        }.getOrElse { t ->
            if (t is CancellationException) throw t
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_RECOVERY_WORK = "nosih_task_recovery_once"
        private const val UNIQUE_HEALTH_CHECK_WORK = "nosih_task_recovery_periodic"
        private const val CHECKPOINTS_REL_PATH = "nosih/task_checkpoints.enc.json"
        const val KEY_TRIGGER_ACTION = "trigger_action"

        /**
         * Enqueues an immediate WorkManager recovery job (e.g. from [NosihTriggerAlarmReceiver]
         * when a boot, alarm, timezone, or power broadcast wakes a cold process).
         */
        fun enqueueRecovery(context: Context, triggerAction: String? = null) {
            runCatching {
                val request = OneTimeWorkRequestBuilder<NosihTaskRecoveryWorker>()
                    .setInputData(workDataOf(KEY_TRIGGER_ACTION to triggerAction))
                    .addTag(UNIQUE_RECOVERY_WORK)
                    .build()
                WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                    UNIQUE_RECOVERY_WORK,
                    ExistingWorkPolicy.REPLACE,
                    request,
                )
            }
        }

        /**
         * Ensures a lightweight 6-hour WorkManager reconciliation check is scheduled so
         * long-running agent schedules and encrypted checkpoints survive Doze and OS kills.
         */
        fun schedulePeriodicHealthCheck(context: Context) {
            runCatching {
                val request = PeriodicWorkRequestBuilder<NosihTaskRecoveryWorker>(
                    6L,
                    TimeUnit.HOURS,
                )
                    .addTag(UNIQUE_HEALTH_CHECK_WORK)
                    .build()
                WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                    UNIQUE_HEALTH_CHECK_WORK,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request,
                )
            }
        }
    }
}
