package com.localllm.shared.ui.seaglass.material

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import kotlin.concurrent.Volatile
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure commonMain deterministic Mulberry32 PRNG.
 */
internal class Mulberry32(seed: Int) {
    private var state: UInt = seed.toUInt()

    fun nextInt(): Int {
        state += 0x6D2B79F5u
        var t = state
        t = (t xor (t shr 15)) * (t or 1u)
        t = t xor (t + ((t xor (t shr 7)) * (t or 61u)))
        return (t xor (t shr 14)).toInt()
    }

    fun nextFloat(): Float {
        val positive = nextInt().toUInt() shr 8
        return positive.toFloat() / 16777216f
    }

    fun nextRange(min: Float, max: Float): Float = min + (max - min) * nextFloat()
}

/**
 * Generates and caches seamless 200x200 microscopic frosted mineral grain [ImageBitmap] tiles once
 * per `(seed, isDark)` pair so frame rendering performs zero grain geometry work.
 */
object SeaGlassGrainCache {

    const val TILE_SIZE = 200

    @Volatile
    private var cachedTiles: Map<Long, ImageBitmap> = emptyMap()

    fun tile(isDark: Boolean, seed: Int = 1337): ImageBitmap {
        val key = (seed.toLong() shl 1) or (if (isDark) 1L else 0L)
        cachedTiles[key]?.let { return it }
        val built = buildTile(isDark = isDark, seed = seed)
        cachedTiles = cachedTiles + (key to built)
        return built
    }

    private fun buildTile(isDark: Boolean, seed: Int): ImageBitmap {
        val bitmap = ImageBitmap(
            width = TILE_SIZE,
            height = TILE_SIZE,
            config = ImageBitmapConfig.Argb8888
        )
        val canvas = Canvas(bitmap)
        val rng = Mulberry32(seed xor (if (isDark) 0x51F2A9 else 0x19C3B7))
        val paint = Paint().apply { isAntiAlias = true }
        val path = Path()

        val darkInk = if (isDark) Color(0xFF0A1013) else Color(0xFF1E2629)
        val lightFrost = if (isDark) Color(0xFFF2F7F6) else Color(0xFFFFFFFF)

        // ~1,850 micro mineral facets (0.6..1.8 px) wrapped across tile seams
        val count = 1850
        for (i in 0 until count) {
            val cx = rng.nextRange(0f, TILE_SIZE.toFloat())
            val cy = rng.nextRange(0f, TILE_SIZE.toFloat())
            val size = rng.nextRange(0.55f, 1.75f)
            val isLight = rng.nextFloat() > 0.42f
            val alpha = if (isLight) {
                rng.nextRange(if (isDark) 0.08f else 0.22f, if (isDark) 0.22f else 0.48f)
            } else {
                rng.nextRange(if (isDark) 0.14f else 0.07f, if (isDark) 0.30f else 0.18f)
            }
            paint.color = (if (isLight) lightFrost else darkInk).copy(alpha = alpha)

            val sides = if (rng.nextFloat() > 0.45f) 4 else 3
            val baseAngle = rng.nextRange(0f, (2.0 * PI).toFloat())

            fun drawFacet(ox: Float, oy: Float) {
                path.reset()
                for (v in 0 until sides) {
                    val ang = baseAngle + (v.toFloat() / sides) * (2.0 * PI).toFloat() + rng.nextRange(-0.22f, 0.22f)
                    val r = size * rng.nextRange(0.75f, 1.25f)
                    val px = ox + cos(ang) * r
                    val py = oy + sin(ang) * r
                    if (v == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                canvas.drawPath(path, paint)
            }

            drawFacet(cx, cy)
            // Seamless edge wrapping for 200x200 tileable grain
            if (cx < 3f) drawFacet(cx + TILE_SIZE, cy)
            if (cx > TILE_SIZE - 3f) drawFacet(cx - TILE_SIZE, cy)
            if (cy < 3f) drawFacet(cx, cy + TILE_SIZE)
            if (cy > TILE_SIZE - 3f) drawFacet(cx, cy - TILE_SIZE)
        }

        return bitmap
    }
}
