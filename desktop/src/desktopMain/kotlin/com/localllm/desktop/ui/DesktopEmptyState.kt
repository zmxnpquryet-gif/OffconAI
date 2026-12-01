package com.localllm.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.localllm.android.ui.glass.GText
import com.localllm.android.ui.glass.GlassTheme
import com.localllm.android.ui.glass.OffconMark
import com.localllm.desktop.i18n.DesktopStrings
import com.localllm.desktop.state.DesktopUiState

@Composable
internal fun DesktopEmptyState(
    state: DesktopUiState,
    strings: DesktopStrings.Strings,
    onPickPrompt: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        OffconMark(modifier = Modifier.size(52.dp))
        Spacer(modifier = Modifier.height(16.dp))
        GText(
            text = strings.emptyTitle,
            style = GlassTheme.type.headlineMedium,
            color = GlassTheme.colors.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        GText(
            text = strings.emptySubtitle,
            style = GlassTheme.type.bodyMedium,
            color = GlassTheme.colors.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(GlassTheme.colors.surface)
                .border(1.dp, GlassTheme.colors.outline, RoundedCornerShape(999.dp))
                .padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (state.activeModel != null) Color(0xFF10B981) else GlassTheme.colors.primary)
            )
            GText(
                text = "${state.activeModel?.name ?: strings.noModelLoaded} · ${state.hardware.summaryLine}",
                style = GlassTheme.type.labelMedium,
                color = GlassTheme.colors.onSurface
            )
        }

        Spacer(modifier = Modifier.height(28.dp))
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            strings.quickPrompts.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { (title, prompt) ->
                        QuickPromptCard(
                            title = title,
                            prompt = prompt,
                            onClick = { onPickPrompt(prompt) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickPromptCard(
    title: String,
    prompt: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (hovered) GlassTheme.colors.surfaceVariant else GlassTheme.colors.surface)
            .border(
                1.dp,
                if (hovered) GlassTheme.colors.primary.copy(alpha = 0.55f) else GlassTheme.colors.outline,
                RoundedCornerShape(14.dp)
            )
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(14.dp)
    ) {
        GText(text = title, style = GlassTheme.type.labelLarge, color = GlassTheme.colors.onSurface)
        Spacer(modifier = Modifier.height(4.dp))
        GText(
            text = prompt,
            style = GlassTheme.type.bodySmall,
            color = GlassTheme.colors.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
