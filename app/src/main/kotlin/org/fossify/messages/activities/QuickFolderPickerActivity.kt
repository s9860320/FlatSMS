package org.fossify.messages.activities

import android.content.Intent
import android.os.Bundle
import android.provider.Telephony
import androidx.appcompat.app.AlertDialog
import org.fossify.commons.extensions.getAlertDialogBuilder
import org.fossify.commons.extensions.toast
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.R
import org.fossify.messages.dialogs.FolderNameDialog
import org.fossify.messages.extensions.foldersDB
import org.fossify.messages.helpers.AgentHandoffHelper
import org.fossify.messages.helpers.IS_MMS
import org.fossify.messages.helpers.MESSAGE_DATE
import org.fossify.messages.helpers.MESSAGE_ID
import org.fossify.messages.helpers.SensitiveHandoffCountdown
import org.fossify.messages.helpers.THREAD_ID
import org.fossify.messages.helpers.THREAD_NUMBER
import org.fossify.messages.helpers.THREAD_TEXT
import org.fossify.messages.helpers.THREAD_TITLE
import org.fossify.messages.helpers.refreshConversations
import org.fossify.messages.models.Folder
import org.fossify.messages.models.Message

/**
 * Lightweight transparent dialog activity launched directly from a notification's Classify button.
 * Runs in its own task (excluded from recents, hidden on lock screen) so the main app stays
 * undisturbed in the background.
 */
class QuickFolderPickerActivity : SimpleActivity() {
    private val handoffCountdown = SensitiveHandoffCountdown()
    private var pickerDialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        useDynamicTheme = false
        super.onCreate(savedInstanceState)
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handoffCountdown.cancelOnLeave()
        dismissPickerDialog()
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        handoffCountdown.cancelOnLeave()
        dismissPickerDialog()
        if (!isChangingConfigurations && !isFinishing) {
            finish()
        }
    }

    private fun dismissPickerDialog() {
        runCatching { pickerDialog?.dismiss() }
        pickerDialog = null
    }

    private fun handleIntent(targetIntent: Intent) {
        val messageId = targetIntent.getLongExtra(MESSAGE_ID, -1L)
        val isMms = targetIntent.getBooleanExtra(IS_MMS, false)
        val date = targetIntent.getIntExtra(MESSAGE_DATE, 0)
        val threadId = targetIntent.getLongExtra(THREAD_ID, 0L)
        val body = targetIntent.getStringExtra(THREAD_TEXT).orEmpty()
        val address = targetIntent.getStringExtra(THREAD_NUMBER).orEmpty()
        val sender = targetIntent.getStringExtra(THREAD_TITLE).orEmpty()

        if (messageId == -1L || date == 0) {
            finish()
            return
        }

        val message = Message(
            id = messageId,
            body = body,
            type = Telephony.Sms.MESSAGE_TYPE_INBOX,
            status = Telephony.Sms.STATUS_NONE,
            participants = arrayListOf(),
            date = date,
            read = true,
            threadId = threadId,
            isMMS = isMms,
            attachment = null,
            senderPhoneNumber = address,
            senderName = sender.ifEmpty { address },
            senderPhotoUri = "",
            subscriptionId = -1
        )

        showFolderPicker(message)
    }

    private fun showFolderPicker(message: Message) {
        ensureBackgroundThread {
            val folders = foldersDB.getFolders()
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                dismissPickerDialog()
                val labels = folders.map { folder ->
                    if (folder.hasTargetAgents) "${folder.name} ↗" else folder.name
                } + getString(org.fossify.commons.R.string.create_new_folder)

                pickerDialog = getAlertDialogBuilder()
                    .setTitle(R.string.move_to_folder)
                    .setItems(labels.toTypedArray()) { _, which ->
                        pickerDialog = null
                        if (which == folders.size) {
                            promptNewFolder(message)
                        } else {
                            fileIntoFolder(message, folders[which])
                        }
                    }
                    .setNegativeButton(org.fossify.commons.R.string.cancel) { _, _ -> finish() }
                    .setOnCancelListener { finish() }
                    .show()
            }
        }
    }

    private fun promptNewFolder(message: Message) {
        FolderNameDialog(this, onCancel = { finish() }) { name ->
            ensureBackgroundThread {
                val createdId = foldersDB.insertFolder(Folder(name = name))
                val folder = Folder(id = createdId, name = name)
                runOnUiThread {
                    fileIntoFolder(message, folder)
                }
            }
        }
    }

    private fun fileIntoFolder(message: Message, folder: Folder) {
        AgentHandoffHelper.moveAndHandoff(
            activity = this,
            messages = listOf(message),
            folderId = folder.id,
            countdown = handoffCountdown,
            onMoved = {
                refreshConversations()
                if (!folder.hasTargetAgents) {
                    toast(getString(R.string.moved_to_folder, folder.name))
                }
            },
            onFinished = {
                if (!isFinishing && !isDestroyed) {
                    finish()
                }
            }
        )
    }
}
