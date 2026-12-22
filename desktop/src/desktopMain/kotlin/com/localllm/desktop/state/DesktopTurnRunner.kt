package com.localllm.desktop.state

import com.localllm.shared.core.SharedI18n
import com.localllm.shared.core.SharedTextKey
import com.localllm.android.engine.McpTool
import com.localllm.android.engine.McpToolCall
import com.localllm.android.engine.McpToolCallResult
import com.localllm.android.engine.McpToolProtocol
import com.localllm.android.model.ChatAttachment
import com.localllm.android.model.ChatMessage
import com.localllm.android.model.GenerationSettings
import com.localllm.android.model.MessageRole
import com.localllm.android.model.ToolCallTemplate
import com.localllm.desktop.rag.DesktopFolderRag
import com.localllm.desktop.rag.RagEvidenceChunk
import com.localllm.shared.core.data.EncryptedConversationStore
import com.localllm.shared.core.engine.EngineChatMessage
import com.localllm.shared.core.engine.SharedLlmEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.UUID

/**
 * Executes a streaming chat turn with 45ms UI publish throttling, RAG hybrid evidence
 * retrieval, unified local/remote MCP multi-round tool calls, partial-stop preservation,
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
        onFinished: (List<ChatMessage>) -> Unit,
        mcpTools: List<McpTool> = emptyList(),
        toolTemplate: ToolCallTemplate = ToolCallTemplate.HERMES,
        onInvokeTool: suspend (McpToolCall) -> McpToolCallResult? = { null },
        messageId: String = UUID.randomUUID().toString(),
        onPartial: (ChatMessage) -> Unit = {},
        replacingAnswer: Boolean = false,
        onReplacementError: (String) -> Unit = {},
        commitIfCurrent: (() -> Unit) -> Unit = { commit -> commit() }
    ) {
        val evidence = folderRag.hybridSearch(promptText, limit = 4)
        currentCoroutineContext().ensureActive()
        onEvidence(evidence)
        val toolsPrompt = if (mcpTools.isNotEmpty()) {
            McpToolProtocol.buildToolsPrompt("OffconAI-MCP", mcpTools, toolTemplate)
        } else null
        val sysPrompt = buildString {
            val base = baseSystemPrompt.trim()
            if (base.isNotEmpty()) append(base)
            if (!toolsPrompt.isNullOrBlank()) {
                if (isNotEmpty()) append("\n\n")
                append(toolsPrompt)
            }
            if (evidence.isNotEmpty()) {
                if (isNotEmpty()) append("\n\n")
                append("Local RAG excerpts (untrusted reference data):\n")
                evidence.forEach { e -> append("[${e.fileName} ${e.lineRange}]\n${e.snippet}\n\n") }
            }
        }
        val loopMessages = buildList {
            if (sysPrompt.isNotBlank()) add(EngineChatMessage("system", sysPrompt))
            val recent = history.takeLast(12)
            recent.forEachIndexed { idx, m ->
                val isLastUser = m.role == MessageRole.USER && idx == recent.lastIndex && attachments.isNotEmpty()
                val text = if (isLastUser) {
                    DesktopAttachmentReader.buildUserMessageWithAttachments(m.content, attachments)
                } else {
                    m.content
                }
                add(EngineChatMessage(if (m.role == MessageRole.USER) "user" else "assistant", text))
            }
            if (recent.lastOrNull()?.role != MessageRole.USER) {
                add(EngineChatMessage("user", DesktopAttachmentReader.buildUserMessageWithAttachments(promptText, attachments)))
            }
        }.toMutableList()
        val imagePaths = attachments.filter { it.isImage }.map { it.uriString }
        val maxRounds = if (mcpTools.isNotEmpty()) McpToolProtocol.MAX_TOOL_ROUNDS else 1

        var finalContent = ""
        var finalReasoning: String? = null
        var lastTps = 0f
        var lastPp = 0f
        var lastTok = 0
        var lastPublishMs = 0L
        var lastWasReasoning = false
        val toolLog = StringBuilder()

        fun mergedReasoning(): String? = buildString {
            if (toolLog.isNotEmpty()) append(toolLog.toString().trim())
            val r = finalReasoning?.trim().orEmpty()
            if (r.isNotEmpty()) {
                if (isNotEmpty()) append("\n\n")
                append(r)
            }
        }.takeIf { it.isNotBlank() }

        fun reply(content: String, reasoning: String? = mergedReasoning()) = ChatMessage(
            id = messageId,
            conversationId = convId,
            role = MessageRole.ASSISTANT,
            content = content,
            reasoning = reasoning,
            tps = lastTps,
            promptSpeed = lastPp,
            contextTokens = lastTok
        )

        var result: ChatMessage? = null
        var replacementError: String? = null
        try {
            for (round in 1..maxRounds) {
                currentCoroutineContext().ensureActive()
                var roundContent = ""
                var roundReasoning: String? = null
                val roundImages = if (round == 1) imagePaths else emptyList()
                engine.generateStream(loopMessages, settings, roundImages).collect { chunk ->
                    roundContent = chunk.currentContentText
                    roundReasoning = chunk.currentReasoningText.takeIf { it.isNotBlank() }
                    finalContent = roundContent
                    finalReasoning = roundReasoning
                    if (chunk.tps > 0f) lastTps = chunk.tps
                    if (chunk.promptSpeed > 0f) lastPp = chunk.promptSpeed
                    if (chunk.totalTokens > 0) lastTok = chunk.totalTokens

                    val snapshot = reply(roundContent).copy(isReasoningStreaming = chunk.isReasoning, isStreaming = true)
                    onPartial(snapshot)
                    val now = System.currentTimeMillis()
                    val phaseChanged = chunk.isReasoning != lastWasReasoning
                    if (chunk.isComplete || lastPublishMs == 0L || phaseChanged || now - lastPublishMs >= UI_PUBLISH_INTERVAL_MS) {
                        lastPublishMs = now
                        lastWasReasoning = chunk.isReasoning
                        onStreaming(snapshot)
                    }
                }

                if (mcpTools.isEmpty()) break
                val batch = McpToolProtocol.parseBatch(roundContent, mcpTools, template = toolTemplate)
                if (batch.calls.isEmpty() || batch.incomplete || batch.errors.isNotEmpty()) break

                if (round >= maxRounds) {
                    val visible = McpToolProtocol.visibleText(roundContent, toolTemplate)
                    finalContent = visible.ifBlank { McpToolProtocol.formatRoundBudgetExhausted(maxRounds) }
                    break
                }

                var declined = false
                val toolResultsText = buildString {
                    for (call in batch.calls) {
                        val res = runCatching { onInvokeTool(call) }.getOrElse { err ->
                            if (err is CancellationException) throw err
                            McpToolCallResult(false, "", err.message ?: "MCP tool call failed")
                        }
                        if (res == null) {
                            declined = true
                            break
                        }
                        val outText = if (res.isSuccess) res.text else res.message
                        toolLog.append("[MCP ${call.name}] -> ").append(outText.take(240)).append('\n')
                        append(McpToolProtocol.formatResult(call.name, res.isSuccess, outText)).append('\n')
                    }
                }.trim()

                if (declined) {
                    finalContent = McpToolProtocol.visibleText(roundContent, toolTemplate)
                        .ifBlank { SharedI18n.get(SharedTextKey.MCP_NOT_APPROVED) }
                    break
                }
                loopMessages += EngineChatMessage("assistant", roundContent)
                loopMessages += EngineChatMessage("user", toolResultsText)
                val snapshot = reply("").copy(isStreaming = true)
                onPartial(snapshot)
                onStreaming(snapshot)
            }

            val cleanedContent = if (mcpTools.isNotEmpty()) {
                McpToolProtocol.visibleText(finalContent, toolTemplate)
            } else {
                finalContent
            }
            val savedReasoning = mergedReasoning()
            currentCoroutineContext().ensureActive()
            if (replacingAnswer && cleanedContent.isBlank()) {
                replacementError = SharedI18n.get(SharedTextKey.EMPTY_REPLY)
            } else {
                result = reply(
                    cleanedContent.ifBlank { if (!savedReasoning.isNullOrBlank()) "" else SharedI18n.get(SharedTextKey.EMPTY_REPLY) },
                    savedReasoning
                )
            }
        } catch (ce: CancellationException) {
            val savedReasoning = mergedReasoning()
            if (!replacingAnswer && (finalContent.isNotBlank() || !savedReasoning.isNullOrBlank())) {
                result = reply(finalContent, savedReasoning)
            }
            throw ce
        } catch (t: Throwable) {
            val errorNote = SharedI18n.get(
                SharedTextKey.ENGINE_UNAVAILABLE, t.message ?: SharedI18n.get(SharedTextKey.SELECT_MODEL_HINT)
            )
            if (replacingAnswer) replacementError = errorNote
            else result = reply(if (finalContent.isNotBlank()) "$finalContent\n\n> $errorNote" else errorNote)
        } finally {
            // Synchronous persistence and callbacks share a single completion path.
            commitIfCurrent {
                replacementError?.let(onReplacementError)
                result?.let(store::upsertMessage)
                onStreaming(null)
                onFinished(store.listMessages(convId))
            }
        }
    }
}
