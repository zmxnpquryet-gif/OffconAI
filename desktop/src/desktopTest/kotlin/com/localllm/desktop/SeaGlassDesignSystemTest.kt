package com.localllm.desktop

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.localllm.android.model.GenerationSettings
import com.localllm.android.ui.glass.SeaGlassPreset
import com.localllm.android.ui.glass.SeaGlassRole
import com.localllm.android.ui.glass.glassColors
import com.localllm.android.ui.glass.glassPalette
import com.localllm.android.ui.glass.seaGlassAccentCycle
import com.localllm.android.ui.glass.seaGlassPaletteFor
import com.localllm.android.ui.glass.seaGlassStyle
import com.localllm.desktop.state.DesktopSettingsStore
import dev.mttmcknn.seaglass.SeaGlassPalette
import androidx.compose.ui.unit.Dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.localllm.shared.core.crypto.AesGcmCipher
import java.io.File
import java.nio.file.Files
import kotlin.math.max
import kotlin.math.min

class SeaGlassDesignSystemTest {

    private fun repoFile(relative: String): File {
        val candidates = listOf(File("../$relative"), File(relative))
        return candidates.firstOrNull { it.exists() }
            ?: error("Unable to locate $relative from ${File(".").absolutePath}")
    }

    private fun contrastRatio(a: Color, b: Color): Float {
        val la = a.luminance()
        val lb = b.luminance()
        return (max(la, lb) + 0.05f) / (min(la, lb) + 0.05f)
    }

    @Test
    fun `new installs default to the Sea Glass theme`() {
        assertEquals("seaglass", GenerationSettings().themeColorName)
        val dir = Files.createTempDirectory("offcon-seaglass-default").toFile()
        try {
            assertEquals("seaglass", DesktopSettingsStore(dir, AesGcmCipher.generateKey()).load().settings.themeColorName)
        } finally {
            dir.deleteRecursively()
        }
        assertTrue(glassColors("seaglass", false) != glassColors("offcon", false))
        assertTrue(glassColors("seaglass", true) != glassColors("offcon", true))
    }

    @Test
    fun `vendored sea-glass library is embedded instead of resolved as an external dependency`() {
        val root = repoFile("shared-ui/src/commonMain/kotlin/dev/mttmcknn/seaglass")
        val files = root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("Expected embedded sea-glass sources, got ${files.size}", files.size >= 18)
        assertTrue(
            "Third-party Apache-2.0 license must ship with the vendored library",
            repoFile("third_party/sea-glass/LICENSE").readText().contains("Apache License")
        )
        val buildScript = repoFile("shared-ui/build.gradle.kts").readText()
        assertFalse(
            "Android/desktop must use the embedded copy, not a Maven sea-glass dependency",
            buildScript.contains("mttmcknn")
        )
        assertFalse(
            "The embedded design system must not pull a Material 3 runtime",
            buildScript.contains("material3", ignoreCase = true) ||
                files.any { it.readText().contains("androidx.compose.material3") }
        )
    }

    @Test
    fun `Sea Glass library palettes drive the app theme with readable ink`() {
        listOf(false, true).forEach { dark ->
            val colors = glassColors("seaglass", dark)
            listOf(
                colors.primaryContainer to colors.onPrimaryContainer,
                colors.secondaryContainer to colors.onSecondaryContainer,
                colors.tertiaryContainer to colors.onTertiaryContainer,
                colors.errorContainer to colors.onErrorContainer,
                colors.surface to colors.onSurface
            ).forEach { (background, foreground) ->
                val ratio = contrastRatio(background, foreground)
                // The upstream palettes are pastel pigments; all sit above 4.0:1.
                assertTrue("Sea Glass $dark contrast $ratio < 4.0", ratio >= 4.0f)
            }
        }
    }

    @Test
    fun `semantic palettes derive body and ink from the active glass colors`() {
        val colors = glassColors("seaglass", false)
        val primary = seaGlassPaletteFor(colors, SeaGlassRole.Primary)
        assertEquals(colors.primaryContainer, primary.body)
        assertEquals(colors.onPrimaryContainer, primary.ink)

        val neutral = seaGlassPaletteFor(colors, SeaGlassRole.Neutral)
        assertEquals(colors.surface, neutral.body)
        assertEquals(SeaGlassPalette.Lagoon.body, primary.body)
    }

    @Test
    fun `all optical presets stay inside the library's documented ranges`() {
        SeaGlassPreset.entries.forEach { preset ->
            val style = seaGlassStyle(preset)
            assertTrue("$preset frost out of range", style.frost in 0f..1f)
            assertTrue("$preset grain out of range", style.grain in 0f..1f)
            assertTrue("$preset tumble out of range", style.tumble in 0f..0.065f)
            assertTrue("$preset elevation out of range", style.elevation.value in 0f..18f)
            assertTrue("$preset thickness out of range", style.thickness.value in 0f..14f)
            assertTrue("$preset transmission out of range", style.transmission in 0f..1f)
        }
    }

    @Test
    fun `dark Sea Glass palettes keep a restrained hue-matched rim instead of white glare`() {
        val darkColors = glassColors("seaglass", dark = true)
        listOf(
            SeaGlassRole.Neutral,
            SeaGlassRole.Primary,
            SeaGlassRole.Secondary,
            SeaGlassRole.Tertiary,
            SeaGlassRole.Warm,
            SeaGlassRole.Error
        ).forEach { role ->
            val palette = seaGlassPaletteFor(darkColors, role)
            assertTrue(
                "Dark $role edge luminance ${palette.edge.luminance()} should stay subdued (< 0.30)",
                palette.edge.luminance() < 0.30f
            )
            val ratio = contrastRatio(palette.body, palette.ink)
            assertTrue("Dark $role contrast $ratio < 4.5", ratio >= 4.5f)
        }
        val variantNeutral = glassPalette(darkColors.surfaceVariant, darkColors.onSurface)
        assertTrue(
            "Dark surfaceVariant edge luminance ${variantNeutral.edge.luminance()} should stay subdued (< 0.25)",
            variantNeutral.edge.luminance() < 0.25f
        )
    }

    @Test
    fun `five Sea Glass accent roles map to five distinct coastal pigments in light and dark modes`() {
        val roles = (0 until 5).map(::seaGlassAccentCycle)
        assertEquals(
            listOf(SeaGlassRole.Primary, SeaGlassRole.Secondary, SeaGlassRole.Tertiary, SeaGlassRole.Warm, SeaGlassRole.Error),
            roles
        )
        listOf(false, true).forEach { dark ->
            val colors = glassColors("seaglass", dark)
            val distinctBodies = roles.map { seaGlassPaletteFor(colors, it).body }.toSet()
            assertEquals("Expected 5 distinct Sea Glass pigments for dark=$dark", 5, distinctBodies.size)
        }
    }

    @Test
    fun `card and chip presets bound corner radius and Design Sheet applies system bar insets`() {
        assertTrue("Card preset must cap cornerRadius", seaGlassStyle(SeaGlassPreset.Card).cornerRadius != Dp.Unspecified)
        assertTrue("Chip preset must cap cornerRadius", seaGlassStyle(SeaGlassPreset.Chip).cornerRadius != Dp.Unspecified)
        val sheetSource = repoFile(
            "shared-ui/src/commonMain/kotlin/com/localllm/shared/ui/seaglass/sheet/SeaGlassDesignSheetScreen.kt"
        ).readText()
        assertTrue("Design sheet must guard top status bar", sheetSource.contains("statusBarsPadding()"))
        assertTrue("Design sheet must guard bottom navigation bar", sheetSource.contains("navigationBarsPadding()"))
    }
}
