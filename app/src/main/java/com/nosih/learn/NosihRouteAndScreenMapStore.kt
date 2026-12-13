package com.nosih.learn

import android.content.Context
import com.nosih.core.assembly.knownTools
import com.nosih.core.assembly.legacyNames
import com.nosih.core.learn.knowledge.AppKnowledgeDraft
import com.nosih.core.learn.knowledge.AppKnowledgeDraftStore
import com.nosih.core.learn.knowledge.AppKnowledgeStage
import com.nosih.core.learn.knowledge.AppKnowledgeTrial
import com.nosih.core.learn.knowledge.LearnedNote
import com.nosih.core.learn.memory.SensitiveFilter
import com.nosih.core.learn.replay.Anchors
import com.nosih.core.learn.replay.MAX_ROUTE_BYTES
import com.nosih.core.learn.replay.MAX_ROUTE_STEPS
import com.nosih.core.learn.replay.Route
import com.nosih.core.learn.replay.RouteCodec
import com.nosih.core.learn.replay.RouteStep
import com.nosih.core.learn.replay.RouteStore
import com.nosih.core.learn.replay.Selector
import com.nosih.core.learn.replay.withCurrentToolNames
import com.nosih.core.screen.map.ScreenGraph
import com.nosih.core.screen.map.ScreenGraphCodec
import com.nosih.core.screen.map.ScreenNode
import com.nosih.core.screen.map.ScreenMapStore
import com.nosih.core.screen.map.Transition
import com.nosih.core.workspace.AtomicFiles
import com.nosih.memory.MemorySecrets
import com.nosih.privacy.EncryptedStorageCodec
import com.nosih.privacy.PrivacyGuardian
import java.io.File
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Redaction and privacy guard shared by route, screen-map, and app-knowledge stores.
 * Ensures passwords, OTPs, UPI PINs, Luhn card numbers, Aadhaar/PAN, and API tokens
 * never persist to disk under `filesDir/nosih/learn/`.
 */
object LearnPrivacySanitizer {
    private val secretWordRegex = Regex(
        """(?i)\b(password|passwd|passcode|otp|one[- ]?time[- ]?code|pin|upi\s*pin|cvv|cvc|secret|bearer|token)\b""",
    )
    private val digitRunRegex = Regex("""\b\d{4,19}\b""")
    private val quotedLiteralRegex = Regex("""["'“”‘’「」『』]([^"'“”‘’「」『』]{2,48})["'“”‘’「」『』]""")
    private val placeholderRegex = Regex("""\{(\d+)\}""")
    private val unsafeFilenameChars = Regex("""[^a-zA-Z0-9._-]""")
    private val multiDotRegex = Regex("""\.{2,}""")

    fun isPackagePermitted(packageName: String?, privacyGuardian: PrivacyGuardian?): Boolean {
        val pkg = packageName?.trim().orEmpty()
        if (pkg.isBlank()) return true
        if (pkg in PrivacyGuardian.DEFAULT_BLOCKED_LEARNING_PACKAGES) return false
        return privacyGuardian?.isAllowedForNightLearning(pkg) ?: true
    }

    fun containsSecret(text: String?): Boolean {
        val value = text?.trim().orEmpty()
        if (value.isBlank()) return false
        if (SensitiveFilter.hit(value) != null) return true
        if (MemorySecrets.refusal(value) != null) return true
        if (secretWordRegex.containsMatchIn(value) && digitRunRegex.containsMatchIn(value)) return true
        return false
    }

    fun redactText(text: String?): String {
        val raw = text?.trim().orEmpty()
        if (raw.isBlank()) return ""
        if (containsSecret(raw)) return "[REDACTED]"
        val sanitized = PrivacyGuardian.sanitizeForTraining(raw) ?: return "[REDACTED]"
        return sanitized.take(240)
    }

    fun redactAnchorTexts(texts: List<String>): List<String> =
        texts.mapNotNull { raw ->
            val cleaned = redactText(raw)
            if (cleaned.isBlank() || cleaned == "[REDACTED]") null else cleaned.take(80)
        }.distinct().take(6)

    fun sanitizeRoute(route: Route, privacyGuardian: PrivacyGuardian? = null): Route? {
        if (route.steps.isEmpty() || route.steps.size > MAX_ROUTE_STEPS) return null
        if (route.packages.any { !isPackagePermitted(it, privacyGuardian) }) return null

        val cleanTemplate = redactText(route.template).ifBlank { return null }
        val cleanTitle = route.title?.let { redactText(it).takeIf { s -> s.isNotBlank() && s != "[REDACTED]" } }

        val sanitizedSteps = route.steps.map { step ->
            val cleanArgs = sanitizeArgsJson(step.argsJson)
            val cleanSelector = step.target?.let { sel ->
                sel.copy(
                    name = redactText(sel.name).take(96),
                    resourceId = sel.resourceId?.takeIf { !containsSecret(it) }?.take(128),
                )
            }
            val cleanBefore = Anchors(
                packageName = step.before.packageName?.takeIf { isPackagePermitted(it, privacyGuardian) },
                texts = redactAnchorTexts(step.before.texts),
            )
            val cleanAfter = Anchors(
                packageName = step.after.packageName?.takeIf { isPackagePermitted(it, privacyGuardian) },
                texts = redactAnchorTexts(step.after.texts),
            )
            step.copy(
                argsJson = cleanArgs,
                target = cleanSelector,
                before = cleanBefore,
                after = cleanAfter,
            )
        }

        val sanitized = route.copy(
            template = cleanTemplate,
            title = cleanTitle,
            steps = sanitizedSteps,
        )
        val encoded = RouteCodec.encode(sanitized)
        if (encoded.toByteArray(Charsets.UTF_8).size > MAX_ROUTE_BYTES) return null
        return sanitized
    }

    fun sanitizeArgsJson(argsJson: String): String {
        val raw = argsJson.trim()
        if (raw.isBlank()) return "{}"
        if (!containsSecret(raw)) return raw
        return """{"redacted":true}"""
    }

    fun sanitizeScreenGraph(graph: ScreenGraph, privacyGuardian: PrivacyGuardian? = null): ScreenGraph? {
        if (!isPackagePermitted(graph.app, privacyGuardian)) return null
        val safeNodes = LinkedHashMap<String, ScreenNode>()
        for ((id, node) in graph.nodes) {
            val safeName = redactText(node.name).let { if (it == "[REDACTED]") "" else it }
            val safeAnchors = LinkedHashMap<String, Int>()
            for ((k, v) in node.anchors) {
                val cleanK = redactText(k)
                if (cleanK.isNotBlank() && cleanK != "[REDACTED]") {
                    safeAnchors[cleanK] = v
                }
            }
            val safeTransitions = LinkedHashMap<String, Transition>()
            for ((_, tr) in node.transitions) {
                val cleanAction = redactText(tr.action).ifBlank { "tap" }
                val cleanTarget = tr.target?.let { redactText(it).takeIf { s -> s.isNotBlank() && s != "[REDACTED]" } }
                val cleanTr = tr.copy(action = cleanAction, target = cleanTarget)
                safeTransitions[cleanTr.key()] = cleanTr
            }
            safeNodes[id] = node.copy(
                name = safeName,
                anchors = safeAnchors,
                transitions = safeTransitions,
            )
        }
        return graph.copy(nodes = safeNodes)
    }

    /**
     * Converts quoted or parameterized literals in a goal and its step payloads into
     * numbered slot placeholders (`{0}`, `{1}`, ...) for deterministic route replay.
     */
    fun parameterizeGoalAndSteps(
        goal: String,
        rawSteps: List<RouteStep>,
    ): Pair<String, Pair<Int, List<RouteStep>>> {
        val cleanGoal = redactText(goal)
        val literals = LinkedHashSet<String>()
        quotedLiteralRegex.findAll(cleanGoal).forEach { match ->
            val value = match.groupValues[1].trim()
            if (value.length in 2..48 && !containsSecret(value)) {
                literals += value
            }
        }
        if (literals.isEmpty()) {
            val existingSlots = placeholderRegex.findAll(cleanGoal)
                .mapNotNull { it.groupValues[1].toIntOrNull() }
                .maxOrNull()?.plus(1) ?: 0
            return cleanGoal to (existingSlots to rawSteps)
        }

        var template = cleanGoal
        var updatedSteps = rawSteps
        literals.forEachIndexed { index, literal ->
            val placeholder = "{$index}"
            template = template.replace(literal, placeholder)
            updatedSteps = updatedSteps.map { step ->
                step.copy(
                    argsJson = step.argsJson.replace(literal, placeholder),
                    target = step.target?.let { sel ->
                        sel.copy(name = sel.name.replace(literal, placeholder))
                    },
                )
            }
        }
        return template to (literals.size to updatedSteps)
    }

    /**
     * Substitutes slot values into a parameterized route template and its step arguments
     * in a single pass (preventing double-substitution and escaping JSON control characters)
     * prior to replay on the hidden VirtualDisplay.
     */
    fun instantiateRoute(route: Route, slotValues: List<String>): Route {
        if (slotValues.isEmpty()) return route
        fun substitute(text: String, jsonEscape: Boolean): String =
            placeholderRegex.replace(text) { m ->
                val index = m.groupValues[1].toIntOrNull()
                if (index != null && index in slotValues.indices) {
                    val raw = slotValues[index]
                    if (jsonEscape) escapeJsonString(raw) else raw
                } else {
                    m.value
                }
            }
        val instantiatedTemplate = substitute(route.template, jsonEscape = false)
        val instantiatedSteps = route.steps.map { step ->
            step.copy(
                argsJson = substitute(step.argsJson, jsonEscape = true),
                target = step.target?.let { sel ->
                    sel.copy(name = substitute(sel.name, jsonEscape = false))
                },
            )
        }
        return route.copy(template = instantiatedTemplate, steps = instantiatedSteps)
    }

    /**
     * Produces a single safe filename segment without path separators or `..` traversal sequences.
     */
    internal fun sanitizeFilenameSegment(raw: String, fallback: String, maxLen: Int = 96): String =
        raw.replace(unsafeFilenameChars, "_")
            .replace(multiDotRegex, "_")
            .trimStart('.')
            .take(maxLen)
            .ifBlank { fallback }

    /**
     * Escapes a string value for safe interpolation inside a JSON string literal.
     */
    internal fun escapeJsonString(value: String): String = buildString(value.length + 8) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) {
                    append(String.format(Locale.US, "\\u%04x", ch.code))
                } else {
                    append(ch)
                }
            }
        }
    }
}

data class RouteReplayCandidate(
    val route: Route,
    val score: Float,
    val extractedSlots: List<String>,
)

/**
 * Local encrypted/redacted file-backed [RouteStore] under `filesDir/nosih/learn/routes/`.
 * NOSIH file-backed route store with atomic persistence, legacy tool-name migration,
 * and NOSIH `PrivacyGuardian` + `EncryptedStorageCodec` hardening.
 */
class NosihRouteStore(
    private val dir: File,
    private val privacyGuardian: PrivacyGuardian? = null,
    private val storageCodec: EncryptedStorageCodec? = null,
    private val encryptAtRest: Boolean = true,
) : RouteStore {

    private val lock = Any()
    private val legacy = legacyNames()
    private val tools = knownTools()

    override fun all(): List<Route> = synchronized(lock) {
        if (!dir.isDirectory) return emptyList()
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(EXT) } ?: return emptyList()
        files.mapNotNull { file -> readRouteFile(file) }
            .sortedByDescending { it.lastUsedMs }
    }

    override fun put(r: Route) {
        synchronized(lock) {
            val sanitized = LearnPrivacySanitizer.sanitizeRoute(r, privacyGuardian) ?: return
            dir.mkdirs()
            val safeId = sanitizeFileId(sanitized.id)
            val target = File(dir, "$safeId$EXT")
            val jsonText = RouteCodec.encode(sanitized)
            val payload = encodePayload(jsonText) ?: return
            AtomicFiles.write(
                target = target,
                bytes = payload.toByteArray(Charsets.UTF_8),
                durable = true,
                move = AtomicFiles.Move.AtomicThenRename,
                fallback = AtomicFiles.Fallback.WriteDirect,
            )
        }
    }

    override fun remove(id: String) = synchronized(lock) {
        val file = File(dir, "${sanitizeFileId(id)}$EXT")
        if (file.exists()) {
            file.delete()
        }
    }

    override fun clear() {
        synchronized(lock) {
            dir.listFiles { f -> f.isFile && (f.name.endsWith(EXT) || f.name.endsWith(".tmp")) }
                ?.forEach { it.delete() }
        }
    }

    override fun count(): Int = synchronized(lock) {
        dir.listFiles { f -> f.isFile && f.name.endsWith(EXT) }?.size ?: 0
    }

    fun get(id: String): Route? = synchronized(lock) {
        val file = File(dir, "${sanitizeFileId(id)}$EXT")
        if (!file.isFile) return null
        readRouteFile(file)
    }

    fun recordReplayOutcome(id: String, succeeded: Boolean, failedStepIndex: Int? = null, nowMs: Long = System.currentTimeMillis()): Route? =
        synchronized(lock) {
            var updated: Route? = null
            update(id) { existing ->
                val next = if (succeeded) {
                    existing.copy(
                        successes = existing.successes + 1,
                        consecutiveMisses = 0,
                        missStep = null,
                        consecutiveBlocked = 0,
                        blockedStep = null,
                        disabled = false,
                        lastUsedMs = nowMs,
                    )
                } else {
                    val misses = existing.consecutiveMisses + 1
                    existing.copy(
                        consecutiveMisses = misses,
                        missStep = failedStepIndex ?: existing.missStep,
                        disabled = misses >= AUTO_DISABLE_MISS_THRESHOLD,
                        lastUsedMs = nowMs,
                    )
                }
                updated = next
                next
            }
            updated
        }

    /**
     * Finds the highest-scoring active route matching a natural-language user goal and optional package hint.
     */
    fun findBestMatch(goal: String, packageHint: String? = null): RouteReplayCandidate? {
        val normalizedGoal = normalizeQuery(goal)
        if (normalizedGoal.isBlank()) return null
        val goalTokens = tokenize(normalizedGoal)
        if (goalTokens.isEmpty()) return null

        var best: RouteReplayCandidate? = null
        for (route in all()) {
            if (route.disabled) continue
            if (!packageHint.isNullOrBlank() && route.packages.isNotEmpty() && packageHint !in route.packages) {
                continue
            }
            val extractedSlots = extractSlotValues(route.template, goal)
            val templateTokens = tokenize(normalizeQuery(route.template.replace(SLOT_PATTERN, " ")))
            if (templateTokens.isEmpty()) continue
            val overlap = goalTokens.intersect(templateTokens).size.toFloat()
            val recall = overlap / templateTokens.size.toFloat()
            val precision = overlap / goalTokens.size.toFloat()
            var score = 0.65f * recall + 0.35f * precision
            if (extractedSlots.size == route.slots && route.slots > 0) {
                score += 0.15f
            }
            if (route.successes > 0) {
                score += (route.successes.coerceAtMost(5) * 0.02f)
            }
            if (score >= MIN_MATCH_SCORE && (best == null || score > best.score)) {
                best = RouteReplayCandidate(
                    route = route,
                    score = score.coerceAtMost(1.0f),
                    extractedSlots = extractedSlots,
                )
            }
        }
        return best
    }

    private fun readRouteFile(file: File): Route? {
        val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return null
        val codec = storageCodec
        val decoded = if (codec != null && codec.isEncrypted(raw)) {
            // Do not quarantine valid encrypted files on transient keystore decryption failure.
            runCatching { codec.decryptField(raw) }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null
        } else {
            raw
        }
        return try {
            RouteCodec.decode(decoded).withCurrentToolNames(legacy, tools)
        } catch (_: Throwable) {
            AtomicFiles.quarantine(file, AtomicFiles.Quarantine.MoveBroken)
            null
        }
    }

    private fun encodePayload(plainJson: String): String? {
        val codec = storageCodec
        if (!encryptAtRest || codec == null) return plainJson
        return runCatching { codec.encryptField(plainJson) }.getOrNull()
    }

    /**
     * Extracts slot values from [goal] by splitting [template] around `{N}` placeholders,
     * escaping literal segments with [Regex.escape] individually so `\Q...\E` quoting
     * does not suppress capture groups.
     */
    private fun extractSlotValues(template: String, goal: String): List<String> {
        val matches = SLOT_PATTERN.findAll(template).toList()
        if (matches.isEmpty()) return emptyList()
        val pattern = buildString {
            append('^')
            var cursor = 0
            for (m in matches) {
                if (m.range.first > cursor) {
                    append(Regex.escape(template.substring(cursor, m.range.first)))
                }
                append("(.+?)")
                cursor = m.range.last + 1
            }
            if (cursor < template.length) {
                append(Regex.escape(template.substring(cursor)))
            }
            append('$')
        }
        val regex = Regex(pattern, RegexOption.IGNORE_CASE)
        val match = regex.find(goal.trim()) ?: return emptyList()
        val bySlot = LinkedHashMap<Int, String>()
        matches.forEachIndexed { idx, slotMatch ->
            val slotIndex = slotMatch.groupValues[1].toIntOrNull() ?: idx
            val captured = match.groupValues.getOrNull(idx + 1)?.trim().orEmpty()
            if (captured.isNotEmpty() && slotIndex !in bySlot) {
                bySlot[slotIndex] = captured
            }
        }
        return bySlot.entries.sortedBy { it.key }.map { it.value }
    }

    private fun normalizeQuery(text: String): String =
        text.lowercase(Locale.US).replace(NON_WORD_SPACE_REGEX, " ").replace(MULTI_SPACE_REGEX, " ").trim()

    private fun tokenize(text: String): Set<String> =
        text.split(' ').map { it.trim() }.filter { it.length >= 2 }.toSet()

    private fun sanitizeFileId(id: String): String =
        LearnPrivacySanitizer.sanitizeFilenameSegment(id, fallback = "route", maxLen = 96)

    companion object {
        private const val EXT = ".route.json"
        private const val AUTO_DISABLE_MISS_THRESHOLD = 3
        private const val MIN_MATCH_SCORE = 0.45f
        private val SLOT_PATTERN = Regex("""\{(\d+)\}""")
        private val NON_WORD_SPACE_REGEX = Regex("""[^\p{L}\p{N}\s]""")
        private val MULTI_SPACE_REGEX = Regex("""\s+""")
    }
}

/**
 * Local encrypted/redacted file-backed [ScreenMapStore] under `filesDir/nosih/learn/screen_maps/`.
 * NOSIH file-backed screen-map store with incremental fragment merging and shortest-path lookup.
 */
class NosihScreenMapStore(
    private val dir: File,
    private val privacyGuardian: PrivacyGuardian? = null,
    private val storageCodec: EncryptedStorageCodec? = null,
    private val encryptAtRest: Boolean = true,
) : ScreenMapStore {

    private val lock = Any()

    override fun load(app: String): ScreenGraph? = synchronized(lock) {
        val pkg = app.trim()
        if (pkg.isBlank() || !LearnPrivacySanitizer.isPackagePermitted(pkg, privacyGuardian)) return null
        val file = fileFor(pkg)
        if (!file.isFile) return null
        val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return null
        val codec = storageCodec
        val jsonText = if (codec != null && codec.isEncrypted(raw)) {
            runCatching { codec.decryptField(raw) }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null
        } else {
            raw
        }
        return try {
            ScreenGraphCodec.decode(jsonText)
        } catch (_: Throwable) {
            AtomicFiles.quarantine(file, AtomicFiles.Quarantine.MoveBroken)
            null
        }
    }

    override fun save(app: String, graph: ScreenGraph) {
        synchronized(lock) {
            val pkg = app.trim()
            if (pkg.isBlank()) return
            val safeGraph = LearnPrivacySanitizer.sanitizeScreenGraph(graph.copy(app = pkg), privacyGuardian) ?: return
            dir.mkdirs()
            val encoded = ScreenGraphCodec.encode(safeGraph)
            val codec = storageCodec
            val payload = if (encryptAtRest && codec != null) {
                runCatching { codec.encryptField(encoded) }.getOrNull() ?: return
            } else {
                encoded
            }
            AtomicFiles.write(
                target = fileFor(pkg),
                bytes = payload.toByteArray(Charsets.UTF_8),
                durable = true,
                move = AtomicFiles.Move.AtomicThenRename,
                fallback = AtomicFiles.Fallback.WriteDirect,
            )
        }
    }

    override fun apps(): List<String> = synchronized(lock) {
        if (!dir.isDirectory) return emptyList()
        dir.listFiles { f -> f.isFile && f.name.endsWith(EXT) }
            ?.map { it.name.removeSuffix(EXT) }
            ?.sorted()
            ?: emptyList()
    }

    fun mergeFragment(app: String, fragment: ScreenGraph): ScreenGraph? = synchronized(lock) {
        val existing = load(app)
        val merged = existing?.mergedWith(fragment) ?: fragment.copy(app = app)
        save(app, merged)
        load(app)
    }

    fun findNavigationPath(app: String, fromScreenId: String, toScreenId: String): List<Transition>? =
        load(app)?.path(fromScreenId, toScreenId)

    fun totalNodeCount(): Int = apps().sumOf { load(it)?.nodes?.size ?: 0 }

    fun remove(app: String) = synchronized(lock) {
        fileFor(app).delete()
    }

    fun clear() = synchronized(lock) {
        dir.listFiles { f -> f.isFile && (f.name.endsWith(EXT) || f.name.endsWith(".tmp")) }
            ?.forEach { it.delete() }
    }

    private fun fileFor(app: String): File =
        File(dir, "${LearnPrivacySanitizer.sanitizeFilenameSegment(app, fallback = "app", maxLen = 128)}$EXT")

    companion object {
        private const val EXT = ".screenmap.json"
    }
}

@Serializable
private data class StoredAppKnowledgeDraft(
    val id: String,
    val appName: String,
    val packageName: String,
    val markdown: String,
    val sourceRun: String,
    val stage: String,
    val createdAt: Long,
    val trialOutcomes: List<Boolean> = emptyList(),
    val lesson: Boolean = false,
    val revises: String? = null,
    val display: String = "",
)

@Serializable
private data class StoredAppKnowledgeCatalog(
    val version: Int = 1,
    val drafts: List<StoredAppKnowledgeDraft> = emptyList(),
)

/**
 * Local encrypted/redacted file-backed [AppKnowledgeDraftStore] under `filesDir/nosih/learn/app_knowledge/`.
 * NOSIH per-app knowledge store for managing UI guides and verified operational lessons.
 */
class NosihAppKnowledgeStore(
    private val dir: File,
    private val privacyGuardian: PrivacyGuardian? = null,
    private val storageCodec: EncryptedStorageCodec? = null,
    private val encryptAtRest: Boolean = true,
) : AppKnowledgeDraftStore {

    private val lock = Any()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }
    private val indexFile: File get() = File(dir, "app_knowledge_index.json")

    override fun all(): List<AppKnowledgeDraft> = synchronized(lock) {
        readCatalog().drafts.mapNotNull { row ->
            val stage = runCatching { AppKnowledgeStage.valueOf(row.stage) }.getOrNull() ?: return@mapNotNull null
            AppKnowledgeDraft(
                id = row.id,
                appName = row.appName,
                packageName = row.packageName,
                markdown = row.markdown,
                sourceRun = row.sourceRun,
                stage = stage,
                createdAt = row.createdAt,
                trialOutcomes = row.trialOutcomes,
                lesson = row.lesson,
                revises = row.revises,
                display = row.display,
            )
        }
    }

    override fun putPending(draft: AppKnowledgeDraft): Boolean = synchronized(lock) {
        if (!LearnPrivacySanitizer.isPackagePermitted(draft.packageName, privacyGuardian)) return false
        if (LearnPrivacySanitizer.containsSecret(draft.markdown)) return false

        val cleanMarkdown = LearnPrivacySanitizer.redactText(draft.markdown)
        if (cleanMarkdown.isBlank() || cleanMarkdown == "[REDACTED]") return false

        val current = all().toMutableList()
        if (current.any { it.id == draft.id }) return false
        current += draft.copy(
            markdown = cleanMarkdown,
            stage = AppKnowledgeStage.Draft,
        )
        writeCatalog(current)
        writeGuideMarkdown(draft.packageName, draft.appName, cleanMarkdown)
        true
    }

    override fun approve(id: String): Boolean = synchronized(lock) {
        val current = all().toMutableList()
        val idx = current.indexOfFirst { it.id == id }
        if (idx < 0) return false
        val target = current[idx]
        val promotedStage = if (target.lesson) AppKnowledgeStage.Trial else AppKnowledgeStage.Verified
        current[idx] = target.copy(stage = promotedStage)
        writeCatalog(current)
        writeGuideMarkdown(target.packageName, target.appName, target.markdown)
        true
    }

    override fun reject(id: String): Boolean = synchronized(lock) {
        val current = all().toMutableList()
        val idx = current.indexOfFirst { it.id == id }
        if (idx < 0) return false
        current[idx] = current[idx].copy(stage = AppKnowledgeStage.Archived)
        writeCatalog(current)
        true
    }

    override fun recordTrial(appName: String, good: Boolean): AppKnowledgeDraft? = synchronized(lock) {
        val current = all().toMutableList()
        val active = AppKnowledgeTrial.inUse(current, appName) ?: return null
        val idx = current.indexOfFirst { it.id == active.id }
        if (idx < 0) return null
        val next = AppKnowledgeTrial.next(active, good)
        current[idx] = next
        writeCatalog(current)
        next
    }

    override fun notes(): Map<String, LearnedNote> = synchronized(lock) {
        val rows = all()
        val appNames = rows.map { it.appName }.distinct()
        val out = LinkedHashMap<String, LearnedNote>()
        for (appName in appNames) {
            val active = AppKnowledgeTrial.inUse(rows, appName) ?: continue
            out[appName] = LearnedNote(
                text = active.markdown,
                trial = active.stage == AppKnowledgeStage.Trial,
            )
        }
        out
    }

    fun upsertVerifiedGuide(
        appName: String,
        packageName: String,
        markdown: String,
        sourceRun: String,
        nowMs: Long = System.currentTimeMillis(),
    ): AppKnowledgeDraft? = synchronized(lock) {
        if (!LearnPrivacySanitizer.isPackagePermitted(packageName, privacyGuardian)) return null
        if (LearnPrivacySanitizer.containsSecret(markdown)) return null

        val cleanMd = LearnPrivacySanitizer.redactText(markdown)
        if (cleanMd.isBlank() || cleanMd == "[REDACTED]") return null

        val current = all().toMutableList()
        val prev = current.firstOrNull { it.packageName == packageName && it.stage == AppKnowledgeStage.Verified }
        if (prev != null) {
            val prevIdx = current.indexOf(prev)
            current[prevIdx] = prev.copy(stage = AppKnowledgeStage.Archived)
        }
        val created = AppKnowledgeDraft(
            id = "guide_${packageName.replace('.', '_')}_$nowMs",
            appName = appName.ifBlank { packageName },
            packageName = packageName,
            markdown = cleanMd,
            sourceRun = sourceRun,
            stage = AppKnowledgeStage.Verified,
            createdAt = nowMs,
            revises = prev?.id,
            display = appName.ifBlank { packageName },
        )
        current += created
        writeCatalog(current)
        writeGuideMarkdown(packageName, created.appName, cleanMd)
        created
    }

    fun clear() = synchronized(lock) {
        dir.listFiles()?.forEach { it.deleteRecursively() }
    }

    private fun readCatalog(): StoredAppKnowledgeCatalog {
        if (!indexFile.isFile) return StoredAppKnowledgeCatalog()
        val raw = runCatching { indexFile.readText(Charsets.UTF_8) }.getOrNull() ?: return StoredAppKnowledgeCatalog()
        val codec = storageCodec
        val decoded = if (codec != null && codec.isEncrypted(raw)) {
            runCatching { codec.decryptField(raw) }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: return StoredAppKnowledgeCatalog()
        } else {
            raw
        }
        return try {
            json.decodeFromString(StoredAppKnowledgeCatalog.serializer(), decoded)
        } catch (_: Throwable) {
            AtomicFiles.quarantine(indexFile, AtomicFiles.Quarantine.MoveBroken)
            StoredAppKnowledgeCatalog()
        }
    }

    private fun writeCatalog(drafts: List<AppKnowledgeDraft>) {
        dir.mkdirs()
        val stored = StoredAppKnowledgeCatalog(
            version = 1,
            drafts = drafts.map { d ->
                StoredAppKnowledgeDraft(
                    id = d.id,
                    appName = d.appName,
                    packageName = d.packageName,
                    markdown = d.markdown,
                    sourceRun = d.sourceRun,
                    stage = d.stage.name,
                    createdAt = d.createdAt,
                    trialOutcomes = d.trialOutcomes,
                    lesson = d.lesson,
                    revises = d.revises,
                    display = d.display,
                )
            },
        )
        val rawJson = json.encodeToString(stored)
        val codec = storageCodec
        val payload = if (encryptAtRest && codec != null) {
            runCatching { codec.encryptField(rawJson) }.getOrNull() ?: return
        } else {
            rawJson
        }
        AtomicFiles.write(
            target = indexFile,
            bytes = payload.toByteArray(Charsets.UTF_8),
            durable = true,
            move = AtomicFiles.Move.AtomicThenRename,
            fallback = AtomicFiles.Fallback.WriteDirect,
        )
    }

    private fun writeGuideMarkdown(packageName: String, appName: String, markdown: String) {
        val guidesDir = File(dir, "guides").apply { mkdirs() }
        val safePkg = LearnPrivacySanitizer.sanitizeFilenameSegment(packageName, fallback = "app", maxLen = 128)
        val file = File(guidesDir, "$safePkg.md")
        val content = buildString {
            appendLine("---")
            appendLine("app: $appName")
            appendLine("package: $packageName")
            appendLine("---")
            appendLine()
            appendLine(markdown.trim())
        }
        AtomicFiles.write(
            target = file,
            bytes = content.toByteArray(Charsets.UTF_8),
            durable = false,
            move = AtomicFiles.Move.AtomicThenRename,
            fallback = AtomicFiles.Fallback.WriteDirect,
        )
    }
}

/**
 * Unified local persistence facade for NOSIH's route replay store, screen transition maps,
 * and per-app operational guides under `filesDir/nosih/learn/`.
 */
class NosihRouteAndScreenMapStore(
    val rootDir: File,
    private val privacyGuardian: PrivacyGuardian? = null,
    storageCodec: EncryptedStorageCodec? = null,
    encryptAtRest: Boolean = true,
) {
    constructor(
        context: Context,
        privacyGuardian: PrivacyGuardian? = null,
        storageCodec: EncryptedStorageCodec? = null,
        encryptAtRest: Boolean = true,
    ) : this(
        rootDir = File(context.filesDir, "nosih/learn"),
        privacyGuardian = privacyGuardian,
        storageCodec = storageCodec,
        encryptAtRest = encryptAtRest,
    )

    val routes: NosihRouteStore = NosihRouteStore(
        dir = File(rootDir, "routes"),
        privacyGuardian = privacyGuardian,
        storageCodec = storageCodec,
        encryptAtRest = encryptAtRest,
    )

    val screenMaps: NosihScreenMapStore = NosihScreenMapStore(
        dir = File(rootDir, "screen_maps"),
        privacyGuardian = privacyGuardian,
        storageCodec = storageCodec,
        encryptAtRest = encryptAtRest,
    )

    val appKnowledge: NosihAppKnowledgeStore = NosihAppKnowledgeStore(
        dir = File(rootDir, "app_knowledge"),
        privacyGuardian = privacyGuardian,
        storageCodec = storageCodec,
        encryptAtRest = encryptAtRest,
    )

    /**
     * Records a sanitized route with automatic slot parameterization and updates
     * the corresponding app screen-transition map in one call.
     */
    fun saveParameterizedRoute(
        id: String,
        goal: String,
        packages: List<String>,
        steps: List<RouteStep>,
        title: String? = null,
        appVersions: Map<String, String> = emptyMap(),
        nowMs: Long = System.currentTimeMillis(),
    ): Route? {
        if (packages.any { !LearnPrivacySanitizer.isPackagePermitted(it, privacyGuardian) }) return null
        val (template, slotPair) = LearnPrivacySanitizer.parameterizeGoalAndSteps(goal, steps)
        val (slotCount, parameterizedSteps) = slotPair
        val candidate = Route(
            id = id,
            template = template,
            slots = slotCount,
            packages = packages.distinct(),
            appVersions = appVersions,
            steps = parameterizedSteps.take(MAX_ROUTE_STEPS),
            lastUsedMs = nowMs,
            title = title ?: goal.take(64),
        )
        val sanitized = LearnPrivacySanitizer.sanitizeRoute(candidate, privacyGuardian) ?: return null
        routes.putReplacing(sanitized)
        recordScreenTransitionsFromRoute(sanitized, nowMs)
        return sanitized
    }

    /**
     * Resolves a natural-language goal against stored routes and returns an instantiated
     * route ready for deterministic execution on NOSIH's hidden VirtualDisplay.
     */
    fun matchAndInstantiate(goal: String, packageHint: String? = null): Route? {
        val match = routes.findBestMatch(goal, packageHint) ?: return null
        return LearnPrivacySanitizer.instantiateRoute(match.route, match.extractedSlots)
    }

    private fun recordScreenTransitionsFromRoute(route: Route, nowMs: Long) {
        val byPackage = route.steps.groupBy { it.before.packageName ?: route.packages.firstOrNull().orEmpty() }
        for ((pkg, pkgSteps) in byPackage) {
            if (pkg.isBlank() || !LearnPrivacySanitizer.isPackagePermitted(pkg, privacyGuardian)) continue
            val nodes = LinkedHashMap<String, ScreenNode>()
            pkgSteps.forEachIndexed { idx, step ->
                val fromId = screenIdForAnchors(pkg, step.before, idx)
                val toId = screenIdForAnchors(pkg, step.after, idx + 1)
                val actionLabel = buildString {
                    append(step.tool)
                    val targetName = step.target?.name?.takeIf { it.isNotBlank() }
                    if (targetName != null) {
                        append(": ")
                        append(targetName)
                    }
                }
                val transition = Transition(
                    action = actionLabel,
                    target = step.target?.name?.takeIf { it.isNotBlank() },
                    effect = if (step.after.packageName != null && step.after.packageName != pkg) {
                        com.nosih.core.screen.map.TransitionEffect.LEFT_APP
                    } else {
                        com.nosih.core.screen.map.TransitionEffect.NAVIGATED
                    },
                    to = if (step.after.packageName == null || step.after.packageName == pkg) toId else null,
                    count = 1,
                )
                val existing = nodes[fromId]
                nodes[fromId] = if (existing == null) {
                    ScreenNode(
                        id = fromId,
                        app = pkg,
                        name = step.before.texts.firstOrNull().orEmpty(),
                        anchors = step.before.texts.filter { it.isNotBlank() }.groupingBy { it }.eachCount(),
                        transitions = mapOf(transition.key() to transition),
                        visits = 1,
                    )
                } else {
                    existing.copy(
                        transitions = existing.transitions + (transition.key() to transition),
                        visits = existing.visits + 1,
                    )
                }
                if (toId !in nodes && (step.after.packageName == null || step.after.packageName == pkg)) {
                    nodes[toId] = ScreenNode(
                        id = toId,
                        app = pkg,
                        name = step.after.texts.firstOrNull().orEmpty(),
                        anchors = step.after.texts.filter { it.isNotBlank() }.groupingBy { it }.eachCount(),
                        transitions = emptyMap(),
                        visits = 1,
                    )
                }
            }
            if (nodes.isNotEmpty()) {
                screenMaps.mergeFragment(pkg, ScreenGraph(app = pkg, nodes = nodes))
            }
        }
    }

    private fun screenIdForAnchors(pkg: String, anchors: Anchors, fallbackIndex: Int): String {
        val signature = anchors.texts.take(3).joinToString("|").ifBlank { "step_$fallbackIndex" }
        val hash = signature.hashCode().toUInt().toString(16)
        return "${pkg.substringAfterLast('.')}_$hash"
    }
}
