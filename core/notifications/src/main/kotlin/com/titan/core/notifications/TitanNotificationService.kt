package com.titan.core.notifications

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.titan.core.pilot.PilotRules
import com.titan.core.security.PrivacyRedactor

object NoticeRules {
    private val QUIET_CATEGORIES = setOf(
        Notification.CATEGORY_TRANSPORT,
        Notification.CATEGORY_PROGRESS,
        Notification.CATEGORY_SERVICE,
        Notification.CATEGORY_SYSTEM,
        Notification.CATEGORY_CALL,
    )

    fun isWorthReading(flags: Int, category: String?): Boolean {
        val ignoredFlags = Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE or Notification.FLAG_GROUP_SUMMARY
        return (flags and ignoredFlags) == 0 && category !in QUIET_CATEGORIES
    }

    fun isHiddenSensitive(text: String, placeholder: String, senders: List<CharSequence?>): Boolean =
        (placeholder.isNotBlank() && text.trim() == placeholder.trim()) ||
            (senders.size == 1 && senders[0]?.isEmpty() == true)

    fun containsCodeOrCard(text: String): Boolean = PrivacyRedactor.containsSensitiveSecret(text)
}

/**
 * On-demand NotificationListenerService adapted from OpenUltron NoticePlugin.kt (Apache-2.0).
 * Reads nothing silently, excludes banking/password apps, suppresses OTPs, and never auto-replies.
 */
class TitanNotificationService : NotificationListenerService() {
    override fun onListenerConnected() { instance = this }
    override fun onListenerDisconnected() { instance = null }
    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    fun activeNonSensitiveNotifications(): List<StatusBarNotification> {
        val list = try { activeNotifications.orEmpty().toList() } catch (_: SecurityException) { return emptyList() }
        return list.filter { sbn ->
            sbn.packageName != packageName &&
                sbn.packageName != "android" &&
                !PilotRules.isBlockedApp(sbn.packageName) &&
                NoticeRules.isWorthReading(sbn.notification.flags, sbn.notification.category)
        }
    }

    companion object {
        @Volatile
        var instance: TitanNotificationService? = null
            private set
    }
}
