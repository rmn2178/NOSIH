/**
 * On-device situational context & Message/Commitment Intelligence engine fusing time phase,
 * power/thermal state, privacy-authorized topics & contacts, unanswered 1:1 messages,
 * promises/commitments, deadlines, and active project progress into compact prompt blocks.
 */
package com.nosih.context

import android.content.Context
import com.nosih.NosihRuntime
import com.nosih.chat.ChatDb
import com.nosih.compute.AdaptiveComputeOrchestrator
import com.nosih.kg.KgNodeType
import com.nosih.kg.SqliteKnowledgeGraphStore
import com.nosih.memory.Confidence
import com.nosih.memory.Memory
import com.nosih.memory.MemoryKind
import com.nosih.memory.MemorySecrets
import com.nosih.memory.MemoryStore
import com.nosih.privacy.PrivacyGuardian
import com.nosih.sensor.SensorIntelligenceEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Summary of an unanswered 1:1 message awaiting the user's reply (NOSIH Sections 4 & 8).
 * Never exposes raw sensitive bodies; relies on privacy-checked notification summaries.
 */
data class UnansweredMessageSummary(
    val sender: String,
    val appLabel: String,
    val packageName: String,
    val summary: String,
    val postedAt: Long,
)

/**
 * Structured representation of a user commitment, promise, or deadline across apps and chats
 * (NOSIH Sections 4, 8 & 9 — e.g. "Remind me what I promised him").
 */
data class CommitmentRecord(
    val memoryId: Long?,
    val text: String,
    val person: String? = null,
    val due: String? = null,
    val source: String = "memory",
    val updatedAt: Long = 0L,
) {
    fun toCompactLine(): String = buildString {
        append(text)
        if (!person.isNullOrBlank() && !text.contains(person, ignoreCase = true)) {
            append(" [with ").append(person).append(']')
        }
        if (!due.isNullOrBlank()) {
            append(" (due ").append(due).append(')')
        }
    }
}

data class ContextSnapshot(
    val timePhase: String,
    val localDateTimeLabel: String,
    val chargingState: String,
    val topTopics: List<String>,
    val frequentContacts: List<String>,
    val activeCommitments: List<String>,
    val profilePreferences: Map<String, String>,
    val sensorSummary: String? = null,
    val unansweredMessages: List<UnansweredMessageSummary> = emptyList(),
    val activeProjects: List<String> = emptyList(),
    val commitmentRecords: List<CommitmentRecord> = emptyList(),
) {
    fun toPromptBlock(): String = buildString {
        appendLine("[NOSIH Live Context Intelligence]")
        appendLine("- Time: $localDateTimeLabel ($timePhase) | Power: $chargingState")
        if (!sensorSummary.isNullOrBlank()) {
            appendLine("- Authorized Sensors: $sensorSummary")
        }
        if (profilePreferences.isNotEmpty()) {
            val prefs = profilePreferences.entries.take(5).joinToString("; ") { "${it.key}=${it.value}" }
            appendLine("- Encrypted User Profile: $prefs")
        }
        if (activeCommitments.isNotEmpty()) {
            appendLine("- Active Commitments & Promises: ${activeCommitments.take(5).joinToString(" | ")}")
        }
        if (unansweredMessages.isNotEmpty()) {
            val pending = unansweredMessages.take(4).joinToString(" | ") { msg ->
                val detail = msg.summary.takeIf { it.isNotBlank() }?.let { ": ${it.take(64)}" }.orEmpty()
                "${msg.sender} (${msg.appLabel})$detail"
            }
            appendLine("- Unanswered 1:1 Messages: $pending")
        }
        if (activeProjects.isNotEmpty()) {
            appendLine("- Active Projects: ${activeProjects.take(4).joinToString(" | ")}")
        }
        if (topTopics.isNotEmpty()) {
            appendLine("- Recent Authorized Topics: ${topTopics.take(6).joinToString(", ")}")
        }
        if (frequentContacts.isNotEmpty()) {
            appendLine("- Frequent Contacts: ${frequentContacts.take(5).joinToString(", ")}")
        }
    }.trim()
}

/**
 * NOSIH Context Intelligence Engine (Core Technology #6).
 * Synthesizes authorized smartphone signals—time/day phase, device power/charging state,
 * optional authorized [SensorIntelligenceEngine] readings, per-app privacy-checked `topic_pool` &
 * `contact_pool` aggregates, unanswered 1:1 messages, confirmed commitments/promises & deadlines,
 * active Personal Knowledge Graph projects, and AES-256-GCM decrypted user profile preferences—
 * entirely on-device without sending raw data to the cloud.
 */
class ContextIntelligenceEngine(
    context: Context,
    private val memoryStore: MemoryStore,
    private val privacyGuardian: PrivacyGuardian,
    private val orchestrator: AdaptiveComputeOrchestrator,
    sensorEngine: SensorIntelligenceEngine? = null,
    private val kgStore: SqliteKnowledgeGraphStore? = null,
) {
    private val dbHelper = ChatDb.get(context.applicationContext)

    @Volatile
    private var attachedSensorEngine: SensorIntelligenceEngine? = sensorEngine

    private val _latestSnapshot = MutableStateFlow<ContextSnapshot?>(null)
    val latestSnapshot: StateFlow<ContextSnapshot?> = _latestSnapshot.asStateFlow()

    /** Attaches or detaches [SensorIntelligenceEngine] so context snapshots reflect authorized sensors. */
    fun attachSensorEngine(engine: SensorIntelligenceEngine?) {
        attachedSensorEngine = engine
    }

    suspend fun captureSnapshot(): ContextSnapshot = withContext(Dispatchers.IO) {
        val now = ZonedDateTime.now()
        val hour = now.hour
        val phase = when (hour) {
            in 5..11 -> "morning"
            in 12..16 -> "afternoon"
            in 17..21 -> "evening"
            else -> "night"
        }
        val label = now.format(TIME_LABEL_FORMATTER)
        val telemetry = orchestrator.sampleTelemetry()
        val safeBattery = if (telemetry.batteryPercent.isFinite()) telemetry.batteryPercent.toInt().coerceIn(0, 100) else 0
        val safeTemp = if (telemetry.batteryTempCelsius.isFinite()) telemetry.batteryTempCelsius else 0f
        val powerStr = "$safeBattery% (${if (telemetry.isCharging) "charging" else "battery"}, ${String.format(Locale.US, "%.1f", safeTemp)}°C)"

        val topics = queryAuthorizedTopics(limit = 6)
        val contacts = queryAuthorizedContacts(limit = 5)
        val commitmentRecords = queryCommitments(personOrTopic = null, limit = 6)
        val commitments = commitmentRecords.take(5).map { it.toCompactLine() }
        val unansweredMessages = queryUnansweredMessages(windowHours = 48L, limit = 5)
        val activeProjects = queryActiveProjects(limit = 5)

        val prefs = try {
            privacyGuardian.readAllDecryptedProfile()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            emptyMap()
        }

        val sensorSummary = try {
            val sensors = attachedSensorEngine
            when {
                sensors == null -> null
                sensors.allSensorsPaused.value -> "Paused by user kill-switch"
                else -> {
                    val cached = sensors.latestSnapshot.value
                    val isFresh = cached != null &&
                        !cached.allSensorsPaused &&
                        (System.currentTimeMillis() - cached.capturedAtMs) <= SENSOR_CACHE_TTL_MS
                    val snap = if (isFresh) {
                        cached
                    } else {
                        sensors.captureAuthorizedSnapshot(
                            sampleWindowMs = 150L,
                            includeFreshLocation = false,
                        )
                    }
                    snap.toCompactSummary()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

        ContextSnapshot(
            timePhase = phase,
            localDateTimeLabel = label,
            chargingState = powerStr,
            topTopics = topics,
            frequentContacts = contacts,
            activeCommitments = commitments,
            profilePreferences = prefs,
            sensorSummary = sensorSummary,
            unansweredMessages = unansweredMessages,
            activeProjects = activeProjects,
            commitmentRecords = commitmentRecords,
        ).also { _latestSnapshot.value = it }
    }

    /**
     * Queries confirmed promises, commitments, and deadlines across saved memories and the
     * Personal Knowledge Graph (NOSIH Sections 4, 8 & 9 — e.g. "Remind me what I promised Rahul").
     *
     * Only confirmed (`Confidence.SURE`), secret-free records are returned.
     */
    suspend fun queryCommitments(
        personOrTopic: String? = null,
        limit: Int = 10,
    ): List<CommitmentRecord> = withContext(Dispatchers.IO) {
        val safeLimit = limit.coerceIn(0, 50)
        if (safeLimit == 0) return@withContext emptyList()
        val filterQuery = personOrTopic?.trim()?.lowercase(Locale.US).orEmpty()
        val filterTokens = if (filterQuery.isEmpty()) {
            emptyList()
        } else {
            filterQuery.split(TOKEN_SPLIT_REGEX).filter { it.length >= 2 }.distinct()
        }

        val records = LinkedHashMap<String, CommitmentRecord>()

        // 1. Confirmed TODOs and promise/commitment memories from SqliteMemoryStore.
        val memories = try {
            memoryStore.observeOnce()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            emptyList()
        }

        for (mem in memories) {
            if (mem.confidence != Confidence.SURE) continue
            if (!MemorySecrets.isSafeForTraining(mem.text)) continue
            val isCommitment = mem.kind == MemoryKind.TODO ||
                !mem.due.isNullOrBlank() ||
                PROMISE_COMMITMENT_REGEX.containsMatchIn(mem.text)
            if (!isCommitment) continue

            val person = extractPromisedPerson(mem.text)
            val record = CommitmentRecord(
                memoryId = mem.id,
                text = mem.text,
                person = person,
                due = mem.due?.takeIf { it.isNotBlank() },
                source = mem.origin?.takeIf { it.isNotBlank() } ?: "memory",
                updatedAt = mem.updatedAt,
            )
            if (matchesFilter(record, filterTokens)) {
                records[mem.text.lowercase(Locale.US)] = record
            }
        }

        // 2. Supplement with PKG COMMITMENT nodes (encrypted summaries decrypted via SqliteKnowledgeGraphStore).
        val activeKg = resolveKnowledgeGraph()
        if (activeKg != null) {
            val kgNodes = try {
                activeKg.nodesByType(KgNodeType.COMMITMENT, limit = 30)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                emptyList()
            }
            for (node in kgNodes) {
                val text = node.summary.takeIf { it.isNotBlank() } ?: node.label
                if (!MemorySecrets.isSafeForTraining(text)) continue
                val key = text.lowercase(Locale.US)
                if (key in records) continue
                val record = CommitmentRecord(
                    memoryId = null,
                    text = text,
                    person = extractPromisedPerson(text),
                    due = null,
                    source = "kg:${node.sourceTag}",
                    updatedAt = node.updatedAt,
                )
                if (matchesFilter(record, filterTokens)) {
                    records[key] = record
                }
            }
        }

        // Prioritize entries with explicit due dates, then newest updated.
        records.values
            .sortedWith(
                compareByDescending<CommitmentRecord> { !it.due.isNullOrBlank() }
                    .thenByDescending { it.updatedAt },
            )
            .take(safeLimit)
    }

    /**
     * Queries unanswered 1:1 messages from `notifications` + `notification_facts` within [windowHours],
     * respecting per-app `PrivacyGuardian` context-reading permissions and secret scrubbing.
     */
    suspend fun queryUnansweredMessages(
        windowHours: Long = 48L,
        limit: Int = 8,
    ): List<UnansweredMessageSummary> = withContext(Dispatchers.IO) {
        val safeLimit = limit.coerceIn(0, 50)
        if (safeLimit == 0) return@withContext emptyList()
        val cutoffMs = System.currentTimeMillis() - windowHours.coerceIn(1L, 168L) * 3_600_000L
        val out = mutableListOf<UnansweredMessageSummary>()
        try {
            dbHelper.readable.rawQuery(
                "SELECT n.package, n.app_label, n.title, f.summary, n.posted_at " +
                    "FROM notifications n " +
                    "INNER JOIN notification_facts f ON n.key = f.key " +
                    "WHERE n.removed_at IS NULL AND n.is_group = 0 AND n.posted_at >= ? " +
                    "AND f.needs_reply = 1 AND lower(coalesce(f.sender, '')) = 'person' " +
                    "ORDER BY n.posted_at DESC LIMIT ?",
                arrayOf(cutoffMs.toString(), (safeLimit * 2).toString()),
            ).use { c ->
                val seenSenders = HashSet<String>()
                while (c.moveToNext() && out.size < safeLimit) {
                    val pkg = c.getString(0)?.trim().orEmpty()
                    if (!isAppContextAllowed(pkg)) continue
                    val appLabel = c.getString(1)?.trim().orEmpty().ifEmpty { pkg.substringAfterLast('.') }
                    val sender = c.getString(2)?.trim().orEmpty()
                    if (sender.isEmpty()) continue
                    val rawSummary = c.getString(3)?.trim().orEmpty()
                    val safeSummary = if (rawSummary.isNotEmpty() && MemorySecrets.isSafeForTraining(rawSummary)) {
                        rawSummary.take(100)
                    } else {
                        ""
                    }
                    val postedAt = c.getLong(4)
                    val dedupeKey = "$pkg:${sender.lowercase(Locale.US)}"
                    if (seenSenders.add(dedupeKey)) {
                        out += UnansweredMessageSummary(
                            sender = sender,
                            appLabel = appLabel,
                            packageName = pkg,
                            summary = safeSummary,
                            postedAt = postedAt,
                        )
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Gracefully return partial/empty list if notification tables are unavailable.
        }
        out
    }

    private fun queryAuthorizedTopics(limit: Int): List<String> {
        val topics = mutableListOf<String>()
        try {
            dbHelper.readable.rawQuery(
                "SELECT label, app_package FROM topic_pool ORDER BY mention_count DESC, last_seen_at DESC LIMIT ?",
                arrayOf((limit * 3).toString()),
            ).use { c ->
                while (c.moveToNext() && topics.size < limit) {
                    val value = c.getString(0)?.trim()
                    val pkg = c.getString(1)?.trim().orEmpty()
                    if (!value.isNullOrEmpty() && isAppContextAllowed(pkg) && value !in topics) {
                        topics += value
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
        }
        return topics
    }

    private fun queryAuthorizedContacts(limit: Int): List<String> {
        val contacts = mutableListOf<String>()
        try {
            dbHelper.readable.rawQuery(
                "SELECT display_name, app_package FROM contact_pool ORDER BY interaction_count DESC, last_seen_at DESC LIMIT ?",
                arrayOf((limit * 3).toString()),
            ).use { c ->
                while (c.moveToNext() && contacts.size < limit) {
                    val value = c.getString(0)?.trim()
                    val pkg = c.getString(1)?.trim().orEmpty()
                    if (!value.isNullOrEmpty() && isAppContextAllowed(pkg) && value !in contacts) {
                        contacts += value
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
        }
        return contacts
    }

    private fun queryActiveProjects(limit: Int): List<String> {
        val activeKg = resolveKnowledgeGraph() ?: return emptyList()
        return try {
            activeKg.nodesByType(KgNodeType.PROJECT, limit = limit)
                .map { node ->
                    val detail = node.summary.takeIf { it.isNotBlank() && !it.equals(node.label, ignoreCase = true) }
                        ?.take(60)
                    if (detail != null) "${node.label} ($detail)" else node.label
                }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun resolveKnowledgeGraph(): SqliteKnowledgeGraphStore? =
        kgStore ?: if (NosihRuntime.isReady) NosihRuntime.knowledgeGraph else null

    private fun isAppContextAllowed(packageName: String): Boolean {
        if (packageName.isBlank()) return true
        return try {
            privacyGuardian.queryRule(packageName)?.allowReadContext ?: true
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            true
        }
    }

    private fun matchesFilter(record: CommitmentRecord, filterTokens: List<String>): Boolean {
        if (filterTokens.isEmpty()) return true
        val hay = "${record.text} ${record.person.orEmpty()} ${record.due.orEmpty()}".lowercase(Locale.US)
        return filterTokens.any { hay.contains(it) }
    }

    private fun extractPromisedPerson(text: String): String? =
        PROMISED_PERSON_REGEX.find(text)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }

    companion object {
        private val TIME_LABEL_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("EEE, MMM d HH:mm", Locale.US)
        private const val SENSOR_CACHE_TTL_MS = 15_000L
        private val TOKEN_SPLIT_REGEX = Regex("[^\\p{L}\\p{N}]+")
        private val PROMISE_COMMITMENT_REGEX = Regex(
            "(?i)(?:\\b(?:promised|promise|i'll|i will|commit(?:ted)? to|need to (?:send|submit|finish|deliver|call|reply)|owe|agreed to|deadline|due(?:\\s+(?:by|on))?)\\b|약속|기한|제출|보내기로)",
        )
        private val PROMISED_PERSON_REGEX = Regex(
            "(?i:\\b(?:promised|promise|told|owe|for|with|send to|reply to|follow up with))\\s+(?:(?:Dr|Mr|Ms|Mrs|Prof)\\.\\s+)?([A-Z][\\p{L}]{1,24}(?:\\s+[A-Z][\\p{L}]{1,24})?)",
        )
    }
}
