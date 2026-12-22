package com.localllm.desktop

import com.localllm.android.engine.McpToolCall
import com.localllm.desktop.hardware.HuggingFaceModelResolver
import com.localllm.desktop.mcp.DesktopMcpManager
import com.localllm.desktop.mcp.RemoteMcpClient
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class DesktopMcpApprovalTest {
    @Test fun requestIsSentOnlyAfterApprovalToTheSameProvider() = runBlocking {
        val sent = mutableListOf<JSONObject>()
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val buffer = Buffer()
            chain.request().body!!.writeTo(buffer)
            val req = JSONObject(buffer.readUtf8())
            val result = when (req.getString("method")) {
                "tools/list" -> JSONObject("""{"tools":[{"name":"read"}]}""")
                "tools/call" -> {
                    sent.add(req.getJSONObject("params"))
                    JSONObject("""{"content":[]}""")
                }
                else -> JSONObject()
            }
            val body = JSONObject().put("id", req.opt("id")).put("result", result).toString()
            Response.Builder().request(chain.request()).code(200).message("OK").protocol(Protocol.HTTP_1_1)
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build()
        val manager = DesktopMcpManager(remote = RemoteMcpClient(http))
        try {
            manager.connectRemote("https://mcp.example/rpc?session=private", "").getOrThrow()
            val tool = McpToolCall("read", """{"path":"test.txt"}""")
            val declined = async(start = CoroutineStart.UNDISPATCHED) { manager.callTool(tool) }
            val request = checkNotNull(manager.pendingApproval.value)
            assertEquals("https://mcp.example", request.provider)
            assertTrue(sent.isEmpty())
            manager.resolveApproval(request, false)
            assertNull(declined.await())
            assertTrue(sent.isEmpty())

            val approved = async(start = CoroutineStart.UNDISPATCHED) { manager.callTool(tool) }
            val next = checkNotNull(manager.pendingApproval.value)
            manager.resolveApproval(request, true)
            assertFalse(approved.isCompleted)
            assertTrue(sent.isEmpty())
            manager.resolveApproval(next, true)
            assertTrue(approved.await()!!.isSuccess)
            assertEquals("read", sent.single().getString("name"))
            assertEquals(tool.argumentsJson, sent.single().getJSONObject("arguments").toString())

            val changed = async(start = CoroutineStart.UNDISPATCHED) { manager.callTool(tool) }
            val old = checkNotNull(manager.pendingApproval.value)
            manager.disconnectRemote()
            manager.resolveApproval(old, true)
            assertNull(changed.await())
            assertEquals(1, sent.size)
        } finally {
            manager.close()
        }
    }

    @Test fun rejectsDirectModelUrlsWithCredentials() = runBlocking {
        val resolver = HuggingFaceModelResolver()
        assertTrue(resolver.resolve("https://huggingface.co@mirror.example/a.gguf").isFailure)
        assertTrue(resolver.resolve("https://mirror.example/a.gguf").isSuccess)
    }
}
