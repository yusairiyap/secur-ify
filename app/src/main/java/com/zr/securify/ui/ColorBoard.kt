package com.zr.securify.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private fun hsvOf(c: Int) = FloatArray(3).also { android.graphics.Color.colorToHSV(c, it) }

/**
 * Mixes any colour: a board for how strong and how bright, and a rainbow for which one.
 * [onChange] runs while the finger moves and [onDone] once it lifts.
 */
@Composable
fun ColorBoard(color: Int, onChange: (Int) -> Unit, onDone: () -> Unit) {
    // The hue is kept here, since greys and black have none of their own to read back.
    var hsv by remember { mutableStateOf(hsvOf(color)) }
    if (android.graphics.Color.HSVToColor(hsv) != color) {
        val fresh = hsvOf(color)
        if (fresh[1] < 0.01f || fresh[2] < 0.01f) fresh[0] = hsv[0]
        hsv = fresh
    }
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    fun set(h: Float, s: Float, v: Float) {
        hsv = floatArrayOf(h.coerceIn(0f, 359.9f), s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))
        change(android.graphics.Color.HSVToColor(hsv))
    }
    fun Modifier.track(move: (Offset, androidx.compose.ui.unit.IntSize) -> Unit) = pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            move(down.position, size)
            drag(down.id) { it.consume(); move(it.position, size) }
            done()
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Canvas(
            Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(20.dp))
                .track { p, box -> set(hsv[0], p.x / box.width.coerceAtLeast(1), 1f - p.y / box.height.coerceAtLeast(1)) }
                .semantics { contentDescription = "How strong and bright the colour is" },
        ) {
            drawRect(Color.hsv(hsv[0], 1f, 1f))
            drawRect(Brush.horizontalGradient(listOf(Color.White, Color.White.copy(alpha = 0f))))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            val at = Offset(hsv[1] * size.width, (1f - hsv[2]) * size.height)
            drawCircle(Color.White, 11.dp.toPx(), at, style = Stroke(3.dp.toPx()))
            drawCircle(Color.Black.copy(alpha = 0.35f), 13.dp.toPx(), at, style = Stroke(1.dp.toPx()))
        }
        Canvas(
            Modifier.fillMaxWidth().height(32.dp).clip(CircleShape)
                .track { p, box -> set(p.x / box.width.coerceAtLeast(1) * 360f, hsv[1].coerceAtLeast(0.02f), hsv[2].coerceAtLeast(0.02f)) }
                .semantics { contentDescription = "Which colour" },
        ) {
            drawRect(Brush.horizontalGradient((0..6).map { Color.hsv((it * 60f).coerceAtMost(359.9f), 1f, 1f) }))
            val r = size.height / 2
            val x = (hsv[0] / 360f * size.width).coerceIn(r, (size.width - r).coerceAtLeast(r))
            drawCircle(Color.White, r - 4.dp.toPx(), Offset(x, r), style = Stroke(4.dp.toPx()))
        }
    }
}
