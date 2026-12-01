package com.localllm.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localllm.android.model.LlmModel
import com.localllm.android.ui.glass.GButton
import com.localllm.android.ui.glass.GIcon
import com.localllm.android.ui.glass.GIcons
import com.localllm.android.ui.glass.GLinearProgress
import com.localllm.android.ui.glass.GOutlineButton
import com.localllm.android.ui.glass.GText
import com.localllm.android.ui.glass.GTextButton
import com.localllm.android.ui.glass.GlassTheme
import com.localllm.android.ui.glass.OffconMark
import com.localllm.desktop.hardware.RecommendedModel
import com.localllm.desktop.i18n.DesktopStrings
import com.localllm.desktop.state.DesktopUiState
import com.localllm.shared.core.engine.SharedDownloadProgress
import com.localllm.shared.ui.OffconFonts

/**
 * 5-minute zero-setup First-Run Wizard:
 *  - Shows locally detected CPU / RAM / GPU (VRAM + Vulkan/CUDA/CPU compat backend)
 *  - Lists auto-discovered Ollama / LM Studio / local GGUF models (zero duplicate downloads)
 *  - Recommends 3 hardware-matched models with one-click resumable SHA-256 download
 */
@Composable
fun FirstRunWizardScreen(
    state: DesktopUiState,
    strings: DesktopStrings.Strings,
    onSelectLocalModel: (LlmModel) -> Unit,
    onDownloadModel: (RecommendedModel) -> Unit,
    onCancelDownload: (String) -> Unit,
    onSkip: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(GlassTheme.colors.background)
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 820.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(GlassTheme.colors.surface)
                .border(1.dp, GlassTheme.colors.outline, RoundedCornerShape(20.dp))
                .verticalScroll(rememberScrollState())
                .padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OffconMark(modifier = Modifier.size(38.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        GText(strings.wizardTitle, style = GlassTheme.type.titleLarge, color = GlassTheme.colors.onSurface)
                        GText(strings.wizardSubtitle, style = GlassTheme.type.bodySmall, color = GlassTheme.colors.onSurfaceVariant)
                    }
                }
                GTextButton(onClick = onSkip) {
                    GText(strings.wizardSkip, color = GlassTheme.colors.primary)
                }
            }

            // Hardware summary banner
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(GlassTheme.colors.background.copy(alpha = 0.7f))
                    .border(1.dp, GlassTheme.colors.outline.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GIcon(GIcons.Memory, contentDescription = null, tint = GlassTheme.colors.primary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        GText(strings.wizardHardwareTitle, style = GlassTheme.type.labelSmall, color = GlassTheme.colors.onSurfaceVariant)
                        GText(
                            text = state.hardware.summaryLine,
                            style = GlassTheme.type.bodyMedium.copy(fontFamily = OffconFonts.mono),
                            color = GlassTheme.colors.onSurface
                        )
                    }
                }
                GText(
                    text = state.hardware.recommendedBackend.label,
                    style = GlassTheme.type.labelMedium,
                    color = Color(0xFF10B981)
                )
            }

            // Existing local models found in Ollama / LM Studio / Local
            if (state.discoveredModels.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GText(strings.wizardDetectedModels, style = GlassTheme.type.labelLarge, color = GlassTheme.colors.onSurface)
                    state.discoveredModels.take(3).forEach { found ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(GlassTheme.colors.surfaceVariant.copy(alpha = 0.45f))
                                .border(1.dp, GlassTheme.colors.outline.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                GText(found.model.name, style = GlassTheme.type.bodyMedium, fontWeight = FontWeight.Medium)
                                GText(
                                    text = "${found.source} · ${found.model.displaySize}",
                                    style = GlassTheme.type.labelSmall,
                                    color = GlassTheme.colors.onSurfaceVariant
                                )
                            }
                            GButton(onClick = { onSelectLocalModel(found.model) }) {
                                GText(strings.wizardUseModel, style = GlassTheme.type.labelMedium)
                            }
                        }
                    }
                }
            }

            // 3 Recommended models
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GText(strings.wizardRecommendedTitle, style = GlassTheme.type.labelLarge, color = GlassTheme.colors.onSurface)
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    state.recommendedModels.forEach { rec ->
                        val progress = state.downloadProgress[rec.model.id]
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(14.dp))
                                .background(GlassTheme.colors.background.copy(alpha = 0.65f))
                                .border(1.dp, GlassTheme.colors.outline.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GText(rec.fitBadge, style = GlassTheme.type.labelSmall, color = GlassTheme.colors.primary)
                            GText(rec.model.name, style = GlassTheme.type.titleSmall, color = GlassTheme.colors.onSurface)
                            GText(
                                text = rec.model.description,
                                style = GlassTheme.type.bodySmall,
                                color = GlassTheme.colors.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            GText(
                                text = rec.estimatedTps,
                                style = GlassTheme.type.labelSmall.copy(fontFamily = OffconFonts.mono),
                                color = GlassTheme.colors.onSurfaceVariant
                            )
                            if (progress != null && progress.status == SharedDownloadProgress.State.DOWNLOADING) {
                                GLinearProgress(progress = progress.fraction)
                                GOutlineButton(
                                    onClick = { onCancelDownload(rec.model.id) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    GText("${strings.cancel} (${(progress.fraction * 100).toInt()}%)", fontSize = 12.sp)
                                }
                            } else {
                                GButton(
                                    onClick = { onDownloadModel(rec) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    GIcon(GIcons.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    GText(strings.wizardDownload, style = GlassTheme.type.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
