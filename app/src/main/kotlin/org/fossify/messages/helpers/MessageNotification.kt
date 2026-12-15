package org.fossify.messages.helpers

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import org.fossify.messages.R
import org.fossify.messages.activities.QuickFolderPickerActivity
import org.fossify.messages.activities.ThreadActivity
import org.fossify.messages.extensions.config
import org.fossify.messages.messaging.isShortCodeWithLetters
import org.fossify.messages.receivers.DeleteSmsReceiver
import org.fossify.messages.receivers.DirectReplyReceiver
import org.fossify.messages.receivers.MarkAsReadReceiver

data class NotificationPayload(
    val messageId: Long,
    val isMms: Boolean,
    val date: Int,
    val threadId: Long,
    val address: String,
    val body: String,
    val sender: String,
)

/** What the notification of one received message offers to do with that message. */
class MessageNotification(
    private val context: Context,
    private val payload: NotificationPayload,
) {
    private val messageId get() = payload.messageId
    private val isMms get() = payload.isMms
    private val date get() = payload.date
    private val threadId get() = payload.threadId
    private val address get() = payload.address
    private val body get() = payload.body
    private val sender get() = payload.sender

    val id = getId(messageId, isMms)

    // a code is all one wants from the message that carries it, the rest get copied whole
    private val code = extractVerificationCode(body)

    // leads to the notified message itself, which need not be the newest of its conversation
    fun getContentIntent(): PendingIntent {
        val intent = Intent(context, ThreadActivity::class.java).apply {
            putExtra(THREAD_ID, threadId)
            putExtra(SEARCHED_MESSAGE_ID, messageId)
        }

        return PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    // the system only shows actions on an unfolded notification, so that copying and deleting
    // take a single tap this is what a folded one looks like instead
    fun getFoldedView(): RemoteViews {
        // there is room for a few words only, and the code is the part that has to be among them
        val summary = code?.let { "$it · $body" } ?: body
        return RemoteViews(context.packageName, R.layout.notification_message).apply {
            setTextViewText(R.id.notification_sender, sender)
            setTextViewText(R.id.notification_body, summary)
            // set from here, the labels are in the language of the app like those of the actions
            val deleteLabel = context.getString(org.fossify.commons.R.string.delete)
            if (code != null) {
                setViewVisibility(R.id.notification_copy, View.VISIBLE)
                setContentDescription(R.id.notification_copy, getCopyLabel())
                setOnClickPendingIntent(R.id.notification_copy, getCopyIntent())
                setViewVisibility(R.id.notification_classify, View.GONE)
            } else {
                setViewVisibility(R.id.notification_copy, View.GONE)
                setViewVisibility(R.id.notification_classify, View.VISIBLE)
                setContentDescription(
                    R.id.notification_classify, context.getString(R.string.classify_folder)
                )
                setOnClickPendingIntent(R.id.notification_classify, getClassifyIntent())
            }
            setContentDescription(R.id.notification_delete, deleteLabel)
            setOnClickPendingIntent(
                R.id.notification_delete, getActionIntent(DeleteSmsReceiver::class.java)
            )
        }
    }

    fun getActions(): List<NotificationCompat.Action> {
        val copyAction = if (code != null) {
            NotificationCompat.Action(
                org.fossify.commons.R.drawable.ic_copy_vector,
                getCopyLabel(),
                getCopyIntent()
            )
        } else {
            null
        }

        val deleteAction = NotificationCompat.Action(
            org.fossify.commons.R.drawable.ic_delete_vector,
            context.getString(org.fossify.commons.R.string.delete),
            getActionIntent(DeleteSmsReceiver::class.java)
        )

        val markAsReadAction = NotificationCompat.Action(
            org.fossify.commons.R.drawable.ic_check_vector,
            context.getString(R.string.mark_as_read),
            getActionIntent(MarkAsReadReceiver::class.java, MARK_AS_READ)
        )

        val classifyAction = if (code == null) {
            NotificationCompat.Action(
                org.fossify.commons.R.drawable.ic_folder_vector,
                context.getString(R.string.classify_folder),
                getClassifyIntent()
            )
        } else {
            null
        }

        // Only offer Copy when a verification code is detected; otherwise offer Classify
        val replyAction = getReplyAction()
        val actions = if (code != null) {
            listOfNotNull(copyAction, replyAction, deleteAction, markAsReadAction)
        } else {
            listOfNotNull(replyAction, classifyAction, deleteAction)
        }

        return actions.take(MAX_ACTIONS)
    }

    private fun getClassifyIntent(): PendingIntent {
        val intent = Intent(context, QuickFolderPickerActivity::class.java).apply {
            putExtra(MESSAGE_ID, messageId)
            putExtra(IS_MMS, isMms)
            putExtra(MESSAGE_DATE, date)
            putExtra(THREAD_ID, threadId)
            putExtra(THREAD_TEXT, body)
            putExtra(THREAD_NUMBER, address)
            putExtra(THREAD_TITLE, sender)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

        return PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun getCopyLabel(): String {
        val showsMessage = context.config.lockScreenVisibilitySetting == LOCK_SCREEN_SENDER_MESSAGE
        return if (code != null && showsMessage) {
            context.getString(R.string.copy_value, code)
        } else {
            context.getString(org.fossify.commons.R.string.copy)
        }
    }

    private fun getCopyIntent() = getActionIntent(MarkAsReadReceiver::class.java, COPY, code ?: body)

    private fun getActionIntent(
        receiver: Class<*>,
        intentAction: String? = null,
        text: String? = null,
    ): PendingIntent {
        val intent = Intent(context, receiver).apply {
            action = intentAction
            putExtra(THREAD_ID, threadId)
            putExtra(MESSAGE_ID, messageId)
            putExtra(IS_MMS, isMms)
            putExtra(THREAD_TEXT, text)
        }

        return PendingIntent.getBroadcast(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    // replying is for people: only saved contacts get it, senders of notices never read replies
    private fun getReplyAction(): NotificationCompat.Action? {
        val isKnownSender = sender != address
        val showsMessage = context.config.lockScreenVisibilitySetting == LOCK_SCREEN_SENDER_MESSAGE
        if (!isKnownSender || !showsMessage || isShortCodeWithLetters(address)) {
            return null
        }

        val replyLabel = context.getString(R.string.reply)
        val remoteInput = RemoteInput.Builder(REPLY)
            .setLabel(replyLabel)
            .build()

        val replyIntent = Intent(context, DirectReplyReceiver::class.java).apply {
            putExtra(THREAD_ID, threadId)
            putExtra(THREAD_NUMBER, address)
        }

        val replyPendingIntent =
            PendingIntent.getBroadcast(
                context.applicationContext,
                id,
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

    companion object {
        private const val MAX_ACTIONS = 3

        fun getId(messageId: Long, isMms: Boolean): Int {
            val providerBit = if (isMms) 1L else 0L
            return ((messageId shl 1) or providerBit).hashCode()
        }
    }
}
