package com.localllm.android.ui.controllers

import android.app.Application
import android.net.Uri
import androidx.room.Room
import com.localllm.android.TestCrypto
import com.localllm.android.data.ModelStorageManager
import com.localllm.android.data.local.ChatDatabase
import com.localllm.android.data.preferences.AppSettingsStore
import com.localllm.android.data.repository.ChatRepository
import com.localllm.android.engine.LlmEngine
import com.localllm.android.i18n.LocalizedStringProvider
import com.localllm.android.model.ChatAttachment
import com.localllm.android.model.ChatMessage
import com.localllm.android.model.Conversation
import com.localllm.android.model.GenerationSettings
import com.localllm.android.model.MessageRole
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ConversationSelectionTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val image = ChatAttachment("content://local/photo", "image/png", "photo.png", true)
    private var stops = 0
    private lateinit var scope: CoroutineScope

    private fun exercise(selectFirst: Boolean = true, block: suspend ConversationController.() -> Unit) = runBlocking {
        TestCrypto.install()
        val owner = SupervisorJob()
        val db = Room.inMemoryDatabaseBuilder(app, ChatDatabase::class.java).allowMainThreadQueries().build()
        try {
            val repo = ChatRepository(db.chatDao())
            scope = CoroutineScope(coroutineContext + owner)
            val controller = ConversationController(
                app, scope, repo, LocalizedStringProvider(app) { "en" },
                { "local" }, { "en" }, { stops++ }, {}
            )
            for (id in listOf("a", "b")) {
                repo.saveConversationAndMessage(
                    Conversation(id = id, title = id),
                    ChatMessage(conversationId = id, role = MessageRole.USER, content = "saved $id")
                )
            }
            withTimeout(10_000) {
                if (selectFirst) {
                    controller.selectConversation("a")
                    controller.messages.first { it.isNotEmpty() }
                }
                controller.block()
            }
        } finally {
            owner.cancelAndJoin()
            db.close()
            TestCrypto.uninstall()
        }
    }

    @Test fun firstSelectionKeepsInputEnteredDuringStartup() = exercise(selectFirst = false) {
        setDraftText(null, "early input")
        setPendingAttachment(image)
        initialize()
        currentConversationId.first { it != null }
        assertEquals("early input", draftText.value)
        assertEquals(image, pendingAttachment.value)
    }

    @Test fun newChatDraftSurvivesVisitingASavedChatUntilHistoryIsCleared() = exercise {
        createNewConversation()
        val id = ensureConversationId()
        setDraftText(id, "not sent")
        setPendingAttachment(image)
        toggleDocumentSelection("notes")
        selectConversation("a")
        assertNull(pendingAttachment.value)
        createNewConversation()
        assertEquals(id, capturePendingDraft(ensureConversationId())?.id)
        assertEquals("not sent", draftText.value)
        assertEquals(image, pendingAttachment.value)
        assertEquals(setOf("notes"), activeDocumentIds.value)
        clearAllHistory()
        currentConversationId.first { it != id }
        assertEquals("", draftText.value)
        assertNull(pendingAttachment.value)
        assertTrue(activeDocumentIds.value.isEmpty())
    }

    private fun ConversationController.runnerWithoutModel(): ChatTurnRunner {
        val strings = LocalizedStringProvider(app) { "en" }
        val store = AppSettingsStore(app)
        val engine = LlmEngine(app)
        val models = ModelPortfolioController(
            app, scope, ModelStorageManager(app), store, engine, null, strings, { GenerationSettings() },
            {}, {}, {}, {}, {}
        )
        val mcp = McpSessionController(scope, store, strings, { GenerationSettings() }, { models.activeToolTemplate.value }, {})
        return ChatTurnRunner(scope, engine, this, models, mcp, strings, { GenerationSettings() }, {}, {}, {})
    }

    @Test fun switchingWhileSendingDoesNotRenameASavedChat() = exercise {
        repository.saveMessage(ChatMessage(conversationId = "a", role = MessageRole.ASSISTANT, content = "reply"))
        messages.first { it.size == 2 }
        runnerWithoutModel().sendMessage("next question")
        createNewConversation()
        val stored = repository.getMessagesForConversation("a").first { it.size == 4 }
        assertTrue(stored.any { it.content == "next question" })
        assertEquals("a", repository.conversations.first().single { it.id == "a" }.title)
    }

    @Test fun newChatAfterSendingDoesNotReopenTheSubmittedDraft() = exercise {
        createNewConversation()
        val sent = ensureConversationId()
        runnerWithoutModel().sendMessage("first question")
        createNewConversation()
        assertTrue(sent != ensureConversationId())
        repository.getMessagesForConversation(sent).first { it.size == 2 }
        assertEquals("first question", repository.conversations.first().single { it.id == sent }.title)
    }

    @Test fun switchingClearsOldTranscriptBeforeTheNextRoomEmission() = exercise {
        selectConversation("b")
        assertTrue(messages.value.all { it.conversationId == "b" })
        assertEquals("saved b", messages.first { it.isNotEmpty() }.single().content)
    }

    @Test fun unsentImageIsConsumedOnlyInItsOwnConversation() = exercise {
        setPendingAttachment(image)
        selectConversation("b")
        assertNull(consumePendingAttachment())
        selectConversation("a")
        assertEquals(image, consumePendingAttachment())
        createNewConversation()
        assertNull(pendingAttachment.value)
        selectConversation("a")
        assertNull(consumePendingAttachment())
    }

    @Test fun draftsReturnWithTheirChatAndIgnoreLateDictation() = exercise {
        setDraftText("a", "draft a")
        selectConversation("b")
        assertEquals("", draftText.value)
        setDraftText("b", "draft b")
        setDraftText("a", "late dictation")
        assertEquals("draft b", draftText.value)
        selectConversation("a")
        assertEquals("draft a", draftText.value)
        setDraftText("a", "")
        selectConversation("b")
        assertEquals("draft b", draftText.value)
        selectConversation("a")
        assertEquals("", draftText.value)
    }

    @Test fun clearingHistoryForgetsAttachmentsAndDocumentSelections() = exercise {
        toggleDocumentSelection("notes")
        setPendingAttachment(image)
        setDraftText("a", "unsent")
        selectConversation("b")
        setPendingAttachment(image)
        clearAllHistory()
        currentConversationId.first { it != null && it != "b" }
        assertNull(pendingAttachment.value)
        assertTrue(activeDocumentIds.value.isEmpty())
        selectConversation("a")
        assertTrue(activeDocumentIds.value.isEmpty())
        assertNull(pendingAttachment.value)
        assertEquals("", draftText.value)
    }

    @Test fun deletingAnotherChatDoesNotStopTheCurrentTurn() = exercise {
        val before = stops
        deleteConversation("b")
        repository.conversations.first { rows -> rows.none { it.id == "b" } }
        assertEquals(before, stops)
        assertEquals("a", currentConversationId.value)
    }

    @Test fun deletingCurrentChatDropsOnlyItsDraftAndSelection() = exercise {
        setDraftText("a", "keep this")
        toggleDocumentSelection("keep")
        selectConversation("b")
        setDraftText("b", "delete this")
        setPendingAttachment(image)
        toggleDocumentSelection("remove")
        deleteConversation("b")
        currentConversationId.first { it != "b" }
        selectConversation("a")
        assertEquals("keep this", draftText.value)
        assertEquals(setOf("keep"), activeDocumentIds.value)
        assertNull(pendingAttachment.value)
        selectConversation("b")
        assertEquals("", draftText.value)
        assertTrue(activeDocumentIds.value.isEmpty())
        assertNull(pendingAttachment.value)
    }

    @Test fun documentFinishingAfterSwitchIsSelectedInOriginalChatOnly() = exercise {
        val file = File(app.cacheDir, "local-notes.txt").apply { writeText("Local project meeting notes.") }
        importDocument(Uri.fromFile(file), file.name)
        selectConversation("b")
        val doc = documentLibrary.first { it.isNotEmpty() }.single()
        assertTrue(activeDocumentIds.value.isEmpty())
        selectConversation("a")
        assertEquals(setOf(doc.id), activeDocumentIds.value)
    }
}
