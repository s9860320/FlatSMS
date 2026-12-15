package org.fossify.messages.interfaces

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import org.fossify.messages.models.Folder
import org.fossify.messages.models.MessageFolder

@Dao
interface FoldersDao {
    @Query("SELECT * FROM folders ORDER BY id")
    fun getFolders(): List<Folder>

    @Query("SELECT * FROM folders WHERE id = :id LIMIT 1")
    fun getFolder(id: Long): Folder?

    @Insert
    fun insertFolder(folder: Folder): Long

    @Query("UPDATE folders SET name = :name WHERE id = :id")
    fun renameFolder(id: Long, name: String)

    @Query("UPDATE folders SET target_agents = :targetAgents WHERE id = :id")
    fun updateTargetAgents(id: Long, targetAgents: String)

    @Query("DELETE FROM folders WHERE id = :id")
    fun deleteFolder(id: Long)

    @Query("SELECT * FROM message_folders")
    fun getMessageFolders(): List<MessageFolder>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertMessageFolders(messageFolders: List<MessageFolder>)

    @Query("DELETE FROM message_folders WHERE message_id = :messageId AND is_mms = :isMMS")
    fun removeMessageFolder(messageId: Long, isMMS: Boolean)
}
