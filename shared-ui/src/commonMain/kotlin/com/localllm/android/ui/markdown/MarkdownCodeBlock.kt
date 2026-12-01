package com.localllm.android.ui.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localllm.android.ui.glass.GIcon
import com.localllm.android.ui.glass.GIcons
import com.localllm.android.ui.glass.GText
import com.localllm.android.ui.glass.GlassTheme
import com.localllm.shared.core.SharedI18n
import com.localllm.shared.core.SharedTextKey
import com.localllm.shared.ui.OffconFonts
import kotlinx.coroutines.delay

@Composable
internal fun CodeBlockView(block: MarkdownBlock.CodeBlock, style: TextStyle, color: Color) {
    val clipboard = LocalClipboardManager.current
    var copied by remember(block.code) { mutableStateOf(false) }
    val copyInteraction = remember { MutableInteractionSource() }
    val copyHovered by copyInteraction.collectIsHoveredAsState()

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800L)
            copied = false
        }
    }

    val codeStyle = style.copy(
        fontFamily = OffconFonts.mono,
        fontSize = 13.sp,
        lineHeight = 19.sp
    )
    val langLabel = block.language?.trim()?.takeIf { it.isNotEmpty() } ?: "code"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(GlassTheme.colors.surface.copy(alpha = 0.82f))
            .border(1.dp, GlassTheme.colors.outline.copy(alpha = 0.30f), RoundedCornerShape(10.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(GlassTheme.colors.surfaceVariant.copy(alpha = 0.45f))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            GText(
                text = langLabel,
                style = GlassTheme.type.labelSmall.copy(fontFamily = OffconFonts.mono),
                color = GlassTheme.colors.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (copyHovered) GlassTheme.colors.surface.copy(alpha = 0.8f) else Color.Transparent)
                    .hoverable(copyInteraction)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(interactionSource = copyInteraction, indication = null) {
                        clipboard.setText(AnnotatedString(block.code))
                        copied = true
                    }
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                GIcon(
                    imageVector = if (copied) GIcons.Check else GIcons.ContentCopy,
                    contentDescription = SharedI18n.get(if (copied) SharedTextKey.COPIED else SharedTextKey.COPY),
                    tint = if (copied) GlassTheme.colors.primary else GlassTheme.colors.onSurfaceVariant,
                    modifier = Modifier.size(13.dp)
                )
                GText(
                    text = SharedI18n.get(if (copied) SharedTextKey.COPIED else SharedTextKey.COPY),
                    style = GlassTheme.type.labelSmall,
                    color = if (copied) GlassTheme.colors.primary else GlassTheme.colors.onSurfaceVariant
                )
            }
        }
        @Suppress("DEPRECATION")
        ClickableText(
            text = highlightedCode(block.code, block.language, color),
            style = codeStyle.copy(color = color),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(12.dp),
            onClick = {}
        )
    }
}

internal fun highlightedCode(code: String, language: String?, base: Color): AnnotatedString =
    buildAnnotatedString {
        append(code)
        val palette = mapOf(
            HighlightKind.KEYWORD to Color(0xFFC586C0),
            HighlightKind.STRING to Color(0xFFCE9178),
            HighlightKind.NUMBER to Color(0xFFB5CEA8),
            HighlightKind.COMMENT to Color(0xFF6A9955),
            HighlightKind.TYPE to Color(0xFF4EC9B0),
            HighlightKind.BOOLEAN to Color(0xFF569CD6)
        )
        CodeSyntaxHighlighter.highlight(code, language).forEach { span ->
            addStyle(SpanStyle(color = palette[span.kind] ?: base), span.start, span.end)
        }
    }
