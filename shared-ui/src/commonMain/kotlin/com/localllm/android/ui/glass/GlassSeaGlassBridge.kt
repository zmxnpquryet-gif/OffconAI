package com.localllm.android.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.mttmcknn.seaglass.SeaGlassPalette
import dev.mttmcknn.seaglass.SeaGlassShape
import dev.mttmcknn.seaglass.SeaGlassStyle
import dev.mttmcknn.seaglass.seaGlass

/** True when the user selects `"seaglass"` as the active theme palette. */
val LocalSeaGlassMode = staticCompositionLocalOf { false }

/** Semantic pigment roles for the vendored Sea Glass material. */
enum class SeaGlassRole {
    Primary,
    Secondary,
    Tertiary,
    Neutral,
    Error
}

/** OffconAI-tuned optical recipes built on the Sea Glass library presets. */
enum class SeaGlassPreset {
    Pill,
    Hero,
    Card,
    Subtle,
    Chip,
    Track,
    Pebble,
    DesktopControl
}

/** Build a Sea Glass palette from an opaque body pigment and its foreground ink. */
fun glassPalette(body: Color, ink: Color): SeaGlassPalette = SeaGlassPalette(
    body = body,
    edge = lerp(body, Color.White, 0.35f),
    ink = ink
)

/** Resolve the active GlassTheme colors into a Sea Glass palette. */
fun seaGlassPaletteFor(colors: GlassColors, role: SeaGlassRole): SeaGlassPalette = when (role) {
    SeaGlassRole.Primary -> glassPalette(colors.primaryContainer, colors.onPrimaryContainer)
    SeaGlassRole.Secondary -> glassPalette(colors.secondaryContainer, colors.onSecondaryContainer)
    SeaGlassRole.Tertiary -> glassPalette(colors.tertiaryContainer, colors.onTertiaryContainer)
    SeaGlassRole.Neutral -> glassPalette(colors.surface, colors.onSurface)
    SeaGlassRole.Error -> glassPalette(colors.errorContainer, colors.onErrorContainer)
}

@Composable
fun seaGlassPalette(role: SeaGlassRole = SeaGlassRole.Neutral): SeaGlassPalette =
    seaGlassPaletteFor(GlassTheme.colors, role)

/**
 * Map the old OffconAI optical presets onto the library's immutable recipes.
 * Lengths are dp; the upstream renderer clamps each value to its documented range.
 */
fun seaGlassStyle(preset: SeaGlassPreset): SeaGlassStyle = when (preset) {
    SeaGlassPreset.Pill -> SeaGlassStyle.Reference
    SeaGlassPreset.Hero -> SeaGlassStyle.Tumbled.copy(elevation = 10.dp, thickness = 8.dp)
    SeaGlassPreset.Card -> SeaGlassStyle.Reference.copy(
        frost = 0.62f,
        grain = 0.30f,
        tumble = 0.020f,
        thickness = 5.dp,
        bulge = 0.55f,
        elevation = 8.dp,
        transmission = 0.52f
    )
    SeaGlassPreset.Subtle -> SeaGlassStyle.Quiet
    SeaGlassPreset.Chip -> SeaGlassStyle.Reference.copy(
        frost = 0.58f,
        grain = 0.36f,
        tumble = 0.018f,
        thickness = 4.dp,
        elevation = 5.dp
    )
    SeaGlassPreset.Track -> SeaGlassStyle.Quiet.copy(
        grain = 0.18f,
        tumble = 0.008f,
        thickness = 2.dp,
        elevation = 2.dp,
        transmission = 0.70f
    )
    SeaGlassPreset.Pebble -> SeaGlassStyle.Tumbled
    SeaGlassPreset.DesktopControl -> SeaGlassStyle.Quiet.copy(
        frost = 0.40f,
        grain = 0.20f,
        tumble = 0.010f,
        thickness = 3.dp,
        bulge = 0.40f,
        elevation = 4.dp,
        transmission = 0.62f
    )
}

/**
 * Applies the Sea Glass library material while [LocalSeaGlassMode] is active,
 * otherwise falls back to the caller's standard crisp background + hairline border.
 */
@Composable
fun Modifier.adaptiveGlassSurface(
    cornerRadius: Dp,
    fallbackBackground: Color,
    fallbackBorderColor: Color? = null,
    seaGlassTone: SeaGlassPalette = seaGlassPalette(SeaGlassRole.Neutral),
    seaGlassStyle: SeaGlassStyle = seaGlassStyle(SeaGlassPreset.DesktopControl),
    shape: SeaGlassShape = if (cornerRadius >= 999.dp) SeaGlassShape.Capsule else SeaGlassShape.Rounded
): Modifier {
    return if (LocalSeaGlassMode.current) {
        this.seaGlass(style = seaGlassStyle, palette = seaGlassTone, shape = shape)
    } else {
        val crispShape = RoundedCornerShape(cornerRadius)
        this
            .clip(crispShape)
            .background(fallbackBackground)
            .then(
                if (fallbackBorderColor != null) {
                    Modifier.border(1.dp, fallbackBorderColor, crispShape)
                } else {
                    Modifier
                }
            )
    }
}
