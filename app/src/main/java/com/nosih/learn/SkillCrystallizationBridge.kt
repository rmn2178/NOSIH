/**
 * Bridge persisting crystallized personal skills and tool-execution traces into NOSIH's file-backed PersonalSkills library.
 */
package com.nosih.learn

import android.content.Context
import com.nosih.core.learn.knowledge.FrontMatter
import com.nosih.core.learn.replay.Route
import com.nosih.core.learn.skills.PersonalSkill
import com.nosih.core.learn.skills.PersonalSkills
import com.nosih.core.learn.skills.SkillOrigin
import com.nosih.core.learn.skills.SkillRedactor
import com.nosih.core.learn.skills.SkillRevision
import com.nosih.core.learn.skills.SkillStatus
import com.nosih.core.workspace.AtomicFiles
import com.nosih.evolution.NightDatasetBuilder
import com.nosih.evolution.NightTrainingSample
import com.nosih.kg.KgNodeType
import com.nosih.kg.SqliteKnowledgeGraphStore
import com.nosih.privacy.EncryptedStorageCodec
import com.nosih.privacy.PrivacyGuardian
import com.nosih.skills.AppSkill
import com.nosih.skills.AppSkillRegistry
import com.nosih.skills.AppSkillSafety
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
private data class StoredSkillMeta(
    val name: String,
    val status: String = SkillStatus.active.name,
    val learnedFrom: String? = null,
    val replacesDraftOf: String? = null,
    val createdAt: Long = 0L,
    val outcomes: List<String> = emptyList(),
    val baseHash: String? = null,
    val source: String? = null,
    val origin: SkillOrigin? = null,
)

@Serializable
private data class StoredRevisionEntry(
    val id: String,
    val operation: String,
    val atMs: Long,
    val markdown: String,
)

/**
 * File-backed [PersonalSkills] store under `filesDir/nosih/learn/skills/`.
 * Implements NOSIH's personal skill persistence with `SKILL.md` directories, pending drafts,
 * revision snapshots, companion files, and secret-redaction checks.
 */
class NosihPersonalSkillStore(
    val rootDir: File,
    private val storageCodec: EncryptedStorageCodec? = null,
    private val encryptMeta: Boolean = false,
) : PersonalSkills {

    private val lock = Any()
    private val revisionSeq = AtomicLong(0L)
    private val activeDir: File get() = File(rootDir, "active")
    private val pendingDir: File get() = File(rootDir, "pending")
    private val revisionsDir: File get() = File(rootDir, "revisions")
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    override fun list(): List<PersonalSkill> = synchronized(lock) {
        if (!activeDir.isDirectory) return emptyList()
        activeDir.listFiles { f -> f.isDirectory }
            ?.mapNotNull { readSkillFromDir(it) }
            ?.sortedByDescending { it.createdAt }
            ?: emptyList()
    }

    override fun get(name: String): PersonalSkill? = synchronized(lock) {
        val safe = sanitizeSkillName(name) ?: return null
        val dir = File(activeDir, safe)
        if (!dir.isDirectory) return null
        readSkillFromDir(dir)
    }

    override fun put(s: PersonalSkill) {
        synchronized(lock) {
            val safe = sanitizeSkillName(s.name) ?: return
            if (LearnPrivacySanitizer.containsSecret(s.markdown)) return
            val existing = get(safe)
            if (existing != null && existing.markdown != s.markdown) {
                recordRevision(safe, "update", existing.markdown)
            }
            val targetDir = File(activeDir, safe).apply { mkdirs() }
            writeSkillToDir(targetDir, s.copy(name = safe))
        }
    }

    override fun remove(name: String) {
        synchronized(lock) {
            val safe = sanitizeSkillName(name) ?: return
            val existing = get(safe)
            if (existing != null) {
                recordRevision(safe, "remove", existing.markdown)
            }
            File(activeDir, safe).deleteRecursively()
        }
    }

    override fun update(name: String, transform: (PersonalSkill) -> PersonalSkill?): PersonalSkill? =
        synchronized(lock) {
            val current = get(name) ?: return null
            val updated = transform(current) ?: return null
            put(updated)
            get(updated.name)
        }

    override fun pending(): List<PersonalSkill> = synchronized(lock) {
        drafts().values.sortedByDescending { it.createdAt }
    }

    override fun drafts(): Map<String, PersonalSkill> = synchronized(lock) {
        if (!pendingDir.isDirectory) return emptyMap()
        val out = LinkedHashMap<String, PersonalSkill>()
        pendingDir.listFiles { f -> f.isDirectory }
            ?.sortedByDescending { it.lastModified() }
            ?.forEach { dir ->
                val skill = readSkillFromDir(dir) ?: return@forEach
                out[dir.name] = skill
            }
        out
    }

    override fun putPending(id: String, s: PersonalSkill) {
        synchronized(lock) {
            if (LearnPrivacySanitizer.containsSecret(s.markdown)) return
            val safeId = sanitizeId(id)
            val dir = File(pendingDir, safeId).apply { mkdirs() }
            writeSkillToDir(dir, s.copy(status = SkillStatus.pending))
        }
    }

    override fun approve(id: String, editedMarkdown: String?): PersonalSkill? = synchronized(lock) {
        val safeId = sanitizeId(id)
        val draftDir = File(pendingDir, safeId)
        val draft = readSkillFromDir(draftDir) ?: return null
        val finalMd = editedMarkdown?.takeIf { it.isNotBlank() } ?: draft.markdown
        if (LearnPrivacySanitizer.containsSecret(finalMd)) return null

        val safeName = sanitizeSkillName(draft.name) ?: return null
        val approved = draft.copy(
            name = safeName,
            markdown = finalMd,
            status = SkillStatus.active,
            baseHash = PersonalSkills.version(finalMd),
        )
        put(approved)
        copyCompanionFiles(draftDir, File(activeDir, safeName))
        draftDir.deleteRecursively()
        approved
    }

    override fun reject(id: String) {
        synchronized(lock) {
            val safeId = sanitizeId(id)
            File(pendingDir, safeId).deleteRecursively()
        }
    }

    override fun revisions(name: String): List<SkillRevision> = synchronized(lock) {
        val safe = sanitizeSkillName(name) ?: return emptyList()
        val dir = File(revisionsDir, safe)
        if (!dir.isDirectory) return emptyList()
        dir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?.mapNotNull { file ->
                runCatching {
                    val rev = json.decodeFromString(StoredRevisionEntry.serializer(), file.readText(Charsets.UTF_8))
                    SkillRevision(id = rev.id, operation = rev.operation, atMs = rev.atMs)
                }.getOrNull()
            }
            ?.sortedByDescending { it.atMs }
            ?: emptyList()
    }

    override fun restore(revision: String): Boolean = synchronized(lock) {
        if (!revisionsDir.isDirectory) return false
        val canonicalRevisions = revisionsDir.canonicalFile
        val expectedName = "${sanitizeId(revision)}.json"
        val targetFile = revisionsDir.walkTopDown()
            .firstOrNull {
                it.isFile &&
                    it.name == expectedName &&
                    it.canonicalFile.path.startsWith(canonicalRevisions.path + File.separator)
            }
            ?: return false
        val skillName = targetFile.parentFile?.name?.let { sanitizeSkillName(it) } ?: return false
        val entry = runCatching {
            json.decodeFromString(StoredRevisionEntry.serializer(), targetFile.readText(Charsets.UTF_8))
        }.getOrNull() ?: return false
        val current = get(skillName)
        val restored = (current ?: PersonalSkill(
            name = skillName,
            markdown = entry.markdown,
            status = SkillStatus.active,
            learnedFrom = null,
            replacesDraftOf = null,
            createdAt = entry.atMs,
            outcomes = emptyList(),
        )).copy(markdown = entry.markdown, status = SkillStatus.active)
        put(restored)
        true
    }

    override fun files(name: String): List<String> = synchronized(lock) {
        val safe = sanitizeSkillName(name) ?: return emptyList()
        val dir = File(activeDir, safe)
        if (!dir.isDirectory) return emptyList()
        dir.walkTopDown()
            .filter { it.isFile && it.name != SKILL_FILE && it.name != META_FILE }
            .map { it.relativeTo(dir).path.replace('\\', '/') }
            .sorted()
            .toList()
    }

    override fun readFile(name: String, rel: String): ByteArray? = synchronized(lock) {
        val safe = sanitizeSkillName(name) ?: return null
        val dir = File(activeDir, safe).canonicalFile
        val target = File(dir, rel).canonicalFile
        if (!target.path.startsWith(dir.path + File.separator) || !target.isFile) return null
        target.readBytes()
    }

    override fun draftFiles(id: String): Map<String, ByteArray> = synchronized(lock) {
        val dir = File(pendingDir, sanitizeId(id))
        if (!dir.isDirectory) return emptyMap()
        val out = LinkedHashMap<String, ByteArray>()
        dir.walkTopDown()
            .filter { it.isFile && it.name != SKILL_FILE && it.name != META_FILE }
            .forEach { f ->
                out[f.relativeTo(dir).path.replace('\\', '/')] = f.readBytes()
            }
        out
    }

    override fun putImported(s: PersonalSkill, files: Map<String, ByteArray>, pendingId: String?) {
        synchronized(lock) {
        val targetDir = if (pendingId != null) {
            putPending(pendingId, s)
            File(pendingDir, sanitizeId(pendingId))
        } else {
            put(s)
            val safe = sanitizeSkillName(s.name) ?: return
            File(activeDir, safe)
        }
        val canonicalBase = targetDir.canonicalFile
        for ((rel, bytes) in files) {
            if (rel == SKILL_FILE || rel == META_FILE) continue
            val out = File(canonicalBase, rel).canonicalFile
            if (!out.path.startsWith(canonicalBase.path + File.separator)) continue
            out.parentFile?.mkdirs()
            AtomicFiles.write(
                target = out,
                bytes = bytes,
                durable = false,
                move = AtomicFiles.Move.AtomicThenRename,
                fallback = AtomicFiles.Fallback.WriteDirect,
            )
        }
        }
    }

    private fun readSkillFromDir(dir: File): PersonalSkill? {
        val mdFile = File(dir, SKILL_FILE)
        if (!mdFile.isFile) return null
        val md = runCatching { mdFile.readText(Charsets.UTF_8) }.getOrNull() ?: return null
        val metaFile = File(dir, META_FILE)
        val meta = if (metaFile.isFile) {
            runCatching {
                val raw = metaFile.readText(Charsets.UTF_8)
                val decoded = if (storageCodec != null && storageCodec.isEncrypted(raw)) {
                    storageCodec.decryptField(raw).takeIf { it.isNotBlank() } ?: return@runCatching null
                } else {
                    raw
                }
                json.decodeFromString(StoredSkillMeta.serializer(), decoded)
            }.getOrNull()
        } else {
            null
        }
        val frontMatter = FrontMatter.parse(md).first
        val name = meta?.name ?: frontMatter["name"]?.toString() ?: dir.name
        val status = meta?.status?.let { runCatching { SkillStatus.valueOf(it) }.getOrNull() } ?: SkillStatus.active
        return PersonalSkill(
            name = name,
            markdown = md,
            status = status,
            learnedFrom = meta?.learnedFrom ?: frontMatter["learned_from"]?.toString(),
            replacesDraftOf = meta?.replacesDraftOf,
            createdAt = meta?.createdAt ?: mdFile.lastModified(),
            outcomes = meta?.outcomes ?: emptyList(),
            baseHash = meta?.baseHash ?: PersonalSkills.version(md),
            source = meta?.source ?: frontMatter["source"]?.toString(),
            origin = meta?.origin,
        )
    }

    private fun writeSkillToDir(dir: File, skill: PersonalSkill) {
        dir.mkdirs()
        AtomicFiles.write(
            target = File(dir, SKILL_FILE),
            bytes = skill.markdown.toByteArray(Charsets.UTF_8),
            durable = true,
            move = AtomicFiles.Move.AtomicThenRename,
            fallback = AtomicFiles.Fallback.WriteDirect,
        )
        val meta = StoredSkillMeta(
            name = skill.name,
            status = skill.status.name,
            learnedFrom = skill.learnedFrom,
            replacesDraftOf = skill.replacesDraftOf,
            createdAt = skill.createdAt,
            outcomes = skill.outcomes,
            baseHash = skill.baseHash ?: PersonalSkills.version(skill.markdown),
            source = skill.source,
            origin = skill.origin,
        )
        val metaJson = json.encodeToString(meta)
        val codec = storageCodec
        val payload = if (encryptMeta && codec != null) {
            runCatching { codec.encryptField(metaJson) }.getOrNull() ?: return
        } else {
            metaJson
        }
        AtomicFiles.write(
            target = File(dir, META_FILE),
            bytes = payload.toByteArray(Charsets.UTF_8),
            durable = true,
            move = AtomicFiles.Move.AtomicThenRename,
            fallback = AtomicFiles.Fallback.WriteDirect,
        )
    }

    private fun recordRevision(name: String, operation: String, markdown: String) {
        val now = System.currentTimeMillis()
        val revId = "${name}_${now}_${revisionSeq.incrementAndGet()}"
        val dir = File(revisionsDir, name).apply { mkdirs() }
        val entry = StoredRevisionEntry(id = revId, operation = operation, atMs = now, markdown = markdown)
        AtomicFiles.write(
            target = File(dir, "$revId.json"),
            bytes = json.encodeToString(entry).toByteArray(Charsets.UTF_8),
            durable = false,
            move = AtomicFiles.Move.AtomicThenRename,
            fallback = AtomicFiles.Fallback.WriteDirect,
        )
    }

    private fun copyCompanionFiles(fromDir: File, toDir: File) {
        if (!fromDir.isDirectory) return
        val canonicalDstRoot = toDir.canonicalFile
        fromDir.walkTopDown()
            .filter { it.isFile && it.name != SKILL_FILE && it.name != META_FILE }
            .forEach { src ->
                val rel = src.relativeTo(fromDir).path
                val dst = File(canonicalDstRoot, rel).canonicalFile
                if (!dst.path.startsWith(canonicalDstRoot.path + File.separator)) return@forEach
                dst.parentFile?.mkdirs()
                src.copyTo(dst, overwrite = true)
            }
    }

    private fun sanitizeSkillName(raw: String): String? {
        val cleaned = raw.trim().lowercase(Locale.US)
            .replace(NON_SKILL_CHARS_REGEX, "-")
            .trim('-')
            .take(64)
        return cleaned.takeIf { PersonalSkills.NAME.matches(it) }
    }

    private fun sanitizeId(raw: String): String =
        LearnPrivacySanitizer.sanitizeFilenameSegment(raw, fallback = "draft", maxLen = 80)

    companion object {
        private const val SKILL_FILE = "SKILL.md"
        private const val META_FILE = "meta.json"
        private val NON_SKILL_CHARS_REGEX = Regex("""[^a-z0-9-]+""")
    }
}

/**
 * Single executed tool call recorded during a completed NOSIH agent run.
 */
data class TracedToolStep(
    val toolName: String,
    val argsSummary: String,
    val outcomeSummary: String,
    val packageName: String? = null,
)

/**
 * Completed agent task execution trace handed to [SkillCrystallizationBridge] for
 * skill crystallization, knowledge-graph extraction, and Night-LoRA trajectory export.
 */
data class CompletedTaskTrace(
    val taskId: String,
    val goal: String,
    val appName: String,
    val packageName: String,
    val planSummary: String,
    val steps: List<TracedToolStep>,
    val finalOutcome: String,
    val succeeded: Boolean,
    val safety: AppSkillSafety = AppSkillSafety.CONFIRM_BEFORE_SEND,
    val preferenceHints: List<String> = emptyList(),
    val commitmentHints: List<String> = emptyList(),
    val completedAtMs: Long = System.currentTimeMillis(),
)

/**
 * Sanitized JSONL record written to `filesDir/nosih/lora/agent_trajectories.jsonl`
 * so `NightLoraTrainer` (C++17 on-device LoRA) fine-tunes overnight on the user's real workflows.
 */
@Serializable
data class AgentLoraTrajectory(
    val id: String,
    val timestampMs: Long,
    val packageName: String,
    val skillName: String,
    val instruction: String,
    val planAndToolTrace: String,
    val prompt: String,
    val completion: String,
    val sourceKind: String = "agent_crystallized_trajectory",
)

data class CrystallizationOutcome(
    val crystallized: Boolean,
    val personalSkill: PersonalSkill? = null,
    val appSkill: AppSkill? = null,
    val kgNodesUpserted: Int = 0,
    val kgEdgesUpserted: Int = 0,
    val loraTrajectoryWritten: Boolean = false,
    val skipReason: String? = null,
)

/**
 * Transparent inspection snapshot showing NOSIH's architectural separation between:
 * - **Persistent Memory & Personal Skills** (immediately inspectable, editable, and deletable at runtime), and
 * - **Optional Overnight LoRA Adapter Fine-Tuning** (strictly gated, sanitized trajectory export queue).
 */
data class MemoryVsFineTuningStatus(
    val personalSkillCount: Int,
    val loraExportEnabled: Boolean,
    val queuedLoraTrajectories: Int,
    val loraTrajectoriesPath: String,
    val separationNote: String,
)

/**
 * Bridges NOSIH's local `SKILL.md` skill learning with its deep on-device intelligence:
 * 1. Persists reusable Markdown `SKILL.md` skills in [NosihPersonalSkillStore] and registers them in [AppSkillRegistry].
 * 2. Extracts structured experience nodes & edges (`APP`, workflow, `PREFERENCE`, `COMMITMENT`) into [SqliteKnowledgeGraphStore].
 * 3. Optionally exports privacy-sanitized `(instruction, plan_and_tool_trace)` pairs to
 *    `filesDir/nosih/lora/agent_trajectories.jsonl` for overnight C++17 `NightLoraTrainer` adaptation.
 *
 * Memory evolution (steps 1–2) is strictly decoupled from adapter weight fine-tuning (step 3):
 * disabling LoRA export or clearing queued trajectories never alters personal memories, PKG entities,
 * or saved `SKILL.md` skills.
 */
class SkillCrystallizationBridge(
    val personalSkillStore: NosihPersonalSkillStore,
    private val appSkillRegistry: AppSkillRegistry,
    private val knowledgeGraphStore: SqliteKnowledgeGraphStore,
    private val privacyGuardian: PrivacyGuardian? = null,
    val loraTrajectoriesFile: File,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    constructor(
        context: Context,
        appSkillRegistry: AppSkillRegistry,
        knowledgeGraphStore: SqliteKnowledgeGraphStore,
        privacyGuardian: PrivacyGuardian? = null,
        storageCodec: EncryptedStorageCodec? = null,
    ) : this(
        personalSkillStore = NosihPersonalSkillStore(
            rootDir = File(context.filesDir, "nosih/learn/skills"),
            storageCodec = storageCodec,
        ),
        appSkillRegistry = appSkillRegistry,
        knowledgeGraphStore = knowledgeGraphStore,
        privacyGuardian = privacyGuardian,
        loraTrajectoriesFile = File(context.filesDir, "nosih/lora/agent_trajectories.jsonl"),
    )

    private val lock = Any()
    @Volatile
    private var loraExportEnabled: Boolean = true
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    /**
     * Enables or disables optional trajectory export for overnight LoRA adapter fine-tuning.
     * Does not affect persistent personal memories, PKG nodes/edges, or `SKILL.md` storage.
     */
    fun setLoraExportEnabled(enabled: Boolean) {
        loraExportEnabled = enabled
    }

    /**
     * Returns whether crystallized workflows are currently exported to the overnight LoRA queue.
     */
    fun isLoraExportEnabled(): Boolean = loraExportEnabled

    /**
     * Returns a transparent status snapshot separating persistent memory/skills from overnight LoRA fine-tuning.
     */
    fun memoryVsFineTuningStatus(): MemoryVsFineTuningStatus = synchronized(lock) {
        MemoryVsFineTuningStatus(
            personalSkillCount = personalSkillStore.list().size,
            loraExportEnabled = loraExportEnabled,
            queuedLoraTrajectories = countLoraTrajectories(),
            loraTrajectoriesPath = loraTrajectoriesFile.name,
            separationNote = "Runtime memories, PKG entities, and SKILL.md files evolve independently of optional overnight LoRA adapter fine-tuning.",
        )
    }

    /**
     * Permanently clears ONLY the queued overnight LoRA fine-tuning trajectories (`agent_trajectories.jsonl`)
     * without touching personal memories, PKG nodes/edges, `AppSkillRegistry`, or `SKILL.md` skills.
     */
    fun clearLoraTrajectoriesOnly(): Boolean = synchronized(lock) {
        var deleted = true
        if (loraTrajectoriesFile.exists()) {
            deleted = loraTrajectoriesFile.delete()
        }
        val tmpSibling = File(loraTrajectoriesFile.parentFile, "${loraTrajectoriesFile.name}.tmp")
        if (tmpSibling.exists()) {
            tmpSibling.delete()
        }
        deleted
    }

    /**
     * Crystallizes a completed successful agent task into a `SKILL.md` personal skill,
     * an [AppSkillRegistry] entry, structured KG nodes/edges, and an optional Night-LoRA JSONL trajectory.
     */
    fun crystallizeCompletedTask(trace: CompletedTaskTrace): CrystallizationOutcome = synchronized(lock) {
        if (!trace.succeeded) {
            return CrystallizationOutcome(crystallized = false, skipReason = "Task did not succeed.")
        }
        if (trace.steps.isEmpty()) {
            return CrystallizationOutcome(crystallized = false, skipReason = "Task has no recorded tool steps.")
        }
        if (!LearnPrivacySanitizer.isPackagePermitted(trace.packageName, privacyGuardian)) {
            return CrystallizationOutcome(
                crystallized = false,
                skipReason = "Package '${trace.packageName}' is blocked by PrivacyGuardian.",
            )
        }

        val literals = SkillRedactor.literals(trace.goal, listOf(trace.planSummary, trace.finalOutcome))
        val safeGoal = scrubAndRedact(trace.goal, literals)
        val safePlan = scrubAndRedact(trace.planSummary, literals)
        val safeOutcome = scrubAndRedact(trace.finalOutcome, literals)
        if (safeGoal.isBlank() || safeGoal == "[REDACTED]") {
            return CrystallizationOutcome(crystallized = false, skipReason = "Goal redacted due to sensitive content.")
        }

        val safeSteps = trace.steps.mapNotNull { step ->
            if (!LearnPrivacySanitizer.isPackagePermitted(step.packageName, privacyGuardian)) return@mapNotNull null
            TracedToolStep(
                toolName = step.toolName.trim(),
                argsSummary = scrubAndRedact(step.argsSummary, literals),
                outcomeSummary = scrubAndRedact(step.outcomeSummary, literals),
                packageName = step.packageName,
            )
        }
        if (safeSteps.isEmpty()) {
            return CrystallizationOutcome(crystallized = false, skipReason = "All steps were filtered by privacy rules.")
        }

        val skillName = buildSkillSlug(trace.appName, safeGoal)
        val markdown = buildSkillMarkdown(
            skillName = skillName,
            goal = safeGoal,
            appName = trace.appName,
            packageName = trace.packageName,
            planSummary = safePlan,
            steps = safeSteps,
            safety = trace.safety,
            learnedFrom = "task:${trace.taskId}",
        )

        val personalSkill = PersonalSkill(
            name = skillName,
            markdown = markdown,
            status = SkillStatus.active,
            learnedFrom = "task:${trace.taskId}",
            replacesDraftOf = null,
            createdAt = trace.completedAtMs,
            outcomes = listOf("ok"),
            baseHash = PersonalSkills.version(markdown),
            source = "crystallized",
        )
        personalSkillStore.put(personalSkill)

        val triggers = extractTriggerPhrases(trace.appName, safeGoal)
        val guidance = buildCompactGuidance(safePlan, safeSteps)
        val appSkill = appSkillRegistry.saveLearnedSkill(
            appName = trace.appName.ifBlank { trace.packageName.substringAfterLast('.') },
            packageName = trace.packageName,
            triggers = triggers,
            guidance = guidance,
            safety = trace.safety,
        )

        val (nodesCount, edgesCount) = recordKnowledgeGraphExperience(
            appName = trace.appName.ifBlank { trace.packageName },
            packageName = trace.packageName,
            workflowLabel = safeGoal.take(72),
            workflowSummary = guidance,
            preferences = trace.preferenceHints.map { scrubAndRedact(it, literals) }.filter { it.isNotBlank() && it != "[REDACTED]" },
            commitments = trace.commitmentHints.map { scrubAndRedact(it, literals) }.filter { it.isNotBlank() && it != "[REDACTED]" },
            nowMs = trace.completedAtMs,
        )

        val loraWritten = appendLoraTrajectory(
            id = "traj_${trace.taskId}_${trace.completedAtMs}",
            timestampMs = trace.completedAtMs,
            packageName = trace.packageName,
            skillName = skillName,
            instruction = safeGoal,
            planAndToolTrace = buildLoraTraceText(safePlan, safeSteps, safeOutcome),
        )

        CrystallizationOutcome(
            crystallized = true,
            personalSkill = personalSkill,
            appSkill = appSkill,
            kgNodesUpserted = nodesCount,
            kgEdgesUpserted = edgesCount,
            loraTrajectoryWritten = loraWritten,
        )
    }

    /**
     * Bridges a Teach-by-Demo compiled [Route] and [PersonalSkill] into NOSIH's
     * [AppSkillRegistry], [SqliteKnowledgeGraphStore], and optional Night-LoRA trajectory file.
     */
    fun crystallizeTaughtRoute(
        route: Route,
        skill: PersonalSkill,
        targetPackage: String? = null,
    ): CrystallizationOutcome = synchronized(lock) {
        val pkg = targetPackage ?: route.packages.firstOrNull().orEmpty()
        if (!LearnPrivacySanitizer.isPackagePermitted(pkg, privacyGuardian)) {
            return CrystallizationOutcome(
                crystallized = false,
                skipReason = "Package '$pkg' is blocked by PrivacyGuardian.",
            )
        }
        val appLabel = pkg.substringAfterLast('.').replaceFirstChar { it.uppercaseChar() }.ifBlank { "App" }
        val safeTemplate = LearnPrivacySanitizer.redactText(route.template)
        if (safeTemplate.isBlank() || safeTemplate == "[REDACTED]") {
            return CrystallizationOutcome(crystallized = false, skipReason = "Route template contained sensitive data.")
        }

        val stepLines = route.steps.mapIndexed { idx, step ->
            val targetName = step.target?.name?.takeIf { it.isNotBlank() } ?: step.argsJson
            "${idx + 1}. ${step.tool}(${LearnPrivacySanitizer.redactText(targetName)})"
        }
        val guidance = stepLines.joinToString(" -> ").take(360)

        val appSkill = if (pkg.isNotBlank()) {
            appSkillRegistry.saveLearnedSkill(
                appName = appLabel,
                packageName = pkg,
                triggers = extractTriggerPhrases(appLabel, safeTemplate),
                guidance = guidance,
                safety = AppSkillSafety.CONFIRM_BEFORE_SEND,
            )
        } else {
            null
        }

        val now = clock()
        val (nodesCount, edgesCount) = recordKnowledgeGraphExperience(
            appName = appLabel,
            packageName = pkg,
            workflowLabel = (route.title ?: safeTemplate).take(72),
            workflowSummary = guidance,
            preferences = emptyList(),
            commitments = emptyList(),
            nowMs = now,
        )

        val loraWritten = appendLoraTrajectory(
            id = "teach_${route.id}_$now",
            timestampMs = now,
            packageName = pkg,
            skillName = skill.name,
            instruction = safeTemplate,
            planAndToolTrace = "Plan: Replay demonstrated workflow '${skill.name}' on VirtualDisplay.\n" +
                stepLines.joinToString("\n"),
        )

        CrystallizationOutcome(
            crystallized = true,
            personalSkill = skill,
            appSkill = appSkill,
            kgNodesUpserted = nodesCount,
            kgEdgesUpserted = edgesCount,
            loraTrajectoryWritten = loraWritten,
        )
    }

    /**
     * Counts sanitized Night-LoRA training trajectories currently queued in `agent_trajectories.jsonl`.
     */
    fun countLoraTrajectories(): Int = synchronized(lock) {
        if (!loraTrajectoriesFile.isFile) return 0
        runCatching {
            loraTrajectoriesFile.useLines { seq -> seq.count { it.isNotBlank() } }
        }.getOrDefault(0)
    }

    /**
     * Reads sanitized trajectories in [NightTrainingSample] format so
     * `NightEvolutionEngine` / `NightLoraTrainer` can fold real user workflows into overnight LoRA updates.
     */
    fun readLoraTrainingSamples(limit: Int = 200): List<NightTrainingSample> = synchronized(lock) {
        if (limit <= 0 || !loraTrajectoriesFile.isFile) return emptyList()
        val rows = runCatching {
            loraTrajectoriesFile.readLines(Charsets.UTF_8)
                .asReversed()
                .asSequence()
                .filter { it.isNotBlank() }
                .mapNotNull { line ->
                    runCatching { json.decodeFromString(AgentLoraTrajectory.serializer(), line) }.getOrNull()
                }
                .take(limit)
                .toList()
        }.getOrDefault(emptyList())

        rows.map { row ->
            NightTrainingSample(
                prompt = row.prompt,
                completion = row.completion,
                sourceKind = row.sourceKind,
            )
        }
    }

    fun listActivePersonalSkills(): List<PersonalSkill> = personalSkillStore.list()

    private fun recordKnowledgeGraphExperience(
        appName: String,
        packageName: String,
        workflowLabel: String,
        workflowSummary: String,
        preferences: List<String>,
        commitments: List<String>,
        nowMs: Long,
    ): Pair<Int, Int> {
        var nodes = 0
        var edges = 0

        // Note: KgNodeType has APP, PREFERENCE, COMMITMENT, TOPIC, PROJECT, EVENT, PERSON, PLACE.
        // Workflows are stored as TOPIC nodes tagged with sourceTag = "workflow" and linked via executes_workflow.
        val workflowNodeId = knowledgeGraphStore.upsertNode(
            label = workflowLabel,
            nodeType = KgNodeType.TOPIC,
            summary = workflowSummary.take(220),
            sourceTag = "workflow",
            strengthBoost = 0.35f,
            nowMs = nowMs,
        )
        nodes += 1

        if (packageName.isNotBlank()) {
            val appNodeId = knowledgeGraphStore.upsertNode(
                label = appName,
                nodeType = KgNodeType.APP,
                summary = "Package: $packageName",
                sourceTag = "skill_crystallization",
                strengthBoost = 0.25f,
                nowMs = nowMs,
            )
            nodes += 1
            knowledgeGraphStore.upsertEdge(
                fromNodeId = workflowNodeId,
                toNodeId = appNodeId,
                relation = "uses_app",
                weightBoost = 0.40f,
                nowMs = nowMs,
            )
            edges += 1
        }

        for (pref in preferences.take(4)) {
            val prefNodeId = knowledgeGraphStore.upsertNode(
                label = pref.take(72),
                nodeType = KgNodeType.PREFERENCE,
                summary = "Observed during workflow: $workflowLabel",
                sourceTag = "workflow_preference",
                strengthBoost = 0.30f,
                nowMs = nowMs,
            )
            nodes += 1
            knowledgeGraphStore.upsertEdge(
                fromNodeId = workflowNodeId,
                toNodeId = prefNodeId,
                relation = "prefers",
                weightBoost = 0.35f,
                nowMs = nowMs,
            )
            edges += 1
        }

        for (commitment in commitments.take(4)) {
            val commitNodeId = knowledgeGraphStore.upsertNode(
                label = commitment.take(72),
                nodeType = KgNodeType.COMMITMENT,
                summary = "Created during workflow: $workflowLabel",
                sourceTag = "workflow_commitment",
                strengthBoost = 0.35f,
                nowMs = nowMs,
            )
            nodes += 1
            knowledgeGraphStore.upsertEdge(
                fromNodeId = workflowNodeId,
                toNodeId = commitNodeId,
                relation = "committed_to",
                weightBoost = 0.35f,
                nowMs = nowMs,
            )
            edges += 1
        }

        return nodes to edges
    }

    private fun appendLoraTrajectory(
        id: String,
        timestampMs: Long,
        packageName: String,
        skillName: String,
        instruction: String,
        planAndToolTrace: String,
    ): Boolean {
        if (!loraExportEnabled) return false
        if (LearnPrivacySanitizer.containsSecret(instruction) || LearnPrivacySanitizer.containsSecret(planAndToolTrace)) {
            return false
        }
        val cleanInstruction = PrivacyGuardian.sanitizeForTraining(instruction) ?: return false
        val cleanTrace = PrivacyGuardian.sanitizeForTraining(planAndToolTrace) ?: return false

        val prompt = "<|user|>\nExecute personal workflow in $packageName: $cleanInstruction\n<|assistant|>\n"
        val completion = cleanTrace.take(1200)
        val entry = AgentLoraTrajectory(
            id = id,
            timestampMs = timestampMs,
            packageName = packageName,
            skillName = skillName,
            instruction = cleanInstruction,
            planAndToolTrace = completion,
            prompt = prompt,
            completion = completion,
        )
        return runCatching {
            loraTrajectoriesFile.parentFile?.mkdirs()
            loraTrajectoriesFile.appendText(json.encodeToString(entry) + "\n", Charsets.UTF_8)
            trimTrajectoryFileIfOversized()
            true
        }.getOrDefault(false)
    }

    private fun trimTrajectoryFileIfOversized() {
        if (!loraTrajectoriesFile.isFile) return
        val lines = loraTrajectoriesFile.readLines(Charsets.UTF_8).filter { it.isNotBlank() }
        if (lines.size <= MAX_LORA_TRAJECTORIES) return
        val kept = lines.takeLast(MAX_LORA_TRAJECTORIES).joinToString("\n") + "\n"
        AtomicFiles.write(
            target = loraTrajectoriesFile,
            bytes = kept.toByteArray(Charsets.UTF_8),
            durable = false,
            move = AtomicFiles.Move.AtomicThenRename,
            fallback = AtomicFiles.Fallback.WriteDirect,
        )
    }

    private fun scrubAndRedact(text: String, literals: Set<String>): String {
        val redacted = SkillRedactor.redact(text, literals)
        val scrubbed = SkillRedactor.scrubNumbers(redacted, emptySet())
        return LearnPrivacySanitizer.redactText(scrubbed)
    }

    private fun buildSkillSlug(appName: String, goal: String): String {
        val raw = "${appName.lowercase(Locale.US)}-${goal.lowercase(Locale.US)}"
            .replace(NON_SLUG_CHARS_REGEX, "-")
            .trim('-')
            .take(48)
        return raw.ifBlank { "nosih-skill-${clock() % 100000}" }
    }

    private fun buildSkillMarkdown(
        skillName: String,
        goal: String,
        appName: String,
        packageName: String,
        planSummary: String,
        steps: List<TracedToolStep>,
        safety: AppSkillSafety,
        learnedFrom: String,
    ): String = buildString {
        appendLine("---")
        appendLine("name: $skillName")
        appendLine("description: ${goal.replace('\n', ' ').take(120)}")
        appendLine("source: crystallized")
        appendLine("learned_from: $learnedFrom")
        appendLine("apps: [\"$packageName\"]")
        appendLine("safety: ${safety.name}")
        appendLine("---")
        appendLine()
        appendLine("# $appName: $goal")
        appendLine()
        if (planSummary.isNotBlank()) {
            appendLine("## Plan")
            appendLine(planSummary)
            appendLine()
        }
        appendLine("## Tool Trace")
        steps.forEachIndexed { idx, step ->
            appendLine("${idx + 1}. `${step.toolName}` — ${step.argsSummary} -> ${step.outcomeSummary}")
        }
        appendLine()
        appendLine("## Guardrails")
        appendLine("- Run on the hidden VirtualDisplay whenever safe.")
        appendLine("- Pause for human approval before payments, irreversible commits, or sending external messages.")
    }

    private fun extractTriggerPhrases(appName: String, goal: String): List<String> {
        val tokens = goal.lowercase(Locale.US)
            .replace(NON_TRIGGER_CHARS_REGEX, " ")
            .split(WHITESPACE_REGEX)
            .filter { it.length >= 3 }
            .distinct()
            .take(5)
        return (listOf(appName.lowercase(Locale.US), goal.take(48).lowercase(Locale.US)) + tokens)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(8)
    }

    private fun buildCompactGuidance(planSummary: String, steps: List<TracedToolStep>): String {
        val stepSeq = steps.take(6).joinToString(" -> ") { "${it.toolName}(${it.argsSummary.take(40)})" }
        return if (planSummary.isNotBlank()) {
            "${planSummary.take(140)} | Steps: $stepSeq"
        } else {
            stepSeq
        }.take(400)
    }

    private fun buildLoraTraceText(
        planSummary: String,
        steps: List<TracedToolStep>,
        finalOutcome: String,
    ): String = buildString {
        if (planSummary.isNotBlank()) {
            appendLine("Plan: $planSummary")
        }
        steps.forEachIndexed { idx, step ->
            appendLine("Step ${idx + 1}: ${step.toolName}(${step.argsSummary}) => ${step.outcomeSummary}")
        }
        if (finalOutcome.isNotBlank()) {
            appendLine("Result: $finalOutcome")
        }
    }.trim()

    companion object {
        private const val MAX_LORA_TRAJECTORIES = 500
        private val NON_SLUG_CHARS_REGEX = Regex("""[^a-z0-9]+""")
        private val NON_TRIGGER_CHARS_REGEX = Regex("""[^a-z0-9\s]""")
        private val WHITESPACE_REGEX = Regex("""\s+""")
    }
}
