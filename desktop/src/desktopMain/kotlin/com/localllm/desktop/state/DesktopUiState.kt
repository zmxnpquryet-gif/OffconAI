package com.localllm.desktop.state

import com.localllm.android.model.ChatAttachment
import com.localllm.android.model.ChatMessage
import com.localllm.android.model.Conversation
import com.localllm.android.model.LlmModel
import com.localllm.desktop.hardware.ComputeBackend
import com.localllm.desktop.hardware.DiscoveredLocalModel
import com.localllm.desktop.hardware.HardwareProfile
import com.localllm.desktop.hardware.RecommendedModel
import com.localllm.desktop.mcp.PendingDiffApproval
import com.localllm.desktop.p2p.LanPairingInfo
import com.localllm.desktop.rag.RagEvidenceChunk
import com.localllm.desktop.rag.WatchedFolderStatus
import com.localllm.shared.core.SharedLanguage
import com.localllm.shared.core.engine.SharedDownloadProgress

enum class InspectorTab { MODEL, RAG, TOOLS_DIFF }

data class DesktopUiState(
    val prefs: DesktopPreferences = DesktopPreferences(),
    val language: SharedLanguage = SharedLanguage.EN,
    val hardware: HardwareProfile = HardwareProfile("Desktop", 8, 16, "GPU", 8, ComputeBackend.VULKAN),
    val discoveredModels: List<DiscoveredLocalModel> = emptyList(),
    val recommendedModels: List<RecommendedModel> = emptyList(),
    val activeModel: LlmModel? = null,
    val engineStatus: String = "Offline · Ready",
    val conversations: List<Conversation> = emptyList(),
    val activeConversationId: String? = null,
    val messages: List<ChatMessage> = emptyList(),
    val streamingMessage: ChatMessage? = null,
    val isGenerating: Boolean = false,
    val searchQuery: String = "",
    val pendingAttachments: List<ChatAttachment> = emptyList(),
    val sidebarVisible: Boolean = true,
    val inspectorOpen: Boolean = false,
    val inspectorTab: InspectorTab = InspectorTab.MODEL,
    val showSettingsModal: Boolean = false,
    val showCommandPalette: Boolean = false,
    val showFirstRunWizard: Boolean = false,
    val watchedFolders: List<WatchedFolderStatus> = emptyList(),
    val ragEvidence: List<RagEvidenceChunk> = emptyList(),
    val pendingApprovals: List<PendingDiffApproval> = emptyList(),
    val downloadProgress: Map<String, SharedDownloadProgress> = emptyMap(),
    val stdioMcpRunning: Boolean = false,
    val stdioMcpToolsCount: Int = 0,
    val apiServerRunning: Boolean = false,
    val apiServerKey: String = "",
    val lanPairing: LanPairingInfo? = null
)
