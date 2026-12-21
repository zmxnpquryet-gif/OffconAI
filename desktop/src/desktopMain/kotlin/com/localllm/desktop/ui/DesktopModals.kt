package com.localllm.desktop.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localllm.android.ui.glass.GIcon
import com.localllm.android.ui.glass.GIcons
import com.localllm.android.ui.glass.GSwitch
import com.localllm.android.ui.glass.GText
import com.localllm.android.ui.glass.GlassTheme
import com.localllm.android.ui.glass.pressScale
import com.localllm.desktop.engine.ApiEndpointFormat
import com.localllm.desktop.engine.DesktopEngineKind
import com.localllm.desktop.engine.EngineConnectionMode
import com.localllm.desktop.i18n.DesktopStrings
import com.localllm.desktop.state.DesktopPreferences
import com.localllm.desktop.state.DesktopUiState
import com.localllm.shared.core.SharedLanguage
import com.localllm.shared.ui.OffconFonts

enum class SettingsTab { APPEARANCE, ENGINE, MCP, API_P2P }

/**
 * High-readability split-pane Desktop Settings Dialog (`Ctrl+,`).
 * Left navigation rail (196dp) + structured right pane with elevated cards, crisp dividers,
 * recessed high-contrast inputs, and zero mixed-language strings.
 */
@Composable
fun DesktopSettingsModal(
    state: DesktopUiState,
    strings: DesktopStrings.Strings,
    onDismiss: () -> Unit,
    onUpdatePrefs: ((DesktopPreferences) -> DesktopPreferences) -> Unit,
    onSwitchEngine: (DesktopEngineKind) -> Unit = {},
    onInstallEngine: (DesktopEngineKind) -> Unit = {},
    onSwitchConnectionMode: (EngineConnectionMode) -> Unit = {},
    onSelectEndpointFormat: (ApiEndpointFormat) -> Unit = {},
    onProbeEndpoint: () -> Unit = {},
    onSelectExternalModel: (String) -> Unit = {},
    onToggleStdioMcp: () -> Unit,
    onToggleRemoteMcp: () -> Unit = {},
    onSetLocalApi: (Boolean) -> Unit,
    onSetLanP2p: (Boolean) -> Unit,
    initialTab: SettingsTab = SettingsTab.APPEARANCE,
    onOpenDesignSheet: () -> Unit = {}
) {
    var activeTab by remember { mutableStateOf(initialTab) }
    var showToken by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .width(820.dp)
                .height(580.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(GlassTheme.colors.surface)
                .border(1.dp, GlassTheme.colors.outline.copy(alpha = 0.85f), RoundedCornerShape(14.dp))
                .clickable(enabled = false) {}
        ) {
            // Left navigation rail (196dp)
            Column(
                modifier = Modifier
                    .width(196.dp)
                    .fillMaxHeight()
                    .background(GlassTheme.colors.background.copy(alpha = 0.72f))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                GText(
                    text = strings.settings,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = GlassTheme.colors.onSurface,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                listOf(
                    Triple(SettingsTab.APPEARANCE, strings.settingsAppearance, GIcons.Palette),
                    Triple(SettingsTab.ENGINE, strings.settingsEngine, GIcons.Memory),
                    Triple(SettingsTab.MCP, strings.settingsMcp, GIcons.Hub),
                    Triple(SettingsTab.API_P2P, strings.settingsApiP2p, GIcons.Dns)
                ).forEach { (tab, label, icon) ->
                    SettingsNavItem(
                        label = label,
                        icon = icon,
                        selected = activeTab == tab,
                        onClick = { activeTab = tab }
                    )
                }
            }

            Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(GlassTheme.colors.outline.copy(alpha = 0.55f)))

            // Right content pane with clear typography and spacious grouping
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val heading = when (activeTab) {
                        SettingsTab.APPEARANCE -> strings.settingsAppearance
                        SettingsTab.ENGINE -> strings.settingsEngine
                        SettingsTab.MCP -> strings.settingsMcp
                        SettingsTab.API_P2P -> strings.settingsApiP2p
                    }
                    GText(heading, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = GlassTheme.colors.onSurface)
                    DesktopSecondaryButton(onClick = onDismiss) {
                        GIcon(GIcons.Close, contentDescription = null, tint = GlassTheme.colors.onSurfaceVariant, modifier = Modifier.size(14.dp))
                    }
                }
                DesktopDivider()

                Crossfade(
                    targetState = activeTab,
                    animationSpec = tween(150),
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) { currentTab ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        when (currentTab) {
                            SettingsTab.APPEARANCE -> AppearanceSettingsPane(state, strings, onUpdatePrefs) { onDismiss(); onOpenDesignSheet() }
                            SettingsTab.ENGINE -> DesktopEngineSettingsPane(
                                state = state,
                                strings = strings,
                                onUpdatePrefs = onUpdatePrefs,
                                onSwitchEngine = onSwitchEngine,
                                onInstallEngine = onInstallEngine,
                                onSwitchConnectionMode = onSwitchConnectionMode,
                                onSelectEndpointFormat = onSelectEndpointFormat,
                                onProbeEndpoint = onProbeEndpoint,
                                onSelectExternalModel = onSelectExternalModel
                            )
                            SettingsTab.MCP -> McpSettingsPane(state, strings, showToken, { showToken = !showToken }, onUpdatePrefs, onToggleStdioMcp, onToggleRemoteMcp)
                            SettingsTab.API_P2P -> ApiAndP2pSettingsPane(state, strings, onUpdatePrefs, onSetLocalApi, onSetLanP2p)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsNavItem(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val itemBg by animateColorAsState(
        when {
            selected -> GlassTheme.colors.surfaceVariant
            hovered -> GlassTheme.colors.surfaceVariant.copy(alpha = 0.45f)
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
            .background(itemBg)
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        GIcon(icon, contentDescription = null, tint = if (selected) GlassTheme.colors.onSurface else GlassTheme.colors.onSurfaceVariant, modifier = Modifier.size(15.dp))
        GText(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) GlassTheme.colors.onSurface else GlassTheme.colors.onSurfaceVariant
        )
    }
}

@Composable
private fun AppearanceSettingsPane(
    state: DesktopUiState,
    strings: DesktopStrings.Strings,
    onUpdatePrefs: ((DesktopPreferences) -> DesktopPreferences) -> Unit,
    onOpenDesignSheet: () -> Unit
) {
    DesktopSectionGroup(title = strings.themeMode) {
        SettingInlineRow(label = strings.themeMode) {
            DesktopSegmentedControl(
                options = listOf("dark" to strings.dark, "light" to strings.light),
                selected = state.prefs.settings.darkModePreference,
                onSelect = { mode -> onUpdatePrefs { it.copy(settings = it.settings.copy(darkModePreference = mode)) } }
            )
        }
        DesktopDivider()
        SettingInlineRow(label = strings.themePalette) {
            DesktopSegmentedControl(
                options = listOf("seaglass" to strings.seaGlassPalette, "offcon" to "Default", "chatgpt" to "Emerald", "liquid" to "Blue", "cyber" to "Mint"),
                selected = state.prefs.settings.themeColorName,
                onSelect = { p -> onUpdatePrefs { it.copy(settings = it.settings.copy(themeColorName = p)) } }
            )
        }
        DesktopDivider()
        SettingInlineRow(label = strings.designSheetTitle) {
            DesktopSecondaryButton(onClick = onOpenDesignSheet) {
                GText(strings.openDesignSheet, fontSize = 12.sp, color = GlassTheme.colors.onSurface)
            }
        }
    }

    DesktopSectionGroup(title = strings.language) {
        SettingInlineRow(label = strings.language) {
            DesktopSegmentedControl(
                options = SharedLanguage.entries.map { it to it.displayLabel },
                selected = state.language,
                onSelect = { lang -> onUpdatePrefs { it.copy(settings = it.settings.copy(languagePreference = lang.code)) } }
            )
        }
    }
}

@Composable
private fun McpSettingsPane(
    state: DesktopUiState,
    strings: DesktopStrings.Strings,
    showToken: Boolean,
    onToggleShowToken: () -> Unit,
    onUpdatePrefs: ((DesktopPreferences) -> DesktopPreferences) -> Unit,
    onToggleStdioMcp: () -> Unit,
    onToggleRemoteMcp: () -> Unit
) {
    DesktopSectionGroup(title = strings.stdioMcpCommand) {
        DesktopInputField(
            value = state.prefs.stdioMcpCommand,
            onValueChange = { cmd -> onUpdatePrefs { it.copy(stdioMcpCommand = cmd) } },
            placeholder = "npx -y @modelcontextprotocol/server-filesystem .",
            mono = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DesktopPrimaryButton(onClick = onToggleStdioMcp) {
                GText(if (state.stdioMcpRunning) strings.stopMcp else strings.startMcp, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
            if (state.stdioMcpRunning) {
                DesktopTag(strings.mcpRunningStatus(state.stdioMcpToolsCount), tint = Color(0xFF10B981), background = Color(0x1F10B981))
            }
        }
    }

    DesktopSectionGroup(title = strings.remoteMcpUrl) {
        DesktopInputField(
            value = state.prefs.remoteMcpUrl,
            onValueChange = { url -> onUpdatePrefs { it.copy(remoteMcpUrl = url) } },
            placeholder = "https://mcp.example.com/mcp",
            mono = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DesktopPrimaryButton(onClick = onToggleRemoteMcp) {
                GText(if (state.remoteMcpConnected) strings.disconnectMcp else strings.connectMcp, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
            if (state.remoteMcpConnected) {
                DesktopTag(strings.mcpConnectedStatus(state.remoteMcpToolsCount), tint = Color(0xFF10B981), background = Color(0x1F10B981))
            } else if (state.remoteMcpStatus.isNotBlank()) {
                GText(state.remoteMcpStatus, fontSize = 11.5.sp, color = GlassTheme.colors.error)
            }
        }
    }

    DesktopSectionGroup(title = strings.bearerToken) {
        DesktopInputField(
            value = state.prefs.mcpBearerToken,
            onValueChange = { tok -> onUpdatePrefs { it.copy(mcpBearerToken = tok) } },
            placeholder = "••••••••••••",
            mono = true,
            visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
            trailing = {
                Box(modifier = Modifier.pointerHoverIcon(PointerIcon.Hand).clickable(onClick = onToggleShowToken)) {
                    GText(if (showToken) strings.hide else strings.show, fontSize = 11.5.sp, color = GlassTheme.colors.onSurfaceVariant)
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ApiAndP2pSettingsPane(
    state: DesktopUiState,
    strings: DesktopStrings.Strings,
    onUpdatePrefs: ((DesktopPreferences) -> DesktopPreferences) -> Unit,
    onSetLocalApi: (Boolean) -> Unit,
    onSetLanP2p: (Boolean) -> Unit
) {
    DesktopSectionGroup(title = strings.localApiServer) {
        SettingsToggleRow(strings.localApiServer, strings.localApiWarning, state.apiServerRunning, onSetLocalApi)
        DesktopDivider()
        SettingsToggleRow(strings.bindLan, strings.bindLanWarning, state.prefs.apiServerBindLan) { lan ->
            onUpdatePrefs { it.copy(apiServerBindLan = lan) }
        }
        DesktopDivider()
        SettingsToggleRow(strings.systemTray, strings.systemTrayDesc, state.prefs.minimizeToTray) { tray ->
            onUpdatePrefs { it.copy(minimizeToTray = tray) }
        }
    }

    DesktopSectionGroup(title = strings.qrLanPairing, description = strings.qrLanDesc) {
        SettingsToggleRow(strings.qrLanPairing, strings.qrLanDesc, state.lanPairing != null, onSetLanP2p)
        state.lanPairing?.let { info ->
            DesktopDivider()
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                QrMatrixView(payload = info.qrUri, size = 116.dp)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    GText(strings.pairingPin, fontSize = 12.sp, color = GlassTheme.colors.onSurfaceVariant)
                    GText(info.pin, fontSize = 24.sp, fontWeight = FontWeight.Bold, style = GlassTheme.type.headlineMedium.copy(fontFamily = OffconFonts.mono), color = GlassTheme.colors.onSurface)
                    GText("http://${info.hostIp}:${info.port} · AES-256-GCM", fontSize = 11.5.sp, style = GlassTheme.type.labelSmall.copy(fontFamily = OffconFonts.mono), color = GlassTheme.colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun SettingInlineRow(label: String, control: @Composable () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        GText(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = GlassTheme.colors.onSurface)
        control()
    }
}

@Composable
private fun SettingsToggleRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Column(modifier = Modifier.weight(1f).padding(end = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            GText(title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = GlassTheme.colors.onSurface)
            GText(subtitle, fontSize = 12.sp, lineHeight = 17.sp, color = GlassTheme.colors.onSurfaceVariant)
        }
        GSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
