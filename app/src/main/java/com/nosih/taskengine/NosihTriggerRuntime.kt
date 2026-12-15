package com.nosih.taskengine

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.nosih.core.run.RunOrigin
import com.nosih.core.run.RunProvenance
import com.nosih.core.run.Attendance
import com.nosih.core.trigger.ConditionNotify
import com.nosih.core.trigger.ConditionOutcome
import com.nosih.core.trigger.EditedSchedule
import com.nosih.core.trigger.ExecutionWindow
import com.nosih.core.trigger.MemoryTriggerStore
import com.nosih.core.trigger.ScheduleAdmin
import com.nosih.core.trigger.Scheduled
import com.nosih.core.trigger.TriggerDefinition
import com.nosih.core.trigger.TriggerEngine
import com.nosih.core.trigger.TriggerSnapshot
import com.nosih.core.trigger.TriggerSource
import com.nosih.core.trigger.TriggerStore
import com.nosih.core.trigger.TriggerWindow
import com.nosih.core.trigger.TriggerWindowState
import com.nosih.core.trigger.afterCheck
import com.nosih.core.trigger.conditionCheckGoal
import com.nosih.core.trigger.nextCalendarAt
import com.nosih.core.trigger.normalizedCalendarTimes
import com.nosih.core.trigger.reopenedIfRanAndMoved
import com.nosih.core.trigger.rescheduledTo
import com.nosih.core.trigger.revertFire
import com.nosih.core.trigger.slotTaken
import com.nosih.core.trigger.upcoming
import com.nosih.core.workspace.AtomicFiles
import com.nosih.privacy.EncryptedStorageCodec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.ZoneId
import java.util.UUID

/**
 * Extra NOSIH-specific runtime constraints layered on top of `:nosih-core` [TriggerDefinition]
 * (such as charging-only night automation windows or app/event trigger tags).
 */
@Serializable
data class TriggerRuntimeConstraints(
    val requireCharging: Boolean = false,
    val eventFilterTag: String? = null,
    val watchedAppPackage: String? = null,
)

@Serializable
private data class TriggerStorePayload(
    val snapshot: TriggerSnapshot = TriggerSnapshot(emptyList(), emptyList()),
    val constraints: Map<String, TriggerRuntimeConstraints> = emptyMap(),
    val lastKnownZoneId: String = ZoneId.systemDefault().id,
)

@Serializable
private data class EncryptedTriggerEnvelope(
    val version: Int = 1,
    val encryptedPayload: String,
)

/**
 * Encrypted file-backed [TriggerStore] built with NOSIH's
 * [EncryptedStorageCodec] (AES-256-GCM) and [AtomicFiles] crash-safe atomic writes.
 */
class EncryptedFileTriggerStore(
    private val file: File,
    private val codec: EncryptedStorageCodec = EncryptedStorageCodec(),
) : TriggerStore {

    private val lock = Any()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private var memory = MemoryTriggerStore()
    private val constraints = linkedMapOf<String, TriggerRuntimeConstraints>()
    @Volatile private var lastZoneId: String = ZoneId.systemDefault().id
    @Volatile var canRunCharging: () -> Boolean = { true }

    init {
        load()
    }

    override fun upsert(trigger: TriggerDefinition) {
        synchronized(lock) {
            memory.upsert(trigger)
            persistLocked()
        }
    }

    fun upsertWithConstraints(trigger: TriggerDefinition, extra: TriggerRuntimeConstraints?) {
        synchronized(lock) {
            memory.upsert(trigger)
            if (extra != null) constraints[trigger.id] = extra else constraints.remove(trigger.id)
            persistLocked()
        }
    }

    fun edit(trigger: TriggerDefinition, original: TriggerDefinition? = null): Boolean = synchronized(lock) {
        val ok = memory.edit(trigger, original)
        if (ok) persistLocked()
        ok
    }

    override fun get(id: String): TriggerDefinition? = synchronized(lock) { memory.get(id) }

    override fun all(): List<TriggerDefinition> = synchronized(lock) { memory.all() }

    override fun windows(): List<TriggerWindow> = synchronized(lock) { memory.windows() }

    fun constraintsOf(id: String): TriggerRuntimeConstraints = synchronized(lock) {
        constraints[id] ?: TriggerRuntimeConstraints()
    }

    fun lastKnownZoneId(): String = lastZoneId

    fun setLastKnownZoneId(zoneId: String) {
        synchronized(lock) {
            if (lastZoneId != zoneId) {
                lastZoneId = zoneId
                persistLocked()
            }
        }
    }

    override fun claimDue(nowMs: Long, eligible: (TriggerDefinition) -> Boolean): List<TriggerWindow> =
        synchronized(lock) {
            // Keep uncharged charging-required triggers unclaimed/retryable instead of consuming
            // their slot and marking them terminally Skipped.
            val claimed = memory.claimDue(nowMs) { def ->
                (!(constraints[def.id]?.requireCharging == true) || canRunCharging()) && eligible(def)
            }
            if (claimed.isNotEmpty()) persistLocked()
            claimed
        }

    override fun claimNow(id: String, nowMs: Long): TriggerWindow? = synchronized(lock) {
        val claimed = memory.claimNow(id, nowMs)
        if (claimed != null) persistLocked()
        claimed
    }

    override fun mark(key: String, state: TriggerWindowState, reason: String?): Boolean = synchronized(lock) {
        val changed = memory.mark(key, state, reason)
        if (changed) persistLocked()
        changed
    }

    override fun retireDeliveredOneShots() {
        synchronized(lock) {
            memory.retireDeliveredOneShots()
            persistLocked()
        }
    }

    override fun remove(id: String) {
        synchronized(lock) {
            memory.remove(id)
            constraints.remove(id)
            persistLocked()
        }
    }

    private fun load() {
        synchronized(lock) {
            if (!file.exists() || file.length() == 0L) return
            val payload = runCatching {
                val raw = file.readText(Charsets.UTF_8).trim()
                if (raw.isEmpty()) return@runCatching TriggerStorePayload()
                val decrypted = if (raw.startsWith("{") && "\"encryptedPayload\"" in raw) {
                    val env = json.decodeFromString<EncryptedTriggerEnvelope>(raw)
                    codec.decryptField(env.encryptedPayload)
                } else if (codec.isEncrypted(raw)) {
                    codec.decryptField(raw)
                } else {
                    raw
                }
                json.decodeFromString<TriggerStorePayload>(decrypted)
            }.onFailure {
                runCatching { AtomicFiles.quarantine(file, AtomicFiles.Quarantine.RenameCorrupt) }
            }.getOrNull() ?: return

            memory = MemoryTriggerStore(payload.snapshot)
            constraints.clear()
            constraints.putAll(payload.constraints)
            lastZoneId = payload.lastKnownZoneId
        }
    }

    private fun persistLocked() {
        val payload = TriggerStorePayload(
            snapshot = memory.snapshot(),
            constraints = constraints.toMap(),
            lastKnownZoneId = lastZoneId,
        )
        val encrypted = codec.encryptField(json.encodeToString(payload))
        val envelope = json.encodeToString(EncryptedTriggerEnvelope(encryptedPayload = encrypted))
        file.parentFile?.mkdirs()
        AtomicFiles.write(
            target = file,
            text = envelope,
            durable = true,
            move = AtomicFiles.Move.AtomicThenRename,
            fallback = AtomicFiles.Fallback.WriteDirect,
        )
    }
}

/**
 * Scheduled & condition-driven trigger runtime for NOSIH.
 *
 * Wired directly to `:nosih-core`'s
 * [TriggerEngine], [TriggerDefinition], [ExecutionWindow], [ConditionCheck], and [ScheduleAdmin]:
 * - Supports one-shot, interval, daily, and weekly recurring schedules.
 * - Supports charging-only, idle-only, local [ExecutionWindow], and app/event-conditioned triggers.
 * - Encrypts all persisted schedules with [EncryptedStorageCodec].
 * - Schedules exact/inexact wake alarms via Android [AlarmManager] and dispatches fired
 *   triggers straight into [NosihTaskCoordinator].
 */
class NosihTriggerRuntime(
    context: Context,
    private val store: EncryptedFileTriggerStore,
    private val coordinator: NosihTaskCoordinator,
    private val onReminderDelivered: (TriggerDefinition) -> Unit = {},
    private val nowMs: () -> Long = System::currentTimeMillis,
) : ScheduleAdmin {

    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    private val _triggers = MutableStateFlow<List<TriggerDefinition>>(emptyList())
    val triggers: StateFlow<List<TriggerDefinition>> = _triggers.asStateFlow()

    private val _nextAlarmAtMs = MutableStateFlow<Long?>(null)
    val nextAlarmAtMs: StateFlow<Long?> = _nextAlarmAtMs.asStateFlow()

    @Volatile private var powerReceiverRegistered = false
    private val powerConnectedReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_POWER_CONNECTED) {
                val pending = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        onAlarmFired()
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }

    private val engine: TriggerEngine = TriggerEngine(
        store = store,
        scheduleAlarm = ::scheduleAlarmAt,
        isIdle = { coordinator.isIdle() },
        idleRetryMs = IDLE_RETRY_MS,
        paused = coordinator,
        dispatch = ::dispatchTriggerWindow,
    )

    init {
        store.canRunCharging = { isDeviceCharging() }
        activeRuntime = this
        registerPowerReceiver()
        publishState()
    }

    /** Call at app startup, boot completed, or timezone change to reconcile and re-arm alarms. */
    fun startOrRearm(currentZone: ZoneId = ZoneId.systemDefault()) {
        val prevZone = store.lastKnownZoneId()
        val now = nowMs()
        if (prevZone != currentZone.id) {
            engine.rezone(now, prevZone, currentZone)
            store.setLastKnownZoneId(currentZone.id)
        } else {
            engine.rearm(now)
        }
        store.retireDeliveredOneShots()
        NosihTaskRecoveryWorker.schedulePeriodicHealthCheck(appContext)
        publishState()
    }

    /** Invoked by [NosihTriggerAlarmReceiver] when an alarm fires or power/idle state changes. */
    fun onAlarmFired() {
        val now = nowMs()
        // Charging constraints are enforced in store.claimDue() so uncharged triggers stay deferred
        // and retryable until power is connected or the retry backoff expires.
        engine.fire(now)
        publishState()
    }

    /** Cancels any armed AlarmManager trigger wake and unregisters dynamic receivers (used on FullWipe). */
    fun cancelAlarms() {
        _nextAlarmAtMs.value = null
        cancelPendingAlarms(appContext)
        unregisterPowerReceiver()
    }

    /**
     * Fires any enabled event/app-conditioned trigger matching [packageName] or [eventTag]
     * if it is currently within its execution window and not paused.
     */
    fun onAppOrEventObserved(packageName: String? = null, eventTag: String? = null) {
        if (coordinator.paused()) return
        val now = nowMs()
        val matching = store.all().filter { def ->
            if (!def.enabled) return@filter false
            val extra = store.constraintsOf(def.id)
            val pkgMatch = !packageName.isNullOrBlank() && extra.watchedAppPackage == packageName
            val tagMatch = !eventTag.isNullOrBlank() && extra.eventFilterTag == eventTag
            (pkgMatch || tagMatch) &&
                (!extra.requireCharging || isDeviceCharging()) &&
                def.executionAtOrAfter(now) == now
        }
        matching.forEach { def ->
            val window = store.claimNow(def.id, now) ?: return@forEach
            try {
                if (dispatchTriggerWindowInternal(def, window)) {
                    store.mark(window.key, TriggerWindowState.Dispatched)
                }
            } catch (t: Throwable) {
                store.mark(window.key, TriggerWindowState.Unknown, "dispatch_failed:${t.javaClass.simpleName}")
            }
        }
        publishState()
    }

    /** Creates and schedules a one-shot trigger at [triggerAtMs]. */
    fun scheduleOneShot(
        goal: String,
        triggerAtMs: Long,
        threadId: String = NosihTaskRequest.DEFAULT_THREAD_ID,
        reminderText: String? = null,
        idleOnly: Boolean = false,
        requireCharging: Boolean = false,
        executionWindows: List<ExecutionWindow> = emptyList(),
        executionWindowZone: String? = if (executionWindows.isNotEmpty()) ZoneId.systemDefault().id else null,
        source: TriggerSource = TriggerSource.User,
    ): TriggerDefinition {
        val def = TriggerDefinition(
            id = newTriggerId(),
            threadId = threadId,
            goal = goal.trim(),
            nextAtMs = triggerAtMs,
            idleOnly = idleOnly,
            reminderText = reminderText,
            source = source,
            executionWindowZone = executionWindowZone,
            executionWindows = executionWindows,
        )
        store.upsertWithConstraints(def, TriggerRuntimeConstraints(requireCharging = requireCharging))
        engine.rearm(nowMs())
        publishState()
        return def
    }

    /** Creates and schedules a daily or weekly recurring calendar trigger (e.g. `08:30` on Mon–Fri). */
    fun scheduleCalendarRecurring(
        goal: String,
        clocks: List<String>,
        daysOfWeek: List<Int> = emptyList(),
        zone: ZoneId = ZoneId.systemDefault(),
        threadId: String = NosihTaskRequest.DEFAULT_THREAD_ID,
        conditionGoal: String? = null,
        notifyWhen: ConditionNotify = ConditionNotify.BecomesMet,
        cooldownMs: Long? = null,
        idleOnly: Boolean = false,
        requireCharging: Boolean = false,
        executionWindows: List<ExecutionWindow> = emptyList(),
        source: TriggerSource = TriggerSource.User,
    ): TriggerDefinition {
        val normalized = normalizedCalendarTimes(clocks)
        val now = nowMs()
        val firstAt = nextCalendarAt(normalized, zone.id, daysOfWeek, now)
        val def = TriggerDefinition(
            id = newTriggerId(),
            threadId = threadId,
            goal = goal.trim(),
            nextAtMs = firstAt,
            conditionGoal = conditionGoal?.trim()?.takeIf { it.isNotEmpty() },
            idleOnly = idleOnly,
            calendarTime = normalized.first(),
            calendarZone = zone.id,
            calendarDays = daysOfWeek.distinct().sorted(),
            notifyWhen = notifyWhen,
            cooldownMs = cooldownMs,
            calendarTimes = normalized,
            source = source,
            executionWindowZone = if (executionWindows.isNotEmpty()) zone.id else null,
            executionWindows = executionWindows,
        )
        store.upsertWithConstraints(def, TriggerRuntimeConstraints(requireCharging = requireCharging))
        engine.rearm(now)
        publishState()
        return def
    }

    /** Creates and schedules a fixed-interval recurring trigger (e.g. every 2 hours, optionally charging/idle only). */
    fun scheduleIntervalRecurring(
        goal: String,
        intervalMs: Long,
        firstAtMs: Long = nowMs() + intervalMs,
        threadId: String = NosihTaskRequest.DEFAULT_THREAD_ID,
        conditionGoal: String? = null,
        idleOnly: Boolean = false,
        requireCharging: Boolean = false,
        executionWindows: List<ExecutionWindow> = emptyList(),
        watchedAppPackage: String? = null,
        eventFilterTag: String? = null,
        source: TriggerSource = TriggerSource.User,
    ): TriggerDefinition {
        val def = TriggerDefinition(
            id = newTriggerId(),
            threadId = threadId,
            goal = goal.trim(),
            nextAtMs = firstAtMs,
            intervalMs = intervalMs,
            conditionGoal = conditionGoal?.trim()?.takeIf { it.isNotEmpty() },
            idleOnly = idleOnly,
            source = source,
            executionWindowZone = if (executionWindows.isNotEmpty()) ZoneId.systemDefault().id else null,
            executionWindows = executionWindows,
        )
        store.upsertWithConstraints(
            def,
            TriggerRuntimeConstraints(
                requireCharging = requireCharging,
                watchedAppPackage = watchedAppPackage,
                eventFilterTag = eventFilterTag,
            ),
        )
        engine.rearm(nowMs())
        publishState()
        return def
    }

    /**
     * Convenience Feature 6 scheduler for Task A (Personal research), Task B (Evening message
     * management summary), and Task C (Personal project progress & deadline tracker).
     */
    fun scheduleEveningMessageSummary(
        clock: String = "20:00",
        daysOfWeek: List<Int> = emptyList(),
        zone: ZoneId = ZoneId.systemDefault(),
        threadId: String = NosihTaskRequest.DEFAULT_THREAD_ID,
    ): TriggerDefinition = scheduleCalendarRecurring(
        goal = PersistentTaskPreset.EVENING_MESSAGE_SUMMARY.buildGoal(),
        clocks = listOf(clock),
        daysOfWeek = daysOfWeek,
        zone = zone,
        threadId = threadId,
    )

    fun scheduleProjectDeadlineTracker(
        clock: String = "09:00",
        daysOfWeek: List<Int> = emptyList(),
        zone: ZoneId = ZoneId.systemDefault(),
        threadId: String = NosihTaskRequest.DEFAULT_THREAD_ID,
    ): TriggerDefinition = scheduleCalendarRecurring(
        goal = PersistentTaskPreset.PROJECT_DEADLINE_TRACKER.buildGoal(),
        clocks = listOf(clock),
        daysOfWeek = daysOfWeek,
        zone = zone,
        threadId = threadId,
    )

    fun schedulePersonalResearchTask(
        topic: String,
        triggerAtMs: Long = nowMs() + 5_000L,
        idleOnly: Boolean = false,
        requireCharging: Boolean = false,
        threadId: String = NosihTaskRequest.DEFAULT_THREAD_ID,
    ): TriggerDefinition = scheduleOneShot(
        goal = PersistentTaskPreset.PERSONAL_RESEARCH.buildGoal(topic),
        triggerAtMs = triggerAtMs,
        threadId = threadId,
        idleOnly = idleOnly,
        requireCharging = requireCharging,
    )

    /** Previews the next [count] fire timestamps for a trigger definition. */
    fun previewUpcoming(triggerId: String, count: Int = 5): List<Long> {
        val def = store.get(triggerId) ?: return emptyList()
        return upcoming(def, nowMs(), count)
    }

    /** Called by [NosihTaskCoordinator] when a trigger-launched task finishes. */
    fun onTriggeredTaskFinished(windowKey: String, succeeded: Boolean, reason: String? = null) {
        val nextState = if (succeeded) TriggerWindowState.Delivered else TriggerWindowState.Failed
        store.mark(windowKey, nextState, reason)
        if (succeeded) {
            store.retireDeliveredOneShots()
        }
        engine.rearm(nowMs())
        publishState()
    }

    /**
     * Evaluates a condition-check outcome using `:nosih-core`'s [afterCheck] and dispatches
     * the main goal only when the condition transitions/matches per [ConditionNotify] and cooldown.
     */
    fun handleConditionOutcome(
        triggerId: String,
        windowKey: String,
        outcome: ConditionOutcome,
    ) {
        val def = store.get(triggerId) ?: return
        val now = nowMs()
        when (outcome) {
            is ConditionOutcome.Error -> {
                store.mark(windowKey, TriggerWindowState.Failed, outcome.reason)
            }
            is ConditionOutcome.Checked -> {
                val decision = def.afterCheck(outcome, now)
                store.upsert(decision.next)
                if (!decision.fire) {
                    store.mark(windowKey, TriggerWindowState.Skipped, decision.reason)
                } else {
                    try {
                        store.mark(windowKey, TriggerWindowState.ActionDispatched)
                        launchCoordinatorTask(decision.next, windowKey, decision.next.goal)
                    } catch (e: Exception) {
                        store.upsert(decision.next.revertFire(def))
                        store.mark(windowKey, TriggerWindowState.Failed, e.message ?: e::class.simpleName)
                    }
                }
            }
        }
        engine.rearm(now)
        publishState()
    }

    // --- :nosih-core ScheduleAdmin implementation ---

    override fun list(threadId: String): List<TriggerDefinition> =
        store.all().filter { threadId.isBlank() || it.threadId == threadId }

    override fun setEnabled(threadId: String, id: String, enabled: Boolean): Boolean {
        val def = store.get(id) ?: return false
        if (threadId.isNotBlank() && def.threadId != threadId) return false
        val ok = engine.setEnabled(id, enabled, nowMs())
        if (ok) publishState()
        return ok
    }

    override fun remove(threadId: String, id: String): Boolean {
        val def = store.get(id) ?: return false
        if (threadId.isNotBlank() && def.threadId != threadId) return false
        store.remove(id)
        engine.rearm(nowMs())
        publishState()
        return true
    }

    override fun reschedule(threadId: String, id: String, atMs: Long): Boolean {
        val def = store.get(id) ?: return false
        if (threadId.isNotBlank() && def.threadId != threadId) return false
        val moved = def.rescheduledTo(atMs, store.windows())
        store.upsert(moved)
        engine.rearm(nowMs())
        publishState()
        return true
    }

    override fun runNow(threadId: String, id: String): Boolean {
        val def = store.get(id) ?: return false
        if (threadId.isNotBlank() && def.threadId != threadId) return false
        val window = store.claimNow(id, nowMs()) ?: return false
        if (dispatchTriggerWindowInternal(def, window)) {
            store.mark(window.key, TriggerWindowState.Dispatched)
        }
        publishState()
        return true
    }

    override fun edit(
        threadId: String,
        id: String,
        change: (TriggerDefinition) -> TriggerDefinition,
    ): EditedSchedule? {
        val original = store.get(id) ?: return null
        if (threadId.isNotBlank() && original.threadId != threadId) return null
        val modified = change(original).reopenedIfRanAndMoved(original, store.windows())
        if (!store.edit(modified, original)) return null
        engine.rearm(nowMs())
        publishState()
        return EditedSchedule(plan = modified, scheduled = Scheduled(onTime = canScheduleExactAlarms()))
    }

    private fun dispatchTriggerWindow(def: TriggerDefinition, window: TriggerWindow) {
        dispatchTriggerWindowInternal(def, window)
    }

    /** Returns true only when an agent task was actually dispatched to [coordinator]. */
    private fun dispatchTriggerWindowInternal(def: TriggerDefinition, window: TriggerWindow): Boolean {
        val extra = store.constraintsOf(def.id)
        if (extra.requireCharging && !isDeviceCharging()) {
            // Keep uncharged windows retryable/deferred rather than terminal TriggerWindowState.Skipped.
            store.mark(window.key, TriggerWindowState.Unknown, "deferred_charging_required")
            scheduleAlarmAt(nowMs() + CHARGING_RETRY_MS)
            return false
        }

        // Fixed reminders deliver directly without consuming model tokens or opening VirtualDisplay.
        if (!def.reminderText.isNullOrBlank()) {
            onReminderDelivered(def)
            store.mark(window.key, TriggerWindowState.Delivered)
            store.retireDeliveredOneShots()
            return false
        }

        val checkGoal = def.conditionCheckGoal(ZoneId.systemDefault())
        val effectiveGoal = checkGoal ?: def.goal
        launchCoordinatorTask(def, window.key, effectiveGoal)
        return true
    }

    private fun launchCoordinatorTask(
        def: TriggerDefinition,
        windowKey: String,
        effectiveGoal: String,
    ) {
        // Do NOT call NosihTaskService.startForActiveTask() prematurely here: coordinator.submitTask()
        // invokes onForegroundStateNeeded once the task is genuinely queued/active (and avoids
        // starting a foreground service when THERMAL_GUARD defers the task).
        coordinator.submitTask(
            NosihTaskRequest(
                goal = effectiveGoal,
                threadId = def.threadId,
                unattended = true,
                triggerWindowKey = windowKey,
                provenance = RunProvenance(
                    origin = RunOrigin.Trigger,
                    attendance = Attendance.Unattended,
                ),
            ),
        )
    }

    private fun scheduleAlarmAt(atMs: Long?) {
        val now = nowMs()
        val effectiveAtMs = if (atMs != null && !isDeviceCharging() && atMs <= now + MIN_ALARM_LEAD_MS) {
            val windows = store.windows()
            val candidates = store.all().filter { it.enabled && !it.slotTaken(windows) }
            val hasDueChargingBlocked = candidates.any { def ->
                store.constraintsOf(def.id).requireCharging &&
                    def.nextAtMs <= now &&
                    def.executionAtOrAfter(now) <= now
            }
            if (hasDueChargingBlocked) {
                val nextRunnableAt = candidates
                    .filter { def -> !store.constraintsOf(def.id).requireCharging }
                    .minOfOrNull { def -> def.executionAtOrAfter(maxOf(now, def.nextAtMs)) }
                minOf(nextRunnableAt ?: Long.MAX_VALUE, now + CHARGING_RETRY_MS)
            } else {
                atMs
            }
        } else {
            atMs
        }
        _nextAlarmAtMs.value = effectiveAtMs
        val am = alarmManager ?: return
        val pi = alarmPendingIntent(appContext)
        if (effectiveAtMs == null) {
            am.cancel(pi)
            return
        }
        val triggerTime = effectiveAtMs.coerceAtLeast(now + MIN_ALARM_LEAD_MS)
        runCatching {
            if (canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pi)
            }
        }.onFailure {
            runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pi) }
        }
    }

    private fun registerPowerReceiver() {
        if (powerReceiverRegistered) return
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                powerConnectedReceiver,
                IntentFilter(Intent.ACTION_POWER_CONNECTED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            powerReceiverRegistered = true
        }
    }

    private fun unregisterPowerReceiver() {
        if (!powerReceiverRegistered) return
        runCatching { appContext.unregisterReceiver(powerConnectedReceiver) }
        powerReceiverRegistered = false
    }

    private fun canScheduleExactAlarms(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { alarmManager?.canScheduleExactAlarms() == true }.getOrDefault(false)
        } else {
            true
        }

    private fun isDeviceCharging(): Boolean {
        val bm = appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        return bm?.isCharging == true
    }

    private fun publishState() {
        _triggers.value = store.all().sortedBy { it.nextAtMs }
    }

    private fun newTriggerId(): String = "trg_${UUID.randomUUID().toString().take(10)}"

    companion object {
        const val ACTION_TRIGGER_ALARM = "com.nosih.taskengine.ACTION_TRIGGER_ALARM"
        private const val IDLE_RETRY_MS = 60_000L
        private const val CHARGING_RETRY_MS = 15 * 60_000L
        private const val MIN_ALARM_LEAD_MS = 1_000L
        private const val ALARM_REQUEST_CODE = 5101

        @Volatile
        var activeRuntime: NosihTriggerRuntime? = null

        internal fun cancelPendingAlarms(context: Context) {
            val app = context.applicationContext ?: context
            val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            runCatching { am.cancel(alarmPendingIntent(app)) }
        }

        internal fun alarmPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, NosihTriggerAlarmReceiver::class.java).apply {
                action = ACTION_TRIGGER_ALARM
            }
            return PendingIntent.getBroadcast(
                context,
                ALARM_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}

/**
 * BroadcastReceiver handling scheduled [AlarmManager] wakes, boot recovery, timezone shifts,
 * and charger-connected events for [NosihTriggerRuntime].
 */
class NosihTriggerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action
        val runtime = NosihTriggerRuntime.activeRuntime
        if (runtime == null) {
            // Cold-boot / post-process-kill wake: delegate safely to WorkManager recovery worker.
            NosihTaskRecoveryWorker.enqueueRecovery(context.applicationContext, action)
            return
        }
        // Use goAsync() + Dispatchers.IO so encrypted trigger persistence and alarm re-arming
        // do not block the main thread or get killed mid-dispatch on Android 14–17.
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (action) {
                    NosihTriggerRuntime.ACTION_TRIGGER_ALARM -> runtime.onAlarmFired()
                    Intent.ACTION_BOOT_COMPLETED,
                    Intent.ACTION_TIMEZONE_CHANGED,
                    Intent.ACTION_TIME_CHANGED,
                    -> runtime.startOrRearm()
                    Intent.ACTION_POWER_CONNECTED -> runtime.onAlarmFired()
                }
            } catch (_: Exception) {
                NosihTaskRecoveryWorker.enqueueRecovery(context.applicationContext, action)
            } finally {
                pending.finish()
            }
        }
    }
}
