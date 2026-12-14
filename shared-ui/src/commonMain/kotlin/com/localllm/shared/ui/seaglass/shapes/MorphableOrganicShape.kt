package com.localllm.shared.ui.seaglass.shapes

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** Five M3E-inspired organic polar shapes morphed continuously in pure commonMain Kotlin. */
enum class OrganicShapeKind(val index: Int) {
    CIRCLE(0),
    SQUIRCLE(1),
    CLOVER4(2),
    COOKIE8(3),
    SOFT_BURST(4)
}

/**
 * Pure Kotlin polar-coordinate morphing shape across:
 * `0f: Circle <-> 1f: Squircle <-> 2f: Clover4 <-> 3f: Cookie8 <-> 4f: SoftBurst <-> 5f: Circle`.
 *
 * Includes optional [tumble] (0f..0.03f) for a wave-worn sea glass pebble silhouette.
 */
class MorphableOrganicShape(
    val progress: Float,
    val tumble: Float = 0f,
    val rotationDegrees: Float = 0f,
    val tumbleSeed: Int = 31
) : Shape {

    constructor(
        kind: OrganicShapeKind,
        tumble: Float = 0f,
        rotationDegrees: Float = 0f,
        tumbleSeed: Int = 31
    ) : this(kind.index.toFloat(), tumble, rotationDegrees, tumbleSeed)

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val radiusScale = min(size.width, size.height) * 0.48f
        val steps = 96
        val rotRad = rotationDegrees * PI / 180.0
        val points = ArrayList<Pair<Float, Float>>(steps)

        for (i in 0 until steps) {
            val theta = (2.0 * PI * i) / steps
            val r = sampleOrganicRadius(theta, progress, tumble, tumbleSeed)
            val worldAngle = theta + rotRad
            val x = cx + (cos(worldAngle) * r * radiusScale).toFloat()
            val y = cy + (sin(worldAngle) * r * radiusScale).toFloat()
            points.add(x to y)
        }
        return Outline.Generic(buildSmoothClosedPath(points))
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MorphableOrganicShape) return false
        return progress == other.progress &&
            tumble == other.tumble &&
            rotationDegrees == other.rotationDegrees &&
            tumbleSeed == other.tumbleSeed
    }

    override fun hashCode(): Int {
        var result = progress.hashCode()
        result = 31 * result + tumble.hashCode()
        result = 31 * result + rotationDegrees.hashCode()
        result = 31 * result + tumbleSeed
        return result
    }
}

/**
 * Computes normalized polar radius in `[0.55f, 1.12f]` for [angleRad] at cyclic [progress] in `0f..5f`.
 */
fun sampleOrganicRadius(
    angleRad: Double,
    progress: Float,
    tumble: Float = 0f,
    tumbleSeed: Int = 31
): Float {
    val cycle = ((progress % 5f) + 5f) % 5f
    val baseIdx = cycle.toInt().coerceIn(0, 4)
    val nextIdx = (baseIdx + 1) % 5
    val rawFrac = cycle - baseIdx
    val t = rawFrac * rawFrac * (3f - 2f * rawFrac)

    val r0 = shapePolarRadius(baseIdx, angleRad)
    val r1 = shapePolarRadius(nextIdx, angleRad)
    var r = r0 + (r1 - r0) * t

    val clampedTumble = tumble.coerceIn(0f, 0.03f)
    if (clampedTumble > 0.0001f) {
        val phaseA = (tumbleSeed * 1.13) % (2.0 * PI)
        val phaseB = (tumbleSeed * 2.71) % (2.0 * PI)
        val wave = sin(angleRad * 3.0 + phaseA) * 0.65 + cos(angleRad * 5.0 + phaseB) * 0.35
        r += (wave * clampedTumble).toFloat()
    }
    return r
}

private fun shapePolarRadius(kindIndex: Int, theta: Double): Float {
    return when (kindIndex) {
        0 -> 0.96f // Circle
        1 -> {
            // Superellipse squircle (n = 4) tuned for plush sea-glass pebble silhouette
            val c = abs(cos(theta)).pow(4.0)
            val s = abs(sin(theta)).pow(4.0)
            (0.89 / (c + s).coerceAtLeast(1e-6).pow(0.25)).toFloat()
        }
        2 -> {
            // Clover4 with 4 plush diagonal lobes matching the reference sheet
            (0.79 + 0.21 * cos(4.0 * theta + PI)).toFloat()
        }
        3 -> {
            // Cookie8 with 8 gentle scalloped waves
            (0.89 + 0.095 * cos(8.0 * theta)).toFloat()
        }
        else -> {
            // SoftBurst with 10 rounded starburst peaks
            (0.84 + 0.145 * cos(10.0 * theta)).toFloat()
        }
    }
}
