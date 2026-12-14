package com.localllm.desktop

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.localllm.shared.ui.seaglass.material.SeaGlassGrainCache
import com.localllm.shared.ui.seaglass.shapes.OrganicShapeKind
import com.localllm.shared.ui.seaglass.shapes.sampleOrganicRadius
import com.localllm.shared.ui.seaglass.theme.lightSeaGlassColorScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class SeaGlassDesignSystemTest {

    private fun seaGlassRootDir(): File {
        val candidates = listOf(
            File("../shared-ui/src/commonMain/kotlin/com/localllm/shared/ui/seaglass"),
            File("shared-ui/src/commonMain/kotlin/com/localllm/shared/ui/seaglass")
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Unable to locate seaglass commonMain directory from ${File(".").absolutePath}")
    }

    private fun contrastRatio(a: Color, b: Color): Float {
        val la = a.luminance()
        val lb = b.luminance()
        return (max(la, lb) + 0.05f) / (min(la, lb) + 0.05f)
    }

    @Test
    fun `seaglass commonMain files contain zero Material or platform imports and stay within 400 lines`() {
        val root = seaGlassRootDir()
        val files = root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("Expected at least 14 Sea Glass Kotlin files, got ${files.size}", files.size >= 14)

        val forbiddenImports = listOf(
            "import androidx.compose.material",
            "import androidx.graphics.shapes",
            "import android.",
            "import java."
        )

        files.forEach { file ->
            val lines = file.readLines()
            assertTrue(
                "${file.name} exceeds 400 lines (${lines.size})",
                lines.size <= 400
            )
            lines.forEachIndexed { idx, line ->
                val trimmed = line.trim()
                forbiddenImports.forEach { prefix ->
                    assertFalse(
                        "${file.name}:${idx + 1} has forbidden import: $trimmed",
                        trimmed.startsWith(prefix)
                    )
                }
            }
        }
    }

    @Test
    fun `exact palette tokens and WCAG AA contrast ratios hold across all 7 Sea Glass tones`() {
        val scheme = lightSeaGlassColorScheme()
        assertEquals(Color(0xFFF7F8F3), scheme.paper)
        assertEquals(Color(0xFF1E2629), scheme.inkPrimary)
        assertEquals(Color(0xFF5A666B), scheme.inkMuted)
        assertEquals(Color(0x2B162228), scheme.dropShadow)

        assertEquals(Color(0xFFBCDCCC), scheme.seafoam.fill)
        assertEquals(Color(0xFFB6D5D8), scheme.aqua.fill)
        assertEquals(Color(0xFFA6BAD9), scheme.cobalt.fill)
        assertEquals(Color(0xFFDBBDE2), scheme.lilac.fill)
        assertEquals(Color(0xFFE2B1AA), scheme.coral.fill)
        assertEquals(Color(0xFFE6C89E), scheme.amber.fill)
        assertEquals(Color(0xFFE2E4E0), scheme.frost.fill)

        scheme.allSwatches.forEach { (key, tone) ->
            val fillContrast = contrastRatio(tone.ink, tone.fill)
            val hiContrast = contrastRatio(tone.ink, tone.hi)
            val glowContrast = contrastRatio(tone.ink, tone.glow)
            assertTrue("$key fill contrast $fillContrast < 4.5", fillContrast >= 4.5f)
            assertTrue("$key hi contrast $hiContrast < 4.5", hiContrast >= 4.5f)
            assertTrue("$key glow contrast $glowContrast < 4.5", glowContrast >= 4.5f)
        }
    }

    @Test
    fun `organic polar shapes stay bounded and continuous across full morph cycle`() {
        OrganicShapeKind.entries.forEach { kind ->
            for (step in 0 until 64) {
                val theta = (2.0 * PI * step) / 64.0
                val r = sampleOrganicRadius(theta, kind.index.toFloat(), tumble = 0.015f)
                assertTrue("Radius out of bounds for $kind: $r", r in 0.50f..1.15f)
            }
        }

        // Continuity check across 4 -> 5 -> 0 wrap-around
        val rEnd = sampleOrganicRadius(0.7, 4.999f, tumble = 0.01f)
        val rStart = sampleOrganicRadius(0.7, 0.001f, tumble = 0.01f)
        assertTrue("Wrap discontinuity: $rEnd vs $rStart", abs(rEnd - rStart) < 0.01f)
    }

    @Test
    fun `grain cache returns deterministic 200x200 tile instances`() {
        val lightA = SeaGlassGrainCache.tile(isDark = false, seed = 1337)
        val lightB = SeaGlassGrainCache.tile(isDark = false, seed = 1337)
        val darkA = SeaGlassGrainCache.tile(isDark = true, seed = 1337)

        assertSame(lightA, lightB)
        assertEquals(200, lightA.width)
        assertEquals(200, lightA.height)
        assertEquals(200, darkA.width)
        assertEquals(200, darkA.height)
    }
}
