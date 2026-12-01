package com.localllm.desktop.state

import com.localllm.android.model.ChatAttachment
import com.localllm.android.model.ChatMessage
import com.localllm.android.model.Conversation
import com.localllm.android.model.LlmModel
import com.localllm.android.model.MessageRole
import com.localllm.desktop.engine.DesktopLlamaServerEngine
import com.localllm.desktop.hardware.DiscoveredLocalModel
import com.localllm.desktop.hardware.HardwareDetector
import com.localllm.desktop.hardware.HardwareProfile
import com.localllm.desktop.hardware.HuggingFaceModelResolver
import com.localllm.desktop.hardware.LocalModelScanner
import com.localllm.desktop.hardware.RecommendedModel
import com.localllm.desktop.hardware.RemoteGgufEntry
import com.localllm.desktop.mcp.StdioMcpHost
import com.localllm.desktop.mcp.ToolApprovalScope
import com.localllm.desktop.p2p.LanP2pBridge
import com.localllm.desktop.rag.DesktopFolderRag
import com.localllm.shared.core.SharedI18n
import com.localllm.shared.core.SharedLanguage
import com.localllm.shared.core.crypto.AesGcmCipher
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
 * Cohesive desktop application state coordinator owning persistence, engine lifecycle,
 * model management, folder RAG, stdio MCP, local API server, and opt-in QR LAN P2P.
 */
class DesktopWorkspaceController(
    private val dataDir: File = DesktopSettingsStore.defaultConfigDir(),
    initialHardware: HardwareProfile? = null
) : AutoCloseable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val key = AesGcmCipher.loadOrCreateKeyFile(File(dataDir, "desktop.key"))
    private val settingsStore = DesktopSettingsStore(dataDir, key)
    private val conversationStore = EncryptedConversationStore(File(dataDir, "conversations.db"), key)
    private val downloader = SharedModelDownloader()
    private val hfResolver = HuggingFaceModelResolver()
    private val stdioMcp = StdioMcpHost()

    private val _state = MutableStateFlow(DesktopUiState())
    val state: StateFlow<DesktopUiState> = _state.asStateFlow()

    val engine: DesktopLlamaServerEngine = DesktopLlamaServerEngine(
        binaryPathProvider = { _state.value.prefs.llamaServerBinaryPath },
        backendProvider = { _state.value.prefs.computeBackend }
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
        val discovered = LocalModelScanner.scan(loaded.customModelFolders.map(::File))
        val catalog = HardwareDetector.curatedDesktopCatalog(hw)
        val convs = conversationStore.listConversations()
        val firstConvId = convs.firstOrNull()?.id
        val msgs = if (firstConvId != null) conversationStore.listMessages(firstConvId) else emptyList()
        val activeModel = discovered.firstOrNull { it.file.absolutePath == loaded.activeModelPath }?.model
            ?: discovered.firstOrNull()?.model
        val watchedStatuses = loaded.watchedFolders.map { folderRag.folderStatus(it) }

        _state.value = DesktopUiState(
            prefs = loaded,
            language = lang,
            hardware = hw,
            discoveredModels = discovered,
            catalogModels = catalog,
            recommendedModels = catalog.take(3),
            activeModel = activeModel,
            engineStatus = activeModel?.name ?: "",
            conversations = convs,
            activeConversationId = firstConvId,
            messages = msgs,
            showFirstRunWizard = !loaded.firstRunCompleted && activeModel == null,
            watchedFolders = watchedStatuses,
            apiServerKey = apiServer.apiKey
        )
    }

    fun updatePrefs(transform: (DesktopPreferences) -> DesktopPreferences) {
        val updated = transform(_state.value.prefs)
        settingsStore.save(updated)
        val lang = SharedLanguage.fromCode(updated.settings.languagePreference)
        SharedI18n.currentLanguage = lang
        _state.update { it.copy(prefs = updated, language = lang) }
    }

    fun navigateTo(dest: DesktopDestination) = _state.update { it.copy(destination = dest) }

    fun newConversation() {
        val modelId = _state.value.activeModel?.id ?: "local"
        val conv = Conversation(title = "New chat", modelId = modelId, systemPrompt = _state.value.prefs.systemPrompt)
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

    fun selectModel(model: LlmModel) {
        updatePrefs {
            it.copy(
                activeModelPath = model.localFilePath.orEmpty(),
                activeMmprojPath = model.localMmprojPath ?: it.activeMmprojPath,
                firstRunCompleted = true
            )
        }
        _state.update {
            it.copy(
                activeModel = model,
                isModelLoading = true,
                isModelLoaded = false,
                showFirstRunWizard = false,
                engineStatus = "Loading ${model.name}…"
            )
        }
        scope.launch {
            val status = engine.loadModel(model, _state.value.prefs.settings)
            _state.update {
                it.copy(
                    isModelLoading = false,
                    isModelLoaded = engine.isModelLoaded,
                    engineStatus = status
                )
            }
        }
    }

    fun unloadModel() {
        scope.launch {
            engine.unloadModel()
            _state.update { it.copy(isModelLoaded = false, isModelLoading = false, engineStatus = "Unloaded") }
        }
    }

    fun importLocalGgufFile(file: File) {
        val parent = file.parentFile ?: return
        addModelFolder(parent)
        rescanLocalModels()
        val found = _state.value.discoveredModels.firstOrNull { it.file.absolutePath == file.absolutePath }
        if (found != null) selectModel(found.model)
    }

    fun addModelFolder(folder: File) {
        if (!folder.isDirectory) return
        val path = runCatching { folder.canonicalPath }.getOrDefault(folder.absolutePath)
        val dirs = (_state.value.prefs.customModelFolders + path).distinct()
        updatePrefs { it.copy(customModelFolders = dirs) }
        rescanLocalModels()
    }

    fun removeModelFolder(path: String) {
        val dirs = _state.value.prefs.customModelFolders.filterNot { it == path }
        updatePrefs { it.copy(customModelFolders = dirs) }
        rescanLocalModels()
    }

    fun deleteLocalModel(discovered: DiscoveredLocalModel) {
        if (engine.activeModel?.localFilePath == discovered.file.absolutePath) unloadModel()
        downloader.deleteFileAndPartial(discovered.file)
        rescanLocalModels()
        if (_state.value.activeModel?.localFilePath == discovered.file.absolutePath) {
            _state.update { it.copy(activeModel = _state.value.discoveredModels.firstOrNull()?.model, isModelLoaded = false) }
        }
    }

    fun lookupRemoteRepo(repoOrUrl: String) {
        _state.update { it.copy(remoteLookupLoading = true, remoteLookupError = null, remoteLookupResults = emptyList()) }
        scope.launch {
            val res = hfResolver.resolve(repoOrUrl, _state.value.prefs.settings.hfToken)
            res.fold(
                onSuccess = { list -> _state.update { it.copy(remoteLookupLoading = false, remoteLookupResults = list) } },
                onFailure = { err -> _state.update { it.copy(remoteLookupLoading = false, remoteLookupError = err.message) } }
            )
        }
    }

    fun downloadRecommendedModel(rec: RecommendedModel) {
        downloadUrlToModels(rec.model.id, rec.model.mainModelUrl, rec.model.fileName, expectedSha256 = null, autoLoad = true, baseModel = rec.model)
    }

    fun downloadRemoteEntry(entry: RemoteGgufEntry) {
        downloadUrlToModels(entry.fileName, entry.downloadUrl, entry.fileName, expectedSha256 = entry.sha256, autoLoad = !entry.isMmproj, baseModel = null)
    }

    private fun downloadUrlToModels(
        downloadId: String,
        url: String,
        fileName: String,
        expectedSha256: String?,
        autoLoad: Boolean,
        baseModel: LlmModel?
    ) {
        val targetFile = File(LocalModelScanner.offconModelsDir(), fileName)
        scope.launch {
            val result = downloader.download(
                downloadId = downloadId,
                url = url,
                targetFile = targetFile,
                expectedSha256 = expectedSha256,
                hfToken = _state.value.prefs.settings.hfToken
            ) { progress ->
                _state.update { it.copy(downloadProgress = it.downloadProgress + (downloadId to progress)) }
            }
            if (result.isSuccess) {
                rescanLocalModels()
                if (autoLoad) {
                    val discovered = _state.value.discoveredModels.firstOrNull { it.file.absolutePath == targetFile.absolutePath }?.model
                    val modelToLoad = discovered ?: baseModel?.copy(isDownloaded = true, localFilePath = targetFile.absolutePath)
                    if (modelToLoad != null) selectModel(modelToLoad)
                }
            }
        }
    }

    fun cancelModelDownload(id: String) = downloader.cancel(id)

    fun rescanLocalModels() {
        val found = LocalModelScanner.scan(_state.value.prefs.customModelFolders.map(::File))
        _state.update { it.copy(discoveredModels = found) }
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
        if (text.isEmpty() || _state.value.isGenerating) return
        val convId = _state.value.activeConversationId ?: run {
            val created = Conversation(title = text.take(42), modelId = _state.value.activeModel?.id ?: "local")
            conversationStore.upsertConversation(created)
            created.id
        }
        val attachments = _state.value.pendingAttachments
        conversationStore.upsertMessage(
            ChatMessage(conversationId = convId, role = MessageRole.USER, content = text, attachment = attachments.firstOrNull())
        )
        val existingConv = _state.value.conversations.firstOrNull { it.id == convId }
        if (existingConv != null && (existingConv.title == "New chat" || existingConv.title.isBlank())) {
            conversationStore.renameConversation(convId, text.take(42))
        }
        val updatedMessages = conversationStore.listMessages(convId)
        _state.update {
            it.copy(
                conversations = conversationStore.listConversations(),
                activeConversationId = convId,
                messages = updatedMessages,
                pendingAttachments = emptyList(),
                isGenerating = true,
                streamingMessage = ChatMessage(conversationId = convId, role = MessageRole.ASSISTANT, content = "", isStreaming = true)
            )
        }

        generationJob = scope.launch {
            DesktopTurnRunner.runTurn(
                convId = convId,
                promptText = text,
                history = updatedMessages,
                attachments = attachments,
                baseSystemPrompt = _state.value.prefs.systemPrompt,
                settings = _state.value.prefs.settings,
                engine = engine,
                folderRag = folderRag,
                store = conversationStore,
                onEvidence = { ev -> _state.update { it.copy(ragEvidence = ev) } },
                onStreaming = { msg -> _state.update { it.copy(streamingMessage = msg) } },
                onFinished = { msgs -> _state.update { it.copy(messages = msgs, streamingMessage = null, isGenerating = false) } }
            )
        }
    }

    fun stopGeneration() {
        generationJob?.cancel()
        engine.stopGeneration()
        _state.update { it.copy(isGenerating = false, streamingMessage = null) }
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
        if (_state.value.stdioMcpRunning) {
            stdioMcp.stop()
            _state.update { it.copy(stdioMcpRunning = false, stdioMcpToolsCount = 0) }
        } else {
            val cmd = _state.value.prefs.stdioMcpCommand
            scope.launch {
                val res = stdioMcp.start(cmd)
                _state.update { it.copy(stdioMcpRunning = res.isSuccess, stdioMcpToolsCount = res.getOrNull()?.size ?: 0) }
            }
        }
    }

    fun setLocalApiEnabled(enabled: Boolean) {
        updatePrefs { it.copy(apiServerEnabled = enabled) }
        if (enabled) {
            val host = if (_state.value.prefs.apiServerBindLan) "0.0.0.0" else "127.0.0.1"
            runCatching { apiServer.start(host = host, port = SharedOllamaApiServer.DEFAULT_PORT) }
        } else {
            apiServer.stop()
        }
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
        stdioMcp.close()
        folderRag.close()
        conversationStore.close()
    }
}
