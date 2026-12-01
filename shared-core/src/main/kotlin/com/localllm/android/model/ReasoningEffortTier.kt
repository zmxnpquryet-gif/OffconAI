package com.localllm.android.model

import com.localllm.shared.core.SharedI18n
import com.localllm.shared.core.SharedTextKey

/**
 * Reasoning-effort tiers, shared by the composer pill and [GenerationSettings].
 */
enum class ReasoningEffortTier(val labelKey: SharedTextKey) {
    LOW(SharedTextKey.EFFORT_LOW),
    MEDIUM(SharedTextKey.EFFORT_MEDIUM),
    HIGH(SharedTextKey.EFFORT_HIGH),
    MAX(SharedTextKey.EFFORT_MAX);

    fun localizedLabel(): String = SharedI18n.get(labelKey)

    companion object {
        fun of(effort: Float): ReasoningEffortTier = when {
            effort <= 0.25f -> LOW
            effort <= 0.6f -> MEDIUM
            effort <= 0.85f -> HIGH
            else -> MAX
        }
    }
}
