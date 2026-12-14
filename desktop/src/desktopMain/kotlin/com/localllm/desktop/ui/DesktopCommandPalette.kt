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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import com.localllm.android.model.LlmModel
import com.localllm.android.ui.glass.GIcon
import com.localllm.android.ui.glass.GIcons
import com.localllm.android.ui.glass.GText
import com.localllm.android.ui.glass.GlassTheme
import com.localllm.desktop.i18n.DesktopStrings
import com.localllm.desktop.state.DesktopUiState

/** `Ctrl+K` Command Palette overlay: instant search over actions, models, themes, and conversations. */
@Composable
fun DesktopCommandPaletteModal(
    state: DesktopUiState,
    strings: DesktopStrings.Strings,
    onDismiss: () -> Unit,
    onNewChat: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onSelectModel: (LlmModel) -> Unit,
    onToggleTheme: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDesignSheet: () -> Unit = {}
) {
    var query by remember { mutableStateOf("") }
    data class PaletteItem(val title: String, val subtitle: String, val action: () -> Unit)

    val allItems = remember(state.conversations, state.discoveredModels, strings) {
        buildList {
            add(PaletteItem(strings.newChat, "Ctrl+N") { onNewChat(); onDismiss() })
            add(PaletteItem(strings.settings, "Ctrl+,") { onOpenSettings(); onDismiss() })
            add(PaletteItem(strings.designSheetTitle, strings.seaGlassPalette) { onOpenDesignSheet(); onDismiss() })
            add(PaletteItem("${strings.themeMode}: ${if (state.prefs.settings.darkModePreference == "dark") strings.light else strings.dark}", "Toggle theme") { onToggleTheme(); onDismiss() })
            state.discoveredModels.forEach { d ->
                add(PaletteItem("Model: ${d.model.name}", d.source) { onSelectModel(d.model); onDismiss() })
            }
            state.conversations.forEach { c ->
                add(PaletteItem("Chat: ${c.title}", "Conversation") { onSelectConversation(c.id); onDismiss() })
            }
        }
    }
    val filtered = remember(allItems, query) {
        val q = query.trim()
        if (q.isEmpty()) allItems.take(10)
        else allItems.filter { it.title.contains(q, ignoreCase = true) || it.subtitle.contains(q, ignoreCase = true) }.take(10)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .padding(top = 86.dp)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(GlassTheme.colors.surface)
                .border(1.dp, GlassTheme.colors.outline, RoundedCornerShape(16.dp))
                .clickable(enabled = false) {}
                .padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                GIcon(GIcons.Search, contentDescription = null, tint = GlassTheme.colors.primary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        GText(strings.commandPaletteHint, style = GlassTheme.type.bodyMedium, color = GlassTheme.colors.onSurfaceVariant)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = GlassTheme.type.bodyMedium.copy(color = GlassTheme.colors.onSurface),
                        cursorBrush = SolidColor(GlassTheme.colors.primary),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                GText("Esc", style = GlassTheme.type.labelSmall, color = GlassTheme.colors.onSurfaceVariant)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(GlassTheme.colors.outline.copy(alpha = 0.35f)))
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                filtered.forEach { item ->
                    val interaction = remember { MutableInteractionSource() }
                    val hovered by interaction.collectIsHoveredAsState()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (hovered) GlassTheme.colors.surfaceVariant else Color.Transparent)
                            .hoverable(interaction)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(interactionSource = interaction, indication = null, onClick = item.action)
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GText(item.title, style = GlassTheme.type.bodySmall, color = GlassTheme.colors.onSurface)
                        GText(item.subtitle, style = GlassTheme.type.labelSmall, color = GlassTheme.colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
