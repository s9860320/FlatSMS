package org.fossify.messages.activities

import android.content.Intent
import android.widget.TextView
import androidx.core.view.GravityCompat
import androidx.core.view.children
import androidx.drawerlayout.widget.DrawerLayout
import org.fossify.commons.dialogs.ConfirmationDialog
import org.fossify.commons.dialogs.RadioGroupDialog
import org.fossify.commons.extensions.beGoneIf
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getColoredDrawableWithColor
import org.fossify.commons.extensions.getContrastColor
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.commons.models.RadioItem
import org.fossify.messages.R
import org.fossify.messages.adapters.InboxAdapter
import org.fossify.messages.databinding.ActivityMainBinding
import org.fossify.messages.databinding.ItemFolderBinding
import org.fossify.messages.dialogs.FolderAgentsDialog
import org.fossify.messages.dialogs.FolderNameDialog
import org.fossify.messages.extensions.config
import org.fossify.messages.extensions.foldersDB
import org.fossify.messages.extensions.getReceivedMessages
import org.fossify.messages.helpers.DrawerSwipeListener
import org.fossify.messages.helpers.FolderDropListener
import org.fossify.messages.helpers.InboxExportHelper
import org.fossify.messages.helpers.SEARCHED_MESSAGE_ID
import org.fossify.messages.helpers.SensitiveHandoffCountdown
import org.fossify.messages.helpers.THREAD_ID
import org.fossify.messages.helpers.THREAD_TITLE
import org.fossify.messages.models.Folder
import org.fossify.messages.models.Message

/**
 * The part of the main screen that lists received messages one by one, and the drawer with the
 * folders they can be filed into.
 */
class InboxController(
    private val activity: SimpleActivity,
    private val binding: ActivityMainBinding,
    private val onRequestSaveMarkdown: (fileName: String, folderName: String, messages: List<Message>) -> Unit,
) {
    private var folders = listOf<Folder>()
    private var messagesByFolder = mapOf<Long, List<Message>>()
    private var currentFolderId = Folder.INBOX_ID
    private val handoffCountdown = SensitiveHandoffCountdown()

    private val adapter = InboxAdapter(
        activity = activity,
        recyclerView = binding.inboxList,
        handoffCountdown = handoffCountdown,
        onExportMessages = { askExportMarkdown(it) },
        itemClick = { openConversation(it) }
    ).also { binding.inboxList.adapter = it }

    init {
        binding.inboxNewFolder.root.apply {
            tag = Folder.NEW_ID
            text = activity.getString(org.fossify.commons.R.string.create_new_folder)
            setOnClickListener {
                FolderNameDialog(activity) { name ->
                    updateFolders { activity.foldersDB.insertFolder(Folder(name = name)) }
                }
            }
        }

        binding.inboxList.addOnItemTouchListener(DrawerSwipeListener(binding.mainDrawer))

        // every row of the drawer is tagged with the id of the folder that a drop on it moves to
        binding.mainDrawer.setOnDragListener(
            FolderDropListener(
                drawer = binding.mainDrawer,
                getFolderRows = { binding.inboxFolders.children.toList() + binding.inboxNewFolder.root },
                onDrop = { messages, folderRow -> adapter.moveToFolder(messages, folderRow.tag as Long) }
            )
        )
    }

    fun updateStyle(textColorChanged: Boolean, fontSizeChanged: Boolean) {
        val textColor = activity.getProperTextColor()
        if (textColorChanged) {
            adapter.updateTextColor(textColor)
        }

        if (fontSizeChanged) {
            adapter.updateFontSize()
        }

        binding.inboxDrawer.setBackgroundColor(activity.getProperBackgroundColor())
        binding.inboxDrawerTitle.setTextColor(activity.getProperPrimaryColor())
        binding.inboxNewFolder.root.setIcon(org.fossify.commons.R.drawable.ic_plus_vector, textColor)
        showFolders()
    }

    /** Returns whether there was an open drawer to close. */
    fun closeDrawer(): Boolean {
        val wasOpen = binding.mainDrawer.isDrawerOpen(GravityCompat.START)
        binding.mainDrawer.closeDrawer(GravityCompat.START)
        return wasOpen
    }

    fun cancelPendingHandoff() {
        handoffCountdown.cancelOnLeave()
    }

    fun load() {
        val isShown = activity.config.inboxView
        binding.mainHolder.beGoneIf(isShown)
        binding.inboxList.beVisibleIf(isShown)
        binding.mainDrawer.setDrawerLockMode(
            if (isShown) DrawerLayout.LOCK_MODE_UNLOCKED else DrawerLayout.LOCK_MODE_LOCKED_CLOSED
        )

        showFolders()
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
                showFolders()
                showCurrentFolder()
            }
        }
    }

    // fills the drawer, and has the top bar name the current folder and lead to the drawer
    private fun showFolders() {
        val isShown = activity.config.inboxView
        val textColor = activity.getProperTextColor()
        val primaryColor = activity.getProperPrimaryColor()
        if (folders.none { it.id == currentFolderId }) {
            currentFolderId = Folder.INBOX_ID
        }

        binding.inboxFolders.removeAllViews()
        val inbox = Folder(Folder.INBOX_ID, activity.getString(R.string.inbox))
        (listOf(inbox) + folders).forEach { folder ->
            val unreadCount = messagesByFolder[folder.id].orEmpty().count { !it.read }
            val label = if (unreadCount > 0) "${folder.name} ($unreadCount)" else folder.name
            val isCurrent = folder.id == currentFolderId
            val isInbox = folder.id == Folder.INBOX_ID
            ItemFolderBinding.inflate(activity.layoutInflater, binding.inboxFolders, true).root.apply {
                tag = folder.id
                text = label
                isSelected = isCurrent
                setIcon(
                    drawableId = when {
                        isInbox -> R.drawable.ic_inbox_vector
                        folder.hasTargetAgents -> org.fossify.commons.R.drawable.ic_share_vector
                        else -> org.fossify.commons.R.drawable.ic_folder_vector
                    },
                    color = if (isCurrent) primaryColor else textColor
                )

                setOnClickListener {
                    currentFolderId = folder.id
                    adapter.finishActMode()
                    closeDrawer()
                    showFolders()
                    showCurrentFolder()
                }

                if (!isInbox) {
                    setOnLongClickListener {
                        showFolderOptions(folder)
                        true
                    }
                }
            }

            if (isCurrent && isShown) {
                binding.mainToolbar.title = label
            }
        }

        binding.mainToolbar.apply {
            if (isShown) {
                val iconColor = activity.getRequiredTopBarColor().getContrastColor()
                navigationIcon = resources.getColoredDrawableWithColor(R.drawable.ic_menu_vector, iconColor)
                setNavigationContentDescription(R.string.folders)
                setNavigationOnClickListener { binding.mainDrawer.openDrawer(GravityCompat.START) }
            } else {
                navigationIcon = null
                title = activity.getString(R.string.app_name)
            }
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

    // a message opens in its conversation, where it can be answered right away
    private fun openConversation(message: Message) {
        Intent(activity, ThreadActivity::class.java).apply {
            putExtra(THREAD_ID, message.threadId)
            putExtra(THREAD_TITLE, message.senderName)
            putExtra(SEARCHED_MESSAGE_ID, message.id)
            activity.startActivity(this)
        }
    }

    private fun showFolderOptions(folder: Folder) {
        val items = arrayListOf(
            RadioItem(FOLDER_TARGET_AGENTS, activity.getString(R.string.folder_target_agents)),
            RadioItem(FOLDER_RENAME, activity.getString(org.fossify.commons.R.string.rename)),
            RadioItem(FOLDER_DELETE, activity.getString(org.fossify.commons.R.string.delete)),
        )

        RadioGroupDialog(activity, items) { option ->
            when (option) {
                FOLDER_TARGET_AGENTS -> FolderAgentsDialog(activity, folder) { selected ->
                    val encoded = Folder.encodeTargetAgents(selected)
                    updateFolders { activity.foldersDB.updateTargetAgents(folder.id, encoded) }
                }

                FOLDER_RENAME -> FolderNameDialog(activity, folder.name) { name ->
                    updateFolders { activity.foldersDB.renameFolder(folder.id, name) }
                }

                FOLDER_DELETE -> {
                    val question = activity.getString(R.string.delete_folder_confirmation, folder.name)
                    ConfirmationDialog(activity, question) {
                        updateFolders { activity.foldersDB.deleteFolder(folder.id) }
                    }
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
        private const val FOLDER_TARGET_AGENTS = 3
    }

    private fun askExportMarkdown(messages: List<Message>) {
        val folderName = folders.firstOrNull { it.id == currentFolderId }?.name
            ?: activity.getString(R.string.inbox)
        val items = arrayListOf(
            RadioItem(0, activity.getString(R.string.export_action_copy)),
            RadioItem(1, activity.getString(R.string.export_action_share)),
            RadioItem(2, activity.getString(R.string.export_action_save)),
        )
        RadioGroupDialog(activity, items, titleId = R.string.export_markdown) { choice ->
            when (choice as Int) {
                0 -> InboxExportHelper.copyAsMarkdown(activity, folderName, messages)
                1 -> InboxExportHelper.shareAsMarkdown(activity, folderName, messages)
                2 -> onRequestSaveMarkdown(
                    InboxExportHelper.defaultFileName(folderName),
                    folderName,
                    messages
                )
            }
        }
    }
}

// the icons come in different sizes, a row shows them all at the same one
private fun TextView.setIcon(drawableId: Int, color: Int) {
    val size = resources.getDimensionPixelSize(org.fossify.commons.R.dimen.list_icon_size_small)
    val icon = resources.getColoredDrawableWithColor(drawableId, color).apply {
        setBounds(0, 0, size, size)
    }

    setTextColor(color)
    setCompoundDrawablesRelative(icon, null, null, null)
}
