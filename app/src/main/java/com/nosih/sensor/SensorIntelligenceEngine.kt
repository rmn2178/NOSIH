package com.nosih.sensor

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationManager
import android.os.BatteryManager
import android.os.CancellationSignal
import android.os.PowerManager
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * All 7 hardware & system sensor domains governed by NOSIH's per-sensor privacy boundary:
 * Microphone, Camera, Accelerometer, Gyroscope, GPS/Location, Ambient Light, and Battery & Thermal.
 *
 * [MICROPHONE], [CAMERA], and [LOCATION] default to strict opt-in (`false`) and must NEVER be
 * silently activated without explicit user authorization and a visible active indicator.
 */
enum class SensorKind(val displayName: String, val prefKey: String) {
    MICROPHONE("Microphone", "allow_microphone"),
    CAMERA("Camera", "allow_camera"),
    ACCELEROMETER("Accelerometer", "allow_accelerometer"),
    GYROSCOPE("Gyroscope", "allow_gyroscope"),
    AMBIENT_LIGHT("Ambient Light", "allow_ambient_light"),
    LOCATION("Location (GPS)", "allow_location"),
    BATTERY_THERMAL("Battery & Thermal", "allow_battery_thermal"),
}

/** Motion state inferred locally from accelerometer dynamics (and authorized GPS speed when present). */
enum class MotionState(val label: String) {
    STATIONARY("stationary"),
    WALKING("walking"),
    VEHICLE("vehicle"),
    UNKNOWN("unknown"),
    UNAUTHORIZED("unauthorized"),
    PAUSED("paused"),
}

/** Device handling / orientation activity inferred locally from gyroscope angular velocity. */
enum class DeviceHandlingState(val label: String) {
    STEADY("steady"),
    HANDHELD_ACTIVE("handheld_active"),
    ROTATING("rotating"),
    UNKNOWN("unknown"),
    UNAUTHORIZED("unauthorized"),
    PAUSED("paused"),
}

/** Environmental lighting context classified locally from ambient light lux readings. */
enum class LightEnvironment(val label: String) {
    NIGHT_DARK("night_dark"),
    INDOOR_DIM("indoor_dim"),
    INDOOR_NORMAL("indoor_normal"),
    OUTDOOR_BRIGHT("outdoor_bright"),
    UNKNOWN("unknown"),
    UNAUTHORIZED("unauthorized"),
    PAUSED("paused"),
}

/**
 * Per-sensor user authorization flags covering all 7 NOSIH sensor domains.
 *
 * Sensitive capture/location domains ([allowMicrophone], [allowCamera], [allowLocation]) default to
 * `false` (strict opt-in) so NOSIH never silently activates microphone, camera, or GPS.
 */
data class SensorAuthorizationConfig(
    val allowAccelerometer: Boolean = true,
    val allowGyroscope: Boolean = true,
    val allowAmbientLight: Boolean = true,
    val allowLocation: Boolean = false,
    val allowBatteryThermal: Boolean = true,
    val allowMicrophone: Boolean = false,
    val allowCamera: Boolean = false,
) {
    fun isAllowed(kind: SensorKind): Boolean = when (kind) {
        SensorKind.MICROPHONE -> allowMicrophone
        SensorKind.CAMERA -> allowCamera
        SensorKind.ACCELEROMETER -> allowAccelerometer
        SensorKind.GYROSCOPE -> allowGyroscope
        SensorKind.AMBIENT_LIGHT -> allowAmbientLight
        SensorKind.LOCATION -> allowLocation
        SensorKind.BATTERY_THERMAL -> allowBatteryThermal
    }

    fun withAllowed(kind: SensorKind, allowed: Boolean): SensorAuthorizationConfig = when (kind) {
        SensorKind.MICROPHONE -> copy(allowMicrophone = allowed)
        SensorKind.CAMERA -> copy(allowCamera = allowed)
        SensorKind.ACCELEROMETER -> copy(allowAccelerometer = allowed)
        SensorKind.GYROSCOPE -> copy(allowGyroscope = allowed)
        SensorKind.AMBIENT_LIGHT -> copy(allowAmbientLight = allowed)
        SensorKind.LOCATION -> copy(allowLocation = allowed)
        SensorKind.BATTERY_THERMAL -> copy(allowBatteryThermal = allowed)
    }

    fun enabledSet(): Set<SensorKind> = SensorKind.entries.filterTo(linkedSetOf()) { isAllowed(it) }
}

/** Authorized coarse or fine location reading captured on demand. */
data class LocationReading(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float?,
    val speedMps: Float?,
    val provider: String,
    val isFine: Boolean,
    val ageMs: Long,
    val capturedAtMs: Long,
) {
    fun toCompactString(): String {
        val acc = accuracyMeters?.let { "±${it.toInt()}m" } ?: "coarse"
        val precision = if (isFine) "fine" else "coarse"
        return String.format(Locale.US, "%.4f, %.4f (%s, %s)", latitude, longitude, precision, acc)
    }
}

/** Battery & thermal sensor snapshot from Android BatteryManager, PowerManager, and thermal sysfs. */
data class BatteryThermalReading(
    val batteryPercent: Int,
    val isCharging: Boolean,
    val chargeSource: String,
    val temperatureCelsius: Float,
    val thermalStatus: Int,
    val thermalLabel: String,
    val isPowerSaveMode: Boolean,
) {
    fun toCompactString(): String =
        "$batteryPercent% ($chargeSource, ${String.format(Locale.US, "%.1f", temperatureCelsius)}°C, thermal=$thermalLabel)"
}

/**
 * Authorized on-demand snapshot of smartphone physical & environmental context.
 * Produced entirely on-device with zero silent background polling.
 */
data class SensorContextSnapshot(
    val capturedAtMs: Long,
    val allSensorsPaused: Boolean,
    val authorizedSensors: Set<SensorKind>,
    val sampledSensors: Set<SensorKind>,
    val motionState: MotionState,
    val accelLinearDeviation: Float?,
    val handlingState: DeviceHandlingState,
    val gyroAngularSpeedRadPerSec: Float?,
    val ambientLux: Float?,
    val lightEnvironment: LightEnvironment,
    val location: LocationReading?,
    val batteryThermal: BatteryThermalReading?,
    val privacyNotice: String,
) {
    fun toCompactSummary(): String {
        if (allSensorsPaused) return "All sensors paused by user kill-switch"
        val parts = mutableListOf<String>()
        if (motionState !in setOf(MotionState.UNKNOWN, MotionState.UNAUTHORIZED, MotionState.PAUSED)) {
            parts += "motion=${motionState.label}"
        }
        if (handlingState !in setOf(DeviceHandlingState.UNKNOWN, DeviceHandlingState.UNAUTHORIZED, DeviceHandlingState.PAUSED)) {
            parts += "handling=${handlingState.label}"
        }
        if (lightEnvironment !in setOf(LightEnvironment.UNKNOWN, LightEnvironment.UNAUTHORIZED, LightEnvironment.PAUSED)) {
            val luxPart = ambientLux?.let { " (${it.toInt()} lux)" }.orEmpty()
            parts += "light=${lightEnvironment.label}$luxPart"
        }
        location?.let { parts += "loc=${it.toCompactString()}" }
        batteryThermal?.let { parts += "power=${it.toCompactString()}" }
        return if (parts.isEmpty()) "No authorized sensors sampled" else parts.joinToString(" | ")
    }

    fun toPromptBlock(): String = buildString {
        appendLine("[NOSIH Authorized Sensor Context]")
        if (allSensorsPaused) {
            appendLine("- Status: PAUSED (Global sensor kill-switch enabled; zero hardware sensors read)")
            return@buildString
        }
        appendLine("- Motion: ${motionState.label} | Handling: ${handlingState.label}")
        val luxLabel = ambientLux?.let { "${String.format(Locale.US, "%.1f", it)} lux" } ?: "n/a"
        appendLine("- Environment Light: ${lightEnvironment.label} ($luxLabel)")
        if (batteryThermal != null) {
            appendLine("- Battery & Thermal: ${batteryThermal.toCompactString()}")
        }
        if (location != null) {
            appendLine("- Authorized Location: ${location.toCompactString()}")
        }
        appendLine("- Privacy Boundary: $privacyNotice")
    }.trim()
}

/**
 * NOSIH Universal Sensor Intelligence Engine (Feature 1 & Feature 3).
 *
 * Integrates directly with Android [SensorManager], [BatteryManager], [PowerManager], and
 * [LocationManager] on demand while strictly enforcing:
 * 1. Per-sensor user authorization flags ([authorizationConfig], Location opt-in by default).
 * 2. Global sensor kill-switch ([allSensorsPaused]) that immediately unregisters all active listeners
 *    and cancels in-flight location requests.
 * 3. Live visible hardware indicator ([activeSensorBanner]) whenever any sensor, camera, or mic
 *    pipeline is active, ensuring NOSIH can never silently activate hardware sensors.
 * 4. Guaranteed listener cleanup (`unregisterListener` in `finally`) to avoid battery drain.
 */
class SensorIntelligenceEngine(context: Context) {
    private val app = context.applicationContext
    private val sensorManager: SensorManager? = runCatching {
        app.getSystemService(SensorManager::class.java)
    }.getOrNull()
    private val powerManager: PowerManager? = runCatching {
        app.getSystemService(PowerManager::class.java)
    }.getOrNull()
    private val locationManager: LocationManager? = runCatching {
        app.getSystemService(LocationManager::class.java)
    }.getOrNull()
    private val prefs: SharedPreferences? = runCatching {
        app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }.getOrNull()

    private val activeListeners = CopyOnWriteArrayList<SensorEventListener>()
    private val activeLocationSignals = CopyOnWriteArrayList<CancellationSignal>()
    private val activeIndicators = ConcurrentHashMap<String, IndicatorEntry>()
    private val pauseCallbacks = ConcurrentHashMap<String, () -> Unit>()
    private val indicatorOrder = AtomicInteger(0)

    private val _authorizationConfig = MutableStateFlow(loadAuthorizationConfig())
    val authorizationConfig: StateFlow<SensorAuthorizationConfig> = _authorizationConfig.asStateFlow()

    private val _allSensorsPaused = MutableStateFlow(prefs?.getBoolean(PREF_ALL_PAUSED, false) ?: false)
    val allSensorsPaused: StateFlow<Boolean> = _allSensorsPaused.asStateFlow()

    private val _activeSensorBanner = MutableStateFlow<String?>(null)
    val activeSensorBanner: StateFlow<String?> = _activeSensorBanner.asStateFlow()

    private val _latestSnapshot = MutableStateFlow<SensorContextSnapshot?>(null)
    val latestSnapshot: StateFlow<SensorContextSnapshot?> = _latestSnapshot.asStateFlow()

    private data class IndicatorEntry(
        val label: String,
        val isSensor: Boolean,
        val order: Int,
    )

    /** Returns the subset of all 7 [SensorKind] domains physically available on this device. */
    fun availableHardwareSensors(): Set<SensorKind> {
        val available = linkedSetOf(SensorKind.BATTERY_THERMAL)
        if (hasMicrophoneHardware()) available += SensorKind.MICROPHONE
        if (hasCameraHardware()) available += SensorKind.CAMERA
        val sm = sensorManager
        if (sm != null) {
            if (sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null) available += SensorKind.ACCELEROMETER
            if (sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null) available += SensorKind.GYROSCOPE
            if (sm.getDefaultSensor(Sensor.TYPE_LIGHT) != null) available += SensorKind.AMBIENT_LIGHT
        }
        if (locationManager != null) {
            available += SensorKind.LOCATION
        }
        return available
    }

    fun isSensorAuthorized(kind: SensorKind): Boolean =
        !_allSensorsPaused.value && _authorizationConfig.value.isAllowed(kind)

    fun setSensorAuthorized(kind: SensorKind, allowed: Boolean) {
        val updated = _authorizationConfig.value.withAllowed(kind, allowed)
        updateAuthorizationConfig(updated)
    }

    fun updateAuthorizationConfig(config: SensorAuthorizationConfig) {
        _authorizationConfig.value = config
        runCatching {
            prefs?.edit()?.apply {
                putBoolean(SensorKind.MICROPHONE.prefKey, config.allowMicrophone)
                putBoolean(SensorKind.CAMERA.prefKey, config.allowCamera)
                putBoolean(SensorKind.ACCELEROMETER.prefKey, config.allowAccelerometer)
                putBoolean(SensorKind.GYROSCOPE.prefKey, config.allowGyroscope)
                putBoolean(SensorKind.AMBIENT_LIGHT.prefKey, config.allowAmbientLight)
                putBoolean(SensorKind.LOCATION.prefKey, config.allowLocation)
                putBoolean(SensorKind.BATTERY_THERMAL.prefKey, config.allowBatteryThermal)
                apply()
            }
        }
    }

    /** Global kill-switch: when `true`, immediately unregisters all listeners and blocks all reads. */
    fun setAllSensorsPaused(paused: Boolean) {
        _allSensorsPaused.value = paused
        runCatching {
            prefs?.edit()?.putBoolean(PREF_ALL_PAUSED, paused)?.apply()
        }
        if (paused) {
            forceStopAllActiveSensors()
        }
    }

    fun pauseAllSensors() = setAllSensorsPaused(true)

    fun resumeSensors() = setAllSensorsPaused(false)

    /**
     * Publishes a live hardware activity indicator token (used by sensors, camera OCR, and voice mic)
     * so NOSIH can never access hardware silently. Always pair with [releaseActiveIndicator] in `finally`.
     */
    fun acquireActiveIndicator(label: String, isSensor: Boolean = true): String {
        val token = "ind_${UUID.randomUUID()}"
        activeIndicators[token] = IndicatorEntry(
            label = label.trim().ifEmpty { "Hardware Sensor" },
            isSensor = isSensor,
            order = indicatorOrder.incrementAndGet(),
        )
        refreshBanner()
        return token
    }

    fun releaseActiveIndicator(token: String) {
        activeIndicators.remove(token)
        refreshBanner()
    }

    /**
     * Registers a cleanup callback invoked immediately when [pauseAllSensors] or [shutdown] runs
     * (used by active microphone voice sessions and camera capture/OCR pipelines).
     */
    fun registerPauseCallback(key: String, onPause: () -> Unit) {
        pauseCallbacks[key] = onPause
    }

    fun unregisterPauseCallback(key: String) {
        pauseCallbacks.remove(key)
    }

    fun hasMicrophoneHardware(): Boolean =
        runCatching { app.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE) }.getOrDefault(false)

    fun hasCameraHardware(): Boolean =
        runCatching { app.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }.getOrDefault(false)

    fun hasMicrophonePermission(): Boolean =
        isPermissionGranted(Manifest.permission.RECORD_AUDIO)

    fun hasCameraPermission(): Boolean =
        isPermissionGranted(Manifest.permission.CAMERA)

    fun hasLocationPermission(): Boolean =
        isPermissionGranted(Manifest.permission.ACCESS_FINE_LOCATION) ||
            isPermissionGranted(Manifest.permission.ACCESS_COARSE_LOCATION)

    fun hasFineLocationPermission(): Boolean =
        isPermissionGranted(Manifest.permission.ACCESS_FINE_LOCATION)

    fun isLocationServiceEnabled(): Boolean =
        runCatching { locationManager?.isLocationEnabled == true }.getOrDefault(false)

    /**
     * Verifies both user authorization ([isSensorAuthorized]) and Android runtime permission/hardware
     * prerequisites for [kind]. For [SensorKind.CAMERA], standard intent-delegated capture
     * (`ACTION_IMAGE_CAPTURE`) does not require direct `CAMERA` permission unless
     * [requireDirectCameraPermission] is `true`.
     */
    fun canActivateSensor(
        kind: SensorKind,
        requireDirectCameraPermission: Boolean = false,
    ): Boolean {
        if (!isSensorAuthorized(kind)) return false
        return when (kind) {
            SensorKind.MICROPHONE -> hasMicrophoneHardware() && hasMicrophonePermission()
            SensorKind.CAMERA -> hasCameraHardware() && (!requireDirectCameraPermission || hasCameraPermission())
            SensorKind.LOCATION -> hasLocationPermission() && isLocationServiceEnabled()
            SensorKind.ACCELEROMETER -> sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null
            SensorKind.GYROSCOPE -> sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null
            SensorKind.AMBIENT_LIGHT -> sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT) != null
            SensorKind.BATTERY_THERMAL -> true
        }
    }

    /**
     * Executes [block] while enforcing NOSIH's explicit sensor authorization, global pause
     * kill-switch, and live visible [activeSensorBanner] indicator. Guarantees indicator cleanup
     * in `finally` (including on coroutine cancellation) so hardware can never run silently.
     *
     * @throws SecurityException if [allSensorsPaused] is active or [kind] is unauthorized/unpermitted.
     */
    suspend fun <T> withAuthorizedSensorIndicator(
        kind: SensorKind,
        label: String = kind.displayName,
        requireDirectCameraPermission: Boolean = false,
        onPaused: (() -> Unit)? = null,
        block: suspend () -> T,
    ): T {
        if (_allSensorsPaused.value) {
            throw SecurityException("NOSIH global sensor kill-switch is active; ${kind.displayName} access is blocked.")
        }
        if (!isSensorAuthorized(kind)) {
            throw SecurityException("NOSIH privacy boundary: ${kind.displayName} is not authorized by user preference.")
        }
        if (kind == SensorKind.MICROPHONE && !hasMicrophonePermission()) {
            throw SecurityException("Android RECORD_AUDIO permission is required before activating Microphone.")
        }
        if (kind == SensorKind.CAMERA && requireDirectCameraPermission && !hasCameraPermission()) {
            throw SecurityException("Android CAMERA permission is required for direct camera access.")
        }
        if (kind == SensorKind.LOCATION && (!hasLocationPermission() || !isLocationServiceEnabled())) {
            throw SecurityException("Android location permission and system location service are required.")
        }
        val token = acquireActiveIndicator(label, isSensor = true)
        if (onPaused != null) registerPauseCallback(token, onPaused)
        return try {
            block()
        } finally {
            if (onPaused != null) unregisterPauseCallback(token)
            releaseActiveIndicator(token)
        }
    }

    /**
     * Captures a one-shot on-demand snapshot across all currently authorized sensors.
     * Enforces [allSensorsPaused], per-sensor flags, Android permissions, live [activeSensorBanner],
     * and guaranteed `unregisterListener` cleanup to prevent battery drain.
     */
    suspend fun captureAuthorizedSnapshot(
        sampleWindowMs: Long = DEFAULT_SAMPLE_WINDOW_MS,
        includeFreshLocation: Boolean = false,
        locationTimeoutMs: Long = DEFAULT_LOCATION_TIMEOUT_MS,
    ): SensorContextSnapshot = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        val config = _authorizationConfig.value
        val authorizedSet = config.enabledSet()

        if (_allSensorsPaused.value) {
            return@withContext SensorContextSnapshot(
                capturedAtMs = nowMs,
                allSensorsPaused = true,
                authorizedSensors = emptySet(),
                sampledSensors = emptySet(),
                motionState = MotionState.PAUSED,
                accelLinearDeviation = null,
                handlingState = DeviceHandlingState.PAUSED,
                gyroAngularSpeedRadPerSec = null,
                ambientLux = null,
                lightEnvironment = LightEnvironment.PAUSED,
                location = null,
                batteryThermal = null,
                privacyNotice = "Global sensor kill-switch active — all hardware sensors paused.",
            ).also { _latestSnapshot.value = it }
        }

        val sampledSet = linkedSetOf<SensorKind>()

        // 1. Battery & Thermal (zero-listener sticky read when authorized)
        val batteryThermal = if (config.allowBatteryThermal) {
            val token = acquireActiveIndicator(SensorKind.BATTERY_THERMAL.displayName, isSensor = true)
            try {
                sampleBatteryAndThermal().also { sampledSet += SensorKind.BATTERY_THERMAL }
            } finally {
                releaseActiveIndicator(token)
            }
        } else {
            null
        }

        // 2. Motion & Ambient Light hardware sensors (bounded short window + guaranteed unregisterListener)
        val hwSample = sampleMotionAndLightSensors(
            config = config,
            sampleWindowMs = sampleWindowMs.coerceIn(MIN_SAMPLE_WINDOW_MS, MAX_SAMPLE_WINDOW_MS),
        )
        if (hwSample.accelMagnitudes.isNotEmpty()) sampledSet += SensorKind.ACCELEROMETER
        if (hwSample.gyroMagnitudes.isNotEmpty()) sampledSet += SensorKind.GYROSCOPE
        if (hwSample.lightLux != null) sampledSet += SensorKind.AMBIENT_LIGHT

        // 3. GPS / Location ONLY when explicitly authorized + Android permission granted + not paused
        val locationReading = if (!_allSensorsPaused.value && config.allowLocation && hasLocationPermission() && isLocationServiceEnabled()) {
            val locToken = acquireActiveIndicator(SensorKind.LOCATION.displayName, isSensor = true)
            try {
                sampleAuthorizedLocation(
                    includeFreshFix = includeFreshLocation,
                    timeoutMs = locationTimeoutMs.coerceIn(500L, 6_000L),
                )?.also { sampledSet += SensorKind.LOCATION }
            } finally {
                releaseActiveIndicator(locToken)
            }
        } else {
            null
        }

        val motionState = when {
            _allSensorsPaused.value -> MotionState.PAUSED
            !config.allowAccelerometer -> MotionState.UNAUTHORIZED
            hwSample.accelMagnitudes.isEmpty() -> {
                if (locationReading?.speedMps != null) {
                    classifyMotionState(emptyList(), locationReading.speedMps)
                } else {
                    MotionState.UNKNOWN
                }
            }
            else -> classifyMotionState(hwSample.accelMagnitudes, locationReading?.speedMps)
        }
        val accelDev = computeMeanLinearDeviation(hwSample.accelMagnitudes)

        val handlingState = when {
            _allSensorsPaused.value -> DeviceHandlingState.PAUSED
            !config.allowGyroscope -> DeviceHandlingState.UNAUTHORIZED
            hwSample.gyroMagnitudes.isEmpty() -> DeviceHandlingState.UNKNOWN
            else -> classifyHandlingState(hwSample.gyroMagnitudes)
        }
        val gyroMean = hwSample.gyroMagnitudes.takeIf { it.isNotEmpty() }?.average()?.toFloat()

        val lightEnv = when {
            _allSensorsPaused.value -> LightEnvironment.PAUSED
            !config.allowAmbientLight -> LightEnvironment.UNAUTHORIZED
            hwSample.lightLux == null -> LightEnvironment.UNKNOWN
            else -> classifyLightEnvironment(hwSample.lightLux)
        }

        val notice = buildString {
            append("On-device only · ")
            if (sampledSet.isEmpty()) {
                append("no hardware sensors sampled")
            } else {
                append("sampled: ${sampledSet.joinToString(", ") { it.displayName }}")
            }
            if (!config.allowLocation) {
                append(" · Location blocked by user preference")
            } else if (!hasLocationPermission()) {
                append(" · Location permission not granted")
            }
            if (!config.allowMicrophone) append(" · Mic opt-in off")
            if (!config.allowCamera) append(" · Camera opt-in off")
        }

        SensorContextSnapshot(
            capturedAtMs = System.currentTimeMillis(),
            allSensorsPaused = _allSensorsPaused.value,
            authorizedSensors = authorizedSet,
            sampledSensors = sampledSet,
            motionState = motionState,
            accelLinearDeviation = accelDev,
            handlingState = handlingState,
            gyroAngularSpeedRadPerSec = gyroMean,
            ambientLux = hwSample.lightLux,
            lightEnvironment = lightEnv,
            location = locationReading,
            batteryThermal = batteryThermal,
            privacyNotice = notice,
        ).also { _latestSnapshot.value = it }
    }

    /** Immediately unregisters all active sensor listeners and clears indicators. */
    fun shutdown() {
        forceStopAllActiveSensors()
        activeIndicators.clear()
        refreshBanner()
    }

    private data class HardwareBurstSample(
        val accelMagnitudes: List<Float>,
        val gyroMagnitudes: List<Float>,
        val lightLux: Float?,
    )

    private suspend fun sampleMotionAndLightSensors(
        config: SensorAuthorizationConfig,
        sampleWindowMs: Long,
    ): HardwareBurstSample {
        val sm = sensorManager ?: return HardwareBurstSample(emptyList(), emptyList(), null)
        if (_allSensorsPaused.value) return HardwareBurstSample(emptyList(), emptyList(), null)

        val requested = mutableListOf<Pair<SensorKind, Sensor>>()
        if (config.allowAccelerometer) {
            sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { requested += SensorKind.ACCELEROMETER to it }
        }
        if (config.allowGyroscope) {
            sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE)?.let { requested += SensorKind.GYROSCOPE to it }
        }
        if (config.allowAmbientLight) {
            sm.getDefaultSensor(Sensor.TYPE_LIGHT)?.let { requested += SensorKind.AMBIENT_LIGHT to it }
        }
        if (requested.isEmpty()) return HardwareBurstSample(emptyList(), emptyList(), null)

        val accelSamples = CopyOnWriteArrayList<Float>()
        val gyroSamples = CopyOnWriteArrayList<Float>()
        val luxReading = AtomicReference<Float?>(null)

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (_allSensorsPaused.value) return
                when (event.sensor.type) {
                    Sensor.TYPE_ACCELEROMETER -> if (event.values.size >= 3 && accelSamples.size < MAX_BURST_SAMPLES) {
                        val x = event.values[0]
                        val y = event.values[1]
                        val z = event.values[2]
                        accelSamples += sqrt(x * x + y * y + z * z)
                    }
                    Sensor.TYPE_GYROSCOPE -> if (event.values.size >= 3 && gyroSamples.size < MAX_BURST_SAMPLES) {
                        val x = event.values[0]
                        val y = event.values[1]
                        val z = event.values[2]
                        gyroSamples += sqrt(x * x + y * y + z * z)
                    }
                    Sensor.TYPE_LIGHT -> if (event.values.isNotEmpty()) {
                        luxReading.set(event.values[0].coerceAtLeast(0f))
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        val bannerLabel = requested.joinToString(", ") { it.first.displayName }
        val indicatorToken = acquireActiveIndicator(bannerLabel, isSensor = true)
        activeListeners += listener
        try {
            var registeredAny = false
            for ((_, sensor) in requested) {
                if (_allSensorsPaused.value) break
                val ok = runCatching {
                    sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
                }.getOrDefault(false)
                if (ok) registeredAny = true
            }
            if (!registeredAny || _allSensorsPaused.value) {
                return HardwareBurstSample(emptyList(), emptyList(), null)
            }

            val needAccel = requested.any { it.first == SensorKind.ACCELEROMETER }
            val needGyro = requested.any { it.first == SensorKind.GYROSCOPE }
            val needLight = requested.any { it.first == SensorKind.AMBIENT_LIGHT }

            val deadlineMs = SystemClock.elapsedRealtime() + sampleWindowMs
            while (!_allSensorsPaused.value && SystemClock.elapsedRealtime() < deadlineMs) {
                val accelReady = !needAccel || accelSamples.size >= TARGET_MOTION_SAMPLES
                val gyroReady = !needGyro || gyroSamples.size >= TARGET_MOTION_SAMPLES
                val lightReady = !needLight || luxReading.get() != null
                if (accelReady && gyroReady && lightReady) break
                delay(25L)
            }

            return HardwareBurstSample(
                accelMagnitudes = accelSamples.toList(),
                gyroMagnitudes = gyroSamples.toList(),
                lightLux = luxReading.get(),
            )
        } finally {
            runCatching { sm.unregisterListener(listener) }
            activeListeners.remove(listener)
            releaseActiveIndicator(indicatorToken)
        }
    }

    @Suppress("MissingPermission")
    private suspend fun sampleAuthorizedLocation(
        includeFreshFix: Boolean,
        timeoutMs: Long,
    ): LocationReading? {
        val lm = locationManager ?: return null
        if (_allSensorsPaused.value || !hasLocationPermission() || !isLocationServiceEnabled()) return null

        val fine = hasFineLocationPermission()
        val providers = buildList {
            if (fine) add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }.filter { p -> runCatching { lm.isProviderEnabled(p) }.getOrDefault(false) }

        val bestLast = providers.mapNotNull { p ->
            runCatching { lm.getLastKnownLocation(p) }.getOrNull()
        }.minByOrNull { loc ->
            val ageMs = locationAgeMs(loc)
            val accPenalty = if (loc.hasAccuracy()) loc.accuracy.toLong() * 50L else 25_000L
            ageMs + accPenalty
        }

        if (bestLast != null && (!includeFreshFix || locationAgeMs(bestLast) <= MAX_CACHED_LOCATION_AGE_MS)) {
            return bestLast.toReading(isFine = fine)
        }

        if (!includeFreshFix) {
            return bestLast?.toReading(isFine = fine)
        }

        val liveProvider = providers.firstOrNull { it != LocationManager.PASSIVE_PROVIDER }
            ?: return bestLast?.toReading(isFine = fine)

        val fresh = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<Location?> { cont ->
                val signal = CancellationSignal()
                activeLocationSignals += signal
                cont.invokeOnCancellation {
                    runCatching { signal.cancel() }
                    activeLocationSignals.remove(signal)
                }
                try {
                    lm.getCurrentLocation(liveProvider, signal, LOCATION_EXECUTOR) { loc ->
                        activeLocationSignals.remove(signal)
                        if (cont.isActive) cont.resume(loc)
                    }
                } catch (_: SecurityException) {
                    activeLocationSignals.remove(signal)
                    if (cont.isActive) cont.resume(null)
                } catch (e: CancellationException) {
                    activeLocationSignals.remove(signal)
                    throw e
                } catch (_: Exception) {
                    activeLocationSignals.remove(signal)
                    if (cont.isActive) cont.resume(null)
                }
            }
        }

        return (fresh ?: bestLast)?.toReading(isFine = fine)
    }

    private fun sampleBatteryAndThermal(): BatteryThermalReading {
        val batteryIntent = runCatching {
            app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, 80) ?: 80
        val scale = (batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100).coerceAtLeast(1)
        val pct = ((level * 100f) / scale).toInt().coerceIn(0, 100)

        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val plugged = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val chargeSource = when {
            !isCharging && plugged == 0 -> "battery"
            (plugged and BatteryManager.BATTERY_PLUGGED_AC) != 0 -> "charging_ac"
            (plugged and BatteryManager.BATTERY_PLUGGED_USB) != 0 -> "charging_usb"
            (plugged and BatteryManager.BATTERY_PLUGGED_WIRELESS) != 0 -> "charging_wireless"
            isCharging -> "charging"
            else -> "battery"
        }

        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 310) ?: 310
        val tempC = readThermalZoneTempC() ?: (tempTenths / 10f)

        val thermalStatus = runCatching {
            powerManager?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE
        }.getOrDefault(PowerManager.THERMAL_STATUS_NONE)
        val powerSave = runCatching { powerManager?.isPowerSaveMode == true }.getOrDefault(false)

        return BatteryThermalReading(
            batteryPercent = pct,
            isCharging = isCharging,
            chargeSource = chargeSource,
            temperatureCelsius = tempC,
            thermalStatus = thermalStatus,
            thermalLabel = thermalStatusLabel(thermalStatus),
            isPowerSaveMode = powerSave,
        )
    }

    private fun readThermalZoneTempC(): Float? {
        val candidates = listOf(
            "/sys/class/thermal/thermal_zone0/temp",
            "/sys/class/thermal/thermal_zone1/temp",
        )
        for (path in candidates) {
            val file = File(path)
            if (file.canRead()) {
                val raw = runCatching { file.readText().trim().toFloatOrNull() }.getOrNull() ?: continue
                val celsius = if (raw > 200f) raw / 1000f else raw
                if (celsius in 10f..95f) return celsius
            }
        }
        return null
    }

    private fun forceStopAllActiveSensors() {
        val sm = sensorManager
        for (listener in activeListeners) {
            runCatching { sm?.unregisterListener(listener) }
        }
        activeListeners.clear()
        for (signal in activeLocationSignals) {
            runCatching { signal.cancel() }
        }
        activeLocationSignals.clear()
        for ((_, onPause) in pauseCallbacks.entries.toList()) {
            runCatching { onPause() }
        }
        val sensorKeys = activeIndicators.entries.filter { it.value.isSensor }.map { it.key }
        sensorKeys.forEach { activeIndicators.remove(it) }
        refreshBanner()
    }

    private fun refreshBanner() {
        val labels = activeIndicators.values
            .sortedBy { it.order }
            .map { it.label }
            .distinct()
        _activeSensorBanner.value = if (labels.isEmpty()) {
            null
        } else {
            "NOSIH Hardware Active: ${labels.joinToString(" · ")}"
        }
    }

    private fun loadAuthorizationConfig(): SensorAuthorizationConfig {
        val p = prefs ?: return SensorAuthorizationConfig()
        return SensorAuthorizationConfig(
            allowAccelerometer = p.getBoolean(SensorKind.ACCELEROMETER.prefKey, true),
            allowGyroscope = p.getBoolean(SensorKind.GYROSCOPE.prefKey, true),
            allowAmbientLight = p.getBoolean(SensorKind.AMBIENT_LIGHT.prefKey, true),
            allowLocation = p.getBoolean(SensorKind.LOCATION.prefKey, false),
            allowBatteryThermal = p.getBoolean(SensorKind.BATTERY_THERMAL.prefKey, true),
            allowMicrophone = p.getBoolean(SensorKind.MICROPHONE.prefKey, false),
            allowCamera = p.getBoolean(SensorKind.CAMERA.prefKey, false),
        )
    }

    private fun isPermissionGranted(permission: String): Boolean =
        runCatching { app.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED }
            .getOrDefault(false)

    private fun locationAgeMs(location: Location): Long =
        ((SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1_000_000L)
            .coerceAtLeast(0L)

    private fun Location.toReading(isFine: Boolean): LocationReading = LocationReading(
        latitude = latitude,
        longitude = longitude,
        accuracyMeters = if (hasAccuracy()) accuracy else null,
        speedMps = if (hasSpeed()) speed else null,
        provider = provider ?: "unknown",
        isFine = isFine,
        ageMs = locationAgeMs(this),
        capturedAtMs = System.currentTimeMillis(),
    )

    companion object {
        private const val PREFS_NAME = "nosih_sensor_privacy_prefs"
        private const val PREF_ALL_PAUSED = "all_sensors_paused"

        const val STANDARD_GRAVITY = 9.80665f
        const val DEFAULT_SAMPLE_WINDOW_MS = 350L
        const val MIN_SAMPLE_WINDOW_MS = 80L
        const val MAX_SAMPLE_WINDOW_MS = 1_500L
        const val DEFAULT_LOCATION_TIMEOUT_MS = 2_500L
        private const val MAX_CACHED_LOCATION_AGE_MS = 5 * 60 * 1000L
        private const val TARGET_MOTION_SAMPLES = 8
        private const val MAX_BURST_SAMPLES = 24

        private val LOCATION_EXECUTOR = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "nosih-sensor-loc").apply { isDaemon = true }
        }

        /** Pure JVM-testable mean linear deviation from Earth gravity (m/s²). */
        fun computeMeanLinearDeviation(accelMagnitudes: List<Float>): Float? {
            if (accelMagnitudes.isEmpty()) return null
            var sum = 0.0
            for (m in accelMagnitudes) {
                sum += abs(m - STANDARD_GRAVITY)
            }
            return (sum / accelMagnitudes.size).toFloat()
        }

        /**
         * Pure JVM-testable motion classifier from accelerometer magnitudes (m/s²) and optional
         * authorized GPS speed (m/s).
         */
        fun classifyMotionState(
            accelMagnitudes: List<Float>,
            speedMps: Float? = null,
        ): MotionState {
            // Authorized GPS speed provides high-confidence vehicle vs walking separation.
            if (speedMps != null && speedMps >= 0f) {
                if (speedMps >= 4.5f) return MotionState.VEHICLE
                if (speedMps in 0.7f..4.49f) return MotionState.WALKING
            }
            if (accelMagnitudes.isEmpty()) return MotionState.UNKNOWN

            val deviations = accelMagnitudes.map { abs(it - STANDARD_GRAVITY) }
            val meanDev = deviations.average().toFloat()
            val peakDev = deviations.maxOrNull() ?: 0f
            val meanMag = accelMagnitudes.average().toFloat()
            var sqSum = 0.0
            for (m in accelMagnitudes) {
                val d = m - meanMag
                sqSum += d * d
            }
            val stdDev = sqrt(sqSum / accelMagnitudes.size).toFloat()

            return when {
                meanDev < 0.35f && stdDev < 0.25f -> MotionState.STATIONARY
                meanDev >= 3.5f || peakDev >= 7.5f -> MotionState.VEHICLE
                // Smooth sustained non-zero lateral/longitudinal acceleration with low stride oscillation
                meanDev >= 1.25f && stdDev < 0.45f -> MotionState.VEHICLE
                else -> MotionState.WALKING
            }
        }

        /** Pure JVM-testable device handling classifier from gyroscope angular speed magnitudes (rad/s). */
        fun classifyHandlingState(gyroMagnitudes: List<Float>): DeviceHandlingState {
            if (gyroMagnitudes.isEmpty()) return DeviceHandlingState.UNKNOWN
            val meanRad = gyroMagnitudes.average().toFloat()
            val peakRad = gyroMagnitudes.maxOrNull() ?: 0f
            return when {
                meanRad < 0.08f && peakRad < 0.18f -> DeviceHandlingState.STEADY
                meanRad >= 0.65f || peakRad >= 1.4f -> DeviceHandlingState.ROTATING
                else -> DeviceHandlingState.HANDHELD_ACTIVE
            }
        }

        /** Pure JVM-testable ambient light environment classifier from lux reading. */
        fun classifyLightEnvironment(lux: Float): LightEnvironment = when {
            lux < 0f -> LightEnvironment.UNKNOWN
            lux < 10f -> LightEnvironment.NIGHT_DARK
            lux < 80f -> LightEnvironment.INDOOR_DIM
            lux <= 1_000f -> LightEnvironment.INDOOR_NORMAL
            else -> LightEnvironment.OUTDOOR_BRIGHT
        }

        /** Maps Android [PowerManager] thermal status constants to readable labels. */
        fun thermalStatusLabel(status: Int): String = when (status) {
            PowerManager.THERMAL_STATUS_NONE -> "NONE"
            PowerManager.THERMAL_STATUS_LIGHT -> "LIGHT"
            PowerManager.THERMAL_STATUS_MODERATE -> "MODERATE"
            PowerManager.THERMAL_STATUS_SEVERE -> "SEVERE"
            PowerManager.THERMAL_STATUS_CRITICAL -> "CRITICAL"
            PowerManager.THERMAL_STATUS_EMERGENCY -> "EMERGENCY"
            PowerManager.THERMAL_STATUS_SHUTDOWN -> "SHUTDOWN"
            else -> "UNKNOWN($status)"
        }
    }
}
