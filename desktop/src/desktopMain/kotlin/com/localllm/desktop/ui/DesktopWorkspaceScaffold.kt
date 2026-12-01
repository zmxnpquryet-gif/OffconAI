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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localllm.android.model.ChatAttachment
import com.localllm.android.model.Conversation
import com.localllm.android.model.LlmModel
import com.localllm.android.ui.glass.GDialog
import com.localllm.android.ui.glass.GIcon
import com.localllm.android.ui.glass.GIcons
import com.localllm.android.ui.glass.GText
import com.localllm.android.ui.glass.GTextButton
import com.localllm.android.ui.glass.GTextField
import com.localllm.android.ui.glass.GlassTheme
import com.localllm.desktop.hardware.RecommendedModel
import com.localllm.desktop.i18n.DesktopStrings
import com.localllm.desktop.mcp.ToolApprovalScope
import com.localllm.desktop.state.DesktopPreferences
import com.localllm.desktop.state.DesktopUiState
import com.localllm.desktop.state.InspectorTab
import java.io.File

/**
 * 3-pane DesktopWorkspaceScaffold (Left 248dp Sidebar | Center 760dp Chat | Right 344dp Inspector)
 * with global keyboard shortcuts (`Ctrl+N`, `Ctrl+B`, `Ctrl+,`, `Ctrl+K`, `Esc`) and first-party
 * GlassTheme modals/dialogs.
 */
@Composable
fun DesktopWorkspaceScaffold(
    state: DesktopUiState,
    onNewChat: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onRenameConversation: (String, String) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onSendMessage: (String) -> Unit,
    onStopGeneration: () -> Unit,
    onAttachFile: (ChatAttachment) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onRegenerate: () -> Unit,
    onForkFrom: (String) -> Unit,
    onSelectModel: (LlmModel) -> Unit,
    onDownloadModel: (RecommendedModel) -> Unit,
    onCancelDownload: (String) -> Unit,
    onAddWatchedFolder: (File) -> Unit,
    onUpdatePrefs: ((DesktopPreferences) -> DesktopPreferences) -> Unit,
    onToggleSidebar: () -> Unit,
    onToggleInspector: (InspectorTab?) -> Unit,
    onSelectInspectorTab: (InspectorTab) -> Unit,
    onSetSettingsModal: (Boolean) -> Unit,
    onSetCommandPalette: (Boolean) -> Unit,
    onDismissWizard: () -> Unit,
    onResolveDiff: (String, ToolApprovalScope) -> Unit,
    onToggleStdioMcp: () -> Unit,
    onSetLocalApi: (Boolean) -> Unit,
    onSetLanP2p: (Boolean) -> Unit
) {
    val strings = remember(state.language) { DesktopStrings.of(state.language) }
    var deleteCandidate by remember { mutableStateOf<Conversation?>(null) }
    var renameCandidate by remember { mutableStateOf<Conversation?>(null) }
    var renameDraft by remember { mutableStateOf("") }

    GlassTheme(
        darkModePreference = state.prefs.settings.darkModePreference,
        themeColorName = state.prefs.settings.themeColorName
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(GlassTheme.colors.background)
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown) {
                        when {
                            event.isCtrlPressed && event.key == Key.N -> { onNewChat(); true }
                            event.isCtrlPressed && event.key == Key.B -> { onToggleSidebar(); true }
                            event.isCtrlPressed && event.key == Key.K -> { onSetCommandPalette(!state.showCommandPalette); true }
                            event.isCtrlPressed && event.key == Key.Comma -> { onSetSettingsModal(!state.showSettingsModal); true }
                            event.key == Key.Escape -> {
                                when {
                                    state.showCommandPalette -> { onSetCommandPalette(false); true }
                                    state.showSettingsModal -> { onSetSettingsModal(false); true }
                                    state.isGenerating -> { onStopGeneration(); true }
                                    else -> false
                                }
                            }
                            else -> false
                        }
                    } else false
                }
        ) {
            if (state.showFirstRunWizard) {
                FirstRunWizardScreen(
                    state = state,
                    strings = strings,
                    onSelectLocalModel = onSelectModel,
                    onDownloadModel = onDownloadModel,
                    onCancelDownload = onCancelDownload,
                    onSkip = onDismissWizard
                )
            } else {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (state.sidebarVisible) {
                        DesktopSidebar(
                            state = state,
                            strings = strings,
                            onNewChat = onNewChat,
                            onSearchChange = onSearchChange,
                            onSelectConversation = onSelectConversation,
                            onRequestRename = { conv ->
                                renameCandidate = conv
                                renameDraft = conv.title
                            },
                            onRequestDelete = { conv -> deleteCandidate = conv },
                            onAddWatchedFolder = onAddWatchedFolder,
                            onOpenSettings = { onSetSettingsModal(true) },
                            onOpenInspectorModel = { onToggleInspector(InspectorTab.MODEL) }
                        )
                        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(GlassTheme.colors.outline.copy(alpha = 0.4f)))
                    }

                    // Center workspace column: slim top bar + chat pane
                    Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        DesktopTopHeaderBar(
                            state = state,
                            strings = strings,
                            onToggleSidebar = onToggleSidebar,
                            onOpenCommandPalette = { onSetCommandPalette(true) },
                            onToggleInspector = { onToggleInspector(null) }
                        )
                        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(GlassTheme.colors.outline.copy(alpha = 0.35f)))
                        DesktopChatPane(
                            state = state,
                            strings = strings,
                            onSend = onSendMessage,
                            onStop = onStopGeneration,
                            onAttachFile = onAttachFile,
                            onRemoveAttachment = onRemoveAttachment,
                            onRegenerate = onRegenerate,
                            onForkFrom = onForkFrom,
                            onEditMessage = {},
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (state.inspectorOpen) {
                        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(GlassTheme.colors.outline.copy(alpha = 0.4f)))
                        DesktopInspectorPane(
                            state = state,
                            strings = strings,
                            onSelectTab = onSelectInspectorTab,
                            onClose = { onToggleInspector(null) },
                            onSelectModel = onSelectModel,
                            onUpdatePrefs = onUpdatePrefs,
                            onResolveDiff = onResolveDiff
                        )
                    }
                }
            }

            if (state.showCommandPalette) {
                DesktopCommandPaletteModal(
                    state = state,
                    strings = strings,
                    onDismiss = { onSetCommandPalette(false) },
                    onNewChat = onNewChat,
                    onSelectConversation = onSelectConversation,
                    onSelectModel = onSelectModel,
                    onToggleTheme = {
                        val next = if (state.prefs.settings.darkModePreference == "dark") "light" else "dark"
                        onUpdatePrefs { it.copy(settings = it.settings.copy(darkModePreference = next)) }
                    },
                    onOpenSettings = { onSetSettingsModal(true) }
                )
            }

            if (state.showSettingsModal) {
                DesktopSettingsModal(
                    state = state,
                    strings = strings,
                    onDismiss = { onSetSettingsModal(false) },
                    onUpdatePrefs = onUpdatePrefs,
                    onToggleStdioMcp = onToggleStdioMcp,
                    onSetLocalApi = onSetLocalApi,
                    onSetLanP2p = onSetLanP2p
                )
            }

            deleteCandidate?.let { target ->
                GDialog(
                    onDismissRequest = { deleteCandidate = null },
                    title = { GText(strings.deleteChatTitle, style = GlassTheme.type.titleSmall) },
                    text = { GText(strings.deleteChatBody, style = GlassTheme.type.bodySmall, color = GlassTheme.colors.onSurfaceVariant) },
                    confirmButton = {
                        GTextButton(onClick = {
                            onDeleteConversation(target.id)
                            deleteCandidate = null
                        }) {
                            GText(strings.delete, color = GlassTheme.colors.error)
                        }
                    },
                    dismissButton = {
                        GTextButton(onClick = { deleteCandidate = null }) {
                            GText(strings.cancel)
                        }
                    }
                )
            }

            renameCandidate?.let { target ->
                GDialog(
                    onDismissRequest = { renameCandidate = null },
                    title = { GText(strings.renameChatTitle, style = GlassTheme.type.titleSmall) },
                    text = {
                        GTextField(
                            value = renameDraft,
                            onValueChange = { renameDraft = it },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    },
                    confirmButton = {
                        GTextButton(onClick = {
                            onRenameConversation(target.id, renameDraft)
                            renameCandidate = null
                        }) {
                            GText(strings.confirm, color = GlassTheme.colors.primary)
                        }
                    },
                    dismissButton = {
                        GTextButton(onClick = { renameCandidate = null }) {
                            GText(strings.cancel)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun DesktopTopHeaderBar(
    state: DesktopUiState,
    strings: DesktopStrings.Strings,
    onToggleSidebar: () -> Unit,
    onOpenCommandPalette: () -> Unit,
    onToggleInspector: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(GlassTheme.colors.background)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HeaderChipButton(label = strings.sidebarLabel, active = state.sidebarVisible, onClick = onToggleSidebar)
            val title = state.conversations.firstOrNull { it.id == state.activeConversationId }?.title ?: strings.appTitle
            GText(text = title, style = GlassTheme.type.titleSmall, color = GlassTheme.colors.onBackground)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HeaderChipButton(label = "${strings.commandPalette}  Ctrl+K", onClick = onOpenCommandPalette)
            HeaderChipButton(
                label = strings.inspectorLabel,
                active = state.inspectorOpen,
                onClick = onToggleInspector
            )
        }
    }
}

@Composable
private fun HeaderChipButton(label: String, active: Boolean = false, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(
                when {
                    active -> GlassTheme.colors.primary.copy(alpha = 0.16f)
                    hovered -> GlassTheme.colors.surfaceVariant
                    else -> GlassTheme.colors.surface
                }
            )
            .border(1.dp, if (active) GlassTheme.colors.primary.copy(alpha = 0.45f) else GlassTheme.colors.outline.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        GText(
            text = label,
            fontSize = 11.5.sp,
            color = if (active) GlassTheme.colors.primary else GlassTheme.colors.onSurfaceVariant
        )
    }
}
