package com.nosih.engine.telegram

import com.nosih.engine.R
import com.nosih.engine.channel.ChannelKeepAliveService

/** Keeps Telegram Bot API long-polling alive in the foreground; tasks run in TaskService. Lifecycle rules live in [ChannelKeepAliveService]. */
class TelegramService : ChannelKeepAliveService() {
    override val channelId = TelegramChannel.ID
    override val notificationId = NOTIFICATION_ID
    override val turnOffAction = ACTION_TURN_OFF
    override val titleRes = R.string.telegram_notif_title
    override val bodyRes = R.string.telegram_notif_body
    override val turnOffRes = R.string.telegram_turn_off

    companion object {
        const val ACTION_TURN_OFF = "com.nosih.engine.telegram.TURN_OFF"
        /** Distinct from McpService (30_001), ChatGptSignInService (30_002), and WechatService (30_003). */
        internal const val NOTIFICATION_ID = 30_004
    }
}
