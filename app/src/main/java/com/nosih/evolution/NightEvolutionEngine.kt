/**
 * Five-stage overnight on-device consolidation and LoRA personalization coordinator with holdout validation, diff tracking, and rollback auditing.
 */
package com.nosih.evolution

import android.content.ContentValues
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.PowerManager
import com.nosih.chat.ChatDb
import com.nosih.compute.AdaptiveComputeOrchestrator
import com.nosih.compute.ComputeTier
import com.nosih.kg.HybridMemoryRetriever
import com.nosih.kg.SqliteKnowledgeGraphStore
import com.nosih.memory.Confidence
import com.nosih.memory.Memory
import com.nosih.memory.MemorySecrets
import com.nosih.memory.MemoryStore
import com.nosih.privacy.PrivacyGuardian
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.Locale

data class ConsolidationDiff(
    val memoriesBefore: Int,
    val memoriesAfter: Int,
    val duplicatesMerged: Int,
    val piiScrubbed: Int,
    val kgNodesBefore: Int,
    val kgNodesAfter: Int,
    val kgEdgesBefore: Int,
    val kgEdgesAfter: Int,
    val nodesDecayed: Int,
    val valLossBefore: Float?,
    val valLossAfter: Float?,
    val loraPromoted: Boolean,
    val loraRolledBack: Boolean,
)

data class EvolutionRunRecord(
    val id: Long,
    val startedAt: Long,
    val finishedAt: Long,
    val triggerMode: String,
    val computeTier: String,
    val memoriesMerged: Int,
    val nodesUpserted: Int,
    val edgesUpserted: Int,
    val nodesDecayed: Int,
    val loraSteps: Int,
    val initialLoss: Float?,
    val finalLoss: Float?,
    val checkpointPath: String?,
    val evalRecallScore: Float,
    val maxTempCelsius: Float?,
    val status: String,
    val summaryJson: String,
    val adapterVersion: String? = null,
    val holdoutImproved: Boolean? = null,
    val loraRolledBack: Boolean = false,
    val estimatedEnergyMah: Float = 0f,
    val valLossBefore: Float? = null,
    val valLossAfter: Float? = null,
    val pausedByPolicy: Boolean = false,
    val pauseReason: String? = null,
    val computeDurationMs: Long = 0L,
    val tasksContinued: Int = 0,
)

/**
 * Transparent Learning History summary exposed to users and judges (Concept Feature 5):
 * memories consolidated, models personalized, installed adapter version, paused sessions,
 * compute/energy/thermal statistics, and holdout validation improvement vs rollback outcomes.
 */
data class LearningHistorySummary(
    val totalRuns: Int,
    val completedRuns: Int,
    val pausedSessionsCount: Int,
    val totalMemoriesConsolidated: Int,
    val totalKgNodesUpserted: Int,
    val totalKgEdgesUpserted: Int,
    val totalNodesDecayed: Int,
    val modelsPersonalizedCount: Int,
    val totalLoraSteps: Int,
    val installedAdapterVersion: String,
    val activeCheckpointPath: String?,
    val lastRunStatus: String,
    val lastRunTimestampMs: Long?,
    val lastHoldoutOutcome: String,
    val holdoutImprovedCount: Int,
    val rollbackCount: Int,
    val averageRecallAt5: Float,
    val peakTempCelsius: Float?,
    val totalEstimatedEnergyMah: Float,
    val lastComputeTier: String,
    val activePolicy: NightSchedulePolicy,
    val recentRuns: List<EvolutionRunRecord>,
    val pausedReasons: List<String> = emptyList(),
    val latestValLossDelta: Float? = null,
    val averageValLossDelta: Float? = null,
    val totalComputeMs: Long = 0L,
    val totalTasksContinued: Int = 0,
)

/**
 * NOSIH 5-Stage Night Evolution Engine with Adaptive Night Policy Controls,
 * Before/After Consolidation Diffs, Transparent Learning History & LoRA Hot-Reload:
 *   Stage 0: Enforce [NightSchedulePolicy] (pause toggle, window, charging/idle, thermal & storage caps)
 *   Stage 1: Memory Consolidation & Privacy Scrubbing (deduplicate near-identical facts, drop PII/OTP leaks)
 *   Stage 2: Personal Knowledge Graph & Vector Sync (extract triples, embed memories locally)
 *   Stage 3: Ebbinghaus Decay & FTS4 Index Optimization
 *   Stage 4: Hardware-Aware On-Device LoRA Fine-Tuning via NosihFineTuner C++17 + PowerMonitor + Rollback Guard
 *   Stage 5: Continuous Evaluation (Recall@5, Privacy Clean Rate, Holdout Loss) + Adapter Hot-Reload
 */
class NightEvolutionEngine(
    private val context: Context,
    private val memoryStore: MemoryStore,
    private val kgStore: SqliteKnowledgeGraphStore,
    private val retriever: HybridMemoryRetriever,
    private val privacyGuardian: PrivacyGuardian,
    private val orchestrator: AdaptiveComputeOrchestrator,
    private val loraTrainer: NightLoraTrainer,
    private val extraTrainingSamplesProvider: () -> List<NightTrainingSample> = { emptyList() },
    private val onAdapterPromoted: () -> Unit = {},
    private val approvedSignalsProvider: () -> List<ApprovedTrainingSignal> = { emptyList() },
    private val onContinueEligibleTasks: suspend (wifiAllowed: Boolean) -> Int = { 0 },
) {
    private val appContext = context.applicationContext
    private val dbHelper = ChatDb.get(appContext)
    private val evaluator = EvolutionEvaluator(retriever)
    private val policyStore = NightSchedulePolicyStore(appContext)
    private val cycleMutex = Mutex()

    val schedulePolicy: StateFlow<NightSchedulePolicy> = policyStore.policy

    @Volatile
    var lastDiff: ConsolidationDiff? = null
        private set

    fun getSchedulePolicy(): NightSchedulePolicy = policyStore.load()

    fun updateSchedulePolicy(policy: NightSchedulePolicy): NightSchedulePolicy {
        val saved = policyStore.update(policy)
        runCatching { NightEvolutionScheduler.applyPolicy(appContext, saved) }
        return saved
    }

    fun setPauseAllLearning(paused: Boolean): NightSchedulePolicy =
        updateSchedulePolicy(getSchedulePolicy().copy(pauseAllLearning = paused))

    suspend fun runCycle(
        triggerMode: String = "nightly_scheduled",
        forceManualDemo: Boolean = false,
    ): EvolutionRunRecord = cycleMutex.withLock {
        withContext(Dispatchers.Default) {
        val startedAt = System.currentTimeMillis()
        val policy = policyStore.load()
        val decision = orchestrator.evaluate(
            forceManualDemo = forceManualDemo,
            localOnly = !privacyGuardian.isExternalAiAuthorized(),
        )

        // Stage 0: Enforce user-configured NightSchedulePolicy before heavy compute
        val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val pm = appContext.getSystemService(PowerManager::class.java)
        val isDeviceIdle = !(pm?.isInteractive ?: false)
        val storageUsedMb = computeLearningStorageMb()
        val gate = policy.evaluateGate(
            currentHour = currentHour,
            isCharging = decision.telemetry.isCharging || decision.telemetry.isPluggedIn,
            isDeviceIdle = isDeviceIdle,
            batteryTempCelsius = decision.telemetry.batteryTempCelsius,
            currentStorageMb = storageUsedMb,
            forceManualDemo = forceManualDemo,
            isBypassCharging = decision.telemetry.isBypassCharging,
        )

        if (!gate.allowed) {
            val summaryJson = JSONObject()
                .put("reason", gate.reason)
                .put("pauseReason", gate.reason)
                .put("pausedByPolicy", true)
                .put("policyMaxTempC", policy.maxTempCelsius.toDouble())
                .put("policyMaxEnergyMah", policy.maxEnergyBudgetMah)
                .put("storageUsedMb", storageUsedMb)
                .put("adapterVersion", loraTrainer.currentAdapterVersion())
                .put("estimatedEnergyMah", 0.0)
                .put("computeDurationMs", 0L)
                .put("tasksContinued", 0)
                .toString()
            return@withContext persistRun(
                startedAt = startedAt,
                finishedAt = System.currentTimeMillis(),
                triggerMode = triggerMode,
                computeTier = decision.tier.name,
                memoriesMerged = 0,
                nodesUpserted = 0,
                edgesUpserted = 0,
                nodesDecayed = 0,
                loraSteps = 0,
                initialLoss = null,
                finalLoss = null,
                checkpointPath = loraTrainer.latestCheckpointFile().takeIf { it.exists() }?.absolutePath,
                evalRecallScore = 0f,
                maxTempC = decision.telemetry.batteryTempCelsius,
                status = gate.statusCode,
                summaryJson = summaryJson,
                adapterVersion = loraTrainer.currentAdapterVersion(),
                holdoutImproved = null,
                loraRolledBack = false,
                estimatedEnergyMah = 0f,
                valLossBefore = null,
                valLossAfter = null,
                pausedByPolicy = true,
                pauseReason = gate.reason,
                computeDurationMs = 0L,
                tasksContinued = 0,
            )
        }

        if (decision.tier == ComputeTier.THERMAL_GUARD) {
            val summaryJson = JSONObject()
                .put("reason", decision.reason)
                .put("pauseReason", decision.reason)
                .put("pausedByPolicy", true)
                .put("adapterVersion", loraTrainer.currentAdapterVersion())
                .put("estimatedEnergyMah", 0.0)
                .put("computeDurationMs", 0L)
                .put("tasksContinued", 0)
                .toString()
            return@withContext persistRun(
                startedAt = startedAt,
                finishedAt = System.currentTimeMillis(),
                triggerMode = triggerMode,
                computeTier = decision.tier.name,
                memoriesMerged = 0,
                nodesUpserted = 0,
                edgesUpserted = 0,
                nodesDecayed = 0,
                loraSteps = 0,
                initialLoss = null,
                finalLoss = null,
                checkpointPath = loraTrainer.latestCheckpointFile().takeIf { it.exists() }?.absolutePath,
                evalRecallScore = 0f,
                maxTempC = decision.telemetry.batteryTempCelsius,
                status = "DEFERRED_THERMAL_OR_BATTERY",
                summaryJson = summaryJson,
                adapterVersion = loraTrainer.currentAdapterVersion(),
                holdoutImproved = null,
                loraRolledBack = false,
                estimatedEnergyMah = 0f,
                valLossBefore = null,
                valLossAfter = null,
                pausedByPolicy = true,
                pauseReason = decision.reason,
                computeDurationMs = 0L,
                tasksContinued = 0,
            )
        }

        val kgBefore = kgStore.stats()
        val allMemories = memoryStore.observeOnce()

        // Stage 1: Consolidate duplicate memories & drop any leaked secrets
        val (dupsMerged, piiScrubbed) = deduplicateAndScrubMemories(allMemories)
        val mergedCount = dupsMerged + piiScrubbed
        val cleanMemories = memoryStore.observeOnce()

        // Stage 2: Sync Personal Knowledge Graph & local semantic embeddings
        var nodesTouched = 0
        var edgesTouched = 0
        for (mem in cleanMemories) {
            if (!MemorySecrets.isSafeForTraining(mem.text)) continue
            val (n, e) = kgStore.ingestMemory(mem, nowMs = startedAt)
            nodesTouched += n
            edgesTouched += e
        }

        // Stage 3: Apply Ebbinghaus decay to stale nodes & optimize FTS4 segments
        val decayedNodes = kgStore.applyDecay(nowMs = startedAt)
        runCatching {
            dbHelper.writable.execSQL("INSERT INTO memories_fts(memories_fts) VALUES('optimize')")
        }

        // Stage 4: Optional on-device LoRA fine-tuning via NosihFineTuner C++17 + PowerMonitor + Rollback
        val kgNodes = kgStore.listAllNodes(limit = 64)
        val decryptedProfile = runCatching { privacyGuardian.readAllDecryptedProfile() }.getOrDefault(emptyMap())
        val approvedSignals = runCatching { approvedSignalsProvider() }.getOrDefault(emptyList())
        val baseSamples = NightDatasetBuilder.buildSamples(
            memories = cleanMemories,
            kgNodes = kgNodes,
            decryptedProfile = decryptedProfile,
            maxSamples = 24,
            approvedSignals = approvedSignals,
        )
        val trajectorySamples = runCatching { extraTrainingSamplesProvider() }.getOrDefault(emptyList())
        val samples = (baseSamples + trajectorySamples).take(40)
        val loraResult = loraTrainer.runOvernightLora(
            samples = samples,
            decision = decision,
            maxTempThresholdC = policy.maxTempCelsius,
            maxEnergyBudgetMah = policy.maxEnergyBudgetMah,
        )
        if (loraResult.promoted) {
            onAdapterPromoted()
        }

        // Stage 5b (Night Intelligence Task 8): Eligible long-running task continuation
        // Enforces user's wifiOnlyWebRetrieval, thermal ceiling, and remaining energy budget.
        val tasksContinued = if (!loraResult.stoppedByThermalOrEnergyBudget) {
            val liveCheck = orchestrator.sampleTelemetry()
            val thermalHeadroomOk = liveCheck.batteryTempCelsius.isFinite() &&
                liveCheck.batteryTempCelsius < policy.maxTempCelsius
            val energyHeadroomOk = loraResult.estimatedEnergyMah < policy.maxEnergyBudgetMah.toFloat()
            if (thermalHeadroomOk && energyHeadroomOk) {
                val (hasNet, isWifi) = detectNetworkState()
                val wifiAllowed = policy.isNetworkRetrievalAllowed(
                    isWifiConnected = isWifi,
                    hasAnyNetwork = hasNet,
                )
                try {
                    onContinueEligibleTasks(wifiAllowed).coerceAtLeast(0)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    0
                }
            } else {
                0
            }
        } else {
            0
        }

        // Stage 5: Continuous Evaluation & Before/After Diff Capture
        val eval = evaluator.evaluate(
            memories = cleanMemories,
            initialLoss = loraResult.initialLoss,
            finalLoss = loraResult.finalLoss,
            valLossBefore = loraResult.valLossBefore,
            valLossAfter = loraResult.valLossAfter,
        )
        val kgAfter = kgStore.stats()
        val diff = ConsolidationDiff(
            memoriesBefore = allMemories.size,
            memoriesAfter = cleanMemories.size,
            duplicatesMerged = dupsMerged,
            piiScrubbed = piiScrubbed,
            kgNodesBefore = kgBefore.nodeCount,
            kgNodesAfter = kgAfter.nodeCount,
            kgEdgesBefore = kgBefore.edgeCount,
            kgEdgesAfter = kgAfter.edgeCount,
            nodesDecayed = decayedNodes,
            valLossBefore = loraResult.valLossBefore,
            valLossAfter = loraResult.valLossAfter,
            loraPromoted = loraResult.promoted,
            loraRolledBack = loraResult.rolledBack,
        )
        lastDiff = diff

        val finishedAt = System.currentTimeMillis()
        val status = when {
            loraResult.rolledBack -> "COMPLETED_LORA_ROLLED_BACK"
            loraResult.executed && loraResult.promoted -> "COMPLETED_WITH_LORA"
            loraResult.stoppedByThermalOrEnergyBudget -> "PAUSED_BUDGET_LIMIT"
            decision.tier == ComputeTier.ECO_CONSOLIDATION -> "COMPLETED_KG_ONLY"
            else -> "COMPLETED_KG_LORA_SKIPPED"
        }
        val adapterVer = loraResult.adapterVersion ?: loraTrainer.currentAdapterVersion()
        val holdoutImproved = eval.holdoutImproved

        val computeDurationMs = loraResult.computeDurationMs.takeIf { it > 0L }
            ?: (finishedAt - startedAt).coerceAtLeast(0L)
        val pauseReason = loraResult.pauseReason

        val summaryObj = JSONObject()
            .put("reason", decision.reason)
            .put("loraNote", loraResult.statusNote)
            .put("selectedModelId", loraResult.selectedModelId)
            .put("pipelineStagesCompleted", loraResult.pipelineStagesCompleted)
            .put("safetyChecksPassed", eval.safetyChecksPassed && loraResult.safetyChecksPassed)
            .put("regressionChecksPassed", eval.regressionChecksPassed)
            .put("memoriesBefore", diff.memoriesBefore)
            .put("memoriesAfter", diff.memoriesAfter)
            .put("duplicatesMerged", diff.duplicatesMerged)
            .put("piiScrubbed", diff.piiScrubbed)
            .put("kgNodesBefore", diff.kgNodesBefore)
            .put("kgNodesAfter", diff.kgNodesAfter)
            .put("kgEdgesBefore", diff.kgEdgesBefore)
            .put("kgEdgesAfter", diff.kgEdgesAfter)
            .put("loraPromoted", diff.loraPromoted)
            .put("loraRolledBack", diff.loraRolledBack)
            .put("trainableTensors", loraResult.trainableTensorCount)
            .put("throttleSleepMs", loraResult.totalThrottleSleepMs)
            .put("computeDurationMs", computeDurationMs)
            .put("tasksContinued", tasksContinued)
            .put("privacyCleanRate", String.format(Locale.US, "%.3f", eval.privacyCleanRate).toDouble())
            .put("evaluatedQueries", eval.evaluatedQueries)
            .put("adapterVersion", adapterVer)
            .put("estimatedEnergyMah", String.format(Locale.US, "%.4f", loraResult.estimatedEnergyMah).toDouble())
            .put("pausedByPolicy", loraResult.stoppedByThermalOrEnergyBudget)
            .put("policyMaxTempC", policy.maxTempCelsius.toDouble())
            .put("policyMaxEnergyMah", policy.maxEnergyBudgetMah)
            .put("storageUsedMb", storageUsedMb)

        if (!pauseReason.isNullOrBlank()) summaryObj.put("pauseReason", pauseReason)
        if (holdoutImproved != null) summaryObj.put("holdoutImproved", holdoutImproved)
        loraResult.valLossBefore?.takeIf { it.isFinite() }?.let { summaryObj.put("valLossBefore", it.toDouble()) }
        loraResult.valLossAfter?.takeIf { it.isFinite() }?.let { summaryObj.put("valLossAfter", it.toDouble()) }
        eval.valLossDelta?.takeIf { it.isFinite() }?.let { summaryObj.put("valLossDelta", it.toDouble()) }

        persistRun(
            startedAt = startedAt,
            finishedAt = finishedAt,
            triggerMode = triggerMode,
            computeTier = decision.tier.name,
            memoriesMerged = mergedCount,
            nodesUpserted = nodesTouched,
            edgesUpserted = edgesTouched,
            nodesDecayed = decayedNodes,
            loraSteps = loraResult.stepsCompleted,
            initialLoss = loraResult.initialLoss,
            finalLoss = loraResult.finalLoss,
            checkpointPath = loraResult.checkpointPath,
            evalRecallScore = eval.recallAt5,
            maxTempC = loraResult.maxTempCelsius,
            status = status,
            summaryJson = summaryObj.toString(),
            adapterVersion = adapterVer,
            holdoutImproved = holdoutImproved,
            loraRolledBack = loraResult.rolledBack,
            estimatedEnergyMah = loraResult.estimatedEnergyMah,
            valLossBefore = loraResult.valLossBefore,
            valLossAfter = loraResult.valLossAfter,
            pausedByPolicy = loraResult.stoppedByThermalOrEnergyBudget,
            pauseReason = pauseReason,
            computeDurationMs = computeDurationMs,
            tasksContinued = tasksContinued,
        )
        }
    }

    /**
     * Aggregates transparent Learning History for the NOSIH Dashboard and judge inspection.
     */
    fun learningHistorySummary(limit: Int = 20): LearningHistorySummary {
        val runs = recentRuns(limit = limit.coerceIn(1, 200))
        val activePolicy = policyStore.load()
        val pausedRuns = runs.count { it.pausedByPolicy || it.status.startsWith("PAUSED_") || it.status.startsWith("DEFERRED_") }
        val completedRuns = runs.count { it.status.startsWith("COMPLETED_") }
        val modelsPersonalized = runs.count { it.status == "COMPLETED_WITH_LORA" }
        val holdoutImprovedCount = runs.count { it.holdoutImproved == true }
        val rollbackCount = runs.count { it.loraRolledBack || it.status == "COMPLETED_LORA_ROLLED_BACK" }
        val recallRuns = runs.filter { it.status.startsWith("COMPLETED_") }
        val avgRecall = if (recallRuns.isEmpty()) 0f else {
            recallRuns.map { it.evalRecallScore }.average().toFloat()
        }
        val peakTemp = runs.mapNotNull { it.maxTempCelsius?.takeIf(Float::isFinite) }.maxOrNull()
        val totalEnergy = runs.sumOf { it.estimatedEnergyMah.toDouble() }.toFloat()
        val totalComputeMs = runs.sumOf { it.computeDurationMs.coerceAtLeast(0L) }
        val totalTasksContinued = runs.sumOf { it.tasksContinued.coerceAtLeast(0) }
        val pausedReasons = runs.mapNotNull { r ->
            if (r.pausedByPolicy || r.status.startsWith("PAUSED_") || r.status.startsWith("DEFERRED_")) {
                r.pauseReason?.takeIf { it.isNotBlank() } ?: r.status
            } else {
                null
            }
        }
        val valDeltas = runs.mapNotNull { r ->
            val b = r.valLossBefore
            val a = r.valLossAfter
            if (b != null && a != null && b.isFinite() && a.isFinite()) b - a else null
        }
        val latestValDelta = valDeltas.firstOrNull()
        val avgValDelta = if (valDeltas.isEmpty()) null else valDeltas.average().toFloat()
        val latest = runs.firstOrNull()
        val lastHoldoutOutcome = when {
            latest == null -> "NOT_RUN"
            latest.loraRolledBack || latest.status == "COMPLETED_LORA_ROLLED_BACK" -> "ROLLED_BACK"
            latest.holdoutImproved == true -> "IMPROVED"
            latest.loraSteps > 0 -> "STABLE"
            else -> "NOT_RUN"
        }

        return LearningHistorySummary(
            totalRuns = runs.size,
            completedRuns = completedRuns,
            pausedSessionsCount = pausedRuns,
            totalMemoriesConsolidated = runs.sumOf { it.memoriesMerged },
            totalKgNodesUpserted = runs.sumOf { it.nodesUpserted },
            totalKgEdgesUpserted = runs.sumOf { it.edgesUpserted },
            totalNodesDecayed = runs.sumOf { it.nodesDecayed },
            modelsPersonalizedCount = modelsPersonalized,
            totalLoraSteps = runs.sumOf { it.loraSteps },
            installedAdapterVersion = loraTrainer.currentAdapterVersion(),
            activeCheckpointPath = loraTrainer.latestCheckpointFile().takeIf { it.exists() }?.absolutePath,
            lastRunStatus = latest?.status ?: "NEVER_RUN",
            lastRunTimestampMs = latest?.finishedAt,
            lastHoldoutOutcome = lastHoldoutOutcome,
            holdoutImprovedCount = holdoutImprovedCount,
            rollbackCount = rollbackCount,
            averageRecallAt5 = avgRecall,
            peakTempCelsius = peakTemp,
            totalEstimatedEnergyMah = totalEnergy,
            lastComputeTier = latest?.computeTier ?: ComputeTier.ECO_CONSOLIDATION.name,
            activePolicy = activePolicy,
            recentRuns = runs,
            pausedReasons = pausedReasons,
            latestValLossDelta = latestValDelta,
            averageValLossDelta = avgValDelta,
            totalComputeMs = totalComputeMs,
            totalTasksContinued = totalTasksContinued,
        )
    }

    private suspend fun deduplicateAndScrubMemories(memories: List<Memory>): Pair<Int, Int> {
        var dups = 0
        var pii = 0
        val seenNormalized = HashSet<String>()
        // Prefer keeping confirmed (SURE) and most recently updated memories when deduplicating
        val prioritized = memories.sortedWith(
            compareByDescending<Memory> { it.confidence == Confidence.SURE }
                .thenByDescending { it.updatedAt },
        )
        for (mem in prioritized) {
            if (!MemorySecrets.isSafeForTraining(mem.text)) {
                memoryStore.delete(mem.id)
                pii++
                continue
            }
            val norm = mem.text.lowercase().replace(DEDUP_NORMALIZE_REGEX, " ").trim()
            if (norm.isEmpty() || !seenNormalized.add(norm)) {
                memoryStore.delete(mem.id)
                dups++
            }
        }
        return dups to pii
    }

    /**
     * Measures disk usage exclusively for Night Learning artifacts (`lora/`, `benchmarks/`,
     * `datasets/`, evolution caches) while excluding multi-GB read-only base GGUF weights under
     * `nosih/models/`. Prevents a 4.7 GB base LLM from permanently tripping the 256 MB learning cap.
     */
    fun computeLearningStorageMb(): Long {
        val nosihDir = File(appContext.filesDir, "nosih")
        if (!nosihDir.exists()) return 0L
        val baseModelsDir = File(nosihDir, "models").canonicalFile
        var totalBytes = 0L
        nosihDir.walkTopDown()
            .onEnter { dir -> dir.canonicalFile != baseModelsDir }
            .forEach { f ->
                if (f.isFile) totalBytes += f.length()
            }
        return totalBytes / (1024L * 1024L)
    }

    private fun detectNetworkState(): Pair<Boolean, Boolean> = runCatching {
        val cm = appContext.getSystemService(ConnectivityManager::class.java) ?: return@runCatching false to false
        val active = cm.activeNetwork ?: return@runCatching false to false
        val caps = cm.getNetworkCapabilities(active) ?: return@runCatching false to false
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        hasInternet to isWifi
    }.getOrDefault(false to false)

    private fun persistRun(
        startedAt: Long,
        finishedAt: Long,
        triggerMode: String,
        computeTier: String,
        memoriesMerged: Int,
        nodesUpserted: Int,
        edgesUpserted: Int,
        nodesDecayed: Int,
        loraSteps: Int,
        initialLoss: Float?,
        finalLoss: Float?,
        checkpointPath: String?,
        evalRecallScore: Float,
        maxTempC: Float?,
        status: String,
        summaryJson: String,
        adapterVersion: String?,
        holdoutImproved: Boolean?,
        loraRolledBack: Boolean,
        estimatedEnergyMah: Float,
        valLossBefore: Float?,
        valLossAfter: Float?,
        pausedByPolicy: Boolean,
        pauseReason: String? = null,
        computeDurationMs: Long = 0L,
        tasksContinued: Int = 0,
    ): EvolutionRunRecord {
        val values = ContentValues().apply {
            put("started_at", startedAt)
            put("finished_at", finishedAt)
            put("trigger_mode", triggerMode)
            put("compute_tier", computeTier)
            put("memories_merged", memoriesMerged)
            put("nodes_upserted", nodesUpserted)
            put("edges_upserted", edgesUpserted)
            put("nodes_decayed", nodesDecayed)
            put("lora_steps", loraSteps)
            if (initialLoss != null && initialLoss.isFinite()) put("initial_loss", initialLoss)
            if (finalLoss != null && finalLoss.isFinite()) put("final_loss", finalLoss)
            if (checkpointPath != null) put("checkpoint_path", checkpointPath)
            put("eval_recall_score", if (evalRecallScore.isFinite()) evalRecallScore else 0f)
            if (maxTempC != null && maxTempC.isFinite()) put("max_temp_c", maxTempC)
            put("status", status)
            put("summary_json", summaryJson)
        }
        val id = dbHelper.writable.insertOrThrow("evolution_runs", null, values)
        return EvolutionRunRecord(
            id = id,
            startedAt = startedAt,
            finishedAt = finishedAt,
            triggerMode = triggerMode,
            computeTier = computeTier,
            memoriesMerged = memoriesMerged,
            nodesUpserted = nodesUpserted,
            edgesUpserted = edgesUpserted,
            nodesDecayed = nodesDecayed,
            loraSteps = loraSteps,
            initialLoss = initialLoss,
            finalLoss = finalLoss,
            checkpointPath = checkpointPath,
            evalRecallScore = evalRecallScore,
            maxTempCelsius = maxTempC,
            status = status,
            summaryJson = summaryJson,
            adapterVersion = adapterVersion,
            holdoutImproved = holdoutImproved,
            loraRolledBack = loraRolledBack,
            estimatedEnergyMah = estimatedEnergyMah,
            valLossBefore = valLossBefore,
            valLossAfter = valLossAfter,
            pausedByPolicy = pausedByPolicy,
            pauseReason = pauseReason,
            computeDurationMs = computeDurationMs,
            tasksContinued = tasksContinued,
        )
    }

    fun recentRuns(limit: Int = 10): List<EvolutionRunRecord> {
        val safeLimit = limit.coerceIn(0, 500)
        if (safeLimit == 0) return emptyList()
        val out = mutableListOf<EvolutionRunRecord>()
        dbHelper.readable.rawQuery(
            "SELECT id, started_at, finished_at, trigger_mode, compute_tier, memories_merged, " +
                "nodes_upserted, edges_upserted, nodes_decayed, lora_steps, initial_loss, final_loss, " +
                "checkpoint_path, eval_recall_score, max_temp_c, status, summary_json " +
                "FROM evolution_runs ORDER BY started_at DESC, id DESC LIMIT ?",
            arrayOf(safeLimit.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val status = c.getString(15)
                val summaryJson = c.getString(16).orEmpty()
                val parsed = runCatching { JSONObject(summaryJson) }.getOrNull()
                val adapterVersion = parsed?.optString("adapterVersion")?.takeIf { it.isNotBlank() }
                val holdoutImproved = if (parsed != null && parsed.has("holdoutImproved") && !parsed.isNull("holdoutImproved")) {
                    parsed.optBoolean("holdoutImproved")
                } else {
                    null
                }
                val loraRolledBack = parsed?.optBoolean("loraRolledBack", status == "COMPLETED_LORA_ROLLED_BACK")
                    ?: (status == "COMPLETED_LORA_ROLLED_BACK")
                val estimatedEnergyMah = parsed?.optDouble("estimatedEnergyMah", 0.0)?.toFloat()
                    ?.takeIf { it.isFinite() } ?: 0f
                val valLossBefore = parsed?.takeIf { it.has("valLossBefore") && !it.isNull("valLossBefore") }
                    ?.optDouble("valLossBefore")?.toFloat()?.takeIf { it.isFinite() }
                val valLossAfter = parsed?.takeIf { it.has("valLossAfter") && !it.isNull("valLossAfter") }
                    ?.optDouble("valLossAfter")?.toFloat()?.takeIf { it.isFinite() }
                val pausedByPolicy = parsed?.optBoolean(
                    "pausedByPolicy",
                    status.startsWith("PAUSED_") || status.startsWith("DEFERRED_"),
                ) ?: (status.startsWith("PAUSED_") || status.startsWith("DEFERRED_"))
                val pauseReason = parsed?.optString("pauseReason")?.takeIf { it.isNotBlank() }
                    ?: if (pausedByPolicy) parsed?.optString("reason")?.takeIf { it.isNotBlank() } else null
                val computeDurationMs = parsed?.optLong("computeDurationMs", 0L)?.coerceAtLeast(0L) ?: 0L
                val tasksContinued = parsed?.optInt("tasksContinued", 0)?.coerceAtLeast(0) ?: 0

                out += EvolutionRunRecord(
                    id = c.getLong(0),
                    startedAt = c.getLong(1),
                    finishedAt = c.getLong(2),
                    triggerMode = c.getString(3),
                    computeTier = c.getString(4),
                    memoriesMerged = c.getInt(5),
                    nodesUpserted = c.getInt(6),
                    edgesUpserted = c.getInt(7),
                    nodesDecayed = c.getInt(8),
                    loraSteps = c.getInt(9),
                    initialLoss = if (c.isNull(10)) null else c.getFloat(10),
                    finalLoss = if (c.isNull(11)) null else c.getFloat(11),
                    checkpointPath = if (c.isNull(12)) null else c.getString(12),
                    evalRecallScore = c.getFloat(13),
                    maxTempCelsius = if (c.isNull(14)) null else c.getFloat(14),
                    status = status,
                    summaryJson = summaryJson,
                    adapterVersion = adapterVersion,
                    holdoutImproved = holdoutImproved,
                    loraRolledBack = loraRolledBack,
                    estimatedEnergyMah = estimatedEnergyMah,
                    valLossBefore = valLossBefore,
                    valLossAfter = valLossAfter,
                    pausedByPolicy = pausedByPolicy,
                    pauseReason = pauseReason,
                    computeDurationMs = computeDurationMs,
                    tasksContinued = tasksContinued,
                )
            }
        }
        return out
    }

    fun clearHistory() {
        lastDiff = null
        dbHelper.writable.execSQL("DELETE FROM evolution_runs")
    }

    companion object {
        private val DEDUP_NORMALIZE_REGEX = Regex("[^\\p{L}\\p{N}]+")
    }
}
