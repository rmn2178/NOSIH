package com.nosih

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.nosih.agent.AgentActionPolicy
import com.nosih.agent.MultiStepTaskEngine
import com.nosih.agent.ProactiveBriefingEngine
import com.nosih.app.AppGraph
import com.nosih.app.ReadAloud
import com.nosih.backup.NosihBackupEngine
import com.nosih.benchmark.NosihBenchmarkSuite
import com.nosih.bridge.NosihCoreChatModelBridge
import com.nosih.bridge.NosihCoreToolBridge
import com.nosih.compute.AdaptiveComputeOrchestrator
import com.nosih.context.ContextIntelligenceEngine
import com.nosih.core.action.ApprovalSettings
import com.nosih.core.agent.AgentLoop
import com.nosih.core.agent.SystemPrompt
import com.nosih.core.agent.TaskState
import com.nosih.core.assembly.toolDispatcher
import com.nosih.core.learn.replay.RouteMatcher
import com.nosih.core.model.ModelRole
import com.nosih.core.run.ManualControl
import com.nosih.core.run.RunId
import com.nosih.core.run.RunInbox
import com.nosih.core.run.RunInput
import com.nosih.core.run.RunSpec
import com.nosih.core.safety.gate.ConfirmationGate
import com.nosih.core.safety.gate.IrrevAction
import com.nosih.core.trigger.TriggerDefinition
import com.nosih.diagnostics.DeviceSelfCheckEngine
import com.nosih.engine.nosih.LocalInferenceTuningSnapshot
import com.nosih.engine.nosih.NosihAgentBridge
import com.nosih.evolution.NightEvolutionEngine
import com.nosih.evolution.NightLoraTrainer
import com.nosih.evolution.PersonalizedStyleComparisonEngine
import com.nosih.kg.HybridMemoryRetriever
import com.nosih.kg.SqliteKnowledgeGraphStore
import com.nosih.learn.CompletedTaskTrace
import com.nosih.learn.NosihProactiveTriageStore
import com.nosih.learn.NosihRouteAndScreenMapStore
import com.nosih.learn.NosihTeachRuntime
import com.nosih.learn.SkillCrystallizationBridge
import com.nosih.learn.TracedToolStep
import com.nosih.llm.LocalLlmConfig
import com.nosih.llm.LocalOnDeviceModelClient
import com.nosih.llm.ModelRegistryManager
import com.nosih.pocket.NosihPocketGuard
import com.nosih.privacy.EncryptedStorageCodec
import com.nosih.privacy.NosihOperatingMode
import com.nosih.privacy.PrivacyGuardian
import com.nosih.sensor.SensorIntelligenceEngine
import com.nosih.skills.AppSkillRegistry
import com.nosih.takeover.ExecutionSafetyMode
import com.nosih.takeover.HumanTakeoverController
import com.nosih.takeover.TakeoverRiskCategory
import com.nosih.taskengine.AdpfThermalPerformanceBridge
import com.nosih.taskengine.EncryptedFileTriggerStore
import com.nosih.taskengine.NosihTaskCoordinator
import com.nosih.taskengine.NosihTaskExecutor
import com.nosih.taskengine.NosihTaskRequest
import com.nosih.taskengine.NosihTaskResult
import com.nosih.taskengine.NosihTaskService
import com.nosih.taskengine.NosihTriggerRuntime
import com.nosih.taskengine.TaskCheckpointStore
import com.nosih.vdisplay.LazyVirtualDisplay
import com.nosih.vdisplay.NosihDisplayBackend
import com.nosih.vdisplay.NosihDisplayBackendFactory
import com.nosih.vdisplay.NosihVirtualDisplayEngine
import com.nosih.vdisplay.VirtualDisplayPipInput
import com.nosih.vdisplay.VirtualScreenPort
import com.nosih.vision.CameraDocumentIntelligenceEngine
import com.nosih.voice.VoiceAccessibilityBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Process-wide NOSIH Personal Intelligence & Cross-App Agentic runtime graph.
 *
 * Unifies:
 *  - NOSIH Core Intelligence (Flagship LFM2.5-8B-A1B MoE via LocalOnDeviceModelClient, 8-slot Model Ecosystem,
 *    Encrypted PKG, Hybrid RRF, Night Evolution C++17 LoRA + Policy + Style Comparison, Adaptive Compute
 *    Orchestrator, Sensor & Camera/Document Intelligence, 3-Mode Privacy Guardian, Multilingual Voice Bridge)
 *  - Integrated `:nosih-core` Cross-App Agent Engine (AgentLoop, ToolDispatcher, ConfirmationGate, RouteReplay)
 *  - Integrated `:nosih-engine` Full Android Agent Stack via [NosihAgentBridge]
 *  - Hidden VirtualDisplay + Background Accessibility + Floating PiP Preview (`com.nosih.vdisplay`)
 *  - Foreground `NosihTaskService`, Encrypted Interrupt/Resume Checkpoints, Scheduled Triggers,
 *    Human-in-the-Loop Takeover, and Pocket Guard (`com.nosih.taskengine`, `com.nosih.takeover`, `com.nosih.pocket`)
 *  - Teach-by-Demonstration, Screen-Map & Skill Crystallization -> PKG + Night-LoRA, Proactive Triage,
 *    and PBKDF2 + AES-256-GCM Local Backup/Restore (`com.nosih.learn`, `com.nosih.backup`)
 */
object NosihRuntime {
    private const val TAG = "NosihRuntime"
    private const val CHANNEL_TRIGGER_REMINDERS = "nosih_trigger_reminders"
    private const val POCKET_COMPLETION_FALLBACK_DELAY_MS = 400L
    private val runtimeIoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pendingPocketCompletions = ConcurrentHashMap<String, Job>()

    @Volatile
    private var initialized = false

    val isReady: Boolean get() = initialized

    lateinit var vaultCipher: EncryptedStorageCodec
        private set
    lateinit var orchestrator: AdaptiveComputeOrchestrator
        private set
    lateinit var knowledgeGraph: SqliteKnowledgeGraphStore
        private set
    lateinit var hybridRetriever: HybridMemoryRetriever
        private set
    lateinit var privacyGuardian: PrivacyGuardian
        private set
    lateinit var sensorEngine: SensorIntelligenceEngine
        private set
    lateinit var cameraDocumentEngine: CameraDocumentIntelligenceEngine
        private set
    lateinit var contextEngine: ContextIntelligenceEngine
        private set
    lateinit var modelRegistry: ModelRegistryManager
        private set
    lateinit var loraTrainer: NightLoraTrainer
        private set
    lateinit var localLlmClient: LocalOnDeviceModelClient
        private set
    lateinit var evolutionEngine: NightEvolutionEngine
        private set
    lateinit var styleComparisonEngine: PersonalizedStyleComparisonEngine
        private set
    lateinit var benchmarkSuite: NosihBenchmarkSuite
        private set
    lateinit var actionPolicy: AgentActionPolicy
        private set
    lateinit var multiStepEngine: MultiStepTaskEngine
        private set
    lateinit var skillRegistry: AppSkillRegistry
        private set
    lateinit var selfCheckEngine: DeviceSelfCheckEngine
        private set
    lateinit var briefingEngine: ProactiveBriefingEngine
        private set
    lateinit var voiceBridge: VoiceAccessibilityBridge
        private set

    // === Unified NOSIH Cross-App Agent Control & Background Execution Stack ===
    lateinit var coreChatModelBridge: NosihCoreChatModelBridge
        private set
    lateinit var coreToolBridge: NosihCoreToolBridge
        private set
    lateinit var displayBackend: NosihDisplayBackend
        private set
    lateinit var lazyVirtualDisplay: LazyVirtualDisplay
        private set
    lateinit var virtualScreenPort: VirtualScreenPort
        private set
    lateinit var manualControl: ManualControl
        private set
    lateinit var pocketGuard: NosihPocketGuard
        private set
    lateinit var humanTakeoverController: HumanTakeoverController
        private set
    lateinit var taskCheckpointStore: TaskCheckpointStore
        private set
    lateinit var triggerStore: EncryptedFileTriggerStore
        private set
    lateinit var adpfBridge: AdpfThermalPerformanceBridge
        private set
    lateinit var taskCoordinator: NosihTaskCoordinator
        private set
    lateinit var triggerRuntime: NosihTriggerRuntime
        private set
    lateinit var routeAndScreenMapStore: NosihRouteAndScreenMapStore
        private set
    lateinit var skillCrystallizationBridge: SkillCrystallizationBridge
        private set
    lateinit var teachRuntime: NosihTeachRuntime
        private set
    lateinit var proactiveTriageStore: NosihProactiveTriageStore
        private set
    lateinit var backupEngine: NosihBackupEngine
        private set

    /** Strict zero-cloud external AI API toggle (`!mode.allowsExternalAiApi`; synced with PrivacyGuardian). */
    val localOnlyMode = MutableStateFlow(true)

    /** General web retrieval block (`!mode.allowsWebRetrieval`: true in `FULLY_OFFLINE`, false in `LOCAL_PLUS_INTERNET` / `EXTERNAL_API_AUTHORIZED`). */
    val webRetrievalBlocked = MutableStateFlow(true)

    /** Live toggle for showing the floating PiP virtual display preview in Compose. */
    val floatingPipVisible = MutableStateFlow(false)

    /** Live toggle for enabling Pocket Guard during unattended background automation. */
    val pocketGuardEnabled = MutableStateFlow(true)

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val app = context.applicationContext
            vaultCipher = EncryptedStorageCodec()
            orchestrator = AdaptiveComputeOrchestrator(app)
            knowledgeGraph = SqliteKnowledgeGraphStore(app, vaultCipher)
            hybridRetriever = HybridMemoryRetriever(AppGraph.memories, knowledgeGraph)
            privacyGuardian = PrivacyGuardian(app)
            localOnlyMode.value = !privacyGuardian.isExternalAiAuthorized()
            webRetrievalBlocked.value = !privacyGuardian.isWebRetrievalAllowed()

            sensorEngine = SensorIntelligenceEngine(app)
            cameraDocumentEngine = CameraDocumentIntelligenceEngine(
                context = app,
                kgStore = knowledgeGraph,
                privacyGuardian = privacyGuardian,
                sensorEngine = sensorEngine,
            )
            contextEngine = ContextIntelligenceEngine(
                context = app,
                memoryStore = AppGraph.memories,
                privacyGuardian = privacyGuardian,
                orchestrator = orchestrator,
                sensorEngine = sensorEngine,
            )
            modelRegistry = ModelRegistryManager(app)
            loraTrainer = NightLoraTrainer(app, orchestrator)
            skillRegistry = AppSkillRegistry(app)

            // Learning, Skill Crystallization -> PKG + Night-LoRA, Proactive Triage & Backup
            routeAndScreenMapStore = NosihRouteAndScreenMapStore(
                context = app,
                privacyGuardian = privacyGuardian,
                storageCodec = vaultCipher,
            )
            skillCrystallizationBridge = SkillCrystallizationBridge(
                context = app,
                appSkillRegistry = skillRegistry,
                knowledgeGraphStore = knowledgeGraph,
                privacyGuardian = privacyGuardian,
                storageCodec = vaultCipher,
            )
            teachRuntime = NosihTeachRuntime(
                context = app,
                routeAndScreenMapStore = routeAndScreenMapStore,
                personalSkills = skillCrystallizationBridge.personalSkillStore,
                privacyGuardian = privacyGuardian,
                crystallizationBridge = skillCrystallizationBridge,
                storageCodec = vaultCipher,
            )
            proactiveTriageStore = NosihProactiveTriageStore(
                context = app,
                privacyGuardian = privacyGuardian,
                storageCodec = vaultCipher,
            )
            backupEngine = NosihBackupEngine(
                context = app,
                knowledgeGraphStore = knowledgeGraph,
                privacyGuardian = privacyGuardian,
                storageCodec = vaultCipher,
            )

            val configProvider: () -> LocalLlmConfig = {
                val ckpt = loraTrainer.latestCheckpointFile()
                LocalLlmConfig(
                    activeLoraCheckpointPath = ckpt.takeIf { it.exists() }?.absolutePath,
                )
            }
            localLlmClient = LocalOnDeviceModelClient(
                context = app,
                http = AppGraph.http,
                configProvider = configProvider,
                retriever = hybridRetriever,
                contextEngine = contextEngine,
                orchestrator = orchestrator,
            )
            evolutionEngine = NightEvolutionEngine(
                context = app,
                memoryStore = AppGraph.memories,
                kgStore = knowledgeGraph,
                retriever = hybridRetriever,
                privacyGuardian = privacyGuardian,
                orchestrator = orchestrator,
                loraTrainer = loraTrainer,
                extraTrainingSamplesProvider = {
                    skillCrystallizationBridge.readLoraTrainingSamples(limit = 24)
                },
                onAdapterPromoted = {
                    modelRegistry.archiveLatestAdapter()
                    localLlmClient.invalidateCachedSession()
                },
            )
            styleComparisonEngine = PersonalizedStyleComparisonEngine(
                context = app,
                orchestrator = orchestrator,
                loraTrainer = loraTrainer,
            )
            benchmarkSuite = NosihBenchmarkSuite(
                context = app,
                memoryStore = AppGraph.memories,
                retriever = hybridRetriever,
                orchestrator = orchestrator,
                loraTrainer = loraTrainer,
                modelRegistry = modelRegistry,
            )
            actionPolicy = AgentActionPolicy(privacyGuardian)
            multiStepEngine = MultiStepTaskEngine(app, actionPolicy)

            // === Hidden VirtualDisplay + Background Accessibility ScreenPort ===
            manualControl = ManualControl()
            displayBackend = NosihDisplayBackendFactory.create(app)
            val displayManager = app.getSystemService(DisplayManager::class.java)
            val viewport = NosihVirtualDisplayEngine.defaultViewport(app)
            lazyVirtualDisplay = LazyVirtualDisplay(
                initialWidth = viewport.width,
                initialHeight = viewport.height,
                create = {
                    NosihVirtualDisplayEngine(
                        backend = displayBackend,
                        bufferWidth = viewport.width,
                        bufferHeight = viewport.height,
                        dpi = viewport.dpi,
                        displayManager = displayManager,
                    )
                },
            )

            selfCheckEngine = DeviceSelfCheckEngine(
                context = app,
                orchestrator = orchestrator,
                knowledgeGraph = knowledgeGraph,
                privacyGuardian = privacyGuardian,
                vaultCipher = vaultCipher,
                modelRegistry = modelRegistry,
                displayBackendProvider = { displayBackend },
            )
            briefingEngine = ProactiveBriefingEngine(contextEngine, knowledgeGraph, evolutionEngine)
            voiceBridge = VoiceAccessibilityBridge(app)

            // === `:nosih-core` Local-LLM & Personal Intelligence Tool Bridges ===
            coreChatModelBridge = NosihCoreChatModelBridge(
                localClient = localLlmClient,
                configProvider = configProvider,
                retriever = hybridRetriever,
                contextEngine = contextEngine,
                orchestrator = orchestrator,
                localOnlyMode = { localOnlyMode.value },
            )
            coreToolBridge = NosihCoreToolBridge(
                context = app,
                hybridRetriever = hybridRetriever,
                kgStore = knowledgeGraph,
                memoryStore = AppGraph.memories,
                contextEngine = contextEngine,
                orchestrator = orchestrator,
                privacyGuardian = privacyGuardian,
                actionPolicy = actionPolicy,
                evolutionEngine = evolutionEngine,
                loraTrainer = loraTrainer,
                modelRegistry = modelRegistry,
                localOnlyMode = { localOnlyMode.value },
                multiStepEngine = multiStepEngine,
            )

            virtualScreenPort = VirtualScreenPort(
                context = app,
                display = lazyVirtualDisplay,
                backend = displayBackend,
                privacyGuardian = privacyGuardian,
                actionPolicy = actionPolicy,
                isHandedOver = { humanTakeoverController.pendingInteraction.value != null },
            )

            // === Pocket Guard, Human Takeover, Foreground TaskService & Scheduled Triggers ===
            pocketGuard = NosihPocketGuard(app)
            humanTakeoverController = HumanTakeoverController(
                context = app,
                actionPolicy = actionPolicy,
                privacyGuardian = privacyGuardian,
                onTakeoverActiveChanged = { active ->
                    if (active) pocketGuard.onTakeoverStarted() else pocketGuard.onTakeoverEnded()
                },
            )
            taskCheckpointStore = TaskCheckpointStore(
                file = File(app.filesDir, "nosih/task_checkpoints.enc.json"),
                codec = vaultCipher,
            )
            triggerStore = EncryptedFileTriggerStore(
                file = File(app.filesDir, "nosih/triggers.enc.json"),
                codec = vaultCipher,
            )
            adpfBridge = AdpfThermalPerformanceBridge(app)
            taskCoordinator = NosihTaskCoordinator(
                checkpointStore = taskCheckpointStore,
                takeoverController = humanTakeoverController,
                orchestrator = orchestrator,
                executor = buildCoreAgentExecutor(app),
                onForegroundStateNeeded = { hasActive, primary ->
                    if (hasActive) NosihTaskService.startForActiveTask(app, primary?.taskId)
                },
                onTaskPocketLifecycle = { taskId, started, unattended ->
                    if (started) {
                        pendingPocketCompletions.remove(taskId)?.cancel()
                        if (pocketGuardEnabled.value) {
                            pocketGuard.onTaskStarted(taskId, unattended)
                        }
                    } else {
                        // Let NosihTaskService observe activeTask == null first so it releases the WakeLock
                        // atomically with pocketGuard.onTaskCompleted(taskId, releaseWakeLock). Keep an
                        // idempotent fallback for headless runs where NosihTaskService did not start.
                        pendingPocketCompletions.remove(taskId)?.cancel()
                        val guard = pocketGuard
                        val fallbackJob = runtimeIoScope.launch {
                            delay(POCKET_COMPLETION_FALLBACK_DELAY_MS)
                            runCatching { guard.onTaskCompleted(taskId) }
                                .onFailure { err -> Log.w(TAG, "PocketGuard completion fallback failed for $taskId", err) }
                        }
                        pendingPocketCompletions[taskId] = fallbackJob
                        fallbackJob.invokeOnCompletion { pendingPocketCompletions.remove(taskId, fallbackJob) }
                    }
                },
                onTriggerCompleted = { windowKey, succeeded, reason ->
                    if (::triggerRuntime.isInitialized) {
                        triggerRuntime.onTriggeredTaskFinished(windowKey, succeeded, reason)
                    }
                },
                adpfBridge = adpfBridge,
            )
            NosihTaskService.attachDependencies(
                taskCoordinator = taskCoordinator,
                humanTakeoverController = humanTakeoverController,
                nosihPocketGuard = pocketGuard,
            )

            triggerRuntime = NosihTriggerRuntime(
                context = app,
                store = triggerStore,
                coordinator = taskCoordinator,
                onReminderDelivered = { trigger ->
                    val text = trigger.reminderText?.takeIf { it.isNotBlank() } ?: trigger.goal
                    runCatching { postTriggerReminderNotification(app, trigger, text) }
                    runCatching { voiceBridge.speak(text) }
                },
            )

            // === Attach Deep NOSIH Brain Bridge into Full `:nosih-engine` Agent Runtime ===
            NosihAgentBridge.attach(
                localChatModelProvider = { role, _ ->
                    when (role) {
                        ModelRole.Main, ModelRole.Light -> coreChatModelBridge
                        ModelRole.Vision -> null
                    }
                },
                externalToolsProvider = { coreToolBridge.tools() },
                externalPromptSectionsProvider = { coreToolBridge.promptSections() },
                privacyAppGuard = { packageName, action ->
                    val isReadAction = action == "read_screen" || action == "read_notification"
                    when {
                        privacyGuardian.allSensorsAndAgentsPaused.value ->
                            "Blocked by NOSIH PrivacyGuardian: all sensors & agents are paused by user kill-switch"
                        isReadAction && !privacyGuardian.isAllowedForReadContext(packageName) ->
                            "Blocked by NOSIH PrivacyGuardian: context reading disabled for $packageName"
                        !isReadAction && !privacyGuardian.isAllowedForUiControl(packageName) ->
                            "Blocked by NOSIH PrivacyGuardian: UI control disabled for $packageName"
                        else -> null
                    }
                },
                onTaskTrajectoryCompleted = { goal, finalAnswer, succeeded, stepsJson ->
                    if (succeeded) {
                        runCatching {
                            skillCrystallizationBridge.crystallizeCompletedTask(
                                CompletedTaskTrace(
                                    taskId = "nosih_engine_${System.currentTimeMillis()}",
                                    goal = goal,
                                    appName = "NOSIH Engine Agent",
                                    packageName = app.packageName,
                                    planSummary = goal,
                                    steps = listOf(
                                        TracedToolStep(
                                            toolName = "nosih_engine_agent",
                                            argsSummary = stepsJson.take(400),
                                            outcomeSummary = finalAnswer.orEmpty().take(240),
                                            packageName = app.packageName,
                                        ),
                                    ),
                                    finalOutcome = finalAnswer.orEmpty(),
                                    succeeded = true,
                                ),
                            )
                        }
                    }
                },
                preferLocalOnDeviceModel = { localOnlyMode.value || !privacyGuardian.isExternalAiAuthorized() },
                allowExternalNetwork = { privacyGuardian.isWebRetrievalAllowed() },
                localInferenceTuningProvider = {
                    val plan = orchestrator.latestExecutionPlan.value
                    LocalInferenceTuningSnapshot(
                        activeBackendLabel = "${plan.prefillBackend} / ${plan.decodeBackend}",
                        contextWindowTokens = plan.contextSizeTokens,
                        kvCacheQuant = plan.kvCacheQuant.llamaCppFlag,
                        cachePromptEnabled = true,
                        gpuOffloadLayers = plan.gpuOffloadLayers,
                        decodeThreads = plan.decodeThreads,
                        maxOutputTokens = 1024,
                    )
                },
            )

            // Perform fast deterministic seeding & directory prep synchronously before flipping initialized = true.
            val guardian = privacyGuardian
            val registry = modelRegistry
            runCatching { guardian.seedDefaultAppRules() }
                .onFailure { err -> Log.w(TAG, "Failed to seed default PrivacyGuardian rules", err) }
            runCatching { registry.ensureDirectories() }
                .onFailure { err -> Log.w(TAG, "Failed to prepare model directories", err) }

            initialized = true

            // Offload heavier startup recovery, compute evaluation, and alarm scheduling to Dispatchers.IO.
            val teach = teachRuntime
            val orch = orchestrator
            val coord = taskCoordinator
            val triggers = triggerRuntime
            runtimeIoScope.launch {
                runCatching { teach.recover() }
                    .onFailure { err -> Log.w(TAG, "Failed to recover teach sessions on startup", err) }
                runCatching { orch.evaluate(localOnly = localOnlyMode.value) }
                    .onFailure { err -> Log.w(TAG, "Failed to evaluate initial compute plan", err) }
                runCatching { coord.recoverInterruptedTasks() }
                    .onFailure { err -> Log.w(TAG, "Failed to recover interrupted tasks on startup", err) }
                runCatching { triggers.startOrRearm() }
                    .onFailure { err -> Log.w(TAG, "Failed to start or rearm scheduled triggers on startup", err) }
            }
        }
    }

    private fun postTriggerReminderNotification(
        app: Context,
        trigger: TriggerDefinition,
        text: String,
    ) {
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_TRIGGER_REMINDERS,
            "NOSIH Scheduled Reminders",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Fixed reminders triggered by NOSIH schedules."
            enableVibration(true)
        }
        nm.createNotificationChannel(channel)

        val openPending = PendingIntent.getActivity(
            app,
            trigger.id.hashCode(),
            NosihTaskService.mainActivityIntent(app, trigger.threadId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(app, CHANNEL_TRIGGER_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_nosih)
            .setContentTitle("NOSIH Reminder")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val notificationId = 3400 + (trigger.id.hashCode() and 0x0FFF)
        runCatching { nm.notify(notificationId, notification) }
    }

    /**
     * Switches NOSIH's strict 3-mode privacy architecture and synchronizes [localOnlyMode].
     * External AI API authorization always requires explicit user consent.
     */
    fun setOperatingMode(
        mode: NosihOperatingMode,
        explicitUserAuthorization: Boolean = (mode != NosihOperatingMode.EXTERNAL_API_AUTHORIZED),
        authorizedProvider: String? = null,
    ): Boolean {
        if (!initialized) return false
        val applied = privacyGuardian.setOperatingMode(
            mode = mode,
            explicitUserAuthorization = explicitUserAuthorization,
            authorizedProvider = authorizedProvider,
        )
        if (applied) {
            localOnlyMode.value = !mode.allowsExternalAiApi
            webRetrievalBlocked.value = !mode.allowsWebRetrieval
            orchestrator.evaluate(localOnly = localOnlyMode.value)
        }
        return applied
    }

    /** Creates an interactive PiP input adapter bound to the live hidden VirtualDisplay when allocated. */
    fun activePipInput(): VirtualDisplayPipInput? {
        if (!lazyVirtualDisplay.isCreated) return null
        return VirtualDisplayPipInput(
            display = lazyVirtualDisplay,
            backend = displayBackend,
            manualControl = manualControl,
        )
    }

    /** Submits a route replay task to run silently on the hidden VirtualDisplay. */
    fun replayRouteOnVirtualDisplay(routeId: String): String? {
        val route = routeAndScreenMapStore.routes.all().firstOrNull { it.id == routeId } ?: return null
        val label = route.title?.takeIf { it.isNotBlank() } ?: route.template
        val targetPkg = route.packages.firstOrNull().orEmpty().ifBlank { "target app" }
        val goal = "Replay saved NOSIH route '$label' on $targetPkg: ${route.template}"
        return taskCoordinator.submitTask(
            NosihTaskRequest(
                goal = goal,
                unattended = false,
                maxSteps = (route.steps.size * 2).coerceIn(12, 48),
            ),
        )
    }

    private fun buildCoreAgentExecutor(app: Context): NosihTaskExecutor = NosihTaskExecutor { execCtx ->
        execCtx.awaitIfPaused()
        execCtx.checkComputeBudget(localOnly = localOnlyMode.value)
        execCtx.checkpoint(
            stepIndex = execCtx.request.resumeFromCheckpoint?.stepIndex ?: 0,
            statusLine = "Preparing NOSIH local on-device agent loop...",
            activePackage = execCtx.request.resumeFromCheckpoint?.activePackage,
        )

        val dispatcher = toolDispatcher(
            screen = virtualScreenPort,
            stableRefs = true,
            inlineScreen = true,
            externalTools = coreToolBridge.tools(),
            externalPromptSections = coreToolBridge.promptSections(),
        )
        val autonomous = humanTakeoverController.safetyMode.value == ExecutionSafetyMode.AUTONOMOUS
        val inbox = RunInbox()
        val loop = AgentLoop(
            model = coreChatModelBridge,
            tools = dispatcher,
            basePrompt = SystemPrompt.identity(assistant = "NOSIH"),
            maxSteps = execCtx.request.maxSteps,
            gate = { _ ->
                execCtx.awaitIfPaused()
                execCtx.drainSteers().forEach { steer -> inbox.steer(steer.messageId, steer.text) }
                if (execCtx.isStopped()) inbox.cancel()
            },
            screenMaps = routeAndScreenMapStore.screenMaps,
            confirmations = ConfirmationGate(),
            approvals = ApprovalSettings { humanTakeoverController.safetyMode.value == ExecutionSafetyMode.AUTONOMOUS },
            confirmTimeoutMs = HumanTakeoverController.DEFAULT_APPROVAL_TIMEOUT_MS + 5_000L,
            selfPackage = app.packageName,
            routes = RouteMatcher(
                model = coreChatModelBridge,
                store = routeAndScreenMapStore.routes,
                knowledge = null,
            ),
            autonomous = autonomous,
            streamReplies = true,
        )

        val effectiveGoal = execCtx.resumePrompt ?: execCtx.goal
        val spec = RunSpec(
            id = RunId(execCtx.taskId),
            goal = effectiveGoal,
            threadId = execCtx.threadId,
            provenance = execCtx.request.provenance,
        )
        val terminal = coroutineScope {
            val interactionBridge = launch {
                loop.state.collect { state ->
                    when (state) {
                        is TaskState.WaitingConfirmation -> {
                            val riskCategory = when (state.request.action) {
                                IrrevAction.pay, IrrevAction.order -> TakeoverRiskCategory.PAYMENT_OR_UPI
                                IrrevAction.delete -> TakeoverRiskCategory.IRREVERSIBLE_DELETE
                                IrrevAction.send -> TakeoverRiskCategory.IRREVERSIBLE_SEND
                                else -> TakeoverRiskCategory.GENERAL_CONFIRMATION
                            }
                            val choice = humanTakeoverController.requestApproval(
                                taskId = execCtx.taskId,
                                goal = execCtx.goal,
                                riskCategory = riskCategory,
                                reason = state.request.content.ifBlank { state.request.target },
                                request = state.request,
                                allowTaskWide = state.taskWide,
                                stepIndex = execCtx.request.resumeFromCheckpoint?.stepIndex ?: 0,
                            )
                            inbox.send(RunInput.Confirm(choice))
                        }
                        is TaskState.WaitingTakeover -> {
                            val riskCategory = when (state.reason.lowercase()) {
                                "payment", "checkout", "pay", "upi" -> TakeoverRiskCategory.PAYMENT_OR_UPI
                                "login", "otp", "captcha", "2fa" -> TakeoverRiskCategory.OTP_OR_LOGIN
                                "access_blocked" -> TakeoverRiskCategory.PRIVACY_PROTECTED_APP
                                else -> TakeoverRiskCategory.GENERAL_CONFIRMATION
                            }
                            val handBack = humanTakeoverController.requestTakeover(
                                taskId = execCtx.taskId,
                                goal = execCtx.goal,
                                takeoverCode = state.reason,
                                riskCategory = riskCategory,
                                reason = state.message,
                                instructions = state.message,
                                targetPackage = execCtx.request.resumeFromCheckpoint?.activePackage,
                                item = state.item,
                                amount = state.amount,
                                address = state.address,
                            )
                            inbox.send(RunInput.HandBack(handBack))
                        }
                        else -> Unit
                    }
                }
            }
            try {
                loop.run(spec = spec, inbox = inbox)
            } finally {
                interactionBridge.cancel()
            }
        }
        when (terminal) {
            is TaskState.Succeeded -> {
                execCtx.checkpoint(
                    stepIndex = (execCtx.request.resumeFromCheckpoint?.stepIndex ?: 0) + 1,
                    statusLine = "Completed locally",
                    succeeded = true,
                )
                val targetPkg = execCtx.request.resumeFromCheckpoint?.activePackage ?: app.packageName
                runCatching {
                    skillCrystallizationBridge.crystallizeCompletedTask(
                        CompletedTaskTrace(
                            taskId = execCtx.taskId,
                            goal = execCtx.goal,
                            appName = humanTakeoverController.resolveAppLabel(targetPkg),
                            packageName = targetPkg,
                            planSummary = effectiveGoal,
                            steps = listOf(
                                TracedToolStep(
                                    toolName = "nosih_agent_loop",
                                    argsSummary = effectiveGoal,
                                    outcomeSummary = terminal.answer.take(240),
                                    packageName = targetPkg,
                                ),
                            ),
                            finalOutcome = terminal.answer,
                            succeeded = true,
                        ),
                    )
                }
                NosihTaskResult(
                    succeeded = true,
                    reply = terminal.answer,
                    canResume = false,
                )
            }
            is TaskState.Cancelled -> NosihTaskResult(
                succeeded = false,
                reply = "Stopped by user — checkpoint saved for Continue.",
                stopReason = "cancelled",
                canResume = true,
            )
            is TaskState.Failed -> NosihTaskResult(
                succeeded = false,
                reply = terminal.reason,
                stopReason = terminal.kind.name,
                canResume = true,
            )
            else -> NosihTaskResult(
                succeeded = false,
                reply = "Paused awaiting interaction — tap Continue to resume.",
                stopReason = terminal::class.simpleName,
                canResume = true,
            )
        }
    }

    /** Clears all NOSIH tables, encrypted vault data, custom skills/routes/checkpoints/backups, and LoRA weights during FullWipe. */
    fun wipeAll(context: Context) = synchronized(this) {
        val app = context.applicationContext ?: context
        val parentJob = runtimeIoScope.coroutineContext[Job]
        val activeChildren = parentJob?.children?.toList().orEmpty()
        parentJob?.cancelChildren()
        if (activeChildren.isNotEmpty()) {
            runCatching {
                runBlocking {
                    activeChildren.forEach { it.join() }
                }
            }
        }
        pendingPocketCompletions.clear()
        runCatching { ReadAloud.shutdown() }
        if (initialized) {
            voiceBridge.stopSpeaking()
            localLlmClient.invalidateCachedSession()
            runCatching { sensorEngine.shutdown() }
            runCatching { cameraDocumentEngine.clearRecentHistory() }
            runCatching { taskCoordinator.cancelAllForWipe() }
            runCatching { triggerRuntime.cancelAlarms() }
            runCatching { lazyVirtualDisplay.release() }
            runCatching { adpfBridge.shutdown() }
            runCatching { pocketGuard.shutdown() }
            runCatching { teachRuntime.cancel("Full wipe") }
            knowledgeGraph.clearAll()
            privacyGuardian.clearAll()
            localOnlyMode.value = true
            webRetrievalBlocked.value = true
            evolutionEngine.clearHistory()
            multiStepEngine.clearCustomWorkflows()
            skillRegistry.clearLearnedSkills()
        }
        runCatching { NosihTriggerRuntime.cancelPendingAlarms(app) }
        if (!initialized) {
            runCatching {
                val dbFile = app.getDatabasePath("chat.db")
                if (dbFile.exists()) {
                    android.database.sqlite.SQLiteDatabase.openDatabase(
                        dbFile.path,
                        null,
                        android.database.sqlite.SQLiteDatabase.OPEN_READWRITE,
                    ).use { db ->
                        listOf(
                            "kg_edges", "kg_nodes", "memory_vectors", "user_profile",
                            "topic_pool", "contact_pool", "evolution_runs", "app_access_rules",
                        ).forEach { table ->
                            runCatching { db.execSQL("DELETE FROM $table") }
                        }
                    }
                }
            }
        }
        NosihTriggerRuntime.activeRuntime = null
        File(app.filesDir, "nosih/lora").deleteRecursively()
        File(app.filesDir, "nosih/benchmarks").deleteRecursively()
        File(app.filesDir, "nosih/learn").deleteRecursively()
        File(app.filesDir, "nosih/backups").deleteRecursively()
        File(app.filesDir, "nosih/captures").deleteRecursively()
        File(app.filesDir, "nosih/reports").deleteRecursively()
        File(app.filesDir, "nosih/task_checkpoints.enc.json").delete()
        File(app.filesDir, "nosih/triggers.enc.json").delete()
        listOf(
            "nosih_lora_meta",
            "nosih_night_schedule_policy",
            "nosih_privacy_guardian_prefs",
            "nosih_vault_meta",
        ).forEach { prefName ->
            runCatching { app.getSharedPreferences(prefName, Context.MODE_PRIVATE).edit().clear().commit() }
        }
        localOnlyMode.value = true
        webRetrievalBlocked.value = true
        initialized = false
    }
}
