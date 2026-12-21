package com.localllm.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localllm.android.ui.glass.GButton
import com.localllm.android.ui.glass.GFilterChip
import com.localllm.android.ui.glass.GIcon
import com.localllm.android.ui.glass.GIcons
import com.localllm.android.ui.glass.GOutlineButton
import com.localllm.android.ui.glass.GReasoningEffortControl
import com.localllm.android.ui.glass.GSwitch
import com.localllm.android.ui.glass.GText
import com.localllm.android.ui.glass.GlassTheme
import com.localllm.android.ui.glass.SeaGlassPreset
import com.localllm.android.ui.glass.SeaGlassRole
import com.localllm.android.ui.glass.seaGlassPalette
import com.localllm.android.ui.glass.seaGlassStyle
import com.localllm.shared.ui.seaglass.sheet.SeaGlassDesignSheetScreen
import dev.mttmcknn.seaglass.SeaGlassShape
import dev.mttmcknn.seaglass.seaGlass
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Mobile dark & light Sea Glass visual snapshots reproducing phone Settings & Design Sheet layouts.
 */
class SeaGlassMobileSnapshotTest {

    @Test
    fun renderMobileDarkSeaGlassSnapshots() {
        renderScene("14_seaglass_design_sheet_mobile_dark.png", width = 360, height = 844) {
            SeaGlassDesignSheetScreen(
                initialDark = true,
                animated = false,
                onBack = {}
            )
        }
        renderScene("15_seaglass_settings_mobile_dark.png", width = 360, height = 844) {
            GlassTheme(darkModePreference = "dark", themeColorName = "seaglass") {
                MobileSettingsPreview()
            }
        }
        renderScene("16_seaglass_settings_mobile_light.png", width = 360, height = 844) {
            GlassTheme(darkModePreference = "light", themeColorName = "seaglass") {
                MobileSettingsPreview()
            }
        }
    }

    @Test
    fun renderReasoningEffortSnapshots() {
        listOf(true to "dark", false to "light").forEach { (dark, label) ->
            renderScene("17_seaglass_reasoning_${label}.png", width = 360, height = 420) {
                GlassTheme(
                    darkModePreference = if (dark) "dark" else "light",
                    themeColorName = "seaglass"
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(GlassTheme.colors.background)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        PreviewCard("추론 조절", GIcons.Psychology, SeaGlassRole.Tertiary) {
                            GReasoningEffortControl(
                                effort = if (dark) 0.5f else 0.8f,
                                onEffortChange = {}
                            )
                        }
                    }
                }
            }
        }
    }

    private fun renderScene(
        fileName: String,
        width: Int,
        height: Int,
        content: @Composable () -> Unit
    ) = runBlocking {
        val scene = ImageComposeScene(
            width = width,
            height = height,
            density = Density(1f),
            coroutineContext = coroutineContext,
            content = content
        )
        try {
            val image = scene.render()
            val bytes = image.encodeToData(EncodedImageFormat.PNG)?.bytes
                ?: error("Failed to encode $fileName")
            val outDir = File("build/visual-snapshots").apply { mkdirs() }
            val outFile = File(outDir, fileName)
            outFile.writeBytes(bytes)
            assertTrue("$fileName must be written (>10KB), got ${bytes.size}", outFile.isFile && bytes.size > 10_000)
        } finally {
            scene.close()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MobileSettingsPreview() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GlassTheme.colors.background)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        PreviewCard("모델 다운로드 소스", GIcons.CloudDownload, SeaGlassRole.Primary) {
            GText(
                text = "Hugging Face 공식과 hf-mirror.com 미러 사이를 전환합니다.",
                style = GlassTheme.type.bodySmall,
                color = GlassTheme.colors.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GFilterChip(
                    selected = true,
                    onClick = {},
                    label = { GText("Hugging Face 공식", fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    selectedRole = SeaGlassRole.Primary
                )
                GFilterChip(
                    selected = false,
                    onClick = {},
                    label = { GText("hf-mirror.com 미러", fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    selectedRole = SeaGlassRole.Secondary
                )
            }
        }

        PreviewCard("UI 테마 및 다크/화이트 모드", GIcons.Palette, SeaGlassRole.Tertiary) {
            GText("화면 모드 (Dark / Light Mode)", style = GlassTheme.type.bodyMedium)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GFilterChip(
                    selected = true,
                    onClick = {},
                    label = { GText("다크 모드", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { GIcon(GIcons.DarkMode, contentDescription = null, modifier = Modifier.size(14.dp)) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    selectedRole = SeaGlassRole.Tertiary
                )
                GFilterChip(
                    selected = false,
                    onClick = {},
                    label = { GText("화이트 모드", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { GIcon(GIcons.LightMode, contentDescription = null, modifier = Modifier.size(14.dp)) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    selectedRole = SeaGlassRole.Warm
                )
                GFilterChip(
                    selected = false,
                    onClick = {},
                    label = { GText("시스템 설정", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    selectedRole = SeaGlassRole.Primary
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            GOutlineButton(onClick = {}, role = SeaGlassRole.Tertiary) {
                GText("Sea Glass 디자인 시트 열기")
            }
        }

        PreviewCard("다국어 설정 (Language)", GIcons.Language, SeaGlassRole.Secondary) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    Triple("시스템 기본값", true, SeaGlassRole.Secondary),
                    Triple("English", false, SeaGlassRole.Primary),
                    Triple("한국어", false, SeaGlassRole.Tertiary),
                    Triple("中文", false, SeaGlassRole.Warm)
                ).forEach { (label, selected, role) ->
                    GFilterChip(
                        selected = selected,
                        onClick = {},
                        label = { GText(label, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        selectedRole = role
                    )
                }
            }
        }

        PreviewCard("KV 캐시 & 성능", GIcons.Tune, SeaGlassRole.Warm) {
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GFilterChip(
                    selected = true,
                    onClick = {},
                    label = { GText("Q8_0", fontSize = 13.sp, maxLines = 1) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    selectedRole = SeaGlassRole.Warm
                )
                GFilterChip(
                    selected = false,
                    onClick = {},
                    label = { GText("Q4_0", fontSize = 13.sp, maxLines = 1) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    selectedRole = SeaGlassRole.Warm
                )
                GSwitch(checked = true, onCheckedChange = {}, activeRole = SeaGlassRole.Warm)
            }
            Spacer(modifier = Modifier.height(10.dp))
            GButton(onClick = {}, danger = true) {
                GText("모든 대화 기록 삭제")
            }
        }
    }
}

@Composable
private fun PreviewCard(title: String, icon: ImageVector, role: SeaGlassRole, content: @Composable () -> Unit) {
    val badgeTone = seaGlassPalette(role)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(GlassTheme.colors.surface)
            .border(1.dp, GlassTheme.colors.outline, RoundedCornerShape(14.dp))
            .padding(14.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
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
                    GIcon(icon, contentDescription = null, tint = badgeTone.ink, modifier = Modifier.size(15.dp))
                }
                Spacer(modifier = Modifier.width(10.dp))
                GText(title, style = GlassTheme.type.titleMedium, color = GlassTheme.colors.onSurface)
            }
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}
