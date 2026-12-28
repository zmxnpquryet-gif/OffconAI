package com.localllm.desktop.mcp

import com.localllm.android.engine.McpApprovalGate
import com.localllm.android.engine.McpApprovalRequest
import com.localllm.android.engine.McpTool
import com.localllm.android.engine.McpToolCall
import com.localllm.android.engine.McpToolCallResult
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.Closeable

/** Every model-originated call needs a fresh decision bound to one connection and call. */
internal class DesktopMcpManager(
    private val stdio: StdioMcpHost = StdioMcpHost(),
    private val remote: RemoteMcpClient = RemoteMcpClient()
) : Closeable {
    private class Provider(val label: String)
    private val connections = Mutex()
    private val approvals = McpApprovalGate()
    val pendingApproval = approvals.pending
    @Volatile private var localProvider: Provider? = null
    @Volatile private var remoteProvider: Provider? = null
    @Volatile private var closed = false

    suspend fun startStdio(commandLine: String): Result<List<McpTool>> = connections.withLock {
        check(!closed)
        approvals.cancel()
        localProvider = null
        stdio.start(commandLine).onSuccess {
            // Do not display potentially secret command-line arguments.
            val executable = stdio.splitCommandLine(commandLine).first()
            localProvider = Provider("stdio · $executable · PID ${stdio.processId}")
        }
    }

    suspend fun stopStdio() = connections.withLock {
        approvals.cancel()
        localProvider = null
        stdio.stop()
    }

    suspend fun connectRemote(url: String, bearerToken: String): Result<List<McpTool>> = connections.withLock {
        check(!closed)
        approvals.cancel()
        remoteProvider = null
        remote.connect(url, bearerToken).onSuccess {
            // Keep user info, query parameters and session identifiers out of the UI.
            remoteProvider = Provider(url.trim().toHttpUrl().redact().removeSuffix("/..."))
        }
    }

    suspend fun disconnectRemote() = connections.withLock {
        approvals.cancel()
        remoteProvider = null
        remote.disconnect()
    }

    fun activeTools(): List<McpTool> {
        val merged = LinkedHashMap<String, McpTool>()
        if (localProvider != null && stdio.isRunning) {
            stdio.tools.forEach { merged[it.name] = it }
        }
        if (remoteProvider != null && remote.isConnected) {
            remote.currentTools().forEach { merged.putIfAbsent(it.name, it) }
        }
        return merged.values.toList()
    }

    private fun providerFor(name: String): Provider? = when {
        closed -> null
        stdio.isRunning && stdio.tools.any { it.name == name } -> localProvider
        remote.isConnected && remote.currentTools().any { it.name == name } -> remoteProvider
        else -> null
    }

    fun resolveApproval(request: McpApprovalRequest, approved: Boolean) = approvals.resolve(request, approved)
    fun cancelApproval() = approvals.cancel()

    /** Null ends the batch on rejection, timeout or a changed provider. */
    suspend fun callTool(call: McpToolCall): McpToolCallResult? {
        val provider = connections.withLock { providerFor(call.name) } ?: return null
        if (!approvals.request(call, provider.label)) return null

        // Reject a switch or reconnect even if it advertises the same tool and URL.
        return connections.withLock {
            currentCoroutineContext().ensureActive()
            if (providerFor(call.name) !== provider) return@withLock null
            if (provider === localProvider) stdio.callTool(call.name, call.argumentsJson)
            else remote.callTool(call.name, call.argumentsJson)
        }
    }

    override fun close() {
        closed = true
        approvals.cancel()
        stdio.close()
        remote.close()
    }
}
