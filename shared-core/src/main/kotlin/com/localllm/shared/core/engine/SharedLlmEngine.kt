package com.localllm.shared.core.engine

import com.localllm.android.engine.GenerationChunk
import com.localllm.android.model.GenerationSettings
import com.localllm.android.model.LlmModel
import kotlinx.coroutines.flow.Flow

/**
 * Pure Kotlin inference engine contract shared across Desktop (`DesktopLlamaServerEngine`)
 * and the shared local Ollama/OpenAI API server (`SharedOllamaApiServer`).
 */
interface SharedLlmEngine {
    val activeModel: LlmModel?
    val isModelLoaded: Boolean

    suspend fun loadModel(model: LlmModel, settings: GenerationSettings): String
    suspend fun unloadModel()

    fun generateStream(
        messages: List<EngineChatMessage>,
        settings: GenerationSettings,
        imagePaths: List<String> = emptyList(),
        maxTokens: Int? = null
    ): Flow<GenerationChunk>

    fun stopGeneration()
}

data class EngineChatMessage(
    val role: String,
    val content: String
)
