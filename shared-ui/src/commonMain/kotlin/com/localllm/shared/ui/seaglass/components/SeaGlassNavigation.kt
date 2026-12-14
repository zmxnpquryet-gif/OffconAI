package com.localllm.shared.ui.seaglass.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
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

data class SeaGlassFabAction(
    val label: String,
    val icon: SeaGlassIconKind,
    val onClick: () -> Unit
)

/**
 * Vertically stacked Sea Glass FAB Menu (`New playlist`, `Theme color`, `New station`)
 * with sequential spring expansion above a Coral circular `+`/`x` trigger button.
 */
@Composable
fun SeaGlassFabMenu(
    expanded: Boolean,
    onToggle: () -> Unit,
    items: List<SeaGlassFabAction>,
    modifier: Modifier = Modifier,
    menuPalette: SeaGlassTone = SeaGlassTheme.colors.seafoam,
    fabPalette: SeaGlassTone = SeaGlassTheme.colors.coral
) {
    val motionScale = LocalSeaGlassMotionScale.current
    val tumble = LocalSeaGlassTumble.current

    val fabCorner by animateDpAsState(
        targetValue = if (expanded) SeaGlassCornerScale.pill else 18.dp,
        animationSpec = SeaGlassMotion.fastSpatial(motionScale),
        label = "fabCorner"
    )
    val iconRotation by animateFloatAsState(
        targetValue = if (expanded) 45f else 0f,
        animationSpec = SeaGlassMotion.fastSpatial(motionScale),
        label = "fabIconRot"
    )

    val pillShape = remember(tumble) { MorphingRoundedCornerShape(SeaGlassCornerScale.pill, tumble = tumble * 0.7f) }
    val fabShape = remember(fabCorner, tumble) { MorphingRoundedCornerShape(fabCorner, tumble = tumble * 0.7f) }
    val fabInteraction = remember { MutableInteractionSource() }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(SeaGlassMotion.effects(motionScale)) +
                expandVertically(SeaGlassMotion.defaultSpatial(motionScale), expandFrom = Alignment.Bottom) +
                scaleIn(initialScale = 0.92f, animationSpec = SeaGlassMotion.defaultSpatial(motionScale)),
            exit = fadeOut(SeaGlassMotion.effects(motionScale)) +
                shrinkVertically(SeaGlassMotion.fastSpatial(motionScale), shrinkTowards = Alignment.Bottom) +
                scaleOut(targetScale = 0.92f)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items.forEach { action ->
                    val rowInteraction = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .height(46.dp)
                            .seaGlass(
                                palette = menuPalette,
                                shape = pillShape,
                                style = SeaGlassStyles.Pill,
                                interactionSource = rowInteraction
                            )
                            .hoverable(rowInteraction)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(
                                interactionSource = rowInteraction,
                                indication = SeaGlassIndication(menuPalette.hi),
                                role = Role.Button,
                                onClick = action.onClick
                            )
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SeaGlassIcon(action.icon, modifier = Modifier.size(17.dp), tint = menuPalette.ink)
                        SeaGlassText(action.label, style = SeaGlassTheme.typography.labelEmphasized, color = menuPalette.ink)
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .size(50.dp)
                .seaGlass(
                    palette = fabPalette,
                    shape = fabShape,
                    style = SeaGlassStyles.Floating,
                    interactionSource = fabInteraction
                )
                .hoverable(fabInteraction)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(
                    interactionSource = fabInteraction,
                    indication = SeaGlassIndication(fabPalette.hi),
                    role = Role.Button,
                    onClick = onToggle
                ),
            contentAlignment = Alignment.Center
        ) {
            SeaGlassIcon(
                icon = SeaGlassIconKind.Plus,
                contentDescription = if (expanded) "Close menu" else "Open menu",
                modifier = Modifier.size(20.dp).rotate(iconRotation),
                tint = fabPalette.ink
            )
        }
    }
}

/**
 * Lilac segmented navigation capsule (`Photos`, `Collections`, `Create`) with a sliding frosted
 * `hi` inner capsule propelled by `defaultSpatial` spring.
 */
@Composable
fun SeaGlassSegmentedNav(
    items: List<Pair<String, SeaGlassIconKind?>>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    palette: SeaGlassTone = SeaGlassTheme.colors.lilac
) {
    val motionScale = LocalSeaGlassMotionScale.current
    val tumble = LocalSeaGlassTumble.current
    val density = LocalDensity.current
    val capsuleShape = remember(tumble) { MorphingRoundedCornerShape(SeaGlassCornerScale.pill, tumble = tumble * 0.5f) }

    val tabBounds = remember { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val activeBounds = tabBounds[selectedIndex] ?: (0f to 0f)

    val indicatorX by animateFloatAsState(
        targetValue = activeBounds.first,
        animationSpec = SeaGlassMotion.defaultSpatial(motionScale),
        label = "segNavX"
    )
    val indicatorW by animateFloatAsState(
        targetValue = activeBounds.second,
        animationSpec = SeaGlassMotion.defaultSpatial(motionScale),
        label = "segNavW"
    )

    SeaGlassSurface(
        palette = palette,
        shape = capsuleShape,
        style = SeaGlassStyles.Pill,
        modifier = modifier.height(50.dp)
    ) {
        Box(modifier = Modifier.padding(4.dp).fillMaxHeight()) {
            if (indicatorW > 1f) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset(indicatorX.roundToInt(), 0) }
                        .width(with(density) { indicatorW.toDp() })
                        .fillMaxHeight()
                        .seaGlass(
                            palette = SeaGlassTheme.colors.frost.copy(
                                fill = palette.hi,
                                hi = palette.hi,
                                glow = palette.glow,
                                ink = palette.ink,
                                castTint = palette.castTint
                            ),
                            shape = capsuleShape,
                            style = SeaGlassStyles.Subtle
                        )
                )
            }
            Row(
                modifier = Modifier.fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items.forEachIndexed { idx, (label, icon) ->
                    val selected = idx == selectedIndex
                    val interaction = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .fillMaxHeight()
                            .onGloballyPositioned { coords ->
                                tabBounds[idx] = coords.positionInParent().x to coords.size.width.toFloat()
                            }
                            .hoverable(interaction)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(
                                interactionSource = interaction,
                                indication = SeaGlassIndication(palette.hi),
                                role = Role.Tab,
                                onClick = { onSelect(idx) }
                            )
                            .padding(horizontal = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (icon != null && selected) {
                            SeaGlassIcon(icon, modifier = Modifier.size(15.dp), tint = palette.ink)
                        }
                        SeaGlassText(
                            text = label,
                            style = if (selected) SeaGlassTheme.typography.labelEmphasized else SeaGlassTheme.typography.label,
                            color = palette.ink,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Floating Sea Glass toolbar capsule (`Home`, `Search`, `Music`, `Heart`) paired with a detached
 * circular `+` Sea Glass action button.
 */
@Composable
fun SeaGlassFloatingToolbar(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier,
    icons: List<SeaGlassIconKind> = listOf(
        SeaGlassIconKind.Home,
        SeaGlassIconKind.Search,
        SeaGlassIconKind.Music,
        SeaGlassIconKind.Heart
    ),
    palette: SeaGlassTone = SeaGlassTheme.colors.cobalt
) {
    val motionScale = LocalSeaGlassMotionScale.current
    val tumble = LocalSeaGlassTumble.current
    val density = LocalDensity.current
    val pillShape = remember(tumble) { MorphingRoundedCornerShape(SeaGlassCornerScale.pill, tumble = tumble * 0.5f) }
    val addInteraction = remember { MutableInteractionSource() }

    val slotWidthDp = 46.dp
    val slotGapDp = 4.dp
    val targetX = with(density) { ((slotWidthDp + slotGapDp) * selectedIndex).toPx() }
    val animatedX by animateFloatAsState(
        targetValue = targetX,
        animationSpec = SeaGlassMotion.defaultSpatial(motionScale),
        label = "toolbarActiveX"
    )

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SeaGlassSurface(
            palette = palette,
            shape = pillShape,
            style = SeaGlassStyles.Floating,
            modifier = Modifier.height(52.dp)
        ) {
            Box(modifier = Modifier.padding(4.dp).fillMaxHeight()) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset(animatedX.roundToInt(), 0) }
                        .size(width = slotWidthDp, height = 44.dp)
                        .seaGlass(
                            palette = palette.copy(fill = palette.hi, glow = palette.glow),
                            shape = pillShape,
                            style = SeaGlassStyles.Subtle
                        )
                )
                Row(
                    modifier = Modifier.fillMaxHeight(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(slotGapDp)
                ) {
                    icons.forEachIndexed { idx, icon ->
                        val interaction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .size(width = slotWidthDp, height = 44.dp)
                                .hoverable(interaction)
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable(
                                    interactionSource = interaction,
                                    indication = SeaGlassIndication(palette.hi),
                                    role = Role.Tab,
                                    onClick = { onSelect(idx) }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            SeaGlassIcon(
                                icon = icon,
                                modifier = Modifier.size(18.dp),
                                tint = palette.ink
                            )
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .size(50.dp)
                .seaGlass(
                    palette = palette,
                    shape = pillShape,
                    style = SeaGlassStyles.Floating,
                    interactionSource = addInteraction
                )
                .hoverable(addInteraction)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(
                    interactionSource = addInteraction,
                    indication = SeaGlassIndication(palette.hi),
                    role = Role.Button,
                    onClick = onAddClick
                ),
            contentAlignment = Alignment.Center
        ) {
            SeaGlassIcon(SeaGlassIconKind.Plus, contentDescription = "Add", modifier = Modifier.size(19.dp), tint = palette.ink)
        }
    }
}
