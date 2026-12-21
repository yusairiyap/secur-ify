package com.zr.securify.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Material 3 Expressive's wavy progress, drawn here because the Compose version in use doesn't have it.

/** A phase going round while [moving]. No animation runs at all when it isn't. */
@Composable
private fun rememberPhase(moving: Boolean, millis: Int): State<Float> {
    if (!moving) return remember { mutableFloatStateOf(0f) }
    return rememberInfiniteTransition(label = "wave").animateFloat(
        0f, 1f, infiniteRepeatable(tween(millis, easing = LinearEasing)), label = "phase",
    )
}

/**
 * How far along something is, as a travelling wave. It lies flat when [moving] is off,
 * so a paused download looks paused. A null [value] means nobody knows how long it takes.
 */
@Composable
fun WavyProgress(
    value: Float?, modifier: Modifier = Modifier, moving: Boolean = true,
    color: Color = MaterialTheme.colorScheme.primary, track: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
) {
    val phase = rememberPhase(moving, 1100)
    val sweep = rememberPhase(moving && value == null, 1700)
    val shown by animateFloatAsState((value ?: 0f).coerceIn(0f, 1f), tween(420), label = "value")
    val wave by animateFloatAsState(if (moving) 1f else 0f, tween(350), label = "height")
    Canvas(
        modifier.fillMaxWidth().height(12.dp).semantics {
            progressBarRangeInfo = if (value == null) ProgressBarRangeInfo.Indeterminate else ProgressBarRangeInfo(value.coerceIn(0f, 1f), 0f..1f)
        },
    ) {
        val stroke = 4.dp.toPx()
        val pad = stroke / 2
        val room = (size.width - stroke).coerceAtLeast(0f)
        val gap = 7.dp.toPx()
        val from: Float
        val to: Float
        if (value == null) {
            val head = sweep.value * 1.5f
            from = pad + room * (head - 0.5f).coerceIn(0f, 1f)
            to = pad + room * head.coerceIn(0f, 1f)
        } else {
            from = pad
            to = pad + room * shown
        }
        val y = size.height / 2
        if (from - gap > pad) drawLine(track, Offset(pad, y), Offset(from - gap, y), stroke, StrokeCap.Round)
        if (to + gap < size.width - pad) {
            drawLine(track, Offset(to + gap, y), Offset(size.width - pad, y), stroke, StrokeCap.Round)
            drawCircle(color, stroke / 2, Offset(size.width - pad, y))
        }
        // Flatter at the ends, so it doesn't jump as it starts and as it finishes.
        val tall = 3.dp.toPx() * wave * if (value == null) 1f else (minOf(shown, 1f - shown) * 12f).coerceIn(0f, 1f)
        waveLine(from, to, y, tall, 26.dp.toPx(), phase.value, color, stroke)
    }
}

private fun DrawScope.waveLine(from: Float, to: Float, y: Float, tall: Float, length: Float, phase: Float, color: Color, stroke: Float) {
    if (to - from < 1f) {
        if (to > from) drawCircle(color, stroke / 2, Offset(from, y))
        return
    }
    if (tall < 0.3f) {
        drawLine(color, Offset(from, y), Offset(to, y), stroke, StrokeCap.Round)
        return
    }
    val path = Path()
    val step = 2.dp.toPx()
    fun at(x: Float) = y + tall * sin(((x / length) - phase) * 2 * PI).toFloat()
    path.moveTo(from, at(from))
    var x = from + step
    while (x < to) {
        path.lineTo(x, at(x))
        x += step
    }
    path.lineTo(to, at(to))
    drawPath(path, color, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** The same wave bent into a ring, for progress around an icon. */
@Composable
fun WavyRing(
    value: Float?, modifier: Modifier = Modifier, moving: Boolean = true,
    color: Color = MaterialTheme.colorScheme.primary, track: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
    width: Dp = 3.dp,
) {
    val phase = rememberPhase(moving, 1600)
    val shown by animateFloatAsState((value ?: 0.3f).coerceIn(0f, 1f), tween(420), label = "value")
    val wave by animateFloatAsState(if (moving && (value ?: 0f) < 1f) 1f else 0f, tween(350), label = "height")
    Canvas(modifier) {
        val stroke = width.toPx()
        val tall = 1.6.dp.toPx() * wave
        val r = size.minDimension / 2 - stroke / 2 - 1.6.dp.toPx()
        if (r <= 0f) return@Canvas
        val start = if (value == null) phase.value * 360f - 90f else -90f
        val arc = 360f * shown
        val rest = 360f - arc - 28f
        if (rest > 0f) {
            drawArc(
                track, start + arc + 14f, rest, false, Offset(center.x - r, center.y - r),
                androidx.compose.ui.geometry.Size(r * 2, r * 2), style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        if (arc <= 0.5f) return@Canvas
        val path = Path()
        var a = 0f
        var first = true
        while (true) {
            val deg = start + a
            val rad = deg * PI / 180
            val rr = r + tall * sin(rad * 10 - phase.value * 2 * PI).toFloat()
            val px = center.x + rr * cos(rad).toFloat()
            val py = center.y + rr * sin(rad).toFloat()
            if (first) path.moveTo(px, py) else path.lineTo(px, py)
            first = false
            if (a >= arc) break
            a = (a + 3f).coerceAtMost(arc)
        }
        drawPath(path, color, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Shows something small, like a tick, with a springy pop. */
@Composable
fun PopVisible(shown: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    AnimatedVisibility(
        shown, modifier,
        enter = scaleIn(Motion.lively(), 0.3f) + fadeIn(Motion.fade()),
        exit = scaleOut(tween(120), 0.6f) + fadeOut(tween(120)),
    ) { content() }
}
