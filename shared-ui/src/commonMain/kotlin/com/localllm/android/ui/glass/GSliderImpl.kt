package com.localllm.android.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
internal fun GSliderBody(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    colors: GlassColors
) {
    var dragging by remember { mutableStateOf(false) }
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = value,
                    range = valueRange,
                    steps = steps.coerceAtLeast(0)
                )
                setProgress { target ->
                    currentOnValueChange(
                        snap(target.coerceIn(valueRange.start, valueRange.endInclusive), valueRange, steps)
                    )
                    true
                }
            }
            .pointerInput(valueRange, steps) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    dragging = true
                    fun update(x: Float) {
                        val fraction = (x / size.width).coerceIn(0f, 1f)
                        currentOnValueChange(snap(fraction, valueRange, steps))
                    }
                    update(down.position.x)
                    try {
                        drag(down.id) { change ->
                            change.consume()
                            update(change.position.x)
                        }
                    } finally {
                        dragging = false
                    }
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val fraction = ((value - valueRange.start) / (valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f)
        val displayedFraction by animateFloatAsState(
            targetValue = fraction,
            animationSpec = if (dragging) tween(0) else spring(dampingRatio = 0.82f, stiffness = 420f),
            label = "sliderFraction"
        )
        val thumbScale by animateFloatAsState(
            targetValue = if (dragging) 1.18f else 1f,
            animationSpec = spring(dampingRatio = 0.70f, stiffness = 650f),
            label = "sliderThumbScale"
        )
        val width = maxWidth
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(colors.surfaceVariant.copy(alpha = 0.8f))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(displayedFraction.coerceAtLeast(0.001f))
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(colors.primary)
        )
        if (steps > 0) {
            for (i in 0..steps + 1) {
                val fx = i.toFloat() / (steps + 1)
                Box(
                    modifier = Modifier
                        .offset { IntOffset((width.toPx() * fx).roundToInt() - 2.dp.roundToPx(), 0) }
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(colors.onSurface.copy(alpha = 0.35f)),
                )
            }
        }
        Box(
            modifier = Modifier
                .offset {
                    val px = (width.toPx() * displayedFraction).roundToInt()
                    IntOffset(px - 11.dp.roundToPx(), 0)
                }
                .graphicsLayer {
                    scaleX = thumbScale
                    scaleY = thumbScale
                }
                .size(22.dp)
                .clip(CircleShape)
                .background(colors.primary)
                .border(2.dp, glassHighlight(0.7f), CircleShape)
        )
    }
}

private fun snap(fraction: Float, range: ClosedFloatingPointRange<Float>, steps: Int): Float {
    if (steps <= 0) return range.start + fraction * (range.endInclusive - range.start)
    val discrete = (fraction * (steps + 1)).roundToInt().coerceIn(0, steps + 1).toFloat() / (steps + 1)
    return range.start + discrete * (range.endInclusive - range.start)
}
