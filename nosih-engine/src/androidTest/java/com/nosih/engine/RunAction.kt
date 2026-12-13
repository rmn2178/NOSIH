package com.nosih.engine

import com.nosih.core.action.ActionExecutor
import com.nosih.core.action.ActionRecorder
import com.nosih.core.action.Origin
import com.nosih.core.action.execution
import com.nosih.core.safety.guard.OperationGuards
import com.nosih.core.model.Part
import com.nosih.core.run.record.RunSink
import com.nosih.core.tool.ToolDispatcher
import com.nosih.core.tool.ToolExecution

/** 设备测试里直接做一个工具调用:和产品一样经执行入口(不配确认关卡,不等锁屏)。 */
suspend fun ToolDispatcher.runAction(call: Part.ToolCall): ToolExecution =
    ActionExecutor(this, OperationGuards(), null, gate = {}, recorder = ActionRecorder(RunSink.NONE)).run(call, Origin.Model(0)).execution()
