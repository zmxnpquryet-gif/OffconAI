package com.localllm.desktop.rag

import java.io.File
import java.nio.charset.StandardCharsets
import java.io.InputStream

/**
 * Local offline document text extractors for Desktop Folder RAG:
 * Plain text/code/markdown, DOCX, XLSX, PPTX, HWPX, and PDF text streams.
 */
object DesktopDocumentParsers {

    private val plainExtensions = setOf(
        "txt", "md", "markdown", "kt", "kts", "java", "py", "rs", "js", "ts", "tsx", "jsx",
        "json", "yaml", "yml", "toml", "xml", "html", "htm", "css", "sql", "sh", "c", "cpp", "h", "hpp", "csv"
    )
    private val supportedExtensions = plainExtensions + setOf("docx", "xlsx", "pptx", "hwpx", "pdf")

    internal const val MAX_FILE_BYTES = 32 * 1024 * 1024

    fun isSupported(file: File): Boolean =
        file.extension.lowercase() in supportedExtensions && file.isFile && file.length() in 1L..MAX_FILE_BYTES.toLong()

    fun extractText(file: File): String = try {
        if (!isSupported(file)) "" else file.inputStream().use { extractText(file, it) }
    } catch (_: Exception) {
        ""
    }

    internal fun extractText(file: File, input: InputStream): String = when (val ext = file.extension.lowercase()) {
        in plainExtensions -> input.readNBytes(MAX_FILE_BYTES).toString(StandardCharsets.UTF_8)
        "docx", "xlsx", "pptx", "hwpx" -> OfficeArchiveText.extract(input, ext)
        "pdf" -> extractPdfText(input)
        else -> ""
    }

    /**
     * Lightweight offline PDF text stream extractor (handles uncompressed & standard text operators).
     */
    private fun extractPdfText(input: InputStream): String = runCatching {
        val raw = input.readNBytes(MAX_FILE_BYTES).toString(StandardCharsets.ISO_8859_1)
        val out = StringBuilder()
        val tjRegex = Regex("\\(([^()\\\\]*(?:\\\\.[^()\\\\]*)*)\\)\\s*Tj")
        tjRegex.findAll(raw).forEach { m ->
            val text = m.groupValues[1]
                .replace("\\(", "(")
                .replace("\\)", ")")
                .replace("\\n", "\n")
                .replace("\\\\", "\\")
                .trim()
            if (text.isNotEmpty()) out.append(text).append(' ')
        }
        val arrayRegex = Regex("\\[(.*?)\\]\\s*TJ", RegexOption.DOT_MATCHES_ALL)
        val innerStr = Regex("\\(([^()\\\\]*(?:\\\\.[^()\\\\]*)*)\\)")
        arrayRegex.findAll(raw).forEach { m ->
            innerStr.findAll(m.groupValues[1]).forEach { s ->
                val text = s.groupValues[1].replace("\\(", "(").replace("\\)", ")").trim()
                if (text.isNotEmpty()) out.append(text)
            }
            out.append('\n')
        }
        out.toString().replace(Regex("[ \\t]+"), " ").replace(Regex("\\n{3,}"), "\n\n").trim()
    }.getOrDefault("")
}
