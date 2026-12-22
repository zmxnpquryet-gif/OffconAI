package com.localllm.desktop

import com.localllm.android.engine.GenerationChunk
import com.localllm.android.model.ChatAttachment
import com.localllm.android.model.Conversation
import com.localllm.android.model.GenerationSettings
import com.localllm.android.model.LlmModel
import com.localllm.desktop.mcp.DesktopMcpManager
import com.localllm.desktop.rag.DesktopFolderRag
import com.localllm.desktop.state.DesktopChatHistory
import com.localllm.desktop.state.DesktopTurnRunner
import com.localllm.desktop.state.DesktopUiState
import com.localllm.desktop.state.DesktopWorkspaceController
import com.localllm.shared.core.crypto.AesGcmCipher
import com.localllm.shared.core.data.EncryptedConversationStore
import com.localllm.shared.core.engine.EngineChatMessage
import com.localllm.shared.core.engine.SharedLlmEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DesktopChatHistoryTest {
    @get:Rule val temp = TemporaryFolder()
    private val original = ChatAttachment("original.txt", "text/plain", "original.txt", false)
    private val next = ChatAttachment("next.txt", "text/plain", "next.txt", false)

    private fun workspace() = DesktopWorkspaceController(
        dataDir = temp.newFolder(),
        initialHardware = DesktopUiState().hardware,
        userHome = temp.newFolder(),
        key = AesGcmCipher.generateKey()
    )

    private suspend fun DesktopWorkspaceController.waitForReply() =
        withTimeout(5_000) { state.first { !it.isGenerating } }

    @Test fun conversationChangesRestoreOnlyTheSelectedDraft() = runBlocking {
        workspace().use { ws ->
            ws.newConversation()
            val first = requireNotNull(ws.state.value.activeConversationId)
            ws.newConversation()
            val second = requireNotNull(ws.state.value.activeConversationId)
            ws.setComposerDraft("second draft")
            ws.addAttachment(original)
            ws.selectConversation(second)
            assertEquals(listOf(original), ws.state.value.pendingAttachments)
            ws.selectConversation(first)
            assertEquals("", ws.state.value.composerDraft)
            assertTrue(ws.state.value.pendingAttachments.isEmpty())
            ws.setComposerDraft("first draft")
            ws.addAttachment(next)
            ws.selectConversation(second)
            assertEquals("second draft", ws.state.value.composerDraft)
            assertEquals(listOf(original), ws.state.value.pendingAttachments)
            ws.selectConversation(first)
            assertEquals("first draft", ws.state.value.composerDraft)
            assertEquals(listOf(next), ws.state.value.pendingAttachments)
            ws.deleteConversation(first)
            assertEquals(second, ws.state.value.activeConversationId)
            assertEquals(listOf(original), ws.state.value.pendingAttachments)
            ws.selectConversation(first)
            assertEquals(second, ws.state.value.activeConversationId)
            ws.sendMessage(ws.state.value.composerDraft)
            val after = ws.waitForReply()
            assertEquals("second draft", after.messages.first().content)
            assertEquals("", after.composerDraft)
            assertTrue(after.pendingAttachments.isEmpty())
        }
    }

    @Test fun regeneratePreservesOriginalUserAndDoesNotConsumeNextDraft() = runBlocking {
        workspace().use { ws ->
            ws.addAttachment(original)
            ws.sendMessage("Summarize")
            val first = ws.waitForReply().messages.first()
            ws.addAttachment(next)
            ws.regenerateLastAssistant()
            val after = ws.waitForReply()
            assertEquals(first, after.messages.first())
            assertEquals(listOf(next), after.pendingAttachments)
            assertEquals(2, after.messages.size)
            ws.forkConversationFrom(after.messages.last().id)
            assertTrue(ws.state.value.pendingAttachments.isEmpty())
        }
    }

    private open class PausedEngine(private val cancelImmediately: Boolean = false) : SharedLlmEngine {
        override val activeModel: LlmModel? = null
        override val isModelLoaded = true
        override suspend fun loadModel(model: LlmModel, settings: GenerationSettings) = "ready"
        override suspend fun unloadModel() = Unit
        override fun stopGeneration() = Unit
        override fun generateStream(
            messages: List<EngineChatMessage>, settings: GenerationSettings,
            imagePaths: List<String>, maxTokens: Int?
        ) = flow {
            emit(GenerationChunk("a", false, "", "partial", 0f, 0f, 1, false))
            if (cancelImmediately) throw CancellationException()
            emit(GenerationChunk("b", false, "", "partial answer", 0f, 0f, 2, false))
            awaitCancellation()
        }
    }

    private enum class Replay { FAIL, STOP, SUCCESS }

    @Test fun failedRegenerationRetainsSavedAnswer() = verifyReplay(Replay.FAIL)
    @Test fun interruptedRegenerationRetainsSavedAnswer() = verifyReplay(Replay.STOP)
    @Test fun successfulRegenerationUsesEveryOriginalAttachment() = verifyReplay(Replay.SUCCESS)

    private fun verifyReplay(mode: Replay) = runTest {
        val dir = temp.newFolder()
        val images = listOf("a.png", "b.png").map { ChatAttachment(it, "image/png", it, true) }
        val state = MutableStateFlow(DesktopUiState(pendingAttachments = images))
        val inputs = mutableListOf<List<String>>()
        val engine = object : PausedEngine() {
            override fun generateStream(
                messages: List<EngineChatMessage>, settings: GenerationSettings,
                imagePaths: List<String>, maxTokens: Int?
            ) = flow {
                inputs += imagePaths
                if (inputs.size > 1) {
                    emit(GenerationChunk("a", true, "thinking", "", 0f, 0f, 1))
                    when (mode) {
                        Replay.FAIL -> error("interrupted engine")
                        Replay.STOP -> awaitCancellation()
                        Replay.SUCCESS -> Unit
                    }
                }
                val answer = if (inputs.size == 1) "original" else "replacement"
                emit(GenerationChunk(answer, false, "", answer, 0f, 0f, 2, true))
            }
        }
        EncryptedConversationStore(File(dir, "history.db"), AesGcmCipher.generateKey()).use { store ->
            DesktopFolderRag(File(dir, "rag.db")).use { rag ->
                DesktopMcpManager().use { mcp ->
                    val chat = DesktopChatHistory(this, state, store, engine, rag, mcp) { null }
                    chat.sendMessage("compare")
                    testScheduler.runCurrent()
                    val id = requireNotNull(state.value.activeConversationId)
                    val saved = store.listMessages(id)
                    assertEquals("original", saved.last().content)
                    chat.regenerateLastAssistant()
                    testScheduler.runCurrent()
                    if (mode == Replay.STOP) {
                        chat.newConversation()
                        testScheduler.runCurrent()
                        chat.selectConversation(id)
                    }
                    assertFalse(state.value.isGenerating)
                    assertEquals(store.listMessages(id), state.value.messages)
                    if (mode == Replay.SUCCESS) {
                        assertEquals(inputs.first(), inputs.last())
                        assertEquals("replacement", state.value.messages.last().content)
                        assertEquals(saved.map { it.id }, state.value.messages.map { it.id })
                    } else {
                        assertEquals(saved, state.value.messages)
                    }
                }
            }
        }
    }

    @Test fun switchStopDeleteAndReturnIgnoreDelayedCompletion() = runTest {
        val dir = temp.newFolder()
        val state = MutableStateFlow(DesktopUiState())
        EncryptedConversationStore(File(dir, "history.db"), AesGcmCipher.generateKey()).use { store ->
            DesktopFolderRag(File(dir, "rag.db")).use { rag ->
                DesktopMcpManager().use { mcp ->
                    val chat = DesktopChatHistory(this, state, store, PausedEngine(), rag, mcp) { null }
                    chat.sendMessage("first")
                    testScheduler.runCurrent()
                    val first = requireNotNull(state.value.activeConversationId)
                    chat.regenerateLastAssistant()
                    assertTrue(state.value.isGenerating)
                    assertEquals("first", store.listMessages(first).single().content)
                    chat.newConversation()
                    val second = requireNotNull(state.value.activeConversationId)
                    assertFalse(state.value.isGenerating)
                    assertNull(state.value.streamingMessage)
                    assertEquals("partial answer", store.listMessages(first).last().content)

                    chat.sendMessage("second")
                    testScheduler.runCurrent()
                    assertEquals("second", state.value.messages.single().content)
                    assertEquals(second, state.value.streamingMessage?.conversationId)
                    chat.deleteConversation(second)
                    testScheduler.runCurrent()
                    assertTrue(store.listMessages(second).isEmpty())
                    assertEquals(first, state.value.activeConversationId)
                    assertEquals("partial answer", state.value.messages.last().content)
                    assertFalse(state.value.isGenerating)

                    chat.sendMessage("stop before loading")
                    chat.stopGeneration()
                    testScheduler.runCurrent()
                    assertNull(state.value.streamingMessage)
                    assertFalse(state.value.isGenerating)
                    assertEquals("stop before loading", state.value.messages.last().content)
                }
            }
        }
    }

    @Test fun cancelledStreamCompletesExactlyOnce() = runBlocking {
        val dir = temp.newFolder()
        val engine = PausedEngine(cancelImmediately = true)
        EncryptedConversationStore(File(dir, "history.db"), AesGcmCipher.generateKey()).use { store ->
            DesktopFolderRag(File(dir, "rag.db")).use { rag ->
                store.upsertConversation(Conversation(id = "first"))
                var finished = 0
                var cleared = 0
                try {
                    DesktopTurnRunner.runTurn(
                        convId = "first", promptText = "prompt", history = emptyList(),
                        attachments = emptyList(), baseSystemPrompt = "", settings = GenerationSettings(),
                        engine = engine, folderRag = rag, store = store, onEvidence = {},
                        onStreaming = { if (it == null) cleared++ }, onFinished = { finished++ }
                    )
                    fail("Expected cancellation")
                } catch (_: CancellationException) {
                    assertEquals(1, finished)
                    assertEquals(1, cleared)
                    assertEquals("partial", store.listMessages("first").single().content)
                }
            }
        }
    }
}
