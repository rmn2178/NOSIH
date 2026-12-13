/**
 * Deterministic history pruner and stale UI-tree compactor for prefix-cached agent turns and 16k mobile MoE windows.
 *
 * Compacts obsolete accessibility trees, inline screen dumps, large tool payloads, and older screenshots
 * behind a sliding retention cut while preserving tool-call/result ID pairing, outcome metadata, and
 * idempotent `elementCount` summaries for zero-drift multi-pass compaction.
 */
package com.nosih.core.agent

import com.nosih.core.model.TokenEstimate
import com.nosih.core.model.Author
import com.nosih.core.model.Message
import com.nosih.core.model.Part
import com.nosih.core.model.Role
import com.nosih.core.screen.observation.ObsForm
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import com.nosih.core.tool.ToolIndex
import com.nosih.core.tool.Verb

/**
 * 压缩时裁掉过时的内容:旧的界面早已不是现状,旧的大结果可以按位置重读,留着只会撑大上下文。
 * 只在 [ContextCompressor] 压缩的那一次调用(平常发过的消息原样再发);只返回副本,调用方保存的完整历史不变;
 * 调用与结果的 id 配对、其他消息都原样保留。
 *
 * 按一条裁剪线([Cut]):线之后的往返原样,线之前的按结果里读到的观察是什么样的东西([ObsForm],见 [BY_FORM])缩短:
 * 界面状态(读界面、动作带回的界面、回看的元素文字)一律换成 [OMITTED];页面内容、命令输出、文件、回复只在结果很大
 * (超过 [BIG_RESULT_TOKENS] 个 token)时把长字段换成 [OMITTED_READ];用户说的(记忆)和参考资料不裁。没有观察的结果按动作认。
 * 缩短后的结果留着结局(ok、错误与原因)。线之前最近的一次全量界面不裁:之后的动作、差异要靠它才看得懂。
 * 线之前的图换成占位(界面画面是可回看的 [olderImage],读到的图片文件是 [OMITTED_IMAGE]);用户的话连同照片不裁。
 *
 * 服务商有明确的图片上限时([limitImages]),超出才从最早的助手图片开始换占位。
 */
object HistoryPruner {
    const val OMITTED = "(screen read earlier, omitted; read it again if needed)"
    const val OMITTED_IMAGE = "(old image omitted)"

    /** 更早的界面画面的占位。 */
    fun olderImage(imageId: Int) = "(earlier screen image omitted; to see it again use view_past_screens with ids [$imageId])"
    const val OMITTED_READ = "(content read earlier, omitted; read it again with nextOffset, path and so on if needed)"
    /**
     * 超过这么多 token 的工具结果算「大结果」。工具结果多是英文和 JSON(约 4 个字符一个 token),
     * 取原来 4000 字符那条线对应的 token 数,英文结果的裁法不变;中文结果按真实占用算,比原来更早算大。
     */
    const val BIG_RESULT_TOKENS = 1_000

    /**
     * LFM2.5-8B-A1B on-device MoE 16k context window sweet-spot preset.
     * Tighter big-result threshold, recent-round window, and image cap keep KV-cache
     * memory and prefill latency bounded within a 16k-token mobile budget.
     */
    const val MOBILE_MOE_16K_BUDGET = 16_384
    const val MOBILE_MOE_16K_BIG_RESULT_TOKENS = 400
    const val MOBILE_MOE_16K_KEEP_RECENT = 4
    const val MOBILE_MOE_16K_MAX_IMAGES = 2
    const val MOBILE_MOE_16K_LONG_TEXT = 160

    /** 线之前各种观察怎么缩短。 */
    private enum class Shrink { Interface, IfBig, Never }

    /** 按观察的形态定缩短方式:界面状态一律缩短,页面、命令输出、文件、回复、事实只在大时缩短,用户说的不缩。 */
    private val BY_FORM = mapOf(
        ObsForm.Interface to Shrink.Interface,
        ObsForm.Page to Shrink.IfBig, ObsForm.Command to Shrink.IfBig, ObsForm.File to Shrink.IfBig,
        ObsForm.Reply to Shrink.IfBig, ObsForm.Fact to Shrink.IfBig, ObsForm.Image to Shrink.IfBig,
        ObsForm.UserSaid to Shrink.Never,
    )

    /** 模型照着做的参考资料:不按大小裁。 */
    private val REFERENCE_VERBS = setOf(Verb.KnowledgeSearch, Verb.KnowledgeRead, Verb.SkillSearch, Verb.SkillRead, Verb.MemorySearch)
    /** 没带观察的结果:读界面的动作照样按界面状态缩短。 */
    private val INTERFACE_VERBS = setOf(Verb.Observe, Verb.ListElements, Verb.Diagnose)
    private const val LONG_TEXT = 300
    /** 全量的界面读取(回看结果里的元素文字同样会过时;回看本身不算一次读取)。 */
    private val FULL_VERBS = setOf(Verb.Observe, Verb.ListElements)
    private const val SCREEN = "screen"
    /** 缩短时一定留着的结局字段。 */
    private val OUTCOME = setOf("ok", "error", "message", "recoverable", "exitCode")
    /** 界面观察中需要折叠的大结构键(元素表、无障碍树、节点层级等)。 */
    private val INTERFACE_DROP_KEYS = setOf("elements", ScreenElementTable.KEY, "tree", "nodes", "accessibilityTree", "hierarchy", "xml")
    /** 折叠旧结果成单行摘要时保留的定位/结局元数据字段(含 elementCount 以保证重复压缩幂等)。 */
    private val KEEP_METADATA_KEYS = OUTCOME + setOf("url", "path", "nextOffset", "currentApp", "app", "snapshotId", "screenshotId", "changed", "elementCount")

    /** 裁剪线:最近 [window] 次工具往返原样,之前的缩短。 */
    data class Cut(val window: Int) {
        init { require(window >= 1) { "need window >= 1" } }

        /** 共 [rounds] 次往返时线之前有几次。 */
        fun before(rounds: Int): Int = (rounds - window).coerceAtLeast(0)
    }

    /** 压缩后仍超:只留最近一次往返原样。 */
    val LAST = Cut(1)

    /** LFM2.5-8B-A1B 16k 移动 MoE 窗口的裁剪线:只保留最近 [MOBILE_MOE_16K_KEEP_RECENT] 次工具往返原样。 */
    val MOBILE_MOE_16K_CUT = Cut(MOBILE_MOE_16K_KEEP_RECENT)

    /** [tools]:按调用的工具名查它做的动作。 */
    fun prune(input: List<Message>, tools: ToolIndex, cut: Cut): List<Message> =
        prune(input, tools, cut, BIG_RESULT_TOKENS)

    /** [bigResultTokens]:判定为大结果的 token 阈值(移动 16k MoE 窗口可用 [MOBILE_MOE_16K_BIG_RESULT_TOKENS])。 */
    fun prune(input: List<Message>, tools: ToolIndex, cut: Cut, bigResultTokens: Int): List<Message> {
        require(bigResultTokens > 0) { "need bigResultTokens > 0" }
        val starts = input.indices.filter { i -> input[i].role == Role.Assistant && input[i].parts.any { it is Part.ToolCall } }
        val k = cut.before(starts.size)
        if (k == 0) return input
        val line = starts[k]
        val names = callVerbs(input, tools)
        val screens = screenResults(input)
        // 线之前最近的全量界面
        val anchor = (0 until line).lastOrNull { i ->
            input[i].parts.any { it is Part.ToolResult && (names[it.callId] in FULL_VERBS || screens[it.callId] == true) }
        }
        // 用户的话(连同照片)不裁
        return input.mapIndexed { i, m ->
            if (i >= line || i == anchor || m.author == Author.User) m else shrinkMessage(m, names, screens, bigResultTokens)
        }
    }

    /**
     * Deterministically compacts all older screen/accessibility-tree observations into compact 1-line JSON
     * summaries while preserving the latest full screen observation (and any subsequent diff screens) verbatim.
     * User messages and tool call/result pairing are never altered.
     */
    fun compactStaleScreens(input: List<Message>, tools: ToolIndex): List<Message> {
        if (input.isEmpty()) return input
        val names = callVerbs(input, tools)
        val screens = screenResults(input)
        val latestFull = input.indexOfLast { m ->
            m.parts.any { p -> p is Part.ToolResult && isFullScreenResult(p, names, screens) }
        }
        val preserveFrom = if (latestFull >= 0) latestFull else input.indexOfLast { m ->
            m.parts.any { p -> p is Part.ToolResult && isScreenResult(p, names, screens) }
        }
        if (preserveFrom <= 0) return input
        var changed = false
        val out = input.mapIndexed { i, m ->
            if (i >= preserveFrom || m.author == Author.User) m else {
                val parts = m.parts.map { p ->
                    if (p !is Part.ToolResult) p else compactStaleResult(p, names[p.callId], screens)
                }
                if (parts == m.parts) m else {
                    changed = true
                    m.copy(parts = parts)
                }
            }
        }
        return if (changed) out else input
    }

    /**
     * Convenience preset for LFM2.5-8B-A1B 16k mobile MoE context windows:
     * applies [MOBILE_MOE_16K_CUT] with [MOBILE_MOE_16K_BIG_RESULT_TOKENS], deterministically compacts
     * stale accessibility trees while keeping the latest screen observation verbatim, and caps assistant screenshots to [maxImages].
     */
    fun pruneForMobileMoe16k(
        input: List<Message>,
        tools: ToolIndex,
        maxImages: Int = MOBILE_MOE_16K_MAX_IMAGES,
    ): List<Message> {
        // Compact stale screens BEFORE general pruning so elementCount and inline screen metadata
        // are extracted before shrinkInterface/shrinkScreen replace elements/screen with OMITTED.
        val compacted = compactStaleScreens(input, tools)
        val pruned = prune(compacted, tools, MOBILE_MOE_16K_CUT, MOBILE_MOE_16K_BIG_RESULT_TOKENS)
        return limitImages(pruned, maxImages)
    }

    /**
     * 压到最重仍放不下时的兜底:从最新的开始,把超过 [BIG_RESULT_TOKENS] 个 token 的工具结果(不论哪种)的长字段换成 [OMITTED_READ],
     * 结局字段留着,直到 [fits]。用户的话不动。
     */
    fun shrinkOversized(messages: List<Message>, fits: (List<Message>) -> Boolean): List<Message> =
        shrinkOversized(messages, BIG_RESULT_TOKENS, fits)

    /** [bigResultTokens]:允许针对小窗口(如 16k 移动 MoE)使用更紧的大结果阈值。 */
    fun shrinkOversized(messages: List<Message>, bigResultTokens: Int, fits: (List<Message>) -> Boolean): List<Message> {
        require(bigResultTokens > 0) { "need bigResultTokens > 0" }
        if (fits(messages)) return messages
        val out = messages.toMutableList()
        for (i in out.indices.reversed()) {
            val m = out[i]
            if (m.author == Author.User) continue
            var changed = false
            val parts = m.parts.map { p ->
                if (p is Part.ToolResult && TokenEstimate.of(p.content) > bigResultTokens) {
                    changed = true
                    p.copy(content = shrinkRead(p.content, bigResultTokens))
                } else {
                    p
                }
            }
            if (!changed) continue
            out[i] = m.copy(parts = parts)
            if (fits(out)) break
        }
        return out
    }

    /** [maxImages]:服务商确知的一次请求图片上限;超出时从最早的助手画面开始换占位,用户原话与附件保持原样。 */
    fun limitImages(messages: List<Message>, maxImages: Int): List<Message> {
        require(maxImages >= 0)
        var excess = messages.sumOf { m -> m.parts.count { it is Part.Image } } - maxImages
        if (excess <= 0) return messages
        return messages.map { m ->
            if (m.author == Author.User || excess <= 0) m else {
                val parts = m.parts.map { p ->
                    if (p is Part.Image && excess > 0) {
                        excess--
                        Part.Text(p.screenshotId?.let(::olderImage) ?: OMITTED_IMAGE)
                    } else p
                }
                if (parts == m.parts) m else m.copy(parts = parts)
            }
        }
    }

    private fun isFullScreenResult(p: Part.ToolResult, names: Map<String, Verb?>, screens: Map<String, Boolean>): Boolean =
        screens[p.callId] == true || names[p.callId] in FULL_VERBS

    private fun isScreenResult(p: Part.ToolResult, names: Map<String, Verb?>, screens: Map<String, Boolean>): Boolean =
        p.callId in screens || names[p.callId] in INTERFACE_VERBS || p.reads.any { BY_FORM[it.form] == Shrink.Interface }

    private fun compactStaleResult(p: Part.ToolResult, verb: Verb?, screens: Map<String, Boolean>): Part.ToolResult {
        val ways = p.reads.mapNotNull { BY_FORM[it.form] }.toSet()
        if (Shrink.Never in ways || verb in REFERENCE_VERBS) return p
        val content = when {
            p.callId in screens -> compactScreenSummary(p.content)
            Shrink.Interface in ways || verb in INTERFACE_VERBS -> compactInterfaceSummary(p.content)
            verb == Verb.ViewPastScreens -> shrinkRecall(p.content)
            else -> p.content
        }
        return if (content == p.content) p else p.copy(content = content)
    }

    private fun shrinkMessage(m: Message, names: Map<String, Verb?>, screens: Map<String, Boolean>, bigResultTokens: Int): Message {
        val parts = m.parts.map { p ->
            when (p) {
                is Part.Image -> Part.Text(p.screenshotId?.let(::olderImage) ?: OMITTED_IMAGE)
                is Part.ToolResult -> shrinkResult(p, names[p.callId], screens, bigResultTokens)
                else -> p
            }
        }
        return if (parts == m.parts) m else m.copy(parts = parts)
    }

    private fun shrinkResult(p: Part.ToolResult, verb: Verb?, screens: Map<String, Boolean>, bigResultTokens: Int): Part.ToolResult {
        val ways = p.reads.mapNotNull { BY_FORM[it.form] }.toSet()
        val content = when {
            Shrink.Never in ways || verb in REFERENCE_VERBS -> p.content
            p.callId in screens -> shrinkScreen(p.content)
            Shrink.Interface in ways || verb in INTERFACE_VERBS -> shrinkInterface(p.content)
            verb == Verb.ViewPastScreens -> shrinkRecall(p.content)
            TokenEstimate.of(p.content) > bigResultTokens -> shrinkRead(p.content, bigResultTokens)
            else -> p.content
        }
        return if (content == p.content) p else p.copy(content = content)
    }

    /** 长字段(长字符串、大数组/对象)换成 [OMITTED_READ],结局字段留着;不是 JSON 的整段换掉。 */
    private fun shrinkRead(content: String, bigResultTokens: Int = BIG_RESULT_TOKENS): String {
        val obj = parse(content) ?: return OMITTED_READ
        val limit = if (bigResultTokens <= MOBILE_MOE_16K_BIG_RESULT_TOKENS) MOBILE_MOE_16K_LONG_TEXT else LONG_TEXT
        val trimmed = JsonObject(obj.mapValues { (k, v) ->
            if (isLongValue(v, limit) && k !in OUTCOME) JsonPrimitive(OMITTED_READ) else v
        }).toString()
        if (TokenEstimate.of(trimmed) <= bigResultTokens) return trimmed
        // 仍有大量中等字段撑爆预算时,折叠为保留定位/结局元数据的单行紧凑摘要
        val compact = LinkedHashMap<String, JsonElement>()
        for ((k, v) in obj) {
            if (k in KEEP_METADATA_KEYS) compact[k] = clipIfLongOutcome(k, v, limit)
        }
        compact["summary"] = JsonPrimitive(OMITTED_READ)
        return JsonObject(compact).toString()
    }

    private fun isLongValue(v: JsonElement, limit: Int): Boolean =
        if (v is JsonPrimitive) v.isString && v.content.length > limit else v.toString().length > limit

    private fun clipIfLongOutcome(k: String, v: JsonElement, limit: Int): JsonElement {
        if (k == "message" && v is JsonPrimitive && v.isString && v.content.length > limit) {
            return JsonPrimitive(v.content.replace('\n', ' ').take(limit).trimEnd() + "…")
        }
        return v
    }

    private fun countElements(obj: JsonObject): Int? {
        (obj["elements"] as? JsonArray)?.let { return it.size }
        val tables = obj[ScreenElementTable.KEY] as? JsonArray ?: return null
        return tables.sumOf { t -> ((t as? JsonObject)?.get("rows") as? JsonArray)?.size ?: 0 }
    }

    /** 旧的全量界面观察压缩为确定性的单行 JSON 摘要(保留结局、App、快照编号与元素数)。 */
    private fun compactInterfaceSummary(content: String): String {
        val obj = parse(content) ?: return OMITTED
        val count = countElements(obj)
        val compact = LinkedHashMap<String, JsonElement>()
        for ((k, v) in obj) {
            if (k in INTERFACE_DROP_KEYS) continue
            if (k in KEEP_METADATA_KEYS) compact[k] = clipIfLongOutcome(k, v, MOBILE_MOE_16K_LONG_TEXT)
        }
        if (count != null) compact["elementCount"] = JsonPrimitive(count)
        compact["elements"] = JsonPrimitive(OMITTED)
        return JsonObject(compact).toString()
    }

    /** 旧的动作内联 screen 结果压缩为确定性的单行 JSON 摘要(保留结局、快照编号与元素数)。 */
    private fun compactScreenSummary(content: String): String {
        val obj = parse(content) ?: return content
        val screenObj = obj[SCREEN] as? JsonObject
        val count = screenObj?.let(::countElements)
        val compact = LinkedHashMap<String, JsonElement>()
        for ((k, v) in obj) {
            if (k == SCREEN) continue
            if (k in KEEP_METADATA_KEYS || !isLongValue(v, MOBILE_MOE_16K_LONG_TEXT)) {
                compact[k] = clipIfLongOutcome(k, v, MOBILE_MOE_16K_LONG_TEXT)
            }
        }
        screenObj?.get("snapshotId")?.takeIf { "snapshotId" !in compact }?.let { compact["snapshotId"] = it }
        screenObj?.get("screenshotId")?.takeIf { "screenshotId" !in compact }?.let { compact["screenshotId"] = it }
        screenObj?.get("currentApp")?.takeIf { "currentApp" !in compact }?.let { compact["currentApp"] = it }
        if (count != null) compact["elementCount"] = JsonPrimitive(count)
        compact[SCREEN] = JsonPrimitive(OMITTED)
        return JsonObject(compact).toString()
    }

    private fun callVerbs(messages: List<Message>, tools: ToolIndex): Map<String, Verb?> {
        val verbs = HashMap<String, Verb?>()
        messages.forEach { m -> m.parts.filterIsInstance<Part.ToolCall>().forEach { verbs[it.id] = tools.verb(it.name) } }
        return verbs
    }

    /** 带 screen 对象的工具结果:callId → screen 是不是全量。 */
    private fun screenResults(messages: List<Message>): Map<String, Boolean> {
        val out = HashMap<String, Boolean>()
        messages.forEach { m ->
            m.parts.filterIsInstance<Part.ToolResult>().filter { "\"$SCREEN\"" in it.content }.forEach { r ->
                (parse(r.content)?.get(SCREEN) as? JsonObject)?.let { out[r.callId] = it["full"] == JsonPrimitive(true) }
            }
        }
        return out
    }

    private fun shrinkRecall(content: String): String {
        val obj = parse(content) ?: return content
        val shots = obj["screenshots"] as? JsonArray ?: return content
        val small = JsonArray(shots.map { e ->
            val o = e as? JsonObject
            if (o == null || "elementsText" !in o) e else JsonObject(o + ("elementsText" to JsonPrimitive(OMITTED)))
        })
        return JsonObject(obj + ("screenshots" to small)).toString()
    }

    private fun shrinkScreen(content: String): String {
        val obj = parse(content) ?: return content
        return JsonObject(obj + (SCREEN to JsonPrimitive(OMITTED))).toString()
    }

    private fun parse(content: String): JsonObject? = try {
        Json.parseToJsonElement(content) as? JsonObject
    } catch (e: SerializationException) {
        null
    }

    /** 界面状态:元素表、窗口树和长字段换成 [OMITTED],结局字段留着。 */
    private fun shrinkInterface(content: String): String {
        val obj = parse(content) ?: return content
        val small = obj.mapValues { (k, v) ->
            if (k in INTERFACE_DROP_KEYS || (isLongValue(v, LONG_TEXT) && k !in OUTCOME)) JsonPrimitive(OMITTED) else v
        }
        return JsonObject(small).toString()
    }
}
