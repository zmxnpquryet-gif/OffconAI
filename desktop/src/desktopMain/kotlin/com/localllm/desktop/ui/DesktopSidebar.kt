package com.localllm.desktop.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localllm.android.model.Conversation
import com.localllm.android.ui.glass.GIcon
import com.localllm.android.ui.glass.GIcons
import com.localllm.android.ui.glass.GText
import com.localllm.android.ui.glass.GlassTheme
import com.localllm.android.ui.glass.LocalSeaGlassMode
import com.localllm.android.ui.glass.OffconMark
import com.localllm.android.ui.glass.SeaGlassPreset
import com.localllm.android.ui.glass.SeaGlassRole
import com.localllm.android.ui.glass.adaptiveGlassSurface
import com.localllm.android.ui.glass.pressScale
import com.localllm.android.ui.glass.seaGlassPalette
import com.localllm.android.ui.glass.seaGlassStyle
import com.localllm.desktop.i18n.DesktopStrings
import com.localllm.desktop.state.DesktopDestination
import com.localllm.desktop.state.DesktopUiState
import java.io.File

/**
 * 248dp restrained left sidebar:
 *  - Brand + New Chat (`Ctrl+N`) + Models nav (`Ctrl+M`) + search
 *  - Persistent conversation list (36dp rows, hover rename/delete)
 *  - Local RAG watched folders summary
 *  - Bottom active model/VRAM status row + Settings (`Ctrl+,`)
 */
@Composable
fun DesktopSidebar(
    state: DesktopUiState,
    strings: DesktopStrings.Strings,
    onNewChat: () -> Unit,
    onNavigate: (DesktopDestination) -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectConversation: (String) -> Unit,
    onRequestRename: (Conversation) -> Unit,
    onRequestDelete: (Conversation) -> Unit,
    onAddWatchedFolder: (File) -> Unit,
    onOpenSettings: () -> Unit
) {
    val filtered = remember(state.conversations, state.searchQuery) {
        val q = state.searchQuery.trim()
        if (q.isEmpty()) state.conversations
        else state.conversations.filter { it.title.contains(q, ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .width(248.dp)
            .fillMaxHeight()
            .background(GlassTheme.colors.surface)
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OffconMark(modifier = Modifier.size(20.dp), markColor = GlassTheme.colors.onSurface)
                Spacer(modifier = Modifier.width(8.dp))
                GText(strings.appTitle, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = GlassTheme.colors.onSurface)
            }
            GText("Ctrl+B", fontSize = 10.5.sp, color = GlassTheme.colors.onSurfaceVariant)
        }

        Spacer(modifier = Modifier.height(10.dp))
        DesktopPrimaryButton(onClick = onNewChat, modifier = Modifier.fillMaxWidth()) {
            GIcon(GIcons.Add, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(6.dp))
            GText(strings.newChat, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
            Spacer(modifier = Modifier.weight(1f))
            GText("Ctrl+N", fontSize = 10.sp)
        }

        Spacer(modifier = Modifier.height(8.dp))
        SidebarNavButton(
            label = strings.navModels,
            shortcut = "${state.discoveredModels.size}",
            icon = GIcons.Layers,
            selected = state.destination == DesktopDestination.MODELS,
            onClick = { onNavigate(DesktopDestination.MODELS) }
        )

        Spacer(modifier = Modifier.height(8.dp))
        DesktopInputField(
            value = state.searchQuery,
            onValueChange = onSearchChange,
            placeholder = strings.searchChats,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))
        GText(
            text = strings.conversations,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = GlassTheme.colors.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
        )

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            items(filtered, key = { it.id }) { conv ->
                ConversationSidebarRow(
                    conversation = conv,
                    selected = state.destination == DesktopDestination.CHAT && conv.id == state.activeConversationId,
                    onClick = { onSelectConversation(conv.id) },
                    onRename = { onRequestRename(conv) },
                    onDelete = { onRequestDelete(conv) }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        DesktopDivider()
        Spacer(modifier = Modifier.height(8.dp))

        // Local RAG Folders
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            GText(strings.ragWorkspace, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = GlassTheme.colors.onSurfaceVariant)
            val addInteraction = remember { MutableInteractionSource() }
            val addHover by addInteraction.collectIsHoveredAsState()
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (addHover) GlassTheme.colors.surfaceVariant else Color.Transparent)
                    .hoverable(addInteraction)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(interactionSource = addInteraction, indication = null) {
                        NativeFilePicker.pickFile(strings.addFolder, directoriesOnly = true)?.let(onAddWatchedFolder)
                    }
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                GText("+ ${strings.addFolder}", fontSize = 11.sp, color = GlassTheme.colors.onSurface)
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        if (state.watchedFolders.isEmpty()) {
            GText(
                text = strings.noFoldersWatched,
                fontSize = 11.5.sp,
                color = GlassTheme.colors.onSurfaceVariant.copy(alpha = 0.75f),
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
        } else {
            state.watchedFolders.take(3).forEach { folder ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GIcon(GIcons.Description, contentDescription = null, tint = GlassTheme.colors.onSurfaceVariant, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        GText(File(folder.path).name.ifBlank { folder.path }, fontSize = 11.5.sp, color = GlassTheme.colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        GText(strings.filesIndexed(folder.fileCount, folder.chunkCount), fontSize = 10.5.sp, color = GlassTheme.colors.onSurfaceVariant)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        DesktopDivider()
        Spacer(modifier = Modifier.height(8.dp))

        // Bottom active model / hardware readout (clicks to Model Manager)
        val modelInteraction = remember { MutableInteractionSource() }
        val modelHover by modelInteraction.collectIsHoveredAsState()
        val isSeaGlass = LocalSeaGlassMode.current
        val modelCardTone = seaGlassPalette(
            if (state.isModelLoaded) SeaGlassRole.Secondary else SeaGlassRole.Warm
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pressScale(modelInteraction, pressedScale = 0.985f)
                .adaptiveGlassSurface(
                    cornerRadius = if (isSeaGlass) 14.dp else 8.dp,
                    fallbackBackground = if (modelHover) GlassTheme.colors.surfaceVariant else GlassTheme.colors.background.copy(alpha = 0.55f),
                    fallbackBorderColor = GlassTheme.colors.outline.copy(alpha = 0.55f),
                    seaGlassTone = modelCardTone,
                    seaGlassStyle = seaGlassStyle(SeaGlassPreset.DesktopControl)
                )
                .hoverable(modelInteraction)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(interactionSource = modelInteraction, indication = null) { onNavigate(DesktopDestination.MODELS) }
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (state.isModelLoaded) Color(0xFF10B981) else if (state.activeModel != null) Color(0xFFF59E0B) else GlassTheme.colors.onSurfaceVariant)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                GText(
                    text = state.activeModel?.name ?: strings.noModelLoaded,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isSeaGlass) modelCardTone.ink else GlassTheme.colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                GText(
                    text = state.hardware.summaryLine,
                    fontSize = 10.5.sp,
                    color = if (isSeaGlass) modelCardTone.ink.copy(alpha = 0.75f) else GlassTheme.colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        SidebarNavButton(
            label = strings.settings,
            shortcut = "Ctrl+,",
            icon = GIcons.Settings,
            selected = state.showSettingsModal,
            onClick = onOpenSettings
        )
    }
}

@Composable
private fun SidebarNavButton(label: String, shortcut: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val bg by animateColorAsState(
        targetValue = when {
            selected -> GlassTheme.colors.surfaceVariant
            hovered -> GlassTheme.colors.surfaceVariant.copy(alpha = 0.55f)
            else -> Color.Transparent
        },
        animationSpec = tween(120)
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .pressScale(interaction, pressedScale = 0.985f)
            .clip(RoundedCornerShape(7.dp))
            .background(bg)
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GIcon(icon, contentDescription = null, tint = if (selected) GlassTheme.colors.onSurface else GlassTheme.colors.onSurfaceVariant, modifier = Modifier.size(15.dp))
        Spacer(modifier = Modifier.width(8.dp))
        GText(label, fontSize = 12.5.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, color = GlassTheme.colors.onSurface)
        Spacer(modifier = Modifier.weight(1f))
        GText(shortcut, fontSize = 10.5.sp, color = GlassTheme.colors.onSurfaceVariant)
    }
}

@Composable
private fun ConversationSidebarRow(
    conversation: Conversation,
    selected: Boolean,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val isSeaGlass = LocalSeaGlassMode.current
    val rowBg by animateColorAsState(
        when {
            selected -> GlassTheme.colors.surfaceVariant
            hovered -> GlassTheme.colors.surfaceVariant.copy(alpha = 0.55f)
            else -> Color.Transparent
        },
        animationSpec = tween(120)
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .pressScale(interaction, pressedScale = 0.985f)
            .then(
                if (isSeaGlass && selected) {
                    Modifier.adaptiveGlassSurface(
                        cornerRadius = 10.dp,
                        fallbackBackground = rowBg,
                        seaGlassTone = seaGlassPalette(SeaGlassRole.Tertiary),
                        seaGlassStyle = seaGlassStyle(SeaGlassPreset.Subtle)
                    )
                } else {
                    Modifier.clip(RoundedCornerShape(7.dp)).background(rowBg)
                }
            )
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GText(
            text = conversation.title.ifBlank { "Untitled" },
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) GlassTheme.colors.onSurface else GlassTheme.colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (hovered || selected) {
            SmallRowIcon(GIcons.Edit, onClick = onRename)
            Spacer(modifier = Modifier.width(2.dp))
            SmallRowIcon(GIcons.Delete, tint = GlassTheme.colors.error, onClick = onDelete)
        }
    }
}

@Composable
private fun SmallRowIcon(icon: ImageVector, tint: Color = GlassTheme.colors.onSurfaceVariant, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(if (hovered) GlassTheme.colors.background else Color.Transparent)
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        GIcon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(12.dp))
    }
}
