
package com.monolith

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class AppDatabaseInstrumentationTest {

    @Test
    fun messageCanBeInsertedAndReadBack() {
        // Use the isolated instrumentation package, not app user data.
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
}
