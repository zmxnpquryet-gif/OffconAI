package com.localllm.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localllm.android.ui.glass.GText
import com.localllm.android.ui.glass.GlassTheme
import com.localllm.desktop.i18n.DesktopStrings
import com.localllm.desktop.state.DesktopDestination
import com.localllm.desktop.state.DesktopUiState

@Composable
internal fun DesktopTopHeaderBar(
    state: DesktopUiState,
    strings: DesktopStrings.Strings,
    onToggleSidebar: () -> Unit,
    onOpenModels: () -> Unit,
    onUnloadModel: () -> Unit,
    onOpenCommandPalette: () -> Unit,
    onToggleInspector: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .background(GlassTheme.colors.background)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GhostHeaderButton(label = strings.sidebarLabel, active = state.sidebarVisible, onClick = onToggleSidebar)
            val title = when (state.destination) {
                DesktopDestination.MODELS -> strings.modelsTitle
                DesktopDestination.CHAT -> state.conversations.firstOrNull { it.id == state.activeConversationId }?.title ?: strings.appTitle
            }
            GText(text = title, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = GlassTheme.colors.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val pillInteraction = remember { MutableInteractionSource() }
            val pillHover by pillInteraction.collectIsHoveredAsState()
            Row(
                modifier = Modifier
                    .height(28.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (pillHover) GlassTheme.colors.surfaceVariant else GlassTheme.colors.surface)
                    .border(1.dp, GlassTheme.colors.outline.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                    .hoverable(pillInteraction)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(interactionSource = pillInteraction, indication = null, onClick = onOpenModels)
                    .padding(horizontal = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                state.isModelLoaded -> Color(0xFF10B981)
                                state.isModelLoading -> Color(0xFFF59E0B)
                                else -> GlassTheme.colors.onSurfaceVariant
                            }
                        )
                )
                GText(
                    text = state.activeModel?.name ?: strings.noModelLoaded,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = GlassTheme.colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                state.activeModel?.quantization?.let { q ->
                    GText(q, fontSize = 10.5.sp, color = GlassTheme.colors.onSurfaceVariant)
                }
            }

            if (state.isModelLoaded) {
                GhostHeaderButton(label = strings.unloadModel, active = false, onClick = onUnloadModel)
            }
            GhostHeaderButton(label = "Ctrl+K", active = false, onClick = onOpenCommandPalette)
            if (state.destination == DesktopDestination.CHAT) {
                GhostHeaderButton(label = strings.inspectorLabel, active = state.inspectorOpen, onClick = onToggleInspector)
            }
        }
    }
}

@Composable
private fun GhostHeaderButton(label: String, active: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .height(28.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(
                when {
                    active -> GlassTheme.colors.surfaceVariant
                    hovered -> GlassTheme.colors.surfaceVariant.copy(alpha = 0.65f)
                    else -> Color.Transparent
                }
            )
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        GText(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
            color = if (active) GlassTheme.colors.onSurface else GlassTheme.colors.onSurfaceVariant
        )
    }
}
