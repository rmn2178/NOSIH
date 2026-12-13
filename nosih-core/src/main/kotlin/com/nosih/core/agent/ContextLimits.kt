/**
 * Context-window budget thresholds (`usable`, `margin`, `trigger`, `target`) including LFM2.5-8B-A1B 16k mobile MoE tuning.
 *
 * Computes whole-request compaction triggers and post-compaction targets aligned with provider input-token
 * accounting, reserving decode headroom (`MOBILE_MOE_16K_OUTPUT_RESERVE = 2,048`) and enforcing hysteresis so
 * compaction never thrashes on consecutive steps.
 */
package com.nosih.core.agent

import com.nosih.core.model.OutputLimit

/**
 * 一个模型上下文窗口上的几条线。全部按**整份请求**计(系统提示词 + 工具定义 + 消息,和服务商报的输入 token 同一口径),
 * 固定开销不在这里扣,由量的那一边([UsageMeter])算进去,只算一次。触发点只在 [of] 一处算。
 *
 * - [usable]:窗口扣掉给输出的预留。预留就是请求里的回复上限([OutputLimit.of]:模型资料写明的上限或默认值,
 *   封顶 [OutputLimit.CAP],小窗口按窗口的四分之一),输入压到 [usable] 以内,加上回复上限也不超过窗口。
 * - [margin]:触发点离 [usable] 的余量(最多 [MARGIN_TOKENS],小窗口按 [usable] 的四分之一);也是压缩后的回差,
 *   压完至少再长这么多才会再压,不会每步都压。
 * - [trigger]:当前请求超过它就压缩一次。不低于窗口的 [MIN_TRIGGER_SHARE],不高于 [usable]。
 * - [target]:一次压缩要把整份请求压到它以下([usable] 的 [AFTER_COMPACTION],且至少比触发点低一个 [margin])。
 */
class ContextLimits private constructor(
    val window: Int, val usable: Int, val trigger: Int, val margin: Int, val target: Int,
    val minTrigger: Int,
) {
    /** Whether this window falls inside the on-device 4k–16k mobile MoE operating band (e.g. LFM2.5-8B-A1B 16k). */
    val isMobile16k: Boolean get() = isMobileMoe16kWindow(window)

    companion object {
        /** 触发点离可用窗口留的余量上限。 */
        const val MARGIN_TOKENS = 13_000
        /** 一次压缩要压到可用窗口的这个比例以下。 */
        const val AFTER_COMPACTION = 0.5
        /** 触发点的下限(占窗口的比例):给了别的触发点也不会低到一开局就压。 */
        const val MIN_TRIGGER_SHARE = 0.5
        /** LFM2.5-8B-A1B 16k 移动 MoE 上下文甜点窗口、下限与输出预留。 */
        const val MOBILE_MOE_16K_MIN_WINDOW = 4_096
        const val MOBILE_MOE_16K_WINDOW = HistoryPruner.MOBILE_MOE_16K_BUDGET
        const val MOBILE_MOE_16K_MAX_OUTPUT = 2_048
        /** 16k 窗口下给活跃输入提示词的安全上限(14,336),为工具输出与解码保留 2,048 token 余量。 */
        const val MOBILE_MOE_16K_SAFE_ACTIVE_CEILING = MOBILE_MOE_16K_WINDOW - MOBILE_MOE_16K_MAX_OUTPUT

        /** True when [contextTokens] belongs to an on-device mobile MoE window (4k..16k). */
        fun isMobileMoe16kWindow(contextTokens: Int): Boolean =
            contextTokens in MOBILE_MOE_16K_MIN_WINDOW..MOBILE_MOE_16K_WINDOW

        /** LFM2.5-8B-A1B 16k 移动 MoE 预算预设(usable=14,336, trigger=10,752, target=7,168, margin=3,584)。 */
        fun forMobileMoe16k(triggerOverride: Int? = null): ContextLimits =
            of(MOBILE_MOE_16K_WINDOW, triggerOverride = triggerOverride, maxOutput = MOBILE_MOE_16K_MAX_OUTPUT)

        /**
         * [window]:模型上下文长度。[triggerOverride]:按模型单独给的触发点(整份请求的 token);限在下限和 [usable] 之间。
         * [maxOutput]:模型资料写明的回复上限([com.nosih.core.model.Capabilities.maxOutputTokens]),不知道为 null。
         */
        fun of(window: Int, triggerOverride: Int? = null, maxOutput: Int? = null): ContextLimits {
            val w = window.coerceAtLeast(0)
            val usable = if (w == 0) 0 else w - OutputLimit.of(w, maxOutput)
            val margin = minOf(MARGIN_TOKENS, usable / 4)
            val floor = minOf((w * MIN_TRIGGER_SHARE).toInt(), usable)
            val trigger = (triggerOverride ?: (usable - margin)).coerceIn(floor, usable)
            val target = minOf((usable * AFTER_COMPACTION).toInt(), trigger - margin).coerceAtLeast(0)
            return ContextLimits(w, usable, trigger, margin, target, floor)
        }
    }
}
