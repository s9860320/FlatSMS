package org.fossify.messages.activities

import android.content.Intent
import com.google.android.material.tabs.TabLayout
import org.fossify.commons.dialogs.ConfirmationDialog
import org.fossify.commons.dialogs.RadioGroupDialog
import org.fossify.commons.extensions.beGoneIf
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.commons.models.RadioItem
import org.fossify.messages.R
import org.fossify.messages.adapters.InboxAdapter
import org.fossify.messages.databinding.ActivityMainBinding
import org.fossify.messages.dialogs.FolderNameDialog
import org.fossify.messages.dialogs.InboxMessageDialog
import org.fossify.messages.extensions.config
import org.fossify.messages.extensions.foldersDB
import org.fossify.messages.extensions.getReceivedMessages
import org.fossify.messages.extensions.markMessagesRead
import org.fossify.messages.helpers.IS_MMS
import org.fossify.messages.helpers.MESSAGE_ID
import org.fossify.messages.helpers.refreshConversations
import org.fossify.messages.models.Folder
import org.fossify.messages.models.Message

/** The part of the main screen that lists received messages one by one, with its folder tabs. */
class InboxController(
    private val activity: SimpleActivity,
    private val binding: ActivityMainBinding,
) {
    private var folders = listOf<Folder>()
    private var messagesByFolder = mapOf<Long, List<Message>>()
    private var currentFolderId = Folder.INBOX_ID
    private var messageToOpen: Pair<Long, Boolean>? = null

    private val adapter = InboxAdapter(activity, binding.inboxList) { openMessage(it) }
        .also { binding.inboxList.adapter = it }

    private val tabListener = object : TabLayout.OnTabSelectedListener {
        override fun onTabSelected(tab: TabLayout.Tab) {
            currentFolderId = (tab.tag as Folder).id
            adapter.finishActMode()
            showCurrentFolder()
        }

        override fun onTabUnselected(tab: TabLayout.Tab) = Unit

        override fun onTabReselected(tab: TabLayout.Tab) = Unit
    }

    fun updateStyle(textColorChanged: Boolean, fontSizeChanged: Boolean) {
        val textColor = activity.getProperTextColor()
        val primaryColor = activity.getProperPrimaryColor()
        if (textColorChanged) {
            adapter.updateTextColor(textColor)
        }

        if (fontSizeChanged) {
            adapter.updateFontSize()
        }

        binding.inboxFolderTabs.setTabTextColors(textColor, primaryColor)
        binding.inboxFolderTabs.setSelectedTabIndicatorColor(primaryColor)
    }

    /** A notification of a message leads here, to show that message once the inbox has it. */
    fun openWhenLoaded(intent: Intent) {
        val messageId = intent.getLongExtra(MESSAGE_ID, -1L)
        if (messageId != -1L) {
            messageToOpen = messageId to intent.getBooleanExtra(IS_MMS, false)
            intent.removeExtra(MESSAGE_ID)
        }
    }

    fun load() {
        val isShown = activity.config.inboxView
        binding.mainHolder.beGoneIf(isShown)
        binding.inboxHolder.beVisibleIf(isShown)
        if (!isShown) {
            return
        }

        ensureBackgroundThread {
            val messages = activity.getReceivedMessages()
            val newFolders = activity.foldersDB.getFolders()
            val assigned = activity.foldersDB.getMessageFolders()
                .associateBy { it.messageId to it.isMMS }

            val newMessagesByFolder = messages.groupBy { message ->
                assigned[message.id to message.isMMS]?.takeIf { it.belongsTo(message) }?.folderId
                    ?: Folder.INBOX_ID
            }

            activity.runOnUiThread {
                folders = newFolders
                messagesByFolder = newMessagesByFolder
                setupTabs()
                showCurrentFolder()

                val (messageId, isMms) = messageToOpen ?: return@runOnUiThread
                messageToOpen = null
                messages.firstOrNull { it.id == messageId && it.isMMS == isMms }
                    ?.let { openMessage(it) }
            }
        }
    }

    fun createFolder() {
        FolderNameDialog(activity) { name ->
            updateFolders { activity.foldersDB.insertFolder(Folder(name = name)) }
        }
    }

    private fun setupTabs() {
        if (folders.none { it.id == currentFolderId }) {
            currentFolderId = Folder.INBOX_ID
        }

        binding.inboxFolderTabs.apply {
            removeOnTabSelectedListener(tabListener)
            removeAllTabs()
            val inbox = Folder(Folder.INBOX_ID, activity.getString(R.string.inbox))
            (listOf(inbox) + folders).forEach { folder ->
                val unreadCount = messagesByFolder[folder.id].orEmpty().count { !it.read }
                val tab = newTab()
                    .setText(if (unreadCount > 0) "${folder.name} ($unreadCount)" else folder.name)
                    .setTag(folder)

                if (folder.id != Folder.INBOX_ID) {
                    tab.view.setOnLongClickListener {
                        showFolderOptions(folder)
                        true
                    }
                }

                addTab(tab, folder.id == currentFolderId)
            }
            addOnTabSelectedListener(tabListener)
        }
    }

    private fun showCurrentFolder() {
        val wasAtTop = !binding.inboxList.canScrollVertically(-1)
        adapter.submitList(messagesByFolder[currentFolderId].orEmpty()) {
            if (wasAtTop) {
                binding.inboxList.scrollToPosition(0)
            }
        }
    }

    private fun openMessage(message: Message) {
        InboxMessageDialog(activity, message) {
            adapter.askConfirmDelete(listOf(message))
        }

        if (!message.read) {
            ensureBackgroundThread {
                activity.markMessagesRead(listOf(message))
                refreshConversations()
            }
        }
    }

    private fun showFolderOptions(folder: Folder) {
        val items = arrayListOf(
            RadioItem(FOLDER_RENAME, activity.getString(org.fossify.commons.R.string.rename)),
            RadioItem(FOLDER_DELETE, activity.getString(org.fossify.commons.R.string.delete)),
        )

        RadioGroupDialog(activity, items) { option ->
            if (option == FOLDER_RENAME) {
                FolderNameDialog(activity, folder.name) { name ->
                    updateFolders { activity.foldersDB.renameFolder(folder.id, name) }
                }
            } else {
                val question = activity.getString(R.string.delete_folder_confirmation, folder.name)
                ConfirmationDialog(activity, question) {
                    updateFolders { activity.foldersDB.deleteFolder(folder.id) }
                }
            }
        }
    }

    private fun updateFolders(update: () -> Unit) {
        ensureBackgroundThread {
            update()
            activity.runOnUiThread {
                load()
            }
        }
    }

    companion object {
        private const val FOLDER_RENAME = 1
        private const val FOLDER_DELETE = 2
    }
}
