package com.zr.securify.ui

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.UrlUtil
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Where a new tab comes from and where it goes: tabs opened behind fly to their place, and ones opened in front grow. */
@Stable
class TabFlights(private val drag: () -> TabDrag) {
    internal class Trip(val seq: Long, val tab: BrowserTab, val pane: String, val from: Offset?)

    internal val list = mutableStateListOf<Trip>()
    private var seq = 0L
    private var spot = Offset.Zero
    private var spotAt = 0L

    /** Where each pane's tab counter and tab strip are on screen, for as long as they show. */
    internal val counters = HashMap<String, Rect>()
    internal val strips = HashMap<String, Rect>()

    fun touched(x: Float, y: Float) { spot = Offset(x, y); spotAt = SystemClock.uptimeMillis() }

    /** The link that was just tapped. A tab that opens much later, or by itself, has nothing to do with the last touch. */
    fun lastTouch(): Offset? = spot.takeIf { spotAt > 0 && SystemClock.uptimeMillis() - spotAt < 3000 }

    fun launch(tab: BrowserTab, pane: String) {
        // A whole folder opened at once would only be a swarm.
        if (list.size < MOST) list.add(Trip(++seq, tab, pane, lastTouch()))
    }

    fun flying(id: String) = list.any { it.tab.id == id }

    /** How many are still on their way, so a counter only goes up as they land. */
    fun inAir(pane: String?) = list.count { pane == null || it.pane == pane }

    /** Its place in the strip, the strip's end when that's scrolled out of view, or the counter. */
    internal fun goal(t: Trip): Offset? {
        val slot = drag().stripTabs[t.tab.id]?.second?.takeIf { it.width > 1f }
        val strip = strips[t.pane]
        return if (slot != null) Offset(minOf(slot.left + slot.height * 0.6f, slot.right), slot.center.y)
        else if (strip != null) Offset(strip.right, strip.center.y)
        else (counters[t.pane] ?: counters.values.firstOrNull())?.center
    }

    private companion object { const val MOST = 5 }
}

/**
 * A small card for the new tab lifts off the link that was tapped, and curves into the tab's place
 * in the strip or into the tab counter, which lights up as it lands.
 */
@Composable
fun TabFlightLayer(flights: TabFlights) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val room = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        for (t in flights.list.toList()) key(t.seq) { Flight(flights, t, room) { flights.list.removeAll { it.seq == t.seq } } }
    }
}

@Composable
private fun Flight(flights: TabFlights, trip: TabFlights.Trip, room: Size, done: () -> Unit) {
    val tab = trip.tab
    val pop = remember { Animatable(0f) }
    val t = remember { Animatable(0f) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(Unit) {
        launch { pop.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 900f)) }
        // Just long enough to be seen coming off the link.
        delay(120)
        // Slow off the link and quick into its place, like something that's dropped there.
        t.animateTo(1f, tween(430, easing = CubicBezierEasing(0.45f, 0f, 0.75f, 0.9f)))
        done()
    }
    val density = LocalDensity.current
    val gap = with(density) { 34.dp.toPx() }
    val edge = with(density) { 8.dp.toPx() }
    val lift = with(density) { 90.dp.toPx() }
    fun at(p: Float): Offset {
        val half = Offset(size.width / 2f + edge, size.height / 2f + edge)
        val start = trip.from ?: Offset(room.width / 2f, room.height * 0.45f)
        // Above the finger, which would hide it, and never past the screen's edge.
        val from = Offset(start.x.coerceIn(half.x, maxOf(half.x, room.width - half.x)), (start.y - gap).coerceIn(half.y, maxOf(half.y, room.height - half.y)))
        // Looked up as it flies: the strip may still be making room, or the bars sliding back.
        val to = flights.goal(trip) ?: Offset(room.width - gap * 2, gap)
        // It sets off away from where it's going and swings round, so the path is a curve and not a line.
        val bend = Offset(from.x + (to.x - from.x) * 0.25f, if (to.y < from.y) minOf(from.y, to.y + (from.y - to.y) * 0.35f) else from.y - lift)
        val q = 1f - p
        return Offset(q * q * from.x + 2 * q * p * bend.x + p * p * to.x, q * q * from.y + 2 * q * p * bend.y + p * p * to.y)
    }
    Box(
        Modifier
            .onSizeChanged { size = it }
            .offset { at(t.value).let { IntOffset((it.x - size.width / 2f).roundToInt(), (it.y - size.height / 2f).roundToInt()) } }
            .graphicsLayer {
                val p = t.value
                val k = ((0.5f + 0.5f * pop.value) * (1f - 0.74f * p)).coerceAtLeast(0f)
                scaleX = k
                scaleY = k
                alpha = (pop.value * 2f).coerceIn(0f, 1f) * if (p > 0.88f) ((1f - p) / 0.12f).coerceIn(0f, 1f) else 1f
            },
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            shadowElevation = 8.dp,
        ) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp).widthIn(max = 240.dp), verticalAlignment = Alignment.CenterVertically) { NewTabName(tab, 22.dp) }
        }
    }
}

/** What's known of a tab before its page is there: the site's picture and name. */
@Composable
internal fun NewTabName(tab: BrowserTab, icon: Dp) {
    SiteIcon(tab.shownUrl, icon, title = tab.shownTitle, lookUp = !tab.secure)
    Spacer(Modifier.width(10.dp))
    Text(
        tab.shownTitle.ifEmpty { UrlUtil.host(tab.shownUrl).ifEmpty { "New tab" } },
        maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge,
    )
}
