package com.localllm.android.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import dev.mttmcknn.seaglass.SeaGlassShape

/**
 * Glass text field replacing M3 TextField/OutlinedTextField.
 * Transparent-container search style when [outlined] is false-ish is achieved
 * via the same component with [containerAlpha].
 */
@Composable
fun GTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    singleLine: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    enabled: Boolean = true
) {
    var focused by remember { mutableStateOf(false) }
    val colors = GlassTheme.colors
    Column(modifier = modifier) {
        label?.let {
            Box(modifier = Modifier.padding(bottom = 6.dp)) { it() }
        }
        val fieldShape = RoundedCornerShape(14.dp)
        val fieldModifier = if (LocalSeaGlassMode.current) {
            val darkCanvas = colors.background.luminance() < 0.5f
            val neutralTone = if (darkCanvas) {
                glassPalette(colors.surfaceVariant, colors.onSurface)
            } else {
                seaGlassPalette(SeaGlassRole.Neutral)
            }
            Modifier
                .fillMaxWidth()
                .adaptiveGlassSurface(
                    cornerRadius = 14.dp,
                    fallbackBackground = colors.surface.copy(alpha = 0.55f),
                    fallbackBorderColor = if (focused) colors.primary.copy(alpha = 0.6f)
                    else colors.outline.copy(alpha = 0.25f),
                    seaGlassTone = if (focused) seaGlassPalette(SeaGlassRole.Primary) else neutralTone,
                    seaGlassStyle = seaGlassStyle(SeaGlassPreset.Subtle),
                    shape = SeaGlassShape.Rounded
                )
        } else {
            Modifier
                .fillMaxWidth()
                .clip(fieldShape)
                .background(colors.surface.copy(alpha = 0.55f))
                .border(
                    1.dp,
                    if (focused) colors.primary.copy(alpha = 0.6f)
                    else colors.outline.copy(alpha = 0.25f),
                    fieldShape
                )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = fieldModifier
                .onFocusChanged { focused = it.isFocused }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            textStyle = GlassTheme.type.bodyMedium.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions,
            enabled = enabled,
            decorationBox = { inner ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (value.isEmpty() && placeholder != null) {
                            Box(modifier = Modifier.alpha(0.7f)) { placeholder() }
                        }
                        inner()
                    }
                    if (trailingIcon != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        trailingIcon()
                    }
                }
            }
        )
    }
}

/**
 * Minimal clickable row used for bottom-sheet attachment options.
 *
 * [enabled] is false while a system picker is opening, so a second tap cannot start a
 * second picker; the row dims instead of silently ignoring the tap.
 */
@Composable
fun GOptionRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val backgroundModifier = if (LocalSeaGlassMode.current) {
        Modifier.adaptiveGlassSurface(
            cornerRadius = 12.dp,
            fallbackBackground = GlassTheme.colors.surfaceVariant.copy(
                alpha = if (hovered && enabled) 0.85f else 0.55f
            ),
            seaGlassTone = seaGlassPalette(
                if (hovered && enabled) SeaGlassRole.Secondary else SeaGlassRole.Neutral
            ),
            seaGlassStyle = seaGlassStyle(SeaGlassPreset.Subtle),
            shape = SeaGlassShape.Rounded
        )
    } else {
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                GlassTheme.colors.surfaceVariant.copy(
                    alpha = if (hovered && enabled) 0.85f else 0.55f
                )
            )
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(backgroundModifier)
            .alpha(if (enabled) 1f else 0.5f)
            .hoverable(interactionSource = interaction, enabled = enabled)
            .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = { content() }
    )
}
