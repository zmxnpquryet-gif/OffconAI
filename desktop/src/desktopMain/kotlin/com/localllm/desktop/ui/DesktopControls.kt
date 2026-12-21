package com.localllm.desktop.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localllm.android.ui.glass.GText
import com.localllm.android.ui.glass.GlassTheme
import com.localllm.android.ui.glass.LocalSeaGlassMode
import com.localllm.android.ui.glass.SeaGlassPreset
import com.localllm.android.ui.glass.SeaGlassRole
import com.localllm.android.ui.glass.adaptiveGlassSurface
import com.localllm.android.ui.glass.pressScale
import com.localllm.android.ui.glass.seaGlassAccentCycle
import com.localllm.android.ui.glass.seaGlassPalette
import com.localllm.android.ui.glass.seaGlassStyle
import com.localllm.shared.ui.OffconFonts

/**
 * Restrained, high-contrast desktop button (32dp height, 7dp radius).
 * Avoids bloated pill sizing while keeping clear hierarchy across dark and light themes.
 */
@Composable
fun DesktopPrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false,
    content: @Composable RowScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    if (LocalSeaGlassMode.current) {
        val tone = seaGlassPalette(if (danger) SeaGlassRole.Error else SeaGlassRole.Primary)
        val btnAlpha by animateFloatAsState(if (enabled) 1f else 0.45f, animationSpec = tween(140))
        Row(
            modifier = modifier
                .height(32.dp)
                .pressScale(interaction, pressedScale = 0.96f, enabled = enabled)
                .alpha(btnAlpha)
                .adaptiveGlassSurface(
                    cornerRadius = 999.dp,
                    fallbackBackground = tone.body,
                    seaGlassTone = tone,
                    seaGlassStyle = seaGlassStyle(SeaGlassPreset.DesktopControl)
                )
                .hoverable(interaction, enabled = enabled)
                .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
                .padding(horizontal = 13.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            androidx.compose.runtime.CompositionLocalProvider(com.localllm.android.ui.glass.LocalGContentColor provides tone.ink) {
                content()
            }
        }
        return
    }
    val colors = GlassTheme.colors
    val isDark = colors.background.luminance() < 0.5f
    val bg = when {
        danger -> colors.error
        isDark -> Color(0xFFECEFF4)
        else -> Color(0xFF141821)
    }
    val fg = when {
        danger -> Color.White
        isDark -> Color(0xFF0E1117)
        else -> Color.White
    }
    val btnAlpha by animateFloatAsState(if (enabled) 1f else 0.45f, animationSpec = tween(140))
    val animatedBg by animateColorAsState(bg.copy(alpha = if (hovered && enabled) 0.88f else 1f), animationSpec = tween(120))
    Row(
        modifier = modifier
            .height(32.dp)
            .pressScale(interaction, pressedScale = 0.96f, enabled = enabled)
            .alpha(btnAlpha)
            .clip(RoundedCornerShape(7.dp))
            .background(animatedBg)
            .hoverable(interaction, enabled = enabled)
            .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        androidx.compose.runtime.CompositionLocalProvider(com.localllm.android.ui.glass.LocalGContentColor provides fg) {
            content()
        }
    }
}

/** Crisp bordered secondary desktop button (32dp height, 7dp radius). */
@Composable
fun DesktopSecondaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    if (LocalSeaGlassMode.current) {
        val tone = seaGlassPalette(SeaGlassRole.Neutral)
        val btnAlpha by animateFloatAsState(if (enabled) 1f else 0.45f, animationSpec = tween(140))
        Row(
            modifier = modifier
                .height(32.dp)
                .pressScale(interaction, pressedScale = 0.96f, enabled = enabled)
                .alpha(btnAlpha)
                .adaptiveGlassSurface(
                    cornerRadius = 999.dp,
                    fallbackBackground = tone.body,
                    seaGlassTone = tone,
                    seaGlassStyle = seaGlassStyle(SeaGlassPreset.DesktopControl)
                )
                .hoverable(interaction, enabled = enabled)
                .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            androidx.compose.runtime.CompositionLocalProvider(com.localllm.android.ui.glass.LocalGContentColor provides tone.ink) {
                content()
            }
        }
        return
    }
    val colors = GlassTheme.colors
    val btnAlpha by animateFloatAsState(if (enabled) 1f else 0.45f, animationSpec = tween(140))
    val animatedBg by animateColorAsState(
        if (hovered && enabled) colors.surfaceVariant else colors.background.copy(alpha = 0.7f),
        animationSpec = tween(120)
    )
    val animatedBorder by animateColorAsState(
        if (hovered && enabled) colors.onSurfaceVariant.copy(alpha = 0.55f) else colors.outline.copy(alpha = 0.75f),
        animationSpec = tween(120)
    )
    Row(
        modifier = modifier
            .height(32.dp)
            .pressScale(interaction, pressedScale = 0.96f, enabled = enabled)
            .alpha(btnAlpha)
            .clip(RoundedCornerShape(7.dp))
            .background(animatedBg)
            .border(1.dp, animatedBorder, RoundedCornerShape(7.dp))
            .hoverable(interaction, enabled = enabled)
            .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
            .padding(horizontal = 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/** Crisp macOS / Linear-style segmented control replacing floating filter chips. */
@Composable
fun <T> DesktopSegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = GlassTheme.colors
    val isSeaGlass = LocalSeaGlassMode.current
    Row(
        modifier = modifier
            .adaptiveGlassSurface(
                cornerRadius = if (isSeaGlass) 999.dp else 8.dp,
                fallbackBackground = colors.background.copy(alpha = 0.85f),
                fallbackBorderColor = colors.outline.copy(alpha = 0.65f),
                seaGlassTone = seaGlassPalette(SeaGlassRole.Neutral),
                seaGlassStyle = seaGlassStyle(SeaGlassPreset.Track)
            )
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        options.forEachIndexed { index, (value, label) ->
            val isSelected = value == selected
            val interaction = remember { MutableInteractionSource() }
            val hovered by interaction.collectIsHoveredAsState()
            val selectedTone = seaGlassPalette(seaGlassAccentCycle(index))
            val segBg by animateColorAsState(
                when {
                    isSelected -> colors.surfaceVariant
                    hovered -> colors.surface.copy(alpha = 0.7f)
                    else -> Color.Transparent
                },
                animationSpec = tween(120)
            )
            Box(
                modifier = Modifier
                    .pressScale(interaction, pressedScale = 0.97f)
                    .then(
                        if (isSeaGlass && isSelected) {
                            Modifier.adaptiveGlassSurface(
                                cornerRadius = 999.dp,
                                fallbackBackground = segBg,
                                seaGlassTone = selectedTone,
                                seaGlassStyle = seaGlassStyle(SeaGlassPreset.Subtle)
                            )
                        } else {
                            Modifier
                                .clip(RoundedCornerShape(if (isSeaGlass) 999.dp else 6.dp))
                                .background(segBg)
                        }
                    )
                    .hoverable(interaction)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(interactionSource = interaction, indication = null) { onSelect(value) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                GText(
                    text = label,
                    fontSize = 12.5.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = when {
                        isSeaGlass && isSelected -> selectedTone.ink
                        isSelected -> colors.onSurface
                        else -> colors.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** High-contrast recessed desktop text field with unmistakable border and focus ring. */
@Composable
fun DesktopInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    modifier: Modifier = Modifier,
    mono: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null
) {
    var focused by remember { mutableStateOf(false) }
    val colors = GlassTheme.colors
    Row(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(colors.background)
            .border(
                width = 1.dp,
                color = if (focused) colors.primary else colors.outline.copy(alpha = 0.8f),
                shape = RoundedCornerShape(7.dp)
            )
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.weight(1f)) {
            if (value.isEmpty() && placeholder.isNotEmpty()) {
                GText(
                    text = placeholder,
                    fontSize = 12.5.sp,
                    color = colors.onSurfaceVariant.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                visualTransformation = visualTransformation,
                textStyle = GlassTheme.type.bodySmall.copy(
                    fontFamily = if (mono) OffconFonts.mono else OffconFonts.sans,
                    fontSize = 12.5.sp,
                    color = colors.onSurface
                ),
                cursorBrush = SolidColor(colors.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused }
            )
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(6.dp))
            trailing()
        }
    }
}

/** Subtle restrained metadata badge (e.g. Q4_K_M, VRAM, Ollama). */
@Composable
fun DesktopTag(
    text: String,
    tint: Color = GlassTheme.colors.onSurfaceVariant,
    background: Color = GlassTheme.colors.surfaceVariant.copy(alpha = 0.75f),
    mono: Boolean = false
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(background)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        GText(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = tint,
            style = GlassTheme.type.labelSmall.copy(fontFamily = if (mono) OffconFonts.mono else OffconFonts.sans)
        )
    }
}

/** High-readability grouped section container for Settings and Model Manager. */
@Composable
fun DesktopSectionGroup(
    title: String,
    description: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        GText(
            text = title,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = GlassTheme.colors.onSurface
        )
        if (!description.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(3.dp))
            GText(
                text = description,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                color = GlassTheme.colors.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .adaptiveGlassSurface(
                    cornerRadius = if (LocalSeaGlassMode.current) 18.dp else 10.dp,
                    fallbackBackground = GlassTheme.colors.surfaceVariant.copy(alpha = 0.35f),
                    fallbackBorderColor = GlassTheme.colors.outline.copy(alpha = 0.65f),
                    seaGlassTone = seaGlassPalette(SeaGlassRole.Neutral),
                    seaGlassStyle = seaGlassStyle(SeaGlassPreset.Card)
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

@Composable
fun DesktopDivider(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth().height(1.dp).background(GlassTheme.colors.outline.copy(alpha = 0.45f)))
}
