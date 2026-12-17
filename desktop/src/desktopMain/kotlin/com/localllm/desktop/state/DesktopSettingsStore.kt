package com.localllm.desktop.state

import com.localllm.android.model.GenerationSettings
import com.localllm.desktop.engine.ApiEndpointFormat
import com.localllm.desktop.engine.DesktopEngineKind
import com.localllm.desktop.engine.EngineConnectionMode
import com.localllm.desktop.hardware.ComputeBackend
import com.localllm.shared.core.crypto.AesGcmCipher
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets
import javax.crypto.SecretKey

data class DesktopPreferences(
    val settings: GenerationSettings = GenerationSettings(),
    val activeEngine: DesktopEngineKind = DesktopEngineKind.LLAMA_CPP,
    val connectionMode: EngineConnectionMode = EngineConnectionMode.MANAGED,
    val endpointFormat: ApiEndpointFormat = ApiEndpointFormat.OLLAMA,
    val externalBaseUrl: String = ApiEndpointFormat.OLLAMA.defaultBaseUrl,
    val externalApiKey: String = "",
    val computeBackend: ComputeBackend = ComputeBackend.AUTO,
    val llamaServerBinaryPath: String = "",
    val strataBinaryPath: String = "",
    val strataVramReserveMib: Int = 512,
    val polystrataBinaryPath: String = "",
    val polystrataVramReserveMib: Int = 512,
    val vllmBinaryPath: String = "",
    val vllmGpuMemoryUtil: Float = 0.85f,
    val vllmTensorParallel: Int = 1,
    val activeModelPath: String = "",
    val activeMmprojPath: String = "",
    val activeDrafterPath: String = "",
    val modelDrafterOverrides: Map<String, String> = emptyMap(),
    val systemPrompt: String = "",
    val watchedFolders: List<String> = emptyList(),
    val customModelFolders: List<String> = emptyList(),
    val stdioMcpCommand: String = "",
    val remoteMcpUrl: String = "",
    val mcpBearerToken: String = "",
    val apiServerEnabled: Boolean = false,
    val apiServerBindLan: Boolean = false,
    val minimizeToTray: Boolean = false,
    val lanP2pEnabled: Boolean = false,
    val firstRunCompleted: Boolean = false
)

/**
 * Persists desktop preferences (including active engine, 5-format API endpoint config,
 * theme, language, watched RAG folders, and AES-256-GCM encrypted credentials).
 */
class DesktopSettingsStore(
    private val configDir: File = defaultConfigDir(),
    private val key: SecretKey = AesGcmCipher.loadOrCreateKeyFile(File(configDir, "desktop.key"))
) {
    private val file = File(configDir, "settings.json")

    fun load(): DesktopPreferences {
        if (!file.isFile) return DesktopPreferences()
        return runCatching {
            val json = JSONObject(file.readText(StandardCharsets.UTF_8))
            val base = GenerationSettings()
            val settings = base.copy(
                contextWindow = json.optInt("context_window", base.contextWindow),
                temperature = json.optDouble("temperature", base.temperature.toDouble()).toFloat(),
                topP = json.optDouble("top_p", base.topP.toDouble()).toFloat(),
                topK = json.optInt("top_k", base.topK),
                repetitionPenalty = json.optDouble("repetition_penalty", base.repetitionPenalty.toDouble()).toFloat(),
                gpuLayers = json.optInt("gpu_layers", base.gpuLayers),
                enableGpuAcceleration = json.optBoolean("enable_gpu", base.enableGpuAcceleration),
                enableMtp = json.optBoolean("enable_mtp", base.enableMtp),
                darkModePreference = json.optString("dark_mode", "dark"),
                themeColorName = json.optString("theme_color", "seaglass"),
                languagePreference = json.optString("language", "en"),
                autoCheckUpdates = json.optBoolean("auto_check_updates", false),
                hfToken = decryptField(json.optString("hf_token_enc", ""))
            )
            val endpointFmt = ApiEndpointFormat.fromId(json.optString("endpoint_format", ApiEndpointFormat.OLLAMA.id))
            DesktopPreferences(
                settings = settings,
                activeEngine = DesktopEngineKind.fromId(json.optString("active_engine", DesktopEngineKind.LLAMA_CPP.id)),
                connectionMode = EngineConnectionMode.fromId(json.optString("connection_mode", EngineConnectionMode.MANAGED.id)),
                endpointFormat = endpointFmt,
                externalBaseUrl = json.optString("external_base_url", endpointFmt.defaultBaseUrl),
                externalApiKey = decryptField(json.optString("external_api_key_enc", "")),
                computeBackend = ComputeBackend.fromId(json.optString("compute_backend", "auto")),
                llamaServerBinaryPath = json.optString("llama_binary", ""),
                strataBinaryPath = json.optString("strata_binary", ""),
                strataVramReserveMib = json.optInt("strata_vram_reserve_mib", 512),
                polystrataBinaryPath = json.optString("polystrata_binary", ""),
                polystrataVramReserveMib = json.optInt("polystrata_vram_reserve_mib", 512),
                vllmBinaryPath = json.optString("vllm_binary", ""),
                vllmGpuMemoryUtil = json.optDouble("vllm_gpu_memory_util", 0.85).toFloat(),
                vllmTensorParallel = json.optInt("vllm_tensor_parallel", 1),
                activeModelPath = json.optString("active_model_path", ""),
                activeMmprojPath = json.optString("active_mmproj_path", ""),
                activeDrafterPath = json.optString("active_drafter_path", ""),
                modelDrafterOverrides = json.optJSONObject("model_drafter_overrides").toStringMap(),
                systemPrompt = json.optString("system_prompt", ""),
                watchedFolders = json.optJSONArray("watched_folders").toStringList(),
                customModelFolders = json.optJSONArray("custom_model_folders").toStringList(),
                stdioMcpCommand = json.optString("stdio_mcp_command", ""),
                remoteMcpUrl = json.optString("remote_mcp_url", ""),
                mcpBearerToken = decryptField(json.optString("mcp_token_enc", "")),
                apiServerEnabled = json.optBoolean("api_server_enabled", false),
                apiServerBindLan = json.optBoolean("api_server_bind_lan", false),
                minimizeToTray = json.optBoolean("minimize_to_tray", false),
                lanP2pEnabled = json.optBoolean("lan_p2p_enabled", false),
                firstRunCompleted = json.optBoolean("first_run_completed", false)
            )
        }.getOrDefault(DesktopPreferences())
    }

    fun save(prefs: DesktopPreferences) {
        configDir.mkdirs()
        val s = prefs.settings
        val json = JSONObject()
            .put("context_window", s.contextWindow)
            .put("temperature", s.temperature.toDouble())
            .put("top_p", s.topP.toDouble())
            .put("top_k", s.topK)
            .put("repetition_penalty", s.repetitionPenalty.toDouble())
            .put("gpu_layers", s.gpuLayers)
            .put("enable_gpu", s.enableGpuAcceleration)
            .put("enable_mtp", s.enableMtp)
            .put("dark_mode", s.darkModePreference)
            .put("theme_color", s.themeColorName)
            .put("language", s.languagePreference)
            .put("auto_check_updates", s.autoCheckUpdates)
            .put("hf_token_enc", encryptField(s.hfToken))
            .put("active_engine", prefs.activeEngine.id)
            .put("connection_mode", prefs.connectionMode.id)
            .put("endpoint_format", prefs.endpointFormat.id)
            .put("external_base_url", prefs.externalBaseUrl)
            .put("external_api_key_enc", encryptField(prefs.externalApiKey))
            .put("compute_backend", prefs.computeBackend.id)
            .put("llama_binary", prefs.llamaServerBinaryPath)
            .put("strata_binary", prefs.strataBinaryPath)
            .put("strata_vram_reserve_mib", prefs.strataVramReserveMib)
            .put("polystrata_binary", prefs.polystrataBinaryPath)
            .put("polystrata_vram_reserve_mib", prefs.polystrataVramReserveMib)
            .put("vllm_binary", prefs.vllmBinaryPath)
            .put("vllm_gpu_memory_util", prefs.vllmGpuMemoryUtil.toDouble())
            .put("vllm_tensor_parallel", prefs.vllmTensorParallel)
            .put("active_model_path", prefs.activeModelPath)
            .put("active_mmproj_path", prefs.activeMmprojPath)
            .put("active_drafter_path", prefs.activeDrafterPath)
            .put("model_drafter_overrides", JSONObject(prefs.modelDrafterOverrides))
            .put("system_prompt", prefs.systemPrompt)
            .put("watched_folders", JSONArray(prefs.watchedFolders))
            .put("custom_model_folders", JSONArray(prefs.customModelFolders))
            .put("stdio_mcp_command", prefs.stdioMcpCommand)
            .put("remote_mcp_url", prefs.remoteMcpUrl)
            .put("mcp_token_enc", encryptField(prefs.mcpBearerToken))
            .put("api_server_enabled", prefs.apiServerEnabled)
            .put("api_server_bind_lan", prefs.apiServerBindLan)
            .put("minimize_to_tray", prefs.minimizeToTray)
            .put("lan_p2p_enabled", prefs.lanP2pEnabled)
            .put("first_run_completed", prefs.firstRunCompleted)
        file.writeText(json.toString(2), StandardCharsets.UTF_8)
    }

    private fun encryptField(value: String): String =
        if (value.isBlank()) "" else AesGcmCipher.encrypt(value, key)

    private fun decryptField(value: String): String =
        if (value.isBlank()) "" else runCatching { AesGcmCipher.decrypt(value, key) }.getOrDefault("")

    private fun JSONArray?.toStringList(): List<String> = buildList {
        if (this@toStringList == null) return@buildList
        for (i in 0 until length()) {
            optString(i).takeIf { it.isNotBlank() }?.let(::add)
        }
    }

    private fun JSONObject?.toStringMap(): Map<String, String> = buildMap {
        if (this@toStringMap == null) return@buildMap
        keys().forEach { k ->
            val v = optString(k)
            if (k.isNotBlank() && v.isNotBlank()) put(k, v)
        }
    }

    companion object {
        fun defaultConfigDir(): File = File(System.getProperty("user.home", "."), ".config/offconai-desktop")
    }
}
