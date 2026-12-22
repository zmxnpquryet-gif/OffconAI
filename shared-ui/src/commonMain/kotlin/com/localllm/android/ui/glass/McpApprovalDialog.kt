package com.localllm.android.ui.glass

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.localllm.android.engine.McpApprovalRequest

/** Plain text only. Reset scroll position and callbacks for each one-time decision. */
@Composable
fun McpApprovalDialog(
    request: McpApprovalRequest,
    title: String,
    toolDescription: String,
    allowOnce: String,
    decline: String,
    onResolve: (McpApprovalRequest, Boolean) -> Unit
) = key(request) {
    GDialog(
        onDismissRequest = { onResolve(request, false) },
        title = { GText(title, style = GlassTheme.type.titleMedium) },
        text = {
            // Leave room for the decision buttons on short screens and in landscape.
            BoxWithConstraints {
                McpApprovalDetails(request, toolDescription, Modifier.heightIn(max = (maxHeight - 72.dp).coerceIn(48.dp, 280.dp)))
            }
        },
        confirmButton = { GTextButton(onClick = { onResolve(request, true) }) { GText(allowOnce) } },
        dismissButton = { GTextButton(onClick = { onResolve(request, false) }) { GText(decline) } }
    )
}

@Composable
fun McpApprovalDetails(request: McpApprovalRequest, toolDescription: String, modifier: Modifier) {
    val list = rememberLazyListState()
    LazyColumn(modifier = modifier.fillMaxWidth(), state = list) {
        item {
            GText(request.provider, style = GlassTheme.type.labelSmall, color = GlassTheme.colors.primary)
            GText(toolDescription, modifier = Modifier.padding(vertical = 8.dp), style = GlassTheme.type.bodyMedium)
        }
        items(request.rows) { row ->
            GText(
                row.text,
                style = GlassTheme.type.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = if (row.sensitive) GlassTheme.colors.error else GlassTheme.colors.onSurfaceVariant
            )
        }
    }
}
