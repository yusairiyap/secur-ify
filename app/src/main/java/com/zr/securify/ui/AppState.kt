package com.zr.securify.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asImageBitmap
import com.zr.securify.browser.BrowserModel
import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.SavedPrefs
import com.zr.securify.data.Library
import com.zr.securify.data.Settings
import com.zr.securify.web.BrowserHost

/** Everything the screens need, handed down once. */
@Stable
class AppState(
    val activity: ComponentActivity,
    val prefs: SavedPrefs,
    val settings: Settings,
    val library: Library,
    val host: BrowserHost,
    val model: BrowserModel,
    val ui: Ui,
) {
    val drag = TabDrag(this)

    /** Pictures of panes that just closed, fading out where they were. */
    val ghosts = androidx.compose.runtime.mutableStateListOf<PaneGhost>()

    init {
        model.beforePaneClose = { pane ->
            val r = drag.panes[pane]
            if (r != null) {
                val tabId = model.paneTabs[pane]
                val shot = tabId?.let { TabDraw.shots[it] ?: host.tabs[it]?.snapshot()?.asImageBitmap() }
                val g = PaneGhost(pane + System.nanoTime(), r, shot)
                ghosts.add(g)
                ui.launch {
                    kotlinx.coroutines.delay(600)
                    ghosts.remove(g)
                }
            }
        }
        // A closing tab leaves a picture of its page behind, so the pane never flashes
        // white while the tab before it draws.
        model.beforeClose = { id ->
            host.tabs[id]?.snapshot()?.let { bmp ->
                TabDraw.shots[id] = bmp.asImageBitmap()
                ui.launch {
                    kotlinx.coroutines.delay(2500)
                    TabDraw.shots.remove(id)
                }
            }
        }
    }

    /** A back swipe in progress that will step back in a page's history. */
    val backPeek = BackPeek()
    val flights = TabFlights()

    /** Android's photo picker. */
    val photos get() = (activity as com.zr.securify.MainActivity).photos
    val docFiles get() = (activity as com.zr.securify.MainActivity).docFiles
    val google get() = (activity as com.zr.securify.MainActivity).google
}

val LocalApp = staticCompositionLocalOf<AppState> { error("No app state") }

/**
 * A tab being dragged by its icon or its strip tab: onto another pane to show
 * it there, or along a tab strip to reorder. Positions are in window pixels.
 */
@Stable
class TabDrag(private val app: AppState) {
    var tab by mutableStateOf<BrowserTab?>(null)
        private set
    var position by mutableStateOf(Offset.Zero)
        private set
    private var fromPane: String? = null
    private var travel = 0f

    /** Where each pane and each strip tab is on screen, kept up to date as they move. */
    val panes = HashMap<String, Rect>()
    val stripTabs = HashMap<String, Pair<String, Rect>>()

    val active get() = tab != null

    /** Held and moved far enough that it's a drag, not a long press, and not along a tab strip. */
    val moving: Boolean get() = tab != null && travel >= 40f && stripTabs.values.none { it.second.contains(position) }

    /** Where a drop would put the tab: a pane, and a side of it for a new pane (no side: show it in that pane). */
    class Spot(val pane: String, val side: SplitSide?)

    /**
     * Over a pane's page, near an edge: a new pane on that side, the same sides as
     * Split screen. Anywhere else on another pane: show the tab there. Over a tab
     * strip it's a reorder instead, so there's no spot. Works for every tab, from
     * any pane, including the one the tab is in.
     */
    val spot: Spot?
        get() {
            val t = tab ?: return null
            if (travel < 40f) return null
            if (stripTabs.values.any { it.second.contains(position) }) return null
            val m = app.model
            // Only panes on screen now: a pane from an earlier split can leave its old place behind.
            val (p, r) = panes.entries.firstOrNull { it.key in m.panes && it.value.contains(position) } ?: return null
            if (m.canSplit) {
                // The page part of the pane, under its bars, so holding the toolbar doesn't pick the top.
                val top = (app.ui.bars[p]?.bottom ?: r.top).coerceIn(r.top, r.bottom)
                val h = (r.bottom - top).coerceAtLeast(1f)
                val fx = (position.x - r.left) / r.width.coerceAtLeast(1f)
                val fy = (position.y - top) / h
                if (fy >= 0f) {
                    val edges = listOf(SplitSide.LEFT to fx, SplitSide.RIGHT to 1f - fx, SplitSide.TOP to fy, SplitSide.BOTTOM to 1f - fy)
                    val (side, d) = edges.minBy { it.second }
                    if (d < 0.28f) return Spot(p, side)
                }
            }
            return if (m.paneTabs[p] == t.id) null else Spot(p, null)
        }

    /** The pane under the finger that would take the tab, if any. */
    val hoverPane: String? get() = spot?.takeIf { it.side == null }?.pane

    fun start(t: BrowserTab, at: Offset, pane: String?) {
        tab = t
        position = at
        fromPane = pane
        travel = 0f
    }

    fun move(by: Offset) {
        val t = tab ?: return
        position += by
        travel += by.getDistance()
        // Live reorder along the strip of the pane the tab belongs to.
        val over = stripTabs.entries.firstOrNull { it.value.second.contains(position) } ?: return
        if (over.key == t.id) return
        val (pane, _) = over.value
        val m = app.model
        if (m.ownerOf(t) == pane) {
            val target = m.tabById(over.key) ?: return
            m.moveTab(t.id, m.tabs.indexOf(target))
        }
    }

    /** Ends the drag. Returns true when the tab barely moved (a long-press). */
    fun end(): Boolean {
        val t = tab ?: return false
        val m = app.model
        val still = travel < 24f
        if (!still) {
            val strip = stripTabs.entries.firstOrNull { it.value.second.contains(position) }
            if (strip != null && strip.key != t.id && m.ownerOf(t) != strip.value.first) {
                m.tabById(strip.key)?.let { m.moveTab(t.id, m.tabs.indexOf(it)) }
                m.showTab(t.id, strip.value.first)
            } else {
                val s = spot
                when {
                    s == null -> {}
                    s.side != null -> m.moveTabToNewPane(t.id, s.pane, s.side.axis, s.side.before)
                    else -> m.showTab(t.id, s.pane)
                }
            }
        }
        tab = null
        fromPane = null
        return still
    }

    fun cancel() {
        tab = null
    }
}
