package com.localllm.shared.ui.seaglass.material

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import kotlinx.coroutines.launch
import kotlin.math.max

/**
 * Pure commonMain pointer highlight indication replacing Material ripple.
 * Works together with [Modifier.seaGlass]'s Layer 5 Jelly Press deformation.
 */
data class SeaGlassIndication(
    val highlightColor: Color = Color.White,
    val hoverAlpha: Float = 0.09f,
    val pressAlpha: Float = 0.16f
) : IndicationNodeFactory {

    override fun create(interactionSource: InteractionSource): DelegatableNode =
        SeaGlassIndicationNode(interactionSource, highlightColor, hoverAlpha, pressAlpha)
}

private class SeaGlassIndicationNode(
    private val interactionSource: InteractionSource,
    private val highlightColor: Color,
    private val hoverAlpha: Float,
    private val pressAlpha: Float
) : Modifier.Node(), DrawModifierNode {

    private var isPressed = false
    private var isHovered = false
    private var pressPosition: Offset = Offset.Unspecified

    override fun onAttach() {
        coroutineScope.launch {
            var pressCount = 0
            var hoverCount = 0
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> {
                        pressCount++
                        pressPosition = interaction.pressPosition
                    }
                    is PressInteraction.Release, is PressInteraction.Cancel -> {
                        pressCount = (pressCount - 1).coerceAtLeast(0)
                    }
                    is HoverInteraction.Enter -> hoverCount++
                    is HoverInteraction.Exit -> hoverCount = (hoverCount - 1).coerceAtLeast(0)
                }
                isPressed = pressCount > 0
                isHovered = hoverCount > 0
                invalidateDraw()
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (isPressed) {
            val center = if (pressPosition != Offset.Unspecified) pressPosition else this.center
            val radius = max(size.width, size.height) * 0.72f
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        highlightColor.copy(alpha = pressAlpha),
                        highlightColor.copy(alpha = 0f)
                    ),
                    center = center,
                    radius = radius.coerceAtLeast(1f)
                )
            )
        } else if (isHovered) {
            drawRect(color = highlightColor.copy(alpha = hoverAlpha))
        }
    }
}
