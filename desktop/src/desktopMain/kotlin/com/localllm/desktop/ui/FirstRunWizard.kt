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
import com.localllm.android.ui.glass.GIcon
import com.localllm.android.ui.glass.GIcons
import com.localllm.android.ui.glass.GLinearProgress
import com.localllm.android.ui.glass.GText
import com.localllm.android.ui.glass.GlassTheme
import com.localllm.android.ui.glass.OffconMark
import com.localllm.desktop.hardware.RecommendedModel
import com.localllm.desktop.i18n.DesktopStrings
import com.localllm.desktop.state.DesktopUiState
import com.localllm.shared.core.engine.SharedDownloadProgress
import com.localllm.shared.ui.OffconFonts

/**
 * Clean, restrained first-run model picker: detects hardware & local Ollama/LM Studio GGUFs
 * and presents 3 hardware-matched downloads with crisp 32dp actions.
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
                .clip(RoundedCornerShape(14.dp))
                .background(GlassTheme.colors.surface)
                .border(1.dp, GlassTheme.colors.outline.copy(alpha = 0.75f), RoundedCornerShape(14.dp))
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OffconMark(modifier = Modifier.size(28.dp), markColor = GlassTheme.colors.onSurface)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        GText(strings.wizardTitle, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = GlassTheme.colors.onSurface)
                        GText(strings.wizardSubtitle, fontSize = 12.5.sp, color = GlassTheme.colors.onSurfaceVariant)
                    }
                }
                DesktopSecondaryButton(onClick = onSkip) {
                    GText(strings.wizardSkip, fontSize = 12.sp, color = GlassTheme.colors.onSurface)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(GlassTheme.colors.background)
                    .border(1.dp, GlassTheme.colors.outline.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GIcon(GIcons.Memory, contentDescription = null, tint = GlassTheme.colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    GText(state.hardware.summaryLine, fontSize = 12.5.sp, style = GlassTheme.type.bodySmall.copy(fontFamily = OffconFonts.mono), color = GlassTheme.colors.onSurface)
                }
                DesktopTag(state.hardware.recommendedBackend.label, tint = Color(0xFF10B981), background = Color(0x1F10B981))
            }

            if (state.discoveredModels.isNotEmpty()) {
                DesktopSectionGroup(title = strings.wizardDetectedModels) {
                    state.discoveredModels.take(3).forEachIndexed { idx, found ->
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    GText(found.model.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = GlassTheme.colors.onSurface)
                                    DesktopTag(found.source)
                                    DesktopTag(found.model.quantization, mono = true)
                                }
                                GText(found.model.displaySize, fontSize = 11.5.sp, style = GlassTheme.type.labelSmall.copy(fontFamily = OffconFonts.mono), color = GlassTheme.colors.onSurfaceVariant)
                            }
                            DesktopPrimaryButton(onClick = { onSelectLocalModel(found.model) }) {
                                GText(strings.wizardUseModel, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                        if (idx < minOf(2, state.discoveredModels.lastIndex)) DesktopDivider()
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GText(strings.wizardRecommendedTitle, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = GlassTheme.colors.onSurface)
                Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    state.recommendedModels.forEach { rec ->
                        val progress = state.downloadProgress[rec.model.id]
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(10.dp))
                                .background(GlassTheme.colors.background)
                                .border(1.dp, GlassTheme.colors.outline.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                DesktopTag(rec.fitBadge, mono = true)
                                FitLevelTag(rec.fitLevel, strings)
                            }
                            GText(rec.model.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = GlassTheme.colors.onSurface)
                            GText(rec.model.description, fontSize = 12.sp, lineHeight = 17.sp, color = GlassTheme.colors.onSurfaceVariant)
                            Spacer(modifier = Modifier.weight(1f))
                            GText(rec.estimatedTps, fontSize = 11.5.sp, style = GlassTheme.type.labelSmall.copy(fontFamily = OffconFonts.mono), color = GlassTheme.colors.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(4.dp))
                            if (progress != null && progress.status == SharedDownloadProgress.State.DOWNLOADING) {
                                GLinearProgress(progress = progress.fraction, height = 3.dp)
                                DesktopSecondaryButton(onClick = { onCancelDownload(rec.model.id) }, modifier = Modifier.fillMaxWidth()) {
                                    GText("${strings.cancel} (${(progress.fraction * 100).toInt()}%)", fontSize = 12.sp, color = GlassTheme.colors.onSurface)
                                }
                            } else {
                                DesktopPrimaryButton(onClick = { onDownloadModel(rec) }, modifier = Modifier.fillMaxWidth()) {
                                    GIcon(GIcons.Download, contentDescription = null, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    GText(strings.wizardDownload, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
