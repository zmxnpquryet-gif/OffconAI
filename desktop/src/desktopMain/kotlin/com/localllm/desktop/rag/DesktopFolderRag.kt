package com.localllm.desktop.rag

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardWatchEventKinds
import java.nio.file.WatchService
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

data class RagEvidenceChunk(
    val fileName: String,
    val filePath: String,
    val lineRange: String,
    val score: Float,
    val snippet: String,
    val usedNeuralEmbedding: Boolean
)

data class WatchedFolderStatus(
    val path: String,
    val fileCount: Int,
    val chunkCount: Int,
    val watching: Boolean
)

/**
 * Desktop Local Folder RAG Engine:
 *  - Real-time incremental watching via `java.nio.file.WatchService`
 *  - Document parsers (PDF/DOCX/XLSX/PPTX/HWPX/Code/Markdown)
 *  - Neural embeddings via `llama-server --embedding` with deterministic FNV-1a fallback
 *  - SQLite FTS5 full-text + vector cosine hybrid search on [BundledSQLiteDriver]
 */
class DesktopFolderRag(
    dbFile: File,
    private val neuralEmbedder: suspend (String) -> FloatArray? = { null }
) : AutoCloseable {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val connection: SQLiteConnection
    private val watchService: WatchService = FileSystems.getDefault().newWatchService()
    private val watchedDirs = LinkedHashSet<String>()
    private val pendingIndexes = mutableMapOf<String, Any>()
    private var watchJob: Job? = null

    init {
        dbFile.parentFile?.mkdirs()
        connection = BundledSQLiteDriver().open(dbFile.absolutePath)
        initSchema()
    }

    private fun initSchema() = synchronized(lock) {
        exec(
            """
            CREATE TABLE IF NOT EXISTS rag_chunks (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                folder_path TEXT NOT NULL,
                file_path TEXT NOT NULL,
                file_name TEXT NOT NULL,
                mtime INTEGER NOT NULL,
                line_start INTEGER NOT NULL,
                line_end INTEGER NOT NULL,
                content TEXT NOT NULL,
                embedding BLOB NOT NULL,
                is_neural INTEGER NOT NULL
            )
            """.trimIndent()
        )
        exec("CREATE INDEX IF NOT EXISTS idx_rag_file ON rag_chunks(file_path)")
        exec("CREATE VIRTUAL TABLE IF NOT EXISTS rag_chunks_fts USING fts5(content, file_name, chunk_id UNINDEXED)")
    }

    fun startWatching() {
        if (watchJob?.isActive == true) return
        watchJob = scope.launch {
            while (isActive) {
                val key = runCatching { watchService.poll(500, TimeUnit.MILLISECONDS) }.getOrNull() ?: continue
                val dir = key.watchable() as? Path ?: continue
                for (event in key.pollEvents()) {
                    val rel = event.context() as? Path ?: continue
                    if (rel.isAbsolute || rel.nameCount != 1 || rel != rel.normalize()) continue
                    val full = dir.resolve(rel)
                    if (event.kind() == StandardWatchEventKinds.ENTRY_DELETE || !RagFileAccess.allowed(dir, full)) {
                        removeFile(full.toString())
                    } else {
                        indexFile(dir.toString(), full.toFile())
                    }
                }
                key.reset()
            }
        }
    }

    suspend fun addAndIndexFolder(folder: File): WatchedFolderStatus {
        val canonical = folder.canonicalFile
        if (!canonical.isDirectory) {
            return WatchedFolderStatus(folder.absolutePath, 0, 0, false)
        }
        synchronized(lock) {
            if (watchedDirs.add(canonical.absolutePath)) {
                runCatching {
                    canonical.toPath().register(
                        watchService,
                        StandardWatchEventKinds.ENTRY_CREATE,
                        StandardWatchEventKinds.ENTRY_MODIFY,
                        StandardWatchEventKinds.ENTRY_DELETE
                    )
                }
            }
        }
        startWatching()
        // Files.walk does not follow symlinked directories by default.
        Files.walk(canonical.toPath(), RagFileAccess.MAX_DEPTH).use { paths ->
            for (path in paths.iterator()) indexFile(canonical.absolutePath, path.toFile())
        }
        return folderStatus(canonical.absolutePath)
    }

    suspend fun indexFile(folderPath: String, file: File) {
        currentCoroutineContext().ensureActive()
        if (!RagFileAccess.allowed(File(folderPath).toPath(), file.toPath())) return
        // A watcher event can overtake the initial walk, even within one timestamp tick.
        val attempt = Any()
        synchronized(lock) { pendingIndexes[file.absolutePath] = attempt }
        try {
            indexCurrentFile(folderPath, file, attempt)
        } finally {
            synchronized(lock) { pendingIndexes.remove(file.absolutePath, attempt) }
        }
    }

    private suspend fun indexCurrentFile(folderPath: String, file: File, attempt: Any) {
        val context = currentCoroutineContext()
        val root = File(folderPath).toPath()
        val empty = file.length() == 0L
        if (!empty && !DesktopDocumentParsers.isSupported(file)) return
        val mtime = file.lastModified()
        val existingMtime = synchronized(lock) {
            connection.prepare("SELECT mtime FROM rag_chunks WHERE file_path = ? LIMIT 1").use { stmt ->
                stmt.bindText(1, file.absolutePath)
                if (stmt.step()) stmt.getLong(0) else -1L
            }
        }
        if (!empty && existingMtime == mtime) return

        val text = RagFileAccess.extract(root, file)?.trim() ?: return
        // Empty documents must replace the previous index with zero chunks.
        val chunks = chunkWithLines(text, maxChars = 750, overlapLines = 2)
        val embedded = chunks.map { (startLine, endLine, content) ->
            context.ensureActive()
            val neural = runCatching { neuralEmbedder(content) }.getOrNull()
            context.ensureActive()
            val vec = neural ?: hashedEmbed(content)
            ChunkRecord(startLine, endLine, content, vec, neural != null)
        }

        synchronized(lock) {
            context.ensureActive()
            if (pendingIndexes[file.absolutePath] !== attempt) return
            if (!RagFileAccess.allowed(root, file.toPath()) || file.lastModified() != mtime) return
            if (empty && file.length() != 0L) return
            removeFileLocked(file.absolutePath)
            for (chunk in embedded) {
                connection.prepare(
                    """
                    INSERT INTO rag_chunks (folder_path, file_path, file_name, mtime, line_start, line_end, content, embedding, is_neural)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent()
                ).use { stmt ->
                    stmt.bindText(1, folderPath)
                    stmt.bindText(2, file.absolutePath)
                    stmt.bindText(3, file.name)
                    stmt.bindLong(4, mtime)
                    stmt.bindLong(5, chunk.lineStart.toLong())
                    stmt.bindLong(6, chunk.lineEnd.toLong())
                    stmt.bindText(7, chunk.content)
                    stmt.bindBlob(8, encodeVector(chunk.vector))
                    stmt.bindLong(9, if (chunk.isNeural) 1L else 0L)
                    stmt.step()
                }
                val rowId = lastInsertRowIdLocked()
                connection.prepare("INSERT INTO rag_chunks_fts (content, file_name, chunk_id) VALUES (?, ?, ?)").use { fts ->
                    fts.bindText(1, chunk.content)
                    fts.bindText(2, file.name)
                    fts.bindLong(3, rowId)
                    fts.step()
                }
            }
        }
    }

    suspend fun hybridSearch(query: String, limit: Int = 5): List<RagEvidenceChunk> {
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList()
        val neuralQuery = runCatching { neuralEmbedder(clean) }.getOrNull()
        val queryVec = neuralQuery ?: hashedEmbed(clean)
        val ftsIds = queryFtsIds(clean, limit = limit * 4)

        val candidates = synchronized(lock) {
            val rows = mutableListOf<StoredCandidate>()
            connection.prepare(
                "SELECT id, file_name, file_path, line_start, line_end, content, embedding, is_neural, folder_path FROM rag_chunks LIMIT 500"
            ).use { stmt ->
                while (stmt.step()) {
                    rows += StoredCandidate(
                        folderPath = stmt.getText(8),
                        id = stmt.getLong(0),
                        fileName = stmt.getText(1),
                        filePath = stmt.getText(2),
                        lineStart = stmt.getLong(3).toInt(),
                        lineEnd = stmt.getLong(4).toInt(),
                        content = stmt.getText(5),
                        vector = decodeVector(stmt.getBlob(6)),
                        isNeural = stmt.getLong(7) == 1L
                    )
                }
            }
            rows
        }

        val queryTokens = clean.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 2 }
        // Older indexes can contain rows for symlinks. Never include these in model context.
        val readable = candidates.associateBy { it.filePath }.filterValues {
            RagFileAccess.allowed(File(it.folderPath).toPath(), File(it.filePath).toPath())
        }
        return candidates.filter { it.filePath in readable }.map { c ->
            val vecSim = if (c.vector.size == queryVec.size) cosineSimilarity(queryVec, c.vector) else 0f
            val ftsBoost = if (c.id in ftsIds) 0.35f else 0f
            val lower = c.content.lowercase()
            val kwBoost = if (queryTokens.isEmpty()) 0f else {
                queryTokens.count { it in lower }.toFloat() / queryTokens.size * 0.35f
            }
            val score = (vecSim * 0.55f + ftsBoost + kwBoost).coerceIn(0f, 1f)
            RagEvidenceChunk(
                fileName = c.fileName,
                filePath = c.filePath,
                lineRange = "L${c.lineStart}–L${c.lineEnd}",
                score = score,
                snippet = c.content.take(360),
                usedNeuralEmbedding = c.isNeural && neuralQuery != null
            )
        }
            .filter { it.score > 0.05f }
            .sortedByDescending { it.score }
            .take(limit)
    }

    fun folderStatus(folderPath: String): WatchedFolderStatus = synchronized(lock) {
        var files = 0
        var chunks = 0
        connection.prepare("SELECT COUNT(DISTINCT file_path), COUNT(*) FROM rag_chunks WHERE folder_path = ?").use { stmt ->
            stmt.bindText(1, folderPath)
            if (stmt.step()) {
                files = stmt.getLong(0).toInt()
                chunks = stmt.getLong(1).toInt()
            }
        }
        WatchedFolderStatus(folderPath, files, chunks, folderPath in watchedDirs)
    }

    fun removeFile(filePath: String) = synchronized(lock) { removeFileLocked(filePath) }

    private fun removeFileLocked(filePath: String) {
        pendingIndexes.remove(filePath)
        val ids = mutableListOf<Long>()
        connection.prepare("SELECT id FROM rag_chunks WHERE file_path = ?").use { stmt ->
            stmt.bindText(1, filePath)
            while (stmt.step()) ids += stmt.getLong(0)
        }
        ids.forEach { id ->
            connection.prepare("DELETE FROM rag_chunks_fts WHERE chunk_id = ?").use { stmt ->
                stmt.bindLong(1, id)
                stmt.step()
            }
        }
        connection.prepare("DELETE FROM rag_chunks WHERE file_path = ?").use { stmt ->
            stmt.bindText(1, filePath)
            stmt.step()
        }
    }

    private fun queryFtsIds(query: String, limit: Int): Set<Long> = synchronized(lock) {
        val terms = query.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 2 }
        if (terms.isEmpty()) return emptySet()
        val ftsQuery = terms.joinToString(" OR ") { "\"$it\"" }
        val out = LinkedHashSet<Long>()
        runCatching {
            connection.prepare("SELECT chunk_id FROM rag_chunks_fts WHERE rag_chunks_fts MATCH ? LIMIT ?").use { stmt ->
                stmt.bindText(1, ftsQuery)
                stmt.bindLong(2, limit.toLong())
                while (stmt.step()) out += stmt.getLong(0)
            }
        }
        out
    }

    private fun chunkWithLines(text: String, maxChars: Int, overlapLines: Int): List<Triple<Int, Int, String>> {
        val lines = text.lines()
        val out = mutableListOf<Triple<Int, Int, String>>()
        var start = 0
        while (start < lines.size) {
            val sb = StringBuilder()
            var end = start
            while (end < lines.size && (sb.isEmpty() || sb.length + lines[end].length + 1 <= maxChars)) {
                if (sb.isNotEmpty()) sb.append('\n')
                sb.append(lines[end])
                end++
            }
            val body = sb.toString().trim()
            if (body.isNotEmpty()) out += Triple(start + 1, end, body)
            if (end >= lines.size) break
            start = (end - overlapLines).coerceAtLeast(start + 1)
        }
        return out
    }

    private fun hashedEmbed(text: String, dims: Int = 128): FloatArray {
        val vec = FloatArray(dims)
        val clean = text.lowercase()
        for (token in clean.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 2 }) {
            val h = fnv1a(token)
            val idx = ((h and 0x7FFFFFFF) % dims)
            val sign = if ((h and 1) == 0) 1f else -1f
            vec[idx] += sign
        }
        var norm = 0f
        for (v in vec) norm += v * v
        val denom = sqrt(norm)
        if (denom > 0f) for (i in vec.indices) vec[i] /= denom
        return vec
    }

    private fun fnv1a(s: String): Int {
        var h = -0x7ee3623b
        for (ch in s) {
            h = h xor ch.code
            h *= 0x01000193
        }
        return h
    }

    private fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        var dot = 0f
        var na = 0f
        var nb = 0f
        for (i in a.indices) {
            dot += a[i] * b[i]
            na += a[i] * a[i]
            nb += b[i] * b[i]
        }
        val denom = sqrt(na) * sqrt(nb)
        return if (denom > 0f) (dot / denom).coerceIn(0f, 1f) else 0f
    }

    private fun encodeVector(vec: FloatArray): ByteArray {
        val buf = ByteBuffer.allocate(vec.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (v in vec) buf.putFloat(v)
        return buf.array()
    }

    private fun decodeVector(bytes: ByteArray): FloatArray {
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        return FloatArray(bytes.size / 4) { buf.getFloat() }
    }

    private fun lastInsertRowIdLocked(): Long =
        connection.prepare("SELECT last_insert_rowid()").use { stmt -> if (stmt.step()) stmt.getLong(0) else 0L }

    private fun exec(sql: String) {
        connection.prepare(sql).use { it.step() }
    }

    override fun close() {
        watchJob?.cancel()
        runCatching { watchService.close() }
        synchronized(lock) { connection.close() }
    }

    private data class ChunkRecord(
        val lineStart: Int,
        val lineEnd: Int,
        val content: String,
        val vector: FloatArray,
        val isNeural: Boolean
    )

    private data class StoredCandidate(
        val folderPath: String,
        val id: Long,
        val fileName: String,
        val filePath: String,
        val lineStart: Int,
        val lineEnd: Int,
        val content: String,
        val vector: FloatArray,
        val isNeural: Boolean
    )
}
