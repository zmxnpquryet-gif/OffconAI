package com.localllm.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localllm.android.ui.glass.GButton
import com.localllm.android.ui.glass.GFilterChip
import com.localllm.android.ui.glass.GIcon
import com.localllm.android.ui.glass.GIconButton
import com.localllm.android.ui.glass.GIcons
import com.localllm.android.ui.glass.GOutlineButton
import com.localllm.android.ui.glass.GSwitch
import com.localllm.android.ui.glass.GText
import com.localllm.android.ui.glass.GTextField
import com.localllm.android.ui.glass.GlassTheme
import com.localllm.desktop.hardware.ComputeBackend
import com.localllm.desktop.i18n.DesktopStrings
import com.localllm.desktop.state.DesktopPreferences
import com.localllm.desktop.state.DesktopUiState
import com.localllm.shared.core.SharedLanguage
import com.localllm.shared.ui.OffconFonts

private enum class SettingsTab { APPEARANCE, ENGINE, MCP, API_P2P }

/**
 * `Ctrl+,` Settings Modal with native Browse buttons on every path field and masked token inputs.
 */
@Composable
fun DesktopSettingsModal(
    state: DesktopUiState,
    strings: DesktopStrings.Strings,
    onDismiss: () -> Unit,
    onUpdatePrefs: ((DesktopPreferences) -> DesktopPreferences) -> Unit,
    onToggleStdioMcp: () -> Unit,
    onSetLocalApi: (Boolean) -> Unit,
    onSetLanP2p: (Boolean) -> Unit
) {
    var activeTab by remember { mutableStateOf(SettingsTab.APPEARANCE) }
    var showToken by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth(0.9f)
                .heightIn(max = 620.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(GlassTheme.colors.surface)
                .border(1.dp, GlassTheme.colors.outline, RoundedCornerShape(18.dp))
                .clickable(enabled = false) {}
                .padding(20.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                GText(strings.settings, style = GlassTheme.type.titleLarge, color = GlassTheme.colors.onSurface)
                Box(
                    modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).pointerHoverIcon(PointerIcon.Hand).clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    GIcon(GIcons.Close, contentDescription = null, tint = GlassTheme.colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    SettingsTab.APPEARANCE to strings.settingsAppearance,
                    SettingsTab.ENGINE to strings.settingsEngine,
                    SettingsTab.MCP to strings.settingsMcp,
                    SettingsTab.API_P2P to strings.settingsApiP2p
                ).forEach { (tab, label) ->
                    GFilterChip(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        label = { GText(label, style = GlassTheme.type.labelMedium) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (activeTab) {
                    SettingsTab.APPEARANCE -> {
                        GText(strings.themeMode, style = GlassTheme.type.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GFilterChip(
                                selected = state.prefs.settings.darkModePreference == "dark",
                                onClick = { onUpdatePrefs { it.copy(settings = it.settings.copy(darkModePreference = "dark")) } },
                                label = { GText(strings.dark) }
                            )
                            GFilterChip(
                                selected = state.prefs.settings.darkModePreference == "light",
                                onClick = { onUpdatePrefs { it.copy(settings = it.settings.copy(darkModePreference = "light")) } },
                                label = { GText(strings.light) }
                            )
                        }
                        GText("Theme Palette", style = GlassTheme.type.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("offcon" to "Offcon", "artistic" to "Artistic", "liquid" to "Liquid", "chatgpt" to "Emerald", "cyber" to "Cyber").forEach { (id, label) ->
                                GFilterChip(
                                    selected = state.prefs.settings.themeColorName == id,
                                    onClick = { onUpdatePrefs { it.copy(settings = it.settings.copy(themeColorName = id)) } },
                                    label = { GText(label, fontSize = 12.sp) }
                                )
                            }
                        }
                        GText(strings.language, style = GlassTheme.type.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SharedLanguage.entries.forEach { lang ->
                                GFilterChip(
                                    selected = state.language == lang,
                                    onClick = { onUpdatePrefs { it.copy(settings = it.settings.copy(languagePreference = lang.code)) } },
                                    label = { GText(lang.displayLabel) }
                                )
                            }
                        }
                    }
                    SettingsTab.ENGINE -> {
                        GText(strings.gpuBackend, style = GlassTheme.type.labelLarge)
                        GDropdownField(
                            selectedLabel = state.prefs.computeBackend.label,
                            options = ComputeBackend.entries.map { it to it.label },
                            onSelect = { b -> onUpdatePrefs { it.copy(computeBackend = b) } }
                        )
                        PathBrowseField(
                            label = strings.binaryPath,
                            value = state.prefs.llamaServerBinaryPath,
                            browseLabel = strings.browse,
                            onValueChange = { p -> onUpdatePrefs { it.copy(llamaServerBinaryPath = p) } },
                            onBrowse = { NativeFilePicker.pickFile(strings.binaryPath)?.absolutePath?.let { p -> onUpdatePrefs { it.copy(llamaServerBinaryPath = p) } } }
                        )
                        PathBrowseField(
                            label = strings.modelPath,
                            value = state.prefs.activeModelPath,
                            browseLabel = strings.browse,
                            onValueChange = { p -> onUpdatePrefs { it.copy(activeModelPath = p) } },
                            onBrowse = { NativeFilePicker.pickFile(strings.modelPath)?.absolutePath?.let { p -> onUpdatePrefs { it.copy(activeModelPath = p) } } }
                        )
                        PathBrowseField(
                            label = strings.mmprojPath,
                            value = state.prefs.activeMmprojPath,
                            browseLabel = strings.browse,
                            onValueChange = { p -> onUpdatePrefs { it.copy(activeMmprojPath = p) } },
                            onBrowse = { NativeFilePicker.pickFile(strings.mmprojPath)?.absolutePath?.let { p -> onUpdatePrefs { it.copy(activeMmprojPath = p) } } }
                        )
                    }
                    SettingsTab.MCP -> {
                        GTextField(
                            value = state.prefs.stdioMcpCommand,
                            onValueChange = { cmd -> onUpdatePrefs { it.copy(stdioMcpCommand = cmd) } },
                            label = { GText(strings.stdioMcpCommand, style = GlassTheme.type.labelMedium) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GButton(onClick = onToggleStdioMcp) {
                                GText(if (state.stdioMcpRunning) strings.stopMcp else strings.startMcp)
                            }
                            if (state.stdioMcpRunning) {
                                GText("Running · ${state.stdioMcpToolsCount} tools", style = GlassTheme.type.labelSmall, color = Color(0xFF10B981))
                            }
                        }
                        GTextField(
                            value = state.prefs.mcpBearerToken,
                            onValueChange = { tok -> onUpdatePrefs { it.copy(mcpBearerToken = tok) } },
                            label = { GText(strings.bearerToken, style = GlassTheme.type.labelMedium) },
                            singleLine = true,
                            visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                GIconButton(onClick = { showToken = !showToken }) {
                                    GIcon(
                                        imageVector = if (showToken) GIcons.VisibilityOff else GIcons.Visibility,
                                        contentDescription = if (showToken) strings.hide else strings.show
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    SettingsTab.API_P2P -> {
                        ToggleOptionRow(
                            title = strings.localApiServer,
                            subtitle = strings.localApiWarning,
                            checked = state.apiServerRunning,
                            onCheckedChange = onSetLocalApi
                        )
                        ToggleOptionRow(
                            title = strings.bindLan,
                            subtitle = strings.bindLanWarning,
                            checked = state.prefs.apiServerBindLan,
                            onCheckedChange = { lan -> onUpdatePrefs { it.copy(apiServerBindLan = lan) } }
                        )
                        ToggleOptionRow(
                            title = strings.systemTray,
                            subtitle = "Keep local server available when closing the window.",
                            checked = state.prefs.minimizeToTray,
                            onCheckedChange = { tray -> onUpdatePrefs { it.copy(minimizeToTray = tray) } }
                        )
                        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(GlassTheme.colors.outline.copy(alpha = 0.35f)))
                        ToggleOptionRow(
                            title = strings.qrLanPairing,
                            subtitle = strings.qrLanDesc,
                            checked = state.lanPairing != null,
                            onCheckedChange = onSetLanP2p
                        )
                        state.lanPairing?.let { info ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(GlassTheme.colors.background.copy(alpha = 0.6f))
                                    .border(1.dp, GlassTheme.colors.outline, RoundedCornerShape(12.dp))
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                QrMatrixView(payload = info.qrUri, size = 128.dp)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    GText(strings.pairingPin, style = GlassTheme.type.labelSmall, color = GlassTheme.colors.onSurfaceVariant)
                                    GText(
                                        text = info.pin,
                                        style = GlassTheme.type.headlineMedium.copy(fontFamily = OffconFonts.mono, fontWeight = FontWeight.Bold),
                                        color = GlassTheme.colors.primary
                                    )
                                    GText(
                                        text = "http://${info.hostIp}:${info.port} · AES-256-GCM",
                                        style = GlassTheme.type.labelSmall.copy(fontFamily = OffconFonts.mono),
                                        color = GlassTheme.colors.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PathBrowseField(
    label: String,
    value: String,
    browseLabel: String,
    onValueChange: (String) -> Unit,
    onBrowse: () -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GTextField(
            value = value,
            onValueChange = onValueChange,
            label = { GText(label, style = GlassTheme.type.labelMedium) },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        GOutlineButton(onClick = onBrowse) {
            GText(browseLabel, style = GlassTheme.type.labelMedium)
        }
    }
}

@Composable
private fun ToggleOptionRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            GText(title, style = GlassTheme.type.bodyMedium, color = GlassTheme.colors.onSurface)
            GText(subtitle, style = GlassTheme.type.labelSmall, color = GlassTheme.colors.onSurfaceVariant)
        }
        GSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
