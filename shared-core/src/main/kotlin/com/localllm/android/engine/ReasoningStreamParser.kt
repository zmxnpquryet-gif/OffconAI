package com.localllm.android.engine

/**
 * Streaming parser for reasoning channels across model families:
 *  - `<think>...</think>` (DeepSeek, Qwen 3/3.5, LFM3, MiniCPM5)
 *  - `<|channel>thought...<channel|>` (Gemma 4)
 *
 * Also rescues tool-call blocks (`<tool_call>`, `<|tool_call>`, `<|tool_call_start|>`,
 * `<|python_tag|>`, `[TOOL_CALLS]`, `<function`) if a small model starts emitting a
 * tool call without first closing an open reasoning block.
 */
class ReasoningStreamParser(startInReasoning: Boolean = false) {

    companion object {
        private const val GEMMA_OPEN = "<|channel>thought"
        private val OPEN_TAGS = listOf(
            "<think>",
            "<thought>",
            "<thinking>",
            "$GEMMA_OPEN\n",
            GEMMA_OPEN
        )
        private val CLOSE_TAGS = listOf(
            "</think>",
            "</thought>",
            "</thinking>",
            "<channel|>"
        )
        private val TOOL_RESCUE_MARKERS = listOf(
            "<tool_call>",
            "<|tool_call>",
            "<|tool_call_start|>",
            "<|python_tag|>",
            "[TOOL_CALLS]",
            "<function=",
            "<function name=\""
        )
    }

    var isInReasoningMode: Boolean = startInReasoning
        private set

    val reasoningBuffer = StringBuilder()
    val contentBuffer = StringBuilder()

    private val pendingBuffer = StringBuilder()
    private var leadingWhitespace = 0

    @Synchronized
    fun processChunk(chunk: String): Boolean {
        if (chunk.isEmpty()) return isInReasoningMode

        pendingBuffer.append(chunk)

        while (pendingBuffer.isNotEmpty()) {
            if (!isInReasoningMode && contentBuffer.isEmpty() && reasoningBuffer.isEmpty()) {
                // A prompt may have opened the channel before generation. Don't emit
                // the leading whitespace or a partial closer until it is disambiguated.
                while (leadingWhitespace < pendingBuffer.length && pendingBuffer[leadingWhitespace].isWhitespace()) {
                    leadingWhitespace++
                }
                val available = pendingBuffer.length - leadingWhitespace
                if (available == 0) break
                val strayClose = CLOSE_TAGS.firstOrNull { tag ->
                    pendingBuffer.regionMatches(leadingWhitespace, tag, 0, minOf(available, tag.length))
                }
                if (strayClose != null) {
                    if (available < strayClose.length) break
                    pendingBuffer.delete(0, leadingWhitespace + strayClose.length)
                    leadingWhitespace = 0
                    continue
                }
                leadingWhitespace = 0
            }

            val current = pendingBuffer.toString()
            if (!isInReasoningMode) {
                val openMatch = findEarliestMatch(current, OPEN_TAGS)
                if (openMatch != null) {
                    val (openIdx, tag) = openMatch
                    if (openIdx > 0) {
                        contentBuffer.append(current.substring(0, openIdx))
                    }
                    // A final Gemma opener may consume a newline on the next chunk.
                    // Defer only this tag, never an earlier complete reasoning block.
                    if (tag == GEMMA_OPEN && openIdx + tag.length == current.length) {
                        pendingBuffer.delete(0, openIdx)
                        break
                    }
                    pendingBuffer.delete(0, openIdx + tag.length)
                    isInReasoningMode = true
                } else {
                    val holdLen = maxPotentialPrefixLength(current, OPEN_TAGS)
                    if (holdLen > 0) {
                        val safeLen = current.length - holdLen
                        if (safeLen > 0) {
                            contentBuffer.append(current.substring(0, safeLen))
                            pendingBuffer.delete(0, safeLen)
                        }
                        break
                    } else {
                        contentBuffer.append(current)
                        pendingBuffer.clear()
                    }
                }
            } else {
                val closeMatch = findEarliestMatch(current, CLOSE_TAGS)
                val rescueMatch = findEarliestMatch(current, TOOL_RESCUE_MARKERS)

                if (closeMatch != null && (rescueMatch == null || closeMatch.first <= rescueMatch.first)) {
                    val (closeIdx, tag) = closeMatch
                    if (closeIdx > 0) {
                        reasoningBuffer.append(current.substring(0, closeIdx))
                    }
                    pendingBuffer.delete(0, closeIdx + tag.length)
                    isInReasoningMode = false
                } else if (rescueMatch != null) {
                    // Model jumped straight from thinking into a tool call without emitting
                    // </think> or <channel|>. Flush preceding reasoning and switch to content
                    // WITHOUT consuming the tool marker itself.
                    val toolIdx = rescueMatch.first
                    if (toolIdx > 0) {
                        reasoningBuffer.append(current.substring(0, toolIdx))
                        pendingBuffer.delete(0, toolIdx)
                    }
                    isInReasoningMode = false
                } else {
                    val holdLen = maxOf(
                        maxPotentialPrefixLength(current, CLOSE_TAGS),
                        maxPotentialPrefixLength(current, TOOL_RESCUE_MARKERS)
                    )
                    if (holdLen > 0) {
                        val safeLen = current.length - holdLen
                        if (safeLen > 0) {
                            reasoningBuffer.append(current.substring(0, safeLen))
                            pendingBuffer.delete(0, safeLen)
                        }
                        break
                    } else {
                        reasoningBuffer.append(current)
                        pendingBuffer.clear()
                    }
                }
            }
        }

        return isInReasoningMode
    }

    @Synchronized
    fun finish() {
        leadingWhitespace = 0
        if (pendingBuffer.isNotEmpty()) {
            val remaining = pendingBuffer.toString()
            if (!isInReasoningMode && remaining == GEMMA_OPEN) {
                isInReasoningMode = true
            } else if (isInReasoningMode) {
                reasoningBuffer.append(remaining)
            } else {
                contentBuffer.append(remaining)
            }
            pendingBuffer.clear()
        }
    }

    private fun findEarliestMatch(text: String, tags: List<String>): Pair<Int, String>? {
        var bestIdx = Int.MAX_VALUE
        var bestTag: String? = null
        for (tag in tags) {
            val idx = text.indexOf(tag)
            if (idx >= 0 && (idx < bestIdx || (idx == bestIdx && tag.length > (bestTag?.length ?: 0)))) {
                bestIdx = idx
                bestTag = tag
            }
        }
        return bestTag?.let { bestIdx to it }
    }

    private fun maxPotentialPrefixLength(text: String, tags: List<String>): Int {
        var best = 0
        for (tag in tags) {
            val maxCheckLen = minOf(text.length, tag.length - 1)
            for (len in maxCheckLen downTo 1) {
                if (len <= best) break
                val suffix = text.substring(text.length - len)
                if (tag.startsWith(suffix)) {
                    best = len
                    break
                }
            }
        }
        return best
    }
}
