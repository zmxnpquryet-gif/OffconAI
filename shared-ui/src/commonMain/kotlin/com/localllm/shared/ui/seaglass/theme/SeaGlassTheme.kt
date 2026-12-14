package com.localllm.shared.ui.seaglass.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle

val LocalSeaGlassColors = staticCompositionLocalOf { lightSeaGlassColorScheme() }
val LocalSeaGlassTypography = staticCompositionLocalOf { defaultSeaGlassTypography() }
val LocalSeaGlassContentColor = compositionLocalOf { Color(0xFF1E2629) }
val LocalSeaGlassTextStyle = compositionLocalOf { defaultSeaGlassTypography().body }
val LocalSeaGlassSeedPalette = compositionLocalOf { SeaGlassPaletteKey.COBALT }
val LocalSeaGlassGrainOpacity = compositionLocalOf { 0.28f }
val LocalSeaGlassTumble = compositionLocalOf { 0.008f }
val LocalSeaGlassMotionScale = compositionLocalOf { 1f }

object SeaGlassTheme {
    val colors: SeaGlassColorScheme
        @Composable
        @ReadOnlyComposable
        get() = LocalSeaGlassColors.current

    val typography: SeaGlassTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalSeaGlassTypography.current

    val seedPalette: SeaGlassPaletteKey
        @Composable
        @ReadOnlyComposable
        get() = LocalSeaGlassSeedPalette.current

    val seedTone: SeaGlassTone
        @Composable
        @ReadOnlyComposable
        get() = LocalSeaGlassColors.current.tone(LocalSeaGlassSeedPalette.current)

    val grainOpacity: Float
        @Composable
        @ReadOnlyComposable
        get() = LocalSeaGlassGrainOpacity.current

    val tumble: Float
        @Composable
        @ReadOnlyComposable
        get() = LocalSeaGlassTumble.current

    val motionScale: Float
        @Composable
        @ReadOnlyComposable
        get() = LocalSeaGlassMotionScale.current
}

@Composable
fun SeaGlassTheme(
    colorScheme: SeaGlassColorScheme = lightSeaGlassColorScheme(),
    typography: SeaGlassTypography = defaultSeaGlassTypography(),
    seedPalette: SeaGlassPaletteKey = SeaGlassPaletteKey.COBALT,
    grainOpacity: Float = 0.28f,
    tumble: Float = 0.008f,
    motionScale: Float = 1f,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(
        LocalSeaGlassColors provides colorScheme,
        LocalSeaGlassTypography provides typography,
        LocalSeaGlassContentColor provides colorScheme.inkPrimary,
        LocalSeaGlassTextStyle provides typography.body,
        LocalSeaGlassSeedPalette provides seedPalette,
        LocalSeaGlassGrainOpacity provides grainOpacity.coerceIn(0f, 0.45f),
        LocalSeaGlassTumble provides tumble.coerceIn(0f, 0.03f),
        LocalSeaGlassMotionScale provides motionScale.coerceIn(0.15f, 2f),
        content = content
    )
}
