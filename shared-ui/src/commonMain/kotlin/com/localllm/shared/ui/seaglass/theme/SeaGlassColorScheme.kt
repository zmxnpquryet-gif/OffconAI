package com.localllm.shared.ui.seaglass.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** Seven chromatic Sea Glass roles extracted from the design specification. */
enum class SeaGlassPaletteKey {
    SEAFOAM,
    AQUA,
    COBALT,
    LILAC,
    CORAL,
    AMBER,
    FROST
}

/**
 * Five optical color roles per Sea Glass tone:
 * - [fill]: matte frosted mineral glass body
 * - [hi]: lifted internal selection highlight
 * - [glow]: luminous downward rim and bottom edge transmission
 * - [ink]: deep same-hue ink for WCAG AA/AAA text & vector icons
 * - [castTint]: colored caustic light pool transmitted onto the surface below
 */
@Immutable
data class SeaGlassTone(
    val fill: Color,
    val hi: Color,
    val glow: Color,
    val ink: Color,
    val castTint: Color
)

@Immutable
data class SeaGlassColorScheme(
    val isDark: Boolean,
    val paper: Color,
    val inkPrimary: Color,
    val inkMuted: Color,
    val dropShadow: Color,
    val seafoam: SeaGlassTone,
    val aqua: SeaGlassTone,
    val cobalt: SeaGlassTone,
    val lilac: SeaGlassTone,
    val coral: SeaGlassTone,
    val amber: SeaGlassTone,
    val frost: SeaGlassTone
) {
    fun tone(key: SeaGlassPaletteKey): SeaGlassTone = when (key) {
        SeaGlassPaletteKey.SEAFOAM -> seafoam
        SeaGlassPaletteKey.AQUA -> aqua
        SeaGlassPaletteKey.COBALT -> cobalt
        SeaGlassPaletteKey.LILAC -> lilac
        SeaGlassPaletteKey.CORAL -> coral
        SeaGlassPaletteKey.AMBER -> amber
        SeaGlassPaletteKey.FROST -> frost
    }

    val allSwatches: List<Pair<SeaGlassPaletteKey, SeaGlassTone>>
        get() = listOf(
            SeaGlassPaletteKey.SEAFOAM to seafoam,
            SeaGlassPaletteKey.AQUA to aqua,
            SeaGlassPaletteKey.COBALT to cobalt,
            SeaGlassPaletteKey.LILAC to lilac,
            SeaGlassPaletteKey.CORAL to coral,
            SeaGlassPaletteKey.AMBER to amber,
            SeaGlassPaletteKey.FROST to frost
        )

    val chromaticSwatches: List<Pair<SeaGlassPaletteKey, SeaGlassTone>>
        get() = allSwatches.filter { it.first != SeaGlassPaletteKey.FROST }
}

fun lightSeaGlassColorScheme(): SeaGlassColorScheme = SeaGlassColorScheme(
    isDark = false,
    paper = Color(0xFFF7F8F3),
    inkPrimary = Color(0xFF1E2629),
    inkMuted = Color(0xFF5A666B),
    dropShadow = Color(0x2B162228),
    seafoam = SeaGlassTone(
        fill = Color(0xFFBCDCCC),
        hi = Color(0xFFE3F5EC),
        glow = Color(0xFFD6F1E6),
        ink = Color(0xFF23493B),
        castTint = Color(0xFF98CBB4)
    ),
    aqua = SeaGlassTone(
        fill = Color(0xFFB6D5D8),
        hi = Color(0xFFE4F6FA),
        glow = Color(0xFFD1EFFE),
        ink = Color(0xFF1F495E),
        castTint = Color(0xFF95C5CC)
    ),
    cobalt = SeaGlassTone(
        fill = Color(0xFFA6BAD9),
        hi = Color(0xFFDFE9F8),
        glow = Color(0xFFC4D5EE),
        ink = Color(0xFF203B60),
        castTint = Color(0xFF89A6D0)
    ),
    lilac = SeaGlassTone(
        fill = Color(0xFFDBBDE2),
        hi = Color(0xFFF4E6F8),
        glow = Color(0xFFEDD4F3),
        ink = Color(0xFF56325D),
        castTint = Color(0xFFC69AD2)
    ),
    coral = SeaGlassTone(
        fill = Color(0xFFE2B1AA),
        hi = Color(0xFFFAE4E1),
        glow = Color(0xFFFED6D1),
        ink = Color(0xFF6D342D),
        castTint = Color(0xFFD4948B)
    ),
    amber = SeaGlassTone(
        fill = Color(0xFFE6C89E),
        hi = Color(0xFFFBF0DF),
        glow = Color(0xFFF5DEC0),
        ink = Color(0xFF614114),
        castTint = Color(0xFFD7B17D)
    ),
    frost = SeaGlassTone(
        fill = Color(0xFFE2E4E0),
        hi = Color(0xFFF6F7F5),
        glow = Color(0xFFF3F5F2),
        ink = Color(0xFF2B3235),
        castTint = Color(0xFFC5C9C4)
    )
)

fun darkSeaGlassColorScheme(): SeaGlassColorScheme = SeaGlassColorScheme(
    isDark = true,
    paper = Color(0xFF111619),
    inkPrimary = Color(0xFFECF1F0),
    inkMuted = Color(0xFF99A7AB),
    dropShadow = Color(0x6605080A),
    seafoam = SeaGlassTone(
        fill = Color(0xFF253D36),
        hi = Color(0xFF34564C),
        glow = Color(0xFF62A88E),
        ink = Color(0xFFD3F0E3),
        castTint = Color(0xFF1F473B)
    ),
    aqua = SeaGlassTone(
        fill = Color(0xFF213B42),
        hi = Color(0xFF2F535D),
        glow = Color(0xFF63A6BA),
        ink = Color(0xFFD2F0F8),
        castTint = Color(0xFF1B444E)
    ),
    cobalt = SeaGlassTone(
        fill = Color(0xFF25324B),
        hi = Color(0xFF34486A),
        glow = Color(0xFF6D8FC4),
        ink = Color(0xFFDCE8FA),
        castTint = Color(0xFF1D2F4F)
    ),
    lilac = SeaGlassTone(
        fill = Color(0xFF3A2942),
        hi = Color(0xFF50395B),
        glow = Color(0xFFA778BA),
        ink = Color(0xFFF1E2F6),
        castTint = Color(0xFF3B2447)
    ),
    coral = SeaGlassTone(
        fill = Color(0xFF472C2A),
        hi = Color(0xFF603C39),
        glow = Color(0xFFC27F77),
        ink = Color(0xFFFBE1DD),
        castTint = Color(0xFF4B2825)
    ),
    amber = SeaGlassTone(
        fill = Color(0xFF423421),
        hi = Color(0xFF5B472E),
        glow = Color(0xFFBE965F),
        ink = Color(0xFFF9EBD7),
        castTint = Color(0xFF47351B)
    ),
    frost = SeaGlassTone(
        fill = Color(0xFF22282B),
        hi = Color(0xFF30383C),
        glow = Color(0xFF7B878C),
        ink = Color(0xFFE7ECEB),
        castTint = Color(0xFF1A2124)
    )
)
