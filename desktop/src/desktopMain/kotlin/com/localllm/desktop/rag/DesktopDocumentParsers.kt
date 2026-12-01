package com.localllm.desktop.rag

import java.io.File
import java.nio.charset.StandardCharsets
import java.util.zip.ZipFile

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

    fun isSupported(file: File): Boolean =
        file.isFile && file.extension.lowercase() in supportedExtensions && file.length() in 1L..(32L * 1024 * 1024)

    fun extractText(file: File): String = when (file.extension.lowercase()) {
        in plainExtensions -> file.readText(StandardCharsets.UTF_8)
        "docx" -> extractXmlFromZip(file) { it == "word/document.xml" || it.startsWith("word/header") || it.startsWith("word/footer") }
        "xlsx" -> extractXmlFromZip(file) { it == "xl/sharedStrings.xml" || it.startsWith("xl/worksheets/sheet") }
        "pptx" -> extractXmlFromZip(file) { it.startsWith("ppt/slides/slide") && it.endsWith(".xml") }
        "hwpx" -> extractXmlFromZip(file) { it.startsWith("Contents/section") && it.endsWith(".xml") }
        "pdf" -> extractPdfText(file)
        else -> ""
    }

    private fun extractXmlFromZip(file: File, entryPredicate: (String) -> Boolean): String = runCatching {
        ZipFile(file).use { zip ->
            val entries = zip.entries().toList()
                .filter { !it.isDirectory && entryPredicate(it.name) }
                .sortedBy { it.name }
            buildString {
                for (entry in entries) {
                    val xml = zip.getInputStream(entry).bufferedReader(StandardCharsets.UTF_8).readText()
                    val cleaned = xml
                        .replace(Regex("</(w:p|p|hp:p|a:p|row|si)>"), "\n")
                        .replace(Regex("<[^>]+>"), " ")
                        .replace("&amp;", "&")
                        .replace("&lt;", "<")
                        .replace("&gt;", ">")
                        .replace("&quot;", "\"")
                        .replace(Regex("[ \\t]+"), " ")
                        .replace(Regex("\\n{3,}"), "\n\n")
                        .trim()
                    if (cleaned.isNotEmpty()) {
                        if (isNotEmpty()) append("\n\n")
                        append(cleaned)
                    }
                }
            }
        }
    }.getOrDefault("")

    /**
     * Lightweight offline PDF text stream extractor (handles uncompressed & standard text operators).
     */
    private fun extractPdfText(file: File): String = runCatching {
        val raw = file.readBytes().toString(StandardCharsets.ISO_8859_1)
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
