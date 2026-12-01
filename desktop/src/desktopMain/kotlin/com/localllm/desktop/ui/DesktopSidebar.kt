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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localllm.android.model.Conversation
import com.localllm.android.ui.glass.GButton
import com.localllm.android.ui.glass.GIcon
import com.localllm.android.ui.glass.GIcons
import com.localllm.android.ui.glass.GText
import com.localllm.android.ui.glass.GlassTheme
import com.localllm.android.ui.glass.OffconMark
import com.localllm.desktop.i18n.DesktopStrings
import com.localllm.desktop.state.DesktopUiState
import java.io.File

/**
 * 248dp collapsible left sidebar.
 * Strictly holds only: New Chat + search, persistent conversation rows (38dp with hover rename/delete),
 * Local RAG watched folder summary, and bottom Model/VRAM status pill + Settings trigger.
 * Never exposes engine/port/binary/GPU/MCP/sampling sliders here.
 */
@Composable
fun DesktopSidebar(
    state: DesktopUiState,
    strings: DesktopStrings.Strings,
    onNewChat: () -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectConversation: (String) -> Unit,
    onRequestRename: (Conversation) -> Unit,
    onRequestDelete: (Conversation) -> Unit,
    onAddWatchedFolder: (File) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenInspectorModel: () -> Unit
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
        // Brand + New Chat (Ctrl+N)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OffconMark(modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(8.dp))
                GText(
                    text = strings.appTitle,
                    style = GlassTheme.type.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = GlassTheme.colors.onSurface
                )
            }
            GText(
                text = "Ctrl+B",
                style = GlassTheme.type.labelSmall,
                color = GlassTheme.colors.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        val newChatInteraction = remember { MutableInteractionSource() }
        val newChatHover by newChatInteraction.collectIsHoveredAsState()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(GlassTheme.colors.primary.copy(alpha = if (newChatHover) 0.9f else 1f))
                .hoverable(newChatInteraction)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(interactionSource = newChatInteraction, indication = null, onClick = onNewChat)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GIcon(GIcons.Add, contentDescription = null, tint = GlassTheme.colors.onPrimary, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(6.dp))
            GText(strings.newChat, style = GlassTheme.type.labelMedium, color = GlassTheme.colors.onPrimary)
            Spacer(modifier = Modifier.weight(1f))
            GText("Ctrl+N", fontSize = 10.sp, color = GlassTheme.colors.onPrimary.copy(alpha = 0.78f))
        }

        Spacer(modifier = Modifier.height(10.dp))
        // Compact search input
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(GlassTheme.colors.surfaceVariant.copy(alpha = 0.65f))
                .border(1.dp, GlassTheme.colors.outline.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GIcon(GIcons.Search, contentDescription = null, tint = GlassTheme.colors.onSurfaceVariant, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (state.searchQuery.isEmpty()) {
                    GText(strings.searchChats, style = GlassTheme.type.bodySmall, color = GlassTheme.colors.onSurfaceVariant)
                }
                BasicTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchChange,
                    singleLine = true,
                    textStyle = GlassTheme.type.bodySmall.copy(color = GlassTheme.colors.onSurface),
                    cursorBrush = SolidColor(GlassTheme.colors.primary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        GText(
            text = strings.conversations,
            style = GlassTheme.type.labelSmall,
            color = GlassTheme.colors.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
        )

        // Persistent multi-conversation list (38dp rows with hover rename/delete)
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            items(filtered, key = { it.id }) { conv ->
                ConversationSidebarRow(
                    conversation = conv,
                    selected = conv.id == state.activeConversationId,
                    onClick = { onSelectConversation(conv.id) },
                    onRename = { onRequestRename(conv) },
                    onDelete = { onRequestDelete(conv) }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(GlassTheme.colors.outline.copy(alpha = 0.35f)))
        Spacer(modifier = Modifier.height(10.dp))

        // Local RAG Workspace folders section
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            GText(strings.ragWorkspace, style = GlassTheme.type.labelSmall, color = GlassTheme.colors.onSurfaceVariant)
            val addInteraction = remember { MutableInteractionSource() }
            val addHover by addInteraction.collectIsHoveredAsState()
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (addHover) GlassTheme.colors.surfaceVariant else Color.Transparent)
                    .hoverable(addInteraction)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(interactionSource = addInteraction, indication = null) {
                        NativeFilePicker.pickFile(strings.addFolder, directoriesOnly = true)?.let(onAddWatchedFolder)
                    }
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GIcon(GIcons.Add, contentDescription = strings.addFolder, tint = GlassTheme.colors.primary, modifier = Modifier.size(13.dp))
                Spacer(modifier = Modifier.width(3.dp))
                GText(strings.addFolder, fontSize = 11.sp, color = GlassTheme.colors.primary)
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        if (state.watchedFolders.isEmpty()) {
            GText(
                text = strings.noFoldersWatched,
                style = GlassTheme.type.labelSmall,
                color = GlassTheme.colors.onSurfaceVariant.copy(alpha = 0.75f),
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
        } else {
            state.watchedFolders.take(3).forEach { folder ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GIcon(GIcons.Description, contentDescription = null, tint = GlassTheme.colors.primary, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        GText(
                            text = File(folder.path).name.ifBlank { folder.path },
                            style = GlassTheme.type.labelSmall,
                            color = GlassTheme.colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        GText(
                            text = strings.filesIndexed(folder.fileCount, folder.chunkCount),
                            fontSize = 10.sp,
                            color = GlassTheme.colors.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(GlassTheme.colors.outline.copy(alpha = 0.35f)))
        Spacer(modifier = Modifier.height(10.dp))

        // Bottom: Current model / VRAM status pill + Settings button (Ctrl+,)
        val pillInteraction = remember { MutableInteractionSource() }
        val pillHovered by pillInteraction.collectIsHoveredAsState()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(if (pillHovered) GlassTheme.colors.surfaceVariant else GlassTheme.colors.surfaceVariant.copy(alpha = 0.55f))
                .border(1.dp, GlassTheme.colors.outline.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                .hoverable(pillInteraction)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(interactionSource = pillInteraction, indication = null, onClick = onOpenInspectorModel)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (state.activeModel != null) Color(0xFF10B981) else GlassTheme.colors.onSurfaceVariant)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                GText(
                    text = state.activeModel?.name ?: strings.noModelLoaded,
                    style = GlassTheme.type.labelMedium,
                    color = GlassTheme.colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                GText(
                    text = if (state.hardware.vramGb > 0) "${state.hardware.gpuName} · ${state.hardware.vramGb}GB VRAM"
                    else "${state.hardware.cpuCores}C CPU · ${state.hardware.totalRamGb}GB RAM",
                    fontSize = 10.sp,
                    color = GlassTheme.colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        val settingsInteraction = remember { MutableInteractionSource() }
        val settingsHovered by settingsInteraction.collectIsHoveredAsState()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(if (settingsHovered) GlassTheme.colors.surfaceVariant else Color.Transparent)
                .hoverable(settingsInteraction)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(interactionSource = settingsInteraction, indication = null, onClick = onOpenSettings)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GIcon(GIcons.Settings, contentDescription = null, tint = GlassTheme.colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(8.dp))
            GText(strings.settings, style = GlassTheme.type.labelMedium, color = GlassTheme.colors.onSurface)
            Spacer(modifier = Modifier.weight(1f))
            GText("Ctrl+,", fontSize = 10.sp, color = GlassTheme.colors.onSurfaceVariant)
        }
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(
                when {
                    selected -> GlassTheme.colors.primary.copy(alpha = 0.16f)
                    hovered -> GlassTheme.colors.surfaceVariant.copy(alpha = 0.7f)
                    else -> Color.Transparent
                }
            )
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GText(
            text = conversation.title.ifBlank { "Untitled" },
            style = GlassTheme.type.bodySmall,
            color = if (selected) GlassTheme.colors.primary else GlassTheme.colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (hovered || selected) {
            SmallHoverIcon(GIcons.Edit, onClick = onRename)
            Spacer(modifier = Modifier.width(2.dp))
            SmallHoverIcon(GIcons.Delete, tint = GlassTheme.colors.error, onClick = onDelete)
        }
    }
}

@Composable
private fun SmallHoverIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color = GlassTheme.colors.onSurfaceVariant,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (hovered) GlassTheme.colors.surface else Color.Transparent)
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        GIcon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
    }
}
