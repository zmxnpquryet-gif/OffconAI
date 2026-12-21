package com.localllm.android.ui.glass

import androidx.compose.animation.core.InfiniteRepeatableSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.mttmcknn.seaglass.SeaGlassShape
import dev.mttmcknn.seaglass.seaGlass
import kotlin.math.roundToInt

/**
 * Glass toggle replacing M3 Switch (48dp touch target, switch semantics).
 *
 * A null [onCheckedChange] renders a non-interactive indicator: the row that owns the
 * switch stays the single toggleable node, so TalkBack never sees two overlapping
 * switches for one setting and a tap can never toggle twice.
 */
@Composable
fun GSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    activeColor: Color = GlassTheme.colors.primary,
    activeRole: SeaGlassRole = SeaGlassRole.Secondary
) {
    val colors = GlassTheme.colors
    if (LocalSeaGlassMode.current && onCheckedChange != null) {
        val interaction = remember { MutableInteractionSource() }
        val palette = if (checked) {
            seaGlassPalette(activeRole)
        } else {
            seaGlassPalette(SeaGlassRole.Neutral)
        }
        Box(
            modifier = modifier
                .size(width = 52.dp, height = 48.dp)
                .pressScale(interaction, pressedScale = 0.96f, enabled = enabled)
                .hoverable(interactionSource = interaction, enabled = enabled)
                .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                .toggleable(
                    value = checked,
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled,
                    role = Role.Switch,
                    onValueChange = onCheckedChange
                ),
            contentAlignment = Alignment.Center
        ) {
            val thumbOffset by animateFloatAsState(if (checked) 1f else 0f, label = "seaGlassSwitch")
            Box(
                modifier = Modifier
                    .size(width = 52.dp, height = 30.dp)
                    .seaGlass(
                        style = seaGlassStyle(SeaGlassPreset.Track),
                        palette = palette,
                        shape = SeaGlassShape.Capsule
                    )
                    .padding(3.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset(((52 - 6 - 24) * thumbOffset).dp.roundToPx(), 0) }
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.95f))
                )
            }
        }
        return
    }
    val thumbOffset by animateFloatAsState(
        targetValue = if (checked) 1f else 0f, label = "switch"
    )
    val onChange = onCheckedChange
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val trackColor by animateColorAsState(
        targetValue = when {
            checked && hovered -> activeColor.copy(alpha = 0.88f)
            checked -> activeColor
            colors.background.luminance() < 0.5f -> colors.surfaceVariant
            else -> colors.outline
        },
        animationSpec = tween(GlassMotion.StandardMs),
        label = "switchTrackColor"
    )
    val switchScale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = GlassMotion.PressSpring,
        label = "switchScale"
    )
    Box(
        modifier = modifier
            .size(width = 52.dp, height = 48.dp)
            .graphicsLayer {
                scaleX = switchScale
                scaleY = switchScale
            }
            .then(
                if (onChange != null) {
                    Modifier
                        .hoverable(interactionSource = interaction, enabled = enabled)
                        .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                        .toggleable(
                            value = checked,
                            interactionSource = interaction,
                            indication = null,
                            enabled = enabled,
                            role = Role.Switch,
                            onValueChange = onChange
                        )
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 52.dp, height = 30.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(trackColor)
                .padding(3.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(((52 - 6 - 24) * thumbOffset).dp.roundToPx(), 0) }
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.95f))
            )
        }
    }
}

/** Glass slider replacing M3 Slider (supports discrete [steps]). */
@Composable
fun GSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0
) {
    val colors = GlassTheme.colors
    GSliderBody(value, onValueChange, modifier, valueRange, steps, colors)
}

/** Selectable filter chip replacing M3 FilterChip (same call signature). */
@Composable
fun GFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    selectedRole: SeaGlassRole = SeaGlassRole.Secondary
) {
    val colors = GlassTheme.colors
    if (LocalSeaGlassMode.current) {
        val isDark = colors.background.luminance() < 0.5f
        val tone = when {
            selected -> seaGlassPalette(selectedRole)
            isDark -> glassPalette(colors.surfaceVariant, colors.onSurface)
            else -> seaGlassPalette(SeaGlassRole.Neutral)
        }
        val chipStyle = seaGlassStyle(if (selected) SeaGlassPreset.Chip else SeaGlassPreset.Subtle)
        val interaction = remember { MutableInteractionSource() }
        CompositionLocalProvider(LocalGContentColor provides tone.ink) {
            Row(
                modifier = modifier
                    .defaultMinSize(minHeight = 40.dp)
                    .pressScale(interaction, pressedScale = 0.96f)
                    .adaptiveGlassSurface(
                        cornerRadius = 20.dp,
                        fallbackBackground = colors.surfaceVariant,
                        seaGlassTone = tone,
                        seaGlassStyle = chipStyle,
                        shape = SeaGlassShape.Rounded
                    )
                    .hoverable(interactionSource = interaction)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(interactionSource = interaction, indication = null, onClick = onClick)
                    .padding(horizontal = if (leadingIcon != null) 8.dp else 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                content = {
                    leadingIcon?.let {
                        it()
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    label()
                }
            )
        }
        return
    }
    val isDark = colors.background.luminance() < 0.5f
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val chipBg by animateColorAsState(
        targetValue = when {
            selected -> colors.primary.copy(alpha = if (isDark) 0.26f else 0.12f)
            hovered -> colors.surfaceVariant.copy(alpha = 0.85f)
            else -> colors.surfaceVariant
        },
        animationSpec = tween(GlassMotion.StandardMs),
        label = "chipBackground"
    )
    val chipBorder by animateColorAsState(
        targetValue = when {
            selected -> colors.primary.copy(alpha = 0.45f)
            hovered -> colors.outline.copy(alpha = 0.65f)
            else -> Color.Transparent
        },
        animationSpec = tween(GlassMotion.StandardMs),
        label = "chipBorder"
    )
    CompositionLocalProvider(
        LocalGContentColor provides if (selected) colors.primary else colors.onSurfaceVariant
    ) {
        Row(
            modifier = modifier
                .defaultMinSize(minHeight = 40.dp)
                .pressScale(interaction, pressedScale = 0.96f)
                .clip(RoundedCornerShape(12.dp))
                .background(chipBg)
                .border(
                    width = 1.dp,
                    color = chipBorder,
                    shape = RoundedCornerShape(12.dp)
                )
                .hoverable(interactionSource = interaction)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(interactionSource = interaction, indication = null, onClick = onClick)
                .padding(horizontal = if (leadingIcon != null) 8.dp else 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            content = {
                leadingIcon?.let {
                    it()
                    Spacer(modifier = Modifier.width(4.dp))
                }
                label()
            }
        )
    }
}

/** Linear progress replacing M3 LinearProgressIndicator. Null = indeterminate. */
@Composable
fun GLinearProgress(
    progress: Float?,
    modifier: Modifier = Modifier,
    color: Color = GlassTheme.colors.primary,
    trackColor: Color = GlassTheme.colors.surfaceVariant,
    height: Dp = 4.dp
) {
    if (progress == null) {
        val t = rememberInfiniteTransition(label = "indeterminate")
        val slide by t.animateFloat(
            initialValue = -0.4f, targetValue = 1f,
            animationSpec = InfiniteRepeatableSpec(tween(1400, easing = LinearEasing), RepeatMode.Restart),
            label = "slide"
        )
        Canvas(modifier = modifier.fillMaxWidth().height(height)) {
            drawRoundRect(trackColor, cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2))
            val w = size.width * 0.4f
            val x = slide * size.width
            drawRoundRect(color, topLeft = androidx.compose.ui.geometry.Offset(x, 0f),
                size = androidx.compose.ui.geometry.Size(w, size.height),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2))
        }
    } else {
        val f by animateFloatAsState(
            targetValue = progress.coerceIn(0f, 1f),
            animationSpec = tween(GlassMotion.StandardMs),
            label = "determinateProgress"
        )
        Canvas(modifier = modifier.fillMaxWidth().height(height)) {
            drawRoundRect(trackColor, cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2))
            drawRoundRect(color, size = androidx.compose.ui.geometry.Size(size.width * f, size.height),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2))
        }
    }
}

/** Spinning arc replacing M3 CircularProgressIndicator. */
@Composable
fun GSpinner(
    modifier: Modifier = Modifier,
    color: Color = GlassTheme.colors.primary,
    strokeWidth: Dp = 3.dp
) {
    val t = rememberInfiniteTransition(label = "spin")
    val angle by t.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = InfiniteRepeatableSpec(tween(1100, easing = LinearEasing), RepeatMode.Restart),
        label = "angle"
    )
    Canvas(modifier = modifier.rotate(angle)) {
        drawArc(
            color = color, startAngle = 0f, sweepAngle = 270f, useCenter = false,
            style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)
        )
    }
}
