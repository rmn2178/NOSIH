package com.nosih.bridge

import com.nosih.compute.AdaptiveComputeOrchestrator
import com.nosih.compute.ComputeDecision
import com.nosih.compute.ComputeTier
import com.nosih.context.ContextIntelligenceEngine
import com.nosih.core.model.Capabilities
import com.nosih.core.model.Message
import com.nosih.core.model.ModelError
import com.nosih.core.model.ModelReply
import com.nosih.core.model.Part
import com.nosih.core.model.PromptCaching
import com.nosih.core.model.Role
import com.nosih.core.model.StopReason
import com.nosih.core.model.StreamingChatModel
import com.nosih.core.model.ToolSpec as CoreToolSpec
import com.nosih.core.model.Usage as CoreUsage
import com.nosih.kg.HybridMemoryRetriever
import com.nosih.llm.LocalLlmConfig
import com.nosih.llm.LocalOnDeviceModelClient
import com.nosih.model.InputItem
import com.nosih.model.ModelException
import com.nosih.model.ModelFailure
import com.nosih.model.ModelTurn
import com.nosih.model.ToolSpec as AppToolSpec
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.io.IOException
import java.util.Locale

/**
 * Bridge adapting NOSIH's strictly on-device [LocalOnDeviceModelClient] into `:nosih-core`'s
 * [StreamingChatModel] contract so `:nosih-core`'s `AgentLoop` runs 100% locally with:
 * - active Night-LoRA checkpoint awareness (`LocalLlmConfig.activeLoraCheckpointPath`),
 * - `HybridMemoryRetriever` PKG + FTS4 + vector context enrichment,
 * - `ContextIntelligenceEngine` live situational snapshot injection,
 * - `AdaptiveComputeOrchestrator` thermal/battery/accelerator routing & telemetry updates,
 * - hard zero-cloud loopback enforcement whenever [localOnlyMode] is enabled.
 */
class NosihCoreChatModelBridge(
    private val localClient: LocalOnDeviceModelClient,
    private val configProvider: () -> LocalLlmConfig = { LocalLlmConfig() },
    private val retriever: HybridMemoryRetriever? = null,
    private val contextEngine: ContextIntelligenceEngine? = null,
    private val orchestrator: AdaptiveComputeOrchestrator? = null,
    private val localOnlyMode: () -> Boolean = { true },
    /**
     * When true (default when wired to `NosihRuntime.localLlmClient`), [LocalOnDeviceModelClient]
     * already performs PKG retrieval and live context snapshot injection internally, so the bridge
     * avoids duplicating those prompt blocks. Set false when [localClient] has no retriever/contextEngine.
     */
    private val clientHandlesEnrichment: Boolean = true,
    private val failFastOnThermalGuard: Boolean = false,
    private val contextTokens: Int = DEFAULT_CONTEXT_TOKENS,
    private val maxOutputTokens: Int = DEFAULT_MAX_OUTPUT_TOKENS,
) : StreamingChatModel {

    private val json = Json { ignoreUnknownKeys = true }

    override val capabilities: Capabilities
        get() = Capabilities(
            toolCalls = true,
            vision = false,
            contextTokens = contextTokens,
            reasoning = false,
            groundingVerified = false,
            promptCaching = PromptCaching.None,
            maxImages = 0,
            maxOutputTokens = maxOutputTokens,
        )

    override val name: String
        get() {
            val cfg = configProvider()
            val adapterName = cfg.activeLoraCheckpointPath
                ?.let(::File)
                ?.takeIf { it.exists() }
                ?.name
                ?: "base"
            return "${cfg.modelName} (nosih-local/$adapterName)"
        }

    override suspend fun complete(
        system: String,
        messages: List<Message>,
        tools: List<CoreToolSpec>,
    ): ModelReply = completeStreaming(system, messages, tools) {}

    override suspend fun completeStreaming(
        system: String,
        messages: List<Message>,
        tools: List<CoreToolSpec>,
        onText: (String) -> Unit,
    ): ModelReply {
        val localOnly = localOnlyMode()
        val cfg = configProvider()
        if (localOnly && !cfg.isStrictlyLoopback()) {
            throw ModelError.BadResponse(
                "NOSIH Privacy Guardian blocked non-loopback endpoint in local-only mode: ${cfg.loopbackEndpoint}",
            )
        }

        val computeDecision: ComputeDecision? = orchestrator?.let {
            runCatching { it.evaluate(localOnly = localOnly) }.getOrNull()
        }
        if (failFastOnThermalGuard && computeDecision?.tier == ComputeTier.THERMAL_GUARD) {
            throw ModelError.RateLimited(retryAfterMs = THERMAL_BACKOFF_MS)
        }

        val inputItems = toAppInputItems(messages)
        val appTools = tools.map(::toAppToolSpec)
        val enrichedInstructions = buildEnrichedInstructions(
            baseSystem = system,
            cfg = cfg,
            computeDecision = computeDecision,
            localOnly = localOnly,
            inputItems = inputItems,
        )

        val accumulated = StringBuilder()
        val turn = try {
            localClient.next(
                instructions = enrichedInstructions,
                input = inputItems,
                tools = appTools,
                onTextDelta = { delta ->
                    if (delta.isNotEmpty()) {
                        accumulated.append(delta)
                        // StreamingChatModel contract: onText receives cumulative visible text so far.
                        onText(accumulated.toString())
                    }
                },
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: ModelError) {
            throw e
        } catch (e: ModelException) {
            throw mapModelException(e)
        } catch (e: IllegalArgumentException) {
            throw ModelError.BadResponse(e.message ?: "Blocked by NOSIH local-only policy", e)
        } catch (e: IOException) {
            throw ModelError.Network(e)
        } catch (t: Throwable) {
            throw ModelError.BadResponse(t.message ?: t.javaClass.simpleName, t)
        }

        return toCoreModelReply(turn)
    }

    private suspend fun buildEnrichedInstructions(
        baseSystem: String,
        cfg: LocalLlmConfig,
        computeDecision: ComputeDecision?,
        localOnly: Boolean,
        inputItems: List<InputItem>,
    ): String {
        val activeLora = cfg.activeLoraCheckpointPath?.let(::File)?.takeIf { it.exists() }?.name ?: "base"
        val lastUserQuery = inputItems.filterIsInstance<InputItem.UserText>().lastOrNull()?.text.orEmpty()

        val retrievedBlock = if (!clientHandlesEnrichment && retriever != null && lastUserQuery.isNotBlank() &&
            !baseSystem.contains("[NOSIH Personal Memories]")
        ) {
            try {
                retriever.retrieve(lastUserQuery, limit = 6).promptBlock
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                ""
            }
        } else {
            ""
        }

        val liveContextBlock = if (!clientHandlesEnrichment && contextEngine != null &&
            !baseSystem.contains("[NOSIH Live Context Intelligence]")
        ) {
            try {
                contextEngine.captureSnapshot().toPromptBlock()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                ""
            }
        } else {
            ""
        }

        return buildString {
            append(baseSystem)
            if (!baseSystem.contains("[NOSIH Local Runtime Profile]")) {
                append("\n\n[NOSIH Local Runtime Profile]")
                append("\n- Privacy: ").append(if (localOnly) "Local-Only (Zero-Cloud Enforced)" else "Hybrid")
                append("\n- Model: ").append(cfg.modelName).append(" | Night-LoRA: ").append(activeLora)
                if (computeDecision != null) {
                    append("\n- Compute Tier: ").append(computeDecision.tier.displayName)
                    append(" | Accelerator: ").append(computeDecision.activeAccelerator)
                    append(" | Threads: ").append(computeDecision.recommendedThreads)
                    append(" | Battery: ").append(computeDecision.telemetry.batteryPercent.toInt()).append('%')
                    append(" (").append(String.format(Locale.US, "%.1f", computeDecision.telemetry.batteryTempCelsius)).append("°C)")
                }
            }
            if (liveContextBlock.isNotBlank()) {
                append("\n\n").append(liveContextBlock)
            }
            if (retrievedBlock.isNotBlank()) {
                append("\n\n").append(retrievedBlock)
            }
        }
    }

    internal fun toAppInputItems(messages: List<Message>): List<InputItem> {
        val out = mutableListOf<InputItem>()
        for (msg in messages) {
            when (msg.role) {
                Role.System -> {
                    val text = msg.parts.filterIsInstance<Part.Text>().joinToString("\n") { it.text }.trim()
                    if (text.isNotEmpty()) out += InputItem.DeveloperText(text)
                }
                Role.User -> {
                    val text = msg.parts.filterIsInstance<Part.Text>().joinToString("\n") { it.text }.trim()
                    val images = msg.parts.filterIsInstance<Part.Image>().map { img ->
                        InputItem.UserImage(base64 = img.pngBase64, mime = img.mime)
                    }
                    if (text.isNotEmpty() || images.isNotEmpty()) {
                        out += InputItem.UserText(text = text, images = images)
                    }
                    for (res in msg.parts.filterIsInstance<Part.ToolResult>()) {
                        val payload = if (res.isError) "[ERROR] ${res.content}" else res.content
                        out += InputItem.FunctionOutput(callId = res.callId, output = payload)
                    }
                }
                Role.Assistant -> {
                    val text = msg.parts.filterIsInstance<Part.Text>().joinToString("\n") { it.text }.trim()
                    if (text.isNotEmpty()) {
                        out += InputItem.AssistantText(text)
                    }
                    for (call in msg.parts.filterIsInstance<Part.ToolCall>()) {
                        out += InputItem.FunctionCall(
                            callId = call.id,
                            name = call.name,
                            argumentsJson = call.argsJson,
                        )
                    }
                }
                Role.Tool -> {
                    for (part in msg.parts) {
                        when (part) {
                            is Part.ToolResult -> {
                                val payload = if (part.isError) "[ERROR] ${part.content}" else part.content
                                out += InputItem.FunctionOutput(callId = part.callId, output = payload)
                            }
                            is Part.Text -> {
                                if (part.text.isNotBlank()) out += InputItem.DeveloperText(part.text)
                            }
                            else -> Unit
                        }
                    }
                }
            }
        }
        return out
    }

    internal fun toAppToolSpec(spec: CoreToolSpec): AppToolSpec {
        val paramsObj = runCatching {
            json.parseToJsonElement(spec.parametersJsonSchema) as? JsonObject
        }.getOrNull() ?: JsonObject(emptyMap())
        return AppToolSpec(
            name = spec.name,
            description = spec.description,
            parameters = paramsObj,
        )
    }

    internal fun toCoreModelReply(turn: ModelTurn): ModelReply {
        val parts = mutableListOf<Part>()
        if (!turn.text.isNullOrBlank()) {
            parts += Part.Text(turn.text)
        }
        for (call in turn.calls) {
            parts += Part.ToolCall(
                id = call.callId,
                name = call.name,
                argsJson = call.argumentsJson,
            )
        }
        val stopReason = if (turn.calls.isNotEmpty()) StopReason.ToolUse else StopReason.EndTurn
        val usage = turn.usage?.let { u ->
            CoreUsage(
                inputTokens = u.inputTokens,
                outputTokens = u.outputTokens,
                cachedInputTokens = u.cachedTokens,
                cacheReported = u.cachedTokens > 0,
            )
        }
        return ModelReply(parts = parts, stopReason = stopReason, usage = usage)
    }

    private fun mapModelException(e: ModelException): ModelError = when {
        e.status == 401 || e.status == 403 -> ModelError.Auth()
        e.status == 429 -> ModelError.RateLimited(e.retryAfterMs)
        e.code == "context_length_exceeded" -> ModelError.ContextTooLong()
        e.failure == ModelFailure.NETWORK -> ModelError.Network(e)
        e.failure == ModelFailure.STREAM_ENDED -> ModelError.StreamCut()
        e.failure == ModelFailure.BAD_RESPONSE -> ModelError.BadResponse(e.message.orEmpty(), e)
        e.status != null && e.status >= 500 -> ModelError.Server(e.status, e.message)
        else -> ModelError.BadResponse(e.message.orEmpty(), e)
    }

    companion object {
        const val DEFAULT_CONTEXT_TOKENS = 8_192
        const val DEFAULT_MAX_OUTPUT_TOKENS = 512
        private const val THERMAL_BACKOFF_MS = 15_000L
    }
}
