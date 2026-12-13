package com.nosih.core.general

import com.nosih.core.safety.gate.ConfirmationRequest
import com.nosih.core.safety.gate.IrrevAction
import com.nosih.core.prompt.Prompts
import com.nosih.core.tool.ArgError
import com.nosih.core.tool.Args
import com.nosih.core.tool.CONFIRM_ACTIONS
import com.nosih.core.tool.CONFIRM_FIELD_MAX
import com.nosih.core.tool.HINT_PAYMENT_TAKEOVER
import com.nosih.core.tool.Outcome
import com.nosih.core.tool.Risk
import com.nosih.core.tool.ToolContext
import com.nosih.core.tool.ToolDef
import com.nosih.core.tool.ToolExecution
import com.nosih.core.tool.Verb
import com.nosih.core.tool.capField
import com.nosih.core.tool.fail
import com.nosih.core.tool.okObj
import com.nosih.core.tool.str
import kotlinx.serialization.json.put
import com.nosih.core.screen.uistate.confirmTarget
import com.nosih.core.screen.uistate.focus
import com.nosih.core.screen.uistate.lastSnapshot
import com.nosih.core.screen.uistate.session

/**
 * 真付钱的那一步(下单、结账、屏上有应付金额时的提交等)前请用户同意;屏上的动作只有这一种要问。付款本身不在这里,交给用户亲手付。
 * 申报的前台核对用此刻重新读的一屏(不登记编号,不动模型手里的 ref)。
 */
internal object RequestConfirmation : SurfaceAware {
    override val verb = Verb.RequestConfirmation
    override val label = "请你同意"
    override val risk = Risk.Read
    override val def = ToolDef("request_confirmation",
        Prompts.tool("request_confirmation"),
        mapOf(
            "action" to str("Kind of action that pays the money (order for placing an order or checking out).", CONFIRM_ACTIONS),
            "target" to str("Who or where the money goes (shop, seller, service), as shown on screen. At most $CONFIRM_FIELD_MAX characters."),
            "content" to str("What is bought: item, spec, quantity. At most $CONFIRM_FIELD_MAX characters."),
            "amount" to str("Amount and currency the user will pay, as shown on screen."),
            "app" to str(APP_NOTE),
        ), listOf("action", "target", "content", "amount", "app"))

    /** app 参数写什么按本任务的屏说:一块屏时写那块的写法,几块屏时各写一句。 */
    override fun def(ctx: ToolContext): ToolDef {
        val base = super.def(ctx)
        val surfaces = ctx.focus.surfaces
        val how = if (surfaces.size == 1) surfaces.single().targetNote
        else surfaces.joinToString("; ") { "on the ${it.id} screen, ${it.targetNote}" }
        return ToolDef(base.name, base.description, base.props + ("app" to str("$APP_NOTE: $how.")), base.required)
    }

    private const val APP_NOTE = "Where the action happens, as on screen now"

    override suspend fun execute(a: Args, ctx: ToolContext): ToolExecution {
        checkSurface(a, ctx)
        val action = a.str("action")?.trim() ?: return fail("invalid_arguments", "action: required")
        val kind = IrrevAction.entries.firstOrNull { it.name == action }
            ?: throw ArgError("action", "must be one of ${CONFIRM_ACTIONS.joinToString("|")}")
        val target = a.str("target", max = 10000) ?: return fail("invalid_arguments", "target: required")
        val content = a.str("content", max = 10000) ?: return fail("invalid_arguments", "content: required")
        val rawApp = a.str("app")?.trim() ?: return fail("invalid_arguments", "app: required")
        if (kind == IrrevAction.pay) {
            ctx.refusedPay = ConfirmationRequest(kind, capField(target), capField(content),
                a.str("amount", max = 10000)?.let(::capField), rawApp)
            return fail("payment_requires_takeover", HINT_PAYMENT_TAKEOVER)
        }
        // 只有花钱要问:写不出金额的操作不用申请,直接做
        if (a.str("amount")?.any(Char::isDigit) != true) throw ArgError("amount",
            "required: the total the user will pay, as shown on screen. An action that pays no money (a free booking or sign-up, a cancellation, a refund) needs no approval: do it directly")
        val app = ctx.confirmTarget(rawApp)
        val req = ConfirmationRequest(
            kind, capField(target), capField(content),
            a.str("amount", max = 10000)?.let(::capField), app,
        )
        val fg = ctx.session.peek()?.packageName ?: ctx.lastSnapshot?.packageName
        return ToolExecution(okObj { put("asked", true) }, outcome = Outcome.Confirm(req, fg))
    }
}
