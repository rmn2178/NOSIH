/**
 * Offline proactive personal briefing synthesizer combining authorized local calendar, memory, notification, and sensor signals into daily summaries.
 */
package com.nosih.agent

import com.nosih.context.ContextIntelligenceEngine
import com.nosih.evolution.NightEvolutionEngine
import com.nosih.kg.SqliteKnowledgeGraphStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

data class PersonalBriefing(
    val greeting: String,
    val phaseLabel: String,
    val commitments: List<String>,
    val activeTopics: List<String>,
    val frequentContacts: List<String>,
    val kgHighlights: List<String>,
    val lastNightEvolutionLine: String,
    val plainText: String,
)

/**
 * NOSIH Offline Proactive Personal Briefing Engine.
 * Synthesizes a personalized daily briefing from authorized local signals (ContextIntelligenceEngine,
 * Personal Knowledge Graph, open commitments, and the latest Night Evolution run) with zero cloud traffic.
 */
class ProactiveBriefingEngine(
    private val contextEngine: ContextIntelligenceEngine,
    private val kgStore: SqliteKnowledgeGraphStore,
    private val evolutionEngine: NightEvolutionEngine,
) {
    suspend fun generateBriefing(): PersonalBriefing = withContext(Dispatchers.IO) {
        val snap = contextEngine.captureSnapshot()
        val topNodes = kgStore.listAllNodes(limit = 5)
        val lastRun = evolutionEngine.recentRuns(limit = 1).firstOrNull()

        val greeting = when (snap.timePhase) {
            "morning" -> "Good morning — here is your private NOSIH briefing"
            "afternoon" -> "Good afternoon — your on-device context snapshot"
            "evening" -> "Good evening — today's personal intelligence wrap-up"
            else -> "Good night — ready for overnight memory evolution"
        }

        val kgHighlights = topNodes.map { node ->
            val summarySuffix = node.summary.takeIf { it.isNotBlank() }?.let { ": ${it.take(80)}" }.orEmpty()
            "${node.label} (${node.nodeType.wire}, strength ${String.format(Locale.US, "%.1f", node.strength)})$summarySuffix"
        }

        val lastEvoLine = if (lastRun != null) {
            val lossPart = if (lastRun.initialLoss != null && lastRun.finalLoss != null) {
                "LoRA loss ${String.format(Locale.US, "%.3f", lastRun.initialLoss)}→${String.format(Locale.US, "%.3f", lastRun.finalLoss)}"
            } else {
                "KG consolidation"
            }
            "Last Night Evolution: ${lastRun.status} ($lossPart, Recall@5 ${(lastRun.evalRecallScore * 100).toInt()}%)"
        } else {
            "Night Evolution scheduled automatically while charging and idle."
        }

        val text = buildString {
            appendLine(greeting)
            appendLine("Time & Power: ${snap.localDateTimeLabel} · ${snap.chargingState}")
            if (snap.activeCommitments.isNotEmpty()) {
                appendLine()
                appendLine("Open Commitments:")
                snap.activeCommitments.forEach { appendLine("• $it") }
            }
            if (snap.topTopics.isNotEmpty()) {
                appendLine()
                appendLine("Active Topics: ${snap.topTopics.joinToString(", ")}")
            }
            if (snap.frequentContacts.isNotEmpty()) {
                appendLine("Frequent Contacts: ${snap.frequentContacts.joinToString(", ")}")
            }
            if (kgHighlights.isNotEmpty()) {
                appendLine()
                appendLine("Top Knowledge Graph Entities:")
                kgHighlights.forEach { appendLine("• $it") }
            }
            appendLine()
            appendLine(lastEvoLine)
        }.trim()

        PersonalBriefing(
            greeting = greeting,
            phaseLabel = snap.timePhase,
            commitments = snap.activeCommitments,
            activeTopics = snap.topTopics,
            frequentContacts = snap.frequentContacts,
            kgHighlights = kgHighlights,
            lastNightEvolutionLine = lastEvoLine,
            plainText = text,
        )
    }
}
