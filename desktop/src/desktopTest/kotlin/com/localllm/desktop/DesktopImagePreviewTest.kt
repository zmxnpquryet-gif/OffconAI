package com.localllm.desktop

import com.localllm.shared.ui.DesktopImagePreview
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.awt.image.BufferedImage
import java.io.RandomAccessFile
import javax.imageio.ImageIO

class DesktopImagePreviewTest {
    @get:Rule val temp = TemporaryFolder()

    @Test
    fun previewIsScaledAndRecheckedAtDisplayTime() = runBlocking {
        val file = temp.newFile("image.png")
        ImageIO.write(BufferedImage(1024, 128, BufferedImage.TYPE_INT_RGB), "png", file)
        assertTrue(DesktopImagePreview.accepts(file))
        val image = requireNotNull(DesktopImagePreview.load(file))
        assertEquals(512, image.width)
        assertEquals(64, image.height)
        RandomAccessFile(file, "rw").use { it.setLength(8L * 1024 * 1024 + 1) }
        assertFalse(DesktopImagePreview.accepts(file))
        assertNull(DesktopImagePreview.load(file))
    }

    @Test
    fun rejectsInvalidHeadersAndExtremeAspectRatios() = runBlocking {
        val file = temp.newFile("image.png")
        file.writeText("Unknown format")
        assertFalse(DesktopImagePreview.accepts(file))
        ImageIO.write(BufferedImage(8193, 1, BufferedImage.TYPE_INT_RGB), "png", file)
        assertFalse(DesktopImagePreview.accepts(file))
    }
}
