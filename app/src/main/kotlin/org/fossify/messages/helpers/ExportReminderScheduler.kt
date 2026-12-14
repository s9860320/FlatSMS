package org.fossify.messages.helpers

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import org.fossify.messages.R
import org.fossify.messages.activities.MainActivity
import org.fossify.messages.extensions.config
import org.fossify.messages.receivers.ExportReminderReceiver

object ExportReminderScheduler {
    const val DAY_MILLIS = 24L * 60L * 60L * 1000L
    const val DEFAULT_INTERVAL_DAYS = 7
    private const val INITIAL_CHECK_DELAY_MILLIS = 15L * 60L * 1000L

    fun shouldNotify(
        nowMillis: Long,
        enabled: Boolean,
        intervalDays: Int,
        lastExportMillis: Long,
        snoozedUntilMillis: Long,
        latestReceivedMillis: Long,
    ): Boolean {
        if (!enabled || intervalDays <= 0) return false
        if (nowMillis < snoozedUntilMillis) return false
        if (latestReceivedMillis <= 0L) return false

        return if (lastExportMillis > 0L) {
            latestReceivedMillis > lastExportMillis &&
                (nowMillis - lastExportMillis) >= intervalDays * DAY_MILLIS
        } else {
            true
        }
    }

    fun daysSinceLastExport(nowMillis: Long, lastExportMillis: Long): Int {
        if (lastExportMillis <= 0L || nowMillis <= lastExportMillis) return 0
        return ((nowMillis - lastExportMillis) / DAY_MILLIS).toInt()
    }

    fun schedule(context: Context, forceReschedule: Boolean = false) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        if (!context.config.exportReminderEnabled) {
            getCheckPendingIntent(context, create = false)?.let { alarmManager.cancel(it) }
            cancelNotification(context)
            return
        }

        if (!forceReschedule && getCheckPendingIntent(context, create = false) != null) {
            return
        }

        val pendingIntent = getCheckPendingIntent(context, create = true) ?: return
        val now = System.currentTimeMillis()
        val dueAt = maxOf(
            now + INITIAL_CHECK_DELAY_MILLIS,
            context.config.exportReminderSnoozedUntil
        )
        alarmManager.setInexactRepeating(
            AlarmManager.RTC_WAKEUP,
            dueAt,
            AlarmManager.INTERVAL_DAY,
            pendingIntent
        )
    }

    fun showReminderNotification(context: Context, daysSinceLastExport: Int) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        ensureChannel(context, manager)

        // Advance next reminder window so dismissing the notification respects the configured interval
        val intervalDays = context.config.exportReminderIntervalDays.coerceAtLeast(1)
        context.config.exportReminderSnoozedUntil =
            System.currentTimeMillis() + intervalDays * DAY_MILLIS

        val contentText = if (daysSinceLastExport > 0) {
            context.getString(R.string.export_reminder_body_days, daysSinceLastExport)
        } else {
            context.getString(R.string.export_reminder_body_first)
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            EXPORT_REMINDER_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(context, ExportReminderReceiver::class.java).apply {
            action = ACTION_EXPORT_REMINDER_SNOOZE
        }
        val snoozePendingIntent = PendingIntent.getBroadcast(
            context,
            EXPORT_REMINDER_NOTIFICATION_ID + 1,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val disableIntent = Intent(context, ExportReminderReceiver::class.java).apply {
            action = ACTION_EXPORT_REMINDER_DISABLE
        }
        val disablePendingIntent = PendingIntent.getBroadcast(
            context,
            EXPORT_REMINDER_NOTIFICATION_ID + 2,
            disableIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, EXPORT_REMINDER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_messenger)
            .setContentTitle(context.getString(R.string.export_reminder_title))
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setContentIntent(openPendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, context.getString(R.string.export_reminder_action_open), openPendingIntent)
            .addAction(0, context.getString(R.string.export_reminder_action_later), snoozePendingIntent)
            .addAction(0, context.getString(R.string.export_reminder_action_disable), disablePendingIntent)
            .build()

        manager.notify(EXPORT_REMINDER_NOTIFICATION_ID, notification)
    }

    fun cancelNotification(context: Context) {
        context.getSystemService(NotificationManager::class.java)
            ?.cancel(EXPORT_REMINDER_NOTIFICATION_ID)
    }

    private fun ensureChannel(context: Context, manager: NotificationManager) {
        val channel = NotificationChannel(
            EXPORT_REMINDER_CHANNEL_ID,
            context.getString(R.string.export_reminder),
            NotificationManager.IMPORTANCE_LOW
        )
        manager.createNotificationChannel(channel)
    }

    private fun getCheckPendingIntent(context: Context, create: Boolean): PendingIntent? {
        val intent = Intent(context, ExportReminderReceiver::class.java).apply {
            action = ACTION_EXPORT_REMINDER_CHECK
        }
        val flags = if (create) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        }
        return PendingIntent.getBroadcast(
            context,
            EXPORT_REMINDER_NOTIFICATION_ID + 10,
            intent,
            flags
        )
    }
}
