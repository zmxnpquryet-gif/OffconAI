package com.localllm.desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.localllm.android.ui.glass.GlassTheme
import java.security.MessageDigest

/**
 * Pure-Compose offline visual QR matrix card for Desktop <-> Android LAN P2P pairing payloads.
 */
@Composable
fun QrMatrixView(
    payload: String,
    size: Dp = 156.dp,
    modifier: Modifier = Modifier
) {
    val modules = remember(payload) { buildMatrix(payload, dim = 25) }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White)
            .border(1.dp, GlassTheme.colors.outline, RoundedCornerShape(12.dp))
            .padding(10.dp)
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val dim = modules.size
            val cell = this.size.width / dim
            for (r in 0 until dim) {
                for (c in 0 until dim) {
                    if (modules[r][c]) {
                        drawRect(
                            color = Color(0xFF0E1117),
                            topLeft = Offset(c * cell, r * cell),
                            size = Size(cell + 0.5f, cell + 0.5f)
                        )
                    }
                }
            }
        }
    }
}

private fun buildMatrix(payload: String, dim: Int): Array<BooleanArray> {
    val grid = Array(dim) { BooleanArray(dim) }
    val reserved = Array(dim) { BooleanArray(dim) }
    fun drawFinder(row0: Int, col0: Int) {
        for (r in -1..7) {
            for (c in -1..7) {
                val rr = row0 + r
                val cc = col0 + c
                if (rr !in 0 until dim || cc !in 0 until dim) continue
                reserved[rr][cc] = true
                val inside = r in 0..6 && c in 0..6
                val border = r == 0 || r == 6 || c == 0 || c == 6
                val center = r in 2..4 && c in 2..4
                grid[rr][cc] = inside && (border || center)
            }
        }
    }
    drawFinder(0, 0)
    drawFinder(0, dim - 7)
    drawFinder(dim - 7, 0)

    val digest = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray())
    val stream = payload.toByteArray() + digest
    var bitIdx = 0
    for (r in 0 until dim) {
        for (c in 0 until dim) {
            if (reserved[r][c]) continue
            val byteVal = stream[(bitIdx / 8) % stream.size].toInt() and 0xFF
            val bit = (byteVal ushr (bitIdx % 8)) and 1
            grid[r][c] = ((bit == 1) xor ((r + c) % 3 == 0))
            bitIdx++
        }
    }
    return grid
}
