package com.nosih.evolution

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.nosih.NosihRuntime
import java.util.Calendar
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

/**
 * WorkManager background worker that executes NOSIH's Night Evolution Engine while
 * respecting the user's [NightSchedulePolicy] (charging, idle, learning window, thermal,
 * storage, energy budget, and pauseAllLearning controls).
 */
class NightEvolutionWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        NosihRuntime.init(applicationContext)
        val triggerMode = inputData.getString(KEY_TRIGGER_MODE) ?: "nightly_scheduled"
        val manualDemo = inputData.getBoolean(KEY_MANUAL_DEMO, false)

        val policy = NosihRuntime.evolutionEngine.getSchedulePolicy()
        if (policy.pauseAllLearning && !manualDemo) {
            Log.i(TAG, "Night Evolution skipped by worker: pauseAllLearning=true")
            // Still record the paused session transparently through runCycle so Learning History tracks it
            val pausedRecord = try {
                NosihRuntime.evolutionEngine.runCycle(
                    triggerMode = triggerMode,
                    forceManualDemo = false,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
            return Result.success(
                workDataOf(
                    "status" to (pausedRecord?.status ?: NightSchedulePolicy.STATUS_PAUSED_USER_POLICY),
                    "paused_by_policy" to true,
                    "lora_steps" to 0,
                    "nodes_upserted" to 0,
                    "recall_score" to 0f,
                ),
            )
        }

        return try {
            val record = NosihRuntime.evolutionEngine.runCycle(
                triggerMode = triggerMode,
                forceManualDemo = manualDemo,
            )
            Log.i(
                TAG,
                "Night Evolution finished: status=${record.status}, loraSteps=${record.loraSteps}, " +
                    "recall=${record.evalRecallScore}, adapter=${record.adapterVersion}, paused=${record.pausedByPolicy}",
            )
            Result.success(
                workDataOf(
                    "status" to record.status,
                    "paused_by_policy" to record.pausedByPolicy,
                    "lora_steps" to record.loraSteps,
                    "nodes_upserted" to record.nodesUpserted,
                    "recall_score" to record.evalRecallScore,
                    "adapter_version" to (record.adapterVersion ?: "base"),
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            if (t is Error) throw t
            Log.w(TAG, "Night Evolution worker failed (attempt=$runAttemptCount): ${t.message}", t)
            if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
                Result.retry()
            } else {
                Result.failure(
                    workDataOf(
                        "status" to "FAILED_MAX_RETRIES",
                        "error" to (t.message ?: t.javaClass.simpleName),
                    ),
                )
            }
        }
    }

    companion object {
        private const val TAG = "NosihNightWorker"
        const val MAX_RETRY_ATTEMPTS = 3
        const val KEY_TRIGGER_MODE = "trigger_mode"
        const val KEY_MANUAL_DEMO = "manual_demo"
    }
}

/** Schedules both the nightly policy-enforced evolution cycle and on-demand manual runs. */
object NightEvolutionScheduler {
    private const val PERIODIC_WORK_NAME = "nosih_night_evolution_periodic"
    private const val IMMEDIATE_WORK_NAME = "nosih_night_evolution_now"

    fun ensureNightly(context: Context) {
        val policy = NightSchedulePolicyStore(context.applicationContext).load()
        scheduleWithPolicy(context, policy, ExistingPeriodicWorkPolicy.KEEP)
    }

    /** Re-applies WorkManager constraints immediately whenever the user updates [NightSchedulePolicy]. */
    fun applyPolicy(context: Context, policy: NightSchedulePolicy) {
        scheduleWithPolicy(context, policy.normalized(), ExistingPeriodicWorkPolicy.UPDATE)
    }

    private fun scheduleWithPolicy(
        context: Context,
        policy: NightSchedulePolicy,
        existingPolicy: ExistingPeriodicWorkPolicy,
    ) {
        val wm = WorkManager.getInstance(context.applicationContext)
        if (policy.pauseAllLearning) {
            wm.cancelUniqueWork(PERIODIC_WORK_NAME)
            return
        }

        val constraints = Constraints.Builder()
            .setRequiresCharging(policy.requiresCharging)
            .setRequiresDeviceIdle(policy.requiresIdle)
            .setRequiresBatteryNotLow(true)
            .setRequiresStorageNotLow(true)
            .build()

        val triggerLabel = if (policy.requiresIdle) "nightly_charging_idle" else "nightly_charging_only"
        val initialDelayMs = computeInitialDelayMillis(policy)
        val request = PeriodicWorkRequestBuilder<NightEvolutionWorker>(24, TimeUnit.HOURS, 2, TimeUnit.HOURS)
            .setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
            .setConstraints(constraints)
            .setInputData(
                workDataOf(
                    NightEvolutionWorker.KEY_TRIGGER_MODE to triggerLabel,
                    NightEvolutionWorker.KEY_MANUAL_DEMO to false,
                ),
            )
            .build()

        wm.enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            existingPolicy,
            request,
        )
    }

    /**
     * Pure helper computing the initial delay in milliseconds until the next scheduled
     * [NightSchedulePolicy.windowStartHour]. Returns `0L` if the device is already inside
     * the active learning window so WorkManager can run as soon as charging/idle constraints hold.
     */
    fun computeInitialDelayMillis(
        policy: NightSchedulePolicy,
        now: Calendar = Calendar.getInstance(),
    ): Long {
        val safe = policy.normalized()
        val currentHour = now.get(Calendar.HOUR_OF_DAY)
        if (safe.isWithinLearningWindow(currentHour)) return 0L
        val target = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, safe.windowStartHour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now.timeInMillis) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return (target.timeInMillis - now.timeInMillis).coerceAtLeast(0L)
    }

    fun triggerImmediateDemo(context: Context) {
        val request = OneTimeWorkRequestBuilder<NightEvolutionWorker>()
            .setInputData(
                workDataOf(
                    NightEvolutionWorker.KEY_TRIGGER_MODE to "manual_demo",
                    NightEvolutionWorker.KEY_MANUAL_DEMO to true,
                ),
            )
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            IMMEDIATE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }
}
