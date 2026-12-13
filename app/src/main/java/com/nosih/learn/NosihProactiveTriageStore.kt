/**
 * Encrypted local proactive notification triage store integrating TopicPool and ContactPool scoring with privacy-first PII scrubbing.
 */
package com.nosih.learn

import android.content.Context
import com.nosih.core.proactive.ContactPool
import com.nosih.core.proactive.ContactPoolData
import com.nosih.core.proactive.ContactRelation
import com.nosih.core.proactive.ContactSignal
import com.nosih.core.proactive.ContactType
import com.nosih.core.proactive.LearnEvent
import com.nosih.core.proactive.LearnOutcome
import com.nosih.core.proactive.LearnSignal
import com.nosih.core.proactive.NoticeEntry
import com.nosih.core.proactive.NoticeJournal
import com.nosih.core.proactive.NoticeJournalData
import com.nosih.core.proactive.NoticeRecord
import com.nosih.core.proactive.ObservedContact
import com.nosih.core.proactive.ObservedTopic
import com.nosih.core.proactive.TopicKind
import com.nosih.core.proactive.TopicPool
import com.nosih.core.proactive.TopicPoolData
import com.nosih.core.workspace.AtomicFiles
import com.nosih.privacy.EncryptedStorageCodec
import com.nosih.privacy.PrivacyGuardian
import java.io.File
import java.time.ZoneId
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class TriagePriority {
    URGENT,
    DIGEST,
    LOW_NOISE,
    SUPPRESSED,
}

data class NotificationTriageDecision(
    val priority: TriagePriority,
    val score: Double,
    val matchedTopicLabels: List<String>,
    val matchedContactName: String?,
    val matchedRelation: ContactRelation?,
    val reason: String,
    val storedInJournal: Boolean,
)

data class ProactiveDigestInput(
    val sinceMs: Long,
    val untilMs: Long,
    val entries: List<NoticeEntry>,
    val topTopics: List<ObservedTopic>,
    val topContacts: List<ObservedContact>,
)

data class ProactiveTriageStats(
    val topicCount: Int,
    val establishedTopicCount: Int,
    val contactCount: Int,
    val journalEntryCount: Int,
    val pendingJournalCount: Int,
)

/**
 * Local encrypted proactive triage store under `filesDir/nosih/learn/proactive/`.
 * Implements NOSIH's `TopicPoolFile`, `ContactPoolFile`, and `NoticeJournalFile` so NOSIH
 * prioritizes proactive digests and reduces notification noise 100% locally without cloud telemetry.
 */
class NosihProactiveTriageStore(
    val rootDir: File,
    private val privacyGuardian: PrivacyGuardian? = null,
    private val storageCodec: EncryptedStorageCodec? = null,
    private val encryptAtRest: Boolean = true,
    private val zoneProvider: () -> ZoneId = ZoneId::systemDefault,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    constructor(
        context: Context,
        privacyGuardian: PrivacyGuardian? = null,
        storageCodec: EncryptedStorageCodec? = null,
        encryptAtRest: Boolean = true,
    ) : this(
        rootDir = File(context.filesDir, "nosih/learn/proactive"),
        privacyGuardian = privacyGuardian,
        storageCodec = storageCodec,
        encryptAtRest = encryptAtRest,
    )

    private val lock = Any()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private val topicFile: File get() = File(rootDir, "topic_pool.enc.json")
    private val contactFile: File get() = File(rootDir, "contact_pool.enc.json")
    private val journalFile: File get() = File(rootDir, "notice_journal.enc.json")

    private var topicPool: TopicPool = loadTopicPool()
    private var contactPool: ContactPool = loadContactPool()
    private var noticeJournal: NoticeJournal = loadNoticeJournal()
    private var eventSeq: Long = 0L

    /**
     * Evaluates an incoming notification locally, updates the encrypted [NoticeJournal],
     * [TopicPool], and [ContactPool], and returns a noise-reduction [NotificationTriageDecision].
     */
    fun ingestAndTriageNotification(
        key: String,
        packageName: String,
        title: String,
        bodyText: String,
        sender: String? = null,
        isGroup: Boolean? = null,
        postedAtMs: Long = clock(),
    ): NotificationTriageDecision = synchronized(lock) {
        if (!LearnPrivacySanitizer.isPackagePermitted(packageName, privacyGuardian)) {
            return NotificationTriageDecision(
                priority = TriagePriority.SUPPRESSED,
                score = 0.0,
                matchedTopicLabels = emptyList(),
                matchedContactName = null,
                matchedRelation = null,
                reason = "Blocked sensitive app package ($packageName) excluded from proactive learning.",
                storedInJournal = false,
            )
        }

        if (LearnPrivacySanitizer.containsSecret(title) || LearnPrivacySanitizer.containsSecret(bodyText)) {
            return NotificationTriageDecision(
                priority = TriagePriority.URGENT,
                score = 0.85,
                matchedTopicLabels = emptyList(),
                matchedContactName = null,
                matchedRelation = null,
                reason = "Transient security/OTP alert kept out of persistent journal.",
                storedInJournal = false,
            )
        }

        val cleanTitle = LearnPrivacySanitizer.redactText(title)
        val cleanBody = LearnPrivacySanitizer.redactText(bodyText)
        val cleanSender = sender?.let { LearnPrivacySanitizer.redactText(it).takeIf { s -> s.isNotBlank() && s != "[REDACTED]" } }

        val record = NoticeRecord(
            key = key,
            packageName = packageName,
            postedAtMs = postedAtMs,
            title = cleanTitle,
            text = cleanBody,
            sender = cleanSender,
            group = isGroup,
        )
        val addedCount = noticeJournal.add(record)
        noticeJournal.expire()
        saveNoticeJournal()

        val extractedTopics = PrivacyGuardian.extractSafeTopics("$cleanTitle $cleanBody")
        val now = clock()
        val zone = zoneProvider()

        val learnEvent = LearnEvent(
            seq = ++eventSeq,
            key = key,
            packageName = packageName,
            postedAtMs = postedAtMs,
            title = cleanTitle,
            text = cleanBody,
            group = isGroup,
        )

        val matchedTopics = ArrayList<String>()
        var topicsByEvent: Map<Int, Set<String>> = emptyMap()
        if (extractedTopics.isNotEmpty()) {
            val signals = extractedTopics.take(3).map { topicLabel ->
                val existing = topicPool.all().firstOrNull {
                    it.label.equals(topicLabel, ignoreCase = true)
                }
                if (existing != null) {
                    LearnSignal(events = listOf(0), topicId = existing.id)
                } else {
                    LearnSignal(
                        events = listOf(0),
                        newKind = inferTopicKind(topicLabel),
                        newLabel = topicLabel,
                    )
                }
            }
            val topicApplied = topicPool.apply(
                packageName = packageName,
                signals = signals,
                events = listOf(learnEvent),
                nowMs = now,
                zone = zone,
                allowSensitive = false,
            )
            topicsByEvent = topicApplied.byEvent
            saveTopicPool()
            matchedTopics += extractedTopics.take(3)
        }

        if (cleanTitle.isNotBlank() && cleanTitle != "[REDACTED]") {
            val contactSignal = ContactSignal(
                events = listOf(0),
                type = if (isGroup == true) ContactType.Group else ContactType.Person,
                relation = ContactRelation.Unknown,
            )
            contactPool.apply(
                signals = listOf(contactSignal),
                events = listOf(learnEvent),
                topicsByEvent = topicsByEvent,
                nowMs = now,
                zone = zone,
                allowSensitive = false,
            )
            saveContactPool()
        }

        val matchingContact = contactPool.all().firstOrNull {
            it.packageName == packageName && it.name.equals(cleanTitle, ignoreCase = true)
        }
        val rawTopicScore = matchedTopics.maxOfOrNull { label ->
            val s = topicPool.all().firstOrNull { it.label.equals(label, ignoreCase = true) }?.score(now) ?: 0.0
            if (s.isFinite()) s else 0.0
        } ?: 0.0
        val topicScore = if (rawTopicScore.isFinite()) rawTopicScore.coerceAtLeast(0.0) else 0.0
        val contactBoost = when (matchingContact?.relation) {
            ContactRelation.Family, ContactRelation.Partner -> 0.55
            ContactRelation.Colleague -> 0.35
            ContactRelation.Friend -> 0.25
            else -> if (matchingContact?.established == true) 0.20 else 0.0
        }
        val urgencyKeywordBoost = if (URGENT_KEYWORDS.containsMatchIn("$cleanTitle $cleanBody")) 0.45 else 0.0
        val promoPenalty = if (PROMO_NOISE_KEYWORDS.containsMatchIn("$cleanTitle $cleanBody")) -0.45 else 0.0

        val rawComposite = 0.30 + (topicScore * 0.15).coerceAtMost(0.35) + contactBoost + urgencyKeywordBoost + promoPenalty
        val compositeScore = if (rawComposite.isFinite()) rawComposite.coerceIn(0.0, 1.0) else 0.30

        val priority = when {
            compositeScore >= 0.72 -> TriagePriority.URGENT
            compositeScore >= 0.38 -> TriagePriority.DIGEST
            compositeScore >= 0.15 -> TriagePriority.LOW_NOISE
            else -> TriagePriority.SUPPRESSED
        }

        val reason = when (priority) {
            TriagePriority.URGENT -> "High-priority contact or time-sensitive alert."
            TriagePriority.DIGEST -> "Queued for proactive local digest."
            TriagePriority.LOW_NOISE -> "Low-priority update batched quietly."
            TriagePriority.SUPPRESSED -> "Promotional or repetitive noise suppressed locally."
        }

        NotificationTriageDecision(
            priority = priority,
            score = compositeScore,
            matchedTopicLabels = matchedTopics,
            matchedContactName = matchingContact?.name,
            matchedRelation = matchingContact?.relation,
            reason = reason,
            storedInJournal = addedCount > 0,
        )
    }

    /**
     * Records user engagement (opened vs. dismissed) for topic ranking calibration.
     */
    fun recordUserFeedback(topicIds: Set<String>, opened: Boolean): Boolean = synchronized(lock) {
        val outcome = if (opened) LearnOutcome.Opened else LearnOutcome.Dismissed
        val changed = topicPool.addOutcome(topicIds, outcome, allowSensitive = false)
        if (changed) saveTopicPool()
        changed
    }

    /**
     * Allows the user to explicitly tag a known contact's relation (e.g., Family, Colleague).
     */
    fun setContactRelation(contactId: String, relation: ContactRelation?): Boolean = synchronized(lock) {
        val changed = contactPool.setRelation(contactId, relation)
        if (changed) saveContactPool()
        changed
    }

    fun deleteTopic(topicId: String): Boolean = synchronized(lock) {
        val changed = topicPool.delete(topicId)
        if (changed) {
            contactPool.forgetTopics(setOf(topicId))
            saveTopicPool()
            saveContactPool()
        }
        changed
    }

    fun deleteContact(contactId: String): Boolean = synchronized(lock) {
        val changed = contactPool.delete(contactId)
        if (changed) saveContactPool()
        changed
    }

    fun listTopics(limit: Int = 25): List<ObservedTopic> = synchronized(lock) {
        if (limit <= 0) return emptyList()
        topicPool.strongest(nowMs = clock(), limit = limit, includeSensitive = false)
    }

    fun listContacts(limit: Int = 25): List<ObservedContact> = synchronized(lock) {
        if (limit <= 0) return emptyList()
        val now = clock()
        contactPool.all()
            .filter { !it.sensitive }
            .sortedByDescending { c -> c.score(now).let { if (it.isFinite()) it else Double.NEGATIVE_INFINITY } }
            .take(limit)
    }

    /**
     * Builds the local input payload for a proactive morning/evening digest.
     */
    fun buildDigestInput(
        sinceMs: Long = clock() - DEFAULT_DIGEST_WINDOW_MS,
        untilMs: Long = clock(),
        topicLimit: Int = 10,
        contactLimit: Int = 10,
    ): ProactiveDigestInput = synchronized(lock) {
        noticeJournal.expire()
        val safeTopicLimit = topicLimit.coerceAtLeast(0)
        val safeContactLimit = contactLimit.coerceAtLeast(0)
        ProactiveDigestInput(
            sinceMs = sinceMs,
            untilMs = untilMs,
            entries = noticeJournal.between(sinceMs, untilMs),
            topTopics = if (safeTopicLimit == 0) {
                emptyList()
            } else {
                topicPool.strongest(nowMs = untilMs, limit = safeTopicLimit, includeSensitive = false)
            },
            topContacts = if (safeContactLimit == 0) {
                emptyList()
            } else {
                contactPool.all()
                    .filter { !it.sensitive }
                    .sortedByDescending { c -> c.score(untilMs).let { if (it.isFinite()) it else Double.NEGATIVE_INFINITY } }
                    .take(safeContactLimit)
            },
        )
    }

    fun markDigestDelivered(entries: List<NoticeEntry>) = synchronized(lock) {
        if (noticeJournal.markNoted(entries)) {
            saveNoticeJournal()
        }
    }

    fun maintain(nowMs: Long = clock()) = synchronized(lock) {
        val droppedTopics = topicPool.maintain(nowMs)
        val liveTopicIds = topicPool.all().map { it.id }.toSet()
        val contactsChanged = contactPool.maintain(nowMs, liveTopicIds)
        val journalExpired = noticeJournal.expire()
        if (droppedTopics.isNotEmpty()) saveTopicPool()
        if (contactsChanged) saveContactPool()
        if (journalExpired) saveNoticeJournal()
    }

    fun stats(): ProactiveTriageStats = synchronized(lock) {
        val allTopics = topicPool.all()
        ProactiveTriageStats(
            topicCount = allTopics.size,
            establishedTopicCount = allTopics.count { it.established },
            contactCount = contactPool.all().size,
            journalEntryCount = noticeJournal.size,
            pendingJournalCount = noticeJournal.pendingCount,
        )
    }

    fun clearAll() = synchronized(lock) {
        topicPool.clear()
        contactPool.clear()
        noticeJournal.clear()
        saveTopicPool()
        saveContactPool()
        saveNoticeJournal()
    }

    private fun inferTopicKind(label: String): TopicKind {
        val lower = label.lowercase()
        return when {
            lower in setOf("delivery", "package", "commute", "bill", "flight", "train", "calendar", "meeting") ->
                TopicKind.Routine
            lower in setOf("order", "cart", "deal", "price", "shopping", "groceries") ->
                TopicKind.Shopping
            lower in setOf("subscription", "service", "support", "ticket") ->
                TopicKind.Service
            else -> TopicKind.Interest
        }
    }

    private fun loadTopicPool(): TopicPool {
        val text = readEncryptedOrPlain(topicFile) ?: return TopicPool()
        return runCatching {
            TopicPool(json.decodeFromString(TopicPoolData.serializer(), text))
        }.getOrElse {
            AtomicFiles.quarantine(topicFile, AtomicFiles.Quarantine.MoveBroken)
            TopicPool()
        }
    }

    private fun loadContactPool(): ContactPool {
        val text = readEncryptedOrPlain(contactFile) ?: return ContactPool()
        return runCatching {
            ContactPool(json.decodeFromString(ContactPoolData.serializer(), text))
        }.getOrElse {
            AtomicFiles.quarantine(contactFile, AtomicFiles.Quarantine.MoveBroken)
            ContactPool()
        }
    }

    private fun loadNoticeJournal(): NoticeJournal {
        val text = readEncryptedOrPlain(journalFile) ?: return NoticeJournal(clock = clock)
        return runCatching {
            NoticeJournal(
                data = json.decodeFromString(NoticeJournalData.serializer(), text),
                clock = clock,
            )
        }.getOrElse {
            AtomicFiles.quarantine(journalFile, AtomicFiles.Quarantine.MoveBroken)
            NoticeJournal(clock = clock)
        }
    }

    private fun saveTopicPool() {
        writeEncryptedOrPlain(topicFile, json.encodeToString(topicPool.data()))
    }

    private fun saveContactPool() {
        writeEncryptedOrPlain(contactFile, json.encodeToString(contactPool.data()))
    }

    private fun saveNoticeJournal() {
        writeEncryptedOrPlain(journalFile, json.encodeToString(noticeJournal.data()))
    }

    private fun readEncryptedOrPlain(file: File): String? {
        if (!file.isFile) return null
        return runCatching {
            val raw = file.readText(Charsets.UTF_8)
            if (storageCodec != null && storageCodec.isEncrypted(raw)) {
                // Return null on transient keystore decryption failure instead of empty string
                // so callers do not quarantine and destroy valid encrypted user data.
                storageCodec.decryptField(raw).takeIf { it.isNotBlank() }
            } else {
                raw
            }
        }.getOrNull()
    }

    private fun writeEncryptedOrPlain(file: File, plainJson: String) {
        file.parentFile?.mkdirs()
        val codec = storageCodec
        val payload = if (encryptAtRest && codec != null) {
            runCatching { codec.encryptField(plainJson) }.getOrNull() ?: return
        } else {
            plainJson
        }
        AtomicFiles.write(
            target = file,
            bytes = payload.toByteArray(Charsets.UTF_8),
            durable = true,
            move = AtomicFiles.Move.AtomicThenRename,
            fallback = AtomicFiles.Fallback.WriteDirect,
        )
    }

    companion object {
        private const val DEFAULT_DIGEST_WINDOW_MS = 12 * 3_600_000L
        private val URGENT_KEYWORDS = Regex(
            """(?i)\b(urgent|asap|emergency|flight\s+delayed|gate\s+change|arriving\s+now|out\s+for\s+delivery|missed\s+call|deadline|reminder)\b""",
        )
        private val PROMO_NOISE_KEYWORDS = Regex(
            """(?i)\b(flat\s+\d+%\s+off|sale\s+ends|coupon|cashback\s+offer|sponsored|flash\s+deal|limited\s+time\s+offer|unsubscribe)\b""",
        )
    }
}
