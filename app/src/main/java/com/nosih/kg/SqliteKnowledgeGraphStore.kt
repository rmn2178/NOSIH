/**
 * SQLite-backed encrypted Personal Knowledge Graph and dense vector store with AES-256-GCM node summaries and multi-hop traversal.
 */
package com.nosih.kg

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.nosih.chat.ChatDb
import com.nosih.chat.ChatDbSchema
import com.nosih.memory.Memory
import com.nosih.memory.MemoryKind
import com.nosih.privacy.EncryptedStorageCodec
import kotlin.math.exp

data class KgEdgeView(
    val edge: KgEdge,
    val fromLabel: String,
    val fromType: KgNodeType,
    val toLabel: String,
    val toType: KgNodeType,
)

/**
 * SQLite-backed Personal Knowledge Graph & Local Vector Store inside NOSIH's unified `chat.db` (v10).
 * Encrypts sensitive node summaries at rest via [EncryptedStorageCodec] (AES-256-GCM).
 * Supports entity deduplication, weighted relation edges, hop-tracked 2-hop BFS neighborhood traversal,
 * recall tracking for episodic Ebbinghaus decay, interactive inspection & selective memory-evidence cleanup,
 * permanent hard-wipe + SQLite `VACUUM`, and deterministic offline triple extraction (including commitments & projects).
 */
class SqliteKnowledgeGraphStore(
    context: Context,
    private val cipher: EncryptedStorageCodec = EncryptedStorageCodec(),
) {
    private val dbHelper = ChatDb.get(context.applicationContext)
    private val writeLock = Any()

    fun upsertNode(
        label: String,
        nodeType: KgNodeType,
        summary: String = "",
        sourceTag: String = "user",
        strengthBoost: Float = 0.25f,
        nowMs: Long = System.currentTimeMillis(),
    ): Long = synchronized(writeLock) {
        val cleanLabel = label.trim().take(120).ifEmpty { "unnamed" }
        val key = canonicalKey(cleanLabel, nodeType)
        val db = dbHelper.writable
        val safeBoost = if (strengthBoost.isFinite()) strengthBoost.coerceAtLeast(0f) else 0.25f

        db.beginTransaction()
        try {
            db.rawQuery(
                "SELECT id, strength, summary FROM kg_nodes WHERE canonical_key = ?",
                arrayOf(key),
            ).use { c ->
                if (c.moveToFirst()) {
                    val id = c.getLong(0)
                    val rawStrength = c.getFloat(1)
                    val existingStrength = if (rawStrength.isFinite()) rawStrength.coerceIn(0f, 10.0f) else 1.0f
                    val rawSummary = c.getString(2).orEmpty()
                    val existingSummary = cipher.decryptField(rawSummary)
                    val decryptUnavailable = cipher.isEncrypted(rawSummary) && existingSummary.isEmpty()
                    val values = ContentValues().apply {
                        put("strength", (existingStrength + safeBoost).coerceAtMost(10.0f))
                        if (!decryptUnavailable) {
                            val mergedSummary = when {
                                summary.isBlank() -> existingSummary
                                existingSummary.isBlank() -> summary.take(300)
                                existingSummary.contains(summary, ignoreCase = true) -> existingSummary
                                else -> "$existingSummary; $summary".take(300)
                            }
                            put("summary", cipher.encryptField(mergedSummary))
                        } else if (summary.isNotBlank()) {
                            // Only replace an unreadable encrypted summary when caller supplies new non-empty text;
                            // otherwise preserve existing ciphertext intact during transient keystore unavailability.
                            put("summary", cipher.encryptField(summary.take(300)))
                        }
                        put("updated_at", nowMs)
                        put("last_recalled_at", nowMs)
                    }
                    db.update("kg_nodes", values, "id = ?", arrayOf(id.toString()))
                    db.setTransactionSuccessful()
                    return@synchronized id
                }
            }

            val values = ContentValues().apply {
                put("canonical_key", key)
                put("label", cleanLabel)
                put("node_type", nodeType.wire)
                put("summary", cipher.encryptField(summary.take(300)))
                put("strength", 1.0f)
                put("source_tag", sourceTag.trim().ifEmpty { "user" })
                put("created_at", nowMs)
                put("updated_at", nowMs)
                put("last_recalled_at", nowMs)
            }
            val id = db.insertOrThrow("kg_nodes", null, values)
            db.setTransactionSuccessful()
            id
        } finally {
            db.endTransaction()
        }
    }

    fun upsertEdge(
        fromNodeId: Long,
        toNodeId: Long,
        relation: String,
        weightBoost: Float = 0.35f,
        evidenceMemoryId: Long? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): Long = synchronized(writeLock) {
        val cleanRel = relation.trim().lowercase().replace(WHITESPACE_REGEX, "_").take(48).ifEmpty { "related_to" }
        val safeBoost = if (weightBoost.isFinite()) weightBoost.coerceAtLeast(0f) else 0.35f
        val db = dbHelper.writable

        db.beginTransaction()
        try {
            db.rawQuery(
                "SELECT id, weight FROM kg_edges WHERE from_node_id = ? AND to_node_id = ? AND relation = ?",
                arrayOf(fromNodeId.toString(), toNodeId.toString(), cleanRel),
            ).use { c ->
                if (c.moveToFirst()) {
                    val id = c.getLong(0)
                    val rawWeight = c.getFloat(1)
                    val weight = if (rawWeight.isFinite()) rawWeight.coerceIn(0f, 10.0f) else 1.0f
                    val values = ContentValues().apply {
                        put("weight", (weight + safeBoost).coerceAtMost(10.0f))
                        if (evidenceMemoryId != null) put("evidence_memory_id", evidenceMemoryId)
                        put("updated_at", nowMs)
                    }
                    db.update("kg_edges", values, "id = ?", arrayOf(id.toString()))
                    db.setTransactionSuccessful()
                    return@synchronized id
                }
            }

            val values = ContentValues().apply {
                put("from_node_id", fromNodeId)
                put("to_node_id", toNodeId)
                put("relation", cleanRel)
                put("weight", 1.0f)
                if (evidenceMemoryId != null) put("evidence_memory_id", evidenceMemoryId)
                put("created_at", nowMs)
                put("updated_at", nowMs)
            }
            val id = db.insertOrThrow("kg_edges", null, values)
            db.setTransactionSuccessful()
            id
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Restores a node snapshot verbatim for backup recovery, preserving exact [strength],
     * [summary], [sourceTag], and [updatedAtMs] without inflating strength or concatenating summaries.
     */
    fun restoreNodeSnapshot(
        canonicalKey: String,
        label: String,
        nodeType: KgNodeType,
        summary: String = "",
        sourceTag: String = "user",
        strength: Float = 1.0f,
        updatedAtMs: Long = System.currentTimeMillis(),
    ): Long = synchronized(writeLock) {
        val cleanLabel = label.trim().take(120).ifEmpty { "unnamed" }
        val key = canonicalKey.trim().ifEmpty { canonicalKey(cleanLabel, nodeType) }
        val safeStrength = if (strength.isFinite()) strength.coerceIn(0f, 10.0f) else 1.0f
        val safeSummary = summary.take(300)
        val safeSource = sourceTag.trim().ifEmpty { "user" }
        val db = dbHelper.writable

        db.beginTransaction()
        try {
            db.rawQuery(
                "SELECT id FROM kg_nodes WHERE canonical_key = ?",
                arrayOf(key),
            ).use { c ->
                if (c.moveToFirst()) {
                    val id = c.getLong(0)
                    val values = ContentValues().apply {
                        put("label", cleanLabel)
                        put("node_type", nodeType.wire)
                        put("summary", cipher.encryptField(safeSummary))
                        put("strength", safeStrength)
                        put("source_tag", safeSource)
                        put("updated_at", updatedAtMs)
                        put("last_recalled_at", updatedAtMs)
                    }
                    db.update("kg_nodes", values, "id = ?", arrayOf(id.toString()))
                    db.setTransactionSuccessful()
                    return@synchronized id
                }
            }

            val values = ContentValues().apply {
                put("canonical_key", key)
                put("label", cleanLabel)
                put("node_type", nodeType.wire)
                put("summary", cipher.encryptField(safeSummary))
                put("strength", safeStrength)
                put("source_tag", safeSource)
                put("created_at", updatedAtMs)
                put("updated_at", updatedAtMs)
                put("last_recalled_at", updatedAtMs)
            }
            val id = db.insertOrThrow("kg_nodes", null, values)
            db.setTransactionSuccessful()
            id
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Restores an edge snapshot verbatim for backup recovery, preserving exact [weight]
     * and [updatedAtMs] without inflating edge weights on re-import.
     */
    fun restoreEdgeSnapshot(
        fromNodeId: Long,
        toNodeId: Long,
        relation: String,
        weight: Float = 1.0f,
        evidenceMemoryId: Long? = null,
        updatedAtMs: Long = System.currentTimeMillis(),
    ): Long = synchronized(writeLock) {
        val cleanRel = relation.trim().lowercase().replace(WHITESPACE_REGEX, "_").take(48).ifEmpty { "related_to" }
        val safeWeight = if (weight.isFinite()) weight.coerceIn(0f, 10.0f) else 1.0f
        val db = dbHelper.writable

        db.beginTransaction()
        try {
            db.rawQuery(
                "SELECT id FROM kg_edges WHERE from_node_id = ? AND to_node_id = ? AND relation = ?",
                arrayOf(fromNodeId.toString(), toNodeId.toString(), cleanRel),
            ).use { c ->
                if (c.moveToFirst()) {
                    val id = c.getLong(0)
                    val values = ContentValues().apply {
                        put("weight", safeWeight)
                        if (evidenceMemoryId != null) put("evidence_memory_id", evidenceMemoryId)
                        put("updated_at", updatedAtMs)
                    }
                    db.update("kg_edges", values, "id = ?", arrayOf(id.toString()))
                    db.setTransactionSuccessful()
                    return@synchronized id
                }
            }

            val values = ContentValues().apply {
                put("from_node_id", fromNodeId)
                put("to_node_id", toNodeId)
                put("relation", cleanRel)
                put("weight", safeWeight)
                if (evidenceMemoryId != null) put("evidence_memory_id", evidenceMemoryId)
                put("created_at", updatedAtMs)
                put("updated_at", updatedAtMs)
            }
            val id = db.insertOrThrow("kg_edges", null, values)
            db.setTransactionSuccessful()
            id
        } finally {
            db.endTransaction()
        }
    }

    fun upsertMemoryVector(
        memoryId: Long,
        text: String,
        tier: MemoryTier,
        salience: Float = 1.0f,
        nowMs: Long = System.currentTimeMillis(),
    ) = synchronized(writeLock) {
        val vec = LocalEmbedder.embed(text)
        val safeSalience = if (salience.isFinite()) salience.coerceIn(0.1f, 5.0f) else 1.0f
        val values = ContentValues().apply {
            put("memory_id", memoryId)
            put("memory_tier", tier.wire)
            put("dim", vec.size)
            put("vector_blob", LocalEmbedder.toBytes(vec))
            put("salience", safeSalience)
            put("last_recalled_at", nowMs)
        }
        dbHelper.writable.insertWithOnConflict(
            "memory_vectors",
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    fun vectorScores(query: String, limit: Int = 20): List<Pair<Long, Float>> =
        vectorMatches(query, limit).map { it.memoryId to it.weightedScore }

    /**
     * Computes salience-weighted dense cosine similarity matches over `memory_vectors`, preserving
     * raw cosine similarity alongside the weighted ranking score for provenance explainability.
     */
    fun vectorMatches(query: String, limit: Int = 20): List<VectorMatch> {
        val safeLimit = limit.coerceIn(0, 500)
        if (safeLimit == 0 || query.isBlank()) return emptyList()
        val qVec = LocalEmbedder.embed(query)
        val scored = mutableListOf<VectorMatch>()
        dbHelper.readable.rawQuery(
            "SELECT memory_id, vector_blob, salience FROM memory_vectors",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val blob = c.getBlob(1) ?: continue
                val rawSalience = c.getFloat(2)
                val safeSalience = if (rawSalience.isFinite()) rawSalience.coerceIn(0.1f, 2.0f) else 1.0f
                val sim = LocalEmbedder.cosineSimilarityBytes(qVec, blob)
                if (sim.isFinite() && sim > 0.05f) {
                    val mult = 0.8f + 0.2f * safeSalience
                    val weighted = sim * mult
                    if (weighted.isFinite()) {
                        scored += VectorMatch(memoryId = id, rawCosine = sim, weightedScore = weighted)
                    }
                }
            }
        }
        return scored.sortedByDescending { it.weightedScore }.take(safeLimit)
    }

    /** Multi-hop (up to 3-hop) BFS traversal from entities matching [query], tracking exact hop depths. */
    fun queryNeighborhood(query: String, maxHops: Int = 2, maxSeeds: Int = 5): KgNeighborhood {
        val safeMaxSeeds = maxSeeds.coerceIn(0, 50)
        if (safeMaxSeeds == 0 || query.isBlank()) {
            return KgNeighborhood(emptyList(), emptyList(), emptyList())
        }
        val terms = query.lowercase()
            .split(NON_ALNUM_REGEX)
            .filter { it.length >= 2 }
            .distinct()
        if (terms.isEmpty()) return KgNeighborhood(emptyList(), emptyList(), emptyList())

        val allNodes = listAllNodes(limit = 500)
        val seedNodes = allNodes
            .mapNotNull { node ->
                val hay = "${node.label} ${node.summary}".lowercase()
                val hits = terms.count { hay.contains(it) }
                if (hits <= 0) return@mapNotNull null
                val safeStrength = if (node.strength.isFinite()) node.strength.coerceIn(0f, 10.0f) else 1.0f
                node to (hits * 2.0f + safeStrength * 0.1f)
            }
            .sortedByDescending { it.second }
            .take(safeMaxSeeds)
            .map { it.first }

        if (seedNodes.isEmpty()) return KgNeighborhood(emptyList(), emptyList(), emptyList())

        val visited = seedNodes.mapTo(HashSet()) { it.id }
        val hopDistances = HashMap<Long, Int>(seedNodes.size * 4).apply {
            for (seed in seedNodes) put(seed.id, 0)
        }
        val edgeHops = LinkedHashMap<Long, Int>()
        var frontier = seedNodes.map { it.id }
        val collectedEdges = linkedMapOf<Long, KgEdge>()

        val boundedHops = maxHops.coerceIn(1, 3)
        for (hop in 1..boundedHops) {
            if (frontier.isEmpty()) break
            val boundedFrontier = frontier.take(MAX_BFS_FRONTIER_PER_HOP)
            val nextFrontier = mutableListOf<Long>()
            val placeholders = boundedFrontier.joinToString(",") { "?" }
            val args = (boundedFrontier + boundedFrontier).map { it.toString() }.toTypedArray()
            dbHelper.readable.rawQuery(
                "SELECT id, from_node_id, to_node_id, relation, weight, evidence_memory_id, created_at, updated_at " +
                    "FROM kg_edges WHERE from_node_id IN ($placeholders) OR to_node_id IN ($placeholders) " +
                    "ORDER BY weight DESC LIMIT 64",
                args,
            ).use { c ->
                while (c.moveToNext()) {
                    val rawWeight = c.getFloat(4)
                    val edge = KgEdge(
                        id = c.getLong(0),
                        fromNodeId = c.getLong(1),
                        toNodeId = c.getLong(2),
                        relation = c.getString(3),
                        weight = if (rawWeight.isFinite()) rawWeight else 1.0f,
                        evidenceMemoryId = if (c.isNull(5)) null else c.getLong(5),
                        createdAt = c.getLong(6),
                        updatedAt = c.getLong(7),
                    )
                    if (edge.fromNodeId == edge.toNodeId) continue
                    collectedEdges.putIfAbsent(edge.id, edge)
                    edgeHops.putIfAbsent(edge.id, hop)
                    if (visited.add(edge.fromNodeId)) {
                        hopDistances[edge.fromNodeId] = hop
                        nextFrontier += edge.fromNodeId
                    }
                    if (visited.add(edge.toNodeId)) {
                        hopDistances[edge.toNodeId] = hop
                        nextFrontier += edge.toNodeId
                    }
                }
            }
            frontier = nextFrontier
        }

        val seedIds = seedNodes.mapTo(HashSet()) { it.id }
        val relatedIds = visited - seedIds
        val cachedById = allNodes.associateBy { it.id }
        val missingIds = relatedIds.filter { it !in cachedById }
        val fetchedMissing = if (missingIds.isNotEmpty()) fetchNodesByIds(missingIds) else emptyMap()
        val relatedNodes = relatedIds.mapNotNull { cachedById[it] ?: fetchedMissing[it] }
        val resolvedNodeIds = HashSet<Long>(seedNodes.size + relatedNodes.size).apply {
            seedNodes.forEach { add(it.id) }
            relatedNodes.forEach { add(it.id) }
        }
        // Filter out any dangling edges whose endpoint nodes were deleted.
        val validEdges = collectedEdges.values.filter { it.fromNodeId in resolvedNodeIds && it.toNodeId in resolvedNodeIds }
        val validEdgeHops = validEdges.associate { it.id to (edgeHops[it.id] ?: 1) }

        return KgNeighborhood(
            seedNodes = seedNodes,
            relatedNodes = relatedNodes,
            edges = validEdges,
            hopDistances = hopDistances.filterKeys { it in resolvedNodeIds },
            edgeHops = validEdgeHops,
        )
    }

    /**
     * Returns an un-truncated page of resolved KG edges ordered deterministically by edge ID
     * for lossless full-graph backup exports.
     */
    fun listEdgesPage(limit: Int = 500, offset: Int = 0): List<KgEdgeView> {
        val safeLimit = limit.coerceIn(0, 5_000)
        val safeOffset = offset.coerceAtLeast(0)
        if (safeLimit == 0) return emptyList()
        val out = mutableListOf<KgEdgeView>()
        dbHelper.readable.rawQuery(
            "SELECT e.id, e.from_node_id, e.to_node_id, e.relation, e.weight, e.evidence_memory_id, " +
                "e.created_at, e.updated_at, nf.label, nf.node_type, nt.label, nt.node_type " +
                "FROM kg_edges e " +
                "INNER JOIN kg_nodes nf ON nf.id = e.from_node_id " +
                "INNER JOIN kg_nodes nt ON nt.id = e.to_node_id " +
                "ORDER BY e.id ASC LIMIT ? OFFSET ?",
            arrayOf(safeLimit.toString(), safeOffset.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val rawWeight = c.getFloat(4)
                val edge = KgEdge(
                    id = c.getLong(0),
                    fromNodeId = c.getLong(1),
                    toNodeId = c.getLong(2),
                    relation = c.getString(3),
                    weight = if (rawWeight.isFinite()) rawWeight else 1.0f,
                    evidenceMemoryId = if (c.isNull(5)) null else c.getLong(5),
                    createdAt = c.getLong(6),
                    updatedAt = c.getLong(7),
                )
                out += KgEdgeView(
                    edge = edge,
                    fromLabel = c.getString(8),
                    fromType = KgNodeType.fromWire(c.getString(9)),
                    toLabel = c.getString(10),
                    toType = KgNodeType.fromWire(c.getString(11)),
                )
            }
        }
        return out
    }

    /** Returns resolved 1-hop edges connected to [nodeId] for the interactive KG Explorer UI. */
    fun edgesForNode(nodeId: Long): List<KgEdgeView> {
        val rawEdges = mutableListOf<KgEdge>()
        val referencedIds = LinkedHashSet<Long>()
        dbHelper.readable.rawQuery(
            "SELECT id, from_node_id, to_node_id, relation, weight, evidence_memory_id, created_at, updated_at " +
                "FROM kg_edges WHERE from_node_id = ? OR to_node_id = ? ORDER BY weight DESC LIMIT 40",
            arrayOf(nodeId.toString(), nodeId.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val rawWeight = c.getFloat(4)
                val edge = KgEdge(
                    id = c.getLong(0),
                    fromNodeId = c.getLong(1),
                    toNodeId = c.getLong(2),
                    relation = c.getString(3),
                    weight = if (rawWeight.isFinite()) rawWeight else 1.0f,
                    evidenceMemoryId = if (c.isNull(5)) null else c.getLong(5),
                    createdAt = c.getLong(6),
                    updatedAt = c.getLong(7),
                )
                rawEdges += edge
                referencedIds += edge.fromNodeId
                referencedIds += edge.toNodeId
            }
        }
        if (rawEdges.isEmpty()) return emptyList()
        val nodesById = fetchNodesByIds(referencedIds)
        return rawEdges.mapNotNull { edge ->
            val from = nodesById[edge.fromNodeId] ?: return@mapNotNull null
            val to = nodesById[edge.toNodeId] ?: return@mapNotNull null
            KgEdgeView(edge, from.label, from.nodeType, to.label, to.nodeType)
        }
    }

    /** Returns all resolved PKG edges supported by a specific [memoryId] for provenance inspection. */
    fun edgesForMemory(memoryId: Long): List<KgEdgeView> {
        val rawEdges = mutableListOf<KgEdge>()
        val referencedIds = LinkedHashSet<Long>()
        dbHelper.readable.rawQuery(
            "SELECT id, from_node_id, to_node_id, relation, weight, evidence_memory_id, created_at, updated_at " +
                "FROM kg_edges WHERE evidence_memory_id = ? ORDER BY weight DESC LIMIT 40",
            arrayOf(memoryId.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val rawWeight = c.getFloat(4)
                val edge = KgEdge(
                    id = c.getLong(0),
                    fromNodeId = c.getLong(1),
                    toNodeId = c.getLong(2),
                    relation = c.getString(3),
                    weight = if (rawWeight.isFinite()) rawWeight else 1.0f,
                    evidenceMemoryId = if (c.isNull(5)) null else c.getLong(5),
                    createdAt = c.getLong(6),
                    updatedAt = c.getLong(7),
                )
                rawEdges += edge
                referencedIds += edge.fromNodeId
                referencedIds += edge.toNodeId
            }
        }
        if (rawEdges.isEmpty()) return emptyList()
        val nodesById = fetchNodesByIds(referencedIds)
        return rawEdges.mapNotNull { edge ->
            val from = nodesById[edge.fromNodeId] ?: return@mapNotNull null
            val to = nodesById[edge.toNodeId] ?: return@mapNotNull null
            KgEdgeView(edge, from.label, from.nodeType, to.label, to.nodeType)
        }
    }

    /** Returns PKG nodes matching [nodeType], ordered by strength and recency. */
    fun nodesByType(nodeType: KgNodeType, limit: Int = 50): List<KgNode> {
        val safeLimit = limit.coerceIn(0, 500)
        if (safeLimit == 0) return emptyList()
        val out = mutableListOf<KgNode>()
        dbHelper.readable.rawQuery(
            "SELECT id, canonical_key, label, node_type, summary, strength, source_tag, created_at, updated_at, last_recalled_at " +
                "FROM kg_nodes WHERE node_type = ? ORDER BY strength DESC, updated_at DESC LIMIT ?",
            arrayOf(nodeType.wire, safeLimit.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val rawStrength = c.getFloat(5)
                out += KgNode(
                    id = c.getLong(0),
                    canonicalKey = c.getString(1),
                    label = c.getString(2),
                    nodeType = KgNodeType.fromWire(c.getString(3)),
                    summary = cipher.decryptField(c.getString(4).orEmpty()),
                    strength = if (rawStrength.isFinite()) rawStrength else 1.0f,
                    sourceTag = c.getString(6),
                    createdAt = c.getLong(7),
                    updatedAt = c.getLong(8),
                    lastRecalledAt = c.getLong(9),
                )
            }
        }
        return out
    }

    /**
     * Records recall hits on retrieved memory vectors and PKG nodes so Ebbinghaus decay
     * in [applyDecay] preserves frequently used knowledge.
     */
    fun touchRecalled(
        memoryIds: Collection<Long>,
        nodeIds: Collection<Long> = emptyList(),
        nowMs: Long = System.currentTimeMillis(),
    ) = synchronized(writeLock) {
        if (memoryIds.isEmpty() && nodeIds.isEmpty()) return@synchronized
        val db = dbHelper.writable
        db.beginTransaction()
        try {
            for (memId in memoryIds.distinct().take(64)) {
                db.execSQL(
                    "UPDATE memory_vectors SET recall_count = recall_count + 1, last_recalled_at = ? WHERE memory_id = ?",
                    arrayOf<Any>(nowMs, memId),
                )
            }
            for (nodeId in nodeIds.distinct().take(64)) {
                db.execSQL(
                    "UPDATE kg_nodes SET last_recalled_at = ? WHERE id = ?",
                    arrayOf<Any>(nowMs, nodeId),
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Removes the vector embedding and all PKG edges whose evidence came from [memoryId],
     * returning the total number of derived rows deleted (NOSIH Section 11 selective deletion).
     */
    fun deleteMemoryEvidence(memoryId: Long): Int = synchronized(writeLock) {
        val db = dbHelper.writable
        val arg = arrayOf(memoryId.toString())
        db.beginTransaction()
        try {
            val vectorsDeleted = db.delete("memory_vectors", "memory_id = ?", arg)
            val edgesDeleted = db.delete("kg_edges", "evidence_memory_id = ?", arg)
            db.setTransactionSuccessful()
            vectorsDeleted + edgesDeleted
        } finally {
            db.endTransaction()
        }
    }

    /** Removes dangling edges and non-User PKG nodes that have zero remaining connected edges. */
    fun pruneOrphanNodes(): Int = synchronized(writeLock) {
        val db = dbHelper.writable
        db.beginTransaction()
        try {
            db.execSQL(
                "DELETE FROM kg_edges WHERE from_node_id NOT IN (SELECT id FROM kg_nodes) " +
                    "OR to_node_id NOT IN (SELECT id FROM kg_nodes)",
            )
            val deleted = db.delete(
                "kg_nodes",
                "canonical_key != ? AND id NOT IN (SELECT from_node_id FROM kg_edges UNION SELECT to_node_id FROM kg_edges)",
                arrayOf(canonicalKey("User", KgNodeType.PERSON)),
            )
            db.setTransactionSuccessful()
            deleted
        } finally {
            db.endTransaction()
        }
    }

    /** User-controlled atomic deletion of a single entity and all of its connected edges. */
    fun deleteNode(nodeId: Long): Boolean = synchronized(writeLock) {
        val db = dbHelper.writable
        db.beginTransaction()
        try {
            db.delete("kg_edges", "from_node_id = ? OR to_node_id = ?", arrayOf(nodeId.toString(), nodeId.toString()))
            val deleted = db.delete("kg_nodes", "id = ?", arrayOf(nodeId.toString())) > 0
            db.setTransactionSuccessful()
            deleted
        } finally {
            db.endTransaction()
        }
    }

    fun searchNodes(query: String, limit: Int = 50): List<KgNode> {
        val safeLimit = limit.coerceIn(0, 500)
        if (safeLimit == 0) return emptyList()
        val all = listAllNodes(limit = 300)
        val q = query.trim().lowercase()
        if (q.isEmpty()) return all.take(safeLimit)
        return all.filter {
            it.label.lowercase().contains(q) ||
                it.summary.lowercase().contains(q) ||
                it.nodeType.wire.contains(q)
        }.take(safeLimit)
    }

    /**
     * Ingests a personal [Memory] into the KG and local vector store inside a single transaction
     * using deterministic rule-based entity/relation extraction so zero cloud calls are required.
     */
    fun ingestMemory(memory: Memory, nowMs: Long = System.currentTimeMillis()): Pair<Int, Int> =
        synchronized(writeLock) {
            val db = dbHelper.writable
            db.beginTransaction()
            try {
                val tier = classifyTier(memory)
                upsertMemoryVector(memory.id, memory.text, tier, nowMs = nowMs)

                val triples = extractTriples(memory)
                var nodesTouched = 0
                var edgesTouched = 0
                for (t in triples) {
                    val fromId = upsertNode(
                        label = t.subjectLabel,
                        nodeType = t.subjectType,
                        summary = if (t.subjectLabel == "User") "" else memory.text,
                        nowMs = nowMs,
                    )
                    val toId = upsertNode(
                        label = t.objectLabel,
                        nodeType = t.objectType,
                        summary = memory.text,
                        nowMs = nowMs,
                    )
                    upsertEdge(
                        fromNodeId = fromId,
                        toNodeId = toId,
                        relation = t.relation,
                        weightBoost = t.confidenceWeight * 0.35f,
                        evidenceMemoryId = memory.id,
                        nowMs = nowMs,
                    )
                    nodesTouched += 2
                    edgesTouched += 1
                }
                db.setTransactionSuccessful()
                nodesTouched to edgesTouched
            } finally {
                db.endTransaction()
            }
        }

    /** Applies Ebbinghaus-inspired decay to stale, unreferenced nodes during Night Evolution. */
    fun applyDecay(nowMs: Long = System.currentTimeMillis(), halfLifeDays: Double = 30.0): Int =
        synchronized(writeLock) {
            val safeHalfLife = if (halfLifeDays.isFinite()) halfLifeDays.coerceAtLeast(1.0) else 30.0
            val db = dbHelper.writable
            val msPerDay = 86_400_000.0
            var decayed = 0
            val updates = mutableListOf<Pair<Long, Float>>()

            db.rawQuery("SELECT id, strength, last_recalled_at, node_type FROM kg_nodes", null).use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val rawStrength = c.getFloat(1)
                    if (!rawStrength.isFinite()) {
                        updates += id to 1.0f
                        continue
                    }
                    val lastRecalled = c.getLong(2)
                    val nodeType = c.getString(3)
                    if (nodeType == KgNodeType.PREFERENCE.wire) continue
                    val ageDays = ((nowMs - lastRecalled).coerceAtLeast(0L)) / msPerDay
                    if (ageDays < 7.0) continue
                    val factor = exp(-0.693147 * (ageDays / safeHalfLife)).toFloat().coerceIn(0.2f, 1.0f)
                    val next = (rawStrength * factor).coerceAtLeast(0.15f)
                    if (next < rawStrength - 0.02f) {
                        updates += id to next
                    }
                }
            }
            if (updates.isEmpty()) return@synchronized 0

            db.beginTransaction()
            try {
                for ((id, nextStrength) in updates) {
                    val values = ContentValues().apply { put("strength", nextStrength) }
                    db.update("kg_nodes", values, "id = ?", arrayOf(id.toString()))
                    decayed++
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            decayed
        }

    fun listAllNodes(limit: Int = 100): List<KgNode> {
        val safeLimit = limit.coerceIn(0, 5000)
        if (safeLimit == 0) return emptyList()
        return listNodesPage(limit = safeLimit, offset = 0)
    }

    /** Paginated KG node listing without a global row cap, used by backup/export. */
    fun listNodesPage(limit: Int = 500, offset: Int = 0): List<KgNode> {
        val safeLimit = limit.coerceIn(0, 5000)
        val safeOffset = offset.coerceAtLeast(0)
        if (safeLimit == 0) return emptyList()
        val out = mutableListOf<KgNode>()
        dbHelper.readable.rawQuery(
            "SELECT id, canonical_key, label, node_type, summary, strength, source_tag, created_at, updated_at, last_recalled_at " +
                "FROM kg_nodes ORDER BY id ASC LIMIT ? OFFSET ?",
            arrayOf(safeLimit.toString(), safeOffset.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val rawStrength = c.getFloat(5)
                out += KgNode(
                    id = c.getLong(0),
                    canonicalKey = c.getString(1),
                    label = c.getString(2),
                    nodeType = KgNodeType.fromWire(c.getString(3)),
                    summary = cipher.decryptField(c.getString(4).orEmpty()),
                    strength = if (rawStrength.isFinite()) rawStrength else 1.0f,
                    sourceTag = c.getString(6),
                    createdAt = c.getLong(7),
                    updatedAt = c.getLong(8),
                    lastRecalledAt = c.getLong(9),
                )
            }
        }
        return out
    }

    /** Executes [block] atomically inside a single SQLite write transaction (rolls back on any exception). */
    fun <T> runInTransaction(block: () -> T): T = synchronized(writeLock) {
        val db = dbHelper.writable
        db.beginTransaction()
        try {
            val result = block()
            db.setTransactionSuccessful()
            result
        } finally {
            db.endTransaction()
        }
    }

    private fun fetchNodesByIds(ids: Collection<Long>): Map<Long, KgNode> {
        if (ids.isEmpty()) return emptyMap()
        val out = linkedMapOf<Long, KgNode>()
        val db = dbHelper.readable
        for (chunk in ids.distinct().chunked(200)) {
            val placeholders = chunk.joinToString(",") { "?" }
            val args = chunk.map { it.toString() }.toTypedArray()
            db.rawQuery(
                "SELECT id, canonical_key, label, node_type, summary, strength, source_tag, created_at, updated_at, last_recalled_at " +
                    "FROM kg_nodes WHERE id IN ($placeholders)",
                args,
            ).use { c ->
                while (c.moveToNext()) {
                    val rawStrength = c.getFloat(5)
                    val node = KgNode(
                        id = c.getLong(0),
                        canonicalKey = c.getString(1),
                        label = c.getString(2),
                        nodeType = KgNodeType.fromWire(c.getString(3)),
                        summary = cipher.decryptField(c.getString(4).orEmpty()),
                        strength = if (rawStrength.isFinite()) rawStrength else 1.0f,
                        sourceTag = c.getString(6),
                        createdAt = c.getLong(7),
                        updatedAt = c.getLong(8),
                        lastRecalledAt = c.getLong(9),
                    )
                    out[node.id] = node
                }
            }
        }
        return out
    }

    fun stats(): KgStats {
        val db = dbHelper.readable
        fun queryCount(sql: String): Int =
            db.rawQuery(sql, null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        return KgStats(
            nodeCount = queryCount("SELECT COUNT(*) FROM kg_nodes"),
            edgeCount = queryCount("SELECT COUNT(*) FROM kg_edges"),
            vectorCount = queryCount("SELECT COUNT(*) FROM memory_vectors"),
            topicCount = queryCount("SELECT COUNT(*) FROM topic_pool"),
            contactCount = queryCount("SELECT COUNT(*) FROM contact_pool"),
        )
    }

    fun clearAll() = synchronized(writeLock) {
        val db = dbHelper.writable
        db.beginTransaction()
        try {
            db.execSQL("DELETE FROM kg_edges")
            db.execSQL("DELETE FROM kg_nodes")
            db.execSQL("DELETE FROM memory_vectors")
            db.execSQL("DELETE FROM topic_pool")
            db.execSQL("DELETE FROM contact_pool")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Permanently wipes all PKG nodes, edges, vectors, and notification pools, then runs FTS4
     * optimization and SQLite `VACUUM` outside any transaction to physically reclaim freed pages
     * (NOSIH Section 11).
     */
    fun hardWipeAndVacuum() = synchronized(writeLock) {
        clearAll()
        val db = dbHelper.writable
        for (sql in ChatDbSchema.compact) {
            runCatching { db.execSQL(sql) }
        }
    }

    companion object {
        private const val MAX_BFS_FRONTIER_PER_HOP = 128

        private val WHITESPACE_REGEX = Regex("\\s+")
        private val NON_ALNUM_REGEX = Regex("[^\\p{L}\\p{N}]+")
        private val PREF_REGEX = Regex(
            "(?i:\\b(?:prefers?|likes?|loves?|uses?|drinks?|enjoys?))\\s+([\\p{L}\\p{N}][\\p{L}\\p{N}\\s\\-]{1,42}?)(?=\\s+(?:and|but|while|with|in|at|for|on|to)\\b|[.,;]|$)",
        )
        private val PROJECT_REGEX = Regex(
            "(?i:\\b(?:works? on|working on|building|preparing for|leading|developing|shipping|milestones? for))\\s+([\\p{L}\\p{N}][\\p{L}\\p{N}\\s\\-]{1,45}?)(?=\\s+(?:with|in|at|by|for|before)\\b|[.,;]|$)",
        )
        // Case-insensitive flag is strictly scoped to the trigger phrase so [A-Z] matches proper nouns only.
        private val PLACE_REGEX = Regex(
            "(?i:\\b(?:lives? in|located in|based in|from|commutes? to|travelling to|traveling to|in))\\s+([A-Z][\\p{L}\\-]{1,24}(?:\\s+[A-Z][\\p{L}\\-]{1,24}){0,2})",
        )
        private val PERSON_REGEX = Regex(
            "(?i:\\b(?:with|mentor|manager|teammate|friend|sister|brother|mom|dad|doctor|colleague|promised|promise|told|owe|send to|reply to|follow up with))\\s+(?:(?:Dr|Mr|Ms|Mrs|Prof)\\.\\s+)?([A-Z][\\p{L}]{1,24}(?:\\s+[A-Z][\\p{L}]{1,24})?)",
        )
        private val COMMITMENT_REGEX = Regex(
            "(?i)(?:\\b(?:promised|promise|i'll|i will|commit(?:ted)? to|need to (?:send|submit|finish|deliver|call|reply)|owe|agreed to|deadline|due(?:\\s+(?:by|on))?)\\b|약속|기한|제출|보내기로)",
        )

        fun canonicalKey(label: String, type: KgNodeType): String =
            "${type.wire}:${label.trim().lowercase().replace(NON_ALNUM_REGEX, "_")}"

        fun classifyTier(memory: Memory): MemoryTier = when (memory.kind) {
            MemoryKind.HABIT -> MemoryTier.PREFERENCE
            MemoryKind.TODO -> MemoryTier.TEMPORAL
            MemoryKind.ME, MemoryKind.PERSON, MemoryKind.PLACE ->
                if (!memory.date.isNullOrBlank()) MemoryTier.TEMPORAL else MemoryTier.SEMANTIC
            MemoryKind.APP_TIP -> MemoryTier.EPISODIC
        }

        /** Pure on-device relation extractor usable in unit tests and offline mode. */
        fun extractTriples(memory: Memory): List<ExtractedTriple> {
            val text = memory.text.trim()
            if (text.isEmpty()) return emptyList()
            val out = mutableListOf<ExtractedTriple>()

            val prefMatch = PREF_REGEX.find(text)
            if (prefMatch != null) {
                val obj = prefMatch.groupValues[1].trim().trimEnd('.', ',', ';')
                if (obj.isNotEmpty()) {
                    out += ExtractedTriple("User", KgNodeType.PERSON, "prefers", obj, KgNodeType.PREFERENCE)
                }
            }

            val projectMatch = PROJECT_REGEX.find(text)
            val projectName = projectMatch?.groupValues?.get(1)?.trim()?.trimEnd('.', ',', ';')?.takeIf { it.isNotEmpty() }
            if (projectName != null) {
                out += ExtractedTriple("User", KgNodeType.PERSON, "works_on", projectName, KgNodeType.PROJECT)
            }

            val placeMatch = PLACE_REGEX.find(text)
            if (placeMatch != null) {
                val obj = placeMatch.groupValues[1].trim().trimEnd('.', ',', ';')
                if (obj.length >= 3) {
                    out += ExtractedTriple("User", KgNodeType.PERSON, "associated_place", obj, KgNodeType.PLACE)
                }
            }

            val withPerson = PERSON_REGEX.find(text)
            val personName = withPerson?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
            if (personName != null) {
                out += ExtractedTriple("User", KgNodeType.PERSON, "knows", personName, KgNodeType.PERSON)
                if (projectName != null) {
                    out += ExtractedTriple(projectName, KgNodeType.PROJECT, "collaborator", personName, KgNodeType.PERSON)
                }
            }

            val isCommitment = memory.kind == MemoryKind.TODO ||
                !memory.due.isNullOrBlank() ||
                COMMITMENT_REGEX.containsMatchIn(text)
            if (isCommitment) {
                val label = text.take(64)
                out += ExtractedTriple("User", KgNodeType.PERSON, "committed_to", label, KgNodeType.COMMITMENT)
                if (personName != null) {
                    out += ExtractedTriple(label, KgNodeType.COMMITMENT, "promised_to", personName, KgNodeType.PERSON)
                }
                if (projectName != null) {
                    out += ExtractedTriple(label, KgNodeType.COMMITMENT, "for_project", projectName, KgNodeType.PROJECT)
                }
            }

            if (out.isEmpty()) {
                val fallbackType = when (memory.kind) {
                    MemoryKind.PERSON -> KgNodeType.PERSON
                    MemoryKind.PLACE -> KgNodeType.PLACE
                    MemoryKind.HABIT -> KgNodeType.PREFERENCE
                    MemoryKind.TODO -> KgNodeType.COMMITMENT
                    MemoryKind.APP_TIP -> KgNodeType.APP
                    MemoryKind.ME -> KgNodeType.TOPIC
                }
                val rel = when (memory.kind) {
                    MemoryKind.PERSON -> "knows"
                    MemoryKind.PLACE -> "visited_or_saved"
                    MemoryKind.HABIT -> "habit"
                    MemoryKind.TODO -> "committed_to"
                    MemoryKind.APP_TIP -> "uses_app"
                    MemoryKind.ME -> "about_self"
                }
                out += ExtractedTriple("User", KgNodeType.PERSON, rel, text.take(64), fallbackType, 0.8f)
            }
            return out
        }
    }
}
