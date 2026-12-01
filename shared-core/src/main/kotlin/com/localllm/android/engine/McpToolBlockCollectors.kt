package com.localllm.android.engine

import com.localllm.android.engine.ToolTextSpans.indexOfOutsideFences
import com.localllm.android.engine.ToolTextSpans.matchDelimited
import com.localllm.android.engine.ToolTextSpans.stripRanges
import org.json.JSONArray
import org.json.JSONObject

internal object McpToolBlockCollectors {

    const val QWEN_FN_OPEN = "<function="

    fun collectQwenXml(text: String, available: List<McpTool>): CollectedToolCalls {
        val hermes = collectHermes(text, available)
        if (hermes.calls.isNotEmpty() || hermes.errors.isNotEmpty() || hermes.incomplete) return hermes
        val ranges = mutableListOf<IntRange>()
        val errors = mutableListOf<String>()
        val calls = mutableListOf<McpToolCall>()
        var cursor = 0
        var incomplete = false
        while (cursor < text.length) {
            val open = indexOfOutsideFences(text, QWEN_FN_OPEN, cursor)
            if (open < 0) break
            val close = indexOfOutsideFences(text, McpToolProtocol.MINICPM5_CLOSE, open + QWEN_FN_OPEN.length)
            if (close < 0) {
                incomplete = true
                ranges += open until text.length
                break
            }
            val end = close + McpToolProtocol.MINICPM5_CLOSE.length - 1
            ranges += open..end
            when (val result = McpToolValidation.decodeXmlCall(text.substring(open, end + 1), available)) {
                is DecodedToolCall.Valid -> calls += result.call
                is DecodedToolCall.Invalid -> errors += result.reason
            }
            cursor = end + 1
        }
        return CollectedToolCalls(calls, errors, incomplete, stripRanges(text, ranges))
    }

    fun collectGemma4(text: String, available: List<McpTool>): CollectedToolCalls {
        val ranges = mutableListOf<IntRange>()
        val errors = mutableListOf<String>()
        val calls = mutableListOf<McpToolCall>()
        var cursor = 0
        var incomplete = false
        while (cursor < text.length) {
            val open = indexOfOutsideFences(text, Gemma4ToolCodec.GEMMA4_OPEN, cursor)
            if (open < 0) break
            val close = indexOfOutsideFences(text, Gemma4ToolCodec.GEMMA4_CLOSE, open + Gemma4ToolCodec.GEMMA4_OPEN.length)
            if (close < 0) {
                incomplete = true
                ranges += open until text.length
                break
            }
            val end = close + Gemma4ToolCodec.GEMMA4_CLOSE.length - 1
            ranges += open..end
            val body = text.substring(open + Gemma4ToolCodec.GEMMA4_OPEN.length, close)
            Gemma4ToolCodec.decodeGemma4Body(body).fold(
                onSuccess = { (name, argsObj) ->
                    when (val result = McpToolValidation.validate(JSONObject().put("name", name).put("arguments", argsObj), available)) {
                        is DecodedToolCall.Valid -> calls += result.call
                        is DecodedToolCall.Invalid -> errors += result.reason
                    }
                },
                onFailure = { err -> errors += (err.message ?: "Malformed Gemma 4 tool call.") }
            )
            cursor = end + 1
        }
        return CollectedToolCalls(calls, errors, incomplete, stripRanges(text, ranges))
    }

    fun collectLfmPythonic(text: String, available: List<McpTool>): CollectedToolCalls {
        val ranges = mutableListOf<IntRange>()
        val errors = mutableListOf<String>()
        val calls = mutableListOf<McpToolCall>()
        var cursor = 0
        var incomplete = false
        while (cursor < text.length) {
            val open = indexOfOutsideFences(text, Gemma4ToolCodec.LFM_PY_OPEN, cursor)
            if (open < 0) break
            val close = indexOfOutsideFences(text, Gemma4ToolCodec.LFM_PY_CLOSE, open + Gemma4ToolCodec.LFM_PY_OPEN.length)
            if (close < 0) {
                incomplete = true
                ranges += open until text.length
                break
            }
            val end = close + Gemma4ToolCodec.LFM_PY_CLOSE.length - 1
            ranges += open..end
            val body = text.substring(open + Gemma4ToolCodec.LFM_PY_OPEN.length, close)
            Gemma4ToolCodec.decodePythonicCalls(body).fold(
                onSuccess = { decodedList ->
                    for ((name, argsObj) in decodedList) {
                        when (val result = McpToolValidation.validate(JSONObject().put("name", name).put("arguments", argsObj), available)) {
                            is DecodedToolCall.Valid -> calls += result.call
                            is DecodedToolCall.Invalid -> errors += result.reason
                        }
                    }
                },
                onFailure = { err -> errors += (err.message ?: "Malformed Pythonic tool call.") }
            )
            cursor = end + 1
        }
        return CollectedToolCalls(calls, errors, incomplete, stripRanges(text, ranges))
    }

    fun collectHermes(text: String, available: List<McpTool>): CollectedToolCalls {
        val ranges = mutableListOf<IntRange>()
        val errors = mutableListOf<String>()
        val calls = mutableListOf<McpToolCall>()
        var cursor = 0
        var incomplete = false
        while (cursor < text.length) {
            val open = indexOfOutsideFences(text, McpToolProtocol.OPEN, cursor)
            if (open < 0) break
            val close = indexOfOutsideFences(text, McpToolProtocol.CLOSE, open + McpToolProtocol.OPEN.length)
            if (close < 0) {
                if (indexOfOutsideFences(text, McpToolProtocol.GLM4_CLOSE, open + McpToolProtocol.OPEN.length) >= 0) {
                    cursor = open + McpToolProtocol.OPEN.length
                    continue
                }
                incomplete = true
                ranges += open until text.length
                break
            }
            ranges += open..(close + McpToolProtocol.CLOSE.length - 1)
            cursor = close + McpToolProtocol.CLOSE.length
        }
        for (range in ranges) {
            val block = text.substring(range.first, range.last + 1)
            val bodyStart = block.indexOf(McpToolProtocol.OPEN) + McpToolProtocol.OPEN.length
            val bodyEnd = block.lastIndexOf(McpToolProtocol.CLOSE)
            if (bodyStart <= 0 || bodyEnd < bodyStart) continue
            when (val result = McpToolValidation.decodeCall(block.substring(bodyStart, bodyEnd).trim(), available)) {
                is DecodedToolCall.Valid -> calls += result.call
                is DecodedToolCall.Invalid -> errors += result.reason
            }
        }
        return CollectedToolCalls(calls, errors, incomplete, McpToolProtocol.visibleTextAll(text))
    }

    fun collectMiniCpm5(text: String, available: List<McpTool>): CollectedToolCalls {
        val ranges = mutableListOf<IntRange>()
        val errors = mutableListOf<String>()
        val calls = mutableListOf<McpToolCall>()
        var cursor = 0
        var incomplete = false
        while (cursor < text.length) {
            val open = indexOfOutsideFences(text, McpToolProtocol.MINICPM5_OPEN, cursor)
            if (open < 0) break
            val close = indexOfOutsideFences(text, McpToolProtocol.MINICPM5_CLOSE, open + McpToolProtocol.MINICPM5_OPEN.length)
            if (close < 0) {
                incomplete = true
                ranges += open until text.length
                break
            }
            val end = close + McpToolProtocol.MINICPM5_CLOSE.length - 1
            ranges += open..end
            when (val result = McpToolValidation.decodeMiniCpm5(text.substring(open, end + 1), available)) {
                is DecodedToolCall.Valid -> calls += result.call
                is DecodedToolCall.Invalid -> errors += result.reason
            }
            cursor = end + 1
        }
        return CollectedToolCalls(calls, errors, incomplete, stripRanges(text, ranges))
    }

    fun collectTaggedJson(text: String, available: List<McpTool>): CollectedToolCalls {
        val ranges = mutableListOf<IntRange>()
        val errors = mutableListOf<String>()
        val calls = mutableListOf<McpToolCall>()
        var cursor = 0
        var incomplete = false
        while (cursor < text.length) {
            val tag = indexOfOutsideFences(text, McpToolProtocol.LLAMA_TAG, cursor)
            if (tag < 0) break
            var start = tag + McpToolProtocol.LLAMA_TAG.length
            while (start < text.length && text[start].isWhitespace()) start++
            if (text.getOrNull(start) != '{') {
                errors += "Expected one JSON object right after <|python_tag|>."
                ranges += tag until minOf(start + 1, text.length)
                cursor = tag + McpToolProtocol.LLAMA_TAG.length
                continue
            }
            val end = matchDelimited(text, start, '{', '}')
            if (end < 0) {
                incomplete = true
                ranges += tag until text.length
                break
            }
            ranges += tag..end
            when (val result = McpToolValidation.decodeCall(text.substring(start, end + 1), available)) {
                is DecodedToolCall.Valid -> calls += result.call
                is DecodedToolCall.Invalid -> errors += result.reason
            }
            cursor = end + 1
        }
        return CollectedToolCalls(calls, errors, incomplete, stripRanges(text, ranges))
    }

    fun collectMistral(text: String, available: List<McpTool>): CollectedToolCalls {
        val ranges = mutableListOf<IntRange>()
        val errors = mutableListOf<String>()
        val calls = mutableListOf<McpToolCall>()
        var cursor = 0
        var incomplete = false
        while (cursor < text.length) {
            val marker = indexOfOutsideFences(text, McpToolProtocol.MISTRAL_OPEN, cursor)
            if (marker < 0) break
            var start = marker + McpToolProtocol.MISTRAL_OPEN.length
            while (start < text.length && text[start].isWhitespace()) start++
            if (start >= text.length) {
                incomplete = true
                ranges += marker until text.length
                break
            }
            when (text[start]) {
                '[' -> {
                    val end = matchDelimited(text, start, '[', ']')
                    if (end < 0) {
                        incomplete = true
                        ranges += marker until text.length
                        break
                    }
                    ranges += marker..end
                    val array = runCatching { JSONArray(text.substring(start, end + 1)) }.getOrNull()
                    if (array == null) {
                        errors += "[TOOL_CALLS] must be followed by a JSON array of calls."
                    } else {
                        for (i in 0 until array.length()) {
                            val obj = array.opt(i) as? JSONObject ?: continue
                            when (val result = McpToolValidation.validate(obj, available)) {
                                is DecodedToolCall.Valid -> calls += result.call
                                is DecodedToolCall.Invalid -> errors += result.reason
                            }
                        }
                    }
                    cursor = end + 1
                }
                '{' -> {
                    val end = matchDelimited(text, start, '{', '}')
                    if (end < 0) {
                        incomplete = true
                        ranges += marker until text.length
                        break
                    }
                    ranges += marker..end
                    val obj = McpToolValidation.parseObject(text.substring(start, end + 1))
                    if (obj == null) {
                        errors += "[TOOL_CALLS] must be followed by a JSON call object."
                    } else {
                        when (val result = McpToolValidation.validate(obj, available)) {
                            is DecodedToolCall.Valid -> calls += result.call
                            is DecodedToolCall.Invalid -> errors += result.reason
                        }
                    }
                    cursor = end + 1
                }
                else -> {
                    val nameEnd = text.indexOf('(', start)
                    val name = if (nameEnd > start) text.substring(start, nameEnd).trim() else ""
                    if (!McpToolValidation.NAME_OK.matches(name)) {
                        errors += "Unrecognized [TOOL_CALLS] payload."
                        cursor = marker + McpToolProtocol.MISTRAL_OPEN.length
                        continue
                    }
                    var objectStart = nameEnd + 1
                    while (objectStart < text.length && text[objectStart].isWhitespace()) objectStart++
                    if (text.getOrNull(objectStart) != '{') {
                        errors += "Unrecognized [TOOL_CALLS] payload."
                        cursor = marker + McpToolProtocol.MISTRAL_OPEN.length
                        continue
                    }
                    val objectEnd = matchDelimited(text, objectStart, '{', '}')
                    if (objectEnd < 0) {
                        incomplete = true
                        ranges += marker until text.length
                        break
                    }
                    var closeParen = objectEnd + 1
                    while (closeParen < text.length && text[closeParen].isWhitespace()) closeParen++
                    if (text.getOrNull(closeParen) != ')') {
                        errors += "The [TOOL_CALLS] call was not closed with a parenthesis."
                        cursor = objectEnd + 1
                        continue
                    }
                    ranges += marker..closeParen
                    val args = McpToolValidation.parseObject(text.substring(objectStart, objectEnd + 1))
                    if (args == null) {
                        errors += "The [TOOL_CALLS] arguments were not valid JSON."
                    } else {
                        val obj = JSONObject().put("name", name).put("arguments", args)
                        when (val result = McpToolValidation.validate(obj, available)) {
                            is DecodedToolCall.Valid -> calls += result.call
                            is DecodedToolCall.Invalid -> errors += result.reason
                        }
                    }
                    cursor = closeParen + 1
                }
            }
        }
        return CollectedToolCalls(calls, errors, incomplete, stripRanges(text, ranges))
    }

    fun collectPlainJson(text: String, available: List<McpTool>): CollectedToolCalls {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return CollectedToolCalls(emptyList(), emptyList(), false, text)
        if (trimmed.startsWith("[")) {
            val array = runCatching { JSONArray(trimmed) }.getOrNull()
                ?: return CollectedToolCalls(emptyList(), listOf("Tool calls must be a JSON array or object."), false, text)
            val calls = mutableListOf<McpToolCall>()
            val errors = mutableListOf<String>()
            for (i in 0 until array.length()) {
                val obj = array.opt(i) as? JSONObject ?: continue
                when (val result = McpToolValidation.validate(obj, available)) {
                    is DecodedToolCall.Valid -> calls += result.call
                    is DecodedToolCall.Invalid -> errors += result.reason
                }
            }
            return CollectedToolCalls(calls, errors, false, "")
        }
        var search = 0
        while (true) {
            val start = indexOfOutsideFences(text, "{", search)
            if (start < 0) break
            val end = matchDelimited(text, start, '{', '}')
            if (end < 0) {
                return CollectedToolCalls(emptyList(), emptyList(), true, text.substring(0, start).trim())
            }
            val obj = McpToolValidation.parseObject(text.substring(start, end + 1))
            if (obj != null && obj.optString("name").isNotBlank()) {
                val prose = (text.substring(0, start) + text.substring(end + 1))
                    .replace(Regex("\\n{3,}"), "\n\n")
                    .trim()
                return when (val result = McpToolValidation.validate(obj, available)) {
                    is DecodedToolCall.Valid -> CollectedToolCalls(listOf(result.call), emptyList(), false, prose)
                    is DecodedToolCall.Invalid -> CollectedToolCalls(emptyList(), listOf(result.reason), false, prose)
                }
            }
            search = start + 1
        }
        return CollectedToolCalls(emptyList(), emptyList(), false, text)
    }
}
