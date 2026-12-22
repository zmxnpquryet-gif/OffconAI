package com.localllm.desktop.mcp

import com.localllm.android.engine.McpTool
import com.localllm.android.engine.McpToolCallResult
import com.localllm.shared.core.SharedLog
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

enum class ToolApprovalScope {
    ALLOW_ONCE,
    ALLOW_THIS_CHAT,
    REJECT
}

data class PendingDiffApproval(
    val id: String,
    val toolName: String,
    val targetPath: String,
    val language: String?,
    val unifiedDiff: String,
    val commandPreview: String? = null,
    val executionOutput: String? = null,
    val resolvedScope: ToolApprovalScope? = null
)

/**
 * Local `stdio` MCP Server Host (`ProcessBuilder` for `npx`, `uvx`, or local binaries).
 * Speaks newline-delimited JSON-RPC 2.0 over stdin/stdout with clean subprocess teardown.
 */
class StdioMcpHost : AutoCloseable {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val idSeq = AtomicLong(0L)
    private val pending = ConcurrentHashMap<Long, CompletableDeferred<JSONObject>>()
    private val writeLock = Any()

    @Volatile private var process: Process? = null
    @Volatile private var stdin: BufferedWriter? = null
    @Volatile private var cachedTools: List<McpTool> = emptyList()

    internal val processId: Long? get() = process?.pid()
    val isRunning: Boolean get() = process?.isAlive == true
    val tools: List<McpTool> get() = cachedTools

    init {
        Runtime.getRuntime().addShutdownHook(Thread { stop() })
    }

    suspend fun start(commandLine: String): Result<List<McpTool>> = withContext(Dispatchers.IO) {
        stop()
        val argv = splitCommandLine(commandLine)
        if (argv.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Empty MCP command"))
        try {
            val proc = ProcessBuilder(argv)
                .redirectErrorStream(false)
                .start()
            process = proc
            stdin = BufferedWriter(OutputStreamWriter(proc.outputStream, StandardCharsets.UTF_8))
            startReaderLoop(proc)

            val initResp = request(
                "initialize",
                JSONObject()
                    .put("protocolVersion", "2024-11-05")
                    .put("capabilities", JSONObject())
                    .put("clientInfo", JSONObject().put("name", "OffconAI-Desktop").put("version", "2.5.1"))
            ) ?: return@withContext Result.failure(IllegalStateException("MCP stdio initialize timed out"))
            if (initResp.has("error")) {
                return@withContext Result.failure(IllegalStateException(initResp.optJSONObject("error")?.optString("message") ?: "MCP init error"))
            }
            sendNotification("notifications/initialized", JSONObject())

            val toolsResp = request("tools/list", JSONObject())
                ?: return@withContext Result.failure(IllegalStateException("MCP tools/list timed out"))
            val arr = toolsResp.optJSONObject("result")?.optJSONArray("tools") ?: JSONArray()
            val list = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name").trim()
                    if (name.isEmpty()) continue
                    add(McpTool(name, obj.optString("description", ""), obj.opt("inputSchema")?.toString() ?: "{}"))
                }
            }
            cachedTools = list
            Result.success(list)
        } catch (t: Throwable) {
            stop()
            Result.failure(t)
        }
    }

    suspend fun callTool(name: String, argumentsJson: String): McpToolCallResult = withContext(Dispatchers.IO) {
        if (!isRunning) return@withContext McpToolCallResult(false, "", "stdio MCP server is not running")
        val args = runCatching { JSONObject(argumentsJson.ifBlank { "{}" }) }.getOrNull()
            ?: return@withContext McpToolCallResult(false, "", "Invalid JSON arguments")
        val resp = request("tools/call", JSONObject().put("name", name).put("arguments", args), timeoutMs = 30_000L)
            ?: return@withContext McpToolCallResult(false, "", "stdio MCP tool call timed out")
        if (resp.has("error") && !resp.isNull("error")) {
            val msg = resp.optJSONObject("error")?.optString("message") ?: "MCP tool error"
            return@withContext McpToolCallResult(false, "", msg)
        }
        val result = resp.optJSONObject("result")
        val content = result?.optJSONArray("content")
        val texts = mutableListOf<String>()
        if (content != null) {
            for (i in 0 until content.length()) {
                val item = content.optJSONObject(i) ?: continue
                if (item.optString("type") == "text") texts += item.optString("text")
            }
        }
        val failed = result?.optBoolean("isError", false) == true
        McpToolCallResult(!failed, texts.joinToString("\n"), if (failed) "Tool returned error" else "OK")
    }

    fun stop() {
        val proc = process
        process = null
        cachedTools = emptyList()
        runCatching { stdin?.close() }
        stdin = null
        pending.values.forEach { it.cancel() }
        pending.clear()
        if (proc != null) {
            runCatching {
                proc.destroy()
                if (!proc.waitFor(1500, TimeUnit.MILLISECONDS)) proc.destroyForcibly()
            }.onFailure { SharedLog.w("StdioMcpHost", "Error stopping stdio MCP server", it) }
        }
    }

    override fun close() = stop()

    private suspend fun request(method: String, params: JSONObject, timeoutMs: Long = 10_000L): JSONObject? {
        val id = idSeq.incrementAndGet()
        val deferred = CompletableDeferred<JSONObject>()
        pending[id] = deferred
        val frame = JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", id)
            .put("method", method)
            .put("params", params)
            .toString()
        sendRaw(frame)
        return try {
            withTimeoutOrNull(timeoutMs) { deferred.await() }
        } finally {
            pending.remove(id)
        }
    }

    private fun sendNotification(method: String, params: JSONObject) {
        val frame = JSONObject().put("jsonrpc", "2.0").put("method", method).put("params", params).toString()
        sendRaw(frame)
    }

    private fun sendRaw(jsonLine: String) {
        synchronized(writeLock) {
            val w = stdin ?: return
            w.write(jsonLine)
            w.write("\n")
            w.flush()
        }
    }

    private fun startReaderLoop(proc: Process) {
        scope.launch {
            runCatching {
                BufferedReader(InputStreamReader(proc.inputStream, StandardCharsets.UTF_8)).useLines { lines ->
                    lines.forEach { line ->
                        val trimmed = line.trim()
                        if (!trimmed.startsWith("{")) return@forEach
                        val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return@forEach
                        val id = obj.optLong("id", -1L)
                        if (id > 0L) pending.remove(id)?.complete(obj)
                    }
                }
            }
        }
    }

    internal fun splitCommandLine(command: String): List<String> {
        val out = mutableListOf<String>()
        val current = StringBuilder()
        var quote: Char? = null
        for (ch in command.trim()) {
            when {
                quote != null && ch == quote -> quote = null
                quote == null && (ch == '"' || ch == '\'') -> quote = ch
                quote == null && ch.isWhitespace() -> {
                    if (current.isNotEmpty()) {
                        out += current.toString()
                        current.setLength(0)
                    }
                }
                else -> current.append(ch)
            }
        }
        if (current.isNotEmpty()) out += current.toString()
        return out
    }
}
