package com.nosih.bridge

import android.content.Context
import com.nosih.agent.AgentActionPolicy
import com.nosih.agent.AgentActionRequest
import com.nosih.agent.MultiStepTaskEngine
import com.nosih.compute.AdaptiveComputeOrchestrator
import com.nosih.context.ContextIntelligenceEngine
import com.nosih.core.tool.Concurrency
import com.nosih.core.tool.ExternalAgentTool
import com.nosih.core.tool.ExternalToolResults
import com.nosih.core.tool.Risk
import com.nosih.core.tool.ToolExecution
import com.nosih.core.tool.Verb
import com.nosih.evolution.NightEvolutionEngine
import com.nosih.evolution.NightEvolutionScheduler
import com.nosih.evolution.NightLoraTrainer
import com.nosih.kg.HybridMemoryRetriever
import com.nosih.kg.KgNodeType
import com.nosih.kg.SqliteKnowledgeGraphStore
import com.nosih.llm.ModelRegistryManager
import com.nosih.memory.Confidence
import com.nosih.memory.Memory
import com.nosih.memory.MemoryKind
import com.nosih.memory.MemorySecrets
import com.nosih.memory.MemoryStore
import com.nosih.memory.NewMemory
import com.nosih.privacy.OutboundActionKind
import com.nosih.privacy.PrivacyGuardian
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/**
 * Exposes NOSIH's Personal Intelligence subsystems as first-class [ExternalAgentTool] implementations
 * registered directly into `:nosih-core`'s `ToolRegistry` via `toolDispatcher(..., externalTools = bridge.tools())`:
 * - `nosih_pkg_query`: Hybrid FTS4 + vector + 2-hop Personal Knowledge Graph retrieval
 * - `nosih_pkg_remember`: Privacy-scrubbed fact & entity persistence into `SqliteKnowledgeGraphStore` + `MemoryStore`
 * - `nosih_context_snapshot`: Live situational context + battery/thermal/accelerator compute profile
 * - `nosih_privacy_check`: `PrivacyGuardian` + `AgentActionPolicy` authorization & PII verification
 * - `nosih_night_evolution_status`: Active Night-LoRA status, holdout win-rate, and Night Evolution scheduling
 * - `nosih_workflow_catalog`: Built-in Section 4 cross-app workflows (Message Intelligence, Autonomous Research Report, Project & Commitment Tracker) + Operating Mode gating
 */
class NosihCoreToolBridge(
    private val context: Context? = null,
    private val hybridRetriever: HybridMemoryRetriever,
    private val kgStore: SqliteKnowledgeGraphStore,
    private val memoryStore: MemoryStore? = null,
    private val contextEngine: ContextIntelligenceEngine,
    private val orchestrator: AdaptiveComputeOrchestrator,
    private val privacyGuardian: PrivacyGuardian,
    private val actionPolicy: AgentActionPolicy,
    private val evolutionEngine: NightEvolutionEngine,
    private val loraTrainer: NightLoraTrainer,
    private val modelRegistry: ModelRegistryManager? = null,
    private val localOnlyMode: () -> Boolean = { true },
    private val multiStepEngine: MultiStepTaskEngine? = null,
) {
    /** Returns all 6 NOSIH Personal Intelligence & Cross-App Workflow tools ready for `:nosih-core`'s `toolDispatcher`. */
    fun tools(): List<ExternalAgentTool> = listOf(
        PkgQueryTool(),
        PkgRememberTool(),
        ContextSnapshotTool(),
        PrivacyCheckTool(),
        NightEvolutionStatusTool(),
        WorkflowCatalogTool(),
    )

    /** Concise prompt section describing NOSIH's on-device personal intelligence tools for `:nosih-core`. */
    fun promptSections(): List<String> = listOf(
        """
        ## NOSIH On-Device Personal Intelligence Tools
        - `nosih_pkg_query`: Search the user's encrypted local memories and 2-hop Personal Knowledge Graph.
        - `nosih_pkg_remember`: Save verified non-sensitive personal facts/entities to the local PKG (automatically screened by PrivacyGuardian).
        - `nosih_context_snapshot`: Inspect live time/power/situational context and AdaptiveComputeOrchestrator thermal/accelerator tier.
        - `nosih_privacy_check`: Check app/action authorization, PrivacyGuardian Operating Mode (web/external AI gate), and PII safety before sensitive operations.
        - `nosih_night_evolution_status`: Inspect active Night-LoRA checkpoint, holdout win-rate, and optionally schedule or trigger Night Evolution.
        - `nosih_workflow_catalog`: Inspect NOSIH's flagship multi-step cross-app workflows (Message Intelligence, Autonomous Research Report, Personal Project & Commitment Tracker) and verify Operating Mode eligibility.
        """.trimIndent(),
    )

    private inner class PkgQueryTool : ExternalAgentTool {
        override val name: String = TOOL_PKG_QUERY
        override val description: String =
            "Query NOSIH's local Personal Knowledge Graph (2-hop BFS) and Hybrid FTS4+Vector personal memory store."
        override val verb: Verb = Verb.MemorySearch
        override val risk: Risk = Risk.Read
        override val concurrency: Concurrency = Concurrency.ParallelSafe
        override val label: String = "Query Personal Knowledge Graph"

        override val inputSchema: JsonObject = buildJsonObject {
            put("type", "object")
            put(
                "properties",
                buildJsonObject {
                    put("query", strProp("Natural language query or entity name to look up in local PKG and memories."))
                    put("limit", intProp("Maximum ranked personal memories to return (1-20, default 6).", 1, 20))
                    put("max_hops", intProp("BFS traversal hop depth in the Knowledge Graph (1-3, default 2).", 1, 3))
                    put("include_stats", boolProp("When true, also returns total PKG node/edge/vector counts."))
                },
            )
            put("required", JsonArray(listOf(JsonPrimitive("query"))))
        }

        override suspend fun execute(args: JsonObject): ToolExecution {
            val query = args.strArg("query")?.trim()
                ?: return ExternalToolResults.fail("invalid_arguments", "query is required")
            if (query.isEmpty()) {
                return ExternalToolResults.fail("invalid_arguments", "query must not be blank")
            }
            val limit = (args.intArg("limit") ?: 6).coerceIn(1, 20)
            val maxHops = (args.intArg("max_hops") ?: 2).coerceIn(1, 3)
            val includeStats = args.boolArg("include_stats") ?: false

            return runCatching {
                val hybrid = hybridRetriever.retrieve(query, limit = limit)
                val neighborhood = if (maxHops == 2) {
                    hybrid.neighborhood
                } else {
                    kgStore.queryNeighborhood(query, maxHops = maxHops)
                }
                val nodesById = (neighborhood.seedNodes + neighborhood.relatedNodes).associateBy { it.id }

                ExternalToolResults.ok {
                    put("query", query)
                    put("maxHops", maxHops)
                    put(
                        "memories",
                        buildJsonArray {
                            for (mem in hybrid.memories) {
                                add(
                                    buildJsonObject {
                                        put("id", mem.id)
                                        put("kind", mem.kind.wire)
                                        put("content", mem.text)
                                        put("confidence", mem.confidence.wire)
                                        mem.date?.let { put("date", it) }
                                        mem.due?.let { put("due", it) }
                                    },
                                )
                            }
                        },
                    )
                    put(
                        "seedNodes",
                        buildJsonArray {
                            for (node in neighborhood.seedNodes) {
                                add(
                                    buildJsonObject {
                                        put("id", node.id)
                                        put("label", node.label)
                                        put("type", node.nodeType.wire)
                                        put("summary", node.summary)
                                        put("strength", node.strength)
                                    },
                                )
                            }
                        },
                    )
                    put(
                        "relatedNodes",
                        buildJsonArray {
                            for (node in neighborhood.relatedNodes) {
                                add(
                                    buildJsonObject {
                                        put("id", node.id)
                                        put("label", node.label)
                                        put("type", node.nodeType.wire)
                                        put("summary", node.summary)
                                        put("strength", node.strength)
                                    },
                                )
                            }
                        },
                    )
                    put(
                        "edges",
                        buildJsonArray {
                            for (edge in neighborhood.edges) {
                                val from = nodesById[edge.fromNodeId]
                                val to = nodesById[edge.toNodeId]
                                add(
                                    buildJsonObject {
                                        put("from", from?.label ?: edge.fromNodeId.toString())
                                        from?.let { put("fromType", it.nodeType.wire) }
                                        put("relation", edge.relation)
                                        put("to", to?.label ?: edge.toNodeId.toString())
                                        to?.let { put("toType", it.nodeType.wire) }
                                        put("weight", edge.weight)
                                        edge.evidenceMemoryId?.let { put("evidenceMemoryId", it) }
                                    },
                                )
                            }
                        },
                    )
                    put("promptContext", neighborhood.toPromptContext(maxFacts = 12))
                    if (includeStats) {
                        val stats = kgStore.stats()
                        put(
                            "stats",
                            buildJsonObject {
                                put("nodes", stats.nodeCount)
                                put("edges", stats.edgeCount)
                                put("vectors", stats.vectorCount)
                                put("topics", stats.topicCount)
                                put("contacts", stats.contactCount)
                            },
                        )
                    }
                }
            }.getOrElse { t ->
                if (t is CancellationException) throw t
                ExternalToolResults.fail("pkg_query_failed", t.message ?: t.javaClass.simpleName)
            }
        }
    }

    private inner class PkgRememberTool : ExternalAgentTool {
        override val name: String = TOOL_PKG_REMEMBER
        override val description: String =
            "Record a structured personal fact or entity triple into NOSIH's encrypted local Knowledge Graph after PrivacyGuardian PII screening."
        override val verb: Verb = Verb.MemorySave
        override val risk: Risk = Risk.Write
        override val concurrency: Concurrency = Concurrency.Serial
        override val label: String = "Remember in Personal Knowledge Graph"

        override val inputSchema: JsonObject = buildJsonObject {
            put("type", "object")
            put(
                "properties",
                buildJsonObject {
                    put("fact", strProp("Short personal fact, preference, or commitment to store locally."))
                    put(
                        "kind",
                        strProp(
                            "Memory category.",
                            enumValues = MemoryKind.entries.map { it.wire },
                        ),
                    )
                    put("subject", strProp("Optional explicit subject entity label (e.g. 'User' or a person/project name)."))
                    put(
                        "subject_type",
                        strProp("Optional subject KgNodeType.", enumValues = KgNodeType.entries.map { it.wire }),
                    )
                    put("relation", strProp("Optional explicit relation verb (e.g. 'prefers', 'works_on', 'knows')."))
                    put("object", strProp("Optional explicit object entity label."))
                    put(
                        "object_type",
                        strProp("Optional object KgNodeType.", enumValues = KgNodeType.entries.map { it.wire }),
                    )
                    put("date", strProp("Optional date associated with this fact."))
                    put("due", strProp("Optional due date for a commitment/todo."))
                },
            )
            put("required", JsonArray(listOf(JsonPrimitive("fact"))))
        }

        override suspend fun execute(args: JsonObject): ToolExecution {
            val rawFact = args.strArg("fact")?.trim()
                ?: return ExternalToolResults.fail("invalid_arguments", "fact is required")
            val cleanFact = MemoryStore.clean(rawFact)
            if (cleanFact.length < 3) {
                return ExternalToolResults.fail("invalid_arguments", "fact must be at least 3 characters")
            }

            val subject = args.strArg("subject")?.trim()?.takeIf { it.isNotEmpty() }
            val relation = args.strArg("relation")?.trim()?.takeIf { it.isNotEmpty() }
            val obj = args.strArg("object")?.trim()?.takeIf { it.isNotEmpty() }
            val date = args.strArg("date")?.trim()?.takeIf { it.isNotEmpty() }
            val due = args.strArg("due")?.trim()?.takeIf { it.isNotEmpty() }

            // PrivacyGuardian + MemorySecrets PII gate across all user-supplied text fields
            val candidateTexts = listOfNotNull(cleanFact, subject, relation, obj)
            for (candidate in candidateTexts) {
                val refusal = MemorySecrets.refusal(candidate)
                if (refusal != null) {
                    return ExternalToolResults.fail("privacy_blocked", refusal, recoverable = false)
                }
            }
            if (cleanFact.length >= 8 && PrivacyGuardian.sanitizeForTraining(cleanFact) == null) {
                return ExternalToolResults.fail(
                    "privacy_blocked",
                    "Blocked by NOSIH Privacy Guardian: sensitive credential or PII pattern detected.",
                    recoverable = false,
                )
            }

            val memKind = MemoryKind.fromWire(args.strArg("kind")) ?: MemoryKind.ME
            val nowMs = System.currentTimeMillis()

            return runCatching {
                var memoryId: Long? = null
                var status = "saved"
                var nodesUpserted = 0
                var edgesUpserted = 0

                if (memoryStore != null) {
                    val added = memoryStore.add(
                        NewMemory(
                            text = cleanFact,
                            kind = memKind,
                            confidence = Confidence.SURE,
                            origin = "nosih_core_tool",
                            date = date,
                            due = due,
                        ),
                    )
                    memoryId = added.id
                    status = if (added.created) "created" else "merged"
                    val stored = memoryStore.get(added.id) ?: Memory(
                        id = added.id,
                        text = cleanFact,
                        kind = memKind,
                        confidence = Confidence.SURE,
                        createdAt = nowMs,
                        updatedAt = nowMs,
                        origin = "nosih_core_tool",
                        date = date,
                        due = due,
                    )
                    val (n, e) = kgStore.ingestMemory(stored, nowMs = nowMs)
                    nodesUpserted += n
                    edgesUpserted += e
                }

                if (subject != null && relation != null && obj != null) {
                    val subjType = args.strArg("subject_type")?.let(KgNodeType::fromWire) ?: KgNodeType.PERSON
                    val objType = args.strArg("object_type")?.let(KgNodeType::fromWire) ?: KgNodeType.TOPIC
                    val fromId = kgStore.upsertNode(
                        label = subject,
                        nodeType = subjType,
                        summary = if (subject.equals("User", ignoreCase = true)) "" else cleanFact,
                        sourceTag = "nosih_core_tool",
                        nowMs = nowMs,
                    )
                    val toId = kgStore.upsertNode(
                        label = obj,
                        nodeType = objType,
                        summary = cleanFact,
                        sourceTag = "nosih_core_tool",
                        nowMs = nowMs,
                    )
                    kgStore.upsertEdge(
                        fromNodeId = fromId,
                        toNodeId = toId,
                        relation = relation,
                        evidenceMemoryId = memoryId,
                        nowMs = nowMs,
                    )
                    nodesUpserted += 2
                    edgesUpserted += 1
                } else if (memoryStore == null) {
                    val synthetic = Memory(
                        id = nowMs,
                        text = cleanFact,
                        kind = memKind,
                        confidence = Confidence.SURE,
                        createdAt = nowMs,
                        updatedAt = nowMs,
                        date = date,
                        due = due,
                    )
                    val triples = SqliteKnowledgeGraphStore.extractTriples(synthetic)
                    for (t in triples) {
                        val fromId = kgStore.upsertNode(
                            label = t.subjectLabel,
                            nodeType = t.subjectType,
                            summary = if (t.subjectLabel == "User") "" else cleanFact,
                            sourceTag = "nosih_core_tool",
                            nowMs = nowMs,
                        )
                        val toId = kgStore.upsertNode(
                            label = t.objectLabel,
                            nodeType = t.objectType,
                            summary = cleanFact,
                            sourceTag = "nosih_core_tool",
                            nowMs = nowMs,
                        )
                        kgStore.upsertEdge(
                            fromNodeId = fromId,
                            toNodeId = toId,
                            relation = t.relation,
                            weightBoost = t.confidenceWeight * 0.35f,
                            nowMs = nowMs,
                        )
                        nodesUpserted += 2
                        edgesUpserted += 1
                    }
                }

                ExternalToolResults.ok(committed = true) {
                    put("id", (memoryId ?: nowMs).toString())
                    put("kind", memKind.wire)
                    put("status", status)
                    put("nodesUpserted", nodesUpserted)
                    put("edgesUpserted", edgesUpserted)
                    put("privacyChecked", true)
                }
            }.getOrElse { t ->
                if (t is CancellationException) throw t
                ExternalToolResults.fail("pkg_remember_failed", t.message ?: t.javaClass.simpleName)
            }
        }
    }

    private inner class ContextSnapshotTool : ExternalAgentTool {
        override val name: String = TOOL_CONTEXT_SNAPSHOT
        override val description: String =
            "Return NOSIH's live situational context snapshot (time phase, charging state, commitments, topics, contacts, profile) and AdaptiveComputeOrchestrator battery/thermal/accelerator profile."
        override val verb: Verb = Verb.SelfStatus
        override val risk: Risk = Risk.Read
        override val concurrency: Concurrency = Concurrency.ParallelSafe
        override val label: String = "Read Live Context & Compute Profile"

        override val inputSchema: JsonObject = buildJsonObject {
            put("type", "object")
            put(
                "properties",
                buildJsonObject {
                    put("include_prompt_block", boolProp("Include formatted text prompt block (default true)."))
                },
            )
            put("required", JsonArray(emptyList()))
        }

        override suspend fun execute(args: JsonObject): ToolExecution {
            val includePromptBlock = args.boolArg("include_prompt_block") ?: true
            val localOnly = localOnlyMode()

            return runCatching {
                val snapshot = contextEngine.captureSnapshot()
                val decision = orchestrator.evaluate(localOnly = localOnly)
                val caps = orchestrator.capabilities
                val hud = orchestrator.hudState.value

                ExternalToolResults.ok {
                    put("localOnlyEnforced", localOnly)
                    put(
                        "situationalContext",
                        buildJsonObject {
                            put("timePhase", snapshot.timePhase)
                            put("localDateTimeLabel", snapshot.localDateTimeLabel)
                            put("chargingState", snapshot.chargingState)
                            put("topTopics", JsonArray(snapshot.topTopics.map(::JsonPrimitive)))
                            put("frequentContacts", JsonArray(snapshot.frequentContacts.map(::JsonPrimitive)))
                            put("activeCommitments", JsonArray(snapshot.activeCommitments.map(::JsonPrimitive)))
                            put(
                                "profilePreferences",
                                buildJsonObject {
                                    snapshot.profilePreferences.forEach { (k, v) -> put(k, v) }
                                },
                            )
                        },
                    )
                    put(
                        "computeProfile",
                        buildJsonObject {
                            put("tier", decision.tier.name)
                            put("tierDisplayName", decision.tier.displayName)
                            put("reason", decision.reason)
                            put("activeAccelerator", decision.activeAccelerator)
                            put("preferredBackend", decision.tier.preferredBackend)
                            put("recommendedThreads", decision.recommendedThreads)
                            put("allowLoraTraining", decision.tier.allowLoraTraining)
                            put("maxLoraRank", decision.tier.maxLoraRank)
                            put("socModel", decision.telemetry.socModel)
                            put("batteryPercent", decision.telemetry.batteryPercent)
                            put("isCharging", decision.telemetry.isCharging)
                            put("batteryTempCelsius", decision.telemetry.batteryTempCelsius)
                            put("thermalStatus", decision.telemetry.thermalStatus)
                            put("availableRamMb", decision.telemetry.availableRamMb)
                            put("totalRamMb", decision.telemetry.totalRamMb)
                            put("isPowerSaveMode", decision.telemetry.isPowerSaveMode)
                        },
                    )
                    put(
                        "hardwareCapabilities",
                        buildJsonObject {
                            put("hasQualcommQnnNpu", caps.hasQualcommQnnNpu)
                            put("hasNnapi", caps.hasNnapi)
                            put("hasVulkanGpu", caps.hasVulkanGpu)
                            put("hasOpenClGpu", caps.hasOpenClGpu)
                            put("hasArmDotProd", caps.hasArmDotProd)
                            put("hasArmFp16", caps.hasArmFp16)
                            put("cpuCores", caps.cpuCores)
                        },
                    )
                    put(
                        "inferenceTelemetry",
                        buildJsonObject {
                            put("tokensPerSec", hud.tokensPerSec)
                            put("lastTtftMs", hud.lastTtftMs)
                            put("activeLoraAdapter", hud.activeLoraAdapter)
                            put("engineLabel", hud.engineLabel)
                        },
                    )
                    if (includePromptBlock) {
                        put("promptBlock", snapshot.toPromptBlock())
                    }
                }
            }.getOrElse { t ->
                if (t is CancellationException) throw t
                ExternalToolResults.fail("context_snapshot_failed", t.message ?: t.javaClass.simpleName)
            }
        }
    }

    private inner class PrivacyCheckTool : ExternalAgentTool {
        override val name: String = TOOL_PRIVACY_CHECK
        override val description: String =
            "Check app and action authorization against NOSIH's PrivacyGuardian per-app rules, AgentActionPolicy (Ask/Autonomous + taint guard), and MemorySecrets PII filter."
        override val verb: Verb = Verb.SelfStatus
        override val risk: Risk = Risk.Read
        override val concurrency: Concurrency = Concurrency.ParallelSafe
        override val label: String = "Check Privacy & Action Policy"

        override val inputSchema: JsonObject = buildJsonObject {
            put("type", "object")
            put(
                "properties",
                buildJsonObject {
                    put("action_name", strProp("Action or tool intent to evaluate (e.g. 'send_message', 'open_app', 'upi_transfer')."))
                    put("target_package", strProp("Optional Android package name (e.g. 'com.phonepe.app')."))
                    put("description", strProp("Optional short description of the planned action."))
                    put("from_untrusted", boolProp("True if triggered from untrusted notification/web content (default false)."))
                    put("check_text_pii", strProp("Optional text snippet to check against MemorySecrets PII/credential rules."))
                },
            )
            put("required", JsonArray(listOf(JsonPrimitive("action_name"))))
        }

        override suspend fun execute(args: JsonObject): ToolExecution {
            val actionName = args.strArg("action_name")?.trim()
                ?: return ExternalToolResults.fail("invalid_arguments", "action_name is required")
            if (actionName.isEmpty()) {
                return ExternalToolResults.fail("invalid_arguments", "action_name must not be blank")
            }
            val targetPackage = args.strArg("target_package")?.trim()?.takeIf { it.isNotEmpty() }
            val description = args.strArg("description")?.trim().orEmpty()
            val fromUntrusted = args.boolArg("from_untrusted") ?: false
            val checkTextPii = args.strArg("check_text_pii")

            return runCatching {
                val policyDecision = actionPolicy.evaluate(
                    AgentActionRequest(
                        actionName = actionName,
                        targetPackage = targetPackage,
                        description = description,
                        triggeredFromUntrustedContent = fromUntrusted,
                    ),
                )
                val appRule = targetPackage?.let { privacyGuardian.queryRule(it) }
                val nightAllowed = targetPackage?.let { privacyGuardian.isAllowedForNightLearning(it) }
                val piiRefusal = checkTextPii?.let { MemorySecrets.refusal(it) }
                val audit = privacyGuardian.auditSummary(localOnlyEnforced = localOnlyMode())
                val webDecision = privacyGuardian.checkOutboundAction(OutboundActionKind.WEB_RETRIEVAL)
                val extAiDecision = privacyGuardian.checkOutboundAction(OutboundActionKind.EXTERNAL_AI_API)

                ExternalToolResults.ok {
                    put("actionName", actionName)
                    targetPackage?.let { put("targetPackage", it) }
                    put("decision", policyDecision.kind.name)
                    put("risk", policyDecision.risk.name)
                    put("reason", policyDecision.reason)
                    put("autonomyMode", actionPolicy.mode.value.name)
                    put("taintedInput", fromUntrusted)
                    if (targetPackage != null) {
                        put("nightLearningAllowed", nightAllowed ?: true)
                        put("defaultProtectedPackage", targetPackage in PrivacyGuardian.DEFAULT_BLOCKED_LEARNING_PACKAGES)
                        if (appRule != null) {
                            put(
                                "appRule",
                                buildJsonObject {
                                    put("packageName", appRule.packageName)
                                    put("allowReadContext", appRule.allowReadContext)
                                    put("allowUiControl", appRule.allowUiControl)
                                    put("allowNightLearning", appRule.allowNightLearning)
                                    put("updatedAt", appRule.updatedAt)
                                },
                            )
                        }
                    }
                    if (checkTextPii != null) {
                        put(
                            "piiCheck",
                            buildJsonObject {
                                put("safe", piiRefusal == null)
                                piiRefusal?.let { put("refusalReason", it) }
                            },
                        )
                    }
                    put(
                        "operatingMode",
                        buildJsonObject {
                            put("mode", audit.operatingMode.name)
                            put("label", audit.operatingMode.label)
                            put("webRetrievalAllowed", webDecision.allowed)
                            put("webRetrievalExplanation", webDecision.explanation)
                            put("externalAiAllowed", extAiDecision.allowed)
                            put("externalAiExplanation", extAiDecision.explanation)
                        },
                    )
                    put(
                        "auditSummary",
                        buildJsonObject {
                            put("encryptedProfileEntries", audit.encryptedProfileEntries)
                            put("restrictedAppCount", audit.restrictedAppCount)
                            put("localOnlyEnforced", audit.localOnlyEnforced)
                            put("lastAuditTimestampMs", audit.lastAuditTimestampMs)
                        },
                    )
                }
            }.getOrElse { t ->
                if (t is CancellationException) throw t
                ExternalToolResults.fail("privacy_check_failed", t.message ?: t.javaClass.simpleName)
            }
        }
    }

    private inner class NightEvolutionStatusTool : ExternalAgentTool {
        override val name: String = TOOL_NIGHT_EVOLUTION_STATUS
        override val description: String =
            "Inspect NOSIH's active Night-LoRA checkpoint, holdout validation win-rate, and recent Night Evolution runs, or schedule/trigger Night Evolution."
        override val verb: Verb = Verb.SelfStatus
        override val risk: Risk = Risk.Read
        override val concurrency: Concurrency = Concurrency.ParallelSafe
        override val label: String = "Inspect or Schedule Night Evolution"

        override val inputSchema: JsonObject = buildJsonObject {
            put("type", "object")
            put(
                "properties",
                buildJsonObject {
                    put(
                        "action",
                        strProp(
                            "Operation to perform: 'status' (default), 'schedule_nightly' (ensure nightly charging+idle job), or 'trigger_demo' (enqueue immediate demo cycle).",
                            enumValues = listOf("status", "schedule_nightly", "trigger_demo"),
                        ),
                    )
                    put("history_limit", intProp("Number of recent evolution runs to return (1-20, default 5).", 1, 20))
                },
            )
            put("required", JsonArray(emptyList()))
        }

        override suspend fun execute(args: JsonObject): ToolExecution {
            val action = args.strArg("action")?.trim()?.lowercase() ?: "status"
            val historyLimit = (args.intArg("history_limit") ?: 5).coerceIn(1, 20)

            return runCatching {
                var scheduleNote: String? = null
                var committed = false
                when (action) {
                    "status" -> Unit
                    "schedule_nightly" -> {
                        val ctx = context
                            ?: return ExternalToolResults.fail(
                                "context_unavailable",
                                "Android Context is required to schedule periodic Night Evolution work.",
                            )
                        NightEvolutionScheduler.ensureNightly(ctx)
                        scheduleNote = "Nightly charging+idle Night Evolution schedule ensured (24h periodic)."
                        committed = true
                    }
                    "trigger_demo" -> {
                        val ctx = context
                            ?: return ExternalToolResults.fail(
                                "context_unavailable",
                                "Android Context is required to enqueue an immediate Night Evolution run.",
                            )
                        NightEvolutionScheduler.triggerImmediateDemo(ctx)
                        scheduleNote = "Immediate manual demo Night Evolution job enqueued via WorkManager."
                        committed = true
                    }
                    else -> return ExternalToolResults.fail(
                        "invalid_arguments",
                        "Unsupported action '$action'. Expected 'status', 'schedule_nightly', or 'trigger_demo'.",
                    )
                }

                val latestFile = loraTrainer.latestCheckpointFile()
                val recentRuns = evolutionEngine.recentRuns(limit = historyLimit)
                val lastDiff = evolutionEngine.lastDiff
                val computeDecision = orchestrator.evaluate(localOnly = localOnlyMode())
                val snapshots = modelRegistry?.listAdapterSnapshots().orEmpty()

                val loraRuns = recentRuns.filter { it.loraSteps > 0 }
                val promotedRuns = loraRuns.count { it.status == "COMPLETED_WITH_LORA" }
                val rolledBackRuns = loraRuns.count { it.status == "COMPLETED_LORA_ROLLED_BACK" }
                val holdoutWinRate = if (loraRuns.isNotEmpty()) {
                    promotedRuns.toDouble() / loraRuns.size.toDouble()
                } else {
                    null
                }

                ExternalToolResults.ok(committed = committed) {
                    put("action", action)
                    scheduleNote?.let { put("scheduleNote", it) }
                    put(
                        "activeLoraAdapter",
                        buildJsonObject {
                            put("present", latestFile.isFile && latestFile.length() > 0L)
                            put("name", latestFile.name)
                            put("path", latestFile.absolutePath)
                            put("sizeBytes", if (latestFile.isFile) latestFile.length() else 0L)
                            put("lastModifiedMs", if (latestFile.isFile) latestFile.lastModified() else 0L)
                            put("archivedSnapshotCount", snapshots.count { !it.isCurrentLatest })
                        },
                    )
                    put(
                        "holdoutMetrics",
                        buildJsonObject {
                            put("evaluatedLoraRuns", loraRuns.size)
                            put("promotedRuns", promotedRuns)
                            put("rolledBackRuns", rolledBackRuns)
                            holdoutWinRate?.let { put("holdoutWinRate", it) }
                            recentRuns.firstOrNull()?.let { latest ->
                                put("latestEvalRecallAt5", latest.evalRecallScore)
                                latest.initialLoss?.let { put("latestInitialLoss", it) }
                                latest.finalLoss?.let { put("latestFinalLoss", it) }
                            }
                            if (lastDiff != null) {
                                lastDiff.valLossBefore?.let { put("lastValLossBefore", it) }
                                lastDiff.valLossAfter?.let { put("lastValLossAfter", it) }
                                put("lastLoraPromoted", lastDiff.loraPromoted)
                                put("lastLoraRolledBack", lastDiff.loraRolledBack)
                            }
                        },
                    )
                    put(
                        "currentComputeEligibility",
                        buildJsonObject {
                            put("tier", computeDecision.tier.name)
                            put("allowLoraTraining", computeDecision.tier.allowLoraTraining)
                            put("maxLoraRank", computeDecision.tier.maxLoraRank)
                            put("reason", computeDecision.reason)
                        },
                    )
                    put(
                        "recentRuns",
                        buildJsonArray {
                            for (run in recentRuns) {
                                add(
                                    buildJsonObject {
                                        put("id", run.id)
                                        put("startedAt", run.startedAt)
                                        put("finishedAt", run.finishedAt)
                                        put("triggerMode", run.triggerMode)
                                        put("computeTier", run.computeTier)
                                        put("status", run.status)
                                        put("loraSteps", run.loraSteps)
                                        put("memoriesMerged", run.memoriesMerged)
                                        put("nodesUpserted", run.nodesUpserted)
                                        put("edgesUpserted", run.edgesUpserted)
                                        put("nodesDecayed", run.nodesDecayed)
                                        put("evalRecallScore", run.evalRecallScore)
                                        run.initialLoss?.let { put("initialLoss", it) }
                                        run.finalLoss?.let { put("finalLoss", it) }
                                        run.maxTempCelsius?.let { put("maxTempCelsius", it) }
                                    },
                                )
                            }
                        },
                    )
                }
            }.getOrElse { t ->
                if (t is CancellationException) throw t
                ExternalToolResults.fail("night_evolution_status_failed", t.message ?: t.javaClass.simpleName)
            }
        }
    }

    private inner class WorkflowCatalogTool : ExternalAgentTool {
        override val name: String = TOOL_WORKFLOW_CATALOG
        override val description: String =
            "List or inspect NOSIH's built-in multi-step cross-application workflows (Message Intelligence, Autonomous Research Report, Personal Project & Commitment Tracker) and custom templates, including live PrivacyGuardian Operating Mode eligibility."
        override val verb: Verb = Verb.SelfStatus
        override val risk: Risk = Risk.Read
        override val concurrency: Concurrency = Concurrency.ParallelSafe
        override val label: String = "Inspect Cross-App Workflows"

        override val inputSchema: JsonObject = buildJsonObject {
            put("type", "object")
            put(
                "properties",
                buildJsonObject {
                    put("workflow_id", strProp("Optional exact workflow template ID (e.g. 'builtin_message_intelligence', 'builtin_autonomous_research', 'builtin_project_commitment_tracker')."))
                    put("query", strProp("Optional keyword filter across workflow title, description, and steps."))
                },
            )
            put("required", JsonArray(emptyList()))
        }

        override suspend fun execute(args: JsonObject): ToolExecution {
            val workflowId = args.strArg("workflow_id")?.trim()?.takeIf { it.isNotEmpty() }
            val query = args.strArg("query")?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }

            return runCatching {
                val allTemplates = multiStepEngine?.templates?.value ?: MultiStepTaskEngine.BUILT_IN_WORKFLOWS
                val filtered = allTemplates.filter { wf ->
                    val idMatch = workflowId == null || wf.id.equals(workflowId, ignoreCase = true)
                    val queryMatch = query == null ||
                        wf.title.lowercase().contains(query) ||
                        wf.description.lowercase().contains(query) ||
                        wf.steps.any {
                            it.name.lowercase().contains(query) || it.instruction.lowercase().contains(query)
                        }
                    idMatch && queryMatch
                }
                val webDecision = privacyGuardian.checkOutboundAction(OutboundActionKind.WEB_RETRIEVAL)

                ExternalToolResults.ok {
                    put("operatingMode", webDecision.mode.name)
                    put("webRetrievalAllowed", webDecision.allowed)
                    put("webRetrievalExplanation", webDecision.explanation)
                    put("count", filtered.size)
                    put(
                        "workflows",
                        buildJsonArray {
                            for (wf in filtered) {
                                val needsWeb = wf.id == MultiStepTaskEngine.WORKFLOW_AUTONOMOUS_RESEARCH ||
                                    wf.steps.any { it.instruction.contains("web retrieval", ignoreCase = true) }
                                add(
                                    buildJsonObject {
                                        put("id", wf.id)
                                        put("title", wf.title)
                                        put("description", wf.description)
                                        put("builtIn", wf.builtIn)
                                        put("requiresWebRetrieval", needsWeb)
                                        put("webStepEligibleNow", !needsWeb || webDecision.allowed)
                                        put("stepCount", wf.steps.size)
                                        put(
                                            "steps",
                                            buildJsonArray {
                                                wf.steps.forEachIndexed { idx, step ->
                                                    add(
                                                        buildJsonObject {
                                                            put("index", idx + 1)
                                                            put("id", step.id)
                                                            put("name", step.name)
                                                            put("instruction", step.instruction)
                                                            step.targetPackage?.let { put("targetPackage", it) }
                                                            put("requireConfirmation", step.requireConfirmation)
                                                        },
                                                    )
                                                }
                                            },
                                        )
                                    },
                                )
                            }
                        },
                    )
                }
            }.getOrElse { t ->
                if (t is CancellationException) throw t
                ExternalToolResults.fail("workflow_catalog_failed", t.message ?: t.javaClass.simpleName)
            }
        }
    }

    companion object {
        const val TOOL_PKG_QUERY = "nosih_pkg_query"
        const val TOOL_PKG_REMEMBER = "nosih_pkg_remember"
        const val TOOL_CONTEXT_SNAPSHOT = "nosih_context_snapshot"
        const val TOOL_PRIVACY_CHECK = "nosih_privacy_check"
        const val TOOL_NIGHT_EVOLUTION_STATUS = "nosih_night_evolution_status"
        const val TOOL_WORKFLOW_CATALOG = "nosih_workflow_catalog"

        private fun strProp(description: String, enumValues: List<String>? = null): JsonObject = buildJsonObject {
            put("type", "string")
            put("description", description)
            if (enumValues != null) {
                put("enum", JsonArray(enumValues.map(::JsonPrimitive)))
            }
        }

        private fun intProp(description: String, min: Int, max: Int): JsonObject = buildJsonObject {
            put("type", "integer")
            put("description", description)
            put("minimum", min)
            put("maximum", max)
        }

        private fun boolProp(description: String): JsonObject = buildJsonObject {
            put("type", "boolean")
            put("description", description)
        }

        private fun JsonObject.strArg(key: String): String? =
            (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

        private fun JsonObject.intArg(key: String): Int? =
            (this[key] as? JsonPrimitive)?.intOrNull

        private fun JsonObject.boolArg(key: String): Boolean? =
            (this[key] as? JsonPrimitive)?.booleanOrNull
    }
}
