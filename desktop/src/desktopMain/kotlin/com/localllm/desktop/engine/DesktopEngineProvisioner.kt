package com.localllm.desktop.engine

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
 * - `llama.cpp` ships pre-bundled inside the app distribution (`lib/app/resources/engines/llama-cpp`),
 *   and can also be installed/repaired into `~/.local/share/OffconAI/engines/llama-cpp`.
 * - `PolyStrata` downloads the pinned official release archive into `~/.local/share/OffconAI/engines/polystrata`.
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
            DesktopEngineKind.POLYSTRATA -> installArchiveEngine(
                kind = kind,
                subDir = "polystrata",
                url = if (isWin) POLYSTRATA_WIN_URL else POLYSTRATA_LINUX_URL,
                archiveName = if (isWin) "strata-poly-win.zip" else "strata-poly-linux.tar.gz",
                expectedBinary = if (isWin) "strata-poly.exe" else "strata-poly",
                onProgress = onProgress
            )
            DesktopEngineKind.VLLM -> installVllmVenv(isWin, onProgress)
        }
    }

    private suspend fun installArchiveEngine(
        kind: DesktopEngineKind,
        subDir: String,
        url: String,
        archiveName: String,
        expectedBinary: String,
        onProgress: (EngineInstallProgress) -> Unit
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
                    // Fallback without --strip-components for flat archives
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
                onProgress(EngineInstallProgress(kind, "${kind.label} 설치 완료", 1f, isFinished = true))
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

    companion object {
        const val LLAMA_TAG = "b12870"
        const val LLAMA_LINUX_VULKAN_URL = "https://github.com/ggml-org/llama.cpp/releases/download/$LLAMA_TAG/llama-$LLAMA_TAG-bin-ubuntu-vulkan-x64.tar.gz"
        const val LLAMA_WIN_VULKAN_URL = "https://github.com/ggml-org/llama.cpp/releases/download/$LLAMA_TAG/llama-$LLAMA_TAG-bin-win-vulkan-x64.zip"

        const val POLYSTRATA_TAG = "v0.2.20-poly.8"
        const val POLYSTRATA_LINUX_URL = "https://github.com/simplexai-labs/PolyStrata/releases/download/$POLYSTRATA_TAG/strata-poly-linux-x64-cuda13-5f7cf81219316258.tar.gz"
        const val POLYSTRATA_WIN_URL = "https://github.com/simplexai-labs/PolyStrata/releases/download/$POLYSTRATA_TAG/strata-poly-windows-x64-5f7cf81219316258.zip"
    }
}
