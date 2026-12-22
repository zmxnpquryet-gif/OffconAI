package com.localllm.android.engine

import okio.Buffer
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class McpResponseReaderTest {
    @Test fun rejectsExcessJsonAndOversizedLinesWithOrWithoutTerminators() {
        val body = Buffer().write(ByteArray(McpResponseReader.MAX_RESPONSE_BYTES.toInt() + 1))
        assertThrows(IOException::class.java) { McpResponseReader.readBody(body) }
        val limit = McpResponseReader.MAX_LINE_BYTES.toInt()
        assertEquals(limit, McpResponseReader.readLine(Buffer().writeUtf8("a".repeat(limit)))!!.length)
        for (end in listOf("", "\n")) {
            val source = Buffer().writeUtf8("한".repeat(limit / 3 + 1) + end)
            assertThrows(IOException::class.java) { McpResponseReader.readLine(source) }
        }
    }

    @Test fun eventsCannotAccumulateUnboundedDataOrExceedPostLimit() {
        val line = "data: " + "x".repeat(128 * 1024) + "\n"
        val event = Buffer().writeUtf8(line.repeat(17))
        assertThrows(IOException::class.java) {
            McpResponseReader.readEvents(event, true) { _, _ -> error("Invalid event dispatched") }
        }
        val finite = Buffer().writeUtf8((line + "\n").repeat(65))
        assertThrows(IOException::class.java) {
            McpResponseReader.readEvents(finite, false) { _, _ -> true }
        }
    }

    @Test fun deliversCrlfMultilineAndFinalEventsAndStopsEarly() {
        val source = Buffer().writeUtf8("event: endpoint\r\ndata: /session\r\n\r\ndata: a\ndata: b\n\ndata: tail")
        McpResponseReader.readEvents(source, true) { name, data ->
            assertEquals("endpoint", name)
            assertEquals("/session", data)
            false
        }
        val seen = mutableListOf<String>()
        McpResponseReader.readEvents(source, false) { _, data -> seen.add(data) }
        assertEquals(listOf("a\nb", "tail"), seen)
    }
}
