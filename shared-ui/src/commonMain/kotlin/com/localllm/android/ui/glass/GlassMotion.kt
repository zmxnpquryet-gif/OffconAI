package com.localllm.android.ui.glass

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/**
 * Shared Sea Glass motion vocabulary. Keeping durations in one place makes every
 * press, reveal and screen transition feel like the same physical material.
 */
object GlassMotion {
    const val FastMs = 120
    const val StandardMs = 220
    const val SlowMs = 340

    val PressSpring = spring<Float>(dampingRatio = 0.70f, stiffness = 650f)
}

/** Gentle press scale shared by buttons, chips and icon actions. */
@Composable
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.96f,
    enabled: Boolean = true
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) pressedScale else 1f,
        animationSpec = GlassMotion.PressSpring,
        label = "pressScale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
