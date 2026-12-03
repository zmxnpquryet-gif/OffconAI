package com.localllm.desktop.mcp

import com.localllm.android.engine.McpTool
import com.localllm.android.engine.McpToolCallResult
import java.io.Closeable

/**
 * Unifies Desktop's local `stdio` MCP host and external HTTP/SSE [RemoteMcpClient]
 * so active tools from both sources are exposed to inference turns and routed seamlessly.
 */
internal class DesktopMcpManager(
    val stdio: StdioMcpHost = StdioMcpHost(),
    val remote: RemoteMcpClient = RemoteMcpClient()
) : Closeable {

    val isStdioRunning: Boolean get() = stdio.isRunning
    val isRemoteConnected: Boolean get() = remote.isConnected

    suspend fun startStdio(commandLine: String): Result<List<McpTool>> = stdio.start(commandLine)
    fun stopStdio() = stdio.stop()

    suspend fun connectRemote(url: String, bearerToken: String): Result<List<McpTool>> =
        remote.connect(url, bearerToken)

    fun disconnectRemote() = remote.disconnect()

    fun activeTools(): List<McpTool> {
        val merged = LinkedHashMap<String, McpTool>()
        if (stdio.isRunning) {
            stdio.tools.forEach { merged[it.name] = it }
        }
        if (remote.isConnected) {
            remote.currentTools().forEach { merged.putIfAbsent(it.name, it) }
        }
        return merged.values.toList()
    }

    suspend fun callTool(name: String, argumentsJson: String): McpToolCallResult {
        if (stdio.isRunning && stdio.tools.any { it.name == name }) {
            return stdio.callTool(name, argumentsJson)
        }
        if (remote.isConnected && remote.currentTools().any { it.name == name }) {
            return remote.callTool(name, argumentsJson)
        }
        return McpToolCallResult(false, "", "No active MCP server provides tool '$name'")
    }

    override fun close() {
        stdio.close()
        remote.close()
    }
}
