package com.localllm.android.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.mttmcknn.seaglass.SeaGlassButton
import dev.mttmcknn.seaglass.SeaGlassShape

/** Primary glass button with desktop hover feedback and hand pointer. */
@Composable
fun GButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false,
    containerColor: Color? = null,
    contentColor: Color? = null,
    role: SeaGlassRole? = null,
    content: @Composable RowScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    if (LocalSeaGlassMode.current) {
        val tone = when {
            danger -> seaGlassPalette(SeaGlassRole.Error)
            role != null -> seaGlassPalette(role)
            containerColor != null -> glassPalette(containerColor, contentColor ?: GlassTheme.colors.onPrimary)
            else -> seaGlassPalette(SeaGlassRole.Primary)
        }
        val fg = contentColor ?: tone.ink
        SeaGlassButton(
            onClick = onClick,
            modifier = modifier.then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier),
            style = seaGlassStyle(SeaGlassPreset.Pill).copy(cornerRadius = 22.dp),
            palette = tone,
            shape = SeaGlassShape.Rounded,
            enabled = enabled,
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
        ) {
            CompositionLocalProvider(LocalGContentColor provides fg) {
                content()
            }
        }
        return
    }
    val bg = containerColor ?: if (danger) GlassTheme.colors.error else GlassTheme.colors.primary
    val fg = contentColor ?: if (danger) GlassTheme.colors.onErrorContainer else GlassTheme.colors.onPrimary
    val bgAlpha = when {
        pressed -> 0.82f
        hovered && enabled -> 0.92f
        else -> 1f
    }
    val animatedBg by animateColorAsState(
        targetValue = bg.copy(alpha = bgAlpha),
        animationSpec = tween(GlassMotion.FastMs),
        label = "buttonBackground"
    )
    Row(
        modifier = modifier
            .pressScale(interaction, enabled = enabled)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(12.dp))
            .background(animatedBg)
            .hoverable(interactionSource = interaction, enabled = enabled)
            .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp)
            .defaultMinSize(minHeight = 44.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        content = {
            CompositionLocalProvider(LocalGContentColor provides fg) {
                content()
            }
        }
    )
}

/** Glass outline button with desktop hover feedback and hand pointer. */
@Composable
fun GOutlineButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    role: SeaGlassRole = SeaGlassRole.Neutral,
    content: @Composable RowScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    if (LocalSeaGlassMode.current) {
        val colors = GlassTheme.colors
        val tone = when {
            role != SeaGlassRole.Neutral -> seaGlassPalette(role)
            colors.background.luminance() < 0.5f -> glassPalette(colors.surfaceVariant, colors.onSurface)
            else -> seaGlassPalette(SeaGlassRole.Neutral)
        }
        SeaGlassButton(
            onClick = onClick,
            modifier = modifier.then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier),
            style = seaGlassStyle(
                if (role == SeaGlassRole.Neutral) SeaGlassPreset.Subtle else SeaGlassPreset.Chip
            ).copy(cornerRadius = 22.dp),
            palette = tone,
            shape = SeaGlassShape.Rounded,
            enabled = enabled,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
        ) {
            CompositionLocalProvider(LocalGContentColor provides tone.ink) {
                content()
            }
        }
        return
    }
    val bg = when {
        pressed -> GlassTheme.colors.surfaceVariant
        hovered && enabled -> GlassTheme.colors.surfaceVariant.copy(alpha = 0.72f)
        else -> GlassTheme.colors.surface
    }
    val borderColor = if (hovered && enabled) GlassTheme.colors.primary.copy(alpha = 0.45f) else GlassTheme.colors.outline
    val animatedBg by animateColorAsState(
        targetValue = bg,
        animationSpec = tween(GlassMotion.FastMs),
        label = "outlineButtonBackground"
    )
    val animatedBorder by animateColorAsState(
        targetValue = borderColor,
        animationSpec = tween(GlassMotion.FastMs),
        label = "outlineButtonBorder"
    )
    Row(
        modifier = modifier
            .pressScale(interaction, enabled = enabled)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(12.dp))
            .background(animatedBg)
            .border(1.dp, animatedBorder, RoundedCornerShape(12.dp))
            .hoverable(interactionSource = interaction, enabled = enabled)
            .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/** Borderless text button with hover surface tint and hand pointer. */
@Composable
fun GTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val animatedBg by animateColorAsState(
        targetValue = if (hovered && enabled) GlassTheme.colors.surfaceVariant.copy(alpha = 0.55f) else Color.Transparent,
        animationSpec = tween(GlassMotion.FastMs),
        label = "textButtonBackground"
    )
    Row(
        modifier = modifier
            .pressScale(interaction, enabled = enabled)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(10.dp))
            .background(animatedBg)
            .hoverable(interactionSource = interaction, enabled = enabled)
            .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/** 48dp glass icon button (meets minimum touch-target size + desktop hover). */
@Composable
fun GIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val animatedBg by animateColorAsState(
        targetValue = if (hovered && enabled) GlassTheme.colors.surfaceVariant.copy(alpha = 0.55f) else Color.Transparent,
        animationSpec = tween(GlassMotion.FastMs),
        label = "iconButtonBackground"
    )
    Box(
        modifier = modifier
            .pressScale(interaction, enabled = enabled)
            .alpha(if (enabled) 1f else 0.4f)
            .size(48.dp)
            .clip(CircleShape)
            .background(animatedBg)
            .hoverable(interactionSource = interaction, enabled = enabled)
            .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
        content = { content() }
    )
}

/** Compact secondary icon action with 48dp accessible hit area and desktop hover. */
@Composable
fun GCompactIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val animatedBg by animateColorAsState(
        targetValue = if (hovered && enabled) GlassTheme.colors.surfaceVariant.copy(alpha = 0.55f) else Color.Transparent,
        animationSpec = tween(GlassMotion.FastMs),
        label = "compactIconButtonBackground"
    )
    Box(
        modifier = modifier
            .pressScale(interaction, enabled = enabled)
            .alpha(if (enabled) 1f else 0.4f)
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clip(CircleShape)
            .background(animatedBg)
            .hoverable(interactionSource = interaction, enabled = enabled)
            .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
        content = { content() }
    )
}

/** Tinted vector icon (foundation Image, no Material Icon). */
@Composable
fun GIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified
) {
    val resolved = if (tint == Color.Unspecified) LocalGContentColor.current else tint
    androidx.compose.foundation.Image(
        imageVector = imageVector,
        contentDescription = contentDescription,
        modifier = modifier,
        colorFilter = ColorFilter.tint(resolved)
    )
}
