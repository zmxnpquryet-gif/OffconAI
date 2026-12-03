package com.localllm.android.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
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
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun ReasoningCard(
    reasoningText: String,
    isStreaming: Boolean,
    reasoningEffortLabel: String,
    modifier: Modifier = Modifier,
    initialExpanded: Boolean = isStreaming
) {
    var isExpanded by remember { mutableStateOf(initialExpanded) }
    var wasStreaming by remember { mutableStateOf(isStreaming) }
    var followBottom by remember { mutableStateOf(true) }
    val scrollState = rememberScrollState()
    val headerInteraction = remember { MutableInteractionSource() }
    val hovered by headerInteraction.collectIsHoveredAsState()

    // Collapse smoothly once when thinking finishes, reopen only if thinking resumes.
    LaunchedEffect(isStreaming) {
        if (wasStreaming && !isStreaming) {
            isExpanded = false
        } else if (!wasStreaming && isStreaming) {
            isExpanded = true
            followBottom = true
        }
        wasStreaming = isStreaming
    }

    // Track whether the user manually scrolled up to read earlier thoughts.
    LaunchedEffect(scrollState.value, scrollState.maxValue, isStreaming) {
        if (isStreaming) {
            followBottom = (scrollState.maxValue - scrollState.value) <= 64
        }
    }

    // Smoothly track layout height changes after layout settles — never per-token jump/reset.
    LaunchedEffect(scrollState, isStreaming, isExpanded) {
        if (!isStreaming || !isExpanded) return@LaunchedEffect
        snapshotFlow { scrollState.maxValue }
            .distinctUntilChanged()
            .collect { target ->
                if (followBottom && target > 0) {
                    scrollState.scrollTo(target)
                }
            }
    }

    val containerColor by animateColorAsState(
        targetValue = if (hovered) GlassTheme.colors.surfaceVariant.copy(alpha = 0.65f) else GlassTheme.colors.surface,
        animationSpec = tween(140)
    )
    val chevronAngle by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = tween(180, easing = FastOutSlowInEasing)
    )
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
                    GSpinner(modifier = Modifier.size(16.dp), color = accentColor)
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
                imageVector = GIcons.ArrowDown,
                contentDescription = SharedI18n.get(
                    if (isExpanded) SharedTextKey.REASONING_COLLAPSE else SharedTextKey.REASONING_EXPAND
                ),
                tint = GlassTheme.colors.onSurfaceVariant,
                modifier = Modifier.rotate(chevronAngle)
            )
        }

        AnimatedVisibility(
            visible = isExpanded,
            enter = fadeIn(tween(160)) + expandVertically(tween(180, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(160, easing = FastOutSlowInEasing))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .heightIn(max = 200.dp)
                    .verticalScroll(scrollState)
            ) {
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
