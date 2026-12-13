package com.nosih.core.general

import com.nosih.core.prompt.Prompts
import com.nosih.core.tool.AgentTool
import com.nosih.core.tool.ArgError
import com.nosih.core.tool.fail
import com.nosih.core.tool.Args
import com.nosih.core.tool.Risk
import com.nosih.core.tool.ToolContext
import com.nosih.core.tool.ToolDef
import com.nosih.core.tool.ToolExecution
import com.nosih.core.tool.Verb
import com.nosih.core.tool.ok
import kotlinx.coroutines.delay
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal object Wait : AgentTool {
    override val verb = Verb.Wait
    override val batchable = true
    override val label = "等待"
    override val risk = Risk.Read
    override val logged = true
    override val yieldsToSteer = true
    override val def = ToolDef("wait", Prompts.tool("wait"),
        mapOf("seconds" to buildJsonObject { put("type", "number"); put("description", "0.2-10 seconds."); put("minimum", 0.2); put("maximum", 10) }),
        listOf("seconds"))

    override suspend fun execute(a: Args, ctx: ToolContext): ToolExecution {
        val s = a.number("seconds") ?: return fail("invalid_arguments", "seconds: required")
        if (s < 0.2 || s > 10) throw ArgError("seconds", "must be between 0.2 and 10")
        delay((s * 1000).toLong())
        return ok { put("waitedSeconds", s) }
    }
}
