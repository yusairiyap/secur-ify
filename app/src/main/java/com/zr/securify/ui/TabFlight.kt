package com.zr.securify.ui

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.zr.securify.browser.BrowserTab
import kotlin.math.roundToInt

/** Tabs opened behind, each on its way from the link to the tab counter, and where the last touch was. */
@Stable
class TabFlights {
    internal class Trip(val seq: Long, val tab: BrowserTab, val pane: String, val from: Offset?) {
        var landed by mutableStateOf(false)
    }

    internal val list = mutableStateListOf<Trip>()
    private var seq = 0L
    private var spot = Offset.Zero
    private var spotAt = 0L

    /** Where each pane's tab counter is on screen, and which panes have a tab strip, for as long as they show. */
    internal val counters = HashMap<String, Rect>()
    internal val strips = HashSet<String>()

    /** How many have landed in each pane, so its counter or strip can answer. */
    internal val landings = mutableStateMapOf<String, Int>()

    fun touched(x: Float, y: Float) { spot = Offset(x, y); spotAt = SystemClock.uptimeMillis() }

    /** The link that was just tapped. A tab that opens much later, or by itself, has nothing to do with the last touch. */
    fun lastTouch(): Offset? = spot.takeIf { spotAt > 0 && SystemClock.uptimeMillis() - spotAt < 3000 }

    /** Set on tablets. */
    var tablet = false

    /** On a tablet, or with a tab strip, no card moves: the page is just there, and the strip shows the new tab. */
    fun still(pane: String) = tablet || pane in strips

    /** Tabs that just opened behind and have yet to light up in the strip. */
    internal val lit = mutableStateListOf<String>()

    fun launch(tab: BrowserTab, pane: String) {
        if (still(pane)) {
            if (pane in strips) lit.add(tab.id)
            landings[pane] = (landings[pane] ?: 0) + 1
        } else if (list.size < MOST) list.add(Trip(++seq, tab, pane, lastTouch())) // A whole folder opened at once would only be a swarm.
    }

    internal fun land(t: Trip) {
        if (t.landed) return
        t.landed = true
        landings[t.pane] = (landings[t.pane] ?: 0) + 1
    }

    fun flying(id: String) = list.any { it.tab.id == id && !it.landed }

    /** How many are still on their way, so a counter only goes up as they land. */
    fun inAir(pane: String?) = list.count { !it.landed && (pane == null || it.pane == pane) }

    internal fun goal(t: Trip): Offset? = (counters[t.pane] ?: counters.values.firstOrNull())?.center

    private companion object { const val MOST = 5 }
}

/**
 * On phones, a small card with the site's icon comes up out of the link that was tapped and goes into the tab counter,
 * which swells as it takes it in.
 */
@Composable
fun TabFlightLayer(flights: TabFlights) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val room = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        for (t in flights.list.toList()) key(t.seq) { Flight(flights, t, room) }
    }
}

@Composable
private fun Flight(flights: TabFlights, trip: TabFlights.Trip, room: Size) {
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        steadily(TabMotion.FLY) {
            t = it
            if (it >= TabMotion.LANDS) flights.land(trip)
        }
        flights.list.remove(trip)
    }
    val density = LocalDensity.current
    val edge = with(density) { (TabMotion.CARD / 2f + 8f).dp.toPx() }
    fun at(): Offset {
        val start = trip.from ?: Offset(room.width / 2f, room.height * 0.45f)
        val from = Offset(start.x.coerceIn(edge, maxOf(edge, room.width - edge)), start.y.coerceIn(edge, maxOf(edge, room.height - edge)))
        // Looked up as it flies: the bars may still be sliding back.
        return TabMotion.arc(from, flights.goal(trip) ?: Offset(room.width - edge * 2, edge), t)
    }
    // Room for the shadow, which would be cut off while the card fades.
    val around = 14.dp
    val half = with(density) { ((TabMotion.CARD / 2f).dp + around).toPx() }
    Box(
        Modifier
            .offset { at().let { IntOffset((it.x - half).roundToInt(), (it.y - half).roundToInt()) } }
            .graphicsLayer {
                val k = TabMotion.flySize(t)
                scaleX = k
                scaleY = k
                alpha = TabMotion.flyAlpha(t)
            }
            .padding(around),
    ) {
        Surface(
            Modifier.size(TabMotion.CARD.dp).testTag("flight"),
            shape = RoundedCornerShape(TabMotion.ROUND.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            shadowElevation = 6.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                SiteIcon(trip.tab.shownUrl, TabMotion.ICON.dp, trip.tab.shownIcon, trip.tab.shownTitle, lookUp = !trip.tab.secure)
            }
        }
    }
}
