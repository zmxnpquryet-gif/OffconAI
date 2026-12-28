package com.localllm.desktop.state

import com.localllm.android.model.ChatAttachment
import com.localllm.android.model.ChatMessage
import com.localllm.android.model.Conversation
import com.localllm.android.model.LlmModel
import com.localllm.desktop.engine.DesktopEngineKind
import com.localllm.desktop.engine.DetectedEngineInfo
import com.localllm.desktop.engine.EndpointProbeResult
import com.localllm.desktop.engine.EngineInstallProgress
import com.localllm.desktop.hardware.ComputeBackend
import com.localllm.desktop.hardware.DiscoveredLocalModel
import com.localllm.desktop.hardware.HardwareProfile
import com.localllm.desktop.hardware.RecommendedModel
import com.localllm.desktop.hardware.RemoteGgufEntry
import com.localllm.desktop.mcp.PendingDiffApproval
import com.localllm.desktop.p2p.LanPairingInfo
import com.localllm.desktop.rag.RagEvidenceChunk
import com.localllm.desktop.rag.WatchedFolderStatus
import com.localllm.shared.core.SharedLanguage
import com.localllm.shared.core.engine.SharedDownloadProgress

enum class DesktopDestination { CHAT, MODELS, DESIGN_SHEET }
enum class InspectorTab { MODEL, RAG, TOOLS_DIFF }

data class DesktopUiState(
    val destination: DesktopDestination = DesktopDestination.CHAT,
    val prefs: DesktopPreferences = DesktopPreferences(),
    val language: SharedLanguage = SharedLanguage.EN,
    val hardware: HardwareProfile = HardwareProfile("Desktop", 8, 16, "GPU", 8, ComputeBackend.VULKAN),
    val discoveredModels: List<DiscoveredLocalModel> = emptyList(),
    val catalogModels: List<RecommendedModel> = emptyList(),
    val recommendedModels: List<RecommendedModel> = emptyList(),
    val activeModel: LlmModel? = null,
    val isModelLoaded: Boolean = false,
    val isModelLoading: Boolean = false,
    val engineStatus: String = "",
    val detectedEngines: Map<DesktopEngineKind, DetectedEngineInfo> = emptyMap(),
    val engineInstallProgress: EngineInstallProgress? = null,
    val endpointProbe: EndpointProbeResult? = null,
    val isProbingEndpoint: Boolean = false,
    val remoteLookupResults: List<RemoteGgufEntry> = emptyList(),
    val remoteLookupLoading: Boolean = false,
    val remoteLookupError: String? = null,
    val conversations: List<Conversation> = emptyList(),
    val activeConversationId: String? = null,
    val messages: List<ChatMessage> = emptyList(),
    val streamingMessage: ChatMessage? = null,
    val isGenerating: Boolean = false,
    val searchQuery: String = "",
    val composerDraft: String = "",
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
    val remoteMcpConnected: Boolean = false,
    val remoteMcpToolsCount: Int = 0,
    val remoteMcpStatus: String = "",
    val apiServerRunning: Boolean = false,
    val apiServerKey: String = "",
    val lanPairing: LanPairingInfo? = null
)
