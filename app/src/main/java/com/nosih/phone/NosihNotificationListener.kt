package com.nosih.phone

import android.app.Notification
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import com.nosih.NosihRuntime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException

/**
 * Keeps a 7-day history of posted notifications for the digest ([NotificationStore]): only key, app, title,
 * text and time. Skips this app's own, group summaries, ongoing and foreground-service notifications, and
 * those marked secret. Enforces NOSIH PrivacyGuardian per-app access rules (blocking banking/UPI/auth apps)
 * and extracts NOSIH TopicPool/ContactPool signals without retaining raw sensitive bodies.
 */
class NosihNotificationListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val labels = ConcurrentHashMap<String, String>()

    override fun onListenerConnected() {
        instance = this
        prune()
    }

    override fun onListenerDisconnected() {
        if (instance === this) instance = null
        // Access may have been revoked: nothing adds rows any more, so drop what is past the retention now.
        prune()
    }

    private fun prune() {
        scope.launch {
            try {
                NotificationStore.get(applicationContext).prune()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "pruning notifications failed", e)
            }
        }
    }

    /**
     * Read, answered or swiped away by the user (or cleared by its app): no longer a message to answer. The row is
     * kept (marked), so payments and parcels stay in the digest until the 7-day retention ends.
     */
    override fun onNotificationRemoved(sbn: StatusBarNotification?, rankingMap: RankingMap?, reason: Int) {
        val key = sbn?.key ?: return
        if (reason !in GONE_REASONS) return
        scope.launch {
            try {
                NotificationStore.get(applicationContext).markRemoved(listOf(key))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "marking a notification removed failed", e)
            }
        }
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        scope.cancel()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val n = sbn?.let { stored(it) } ?: return
        // NOSIH PrivacyGuardian gate: drop restricted packages (banking, UPI, password managers) before storage or routines.
        if (NosihRuntime.isReady) {
            val rule = runCatching { NosihRuntime.privacyGuardian.queryRule(n.packageName) }.getOrNull()
            if (rule != null && !rule.allowReadContext) return
        }
        runCatching {
            com.nosih.routine.RoutineEngine.onNotification(n.packageName, n.title, n.text, n.postedAt)
        }.onFailure { Log.w(TAG, "RoutineEngine.onNotification failed", it) }
        runCatching {
            com.nosih.proactive.ProactiveSystem.onPhoneEvent(applicationContext)
        }.onFailure { Log.w(TAG, "ProactiveSystem.onPhoneEvent failed", it) }
        scope.launch {
            try {
                NotificationStore.get(applicationContext).add(n)
                if (NosihRuntime.isReady) {
                    runCatching {
                        NosihRuntime.privacyGuardian.recordNotificationSignal(
                            packageName = n.packageName,
                            senderTitle = n.title,
                            bodyText = n.text,
                            nowMs = n.postedAt,
                        )
                    }
                }
                com.nosih.understand.UnderstandScheduler.kick(applicationContext)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "storing a notification failed", e)
            }
        }
    }

    private fun stored(sbn: StatusBarNotification): StoredNotification? {
        val n = sbn.notification ?: return null
        if (sbn.packageName == packageName) return null
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
        if (sbn.isOngoing || n.flags and Notification.FLAG_FOREGROUND_SERVICE != 0) return null
        if (n.visibility == Notification.VISIBILITY_SECRET) return null
        val extras = n.extras ?: return null
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString()?.trim().orEmpty()
        if (title.isEmpty() && text.isEmpty()) return null
        // One-time codes are masked before they are stored, so they never reach the disk or the model.
        val both = title + "\n" + text
        return StoredNotification(
            key = sbn.key,
            packageName = sbn.packageName,
            appLabel = label(sbn.packageName),
            title = SmsParsers.maskCodes(title, both),
            text = SmsParsers.maskCodes(text, both),
            postedAt = sbn.postTime,
            group = extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false),
        )
    }

    private fun label(pkg: String): String = labels.getOrPut(pkg) {
        try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getApplicationInfo(pkg, 0)
            }
            packageManager.getApplicationLabel(info).toString()
        } catch (e: PackageManager.NameNotFoundException) {
            pkg
        }
    }

    companion object {
        private const val TAG = "NotificationListener"

        private val GONE_REASONS = setOf(
            REASON_CLICK, REASON_CANCEL, REASON_CANCEL_ALL, REASON_APP_CANCEL, REASON_APP_CANCEL_ALL, REASON_GROUP_SUMMARY_CANCELED,
        )

        @Volatile private var instance: NosihNotificationListener? = null

        /** True while the user has given NOSIH notification access. */
        fun enabled(context: Context): Boolean =
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

        /** Clears [keys] from the notification shade while the listener is connected; otherwise nothing. */
        fun cancel(keys: List<String>) {
            if (keys.isEmpty()) return
            val listener = instance ?: return
            try {
                listener.cancelNotifications(keys.toTypedArray())
            } catch (e: SecurityException) {
                Log.w(TAG, "cancel failed", e)
            } catch (e: RuntimeException) {
                Log.w(TAG, "cancel failed", e)
            }
        }
    }
}
