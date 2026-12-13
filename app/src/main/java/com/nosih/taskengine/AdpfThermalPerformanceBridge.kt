/**
 * NOSIH Android Dynamic Performance Framework (ADPF) & Multi-Hour Sustained Soak Governor Bridge.
 *
 * Combines three thermal and scheduling layers for multi-hour autonomous on-device LLM execution:
 * 1. **Predictive Thermal Headroom (API 30+)**: Wraps `PowerManager.getThermalHeadroom(forecastSeconds)`
 *    with rate-limit-aware caching and `NaN` guards, plus `PowerManager.addThermalStatusListener`
 *    (API 29+) for immediate OS thermal status transitions.
 * 2. **Performance Hint Sessions (API 31+, minSdk 30 safe)**: Opens short-lived
 *    `android.os.PerformanceHintManager.Session` instances during active LLM prefill/decode bursts
 *    via an API-31 guard with reflection fallback so Prime/Big cores stay boosted without thermal
 *    overshoot.
 * 3. **Multi-Hour Sustained Soak Governor**: Tracks rolling chassis/battery thermal slope (`°C/min`)
 *    via least-squares regression, grants a **Bypass Charging thermal bonus** when plugged in
 *    without battery charging (e.g. iQOO 16 100W Direct Drive Bypass Charging), and enforces
 *    asymmetric **hysteresis recovery** so 2-8+ hour autonomous runs stay cool on iQOO 16's
 *    8.5K VC Ice Dome cooling system without thermal oscillation.
 */
package com.nosih.taskengine

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PerformanceHintManager
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.lang.reflect.Method
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Sustained thermal soak governance tier for multi-hour on-device autonomous agent sessions.
 * Escalates preemptively on rising thermal slope (`°C/min`) and recovers stepwise via asymmetric
 * hysteresis bands to avoid clock/pacing flapping.
 */
enum class SustainedSoakTier(
    val displayName: String,
    val basePacingDelayMs: Long,
    val targetDurationScale: Double,
) {
    NOMINAL(
        displayName = "Nominal Sustained",
        basePacingDelayMs = 0L,
        targetDurationScale = 1.00,
    ),
    PREEMPTIVE_CRUISE(
        displayName = "Preemptive Cruise",
        basePacingDelayMs = 650L,
        targetDurationScale = 1.15,
    ),
    SUSTAINED_THROTTLE(
        displayName = "Sustained Throttle",
        basePacingDelayMs = 1_600L,
        targetDurationScale = 1.35,
    ),
    COOLDOWN_HOLD(
        displayName = "Cooldown Hold",
        basePacingDelayMs = 3_500L,
        targetDurationScale = 1.60,
    ),
}

/**
 * Output of a single [MultiHourSustainedSoakGovernor.recordSample] evaluation.
 */
data class SustainedSoakDecision(
    val tier: SustainedSoakTier = SustainedSoakTier.NOMINAL,
    val currentTempCelsius: Float = 32.0f,
    val thermalSlopeCPerMin: Float = 0.0f,
    val effectiveSoftThrottleC: Float = 39.0f,
    val effectiveHardCutoffC: Float = 43.0f,
    val bypassChargingActive: Boolean = false,
    val bypassThermalBonusC: Float = 0.0f,
    val soakElapsedMinutes: Double = 0.0,
    val recommendedSoakPacingDelayMs: Long = 0L,
    val targetDurationScale: Double = 1.0,
    val hysteresisLocked: Boolean = false,
    val summary: String = "Nominal sustained thermal headroom",
)

/**
 * Pure, unit-testable **Multi-Hour Sustained Soak Governor** engineered for long-running (2-8+ hour)
 * autonomous agent sessions on flagship vapor-chamber handsets (such as **iQOO 16's 8.5K VC Ice Dome**
 * with **Bypass Charging**) as well as standard Android devices.
 *
 * Key properties:
 * - **Thermal Slope Tracking (`°C/min`)**: Fits an ordinary least-squares line over a rolling
 *   3-minute sample window to catch rising chassis heat early before OS thermal throttling trips.
 * - **Bypass Charging Thermal Bonus**: When plugged in with zero battery charging current, adds
 *   `+1.5°C` soft throttle headroom (`+0.5°C` hard cutoff margin on flagship 8.5K VC cooling) and
 *   trims preemptive pacing delay by 35% because no battery-charging joule heat is being generated.
 * - **Asymmetric Hysteresis Recovery**: Requires both a `>= 2.0°C` drop below the escalation point
 *   and a flat/negative thermal slope (`<= +0.05°C/min`) to step up one tier at a time.
 */
class MultiHourSustainedSoakGovernor(
    val isFlagshipVaporChamber: Boolean = false,
    val slopeWindowMs: Long = DEFAULT_SLOPE_WINDOW_MS,
) {
    private data class ThermalSample(val timestampMs: Long, val tempC: Float)

    private val lock = Any()
    private val samples = ArrayDeque<ThermalSample>()
    private var soakStartMs: Long = -1L
    private var currentTier: SustainedSoakTier = SustainedSoakTier.NOMINAL

    @Volatile
    var currentDecision: SustainedSoakDecision = SustainedSoakDecision(
        effectiveSoftThrottleC = baseSoftThrottleC(),
        effectiveHardCutoffC = baseHardCutoffC(),
    )
        private set

    fun baseSoftThrottleC(): Float =
        if (isFlagshipVaporChamber) FLAGSHIP_VC_SOFT_THROTTLE_C else STANDARD_SOFT_THROTTLE_C

    fun baseHardCutoffC(): Float =
        if (isFlagshipVaporChamber) FLAGSHIP_VC_HARD_CUTOFF_C else STANDARD_HARD_CUTOFF_C

    /** Starts or marks the continuous soak session clock if not already running. */
    fun startSoakSession(nowMs: Long) {
        synchronized(lock) {
            if (soakStartMs < 0L) {
                soakStartMs = nowMs
            }
        }
    }

    /** Resets soak timer, rolling thermal window, and hysteresis state cleanly between runs. */
    fun reset() {
        synchronized(lock) {
            samples.clear()
            soakStartMs = -1L
            currentTier = SustainedSoakTier.NOMINAL
            currentDecision = SustainedSoakDecision(
                effectiveSoftThrottleC = baseSoftThrottleC(),
                effectiveHardCutoffC = baseHardCutoffC(),
            )
        }
    }

    /**
     * Records a chassis/battery temperature sample and evaluates the multi-hour sustained soak tier,
     * thermal slope (`°C/min`), Bypass Charging thermal bonus, and hysteresis-guarded pacing delay.
     */
    fun recordSample(
        tempCelsius: Float,
        timestampMs: Long,
        bypassChargingActive: Boolean = false,
        thermalStatus: Int = PowerManager.THERMAL_STATUS_NONE,
        thermalHeadroom10s: Float? = null,
    ): SustainedSoakDecision = synchronized(lock) {
        val safeTemp = if (tempCelsius.isFinite()) tempCelsius.coerceIn(5.0f, 80.0f) else 32.0f
        if (soakStartMs < 0L) {
            soakStartMs = timestampMs
        }

        // Maintain monotonic rolling window
        if (samples.isNotEmpty() && timestampMs < samples.last().timestampMs) {
            samples.clear()
        }
        samples.addLast(ThermalSample(timestampMs, safeTemp))
        val windowCutoff = timestampMs - slopeWindowMs
        while (samples.size > MAX_SAMPLES || (samples.size > 2 && samples.first().timestampMs < windowCutoff)) {
            samples.removeFirst()
        }

        val slopeCPerMin = computeThermalSlopeCPerMinLocked()
        val elapsedMinutes = ((timestampMs - soakStartMs).coerceAtLeast(0L)) / 60_000.0

        val bypassBonusC = if (bypassChargingActive) BYPASS_CHARGING_SOFT_BONUS_C else 0.0f
        val effectiveSoftC = baseSoftThrottleC() + bypassBonusC
        val effectiveHardC = baseHardCutoffC() + if (bypassChargingActive && isFlagshipVaporChamber) 0.5f else 0.0f

        val severeOsThermal = thermalStatus >= PowerManager.THERMAL_STATUS_SEVERE ||
            (thermalHeadroom10s != null && thermalHeadroom10s.isFinite() && thermalHeadroom10s >= 0.98f)
        val moderateOsThermal = thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE ||
            (thermalHeadroom10s != null && thermalHeadroom10s.isFinite() && thermalHeadroom10s >= 0.88f)

        val previousTier = currentTier
        val nextTier = evaluateHysteresisTransition(
            current = currentTier,
            tempC = safeTemp,
            slopeCPerMin = slopeCPerMin,
            elapsedMinutes = elapsedMinutes,
            effectiveSoftC = effectiveSoftC,
            effectiveHardC = effectiveHardC,
            severeOsThermal = severeOsThermal,
            moderateOsThermal = moderateOsThermal,
        )
        currentTier = nextTier

        // Hysteresis locked when temperature has dipped below escalation threshold but not yet cleared recovery band
        val hysteresisLocked = nextTier == previousTier && nextTier != SustainedSoakTier.NOMINAL && when (nextTier) {
            SustainedSoakTier.COOLDOWN_HOLD -> safeTemp < (effectiveHardC - 1.0f) && !severeOsThermal
            SustainedSoakTier.SUSTAINED_THROTTLE -> safeTemp < effectiveSoftC && !moderateOsThermal
            SustainedSoakTier.PREEMPTIVE_CRUISE -> safeTemp < (effectiveSoftC - 1.0f) && slopeCPerMin < PREEMPTIVE_SLOPE_C_PER_MIN
            SustainedSoakTier.NOMINAL -> false
        }

        // Compute pacing delay: Bypass Charging trims preemptive delay by 35% below soft throttle
        // since zero battery-charging joule heat is entering the chassis.
        val rawDelayMs = when (nextTier) {
            SustainedSoakTier.NOMINAL -> 0L
            SustainedSoakTier.PREEMPTIVE_CRUISE -> {
                val slopeExtra = if (slopeCPerMin > PREEMPTIVE_SLOPE_C_PER_MIN) {
                    ((slopeCPerMin - PREEMPTIVE_SLOPE_C_PER_MIN) * 600.0).roundToLong().coerceIn(0L, 600L)
                } else {
                    0L
                }
                val base = nextTier.basePacingDelayMs + slopeExtra
                if (bypassChargingActive && safeTemp < effectiveSoftC) {
                    (base * 0.65).roundToLong()
                } else {
                    base
                }
            }
            SustainedSoakTier.SUSTAINED_THROTTLE -> {
                val slopeExtra = if (slopeCPerMin > 0.25f) {
                    (slopeCPerMin * 800.0).roundToLong().coerceIn(0L, 1_200L)
                } else {
                    0L
                }
                nextTier.basePacingDelayMs + slopeExtra
            }
            SustainedSoakTier.COOLDOWN_HOLD -> nextTier.basePacingDelayMs
        }

        val summary = buildString {
            append("${nextTier.displayName} (${String.format(Locale.US, "%.1f", safeTemp)}°C, ")
            append("slope ${String.format(Locale.US, "%+.2f", slopeCPerMin)}°C/min")
            if (bypassChargingActive) append(", Bypass +${String.format(Locale.US, "%.1f", bypassBonusC)}°C")
            if (hysteresisLocked) append(", hysteresis-cooling")
            if (elapsedMinutes >= 1.0) append(", soak ${String.format(Locale.US, "%.0f", elapsedMinutes)}m")
            append(")")
        }

        val decision = SustainedSoakDecision(
            tier = nextTier,
            currentTempCelsius = safeTemp,
            thermalSlopeCPerMin = slopeCPerMin,
            effectiveSoftThrottleC = effectiveSoftC,
            effectiveHardCutoffC = effectiveHardC,
            bypassChargingActive = bypassChargingActive,
            bypassThermalBonusC = bypassBonusC,
            soakElapsedMinutes = elapsedMinutes,
            recommendedSoakPacingDelayMs = rawDelayMs,
            targetDurationScale = nextTier.targetDurationScale,
            hysteresisLocked = hysteresisLocked,
            summary = summary,
        )
        currentDecision = decision
        decision
    }

    private fun evaluateHysteresisTransition(
        current: SustainedSoakTier,
        tempC: Float,
        slopeCPerMin: Float,
        elapsedMinutes: Double,
        effectiveSoftC: Float,
        effectiveHardC: Float,
        severeOsThermal: Boolean,
        moderateOsThermal: Boolean,
    ): SustainedSoakTier {
        // Immediate hard safety escalation to COOLDOWN_HOLD regardless of current tier
        if (severeOsThermal || tempC >= effectiveHardC - 1.0f) {
            return SustainedSoakTier.COOLDOWN_HOLD
        }

        val fastWarmRise = tempC >= (effectiveSoftC - 1.5f) && slopeCPerMin >= FAST_RISE_SLOPE_C_PER_MIN
        val preemptiveSlopeTrigger = tempC >= (effectiveSoftC - 2.0f) && slopeCPerMin >= PREEMPTIVE_SLOPE_C_PER_MIN
        val longSoakWarmTrigger = elapsedMinutes >= LONG_SOAK_THRESHOLD_MIN && tempC >= (effectiveSoftC - 1.0f)
        val recoverySlopeSafe = slopeCPerMin <= RECOVERY_MAX_SLOPE_C_PER_MIN

        return when (current) {
            SustainedSoakTier.NOMINAL -> when {
                tempC >= effectiveSoftC || fastWarmRise || moderateOsThermal -> SustainedSoakTier.SUSTAINED_THROTTLE
                preemptiveSlopeTrigger || longSoakWarmTrigger -> SustainedSoakTier.PREEMPTIVE_CRUISE
                else -> SustainedSoakTier.NOMINAL
            }
            SustainedSoakTier.PREEMPTIVE_CRUISE -> when {
                tempC >= effectiveSoftC || fastWarmRise || moderateOsThermal -> SustainedSoakTier.SUSTAINED_THROTTLE
                tempC <= (effectiveSoftC - HYSTERESIS_NOMINAL_DROP_C) && recoverySlopeSafe -> SustainedSoakTier.NOMINAL
                else -> SustainedSoakTier.PREEMPTIVE_CRUISE
            }
            SustainedSoakTier.SUSTAINED_THROTTLE -> when {
                tempC <= (effectiveSoftC - HYSTERESIS_THROTTLE_DROP_C) && !moderateOsThermal && recoverySlopeSafe ->
                    SustainedSoakTier.PREEMPTIVE_CRUISE
                else -> SustainedSoakTier.SUSTAINED_THROTTLE
            }
            SustainedSoakTier.COOLDOWN_HOLD -> when {
                tempC <= (effectiveHardC - HYSTERESIS_COOLDOWN_DROP_C) && !severeOsThermal && recoverySlopeSafe ->
                    SustainedSoakTier.SUSTAINED_THROTTLE
                else -> SustainedSoakTier.COOLDOWN_HOLD
            }
        }
    }

    /**
     * Ordinary least-squares linear regression slope in `°C/min` across the rolling sample deque.
     * Requires at least 2 samples spanning >= 5 seconds to prevent quantization jitter spikes.
     */
    private fun computeThermalSlopeCPerMinLocked(): Float {
        if (samples.size < 2) return 0.0f
        val t0 = samples.first().timestampMs
        val spanMs = samples.last().timestampMs - t0
        if (spanMs < MIN_SLOPE_SPAN_MS) return 0.0f

        var sumX = 0.0
        var sumY = 0.0
        var sumXX = 0.0
        var sumXY = 0.0
        val n = samples.size.toDouble()
        for (s in samples) {
            val xMin = (s.timestampMs - t0) / 60_000.0
            val y = s.tempC.toDouble()
            sumX += xMin
            sumY += y
            sumXX += xMin * xMin
            sumXY += xMin * y
        }
        val denom = (n * sumXX) - (sumX * sumX)
        if (abs(denom) < 1e-9) return 0.0f
        val slope = ((n * sumXY) - (sumX * sumY)) / denom
        return if (slope.isFinite()) slope.toFloat().coerceIn(-5.0f, 5.0f) else 0.0f
    }

    companion object {
        const val DEFAULT_SLOPE_WINDOW_MS = 180_000L // 3-minute rolling thermal window
        const val MIN_SLOPE_SPAN_MS = 5_000L
        const val MAX_SAMPLES = 60

        const val STANDARD_SOFT_THROTTLE_C = 39.0f
        const val STANDARD_HARD_CUTOFF_C = 43.0f
        const val FLAGSHIP_VC_SOFT_THROTTLE_C = 40.5f // iQOO 16 8.5K VC Ice Dome / iQOO 15 8K VC
        const val FLAGSHIP_VC_HARD_CUTOFF_C = 43.5f
        const val BYPASS_CHARGING_SOFT_BONUS_C = 1.5f

        const val PREEMPTIVE_SLOPE_C_PER_MIN = 0.35f
        const val FAST_RISE_SLOPE_C_PER_MIN = 0.75f
        const val RECOVERY_MAX_SLOPE_C_PER_MIN = 0.05f
        const val LONG_SOAK_THRESHOLD_MIN = 30.0

        const val HYSTERESIS_COOLDOWN_DROP_C = 3.0f
        const val HYSTERESIS_THROTTLE_DROP_C = 2.0f
        const val HYSTERESIS_NOMINAL_DROP_C = 3.5f
    }
}

/**
 * Live Android Dynamic Performance Framework (ADPF) thermal, hint-session, and multi-hour sustained
 * soak telemetry snapshot.
 *
 * - [thermalHeadroom10s]: 10-second predictive thermal headroom from `PowerManager.getThermalHeadroom(10)`
 *   where `1.0f` indicates imminent severe throttling, `< 0.75f` indicates safe thermal headroom,
 *   and `null` indicates the API is unsupported or returned `NaN` on this device.
 * - [thermalStatus]: Current `PowerManager.THERMAL_STATUS_*` level.
 * - [hintSessionActive]: Whether an ADPF `PerformanceHintManager.Session` is currently open.
 * - [recommendedPacingDelayMs]: Recommended inter-step cool-down delay combining ADPF & soak governor.
 * - [sustainedModeRecommended]: True when thermal pressure or multi-hour soak warrants efficiency pacing.
 * - [thermalSlopeCPerMin]: Rolling chassis/battery temperature slope in `°C/min`.
 * - [bypassChargingActive]: True when plugged in with direct SoC power (zero battery charging heat).
 * - [soakTier]: Active [SustainedSoakTier] managed by [MultiHourSustainedSoakGovernor].
 */
data class AdpfTelemetrySnapshot(
    val thermalHeadroom10s: Float? = null,
    val thermalStatus: Int = PowerManager.THERMAL_STATUS_NONE,
    val hintSessionActive: Boolean = false,
    val recommendedPacingDelayMs: Long = 0L,
    val sustainedModeRecommended: Boolean = false,
    val thermalSlopeCPerMin: Float = 0.0f,
    val bypassChargingActive: Boolean = false,
    val soakTier: SustainedSoakTier = SustainedSoakTier.NOMINAL,
    val soakElapsedMinutes: Double = 0.0,
    val effectiveSoftThrottleC: Float = MultiHourSustainedSoakGovernor.STANDARD_SOFT_THROTTLE_C,
)

/**
 * Real Android Dynamic Performance Framework (ADPF) bridge for NOSIH on-device LLM inference and
 * long-running multi-hour autonomous agent execution.
 */
class AdpfThermalPerformanceBridge(
    context: Context,
) {
    private val appContext: Context = context.applicationContext ?: context
    private val powerManager: PowerManager? =
        appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager

    private val closed = AtomicBoolean(false)
    private val sessionLock = Any()
    private val headroomLock = Any()
    private val activeTasks = ConcurrentHashMap.newKeySet<String>()

    /** Multi-hour sustained soak governor auto-calibrated for iQOO 16 8.5K VC / iQOO 15 8K VC cooling. */
    val soakGovernor: MultiHourSustainedSoakGovernor = MultiHourSustainedSoakGovernor(
        isFlagshipVaporChamber = detectFlagshipVaporChamber(),
    )

    private var activeSession: HintSessionHandle? = null
    private var activeSessionTids: IntArray = IntArray(0)
    private var activeSessionTargetNs: Long = 0L
    private var preferredUpdateRateNanos: Long = DEFAULT_PREFERRED_UPDATE_RATE_NS
    private var lastActualReportNanos: Long = 0L

    @Volatile private var lastHeadroomSampleUptimeMs: Long = 0L
    @Volatile private var lastKnownHeadroom10s: Float? = null
    @Volatile private var currentThermalStatus: Int = readInitialThermalStatus()

    private var thermalStatusListener: PowerManager.OnThermalStatusChangedListener? = null

    private val _adpfState = MutableStateFlow(
        buildSnapshot(
            headroom10s = null,
            thermalStatus = currentThermalStatus,
            hintSessionActive = false,
            soakDecision = soakGovernor.currentDecision,
        ),
    )

    /** Live ADPF thermal headroom, status, hint-session activity, and multi-hour soak pacing state. */
    val adpfState: StateFlow<AdpfTelemetrySnapshot> = _adpfState.asStateFlow()

    init {
        registerThermalStatusListener()
        getThermalHeadroom(forecastSeconds = DEFAULT_FORECAST_SECONDS, force = true)
        sampleBatteryAndSoakTelemetry()
    }

    /**
     * Queries `PowerManager.getThermalHeadroom(forecastSeconds)` (API 30+) safely.
     *
     * Returns a finite non-negative float where `1.0f` means severe throttling is imminent and
     * `< 0.75f` means safe thermal headroom, or `null` if unsupported / `NaN`.
     * Respects Android's internal ~10-second rate limit for default 10-second queries unless [force] is true.
     */
    fun getThermalHeadroom(
        forecastSeconds: Int = DEFAULT_FORECAST_SECONDS,
        force: Boolean = false,
    ): Float? {
        if (closed.get()) return lastKnownHeadroom10s
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val pm = powerManager ?: return null
        val clampedForecast = forecastSeconds.coerceIn(MIN_FORECAST_SECONDS, MAX_FORECAST_SECONDS)
        val isDefaultForecast = clampedForecast == DEFAULT_FORECAST_SECONDS

        synchronized(headroomLock) {
            val nowMs = SystemClock.uptimeMillis()
            if (isDefaultForecast &&
                !force &&
                lastHeadroomSampleUptimeMs > 0L &&
                nowMs - lastHeadroomSampleUptimeMs < HEADROOM_MIN_POLL_INTERVAL_MS
            ) {
                return lastKnownHeadroom10s
            }

            val raw = runCatching {
                pm.getThermalHeadroom(clampedForecast)
            }.onFailure { err ->
                Log.w(TAG, "getThermalHeadroom($clampedForecast) failed: ${err.javaClass.simpleName}")
            }.getOrNull()

            val valid = raw?.takeIf { it.isFinite() && it >= 0f }
            if (isDefaultForecast) {
                lastHeadroomSampleUptimeMs = nowMs
                lastKnownHeadroom10s = valid
                publishSnapshot()
            }
            return valid
        }
    }

    /**
     * Feeds an explicit chassis/battery temperature & Bypass Charging sample into the
     * [MultiHourSustainedSoakGovernor], updates ADPF target duration if active, and publishes
     * an updated [AdpfTelemetrySnapshot].
     */
    fun recordThermalSample(
        tempCelsius: Float,
        bypassChargingActive: Boolean = false,
        timestampMs: Long = SystemClock.uptimeMillis(),
    ): SustainedSoakDecision {
        if (closed.get()) return soakGovernor.currentDecision
        val decision = soakGovernor.recordSample(
            tempCelsius = tempCelsius,
            timestampMs = timestampMs,
            bypassChargingActive = bypassChargingActive,
            thermalStatus = currentThermalStatus,
            thermalHeadroom10s = lastKnownHeadroom10s,
        )
        if (decision.tier >= SustainedSoakTier.SUSTAINED_THROTTLE) {
            relaxActiveSessionOnThermalEscalation()
        }
        publishSnapshot()
        return decision
    }

    /**
     * Samples live Android `ACTION_BATTERY_CHANGED` temperature + plugged/bypass status and feeds it
     * into [soakGovernor]. Safe under headless/test contexts where sticky broadcasts may be null.
     */
    fun sampleBatteryAndSoakTelemetry(): SustainedSoakDecision {
        if (closed.get()) return soakGovernor.currentDecision
        val intent = runCatching {
            appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull() ?: return soakGovernor.currentDecision

        val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1)
        if (tempTenths !in 50..900) return soakGovernor.currentDecision
        val tempC = tempTenths / 10.0f
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val bm = runCatching { appContext.getSystemService(BatteryManager::class.java) }.getOrNull()
        val currentNowUa = runCatching { bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) }.getOrNull()
        val bypass = plugged && (
            status == BatteryManager.BATTERY_STATUS_NOT_CHARGING ||
                (status == BatteryManager.BATTERY_STATUS_FULL && currentNowUa != null && abs(currentNowUa) <= 150_000)
            )
        return recordThermalSample(
            tempCelsius = tempC,
            bypassChargingActive = bypass,
            timestampMs = SystemClock.uptimeMillis(),
        )
    }

    /**
     * Opens (or updates) a short-lived ADPF `PerformanceHintManager.Session` (API 31+) for an
     * active LLM prefill/decode burst so the Android scheduler boosts Prime/Big cores for [workerTids]
     * while respecting thermal headroom and sustained soak governor pacing to prevent overshoot.
     *
     * @return `true` if a hint session is active after this call, `false` on API 30 or unsupported devices.
     */
    fun beginInferenceBurst(
        targetWorkDurationNs: Long = DEFAULT_TARGET_WORK_DURATION_NS,
        workerTids: IntArray = intArrayOf(Process.myTid()),
    ): Boolean {
        if (closed.get()) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false

        val cleanTids = sanitizeWorkerTids(workerTids)
        val effectiveTargetNs = thermallyAdjustedTargetNs(
            targetWorkDurationNs.coerceAtLeast(MIN_TARGET_WORK_DURATION_NS),
        )

        val isActive = synchronized(sessionLock) {
            if (closed.get()) return false
            val existing = activeSession
            if (existing != null && activeSessionTids.contentEquals(cleanTids)) {
                if (effectiveTargetNs != activeSessionTargetNs) {
                    if (existing.updateTargetWorkDuration(effectiveTargetNs)) {
                        activeSessionTargetNs = effectiveTargetNs
                    }
                }
                true
            } else {
                closeSessionLocked()
                val created = openHintSession(cleanTids, effectiveTargetNs)
                if (created != null) {
                    activeSession = created
                    activeSessionTids = cleanTids
                    activeSessionTargetNs = effectiveTargetNs
                    preferredUpdateRateNanos = created.preferredUpdateRateNanos
                        .takeIf { it > 0L }
                        ?: DEFAULT_PREFERRED_UPDATE_RATE_NS
                    lastActualReportNanos = 0L
                    true
                } else {
                    false
                }
            }
        }
        publishSnapshot()
        return isActive
    }

    /**
     * Reports actual LLM prefill/decode burst work duration in nanoseconds to the active ADPF
     * `PerformanceHintManager.Session`, rate-limited by the device's preferred update interval.
     */
    fun reportActualWorkDuration(actualNs: Long): Boolean {
        if (closed.get() || actualNs <= 0L) return false
        return synchronized(sessionLock) {
            val session = activeSession ?: return false
            val nowNs = SystemClock.elapsedRealtimeNanos()
            if (lastActualReportNanos > 0L && nowNs - lastActualReportNanos < preferredUpdateRateNanos) {
                return false
            }
            val reported = session.reportActualWorkDuration(actualNs)
            if (reported) {
                lastActualReportNanos = nowNs
            }
            reported
        }
    }

    /** Updates the target work duration of an active ADPF hint session in nanoseconds. */
    fun updateTargetWorkDuration(targetWorkDurationNs: Long): Boolean {
        if (closed.get() || targetWorkDurationNs <= 0L) return false
        val effectiveTargetNs = thermallyAdjustedTargetNs(
            targetWorkDurationNs.coerceAtLeast(MIN_TARGET_WORK_DURATION_NS),
        )
        return synchronized(sessionLock) {
            val session = activeSession ?: return false
            val updated = session.updateTargetWorkDuration(effectiveTargetNs)
            if (updated) {
                activeSessionTargetNs = effectiveTargetNs
            }
            updated
        }
    }

    /** Closes the active ADPF `PerformanceHintManager.Session` at the end of an inference burst. */
    fun endInferenceBurst() {
        synchronized(sessionLock) {
            closeSessionLocked()
        }
        publishSnapshot()
    }

    /** Notifies ADPF that an autonomous task has started and refreshes thermal headroom & soak telemetry. */
    fun onTaskStarted(taskId: String) {
        if (closed.get()) return
        val wasEmpty = activeTasks.isEmpty()
        activeTasks.add(taskId)
        if (wasEmpty) {
            soakGovernor.startSoakSession(SystemClock.uptimeMillis())
        }
        getThermalHeadroom(forecastSeconds = DEFAULT_FORECAST_SECONDS, force = false)
        sampleBatteryAndSoakTelemetry()
    }

    /**
     * Notifies ADPF that an autonomous task has stopped.
     * Automatically closes any open hint session and resets the soak session clock once idle.
     */
    fun onTaskStopped(taskId: String) {
        activeTasks.remove(taskId)
        if (activeTasks.isEmpty()) {
            endInferenceBurst()
            soakGovernor.reset()
            publishSnapshot()
        }
    }

    /**
     * Refreshes 10-second thermal headroom and battery/soak telemetry (respecting rate limits) and
     * returns the predictive inter-step pacing delay in milliseconds when `thermalHeadroom10s >= 0.90f`,
     * thermal status is `THERMAL_STATUS_SEVERE` or higher, or the [MultiHourSustainedSoakGovernor]
     * detects a rising multi-hour soak thermal slope requiring preemptive pacing.
     */
    fun evaluatePredictivePacingDelayMs(): Long {
        if (closed.get()) return 0L
        getThermalHeadroom(forecastSeconds = DEFAULT_FORECAST_SECONDS, force = false)
        sampleBatteryAndSoakTelemetry()
        val snap = _adpfState.value
        val soakDecision = soakGovernor.currentDecision
        val headroomTriggers =
            snap.thermalHeadroom10s != null &&
                snap.thermalHeadroom10s >= PREDICTIVE_PACING_HEADROOM_THRESHOLD
        val statusTriggers = snap.thermalStatus >= PowerManager.THERMAL_STATUS_SEVERE
        val soakTriggers = soakDecision.tier != SustainedSoakTier.NOMINAL
        return when {
            headroomTriggers || statusTriggers -> maxOf(snap.recommendedPacingDelayMs, soakDecision.recommendedSoakPacingDelayMs)
            soakTriggers -> soakDecision.recommendedSoakPacingDelayMs
            else -> 0L
        }
    }

    /** Unregisters thermal listeners, closes any active hint session, and releases resources. */
    fun shutdown() {
        if (!closed.compareAndSet(false, true)) return
        unregisterThermalStatusListener()
        activeTasks.clear()
        soakGovernor.reset()
        synchronized(sessionLock) {
            closeSessionLocked()
        }
        _adpfState.update { it.copy(hintSessionActive = false) }
    }

    private fun detectFlagshipVaporChamber(): Boolean = runCatching {
        val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MODEL.orEmpty().uppercase(Locale.US)
        } else {
            Build.HARDWARE.orEmpty().uppercase(Locale.US)
        }
        val model = Build.MODEL.orEmpty().uppercase(Locale.US)
        soc.contains("SM8975") ||
            soc.contains("SM8850") ||
            model.contains("IQOO 16") ||
            model.contains("IQOO 15")
    }.getOrDefault(false)

    private fun readInitialThermalStatus(): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return PowerManager.THERMAL_STATUS_NONE
        return runCatching {
            powerManager?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE
        }.getOrDefault(PowerManager.THERMAL_STATUS_NONE)
    }

    private fun registerThermalStatusListener() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val pm = powerManager ?: return
        val listener = PowerManager.OnThermalStatusChangedListener { status ->
            if (closed.get()) return@OnThermalStatusChangedListener
            currentThermalStatus = status
            if (status >= PowerManager.THERMAL_STATUS_SEVERE) {
                relaxActiveSessionOnThermalEscalation()
            }
            publishSnapshot()
            getThermalHeadroom(forecastSeconds = DEFAULT_FORECAST_SECONDS, force = false)
        }
        runCatching {
            val directExecutor = Executor { command -> command.run() }
            pm.addThermalStatusListener(directExecutor, listener)
            thermalStatusListener = listener
        }.onFailure { err ->
            Log.w(TAG, "addThermalStatusListener failed: ${err.javaClass.simpleName}")
        }
    }

    private fun unregisterThermalStatusListener() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val pm = powerManager ?: return
        val listener = thermalStatusListener ?: return
        thermalStatusListener = null
        runCatching {
            pm.removeThermalStatusListener(listener)
        }.onFailure { err ->
            Log.w(TAG, "removeThermalStatusListener failed: ${err.javaClass.simpleName}")
        }
    }

    private fun relaxActiveSessionOnThermalEscalation() {
        synchronized(sessionLock) {
            val session = activeSession ?: return
            if (activeSessionTargetNs > 0L) {
                val relaxed = thermallyAdjustedTargetNs(activeSessionTargetNs)
                if (relaxed > activeSessionTargetNs && session.updateTargetWorkDuration(relaxed)) {
                    activeSessionTargetNs = relaxed
                }
            }
        }
    }

    private fun closeSessionLocked() {
        val existing = activeSession
        activeSession = null
        activeSessionTids = IntArray(0)
        activeSessionTargetNs = 0L
        lastActualReportNanos = 0L
        if (existing != null) {
            runCatching { existing.close() }
                .onFailure { err -> Log.w(TAG, "Hint session close failed: ${err.javaClass.simpleName}") }
        }
    }

    private fun sanitizeWorkerTids(workerTids: IntArray): IntArray {
        val filtered = workerTids.filter { it > 0 }.distinct()
        return if (filtered.isNotEmpty()) filtered.toIntArray() else intArrayOf(Process.myTid())
    }

    private fun thermallyAdjustedTargetNs(baseTargetNs: Long): Long {
        val headroom = lastKnownHeadroom10s
        val status = currentThermalStatus
        val adpfScale = when {
            (headroom != null && headroom >= PREDICTIVE_PACING_HEADROOM_THRESHOLD) ||
                status >= PowerManager.THERMAL_STATUS_SEVERE -> 1.5
            (headroom != null && headroom >= SAFE_THERMAL_HEADROOM_THRESHOLD) ||
                status >= PowerManager.THERMAL_STATUS_MODERATE -> 1.2
            else -> 1.0
        }
        val soakScale = soakGovernor.currentDecision.targetDurationScale
        val scale = maxOf(adpfScale, soakScale)
        return (baseTargetNs * scale).toLong().coerceAtLeast(MIN_TARGET_WORK_DURATION_NS)
    }

    private fun publishSnapshot() {
        val hasSession = synchronized(sessionLock) { activeSession != null }
        _adpfState.value = buildSnapshot(
            headroom10s = lastKnownHeadroom10s,
            thermalStatus = currentThermalStatus,
            hintSessionActive = hasSession,
            soakDecision = soakGovernor.currentDecision,
        )
    }

    private fun buildSnapshot(
        headroom10s: Float?,
        thermalStatus: Int,
        hintSessionActive: Boolean,
        soakDecision: SustainedSoakDecision,
    ): AdpfTelemetrySnapshot {
        val headroomDelayMs = when {
            headroom10s == null -> 0L
            headroom10s >= IMMINENT_THROTTLING_HEADROOM_THRESHOLD -> PACING_DELAY_CRITICAL_HEADROOM_MS
            headroom10s >= ELEVATED_PACING_HEADROOM_THRESHOLD -> PACING_DELAY_VERY_HIGH_HEADROOM_MS
            headroom10s >= PREDICTIVE_PACING_HEADROOM_THRESHOLD -> PACING_DELAY_HIGH_HEADROOM_MS
            else -> 0L
        }
        val statusDelayMs = when {
            thermalStatus >= PowerManager.THERMAL_STATUS_CRITICAL -> PACING_DELAY_CRITICAL_HEADROOM_MS
            thermalStatus >= PowerManager.THERMAL_STATUS_SEVERE -> PACING_DELAY_VERY_HIGH_HEADROOM_MS
            else -> 0L
        }
        val recommendedDelayMs = maxOf(
            maxOf(headroomDelayMs, statusDelayMs),
            soakDecision.recommendedSoakPacingDelayMs,
        )
        val sustainedRecommended =
            (headroom10s != null && headroom10s >= SAFE_THERMAL_HEADROOM_THRESHOLD) ||
                thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE ||
                soakDecision.tier != SustainedSoakTier.NOMINAL

        return AdpfTelemetrySnapshot(
            thermalHeadroom10s = headroom10s,
            thermalStatus = thermalStatus,
            hintSessionActive = hintSessionActive,
            recommendedPacingDelayMs = recommendedDelayMs,
            sustainedModeRecommended = sustainedRecommended,
            thermalSlopeCPerMin = soakDecision.thermalSlopeCPerMin,
            bypassChargingActive = soakDecision.bypassChargingActive,
            soakTier = soakDecision.tier,
            soakElapsedMinutes = soakDecision.soakElapsedMinutes,
            effectiveSoftThrottleC = soakDecision.effectiveSoftThrottleC,
        )
    }

    private fun openHintSession(workerTids: IntArray, targetWorkDurationNs: Long): HintSessionHandle? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return Api31HintBackend.open(appContext, workerTids, targetWorkDurationNs)
            ?: ReflectiveHintBackend.open(appContext, workerTids, targetWorkDurationNs)
    }

    private interface HintSessionHandle {
        val preferredUpdateRateNanos: Long
        fun reportActualWorkDuration(actualDurationNanos: Long): Boolean
        fun updateTargetWorkDuration(targetDurationNanos: Long): Boolean
        fun close()
    }

    @SuppressLint("NewApi")
    private object Api31HintBackend {
        fun open(
            context: Context,
            workerTids: IntArray,
            targetWorkDurationNs: Long,
        ): HintSessionHandle? = runCatching {
            val manager = context.getSystemService(PerformanceHintManager::class.java) ?: return null
            val session = manager.createHintSession(workerTids, targetWorkDurationNs) ?: return null
            val preferredRate = runCatching { manager.preferredUpdateRateNanos }
                .getOrDefault(DEFAULT_PREFERRED_UPDATE_RATE_NS)
            object : HintSessionHandle {
                override val preferredUpdateRateNanos: Long = preferredRate

                override fun reportActualWorkDuration(actualDurationNanos: Long): Boolean = runCatching {
                    session.reportActualWorkDuration(actualDurationNanos)
                    true
                }.getOrDefault(false)

                override fun updateTargetWorkDuration(targetDurationNanos: Long): Boolean = runCatching {
                    session.updateTargetWorkDuration(targetDurationNanos)
                    true
                }.getOrDefault(false)

                override fun close() {
                    session.close()
                }
            }
        }.onFailure { err ->
            Log.d(TAG, "Direct PerformanceHintManager unavailable: ${err.javaClass.simpleName}")
        }.getOrNull()
    }

    private object ReflectiveHintBackend {
        private const val SERVICE_NAME = "performance_hint"

        fun open(
            context: Context,
            workerTids: IntArray,
            targetWorkDurationNs: Long,
        ): HintSessionHandle? = runCatching {
            val manager = context.getSystemService(SERVICE_NAME) ?: return null
            val managerClass = manager.javaClass
            val createMethod: Method = managerClass.getMethod(
                "createHintSession",
                IntArray::class.java,
                Long::class.java,
            )
            val session = createMethod.invoke(manager, workerTids, targetWorkDurationNs) ?: return null
            val sessionClass = session.javaClass
            val reportMethod = sessionClass.getMethod(
                "reportActualWorkDuration",
                Long::class.java,
            )
            val updateMethod = sessionClass.getMethod(
                "updateTargetWorkDuration",
                Long::class.java,
            )
            val closeMethod = sessionClass.getMethod("close")
            val preferredRate = runCatching {
                managerClass.getMethod("getPreferredUpdateRateNanos").invoke(manager) as? Long
            }.getOrNull() ?: DEFAULT_PREFERRED_UPDATE_RATE_NS

            object : HintSessionHandle {
                override val preferredUpdateRateNanos: Long = preferredRate

                override fun reportActualWorkDuration(actualDurationNanos: Long): Boolean = runCatching {
                    reportMethod.invoke(session, actualDurationNanos)
                    true
                }.getOrDefault(false)

                override fun updateTargetWorkDuration(targetDurationNanos: Long): Boolean = runCatching {
                    updateMethod.invoke(session, targetDurationNanos)
                    true
                }.getOrDefault(false)

                override fun close() {
                    closeMethod.invoke(session)
                }
            }
        }.onFailure { err ->
            Log.d(TAG, "Reflective PerformanceHintManager unavailable: ${err.javaClass.simpleName}")
        }.getOrNull()
    }

    companion object {
        private const val TAG = "NosihAdpfBridge"

        const val DEFAULT_FORECAST_SECONDS = 10
        const val MIN_FORECAST_SECONDS = 0
        const val MAX_FORECAST_SECONDS = 60

        /** Headroom below 0.75f indicates comfortable thermal margin before throttling. */
        const val SAFE_THERMAL_HEADROOM_THRESHOLD = 0.75f

        /** Headroom >= 0.90f triggers predictive inter-step pacing in autonomous agent loops. */
        const val PREDICTIVE_PACING_HEADROOM_THRESHOLD = 0.90f

        /** Headroom >= 0.95f escalates pacing delay to prevent hitting hard thermal limits. */
        const val ELEVATED_PACING_HEADROOM_THRESHOLD = 0.95f

        /** Headroom >= 1.00f indicates imminent or active severe OS thermal throttling. */
        const val IMMINENT_THROTTLING_HEADROOM_THRESHOLD = 1.00f

        const val DEFAULT_TARGET_WORK_DURATION_NS = 16_000_000L
        const val MIN_TARGET_WORK_DURATION_NS = 1_000_000L
        const val DEFAULT_PREFERRED_UPDATE_RATE_NS = 16_666_666L
        const val HEADROOM_MIN_POLL_INTERVAL_MS = 10_000L

        const val PACING_DELAY_HIGH_HEADROOM_MS = 1_500L
        const val PACING_DELAY_VERY_HIGH_HEADROOM_MS = 3_000L
        const val PACING_DELAY_CRITICAL_HEADROOM_MS = 5_000L
    }
}
