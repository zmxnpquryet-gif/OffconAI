package com.localllm.desktop.state

import com.localllm.android.model.LlmModel
import com.localllm.desktop.engine.ApiEndpointFormat
import com.localllm.desktop.engine.DesktopEngineKind
import com.localllm.desktop.engine.DesktopEngineProvisioner
import com.localllm.desktop.engine.EngineConnectionMode
import com.localllm.desktop.engine.EngineLaunchSupport
import com.localllm.desktop.engine.MultiEngineManager
import com.localllm.desktop.hardware.DiscoveredLocalModel
import com.localllm.desktop.hardware.HuggingFaceModelResolver
import com.localllm.desktop.hardware.LocalModelScanner
import com.localllm.desktop.hardware.RecommendedModel
import com.localllm.desktop.hardware.RemoteGgufEntry
import com.localllm.desktop.i18n.DesktopStrings
import com.localllm.shared.core.engine.SharedModelDownloader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/**
 * Cohesive coordinator for multi-engine switching (llama.cpp / mistral.rs / PolyStrata / vLLM),
 * 6-format API endpoint probing, serialized model loading, and HF downloads.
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
    private val loadMutex = Mutex()
    @Volatile private var activeLoadJob: Job? = null

    fun installManagedEngine(kind: DesktopEngineKind) {
        scope.launch {
            provisioner.install(kind, state.value.hardware) { prog ->
                state.update { it.copy(engineInstallProgress = prog) }
            }
            state.update { it.copy(detectedEngines = engine.detectInstalledBinaries(it.prefs)) }
        }
    }

    fun switchEngine(kind: DesktopEngineKind) {
        activeLoadJob?.cancel()
        updatePrefs { it.copy(activeEngine = kind, connectionMode = EngineConnectionMode.MANAGED) }
        val currentModel = state.value.activeModel
        val available = state.value.detectedEngines[kind]?.isAvailable == true
        activeLoadJob = scope.launch {
            loadMutex.withLock {
                engine.unloadModel()
                if (available && currentModel != null && EngineLaunchSupport.isModelCompatibleWithEngine(currentModel, kind)) {
                    loadModelInternal(currentModel)
                } else {
                    val statusMsg = if (!available) {
                        "${kind.label} 미설치 — 설정 → 엔진 · GPU에서 설치하세요"
                    } else {
                        "${kind.label} selected"
                    }
                    state.update {
                        it.copy(isModelLoaded = false, isModelLoading = false, engineStatus = statusMsg)
                    }
                }
            }
        }
    }

    fun switchConnectionMode(mode: EngineConnectionMode) {
        updatePrefs { it.copy(connectionMode = mode) }
        if (mode == EngineConnectionMode.EXTERNAL_ENDPOINT) {
            activeLoadJob?.cancel()
            scope.launch { engine.unloadModel() }
            state.update { it.copy(isModelLoaded = false, isModelLoading = false) }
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
        activeLoadJob?.cancel()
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
        activeLoadJob = scope.launch {
            loadMutex.withLock {
                loadModelInternal(model)
            }
        }
    }

    fun loadCatalogModel(rec: RecommendedModel) {
        val targetEngine = rec.engineKind
        val detected = state.value.detectedEngines[targetEngine]
        if (detected?.isAvailable == true && state.value.prefs.activeEngine != targetEngine) {
            updatePrefs { it.copy(activeEngine = targetEngine, connectionMode = EngineConnectionMode.MANAGED) }
        }
        selectModel(rec.model)
    }

    /**
     * Ensures an active engine/model is loaded before running an inference turn:
     * joins any in-flight startup load, or auto-loads [DesktopUiState.activeModel] on demand.
     * Returns `null` when ready, or a human-readable diagnostic error message.
     */
    suspend fun ensureModelLoadedForTurn(): String? {
        if (engine.isModelLoaded) return null
        runCatching { activeLoadJob?.join() }
        if (engine.isModelLoaded) return null

        val st = state.value
        val strings = DesktopStrings.of(st.language)
        if (st.prefs.connectionMode == EngineConnectionMode.EXTERNAL_ENDPOINT) {
            val base = st.prefs.externalBaseUrl.ifBlank { st.prefs.endpointFormat.defaultBaseUrl }
            val probe = engine.probeExternalEndpoint(st.prefs.endpointFormat, base, st.prefs.externalApiKey)
            if (!probe.ok) return "${st.prefs.endpointFormat.label}: ${probe.message}"
            val target = st.activeModel ?: probe.models.firstOrNull()?.let { name ->
                LlmModel(name, name, st.prefs.endpointFormat.label, name, sizeBytes = 0L, isDownloaded = true)
            } ?: return strings.noModelLoaded
            return loadMutex.withLock {
                loadModelInternal(target)
                if (engine.isModelLoaded) null else state.value.engineStatus
            }
        }

        val model = st.activeModel ?: return strings.noModelLoaded
        val kind = st.prefs.activeEngine
        if (st.detectedEngines[kind]?.isAvailable != true) {
            return "${kind.label} 엔진이 설치되어 있지 않습니다. 설정 → 엔진 · GPU에서 설치하거나 내장 엔진(llama.cpp · mistral.rs)을 선택하세요."
        }
        return loadMutex.withLock {
            if (!engine.isModelLoaded) {
                loadModelInternal(model)
            }
            if (engine.isModelLoaded) null else state.value.engineStatus.ifBlank { "Failed to load ${model.name} on ${kind.label}." }
        }
    }

    private suspend fun loadModelInternal(model: LlmModel) {
        state.update {
            it.copy(
                activeModel = model,
                isModelLoading = true,
                isModelLoaded = false,
                engineStatus = "Loading ${model.name}…"
            )
        }
        val status = engine.loadModel(model, state.value.prefs.settings)
        state.update {
            it.copy(isModelLoading = false, isModelLoaded = engine.isModelLoaded, engineStatus = status)
        }
    }

    fun unloadModel() {
        activeLoadJob?.cancel()
        scope.launch {
            loadMutex.withLock {
                engine.unloadModel()
                state.update { it.copy(isModelLoaded = false, isModelLoading = false, engineStatus = "Unloaded") }
            }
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

    fun downloadRecommendedModel(rec: RecommendedModel) {
        if (!rec.isDirectDownload) {
            loadCatalogModel(rec)
            return
        }
        downloadUrl(rec.model.id, rec.model.mainModelUrl, rec.model.fileName, null, true, rec.model, rec.engineKind)
    }

    fun assignModelDrafter(model: LlmModel, drafterFile: File?) {
        val modelPath = model.localFilePath.orEmpty()
        val drafterPath = drafterFile?.takeIf { it.isFile }?.absolutePath
        updatePrefs { prefs ->
            val updatedMap = prefs.modelDrafterOverrides.toMutableMap()
            if (modelPath.isNotBlank()) {
                if (drafterPath != null) updatedMap[modelPath] = drafterPath
                else updatedMap.remove(modelPath)
            }
            val nextGlobal = if (state.value.activeModel?.localFilePath == modelPath) drafterPath.orEmpty() else prefs.activeDrafterPath
            prefs.copy(modelDrafterOverrides = updatedMap, activeDrafterPath = nextGlobal)
        }
        val updatedModel = model.copy(
            localMtpDrafterPath = drafterPath,
            mtpDrafterFileName = drafterFile?.name,
            supportsMtp = drafterPath != null || model.supportsMtp,
            isMtpDownloaded = drafterPath != null
        )
        rescanLocalModels()
        if (state.value.activeModel?.localFilePath == modelPath) {
            state.update { it.copy(activeModel = updatedModel) }
            if (state.value.isModelLoaded) selectModel(updatedModel)
        }
    }

    fun downloadRemoteEntry(entry: RemoteGgufEntry) =
        downloadUrl(entry.fileName, entry.downloadUrl, entry.fileName, entry.sha256, !entry.isMmproj, null, null)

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
        baseModel: LlmModel?,
        preferredEngine: DesktopEngineKind?
    ) {
        val targetFile = File(LocalModelScanner.offconModelsDir(), fileName)
        scope.launch {
            val result = downloader.download(downloadId, url, targetFile, expectedSha256, state.value.prefs.settings.hfToken) { p ->
                state.update { it.copy(downloadProgress = it.downloadProgress + (downloadId to p)) }
            }
            if (result.isSuccess) {
                var mmprojLocalPath: String? = null
                var drafterLocalPath: String? = null
                val hfToken = state.value.prefs.settings.hfToken
                if (baseModel != null) {
                    if (baseModel.visionTowerUrl.isNotBlank()) {
                        val mmName = baseModel.mmprojFileName ?: baseModel.visionTowerUrl.substringAfterLast('/')
                        val mmTarget = File(LocalModelScanner.offconModelsDir(), mmName)
                        if (!mmTarget.isFile) {
                            downloader.download("$downloadId-mmproj", baseModel.visionTowerUrl, mmTarget, null, hfToken) {}
                        }
                        if (mmTarget.isFile) mmprojLocalPath = mmTarget.absolutePath
                    }
                    if (baseModel.mtpDrafterUrl.isNotBlank()) {
                        val drName = baseModel.mtpDrafterFileName ?: baseModel.mtpDrafterUrl.substringAfterLast('/')
                        val drTarget = File(LocalModelScanner.offconModelsDir(), drName)
                        if (!drTarget.isFile) {
                            downloader.download("$downloadId-mtp", baseModel.mtpDrafterUrl, drTarget, null, hfToken) {}
                        }
                        if (drTarget.isFile) drafterLocalPath = drTarget.absolutePath
                    }
                }
                rescanLocalModels()
                if (autoLoad) {
                    val discovered = state.value.discoveredModels.firstOrNull { it.file.absolutePath == targetFile.absolutePath }?.model
                    val modelToLoad = (discovered ?: baseModel?.copy(isDownloaded = true, localFilePath = targetFile.absolutePath))?.let { m ->
                        m.copy(
                            localMmprojPath = mmprojLocalPath ?: m.localMmprojPath,
                            isVisionDownloaded = (mmprojLocalPath ?: m.localMmprojPath) != null,
                            localMtpDrafterPath = drafterLocalPath ?: m.localMtpDrafterPath,
                            isMtpDownloaded = (drafterLocalPath ?: m.localMtpDrafterPath) != null || m.isMtpDownloaded,
                            supportsMtp = m.supportsMtp || drafterLocalPath != null
                        )
                    }
                    if (modelToLoad != null) {
                        if (preferredEngine != null && state.value.detectedEngines[preferredEngine]?.isAvailable == true && state.value.prefs.activeEngine != preferredEngine) {
                            updatePrefs { it.copy(activeEngine = preferredEngine, connectionMode = EngineConnectionMode.MANAGED) }
                        }
                        selectModel(modelToLoad)
                    }
                }
            }
        }
    }
}
