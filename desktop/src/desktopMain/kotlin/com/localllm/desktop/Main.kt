package com.localllm.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.localllm.android.ui.glass.GText
import com.localllm.android.ui.glass.GlassTheme
import com.localllm.desktop.state.DesktopKeyVault
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import org.jetbrains.skia.Image as SkiaImage
import com.localllm.android.model.ChatAttachment
import com.localllm.desktop.state.DesktopWorkspaceController
import com.localllm.desktop.tray.DesktopSystemTray
import com.localllm.desktop.ui.DesktopWorkspaceScaffold
import com.localllm.shared.ui.DesktopImagePreview
import kotlinx.coroutines.launch
import java.awt.Dimension
import java.awt.datatransfer.DataFlavor
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetAdapter
import java.awt.dnd.DropTargetDropEvent
import java.io.File

const val MIN_WINDOW_WIDTH_DP = 1180
const val MIN_WINDOW_HEIGHT_DP = 760

fun main() = application {
    val controller = remember {
        try {
            DesktopWorkspaceController()
        } catch (_: DesktopKeyVault.Unavailable) {
            null
        }
    }
    if (controller == null) {
        Window(onCloseRequest = ::exitApplication, title = "OffconAI Desktop") {
            GlassTheme {
                Box(
                    Modifier.fillMaxSize().background(GlassTheme.colors.background).padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    GText(
                        when (java.util.Locale.getDefault().language) {
                            "ko" -> "저장된 데이터의 키를 열 수 없습니다. 운영체제의 자격 증명 저장소와 설정 폴더 권한을 확인한 후 다시 시작하세요."
                            "zh" -> "无法打开数据密钥。请检查系统凭据存储和配置文件夹权限，然后重启应用。"
                            else -> "Could not open the data key. Check your system credential store and configuration folder permissions, then restart."
                        },
                        color = GlassTheme.colors.onSurface
                    )
                }
            }
        }
        return@application
    }
    val state by controller.state.collectAsState()
    val attachmentScope = rememberCoroutineScope()
    val attach: (ChatAttachment) -> Unit = { attachment ->
        if (attachment.isImage) {
            val conversation = controller.state.value.activeConversationId
            attachmentScope.launch {
                if (DesktopImagePreview.accepts(File(attachment.uriString)) &&
                    controller.state.value.activeConversationId == conversation
                ) controller.addAttachment(attachment)
            }
        } else {
            controller.addAttachment(attachment)
        }
    }
    val pendingApproval by controller.pendingMcpApproval.collectAsState()
    var windowVisible by remember { mutableStateOf(true) }
    val tray = remember {
        DesktopSystemTray(
            onShowWindow = { windowVisible = true },
            onQuit = {
                controller.close()
                exitApplication()
            }
        )
    }

    DisposableEffect(state.prefs.minimizeToTray) {
        tray.setEnabled(state.prefs.minimizeToTray)
        onDispose {}
    }

    DisposableEffect(Unit) {
        onDispose {
            tray.remove()
            controller.close()
        }
    }

    val windowIcon = remember {
        runCatching {
            val resDir = System.getProperty("compose.application.resources.dir")?.let { File(it) }
            val iconFile = listOfNotNull(
                resDir?.let { File(it, "offcon.png") },
                File("desktop/assets/offcon.png"),
                File("assets/offcon.png")
            ).firstOrNull { it.isFile }
            iconFile?.let { BitmapPainter(SkiaImage.makeFromEncoded(it.readBytes()).toComposeImageBitmap()) }
        }.getOrNull()
    }

    val windowState = rememberWindowState(size = DpSize(1360.dp, 860.dp))
    Window(
        onCloseRequest = {
            if (state.prefs.minimizeToTray) {
                windowVisible = false
            } else {
                tray.remove()
                controller.close()
                exitApplication()
            }
        },
        visible = windowVisible,
        state = windowState,
        title = "OffconAI Desktop",
        icon = windowIcon,
        resizable = true
    ) {
        window.minimumSize = Dimension(MIN_WINDOW_WIDTH_DP, MIN_WINDOW_HEIGHT_DP)
        // Native drag-and-drop file/image attachment support.
        DisposableEffect(window) {
            val dropTarget = DropTarget(window, object : DropTargetAdapter() {
                override fun drop(dtde: DropTargetDropEvent) {
                    runCatching {
                        dtde.acceptDrop(DnDConstants.ACTION_COPY)
                        @Suppress("UNCHECKED_CAST")
                        val files = dtde.transferable.getTransferData(DataFlavor.javaFileListFlavor) as? List<File>
                        files.orEmpty().filter { it.isFile }.forEach { f ->
                            val ext = f.extension.lowercase()
                            val isImg = ext in setOf("png", "jpg", "jpeg", "webp")
                            attach(
                                ChatAttachment(f.absolutePath, if (isImg) "image/$ext" else "application/octet-stream", f.name, isImg)
                            )
                        }
                        dtde.dropComplete(true)
                    }
                }
            })
            onDispose { dropTarget.isActive = false }
        }

        DesktopWorkspaceScaffold(
            state = state,
            onNewChat = controller::newConversation,
            onNavigate = controller::navigateTo,
            onSelectConversation = controller::selectConversation,
            onRenameConversation = controller::renameConversation,
            onDeleteConversation = controller::deleteConversation,
            onSearchChange = controller::setSearchQuery,
            onSendMessage = controller::sendMessage,
            onDraftChange = controller::setComposerDraft,
            onStopGeneration = controller::stopGeneration,
            onAttachFile = attach,
            onRemoveAttachment = controller::removeAttachment,
            onRegenerate = controller::regenerateLastAssistant,
            onForkFrom = controller::forkConversationFrom,
            onSelectModel = controller::selectModel,
            onSwitchEngine = controller::switchEngine,
            onInstallEngine = controller::installManagedEngine,
            onSwitchConnectionMode = controller::switchConnectionMode,
            onSelectEndpointFormat = controller::selectEndpointFormat,
            onProbeEndpoint = controller::probeExternalEndpoint,
            onSelectExternalModel = controller::selectExternalModel,
            onUnloadModel = controller::unloadModel,
            onImportGguf = controller::importLocalGgufFile,
            onAddModelFolder = controller::addModelFolder,
            onRemoveModelFolder = controller::removeModelFolder,
            onRescanModels = controller::rescanLocalModels,
            onDeleteLocalModel = controller::deleteLocalModel,
            onAssignDrafter = controller::assignModelDrafter,
            onLookupHf = controller::lookupRemoteRepo,
            onDownloadModel = controller::downloadRecommendedModel,
            onDownloadRemote = controller::downloadRemoteEntry,
            onCancelDownload = controller::cancelModelDownload,
            onAddWatchedFolder = controller::addWatchedFolder,
            onUpdatePrefs = controller::updatePrefs,
            onToggleSidebar = controller::toggleSidebar,
            onToggleInspector = controller::toggleInspector,
            onSelectInspectorTab = controller::setInspectorTab,
            onSetSettingsModal = controller::setSettingsModal,
            onSetCommandPalette = controller::setCommandPalette,
            onDismissWizard = controller::dismissFirstRunWizard,
            onResolveDiff = controller::resolveDiffApproval,
            pendingMcpApproval = pendingApproval,
            onResolveMcp = controller::resolveMcpApproval,
            onToggleStdioMcp = controller::toggleStdioMcp,
            onToggleRemoteMcp = controller::toggleRemoteMcp,
            onSetLocalApi = controller::setLocalApiEnabled,
            onSetLanP2p = controller::setLanP2pEnabled
        )
    }
}
