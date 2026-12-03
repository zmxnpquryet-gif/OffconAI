package com.localllm.desktop.mcp

import com.localllm.android.engine.McpTool
import com.localllm.android.engine.McpToolCallResult
import com.localllm.shared.core.SharedLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * External HTTP MCP client for Desktop supporting:
 *  1. Streamable HTTP (`POST` JSON-RPC returning `application/json` or `text/event-stream` + `Mcp-Session-Id`)
 *  2. Legacy SSE (`GET` SSE stream yielding `endpoint` event + `POST` JSON-RPC messages)
 * Enforces HTTPS or loopback/private-LAN transport before attaching any Bearer token.
 */
class RemoteMcpClient(client: OkHttpClient? = null) : Closeable {

    private val http: OkHttpClient = (client ?: OkHttpClient()).newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(false)
        .build()

    private val sseHttp: OkHttpClient = http.newBuilder()
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val idSeq = AtomicLong(0)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val ssePending = ConcurrentHashMap<String, CompletableDeferred<JSONObject>>()

    @Volatile private var sessionId: String? = null
    @Volatile private var messageEndpoint: String? = null
    @Volatile private var bearerToken: String? = null
    @Volatile private var cachedTools: List<McpTool> = emptyList()
    @Volatile private var sseJob: Job? = null
    @Volatile private var sseCall: Call? = null

    val isConnected: Boolean get() = messageEndpoint != null
    fun currentTools(): List<McpTool> = cachedTools

    suspend fun connect(rawUrl: String, bearerToken: String = ""): Result<List<McpTool>> = withContext(Dispatchers.IO) {
        disconnect()
        val url = rawUrl.trim()
        val httpUrl = url.toHttpUrlOrNull()
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid MCP URL"))
        val token = bearerToken.trim().takeIf { it.isNotEmpty() }
        if (token != null && !isTokenSafeTransport(httpUrl)) {
            return@withContext Result.failure(IllegalStateException("Bearer token requires HTTPS or a loopback/LAN host"))
        }
        this@RemoteMcpClient.bearerToken = token

        // 1. Try Streamable HTTP directly on configured URL
        val streamable = runCatching { tryConnectStreamable(url) }
        if (streamable.isSuccess) return@withContext streamable

        // 2. Fallback to Legacy SSE (`GET` stream -> `endpoint` event)
        return@withContext tryConnectLegacySse(url).onFailure {
            disconnect()
        }
    }

    private suspend fun tryConnectStreamable(url: String): List<McpTool> {
        messageEndpoint = url
        val initResp = postRpc(url, rpcBody("initialize", initParams()))
            ?: error("No initialize response from Streamable HTTP MCP")
        checkRpcError(initResp)
        postNotification(url, "notifications/initialized", JSONObject())
        val tools = fetchTools(url)
        cachedTools = tools
        return tools
    }

    private suspend fun tryConnectLegacySse(url: String): Result<List<McpTool>> = try {
        val endpointDeferred = CompletableDeferred<String>()
        val reqBuilder = Request.Builder()
            .url(url)
            .header("Accept", "text/event-stream")
        authHeaderFor(url)?.let { reqBuilder.header("Authorization", it) }

        val call = sseHttp.newCall(reqBuilder.build())
        sseCall = call
        sseJob = scope.launch {
            try {
                call.execute().use { resp ->
                    if (!resp.isSuccessful) {
                        endpointDeferred.completeExceptionally(IllegalStateException("HTTP ${resp.code} from SSE endpoint"))
                        return@use
                    }
                    val src = resp.body?.source() ?: run {
                        endpointDeferred.completeExceptionally(IllegalStateException("Empty SSE body"))
                        return@use
                    }
                    var eventName = ""
                    val dataBuf = StringBuilder()
                    while (isActive && !src.exhausted()) {
                        val line = src.readUtf8Line() ?: break
                        when {
                            line.isEmpty() -> {
                                val data = dataBuf.toString().trim()
                                dataBuf.setLength(0)
                                if (data.isNotEmpty()) {
                                    if (eventName == "endpoint") {
                                        val resolved = resolveEndpoint(url, data)
                                        if (resolved != null) endpointDeferred.complete(resolved)
                                        else endpointDeferred.completeExceptionally(IllegalStateException("Cross-origin SSE endpoint rejected"))
                                    } else {
                                        dispatchSseData(data)
                                    }
                                }
                                eventName = ""
                            }
                            line.startsWith("event:") -> eventName = line.removePrefix("event:").trim()
                            line.startsWith("data:") -> {
                                if (dataBuf.isNotEmpty()) dataBuf.append('\n')
                                dataBuf.append(line.removePrefix("data:").trimStart())
                            }
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                endpointDeferred.completeExceptionally(t)
            } finally {
                ssePending.values.forEach { it.cancel() }
                ssePending.clear()
            }
        }

        val ep = withTimeoutOrNull(10_000L) { endpointDeferred.await() }
            ?: return Result.failure(IllegalStateException("Timed out waiting for MCP SSE endpoint event"))
        messageEndpoint = ep
        val initResp = postRpc(ep, rpcBody("initialize", initParams()))
            ?: return Result.failure(IllegalStateException("MCP initialize timed out"))
        checkRpcError(initResp)
        postNotification(ep, "notifications/initialized", JSONObject())
        val tools = fetchTools(ep)
        cachedTools = tools
        Result.success(tools)
    } catch (t: Throwable) {
        Result.failure(t)
    }

    suspend fun callTool(name: String, argumentsJson: String): McpToolCallResult = withContext(Dispatchers.IO) {
        val ep = messageEndpoint ?: return@withContext McpToolCallResult(false, "", "Remote MCP server is not connected")
        val args = runCatching { JSONObject(argumentsJson.ifBlank { "{}" }) }.getOrNull()
            ?: return@withContext McpToolCallResult(false, "", "Invalid JSON arguments")
        val resp = runCatching {
            postRpc(ep, rpcBody("tools/call", JSONObject().put("name", name).put("arguments", args)), timeoutMs = 30_000L)
        }.getOrElse { return@withContext McpToolCallResult(false, "", it.message ?: "Remote MCP call failed") }
            ?: return@withContext McpToolCallResult(false, "", "Remote MCP tool call timed out")

        if (resp.has("error") && !resp.isNull("error")) {
            val msg = resp.optJSONObject("error")?.optString("message") ?: "Remote MCP error"
            return@withContext McpToolCallResult(false, "", msg)
        }
        val result = resp.optJSONObject("result")
        val content = result?.optJSONArray("content")
        val texts = buildList {
            if (content != null) {
                for (i in 0 until content.length()) {
                    val item = content.optJSONObject(i) ?: continue
                    if (item.optString("type") == "text") add(item.optString("text"))
                }
            }
        }
        val failed = result?.optBoolean("isError", false) == true
        McpToolCallResult(!failed, texts.joinToString("\n"), if (failed) "Tool returned error" else "OK")
    }

    fun disconnect() {
        sessionId = null
        messageEndpoint = null
        bearerToken = null
        cachedTools = emptyList()
        sseJob?.cancel()
        sseJob = null
        runCatching { sseCall?.cancel() }
        sseCall = null
        ssePending.values.forEach { it.cancel() }
        ssePending.clear()
    }

    override fun close() = disconnect()

    private suspend fun fetchTools(endpoint: String): List<McpTool> {
        val resp = postRpc(endpoint, rpcBody("tools/list", JSONObject()))
            ?: error("Timed out reading tools/list from MCP server")
        checkRpcError(resp)
        val arr = resp.optJSONObject("result")?.optJSONArray("tools") ?: JSONArray()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val schema = obj.opt("inputSchema")?.toString() ?: "{}"
                add(McpTool(name = obj.optString("name"), description = obj.optString("description"), parameters = schema))
            }
        }
    }

    private suspend fun postRpc(endpoint: String, body: JSONObject, timeoutMs: Long = 12_000L): JSONObject? {
        val rpcId = body.opt("id")?.toString()
        val deferred = if (rpcId != null && sseJob != null) {
            CompletableDeferred<JSONObject>().also { ssePending[rpcId] = it }
        } else null

        val req = buildPostRequest(endpoint, body.toString())
        val call = http.newCall(req)
        val directJson: JSONObject? = try {
            call.execute().use { resp ->
                resp.header("Mcp-Session-Id")?.takeIf { it.isNotBlank() }?.let { sessionId = it }
                if (!resp.isSuccessful) {
                    throw IllegalStateException("MCP HTTP ${resp.code}")
                }
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                val text = resp.body?.string().orEmpty().trim()
                when {
                    contentType.contains("text/event-stream") -> extractRpcJsonFromSse(text, rpcId)
                    text.startsWith("{") -> JSONObject(text)
                    else -> null
                }
            }
        } catch (t: Throwable) {
            if (rpcId != null) ssePending.remove(rpcId)
            throw t
        }
        if (directJson != null) {
            if (rpcId != null) ssePending.remove(rpcId)
            return directJson
        }
        return if (deferred != null) {
            try {
                withTimeoutOrNull(timeoutMs) { deferred.await() }
            } finally {
                if (rpcId != null) ssePending.remove(rpcId)
            }
        } else null
    }

    private fun postNotification(endpoint: String, method: String, params: JSONObject) {
        val frame = JSONObject().put("jsonrpc", "2.0").put("method", method).put("params", params).toString()
        runCatching { http.newCall(buildPostRequest(endpoint, frame)).execute().close() }
            .onFailure { SharedLog.w("RemoteMcpClient", "Notification $method ignored", it) }
    }

    private fun buildPostRequest(url: String, jsonBody: String): Request {
        val b = Request.Builder()
            .url(url)
            .header("Accept", "application/json, text/event-stream")
            .post(jsonBody.toRequestBody(JSON_MEDIA))
        sessionId?.let { b.header("Mcp-Session-Id", it) }
        authHeaderFor(url)?.let { b.header("Authorization", it) }
        return b.build()
    }

    private fun dispatchSseData(payload: String) {
        val obj = runCatching { JSONObject(payload) }.getOrNull() ?: return
        val id = obj.opt("id")?.toString() ?: return
        ssePending.remove(id)?.complete(obj)
    }

    private fun extractRpcJsonFromSse(body: String, rpcId: String?): JSONObject? {
        var last: JSONObject? = null
        val buf = StringBuilder()
        for (line in body.lines() + listOf("")) {
            if (line.isBlank()) {
                val raw = buf.toString().trim()
                buf.setLength(0)
                if (raw.startsWith("{")) {
                    val obj = runCatching { JSONObject(raw) }.getOrNull() ?: continue
                    if (rpcId == null || obj.opt("id")?.toString() == rpcId) return obj
                    last = obj
                }
            } else if (line.startsWith("data:")) {
                if (buf.isNotEmpty()) buf.append('\n')
                buf.append(line.removePrefix("data:").trimStart())
            }
        }
        return last
    }

    internal fun resolveEndpoint(baseUrl: String, data: String): String? = runCatching {
        val base = baseUrl.toHttpUrlOrNull() ?: return@runCatching null
        val resolved = base.resolve(data.trim()) ?: return@runCatching null
        val sameHost = (isLoopback(base.host) && isLoopback(resolved.host)) || base.host.equals(resolved.host, ignoreCase = true)
        if (base.scheme == resolved.scheme && base.port == resolved.port && sameHost) resolved.toString() else null
    }.getOrNull()

    internal fun authHeaderFor(requestUrl: String): String? {
        val token = bearerToken ?: return null
        val url = requestUrl.toHttpUrlOrNull() ?: return null
        return if (isTokenSafeTransport(url)) "Bearer $token" else null
    }

    internal fun isTokenSafeTransport(url: HttpUrl): Boolean {
        if (url.isHttps) return true
        if (isLoopback(url.host)) return true
        val parts = url.host.split('.').mapNotNull { it.toIntOrNull() }
        return parts.size == 4 && parts.all { it in 0..255 } &&
            (parts[0] == 10 || (parts[0] == 192 && parts[1] == 168) || (parts[0] == 172 && parts[1] in 16..31) || (parts[0] == 169 && parts[1] == 254))
    }

    private fun isLoopback(host: String): Boolean {
        val h = host.lowercase().removePrefix("[").removeSuffix("]")
        if (h == "localhost" || h == "::1") return true
        val parts = h.split('.').mapNotNull { it.toIntOrNull() }
        return parts.size == 4 && parts.all { it in 0..255 } && parts[0] == 127
    }

    private fun rpcBody(method: String, params: JSONObject): JSONObject = JSONObject()
        .put("jsonrpc", "2.0")
        .put("id", idSeq.incrementAndGet())
        .put("method", method)
        .put("params", params)

    private fun initParams(): JSONObject = JSONObject()
        .put("protocolVersion", "2024-11-05")
        .put("capabilities", JSONObject())
        .put("clientInfo", JSONObject().put("name", "OffconAI-Desktop").put("version", "1.0"))

    private fun checkRpcError(resp: JSONObject) {
        if (resp.has("error") && !resp.isNull("error")) {
            throw IllegalStateException(resp.optJSONObject("error")?.optString("message") ?: "MCP RPC error")
        }
    }

    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}
