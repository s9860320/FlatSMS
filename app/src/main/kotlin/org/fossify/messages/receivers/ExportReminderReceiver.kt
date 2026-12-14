package org.fossify.messages.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.extensions.config
import org.fossify.messages.helpers.ACTION_EXPORT_REMINDER_CHECK
import org.fossify.messages.helpers.ACTION_EXPORT_REMINDER_DISABLE
import org.fossify.messages.helpers.ACTION_EXPORT_REMINDER_SNOOZE
import org.fossify.messages.helpers.ExportReminderScheduler

class ExportReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        ensureBackgroundThread {
            try {
                when (intent.action) {
                    ACTION_EXPORT_REMINDER_SNOOZE -> {
                        val intervalDays = context.config.exportReminderIntervalDays
                        context.config.exportReminderSnoozedUntil =
                            System.currentTimeMillis() + intervalDays * ExportReminderScheduler.DAY_MILLIS
                        ExportReminderScheduler.cancelNotification(context)
                    }

                    ACTION_EXPORT_REMINDER_DISABLE -> {
                        context.config.exportReminderEnabled = false
                        ExportReminderScheduler.schedule(context)
                    }

                    ACTION_EXPORT_REMINDER_CHECK -> {
                        val now = System.currentTimeMillis()
                        val latestReceived = queryLatestReceivedMillis(context)
                        val cfg = context.config
                        val shouldShow = ExportReminderScheduler.shouldNotify(
                            nowMillis = now,
                            enabled = cfg.exportReminderEnabled,
                            intervalDays = cfg.exportReminderIntervalDays,
                            lastExportMillis = cfg.lastExportTimestamp,
                            snoozedUntilMillis = cfg.exportReminderSnoozedUntil,
                            latestReceivedMillis = latestReceived
                        )
                        if (shouldShow) {
                            val days = ExportReminderScheduler.daysSinceLastExport(now, cfg.lastExportTimestamp)
                            ExportReminderScheduler.showReminderNotification(context, days)
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun queryLatestReceivedMillis(context: Context): Long {
        var latest = 0L
        try {
            context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(Telephony.Sms.DATE),
                null,
                null,
                "${Telephony.Sms.DATE} DESC LIMIT 1"
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    latest = cursor.getLong(0)
                }
            }
        } catch (_: Exception) {
            // ignore permission or provider errors
        }
        try {
            context.contentResolver.query(
                Telephony.Mms.Inbox.CONTENT_URI,
                arrayOf(Telephony.Mms.DATE),
                null,
                null,
                "${Telephony.Mms.DATE} DESC LIMIT 1"
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val mmsMillis = cursor.getLong(0) * 1000L
                    if (mmsMillis > latest) {
                        latest = mmsMillis
                    }
                }
            }
        } catch (_: Exception) {
            // ignore permission or provider errors
        }
        return latest
    }
}
