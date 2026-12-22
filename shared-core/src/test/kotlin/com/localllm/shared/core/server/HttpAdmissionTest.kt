package com.localllm.shared.core.server

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.EOFException
import java.net.Socket
import java.net.SocketTimeoutException

class HttpAdmissionTest {
    private fun parse(fields: String) =
        HttpHead.parse("POST /v1/chat HTTP/1.1\r\n$fields\r\n".byteInputStream())

    @Test fun exactUtf8BodyAfterHeadersAndTruncatedBody() {
        val body = "안녕하세요 café"
        val bytes = body.toByteArray()
        val input = ("POST /api/chat HTTP/1.1\r\nContent-Length: ${bytes.size}\r\n\r\n" + body + "*").byteInputStream()
        val head = HttpHead.parse(input)
        assertEquals("/api/chat", head.path)
        assertEquals(body, HttpRequest.readBody(input, head.length(4096)))
        assertEquals(42, input.read())
        assertEquals("", HttpRequest.readBody(input, 0))
        assertThrows(EOFException::class.java) { HttpRequest.readBody("a".byteInputStream(), 2) }
    }

    @Test fun boundLineCountAndAggregateBeforeHandling() {
        for (fields in listOf(
            "X: " + "a".repeat(8192) + "\r\n",
            "X: 1\r\n".repeat(101),
            ("X: " + "a".repeat(4096) + "\r\n").repeat(8)
        )) {
            assertEquals(431, assertThrows(HttpError::class.java) { parse(fields) }.status)
        }
        assertThrows(HttpError::class.java) { HttpHead.parse("x".repeat(8193).byteInputStream()) }
        assertThrows(EOFException::class.java) { HttpHead.parse("GET / HTTP/1.1\r\n".byteInputStream()) }
    }

    @Test fun rejectAmbiguousAndOversizeLengths() {
        assertThrows(HttpError::class.java) { parse("Transfer-Encoding: chunked\r\n") }
        assertThrows(HttpError::class.java) { parse("Content-Length: 5\r\ncontent-length: 3\r\n") }
        assertThrows(HttpError::class.java) { parse("Content-Length: -1\r\n").length(10) }
        assertEquals(413, assertThrows(HttpError::class.java) { parse("Content-Length: 11\r\n").length(10) }.status)
    }

    @Test fun blockingReadUsesRemainingBudgetAndDoesNotExtendDeadline() {
        val stream = ByteArrayInputStream(byteArrayOf(1, 2))
        val socket = object : Socket() {
            var timeout = 0
            override fun getInputStream() = stream
            override fun setSoTimeout(value: Int) { timeout = value }
        }
        val input = DeadlineStream(socket, System.nanoTime() + 2_000_000_000L)
        assertEquals(1, input.read())
        assertTrue(socket.timeout in 1..2000)
        input.deadline = System.nanoTime() - 1
        assertThrows(SocketTimeoutException::class.java) { input.read(ByteArray(1)) }
        assertEquals(1, stream.available())
    }
}
