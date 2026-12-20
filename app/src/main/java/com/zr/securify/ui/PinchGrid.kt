package com.zr.securify.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp

/**
 * Pinch a grid with two fingers to change how many columns it has, the way
 * zrGallery does: each step of the pinch adds or takes away a column right
 * away, and the tiles glide to their new places (give them animateItem).
 * Nothing else on screen moves. Spreading past two columns turns a panel
 * that has a list view into a list, and pinching a list makes it a grid.
 */
class PinchGrid internal constructor(
    private val key: String,
    private val app: AppState,
    private val minPx: Float,
    val min: Int,
    val max: Int,
    private val onList: ((Boolean) -> Unit)?,
) {
    var list by mutableStateOf(false)
    /** True while two fingers are down, so the grid can stop scrolling. */
    var pinching by mutableStateOf(false)
    internal var width by mutableIntStateOf(0)
    internal lateinit var haptics: HapticFeedback

    private val stored get() = app.settings.gridCols[key]

    /** The columns on screen now. */
    val columns: Int
        get() = if (list) 1 else stored ?: (width / minPx).toInt().coerceIn(maxOf(min, 1), max)

    fun cells(adaptive: Dp): GridCells = when {
        list -> GridCells.Fixed(1)
        stored != null -> GridCells.Fixed(stored!!.coerceIn(min, max))
        else -> GridCells.Adaptive(adaptive)
    }

    private fun setCols(n: Int) {
        val k = key
        app.settings.update { gridCols = gridCols + (k to n) }
    }

    /** One step: spread for fewer, bigger tiles; pinch for more, smaller ones. */
    internal fun step(bigger: Boolean): Boolean {
        val now = columns
        when {
            bigger && !list && now <= min -> {
                val l = onList ?: return false
                l(true)
                list = true
            }
            bigger && now > min -> setCols(now - 1)
            !bigger && list -> {
                onList?.invoke(false)
                list = false
                setCols(min)
            }
            !bigger && now < max -> setCols(now + 1)
            else -> return false
        }
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        return true
    }
}

@Composable
fun rememberPinchGrid(key: String, list: Boolean, adaptive: Dp, min: Int = 2, max: Int = 6, onList: ((Boolean) -> Unit)? = null): PinchGrid {
    val app = LocalApp.current
    val px = with(LocalDensity.current) { adaptive.toPx() }
    val p = remember(key) { PinchGrid(key, app, px, min, max, onList) }
    p.haptics = LocalHapticFeedback.current
    p.list = list
    return p
}

/** Put on the grid: two fingers change its columns, one finger scrolls as usual. */
fun Modifier.pinchGrid(p: PinchGrid): Modifier = this
    .onSizeChanged { p.width = it.width }
    .pointerInput(p) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var zoom = 1f
            var active = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val pressed = event.changes.count { it.pressed }
                if (pressed == 0) break
                if (pressed >= 2 && !active) { active = true; p.pinching = true }
                if (active) {
                    if (pressed >= 2) {
                        zoom *= event.calculateZoom()
                        if (zoom > 1.18f) { p.step(bigger = true); zoom = 1f }
                        else if (zoom < 0.85f) { p.step(bigger = false); zoom = 1f }
                    }
                    // Once it's a pinch, every touch is ours until all fingers lift.
                    event.changes.forEach { it.consume() }
                }
            }
            if (active) p.pinching = false
        }
    }
