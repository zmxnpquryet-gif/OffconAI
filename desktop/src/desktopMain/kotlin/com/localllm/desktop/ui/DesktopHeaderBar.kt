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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.localllm.android.ui.glass.GIcon
import com.localllm.android.ui.glass.GIcons
import com.localllm.android.ui.glass.GText
import com.localllm.android.ui.glass.GlassTheme
import com.localllm.android.ui.glass.LocalSeaGlassMode
import com.localllm.android.ui.glass.SeaGlassPreset
import com.localllm.android.ui.glass.SeaGlassRole
import com.localllm.android.ui.glass.adaptiveGlassSurface
import com.localllm.android.ui.glass.pressScale
import com.localllm.android.ui.glass.seaGlassPalette
import com.localllm.android.ui.glass.seaGlassStyle
import com.localllm.desktop.engine.ApiEndpointFormat
import com.localllm.desktop.engine.DesktopEngineKind
import com.localllm.desktop.engine.EngineConnectionMode
import com.localllm.desktop.engine.EngineInstallOrigin
import com.localllm.desktop.i18n.DesktopStrings
import com.localllm.desktop.state.DesktopDestination
import com.localllm.desktop.state.DesktopUiState

/**
 * Restrained top header bar with 1-click Multi-Engine / 5-Endpoint Switcher,
 * live Model Switcher + Eject, Command Palette, and Inspector toggle.
 */
@Composable
internal fun DesktopTopHeaderBar(
    state: DesktopUiState,
    strings: DesktopStrings.Strings,
    onToggleSidebar: () -> Unit,
    onSwitchEngine: (DesktopEngineKind) -> Unit,
    onSelectEndpointFormat: (ApiEndpointFormat) -> Unit,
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
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Measure the action buttons first. Long chat and model names share the remaining width.
        Row(
            modifier = Modifier.weight(2f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GhostHeaderButton(label = strings.sidebarLabel, active = state.sidebarVisible, onClick = onToggleSidebar)
            val title = when (state.destination) {
                DesktopDestination.MODELS -> strings.modelsTitle
                DesktopDestination.DESIGN_SHEET -> strings.designSheetTitle
                DesktopDestination.CHAT -> state.conversations.firstOrNull { it.id == state.activeConversationId }?.title ?: strings.appTitle
            }
            GText(text = title, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = GlassTheme.colors.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        Row(
            modifier = Modifier.weight(3f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)
        ) {
            // 1-click Engine / Endpoint Preset Switcher
            TopEngineSwitcher(
                state = state,
                onSwitchEngine = onSwitchEngine,
                onSelectEndpointFormat = onSelectEndpointFormat
            )

            // Active Model pill (opens Model Manager)
            val pillInteraction = remember { MutableInteractionSource() }
            val pillHover by pillInteraction.collectIsHoveredAsState()
            val isSeaGlass = LocalSeaGlassMode.current
            val modelPillTone = seaGlassPalette(
                when {
                    state.isModelLoaded -> SeaGlassRole.Secondary
                    state.isModelLoading -> SeaGlassRole.Warm
                    else -> SeaGlassRole.Neutral
                }
            )
            Row(
                modifier = Modifier
                    .height(28.dp)
                    .pressScale(pillInteraction, pressedScale = 0.96f)
                    .adaptiveGlassSurface(
                        cornerRadius = if (isSeaGlass) 999.dp else 6.dp,
                        fallbackBackground = if (pillHover) GlassTheme.colors.surfaceVariant else GlassTheme.colors.surface,
                        fallbackBorderColor = GlassTheme.colors.outline.copy(alpha = 0.6f),
                        seaGlassTone = modelPillTone,
                        seaGlassStyle = seaGlassStyle(SeaGlassPreset.DesktopControl)
                    )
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
                    text = when {
                        state.isModelLoading && state.activeModel != null -> "${state.activeModel.name} · ${strings.loadingBadge}"
                        state.activeModel != null -> state.activeModel.name
                        else -> strings.noModelLoaded
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isSeaGlass) modelPillTone.ink else GlassTheme.colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                state.activeModel?.quantization?.takeIf { it.isNotBlank() }?.let { q ->
                    GText(
                        q,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (isSeaGlass) modelPillTone.ink.copy(alpha = 0.72f) else GlassTheme.colors.onSurfaceVariant
                    )
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
private fun TopEngineSwitcher(
    state: DesktopUiState,
    onSwitchEngine: (DesktopEngineKind) -> Unit,
    onSelectEndpointFormat: (ApiEndpointFormat) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val currentLabel = when (state.prefs.connectionMode) {
        EngineConnectionMode.MANAGED -> state.prefs.activeEngine.label
        EngineConnectionMode.EXTERNAL_ENDPOINT -> "API · ${state.prefs.endpointFormat.label}"
    }

    Box {
        val isSeaGlass = LocalSeaGlassMode.current
        val switcherTone = seaGlassPalette(SeaGlassRole.Warm)
        Row(
            modifier = Modifier
                .height(28.dp)
                .pressScale(interaction, pressedScale = 0.96f)
                .adaptiveGlassSurface(
                    cornerRadius = if (isSeaGlass) 999.dp else 6.dp,
                    fallbackBackground = if (hovered || expanded) GlassTheme.colors.surfaceVariant else GlassTheme.colors.surface,
                    fallbackBorderColor = GlassTheme.colors.outline.copy(alpha = 0.6f),
                    seaGlassTone = switcherTone,
                    seaGlassStyle = seaGlassStyle(SeaGlassPreset.DesktopControl)
                )
                .hoverable(interaction)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(interactionSource = interaction, indication = null) { expanded = !expanded }
                .padding(horizontal = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            GText(
                currentLabel,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = if (isSeaGlass) switcherTone.ink else GlassTheme.colors.onSurface
            )
            GIcon(
                GIcons.ArrowDown,
                contentDescription = null,
                tint = if (isSeaGlass) switcherTone.ink.copy(alpha = 0.75f) else GlassTheme.colors.onSurfaceVariant,
                modifier = Modifier.size(12.dp)
            )
        }

        if (expanded) {
            Popup(
                alignment = Alignment.TopEnd,
                offset = IntOffset(0, 34),
                onDismissRequest = { expanded = false },
                properties = PopupProperties(focusable = true)
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(min = 230.dp, max = 270.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(GlassTheme.colors.surface)
                        .border(1.dp, GlassTheme.colors.outline.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    GText("로컬 엔진 (4종)", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = GlassTheme.colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                    DesktopEngineKind.entries.forEach { kind ->
                        val selected = state.prefs.connectionMode == EngineConnectionMode.MANAGED && state.prefs.activeEngine == kind
                        val info = state.detectedEngines[kind]
                        val meta = when (info?.origin) {
                            EngineInstallOrigin.BUNDLED -> "내장됨"
                            EngineInstallOrigin.MANAGED -> "설치됨"
                            EngineInstallOrigin.SYSTEM, EngineInstallOrigin.CUSTOM -> "감지됨"
                            else -> "미설치"
                        }
                        SwitcherRow(
                            label = kind.label,
                            meta = meta,
                            selected = selected,
                            onClick = { expanded = false; onSwitchEngine(kind) }
                        )
                    }
                    DesktopDivider(modifier = Modifier.padding(vertical = 4.dp))
                    GText("API 엔드포인트 (6종)", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = GlassTheme.colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                    ApiEndpointFormat.entries.forEach { fmt ->
                        val selected = state.prefs.connectionMode == EngineConnectionMode.EXTERNAL_ENDPOINT && state.prefs.endpointFormat == fmt
                        SwitcherRow(
                            label = fmt.label,
                            meta = fmt.chatPath,
                            selected = selected,
                            onClick = { expanded = false; onSelectEndpointFormat(fmt) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SwitcherRow(label: String, meta: String, selected: Boolean, onClick: () -> Unit) {
    val inter = remember { MutableInteractionSource() }
    val hov by inter.collectIsHoveredAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(inter, pressedScale = 0.985f)
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected || hov) GlassTheme.colors.surfaceVariant else Color.Transparent)
            .hoverable(inter)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = inter, indication = null, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        GText(label, fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, color = GlassTheme.colors.onSurface)
        GText(meta, fontSize = 10.5.sp, color = GlassTheme.colors.onSurfaceVariant)
    }
}

@Composable
private fun GhostHeaderButton(label: String, active: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val isSeaGlass = LocalSeaGlassMode.current
    val activeTone = seaGlassPalette(SeaGlassRole.Tertiary)
    Box(
        modifier = Modifier
            .height(28.dp)
            .pressScale(interaction, pressedScale = 0.96f)
            .then(
                if (isSeaGlass && active) {
                    Modifier.adaptiveGlassSurface(
                        cornerRadius = 999.dp,
                        fallbackBackground = GlassTheme.colors.surfaceVariant,
                        seaGlassTone = activeTone,
                        seaGlassStyle = seaGlassStyle(SeaGlassPreset.Subtle)
                    )
                } else {
                    Modifier
                        .clip(RoundedCornerShape(if (isSeaGlass) 999.dp else 6.dp))
                        .background(
                            when {
                                active -> GlassTheme.colors.surfaceVariant
                                hovered -> GlassTheme.colors.surfaceVariant.copy(alpha = 0.65f)
                                else -> Color.Transparent
                            }
                        )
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
            color = when {
                isSeaGlass && active -> activeTone.ink
                active -> GlassTheme.colors.onSurface
                else -> GlassTheme.colors.onSurfaceVariant
            }
        )
    }
}
