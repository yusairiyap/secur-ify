package com.zr.securify.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Pinch a grid with two fingers to change how many columns it has, like a
 * gallery app. The grid grows or shrinks under your fingers while you pinch,
 * then settles on the nearest column count. Pinching out of two columns turns
 * a list-capable panel into a list, and pinching a list in makes it a grid.
 */
class PinchGrid internal constructor(
    private val key: String,
    private val app: AppState,
    private val scope: CoroutineScope,
    private val minPx: Float,
    val min: Int,
    val max: Int,
    private val onList: ((Boolean) -> Unit)?,
) {
    var list by mutableStateOf(false)
    internal var scale by mutableFloatStateOf(1f)
    internal var pivot by mutableStateOf(Offset.Zero)
    internal var width by mutableIntStateOf(0)
    private val settle = Animatable(1f)

    private val stored get() = app.settings.gridCols[key]

    /** The columns on screen now. */
    val columns: Int
        get() = when {
            list -> 1
            else -> stored ?: (width / minPx).toInt().coerceIn(maxOf(min, 1), max)
        }

    fun cells(adaptive: Dp): GridCells = when {
        list -> GridCells.Fixed(1)
        stored != null -> GridCells.Fixed(stored!!.coerceIn(min, max))
        else -> GridCells.Adaptive(adaptive)
    }

    internal fun finish() {
        val old = columns
        var target = (old / scale).roundToInt()
        val canList = onList != null
        when {
            canList && target <= 1 && scale > 1.15f -> {
                if (!list) onList?.invoke(true)
                target = 1
            }
            else -> {
                target = target.coerceIn(min, max)
                if (list && scale < 0.85f) onList?.invoke(false)
                if (!list || scale < 0.85f) {
                    val k = key
                    app.settings.update { gridCols = gridCols + (k to target) }
                }
            }
        }
        // Keep tiles the size they were under the fingers, then ease back.
        val start = scale * target / old.coerceAtLeast(1)
        scope.launch {
            settle.snapTo(start)
            scale = start
            settle.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = 500f)) { scale = value }
        }
    }
}

@Composable
fun rememberPinchGrid(key: String, list: Boolean, adaptive: Dp, min: Int = 2, max: Int = 6, onList: ((Boolean) -> Unit)? = null): PinchGrid {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    val px = with(LocalDensity.current) { adaptive.toPx() }
    val p = remember(key) { PinchGrid(key, app, scope, px, min, max, onList) }
    p.list = list
    return p
}

/** Put on the box around the grid: two fingers resize it, one finger scrolls as usual. */
fun Modifier.pinchGrid(p: PinchGrid): Modifier = this
    .onSizeChanged { p.width = it.width }
    .pointerInput(p) {
        awaitEachGesture {
            var event = awaitPointerEvent(PointerEventPass.Initial)
            while (event.changes.count { it.pressed } < 2) {
                if (event.changes.none { it.pressed }) return@awaitEachGesture
                event = awaitPointerEvent(PointerEventPass.Initial)
            }
            var moved = false
            while (event.changes.count { it.pressed } >= 2) {
                val zoom = event.calculateZoom()
                if (zoom != 1f) {
                    moved = true
                    p.scale = (p.scale * zoom).coerceIn(0.35f, 2.8f)
                    p.pivot = event.calculateCentroid(useCurrent = true)
                }
                event.changes.forEach { it.consume() }
                event = awaitPointerEvent(PointerEventPass.Initial)
            }
            if (moved) p.finish()
        }
    }
    .graphicsLayer {
        scaleX = p.scale
        scaleY = p.scale
        if (size.width > 0f && size.height > 0f) {
            transformOrigin = TransformOrigin((p.pivot.x / size.width).coerceIn(0f, 1f), (p.pivot.y / size.height).coerceIn(0f, 1f))
        }
    }
