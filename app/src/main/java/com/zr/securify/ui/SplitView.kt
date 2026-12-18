package com.zr.securify.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zr.securify.browser.Axis
import com.zr.securify.browser.LayoutNode
import com.zr.securify.browser.Layouts
import com.zr.securify.browser.PaneNode
import com.zr.securify.browser.SplitNode

/**
 * Draws a layout tree. Drag a divider to resize, double-tap it to make the
 * panes even again. With [live] off, an outline follows the finger and the
 * panes resize once, when it lets go (smoother with pages).
 */
@Composable
fun SplitView(node: LayoutNode, live: Boolean, tick: Int, gap: Dp = 10.dp, pane: @Composable (String) -> Unit) {
    when (node) {
        is PaneNode -> key(node.id) { Box(Modifier.fillMaxSize()) { pane(node.id) } }
        is SplitNode -> SplitBox(node, live, tick, gap, pane)
    }
}

@Composable
private fun SplitBox(node: SplitNode, live: Boolean, tick: Int, gap: Dp, pane: @Composable (String) -> Unit) {
    val app = LocalApp.current
    val horizontal = node.axis == Axis.HORIZONTAL
    var dragIndex by remember { mutableStateOf(-1) }
    var dragDelta by remember { mutableFloatStateOf(0f) }
    val gapPx = with(LocalDensity.current) { gap.toPx() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val full = with(LocalDensity.current) { if (horizontal) maxWidth.toPx() else maxHeight.toPx() }
        val extent = (full - gapPx * (node.children.size - 1)).coerceAtLeast(1f)
        val total = node.weights.sum()
        val content: @Composable ((Float) -> Modifier) -> Unit = { weighted ->
            node.children.forEachIndexed { i, child ->
                val w = (node.weights[i] / total).toFloat().coerceAtLeast(0.0001f)
                Box(weighted(w)) { SplitView(child, live, tick, gap, pane) }
                if (i < node.children.size - 1) {
                    Divider(
                        horizontal, gap,
                        onStart = { if (!live) { dragIndex = i; dragDelta = 0f } },
                        onDrag = { d ->
                            if (live) app.model.resizeSplit(node, i, (d / extent).toDouble())
                            else if (dragIndex == i) dragDelta = clampDelta(node, i, dragDelta + d, extent)
                        },
                        onEnd = {
                            if (dragIndex == i) {
                                app.model.resizeSplit(node, i, (dragDelta / extent).toDouble())
                                dragIndex = -1
                                dragDelta = 0f
                            }
                        },
                        onReset = { app.model.evenSplit(node) },
                    )
                }
            }
        }
        if (horizontal) Row(Modifier.fillMaxSize()) { content { Modifier.fillMaxHeight().weight(it) } }
        else Column(Modifier.fillMaxSize()) { content { Modifier.fillMaxWidth().weight(it) } }
        if (dragIndex >= 0) {
            val color = MaterialTheme.colorScheme.primary
            val weights = node.weights.toList()
            Canvas(Modifier.fillMaxSize()) {
                val cross = if (horizontal) size.height else size.width
                val t = weights.sum()
                fun startOf(i: Int): Float {
                    var pos = 0f
                    for (j in 0 until i) pos += (weights[j] / t * extent).toFloat() + gapPx
                    return pos
                }
                val start = startOf(dragIndex)
                val end = startOf(dragIndex + 1) + (weights[dragIndex + 1] / t * extent).toFloat()
                val split = start + (weights[dragIndex] / t * extent).toFloat() + dragDelta
                fun span(a: Float, b: Float) = if (horizontal) Rect(a, 0f, b, cross) else Rect(0f, a, cross, b)
                for (r in listOf(span(start, split), span(split + gapPx, end))) {
                    val d = r.deflate(2f)
                    drawRoundRect(color.copy(alpha = 0.10f), d.topLeft, d.size, CornerRadius(10.dp.toPx()))
                    drawRoundRect(color, d.topLeft, d.size, CornerRadius(10.dp.toPx()), style = Stroke(2.5.dp.toPx()))
                }
                val mid = split + gapPx / 2
                val bar = if (horizontal) Rect(mid - 3.dp.toPx(), cross / 2 - 32.dp.toPx(), mid + 3.dp.toPx(), cross / 2 + 32.dp.toPx())
                else Rect(cross / 2 - 32.dp.toPx(), mid - 3.dp.toPx(), cross / 2 + 32.dp.toPx(), mid + 3.dp.toPx())
                drawRoundRect(color, bar.topLeft, Size(bar.width, bar.height), CornerRadius(4.dp.toPx()))
            }
        }
    }
}

/** Keeps the outline within the sizes [Layouts.resize] allows (12% at least). */
private fun clampDelta(node: SplitNode, i: Int, delta: Float, extent: Float): Float {
    val total = node.weights.sum()
    val a = node.weights[i] / total
    val b = node.weights[i + 1] / total
    val na = (a + delta / extent).coerceIn(0.12, a + b - 0.12)
    return ((na - a) * extent).toFloat()
}

@Composable
private fun Divider(horizontal: Boolean, size: Dp, onStart: () -> Unit, onDrag: (Float) -> Unit, onEnd: () -> Unit, onReset: () -> Unit) {
    var active by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val cs = MaterialTheme.colorScheme
    val thin by animateDpAsState(if (active) 6.dp else 4.dp, label = "thin")
    val long by animateDpAsState(if (active) 56.dp else 36.dp, label = "long")
    Box(
        (if (horizontal) Modifier.width(size).fillMaxHeight() else Modifier.height(size).fillMaxWidth())
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { onReset() }) }
            .pointerInput(horizontal) {
                detectDragGestures(
                    onDragStart = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        active = true
                        onStart()
                    },
                    onDragEnd = { active = false; onEnd() },
                    onDragCancel = { active = false; onEnd() },
                    onDrag = { change, amount ->
                        change.consume()
                        onDrag(if (horizontal) amount.x else amount.y)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(if (horizontal) thin else long, if (horizontal) long else thin)
                .background(if (active) cs.primary else cs.outlineVariant, RoundedCornerShape(4.dp)),
        )
    }
}
