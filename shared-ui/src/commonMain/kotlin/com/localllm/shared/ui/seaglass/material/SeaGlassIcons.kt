package com.localllm.shared.ui.seaglass.material

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.localllm.shared.ui.seaglass.theme.LocalSeaGlassContentColor

/** Pure Canvas-drawn vector icons with zero Material Icons dependency. */
enum class SeaGlassIconKind {
    Check,
    Play,
    Rewind10,
    Forward10,
    ChevronDown,
    Plus,
    Close,
    Home,
    Search,
    Music,
    Heart,
    Mic,
    Waveform,
    Wifi,
    Volume,
    Sun,
    Haptics,
    Export,
    PlaylistAdd,
    Palette,
    Radio,
    Photo,
    User,
    ArrowBack
}

@Composable
fun SeaGlassIcon(
    icon: SeaGlassIconKind,
    contentDescription: String? = null,
    modifier: Modifier = Modifier.size(18.dp),
    tint: Color = Color.Unspecified,
    strokeWidth: Dp = 1.85.dp
) {
    val resolvedTint = if (tint == Color.Unspecified) LocalSeaGlassContentColor.current else tint
    val semanticsMod = if (contentDescription != null) {
        modifier.semantics {
            this.contentDescription = contentDescription
            role = Role.Image
        }
    } else {
        modifier
    }

    Canvas(modifier = semanticsMod) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val sw = strokeWidth.toPx() * (size.minDimension / 20.dp.toPx()).coerceIn(0.75f, 1.35f)
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(x * sx, y * sy)

        when (icon) {
            SeaGlassIconKind.Check -> drawCheck(resolvedTint, stroke, sx, sy)
            SeaGlassIconKind.Play -> drawPlay(resolvedTint, sx, sy)
            SeaGlassIconKind.Rewind10 -> drawRewind10(resolvedTint, stroke, sx, sy)
            SeaGlassIconKind.Forward10 -> drawForward10(resolvedTint, stroke, sx, sy)
            SeaGlassIconKind.ChevronDown -> {
                val path = Path().apply {
                    moveTo(6f * sx, 9f * sy)
                    lineTo(12f * sx, 15f * sy)
                    lineTo(18f * sx, 9f * sy)
                }
                drawPath(path, resolvedTint, style = stroke)
            }
            SeaGlassIconKind.Plus -> {
                drawLine(resolvedTint, p(12f, 5f), p(12f, 19f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(resolvedTint, p(5f, 12f), p(19f, 12f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            SeaGlassIconKind.Close -> {
                drawLine(resolvedTint, p(6.5f, 6.5f), p(17.5f, 17.5f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(resolvedTint, p(17.5f, 6.5f), p(6.5f, 17.5f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            SeaGlassIconKind.Home -> drawHome(resolvedTint, stroke, sx, sy)
            SeaGlassIconKind.Search -> {
                drawCircle(resolvedTint, radius = 6.2f * sx, center = p(10.5f, 10.5f), style = stroke)
                drawLine(resolvedTint, p(15.2f, 15.2f), p(19.5f, 19.5f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            SeaGlassIconKind.Music -> drawMusic(resolvedTint, stroke, sx, sy)
            SeaGlassIconKind.Heart -> drawHeart(resolvedTint, stroke, sx, sy)
            SeaGlassIconKind.Mic -> drawMic(resolvedTint, stroke, sx, sy)
            SeaGlassIconKind.Waveform -> drawWaveform(resolvedTint, sw, sx, sy)
            SeaGlassIconKind.Wifi -> drawWifi(resolvedTint, stroke, sx, sy)
            SeaGlassIconKind.Volume -> drawWaveform(resolvedTint, sw, sx, sy)
            SeaGlassIconKind.Sun -> drawSun(resolvedTint, stroke, sw, sx, sy)
            SeaGlassIconKind.Haptics -> drawHaptics(resolvedTint, stroke, sx, sy)
            SeaGlassIconKind.Export -> drawExport(resolvedTint, stroke, sx, sy)
            SeaGlassIconKind.PlaylistAdd -> drawPlaylistAdd(resolvedTint, stroke, sw, sx, sy)
            SeaGlassIconKind.Palette -> drawPalette(resolvedTint, stroke, sx, sy)
            SeaGlassIconKind.Radio -> drawRadio(resolvedTint, stroke, sx, sy)
            SeaGlassIconKind.Photo -> drawPhoto(resolvedTint, stroke, sx, sy)
            SeaGlassIconKind.User -> drawUser(resolvedTint, stroke, sx, sy)
            SeaGlassIconKind.ArrowBack -> {
                val path = Path().apply {
                    moveTo(15f * sx, 6f * sy)
                    lineTo(9f * sx, 12f * sy)
                    lineTo(15f * sx, 18f * sy)
                }
                drawPath(path, resolvedTint, style = stroke)
            }
        }
    }
}

private fun DrawScope.drawCheck(tint: Color, stroke: Stroke, sx: Float, sy: Float) {
    val path = Path().apply {
        moveTo(5.5f * sx, 12.5f * sy)
        lineTo(10f * sx, 17f * sy)
        lineTo(18.5f * sx, 7.5f * sy)
    }
    drawPath(path, tint, style = stroke)
}

private fun DrawScope.drawPlay(tint: Color, sx: Float, sy: Float) {
    val path = Path().apply {
        moveTo(7.5f * sx, 5.5f * sy)
        lineTo(18.5f * sx, 12f * sy)
        lineTo(7.5f * sx, 18.5f * sy)
        close()
    }
    drawPath(path, tint)
}

private fun DrawScope.drawRewind10(tint: Color, stroke: Stroke, sx: Float, sy: Float) {
    val arrow = Path().apply {
        moveTo(11f * sx, 7.5f * sy)
        lineTo(6f * sx, 12f * sy)
        lineTo(11f * sx, 16.5f * sy)
        moveTo(6.5f * sx, 12f * sy)
        lineTo(18.5f * sx, 12f * sy)
    }
    drawPath(arrow, tint, style = stroke)
}

private fun DrawScope.drawForward10(tint: Color, stroke: Stroke, sx: Float, sy: Float) {
    val arrow = Path().apply {
        moveTo(13f * sx, 7.5f * sy)
        lineTo(18f * sx, 12f * sy)
        lineTo(13f * sx, 16.5f * sy)
        moveTo(5.5f * sx, 12f * sy)
        lineTo(17.5f * sx, 12f * sy)
    }
    drawPath(arrow, tint, style = stroke)
}

private fun DrawScope.drawHome(tint: Color, stroke: Stroke, sx: Float, sy: Float) {
    val house = Path().apply {
        moveTo(4f * sx, 10.5f * sy)
        lineTo(12f * sx, 4.2f * sy)
        lineTo(20f * sx, 10.5f * sy)
        lineTo(20f * sx, 19.2f * sy)
        lineTo(4f * sx, 19.2f * sy)
        close()
        moveTo(9.5f * sx, 19.2f * sy)
        lineTo(9.5f * sx, 13.5f * sy)
        lineTo(14.5f * sx, 13.5f * sy)
        lineTo(14.5f * sx, 19.2f * sy)
    }
    drawPath(house, tint, style = stroke)
}

private fun DrawScope.drawMusic(tint: Color, stroke: Stroke, sx: Float, sy: Float) {
    val path = Path().apply {
        moveTo(9.5f * sx, 17f * sy)
        lineTo(9.5f * sx, 6.2f * sy)
        lineTo(18.5f * sx, 4.5f * sy)
        lineTo(18.5f * sx, 15.2f * sy)
    }
    drawPath(path, tint, style = stroke)
    drawCircle(tint, radius = 2.4f * sx, center = Offset(7.2f * sx, 17.5f * sy), style = stroke)
    drawCircle(tint, radius = 2.4f * sx, center = Offset(16.2f * sx, 15.7f * sy), style = stroke)
}

private fun DrawScope.drawHeart(tint: Color, stroke: Stroke, sx: Float, sy: Float) {
    val path = Path().apply {
        moveTo(12f * sx, 19.2f * sy)
        cubicTo(4.2f * sx, 14.2f * sy, 3.8f * sx, 8.2f * sy, 7.2f * sx, 5.8f * sy)
        cubicTo(9.4f * sx, 4.4f * sy, 11.4f * sx, 5.8f * sy, 12f * sx, 7.4f * sy)
        cubicTo(12.6f * sx, 5.8f * sy, 14.6f * sx, 4.4f * sy, 16.8f * sx, 5.8f * sy)
        cubicTo(20.2f * sx, 8.2f * sy, 19.8f * sx, 14.2f * sy, 12f * sx, 19.2f * sy)
        close()
    }
    drawPath(path, tint, style = stroke)
}

private fun DrawScope.drawMic(tint: Color, stroke: Stroke, sx: Float, sy: Float) {
    drawRoundRect(
        color = tint,
        topLeft = Offset(9f * sx, 4f * sy),
        size = Size(6f * sx, 10f * sy),
        cornerRadius = CornerRadius(3f * sx, 3f * sy),
        style = stroke
    )
    val arc = Path().apply {
        moveTo(6.5f * sx, 11.5f * sy)
        cubicTo(6.5f * sx, 16f * sy, 17.5f * sx, 16f * sy, 17.5f * sx, 11.5f * sy)
        moveTo(12f * sx, 15.2f * sy)
        lineTo(12f * sx, 19.5f * sy)
        moveTo(8.5f * sx, 19.5f * sy)
        lineTo(15.5f * sx, 19.5f * sy)
    }
    drawPath(arc, tint, style = stroke)
}

private fun DrawScope.drawWaveform(tint: Color, sw: Float, sx: Float, sy: Float) {
    val bars = listOf(4f to 3f, 8f to 6.5f, 12f to 8.5f, 16f to 5.5f, 20f to 3f)
    bars.forEach { (x, halfH) ->
        drawLine(
            color = tint,
            start = Offset(x * sx, (12f - halfH) * sy),
            end = Offset(x * sx, (12f + halfH) * sy),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawWifi(tint: Color, stroke: Stroke, sx: Float, sy: Float) {
    val outer = Path().apply {
        moveTo(4f * sx, 9.5f * sy)
        cubicTo(8.5f * sx, 5.2f * sy, 15.5f * sx, 5.2f * sy, 20f * sx, 9.5f * sy)
        moveTo(7f * sx, 13f * sy)
        cubicTo(9.8f * sx, 10.2f * sy, 14.2f * sx, 10.2f * sy, 17f * sx, 13f * sy)
    }
    drawPath(outer, tint, style = stroke)
    drawCircle(tint, radius = 1.6f * sx, center = Offset(12f * sx, 17.2f * sy))
}

private fun DrawScope.drawSun(tint: Color, stroke: Stroke, sw: Float, sx: Float, sy: Float) {
    drawCircle(tint, radius = 4.2f * sx, center = Offset(12f * sx, 12f * sy), style = stroke)
    val rays = listOf(
        12f to 3.2f to (12f to 5.2f),
        12f to 18.8f to (12f to 20.8f),
        3.2f to 12f to (5.2f to 12f),
        18.8f to 12f to (20.8f to 12f),
        5.8f to 5.8f to (7.3f to 7.3f),
        16.7f to 16.7f to (18.2f to 18.2f),
        18.2f to 5.8f to (16.7f to 7.3f),
        7.3f to 16.7f to (5.8f to 18.2f)
    )
    rays.forEach { (a, b) ->
        drawLine(tint, Offset(a.first * sx, a.second * sy), Offset(b.first * sx, b.second * sy), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawHaptics(tint: Color, stroke: Stroke, sx: Float, sy: Float) {
    drawRoundRect(
        color = tint,
        topLeft = Offset(8.5f * sx, 5f * sy),
        size = Size(7f * sx, 14f * sy),
        cornerRadius = CornerRadius(2f * sx, 2f * sy),
        style = stroke
    )
    val waves = Path().apply {
        moveTo(5.5f * sx, 8f * sy)
        lineTo(5.5f * sx, 16f * sy)
        moveTo(18.5f * sx, 8f * sy)
        lineTo(18.5f * sx, 16f * sy)
        moveTo(3f * sx, 10f * sy)
        lineTo(3f * sx, 14f * sy)
        moveTo(21f * sx, 10f * sy)
        lineTo(21f * sx, 14f * sy)
    }
    drawPath(waves, tint, style = stroke)
}

private fun DrawScope.drawExport(tint: Color, stroke: Stroke, sx: Float, sy: Float) {
    val path = Path().apply {
        moveTo(12f * sx, 15f * sy)
        lineTo(12f * sx, 4.5f * sy)
        moveTo(8f * sx, 8.2f * sy)
        lineTo(12f * sx, 4.2f * sy)
        lineTo(16f * sx, 8.2f * sy)
        moveTo(5.5f * sx, 13.5f * sy)
        lineTo(5.5f * sx, 18.8f * sy)
        lineTo(18.5f * sx, 18.8f * sy)
        lineTo(18.5f * sx, 13.5f * sy)
    }
    drawPath(path, tint, style = stroke)
}

private fun DrawScope.drawPlaylistAdd(tint: Color, stroke: Stroke, sw: Float, sx: Float, sy: Float) {
    drawLine(tint, Offset(4f * sx, 7f * sy), Offset(15f * sx, 7f * sy), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(tint, Offset(4f * sx, 12f * sy), Offset(13f * sx, 12f * sy), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(tint, Offset(4f * sx, 17f * sy), Offset(11f * sx, 17f * sy), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(tint, Offset(17f * sx, 12f * sy), Offset(17f * sx, 19f * sy), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(tint, Offset(13.5f * sx, 15.5f * sy), Offset(20.5f * sx, 15.5f * sy), strokeWidth = sw, cap = StrokeCap.Round)
}

private fun DrawScope.drawPalette(tint: Color, stroke: Stroke, sx: Float, sy: Float) {
    drawCircle(tint, radius = 8.2f * sx, center = Offset(12f * sx, 12f * sy), style = stroke)
    drawCircle(tint, radius = 1.3f * sx, center = Offset(8.5f * sx, 10f * sy))
    drawCircle(tint, radius = 1.3f * sx, center = Offset(12f * sx, 8f * sy))
    drawCircle(tint, radius = 1.3f * sx, center = Offset(15.5f * sx, 10f * sy))
    drawCircle(tint, radius = 1.6f * sx, center = Offset(14.5f * sx, 15.2f * sy))
}

private fun DrawScope.drawRadio(tint: Color, stroke: Stroke, sx: Float, sy: Float) {
    drawCircle(tint, radius = 1.8f * sx, center = Offset(12f * sx, 11f * sy))
    val path = Path().apply {
        moveTo(12f * sx, 13f * sy)
        lineTo(12f * sx, 19.5f * sy)
        moveTo(8f * sx, 7.5f * sy)
        cubicTo(6f * sx, 9.5f * sy, 6f * sx, 13f * sy, 8f * sx, 15f * sy)
        moveTo(16f * sx, 7.5f * sy)
        cubicTo(18f * sx, 9.5f * sy, 18f * sx, 13f * sy, 16f * sx, 15f * sy)
    }
    drawPath(path, tint, style = stroke)
}

private fun DrawScope.drawPhoto(tint: Color, stroke: Stroke, sx: Float, sy: Float) {
    drawRoundRect(
        color = tint,
        topLeft = Offset(4f * sx, 5f * sy),
        size = Size(16f * sx, 14f * sy),
        cornerRadius = CornerRadius(2.5f * sx, 2.5f * sy),
        style = stroke
    )
    drawCircle(tint, radius = 1.5f * sx, center = Offset(9f * sx, 9.5f * sy))
    val mtn = Path().apply {
        moveTo(5.5f * sx, 17f * sy)
        lineTo(10.5f * sx, 12.5f * sy)
        lineTo(13.5f * sx, 15f * sy)
        lineTo(16.5f * sx, 11.5f * sy)
        lineTo(19f * sx, 17f * sy)
    }
    drawPath(mtn, tint, style = stroke)
}

private fun DrawScope.drawUser(tint: Color, stroke: Stroke, sx: Float, sy: Float) {
    drawCircle(tint, radius = 3.2f * sx, center = Offset(12f * sx, 8.5f * sy), style = stroke)
    val shoulders = Path().apply {
        moveTo(5.5f * sx, 19f * sy)
        cubicTo(6.5f * sx, 14.5f * sy, 17.5f * sx, 14.5f * sy, 18.5f * sx, 19f * sy)
    }
    drawPath(shoulders, tint, style = stroke)
}
