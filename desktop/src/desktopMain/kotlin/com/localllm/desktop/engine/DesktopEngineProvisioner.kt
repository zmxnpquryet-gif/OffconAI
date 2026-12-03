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
 * - `llama.cpp` and `mistral.rs` ship pre-bundled inside the app distribution (`engines/...`),
 *   and can also be repaired/reinstalled into `~/.local/share/OffconAI/engines/...`.
 * - `PolyStrata` downloads the GPU-matched `v0.2.20-poly.9` engine (NVIDIA CUDA 13 or AMD HIP)
 *   plus its `terminal/serve` OpenAI HTTP bridge & lightweight `.venv`.
 * - `vLLM` installs cleanly into an isolated venv at `~/.local/share/OffconAI/engines/vllm/.venv`.
 *
 * Offline-first invariant: zero automatic network calls; runs ONLY when user clicks Install.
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
            DesktopEngineKind.MISTRAL_RS -> installArchiveEngine(
                kind = kind,
                subDir = "mistral-rs",
                url = if (isWin) MISTRALRS_WIN_CPU_URL else MISTRALRS_LINUX_CPU_URL,
                archiveName = if (isWin) "mistralrs-$MISTRALRS_TAG-win-cpu.zip" else "mistralrs-$MISTRALRS_TAG-linux-cpu.tar.gz",
                expectedBinary = if (isWin) "mistralrs.exe" else "mistralrs",
                onProgress = onProgress
            )
            DesktopEngineKind.POLYSTRATA -> installPolystrata(isWin, hardware, onProgress)
            DesktopEngineKind.VLLM -> installVllmVenv(isWin, onProgress)
        }
    }

    private suspend fun installPolystrata(
        isWin: Boolean,
        hardware: HardwareProfile?,
        onProgress: (EngineInstallProgress) -> Unit
    ): Result<File> {
        val url = selectPolystrataUrl(isWin, hardware)
        val archiveName = if (isWin) "strata-poly-win.zip" else "strata-poly-linux.tar.gz"
        val binRes = installArchiveEngine(
            kind = DesktopEngineKind.POLYSTRATA,
            subDir = "polystrata",
            url = url,
            archiveName = archiveName,
            expectedBinary = if (isWin) "strata-poly.exe" else "strata-poly",
            onProgress = onProgress,
            finishOnExtract = false
        )
        val bin = binRes.getOrElse { return binRes }
        val targetDir = File(managedRoot, "polystrata")

        // Install PolyStrata's terminal/serve HTTP bridge + minimal Python runtime
        val srcArchive = File(targetDir, "polystrata-src.tar.gz")
        onProgress(EngineInstallProgress(DesktopEngineKind.POLYSTRATA, "PolyStrata HTTP 서버 브리지 다운로드 중…", null))
        val dlSrc = downloader.download("engine-polystrata-src", POLYSTRATA_SOURCE_URL, srcArchive)
        if (dlSrc.isFailure) {
            val msg = dlSrc.exceptionOrNull()?.message ?: "PolyStrata source download failed"
            onProgress(EngineInstallProgress(DesktopEngineKind.POLYSTRATA, msg, isFinished = true, isError = true))
            return Result.failure(dlSrc.exceptionOrNull() ?: IllegalStateException(msg))
        }

        val bridgeRes = runCatching {
            val tmp = File(targetDir, "src-tmp").apply { deleteRecursively(); mkdirs() }
            val tarProc = ProcessBuilder("tar", "-xzf", srcArchive.absolutePath, "-C", tmp.absolutePath, "--strip-components=1")
                .redirectErrorStream(true).start()
            check(tarProc.waitFor() == 0) { "Failed to extract PolyStrata server scripts" }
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
                onProgress(EngineInstallProgress(DesktopEngineKind.POLYSTRATA, "PolyStrata 격리 Python 환경(.venv) 생성 중…", null))
                val venvProc = ProcessBuilder(pythonCmd, "-m", "venv", venvDir.absolutePath).redirectErrorStream(true).start()
                check(venvProc.waitFor() == 0) { "Failed to create Python venv for PolyStrata" }
            }
            onProgress(EngineInstallProgress(DesktopEngineKind.POLYSTRATA, "PolyStrata 브리지 의존성 설치 중…", null))
            val pipProc = ProcessBuilder(
                pipBin.absolutePath, "install", "--quiet",
                "numpy", "jinja2", "regex", "pyyaml", "tqdm", "requests", "pillow", "psutil"
            ).redirectErrorStream(true).start()
            val tail = pipProc.inputStream.bufferedReader().readLines().takeLast(4).joinToString(" | ")
            check(pipProc.waitFor() == 0) { "pip install failed: $tail" }
            bin
        }

        return bridgeRes.onSuccess {
            onProgress(EngineInstallProgress(DesktopEngineKind.POLYSTRATA, "PolyStrata 설치 완료", 1f, isFinished = true))
        }.onFailure { err ->
            onProgress(EngineInstallProgress(DesktopEngineKind.POLYSTRATA, err.message ?: "Install failed", isFinished = true, isError = true))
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
                it.isFile && (it.name == expectedBinary || it.name == "polystrata" || it.name == "strata-poly")
            } ?: error("Expected binary $expectedBinary not found after extraction")
            bin.setExecutable(true)
            if (bin.parentFile != targetDir) {
                val link = File(targetDir, bin.name)
                if (!link.exists()) Files.createSymbolicLink(link.toPath(), bin.toPath())
            }
            bin
        }

        extractResult.fold(
            onSuccess = { bin ->
                if (finishOnExtract) onProgress(EngineInstallProgress(kind, "${kind.label} 설치 완료", 1f, isFinished = true))
                return Result.success(bin)
            },
            onFailure = { err ->
                onProgress(EngineInstallProgress(kind, err.message ?: "Install failed", isFinished = true, isError = true))
                return Result.failure(err)
            }
        )
    }

    private fun installVllmVenv(isWin: Boolean, onProgress: (EngineInstallProgress) -> Unit): Result<File> {
        val targetDir = File(managedRoot, "vllm").apply { mkdirs() }
        val venvDir = File(targetDir, ".venv")
        val pythonCmd = if (isWin) "python" else "python3"
        val pipBin = File(venvDir, if (isWin) "Scripts/pip.exe" else "bin/pip")
        val vllmBin = File(venvDir, if (isWin) "Scripts/vllm.exe" else "bin/vllm")

        return runCatching {
            onProgress(EngineInstallProgress(DesktopEngineKind.VLLM, "격리 Python 환경(.venv) 생성 중…", null))
            val createVenv = ProcessBuilder(pythonCmd, "-m", "venv", venvDir.absolutePath).redirectErrorStream(true).start()
            check(createVenv.waitFor() == 0) { "Failed to create Python venv (is python3-venv installed?)" }

            onProgress(EngineInstallProgress(DesktopEngineKind.VLLM, "vLLM 패키지 설치 중 (수 분 소요)…", null))
            val installProc = ProcessBuilder(pipBin.absolutePath, "install", "--upgrade", "vllm").redirectErrorStream(true).start()
            val logTail = installProc.inputStream.bufferedReader().readLines().takeLast(6).joinToString(" | ")
            check(installProc.waitFor() == 0 && vllmBin.isFile) { "pip install vllm failed: $logTail" }
            vllmBin.setExecutable(true)
            onProgress(EngineInstallProgress(DesktopEngineKind.VLLM, "vLLM 설치 완료", 1f, isFinished = true))
            vllmBin
        }.onFailure { err ->
            onProgress(EngineInstallProgress(DesktopEngineKind.VLLM, err.message ?: "vLLM install failed", isFinished = true, isError = true))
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

        const val MISTRALRS_TAG = "v0.9.5"
        const val MISTRALRS_LINUX_CPU_URL = "https://github.com/EricLBuehler/mistral.rs/releases/download/$MISTRALRS_TAG/mistralrs-cpu-x86_64-unknown-linux-gnu.tar.gz"
        const val MISTRALRS_WIN_CPU_URL = "https://github.com/EricLBuehler/mistral.rs/releases/download/$MISTRALRS_TAG/mistralrs-cpu-x86_64-pc-windows-msvc.zip"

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
