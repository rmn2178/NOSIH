package com.nosih.engine.channel

import android.content.Context
import com.nosih.engine.NosihEngineApp
import com.nosih.core.action.ConfirmChoice
import com.nosih.core.run.Channel
import com.nosih.core.run.ChannelGateway
import com.nosih.core.run.ChannelPeer
import com.nosih.core.run.OwnerIdentity
import com.nosih.core.run.RunId
import com.nosih.engine.settings.NosihPause
import com.nosih.engine.task.TaskService
import com.nosih.engine.task.replyPaused
import com.nosih.engine.task.replyStopped

/**
 * 远程渠道进任务系统的统一入口:新消息起任务、回答提问、停止、暂停时的回复都走 [TaskService]
 * 和应用的任务状态。各渠道只交出自己的 [Channel] 和主人身份,不再各写一份同样的路由。
 */
fun channelTaskGateway(context: Context, owners: OwnerIdentity, channel: () -> Channel): ChannelGateway {
    val app = context.applicationContext as NosihEngineApp
    return ChannelGateway(
        owners,
        { threadId -> app.taskState.asking(threadId)?.activeAsk },
        object : ChannelGateway.Route {
            override suspend fun newTask(peer: ChannelPeer, messageId: String, text: String) {
                ChannelActivity.touch(context, peer.channelId)
                TaskService.startChannel(context, peer, messageId, text)
            }

            override suspend fun paused(peer: ChannelPeer, messageId: String) =
                replyPaused(app.outbox, channel(), peer, messageId)

            override suspend fun answer(threadId: String, askId: String, text: String): Boolean {
                ChannelActivity.touch(context, channel().id)
                return app.taskState.asking(threadId)?.answerFromChannel(text, askId) == true
            }

            override suspend fun confirm(threadId: String, askId: String, choice: ConfirmChoice): Boolean {
                ChannelActivity.touch(context, channel().id)
                return app.taskState.asking(threadId)?.confirmFromChannel(choice, askId) == true
            }
            override suspend fun stop(runId: RunId) = TaskService.cancel(context, runId.value)
            override suspend fun stopThread(peer: ChannelPeer, messageId: String, text: String) =
                replyStopped(app.outbox, channel(), peer, messageId, TaskService.stopChannelThread(context, peer))

            override suspend fun cancelAsk(threadId: String) {
                val run = app.taskState.asking(threadId) ?: return
                run.activeAsk?.askId?.let(run::cancelAsk)
            }
        },
        NosihPause.get(context),
    )
}
