package com.nosih.engine.nosih

import com.nosih.core.device.access.AppAccessDenied
import com.nosih.core.model.Capabilities
import com.nosih.core.model.ChatModel
import com.nosih.core.model.Message
import com.nosih.core.model.ModelReply
import com.nosih.core.model.ModelRole
import com.nosih.core.model.StopReason
import com.nosih.core.model.ToolSpec
import com.nosih.core.screen.uistate.ActionResult
import com.nosih.core.screen.uistate.OpenedElsewhere
import com.nosih.core.screen.uistate.ScreenEvent
import com.nosih.core.screen.uistate.ScreenPort
import com.nosih.core.screen.uistate.ScreenSnapshot
import com.nosih.core.screen.uistate.SkipScan
import com.nosih.core.screen.uistate.SystemAction
import com.nosih.core.screen.uistate.UiWindowTree
import com.nosih.core.screen.uistate.VisibleTextLine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import com.nosih.engine.settings.AesGcmKeyCipher
import com.nosih.engine.settings.ProviderConfig
import com.nosih.engine.settings.ProviderStore
import com.nosih.engine.settings.RoleChoice
import com.nosih.engine.settings.choose
import com.nosih.engine.settings.fallbackChain
import com.nosih.engine.settings.primaryModelFor
import com.nosih.engine.settings.save
import com.nosih.engine.settings.setMainFallback
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import javax.crypto.KeyGenerator

class NosihAgentBridgeTest {

    @get:Rule val tmp = TemporaryFolder()

    @After
    fun tearDown() {
        NosihAgentBridge.detach()
    }

    private fun fakeModel(modelName: String): ChatModel = object : ChatModel {
        override val capabilities = Capabilities(toolCalls = true, vision = false, contextTokens = 16_384, reasoning = false)
        override val name: String = modelName
        override suspend fun complete(system: String, messages: List<Message>, tools: List<ToolSpec>): ModelReply =
            ModelReply(emptyList(), StopReason.EndTurn, null)
    }

    private fun fakeScreenPort(currentPkg: String): ScreenPort = object : ScreenPort {
        override suspend fun snapshot() = ScreenSnapshot("s1", currentPkg, emptyList(), 1080, 2400)
        override suspend fun screenshotPng(): ByteArray = byteArrayOf(1, 2, 3)
        override suspend fun readVisibleText(): List<VisibleTextLine> = listOf(VisibleTextLine("hi", listOf(0, 0, 10, 10)))
        override suspend fun tapRef(ref: String, snapshotId: String) = ActionResult.Ok()
        override suspend fun tapXY(x: Int, y: Int) = ActionResult.Ok()
        override suspend fun typeText(ref: String?, snapshotId: String?, text: String) = ActionResult.Ok()
        override suspend fun clearText(ref: String?, snapshotId: String?) = ActionResult.Ok()
        override suspend fun scroll(ref: String?, snapshotId: String?, down: Boolean) = ActionResult.Ok()
        override suspend fun swipe(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Long) = ActionResult.Ok()
        override suspend fun idleScroll(fraction: Double): Boolean = true
        override suspend fun back() = ActionResult.Ok()
        override suspend fun pressKey(keyCode: Int) = ActionResult.Ok()
        override suspend fun openApp(packageName: String, cold: Boolean) = ActionResult.Ok()
        override suspend fun waitStable(timeoutMs: Long): Boolean = true
        override suspend fun listApps(): List<Pair<String, String>> = emptyList()
    }

    private fun expectBlocked(pkg: String, block: suspend () -> Unit) = runBlocking {
        try {
            block()
            fail("Expected AppAccessDenied for $pkg")
        } catch (e: AppAccessDenied) {
            assertEquals("app_blocked", e.code)
            assertEquals(pkg, e.packageName)
        }
    }

    @Test
    fun localOnlyModePrefersLocalModelAndSuppressesCloudFallbacks() {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val store = ProviderStore(tmp.root, AesGcmKeyCipher { key }, userAgent = "NOSIH/test") { cfg, _, _, _ ->
            fakeModel("cloud-${cfg.id}")
        }
        val mainCfg = ProviderConfig(
            id = "main", kind = ProviderConfig.Kind.OpenAiCompat, baseUrl = "https://example.test/v1",
            model = "cloud-main", capabilities = Capabilities(toolCalls = true, vision = false, contextTokens = 64_000, reasoning = false),
            name = "Cloud Main",
        )
        val fbCfg = mainCfg.copy(id = "fb", model = "cloud-fb", name = "Cloud FB")
        store.save(mainCfg, "sk-main")
        assertTrue(store.choose(ModelRole.Main, RoleChoice.Model("main")))
        store.save(fbCfg, "sk-fb")
        assertTrue(store.setMainFallback(0, "fb"))

        // Detached: cloud primary and cloud fallback remain active.
        assertFalse(NosihAgentBridge.isAttached)
        assertEquals("cloud-main", store.primaryModelFor(ModelRole.Main)?.name)
        assertEquals(1, store.fallbackChain(ModelRole.Main).first.size)

        // Attached in local-only mode: local model wins and cloud fallback chain is suppressed.
        val localMain = fakeModel("lfm2.5-8b-a1b")
        NosihAgentBridge.attach(
            localChatModelProvider = { role, _ -> if (role == ModelRole.Main) localMain else null },
            preferLocalOnDeviceModel = { true },
        )
        assertTrue(NosihAgentBridge.isAttached)
        assertTrue(NosihAgentBridge.shouldPreferLocalModel())
        assertSame(localMain, store.primaryModelFor(ModelRole.Main))
        assertTrue(store.fallbackChain(ModelRole.Main).first.isEmpty())
        assertTrue(store.fallbackChain(ModelRole.Main).second.isEmpty())
    }

    @Test
    fun privacyGuardBlocksReadsAndActionsOnBlockedApps() = runBlocking {
        val blockedPkg = "com.bank.secret"
        NosihAgentBridge.attach(
            privacyAppGuard = { pkg, _ -> if (pkg == blockedPkg) "Blocked by Privacy Guardian" else null },
        )

        val blockedPort = NosihPrivacyGuardedScreenPort(fakeScreenPort(blockedPkg)) { listOf(blockedPkg) }
        expectBlocked(blockedPkg) { blockedPort.snapshot() }
        expectBlocked(blockedPkg) { blockedPort.peek() }
        expectBlocked(blockedPkg) { blockedPort.screenshotPng() }
        expectBlocked(blockedPkg) { blockedPort.readVisibleText() }
        expectBlocked(blockedPkg) { blockedPort.idleScroll(0.3) }
        expectBlocked(blockedPkg) { blockedPort.back() }
        expectBlocked(blockedPkg) { blockedPort.pressKey(4) }
        expectBlocked(blockedPkg) { blockedPort.clickSkip(1) }
        expectBlocked(blockedPkg) { blockedPort.tapSkip(10, 20) }
        expectBlocked(blockedPkg) { blockedPort.openApp(blockedPkg, false) }
        expectBlocked(blockedPkg) { blockedPort.nextEvent("window", blockedPkg, 100L) }
        expectBlocked(blockedPkg) { blockedPort.watchEvents("window", blockedPkg, 100L, 1) }

        val allowedPkg = "com.example.notes"
        val allowedPort = NosihPrivacyGuardedScreenPort(fakeScreenPort(allowedPkg)) { listOf(allowedPkg) }
        assertNotNull(allowedPort.screenshotPng())
        assertEquals(1, allowedPort.readVisibleText()?.size)
        assertTrue(allowedPort.idleScroll(0.3))
        assertTrue(allowedPort.back() is ActionResult.Ok)
        assertTrue(allowedPort.pressKey(4) is ActionResult.Ok)
        assertNull(NosihAgentBridge.checkAppAutomationAllowed(allowedPkg, "read_screen"))

        // Newly guarded diagnostic/wait/handoff methods must also enforce blocked foreground apps.
        expectBlocked(blockedPkg) { blockedPort.frameGrid() }
        expectBlocked(blockedPkg) { blockedPort.skipScan(true, emptyList()) }
        expectBlocked(blockedPkg) { blockedPort.pageContent(10) }
        expectBlocked(blockedPkg) { blockedPort.isProtected() }
        expectBlocked(blockedPkg) { blockedPort.checkScreen() }
        expectBlocked(blockedPkg) { blockedPort.waitStable(100L) }
        expectBlocked(blockedPkg) { blockedPort.awaitChange(100L) }
        expectBlocked(blockedPkg) { blockedPort.waitFor("stable", null, 100L) }
        expectBlocked(blockedPkg) { blockedPort.takeUserApp() }

        // Multi-window snapshots, OpenedElsewhere, and wildcard event payloads cannot leak blocked packages.
        val multiWindowInner = object : ScreenPort by fakeScreenPort(allowedPkg) {
            override suspend fun snapshot() = ScreenSnapshot(
                snapshotId = "s2",
                packageName = allowedPkg,
                elements = emptyList(),
                width = 1080,
                height = 2400,
                windows = listOf(UiWindowTree(id = 1, type = "application", layer = 1, title = "Bank", packageName = blockedPkg, active = true, focused = false, nodes = emptyList())),
            )
            override suspend fun peek() = ScreenSnapshot(
                snapshotId = "s3",
                packageName = allowedPkg,
                elements = emptyList(),
                width = 1080,
                height = 2400,
                opened = OpenedElsewhere(packageName = blockedPkg, app = "Bank", pulledBack = false),
            )
            override suspend fun skipScan(thorough: Boolean, ids: List<String>) = SkipScan(blockedPkg, emptyList(), 1080, 2400)
            override suspend fun nextEvent(kind: String, packageName: String?, timeoutMs: Long) =
                ScreenEvent(kind, blockedPkg, "OTP 123456")
            override suspend fun watchEvents(kind: String, packageName: String?, durationMs: Long, maxEvents: Int) =
                listOf(ScreenEvent(kind, allowedPkg, "ok"), ScreenEvent(kind, blockedPkg, "OTP 123456"))
        }
        val wildcardPort = NosihPrivacyGuardedScreenPort(multiWindowInner) { listOf(allowedPkg) }
        expectBlocked(blockedPkg) { wildcardPort.snapshot() }
        expectBlocked(blockedPkg) { wildcardPort.peek() }
        expectBlocked(blockedPkg) { wildcardPort.skipScan(false, emptyList()) }
        expectBlocked(blockedPkg) { wildcardPort.nextEvent("notification", null, 100L) }
        expectBlocked(blockedPkg) { wildcardPort.watchEvents("notification", null, 100L, 5) }
    }

    @Test
    fun privacyGuardFailsClosedOnExceptionAndPostReadForegroundSwitch() = runBlocking {
        NosihAgentBridge.attach(
            privacyAppGuard = { pkg, _ ->
                if (pkg == "com.boom.app") error("guard failure")
                if (pkg == "com.bank.secret") "Blocked" else null
            },
        )
        assertNotNull(NosihAgentBridge.checkAppAutomationAllowed("com.boom.app", "read_screen"))

        // Simulate foreground switching to a blocked app during screenshotPng()
        var currentFg = "com.example.notes"
        val switchingInner = object : ScreenPort by fakeScreenPort("com.example.notes") {
            override suspend fun screenshotPng(): ByteArray {
                currentFg = "com.bank.secret"
                return byteArrayOf(9, 8, 7)
            }
        }
        val toctouPort = NosihPrivacyGuardedScreenPort(switchingInner) { listOf(currentFg) }
        expectBlocked("com.bank.secret") { toctouPort.screenshotPng() }
    }

    @Test
    fun localOnlyAndFullyOfflineBlockCloudFallbackWithoutBlockingLoopback() {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val store = ProviderStore(tmp.root, AesGcmKeyCipher { key }, userAgent = "NOSIH/test") { cfg, _, _, _ ->
            fakeModel("model-${cfg.id}")
        }
        val cloudVision = ProviderConfig(
            id = "cloud-vision", kind = ProviderConfig.Kind.OpenAiCompat, baseUrl = "https://api.example.test/v1",
            model = "gpt-vision", capabilities = Capabilities(toolCalls = true, vision = true, contextTokens = 64_000, reasoning = false),
            name = "Cloud Vision",
        )
        val localLoopback = ProviderConfig(
            id = "local-loopback", kind = ProviderConfig.Kind.OpenAiCompat, baseUrl = "http://127.0.0.1:8080/v1",
            model = "lfm2.5-local", capabilities = Capabilities(toolCalls = true, vision = true, contextTokens = 16_384, reasoning = false),
            name = "Local Loopback",
        )
        store.save(localLoopback, "")
        assertTrue(store.choose(ModelRole.Main, RoleChoice.Model("local-loopback")))
        store.save(cloudVision, "sk-cloud")
        assertTrue(store.choose(ModelRole.Vision, RoleChoice.Model("cloud-vision")))

        NosihAgentBridge.attach(
            localChatModelProvider = { _, _ -> null },
            preferLocalOnDeviceModel = { true },
            allowExternalNetwork = { false },
        )

        assertTrue(NosihAgentBridge.isFullyOffline())
        assertTrue(NosihAgentBridge.isExternalNetworkBlocked("https://example.com/page"))
        assertFalse(NosihAgentBridge.isExternalNetworkBlocked("http://127.0.0.1:8080/v1"))
        assertFalse(NosihAgentBridge.isExternalNetworkBlocked("http://localhost:11434/api/chat"))
        assertTrue(NosihAgentBridge.isExternalAiBlocked("https://api.example.test/v1"))
        assertFalse(NosihAgentBridge.isExternalAiBlocked("http://127.0.0.1:8080/v1"))

        // Text-only local provider returns null for Vision: must NOT silently fall back to cloud Vision.
        assertNull(store.primaryModelFor(ModelRole.Vision))
        assertTrue(store.fallbackChain(ModelRole.Vision).first.isEmpty())
        // Loopback local server remains allowed in FULLY_OFFLINE / LOCAL_ONLY mode.
        assertEquals("model-local-loopback", store.primaryModelFor(ModelRole.Main)?.name)

        // Throwing allowExternalNetwork callback fails closed to offline.
        NosihAgentBridge.attach(allowExternalNetwork = { error("policy read failed") })
        assertTrue(NosihAgentBridge.isFullyOffline())
        assertTrue(NosihAgentBridge.isExternalNetworkBlocked("https://example.com"))
    }

    @Test
    fun privacyGuardBlocksPreSnapshotPaymentUrisAndSystemActions() = runBlocking {
        val blockedPkg = "com.bank.secret"
        NosihAgentBridge.attach(
            privacyAppGuard = { pkg, _ -> if (pkg == blockedPkg) "Blocked by Privacy Guardian" else null },
        )

        var innerSnapshotCalls = 0
        var innerPeekCalls = 0
        val delegate = fakeScreenPort("com.example.notes")
        val countingInner = object : ScreenPort by delegate {
            override suspend fun snapshot(): ScreenSnapshot {
                innerSnapshotCalls++
                return delegate.snapshot()
            }
            override suspend fun peek(): ScreenSnapshot {
                innerPeekCalls++
                return delegate.peek()
            }
            override fun uiChanges() = flowOf(Unit)
        }

        // Foreground blocked: snapshot() and peek() must abort BEFORE calling inner.
        val fgBlockedPort = NosihPrivacyGuardedScreenPort(countingInner) { listOf(blockedPkg) }
        expectBlocked(blockedPkg) { fgBlockedPort.snapshot() }
        expectBlocked(blockedPkg) { fgBlockedPort.peek() }
        assertEquals(0, innerSnapshotCalls)
        assertEquals(0, innerPeekCalls)

        // Newly guarded ScreenPort methods must block on protected foreground apps.
        expectBlocked(blockedPkg) { fgBlockedPort.systemAction(SystemAction.ShowAlarms) }
        expectBlocked(blockedPkg) { fgBlockedPort.bulkCalendarInsert(emptyList()) }
        expectBlocked(blockedPkg) { fgBlockedPort.systemCommand("id") }
        expectBlocked(blockedPkg) { fgBlockedPort.presentToUser() }
        expectBlocked(blockedPkg) { fgBlockedPort.uiChanges().first() }

        // Implicit UPI payment links and intent: URIs targeting blocked packages must be rejected.
        val allowedFgPort = NosihPrivacyGuardedScreenPort(countingInner) { listOf("com.example.notes") }
        expectBlocked("upi") { allowedFgPort.openLink(null, "upi://pay?pa=merchant@upi&am=100", null) }
        expectBlocked(blockedPkg) {
            allowedFgPort.openLink(null, "intent://pay#Intent;scheme=https;package=$blockedPkg;end", null)
        }
    }
}
