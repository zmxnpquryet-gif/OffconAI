package com.localllm.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localllm.android.ui.glass.GText
import com.localllm.android.ui.glass.GlassTheme
import com.localllm.android.ui.glass.LocalSeaGlassMode
import com.localllm.android.ui.glass.OffconMark
import com.localllm.android.ui.glass.SeaGlassPreset
import com.localllm.android.ui.glass.SeaGlassRole
import com.localllm.android.ui.glass.adaptiveGlassSurface
import com.localllm.android.ui.glass.pressScale
import com.localllm.android.ui.glass.seaGlassAccentCycle
import com.localllm.android.ui.glass.seaGlassPalette
import com.localllm.android.ui.glass.seaGlassStyle
import com.localllm.desktop.i18n.DesktopStrings
import com.localllm.desktop.state.DesktopUiState
import com.localllm.shared.ui.OffconFonts

/**
 * Quiet, utilitarian empty workspace state — no marketing headlines or bloated prompt card grids.
 */
@Composable
internal fun DesktopEmptyState(
    state: DesktopUiState,
    strings: DesktopStrings.Strings,
    onPickPrompt: (String) -> Unit,
    onOpenModels: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        OffconMark(modifier = Modifier.size(34.dp), markColor = GlassTheme.colors.onSurface.copy(alpha = 0.85f))
        Spacer(modifier = Modifier.height(14.dp))
        GText(
            text = state.activeModel?.name ?: strings.noModelLoaded,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = GlassTheme.colors.onBackground
        )
        Spacer(modifier = Modifier.height(4.dp))
        GText(
            text = "${state.hardware.summaryLine} · ${strings.emptySubtitle}",
            fontSize = 12.sp,
            style = GlassTheme.type.labelSmall.copy(fontFamily = OffconFonts.mono),
            color = GlassTheme.colors.onSurfaceVariant
        )

        if (state.activeModel == null) {
            Spacer(modifier = Modifier.height(14.dp))
            DesktopPrimaryButton(onClick = onOpenModels) {
                GText(strings.openModelManager, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
            }
        }

        Spacer(modifier = Modifier.height(22.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val isSeaGlass = LocalSeaGlassMode.current
            strings.quickPrompts.forEachIndexed { index, (title, prompt) ->
                val interaction = remember { MutableInteractionSource() }
                val hovered by interaction.collectIsHoveredAsState()
                val tone = seaGlassPalette(seaGlassAccentCycle(index))
                Row(
                    modifier = Modifier
                        .pressScale(interaction, pressedScale = 0.97f)
                        .adaptiveGlassSurface(
                            cornerRadius = if (isSeaGlass) 999.dp else 7.dp,
                            fallbackBackground = if (hovered) GlassTheme.colors.surfaceVariant else GlassTheme.colors.surface,
                            fallbackBorderColor = GlassTheme.colors.outline.copy(alpha = if (hovered) 0.9f else 0.55f),
                            seaGlassTone = tone,
                            seaGlassStyle = seaGlassStyle(SeaGlassPreset.DesktopControl)
                        )
                        .hoverable(interaction)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(interactionSource = interaction, indication = null) { onPickPrompt(prompt) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GText(
                        title,
                        fontSize = 12.sp,
                        color = if (isSeaGlass) tone.ink else GlassTheme.colors.onSurface
                    )
                }
            }
        }
    }
}
