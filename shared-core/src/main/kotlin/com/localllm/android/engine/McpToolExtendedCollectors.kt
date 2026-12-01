package com.localllm.android.engine

import com.localllm.android.engine.ToolTextSpans.fenceSpans
import com.localllm.android.engine.ToolTextSpans.indexOfOutsideFences
import com.localllm.android.engine.ToolTextSpans.matchDelimited
import com.localllm.android.engine.ToolTextSpans.stripCodeFence
import com.localllm.android.engine.ToolTextSpans.stripRanges
import org.json.JSONArray
import org.json.JSONObject

internal object McpToolExtendedCollectors {

    private val REACT_ACTION = Regex("(?m)^[ \\t]*Action:[ \\t]*([A-Za-z0-9_.\\-]+)[ \\t]*$")
    private val REACT_INPUT = Regex("(?m)^[ \\t]*Action Input:[ \\t]*(.*)$")

    fun collectGlm4(text: String, available: List<McpTool>): CollectedToolCalls {
        val ranges = mutableListOf<IntRange>()
        val errors = mutableListOf<String>()
        val calls = mutableListOf<McpToolCall>()
        var cursor = 0
        var incomplete = false
        while (cursor < text.length) {
            val open = indexOfOutsideFences(text, McpToolProtocol.OPEN, cursor)
            if (open < 0) break
            val replyClose = indexOfOutsideFences(text, McpToolProtocol.GLM4_CLOSE, open + McpToolProtocol.OPEN.length)
            val hermesClose = indexOfOutsideFences(text, McpToolProtocol.CLOSE, open + McpToolProtocol.OPEN.length)
            val close = when {
                replyClose < 0 -> hermesClose
                hermesClose < 0 -> replyClose
                else -> minOf(replyClose, hermesClose)
            }
            if (close < 0) {
                incomplete = true
                ranges += open until text.length
                break
            }
            val marker = if (close == replyClose) McpToolProtocol.GLM4_CLOSE else McpToolProtocol.CLOSE
            val end = close + marker.length - 1
            ranges += open..end
            when (val result = McpToolValidation.decodeCall(text.substring(open + McpToolProtocol.OPEN.length, close).trim(), available)) {
                is DecodedToolCall.Valid -> calls += result.call
                is DecodedToolCall.Invalid -> errors += result.reason
            }
            cursor = end + 1
        }
        return CollectedToolCalls(calls, errors, incomplete, stripRanges(text, ranges))
    }

    fun collectPhi4(text: String, available: List<McpTool>): CollectedToolCalls {
        val hermes = McpToolBlockCollectors.collectHermes(text, available)
        if (hermes.calls.isNotEmpty()) return hermes
        val phi = collectPhi4Blocks(text, available)
        if (phi.calls.isNotEmpty() || phi.errors.isNotEmpty() || phi.incomplete) return phi
        return hermes
    }

    private fun collectPhi4Blocks(text: String, available: List<McpTool>): CollectedToolCalls {
        val ranges = mutableListOf<IntRange>()
        val errors = mutableListOf<String>()
        val calls = mutableListOf<McpToolCall>()
        var cursor = 0
        var incomplete = false
        while (cursor < text.length) {
            val open = indexOfOutsideFences(text, McpToolProtocol.OPEN, cursor)
            if (open < 0) break
            val tagEnd = text.indexOf('>', open + McpToolProtocol.OPEN.length)
            if (tagEnd < 0) {
                incomplete = true
                ranges += open until text.length
                break
            }
            val name = text.substring(open + McpToolProtocol.OPEN.length, tagEnd).trim()
            if (!McpToolValidation.NAME_OK.matches(name)) {
                errors += "Unrecognized tool call block: expected the tool name before '>'."
                cursor = tagEnd + 1
                continue
            }
            var jsonStart = tagEnd + 1
            while (jsonStart < text.length && text[jsonStart].isWhitespace()) jsonStart++
            if (text.getOrNull(jsonStart) != '{') {
                errors += "The tool call arguments must be a JSON object."
                cursor = tagEnd + 1
                continue
            }
            val jsonEnd = matchDelimited(text, jsonStart, '{', '}')
            if (jsonEnd < 0) {
                incomplete = true
                ranges += open until text.length
                break
            }
            var end = jsonEnd
            var tail = jsonEnd + 1
            while (tail < text.length && text[tail].isWhitespace()) tail++
            if (text.getOrNull(tail) == '(') {
                val parenEnd = matchDelimited(text, tail, '(', ')')
                if (parenEnd >= 0) end = parenEnd
            }
            ranges += open..end
            val obj = McpToolValidation.parseObject(text.substring(jsonStart, jsonEnd + 1))
            if (obj == null) {
                errors += "The tool call arguments were not valid JSON."
            } else {
                when (val result = McpToolValidation.validate(JSONObject().put("name", name).put("arguments", obj), available)) {
                    is DecodedToolCall.Valid -> calls += result.call
                    is DecodedToolCall.Invalid -> errors += result.reason
                }
            }
            cursor = end + 1
        }
        return CollectedToolCalls(calls, errors, incomplete, stripRanges(text, ranges))
    }

    fun collectDeepSeek(text: String, available: List<McpTool>): CollectedToolCalls {
        val ranges = mutableListOf<IntRange>()
        val errors = mutableListOf<String>()
        val calls = mutableListOf<McpToolCall>()
        var cursor = 0
        var incomplete = false
        while (cursor < text.length) {
            val open = indexOfOutsideFences(text, McpToolProtocol.DEEPSEEK_CALL_BEGIN, cursor)
            if (open < 0) break
            val close = indexOfOutsideFences(text, McpToolProtocol.DEEPSEEK_CALL_END, open + McpToolProtocol.DEEPSEEK_CALL_BEGIN.length)
            if (close < 0) {
                incomplete = true
                ranges += open until text.length
                break
            }
            val end = close + McpToolProtocol.DEEPSEEK_CALL_END.length - 1
            ranges += open..end
            val body = text.substring(open + McpToolProtocol.DEEPSEEK_CALL_BEGIN.length, close)
            when (val result = McpToolValidation.decodeDeepSeekCall(body, available)) {
                is DecodedToolCall.Valid -> calls += result.call
                is DecodedToolCall.Invalid -> errors += result.reason
            }
            cursor = end + 1
        }
        var at = 0
        while (true) {
            val begin = indexOfOutsideFences(text, McpToolProtocol.DEEPSEEK_CALLS_BEGIN, at)
            if (begin < 0) break
            val finish = indexOfOutsideFences(text, McpToolProtocol.DEEPSEEK_CALLS_END, begin + McpToolProtocol.DEEPSEEK_CALLS_BEGIN.length)
            if (finish < 0) {
                ranges += begin until text.length
                break
            }
            ranges += begin..(finish + McpToolProtocol.DEEPSEEK_CALLS_END.length - 1)
            at = finish + McpToolProtocol.DEEPSEEK_CALLS_END.length
        }
        return CollectedToolCalls(calls, errors, incomplete, stripRanges(text, ranges))
    }

    fun collectCohere(text: String, available: List<McpTool>): CollectedToolCalls {
        val ranges = mutableListOf<IntRange>()
        val errors = mutableListOf<String>()
        val calls = mutableListOf<McpToolCall>()
        var search = 0
        var incomplete = false
        while (true) {
            val start = indexOfOutsideFences(text, "{", search)
            if (start < 0) break
            val end = matchDelimited(text, start, '{', '}')
            if (end < 0) {
                if (text.substring(start).contains(McpToolProtocol.COHERE_FIELD)) {
                    incomplete = true
                    ranges += start until text.length
                }
                break
            }
            val obj = McpToolValidation.parseObject(text.substring(start, end + 1))
            val array = obj?.opt("tool_calls") as? JSONArray
            if (array == null) {
                search = start + 1
                continue
            }
            ranges += start..end
            for (i in 0 until array.length()) {
                val callObj = array.opt(i) as? JSONObject ?: continue
                when (val result = McpToolValidation.validate(callObj, available)) {
                    is DecodedToolCall.Valid -> calls += result.call
                    is DecodedToolCall.Invalid -> errors += result.reason
                }
            }
            search = end + 1
        }
        return CollectedToolCalls(calls, errors, incomplete, stripRanges(text, ranges))
    }

    fun collectXlam(text: String, available: List<McpTool>): CollectedToolCalls {
        val trimmed = text.trim()
        if (!trimmed.startsWith("[")) return CollectedToolCalls(emptyList(), emptyList(), false, text)
        val start = indexOfOutsideFences(text, "[", 0)
        if (start < 0) return CollectedToolCalls(emptyList(), emptyList(), false, text)
        val end = matchDelimited(text, start, '[', ']')
        if (end < 0) {
            return CollectedToolCalls(emptyList(), emptyList(), true, text.substring(0, start).trim())
        }
        val array = runCatching { JSONArray(text.substring(start, end + 1)) }.getOrNull()
            ?: return CollectedToolCalls(emptyList(), listOf("xLAM tool calls must be a JSON array of call objects."), false, text)
        val calls = mutableListOf<McpToolCall>()
        val errors = mutableListOf<String>()
        for (i in 0 until array.length()) {
            val obj = array.opt(i) as? JSONObject ?: continue
            when (val result = McpToolValidation.validate(obj, available)) {
                is DecodedToolCall.Valid -> calls += result.call
                is DecodedToolCall.Invalid -> errors += result.reason
            }
        }
        return CollectedToolCalls(calls, errors, false, stripRanges(text, listOf(start..end)))
    }

    fun collectReact(text: String, available: List<McpTool>): CollectedToolCalls {
        val fences = fenceSpans(text)
        val ranges = mutableListOf<IntRange>()
        val errors = mutableListOf<String>()
        val calls = mutableListOf<McpToolCall>()
        var incomplete = false
        for (action in REACT_ACTION.findAll(text)) {
            if (fences.any { action.range.first in it }) continue
            val name = action.groupValues[1]
            val input = REACT_INPUT.findAll(text).firstOrNull { it.range.first > action.range.last }
            if (input == null || fences.any { input.range.first in it }) {
                ranges += action.range
                incomplete = true
                continue
            }
            val rawArgs = input.groupValues[1].trim()
            val obj = if (rawArgs.isEmpty()) null else McpToolValidation.parseObject(stripCodeFence(rawArgs))
            if (obj == null) {
                ranges += action.range.first..input.range.last
                if (rawArgs.startsWith("{") && !rawArgs.contains("}")) {
                    incomplete = true
                } else {
                    errors += "The ReAct Action Input for \"$name\" must be a JSON object."
                }
                continue
            }
            ranges += action.range.first..input.range.last
            when (val result = McpToolValidation.validate(JSONObject().put("name", name).put("arguments", obj), available)) {
                is DecodedToolCall.Valid -> calls += result.call
                is DecodedToolCall.Invalid -> errors += result.reason
            }
        }
        return CollectedToolCalls(calls, errors, incomplete, stripRanges(text, ranges))
    }
}
