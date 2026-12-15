package com.nosih.taskengine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import android.app.ForegroundServiceStartNotAllowedException
import com.nosih.NosihRuntime
import com.nosih.R
import com.nosih.app.AppGraph
import com.nosih.core.action.ConfirmChoice
import com.nosih.pocket.NosihPocketGuard
import com.nosih.takeover.HumanTakeoverController
import com.nosih.takeover.NosihTakeoverActivity
import com.nosih.takeover.PendingInteraction
import com.nosih.takeover.TakeoverEvent
import com.nosih.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Reference-counted partial WakeLock helper for NOSIH background execution.
 * Keeps CPU awake during background task execution with a hard safety timeout.
 */
class KeepAwake(context: Context) {
    private val powerManager = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private val lock = Any()
    private var wakeLock: PowerManager.WakeLock? = null
    private var refCount = 0

    fun acquire(timeoutMs: Long = MAX_WAKELOCK_MS) {
        synchronized(lock) {
            refCount++
            val wl = wakeLock ?: powerManager?.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "NOSIH:TaskExecutionWakeLock",
            )?.apply {
                setReferenceCounted(false)
                wakeLock = this
            }
            if (wl != null && !wl.isHeld) {
                runCatching { wl.acquire(timeoutMs.coerceAtMost(MAX_WAKELOCK_MS)) }
            }
        }
    }

    fun release() {
        synchronized(lock) {
            if (refCount > 0) refCount--
            if (refCount == 0) {
                releaseAllLocked()
            }
        }
    }

    fun releaseAll() {
        synchronized(lock) {
            refCount = 0
            releaseAllLocked()
        }
    }

    fun isHeld(): Boolean = synchronized(lock) { wakeLock?.isHeld == true }

    private fun releaseAllLocked() {
        val wl = wakeLock ?: return
        if (wl.isHeld) {
            runCatching { wl.release() }
        }
    }

    companion object {
        private const val MAX_WAKELOCK_MS = 30 * 60_000L
    }
}

/**
 * Reference-counted background app audio muter for NOSIH silent runs.
 * Mutes media stream while unattended automation runs silently on a VirtualDisplay,
 * restoring the user's prior mute state cleanly on completion, takeover, or service stop.
 */
class AppMuter(context: Context) {
    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val lock = Any()
    private var muteDepth = 0
    private var didMuteStream = false

    fun muteForBackgroundRun() {
        synchronized(lock) {
            muteDepth++
            if (muteDepth == 1) {
                val am = audioManager ?: return
                val alreadyMuted = runCatching { am.isStreamMute(AudioManager.STREAM_MUSIC) }.getOrDefault(false)
                if (!alreadyMuted) {
                    runCatching {
                        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0)
                        didMuteStream = true
                    }
                }
            }
        }
    }

    fun unmuteAfterBackgroundRun() {
        synchronized(lock) {
            if (muteDepth > 0) muteDepth--
            if (muteDepth == 0) {
                restoreLocked()
            }
        }
    }

    fun forceRestore() {
        synchronized(lock) {
            muteDepth = 0
            restoreLocked()
        }
    }

    private fun restoreLocked() {
        if (!didMuteStream) return
        didMuteStream = false
        runCatching {
            audioManager?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
        }
    }
}

/**
 * Posts high-priority actionable notifications when a background task requires approval or human takeover
 * for NOSIH's human-in-the-loop safety gates.
 */
class ConfirmationNotifier(private val context: Context) {
    private val notificationManager =
        context.applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun ensureChannel() {
        val channel = NotificationChannel(
            CHANNEL_ALERTS,
            "NOSIH Action Approvals & Takeover",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Alerts when NOSIH needs your confirmation or human takeover for a sensitive step."
            enableVibration(true)
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun canUseFullScreenIntent(): Boolean {
        val pm = context.applicationContext.packageManager
        val pkgName = context.applicationContext.packageName
        val declared = runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    pkgName,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()),
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkgName, PackageManager.GET_PERMISSIONS)
            }
            info.requestedPermissions?.contains("android.permission.USE_FULL_SCREEN_INTENT") == true
        }.getOrDefault(false)
        if (!declared) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching { notificationManager.canUseFullScreenIntent() }.getOrDefault(false)
        } else {
            true
        }
    }

    fun showInteractionAlert(interaction: PendingInteraction) {
        ensureChannel()
        val openIntent = NosihTakeoverActivity.createIntent(context, interaction.requestId)
        val openPending = PendingIntent.getActivity(
            context,
            interaction.requestId.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_nosih)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(openPending)
        if (canUseFullScreenIntent()) {
            builder.setFullScreenIntent(openPending, true)
        }

        when (interaction) {
            is PendingInteraction.PendingApproval -> {
                builder
                    .setContentTitle("Approve ${interaction.riskCategory.displayLabel}")
                    .setContentText(interaction.actionSummary)
                    .setStyle(NotificationCompat.BigTextStyle().bigText("${interaction.reason}\n\n${interaction.actionSummary}"))
                    .addAction(
                        0,
                        "Approve Once",
                        NosihTaskService.actionPendingIntent(
                            context = context,
                            action = NosihTaskService.ACTION_APPROVE_ONCE,
                            taskId = interaction.taskId,
                            requestId = interaction.requestId,
                            requestCode = 401,
                        ),
                    )
                    .addAction(
                        0,
                        "Deny",
                        NosihTaskService.actionPendingIntent(
                            context = context,
                            action = NosihTaskService.ACTION_DENY_ACTION,
                            taskId = interaction.taskId,
                            requestId = interaction.requestId,
                            requestCode = 402,
                        ),
                    )
                    .addAction(0, "Review", openPending)
            }
            is PendingInteraction.PendingTakeover -> {
                builder
                    .setContentTitle("Human Takeover Needed: ${interaction.targetAppLabel}")
                    .setContentText(interaction.reason)
                    .setStyle(NotificationCompat.BigTextStyle().bigText("${interaction.reason}\n\n${interaction.instructions}"))
                    .addAction(0, "Take Over Now", openPending)
                    .addAction(
                        0,
                        "Stop Task",
                        NosihTaskService.actionPendingIntent(
                            context = context,
                            action = NosihTaskService.ACTION_STOP_TASK,
                            taskId = interaction.taskId,
                            requestCode = 403,
                        ),
                    )
            }
        }

        runCatching { notificationManager.notify(NOTIFICATION_ALERT_ID, builder.build()) }
    }

    fun showCompletionAlert(state: NosihTaskState) {
        ensureChannel()
        val openMain = PendingIntent.getActivity(
            context,
            state.taskId.hashCode(),
            NosihTaskService.mainActivityIntent(context, state.threadId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = when (state.phase) {
            NosihTaskPhase.COMPLETED -> "NOSIH finished: ${state.goal.take(40)}"
            NosihTaskPhase.STOPPED,
            NosihTaskPhase.INTERRUPTED,
            -> "NOSIH paused: ${state.goal.take(40)}"
            else -> "NOSIH task needs attention"
        }
        val builder = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_nosih)
            .setContentTitle(title)
            .setContentText(state.statusLine.ifBlank { state.goal })
            .setStyle(NotificationCompat.BigTextStyle().bigText(state.statusLine.ifBlank { state.goal }))
            .setContentIntent(openMain)
            .setAutoCancel(true)

        if (state.canResume) {
            builder.addAction(
                0,
                "Continue",
                NosihTaskService.actionPendingIntent(
                    context = context,
                    action = NosihTaskService.ACTION_CONTINUE_TASK,
                    taskId = state.taskId,
                    requestCode = 404,
                ),
            )
        }

        runCatching { notificationManager.notify(NOTIFICATION_COMPLETION_ID, builder.build()) }
    }

    fun cancelInteractionAlert() {
        runCatching { notificationManager.cancel(NOTIFICATION_ALERT_ID) }
    }

    companion object {
        const val CHANNEL_ALERTS = "nosih_task_alerts"
        private const val NOTIFICATION_ALERT_ID = 3202
        private const val NOTIFICATION_COMPLETION_ID = 3203
    }
}

/**
 * Production Android Foreground Service for NOSIH background task execution.
 *
 * Coordinates live execution alongside [NosihTaskRecoveryWorker] (WorkManager reboot/crash recovery):
 * - Keeps active background tasks alive with a dedicated foreground notification channel
 *   and interactive action buttons (Stop, Pause, Resume / Continue, Takeover).
 * - Holds partial WakeLock via [KeepAwake] and mutes silent VirtualDisplay runs via [AppMuter].
 * - Coordinates with [NosihPocketGuard] and [HumanTakeoverController] to prevent pocket leaks
 *   and surface urgent takeover/approval alerts.
 */
class NosihTaskService : Service() {

    // Use Dispatchers.Main (not immediate) so onCreate() never synchronously triggers stopSelf()
    // before onStartCommand() has promoted the service to foreground on Android 12–17.
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var notificationManager: NotificationManager
    private lateinit var keepAwake: KeepAwake
    private lateinit var appMuter: AppMuter
    private lateinit var confirmationNotifier: ConfirmationNotifier

    @Volatile private var foregroundStarted = false
    @Volatile private var startCommandReceived = false
    @Volatile private var lastObservedTaskId: String? = null
    @Volatile private var wakeLockHeldForActiveRun = false
    @Volatile private var audioMutedForActiveRun = false

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        keepAwake = KeepAwake(this)
        appMuter = AppMuter(this)
        confirmationNotifier = ConfirmationNotifier(this)
        ensureRunningChannel()
        confirmationNotifier.ensureChannel()
        observeAttachedControllers()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startCommandReceived = true
        // Handle cold-process notification action taps (e.g., Continue after process restart).
        if (coordinator == null) {
            runCatching {
                AppGraph.init(applicationContext)
                NosihRuntime.init(applicationContext)
            }
            if (coordinator != null) {
                observeAttachedControllers()
            }
        }
        val action = intent?.action
        val taskId = intent?.getStringExtra(EXTRA_TASK_ID)
        val requestId = intent?.getStringExtra(EXTRA_REQUEST_ID)

        when (action) {
            ACTION_STOP_TASK -> {
                coordinator?.stopTask(taskId, "Stopped from notification")
            }
            ACTION_PAUSE_TASK -> {
                coordinator?.pauseTask(taskId, "Paused from notification")
            }
            ACTION_RESUME_TASK,
            ACTION_CONTINUE_TASK,
            -> {
                val target = taskId ?: lastObservedTaskId
                if (target != null) {
                    coordinator?.resumeTask(target)
                } else {
                    coordinator?.resumeAll()
                }
            }
            ACTION_APPROVE_ONCE -> {
                takeoverController?.submitApproval(requestId, ConfirmChoice.Once)
                syncInteractionAlert(confirmationNotifier, takeoverController)
            }
            ACTION_DENY_ACTION -> {
                takeoverController?.submitApproval(requestId, ConfirmChoice.Deny)
                syncInteractionAlert(confirmationNotifier, takeoverController)
            }
            ACTION_OPEN_TAKEOVER -> {
                // Notification actions should launch NosihTakeoverActivity directly via PendingIntent.getActivity
                // (Android 12+ notification trampoline restriction). Keep fallback guarded here for internal callers.
                runCatching { startActivity(NosihTakeoverActivity.createIntent(this, requestId)) }
            }
            else -> {
                val active = coordinator?.activeTask?.value
                promoteToForeground(buildTaskNotification(active))
            }
        }

        val currentActive = coordinator?.activeTask?.value
        if (currentActive != null) {
            promoteToForeground(buildTaskNotification(currentActive))
        } else if (action == ACTION_START_FOREGROUND) {
            // Launched via startForegroundService(): satisfy Android's 5s startForeground() contract
            // immediately, then release the foreground notification cleanly if no active task remains.
            if (!foregroundStarted) {
                promoteToForeground(buildTaskNotification(null))
            }
            stopForegroundAndIdle()
        } else {
            // Satisfy startForeground() if invoked via PendingIntent.getForegroundService(), then stop cleanly.
            if (!foregroundStarted && (action == ACTION_CONTINUE_TASK || action == ACTION_RESUME_TASK)) {
                promoteToForeground(buildTaskNotification(null))
            }
            stopForegroundAndIdle()
        }

        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        serviceScope.cancel()
        wakeLockHeldForActiveRun = false
        audioMutedForActiveRun = false
        keepAwake.releaseAll()
        appMuter.forceRestore()
        confirmationNotifier.cancelInteractionAlert()
        // Do NOT call pocketGuard?.shutdown() here: NosihPocketGuard is a process-wide singleton
        // whose CompletionLockGate may have just scheduled a 1200ms post-completion screen lock.
        super.onDestroy()
    }

    private fun observeAttachedControllers() {
        val coord = coordinator
        if (coord != null) {
            serviceScope.launch {
                coord.activeTask.collectLatest { active ->
                    if (active != null) {
                        lastObservedTaskId = active.taskId
                        if (!wakeLockHeldForActiveRun) {
                            keepAwake.acquire()
                            wakeLockHeldForActiveRun = true
                        }
                        if (active.unattended && active.phase == NosihTaskPhase.RUNNING) {
                            if (!audioMutedForActiveRun) {
                                appMuter.muteForBackgroundRun()
                                audioMutedForActiveRun = true
                            }
                        } else if (active.phase == NosihTaskPhase.WAITING_TAKEOVER ||
                            active.phase == NosihTaskPhase.WAITING_APPROVAL
                        ) {
                            if (audioMutedForActiveRun) {
                                appMuter.forceRestore()
                                audioMutedForActiveRun = false
                            }
                        }
                        promoteToForeground(buildTaskNotification(active))
                    } else {
                        if (audioMutedForActiveRun) {
                            appMuter.forceRestore()
                            audioMutedForActiveRun = false
                        }
                        val finished = lastObservedTaskId?.let { id ->
                            coord.tasks.value.firstOrNull { it.taskId == id }
                        }
                        if (finished != null && !finished.phase.isActive()) {
                            confirmationNotifier.showCompletionAlert(finished)
                        }
                        val releaseLock: () -> Unit = {
                            wakeLockHeldForActiveRun = false
                            keepAwake.releaseAll()
                        }
                        pocketGuard?.let { pg ->
                            val id = lastObservedTaskId
                            if (id != null) {
                                pg.onTaskCompleted(id, releaseWakeLock = releaseLock)
                            } else {
                                releaseLock()
                            }
                        } ?: releaseLock()
                        // Only stop once onStartCommand() has run (avoids ForegroundServiceDidNotStartInTimeException
                        // if activeTask was already null during onCreate()).
                        if (startCommandReceived) {
                            stopForegroundAndIdle()
                        }
                    }
                }
            }
        }

        val takeover = takeoverController
        if (takeover != null) {
            serviceScope.launch {
                takeover.events.collectLatest { event ->
                    when (event) {
                        is TakeoverEvent.Requested -> {
                            appMuter.forceRestore()
                            audioMutedForActiveRun = false
                            pocketGuard?.onTakeoverStarted()
                            confirmationNotifier.showInteractionAlert(event.interaction)
                        }
                        is TakeoverEvent.ApprovalResolved -> {
                            syncInteractionAlert(confirmationNotifier, takeover)
                        }
                        is TakeoverEvent.TakeoverResolved -> {
                            pocketGuard?.onTakeoverEnded()
                            syncInteractionAlert(confirmationNotifier, takeover)
                        }
                    }
                }
            }
        }
    }

    private fun promoteToForeground(notification: Notification) {
        if (!foregroundStarted) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    startForeground(
                        NOTIFICATION_RUNNING_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                    )
                } else {
                    startForeground(NOTIFICATION_RUNNING_ID, notification)
                }
                foregroundStarted = true
            } catch (e: SecurityException) {
                // Respect Android 14–17 FGS permission/type restrictions without crashing;
                // post notification and hand off reconciliation to WorkManager.
                runCatching { notificationManager.notify(NOTIFICATION_RUNNING_ID, notification) }
                NosihTaskRecoveryWorker.enqueueRecovery(applicationContext)
                stopSelf()
            } catch (e: RuntimeException) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is ForegroundServiceStartNotAllowedException) {
                    runCatching { notificationManager.notify(NOTIFICATION_RUNNING_ID, notification) }
                    NosihTaskRecoveryWorker.enqueueRecovery(applicationContext)
                    stopSelf()
                } else {
                    throw e
                }
            }
        } else {
            runCatching { notificationManager.notify(NOTIFICATION_RUNNING_ID, notification) }
        }
    }

    private fun stopForegroundAndIdle() {
        if (foregroundStarted) {
            foregroundStarted = false
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
        stopSelf()
    }

    private fun buildTaskNotification(state: NosihTaskState?): Notification {
        val openMain = PendingIntent.getActivity(
            this,
            300,
            mainActivityIntent(this, state?.threadId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = when (state?.phase) {
            NosihTaskPhase.PAUSED -> "NOSIH paused"
            NosihTaskPhase.WAITING_APPROVAL -> "Approval required"
            NosihTaskPhase.WAITING_TAKEOVER -> "Human takeover required"
            NosihTaskPhase.QUEUED -> "NOSIH preparing task"
            NosihTaskPhase.RUNNING -> "NOSIH running (Step ${state.stepIndex})"
            else -> "NOSIH background engine"
        }
        val body = state?.let {
            val detail = it.statusLine.ifBlank { it.goal }
            "${it.goal.take(48)} — $detail"
        } ?: "Managing active background tasks"

        val builder = NotificationCompat.Builder(this, CHANNEL_RUNNING)
            .setSmallIcon(R.drawable.ic_stat_nosih)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openMain)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)

        if (state != null) {
            if (state.maxSteps > 0 && state.phase == NosihTaskPhase.RUNNING) {
                builder.setProgress(state.maxSteps, state.stepIndex.coerceAtMost(state.maxSteps), state.stepIndex == 0)
            }

            when (state.phase) {
                NosihTaskPhase.PAUSED -> {
                    builder.addAction(
                        0,
                        "Continue",
                        actionPendingIntent(this, ACTION_CONTINUE_TASK, state.taskId, requestCode = 311),
                    )
                    builder.addAction(
                        0,
                        "Stop",
                        actionPendingIntent(this, ACTION_STOP_TASK, state.taskId, requestCode = 312),
                    )
                }
                NosihTaskPhase.WAITING_TAKEOVER,
                NosihTaskPhase.WAITING_APPROVAL,
                -> {
                    val reqId = takeoverController?.findPendingForTask(state.taskId)?.requestId
                        ?: takeoverController?.pendingInteraction?.value?.requestId
                    val openTakeoverPending = PendingIntent.getActivity(
                        this,
                        313,
                        NosihTakeoverActivity.createIntent(this, reqId),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    builder.addAction(
                        0,
                        "Takeover",
                        openTakeoverPending,
                    )
                    builder.addAction(
                        0,
                        "Stop",
                        actionPendingIntent(this, ACTION_STOP_TASK, state.taskId, requestCode = 314),
                    )
                }
                else -> {
                    builder.addAction(
                        0,
                        "Pause",
                        actionPendingIntent(this, ACTION_PAUSE_TASK, state.taskId, requestCode = 315),
                    )
                    builder.addAction(
                        0,
                        "Stop",
                        actionPendingIntent(this, ACTION_STOP_TASK, state.taskId, requestCode = 316),
                    )
                }
            }
        }

        return builder.build()
    }

    private fun ensureRunningChannel() {
        val channel = NotificationChannel(
            CHANNEL_RUNNING,
            "NOSIH Active Background Tasks",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Persistent status and Pause/Stop/Takeover controls while NOSIH executes tasks."
            setShowBadge(false)
        }
        notificationManager.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_RUNNING = "nosih_task_running"
        private const val NOTIFICATION_RUNNING_ID = 3201

        const val ACTION_START_FOREGROUND = "com.nosih.taskengine.ACTION_START_FOREGROUND"
        const val ACTION_STOP_TASK = "com.nosih.taskengine.ACTION_STOP_TASK"
        const val ACTION_PAUSE_TASK = "com.nosih.taskengine.ACTION_PAUSE_TASK"
        const val ACTION_RESUME_TASK = "com.nosih.taskengine.ACTION_RESUME_TASK"
        const val ACTION_CONTINUE_TASK = "com.nosih.taskengine.ACTION_CONTINUE_TASK"
        const val ACTION_APPROVE_ONCE = "com.nosih.taskengine.ACTION_APPROVE_ONCE"
        const val ACTION_DENY_ACTION = "com.nosih.taskengine.ACTION_DENY_ACTION"
        const val ACTION_OPEN_TAKEOVER = "com.nosih.taskengine.ACTION_OPEN_TAKEOVER"

        const val EXTRA_TASK_ID = "com.nosih.taskengine.EXTRA_TASK_ID"
        const val EXTRA_REQUEST_ID = "com.nosih.taskengine.EXTRA_REQUEST_ID"

        @Volatile private var coordinator: NosihTaskCoordinator? = null
        @Volatile private var takeoverController: HumanTakeoverController? = null
        @Volatile private var pocketGuard: NosihPocketGuard? = null

        /** Wires runtime singletons into [NosihTaskService] (called by `NosihRuntime` at startup). */
        fun attachDependencies(
            taskCoordinator: NosihTaskCoordinator,
            humanTakeoverController: HumanTakeoverController,
            nosihPocketGuard: NosihPocketGuard,
        ) {
            coordinator = taskCoordinator
            takeoverController = humanTakeoverController
            pocketGuard = nosihPocketGuard
        }

        /** Starts [NosihTaskService] as a foreground service for an active task. */
        fun startForActiveTask(context: Context, taskId: String? = null) {
            val intent = Intent(context, NosihTaskService::class.java).apply {
                action = ACTION_START_FOREGROUND
                if (!taskId.isNullOrBlank()) putExtra(EXTRA_TASK_ID, taskId)
            }
            runCatching { ContextCompat.startForegroundService(context.applicationContext, intent) }
        }


        internal fun mainActivityIntent(context: Context, threadId: String? = null): Intent {
            val convId = threadId?.toLongOrNull()
            return if (convId != null) {
                MainActivity.openIntent(context, convId)
            } else {
                Intent(context, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP,
                )
            }
        }

        internal fun actionPendingIntent(
            context: Context,
            action: String,
            taskId: String? = null,
            requestId: String? = null,
            requestCode: Int,
        ): PendingIntent {
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            // Resume/Continue actions may be tapped from a notification after the service has stopped
            // in the background; use getForegroundService() to comply with Android 12–17 limits.
            if (action == ACTION_CONTINUE_TASK || action == ACTION_RESUME_TASK) {
                val serviceIntent = Intent(context, NosihTaskService::class.java).apply {
                    this.action = action
                    if (!taskId.isNullOrBlank()) putExtra(EXTRA_TASK_ID, taskId)
                    if (!requestId.isNullOrBlank()) putExtra(EXTRA_REQUEST_ID, requestId)
                }
                return PendingIntent.getForegroundService(context, requestCode, serviceIntent, flags)
            }
            // STOP, PAUSE, APPROVE, and DENY actions dispatch through an internal non-exported
            // BroadcastReceiver instead of PendingIntent.getService() to comply with Android 12+ limits.
            val broadcastIntent = Intent(context, NosihTaskActionReceiver::class.java).apply {
                this.action = action
                if (!taskId.isNullOrBlank()) putExtra(EXTRA_TASK_ID, taskId)
                if (!requestId.isNullOrBlank()) putExtra(EXTRA_REQUEST_ID, requestId)
            }
            return PendingIntent.getBroadcast(context, requestCode, broadcastIntent, flags)
        }

        private fun syncInteractionAlert(
            notifier: ConfirmationNotifier,
            controller: HumanTakeoverController?,
        ) {
            val next = controller?.pendingInteraction?.value
            if (next != null) {
                notifier.showInteractionAlert(next)
            } else {
                notifier.cancelInteractionAlert()
            }
        }

        internal fun handleBroadcastAction(context: Context, intent: Intent?) {
            val app = context.applicationContext ?: context
            if (coordinator == null) {
                runCatching {
                    AppGraph.init(app)
                    NosihRuntime.init(app)
                }
            }
            val action = intent?.action ?: return
            val taskId = intent.getStringExtra(EXTRA_TASK_ID)
            val requestId = intent.getStringExtra(EXTRA_REQUEST_ID)
            when (action) {
                ACTION_STOP_TASK -> coordinator?.stopTask(taskId, "Stopped from notification")
                ACTION_PAUSE_TASK -> coordinator?.pauseTask(taskId, "Paused from notification")
                ACTION_APPROVE_ONCE -> {
                    takeoverController?.submitApproval(requestId, ConfirmChoice.Once)
                    syncInteractionAlert(ConfirmationNotifier(app), takeoverController)
                }
                ACTION_DENY_ACTION -> {
                    takeoverController?.submitApproval(requestId, ConfirmChoice.Deny)
                    syncInteractionAlert(ConfirmationNotifier(app), takeoverController)
                }
                ACTION_RESUME_TASK,
                ACTION_CONTINUE_TASK,
                -> {
                    if (taskId != null) {
                        coordinator?.resumeTask(taskId)
                    } else {
                        coordinator?.resumeAll()
                    }
                }
            }
        }
    }
}

/**
 * Non-exported BroadcastReceiver handling notification action buttons (STOP, PAUSE, APPROVE, DENY)
 * without triggering background Service start restrictions on Android 12+.
 */
class NosihTaskActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pending = goAsync()
        val appContext = context.applicationContext ?: context
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                NosihTaskService.handleBroadcastAction(appContext, intent)
            } finally {
                pending.finish()
            }
        }
    }
}
