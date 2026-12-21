package com.localllm.desktop.engine

import com.localllm.android.engine.GenerationChunk
import com.localllm.android.engine.McpToolCall
import com.localllm.android.engine.ReasoningStreamParser
import com.localllm.android.model.GenerationSettings
import com.localllm.android.model.ReasoningEffortTier
import com.localllm.shared.core.engine.EngineChatMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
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
import java.util.Base64
import java.util.concurrent.TimeUnit

/**
 * Unified streaming inference client speaking all 5 OffconAI Desktop endpoint formats:
 *  - OpenAI SSE (`/v1/chat/completions`): LM Studio, llama.cpp native, PolyStrata native, vLLM native
 *  - Ollama NDJSON (`/api/chat` + `/api/tags`): Ollama native
 */
class OpenAiCompatibleStreamClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .build()
) {
    @Volatile private var activeCall: Call? = null

    fun cancelActive() {
        runCatching { activeCall?.cancel() }
        activeCall = null
    }

    suspend fun probeEndpoint(
        format: ApiEndpointFormat,
        baseUrl: String,
        apiKey: String? = null
    ): EndpointProbeResult = withContext(Dispatchers.IO) {
        val cleanBase = baseUrl.trim().trimEnd('/').ifEmpty { format.defaultBaseUrl }
        val url = "$cleanBase${format.modelsPath}"
        val req = buildRequest(url, apiKey).get().build()
        runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@use EndpointProbeResult(false, format, cleanBase, emptyList(), "HTTP ${resp.code}")
                }
                val body = resp.body?.string().orEmpty()
                val models = parseModelList(body, format.isOllamaNative)
                EndpointProbeResult(
                    ok = true,
                    format = format,
                    baseUrl = cleanBase,
                    models = models,
                    message = "${format.label} · ${models.size} models"
                )
            }
        }.getOrElse { err ->
            EndpointProbeResult(false, format, cleanBase, emptyList(), err.message ?: "Connection failed")
        }
    }

    suspend fun embedText(baseUrl: String, text: String, apiKey: String? = null): FloatArray? = withContext(Dispatchers.IO) {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val payload = JSONObject().put("content", text).toString()
        val req = buildRequest("$cleanBase/embedding", apiKey)
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val arr = JSONObject(resp.body?.string() ?: return@use null).optJSONArray("embedding") ?: return@use null
                FloatArray(arr.length()) { i -> arr.optDouble(i, 0.0).toFloat() }
            }
        }.getOrNull()
    }

    fun streamChat(
        format: ApiEndpointFormat,
        baseUrl: String,
        modelId: String,
        messages: List<EngineChatMessage>,
        settings: GenerationSettings,
        imagePaths: List<String> = emptyList(),
        maxTokens: Int? = null,
        apiKey: String? = null,
        epochCheck: () -> Boolean = { true }
    ): Flow<GenerationChunk> = flow {
        val cleanBase = baseUrl.trim().trimEnd('/').ifEmpty { format.defaultBaseUrl }
        val url = "$cleanBase${format.chatPath}"
        val payload = if (format.isOllamaNative) {
            buildOllamaChatPayload(modelId, messages, settings, imagePaths, maxTokens)
        } else {
            buildOpenAiChatPayload(
                modelId, messages, settings, imagePaths, maxTokens,
                llamaCppExtensions = format == ApiEndpointFormat.LLAMA_CPP_NATIVE
            )
        }

        val req = buildRequest(url, apiKey)
            .header("Accept", if (format.isOllamaNative) "application/x-ndjson" else "text/event-stream")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        val call = client.newCall(req)
        activeCall = call
        val reasoningParser = ReasoningStreamParser()
        val assembledTools = LinkedHashMap<Int, ToolAcc>()
        val startedNs = System.nanoTime()
        var firstTokenNs = 0L
        var generatedTokens = 0
        var inStructuredReasoning = false

        try {
            try {
                call.execute().use { resp ->
                    if (!resp.isSuccessful) throw IOException("${format.label} returned HTTP ${resp.code}")
                    val source = resp.body?.source() ?: throw IOException("Empty response stream")
                    while (!source.exhausted()) {
                        if (!epochCheck() || call.isCanceled()) break
                        val line = source.readUtf8Line() ?: break
                        val jsonStr = if (format.isOllamaNative) {
                            line.trim().takeIf { it.startsWith("{") } ?: continue
                        } else {
                            if (!line.startsWith("data:")) continue
                            val d = line.removePrefix("data:").trim()
                            if (d.isEmpty() || d == "[DONE]") break
                            d
                        }
                        val obj = runCatching { JSONObject(jsonStr) }.getOrNull() ?: continue
                        val (reasoningDelta, contentDelta, isDone) = if (format.isOllamaNative) {
                            val msg = obj.optJSONObject("message")
                            Triple(
                                msg?.optString("thinking", "").orEmpty(),
                                msg?.optString("content", "").orEmpty(),
                                obj.optBoolean("done", false)
                            )
                        } else {
                            val choice = obj.optJSONArray("choices")?.optJSONObject(0)
                            val delta = choice?.optJSONObject("delta")
                            delta?.optJSONArray("tool_calls")?.let { tcArr ->
                                for (i in 0 until tcArr.length()) {
                                    val item = tcArr.optJSONObject(i) ?: continue
                                    val idx = item.optInt("index", i)
                                    val acc = assembledTools.getOrPut(idx) { ToolAcc() }
                                    val fn = item.optJSONObject("function")
                                    fn?.optString("name")?.takeIf { it.isNotEmpty() }?.let { acc.name.append(it) }
                                    fn?.optString("arguments")?.takeIf { it.isNotEmpty() }?.let { acc.args.append(it) }
                                }
                            }
                            val rDelta = delta?.optString("reasoning_content", "").orEmpty()
                                .ifEmpty { delta?.optString("reasoning", "").orEmpty() }
                            val cDelta = delta?.optString("content", "").orEmpty()
                                .ifEmpty { choice?.optJSONObject("message")?.optString("content", "").orEmpty() }
                            Triple(rDelta, cDelta, false)
                        }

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
                        if (tokenText.isNotEmpty()) {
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
                        if (isDone) break
                    }
                }
            } catch (ioe: IOException) {
                if (!call.isCanceled() && epochCheck()) throw ioe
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
            if (activeCall === call) activeCall = null
        }
    }.flowOn(Dispatchers.IO)

    internal fun buildOpenAiChatPayload(
        modelId: String,
        messages: List<EngineChatMessage>,
        settings: GenerationSettings,
        imagePaths: List<String>,
        maxTokens: Int?,
        llamaCppExtensions: Boolean = false
    ): JSONObject {
        val arr = JSONArray()
        messages.forEachIndexed { idx, msg ->
            val isLastUser = idx == messages.lastIndex && msg.role == "user" && imagePaths.isNotEmpty()
            if (isLastUser) {
                val parts = JSONArray().put(JSONObject().put("type", "text").put("text", msg.content))
                imagePaths.forEach { path ->
                    val file = File(path)
                    if (file.isFile) {
                        val mime = if (path.endsWith(".png", true)) "image/png" else "image/jpeg"
                        val b64 = Base64.getEncoder().encodeToString(file.readBytes())
                        parts.put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:$mime;base64,$b64")))
                    }
                }
                arr.put(JSONObject().put("role", msg.role).put("content", parts))
            } else {
                arr.put(JSONObject().put("role", msg.role).put("content", msg.content))
            }
        }
        val effortTier = ReasoningEffortTier.of(settings.reasoningEffort)
        val payload = JSONObject()
            .put("model", modelId.ifBlank { "local" })
            .put("messages", arr)
            .put("stream", true)
            .put("temperature", settings.temperature.toDouble())
            .put("top_p", settings.topP.toDouble())
            .put("top_k", settings.topK)
            .put("repeat_penalty", settings.repetitionPenalty.toDouble())
            .apply { if (maxTokens != null && maxTokens > 0) put("max_tokens", maxTokens) }
        if (llamaCppExtensions) {
            payload.put("chat_template_kwargs", JSONObject().put("enable_thinking", effortTier != ReasoningEffortTier.LOW))
            payload.put("reasoning_budget_tokens", effortTier.reasoningBudgetTokens)
        } else {
            payload.put("reasoning_effort", effortTier.apiValue)
        }
        return payload
    }

    internal fun buildOllamaChatPayload(
        modelId: String,
        messages: List<EngineChatMessage>,
        settings: GenerationSettings,
        imagePaths: List<String>,
        maxTokens: Int?
    ): JSONObject {
        val arr = JSONArray()
        messages.forEachIndexed { idx, msg ->
            val obj = JSONObject().put("role", msg.role).put("content", msg.content)
            if (idx == messages.lastIndex && msg.role == "user" && imagePaths.isNotEmpty()) {
                val imgs = JSONArray()
                imagePaths.forEach { path ->
                    val f = File(path)
                    if (f.isFile) imgs.put(Base64.getEncoder().encodeToString(f.readBytes()))
                }
                if (imgs.length() > 0) obj.put("images", imgs)
            }
            arr.put(obj)
        }
        val opts = JSONObject()
            .put("temperature", settings.temperature.toDouble())
            .put("top_p", settings.topP.toDouble())
            .put("top_k", settings.topK)
            .put("repeat_penalty", settings.repetitionPenalty.toDouble())
            .put("num_ctx", settings.contextWindow)
            .apply { if (maxTokens != null && maxTokens > 0) put("num_predict", maxTokens) }
        return JSONObject()
            .put("model", modelId.ifBlank { "local" })
            .put("messages", arr)
            .put("stream", true)
            .put("think", ReasoningEffortTier.of(settings.reasoningEffort) != ReasoningEffortTier.LOW)
            .put("options", opts)
    }

    internal fun parseModelList(body: String, isOllamaNative: Boolean): List<String> = runCatching {
        val root = JSONObject(body)
        val arr = if (isOllamaNative) root.optJSONArray("models") else root.optJSONArray("data")
        if (arr == null) return@runCatching emptyList()
        buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val name = if (isOllamaNative) item.optString("name") else item.optString("id")
                if (name.isNotBlank()) add(name)
            }
        }
    }.getOrDefault(emptyList())

    private fun buildRequest(url: String, apiKey: String?): Request.Builder {
        val b = Request.Builder().url(url).header("User-Agent", "OffconAI-Desktop")
        apiKey?.trim()?.takeIf { it.isNotEmpty() }?.let { b.header("Authorization", "Bearer $it") }
        return b
    }

    private class ToolAcc {
        val name = StringBuilder()
        val args = StringBuilder()
    }
}
