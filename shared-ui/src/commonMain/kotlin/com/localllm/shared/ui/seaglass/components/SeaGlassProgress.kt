package com.localllm.shared.ui.seaglass.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.localllm.shared.ui.seaglass.material.SeaGlassStyles
import com.localllm.shared.ui.seaglass.material.seaGlass
import com.localllm.shared.ui.seaglass.shapes.MorphableOrganicShape
import com.localllm.shared.ui.seaglass.shapes.MorphingRoundedCornerShape
import com.localllm.shared.ui.seaglass.shapes.OrganicShapeKind
import com.localllm.shared.ui.seaglass.shapes.SeaGlassCornerScale
import com.localllm.shared.ui.seaglass.theme.LocalSeaGlassMotionScale
import com.localllm.shared.ui.seaglass.theme.LocalSeaGlassTumble
import com.localllm.shared.ui.seaglass.theme.SeaGlassMotion
import com.localllm.shared.ui.seaglass.theme.SeaGlassTheme
import com.localllm.shared.ui.seaglass.theme.SeaGlassTone
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * M3E Wavy Linear Progress Indicator inside a frosted Sea Glass capsule:
 * The active progress segment renders a flowing sine wave (`sin`), while the remaining
 * track renders a calm straight line.
 */
@Composable
fun WavyLinearProgressIndicator(
    progress: Float,
    modifier: Modifier = Modifier,
    palette: SeaGlassTone = SeaGlassTheme.colors.seafoam,
    trackPalette: SeaGlassTone = SeaGlassTheme.colors.frost,
    animated: Boolean = true
) {
    val motionScale = LocalSeaGlassMotionScale.current
    val tumble = LocalSeaGlassTumble.current
    val clamped = progress.coerceIn(0f, 1f)

    val phase = if (animated) {
        val transition = rememberInfiniteTransition(label = "wavyLinear")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = SeaGlassMotion.durationMillis(1800, motionScale),
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "wavyLinearPhase"
        )
        value
    } else {
        0.7f
    }

    val capsuleShape = remember(tumble) { MorphingRoundedCornerShape(SeaGlassCornerScale.pill, tumble = tumble * 0.4f) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .seaGlass(palette = trackPalette, shape = capsuleShape, style = SeaGlassStyles.Track),
        contentAlignment = Alignment.CenterStart
    ) {
        // Soft tinted active sea-glass fluid fill on the left portion
        Canvas(modifier = Modifier.fillMaxSize()) {
            val padX = 14.dp.toPx()
            val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
            val activeEnd = padX + usableW * clamped
            val midY = size.height * 0.5f

            if (clamped < 0.99f) {
                drawLine(
                    color = palette.ink.copy(alpha = 0.22f),
                    start = Offset(activeEnd + 4.dp.toPx(), midY),
                    end = Offset(size.width - padX, midY),
                    strokeWidth = 3.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            if (clamped > 0.01f) {
                val wavePath = Path()
                val samples = 64
                val amp = 4.6.dp.toPx()
                val wavelengthPx = 36.dp.toPx()
                for (i in 0..samples) {
                    val t = i.toFloat() / samples
                    val x = padX + (activeEnd - padX) * t
                    // Smooth taper near the start and end caps
                    val envelope = sin(t * PI).toFloat().coerceIn(0f, 1f)
                    val y = midY + sin((x / wavelengthPx) * (2.0 * PI).toFloat() - phase) * amp * (0.4f + 0.6f * envelope)
                    if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
                }
                drawPath(
                    path = wavePath,
                    color = palette.ink.copy(alpha = 0.72f),
                    style = Stroke(width = 3.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
    }
}

/**
 * M3E Wavy Circular Progress Ring:
 * Active arc traces a smooth radial sine wave while the inactive track stays circular.
 */
@Composable
fun WavyCircularProgressIndicator(
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 84.dp,
    palette: SeaGlassTone = SeaGlassTheme.colors.seafoam,
    trackPalette: SeaGlassTone = SeaGlassTheme.colors.frost,
    animated: Boolean = true
) {
    val motionScale = LocalSeaGlassMotionScale.current
    val clamped = progress.coerceIn(0f, 1f)

    val phase = if (animated) {
        val transition = rememberInfiniteTransition(label = "wavyCircular")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = SeaGlassMotion.durationMillis(2100, motionScale),
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "wavyCircularPhase"
        )
        value
    } else {
        0.5f
    }

    val ringShape = remember { MorphingRoundedCornerShape(SeaGlassCornerScale.pill) }

    Box(
        modifier = modifier
            .size(size)
            .seaGlass(palette = trackPalette, shape = ringShape, style = SeaGlassStyles.Track),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = this.size.width * 0.5f
            val cy = this.size.height * 0.5f
            val baseR = min(this.size.width, this.size.height) * 0.34f
            val strokeW = 3.4.dp.toPx()

            // Calm inactive circular track
            drawCircle(
                color = palette.ink.copy(alpha = 0.18f),
                radius = baseR,
                center = Offset(cx, cy),
                style = Stroke(width = strokeW)
            )

            // Active radial sine-wave arc starting from top (-90 deg)
            if (clamped > 0.01f) {
                val sweepRad = (2.0 * PI) * clamped
                val startRad = -PI * 0.5
                val steps = (84 * clamped).toInt().coerceAtLeast(16)
                val amp = 2.8.dp.toPx()
                val waves = 9.0
                val wavePath = Path()

                for (i in 0..steps) {
                    val f = i.toDouble() / steps
                    val theta = startRad + sweepRad * f
                    val r = baseR + (sin(theta * waves - phase) * amp).toFloat()
                    val px = cx + (cos(theta) * r).toFloat()
                    val py = cy + (sin(theta) * r).toFloat()
                    if (i == 0) wavePath.moveTo(px, py) else wavePath.lineTo(px, py)
                }

                drawPath(
                    path = wavePath,
                    color = palette.ink.copy(alpha = 0.78f),
                    style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
    }
}

/**
 * Continuously morphing and gently rotating Sea Glass pebble loader across:
 * `Circle -> Squircle -> Clover4 -> Cookie8 -> SoftBurst -> Circle`.
 */
@Composable
fun MorphingSeaGlassLoader(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    palette: SeaGlassTone = SeaGlassTheme.colors.seafoam,
    animated: Boolean = true
) {
    val motionScale = LocalSeaGlassMotionScale.current
    val tumble = LocalSeaGlassTumble.current

    val morphProgress: Float
    val rotationDeg: Float
    if (animated) {
        val transition = rememberInfiniteTransition(label = "organicLoader")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = 5f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = SeaGlassMotion.durationMillis(5200, motionScale),
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "organicMorphProgress"
        )
        val r by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = SeaGlassMotion.durationMillis(9000, motionScale),
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "organicRotation"
        )
        morphProgress = p
        rotationDeg = r
    } else {
        morphProgress = 3.2f
        rotationDeg = 0f
    }

    val shape = remember(morphProgress, tumble, rotationDeg) {
        MorphableOrganicShape(
            progress = morphProgress,
            tumble = tumble,
            rotationDegrees = rotationDeg
        )
    }

    Box(
        modifier = modifier
            .size(size)
            .seaGlass(
                palette = palette,
                shape = shape,
                style = SeaGlassStyles.Pebble
            )
    )
}

/** Static or interactive Sea Glass organic pebble specimen for the design sheet showcase. */
@Composable
fun SeaGlassOrganicPebble(
    kind: OrganicShapeKind,
    palette: SeaGlassTone,
    modifier: Modifier = Modifier,
    size: Dp = 50.dp
) {
    val tumble = LocalSeaGlassTumble.current
    val shape = remember(kind, tumble) {
        MorphableOrganicShape(kind = kind, tumble = tumble)
    }
    Box(
        modifier = modifier
            .size(size)
            .seaGlass(
                palette = palette,
                shape = shape,
                style = SeaGlassStyles.Pebble
            )
    )
}
