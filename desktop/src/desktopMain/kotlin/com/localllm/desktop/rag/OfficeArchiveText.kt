package com.localllm.desktop.rag

import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import javax.xml.XMLConstants
import javax.xml.parsers.SAXParserFactory

/** Reads even skipped entries through the same budget. ZipInputStream.nextEntry
 * otherwise drains the previous member without going through our counters. */
internal object OfficeArchiveText {
    private const val MAX_ENTRIES = 1_024
    private const val MAX_ENTRY = 4 * 1024 * 1024
    private const val MAX_TOTAL = 16 * 1024 * 1024
    private const val MAX_CHARS = 1_000_000
    private const val MAX_RATIO = 200L

    private class Archive(input: InputStream) : ZipInputStream(input) {
        val compressedBytes: Long get() = inf.bytesRead
    }

    private class Budget {
        private val start = System.nanoTime()
        var bytes = 0
        var chars = 0
        var elements = 0

        fun checkTime() {
            check(System.nanoTime() - start < 5_000_000_000L)
        }
    }

    private class Member(
        private val zip: Archive,
        private val entry: ZipEntry,
        private val budget: Budget
    ) : InputStream() {
        private var count = 0
        private val one = ByteArray(1)

        override fun read(): Int = if (read(one, 0, 1) == -1) -1 else one[0].toInt() and 255

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            budget.checkTime()
            val n = zip.read(buffer, offset, minOf(8192, length))
            if (n > 0) {
                count += n
                budget.bytes += n
                check(count <= MAX_ENTRY && budget.bytes <= MAX_TOTAL)
                if (entry.method == ZipEntry.DEFLATED) {
                    check(count <= maxOf(64 * 1024L, zip.compressedBytes * MAX_RATIO))
                }
            }
            return n
        }
    }

    fun extract(input: InputStream, extension: String): String {
        val budget = Budget()
        val factory = SAXParserFactory.newInstance().apply {
            isNamespaceAware = false
            isXIncludeAware = false
            setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            setFeature("http://xml.org/sax/features/external-general-entities", false)
            setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        }
        val sections = mutableListOf<Pair<String, String>>()
        Archive(input).use { zip ->
            val scratch = ByteArray(8192)
            var entries = 0
            while (true) {
                budget.checkTime()
                val entry = zip.nextEntry ?: break
                check(++entries <= MAX_ENTRIES && entry.size <= MAX_ENTRY)
                val stream = Member(zip, entry, budget)
                if (!entry.isDirectory && selected(extension, entry.name)) {
                    val handler = TextHandler(budget)
                    factory.newSAXParser().parse(stream, handler)
                    val text = handler.text.toString().trim()
                    if (text.isNotEmpty()) sections += entry.name to text
                }
                while (stream.read(scratch) != -1) { /* enforce limits on all members */ }
            }
        }
        return sections.sortedBy { it.first }.joinToString("\n\n") { it.second }
    }

    private fun selected(extension: String, name: String): Boolean = name.endsWith(".xml") && when (extension) {
        "docx" -> name == "word/document.xml" || name.startsWith("word/header") || name.startsWith("word/footer")
        "xlsx" -> name == "xl/sharedStrings.xml" || name.startsWith("xl/worksheets/sheet")
        "pptx" -> name.startsWith("ppt/slides/slide")
        "hwpx" -> name.startsWith("Contents/section")
        else -> false
    }

    private class TextHandler(private val budget: Budget) : DefaultHandler() {
        val text = StringBuilder()
        private var depth = 0

        override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
            check(++depth <= 128 && ++budget.elements <= 200_000)
            budget.checkTime()
        }

        override fun endElement(uri: String, localName: String, qName: String) {
            depth--
            when (qName.substringAfterLast(':')) {
                "p", "row", "si" -> append('\n')
                "c", "tab", "br" -> append(' ')
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            budget.checkTime()
            for (i in start until start + length) append(if (ch[i].isWhitespace()) ' ' else ch[i])
        }

        private fun append(c: Char) {
            if (c == ' ' && (text.isEmpty() || text.last().isWhitespace())) return
            if (c == '\n' && text.lastOrNull() == '\n') return
            check(++budget.chars <= MAX_CHARS)
            text.append(c)
        }
    }
}
