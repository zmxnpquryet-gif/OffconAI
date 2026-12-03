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

        DesktopEngineKind.STRATA -> buildStrataFamilyCommand(DesktopEngineKind.STRATA, binary, model, settings, prefs, port)

        DesktopEngineKind.POLYSTRATA -> buildStrataFamilyCommand(DesktopEngineKind.POLYSTRATA, binary, model, settings, prefs, port)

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

    private fun buildStrataFamilyCommand(
        kind: DesktopEngineKind,
        binary: File,
        model: LlmModel,
        settings: GenerationSettings,
        prefs: DesktopPreferences,
        port: Int
    ): List<String> {
        val modelTarget = model.localFilePath?.takeIf { it.isNotBlank() } ?: model.repoId.ifBlank { model.name }
        val reserveMib = if (kind == DesktopEngineKind.STRATA) prefs.strataVramReserveMib else prefs.polystrataVramReserveMib
        val baseDir = binary.parentFile
        val servePy = baseDir?.let { File(it, "terminal/serve/server.py") }?.takeIf { it.isFile }
            ?: baseDir?.let { File(it, "serve/server.py") }?.takeIf { it.isFile }

        if (servePy != null && (binary.name.startsWith("strata", ignoreCase = true) || binary.name.startsWith("polystrata", ignoreCase = true))) {
            val isWin = System.getProperty("os.name").lowercase().contains("win")
            val venvPython = File(baseDir, if (isWin) ".venv/Scripts/python.exe" else ".venv/bin/python")
            val pythonExe = if (venvPython.isFile) venvPython.absolutePath else if (isWin) "python" else "python3"
            val cfgFile = File(baseDir, "strata-offcon.json")
            val argsArr = JSONArray()
                .put("--model").put(modelTarget)
                .put("--max-context").put(settings.contextWindow.coerceIn(512, 65536).toString())
            if (reserveMib > 0) {
                argsArr.put("--vram-reserve-mib").put(reserveMib.toString())
            }
            val tokDir = ensureStrataTokenizer(baseDir, pythonExe, modelTarget)
            val cfgJson = JSONObject()
                .put("exe", binary.absolutePath)
                .put("args", argsArr)
                .put("model_name", model.name)
                .put("api_key", "none")
                .put("open_browser", false)
            if (tokDir != null) {
                cfgJson.put("tokenizer", tokDir.absolutePath)
            }
            runCatching { cfgFile.writeText(cfgJson.toString(2), StandardCharsets.UTF_8) }
            return buildList {
                add(pythonExe)
                add(servePy.absolutePath)
                add("--engine"); add("strata")
                add("--config"); add(cfgFile.absolutePath)
                add("--host"); add("127.0.0.1")
                add("--port"); add(port.toString())
                add("--no-api-key")
                add("--offline")
                if (tokDir != null) {
                    add("--tokenizer"); add(tokDir.absolutePath)
                }
            }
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
            if (reserveMib > 0) {
                add("--vram-reserve-mib"); add(reserveMib.toString())
            }
        }
    }

    private fun ensureStrataTokenizer(baseDir: File, pythonExe: String, modelTarget: String): File? {
        val modelFile = File(modelTarget)
        if (!modelFile.isFile || !modelFile.name.endsWith(".gguf", ignoreCase = true)) return null
        val cacheParent = File(baseDir, "tok-cache/${modelFile.nameWithoutExtension}")
        val tokDir = File(cacheParent, "tokenizer")
        if (File(tokDir, "vocab.json").isFile) return tokDir
        val tokScript = File(baseDir, "tools/strata_tokenizer.py")
        if (!tokScript.isFile) return null
        runCatching {
            cacheParent.mkdirs()
            val proc = ProcessBuilder(pythonExe, tokScript.absolutePath, "--gguf", modelFile.absolutePath, "--out", cacheParent.absolutePath)
                .redirectErrorStream(true)
                .start()
            proc.waitFor()
        }
        return tokDir.takeIf { File(it, "vocab.json").isFile }
    }

    fun configureLibraryEnvironment(pb: ProcessBuilder, binary: File) {
        val baseDir = binary.parentFile ?: return
        val libDirs = listOfNotNull(
            baseDir,
            File(baseDir, "rocm").takeIf { it.isDirectory },
            File(baseDir, "lib").takeIf { it.isDirectory }
        ).joinToString(File.pathSeparator) { it.absolutePath }
        val env = pb.environment()
        val isWin = System.getProperty("os.name").lowercase().contains("win")
        val key = if (isWin) "PATH" else "LD_LIBRARY_PATH"
        val cur = env[key].orEmpty()
        env[key] = if (cur.isBlank()) libDirs else "$libDirs${File.pathSeparator}$cur"
    }

    fun resolveBinaryWithOrigin(
        kind: DesktopEngineKind,
        prefs: DesktopPreferences,
        resourcesDirOverride: File? = null,
        managedEnginesRootOverride: File? = null
    ): Pair<File?, EngineInstallOrigin> {
        val configured = when (kind) {
            DesktopEngineKind.LLAMA_CPP -> prefs.llamaServerBinaryPath
            DesktopEngineKind.STRATA -> prefs.strataBinaryPath
            DesktopEngineKind.POLYSTRATA -> prefs.polystrataBinaryPath
            DesktopEngineKind.VLLM -> prefs.vllmBinaryPath
        }.trim()
        if (configured.isNotBlank()) {
            val f = File(configured)
            if (isRunnableFile(f)) return f to EngineInstallOrigin.CUSTOM
        }

        val subDir = when (kind) {
            DesktopEngineKind.LLAMA_CPP -> "llama-cpp"
            DesktopEngineKind.STRATA -> "strata"
            DesktopEngineKind.POLYSTRATA -> "polystrata"
            DesktopEngineKind.VLLM -> "vllm"
        }
        val names = when (kind) {
            DesktopEngineKind.LLAMA_CPP -> listOf("llama-server", "llama-server.exe")
            DesktopEngineKind.STRATA -> listOf("strata", "strata.exe", "strata.py")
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
        val isStrataPack = local.endsWith(".strata", ignoreCase = true) || model.fileName.endsWith(".strata", ignoreCase = true)
        return when (kind) {
            DesktopEngineKind.LLAMA_CPP -> isGguf
            DesktopEngineKind.STRATA -> isGguf || isStrataPack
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
