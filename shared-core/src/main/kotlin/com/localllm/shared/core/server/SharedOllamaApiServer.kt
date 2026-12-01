package com.localllm.shared.core.server

import com.localllm.android.model.GenerationSettings
import com.localllm.android.model.LlmModel
import com.localllm.android.server.ApiPayloadMapper
import com.localllm.android.server.HttpWireWriter
import com.localllm.shared.core.SharedLog
import com.localllm.shared.core.engine.EngineChatMessage
import com.localllm.shared.core.engine.SharedLlmEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Pure-JVM local Ollama (/api) + OpenAI (/v1) compatible HTTP server.
 * Defaults to OFF and loopback (`127.0.0.1:11434`) with bearer token authentication.
 * Reused by Desktop Phase 5-C and Desktop <-> Android LAN P2P Phase 6.
 */
class SharedOllamaApiServer(
    private val engine: SharedLlmEngine,
    private val listModels: () -> List<LlmModel>,
    private val getSettings: () -> GenerationSettings,
    val apiKey: String = generateApiKey(),
    private val requireAuth: Boolean = true
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = AtomicBoolean(false)
    private val requestCounter = AtomicInteger(0)
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var acceptJob: Job? = null

    val isRunning: Boolean get() = running.get()
    val requestCount: Int get() = requestCounter.get()
    var boundPort: Int = DEFAULT_PORT
        private set
    var boundHost: String = "127.0.0.1"
        private set

    fun start(host: String = "127.0.0.1", port: Int = DEFAULT_PORT) {
        if (!running.compareAndSet(false, true)) return
        boundHost = host
        val sock = ServerSocket()
        sock.reuseAddress = true
        sock.bind(InetSocketAddress(InetAddress.getByName(host), port), 32)
        boundPort = sock.localPort
        serverSocket = sock
        acceptJob = scope.launch {
            while (running.get() && !sock.isClosed) {
                val client = try {
                    sock.accept()
                } catch (_: Throwable) {
                    break
                }
                launch { handleClient(client) }
            }
        }
    }

    fun stop() {
        running.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        acceptJob?.cancel()
        acceptJob = null
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { sock ->
            sock.soTimeout = 30_000
            val input = sock.getInputStream()
            val output = sock.getOutputStream()
            val requestLine = readLine(input) ?: return
            val parts = requestLine.split(' ')
            if (parts.size < 2) return
            val method = parts[0].uppercase()
            val path = parts[1].substringBefore('?')

            val headers = mutableMapOf<String, String>()
            while (true) {
                val line = readLine(input) ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
                }
            }
            val origin = headers["origin"]
            if (method == "OPTIONS") {
                HttpWireWriter.sendCorsPreflight(output, origin)
                return
            }

            if (requireAuth && path != "/health") {
                val auth = headers["authorization"]?.removePrefix("Bearer ")?.trim().orEmpty()
                if (!constantTimeEquals(auth, apiKey)) {
                    sendJson(output, 401, "Unauthorized", JSONObject().put("error", "Invalid or missing Bearer API key").toString(), origin)
                    return
                }
            }

            requestCounter.incrementAndGet()
            val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, MAX_BODY_BYTES) ?: 0
            val body = if (contentLength > 0) readExact(input, contentLength) else ""

            when {
                method == "GET" && path == "/health" -> {
                    val payload = JSONObject()
                        .put("status", "ok")
                        .put("model_loaded", engine.isModelLoaded)
                        .put("model", engine.activeModel?.name ?: "")
                        .toString()
                    sendJson(output, 200, "OK", payload, origin)
                }
                method == "GET" && (path == "/v1/models" || path == "/api/tags") -> {
                    val models = listModels()
                    val payload = if (path == "/v1/models") {
                        JSONObject().put("object", "list").put("data", JSONArray().apply {
                            models.forEach { m ->
                                put(JSONObject().put("id", m.id).put("object", "model").put("owned_by", "offconai"))
                            }
                        }).toString()
                    } else {
                        JSONObject().put("models", JSONArray().apply {
                            models.forEach { m ->
                                put(JSONObject().put("name", m.id).put("size", m.sizeBytes))
                            }
                        }).toString()
                    }
                    sendJson(output, 200, "OK", payload, origin)
                }
                method == "POST" && (path == "/v1/chat/completions" || path == "/api/chat") -> {
                    handleChat(output, body, origin, isOpenAi = path.startsWith("/v1/"))
                }
                else -> {
                    sendJson(output, 404, "Not Found", JSONObject().put("error", "Unknown endpoint: $path").toString(), origin)
                }
            }
        }
    }

    private fun sendJson(output: OutputStream, status: Int, text: String, json: String, origin: String?) {
        HttpWireWriter.sendResponse(output, status, text, "application/json", json, origin)
    }

    private suspend fun handleChat(output: OutputStream, rawBody: String, origin: String?, isOpenAi: Boolean) {
        val json = runCatching { JSONObject(rawBody) }.getOrNull()
        if (json == null) {
            sendJson(output, 400, "Bad Request", """{"error":"Invalid JSON"}""", origin)
            return
        }
        val msgArray = json.optJSONArray("messages") ?: JSONArray()
        val messages = buildList {
            for (i in 0 until msgArray.length()) {
                val obj = msgArray.optJSONObject(i) ?: continue
                add(EngineChatMessage(obj.optString("role", "user"), obj.optString("content", "")))
            }
        }
        val effective = ApiPayloadMapper.resolveRequestOptions(json, getSettings())
        val stream = json.optBoolean("stream", false)
        val modelName = json.optString("model").ifBlank { engine.activeModel?.id ?: "offcon-local" }

        if (!stream) {
            var finalText = ""
            var totalTokens = 0
            try {
                engine.generateStream(messages, effective.settings, maxTokens = effective.numPredict).collect { chunk ->
                    finalText = chunk.currentContentText
                    totalTokens = chunk.totalTokens
                }
            } catch (t: Throwable) {
                SharedLog.w(TAG, "API chat error", t)
                sendJson(output, 500, "Internal Server Error", JSONObject().put("error", t.message ?: "inference error").toString(), origin)
                return
            }
            val respJson = if (isOpenAi) {
                JSONObject()
                    .put("id", "chatcmpl-${System.currentTimeMillis()}")
                    .put("object", "chat.completion")
                    .put("model", modelName)
                    .put("choices", JSONArray().put(
                        JSONObject()
                            .put("index", 0)
                            .put("message", JSONObject().put("role", "assistant").put("content", finalText))
                            .put("finish_reason", "stop")
                    ))
                    .put("usage", JSONObject().put("completion_tokens", totalTokens))
                    .toString()
            } else {
                JSONObject()
                    .put("model", modelName)
                    .put("message", JSONObject().put("role", "assistant").put("content", finalText))
                    .put("done", true)
                    .toString()
            }
            sendJson(output, 200, "OK", respJson, origin)
        } else {
            val contentType = if (isOpenAi) "text/event-stream" else "application/x-ndjson"
            HttpWireWriter.sendStreamHeaders(output, contentType, origin)
            val id = "chatcmpl-${System.currentTimeMillis()}"
            engine.generateStream(messages, effective.settings, maxTokens = effective.numPredict).collect { chunk ->
                if (!chunk.isReasoning && chunk.token.isNotEmpty()) {
                    val line = if (isOpenAi) {
                        val payload = JSONObject()
                            .put("id", id)
                            .put("object", "chat.completion.chunk")
                            .put("model", modelName)
                            .put("choices", JSONArray().put(
                                JSONObject().put("index", 0).put("delta", JSONObject().put("content", chunk.token))
                            ))
                        "data: $payload\n\n"
                    } else {
                        JSONObject()
                            .put("model", modelName)
                            .put("message", JSONObject().put("role", "assistant").put("content", chunk.token))
                            .put("done", false)
                            .toString() + "\n"
                    }
                    HttpWireWriter.sendChunk(output, line)
                }
            }
            if (isOpenAi) {
                HttpWireWriter.sendChunk(output, "data: [DONE]\n\n")
            } else {
                HttpWireWriter.sendChunk(output, JSONObject().put("model", modelName).put("done", true).toString() + "\n")
            }
            HttpWireWriter.endChunk(output)
        }
    }

    private fun readLine(input: InputStream): String? {
        val out = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1) return if (out.size() == 0) null else out.toString(StandardCharsets.UTF_8)
            if (b == '\n'.code) break
            if (b != '\r'.code) out.write(b)
        }
        return out.toString(StandardCharsets.UTF_8)
    }

    private fun readExact(input: InputStream, length: Int): String {
        val buf = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = input.read(buf, read, length - read)
            if (n <= 0) break
            read += n
        }
        return String(buf, 0, read, StandardCharsets.UTF_8)
    }

    private fun constantTimeEquals(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.toByteArray(StandardCharsets.UTF_8), b.toByteArray(StandardCharsets.UTF_8))

    companion object {
        const val DEFAULT_PORT = 11434
        private const val MAX_BODY_BYTES = 16 * 1024 * 1024
        private const val TAG = "SharedOllamaApiServer"

        fun generateApiKey(): String {
            val bytes = ByteArray(24)
            SecureRandom().nextBytes(bytes)
            return "offcon_" + bytes.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
        }
    }
}
