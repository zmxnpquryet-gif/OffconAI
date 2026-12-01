package com.localllm.android.engine

import com.localllm.android.engine.ToolTextSpans.indexOfOutsideFences
import com.localllm.android.model.ToolCallTemplate

/**
 * Text protocols for tool use with local models.
 * Thin coordinator delegating formatting, validation, and dialect parsing to cohesive modules
 * ([McpToolPromptFormatter], [McpToolValidation], [McpToolBlockCollectors], [McpToolExtendedCollectors]).
 */
object McpToolProtocol {

    const val OPEN = "<tool_call>"
    const val CLOSE = "</tool_call>"
    const val LLAMA_TAG = "<|python_tag|>"
    const val MISTRAL_OPEN = "[TOOL_CALLS]"
    const val MINICPM5_OPEN = "<function name=\""
    const val MINICPM5_CLOSE = "</function>"
    const val GLM4_CLOSE = "<tool_" + "call_reply>"
    const val DEEPSEEK_CALLS_BEGIN = "<｜tool▁calls▁begin｜>"
    const val DEEPSEEK_CALL_BEGIN = "<｜tool▁call▁begin｜>"
    const val DEEPSEEK_CALL_END = "<｜tool▁call▁end｜>"
    const val DEEPSEEK_CALLS_END = "<｜tool▁calls▁end｜>"
    const val DEEPSEEK_NAME = "<｜name｜>"
    const val DEEPSEEK_SEP = "<｜tool▁sep｜>"
    const val COHERE_FIELD = "\"tool_calls\""

    const val MAX_TOOL_ROUNDS = 3
    const val MAX_CALLS_PER_TURN = 4
    const val MAX_RESULT_CHARS = 4000
    const val MAX_HISTORY_ENTRIES = 8

    private val DIALECTS = listOf(
        ToolCallTemplate.HERMES,
        ToolCallTemplate.PHI4,
        ToolCallTemplate.QWEN_XML,
        ToolCallTemplate.GEMMA4,
        ToolCallTemplate.MINICPM5,
        ToolCallTemplate.LLAMA3_JSON,
        ToolCallTemplate.MISTRAL,
        ToolCallTemplate.GLM4,
        ToolCallTemplate.DEEPSEEK,
        ToolCallTemplate.COHERE,
        ToolCallTemplate.XLAM,
        ToolCallTemplate.PLAIN_JSON
    )

    val STREAM_HOLDBACK_MARKERS: List<String> = listOf(
        OPEN,
        CLOSE,
        McpToolBlockCollectors.QWEN_FN_OPEN,
        Gemma4ToolCodec.GEMMA4_OPEN,
        Gemma4ToolCodec.GEMMA4_CLOSE,
        Gemma4ToolCodec.LFM_PY_OPEN,
        Gemma4ToolCodec.LFM_PY_CLOSE,
        MINICPM5_OPEN,
        MINICPM5_CLOSE,
        LLAMA_TAG,
        MISTRAL_OPEN,
        GLM4_CLOSE,
        DEEPSEEK_CALLS_BEGIN,
        DEEPSEEK_CALL_BEGIN,
        DEEPSEEK_CALL_END,
        DEEPSEEK_CALLS_END,
        DEEPSEEK_NAME,
        DEEPSEEK_SEP,
        COHERE_FIELD
    )

    private val longestMarkerLength: Int = STREAM_HOLDBACK_MARKERS.maxOf { it.length }

    fun buildToolsPrompt(
        server: String,
        tools: List<McpTool>,
        template: ToolCallTemplate = ToolCallTemplate.HERMES
    ): String? = McpToolPromptFormatter.buildToolsPrompt(server, tools, normalized(template))

    fun parse(
        text: String,
        available: List<McpTool>?,
        template: ToolCallTemplate = ToolCallTemplate.HERMES
    ): ToolCallParse {
        val batch = parseBatch(text, available.orEmpty(), maxCalls = 1, template = template)
        if (batch.calls.isNotEmpty()) return ToolCallParse.Call(batch.calls.first(), batch.prose)
        if (batch.incomplete) {
            return ToolCallParse.Invalid(
                "The tool call block was not closed. Emit the whole block again.",
                batch.prose
            )
        }
        if (batch.errors.isNotEmpty()) return ToolCallParse.Invalid(batch.errors.first(), batch.prose)
        return ToolCallParse.None
    }

    fun parseBatch(
        text: String,
        available: List<McpTool>,
        maxCalls: Int = MAX_CALLS_PER_TURN,
        template: ToolCallTemplate = ToolCallTemplate.HERMES
    ): ToolCallBatch {
        val dialect = normalized(template)
        if (dialect == ToolCallTemplate.NONE) return ToolCallBatch(emptyList(), text)

        for (candidate in candidates(dialect, text)) {
            val collected = collect(text, candidate, available)
            if (collected.incomplete) {
                if (candidate == dialect) {
                    return ToolCallBatch(emptyList(), collected.prose, collected.errors, true)
                }
                continue
            }
            if (collected.calls.isNotEmpty() || collected.errors.isNotEmpty()) {
                return finishBatch(collected, maxCalls)
            }
        }

        if (dialect == ToolCallTemplate.HERMES || dialect == ToolCallTemplate.QWEN_XML || dialect == ToolCallTemplate.AUTO) {
            when (val standalone = McpToolValidation.tryStandaloneJson(text, available)) {
                is DecodedToolCall.Valid -> return ToolCallBatch(listOf(standalone.call), "")
                is DecodedToolCall.Invalid -> if (McpToolValidation.hasStandaloneToolShape(text)) {
                    return ToolCallBatch(emptyList(), text, listOf(standalone.reason), false)
                }
                null -> {}
            }
        }
        if (text.contains(Gemma4ToolCodec.LFM_PY_OPEN)) {
            val py = McpToolBlockCollectors.collectLfmPythonic(text, available)
            if (py.calls.isNotEmpty() || py.errors.isNotEmpty() || py.incomplete) {
                if (py.incomplete) return ToolCallBatch(emptyList(), py.prose, py.errors, true)
                return finishBatch(py, maxCalls)
            }
        }
        return ToolCallBatch(emptyList(), text)
    }

    private fun finishBatch(collected: CollectedToolCalls, maxCalls: Int): ToolCallBatch {
        val calls = if (collected.calls.size > maxCalls) collected.calls.take(maxCalls) else collected.calls
        val errors = collected.errors.toMutableList()
        if (collected.calls.size > maxCalls) {
            errors += "Too many tool calls: at most $maxCalls are allowed per turn."
        }
        return ToolCallBatch(calls, collected.prose, errors, false)
    }

    private fun collect(
        text: String,
        template: ToolCallTemplate,
        available: List<McpTool>
    ): CollectedToolCalls = when (template) {
        ToolCallTemplate.HERMES -> McpToolBlockCollectors.collectHermes(text, available)
        ToolCallTemplate.QWEN_XML -> McpToolBlockCollectors.collectQwenXml(text, available)
        ToolCallTemplate.GEMMA4 -> McpToolBlockCollectors.collectGemma4(text, available)
        ToolCallTemplate.MINICPM5 -> McpToolBlockCollectors.collectMiniCpm5(text, available)
        ToolCallTemplate.LLAMA3_JSON -> McpToolBlockCollectors.collectTaggedJson(text, available)
        ToolCallTemplate.MISTRAL -> McpToolBlockCollectors.collectMistral(text, available)
        ToolCallTemplate.GLM4 -> McpToolExtendedCollectors.collectGlm4(text, available)
        ToolCallTemplate.DEEPSEEK -> McpToolExtendedCollectors.collectDeepSeek(text, available)
        ToolCallTemplate.PHI4 -> McpToolExtendedCollectors.collectPhi4(text, available)
        ToolCallTemplate.COHERE -> McpToolExtendedCollectors.collectCohere(text, available)
        ToolCallTemplate.XLAM -> McpToolExtendedCollectors.collectXlam(text, available)
        ToolCallTemplate.REACT -> McpToolExtendedCollectors.collectReact(text, available)
        ToolCallTemplate.PLAIN_JSON -> McpToolBlockCollectors.collectPlainJson(text, available)
        else -> CollectedToolCalls(emptyList(), emptyList(), false, text)
    }

    fun visibleText(text: String): String {
        val open = indexOfOutsideFences(text, OPEN, 0)
        if (open < 0) return text
        val close = indexOfOutsideFences(text, CLOSE, open + OPEN.length)
        if (close < 0) return text.substring(0, open).trim()
        return (text.substring(0, open).trim() + " " + text.substring(close + CLOSE.length).trim()).trim()
    }

    fun visibleText(text: String, template: ToolCallTemplate): String {
        val dialect = normalized(template)
        if (dialect == ToolCallTemplate.NONE) return text
        for (candidate in candidates(dialect, text)) {
            val collected = collect(text, candidate, emptyList())
            if (collected.calls.isNotEmpty() || collected.errors.isNotEmpty() || collected.incomplete) {
                return collected.prose
            }
        }
        if (text.contains(Gemma4ToolCodec.LFM_PY_OPEN)) {
            val py = McpToolBlockCollectors.collectLfmPythonic(text, emptyList())
            if (py.calls.isNotEmpty() || py.errors.isNotEmpty() || py.incomplete) return py.prose
        }
        return text
    }

    fun visibleTextAll(text: String): String {
        var result = text
        while (true) {
            val open = indexOfOutsideFences(result, OPEN, 0)
            if (open < 0) break
            val close = indexOfOutsideFences(result, CLOSE, open + OPEN.length)
            if (close < 0) {
                result = result.substring(0, open)
                break
            }
            result = result.substring(0, open) + result.substring(close + CLOSE.length)
        }
        return result
            .replace(Regex("\\n{3,}"), "\n\n")
            .replace(Regex(" {2,}"), " ")
            .trim()
    }

    fun stableVisiblePrefix(text: String): String {
        var end = text.length
        var passes = longestMarkerLength + 1
        while (passes-- > 0) {
            while (end > 0 && text[end - 1].isWhitespace()) end--
            val cut = markerFragmentStart(text, end)
            if (cut == end) break
            end = cut
        }
        return if (end == text.length) text else text.substring(0, end)
    }

    private fun markerFragmentStart(text: String, end: Int): Int {
        val longestCheck = minOf(end, longestMarkerLength - 1)
        for (length in longestCheck downTo 1) {
            val start = end - length
            val completing = STREAM_HOLDBACK_MARKERS.any { marker ->
                marker.length > length && marker.regionMatches(0, text, start, length)
            }
            if (completing) return start
        }
        return end
    }

    fun encodeCall(call: McpToolCall, template: ToolCallTemplate = ToolCallTemplate.HERMES): String =
        McpToolPromptFormatter.encodeCall(call, normalized(template))

    fun formatCallEcho(name: String, argumentsJson: String, template: ToolCallTemplate = ToolCallTemplate.HERMES): String =
        encodeCall(McpToolCall(name, argumentsJson), template)

    suspend fun executeBatch(
        calls: List<McpToolCall>,
        approval: ToolApprovalPolicy,
        invoker: ToolInvoker
    ): List<ToolExecution> {
        val out = mutableListOf<ToolExecution>()
        for (call in calls.take(MAX_CALLS_PER_TURN)) {
            if (!approval.approve(call)) {
                out += ToolExecution(call, approved = false, declined = true)
                break
            }
            val result = runCatching { invoker.invoke(call) }.getOrElse { error ->
                McpToolCallResult(
                    isSuccess = false,
                    text = "",
                    message = error.localizedMessage ?: error.message ?: "Tool execution failed"
                )
            }
            out += ToolExecution(call, approved = true, result = result)
        }
        return out
    }

    fun completeUnexecuted(calls: List<McpToolCall>, executions: List<ToolExecution>): List<ToolExecution> {
        if (executions.size >= calls.size) return executions
        val out = executions.toMutableList()
        for (index in executions.size until calls.size) {
            out += ToolExecution(calls[index], approved = false, declined = true, skipped = true)
        }
        return out
    }

    fun resultText(execution: ToolExecution): String = McpToolPromptFormatter.resultText(execution)
    fun formatExecutions(executions: List<ToolExecution>): String = executions.joinToString("\n") { resultText(it) }

    fun appendTurnPair(
        history: List<Pair<String, String>>,
        userTurn: String,
        assistantTurn: String,
        maxEntries: Int = MAX_HISTORY_ENTRIES
    ): List<Pair<String, String>> = McpToolPromptFormatter.appendTurnPair(history, userTurn, assistantTurn, maxEntries)

    fun trimHistory(history: List<Pair<String, String>>, maxEntries: Int = MAX_HISTORY_ENTRIES): List<Pair<String, String>> =
        McpToolPromptFormatter.trimHistory(history, maxEntries)

    fun formatRoundBudgetExhausted(limit: Int = MAX_TOOL_ROUNDS): String =
        McpToolPromptFormatter.formatRoundBudgetExhausted(limit)

    fun formatResult(toolName: String, success: Boolean, output: String): String =
        McpToolPromptFormatter.formatResult(toolName, success, output)

    fun formatInvalid(reason: String): String = McpToolPromptFormatter.formatInvalid(reason)

    private fun normalized(template: ToolCallTemplate): ToolCallTemplate =
        if (template == ToolCallTemplate.AUTO) ToolCallTemplate.HERMES else template

    private fun candidates(dialect: ToolCallTemplate, text: String): List<ToolCallTemplate> {
        val out = mutableListOf(dialect)
        for (template in DIALECTS) {
            if (template == dialect) continue
            val marker = markerOf(template) ?: continue
            if (text.contains(marker)) out += template
        }
        return out
    }

    private fun markerOf(template: ToolCallTemplate): String? = when (template) {
        ToolCallTemplate.HERMES -> OPEN
        ToolCallTemplate.QWEN_XML -> McpToolBlockCollectors.QWEN_FN_OPEN
        ToolCallTemplate.GEMMA4 -> Gemma4ToolCodec.GEMMA4_OPEN
        ToolCallTemplate.MINICPM5 -> MINICPM5_OPEN
        ToolCallTemplate.LLAMA3_JSON -> LLAMA_TAG
        ToolCallTemplate.MISTRAL -> MISTRAL_OPEN
        ToolCallTemplate.GLM4 -> GLM4_CLOSE
        ToolCallTemplate.DEEPSEEK -> DEEPSEEK_CALLS_BEGIN
        ToolCallTemplate.COHERE -> COHERE_FIELD
        else -> null
    }
}
