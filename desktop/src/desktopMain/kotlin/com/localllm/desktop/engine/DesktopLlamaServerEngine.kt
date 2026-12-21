package com.localllm.desktop.engine

import com.localllm.android.engine.GenerationChunk
import com.localllm.android.engine.McpToolCall
import com.localllm.android.engine.ReasoningStreamParser
import com.localllm.android.model.GenerationSettings
import com.localllm.android.model.LlmModel
import com.localllm.android.model.ReasoningEffortTier
import com.localllm.desktop.hardware.ComputeBackend
import com.localllm.shared.core.SharedLog
import com.localllm.shared.core.engine.EngineChatMessage
import com.localllm.shared.core.engine.SharedLlmEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.ServerSocket
import java.util.Base64
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Managed `llama-server` subprocess engine for Desktop Compose Multiplatform.
 *
 * Ports the strongest lifecycle guarantees from the prior Rust `process.rs` + `transport.rs`:
 *  - Epoch gating (`epoch` counter rejects stale callbacks after reload/stop)
 *  - Clean child process teardown via JVM shutdown hook + `destroyForcibly` fallback
 *  - Health polling on `/health`
 *  - Vision (`--mmproj` + base64 `image_url` data URI)
 *  - OpenAI SSE streaming with multi-chunk `tool_calls` assembly & `<think>` reasoning separation
 *  - Embedding support (`POST /embedding`) for Phase 5-A neural RAG
 */
class DesktopLlamaServerEngine(
    private val binaryPathProvider: () -> String,
    private val backendProvider: () -> ComputeBackend,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()
) : SharedLlmEngine {

    private val lifecycleMutex = Mutex()
    private val epoch = AtomicLong(0L)
    private val logTail = ArrayDeque<String>(200)

    @Volatile private var process: Process? = null
    @Volatile private var port: Int = 0
    @Volatile private var currentCall: Call? = null
    @Volatile private var _activeModel: LlmModel? = null

    override val activeModel: LlmModel? get() = _activeModel
    override val isModelLoaded: Boolean get() = process?.isAlive == true && _activeModel != null

    val recentLogs: List<String> get() = synchronized(logTail) { logTail.toList() }

    init {
        Runtime.getRuntime().addShutdownHook(Thread { stopSubprocessSync() })
    }

    override suspend fun loadModel(model: LlmModel, settings: GenerationSettings): String = lifecycleMutex.withLock {
        withContext(Dispatchers.IO) {
            stopSubprocessSync()
            val myEpoch = epoch.incrementAndGet()
            val modelFile = File(model.localFilePath.orEmpty())
            if (!modelFile.isFile) {
                return@withContext "Model file not found: ${model.localFilePath}"
            }
            val binary = resolveBinary(binaryPathProvider())
                ?: return@withContext "llama-server binary not found. Set its path in Settings → Engine & GPU."

            val freePort = findFreeLoopbackPort()
            val args = buildLaunchArgs(binary, model, settings, freePort, backendProvider())
            val proc = ProcessBuilder(args)
                .redirectErrorStream(true)
                .start()

            process = proc
            port = freePort
            _activeModel = model
            startLogDrain(proc)

            val healthy = waitForHealth(proc, freePort, myEpoch, timeoutMs = 45_000L)
            if (!healthy) {
                stopSubprocessSync()
                return@withContext "llama-server failed to start. Check Settings → Engine logs."
            }
            "Ready: ${model.name} on 127.0.0.1:$freePort (${backendProvider().label})"
        }
    }

    override suspend fun unloadModel() = lifecycleMutex.withLock {
        stopSubprocessSync()
    }

    override fun stopGeneration() {
        runCatching { currentCall?.cancel() }
        currentCall = null
    }

    /** Optional neural embedding call against the running `llama-server --embedding` endpoint. */
    suspend fun embedText(text: String): FloatArray? = withContext(Dispatchers.IO) {
        if (!isModelLoaded || port <= 0) return@withContext null
        val payload = JSONObject().put("content", text).toString()
        val req = Request.Builder()
            .url("http://127.0.0.1:$port/embedding")
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                val json = JSONObject(body)
                val arr = json.optJSONArray("embedding") ?: return@use null
                FloatArray(arr.length()) { i -> arr.optDouble(i, 0.0).toFloat() }
            }
        }.getOrNull()
    }

    override fun generateStream(
        messages: List<EngineChatMessage>,
        settings: GenerationSettings,
        imagePaths: List<String>,
        maxTokens: Int?
    ): Flow<GenerationChunk> = flow {
        val myEpoch = epoch.get()
        if (!isModelLoaded || port <= 0) {
            throw IllegalStateException("No local model is loaded.")
        }
        val payload = buildChatPayload(messages, settings, imagePaths, maxTokens)
        val req = Request.Builder()
            .url("http://127.0.0.1:$port/v1/chat/completions")
            .header("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        val call = client.newCall(req)
        currentCall = call
        val reasoningParser = ReasoningStreamParser()
        val assembledTools = LinkedHashMap<Int, ToolCallAccumulator>()
        val startedNs = System.nanoTime()
        var firstTokenNs = 0L
        var generatedTokens = 0
        var inStructuredReasoning = false

        try {
            try {
                call.execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IOException("llama-server returned HTTP ${resp.code}")
                    }
                    val source = resp.body?.source() ?: throw IOException("Empty SSE body")
                    while (!source.exhausted()) {
                        if (epoch.get() != myEpoch || call.isCanceled()) break
                        val line = source.readUtf8Line() ?: break
                        if (!line.startsWith("data:")) continue
                        val data = line.removePrefix("data:").trim()
                        if (data.isEmpty() || data == "[DONE]") break
                        val obj = runCatching { JSONObject(data) }.getOrNull() ?: continue
                        val choice = obj.optJSONArray("choices")?.optJSONObject(0) ?: continue
                        val delta = choice.optJSONObject("delta") ?: continue

                        // Assemble multi-chunk tool_calls deltas cleanly.
                        delta.optJSONArray("tool_calls")?.let { tcArr ->
                            for (i in 0 until tcArr.length()) {
                                val item = tcArr.optJSONObject(i) ?: continue
                                val idx = item.optInt("index", i)
                                val acc = assembledTools.getOrPut(idx) { ToolCallAccumulator() }
                                val fn = item.optJSONObject("function")
                                fn?.optString("name")?.takeIf { it.isNotEmpty() }?.let { acc.name.append(it) }
                                fn?.optString("arguments")?.takeIf { it.isNotEmpty() }?.let { acc.args.append(it) }
                            }
                        }

                        val reasoningDelta = delta.optString("reasoning_content", "")
                        val contentDelta = delta.optString("content", "")
                        val tokenText = buildString {
                            if (reasoningDelta.isNotEmpty()) {
                                if (!inStructuredReasoning) {
                                    append("<think>")
                                    inStructuredReasoning = true
                                }
                                append(reasoningDelta)
                            }
                            if (contentDelta.isNotEmpty()) {
                                if (inStructuredReasoning) {
                                    append("</think>")
                                    inStructuredReasoning = false
                                }
                                append(contentDelta)
                            }
                        }
                        if (tokenText.isEmpty()) continue

                        if (firstTokenNs == 0L) firstTokenNs = System.nanoTime()
                        generatedTokens++
                        val elapsedSec = ((System.nanoTime() - firstTokenNs).coerceAtLeast(1L)) / 1e9f
                        val tps = if (elapsedSec > 0.05f) generatedTokens / elapsedSec else 0f
                        val ppSec = ((firstTokenNs - startedNs).coerceAtLeast(1L)) / 1e9f
                        val promptSpeed = if (ppSec > 0.01f) (messages.sumOf { it.content.length } / 4f) / ppSec else 0f

                        reasoningParser.processChunk(tokenText)
                        emit(
                            GenerationChunk(
                                token = if (reasoningDelta.isNotEmpty()) reasoningDelta else contentDelta,
                                isReasoning = reasoningParser.isInReasoningMode,
                                currentReasoningText = reasoningParser.reasoningBuffer.toString(),
                                currentContentText = reasoningParser.contentBuffer.toString(),
                                tps = tps,
                                promptSpeed = promptSpeed,
                                totalTokens = generatedTokens,
                                isComplete = false
                            )
                        )
                    }
                }
            } catch (ioe: IOException) {
                if (!call.isCanceled() && epoch.get() == myEpoch) throw ioe
            }
            if (inStructuredReasoning) {
                reasoningParser.processChunk("</think>")
                inStructuredReasoning = false
            }
            reasoningParser.finish()
            val finalContent = if (assembledTools.isNotEmpty()) {
                val callsBlock = assembledTools.values.joinToString("\n") { acc ->
                    val callObj = McpToolCall(acc.name.toString(), acc.args.toString().ifBlank { "{}" })
                    "<tool_call>{\"name\":${JSONObject.quote(callObj.name)},\"arguments\":${callObj.argumentsJson}}</tool_call>"
                }
                (reasoningParser.contentBuffer.toString() + "\n" + callsBlock).trim()
            } else {
                reasoningParser.contentBuffer.toString()
            }
            emit(
                GenerationChunk(
                    token = "",
                    isReasoning = false,
                    currentReasoningText = reasoningParser.reasoningBuffer.toString(),
                    currentContentText = finalContent,
                    tps = 0f,
                    promptSpeed = 0f,
                    totalTokens = generatedTokens,
                    isComplete = true
                )
            )
        } catch (e: CancellationException) {
            throw e
        } finally {
            if (currentCall === call) currentCall = null
        }
    }.flowOn(Dispatchers.IO)

    internal fun buildChatPayload(
        messages: List<EngineChatMessage>,
        settings: GenerationSettings,
        imagePaths: List<String>,
        maxTokens: Int?
    ): JSONObject {
        val arr = JSONArray()
        messages.forEachIndexed { idx, msg ->
            val isLastUser = idx == messages.lastIndex && msg.role == "user" && imagePaths.isNotEmpty()
            if (isLastUser) {
                val parts = JSONArray()
                parts.put(JSONObject().put("type", "text").put("text", msg.content))
                imagePaths.forEach { path ->
                    val file = File(path)
                    if (file.isFile) {
                        val mime = if (path.endsWith(".png", true)) "image/png" else "image/jpeg"
                        val b64 = Base64.getEncoder().encodeToString(file.readBytes())
                        parts.put(
                            JSONObject()
                                .put("type", "image_url")
                                .put("image_url", JSONObject().put("url", "data:$mime;base64,$b64"))
                        )
                    }
                }
                arr.put(JSONObject().put("role", msg.role).put("content", parts))
            } else {
                arr.put(JSONObject().put("role", msg.role).put("content", msg.content))
            }
        }
        val effortTier = ReasoningEffortTier.of(settings.reasoningEffort)
        return JSONObject()
            .put("model", _activeModel?.id ?: "local")
            .put("messages", arr)
            .put("stream", true)
            .put("temperature", settings.temperature.toDouble())
            .put("top_p", settings.topP.toDouble())
            .put("top_k", settings.topK)
            .put("repeat_penalty", settings.repetitionPenalty.toDouble())
            // llama.cpp accepts these on /v1/chat/completions. The template kwarg
            // disables thinking for Low; the token budget ends thought early for
            // Medium/High/Max regardless of the model's reasoning format.
            .put("chat_template_kwargs", JSONObject().put("enable_thinking", effortTier != ReasoningEffortTier.LOW))
            .put("reasoning_budget_tokens", effortTier.reasoningBudgetTokens)
            .apply { if (maxTokens != null && maxTokens > 0) put("max_tokens", maxTokens) }
    }

    internal fun buildLaunchArgs(
        binary: File,
        model: LlmModel,
        settings: GenerationSettings,
        port: Int,
        backend: ComputeBackend
    ): List<String> = buildList {
        add(binary.absolutePath)
        add("-m")
        add(model.localFilePath.orEmpty())
        add("--host")
        add("127.0.0.1")
        add("--port")
        add(port.toString())
        add("--ctx-size")
        add(settings.contextWindow.coerceIn(512, 65536).toString())
        val ngl = if (backend == ComputeBackend.CPU_COMPAT || !settings.enableGpuAcceleration) 0 else settings.gpuLayers
        add("-ngl")
        add(ngl.toString())
        add("--embeddings")
        model.localMmprojPath?.takeIf { File(it).isFile }?.let { mmproj ->
            add("--mmproj")
            add(mmproj)
        }
    }

    private suspend fun waitForHealth(proc: Process, port: Int, myEpoch: Long, timeoutMs: Long): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        val req = Request.Builder().url("http://127.0.0.1:$port/health").get().build()
        while (System.currentTimeMillis() < deadline && proc.isAlive && epoch.get() == myEpoch) {
            val ok = runCatching {
                client.newCall(req).execute().use { it.code == 200 }
            }.getOrDefault(false)
            if (ok) return true
            delay(250L)
        }
        return false
    }

    private fun startLogDrain(proc: Process) {
        Thread({
            runCatching {
                proc.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        synchronized(logTail) {
                            if (logTail.size >= 200) logTail.removeFirst()
                            logTail.addLast(line)
                        }
                    }
                }
            }
        }, "llama-server-logs").apply { isDaemon = true; start() }
    }

    private fun stopSubprocessSync() {
        epoch.incrementAndGet()
        stopGeneration()
        val proc = process
        process = null
        port = 0
        _activeModel = null
        if (proc != null) {
            runCatching {
                proc.destroy()
                if (!proc.waitFor(2, TimeUnit.SECONDS)) proc.destroyForcibly()
            }.onFailure { SharedLog.w("DesktopLlamaServerEngine", "Error stopping llama-server", it) }
        }
    }

    private fun resolveBinary(configured: String): File? {
        val candidates = listOfNotNull(
            configured.takeIf { it.isNotBlank() }?.let(::File),
            File("llama-server"),
            File("llama-server.exe"),
            File("/usr/local/bin/llama-server"),
            File("/usr/bin/llama-server"),
            File(System.getProperty("user.home", "."), ".local/bin/llama-server")
        )
        return candidates.firstOrNull { it.isFile && it.canExecute() }
    }

    private fun findFreeLoopbackPort(): Int = ServerSocket(0).use { it.localPort }

    private class ToolCallAccumulator {
        val name = StringBuilder()
        val args = StringBuilder()
    }
}
