package com.localllm.desktop

import com.localllm.desktop.rag.DesktopFolderRag
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DesktopFolderRagTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun fullTextMatchOutsideVectorSampleIsReturned() = runBlocking {
        val root = temp.newFolder().canonicalFile
        val notes = File(root, "notes.md").apply {
            writeText(("ordinary ".repeat(50) + "\n").repeat(501) + "telescopeinventory")
        }
        DesktopFolderRag(temp.newFile()).use { rag ->
            rag.indexFile(root.path, notes)
            assertTrue(rag.folderStatus(root.path).chunkCount > 500)
            val hits = rag.hybridSearch("telescopeinventory", limit = 1)
            assertEquals(1, hits.size)
            assertEquals("L501–L502", hits.single().lineRange)
            assertTrue(hits.single().snippet.length <= 360)
            assertTrue(hits.single().snippet.contains("telescopeinventory"))
        }
    }

    @Test fun clearingDocumentRemovesItsSearchResultsAndAllowsReindexing() = runBlocking {
        val root = temp.newFolder().canonicalFile
        val notes = File(root, "notes.md")
        DesktopFolderRag(temp.newFile()).use { rag ->
            for (empty in listOf("", " \n \t")) {
                notes.writeText("bookinventory")
                rag.indexFile(root.path, notes)
                assertEquals(1, rag.hybridSearch("bookinventory").size)
                val previous = notes.lastModified()
                notes.writeText(empty)
                assertTrue(notes.setLastModified(previous + 2000))
                rag.indexFile(root.path, notes)
                assertTrue(rag.hybridSearch("bookinventory").isEmpty())
                assertEquals(0, rag.folderStatus(root.path).chunkCount)
            }
        }
    }

    @Test fun cancelledEmbeddingCannotOverwriteARetry() = completeRetry(cancelFirst = true)
    @Test fun lateEmbeddingCannotOverwriteANewerIndexAtTheSameTimestamp() = completeRetry(cancelFirst = false)

    private fun completeRetry(cancelFirst: Boolean) = runBlocking {
        val root = temp.newFolder().canonicalFile
        val notes = File(root, "plan.txt").apply { writeText("old schedule") }
        val started = CompletableDeferred<Unit>()
        val resume = CompletableDeferred<Unit>()
        DesktopFolderRag(temp.newFile()) { text ->
            if (text == "old schedule") {
                started.complete(Unit)
                resume.await()
            }
            null
        }.use { rag ->
            val first = launch { rag.indexFile(root.path, notes) }
            withTimeout(5000) { started.await() }
            val timestamp = notes.lastModified()
            notes.writeText("revised schedule")
            assertTrue(notes.setLastModified(timestamp))
            rag.indexFile(root.path, notes)
            if (cancelFirst) first.cancelAndJoin() else {
                resume.complete(Unit)
                first.join()
            }
            assertEquals("revised schedule", rag.hybridSearch("schedule").single().snippet)
        }
    }
}
