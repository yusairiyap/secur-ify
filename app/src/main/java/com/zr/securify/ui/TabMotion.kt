package com.zr.securify.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.currentCoroutineContext

/**
 * How a new tab moves. It's always the same small card with the site's icon, made at the link: in front it opens
 * out into the page, and behind it goes into the tab counter. Times and curves are close to Chrome's.
 */
object TabMotion {
    /** The card's side, its corners and the icon on it, and the icon once the card is the whole page, in dp. */
    const val CARD = 40f
    const val ROUND = 13f
    const val ICON = 22f
    const val BIG_ICON = 56f

    const val OPEN = 360
    const val FLY = 560
    const val HOP = 420

    /** How far into the flight the card reaches the counter. What's left is it going in. */
    const val LANDS = 0.8f

    /** A moment as the small card, so it's seen where it comes from, then a long, soft stop. */
    private val OPENING: Easing = CubicBezierEasing(0.3f, 0f, 0.1f, 1f)
    private val FLYING: Easing = CubicBezierEasing(0.35f, 0f, 0.1f, 1f)
    private val SETTLING: Easing = CubicBezierEasing(0f, 0f, 0.2f, 1f)

    fun opened(t: Float) = OPENING.transform(t.coerceIn(0f, 1f))

    /** The part of [t] between [a] and [b], from 0 to 1. */
    fun part(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)

    /** The card at [v] of the way from the link to the whole pane. Its edges move; nothing on it is stretched. */
    fun card(from: Offset, room: Size, side: Float, v: Float): Rect {
        val at = Offset(from.x.coerceIn(0f, room.width), from.y.coerceIn(0f, room.height))
        return lerp(Rect(at, side / 2f), Rect(Offset.Zero, room), v)
    }

    /** Its corners, in dp: rounder as it grows, and square by the time it meets the pane's edges. */
    fun corner(v: Float): Float = (ROUND + 15f * (v * 2.5f).coerceAtMost(1f)) * (1f - v * v * v * v)

    /** On the way to the counter: along first and then into it, a quarter of a soft circle. */
    fun arc(from: Offset, to: Offset, t: Float): Offset {
        val p = FLYING.transform(part(t, 0.04f, LANDS))
        val bend = Offset(from.x + (to.x - from.x) * 0.85f, from.y + (to.y - from.y) * 0.15f)
        val q = 1f - p
        return Offset(q * q * from.x + 2 * q * p * bend.x + p * p * to.x, q * q * from.y + 2 * q * p * bend.y + p * p * to.y)
    }

    /** The size it's drawn at: it comes up out of the link, is the counter's size when it gets there, and goes in. */
    fun flySize(t: Float): Float = when {
        t < 0.2f -> 0.4f + 0.6f * SETTLING.transform(t / 0.2f)
        t < LANDS -> 1f - 0.4f * part(t, 0.3f, LANDS)
        else -> 0.6f - 0.4f * part(t, LANDS, 1f)
    }

    fun flyAlpha(t: Float): Float = part(t, 0f, 0.08f) * (1f - part(t, LANDS + 0.04f, 1f))

    /** Where there's a tab strip the tab itself opens up there, so the card only lifts off the link towards it. */
    fun hop(from: Offset, up: Float, t: Float) = Offset(from.x, from.y - up * SETTLING.transform(t.coerceIn(0f, 1f)))
    fun hopSize(t: Float): Float = 0.4f + 0.6f * SETTLING.transform(part(t, 0f, 0.27f))
    fun hopAlpha(t: Float): Float = part(t, 0f, 0.1f) * (1f - part(t, 0.5f, 1f))
}

/**
 * Goes from 0 to 1 in [millis]. Making a page and putting it on screen keeps the phone busy for a few frames just as
 * a tab opens. An ordinary animation runs on meanwhile and is half over once it's seen, so here lost time isn't skipped.
 */
suspend fun steadily(millis: Int, each: (Float) -> Unit) {
    val scale = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f
    if (scale > 0f) {
        each(0f)
        // The new page joins the screen in the first of these.
        withFrameNanos { }
        var last = withFrameNanos { it }
        var at = 0f
        while (at < 1f) withFrameNanos { now ->
            at = (at + ((now - last) / 1_000_000f).coerceIn(0f, LONGEST) / (millis * scale)).coerceAtMost(1f)
            last = now
            each(at)
        }
    }
    each(1f)
}

/** The longest frame taken at its full length, in milliseconds: a screen that draws 30 times a second is still on time. */
private const val LONGEST = 34f

/** A tab opening out from a link in one pane: which one, from where in the pane, and how far it is. */
@Stable
internal class Opening {
    var tab by mutableStateOf<String?>(null)
    var from by mutableStateOf<Offset?>(null)
    var v by mutableFloatStateOf(1f)

    fun card(room: Size, density: Density): Rect =
        TabMotion.card(from ?: Offset(room.width / 2f, room.height / 2f), room, TabMotion.CARD * density.density, v)

    fun corner(room: Size, density: Density): Float =
        (TabMotion.corner(v) * density.density).coerceIn(0f, card(room, density).minDimension / 2f)

    /** The card as an outline, so what's on it is cut to it and it throws a shadow. */
    fun shape(): Shape = object : Shape {
        override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
            Outline.Rounded(RoundRect(card(size, density), CornerRadius(corner(size, density))))
    }
}
