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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localllm.android.ui.glass.GLinearProgress
import com.localllm.android.ui.glass.GText
import com.localllm.android.ui.glass.GlassTheme
import com.localllm.desktop.engine.ApiEndpointFormat
import com.localllm.desktop.engine.DesktopEngineKind
import com.localllm.desktop.engine.EngineConnectionMode
import com.localllm.desktop.engine.EngineInstallOrigin
import com.localllm.desktop.hardware.ComputeBackend
import com.localllm.desktop.i18n.DesktopStrings
import com.localllm.desktop.state.DesktopPreferences
import com.localllm.desktop.state.DesktopUiState
import com.localllm.shared.ui.OffconFonts

/**
 * Multi-engine configuration pane inside Settings (`엔진 · GPU`):
 *  - Mode 1: Managed local subprocesses (`llama.cpp`, `PolyStrata`, `vLLM`)
 *  - Mode 2: 5 API endpoint formats (`Ollama`, `LM Studio`, `llama.cpp 기본`, `PolyStrata 기본`, `vLLM 기본`)
 */
@Composable
internal fun DesktopEngineSettingsPane(
    state: DesktopUiState,
    strings: DesktopStrings.Strings,
    onUpdatePrefs: ((DesktopPreferences) -> DesktopPreferences) -> Unit,
    onSwitchEngine: (DesktopEngineKind) -> Unit,
    onInstallEngine: (DesktopEngineKind) -> Unit = {},
    onSwitchConnectionMode: (EngineConnectionMode) -> Unit,
    onSelectEndpointFormat: (ApiEndpointFormat) -> Unit,
    onProbeEndpoint: () -> Unit,
    onSelectExternalModel: (String) -> Unit
) {
    var showApiKey by remember { mutableStateOf(false) }

    // Execution mode switcher
    DesktopSectionGroup(
        title = "실행 방식",
        description = "로컬 엔진 직접 실행(llama.cpp · Strata · PolyStrata · vLLM) 또는 실행 중인 로컬 API 엔드포인트에 바로 연결합니다."
    ) {
        DesktopSegmentedControl(
            options = listOf(
                EngineConnectionMode.MANAGED to "로컬 관리 실행",
                EngineConnectionMode.EXTERNAL_ENDPOINT to "API 엔드포인트 연결"
            ),
            selected = state.prefs.connectionMode,
            onSelect = onSwitchConnectionMode
        )
    }

    if (state.prefs.connectionMode == EngineConnectionMode.MANAGED) {
        val active = state.prefs.activeEngine
        val detected = state.detectedEngines[active]
        val detectedPath = detected?.binaryPath
        val installProg = state.engineInstallProgress?.takeIf { it.kind == active }

        DesktopSectionGroup(
            title = "추론 엔진 선택",
            description = "${active.summary} · ${state.hardware.summaryLine}"
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DesktopSegmentedControl(
                    options = DesktopEngineKind.entries.map { it to it.label },
                    selected = active,
                    onSelect = onSwitchEngine
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    when (detected?.origin) {
                        EngineInstallOrigin.BUNDLED -> DesktopTag("내장됨", tint = Color(0xFF10B981), background = Color(0x1F10B981))
                        EngineInstallOrigin.MANAGED -> DesktopTag("내장 설치됨", tint = Color(0xFF10B981), background = Color(0x1F10B981))
                        EngineInstallOrigin.SYSTEM, EngineInstallOrigin.CUSTOM -> DesktopTag("감지됨", tint = Color(0xFF38BDF8), background = Color(0x1F38BDF8))
                        else -> DesktopTag("미설치", tint = Color(0xFFF59E0B), background = Color(0x1FF59E0B))
                    }
                    if (detected?.isAvailable != true) {
                        DesktopPrimaryButton(
                            onClick = { onInstallEngine(active) },
                            enabled = installProg == null || installProg.isFinished
                        ) {
                            GText("원클릭 설치", fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }

            if (installProg != null) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    GText(
                        text = installProg.message,
                        fontSize = 12.sp,
                        color = if (installProg.isError) GlassTheme.colors.error else GlassTheme.colors.onSurfaceVariant
                    )
                    if (!installProg.isFinished) {
                        GLinearProgress(progress = installProg.fraction, height = 3.dp)
                    }
                }
            }

            DesktopDivider()
            when (active) {
                DesktopEngineKind.LLAMA_CPP -> {
                    GText(strings.gpuBackend, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = GlassTheme.colors.onSurface)
                    GDropdownField(
                        selectedLabel = state.prefs.computeBackend.label,
                        options = ComputeBackend.entries.map { it to it.label },
                        onSelect = { b -> onUpdatePrefs { it.copy(computeBackend = b) } }
                    )
                    EnginePathBrowseRow(
                        label = strings.binaryPath,
                        value = state.prefs.llamaServerBinaryPath,
                        placeholder = detectedPath ?: "/usr/local/bin/llama-server",
                        browseLabel = strings.browse,
                        onChange = { p -> onUpdatePrefs { it.copy(llamaServerBinaryPath = p) } },
                        onBrowse = { NativeFilePicker.pickFile(strings.binaryPath)?.absolutePath?.let { p -> onUpdatePrefs { it.copy(llamaServerBinaryPath = p) } } }
                    )
                    EnginePathBrowseRow(
                        label = strings.mmprojPath,
                        value = state.prefs.activeMmprojPath,
                        placeholder = "mmproj-*.gguf",
                        browseLabel = strings.browse,
                        onChange = { p -> onUpdatePrefs { it.copy(activeMmprojPath = p) } },
                        onBrowse = { NativeFilePicker.pickFile(strings.mmprojPath)?.absolutePath?.let { p -> onUpdatePrefs { it.copy(activeMmprojPath = p) } } }
                    )
                    EnginePathBrowseRow(
                        label = "드래프터 모델 (MTP / Speculative GGUF)",
                        value = state.prefs.activeDrafterPath,
                        placeholder = "mtp-*.gguf 또는 경량 드래프터 GGUF",
                        browseLabel = strings.browse,
                        onChange = { p -> onUpdatePrefs { it.copy(activeDrafterPath = p) } },
                        onBrowse = { NativeFilePicker.pickFile("드래프터 GGUF")?.absolutePath?.let { p -> onUpdatePrefs { it.copy(activeDrafterPath = p) } } }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            GText("MTP / 추측 디코딩 활성화", fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = GlassTheme.colors.onSurface)
                            GText("드래프터 또는 내장 MTP 헤드가 있으면 자동으로 활성화", fontSize = 11.5.sp, color = GlassTheme.colors.onSurfaceVariant)
                        }
                        DesktopSegmentedControl(
                            options = listOf(true to "켜짐", false to "꺼짐"),
                            selected = state.prefs.settings.enableMtp,
                            onSelect = { on -> onUpdatePrefs { it.copy(settings = it.settings.copy(enableMtp = on)) } }
                        )
                    }
                }

                DesktopEngineKind.STRATA -> {
                    EnginePathBrowseRow(
                        label = "Strata 실행 파일 (strata / strata.py)",
                        value = state.prefs.strataBinaryPath,
                        placeholder = detectedPath ?: "/usr/local/bin/strata",
                        browseLabel = strings.browse,
                        onChange = { p -> onUpdatePrefs { it.copy(strataBinaryPath = p) } },
                        onBrowse = { NativeFilePicker.pickFile("Strata")?.absolutePath?.let { p -> onUpdatePrefs { it.copy(strataBinaryPath = p) } } }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            GText("VRAM 예약 여유 (--vram-reserve-mib)", fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = GlassTheme.colors.onSurface)
                            GText("원본 Strata 계층형 MoE(VRAM/RAM/NVMe) 실행 시 남길 VRAM 크기(MiB)", fontSize = 11.5.sp, color = GlassTheme.colors.onSurfaceVariant)
                        }
                        DesktopSegmentedControl(
                            options = listOf(256 to "256", 512 to "512", 1024 to "1024", 2048 to "2048"),
                            selected = state.prefs.strataVramReserveMib,
                            onSelect = { mib -> onUpdatePrefs { it.copy(strataVramReserveMib = mib) } }
                        )
                    }
                }

                DesktopEngineKind.POLYSTRATA -> {
                    EnginePathBrowseRow(
                        label = "PolyStrata 실행 파일 (polystrata / polystrata.py)",
                        value = state.prefs.polystrataBinaryPath,
                        placeholder = detectedPath ?: "/usr/local/bin/polystrata",
                        browseLabel = strings.browse,
                        onChange = { p -> onUpdatePrefs { it.copy(polystrataBinaryPath = p) } },
                        onBrowse = { NativeFilePicker.pickFile("PolyStrata")?.absolutePath?.let { p -> onUpdatePrefs { it.copy(polystrataBinaryPath = p) } } }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            GText("VRAM 예약 여유 (--vram-reserve-mib)", fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = GlassTheme.colors.onSurface)
                            GText("계층형 MoE(VRAM/RAM/NVMe) 실행 시 OS/UI에 남길 VRAM 크기(MiB)", fontSize = 11.5.sp, color = GlassTheme.colors.onSurfaceVariant)
                        }
                        DesktopSegmentedControl(
                            options = listOf(256 to "256", 512 to "512", 1024 to "1024", 2048 to "2048"),
                            selected = state.prefs.polystrataVramReserveMib,
                            onSelect = { mib -> onUpdatePrefs { it.copy(polystrataVramReserveMib = mib) } }
                        )
                    }
                }

                DesktopEngineKind.VLLM -> {
                    EnginePathBrowseRow(
                        label = "vLLM 실행 파일 (vllm)",
                        value = state.prefs.vllmBinaryPath,
                        placeholder = detectedPath ?: "/usr/local/bin/vllm",
                        browseLabel = strings.browse,
                        onChange = { p -> onUpdatePrefs { it.copy(vllmBinaryPath = p) } },
                        onBrowse = { NativeFilePicker.pickFile("vLLM")?.absolutePath?.let { p -> onUpdatePrefs { it.copy(vllmBinaryPath = p) } } }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GText("Tensor Parallel GPU 수", fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = GlassTheme.colors.onSurface)
                        DesktopSegmentedControl(
                            options = listOf(1 to "1 GPU", 2 to "2 GPU", 4 to "4 GPU"),
                            selected = state.prefs.vllmTensorParallel,
                            onSelect = { tp -> onUpdatePrefs { it.copy(vllmTensorParallel = tp) } }
                        )
                    }
                }
            }
        }
    } else {
        val fmt = state.prefs.endpointFormat
        DesktopSectionGroup(
            title = "API 엔드포인트 형식 (6종)",
            description = "Ollama · LM Studio · 순정 4종(llama.cpp · mistral.rs · PolyStrata · vLLM) 프로토콜 중 선택해 연결합니다."
        ) {
            GDropdownField(
                selectedLabel = "${fmt.label}  (${fmt.chatPath})",
                options = ApiEndpointFormat.entries.map { it to "${it.label}  (${it.chatPath})" },
                onSelect = onSelectEndpointFormat
            )
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                GText("Base URL", fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = GlassTheme.colors.onSurface)
                DesktopInputField(
                    value = state.prefs.externalBaseUrl,
                    onValueChange = { u -> onUpdatePrefs { it.copy(externalBaseUrl = u) } },
                    placeholder = fmt.defaultBaseUrl,
                    mono = true,
                    modifier = Modifier.fillMaxWidth()
                )
                GText(
                    text = "Chat: POST ${fmt.chatPath}  ·  Models: GET ${fmt.modelsPath}",
                    fontSize = 11.5.sp,
                    style = GlassTheme.type.labelSmall.copy(fontFamily = OffconFonts.mono),
                    color = GlassTheme.colors.onSurfaceVariant
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                GText("API Key (선택)", fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = GlassTheme.colors.onSurface)
                DesktopInputField(
                    value = state.prefs.externalApiKey,
                    onValueChange = { k -> onUpdatePrefs { it.copy(externalApiKey = k) } },
                    placeholder = "선택 사항 (암호화 저장)",
                    mono = true,
                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailing = {
                        GText(
                            text = if (showApiKey) strings.hide else strings.show,
                            fontSize = 11.5.sp,
                            color = GlassTheme.colors.onSurfaceVariant,
                            modifier = Modifier.pointerHoverIcon(PointerIcon.Hand).clickable { showApiKey = !showApiKey }
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DesktopPrimaryButton(onClick = onProbeEndpoint, enabled = !state.isProbingEndpoint) {
                    GText(if (state.isProbingEndpoint) "확인 중…" else "연결 테스트 · 모델 조회", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
                state.endpointProbe?.let { res ->
                    DesktopTag(
                        text = res.message,
                        tint = if (res.ok) Color(0xFF10B981) else Color(0xFFEF4444),
                        background = if (res.ok) Color(0x1F10B981) else Color(0x1FEF4444)
                    )
                }
            }

            val remoteModels = state.endpointProbe?.models.orEmpty()
            if (remoteModels.isNotEmpty()) {
                DesktopDivider()
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    remoteModels.take(6).forEach { m ->
                        val active = state.activeModel?.id == m
                        val inter = remember { MutableInteractionSource() }
                        val hov by inter.collectIsHoveredAsState()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active || hov) GlassTheme.colors.surfaceVariant else Color.Transparent)
                                .hoverable(inter)
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable(interactionSource = inter, indication = null) { onSelectExternalModel(m) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GText(m, fontSize = 12.sp, style = GlassTheme.type.bodySmall.copy(fontFamily = OffconFonts.mono), color = GlassTheme.colors.onSurface)
                            if (active) DesktopTag(strings.loadedBadge, tint = Color(0xFF10B981), background = Color(0x1F10B981))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EnginePathBrowseRow(
    label: String,
    value: String,
    placeholder: String,
    browseLabel: String,
    onChange: (String) -> Unit,
    onBrowse: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        GText(label, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = GlassTheme.colors.onSurface)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            DesktopInputField(value = value, onValueChange = onChange, placeholder = placeholder, mono = true, modifier = Modifier.weight(1f))
            DesktopSecondaryButton(onClick = onBrowse) {
                GText(browseLabel, fontSize = 12.sp, color = GlassTheme.colors.onSurface)
            }
        }
    }
}
