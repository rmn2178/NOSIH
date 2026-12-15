/**
 * Jetpack Compose 6-tab NOSIH Intelligence and Agentic Hub covering Telemetry, Agent, Knowledge Graph, Evolution, Privacy, and Control.
 */
package com.nosih.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nosih.NosihRuntime
import com.nosih.core.action.ConfirmChoice
import com.nosih.core.tool.HandBackOutcome
import com.nosih.takeover.ExecutionSafetyMode
import com.nosih.takeover.NosihTakeoverActivity
import com.nosih.takeover.PendingInteraction
import com.nosih.taskengine.NosihTaskPhase
import com.nosih.vdisplay.NosihAgentPipOverlay
import com.nosih.vdisplay.NosihPipMode
import com.nosih.vdisplay.NosihPipUiState
import com.nosih.agent.AutonomyMode
import com.nosih.agent.PersonalBriefing
import com.nosih.benchmark.BenchmarkReport
import com.nosih.compute.AcceleratorPreference
import com.nosih.compute.ComputeDecision
import com.nosih.compute.KvCacheQuantType
import com.nosih.mft.NosihFineTuner
import com.nosih.context.ContextSnapshot
import com.nosih.diagnostics.CheckStatus
import com.nosih.diagnostics.SelfCheckReport
import com.nosih.evolution.ConsolidationDiff
import com.nosih.evolution.EvolutionRunRecord
import com.nosih.evolution.LearningHistorySummary
import com.nosih.evolution.NightTriggerCondition
import com.nosih.evolution.StyleComparisonReport
import com.nosih.kg.KgEdgeView
import com.nosih.kg.KgNode
import com.nosih.kg.KgStats
import com.nosih.llm.LocalModelEntry
import com.nosih.llm.LoraAdapterSnapshot
import com.nosih.llm.SpecializedModelSlotStatus
import com.nosih.privacy.AppAccessRule
import com.nosih.privacy.NosihOperatingMode
import com.nosih.privacy.PrivacyAuditSummary
import com.nosih.privacy.SecurityControlStatus
import com.nosih.sensor.SensorContextSnapshot
import com.nosih.vision.DocumentIntelligenceResult
import com.nosih.skills.AppSkill
import com.nosih.voice.VoiceAccessibilityBridge
import com.nosih.app.AppGraph
import com.nosih.chat.ChatDb
import com.nosih.ui.theme.MonoStyle
import com.nosih.ui.theme.NosihNeuralHalo
import com.nosih.ui.theme.NosihNeuralPulseDot
import com.nosih.ui.theme.PuIcons
import com.nosih.ui.theme.nosihMetallicBorderBrush
import com.nosih.ui.theme.nosihMetallicCard
import com.nosih.ui.theme.pu
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException

private val HUB_TABS = listOf("Telemetry", "Agent", "KG", "Evolution", "Privacy", "Control")

private data class BuildersCupDemoItem(
    val number: Int,
    val title: String,
    val subtitle: String,
    val targetTab: Int,
)

private val BUILDERS_CUP_DEMOS = listOf(
    BuildersCupDemoItem(1, "Zero-Cloud Offline Chat & 3-Mode Guard", "Fully Offline default, explicit consent for Web / External API", 0),
    BuildersCupDemoItem(2, "Encrypted Personal Knowledge Graph", "AES-256-GCM summaries, 128-dim vectors, per-entity Forget", 2),
    BuildersCupDemoItem(3, "Heterogeneous NPU/GPU/CPU & SIMD Bench", "Snapdragon Hexagon-QNN/Vulkan/CPU offload + Q8_0 microbench", 0),
    BuildersCupDemoItem(4, "Camera & Document OCR-to-Memory", "On-device deadline extraction with Indian PII scrubbing", 1),
    BuildersCupDemoItem(5, "Multi-Step Agentic Workflows & Skills", "Reusable local chains + offline daily briefing & voice", 1),
    BuildersCupDemoItem(6, "Hidden VirtualDisplay & Human Takeover", "Background execution with RiskGuard UPI/payment confirmation", 5),
    BuildersCupDemoItem(7, "Teach Mode → Route & SKILL.md Compiler", "Record once on-screen, replay offline on hidden display", 5),
    BuildersCupDemoItem(8, "Night Evolution & LoRA Adapter Rollback", "Adaptive budgets, holdout validation, 1-tap NSL1 rollback", 3),
    BuildersCupDemoItem(9, "Encrypted .nosihbak Vault & Hard Wipe", "PBKDF2/AES-256-GCM backup, 8 security controls, SQLite VACUUM", 4),
    BuildersCupDemoItem(10, "Two-Device Personalized LoRA Comparison", "Persona A vs. Persona B divergence from identical frozen base", 3),
)

private data class DashboardSnapshot(
    val decision: ComputeDecision,
    val contextSnap: ContextSnapshot?,
    val kgStats: KgStats,
    val kgNodes: List<KgNode>,
    val expandedNodeEdges: List<KgEdgeView>?,
    val runs: List<EvolutionRunRecord>,
    val lastDiff: ConsolidationDiff?,
    val learningHistory: LearningHistorySummary?,
    val audit: PrivacyAuditSummary,
    val appRules: List<AppAccessRule>,
    val profileMap: Map<String, String>,
    val skills: List<AppSkill>,
    val models: List<LocalModelEntry>,
    val ecosystemSlots: List<SpecializedModelSlotStatus>,
    val adapterSnapshots: List<LoraAdapterSnapshot>,
    val securityControls: List<SecurityControlStatus>,
    val sensorSnap: SensorContextSnapshot?,
    val vdisplayActive: Boolean,
    val taughtRoutes: List<TaughtRouteSummary>,
    val crystallizedSkillCount: Int,
    val nightLoraTrajectoryCount: Int,
    val backupsCount: Int,
    val latestBackupName: String?,
    val latestBackupSizeKb: Long,
    val latestBackupAtMs: Long?,
)

private inline fun <T> runCatchingCancellable(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (t: Throwable) {
    Result.failure(t)
}

/**
 * NOSIH 6-Tab Intelligence & Agentic Hub:
 *  - Tab 0 (Telemetry): Live NPU/GPU/CPU Telemetry HUD, Context Intelligence snapshot, manual actions.
 *  - Tab 1 (Agent): Ask/Autonomous mode, Multi-Step Workflows, Built-in/Learned App Skills,
 *                   Model & LoRA Snapshot Rollback, Offline Daily Briefing, Voice/Multilingual, 12-Point Self-Check.
 *  - Tab 2 (KG): Interactive search, AES-256-GCM decrypted node summaries, edge inspector, per-node Forget.
 *  - Tab 3 (Evolution): Before/After Consolidation Diffs, holdout validation / rollback badges, run audit history.
 *  - Tab 4 (Privacy): Per-App Permission Matrix, Encrypted Profile Vault editor, Builders Cup Benchmarks, Hard Wipe + VACUUM.
 *  - Tab 5 (Control): Multi-task VirtualDisplay coordinator, human takeover queue, Teach Mode, proactive triage & backups.
 */
@Composable
fun NosihDashboardScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = pu
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val localOnly by NosihRuntime.localOnlyMode.collectAsState()
    val operatingMode by NosihRuntime.privacyGuardian.operatingMode.collectAsState()
    val allSensorsAndAgentsPaused by NosihRuntime.privacyGuardian.allSensorsAndAgentsPaused.collectAsState()
    val memoryAccessEnabled by NosihRuntime.privacyGuardian.memoryAccessEnabled.collectAsState()
    val nightPolicy by NosihRuntime.evolutionEngine.schedulePolicy.collectAsState()
    val allSensorsPaused by NosihRuntime.sensorEngine.allSensorsPaused.collectAsState()
    val globalAgentsPaused by NosihRuntime.taskCoordinator.globalPaused.collectAsState()
    val globalKillActive = allSensorsAndAgentsPaused || (allSensorsPaused && globalAgentsPaused)
    val sensorBanner by NosihRuntime.sensorEngine.activeSensorBanner.collectAsState()
    val sensorSnapState by NosihRuntime.sensorEngine.latestSnapshot.collectAsState()
    val hud by NosihRuntime.orchestrator.hudState.collectAsState()
    val execPlan by NosihRuntime.orchestrator.latestExecutionPlan.collectAsState()
    val accelPref by NosihRuntime.orchestrator.acceleratorPreference.collectAsState()
    val kvQuant by NosihRuntime.orchestrator.kvCacheQuant.collectAsState()
    val adpfSnap by NosihRuntime.adpfBridge.adpfState.collectAsState()
    var lastMicrobenchSummary by remember { mutableStateOf<String?>(null) }
    val autonomyMode by NosihRuntime.actionPolicy.mode.collectAsState()
    val workflows by NosihRuntime.multiStepEngine.templates.collectAsState()
    val activeWorkflowRun by NosihRuntime.multiStepEngine.activeRun.collectAsState()
    val selectedLang by NosihRuntime.voiceBridge.selectedLanguage.collectAsState()
    val seniorMode by NosihRuntime.voiceBridge.seniorAccessibleMode.collectAsState()
    val voiceReplies by NosihRuntime.voiceBridge.voiceRepliesEnabled.collectAsState()
    val floatingPipVisible by NosihRuntime.floatingPipVisible.collectAsState()
    val pocketGuardEnabled by NosihRuntime.pocketGuardEnabled.collectAsState()
    val safetyMode by NosihRuntime.humanTakeoverController.safetyMode.collectAsState()
    val pendingInteraction by NosihRuntime.humanTakeoverController.pendingInteraction.collectAsState()
    val coordinatorTasks by NosihRuntime.taskCoordinator.tasks.collectAsState()
    val activeCoordTask by NosihRuntime.taskCoordinator.activeTask.collectAsState()
    val scheduledTriggers by NosihRuntime.triggerRuntime.triggers.collectAsState()
    val teachState by NosihRuntime.teachRuntime.state.collectAsState()
    var vdisplayActive by remember { mutableStateOf(NosihRuntime.lazyVirtualDisplay.isCreated) }
    var pipExpanded by remember { mutableStateOf(false) }
    var pipMinimized by remember { mutableStateOf(false) }
    var backupStatusText by remember { mutableStateOf("Local AES-256-GCM vault ready (zero cloud).") }
    var backupBusy by remember { mutableStateOf(false) }
    var taughtRoutes by remember { mutableStateOf<List<TaughtRouteSummary>>(emptyList()) }
    var crystallizedSkillCount by remember { mutableIntStateOf(0) }
    var nightLoraTrajectoryCount by remember { mutableIntStateOf(0) }
    var backupsCount by remember { mutableIntStateOf(0) }
    var latestBackupName by remember { mutableStateOf<String?>(null) }
    var latestBackupSizeKb by remember { mutableStateOf(0L) }
    var latestBackupAtMs by remember { mutableStateOf<Long?>(null) }

    var selectedTab by remember { mutableIntStateOf(0) }
    var decision by remember { mutableStateOf<ComputeDecision?>(null) }
    var contextSnap by remember { mutableStateOf<ContextSnapshot?>(null) }
    var kgStats by remember { mutableStateOf<KgStats?>(null) }
    var kgQuery by remember { mutableStateOf("") }
    var kgNodes by remember { mutableStateOf<List<KgNode>>(emptyList()) }
    var expandedNodeId by remember { mutableStateOf<Long?>(null) }
    var expandedNodeEdges by remember { mutableStateOf<List<KgEdgeView>>(emptyList()) }
    var runs by remember { mutableStateOf<List<EvolutionRunRecord>>(emptyList()) }
    var lastDiff by remember { mutableStateOf<ConsolidationDiff?>(null) }
    var audit by remember { mutableStateOf<PrivacyAuditSummary?>(null) }
    var appRules by remember { mutableStateOf<List<AppAccessRule>>(emptyList()) }
    var profileMap by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var newProfileKey by remember { mutableStateOf("") }
    var newProfileVal by remember { mutableStateOf("") }
    var newRulePkg by remember { mutableStateOf("") }
    var lastBenchmark by remember { mutableStateOf<BenchmarkReport?>(null) }
    var skills by remember { mutableStateOf<List<AppSkill>>(emptyList()) }
    var models by remember { mutableStateOf<List<LocalModelEntry>>(emptyList()) }
    var ecosystemSlots by remember { mutableStateOf<List<SpecializedModelSlotStatus>>(emptyList()) }
    var adapterSnapshots by remember { mutableStateOf<List<LoraAdapterSnapshot>>(emptyList()) }
    var learningHistory by remember { mutableStateOf<LearningHistorySummary?>(null) }
    var styleReport by remember { mutableStateOf<StyleComparisonReport?>(null) }
    var lastDocIntel by remember { mutableStateOf<DocumentIntelligenceResult?>(null) }
    var sensorSnap by remember { mutableStateOf<SensorContextSnapshot?>(null) }
    var selfCheck by remember { mutableStateOf<SelfCheckReport?>(null) }
    var briefing by remember { mutableStateOf<PersonalBriefing?>(null) }
    var securityControls by remember { mutableStateOf<List<SecurityControlStatus>>(emptyList()) }
    var pendingExternalApiConsent by remember { mutableStateOf(false) }
    var showBuildersCupWalkthrough by remember { mutableStateOf(false) }
    var confirmWipe by remember { mutableStateOf(false) }
    var busyMessage by remember { mutableStateOf<String?>(null) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    suspend fun refresh(query: String = kgQuery) {
        if (!NosihRuntime.isReady) return
        val currentExpandedId = expandedNodeId
        val snap = withContext(Dispatchers.IO) {
            val dec = NosihRuntime.orchestrator.evaluate(localOnly = localOnly)
            val ctxSnap = runCatchingCancellable { NosihRuntime.contextEngine.captureSnapshot() }.getOrNull()
            val stats = NosihRuntime.knowledgeGraph.stats()
            val nodes = if (query.isBlank()) {
                NosihRuntime.knowledgeGraph.listAllNodes(limit = 40)
            } else {
                NosihRuntime.knowledgeGraph.searchNodes(query, limit = 40)
            }
            val edges = currentExpandedId?.let { id -> NosihRuntime.knowledgeGraph.edgesForNode(id) }
            val recentRuns = NosihRuntime.evolutionEngine.recentRuns(limit = 12)
            val diff = NosihRuntime.evolutionEngine.lastDiff
            val history = runCatchingCancellable { NosihRuntime.evolutionEngine.learningHistorySummary(limit = 12) }.getOrNull()
            val auditSnap = NosihRuntime.privacyGuardian.auditSummary(localOnlyEnforced = localOnly)
            val rules = NosihRuntime.privacyGuardian.listAppRules()
            val profile = NosihRuntime.privacyGuardian.readAllDecryptedProfile()
            val allSkills = NosihRuntime.skillRegistry.listAll()
            val installedModels = NosihRuntime.modelRegistry.listInstalledModels()
            val slots = runCatchingCancellable { NosihRuntime.modelRegistry.inspectEcosystemStatus() }.getOrDefault(emptyList())
            val snapshots = NosihRuntime.modelRegistry.listAdapterSnapshots()
            val controls = runCatchingCancellable {
                NosihRuntime.privacyGuardian.securityControlsAudit(
                    adapterSnapshotCount = snapshots.size,
                    financialConfirmationEnabled = true,
                )
            }.getOrDefault(emptyList())
            val sSnap = runCatchingCancellable { NosihRuntime.sensorEngine.latestSnapshot.value }.getOrNull()
            val vdActive = NosihRuntime.lazyVirtualDisplay.isCreated
            val routes = runCatchingCancellable {
                NosihRuntime.routeAndScreenMapStore.routes.all().map { r ->
                    TaughtRouteSummary(
                        id = r.id,
                        title = r.title?.takeIf { it.isNotBlank() } ?: r.template,
                        packageName = r.packages.firstOrNull().orEmpty(),
                        stepCount = r.steps.size,
                        replaySuccesses = r.successes,
                        slotCount = r.slots,
                        disabled = r.disabled,
                    )
                }
            }.getOrDefault(emptyList())
            val skillCount = runCatchingCancellable {
                NosihRuntime.skillCrystallizationBridge.personalSkillStore.list().size
            }.getOrDefault(0)
            val trajCount = runCatchingCancellable {
                NosihRuntime.skillCrystallizationBridge.countLoraTrajectories()
            }.getOrDefault(0)
            val localBackups = runCatchingCancellable { NosihRuntime.backupEngine.listLocalBackups() }.getOrDefault(emptyList())
            DashboardSnapshot(
                decision = dec,
                contextSnap = ctxSnap,
                kgStats = stats,
                kgNodes = nodes,
                expandedNodeEdges = edges,
                runs = recentRuns,
                lastDiff = diff,
                learningHistory = history,
                audit = auditSnap,
                appRules = rules,
                profileMap = profile,
                skills = allSkills,
                models = installedModels,
                ecosystemSlots = slots,
                adapterSnapshots = snapshots,
                securityControls = controls,
                sensorSnap = sSnap,
                vdisplayActive = vdActive,
                taughtRoutes = routes,
                crystallizedSkillCount = skillCount,
                nightLoraTrajectoryCount = trajCount,
                backupsCount = localBackups.size,
                latestBackupName = localBackups.firstOrNull()?.name,
                latestBackupSizeKb = localBackups.firstOrNull()?.let { it.length() / 1024L } ?: 0L,
                latestBackupAtMs = localBackups.firstOrNull()?.lastModified(),
            )
        }
        decision = snap.decision
        contextSnap = snap.contextSnap
        kgStats = snap.kgStats
        kgNodes = snap.kgNodes
        snap.expandedNodeEdges?.let { expandedNodeEdges = it }
        runs = snap.runs
        lastDiff = snap.lastDiff
        learningHistory = snap.learningHistory
        audit = snap.audit
        appRules = snap.appRules
        profileMap = snap.profileMap
        skills = snap.skills
        models = snap.models
        ecosystemSlots = snap.ecosystemSlots
        adapterSnapshots = snap.adapterSnapshots
        securityControls = snap.securityControls
        sensorSnap = snap.sensorSnap
        vdisplayActive = snap.vdisplayActive
        taughtRoutes = snap.taughtRoutes
        crystallizedSkillCount = snap.crystallizedSkillCount
        nightLoraTrajectoryCount = snap.nightLoraTrajectoryCount
        backupsCount = snap.backupsCount
        latestBackupName = snap.latestBackupName
        latestBackupSizeKb = snap.latestBackupSizeKb
        latestBackupAtMs = snap.latestBackupAtMs
    }

    fun toggleGlobalKillSwitch(paused: Boolean) {
        NosihRuntime.privacyGuardian.setAllSensorsAndAgentsPaused(paused)
        NosihRuntime.sensorEngine.setAllSensorsPaused(paused)
        if (paused) {
            NosihRuntime.taskCoordinator.pauseAll("Paused by global kill switch")
            NosihRuntime.voiceBridge.stopSpeaking()
        } else {
            NosihRuntime.taskCoordinator.resumeAll()
        }
        NosihRuntime.evolutionEngine.setPauseAllLearning(paused)
        statusBanner = if (paused) {
            "Global Kill-Switch ENGAGED: all sensors, background agents, voice & night learning paused."
        } else {
            "Global Kill-Switch released: authorized sensors, agents & scheduled learning resumed."
        }
        scope.launch { refresh() }
    }

    LaunchedEffect(localOnly, operatingMode) { refresh() }

    Box(modifier.fillMaxSize().background(c.bg)) {
    Column(Modifier.fillMaxSize()) {
        // Obsidian Neural Hero Header bar
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .nosihMetallicCard(radius = 14.dp)
                    .clickable(role = Role.Button, onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(PuIcons.Back, contentDescription = "Back", tint = c.text, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(10.dp))
            NosihNeuralHalo(size = 40.dp, active = !globalKillActive)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("NOSIH Intelligence Hub", fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp, color = c.text)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    NosihNeuralPulseDot(
                        color = if (globalKillActive) c.danger else c.accent,
                        size = 5.5.dp,
                        active = !globalKillActive,
                    )
                    Text(
                        "${hud.activeAccelerator} · ${String.format(Locale.US, "%.1f°C", hud.tempCelsius)} · ${autonomyMode.name} · LoRA:${hud.activeLoraAdapter}",
                        style = MonoStyle,
                        fontSize = 11.sp,
                        color = c.textSub,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // 6-Tab Obsidian Neural Segmented Switcher
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(c.segmentBg)
                .border(1.dp, nosihMetallicBorderBrush(accentRim = false), RoundedCornerShape(16.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            HUB_TABS.forEachIndexed { idx, title ->
                val active = selectedTab == idx
                val tabShape = RoundedCornerShape(12.dp)
                Box(
                    Modifier
                        .weight(1f)
                        .clip(tabShape)
                        .background(if (active) c.segmentOn else Color.Transparent)
                        .then(
                            if (active) {
                                Modifier.border(1.dp, nosihMetallicBorderBrush(accentRim = true), tabShape)
                            } else {
                                Modifier
                            },
                        )
                        .clickable { selectedTab = idx }
                        .padding(vertical = 8.dp, horizontal = 3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = title,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) c.accentText else c.textSub,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        busyMessage?.let { BannerRow(it, isAccent = true) }
        statusBanner?.let { BannerRow(it, isAccent = false) }

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (selectedTab) {
                // =========================================================================
                // TAB 0: LIVE TELEMETRY, CONTEXT INTELLIGENCE & ACTIONS
                // =========================================================================
                0 -> {
                    item {
                        NosihCard(title = "Adaptive Compute Orchestrator") {
                            val d = decision
                            MetricRow("Active Tier", d?.tier?.displayName ?: "Probing...")
                            MetricRow("Accelerator", hud.activeAccelerator)
                            MetricRow("SoC Hardware", hud.socModel)
                            MetricRow(
                                "Power & Thermal",
                                "${hud.batteryPercent}% (${if (hud.isCharging) "Charging" else "Battery"}) · ${String.format(Locale.US, "%.1f°C", hud.tempCelsius)}",
                            )
                            MetricRow("Memory Headroom", "${hud.availableRamMb} MB free / ${hud.totalRamMb} MB total")
                            MetricRow(
                                "Live Native Speed",
                                if (hud.tokensPerSec > 0.0) {
                                    "${String.format(Locale.US, "%.1f tok/s", hud.tokensPerSec)} (TTFT ${String.format(Locale.US, "%.0f ms", hud.lastTtftMs)})"
                                } else {
                                    "Ready (${hud.engineLabel})"
                                },
                            )
                            MetricRow("Flagship Local LLM", "${hud.activeModelProfile} (${hud.moeActiveParamsLabel})")
                            MetricRow("Context & Headroom", "${hud.contextWindowLimit / 1000}k optimal · ${hud.ramHeadroomStatus}")
                            MetricRow("Active LoRA Adapter", hud.activeLoraAdapter)
                            if (d != null) {
                                Spacer(Modifier.height(4.dp))
                                Text(d.reason, fontSize = 12.sp, color = c.textSub)
                            }
                        }
                    }

                    item {
                        val selectedModeKey = when (accelPref) {
                            AcceleratorPreference.AUTO_HETEROGENEOUS -> "AUTO"
                            AcceleratorPreference.NPU_PRIORITY -> "NPU"
                            AcceleratorPreference.GPU_PRIORITY -> "GPU"
                            AcceleratorPreference.BIG_CORE_CPU -> "CPU"
                            AcceleratorPreference.ULTRA_ECO -> "ECO"
                        }
                        val selectedKvKey = when (kvQuant) {
                            KvCacheQuantType.FP16 -> "FP16"
                            KvCacheQuantType.Q8_0 -> "Q8_0"
                            KvCacheQuantType.Q4_0 -> "Q4_0"
                        }
                        val topo = NosihRuntime.orchestrator.cpuTopology
                        val npuProbe = NosihRuntime.orchestrator.npuProbe
                        val baseHeadroom = adpfSnap.thermalHeadroom10s?.let { h ->
                            val tag = when {
                                h >= 0.90f -> "Throttling Near"
                                h >= 0.75f -> "Warm"
                                else -> "Nominal"
                            }
                            "$tag (${String.format(Locale.US, "%.2f", h)})"
                        } ?: "Nominal (${String.format(Locale.US, "%.1f°C", hud.tempCelsius)})"
                        val soakParts = buildList {
                            add(baseHeadroom)
                            if (adpfSnap.bypassChargingActive) add("Bypass Charging")
                            if (adpfSnap.soakTier != com.nosih.taskengine.SustainedSoakTier.NOMINAL) {
                                add(adpfSnap.soakTier.displayName)
                            }
                            if (kotlin.math.abs(adpfSnap.thermalSlopeCPerMin) >= 0.05f) {
                                add(String.format(Locale.US, "%+.2f°C/m", adpfSnap.thermalSlopeCPerMin))
                            }
                        }
                        val headroomText = soakParts.joinToString(" · ")
                        val prefixRatePct = (NosihRuntime.localLlmClient.prefixCacheHitRate * 100.0).toInt().coerceIn(0, 100)
                        NosihComputeOptimizationCard(
                            state = HeterogeneousComputeUiState(
                                socLabel = hud.socModel,
                                npuLabel = npuProbe.htpArchLabel,
                                gpuLabel = hud.activeAccelerator,
                                cpuBigCoresLabel = "${topo.primeCoreIds.size}P+${topo.performanceCoreIds.size}B / ${topo.totalCores}c",
                                selectedMode = selectedModeKey,
                                selectedKvQuant = selectedKvKey,
                                prefillBackend = execPlan.prefillBackend,
                                decodeBackend = execPlan.decodeBackend,
                                npuPercent = execPlan.npuOffloadRatioPercent,
                                gpuPercent = execPlan.gpuOffloadRatioPercent,
                                cpuPercent = execPlan.cpuOffloadRatioPercent,
                                gpuOffloadLayers = execPlan.gpuOffloadLayers,
                                totalLayers = execPlan.totalModelLayers,
                                kvCacheRamMb = execPlan.kvCacheRamMb,
                                kvSavingsPercent = execPlan.kvCacheQuant.ramSavingsPercent,
                                prefixCacheHitRatePercent = prefixRatePct,
                                adpfHeadroomLabel = headroomText,
                                estimatedPrefillTps = execPlan.estimatedPrefillTokPerSec,
                                estimatedDecodeTps = execPlan.estimatedDecodeTokPerSec,
                                lastMicrobenchSummary = lastMicrobenchSummary,
                                busy = busyMessage != null,
                            ),
                            actions = object : HeterogeneousComputeActions {
                                override fun onSelectAcceleratorMode(mode: String) {
                                    val pref = when (mode) {
                                        "NPU" -> AcceleratorPreference.NPU_PRIORITY
                                        "GPU" -> AcceleratorPreference.GPU_PRIORITY
                                        "CPU" -> AcceleratorPreference.BIG_CORE_CPU
                                        "ECO" -> AcceleratorPreference.ULTRA_ECO
                                        else -> AcceleratorPreference.AUTO_HETEROGENEOUS
                                    }
                                    NosihRuntime.orchestrator.setAcceleratorPreference(pref)
                                    NosihRuntime.orchestrator.evaluate(localOnly = localOnly)
                                    statusBanner = "Heterogeneous accelerator mode set to ${pref.displayName}."
                                }
                                override fun onSelectKvQuant(quant: String) {
                                    val q = when (quant) {
                                        "FP16" -> KvCacheQuantType.FP16
                                        "Q4_0" -> KvCacheQuantType.Q4_0
                                        else -> KvCacheQuantType.Q8_0
                                    }
                                    NosihRuntime.orchestrator.setKvCacheQuant(q)
                                    NosihRuntime.orchestrator.evaluate(localOnly = localOnly)
                                    statusBanner = "KV-cache quantization set to ${q.label} (-${q.ramSavingsPercent}% RAM)."
                                }
                                override fun onRunNativeSimdMicrobench() {
                                    scope.launch {
                                        busyMessage = "Running native C++17 Q8_0 SIMD matvec micro-benchmark..."
                                        val summary = withContext(Dispatchers.Default) {
                                            runCatchingCancellable {
                                                val res = NosihFineTuner.runSimdGemmMicrobench(512, 200, true)
                                                "${res.simdBackend}: ${String.format(Locale.US, "%.1f", res.gflops)} GFLOPS · ${String.format(Locale.US, "%.1f", res.effectiveBandwidthGbPerSec)} GB/s · est ${String.format(Locale.US, "%.1f", res.estimatedMoeDecodeTokPerSec)} tok/s (${String.format(Locale.US, "%.1f", res.elapsedMs)} ms)"
                                            }.getOrElse { err ->
                                                "Native SIMD library not loaded on host: ${err.message ?: err.javaClass.simpleName}"
                                            }
                                        }
                                        lastMicrobenchSummary = summary
                                        statusBanner = summary
                                        busyMessage = null
                                    }
                                }
                            },
                        )
                    }

                    item {
                        NosihCard(title = "Full NOSIH Autonomous Agent Workspace") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Launch the full integrated NOSIH Engine workspace (hidden VirtualDisplay, headless CDP browser, Linux PRoot sandbox, offline Sherpa-ONNX voice, AI phone calls, floating capsule, MiniApps, MCP server, and messaging channels) powered by LFM2.5-8B-A1B MoE, encrypted PKG, PrivacyGuardian, and Night-LoRA.",
                                    fontSize = 12.5.sp,
                                    color = c.textSub,
                                )
                                ActionButton(
                                    label = "Open Full NOSIH Agent Workspace",
                                    enabled = true,
                                    primary = true,
                                ) {
                                    runCatching {
                                        val intent = android.content.Intent(
                                            context,
                                            com.nosih.engine.ui.MainActivity::class.java,
                                        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                        context.startActivity(intent)
                                    }.onFailure { err ->
                                        statusBanner = "Could not open NOSIH Agent workspace: ${err.message}"
                                    }
                                }
                            }
                        }
                    }

                    item {
                        NosihCard(title = "Strict Privacy Operating Modes (3-Mode Guard)") {
                            Text(
                                "Defaults to Fully Offline. NOSIH never silently falls back to cloud AI without explicit user authorization.",
                                fontSize = 12.sp,
                                color = c.textSub,
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                NosihOperatingMode.entries.forEach { mode ->
                                    val active = operatingMode == mode
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (active) c.primary else c.chip)
                                            .clickable {
                                                if (mode == NosihOperatingMode.EXTERNAL_API_AUTHORIZED && operatingMode != mode) {
                                                    pendingExternalApiConsent = true
                                                } else {
                                                    val ok = NosihRuntime.setOperatingMode(
                                                        mode = mode,
                                                        explicitUserAuthorization = (mode != NosihOperatingMode.EXTERNAL_API_AUTHORIZED),
                                                    )
                                                    statusBanner = if (ok) {
                                                        "Privacy Mode switched to: ${mode.label}"
                                                    } else {
                                                        "Mode switch requires explicit authorization."
                                                    }
                                                }
                                            }
                                            .padding(vertical = 9.dp, horizontal = 6.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            when (mode) {
                                                NosihOperatingMode.FULLY_OFFLINE -> "Offline"
                                                NosihOperatingMode.LOCAL_PLUS_INTERNET -> "Local+Web"
                                                NosihOperatingMode.EXTERNAL_API_AUTHORIZED -> "Ext API"
                                            },
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (active) c.onPrimary else c.text,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            MetricRow("Active Mode", operatingMode.label)
                            MetricRow("Web Retrieval", if (operatingMode.allowsWebRetrieval) "Allowed (explicit)" else "Blocked")
                            MetricRow("External AI API", if (operatingMode.allowsExternalAiApi) "User-Authorized" else "Blocked (Zero-Cloud)")
                        }
                    }

                    item {
                        NosihCard(title = "Live Context Intelligence") {
                            val snap = contextSnap
                            if (snap == null) {
                                Text("Capturing authorized smartphone context...", fontSize = 12.5.sp, color = c.textSub)
                            } else {
                                MetricRow("Time & Phase", "${snap.localDateTimeLabel} (${snap.timePhase})")
                                MetricRow("Power Snapshot", snap.chargingState)
                                MetricRow("Active Topics", snap.topTopics.ifEmpty { listOf("None yet") }.joinToString(", "))
                                MetricRow("Frequent Contacts", snap.frequentContacts.ifEmpty { listOf("None yet") }.joinToString(", "))
                                MetricRow("Open Commitments", "${snap.activeCommitments.size} tracked")
                                MetricRow("Encrypted Traits", "${snap.profilePreferences.size} AES-256-GCM keys")
                                MetricRow(
                                    "Sensor Context",
                                    (sensorSnapState ?: sensorSnap)?.toCompactSummary()
                                        ?: snap.sensorSummary
                                        ?: if (allSensorsPaused) "All sensors paused by user" else "Ready (on-demand sampling)",
                                )
                            }
                            sensorBanner?.let { banner ->
                                Spacer(Modifier.height(4.dp))
                                Text("Active Indicator: $banner", style = MonoStyle, fontSize = 10.5.sp, color = c.accentText)
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Pause All Sensors & Agents (Kill-Switch)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (globalKillActive) c.danger else c.text)
                                    Text("Halts hardware sensors, background tasks, voice & night learning", fontSize = 10.5.sp, color = c.textSub)
                                }
                                Switch(
                                    checked = globalKillActive,
                                    onCheckedChange = { paused -> toggleGlobalKillSwitch(paused) },
                                )
                            }
                            ActionButton("Sample Authorized Device Sensors", enabled = busyMessage == null && !allSensorsPaused && !globalKillActive, primary = false) {
                                scope.launch {
                                    busyMessage = "Sampling authorized accelerometer, gyroscope, ambient light & thermal sensors..."
                                    sensorSnap = try {
                                        NosihRuntime.sensorEngine.captureAuthorizedSnapshot()
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (_: Throwable) {
                                        null
                                    }
                                    busyMessage = null
                                    statusBanner = sensorSnap?.toCompactSummary() ?: "Sensor sample unavailable."
                                }
                            }
                        }
                    }

                    item {
                        NosihCard(title = "Manual Night Evolution & Benchmark Controls") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                ActionButton(
                                    label = "Run Night Evolution + LoRA Cycle Now",
                                    enabled = busyMessage == null,
                                    primary = true,
                                ) {
                                    scope.launch {
                                        busyMessage = "Running 5-stage Night Evolution + Holdout LoRA validation..."
                                        statusBanner = null
                                        try {
                                            val run = NosihRuntime.evolutionEngine.runCycle(
                                                triggerMode = "manual_demo",
                                                forceManualDemo = true,
                                            )
                                            statusBanner = "Evolution ${run.status}: ${run.loraSteps} LoRA steps, Recall@5 ${(run.evalRecallScore * 100).toInt()}%"
                                            refresh()
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (t: Throwable) {
                                            statusBanner = "Evolution failed: ${t.message}"
                                        } finally {
                                            busyMessage = null
                                        }
                                    }
                                }
                                ActionButton(
                                    label = "Run NOSIH Native C++17 LoRA Self-Test",
                                    enabled = busyMessage == null,
                                    primary = false,
                                ) {
                                    scope.launch {
                                        busyMessage = "Running native C++17 forward/backward LoRA self-test..."
                                        statusBanner = null
                                        try {
                                            val res = NosihRuntime.loraTrainer.runNativeSelfTest()
                                            statusBanner = res.fold(
                                                onSuccess = { r -> "Native C++17 LoRA PASS: loss=${String.format(Locale.US, "%.4f", r.loss)}, tensors=${r.trainableTensorCount} in ${String.format(Locale.US, "%.1f ms", r.elapsedMillis)}" },
                                                onFailure = { err -> "Native C++17 self-test unavailable: ${err.message}" },
                                            )
                                            refresh()
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (t: Throwable) {
                                            statusBanner = "Native C++17 self-test failed: ${t.message}"
                                        } finally {
                                            busyMessage = null
                                        }
                                    }
                                }
                                ActionButton(
                                    label = "Run Automated Builders Cup Benchmark Suite",
                                    enabled = busyMessage == null,
                                    primary = false,
                                ) {
                                    scope.launch {
                                        busyMessage = "Running Recall@1/5, MRR, PII, Zero-Cloud & Native LoRA benchmarks..."
                                        statusBanner = null
                                        try {
                                            val rep = NosihRuntime.benchmarkSuite.runAll()
                                            lastBenchmark = rep
                                            selectedTab = 4
                                            statusBanner = "Benchmark saved: Recall@5=${(rep.retrievalRecallAt5 * 100).toInt()}%, MRR=${String.format(Locale.US, "%.3f", rep.retrievalMrr)}"
                                            refresh()
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (t: Throwable) {
                                            statusBanner = "Benchmark failed: ${t.message}"
                                        } finally {
                                            busyMessage = null
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        NosihCard(title = "iQOO Builders Cup — 10-Demo Walkthrough") {
                            Text(
                                "Interactive judge checklist covering all 10 NOSIH flagship local-first AI demonstrations. Tap any demo to jump straight to its live control surface.",
                                fontSize = 12.sp,
                                color = c.textSub,
                            )
                            Spacer(Modifier.height(8.dp))
                            ActionButton(
                                label = if (showBuildersCupWalkthrough) "Hide 10-Demo Walkthrough" else "Open 10-Demo Walkthrough",
                                enabled = true,
                                primary = false,
                            ) {
                                showBuildersCupWalkthrough = !showBuildersCupWalkthrough
                            }
                            if (showBuildersCupWalkthrough) {
                                Spacer(Modifier.height(8.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    BUILDERS_CUP_DEMOS.forEach { demo ->
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(c.sunken)
                                                .clickable {
                                                    selectedTab = demo.targetTab
                                                    statusBanner = "Demo #${demo.number}: ${demo.title}"
                                                }
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    "${demo.number}. ${demo.title}",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = c.text,
                                                )
                                                Text(
                                                    demo.subtitle,
                                                    fontSize = 10.5.sp,
                                                    color = c.textSub,
                                                )
                                            }
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                HUB_TABS[demo.targetTab],
                                                style = MonoStyle,
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = c.accentText,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // =========================================================================
                // TAB 1: AGENTIC WORKFLOWS, SKILLS, MODELS, BRIEFING, VOICE & SELF-CHECK
                // =========================================================================
                1 -> {
                    item {
                        NosihCard(title = "Agentic Safety Mode (Ask vs. Autonomous)") {
                            Text(autonomyMode.description, fontSize = 12.sp, color = c.textSub)
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AutonomyMode.entries.forEach { mode ->
                                    val active = autonomyMode == mode
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (active) c.primary else c.chip)
                                            .clickable { NosihRuntime.actionPolicy.setMode(mode) }
                                            .padding(vertical = 10.dp, horizontal = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            mode.displayName,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (active) c.onPrimary else c.text,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        NosihCard(title = "Offline Proactive Personal Briefing") {
                            val b = briefing
                            if (b == null) {
                                Text("Generate a zero-cloud personal briefing from your KG commitments, active topics, and night evolution log.", fontSize = 12.sp, color = c.textSub)
                            } else {
                                Text(b.plainText, style = MonoStyle, fontSize = 11.sp, color = c.text)
                            }
                            Spacer(Modifier.height(8.dp))
                            ActionButton("Generate Offline Daily Briefing", enabled = busyMessage == null, primary = true) {
                                scope.launch {
                                    busyMessage = "Synthesizing offline briefing from KG & Context Intelligence..."
                                    try {
                                        val generated = NosihRuntime.briefingEngine.generateBriefing()
                                        briefing = generated
                                        if (!globalKillActive) {
                                            NosihRuntime.voiceBridge.speak(generated.greeting + ". " + generated.lastNightEvolutionLine)
                                        }
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (t: Throwable) {
                                        statusBanner = "Briefing failed: ${t.message}"
                                    } finally {
                                        busyMessage = null
                                    }
                                }
                            }
                        }
                    }

                    item {
                        NosihCard(title = "Reusable Multi-Step Agentic Workflows (${workflows.size})") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                workflows.forEach { wf ->
                                    Column(
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(c.sunken)
                                            .padding(10.dp),
                                    ) {
                                        Text("${wf.title} (${wf.steps.size} steps)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                                        Text(wf.description, fontSize = 11.5.sp, color = c.textSub)
                                        Spacer(Modifier.height(6.dp))
                                        ActionButton("Run Workflow Locally", enabled = busyMessage == null, primary = false) {
                                            scope.launch {
                                                busyMessage = "Executing multi-step workflow '${wf.title}'..."
                                                try {
                                                    val state = NosihRuntime.multiStepEngine.executeWorkflow(wf.id) { step, _, prev ->
                                                        val ret = NosihRuntime.hybridRetriever.retrieve(step.instruction, limit = 3)
                                                        val snap = NosihRuntime.contextEngine.captureSnapshot()
                                                        "Completed '${step.name}': matched ${ret.memories.size} memories, ${ret.neighborhood.seedNodes.size + ret.neighborhood.relatedNodes.size} KG entities (phase=${snap.timePhase}). ${if (prev.isNotBlank()) "Chained context ok." else ""}"
                                                    }
                                                    statusBanner = "Workflow '${state.templateTitle}': ${state.stepResults.count { it.status.name == "COMPLETED" }}/${state.stepResults.size} steps completed."
                                                } catch (e: CancellationException) {
                                                    throw e
                                                } catch (t: Throwable) {
                                                    statusBanner = "Workflow failed: ${t.message}"
                                                } finally {
                                                    busyMessage = null
                                                }
                                            }
                                        }
                                    }
                                }
                                activeWorkflowRun?.let { run ->
                                    Spacer(Modifier.height(4.dp))
                                    Text("Latest Run: ${run.templateTitle}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.text)
                                    run.stepResults.forEach { sr ->
                                        Text(
                                            "${sr.stepIndex + 1}. [${sr.status.name}] ${sr.stepName} (${sr.durationMs} ms)",
                                            style = MonoStyle,
                                            fontSize = 10.5.sp,
                                            color = c.textSub,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        NosihCard(title = "Built-In & Learned App Skills (${skills.size})") {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                skills.take(8).forEach { sk ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${sk.appName} (${sk.category})", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = c.text)
                                        Text(sk.safety.name, style = MonoStyle, fontSize = 10.sp, color = c.textSub)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        NosihCard(title = "Camera & Document OCR-to-Memory Intelligence") {
                            Text(
                                "Take an authorized selfie/photo or extract deadlines, bills, and commitments from screenshots & documents straight into your encrypted PKG with PII scrubbing.",
                                fontSize = 12.sp,
                                color = c.textSub,
                            )
                            lastDocIntel?.let { doc ->
                                Spacer(Modifier.height(6.dp))
                                MetricRow("Document", "${doc.title} (${doc.category.displayName})")
                                MetricRow("Deadlines Extracted", "${doc.deadlines.size} · Reminders: ${doc.reminderProposals.size}")
                                MetricRow("PII Redacted", "${doc.piiScrubbedCount} item(s) scrubbed before KG")
                            }
                            Spacer(Modifier.height(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                ActionButton("Launch Authorized Selfie / Camera Capture", enabled = busyMessage == null && !globalKillActive, primary = false) {
                                    val camDecision = NosihRuntime.privacyGuardian.checkCameraMicAccess(explicitUserInvocation = true)
                                    if (!camDecision.allowed) {
                                        statusBanner = camDecision.explanation
                                    } else {
                                        runCatching {
                                            val req = NosihRuntime.cameraDocumentEngine.buildSelfieCaptureIntent(
                                                frontCamera = true,
                                                userPrompt = "Authorized NOSIH selfie capture",
                                            )
                                            req.intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                            context.startActivity(req.intent)
                                            statusBanner = "Launched authorized camera intent (${req.outputFile.name})."
                                        }.onFailure { err ->
                                            statusBanner = "Camera capture unavailable: ${err.message}"
                                        }
                                    }
                                }
                                ActionButton("Run On-Device Document OCR-to-Memory Demo", enabled = busyMessage == null, primary = false) {
                                    scope.launch {
                                        busyMessage = "Extracting deadlines, scrubbing PII & saving to encrypted PKG..."
                                        try {
                                            val sampleDoc = "iQOO Builders Cup Final Submission Invoice #BC-2026\nDue Date: 2026-12-20 at 18:00\nAction: Submit NOSIH APK demo video before Friday\nAmount: Rs. 0 (Scholarship Grant)\nOTP: 482910"
                                            val doc = withContext(Dispatchers.IO) {
                                                NosihRuntime.cameraDocumentEngine.analyzeDocumentText(
                                                    rawText = sampleDoc,
                                                    sourceLabel = "builders_cup_notice.png",
                                                    autoPersistToMemory = memoryAccessEnabled,
                                                )
                                            }
                                            lastDocIntel = doc
                                            statusBanner = "Document analyzed locally: ${doc.deadlines.size} deadline(s) extracted (${doc.piiScrubbedCount} PII scrubbed)."
                                            refresh()
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (t: Throwable) {
                                            statusBanner = "Document analysis failed: ${t.message}"
                                        } finally {
                                            busyMessage = null
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        NosihCard(title = "8-Slot Specialized Local AI Ecosystem & NSL1 LoRA Rollback") {
                            val flagship = NosihRuntime.modelRegistry.flagshipProfile()
                            MetricRow("Flagship MoE", "${flagship.displayName} (${flagship.activeParamsDetailedLabel})")
                            MetricRow("Target Mobile Speed", "${flagship.targetDecodeTokPerSecMin.toInt()}-${flagship.targetDecodeTokPerSecMax.toInt()} tok/s · ${flagship.optimalContextTokens / 1000}k optimal ctx")
                            MetricRow("Installed Model Dirs", "${models.size} directory(ies)")
                            if (ecosystemSlots.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                ecosystemSlots.forEach { slotStatus ->
                                    val badge = if (slotStatus.installed) "READY" else "STAGED"
                                    MetricRow("${slotStatus.slot.role.slotIndex}. ${slotStatus.slot.role.displayName.substringBefore(" (")}", "$badge · ${slotStatus.slot.primaryModelId}")
                                }
                            }
                            models.forEach { m ->
                                MetricRow(m.displayName, "${m.format} (${String.format(Locale.US, "%.1f MB", m.sizeMb)})")
                            }
                            Spacer(Modifier.height(6.dp))
                            Text("LoRA Adapter Snapshots (${adapterSnapshots.size}):", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                            if (adapterSnapshots.isEmpty()) {
                                Text("Run Night Evolution once to generate your first NSL1 adapter checkpoint.", fontSize = 11.5.sp, color = c.textSub)
                            } else {
                                adapterSnapshots.forEach { snap ->
                                    Row(
                                        Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            "${snap.name} (${snap.sizeBytes / 1024} KB)",
                                            style = MonoStyle,
                                            fontSize = 10.5.sp,
                                            color = c.text,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (!snap.isCurrentLatest) {
                                            Text(
                                                "Rollback",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = c.accentText,
                                                modifier = Modifier.clickable {
                                                    scope.launch {
                                                        withContext(Dispatchers.IO) {
                                                            NosihRuntime.modelRegistry.rollbackToSnapshot(snap.file)
                                                            NosihRuntime.localLlmClient.invalidateCachedSession()
                                                        }
                                                        statusBanner = "Rolled back active LoRA adapter to ${snap.name}."
                                                        refresh()
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        NosihCard(title = "Multilingual Voice & Accessibility") {
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                VoiceAccessibilityBridge.SUPPORTED_LANGUAGES.forEach { lang ->
                                    val chosen = selectedLang.code == lang.code
                                    Box(
                                        Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (chosen) c.primary else c.chip)
                                            .clickable { NosihRuntime.voiceBridge.setLanguage(lang.code) }
                                            .padding(horizontal = 8.dp, vertical = 5.dp),
                                    ) {
                                        Text(lang.displayName, fontSize = 11.sp, color = if (chosen) c.onPrimary else c.text)
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Spoken TTS Replies", fontSize = 12.5.sp, color = c.text)
                                Switch(checked = voiceReplies, onCheckedChange = { NosihRuntime.voiceBridge.setVoiceRepliesEnabled(it) })
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Senior / Simple Step-by-Step Mode", fontSize = 12.5.sp, color = c.text)
                                Switch(checked = seniorMode, onCheckedChange = { NosihRuntime.voiceBridge.setSeniorAccessibleMode(it) })
                            }
                        }
                    }

                    item {
                        NosihCard(title = "12-Point Device Self-Diagnostic Report") {
                            val rep = selfCheck
                            if (rep != null) {
                                Text(
                                    "${rep.passCount} PASS · ${rep.warnCount} WARN · ${rep.failCount} FAIL (${rep.durationMs} ms)",
                                    style = MonoStyle,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = c.text,
                                )
                                Spacer(Modifier.height(6.dp))
                                rep.items.forEach { item ->
                                    val color = when (item.status) {
                                        CheckStatus.PASS -> c.secure
                                        CheckStatus.WARN -> c.accentText
                                        CheckStatus.FAIL -> c.danger
                                    }
                                    Text(
                                        "${item.index}. [${item.status.name}] ${item.name}: ${item.detail}",
                                        style = MonoStyle,
                                        fontSize = 10.5.sp,
                                        color = color,
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                            }
                            ActionButton("Run 12-Point Device Self-Check", enabled = busyMessage == null, primary = false) {
                                scope.launch {
                                    busyMessage = "Running 12-point hardware, privacy, vault & JNI diagnostic..."
                                    try {
                                        selfCheck = NosihRuntime.selfCheckEngine.runAllChecks()
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (t: Throwable) {
                                        statusBanner = "Self-check failed: ${t.message}"
                                    } finally {
                                        busyMessage = null
                                    }
                                }
                            }
                        }
                    }
                }

                // =========================================================================
                // TAB 2: INTERACTIVE PERSONAL KNOWLEDGE GRAPH EXPLORER
                // =========================================================================
                2 -> {
                    item {
                        NosihCard(title = "Personal Knowledge Graph (Encrypted Summaries)") {
                            val s = kgStats
                            MetricRow("Entities (Nodes)", "${s?.nodeCount ?: 0}")
                            MetricRow("Relations (Edges)", "${s?.edgeCount ?: 0}")
                            MetricRow("128-dim Local Vectors", "${s?.vectorCount ?: 0}")
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = kgQuery,
                                onValueChange = { q ->
                                    kgQuery = q
                                    scope.launch { refresh(q) }
                                },
                                singleLine = true,
                                label = { Text("Search entities, people, projects...") },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    if (kgNodes.isEmpty()) {
                        item {
                            NosihCard(title = "No Matching Entities") {
                                Text(
                                    "Chat with NOSIH or run Night Evolution to populate the Personal Knowledge Graph.",
                                    fontSize = 12.5.sp,
                                    color = c.textSub,
                                )
                            }
                        }
                    } else {
                        items(kgNodes, key = { it.id }) { node ->
                            val expanded = expandedNodeId == node.id
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(c.surface)
                                    .border(1.dp, if (expanded) c.accentBorder else c.line, RoundedCornerShape(14.dp))
                                    .clickable {
                                        if (expanded) {
                                            expandedNodeId = null
                                            expandedNodeEdges = emptyList()
                                        } else {
                                            expandedNodeId = node.id
                                            scope.launch {
                                                expandedNodeEdges = withContext(Dispatchers.IO) {
                                                    NosihRuntime.knowledgeGraph.edgesForNode(node.id)
                                                }
                                            }
                                        }
                                    }
                                    .padding(14.dp),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(node.label, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                                        Text(
                                            "${node.nodeType.wire} · strength ${String.format(Locale.US, "%.2f", node.strength)} · ${node.sourceTag}",
                                            style = MonoStyle,
                                            fontSize = 11.sp,
                                            color = c.textSub,
                                        )
                                    }
                                    Text(
                                        if (expanded) "Hide" else "Inspect",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = c.accentText,
                                    )
                                }

                                if (expanded) {
                                    Spacer(Modifier.height(8.dp))
                                    if (node.summary.isNotBlank()) {
                                        Text("Decrypted Summary (AES-256-GCM):", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = c.textSub)
                                        Text(node.summary, fontSize = 12.5.sp, color = c.text)
                                        Spacer(Modifier.height(6.dp))
                                    }
                                    Text("Connected Relations (${expandedNodeEdges.size}):", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = c.textSub)
                                    if (expandedNodeEdges.isEmpty()) {
                                        Text("No edges yet.", fontSize = 12.sp, color = c.textSub)
                                    } else {
                                        expandedNodeEdges.take(8).forEach { ev ->
                                            Text(
                                                "• ${ev.fromLabel} —[${ev.edge.relation} w=${String.format(Locale.US, "%.1f", ev.edge.weight)}]→ ${ev.toLabel}",
                                                style = MonoStyle,
                                                fontSize = 11.sp,
                                                color = c.text,
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    ActionButton(
                                        label = "Forget & Delete This Entity",
                                        enabled = busyMessage == null,
                                        primary = false,
                                        danger = true,
                                    ) {
                                        scope.launch {
                                            withContext(Dispatchers.IO) {
                                                NosihRuntime.knowledgeGraph.deleteNode(node.id)
                                            }
                                            expandedNodeId = null
                                            expandedNodeEdges = emptyList()
                                            statusBanner = "Deleted KG entity '${node.label}' and its edges."
                                            refresh()
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // =========================================================================
                // TAB 3: NIGHT EVOLUTION, POLICY, LEARNING HISTORY & DEMO #10 STYLE COMPARISON
                // =========================================================================
                3 -> {
                    item {
                        NosihCard(title = "Adaptive Night Intelligence Policy & Learning History") {
                            MetricRow("Trigger Condition", nightPolicy.triggerCondition.label)
                            MetricRow("Learning Window", "${nightPolicy.windowStartHour}:00 – ${nightPolicy.windowEndHour}:00")
                            MetricRow("Thermal / Energy / Storage", "${String.format(Locale.US, "%.1f°C", nightPolicy.maxTempCelsius)} · ${nightPolicy.maxEnergyBudgetMah} mAh · ${nightPolicy.maxStorageAllocationMb} MB")
                            learningHistory?.let { lh ->
                                Spacer(Modifier.height(4.dp))
                                MetricRow("Total / Completed Runs", "${lh.totalRuns} total (${lh.completedRuns} completed, ${lh.pausedSessionsCount} paused)")
                                MetricRow("Memories Consolidated", "${lh.totalMemoriesConsolidated} · KG +${lh.totalKgNodesUpserted} nodes")
                                MetricRow("Models Personalized", "${lh.modelsPersonalizedCount} (${lh.totalLoraSteps} LoRA steps)")
                                MetricRow("Active Adapter", "${lh.installedAdapterVersion} · Holdout: ${lh.lastHoldoutOutcome}")
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Pause All Night Learning", fontSize = 12.5.sp, color = c.text)
                                Switch(
                                    checked = nightPolicy.pauseAllLearning,
                                    onCheckedChange = { paused ->
                                        NosihRuntime.evolutionEngine.setPauseAllLearning(paused)
                                        statusBanner = if (paused) "Night Intelligence paused by user." else "Night Intelligence resumed."
                                    },
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                NightTriggerCondition.entries.forEach { cond ->
                                    val chosen = nightPolicy.triggerCondition == cond
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (chosen) c.primary else c.chip)
                                            .clickable {
                                                NosihRuntime.evolutionEngine.updateSchedulePolicy(
                                                    nightPolicy.copy(triggerCondition = cond),
                                                )
                                                statusBanner = "Night trigger set to ${cond.label}."
                                            }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(cond.label, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = if (chosen) c.onPrimary else c.text)
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text("Adaptive Scheduling Budgets", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                            Spacer(Modifier.height(4.dp))
                            val windowPresets = listOf(
                                Triple("22–06", 22, 6),
                                Triple("23–05", 23, 5),
                                Triple("00–06", 0, 6),
                                Triple("24h", 0, 0),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                windowPresets.forEach { (label, startH, endH) ->
                                    val chosen = nightPolicy.windowStartHour == startH && nightPolicy.windowEndHour == endH
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (chosen) c.primary else c.chip)
                                            .clickable {
                                                NosihRuntime.evolutionEngine.updateSchedulePolicy(
                                                    nightPolicy.copy(windowStartHour = startH, windowEndHour = endH),
                                                )
                                                statusBanner = "Learning window updated to $label."
                                            }
                                            .padding(vertical = 7.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(label, style = MonoStyle, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = if (chosen) c.onPrimary else c.text)
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            BudgetStepperRow(
                                label = "Thermal Cap",
                                valueLabel = String.format(Locale.US, "%.1f°C", nightPolicy.maxTempCelsius),
                                canDecrease = nightPolicy.maxTempCelsius > 34.0f,
                                canIncrease = nightPolicy.maxTempCelsius < 43.0f,
                                onDecrease = {
                                    NosihRuntime.evolutionEngine.updateSchedulePolicy(
                                        nightPolicy.copy(maxTempCelsius = (nightPolicy.maxTempCelsius - 1.0f).coerceAtLeast(34.0f)),
                                    )
                                },
                                onIncrease = {
                                    NosihRuntime.evolutionEngine.updateSchedulePolicy(
                                        nightPolicy.copy(maxTempCelsius = (nightPolicy.maxTempCelsius + 1.0f).coerceAtMost(43.0f)),
                                    )
                                },
                            )
                            BudgetStepperRow(
                                label = "Energy Budget",
                                valueLabel = "${nightPolicy.maxEnergyBudgetMah} mAh",
                                canDecrease = nightPolicy.maxEnergyBudgetMah > 60,
                                canIncrease = nightPolicy.maxEnergyBudgetMah < 510,
                                onDecrease = {
                                    NosihRuntime.evolutionEngine.updateSchedulePolicy(
                                        nightPolicy.copy(maxEnergyBudgetMah = (nightPolicy.maxEnergyBudgetMah - 30).coerceAtLeast(60)),
                                    )
                                },
                                onIncrease = {
                                    NosihRuntime.evolutionEngine.updateSchedulePolicy(
                                        nightPolicy.copy(maxEnergyBudgetMah = (nightPolicy.maxEnergyBudgetMah + 30).coerceAtMost(510)),
                                    )
                                },
                            )
                            BudgetStepperRow(
                                label = "Storage Cap",
                                valueLabel = "${nightPolicy.maxStorageAllocationMb} MB",
                                canDecrease = nightPolicy.maxStorageAllocationMb > 64,
                                canIncrease = nightPolicy.maxStorageAllocationMb < 1024,
                                onDecrease = {
                                    NosihRuntime.evolutionEngine.updateSchedulePolicy(
                                        nightPolicy.copy(maxStorageAllocationMb = (nightPolicy.maxStorageAllocationMb - 64).coerceAtLeast(64)),
                                    )
                                },
                                onIncrease = {
                                    NosihRuntime.evolutionEngine.updateSchedulePolicy(
                                        nightPolicy.copy(maxStorageAllocationMb = (nightPolicy.maxStorageAllocationMb + 64).coerceAtMost(1024)),
                                    )
                                },
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Wi-Fi-Only Web Retrieval", fontSize = 12.sp, color = c.text)
                                Switch(
                                    checked = nightPolicy.wifiOnlyWebRetrieval,
                                    onCheckedChange = { wifiOnly ->
                                        NosihRuntime.evolutionEngine.updateSchedulePolicy(
                                            nightPolicy.copy(wifiOnlyWebRetrieval = wifiOnly),
                                        )
                                        statusBanner = if (wifiOnly) "Scheduled retrieval restricted to Wi-Fi only." else "Scheduled retrieval allowed on any network (within Privacy Mode)."
                                    },
                                )
                            }
                        }
                    }

                    item {
                        NosihCard(title = "LoRA Adapter Snapshots & Rollback (${adapterSnapshots.size})") {
                            MetricRow("Active Adapter", hud.activeLoraAdapter)
                            if (adapterSnapshots.isEmpty()) {
                                Text(
                                    "No NSL1 adapter snapshots saved yet. Run Night Evolution to create a versioned checkpoint with automatic regression rollback.",
                                    fontSize = 12.sp,
                                    color = c.textSub,
                                )
                            } else {
                                Spacer(Modifier.height(4.dp))
                                adapterSnapshots.forEach { snap ->
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                snap.name,
                                                style = MonoStyle,
                                                fontSize = 11.sp,
                                                fontWeight = if (snap.isCurrentLatest) FontWeight.Bold else FontWeight.Medium,
                                                color = c.text,
                                            )
                                            Text(
                                                "${snap.sizeBytes / 1024} KB · ${if (snap.isCurrentLatest) "ACTIVE" else "SAVED SNAPSHOT"}",
                                                style = MonoStyle,
                                                fontSize = 10.sp,
                                                color = if (snap.isCurrentLatest) c.secure else c.textSub,
                                            )
                                        }
                                        if (!snap.isCurrentLatest) {
                                            Text(
                                                "Rollback",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = c.accentText,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(c.accentSoft)
                                                    .clickable {
                                                        scope.launch {
                                                            try {
                                                                withContext(Dispatchers.IO) {
                                                                    NosihRuntime.modelRegistry.rollbackToSnapshot(snap.file)
                                                                    NosihRuntime.localLlmClient.invalidateCachedSession()
                                                                }
                                                                statusBanner = "Rolled back active LoRA adapter to ${snap.name}."
                                                                refresh()
                                                            } catch (e: CancellationException) {
                                                                throw e
                                                            } catch (t: Throwable) {
                                                                statusBanner = "Adapter rollback failed: ${t.message}"
                                                            }
                                                        }
                                                    }
                                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        NosihCard(title = "Two-Device Personalized LoRA Style Comparison (Demo #10)") {
                            Text(
                                "Trains two isolated on-device LoRA adapters from the exact same frozen base model: Persona A (Concise Executive English) vs. Persona B (Detailed Tamil-English Conversational), then measures real holdout loss, perplexity, style divergence, and SHA-256 weight diffs.",
                                fontSize = 12.sp,
                                color = c.textSub,
                            )
                            styleReport?.let { rep ->
                                Spacer(Modifier.height(8.dp))
                                MetricRow("Frozen Base SHA-256", rep.frozenBaseModelFingerprint.take(16) + "…")
                                MetricRow("Persona A Loss Δ / PPL", "${String.format(Locale.US, "%.3f", rep.divergence.personaALossDelta)} (${String.format(Locale.US, "%.2f", rep.personaA.perplexityBefore)}→${String.format(Locale.US, "%.2f", rep.personaA.perplexityAfter)})")
                                MetricRow("Persona B Loss Δ / PPL", "${String.format(Locale.US, "%.3f", rep.divergence.personaBLossDelta)} (${String.format(Locale.US, "%.2f", rep.personaB.perplexityBefore)}→${String.format(Locale.US, "%.2f", rep.personaB.perplexityAfter)})")
                                MetricRow("Cross-Persona Gap", "${String.format(Locale.US, "%.3f", rep.divergence.crossAdaptationGap)} nats · B/A len ${String.format(Locale.US, "%.2fx", rep.divergence.tokenLengthRatioBOverA)}")
                                MetricRow("Weight Checksums Differ", if (rep.divergence.adapterChecksumsDiffer) "VERIFIED (${rep.divergence.checksumDiffSummary})" else "IDENTICAL")
                                Spacer(Modifier.height(6.dp))
                                Text("Persona A Reply:", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = c.text)
                                Text(rep.personaA.generatedReply, style = MonoStyle, fontSize = 10.5.sp, color = c.textSub)
                                Spacer(Modifier.height(4.dp))
                                Text("Persona B Reply:", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = c.text)
                                Text(rep.personaB.generatedReply, style = MonoStyle, fontSize = 10.5.sp, color = c.textSub)
                            }
                            Spacer(Modifier.height(8.dp))
                            ActionButton(
                                label = "Run Two-Device Personalized LoRA Comparison",
                                enabled = busyMessage == null,
                                primary = true,
                            ) {
                                scope.launch {
                                    busyMessage = "Training Persona A & Persona B on-device LoRA adapters from identical base..."
                                    statusBanner = null
                                    try {
                                        val report = NosihRuntime.styleComparisonEngine.runComparison()
                                        styleReport = report
                                        statusBanner = report.summaryHeadline
                                        refresh()
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (t: Throwable) {
                                        statusBanner = "Style comparison failed: ${t.message}"
                                    } finally {
                                        busyMessage = null
                                    }
                                }
                            }
                        }
                    }

                    item {
                        NosihCard(title = "Latest Before / After Consolidation Diff") {
                            val diff = lastDiff
                            if (diff == null) {
                                Text(
                                    "No consolidation cycle run in this session yet. Trigger Night Evolution from Telemetry tab to inspect before/after diffs and holdout validation.",
                                    fontSize = 12.5.sp,
                                    color = c.textSub,
                                )
                            } else {
                                MetricRow("Memories", "${diff.memoriesBefore} → ${diff.memoriesAfter} (merged ${diff.duplicatesMerged}, PII scrubbed ${diff.piiScrubbed})")
                                MetricRow("KG Entities", "${diff.kgNodesBefore} → ${diff.kgNodesAfter} (decayed ${diff.nodesDecayed})")
                                MetricRow("KG Edges", "${diff.kgEdgesBefore} → ${diff.kgEdgesAfter}")
                                val valLine = if (diff.valLossBefore != null && diff.valLossAfter != null) {
                                    "${String.format(Locale.US, "%.4f", diff.valLossBefore)} → ${String.format(Locale.US, "%.4f", diff.valLossAfter)}"
                                } else {
                                    "n/a (KG-only tier)"
                                }
                                MetricRow("Holdout Val Loss", valLine)
                                val guardStatus = when {
                                    diff.loraPromoted -> "PROMOTED & HOT-RELOADED"
                                    diff.loraRolledBack -> "ROLLED BACK (Regression Guard)"
                                    else -> "UNCHANGED"
                                }
                                MetricRow("LoRA Adapter Guard", guardStatus)
                            }
                        }
                    }

                    item {
                        NosihCard(title = "Night Evolution Audit Log (${runs.size})") {
                            if (runs.isEmpty()) {
                                Text("No evolution cycles logged yet.", fontSize = 12.5.sp, color = c.textSub)
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    runs.forEach { run ->
                                        Column(
                                            Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(c.sunken)
                                                .padding(10.dp),
                                        ) {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text(
                                                    "${run.status} · ${run.computeTier}",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = c.text,
                                                )
                                                Text(formatTs(run.startedAt), style = MonoStyle, fontSize = 10.5.sp, color = c.textSub)
                                            }
                                            val lossText = if (run.initialLoss != null && run.finalLoss != null) {
                                                "loss ${String.format(Locale.US, "%.3f", run.initialLoss)}→${String.format(Locale.US, "%.3f", run.finalLoss)}"
                                            } else {
                                                "KG-only"
                                            }
                                            Text(
                                                "trigger=${run.triggerMode} · steps=${run.loraSteps} ($lossText) · Recall@5=${(run.evalRecallScore * 100).toInt()}% · maxT=${run.maxTempCelsius?.let { String.format(Locale.US, "%.1f°C", it) } ?: "-"}",
                                                style = MonoStyle,
                                                fontSize = 10.5.sp,
                                                color = c.textSub,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // =========================================================================
                // TAB 4: PRIVACY GUARDIAN, ENCRYPTED VAULT, BENCHMARKS & HARD WIPE
                // =========================================================================
                4 -> {
                    item {
                        NosihCard(title = "Feature 8 — Strict Local-First Security Controls (8/8)") {
                            MetricRow("Operating Mode", operatingMode.label)
                            MetricRow("No Silent Camera/Mic", "Enforced (explicit invocation only)")
                            Spacer(Modifier.height(6.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Global Pause All Sensors & Agents", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (globalKillActive) c.danger else c.text)
                                    Text("Master kill switch for sensors, background agents & learning", fontSize = 10.5.sp, color = c.textSub)
                                }
                                Switch(
                                    checked = globalKillActive,
                                    onCheckedChange = { paused -> toggleGlobalKillSwitch(paused) },
                                )
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("User-Controlled Memory Access", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                                    Text("Controls memory reads, passive topic learning & auto-saves", fontSize = 10.5.sp, color = c.textSub)
                                }
                                Switch(
                                    checked = memoryAccessEnabled,
                                    onCheckedChange = { enabled ->
                                        NosihRuntime.privacyGuardian.setMemoryAccessEnabled(enabled)
                                        scope.launch {
                                            runCatchingCancellable { AppGraph.settings.setMemoryEnabled(enabled) }
                                            statusBanner = if (enabled) "User memory access enabled." else "User memory access paused."
                                            refresh()
                                        }
                                    },
                                )
                            }
                            if (securityControls.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                securityControls.forEach { ctrl ->
                                    Text(
                                        "${ctrl.index}. [${if (ctrl.enforced) "OK" else "WARN"}] ${ctrl.title}: ${ctrl.detail}",
                                        style = MonoStyle,
                                        fontSize = 10.5.sp,
                                        color = if (ctrl.enforced) c.secure else c.accentText,
                                    )
                                }
                            }
                        }
                    }

                    item {
                        NosihCard(title = "Automated Builders Cup Benchmark Report") {
                            val rep = lastBenchmark
                            if (rep == null) {
                                Text("No benchmark report in memory yet.", fontSize = 12.5.sp, color = c.textSub)
                            } else {
                                rep.toSummaryLines().forEach { line ->
                                    Text("• $line", style = MonoStyle, fontSize = 11.sp, color = c.text)
                                }
                                rep.reportPath?.let { path ->
                                    Spacer(Modifier.height(4.dp))
                                    Text("Saved: $path", style = MonoStyle, fontSize = 10.5.sp, color = c.textSub)
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            ActionButton(
                                label = "Re-Run Benchmark Suite",
                                enabled = busyMessage == null,
                                primary = false,
                            ) {
                                scope.launch {
                                    busyMessage = "Running automated benchmarks..."
                                    try {
                                        lastBenchmark = NosihRuntime.benchmarkSuite.runAll()
                                        refresh()
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (t: Throwable) {
                                        statusBanner = "Benchmark failed: ${t.message}"
                                    } finally {
                                        busyMessage = null
                                    }
                                }
                            }
                        }
                    }

                    item {
                        NosihCard(title = "Encrypted User Profile Vault (AES-256-GCM)") {
                            if (profileMap.isEmpty()) {
                                Text("No encrypted preferences saved yet.", fontSize = 12.sp, color = c.textSub)
                            } else {
                                profileMap.forEach { (k, v) -> MetricRow(k, v) }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = newProfileKey,
                                    onValueChange = { newProfileKey = it },
                                    singleLine = true,
                                    label = { Text("Trait key") },
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = newProfileVal,
                                    onValueChange = { newProfileVal = it },
                                    singleLine = true,
                                    label = { Text("Value") },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            ActionButton(
                                label = "Encrypt & Save Trait to AndroidKeyStore",
                                enabled = newProfileKey.isNotBlank() && newProfileVal.isNotBlank(),
                                primary = false,
                            ) {
                                val k = newProfileKey.trim()
                                val v = newProfileVal.trim()
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        NosihRuntime.privacyGuardian.putEncryptedProfile(k, v)
                                    }
                                    newProfileKey = ""
                                    newProfileVal = ""
                                    statusBanner = "Encrypted '$k' into AndroidKeyStore vault."
                                    refresh()
                                }
                            }
                        }
                    }

                    item {
                        NosihCard(title = "Per-App Privacy Access Matrix (${appRules.size} Rules)") {
                            Text(
                                "Toggle Context Read, UI Automation, and Night LoRA Learning per package. Banking, UPI, and authenticator apps are blocked by default.",
                                fontSize = 12.sp,
                                color = c.textSub,
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = newRulePkg,
                                    onValueChange = { newRulePkg = it },
                                    singleLine = true,
                                    label = { Text("com.example.app") },
                                    modifier = Modifier.weight(1f),
                                )
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(c.primary)
                                        .clickable(enabled = newRulePkg.isNotBlank()) {
                                            val pkg = newRulePkg.trim()
                                            scope.launch {
                                                withContext(Dispatchers.IO) {
                                                    NosihRuntime.privacyGuardian.setAppRule(pkg, false, false, false)
                                                }
                                                newRulePkg = ""
                                                statusBanner = "Blocked package $pkg."
                                                refresh()
                                            }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 14.dp),
                                ) {
                                    Text("Block", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = c.onPrimary)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                appRules.forEach { rule ->
                                    Column(
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(c.sunken)
                                            .padding(10.dp),
                                    ) {
                                        Text(rule.packageName, style = MonoStyle, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                                        Spacer(Modifier.height(4.dp))
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            SmallRuleToggle("Read", rule.allowReadContext) { checked ->
                                                scope.launch {
                                                    withContext(Dispatchers.IO) {
                                                        NosihRuntime.privacyGuardian.setAppRule(rule.packageName, checked, rule.allowUiControl, rule.allowNightLearning)
                                                    }
                                                    refresh()
                                                }
                                            }
                                            SmallRuleToggle("UI", rule.allowUiControl) { checked ->
                                                scope.launch {
                                                    withContext(Dispatchers.IO) {
                                                        NosihRuntime.privacyGuardian.setAppRule(rule.packageName, rule.allowReadContext, checked, rule.allowNightLearning)
                                                    }
                                                    refresh()
                                                }
                                            }
                                            SmallRuleToggle("Night LoRA", rule.allowNightLearning) { checked ->
                                                scope.launch {
                                                    withContext(Dispatchers.IO) {
                                                        NosihRuntime.privacyGuardian.setAppRule(rule.packageName, rule.allowReadContext, rule.allowUiControl, checked)
                                                    }
                                                    refresh()
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        NosihCard(title = "Hard Wipe & Cryptographic Erase (SQLite VACUUM)") {
                            val a = audit
                            MetricRow("Restricted Apps", "${a?.restrictedAppCount ?: 0} blocked")
                            MetricRow("Encrypted Traits", "${a?.encryptedProfileEntries ?: 0} entries")
                            Spacer(Modifier.height(8.dp))
                            ActionButton(
                                label = if (confirmWipe) "Tap Again to Permanently Erase All Data + VACUUM" else "Hard Wipe Memories, KG, LoRA & VACUUM DB",
                                enabled = busyMessage == null,
                                primary = false,
                                danger = true,
                            ) {
                                if (!confirmWipe) {
                                    confirmWipe = true
                                    statusBanner = "Confirm wipe: tap again to erase all memories, KG nodes, encrypted profile, and LoRA weights."
                                } else {
                                    confirmWipe = false
                                    scope.launch {
                                        busyMessage = "Erasing KG, memories, encrypted profile, LoRA checkpoints & running SQLite VACUUM..."
                                        try {
                                            withContext(Dispatchers.IO) {
                                                NosihRuntime.wipeAll(context)
                                                AppGraph.memories.deleteAll()
                                                runCatchingCancellable { ChatDb.get(context).writable.execSQL("VACUUM") }
                                                NosihRuntime.init(context)
                                            }
                                            lastBenchmark = null
                                            statusBanner = "Hard wipe complete: all personal data & LoRA weights erased, DB vacuumed, and Fully Offline mode restored."
                                            refresh()
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (t: Throwable) {
                                            statusBanner = "Hard wipe error: ${t.message}"
                                        } finally {
                                            busyMessage = null
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                // =========================================================================
                // TAB 5: CROSS-APP AGENT CONTROL (VIRTUALDISPLAY, TASKS, TRIGGERS, TEACH, BACKUP)
                // =========================================================================
                5 -> {
                    val vdisplayEngine = NosihRuntime.lazyVirtualDisplay.current
                    val resText = "${NosihRuntime.lazyVirtualDisplay.width}x${NosihRuntime.lazyVirtualDisplay.height}"
                    val mappedSafety = when (safetyMode) {
                        ExecutionSafetyMode.ASK_BEFORE_SENSITIVE -> AgentSafetyMode.ASK_BEFORE_SENSITIVE
                        ExecutionSafetyMode.AUTONOMOUS -> AgentSafetyMode.AUTONOMOUS
                        ExecutionSafetyMode.STRICT_ASK_ALL -> AgentSafetyMode.STRICT_ASK_ALL
                    }
                    val takeoverBanner = when (val p = pendingInteraction) {
                        is PendingInteraction.PendingApproval -> PendingTakeoverBanner(
                            requestId = p.requestId,
                            title = p.riskCategory.displayLabel,
                            reason = p.reason,
                            targetApp = p.targetAppLabel.ifBlank { p.confirmationRequest.app },
                            riskLevel = "APPROVAL",
                        )
                        is PendingInteraction.PendingTakeover -> PendingTakeoverBanner(
                            requestId = p.requestId,
                            title = p.riskCategory.displayLabel,
                            reason = p.reason,
                            targetApp = p.targetPackage ?: "foreground app",
                            riskLevel = "TAKEOVER",
                        )
                        null -> null
                    }
                    fun mapPhase(phase: NosihTaskPhase): TaskRunStatus = when (phase) {
                        NosihTaskPhase.QUEUED, NosihTaskPhase.PREPARING, NosihTaskPhase.RUNNING -> TaskRunStatus.RUNNING
                        NosihTaskPhase.PAUSED -> TaskRunStatus.PAUSED
                        NosihTaskPhase.WAITING_APPROVAL, NosihTaskPhase.WAITING_TAKEOVER -> TaskRunStatus.WAITING_APPROVAL
                        NosihTaskPhase.COMPLETED -> TaskRunStatus.COMPLETED
                        NosihTaskPhase.STOPPED, NosihTaskPhase.INTERRUPTED -> TaskRunStatus.STOPPED
                        NosihTaskPhase.FAILED -> TaskRunStatus.FAILED
                    }
                    val activeSummary = activeCoordTask?.let { t ->
                        TaskRunSummary(
                            id = t.taskId,
                            title = t.goal,
                            status = mapPhase(t.phase),
                            currentStepText = t.statusLine.ifBlank { t.phase.name },
                            appLabel = t.activePackage.orEmpty(),
                            stepIndex = t.stepIndex,
                            totalSteps = t.maxSteps,
                            canResume = t.canResume,
                            updatedAtMs = t.updatedAtMs,
                        )
                    }
                    val resumableSummaries = coordinatorTasks
                        .filter { it.taskId != activeCoordTask?.taskId && it.canResume }
                        .map { t ->
                            TaskRunSummary(
                                id = t.taskId,
                                title = t.goal,
                                status = mapPhase(t.phase),
                                currentStepText = t.statusLine.ifBlank { t.stopReason ?: "Stopped" },
                                appLabel = t.activePackage.orEmpty(),
                                stepIndex = t.stepIndex,
                                totalSteps = t.maxSteps,
                                canResume = true,
                                updatedAtMs = t.updatedAtMs,
                            )
                        }
                    val triggerSummaries = scheduledTriggers.map { tr ->
                        val sched = tr.calendarTime
                            ?: tr.intervalMs?.let { "Every ${(it / 60_000L).coerceAtLeast(1L)}m" }
                            ?: "One-shot"
                        TriggerSummary(
                            id = tr.id,
                            title = tr.goal.take(64),
                            scheduleText = sched,
                            enabled = tr.enabled,
                            category = if (tr.reminderText != null) "Reminder" else "Automated",
                        )
                    }
                    val controlUiState = AgentControlUiState(
                        virtualDisplayActive = vdisplayActive || vdisplayEngine != null,
                        virtualDisplayResolution = resText,
                        virtualDisplayFps = 10,
                        floatingPipVisible = floatingPipVisible,
                        pocketGuardEnabled = pocketGuardEnabled,
                        safetyMode = mappedSafety,
                        pendingTakeover = takeoverBanner,
                        activeTask = activeSummary,
                        resumableTasks = resumableSummaries,
                        triggers = triggerSummaries,
                        isTeaching = teachState.isRecording,
                        teachingGoal = teachState.session.goal,
                        teachingStepsRecorded = teachState.stepCount,
                        taughtRoutes = taughtRoutes,
                        crystallizedSkillCount = crystallizedSkillCount,
                        nightLoraTrajectoryCount = nightLoraTrajectoryCount,
                        backupSummary = BackupSummary(
                            lastBackupFileName = latestBackupName,
                            lastBackupAtMs = latestBackupAtMs,
                            lastBackupSizeKb = latestBackupSizeKb,
                            totalBackupsCount = backupsCount,
                            lastStatusText = backupStatusText,
                            busy = backupBusy,
                        ),
                    )
                    nosihAgentControlTabItems(
                        state = controlUiState,
                        actions = object : AgentControlActions {
                            override fun onToggleVirtualDisplay(enabled: Boolean) {
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        if (enabled) runCatchingCancellable { NosihRuntime.lazyVirtualDisplay.get() }
                                        else runCatchingCancellable { NosihRuntime.lazyVirtualDisplay.release() }
                                    }
                                    vdisplayActive = NosihRuntime.lazyVirtualDisplay.isCreated
                                    statusBanner = if (vdisplayActive) "Hidden VirtualDisplay active ($resText)" else "Hidden VirtualDisplay released"
                                }
                            }
                            override fun onToggleFloatingPip(visible: Boolean) {
                                NosihRuntime.floatingPipVisible.value = visible
                                pipMinimized = false
                            }
                            override fun onTogglePocketGuard(enabled: Boolean) {
                                NosihRuntime.pocketGuardEnabled.value = enabled
                                if (!enabled) NosihRuntime.pocketGuard.shutdown()
                            }
                            override fun onSelectSafetyMode(mode: AgentSafetyMode) {
                                val mapped = when (mode) {
                                    AgentSafetyMode.ASK_BEFORE_SENSITIVE -> ExecutionSafetyMode.ASK_BEFORE_SENSITIVE
                                    AgentSafetyMode.AUTONOMOUS -> ExecutionSafetyMode.AUTONOMOUS
                                    AgentSafetyMode.STRICT_ASK_ALL -> ExecutionSafetyMode.STRICT_ASK_ALL
                                }
                                NosihRuntime.humanTakeoverController.setSafetyMode(mapped)
                            }
                            override fun onApproveTakeover(requestId: String) {
                                if (!NosihRuntime.humanTakeoverController.submitApproval(requestId, ConfirmChoice.Once)) {
                                    NosihRuntime.humanTakeoverController.submitHandBack(requestId, userFinished = true, outcome = HandBackOutcome.complete)
                                }
                            }
                            override fun onDenyTakeover(requestId: String) {
                                if (!NosihRuntime.humanTakeoverController.submitApproval(requestId, ConfirmChoice.Deny)) {
                                    NosihRuntime.humanTakeoverController.submitHandBack(requestId, userFinished = false, outcome = HandBackOutcome.aborted)
                                }
                            }
                            override fun onManualTakeover(requestId: String) {
                                context.startActivity(NosihTakeoverActivity.createIntent(context, requestId))
                            }
                            override fun onSteerActiveTask(taskId: String, instruction: String) {
                                NosihRuntime.taskCoordinator.steerActiveTask(instruction, taskId)
                                statusBanner = "Steer sent to active task: $instruction"
                            }
                            override fun onStopActiveTask(taskId: String) {
                                NosihRuntime.taskCoordinator.stopTask(taskId, "Stopped from NOSIH Control Hub")
                            }
                            override fun onResumeTask(taskId: String) {
                                NosihRuntime.taskCoordinator.resumeTask(taskId)
                                statusBanner = "Resuming saved task checkpoint..."
                            }
                            override fun onToggleTrigger(triggerId: String, enabled: Boolean) {
                                scope.launch(Dispatchers.IO) {
                                    val threadId = scheduledTriggers.firstOrNull { it.id == triggerId }?.threadId
                                        ?: com.nosih.taskengine.NosihTaskRequest.DEFAULT_THREAD_ID
                                    NosihRuntime.triggerRuntime.setEnabled(threadId, triggerId, enabled)
                                }
                            }
                            override fun onAddPresetTrigger(presetId: String) {
                                scope.launch(Dispatchers.IO) {
                                    when (presetId) {
                                        "morning_digest" -> NosihRuntime.triggerRuntime.scheduleCalendarRecurring(
                                            goal = "Prepare local NOSIH morning briefing from encrypted PKG & notifications",
                                            clocks = listOf("08:00"),
                                        )
                                        "night_evolution" -> NosihRuntime.triggerRuntime.scheduleCalendarRecurring(
                                            goal = "Run Night Evolution PKG consolidation and on-device LoRA check",
                                            clocks = listOf("02:00"),
                                        )
                                        else -> NosihRuntime.triggerRuntime.scheduleIntervalRecurring(
                                            goal = "Check high-priority local reminders and open commitments",
                                            intervalMs = 2L * 60L * 60L * 1000L,
                                        )
                                    }
                                }
                                statusBanner = "Scheduled local trigger preset ($presetId)"
                            }
                            override fun onStartTeachDemo(goal: String, targetPackage: String?) {
                                NosihRuntime.teachRuntime.startTeaching(goal, targetPackage)
                                statusBanner = "Teaching mode started: perform steps on screen"
                            }
                            override fun onStopAndCompileTeachDemo() {
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        NosihRuntime.teachRuntime.stopAndCompileRoute()
                                    }
                                    refresh()
                                    statusBanner = "Compiled taught demonstration into reusable route + SKILL.md"
                                }
                            }
                            override fun onCancelTeachDemo() {
                                NosihRuntime.teachRuntime.cancel("Cancelled by user")
                            }
                            override fun onReplayTaughtRoute(routeId: String) {
                                val submitted = NosihRuntime.replayRouteOnVirtualDisplay(routeId)
                                statusBanner = if (submitted != null) "Replaying route on hidden VirtualDisplay ($submitted)" else "Route not found"
                            }
                            override fun onExportEncryptedBackup(passphrase: String) {
                                scope.launch {
                                    backupBusy = true
                                    val result = withContext(Dispatchers.IO) {
                                        runCatchingCancellable {
                                            val chars = passphrase.toCharArray()
                                            try { NosihRuntime.backupEngine.createBackup(chars) } finally { chars.fill('\u0000') }
                                        }
                                    }
                                    backupBusy = false
                                    backupStatusText = result.fold(
                                        onSuccess = { "Exported ${it.archiveFile.name} (${it.manifest.entries.size} items, AES-256-GCM)" },
                                        onFailure = { "Backup failed: ${it.message ?: it.javaClass.simpleName}" },
                                    )
                                    refresh()
                                }
                            }
                            override fun onInspectLatestBackup(passphrase: String) {
                                scope.launch {
                                    backupBusy = true
                                    val result = withContext(Dispatchers.IO) {
                                        runCatchingCancellable {
                                            val file = NosihRuntime.backupEngine.listLocalBackups().firstOrNull()
                                                ?: error("No local .nosihbak archive found")
                                            val chars = passphrase.toCharArray()
                                            try { NosihRuntime.backupEngine.inspectBackup(file, chars) } finally { chars.fill('\u0000') }
                                        }
                                    }
                                    backupBusy = false
                                    backupStatusText = result.fold(
                                        onSuccess = { if (it.valid) "Verified ${it.verifiedEntries} entries · SHA-256 OK" else "Verification warning: ${it.errorMessage ?: "mismatch"}" },
                                        onFailure = { "Inspect failed: ${it.message ?: it.javaClass.simpleName}" },
                                    )
                                }
                            }
                            override fun onRestoreLatestBackup(passphrase: String) {
                                scope.launch {
                                    backupBusy = true
                                    val result = withContext(Dispatchers.IO) {
                                        runCatchingCancellable {
                                            val file = NosihRuntime.backupEngine.listLocalBackups().firstOrNull()
                                                ?: error("No local .nosihbak archive found")
                                            val chars = passphrase.toCharArray()
                                            try { NosihRuntime.backupEngine.restoreBackup(file, chars) } finally { chars.fill('\u0000') }
                                        }
                                    }
                                    backupBusy = false
                                    backupStatusText = result.fold(
                                        onSuccess = { "Restored ${it.filesRestored} files & ${it.kgNodesRestored} KG nodes (${it.message})" },
                                        onFailure = { "Restore failed: ${it.message ?: it.javaClass.simpleName}" },
                                    )
                                    refresh()
                                }
                            }
                        },
                    )
                }
            }
        }
    }
    val emptyPipFrames = remember { kotlinx.coroutines.flow.MutableStateFlow<android.graphics.Bitmap?>(null) }
    val pipFrame by (NosihRuntime.lazyVirtualDisplay.current?.frames ?: emptyPipFrames).collectAsState()
    if (floatingPipVisible) {
        NosihAgentPipOverlay(
            pip = NosihPipUiState(
                visible = true,
                expanded = pipExpanded,
                minimized = pipMinimized,
                mode = when {
                    pendingInteraction != null -> NosihPipMode.NEEDS_USER
                    globalAgentsPaused || allSensorsAndAgentsPaused -> NosihPipMode.PAUSED
                    else -> NosihPipMode.WORKING
                },
                statusLabel = activeCoordTask?.statusLine ?: "NOSIH Hidden Display",
                activeAppName = activeCoordTask?.activePackage,
            ),
            frame = pipFrame,
            pipInput = NosihRuntime.activePipInput(),
            onExpand = { pipExpanded = true },
            onCollapse = { pipExpanded = false },
            onMinimize = { pipMinimized = true },
            onReopen = { pipMinimized = false },
            onTogglePause = {
                if (NosihRuntime.taskCoordinator.globalPaused.value) NosihRuntime.taskCoordinator.resumeAll()
                else NosihRuntime.taskCoordinator.pauseAll()
            },
            onStop = { NosihRuntime.taskCoordinator.stopTask() },
            onHumanTakeover = {
                pendingInteraction?.let { context.startActivity(NosihTakeoverActivity.createIntent(context, it.requestId)) }
            },
        )
    }

    if (pendingExternalApiConsent) {
        AlertDialog(
            onDismissRequest = { pendingExternalApiConsent = false },
            title = { Text("Authorize External AI API?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "NOSIH defaults to Fully Offline and never silently switches to cloud AI. " +
                        "Enabling External AI API Mode authorizes explicitly configured external providers " +
                        "to process prompts when selected. Personal Knowledge Graph encryption remains local.",
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingExternalApiConsent = false
                        val ok = NosihRuntime.setOperatingMode(
                            mode = NosihOperatingMode.EXTERNAL_API_AUTHORIZED,
                            explicitUserAuthorization = true,
                        )
                        statusBanner = if (ok) {
                            "Privacy Mode switched to: ${NosihOperatingMode.EXTERNAL_API_AUTHORIZED.label} (user-authorized)."
                        } else {
                            "Mode switch requires explicit authorization."
                        }
                    },
                ) {
                    Text("Authorize External API", fontWeight = FontWeight.Bold, color = c.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingExternalApiConsent = false }) {
                    Text("Stay Local")
                }
            },
        )
    }
    }
}

@Composable
private fun BannerRow(text: String, isAccent: Boolean) {
    val c = pu
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .nosihMetallicCard(
                radius = 16.dp,
                accentRim = isAccent,
                containerColor = if (isAccent) c.accentSoft else c.surface,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(text, fontSize = 12.sp, color = if (isAccent) c.accentText else c.text)
    }
}

@Composable
private fun BudgetStepperRow(
    label: String,
    valueLabel: String,
    canDecrease: Boolean,
    canIncrease: Boolean,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
) {
    val c = pu
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 12.sp, color = c.textSub)
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (canDecrease) c.chip else c.sunken)
                    .clickable(enabled = canDecrease, onClick = onDecrease)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text("−", style = MonoStyle, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (canDecrease) c.text else c.textSub)
            }
            Text(valueLabel, style = MonoStyle, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = c.text)
            Box(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (canIncrease) c.chip else c.sunken)
                    .clickable(enabled = canIncrease, onClick = onIncrease)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text("+", style = MonoStyle, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (canIncrease) c.text else c.textSub)
            }
        }
    }
}

@Composable
private fun SmallRuleToggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = pu
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 11.sp, color = c.textSub)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun NosihCard(
    title: String,
    content: @Composable () -> Unit,
) {
    val c = pu
    Column(
        Modifier
            .fillMaxWidth()
            .nosihMetallicCard(radius = 20.dp)
            .padding(16.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier
                    .width(3.dp)
                    .height(15.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(c.haloStart, c.haloEnd),
                        ),
                    ),
            )
            Text(title, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = c.text)
        }
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
private fun MetricRow(label: String, value: String) {
    val c = pu
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, fontSize = 12.5.sp, color = c.textSub)
        Spacer(Modifier.width(8.dp))
        Text(
            value,
            style = MonoStyle,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = c.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ActionButton(
    label: String,
    enabled: Boolean,
    primary: Boolean,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val c = pu
    val bg = when {
        danger -> c.dangerSoft
        primary -> c.primary
        else -> c.chip
    }
    val fg = when {
        danger -> c.danger
        primary -> c.onPrimary
        else -> c.text
    }
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (enabled) bg else c.chip)
            .then(
                when {
                    danger -> Modifier.border(1.dp, c.dangerBorder, shape)
                    primary -> Modifier.border(1.dp, c.silver.copy(alpha = if (c.dark) 0.45f else 0.3f), shape)
                    else -> Modifier.border(1.dp, nosihMetallicBorderBrush(accentRim = false), shape)
                },
            )
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (enabled) fg else c.textSub)
    }
}

private fun formatTs(ms: Long): String =
    SimpleDateFormat("MMM d, HH:mm", Locale.US).format(Date(ms))
