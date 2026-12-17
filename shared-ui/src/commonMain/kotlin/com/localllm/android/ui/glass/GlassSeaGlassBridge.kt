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
import androidx.compose.ui.graphics.luminance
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
    Warm,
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
fun glassPalette(body: Color, ink: Color): SeaGlassPalette {
    val edge = if (body.luminance() < 0.25f) {
        // Dark smoked sea glass uses a hue-matched luminous rim instead of harsh white.
        val chroma = maxOf(body.red, body.green, body.blue) - minOf(body.red, body.green, body.blue)
        val factor = if (chroma > 0.06f) 0.34f else 0.22f
        lerp(body, lerp(ink, Color.White, 0.15f), factor)
    } else {
        lerp(body, Color.White, 0.35f)
    }
    return SeaGlassPalette(body = body, edge = edge, ink = ink)
}

private val DarkAmberSeaGlass = SeaGlassPalette(
    body = Color(0xFF523B1E),
    edge = Color(0xFF9C7847),
    ink = Color(0xFFFFF3DC)
)

/** Resolve the active GlassTheme colors into a Sea Glass palette. */
fun seaGlassPaletteFor(colors: GlassColors, role: SeaGlassRole): SeaGlassPalette = when (role) {
    SeaGlassRole.Primary -> glassPalette(colors.primaryContainer, colors.onPrimaryContainer)
    SeaGlassRole.Secondary -> glassPalette(colors.secondaryContainer, colors.onSecondaryContainer)
    SeaGlassRole.Tertiary -> glassPalette(colors.tertiaryContainer, colors.onTertiaryContainer)
    SeaGlassRole.Warm -> if (colors.background.luminance() < 0.5f) DarkAmberSeaGlass else SeaGlassPalette.Amber
    SeaGlassRole.Neutral -> glassPalette(colors.surface, colors.onSurface)
    SeaGlassRole.Error -> glassPalette(colors.errorContainer, colors.onErrorContainer)
}

/** Cycle across the five coastal Sea Glass accent hues (Lagoon, Mint, Lilac, Amber, Rose). */
fun seaGlassAccentCycle(index: Int): SeaGlassRole = when (index.mod(5)) {
    0 -> SeaGlassRole.Primary
    1 -> SeaGlassRole.Secondary
    2 -> SeaGlassRole.Tertiary
    3 -> SeaGlassRole.Warm
    else -> SeaGlassRole.Error
}

@Composable
fun seaGlassPalette(role: SeaGlassRole = SeaGlassRole.Neutral): SeaGlassPalette =
    seaGlassPaletteFor(GlassTheme.colors, role)

/**
 * Map the old OffconAI optical presets onto the library's immutable recipes.
 * Lengths are dp; the upstream renderer clamps each value to its documented range.
 */
fun seaGlassStyle(preset: SeaGlassPreset): SeaGlassStyle = when (preset) {
    SeaGlassPreset.Pill -> SeaGlassStyle.Reference.copy(
        frost = 0.50f,
        grain = 0.30f,
        tumble = 0.014f,
        thickness = 4.5.dp,
        bulge = 0.52f,
        elevation = 5.dp,
        transmission = 0.56f
    )
    SeaGlassPreset.Hero -> SeaGlassStyle.Tumbled.copy(elevation = 10.dp, thickness = 8.dp)
    SeaGlassPreset.Card -> SeaGlassStyle.Quiet.copy(
        frost = 0.46f,
        grain = 0.20f,
        tumble = 0.008f,
        thickness = 4.dp,
        bulge = 0.40f,
        elevation = 5.dp,
        transmission = 0.46f,
        cornerRadius = 18.dp
    )
    SeaGlassPreset.Subtle -> SeaGlassStyle.Quiet.copy(
        tumble = 0.008f,
        elevation = 3.dp
    )
    SeaGlassPreset.Chip -> SeaGlassStyle.Quiet.copy(
        frost = 0.44f,
        grain = 0.22f,
        tumble = 0.009f,
        thickness = 3.dp,
        bulge = 0.42f,
        elevation = 3.dp,
        transmission = 0.54f,
        cornerRadius = 20.dp
    )
    SeaGlassPreset.Track -> SeaGlassStyle.Quiet.copy(
        grain = 0.18f,
        tumble = 0.006f,
        thickness = 2.dp,
        elevation = 2.dp,
        transmission = 0.60f
    )
    SeaGlassPreset.Pebble -> SeaGlassStyle.Tumbled
    SeaGlassPreset.DesktopControl -> SeaGlassStyle.Quiet.copy(
        frost = 0.40f,
        grain = 0.18f,
        tumble = 0.008f,
        thickness = 3.dp,
        bulge = 0.38f,
        elevation = 3.dp,
        transmission = 0.54f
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
        val resolvedStyle = if (shape == SeaGlassShape.Rounded) {
            seaGlassStyle.copy(cornerRadius = cornerRadius)
        } else {
            seaGlassStyle
        }
        this.seaGlass(style = resolvedStyle, palette = seaGlassTone, shape = shape)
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
