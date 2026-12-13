/**
 * Hybrid on-device memory retriever fusing FTS4/BM25 lexical search, local dense cosine embeddings,
 * and Personal Knowledge Graph multi-hop neighborhoods with full provenance & explainability.
 */
package com.nosih.kg

import com.nosih.memory.Confidence
import com.nosih.memory.Memory
import com.nosih.memory.MemorySecrets
import com.nosih.memory.MemoryStore
import kotlinx.coroutines.CancellationException
import java.util.Locale

data class HybridRetrievalResult(
    val memories: List<Memory>,
    val neighborhood: KgNeighborhood,
    val promptBlock: String,
    val provenance: List<MemoryProvenance> = emptyList(),
) {
    /**
     * Generates a transparent, human-readable explanation of why each memory in this result was
     * retrieved (source channel, timestamp, FTS4/Vector/KG hop contributions) to answer
     * "why was this memory used?" (NOSIH Section 9).
     */
    fun explainMemoryUsage(): String {
        if (provenance.isEmpty()) return "No personal memories were used for this query."
        val memById = memories.associateBy { it.id }
        return buildString {
            appendLine("Memory Provenance (${provenance.size} memories used):")
            for (p in provenance) {
                val snippet = memById[p.memoryId]?.text?.take(72) ?: "Memory #${p.memoryId}"
                appendLine("- [#${p.memoryId}] \"$snippet\" — ${p.reason}")
            }
        }.trim()
    }
}

/**
 * NOSIH Hybrid Memory Retriever.
 * Fuses NOSIH's FTS4/BM25 lexical memory search, local 128-dim dense cosine similarity vectors,
 * and 2-hop Personal Knowledge Graph neighborhood traversal via Reciprocal Rank Fusion (RRF).
 *
 * Enforces strict privacy & confirmation gating (`Confidence.SURE` + [MemorySecrets.isSafeForTraining]),
 * tracks per-memory provenance ([MemoryProvenance]) to support explainability ("why was a memory used?"),
 * and updates Ebbinghaus recall timestamps on retrieved memories and PKG seed entities.
 */
class HybridMemoryRetriever(
    private val memoryStore: MemoryStore,
    private val kgStore: SqliteKnowledgeGraphStore,
) {
    suspend fun retrieve(query: String, limit: Int = 8): HybridRetrievalResult {
        val safeLimit = limit.coerceIn(0, 100)
        if (safeLimit == 0 || query.isEmpty()) return EMPTY_RESULT
        val cleanQuery = normalizeQuery(query)
        if (cleanQuery.isEmpty()) return EMPTY_RESULT

        val candidateLimit = safeLimit * 2
        val lexical = try {
            memoryStore.search(cleanQuery, limit = candidateLimit)
                .filter { isEligibleMemory(it) }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            // FTS4 queries can fail on unusual user punctuation; fall back gracefully to vector + KG.
            emptyList()
        }

        val vectorRanked = kgStore.vectorMatches(cleanQuery, limit = candidateLimit)
        val neighborhood = kgStore.queryNeighborhood(cleanQuery, maxHops = 2)

        val capacity = lexical.size + vectorRanked.size + neighborhood.edges.size
        if (capacity == 0) {
            val kgText = neighborhood.toPromptContext(maxFacts = 8)
            if (kgText.isBlank()) return EMPTY_RESULT
            val block = buildString(kgText.length + 40) {
                append("[NOSIH Personal Knowledge Graph]\n")
                append(kgText.trimEnd())
            }
            return HybridRetrievalResult(
                memories = emptyList(),
                neighborhood = neighborhood,
                promptBlock = block,
                provenance = emptyList(),
            )
        }

        // Open-addressed primitive table (load factor <= 0.5) eliminates Long/Double boxing during RRF.
        val ids = LongArray(capacity)
        val scores = DoubleArray(capacity)
        val ftsRanks = IntArray(capacity) { -1 }
        val ftsScores = DoubleArray(capacity)
        val vecRanks = IntArray(capacity) { -1 }
        val vecRawSims = FloatArray(capacity) { Float.NaN }
        val vecScores = DoubleArray(capacity)
        val kgMinHops = IntArray(capacity) { Int.MAX_VALUE }
        val edgeBoosts = DoubleArray(capacity)
        val kgRelMap = HashMap<Long, MutableList<String>>()

        val tableSize = nextPowerOfTwo((capacity shl 1).coerceAtLeast(16))
        val tableMask = tableSize - 1
        val slotIndex = IntArray(tableSize) { -1 }
        var count = 0

        fun indexOfOrAdd(id: Long): Int {
            var slot = mixLong(id) and tableMask
            while (true) {
                val existing = slotIndex[slot]
                if (existing == -1) {
                    val nextIdx = count++
                    ids[nextIdx] = id
                    slotIndex[slot] = nextIdx
                    return nextIdx
                }
                if (ids[existing] == id) return existing
                slot = (slot + 1) and tableMask
            }
        }

        val lexicalById = if (lexical.isEmpty()) {
            emptyMap()
        } else {
            HashMap<Long, Memory>(lexical.size * 2).also { map ->
                for (i in 0 until lexical.size) {
                    val mem = lexical[i]
                    map[mem.id] = mem
                    val idx = indexOfOrAdd(mem.id)
                    val contrib = rrf(i, weight = 1.0)
                    scores[idx] += contrib
                    if (ftsRanks[idx] == -1) ftsRanks[idx] = i + 1
                    ftsScores[idx] += contrib
                }
            }
        }

        for (i in 0 until vectorRanked.size) {
            val match = vectorRanked[i]
            val id = match.memoryId
            val sim = match.weightedScore
            val safeSim = if (sim.isFinite()) sim.toDouble().coerceIn(-1.0, 1.0) else 0.0
            val idx = indexOfOrAdd(id)
            val contrib = rrf(i, weight = 0.85) + (safeSim * 0.01)
            scores[idx] += contrib
            if (vecRanks[idx] == -1) {
                vecRanks[idx] = i + 1
                vecRawSims[idx] = match.rawCosine
            }
            vecScores[idx] += contrib
        }

        val edges = neighborhood.edges
        var hasEdgeBoosts = false
        for (i in 0 until edges.size) {
            val edge = edges[i]
            val evId = edge.evidenceMemoryId ?: continue
            val w = if (edge.weight.isFinite()) edge.weight.toDouble().coerceAtLeast(0.0) else 1.0
            val hop = neighborhood.edgeHops[edge.id] ?: 1
            val idx = indexOfOrAdd(evId)
            // 1-hop KG evidence gets full boost; 2-hop+ edges get a gentle distance decay.
            val hopFactor = if (hop <= 1) 1.0 else 1.0 / hop.toDouble()
            val next = (edgeBoosts[idx] + 0.015 * w * hopFactor).coerceAtMost(MAX_KG_EDGE_BOOST)
            edgeBoosts[idx] = next
            if (hop < kgMinHops[idx]) kgMinHops[idx] = hop
            val rels = kgRelMap.getOrPut(evId) { ArrayList(3) }
            if (edge.relation !in rels && rels.size < 4) rels.add(edge.relation)
            hasEdgeBoosts = true
        }
        if (hasEdgeBoosts) {
            for (i in 0 until count) {
                scores[i] += edgeBoosts[i]
            }
        }

        // Stable in-place descending sort over index permutation to keep parallel provenance arrays aligned.
        val order = IntArray(count) { it }
        for (i in 1 until count) {
            val keyOrder = order[i]
            val keyScore = scores[keyOrder]
            var j = i - 1
            while (j >= 0 && scores[order[j]] < keyScore) {
                order[j + 1] = order[j]
                j--
            }
            order[j + 1] = keyOrder
        }

        // Hydrate only top-K confirmed, secret-free memories from SQLite and build provenance records.
        val topMemories = ArrayList<Memory>(minOf(safeLimit, count))
        val provenanceList = ArrayList<MemoryProvenance>(minOf(safeLimit, count))
        for (pos in 0 until count) {
            if (topMemories.size >= safeLimit) break
            val idx = order[pos]
            val id = ids[idx]
            val mem = lexicalById[id] ?: memoryStore.get(id) ?: continue
            if (!isEligibleMemory(mem)) continue
            topMemories.add(mem)

            val fRank = ftsRanks[idx].takeIf { it > 0 }
            val vRank = vecRanks[idx].takeIf { it > 0 }
            val vSim = vecRawSims[idx].takeIf { it.isFinite() }
            val kHop = kgMinHops[idx].takeIf { it != Int.MAX_VALUE }
            val kRels = kgRelMap[id]?.toList().orEmpty()
            val sourceChannel = mem.origin?.takeIf { it.isNotBlank() }
                ?: if (mem.conversationId != null) "chat#${mem.conversationId}" else "memory_screen"
            val reason = buildProvenanceReason(
                sourceChannel = sourceChannel,
                updatedAt = mem.updatedAt,
                ftsRank = fRank,
                vectorRank = vRank,
                vectorSim = vSim,
                kgHop = kHop,
                kgRelations = kRels,
                totalScore = scores[idx],
            )
            provenanceList.add(
                MemoryProvenance(
                    memoryId = mem.id,
                    sourceChannel = sourceChannel,
                    conversationId = mem.conversationId,
                    createdAt = mem.createdAt,
                    updatedAt = mem.updatedAt,
                    ftsRank = fRank,
                    ftsScore = ftsScores[idx],
                    vectorRank = vRank,
                    vectorSimilarity = vSim,
                    vectorScore = vecScores[idx],
                    kgHopDepth = kHop,
                    kgEdgeBoost = edgeBoosts[idx],
                    kgRelations = kRels,
                    totalScore = scores[idx],
                    reason = reason,
                ),
            )
        }

        // Update Ebbinghaus recall metadata asynchronously-safely without blocking retrieval on transient I/O errors.
        if (topMemories.isNotEmpty() || neighborhood.seedNodes.isNotEmpty()) {
            try {
                kgStore.touchRecalled(
                    memoryIds = topMemories.map { it.id },
                    nodeIds = neighborhood.seedNodes.map { it.id },
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
            }
        }

        val kgText = neighborhood.toPromptContext(maxFacts = 8)
        val hasKg = kgText.isNotBlank()
        val block = if (topMemories.isEmpty() && !hasKg) {
            ""
        } else {
            buildString(topMemories.size * 128 + kgText.length + 64) {
                if (topMemories.isNotEmpty()) {
                    append("[NOSIH Personal Memories]")
                    for (i in 0 until topMemories.size) {
                        val m = topMemories[i]
                        val prov = provenanceList[i]
                        append("\n- [").append(m.kind.wire).append("] ").append(m.text)
                        m.date?.let { append(" (date: ").append(it).append(')') }
                        m.due?.let { append(" (due: ").append(it).append(')') }
                        append(" [").append(prov.toCompactTag()).append(']')
                    }
                }
                if (hasKg) {
                    if (isNotEmpty()) append("\n\n")
                    append("[NOSIH Personal Knowledge Graph]\n")
                    append(kgText.trimEnd())
                }
            }
        }

        return HybridRetrievalResult(
            memories = topMemories,
            neighborhood = neighborhood,
            promptBlock = block,
            provenance = provenanceList,
        )
    }

    /**
     * Explains why a specific [memoryId] was (or was not) retrieved for [query], answering
     * "why was this memory used?" directly (NOSIH Section 9).
     */
    suspend fun explainMemory(query: String, memoryId: Long, limit: Int = 12): String {
        val result = retrieve(query, limit = limit)
        val prov = result.provenance.firstOrNull { it.memoryId == memoryId }
            ?: return "Memory #$memoryId was not among the top $limit hybrid matches for \"$query\"."
        val text = result.memories.firstOrNull { it.id == memoryId }?.text ?: "Memory #$memoryId"
        return "Memory #$memoryId (\"${text.take(80)}\") was used because: ${prov.reason}"
    }

    private fun isEligibleMemory(mem: Memory): Boolean =
        mem.confidence == Confidence.SURE && MemorySecrets.isSafeForTraining(mem.text)

    companion object {
        private const val RRF_K = 60.0
        private const val MAX_KG_EDGE_BOOST = 0.08

        /** Precompiled whitespace normalizer used only when multi-whitespace/newlines are detected. */
        private val MULTI_WHITESPACE_REGEX = Regex("\\s+")

        private val EMPTY_NEIGHBORHOOD = KgNeighborhood(emptyList(), emptyList(), emptyList())
        private val EMPTY_RESULT = HybridRetrievalResult(
            memories = emptyList(),
            neighborhood = EMPTY_NEIGHBORHOOD,
            promptBlock = "",
            provenance = emptyList(),
        )

        fun rrf(rankZeroBased: Int, weight: Double = 1.0): Double =
            weight / (RRF_K + rankZeroBased.coerceAtLeast(0) + 1.0)

        private fun buildProvenanceReason(
            sourceChannel: String,
            updatedAt: Long,
            ftsRank: Int?,
            vectorRank: Int?,
            vectorSim: Float?,
            kgHop: Int?,
            kgRelations: List<String>,
            totalScore: Double,
        ): String {
            val parts = mutableListOf<String>()
            if (ftsRank != null) parts += "FTS4 lexical match (#$ftsRank)"
            if (vectorRank != null) {
                val simText = vectorSim?.takeIf { it.isFinite() }?.let { String.format(Locale.US, "%.2f", it) }
                parts += if (simText != null) "128-dim vector similarity $simText (#$vectorRank)" else "128-dim vector match (#$vectorRank)"
            }
            if (kgHop != null) {
                val relText = if (kgRelations.isNotEmpty()) " via ${kgRelations.joinToString(", ")}" else ""
                parts += "${kgHop}-hop KG relation$relText"
            }
            val matchSummary = if (parts.isEmpty()) "hybrid RRF fusion" else parts.joinToString(" + ")
            val scoreStr = String.format(Locale.US, "%.4f", if (totalScore.isFinite()) totalScore else 0.0)
            return "Matched by $matchSummary (RRF=$scoreStr); source: $sourceChannel on ${MemoryProvenance.formatTimestamp(updatedAt)}"
        }

        /** Trims and collapses repeated whitespace without invoking regex on already-clean queries. */
        private fun normalizeQuery(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return ""
            var prevSpace = false
            var needsCollapse = false
            for (i in 0 until trimmed.length) {
                val ch = trimmed[i]
                if (ch == ' ') {
                    if (prevSpace) {
                        needsCollapse = true
                        break
                    }
                    prevSpace = true
                } else if (ch.isWhitespace()) {
                    needsCollapse = true
                    break
                } else {
                    prevSpace = false
                }
            }
            return if (needsCollapse) MULTI_WHITESPACE_REGEX.replace(trimmed, " ") else trimmed
        }

        /** Murmur3-style 64-to-32 bit mixer for open-addressed primitive Long keys. */
        private fun mixLong(value: Long): Int {
            var x = value
            x = (x xor (x ushr 33)) * -0xae502812aa7333L
            x = (x xor (x ushr 33)) * -0x3b314601e57a13adL
            return (x xor (x ushr 33)).toInt()
        }

        private fun nextPowerOfTwo(n: Int): Int {
            var v = (n - 1).coerceAtLeast(1)
            v = v or (v ushr 1)
            v = v or (v ushr 2)
            v = v or (v ushr 4)
            v = v or (v ushr 8)
            v = v or (v ushr 16)
            return v + 1
        }
    }
}
