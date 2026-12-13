package org.fossify.messages.helpers

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager.IMPORTANCE_HIGH
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.notificationManager
import org.fossify.commons.helpers.SimpleContactsHelper
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.R
import org.fossify.messages.activities.MainActivity
import org.fossify.messages.activities.ThreadActivity
import org.fossify.messages.extensions.config
import org.fossify.messages.extensions.shortcutHelper
import org.fossify.messages.messaging.isShortCodeWithLetters
import org.fossify.messages.receivers.DeleteSmsReceiver
import org.fossify.messages.receivers.DirectReplyReceiver
import org.fossify.messages.receivers.MarkAsReadReceiver

class NotificationHelper(private val context: Context) {

    private val notificationManager = context.notificationManager
    private val soundUri get() = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
    private val user = Person.Builder()
        .setName(context.getString(R.string.me))
        .build()

    private class IncomingMessage(
        val id: Long,
        val isMms: Boolean,
        val threadId: Long,
        val address: String,
        val body: String,
        val sender: String,
    ) {
        val notificationId = getMessageNotificationId(id, isMms)
    }

    @SuppressLint("NewApi")
    fun showMessageNotification(
        messageId: Long,
        isMms: Boolean,
        address: String,
        body: String,
        threadId: Long,
        bitmap: Bitmap?,
        sender: String,
    ) {
        val message = IncomingMessage(messageId, isMms, threadId, address, body, sender)
        val hasCustomNotifications =
            context.config.customNotifications.contains(threadId.toString())
        val notificationChannelId =
            if (hasCustomNotifications) threadId.toString() else NOTIFICATION_CHANNEL_ID
        if (!hasCustomNotifications) {
            createChannel(notificationChannelId, context.getString(R.string.channel_received_sms))
        }

        val largeIcon = bitmap ?: SimpleContactsHelper(context).getContactLetterIcon(sender)
        val builder = NotificationCompat.Builder(context, notificationChannelId).apply {
            when (context.config.lockScreenVisibilitySetting) {
                LOCK_SCREEN_SENDER_MESSAGE -> {
                    setLargeIcon(largeIcon)
                    setStyle(getMessagesStyle(address, body, sender))
                }

                LOCK_SCREEN_SENDER -> {
                    setContentTitle(sender)
                    setLargeIcon(largeIcon)
                    val summaryText = context.getString(R.string.new_message)
                    setStyle(
                        NotificationCompat.BigTextStyle().setSummaryText(summaryText).bigText(body)
                    )
                }
            }

            color = context.getProperPrimaryColor()
            setSmallIcon(R.drawable.ic_messenger)
            setContentIntent(getContentIntent(message))
            priority = NotificationCompat.PRIORITY_MAX
            setDefaults(Notification.DEFAULT_LIGHTS)
            setCategory(Notification.CATEGORY_MESSAGE)
            setAutoCancel(true)
            setSound(soundUri, AudioManager.STREAM_NOTIFICATION)
            setChannelId(notificationChannelId)
        }

        getActions(message).forEach { builder.addAction(it) }

        val tag = threadId.toString()
        var shortcut = context.shortcutHelper.getShortcut(threadId)
        if (shortcut == null) {
            ensureBackgroundThread {
                shortcut = context.shortcutHelper.createOrUpdateShortcut(threadId)
                builder.setShortcutInfo(shortcut)
                notificationManager.notify(tag, message.notificationId, builder.build())
                context.shortcutHelper.reportReceiveMessageUsage(threadId)
            }
        } else {
            builder.setShortcutInfo(shortcut)
            notificationManager.notify(tag, message.notificationId, builder.build())
            ensureBackgroundThread {
                context.shortcutHelper.reportReceiveMessageUsage(threadId)
            }
        }
    }

    fun cancelMessageNotification(threadId: Long, messageId: Long, isMms: Boolean) {
        notificationManager.cancel(threadId.toString(), getMessageNotificationId(messageId, isMms))
    }

    fun cancelThreadNotifications(threadId: Long) {
        val tag = threadId.toString()
        notificationManager.activeNotifications
            .filter { it.tag == tag }
            .forEach { notificationManager.cancel(tag, it.id) }
    }

    // with the inbox as the main view a notification leads to its message, not to the thread
    private fun getContentIntent(message: IncomingMessage): PendingIntent {
        val intent = if (context.config.inboxView) {
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MESSAGE_ID, message.id)
                putExtra(IS_MMS, message.isMms)
            }
        } else {
            Intent(context, ThreadActivity::class.java).apply {
                putExtra(THREAD_ID, message.threadId)
            }
        }

        return PendingIntent.getActivity(
            context,
            message.notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
    }

    private fun getActions(message: IncomingMessage): List<NotificationCompat.Action> {
        // a code is all one wants from the message that carries it, the rest get copied whole
        val code = extractVerificationCode(message.body)
        val copyLabel = if (code != null) {
            context.getString(R.string.copy_value, code)
        } else {
            context.getString(org.fossify.commons.R.string.copy)
        }

        val copyAction = NotificationCompat.Action(
            org.fossify.commons.R.drawable.ic_copy_vector,
            copyLabel,
            getActionIntent(message, MarkAsReadReceiver::class.java, COPY, code ?: message.body)
        )

        val deleteAction = NotificationCompat.Action(
            org.fossify.commons.R.drawable.ic_delete_vector,
            context.getString(org.fossify.commons.R.string.delete),
            getActionIntent(message, DeleteSmsReceiver::class.java)
        )

        val markAsReadAction = NotificationCompat.Action(
            org.fossify.commons.R.drawable.ic_check_vector,
            context.getString(R.string.mark_as_read),
            getActionIntent(message, MarkAsReadReceiver::class.java, MARK_AS_READ)
        )

        // Android shows three actions at most, so copying a code goes before replying
        val replyAction = getReplyAction(message)
        val actions = if (code != null) {
            listOfNotNull(copyAction, replyAction, deleteAction, markAsReadAction)
        } else {
            listOfNotNull(replyAction, copyAction, deleteAction, markAsReadAction)
        }

        return actions.take(MAX_ACTIONS)
    }

    private fun getActionIntent(
        message: IncomingMessage,
        receiver: Class<*>,
        intentAction: String? = null,
        text: String? = null,
    ): PendingIntent {
        val intent = Intent(context, receiver).apply {
            action = intentAction
            putExtra(THREAD_ID, message.threadId)
            putExtra(MESSAGE_ID, message.id)
            putExtra(IS_MMS, message.isMms)
            putExtra(THREAD_TEXT, text)
        }

        return PendingIntent.getBroadcast(
            context,
            message.notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    // replying is for people: only saved contacts get it, senders of notices never read replies
    private fun getReplyAction(message: IncomingMessage): NotificationCompat.Action? {
        val isKnownSender = message.sender != message.address
        val showsMessage = context.config.lockScreenVisibilitySetting == LOCK_SCREEN_SENDER_MESSAGE
        if (!isKnownSender || !showsMessage || isShortCodeWithLetters(message.address)) {
            return null
        }

        val replyLabel = context.getString(R.string.reply)
        val remoteInput = RemoteInput.Builder(REPLY)
            .setLabel(replyLabel)
            .build()

        val replyIntent = Intent(context, DirectReplyReceiver::class.java).apply {
            putExtra(THREAD_ID, message.threadId)
            putExtra(THREAD_NUMBER, message.address)
        }

        val replyPendingIntent =
            PendingIntent.getBroadcast(
                context.applicationContext,
                message.notificationId,
                replyIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )

        return NotificationCompat.Action.Builder(
            R.drawable.ic_send_vector,
            replyLabel,
            replyPendingIntent
        )
            .addRemoteInput(remoteInput)
            .build()
    }

    @SuppressLint("NewApi")
    fun showSendingFailedNotification(recipientName: String, threadId: Long) {
        val hasCustomNotifications =
            context.config.customNotifications.contains(threadId.toString())
        val notificationChannelId =
            if (hasCustomNotifications) threadId.toString() else NOTIFICATION_CHANNEL_ID
        if (!hasCustomNotifications) {
            createChannel(notificationChannelId, context.getString(R.string.message_not_sent_short))
        }

        val notificationId = generateRandomId().hashCode()
        val intent = Intent(context, ThreadActivity::class.java).apply {
            putExtra(THREAD_ID, threadId)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )

        val summaryText =
            String.format(context.getString(R.string.message_sending_error), recipientName)
        val largeIcon = SimpleContactsHelper(context).getContactLetterIcon(recipientName)
        val builder = NotificationCompat.Builder(context, notificationChannelId)
            .setContentTitle(context.getString(R.string.message_not_sent_short))
            .setContentText(summaryText)
            .setColor(context.getProperPrimaryColor())
            .setSmallIcon(R.drawable.ic_messenger)
            .setLargeIcon(largeIcon)
            .setStyle(NotificationCompat.BigTextStyle().bigText(summaryText))
            .setContentIntent(contentPendingIntent)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setDefaults(Notification.DEFAULT_LIGHTS)
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setChannelId(notificationChannelId)

        notificationManager.notify(notificationId, builder.build())
    }

    private fun createChannel(id: String, name: String) {
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .setLegacyStreamType(AudioManager.STREAM_NOTIFICATION)
            .build()

        val importance = IMPORTANCE_HIGH
        NotificationChannel(id, name, importance).apply {
            setBypassDnd(false)
            enableLights(true)
            setSound(soundUri, audioAttributes)
            enableVibration(true)
            notificationManager.createNotificationChannel(this)
        }
    }

    private fun getMessagesStyle(
        address: String,
        body: String,
        name: String
    ): NotificationCompat.MessagingStyle {
        val sender = Person.Builder()
            .setName(name)
            .setKey(address)
            .build()

        return NotificationCompat.MessagingStyle(user).addMessage(
            NotificationCompat.MessagingStyle.Message(body, System.currentTimeMillis(), sender)
        )
    }

    companion object {
        private const val MAX_ACTIONS = 3

        private fun getMessageNotificationId(messageId: Long, isMms: Boolean): Int {
            val providerBit = if (isMms) 1L else 0L
            return ((messageId shl 1) or providerBit).hashCode()
        }
    }
}
