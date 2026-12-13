package org.fossify.messages.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.fossify.commons.extensions.copyToClipboard
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.extensions.markMessageRead
import org.fossify.messages.extensions.notificationHelper
import org.fossify.messages.extensions.updateLastConversationMessage
import org.fossify.messages.helpers.COPY
import org.fossify.messages.helpers.IS_MMS
import org.fossify.messages.helpers.MARK_AS_READ
import org.fossify.messages.helpers.MESSAGE_ID
import org.fossify.messages.helpers.THREAD_ID
import org.fossify.messages.helpers.THREAD_TEXT
import org.fossify.messages.helpers.refreshConversations

class MarkAsReadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            MARK_AS_READ, COPY -> {
                val threadId = intent.getLongExtra(THREAD_ID, 0L)
                val messageId = intent.getLongExtra(MESSAGE_ID, 0L)
                val isMms = intent.getBooleanExtra(IS_MMS, false)
                if (intent.action == COPY) {
                    context.copyToClipboard(intent.getStringExtra(THREAD_TEXT).orEmpty())
                }

                context.notificationHelper.cancelMessageNotification(threadId, messageId, isMms)
                ensureBackgroundThread {
                    context.markMessageRead(messageId, isMms)
                    context.updateLastConversationMessage(threadId)
                    refreshConversations()
                }
            }
        }
    }
}
