package com.localllm.desktop.rag

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement

private const val MAX_CANDIDATES = 500
private const val SNIPPET_LENGTH = 360

// The preview is also the excerpt passed to the model. Keep a late match in view.
internal fun String.evidenceSnippet(terms: List<String>): String {
    if (length <= SNIPPET_LENGTH) return this
    val match = terms.mapNotNull { term ->
        indexOf(term, ignoreCase = true).takeIf { it >= 0 }?.let { it to term.length }
    }.minByOrNull { it.first }
    val offset = if (match == null || match.first + match.second <= SNIPPET_LENGTH) 0 else {
        val before = (SNIPPET_LENGTH - match.second).coerceAtLeast(0) / 2
        (match.first - before).coerceIn(0, length - SNIPPET_LENGTH)
    }
    val start = if (this[offset].isLowSurrogate()) offset + 1 else offset
    val end = offset + SNIPPET_LENGTH
    return substring(start, if (this[end - 1].isHighSurrogate()) end - 1 else end)
}

internal fun SQLiteConnection.queryFtsIds(query: String, limit: Int): Set<Long> {
    val terms = query.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 2 }
    if (terms.isEmpty()) return emptySet()
    val ftsQuery = terms.joinToString(" OR ") { "\"$it\"" }
    val out = LinkedHashSet<Long>()
    runCatching {
        prepare("SELECT chunk_id FROM rag_chunks_fts WHERE rag_chunks_fts MATCH ? ORDER BY rank LIMIT ?").use { stmt ->
            stmt.bindText(1, ftsQuery)
            stmt.bindLong(2, (limit.toLong() * 4).coerceIn(0, MAX_CANDIDATES.toLong()))
            while (stmt.step()) out += stmt.getLong(0)
        }
    }
    return out
}

// Reserve places for lexical matches before filling the remaining vector-search budget.
// The outer query reads embeddings only for the selected rows.
internal fun SQLiteConnection.prepareRagCandidates(matches: Set<Long>): SQLiteStatement {
    val parameters = matches.joinToString { "?" }.ifEmpty { "NULL" }
    return prepare(
        """
        WITH matched AS (SELECT id FROM rag_chunks WHERE id IN ($parameters)),
        candidates AS (
            SELECT id FROM matched
            UNION ALL
            SELECT id FROM rag_chunks WHERE id NOT IN (SELECT id FROM matched)
            LIMIT $MAX_CANDIDATES
        )
        SELECT id, file_name, file_path, line_start, line_end, content, embedding, is_neural, folder_path
        FROM rag_chunks WHERE id IN (SELECT id FROM candidates)
        """.trimIndent()
    ).also { stmt ->
        matches.forEachIndexed { index, id -> stmt.bindLong(index + 1, id) }
    }
}
