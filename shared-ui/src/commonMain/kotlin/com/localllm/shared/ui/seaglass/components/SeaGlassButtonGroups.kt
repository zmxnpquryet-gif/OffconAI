package com.localllm.shared.ui.seaglass.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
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

/**
 * Connected text button group (`Day | Week | Month`).
 * Selecting an item expands its width by ~18% via `defaultSpatial` spring while neighbors
 * compress elastically and the active frosted pill lifts slightly.
 */
@Composable
fun SeaGlassConnectedButtonGroup(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    palette: SeaGlassTone = SeaGlassTheme.colors.lilac
) {
    val motionScale = LocalSeaGlassMotionScale.current
    val tumble = LocalSeaGlassTumble.current
    val trackShape = remember(tumble) { MorphingRoundedCornerShape(SeaGlassCornerScale.pill, tumble = tumble * 0.5f) }

    SeaGlassSurface(
        palette = SeaGlassTheme.colors.frost,
        shape = trackShape,
        style = SeaGlassStyles.Track,
        modifier = modifier.height(48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 3.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items.forEachIndexed { index, label ->
                val isSelected = index == selectedIndex
                val interaction = remember { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                val weight by animateFloatAsState(
                    targetValue = when {
                        pressed -> 1.24f
                        isSelected -> 1.18f
                        else -> 0.91f
                    },
                    animationSpec = SeaGlassMotion.defaultSpatial(motionScale),
                    label = "connectedWeight_$index"
                )
                val segCorner by animateDpAsState(
                    targetValue = if (isSelected) SeaGlassCornerScale.pill else 14.dp,
                    animationSpec = SeaGlassMotion.fastSpatial(motionScale),
                    label = "connectedCorner_$index"
                )
                val segShape = remember(segCorner, tumble) {
                    MorphingRoundedCornerShape(segCorner, tumble = tumble * 0.4f)
                }

                val itemModifier = Modifier
                    .weight(weight)
                    .fillMaxHeight()
                    .then(
                        if (isSelected) {
                            Modifier.seaGlass(
                                palette = palette,
                                shape = segShape,
                                style = SeaGlassStyles.Hero,
                                interactionSource = interaction
                            )
                        } else {
                            Modifier
                        }
                    )
                    .hoverable(interaction)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(
                        interactionSource = interaction,
                        indication = SeaGlassIndication(palette.hi),
                        role = Role.Tab,
                        onClick = { onSelect(index) }
                    )

                Box(modifier = itemModifier, contentAlignment = Alignment.Center) {
                    SeaGlassText(
                        text = label,
                        style = if (isSelected) SeaGlassTheme.typography.labelEmphasized else SeaGlassTheme.typography.label,
                        color = if (isSelected) palette.ink else SeaGlassTheme.colors.inkMuted,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Connected media transport group (`<- 10 | Play | 10 ->`).
 * Pressing or playing expands the center pill via `defaultSpatial` spring and shifts adjacent caps outward.
 */
@Composable
fun SeaGlassMediaButtonGroup(
    isPlaying: Boolean,
    onRewind: () -> Unit,
    onPlayPause: () -> Unit,
    onForward: () -> Unit,
    modifier: Modifier = Modifier,
    palette: SeaGlassTone = SeaGlassTheme.colors.lilac
) {
    val motionScale = LocalSeaGlassMotionScale.current
    val tumble = LocalSeaGlassTumble.current

    val rewindInteraction = remember { MutableInteractionSource() }
    val playInteraction = remember { MutableInteractionSource() }
    val forwardInteraction = remember { MutableInteractionSource() }

    val rewindPressed by rewindInteraction.collectIsPressedAsState()
    val playPressed by playInteraction.collectIsPressedAsState()
    val forwardPressed by forwardInteraction.collectIsPressedAsState()

    val playWeight by animateFloatAsState(
        targetValue = when {
            playPressed -> 1.44f
            isPlaying -> 1.36f
            else -> 1.18f
        },
        animationSpec = SeaGlassMotion.defaultSpatial(motionScale),
        label = "mediaPlayWeight"
    )
    val sideRewindWeight by animateFloatAsState(
        targetValue = if (rewindPressed) 1.06f else 0.90f,
        animationSpec = SeaGlassMotion.defaultSpatial(motionScale),
        label = "mediaRewindWeight"
    )
    val sideForwardWeight by animateFloatAsState(
        targetValue = if (forwardPressed) 1.06f else 0.90f,
        animationSpec = SeaGlassMotion.defaultSpatial(motionScale),
        label = "mediaForwardWeight"
    )

    val leftShape = remember(tumble) {
        MorphingRoundedCornerShape(
            topStart = SeaGlassCornerScale.pill,
            bottomStart = SeaGlassCornerScale.pill,
            topEnd = 10.dp,
            bottomEnd = 10.dp,
            tumble = tumble
        )
    }
    val centerShape = remember(tumble) {
        MorphingRoundedCornerShape(18.dp, tumble = tumble)
    }
    val rightShape = remember(tumble) {
        MorphingRoundedCornerShape(
            topStart = 10.dp,
            bottomStart = 10.dp,
            topEnd = SeaGlassCornerScale.pill,
            bottomEnd = SeaGlassCornerScale.pill,
            tumble = tumble
        )
    }

    Row(
        modifier = modifier.height(50.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(sideRewindWeight)
                .fillMaxHeight()
                .seaGlass(palette = palette, shape = leftShape, style = SeaGlassStyles.Pill, interactionSource = rewindInteraction)
                .hoverable(rewindInteraction)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(
                    interactionSource = rewindInteraction,
                    indication = SeaGlassIndication(palette.hi),
                    role = Role.Button,
                    onClick = onRewind
                ),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SeaGlassIcon(SeaGlassIconKind.Rewind10, modifier = Modifier.size(14.dp), tint = palette.ink)
            Spacer(Modifier.width(3.dp))
            SeaGlassText("10", style = SeaGlassTheme.typography.labelEmphasized, color = palette.ink)
        }

        Box(
            modifier = Modifier
                .weight(playWeight)
                .fillMaxHeight()
                .seaGlass(
                    palette = palette,
                    shape = centerShape,
                    style = if (isPlaying) SeaGlassStyles.Hero else SeaGlassStyles.Pill,
                    interactionSource = playInteraction
                )
                .hoverable(playInteraction)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(
                    interactionSource = playInteraction,
                    indication = SeaGlassIndication(palette.hi),
                    role = Role.Button,
                    onClick = onPlayPause
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isPlaying) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SeaGlassIcon(SeaGlassIconKind.Waveform, modifier = Modifier.size(20.dp), tint = palette.ink)
                }
            } else {
                SeaGlassIcon(SeaGlassIconKind.Play, modifier = Modifier.size(20.dp), tint = palette.ink)
            }
        }

        Row(
            modifier = Modifier
                .weight(sideForwardWeight)
                .fillMaxHeight()
                .seaGlass(palette = palette, shape = rightShape, style = SeaGlassStyles.Pill, interactionSource = forwardInteraction)
                .hoverable(forwardInteraction)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(
                    interactionSource = forwardInteraction,
                    indication = SeaGlassIndication(palette.hi),
                    role = Role.Button,
                    onClick = onForward
                ),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SeaGlassText("10", style = SeaGlassTheme.typography.labelEmphasized, color = palette.ink)
            Spacer(Modifier.width(3.dp))
            SeaGlassIcon(SeaGlassIconKind.Forward10, modifier = Modifier.size(14.dp), tint = palette.ink)
        }
    }
}
