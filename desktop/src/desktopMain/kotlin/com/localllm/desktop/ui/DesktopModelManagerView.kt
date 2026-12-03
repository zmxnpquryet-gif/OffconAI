package com.localllm.desktop.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.localllm.android.ui.glass.GDialog
import com.localllm.android.ui.glass.GIcon
import com.localllm.android.ui.glass.GIcons
import com.localllm.android.ui.glass.GText
import com.localllm.android.ui.glass.GTextButton
import com.localllm.android.ui.glass.GlassTheme
import com.localllm.desktop.hardware.DiscoveredLocalModel
import com.localllm.desktop.hardware.LocalModelScanner
import com.localllm.desktop.hardware.ModelFitLevel
import com.localllm.desktop.hardware.RecommendedModel
import com.localllm.desktop.hardware.RemoteGgufEntry
import com.localllm.desktop.i18n.DesktopStrings
import com.localllm.desktop.state.DesktopUiState
import com.localllm.shared.ui.OffconFonts
import java.io.File
import java.util.Locale

enum class ModelManagerTab { INSTALLED, CATALOG, FOLDERS }

/**
 * Dedicated full-pane Desktop Model Manager (Installed local models, HF/Catalog download, Scan Folders).
 * Designed with clean restrained table rows — zero raw path typing required.
 */
@Composable
fun DesktopModelManagerView(
    state: DesktopUiState,
    strings: DesktopStrings.Strings,
    onLoadModel: (LlmModel) -> Unit,
    onUnloadModel: () -> Unit,
    onImportGguf: (File) -> Unit,
    onAddModelFolder: (File) -> Unit,
    onRemoveModelFolder: (String) -> Unit,
    onRescan: () -> Unit,
    onDeleteLocalModel: (DiscoveredLocalModel) -> Unit,
    onAssignDrafter: (LlmModel, File?) -> Unit = { _, _ -> },
    onLookupHf: (String) -> Unit,
    onDownloadCatalog: (RecommendedModel) -> Unit,
    onDownloadRemote: (RemoteGgufEntry) -> Unit,
    onCancelDownload: (String) -> Unit,
    initialTab: ModelManagerTab = ModelManagerTab.INSTALLED,
    modifier: Modifier = Modifier
) {
    var tab by remember { mutableStateOf(initialTab) }
    var search by remember { mutableStateOf("") }
    var deleteCandidate by remember { mutableStateOf<DiscoveredLocalModel?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(GlassTheme.colors.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 960.dp)
                .fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 22.dp)
        ) {
            // Header row: title + hardware + quick actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    GText(
                        text = strings.modelsTitle,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = GlassTheme.colors.onBackground
                    )
                    GText(
                        text = "${state.hardware.summaryLine} · ${state.prefs.computeBackend.label}",
                        style = GlassTheme.type.labelSmall.copy(fontFamily = OffconFonts.mono),
                        color = GlassTheme.colors.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DesktopSecondaryButton(onClick = {
                        NativeFilePicker.pickFile(strings.importGguf, directoriesOnly = false)?.let(onImportGguf)
                    }) {
                        GIcon(GIcons.Add, contentDescription = null, modifier = Modifier.size(14.dp), tint = GlassTheme.colors.onSurface)
                        Spacer(modifier = Modifier.width(5.dp))
                        GText(strings.importGguf, fontSize = 12.sp, color = GlassTheme.colors.onSurface)
                    }
                    DesktopSecondaryButton(onClick = onRescan) {
                        GIcon(GIcons.Refresh, contentDescription = null, modifier = Modifier.size(14.dp), tint = GlassTheme.colors.onSurface)
                        Spacer(modifier = Modifier.width(5.dp))
                        GText(strings.rescan, fontSize = 12.sp, color = GlassTheme.colors.onSurface)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DesktopSegmentedControl(
                    options = listOf(
                        ModelManagerTab.INSTALLED to "${strings.modelsTabInstalled} (${state.discoveredModels.size})",
                        ModelManagerTab.CATALOG to strings.modelsTabCatalog,
                        ModelManagerTab.FOLDERS to strings.modelsTabStorage
                    ),
                    selected = tab,
                    onSelect = { tab = it }
                )
                if (tab == ModelManagerTab.INSTALLED) {
                    DesktopInputField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = strings.searchModelsHint,
                        modifier = Modifier.width(280.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Crossfade(
                targetState = tab,
                animationSpec = tween(150),
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) { currentTab ->
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (currentTab) {
                        ModelManagerTab.INSTALLED -> InstalledModelsSection(
                            state = state,
                            strings = strings,
                            filter = search,
                            onLoad = onLoadModel,
                            onUnload = onUnloadModel,
                            onRequestDelete = { deleteCandidate = it },
                            onAssignDrafter = onAssignDrafter,
                            onGoToCatalog = { tab = ModelManagerTab.CATALOG }
                        )
                        ModelManagerTab.CATALOG -> ModelCatalogDownloadSection(
                            state = state,
                            strings = strings,
                            onLookupHf = onLookupHf,
                            onDownloadCatalog = onDownloadCatalog,
                            onDownloadRemote = onDownloadRemote,
                            onCancelDownload = onCancelDownload,
                            onLoadModel = onLoadModel
                        )
                        ModelManagerTab.FOLDERS -> ModelFoldersSection(
                            state = state,
                            strings = strings,
                            onAddFolder = onAddModelFolder,
                            onRemoveFolder = onRemoveModelFolder
                        )
                    }
                }
            }
        }

        deleteCandidate?.let { target ->
            GDialog(
                onDismissRequest = { deleteCandidate = null },
                title = { GText(strings.deleteModelTitle, style = GlassTheme.type.titleSmall) },
                text = { GText("${target.model.name}\n\n${strings.deleteModelBody}", style = GlassTheme.type.bodySmall, color = GlassTheme.colors.onSurfaceVariant) },
                confirmButton = {
                    val textColor = GlassTheme.colors.error
                    GTextButton(onClick = { onDeleteLocalModel(target); deleteCandidate = null }) { GText(strings.delete, color = textColor) }
                },
                dismissButton = {
                    GTextButton(onClick = { deleteCandidate = null }) { GText(strings.cancel) }
                }
            )
        }
    }
}

@Composable
private fun InstalledModelsSection(
    state: DesktopUiState,
    strings: DesktopStrings.Strings,
    filter: String,
    onLoad: (LlmModel) -> Unit,
    onUnload: () -> Unit,
    onRequestDelete: (DiscoveredLocalModel) -> Unit,
    onAssignDrafter: (LlmModel, File?) -> Unit,
    onGoToCatalog: () -> Unit
) {
    val filtered = remember(state.discoveredModels, filter) {
        val q = filter.trim()
        if (q.isEmpty()) state.discoveredModels
        else state.discoveredModels.filter {
            it.model.name.contains(q, true) || it.model.quantization.contains(q, true) || it.source.contains(q, true)
        }
    }

    if (filtered.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(GlassTheme.colors.surface)
                .border(1.dp, GlassTheme.colors.outline.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GText(strings.installedEmpty, fontSize = 13.sp, color = GlassTheme.colors.onSurfaceVariant)
            DesktopPrimaryButton(onClick = onGoToCatalog) {
                GText(strings.modelsTabCatalog, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(GlassTheme.colors.surface)
            .border(1.dp, GlassTheme.colors.outline.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
    ) {
        filtered.forEachIndexed { idx, item ->
            val isActive = state.activeModel?.localFilePath == item.file.absolutePath
            val fit = state.hardware.fitFor(item.file.length())
            val assignedDrafter = state.prefs.modelDrafterOverrides[item.file.absolutePath] ?: item.model.localMtpDrafterPath
            val drafterName = assignedDrafter?.let { File(it).name }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (isActive) GlassTheme.colors.surfaceVariant.copy(alpha = 0.45f) else Color.Transparent)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isActive && state.isModelLoaded -> Color(0xFF10B981)
                                isActive && state.isModelLoading -> Color(0xFFF59E0B)
                                else -> GlassTheme.colors.outline
                            }
                        )
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GText(
                            text = item.model.name,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = GlassTheme.colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        DesktopTag(item.model.quantization, mono = true)
                        DesktopTag(item.source)
                        if (item.model.hasMmproj) {
                            DesktopTag("Vision", tint = Color(0xFF38BDF8), background = Color(0x1F38BDF8))
                        }
                        if (assignedDrafter != null || item.model.supportsMtp) {
                            DesktopTag("MTP", tint = Color(0xFFA78BFA), background = Color(0x1FA78BFA))
                        }
                        FitLevelTag(fit, strings)
                    }
                    GText(
                        text = buildString {
                            append("${item.model.displaySize} · ${item.file.parentFile?.absolutePath.orEmpty()}")
                            if (drafterName != null) append(" · Drafter: $drafterName")
                        },
                        fontSize = 11.5.sp,
                        color = GlassTheme.colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = GlassTheme.type.labelSmall.copy(fontFamily = OffconFonts.mono)
                    )
                }

                DesktopSecondaryButton(onClick = {
                    NativeFilePicker.pickFile("드래프터 GGUF 선택 (MTP / Draft)", directoriesOnly = false)?.let { f ->
                        onAssignDrafter(item.model, f)
                    }
                }) {
                    GText(if (drafterName != null) "드래프터 변경" else "드래프터", fontSize = 11.5.sp, color = GlassTheme.colors.onSurface)
                }
                if (assignedDrafter != null) {
                    DesktopSecondaryButton(onClick = { onAssignDrafter(item.model, null) }) {
                        GText("해제", fontSize = 11.5.sp, color = GlassTheme.colors.onSurfaceVariant)
                    }
                }

                if (isActive && (state.isModelLoaded || state.isModelLoading)) {
                    DesktopSecondaryButton(onClick = onUnload) {
                        GText(strings.unloadModel, fontSize = 12.sp, color = GlassTheme.colors.onSurface)
                    }
                } else {
                    DesktopPrimaryButton(onClick = { onLoad(item.model) }) {
                        GText(strings.loadModel, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }

                if (item.managedByOffcon) {
                    DesktopSecondaryButton(onClick = { onRequestDelete(item) }) {
                        GIcon(GIcons.Delete, contentDescription = strings.delete, tint = GlassTheme.colors.error, modifier = Modifier.size(14.dp))
                    }
                }
            }
            if (idx < filtered.lastIndex) DesktopDivider()
        }
    }
}

@Composable
private fun ModelFoldersSection(
    state: DesktopUiState,
    strings: DesktopStrings.Strings,
    onAddFolder: (File) -> Unit,
    onRemoveFolder: (String) -> Unit
) {
    val totalGb = state.discoveredModels.sumOf { it.file.length() } / (1024.0 * 1024.0 * 1024.0)
    DesktopSectionGroup(
        title = strings.modelsTabStorage,
        description = String.format(Locale.US, "%.2f GB (%d GGUF)", totalGb, state.discoveredModels.size)
    ) {
        LocalModelScanner.defaultScanRoots().distinctBy { it.second.absolutePath }.forEach { (source, dir) ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    GText(source, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = GlassTheme.colors.onSurface)
                    GText(dir.absolutePath, fontSize = 12.sp, color = GlassTheme.colors.onSurfaceVariant, style = GlassTheme.type.labelSmall.copy(fontFamily = OffconFonts.mono))
                }
                DesktopTag(if (dir.isDirectory) "Active" else "Empty")
            }
        }
        if (state.prefs.customModelFolders.isNotEmpty()) {
            DesktopDivider()
            state.prefs.customModelFolders.forEach { path ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    GText(path, fontSize = 12.sp, color = GlassTheme.colors.onSurface, style = GlassTheme.type.labelSmall.copy(fontFamily = OffconFonts.mono), modifier = Modifier.weight(1f))
                    DesktopSecondaryButton(onClick = { onRemoveFolder(path) }) {
                        GText(strings.delete, fontSize = 11.5.sp, color = GlassTheme.colors.error)
                    }
                }
            }
        }
        DesktopSecondaryButton(onClick = {
            NativeFilePicker.pickFile(strings.addScanFolder, directoriesOnly = true)?.let(onAddFolder)
        }) {
            GIcon(GIcons.Add, contentDescription = null, modifier = Modifier.size(14.dp), tint = GlassTheme.colors.onSurface)
            Spacer(modifier = Modifier.width(6.dp))
            GText(strings.addScanFolder, fontSize = 12.sp, color = GlassTheme.colors.onSurface)
        }
    }
}

@Composable
internal fun FitLevelTag(fit: ModelFitLevel, strings: DesktopStrings.Strings) {
    when (fit) {
        ModelFitLevel.VRAM_FIT -> DesktopTag(strings.fitVram, tint = Color(0xFF10B981), background = Color(0x1F10B981))
        ModelFitLevel.SHARED_RAM_FIT -> DesktopTag(strings.fitRam, tint = Color(0xFFF59E0B), background = Color(0x1FF59E0B))
        ModelFitLevel.TIGHT_FIT -> DesktopTag(strings.fitTight, tint = Color(0xFFEF4444), background = Color(0x1FEF4444))
    }
}
