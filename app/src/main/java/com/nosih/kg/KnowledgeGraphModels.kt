/**
 * Data models for NOSIH's Personal Knowledge Graph nodes, weighted edges, extracted triples,
 * memory tiers, multi-hop neighborhoods, and retrieval provenance/explainability.
 */
package com.nosih.kg

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class KgNodeType(val wire: String) {
    PERSON("person"),
    PLACE("place"),
    PROJECT("project"),
    COMMITMENT("commitment"),
    PREFERENCE("preference"),
    EVENT("event"),
    APP("app"),
    TOPIC("topic"),
    ;

    companion object {
        fun fromWire(value: String): KgNodeType =
            entries.firstOrNull { it.wire.equals(value, ignoreCase = true) } ?: TOPIC
    }
}

enum class MemoryTier(val wire: String) {
    EPISODIC("EPISODIC"),
    SEMANTIC("SEMANTIC"),
    TEMPORAL("TEMPORAL"),
    PREFERENCE("PREFERENCE"),
    ;

    companion object {
        fun fromWire(value: String): MemoryTier =
            entries.firstOrNull { it.wire.equals(value, ignoreCase = true) } ?: SEMANTIC
    }
}

data class KgNode(
    val id: Long,
    val canonicalKey: String,
    val label: String,
    val nodeType: KgNodeType,
    val summary: String,
    val strength: Float,
    val sourceTag: String,
    val createdAt: Long,
    val updatedAt: Long,
    val lastRecalledAt: Long,
)

data class KgEdge(
    val id: Long,
    val fromNodeId: Long,
    val toNodeId: Long,
    val relation: String,
    val weight: Float,
    val evidenceMemoryId: Long?,
    val createdAt: Long,
    val updatedAt: Long,
)

/**
 * Result of a bounded multi-hop BFS traversal over NOSIH's Personal Knowledge Graph.
 *
 * [hopDistances] maps each discovered node ID to its minimum hop depth from a seed node (0 = seed, 1 = 1-hop, etc.),
 * and [edgeHops] maps each discovered edge ID to the 1-indexed hop at which it was traversed.
 */
data class KgNeighborhood(
    val seedNodes: List<KgNode>,
    val relatedNodes: List<KgNode>,
    val edges: List<KgEdge>,
    val hopDistances: Map<Long, Int> = emptyMap(),
    val edgeHops: Map<Long, Int> = emptyMap(),
) {
    fun toPromptContext(maxFacts: Int = 8): String {
        val safeMax = maxFacts.coerceAtLeast(0)
        if (safeMax == 0 || (seedNodes.isEmpty() && edges.isEmpty())) return ""
        val byId = (seedNodes + relatedNodes).associateBy { it.id }
        val lines = mutableListOf<String>()
        for (edge in edges.sortedByDescending { if (it.weight.isFinite()) it.weight else 0f }.take(safeMax)) {
            val from = byId[edge.fromNodeId] ?: continue
            val to = byId[edge.toNodeId] ?: continue
            val hop = edgeHops[edge.id]
            val hopSuffix = if (hop != null && hop > 0) " [${hop}-hop]" else ""
            lines += "- ${from.label} (${from.nodeType.wire}) --[${edge.relation}]--> ${to.label} (${to.nodeType.wire})$hopSuffix"
        }
        if (lines.isEmpty()) {
            for (node in seedNodes.take(safeMax)) {
                val detail = if (node.summary.isNotBlank()) ": ${node.summary}" else ""
                lines += "- ${node.label} (${node.nodeType.wire})$detail"
            }
        }
        return lines.joinToString("\n")
    }
}

/**
 * Vector similarity match returned by [SqliteKnowledgeGraphStore.vectorMatches], separating raw
 * cosine similarity from salience-weighted ranking score for transparent provenance reporting.
 */
data class VectorMatch(
    val memoryId: Long,
    val rawCosine: Float,
    val weightedScore: Float,
)

/**
 * Provenance and explainability metadata for a single retrieved memory (NOSIH Section 9).
 * Enables NOSIH to answer "why was this memory used?" with exact source channel/origin,
 * timestamps, retrieval channel ranks/scores (FTS4 vs. 128-dim Vector vs. KG hop), and a
 * human-readable explanation.
 */
data class MemoryProvenance(
    val memoryId: Long,
    val sourceChannel: String,
    val conversationId: Long?,
    val createdAt: Long,
    val updatedAt: Long,
    val ftsRank: Int? = null,
    val ftsScore: Double = 0.0,
    val vectorRank: Int? = null,
    val vectorSimilarity: Float? = null,
    val vectorScore: Double = 0.0,
    val kgHopDepth: Int? = null,
    val kgEdgeBoost: Double = 0.0,
    val kgRelations: List<String> = emptyList(),
    val totalScore: Double = 0.0,
    val reason: String = "",
) {
    /** Compact one-line provenance tag suitable for prompt grounding without inflating token budgets. */
    fun toCompactTag(): String {
        val signals = mutableListOf<String>()
        if (ftsRank != null) signals += "FTS#$ftsRank"
        if (vectorRank != null) {
            val simStr = vectorSimilarity?.takeIf { it.isFinite() }?.let { String.format(Locale.US, "%.2f", it) }
            signals += if (simStr != null) "Vec#$vectorRank($simStr)" else "Vec#$vectorRank"
        }
        if (kgHopDepth != null) {
            val relPart = kgRelations.take(2).joinToString(",").takeIf { it.isNotEmpty() }?.let { ":$it" }.orEmpty()
            signals += "KG-${kgHopDepth}hop$relPart"
        }
        val dateStr = formatTimestamp(updatedAt)
        val signalStr = if (signals.isEmpty()) "RRF" else signals.joinToString("+")
        return "src=$sourceChannel, updated=$dateStr, via=$signalStr"
    }

    companion object {
        private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)

        fun formatTimestamp(epochMs: Long): String = runCatching {
            if (epochMs <= 0L) "unknown"
            else Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).format(DATE_FMT)
        }.getOrDefault("unknown")
    }
}

data class KgStats(
    val nodeCount: Int,
    val edgeCount: Int,
    val vectorCount: Int,
    val topicCount: Int,
    val contactCount: Int,
)

/** A structured (subject, relation, object) triple extracted locally from personal memories. */
data class ExtractedTriple(
    val subjectLabel: String,
    val subjectType: KgNodeType,
    val relation: String,
    val objectLabel: String,
    val objectType: KgNodeType,
    val confidenceWeight: Float = 1.0f,
)
