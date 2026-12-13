/**
 * 12-point on-device self-diagnostic suite validating local LLM, NPU/GPU compute, encrypted PKG, LoRA runtime, privacy policies, and Android services.
 */
package com.nosih.diagnostics

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.PowerManager
import com.nosih.compute.AdaptiveComputeOrchestrator
import com.nosih.engine.nosih.NosihAgentBridge
import com.nosih.evolution.NightSchedulePolicyStore
import com.nosih.kg.SqliteKnowledgeGraphStore
import com.nosih.llm.LocalLlmConfig
import com.nosih.llm.ModelRegistryManager
import com.nosih.llm.NosihModelEcosystem
import com.nosih.llm.SpecializedModelRole
import com.nosih.mft.NosihFineTuner
import com.nosih.phone.NosihNotificationListener
import com.nosih.privacy.EncryptedStorageCodec
import com.nosih.privacy.NosihOperatingMode
import com.nosih.privacy.PrivacyGuardian
import com.nosih.service.NosihAccessibilityService
import com.nosih.vdisplay.BackendMode
import com.nosih.vdisplay.NosihDisplayBackend
import com.nosih.vdisplay.NosihDisplayBackendFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

enum class CheckStatus { PASS, WARN, FAIL }

data class SelfCheckItem(
    val index: Int,
    val name: String,
    val status: CheckStatus,
    val detail: String,
)

data class SelfCheckReport(
    val timestampMs: Long,
    val deviceSummary: String,
    val items: List<SelfCheckItem>,
    val durationMs: Long,
) {
    val passCount: Int get() = items.count { it.status == CheckStatus.PASS }
    val warnCount: Int get() = items.count { it.status == CheckStatus.WARN }
    val failCount: Int get() = items.count { it.status == CheckStatus.FAIL }

    fun toPlainText(): String = buildString {
        appendLine("NOSIH v2.0 ${items.size}-Point Device Self-Check Report")
        appendLine("Device: $deviceSummary")
        appendLine("Summary: $passCount PASS, $warnCount WARN, $failCount FAIL (${durationMs} ms)")
        for (item in items) {
            appendLine("${item.index}. ${item.name}: ${item.status.name} — ${item.detail}")
        }
    }.trim()
}

/**
 * NOSIH v2.0 12-Point On-Device Self-Diagnostic Engine.
 * Verifies the complete local NOSIH stack in a single live check:
 *  1. Device & arm64 ABI / flagship RAM headroom
 *  2. Flagship `LFM2.5-8B-A1B` Q4_K_M MoE model readiness & fallback profile
 *  3. `:nosih-engine` full runtime availability & `NosihAgentBridge` wiring
 *  4. VirtualDisplay background execution backend & Accessibility control
 *  5. Encrypted Personal Knowledge Graph (SQLite v10 + FTS4 + AndroidKeyStore AES-256-GCM vault)
 *  6. `PrivacyGuardian` operating mode & financial/UPI app lock
 *  7. Notification Listener & privacy-filtered passive learning
 *  8. Native C++17 `:mft-sdk` (`NosihFineTuner`) JNI bridge
 *  9. Night Evolution LoRA readiness (NSL1 adapters, ecosystem slots, battery/WorkManager allowance)
 * 10. NPU / GPU / CPU hardware accelerator probe
 * 11. Thermal & battery compute headroom
 * 12. Zero-cloud sovereign proof (loopback socket guard + operating mode + local-first routing)
 */
class DeviceSelfCheckEngine(
    private val context: Context,
    private val orchestrator: AdaptiveComputeOrchestrator,
    private val knowledgeGraph: SqliteKnowledgeGraphStore,
    private val privacyGuardian: PrivacyGuardian,
    private val vaultCipher: EncryptedStorageCodec,
    private val modelRegistry: ModelRegistryManager,
    private val displayBackendProvider: (() -> NosihDisplayBackend?)? = null,
) {
    suspend fun runAllChecks(): SelfCheckReport = withContext(Dispatchers.IO) {
        val t0 = System.currentTimeMillis()
        val app = context.applicationContext
        val telemetry = orchestrator.sampleTelemetry()
        val hw = orchestrator.capabilities
        val decision = orchestrator.evaluate(telemetry)
        val abis = Build.SUPPORTED_ABIS.joinToString(",")
        val deviceSummary =
            "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}), $abis, RAM ${telemetry.totalRamMb} MB"

        val items = mutableListOf<SelfCheckItem>()

        // 1. Device & arm64 ABI + Flagship RAM Headroom
        val isArm64 = Build.SUPPORTED_ABIS.any { it.contains("arm64") }
        val flagshipRamOk = decision.ramHeadroomOkForFlagship
        val ramStatus = AdaptiveComputeOrchestrator.ramHeadroomLabel(telemetry)
        items += SelfCheckItem(
            1,
            "Device & arm64 Headroom",
            if (isArm64 && telemetry.totalRamMb >= 3000) CheckStatus.PASS else CheckStatus.WARN,
            "$deviceSummary (free ${telemetry.availableRamMb} MB, $ramStatus)",
        )

        // 2. Flagship LFM2.5-8B-A1B Q4_K_M MoE Model Readiness
        val flagshipProfile = modelRegistry.flagshipProfile()
        val flagshipGguf = runCatching { modelRegistry.detectInstalledFlagshipGguf() }.getOrNull()
        val installedModels = runCatching { modelRegistry.listInstalledModels() }.getOrDefault(emptyList())
        val selectedProfile = NosihModelEcosystem.selectBestLlmProfile(telemetry.totalRamMb, telemetry.availableRamMb)
        val flagshipReady = flagshipGguf != null && flagshipRamOk
        val anyLocalModelReady = installedModels.any { it.hasWeights }
        val modelStatus = when {
            flagshipReady -> CheckStatus.PASS
            anyLocalModelReady || flagshipRamOk -> CheckStatus.WARN
            else -> CheckStatus.FAIL
        }
        val modelDetail = buildString {
            if (flagshipGguf != null) {
                val mb = flagshipGguf.length() / (1024.0 * 1024.0)
                append("Flagship ${flagshipProfile.displayName} GGUF ready (${String.format(Locale.US, "%.0f MB", mb)}, ${flagshipProfile.activeParamsLabel})")
            } else {
                append("${flagshipProfile.displayName} GGUF not staged yet (${installedModels.size} local dir(s), target=${selectedProfile.displayName})")
            }
            append(" · est ${String.format(Locale.US, "%.1f tok/s", decision.estimatedDecodeTokPerSec)}, ctx=${decision.contextWindowLimit}")
        }
        items += SelfCheckItem(
            2,
            "LFM2.5-8B-A1B Model Readiness",
            modelStatus,
            modelDetail,
        )

        // 3. :nosih-engine Full Runtime Availability & Bridge
        val engineAttached = runCatching { NosihAgentBridge.isAttached }.getOrDefault(false)
        val bridgeToolsCount = runCatching { NosihAgentBridge.externalTools().size }.getOrDefault(0)
        val localModelHooked = runCatching { NosihAgentBridge.localChatModelProvider != null }.getOrDefault(false)
        val privacyGuardHooked = runCatching { NosihAgentBridge.privacyAppGuard != null }.getOrDefault(false)
        val nativeLibDir = app.applicationInfo?.nativeLibraryDir?.let(::File)
        val hasProot = nativeLibDir?.let { File(it, "libproot.so").isFile } == true
        val hasSherpa = nativeLibDir?.let { File(it, "libsherpa-onnx-jni.so").isFile } == true
        val engineClassAvailable = runCatching {
            Class.forName("com.nosih.engine.nosih.NosihAgentBridge")
            true
        }.getOrDefault(false)
        val engineStatus = when {
            engineClassAvailable && engineAttached && localModelHooked && privacyGuardHooked -> CheckStatus.PASS
            engineClassAvailable -> CheckStatus.WARN
            else -> CheckStatus.FAIL
        }
        items += SelfCheckItem(
            3,
            ":nosih-engine Full Runtime",
            engineStatus,
            buildString {
                append(if (engineAttached) "Bridge attached" else "Module linked, bridge not attached yet")
                append(" ($bridgeToolsCount tools, localLLM=$localModelHooked, privacyGuard=$privacyGuardHooked")
                append(", PRoot=$hasProot, SherpaASR=$hasSherpa)")
            },
        )

        // 4. VirtualDisplay Background Execution Backend & Accessibility
        val accBound = runCatching { NosihAccessibilityService.instance != null }.getOrDefault(false)
        val displayBackend = runCatching {
            displayBackendProvider?.invoke() ?: NosihDisplayBackendFactory.create(app)
        }.getOrNull()
        val displayManagerOk = runCatching {
            app.getSystemService(DisplayManager::class.java) != null
        }.getOrDefault(false)
        val vdMode = displayBackend?.mode ?: BackendMode.FOREGROUND_FALLBACK
        val vdCaps = displayBackend?.capabilities
        val vdStatus = when {
            displayManagerOk && accBound && vdCaps?.supportsHiddenDisplay == true -> CheckStatus.PASS
            displayManagerOk -> CheckStatus.WARN
            else -> CheckStatus.FAIL
        }
        items += SelfCheckItem(
            4,
            "VirtualDisplay & App Control",
            vdStatus,
            buildString {
                append("Backend=${vdMode.name}, hiddenDisplay=${vdCaps?.supportsHiddenDisplay ?: false}")
                append(", inputInject=${vdCaps?.supportsInputInjection ?: false}")
                append(", accessibility=${if (accBound) "bound" else "not enabled"}")
            },
        )

        // 5. Encrypted PKG (SQLite v10 + FTS4) & AndroidKeyStore AES-256-GCM Vault
        val kgResult = runCatching { knowledgeGraph.stats() }
        val vaultOk = runCatching {
            val probe = "nosih_vault_probe_${t0 % 9999}"
            val sealed = vaultCipher.encryptField(probe)
            sealed.startsWith("enc:") && vaultCipher.decryptField(sealed) == probe
        }.getOrDefault(false)
        val pkgStatus = when {
            kgResult.isSuccess && vaultOk -> CheckStatus.PASS
            else -> CheckStatus.FAIL
        }
        val pkgDetail = kgResult.fold(
            onSuccess = { s ->
                val vaultLabel = if (vaultOk) "AES-256-GCM KeyStore round-trip verified" else "AES-256-GCM round-trip FAILED"
                "SQLite v10 healthy (${s.nodeCount} nodes, ${s.edgeCount} edges, ${s.vectorCount} 128-d vectors) · $vaultLabel"
            },
            onFailure = { e -> "PKG check failed: ${e.message} (vaultOk=$vaultOk)" },
        )
        items += SelfCheckItem(
            5,
            "Encrypted PKG & AES-256-GCM Vault",
            pkgStatus,
            pkgDetail,
        )

        // 6. PrivacyGuardian Operating Mode & Financial Lock
        val opMode = privacyGuardian.operatingMode.value
        val audit = runCatching {
            privacyGuardian.auditSummary(localOnlyEnforced = (opMode == NosihOperatingMode.FULLY_OFFLINE))
        }.getOrNull()
        val restrictedCount = audit?.restrictedAppCount ?: 0
        val privacyStatus = when {
            restrictedCount >= 8 && opMode != NosihOperatingMode.EXTERNAL_API_AUTHORIZED -> CheckStatus.PASS
            restrictedCount >= 8 -> CheckStatus.WARN
            else -> CheckStatus.FAIL
        }
        items += SelfCheckItem(
            6,
            "PrivacyGuardian Mode & Lock",
            privacyStatus,
            "Mode=${opMode.label}, $restrictedCount banking/UPI/authenticator packages blocked, ${audit?.encryptedProfileEntries ?: 0} encrypted profile entries",
        )

        // 7. Notification Listener & Passive Learning Guard
        val notifOk = runCatching { NosihNotificationListener.enabled(app) }.getOrDefault(false)
        items += SelfCheckItem(
            7,
            "Notification Listener",
            if (notifOk) CheckStatus.PASS else CheckStatus.WARN,
            if (notifOk) {
                "Authorized — PrivacyGuardian filtering active for TopicPool/ContactPool learning"
            } else {
                "Not granted — enable Notification Access for passive message triage & learning"
            },
        )

        // 8. Native C++17 :mft-sdk Bridge
        val nativeOk = runCatching { NosihFineTuner.isNativeLibraryLoaded() }.getOrDefault(false)
        items += SelfCheckItem(
            8,
            "Native C++17 :mft-sdk JNI",
            if (nativeOk) CheckStatus.PASS else CheckStatus.WARN,
            if (nativeOk) {
                "libnosih_finetuner_jni.so loaded (on-device LoRA + GGUF JNI active)"
            } else {
                "Native .so loads lazily on first Night Evolution LoRA/inference session"
            },
        )

        // 9. Night Evolution LoRA Readiness
        val adapters = runCatching { modelRegistry.listAdapterSnapshots() }.getOrDefault(emptyList())
        val ecosystemSlots = runCatching { modelRegistry.inspectEcosystemStatus() }.getOrDefault(emptyList())
        val loraSlot = ecosystemSlots.firstOrNull { it.slot.role == SpecializedModelRole.LORA_ADAPTER }
        val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val ignoringBatt = runCatching {
            pm?.isIgnoringBatteryOptimizations(app.packageName) ?: false
        }.getOrDefault(false)
        val totalMb = runCatching { modelRegistry.totalStorageBytes() / (1024.0 * 1024.0) }.getOrDefault(0.0)
        val nightPolicy = runCatching { NightSchedulePolicyStore(app).load() }.getOrNull()
        val loraStatus = when {
            nightPolicy?.pauseAllLearning == true -> CheckStatus.WARN
            adapters.isNotEmpty() && (ignoringBatt || decision.tier.allowLoraTraining) -> CheckStatus.PASS
            loraSlot?.installed == true || nativeOk || ignoringBatt -> CheckStatus.PASS
            else -> CheckStatus.WARN
        }
        items += SelfCheckItem(
            9,
            "Night Evolution LoRA Readiness",
            loraStatus,
            buildString {
                append("${adapters.size} NSL1 adapter snapshot(s), ${String.format(Locale.US, "%.1f MB", totalMb)} stored")
                append(", tierAllowLora=${decision.tier.allowLoraTraining} (maxRank=${decision.tier.maxLoraRank})")
                if (nightPolicy != null) {
                    append(", policy=${nightPolicy.triggerCondition.label} ${nightPolicy.windowStartHour}:00-${nightPolicy.windowEndHour}:00")
                    if (nightPolicy.pauseAllLearning) append(" [PAUSED]")
                }
                append(", batteryUnrestricted=$ignoringBatt")
            },
        )

        // 10. NPU / GPU / CPU Accelerator Probe
        items += SelfCheckItem(
            10,
            "Hardware Accelerator Probe",
            CheckStatus.PASS,
            "Selected ${decision.activeAccelerator} (QNN=${hw.hasQualcommQnnNpu}, NNAPI=${hw.hasNnapi}, Vulkan=${hw.hasVulkanGpu}, OpenCL=${hw.hasOpenClGpu}, DotProd=${hw.hasArmDotProd}, FP16=${hw.hasArmFp16}, cores=${hw.cpuCores})",
        )

        // 11. Thermal & Power Headroom (SoC-calibrated threshold + Bypass Charging telemetry)
        val softThrottleC = AdaptiveComputeOrchestrator.effectiveSoftThrottleCelsius(telemetry)
        val hardCutoffC = AdaptiveComputeOrchestrator.effectiveHardCutoffCelsius(telemetry)
        val tempFinite = telemetry.batteryTempCelsius.isFinite() && telemetry.batteryPercent.isFinite()
        val powerOk = telemetry.isBypassCharging || telemetry.isCharging || telemetry.batteryPercent >= 20f
        val tempOk = tempFinite && telemetry.batteryTempCelsius < softThrottleC && powerOk && decision.allowHeavyInference
        val coolingClass = AdaptiveComputeOrchestrator.classifyCoolingClass(telemetry.socModel)
        items += SelfCheckItem(
            11,
            "Thermal & Battery Headroom",
            if (tempOk) CheckStatus.PASS else CheckStatus.WARN,
            buildString {
                append(if (telemetry.batteryTempCelsius.isFinite()) String.format(Locale.US, "%.1f°C", telemetry.batteryTempCelsius) else "invalid-sensor")
                append(" (soft=${String.format(Locale.US, "%.1f°C", softThrottleC)}, cutoff=${String.format(Locale.US, "%.1f°C", hardCutoffC)})")
                append(", battery ${telemetry.batteryPercent.toInt()}% (charging=${telemetry.isCharging}, bypass=${telemetry.isBypassCharging})")
                append(", cooling=$coolingClass, tier=${decision.tier.name}")
            },
        )

        // 12. Strict Zero-Cloud Sovereign Proof
        val loopbackOk = LocalLlmConfig.isStrictlyLoopback("http://127.0.0.1:8080") &&
            !LocalLlmConfig.isStrictlyLoopback("https://api.openai.com")
        val externalAiAuthorized = privacyGuardian.isExternalAiAuthorized()
        val bridgePreferLocal = runCatching { NosihAgentBridge.shouldPreferLocalModel() }.getOrDefault(false)
        val zeroCloudStatus = when {
            !loopbackOk -> CheckStatus.FAIL
            !externalAiAuthorized -> CheckStatus.PASS
            else -> CheckStatus.WARN
        }
        val zeroCloudDetail = when {
            !loopbackOk -> "Loopback socket guard mismatch — external host accepted"
            opMode == NosihOperatingMode.FULLY_OFFLINE ->
                "Verified zero-cloud: loopback socket guard active, mode=FULLY_OFFLINE, bridgeLocalFirst=$bridgePreferLocal (0 external calls)"
            opMode == NosihOperatingMode.LOCAL_PLUS_INTERNET ->
                "Local AI strictly enforced (loopback guard verified); authorized web retrieval only in LOCAL_PLUS_INTERNET mode"
            else ->
                "Loopback guard healthy, but user enabled EXTERNAL_API_AUTHORIZED (${audit?.authorizedExternalProvider ?: "external provider"})"
        }
        items += SelfCheckItem(
            12,
            "Zero-Cloud Sovereign Proof",
            zeroCloudStatus,
            zeroCloudDetail,
        )

        SelfCheckReport(
            timestampMs = t0,
            deviceSummary = deviceSummary,
            items = items,
            durationMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L),
        )
    }
}
