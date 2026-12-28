package com.localllm.android.engine

import com.localllm.shared.core.SharedI18n
import com.localllm.shared.core.SharedTextKey
import okio.BufferedSource
import java.io.IOException

/** Limits are applied to decompressed bytes before converting to strings or parsing JSON. */
object McpResponseReader {
    const val MAX_RESPONSE_BYTES = 8L * 1024 * 1024
    const val MAX_LINE_BYTES = 256L * 1024
    const val MAX_EVENT_BYTES = 2L * 1024 * 1024
    const val MAX_PENDING = 16

    fun readBody(source: BufferedSource): String {
        if (source.request(MAX_RESPONSE_BYTES + 1)) throw IOException(SharedI18n.get(SharedTextKey.MCP_RESPONSE_LIMIT))
        return source.readUtf8()
    }

    fun readLine(source: BufferedSource): String? = nextLine(source)?.value

    private class Line(val value: String, val bytes: Long)

    private fun nextLine(source: BufferedSource): Line? {
        // Unlike request(n), indexOf returns as soon as a short live-stream line arrives.
        val newline = source.indexOf('\n'.code.toByte(), 0, MAX_LINE_BYTES + 1)
        val bytes = if (newline >= 0) newline + 1 else source.buffer.size
        if (bytes == 0L) return null
        if (newline < 0 && bytes > MAX_LINE_BYTES) throw IOException(SharedI18n.get(SharedTextKey.MCP_RESPONSE_LIMIT))
        return Line(source.readUtf8(bytes).trimEnd('\r', '\n'), bytes)
    }

    /**
     * A one-shot POST has a total response budget. A legacy GET can live across calls,
     * so only its per-line and per-event budgets reset on a blank line. Returning
     * false from [consume] stops reading immediately, e.g. after the matching reply.
     */
    fun readEvents(
        source: BufferedSource,
        persistent: Boolean,
        consume: (name: String, data: String) -> Boolean
    ) {
        val data = StringBuilder()
        var name = ""
        var total = 0L
        var eventBytes = 0L
        while (true) {
            val line = nextLine(source)
            if (line != null) {
                if (!persistent) {
                    total += line.bytes
                    if (total > MAX_RESPONSE_BYTES) throw IOException(SharedI18n.get(SharedTextKey.MCP_RESPONSE_LIMIT))
                }
                eventBytes += line.bytes
                if (eventBytes > MAX_EVENT_BYTES) throw IOException(SharedI18n.get(SharedTextKey.MCP_RESPONSE_LIMIT))
            }
            val value = line?.value.orEmpty()
            when {
                value.isEmpty() -> {
                    if (data.isNotEmpty() && !consume(name, data.toString().trim())) return
                    if (line == null) return
                    name = ""
                    data.setLength(0)
                    eventBytes = 0L
                }
                value.startsWith("event:") -> name = value.removePrefix("event:").trim()
                value.startsWith("data:") -> {
                    if (data.isNotEmpty()) data.append('\n')
                    data.append(value.removePrefix("data:").trimStart())
                }
            }
        }
    }
}
