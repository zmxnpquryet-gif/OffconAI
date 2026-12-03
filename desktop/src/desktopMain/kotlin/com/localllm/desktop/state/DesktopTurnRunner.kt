package com.localllm.desktop.state

import com.localllm.android.model.ChatAttachment
import com.localllm.android.model.ChatMessage
import com.localllm.android.model.GenerationSettings
import com.localllm.android.model.MessageRole
import com.localllm.desktop.rag.DesktopFolderRag
import com.localllm.desktop.rag.RagEvidenceChunk
import com.localllm.shared.core.data.EncryptedConversationStore
import com.localllm.shared.core.engine.EngineChatMessage
import com.localllm.shared.core.engine.SharedLlmEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Executes a single streaming chat turn with 45ms UI publish throttling,
 * RAG hybrid evidence retrieval, vision image forwarding, partial-stop preservation,
 * and encrypted SQLite persistence.
 */
internal object DesktopTurnRunner {

    private const val UI_PUBLISH_INTERVAL_MS = 45L

    suspend fun runTurn(
        convId: String,
        promptText: String,
        history: List<ChatMessage>,
        attachments: List<ChatAttachment>,
        baseSystemPrompt: String,
        settings: GenerationSettings,
        engine: SharedLlmEngine,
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
        var finalContent = ""
        var finalReasoning: String? = null
        var lastTps = 0f
        var lastPp = 0f
        var lastTok = 0
        var lastPublishMs = 0L
        var lastWasReasoning = false

        try {
            engine.generateStream(engineMessages, settings, imagePaths).collect { chunk ->
                finalContent = chunk.currentContentText
                finalReasoning = chunk.currentReasoningText.takeIf { it.isNotBlank() }
                if (chunk.tps > 0f) lastTps = chunk.tps
                if (chunk.promptSpeed > 0f) lastPp = chunk.promptSpeed
                if (chunk.totalTokens > 0) lastTok = chunk.totalTokens

                val now = System.currentTimeMillis()
                val phaseChanged = chunk.isReasoning != lastWasReasoning
                if (chunk.isComplete || lastPublishMs == 0L || phaseChanged || now - lastPublishMs >= UI_PUBLISH_INTERVAL_MS) {
                    lastPublishMs = now
                    lastWasReasoning = chunk.isReasoning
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
            }
            store.upsertMessage(
                ChatMessage(
                    conversationId = convId,
                    role = MessageRole.ASSISTANT,
                    content = finalContent.ifBlank { if (!finalReasoning.isNullOrBlank()) "" else "(empty response)" },
                    reasoning = finalReasoning,
                    tps = lastTps,
                    promptSpeed = lastPp,
                    contextTokens = lastTok
                )
            )
        } catch (ce: CancellationException) {
            withContext(NonCancellable) {
                if (finalContent.isNotBlank() || !finalReasoning.isNullOrBlank()) {
                    store.upsertMessage(
                        ChatMessage(
                            conversationId = convId,
                            role = MessageRole.ASSISTANT,
                            content = finalContent,
                            reasoning = finalReasoning,
                            tps = lastTps,
                            promptSpeed = lastPp,
                            contextTokens = lastTok
                        )
                    )
                }
                onStreaming(null)
                onFinished(store.listMessages(convId))
            }
            throw ce
        } catch (t: Throwable) {
            val errorNote = "Local engine unavailable: ${t.message ?: "Select or load a model in Model Manager (Ctrl+M)."}"
            val combinedContent = if (finalContent.isNotBlank()) "$finalContent\n\n> $errorNote" else if (!finalReasoning.isNullOrBlank()) errorNote else errorNote
            store.upsertMessage(
                ChatMessage(
                    conversationId = convId,
                    role = MessageRole.ASSISTANT,
                    content = combinedContent,
                    reasoning = finalReasoning,
                    tps = lastTps,
                    promptSpeed = lastPp,
                    contextTokens = lastTok
                )
            )
        } finally {
            withContext(NonCancellable) {
                onStreaming(null)
                onFinished(store.listMessages(convId))
            }
        }
    }
}
