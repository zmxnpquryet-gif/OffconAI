package com.localllm.android.engine

import com.localllm.android.engine.ToolTextSpans.stripCodeFence
import org.json.JSONObject

internal sealed interface DecodedToolCall {
    data class Valid(val call: McpToolCall) : DecodedToolCall
    data class Invalid(val reason: String) : DecodedToolCall
}

internal data class CollectedToolCalls(
    val calls: List<McpToolCall>,
    val errors: List<String>,
    val incomplete: Boolean,
    val prose: String
)

internal object McpToolValidation {

    const val PARAM_OPEN = "<param name=\""
    const val PARAM_CLOSE = "</param>"
    const val CDATA_OPEN = "<![CDATA["
    const val CDATA_CLOSE = "]]>"

    val NAME_OK = Regex("[A-Za-z0-9_.\\-]+")
    val RESULT_TAG = Regex("</?\\s*tool_result\\b[^>]*>", RegexOption.IGNORE_CASE)

    fun sanitizeName(name: String): String = buildString(name.length) {
        for (c in name) append(if (c.isLetterOrDigit() || c == '_' || c == '-' || c == '.') c else '_')
    }

    fun validate(obj: JSONObject, available: List<McpTool>): DecodedToolCall {
        val function = obj.optJSONObject("function")
        val name = (function?.optString("name") ?: obj.optString("name")).trim()
        if (name.isEmpty()) return DecodedToolCall.Invalid("The tool call has no name or function.name.")
        if (available.none { it.name == name }) {
            val known = available.joinToString(", ") { it.name }
            return DecodedToolCall.Invalid("Unknown tool \"$name\". Available tools: $known.")
        }
        val rawArgs = function?.opt("arguments") ?: obj.opt("arguments") ?: obj.opt("parameters")
        val args = when (rawArgs) {
            null, JSONObject.NULL -> JSONObject()
            is JSONObject -> rawArgs
            is String -> try {
                JSONObject(rawArgs)
            } catch (_: Exception) {
                return DecodedToolCall.Invalid("Arguments for $name must be a JSON object.")
            }
            else -> return DecodedToolCall.Invalid("Arguments for $name must be a JSON object.")
        }
        return DecodedToolCall.Valid(McpToolCall(name, args.toString()))
    }

    fun decodeCall(raw: String, available: List<McpTool>): DecodedToolCall {
        if (raw.startsWith("<function=")) return decodeXmlCall(raw, available)
        val gt = raw.indexOf('>')
        if (gt > 0) {
            val name = raw.substring(0, gt).trim()
            if (NAME_OK.matches(name)) {
                val obj = parseObject(raw.substring(gt + 1).trim())
                if (obj != null) {
                    return validate(JSONObject().put("name", name).put("arguments", obj), available)
                }
            }
        }
        val obj = parseObject(raw)
            ?: return DecodedToolCall.Invalid("The tool call was not valid JSON. Use {\"name\": ..., \"arguments\": {...}}.")
        return validate(obj, available)
    }

    fun decodeXmlCall(raw: String, available: List<McpTool>): DecodedToolCall {
        val name = Regex("<function=([^>]+)>").find(raw)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        if (name.isEmpty()) return DecodedToolCall.Invalid("Tool XML has no function name.")
        if (available.none { it.name == name }) {
            return DecodedToolCall.Invalid("Unknown tool \"$name\". Available tools: ${available.joinToString(", ") { it.name }}.")
        }
        val args = JSONObject()
        Regex("<parameter=([^>]+)>(.*?)</parameter>", RegexOption.DOT_MATCHES_ALL).findAll(raw).forEach {
            args.put(it.groupValues[1].trim(), decodeXmlValue(it.groupValues[2].trim()))
        }
        return DecodedToolCall.Valid(McpToolCall(name, args.toString()))
    }

    private fun decodeXmlValue(value: String): Any {
        val hasLeadingZero = value.length > 1 &&
            (value.startsWith("0") && !value.startsWith("0.")) ||
            (value.startsWith("-0") && !value.startsWith("-0."))
        return when {
            value.equals("true", true) -> true
            value.equals("false", true) -> false
            !hasLeadingZero && value.toLongOrNull() != null -> value.toLong()
            !hasLeadingZero && value.toDoubleOrNull() != null -> value.toDouble()
            else -> value.replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
        }
    }

    fun decodeMiniCpm5(raw: String, available: List<McpTool>): DecodedToolCall {
        val nameOpen = raw.indexOf(McpToolProtocol.MINICPM5_OPEN)
        if (nameOpen < 0) return DecodedToolCall.Invalid("The tool call has no <function> block.")
        val start = nameOpen + McpToolProtocol.MINICPM5_OPEN.length
        val nameEnd = raw.indexOf('"', start)
        if (nameEnd < 0) return DecodedToolCall.Invalid("The <function> tag is missing its closing quote.")
        val name = raw.substring(start, nameEnd).trim()
        if (!NAME_OK.matches(name)) {
            return DecodedToolCall.Invalid("The function name may only contain letters, digits, '_', '-' and '.'.")
        }
        if (available.none { it.name == name }) {
            return DecodedToolCall.Invalid("Unknown tool \"$name\". Available tools: ${available.joinToString(", ") { it.name }}.")
        }
        val tagEnd = raw.indexOf('>', nameEnd)
        if (tagEnd < 0) return DecodedToolCall.Invalid("The <function> tag was not closed with '>'.")
        val bodyEnd = raw.lastIndexOf(McpToolProtocol.MINICPM5_CLOSE).takeIf { it > tagEnd }
            ?: return DecodedToolCall.Invalid("The tool call block was not closed with </function>.")
        val body = raw.substring(tagEnd + 1, bodyEnd)
        val args = JSONObject()
        var cursor = 0
        while (true) {
            val paramOpen = body.indexOf(PARAM_OPEN, cursor)
            if (paramOpen < 0) break
            val paramNameStart = paramOpen + PARAM_OPEN.length
            val paramNameEnd = body.indexOf('"', paramNameStart)
            if (paramNameEnd < 0) return DecodedToolCall.Invalid("A <param> tag is missing its closing quote.")
            val paramName = body.substring(paramNameStart, paramNameEnd).trim()
            if (paramName.isEmpty()) return DecodedToolCall.Invalid("A <param> tag has no name.")
            val paramTagEnd = body.indexOf('>', paramNameEnd)
            if (paramTagEnd < 0) return DecodedToolCall.Invalid("A <param> tag was not closed with '>'.")
            val paramClose = body.indexOf(PARAM_CLOSE, paramTagEnd + 1)
            if (paramClose < 0) return DecodedToolCall.Invalid("A <param> block was not closed with </param>.")
            var value = body.substring(paramTagEnd + 1, paramClose)
            if (value.startsWith(CDATA_OPEN) && value.endsWith(CDATA_CLOSE)) {
                value = value.substring(CDATA_OPEN.length, value.length - CDATA_CLOSE.length)
            }
            args.put(paramName, value)
            cursor = paramClose + PARAM_CLOSE.length
        }
        return DecodedToolCall.Valid(McpToolCall(name, args.toString()))
    }

    fun decodeDeepSeekCall(body: String, available: List<McpTool>): DecodedToolCall {
        val cleaned = body.trim()
        val nameAt = cleaned.indexOf(McpToolProtocol.DEEPSEEK_NAME)
        val sepAt = cleaned.indexOf(McpToolProtocol.DEEPSEEK_SEP)
        if (nameAt in 0 until sepAt) {
            val name = cleaned.substring(nameAt + McpToolProtocol.DEEPSEEK_NAME.length, sepAt).trim()
            if (!NAME_OK.matches(name)) {
                return DecodedToolCall.Invalid("The DeepSeek tool name contains unsupported characters.")
            }
            val argsRaw = cleaned.substring(sepAt + McpToolProtocol.DEEPSEEK_SEP.length).trim()
            val args = parseObject(stripCodeFence(argsRaw))
                ?: return DecodedToolCall.Invalid("The DeepSeek call arguments were not valid JSON.")
            return validate(JSONObject().put("name", name).put("arguments", args), available)
        }
        parseObject(stripCodeFence(cleaned))?.let { return validate(it, available) }
        val firstLine = cleaned.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        val name = firstLine.removePrefix("##").trim()
        val fence = cleaned.indexOf("```")
        if (!NAME_OK.matches(name) || fence < 0) {
            return DecodedToolCall.Invalid("Unrecognized DeepSeek tool call payload.")
        }
        var jsonStart = fence + 3
        if (cleaned.regionMatches(jsonStart, "json", 0, 4, ignoreCase = true)) jsonStart += 4
        val jsonEnd = cleaned.lastIndexOf("```")
        if (jsonEnd <= jsonStart) {
            return DecodedToolCall.Invalid("Unrecognized DeepSeek tool call payload.")
        }
        val args = parseObject(cleaned.substring(jsonStart, jsonEnd).trim())
            ?: return DecodedToolCall.Invalid("The DeepSeek call arguments were not valid JSON.")
        return validate(JSONObject().put("name", name).put("arguments", args), available)
    }

    fun tryStandaloneJson(text: String, available: List<McpTool>): DecodedToolCall? {
        val trimmed = text.trim()
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return null
        return decodeCall(trimmed, available)
    }

    fun hasStandaloneToolShape(text: String): Boolean {
        val obj = parseObject(text.trim()) ?: return false
        if (obj.has("function")) return true
        return obj.has("arguments") || obj.has("parameters")
    }

    fun parseObject(raw: String): JSONObject? = try {
        JSONObject(stripCodeFence(raw))
    } catch (_: Exception) {
        null
    }
}
