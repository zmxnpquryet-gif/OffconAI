package com.localllm.shared.ui.seaglass.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import com.localllm.shared.ui.seaglass.material.SeaGlassText
import com.localllm.shared.ui.seaglass.material.seaGlass
import com.localllm.shared.ui.seaglass.shapes.MorphingRoundedCornerShape
import com.localllm.shared.ui.seaglass.shapes.SeaGlassCornerScale
import com.localllm.shared.ui.seaglass.theme.LocalSeaGlassMotionScale
import com.localllm.shared.ui.seaglass.theme.LocalSeaGlassTumble
import com.localllm.shared.ui.seaglass.theme.SeaGlassMotion
import com.localllm.shared.ui.seaglass.theme.SeaGlassTheme
import com.localllm.shared.ui.seaglass.theme.SeaGlassTone

data class SeaGlassListItem(
    val title: String,
    val subtitle: String,
    val icon: SeaGlassIconKind
)

/**
 * M3E Segmented List (`Wi-Fi / Audio / Display / Haptics`):
 * Outer group top/bottom corners are `28.dp`, abutting interior corners are `4.dp`.
 * Selecting an item morphs all four of its corners to `16.dp`, shifts its glass tone to [accentPalette],
 * and reveals its detail subtitle.
 */
@Composable
fun SeaGlassSegmentedList(
    items: List<SeaGlassListItem>,
    selectedIndex: Int?,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    accentPalette: SeaGlassTone = SeaGlassTheme.seedTone,
    basePalette: SeaGlassTone = SeaGlassTheme.colors.frost
) {
    val motionScale = LocalSeaGlassMotionScale.current
    val tumble = LocalSeaGlassTumble.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items.forEachIndexed { index, item ->
            val selected = selectedIndex == index
            val isFirst = index == 0
            val isLast = index == items.lastIndex
            val interaction = remember { MutableInteractionSource() }

            val targetTop = if (selected) SeaGlassCornerScale.lg16 else if (isFirst) SeaGlassCornerScale.xxl28 else SeaGlassCornerScale.xs4
            val targetBottom = if (selected) SeaGlassCornerScale.lg16 else if (isLast) SeaGlassCornerScale.xxl28 else SeaGlassCornerScale.xs4

            val topCorner by animateDpAsState(
                targetValue = targetTop,
                animationSpec = SeaGlassMotion.defaultSpatial(motionScale),
                label = "listTopCorner_$index"
            )
            val bottomCorner by animateDpAsState(
                targetValue = targetBottom,
                animationSpec = SeaGlassMotion.defaultSpatial(motionScale),
                label = "listBottomCorner_$index"
            )
            val fill by animateColorAsState(
                targetValue = if (selected) accentPalette.fill else basePalette.fill,
                animationSpec = SeaGlassMotion.effects(motionScale),
                label = "listFill_$index"
            )
            val glow by animateColorAsState(
                targetValue = if (selected) accentPalette.glow else basePalette.glow,
                animationSpec = SeaGlassMotion.effects(motionScale),
                label = "listGlow_$index"
            )
            val ink by animateColorAsState(
                targetValue = if (selected) accentPalette.ink else basePalette.ink,
                animationSpec = SeaGlassMotion.effects(motionScale),
                label = "listInk_$index"
            )

            val shape = remember(topCorner, bottomCorner, tumble) {
                MorphingRoundedCornerShape(
                    topStart = topCorner,
                    topEnd = topCorner,
                    bottomEnd = bottomCorner,
                    bottomStart = bottomCorner,
                    tumble = tumble * 0.5f
                )
            }
            val rowTone = (if (selected) accentPalette else basePalette).copy(
                fill = fill,
                glow = glow,
                ink = ink
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .seaGlass(
                        palette = rowTone,
                        shape = shape,
                        style = if (selected) SeaGlassStyles.Pill else SeaGlassStyles.Subtle,
                        interactionSource = interaction
                    )
                    .hoverable(interaction)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(
                        interactionSource = interaction,
                        indication = SeaGlassIndication(rowTone.hi),
                        role = Role.Button,
                        onClick = { onSelect(index) }
                    )
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SeaGlassIcon(item.icon, modifier = Modifier.size(18.dp), tint = ink)
                    SeaGlassText(
                        text = item.title,
                        style = if (selected) SeaGlassTheme.typography.labelEmphasized else SeaGlassTheme.typography.label,
                        color = ink
                    )
                }
                AnimatedVisibility(
                    visible = selected,
                    enter = fadeIn(SeaGlassMotion.effects(motionScale)) + expandVertically(SeaGlassMotion.defaultSpatial(motionScale)),
                    exit = fadeOut(SeaGlassMotion.effects(motionScale)) + shrinkVertically(SeaGlassMotion.fastSpatial(motionScale))
                ) {
                    SeaGlassText(
                        text = item.subtitle,
                        style = SeaGlassTheme.typography.caption,
                        color = ink.copy(alpha = 0.8f),
                        modifier = Modifier.padding(start = 30.dp, top = 4.dp)
                    )
                }
            }
        }
    }
}
