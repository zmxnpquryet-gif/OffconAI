package com.localllm.android.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localllm.android.ui.glass.GIcon
import com.localllm.android.ui.glass.GIcons
import com.localllm.android.ui.glass.GSpinner
import com.localllm.android.ui.glass.GText
import com.localllm.android.ui.glass.GlassTheme
import com.localllm.shared.core.SharedI18n
import com.localllm.shared.core.SharedTextKey

@Composable
fun ReasoningCard(
    reasoningText: String,
    isStreaming: Boolean,
    reasoningEffortLabel: String,
    modifier: Modifier = Modifier,
    initialExpanded: Boolean = isStreaming
) {
    var isExpanded by remember { mutableStateOf(initialExpanded) }
    val headerInteraction = remember { MutableInteractionSource() }
    val hovered by headerInteraction.collectIsHoveredAsState()

    LaunchedEffect(isStreaming) {
        if (!isStreaming) {
            isExpanded = false
        }
    }

    val containerColor = if (hovered) {
        GlassTheme.colors.surfaceVariant.copy(alpha = 0.65f)
    } else {
        GlassTheme.colors.surface
    }
    val accentColor = GlassTheme.colors.onSurfaceVariant
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(containerColor)
            .border(1.dp, GlassTheme.colors.outline, RoundedCornerShape(10.dp))
            .padding(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .hoverable(headerInteraction)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(interactionSource = headerInteraction, indication = null) { isExpanded = !isExpanded },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isStreaming) {
                    GSpinner(
                        modifier = Modifier.size(16.dp),
                        color = accentColor
                    )
                } else {
                    GIcon(
                        imageVector = GIcons.Psychology,
                        contentDescription = SharedI18n.get(SharedTextKey.REASONING_DESC),
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                GText(
                    text = SharedI18n.get(
                        if (isStreaming) SharedTextKey.REASONING_PROCESSING else SharedTextKey.REASONING_COMPLETE
                    ),
                    style = GlassTheme.type.labelLarge,
                    color = GlassTheme.colors.onSurface
                )
                Spacer(modifier = Modifier.width(6.dp))
                GText(
                    text = reasoningEffortLabel,
                    fontSize = 11.sp,
                    color = GlassTheme.colors.onSurfaceVariant,
                    style = GlassTheme.type.labelSmall
                )
            }

            GIcon(
                imageVector = if (isExpanded) GIcons.ArrowUp else GIcons.ArrowDown,
                contentDescription = SharedI18n.get(
                    if (isExpanded) SharedTextKey.REASONING_COLLAPSE else SharedTextKey.REASONING_EXPAND
                ),
                tint = GlassTheme.colors.onSurfaceVariant
            )
        }

        AnimatedVisibility(visible = isExpanded) {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                GText(
                    text = reasoningText,
                    style = GlassTheme.type.bodySmall.copy(
                        lineHeight = 18.sp,
                        color = GlassTheme.colors.onSurfaceVariant
                    )
                )
            }
        }
    }
}
