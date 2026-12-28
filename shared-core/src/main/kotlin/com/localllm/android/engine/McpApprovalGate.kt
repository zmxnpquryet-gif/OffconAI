package com.localllm.android.engine

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull

/**
 * A single-use capability. Identity matters even when two consecutive calls have
 * exactly the same JSON. The UI and the invoker use the same immutable call.
 */
class McpApprovalRequest internal constructor(val call: McpToolCall, val provider: String) {
    internal val decision = CompletableDeferred<Boolean>()

    class Row(val text: String, val sensitive: Boolean)

    // Break only between JSON tokens or at a safe text boundary for very long values.
    // Keep all characters, including whitespace and escapes in string literals.
    val rows: List<Row> = buildList {
        val line = StringBuilder()
        var inString = false
        var escaped = false
        var sensitive = false

        fun emit(endOfField: Boolean) {
            if (line.isNotEmpty()) add(Row(line.toString(), sensitive))
            line.setLength(0)
            if (endOfField) sensitive = false
        }

        for (ch in call.argumentsJson) {
            // Escape invisible formatting characters that could reorder the preview.
            if (ch.category == CharCategory.FORMAT || ch == '\u2028' || ch == '\u2029') {
                line.append("\\u").append(ch.code.toString(16).padStart(4, '0'))
            } else {
                line.append(ch)
            }
            when {
                escaped -> escaped = false
                inString && ch == '\\' -> escaped = true
                ch == '"' -> inString = !inString
                !inString && ch == ':' -> sensitive = importantKey.containsMatchIn(line)
                !inString && (ch == ',' || ch == '{' || ch == '[') -> emit(endOfField = true)
            }
            if (line.length >= 512 && !ch.isHighSurrogate()) emit(endOfField = false)
        }
        emit(endOfField = true)
    }

    private companion object {
        val importantKey = Regex("path|file|command|cmd|args|url|uri|overwrite", RegexOption.IGNORE_CASE)
    }
}

class McpApprovalGate {
    private val current = MutableStateFlow<McpApprovalRequest?>(null)
    val pending = current.asStateFlow()

    suspend fun request(call: McpToolCall, provider: String, timeoutMs: Long = 60_000L): Boolean {
        currentCoroutineContext().ensureActive()
        // Fail closed if we cannot present the entire call within a bounded dialog.
        if (call.name.length !in 1..256 || call.name.any { it.isISOControl() || it.category == CharCategory.FORMAT } ||
            call.argumentsJson.length > 128 * 1024 || provider.isBlank()) return false
        val request = McpApprovalRequest(call, provider)
        if (!current.compareAndSet(null, request)) return false
        return try {
            withTimeoutOrNull(timeoutMs) { request.decision.await() } == true
        } finally {
            current.compareAndSet(request, null)
        }
    }

    fun resolve(request: McpApprovalRequest, approved: Boolean) {
        if (current.value === request) request.decision.complete(approved)
    }

    fun cancel() {
        current.value?.decision?.complete(false)
    }
}
