package com.localllm.desktop.engine

import com.localllm.android.engine.GenerationChunk
import com.localllm.android.model.GenerationSettings
import com.localllm.android.model.LlmModel
import com.localllm.desktop.hardware.ComputeBackend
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
 *  - Managed local engines: [DesktopEngineKind.LLAMA_CPP], [DesktopEngineKind.POLYSTRATA], [DesktopEngineKind.VLLM]
 *  - External API endpoints in 5 formats: Ollama, LM Studio, llama.cpp native, PolyStrata native, vLLM native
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

    fun detectInstalledBinaries(prefs: DesktopPreferences): Map<DesktopEngineKind, DetectedEngineInfo> = mapOf(
        DesktopEngineKind.LLAMA_CPP to detectEngine(DesktopEngineKind.LLAMA_CPP, prefs),
        DesktopEngineKind.POLYSTRATA to detectEngine(DesktopEngineKind.POLYSTRATA, prefs),
        DesktopEngineKind.VLLM to detectEngine(DesktopEngineKind.VLLM, prefs)
    )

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

            // Managed local subprocess mode (llama.cpp / PolyStrata / vLLM)
            externalReady = false
            val kind = prefs.activeEngine
            // PolyStrata supports in-process model hot-swap if already alive on managedPort
            if (kind == DesktopEngineKind.POLYSTRATA && runningKind == DesktopEngineKind.POLYSTRATA && process?.isAlive == true) {
                _activeModel = model
                return@withContext "PolyStrata hot-swapped: ${model.name} (127.0.0.1:$managedPort)"
            }

            stopSubprocessSync()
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

            val healthy = waitForHealth(proc, kind.defaultEndpointFormat, freePort, myEpoch, timeoutMs = 60_000L)
            if (!healthy) {
                stopSubprocessSync()
                return@withContext "${kind.label} failed to become ready on 127.0.0.1:$freePort."
            }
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
                val modelId = _activeModel?.id ?: _activeModel?.name ?: "local"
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
    ): List<String> = when (kind) {
        DesktopEngineKind.LLAMA_CPP -> buildList {
            add(binary.absolutePath)
            add("-m"); add(model.localFilePath.orEmpty())
            add("--host"); add("127.0.0.1")
            add("--port"); add(port.toString())
            add("--ctx-size"); add(settings.contextWindow.coerceIn(512, 65536).toString())
            val ngl = if (prefs.computeBackend == ComputeBackend.CPU_COMPAT || !settings.enableGpuAcceleration) 0 else settings.gpuLayers
            add("-ngl"); add(ngl.toString())
            add("--embeddings")
            val mmproj = model.localMmprojPath ?: prefs.activeMmprojPath.takeIf { it.isNotBlank() }
            if (mmproj != null && File(mmproj).isFile) {
                add("--mmproj"); add(mmproj)
            }
        }
        DesktopEngineKind.POLYSTRATA -> buildList {
            if (binary.name.endsWith(".py")) {
                add("python3"); add(binary.absolutePath)
            } else {
                add(binary.absolutePath)
            }
            add("serve")
            add("--model"); add(model.localFilePath?.takeIf { it.isNotBlank() } ?: model.repoId.ifBlank { model.name })
            add("--host"); add("127.0.0.1")
            add("--port"); add(port.toString())
            if (prefs.polystrataVramReserveMib > 0) {
                add("--vram-reserve-mib"); add(prefs.polystrataVramReserveMib.toString())
            }
        }
        DesktopEngineKind.VLLM -> buildList {
            add(binary.absolutePath)
            add("serve")
            add(model.localFilePath?.takeIf { it.isNotBlank() } ?: model.repoId.ifBlank { model.name })
            add("--host"); add("127.0.0.1")
            add("--port"); add(port.toString())
            add("--gpu-memory-utilization"); add(String.format(java.util.Locale.US, "%.2f", prefs.vllmGpuMemoryUtil.coerceIn(0.2f, 0.98f)))
            if (prefs.vllmTensorParallel > 1) {
                add("--tensor-parallel-size"); add(prefs.vllmTensorParallel.toString())
            }
        }
    }

    internal fun configureLibraryEnvironment(pb: ProcessBuilder, binary: File) {
        val dir = binary.parentFile?.absolutePath ?: return
        val env = pb.environment()
        val isWin = System.getProperty("os.name").lowercase().contains("win")
        if (isWin) {
            val cur = env["PATH"] ?: ""
            env["PATH"] = if (cur.isBlank()) dir else "$dir${File.pathSeparator}$cur"
        } else {
            val cur = env["LD_LIBRARY_PATH"] ?: ""
            env["LD_LIBRARY_PATH"] = if (cur.isBlank()) dir else "$dir:$cur"
        }
    }

    internal fun resolveBinaryWithOrigin(
        kind: DesktopEngineKind,
        prefs: DesktopPreferences,
        resourcesDirOverride: File? = null,
        managedEnginesRootOverride: File? = null
    ): Pair<File?, EngineInstallOrigin> {
        val configured = when (kind) {
            DesktopEngineKind.LLAMA_CPP -> prefs.llamaServerBinaryPath
            DesktopEngineKind.POLYSTRATA -> prefs.polystrataBinaryPath
            DesktopEngineKind.VLLM -> prefs.vllmBinaryPath
        }.trim()
        if (configured.isNotBlank()) {
            val f = File(configured)
            if (isRunnableFile(f)) return f to EngineInstallOrigin.CUSTOM
        }

        val subDir = when (kind) {
            DesktopEngineKind.LLAMA_CPP -> "llama-cpp"
            DesktopEngineKind.POLYSTRATA -> "polystrata"
            DesktopEngineKind.VLLM -> "vllm"
        }
        val names = when (kind) {
            DesktopEngineKind.LLAMA_CPP -> listOf("llama-server", "llama-server.exe")
            DesktopEngineKind.POLYSTRATA -> listOf("polystrata", "strata-poly", "strata-poly.exe", "polystrata.py")
            DesktopEngineKind.VLLM -> listOf("vllm", ".venv/bin/vllm", ".venv/Scripts/vllm.exe")
        }

        // 1) Bundled directly inside the Compose Desktop jpackage resources directory
        val bundledDirs = buildList {
            resourcesDirOverride?.let { add(File(it, "engines/$subDir")) }
            System.getProperty("compose.application.resources.dir")?.takeIf { it.isNotBlank() }?.let {
                add(File(it, "engines/$subDir"))
            }
            // Dev / Gradle build fallback
            add(File("build/bundled-engines/common/engines/$subDir"))
            add(File("desktop/build/bundled-engines/common/engines/$subDir"))
        }
        for (dir in bundledDirs) {
            for (name in names) {
                val f = File(dir, name)
                if (f.isFile) {
                    if (!f.canExecute()) runCatching { f.setExecutable(true) }
                    return f to EngineInstallOrigin.BUNDLED
                }
            }
        }

        // 2) OffconAI managed user-space engines directory (~/.local/share/OffconAI/engines/<kind>)
        val managedRoot = managedEnginesRootOverride ?: defaultManagedEnginesDir()
        val managedDir = File(managedRoot, subDir)
        for (name in names) {
            val f = File(managedDir, name)
            if (f.isFile) {
                if (!f.canExecute()) runCatching { f.setExecutable(true) }
                return f to EngineInstallOrigin.MANAGED
            }
        }

        // 3) System PATH and standard install paths
        val home = System.getProperty("user.home", ".")
        val pathDirs = System.getenv("PATH").orEmpty().split(File.pathSeparator).filter { it.isNotBlank() }
        val systemDirs = listOf(File("$home/.local/bin"), File("/usr/local/bin"), File("/usr/bin")) + pathDirs.map(::File)
        for (dir in systemDirs) {
            for (name in names) {
                val f = File(dir, name)
                if (isRunnableFile(f)) return f to EngineInstallOrigin.SYSTEM
            }
        }
        return null to EngineInstallOrigin.MISSING
    }

    private fun isRunnableFile(file: File): Boolean =
        file.isFile && (file.canExecute() || file.name.endsWith(".py") || file.name.endsWith(".exe", true))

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
        if (proc != null) {
            runCatching {
                proc.destroy()
                if (!proc.waitFor(2, TimeUnit.SECONDS)) proc.destroyForcibly()
            }.onFailure { SharedLog.w("MultiEngineManager", "Error stopping subprocess", it) }
        }
    }

    private fun findFreeLoopbackPort(): Int = ServerSocket(0).use { it.localPort }
}
