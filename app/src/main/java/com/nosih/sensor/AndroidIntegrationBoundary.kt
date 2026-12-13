package com.nosih.sensor

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.view.accessibility.AccessibilityManager
import androidx.core.app.NotificationManagerCompat

/**
 * Honest Android Integration Boundary tiers (NOSIH Architecture Section 12).
 *
 * Explicitly separates what a standard user-authorized Android APK ([LEVEL_1_NOSIH_APK]) can
 * legitimately perform through public Android APIs from capabilities that require privileged
 * OEM / system-level integration ([LEVEL_2_IQOO_OEM]).
 */
enum class IntegrationTier(
    val code: String,
    val title: String,
    val description: String,
) {
    /**
     * Standard user-authorized Android APK operating strictly within Android's public security
     * model: Android Intents, Share Intents, Notification Listener, Accessibility Service,
     * Camera APIs / Capture Intents, and public System APIs — zero unrestricted background access.
     */
    LEVEL_1_NOSIH_APK(
        code = "level_1_nosih_apk",
        title = "Level 1 — NOSIH Standard APK",
        description = "Operates strictly via user-authorized public Android APIs (Intents, Share Intents, Notification Listener, Accessibility Service, Camera APIs, public System APIs) with explicit permissions and zero unrestricted background access.",
    ),

    /**
     * Future privileged OEM partnership tier (e.g., iQOO / OriginOS / FuntouchOS system integration)
     * with platform-signed system services and vendor NPU/AI runtime scheduling.
     */
    LEVEL_2_IQOO_OEM(
        code = "level_2_iqoo_oem",
        title = "Level 2 — NOSIH iQOO OEM Integration",
        description = "Requires platform-signed privileged system services and vendor AI runtimes on iQOO devices; clearly modeled as future OEM integration rather than claimed by the standalone APK.",
    ),
}

/**
 * Describes a single device or OS capability along with its honest Android integration tier,
 * public API mechanism, user-authorization requirement, and known platform boundary.
 */
data class IntegrationCapability(
    val id: String,
    val name: String,
    val tier: IntegrationTier,
    val androidMechanism: String,
    val requiresExplicitUserAuthorization: Boolean,
    val isCurrentlyAvailableInApk: Boolean,
    val honestLimitation: String,
)

/** Live audit entry pairing a declared [capability] with its current authorization state on-device. */
data class CapabilityAuditStatus(
    val capability: IntegrationCapability,
    val authorizedNow: Boolean,
    val statusDetail: String,
)

/**
 * Runtime registry and transparency auditor for NOSIH's Android Integration Boundaries (Section 12).
 *
 * Guarantees that NOSIH UI, agent prompts, and diagnostics transparently distinguish Level 1
 * user-authorized APK capabilities from Level 2 iQOO OEM system capabilities without claiming
 * silent or unrestricted background access.
 */
object AndroidIntegrationBoundary {

    /**
     * Returns the active integration tier of the running build.
     * Standard APK installs always report [IntegrationTier.LEVEL_1_NOSIH_APK]; only a privileged
     * system-signed OEM install (`FLAG_SYSTEM` / `FLAG_UPDATED_SYSTEM_APP`) qualifies as Level 2.
     */
    fun activeTier(context: Context): IntegrationTier {
        val isSystemApp = runCatching {
            val flags = context.applicationInfo.flags
            val systemFlag = android.content.pm.ApplicationInfo.FLAG_SYSTEM
            val updatedSystemFlag = android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP
            (flags and (systemFlag or updatedSystemFlag)) != 0
        }.getOrDefault(false)
        return if (isSystemApp) IntegrationTier.LEVEL_2_IQOO_OEM else IntegrationTier.LEVEL_1_NOSIH_APK
    }

    /** Capabilities legitimately supported by Level 1 (Standard NOSIH APK) via public Android APIs. */
    fun level1Capabilities(): List<IntegrationCapability> = listOf(
        IntegrationCapability(
            id = "android_intents",
            name = "Android Explicit & Implicit Intents",
            tier = IntegrationTier.LEVEL_1_NOSIH_APK,
            androidMechanism = "Intent, AlarmClock, Settings, Maps & Dialer Intents",
            requiresExplicitUserAuthorization = false,
            isCurrentlyAvailableInApk = true,
            honestLimitation = "Background Activity launch restrictions apply on Android 10–17; sensitive actions require foreground or explicit user confirmation.",
        ),
        IntegrationCapability(
            id = "share_intents",
            name = "Share Intents & Document Intake",
            tier = IntegrationTier.LEVEL_1_NOSIH_APK,
            androidMechanism = "ACTION_SEND / ACTION_SEND_MULTIPLE & Storage Access Framework",
            requiresExplicitUserAuthorization = true,
            isCurrentlyAvailableInApk = true,
            honestLimitation = "Only receives files, screenshots, or text that the user explicitly shares or selects.",
        ),
        IntegrationCapability(
            id = "notification_listener",
            name = "Notification Listener & Digest",
            tier = IntegrationTier.LEVEL_1_NOSIH_APK,
            androidMechanism = "NotificationListenerService (Settings -> Notification Access)",
            requiresExplicitUserAuthorization = true,
            isCurrentlyAvailableInApk = true,
            honestLimitation = "Requires manual user opt-in in Android Settings; NOSIH PrivacyGuardian blocks banking/UPI/auth apps and masks OTP codes locally.",
        ),
        IntegrationCapability(
            id = "accessibility_service",
            name = "Accessibility Service UI Automation",
            tier = IntegrationTier.LEVEL_1_NOSIH_APK,
            androidMechanism = "AccessibilityService (Settings -> Accessibility)",
            requiresExplicitUserAuthorization = true,
            isCurrentlyAvailableInApk = true,
            honestLimitation = "Requires manual Accessibility opt-in; FLAG_SECURE windows, payments/UPI, OTP, and biometric dialogs enforce mandatory human takeover.",
        ),
        IntegrationCapability(
            id = "camera_apis",
            name = "Camera Capture & On-Device Document OCR",
            tier = IntegrationTier.LEVEL_1_NOSIH_APK,
            androidMechanism = "MediaStore.ACTION_IMAGE_CAPTURE + FileProvider + On-Device ML Kit OCR",
            requiresExplicitUserAuthorization = true,
            isCurrentlyAvailableInApk = true,
            honestLimitation = "Never silently captures in the background; requires explicit user camera launch, visible active indicator, and respects the global sensor kill-switch.",
        ),
        IntegrationCapability(
            id = "public_system_apis",
            name = "Public System & Sensor APIs",
            tier = IntegrationTier.LEVEL_1_NOSIH_APK,
            androidMechanism = "SensorManager, AudioManager, NotificationManager (DND policy), MediaStore, LocationManager, BatteryManager, PowerManager",
            requiresExplicitUserAuthorization = true,
            isCurrentlyAvailableInApk = true,
            honestLimitation = "DND toggle requires Notification Policy Access; GPS, Mic, Photos, and Files each require runtime user grants and obey Android background limits.",
        ),
    )

    /** Capabilities scoped honestly to Level 2 (Future iQOO OEM Privileged Integration). */
    fun level2OemCapabilities(): List<IntegrationCapability> = listOf(
        IntegrationCapability(
            id = "oem_privileged_services",
            name = "Privileged System Services & Deep OS Controls",
            tier = IntegrationTier.LEVEL_2_IQOO_OEM,
            androidMechanism = "Platform-signed System Services / Privileged Permissions (iQOO OriginOS / FuntouchOS)",
            requiresExplicitUserAuthorization = true,
            isCurrentlyAvailableInApk = false,
            honestLimitation = "Unavailable to third-party APKs; requires iQOO OEM system image integration for silent system-settings toggles and cross-user window management.",
        ),
        IntegrationCapability(
            id = "oem_vendor_ai_runtime",
            name = "Vendor NPU / On-Device AI Runtime Scheduling",
            tier = IntegrationTier.LEVEL_2_IQOO_OEM,
            androidMechanism = "iQOO / Snapdragon NPU Priority Runtime, Thermal Governor & Background Inference Quotas",
            requiresExplicitUserAuthorization = false,
            isCurrentlyAvailableInApk = false,
            honestLimitation = "Standard APKs schedule compute via WorkManager and public PowerManager thermal APIs; direct NPU priority queues require OEM runtime integration.",
        ),
        IntegrationCapability(
            id = "oem_sensor_arbitration",
            name = "System-Level Sensor & Always-On Wake Arbitration",
            tier = IntegrationTier.LEVEL_2_IQOO_OEM,
            androidMechanism = "DSP Low-Power Wakeword & System Sensor Hub Arbitration",
            requiresExplicitUserAuthorization = true,
            isCurrentlyAvailableInApk = false,
            honestLimitation = "Standard APKs cannot hold unrestricted background microphone/camera access on Android 14–17; always-on DSP wake requires OEM integration.",
        ),
    )

    /** Returns every Level 1 and Level 2 capability in deterministic order. */
    fun allCapabilities(): List<IntegrationCapability> = level1Capabilities() + level2OemCapabilities()

    /**
     * Audits live on-device authorization status for all Level 1 and Level 2 capabilities.
     * Safe to call on any thread; catches platform exceptions cleanly.
     */
    fun auditCapabilities(
        context: Context,
        sensorEngine: SensorIntelligenceEngine? = null,
    ): List<CapabilityAuditStatus> {
        val app = context.applicationContext
        val tier = activeTier(app)
        val notifAccess = runCatching {
            NotificationManagerCompat.getEnabledListenerPackages(app).contains(app.packageName)
        }.getOrDefault(false)
        val a11yEnabled = isAccessibilityEnabled(app)
        val dndAccess = runCatching {
            app.getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true
        }.getOrDefault(false)
        val storageAccess = runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
        val mediaAccess = hasPhotoPermission(app)
        val sensorsPaused = sensorEngine?.allSensorsPaused?.value == true

        return allCapabilities().map { cap ->
            when (cap.id) {
                "android_intents" -> CapabilityAuditStatus(
                    capability = cap,
                    authorizedNow = true,
                    statusDetail = "Available via public Android Intents",
                )
                "share_intents" -> CapabilityAuditStatus(
                    capability = cap,
                    authorizedNow = true,
                    statusDetail = "Active on explicit user share / picker actions",
                )
                "notification_listener" -> CapabilityAuditStatus(
                    capability = cap,
                    authorizedNow = notifAccess,
                    statusDetail = if (notifAccess) "Granted in Android Notification Access" else "Not granted — user can enable in Settings",
                )
                "accessibility_service" -> CapabilityAuditStatus(
                    capability = cap,
                    authorizedNow = a11yEnabled,
                    statusDetail = if (a11yEnabled) "Enabled by user in Android Accessibility" else "Not enabled — user can enable in Settings",
                )
                "camera_apis" -> {
                    val camAllowed = sensorEngine?.isSensorAuthorized(SensorKind.CAMERA) ?: !sensorsPaused
                    val hasCamHw = runCatching {
                        app.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
                    }.getOrDefault(false)
                    CapabilityAuditStatus(
                        capability = cap,
                        authorizedNow = hasCamHw && !sensorsPaused && camAllowed,
                        statusDetail = when {
                            !hasCamHw -> "No camera hardware detected"
                            sensorsPaused -> "Blocked by NOSIH global sensor pause kill-switch"
                            !camAllowed -> "Camera opt-in disabled in NOSIH Sensor Privacy settings"
                            else -> "Ready via user-authorized camera capture intent + local OCR"
                        },
                    )
                }
                "public_system_apis" -> CapabilityAuditStatus(
                    capability = cap,
                    authorizedNow = !sensorsPaused,
                    statusDetail = "DND policy=${if (dndAccess) "granted" else "settings prompt"}, " +
                        "photos=${if (mediaAccess) "granted" else "opt-in"}, " +
                        "files=${if (storageAccess) "granted" else "opt-in"}, " +
                        "sensors=${if (sensorsPaused) "paused" else "active-on-demand"}",
                )
                else -> CapabilityAuditStatus(
                    capability = cap,
                    authorizedNow = tier == IntegrationTier.LEVEL_2_IQOO_OEM,
                    statusDetail = if (tier == IntegrationTier.LEVEL_2_IQOO_OEM) {
                        "Privileged OEM system integration active"
                    } else {
                        "Planned for Level 2 iQOO OEM integration (not claimed by Level 1 APK)"
                    },
                )
            }
        }
    }

    /** Formats a concise, human-readable transparency report suitable for UI diagnostics or prompts. */
    fun toTransparencyReport(
        context: Context,
        sensorEngine: SensorIntelligenceEngine? = null,
    ): String = buildString {
        val tier = activeTier(context)
        appendLine("[NOSIH Android Integration Boundary]")
        appendLine("Active Tier: ${tier.title}")
        appendLine("Policy: Zero unrestricted background access; explicit user authorization & visible indicators required.")
        for (entry in auditCapabilities(context, sensorEngine)) {
            val state = if (entry.authorizedNow) "ACTIVE" else "BOUNDED"
            appendLine("- [${entry.capability.tier.code}] ${entry.capability.name}: $state (${entry.statusDetail})")
        }
    }.trim()

    private fun isAccessibilityEnabled(context: Context): Boolean = runCatching {
        val am = context.getSystemService(AccessibilityManager::class.java) ?: return false
        val enabled = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        enabled.any { it.resolveInfo?.serviceInfo?.packageName == context.packageName }
    }.getOrDefault(false)

    private fun hasPhotoPermission(context: Context): Boolean {
        fun granted(p: String) = runCatching {
            context.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                granted(Manifest.permission.READ_MEDIA_IMAGES) || granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
                granted(Manifest.permission.READ_MEDIA_IMAGES)
            else ->
                granted(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }
}
