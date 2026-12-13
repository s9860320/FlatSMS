package org.fossify.messages.dialogs

import android.content.Intent
import android.text.util.Linkify
import org.fossify.commons.activities.BaseSimpleActivity
import org.fossify.commons.extensions.copyToClipboard
import org.fossify.commons.extensions.formatDateOrTime
import org.fossify.commons.extensions.getAlertDialogBuilder
import org.fossify.commons.extensions.setupDialogStuff
import org.fossify.messages.R
import org.fossify.messages.activities.ThreadActivity
import org.fossify.messages.databinding.DialogSelectTextBinding
import org.fossify.messages.helpers.SEARCHED_MESSAGE_ID
import org.fossify.messages.helpers.THREAD_ID
import org.fossify.messages.helpers.THREAD_TITLE
import org.fossify.messages.helpers.extractVerificationCode
import org.fossify.messages.models.Message

// a single received message on its own, with the things one usually does with it
class InboxMessageDialog(
    activity: BaseSimpleActivity,
    message: Message,
    onDelete: () -> Unit,
) {
    init {
        val binding = DialogSelectTextBinding.inflate(activity.layoutInflater).apply {
            dialogSelectTextValue.autoLinkMask =
                Linkify.WEB_URLS or Linkify.EMAIL_ADDRESSES or Linkify.PHONE_NUMBERS
            dialogSelectTextValue.text = message.body
        }

        val code = extractVerificationCode(message.body)
        val copyLabel = if (code != null) {
            activity.getString(R.string.copy_value, code)
        } else {
            activity.getString(org.fossify.commons.R.string.copy)
        }

        val date = message.millis().formatDateOrTime(
            context = activity,
            hideTimeOnOtherDays = false,
            showCurrentYear = false
        )

        activity.getAlertDialogBuilder()
            .setPositiveButton(copyLabel) { _, _ -> activity.copyToClipboard(code ?: message.body) }
            .setNegativeButton(org.fossify.commons.R.string.delete) { _, _ -> onDelete() }
            .setNeutralButton(R.string.conversation) { _, _ ->
                Intent(activity, ThreadActivity::class.java).apply {
                    putExtra(THREAD_ID, message.threadId)
                    putExtra(THREAD_TITLE, message.senderName)
                    putExtra(SEARCHED_MESSAGE_ID, message.id)
                    activity.startActivity(this)
                }
            }
            .apply {
                activity.setupDialogStuff(
                    view = binding.root,
                    dialog = this,
                    titleText = "${message.senderName}\n$date"
                )
            }
    }
}
