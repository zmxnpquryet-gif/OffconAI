package com.localllm.desktop.ui

import com.localllm.shared.core.SharedI18n
import com.localllm.shared.core.SharedTextKey
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localllm.android.engine.McpApprovalRequest
import com.localllm.android.model.ChatAttachment
import com.localllm.android.model.Conversation
import com.localllm.android.model.LlmModel
import com.localllm.android.ui.glass.GDialog
import com.localllm.android.ui.glass.GIcon
import com.localllm.android.ui.glass.GIcons
import com.localllm.android.ui.glass.GText
import com.localllm.android.ui.glass.GTextButton
import com.localllm.android.ui.glass.GlassTheme
import com.localllm.android.ui.glass.McpApprovalDialog
import com.localllm.desktop.engine.ApiEndpointFormat
import com.localllm.desktop.engine.DesktopEngineKind
import com.localllm.desktop.engine.EngineConnectionMode
import com.localllm.desktop.hardware.DiscoveredLocalModel
import com.localllm.desktop.hardware.RecommendedModel
import com.localllm.desktop.hardware.RemoteGgufEntry
import com.localllm.desktop.i18n.DesktopStrings
import com.localllm.desktop.mcp.ToolApprovalScope
import com.localllm.desktop.state.DesktopDestination
import com.localllm.desktop.state.DesktopPreferences
import com.localllm.desktop.state.DesktopUiState
import com.localllm.desktop.state.InspectorTab
import java.io.File

/**
 * 3-pane DesktopWorkspaceScaffold (`248dp` Sidebar | Center Chat or Model Manager | `344dp` Inspector)
 * with restrained native workstation header bar, top model switcher + eject, and `Ctrl+N/M/B/,/K`, `Esc`.
 */
@Composable
fun DesktopWorkspaceScaffold(
    state: DesktopUiState,
    onNewChat: () -> Unit,
    onNavigate: (DesktopDestination) -> Unit = {},
    onSelectConversation: (String) -> Unit,
    onRenameConversation: (String, String) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onSendMessage: (String) -> Unit,
    onDraftChange: (String) -> Unit,
    onStopGeneration: () -> Unit,
    onAttachFile: (ChatAttachment) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onRegenerate: () -> Unit,
    onForkFrom: (String) -> Unit,
    onSelectModel: (LlmModel) -> Unit,
    onSwitchEngine: (DesktopEngineKind) -> Unit = {},
    onInstallEngine: (DesktopEngineKind) -> Unit = {},
    onSwitchConnectionMode: (EngineConnectionMode) -> Unit = {},
    onSelectEndpointFormat: (ApiEndpointFormat) -> Unit = {},
    onProbeEndpoint: () -> Unit = {},
    onSelectExternalModel: (String) -> Unit = {},
    onUnloadModel: () -> Unit = {},
    onImportGguf: (File) -> Unit = {},
    onAddModelFolder: (File) -> Unit = {},
    onRemoveModelFolder: (String) -> Unit = {},
    onRescanModels: () -> Unit = {},
    onDeleteLocalModel: (DiscoveredLocalModel) -> Unit = {},
    onAssignDrafter: (LlmModel, File?) -> Unit = { _, _ -> },
    onLookupHf: (String) -> Unit = {},
    onDownloadModel: (RecommendedModel) -> Unit,
    onDownloadRemote: (RemoteGgufEntry) -> Unit = {},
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
    onToggleRemoteMcp: () -> Unit = {},
    onSetLocalApi: (Boolean) -> Unit,
    onSetLanP2p: (Boolean) -> Unit,
    initialSettingsTab: SettingsTab = SettingsTab.APPEARANCE,
    initialModelTab: ModelManagerTab = ModelManagerTab.INSTALLED,
    pendingMcpApproval: McpApprovalRequest? = null,
    onResolveMcp: (McpApprovalRequest, Boolean) -> Unit = { _, _ -> }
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
                            event.isCtrlPressed && event.key == Key.M -> {
                                onNavigate(if (state.destination == DesktopDestination.MODELS) DesktopDestination.CHAT else DesktopDestination.MODELS)
                                true
                            }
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
                    AnimatedVisibility(
                        visible = state.sidebarVisible,
                        enter = expandHorizontally(tween(200, easing = FastOutSlowInEasing)) + fadeIn(tween(180)),
                        exit = shrinkHorizontally(tween(180, easing = FastOutSlowInEasing)) + fadeOut(tween(130))
                    ) {
                        Row(modifier = Modifier.fillMaxHeight()) {
                            DesktopSidebar(
                                state = state,
                                strings = strings,
                                onNewChat = onNewChat,
                                onNavigate = onNavigate,
                                onSearchChange = onSearchChange,
                                onSelectConversation = onSelectConversation,
                                onRequestRename = { conv -> renameCandidate = conv; renameDraft = conv.title },
                                onRequestDelete = { conv -> deleteCandidate = conv },
                                onAddWatchedFolder = onAddWatchedFolder,
                                onOpenSettings = { onSetSettingsModal(true) }
                            )
                            Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(GlassTheme.colors.outline.copy(alpha = 0.45f)))
                        }
                    }

                    Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        DesktopTopHeaderBar(
                            state = state,
                            strings = strings,
                            onToggleSidebar = onToggleSidebar,
                            onSwitchEngine = onSwitchEngine,
                            onSelectEndpointFormat = onSelectEndpointFormat,
                            onOpenModels = { onNavigate(DesktopDestination.MODELS) },
                            onUnloadModel = onUnloadModel,
                            onOpenCommandPalette = { onSetCommandPalette(true) },
                            onToggleInspector = { onToggleInspector(null) }
                        )
                        DesktopDivider()

                        Crossfade(
                            targetState = state.destination,
                            animationSpec = tween(170, easing = FastOutSlowInEasing),
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        ) { dest ->
                            when (dest) {
                                DesktopDestination.CHAT -> DesktopChatPane(
                                    state = state,
                                    strings = strings,
                                    onSend = onSendMessage,
                                    onStop = onStopGeneration,
                                    onAttachFile = onAttachFile,
                                    onRemoveAttachment = onRemoveAttachment,
                                    onRegenerate = onRegenerate,
                                    onForkFrom = onForkFrom,
                                    onDraftChange = onDraftChange,
                                    onOpenModels = { onNavigate(DesktopDestination.MODELS) },
                                    modifier = Modifier.fillMaxSize()
                                )
                                DesktopDestination.MODELS -> DesktopModelManagerView(
                                    state = state,
                                    strings = strings,
                                    onLoadModel = onSelectModel,
                                    onUnloadModel = onUnloadModel,
                                    onImportGguf = onImportGguf,
                                    onAddModelFolder = onAddModelFolder,
                                    onRemoveModelFolder = onRemoveModelFolder,
                                    onRescan = onRescanModels,
                                    onDeleteLocalModel = onDeleteLocalModel,
                                    onAssignDrafter = onAssignDrafter,
                                    onLookupHf = onLookupHf,
                                    onDownloadCatalog = onDownloadModel,
                                    onDownloadRemote = onDownloadRemote,
                                    onCancelDownload = onCancelDownload,
                                    initialTab = initialModelTab,
                                    modifier = Modifier.fillMaxSize()
                                )
                                DesktopDestination.DESIGN_SHEET -> com.localllm.shared.ui.seaglass.sheet.SeaGlassDesignSheetScreen(
                                    initialDark = state.prefs.settings.darkModePreference == "dark",
                                    onBack = { onNavigate(DesktopDestination.CHAT) },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = state.inspectorOpen && state.destination == DesktopDestination.CHAT,
                        enter = expandHorizontally(tween(200, easing = FastOutSlowInEasing)) + fadeIn(tween(180)),
                        exit = shrinkHorizontally(tween(180, easing = FastOutSlowInEasing)) + fadeOut(tween(130))
                    ) {
                        Row(modifier = Modifier.fillMaxHeight()) {
                            Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(GlassTheme.colors.outline.copy(alpha = 0.45f)))
                            DesktopInspectorPane(
                                state = state,
                                strings = strings,
                                onSelectTab = onSelectInspectorTab,
                                onClose = { onToggleInspector(null) },
                                onSelectModel = onSelectModel,
                                onAssignDrafter = onAssignDrafter,
                                onUpdatePrefs = onUpdatePrefs,
                                onResolveDiff = onResolveDiff
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = state.showCommandPalette,
                enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.96f, animationSpec = tween(170, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.97f, animationSpec = tween(120))
            ) {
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
                    onOpenSettings = { onSetSettingsModal(true) },
                    onOpenDesignSheet = { onNavigate(DesktopDestination.DESIGN_SHEET) }
                )
            }

            AnimatedVisibility(
                visible = state.showSettingsModal,
                enter = fadeIn(tween(160)) + scaleIn(initialScale = 0.97f, animationSpec = tween(180, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.98f, animationSpec = tween(120))
            ) {
                DesktopSettingsModal(
                    state = state,
                    strings = strings,
                    onDismiss = { onSetSettingsModal(false) },
                    onUpdatePrefs = onUpdatePrefs,
                    onSwitchEngine = onSwitchEngine,
                    onInstallEngine = onInstallEngine,
                    onSwitchConnectionMode = onSwitchConnectionMode,
                    onSelectEndpointFormat = onSelectEndpointFormat,
                    onProbeEndpoint = onProbeEndpoint,
                    onSelectExternalModel = onSelectExternalModel,
                    onToggleStdioMcp = onToggleStdioMcp,
                    onToggleRemoteMcp = onToggleRemoteMcp,
                    onSetLocalApi = onSetLocalApi,
                    onSetLanP2p = onSetLanP2p,
                    initialTab = initialSettingsTab,
                    onOpenDesignSheet = { onNavigate(DesktopDestination.DESIGN_SHEET) }
                )
            }

            pendingMcpApproval?.let { request ->
                McpApprovalDialog(
                    request = request,
                    title = SharedI18n.getFor(state.language, SharedTextKey.MCP_APPROVAL_TITLE),
                    toolDescription = request.call.name,
                    allowOnce = SharedI18n.getFor(state.language, SharedTextKey.MCP_RUN_ONCE),
                    decline = strings.rejectDiff,
                    onResolve = onResolveMcp
                )
            }

            deleteCandidate?.let { target ->
                GDialog(
                    onDismissRequest = { deleteCandidate = null },
                    title = { GText(strings.deleteChatTitle, style = GlassTheme.type.titleSmall) },
                    text = { GText(strings.deleteChatBody, style = GlassTheme.type.bodySmall, color = GlassTheme.colors.onSurfaceVariant) },
                    confirmButton = {
                        GTextButton(onClick = { onDeleteConversation(target.id); deleteCandidate = null }) {
                            GText(strings.delete, color = GlassTheme.colors.error)
                        }
                    },
                    dismissButton = { GTextButton(onClick = { deleteCandidate = null }) { GText(strings.cancel) } }
                )
            }

            renameCandidate?.let { target ->
                GDialog(
                    onDismissRequest = { renameCandidate = null },
                    title = { GText(strings.renameChatTitle, style = GlassTheme.type.titleSmall) },
                    text = {
                        DesktopInputField(value = renameDraft, onValueChange = { renameDraft = it }, modifier = Modifier.fillMaxWidth())
                    },
                    confirmButton = {
                        GTextButton(onClick = { onRenameConversation(target.id, renameDraft); renameCandidate = null }) {
                            GText(strings.confirm, color = GlassTheme.colors.primary)
                        }
                    },
                    dismissButton = { GTextButton(onClick = { renameCandidate = null }) { GText(strings.cancel) } }
                )
            }
        }
    }
}
