package com.localllm.shared.ui.seaglass.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.localllm.shared.ui.seaglass.material.SeaGlassIcon
import com.localllm.shared.ui.seaglass.material.SeaGlassIconKind
import com.localllm.shared.ui.seaglass.material.SeaGlassIndication
import com.localllm.shared.ui.seaglass.material.SeaGlassStyles
import com.localllm.shared.ui.seaglass.material.SeaGlassSurface
import com.localllm.shared.ui.seaglass.material.SeaGlassText
import com.localllm.shared.ui.seaglass.material.seaGlass
import com.localllm.shared.ui.seaglass.shapes.MorphingRoundedCornerShape
import com.localllm.shared.ui.seaglass.shapes.SeaGlassCornerScale
import com.localllm.shared.ui.seaglass.theme.LocalSeaGlassMotionScale
import com.localllm.shared.ui.seaglass.theme.LocalSeaGlassTumble
import com.localllm.shared.ui.seaglass.theme.SeaGlassMotion
import com.localllm.shared.ui.seaglass.theme.SeaGlassPaletteKey
import com.localllm.shared.ui.seaglass.theme.SeaGlassTheme
import com.localllm.shared.ui.seaglass.theme.SeaGlassTone

/**
 * Sea Glass telemetry card (`Live` pill + Emphasized `94%` metric + smooth Bezier sparkline).
 */
@Composable
fun SeaGlassMetricCard(
    badgeText: String,
    metricValue: String,
    sparklinePoints: List<Float>,
    modifier: Modifier = Modifier,
    palette: SeaGlassTone = SeaGlassTheme.colors.aqua,
    badgePalette: SeaGlassTone = SeaGlassTheme.colors.coral
) {
    val tumble = LocalSeaGlassTumble.current
    val shape = remember(tumble) { MorphingRoundedCornerShape(SeaGlassCornerScale.xxl28, tumble = tumble * 0.6f) }

    SeaGlassSurface(
        palette = palette,
        shape = shape,
        style = SeaGlassStyles.Card,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SeaGlassText(
                    text = metricValue,
                    style = SeaGlassTheme.typography.displayEmphasized,
                    color = palette.ink
                )
                SeaGlassStatusPill(text = badgeText, palette = badgePalette)
            }

            Box(
                modifier = Modifier
                    .width(92.dp)
                    .height(6.dp)
                    .seaGlass(
                        palette = palette,
                        shape = MorphingRoundedCornerShape(999.dp),
                        style = SeaGlassStyles.Subtle
                    )
            )

            Spacer(Modifier.height(2.dp))

            Canvas(modifier = Modifier.fillMaxWidth().height(72.dp)) {
                if (sparklinePoints.size >= 2) {
                    val minVal = sparklinePoints.minOrNull() ?: 0f
                    val maxVal = (sparklinePoints.maxOrNull() ?: 1f).coerceAtLeast(minVal + 0.01f)
                    val coords = sparklinePoints.mapIndexed { idx, v ->
                        val x = (idx.toFloat() / (sparklinePoints.size - 1)) * size.width
                        val norm = (v - minVal) / (maxVal - minVal)
                        val y = size.height * (0.86f - norm * 0.72f)
                        x to y
                    }
                    val strokePath = Path().apply {
                        moveTo(coords[0].first, coords[0].second)
                        for (i in 0 until coords.lastIndex) {
                            val (x0, y0) = coords[i]
                            val (x1, y1) = coords[i + 1]
                            val midX = (x0 + x1) * 0.5f
                            cubicTo(midX, y0, midX, y1, x1, y1)
                        }
                    }
                    val fillPath = Path().apply {
                        addPath(strokePath)
                        lineTo(coords.last().first, size.height)
                        lineTo(coords.first().first, size.height)
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                palette.ink.copy(alpha = 0.24f),
                                Color.Transparent
                            )
                        )
                    )
                    drawPath(
                        path = strokePath,
                        color = palette.ink.copy(alpha = 0.75f),
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
        }
    }
}

/**
 * `32.dp` rounded Sea Glass dialog card (`Apply theme`, `Cancel` / `Apply`).
 */
@Composable
fun SeaGlassDialogCard(
    title: String,
    subtitle: String? = null,
    confirmText: String,
    cancelText: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    cardPalette: SeaGlassTone = SeaGlassTheme.colors.frost,
    accentPalette: SeaGlassTone = SeaGlassTheme.seedTone
) {
    val tumble = LocalSeaGlassTumble.current
    val shape = remember(tumble) { MorphingRoundedCornerShape(SeaGlassCornerScale.xxxl32, tumble = tumble * 0.5f) }

    SeaGlassSurface(
        palette = cardPalette,
        shape = shape,
        style = SeaGlassStyles.Card,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SeaGlassText(
                text = title,
                style = SeaGlassTheme.typography.titleEmphasized,
                color = cardPalette.ink
            )
            if (!subtitle.isNullOrBlank()) {
                SeaGlassText(
                    text = subtitle,
                    style = SeaGlassTheme.typography.caption,
                    color = SeaGlassTheme.colors.inkMuted
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .height(6.dp)
                        .seaGlass(cardPalette, MorphingRoundedCornerShape(999.dp), SeaGlassStyles.Subtle)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.52f)
                        .height(6.dp)
                        .seaGlass(cardPalette, MorphingRoundedCornerShape(999.dp), SeaGlassStyles.Subtle)
                )
            }
            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SeaGlassButton(
                    onClick = onCancel,
                    size = SeaGlassButtonSize.Sm,
                    palette = cardPalette,
                    style = SeaGlassStyles.Subtle,
                    modifier = Modifier.weight(1f)
                ) {
                    SeaGlassText(cancelText)
                }
                SeaGlassButton(
                    onClick = onConfirm,
                    size = SeaGlassButtonSize.Sm,
                    palette = accentPalette,
                    style = SeaGlassStyles.Hero,
                    modifier = Modifier.weight(1f)
                ) {
                    SeaGlassText(confirmText)
                }
            }
        }
    }
}

/**
 * Tactile circular Sea Glass pebble swatch picker switching the live seed palette.
 */
@Composable
fun SeaGlassSwatchPicker(
    selected: SeaGlassPaletteKey,
    onSelect: (SeaGlassPaletteKey) -> Unit,
    modifier: Modifier = Modifier,
    includeFrost: Boolean = false,
    swatchSize: Dp = 32.dp
) {
    val motionScale = LocalSeaGlassMotionScale.current
    val tumble = LocalSeaGlassTumble.current
    val scheme = SeaGlassTheme.colors
    val swatches = if (includeFrost) scheme.allSwatches else scheme.chromaticSwatches
    val circleShape = remember(tumble) { MorphingRoundedCornerShape(SeaGlassCornerScale.pill, tumble = tumble * 0.5f) }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        swatches.forEach { (key, tone) ->
            val isSelected = key == selected
            val interaction = remember { MutableInteractionSource() }
            val scale by animateFloatAsState(
                targetValue = if (isSelected) 1.16f else 1f,
                animationSpec = SeaGlassMotion.fastSpatial(motionScale),
                label = "swatchScale_$key"
            )

            Box(
                modifier = Modifier
                    .size(swatchSize)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .seaGlass(
                        palette = tone,
                        shape = circleShape,
                        style = if (isSelected) SeaGlassStyles.Hero else SeaGlassStyles.Pebble,
                        interactionSource = interaction
                    )
                    .hoverable(interaction)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(
                        interactionSource = interaction,
                        indication = SeaGlassIndication(tone.hi),
                        role = Role.RadioButton,
                        onClick = { onSelect(key) }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    SeaGlassIcon(
                        icon = SeaGlassIconKind.Check,
                        contentDescription = key.name,
                        modifier = Modifier.size(swatchSize * 0.48f),
                        tint = tone.ink
                    )
                }
            }
        }
    }
}
