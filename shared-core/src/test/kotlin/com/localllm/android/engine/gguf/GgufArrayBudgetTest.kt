package com.localllm.android.engine.gguf

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class GgufArrayBudgetTest {
    private fun read(block: ByteBuffer.() -> Unit): GgufReader {
        val data = ByteBuffer.allocate(512).order(ByteOrder.LITTLE_ENDIAN)
        data.put("GGUF".toByteArray()).putInt(3).putLong(0).putLong(1)
        data.putLong(1).put('a'.code.toByte()).putInt(GgufFormat.V_ARRAY)
        data.block()
        return GgufReader.open(MemorySeekableSource(data.array().copyOf(data.position())))
    }

    @Test
    fun packedValuesPreserveUnsignedAndRawBytes() {
        read { putInt(GgufFormat.V_UINT32).putLong(1).putInt(-1) }.use {
            val values = (it.metadata["a"] as GgufValue.Arr).items
            assertEquals(GgufValue.U32(0xffff_ffffL), values.single())
        }
        read { putInt(GgufFormat.V_STRING).putLong(2).putLong(0).putLong(1).put(-1) }.use {
            assertArrayEquals(byteArrayOf(-1), it.stringArrayBytes("a").last())
        }
    }

    @Test
    fun rejectsDepthAndImpossibleSizes() {
        assertThrows(GgufException::class.java) {
            read {
                repeat(5) { putInt(GgufFormat.V_ARRAY).putLong(1) }
                putInt(GgufFormat.V_BOOL).putLong(0)
            }
        }
        for (size in listOf(-1L, 2L, Long.MAX_VALUE)) {
            assertThrows(GgufException::class.java) {
                read { putInt(GgufFormat.V_UINT64).putLong(size).putLong(1) }
            }
        }
        assertThrows(GgufException::class.java) {
            read { putInt(GgufFormat.V_STRING).putLong(1).putLong(8) }
        }
    }
}
