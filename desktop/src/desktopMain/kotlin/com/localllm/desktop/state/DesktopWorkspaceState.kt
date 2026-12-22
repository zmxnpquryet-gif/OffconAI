package com.localllm.desktop.state

import com.localllm.android.engine.McpApprovalRequest
import com.localllm.android.model.ChatAttachment
import com.localllm.android.model.ChatMessage
import com.localllm.android.model.Conversation
import com.localllm.android.model.LlmModel
import com.localllm.android.model.MessageRole
import com.localllm.android.model.ToolCallTemplate
import com.localllm.desktop.engine.ApiEndpointFormat
import com.localllm.desktop.engine.DesktopEngineKind
import com.localllm.desktop.engine.EngineConnectionMode
import com.localllm.desktop.engine.EngineLaunchSupport
import com.localllm.desktop.engine.MultiEngineManager
import com.localllm.desktop.hardware.DiscoveredLocalModel
import com.localllm.desktop.hardware.HardwareDetector
import com.localllm.desktop.hardware.HardwareProfile
import com.localllm.desktop.hardware.HuggingFaceModelResolver
import com.localllm.desktop.hardware.LocalModelScanner
import com.localllm.desktop.hardware.RecommendedModel
import com.localllm.desktop.hardware.RemoteGgufEntry
import com.localllm.desktop.mcp.DesktopMcpManager
import com.localllm.desktop.mcp.ToolApprovalScope
import com.localllm.desktop.p2p.LanP2pBridge
import com.localllm.desktop.rag.DesktopFolderRag
import com.localllm.shared.core.SharedI18n
import com.localllm.shared.core.SharedLanguage
import com.localllm.shared.core.data.EncryptedConversationStore
import com.localllm.shared.core.engine.SharedModelDownloader
import com.localllm.shared.core.server.SharedOllamaApiServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Thin desktop application state coordinator delegating multi-engine/model management
 * to [DesktopEngineCoordinator] and inference turns to [DesktopTurnRunner].
 */
class DesktopWorkspaceController(
    private val dataDir: File = DesktopSettingsStore.defaultConfigDir(),
    initialHardware: HardwareProfile? = null,
    private val userHome: File = File(System.getProperty("user.home", ".")),
    key: javax.crypto.SecretKey = DesktopKeyVault.open(dataDir)
) : AutoCloseable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val settingsStore = DesktopSettingsStore(dataDir, key)
    private val conversationStore = EncryptedConversationStore(File(dataDir, "conversations.db"), key)
    private val mcpManager = DesktopMcpManager()
    val pendingMcpApproval = mcpManager.pendingApproval
    fun resolveMcpApproval(request: McpApprovalRequest, approved: Boolean) = mcpManager.resolveApproval(request, approved)

    private val _state = MutableStateFlow(DesktopUiState())
    val state: StateFlow<DesktopUiState> = _state.asStateFlow()

    val engine: MultiEngineManager = MultiEngineManager(prefsProvider = { _state.value.prefs })
    private val engineCoordinator = DesktopEngineCoordinator(
        scope = scope,
        state = _state,
        engine = engine,
        downloader = SharedModelDownloader(),
        hfResolver = HuggingFaceModelResolver(),
        updatePrefs = ::updatePrefs
    )
    private val folderRag = DesktopFolderRag(File(dataDir, "folder_rag.db"), neuralEmbedder = { engine.embedText(it) })
    private val apiServer = SharedOllamaApiServer(
        engine = engine,
        listModels = { _state.value.discoveredModels.map { it.model } },
        getSettings = { _state.value.prefs.settings }
    )
    private val lanP2p = LanP2pBridge(
        onRagQuery = { query ->
            val hits = folderRag.hybridSearch(query, limit = 5)
            JSONArray().apply {
                hits.forEach { h ->
                    put(JSONObject().put("file", h.fileName).put("lines", h.lineRange).put("score", h.score).put("snippet", h.snippet))
                }
            }.toString()
        },
        onSyncEnvelope = { """{"status":"ok","conversations":${conversationStore.listConversations().size}}""" }
    )

    private var generationJob: Job? = null

    init {
        val loaded = settingsStore.load()
        val lang = SharedLanguage.fromCode(loaded.settings.languagePreference)
        SharedI18n.currentLanguage = lang
        val hw = initialHardware ?: HardwareDetector.detect()
        val discovered = LocalModelScanner.scan(loaded.customModelFolders.map(::File), userHome = userHome)
        val catalog = HardwareDetector.curatedDesktopCatalog(hw)
        val convs = conversationStore.listConversations()
        val firstConvId = convs.firstOrNull()?.id
        val msgs = if (firstConvId != null) conversationStore.listMessages(firstConvId) else emptyList()
        val activeModel = discovered.firstOrNull { it.file.absolutePath == loaded.activeModelPath }?.model
            ?: discovered.firstOrNull()?.model
        val watchedStatuses = loaded.watchedFolders.map { folderRag.folderStatus(it) }

        val detectedEngines = engine.detectInstalledBinaries(loaded)
        _state.value = DesktopUiState(
            prefs = loaded,
            language = lang,
            hardware = hw,
            discoveredModels = discovered,
            catalogModels = catalog,
            recommendedModels = catalog.take(3),
            activeModel = activeModel,
            engineStatus = activeModel?.name ?: "",
            detectedEngines = detectedEngines,
            conversations = convs,
            activeConversationId = firstConvId,
            messages = msgs,
            showFirstRunWizard = !loaded.firstRunCompleted && activeModel == null,
            watchedFolders = watchedStatuses,
            apiServerKey = apiServer.apiKey
        )

        if (initialHardware == null &&
            loaded.connectionMode == EngineConnectionMode.MANAGED &&
            activeModel != null &&
            detectedEngines[loaded.activeEngine]?.isAvailable == true &&
            EngineLaunchSupport.isModelCompatibleWithEngine(activeModel, loaded.activeEngine)
        ) {
            engineCoordinator.selectModel(activeModel)
        }
    }

    fun updatePrefs(transform: (DesktopPreferences) -> DesktopPreferences) {
        val updated = transform(_state.value.prefs)
        settingsStore.save(updated)
        val lang = SharedLanguage.fromCode(updated.settings.languagePreference)
        SharedI18n.currentLanguage = lang
        _state.update {
            it.copy(prefs = updated, language = lang, detectedEngines = engine.detectInstalledBinaries(updated))
        }
    }

    // ---- Multi-engine & Model actions ----
    fun switchEngine(kind: DesktopEngineKind) = engineCoordinator.switchEngine(kind)
    fun installManagedEngine(kind: DesktopEngineKind) = engineCoordinator.installManagedEngine(kind)
    fun switchConnectionMode(mode: EngineConnectionMode) = engineCoordinator.switchConnectionMode(mode)
    fun selectEndpointFormat(format: ApiEndpointFormat) = engineCoordinator.selectEndpointFormat(format)
    fun probeExternalEndpoint() = engineCoordinator.probeExternalEndpoint()
    fun selectExternalModel(modelName: String) = engineCoordinator.selectExternalModel(modelName)
    fun selectModel(model: LlmModel) = engineCoordinator.selectModel(model)
    fun unloadModel() = engineCoordinator.unloadModel()
    fun importLocalGgufFile(file: File) = engineCoordinator.importLocalGgufFile(file)
    fun addModelFolder(folder: File) = engineCoordinator.addModelFolder(folder)
    fun removeModelFolder(path: String) = engineCoordinator.removeModelFolder(path)
    fun deleteLocalModel(discovered: DiscoveredLocalModel) = engineCoordinator.deleteLocalModel(discovered)
    fun assignModelDrafter(model: LlmModel, drafterFile: File?) = engineCoordinator.assignModelDrafter(model, drafterFile)
    fun lookupRemoteRepo(repoOrUrl: String) = engineCoordinator.lookupRemoteRepo(repoOrUrl)
    fun downloadRecommendedModel(rec: RecommendedModel) = engineCoordinator.downloadRecommendedModel(rec)
    fun downloadRemoteEntry(entry: RemoteGgufEntry) = engineCoordinator.downloadRemoteEntry(entry)
    fun cancelModelDownload(id: String) = engineCoordinator.cancelDownload(id)
    fun rescanLocalModels() = engineCoordinator.rescanLocalModels()

    // ---- Navigation & Conversations ----
    fun navigateTo(dest: DesktopDestination) = _state.update { it.copy(destination = dest) }

    fun newConversation() {
        val conv = Conversation(title = "New chat", modelId = _state.value.activeModel?.id ?: "local", systemPrompt = _state.value.prefs.systemPrompt)
        conversationStore.upsertConversation(conv)
        _state.update {
            it.copy(
                destination = DesktopDestination.CHAT,
                conversations = conversationStore.listConversations(),
                activeConversationId = conv.id,
                messages = emptyList(),
                streamingMessage = null,
                pendingAttachments = emptyList()
            )
        }
    }

    fun selectConversation(id: String) {
        val msgs = conversationStore.listMessages(id)
        _state.update { it.copy(destination = DesktopDestination.CHAT, activeConversationId = id, messages = msgs, streamingMessage = null) }
    }

    fun renameConversation(id: String, newTitle: String) {
        val clean = newTitle.trim().ifBlank { return }
        conversationStore.renameConversation(id, clean)
        _state.update { it.copy(conversations = conversationStore.listConversations()) }
    }

    fun deleteConversation(id: String) {
        conversationStore.deleteConversation(id)
        val remaining = conversationStore.listConversations()
        val nextId = if (_state.value.activeConversationId == id) remaining.firstOrNull()?.id else _state.value.activeConversationId
        val nextMsgs = if (nextId != null) conversationStore.listMessages(nextId) else emptyList()
        _state.update { it.copy(conversations = remaining, activeConversationId = nextId, messages = nextMsgs) }
    }

    fun forkConversationFrom(messageId: String) {
        val current = _state.value.messages
        val idx = current.indexOfFirst { it.id == messageId }
        if (idx < 0) return
        val parentTitle = _state.value.conversations.firstOrNull { it.id == _state.value.activeConversationId }?.title ?: "Chat"
        val forked = Conversation(title = "$parentTitle (branch)", modelId = _state.value.activeModel?.id ?: "local")
        conversationStore.upsertConversation(forked)
        current.take(idx + 1).forEach { msg ->
            conversationStore.upsertMessage(msg.copy(id = UUID.randomUUID().toString(), conversationId = forked.id))
        }
        _state.update {
            it.copy(
                conversations = conversationStore.listConversations(),
                activeConversationId = forked.id,
                messages = conversationStore.listMessages(forked.id)
            )
        }
    }

    fun addWatchedFolder(folder: File) {
        scope.launch {
            val status = folderRag.addAndIndexFolder(folder)
            val dirs = (_state.value.prefs.watchedFolders + status.path).distinct()
            updatePrefs { it.copy(watchedFolders = dirs) }
            _state.update { st -> st.copy(watchedFolders = dirs.map { folderRag.folderStatus(it) }) }
        }
    }

    fun sendMessage(rawInput: String) {
        val text = rawInput.trim()
        val attachments = _state.value.pendingAttachments
        if ((text.isEmpty() && attachments.isEmpty()) || _state.value.isGenerating) return
        val displayTitle = text.ifBlank { attachments.firstOrNull()?.fileName ?: "File" }
        val convId = _state.value.activeConversationId ?: run {
            val created = Conversation(title = displayTitle.take(42), modelId = _state.value.activeModel?.id ?: "local")
            conversationStore.upsertConversation(created)
            created.id
        }
        val storedText = text.ifEmpty { attachments.joinToString(", ") { it.fileName } }
        conversationStore.upsertMessage(
            ChatMessage(conversationId = convId, role = MessageRole.USER, content = storedText, attachment = attachments.firstOrNull())
        )
        val existingConv = _state.value.conversations.firstOrNull { it.id == convId }
        if (existingConv != null && (existingConv.title == "New chat" || existingConv.title.isBlank())) {
            conversationStore.renameConversation(convId, displayTitle.take(42))
        }
        val updatedMessages = conversationStore.listMessages(convId)
        val turnMessageId = UUID.randomUUID().toString()
        _state.update {
            it.copy(
                conversations = conversationStore.listConversations(),
                activeConversationId = convId,
                messages = updatedMessages,
                pendingAttachments = emptyList(),
                isGenerating = true,
                streamingMessage = ChatMessage(id = turnMessageId, conversationId = convId, role = MessageRole.ASSISTANT, content = "", isStreaming = true)
            )
        }
        generationJob = scope.launch {
            val loadError = engineCoordinator.ensureModelLoadedForTurn()
            if (loadError != null) {
                conversationStore.upsertMessage(
                    ChatMessage(id = turnMessageId, conversationId = convId, role = MessageRole.ASSISTANT, content = loadError)
                )
                _state.update {
                    it.copy(
                        messages = conversationStore.listMessages(convId),
                        streamingMessage = null,
                        isGenerating = false
                    )
                }
                return@launch
            }
            DesktopTurnRunner.runTurn(
                convId = convId,
                promptText = storedText,
                history = updatedMessages,
                attachments = attachments,
                baseSystemPrompt = _state.value.prefs.systemPrompt,
                settings = _state.value.prefs.settings,
                engine = engine,
                folderRag = folderRag,
                store = conversationStore,
                onEvidence = { ev -> _state.update { it.copy(ragEvidence = ev) } },
                onStreaming = { msg -> _state.update { it.copy(streamingMessage = msg) } },
                onFinished = { msgs -> _state.update { it.copy(messages = msgs, streamingMessage = null, isGenerating = false) } },
                mcpTools = mcpManager.activeTools(),
                toolTemplate = _state.value.activeModel?.toolCallTemplate ?: ToolCallTemplate.HERMES,
                onInvokeTool = { call ->
                    if (_state.value.activeConversationId == convId) mcpManager.callTool(call) else null
                },
                messageId = turnMessageId
            )
        }
    }

    fun stopGeneration() {
        mcpManager.cancelApproval()
        engine.stopGeneration()
        generationJob?.cancel()
        _state.update { it.copy(isGenerating = false) }
    }

    fun regenerateLastAssistant() {
        val convId = _state.value.activeConversationId ?: return
        val lastUser = _state.value.messages.lastOrNull { it.role == MessageRole.USER } ?: return
        conversationStore.deleteMessagesFrom(convId, lastUser.timestamp)
        _state.update { it.copy(messages = conversationStore.listMessages(convId)) }
        sendMessage(lastUser.content)
    }

    fun resolveDiffApproval(id: String, scopeChoice: ToolApprovalScope) {
        _state.update { st ->
            st.copy(
                pendingApprovals = st.pendingApprovals.map { item ->
                    if (item.id == id) {
                        val output = when (scopeChoice) {
                            ToolApprovalScope.ALLOW_ONCE -> "Applied once to ${item.targetPath}."
                            ToolApprovalScope.ALLOW_THIS_CHAT -> "Applied and allowed for this conversation."
                            ToolApprovalScope.REJECT -> "Rejected by user — no changes written."
                        }
                        item.copy(resolvedScope = scopeChoice, executionOutput = output)
                    } else item
                }
            )
        }
    }

    fun toggleStdioMcp() {
        scope.launch {
            if (_state.value.stdioMcpRunning) {
                mcpManager.stopStdio()
                _state.update { it.copy(stdioMcpRunning = false, stdioMcpToolsCount = 0) }
            } else {
                val res = mcpManager.startStdio(_state.value.prefs.stdioMcpCommand)
                _state.update { it.copy(stdioMcpRunning = res.isSuccess, stdioMcpToolsCount = res.getOrNull()?.size ?: 0) }
            }
        }
    }

    fun toggleRemoteMcp() {
        scope.launch {
            if (_state.value.remoteMcpConnected) {
                mcpManager.disconnectRemote()
                _state.update { it.copy(remoteMcpConnected = false, remoteMcpToolsCount = 0, remoteMcpStatus = "") }
            } else {
                val res = mcpManager.connectRemote(_state.value.prefs.remoteMcpUrl, _state.value.prefs.mcpBearerToken)
                _state.update {
                    it.copy(
                        remoteMcpConnected = res.isSuccess,
                        remoteMcpToolsCount = res.getOrNull()?.size ?: 0,
                        remoteMcpStatus = res.exceptionOrNull()?.message.orEmpty()
                    )
                }
            }
        }
    }

    fun setLocalApiEnabled(enabled: Boolean) {
        updatePrefs { it.copy(apiServerEnabled = enabled) }
        if (enabled) {
            runCatching { apiServer.start() }
        } else apiServer.stop()
        _state.update { it.copy(apiServerRunning = apiServer.isRunning) }
    }

    fun setLanP2pEnabled(enabled: Boolean) {
        updatePrefs { it.copy(lanP2pEnabled = enabled) }
        val info = if (enabled) runCatching { lanP2p.start() }.getOrNull() else { lanP2p.stop(); null }
        _state.update { it.copy(lanPairing = info) }
    }

    fun setSearchQuery(q: String) = _state.update { it.copy(searchQuery = q) }
    fun addAttachment(att: ChatAttachment) = _state.update { it.copy(pendingAttachments = it.pendingAttachments + att) }
    fun removeAttachment(uri: String) = _state.update { it.copy(pendingAttachments = it.pendingAttachments.filterNot { a -> a.uriString == uri }) }
    fun toggleSidebar() = _state.update { it.copy(sidebarVisible = !it.sidebarVisible) }
    fun toggleInspector(tab: InspectorTab? = null) = _state.update {
        val open = if (tab != null && (!it.inspectorOpen || it.inspectorTab != tab)) true else !it.inspectorOpen
        it.copy(inspectorOpen = open, inspectorTab = tab ?: it.inspectorTab)
    }
    fun setInspectorTab(tab: InspectorTab) = _state.update { it.copy(inspectorTab = tab, inspectorOpen = true) }
    fun setSettingsModal(show: Boolean) = _state.update { it.copy(showSettingsModal = show) }
    fun setCommandPalette(show: Boolean) = _state.update { it.copy(showCommandPalette = show) }
    fun dismissFirstRunWizard() {
        updatePrefs { it.copy(firstRunCompleted = true) }
        _state.update { it.copy(showFirstRunWizard = false) }
    }

    override fun close() {
        stopGeneration()
        apiServer.stop()
        lanP2p.stop()
        mcpManager.close()
        folderRag.close()
        conversationStore.close()
    }
}
