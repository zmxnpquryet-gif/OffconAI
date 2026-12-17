package com.localllm.android.model

data class GenerationSettings(
    val runtime: ModelRuntimeType = ModelRuntimeType.LLAMA_CPP,
    val contextWindow: Int = 4096,
    val temperature: Float = 0.7f,
    val topP: Float = 0.9f,
    val topK: Int = 40,
    val repetitionPenalty: Float = 1.1f,
    val enableMtp: Boolean = true, // Multi-token prediction
    val reasoningEffort: Float = 0.5f, // 0.2 (Low), 0.5 (Medium), 0.8 (High), 1.0 (Max)
    val showPerformanceMetrics: Boolean = true, // Display TPS and PP speed
    val enableIndexingAcceleration: Boolean = true, // KV-cache / Prompt cache
    val enableGpuAcceleration: Boolean = true, // Hardware GPU/NPU acceleration
    val gpuLayers: Int = 99, // Offloaded GPU layers for llama.cpp (0 = CPU only, 99 = full offload)
    val kvCacheQuantization: KvCacheQuantization = KvCacheQuantization.F16, // llama.cpp KV-cache precision
    /**
     * Load exactly what is configured: no footprint refusal, no automatic context
     * reduction, no reduced-context fallback candidates, no watchdog stop.
     */
    val ignoreMemoryLimits: Boolean = false,
    val apiServerBindAddress: String = "127.0.0.1", // "127.0.0.1" (secure local) or "0.0.0.0" (LAN)
    val apiServerRequireAuth: Boolean = true, // Require Bearer API key for OllamaApiServer
    val mcpServerUrl: String = "",
    val isMcpEnabled: Boolean = false,
    /**
     * Tool calling. Off skips the tools block in the prompt and never parses calls:
     * a low-end device saves the prefill that the tool schemas would cost.
     */
    val toolCallsEnabled: Boolean = true,
    /**
     * The app's bundled instruction prompt. Off sends no system message unless tools
     * or reasoning instructions need one, which cuts prefill on weak hardware.
     */
    val builtInSystemPromptEnabled: Boolean = true,
    val darkModePreference: String = "dark", // "system", "dark", "light"
    val themeColorName: String = "seaglass", // "seaglass", "offcon", "artistic", "liquid", "chatgpt", "cyber", "obsidian", "amber", "frost"
    val languagePreference: String = "system", // "system", "en", "ko", "zh"
    val hfSource: String = "official", // "official", "mirror" — 模型下载源
    val hfToken: String = "", // Optional Hugging Face Access Token for gated/private models
    val autoCheckUpdates: Boolean = false // Opt-in GitHub release check on startup (default OFF)
) {
    val isApiExternalAccessEnabled: Boolean
        get() = apiServerBindAddress == "0.0.0.0"

    /** Localized tier label; thresholds live in [ReasoningEffortTier] so the composer agrees. */
    val reasoningEffortLabel: String
        get() = ReasoningEffortTier.of(reasoningEffort).localizedLabel()
}
