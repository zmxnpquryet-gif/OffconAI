package com.localllm.android.document

import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilder
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Extracts readable text from OOXML packages (`.docx`, `.xlsx`, `.pptx`) without any Office
 * SDK: all three formats are zip archives of XML parts. Each part is parsed with a
 * hardened [DocumentBuilder] (DOCTYPE disabled) and entity expansion off, because a
 * downloaded document is untrusted input.
 *
 * Output is plain text with paragraph/sheet/slide markers, which is what the chunker and
 * the model consume. Formatting, formulas and charts are out of scope; cached cell values,
 * document paragraphs, and slide text are kept.
 */
object OfficeTextParser {

    private const val MAX_ENTRY_BYTES = 8 * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 40 * 1024 * 1024
    private const val MAX_ENTRIES = 2000
    private const val MAX_BLANK_COLUMNS = 8

    fun parseDocx(bytes: ByteArray): String {
        val entries = readEntries(bytes) { name ->
            name == "word/document.xml" ||
                name.matches(Regex("word/(header|footer)\\d+\\.xml")) ||
                name == "word/footnotes.xml"
        }
        if (entries.isEmpty()) return ""

        val orderedKeys = buildList {
            if ("word/document.xml" in entries) add("word/document.xml")
            entries.keys.filter { it.startsWith("word/header") }.sortedBy { numberIn(it) }.forEach(::add)
            entries.keys.filter { it.startsWith("word/footer") }.sortedBy { numberIn(it) }.forEach(::add)
            if ("word/footnotes.xml" in entries) add("word/footnotes.xml")
        }

        val paragraphs = mutableListOf<String>()
        for (key in orderedKeys) {
            val doc = parse(entries.getValue(key)) ?: continue
            val pNodes = doc.getElementsByTagName("w:p")
            val targetNodes = if (pNodes.length > 0) pNodes else doc.getElementsByTagName("p")
            if (targetNodes.length == 0) {
                val text = doc.documentElement?.textContent?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
                if (text.isNotEmpty()) paragraphs += text
                continue
            }
            for (i in 0 until targetNodes.length) {
                val p = targetNodes.item(i) as? Element ?: continue
                val sb = StringBuilder()
                collectDocxParagraphText(p, sb)
                val line = sb.toString().replace(Regex(" {2,}"), " ").trim()
                if (line.isNotEmpty()) paragraphs += line
            }
        }
        return paragraphs.joinToString("\n\n").trim()
    }

    private fun collectDocxParagraphText(node: org.w3c.dom.Node, out: StringBuilder) {
        val name = node.nodeName
        when {
            name == "w:t" || name == "t" || name == "w:delText" -> out.append(node.textContent ?: "")
            name == "w:tab" || name == "tab" -> out.append(' ')
            name == "w:br" || name == "br" || name == "w:cr" -> out.append('\n')
            else -> {
                val children = node.childNodes
                for (i in 0 until children.length) {
                    collectDocxParagraphText(children.item(i), out)
                }
            }
        }
    }

    fun parseXlsx(bytes: ByteArray): String {
        val entries = readEntries(bytes) { name ->
            name == "xl/sharedStrings.xml" || name.matches(Regex("xl/worksheets/sheet\\d+\\.xml"))
        }
        if (entries.isEmpty()) return ""

        val shared = entries["xl/sharedStrings.xml"]?.let { sharedStrings(it) }.orEmpty()
        val sheets = entries.keys
            .filter { it.startsWith("xl/worksheets/sheet") }
            .sortedBy { numberIn(it) }

        val out = StringBuilder()
        sheets.forEachIndexed { index, name ->
            val rows = sheetRows(entries.getValue(name), shared)
            if (rows.isEmpty()) return@forEachIndexed
            out.append("Sheet ").append(index + 1).append('\n')
            rows.forEach { out.append(it).append('\n') }
            out.append('\n')
        }
        return out.toString().trim()
    }

    fun parsePptx(bytes: ByteArray): String {
        val entries = readEntries(bytes) { name ->
            name.matches(Regex("ppt/slides/slide\\d+\\.xml"))
        }
        if (entries.isEmpty()) return ""

        val out = StringBuilder()
        entries.keys.sortedBy { numberIn(it) }.forEachIndexed { index, name ->
            val texts = slideTexts(entries.getValue(name))
            if (texts.isEmpty()) return@forEachIndexed
            out.append("Slide ").append(index + 1).append('\n')
            texts.forEach { out.append(it).append('\n') }
            out.append('\n')
        }
        return out.toString().trim()
    }

    private fun sharedStrings(bytes: ByteArray): List<String> {
        val document = parse(bytes, namespaceAware = true) ?: return emptyList()
        val nodes = document.getElementsByTagNameNS("*", "si")
        return (0 until nodes.length).mapNotNull { i ->
            (nodes.item(i) as? Element)?.textContent?.replace(Regex("\\s+"), " ")?.trim()
        }
    }

    private fun sheetRows(bytes: ByteArray, shared: List<String>): List<String> {
        val document = parse(bytes, namespaceAware = true) ?: return emptyList()
        val rowNodes = document.getElementsByTagNameNS("*", "row")
        val rows = mutableListOf<String>()
        for (rowIndex in 0 until rowNodes.length) {
            val row = rowNodes.item(rowIndex) as? Element ?: continue
            val cellNodes = row.getElementsByTagNameNS("*", "c")
            val line = StringBuilder()
            var column = 0
            var lastWritten = 0
            for (cellIndex in 0 until cellNodes.length) {
                val cell = cellNodes.item(cellIndex) as? Element ?: continue
                val reference = cell.getAttribute("r")
                column = columnNumber(reference) ?: (column + 1)
                val type = cell.getAttribute("t")
                val raw = cell.getElementsByTagNameNS("*", "v").item(0)?.textContent.orEmpty().trim()
                val value = when (type) {
                    "s" -> raw.toIntOrNull()?.let { shared.getOrNull(it) }.orEmpty()
                    "inlineStr" -> cell.getElementsByTagNameNS("*", "is").item(0)?.textContent.orEmpty()
                    "b" -> when (raw) {
                        "1", "true" -> "TRUE"
                        "0", "false" -> "FALSE"
                        else -> raw
                    }
                    else -> raw
                }.replace(Regex("\\s+"), " ").trim()
                if (value.isEmpty()) continue

                // Empty cells are often absent from the XML. Label large jumps instead
                // of spending an entire retrieval chunk on thousands of separators.
                if (line.isNotEmpty()) line.append(" | ")
                val gap = column - lastWritten - 1
                if (gap in 0..MAX_BLANK_COLUMNS) {
                    repeat(gap) { line.append("| ") }
                } else {
                    line.append("[").append(reference).append("] ")
                }
                line.append(value)
                lastWritten = column
            }
            if (line.isNotEmpty()) rows += line.toString()
        }
        return rows
    }

    private fun columnNumber(reference: String): Int? {
        val letters = reference.takeWhile { it in 'A'..'Z' }
        if (letters.length !in 1..3) return null
        return letters.fold(0) { index, letter -> index * 26 + (letter - 'A') + 1 }
    }

    private fun slideTexts(bytes: ByteArray): List<String> {
        val document = parse(bytes) ?: return emptyList()
        val nodes = document.getElementsByTagName("a:t")
        val fallback = if (nodes.length == 0) document.getElementsByTagName("t") else nodes
        return (0 until fallback.length).mapNotNull { i ->
            fallback.item(i).textContent?.trim()?.takeIf { it.isNotEmpty() }
        }
    }

    private fun parse(bytes: ByteArray, namespaceAware: Boolean = false): org.w3c.dom.Document? = try {
        newBuilder(namespaceAware).parse(ByteArrayInputStream(bytes))
    } catch (_: Exception) {
        // A malformed part must not abort the whole document: other sheets/slides
        // still carry useful text.
        null
    }

    private fun newBuilder(namespaceAware: Boolean): DocumentBuilder {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = namespaceAware
        factory.isExpandEntityReferences = false
        runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        return factory.newDocumentBuilder()
    }

    private fun readEntries(
        bytes: ByteArray,
        predicate: (String) -> Boolean
    ): Map<String, ByteArray> {
        val entries = LinkedHashMap<String, ByteArray>()
        var total = 0
        var count = 0
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory) continue
                if (++count > MAX_ENTRIES) break
                if (!predicate(entry.name)) continue
                val data = readLimited(zip, MAX_ENTRY_BYTES) ?: continue
                total += data.size
                if (total > MAX_TOTAL_BYTES) break
                entries[entry.name] = data
            }
        }
        return entries
    }

    private fun readLimited(input: InputStream, max: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (out.size() <= max) {
            val read = input.read(buffer)
            if (read < 0) break
            out.write(buffer, 0, read)
        }
        if (out.size() > max) return null
        return out.toByteArray()
    }

    private fun numberIn(name: String): Int =
        Regex("(\\d+)").find(name)?.value?.toIntOrNull() ?: 0
}
