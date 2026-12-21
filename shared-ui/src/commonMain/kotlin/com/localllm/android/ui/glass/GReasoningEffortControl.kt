package com.localllm.android.ui.glass

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.localllm.android.model.ReasoningEffortTier
import com.localllm.shared.core.SharedI18n
import com.localllm.shared.core.SharedTextKey
import kotlin.math.roundToInt

/**
 * Four explicit reasoning tiers backed by a snap slider. The former 0..1 slider
 * had two stops in the low band and never made the selected tier obvious.
 */
@Composable
fun GReasoningEffortControl(
    effort: Float,
    onEffortChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val tier = ReasoningEffortTier.of(effort)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            GText(
                text = SharedI18n.get(SharedTextKey.REASONING_EFFORT_TITLE),
                style = GlassTheme.type.labelMedium,
                color = GlassTheme.colors.onSurface
            )
            GText(
                text = tier.localizedLabel(),
                style = GlassTheme.type.labelMedium,
                color = GlassTheme.colors.primary,
                fontWeight = FontWeight.SemiBold
            )
        }
        GSlider(
            value = tier.ordinal.toFloat(),
            onValueChange = { raw ->
                onEffortChange(ReasoningEffortTier.fromOrdinal(raw.roundToInt()).anchor)
            },
            valueRange = 0f..(ReasoningEffortTier.entries.lastIndex.toFloat()),
            steps = 2
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            ReasoningEffortTier.entries.forEach { option ->
                val selected = option == tier
                GText(
                    text = option.localizedLabel(),
                    modifier = Modifier.weight(1f),
                    style = GlassTheme.type.labelSmall,
                    color = if (selected) GlassTheme.colors.primary else GlassTheme.colors.onSurfaceVariant,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
            }
        }
        AnimatedContent(
            targetState = tier,
            transitionSpec = { fadeIn(tween(GlassMotion.FastMs)) togetherWith fadeOut(tween(GlassMotion.FastMs)) },
            label = "reasoningEffortDescription"
        ) { active ->
            GText(
                text = active.localizedDescription(),
                style = GlassTheme.type.labelSmall,
                color = GlassTheme.colors.onSurfaceVariant,
                maxLines = 2
            )
        }
    }
}
