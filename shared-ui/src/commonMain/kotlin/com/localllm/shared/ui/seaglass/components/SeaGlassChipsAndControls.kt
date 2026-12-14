package com.localllm.shared.ui.seaglass.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.IntOffset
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
import com.localllm.shared.ui.seaglass.theme.SeaGlassTheme
import com.localllm.shared.ui.seaglass.theme.SeaGlassTone
import kotlin.math.roundToInt

/** Selectable Sea Glass filter chip with Pill <-> 12.dp corner morphing and animated Check icon. */
@Composable
fun SeaGlassFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String? = null,
    modifier: Modifier = Modifier,
    palette: SeaGlassTone = SeaGlassTheme.colors.seafoam,
    unselectedPalette: SeaGlassTone = SeaGlassTheme.colors.frost
) {
    val motionScale = LocalSeaGlassMotionScale.current
    val tumble = LocalSeaGlassTumble.current
    val interaction = remember { MutableInteractionSource() }
    val corner by animateDpAsState(
        targetValue = if (selected) SeaGlassCornerScale.md12 else SeaGlassCornerScale.pill,
        animationSpec = SeaGlassMotion.fastSpatial(motionScale),
        label = "chipCorner"
    )
    val shape = remember(corner, tumble) { MorphingRoundedCornerShape(corner, tumble = tumble * 0.6f) }
    val tone = if (selected) palette else unselectedPalette

    Row(
        modifier = modifier
            .defaultMinSize(minWidth = 40.dp, minHeight = 36.dp)
            .seaGlass(
                palette = tone,
                shape = shape,
                style = SeaGlassStyles.Chip,
                interactionSource = interaction
            )
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(
                interactionSource = interaction,
                indication = SeaGlassIndication(tone.hi),
                role = Role.Checkbox,
                onClick = onClick
            )
            .padding(horizontal = if (label.isNullOrEmpty()) 10.dp else 13.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        AnimatedVisibility(
            visible = selected,
            enter = fadeIn(SeaGlassMotion.effects(motionScale)) + scaleIn(
                initialScale = 0.5f,
                animationSpec = SeaGlassMotion.fastSpatial(motionScale)
            ),
            exit = fadeOut(SeaGlassMotion.effects(motionScale)) + scaleOut(targetScale = 0.5f)
        ) {
            SeaGlassIcon(SeaGlassIconKind.Check, modifier = Modifier.size(15.dp), tint = tone.ink)
        }
        if (!label.isNullOrEmpty()) {
            if (selected) Spacer(Modifier.width(5.dp))
            SeaGlassText(label, style = SeaGlassTheme.typography.captionEmphasized, color = tone.ink)
        } else if (!selected) {
            Box(
                modifier = Modifier
                    .width(14.dp)
                    .height(3.dp)
                    .seaGlass(tone, MorphingRoundedCornerShape(999.dp), SeaGlassStyles.Subtle)
            )
        }
    }
}

/** Circular or pill avatar chip in Sea Glass material. */
@Composable
fun SeaGlassAvatarChip(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    palette: SeaGlassTone = SeaGlassTheme.colors.coral
) {
    val tumble = LocalSeaGlassTumble.current
    val interaction = remember { MutableInteractionSource() }
    val shape = remember(tumble) { MorphingRoundedCornerShape(SeaGlassCornerScale.pill, tumble = tumble * 0.6f) }

    Row(
        modifier = modifier
            .defaultMinSize(minWidth = 36.dp, minHeight = 36.dp)
            .seaGlass(palette = palette, shape = shape, style = SeaGlassStyles.Chip, interactionSource = interaction)
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(
                interactionSource = interaction,
                indication = SeaGlassIndication(palette.hi),
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = if (label.isNullOrEmpty()) 8.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SeaGlassIcon(SeaGlassIconKind.User, contentDescription = label, modifier = Modifier.size(17.dp), tint = palette.ink)
        if (!label.isNullOrEmpty()) {
            SeaGlassText(label, style = SeaGlassTheme.typography.captionEmphasized, color = palette.ink)
        }
    }
}

/** Compact Sea Glass status badge (`Live`, `Done`). */
@Composable
fun SeaGlassStatusPill(
    text: String,
    modifier: Modifier = Modifier,
    palette: SeaGlassTone = SeaGlassTheme.colors.coral
) {
    val tumble = LocalSeaGlassTumble.current
    val shape = remember(tumble) { MorphingRoundedCornerShape(SeaGlassCornerScale.pill, tumble = tumble * 0.4f) }
    SeaGlassSurface(
        palette = palette,
        shape = shape,
        style = SeaGlassStyles.Subtle,
        modifier = modifier.height(26.dp),
        contentAlignment = Alignment.Center
    ) {
        SeaGlassText(
            text = text,
            style = SeaGlassTheme.typography.captionEmphasized,
            color = palette.ink,
            modifier = Modifier.padding(horizontal = 11.dp)
        )
    }
}

/**
 * Sea Glass toggle switch with Effects-spring track color blend and Spatial-spring pebble thumb.
 */
@Composable
fun SeaGlassSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    activePalette: SeaGlassTone = SeaGlassTheme.colors.seafoam,
    inactivePalette: SeaGlassTone = SeaGlassTheme.colors.frost
) {
    val motionScale = LocalSeaGlassMotionScale.current
    val tumble = LocalSeaGlassTumble.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val thumbFraction by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = SeaGlassMotion.fastSpatial(motionScale),
        label = "switchThumb"
    )
    val thumbStretch by animateFloatAsState(
        targetValue = if (pressed) 1.15f else 1f,
        animationSpec = SeaGlassMotion.fastSpatial(motionScale),
        label = "switchStretch"
    )
    val trackFill by animateColorAsState(
        targetValue = if (checked) activePalette.fill else inactivePalette.fill,
        animationSpec = SeaGlassMotion.effects(motionScale),
        label = "switchFill"
    )
    val trackGlow by animateColorAsState(
        targetValue = if (checked) activePalette.glow else inactivePalette.glow,
        animationSpec = SeaGlassMotion.effects(motionScale),
        label = "switchGlow"
    )
    val trackCast by animateColorAsState(
        targetValue = if (checked) activePalette.castTint else inactivePalette.castTint,
        animationSpec = SeaGlassMotion.effects(motionScale),
        label = "switchCast"
    )
    val trackPalette = (if (checked) activePalette else inactivePalette).copy(
        fill = trackFill,
        glow = trackGlow,
        castTint = trackCast
    )

    val trackShape = remember(tumble) { MorphingRoundedCornerShape(SeaGlassCornerScale.pill, tumble = tumble * 0.4f) }
    val thumbShape = remember(tumble) { MorphingRoundedCornerShape(SeaGlassCornerScale.pill, tumble = tumble * 0.4f) }

    Box(
        modifier = modifier
            .size(width = 62.dp, height = 34.dp)
            .seaGlass(
                palette = trackPalette,
                shape = trackShape,
                style = SeaGlassStyles.Track,
                interactionSource = interaction
            )
            .hoverable(interaction, enabled = enabled)
            .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .toggleable(
                value = checked,
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset(((62 - 6 - 28) * thumbFraction).dp.roundToPx(), 0) }
                .size(28.dp)
                .graphicsLayer { scaleX = thumbStretch }
                .seaGlass(
                    palette = SeaGlassTheme.colors.frost.copy(
                        fill = if (checked) activePalette.hi else SeaGlassTheme.colors.frost.hi,
                        hi = SeaGlassTheme.colors.frost.hi,
                        glow = SeaGlassTheme.colors.frost.glow,
                        ink = activePalette.ink,
                        castTint = trackPalette.castTint
                    ),
                    shape = thumbShape,
                    style = SeaGlassStyles.Pebble
                )
        )
    }
}

/**
 * Thick frosted Sea Glass capsule slider with active channel fill and spring-scaled draggable thumb.
 */
@Composable
fun SeaGlassSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    activePalette: SeaGlassTone = SeaGlassTheme.seedTone,
    trackPalette: SeaGlassTone = SeaGlassTheme.colors.frost
) {
    val motionScale = LocalSeaGlassMotionScale.current
    val tumble = LocalSeaGlassTumble.current
    val density = LocalDensity.current
    var dragging by remember { mutableStateOf(false) }
    val currentOnValueChange by rememberUpdatedState(onValueChange)

    val fraction = ((value - valueRange.start) / (valueRange.endInclusive - valueRange.start).coerceAtLeast(1e-5f))
        .coerceIn(0f, 1f)
    val thumbScale by animateFloatAsState(
        targetValue = if (dragging) 1.09f else 1f,
        animationSpec = SeaGlassMotion.fastSpatial(motionScale),
        label = "sliderThumbScale"
    )

    val capsuleShape = remember(tumble) { MorphingRoundedCornerShape(SeaGlassCornerScale.pill, tumble = tumble * 0.4f) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(value, valueRange, 0)
                setProgress { target ->
                    currentOnValueChange(target.coerceIn(valueRange.start, valueRange.endInclusive))
                    true
                }
            }
            .pointerInput(valueRange) {
                detectTapGestures { offset ->
                    val f = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    currentOnValueChange(valueRange.start + f * (valueRange.endInclusive - valueRange.start))
                }
            }
            .pointerInput(valueRange) {
                detectHorizontalDragGestures(
                    onDragStart = { dragging = true },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false }
                ) { change, _ ->
                    change.consume()
                    val f = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    currentOnValueChange(valueRange.start + f * (valueRange.endInclusive - valueRange.start))
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val totalWidthPx = with(density) { maxWidth.toPx() }
        val thumbW = 36.dp
        val thumbWPx = with(density) { thumbW.toPx() }
        val travelPx = (totalWidthPx - thumbWPx).coerceAtLeast(1f)
        val thumbLeftPx = travelPx * fraction

        // Outer frosted capsule track
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .seaGlass(palette = trackPalette, shape = capsuleShape, style = SeaGlassStyles.Track)
        )

        // Recessed inner active fill channel
        Canvas(modifier = Modifier.fillMaxWidth().height(24.dp)) {
            val padY = 6.dp.toPx()
            val padX = 8.dp.toPx()
            val innerH = size.height - padY * 2f
            val activeEnd = (thumbLeftPx + thumbWPx * 0.5f).coerceIn(padX + innerH, size.width - padX)
            drawRoundRect(
                color = activePalette.fill.copy(alpha = 0.85f),
                topLeft = Offset(padX, padY),
                size = Size((activeEnd - padX).coerceAtLeast(innerH), innerH),
                cornerRadius = CornerRadius(innerH * 0.5f, innerH * 0.5f)
            )
        }

        // Plump frosted pebble thumb
        Box(
            modifier = Modifier
                .offset { IntOffset(thumbLeftPx.roundToInt(), 0) }
                .size(width = thumbW, height = 24.dp)
                .graphicsLayer {
                    scaleX = thumbScale
                    scaleY = thumbScale
                }
                .seaGlass(
                    palette = activePalette,
                    shape = capsuleShape,
                    style = SeaGlassStyles.Pebble,
                    pressedOverride = dragging
                )
        )
    }
}
