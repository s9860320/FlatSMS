package org.fossify.messages.adapters

import android.annotation.SuppressLint
import android.content.ClipData
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Menu
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import com.bumptech.glide.Glide
import org.fossify.commons.adapters.MyRecyclerViewListAdapter
import org.fossify.commons.dialogs.RadioGroupDialog
import org.fossify.commons.extensions.applyColorFilter
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.copyToClipboard
import org.fossify.commons.extensions.formatDateOrTime
import org.fossify.commons.extensions.getTextSize
import org.fossify.commons.extensions.setupViewBackground
import org.fossify.commons.helpers.FontHelper
import org.fossify.commons.helpers.SimpleContactsHelper
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.commons.models.RadioItem
import org.fossify.commons.views.MyRecyclerView
import org.fossify.messages.R
import org.fossify.messages.activities.SimpleActivity
import org.fossify.messages.databinding.ItemConversationBinding
import org.fossify.messages.dialogs.DeleteConfirmationDialog
import org.fossify.messages.dialogs.FolderNameDialog
import org.fossify.messages.extensions.config
import org.fossify.messages.extensions.deleteMessage
import org.fossify.messages.extensions.foldersDB
import org.fossify.messages.extensions.markMessagesRead
import org.fossify.messages.extensions.messagesDB
import org.fossify.messages.extensions.moveMessageToRecycleBin
import org.fossify.messages.extensions.notificationHelper
import org.fossify.messages.extensions.updateLastConversationMessage
import org.fossify.messages.helpers.AgentHandoffHelper
import org.fossify.messages.helpers.DraggedMessages
import org.fossify.messages.helpers.SensitiveHandoffCountdown
import org.fossify.messages.helpers.refreshConversations
import org.fossify.messages.models.Folder
import org.fossify.messages.models.Message

/** Received messages one by one, instead of grouped by whoever sent them. */
class InboxAdapter(
    activity: SimpleActivity,
    recyclerView: MyRecyclerView,
    private val handoffCountdown: SensitiveHandoffCountdown,
    private val onExportMessages: (List<Message>) -> Unit = {},
    itemClick: (Message) -> Unit,
) : MyRecyclerViewListAdapter<Message>(
    activity = activity,
    recyclerView = recyclerView,
    diffUtil = MessageDiffCallback(),
    itemClick = itemClick,
) {
    private var fontSize = activity.getTextSize()

    init {
        setHasStableIds(true)
    }

    @SuppressLint("NotifyDataSetChanged")
    fun updateFontSize() {
        fontSize = activity.getTextSize()
        notifyDataSetChanged()
    }

    override fun getActionMenuId() = R.menu.cab_inbox

    override fun prepareActionMode(menu: Menu) {
        menu.findItem(R.id.cab_mark_as_read).isVisible = getSelectedItems().any { !it.read }
    }

    override fun actionItemPressed(id: Int) {
        val messages = getSelectedItems()
        if (messages.isEmpty()) {
            return
        }

        when (id) {
            R.id.cab_copy -> copyMessages(messages)
            R.id.cab_move_to_folder -> askMoveToFolder(messages)
            R.id.cab_delete -> askConfirmDelete(messages)
            R.id.cab_mark_as_read -> markAsRead(messages)
            R.id.cab_select_all -> selectAll()
            R.id.cab_export_markdown -> {
                onExportMessages(messages)
                finishActMode()
            }
        }
    }

    override fun getSelectableItemCount() = itemCount

    override fun getIsItemSelectable(position: Int) = true

    override fun getItemSelectionKey(position: Int) = currentList.getOrNull(position)?.selectionKey()

    override fun getItemKeyPosition(key: Int) = currentList.indexOfFirst { it.selectionKey() == key }

    override fun onActionModeCreated() = Unit

    override fun onActionModeDestroyed() = Unit

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemConversationBinding.inflate(layoutInflater, parent, false)
        return createViewHolder(binding.root)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val message = getItem(position)
        holder.bindView(message, allowSingleClick = true, allowLongClick = true) { itemView, _ ->
            setupView(itemView, message)
        }

        // holding on selects as usual, and moving from there carries the selection to a folder
        holder.itemView.setOnLongClickListener {
            holder.viewLongClicked()
            it.startDragAndDrop(
                ClipData(null, arrayOf(DRAG_MIME_TYPE), ClipData.Item("")),
                View.DragShadowBuilder(it),
                DraggedMessages(getSelectedItems()),
                0
            )
            true
        }
        bindViewHolder(holder)
    }

    override fun getItemId(position: Int) = getItem(position).getStableId()

    override fun onViewRecycled(holder: ViewHolder) {
        super.onViewRecycled(holder)
        if (!activity.isDestroyed && !activity.isFinishing) {
            Glide.with(activity).clear(ItemConversationBinding.bind(holder.itemView).conversationImage)
        }
    }

    private fun askConfirmDelete(messages: List<Message>) {
        val items = resources.getQuantityString(R.plurals.delete_messages, messages.size, messages.size)
        val useRecycleBin = activity.config.useRecycleBin
        val baseString = if (useRecycleBin) {
            org.fossify.commons.R.string.move_to_recycle_bin_confirmation
        } else {
            org.fossify.commons.R.string.deletion_confirmation
        }

        val question = String.format(resources.getString(baseString), items)
        DeleteConfirmationDialog(activity, question, useRecycleBin) { skipRecycleBin ->
            ensureBackgroundThread {
                deleteMessages(messages, toRecycleBin = useRecycleBin && !skipRecycleBin)
            }
        }
    }

    private fun getSelectedItems() = currentList.filter { selectedKeys.contains(it.selectionKey()) }

    private fun Message.selectionKey() = getStableId().hashCode()

    private fun copyMessages(messages: List<Message>) {
        activity.copyToClipboard(messages.joinToString("\n\n") { it.body })
        finishActMode()
    }

    private fun markAsRead(messages: List<Message>) {
        ensureBackgroundThread {
            activity.markMessagesRead(messages.filterNot { it.read })
            refreshAndFinishActMode()
        }
    }

    private fun deleteMessages(messages: List<Message>, toRecycleBin: Boolean) {
        messages.forEach {
            if (toRecycleBin) {
                // the recycle bin only knows messages from the local cache
                activity.messagesDB.insertOrUpdate(it)
                activity.moveMessageToRecycleBin(it.id)
            } else {
                activity.deleteMessage(it.id, it.isMMS)
            }

            activity.notificationHelper.cancelMessageNotification(it.threadId, it.id, it.isMMS)
        }

        activity.updateLastConversationMessage(messages.map { it.threadId }.toSet())
        refreshAndFinishActMode()
    }

    /** Asks for the name of the folder first when it is yet to be created. */
    fun moveToFolder(messages: List<Message>, folderId: Long) {
        if (folderId == Folder.NEW_ID) {
            FolderNameDialog(activity) { name ->
                ensureBackgroundThread {
                    val createdId = activity.foldersDB.insertFolder(Folder(name = name))
                    activity.runOnUiThread {
                        executeMove(messages, createdId)
                    }
                }
            }
        } else {
            executeMove(messages, folderId)
        }
    }

    private fun executeMove(messages: List<Message>, folderId: Long) {
        AgentHandoffHelper.moveAndHandoff(
            activity = activity,
            messages = messages,
            folderId = folderId,
            countdown = handoffCountdown,
            onMoved = {
                refreshConversations()
                finishActMode()
            }
        )
    }

    private fun askMoveToFolder(messages: List<Message>) {
        ensureBackgroundThread {
            val folders = activity.foldersDB.getFolders()
            val targets = listOf(Folder.INBOX_ID to activity.getString(R.string.inbox)) +
                folders.map { it.id to it.name } +
                (Folder.NEW_ID to activity.getString(org.fossify.commons.R.string.create_new_folder))

            val items = targets.mapIndexed { index, (folderId, name) -> RadioItem(index, name, folderId) }
            activity.runOnUiThread {
                RadioGroupDialog(activity, ArrayList(items), titleId = R.string.move_to_folder) {
                    moveToFolder(messages, it as Long)
                }
            }
        }
    }

    private fun refreshAndFinishActMode() {
        activity.runOnUiThread {
            refreshConversations()
            finishActMode()
        }
    }

    private fun setupView(view: View, message: Message) {
        ItemConversationBinding.bind(view).apply {
            root.setupViewBackground(activity)
            conversationFrame.isSelected = selectedKeys.contains(message.selectionKey())
            draftIndicator.beGone()
            pinIndicator.beGone()

            val sender = message.senderName.ifEmpty { message.senderPhoneNumber }
            conversationAddress.apply {
                text = sender
                setTextSize(TypedValue.COMPLEX_UNIT_PX, fontSize * SENDER_SIZE)
            }

            conversationBodyShort.apply {
                text = message.body.ifEmpty { context.getString(R.string.attachment) }
                maxLines = BODY_LINES
                alpha = if (message.read) READ_ALPHA else 1f
                setTextSize(TypedValue.COMPLEX_UNIT_PX, fontSize * BODY_SIZE)
            }

            conversationDate.apply {
                text = message.millis().formatDateOrTime(
                    context = context,
                    hideTimeOnOtherDays = true,
                    showCurrentYear = false
                )

                setTextSize(TypedValue.COMPLEX_UNIT_PX, fontSize * DATE_SIZE)
            }

            val style = if (message.read) Typeface.NORMAL else Typeface.BOLD
            val customTypeface = FontHelper.getTypeface(activity)
            arrayOf(conversationAddress, conversationBodyShort, conversationDate).forEach {
                it.setTypeface(customTypeface, style)
                it.setTextColor(textColor)
            }

            unreadCountBadge.apply {
                beVisibleIf(!message.read)
                text = ""
                background?.applyColorFilter(properPrimaryColor)
            }

            SimpleContactsHelper(activity).loadContactImage(
                path = message.senderPhotoUri,
                imageView = conversationImage,
                placeholderName = sender
            )
        }
    }

    private class MessageDiffCallback : DiffUtil.ItemCallback<Message>() {
        override fun areItemsTheSame(oldItem: Message, newItem: Message): Boolean {
            return oldItem.getStableId() == newItem.getStableId()
        }

        override fun areContentsTheSame(oldItem: Message, newItem: Message): Boolean {
            return oldItem == newItem
        }
    }

    companion object {
        private const val BODY_LINES = 3
        private const val SENDER_SIZE = 1.2f
        private const val BODY_SIZE = 0.9f
        private const val DATE_SIZE = 0.8f
        private const val READ_ALPHA = 0.7f
        private const val DRAG_MIME_TYPE = "application/x-inbox-messages"
    }
}
