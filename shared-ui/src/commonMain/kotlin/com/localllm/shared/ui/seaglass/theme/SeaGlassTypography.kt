package com.localllm.shared.ui.seaglass.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.localllm.shared.ui.OffconFonts

/**
 * M3E-inspired Sea Glass typography scale using local bundled Pretendard & JetBrains Mono.
 * Every scale level provides a standard style and a tightened-tracking, heavier-weight
 * `*Emphasized` counterpart with identical font size and line height for active/metric states.
 */
@Immutable
data class SeaGlassTypography(
    val display: TextStyle,
    val displayEmphasized: TextStyle,
    val headline: TextStyle,
    val headlineEmphasized: TextStyle,
    val title: TextStyle,
    val titleEmphasized: TextStyle,
    val body: TextStyle,
    val bodyEmphasized: TextStyle,
    val label: TextStyle,
    val labelEmphasized: TextStyle,
    val caption: TextStyle,
    val captionEmphasized: TextStyle,
    val mono: TextStyle
)

fun defaultSeaGlassTypography(
    sans: FontFamily = OffconFonts.sans,
    monoFamily: FontFamily = OffconFonts.mono
): SeaGlassTypography = SeaGlassTypography(
    display = TextStyle(
        fontFamily = sans,
        fontSize = 52.sp,
        lineHeight = 58.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.5).sp
    ),
    displayEmphasized = TextStyle(
        fontFamily = sans,
        fontSize = 52.sp,
        lineHeight = 58.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-1.1).sp
    ),
    headline = TextStyle(
        fontFamily = sans,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.2).sp
    ),
    headlineEmphasized = TextStyle(
        fontFamily = sans,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.6).sp
    ),
    title = TextStyle(
        fontFamily = sans,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.sp
    ),
    titleEmphasized = TextStyle(
        fontFamily = sans,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.35).sp
    ),
    body = TextStyle(
        fontFamily = sans,
        fontSize = 16.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp
    ),
    bodyEmphasized = TextStyle(
        fontFamily = sans,
        fontSize = 16.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp
    ),
    label = TextStyle(
        fontFamily = sans,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.1.sp
    ),
    labelEmphasized = TextStyle(
        fontFamily = sans,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp
    ),
    caption = TextStyle(
        fontFamily = sans,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.15.sp
    ),
    captionEmphasized = TextStyle(
        fontFamily = sans,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.15).sp
    ),
    mono = TextStyle(
        fontFamily = monoFamily,
        fontSize = 13.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp
    )
)
