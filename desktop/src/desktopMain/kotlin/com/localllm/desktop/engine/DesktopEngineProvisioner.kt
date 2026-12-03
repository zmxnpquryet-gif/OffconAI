package com.localllm.desktop.engine

import com.localllm.desktop.hardware.ComputeBackend
import com.localllm.desktop.hardware.HardwareProfile
import com.localllm.shared.core.engine.SharedModelDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipFile

data class EngineInstallProgress(
    val kind: DesktopEngineKind,
    val message: String,
    val fraction: Float? = null,
    val isFinished: Boolean = false,
    val isError: Boolean = false
)

/**
 * Explicit user-triggered local engine installer for OffconAI Desktop.
 *
 * - `llama.cpp` ships pre-bundled (`engines/llama-cpp/llama-server`) and can also be repaired.
 * - `Strata` (`Niko1221/Strata` v0.2.24) and `PolyStrata` (`v0.2.20-poly.9`) download the GPU-matched
 *   engine binary plus their `terminal/serve` OpenAI HTTP bridge & isolated `.venv`.
 * - `vLLM` installs into `~/.local/share/OffconAI/engines/vllm/.venv` with on-disk `TMPDIR`
 *   (preventing 2.8 GB `tmpfs /tmp` overflows), live log progress, and CPU fallback when CUDA is absent.
 */
class DesktopEngineProvisioner(
    private val managedRoot: File = MultiEngineManager.defaultManagedEnginesDir(),
    private val downloader: SharedModelDownloader = SharedModelDownloader()
) {
    suspend fun install(
        kind: DesktopEngineKind,
        hardware: HardwareProfile? = null,
        onProgress: (EngineInstallProgress) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val isWin = System.getProperty("os.name").lowercase().contains("win")
        when (kind) {
            DesktopEngineKind.LLAMA_CPP -> installArchiveEngine(
                kind = kind,
                subDir = "llama-cpp",
                url = if (isWin) LLAMA_WIN_VULKAN_URL else LLAMA_LINUX_VULKAN_URL,
                archiveName = if (isWin) "llama-$LLAMA_TAG-win-vulkan.zip" else "llama-$LLAMA_TAG-linux-vulkan.tar.gz",
                expectedBinary = if (isWin) "llama-server.exe" else "llama-server",
                onProgress = onProgress
            )
            DesktopEngineKind.STRATA -> installStrataBridgeEngine(
                kind = DesktopEngineKind.STRATA,
                subDir = "strata",
                binaryUrl = selectStrataUrl(isWin, hardware),
                archiveName = if (isWin) "strata-win.tar.gz" else "strata-linux.tar.gz",
                expectedBinary = if (isWin) "strata.exe" else "strata",
                sourceUrl = STRATA_SOURCE_URL,
                onProgress = onProgress
            )
            DesktopEngineKind.POLYSTRATA -> installStrataBridgeEngine(
                kind = DesktopEngineKind.POLYSTRATA,
                subDir = "polystrata",
                binaryUrl = selectPolystrataUrl(isWin, hardware),
                archiveName = if (isWin) "strata-poly-win.zip" else "strata-poly-linux.tar.gz",
                expectedBinary = if (isWin) "strata-poly.exe" else "strata-poly",
                sourceUrl = POLYSTRATA_SOURCE_URL,
                onProgress = onProgress
            )
            DesktopEngineKind.VLLM -> installVllmVenv(isWin, hardware, onProgress)
        }
    }

    private suspend fun installStrataBridgeEngine(
        kind: DesktopEngineKind,
        subDir: String,
        binaryUrl: String,
        archiveName: String,
        expectedBinary: String,
        sourceUrl: String,
        onProgress: (EngineInstallProgress) -> Unit
    ): Result<File> {
        val isWin = System.getProperty("os.name").lowercase().contains("win")
        val bin = installArchiveEngine(
            kind = kind,
            subDir = subDir,
            url = binaryUrl,
            archiveName = archiveName,
            expectedBinary = expectedBinary,
            onProgress = onProgress,
            finishOnExtract = false
        ).getOrElse { return Result.failure(it) }

        val targetDir = File(managedRoot, subDir)
        val srcArchive = File(targetDir, "$subDir-src.tar.gz")
        onProgress(EngineInstallProgress(kind, "${kind.label} HTTP 서버 및 GGUF 토크나이저 브리지 다운로드 중…", null))
        val dlSrc = downloader.download("engine-${kind.id}-src", sourceUrl, srcArchive)
        if (dlSrc.isFailure) {
            val msg = dlSrc.exceptionOrNull()?.message ?: "${kind.label} source download failed"
            onProgress(EngineInstallProgress(kind, msg, isFinished = true, isError = true))
            return Result.failure(dlSrc.exceptionOrNull() ?: IllegalStateException(msg))
        }

        val bridgeRes = runCatching {
            val tmp = File(targetDir, "src-tmp").apply { deleteRecursively(); mkdirs() }
            val tarProc = ProcessBuilder("tar", "-xzf", srcArchive.absolutePath, "-C", tmp.absolutePath, "--strip-components=1")
                .redirectErrorStream(true).start()
            check(tarProc.waitFor() == 0) { "Failed to extract ${kind.label} server scripts" }
            srcArchive.delete()

            val terminalSrc = File(tmp, "terminal")
            listOf("serve", "strata_control", "strata_cli", "tools").forEach { sub ->
                val srcSub = File(terminalSrc, sub)
                if (srcSub.isDirectory) {
                    val dstSub = File(targetDir, sub)
                    dstSub.deleteRecursively()
                    srcSub.copyRecursively(dstSub, overwrite = true)
                }
            }
            tmp.deleteRecursively()

            val pythonCmd = if (isWin) "python" else "python3"
            val venvDir = File(targetDir, ".venv")
            val pipBin = File(venvDir, if (isWin) "Scripts/pip.exe" else "bin/pip")
            if (!pipBin.isFile) {
                onProgress(EngineInstallProgress(kind, "${kind.label} 격리 Python 환경(.venv) 생성 중…", null))
                val venvProc = ProcessBuilder(pythonCmd, "-m", "venv", venvDir.absolutePath).redirectErrorStream(true).start()
                check(venvProc.waitFor() == 0) { "Failed to create Python venv for ${kind.label}" }
            }
            runPipStreaming(
                kind = kind,
                targetDir = targetDir,
                pipBin = pipBin,
                args = listOf("install", "--no-cache-dir", "numpy", "jinja2", "regex", "pyyaml", "tqdm", "requests", "pillow", "psutil"),
                label = "${kind.label} 브리지 의존성 설치",
                onProgress = onProgress
            )
            bin
        }
        return bridgeRes.onSuccess {
            onProgress(EngineInstallProgress(kind, "${kind.label} 설치 완료", 1f, isFinished = true))
        }.onFailure { err ->
            onProgress(EngineInstallProgress(kind, err.message ?: "Install failed", isFinished = true, isError = true))
        }
    }

    private suspend fun installArchiveEngine(
        kind: DesktopEngineKind,
        subDir: String,
        url: String,
        archiveName: String,
        expectedBinary: String,
        onProgress: (EngineInstallProgress) -> Unit,
        finishOnExtract: Boolean = true
    ): Result<File> {
        val targetDir = File(managedRoot, subDir).apply { mkdirs() }
        val archiveFile = File(targetDir, archiveName)
        onProgress(EngineInstallProgress(kind, "${kind.label} 다운로드 중…", 0.05f))

        val dl = downloader.download("engine-${kind.id}", url, archiveFile) { p ->
            onProgress(EngineInstallProgress(kind, "${kind.label} 다운로드 중 (${(p.fraction * 100).toInt()}%)", p.fraction))
        }
        if (dl.isFailure) {
            val msg = dl.exceptionOrNull()?.message ?: "Download failed"
            onProgress(EngineInstallProgress(kind, msg, isFinished = true, isError = true))
            return Result.failure(dl.exceptionOrNull() ?: IllegalStateException(msg))
        }

        onProgress(EngineInstallProgress(kind, "${kind.label} 압축 해제 중…", null))
        val extractResult = runCatching {
            if (archiveName.endsWith(".zip", true)) {
                ZipFile(archiveFile).use { zip ->
                    zip.entries().asSequence().forEach { entry ->
                        if (!entry.isDirectory) {
                            val out = File(targetDir, File(entry.name).name)
                            zip.getInputStream(entry).use { inp -> out.outputStream().use { o -> inp.copyTo(o) } }
                            if (out.name.endsWith(".exe", true)) out.setExecutable(true)
                        }
                    }
                }
            } else {
                val proc = ProcessBuilder("tar", "-xzf", archiveFile.absolutePath, "-C", targetDir.absolutePath, "--strip-components=1")
                    .redirectErrorStream(true)
                    .start()
                if (proc.waitFor() != 0) {
                    val flat = ProcessBuilder("tar", "-xzf", archiveFile.absolutePath, "-C", targetDir.absolutePath)
                        .redirectErrorStream(true)
                        .start()
                    check(flat.waitFor() == 0) { "tar extraction failed" }
                }
            }
            archiveFile.delete()
            val bin = targetDir.walkTopDown().maxDepth(3).firstOrNull {
                it.isFile && (it.name == expectedBinary || it.name == "strata" || it.name == "strata-poly" || it.name == "polystrata")
            } ?: error("Expected binary $expectedBinary not found after extraction")
            bin.setExecutable(true)
            if (bin.parentFile != targetDir) {
                val link = File(targetDir, bin.name)
                if (!link.exists()) Files.createSymbolicLink(link.toPath(), bin.toPath())
            }
            bin
        }

        return extractResult.fold(
            onSuccess = { bin ->
                if (finishOnExtract) onProgress(EngineInstallProgress(kind, "${kind.label} 설치 완료", 1f, isFinished = true))
                Result.success(bin)
            },
            onFailure = { err ->
                onProgress(EngineInstallProgress(kind, err.message ?: "Install failed", isFinished = true, isError = true))
                Result.failure(err)
            }
        )
    }

    private fun installVllmVenv(
        isWin: Boolean,
        hardware: HardwareProfile?,
        onProgress: (EngineInstallProgress) -> Unit
    ): Result<File> {
        val targetDir = File(managedRoot, "vllm").apply { mkdirs() }
        val venvDir = File(targetDir, ".venv")
        val pythonCmd = if (isWin) "python" else "python3"
        val pipBin = File(venvDir, if (isWin) "Scripts/pip.exe" else "bin/pip")
        val vllmBin = File(venvDir, if (isWin) "Scripts/vllm.exe" else "bin/vllm")

        return runCatching {
            if (!pipBin.isFile) {
                onProgress(EngineInstallProgress(DesktopEngineKind.VLLM, "vLLM 격리 Python 환경(.venv) 생성 중…", null))
                val createVenv = ProcessBuilder(pythonCmd, "-m", "venv", venvDir.absolutePath).redirectErrorStream(true).start()
                val venvErr = createVenv.inputStream.bufferedReader().readLines().takeLast(3).joinToString(" | ")
                check(createVenv.waitFor() == 0) { "Failed to create Python venv: $venvErr" }
            }
            val hasNvidia = hardware?.recommendedBackend == ComputeBackend.CUDA || File("/dev/nvidia0").exists()
            val pipArgs = buildList {
                add("install"); add("--no-cache-dir"); add("--prefer-binary"); add("--upgrade")
                if (!isWin && !hasNvidia) {
                    add("--extra-index-url"); add("https://wheels.vllm.ai/cpu")
                }
                add("vllm")
            }
            val modeNote = if (!isWin && !hasNvidia) "CPU 백엔드 휠 설치 중 (CUDA GPU 미감지)…" else "vLLM 패키지 설치 중 (수 분 소요)…"
            runPipStreaming(
                kind = DesktopEngineKind.VLLM,
                targetDir = targetDir,
                pipBin = pipBin,
                args = pipArgs,
                label = modeNote,
                onProgress = onProgress
            )
            check(vllmBin.isFile) { "vLLM installed but executable missing at ${vllmBin.absolutePath}" }
            vllmBin.setExecutable(true)
            onProgress(EngineInstallProgress(DesktopEngineKind.VLLM, "vLLM 설치 완료", 1f, isFinished = true))
            vllmBin
        }.onFailure { err ->
            onProgress(EngineInstallProgress(DesktopEngineKind.VLLM, err.message ?: "vLLM install failed", isFinished = true, isError = true))
        }
    }

    private fun runPipStreaming(
        kind: DesktopEngineKind,
        targetDir: File,
        pipBin: File,
        args: List<String>,
        label: String,
        onProgress: (EngineInstallProgress) -> Unit
    ) {
        val tmpDir = File(targetDir, ".tmp").apply { deleteRecursively(); mkdirs() }
        val cacheDir = File(targetDir, ".pip-cache").apply { mkdirs() }
        onProgress(EngineInstallProgress(kind, label, null))
        try {
            val pb = ProcessBuilder(listOf(pipBin.absolutePath) + args).redirectErrorStream(true)
            pb.environment()["TMPDIR"] = tmpDir.absolutePath
            pb.environment()["TEMP"] = tmpDir.absolutePath
            pb.environment()["PIP_CACHE_DIR"] = cacheDir.absolutePath
            val proc = pb.start()
            val tail = ArrayDeque<String>(8)
            proc.inputStream.bufferedReader().forEachLine { line ->
                val clean = line.trim()
                if (clean.isNotEmpty()) {
                    if (tail.size >= 8) tail.removeFirst()
                    tail.addLast(clean)
                    if (clean.startsWith("Downloading") || clean.startsWith("Installing") || clean.startsWith("Collecting")) {
                        onProgress(EngineInstallProgress(kind, "${kind.label}: ${clean.take(78)}", null))
                    }
                }
            }
            val code = proc.waitFor()
            check(code == 0) { "pip failed ($code): ${tail.takeLast(4).joinToString(" | ")}" }
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    internal fun selectStrataUrl(isWin: Boolean, hardware: HardwareProfile?): String {
        val gpu = hardware?.gpuName?.lowercase().orEmpty()
        val isIntelArc = "arc" in gpu || ("intel" in gpu && "nvidia" !in gpu && "radeon" !in gpu)
        if (isIntelArc && !isWin) return STRATA_LINUX_SYCL
        val isAmd = hardware?.recommendedBackend != ComputeBackend.CUDA && ("radeon" in gpu || "amd" in gpu)
        if (!isAmd) return if (isWin) STRATA_WIN_CUDA13_URL else STRATA_LINUX_CUDA13_URL
        return when {
            "rx 9" in gpu || "9070" in gpu || "rdna4" in gpu -> if (isWin) STRATA_WIN_HIP_RX9070 else STRATA_LINUX_HIP_RX9070
            "rx 7" in gpu || "7900" in gpu || "rdna3" in gpu -> if (isWin) STRATA_WIN_HIP_RDNA3 else STRATA_LINUX_HIP_RX7900
            "rx 6" in gpu || "6800" in gpu || "rdna2" in gpu -> if (isWin) STRATA_WIN_HIP_RDNA2 else STRATA_LINUX_HIP_RX6000
            else -> if (isWin) STRATA_WIN_HIP_RDNA2 else STRATA_LINUX_HIP_HALO
        }
    }

    internal fun selectPolystrataUrl(isWin: Boolean, hardware: HardwareProfile?): String {
        val gpu = hardware?.gpuName?.lowercase().orEmpty()
        val isAmd = hardware?.recommendedBackend != ComputeBackend.CUDA && ("radeon" in gpu || "amd" in gpu)
        if (!isAmd) return if (isWin) POLYSTRATA_WIN_CUDA_URL else POLYSTRATA_LINUX_CUDA_URL
        return when {
            "rx 9" in gpu || "rdna 4" in gpu || "rdna4" in gpu -> if (isWin) POLYSTRATA_WIN_HIP_RDNA4 else POLYSTRATA_LINUX_HIP_RDNA4
            "rx 7" in gpu || "rdna 3" in gpu || "rdna3" in gpu -> if (isWin) POLYSTRATA_WIN_HIP_RDNA3 else POLYSTRATA_LINUX_HIP_RDNA3
            "rx 6" in gpu || "rdna 2" in gpu || "rdna2" in gpu -> if (isWin) POLYSTRATA_WIN_HIP_RDNA2 else POLYSTRATA_LINUX_HIP_RDNA2
            "rx 5" in gpu || "rdna 1" in gpu || "rdna1" in gpu -> if (isWin) POLYSTRATA_WIN_HIP_RDNA1 else POLYSTRATA_LINUX_HIP_RDNA1
            else -> if (isWin) POLYSTRATA_WIN_HIP_IGPU else POLYSTRATA_LINUX_HIP_IGPU
        }
    }

    companion object {
        const val LLAMA_TAG = "b12870"
        const val LLAMA_LINUX_VULKAN_URL = "https://github.com/ggml-org/llama.cpp/releases/download/$LLAMA_TAG/llama-$LLAMA_TAG-bin-ubuntu-vulkan-x64.tar.gz"
        const val LLAMA_WIN_VULKAN_URL = "https://github.com/ggml-org/llama.cpp/releases/download/$LLAMA_TAG/llama-$LLAMA_TAG-bin-win-vulkan-x64.zip"

        const val STRATA_TAG = "v0.2.24"
        const val STRATA_ENGINE_VER = "0.1.72"
        const val STRATA_SOURCE_URL = "https://github.com/Niko1221/Strata/archive/refs/tags/$STRATA_TAG.tar.gz"
        const val STRATA_LINUX_CUDA13_URL = "https://github.com/Niko1221/Strata/releases/download/$STRATA_TAG/strata-engine-$STRATA_ENGINE_VER-linux-x86_64-cuda-cuda13.tar.gz"
        const val STRATA_LINUX_HIP_HALO = "https://github.com/Niko1221/Strata/releases/download/$STRATA_TAG/strata-engine-$STRATA_ENGINE_VER-linux-x86_64-hip-halo.tar.gz"
        const val STRATA_LINUX_HIP_RX6000 = "https://github.com/Niko1221/Strata/releases/download/$STRATA_TAG/strata-engine-$STRATA_ENGINE_VER-linux-x86_64-hip-rx6000.tar.gz"
        const val STRATA_LINUX_HIP_RX7900 = "https://github.com/Niko1221/Strata/releases/download/$STRATA_TAG/strata-engine-$STRATA_ENGINE_VER-linux-x86_64-hip-rx7900.tar.gz"
        const val STRATA_LINUX_HIP_RX9070 = "https://github.com/Niko1221/Strata/releases/download/$STRATA_TAG/strata-engine-$STRATA_ENGINE_VER-linux-x86_64-hip-rx9070.tar.gz"
        const val STRATA_LINUX_SYCL = "https://github.com/Niko1221/Strata/releases/download/$STRATA_TAG/strata-engine-$STRATA_ENGINE_VER-linux-x86_64-sycl.tar.gz"
        const val STRATA_WIN_CUDA13_URL = "https://github.com/Niko1221/Strata/releases/download/$STRATA_TAG/strata-engine-$STRATA_ENGINE_VER-windows-x86_64-cuda-cuda13.tar.gz"
        const val STRATA_WIN_HIP_RDNA2 = "https://github.com/Niko1221/Strata/releases/download/$STRATA_TAG/strata-engine-$STRATA_ENGINE_VER-windows-x86_64-hip-rdna2.tar.gz"
        const val STRATA_WIN_HIP_RDNA3 = "https://github.com/Niko1221/Strata/releases/download/$STRATA_TAG/strata-engine-$STRATA_ENGINE_VER-windows-x86_64-hip-rdna3.tar.gz"
        const val STRATA_WIN_HIP_RX9070 = "https://github.com/Niko1221/Strata/releases/download/$STRATA_TAG/strata-engine-$STRATA_ENGINE_VER-windows-x86_64-hip-rx9070.tar.gz"

        const val POLYSTRATA_TAG = "v0.2.20-poly.9"
        const val POLYSTRATA_SOURCE_URL = "https://github.com/simplexai-labs/PolyStrata/archive/refs/tags/$POLYSTRATA_TAG.tar.gz"
        const val POLYSTRATA_LINUX_CUDA_URL = "https://github.com/simplexai-labs/PolyStrata/releases/download/$POLYSTRATA_TAG/strata-poly-linux-x64-cuda13-6a6e023b1970c1e2.tar.gz"
        const val POLYSTRATA_WIN_CUDA_URL = "https://github.com/simplexai-labs/PolyStrata/releases/download/$POLYSTRATA_TAG/strata-poly-windows-x64-6a6e023b1970c1e2.zip"
        const val POLYSTRATA_LINUX_HIP_IGPU = "https://github.com/simplexai-labs/PolyStrata/releases/download/$POLYSTRATA_TAG/strata-poly-linux-x64-hip-igpu-798eb331d6e15658.tar.gz"
        const val POLYSTRATA_WIN_HIP_IGPU = "https://github.com/simplexai-labs/PolyStrata/releases/download/$POLYSTRATA_TAG/strata-poly-windows-x64-hip-igpu-798eb331d6e15658.zip"
        const val POLYSTRATA_LINUX_HIP_RDNA1 = "https://github.com/simplexai-labs/PolyStrata/releases/download/$POLYSTRATA_TAG/strata-poly-linux-x64-hip-rdna1-798eb331d6e15658.tar.gz"
        const val POLYSTRATA_WIN_HIP_RDNA1 = "https://github.com/simplexai-labs/PolyStrata/releases/download/$POLYSTRATA_TAG/strata-poly-windows-x64-hip-rdna1-798eb331d6e15658.zip"
        const val POLYSTRATA_LINUX_HIP_RDNA2 = "https://github.com/simplexai-labs/PolyStrata/releases/download/$POLYSTRATA_TAG/strata-poly-linux-x64-hip-rdna2-798eb331d6e15658.tar.gz"
        const val POLYSTRATA_WIN_HIP_RDNA2 = "https://github.com/simplexai-labs/PolyStrata/releases/download/$POLYSTRATA_TAG/strata-poly-windows-x64-hip-rdna2-798eb331d6e15658.zip"
        const val POLYSTRATA_LINUX_HIP_RDNA3 = "https://github.com/simplexai-labs/PolyStrata/releases/download/$POLYSTRATA_TAG/strata-poly-linux-x64-hip-rdna3-798eb331d6e15658.tar.gz"
        const val POLYSTRATA_WIN_HIP_RDNA3 = "https://github.com/simplexai-labs/PolyStrata/releases/download/$POLYSTRATA_TAG/strata-poly-windows-x64-hip-rdna3-798eb331d6e15658.zip"
        const val POLYSTRATA_LINUX_HIP_RDNA4 = "https://github.com/simplexai-labs/PolyStrata/releases/download/$POLYSTRATA_TAG/strata-poly-linux-x64-hip-rdna4-798eb331d6e15658.tar.gz"
        const val POLYSTRATA_WIN_HIP_RDNA4 = "https://github.com/simplexai-labs/PolyStrata/releases/download/$POLYSTRATA_TAG/strata-poly-windows-x64-hip-rdna4-798eb331d6e15658.zip"
    }
}
