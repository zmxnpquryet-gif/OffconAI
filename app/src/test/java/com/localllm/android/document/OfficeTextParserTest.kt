package com.localllm.android.document

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class OfficeTextParserTest {

    @Test
    fun `xlsx leaves missing and empty cells under their original headers`() {
        val bytes = zip("xl/worksheets/sheet1.xml" to """
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <sheetData>
                <row r="1">
                  <c r="A1" t="inlineStr"><is><t>품목</t></is></c>
                  <c r="B1" t="inlineStr"><is><t>1월</t></is></c>
                  <c r="C1" t="inlineStr"><is><t>2월</t></is></c>
                </row>
                <row r="2"><c r="A2" t="inlineStr"><is><t>연필</t></is></c><c r="C2"><v>42</v></c></row>
                <row r="3"><c r="A3" t="inlineStr"><is><t>공책</t></is></c><c r="B3"/><c r="C3"><v>17</v></c></row>
                <row r="4"><c r="B4"/><c r="C4"/></row>
              </sheetData>
            </worksheet>
        """.trimIndent())

        val indexed = DocumentChunker.chunk(OfficeTextParser.parseXlsx(bytes)).single()
        assertEquals("Sheet 1\n품목 | 1월 | 2월\n연필 | | 42\n공책 | | 17", indexed)
    }

    @Test
    fun `xlsx skips unfilled boolean cells and keeps distant columns compact`() {
        val bytes = zip("xl/worksheets/sheet1.xml" to """
            <worksheet><sheetData>
              <row r="1"><c r="A1" t="b"/><c r="B1" t="b"><v>0</v></c></row>
              <row r="2"><c r="A2"><v>1</v></c><c r="XFD2"><v>99</v></c></row>
              <row r="3"><c r="Z3"><v>5</v></c><c r="AB3" t="b"><v>1</v></c><c><v>7</v></c></row>
            </sheetData></worksheet>
        """.trimIndent())
        assertEquals("Sheet 1\n| FALSE\n1 | [XFD2] 99\n[Z3] 5 | | TRUE | 7", OfficeTextParser.parseXlsx(bytes))
    }

    @Test
    fun `xlsx reads shared and inline strings with a spreadsheet namespace prefix`() {
        val ns = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
        val bytes = zip(
            "xl/sharedStrings.xml" to """<x:sst xmlns:x="$ns"><x:si><x:t>City</x:t></x:si></x:sst>""",
            "xl/worksheets/sheet1.xml" to """
                <x:worksheet xmlns:x="$ns"><x:sheetData><x:row r="1">
                  <x:c r="A1" t="s"><x:v>0</x:v></x:c>
                  <x:c r="B1" t="inlineStr"><x:is><x:t>서울</x:t></x:is></x:c>
                </x:row></x:sheetData></x:worksheet>
            """.trimIndent()
        )
        assertEquals("Sheet 1\nCity | 서울", OfficeTextParser.parseXlsx(bytes))
    }

    @Test
    fun `xlsx resolves shared strings into readable rows`() {
        val bytes = zip(
            "xl/sharedStrings.xml" to """
                <sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                  <si><t>Revenue</t></si>
                  <si><t>42</t></si>
                </sst>
            """.trimIndent(),
            "xl/worksheets/sheet1.xml" to """
                <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                  <sheetData>
                    <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c></row>
                  </sheetData>
                </worksheet>
            """.trimIndent()
        )

        val text = OfficeTextParser.parseXlsx(bytes)
        assertTrue(text, text.contains("Revenue | 42"))
    }

    @Test
    fun `pptx keeps slide order and text`() {
        val bytes = zip(
            "ppt/slides/slide2.xml" to """
                <p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
                  <a:t>Second slide</a:t>
                </p:sld>
            """.trimIndent(),
            "ppt/slides/slide1.xml" to """
                <p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
                  <a:t>First slide</a:t>
                </p:sld>
            """.trimIndent()
        )

        val text = OfficeTextParser.parsePptx(bytes)
        assertTrue(text, text.indexOf("First slide") in 0 until text.indexOf("Second slide"))
    }

    @Test
    fun `docx extracts paragraphs and breaks cleanly`() {
        val bytes = zip(
            "word/document.xml" to """
                <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
                  <w:body>
                    <w:p><w:r><w:t>첫 번째 문단입니다.</w:t></w:r></w:p>
                    <w:p><w:r><w:t>계약 금액</w:t><w:tab/><w:t>500만원</w:t></w:r></w:p>
                  </w:body>
                </w:document>
            """.trimIndent()
        )
        val text = OfficeTextParser.parseDocx(bytes)
        assertTrue(text, text.contains("첫 번째 문단입니다."))
        assertTrue(text, text.contains("계약 금액 500만원"))
    }

    @Test
    fun `malformed xml does not throw`() {
        val bytes = zip("ppt/slides/slide1.xml" to "<a:t>broken")
        assertTrue(OfficeTextParser.parsePptx(bytes).isEmpty())
    }

    private fun zip(vararg entries: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
