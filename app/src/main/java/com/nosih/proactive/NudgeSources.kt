package com.nosih.proactive

import com.nosih.memory.Confidence
import com.nosih.memory.Memory
import com.nosih.memory.MemorySecrets
import com.nosih.phone.StoredNotification
import com.nosih.routine.UpcomingEvent
import com.nosih.understand.NoticeFact
import com.nosih.understand.ParcelRecord
import com.nosih.understand.PaymentRecord
import java.time.LocalDate
import java.time.MonthDay
import java.time.ZoneId
import java.util.Locale
import kotlin.math.ceil

/** The first message the user typed in a new conversation (what they asked for), and when. */
data class AskRecord(val text: String, val at: Long)

/** How long getting to an event's place takes, estimated from the straight-line distance. */
data class TravelEstimate(val minutes: Int, val lat: Double, val lng: Double, val meters: Double)

/**
 * Everything the nudges look at, read once per check by the Android side. Pure data so the engine is testable.
 * [notifications] are the last day's (removedAt set once one left the shade); [payments] cover about two
 * months; [events] the next day and a half; [memories] only confirmed ones; [travel] is keyed by [leaveKey].
 */
data class NudgeSources(
    val notifications: List<StoredNotification> = emptyList(),
    val payments: List<PaymentRecord> = emptyList(),
    val parcels: List<ParcelRecord> = emptyList(),
    val events: List<UpcomingEvent> = emptyList(),
    val memories: List<Memory> = emptyList(),
    val asks: List<AskRecord> = emptyList(),
    val travel: Map<String, TravelEstimate> = emptyMap(),
    val nextAlarm: Long? = null,
    /** What the analysis understood of [notifications], by key; one not analysed yet is missing. */
    val facts: Map<String, NoticeFact> = emptyMap(),
) {
    companion object {
        /** The travel map's key of an event. */
        fun leaveKey(e: UpcomingEvent): String = "${e.startsAt}:${e.title.hashCode()}"
    }
}

/** Dates the model wrote into memories ("11월 20일", "2026-11-15", "내일", "tomorrow", "Nov 20"). */
object MemoryDates {
    private val ISO = Regex("""(\d{4})-(\d{1,2})-(\d{1,2})""")
    private val KOREAN = Regex("""(\d{1,2})\s*월\s*(\d{1,2})\s*일""")
    private val SLASH = Regex("""^\s*(\d{1,2})\s*[/.]\s*(\d{1,2})\s*\.?\s*$""")
    private val EN_MONTH_DAY = Regex("""(?i)\b(jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*\.?\s+(\d{1,2})(?:st|nd|rd|th)?\b""")
    private val EN_DAY_MONTH = Regex("""(?i)\b(\d{1,2})(?:st|nd|rd|th)?\s+(jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*\.?\b""")
    private val LUNAR = Regex("음력")
    private val EN_MONTHS = mapOf(
        "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "jun" to 6,
        "jul" to 7, "aug" to 8, "sep" to 9, "sept" to 9, "oct" to 10, "nov" to 11, "dec" to 12,
    )

    /** A yearly date (birthday, anniversary) from the memory's date, else its text. Lunar dates are not read. */
    fun monthDay(m: Memory): MonthDay? {
        if (LUNAR.containsMatchIn(m.date.orEmpty()) || (m.date == null && LUNAR.containsMatchIn(m.text))) return null
        m.date?.let { d -> monthDay(d, slash = true)?.let { return it } }
        return monthDay(m.text, slash = false)
    }

    private fun monthDay(s: String, slash: Boolean): MonthDay? {
        ISO.find(s)?.let { m ->
            return runCatching { MonthDay.of(m.groupValues[2].toInt(), m.groupValues[3].toInt()) }.getOrNull()
        }
        KOREAN.find(s)?.let { m ->
            return runCatching { MonthDay.of(m.groupValues[1].toInt(), m.groupValues[2].toInt()) }.getOrNull()
        }
        EN_MONTH_DAY.find(s)?.let { m ->
            val month = EN_MONTHS[m.groupValues[1].lowercase(Locale.US)] ?: return@let
            return runCatching { MonthDay.of(month, m.groupValues[2].toInt()) }.getOrNull()
        }
        EN_DAY_MONTH.find(s)?.let { m ->
            val month = EN_MONTHS[m.groupValues[2].lowercase(Locale.US)] ?: return@let
            return runCatching { MonthDay.of(month, m.groupValues[1].toInt()) }.getOrNull()
        }
        if (slash) {
            SLASH.find(s)?.let { m ->
                return runCatching { MonthDay.of(m.groupValues[1].toInt(), m.groupValues[2].toInt()) }.getOrNull()
            }
        }
        return null
    }

    /**
     * A to-do or commitment's due date: ISO, "M월 d일", English month-day ("Nov 20", "20 Nov"),
     * "M/d" slash date, or Korean/English relative terms (오늘/내일/모레, today/tomorrow/day after tomorrow).
     */
    fun due(m: Memory, zone: ZoneId): LocalDate? {
        val said = java.time.Instant.ofEpochMilli(m.createdAt).atZone(zone).toLocalDate()
        val s = m.due?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        ISO.find(s)?.let { g -> return runCatching { LocalDate.of(g.groupValues[1].toInt(), g.groupValues[2].toInt(), g.groupValues[3].toInt()) }.getOrNull() }
        KOREAN.find(s)?.let { g ->
            val md = runCatching { MonthDay.of(g.groupValues[1].toInt(), g.groupValues[2].toInt()) }.getOrNull() ?: return null
            return nextOn(md, said)
        }
        EN_MONTH_DAY.find(s)?.let { g ->
            val month = EN_MONTHS[g.groupValues[1].lowercase(Locale.US)]
            if (month != null) {
                val md = runCatching { MonthDay.of(month, g.groupValues[2].toInt()) }.getOrNull()
                if (md != null) return nextOn(md, said)
            }
        }
        EN_DAY_MONTH.find(s)?.let { g ->
            val month = EN_MONTHS[g.groupValues[2].lowercase(Locale.US)]
            if (month != null) {
                val md = runCatching { MonthDay.of(month, g.groupValues[1].toInt()) }.getOrNull()
                if (md != null) return nextOn(md, said)
            }
        }
        SLASH.find(s)?.let { g ->
            val md = runCatching { MonthDay.of(g.groupValues[1].toInt(), g.groupValues[2].toInt()) }.getOrNull()
            if (md != null) return nextOn(md, said)
        }
        val lower = s.lowercase(Locale.US)
        return when {
            "모레" in s || "day after tomorrow" in lower -> said.plusDays(2)
            "내일" in s || "tomorrow" in lower -> said.plusDays(1)
            "오늘" in s || "today" in lower || "tonight" in lower || "eod" in lower -> said
            else -> null
        }
    }

    /** The first [md] on or after [from] (Feb 29 falls on Feb 28 in other years). */
    fun nextOn(md: MonthDay, from: LocalDate): LocalDate {
        val thisYear = md.atYear(from.year)
        return if (thisYear < from) md.atYear(from.year + 1) else thisYear
    }

    /** Memories the nudges may use: confirmed, secret-free only, so unverified guesses never reach the user. */
    fun usable(memories: List<Memory>): List<Memory> =
        memories.filter { it.confidence == Confidence.SURE && MemorySecrets.isSafeForTraining(it.text) }
}

/** "같은 종류 부탁": the first sentence without spacing, punctuation or numbers, plus the time of day. */
object AskKinds {
    private val SENTENCE_END = Regex("[.?!\\n。？！]")
    private val NUMBER = Regex("\\d+")
    private val NOT_WORD = Regex("[^\\p{L}#]")

    fun firstSentence(text: String): String = text.split(SENTENCE_END).firstOrNull { it.isNotBlank() }?.trim().orEmpty()

    fun normalize(text: String): String = firstSentence(text).lowercase().replace(NUMBER, "#").replace(NOT_WORD, "")

    /** 아침 5–11시, 낮 11–17시, 저녁 17–22시, 밤. */
    fun band(hour: Int): String = when (hour) {
        in 5..10 -> "아침"
        in 11..16 -> "낮"
        in 17..21 -> "저녁"
        else -> "밤"
    }
}

/** Travel time from the straight-line distance: walking up to 1.5 km, else a city trip (transit or car). */
object Travel {
    private const val WALK_MAX_M = 1500.0
    private const val WALK_M_PER_MIN = 75.0
    private const val TRIP_BASE_MIN = 15.0
    private const val TRIP_MIN_PER_KM = 2.4
    private const val MAX_MIN = 180

    fun minutes(meters: Double): Int {
        if (!meters.isFinite() || meters <= 0.0) return 0
        val mins = if (meters <= WALK_MAX_M) {
            ceil(meters / WALK_M_PER_MIN)
        } else {
            ceil(TRIP_BASE_MIN + meters / 1000.0 * TRIP_MIN_PER_KM)
        }
        return if (mins.isFinite()) mins.toInt().coerceIn(0, MAX_MIN) else MAX_MIN
    }
}
