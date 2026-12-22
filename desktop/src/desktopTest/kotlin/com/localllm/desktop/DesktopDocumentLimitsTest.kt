package com.localllm.desktop

import com.localllm.desktop.rag.DesktopDocumentParsers
import com.localllm.desktop.rag.DesktopFolderRag
import com.localllm.desktop.state.DesktopAttachmentReader
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNoException
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DesktopDocumentLimitsTest {
    @get:Rule val temp = TemporaryFolder()

    private fun document(xml: String, skipped: String? = null): File {
        val file = temp.newFile("test.docx")
        ZipOutputStream(file.outputStream()).use { zip ->
            if (skipped != null) {
                zip.putNextEntry(ZipEntry("unused.bin"))
                zip.write(skipped.toByteArray())
                zip.closeEntry()
            }
            zip.putNextEntry(ZipEntry("word/document.xml"))
            zip.write(xml.toByteArray())
            zip.closeEntry()
        }
        return file
    }

    @Test
    fun textIsExtractedThroughBothCallSites() {
        val file = document("<w:p><w:t>One &amp; two</w:t></w:p>")
        assertEquals("One & two", DesktopDocumentParsers.extractText(file))
        assertEquals("One & two", DesktopAttachmentReader.readFileExcerpt(file))
    }

    @Test
    fun skippedEntriesAlsoHaveExpansionLimits() {
        val file = document("<p>discard</p>", " ".repeat(256 * 1024))
        assertEquals("", DesktopDocumentParsers.extractText(file))
        assertEquals("", DesktopAttachmentReader.readFileExcerpt(file))
    }

    @Test
    fun rejectsExcessiveXmlDepth() {
        val file = document("<p>".repeat(129) + "discard" + "</p>".repeat(129))
        assertEquals("", DesktopDocumentParsers.extractText(file))
    }

    @Test
    fun rejectsDocumentTypes() {
        val file = document("<!DOCTYPE p><p>discard</p>")
        assertEquals("", DesktopAttachmentReader.readFileExcerpt(file))
    }

    @Test
    fun walkAndReindexExcludeSymbolicLinks() = runBlocking {
        val root = temp.newFolder("root").canonicalFile
        val other = temp.newFolder("other")
        val outside = File(other, "outside.txt").apply { writeText("restricted") }
        File(root, "inside.txt").writeText("permitted")
        val link = File(root, "link.txt")
        try {
            Files.createSymbolicLink(link.toPath(), outside.toPath())
            Files.createSymbolicLink(File(root, "linked").toPath(), other.toPath())
        } catch (e: Exception) {
            assumeNoException(e)
        }
        DesktopFolderRag(temp.newFile("db.sqlite")).use { rag ->
            assertEquals(1, rag.addAndIndexFolder(root).fileCount)
            rag.indexFile(root.absolutePath, link)
            rag.indexFile(root.absolutePath, outside)
            assertEquals(1, rag.folderStatus(root.absolutePath).fileCount)
            assertTrue(rag.hybridSearch("permitted").isNotEmpty())
        }
    }
}
