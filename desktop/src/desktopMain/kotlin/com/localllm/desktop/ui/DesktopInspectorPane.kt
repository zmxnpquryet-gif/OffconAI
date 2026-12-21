package com.localllm.desktop.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localllm.android.model.LlmModel
import com.localllm.android.ui.glass.GIcon
import com.localllm.android.ui.glass.GIcons
import com.localllm.android.ui.glass.GReasoningEffortControl
import com.localllm.android.ui.glass.GSlider
import com.localllm.android.ui.glass.GText
import com.localllm.android.ui.glass.GTextField
import com.localllm.android.ui.glass.GlassTheme
import com.localllm.android.ui.glass.pressScale
import com.localllm.desktop.hardware.ComputeBackend
import com.localllm.desktop.i18n.DesktopStrings
import com.localllm.desktop.mcp.ToolApprovalScope
import com.localllm.desktop.state.DesktopPreferences
import com.localllm.desktop.state.DesktopUiState
import com.localllm.desktop.state.InspectorTab
import com.localllm.shared.ui.OffconFonts
import java.io.File
import java.util.Locale

/**
 * 340dp right collapsible inspector (closed by default).
 * Switches between:
 *  - Model / Sampling & System Prompt
 *  - RAG Evidence Chunks (with file/line citations and neural/FTS5 badge)
 *  - Tools / Artifacts / Inline Diff Approval
 */
@Composable
fun DesktopInspectorPane(
    state: DesktopUiState,
    strings: DesktopStrings.Strings,
    onSelectTab: (InspectorTab) -> Unit,
    onClose: () -> Unit,
    onSelectModel: (LlmModel) -> Unit,
    onAssignDrafter: (LlmModel, File?) -> Unit = { _, _ -> },
    onUpdatePrefs: ((DesktopPreferences) -> DesktopPreferences) -> Unit,
    onResolveDiff: (String, ToolApprovalScope) -> Unit
) {
    Column(
        modifier = Modifier
            .width(344.dp)
            .fillMaxHeight()
            .background(GlassTheme.colors.surface)
            .padding(14.dp)
    ) {
        // Tab bar + close
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(
                InspectorTab.MODEL to strings.inspectorModelTab,
                InspectorTab.RAG to strings.inspectorRagTab,
                InspectorTab.TOOLS_DIFF to strings.inspectorToolsTab
            ).forEach { (tab, label) ->
                val selected = state.inspectorTab == tab
                val interaction = remember { MutableInteractionSource() }
                val hovered by interaction.collectIsHoveredAsState()
                val tabBg by animateColorAsState(
                    when {
                        selected -> GlassTheme.colors.primary.copy(alpha = 0.16f)
                        hovered -> GlassTheme.colors.surfaceVariant
                        else -> Color.Transparent
                    },
                    animationSpec = tween(120)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .pressScale(interaction, pressedScale = 0.97f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(tabBg)
                        .hoverable(interaction)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(interactionSource = interaction, indication = null) { onSelectTab(tab) }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    GText(
                        text = label,
                        style = GlassTheme.type.labelSmall,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) GlassTheme.colors.primary else GlassTheme.colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            val closeInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .pressScale(closeInteraction, pressedScale = 0.94f)
                    .clip(RoundedCornerShape(8.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(interactionSource = closeInteraction, indication = null, onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                GIcon(GIcons.Close, contentDescription = null, tint = GlassTheme.colors.onSurfaceVariant, modifier = Modifier.size(15.dp))
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(GlassTheme.colors.outline.copy(alpha = 0.35f)))
        Spacer(modifier = Modifier.height(12.dp))

        Crossfade(
            targetState = state.inspectorTab,
            animationSpec = tween(150),
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) { currentTab ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (currentTab) {
                    InspectorTab.MODEL -> ModelInspectorContent(state, strings, onSelectModel, onAssignDrafter, onUpdatePrefs)
                    InspectorTab.RAG -> RagInspectorContent(state, strings)
                    InspectorTab.TOOLS_DIFF -> ToolsInspectorContent(state, strings, onResolveDiff)
                }
            }
        }
    }
}

@Composable
private fun ModelInspectorContent(
    state: DesktopUiState,
    strings: DesktopStrings.Strings,
    onSelectModel: (LlmModel) -> Unit,
    onAssignDrafter: (LlmModel, File?) -> Unit,
    onUpdatePrefs: ((DesktopPreferences) -> DesktopPreferences) -> Unit
) {
    val s = state.prefs.settings
    GText(strings.model, style = GlassTheme.type.labelMedium, color = GlassTheme.colors.onSurface)
    val modelOptions = state.discoveredModels.map { it.model to "${it.model.name} (${it.source})" }
    GDropdownField(
        selectedLabel = state.activeModel?.name ?: strings.noModelLoaded,
        options = modelOptions,
        onSelect = onSelectModel
    )

    state.activeModel?.let { model ->
        val assigned = state.prefs.modelDrafterOverrides[model.localFilePath.orEmpty()]
            ?: model.localMtpDrafterPath
            ?: state.prefs.activeDrafterPath.takeIf { it.isNotBlank() }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                GText("MTP 드래프터", style = GlassTheme.type.labelMedium, color = GlassTheme.colors.onSurface)
                GText(
                    text = assigned?.let { File(it).name } ?: if (model.supportsMtp) "내장 MTP 헤드" else "지정 안 됨",
                    style = GlassTheme.type.labelSmall.copy(fontFamily = OffconFonts.mono),
                    color = GlassTheme.colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DesktopSecondaryButton(onClick = {
                    NativeFilePicker.pickFile("드래프터 GGUF")?.let { f -> onAssignDrafter(model, f) }
                }) { GText(strings.browse, fontSize = 11.sp, color = GlassTheme.colors.onSurface) }
                if (assigned != null) {
                    DesktopSecondaryButton(onClick = { onAssignDrafter(model, null) }) {
                        GText("×", fontSize = 11.sp, color = GlassTheme.colors.onSurfaceVariant)
                    }
                }
            }
        }
    }

    GText(strings.gpuBackend, style = GlassTheme.type.labelMedium, color = GlassTheme.colors.onSurface)
    GDropdownField(
        selectedLabel = state.prefs.computeBackend.label,
        options = ComputeBackend.entries.map { it to it.label },
        onSelect = { backend -> onUpdatePrefs { it.copy(computeBackend = backend) } }
    )

    SliderRow(
        label = strings.temperature,
        valueText = String.format(Locale.US, "%.2f", s.temperature),
        value = s.temperature,
        range = 0f..1.5f,
        onValueChange = { v -> onUpdatePrefs { it.copy(settings = it.settings.copy(temperature = v)) } }
    )
    SliderRow(
        label = strings.topP,
        valueText = String.format(Locale.US, "%.2f", s.topP),
        value = s.topP,
        range = 0.1f..1.0f,
        onValueChange = { v -> onUpdatePrefs { it.copy(settings = it.settings.copy(topP = v)) } }
    )
    SliderRow(
        label = strings.contextWindow,
        valueText = "${s.contextWindow} tok",
        value = s.contextWindow.toFloat(),
        range = 2048f..32768f,
        onValueChange = { v -> onUpdatePrefs { it.copy(settings = it.settings.copy(contextWindow = (v / 1024).toInt() * 1024)) } }
    )
    SliderRow(
        label = strings.gpuLayers,
        valueText = "${s.gpuLayers}",
        value = s.gpuLayers.toFloat(),
        range = 0f..99f,
        onValueChange = { v -> onUpdatePrefs { it.copy(settings = it.settings.copy(gpuLayers = v.toInt())) } }
    )
    GReasoningEffortControl(
        effort = s.reasoningEffort,
        onEffortChange = { v ->
            onUpdatePrefs { it.copy(settings = it.settings.copy(reasoningEffort = v)) }
        }
    )

    GTextField(
        value = state.prefs.systemPrompt,
        onValueChange = { text -> onUpdatePrefs { it.copy(systemPrompt = text) } },
        label = { GText(strings.systemPrompt, style = GlassTheme.type.labelMedium) },
        minLines = 3,
        maxLines = 6,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            GText(label, style = GlassTheme.type.labelMedium, color = GlassTheme.colors.onSurface)
            GText(valueText, style = GlassTheme.type.labelSmall.copy(fontFamily = OffconFonts.mono), color = GlassTheme.colors.primary)
        }
        GSlider(value = value, onValueChange = onValueChange, valueRange = range)
    }
}

@Composable
private fun RagInspectorContent(state: DesktopUiState, strings: DesktopStrings.Strings) {
    if (state.ragEvidence.isEmpty()) {
        GText(strings.ragEmpty, style = GlassTheme.type.bodySmall, color = GlassTheme.colors.onSurfaceVariant)
        return
    }
    state.ragEvidence.forEach { chunk ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(GlassTheme.colors.background.copy(alpha = 0.65f))
                .border(1.dp, GlassTheme.colors.outline.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                .padding(10.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                GText(
                    text = "${chunk.fileName} · ${chunk.lineRange}",
                    style = GlassTheme.type.labelSmall.copy(fontFamily = OffconFonts.mono),
                    color = GlassTheme.colors.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                GText(
                    text = String.format(Locale.US, "%.0f%% %s", chunk.score * 100f, if (chunk.usedNeuralEmbedding) "Neural" else "Hybrid"),
                    fontSize = 10.sp,
                    color = GlassTheme.colors.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            GText(
                text = chunk.snippet,
                style = GlassTheme.type.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
                color = GlassTheme.colors.onSurface
            )
        }
    }
}

@Composable
private fun ToolsInspectorContent(
    state: DesktopUiState,
    strings: DesktopStrings.Strings,
    onResolveDiff: (String, ToolApprovalScope) -> Unit
) {
    if (state.pendingApprovals.isEmpty()) {
        GText(strings.toolsEmpty, style = GlassTheme.type.bodySmall, color = GlassTheme.colors.onSurfaceVariant)
        return
    }
    state.pendingApprovals.forEach { item ->
        InlineDiffApprovalCard(
            item = item,
            strings = strings,
            onResolve = { scope -> onResolveDiff(item.id, scope) }
        )
    }
}
