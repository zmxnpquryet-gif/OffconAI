package com.localllm.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localllm.android.model.LlmModel
import com.localllm.android.ui.glass.GIcon
import com.localllm.android.ui.glass.GIcons
import com.localllm.android.ui.glass.GLinearProgress
import com.localllm.android.ui.glass.GText
import com.localllm.android.ui.glass.GlassTheme
import com.localllm.desktop.engine.DesktopEngineKind
import com.localllm.desktop.hardware.RecommendedModel
import com.localllm.desktop.hardware.RemoteGgufEntry
import com.localllm.desktop.i18n.DesktopStrings
import com.localllm.desktop.state.DesktopUiState
import com.localllm.shared.core.engine.SharedDownloadProgress
import com.localllm.shared.ui.OffconFonts
import java.util.Locale

/**
 * Download tab of the Desktop Model Manager:
 *  1) Direct Hugging Face repo (`owner/repo`) or `.gguf` URL on-demand file browser
 *  2) Curated verified desktop GGUF catalog with hardware fit indicators and resumable download
 */
@Composable
internal fun ModelCatalogDownloadSection(
    state: DesktopUiState,
    strings: DesktopStrings.Strings,
    onLookupHf: (String) -> Unit,
    onDownloadCatalog: (RecommendedModel) -> Unit,
    onDownloadRemote: (RemoteGgufEntry) -> Unit,
    onCancelDownload: (String) -> Unit,
    onLoadModel: (LlmModel) -> Unit
) {
    var repoInput by remember { mutableStateOf("") }
    var categoryFilter by remember { mutableStateOf("all") }
    var engineFilter by remember { mutableStateOf<DesktopEngineKind?>(null) }

    // 1. Direct Hugging Face / URL Lookup Bar (explicit user click only)
    DesktopSectionGroup(
        title = "Hugging Face / GGUF URL",
        description = strings.hfLookupHint
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DesktopInputField(
                value = repoInput,
                onValueChange = { repoInput = it },
                placeholder = "unsloth/Qwen3.5-4B-GGUF",
                mono = true,
                modifier = Modifier.weight(1f)
            )
            DesktopPrimaryButton(
                onClick = { onLookupHf(repoInput) },
                enabled = repoInput.isNotBlank() && !state.remoteLookupLoading
            ) {
                GText(
                    text = if (state.remoteLookupLoading) "…" else strings.hfLookupButton,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        state.remoteLookupError?.let { err ->
            GText(text = err, fontSize = 12.sp, color = GlassTheme.colors.error)
        }

        if (state.remoteLookupResults.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(GlassTheme.colors.background)
                    .border(1.dp, GlassTheme.colors.outline.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
            ) {
                state.remoteLookupResults.forEachIndexed { idx, entry ->
                    val progress = state.downloadProgress[entry.fileName]
                    val sizeLabel = if (entry.sizeBytes > 0L) {
                        String.format(Locale.US, "%.2f GB", entry.sizeBytes / (1024.0 * 1024.0 * 1024.0))
                    } else "GGUF"
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                GText(
                                    text = entry.fileName,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = GlassTheme.colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                DesktopTag(entry.quantization, mono = true)
                                if (entry.isMmproj) DesktopTag("mmproj", tint = Color(0xFF38BDF8), background = Color(0x1F38BDF8))
                            }
                            GText(sizeLabel, fontSize = 11.5.sp, color = GlassTheme.colors.onSurfaceVariant, style = GlassTheme.type.labelSmall.copy(fontFamily = OffconFonts.mono))
                        }
                        DownloadActionControl(
                            progress = progress,
                            strings = strings,
                            onDownload = { onDownloadRemote(entry) },
                            onCancel = { onCancelDownload(entry.fileName) }
                        )
                    }
                    if (idx < state.remoteLookupResults.lastIndex) DesktopDivider()
                }
            }
        }
    }

    // 2. Curated Multi-Engine Model Catalog
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        GText(strings.wizardRecommendedTitle, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = GlassTheme.colors.onSurface)
        DesktopSegmentedControl(
            options = listOf("all" to "All", "reasoning" to "Reasoning", "vision" to "Vision", "coding" to "Coding"),
            selected = categoryFilter,
            onSelect = { categoryFilter = it }
        )
    }

    DesktopSegmentedControl(
        options = listOf(null to "All Engines") + DesktopEngineKind.entries.map { it to it.label },
        selected = engineFilter,
        onSelect = { engineFilter = it }
    )

    val items = remember(state.catalogModels, categoryFilter, engineFilter) {
        state.catalogModels.filter { rec ->
            (categoryFilter == "all" || rec.category == categoryFilter) &&
                (engineFilter == null || rec.engineKind == engineFilter)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(GlassTheme.colors.surface)
            .border(1.dp, GlassTheme.colors.outline.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
    ) {
        items.forEachIndexed { idx, rec ->
            val installed = if (rec.isDirectDownload) {
                state.discoveredModels.firstOrNull {
                    it.file.name.equals(rec.model.fileName, ignoreCase = true)
                }
            } else null
            val engineAvailable = state.detectedEngines[rec.engineKind]?.isAvailable == true
            val progress = state.downloadProgress[rec.model.id]
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GText(rec.model.name, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = GlassTheme.colors.onSurface)
                        DesktopTag(rec.engineKind.label, tint = Color(0xFF687CFF), background = Color(0x1F687CFF))
                        DesktopTag(rec.formatTag, mono = true)
                        DesktopTag(rec.model.quantization, mono = true)
                        DesktopTag(rec.fitBadge, mono = true)
                        if (rec.model.hasMmproj) DesktopTag("Vision", tint = Color(0xFF38BDF8), background = Color(0x1F38BDF8))
                        if (rec.model.supportsMtp) DesktopTag("MTP", tint = Color(0xFFA78BFA), background = Color(0x1FA78BFA))
                        FitLevelTag(rec.fitLevel, strings)
                    }
                    GText(
                        text = "${rec.model.description} · ${rec.estimatedTps}",
                        fontSize = 12.sp,
                        color = GlassTheme.colors.onSurfaceVariant
                    )
                }

                when {
                    installed != null -> {
                        DesktopSecondaryButton(onClick = { onLoadModel(installed.model) }) {
                            GText(strings.loadModel, fontSize = 12.sp, color = GlassTheme.colors.onSurface)
                        }
                    }
                    !rec.isDirectDownload -> {
                        DesktopPrimaryButton(
                            onClick = { onDownloadCatalog(rec) },
                            enabled = engineAvailable
                        ) {
                            GText(
                                text = if (engineAvailable) "${rec.engineKind.label} · ${strings.loadModel}" else "${rec.engineKind.label} 미설치",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    else -> {
                        DownloadActionControl(
                            progress = progress,
                            strings = strings,
                            onDownload = { onDownloadCatalog(rec) },
                            onCancel = { onCancelDownload(rec.model.id) }
                        )
                    }
                }
            }
            if (idx < items.lastIndex) DesktopDivider()
        }
    }
}

@Composable
private fun DownloadActionControl(
    progress: SharedDownloadProgress?,
    strings: DesktopStrings.Strings,
    onDownload: () -> Unit,
    onCancel: () -> Unit
) {
    if (progress != null && progress.status == SharedDownloadProgress.State.DOWNLOADING) {
        Column(modifier = Modifier.width(140.dp), horizontalAlignment = Alignment.End) {
            val mbps = progress.bytesPerSec / (1024.0 * 1024.0)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                GText("${(progress.fraction * 100).toInt()}%", fontSize = 11.sp, style = GlassTheme.type.labelSmall.copy(fontFamily = OffconFonts.mono), color = GlassTheme.colors.onSurface)
                GText(String.format(Locale.US, "%.1f MB/s", mbps), fontSize = 11.sp, style = GlassTheme.type.labelSmall.copy(fontFamily = OffconFonts.mono), color = GlassTheme.colors.onSurfaceVariant)
            }
            Spacer(modifier = Modifier.height(4.dp))
            GLinearProgress(progress = progress.fraction, height = 3.dp)
            Spacer(modifier = Modifier.height(4.dp))
            DesktopSecondaryButton(onClick = onCancel) {
                GText(strings.cancel, fontSize = 11.sp, color = GlassTheme.colors.onSurface)
            }
        }
    } else {
        DesktopPrimaryButton(onClick = onDownload) {
            GIcon(GIcons.Download, contentDescription = null, modifier = Modifier.size(13.dp))
            Spacer(modifier = Modifier.width(5.dp))
            GText(strings.wizardDownload, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
    }
}
