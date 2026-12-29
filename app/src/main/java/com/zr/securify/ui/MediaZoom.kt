package com.zr.securify.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.coroutineScope
import kotlin.math.exp
import kotlin.math.pow
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.toSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** Zoom, pan and a two-finger twist that settles on quarter turns, for the media viewer. Nothing is saved. */
@Stable
class MediaZoomState(private val maxScale: Float = 8f) {
    var scale by mutableFloatStateOf(1f); private set
    var offset by mutableStateOf(Offset.Zero); private set
    var quarter by mutableIntStateOf(0); private set
    var liveDeg by mutableFloatStateOf(0f); private set
    var size = Size.Zero
    val zoomed: Boolean get() = scale > 1.01f

    private fun clamp(o: Offset, s: Float): Offset {
        val mx = (s - 1f) * size.width / 2f
        val my = (s - 1f) * size.height / 2f
        return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
    }

    fun transform(centroid: Offset, zoom: Float, pan: Offset) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val s = (scale * zoom).coerceIn(1f, maxScale)
        val z = s / scale
        offset = clamp(offset * z + (centroid - center) * (1f - z) + pan, s)
        scale = s
    }

    fun pan(delta: Offset) { offset = clamp(offset + delta, scale) }

    fun twist(deg: Float) { liveDeg += deg }

    suspend fun settleTwist() {
        val total = quarter * 90f + liveDeg
        val turns = (total / 90f).roundToInt()
        val rest = total - turns * 90f
        quarter = ((turns % 4) + 4) % 4
        val a = Animatable(rest)
        a.animateTo(0f, tween(220)) { liveDeg = value }
    }

    suspend fun toggle(at: Offset, target: Float = 2.6f) {
        val fromS = scale; val fromO = offset
        val toS = if (zoomed) 1f else target
        val center = Offset(size.width / 2f, size.height / 2f)
        val toO = if (toS == 1f) Offset.Zero else clamp((center - at) * (toS - 1f), toS)
        val a = Animatable(0f)
        a.animateTo(1f, tween(260)) {
            scale = fromS + (toS - fromS) * value
            offset = fromO + (toO - fromO) * value
        }
    }

    fun reset() { scale = 1f; offset = Offset.Zero }

    /** Zooms on the middle, [by] times as big. */
    suspend fun step(by: Float) {
        var had = 0f
        Animatable(0f).animateTo(1f, tween(160)) {
            transform(Offset(size.width / 2f, size.height / 2f), by.toDouble().pow((value - had).toDouble()).toFloat(), Offset.Zero)
            had = value
        }
    }

    /** Turns a quarter turn to the right (or left), with a short slide. */
    suspend fun rotate(right: Boolean = true) {
        val a = Animatable(0f)
        val to = if (right) 90f else -90f
        a.animateTo(to, tween(220)) { liveDeg = value }
        quarter = (((quarter + if (right) 1 else -1) % 4) + 4) % 4
        liveDeg = 0f
    }
}

fun Modifier.zoomLayer(z: MediaZoomState) = graphicsLayer {
    scaleX = z.scale; scaleY = z.scale
    translationX = z.offset.x; translationY = z.offset.y
    rotationZ = z.quarter * 90f + z.liveDeg
}

/** A mouse wheel zooms smoothly in and out of the spot under the mouse. */
private fun Modifier.wheelZoom(z: MediaZoomState, onZoomChanged: (Boolean) -> Unit) = pointerInput(z) {
    coroutineScope {
        var at = Offset.Zero
        // Counted in powers, so every notch zooms by the same share, however far in it is.
        val glide = Glide(this, 0.002f) {
            val was = z.zoomed
            z.transform(at, exp(it), Offset.Zero)
            if (z.zoomed != was) onZoomChanged(z.zoomed)
        }
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent()
                if (e.type != PointerEventType.Scroll) continue
                val c = e.changes.firstOrNull() ?: continue
                if (c.isConsumed || c.scrollDelta.y == 0f) continue
                at = c.position
                glide.push(-c.scrollDelta.y * NOTCH)
                c.consume()
            }
        }
    }
}

/** One notch of the wheel: about a fifth bigger or smaller. */
private const val NOTCH = 0.2f

/** What a one-finger drag that isn't a pan does. 0 leaves it to the pager. */
interface DragHandler {
    fun classify(start: Offset, horizontal: Boolean, size: Size): Int
    fun drag(kind: Int, total: Offset, delta: Offset) {}
    fun end(kind: Int, velocityY: Float) {}
}

fun Modifier.zoomGestures(z: MediaZoomState, scope: CoroutineScope, handler: DragHandler, onZoomChanged: (Boolean) -> Unit) =
    onSizeChanged { z.size = it.toSize() }.wheelZoom(z, onZoomChanged).pointerInput(z) {
        awaitEachGesture {
            z.size = this.size.toSize()
            val down = awaitFirstDown(requireUnconsumed = false)
            val slop = viewConfiguration.touchSlop
            val tracker = VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)
            var total = Offset.Zero
            var kind = -1 // -1 undecided, 0 leave, 1+ handler kinds, 100 pan, 200 multi-touch
            var twisting = false
            var twistSum = 0f
            val wasZoomed = z.zoomed
            while (true) {
                val e = awaitPointerEvent()
                val pressed = e.changes.filter { it.pressed }
                if (pressed.isEmpty()) break
                if (pressed.size >= 2) {
                    if (kind in 1..99) handler.end(kind, 0f)
                    kind = 200
                    val zoom = e.calculateZoom()
                    val pan = e.calculatePan()
                    val c = e.calculateCentroid()
                    val rot = e.calculateRotation()
                    if (!twisting) { twistSum += rot; if (abs(twistSum) > 11.5f) twisting = true }
                    if (twisting) z.twist(rot)
                    if (c != Offset.Unspecified) z.transform(c, zoom, pan)
                    e.changes.forEach { it.consume() }
                    continue
                }
                val c = pressed.first()
                tracker.addPosition(c.uptimeMillis, c.position)
                val delta = c.positionChange()
                total += delta
                if (kind == -1) {
                    if (z.zoomed) kind = 100
                    else if (total.getDistance() > slop) {
                        val horizontal = abs(total.x) > abs(total.y) * 1.2f
                        kind = handler.classify(down.position, horizontal, z.size)
                    }
                }
                when {
                    kind == 100 -> { z.pan(delta); c.consume() }
                    kind in 1..99 -> { handler.drag(kind, total, delta); c.consume() }
                    else -> {}
                }
            }
            if (kind in 1..99) handler.end(kind, tracker.calculateVelocity().y)
            if (twisting) scope.launch { z.settleTwist() }
            if (z.zoomed != wasZoomed) onZoomChanged(z.zoomed)
        }
    }
