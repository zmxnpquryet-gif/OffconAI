package com.localllm.shared.ui.seaglass.material

import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.localllm.shared.ui.seaglass.theme.LocalSeaGlassContentColor
import com.localllm.shared.ui.seaglass.theme.LocalSeaGlassTextStyle
import com.localllm.shared.ui.seaglass.theme.SeaGlassTheme
import com.localllm.shared.ui.seaglass.theme.SeaGlassTone

/**
 * Pure Box-based frosted Sea Glass container replacing Material Surface.
 * Provides [LocalSeaGlassContentColor] from [palette.ink] so nested text and icons stay WCAG AA/AAA.
 */
@Composable
fun SeaGlassSurface(
    modifier: Modifier = Modifier,
    palette: SeaGlassTone = SeaGlassTheme.colors.frost,
    shape: Shape = RoundedCornerShape(999.dp),
    style: SeaGlassStyle = SeaGlassStyles.Pill,
    interactionSource: InteractionSource? = null,
    contentColor: Color = palette.ink,
    contentAlignment: Alignment = Alignment.TopStart,
    grainSeed: Int = 1337,
    content: @Composable BoxScope.() -> Unit
) {
    CompositionLocalProvider(LocalSeaGlassContentColor provides contentColor) {
        Box(
            modifier = modifier.seaGlass(
                palette = palette,
                shape = shape,
                style = style,
                interactionSource = interactionSource,
                grainSeed = grainSeed
            ),
            contentAlignment = contentAlignment,
            content = content
        )
    }
}

/**
 * Pure Foundation [BasicText] wrapper inheriting [LocalSeaGlassContentColor] and [LocalSeaGlassTextStyle].
 */
@Composable
fun SeaGlassText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalSeaGlassTextStyle.current,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip
) {
    val resolvedColor = if (color == Color.Unspecified) LocalSeaGlassContentColor.current else color
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(
            color = resolvedColor,
            fontSize = if (fontSize != TextUnit.Unspecified) fontSize else style.fontSize,
            fontWeight = fontWeight ?: style.fontWeight,
            fontFamily = fontFamily ?: style.fontFamily,
            lineHeight = if (lineHeight != TextUnit.Unspecified) lineHeight else style.lineHeight,
            letterSpacing = if (letterSpacing != TextUnit.Unspecified) letterSpacing else style.letterSpacing,
            textAlign = textAlign ?: style.textAlign
        ),
        maxLines = maxLines,
        overflow = overflow
    )
}
