package com.localllm.shared.ui.seaglass.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.localllm.shared.ui.seaglass.material.SeaGlassIcon
import com.localllm.shared.ui.seaglass.material.SeaGlassIconKind
import com.localllm.shared.ui.seaglass.material.SeaGlassIndication
import com.localllm.shared.ui.seaglass.material.SeaGlassStyle
import com.localllm.shared.ui.seaglass.material.SeaGlassStyles
import com.localllm.shared.ui.seaglass.material.SeaGlassSurface
import com.localllm.shared.ui.seaglass.material.SeaGlassText
import com.localllm.shared.ui.seaglass.material.seaGlass
import com.localllm.shared.ui.seaglass.shapes.MorphingRoundedCornerShape
import com.localllm.shared.ui.seaglass.shapes.SeaGlassCornerScale
import com.localllm.shared.ui.seaglass.theme.LocalSeaGlassContentColor
import com.localllm.shared.ui.seaglass.theme.LocalSeaGlassMotionScale
import com.localllm.shared.ui.seaglass.theme.LocalSeaGlassTextStyle
import com.localllm.shared.ui.seaglass.theme.LocalSeaGlassTumble
import com.localllm.shared.ui.seaglass.theme.SeaGlassMotion
import com.localllm.shared.ui.seaglass.theme.SeaGlassTheme
import com.localllm.shared.ui.seaglass.theme.SeaGlassTone

enum class SeaGlassButtonSize(
    val height: Dp,
    val horizontalPadding: Dp,
    val iconSize: Dp
) {
    Xs(32.dp, 12.dp, 14.dp),
    Sm(40.dp, 16.dp, 16.dp),
    Md(52.dp, 22.dp, 18.dp),
    Lg(64.dp, 30.dp, 20.dp)
}

@Composable
fun SeaGlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: SeaGlassButtonSize = SeaGlassButtonSize.Md,
    palette: SeaGlassTone = SeaGlassTheme.seedTone,
    style: SeaGlassStyle = if (size == SeaGlassButtonSize.Lg) SeaGlassStyles.Hero else SeaGlassStyles.Pill,
    cornerRadius: Dp = SeaGlassCornerScale.pill,
    enabled: Boolean = true,
    leadingIcon: SeaGlassIconKind? = null,
    trailingIcon: SeaGlassIconKind? = null,
    content: @Composable RowScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val tumble = LocalSeaGlassTumble.current
    val shape = remember(cornerRadius, tumble) { MorphingRoundedCornerShape(cornerRadius, tumble = tumble) }
    val labelStyle = when (size) {
        SeaGlassButtonSize.Xs -> SeaGlassTheme.typography.captionEmphasized
        SeaGlassButtonSize.Sm -> SeaGlassTheme.typography.label
        SeaGlassButtonSize.Md -> SeaGlassTheme.typography.labelEmphasized
        SeaGlassButtonSize.Lg -> SeaGlassTheme.typography.titleEmphasized
    }

    CompositionLocalProvider(
        LocalSeaGlassContentColor provides palette.ink,
        LocalSeaGlassTextStyle provides labelStyle
    ) {
        Row(
            modifier = modifier
                .alpha(if (enabled) 1f else 0.48f)
                .defaultMinSize(minHeight = size.height)
                .seaGlass(
                    palette = palette,
                    shape = shape,
                    style = style,
                    interactionSource = interaction
                )
                .hoverable(interactionSource = interaction, enabled = enabled)
                .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                .clickable(
                    interactionSource = interaction,
                    indication = SeaGlassIndication(highlightColor = palette.hi),
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick
                )
                .padding(horizontal = size.horizontalPadding, vertical = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                SeaGlassIcon(
                    icon = leadingIcon,
                    modifier = Modifier.size(size.iconSize),
                    tint = palette.ink
                )
                Spacer(Modifier.width(8.dp))
            }
            content()
            if (trailingIcon != null) {
                Spacer(Modifier.width(8.dp))
                SeaGlassIcon(
                    icon = trailingIcon,
                    modifier = Modifier.size(size.iconSize),
                    tint = palette.ink
                )
            }
        }
    }
}

/**
 * M3E-inspired morphing toggle button:
 * Pill (`999.dp`) when unchecked -> squircle-ish `18.dp` on press -> rounded square (`14.dp`) with Check when checked.
 */
@Composable
fun SeaGlassToggleButton(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    size: SeaGlassButtonSize = SeaGlassButtonSize.Md,
    palette: SeaGlassTone = SeaGlassTheme.seedTone,
    uncheckedPalette: SeaGlassTone = SeaGlassTheme.colors.frost,
    enabled: Boolean = true,
    content: (@Composable RowScope.() -> Unit)? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val motionScale = LocalSeaGlassMotionScale.current
    val tumble = LocalSeaGlassTumble.current

    val targetCorner = when {
        pressed -> 18.dp
        checked -> 14.dp
        else -> SeaGlassCornerScale.pill
    }
    val corner by animateDpAsState(
        targetValue = targetCorner,
        animationSpec = SeaGlassMotion.fastSpatial(motionScale),
        label = "toggleCorner"
    )
    val shape = remember(corner, tumble) { MorphingRoundedCornerShape(corner, tumble = tumble) }
    val activeTone = if (checked) palette else uncheckedPalette

    CompositionLocalProvider(
        LocalSeaGlassContentColor provides activeTone.ink,
        LocalSeaGlassTextStyle provides SeaGlassTheme.typography.labelEmphasized
    ) {
        Row(
            modifier = modifier
                .alpha(if (enabled) 1f else 0.48f)
                .defaultMinSize(minWidth = if (content == null) 56.dp else size.height, minHeight = size.height)
                .seaGlass(
                    palette = activeTone,
                    shape = shape,
                    style = if (checked) SeaGlassStyles.Hero else SeaGlassStyles.Pill,
                    interactionSource = interaction
                )
                .hoverable(interactionSource = interaction, enabled = enabled)
                .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                .clickable(
                    interactionSource = interaction,
                    indication = SeaGlassIndication(highlightColor = activeTone.hi),
                    enabled = enabled,
                    role = Role.Checkbox,
                    onClick = { onCheckedChange(!checked) }
                )
                .padding(horizontal = if (content == null) 14.dp else size.horizontalPadding),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedVisibility(
                visible = checked,
                enter = fadeIn(SeaGlassMotion.effects(motionScale)) + scaleIn(
                    initialScale = 0.5f,
                    animationSpec = SeaGlassMotion.fastSpatial(motionScale)
                ),
                exit = fadeOut(SeaGlassMotion.effects(motionScale)) + scaleOut(targetScale = 0.5f)
            ) {
                SeaGlassIcon(
                    icon = SeaGlassIconKind.Check,
                    modifier = Modifier.size(size.iconSize),
                    tint = activeTone.ink
                )
            }
            if (content != null) {
                if (checked) Spacer(Modifier.width(6.dp))
                content()
            } else if (!checked) {
                // Resting indicator dash matching the design sheet
                Box(
                    modifier = Modifier
                        .width(18.dp)
                        .height(3.5.dp)
                        .seaGlass(
                            palette = activeTone,
                            shape = MorphingRoundedCornerShape(999.dp),
                            style = SeaGlassStyles.Subtle
                        )
                )
            }
        }
    }
}

/**
 * M3E Split Button (`Export | v`) with outer pill ends, `4.dp` gap, `6.dp` abutting inner corners,
 * and an expandable frosted Sea Glass dropdown menu.
 */
@Composable
fun SeaGlassSplitButton(
    label: String,
    onPrimaryClick: () -> Unit,
    menuItems: List<String>,
    onSelectMenuItem: (Int) -> Unit,
    modifier: Modifier = Modifier,
    palette: SeaGlassTone = SeaGlassTheme.colors.seafoam,
    leadingIcon: SeaGlassIconKind? = SeaGlassIconKind.Export
) {
    var expanded by remember { mutableStateOf(false) }
    val motionScale = LocalSeaGlassMotionScale.current
    val tumble = LocalSeaGlassTumble.current
    val chevronAngle by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = SeaGlassMotion.fastSpatial(motionScale),
        label = "splitChevron"
    )

    val leftInteraction = remember { MutableInteractionSource() }
    val rightInteraction = remember { MutableInteractionSource() }
    val leftShape = remember(tumble) {
        MorphingRoundedCornerShape(
            topStart = SeaGlassCornerScale.pill,
            bottomStart = SeaGlassCornerScale.pill,
            topEnd = 6.dp,
            bottomEnd = 6.dp,
            tumble = tumble
        )
    }
    val rightShape = remember(tumble) {
        MorphingRoundedCornerShape(
            topStart = 6.dp,
            bottomStart = 6.dp,
            topEnd = SeaGlassCornerScale.pill,
            bottomEnd = SeaGlassCornerScale.pill,
            tumble = tumble
        )
    }

    Box(modifier = modifier) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .height(48.dp)
                    .seaGlass(palette = palette, shape = leftShape, style = SeaGlassStyles.Pill, interactionSource = leftInteraction)
                    .hoverable(leftInteraction)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(
                        interactionSource = leftInteraction,
                        indication = SeaGlassIndication(palette.hi),
                        role = Role.Button,
                        onClick = onPrimaryClick
                    )
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (leadingIcon != null) {
                    SeaGlassIcon(leadingIcon, modifier = Modifier.size(16.dp), tint = palette.ink)
                }
                SeaGlassText(text = label, style = SeaGlassTheme.typography.labelEmphasized, color = palette.ink)
            }

            Box(
                modifier = Modifier
                    .size(width = 42.dp, height = 48.dp)
                    .seaGlass(palette = palette, shape = rightShape, style = SeaGlassStyles.Pill, interactionSource = rightInteraction)
                    .hoverable(rightInteraction)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(
                        interactionSource = rightInteraction,
                        indication = SeaGlassIndication(palette.hi),
                        role = Role.Button,
                        onClick = { expanded = !expanded }
                    ),
                contentAlignment = Alignment.Center
            ) {
                SeaGlassIcon(
                    icon = SeaGlassIconKind.ChevronDown,
                    modifier = Modifier.size(16.dp).rotate(chevronAngle),
                    tint = palette.ink
                )
            }
        }

        if (expanded) {
            Popup(
                alignment = Alignment.TopEnd,
                offset = IntOffset(0, 56),
                onDismissRequest = { expanded = false },
                properties = PopupProperties(focusable = true)
            ) {
                SeaGlassSurface(
                    palette = SeaGlassTheme.colors.frost,
                    shape = MorphingRoundedCornerShape(SeaGlassCornerScale.lg16, tumble = tumble * 0.5f),
                    style = SeaGlassStyles.Card,
                    modifier = Modifier.widthIn(min = 160.dp, max = 220.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        menuItems.forEachIndexed { idx, item ->
                            val rowInteraction = remember { MutableInteractionSource() }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .hoverable(rowInteraction)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(
                                        interactionSource = rowInteraction,
                                        indication = SeaGlassIndication(palette.hi)
                                    ) {
                                        expanded = false
                                        onSelectMenuItem(idx)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp)
                            ) {
                                SeaGlassText(
                                    text = item,
                                    style = SeaGlassTheme.typography.label,
                                    color = SeaGlassTheme.colors.inkPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
