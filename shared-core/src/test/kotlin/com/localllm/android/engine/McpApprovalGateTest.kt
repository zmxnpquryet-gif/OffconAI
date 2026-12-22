package com.localllm.android.engine

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class McpApprovalGateTest {
    private val gate = McpApprovalGate()
    private val arguments = """{"text":"${"x".repeat(2200)},{}","path":"notes.txt","overwrite":true}"""
    private val call = McpToolCall("write", arguments)

    @Test fun completeArgumentsAndSingleUseDecision() = runTest {
        val first = async(start = CoroutineStart.UNDISPATCHED) { gate.request(call, "local") }
        val request = checkNotNull(gate.pending.value)
        assertSame(call, request.call)
        assertEquals(arguments, request.rows.joinToString("") { it.text })
        assertTrue(request.rows.any { it.sensitive && "notes.txt" in it.text })
        assertTrue(request.rows.any { it.sensitive && "overwrite" in it.text })
        assertFalse(gate.request(call, "other"))
        gate.resolve(request, true)
        assertTrue(first.await())
        assertNull(gate.pending.value)

        val next = async(start = CoroutineStart.UNDISPATCHED) { gate.request(call, "local") }
        val fresh = checkNotNull(gate.pending.value)
        assertNotSame(request, fresh)
        gate.resolve(request, true)
        gate.resolve(fresh, false)
        assertFalse(next.await())
    }

    @Test fun timeoutCancellationAndOversizedCallsFailClosed() = runTest {
        assertFalse(gate.request(call, "local", timeoutMs = 5))
        assertNull(gate.pending.value)
        val pending = async(start = CoroutineStart.UNDISPATCHED) { gate.request(call, "local") }
        pending.cancelAndJoin()
        assertNull(gate.pending.value)
        assertFalse(gate.request(call.copy(argumentsJson = "a".repeat(131073)), "local"))
        assertNull(gate.pending.value)
    }

    @Test fun dangerousFormattingCharactersAreVisible() {
        val request = McpApprovalRequest(call.copy(argumentsJson = """{"path":"ab\u202ecd"}""".replace("\\u202e", "\u202e")), "local")
        val text = request.rows.joinToString("") { it.text }
        assertTrue("\\u202e" in text)
        assertFalse('\u202e' in text)
    }
}
