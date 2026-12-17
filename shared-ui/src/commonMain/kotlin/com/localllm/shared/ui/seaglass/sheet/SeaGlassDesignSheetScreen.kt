package com.localllm.shared.ui.seaglass.sheet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localllm.shared.core.SharedI18n
import com.localllm.shared.core.SharedTextKey
import com.localllm.shared.ui.OffconFonts
import dev.mttmcknn.seaglass.SeaGlassButton
import dev.mttmcknn.seaglass.SeaGlassPalette
import dev.mttmcknn.seaglass.SeaGlassShape
import dev.mttmcknn.seaglass.SeaGlassStyle
import dev.mttmcknn.seaglass.SeaGlassSurface
import dev.mttmcknn.seaglass.SeaGlassTheme

/**
 * Showcase for the vendored `dev.mttmcknn:sea-glass` library.
 *
 * The library exposes the optical material, two component wrappers, and an
 * inheritable theme. This sheet makes the material, palettes, recipes, shapes,
 * and nested themes inspectable without adding a second components layer.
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
    var palette by remember { mutableStateOf(SeaGlassPalette.Lagoon) }
    var style by remember { mutableStateOf(SeaGlassStyle.Reference) }
    var shape by remember { mutableStateOf(SeaGlassShape.Rounded) }

    val page = if (dark) Color(0xFF101619) else Color(0xFFF7F8F3)
    val ink = if (dark) Color(0xFFE8EFEC) else Color(0xFF1E2629)

    SeaGlassTheme(style = style, palette = palette, shape = shape) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(page)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 1180.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Header(
                    dark = dark,
                    palette = palette,
                    onBack = onBack,
                    onToggleDark = { dark = !dark }
                )
                SectionLabel(SharedI18n.get(SharedTextKey.DESIGN_SHEET_PALETTES), ink)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PaletteButton("Lagoon", SeaGlassPalette.Lagoon, palette == SeaGlassPalette.Lagoon) {
                        palette = SeaGlassPalette.Lagoon
                    }
                    PaletteButton("Lilac", SeaGlassPalette.Lilac, palette == SeaGlassPalette.Lilac) {
                        palette = SeaGlassPalette.Lilac
                    }
                    PaletteButton("Rose", SeaGlassPalette.Rose, palette == SeaGlassPalette.Rose) {
                        palette = SeaGlassPalette.Rose
                    }
                    PaletteButton("Amber", SeaGlassPalette.Amber, palette == SeaGlassPalette.Amber) {
                        palette = SeaGlassPalette.Amber
                    }
                    PaletteButton("Mint", SeaGlassPalette.Mint, palette == SeaGlassPalette.Mint) {
                        palette = SeaGlassPalette.Mint
                    }
                }

                SectionLabel(SharedI18n.get(SharedTextKey.DESIGN_SHEET_STYLES), ink)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StyleButton("Reference", SeaGlassStyle.Reference, style == SeaGlassStyle.Reference, palette) {
                        style = SeaGlassStyle.Reference
                    }
                    StyleButton("Tumbled", SeaGlassStyle.Tumbled, style == SeaGlassStyle.Tumbled, palette) {
                        style = SeaGlassStyle.Tumbled
                    }
                    StyleButton("Quiet", SeaGlassStyle.Quiet, style == SeaGlassStyle.Quiet, palette) {
                        style = SeaGlassStyle.Quiet
                    }
                }

                SectionLabel(SharedI18n.get(SharedTextKey.DESIGN_SHEET_SHAPES), ink)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ShapeButton("Rounded", SeaGlassShape.Rounded, shape == SeaGlassShape.Rounded, palette) {
                        shape = SeaGlassShape.Rounded
                    }
                    ShapeButton("Capsule", SeaGlassShape.Capsule, shape == SeaGlassShape.Capsule, palette) {
                        shape = SeaGlassShape.Capsule
                    }
                    ShapeButton("Disc", SeaGlassShape.Disc, shape == SeaGlassShape.Disc, palette) {
                        shape = SeaGlassShape.Disc
                    }
                }

                SectionLabel(SharedI18n.get(SharedTextKey.DESIGN_SHEET_PLAYGROUND), ink)
                SeaGlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    style = style,
                    palette = palette,
                    shape = shape
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        SheetText(
                            "${style.named()} · ${shape.name} · ${palette.named()}",
                            palette.ink,
                            size = 18,
                            weight = FontWeight.SemiBold
                        )
                        SheetText(
                            "Modifier.seaGlass writes the material behind normal Compose content. " +
                                "The component wrappers add focus outlines, button semantics, and the palette ink.",
                            palette.ink.copy(alpha = 0.72f)
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SeaGlassButton(
                                onClick = { palette = nextPalette(palette) },
                                style = style,
                                palette = palette,
                                shape = shape,
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
                            ) { SheetText("SeaGlassButton", palette.ink) }
                            SeaGlassButton(
                                onClick = { shape = nextShape(shape) },
                                style = style,
                                palette = palette,
                                shape = shape,
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
                            ) { SheetText("Next shape", palette.ink) }
                        }
                    }
                }

                SectionLabel(SharedI18n.get(SharedTextKey.DESIGN_SHEET_NESTED), ink)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    SeaGlassTheme(style = SeaGlassStyle.Tumbled, palette = SeaGlassPalette.Mint) {
                        SeaGlassButton(
                            onClick = { palette = SeaGlassPalette.Mint },
                            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 14.dp)
                        ) { SheetText("Nested Mint / Tumbled", SeaGlassPalette.Mint.ink) }
                    }
                    SeaGlassTheme(style = SeaGlassStyle.Quiet, palette = SeaGlassPalette.Rose) {
                        SeaGlassSurface(modifier = Modifier.size(160.dp, 80.dp)) {
                            SheetText("Nested Rose / Quiet", SeaGlassPalette.Rose.ink)
                        }
                    }
                    Box(modifier = Modifier.size(160.dp, 80.dp)) {
                        SeaGlassSurface(
                            modifier = Modifier.fillMaxSize(),
                            style = SeaGlassStyle.Reference,
                            palette = SeaGlassPalette.Amber,
                            shape = SeaGlassShape.Disc
                        ) {
                            SheetText("Disc", SeaGlassPalette.Amber.ink)
                        }
                    }
                }
                Spacer(modifier = Modifier.size(8.dp))
            }
        }
    }
}

@Composable
private fun Header(
    dark: Boolean,
    palette: SeaGlassPalette,
    onBack: (() -> Unit)?,
    onToggleDark: () -> Unit
) {
    SeaGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        style = SeaGlassStyle.Quiet,
        palette = palette,
        shape = SeaGlassShape.Rounded
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                SeaGlassButton(
                    onClick = onBack,
                    style = SeaGlassStyle.Quiet,
                    palette = palette,
                    shape = SeaGlassShape.Capsule,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) { SheetText(SharedI18n.get(SharedTextKey.DESIGN_SHEET_BACK), palette.ink) }
            }
            Column(modifier = Modifier.weight(1f)) {
                SheetText(
                    SharedI18n.get(SharedTextKey.DESIGN_SHEET_TITLE),
                    palette.ink,
                    size = 22,
                    weight = FontWeight.SemiBold
                )
                SheetText(
                    SharedI18n.get(SharedTextKey.DESIGN_SHEET_SUBTITLE),
                    palette.ink.copy(alpha = 0.7f),
                    size = 13
                )
            }
            SeaGlassButton(
                onClick = onToggleDark,
                style = SeaGlassStyle.Reference,
                palette = palette,
                shape = SeaGlassShape.Capsule,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            ) {
                SheetText(
                    SharedI18n.get(
                        if (dark) SharedTextKey.DESIGN_SHEET_LIGHT else SharedTextKey.DESIGN_SHEET_DARK
                    ),
                    palette.ink
                )
            }
        }
    }
}

@Composable
private fun PaletteButton(
    label: String,
    target: SeaGlassPalette,
    selected: Boolean,
    onClick: () -> Unit
) {
    SeaGlassButton(
        onClick = onClick,
        style = if (selected) SeaGlassStyle.Tumbled else SeaGlassStyle.Reference,
        palette = target,
        shape = SeaGlassShape.Capsule,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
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
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
    ) { SheetText(label, palette.ink, weight = if (selected) FontWeight.SemiBold else FontWeight.Normal) }
}

@Composable
private fun ShapeButton(
    label: String,
    target: SeaGlassShape,
    selected: Boolean,
    palette: SeaGlassPalette,
    onClick: () -> Unit
) {
    SeaGlassButton(
        onClick = onClick,
        style = if (selected) SeaGlassStyle.Tumbled else SeaGlassStyle.Reference,
        palette = palette,
        shape = target,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
    ) { SheetText(label, palette.ink, weight = if (selected) FontWeight.SemiBold else FontWeight.Normal) }
}

@Composable
private fun SectionLabel(text: String, color: Color) {
    SheetText(text, color, size = 15, weight = FontWeight.SemiBold)
}

@Composable
private fun SheetText(
    text: String,
    color: Color,
    size: Int = 14,
    weight: FontWeight = FontWeight.Normal
) {
    BasicText(
        text = text,
        style = TextStyle(
            color = color,
            fontSize = size.sp,
            fontWeight = weight,
            fontFamily = OffconFonts.sans
        )
    )
}

private fun SeaGlassStyle.named(): String = when (this) {
    SeaGlassStyle.Reference -> "Reference"
    SeaGlassStyle.Tumbled -> "Tumbled"
    SeaGlassStyle.Quiet -> "Quiet"
    else -> "Custom"
}

private fun SeaGlassPalette.named(): String = when (this) {
    SeaGlassPalette.Lagoon -> "Lagoon"
    SeaGlassPalette.Lilac -> "Lilac"
    SeaGlassPalette.Rose -> "Rose"
    SeaGlassPalette.Amber -> "Amber"
    SeaGlassPalette.Mint -> "Mint"
    else -> "Custom"
}

private fun nextPalette(palette: SeaGlassPalette): SeaGlassPalette = when (palette) {
    SeaGlassPalette.Lagoon -> SeaGlassPalette.Lilac
    SeaGlassPalette.Lilac -> SeaGlassPalette.Rose
    SeaGlassPalette.Rose -> SeaGlassPalette.Amber
    SeaGlassPalette.Amber -> SeaGlassPalette.Mint
    else -> SeaGlassPalette.Lagoon
}

private fun nextShape(shape: SeaGlassShape): SeaGlassShape = when (shape) {
    SeaGlassShape.Rounded -> SeaGlassShape.Capsule
    SeaGlassShape.Capsule -> SeaGlassShape.Disc
    SeaGlassShape.Disc -> SeaGlassShape.Rounded
}
