package com.localllm.desktop.engine

import com.localllm.android.model.GenerationSettings
import com.localllm.android.model.LlmModel
import com.localllm.desktop.hardware.ComputeBackend
import com.localllm.desktop.state.DesktopPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * Pure launch-command builder, bundled/managed/system binary resolver,
 * and shared-library environment configurator for all 4 Desktop inference engines.
 */
internal object EngineLaunchSupport {

    fun buildLaunchCommand(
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
            if (settings.enableMtp) {
                val drafter = resolveDrafterPath(model, prefs)
                if (drafter != null && File(drafter).isFile) {
                    add("--model-draft"); add(drafter)
                    val dLower = File(drafter).name.lowercase()
                    when {
                        "mtp" in dLower -> { add("--spec-type"); add("draft-mtp") }
                        "dflash" in dLower -> { add("--spec-type"); add("draft-dflash") }
                    }
                } else if (model.supportsMtp && model.mtpDrafterUrl.isBlank() && model.mtpDrafterFileName == null) {
                    add("--spec-type"); add("draft-mtp")
                }
            }
        }

        DesktopEngineKind.MISTRAL_RS -> buildList {
            add(binary.absolutePath)
            add("serve")
            add("--host"); add("127.0.0.1")
            add("--port"); add(port.toString())
            add("--no-ui")
            add("--max-model-len"); add(settings.contextWindow.coerceIn(512, 65536).toString())
            if (prefs.computeBackend == ComputeBackend.CPU_COMPAT || !settings.enableGpuAcceleration) {
                add("--cpu")
            }
            val localPath = model.localFilePath?.takeIf { it.isNotBlank() }
            val isUqff = model.fileName.endsWith(".uqff", ignoreCase = true) ||
                model.repoId.endsWith("-UQFF", ignoreCase = true) ||
                localPath?.endsWith(".uqff", ignoreCase = true) == true
            when {
                localPath != null && localPath.endsWith(".gguf", ignoreCase = true) -> {
                    add("-f"); add(localPath)
                    val mmproj = model.localMmprojPath ?: prefs.activeMmprojPath.takeIf { it.isNotBlank() }
                    if (mmproj != null && File(mmproj).isFile) {
                        add("--mmproj"); add(mmproj)
                    }
                }
                isUqff -> {
                    val modelRef = localPath?.let { File(it).parentFile?.absolutePath ?: it }
                        ?: model.repoId.ifBlank { model.name }
                    val uqffTarget = model.fileName.takeIf { it.endsWith(".uqff", true) } ?: "q4k-0.uqff"
                    add("-m"); add(modelRef)
                    add("--from-uqff"); add(uqffTarget)
                }
                else -> {
                    val modelRef = localPath ?: model.repoId.ifBlank { model.name }
                    add("-m"); add(modelRef)
                    add("--isq"); add(prefs.mistralRsIsq.ifBlank { "q4k" })
                }
            }
        }

        DesktopEngineKind.POLYSTRATA -> buildPolystrataCommand(binary, model, settings, prefs, port)

        DesktopEngineKind.VLLM -> buildList {
            add(binary.absolutePath)
            add("serve")
            add(model.localFilePath?.takeIf { it.isNotBlank() } ?: model.repoId.ifBlank { model.name })
            add("--host"); add("127.0.0.1")
            add("--port"); add(port.toString())
            add("--gpu-memory-utilization")
            add(String.format(Locale.US, "%.2f", prefs.vllmGpuMemoryUtil.coerceIn(0.2f, 0.98f)))
            if (prefs.vllmTensorParallel > 1) {
                add("--tensor-parallel-size"); add(prefs.vllmTensorParallel.toString())
            }
        }
    }

    private fun buildPolystrataCommand(
        binary: File,
        model: LlmModel,
        settings: GenerationSettings,
        prefs: DesktopPreferences,
        port: Int
    ): List<String> {
        val modelTarget = model.localFilePath?.takeIf { it.isNotBlank() } ?: model.repoId.ifBlank { model.name }
        val baseDir = binary.parentFile
        val servePy = baseDir?.let { File(it, "terminal/serve/server.py") }?.takeIf { it.isFile }
            ?: baseDir?.let { File(it, "serve/server.py") }?.takeIf { it.isFile }

        if (servePy != null && binary.name.startsWith("strata-poly", ignoreCase = true)) {
            val isWin = System.getProperty("os.name").lowercase().contains("win")
            val venvPython = File(baseDir, if (isWin) ".venv/Scripts/python.exe" else ".venv/bin/python")
            val pythonExe = if (venvPython.isFile) venvPython.absolutePath else if (isWin) "python" else "python3"
            val cfgFile = File(baseDir, "strata-offcon.json")
            val argsArr = JSONArray()
                .put("--model").put(modelTarget)
                .put("--max-context").put(settings.contextWindow.coerceIn(512, 65536).toString())
            if (prefs.polystrataVramReserveMib > 0) {
                argsArr.put("--vram-reserve-mib").put(prefs.polystrataVramReserveMib.toString())
            }
            val cfgJson = JSONObject()
                .put("exe", binary.absolutePath)
                .put("args", argsArr)
                .put("model_name", model.name)
                .put("open_browser", false)
            runCatching { cfgFile.writeText(cfgJson.toString(2), StandardCharsets.UTF_8) }
            return listOf(
                pythonExe,
                servePy.absolutePath,
                "--engine", "strata",
                "--config", cfgFile.absolutePath,
                "--host", "127.0.0.1",
                "--port", port.toString()
            )
        }

        return buildList {
            if (binary.name.endsWith(".py")) {
                add("python3"); add(binary.absolutePath)
            } else {
                add(binary.absolutePath)
            }
            add("serve")
            add("--model"); add(modelTarget)
            add("--host"); add("127.0.0.1")
            add("--port"); add(port.toString())
            if (prefs.polystrataVramReserveMib > 0) {
                add("--vram-reserve-mib"); add(prefs.polystrataVramReserveMib.toString())
            }
        }
    }

    fun configureLibraryEnvironment(pb: ProcessBuilder, binary: File) {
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

    fun resolveBinaryWithOrigin(
        kind: DesktopEngineKind,
        prefs: DesktopPreferences,
        resourcesDirOverride: File? = null,
        managedEnginesRootOverride: File? = null
    ): Pair<File?, EngineInstallOrigin> {
        val configured = when (kind) {
            DesktopEngineKind.LLAMA_CPP -> prefs.llamaServerBinaryPath
            DesktopEngineKind.MISTRAL_RS -> prefs.mistralRsBinaryPath
            DesktopEngineKind.POLYSTRATA -> prefs.polystrataBinaryPath
            DesktopEngineKind.VLLM -> prefs.vllmBinaryPath
        }.trim()
        if (configured.isNotBlank()) {
            val f = File(configured)
            if (isRunnableFile(f)) return f to EngineInstallOrigin.CUSTOM
        }

        val subDir = when (kind) {
            DesktopEngineKind.LLAMA_CPP -> "llama-cpp"
            DesktopEngineKind.MISTRAL_RS -> "mistral-rs"
            DesktopEngineKind.POLYSTRATA -> "polystrata"
            DesktopEngineKind.VLLM -> "vllm"
        }
        val names = when (kind) {
            DesktopEngineKind.LLAMA_CPP -> listOf("llama-server", "llama-server.exe")
            DesktopEngineKind.MISTRAL_RS -> listOf("mistralrs", "mistralrs.exe", "mistralrs-server", "mistralrs-server.exe")
            DesktopEngineKind.POLYSTRATA -> listOf("strata-poly", "strata-poly.exe", "polystrata", "polystrata.py")
            DesktopEngineKind.VLLM -> listOf("vllm", ".venv/bin/vllm", ".venv/Scripts/vllm.exe")
        }

        // 1) Bundled directly inside the Compose Desktop jpackage resources directory
        val bundledDirs = buildList {
            resourcesDirOverride?.let { add(File(it, "engines/$subDir")) }
            System.getProperty("compose.application.resources.dir")?.takeIf { it.isNotBlank() }?.let {
                add(File(it, "engines/$subDir"))
            }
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
        val managedRoot = managedEnginesRootOverride ?: MultiEngineManager.defaultManagedEnginesDir()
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
        val systemDirs = listOf(File("$home/.local/bin"), File("$home/.cargo/bin"), File("/usr/local/bin"), File("/usr/bin")) + pathDirs.map(::File)
        for (dir in systemDirs) {
            for (name in names) {
                val f = File(dir, name)
                if (isRunnableFile(f)) return f to EngineInstallOrigin.SYSTEM
            }
        }
        return null to EngineInstallOrigin.MISSING
    }

    fun isModelCompatibleWithEngine(model: LlmModel, kind: DesktopEngineKind): Boolean {
        val local = model.localFilePath.orEmpty()
        val isGguf = local.endsWith(".gguf", ignoreCase = true) || model.fileName.endsWith(".gguf", ignoreCase = true)
        val isUqff = local.endsWith(".uqff", ignoreCase = true) ||
            model.fileName.endsWith(".uqff", ignoreCase = true) ||
            model.repoId.endsWith("-UQFF", ignoreCase = true)
        return when (kind) {
            DesktopEngineKind.LLAMA_CPP -> isGguf
            DesktopEngineKind.MISTRAL_RS -> isGguf || isUqff || model.repoId.isNotBlank()
            DesktopEngineKind.POLYSTRATA -> isGguf
            DesktopEngineKind.VLLM -> model.repoId.isNotBlank() || local.isNotBlank()
        }
    }

    fun resolveDrafterPath(model: LlmModel, prefs: DesktopPreferences): String? {
        val modelKey = model.localFilePath.orEmpty()
        val override = if (modelKey.isNotBlank()) prefs.modelDrafterOverrides[modelKey] else null
        return override?.takeIf { it.isNotBlank() }
            ?: model.localMtpDrafterPath?.takeIf { it.isNotBlank() }
            ?: prefs.activeDrafterPath.takeIf { it.isNotBlank() }
    }

    private fun isRunnableFile(file: File): Boolean =
        file.isFile && (file.canExecute() || file.name.endsWith(".py") || file.name.endsWith(".exe", true))
}
