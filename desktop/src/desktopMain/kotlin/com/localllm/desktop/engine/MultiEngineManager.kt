package com.localllm.desktop.engine

import com.localllm.android.engine.GenerationChunk
import com.localllm.android.model.GenerationSettings
import com.localllm.android.model.LlmModel
import com.localllm.desktop.state.DesktopPreferences
import com.localllm.shared.core.SharedLog
import com.localllm.shared.core.engine.EngineChatMessage
import com.localllm.shared.core.engine.SharedLlmEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.ServerSocket
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Multi-engine runtime manager for OffconAI Desktop.
 *
 * Switches cleanly between:
 *  - Managed local engines: [DesktopEngineKind.LLAMA_CPP], [DesktopEngineKind.STRATA],
 *    [DesktopEngineKind.POLYSTRATA], [DesktopEngineKind.VLLM]
 *  - External API endpoints in 6 formats: Ollama, LM Studio, llama.cpp, Strata, PolyStrata, vLLM
 */
class MultiEngineManager(
    private val prefsProvider: () -> DesktopPreferences,
    private val streamClient: OpenAiCompatibleStreamClient = OpenAiCompatibleStreamClient(),
    private val healthHttp: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()
) : SharedLlmEngine {

    private val lifecycleMutex = Mutex()
    private val epoch = AtomicLong(0L)
    private val logTail = ArrayDeque<String>(200)

    @Volatile private var process: Process? = null
    @Volatile private var managedPort: Int = 0
    @Volatile private var runningKind: DesktopEngineKind? = null
    @Volatile private var _activeModel: LlmModel? = null
    @Volatile private var servedModelId: String? = null
    @Volatile private var externalReady: Boolean = false

    override val activeModel: LlmModel? get() = _activeModel
    override val isModelLoaded: Boolean
        get() {
            val prefs = prefsProvider()
            return when (prefs.connectionMode) {
                EngineConnectionMode.MANAGED -> process?.isAlive == true && _activeModel != null
                EngineConnectionMode.EXTERNAL_ENDPOINT -> externalReady && _activeModel != null
            }
        }

    val recentLogs: List<String> get() = synchronized(logTail) { logTail.toList() }

    init {
        Runtime.getRuntime().addShutdownHook(Thread { stopSubprocessSync() })
    }

    fun detectInstalledBinaries(prefs: DesktopPreferences): Map<DesktopEngineKind, DetectedEngineInfo> =
        DesktopEngineKind.entries.associateWith { kind -> detectEngine(kind, prefs) }

    fun detectEngine(kind: DesktopEngineKind, prefs: DesktopPreferences): DetectedEngineInfo {
        val (file, origin) = resolveBinaryWithOrigin(kind, prefs)
        return DetectedEngineInfo(kind = kind, binaryPath = file?.absolutePath, origin = origin)
    }

    suspend fun probeExternalEndpoint(
        format: ApiEndpointFormat,
        baseUrl: String,
        apiKey: String?
    ): EndpointProbeResult {
        val result = streamClient.probeEndpoint(format, baseUrl, apiKey)
        if (result.ok) externalReady = true
        return result
    }

    override suspend fun loadModel(model: LlmModel, settings: GenerationSettings): String = lifecycleMutex.withLock {
        withContext(Dispatchers.IO) {
            val prefs = prefsProvider()
            if (prefs.connectionMode == EngineConnectionMode.EXTERNAL_ENDPOINT) {
                stopSubprocessSync()
                _activeModel = model
                val base = prefs.externalBaseUrl.ifBlank { prefs.endpointFormat.defaultBaseUrl }
                val probe = streamClient.probeEndpoint(prefs.endpointFormat, base, prefs.externalApiKey)
                externalReady = probe.ok
                return@withContext if (probe.ok) {
                    "${prefs.endpointFormat.label}: ${model.name} ($base)"
                } else {
                    "${prefs.endpointFormat.label} unreachable: ${probe.message}"
                }
            }

            externalReady = false
            val kind = prefs.activeEngine
            stopSubprocessSync()
            synchronized(logTail) { logTail.clear() }
            val myEpoch = epoch.incrementAndGet()
            val binary = resolveBinaryWithOrigin(kind, prefs).first
                ?: return@withContext "${kind.label} binary not found. Install or set path in Settings → Engine & GPU."

            val freePort = findFreeLoopbackPort()
            val cmd = buildLaunchCommand(kind, binary, model, settings, prefs, freePort)
            val proc = try {
                if (!binary.canExecute()) runCatching { binary.setExecutable(true) }
                val pb = ProcessBuilder(cmd).redirectErrorStream(true)
                configureLibraryEnvironment(pb, binary)
                pb.start()
            } catch (t: Throwable) {
                return@withContext "Failed to start ${kind.label}: ${t.message}"
            }

            process = proc
            managedPort = freePort
            runningKind = kind
            _activeModel = model
            startLogDrain(proc)

            val isRemotePull = model.localFilePath.isNullOrBlank() && kind == DesktopEngineKind.VLLM
            val timeoutMs = if (isRemotePull) 300_000L else 60_000L
            val healthy = waitForHealth(proc, kind.defaultEndpointFormat, freePort, myEpoch, timeoutMs = timeoutMs)
            if (!healthy) {
                val tailLines = recentLogs.takeLast(8)
                val joined = tailLines.joinToString(" | ")
                stopSubprocessSync()
                val friendlyGpuError = when {
                    "no ROCm-capable device" in joined || "cudaGetDeviceCount" in joined ->
                        "${kind.label} GPU 초기화 실패: CUDA 또는 지원되는 AMD ROCm GPU(/dev/kfd 권한 포함)가 감지되지 않았습니다. 현재 환경에서는 llama.cpp(Vulkan)를 사용하세요."
                    "tokenizer is missing" in joined ->
                        "${kind.label} 토크나이저 추출 실패: 모델 GGUF 파일에서 토크나이저를 읽지 못했습니다."
                    else -> null
                }
                return@withContext friendlyGpuError ?: if (joined.isNotBlank()) {
                    "${kind.label} failed to become ready on 127.0.0.1:$freePort (${joined.take(240)})"
                } else {
                    "${kind.label} failed to become ready on 127.0.0.1:$freePort."
                }
            }
            servedModelId = runCatching {
                streamClient.probeEndpoint(kind.defaultEndpointFormat, "http://127.0.0.1:$freePort", null)
                    .models.firstOrNull()
            }.getOrNull()
            "${kind.label} ready: ${model.name} (127.0.0.1:$freePort)"
        }
    }

    override suspend fun unloadModel() = lifecycleMutex.withLock {
        externalReady = false
        stopSubprocessSync()
    }

    override fun stopGeneration() {
        streamClient.cancelActive()
    }

    suspend fun embedText(text: String): FloatArray? {
        val prefs = prefsProvider()
        if (prefs.connectionMode == EngineConnectionMode.MANAGED && runningKind == DesktopEngineKind.LLAMA_CPP && managedPort > 0 && process?.isAlive == true) {
            return streamClient.embedText("http://127.0.0.1:$managedPort", text)
        }
        if (prefs.connectionMode == EngineConnectionMode.EXTERNAL_ENDPOINT && prefs.endpointFormat == ApiEndpointFormat.LLAMA_CPP_NATIVE) {
            val base = prefs.externalBaseUrl.ifBlank { ApiEndpointFormat.LLAMA_CPP_NATIVE.defaultBaseUrl }
            return streamClient.embedText(base, text, prefs.externalApiKey)
        }
        return null
    }

    override fun generateStream(
        messages: List<EngineChatMessage>,
        settings: GenerationSettings,
        imagePaths: List<String>,
        maxTokens: Int?
    ): Flow<GenerationChunk> {
        val prefs = prefsProvider()
        val myEpoch = epoch.get()
        return when (prefs.connectionMode) {
            EngineConnectionMode.EXTERNAL_ENDPOINT -> {
                val format = prefs.endpointFormat
                val base = prefs.externalBaseUrl.ifBlank { format.defaultBaseUrl }
                val modelId = _activeModel?.name?.takeIf { format.isOllamaNative }
                    ?: _activeModel?.id
                    ?: "local"
                streamClient.streamChat(
                    format = format,
                    baseUrl = base,
                    modelId = modelId,
                    messages = messages,
                    settings = settings,
                    imagePaths = imagePaths,
                    maxTokens = maxTokens,
                    apiKey = prefs.externalApiKey,
                    epochCheck = { epoch.get() == myEpoch }
                )
            }
            EngineConnectionMode.MANAGED -> {
                val kind = runningKind ?: prefs.activeEngine
                if (process?.isAlive != true || managedPort <= 0) {
                    throw IllegalStateException("No managed ${kind.label} model loaded.")
                }
                val modelId = servedModelId?.takeIf { it.isNotBlank() } ?: when (kind) {
                    DesktopEngineKind.VLLM ->
                        _activeModel?.repoId?.takeIf { it.contains("/") } ?: _activeModel?.id ?: _activeModel?.name ?: "local"
                    else -> _activeModel?.id ?: _activeModel?.name ?: "local"
                }
                streamClient.streamChat(
                    format = kind.defaultEndpointFormat,
                    baseUrl = "http://127.0.0.1:$managedPort",
                    modelId = modelId,
                    messages = messages,
                    settings = settings,
                    imagePaths = imagePaths,
                    maxTokens = maxTokens,
                    epochCheck = { epoch.get() == myEpoch }
                )
            }
        }
    }

    internal fun buildLaunchCommand(
        kind: DesktopEngineKind,
        binary: File,
        model: LlmModel,
        settings: GenerationSettings,
        prefs: DesktopPreferences,
        port: Int
    ): List<String> = EngineLaunchSupport.buildLaunchCommand(kind, binary, model, settings, prefs, port)

    internal fun configureLibraryEnvironment(pb: ProcessBuilder, binary: File) =
        EngineLaunchSupport.configureLibraryEnvironment(pb, binary)

    internal fun resolveBinaryWithOrigin(
        kind: DesktopEngineKind,
        prefs: DesktopPreferences,
        resourcesDirOverride: File? = null,
        managedEnginesRootOverride: File? = null
    ): Pair<File?, EngineInstallOrigin> =
        EngineLaunchSupport.resolveBinaryWithOrigin(kind, prefs, resourcesDirOverride, managedEnginesRootOverride)

    companion object {
        fun defaultManagedEnginesDir(userHome: File = File(System.getProperty("user.home", "."))): File =
            File(userHome, ".local/share/OffconAI/engines")
    }

    private suspend fun waitForHealth(proc: Process, format: ApiEndpointFormat, port: Int, myEpoch: Long, timeoutMs: Long): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        val req = Request.Builder().url("http://127.0.0.1:$port${format.healthPath}").get().build()
        while (System.currentTimeMillis() < deadline && proc.isAlive && epoch.get() == myEpoch) {
            val ok = runCatching { healthHttp.newCall(req).execute().use { it.code in 200..299 } }.getOrDefault(false)
            if (ok) return true
            delay(250L)
        }
        return false
    }

    private fun startLogDrain(proc: Process) {
        Thread({
            runCatching {
                proc.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        synchronized(logTail) {
                            if (logTail.size >= 200) logTail.removeFirst()
                            logTail.addLast(line)
                        }
                    }
                }
            }
        }, "desktop-engine-logs").apply { isDaemon = true; start() }
    }

    private fun stopSubprocessSync() {
        epoch.incrementAndGet()
        stopGeneration()
        val proc = process
        process = null
        managedPort = 0
        runningKind = null
        _activeModel = null
        servedModelId = null
        if (proc != null) {
            runCatching {
                proc.destroy()
                if (!proc.waitFor(2, TimeUnit.SECONDS)) proc.destroyForcibly()
            }.onFailure { SharedLog.w("MultiEngineManager", "Error stopping subprocess", it) }
        }
    }

    private fun findFreeLoopbackPort(): Int = ServerSocket(0).use { it.localPort }
}
