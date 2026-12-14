package com.localllm.shared.ui.seaglass.sheet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.localllm.shared.ui.seaglass.components.MorphingSeaGlassLoader
import com.localllm.shared.ui.seaglass.components.SeaGlassAvatarChip
import com.localllm.shared.ui.seaglass.components.SeaGlassButton
import com.localllm.shared.ui.seaglass.components.SeaGlassButtonSize
import com.localllm.shared.ui.seaglass.components.SeaGlassConnectedButtonGroup
import com.localllm.shared.ui.seaglass.components.SeaGlassDialogCard
import com.localllm.shared.ui.seaglass.components.SeaGlassFabAction
import com.localllm.shared.ui.seaglass.components.SeaGlassFabMenu
import com.localllm.shared.ui.seaglass.components.SeaGlassFilterChip
import com.localllm.shared.ui.seaglass.components.SeaGlassFloatingToolbar
import com.localllm.shared.ui.seaglass.components.SeaGlassListItem
import com.localllm.shared.ui.seaglass.components.SeaGlassMediaButtonGroup
import com.localllm.shared.ui.seaglass.components.SeaGlassMetricCard
import com.localllm.shared.ui.seaglass.components.SeaGlassOrganicPebble
import com.localllm.shared.ui.seaglass.components.SeaGlassPromptBar
import com.localllm.shared.ui.seaglass.components.SeaGlassSegmentedList
import com.localllm.shared.ui.seaglass.components.SeaGlassSegmentedNav
import com.localllm.shared.ui.seaglass.components.SeaGlassSlider
import com.localllm.shared.ui.seaglass.components.SeaGlassSplitButton
import com.localllm.shared.ui.seaglass.components.SeaGlassStatusPill
import com.localllm.shared.ui.seaglass.components.SeaGlassSwatchPicker
import com.localllm.shared.ui.seaglass.components.SeaGlassSwitch
import com.localllm.shared.ui.seaglass.components.SeaGlassToggleButton
import com.localllm.shared.ui.seaglass.components.WavyCircularProgressIndicator
import com.localllm.shared.ui.seaglass.components.WavyLinearProgressIndicator
import com.localllm.shared.ui.seaglass.material.SeaGlassIconKind
import com.localllm.shared.ui.seaglass.material.SeaGlassText
import com.localllm.shared.ui.seaglass.shapes.OrganicShapeKind
import com.localllm.shared.ui.seaglass.theme.SeaGlassPaletteKey
import com.localllm.shared.ui.seaglass.theme.SeaGlassTheme

@Composable
internal fun DesignSheetLeftColumn(
    onStatusMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeaGlassTheme.colors
    val seed = SeaGlassTheme.seedTone
    var pillToggleChecked by remember { mutableStateOf(false) }
    var squareToggleChecked by remember { mutableStateOf(true) }
    var timeframeIdx by remember { mutableIntStateOf(1) }
    var isPlaying by remember { mutableStateOf(false) }
    var promptText by remember { mutableStateOf("") }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SeaGlassToggleButton(
                checked = pillToggleChecked,
                onCheckedChange = { pillToggleChecked = it },
                palette = seed,
                uncheckedPalette = colors.frost
            )
            SeaGlassToggleButton(
                checked = squareToggleChecked,
                onCheckedChange = { squareToggleChecked = it },
                palette = seed,
                uncheckedPalette = colors.frost
            )
        }

        SeaGlassButton(
            onClick = { onStatusMessage("Start triggered") },
            size = SeaGlassButtonSize.Lg,
            palette = seed,
            leadingIcon = SeaGlassIconKind.Play,
            modifier = Modifier.fillMaxWidth()
        ) {
            SeaGlassText("Start")
        }

        SeaGlassSplitButton(
            label = "Export",
            onPrimaryClick = { onStatusMessage("Exported package") },
            menuItems = listOf("Export PNG", "Export Tokens", "Share Sheet"),
            onSelectMenuItem = { idx -> onStatusMessage("Selected export #$idx") },
            palette = colors.seafoam
        )

        SeaGlassConnectedButtonGroup(
            items = listOf("Day", "Week", "Month"),
            selectedIndex = timeframeIdx,
            onSelect = { timeframeIdx = it },
            palette = colors.lilac,
            modifier = Modifier.fillMaxWidth()
        )

        SeaGlassMediaButtonGroup(
            isPlaying = isPlaying,
            onRewind = { onStatusMessage("Rewind 10s") },
            onPlayPause = { isPlaying = !isPlaying },
            onForward = { onStatusMessage("Forward 10s") },
            palette = colors.lilac,
            modifier = Modifier.fillMaxWidth()
        )

        SeaGlassPromptBar(
            value = promptText,
            onValueChange = { promptText = it },
            onPlusClick = { onStatusMessage("Attach item") },
            onMicClick = { onStatusMessage("Mic active") },
            onWaveClick = { onStatusMessage("Voice mode") },
            placeholder = "Ask anything",
            palette = seed,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
internal fun DesignSheetCenterColumn(
    animated: Boolean,
    onStatusMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeaGlassTheme.colors
    val seed = SeaGlassTheme.seedTone
    var fabExpanded by remember { mutableStateOf(true) }
    var navTab by remember { mutableIntStateOf(0) }
    var toolbarTab by remember { mutableIntStateOf(0) }
    var chipA by remember { mutableStateOf(true) }
    var chipB by remember { mutableStateOf(false) }
    var switchChecked by remember { mutableStateOf(true) }
    var sliderVal by remember { mutableFloatStateOf(0.56f) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        SeaGlassFabMenu(
            expanded = fabExpanded,
            onToggle = { fabExpanded = !fabExpanded },
            items = listOf(
                SeaGlassFabAction("New playlist", SeaGlassIconKind.PlaylistAdd) { onStatusMessage("New playlist") },
                SeaGlassFabAction("Theme color", SeaGlassIconKind.Palette) { onStatusMessage("Theme color") },
                SeaGlassFabAction("New station", SeaGlassIconKind.Radio) { onStatusMessage("New station") }
            ),
            menuPalette = colors.seafoam,
            fabPalette = colors.coral
        )

        SeaGlassSegmentedNav(
            items = listOf(
                "Photos" to SeaGlassIconKind.Photo,
                "Collections" to null,
                "Create" to null
            ),
            selectedIndex = navTab,
            onSelect = { navTab = it },
            palette = colors.lilac
        )

        SeaGlassFloatingToolbar(
            selectedIndex = toolbarTab,
            onSelect = { toolbarTab = it },
            onAddClick = { onStatusMessage("Toolbar + clicked") },
            palette = seed
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SeaGlassFilterChip(
                selected = chipA,
                onClick = { chipA = !chipA },
                palette = colors.seafoam
            )
            SeaGlassFilterChip(
                selected = chipB,
                onClick = { chipB = !chipB },
                palette = colors.seafoam
            )
            SeaGlassAvatarChip(
                onClick = { onStatusMessage("Profile tapped") },
                palette = colors.coral
            )
            SeaGlassStatusPill(text = "Live", palette = colors.coral)
            SeaGlassStatusPill(text = "Done", palette = colors.seafoam)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SeaGlassSwitch(
                checked = switchChecked,
                onCheckedChange = { switchChecked = it },
                activePalette = colors.seafoam
            )
            SeaGlassSlider(
                value = sliderVal,
                onValueChange = { sliderVal = it },
                activePalette = seed,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WavyLinearProgressIndicator(
                progress = sliderVal,
                palette = colors.seafoam,
                animated = animated,
                modifier = Modifier.weight(1f)
            )
            WavyCircularProgressIndicator(
                progress = sliderVal,
                size = 54.dp,
                palette = colors.seafoam,
                animated = animated
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SeaGlassOrganicPebble(OrganicShapeKind.CIRCLE, colors.seafoam, size = 44.dp)
            SeaGlassOrganicPebble(OrganicShapeKind.SQUIRCLE, colors.cobalt, size = 46.dp)
            SeaGlassOrganicPebble(OrganicShapeKind.CLOVER4, colors.coral, size = 48.dp)
            SeaGlassOrganicPebble(OrganicShapeKind.COOKIE8, colors.amber, size = 48.dp)
            Spacer(Modifier.width(2.dp))
            MorphingSeaGlassLoader(size = 44.dp, palette = colors.aqua, animated = animated)
        }
    }
}

@Composable
internal fun DesignSheetRightColumn(
    selectedSeed: SeaGlassPaletteKey,
    onSelectSeed: (SeaGlassPaletteKey) -> Unit,
    onStatusMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeaGlassTheme.colors
    val seed = SeaGlassTheme.seedTone
    var selectedRow by remember { mutableStateOf<Int?>(null) }

    val listItems = remember {
        listOf(
            SeaGlassListItem("Wi-Fi", "Local mesh offline-ready", SeaGlassIconKind.Wifi),
            SeaGlassListItem("Audio", "24-bit spatial pipeline", SeaGlassIconKind.Volume),
            SeaGlassListItem("Display", "Matte paper 120Hz adaptive", SeaGlassIconKind.Sun),
            SeaGlassListItem("Haptics", "Dual-spring tactile pulse", SeaGlassIconKind.Haptics)
        )
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        SeaGlassSegmentedList(
            items = listItems,
            selectedIndex = selectedRow,
            onSelect = { idx -> selectedRow = if (selectedRow == idx) null else idx },
            accentPalette = seed
        )

        SeaGlassMetricCard(
            badgeText = "Live",
            metricValue = "94%",
            sparklinePoints = listOf(0.28f, 0.44f, 0.52f, 0.41f, 0.37f, 0.62f, 0.88f),
            palette = colors.aqua,
            badgePalette = colors.coral
        )

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SeaGlassDialogCard(
                title = "Apply theme",
                confirmText = "Apply",
                cancelText = "Cancel",
                onConfirm = { onStatusMessage("Applied ${selectedSeed.name} theme") },
                onCancel = { onStatusMessage("Cancelled") },
                accentPalette = seed
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                SeaGlassSwatchPicker(
                    selected = selectedSeed,
                    onSelect = onSelectSeed,
                    swatchSize = 30.dp
                )
            }
        }
    }
}
