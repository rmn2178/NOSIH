package com.nosih.learn

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.nosih.core.assembly.knownToolNames
import com.nosih.core.learn.replay.Anchors
import com.nosih.core.learn.replay.Route
import com.nosih.core.learn.replay.RouteStep
import com.nosih.core.learn.replay.Selector
import com.nosih.core.learn.skills.PersonalSkill
import com.nosih.core.learn.skills.PersonalSkills
import com.nosih.core.learn.skills.SkillStatus
import com.nosih.core.learn.teach.TEACH_MAIN_DISPLAY
import com.nosih.core.learn.teach.TeachCodec
import com.nosih.core.learn.teach.TeachDraft
import com.nosih.core.learn.teach.TeachEventKind
import com.nosih.core.learn.teach.TeachKind
import com.nosih.core.learn.teach.TeachObservation
import com.nosih.core.learn.teach.TeachPending
import com.nosih.core.learn.teach.TeachPhase
import com.nosih.core.learn.teach.TeachPublish
import com.nosih.core.learn.teach.TeachRecovery
import com.nosih.core.learn.teach.TeachRoute
import com.nosih.core.learn.teach.TeachSession
import com.nosih.core.learn.teach.TeachSkill
import com.nosih.core.learn.teach.TeachStep
import com.nosih.core.learn.teach.TeachSummary
import com.nosih.core.learn.teach.TeachTrace
import com.nosih.core.learn.teach.TeachWatch
import com.nosih.core.learn.teach.teachGoalAccepted
import com.nosih.core.model.ChatModel
import com.nosih.core.workspace.AtomicFiles
import com.nosih.privacy.EncryptedStorageCodec
import com.nosih.privacy.PrivacyGuardian
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight user interaction captured during an active Teach-by-Demo session.
 * Password fields and sensitive text are redacted immediately before entering the session trace.
 */
data class RecordedUserAction(
    val kind: TeachEventKind,
    val packageName: String?,
    val windowTitle: String? = null,
    val className: String? = null,
    val nodeLabel: String? = null,
    val typedText: String? = null,
    val contentDescription: String? = null,
    val viewId: String? = null,
    val isPasswordField: Boolean = false,
    val bounds: List<Int> = emptyList(),
    val displayId: Int = TEACH_MAIN_DISPLAY,
    val atMs: Long = System.currentTimeMillis(),
)

/**
 * Result of stopping a Teach-by-Demo session and compiling the recorded human demonstration
 * into a redacted, slot-parameterized reusable [Route] and `SKILL.md` entry.
 */
data class CompiledTeachResult(
    val succeeded: Boolean,
    val sessionId: String,
    val route: Route? = null,
    val draftId: String? = null,
    val skill: PersonalSkill? = null,
    val crystallization: CrystallizationOutcome? = null,
    val message: String,
)

data class NosihTeachUiState(
    val session: TeachSession = TeachSession(id = "", goal = "", phase = TeachPhase.Idle),
    val targetPackage: String? = null,
    val isRecording: Boolean = false,
    val isPaused: Boolean = false,
    val stepCount: Int = 0,
    val redactedStepsCount: Int = 0,
    val lastCompiledRouteId: String? = null,
    val lastCompiledSkillName: String? = null,
)

enum class NosihTeachNoticeKind {
    INFO,
    PRIVACY_BLOCKED,
    COMPILED,
    CANCELLED,
    ERROR,
}

data class NosihTeachNotice(
    val kind: NosihTeachNoticeKind,
    val message: String,
    val atMs: Long = System.currentTimeMillis(),
)

/**
 * Atomic encrypted/redacted persistence for an in-progress [TeachSession] so cold starts
 * recover cleanly via [TeachRecovery.afterLoad].
 */
class NosihTeachFiles(
    private val file: File,
    private val storageCodec: EncryptedStorageCodec? = null,
    private val encryptAtRest: Boolean = true,
) {
    private val lock = Any()

    fun load(): TeachSession? = synchronized(lock) {
        if (!file.isFile) return null
        val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return null
        val codec = storageCodec
        val decoded = if (codec != null && codec.isEncrypted(raw)) {
            // Avoid quarantining valid encrypted session files during transient keystore failures.
            runCatching { codec.decryptField(raw) }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null
        } else {
            raw
        }
        return try {
            TeachCodec.decode(decoded)
        } catch (_: Throwable) {
            AtomicFiles.quarantine(file, AtomicFiles.Quarantine.MoveBroken)
            null
        }
    }

    fun save(session: TeachSession) {
        synchronized(lock) {
            file.parentFile?.mkdirs()
            val redacted = TeachTrace.redactStored(session)
            val encoded = TeachCodec.encode(redacted)
            val codec = storageCodec
            val payload = if (encryptAtRest && codec != null) {
                runCatching { codec.encryptField(encoded) }.getOrNull() ?: return
            } else {
                encoded
            }
            AtomicFiles.write(
                target = file,
                bytes = payload.toByteArray(Charsets.UTF_8),
                durable = true,
                move = AtomicFiles.Move.AtomicThenRename,
                fallback = AtomicFiles.Fallback.WriteDirect,
            )
        }
    }

    fun clear() = synchronized(lock) {
        if (file.exists()) {
            file.delete()
        }
    }
}

/**
 * Interactive "Teach NOSIH by Demonstration" session controller.
 * NOSIH Teach-by-Demonstration runtime binding recorded human UI taps/inputs directly to:
 * 1. [NosihRouteAndScreenMapStore] (redacted, slot-parameterized reusable routes + screen maps)
 * 2. [PersonalSkills] (`SKILL.md` entries ready for deterministic replay on the VirtualDisplay)
 * 3. Optional [SkillCrystallizationBridge] (AppSkillRegistry + Knowledge Graph + Night-LoRA JSONL)
 */
class NosihTeachRuntime(
    private val ownPackage: String,
    private val routeAndScreenMapStore: NosihRouteAndScreenMapStore,
    private val personalSkills: PersonalSkills,
    private val teachFiles: NosihTeachFiles,
    private val privacyGuardian: PrivacyGuardian? = null,
    private val crystallizationBridge: SkillCrystallizationBridge? = null,
    private val launcherPackagesProvider: () -> Set<String> = { emptySet() },
    private val browserPackagesProvider: () -> Set<String> = { emptySet() },
    private val appLabelProvider: (String) -> String = { pkg -> pkg.substringAfterLast('.') },
    private val clock: () -> Long = System::currentTimeMillis,
) {
    constructor(
        context: Context,
        routeAndScreenMapStore: NosihRouteAndScreenMapStore,
        personalSkills: PersonalSkills,
        privacyGuardian: PrivacyGuardian? = null,
        crystallizationBridge: SkillCrystallizationBridge? = null,
        storageCodec: EncryptedStorageCodec? = null,
    ) : this(
        ownPackage = context.packageName,
        routeAndScreenMapStore = routeAndScreenMapStore,
        personalSkills = personalSkills,
        teachFiles = NosihTeachFiles(
            file = File(context.filesDir, "nosih/learn/teach_session.json"),
            storageCodec = storageCodec,
        ),
        privacyGuardian = privacyGuardian,
        crystallizationBridge = crystallizationBridge,
        launcherPackagesProvider = { queryLauncherPackages(context.packageManager) },
        browserPackagesProvider = { queryBrowserPackages(context.packageManager) },
        appLabelProvider = { pkg -> resolveAppLabel(context.packageManager, pkg) },
    )

    private val lock = Any()
    private var currentTargetPackage: String? = null
    private val capturedBounds = LinkedHashMap<Int, List<Int>>()
    private val capturedSafeInputs = LinkedHashMap<Int, String>()

    private val _state = MutableStateFlow(NosihTeachUiState())
    val state: StateFlow<NosihTeachUiState> = _state.asStateFlow()

    private val _notices = MutableSharedFlow<NosihTeachNotice>(extraBufferCapacity = 16)
    val notices: SharedFlow<NosihTeachNotice> = _notices.asSharedFlow()

    val currentSession: TeachSession get() = _state.value.session
    val isBlockingBackgroundTasks: Boolean get() = _state.value.session.phase.blocksTasks()

    /**
     * Recovers an interrupted Teach-by-Demo session after process restart.
     */
    fun recover(): TeachSession = synchronized(lock) {
        val loaded = teachFiles.load() ?: return@synchronized idleSession()
        val recovered = TeachRecovery.afterLoad(loaded)
        val pendingDraft = TeachPending.find(personalSkills.drafts(), recovered.id)
        val synced = if (pendingDraft != null && recovered.draftId == null) {
            recovered.copy(draftId = pendingDraft.first)
        } else {
            recovered
        }
        if (synced.phase == TeachPhase.Idle) {
            teachFiles.clear()
        } else {
            teachFiles.save(synced)
        }
        publishState(synced)
        synced
    }

    /**
     * Offers a ready-to-record state before the user taps "Start Recording".
     */
    fun offer(goal: String, targetPackage: String? = null): Boolean = synchronized(lock) {
        val cleanGoal = goal.trim()
        if (!teachGoalAccepted(cleanGoal)) {
            emitNotice(NosihTeachNoticeKind.ERROR, "Describe the task goal before starting Teach-by-Demo.")
            return false
        }
        if (!LearnPrivacySanitizer.isPackagePermitted(targetPackage, privacyGuardian)) {
            emitNotice(
                NosihTeachNoticeKind.PRIVACY_BLOCKED,
                "Teaching is blocked for sensitive banking, UPI, or authenticator apps.",
            )
            return false
        }
        val session = TeachSession(
            id = newSessionId(),
            goal = LearnPrivacySanitizer.redactText(cleanGoal),
            phase = TeachPhase.Ready,
            updatedAt = clock(),
        )
        currentTargetPackage = targetPackage?.trim()?.takeIf { it.isNotEmpty() }
        capturedBounds.clear()
        capturedSafeInputs.clear()
        teachFiles.save(session)
        publishState(session)
        true
    }

    /**
     * Starts an interactive Teach-by-Demo recording session for [goal] and optional [targetPackage].
     */
    fun startTeaching(goal: String, targetPackage: String? = null): Boolean = synchronized(lock) {
        val cleanGoal = goal.trim()
        if (!teachGoalAccepted(cleanGoal)) {
            emitNotice(NosihTeachNoticeKind.ERROR, "Please provide a clear task goal to teach NOSIH.")
            return false
        }
        if (!LearnPrivacySanitizer.isPackagePermitted(targetPackage, privacyGuardian)) {
            emitNotice(
                NosihTeachNoticeKind.PRIVACY_BLOCKED,
                "Teaching is disabled for protected financial or authenticator apps.",
            )
            return false
        }
        if (LearnPrivacySanitizer.containsSecret(cleanGoal)) {
            emitNotice(
                NosihTeachNoticeKind.PRIVACY_BLOCKED,
                "Remove passwords, OTPs, PINs, or card numbers from the goal before recording.",
            )
            return false
        }

        val session = TeachSession(
            id = newSessionId(),
            goal = cleanGoal,
            phase = TeachPhase.Recording,
            steps = emptyList(),
            updatedAt = clock(),
        )
        currentTargetPackage = targetPackage?.trim()?.takeIf { it.isNotEmpty() }
        capturedBounds.clear()
        capturedSafeInputs.clear()
        teachFiles.save(session)
        publishState(session)
        emitNotice(NosihTeachNoticeKind.INFO, "Recording demonstration for: $cleanGoal")
        true
    }

    /**
     * Records a structured user UI interaction during an active recording session.
     */
    fun recordUserStep(action: RecordedUserAction): Boolean = synchronized(lock) {
        val current = _state.value.session
        if (!current.phase.collects()) return false

        val pkg = action.packageName ?: currentTargetPackage
        if (!LearnPrivacySanitizer.isPackagePermitted(pkg, privacyGuardian)) {
            emitNotice(
                NosihTeachNoticeKind.PRIVACY_BLOCKED,
                "Skipped step in protected package ($pkg) to protect private credentials.",
            )
            return false
        }

        val observation = TeachObservation(
            atMs = action.atMs,
            kind = action.kind,
            packageName = pkg,
            className = action.className,
            title = action.windowTitle,
            text = action.typedText ?: action.nodeLabel,
            description = action.contentDescription ?: action.nodeLabel,
            viewId = action.viewId,
            password = action.isPasswordField || LearnPrivacySanitizer.containsSecret(action.typedText),
            displayId = action.displayId,
        )
        val beforeCount = current.steps.size
        val reduced = TeachTrace.reduce(current, observation, ownPackage)
        if (reduced == current) return false

        val updatedStep = reduced.steps.lastOrNull()
        if (updatedStep != null) {
            if (action.bounds.size == 4) {
                capturedBounds[updatedStep.id] = action.bounds
            }
            val safeTyped = action.typedText?.trim()
            if (
                action.kind == TeachEventKind.Text &&
                !action.isPasswordField &&
                !safeTyped.isNullOrEmpty() &&
                !LearnPrivacySanitizer.containsSecret(safeTyped)
            ) {
                capturedSafeInputs[updatedStep.id] = safeTyped.take(80)
            }
        }

        val persisted = reduced.copy(updatedAt = clock())
        teachFiles.save(persisted)
        publishState(persisted)
        persisted.steps.size >= beforeCount
    }

    /**
     * Directly ingests a raw [TeachObservation] from Android Accessibility callbacks.
     */
    fun onAccessibilityObservation(observation: TeachObservation): Boolean = synchronized(lock) {
        val current = _state.value.session
        if (!current.phase.collects()) return false
        if (!LearnPrivacySanitizer.isPackagePermitted(observation.packageName, privacyGuardian)) {
            return false
        }
        val safeObservation = if (!observation.password && LearnPrivacySanitizer.containsSecret(observation.text)) {
            observation.copy(password = true)
        } else {
            observation
        }
        val reduced = TeachTrace.reduce(current, safeObservation, ownPackage)
        if (reduced == current) return false
        val persisted = reduced.copy(updatedAt = clock())
        teachFiles.save(persisted)
        publishState(persisted)
        true
    }

    fun pause(): Boolean = synchronized(lock) {
        val current = _state.value.session
        if (current.phase != TeachPhase.Recording) return false
        val paused = current.copy(phase = TeachPhase.Paused, updatedAt = clock())
        teachFiles.save(paused)
        publishState(paused)
        true
    }

    fun resume(): Boolean = synchronized(lock) {
        val current = _state.value.session
        if (current.phase != TeachPhase.Paused && current.phase != TeachPhase.Ready) return false
        val resumed = current.copy(phase = TeachPhase.Recording, updatedAt = clock())
        teachFiles.save(resumed)
        publishState(resumed)
        true
    }

    fun onControlVisibilityChanged(controlVisible: Boolean) {
        synchronized(lock) {
            if (TeachWatch.allowsCollecting(controlVisible)) return
            val current = _state.value.session
            val nextPhase = TeachWatch.afterControlLost(current.phase)
            if (nextPhase != current.phase) {
                val next = current.copy(phase = nextPhase, updatedAt = clock())
                teachFiles.save(next)
                publishState(next)
            }
        }
    }

    fun removeStep(stepId: Int): Boolean = synchronized(lock) {
        val current = _state.value.session
        if (current.steps.none { it.id == stepId }) return false
        val next = TeachTrace.remove(current, stepId).copy(updatedAt = clock())
        capturedBounds.remove(stepId)
        capturedSafeInputs.remove(stepId)
        teachFiles.save(next)
        publishState(next)
        true
    }

    fun annotateStep(stepId: Int, correction: String?, explanation: String?): Boolean = synchronized(lock) {
        val current = _state.value.session
        return when (val edit = TeachTrace.annotate(current, stepId, correction, explanation)) {
            is com.nosih.core.learn.teach.TeachEdit.Ok -> {
                val next = edit.session.copy(updatedAt = clock())
                teachFiles.save(next)
                publishState(next)
                true
            }
            else -> false
        }
    }

    /**
     * Stops the current demonstration and compiles recorded human actions into:
     * 1. A redacted, slot-parameterized reusable [Route] stored in [NosihRouteAndScreenMapStore]
     * 2. A `SKILL.md` entry in [PersonalSkills] (auto-approved if [autoApproveSkill] is true)
     * 3. Optional KG + AppSkillRegistry + Night-LoRA trajectory export via [SkillCrystallizationBridge]
     */
    suspend fun stopAndCompileRoute(
        model: ChatModel? = null,
        autoApproveSkill: Boolean = true,
    ): CompiledTeachResult {
        val snapshot: TeachSession
        val targetPkg: String?
        val boundsCopy: Map<Int, List<Int>>
        val safeInputsCopy: Map<Int, String>
        synchronized(lock) {
            val current = _state.value.session
            if (current.phase == TeachPhase.Idle || current.id.isBlank()) {
                return CompiledTeachResult(
                    succeeded = false,
                    sessionId = "",
                    message = "No active Teach-by-Demo session to compile.",
                )
            }
            if (current.steps.isEmpty()) {
                return CompiledTeachResult(
                    succeeded = false,
                    sessionId = current.id,
                    message = "No user steps were recorded yet.",
                )
            }
            snapshot = current.copy(phase = TeachPhase.Drafting, updatedAt = clock())
            targetPkg = currentTargetPackage
            boundsCopy = LinkedHashMap(capturedBounds)
            safeInputsCopy = LinkedHashMap(capturedSafeInputs)
            teachFiles.save(snapshot)
            publishState(snapshot)
        }

        val folded = TeachRoute.fold(
            steps = snapshot.steps,
            launcherPackages = launcherPackagesProvider(),
            browserPackages = browserPackagesProvider(),
            label = appLabelProvider,
        )

        val compiledRouteSteps = compileRouteSteps(snapshot.steps, targetPkg, boundsCopy, safeInputsCopy)
        val packages = (
            listOfNotNull(targetPkg) +
                folded.apps.map { it.packageName } +
                snapshot.steps.mapNotNull { it.packageName }
            ).distinct().filter { LearnPrivacySanitizer.isPackagePermitted(it, privacyGuardian) }

        val savedRoute = if (compiledRouteSteps.isNotEmpty()) {
            routeAndScreenMapStore.saveParameterizedRoute(
                id = "teach_${snapshot.id.take(12)}",
                goal = snapshot.goal,
                packages = packages,
                steps = compiledRouteSteps,
                title = snapshot.goal.take(64),
                nowMs = clock(),
            )
        } else {
            null
        }

        val outcome = try {
            TeachSummary.run(
                current = { _state.value.session.id == snapshot.id && _state.value.session.phase == TeachPhase.Drafting },
                build = {
                    TeachDraft.draft(
                        session = snapshot,
                        route = folded,
                        model = model,
                        toolNames = knownToolNames(),
                        scriptTool = null,
                        runnableScripts = emptySet(),
                        nameTaken = { name -> personalSkills.get(name) != null },
                        nowMs = clock(),
                    ) ?: buildDeterministicFallbackDraft(snapshot, folded, packages)
                },
                store = { draftId, result ->
                    synchronized(lock) {
                        val live = _state.value.session
                        if (live.id != snapshot.id) return@synchronized false
                        TeachPublish.toPending(personalSkills, draftId, result.skill)
                        val reviewing = live.copy(
                            phase = TeachPhase.Reviewing,
                            draftId = draftId,
                            byModel = result.byModel,
                            updatedAt = clock(),
                        )
                        teachFiles.save(reviewing)
                        publishState(
                            session = reviewing,
                            lastRouteId = savedRoute?.id ?: _state.value.lastCompiledRouteId,
                        )
                        true
                    }
                },
                newId = { "teach_draft_${snapshot.id.take(10)}" },
            )
        } catch (ce: CancellationException) {
            synchronized(lock) {
                val live = _state.value.session
                if (live.id == snapshot.id && live.phase == TeachPhase.Drafting) {
                    val interrupted = live.copy(phase = TeachPhase.Interrupted, updatedAt = clock())
                    teachFiles.save(interrupted)
                    publishState(
                        session = interrupted,
                        lastRouteId = savedRoute?.id ?: _state.value.lastCompiledRouteId,
                    )
                }
            }
            throw ce
        }

        return when (outcome) {
            is TeachSummary.Outcome.Drafted -> {
                val finalSkill = if (autoApproveSkill) {
                    acceptDraft() ?: outcome.skill
                } else {
                    outcome.skill
                }
                val crystallization = if (autoApproveSkill && savedRoute != null) {
                    crystallizationBridge?.crystallizeTaughtRoute(
                        route = savedRoute,
                        skill = finalSkill,
                        targetPackage = packages.firstOrNull(),
                    )
                } else {
                    null
                }
                emitNotice(
                    NosihTeachNoticeKind.COMPILED,
                    "Compiled reusable route (${compiledRouteSteps.size} steps) and skill '${finalSkill.name}'.",
                )
                CompiledTeachResult(
                    succeeded = true,
                    sessionId = snapshot.id,
                    route = savedRoute,
                    draftId = outcome.draftId,
                    skill = finalSkill,
                    crystallization = crystallization,
                    message = "Saved reusable route and skill '${finalSkill.name}' for VirtualDisplay replay.",
                )
            }
            TeachSummary.Outcome.Failed -> {
                synchronized(lock) {
                    val live = _state.value.session
                    if (live.id == snapshot.id) {
                        val interrupted = live.copy(phase = TeachPhase.Interrupted, updatedAt = clock())
                        teachFiles.save(interrupted)
                        publishState(
                            session = interrupted,
                            lastRouteId = savedRoute?.id ?: _state.value.lastCompiledRouteId,
                        )
                    }
                }
                emitNotice(NosihTeachNoticeKind.ERROR, "Could not compile a reusable skill from this trace.")
                CompiledTeachResult(
                    succeeded = savedRoute != null,
                    sessionId = snapshot.id,
                    route = savedRoute,
                    message = if (savedRoute != null) {
                        "Saved reusable route, but skill draft generation failed."
                    } else {
                        "Failed to compile demonstration into a route or skill."
                    },
                )
            }
            TeachSummary.Outcome.Abandoned -> {
                CompiledTeachResult(
                    succeeded = false,
                    sessionId = snapshot.id,
                    message = "Demonstration was cancelled before compilation completed.",
                )
            }
        }
    }

    /**
     * Approves the pending drafted `SKILL.md` from the current Teach-by-Demo session.
     */
    fun acceptDraft(editedMarkdown: String? = null): PersonalSkill? = synchronized(lock) {
        val current = _state.value.session
        val draftId = current.draftId ?: return null
        val approved = personalSkills.approve(draftId, editedMarkdown) ?: return null
        val saved = current.copy(
            phase = TeachPhase.Saved,
            acceptedName = approved.name,
            updatedAt = clock(),
        )
        teachFiles.clear()
        publishState(saved, lastSkillName = approved.name)
        approved
    }

    /**
     * Cancels and discards the current Teach-by-Demo session and any unapproved pending draft.
     */
    fun cancel(reason: String? = null) = synchronized(lock) {
        val current = _state.value.session
        current.draftId?.let { personalSkills.reject(it) }
        currentTargetPackage = null
        capturedBounds.clear()
        capturedSafeInputs.clear()
        teachFiles.clear()
        publishState(idleSession())
        emitNotice(
            NosihTeachNoticeKind.CANCELLED,
            reason ?: "Teach-by-Demo session cancelled.",
        )
    }

    private fun compileRouteSteps(
        steps: List<TeachStep>,
        fallbackPackage: String?,
        boundsMap: Map<Int, List<Int>>,
        safeInputs: Map<Int, String>,
    ): List<RouteStep> {
        val out = ArrayList<RouteStep>(steps.size)
        val actionable = steps.filter { it.kind != TeachKind.Window }
        actionable.forEachIndexed { idx, step ->
            val pkg = step.packageName ?: fallbackPackage
            if (!LearnPrivacySanitizer.isPackagePermitted(pkg, privacyGuardian)) return@forEachIndexed
            val nextStep = actionable.getOrNull(idx + 1)
            val label = step.correction?.takeIf { it.isNotBlank() }
                ?: step.nodeName?.takeIf { it.isNotBlank() }
                ?: step.viewId?.takeIf { it.isNotBlank() }
                ?: ""

            val (toolName, argsJson) = when (step.kind) {
                TeachKind.Click -> "tap" to """{"target":"${escapeJson(label)}"}"""
                TeachKind.LongClick -> "long_press" to """{"target":"${escapeJson(label)}"}"""
                TeachKind.Type -> {
                    val typed = if (step.sensitiveOmitted) "{0}" else (safeInputs[step.id] ?: "{0}")
                    "type_text" to """{"target":"${escapeJson(label)}","text":"${escapeJson(typed)}"}"""
                }
                TeachKind.Scroll -> "scroll" to """{"direction":"down"}"""
                TeachKind.Window -> "open_app" to """{"package":"${escapeJson(pkg.orEmpty())}"}"""
            }

            val selector = if (label.isNotBlank() || !step.viewId.isNullOrBlank()) {
                Selector(
                    role = when (step.kind) {
                        TeachKind.Type -> "input"
                        TeachKind.Scroll -> "scrollable"
                        else -> "button"
                    },
                    name = LearnPrivacySanitizer.redactText(label),
                    resourceId = step.viewId,
                    bounds = boundsMap[step.id] ?: listOf(0, 0, 0, 0),
                    ordinal = 0,
                    uniqueAtRecord = !step.insufficient,
                )
            } else {
                null
            }

            val beforeAnchors = Anchors(
                packageName = pkg,
                texts = listOfNotNull(step.window, step.nodeName).filter { it.isNotBlank() }.take(3),
            )
            val afterAnchors = Anchors(
                packageName = nextStep?.packageName ?: pkg,
                texts = listOfNotNull(nextStep?.window, nextStep?.nodeName).filter { it.isNotBlank() }.take(3),
            )

            out += RouteStep(
                tool = toolName,
                argsJson = argsJson,
                target = selector,
                before = beforeAnchors,
                after = afterAnchors,
            )
        }
        return out
    }

    private fun buildDeterministicFallbackDraft(
        session: TeachSession,
        route: TeachRoute,
        packages: List<String>,
    ): TeachDraft.Result {
        val slug = slugifySkillName(session.goal, session.id)
        val md = buildString {
            appendLine("---")
            appendLine("name: $slug")
            appendLine("description: Demonstrated workflow for ${session.goal.replace('\n', ' ')}")
            appendLine("source: ${TeachSkill.SOURCE}")
            appendLine("learned_from: ${TeachSkill.PREFIX}${session.id}")
            if (packages.isNotEmpty()) {
                appendLine("apps: [${packages.joinToString(", ") { "\"$it\"" }}]")
            }
            appendLine("---")
            appendLine()
            appendLine("# ${session.goal}")
            appendLine()
            appendLine("## Steps")
            route.steps.forEachIndexed { idx, step ->
                appendLine("${idx + 1}. ${step.text}")
            }
            appendLine()
            appendLine("## Safety Notes")
            appendLine("- ${TeachSkill.STOP_IF_UNMATCHED}")
            appendLine("- Replay on the hidden VirtualDisplay and request takeover before any payment, send, or irreversible commit.")
        }
        return TeachDraft.Result(
            skill = PersonalSkill(
                name = slug,
                markdown = md,
                status = SkillStatus.pending,
                learnedFrom = TeachSkill.PREFIX + session.id,
                replacesDraftOf = null,
                createdAt = clock(),
                outcomes = emptyList(),
                source = TeachSkill.SOURCE,
            ),
            byModel = false,
        )
    }

    private fun publishState(
        session: TeachSession,
        lastRouteId: String? = _state.value.lastCompiledRouteId,
        lastSkillName: String? = _state.value.lastCompiledSkillName,
    ) {
        _state.value = NosihTeachUiState(
            session = session,
            targetPackage = currentTargetPackage,
            isRecording = session.phase == TeachPhase.Recording,
            isPaused = session.phase == TeachPhase.Paused,
            stepCount = session.steps.size,
            redactedStepsCount = session.steps.count { it.sensitiveOmitted },
            lastCompiledRouteId = lastRouteId,
            lastCompiledSkillName = lastSkillName ?: session.acceptedName,
        )
    }

    private fun emitNotice(kind: NosihTeachNoticeKind, message: String) {
        _notices.tryEmit(NosihTeachNotice(kind = kind, message = message, atMs = clock()))
    }

    private fun idleSession(): TeachSession = TeachSession(id = "", goal = "", phase = TeachPhase.Idle)

    private fun newSessionId(): String = UUID.randomUUID().toString().replace("-", "")

    private fun slugifySkillName(goal: String, sessionId: String): String {
        val base = goal.lowercase(Locale.US)
            .replace(NON_ALNUM_REGEX, "-")
            .trim('-')
            .take(36)
        val candidate = if (base.length >= 3) "demo-$base" else "demo-${sessionId.take(8)}"
        return if (personalSkills.get(candidate) == null) candidate else "$candidate-${sessionId.take(4)}"
    }

    private fun escapeJson(value: String): String =
        LearnPrivacySanitizer.escapeJsonString(value)

    companion object {
        private val NON_ALNUM_REGEX = Regex("""[^a-z0-9]+""")

        private fun queryLauncherPackages(pm: PackageManager): Set<String> {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            return runCatching {
                pm.queryIntentActivities(intent, 0)
                    .mapNotNull { it.activityInfo?.packageName }
                    .toSet()
            }.getOrDefault(emptySet())
        }

        private fun queryBrowserPackages(pm: PackageManager): Set<String> {
            val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://example.com"))
            return runCatching {
                pm.queryIntentActivities(intent, 0)
                    .mapNotNull { it.activityInfo?.packageName }
                    .toSet()
            }.getOrDefault(emptySet())
        }

        private fun resolveAppLabel(pm: PackageManager, packageName: String): String =
            runCatching {
                val info = pm.getApplicationInfo(packageName, 0)
                pm.getApplicationLabel(info).toString()
            }.getOrDefault(packageName.substringAfterLast('.'))
    }
}
