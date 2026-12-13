/**
 * Continuous on-device evaluation engine measuring hybrid memory Recall@5, PII hygiene, and holdout quality gates during Night Evolution.
 */
package com.nosih.evolution

import com.nosih.kg.HybridMemoryRetriever
import com.nosih.memory.Memory
import com.nosih.memory.MemorySecrets
import kotlin.math.exp

data class EvolutionEvalReport(
    val recallAt5: Float,
    val privacyCleanRate: Float,
    val loraLossImprovement: Float?,
    val evaluatedQueries: Int,
    val holdoutImproved: Boolean? = null,
    val perplexityBefore: Float? = null,
    val perplexityAfter: Float? = null,
    val valLossDelta: Float? = null,
    val regressionChecksPassed: Boolean = true,
    val safetyChecksPassed: Boolean = true,
    val promotionRecommended: Boolean = true,
)

/**
 * Step 7 of the NOSIH lifecycle (Continuous Evaluation):
 * Measures local memory retrieval accuracy (Recall@5), PII/secret hygiene (must stay 100%),
 * and LoRA training / holdout validation loss reduction after each Night Evolution cycle.
 */
class EvolutionEvaluator(private val retriever: HybridMemoryRetriever) {

    suspend fun evaluate(
        memories: List<Memory>,
        initialLoss: Float?,
        finalLoss: Float?,
        valLossBefore: Float? = null,
        valLossAfter: Float? = null,
    ): EvolutionEvalReport {
        val pplBefore = safePerplexity(valLossBefore ?: initialLoss)
        val pplAfter = safePerplexity(valLossAfter ?: finalLoss)
        val improved = computeHoldoutImproved(valLossBefore, valLossAfter)
        val holdoutDelta = lossDelta(valLossBefore, valLossAfter)
        val noValRegression = when {
            valLossBefore == null || valLossAfter == null -> true
            !valLossBefore.isFinite() || !valLossAfter.isFinite() -> false
            else -> valLossAfter <= valLossBefore * MAX_ALLOWED_REGRESSION_RATIO
        }

        val sample = memories.take(10)
        if (sample.isEmpty()) {
            return EvolutionEvalReport(
                recallAt5 = 1.0f,
                privacyCleanRate = 1.0f,
                loraLossImprovement = lossDelta(initialLoss, finalLoss),
                evaluatedQueries = 0,
                holdoutImproved = improved,
                perplexityBefore = pplBefore,
                perplexityAfter = pplAfter,
                valLossDelta = holdoutDelta,
                regressionChecksPassed = noValRegression,
                safetyChecksPassed = true,
                promotionRecommended = noValRegression,
            )
        }

        var hits = 0
        var cleanCount = 0
        for (mem in sample) {
            if (MemorySecrets.isSafeForTraining(mem.text) && NightDatasetBuilder.isCleanForLoraTraining(mem.text)) {
                cleanCount++
            }
            val probe = mem.text
                .split(TOKEN_SPLIT_REGEX)
                .filter { it.length >= 3 }
                .take(4)
                .joinToString(" ")
                .ifBlank { mem.text.trim().take(24) }
            if (probe.isBlank()) {
                hits++
                continue
            }
            val retrieved = retriever.retrieve(probe, limit = 5).memories
            if (retrieved.any { it.id == mem.id }) hits++
        }

        val recall = hits.toFloat() / sample.size.toFloat()
        val privacyRate = cleanCount.toFloat() / sample.size.toFloat()
        val safetyOk = privacyRate >= 1.0f
        val regressionOk = noValRegression && recall >= MIN_RECALL_SAFETY_FLOOR
        return EvolutionEvalReport(
            recallAt5 = recall,
            privacyCleanRate = privacyRate,
            loraLossImprovement = lossDelta(initialLoss, finalLoss),
            evaluatedQueries = sample.size,
            holdoutImproved = improved,
            perplexityBefore = pplBefore,
            perplexityAfter = pplAfter,
            valLossDelta = holdoutDelta,
            regressionChecksPassed = regressionOk,
            safetyChecksPassed = safetyOk,
            promotionRecommended = safetyOk && regressionOk,
        )
    }

    private fun lossDelta(initialLoss: Float?, finalLoss: Float?): Float? {
        if (initialLoss == null || finalLoss == null) return null
        if (!initialLoss.isFinite() || !finalLoss.isFinite()) return null
        return initialLoss - finalLoss
    }

    private fun computeHoldoutImproved(before: Float?, after: Float?): Boolean? {
        if (before == null || after == null) return null
        if (!before.isFinite() || !after.isFinite()) return false
        return after < before
    }

    private fun safePerplexity(loss: Float?): Float? {
        if (loss == null || !loss.isFinite()) return null
        return exp(loss.coerceIn(0f, 20f).toDouble()).toFloat()
    }

    companion object {
        private const val MAX_ALLOWED_REGRESSION_RATIO = 1.01f
        private const val MIN_RECALL_SAFETY_FLOOR = 0.50f
        private val TOKEN_SPLIT_REGEX = Regex("[^\\p{L}\\p{N}]+")
    }
}
