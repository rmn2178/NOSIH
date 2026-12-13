/**
 * On-device Night LoRA fine-tuning trainer powered by NosihFineTuner's native C++17 autograd engine with validation-loss rollback protection.
 */
package com.nosih.evolution

import android.content.Context
import android.util.Log
import com.nosih.compute.AdaptiveComputeOrchestrator
import com.nosih.compute.ComputeDecision
import com.nosih.mft.NosihFineTuner
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.Locale

/** Metadata for a versioned on-device NSL1 LoRA adapter snapshot stored in `filesDir/nosih/lora/`. */
data class AdapterVersionSnapshot(
    val versionTag: String,
    val versionNumber: Int,
    val filePath: String,
    val sizeBytes: Long,
    val sha256: String,
    val modifiedAtMs: Long,
    val isActive: Boolean,
)

/** Result of explicitly rolling back the active LoRA adapter to its previous verified snapshot. */
data class AdapterRollbackResult(
    val rolledBack: Boolean,
    val fromVersion: String,
    val toVersion: String,
    val checkpointPath: String?,
    val reason: String,
)

data class NightLoraResult(
    val executed: Boolean,
    val stepsCompleted: Int,
    val trainableTensorCount: Int,
    val initialLoss: Float?,
    val finalLoss: Float?,
    val valLossBefore: Float?,
    val valLossAfter: Float?,
    val promoted: Boolean,
    val rolledBack: Boolean,
    val maxTempCelsius: Float,
    val totalThrottleSleepMs: Long,
    val checkpointPath: String?,
    val statusNote: String,
    val adapterVersion: String? = null,
    val estimatedEnergyMah: Float = 0f,
    val stoppedByThermalOrEnergyBudget: Boolean = false,
    val computeDurationMs: Long = 0L,
    val selectedModelId: String = "bootstrap-tiny-gemma3",
    val safetyChecksPassed: Boolean = true,
    val pipelineStagesCompleted: Int = 7,
    val pauseReason: String? = null,
)

/**
 * NOSIH Night LoRA Trainer powered by NosihFineTuner's native C++17 autograd + PowerMonitor core.
 *
 * Closed-loop overnight fine-tuning with safety rollback:
 * 1. Opens `NosihFineTuner` on `filesDir/nosih/models/active` (Gemma 3 / Qwen 2.5 / bootstrap tiny-Gemma).
 * 2. Initializes LoRA adapters (`q_proj`, `k_proj`, `v_proj`, `o_proj`) and reloads the previous
 *    verified `nosih_lora_latest.nsl1` checkpoint if compatible for continual adaptation.
 * 3. Evaluates pre-training holdout validation loss (`evaluateLoss`).
 * 4. Runs bounded LoRA training steps with per-step `PowerMonitor` thermal/battery sleep pacing,
 *    user-configured thermal ceiling, and energy budget (mAh) protection.
 * 5. Evaluates post-training holdout validation loss: promotes candidate adapter atomically ONLY if
 *    validation loss is finite and does not regress; otherwise rolls back cleanly.
 */
class NightLoraTrainer(
    private val context: Context,
    private val orchestrator: AdaptiveComputeOrchestrator,
) {
    private val trainLock = Any()
    private val prefs by lazy {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val baseModelDir: File
        get() = File(context.filesDir, "nosih/models/active")

    private val loraOutputDir: File
        get() = File(context.filesDir, "nosih/lora").apply { mkdirs() }

    fun latestCheckpointFile(): File = File(loraOutputDir, "nosih_lora_latest.nsl1")
    private fun candidateCheckpointFile(prefix: String = "nosih_lora"): File =
        File(loraOutputDir, "${prefix}_candidate.nsl1")
    private fun backupCheckpointFile(): File = File(loraOutputDir, "nosih_lora_prev.nsl1")

    fun currentAdapterVersion(): String {
        val versionNum = runCatching { prefs.getInt(KEY_ADAPTER_VERSION, 0) }.getOrDefault(0)
        return if (versionNum > 0 && latestCheckpointFile().exists()) "v$versionNum" else "base"
    }

    private fun versionedSnapshotFile(versionNum: Int): File =
        File(loraOutputDir, "nosih_lora_v$versionNum.nsl1")

    /**
     * Lists versioned on-device LoRA adapter snapshots (newest first) for transparent
     * adapter versioning and rollback auditing (Feature 4 Stage 7).
     */
    fun listAdapterVersions(): List<AdapterVersionSnapshot> = synchronized(trainLock) {
        val activeVersionNum = runCatching { prefs.getInt(KEY_ADAPTER_VERSION, 0) }.getOrDefault(0)
        val regex = Regex("""^nosih_lora_v(\d+)\.nsl1$""")
        val files = loraOutputDir.listFiles().orEmpty()
        files.mapNotNull { file ->
            val match = regex.matchEntire(file.name) ?: return@mapNotNull null
            val ver = match.groupValues[1].toIntOrNull() ?: return@mapNotNull null
            if (!file.isFile || file.length() <= 0L) return@mapNotNull null
            AdapterVersionSnapshot(
                versionTag = "v$ver",
                versionNumber = ver,
                filePath = file.absolutePath,
                sizeBytes = file.length(),
                sha256 = sha256File(file),
                modifiedAtMs = file.lastModified(),
                isActive = ver == activeVersionNum && latestCheckpointFile().exists(),
            )
        }.sortedByDescending { it.versionNumber }
    }

    /**
     * Atomically rolls back the active LoRA adapter (`nosih_lora_latest.nsl1`) to the previous
     * verified backup snapshot and updates the persisted adapter version counter.
     */
    fun rollbackToPreviousAdapter(): AdapterRollbackResult = synchronized(trainLock) {
        val currentNum = runCatching { prefs.getInt(KEY_ADAPTER_VERSION, 0) }.getOrDefault(0)
        val fromTag = if (currentNum > 0 && latestCheckpointFile().exists()) "v$currentNum" else "base"
        val prevSnapshot = listAdapterVersions().firstOrNull { it.versionNumber < currentNum }
        val backupFile = when {
            prevSnapshot != null -> File(prevSnapshot.filePath)
            backupCheckpointFile().isFile && backupCheckpointFile().length() > 0L -> backupCheckpointFile()
            else -> null
        }

        if (backupFile == null || !backupFile.isFile || backupFile.length() <= 0L) {
            // Roll back cleanly to frozen base weights if no previous adapter exists
            if (latestCheckpointFile().exists()) {
                latestCheckpointFile().delete()
            }
            prefs.edit().putInt(KEY_ADAPTER_VERSION, 0).commit()
            return@synchronized AdapterRollbackResult(
                rolledBack = fromTag != "base",
                fromVersion = fromTag,
                toVersion = "base",
                checkpointPath = null,
                reason = if (fromTag != "base") {
                    "Reverted from $fromTag to frozen base model (no earlier adapter snapshot found)."
                } else {
                    "Already running frozen base weights."
                },
            )
        }

        val target = latestCheckpointFile()
        val staging = File(loraOutputDir, "nosih_lora_rollback_tmp.nsl1")
        return@synchronized try {
            backupFile.copyTo(staging, overwrite = true)
            if (!staging.renameTo(target)) {
                staging.copyTo(target, overwrite = true)
                staging.delete()
            }
            val restoredNum = prevSnapshot?.versionNumber ?: (currentNum - 1).coerceAtLeast(1)
            prefs.edit().putInt(KEY_ADAPTER_VERSION, restoredNum).commit()
            AdapterRollbackResult(
                rolledBack = true,
                fromVersion = fromTag,
                toVersion = "v$restoredNum",
                checkpointPath = target.absolutePath,
                reason = "Atomically restored verified adapter snapshot v$restoredNum from ${backupFile.name}.",
            )
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            if (t is Error) throw t
            staging.delete()
            AdapterRollbackResult(
                rolledBack = false,
                fromVersion = fromTag,
                toVersion = fromTag,
                checkpointPath = target.takeIf { it.exists() }?.absolutePath,
                reason = "Rollback failed safely without mutating active adapter: ${t.message}",
            )
        }
    }

    fun baseModelConfigFile(): File = File(ensureModelDirectory(), "config.json")

    fun hasPretrainedBaseWeights(): Boolean {
        val dir = ensureModelDirectory()
        return File(dir, "model.safetensors").exists() || File(dir, "pytorch_model.bin").exists()
    }

    fun runOvernightLora(
        samples: List<NightTrainingSample>,
        decision: ComputeDecision,
    ): NightLoraResult = runOvernightLora(
        samples = samples,
        decision = decision,
        maxTempThresholdC = AdaptiveComputeOrchestrator.HARD_THERMAL_CUTOFF_C,
        maxEnergyBudgetMah = Int.MAX_VALUE,
    )

    fun runOvernightLora(
        samples: List<NightTrainingSample>,
        decision: ComputeDecision,
        maxTempThresholdC: Float = AdaptiveComputeOrchestrator.HARD_THERMAL_CUTOFF_C,
        maxEnergyBudgetMah: Int = Int.MAX_VALUE,
    ): NightLoraResult = trainAdapterInternal(
        samples = samples,
        decision = decision,
        targetOutputFile = latestCheckpointFile(),
        loadExistingCheckpoint = true,
        loraSeed = 42L,
        maxTempThresholdC = maxTempThresholdC,
        maxEnergyBudgetMah = maxEnergyBudgetMah,
        bumpGlobalVersion = true,
        adapterTag = "nosih_lora",
    )

    /**
     * Trains an isolated LoRA adapter from the shared frozen base model (without loading
     * `nosih_lora_latest.nsl1` or mutating the active production adapter). Used by
     * [PersonalizedStyleComparisonEngine] for the two-device Persona A vs Persona B demo.
     */
    fun trainIsolatedAdapter(
        samples: List<NightTrainingSample>,
        decision: ComputeDecision,
        outputFile: File,
        seed: Long = 42L,
        maxTempThresholdC: Float = AdaptiveComputeOrchestrator.HARD_THERMAL_CUTOFF_C,
    ): NightLoraResult = trainAdapterInternal(
        samples = samples,
        decision = decision,
        targetOutputFile = outputFile,
        loadExistingCheckpoint = false,
        loraSeed = seed,
        maxTempThresholdC = maxTempThresholdC,
        maxEnergyBudgetMah = Int.MAX_VALUE,
        bumpGlobalVersion = false,
        adapterTag = outputFile.nameWithoutExtension.ifBlank { "isolated_lora" },
    )

    /**
     * Evaluates an exported `.nsl1` adapter file on [samples] using the shared frozen base model.
     * Returns finite cross-entropy loss, or null if the native library/checkpoint is unavailable.
     */
    fun evaluateAdapterOnSamples(
        adapterFile: File,
        samples: List<NightTrainingSample>,
        rank: Int = 4,
        seqLen: Int = 64,
    ): Float? = synchronized(trainLock) {
        if (!adapterFile.isFile || samples.isEmpty()) return@synchronized null
        val modelDir = ensureModelDirectory()
        val hasPretrained = hasPretrainedBaseWeights()
        val vocabSize = resolveVocabSize(modelDir, hasPretrained)
        val batches = NightDatasetBuilder.tokenizeBatch(
            samples = samples,
            sequenceLength = seqLen.coerceIn(16, 128),
            vocabSize = vocabSize,
        )
        if (batches.isEmpty()) return@synchronized null
        return@synchronized runCatching {
            NosihFineTuner.open(modelDir.absolutePath, hasPretrained).use { session ->
                session.loadTokenizer(modelDir.absolutePath)
                val safeRank = rank.coerceAtLeast(4)
                session.initLora(
                    NosihFineTuner.LoraConfig(
                        safeRank,
                        (safeRank * 2).toFloat(),
                        0.05f,
                        42L,
                        arrayOf("q_proj", "k_proj", "v_proj", "o_proj"),
                    ),
                )
                session.loadTrainableCheckpoint(adapterFile)
                var lossSum = 0.0
                var validCount = 0
                for (b in batches) {
                    val l = session.evaluateLoss(
                        b.inputIds,
                        b.attentionMask,
                        b.labels,
                        b.batchSize,
                        b.sequenceLength,
                        NightDatasetBuilder.IGNORE_INDEX,
                    )
                    if (l.isFinite()) {
                        lossSum += l.toDouble()
                        validCount++
                    }
                }
                if (validCount > 0) (lossSum / validCount).toFloat() else null
            }
        }.getOrNull()
    }

    private fun trainAdapterInternal(
        samples: List<NightTrainingSample>,
        decision: ComputeDecision,
        targetOutputFile: File,
        loadExistingCheckpoint: Boolean,
        loraSeed: Long,
        maxTempThresholdC: Float,
        maxEnergyBudgetMah: Int,
        bumpGlobalVersion: Boolean,
        adapterTag: String,
    ): NightLoraResult = synchronized(trainLock) {
        val currentVersion = if (bumpGlobalVersion) currentAdapterVersion() else adapterTag
        val socHardCutoff = AdaptiveComputeOrchestrator.effectiveHardCutoffCelsius(decision.telemetry)
        val effectiveTempCutoff = (if (maxTempThresholdC.isFinite()) maxTempThresholdC else socHardCutoff)
            .coerceIn(32.0f, socHardCutoff)

        if (!decision.tier.allowLoraTraining) {
            return@synchronized NightLoraResult(
                executed = false,
                stepsCompleted = 0,
                trainableTensorCount = 0,
                initialLoss = null,
                finalLoss = null,
                valLossBefore = null,
                valLossAfter = null,
                promoted = false,
                rolledBack = false,
                maxTempCelsius = decision.telemetry.batteryTempCelsius,
                totalThrottleSleepMs = 0L,
                checkpointPath = targetOutputFile.takeIf { it.exists() }?.absolutePath,
                statusNote = "Skipped LoRA (${decision.tier.displayName}): ${decision.reason}",
                adapterVersion = currentVersion,
                estimatedEnergyMah = 0f,
            )
        }

        if (samples.isEmpty()) {
            return@synchronized NightLoraResult(
                executed = false,
                stepsCompleted = 0,
                trainableTensorCount = 0,
                initialLoss = null,
                finalLoss = null,
                valLossBefore = null,
                valLossAfter = null,
                promoted = false,
                rolledBack = false,
                maxTempCelsius = decision.telemetry.batteryTempCelsius,
                totalThrottleSleepMs = 0L,
                checkpointPath = targetOutputFile.takeIf { it.exists() }?.absolutePath,
                statusNote = "Skipped LoRA: no eligible scrubbed personal memories yet",
                adapterVersion = currentVersion,
                estimatedEnergyMah = 0f,
            )
        }

        // Stage 2 defense-in-depth PII verification before tokenizing
        val cleanSamples = samples.filter {
            NightDatasetBuilder.isCleanForLoraTraining(it.completion)
        }
        val datasetPiiSafe = cleanSamples.size == samples.size && cleanSamples.isNotEmpty()
        if (cleanSamples.isEmpty()) {
            return@synchronized NightLoraResult(
                executed = false,
                stepsCompleted = 0,
                trainableTensorCount = 0,
                initialLoss = null,
                finalLoss = null,
                valLossBefore = null,
                valLossAfter = null,
                promoted = false,
                rolledBack = false,
                maxTempCelsius = decision.telemetry.batteryTempCelsius,
                totalThrottleSleepMs = 0L,
                checkpointPath = targetOutputFile.takeIf { it.exists() }?.absolutePath,
                statusNote = "Skipped LoRA: all candidate samples filtered by strict PII guard",
                adapterVersion = currentVersion,
                estimatedEnergyMah = 0f,
                safetyChecksPassed = false,
                pipelineStagesCompleted = 2,
                pauseReason = "PII guard filtered all candidate samples",
            )
        }

        // Stage 3: Select compatible specialized on-device base model
        val modelDir = ensureModelDirectory()
        val hasPretrainedWeights = File(modelDir, "model.safetensors").exists() ||
            File(modelDir, "pytorch_model.bin").exists()
        val modelSelection = NightDatasetBuilder.selectCompatibleBaseModel(
            availableRamMb = decision.telemetry.availableRamMb,
            hasPretrainedBaseWeights = hasPretrainedWeights,
        )
        val vocabSize = resolveVocabSize(modelDir, hasPretrainedWeights)
        val seqLen = decision.tier.maxSeqLen.coerceIn(16, 128)
        val allBatches = NightDatasetBuilder.tokenizeBatch(cleanSamples, sequenceLength = seqLen, vocabSize = vocabSize)
        if (allBatches.isEmpty()) {
            return@synchronized NightLoraResult(
                executed = false,
                stepsCompleted = 0,
                trainableTensorCount = 0,
                initialLoss = null,
                finalLoss = null,
                valLossBefore = null,
                valLossAfter = null,
                promoted = false,
                rolledBack = false,
                maxTempCelsius = decision.telemetry.batteryTempCelsius,
                totalThrottleSleepMs = 0L,
                checkpointPath = targetOutputFile.takeIf { it.exists() }?.absolutePath,
                statusNote = "Skipped LoRA: tokenized training batch was empty",
                adapterVersion = currentVersion,
                estimatedEnergyMah = 0f,
                selectedModelId = modelSelection.modelId,
                pipelineStagesCompleted = 3,
            )
        }

        // Holdout split: reserve last batch for validation when >= 2 batches exist
        val trainBatches = if (allBatches.size >= 2) allBatches.dropLast(1) else allBatches
        val valBatch = allBatches.last()
        val maxSteps = decision.tier.maxNightSteps.coerceAtMost(trainBatches.size * 3).coerceAtLeast(2)
        val effectiveRank = decision.tier.maxLoraRank.coerceAtLeast(4)

        var maxTemp = if (decision.telemetry.batteryTempCelsius.isFinite()) decision.telemetry.batteryTempCelsius else 0f
        var totalSleepMs = 0L
        var totalComputeMs = 0.0
        var initialLoss: Float? = null
        var finalLoss: Float? = null
        var valBefore: Float? = null
        var valAfter: Float? = null
        var stepsDone = 0
        var trainableCount = 0
        var promoted = false
        var rolledBack = false
        var divergedNonFinite = false
        var stoppedByBudget = false
        var stoppedByThermalCutoff = false
        var pauseReason: String? = null
        var stagesCompleted = 3
        var checkpointPath: String? = targetOutputFile.takeIf { it.exists() }?.absolutePath
        var resultingVersion = currentVersion

        return@synchronized try {
            NosihFineTuner.open(modelDir.absolutePath, hasPretrainedWeights).use { session ->
                // Stage 4: Load trainable LoRA adapter with frozen base weights
                session.loadTokenizer(modelDir.absolutePath)
                val loraCfg = NosihFineTuner.LoraConfig(
                    effectiveRank,
                    (effectiveRank * 2).toFloat(),
                    0.05f,
                    loraSeed,
                    modelSelection.targetModules.toTypedArray(),
                )
                session.initLora(loraCfg)

                // Continual learning: reload prior verified NSL1 LoRA weights if compatible
                if (loadExistingCheckpoint && targetOutputFile.exists()) {
                    runCatching { session.loadTrainableCheckpoint(targetOutputFile) }
                        .onFailure { Log.i(TAG, "Starting fresh LoRA rank=$effectiveRank (previous checkpoint shape differed)") }
                }

                session.createTrainer(NosihFineTuner.TrainerConfig(5e-4f, 0.0f, 1.0f, NightDatasetBuilder.IGNORE_INDEX))
                session.configurePowerMonitor(decision.powerPolicy)
                trainableCount = session.trainableTensorCount()
                stagesCompleted = 4

                // Pre-training holdout evaluation (counted in compute energy budget)
                val tEvalBefore = System.nanoTime()
                val rawValBefore = session.evaluateLoss(
                    valBatch.inputIds,
                    valBatch.attentionMask,
                    valBatch.labels,
                    valBatch.batchSize,
                    valBatch.sequenceLength,
                    NightDatasetBuilder.IGNORE_INDEX,
                )
                totalComputeMs += (System.nanoTime() - tEvalBefore) / 1_000_000.0
                valBefore = rawValBefore.takeIf { it.isFinite() }

                // Stage 5: Local CPU/GPU/accelerator fine-tuning with thermal & energy caps
                for (step in 0 until maxSteps) {
                    val liveTelemetry = orchestrator.sampleTelemetry()
                    if (liveTelemetry.batteryTempCelsius.isFinite() && liveTelemetry.batteryTempCelsius > maxTemp) {
                        maxTemp = liveTelemetry.batteryTempCelsius
                    }
                    if (!liveTelemetry.batteryTempCelsius.isFinite() ||
                        liveTelemetry.batteryTempCelsius >= effectiveTempCutoff
                    ) {
                        pauseReason = "Thermal cutoff reached at step $step (${String.format(Locale.US, "%.1f", liveTelemetry.batteryTempCelsius)}°C >= ${String.format(Locale.US, "%.1f", effectiveTempCutoff)}°C)"
                        Log.w(TAG, "$pauseReason; pausing LoRA without extra eval pass")
                        stoppedByBudget = true
                        stoppedByThermalCutoff = true
                        break
                    }
                    val spentMah = estimateEnergyMah(totalComputeMs, effectiveRank)
                    if (spentMah >= maxEnergyBudgetMah.toFloat()) {
                        pauseReason = "Energy budget reached at step $step (${String.format(Locale.US, "%.2f", spentMah)} mAh >= $maxEnergyBudgetMah mAh)"
                        Log.w(TAG, "$pauseReason; pausing LoRA")
                        stoppedByBudget = true
                        break
                    }

                    val batch = trainBatches[step % trainBatches.size]
                    val t0 = System.nanoTime()
                    val stepResult = session.trainStep(
                        batch.inputIds,
                        batch.attentionMask,
                        batch.labels,
                        batch.batchSize,
                        batch.sequenceLength,
                    )
                    val computeMs = (System.nanoTime() - t0) / 1_000_000.0
                    totalComputeMs += computeMs

                    if (!stepResult.loss.isFinite()) {
                        divergedNonFinite = true
                        pauseReason = "Non-finite LoRA loss (${stepResult.loss}) at step $step"
                        Log.w(TAG, "$pauseReason; aborting and rolling back")
                        break
                    }

                    if (initialLoss == null) initialLoss = stepResult.loss
                    finalLoss = stepResult.loss
                    stepsDone++

                    val sleepMs = session.suggestThrottleSleepMs(
                        step.toLong(),
                        computeMs,
                        liveTelemetry.batteryPercent,
                        liveTelemetry.batteryTempCelsius,
                    )
                    if (sleepMs > 0) {
                        val cappedSleep = sleepMs.toLong().coerceAtMost(2_000L)
                        totalSleepMs += cappedSleep
                        try {
                            Thread.sleep(cappedSleep)
                        } catch (_: InterruptedException) {
                            Thread.currentThread().interrupt()
                            stoppedByBudget = true
                            pauseReason = "Interrupted during thermal throttle pacing"
                            break
                        }
                    }
                }
                if (stepsDone > 0) stagesCompleted = 5

                // Stage 6 & Stage 7: Evaluate held-out loss + safety/regression checks -> deploy or rollback
                if (divergedNonFinite) {
                    rolledBack = true
                    stagesCompleted = 6
                } else if (stoppedByThermalCutoff) {
                    // Safety first: never run extra forward pass or promote partial weights after thermal abort
                    stagesCompleted = 5
                } else if (stepsDone > 0) {
                    val tEvalAfter = System.nanoTime()
                    val rawValAfter = session.evaluateLoss(
                        valBatch.inputIds,
                        valBatch.attentionMask,
                        valBatch.labels,
                        valBatch.batchSize,
                        valBatch.sequenceLength,
                        NightDatasetBuilder.IGNORE_INDEX,
                    )
                    totalComputeMs += (System.nanoTime() - tEvalAfter) / 1_000_000.0
                    valAfter = rawValAfter.takeIf { it.isFinite() }
                    stagesCompleted = 6

                    val afterLoss = valAfter
                    val beforeLoss = valBefore
                    val invalidAfter = afterLoss == null || !afterLoss.isFinite()
                    val safetyPassed = datasetPiiSafe && trainableCount > 0 && !invalidAfter
                    val regressed = !safetyPassed ||
                        (beforeLoss != null && beforeLoss.isFinite() && afterLoss != null && afterLoss > beforeLoss * MAX_PROMOTION_REGRESSION_RATIO)

                    val cand = candidateCheckpointFile(adapterTag)
                    if (!regressed) {
                        targetOutputFile.parentFile?.mkdirs()
                        val saved = session.exportTrainableCheckpoint(cand)
                        if (saved > 0 && cand.exists() && cand.length() > 0L) {
                            val nextVer = if (bumpGlobalVersion) prefs.getInt(KEY_ADAPTER_VERSION, 0) + 1 else null
                            promoteAtomically(
                                candidate = cand,
                                target = targetOutputFile,
                                keepBackup = bumpGlobalVersion,
                                versionNumber = nextVer,
                            )
                            checkpointPath = targetOutputFile.absolutePath
                            promoted = true
                            stagesCompleted = 7
                            if (nextVer != null) {
                                prefs.edit().putInt(KEY_ADAPTER_VERSION, nextVer).commit()
                                resultingVersion = "v$nextVer"
                            }
                        } else {
                            cand.delete()
                        }
                    } else {
                        cand.delete()
                        rolledBack = true
                        stagesCompleted = 7
                        Log.w(TAG, "LoRA candidate rolled back: valLoss $valBefore -> $valAfter (safetyPassed=$safetyPassed)")
                    }
                }
            }

            val energyMah = estimateEnergyMah(totalComputeMs, effectiveRank)
            val promoNote = when {
                promoted -> "promoted NSL1 checkpoint ($resultingVersion)"
                rolledBack -> "rolled back (validation regression / safety guard)"
                stoppedByBudget -> pauseReason ?: "paused by thermal/energy budget guard"
                else -> "no checkpoint change"
            }
            NightLoraResult(
                executed = true,
                stepsCompleted = stepsDone,
                trainableTensorCount = trainableCount,
                initialLoss = initialLoss,
                finalLoss = finalLoss,
                valLossBefore = valBefore,
                valLossAfter = valAfter,
                promoted = promoted,
                rolledBack = rolledBack,
                maxTempCelsius = maxTemp,
                totalThrottleSleepMs = totalSleepMs,
                checkpointPath = checkpointPath,
                statusNote = "$stepsDone steps (${modelSelection.modelId}, r=$effectiveRank) — $promoNote",
                adapterVersion = resultingVersion,
                estimatedEnergyMah = energyMah,
                stoppedByThermalOrEnergyBudget = stoppedByBudget,
                computeDurationMs = totalComputeMs.toLong().coerceAtLeast(0L),
                selectedModelId = modelSelection.modelId,
                safetyChecksPassed = datasetPiiSafe && !divergedNonFinite,
                pipelineStagesCompleted = stagesCompleted,
                pauseReason = pauseReason,
            )
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            if (t is Error) throw t
            Log.w(TAG, "Native NosihFineTuner unavailable or failed: ${t.message}", t)
            NightLoraResult(
                executed = false,
                stepsCompleted = stepsDone,
                trainableTensorCount = trainableCount,
                initialLoss = initialLoss,
                finalLoss = finalLoss,
                valLossBefore = valBefore,
                valLossAfter = valAfter,
                promoted = false,
                rolledBack = false,
                maxTempCelsius = maxTemp,
                totalThrottleSleepMs = totalSleepMs,
                checkpointPath = checkpointPath,
                statusNote = "Native LoRA skipped (${t.javaClass.simpleName}: ${t.message})",
                adapterVersion = resultingVersion,
                estimatedEnergyMah = estimateEnergyMah(totalComputeMs, effectiveRank),
                stoppedByThermalOrEnergyBudget = stoppedByBudget,
                computeDurationMs = totalComputeMs.toLong().coerceAtLeast(0L),
                selectedModelId = modelSelection.modelId,
                safetyChecksPassed = datasetPiiSafe,
                pipelineStagesCompleted = stagesCompleted,
                pauseReason = pauseReason ?: t.message,
            )
        }
    }

    /** Runs NosihFineTuner's built-in native C++ smoke test to verify JNI & autograd health on device. */
    fun runNativeSelfTest(): Result<NosihFineTuner.SelfTestResult> = runCatching {
        val dir = File(context.cacheDir, "nosih_mft_selftest").apply { mkdirs() }
        NosihFineTuner.selfTest(dir)
    }

    private fun promoteAtomically(
        candidate: File,
        target: File,
        keepBackup: Boolean,
        versionNumber: Int? = null,
    ) {
        val backup = backupCheckpointFile()
        val hadTarget = target.isFile && target.length() > 0L
        if (keepBackup && hadTarget) {
            runCatching { target.copyTo(backup, overwrite = true) }
        }
        try {
            val moved = candidate.renameTo(target)
            if (!moved) {
                candidate.copyTo(target, overwrite = true)
                candidate.delete()
            }
            if (keepBackup && versionNumber != null && target.isFile && target.length() > 0L) {
                runCatching {
                    target.copyTo(versionedSnapshotFile(versionNumber), overwrite = true)
                    pruneOldVersionSnapshots(maxKeep = MAX_RETAINED_ADAPTER_VERSIONS)
                }
            }
        } catch (t: Throwable) {
            // Restore previous verified adapter if promotion failed mid-copy
            if (keepBackup && hadTarget && backup.isFile && backup.length() > 0L) {
                runCatching { backup.copyTo(target, overwrite = true) }
            }
            candidate.delete()
            throw t
        }
    }

    private fun pruneOldVersionSnapshots(maxKeep: Int) {
        val snapshots = listAdapterVersions()
        if (snapshots.size <= maxKeep) return
        for (stale in snapshots.drop(maxKeep)) {
            runCatching { File(stale.filePath).delete() }
        }
    }

    private fun resolveVocabSize(modelDir: File, hasPretrainedWeights: Boolean): Int {
        val fallback = if (hasPretrainedWeights) 32000 else 256
        val configFile = File(modelDir, "config.json")
        if (!configFile.isFile) return fallback
        return runCatching {
            val json = JSONObject(configFile.readText())
            val parsed = json.optInt("vocab_size", fallback)
            if (parsed >= 32) parsed else fallback
        }.getOrDefault(fallback)
    }

    private fun ensureModelDirectory(): File {
        val dir = baseModelDir.apply { mkdirs() }
        val configFile = File(dir, "config.json")
        if (!configFile.exists()) {
            configFile.writeText(DEFAULT_BOOTSTRAP_CONFIG_JSON)
        }
        return dir
    }

    companion object {
        private const val TAG = "NosihNightLora"
        private const val PREFS_NAME = "nosih_lora_meta"
        private const val KEY_ADAPTER_VERSION = "adapter_version_counter"
        private const val MAX_PROMOTION_REGRESSION_RATIO = 1.01f
        private const val MAX_RETAINED_ADAPTER_VERSIONS = 5

        val DEFAULT_BOOTSTRAP_CONFIG_JSON: String = """
            {
              "model_type": "gemma3_text",
              "vocab_size": 256,
              "hidden_size": 64,
              "intermediate_size": 128,
              "num_hidden_layers": 2,
              "num_attention_heads": 4,
              "num_key_value_heads": 2,
              "head_dim": 16,
              "max_position_embeddings": 256,
              "rms_norm_eps": 1e-6,
              "rope_theta": 10000.0,
              "rope_local_base_freq": 10000.0,
              "sliding_window": 128,
              "sliding_window_pattern": 2,
              "tie_word_embeddings": true
            }
        """.trimIndent()

        /** Estimates mobile battery draw in mAh (~3.85V rail) from active compute time and LoRA rank. */
        fun estimateEnergyMah(computeMs: Double, loraRank: Int): Float {
            if (!computeMs.isFinite() || computeMs <= 0.0) return 0f
            // Flagship SoC under bounded LoRA load draws ~2.5W (r=4) to ~4.2W (r=8) -> ~650-1090 mA
            val estimatedCurrentMa = if (loraRank >= 8) 1050.0 else 650.0
            val hours = computeMs / 3_600_000.0
            return (estimatedCurrentMa * hours).toFloat().coerceAtLeast(0f)
        }

        fun sha256File(file: File): String {
            if (!file.isFile) return ""
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(8192)
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    digest.update(buf, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(Locale.US, it) }
        }
    }
}
