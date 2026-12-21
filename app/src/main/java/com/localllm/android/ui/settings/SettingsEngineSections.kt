package com.localllm.android.ui.settings

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localllm.android.R
import com.localllm.android.memory.MemoryGuardStore
import com.localllm.android.model.GenerationSettings
import com.localllm.android.model.KvCacheQuantization
import com.localllm.android.model.ModelRuntimeType
import com.localllm.android.ui.MainViewModel
import com.localllm.android.ui.glass.GFilterChip
import com.localllm.android.ui.glass.GIcon
import com.localllm.android.ui.glass.GIcons
import com.localllm.android.ui.glass.GSlider
import com.localllm.android.ui.glass.GSwitch
import com.localllm.android.ui.glass.GText
import com.localllm.android.ui.glass.GTextButton
import com.localllm.android.ui.glass.GlassTheme
import com.localllm.android.ui.glass.GlassMotion
import com.localllm.android.ui.glass.LocalSeaGlassMode
import com.localllm.android.ui.glass.SeaGlassPreset
import com.localllm.android.ui.glass.SeaGlassRole
import com.localllm.android.ui.glass.seaGlassPalette
import com.localllm.android.ui.glass.seaGlassStyle
import dev.mttmcknn.seaglass.SeaGlassShape
import dev.mttmcknn.seaglass.seaGlass
import java.util.Locale

@Composable
internal fun SettingsCard(
    title: String,
    icon: ImageVector,
    accentRole: SeaGlassRole = SeaGlassRole.Primary,
    content: @Composable () -> Unit
) {
    val isSeaGlass = LocalSeaGlassMode.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(tween(GlassMotion.StandardMs))
            .clip(RoundedCornerShape(14.dp))
            .background(GlassTheme.colors.surface)
            .border(1.dp, GlassTheme.colors.outline, RoundedCornerShape(14.dp))
            .padding(16.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isSeaGlass) {
                    val badgeTone = seaGlassPalette(accentRole)
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .seaGlass(
                                style = seaGlassStyle(SeaGlassPreset.Subtle).copy(elevation = 2.dp),
                                palette = badgeTone,
                                shape = SeaGlassShape.Disc
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        GIcon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = badgeTone.ink,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                } else {
                    GIcon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = GlassTheme.colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                GText(
                    text = title,
                    style = GlassTheme.type.titleMedium,
                    color = GlassTheme.colors.onSurface
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
internal fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    extraNote: String? = null,
    extraNoteHighlighted: Boolean = false,
    activeRole: SeaGlassRole = SeaGlassRole.Secondary
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            GText(title, style = GlassTheme.type.bodyMedium)
            GText(subtitle, fontSize = 12.sp, color = GlassTheme.colors.onSurfaceVariant)
            if (extraNote != null) {
                GText(
                    text = extraNote,
                    fontSize = 11.sp,
                    color = if (extraNoteHighlighted) GlassTheme.colors.primary else GlassTheme.colors.onSurfaceVariant
                )
            }
        }
        GSwitch(checked = checked, onCheckedChange = onCheckedChange, activeRole = activeRole)
    }
}

@Composable
internal fun RuntimeSettingsSection(
    runtime: ModelRuntimeType,
    onSwitchRuntime: (ModelRuntimeType) -> Unit
) {
    SettingsCard(
        title = stringResource(R.string.settings_runtime_title),
        icon = GIcons.Memory,
        accentRole = SeaGlassRole.Primary
    ) {
        GText(
            text = stringResource(R.string.settings_runtime_desc),
            style = GlassTheme.type.bodySmall,
            color = GlassTheme.colors.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GFilterChip(
                selected = runtime == ModelRuntimeType.LLAMA_CPP,
                onClick = { onSwitchRuntime(ModelRuntimeType.LLAMA_CPP) },
                label = { GText("llama.cpp (GGUF)", fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.weight(1f).fillMaxHeight(),
                selectedRole = SeaGlassRole.Primary
            )
            GFilterChip(
                selected = runtime == ModelRuntimeType.LITE_RT,
                onClick = { onSwitchRuntime(ModelRuntimeType.LITE_RT) },
                label = { GText("LiteRT LM (NPU)", fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.weight(1f).fillMaxHeight(),
                selectedRole = SeaGlassRole.Tertiary
            )
        }
    }
}

@Composable
internal fun HardwareSettingsSection(
    settings: GenerationSettings,
    llamaGpuOffloadAvailable: Boolean,
    onUpdateSettings: (GenerationSettings) -> Unit
) {
    SettingsCard(
        title = stringResource(R.string.settings_performance_title),
        icon = GIcons.Bolt,
        accentRole = SeaGlassRole.Warm
    ) {
        SettingToggleRow(
            title = stringResource(R.string.settings_mtp_title),
            subtitle = stringResource(R.string.settings_mtp_desc),
            checked = settings.enableMtp,
            onCheckedChange = { onUpdateSettings(settings.copy(enableMtp = it)) },
            activeRole = SeaGlassRole.Warm
        )
        Spacer(modifier = Modifier.height(10.dp))
        SettingToggleRow(
            title = stringResource(R.string.settings_indexing_title),
            subtitle = stringResource(R.string.settings_indexing_desc),
            checked = settings.enableIndexingAcceleration,
            onCheckedChange = { onUpdateSettings(settings.copy(enableIndexingAcceleration = it)) },
            activeRole = SeaGlassRole.Secondary
        )
        Spacer(modifier = Modifier.height(10.dp))
        SettingToggleRow(
            title = stringResource(R.string.settings_metrics_title),
            subtitle = stringResource(R.string.settings_metrics_desc),
            checked = settings.showPerformanceMetrics,
            onCheckedChange = { onUpdateSettings(settings.copy(showPerformanceMetrics = it)) },
            activeRole = SeaGlassRole.Primary
        )
        Spacer(modifier = Modifier.height(10.dp))
        SettingToggleRow(
            title = stringResource(R.string.settings_gpu_title),
            subtitle = stringResource(R.string.settings_gpu_desc),
            extraNote = stringResource(
                if (llamaGpuOffloadAvailable) R.string.settings_llama_gpu_available
                else R.string.settings_llama_gpu_unavailable
            ),
            extraNoteHighlighted = llamaGpuOffloadAvailable,
            checked = settings.enableGpuAcceleration,
            onCheckedChange = { onUpdateSettings(settings.copy(enableGpuAcceleration = it)) },
            activeRole = SeaGlassRole.Warm
        )
    }
}

@Composable
internal fun MemoryGuardSettingsSection(
    memoryGuardState: MainViewModel.MemoryGuardUiState,
    onSetEnabled: (Boolean) -> Unit,
    onViewLog: () -> Unit,
    onReset: () -> Unit
) {
    SettingsCard(
        title = stringResource(R.string.settings_memory_title),
        icon = GIcons.Info,
        accentRole = SeaGlassRole.Secondary
    ) {
        GText(
            text = stringResource(R.string.settings_memory_desc),
            style = GlassTheme.type.bodySmall,
            color = GlassTheme.colors.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        SettingToggleRow(
            // The switch controls automatic reduction; the level is status, not a label.
            // A title of "Current level: 0 / 4" next to an on/off switch read as if the
            // switch changed the level, and the localized "Automatic reduction" string
            // existed but was never used.
            title = stringResource(R.string.settings_memory_auto),
            subtitle = memoryLevelDescription(memoryGuardState.level),
            extraNote = stringResource(
                R.string.settings_memory_level,
                memoryGuardState.level,
                MemoryGuardStore.MAX_LEVEL
            ),
            checked = memoryGuardState.enabled,
            onCheckedChange = onSetEnabled
        )

        Spacer(modifier = Modifier.height(10.dp))
        GText(stringResource(R.string.settings_memory_incidents), style = GlassTheme.type.bodyMedium)
        val incidents = memoryGuardState.incidents
        if (incidents.isEmpty()) {
            GText(
                text = stringResource(R.string.settings_memory_no_incidents),
                fontSize = 12.sp,
                color = GlassTheme.colors.onSurfaceVariant
            )
        } else {
            incidents.takeLast(3).reversed().forEach { incident ->
                GText(
                    text = "• ${incident.cause} — ${incident.detail}",
                    fontSize = 11.sp,
                    color = GlassTheme.colors.onSurfaceVariant,
                    maxLines = 2
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GTextButton(onClick = onViewLog) {
                GText(stringResource(R.string.settings_memory_view_log), color = GlassTheme.colors.primary)
            }
            GTextButton(onClick = onReset) {
                GText(stringResource(R.string.settings_memory_reset), color = GlassTheme.colors.primary)
            }
        }
    }
}

@Composable
internal fun KvCacheSettingsSection(
    settings: GenerationSettings,
    onUpdateSettings: (GenerationSettings) -> Unit
) {
    SettingsCard(
        title = stringResource(R.string.settings_kv_title),
        icon = GIcons.Tune,
        accentRole = SeaGlassRole.Warm
    ) {
        GText(
            text = stringResource(R.string.settings_kv_desc),
            style = GlassTheme.type.bodySmall,
            color = GlassTheme.colors.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            KvCacheQuantization.entries.forEach { option ->
                GFilterChip(
                    selected = settings.kvCacheQuantization == option,
                    onClick = { onUpdateSettings(settings.copy(kvCacheQuantization = option)) },
                    label = { GText(option.label, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    selectedRole = SeaGlassRole.Warm
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        SettingToggleRow(
            title = stringResource(R.string.settings_oom_bypass_title),
            subtitle = stringResource(R.string.settings_oom_bypass_desc),
            checked = settings.ignoreMemoryLimits,
            onCheckedChange = { onUpdateSettings(settings.copy(ignoreMemoryLimits = it)) },
            activeRole = SeaGlassRole.Error
        )
        if (settings.ignoreMemoryLimits) {
            Spacer(modifier = Modifier.height(6.dp))
            GText(
                text = stringResource(R.string.settings_oom_bypass_warning),
                fontSize = 11.sp,
                color = GlassTheme.colors.error
            )
        }
    }
}

@Composable
internal fun SamplingSettingsSection(
    settings: GenerationSettings,
    onUpdateSettings: (GenerationSettings) -> Unit
) {
    SettingsCard(
        title = stringResource(R.string.settings_params_title),
        icon = GIcons.Tune,
        accentRole = SeaGlassRole.Tertiary
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            GText(stringResource(R.string.settings_context_window))
            GText(
                text = stringResource(R.string.settings_context_window_value, settings.contextWindow),
                style = GlassTheme.type.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                color = GlassTheme.colors.primary
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(2048, 4096, 8192, 16384).forEach { ctx ->
                GFilterChip(
                    selected = settings.contextWindow == ctx,
                    onClick = { onUpdateSettings(settings.copy(contextWindow = ctx)) },
                    label = { GText("$ctx", fontSize = 12.sp, maxLines = 1) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    selectedRole = SeaGlassRole.Tertiary
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            GText(stringResource(R.string.settings_temperature))
            GText(
                text = String.format(Locale.US, "%.2f", settings.temperature),
                style = GlassTheme.type.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                color = GlassTheme.colors.primary
            )
        }
        GSlider(
            value = settings.temperature,
            onValueChange = { onUpdateSettings(settings.copy(temperature = it)) },
            valueRange = 0.0f..1.5f,
            steps = 14
        )

        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            GText(stringResource(R.string.settings_top_p_sampling))
            GText(
                text = String.format(Locale.US, "%.2f", settings.topP),
                style = GlassTheme.type.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                color = GlassTheme.colors.primary
            )
        }
        GSlider(
            value = settings.topP,
            onValueChange = { onUpdateSettings(settings.copy(topP = it)) },
            valueRange = 0.1f..1.0f,
            steps = 9
        )

        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            GText(stringResource(R.string.settings_top_k))
            GText(
                text = "${settings.topK}",
                style = GlassTheme.type.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                color = GlassTheme.colors.primary
            )
        }
        GSlider(
            value = settings.topK.toFloat(),
            onValueChange = { onUpdateSettings(settings.copy(topK = it.toInt())) },
            valueRange = 10f..100f,
            steps = 9
        )
    }
}

@Composable
private fun memoryLevelDescription(level: Int): String = stringResource(
    when (level) {
        0 -> R.string.settings_memory_level_0
        1 -> R.string.settings_memory_level_1
        2 -> R.string.settings_memory_level_2
        3 -> R.string.settings_memory_level_3
        else -> R.string.settings_memory_level_4
    }
)
