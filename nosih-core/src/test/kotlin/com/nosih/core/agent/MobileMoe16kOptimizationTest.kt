/**
 * End-to-end verification suite for NOSIH's LFM2.5-8B-A1B 16k mobile MoE optimizations.
 *
 * Validates KV-cache-friendly system prompt prefix stability, 16k headroom and token budget presets,
 * idempotent 1-line accessibility-tree compaction, multi-turn `AgentLoop` prompt ceiling enforcement,
 * and `BatchRunner` redundant `waitStable` skip optimization.
 */
package com.nosih.core.agent

import com.nosih.core.action.ActionExecutor
import com.nosih.core.action.ActionRecorder
import com.nosih.core.assembly.toolDispatcher
import com.nosih.core.model.Author
import com.nosih.core.model.Capabilities
import com.nosih.core.model.ChatModel
import com.nosih.core.model.Message
import com.nosih.core.model.ModelReply
import com.nosih.core.model.Part
import com.nosih.core.model.Role
import com.nosih.core.model.StopReason
import com.nosih.core.model.TokenEstimate
import com.nosih.core.model.ToolSpec
import com.nosih.core.run.record.RunSink
import com.nosih.core.safety.gate.ConfirmationGate
import com.nosih.core.safety.guard.OperationGuards
import com.nosih.core.screen.uistate.ActionResult
import com.nosih.core.screen.uistate.ScreenPort
import com.nosih.core.screen.uistate.ScreenSnapshot
import com.nosih.core.screen.uistate.UiElement
import com.nosih.core.testing.TOOLS
import com.nosih.core.testing.answerReply
import com.nosih.core.tool.FakeScreen
import com.nosih.core.tool.Until
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class MobileMoe16kOptimizationTest {

    private val task = Message(Role.User, listOf(Part.Text("Inspect settings and report Wi-Fi status")), Author.User)

    private fun hugeScreenRound(index: Int, app: String = "com.android.settings"): List<Message> {
        val id = "obs_$index"
        val elements = (1..35).joinToString(",") { n ->
            """{"ref":"@e$n","role":"TextView","name":"Screen $index Item $n ${"v".repeat(45)}","bounds":[0,${n * 40},1080,${n * 40 + 36}]}"""
        }
        val tree = """[{"id":1,"nodes":[{"role":"FrameLayout","text":"Screen $index hierarchy ${"h".repeat(600)}"}]}]"""
        val payload = """{"ok":true,"currentApp":"$app","snapshotId":"snap_$index","screenshotId":$index,"elements":[$elements],"tree":$tree}"""
        return listOf(
            Message(Role.Assistant, listOf(Part.ToolCall(id, "phone_observe", "{}")), Author.Mika),
            Message(Role.Tool, listOf(Part.ToolResult(id, payload, isError = false)), Author.Mika),
        )
    }

    private fun shot(id: Int) =
        Message(Role.User, listOf(Part.Text("screen"), Part.Image("AAAA", "image/jpeg", 580, 1280, screenshotId = id)), Author.Mika)

    private fun toolResults(ms: List<Message>) = ms.flatMap { it.parts }.filterIsInstance<Part.ToolResult>()

    @Test
    fun systemPromptIdentityIsMemoizedAndPrefixAnchoredForKvCacheReuse() {
        val first = SystemPrompt.identity()
        val second = SystemPrompt.identity()
        assertSame("default static identity should reuse cached immutable instance", first, second)

        val turn1 = SystemPrompt.assembleStable(first, listOf(SystemPrompt.read("handover")), volatileTail = "Step: 1 | Battery: 85%").render()
        val turn2 = SystemPrompt.assembleStable(first, listOf(SystemPrompt.read("handover")), volatileTail = "Step: 2 | Battery: 84%").render()
        val staticPrefix = SystemPrompt.assemble(first, listOf(SystemPrompt.read("handover")))

        assertTrue(turn1.startsWith(staticPrefix))
        assertTrue(turn2.startsWith(staticPrefix))
        assertEquals(staticPrefix.length + 2, turn1.commonPrefixWith(turn2).substringBefore("Step:").length)
        assertTrue("KV-cache shared prefix ratio should exceed 95%", SystemPrompt.commonPrefixRatio(turn1, turn2) > 0.95)
        assertEquals(1.0, SystemPrompt.commonPrefixRatio(staticPrefix, staticPrefix), 1e-9)
        assertEquals(1.0, SystemPrompt.commonPrefixRatio("", ""), 1e-9)
        assertEquals(0.0, SystemPrompt.commonPrefixRatio("alpha", "omega"), 1e-9)
    }

    @Test
    fun mobile16kWindowPredicateAndBudgetPresetRespectHeadroom() {
        assertTrue(ContextLimits.isMobileMoe16kWindow(16_384))
        assertTrue(ContextLimits.isMobileMoe16kWindow(8_192))
        assertTrue(ContextLimits.isMobileMoe16kWindow(4_096))
        assertFalse(ContextLimits.isMobileMoe16kWindow(-1))
        assertFalse(ContextLimits.isMobileMoe16kWindow(0))
        assertFalse(ContextLimits.isMobileMoe16kWindow(100))
        assertFalse(ContextLimits.isMobileMoe16kWindow(4_095))
        assertFalse(ContextLimits.isMobileMoe16kWindow(16_385))
        assertFalse(ContextLimits.isMobileMoe16kWindow(32_000))
        assertFalse(ContextLimits.isMobileMoe16kWindow(128_000))

        val limits = ContextLimits.forMobileMoe16k()
        assertTrue(limits.isMobile16k)
        assertEquals(ContextLimits.MOBILE_MOE_16K_SAFE_ACTIVE_CEILING, limits.usable)
        assertEquals(14_336, limits.usable)
        assertEquals(16_384 - 2_048, limits.usable)
        assertEquals(3_584, limits.margin)
        assertEquals(10_752, limits.trigger)
        assertEquals(7_168, limits.target)
        assertEquals(8_192, limits.minTrigger)

        val clampedLow = ContextLimits.forMobileMoe16k(triggerOverride = 100)
        assertEquals(limits.minTrigger, clampedLow.trigger)
        val clampedHigh = ContextLimits.forMobileMoe16k(triggerOverride = 20_000)
        assertEquals(limits.usable, clampedHigh.trigger)

        val mobileBudget = ContextBudget.forWindow(16_384)
        assertEquals(ContextBudget.forMobileMoe16k(), mobileBudget)
        assertEquals(4_000, mobileBudget.total)
        assertEquals(ContextBudget().total, ContextBudget.forWindow(32_000).total)
    }

    @Test
    fun pruneForMobileMoe16kCompactsStaleAccessibilityTreesIntoOneLineAndKeepsLatestScreenVerbatim() {
        val history = listOf(task) + (1..6).flatMap { hugeScreenRound(it) + shot(it) }
        val rawLatest = toolResults(history).last().content

        val out = HistoryPruner.pruneForMobileMoe16k(history, TOOLS)
        val rs = toolResults(out).associateBy { it.callId }

        // Older screen observations (obs_1..obs_5) must be compacted to 1-line JSON summaries
        for (i in 1..5) {
            val content = rs.getValue("obs_$i").content
            assertFalse("older screen obs_$i should be single-line", '\n' in content)
            assertTrue("older screen obs_$i should carry omitted marker", HistoryPruner.OMITTED in content)
            val parsed = Json.parseToJsonElement(content) as JsonObject
            assertEquals("snap_$i", parsed.getValue("snapshotId").jsonPrimitive.content)
            assertEquals("com.android.settings", parsed.getValue("currentApp").jsonPrimitive.content)
            assertEquals(35, parsed.getValue("elementCount").jsonPrimitive.int)
            assertFalse("older tree payload must be dropped", "hierarchy" in content)
            assertTrue("older 1-line summary should stay tiny", TokenEstimate.of(content) < 80)
        }

        // Latest screen observation (obs_6) must remain 100% verbatim
        assertEquals(rawLatest, rs.getValue("obs_6").content)
        // Assistant screenshots capped to MOBILE_MOE_16K_MAX_IMAGES
        val keptImages = out.flatMap { it.parts }.filterIsInstance<Part.Image>()
        assertEquals(HistoryPruner.MOBILE_MOE_16K_MAX_IMAGES, keptImages.size)
        assertEquals(listOf<Int?>(5, 6), keptImages.map { it.screenshotId })

        // Re-running mobile 16k pruning must be strictly idempotent and preserve elementCount
        val secondPass = HistoryPruner.pruneForMobileMoe16k(out, TOOLS)
        assertEquals("pruneForMobileMoe16k should be idempotent across repeated passes", out, secondPass)
        val rs2 = toolResults(secondPass).associateBy { it.callId }
        for (i in 1..5) {
            val parsed2 = Json.parseToJsonElement(rs2.getValue("obs_$i").content) as JsonObject
            assertEquals(35, parsed2.getValue("elementCount").jsonPrimitive.int)
        }
    }

    @Test
    fun denseMultiFieldJsonToolResultShrinksDeterministicallyUnderMobile16kThreshold() {
        // 25 medium-sized (180-char) keys: none individually exceeds default LONG_TEXT(300), yet total > 1000 tokens
        val dense = buildJsonObject {
            put("ok", true)
            put("url", "https://example.com/list")
            put("nextOffset", 250)
            for (i in 1..25) put("field_$i", "x".repeat(180))
        }.toString()
        assertTrue(TokenEstimate.of(dense) > HistoryPruner.MOBILE_MOE_16K_BIG_RESULT_TOKENS)

        val history = listOf(
            task,
            Message(Role.Assistant, listOf(Part.ToolCall("c1", "web_read_page", "{}")), Author.Mika),
            Message(Role.Tool, listOf(Part.ToolResult("c1", dense, isError = false)), Author.Mika),
        )
        val shrunk = HistoryPruner.shrinkOversized(history, HistoryPruner.MOBILE_MOE_16K_BIG_RESULT_TOKENS) {
            TokenEstimate.of(it) <= 200
        }
        val content = toolResults(shrunk).single().content
        assertFalse('\n' in content)
        assertTrue(HistoryPruner.OMITTED_READ in content)
        assertTrue("https://example.com/list" in content)
        assertTrue("\"nextOffset\":250" in content)
        assertTrue(TokenEstimate.of(content) < HistoryPruner.MOBILE_MOE_16K_BIG_RESULT_TOKENS)
    }

    @Test
    fun mobileMoe16kCompressorKeepsMultiScreenSessionUnder14kWithLatestScreenVerbatim() {
        val history = listOf(task) + (1..8).flatMap { hugeScreenRound(it) + shot(it) }
        val latestVerbatim = toolResults(history).last().content
        assertTrue("fixture should exceed 16k window", uncalibrated(history) > HistoryPruner.MOBILE_MOE_16K_BUDGET)

        val compressor = ContextCompressor.forMobileMoe16k(TOOLS)
        val result = compressor.compress(history, contextTokens = HistoryPruner.MOBILE_MOE_16K_BUDGET, fixedOverhead = 2_000)

        assertTrue(result.rewritten)
        assertTrue(
            "active prompt (${uncalibrated(result.messages, 2_000)}) must stay under safe 14,336 ceiling",
            uncalibrated(result.messages, 2_000) <= ContextLimits.MOBILE_MOE_16K_SAFE_ACTIVE_CEILING,
        )
        assertEquals(latestVerbatim, toolResults(result.messages).last().content)
        assertTrue(result.messages.sumOf { m -> m.parts.count { it is Part.Image } } <= HistoryPruner.MOBILE_MOE_16K_MAX_IMAGES)
    }

    @Test
    fun agentLoopOn16kMobileModelKeepsSystemPrefixByteIdenticalAndStaysWithinBudget() = runTest {
        var stepCounter = 0
        val screen = object : ScreenPort by FakeScreen() {
            override suspend fun snapshot(): ScreenSnapshot {
                val n = ++stepCounter
                val els = (1..30).map { i ->
                    UiElement("@e$i", "text", "Item ${n}_$i " + "detail ".repeat(14), 10, 20 * i, listOf(0, 0, 100, 20), null, false, false, false)
                }
                return ScreenSnapshot("snap_$n", "com.android.settings", els, 1080, 2400)
            }
        }
        val systems = mutableListOf<String>()
        val requests = mutableListOf<List<Message>>()
        var turn = 0
        val model = object : ChatModel {
            override val name = "lfm2.5-8b-a1b-16k"
            override val capabilities = Capabilities(
                toolCalls = true,
                vision = false,
                contextTokens = HistoryPruner.MOBILE_MOE_16K_BUDGET,
                reasoning = false,
                maxOutputTokens = ContextLimits.MOBILE_MOE_16K_MAX_OUTPUT,
            )

            override suspend fun complete(system: String, messages: List<Message>, tools: List<ToolSpec>): ModelReply {
                systems += system
                requests += messages
                val idx = ++turn
                return if (idx <= 8) {
                    val tool = if (idx % 2 == 1) "phone_observe" else "phone_list_elements"
                    ModelReply(listOf(Part.ToolCall("call_$idx", tool, "{}")), StopReason.ToolUse, null)
                } else {
                    answerReply("Wi-Fi is connected.")
                }
            }
        }
        var fakeClock = 1_793_000_000_000L
        val loop = AgentLoop(
            model = model,
            tools = toolDispatcher(screen),
            basePrompt = SystemPrompt.identity(),
            maxSteps = 20,
            clock = { fakeClock.also { fakeClock += 60_000L } },
            zone = ZoneOffset.UTC,
        )
        val end = loop.run("Check settings", priorTurns = listOf(Turn("prev", "ok", "succeeded", groups = listOf("phone"))))
        assertTrue("$end", end is TaskState.Succeeded)
        assertEquals(9, systems.size)

        // With phone group preloaded, system prompt 0..N is 100% byte-identical across every turn despite advancing clock & step counts
        for (i in 1 until systems.size) {
            assertEquals("system prompt drifted at turn ${i + 1}", systems[0], systems[i])
        }
        // Volatile clock & step metadata stay isolated at the tail of each turn's messages
        val lastTurnRuntime = requests.last().runtimeStates().last()
        assertTrue(lastTurnRuntime, "Step: 9" in lastTurnRuntime && "Local time:" in lastTurnRuntime)
        // Active prompt stays bounded within the 16k mobile usable ceiling (14,336 tokens)
        val worstMessages = requests.maxOf { TokenEstimate.of(it) }
        assertTrue("worst messages estimate $worstMessages", worstMessages <= ContextLimits.MOBILE_MOE_16K_SAFE_ACTIVE_CEILING)
    }

    @Test
    fun batchRunnerSkipsDuplicateSettleAfterWaitOrWaitStableStep() = runTest {
        var settles = 0
        val port = object : ScreenPort by FakeScreen() {
            override suspend fun waitStable(timeoutMs: Long): Boolean { settles++; return true }
            override suspend fun back(): ActionResult = ActionResult.Ok(changed = true)
            override suspend fun snapshot(): ScreenSnapshot = ScreenSnapshot(
                "s1", "com.x", listOf(UiElement("@e1", "button", "OK", 100, 100, listOf(0, 0, 200, 100), null, true, false, false)), 1080, 2400,
            )
            override suspend fun peek(): ScreenSnapshot = snapshot()
        }
        val d = toolDispatcher(port)
        val r = BatchRunner(d, OperationGuards(), ActionExecutor(d, OperationGuards(), ConfirmationGate(), gate = {}, recorder = ActionRecorder(RunSink.NONE, { testScheduler.currentTime })))

        // Step 1: wait (non-screen-writing) -> Step 2: phone_back(wait_stable=true) -> Step 3: phone_back
        // Expect 0 pre-step settle before Step 2 (after wait), 1 waitStable inside Step 2's Until(stable=true),
        // and 0 duplicate pre-step settle before Step 3 (because Step 2 just confirmed wait_stable)!
        val out = r.run(
            listOf(
                BatchStep("wait", """{"seconds":0.2}"""),
                BatchStep("phone_back", "{}", Until(stable = true)),
                BatchStep("phone_back", "{}"),
            ),
            "batch_opt",
        ).content
        assertEquals("true", out.getValue("ok").jsonPrimitive.content)
        assertEquals("should invoke waitStable only once (from Until(stable=true)), skipping redundant pre-step settles", 1, settles)
    }
}
