package com.localllm.shared.ui.seaglass.material

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Optical surface parameters for [Modifier.seaGlass].
 *
 * - [elevation]: controls shadow offset and downward [castTint] light-pool spread.
 * - [grainOpacity]: optional override for frosted grain alpha; null uses `LocalSeaGlassGrainOpacity`.
 * - [rimStrength]: scales the inner curved specular highlight thickness/luminosity.
 * - [castScale]: scales the downward transmitted color pool size & intensity.
 * - [enablePressDeform]: enables Layer 5 Jelly Press squash/sink physics.
 * - [emphasizedFill]: boosts internal highlight luminosity for selected/active elements.
 */
@Immutable
data class SeaGlassStyle(
    val elevation: Dp = 8.dp,
    val grainOpacity: Float? = null,
    val rimStrength: Float = 1f,
    val castScale: Float = 1f,
    val enablePressDeform: Boolean = true,
    val emphasizedFill: Boolean = false,
    val densityBandStrength: Float = 1f
)

object SeaGlassStyles {
    val Pill = SeaGlassStyle(
        elevation = 8.dp,
        rimStrength = 1f,
        castScale = 1f
    )

    val Hero = SeaGlassStyle(
        elevation = 11.dp,
        rimStrength = 1.15f,
        castScale = 1.15f,
        emphasizedFill = true
    )

    val Card = SeaGlassStyle(
        elevation = 9.dp,
        rimStrength = 0.88f,
        castScale = 0.82f,
        enablePressDeform = false,
        densityBandStrength = 0.35f
    )

    val Subtle = SeaGlassStyle(
        elevation = 4.dp,
        rimStrength = 0.72f,
        castScale = 0.65f,
        densityBandStrength = 0.35f
    )

    val Floating = SeaGlassStyle(
        elevation = 10.dp,
        rimStrength = 1.05f,
        castScale = 1.05f
    )

    val Chip = SeaGlassStyle(
        elevation = 6.dp,
        rimStrength = 0.90f,
        castScale = 0.85f
    )

    val Track = SeaGlassStyle(
        elevation = 5.dp,
        rimStrength = 0.85f,
        castScale = 0.72f,
        enablePressDeform = false,
        densityBandStrength = 0.42f
    )

    val Pebble = SeaGlassStyle(
        elevation = 9.dp,
        rimStrength = 1.15f,
        castScale = 1.10f
    )

    /** Restrained workstation-scale optical preset for OffconAI Desktop controls. */
    val DesktopControl = SeaGlassStyle(
        elevation = 4.dp,
        grainOpacity = 0.14f,
        rimStrength = 0.78f,
        castScale = 0.55f,
        densityBandStrength = 0.38f
    )
}
