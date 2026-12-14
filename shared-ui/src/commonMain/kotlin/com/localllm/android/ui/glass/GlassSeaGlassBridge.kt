package com.localllm.android.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.localllm.shared.ui.seaglass.material.SeaGlassStyle
import com.localllm.shared.ui.seaglass.material.SeaGlassStyles
import com.localllm.shared.ui.seaglass.material.seaGlass
import com.localllm.shared.ui.seaglass.shapes.MorphingRoundedCornerShape
import com.localllm.shared.ui.seaglass.theme.SeaGlassTheme
import com.localllm.shared.ui.seaglass.theme.SeaGlassTone
import com.localllm.shared.ui.seaglass.theme.darkSeaGlassColorScheme
import com.localllm.shared.ui.seaglass.theme.lightSeaGlassColorScheme

/** True when the user selects `"seaglass"` as the active theme palette. */
val LocalSeaGlassMode = staticCompositionLocalOf { false }

internal fun seaGlassCompatColors(dark: Boolean): GlassColors {
    val sg = if (dark) darkSeaGlassColorScheme() else lightSeaGlassColorScheme()
    return if (dark) {
        GlassColors(
            background = sg.paper,
            onBackground = sg.inkPrimary,
            surface = sg.frost.fill,
            onSurface = sg.inkPrimary,
            surfaceVariant = sg.frost.hi,
            onSurfaceVariant = sg.inkMuted,
            primary = sg.cobalt.glow,
            onPrimary = sg.paper,
            primaryContainer = sg.cobalt.fill,
            onPrimaryContainer = sg.cobalt.ink,
            secondary = sg.seafoam.fill,
            onSecondary = sg.seafoam.ink,
            secondaryContainer = sg.aqua.fill,
            onSecondaryContainer = sg.aqua.ink,
            tertiary = sg.seafoam.glow,
            outline = Color(0xFF313B40),
            error = Color(0xFFF1998E),
            errorContainer = sg.coral.fill,
            onErrorContainer = sg.coral.ink,
            tertiaryContainer = sg.seafoam.fill,
            onTertiaryContainer = sg.seafoam.ink
        )
    } else {
        GlassColors(
            background = sg.paper,
            onBackground = sg.inkPrimary,
            surface = sg.frost.hi,
            onSurface = sg.inkPrimary,
            surfaceVariant = sg.frost.fill,
            onSurfaceVariant = sg.inkMuted,
            primary = sg.cobalt.ink,
            onPrimary = Color(0xFFF6F9FD),
            primaryContainer = sg.cobalt.fill,
            onPrimaryContainer = sg.cobalt.ink,
            secondary = sg.seafoam.fill,
            onSecondary = sg.seafoam.ink,
            secondaryContainer = sg.aqua.fill,
            onSecondaryContainer = sg.aqua.ink,
            tertiary = sg.seafoam.ink,
            outline = Color(0xFFD2D7D2),
            error = sg.coral.ink,
            errorContainer = sg.coral.fill,
            onErrorContainer = sg.coral.ink,
            tertiaryContainer = sg.seafoam.fill,
            onTertiaryContainer = sg.seafoam.ink
        )
    }
}

/**
 * Applies restrained Sea Glass optical surface when [LocalSeaGlassMode] is active,
 * otherwise falls back to the caller's standard crisp background + hairline border.
 */
@Composable
fun Modifier.adaptiveGlassSurface(
    cornerRadius: Dp,
    fallbackBackground: Color,
    fallbackBorderColor: Color? = null,
    seaGlassTone: SeaGlassTone = SeaGlassTheme.colors.frost,
    seaGlassStyle: SeaGlassStyle = SeaGlassStyles.DesktopControl,
    interactionSource: InteractionSource? = null
): Modifier {
    return if (LocalSeaGlassMode.current) {
        val shape: Shape = MorphingRoundedCornerShape(cornerRadius, tumble = 0.004f)
        this.seaGlass(
            palette = seaGlassTone,
            shape = shape,
            style = seaGlassStyle,
            interactionSource = interactionSource
        )
    } else {
        val shape = RoundedCornerShape(cornerRadius)
        this
            .clip(shape)
            .background(fallbackBackground)
            .then(
                if (fallbackBorderColor != null) Modifier.border(1.dp, fallbackBorderColor, shape)
                else Modifier
            )
    }
}
