package com.zr.securify.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import android.graphics.Bitmap
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.zr.securify.core.LocalBaseTheme
import com.zr.securify.core.Painted
import com.zr.securify.core.backOf
import com.zr.securify.core.ownerOf
import com.zr.securify.core.paint
import com.zr.securify.core.styleOf
import com.zr.securify.data.AreaStyle
import com.zr.securify.data.Ink
import com.zr.securify.data.ThemeArea
import kotlin.math.max
import kotlin.math.roundToInt

/** The movement every screen shares: things that move spring, things that only fade don't. */
object Motion {
    fun <T> move(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.82f, stiffness = 420f)
    fun <T> lively(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.6f, stiffness = 500f)
    fun <T> fade(): FiniteAnimationSpec<T> = tween(200)

    /**
     * Going one step further into something, or back out of it, [depth] steps in: the deeper page is a
     * card that slides over the one it came from, like a panel over the page. Give each page [stepCard].
     */
    fun step(deeper: Boolean, depth: Int): ContentTransform {
        val time = tween<androidx.compose.ui.unit.IntOffset>(320, easing = FastOutSlowInEasing)
        // Not fully still underneath, so it's felt to be behind.
        return if (deeper) ContentTransform(slideInHorizontally(time) { it }, slideOutHorizontally(time) { -it / 5 }, depth.toFloat())
        else ContentTransform(slideInHorizontally(time) { -it / 5 }, slideOutHorizontally(time) { it }, depth.toFloat())
    }

    /** For what stays the same on a step around it, like a folder that shows again from under a zip file. Its page comes into view then, and would fade in. */
    val still get() = ContentTransform(androidx.compose.animation.EnterTransition.None, androidx.compose.animation.ExitTransition.None, sizeTransform = null)

    /** For a few words above such pages, which stay in place while those slide: they fade into the next ones, and slip along by [deeper] steps. */
    fun slip(deeper: Int): ContentTransform {
        val time = tween<androidx.compose.ui.unit.IntOffset>(320, easing = FastOutSlowInEasing)
        val way = deeper.coerceIn(-1, 1)
        return ContentTransform(
            fadeIn(tween(240, 40)) + slideInHorizontally(time) { it / 10 * way }, fadeOut(tween(200)) + slideOutHorizontally(time) { -it / 10 * way },
            sizeTransform = androidx.compose.animation.SizeTransform(clip = false) { _, _ -> tween(320, easing = FastOutSlowInEasing) },
        )
    }
}

/**
 * A page of [Motion.step]: solid, so what it lies over doesn't show through, with round corners and a
 * shade along its edge while it moves. Not Android's own shadow: that also lies under the page, and
 * showed through it as a dim flash once the page stood still and had let go of its background.
 */
@Composable
fun androidx.compose.animation.AnimatedVisibilityScope.stepCard(area: ThemeArea): Modifier {
    val moving = transition.currentState != transition.targetState
    if (!moving) return Modifier
    return Modifier.drawBehind {
        val wide = 14.dp.toPx()
        drawRect(
            androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.16f)), startX = -wide, endX = 0f),
            topLeft = androidx.compose.ui.geometry.Offset(-wide, 0f), size = androidx.compose.ui.geometry.Size(wide, size.height),
        )
    }.graphicsLayer {
        shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp)
        clip = true
    }.areaBackground(area)
}

/** True inside a panel that opened as a pane on the right, which uses its whole height. */
val LocalSidePanel = compositionLocalOf { false }

/** A panel's height: a share of the screen as a sheet, all of it as a pane on the right. */
@Composable
fun panelShare(share: Float): Float = if (LocalSidePanel.current) 1f else share

/**
 * Gives everything inside [area] that area's colours. The background is separate, in
 * [areaBackground], because some areas are drawn by several pieces.
 */
@Composable
fun ThemedArea(area: ThemeArea, solid: Boolean = false, content: @Composable () -> Unit) {
    val base = LocalBaseTheme.current
    val (colors, scheme) = remember(base, area, solid) { base.paint(area, solid) }
    Painted(colors, scheme, content)
}

/** An area's own background: its picture as framed, or its colour. [picture] off leaves just the colour. */
@Composable
fun Modifier.areaBackground(area: ThemeArea, picture: Boolean = true): Modifier {
    val base = LocalBaseTheme.current
    val back = base.backOf(area)
    val path = if (picture) base.styleOf(area)?.image else null
    val image = rememberThemeImage(path)
    if (path == null || image == null) return background(back)
    val owner = base.ownerOf(area)
    return drawBehind {
        // Read here, not while composing, so framing a picture only redraws it.
        val style = base.live()[owner]
        drawRect(back)
        if (style != null) drawFramed(image, style)
    }
}

/** A theme picture, sized for this screen, with small copies made ahead so it stays clean when drawn small. */
@Composable
fun rememberThemeImage(path: String?): ImageBitmap? {
    val c = LocalConfiguration.current
    val px = with(LocalDensity.current) { max(c.screenWidthDp, c.screenHeightDp).dp.roundToPx() }
    val image = rememberFileImage(path, px.coerceIn(720, 2560))
    return remember(image) { image?.also { runCatching { it.asAndroidBitmap().setHasMipMap(true) } } }
}

/** Fills the space with the picture, zoomed and moved as [style] says, toned down for the text over it. */
fun DrawScope.drawFramed(image: ImageBitmap, style: AreaStyle) {
    if (image.width <= 0 || image.height <= 0 || size.width <= 0f || size.height <= 0f) return
    val f = frameOf(image.width, image.height, size.width, size.height, style)
    clipRect {
        drawImage(
            image,
            dstOffset = IntOffset(f.left.roundToInt(), f.top.roundToInt()),
            dstSize = IntSize(f.width.roundToInt().coerceAtLeast(1), f.height.roundToInt().coerceAtLeast(1)),
            filterQuality = FilterQuality.Medium,
        )
        if (style.shade > 0f) drawRect(Color(Ink.shadeOf(style)), alpha = style.shade.coerceIn(0f, 1f))
    }
}

/** Where a picture lands in a space, and how far it can still move each way. */
class Framing(val left: Float, val top: Float, val width: Float, val height: Float, val slackX: Float, val slackY: Float)

fun frameOf(imageW: Int, imageH: Int, w: Float, h: Float, style: AreaStyle): Framing {
    val k = max(w / imageW, h / imageH) * style.scale.coerceIn(1f, AreaStyle.MAX_SCALE)
    val dw = imageW * k
    val dh = imageH * k
    val sx = ((dw - w) / 2f).coerceAtLeast(0f)
    val sy = ((dh - h) / 2f).coerceAtLeast(0f)
    return Framing((w - dw) / 2f + sx * style.x, (h - dh) / 2f + sy * style.y, dw, dh, sx, sy)
}

/** A pinch or drag on a picture: the same style, moved and zoomed, never showing past its edges. */
fun AreaStyle.nudged(zoom: Float, panX: Float, panY: Float, imageW: Int, imageH: Int, w: Float, h: Float): AreaStyle {
    val before = frameOf(imageW, imageH, w, h, this)
    val bigger = (scale * zoom).coerceIn(1f, AreaStyle.MAX_SCALE)
    val grew = bigger / scale
    val after = frameOf(imageW, imageH, w, h, copy(scale = bigger))
    fun place(at: Float, slack: Float, pan: Float, room: Float) =
        if (room <= 0.5f) 0f else ((at * slack * grew + pan) / room).coerceIn(-1f, 1f)
    return copy(
        scale = bigger,
        x = place(x, before.slackX, panX, after.slackX),
        y = place(y, before.slackY, panY, after.slackY),
    )
}

/** A picture's average colour, leaning on nothing clever: the picture shrunk to a few dots. */
fun averageColor(b: Bitmap): Int {
    val s = Bitmap.createScaledBitmap(b, 12, 12, true)
    var r = 0L; var g = 0L; var bl = 0L
    for (y in 0 until 12) for (x in 0 until 12) {
        val c = s.getPixel(x, y)
        r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; bl += c and 0xFF
    }
    if (s !== b) s.recycle()
    return (0xFF shl 24) or ((r / 144).toInt() shl 16) or ((g / 144).toInt() shl 8) or (bl / 144).toInt()
}
