package com.localllm.shared.ui.seaglass.material

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.localllm.shared.ui.seaglass.theme.LocalSeaGlassColors
import com.localllm.shared.ui.seaglass.theme.LocalSeaGlassGrainOpacity
import com.localllm.shared.ui.seaglass.theme.LocalSeaGlassMotionScale
import com.localllm.shared.ui.seaglass.theme.SeaGlassMotion
import com.localllm.shared.ui.seaglass.theme.SeaGlassTone
import kotlin.math.max
import kotlin.math.min

/**
 * 5-Layer Optical Sea Glass Renderer (pure commonMain, zero Material dependencies):
 * 1. Downward Transmitted Light (`castTint`) & Soft Drop Shadow outside the clip
 * 2. Base Body & Middle Density Band (top ink edge, upper diffused light, dense 48% band, lower glow)
 * 3. Inner Curved Edge Rim (concentrated on bottom 1/3 & curved side shoulders, never a flat 1dp border)
 * 4. Microscopic Frosted Grain (cached 200x200 Mulberry32 ImageBitmap repeated via ShaderBrush)
 * 5. Jelly Press Deformation (elastic squash & sink with reduced shadow offset)
 */
fun Modifier.seaGlass(
    palette: SeaGlassTone,
    shape: Shape = RoundedCornerShape(999.dp),
    style: SeaGlassStyle = SeaGlassStyles.Pill,
    interactionSource: InteractionSource? = null,
    hoveredOverride: Boolean? = null,
    pressedOverride: Boolean? = null,
    grainSeed: Int = 1337
): Modifier = composed {
    val scheme = LocalSeaGlassColors.current
    val motionScale = LocalSeaGlassMotionScale.current
    val globalGrain = LocalSeaGlassGrainOpacity.current

    val collectedPressed = interactionSource?.collectIsPressedAsState()?.value ?: false
    val collectedHovered = interactionSource?.collectIsHoveredAsState()?.value ?: false
    val isPressed = pressedOverride ?: collectedPressed
    val isHovered = hoveredOverride ?: collectedHovered

    val pressProgress by animateFloatAsState(
        targetValue = if (isPressed && style.enablePressDeform) 1f else 0f,
        animationSpec = SeaGlassMotion.fastSpatial(motionScale),
        label = "seaGlassPress"
    )
    val hoverProgress by animateFloatAsState(
        targetValue = if (isHovered) 1f else 0f,
        animationSpec = SeaGlassMotion.effects(motionScale),
        label = "seaGlassHover"
    )

    val effectiveGrain = (style.grainOpacity ?: globalGrain).coerceIn(0f, 0.45f)
    val grainTile = SeaGlassGrainCache.tile(isDark = scheme.isDark, seed = grainSeed)

    this
        // Layer 5: Jelly Press Deformation (squash & sink on press, lift slightly on hover)
        .graphicsLayer {
            clip = false
            if (style.enablePressDeform) {
                scaleX = 1f - 0.03f * pressProgress + 0.008f * hoverProgress
                scaleY = 1f - 0.06f * pressProgress + 0.008f * hoverProgress
                translationY = (2.dp.toPx() * pressProgress) - (0.8.dp.toPx() * hoverProgress)
            }
        }
        .drawWithCache {
            val outlinePath = shape.toCachedPath(size, layoutDirection, this)
            val grainBrush = ShaderBrush(
                ImageShader(grainTile, TileMode.Repeated, TileMode.Repeated)
            )
            val w = size.width.coerceAtLeast(1f)
            val h = size.height.coerceAtLeast(1f)
            val minDim = min(w, h)

            val baseFill = if (style.emphasizedFill) {
                lerp(palette.fill, palette.hi, 0.24f)
            } else {
                palette.fill
            }

            val bandScale = style.densityBandStrength.coerceIn(0f, 1.2f)
            val topInkMix = (if (scheme.isDark) 0.12f else 0.06f) * bandScale
            val midInkMix = (if (scheme.isDark) 0.09f else 0.12f) * bandScale

            // Layer 2 stops: 0~6% top edge, 10~28% upper diffuse, 48% middle band, 62~100% lower glow
            val bodyBrush = Brush.verticalGradient(
                0.00f to lerp(baseFill, palette.ink, topInkMix),
                0.06f to lerp(baseFill, palette.hi, 0.28f),
                0.22f to lerp(baseFill, palette.hi, 0.50f),
                0.48f to lerp(baseFill, palette.ink, midInkMix),
                0.66f to lerp(baseFill, palette.glow, 0.48f),
                1.00f to lerp(baseFill, palette.glow, 0.84f),
                startY = 0f,
                endY = h
            )

            // Subtle asymmetric internal thickness spot
            val densitySpotBrush = Brush.radialGradient(
                colors = listOf(
                    palette.ink.copy(alpha = (if (scheme.isDark) 0.10f else 0.06f) * bandScale),
                    Color.Transparent
                ),
                center = Offset(w * 0.36f, h * 0.47f),
                radius = max(w, h) * 0.56f
            )

            // Layer 3: Inner curved specular rim concentrating at bottom 1/3 & side curves
            val rimBroadBrush = Brush.verticalGradient(
                0.00f to palette.glow.copy(alpha = 0.14f * style.rimStrength),
                0.35f to palette.glow.copy(alpha = 0.28f * style.rimStrength),
                0.68f to palette.hi.copy(alpha = 0.62f * style.rimStrength),
                1.00f to palette.hi.copy(alpha = 0.90f * style.rimStrength),
                startY = 0f,
                endY = h
            )
            val rimCrispBrush = Brush.verticalGradient(
                0.00f to Color.White.copy(alpha = (if (scheme.isDark) 0.14f else 0.28f) * style.rimStrength),
                0.45f to palette.hi.copy(alpha = 0.45f * style.rimStrength),
                0.76f to Color.White.copy(alpha = (if (scheme.isDark) 0.42f else 0.82f) * style.rimStrength),
                1.00f to palette.glow.copy(alpha = 0.92f * style.rimStrength),
                startY = 0f,
                endY = h
            )

            val elevBasePx = style.elevation.toPx()
            val broadRimWidth = min(5.5.dp.toPx(), minDim * 0.18f) * style.rimStrength
            val crispRimWidth = min(2.0.dp.toPx(), minDim * 0.08f) * style.rimStrength

            onDrawBehind {
                val pressAtten = 1f - 0.48f * pressProgress
                val elevPx = elevBasePx * pressAtten
                val castOffsetY = elevPx * 0.65f

                // LAYER 1: Downward Transmitted Light Pool & Drop Shadow (unclipped)
                if (elevPx > 0.5f) {
                    val outerShadowAlpha = scheme.dropShadow.alpha * (0.28f + 0.06f * hoverProgress)
                    translate(top = elevPx * 0.95f) {
                        drawPath(
                            path = outlinePath,
                            color = scheme.dropShadow.copy(alpha = outerShadowAlpha)
                        )
                        drawPath(
                            path = outlinePath,
                            color = scheme.dropShadow.copy(alpha = outerShadowAlpha * 0.52f),
                            style = Stroke(width = elevPx * 1.10f, join = StrokeJoin.Round, cap = StrokeCap.Round)
                        )
                    }
                    translate(top = elevPx * 0.72f) {
                        drawPath(
                            path = outlinePath,
                            color = scheme.dropShadow.copy(alpha = scheme.dropShadow.alpha * 0.52f),
                            style = Stroke(width = elevPx * 0.46f, join = StrokeJoin.Round, cap = StrokeCap.Round)
                        )
                    }
                    val castAlpha = (if (scheme.isDark) 0.22f else 0.34f) * style.castScale
                    translate(top = castOffsetY) {
                        drawPath(
                            path = outlinePath,
                            color = palette.castTint.copy(alpha = castAlpha * 0.58f),
                            style = Stroke(width = elevPx * 0.92f * style.castScale, join = StrokeJoin.Round)
                        )
                        drawPath(
                            path = outlinePath,
                            color = palette.castTint.copy(alpha = castAlpha)
                        )
                    }
                }

                // LAYERS 2, 3, 4: Clipped strictly inside the organic/rounded glass body
                clipPath(outlinePath) {
                    // LAYER 2: Base body + middle density band + asymmetric radial density
                    drawPath(path = outlinePath, brush = bodyBrush)
                    drawPath(path = outlinePath, brush = densitySpotBrush)

                    if (hoverProgress > 0.01f || pressProgress > 0.01f) {
                        drawPath(
                            path = outlinePath,
                            color = palette.hi.copy(alpha = 0.14f * hoverProgress + 0.10f * pressProgress)
                        )
                    }

                    // LAYER 3: Inner curved edge rim (thick lower 1/3 glow + side curve speculars)
                    if (broadRimWidth > 0.5f) {
                        drawPath(
                            path = outlinePath,
                            brush = rimBroadBrush,
                            style = Stroke(width = broadRimWidth, join = StrokeJoin.Round)
                        )
                    }
                    if (crispRimWidth > 0.3f) {
                        drawPath(
                            path = outlinePath,
                            brush = rimCrispBrush,
                            style = Stroke(width = crispRimWidth, join = StrokeJoin.Round)
                        )
                    }

                    // LAYER 4: Cached 200x200 microscopic frosted mineral grain
                    if (effectiveGrain > 0.005f) {
                        drawPath(
                            path = outlinePath,
                            brush = grainBrush,
                            alpha = effectiveGrain
                        )
                    }
                }
            }
        }
}

private fun Shape.toCachedPath(
    size: androidx.compose.ui.geometry.Size,
    layoutDirection: androidx.compose.ui.unit.LayoutDirection,
    density: androidx.compose.ui.unit.Density
): Path = when (val outline = createOutline(size, layoutDirection, density)) {
    is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
    is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
    is Outline.Generic -> outline.path
}
