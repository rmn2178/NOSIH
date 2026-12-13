package com.nosih.core.tool

import com.nosih.core.capability.Capability
import com.nosih.core.capability.CapabilityStatus
import com.nosih.core.capability.PromptEnv
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Public SPI for registering host-provided in-process tools (such as NOSIH's Personal Knowledge Graph,
 * Context Intelligence, Privacy Guardian, and Night Evolution tools) as first-class [AgentTool] entries
 * inside `:nosih-core`'s [ToolRegistry] without exposing core-internal types across module boundaries.
 */
interface ExternalAgentTool {
    val name: String
    val description: String
    val inputSchema: JsonObject
    val verb: Verb get() = Verb.PluginScript
    val risk: Risk get() = Risk.Read
    val concurrency: Concurrency get() = Concurrency.ParallelSafe
    val label: String? get() = null

    suspend fun execute(args: JsonObject): ToolExecution
}

/** Public JSON result builders for [ExternalAgentTool] implementations. */
object ExternalToolResults {
    fun ok(committed: Boolean = false, build: JsonObjectBuilder.() -> Unit): ToolExecution =
        ToolExecution(
            content = buildJsonObject {
                put("ok", true)
                build()
            },
            committed = committed,
        )

    fun fail(error: String, message: String, recoverable: Boolean = true): ToolExecution =
        ToolExecution(
            content = buildJsonObject {
                put("ok", false)
                put("error", error)
                put("message", message)
                put("recoverable", recoverable)
            },
        )
}

internal const val NOSIH_EXTERNAL_CAPABILITY_ID = "nosih_external"

/** Adapts a public [ExternalAgentTool] into a core-internal [AgentTool] for [ToolRegistry]. */
internal class ExternalAgentToolAdapter(
    private val delegate: ExternalAgentTool,
    override val capability: String = NOSIH_EXTERNAL_CAPABILITY_ID,
) : AgentTool {
    override val def: ToolDef = run {
        val normalized = ToolSchema.normalizeObject(delegate.inputSchema)
        ToolDef(delegate.name, delegate.description, normalized.props, normalized.required)
    }
    override val verb: Verb get() = delegate.verb
    override val risk: Risk get() = delegate.risk
    override val concurrency: Concurrency get() = delegate.concurrency
    override val label: String? get() = delegate.label
    override val offScreen: Boolean get() = true

    override suspend fun execute(a: Args, ctx: ToolContext): ToolExecution =
        delegate.execute(a.o)
}

/** Capability wrapper registering host-provided [ExternalAgentTool]s directly into [ToolRegistry]. */
internal class ExternalToolCapability(
    private val tools: List<AgentTool>,
    private val promptSections: List<String> = emptyList(),
) : Capability {
    override val id: String = NOSIH_EXTERNAL_CAPABILITY_ID
    override fun status(): CapabilityStatus = CapabilityStatus.Available
    override fun tools(): List<AgentTool> = tools
    override fun sections(env: PromptEnv): List<String> = promptSections
}
