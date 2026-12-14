package com.localllm.shared.ui.seaglass.shapes

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.localllm.shared.ui.seaglass.theme.LocalSeaGlassMotionScale
import com.localllm.shared.ui.seaglass.theme.LocalSeaGlassTumble
import com.localllm.shared.ui.seaglass.theme.SeaGlassMotion
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/** 9-step M3E corner scale from crisp abutting 4.dp to full pill 999.dp. */
object SeaGlassCornerScale {
    val xs4: Dp = 4.dp
    val sm8: Dp = 8.dp
    val md12: Dp = 12.dp
    val lg16: Dp = 16.dp
    val xl20: Dp = 20.dp
    val xxl28: Dp = 28.dp
    val xxxl32: Dp = 32.dp
    val hero48: Dp = 48.dp
    val pill: Dp = 999.dp
}

/**
 * Rounded-corner shape supporting per-corner radii and optional sea-tumbled wave wear.
 * When [tumble] <= 0.0001f, emits an exact hardware-friendly [Outline.Rounded].
 * When [tumble] > 0f, emits a smooth closed organic [Outline.Generic] path.
 */
class MorphingRoundedCornerShape(
    val topStart: Dp,
    val topEnd: Dp,
    val bottomEnd: Dp,
    val bottomStart: Dp,
    val tumble: Float = 0f,
    val tumbleSeed: Int = 17
) : Shape {

    constructor(
        radius: Dp,
        tumble: Float = 0f,
        tumbleSeed: Int = 17
    ) : this(radius, radius, radius, radius, tumble, tumbleSeed)

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val maxR = min(size.width, size.height) * 0.5f
        val tl = with(density) { topStart.toPx() }.coerceIn(0f, maxR)
        val tr = with(density) { topEnd.toPx() }.coerceIn(0f, maxR)
        val br = with(density) { bottomEnd.toPx() }.coerceIn(0f, maxR)
        val bl = with(density) { bottomStart.toPx() }.coerceIn(0f, maxR)

        val resolvedTl = if (layoutDirection == LayoutDirection.Ltr) tl else tr
        val resolvedTr = if (layoutDirection == LayoutDirection.Ltr) tr else tl
        val resolvedBr = if (layoutDirection == LayoutDirection.Ltr) br else bl
        val resolvedBl = if (layoutDirection == LayoutDirection.Ltr) bl else br

        if (tumble <= 0.0001f || size.width <= 1f || size.height <= 1f) {
            return Outline.Rounded(
                RoundRect(
                    left = 0f,
                    top = 0f,
                    right = size.width,
                    bottom = size.height,
                    topLeftCornerRadius = CornerRadius(resolvedTl, resolvedTl),
                    topRightCornerRadius = CornerRadius(resolvedTr, resolvedTr),
                    bottomRightCornerRadius = CornerRadius(resolvedBr, resolvedBr),
                    bottomLeftCornerRadius = CornerRadius(resolvedBl, resolvedBl)
                )
            )
        }

        return Outline.Generic(
            buildTumbledRoundedRectPath(
                width = size.width,
                height = size.height,
                tl = resolvedTl,
                tr = resolvedTr,
                br = resolvedBr,
                bl = resolvedBl,
                tumble = tumble.coerceIn(0f, 0.03f),
                seed = tumbleSeed
            )
        )
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MorphingRoundedCornerShape) return false
        return topStart == other.topStart &&
            topEnd == other.topEnd &&
            bottomEnd == other.bottomEnd &&
            bottomStart == other.bottomStart &&
            tumble == other.tumble &&
            tumbleSeed == other.tumbleSeed
    }

    override fun hashCode(): Int {
        var result = topStart.hashCode()
        result = 31 * result + topEnd.hashCode()
        result = 31 * result + bottomEnd.hashCode()
        result = 31 * result + bottomStart.hashCode()
        result = 31 * result + tumble.hashCode()
        result = 31 * result + tumbleSeed
        return result
    }
}

@Composable
fun rememberMorphingCornerShape(
    targetRadius: Dp,
    tumble: Float = LocalSeaGlassTumble.current,
    tumbleSeed: Int = 17
): MorphingRoundedCornerShape {
    val motionScale = LocalSeaGlassMotionScale.current
    val animatedRadius by animateDpAsState(
        targetValue = targetRadius,
        animationSpec = SeaGlassMotion.fastSpatial(motionScale),
        label = "seaGlassCornerMorph"
    )
    return remember(animatedRadius, tumble, tumbleSeed) {
        MorphingRoundedCornerShape(animatedRadius, tumble, tumbleSeed)
    }
}

private fun buildTumbledRoundedRectPath(
    width: Float,
    height: Float,
    tl: Float,
    tr: Float,
    br: Float,
    bl: Float,
    tumble: Float,
    seed: Int
): Path {
    val pts = ArrayList<Pair<Float, Float>>(80)
    val arcSteps = 12
    val edgeSteps = 6
    val phaseA = (seed * 1.37) % (2.0 * PI)
    val phaseB = (seed * 2.91) % (2.0 * PI)
    val amp = min(width, height) * tumble * 0.42f
    val cx = width * 0.5f
    val cy = height * 0.5f

    fun push(x: Float, y: Float) {
        val theta = atan2((y - cy).toDouble(), (x - cx).toDouble())
        val wave = sin(theta * 3.0 + phaseA) * 0.65 + cos(theta * 5.0 + phaseB) * 0.35
        val dx = x - cx
        val dy = y - cy
        val dist = hypot(dx, dy).coerceAtLeast(0.001f)
        val delta = (wave * amp).toFloat()
        pts.add((x + (dx / dist) * delta) to (y + (dy / dist) * delta))
    }

    fun addArc(acx: Float, acy: Float, r: Float, startDeg: Double, endDeg: Double) {
        if (r <= 0.5f) {
            push(acx, acy)
            return
        }
        for (i in 0..arcSteps) {
            val deg = startDeg + (endDeg - startDeg) * (i.toDouble() / arcSteps)
            val rad = deg * PI / 180.0
            push(acx + (cos(rad) * r).toFloat(), acy + (sin(rad) * r).toFloat())
        }
    }

    fun addLine(x0: Float, y0: Float, x1: Float, y1: Float) {
        for (i in 1 until edgeSteps) {
            val t = i.toFloat() / edgeSteps
            push(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t)
        }
    }

    addArc(tl, tl, tl, 180.0, 270.0)
    addLine(tl, 0f, width - tr, 0f)
    addArc(width - tr, tr, tr, 270.0, 360.0)
    addLine(width, tr, width, height - br)
    addArc(width - br, height - br, br, 0.0, 90.0)
    addLine(width - br, height, bl, height)
    addArc(bl, height - bl, bl, 90.0, 180.0)
    addLine(0f, height - bl, 0f, tl)

    return buildSmoothClosedPath(pts)
}

internal fun buildSmoothClosedPath(points: List<Pair<Float, Float>>): Path {
    val path = Path()
    if (points.size < 3) return path
    val n = points.size
    val startMidX = (points[n - 1].first + points[0].first) * 0.5f
    val startMidY = (points[n - 1].second + points[0].second) * 0.5f
    path.moveTo(startMidX, startMidY)
    for (i in 0 until n) {
        val curr = points[i]
        val next = points[(i + 1) % n]
        val midX = (curr.first + next.first) * 0.5f
        val midY = (curr.second + next.second) * 0.5f
        path.quadraticTo(curr.first, curr.second, midX, midY)
    }
    path.close()
    return path
}
