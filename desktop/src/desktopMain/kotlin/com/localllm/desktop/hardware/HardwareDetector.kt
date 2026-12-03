package com.localllm.desktop.hardware

import com.localllm.android.model.LlmModel
import com.localllm.android.model.ModelRuntimeType
import com.localllm.android.model.PromptTemplateType
import com.localllm.android.model.ToolCallTemplate
import com.localllm.desktop.engine.DesktopEngineKind
import java.io.File
import java.lang.management.ManagementFactory
import java.util.concurrent.TimeUnit

enum class ComputeBackend(val id: String, val label: String) {
    AUTO("auto", "Auto (GPU → CPU)"),
    VULKAN("vulkan", "Vulkan GPU"),
    CUDA("cuda", "NVIDIA CUDA"),
    CPU_COMPAT("cpu_compat", "CPU (Universal / No AVX2)");

    companion object {
        fun fromId(id: String?): ComputeBackend = entries.firstOrNull { it.id == id } ?: AUTO
    }
}

enum class ModelFitLevel { VRAM_FIT, SHARED_RAM_FIT, TIGHT_FIT }

data class HardwareProfile(
    val osName: String,
    val cpuCores: Int,
    val totalRamGb: Int,
    val gpuName: String,
    val vramGb: Int,
    val recommendedBackend: ComputeBackend
) {
    val summaryLine: String
        get() = buildString {
            append("${cpuCores}C · ${totalRamGb}GB RAM")
            if (vramGb > 0) append(" · $gpuName (${vramGb}GB)")
            else append(" · CPU")
        }

    fun fitFor(sizeBytes: Long): ModelFitLevel {
        val neededGb = (sizeBytes / (1024.0 * 1024.0 * 1024.0)) * 1.25
        return when {
            vramGb > 0 && neededGb <= vramGb * 0.90 -> ModelFitLevel.VRAM_FIT
            neededGb <= totalRamGb * 0.65 -> ModelFitLevel.SHARED_RAM_FIT
            else -> ModelFitLevel.TIGHT_FIT
        }
    }
}

data class RecommendedModel(
    val model: LlmModel,
    val fitBadge: String,
    val estimatedTps: String,
    val category: String = "general",
    val fitLevel: ModelFitLevel = ModelFitLevel.VRAM_FIT,
    val engineKind: DesktopEngineKind = DesktopEngineKind.LLAMA_CPP,
    val formatTag: String = "GGUF",
    val isDirectDownload: Boolean = true
)

/**
 * Local-only hardware detector and verified GGUF desktop catalog.
 * Zero network calls; selects safe GPU (CUDA/Vulkan) or universal CPU fallback.
 */
object HardwareDetector {

    fun detect(): HardwareProfile {
        val os = System.getProperty("os.name").orEmpty().ifBlank { "Desktop" }
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val ramGb = detectSystemRamGb()
        val (gpuName, vramGb, backend) = detectGpu()
        return HardwareProfile(
            osName = os,
            cpuCores = cores,
            totalRamGb = ramGb,
            gpuName = gpuName,
            vramGb = vramGb,
            recommendedBackend = backend
        )
    }

    /** Top 3 picks for the quick-start wizard. */
    fun recommendModels(profile: HardwareProfile): List<RecommendedModel> =
        curatedDesktopCatalog(profile).filter { it.engineKind == DesktopEngineKind.LLAMA_CPP }.take(3)

    /** Full curated desktop catalog across all supported inference engines. */
    fun curatedDesktopCatalog(profile: HardwareProfile): List<RecommendedModel> =
        DesktopModelCatalog.curatedCatalog(profile)

    private fun detectSystemRamGb(): Int {
        val memInfo = File("/proc/meminfo")
        if (memInfo.isFile) {
            runCatching {
                val line = memInfo.useLines { lines -> lines.firstOrNull { it.startsWith("MemTotal:") } }
                val kb = line?.split(Regex("\\s+"))?.getOrNull(1)?.toLongOrNull()
                if (kb != null && kb > 0) return ((kb / (1024L * 1024L)).toInt()).coerceAtLeast(4)
            }
        }
        return runCatching {
            val bean = ManagementFactory.getOperatingSystemMXBean()
            val method = bean.javaClass.getMethod("getTotalMemorySize")
            val bytes = (method.invoke(bean) as? Long) ?: 0L
            (bytes / (1024L * 1024L * 1024L)).toInt().coerceAtLeast(4)
        }.getOrDefault(16)
    }

    private fun detectGpu(): Triple<String, Int, ComputeBackend> {
        // 1) Bundled llama-server --list-devices (exact live CUDA/Vulkan/ROCm detection!)
        findBundledLlamaServer()?.let { server ->
            runCommandWithLibPath(listOf(server.absolutePath, "--list-devices"), server.parentFile)?.let { out ->
                parseLlamaListDevices(out)?.let { return it }
            }
        }
        // 2) NVIDIA CUDA via nvidia-smi
        runCommand(listOf("nvidia-smi", "--query-gpu=name,memory.total", "--format=csv,noheader,nounits"))?.let { out ->
            val first = out.lineSequence().firstOrNull { it.isNotBlank() }
            if (first != null) {
                val parts = first.split(',').map { it.trim() }
                val name = parts.getOrNull(0).orEmpty().ifBlank { "NVIDIA GPU" }
                val mb = parts.getOrNull(1)?.toIntOrNull() ?: 0
                if (mb > 0) return Triple(name, (mb + 512) / 1024, ComputeBackend.CUDA)
            }
        }
        // 3) Vulkan GPU via vulkaninfo --summary
        runCommand(listOf("vulkaninfo", "--summary"))?.let { out ->
            val deviceName = out.lineSequence()
                .firstOrNull { it.contains("deviceName", ignoreCase = true) }
                ?.substringAfter('=')?.trim()
            if (!deviceName.isNullOrBlank() && !deviceName.contains("llvmpipe", ignoreCase = true)) {
                return Triple(deviceName, 4, ComputeBackend.VULKAN)
            }
        }
        // 4) Linux Vulkan ICD fallback (AMD RADV / Intel ANV)
        val icdDir = File("/usr/share/vulkan/icd.d")
        if (File(icdDir, "radeon_icd.json").isFile) return Triple("AMD Vulkan GPU", 4, ComputeBackend.VULKAN)
        if (File(icdDir, "intel_icd.json").isFile) return Triple("Intel Vulkan GPU", 4, ComputeBackend.VULKAN)
        return Triple("CPU", 0, ComputeBackend.CPU_COMPAT)
    }

    internal fun parseLlamaListDevices(output: String): Triple<String, Int, ComputeBackend>? {
        val regex = Regex("""^\s*(CUDA|Vulkan|ROCm|Metal)\d+:\s*(.+?)\s*\((\d+)\s*MiB""", RegexOption.IGNORE_CASE)
        for (line in output.lineSequence()) {
            val match = regex.find(line) ?: continue
            val api = match.groupValues[1].lowercase()
            val name = match.groupValues[2].substringBefore(" (RADV").trim()
            val mib = match.groupValues[3].toIntOrNull() ?: 0
            val gb = ((mib + 512) / 1024).coerceAtLeast(1)
            val backend = when (api) {
                "cuda" -> ComputeBackend.CUDA
                else -> ComputeBackend.VULKAN
            }
            return Triple(name, gb, backend)
        }
        return null
    }

    private fun findBundledLlamaServer(): File? {
        val binName = if (System.getProperty("os.name").lowercase().contains("win")) "llama-server.exe" else "llama-server"
        val candidates = listOfNotNull(
            System.getProperty("compose.application.resources.dir")?.takeIf { it.isNotBlank() }?.let { File(it, "engines/llama-cpp/$binName") },
            File("build/bundled-engines/common/engines/llama-cpp/$binName"),
            File("desktop/build/bundled-engines/common/engines/llama-cpp/$binName"),
            File(System.getProperty("user.home", "."), ".local/share/OffconAI/engines/llama-cpp/$binName")
        )
        return candidates.firstOrNull { it.isFile }?.also {
            if (!it.canExecute()) runCatching { it.setExecutable(true) }
        }
    }

    private fun runCommandWithLibPath(cmd: List<String>, libDir: File?): String? = runCatching {
        val pb = ProcessBuilder(cmd).redirectErrorStream(true)
        if (libDir != null) {
            val env = pb.environment()
            val cur = env["LD_LIBRARY_PATH"] ?: ""
            env["LD_LIBRARY_PATH"] = if (cur.isBlank()) libDir.absolutePath else "${libDir.absolutePath}:$cur"
        }
        val proc = pb.start()
        if (!proc.waitFor(2500, TimeUnit.MILLISECONDS)) {
            proc.destroyForcibly()
            return null
        }
        if (proc.exitValue() != 0) return null
        proc.inputStream.bufferedReader().readText()
    }.getOrNull()

    private fun runCommand(cmd: List<String>): String? = runCatching {
        val proc = ProcessBuilder(cmd).redirectErrorStream(true).start()
        if (!proc.waitFor(1500, TimeUnit.MILLISECONDS)) {
            proc.destroyForcibly()
            return null
        }
        if (proc.exitValue() != 0) return null
        proc.inputStream.bufferedReader().readText()
    }.getOrNull()
}
