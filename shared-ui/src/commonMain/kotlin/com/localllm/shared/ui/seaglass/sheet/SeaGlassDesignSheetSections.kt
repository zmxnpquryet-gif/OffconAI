package com.localllm.shared.ui.seaglass.sheet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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

internal data class SheetPaletteOption(
    val name: String,
    val light: SeaGlassPalette,
    val dark: SeaGlassPalette
) {
    fun resolve(darkMode: Boolean): SeaGlassPalette = if (darkMode) dark else light
}

internal val SheetPalettes = listOf(
    SheetPaletteOption("Lagoon", SeaGlassPalette.Lagoon, SeaGlassPalette(Color(0xFF1C4363), Color(0xFF6388A8), Color(0xFFE4F2FF))),
    SheetPaletteOption("Lilac", SeaGlassPalette.Lilac, SeaGlassPalette(Color(0xFF3E2A59), Color(0xFF816D9B), Color(0xFFF5EAFF))),
    SheetPaletteOption("Rose", SeaGlassPalette.Rose, SeaGlassPalette(Color(0xFF572A3A), Color(0xFF966E7D), Color(0xFFFFE8F0))),
    SheetPaletteOption("Amber", SeaGlassPalette.Amber, SeaGlassPalette(Color(0xFF523B1E), Color(0xFF9C7847), Color(0xFFFFF3DC))),
    SheetPaletteOption("Mint", SeaGlassPalette.Mint, SeaGlassPalette(Color(0xFF194B40), Color(0xFF5D8A7E), Color(0xFFDFFAF0)))
)

@Composable
internal fun DesignSheetHeader(
    dark: Boolean,
    palette: SeaGlassPalette,
    onBack: (() -> Unit)?,
    onToggleDark: () -> Unit
) {
    val headerStyle = SeaGlassStyle.Quiet.copy(tumble = 0.008f, elevation = 4.dp, cornerRadius = 22.dp, seed = 11)
    val actionStyle = SeaGlassStyle.Reference.copy(tumble = 0.012f, elevation = 3.dp, seed = 17)
    val modeLabel = SharedI18n.get(if (dark) SharedTextKey.DESIGN_SHEET_LIGHT else SharedTextKey.DESIGN_SHEET_DARK)

    SeaGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        style = headerStyle,
        palette = palette,
        shape = SeaGlassShape.Rounded
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            if (maxWidth < 560.dp) {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (onBack != null) {
                            SeaGlassButton(
                                onClick = onBack,
                                style = actionStyle.copy(seed = 13),
                                palette = palette,
                                shape = SeaGlassShape.Capsule,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                            ) { SheetText(SharedI18n.get(SharedTextKey.DESIGN_SHEET_BACK), palette.ink, weight = FontWeight.Medium) }
                        } else {
                            Spacer(modifier = Modifier.size(1.dp))
                        }
                        SeaGlassButton(
                            onClick = onToggleDark,
                            style = actionStyle,
                            palette = palette,
                            shape = SeaGlassShape.Capsule,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                        ) { SheetText(modeLabel, palette.ink, weight = FontWeight.Medium) }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SheetText(SharedI18n.get(SharedTextKey.DESIGN_SHEET_TITLE), palette.ink, size = 20, weight = FontWeight.SemiBold)
                        SheetText(SharedI18n.get(SharedTextKey.DESIGN_SHEET_SUBTITLE), palette.ink.copy(alpha = 0.78f), size = 13)
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onBack != null) {
                        SeaGlassButton(
                            onClick = onBack,
                            style = actionStyle.copy(seed = 13),
                            palette = palette,
                            shape = SeaGlassShape.Capsule,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                        ) { SheetText(SharedI18n.get(SharedTextKey.DESIGN_SHEET_BACK), palette.ink, weight = FontWeight.Medium) }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        SheetText(SharedI18n.get(SharedTextKey.DESIGN_SHEET_TITLE), palette.ink, size = 22, weight = FontWeight.SemiBold)
                        SheetText(SharedI18n.get(SharedTextKey.DESIGN_SHEET_SUBTITLE), palette.ink.copy(alpha = 0.76f), size = 13)
                    }
                    SeaGlassButton(
                        onClick = onToggleDark,
                        style = actionStyle,
                        palette = palette,
                        shape = SeaGlassShape.Capsule,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                    ) { SheetText(modeLabel, palette.ink, weight = FontWeight.Medium) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlaygroundCard(
    dark: Boolean,
    style: SeaGlassStyle,
    shape: SeaGlassShape,
    palette: SeaGlassPalette,
    paletteName: String,
    onNextPalette: () -> Unit,
    onNextShape: () -> Unit
) {
    val cardStyle = style.copy(tumble = style.tumble.coerceAtMost(0.015f), cornerRadius = 24.dp, seed = 101)
    val trayColor = if (dark) Color(0xFF0E1417).copy(alpha = 0.55f) else Color(0xFFF7F8F3).copy(alpha = 0.72f)
    SeaGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        style = cardStyle,
        palette = palette,
        shape = SeaGlassShape.Rounded
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SheetText("${style.named()} · ${shape.name} · $paletteName", palette.ink, size = 18, weight = FontWeight.SemiBold)
            SheetText(
                "Modifier.seaGlass writes the material behind normal Compose content. " +
                    "The component wrappers add focus outlines, button semantics, and the palette ink.",
                palette.ink.copy(alpha = 0.78f)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(trayColor)
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                SeaGlassSurface(
                    modifier = if (shape == SeaGlassShape.Disc) {
                        Modifier.size(84.dp)
                    } else {
                        Modifier.widthIn(min = 180.dp).heightIn(min = 56.dp)
                    },
                    style = style.copy(seed = 109),
                    palette = palette,
                    shape = shape
                ) {
                    SheetText(
                        shape.name,
                        palette.ink,
                        size = 13,
                        weight = FontWeight.SemiBold,
                        align = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val buttonShape = if (shape == SeaGlassShape.Disc) SeaGlassShape.Capsule else shape
                SeaGlassButton(
                    onClick = onNextPalette,
                    style = style.copy(cornerRadius = 20.dp, seed = 115),
                    palette = palette,
                    shape = buttonShape,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 11.dp)
                ) { SheetText("SeaGlassButton", palette.ink, weight = FontWeight.Medium) }
                SeaGlassButton(
                    onClick = onNextShape,
                    style = style.copy(cornerRadius = 20.dp, seed = 121),
                    palette = palette,
                    shape = buttonShape,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 11.dp)
                ) { SheetText("Next shape", palette.ink, weight = FontWeight.Medium) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NestedShowcaseRow(
    dark: Boolean,
    onSelectMint: () -> Unit
) {
    val mintPalette = SheetPalettes[4].resolve(dark)
    val rosePalette = SheetPalettes[2].resolve(dark)
    val amberPalette = SheetPalettes[3].resolve(dark)

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        SeaGlassTheme(style = SeaGlassStyle.Tumbled.copy(cornerRadius = 22.dp, seed = 131), palette = mintPalette) {
            SeaGlassButton(
                onClick = onSelectMint,
                shape = SeaGlassShape.Rounded,
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 13.dp)
            ) { SheetText("Nested Mint / Tumbled", mintPalette.ink, weight = FontWeight.Medium) }
        }
        SeaGlassTheme(style = SeaGlassStyle.Quiet.copy(cornerRadius = 20.dp, seed = 137), palette = rosePalette) {
            SeaGlassSurface(
                modifier = Modifier.widthIn(min = 160.dp).heightIn(min = 64.dp),
                shape = SeaGlassShape.Rounded
            ) {
                SheetText(
                    "Nested Rose / Quiet",
                    rosePalette.ink,
                    align = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
                )
            }
        }
        SeaGlassSurface(
            modifier = Modifier.size(84.dp),
            style = SeaGlassStyle.Reference.copy(seed = 143),
            palette = amberPalette,
            shape = SeaGlassShape.Disc
        ) {
            SheetText(
                "Disc",
                amberPalette.ink,
                weight = FontWeight.Medium,
                align = TextAlign.Center,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}

@Composable
internal fun SheetText(
    text: String,
    color: Color,
    size: Int = 14,
    weight: FontWeight = FontWeight.Normal,
    align: TextAlign = TextAlign.Start,
    modifier: Modifier = Modifier
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = color,
            fontSize = size.sp,
            lineHeight = (size + 5).sp,
            fontWeight = weight,
            textAlign = align,
            fontFamily = OffconFonts.sans
        )
    )
}

internal fun SeaGlassStyle.named(): String = when (this) {
    SeaGlassStyle.Reference -> "Reference"
    SeaGlassStyle.Tumbled -> "Tumbled"
    SeaGlassStyle.Quiet -> "Quiet"
    else -> "Custom"
}
