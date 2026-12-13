package com.nosih.evolution

import com.nosih.kg.KgNode
import com.nosih.memory.Confidence
import com.nosih.memory.Memory
import com.nosih.privacy.PrivacyGuardian

/** Feature 4 Stage 1 approved on-device personalization signal categories. */
enum class TrainingSignalType(val wire: String) {
    /** User explicitly edited or corrected an AI draft/response. */
    USER_CORRECTION("user_correction"),

    /** User accepted/picked one of NOSIH's suggested replies or actions. */
    CHOSEN_SUGGESTION("chosen_suggestion"),

    /** Explicit tone/style preference (e.g., concise executive vs warm conversational). */
    TONE_PREFERENCE("tone_preference"),

    /** Language/code-switching preference (e.g., English, Tamil-English/Tanglish). */
    LANGUAGE_PREFERENCE("language_preference"),

    /** Approved multi-step workflow trajectory verified by the user. */
    APPROVED_TRAJECTORY("approved_trajectory"),
}

/**
 * A user-approved training signal collected during daytime usage for Feature 4 Stage 1
 * (Collect Approved Training Signals) before Stage 2 PII scrubbing and dataset formatting.
 */
data class ApprovedTrainingSignal(
    val type: TrainingSignalType,
    val prompt: String,
    val preferredResponse: String,
    val rejectedResponse: String? = null,
    val approved: Boolean = true,
)

/**
 * Feature 4 Stage 3 selection result identifying the compatible specialized on-device base model
 * and trainable LoRA target modules for the current handset's RAM and staged weight layout.
 */
data class CompatibleModelSelection(
    val modelId: String,
    val architecture: String,
    val targetModules: List<String>,
    val quantizationLabel: String,
    val requiresPretrainedWeights: Boolean,
    val reason: String,
)

/** A single supervised instruction-tuning sample ready for NosihFineTuner. */
data class NightTrainingSample(
    val prompt: String,
    val completion: String,
    val sourceKind: String,
)

/** Tokenized training batch matching NosihFineTuner's exact native JNI layout. */
data class TokenizedBatch(
    val inputIds: IntArray,
    val attentionMask: FloatArray,
    val labels: IntArray,
    val batchSize: Int,
    val sequenceLength: Int,
    val sampleCount: Int,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is TokenizedBatch) return false
        return inputIds.contentEquals(other.inputIds) &&
            attentionMask.contentEquals(other.attentionMask) &&
            labels.contentEquals(other.labels) &&
            batchSize == other.batchSize &&
            sequenceLength == other.sequenceLength &&
            sampleCount == other.sampleCount
    }

    override fun hashCode(): Int {
        var result = inputIds.contentHashCode()
        result = 31 * result + attentionMask.contentHashCode()
        result = 31 * result + labels.contentHashCode()
        result = 31 * result + batchSize
        result = 31 * result + sequenceLength
        result = 31 * result + sampleCount
        return result
    }
}

/**
 * Builds privacy-scrubbed, deterministic overnight fine-tuning datasets from confirmed
 * personal memories, Knowledge Graph entities, and encrypted user preferences.
 */
object NightDatasetBuilder {
    const val IGNORE_INDEX = -100
    const val PAD_TOKEN_ID = 0
    const val BOS_TOKEN_ID = 1
    const val EOS_TOKEN_ID = 2

    private val WHITESPACE_REGEX = Regex("\\s+")

    // Defense-in-depth PII / credential patterns beyond MemorySecrets (UPI VPAs, IFSC, emails,
    // Indian/international phone numbers, JWTs, PEM blocks, and raw Bearer/Basic auth headers).
    private val EMAIL_REGEX = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val UPI_VPA_REGEX = Regex(
        """\b[A-Za-z0-9._-]{2,}@(okaxis|okhdfcbank|okicici|oksbi|ybl|ibl|axl|upi|paytm|apl|fbl|icici|sbi|hdfcbank|axisbank|kotak|jupiteraxis|waicici|wahdfcbank)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val IFSC_REGEX = Regex("""\b[A-Z]{4}0[A-Z0-9]{6}\b""")
    private val PHONE_REGEX = Regex("""(?:\+?\d{1,3}[\s-]?)?(?:\(?\d{3,5}\)?[\s-]?)?\b[6-9]\d{9}\b|\+\d{1,3}[\s-]?\d{8,12}\b""")
    private val JWT_REGEX = Regex("""\beyJ[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\b""")
    private val PEM_PRIVATE_KEY_REGEX = Regex("-----BEGIN [A-Z ]*PRIVATE KEY-----", RegexOption.IGNORE_CASE)
    private val BEARER_TOKEN_REGEX = Regex("""\b(?:Bearer|Basic)\s+[A-Za-z0-9._~+/=-]{12,}\b""", RegexOption.IGNORE_CASE)

    /**
     * Defense-in-depth check ensuring no raw PII, financial identifiers, UPI VPAs, phone numbers,
     * emails, or credentials leak into on-device LoRA training batches.
     */
    fun isCleanForLoraTraining(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        if (PrivacyGuardian.sanitizeForTraining(trimmed) == null) return false
        if (EMAIL_REGEX.containsMatchIn(trimmed)) return false
        if (UPI_VPA_REGEX.containsMatchIn(trimmed)) return false
        if (IFSC_REGEX.containsMatchIn(trimmed)) return false
        if (PHONE_REGEX.containsMatchIn(trimmed)) return false
        if (JWT_REGEX.containsMatchIn(trimmed)) return false
        if (PEM_PRIVATE_KEY_REGEX.containsMatchIn(trimmed)) return false
        if (BEARER_TOKEN_REGEX.containsMatchIn(trimmed)) return false
        return true
    }

    /** Sanitizes text strictly for LoRA training, returning `null` if any secret or PII pattern matches. */
    fun sanitizeStrictForTraining(text: String): String? {
        val baseClean = PrivacyGuardian.sanitizeForTraining(text) ?: return null
        return if (isCleanForLoraTraining(baseClean)) baseClean else null
    }

    /**
     * Feature 4 Stage 3 — Selects the compatible specialized base model and attention LoRA target
     * modules for on-device fine-tuning based on available memory and staged base weights.
     */
    fun selectCompatibleBaseModel(
        availableRamMb: Long,
        hasPretrainedBaseWeights: Boolean,
        activeModelId: String? = null,
    ): CompatibleModelSelection {
        val attentionModules = listOf("q_proj", "k_proj", "v_proj", "o_proj")
        val normalizedId = activeModelId?.trim().orEmpty()
        return when {
            hasPretrainedBaseWeights && normalizedId.isNotEmpty() -> CompatibleModelSelection(
                modelId = normalizedId,
                architecture = if (normalizedId.contains("qwen", ignoreCase = true)) "qwen2" else "gemma3_text",
                targetModules = attentionModules,
                quantizationLabel = "Frozen Safetensors Base + FP32 LoRA Adapter",
                requiresPretrainedWeights = true,
                reason = "Staged pretrained base weights matched active model $normalizedId.",
            )
            hasPretrainedBaseWeights && (availableRamMb == 0L || availableRamMb >= 3_072L) -> CompatibleModelSelection(
                modelId = "gemma-3-1b-it-local",
                architecture = "gemma3_text",
                targetModules = attentionModules,
                quantizationLabel = "Frozen Safetensors Base + FP32 LoRA Adapter",
                requiresPretrainedWeights = true,
                reason = "Pretrained base weights staged with sufficient RAM (${availableRamMb}MB free).",
            )
            hasPretrainedBaseWeights -> CompatibleModelSelection(
                modelId = "qwen2.5-0.5b-instruct-local",
                architecture = "qwen2",
                targetModules = attentionModules,
                quantizationLabel = "Frozen Compact Base + Rank-4 LoRA Adapter",
                requiresPretrainedWeights = true,
                reason = "Selected compact specialized base model for constrained RAM (${availableRamMb}MB free).",
            )
            else -> CompatibleModelSelection(
                modelId = "bootstrap-tiny-gemma3",
                architecture = "gemma3_text",
                targetModules = attentionModules,
                quantizationLabel = "Frozen Bootstrap Tiny-Gemma-3 + NSL1 LoRA Adapter",
                requiresPretrainedWeights = false,
                reason = "Pretrained safetensors not staged; using deterministic frozen Tiny-Gemma-3 base.",
            )
        }
    }

    /**
     * Feature 4 Stages 1–2: Collects approved training signals (user corrections, chosen suggestions,
     * tone/language preferences, confirmed memories, KG facts, and encrypted profile entries),
     * scrubs all PII/credentials, deduplicates, and formats structured instruction-tuning pairs.
     */
    fun buildSamples(
        memories: List<Memory>,
        kgNodes: List<KgNode>,
        decryptedProfile: Map<String, String>,
        maxSamples: Int = 32,
        approvedSignals: List<ApprovedTrainingSignal> = emptyList(),
    ): List<NightTrainingSample> {
        if (maxSamples <= 0) return emptyList()
        val samples = mutableListOf<NightTrainingSample>()
        val seenKeys = HashSet<String>()

        fun addUnique(prompt: String, completion: String, sourceKind: String): Boolean {
            val dedupKey = "${prompt.lowercase()}|${completion.lowercase()}"
            if (!seenKeys.add(dedupKey)) return false
            samples += NightTrainingSample(prompt = prompt, completion = completion, sourceKind = sourceKind)
            return samples.size >= maxSamples
        }

        // 0. Explicit user-approved Stage 1 signals (corrections, chosen suggestions, tone/language prefs)
        for (signal in approvedSignals.filter { it.approved }) {
            val safePrompt = sanitizeStrictForTraining(signal.prompt) ?: continue
            val safePreferred = sanitizeStrictForTraining(signal.preferredResponse) ?: continue
            val formattedPrompt = when (signal.type) {
                TrainingSignalType.USER_CORRECTION -> "<|user|>Respond in my corrected style to: $safePrompt<|assistant|>"
                TrainingSignalType.CHOSEN_SUGGESTION -> "<|user|>$safePrompt<|assistant|>"
                TrainingSignalType.TONE_PREFERENCE -> "<|user|>Apply my preferred tone for: $safePrompt<|assistant|>"
                TrainingSignalType.LANGUAGE_PREFERENCE -> "<|user|>Reply in my preferred language for: $safePrompt<|assistant|>"
                TrainingSignalType.APPROVED_TRAJECTORY -> "<|user|>Execute my preferred workflow: $safePrompt<|assistant|>"
            }
            if (addUnique(formattedPrompt, safePreferred, "signal:${signal.type.wire}")) {
                return samples
            }
        }

        // 1. Confirmed (SURE) personal memories — strictly scrubbed via PrivacyGuardian + PII filter
        for (mem in memories.filter { it.confidence == Confidence.SURE }) {
            val safeText = sanitizeStrictForTraining(mem.text) ?: continue
            val question = when (mem.kind.wire) {
                "me" -> "What should NOSIH remember about me?"
                "person" -> "What do I know about people in my personal circle?"
                "place" -> "Which places are relevant to me?"
                "habit" -> "What are my personal habits and preferences?"
                "todo" -> "What commitments or tasks am I tracking?"
                "app_tip" -> "How do I prefer to use my smartphone apps?"
                else -> "Recall my personal context."
            }
            if (addUnique("<|user|>$question<|assistant|>", safeText, "memory:${mem.kind.wire}")) {
                return samples
            }
        }

        // 2. High-strength Personal Knowledge Graph nodes (scrub both label AND summary!)
        for (node in kgNodes.sortedByDescending { it.strength }) {
            val safeLabel = sanitizeStrictForTraining(node.label) ?: continue
            val rawSummary = "${safeLabel}: ${node.summary}".trim()
            val safeSummary = sanitizeStrictForTraining(rawSummary) ?: continue
            if (addUnique(
                    "<|user|>Summarize what NOSIH knows about $safeLabel.<|assistant|>",
                    safeSummary,
                    "kg:${node.nodeType.wire}",
                )
            ) {
                return samples
            }
        }

        // 3. Encrypted user profile preferences (tone, language, brevity)
        for ((key, value) in decryptedProfile) {
            val cleanKey = key.trim().takeIf { it.isNotEmpty() && com.nosih.memory.MemorySecrets.isSafeForTraining(it) } ?: continue
            val safeVal = sanitizeStrictForTraining("$cleanKey = $value") ?: continue
            if (addUnique(
                    "<|user|>How should NOSIH personalize $cleanKey for me?<|assistant|>",
                    safeVal,
                    "profile:$cleanKey",
                )
            ) {
                return samples
            }
        }

        return samples
    }

    /**
     * Converts text samples into fixed-length causal LM token batches with `-100` label masking
     * on prompt tokens and padding tokens so LoRA gradients only optimize personalized assistant completions.
     * Uses deterministic vocab-bounded token hashing when no external BPE tokenizer file is loaded.
     */
    fun tokenizeBatch(
        samples: List<NightTrainingSample>,
        sequenceLength: Int = 64,
        vocabSize: Int = 256,
    ): List<TokenizedBatch> {
        require(sequenceLength >= 8) { "sequenceLength must be >= 8" }
        require(vocabSize >= 32) { "vocabSize must be >= 32" }

        return samples
            .filter { it.completion.isNotBlank() }
            .map { sample ->
                val promptTokens = encodeDeterministic(sample.prompt, vocabSize)
                val completionTokens = encodeDeterministic(sample.completion, vocabSize)

                val inputIds = IntArray(sequenceLength) { PAD_TOKEN_ID }
                val attentionMask = FloatArray(sequenceLength) { 0f }
                val labels = IntArray(sequenceLength) { IGNORE_INDEX }

                var pos = 0
                inputIds[pos] = BOS_TOKEN_ID
                attentionMask[pos] = 1f
                labels[pos] = IGNORE_INDEX
                pos++

                val maxPrompt = (sequenceLength / 2).coerceAtLeast(4)
                for (tok in promptTokens.take(maxPrompt)) {
                    if (pos >= sequenceLength - 2) break
                    inputIds[pos] = tok
                    attentionMask[pos] = 1f
                    labels[pos] = IGNORE_INDEX
                    pos++
                }

                for (tok in completionTokens) {
                    if (pos >= sequenceLength - 1) break
                    inputIds[pos] = tok
                    attentionMask[pos] = 1f
                    labels[pos] = tok
                    pos++
                }

                if (pos < sequenceLength) {
                    inputIds[pos] = EOS_TOKEN_ID
                    attentionMask[pos] = 1f
                    labels[pos] = EOS_TOKEN_ID
                }

                TokenizedBatch(
                    inputIds = inputIds,
                    attentionMask = attentionMask,
                    labels = labels,
                    batchSize = 1,
                    sequenceLength = sequenceLength,
                    sampleCount = 1,
                )
            }
    }

    fun encodeDeterministic(text: String, vocabSize: Int): List<Int> {
        require(vocabSize >= 32) { "vocabSize must be >= 32" }
        val reserved = 4
        val usable = (vocabSize - reserved).coerceAtLeast(16)
        val out = mutableListOf<Int>()
        for (word in text.trim().split(WHITESPACE_REGEX).filter { it.isNotEmpty() }) {
            var h = 2166136261u
            for (ch in word.lowercase()) {
                h = h xor ch.code.toUInt()
                h *= 16777619u
            }
            out += reserved + ((h % usable.toUInt()).toInt())
        }
        return out
    }
}
