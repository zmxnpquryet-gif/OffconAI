package com.localllm.desktop.engine

/**
 * The 4 core local inference engines managed by OffconAI Desktop.
 */
enum class DesktopEngineKind(
    val id: String,
    val label: String,
    val summary: String,
    val defaultEndpointFormat: ApiEndpointFormat
) {
    LLAMA_CPP(
        id = "llama_cpp",
        label = "llama.cpp",
        summary = "GGUF · Vulkan GPU / CPU · mmproj 비전 · 임베딩",
        defaultEndpointFormat = ApiEndpointFormat.LLAMA_CPP_NATIVE
    ),
    MISTRAL_RS(
        id = "mistral_rs",
        label = "mistral.rs",
        summary = "UQFF · ISQ (Safetensors 즉시 양자화) · GGUF · PagedAttention",
        defaultEndpointFormat = ApiEndpointFormat.MISTRAL_RS_NATIVE
    ),
    POLYSTRATA(
        id = "polystrata",
        label = "PolyStrata",
        summary = "계층형 VRAM/RAM/NVMe MoE · CUDA / AMD HIP · 대용량 MoE",
        defaultEndpointFormat = ApiEndpointFormat.POLYSTRATA_NATIVE
    ),
    VLLM(
        id = "vllm",
        label = "vLLM",
        summary = "PagedAttention · FP8 / AWQ / Safetensors · CUDA",
        defaultEndpointFormat = ApiEndpointFormat.VLLM_NATIVE
    );

    companion object {
        fun fromId(id: String?): DesktopEngineKind =
            entries.firstOrNull { it.id == id } ?: LLAMA_CPP
    }
}

/**
 * How OffconAI Desktop talks to the active inference runtime.
 */
enum class EngineConnectionMode(val id: String) {
    MANAGED("managed"),
    EXTERNAL_ENDPOINT("external");

    companion object {
        fun fromId(id: String?): EngineConnectionMode =
            entries.firstOrNull { it.id == id } ?: MANAGED
    }
}

/**
 * The 5 explicit API endpoint wire formats supported by OffconAI Desktop:
 *  - 2 local daemon presets: Ollama, LM Studio
 *  - 3 native engine defaults: llama.cpp, PolyStrata, vLLM
 */
enum class ApiEndpointFormat(
    val id: String,
    val label: String,
    val defaultBaseUrl: String,
    val chatPath: String,
    val modelsPath: String,
    val healthPath: String,
    val isOllamaNative: Boolean = false
) {
    OLLAMA(
        id = "ollama",
        label = "Ollama",
        defaultBaseUrl = "http://127.0.0.1:11434",
        chatPath = "/api/chat",
        modelsPath = "/api/tags",
        healthPath = "/api/tags",
        isOllamaNative = true
    ),
    LM_STUDIO(
        id = "lm_studio",
        label = "LM Studio",
        defaultBaseUrl = "http://127.0.0.1:1234",
        chatPath = "/v1/chat/completions",
        modelsPath = "/v1/models",
        healthPath = "/v1/models"
    ),
    LLAMA_CPP_NATIVE(
        id = "llama_cpp_native",
        label = "llama.cpp 기본",
        defaultBaseUrl = "http://127.0.0.1:8080",
        chatPath = "/v1/chat/completions",
        modelsPath = "/v1/models",
        healthPath = "/health"
    ),
    MISTRAL_RS_NATIVE(
        id = "mistral_rs_native",
        label = "mistral.rs 기본",
        defaultBaseUrl = "http://127.0.0.1:1234",
        chatPath = "/v1/chat/completions",
        modelsPath = "/v1/models",
        healthPath = "/health"
    ),
    POLYSTRATA_NATIVE(
        id = "polystrata_native",
        label = "PolyStrata 기본",
        defaultBaseUrl = "http://127.0.0.1:8000",
        chatPath = "/v1/chat/completions",
        modelsPath = "/v1/models",
        healthPath = "/v1/models"
    ),
    VLLM_NATIVE(
        id = "vllm_native",
        label = "vLLM 기본",
        defaultBaseUrl = "http://127.0.0.1:8000",
        chatPath = "/v1/chat/completions",
        modelsPath = "/v1/models",
        healthPath = "/health"
    );

    companion object {
        fun fromId(id: String?): ApiEndpointFormat =
            entries.firstOrNull { it.id == id } ?: LLAMA_CPP_NATIVE
    }
}

enum class EngineInstallOrigin {
    BUNDLED,
    MANAGED,
    SYSTEM,
    CUSTOM,
    MISSING
}

data class DetectedEngineInfo(
    val kind: DesktopEngineKind,
    val binaryPath: String?,
    val origin: EngineInstallOrigin
) {
    val isAvailable: Boolean get() = binaryPath != null
}

data class EndpointProbeResult(
    val ok: Boolean,
    val format: ApiEndpointFormat,
    val baseUrl: String,
    val models: List<String>,
    val message: String
)
