package com.localllm.desktop.state

import com.localllm.android.model.LlmModel
import com.localllm.desktop.engine.ApiEndpointFormat
import com.localllm.desktop.engine.DesktopEngineKind
import com.localllm.desktop.engine.DesktopEngineProvisioner
import com.localllm.desktop.engine.EngineConnectionMode
import com.localllm.desktop.engine.MultiEngineManager
import com.localllm.desktop.hardware.DiscoveredLocalModel
import com.localllm.desktop.hardware.HuggingFaceModelResolver
import com.localllm.desktop.hardware.LocalModelScanner
import com.localllm.desktop.hardware.RecommendedModel
import com.localllm.desktop.hardware.RemoteGgufEntry
import com.localllm.shared.core.engine.SharedModelDownloader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

/**
 * Cohesive coordinator for multi-engine switching (llama.cpp / PolyStrata / vLLM),
 * 5-format API endpoint probing, local model management, and HF downloads.
 */
internal class DesktopEngineCoordinator(
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<DesktopUiState>,
    private val engine: MultiEngineManager,
    private val downloader: SharedModelDownloader,
    private val hfResolver: HuggingFaceModelResolver,
    private val provisioner: DesktopEngineProvisioner = DesktopEngineProvisioner(),
    private val updatePrefs: ((DesktopPreferences) -> DesktopPreferences) -> Unit
) {
    fun installManagedEngine(kind: DesktopEngineKind) {
        scope.launch {
            provisioner.install(kind) { prog ->
                state.update { it.copy(engineInstallProgress = prog) }
            }
            state.update { it.copy(detectedEngines = engine.detectInstalledBinaries(it.prefs)) }
        }
    }
    fun switchEngine(kind: DesktopEngineKind) {
        updatePrefs { it.copy(activeEngine = kind, connectionMode = EngineConnectionMode.MANAGED) }
        scope.launch {
            engine.unloadModel()
            state.update { it.copy(isModelLoaded = false, engineStatus = "${kind.label} selected") }
        }
    }

    fun switchConnectionMode(mode: EngineConnectionMode) {
        updatePrefs { it.copy(connectionMode = mode) }
        if (mode == EngineConnectionMode.EXTERNAL_ENDPOINT) {
            scope.launch { engine.unloadModel() }
            state.update { it.copy(isModelLoaded = false) }
        }
    }

    fun selectEndpointFormat(format: ApiEndpointFormat) {
        updatePrefs {
            it.copy(
                connectionMode = EngineConnectionMode.EXTERNAL_ENDPOINT,
                endpointFormat = format,
                externalBaseUrl = format.defaultBaseUrl
            )
        }
        state.update { it.copy(endpointProbe = null) }
    }

    fun probeExternalEndpoint() {
        val prefs = state.value.prefs
        state.update { it.copy(isProbingEndpoint = true) }
        scope.launch {
            val res = engine.probeExternalEndpoint(prefs.endpointFormat, prefs.externalBaseUrl, prefs.externalApiKey)
            state.update { st ->
                val autoModel = if (res.ok && res.models.isNotEmpty()) {
                    LlmModel(res.models.first(), res.models.first(), res.format.label, res.models.first(), sizeBytes = 0L, isDownloaded = true)
                } else st.activeModel
                st.copy(
                    isProbingEndpoint = false,
                    endpointProbe = res,
                    activeModel = autoModel,
                    isModelLoaded = res.ok && autoModel != null,
                    engineStatus = res.message
                )
            }
        }
    }

    fun selectExternalModel(modelName: String) {
        val format = state.value.prefs.endpointFormat
        selectModel(LlmModel(modelName, modelName, format.label, modelName, sizeBytes = 0L, isDownloaded = true))
    }

    fun selectModel(model: LlmModel) {
        updatePrefs {
            it.copy(
                activeModelPath = model.localFilePath.orEmpty(),
                activeMmprojPath = model.localMmprojPath ?: it.activeMmprojPath,
                firstRunCompleted = true
            )
        }
        state.update {
            it.copy(
                activeModel = model,
                isModelLoading = true,
                isModelLoaded = false,
                showFirstRunWizard = false,
                engineStatus = "Loading ${model.name}…"
            )
        }
        scope.launch {
            val status = engine.loadModel(model, state.value.prefs.settings)
            state.update {
                it.copy(isModelLoading = false, isModelLoaded = engine.isModelLoaded, engineStatus = status)
            }
        }
    }

    fun unloadModel() {
        scope.launch {
            engine.unloadModel()
            state.update { it.copy(isModelLoaded = false, isModelLoading = false, engineStatus = "Unloaded") }
        }
    }

    fun importLocalGgufFile(file: File) {
        val parent = file.parentFile ?: return
        addModelFolder(parent)
        rescanLocalModels()
        state.value.discoveredModels.firstOrNull { it.file.absolutePath == file.absolutePath }?.let { selectModel(it.model) }
    }

    fun addModelFolder(folder: File) {
        if (!folder.isDirectory) return
        val path = runCatching { folder.canonicalPath }.getOrDefault(folder.absolutePath)
        val dirs = (state.value.prefs.customModelFolders + path).distinct()
        updatePrefs { it.copy(customModelFolders = dirs) }
        rescanLocalModels()
    }

    fun removeModelFolder(path: String) {
        val dirs = state.value.prefs.customModelFolders.filterNot { it == path }
        updatePrefs { it.copy(customModelFolders = dirs) }
        rescanLocalModels()
    }

    fun deleteLocalModel(discovered: DiscoveredLocalModel) {
        if (engine.activeModel?.localFilePath == discovered.file.absolutePath) unloadModel()
        downloader.deleteFileAndPartial(discovered.file)
        rescanLocalModels()
        if (state.value.activeModel?.localFilePath == discovered.file.absolutePath) {
            state.update { it.copy(activeModel = state.value.discoveredModels.firstOrNull()?.model, isModelLoaded = false) }
        }
    }

    fun lookupRemoteRepo(repoOrUrl: String) {
        state.update { it.copy(remoteLookupLoading = true, remoteLookupError = null, remoteLookupResults = emptyList()) }
        scope.launch {
            hfResolver.resolve(repoOrUrl, state.value.prefs.settings.hfToken).fold(
                onSuccess = { list -> state.update { it.copy(remoteLookupLoading = false, remoteLookupResults = list) } },
                onFailure = { err -> state.update { it.copy(remoteLookupLoading = false, remoteLookupError = err.message) } }
            )
        }
    }

    fun downloadRecommendedModel(rec: RecommendedModel) =
        downloadUrl(rec.model.id, rec.model.mainModelUrl, rec.model.fileName, null, true, rec.model)

    fun downloadRemoteEntry(entry: RemoteGgufEntry) =
        downloadUrl(entry.fileName, entry.downloadUrl, entry.fileName, entry.sha256, !entry.isMmproj, null)

    fun cancelDownload(id: String) = downloader.cancel(id)

    fun rescanLocalModels() {
        val found = LocalModelScanner.scan(state.value.prefs.customModelFolders.map(::File))
        state.update { it.copy(discoveredModels = found) }
    }

    private fun downloadUrl(
        downloadId: String,
        url: String,
        fileName: String,
        expectedSha256: String?,
        autoLoad: Boolean,
        baseModel: LlmModel?
    ) {
        val targetFile = File(LocalModelScanner.offconModelsDir(), fileName)
        scope.launch {
            val result = downloader.download(downloadId, url, targetFile, expectedSha256, state.value.prefs.settings.hfToken) { p ->
                state.update { it.copy(downloadProgress = it.downloadProgress + (downloadId to p)) }
            }
            if (result.isSuccess) {
                rescanLocalModels()
                if (autoLoad) {
                    val discovered = state.value.discoveredModels.firstOrNull { it.file.absolutePath == targetFile.absolutePath }?.model
                    val modelToLoad = discovered ?: baseModel?.copy(isDownloaded = true, localFilePath = targetFile.absolutePath)
                    if (modelToLoad != null) selectModel(modelToLoad)
                }
            }
        }
    }
}
