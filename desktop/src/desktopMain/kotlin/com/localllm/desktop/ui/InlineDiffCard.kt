package com.localllm.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localllm.android.ui.glass.GButton
import com.localllm.android.ui.glass.GIcon
import com.localllm.android.ui.glass.GIcons
import com.localllm.android.ui.glass.GOutlineButton
import com.localllm.android.ui.glass.GText
import com.localllm.android.ui.glass.GlassTheme
import com.localllm.android.ui.markdown.CodeSyntaxHighlighter
import com.localllm.android.ui.markdown.DiffLineKind
import com.localllm.android.ui.markdown.HighlightKind
import com.localllm.desktop.i18n.DesktopStrings
import com.localllm.desktop.mcp.PendingDiffApproval
import com.localllm.desktop.mcp.ToolApprovalScope
import com.localllm.shared.ui.OffconFonts

/**
 * Full multi-line inline file Diff & MCP approval card built on [CodeSyntaxHighlighter].
 * Never elides edits to a single line; supports Apply / Allow this chat / Reject + execution output.
 */
@Composable
fun InlineDiffApprovalCard(
    item: PendingDiffApproval,
    strings: DesktopStrings.Strings,
    onResolve: (ToolApprovalScope) -> Unit,
    modifier: Modifier = Modifier
) {
    val diffLines = remember(item.unifiedDiff, item.language) {
        CodeSyntaxHighlighter.highlightUnifiedDiff(item.unifiedDiff, item.language)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(GlassTheme.colors.surface)
            .border(1.dp, GlassTheme.colors.outline, RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                GIcon(GIcons.Bolt, contentDescription = null, tint = GlassTheme.colors.primary, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(6.dp))
                GText(
                    text = "${item.toolName} · ${item.targetPath}",
                    style = GlassTheme.type.labelMedium.copy(fontFamily = OffconFonts.mono),
                    color = GlassTheme.colors.onSurface
                )
            }
        }

        if (!item.commandPreview.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            GText(
                text = "$ ${item.commandPreview}",
                style = GlassTheme.type.labelSmall.copy(fontFamily = OffconFonts.mono),
                color = GlassTheme.colors.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(GlassTheme.colors.surfaceVariant.copy(alpha = 0.6f))
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(GlassTheme.colors.background.copy(alpha = 0.85f))
                .border(1.dp, GlassTheme.colors.outline.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 6.dp)
        ) {
            diffLines.forEach { line ->
                val bg = when (line.kind) {
                    DiffLineKind.ADDED -> Color(0x2810B981)
                    DiffLineKind.REMOVED -> Color(0x28EF4444)
                    DiffLineKind.HUNK -> GlassTheme.colors.primary.copy(alpha = 0.14f)
                    else -> Color.Transparent
                }
                val prefixColor = when (line.kind) {
                    DiffLineKind.ADDED -> Color(0xFF34D399)
                    DiffLineKind.REMOVED -> Color(0xFFF87171)
                    DiffLineKind.HUNK -> GlassTheme.colors.primary
                    DiffLineKind.META -> GlassTheme.colors.onSurfaceVariant
                    DiffLineKind.CONTEXT -> GlassTheme.colors.onSurface
                }
                val annotated: AnnotatedString = buildAnnotatedString {
                    append(line.raw)
                    val offset = if (line.kind == DiffLineKind.ADDED || line.kind == DiffLineKind.REMOVED || (line.kind == DiffLineKind.CONTEXT && line.raw.startsWith(" "))) 1 else 0
                    val palette = mapOf(
                        HighlightKind.KEYWORD to Color(0xFFC586C0),
                        HighlightKind.STRING to Color(0xFFCE9178),
                        HighlightKind.NUMBER to Color(0xFFB5CEA8),
                        HighlightKind.COMMENT to Color(0xFF6A9955),
                        HighlightKind.TYPE to Color(0xFF4EC9B0),
                        HighlightKind.BOOLEAN to Color(0xFF569CD6)
                    )
                    line.spans.forEach { s ->
                        val start = (s.start + offset).coerceIn(0, line.raw.length)
                        val end = (s.end + offset).coerceIn(start, line.raw.length)
                        if (end > start) {
                            addStyle(SpanStyle(color = palette[s.kind] ?: prefixColor), start, end)
                        }
                    }
                }
                androidx.compose.foundation.text.BasicText(
                    text = annotated,
                    style = GlassTheme.type.bodySmall.copy(
                        fontFamily = OffconFonts.mono,
                        fontSize = 11.5.sp,
                        lineHeight = 17.sp,
                        color = prefixColor
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(bg)
                        .padding(horizontal = 10.dp, vertical = 1.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        if (item.resolvedScope == null) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DesktopPrimaryButton(
                    onClick = { onResolve(ToolApprovalScope.ALLOW_ONCE) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    GText("${strings.applyDiff} · ${strings.allowOnce}", fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DesktopSecondaryButton(
                        onClick = { onResolve(ToolApprovalScope.ALLOW_THIS_CHAT) },
                        modifier = Modifier.weight(1f)
                    ) {
                        GText(strings.allowChat, fontSize = 11.5.sp, color = GlassTheme.colors.onSurface, maxLines = 1)
                    }
                    DesktopSecondaryButton(
                        onClick = { onResolve(ToolApprovalScope.REJECT) },
                        modifier = Modifier.weight(1f)
                    ) {
                        GText(strings.rejectDiff, fontSize = 11.5.sp, color = GlassTheme.colors.error, maxLines = 1)
                    }
                }
            }
        }

        if (!item.executionOutput.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(GlassTheme.colors.surfaceVariant.copy(alpha = 0.5f))
                    .padding(8.dp)
            ) {
                GText(strings.executionOutput, style = GlassTheme.type.labelSmall, color = GlassTheme.colors.onSurfaceVariant)
                Spacer(modifier = Modifier.height(3.dp))
                GText(
                    text = item.executionOutput,
                    style = GlassTheme.type.bodySmall.copy(fontFamily = OffconFonts.mono, fontSize = 11.5.sp),
                    color = GlassTheme.colors.onSurface
                )
            }
        }
    }
}
