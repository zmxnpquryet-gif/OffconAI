package com.localllm.shared.ui.seaglass.sheet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.localllm.shared.core.SharedI18n
import com.localllm.shared.core.SharedTextKey
import dev.mttmcknn.seaglass.SeaGlassButton
import dev.mttmcknn.seaglass.SeaGlassPalette
import dev.mttmcknn.seaglass.SeaGlassShape
import dev.mttmcknn.seaglass.SeaGlassStyle
import dev.mttmcknn.seaglass.SeaGlassTheme

/**
 * Showcase for the vendored `dev.mttmcknn:sea-glass` library.
 *
 * Keeps full safe-area insets for edge-to-edge Android screens, adapts pigments
 * between sunlit pastel (light) and smoked sea glass (dark), and frames all
 * preview text inside bounded corners so content never clips.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SeaGlassDesignSheetScreen(
    modifier: Modifier = Modifier,
    initialDark: Boolean = false,
    animated: Boolean = true,
    onBack: (() -> Unit)? = null
) {
    var dark by remember(initialDark) { mutableStateOf(initialDark) }
    var paletteIndex by remember { mutableStateOf(0) }
    var style by remember { mutableStateOf(SeaGlassStyle.Reference) }
    var shape by remember { mutableStateOf(SeaGlassShape.Rounded) }

    val activeOption = SheetPalettes[paletteIndex]
    val palette = activeOption.resolve(dark)
    val page = if (dark) Color(0xFF0E1417) else Color(0xFFF7F8F3)
    val ink = if (dark) Color(0xFFE8EFEC) else Color(0xFF1E2629)

    SeaGlassTheme(style = style, palette = palette, shape = shape) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(page)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier.widthIn(max = 1180.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    DesignSheetHeader(
                        dark = dark,
                        palette = palette,
                        onBack = onBack,
                        onToggleDark = { dark = !dark }
                    )

                    SectionLabel(SharedI18n.get(SharedTextKey.DESIGN_SHEET_PALETTES), ink)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SheetPalettes.forEachIndexed { index, option ->
                            PaletteButton(
                                label = option.name,
                                target = option.resolve(dark),
                                selected = paletteIndex == index,
                                seed = 20 + index * 7,
                                onClick = { paletteIndex = index }
                            )
                        }
                    }

                    SectionLabel(SharedI18n.get(SharedTextKey.DESIGN_SHEET_STYLES), ink)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StyleButton("Reference", SeaGlassStyle.Reference.copy(seed = 42), style == SeaGlassStyle.Reference, palette) {
                            style = SeaGlassStyle.Reference
                        }
                        StyleButton("Tumbled", SeaGlassStyle.Tumbled.copy(seed = 53), style == SeaGlassStyle.Tumbled, palette) {
                            style = SeaGlassStyle.Tumbled
                        }
                        StyleButton("Quiet", SeaGlassStyle.Quiet.copy(seed = 64), style == SeaGlassStyle.Quiet, palette) {
                            style = SeaGlassStyle.Quiet
                        }
                    }

                    SectionLabel(SharedI18n.get(SharedTextKey.DESIGN_SHEET_SHAPES), ink)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ShapeButton("Rounded", SeaGlassShape.Rounded, shape == SeaGlassShape.Rounded, palette, seed = 71) {
                            shape = SeaGlassShape.Rounded
                        }
                        ShapeButton("Capsule", SeaGlassShape.Capsule, shape == SeaGlassShape.Capsule, palette, seed = 82) {
                            shape = SeaGlassShape.Capsule
                        }
                        ShapeButton("Disc", SeaGlassShape.Disc, shape == SeaGlassShape.Disc, palette, seed = 93) {
                            shape = SeaGlassShape.Disc
                        }
                    }

                    SectionLabel(SharedI18n.get(SharedTextKey.DESIGN_SHEET_PLAYGROUND), ink)
                    PlaygroundCard(
                        dark = dark,
                        style = style,
                        shape = shape,
                        palette = palette,
                        paletteName = activeOption.name,
                        onNextPalette = { paletteIndex = (paletteIndex + 1) % SheetPalettes.size },
                        onNextShape = { shape = nextShape(shape) }
                    )

                    SectionLabel(SharedI18n.get(SharedTextKey.DESIGN_SHEET_NESTED), ink)
                    NestedShowcaseRow(
                        dark = dark,
                        onSelectMint = { paletteIndex = 4 }
                    )

                    Spacer(modifier = Modifier.size(12.dp))
                }
            }
        }
    }
}

@Composable
private fun PaletteButton(
    label: String,
    target: SeaGlassPalette,
    selected: Boolean,
    seed: Int,
    onClick: () -> Unit
) {
    SeaGlassButton(
        onClick = onClick,
        style = (if (selected) SeaGlassStyle.Tumbled else SeaGlassStyle.Reference).copy(seed = seed),
        palette = target,
        shape = SeaGlassShape.Capsule,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
    ) { SheetText(label, target.ink, weight = if (selected) FontWeight.SemiBold else FontWeight.Normal) }
}

@Composable
private fun StyleButton(
    label: String,
    target: SeaGlassStyle,
    selected: Boolean,
    palette: SeaGlassPalette,
    onClick: () -> Unit
) {
    SeaGlassButton(
        onClick = onClick,
        style = target,
        palette = palette,
        shape = SeaGlassShape.Capsule,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
    ) { SheetText(label, palette.ink, weight = if (selected) FontWeight.SemiBold else FontWeight.Normal) }
}

@Composable
private fun ShapeButton(
    label: String,
    target: SeaGlassShape,
    selected: Boolean,
    palette: SeaGlassPalette,
    seed: Int,
    onClick: () -> Unit
) {
    SeaGlassButton(
        onClick = onClick,
        style = (if (selected) SeaGlassStyle.Tumbled else SeaGlassStyle.Reference).copy(seed = seed),
        palette = palette,
        shape = target,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
    ) { SheetText(label, palette.ink, weight = if (selected) FontWeight.SemiBold else FontWeight.Normal) }
}

@Composable
private fun SectionLabel(text: String, color: Color) {
    SheetText(text, color, size = 15, weight = FontWeight.SemiBold)
}

private fun nextShape(shape: SeaGlassShape): SeaGlassShape = when (shape) {
    SeaGlassShape.Rounded -> SeaGlassShape.Capsule
    SeaGlassShape.Capsule -> SeaGlassShape.Disc
    SeaGlassShape.Disc -> SeaGlassShape.Rounded
}
