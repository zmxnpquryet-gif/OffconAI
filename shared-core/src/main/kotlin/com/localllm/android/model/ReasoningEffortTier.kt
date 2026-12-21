package com.localllm.android.model

import com.localllm.shared.core.SharedI18n
import com.localllm.shared.core.SharedTextKey

/**
 * Reasoning-effort tiers, shared by the composer pill and [GenerationSettings].
 *
 * [anchor] is the discrete value stored by selectors; [reasoningBudgetTokens] caps
 * the number of tokens spent inside a model's thinking channel after it opens.
 */
enum class ReasoningEffortTier(
    val labelKey: SharedTextKey,
    val descriptionKey: SharedTextKey,
    val anchor: Float,
    val reasoningBudgetTokens: Int,
    val apiValue: String
) {
    LOW(SharedTextKey.EFFORT_LOW, SharedTextKey.EFFORT_LOW_DESC, 0.2f, 0, "low"),
    MEDIUM(SharedTextKey.EFFORT_MEDIUM, SharedTextKey.EFFORT_MEDIUM_DESC, 0.5f, 512, "medium"),
    HIGH(SharedTextKey.EFFORT_HIGH, SharedTextKey.EFFORT_HIGH_DESC, 0.8f, 1536, "high"),
    MAX(SharedTextKey.EFFORT_MAX, SharedTextKey.EFFORT_MAX_DESC, 1.0f, 4096, "high");

    fun localizedLabel(): String = SharedI18n.get(labelKey)

    fun localizedDescription(): String = SharedI18n.get(descriptionKey)

    companion object {
        fun of(effort: Float): ReasoningEffortTier = when {
            effort <= 0.25f -> LOW
            effort <= 0.6f -> MEDIUM
            effort <= 0.85f -> HIGH
            else -> MAX
        }

        /** Discrete selector order, low to max. */
        val ordered: List<ReasoningEffortTier> get() = entries

        fun fromOrdinal(index: Int): ReasoningEffortTier =
            entries[index.coerceIn(0, entries.lastIndex)]
    }
}
