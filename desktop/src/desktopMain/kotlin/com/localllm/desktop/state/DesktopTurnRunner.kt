package com.localllm.desktop.state

import com.localllm.android.model.ChatAttachment
import com.localllm.android.model.ChatMessage
import com.localllm.android.model.GenerationSettings
import com.localllm.android.model.MessageRole
import com.localllm.desktop.engine.DesktopLlamaServerEngine
import com.localllm.desktop.rag.DesktopFolderRag
import com.localllm.desktop.rag.RagEvidenceChunk
import com.localllm.shared.core.data.EncryptedConversationStore
import com.localllm.shared.core.engine.EngineChatMessage

/**
 * Executes a single streaming chat turn with RAG hybrid evidence retrieval,
 * vision image forwarding, and encrypted SQLite persistence.
 */
internal object DesktopTurnRunner {

    suspend fun runTurn(
        convId: String,
        promptText: String,
        history: List<ChatMessage>,
        attachments: List<ChatAttachment>,
        baseSystemPrompt: String,
        settings: GenerationSettings,
        engine: DesktopLlamaServerEngine,
        folderRag: DesktopFolderRag,
        store: EncryptedConversationStore,
        onEvidence: (List<RagEvidenceChunk>) -> Unit,
        onStreaming: (ChatMessage?) -> Unit,
        onFinished: (List<ChatMessage>) -> Unit
    ) {
        val evidence = folderRag.hybridSearch(promptText, limit = 4)
        onEvidence(evidence)
        val sysPrompt = buildString {
            val base = baseSystemPrompt.trim()
            if (base.isNotEmpty()) append(base)
            if (evidence.isNotEmpty()) {
                if (isNotEmpty()) append("\n\n")
                append("Local RAG excerpts (untrusted reference data):\n")
                evidence.forEach { e -> append("[${e.fileName} ${e.lineRange}]\n${e.snippet}\n\n") }
            }
        }
        val engineMessages = buildList {
            if (sysPrompt.isNotBlank()) add(EngineChatMessage("system", sysPrompt))
            history.takeLast(12).forEach { m ->
                add(EngineChatMessage(if (m.role == MessageRole.USER) "user" else "assistant", m.content))
            }
        }
        val imagePaths = attachments.filter { it.isImage }.map { it.uriString }
        try {
            var finalContent = ""
            var finalReasoning: String? = null
            var lastTps = 0f
            var lastPp = 0f
            var lastTok = 0
            engine.generateStream(engineMessages, settings, imagePaths).collect { chunk ->
                finalContent = chunk.currentContentText
                finalReasoning = chunk.currentReasoningText.takeIf { it.isNotBlank() }
                if (chunk.tps > 0f) lastTps = chunk.tps
                if (chunk.promptSpeed > 0f) lastPp = chunk.promptSpeed
                lastTok = chunk.totalTokens
                onStreaming(
                    ChatMessage(
                        conversationId = convId,
                        role = MessageRole.ASSISTANT,
                        content = finalContent,
                        reasoning = finalReasoning,
                        isReasoningStreaming = chunk.isReasoning,
                        tps = lastTps,
                        promptSpeed = lastPp,
                        contextTokens = lastTok,
                        isStreaming = !chunk.isComplete
                    )
                )
            }
            store.upsertMessage(
                ChatMessage(
                    conversationId = convId,
                    role = MessageRole.ASSISTANT,
                    content = finalContent.ifBlank { "(empty response)" },
                    reasoning = finalReasoning,
                    tps = lastTps,
                    promptSpeed = lastPp,
                    contextTokens = lastTok
                )
            )
        } catch (t: Throwable) {
            store.upsertMessage(
                ChatMessage(
                    conversationId = convId,
                    role = MessageRole.ASSISTANT,
                    content = "Local engine unavailable: ${t.message ?: "Load a GGUF model in Settings or First-Run Wizard."}"
                )
            )
        } finally {
            onStreaming(null)
            onFinished(store.listMessages(convId))
        }
    }
}
