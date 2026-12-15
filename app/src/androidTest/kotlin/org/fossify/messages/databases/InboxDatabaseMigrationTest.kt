package org.fossify.messages.databases

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InboxDatabaseMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        InboxDatabase::class.java
    )

    @Test
    fun migrate1To2_preservesFoldersAndAssignmentsAndDefaultsTargetAgents() {
        val dbName = "inbox-migration-test.db"

        helper.createDatabase(dbName, 1).apply {
            execSQL("INSERT INTO folders (id, name) VALUES (1, 'Delivery')")
            execSQL("INSERT INTO folders (id, name) VALUES (2, 'Bills')")
            execSQL(
                "INSERT INTO message_folders (message_id, is_mms, date, folder_id) " +
                    "VALUES (42, 0, 1700000000, 1)"
            )
            close()
        }

        val migratedDb = helper.runMigrationsAndValidate(dbName, 2, true)

        migratedDb.query("SELECT id, name, target_agents FROM folders ORDER BY id").use { cursor ->
            assertEquals(2, cursor.count)
            assertTrue(cursor.moveToFirst())
            assertEquals(1L, cursor.getLong(0))
            assertEquals("Delivery", cursor.getString(1))
            assertEquals("", cursor.getString(2))

            assertTrue(cursor.moveToNext())
            assertEquals(2L, cursor.getLong(0))
            assertEquals("Bills", cursor.getString(1))
            assertEquals("", cursor.getString(2))
        }

        migratedDb.query("SELECT message_id, is_mms, date, folder_id FROM message_folders").use { cursor ->
            assertEquals(1, cursor.count)
            assertTrue(cursor.moveToFirst())
            assertEquals(42L, cursor.getLong(0))
            assertEquals(0, cursor.getInt(1))
            assertEquals(1700000000, cursor.getInt(2))
            assertEquals(1L, cursor.getLong(3))
        }

        migratedDb.close()
    }
}
