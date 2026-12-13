/**
 * Multi-model on-device orchestrator coordinating all 8 specialized NOSIH local roles,
 * multi-stage visual/document pipelines, conversational AI companion turns, memory explainability,
 * and strict FULLY_OFFLINE privacy guarantees.
 */
package com.nosih.llm

import android.graphics.Bitmap
import com.nosih.NosihRuntime
import com.nosih.kg.HybridMemoryRetriever
import com.nosih.kg.HybridRetrievalResult
import com.nosih.model.InputItem
import com.nosih.model.LocalFirstGuard
import com.nosih.model.ModelClient
import com.nosih.model.ModelException
import com.nosih.model.ModelTurn
import com.nosih.model.ToolSpec
import com.nosih.privacy.NosihOperatingMode
import com.nosih.privacy.OutboundActionKind
import com.nosih.privacy.PrivacyGuardian
import com.nosih.understand.LocalIntentClassification
import com.nosih.understand.LocalNotificationClassifier
import com.nosih.vision.CameraDocumentIntelligenceEngine
import com.nosih.vision.DocumentIntelligenceResult
import com.nosih.vision.ReminderProposal
import com.nosih.voice.VoiceAccessibilityBridge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

/**
 * Audit trace for a single stage executed inside [LocalMultiModelOrchestrator].
 * Captures which specialized local model role handled the stage so the Main LLM is never
 * forced to perform OCR, ASR, TTS, embedding lookup, or fast intent triage.
 */
data class PipelineStageTrace(
    val role: SpecializedModelRole,
    val stageName: String,
    val succeeded: Boolean,
    val elapsedMs: Long,
    val detail: String,
)

/**
 * Transparent explanation record answering "why was this memory used?" for Feature Seven
 * (Conversational AI Companion).
 */
data class MemoryUsageExplanation(
    val query: String,
    val usedMemoryIds: List<Long>,
    val usedMemorySummaries: List<String>,
    val graphEntities: List<String>,
    val reasonSummary: String,
    val timestampMs: Long = System.currentTimeMillis(),
)

/**
 * End-to-end result of NOSIH's multi-stage local screenshot/document pipeline:
 * Screenshot -> Role 2/3 (Vision/OCR) -> Role 7 (Classification) -> Role 6 (Personal Memory Retrieval)
 * -> Role 1/8 (Local LLM + LoRA Reasoning) -> Reminder Tool Proposals -> Role 5 (Optional Spoken Summary).
 */
data class ScreenshotPipelineResult(
    val documentResult: DocumentIntelligenceResult,
    val classification: LocalIntentClassification,
    val reminderProposals: List<ReminderProposal>,
    val reasoningTurn: ModelTurn?,
    val memoryExplanation: MemoryUsageExplanation?,
    val spokenSummary: String?,
    val stages: List<PipelineStageTrace>,
)

/**
 * Result of a conversational turn processed through [LocalMultiModelOrchestrator.converse].
 */
data class CompanionTurnResult(
    val turn: ModelTurn,
    val classification: LocalIntentClassification,
    val routedRoles: List<SpecializedModelRole>,
    val memoryExplanation: MemoryUsageExplanation?,
    val spokenReply: String?,
    val stages: List<PipelineStageTrace>,
)

/**
 * NOSIH Multi-Model Local Orchestrator (Feature Three + Feature Seven + Strict Local-First).
 *
 * Routes workloads cleanly across all 8 specialized on-device model roles without forcing the
 * Main LLM to handle OCR, ASR, TTS, embeddings, or fast notification/intent triage:
 * 1. [SpecializedModelRole.MAIN_LLM] — Multi-turn conversation, reasoning, and tool planning.
 * 2. [SpecializedModelRole.VISION_VLM] — Visual Q&A and screen understanding via [CameraDocumentIntelligenceEngine].
 * 3. [SpecializedModelRole.OCR_ENGINE] — On-device ML Kit OCR extraction & PII scrubbing.
 * 4. [SpecializedModelRole.SPEECH_TO_TEXT] — Offline-first ASR (Sherpa-ONNX / Android OnDevice ASR).
 * 5. [SpecializedModelRole.TEXT_TO_SPEECH] — Multilingual local TTS & task summaries via [VoiceAccessibilityBridge].
 * 6. [SpecializedModelRole.EMBEDDING] — Hybrid FTS + 128-dim vector + 2-hop PKG retrieval via [HybridMemoryRetriever].
 * 7. [SpecializedModelRole.CLASSIFIER] — Sub-millisecond on-device triage via [LocalNotificationClassifier].
 * 8. [SpecializedModelRole.LORA_ADAPTER] — Nightly personalized NSL1 LoRA checkpoints tracked by [ModelRegistryManager].
 *
 * Enforces NOSIH's Strict Local-First Guarantee: operates in [NosihOperatingMode.FULLY_OFFLINE] by
 * default, performs zero silent fallback to cloud AI APIs, and returns clean, actionable errors
 * whenever internet access is requested while offline.
 */
class LocalMultiModelOrchestrator(
    private val mainLlmClient: ModelClient,
    private val modelRegistry: ModelRegistryManager,
    private val memoryRetriever: HybridMemoryRetriever? = null,
    private val visionEngine: CameraDocumentIntelligenceEngine? = null,
    private val voiceBridge: VoiceAccessibilityBridge? = null,
    private val privacyGuardian: PrivacyGuardian? = null,
) {
    private val historyLock = Any()
    private val conversationHistory = ArrayDeque<InputItem>()

    private val _lastMemoryExplanation = MutableStateFlow<MemoryUsageExplanation?>(null)
    val lastMemoryExplanation: StateFlow<MemoryUsageExplanation?> = _lastMemoryExplanation.asStateFlow()

    private val _lastPipelineStages = MutableStateFlow<List<PipelineStageTrace>>(emptyList())
    val lastPipelineStages: StateFlow<List<PipelineStageTrace>> = _lastPipelineStages.asStateFlow()

    /** Returns live readiness status for all 8 specialized local model roles. */
    fun inspectAllRoles(): List<SpecializedModelSlotStatus> = modelRegistry.inspectEcosystemStatus()

    /**
     * Resolves the ordered local roles required to handle [userInput] cleanly without misrouting
     * OCR, ASR, embeddings, or fast classification to the Main LLM.
     */
    fun planRolesForRequest(
        userInput: String,
        hasImageAttachment: Boolean = false,
        fromVoiceInput: Boolean = false,
        speakReply: Boolean = false,
    ): Pair<LocalIntentClassification, List<SpecializedModelRole>> {
        val classification = LocalNotificationClassifier.classifyUtterance(
            text = userInput,
            hasImageAttachment = hasImageAttachment,
        )
        val roles = linkedSetOf<SpecializedModelRole>()
        if (fromVoiceInput) roles += SpecializedModelRole.SPEECH_TO_TEXT
        roles += SpecializedModelRole.CLASSIFIER
        if (hasImageAttachment || classification.requiresVisionOrOcr) {
            roles += SpecializedModelRole.OCR_ENGINE
            roles += SpecializedModelRole.VISION_VLM
        }
        if (classification.requiresMemoryLookup && memoryRetriever != null) {
            roles += SpecializedModelRole.EMBEDDING
        }
        roles += SpecializedModelRole.MAIN_LLM
        if (hasActiveLoraAdapter()) {
            roles += SpecializedModelRole.LORA_ADAPTER
        }
        if (speakReply || voiceBridge?.voiceRepliesEnabled?.value == true) {
            roles += SpecializedModelRole.TEXT_TO_SPEECH
        }
        return classification to roles.toList()
    }

    /**
     * Verifies whether an internet or external AI request is permitted under the active
     * [NosihOperatingMode]. Throws a non-retryable [ModelException] with a clean user-facing
     * explanation if internet or cloud AI is requested while running in `FULLY_OFFLINE` mode.
     */
    fun enforceNetworkPolicy(
        requiresInternet: Boolean = false,
        requiresExternalAiApi: Boolean = false,
    ) {
        val guardian = resolvePrivacyGuardian()
        if (requiresExternalAiApi) {
            if (guardian != null) {
                val decision = guardian.checkOutboundAction(OutboundActionKind.EXTERNAL_AI_API)
                if (!decision.allowed) {
                    throw ModelException(
                        status = null,
                        message = decision.explanation,
                        code = LocalFirstGuard.OFFLINE_CLOUD_BLOCKED,
                        retryable = false,
                    )
                }
            } else {
                LocalFirstGuard.enforceExternalAiAllowed(baseUrl = null)
            }
        }
        if (requiresInternet) {
            if (guardian != null) {
                val decision = guardian.checkOutboundAction(OutboundActionKind.WEB_RETRIEVAL)
                if (!decision.allowed) {
                    throw ModelException(
                        status = null,
                        message = decision.explanation,
                        code = LocalFirstGuard.OFFLINE_WEB_BLOCKED,
                        retryable = false,
                    )
                }
            } else {
                LocalFirstGuard.enforceWebSearchAllowed(webSearchRequested = true)
            }
        }
    }

    /**
     * Executes NOSIH's multi-stage local visual pipeline:
     * 1. **Role 3 (OCR) + Role 2 (Vision VLM)**: Extracts text, dates, amounts, action items,
     *    and visual context locally via [CameraDocumentIntelligenceEngine], scrubbing PII and
     *    persisting encrypted nodes into Personal Memory.
     * 2. **Role 7 (Classifier)**: Classifies intent and reminder relevance locally.
     * 3. **Role 6 (Embedding / Hybrid Memory)**: Retrieves related personal memories & PKG context.
     * 4. **Role 1 + Role 8 (Main LLM + LoRA)**: Synthesizes grounded local reasoning and reminder
     *    tool proposals without ever sending raw pixels or OCR work to the Main LLM.
     * 5. **Role 5 (TTS)**: Optionally speaks a localized summary of the extracted reminders.
     */
    suspend fun executeScreenshotToReminderPipeline(
        bitmap: Bitmap,
        userPrompt: String = "Extract any deadlines or bills and propose reminders.",
        instructions: String = DEFAULT_PIPELINE_INSTRUCTIONS,
        tools: List<ToolSpec> = emptyList(),
        sourceLabel: String = "screenshot",
        autoPersistToMemory: Boolean = true,
        referenceDate: LocalDate = LocalDate.now(),
        speakSummary: Boolean = false,
        onTextDelta: (String) -> Unit = {},
    ): ScreenshotPipelineResult {
        val engine = requireNotNull(visionEngine) {
            "CameraDocumentIntelligenceEngine is not wired into LocalMultiModelOrchestrator."
        }
        val stages = mutableListOf<PipelineStageTrace>()

        // Stage 1: Dedicated Role 3 (OCR) + Role 2 (Vision VLM) + PII scrub + PKG memory persistence
        val tVision = System.currentTimeMillis()
        val docResult = engine.analyzeScreenshotWithVision(
            bitmap = bitmap,
            visionPrompt = userPrompt,
            sourceLabel = sourceLabel,
            autoPersistToMemory = autoPersistToMemory,
            referenceDate = referenceDate,
        )
        val visionMs = (System.currentTimeMillis() - tVision).coerceAtLeast(1L)
        stages += PipelineStageTrace(
            role = SpecializedModelRole.OCR_ENGINE,
            stageName = "On-Device OCR & Document Extraction",
            succeeded = docResult.ocrErrorMessage == null,
            elapsedMs = visionMs,
            detail = "category=${docResult.category.name}, deadlines=${docResult.deadlines.size}, amounts=${docResult.amounts.size}, proposals=${docResult.reminderProposals.size}",
        )
        val vlmSummary = docResult.visionSummary?.takeIf { it.isNotBlank() }
        if (vlmSummary != null) {
            stages += PipelineStageTrace(
                role = SpecializedModelRole.VISION_VLM,
                stageName = "On-Device Visual Context Q&A",
                succeeded = true,
                elapsedMs = visionMs,
                detail = vlmSummary.take(80),
            )
        }

        // Stage 2: Dedicated Role 7 (Local Classifier)
        val tClassify = System.currentTimeMillis()
        val classification = LocalNotificationClassifier.classifyUtterance(
            text = "$userPrompt\n${docResult.sanitizedText.take(240)}",
            hasImageAttachment = true,
        )
        stages += PipelineStageTrace(
            role = SpecializedModelRole.CLASSIFIER,
            stageName = "Local Intent & Reminder Triage",
            succeeded = true,
            elapsedMs = (System.currentTimeMillis() - tClassify).coerceAtLeast(1L),
            detail = "category=${classification.category.name}, reminder=${classification.requiresReminderTool}",
        )

        // Stage 3: Dedicated Role 6 (Hybrid Embedding + PKG Memory Retrieval)
        val retrievalQuery = buildString {
            append(userPrompt)
            if (docResult.title.isNotBlank()) append(' ').append(docResult.title)
        }.trim()
        val (retrieval, explanation) = retrieveMemoriesWithExplanation(retrievalQuery, stages)

        // Stage 4: Role 1 (Main LLM) + Role 8 (LoRA) reasoning over structured OCR output (NOT raw pixels)
        val structuredContext = buildString {
            appendLine("[NOSIH Vision/OCR Pipeline Output — Already Extracted Locally]")
            appendLine(docResult.toSummaryText())
            if (vlmSummary != null) {
                appendLine("Visual Context: $vlmSummary")
            }
            if (docResult.reminderProposals.isNotEmpty()) {
                appendLine("Ready-to-Confirm Reminder Proposals:")
                docResult.reminderProposals.forEach { p ->
                    appendLine("- ${p.title} (due ${p.dueIsoDate}${p.dueTimeText?.let { " $it" }.orEmpty()}, urgency=${p.urgency.name})")
                }
            }
            retrieval?.promptBlock?.takeIf { it.isNotBlank() }?.let { block ->
                appendLine()
                appendLine(block)
            }
        }.trim()

        val tReason = System.currentTimeMillis()
        val reasoningInput = listOf(
            InputItem.DeveloperText(structuredContext),
            InputItem.UserText(userPrompt),
        )
        val reasoningTurn = try {
            mainLlmClient.next(
                instructions = buildCompanionInstructions(instructions),
                input = reasoningInput,
                tools = tools,
                onTextDelta = onTextDelta,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        stages += PipelineStageTrace(
            role = SpecializedModelRole.MAIN_LLM,
            stageName = "Local Reasoning & Reminder Planning",
            succeeded = reasoningTurn != null,
            elapsedMs = (System.currentTimeMillis() - tReason).coerceAtLeast(1L),
            detail = if (reasoningTurn != null) "calls=${reasoningTurn.calls.size}, chars=${reasoningTurn.text?.length ?: 0}" else "fallback_to_structured_extraction",
        )
        if (hasActiveLoraAdapter()) {
            stages += PipelineStageTrace(
                role = SpecializedModelRole.LORA_ADAPTER,
                stageName = "Personalized NSL1 LoRA Adapter",
                succeeded = true,
                elapsedMs = 0L,
                detail = "nosih_lora_latest.nsl1 active",
            )
        }

        // Stage 5: Optional Role 5 (Multilingual Local TTS Summary)
        val spokenSummary = if (speakSummary && voiceBridge != null) {
            val tTts = System.currentTimeMillis()
            val detailText = if (docResult.reminderProposals.isNotEmpty()) {
                val first = docResult.reminderProposals.first()
                "${docResult.reminderProposals.size} reminder proposal(s) ready, starting with ${first.title} on ${first.dueIsoDate}."
            } else {
                docResult.toSummaryText().lineSequence().firstOrNull().orEmpty()
            }
            val spoken = voiceBridge.speakTaskSummary(
                taskGoal = "Screenshot analysis (${docResult.title})",
                status = "completed",
                stepsCompleted = stages.size,
                totalSteps = stages.size,
                outcomeDetail = detailText,
                forceSpeak = true,
            )
            stages += PipelineStageTrace(
                role = SpecializedModelRole.TEXT_TO_SPEECH,
                stageName = "Spoken Pipeline Summary",
                succeeded = true,
                elapsedMs = (System.currentTimeMillis() - tTts).coerceAtLeast(1L),
                detail = spoken.take(80),
            )
            spoken
        } else {
            null
        }

        _lastPipelineStages.value = stages.toList()
        return ScreenshotPipelineResult(
            documentResult = docResult,
            classification = classification,
            reminderProposals = docResult.reminderProposals,
            reasoningTurn = reasoningTurn,
            memoryExplanation = explanation,
            spokenSummary = spokenSummary,
            stages = stages.toList(),
        )
    }

    /**
     * Executes a multi-turn conversational companion exchange (Feature Seven):
     * - Enforces strict local-first / offline rules if [requiresInternet] is requested.
     * - Retains bounded multi-turn conversation history across follow-ups.
     * - Handles transparent "why was this memory used?" queries directly without hallucination.
     * - Routes classification (Role 7), memory retrieval (Role 6), Main LLM + LoRA (Roles 1 & 8),
     *   and optional multilingual TTS output (Role 5).
     */
    suspend fun converse(
        userText: String,
        instructions: String = DEFAULT_COMPANION_INSTRUCTIONS,
        tools: List<ToolSpec> = emptyList(),
        fromVoiceInput: Boolean = false,
        speakReply: Boolean = false,
        requiresInternet: Boolean = false,
        onTextDelta: (String) -> Unit = {},
    ): CompanionTurnResult {
        if (requiresInternet) {
            enforceNetworkPolicy(requiresInternet = true)
        }

        val stages = mutableListOf<PipelineStageTrace>()
        if (fromVoiceInput) {
            stages += PipelineStageTrace(
                role = SpecializedModelRole.SPEECH_TO_TEXT,
                stageName = "Local Speech-to-Text Input",
                succeeded = true,
                elapsedMs = 0L,
                detail = "locale=${voiceBridge?.selectedLanguage?.value?.code ?: "en-IN"}",
            )
        }

        val tClassify = System.currentTimeMillis()
        val (classification, plannedRoles) = planRolesForRequest(
            userInput = userText,
            hasImageAttachment = false,
            fromVoiceInput = fromVoiceInput,
            speakReply = speakReply,
        )
        stages += PipelineStageTrace(
            role = SpecializedModelRole.CLASSIFIER,
            stageName = "Local Utterance Classification",
            succeeded = true,
            elapsedMs = (System.currentTimeMillis() - tClassify).coerceAtLeast(1L),
            detail = "category=${classification.category.name}",
        )

        // Direct transparent explainability shortcut for "why was this memory used?" questions
        if (isMemoryExplainabilityQuestion(userText)) {
            val explanationText = explainLastMemoryUsage()
            onTextDelta(explanationText)
            val spoken = if (speakReply || voiceBridge?.voiceRepliesEnabled?.value == true) {
                voiceBridge?.speakMemoryExplanation(
                    reasons = _lastMemoryExplanation.value?.usedMemorySummaries ?: emptyList(),
                    forceSpeak = speakReply,
                )
            } else {
                null
            }
            appendHistoryTurn(userText, explanationText)
            voiceBridge?.recordVoiceTurn("user", userText)
            voiceBridge?.recordVoiceTurn("assistant", explanationText, memoryExplanation = explanationText)
            _lastPipelineStages.value = stages.toList()
            return CompanionTurnResult(
                turn = ModelTurn(text = explanationText, calls = emptyList(), usage = null),
                classification = classification,
                routedRoles = plannedRoles,
                memoryExplanation = _lastMemoryExplanation.value,
                spokenReply = spoken,
                stages = stages.toList(),
            )
        }

        val (retrieval, explanation) = if (classification.requiresMemoryLookup) {
            retrieveMemoriesWithExplanation(userText, stages)
        } else {
            null to _lastMemoryExplanation.value
        }

        val snapshotHistory = synchronized(historyLock) { conversationHistory.toList() }
        val turnInput = buildList {
            if (!retrieval?.promptBlock.isNullOrBlank()) {
                add(InputItem.DeveloperText(retrieval?.promptBlock.orEmpty()))
            }
            addAll(snapshotHistory)
            add(InputItem.UserText(userText))
        }

        val tLlm = System.currentTimeMillis()
        val turn = mainLlmClient.next(
            instructions = buildCompanionInstructions(instructions),
            input = turnInput,
            tools = tools,
            onTextDelta = onTextDelta,
        )
        stages += PipelineStageTrace(
            role = SpecializedModelRole.MAIN_LLM,
            stageName = "On-Device Conversational Reasoning",
            succeeded = true,
            elapsedMs = (System.currentTimeMillis() - tLlm).coerceAtLeast(1L),
            detail = "historyItems=${snapshotHistory.size}, calls=${turn.calls.size}",
        )

        val replyText = turn.text.orEmpty()
        appendHistoryTurn(userText, replyText)
        voiceBridge?.recordVoiceTurn("user", userText)
        if (replyText.isNotBlank()) {
            voiceBridge?.recordVoiceTurn("assistant", replyText, memoryExplanation = explanation?.reasonSummary)
        }

        val spokenReply = if ((speakReply || voiceBridge?.voiceRepliesEnabled?.value == true) && replyText.isNotBlank()) {
            val tTts = System.currentTimeMillis()
            voiceBridge?.speak(replyText, interruptCurrent = true, forceSpeak = speakReply)
            stages += PipelineStageTrace(
                role = SpecializedModelRole.TEXT_TO_SPEECH,
                stageName = "Multilingual Local Voice Reply",
                succeeded = true,
                elapsedMs = (System.currentTimeMillis() - tTts).coerceAtLeast(1L),
                detail = "locale=${voiceBridge?.selectedLanguage?.value?.code ?: "en-IN"}",
            )
            replyText
        } else {
            null
        }

        _lastPipelineStages.value = stages.toList()
        return CompanionTurnResult(
            turn = turn,
            classification = classification,
            routedRoles = plannedRoles,
            memoryExplanation = explanation,
            spokenReply = spokenReply,
            stages = stages.toList(),
        )
    }

    /**
     * Handles live voice barge-in interruption so the user can cut off a long spoken reply
     * and seamlessly issue a follow-up question while keeping conversational context intact.
     */
    fun handleVoiceInterruption(partialFollowUp: String? = null) {
        voiceBridge?.interruptForFollowUp(partialFollowUp)
    }

    /**
     * Returns a transparent, user-readable explanation of which personal memories and Knowledge
     * Graph entities were used for the latest orchestrated turn (or delegates to
     * [LocalOnDeviceModelClient.explainLastMemoryUsage] if available).
     */
    fun explainLastMemoryUsage(): String {
        val localExp = _lastMemoryExplanation.value
        if (localExp != null) return localExp.reasonSummary
        val clientExp = (mainLlmClient as? LocalOnDeviceModelClient)?.explainLastMemoryUsage()
        return clientExp ?: "No personal memories were used for the latest reply."
    }

    /** Clears retained conversational context for a fresh session. */
    fun resetConversation() {
        synchronized(historyLock) {
            conversationHistory.clear()
        }
        voiceBridge?.clearVoiceContext()
        _lastMemoryExplanation.value = null
    }

    private suspend fun retrieveMemoriesWithExplanation(
        query: String,
        stages: MutableList<PipelineStageTrace>,
    ): Pair<HybridRetrievalResult?, MemoryUsageExplanation?> {
        val retriever = memoryRetriever ?: return null to null
        if (query.isBlank()) return null to null
        val t0 = System.currentTimeMillis()
        val result = try {
            retriever.retrieve(query, limit = 6)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        val elapsedMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
        if (result == null) {
            stages += PipelineStageTrace(
                role = SpecializedModelRole.EMBEDDING,
                stageName = "Hybrid Embedding + PKG Memory Retrieval",
                succeeded = false,
                elapsedMs = elapsedMs,
                detail = "retrieval_error",
            )
            return null to null
        }

        val memIds = result.memories.map { it.id }
        val memSummaries = result.memories.map { it.text.take(100) }
        val entities = (result.neighborhood.seedNodes + result.neighborhood.relatedNodes)
            .map { it.label }
            .distinct()
            .take(6)

        val explanation = if (memIds.isNotEmpty() || entities.isNotEmpty()) {
            val reason = buildString {
                append("Used ")
                append(memIds.size)
                append(" on-device personal memory item(s)")
                if (entities.isNotEmpty()) {
                    append(" and ")
                    append(entities.size)
                    append(" Knowledge Graph entity/entities (")
                    append(entities.joinToString(", "))
                    append(")")
                }
                append(" matched to \"")
                append(query.take(64))
                append("\" via local FTS + 128-dim embeddings.")
            }
            MemoryUsageExplanation(
                query = query,
                usedMemoryIds = memIds,
                usedMemorySummaries = memSummaries,
                graphEntities = entities,
                reasonSummary = reason,
            ).also { _lastMemoryExplanation.value = it }
        } else {
            null
        }

        stages += PipelineStageTrace(
            role = SpecializedModelRole.EMBEDDING,
            stageName = "Hybrid Embedding + PKG Memory Retrieval",
            succeeded = true,
            elapsedMs = elapsedMs,
            detail = "memories=${memIds.size}, kgEntities=${entities.size}",
        )
        return result to explanation
    }

    private fun buildCompanionInstructions(baseInstructions: String): String {
        val langDirective = voiceBridge?.toPromptLanguageDirective().orEmpty()
        if (langDirective.isBlank()) return baseInstructions
        return "$baseInstructions\n\n$langDirective"
    }

    private fun appendHistoryTurn(userText: String, assistantText: String) {
        synchronized(historyLock) {
            conversationHistory.addLast(InputItem.UserText(userText))
            if (assistantText.isNotBlank()) {
                conversationHistory.addLast(InputItem.AssistantText(assistantText))
            }
            while (conversationHistory.size > MAX_HISTORY_ITEMS) {
                conversationHistory.removeFirst()
            }
        }
    }

    private fun hasActiveLoraAdapter(): Boolean =
        runCatching { modelRegistry.listAdapterSnapshots().any { it.isCurrentLatest } }.getOrDefault(false)

    private fun resolvePrivacyGuardian(): PrivacyGuardian? =
        privacyGuardian ?: if (NosihRuntime.isReady) NosihRuntime.privacyGuardian else null

    private fun isMemoryExplainabilityQuestion(text: String): Boolean {
        val lower = text.lowercase()
        return listOf(
            "why was this memory used",
            "why did you use that memory",
            "which memory did you use",
            "what memory did you use",
            "why did you remember",
            "memory explain",
            "enda memory use",
            "kaunsi memory use",
        ).any { it in lower }
    }

    companion object {
        private const val MAX_HISTORY_ITEMS = 16

        private const val DEFAULT_COMPANION_INSTRUCTIONS =
            "You are NOSIH, a private local-first Personal Intelligence companion running fully on-device. " +
                "Be concise, natural, multilingual (English, Tamil-English/Tanglish, Hindi-English/Hinglish), " +
                "and transparent about personal memories used."

        private const val DEFAULT_PIPELINE_INSTRUCTIONS =
            "You are NOSIH's local reasoning coordinator. Use the pre-extracted OCR/Vision facts, " +
                "deadlines, amounts, and personal memories to summarize actionable next steps and confirm reminders."
    }
}
