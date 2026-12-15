package org.fossify.messages.databases

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import org.fossify.messages.interfaces.FoldersDao
import org.fossify.messages.models.Folder
import org.fossify.messages.models.MessageFolder

// Kept apart from MessagesDatabase so that its version numbers never collide with upstream's.
@Database(
    entities = [Folder::class, MessageFolder::class],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)]
)
abstract class InboxDatabase : RoomDatabase() {

    abstract fun FoldersDao(): FoldersDao

    companion object {
        private var db: InboxDatabase? = null

        fun getInstance(context: Context): InboxDatabase {
            if (db == null) {
                synchronized(InboxDatabase::class) {
                    if (db == null) {
                        db = Room.databaseBuilder(
                            context = context.applicationContext,
                            klass = InboxDatabase::class.java,
                            name = "inbox.db"
                        ).build()
                    }
                }
            }
            return db!!
        }
    }
}
