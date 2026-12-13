package org.fossify.messages.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

// The telephony provider can hand a deleted message's id to a later one, so the date is
// stored as well and a row only applies to the message that matches both.
@Entity(
    tableName = "message_folders",
    primaryKeys = ["message_id", "is_mms"],
    foreignKeys = [
        ForeignKey(
            entity = Folder::class,
            parentColumns = ["id"],
            childColumns = ["folder_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["folder_id"])]
)
data class MessageFolder(
    @ColumnInfo(name = "message_id") val messageId: Long,
    @ColumnInfo(name = "is_mms") val isMMS: Boolean,
    @ColumnInfo(name = "date") val date: Int,
    @ColumnInfo(name = "folder_id") val folderId: Long,
) {
    constructor(message: Message, folderId: Long) :
        this(message.id, message.isMMS, message.date, folderId)

    fun belongsTo(message: Message) =
        messageId == message.id && isMMS == message.isMMS && date == message.date
}
