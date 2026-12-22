
package com.monolith

import android.content.Context
import android.content.ContextWrapper
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID


private class IsolatedDatabaseContext(base: Context) : ContextWrapper(base) {
    // Use the target application's valid private cache directory, but keep test
    // databases in a dedicated subdirectory separate from the production DB.
    private val databaseDirectory = File(
        base.cacheDir,
        "monolith-instrumentation/databases"
    ).apply {
        // createDirectories is idempotent and tolerates another test creating
        // the shared parent path concurrently.
        Files.createDirectories(toPath())
        check(isDirectory) {
            "Instrumentation database path is not a directory: $absolutePath"
        }
    }

    override fun getDatabasePath(name: String): File =
        File(databaseDirectory, name)

    override fun deleteDatabase(name: String): Boolean =
        SQLiteDatabase.deleteDatabase(getDatabasePath(name))

    override fun openOrCreateDatabase(
        name: String,
        mode: Int,
        factory: SQLiteDatabase.CursorFactory?
    ): SQLiteDatabase = openIsolatedDatabase(name, mode, factory, null)

    override fun openOrCreateDatabase(
        name: String,
        mode: Int,
        factory: SQLiteDatabase.CursorFactory?,
        errorHandler: DatabaseErrorHandler?
    ): SQLiteDatabase = openIsolatedDatabase(name, mode, factory, errorHandler)

    private fun openIsolatedDatabase(
        name: String,
        mode: Int,
        factory: SQLiteDatabase.CursorFactory?,
        errorHandler: DatabaseErrorHandler?
    ): SQLiteDatabase {
        val databaseFile = getDatabasePath(name)
        check(databaseFile.parentFile?.let { it.isDirectory || it.mkdirs() } == true) {
            "Unable to create isolated database parent directory: ${databaseFile.absolutePath}"
        }

        // Match Android ContextImpl flag semantics while keeping the test DB isolated.
        var flags = SQLiteDatabase.CREATE_IF_NECESSARY
        if ((mode and Context.MODE_ENABLE_WRITE_AHEAD_LOGGING) != 0) {
            flags = flags or SQLiteDatabase.ENABLE_WRITE_AHEAD_LOGGING
        }
        if ((mode and Context.MODE_NO_LOCALIZED_COLLATORS) != 0) {
            flags = flags or SQLiteDatabase.NO_LOCALIZED_COLLATORS
        }
        return SQLiteDatabase.openDatabase(databaseFile.absolutePath, factory, flags, errorHandler)
    }
}

private fun deleteIsolatedDatabase(context: Context, name: String) {
    SQLiteDatabase.deleteDatabase(context.getDatabasePath(name))
}

@RunWith(AndroidJUnit4::class)
class AppDatabaseInstrumentationTest {

    @Test
    fun isolatedContextPreservesWriteAheadLoggingMode() {
        val testContext = IsolatedDatabaseContext(
            InstrumentationRegistry.getInstrumentation().targetContext
        )
        val databaseName = "monolith-mode-" + UUID.randomUUID().toString()
        val database = testContext.openOrCreateDatabase(
            databaseName,
            Context.MODE_ENABLE_WRITE_AHEAD_LOGGING,
            null
        )
        try {
            assertTrue(database.isWriteAheadLoggingEnabled)
        } finally {
            database.close()
            deleteIsolatedDatabase(testContext, databaseName)
        }
    }

    @Test
    fun messageCanBeInsertedAndReadBack() {
        val testContext = IsolatedDatabaseContext(
            InstrumentationRegistry.getInstrumentation().targetContext
        )

        val databaseName = "monolith_database"

        deleteIsolatedDatabase(testContext, databaseName)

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
            deleteIsolatedDatabase(testContext, databaseName)
        }
    }

    @Test
    fun upgradingFromVersion12To13PreservesExistingMessages() {
        val testContext = IsolatedDatabaseContext(
            InstrumentationRegistry.getInstrumentation().targetContext
        )

        val databaseName = "monolith_database"

        deleteIsolatedDatabase(testContext, databaseName)

        val messageId = "legacy-message-${UUID.randomUUID()}"
        val conversationId = "legacy-conversation-${UUID.randomUUID()}"
        val messageContent = "MONOLITH_REAL_MESSAGE_MIGRATION_TEST"

        testContext.openOrCreateDatabase(
            databaseName,
            0,
            null
        ).use { legacyDatabase ->

            legacyDatabase.execSQL("""
                CREATE TABLE messages (
                    id TEXT PRIMARY KEY,
                    conversationId TEXT,
                    senderId TEXT,
                    role TEXT,
                    content TEXT,
                    timestamp INTEGER,
                    attachmentUris TEXT,
                    isEncrypted INTEGER,
                    reactionType TEXT,
                    reactionColor TEXT,
                    linkedMessageIds TEXT,
                    isPinned INTEGER,
                    pinCategory TEXT,
                    iconType TEXT,
                    pathColor TEXT,
                    uuid TEXT,
                    modelName TEXT,
                    isEdited INTEGER,
                    originalContent TEXT,
                    editReason TEXT,
                    editedTimestamp INTEGER
                )
            """.trimIndent())

            legacyDatabase.execSQL(
                """
                INSERT INTO messages (
                    id, conversationId, senderId,
                    role, content, timestamp
                ) VALUES (?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf(
                    messageId,
                    conversationId,
                    "legacy-user",
                    "user",
                    messageContent,
                    System.currentTimeMillis()
                )
            )

            legacyDatabase.version = 12
        }

        val database = AppDatabase(testContext)

        try {
            val upgradedDatabase = database.writableDatabase

            assertEquals(13, upgradedDatabase.version)

            // Verify migrated data through MONOLITH's real message reader.
            val restoredMessages =
                database.getMessagesForConversation(conversationId)

            assertEquals(1, restoredMessages.size)

            val preservedMessage = restoredMessages.single()
            assertEquals(messageId, preservedMessage.id)
            assertEquals(messageId, preservedMessage.uuid)
            assertEquals(conversationId, preservedMessage.conversationId)
            assertEquals("legacy-user", preservedMessage.senderId)
            assertEquals("user", preservedMessage.role)
            assertEquals(messageContent, preservedMessage.content)

            assertTrue(preservedMessage.timestamp > 0)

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
            deleteIsolatedDatabase(testContext, databaseName)
        }
    }
}
