package com.zr.securify.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zr.securify.data.Crop
import com.zr.securify.data.Fill
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** How the editor's canvas, or the [region] of it that shows, is laid into the room there is. */
internal class ViewMap(val cw: Float, val ch: Float, val region: Crop, boxW: Float, boxH: Float, pad: Float) {
    val s: Float
    val ox: Float
    val oy: Float
    init {
        val rw = max(1f, region.w * cw); val rh = max(1f, region.h * ch)
        s = max(0.0001f, min((boxW - 2 * pad) / rw, (boxH - 2 * pad) / rh))
        ox = (boxW - rw * s) / 2f
        oy = (boxH - rh * s) / 2f
    }
    fun toView(x: Float, y: Float) = Offset((x - region.l * cw) * s + ox, (y - region.t * ch) * s + oy)
}

/** Which part of the crop frame a finger grabs, as in CropDrag, or -1 for none. */
internal fun cropHandleAt(c: Crop, m: ViewMap, p: Offset, reach: Float): Int {
    val tl = m.toView(c.l * m.cw, c.t * m.ch)
    val br = m.toView(c.r * m.cw, c.b * m.ch)
    // The nearest corner, so a tiny frame can still be made bigger from any of them.
    val corner = listOf(tl, Offset(br.x, tl.y), br, Offset(tl.x, br.y)).withIndex().minBy { (it.value - p).getDistance() }
    if ((corner.value - p).getDistance() <= reach * 1.3f) return corner.index
    val inY = p.y in tl.y..br.y; val inX = p.x in tl.x..br.x
    return when {
        inY && abs(p.x - tl.x) <= reach -> 4
        inX && abs(p.y - tl.y) <= reach -> 5
        inY && abs(p.x - br.x) <= reach -> 6
        inX && abs(p.y - br.y) <= reach -> 7
        inX && inY -> 8
        else -> -1
    }
}

/** "+12", "-5" or "0". */
internal fun signed(v: Float) = v.roundToInt().let { if (it > 0) "+$it" else "$it" }

/** One tool of the editor, along the bottom or on top of the panel beside the picture. */
@Composable
internal fun ToolTab(icon: ImageVector, label: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val back by animateColorAsState(if (on) cs.secondaryContainer else cs.secondaryContainer.copy(alpha = 0f), Motion.fade(), label = "tool")
    val ink = if (on) cs.onSecondaryContainer else cs.onSurfaceVariant
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(back).clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = ink)
        Spacer(Modifier.height(3.dp))
        Text(label, color = ink, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

/** A square button with a small name under it. [changed] puts a dot on one whose value was changed. */
@Composable
internal fun EditTile(label: String, on: Boolean = false, changed: Boolean = false, enabled: Boolean = true, onClick: () -> Unit, picture: @Composable BoxScope.() -> Unit) {
    val cs = MaterialTheme.colorScheme
    val back by animateColorAsState(if (on) cs.primaryContainer else cs.surfaceContainerHighest, Motion.fade(), label = "tile")
    Column(
        Modifier.width(66.dp).graphicsLayer { alpha = if (enabled) 1f else 0.4f }.clip(RoundedCornerShape(17.dp)).clickable(enabled = enabled, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(17.dp)).background(back), contentAlignment = Alignment.Center) {
            picture()
            if (changed) Box(Modifier.align(Alignment.TopEnd).padding(7.dp).size(7.dp).background(cs.primary, CircleShape))
        }
        Text(
            label, Modifier.padding(top = 4.dp, bottom = 2.dp), color = if (on) cs.primary else cs.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun EditTile(icon: ImageVector, label: String, on: Boolean = false, changed: Boolean = false, enabled: Boolean = true, turned: Float = 0f, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    EditTile(label, on, changed, enabled, onClick) {
        Icon(icon, null, Modifier.size(24.dp).graphicsLayer { rotationZ = turned }, tint = if (on) cs.onPrimaryContainer else cs.onSurface)
    }
}

/** Tiles in a row that scrolls sideways when they don't fit. */
@Composable
internal fun TileRow(content: @Composable () -> Unit) =
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) { content() }

@Composable
internal fun TileGap() = Box(Modifier.padding(horizontal = 4.dp, vertical = 10.dp).size(1.dp, 32.dp).background(MaterialTheme.colorScheme.outlineVariant))

/** A slider with its icon, its value, and a button that puts it back. */
@Composable
internal fun EditSlider(
    icon: ImageVector, title: String, valueText: String, value: Float, range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit, onDone: () -> Unit, onReset: (() -> Unit)? = null, turned: Float = 0f,
) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(22.dp).graphicsLayer { rotationZ = turned }, tint = cs.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Slider(value.coerceIn(range), onChange, Modifier.weight(1f).semantics { contentDescription = title }, valueRange = range, onValueChangeFinished = onDone)
        // Wide enough for the longest value, so the slider keeps its length while it's dragged.
        Text(valueText, Modifier.widthIn(min = 56.dp), color = cs.onSurface, style = MaterialTheme.typography.labelLarge, maxLines = 1, textAlign = TextAlign.End)
        if (onReset != null) IconButton(onReset, enabled = value != 0f) {
            Icon(Icons.Rounded.RestartAlt, "Put back", Modifier.size(20.dp), tint = cs.onSurfaceVariant.copy(alpha = if (value != 0f) 1f else 0.3f))
        }
    }
}

/** A frame of the shape [ratio] (width over height). 0 is a dashed square, for any shape. */
@Composable
internal fun AspectShape(ratio: Float, on: Boolean) {
    val ink = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.size(28.dp)) {
        val most = size.minDimension
        val (w, h) = if (ratio <= 0f) most * 0.8f to most * 0.8f else if (ratio >= 1f) most to most / ratio else most * ratio to most
        drawRoundRect(
            ink, Offset((size.width - w) / 2f, (size.height - h) / 2f), Size(w, h), CornerRadius(3.dp.toPx()),
            style = Stroke(2.dp.toPx(), pathEffect = if (ratio <= 0f) PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.5.dp.toPx())) else null),
        )
    }
}

/** A small picture of what each fill does with the corners perspective leaves empty. */
@Composable
internal fun FillSample(f: Fill) {
    val photo = MaterialTheme.colorScheme.primary
    val edge = MaterialTheme.colorScheme.outline
    Canvas(Modifier.size(32.dp)) {
        val w = size.width; val h = size.height
        val back = when (f) {
            Fill.Black -> Color.Black
            Fill.White -> Color.White
            Fill.Blur -> photo.copy(alpha = 0.3f)
            Fill.Mirror, Fill.Stretch -> photo.copy(alpha = 0.55f)
            Fill.Crop -> Color.Transparent
        }
        drawRect(back)
        drawPath(Path().apply { moveTo(w * 0.22f, h * 0.12f); lineTo(w * 0.78f, h * 0.12f); lineTo(w * 0.92f, h * 0.88f); lineTo(w * 0.08f, h * 0.88f); close() }, photo)
        if (f == Fill.Crop) drawRect(Color.White, Offset(w * 0.24f, h * 0.2f), Size(w * 0.52f, h * 0.6f), style = Stroke(1.5.dp.toPx()))
        if (f == Fill.Stretch) for (k in 0..2) for (x in listOf(0.04f + k * 0.04f, 0.96f - k * 0.04f)) drawLine(Color.White.copy(alpha = 0.7f), Offset(w * x, h * 0.2f), Offset(w * x, h * 0.6f), 1.dp.toPx())
        drawRect(edge, style = Stroke(1.dp.toPx()))
    }
}

/** A grid leaning back, as the icon library has only crop frames, which can't be told from the crop tool. */
internal val PerspectiveIcon: ImageVector by lazy {
    ImageVector.Builder("Perspective", 24.dp, 24.dp, 24f, 24f).apply {
        path(stroke = androidx.compose.ui.graphics.SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round, strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round) {
            moveTo(7.5f, 5f); lineTo(16.5f, 5f); lineTo(21f, 19f); lineTo(3f, 19f); close()
            moveTo(5.6f, 11f); lineTo(18.4f, 11f)
            moveTo(12f, 5f); lineTo(12f, 19f)
        }
    }.build()
}
