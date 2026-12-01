
package com.monolith

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.database.sqlite.SQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class AppDatabaseInstrumentationTest {

    @Test
    fun messageCanBeInsertedAndReadBack() {
        val testContext = InstrumentationRegistry
            .getInstrumentation()
            .context

        val databaseName = "monolith_database"

        testContext.deleteDatabase(databaseName)

        val database = AppDatabase(testContext)

        try {
            val conversationId = "ci-test-${UUID.randomUUID()}"

            val originalMessage = MessageEntity(
                id = "ci-message-${UUID.randomUUID()}",
                conversationId = conversationId,
                senderId = "ci-test",
                role = "user",
                content = "MONOLITH_DATABASE_INTEGRITY_TEST",
                timestamp = System.currentTimeMillis()
            )

            database.insertMessage(originalMessage)

            val restoredMessages =
                database.getMessagesForConversation(conversationId)

            assertEquals(1, restoredMessages.size)
            assertEquals(originalMessage.id, restoredMessages[0].id)
            assertEquals(originalMessage.content, restoredMessages[0].content)
            assertEquals(
                originalMessage.conversationId,
                restoredMessages[0].conversationId
            )

            assertTrue(restoredMessages[0].timestamp > 0)
        } finally {
            database.close()
            testContext.deleteDatabase(databaseName)
        }
    }

    @Test
    fun upgradingFromVersion12To13PreservesExistingData() {
        val testContext = InstrumentationRegistry
            .getInstrumentation()
            .context

        val databaseName = "monolith_database"

        testContext.deleteDatabase(databaseName)

        val preservedValue = "MONOLITH_MIGRATION_PRESERVATION_TEST"

        testContext.openOrCreateDatabase(
            databaseName,
            0,
            null
        ).use { legacyDatabase ->

            legacyDatabase.execSQL(
                "CREATE TABLE migration_probe (value TEXT NOT NULL)"
            )

            legacyDatabase.execSQL(
                "INSERT INTO migration_probe(value) VALUES (?)",
                arrayOf(preservedValue)
            )

            legacyDatabase.version = 12
        }

        val database = AppDatabase(testContext)

        try {
            val upgradedDatabase = database.writableDatabase

            assertEquals(13, upgradedDatabase.version)

            val preservedData = upgradedDatabase.rawQuery(
                "SELECT value FROM migration_probe LIMIT 1",
                null
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                cursor.getString(0)
            }

            assertEquals(preservedValue, preservedData)

            val deletionTableExists = upgradedDatabase.rawQuery(
                """
                SELECT 1 FROM sqlite_master
                WHERE type = 'table'
                AND name = 'message_deletion_reviews'
                """.trimIndent(),
                null
            ).use { cursor ->
                cursor.moveToFirst()
            }

            assertTrue(deletionTableExists)

            val archiveTableExists = upgradedDatabase.rawQuery(
                """
                SELECT 1 FROM sqlite_master
                WHERE type = 'table'
                AND name = 'message_deletion_archives'
                """.trimIndent(),
                null
            ).use { cursor ->
                cursor.moveToFirst()
            }

            assertTrue(archiveTableExists)

        } finally {
            database.close()
            testContext.deleteDatabase(databaseName)
        }
    }
}
