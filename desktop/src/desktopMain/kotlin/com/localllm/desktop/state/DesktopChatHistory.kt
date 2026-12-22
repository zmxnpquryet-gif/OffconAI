package com.localllm.desktop.state

import com.localllm.android.model.ChatAttachment
import com.localllm.android.model.ChatMessage
import com.localllm.android.model.Conversation
import com.localllm.android.model.MessageRole
import com.localllm.android.model.ToolCallTemplate
import com.localllm.desktop.mcp.DesktopMcpManager
import com.localllm.desktop.rag.DesktopFolderRag
import com.localllm.shared.core.data.EncryptedConversationStore
import com.localllm.shared.core.engine.SharedLlmEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Owns desktop conversation changes and the one active inference turn. No network
 * or model loading runs under this lock. Late callbacks from a cancelled turn
 * cannot persist a reply or change the next conversation, even on a quick return.
 */
internal class DesktopChatHistory(
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<DesktopUiState>,
    private val store: EncryptedConversationStore,
    private val engine: SharedLlmEngine,
    private val folderRag: DesktopFolderRag,
    private val mcp: DesktopMcpManager,
    private val prepareModel: suspend () -> String?
) {
    private class Turn(val conversationId: String, val messageId: String) {
        var job: Job? = null
        @Volatile var partial: ChatMessage? = null
    }

    private var active: Turn? = null
    private data class Draft(val text: String, val files: List<ChatAttachment>)
    // Unsent input is local to this window and is never written to chat history.
    private val drafts = mutableMapOf<String, Draft>()

    private fun create(title: String): Conversation {
        val current = state.value
        val conversation = Conversation(
            title = title,
            modelId = current.activeModel?.id ?: "local",
            systemPrompt = current.prefs.systemPrompt
        )
        store.upsertConversation(conversation)
        return conversation
    }

    private fun show(id: String?) {
        val history = id?.let(store::listMessages).orEmpty()
        val conversations = store.listConversations()
        val current = state.value
        val previousId = current.activeConversationId
        val pending = Draft(current.composerDraft, current.pendingAttachments)
        if (previousId != null && conversations.any { it.id == previousId } &&
            (pending.text.isNotEmpty() || pending.files.isNotEmpty())
        ) {
            drafts[previousId] = pending
        }
        val draft = if (previousId == null) pending else id?.let(drafts::remove)
        state.update {
            it.copy(
                destination = DesktopDestination.CHAT,
                activeConversationId = id,
                conversations = conversations,
                messages = history,
                composerDraft = draft?.text.orEmpty(),
                pendingAttachments = draft?.files.orEmpty(),
                streamingMessage = null,
                ragEvidence = emptyList(),
                isGenerating = false
            )
        }
    }

    @Synchronized fun newConversation() {
        stopGeneration()
        show(create("New chat").id)
    }

    @Synchronized fun selectConversation(id: String) {
        val current = state.value
        if (id == current.activeConversationId) {
            state.update { it.copy(destination = DesktopDestination.CHAT) }
            return
        }
        if (current.conversations.none { it.id == id }) return
        stopGeneration()
        show(id)
    }

    @Synchronized fun renameConversation(id: String, title: String) {
        val clean = title.trim().ifEmpty { return }
        store.renameConversation(id, clean)
        val conversations = store.listConversations()
        state.update { it.copy(conversations = conversations) }
    }

    @Synchronized fun deleteConversation(id: String) {
        val selected = id == state.value.activeConversationId
        if (selected) stopGeneration()
        store.deleteConversation(id)
        drafts.remove(id)
        val remaining = store.listConversations()
        if (selected) show(remaining.firstOrNull()?.id)
        else state.update { it.copy(conversations = remaining) }
    }

    @Synchronized fun forkConversationFrom(messageId: String) {
        val current = state.value
        val index = current.messages.indexOfFirst { it.id == messageId }
        if (index < 0) return
        stopGeneration()
        val title = current.conversations.firstOrNull { it.id == current.activeConversationId }?.title ?: "Chat"
        val fork = create("$title (branch)")
        current.messages.take(index + 1).forEach {
            store.upsertMessage(it.copy(id = UUID.randomUUID().toString(), conversationId = fork.id))
        }
        show(fork.id)
    }

    @Synchronized fun sendMessage(input: String) {
        val current = state.value
        val text = input.trim()
        val attachments = current.pendingAttachments
        if (active != null || (text.isEmpty() && attachments.isEmpty())) return
        val title = text.ifEmpty { attachments.first().fileName }.take(42)
        val existing = current.conversations.firstOrNull { it.id == current.activeConversationId }
        val conversation = existing ?: create(title)
        val prompt = text.ifEmpty { attachments.joinToString(", ") { it.fileName } }
        store.upsertMessage(
            ChatMessage(
                conversationId = conversation.id,
                role = MessageRole.USER,
                content = prompt,
                attachment = attachments.firstOrNull(),
                additionalAttachments = attachments.drop(1)
            )
        )
        // Sending a new turn must also advance an existing chat in the sidebar.
        if (existing != null) {
            val name = existing.title.takeUnless { it.isBlank() || it == "New chat" } ?: title
            store.renameConversation(existing.id, name)
        }
        begin(store.listMessages(conversation.id), attachments, replacing = null)
    }

    @Synchronized fun regenerateLastAssistant() {
        if (active != null) return
        val messages = state.value.messages
        val answer = messages.lastOrNull()?.takeIf { it.role == MessageRole.ASSISTANT } ?: return
        val user = messages.getOrNull(messages.lastIndex - 1)?.takeIf { it.role == MessageRole.USER } ?: return
        // Replace only this answer, preserving the original input, even when
        // timestamps coincide. A failed model load leaves the old answer intact.
        begin(messages.dropLast(1), user.attachments, replacing = answer)
    }

    private fun begin(history: List<ChatMessage>, attachments: List<ChatAttachment>, replacing: ChatMessage?) {
        val user = history.last()
        val turn = Turn(user.conversationId, replacing?.id ?: UUID.randomUUID().toString())
        active = turn
        val placeholder = ChatMessage(
            id = turn.messageId,
            conversationId = turn.conversationId,
            role = MessageRole.ASSISTANT,
            content = "",
            isStreaming = true
        )
        val conversations = store.listConversations()
        val previous = state.value
        state.update {
            it.copy(
                conversations = conversations,
                activeConversationId = turn.conversationId,
                messages = history,
                composerDraft = if (replacing == null) "" else it.composerDraft,
                pendingAttachments = if (replacing == null) emptyList() else it.pendingAttachments,
                ragEvidence = emptyList(),
                isGenerating = true,
                streamingMessage = placeholder
            )
        }
        turn.job = scope.launch {
            try {
                val error = prepareModel()
                ensureActive()
                if (error != null) {
                    ifCurrent(turn) {
                        if (replacing == null) store.upsertMessage(placeholder.copy(content = error, isStreaming = false))
                        else state.update { it.copy(engineStatus = error) }
                    }
                    return@launch
                }
                DesktopTurnRunner.runTurn(
                    convId = turn.conversationId,
                    promptText = user.content,
                    history = history,
                    attachments = attachments,
                    baseSystemPrompt = previous.prefs.systemPrompt,
                    settings = previous.prefs.settings,
                    engine = engine,
                    folderRag = folderRag,
                    store = store,
                    onEvidence = { evidence -> ifCurrent(turn) { state.update { it.copy(ragEvidence = evidence) } } },
                    onStreaming = { msg ->
                        if (msg != null) ifCurrent(turn) { state.update { it.copy(streamingMessage = msg) } }
                    },
                    onFinished = { finish(turn, it) },
                    mcpTools = mcp.activeTools(),
                    toolTemplate = state.value.activeModel?.toolCallTemplate ?: ToolCallTemplate.HERMES,
                    onInvokeTool = { call -> ensureActive(); mcp.callTool(call) },
                    messageId = turn.messageId,
                    // Never commit an interrupted replacement over an existing answer.
                    onPartial = { if (replacing == null) turn.partial = it },
                    replacingAnswer = replacing != null,
                    onReplacementError = { error -> state.update { it.copy(engineStatus = error) } },
                    commitIfCurrent = { commit -> ifCurrent(turn, commit) }
                )
            } finally {
                // Loading or RAG retrieval can be cancelled before streaming starts.
                ifCurrent(turn) { finish(turn, store.listMessages(turn.conversationId)) }
            }
        }
    }

    @Synchronized private fun ifCurrent(turn: Turn, action: () -> Unit) {
        if (active === turn) action()
    }

    private fun finish(turn: Turn, history: List<ChatMessage>) {
        if (active !== turn) return
        active = null
        state.update { it.copy(messages = history, streamingMessage = null, isGenerating = false) }
    }

    @Synchronized fun stopGeneration() {
        val turn = active ?: return
        turn.job?.cancel()
        mcp.cancelApproval()
        engine.stopGeneration()
        // A cancelled worker can be blocked in native I/O. Save its most recent
        // snapshot now so navigation, deletion and shutdown can proceed safely.
        val partial = turn.partial
        if (partial != null && (partial.content.isNotBlank() || !partial.reasoning.isNullOrBlank())) {
            store.upsertMessage(partial.copy(isStreaming = false, isReasoningStreaming = false))
        }
        finish(turn, store.listMessages(turn.conversationId))
    }
}
