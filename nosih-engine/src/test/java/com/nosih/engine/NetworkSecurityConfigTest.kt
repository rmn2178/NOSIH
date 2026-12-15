package com.nosih.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Verifies the hardened network security config:
 * - Cleartext is disabled globally in base-config and only system CAs are trusted in release builds.
 * - Cleartext is restricted to explicit loopback / emulator domains (including IPv6 ::1).
 * - User-installed CAs are only trusted under debug-overrides.
 */
class NetworkSecurityConfigTest {

    private fun parseConfig(): Document {
        val file = File("src/main/res/xml/nosih_engine_network_security_config.xml")
        assertTrue("network security config not found from ${File(".").absolutePath}", file.exists())
        return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
    }

    private fun baseConfig(): Element {
        val configs = parseConfig().getElementsByTagName("base-config")
        assertEquals("expected exactly one base-config", 1, configs.length)
        return configs.item(0) as Element
    }

    @Test
    fun baseConfigDisablesGlobalCleartextAndTrustsOnlySystemCas() {
        val base = baseConfig()
        assertEquals("false", base.getAttribute("cleartextTrafficPermitted"))
        val anchors = base.getElementsByTagName("certificates")
        val sources = (0 until anchors.length).map { (anchors.item(it) as Element).getAttribute("src") }
        assertEquals(setOf("system"), sources.toSet())
    }

    @Test
    fun loopbackDomainConfigPermitsCleartextIncludingIpv6() {
        val configs = parseConfig().getElementsByTagName("domain-config")
        assertEquals("expected one loopback domain-config", 1, configs.length)
        val domainConfig = configs.item(0) as Element
        assertEquals("true", domainConfig.getAttribute("cleartextTrafficPermitted"))
        val domainNodes = domainConfig.getElementsByTagName("domain")
        val domains = (0 until domainNodes.length).map { domainNodes.item(it).textContent.trim() }.toSet()
        assertEquals(setOf("localhost", "127.0.0.1", "::1", "10.0.2.2"), domains)
    }

    @Test
    fun debugOverridesIncludeUserInstalledCertificates() {
        val overrides = parseConfig().getElementsByTagName("debug-overrides")
        assertEquals("expected one debug-overrides", 1, overrides.length)
        val anchors = (overrides.item(0) as Element).getElementsByTagName("certificates")
        val sources = (0 until anchors.length).map { (anchors.item(it) as Element).getAttribute("src") }
        assertEquals(setOf("user"), sources.toSet())
    }
}
