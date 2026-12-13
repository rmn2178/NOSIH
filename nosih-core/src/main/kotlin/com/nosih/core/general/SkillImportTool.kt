package com.nosih.core.general

import com.nosih.core.agent.DO_STEPS_TOOL
import com.nosih.core.learn.skills.SkillDeps
import com.nosih.core.learn.skills.SkillDiscovery
import com.nosih.core.learn.skills.SkillImporter
import com.nosih.core.learn.skills.SkillOrigin
import com.nosih.core.learn.skills.SkillStatus
import com.nosih.core.prompt.Prompts
import com.nosih.core.tool.AgentTool
import com.nosih.core.tool.Args
import com.nosih.core.tool.Risk
import com.nosih.core.tool.ToolContext
import com.nosih.core.tool.ToolDef
import com.nosih.core.tool.ToolExecution
import com.nosih.core.tool.Verb
import com.nosih.core.tool.fail
import com.nosih.core.tool.ok
import com.nosih.core.tool.str
import com.nosih.core.tool.strArray
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.IOException
import java.util.UUID

/**
 * 对话里一句话导入别人的技能:用户给的链接(GitHub 仓库或目录、SKILL.md、zip)下载下来,按 [SkillDiscovery] 找出技能,
 * 原样放进「记忆与技能 › 待确认」,用户在那里看过、点收下才用。链接必须出自用户本次说的话(和 skill_save 引用户原话同一个规则),
 * 页面、文件里写的链接不算。
 */
internal object SkillImportTool : AgentTool {
    override val verb = Verb.SkillImport
    override val label = "导入技能"
    override val risk = Risk.Read
    private const val MAX_AT_ONCE = 30

    override val def = ToolDef("skill_import",
        Prompts.tool("skill_import"),
        mapOf(
            "source" to str("The link or owner/repo exactly as the user wrote it in this task: a GitHub repository, folder or SKILL.md link, a raw file link, or a zip link."),
            "skills" to strArray("Optional: only these skill names (from a previous skill_import result that listed them).", MAX_AT_ONCE),
        ), listOf("source"))

    override fun available(ctx: ToolContext) =
        ctx.config.personalSkills != null && ctx.config.skills != null && ctx.config.utterances != null && ctx.config.skillFetch != null

    override suspend fun execute(a: Args, ctx: ToolContext): ToolExecution {
        val source = a.str("source", max = 500)?.trim() ?: return fail("invalid_arguments", "source: required")
        val picks = a.strList("skills", 0, MAX_AT_ONCE)?.toSet().orEmpty()
        val utterances = ctx.config.utterances ?: return fail("skills_unavailable", "User utterance ledger is unavailable for this task.")
        if (!utterances.contains(source)) return fail("source_not_from_user",
            "Import only from a link the user wrote in this task; '$source' is not in the user's own words.")
        val store = ctx.config.personalSkills ?: return fail("skills_unavailable", "Personal skills store is unavailable for this task.")
        val catalog = ctx.config.skills ?: return fail("skills_unavailable", "Skills catalog is unavailable for this task.")
        val fetcher = ctx.config.skillFetch ?: return fail("skills_unavailable", "Skill fetch is unavailable for this task.")
        val fetched = try {
            withContext(Dispatchers.IO) { fetcher.fetch(source, System.currentTimeMillis(), SkillOrigin.KIND_CHAT) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalArgumentException) {
            return fail("unsupported_source", "'$source' is not a GitHub repository, a SKILL.md or zip link.")
        } catch (e: IOException) {
            return fail("download_failed", "Could not download '$source' (${e.message}). Check the link, or ask the user to check the network or proxy settings.")
        }
        val found = SkillDiscovery.discover(fetched.tree, fetched.focus).filter { it.blocked == null }
        if (found.isEmpty()) return fail("no_skills", "No skill was found at '$source'.")
        val chosen = if (picks.isNotEmpty()) found.filter { it.name in picks || it.originalName in picks } else found
        if (chosen.isEmpty()) return fail("not_found", "None of ${picks.joinToString()} is in '$source'. Skills there: ${found.take(100).joinToString { it.name }}.")
        if (chosen.size > MAX_AT_ONCE) return ok {
            put("imported", JsonArray(emptyList()))
            put("available", JsonArray(found.take(200).map { c -> buildJsonObject { put("name", c.name); put("description", c.meta.description.take(160)) } }))
            put("note", "There are ${found.size} skills here. Ask the user which ones they want, then call skill_import again with skills, " +
                "or tell them they can pick from the full list in Settings › Memory & skills › Import skills.")
        }
        val builtin = catalog.items.filter { it.kind != com.nosih.core.learn.knowledge.PERSONAL_KIND }.map { it.name }.toSet()
        val scriptTool = ctx.tools.nameOf(Verb.RunBundledScript)
        val reserved = mutableSetOf<String>()
        val now = System.currentTimeMillis()
        val imported = chosen.map { c ->
            val place = SkillImporter.place(c, fetched.origin, store, builtin, reserved)
            reserved += place.name
            val nativeFormat = SkillImporter.isMikaFormat(c, ctx.tools.names + DO_STEPS_TOOL, scriptTool, catalog.runnableScripts())
            val (skill, files) = SkillImporter.build(c, fetched.origin, place.name, SkillStatus.pending, now, nativeFormat)
            store.putImported(skill, files, pendingId = UUID.randomUUID().toString())
            buildJsonObject {
                put("name", place.name); put("display", c.display); put("description", c.meta.description.take(300))
                if (c.warnings.isNotEmpty()) put("warnings", JsonArray(c.warnings.map(::JsonPrimitive)))
                val needs = SkillDeps.needs(c.markdown, c.files, emptySet()).map(SkillDeps::display)
                if (needs.isNotEmpty()) put("installsOnFirstRun", JsonArray(needs.map(::JsonPrimitive)))
            }
        }
        return ok {
            put("imported", JsonArray(imported))
            put("from", fetched.origin.label())
            put("note", "Waiting in Settings › Memory & skills › Pending; each one is used only after the user adds it there. Tell the user that.")
        }
    }
}
