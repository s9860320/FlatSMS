package org.fossify.messages.activities

import android.content.Intent
import android.os.Bundle
import android.provider.Telephony
import android.view.WindowManager
import org.fossify.commons.extensions.toast
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.R
import org.fossify.messages.dialogs.FolderNameDialog
import org.fossify.messages.dialogs.FolderPickerBottomSheet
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
 * Lightweight transparent activity launched directly from a notification's Classify button.
 * Presents a Material 3 Bottom Sheet in its own isolated task (excluded from recents, hidden on
 * lock screen) so the main app stays undisturbed in the background.
 */
class QuickFolderPickerActivity : SimpleActivity() {
    private val handoffCountdown = SensitiveHandoffCountdown()
    private var pickerSheet: FolderPickerBottomSheet? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        useDynamicTheme = false
        super.onCreate(savedInstanceState)
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handoffCountdown.cancelOnLeave()
        dismissPickerSheet()
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        handoffCountdown.cancelOnLeave()
        dismissPickerSheet()
        if (!isChangingConfigurations && !isFinishing) {
            finish()
        }
    }

    private fun dismissPickerSheet() {
        pickerSheet?.dismiss()
        pickerSheet = null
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
        dismissPickerSheet()
        val preview = buildSubtitle(message)
        val sheet = FolderPickerBottomSheet(
            activity = this,
            subtitle = preview,
            includeInbox = false,
            onSelectFolder = { folderId ->
                pickerSheet = null
                clearBackdropDim()
                fileIntoFolder(message, folderId)
            },
            onCreateNewFolder = {
                pickerSheet = null
                promptNewFolder(message)
            },
            onCancel = { finish() }
        )
        pickerSheet = sheet
        sheet.show()
    }

    private fun buildSubtitle(message: Message): String {
        val sender = message.senderName.ifBlank { message.senderPhoneNumber }
        val snippet = message.body.replace('\n', ' ').trim()
        return when {
            sender.isNotBlank() && snippet.isNotBlank() -> "$sender · $snippet"
            snippet.isNotBlank() -> snippet
            else -> sender
        }
    }

    private fun clearBackdropDim() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setDimAmount(0f)
    }

    private fun promptNewFolder(message: Message) {
        FolderNameDialog(this, onCancel = { finish() }) { name ->
            ensureBackgroundThread {
                val createdId = foldersDB.insertFolder(Folder(name = name))
                runOnUiThread {
                    clearBackdropDim()
                    fileIntoFolder(message, createdId)
                }
            }
        }
    }

    private fun fileIntoFolder(message: Message, folderId: Long) {
        ensureBackgroundThread {
            val folder = foldersDB.getFolder(folderId)
            runOnUiThread {
                if (folder == null || isFinishing || isDestroyed) {
                    finish()
                    return@runOnUiThread
                }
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
    }
}
