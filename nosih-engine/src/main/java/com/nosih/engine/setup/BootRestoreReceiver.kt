package com.nosih.engine.setup

import android.app.AlarmManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.nosih.engine.calls.CallStandbyService
import com.nosih.engine.cap.phone.setup.BootRestoreHandler
import com.nosih.engine.task.TriggerRuntime

/**
 * 开机广播的入口:清单里登记的是这个全名;实现在手机能力里。
 * App 更新后([Intent.ACTION_MY_PACKAGE_REPLACED])和开机一样恢复附属服务,见 [BootRestoreHandler.isRestart]。
 */
class BootRestoreReceiver : BootRestoreHandler() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in ALLOWED_ACTIONS) return
        super.onReceive(context, intent)
        val restart = isRestart(action)
        if (restart || action == Intent.ACTION_TIME_CHANGED ||
            action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED) TriggerRuntime.rearm(context)
        // 换了时区:跟随设备时区的当地时间计划立刻按新时区重算(内部会重新布置闹钟),显式钉了其他时区的不动
        if (action == Intent.ACTION_TIMEZONE_CHANGED) TriggerRuntime.syncTimeZone(context)
        // 开机或更新后局域网那种电脑连接开着就重新监听(USB 那种不跨重启:换了开机编号,这里已按关着算,上次的连接信息也清掉)
        // 连着崩时不自动拉起(用户打开 Mika 时界面会补上)
        if (restart && !com.nosih.engine.diag.CrashGuard.crashLoop) (context.applicationContext as com.nosih.engine.NosihEngineApp).mcp.ensureRunning()
        // AI 电话之前设置过:把通话运行时拉起来,内置助手恢复连接后它会自动重做开机后丢掉的那一步。
        // 更新不换开机编号:本次开机已设置好的也要拉起来
        if (restart && isCallStandbyAvailable(context.applicationContext)) {
            val access = com.nosih.engine.calls.CallTelecomAccess(context.applicationContext)
            if (access.preparedOnEarlierBoot() || access.ready()) (context.applicationContext as com.nosih.engine.NosihEngineApp).calls
        }
    }

    private fun isCallStandbyAvailable(context: Context): Boolean {
        val pm = context.packageManager ?: return false
        val component = ComponentName(context, CallStandbyService::class.java)
        val info = runCatching { pm.getServiceInfo(component, 0) }.getOrNull() ?: return false
        return when (pm.getComponentEnabledSetting(component)) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED -> false
            else -> info.enabled
        }
    }

    private companion object {
        val ALLOWED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
        )
    }
}
