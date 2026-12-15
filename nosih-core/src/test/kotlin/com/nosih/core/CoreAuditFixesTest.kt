package com.nosih.core

import com.nosih.core.assembly.toolDispatcher
import com.nosih.core.cap.discord.DiscordApi
import com.nosih.core.cap.mcp.HttpMcpEndpoint
import com.nosih.core.cap.mcp.McpClientException
import com.nosih.core.cap.mcp.McpOAuthTokens
import com.nosih.core.cap.root.RootCommandClass
import com.nosih.core.cap.sandbox.clearPreparedSkillNeeds
import com.nosih.core.cap.web.DownloadAddressPolicy
import com.nosih.core.miniapp.ReadOnlySql
import com.nosih.core.net.PublicAddressPolicy
import com.nosih.core.search.DirectFetch
import com.nosih.core.search.WebFetchResult
import okhttp3.Dns
import okio.Buffer
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import com.nosih.core.cap.discord.DiscordAuthException
import com.nosih.core.cap.discord.DiscordGateway
import com.nosih.core.cap.mcp.LegacySseMcpEndpoint
import com.nosih.core.cap.mcp.McpOAuth
import com.nosih.core.cap.mcp.McpOAuthException
import com.nosih.core.cap.mcp.McpOAuthRegistration
import com.nosih.core.cap.mcp.McpOAuthServer
import com.nosih.core.cap.sandbox.FakeSandbox
import com.nosih.core.cap.sandbox.RootfsExtractor
import com.nosih.core.cap.sandbox.SandboxPort
import com.nosih.core.cap.sandbox.UnsafeArchiveException
import com.nosih.core.cap.slack.SlackApi
import com.nosih.core.cap.slack.SlackSocket
import com.nosih.core.cap.telegram.TelegramApi
import com.nosih.core.learn.knowledge.ScriptEntry
import com.nosih.core.learn.skills.SkillDeps
import com.nosih.core.learn.skills.SkillFetch
import com.nosih.core.model.Part
import com.nosih.core.tool.FakeScreen
import com.nosih.core.tool.execute
import com.nosih.core.workspace.SandboxTree
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.archivers.tar.TarConstants
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.concurrent.TimeUnit

class CoreAuditFixesTest {
    @get:Rule val tmp = TemporaryFolder()

    // ---------- 1. RootfsExtractor ----------

    private fun tarGz(vararg entries: Pair<String, ByteArray?>): ByteArrayInputStream {
        val bytes = ByteArrayOutputStream()
        TarArchiveOutputStream(GzipCompressorOutputStream(bytes)).use { tar ->
            tar.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
            for ((name, data) in entries) {
                if (data == null) {
                    tar.putArchiveEntry(TarArchiveEntry(name).apply { mode = 0x41ed })
                } else {
                    tar.putArchiveEntry(TarArchiveEntry(name, TarConstants.LF_NORMAL).apply { mode = 0x81a4; size = data.size.toLong() })
                    tar.write(data)
                }
                tar.closeArchiveEntry()
            }
        }
        return ByteArrayInputStream(bytes.toByteArray())
    }

    @Test fun rootfsRejectsRawDotDotAndNonDirRootAndSymlinkRoot() {
        val d1 = tmp.newFolder("rootfs1")
        try {
            RootfsExtractor.extract(tarGz("a/../b" to "hi".toByteArray()), d1)
            fail("expected UnsafeArchiveException for raw .. segment")
        } catch (_: UnsafeArchiveException) { }

        val d2 = tmp.newFolder("rootfs2")
        try {
            RootfsExtractor.extract(tarGz("." to "file-at-root".toByteArray()), d2)
            fail("expected UnsafeArchiveException for non-directory entry at root")
        } catch (_: UnsafeArchiveException) { }

        val d3 = tmp.newFolder("rootfs3")
        try {
            RootfsExtractor.extract(tarGz("big.bin" to ByteArray(64) { 1 }), d3, maxBytes = 16)
            fail("expected UnsafeArchiveException when archive exceeds maxBytes")
        } catch (_: UnsafeArchiveException) { }

        val realTarget = tmp.newFolder("rootfs-real")
        val symRoot = File(tmp.root, "rootfs-sym")
        Files.createSymbolicLink(symRoot.toPath(), realTarget.toPath())
        try {
            RootfsExtractor.extract(tarGz("a.txt" to "hi".toByteArray()), symRoot)
            fail("expected UnsafeArchiveException for symlinked root")
        } catch (_: UnsafeArchiveException) { }
    }

    // ---------- 2. SkillDeps & SandboxTools.runScript ----------

    @Test fun skillDepsRejectsMaliciousRequirementsAndQuotesShellSafely() {
        val reqs = """
            pypdf>=4.0
            uvicorn[standard]==0.29.0
            requests=os
            bad;id
            bad|id
            bad$(id)
            bad`id`
            "quoted"
            foo bar
            -r other.txt
        """.trimIndent().toByteArray()
        val needs = SkillDeps.needs("", mapOf("requirements.txt" to reqs), emptySet())
        assertEquals(listOf("py:pypdf>=4.0", "py:uvicorn[standard]==0.29.0"), needs)

        val script = SkillDeps.installScript(
            listOf(
                "apk:bash",
                "apk:bad;id",
                "py:pillow=PIL",
                "py:evil=os;id",
                "py:bad`id`",
                "py:requests>=2.0",
                "npm:docx",
                "npm:bad\$(id)",
            ),
        )
        assertTrue(script, script.contains("importlib.import_module(sys.argv[1])"))
        assertFalse(script, script.contains("import \$2"))
        assertFalse(script, script.contains("\$want"))
        assertFalse(script, script.contains("\$pyrest"))
        assertFalse(script, script.contains("bad;id"))
        assertFalse(script, script.contains("evil"))
        assertFalse(script, script.contains("bad`id`"))
    }

    @Test fun runScriptVerifiesScriptBeforeInstallingDependencies() = runTest {
        val fake = FakeSandbox()
        val skillRel = "imported/demo"
        val scriptFile = File(fake.skillsDir, "$skillRel/scripts/run.py").apply {
            parentFile.mkdirs()
            writeText("print('hi')\n")
        }
        assertTrue(scriptFile.exists())
        fake.manifests[skillRel] = listOf(
            ScriptEntry(file = "scripts/run.py", runnable = true, needs = listOf("py:pypdf"), interpreter = "/usr/bin/python3"),
        )
        fake.tampered += "$skillRel/scripts/run.py"

        val d = toolDispatcher(FakeScreen(), sandbox = fake)
        val res = d.execute(
            Part.ToolCall(
                "c1",
                "run_bundled_script",
                buildJsonObject {
                    put("source", skillRel)
                    put("script", "scripts/run.py")
                }.toString(),
            ),
        )
        assertEquals("script_unavailable", res.content["error"]?.jsonPrimitive?.content)
        assertTrue("installScript must not run when verifyScript fails", fake.runs.isEmpty())
    }

    // ---------- 5. LegacySseMcpClient ----------

    @Test fun legacySseResolveEndpointRequiresExactSchemeAndPort() {
        val httpsBase = "https://mcp.example.com:8443/sse".toHttpUrl()
        assertNotNull(LegacySseMcpEndpoint.resolveEndpoint(httpsBase, "/messages"))
        assertNotNull(LegacySseMcpEndpoint.resolveEndpoint(httpsBase, "https://mcp.example.com:8443/messages"))
        assertNull(LegacySseMcpEndpoint.resolveEndpoint(httpsBase, "https://mcp.example.com:9443/messages"))
        assertNull(LegacySseMcpEndpoint.resolveEndpoint(httpsBase, "http://mcp.example.com:8443/messages"))
        val httpBase = "http://mcp.example.com:8080/sse".toHttpUrl()
        assertNull(LegacySseMcpEndpoint.resolveEndpoint(httpBase, "https://mcp.example.com:8080/messages"))
        assertNull(LegacySseMcpEndpoint.resolveEndpoint(httpBase, "http://mcp.example.com:8081/messages"))
    }

    // ---------- 6. McpOAuth ----------

    @Test fun mcpOAuthRejectsLoopbackForRemoteServerAndSendsClientSecretAndCapsBody() = runBlocking {
        // 6a. Remote server must not accept loopback OAuth endpoints
        val server = MockWebServer().also { it.start() }
        try {
            val base = server.url("/").newBuilder().host("127.0.0.1").build().toString().trimEnd('/')
            val oauth = McpOAuth(OkHttpClient())

            val remoteMeta = McpOAuthServer(
                authorizationEndpoint = "$base/authorize".toHttpUrl(),
                tokenEndpoint = "$base/token".toHttpUrl(),
                registrationEndpoint = "$base/register".toHttpUrl(),
                resource = "https://remote.example.com/mcp".toHttpUrl(),
            )
            val errExchange = runCatching {
                oauth.exchange(remoteMeta, McpOAuthRegistration("cid", "sec"), "code", oauth.newAttempt("http://127.0.0.1:1/cb"), remoteMeta.resource)
            }.exceptionOrNull()
            assertTrue(errExchange is McpOAuthException)
            assertEquals(0, server.requestCount)

            val errRegister = runCatching {
                oauth.register(remoteMeta, "http://127.0.0.1:1/cb")
            }.exceptionOrNull()
            assertTrue(errRegister is McpOAuthException)
            assertEquals(0, server.requestCount)

            // 6b. exchange() includes client_secret when non-null
            server.enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody("""{"access_token":"at","expires_in":3600}"""))
            val localMeta = McpOAuthServer(
                authorizationEndpoint = "$base/authorize".toHttpUrl(),
                tokenEndpoint = "$base/token".toHttpUrl(),
                registrationEndpoint = null,
                resource = "$base/mcp".toHttpUrl(),
            )
            val attempt = oauth.newAttempt("http://127.0.0.1:1/cb")
            oauth.exchange(localMeta, McpOAuthRegistration("cid", "top-secret"), "code1", attempt, localMeta.resource)
            val body = server.takeRequest().body.readUtf8()
            assertTrue("client_secret must be sent in exchange()", body.contains("client_secret=top-secret"))

            // 6c. executeRaw() caps response body at 1 MiB
            val oversized = "a".repeat((McpOAuth.MAX_RESPONSE_BYTES + 16).toInt())
            server.enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody(oversized))
            val errTooBig = runCatching {
                oauth.exchange(localMeta, McpOAuthRegistration("cid", null), "code2", attempt, localMeta.resource)
            }.exceptionOrNull()
            assertTrue(errTooBig is McpOAuthException)
            assertEquals("oauth_response_too_large", errTooBig?.message)
        } finally {
            server.shutdown()
        }
    }

    // ---------- 7. SkillFetch ----------

    @Test fun skillFetchValidatesGithubAndEnforcesSsrfPolicy() {
        assertNull(SkillFetch.github("o/r@../evil"))
        assertNull(SkillFetch.github("o/r@main?x=1"))
        assertNull(SkillFetch.github("o/r@main#frag"))
        assertNull(SkillFetch.github("https://github.com/../r"))
        assertNull(SkillFetch.github("https://github.com/o/.."))
        assertNull(SkillFetch.github("https://github.com/o/r/tree/.."))

        val server = MockWebServer().also { it.start() }
        try {
            server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "http://169.254.169.254/latest/meta-data/"))
            val prodFetch = SkillFetch(OkHttpClient())
            try {
                prodFetch.fetch(server.url("/skill.md").toString(), now = 1L)
                fail("SkillFetch must refuse loopback URL by default")
            } catch (_: IOException) { }
            assertEquals(0, server.requestCount)

            val testFetch = SkillFetch(OkHttpClient(), allowLoopbackForTest = true)
            try {
                testFetch.fetch(server.url("/redirect").toString(), now = 1L)
                fail("SkillFetch must refuse redirect to link-local address")
            } catch (_: IOException) { }
        } finally {
            server.shutdown()
        }
    }

    // ---------- 8. TelegramApi ----------

    @Test(timeout = 10_000) fun telegramApiResumesWithExceptionOnBodyReadError() = runBlocking {
        val server = MockWebServer().also { it.start() }
        try {
            // Advertise 1024 bytes but disconnect immediately after headers so body.string() / stream.read() throws IOException
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setHeader("Content-Length", "1024")
                    .setBody("partial")
                    .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY),
            )
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setHeader("Content-Length", "1024")
                    .setBody("partial")
                    .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY),
            )
            val base = server.url("/").toString().trimEnd('/')
            val api = TelegramApi(OkHttpClient(), baseUrl = base)

            val err1 = withTimeout(5_000) {
                runCatching { api.getMe("123456:abcdefghijklmnopqrstuvwxyz") }.exceptionOrNull()
            }
            assertNotNull("executeOnce must not hang on body read failure", err1)

            val err2 = withTimeout(5_000) {
                runCatching { api.downloadFile("123456:abcdefghijklmnopqrstuvwxyz", "photos/a.jpg") }.exceptionOrNull()
            }
            assertNotNull("executeBytesCall must not hang on body read failure", err2)
        } finally {
            server.shutdown()
        }
    }

    // ---------- 9. SandboxTree ----------

    @Test(timeout = 10_000) fun sandboxTreeEnforcesLockModesAndDoesNotLeakOnCancellation() = runBlocking {
        val tree = SandboxTree()
        // Exclusive -> Exclusive & Exclusive -> Shared allowed
        val r1 = tree.exclusive {
            tree.exclusive {
                tree.shared { "ok" }
            }
        }
        assertEquals("ok", r1)

        // Shared -> Shared allowed
        val r2 = tree.shared { tree.shared { "shared-ok" } }
        assertEquals("shared-ok", r2)

        // Shared -> Exclusive throws IllegalStateException
        val upgradeErr = runCatching {
            tree.shared {
                tree.exclusive { "nope" }
            }
        }.exceptionOrNull()
        assertTrue(upgradeErr is IllegalStateException)

        // Cancellation while waiting for shared() does not leak holders
        val exclusiveEntered = CompletableDeferred<Unit>()
        val releaseExclusive = CompletableDeferred<Unit>()
        val exJob = launch {
            tree.exclusive {
                exclusiveEntered.complete(Unit)
                releaseExclusive.await()
            }
        }
        exclusiveEntered.await()
        val waiter = launch { tree.shared { } }
        delay(50)
        waiter.cancelAndJoin()
        releaseExclusive.complete(Unit)
        exJob.join()

        // Must still be able to acquire exclusive cleanly (proves holders == 0 and noShared unlocked)
        val after = withTimeout(2_000) { tree.exclusive { "clean" } }
        assertEquals("clean", after)
    }

    // ---------- 10. SandboxTools.shareFile & ShareRules ----------

    @Test fun shareFileRefusesHardlinkAndHoldsTreeShared() = runTest {
        val fake = FakeSandbox()
        var shareSawSharedLock = false
        val wrapped = object : SandboxPort by fake {
            override suspend fun share(file: File, name: String): String {
                // Inside tree.shared, attempting an upgrade to tree.exclusive throws IllegalStateException
                shareSawSharedLock = runCatching { tree.exclusive { } }.exceptionOrNull() is IllegalStateException
                return fake.share(file, name)
            }
        }
        val d = toolDispatcher(FakeScreen(), sandbox = wrapped)
        val wsDir = fake.workspaceDir("default")
        val orig = File(wsDir, "orig.txt").apply { writeText("hello") }
        val link = File(wsDir, "hard.txt")
        Files.createLink(link.toPath(), orig.toPath())

        // Hardlinked file (nlink == 2) must be rejected by openRead
        val linkedRes = d.execute(
            Part.ToolCall("s1", "share_file", buildJsonObject { put("path", "hard.txt") }.toString()),
        )
        assertEquals("linked_file", linkedRes.content["error"]?.jsonPrimitive?.content)

        // Regular single-link file succeeds and holds tree.shared while calling sandbox.share
        val solo = File(wsDir, "solo.txt").apply { writeText("solo") }
        assertTrue(solo.exists())
        val okRes = d.execute(
            Part.ToolCall("s2", "share_file", buildJsonObject { put("path", "solo.txt") }.toString()),
        )
        assertEquals("true", okRes.content["ok"]?.jsonPrimitive?.content)
        assertTrue("sandbox.share must run inside sandbox.tree.shared", shareSawSharedLock)
    }

    // ---------- 11. SlackApi ----------

    @Test fun slackApiDownloadPrivateFileValidatesHostHttpsAndDisablesRedirects() = runBlocking {
        val server = MockWebServer().also { it.start() }
        try {
            val apiProd = SlackApi(OkHttpClient())
            // Non-HTTPS rejected
            assertTrue(runCatching { apiProd.downloadPrivateFile("xoxb-12345678901234567890", "http://files.slack.com/f.png") }.isFailure)
            // Untrusted hosts rejected
            assertTrue(runCatching { apiProd.downloadPrivateFile("xoxb-12345678901234567890", "https://evil.com/f.png") }.isFailure)
            assertTrue(runCatching { apiProd.downloadPrivateFile("xoxb-12345678901234567890", "https://evilslack.com/f.png") }.isFailure)
            // Loopback rejected by default
            assertTrue(runCatching { apiProd.downloadPrivateFile("xoxb-12345678901234567890", server.url("/f.png").toString()) }.isFailure)
            assertEquals(0, server.requestCount)

            // Redirects are not followed (302 fails instead of leaking Bearer token)
            server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", server.url("/leaked").toString()))
            val apiTest = SlackApi(OkHttpClient(), allowLoopbackForTest = true)
            val redirErr = runCatching { apiTest.downloadPrivateFile("xoxb-12345678901234567890", server.url("/f.png").toString()) }.exceptionOrNull()
            assertTrue(redirErr is IOException)
            assertEquals(1, server.requestCount)
        } finally {
            server.shutdown()
        }
    }

    // ---------- 12. DiscordGateway & SlackSocket ----------

    @Test(timeout = 10_000) fun discordGatewayPropagates4004AuthCloseWithoutRace() = runBlocking {
        val server = MockWebServer().also { it.start() }
        try {
            server.enqueue(
                MockResponse().withWebSocketUpgrade(
                    object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) {
                            webSocket.close(4004, "Authentication failed")
                        }
                    },
                ),
            )
            val wsUrl = server.url("/").toString().replace("http://", "ws://")
            val gateway = DiscordGateway(OkHttpClient.Builder().readTimeout(0, TimeUnit.SECONDS).build())
            val err = runCatching {
                gateway.runSession(wsUrl, "Bot bad-token") { }
            }.exceptionOrNull()
            assertTrue("Expected DiscordAuthException, got $err", err is DiscordAuthException)
        } finally {
            server.shutdown()
        }
    }

    @Test(timeout = 10_000) fun slackSocketPropagatesFailureWithoutRace() = runBlocking {
        val server = MockWebServer().also { it.start() }
        try {
            server.enqueue(MockResponse().setResponseCode(500).setBody("boom"))
            val wsUrl = server.url("/").toString().replace("http://", "ws://")
            val socket = SlackSocket(OkHttpClient.Builder().readTimeout(0, TimeUnit.SECONDS).build())
            val err = runCatching {
                socket.runSession(wsUrl) { }
            }.exceptionOrNull()
            assertNotNull("Expected failure exception to propagate", err)
        } finally {
            server.shutdown()
        }
    }

    // ---------- 13. Round-2 Audit Fixes: RootCommandClass & ReadOnlySql ----------

    @Test fun rootCommandClassRound2BypassesBlocked() {
        // POSIX \<newline> line continuation
        assertEquals(RootCommandClass.Kind.Changes, RootCommandClass.classify("r\\\nm -rf /"))
        assertEquals(RootCommandClass.Kind.Changes, RootCommandClass.classify("ls \\\n; rm -rf /"))
        assertEquals(RootCommandClass.Kind.ReadOnly, RootCommandClass.classify("ls \\\n/data"))

        // >&<fd> trailing non-delimiter characters
        assertEquals(RootCommandClass.Kind.Changes, RootCommandClass.classify("echo hi >&1file"))
        assertEquals(RootCommandClass.Kind.Changes, RootCommandClass.classify("echo hi >&-1"))
        assertEquals(RootCommandClass.Kind.ReadOnly, RootCommandClass.classify("ls /data 2>&1"))
        assertEquals(RootCommandClass.Kind.ReadOnly, RootCommandClass.classify("ls /data 2>&1|head"))

        // sqlite3 -cmd without positional SQL must not be ReadOnly (reads stdin)
        assertEquals(RootCommandClass.Kind.Changes, RootCommandClass.classify("sqlite3 -cmd 'SELECT 1' /data/test.db"))
        assertEquals(RootCommandClass.Kind.ReadOnly, RootCommandClass.classify("sqlite3 -cmd '.headers on' /data/test.db 'SELECT 1'"))

        // uniq bare '-' counts as file operand
        assertEquals(RootCommandClass.Kind.Changes, RootCommandClass.classify("uniq - /data/out.txt"))
        assertEquals(RootCommandClass.Kind.ReadOnly, RootCommandClass.classify("uniq -"))

        // dumpsys state-mutating verbs
        for (verb in listOf("force-inactive", "kill-all", "send-trim-memory", "add", "remove")) {
            assertEquals("dumpsys $verb must be Changes", RootCommandClass.Kind.Changes, RootCommandClass.classify("dumpsys activity $verb"))
        }
    }

    @Test fun readOnlySqlRecognizesBracketAndBacktickIdentifiers() {
        assertNotNull(ReadOnlySql.check("SELECT [a/*] FROM t; DELETE FROM t -- [*/]"))
        assertNotNull(ReadOnlySql.check("SELECT `a/*` FROM t; DROP TABLE t -- `*/`"))
        assertEquals("internal_table", ReadOnlySql.check("SELECT * FROM [_mika_log]"))
        assertEquals("internal_table", ReadOnlySql.check("SELECT * FROM `_mika_log`"))
        assertEquals("not_select", ReadOnlySql.check("SELECT [unclosed FROM t"))
        assertEquals("not_select", ReadOnlySql.check("SELECT `unclosed FROM t"))
        assertNull(ReadOnlySql.check("SELECT [name], `title` FROM notes"))
    }

    // ---------- 14. Round-2 Audit Fixes: McpOAuth SSRF & Cancellation ----------

    @Test(timeout = 10_000) fun mcpOAuthRejectsNullResourceLoopbackUserinfoDnsRebindingAndCancels() = runBlocking {
        val server = MockWebServer().also { it.start() }
        try {
            val base = server.url("/").newBuilder().host("127.0.0.1").build().toString().trimEnd('/')
            val oauth = McpOAuth(OkHttpClient())

            // resource == null must default allowLoopback = false
            val nullResourceMeta = McpOAuthServer("$base/authorize".toHttpUrl(), "$base/token".toHttpUrl(), "$base/register".toHttpUrl(), null)
            assertTrue(runCatching { oauth.register(nullResourceMeta, "http://127.0.0.1:1/cb") }.exceptionOrNull() is McpOAuthException)
            assertTrue(runCatching { oauth.exchange(nullResourceMeta, McpOAuthRegistration("cid", null), "c", oauth.newAttempt("http://127.0.0.1:1/cb"), null) }.exceptionOrNull() is McpOAuthException)
            assertTrue(runCatching { oauth.refresh(McpOAuthTokens("at", "rt", 0L, "cid", null, "$base/token", resource = null)) }.exceptionOrNull() is McpOAuthException)
            assertEquals(0, server.requestCount)

            // Userinfo rejected
            val userinfoTokens = McpOAuthTokens("at", "rt", 0L, "cid", null, "https://user:pass@auth.example.com/token", resource = "https://mcp.example.com")
            assertTrue(runCatching { oauth.refresh(userinfoTokens) }.exceptionOrNull() is McpOAuthException)

            // guardedDns blocks DNS rebinding to private IP
            val evilDns = Dns { listOf(InetAddress.getByName("169.254.169.254")) }
            val rebindOAuth = McpOAuth(OkHttpClient.Builder().dns(evilDns).build())
            val rebindErr = runCatching {
                rebindOAuth.refresh(McpOAuthTokens("at", "rt", 0L, "cid", null, "https://auth.example.com/token", resource = "https://mcp.example.com"))
            }.exceptionOrNull()
            assertTrue("Expected McpOAuthException on DNS rebind, got $rebindErr", rebindErr is McpOAuthException)

            // Coroutine cancellation cancels OkHttp Call promptly
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
            val localMeta = McpOAuthServer("$base/authorize".toHttpUrl(), "$base/token".toHttpUrl(), null, "$base/mcp".toHttpUrl())
            val job = launch {
                oauth.exchange(localMeta, McpOAuthRegistration("cid", null), "c", oauth.newAttempt("http://127.0.0.1:1/cb"), localMeta.resource)
            }
            delay(100)
            withTimeout(3_000) { job.cancelAndJoin() }
        } finally {
            server.shutdown()
        }
    }

    // ---------- 15. Round-2 Audit Fixes: PublicAddressPolicy, DownloadAddressPolicy, Proxy SSRF ----------

    @Test fun publicAndDownloadAddressPoliciesBlockIpv6TransitionHexOctalAndUserinfo() {
        for (addr in listOf(
            "0:0:0:0:ffff:0:0a00:0001", // IPv4-translated ::ffff:0:0:0/96
            "64:ff9b:1::1",             // Local-use NAT64 64:ff9b:1::/48
            "2002:7f00:0001::1",        // 6to4 2002::/16
            "2001:0000:4136:e378::1",   // Teredo 2001::/32
            "::10.0.0.1",               // Deprecated IPv4-compatible ::/96
        )) {
            assertTrue("$addr must be blocked", PublicAddressPolicy.blockedAddress(InetAddress.getByName(addr)))
        }
        assertFalse(PublicAddressPolicy.blockedAddress(InetAddress.getByName("2606:4700::1111")))
        assertFalse(PublicAddressPolicy.blockedAddress(InetAddress.getByName("2001:4860:4860::8888")))
        assertFalse(PublicAddressPolicy.blockedAddress(InetAddress.getByName("fc00::2")))
        assertFalse(PublicAddressPolicy.blockedAddress(InetAddress.getByName("fdfe:dcba:9876::1")))

        // Hex & octal IPv4 literals
        assertTrue(PublicAddressPolicy.blockedHost("0x7f000001"))
        assertTrue(PublicAddressPolicy.blockedHost("0x7f.0.0.1"))
        assertTrue(PublicAddressPolicy.blockedHost("0177.0.0.1"))
        assertFalse(PublicAddressPolicy.blockedHost("8.8.8.8"))

        // DownloadAddressPolicy rejects userinfo
        assertNotNull(DownloadAddressPolicy.refusal("https://user:pass@example.com/file.pdf"))
        assertNull(DownloadAddressPolicy.refusal("https://example.com/file.pdf"))
    }

    @Test fun directFetchAndSkillFetchValidateDnsBeforeProxiedRequests() = runBlocking {
        val proxyServer = MockWebServer().also { it.start() }
        try {
            val proxy = Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", proxyServer.port))
            val privateDns = Dns { listOf(InetAddress.getByName("10.0.0.1")) }
            val proxiedClient = OkHttpClient.Builder().proxy(proxy).dns(privateDns).build()

            val dfRes = DirectFetch(proxiedClient).fetch("https://internal.example.com/secret")
            assertTrue("Expected blocked_address, got $dfRes", dfRes is WebFetchResult.Failure && dfRes.code == "blocked_address")
            assertEquals("Proxy must not receive request for private IP host", 0, proxyServer.requestCount)

            val sfErr = runCatching { SkillFetch(proxiedClient).fetch("https://internal.example.com/skill.md", now = 1L) }.exceptionOrNull()
            assertTrue("Expected BlockedAddress/IOException, got $sfErr", sfErr is IOException)
            assertEquals("Proxy must not receive SkillFetch request for private IP host", 0, proxyServer.requestCount)
        } finally {
            proxyServer.shutdown()
        }
    }

    // ---------- 16. Round-2 Audit Fixes: SlackApi uploadImage & DiscordApi downloadAttachment ----------

    @Test fun slackUploadImageAndDiscordDownloadAttachmentEnforceSsrfPolicy() = runBlocking {
        val server = MockWebServer().also { it.start() }
        try {
            // Slack uploadImage rejects untrusted / non-HTTPS upload_url
            server.enqueue(MockResponse().setBody("""{"ok":true,"upload_url":"http://169.254.169.254/steal","file_id":"F1"}"""))
            val slackProd = SlackApi(OkHttpClient(), baseUrl = server.url("/api").toString().trimEnd('/'))
            val slackErr = runCatching {
                slackProd.uploadImage("xoxb-12345678901234567890", "D1", byteArrayOf(1, 2, 3), "a.png")
            }.exceptionOrNull()
            assertTrue("Expected IOException for untrusted upload_url, got $slackErr", slackErr is IOException)
            assertEquals(1, server.requestCount)

            // Discord downloadAttachment rejects http, private IP, userinfo, and redirects to private IP
            val discordProd = DiscordApi(OkHttpClient())
            assertTrue(runCatching { discordProd.downloadAttachment("http://cdn.discordapp.com/a.png") }.isFailure)
            assertTrue(runCatching { discordProd.downloadAttachment("https://user:pass@cdn.discordapp.com/a.png") }.isFailure)
            assertTrue(runCatching { discordProd.downloadAttachment(server.url("/a.png").toString()) }.isFailure)
            assertEquals(1, server.requestCount)

            // Redirect to private IP blocked even with allowLoopbackForTest = true
            server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "https://169.254.169.254/latest"))
            val discordTest = DiscordApi(OkHttpClient(), allowLoopbackForTest = true)
            assertTrue(runCatching { discordTest.downloadAttachment(server.url("/redir").toString()) }.isFailure)
        } finally {
            server.shutdown()
        }
    }

    // ---------- 17. Round-2 Audit Fixes: DiscordGateway, SlackSocket, TelegramApi ----------

    @Test(timeout = 15_000) fun discordGatewayFatalCodesResumeUrlAndCancel() = runBlocking {
        assertTrue(DiscordGateway.isSafeResumeGatewayUrl("wss://gateway.discord.gg/?v=10&encoding=json"))
        assertTrue(DiscordGateway.isSafeResumeGatewayUrl("wss://gateway-us-east1-b.discord.gg"))
        assertFalse(DiscordGateway.isSafeResumeGatewayUrl("ws://gateway.discord.gg"))
        assertFalse(DiscordGateway.isSafeResumeGatewayUrl("wss://evil.example.com"))
        assertFalse(DiscordGateway.isSafeResumeGatewayUrl("wss://user:pass@gateway.discord.gg"))

        for (code in listOf(4010, 4011, 4012, 4013, 4014)) {
            val server = MockWebServer().also { it.start() }
            try {
                server.enqueue(
                    MockResponse().withWebSocketUpgrade(
                        object : WebSocketListener() {
                            override fun onOpen(webSocket: WebSocket, response: Response) {
                                webSocket.close(code, "Fatal $code")
                            }
                        },
                    ),
                )
                val wsUrl = server.url("/").toString().replace("http://", "ws://")
                val err = runCatching {
                    DiscordGateway(OkHttpClient.Builder().readTimeout(0, TimeUnit.SECONDS).build())
                        .runSession(wsUrl, "Bot token") { }
                }.exceptionOrNull()
                assertTrue("Close code $code must throw DiscordAuthException, got $err", err is DiscordAuthException)
            } finally {
                server.shutdown()
            }
        }
    }

    @Test fun telegramApiValidatesFilePathAndCapsApiResponse() = runBlocking {
        for (bad in listOf("../secret", "/etc/passwd", "photos/a?x=1", "photos/a#frag", "photos/a@b", "photos//a.jpg", "photos/./a.jpg")) {
            assertTrue("$bad must be rejected", runCatching { TelegramApi.validateFilePathSegments(bad) }.isFailure)
        }
        assertEquals(listOf("photos", "file_1.jpg"), TelegramApi.validateFilePathSegments("photos/file_1.jpg"))

        val server = MockWebServer().also { it.start() }
        try {
            val huge = "x".repeat((TelegramApi.MAX_API_RESPONSE_BYTES + 16).toInt())
            server.enqueue(MockResponse().setBody(huge))
            val api = TelegramApi(OkHttpClient(), baseUrl = server.url("/").toString().trimEnd('/'))
            val err = runCatching { api.getMe("123456:abcdefghijklmnopqrstuvwxyz") }.exceptionOrNull()
            assertTrue("Expected IOException for oversized Telegram API response, got $err", err is IOException)
        } finally {
            server.shutdown()
        }
    }

    // ---------- 18. Round-2 Audit Fixes: SkillDeps, RootfsExtractor, MCP SSE Caps, SandboxTools & SandboxTree ----------

    @Test fun skillDepsDedupSpacesWildcardAndGrepFq() {
        val files = mapOf(
            "requirements.txt" to "pypdf >= 4.0, < 5.0\ndjango==4.2.*\n".toByteArray(),
            "run.py" to "import pypdf\n".toByteArray(),
        )
        val needs = SkillDeps.needs("", files, setOf("/usr/bin/python3"))
        assertTrue("Dedup must retain import-mapped py:pypdf=pypdf over py:pypdf >= 4.0, got $needs", "py:pypdf=pypdf" in needs)
        assertFalse("Duplicate pypdf spec should be deduped, got $needs", needs.any { it.startsWith("py:pypdf >=") })
        assertTrue("Wildcard pin django==4.2.* must be accepted, got $needs", "py:django==4.2.*" in needs)

        val script = SkillDeps.installScript(listOf("py:pypdf=pypdf", "py:django==4.2.*"))
        assertTrue("installScript must use grep -Fq", script.contains("grep -Fq"))
    }

    @Test fun rootfsExtractorSkipsSelfHardlinkAndWrapsNonEmptyDirConflict() {
        val d1 = tmp.newFolder("rootfs-selflink")
        val bytes = ByteArrayOutputStream()
        TarArchiveOutputStream(GzipCompressorOutputStream(bytes)).use { tar ->
            val f = TarArchiveEntry("a.txt", TarConstants.LF_NORMAL).apply { mode = 0x81a4; size = 5 }
            tar.putArchiveEntry(f); tar.write("hello".toByteArray()); tar.closeArchiveEntry()
            val selfLink = TarArchiveEntry("a.txt", TarConstants.LF_LINK).apply { linkName = "a.txt" }
            tar.putArchiveEntry(selfLink); tar.closeArchiveEntry()
        }
        val report = RootfsExtractor.extract(ByteArrayInputStream(bytes.toByteArray()), d1)
        assertEquals("hello", File(d1, "a.txt").readText())
        assertEquals(1, report.skippedTotal)

        val d2 = tmp.newFolder("rootfs-dirconflict")
        val bytes2 = ByteArrayOutputStream()
        TarArchiveOutputStream(GzipCompressorOutputStream(bytes2)).use { tar ->
            tar.putArchiveEntry(TarArchiveEntry("dir/").apply { mode = 0x41ed }); tar.closeArchiveEntry()
            val inside = TarArchiveEntry("dir/child.txt", TarConstants.LF_NORMAL).apply { mode = 0x81a4; size = 2 }
            tar.putArchiveEntry(inside); tar.write("hi".toByteArray()); tar.closeArchiveEntry()
            val replace = TarArchiveEntry("dir", TarConstants.LF_NORMAL).apply { mode = 0x81a4; size = 1 }
            tar.putArchiveEntry(replace); tar.write("x".toByteArray()); tar.closeArchiveEntry()
        }
        try {
            RootfsExtractor.extract(ByteArrayInputStream(bytes2.toByteArray()), d2)
            fail("Expected UnsafeArchiveException when replacing non-empty directory")
        } catch (_: UnsafeArchiveException) { }
    }

    @Test fun mcpSseAndHttpCapsOversizedLinesAndEvents() {
        val overLine = Buffer().writeUtf8("a".repeat(LegacySseMcpEndpoint.MAX_SSE_EVENT_BYTES + 10) + "\n")
        assertTrue(runCatching { LegacySseMcpEndpoint.readLineLimited(overLine) }.exceptionOrNull() is IOException)

        val hugeEvent = "data: " + "a".repeat(HttpMcpEndpoint.MAX_SSE_EVENT_BYTES + 10) + "\n\n"
        assertTrue(runCatching { HttpMcpEndpoint.parseMessages(hugeEvent) }.exceptionOrNull() is McpClientException)
    }

    @Test fun sandboxToolsReinstallsDependenciesAfterRootfsReset() = runTest {
        clearPreparedSkillNeeds()
        val fake = FakeSandbox()
        val rootfsDir = File(fake.skillsDir.parentFile, "rootfs").apply { mkdirs() }
        val skillRel = "imported/resetdemo"
        File(fake.skillsDir, "$skillRel/scripts/run.py").apply {
            parentFile.mkdirs()
            writeText("print('ok')\n")
        }
        fake.manifests[skillRel] = listOf(
            ScriptEntry(file = "scripts/run.py", runnable = true, needs = listOf("py:pypdf"), interpreter = "/usr/bin/python3"),
        )
        val d = toolDispatcher(FakeScreen(), sandbox = fake)
        val args = buildJsonObject { put("source", skillRel); put("script", "scripts/run.py") }.toString()

        d.execute(Part.ToolCall("r1", "run_bundled_script", args))
        val installCountAfterFirst = fake.runs.count { it.argv.firstOrNull() == "/bin/sh" }
        assertEquals(1, installCountAfterFirst)

        // Second run with same rootfs uses cache
        d.execute(Part.ToolCall("r2", "run_bundled_script", args))
        assertEquals(1, fake.runs.count { it.argv.firstOrNull() == "/bin/sh" })

        // Simulate rootfs reset (delete + recreate directory with new mtime/inode)
        rootfsDir.delete()
        rootfsDir.mkdirs()
        rootfsDir.setLastModified(System.currentTimeMillis() + 5_000L)

        d.execute(Part.ToolCall("r3", "run_bundled_script", args))
        assertEquals("Dependencies must reinstall after rootfs reset", 2, fake.runs.count { it.argv.firstOrNull() == "/bin/sh" })
    }

    @Test(timeout = 10_000) fun sandboxTreeOnRevokeCallingSharedDoesNotDeadlockExclusive() = runBlocking {
        val tree = SandboxTree()
        val callbackRanShared = CompletableDeferred<Boolean>()
        val lease = tree.lease(onRevoke = {
            runBlocking {
                tree.shared {
                    callbackRanShared.complete(true)
                }
            }
        })
        try {
            val result = withTimeout(5_000) {
                tree.exclusive { "exclusive-ok" }
            }
            assertEquals("exclusive-ok", result)
            assertTrue(callbackRanShared.await())
            assertTrue(lease.revoked)
        } finally {
            lease.close()
        }
    }
}
