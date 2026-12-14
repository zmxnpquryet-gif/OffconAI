package com.localllm.shared.ui.seaglass.sheet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.localllm.shared.ui.seaglass.components.SeaGlassButton
import com.localllm.shared.ui.seaglass.components.SeaGlassButtonSize
import com.localllm.shared.ui.seaglass.components.SeaGlassSlider
import com.localllm.shared.ui.seaglass.components.SeaGlassStatusPill
import com.localllm.shared.ui.seaglass.components.SeaGlassSwatchPicker
import com.localllm.shared.ui.seaglass.material.SeaGlassIconKind
import com.localllm.shared.ui.seaglass.material.SeaGlassStyles
import com.localllm.shared.ui.seaglass.material.SeaGlassSurface
import com.localllm.shared.ui.seaglass.material.SeaGlassText
import com.localllm.shared.ui.seaglass.shapes.MorphingRoundedCornerShape
import com.localllm.shared.ui.seaglass.shapes.SeaGlassCornerScale
import com.localllm.shared.ui.seaglass.theme.SeaGlassPaletteKey
import com.localllm.shared.ui.seaglass.theme.SeaGlassTheme
import com.localllm.shared.ui.seaglass.theme.darkSeaGlassColorScheme
import com.localllm.shared.ui.seaglass.theme.lightSeaGlassColorScheme
import kotlin.math.roundToInt

/**
 * Interactive Sea Glass + M3E Design System Showcase Sheet.
 *
 * Features a live optical tuning bar (frosted grain opacity, sea-tumble silhouette curvature,
 * 1x vs 0.3x Slow-Mo physics, light/dark surface toggle, and 6-color live seed swatch switcher)
 * above a responsive 3-column bento layout (or single-column scrollable layout on narrow screens).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SeaGlassDesignSheetScreen(
    modifier: Modifier = Modifier,
    initialDark: Boolean = false,
    initialSeed: SeaGlassPaletteKey = SeaGlassPaletteKey.COBALT,
    animated: Boolean = true,
    onBack: (() -> Unit)? = null
) {
    var darkMode by remember(initialDark) { mutableStateOf(initialDark) }
    var selectedSeed by remember(initialSeed) { mutableStateOf(initialSeed) }
    var grainOpacity by remember { mutableFloatStateOf(0.28f) }
    var tumbleAmount by remember { mutableFloatStateOf(0.008f) }
    var slowMotion by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }

    val colorScheme = remember(darkMode) {
        if (darkMode) darkSeaGlassColorScheme() else lightSeaGlassColorScheme()
    }
    val motionScale = if (slowMotion) 0.3f else 1f

    SeaGlassTheme(
        colorScheme = colorScheme,
        seedPalette = selectedSeed,
        grainOpacity = grainOpacity,
        tumble = tumbleAmount,
        motionScale = motionScale
    ) {
        val colors = SeaGlassTheme.colors
        val seedTone = SeaGlassTheme.seedTone

        Column(
            modifier = modifier
                .fillMaxSize()
                .background(colors.paper)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top optical & physics tuning bar
            SeaGlassSurface(
                palette = colors.frost,
                shape = MorphingRoundedCornerShape(SeaGlassCornerScale.xxl28, tumble = tumbleAmount * 0.4f),
                style = SeaGlassStyles.Card,
                modifier = Modifier.widthIn(max = 1240.dp).fillMaxWidth()
            ) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (onBack != null) {
                            SeaGlassButton(
                                onClick = onBack,
                                size = SeaGlassButtonSize.Xs,
                                palette = colors.frost,
                                style = SeaGlassStyles.Subtle,
                                leadingIcon = SeaGlassIconKind.ArrowBack
                            ) {
                                SeaGlassText("Back")
                            }
                        }
                        SeaGlassText(
                            text = "Sea Glass M3E",
                            style = SeaGlassTheme.typography.titleEmphasized,
                            color = colors.inkPrimary
                        )
                        statusText?.let { msg ->
                            SeaGlassStatusPill(text = msg, palette = seedTone)
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.widthIn(min = 190.dp, max = 230.dp)
                    ) {
                        SeaGlassText(
                            text = "Grain ${(grainOpacity * 100).roundToInt()}%",
                            style = SeaGlassTheme.typography.captionEmphasized,
                            color = colors.inkMuted
                        )
                        SeaGlassSlider(
                            value = grainOpacity,
                            onValueChange = { grainOpacity = it },
                            valueRange = 0f..0.4f,
                            activePalette = seedTone,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.widthIn(min = 190.dp, max = 230.dp)
                    ) {
                        SeaGlassText(
                            text = "Tumble ${(tumbleAmount * 1000).roundToInt()}",
                            style = SeaGlassTheme.typography.captionEmphasized,
                            color = colors.inkMuted
                        )
                        SeaGlassSlider(
                            value = tumbleAmount,
                            onValueChange = { tumbleAmount = it },
                            valueRange = 0f..0.03f,
                            activePalette = seedTone,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SeaGlassButton(
                            onClick = { slowMotion = !slowMotion },
                            size = SeaGlassButtonSize.Xs,
                            palette = if (slowMotion) colors.amber else colors.frost,
                            style = if (slowMotion) SeaGlassStyles.Hero else SeaGlassStyles.Subtle
                        ) {
                            SeaGlassText(if (slowMotion) "Slow-Mo 0.3x" else "Motion 1x")
                        }
                        SeaGlassButton(
                            onClick = { darkMode = !darkMode },
                            size = SeaGlassButtonSize.Xs,
                            palette = if (darkMode) colors.cobalt else colors.frost,
                            style = SeaGlassStyles.Subtle
                        ) {
                            SeaGlassText(if (darkMode) "Dark" else "Light")
                        }
                    }

                    SeaGlassSwatchPicker(
                        selected = selectedSeed,
                        onSelect = { selectedSeed = it },
                        swatchSize = 26.dp
                    )
                }
            }

            Spacer(Modifier.height(28.dp))

            BoxWithConstraints(
                modifier = Modifier.widthIn(max = 1240.dp).fillMaxWidth()
            ) {
                if (maxWidth >= 960.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(32.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        DesignSheetLeftColumn(
                            onStatusMessage = { statusText = it },
                            modifier = Modifier.weight(0.95f)
                        )
                        DesignSheetCenterColumn(
                            animated = animated,
                            onStatusMessage = { statusText = it },
                            modifier = Modifier.weight(1.15f)
                        )
                        DesignSheetRightColumn(
                            selectedSeed = selectedSeed,
                            onSelectSeed = { selectedSeed = it },
                            onStatusMessage = { statusText = it },
                            modifier = Modifier.weight(1.0f)
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(28.dp)
                    ) {
                        DesignSheetLeftColumn(
                            onStatusMessage = { statusText = it },
                            modifier = Modifier.fillMaxWidth()
                        )
                        DesignSheetCenterColumn(
                            animated = animated,
                            onStatusMessage = { statusText = it },
                            modifier = Modifier.fillMaxWidth()
                        )
                        DesignSheetRightColumn(
                            selectedSeed = selectedSeed,
                            onSelectSeed = { selectedSeed = it },
                            onStatusMessage = { statusText = it },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}
