package com.nosih.memory

import com.nosih.i18n.tr

/** A memory refused because it holds a secret; the message says why (the model relays it to the user). */
class SecretInMemoryException(message: String) : IllegalArgumentException(message)

/**
 * NOSIH Privacy Guardian secret scrubber: refuses storing passwords, PINs, OTPs, UPI PINs,
 * UPI VPAs, Indian IFSC codes, Luhn-valid payment card numbers, Aadhaar numbers, PAN numbers,
 * national IDs, JWTs, PEM private keys, and Bearer/API tokens in personal memory or night-training
 * datasets.
 */
object MemorySecrets {
    private val secretWord = Regex(
        """(?i)비밀\s*번호|비번|암호|패스워드|핀\s*번호|인증\s*번호|보안\s*코드|일회용|\b(?:password|passwd|pwd|passcode|pin|upi\s*pin|mpin|otp|cvc|cvv|verification code|security code|one[- ]time code|secret\s*key|api\s*key)\b""",
    )

    private val secretValue = Regex(
        """\d{4,}|(?i)(?:[:=]|\bis\b|(?:는|은|이|가)\s)\s*\S*\d\S*|[:=]\s*\S{6,}""",
    )

    private val cardLike = Regex("""(?<!\d)(?:\d[ -]?){12,18}\d(?!\d)""")
    private val rrn = Regex("""(?<!\d)(\d{2})(\d{2})(\d{2})\s*-?\s*([1-8])\d{6}(?!\d)""")
    // Indian Aadhaar (12 digits, first digit 2-9, grouped 4-4-4 or continuous)
    private val aadhaar = Regex("""(?<!\d)[2-9]\d{3}[\s-]?\d{4}[\s-]?\d{4}(?!\d)""")
    // Indian PAN (5 uppercase letters + 4 digits + 1 uppercase letter)
    private val pan = Regex("""\b[A-Z]{5}\d{4}[A-Z]\b""")
    // Indian UPI Virtual Payment Addresses (e.g. name@okaxis, user@ybl, merchant@paytm)
    private val upiVpa = Regex(
        """(?i)(?<![A-Za-z0-9._%+-])[A-Za-z0-9._-]{2,}@(?:okaxis|ybl|upi|ibl|axl|okhdfcbank|okicici|oksbi|paytm)(?![A-Za-z0-9_-]|\.[A-Za-z])""",
    )
    // Indian IFSC bank branch codes (4 uppercase bank letters + '0' + 6 alphanumeric branch chars)
    private val ifsc = Regex("""\b[A-Z]{4}0[A-Z0-9]{6}\b""")
    // JSON Web Tokens (header.payload.signature starting with base64url-encoded JSON eyJ)
    private val jwt = Regex(
        """(?<![A-Za-z0-9_-])eyJ[A-Za-z0-9_-]+\.eyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+(?![A-Za-z0-9_-])""",
    )
    // PEM private key blocks (RSA, EC, OPENSSH, ENCRYPTED, PKCS#8, etc.)
    private val pemPrivateKey = Regex("""(?i)-----BEGIN [^\r\n]*PRIVATE KEY-----""")
    // HTTP Authorization Bearer headers and raw Bearer access tokens
    private val bearerToken = Regex(
        """(?i)(?:\bAuthorization\s*:\s*Bearer\s+\S+|\bBearer\s+(?!(?:of|bond|bonds|check|cheque|share|shares|instrument|certificate|token|header)\b)(?:[A-Za-z0-9._~+/=-]{12,}|(?=[A-Za-z0-9._~+/=-]*[\d._~+/=-])[A-Za-z0-9._~+/=-]{6,}))""",
    )
    // Raw API / cloud tokens (OpenAI/Anthropic sk-, Stripe sk_live_, GitHub ghp_/gho_, Slack xoxb-, Google AIza, AWS AKIA)
    private val apiToken = Regex(
        """\b(?:sk-(?:live_|test_)?[A-Za-z0-9_-]{20,}|sk_live_[A-Za-z0-9]{16,}|gh[po]_[A-Za-z0-9]{20,}|xox[baprs]-[A-Za-z0-9-]{16,}|AIza[0-9A-Za-z_-]{35}|AKIA[0-9A-Z]{16})\b""",
    )

    fun refusal(text: String): String? = when {
        rrn.findAll(text).any { m -> plausibleBirth(m.groupValues[2], m.groupValues[3]) } ->
            tr(
                "Not remembered: contains a national resident ID number. NOSIH Privacy Guardian blocks government IDs.",
                "기억하지 않았어요: 주민등록번호가 들어 있어 저장하지 않아요",
            )
        aadhaar.containsMatchIn(text) ->
            tr(
                "Not remembered: contains a 12-digit Aadhaar-like ID number. NOSIH Privacy Guardian blocks government IDs.",
                "기억하지 않았어요: 정부 신분증 번호가 감지되어 저장하지 않아요",
            )
        pan.containsMatchIn(text) ->
            tr(
                "Not remembered: contains a PAN tax ID number. NOSIH Privacy Guardian blocks government IDs.",
                "기억하지 않았어요: 세금 식별 번호가 감지되어 저장하지 않아요",
            )
        cardLike.findAll(text).any { luhn(it.value.filter(Char::isDigit)) } ->
            tr(
                "Not remembered: contains a payment card number. NOSIH Privacy Guardian never stores card numbers.",
                "기억하지 않았어요: 카드 번호가 들어 있어 저장하지 않아요",
            )
        upiVpa.containsMatchIn(text) ->
            tr(
                "Not remembered: contains a UPI payment ID (VPA). NOSIH Privacy Guardian blocks financial payment identifiers.",
                "기억하지 않았어요: UPI 결제 주소(VPA)가 감지되어 저장하지 않아요",
            )
        ifsc.containsMatchIn(text) ->
            tr(
                "Not remembered: contains a bank IFSC code. NOSIH Privacy Guardian blocks banking identifiers.",
                "기억하지 않았어요: 은행 IFSC 코드가 감지되어 저장하지 않아요",
            )
        pemPrivateKey.containsMatchIn(text) ->
            tr(
                "Not remembered: contains a PEM private key block. NOSIH Privacy Guardian never stores private keys.",
                "기억하지 않았어요: PEM 개인 키가 감지되어 저장하지 않아요",
            )
        jwt.containsMatchIn(text) || bearerToken.containsMatchIn(text) || apiToken.containsMatchIn(text) ->
            tr(
                "Not remembered: contains a raw API key, JWT, or Bearer access token. NOSIH Privacy Guardian blocks credentials.",
                "기억하지 않았어요: API 키·JWT 또는 Bearer 액세스 토큰이 감지되어 저장하지 않아요",
            )
        secretWord.containsMatchIn(text) && secretValue.containsMatchIn(text) ->
            tr(
                "Not remembered: looks like a password, PIN, UPI PIN, or verification code. NOSIH never stores credentials.",
                "기억하지 않았어요: 비밀번호·PIN·인증번호로 보여 저장하지 않아요",
            )
        else -> null
    }

    fun check(text: String) {
        refusal(text)?.let { throw SecretInMemoryException(it) }
    }

    fun isSafeForTraining(text: String): Boolean = refusal(text) == null

    private fun plausibleBirth(month: String, day: String): Boolean {
        val m = month.toIntOrNull() ?: return false
        val d = day.toIntOrNull() ?: return false
        return m in 1..12 && d in 1..31
    }

    private fun luhn(digits: String): Boolean {
        if (digits.length !in 13..19) return false
        var sum = 0
        for ((i, ch) in digits.reversed().withIndex()) {
            var d = ch - '0'
            if (i % 2 == 1) {
                d *= 2
                if (d > 9) d -= 9
            }
            sum += d
        }
        return sum % 10 == 0
    }
}
