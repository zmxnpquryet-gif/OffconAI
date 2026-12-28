package com.localllm.android.document

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream

class BoundedPdfTest {
    @Test
    fun copyAcceptsAnExactSizeSnapshot() {
        val bytes = ByteArray(32_768) { it.toByte() }
        val output = ByteArrayOutputStream()
        BoundedPdf.copy(bytes.inputStream(), output, bytes.size)
        assertArrayEquals(bytes, output.toByteArray())
    }

    @Test
    fun copyStopsAfterOneExcessByteEvenWithoutDeclaredSize() {
        val input = ByteArray(128).inputStream()
        val output = ByteArrayOutputStream()
        assertThrows(BoundedPdf.TooLarge::class.java) { BoundedPdf.copy(input, output, 10) }
        assertEquals(117, input.available())
        assertEquals(0, output.size())
    }
}
