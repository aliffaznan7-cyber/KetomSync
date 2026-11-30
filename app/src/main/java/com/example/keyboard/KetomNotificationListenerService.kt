package com.example.keyboard

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat

/**
 * Optional, privacy-safe NotificationListenerService that extracts OTP / verification codes
 * from incoming SMS, WhatsApp, or email notifications strictly in memory—requiring zero
 * restrictive READ_SMS / RECEIVE_SMS permissions.
 */
class KetomNotificationListenerService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName == packageName) return

        val notification = sbn.notification ?: return
        val flags = notification.flags
        if ((flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        if ((flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.joinToString(" ") { it?.toString().orEmpty() }
            .orEmpty()

        val candidateBody = buildString {
            if (title.isNotBlank()) append(title).append(' ')
            if (bigText.isNotBlank()) {
                append(bigText)
            } else if (text.isNotBlank()) {
                append(text)
            }
            if (lines.isNotBlank()) append(' ').append(lines)
        }.trim()

        if (candidateBody.isEmpty()) return

        val extracted = OtpExtractor.extract(candidateBody) ?: return
        ProcessOtpBus.shared.publishOtp(code = extracted, source = OtpSource.NOTIFICATION)
    }
}

object OtpNotificationAccessHelper {

    fun isNotificationAccessEnabled(context: Context): Boolean {
        val enabledPackages = NotificationManagerCompat.getEnabledListenerPackages(context)
        if (enabledPackages.contains(context.packageName)) return true

        val flat = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ) ?: return false
        val expected = ComponentName(context, KetomNotificationListenerService::class.java).flattenToString()
        return flat.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    fun openNotificationListenerSettings(context: Context) {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}
