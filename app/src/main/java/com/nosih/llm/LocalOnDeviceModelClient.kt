/**
 * Zero-cloud on-device LLM client enforcing loopback-only inference, 16k context budget pruning, hybrid memory RAG enrichment, and native LoRA dispatch.
 */
package com.nosih.llm

import android.content.Context
import android.util.Log
import com.nosih.compute.AdaptiveComputeOrchestrator
import com.nosih.compute.ComputeDecision
import com.nosih.compute.ComputeTier
import com.nosih.compute.DeviceTelemetry
import com.nosih.compute.HardwareCapabilities
import com.nosih.context.ContextIntelligenceEngine
import com.nosih.kg.HybridMemoryRetriever
import com.nosih.kg.HybridRetrievalResult
import com.nosih.mft.NosihFineTuner
import com.nosih.model.InputItem
import com.nosih.model.ModelClient
import com.nosih.model.ModelTurn
import com.nosih.model.ToolSpec
import com.nosih.model.Usage
import com.nosih.voice.VoiceAccessibilityBridge
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.net.URI
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException

data class LocalLlmConfig(
    /** Loopback-only optional GGUF/llama.cpp server endpoint (used only if user runs a local server). */
    val loopbackEndpoint: String = "http://127.0.0.1:8080/v1/chat/completions",
    /** Flagship LFM2.5-8B-A1B Q4_K_M MoE GGUF (8.3B total / 1.5B active, 4.7 GB, ~28–32 tok/s, 16k ctx sweet spot). */
    val modelName: String = NosihModelEcosystem.FLAGSHIP_LLM.artifactFileName,
    val activeLoraCheckpointPath: String? = null,
    val temperature: Double = 0.35,
    val maxTokens: Int = 256,
    val contextWindowSweetSpot: Int = NosihModelEcosystem.FLAGSHIP_LLM.optimalContextTokens,
    val hardContextCeiling: Int = NosihModelEcosystem.FLAGSHIP_LLM.maxContextTokens,
    val totalParamsBillions: Double = NosihModelEcosystem.FLAGSHIP_LLM.totalParamsBillions,
    val activeParamsBillions: Double = NosihModelEcosystem.FLAGSHIP_LLM.activeParamsBillions,
    val quantization: String = NosihModelEcosystem.FLAGSHIP_LLM.quantization,
    val footprintGb: Double = NosihModelEcosystem.FLAGSHIP_LLM.ramFootprintGb,
    val targetDecodeTokPerSec: Double = NosihModelEcosystem.FLAGSHIP_LLM.targetDecodeTokPerSecMid,
    val aggressiveCompressionBeyondSweetSpot: Boolean = true,
) {
    val isMoeArchitecture: Boolean
        get() = totalParamsBillions > activeParamsBillions * 1.1

    val moeActiveParamsLabel: String
        get() = if (isMoeArchitecture) {
            "${String.format(Locale.US, "%.1fB", activeParamsBillions)} / ${String.format(Locale.US, "%.1fB", totalParamsBillions)} MoE"
        } else {
            "${String.format(Locale.US, "%.1fB", activeParamsBillions)} Dense"
        }

    val profileDisplayName: String
        get() = NosihModelEcosystem.profileById(modelName)?.displayName ?: modelName

    /** Hard privacy guard: guarantees no personal query ever leaves the handset in Local-Only mode. */
    fun isStrictlyLoopback(): Boolean = isStrictlyLoopback(loopbackEndpoint)

    companion object {
        private val LOOPBACK_HOSTS = setOf("127.0.0.1", "localhost", "[::1]", "::1")

        /**
         * Static loopback guard usable by self-checks, benchmarks, and unit tests.
         * Uses strict URI host verification to block spoofing URLs such as
         * `http://localhost.evil.com` or `http://localhost@evil.com`.
         */
        fun isStrictlyLoopback(endpoint: String): Boolean {
            val trimmed = endpoint.trim()
            if (trimmed.isEmpty()) return false
            val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
            val scheme = uri.scheme?.lowercase(Locale.US) ?: return false
            if (scheme != "http") return false
            if (uri.userInfo != null) return false
            val host = uri.host?.lowercase(Locale.US) ?: return false
            return host in LOOPBACK_HOSTS
        }

        fun forProfile(
            profile: LlmModelProfile,
            loopbackEndpoint: String = "http://127.0.0.1:8080/v1/chat/completions",
            activeLoraCheckpointPath: String? = null,
        ): LocalLlmConfig = LocalLlmConfig(
            loopbackEndpoint = loopbackEndpoint,
            modelName = profile.artifactFileName,
            activeLoraCheckpointPath = activeLoraCheckpointPath,
            contextWindowSweetSpot = profile.optimalContextTokens,
            hardContextCeiling = profile.maxContextTokens,
            totalParamsBillions = profile.totalParamsBillions,
            activeParamsBillions = profile.activeParamsBillions,
            quantization = profile.quantization,
            footprintGb = profile.ramFootprintGb,
            targetDecodeTokPerSec = profile.targetDecodeTokPerSecMid,
            aggressiveCompressionBeyondSweetSpot = profile.aggressiveCompressionBeyondOptimal,
        )
    }
}

enum class RamHeadroomStatus(val label: String) {
    OPTIMAL("Optimal (>= 8GB Tier & >= 6GB Free)"),
    TIGHT_PRESSURE("Tight Headroom (8GB+ Tier — 16k Compression Active)"),
    FALLBACK_RECOMMENDED("Below 8GB/6GB Threshold — Gemma/Qwen Fallback Recommended"),
}

/**
 * Structured MoE-aware latency, memory, and 16k context window budget evaluation
 * produced by [ContextBudgetAdvisor].
 */
data class ContextBudgetAssessment(
    val modelProfileName: String,
    val moeActiveParamsLabel: String,
    val estimatedPromptTokens: Int,
    val finalPromptTokens: Int,
    val tokensSaved: Int,
    val contextWindowLimit: Int,
    val hardCeilingTokens: Int,
    val compressionTriggered: Boolean,
    val estimatedTtftMs: Double,
    val estimatedDecodeTokPerSec: Double,
    val projectedToolCall15TokMs: Double,
    val projectedReasoning100TokMs: Double,
    val ramFootprintGb: Double,
    val ramHeadroomStatus: RamHeadroomStatus,
    val ramHeadroomOk: Boolean,
    val recommendedModelProfileId: String,
    val advisoryNote: String,
)

data class PrunedPromptResult(
    val systemPrompt: String,
    val input: List<InputItem>,
    val assessment: ContextBudgetAssessment,
)

/**
 * MoE-aware Context Budget Advisor & 16k Compression Gate for **LFM2.5-8B-A1B Q4_K_M**.
 *
 * Tracks TTFT estimate, decode throughput (tok/s), active MoE parameter count (`1.5B / 8.3B MoE`),
 * and RAM headroom (>= 8 GB total RAM tier or >= 6.0 GB free for the 4.7 GB Q4_K_M footprint).
 * Automatically prunes older tool outputs, folds earlier turns, and trims lower-priority RAG blocks
 * whenever prompt tokens exceed the 16k (`16,384`) optimal sweet spot so mobile decode speed does
 * not degrade across the 16k -> 32k KV-cache bandwidth cliff.
 */
class ContextBudgetAdvisor(
    private val orchestrator: AdaptiveComputeOrchestrator? = null,
) {
    /** Fast deterministic token estimator calibrated for English + CJK/Indic mixed prompts. */
    fun estimateTokens(text: String): Int {
        if (text.isBlank()) return 0
        var asciiChars = 0
        var nonAsciiChars = 0
        for (ch in text) {
            if (ch.code < 128) asciiChars++ else nonAsciiChars++
        }
        // ~4 ASCII chars/token, ~1.5 CJK/Indic chars/token
        val est = (asciiChars / 4.0) + (nonAsciiChars / 1.5)
        return est.toInt().coerceAtLeast(1)
    }

    fun estimateInputTokens(
        systemPrompt: String,
        input: List<InputItem>,
        tools: List<ToolSpec>,
    ): Int {
        var total = estimateTokens(systemPrompt) + 8
        for (item in input) {
            total += 6 + when (item) {
                is InputItem.UserText -> estimateTokens(item.text) + item.images.size * 256
                is InputItem.UserImage -> 256
                is InputItem.AssistantText -> estimateTokens(item.text)
                is InputItem.DeveloperText -> estimateTokens(item.text)
                is InputItem.FunctionCall -> estimateTokens(item.name) + estimateTokens(item.argumentsJson) + 8
                is InputItem.FunctionOutput -> estimateTokens(item.output) + 8
                is InputItem.Reasoning -> estimateTokens(item.raw.toString())
            }
        }
        for (tool in tools) {
            total += 12 + estimateTokens(tool.name) + estimateTokens(tool.description) +
                estimateTokens(tool.parameters.toString())
        }
        return total
    }

    /**
     * Estimates mobile Time-To-First-Token (ms) for prefilling [promptTokens] on LFM2.5-8B-A1B Q4_K_M.
     * Prefill runs ~7.5x faster than autoregressive decode on MoE (1.5B active) up to 16k, then incurs
     * quadratic attention/KV penalty beyond 16k tokens.
     */
    fun estimateTtftMs(
        promptTokens: Int,
        decodeTokPerSec: Double,
        optimalContextTokens: Int = AdaptiveComputeOrchestrator.OPTIMAL_CONTEXT_WINDOW_TOKENS,
    ): Double {
        val safeDecode = decodeTokPerSec.coerceAtLeast(8.0)
        val prefillTokPerSec = (safeDecode * 7.5).coerceIn(110.0, 260.0)
        val safeOpt = optimalContextTokens.coerceAtLeast(1_024)
        val linearMs = (promptTokens.toDouble() / prefillTokPerSec) * 1000.0
        val quadraticPenaltyMs = if (promptTokens > safeOpt) {
            val excessRatio = (promptTokens - safeOpt).toDouble() / safeOpt.toDouble()
            linearMs * (0.45 * excessRatio)
        } else {
            0.0
        }
        return 42.0 + linearMs + quadraticPenaltyMs
    }

    /**
     * Audits whether device RAM safely accommodates the 4.7 GB Q4_K_M flagship weights
     * (requires >= 8 GB RAM tier or >= 6.0 GB free RAM headroom).
     */
    fun evaluateRamHeadroom(
        cfg: LocalLlmConfig,
        telemetry: DeviceTelemetry?,
    ): Triple<RamHeadroomStatus, Boolean, LlmModelProfile> {
        val flagship = NosihModelEcosystem.FLAGSHIP_LLM
        if (telemetry == null || (telemetry.totalRamMb <= 0L && telemetry.availableRamMb <= 0L)) {
            return Triple(RamHeadroomStatus.OPTIMAL, true, flagship)
        }
        val minTotalMb = AdaptiveComputeOrchestrator.FLAGSHIP_MIN_TOTAL_RAM_MB
        val minFreeMb = AdaptiveComputeOrchestrator.FLAGSHIP_MIN_FREE_RAM_MB
        val needsFlagshipCheck = cfg.footprintGb >= 3.5

        return when {
            !needsFlagshipCheck -> {
                val activeProfile = NosihModelEcosystem.profileById(cfg.modelName) ?: NosihModelEcosystem.GEMMA_3_1B_Q4
                Triple(RamHeadroomStatus.OPTIMAL, true, activeProfile)
            }
            telemetry.totalRamMb >= minTotalMb && telemetry.availableRamMb >= minFreeMb ->
                Triple(RamHeadroomStatus.OPTIMAL, true, flagship)
            telemetry.totalRamMb >= minTotalMb || telemetry.availableRamMb >= minFreeMb ->
                Triple(RamHeadroomStatus.TIGHT_PRESSURE, true, flagship)
            else -> {
                val fallback = NosihModelEcosystem.selectBestLlmProfile(
                    totalRamMb = telemetry.totalRamMb,
                    availableRamMb = telemetry.availableRamMb,
                )
                Triple(RamHeadroomStatus.FALLBACK_RECOMMENDED, false, fallback)
            }
        }
    }

    /**
     * Evaluates prompt budget against the 16k MoE sweet spot and applies multi-pass aggressive
     * context compression whenever prompt tokens exceed the safe limit.
     */
    fun adviseAndCompress(
        cfg: LocalLlmConfig,
        instructions: String,
        retrievedBlock: String,
        liveContextBlock: String,
        input: List<InputItem>,
        tools: List<ToolSpec>,
        loraLabel: String? = null,
        telemetryOverride: DeviceTelemetry? = null,
        decisionOverride: ComputeDecision? = null,
    ): PrunedPromptResult {
        val telemetry = telemetryOverride ?: runCatching { orchestrator?.sampleTelemetry() }.getOrNull()
        val caps = orchestrator?.capabilities ?: HardwareCapabilities(
            hasQualcommQnnNpu = false,
            hasNnapi = true,
            hasVulkanGpu = true,
            hasOpenClGpu = false,
            hasArmDotProd = true,
            hasArmFp16 = true,
            cpuCores = 8,
        )
        val decision = decisionOverride ?: telemetry?.let {
            AdaptiveComputeOrchestrator.decide(it, caps = caps)
        }
        val tier = decision?.tier ?: ComputeTier.ECO_CONSOLIDATION

        val (ramStatus, ramOk, recommendedProfile) = evaluateRamHeadroom(cfg, telemetry)
        val orchestratorLimit = decision?.contextWindowLimit ?: cfg.contextWindowSweetSpot
        val effectiveContextLimit = minOf(
            cfg.contextWindowSweetSpot.coerceAtLeast(512),
            orchestratorLimit.coerceAtLeast(512),
        )
        val outputReserve = cfg.maxTokens.coerceIn(64, 1_024)
        val targetPromptTokens = (effectiveContextLimit - outputReserve).coerceAtLeast(256)

        val rawSystemPrompt = assembleSystemPrompt(instructions, loraLabel, liveContextBlock, retrievedBlock)
        val rawTokens = estimateInputTokens(rawSystemPrompt, input, tools)

        var workingInput = input
        var workingRetrieved = retrievedBlock
        var workingLiveContext = liveContextBlock
        var workingInstructions = instructions
        var workingSystem = rawSystemPrompt
        var compressionTriggered = false

        if (cfg.aggressiveCompressionBeyondSweetSpot && rawTokens > targetPromptTokens) {
            compressionTriggered = true

            // Pass 1: Compress verbose older tool outputs (keep the 2 most recent items intact)
            if (estimateInputTokens(workingSystem, workingInput, tools) > targetPromptTokens) {
                val cutoff = (workingInput.size - 2).coerceAtLeast(0)
                workingInput = workingInput.mapIndexed { idx, item ->
                    if (idx < cutoff && item is InputItem.FunctionOutput && item.output.length > 480) {
                        val omitted = item.output.length - 360
                        InputItem.FunctionOutput(
                            callId = item.callId,
                            output = item.output.take(240) + "\n[...compressed $omitted chars...]\n" + item.output.takeLast(120),
                        )
                    } else {
                        item
                    }
                }
            }

            // Pass 2: Fold older conversation history turns into a compact rolling digest (keep last 4 verbatim)
            if (estimateInputTokens(workingSystem, workingInput, tools) > targetPromptTokens && workingInput.size > 4) {
                val older = workingInput.dropLast(4)
                val recent = workingInput.takeLast(4)
                val digest = buildString {
                    appendLine("[NOSIH MoE 16k Compressed Turn Digest (${older.size} earlier items)]")
                    for (item in older.takeLast(12)) {
                        val snippet = when (item) {
                            is InputItem.UserText -> "U: ${item.text.replace('\n', ' ').take(120)}"
                            is InputItem.UserImage -> "U: [Image ${item.mime}]"
                            is InputItem.AssistantText -> "A: ${item.text.replace('\n', ' ').take(120)}"
                            is InputItem.FunctionCall -> "ToolCall(${item.name}): ${item.argumentsJson.take(80)}"
                            is InputItem.FunctionOutput -> "ToolOut(${item.callId}): ${item.output.replace('\n', ' ').take(90)}"
                            is InputItem.DeveloperText -> "Ctx: ${item.text.replace('\n', ' ').take(100)}"
                            is InputItem.Reasoning -> continue
                        }
                        appendLine("- $snippet")
                    }
                }.trim()
                workingInput = listOf(InputItem.DeveloperText(digest)) + recent
            }

            // Pass 3: Prune lower-ranked retrieved RAG lines while keeping highest-ranked PKG facts
            if (estimateInputTokens(workingSystem, workingInput, tools) > targetPromptTokens && workingRetrieved.isNotBlank()) {
                val lines = workingRetrieved.lines()
                val keepCount = (lines.size / 2).coerceAtLeast(3)
                workingRetrieved = (lines.take(keepCount) + "[...NOSIH pruned ${lines.size - keepCount} lower-ranked RAG lines for 16k decode speed...]").joinToString("\n")
                workingSystem = assembleSystemPrompt(workingInstructions, loraLabel, workingLiveContext, workingRetrieved)
            }

            // Pass 4: Hard char-budget clamp on oversized remaining text so final tokens <= targetPromptTokens
            var currentTokens = estimateInputTokens(workingSystem, workingInput, tools)
            if (currentTokens > targetPromptTokens) {
                val nonSystemTokens = estimateInputTokens("", workingInput, tools)
                val systemBudgetTokens = (targetPromptTokens - nonSystemTokens.coerceAtMost(targetPromptTokens / 2))
                    .coerceAtLeast(128)
                val maxSystemChars = systemBudgetTokens * 3
                if (workingSystem.length > maxSystemChars) {
                    workingSystem = trimMiddlePreservingEnds(
                        text = workingSystem,
                        maxChars = maxSystemChars,
                        marker = "\n[...NOSIH 16k MoE Context Gate trimmed system/RAG context...]\n",
                    )
                }
                currentTokens = estimateInputTokens(workingSystem, workingInput, tools)
                if (currentTokens > targetPromptTokens && workingInput.isNotEmpty()) {
                    val remainingTokens = (targetPromptTokens - estimateInputTokens(workingSystem, emptyList(), tools))
                        .coerceAtLeast(96)
                    val perItemChars = ((remainingTokens * 3) / workingInput.size.coerceAtLeast(1)).coerceAtLeast(160)
                    workingInput = workingInput.map { item ->
                        when (item) {
                            is InputItem.UserText -> if (item.text.length > perItemChars) {
                                item.copy(
                                    text = trimMiddlePreservingEnds(
                                        item.text,
                                        perItemChars,
                                        "\n[...NOSIH 16k MoE Context Gate trimmed user prompt...]\n",
                                    ),
                                )
                            } else {
                                item
                            }
                            is InputItem.AssistantText -> if (item.text.length > perItemChars) {
                                InputItem.AssistantText(
                                    trimMiddlePreservingEnds(
                                        item.text,
                                        perItemChars,
                                        " [...trimmed...] ",
                                    ),
                                )
                            } else {
                                item
                            }
                            is InputItem.DeveloperText -> if (item.text.length > perItemChars) {
                                InputItem.DeveloperText(
                                    trimMiddlePreservingEnds(
                                        item.text,
                                        perItemChars,
                                        " [...trimmed...] ",
                                    ),
                                )
                            } else {
                                item
                            }
                            is InputItem.FunctionOutput -> if (item.output.length > perItemChars) {
                                item.copy(
                                    output = trimMiddlePreservingEnds(
                                        item.output,
                                        perItemChars,
                                        " [...trimmed...] ",
                                    ),
                                )
                            } else {
                                item
                            }
                            else -> item
                        }
                    }
                }
            }
        }

        val finalTokens = estimateInputTokens(workingSystem, workingInput, tools)
        val tokensSaved = (rawTokens - finalTokens).coerceAtLeast(0)

        val effectiveDecodeTps = if (telemetry != null) {
            val est = AdaptiveComputeOrchestrator.estimateDecodeTokPerSec(
                telemetry = telemetry,
                caps = caps,
                tier = tier,
                promptTokens = finalTokens,
                profile = NosihModelEcosystem.profileById(cfg.modelName) ?: NosihModelEcosystem.FLAGSHIP_LLM,
            )
            if (est > 0.0) est else cfg.targetDecodeTokPerSec
        } else {
            cfg.targetDecodeTokPerSec
        }

        val estTtft = estimateTtftMs(finalTokens, effectiveDecodeTps, cfg.contextWindowSweetSpot)
        val toolCall15Ms = estTtft + (15.0 / effectiveDecodeTps.coerceAtLeast(1.0)) * 1000.0
        val reasoning100Ms = estTtft + (100.0 / effectiveDecodeTps.coerceAtLeast(1.0)) * 1000.0

        val advisoryNote = buildString {
            append(cfg.profileDisplayName)
            append(" (").append(cfg.moeActiveParamsLabel).append(')')
            append(" | ctx=").append(finalTokens).append('/').append(effectiveContextLimit)
            if (compressionTriggered) {
                append(" [compressed -").append(tokensSaved).append(" tok to preserve 16k decode speed]")
            }
            if (!ramOk) {
                append(" | RAM fallback->").append(recommendedProfile.displayName)
            }
        }

        val assessment = ContextBudgetAssessment(
            modelProfileName = cfg.profileDisplayName,
            moeActiveParamsLabel = cfg.moeActiveParamsLabel,
            estimatedPromptTokens = rawTokens,
            finalPromptTokens = finalTokens,
            tokensSaved = tokensSaved,
            contextWindowLimit = effectiveContextLimit,
            hardCeilingTokens = cfg.hardContextCeiling,
            compressionTriggered = compressionTriggered,
            estimatedTtftMs = estTtft,
            estimatedDecodeTokPerSec = effectiveDecodeTps,
            projectedToolCall15TokMs = toolCall15Ms,
            projectedReasoning100TokMs = reasoning100Ms,
            ramFootprintGb = cfg.footprintGb,
            ramHeadroomStatus = ramStatus,
            ramHeadroomOk = ramOk,
            recommendedModelProfileId = recommendedProfile.id,
            advisoryNote = advisoryNote,
        )

        orchestrator?.recordContextBudget(
            modelProfileName = assessment.modelProfileName,
            moeActiveParamsLabel = assessment.moeActiveParamsLabel,
            promptTokens = assessment.finalPromptTokens,
            contextWindowLimit = assessment.contextWindowLimit,
            estimatedDecodeTokPerSec = assessment.estimatedDecodeTokPerSec,
            estimatedTtftMs = assessment.estimatedTtftMs,
            compressionTriggered = assessment.compressionTriggered,
            ramHeadroomStatus = assessment.ramHeadroomStatus.label,
        )

        return PrunedPromptResult(
            systemPrompt = workingSystem,
            input = workingInput,
            assessment = assessment,
        )
    }

    /**
     * Computes an adaptive `max_tokens` cap bounded by remaining context headroom, active
     * compression state, and RAM headroom so local llama-server completions stay inside the
     * optimal 16k KV-cache envelope.
     */
    fun recommendAdaptiveMaxTokens(
        cfg: LocalLlmConfig,
        assessment: ContextBudgetAssessment? = null,
        hasTools: Boolean = false,
    ): Int {
        val requested = cfg.maxTokens.coerceIn(32, 2_048)
        if (assessment == null) return requested
        val remainingHeadroom = (assessment.contextWindowLimit - assessment.finalPromptTokens)
            .coerceAtLeast(32)
        val pressureCap = when {
            assessment.ramHeadroomStatus == RamHeadroomStatus.FALLBACK_RECOMMENDED -> 192
            assessment.compressionTriggered -> 256
            hasTools -> requested.coerceAtMost(384)
            else -> requested
        }
        return minOf(requested, pressureCap, remainingHeadroom).coerceAtLeast(32)
    }

    private fun assembleSystemPrompt(
        instructions: String,
        loraLabel: String?,
        liveContextBlock: String,
        retrievedBlock: String,
    ): String = buildString {
        append(instructions)
        if (!loraLabel.isNullOrBlank()) {
            append("\n\n[NOSIH Personalized LoRA Adapter Active: ").append(loraLabel).append(']')
        }
        if (liveContextBlock.isNotBlank()) {
            append("\n\n")
            append(liveContextBlock)
        }
        if (retrievedBlock.isNotBlank()) {
            append("\n\n")
            append(retrievedBlock)
        }
    }

    private fun trimMiddlePreservingEnds(text: String, maxChars: Int, marker: String): String {
        if (text.length <= maxChars) return text
        val avail = (maxChars - marker.length).coerceAtLeast(32)
        val headLen = (avail * 2) / 3
        val tailLen = (avail - headLen).coerceAtLeast(16)
        return text.take(headLen) + marker + text.takeLast(tailLen)
    }
}

/**
 * NOSIH On-Device Native LLM Client implementing NOSIH's [ModelClient].
 *
 * Primary flagship profile: **LFM2.5-8B-A1B Q4_K_M GGUF MoE** (`8.3B` total / `1.5B` active params,
 * `~4.7 GB` RAM footprint, `~28–32 tok/s` mobile decode, `16k` optimal context window with
 * [ContextBudgetAdvisor] aggressive compression beyond 16k).
 *
 * Execution priority (100% Zero-Cloud / Airplane-Mode safe):
 * 1. **Thermal Guard Check**: Pauses heavy native/GGUF inference under `ComputeTier.THERMAL_GUARD`
 *    to prevent overheating the iQOO handset, returning instant zero-heat grounded KG synthesis.
 * 2. **Embedded In-Process C++17 Native Engine (`NosihFineTuner`)**: If real pretrained weights
 *    (`model.safetensors` / `pytorch_model.bin`) are present in the active model directory,
 *    loads the model + active `nosih_lora_latest.nsl1` Night LoRA adapter directly in-process via JNI
 *    with ZERO sockets/HTTP calls.
 * 3. **Loopback-Only GGUF / llama.cpp Runtime (`127.0.0.1` / `localhost` / `[::1]` only)**:
 *    Enforces [LocalLlmConfig.isStrictlyLoopback] and routes flagship LFM2.5-8B-A1B Q4_K_M MoE
 *    (or Gemma/Qwen fallback) generation + structured tool calling locally.
 * 4. **Offline Personal Intelligence Synthesis**: Synthesizes a direct reply grounded in
 *    Hybrid FTS4 + Vector + 2-hop Knowledge Graph + Live Context whenever weights/server are offline.
 */
/**
 * Transparent explainability snapshot answering "why was this memory used?" for the latest local turn
 * (NOSIH Feature Seven — Conversational AI Companion).
 */
data class MemoryAttributionRecord(
    val query: String,
    val memoryIds: List<Long>,
    val memorySnippets: List<String>,
    val graphNodeLabels: List<String>,
    val explanation: String,
    val timestampMs: Long = System.currentTimeMillis(),
)

class LocalOnDeviceModelClient(
    private val context: Context,
    private val http: OkHttpClient,
    private val configProvider: () -> LocalLlmConfig,
    private val retriever: HybridMemoryRetriever? = null,
    private val contextEngine: ContextIntelligenceEngine? = null,
    private val orchestrator: AdaptiveComputeOrchestrator? = null,
    private val voiceBridge: VoiceAccessibilityBridge? = null,
) : ModelClient {
    private val appContext: Context = context.applicationContext ?: context
    private val modelRegistry = ModelRegistryManager(appContext)
    private val json = Json { ignoreUnknownKeys = true }
    private val nativeLock = Any()

    val contextBudgetAdvisor: ContextBudgetAdvisor = ContextBudgetAdvisor(orchestrator)
    val prefixCacheManager: PromptPrefixCacheManager = PromptPrefixCacheManager(pinnedSlotId = 0)

    private val _prefixCacheHits = AtomicLong(0L)
    private val _prefixCacheMisses = AtomicLong(0L)

    private val _lastMemoryAttribution = MutableStateFlow<MemoryAttributionRecord?>(null)
    val lastMemoryAttribution: StateFlow<MemoryAttributionRecord?> = _lastMemoryAttribution.asStateFlow()

    /** Returns a human-readable explanation of why personal memories were injected on the latest turn. */
    fun explainLastMemoryUsage(): String =
        _lastMemoryAttribution.value?.explanation
            ?: "No personal memories were retrieved for the most recent local turn."

    val prefixCacheHits: Long
        get() = _prefixCacheHits.get()

    val prefixCacheMisses: Long
        get() = _prefixCacheMisses.get()

    val prefixCacheHitRate: Double
        get() {
            val hits = _prefixCacheHits.get()
            val total = hits + _prefixCacheMisses.get()
            return if (total > 0L) hits.toDouble() / total.toDouble() else 0.0
        }

    @Volatile
    private var cachedSession: NosihFineTuner? = null

    @Volatile
    private var cachedAdapterStamp: String = ""

    @Volatile
    private var cachedModelDirPath: String? = null

    /** Called by NightEvolutionEngine whenever a newly trained LoRA checkpoint is promoted or rolled back. */
    fun invalidateCachedSession() {
        synchronized(nativeLock) {
            runCatching { cachedSession?.close() }
            cachedSession = null
            cachedAdapterStamp = ""
            cachedModelDirPath = null
        }
    }

    /** Releases any held native C++17 session handle cleanly. */
    fun close() = invalidateCachedSession()

    override suspend fun next(
        instructions: String,
        input: List<InputItem>,
        tools: List<ToolSpec>,
        onTextDelta: (String) -> Unit,
    ): ModelTurn = withContext(Dispatchers.IO) {
        val cfg = configProvider()
        require(cfg.isStrictlyLoopback()) {
            "NOSIH Privacy Guardian blocked non-loopback local LLM endpoint: ${cfg.loopbackEndpoint}"
        }

        val lastUserQuery = input.filterIsInstance<InputItem.UserText>().lastOrNull()?.text.orEmpty()
        val retrievalResult: HybridRetrievalResult? = if (retriever != null && lastUserQuery.isNotBlank()) {
            try {
                retriever.retrieve(lastUserQuery, limit = 6)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
        val retrievedBlock = retrievalResult?.promptBlock.orEmpty()
        recordMemoryAttribution(lastUserQuery, retrievalResult)

        val rawLiveContextBlock = if (contextEngine != null) {
            try {
                contextEngine.captureSnapshot().toPromptBlock()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                ""
            }
        } else {
            ""
        }
        val languageDirective = voiceBridge?.toPromptLanguageDirective().orEmpty()
        val liveContextBlock = listOf(rawLiveContextBlock, languageDirective)
            .filter { it.isNotBlank() }
            .joinToString("\n\n")

        val loraFile = cfg.activeLoraCheckpointPath?.let(::File)?.takeIf { it.isFile && it.length() > 0L }
        val adapterLabel = loraFile?.name ?: "base"

        val computeDecision = orchestrator?.let {
            try {
                it.evaluate(localOnly = true)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        }

        val pruned = contextBudgetAdvisor.adviseAndCompress(
            cfg = cfg,
            instructions = instructions,
            retrievedBlock = retrievedBlock,
            liveContextBlock = liveContextBlock,
            input = input,
            tools = tools,
            loraLabel = loraFile?.name,
            telemetryOverride = computeDecision?.telemetry,
            decisionOverride = computeDecision,
        )
        val systemPrompt = pruned.systemPrompt
        val effectiveInput = pruned.input
        val budget = pruned.assessment

        // Thermal Guard: pause heavy native/GGUF inference rather than overheating the handset
        if (computeDecision != null && !computeDecision.allowHeavyInference) {
            val t0 = System.currentTimeMillis()
            val synthesis = offlineGroundedSynthesis(
                query = lastUserQuery,
                retrievedBlock = retrievedBlock,
                liveContextBlock = liveContextBlock,
                loraFile = loraFile,
                budget = budget,
                thermalPauseReason = computeDecision.reason,
            )
            val elapsedMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
            val outTokens = contextBudgetAdvisor.estimateTokens(synthesis).coerceAtLeast(1)
            orchestrator?.recordInferenceMetrics(
                tokensPerSec = 0.0,
                ttftMs = elapsedMs.toDouble(),
                activeLoraAdapter = adapterLabel,
                engineLabel = "Thermal Guard · Offline KG Synthesis",
                activeModelProfile = budget.modelProfileName,
                moeActiveParamsLabel = budget.moeActiveParamsLabel,
                promptTokens = budget.finalPromptTokens,
                contextCompressionActive = budget.compressionTriggered,
            )
            onTextDelta(synthesis)
            return@withContext ModelTurn(
                text = synthesis,
                calls = emptyList(),
                usage = Usage(inputTokens = budget.finalPromptTokens, outputTokens = outTokens),
                firstByteMs = elapsedMs,
                firstOutputMs = elapsedMs,
            )
        }

        // Tier 1: Embedded in-process C++17 Native Inference (zero HTTP, zero sockets)
        val nativeReply = tryNativeInProcessGeneration(systemPrompt, effectiveInput, loraFile, cfg)
        if (nativeReply != null) {
            val (text, ttftMs, tokPerSec, genCount) = nativeReply
            orchestrator?.recordInferenceMetrics(
                tokensPerSec = tokPerSec,
                ttftMs = ttftMs,
                activeLoraAdapter = adapterLabel,
                engineLabel = "NOSIH Native C++17 (Zero-HTTP)",
                activeModelProfile = budget.modelProfileName,
                moeActiveParamsLabel = budget.moeActiveParamsLabel,
                promptTokens = budget.finalPromptTokens,
                contextCompressionActive = budget.compressionTriggered,
            )
            onTextDelta(text)
            return@withContext ModelTurn(
                text = text,
                calls = emptyList(),
                usage = Usage(inputTokens = budget.finalPromptTokens, outputTokens = genCount),
                firstByteMs = ttftMs.toLong().coerceAtLeast(1L),
                firstOutputMs = ttftMs.toLong().coerceAtLeast(1L),
            )
        }

        // Tier 2: Loopback-only GGUF / llama.cpp runtime (127.0.0.1) — Flagship LFM2.5-8B-A1B Q4_K_M MoE
        val tier2StartMs = System.currentTimeMillis()
        val payload = buildChatPayload(
            cfg = cfg,
            systemPrompt = systemPrompt,
            input = effectiveInput,
            tools = tools,
            staticSystemPrefix = instructions,
            budget = budget,
        )
        val request = Request.Builder()
            .url(cfg.loopbackEndpoint)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val loopbackParsed = try {
            executeCancellableLoopback(request)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }

        if (loopbackParsed != null && (!loopbackParsed.text.isNullOrBlank() || loopbackParsed.calls.isNotEmpty())) {
            val tier2ElapsedMs = (System.currentTimeMillis() - tier2StartMs).coerceAtLeast(1L)
            val answerText = loopbackParsed.text.orEmpty()
            val outTokens = loopbackParsed.completionTokens
                ?: (contextBudgetAdvisor.estimateTokens(answerText) + loopbackParsed.calls.size * 15).coerceAtLeast(1)
            val inTokens = loopbackParsed.promptTokens ?: budget.finalPromptTokens
            val tps = (outTokens * 1000.0) / tier2ElapsedMs.toDouble()
            orchestrator?.recordInferenceMetrics(
                tokensPerSec = tps,
                ttftMs = tier2ElapsedMs.toDouble(),
                activeLoraAdapter = adapterLabel,
                engineLabel = "Loopback GGUF (${cfg.profileDisplayName} · ${cfg.moeActiveParamsLabel})",
                activeModelProfile = budget.modelProfileName,
                moeActiveParamsLabel = budget.moeActiveParamsLabel,
                promptTokens = inTokens,
                contextCompressionActive = budget.compressionTriggered,
            )
            if (answerText.isNotEmpty()) {
                onTextDelta(answerText)
            }
            return@withContext ModelTurn(
                text = answerText.takeIf { it.isNotEmpty() },
                calls = loopbackParsed.calls,
                usage = Usage(inputTokens = inTokens, outputTokens = outTokens),
                firstByteMs = tier2ElapsedMs,
                firstOutputMs = tier2ElapsedMs,
            )
        }

        // Tier 3: Zero-cloud personal knowledge grounded synthesis (Airplane Mode works out-of-the-box)
        val tier3StartMs = System.currentTimeMillis()
        val synthesis = offlineGroundedSynthesis(
            query = lastUserQuery,
            retrievedBlock = retrievedBlock,
            liveContextBlock = liveContextBlock,
            loraFile = loraFile,
            budget = budget,
            thermalPauseReason = null,
        )
        val tier3ElapsedMs = (System.currentTimeMillis() - tier3StartMs).coerceAtLeast(1L)
        val outTokens = contextBudgetAdvisor.estimateTokens(synthesis).coerceAtLeast(1)
        val tps = (outTokens * 1000.0) / tier3ElapsedMs.toDouble()
        orchestrator?.recordInferenceMetrics(
            tokensPerSec = tps,
            ttftMs = tier3ElapsedMs.toDouble(),
            activeLoraAdapter = adapterLabel,
            engineLabel = "NOSIH Offline KG Synthesis (${cfg.profileDisplayName} Standby)",
            activeModelProfile = budget.modelProfileName,
            moeActiveParamsLabel = budget.moeActiveParamsLabel,
            promptTokens = budget.finalPromptTokens,
            contextCompressionActive = budget.compressionTriggered,
        )
        onTextDelta(synthesis)
        ModelTurn(
            text = synthesis,
            calls = emptyList(),
            usage = Usage(inputTokens = budget.finalPromptTokens, outputTokens = outTokens),
            firstByteMs = tier3ElapsedMs,
            firstOutputMs = tier3ElapsedMs,
        )
    }

    private data class NativeGenOutput(
        val text: String,
        val ttftMs: Double,
        val tokPerSec: Double,
        val tokenCount: Int,
    )

    private data class ParsedLoopbackChoice(
        val text: String?,
        val calls: List<InputItem.FunctionCall>,
        val promptTokens: Int?,
        val completionTokens: Int?,
    )

    private suspend fun executeCancellableLoopback(request: Request): ParsedLoopbackChoice? = coroutineScope {
        val call = http.newCall(request)
        val watcher = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                call.cancel()
            }
        }
        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) error("Local LLM HTTP ${resp.code}")
                parseChoice(resp.body?.string().orEmpty())
            }
        } finally {
            watcher.cancel()
        }
    }

    private fun recordMemoryAttribution(query: String, result: HybridRetrievalResult?) {
        if (result == null || (result.memories.isEmpty() && result.neighborhood.seedNodes.isEmpty())) {
            _lastMemoryAttribution.value = null
            return
        }
        val memIds = result.memories.map { it.id }
        val memSnippets = result.memories.map { it.text.take(100) }
        val nodeLabels = (result.neighborhood.seedNodes + result.neighborhood.relatedNodes)
            .map { it.label }
            .distinct()
            .take(6)
        val explanation = buildString {
            append("Retrieved ")
            append(memIds.size)
            append(" local memory item(s)")
            if (nodeLabels.isNotEmpty()) {
                append(" and ")
                append(nodeLabels.size)
                append(" Knowledge Graph node(s) (")
                append(nodeLabels.joinToString(", "))
                append(")")
            }
            append(" matching \"")
            append(query.take(64))
            append("\" via hybrid FTS + 128-dim local embeddings.")
        }
        _lastMemoryAttribution.value = MemoryAttributionRecord(
            query = query,
            memoryIds = memIds,
            memorySnippets = memSnippets,
            graphNodeLabels = nodeLabels,
            explanation = explanation,
        )
    }

    private fun formatNativeConversationPrompt(systemPrompt: String, input: List<InputItem>): String = buildString {
        append("<|system|>\n").append(systemPrompt).append("\n")
        for (item in input.takeLast(8)) {
            when (item) {
                is InputItem.UserText -> {
                    append("<|user|>\n").append(item.text)
                    if (item.images.isNotEmpty()) append(" [${item.images.size} attached image(s)]")
                    append("\n")
                }
                is InputItem.UserImage -> append("<|user|>\n[Attached image (${item.mime})]\n")
                is InputItem.AssistantText -> append("<|assistant|>\n").append(item.text).append("\n")
                is InputItem.DeveloperText -> append("<|system|>\n").append(item.text).append("\n")
                is InputItem.FunctionCall -> append("<|assistant|>\n[ToolCall ${item.name}: ${item.argumentsJson.take(160)}]\n")
                is InputItem.FunctionOutput -> append("<|system|>\n[ToolResult ${item.callId}: ${item.output.take(240)}]\n")
                is InputItem.Reasoning -> Unit
            }
        }
        append("<|assistant|>\n")
    }

    private fun tryNativeInProcessGeneration(
        systemPrompt: String,
        input: List<InputItem>,
        loraFile: File?,
        cfg: LocalLlmConfig,
    ): NativeGenOutput? {
        val modelDir = modelRegistry.activeModelDir()
        val hasPretrainedWeights = File(modelDir, "model.safetensors").isFile ||
            File(modelDir, "pytorch_model.bin").isFile
        if (!hasPretrainedWeights) return null

        return try {
            synchronized(nativeLock) {
                val adapterStamp = if (loraFile != null && loraFile.isFile) {
                    "${loraFile.absolutePath}:${loraFile.lastModified()}:${loraFile.length()}"
                } else {
                    "base"
                }
                val dirPath = modelDir.absolutePath
                if (cachedSession == null || cachedAdapterStamp != adapterStamp || cachedModelDirPath != dirPath) {
                    runCatching { cachedSession?.close() }
                    cachedSession = null
                    cachedAdapterStamp = ""
                    cachedModelDirPath = null

                    var session = NosihFineTuner.open(dirPath, true)
                    try {
                        session.loadTokenizer(dirPath)
                        if (loraFile != null && loraFile.isFile) {
                            // Try rank=8 (TURBO_NIGHT default) first, then rank=4 (BALANCED_NIGHT) on shape mismatch.
                            val preferredRanks = intArrayOf(8, 4)
                            var loaded = false
                            for ((idx, rank) in preferredRanks.withIndex()) {
                                if (idx > 0) {
                                    runCatching { session.close() }
                                    session = NosihFineTuner.open(dirPath, true)
                                    session.loadTokenizer(dirPath)
                                }
                                session.initLora(
                                    NosihFineTuner.LoraConfig(
                                        rank,
                                        rank * 2.0f,
                                        0.05f,
                                        42L,
                                        arrayOf("q_proj", "k_proj", "v_proj", "o_proj"),
                                    ),
                                )
                                val attempt = runCatching { session.loadTrainableCheckpoint(loraFile) }
                                if (attempt.isSuccess) {
                                    loaded = true
                                    break
                                } else {
                                    Log.w(TAG, "LoRA reload attempt (rank=$rank) failed: ${attempt.exceptionOrNull()?.message}")
                                }
                            }
                            if (!loaded) {
                                runCatching { session.close() }
                                session = NosihFineTuner.open(dirPath, true)
                                session.loadTokenizer(dirPath)
                            }
                        }
                        cachedSession = session
                        cachedAdapterStamp = adapterStamp
                        cachedModelDirPath = dirPath
                    } catch (t: Throwable) {
                        runCatching { session.close() }
                        throw t
                    }
                }
                val session = cachedSession ?: return null
                val prompt = formatNativeConversationPrompt(systemPrompt, input)
                val promptIds = session.tokenize(prompt)
                if (promptIds.isEmpty()) return null
                val trimmedPrompt = if (promptIds.size > 384) {
                    promptIds.copyOfRange(promptIds.size - 384, promptIds.size)
                } else {
                    promptIds
                }
                val lowerModel = "${cfg.modelName} $dirPath".lowercase()
                val eosTokenId = when {
                    lowerModel.contains("gemma") -> 1
                    lowerModel.contains("qwen") -> 151645
                    lowerModel.contains("gpt2") -> 50256
                    else -> 2
                }
                val gen = session.generateTokens(
                    trimmedPrompt,
                    cfg.maxTokens.coerceIn(16, 128),
                    eosTokenId,
                    cfg.temperature.toFloat(),
                    1.15f,
                )
                val decoded = session.detokenize(gen.tokenIds).trim()
                if (decoded.isBlank()) return null
                NativeGenOutput(decoded, gen.ttftMillis, gen.tokensPerSecond, gen.tokenIds.size)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }

    internal fun buildChatPayload(
        cfg: LocalLlmConfig,
        systemPrompt: String,
        input: List<InputItem>,
        tools: List<ToolSpec>,
        staticSystemPrefix: String = systemPrompt,
        budget: ContextBudgetAssessment? = null,
    ): JsonObject {
        val promptTokens = budget?.finalPromptTokens
            ?: contextBudgetAdvisor.estimateInputTokens(systemPrompt, input, tools)
        val prefixTokens = contextBudgetAdvisor.estimateInputTokens(staticSystemPrefix, emptyList(), tools)
            .coerceAtMost(promptTokens.coerceAtLeast(1))
        val prefillTps = ((budget?.estimatedDecodeTokPerSec ?: cfg.targetDecodeTokPerSec) * 7.5)
            .coerceIn(110.0, 260.0)
        val prefixHints = prefixCacheManager.evaluateAndRecord(
            systemPrefix = staticSystemPrefix,
            tools = tools,
            totalPromptTokens = promptTokens,
            prefixTokensOverride = prefixTokens,
            prefillTokPerSec = prefillTps,
        )
        if (prefixHints.isCacheHit) {
            _prefixCacheHits.incrementAndGet()
        } else {
            _prefixCacheMisses.incrementAndGet()
        }
        val adaptiveMaxTokens = contextBudgetAdvisor.recommendAdaptiveMaxTokens(
            cfg = cfg,
            assessment = budget,
            hasTools = tools.isNotEmpty(),
        )
        return buildJsonObject {
            put("model", JsonPrimitive(cfg.modelName))
            put("temperature", JsonPrimitive(cfg.temperature))
            put("max_tokens", JsonPrimitive(adaptiveMaxTokens))
            put("stream", JsonPrimitive(false))
            // Optional llama.cpp / llama-server KV prefix cache hints (ignored by standard OpenAI endpoints)
            put("cache_prompt", JsonPrimitive(prefixHints.cachePrompt))
            put("slot_id", JsonPrimitive(prefixHints.slotId))
            put("id_slot", JsonPrimitive(prefixHints.idSlot))
            put("n_keep", JsonPrimitive(prefixHints.nKeep))
            put(
                "messages",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("role", JsonPrimitive("system"))
                            put("content", JsonPrimitive(systemPrompt))
                        },
                    )
                    val pendingCalls = mutableListOf<InputItem.FunctionCall>()
                    val pendingAssistantTexts = mutableListOf<String>()
                    fun flushPendingAssistant() {
                        if (pendingAssistantTexts.isEmpty() && pendingCalls.isEmpty()) return
                        add(
                            buildJsonObject {
                                put("role", JsonPrimitive("assistant"))
                                put("content", JsonPrimitive(pendingAssistantTexts.joinToString("\n\n")))
                                if (pendingCalls.isNotEmpty()) {
                                    put(
                                        "tool_calls",
                                        buildJsonArray {
                                            for (call in pendingCalls) {
                                                add(
                                                    buildJsonObject {
                                                        put("id", JsonPrimitive(call.callId))
                                                        put("type", JsonPrimitive("function"))
                                                        put(
                                                            "function",
                                                            buildJsonObject {
                                                                put("name", JsonPrimitive(call.name))
                                                                put("arguments", JsonPrimitive(call.argumentsJson))
                                                            },
                                                        )
                                                    },
                                                )
                                            }
                                        },
                                    )
                                }
                            },
                        )
                        pendingAssistantTexts.clear()
                        pendingCalls.clear()
                    }
                    for (item in input) {
                        when (item) {
                            is InputItem.AssistantText -> {
                                if (pendingCalls.isNotEmpty()) flushPendingAssistant()
                                pendingAssistantTexts += item.text
                            }
                            is InputItem.FunctionCall -> {
                                pendingCalls += item
                            }
                            is InputItem.UserText -> {
                                flushPendingAssistant()
                                if (item.images.isEmpty()) {
                                    add(
                                        buildJsonObject {
                                            put("role", JsonPrimitive("user"))
                                            put("content", JsonPrimitive(item.text))
                                        },
                                    )
                                } else {
                                    add(
                                        buildJsonObject {
                                            put("role", JsonPrimitive("user"))
                                            put(
                                                "content",
                                                buildJsonArray {
                                                    if (item.text.isNotEmpty()) {
                                                        add(
                                                            buildJsonObject {
                                                                put("type", JsonPrimitive("text"))
                                                                put("text", JsonPrimitive(item.text))
                                                            },
                                                        )
                                                    }
                                                    for (img in item.images) {
                                                        add(
                                                            buildJsonObject {
                                                                put("type", JsonPrimitive("image_url"))
                                                                put(
                                                                    "image_url",
                                                                    buildJsonObject {
                                                                        put("url", JsonPrimitive("data:${img.mime};base64,${img.base64}"))
                                                                    },
                                                                )
                                                            },
                                                        )
                                                    }
                                                },
                                            )
                                        },
                                    )
                                }
                            }
                            is InputItem.UserImage -> {
                                flushPendingAssistant()
                                add(
                                    buildJsonObject {
                                        put("role", JsonPrimitive("user"))
                                        put(
                                            "content",
                                            buildJsonArray {
                                                add(
                                                    buildJsonObject {
                                                        put("type", JsonPrimitive("image_url"))
                                                        put(
                                                            "image_url",
                                                            buildJsonObject {
                                                                put("url", JsonPrimitive("data:${item.mime};base64,${item.base64}"))
                                                            },
                                                        )
                                                    },
                                                )
                                            },
                                        )
                                    },
                                )
                            }
                            is InputItem.DeveloperText -> {
                                flushPendingAssistant()
                                add(
                                    buildJsonObject {
                                        put("role", JsonPrimitive("system"))
                                        put("content", JsonPrimitive(item.text))
                                    },
                                )
                            }
                            is InputItem.FunctionOutput -> {
                                flushPendingAssistant()
                                add(
                                    buildJsonObject {
                                        put("role", JsonPrimitive("tool"))
                                        put("tool_call_id", JsonPrimitive(item.callId))
                                        put("content", JsonPrimitive(item.output))
                                    },
                                )
                            }
                            is InputItem.Reasoning -> Unit
                        }
                    }
                    flushPendingAssistant()
                },
            )
            if (tools.isNotEmpty()) {
                put(
                    "tools",
                    buildJsonArray {
                        for (tool in tools) {
                            add(
                                buildJsonObject {
                                    put("type", JsonPrimitive("function"))
                                    put(
                                        "function",
                                        buildJsonObject {
                                            put("name", JsonPrimitive(tool.name))
                                            put("description", JsonPrimitive(tool.description))
                                            put("parameters", tool.parameters)
                                        },
                                    )
                                },
                            )
                        }
                    },
                )
            }
        }
    }

    private fun parseChoice(rawBody: String): ParsedLoopbackChoice? {
        if (rawBody.isBlank()) return null
        val root = runCatching { json.parseToJsonElement(rawBody) as? JsonObject }.getOrNull() ?: return null
        val choices = root["choices"] as? JsonArray ?: return null
        val first = choices.firstOrNull() as? JsonObject ?: return null
        val message = first["message"] as? JsonObject ?: return null
        val text = (message["content"] as? JsonPrimitive)?.contentOrNull

        val calls = mutableListOf<InputItem.FunctionCall>()
        val toolCalls = message["tool_calls"] as? JsonArray
        if (toolCalls != null) {
            for (el in toolCalls) {
                val obj = el as? JsonObject ?: continue
                val fn = obj["function"] as? JsonObject ?: continue
                val name = (fn["name"] as? JsonPrimitive)?.contentOrNull ?: continue
                val args = when (val rawArgs = fn["arguments"]) {
                    is JsonPrimitive -> rawArgs.contentOrNull ?: "{}"
                    is JsonObject -> rawArgs.toString()
                    else -> "{}"
                }
                val callId = (obj["id"] as? JsonPrimitive)?.contentOrNull ?: "call_${UUID.randomUUID().toString().take(8)}"
                calls += InputItem.FunctionCall(callId = callId, name = name, argumentsJson = args)
            }
        }

        val usageObj = root["usage"] as? JsonObject
        val promptTok = (usageObj?.get("prompt_tokens") as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
        val compTok = (usageObj?.get("completion_tokens") as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
        return ParsedLoopbackChoice(
            text = text,
            calls = calls,
            promptTokens = promptTok,
            completionTokens = compTok,
        )
    }

    private fun offlineGroundedSynthesis(
        query: String,
        retrievedBlock: String,
        liveContextBlock: String,
        loraFile: File?,
        budget: ContextBudgetAssessment,
        thermalPauseReason: String?,
    ): String = buildString {
        append("NOSIH On-Device Intelligence (Zero-Cloud / Airplane Mode Active)")
        if (loraFile != null) {
            append(" · Night LoRA: ").append(loraFile.name)
        }
        appendLine()
        append("Profile: ").append(budget.modelProfileName)
            .append(" (").append(budget.moeActiveParamsLabel)
            .append(", ctx ").append(budget.finalPromptTokens).append('/').append(budget.contextWindowLimit)
        if (budget.compressionTriggered) {
            append(", compressed -").append(budget.tokensSaved).append(" tok")
        }
        appendLine(")")
        if (!thermalPauseReason.isNullOrBlank()) {
            appendLine("Thermal Protection: Heavy local generation paused ($thermalPauseReason) — serving instant KG synthesis.")
        }
        appendLine()
        if (retrievedBlock.isNotBlank()) {
            appendLine("Here is what I retrieved locally from your Personal Memory & Knowledge Graph for \"$query\":")
            appendLine(retrievedBlock)
        } else {
            appendLine("I don't have a stored personal memory matching \"$query\" yet. Tell me facts, preferences, or commitments to remember—everything stays encrypted on this device.")
        }
        if (liveContextBlock.isNotBlank()) {
            appendLine()
            appendLine(liveContextBlock)
        }
        appendLine()
        append("Tip: Stage flagship lfm2.5-8b-a1b-q4_k_m.gguf (4.7 GB MoE, 28–32 tok/s) on 127.0.0.1:8080—or push Gemma 3 1B / Qwen 2.5 1.5B safetensors into files/nosih/models/active—for full generative replies.")
    }.trim()

    private companion object {
        const val TAG = "NosihLocalLlm"
    }
}
