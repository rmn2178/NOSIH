package com.nosih.privacy

import com.nosih.risk.RiskCategory
import com.nosih.risk.RiskGuard
import com.nosih.security.CipherCodec
import com.nosih.security.SecretBox
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM unit tests verifying NOSIH Feature 8 (Strict Local-First Privacy Architecture),
 * fail-closed encryption at rest, no-silent camera/mic enforcement, and Indian UPI/INR
 * financial confirmation guards.
 */
class NosihPrivacySecurityTest {

    @Test
    fun operatingModeDefaultsToFullyOfflineAndSupportsExternalApiModeAlias() {
        assertEquals(NosihOperatingMode.FULLY_OFFLINE, NosihOperatingMode.fromWire(null))
        assertEquals(NosihOperatingMode.FULLY_OFFLINE, NosihOperatingMode.fromWire(""))
        assertEquals(NosihOperatingMode.FULLY_OFFLINE, NosihOperatingMode.fromWire("unknown_mode"))
        assertEquals(NosihOperatingMode.LOCAL_PLUS_INTERNET, NosihOperatingMode.fromWire("LOCAL_PLUS_INTERNET"))
        assertEquals(NosihOperatingMode.EXTERNAL_API_AUTHORIZED, NosihOperatingMode.fromWire("EXTERNAL_API_AUTHORIZED"))
        assertEquals(NosihOperatingMode.EXTERNAL_API_AUTHORIZED, NosihOperatingMode.fromWire("EXTERNAL_API_MODE"))
        assertEquals(NosihOperatingMode.EXTERNAL_API_AUTHORIZED, NosihOperatingMode.fromWire("external_api_mode"))
    }

    @Test
    fun evaluateOutboundActionNeverSilentlyFallsBackToExternalCloudAi() {
        // Mode 1: FULLY_OFFLINE
        assertTrue(
            PrivacyGuardian.evaluateOutboundAction(NosihOperatingMode.FULLY_OFFLINE, OutboundActionKind.LOCAL_AI_REASONING).allowed,
        )
        val offlineWeb = PrivacyGuardian.evaluateOutboundAction(NosihOperatingMode.FULLY_OFFLINE, OutboundActionKind.WEB_RETRIEVAL)
        assertFalse(offlineWeb.allowed)
        assertTrue(offlineWeb.requiresExplicitUserConsent)
        val offlineCloud = PrivacyGuardian.evaluateOutboundAction(NosihOperatingMode.FULLY_OFFLINE, OutboundActionKind.EXTERNAL_AI_API)
        assertFalse(offlineCloud.allowed)
        assertTrue(offlineCloud.requiresExplicitUserConsent)

        // Mode 2: LOCAL_PLUS_INTERNET allows web retrieval, still blocks external AI API
        assertTrue(
            PrivacyGuardian.evaluateOutboundAction(NosihOperatingMode.LOCAL_PLUS_INTERNET, OutboundActionKind.WEB_RETRIEVAL).allowed,
        )
        val localPlusCloud = PrivacyGuardian.evaluateOutboundAction(NosihOperatingMode.LOCAL_PLUS_INTERNET, OutboundActionKind.EXTERNAL_AI_API)
        assertFalse(localPlusCloud.allowed)
        assertTrue(localPlusCloud.requiresExplicitUserConsent)

        // Mode 3: EXTERNAL_API_AUTHORIZED
        val authorizedCloud = PrivacyGuardian.evaluateOutboundAction(
            NosihOperatingMode.EXTERNAL_API_AUTHORIZED,
            OutboundActionKind.EXTERNAL_AI_API,
            authorizedProvider = "Claude",
        )
        assertTrue(authorizedCloud.allowed)
        assertFalse(authorizedCloud.requiresExplicitUserConsent)
    }

    @Test
    fun evaluateCameraMicAccessBlocksSilentCaptureAndGlobalKillSwitch() {
        val silent = PrivacyGuardian.evaluateCameraMicAccess(
            explicitUserInvocation = false,
            allSensorsAndAgentsPaused = false,
        )
        assertFalse(silent.allowed)
        assertTrue(silent.requiresExplicitUserConsent)

        val paused = PrivacyGuardian.evaluateCameraMicAccess(
            explicitUserInvocation = true,
            allSensorsAndAgentsPaused = true,
        )
        assertFalse(paused.allowed)
        assertTrue(paused.requiresExplicitUserConsent)

        val explicit = PrivacyGuardian.evaluateCameraMicAccess(
            explicitUserInvocation = true,
            allSensorsAndAgentsPaused = false,
        )
        assertTrue(explicit.allowed)
        assertFalse(explicit.requiresExplicitUserConsent)
    }

    @Test
    fun encryptedStorageCodecFailsClosedWhenSecretBoxFails() {
        val brokenBox = object : SecretBox {
            override fun seal(plain: String): String = throw RuntimeException("Keystore unavailable")
            override fun open(sealed: String): String? = null
        }
        val emptyBox = object : SecretBox {
            override fun seal(plain: String): String = ""
            override fun open(sealed: String): String? = null
        }

        val strictCodec = EncryptedStorageCodec(brokenBox)
        var threw = false
        try {
            strictCodec.encryptField("Sensitive personal memory")
        } catch (_: IllegalStateException) {
            threw = true
        }
        assertTrue("Expected fail-closed IllegalStateException on broken SecretBox", threw)

        val emptyStrictCodec = EncryptedStorageCodec(emptyBox)
        var threwOnEmpty = false
        try {
            emptyStrictCodec.encryptField("Sensitive personal memory")
        } catch (_: IllegalStateException) {
            threwOnEmpty = true
        }
        assertTrue("Expected fail-closed IllegalStateException on empty sealed payload", threwOnEmpty)

        val fallbackCodec = EncryptedStorageCodec(brokenBox, allowPlaintextFallback = true)
        assertEquals("opt-in fallback", fallbackCodec.encryptField("opt-in fallback"))
    }

    @Test
    fun decryptFieldOrNullDistinguishesKeystoreFailureFromLegitimateEmptyString() {
        val throwingBox = object : SecretBox {
            override fun seal(plain: String): String = "sealed:$plain"
            override fun open(sealed: String): String? = throw IllegalStateException("Transient AndroidKeyStore error")
        }
        val nullBox = object : SecretBox {
            override fun seal(plain: String): String = "sealed:$plain"
            override fun open(sealed: String): String? = null
        }
        val okBox = object : SecretBox {
            override fun seal(plain: String): String = "sealed:$plain"
            override fun open(sealed: String): String = sealed.removePrefix("sealed:")
        }

        val throwingCodec = EncryptedStorageCodec(throwingBox)
        assertEquals("", throwingCodec.decryptFieldOrNull(""))
        assertEquals("legacy plaintext", throwingCodec.decryptFieldOrNull("legacy plaintext"))
        assertNull(throwingCodec.decryptFieldOrNull("enc:sealed:secret"))
        assertEquals("", throwingCodec.decryptField("enc:sealed:secret"))

        val nullCodec = EncryptedStorageCodec(nullBox)
        assertNull(nullCodec.decryptFieldOrNull("enc:sealed:secret"))
        assertEquals("", nullCodec.decryptField("enc:sealed:secret"))

        val okCodec = EncryptedStorageCodec(okBox)
        assertEquals("hello", okCodec.decryptFieldOrNull("enc:sealed:hello"))
        assertEquals("", okCodec.decryptFieldOrNull(""))
    }

    @Test
    fun riskGuardCatchesIndianRupeeAndUpiBankingActions() {
        assertEquals(RiskCategory.MONEY, RiskGuard.classify("₹499", null))
        assertEquals(RiskCategory.MONEY, RiskGuard.classify("Rs. 1,250", null))
        assertEquals(RiskCategory.MONEY, RiskGuard.classify("500 INR", null))
        assertEquals(RiskCategory.MONEY, RiskGuard.classify("Confirm ₹250", null))
        assertEquals(RiskCategory.MONEY, RiskGuard.classify("Transfer via UPI", null))

        for (pkg in listOf(
            "com.google.android.apps.nbu.paisa.user",
            "com.phonepe.app",
            "net.one97.paytm",
            "in.org.npci.upiapp",
            "com.sbi.lotusintouch",
        )) {
            assertTrue("Expected pay package: $pkg", RiskGuard.isPayPackage(pkg))
            val m = RiskGuard.match("Send", pkg)
            assertNotNull(m)
            assertEquals(RiskCategory.MONEY, m!!.category)
            assertTrue(m.strong)
        }
    }

    @Test
    fun cipherCodecRoundTripsAndRejectsMalformedInput() {
        val iv = ByteArray(12) { (it + 1).toByte() }
        val ct = ByteArray(32) { (it + 10).toByte() }
        val encoded = CipherCodec.encode(iv, ct)
        assertTrue(encoded.startsWith("v1:"))

        val decoded = CipherCodec.decode(encoded)
        assertNotNull(decoded)
        assertArrayEquals(iv, decoded!!.first)
        assertArrayEquals(ct, decoded.second)

        assertNull(CipherCodec.decode("v2:abc:def"))
        assertNull(CipherCodec.decode("v1::def"))
        assertNull(CipherCodec.decode("v1:not!base64:def"))
    }
}
