package com.localllm.android.document

import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSObjectKey
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.io.RandomAccessBufferedFileInputStream
import com.tom_roush.pdfbox.io.ScratchFile
import com.tom_roush.pdfbox.pdfparser.PDFParser
import com.tom_roush.pdfbox.pdfparser.XrefTrailerResolver
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.Writer

internal object BoundedPdf {
    const val MAX_BYTES = 12 * 1024 * 1024
    const val MAX_PAGES = 400
    private const val MAX_OBJECTS = 30_000
    private const val MAX_TEXT = 1_000_000
    class TooLarge : IOException()
    class TooManyPages : IOException()
    class LimitExceeded : IOException()

    fun copy(input: InputStream, output: OutputStream, limit: Int = MAX_BYTES) {
        val buffer = ByteArray(16 * 1024)
        var left = limit
        while (true) {
            val read = input.read(buffer, 0, minOf(left + 1, buffer.size))
            if (read == -1) return
            if (read == 0 || read > left) throw TooLarge()
            output.write(buffer, 0, read)
            left -= read
        }
    }

    private class Budget {
        private val start = System.nanoTime()

        fun check(withinLimits: Boolean) {
            if (!withinLimits || System.nanoTime() - start > 15_000_000_000L) throw LimitExceeded()
        }

        fun pages(count: Int) {
            if (count > MAX_PAGES) throw TooManyPages()
            check(count >= 0)
        }
    }

    // Apply limits inside the parser, before parsing the next object or stream.
    private class Parser(
        source: RandomAccessBufferedFileInputStream,
        scratch: ScratchFile,
        private val budget: Budget
    ) : PDFParser(source, scratch) {
        private var objects = 0
        private var tokens = 0
        private var depth = 0
        private var streams = 0
        private var streamBytes = 0L
        private var pages = 0

        init {
            isLenient = false
            xrefTrailerResolver = object : XrefTrailerResolver() {
                private var entries = 0

                override fun setXRef(key: COSObjectKey, offset: Long) {
                    budget.check(++entries <= MAX_OBJECTS)
                    super.setXRef(key, offset)
                }
            }
        }

        override fun parseObjectDynamically(number: Long, generation: Int, required: Boolean): COSBase? {
            budget.check(++objects <= 100_000 && ++depth <= 64)
            return try {
                super.parseObjectDynamically(number, generation, required)
            } finally {
                depth--
            }
        }

        override fun parseDirObject(): COSBase? {
            budget.check(++tokens <= 500_000 && ++depth <= 64)
            return try {
                super.parseDirObject()
            } finally {
                depth--
            }
        }

        override fun parseCOSDictionary(): COSDictionary {
            val dict = super.parseCOSDictionary()
            when (dict.getCOSName(COSName.TYPE)) {
                COSName.PAGES -> budget.pages(dict.getInt(COSName.COUNT, 0))
                COSName.PAGE -> budget.pages(++pages)
                COSName.OBJ_STM -> budget.check(dict.getInt(COSName.N, 0) in 0..MAX_OBJECTS)
            }
            return dict
        }

        override fun parseCOSStream(dictionary: COSDictionary): COSStream {
            budget.check(++streams <= 4_000)
            val stream = super.parseCOSStream(dictionary)
            streamBytes += stream.length
            budget.check(streamBytes in 0L..MAX_BYTES.toLong())
            return stream
        }
    }

    private class Stripper(private val budget: Budget) : PDFTextStripper() {
        private var operators = 0
        private var positions = 0
        private var pages = 0

        override fun processPage(page: PDPage) {
            budget.pages(++pages)
            positions = 0
            super.processPage(page)
        }

        override fun processOperator(operator: Operator, operands: MutableList<COSBase>) {
            budget.check(++operators <= 1_000_000)
            super.processOperator(operator, operands)
        }

        override fun processTextPosition(text: TextPosition) {
            budget.check(++positions <= 30_000)
            super.processTextPosition(text)
        }
    }

    private class Output(private val budget: Budget) : Writer() {
        val text = StringBuilder()

        override fun write(buffer: CharArray, offset: Int, length: Int) {
            budget.check(length <= MAX_TEXT - text.length)
            text.append(buffer, offset, length)
        }

        override fun write(value: String, offset: Int, length: Int) {
            budget.check(length <= MAX_TEXT - text.length)
            text.append(value, offset, offset + length)
        }

        override fun close() = Unit
        override fun flush() = Unit
    }

    fun read(file: File): Pair<String, Int> {
        if (file.length() > MAX_BYTES) throw TooLarge()
        val budget = Budget()
        val memory = MemoryUsageSetting.setupMixed(4L * 1024 * 1024, 32L * 1024 * 1024)
            .setTempDir(file.parentFile)
        ScratchFile(memory).use { scratch ->
            RandomAccessBufferedFileInputStream(file).use { source ->
                val parser = Parser(source, scratch, budget)
                parser.parse()
                parser.getPDDocument().use { document ->
                    budget.check(document.document.xrefTable.size <= MAX_OBJECTS)
                    val pages = document.numberOfPages
                    budget.pages(pages)
                    val output = Output(budget)
                    Stripper(budget).apply {
                        sortByPosition = true
                        startPage = 1
                        endPage = pages
                    }.writeText(document, output)
                    return output.text.toString().replace('\u000C', '\n') to pages
                }
            }
        }
    }
}
