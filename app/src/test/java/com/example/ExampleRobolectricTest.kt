package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RitCollegeKnowledge
import com.example.data.local.AppDatabase
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatSessionEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches RIT AI`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("RIT AI", appName)
    }

    @Test
    fun `college knowledge contains Rajeev Institute of Technology Hassan details`() {
        assertTrue(RitCollegeKnowledge.SYSTEM_INSTRUCTION.contains("Rajeev Institute of Technology"))
        assertTrue(RitCollegeKnowledge.SYSTEM_INSTRUCTION.contains("Hassan"))
        assertTrue(RitCollegeKnowledge.SYSTEM_INSTRUCTION.contains("VTU"))
        assertTrue(RitCollegeKnowledge.starterSuggestions.isNotEmpty())
        assertTrue(RitCollegeKnowledge.campusGuideTopics.isNotEmpty())
    }

    @Test
    fun `room dao inserts and retrieves chat sessions and messages`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.chatDao()
            val sessionId = dao.insertSession(ChatSessionEntity(title = "KCET Admissions"))
            dao.insertMessage(
                ChatMessageEntity(
                    sessionId = sessionId,
                    role = "user",
                    content = "What branches are in RIT Hassan?"
                )
            )
            dao.insertMessage(
                ChatMessageEntity(
                    sessionId = sessionId,
                    role = "model",
                    content = "RIT Hassan offers CSE, AI & ML, ISE, ECE, EEE, ME, and Civil."
                )
            )

            val sessions = dao.observeAllSessions().first()
            val messages = dao.observeMessagesForSession(sessionId).first()
            assertEquals(1, sessions.size)
            assertEquals("KCET Admissions", sessions.first().title)
            assertEquals(2, messages.size)
            assertEquals("user", messages[0].role)
            assertEquals("model", messages[1].role)
        } finally {
            db.close()
        }
    }
}
