/**
 * Role 7 specialized on-device classification model for notifications, messages, transactions,
 * parcels, tasks, and conversational intents without invoking the Main LLM or cloud APIs.
 */
package com.nosih.understand

import com.nosih.model.InputItem
import com.nosih.model.ModelClient
import com.nosih.model.ModelTurn
import com.nosih.model.ToolSpec
import com.nosih.model.Usage
import com.nosih.phone.StoredNotification
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** High-level routing category predicted by the local Role 7 classifier for a user utterance or item. */
enum class LocalIntentCategory {
    TASK_REMINDER,
    FINANCIAL_TRANSACTION,
    PARCEL_DELIVERY,
    DOCUMENT_VISION,
    CALENDAR_EVENT,
    CONTACT_MESSAGE,
    MEMORY_RECALL,
    GENERAL_CHAT,
}

/** Structured output of on-device Role 7 utterance/message classification. */
data class LocalIntentClassification(
    val category: LocalIntentCategory,
    val confidence: Float,
    val matchedSignals: List<String>,
    val requiresReminderTool: Boolean = false,
    val requiresMemoryLookup: Boolean = false,
    val requiresVisionOrOcr: Boolean = false,
)

/**
 * Deterministic, zero-network on-device classifier implementing NOSIH Feature Three Role 7
 * (Classification Model for messages, tasks, payments, parcels, and events).
 *
 * Runs in sub-millisecond time completely offline without waking the 8B Main LLM, and also
 * powers [LocalClassifierModelClient] as an offline-safe notification understanding engine.
 */
object LocalNotificationClassifier {

    const val MODEL_ID = "nosih-local-classifier-v1"

    private val MESSAGING_PACKAGES = setOf(
        "com.whatsapp",
        "com.whatsapp.w4b",
        "org.telegram.messenger",
        "org.thoughtcrime.securesms",
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
        "com.kakao.talk",
        "com.Slack",
        "com.discord",
        "jp.naver.line.android",
        "com.instagram.android",
    )

    private val FOOD_DELIVERY_KEYWORDS = listOf(
        "swiggy", "zomato", "ubereats", "uber eats", "doordash", "baemin",
        "배달의민족", "쿠팡이츠", "coupang eats", "요기요", "yogiyo", "blinkit", "zepto", "instamart",
    )

    private val PARCEL_KEYWORDS = listOf(
        "parcel", "package", "shipment", "courier", "tracking", "awb", "delhivery",
        "bluedart", "blue dart", "ekart", "dtdc", "fedex", "dhl", "ups", "usps",
        "택배", "운송장", "배송", "로켓배송", "cj대한통운", "한진택배", "롯데택배", "우체국택배",
    )

    private val PROMO_KEYWORDS = listOf(
        "(광고)", "[광고]", "% off", "flat off", "flash sale", "buy now", "limited time offer",
        "exclusive deal", "shop now", "mega sale", "promo code", "coupon code", "특가", "할인 혜택",
        "무료 체험", "리뷰 작성", "구매 확정",
    )

    private val OTP_OR_SERVICE_KEYWORDS = listOf(
        "otp", "one time password", "verification code", "security code", "인증번호", "로그인",
        "appointment", "booking confirmed", "reservation", "check-in", "boarding pass", "cab arrived",
        "driver is arriving", "ride arrived", "알림톡", "도착 예정", "예약",
    )

    private val REWARD_KEYWORDS = listOf(
        "cashback", "reward points", "points credited", "interest credited", "bonus credited",
        "캐시백", "포인트 적립", "적립금", "이자 입금", "리워드",
    )

    private val BILL_KEYWORDS = listOf(
        "credit card bill", "card bill paid", "bill payment", "emi paid", "loan repayment",
        "카드대금", "자동이체 출금", "대출 상환", "공과금 납부",
    )

    private val REFUND_KEYWORDS = listOf(
        "refund", "refunded", "reversal", "reversed", "payment cancelled", "order cancelled",
        "승인취소", "결제취소", "결제 취소", "환불", "취소 완료",
    )

    private val INCOME_KEYWORDS = listOf(
        "credited", "received", "salary", "deposited", "sent you", "입금", "받았습니다", "급여",
    )

    private val SPEND_KEYWORDS = listOf(
        "debited", "spent", "paid", "payment of", "payment successful", "purchase", "withdrawn",
        "승인", "결제", "출금", "사용", "upi", "charged",
    )

    private val OWN_TRANSFER_KEYWORDS = listOf(
        "self transfer", "own account", "between your accounts", "내 계좌", "본인 계좌",
    )

    private val ACK_ONLY = setOf(
        "ok", "okay", "k", "kk", "ty", "thx", "thanks", "thank you", "lol", "haha",
        "noted", "got it", "sure", "cool", "nice", "yes", "no", "yep", "nope",
        "ㅇㅋ", "ㅋㅋ", "ㅋㅋㅋ", "ㅎㅎ", "네", "응", "알겠어", "고마워", "👍", "🙏", "❤️",
    )

    private val REPLY_CUES = listOf(
        "?", "please reply", "let me know", "call me", "can you", "could you", "where are you",
        "are you coming", "when will", "send me", "sollu", "varriya", "call pannu", "engirukka",
        "batao", "kab", "kahan", "bhej", "연락", "언제", "어디", "확인해", "답장", "가능해",
    )

    private val CURRENCY_AMOUNT_REGEX = Regex(
        """(?:(₹|Rs\.?|INR|USD|\$|KRW|₩|EUR|€|GBP|£)\s*(\d{1,2}(?:,\d{2})+,\d{3}|\d{1,3}(?:,\d{3})+|\d+)(?:\.(\d{1,2}))?)|(?:(\d{1,2}(?:,\d{2})+,\d{3}|\d{1,3}(?:,\d{3})+|\d+)(?:\.(\d{1,2}))?\s*(원|만\s*원|만원|만|천\s*원|천원|INR|USD|KRW|EUR|GBP|Rs\.?))""",
        RegexOption.IGNORE_CASE,
    )

    private val TRACKING_REGEX = Regex("""(?:tracking|awb|waybill|운송장|송장)[^A-Za-z0-9]{0,6}([A-Za-z0-9-]{8,24})""", RegexOption.IGNORE_CASE)

    /**
     * Classifies a single [StoredNotification] into a structured [NoticeJudgment] completely offline.
     */
    fun classifyNotification(index: Int, n: StoredNotification): NoticeJudgment {
        val combined = "${n.title}\n${n.text}"
        val lower = combined.lowercase()
        val pkgLower = n.packageName.lowercase()
        val appLower = n.appLabel.lowercase()

        val isMessagingApp = n.packageName in MESSAGING_PACKAGES ||
            "whatsapp" in appLower || "messages" in appLower || "telegram" in appLower || "kakao" in appLower

        val isPromo = PROMO_KEYWORDS.any { it in lower }
        val isFood = FOOD_DELIVERY_KEYWORDS.any { it in lower || it in appLower || it in pkgLower }
        val isParcel = !isFood && PARCEL_KEYWORDS.any { it in lower || it in appLower || it in pkgLower }
        val isService = OTP_OR_SERVICE_KEYWORDS.any { it in lower }

        val moneyMatch = extractMoney(combined)

        val kind = when {
            isPromo -> NoticeKind.PROMO
            isFood -> NoticeKind.FOOD_DELIVERY
            isParcel -> NoticeKind.PARCEL
            isMessagingApp && !isService && moneyMatch == null -> NoticeKind.MESSAGE
            moneyMatch != null && REWARD_KEYWORDS.any { it in lower } -> NoticeKind.REWARD
            moneyMatch != null && OWN_TRANSFER_KEYWORDS.any { it in lower } -> NoticeKind.OWN_TRANSFER
            moneyMatch != null && BILL_KEYWORDS.any { it in lower } -> NoticeKind.BILL_PAYMENT
            moneyMatch != null && REFUND_KEYWORDS.any { it in lower } -> NoticeKind.REFUND
            moneyMatch != null && INCOME_KEYWORDS.any { it in lower } && !SPEND_KEYWORDS.any { it in lower && it != "upi" } -> NoticeKind.INCOME
            moneyMatch != null && (SPEND_KEYWORDS.any { it in lower } || !isMessagingApp) -> NoticeKind.SPEND
            isMessagingApp && !isService -> NoticeKind.MESSAGE
            isService -> NoticeKind.SERVICE
            else -> NoticeKind.OTHER
        }

        val sender = when {
            kind == NoticeKind.MESSAGE && n.group -> Sender.GROUP
            kind == NoticeKind.MESSAGE -> Sender.PERSON
            kind.isMoney || kind == NoticeKind.PARCEL || kind == NoticeKind.FOOD_DELIVERY || kind == NoticeKind.PROMO -> Sender.BUSINESS
            pkgLower.startsWith("com.android.") || pkgLower == "android" -> Sender.SYSTEM
            else -> Sender.BUSINESS
        }

        val needsReply = (sender == Sender.PERSON || sender == Sender.GROUP) && detectNeedsReply(n.text)

        val parcel = if (kind == NoticeKind.PARCEL) {
            ParcelInfo(
                carrier = n.appLabel.takeIf { it.isNotBlank() },
                tracking = TRACKING_REGEX.find(combined)?.groupValues?.getOrNull(1)?.filter { it.isLetterOrDigit() }?.uppercase(),
                itemHint = n.title.takeIf { it.isNotBlank() && !it.equals(n.appLabel, ignoreCase = true) }?.take(60),
                stage = detectParcelStage(lower),
            )
        } else {
            null
        }

        val (amountMinor, currency, _) = if (kind.isMoney && moneyMatch != null) {
            Triple(moneyMatch.amountMinor, moneyMatch.currency, moneyMatch.rawAmount)
        } else {
            Triple(null, null, null)
        }

        val merchant = if (kind.isMoney) extractMerchant(n, combined) else null
        val instrument = if (kind.isMoney) extractInstrument(n, lower) else null
        val summary = buildSummary(n, kind, moneyMatch, merchant, parcel)

        return NoticeJudgment(
            index = index,
            kind = kind,
            amountMinor = amountMinor,
            currency = currency,
            merchant = merchant,
            instrument = instrument,
            sameAs = null,
            cancels = null,
            parcel = parcel,
            sender = sender,
            needsReply = needsReply,
            summary = summary,
        )
    }

    /**
     * Classifies a user utterance or extracted text to help [com.nosih.llm.LocalMultiModelOrchestrator]
     * route work cleanly to specialized local roles and tools.
     */
    fun classifyUtterance(text: String, hasImageAttachment: Boolean = false): LocalIntentClassification {
        val lower = text.lowercase()
        val signals = mutableListOf<String>()

        if (hasImageAttachment || listOf("screenshot", "receipt", "invoice", "scan", "photo", "camera", "bill photo", "document", "ocr").any { it in lower }) {
            signals += "visual_document"
            val wantsReminder = listOf("remind", "reminder", "due", "pay", "alarm", "schedule", "nyabagam", "yaad").any { it in lower }
            return LocalIntentClassification(
                category = LocalIntentCategory.DOCUMENT_VISION,
                confidence = if (hasImageAttachment) 0.96f else 0.85f,
                matchedSignals = signals,
                requiresReminderTool = wantsReminder,
                requiresMemoryLookup = true,
                requiresVisionOrOcr = true,
            )
        }

        if (listOf("remind", "reminder", "todo", "to-do", "alarm", "deadline", "nyabagam", "yaad dila", "task").any { it in lower }) {
            signals += "task_reminder"
            return LocalIntentClassification(
                category = LocalIntentCategory.TASK_REMINDER,
                confidence = 0.90f,
                matchedSignals = signals,
                requiresReminderTool = true,
                requiresMemoryLookup = true,
            )
        }

        if (listOf("spent", "spending", "expense", "upi", "bank", "refund", "payment", "bill", "rupee", "₹", "budget").any { it in lower }) {
            signals += "financial"
            return LocalIntentClassification(
                category = LocalIntentCategory.FINANCIAL_TRANSACTION,
                confidence = 0.88f,
                matchedSignals = signals,
                requiresMemoryLookup = true,
            )
        }

        if (PARCEL_KEYWORDS.any { it in lower } || listOf("delivery", "order status", "where is my order").any { it in lower }) {
            signals += "parcel_delivery"
            return LocalIntentClassification(
                category = LocalIntentCategory.PARCEL_DELIVERY,
                confidence = 0.88f,
                matchedSignals = signals,
                requiresMemoryLookup = true,
            )
        }

        if (listOf("meeting", "calendar", "schedule", "appointment", "event", "flight", "train").any { it in lower }) {
            signals += "calendar_event"
            return LocalIntentClassification(
                category = LocalIntentCategory.CALENDAR_EVENT,
                confidence = 0.86f,
                matchedSignals = signals,
                requiresMemoryLookup = true,
            )
        }

        if (listOf("why did you", "which memory", "what do you remember", "remember about", "my preference", "last time").any { it in lower }) {
            signals += "memory_recall"
            return LocalIntentClassification(
                category = LocalIntentCategory.MEMORY_RECALL,
                confidence = 0.91f,
                matchedSignals = signals,
                requiresMemoryLookup = true,
            )
        }

        if (listOf("text ", "whatsapp", "message ", "reply to", "call ", "email ").any { it in lower }) {
            signals += "contact_message"
            return LocalIntentClassification(
                category = LocalIntentCategory.CONTACT_MESSAGE,
                confidence = 0.82f,
                matchedSignals = signals,
                requiresMemoryLookup = true,
            )
        }

        return LocalIntentClassification(
            category = LocalIntentCategory.GENERAL_CHAT,
            confidence = 0.65f,
            matchedSignals = listOf("general"),
            requiresMemoryLookup = text.length >= 16,
        )
    }

    internal data class ExtractedMoney(
        val amountMinor: Long,
        val currency: String,
        val rawAmount: String,
    )

    internal fun extractMoney(text: String): ExtractedMoney? {
        val m = CURRENCY_AMOUNT_REGEX.find(text) ?: return null
        val prefixCurrency = m.groupValues[1]
        val suffixCurrency = m.groupValues[6]

        val rawWhole: String
        val rawFrac: String
        val rawUnit: String
        if (prefixCurrency.isNotEmpty()) {
            rawWhole = m.groupValues[2]
            rawFrac = m.groupValues[3]
            rawUnit = prefixCurrency
        } else {
            rawWhole = m.groupValues[4]
            rawFrac = m.groupValues[5]
            rawUnit = suffixCurrency
        }

        val unitNorm = rawUnit.trim().uppercase().replace(" ", "")
        val currency = when {
            unitNorm in setOf("₹", "RS", "RS.", "INR") -> "INR"
            unitNorm in setOf("$", "USD") -> "USD"
            unitNorm in setOf("€", "EUR") -> "EUR"
            unitNorm in setOf("£", "GBP") -> "GBP"
            unitNorm in setOf("₩", "KRW", "원", "만원", "만", "천원") -> "KRW"
            else -> "INR"
        }

        val cleanNum = rawWhole.replace(",", "") + if (rawFrac.isNotEmpty()) ".$rawFrac" else ""
        val base = cleanNum.toBigDecimalOrNull() ?: return null
        if (base.signum() <= 0) return null
        val multiplier = when {
            unitNorm.startsWith("만") -> java.math.BigDecimal(10_000)
            unitNorm.startsWith("천") -> java.math.BigDecimal(1_000)
            else -> java.math.BigDecimal.ONE
        }
        val minor = runCatching {
            base.multiply(multiplier).movePointRight(Money.minorDigits(currency)).longValueExact()
        }.getOrNull() ?: return null

        val rawDisplay = buildString {
            append(rawWhole)
            if (rawFrac.isNotEmpty()) append('.').append(rawFrac)
            if (unitNorm.startsWith("만")) append("만")
            else if (unitNorm.startsWith("천")) append("천")
        }
        return ExtractedMoney(minor, currency, rawDisplay)
    }

    private fun detectParcelStage(lower: String): ParcelStage = when {
        listOf("delivered", "handed over", "left at door", "배송 완료", "배달 완료").any { it in lower } &&
            "예정" !in lower && "expected" !in lower -> ParcelStage.DELIVERED
        listOf("out for delivery", "arriving today", "배송 출발", "배송 완료 예정", "배달 예정").any { it in lower } -> ParcelStage.OUT_FOR_DELIVERY
        listOf("ready for pickup", "pickup ready", "locker", "보관함", "픽업").any { it in lower } -> ParcelStage.PICKUP_READY
        listOf("action needed", "customs", "failed delivery", "address issue", "통관", "배송 실패").any { it in lower } -> ParcelStage.ACTION_NEEDED
        listOf("returning", "return picked", "반품", "회수").any { it in lower } -> ParcelStage.RETURNING
        listOf("in transit", "hub", "dispatched", "shipped", "간선", "이동 중", "출고").any { it in lower } -> ParcelStage.IN_TRANSIT
        else -> ParcelStage.RECEIVED
    }

    private fun detectNeedsReply(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        val lower = trimmed.lowercase()
        if (lower in ACK_ONLY) return false
        if (lower.startsWith("sent a photo") || lower.startsWith("reacted ")) return false
        return REPLY_CUES.any { it in lower }
    }

    private fun extractMerchant(n: StoredNotification, text: String): String? {
        val atPattern = Regex("""(?i)\b(?:at|to|from)\s+([A-Za-z0-9&._-]{2,28}(?:\s+[A-Za-z0-9&._-]{2,20})?)""")
        val match = atPattern.find(text)?.groupValues?.getOrNull(1)?.trim()
        if (!match.isNullOrBlank()) return match.take(40)
        return n.title.takeIf { it.isNotBlank() && it.length <= 36 }
    }

    private fun extractInstrument(n: StoredNotification, lower: String): String? = when {
        "upi" in lower || "gpay" in lower || "phonepe" in lower || "paytm" in lower -> "UPI"
        "credit card" in lower || "신용카드" in lower -> "Credit Card"
        "debit card" in lower || "체크카드" in lower -> "Debit Card"
        "card" in lower || "카드" in lower -> n.appLabel.ifBlank { "Card" }
        "bank" in lower || "a/c" in lower || "account" in lower || "계좌" in lower -> n.appLabel.ifBlank { "Bank Account" }
        else -> n.appLabel.takeIf { it.isNotBlank() }
    }

    private fun buildSummary(
        n: StoredNotification,
        kind: NoticeKind,
        money: ExtractedMoney?,
        merchant: String?,
        parcel: ParcelInfo?,
    ): String = when (kind) {
        NoticeKind.SPEND -> "Paid ${money?.currency.orEmpty()} ${money?.rawAmount.orEmpty()}${merchant?.let { " at $it" }.orEmpty()}".trim()
        NoticeKind.REFUND -> "Refund of ${money?.currency.orEmpty()} ${money?.rawAmount.orEmpty()}${merchant?.let { " from $it" }.orEmpty()}".trim()
        NoticeKind.INCOME -> "Received ${money?.currency.orEmpty()} ${money?.rawAmount.orEmpty()}".trim()
        NoticeKind.PARCEL -> "Parcel (${parcel?.carrier ?: n.appLabel}): ${parcel?.stage?.wire?.replace('_', ' ') ?: "update"}"
        NoticeKind.FOOD_DELIVERY -> "Food delivery update from ${n.appLabel}"
        NoticeKind.MESSAGE -> "${n.title.ifBlank { n.appLabel }}: ${n.text.take(60)}"
        else -> n.title.ifBlank { n.text.take(60) }.ifBlank { n.appLabel }
    }

    /**
     * Converts a classified [NoticeJudgment] (with optional raw display amount) to the wire JSON
     * schema expected by [UnderstandPrompt.parse].
     */
    internal fun toWireJson(judgments: List<Pair<NoticeJudgment, String?>>): String = buildJsonObject {
        put("items", buildJsonArray {
            for ((j, rawAmount) in judgments) {
                add(buildJsonObject {
                    put("i", j.index)
                    put("kind", j.kind.wire)
                    if (rawAmount != null && j.currency != null) {
                        put("amount", rawAmount)
                        put("currency", j.currency)
                    }
                    j.merchant?.let { put("merchant", it) }
                    j.instrument?.let { put("instrument", it) }
                    j.parcel?.let { p ->
                        put("parcel", buildJsonObject {
                            p.carrier?.let { put("carrier", it) }
                            p.tracking?.let { put("tracking", it) }
                            p.itemHint?.let { put("item", it) }
                            put("stage", p.stage.wire)
                        })
                    }
                    put("sender", j.sender.wire)
                    put("needs_reply", j.needsReply)
                    put("summary", j.summary)
                })
            }
        })
    }.toString()
}

/**
 * [ModelClient] adapter backed by [LocalNotificationClassifier] for zero-network, offline-guaranteed
 * notification classification matching [UnderstandPrompt.parse].
 */
class LocalClassifierModelClient : ModelClient {

    override suspend fun next(
        instructions: String,
        input: List<InputItem>,
        tools: List<ToolSpec>,
        onTextDelta: (String) -> Unit,
    ): ModelTurn {
        val promptText = input.filterIsInstance<InputItem.UserText>().joinToString("\n") { it.text }
        val entries = parseBatchFromPrompt(promptText)
        val classified = entries.map { (idx, stored) ->
            val j = LocalNotificationClassifier.classifyNotification(idx, stored)
            val rawMoney = if (j.kind.isMoney) {
                LocalNotificationClassifier.extractMoney("${stored.title}\n${stored.text}")?.rawAmount
            } else {
                null
            }
            j to rawMoney
        }
        val payload = LocalNotificationClassifier.toWireJson(classified)
        onTextDelta(payload)
        return ModelTurn(
            text = payload,
            calls = emptyList(),
            usage = Usage(
                inputTokens = (promptText.length / 4).coerceAtLeast(1),
                outputTokens = (payload.length / 4).coerceAtLeast(1),
            ),
        )
    }

    private fun parseBatchFromPrompt(prompt: String): List<Pair<Int, StoredNotification>> {
        val headerRegex = Regex("""^\[(\d+)]\s+app\s+(.*?)\s+\(([^)]+)\)(,\s*group conversation)?,\s*at\s+.*$""")
        val lines = prompt.lines()
        val results = mutableListOf<Pair<Int, StoredNotification>>()
        var i = 0
        while (i < lines.size) {
            val match = headerRegex.matchEntire(lines[i].trim())
            if (match != null) {
                val index = match.groupValues[1].toIntOrNull()
                val appLabel = match.groupValues[2].trim()
                val pkg = match.groupValues[3].trim()
                val isGroup = match.groupValues[4].isNotEmpty()
                val title = lines.getOrNull(i + 1)?.removePrefix("title:")?.trim().orEmpty()
                val text = lines.getOrNull(i + 2)?.removePrefix("text:")?.trim().orEmpty()
                if (index != null) {
                    results += index to StoredNotification(
                        key = "local-$index",
                        packageName = pkg,
                        appLabel = appLabel,
                        title = title,
                        text = text,
                        group = isGroup,
                        postedAt = System.currentTimeMillis(),
                        removedAt = null,
                    )
                }
                i += 3
            } else {
                i++
            }
        }
        return results
    }

    companion object {
        const val MODEL_ID = LocalNotificationClassifier.MODEL_ID
    }
}

/**
 * Wraps a primary local [ModelClient] with a Role 7 [LocalClassifierModelClient] fallback so
 * background offline notification classification succeeds cleanly even when the on-device LLM
 * server is sleeping or emits non-JSON output.
 */
internal class LocalClassifierFallbackClient(
    private val primary: ModelClient,
    private val fallback: LocalClassifierModelClient = LocalClassifierModelClient(),
) : ModelClient {
    override suspend fun next(
        instructions: String,
        input: List<InputItem>,
        tools: List<ToolSpec>,
        onTextDelta: (String) -> Unit,
    ): ModelTurn {
        val primaryTurn = try {
            primary.next(instructions, input, tools, onTextDelta)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        val text = primaryTurn?.text
        if (primaryTurn != null && !text.isNullOrBlank() && text.contains("\"items\"")) {
            return primaryTurn
        }
        return fallback.next(instructions, input, tools, onTextDelta)
    }
}
