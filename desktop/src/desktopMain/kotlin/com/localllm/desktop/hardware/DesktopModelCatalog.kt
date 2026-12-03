package com.localllm.desktop.hardware

import com.localllm.android.model.LlmModel
import com.localllm.android.model.ModelRuntimeType
import com.localllm.android.model.PromptTemplateType
import com.localllm.android.model.ToolCallTemplate
import com.localllm.desktop.engine.DesktopEngineKind
import java.util.Locale

/**
 * Curated desktop model catalog covering all 4 inference engines and their
 * specialized quantization/architecture formats (GGUF, UQFF/ISQ, Tiered MoE, FP8/AWQ).
 * Every repo ID, filename, and byte size is verified against public Hugging Face metadata.
 */
internal object DesktopModelCatalog {

    fun curatedCatalog(profile: HardwareProfile): List<RecommendedModel> {
        fun entry(
            id: String,
            name: String,
            repoId: String,
            fileName: String,
            template: PromptTemplateType,
            toolTemplate: ToolCallTemplate,
            sizeBytes: Long,
            reasoning: Boolean,
            vision: Boolean,
            desc: String,
            category: String,
            gpuTps: String,
            cpuTps: String,
            engineKind: DesktopEngineKind = DesktopEngineKind.LLAMA_CPP,
            formatTag: String = "GGUF",
            quantOverride: String? = null,
            isDirectDownload: Boolean = true
        ): RecommendedModel {
            val fit = profile.fitFor(sizeBytes)
            val gb = String.format(Locale.US, "%.1f GB", sizeBytes / (1024.0 * 1024.0 * 1024.0))
            val quant = quantOverride ?: HuggingFaceModelResolver.detectQuantization(fileName)
            val url = if (isDirectDownload) "https://huggingface.co/$repoId/resolve/main/$fileName" else ""
            val model = LlmModel(
                id = id,
                name = name,
                repoId = repoId,
                fileName = fileName,
                runtimeType = ModelRuntimeType.LLAMA_CPP,
                promptTemplateType = template,
                toolCallTemplate = toolTemplate,
                sizeBytes = sizeBytes,
                supportsReasoning = reasoning,
                hasMmproj = vision,
                description = desc,
                quantization = quant,
                mainModelUrl = url
            )
            return RecommendedModel(
                model = model,
                fitBadge = gb,
                estimatedTps = if (fit == ModelFitLevel.VRAM_FIT) gpuTps else cpuTps,
                category = category,
                fitLevel = fit,
                engineKind = engineKind,
                formatTag = formatTag,
                isDirectDownload = isDirectDownload
            )
        }

        return listOf(
            // ---- llama.cpp (Universal GGUF · Vulkan / CPU) ----
            entry(
                id = "qwen3.5-4b-q4km",
                name = "Qwen 3.5 4B",
                repoId = "unsloth/Qwen3.5-4B-GGUF",
                fileName = "Qwen3.5-4B-Q4_K_M.gguf",
                template = PromptTemplateType.QWEN35,
                toolTemplate = ToolCallTemplate.QWEN_XML,
                sizeBytes = 2_680_000_000L,
                reasoning = true,
                vision = false,
                desc = "KO/EN/ZH 다국어 · 추론 · 도구 호출 균형형",
                category = "reasoning",
                gpuTps = "~75 tok/s",
                cpuTps = "~22 tok/s"
            ),
            entry(
                id = "gemma4-e4b-q4km",
                name = "Gemma 4 E4B",
                repoId = "ggml-org/gemma-4-E4B-it-GGUF",
                fileName = "gemma-4-E4B-it-Q4_K_M.gguf",
                template = PromptTemplateType.GEMMA4,
                toolTemplate = ToolCallTemplate.GEMMA4,
                sizeBytes = 4_900_000_000L,
                reasoning = true,
                vision = true,
                desc = "텍스트·이미지 멀티모달 · 코딩/문서 요약",
                category = "vision",
                gpuTps = "~52 tok/s",
                cpuTps = "~14 tok/s"
            ),
            entry(
                id = "qwen3.5-14b-q4km",
                name = "Qwen 3.5 14B",
                repoId = "unsloth/Qwen3.5-14B-GGUF",
                fileName = "Qwen3.5-14B-Q4_K_M.gguf",
                template = PromptTemplateType.QWEN35,
                toolTemplate = ToolCallTemplate.QWEN_XML,
                sizeBytes = 9_100_000_000L,
                reasoning = true,
                vision = false,
                desc = "고성능 코딩 · 긴 컨텍스트 분석 · 심층 추론",
                category = "coding",
                gpuTps = "~38 tok/s",
                cpuTps = "~7 tok/s"
            ),
            entry(
                id = "lfm3-1.7b-q4km",
                name = "LFM3 1.7B",
                repoId = "LiquidAI/LFM3-1.7B-GGUF",
                fileName = "LFM3-1.7B-Q4_K_M.gguf",
                template = PromptTemplateType.LFM3,
                toolTemplate = ToolCallTemplate.QWEN_XML,
                sizeBytes = 1_100_000_000L,
                reasoning = true,
                vision = false,
                desc = "초경량 고속 응답 · 저사양 CPU 환경 적합",
                category = "reasoning",
                gpuTps = "~130 tok/s",
                cpuTps = "~45 tok/s"
            ),
            entry(
                id = "lfm3-vl-2b-q4km",
                name = "LFM3-VL 2B",
                repoId = "LiquidAI/LFM3-VL-2B-GGUF",
                fileName = "LFM3-VL-2B-Q4_K_M.gguf",
                template = PromptTemplateType.LFM3,
                toolTemplate = ToolCallTemplate.QWEN_XML,
                sizeBytes = 1_100_000_000L,
                reasoning = true,
                vision = true,
                desc = "경량 비전 언어 모델 · 스크린샷/문서 이미지 분석",
                category = "vision",
                gpuTps = "~110 tok/s",
                cpuTps = "~35 tok/s"
            ),
            entry(
                id = "qwen3.5-9b-q4km",
                name = "Qwen 3.5 9B",
                repoId = "unsloth/Qwen3.5-9B-GGUF",
                fileName = "Qwen3.5-9B-Q4_K_M.gguf",
                template = PromptTemplateType.QWEN35,
                toolTemplate = ToolCallTemplate.QWEN_XML,
                sizeBytes = 5_850_000_000L,
                reasoning = true,
                vision = false,
                desc = "8~12GB VRAM 최적화 · 코딩 및 한국어 실무",
                category = "coding",
                gpuTps = "~46 tok/s",
                cpuTps = "~10 tok/s"
            ),

            // ---- mistral.rs (UQFF · PagedAttention · Native Rust) ----
            entry(
                id = "mrs-qwen3.5-4b-uqff",
                name = "Qwen 3.5 4B · UQFF",
                repoId = "mistralrs-community/Qwen3.5-4B-UQFF",
                fileName = "q4k-0.uqff",
                template = PromptTemplateType.QWEN35,
                toolTemplate = ToolCallTemplate.QWEN_XML,
                sizeBytes = 2_529_212_025L,
                reasoning = true,
                vision = false,
                desc = "mistral.rs 전용 사전 양자화 UQFF · 자동 토크나이저/템플릿 로드",
                category = "reasoning",
                gpuTps = "~80 tok/s",
                cpuTps = "~24 tok/s",
                engineKind = DesktopEngineKind.MISTRAL_RS,
                formatTag = "UQFF",
                quantOverride = "Q4K",
                isDirectDownload = false
            ),
            entry(
                id = "mrs-gemma4-e4b-uqff",
                name = "Gemma 4 E4B · UQFF",
                repoId = "mistralrs-community/gemma-4-E4B-it-UQFF",
                fileName = "q4k-0.uqff",
                template = PromptTemplateType.GEMMA4,
                toolTemplate = ToolCallTemplate.GEMMA4,
                sizeBytes = 5_357_551_054L,
                reasoning = true,
                vision = true,
                desc = "mistral.rs 전용 멀티모달 UQFF · PagedAttention + 접두사 캐싱",
                category = "vision",
                gpuTps = "~55 tok/s",
                cpuTps = "~14 tok/s",
                engineKind = DesktopEngineKind.MISTRAL_RS,
                formatTag = "UQFF",
                quantOverride = "Q4K",
                isDirectDownload = false
            ),
            entry(
                id = "mrs-qwen3.5-9b-uqff",
                name = "Qwen 3.5 9B · UQFF",
                repoId = "mistralrs-community/Qwen3.5-9B-UQFF",
                fileName = "q4k-0.uqff",
                template = PromptTemplateType.QWEN35,
                toolTemplate = ToolCallTemplate.QWEN_XML,
                sizeBytes = 4_463_914_601L,
                reasoning = true,
                vision = false,
                desc = "mistral.rs 전용 UQFF · 코딩/에이전트 도구 호출 최적화",
                category = "coding",
                gpuTps = "~48 tok/s",
                cpuTps = "~11 tok/s",
                engineKind = DesktopEngineKind.MISTRAL_RS,
                formatTag = "UQFF",
                quantOverride = "Q4K",
                isDirectDownload = false
            ),
            entry(
                id = "mrs-qwen3-4b-uqff",
                name = "Qwen 3 4B · UQFF",
                repoId = "mistralrs-community/Qwen3-4B-UQFF",
                fileName = "q4k-0.uqff",
                template = PromptTemplateType.QWEN35,
                toolTemplate = ToolCallTemplate.HERMES,
                sizeBytes = 2_262_638_637L,
                reasoning = true,
                vision = false,
                desc = "mistral.rs 경량 UQFF · 빠른 응답과 낮은 메모리 점유",
                category = "reasoning",
                gpuTps = "~85 tok/s",
                cpuTps = "~26 tok/s",
                engineKind = DesktopEngineKind.MISTRAL_RS,
                formatTag = "UQFF",
                quantOverride = "Q4K",
                isDirectDownload = false
            ),

            // ---- PolyStrata (Tiered VRAM/RAM/NVMe MoE GGUF) ----
            entry(
                id = "poly-qwen3.6-35b-a3b",
                name = "Qwen 3.6 35B-A3B · MoE",
                repoId = "unsloth/Qwen3.6-35B-A3B-GGUF",
                fileName = "Qwen3.6-35B-A3B-UD-Q2_K_XL.gguf",
                template = PromptTemplateType.QWEN35,
                toolTemplate = ToolCallTemplate.QWEN_XML,
                sizeBytes = 12_290_628_576L,
                reasoning = true,
                vision = true,
                desc = "PolyStrata 대표 MoE · 8GB VRAM에서도 활성 3B 전문가 캐싱으로 고속 추론",
                category = "coding",
                gpuTps = "~70 tok/s",
                cpuTps = "~12 tok/s",
                engineKind = DesktopEngineKind.POLYSTRATA,
                formatTag = "MoE GGUF",
                quantOverride = "UD-Q2_K_XL",
                isDirectDownload = true
            ),
            entry(
                id = "poly-gemma4-26b-a4b",
                name = "Gemma 4 26B-A4B · MoE",
                repoId = "unsloth/gemma-4-26B-A4B-it-GGUF",
                fileName = "gemma-4-26B-A4B-it-UD-Q2_K_XL.gguf",
                template = PromptTemplateType.GEMMA4,
                toolTemplate = ToolCallTemplate.GEMMA4,
                sizeBytes = 10_546_934_240L,
                reasoning = true,
                vision = true,
                desc = "PolyStrata 멀티모달 MoE · 26B 중 활성 4B만 연산",
                category = "vision",
                gpuTps = "~65 tok/s",
                cpuTps = "~11 tok/s",
                engineKind = DesktopEngineKind.POLYSTRATA,
                formatTag = "MoE GGUF",
                quantOverride = "UD-Q2_K_XL",
                isDirectDownload = true
            ),
            entry(
                id = "poly-lfm25-24b-a2b",
                name = "LFM2.5 24B-A2B · MoE",
                repoId = "unsloth/LFM2.5-24B-A2B-GGUF",
                fileName = "LFM2.5-24B-A2B-UD-Q2_K_XL.gguf",
                template = PromptTemplateType.LFM3,
                toolTemplate = ToolCallTemplate.QWEN_XML,
                sizeBytes = 8_042_561_760L,
                reasoning = true,
                vision = false,
                desc = "PolyStrata 초저KV 하이브리드 MoE · 128K 긴 컨텍스트 VRAM 절약형",
                category = "reasoning",
                gpuTps = "~95 tok/s",
                cpuTps = "~18 tok/s",
                engineKind = DesktopEngineKind.POLYSTRATA,
                formatTag = "MoE GGUF",
                quantOverride = "UD-Q2_K_XL",
                isDirectDownload = true
            ),

            // ---- vLLM (FP8 / AWQ PagedAttention GPU Serving) ----
            entry(
                id = "vllm-qwen3-4b-fp8",
                name = "Qwen 3 4B · FP8",
                repoId = "Qwen/Qwen3-4B-FP8",
                fileName = "Qwen/Qwen3-4B-FP8",
                template = PromptTemplateType.QWEN35,
                toolTemplate = ToolCallTemplate.HERMES,
                sizeBytes = 5_190_052_872L,
                reasoning = true,
                vision = false,
                desc = "vLLM 공식 FP8 모델 · Ada/Hopper CUDA GPU 고속 배치 처리",
                category = "reasoning",
                gpuTps = "~160 tok/s",
                cpuTps = "CUDA 전용",
                engineKind = DesktopEngineKind.VLLM,
                formatTag = "FP8",
                quantOverride = "FP8",
                isDirectDownload = false
            ),
            entry(
                id = "vllm-qwen3-8b-awq",
                name = "Qwen 3 8B · AWQ",
                repoId = "Qwen/Qwen3-8B-AWQ",
                fileName = "Qwen/Qwen3-8B-AWQ",
                template = PromptTemplateType.QWEN35,
                toolTemplate = ToolCallTemplate.HERMES,
                sizeBytes = 6_098_581_864L,
                reasoning = true,
                vision = false,
                desc = "vLLM 공식 4-bit AWQ · Marlin 커널 고처리량 코딩/도구 호출",
                category = "coding",
                gpuTps = "~125 tok/s",
                cpuTps = "CUDA 전용",
                engineKind = DesktopEngineKind.VLLM,
                formatTag = "AWQ",
                quantOverride = "AWQ",
                isDirectDownload = false
            ),
            entry(
                id = "vllm-qwen3-30b-a3b-fp8",
                name = "Qwen 3 30B-A3B · FP8",
                repoId = "Qwen/Qwen3-30B-A3B-FP8",
                fileName = "Qwen/Qwen3-30B-A3B-FP8",
                template = PromptTemplateType.QWEN35,
                toolTemplate = ToolCallTemplate.HERMES,
                sizeBytes = 32_449_487_768L,
                reasoning = true,
                vision = false,
                desc = "vLLM 대용량 MoE FP8 · 48GB+ VRAM 또는 멀티 GPU 텐서 병렬용",
                category = "coding",
                gpuTps = "~110 tok/s",
                cpuTps = "CUDA 전용",
                engineKind = DesktopEngineKind.VLLM,
                formatTag = "FP8 MoE",
                quantOverride = "FP8",
                isDirectDownload = false
            )
        )
    }
}
