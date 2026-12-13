package org.fossify.messages.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "folders")
data class Folder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "name") val name: String,
) {
    companion object {
        // messages without a folder are in the inbox, which is not stored
        const val INBOX_ID = 0L

        // stands for a folder that is yet to be created
        const val NEW_ID = -1L
    }
}
