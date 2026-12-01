package com.localllm.android.engine

data class McpTool(
    val name: String,
    val description: String,
    val parameters: String
)

data class McpConnectionResult(
    val isSuccess: Boolean,
    val serverName: String,
    val tools: List<McpTool>,
    val latencyMs: Long,
    val message: String
)

data class McpToolCallResult(
    val isSuccess: Boolean,
    val text: String,
    val message: String
)

object McpLimits {
    const val MAX_TOOL_SCHEMA_CHARS: Int = 2000
    const val MAX_TOOLS_CONTEXT_CHARS: Int = 4000
}

/** A tool invocation the model asked for. Never executed without user confirmation. */
data class McpToolCall(
    val name: String,
    /** Arguments as a JSON object string. */
    val argumentsJson: String
)

data class ToolCallBatch(
    val calls: List<McpToolCall>,
    val prose: String,
    val errors: List<String> = emptyList(),
    val incomplete: Boolean = false
) {
    val hasWork: Boolean get() = calls.isNotEmpty() || errors.isNotEmpty() || incomplete
}

data class ToolExecution(
    val call: McpToolCall,
    val approved: Boolean,
    val result: McpToolCallResult? = null,
    val declined: Boolean = false,
    /**
     * True when a previous call of the same batch was declined, so this one never ran.
     * It still needs an outcome: the assistant turn already announced the call.
     */
    val skipped: Boolean = false
)

fun interface ToolApprovalPolicy {
    suspend fun approve(call: McpToolCall): Boolean
}

fun interface ToolInvoker {
    suspend fun invoke(call: McpToolCall): McpToolCallResult
}

/** What the parser made of a finished assistant turn. */
sealed class ToolCallParse {
    /** No tool call in the text. */
    data object None : ToolCallParse()

    /** A well-formed call to a tool that exists on the connected server. */
    data class Call(val call: McpToolCall, val textBefore: String) : ToolCallParse()

    /** The model tried to call a tool but got it wrong; [reason] is fed back to it. */
    data class Invalid(val reason: String, val textBefore: String) : ToolCallParse()
}
