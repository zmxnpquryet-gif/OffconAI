package com.localllm.desktop.state

import com.localllm.android.model.ChatAttachment
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile

/**
 * Safely reads attached non-image files (source code, markdown, logs, JSON/CSV, DOCX, PDF)
 * into bounded UTF-8 excerpts for LLM prompt injection without overflowing local context.
 */
internal object DesktopAttachmentReader {

    private const val MAX_FILE_READ_BYTES = 512 * 1024L
    private const val MAX_CHARS_PER_FILE = 12_000
    private const val MAX_TOTAL_CHARS = 24_000

    private val BINARY_EXTENSIONS = setOf(
        "png", "jpg", "jpeg", "webp", "gif", "bmp", "ico",
        "gguf", "bin", "safetensors", "so", "dll", "exe",
        "zip", "tar", "gz", "7z", "rar", "mp3", "mp4", "wav"
    )

    fun buildUserMessageWithAttachments(userText: String, attachments: List<ChatAttachment>): String {
        val fileBlocks = extractAttachmentBlocks(attachments)
        return buildString {
            if (fileBlocks.isNotEmpty()) {
                append(fileBlocks)
                if (userText.isNotBlank()) append("\n\n")
            }
            if (userText.isNotBlank()) {
                append(userText)
            } else if (attachments.isNotEmpty()) {
                append("Please analyze the attached file(s).")
            }
        }
    }

    fun extractAttachmentBlocks(attachments: List<ChatAttachment>): String {
        val docs = attachments.filterNot { it.isImage }
        if (docs.isEmpty()) return ""
        val out = StringBuilder()
        var remaining = MAX_TOTAL_CHARS
        for (att in docs) {
            if (remaining <= 200) break
            val file = File(att.uriString)
            val excerpt = readFileExcerpt(file, minOf(MAX_CHARS_PER_FILE, remaining))
            if (excerpt.isNotBlank()) {
                if (out.isNotEmpty()) out.append("\n\n")
                out.append("[Attached file: ").append(att.fileName).append("]\n")
                out.append("```\n").append(excerpt).append("\n```")
                remaining -= excerpt.length
            }
        }
        return out.toString()
    }

    internal fun readFileExcerpt(file: File, maxChars: Int = MAX_CHARS_PER_FILE): String {
        if (!file.isFile) return "(File not found: ${file.name})"
        val ext = file.extension.lowercase()
        val rawText = when (ext) {
            "docx" -> extractDocxText(file)
            "pdf" -> extractPdfText(file)
            in BINARY_EXTENSIONS -> "(Binary file ${file.name}, ${file.length()} bytes)"
            else -> readBoundedText(file)
        }
        val clean = rawText.trim()
        if (clean.length <= maxChars) return clean
        return clean.take(maxChars) + "\n... (truncated, total ${clean.length} chars)"
    }

    private fun readBoundedText(file: File): String = runCatching {
        val sampleLen = minOf(file.length(), MAX_FILE_READ_BYTES).toInt()
        val bytes = file.inputStream().use { it.readNBytes(sampleLen) }
        val nonTextCount = bytes.count { b ->
            val u = b.toInt() and 0xFF
            u == 0 || (u < 9) || (u in 14..31)
        }
        if (bytes.isNotEmpty() && nonTextCount.toDouble() / bytes.size > 0.15) {
            "(Binary or unsupported encoding: ${file.name}, ${file.length()} bytes)"
        } else {
            String(bytes, StandardCharsets.UTF_8)
        }
    }.getOrElse { "(Failed to read ${file.name}: ${it.message})" }

    private fun extractDocxText(file: File): String = runCatching {
        ZipFile(file).use { zip ->
            val entry = zip.getEntry("word/document.xml") ?: return "(Empty .docx archive)"
            val xml = zip.getInputStream(entry).readBytes().toString(StandardCharsets.UTF_8)
            xml.replace(Regex("<w:p[^>]*>"), "\n")
                .replace(Regex("<[^>]+>"), "")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .trim()
        }
    }.getOrElse { "(Failed to extract ${file.name}: ${it.message})" }

    private fun extractPdfText(file: File): String = runCatching {
        val proc = ProcessBuilder("pdftotext", "-layout", file.absolutePath, "-")
            .redirectErrorStream(true)
            .start()
        val finished = proc.waitFor(8, TimeUnit.SECONDS)
        if (!finished) {
            proc.destroyForcibly()
            return "(PDF extraction timed out for ${file.name})"
        }
        val out = proc.inputStream.bufferedReader(StandardCharsets.UTF_8).readText().trim()
        if (proc.exitValue() == 0 && out.isNotBlank()) out
        else "(PDF text unavailable — install poppler/pdftotext to extract ${file.name})"
    }.getOrElse {
        "(PDF text extraction requires pdftotext on PATH for ${file.name})"
    }
}
