package com.localllm.desktop.state

import com.localllm.android.model.GenerationSettings
import com.localllm.desktop.hardware.ComputeBackend
import com.localllm.shared.core.crypto.AesGcmCipher
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets
import javax.crypto.SecretKey

data class DesktopPreferences(
    val settings: GenerationSettings = GenerationSettings(),
    val computeBackend: ComputeBackend = ComputeBackend.AUTO,
    val llamaServerBinaryPath: String = "",
    val activeModelPath: String = "",
    val activeMmprojPath: String = "",
    val systemPrompt: String = "",
    val watchedFolders: List<String> = emptyList(),
    val customModelFolders: List<String> = emptyList(),
    val stdioMcpCommand: String = "",
    val mcpBearerToken: String = "",
    val apiServerEnabled: Boolean = false,
    val apiServerBindLan: Boolean = false,
    val minimizeToTray: Boolean = false,
    val lanP2pEnabled: Boolean = false,
    val firstRunCompleted: Boolean = false
)

/**
 * Persists desktop preferences (including theme, language, watched RAG folders, and
 * AES-256-GCM encrypted credentials) to `~/.config/offconai-desktop/settings.json`.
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
                darkModePreference = json.optString("dark_mode", "dark"),
                themeColorName = json.optString("theme_color", "offcon"),
                languagePreference = json.optString("language", "en"),
                autoCheckUpdates = json.optBoolean("auto_check_updates", false),
                hfToken = decryptField(json.optString("hf_token_enc", ""))
            )
            DesktopPreferences(
                settings = settings,
                computeBackend = ComputeBackend.fromId(json.optString("compute_backend", "auto")),
                llamaServerBinaryPath = json.optString("llama_binary", ""),
                activeModelPath = json.optString("active_model_path", ""),
                activeMmprojPath = json.optString("active_mmproj_path", ""),
                systemPrompt = json.optString("system_prompt", ""),
                watchedFolders = json.optJSONArray("watched_folders").toStringList(),
                customModelFolders = json.optJSONArray("custom_model_folders").toStringList(),
                stdioMcpCommand = json.optString("stdio_mcp_command", ""),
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
            .put("dark_mode", s.darkModePreference)
            .put("theme_color", s.themeColorName)
            .put("language", s.languagePreference)
            .put("auto_check_updates", s.autoCheckUpdates)
            .put("hf_token_enc", encryptField(s.hfToken))
            .put("compute_backend", prefs.computeBackend.id)
            .put("llama_binary", prefs.llamaServerBinaryPath)
            .put("active_model_path", prefs.activeModelPath)
            .put("active_mmproj_path", prefs.activeMmprojPath)
            .put("system_prompt", prefs.systemPrompt)
            .put("watched_folders", JSONArray(prefs.watchedFolders))
            .put("custom_model_folders", JSONArray(prefs.customModelFolders))
            .put("stdio_mcp_command", prefs.stdioMcpCommand)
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

    companion object {
        fun defaultConfigDir(): File = File(System.getProperty("user.home", "."), ".config/offconai-desktop")
    }
}
