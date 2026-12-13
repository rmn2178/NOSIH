package com.nosih.evolution

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Charging / idle trigger condition for NOSIH Adaptive Night Intelligence (Concept Feature 5). */
enum class NightTriggerCondition(val label: String) {
    /** Run whenever device is plugged in within window & thermal/energy budgets. */
    CHARGE_ONLY("Charge Only"),

    /** Default: run only when device is charging AND idle overnight. */
    CHARGE_AND_IDLE("Charge + Idle"),
    ;

    companion object {
        fun fromWire(value: String?): NightTriggerCondition =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: CHARGE_AND_IDLE
    }
}

/** Result of checking [NightSchedulePolicy] prior to executing a Night Evolution cycle. */
data class NightPolicyGateResult(
    val allowed: Boolean,
    val statusCode: String,
    val reason: String,
    val pausedByPolicy: Boolean = !allowed,
)

/**
 * User-configurable Adaptive Night Intelligence policy (Concept Feature 5 — Section 7).
 *
 * Exposes all 8 Adaptive Scheduling controls:
 * 1. Charge-only learning ([NightTriggerCondition.CHARGE_ONLY])
 * 2. Charge & idle learning ([NightTriggerCondition.CHARGE_AND_IDLE])
 * 3. Scheduled learning windows ([windowStartHour]..[windowEndHour])
 * 4. Wi-Fi-only internet retrieval ([wifiOnlyWebRetrieval])
 * 5. Maximum energy budget ([maxEnergyBudgetMah])
 * 6. Maximum temperature threshold ([maxTempCelsius])
 * 7. Maximum storage allocation for learning artifacts ([maxStorageAllocationMb])
 * 8. Pause all learning ([pauseAllLearning])
 *
 * Persisted in `SharedPreferences` via [NightSchedulePolicyStore] and enforced inside
 * [NightEvolutionEngine.runCycle] and [NightEvolutionWorker].
 */
data class NightSchedulePolicy(
    val triggerCondition: NightTriggerCondition = NightTriggerCondition.CHARGE_AND_IDLE,
    val windowStartHour: Int = 22,
    val windowEndHour: Int = 6,
    val wifiOnlyWebRetrieval: Boolean = true,
    val maxEnergyBudgetMah: Int = 120,
    val maxTempCelsius: Float = DEFAULT_MAX_TEMP_CELSIUS,
    val maxStorageAllocationMb: Int = 256,
    val pauseAllLearning: Boolean = false,
) {
    val requiresCharging: Boolean get() = true
    val requiresIdle: Boolean get() = triggerCondition == NightTriggerCondition.CHARGE_AND_IDLE

    fun normalized(): NightSchedulePolicy = copy(
        windowStartHour = windowStartHour.coerceIn(0, 23),
        windowEndHour = windowEndHour.coerceIn(0, 23),
        maxEnergyBudgetMah = maxEnergyBudgetMah.coerceIn(10, 2000),
        maxTempCelsius = if (maxTempCelsius.isFinite()) maxTempCelsius.coerceIn(30.0f, 45.0f) else DEFAULT_MAX_TEMP_CELSIUS,
        maxStorageAllocationMb = maxStorageAllocationMb.coerceIn(16, 4096),
    )

    /**
     * Evaluates whether [hourOfDay] (0..23) falls inside the configured overnight learning window.
     * Supports wrap-around overnight windows (e.g., 22 -> 6) as well as same-day windows (e.g., 1 -> 5).
     */
    fun isWithinLearningWindow(hourOfDay: Int): Boolean {
        val h = hourOfDay.coerceIn(0, 23)
        val start = windowStartHour.coerceIn(0, 23)
        val end = windowEndHour.coerceIn(0, 23)
        return when {
            start == end -> true // 24-hour window
            start < end -> h in start until end
            else -> h >= start || h < end
        }
    }

    /**
     * Returns true when overnight external retrieval (e.g., long-running task continuation)
     * is allowed under the user's [wifiOnlyWebRetrieval] setting.
     */
    fun isNetworkRetrievalAllowed(isWifiConnected: Boolean, hasAnyNetwork: Boolean = isWifiConnected): Boolean {
        if (!hasAnyNetwork) return false
        return if (wifiOnlyWebRetrieval) isWifiConnected else true
    }

    /**
     * Pure, JVM-testable policy gate evaluated before running Night Evolution.
     * Enforces pauseAllLearning, thermal ceiling (including non-finite sensor fail-safe),
     * learning storage cap, and (for scheduled runs) charging / Bypass Charging external power,
     * idle state, and learning window boundaries.
     */
    fun evaluateGate(
        currentHour: Int,
        isCharging: Boolean,
        isDeviceIdle: Boolean,
        batteryTempCelsius: Float,
        currentStorageMb: Long,
        forceManualDemo: Boolean = false,
        isBypassCharging: Boolean = false,
    ): NightPolicyGateResult {
        val safe = normalized()

        if (safe.pauseAllLearning) {
            return NightPolicyGateResult(
                allowed = false,
                statusCode = STATUS_PAUSED_USER_POLICY,
                reason = "Night Intelligence is paused by user policy (pauseAllLearning=true).",
                pausedByPolicy = true,
            )
        }

        if (!batteryTempCelsius.isFinite() || batteryTempCelsius >= safe.maxTempCelsius) {
            val tempLabel = if (batteryTempCelsius.isFinite()) {
                String.format(java.util.Locale.US, "%.1f°C", batteryTempCelsius)
            } else {
                "invalid-sensor"
            }
            return NightPolicyGateResult(
                allowed = false,
                statusCode = STATUS_PAUSED_THERMAL_POLICY,
                reason = "Thermal threshold reached ($tempLabel >= ${String.format(java.util.Locale.US, "%.1f", safe.maxTempCelsius)}°C limit).",
                pausedByPolicy = true,
            )
        }

        if (currentStorageMb >= safe.maxStorageAllocationMb.toLong()) {
            return NightPolicyGateResult(
                allowed = false,
                statusCode = STATUS_PAUSED_STORAGE_BUDGET,
                reason = "Storage allocation limit reached (${currentStorageMb}MB / ${safe.maxStorageAllocationMb}MB cap).",
                pausedByPolicy = true,
            )
        }

        val hasExternalPower = isCharging || isBypassCharging
        if (!forceManualDemo) {
            if (safe.requiresCharging && !hasExternalPower) {
                return NightPolicyGateResult(
                    allowed = false,
                    statusCode = STATUS_DEFERRED_NOT_CHARGING,
                    reason = "Deferred by schedule policy (${safe.triggerCondition.label}): device is not on charger or Bypass Charging.",
                    pausedByPolicy = true,
                )
            }
            if (safe.requiresIdle && !isDeviceIdle) {
                return NightPolicyGateResult(
                    allowed = false,
                    statusCode = STATUS_DEFERRED_DEVICE_ACTIVE,
                    reason = "Deferred by schedule policy (${safe.triggerCondition.label}): device is currently active.",
                    pausedByPolicy = true,
                )
            }
            if (!safe.isWithinLearningWindow(currentHour)) {
                return NightPolicyGateResult(
                    allowed = false,
                    statusCode = STATUS_DEFERRED_OUTSIDE_WINDOW,
                    reason = "Deferred: current hour ($currentHour:00) is outside learning window (${safe.windowStartHour}:00–${safe.windowEndHour}:00).",
                    pausedByPolicy = true,
                )
            }
        }

        return NightPolicyGateResult(
            allowed = true,
            statusCode = "ALLOWED",
            reason = if (forceManualDemo) {
                "Manual demo permitted under active thermal/storage policy (cap ${String.format(java.util.Locale.US, "%.1f", safe.maxTempCelsius)}°C, ${safe.maxEnergyBudgetMah}mAh)."
            } else {
                "Schedule policy satisfied (${safe.triggerCondition.label}, window ${safe.windowStartHour}:00–${safe.windowEndHour}:00)."
            },
            pausedByPolicy = false,
        )
    }

    companion object {
        const val DEFAULT_MAX_TEMP_CELSIUS = 39.0f

        const val STATUS_PAUSED_USER_POLICY = "PAUSED_BY_USER_POLICY"
        const val STATUS_PAUSED_THERMAL_POLICY = "PAUSED_THERMAL_POLICY"
        const val STATUS_PAUSED_STORAGE_BUDGET = "PAUSED_STORAGE_BUDGET"
        const val STATUS_DEFERRED_NOT_CHARGING = "DEFERRED_NOT_CHARGING"
        const val STATUS_DEFERRED_DEVICE_ACTIVE = "DEFERRED_DEVICE_ACTIVE"
        const val STATUS_DEFERRED_OUTSIDE_WINDOW = "DEFERRED_OUTSIDE_WINDOW"
    }
}

/** SharedPreferences-backed reactive store for [NightSchedulePolicy]. */
class NightSchedulePolicyStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    private val _policy = MutableStateFlow(readLocked())
    val policy: StateFlow<NightSchedulePolicy> = _policy.asStateFlow()

    fun load(): NightSchedulePolicy = synchronized(lock) {
        val loaded = readLocked()
        _policy.value = loaded
        loaded
    }

    fun update(next: NightSchedulePolicy): NightSchedulePolicy = synchronized(lock) {
        val clean = next.normalized()
        prefs.edit()
            .putString(KEY_TRIGGER_CONDITION, clean.triggerCondition.name)
            .putInt(KEY_WINDOW_START, clean.windowStartHour)
            .putInt(KEY_WINDOW_END, clean.windowEndHour)
            .putBoolean(KEY_WIFI_ONLY_WEB, clean.wifiOnlyWebRetrieval)
            .putInt(KEY_MAX_ENERGY_MAH, clean.maxEnergyBudgetMah)
            .putFloat(KEY_MAX_TEMP_C, clean.maxTempCelsius)
            .putInt(KEY_MAX_STORAGE_MB, clean.maxStorageAllocationMb)
            .putBoolean(KEY_PAUSE_ALL, clean.pauseAllLearning)
            .commit()
        _policy.value = clean
        clean
    }

    fun setPauseAllLearning(paused: Boolean): NightSchedulePolicy =
        update(load().copy(pauseAllLearning = paused))

    fun resetToDefaults(): NightSchedulePolicy = update(NightSchedulePolicy())

    private fun readLocked(): NightSchedulePolicy = NightSchedulePolicy(
        triggerCondition = NightTriggerCondition.fromWire(
            prefs.getString(KEY_TRIGGER_CONDITION, NightTriggerCondition.CHARGE_AND_IDLE.name),
        ),
        windowStartHour = prefs.getInt(KEY_WINDOW_START, 22),
        windowEndHour = prefs.getInt(KEY_WINDOW_END, 6),
        wifiOnlyWebRetrieval = prefs.getBoolean(KEY_WIFI_ONLY_WEB, true),
        maxEnergyBudgetMah = prefs.getInt(KEY_MAX_ENERGY_MAH, 120),
        maxTempCelsius = prefs.getFloat(KEY_MAX_TEMP_C, NightSchedulePolicy.DEFAULT_MAX_TEMP_CELSIUS),
        maxStorageAllocationMb = prefs.getInt(KEY_MAX_STORAGE_MB, 256),
        pauseAllLearning = prefs.getBoolean(KEY_PAUSE_ALL, false),
    ).normalized()

    companion object {
        private const val PREFS_NAME = "nosih_night_schedule_policy"
        private const val KEY_TRIGGER_CONDITION = "trigger_condition"
        private const val KEY_WINDOW_START = "window_start_hour"
        private const val KEY_WINDOW_END = "window_end_hour"
        private const val KEY_WIFI_ONLY_WEB = "wifi_only_web_retrieval"
        private const val KEY_MAX_ENERGY_MAH = "max_energy_budget_mah"
        private const val KEY_MAX_TEMP_C = "max_temp_celsius"
        private const val KEY_MAX_STORAGE_MB = "max_storage_allocation_mb"
        private const val KEY_PAUSE_ALL = "pause_all_learning"
    }
}
