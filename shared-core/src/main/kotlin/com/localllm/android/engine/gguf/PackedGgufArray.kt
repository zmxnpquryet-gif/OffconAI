package com.localllm.android.engine.gguf

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Keep large tokenizer tables in their encoded form. Materialize only requested elements. */
internal class PackedGgufArray(
    private val type: Int,
    override val size: Int,
    bytes: ByteArray,
    private val stringOffsets: IntArray? = null
) : AbstractList<GgufValue>() {
    private val data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

    override fun get(index: Int): GgufValue {
        if (index !in indices) throw IndexOutOfBoundsException()
        return when (type) {
            GgufFormat.V_UINT8 -> GgufValue.U8(data.get(index).toInt() and 0xff)
            GgufFormat.V_INT8 -> GgufValue.I8(data.get(index).toInt())
            GgufFormat.V_BOOL -> GgufValue.Bool(data.get(index).toInt() != 0)
            GgufFormat.V_UINT16 -> GgufValue.U16(data.getShort(index * 2).toInt() and 0xffff)
            GgufFormat.V_INT16 -> GgufValue.I16(data.getShort(index * 2).toInt())
            GgufFormat.V_UINT32 -> GgufValue.U32(data.getInt(index * 4).toLong() and 0xffffffffL)
            GgufFormat.V_INT32 -> GgufValue.I32(data.getInt(index * 4))
            GgufFormat.V_FLOAT32 -> GgufValue.F32(data.getFloat(index * 4))
            GgufFormat.V_UINT64 -> GgufValue.U64(data.getLong(index * 8))
            GgufFormat.V_INT64 -> GgufValue.I64(data.getLong(index * 8))
            GgufFormat.V_FLOAT64 -> GgufValue.F64(data.getDouble(index * 8))
            GgufFormat.V_STRING -> {
                val offsets = checkNotNull(stringOffsets)
                // Never trust a length read a second time from a mutable source.
                GgufValue.Str(data.array().copyOfRange(offsets[index] + 8, offsets[index + 1]))
            }
            else -> throw GgufException("Unknown array element type $type")
        }
    }
}

internal fun minimumWidth(type: Int): Int = when (type) {
    GgufFormat.V_UINT8, GgufFormat.V_INT8, GgufFormat.V_BOOL -> 1
    GgufFormat.V_UINT16, GgufFormat.V_INT16 -> 2
    GgufFormat.V_UINT32, GgufFormat.V_INT32, GgufFormat.V_FLOAT32 -> 4
    GgufFormat.V_UINT64, GgufFormat.V_INT64, GgufFormat.V_FLOAT64, GgufFormat.V_STRING -> 8
    GgufFormat.V_ARRAY -> 12
    else -> throw GgufException("Unknown array element type $type")
}
