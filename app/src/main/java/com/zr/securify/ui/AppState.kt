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
    internal val barCarry = BarCarry(this)
    /** A page is asking to open another app. One question at a time is enough. */
    internal var asksToLeave = false
    val dev = DevTools(this)
    val keys = KeyDesk(this)
    val mouse = MouseDesk(this)
    val dock = FilesDock(this)
    val reader = Reader(this)
    val addons = Addons(this)
    /** Where each pane's menu button is, for what hangs under the toolbar. */
    /** Where each pane's address field is, for the address page to grow out of. */
    /** The tab whose home page search bar is away, because it has become the address page's field. */
    internal var barAway by mutableStateOf<String?>(null)
    /** The pane whose address is picked, whole, while the menu of a right click on it is open. */
    internal var addressPicked by mutableStateOf<String?>(null)
    internal val pillSpots = HashMap<String, androidx.compose.ui.geometry.Rect>()
    internal val menuSpots = HashMap<String, androidx.compose.ui.geometry.Rect>()
    /** Takes files that were dragged out of the files panel and are let go over the app again, at a place in the window. */
    internal var filesBack: ((androidx.compose.ui.geometry.Offset) -> Unit)? = null
    /** What they wrote down, for the open profile. */
    val notes by lazy { com.zr.securify.data.NoteBook(prefs) }
    /** The notes that float under their toolbar button, while they do. */
    internal val pins = NotePins(this)
    internal var notesCard by mutableStateOf<Overlay?>(null)
    val saved by lazy { com.zr.securify.data.SavedPages(activity) }

    /** Downloads that wait to be looked at before they start. */
    val asks = androidx.compose.runtime.mutableStateListOf<Map<String, Any?>>()

    /** How far each pane's bars have slid away while its page scrolls down. */
    private val slides = HashMap<String, com.zr.securify.browser.BarSlide>()
    fun slide(paneId: String) = slides.getOrPut(paneId) { com.zr.securify.browser.BarSlide() }

    /** Pictures of panes that just closed, fading out where they were. */
    val ghosts = androidx.compose.runtime.mutableStateListOf<PaneGhost>()

    init {
        // A favourite stays one wherever it goes.
        host.downloads.onMoved = { from, to ->
            val now = com.zr.securify.data.Favourites.moved(settings.favFiles, from, to)
            if (now != settings.favFiles) settings.update { favFiles = now }
            folderBacksMoved(from, to)
        }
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
            if (id !in TabDraw.slid) host.tabs[id]?.lastFrame()?.let { bmp ->
                TabDraw.shots[id] = bmp.asImageBitmap()
                ui.launch {
                    kotlinx.coroutines.delay(2500)
                    TabDraw.shots.remove(id)
                }
            }
        }
    }

    /** A back swipe in progress on a page. */
    val backPeek = BackPeek()
    val flights = TabFlights()

    /** Android's photo picker. */
    val photos get() = (activity as com.zr.securify.MainActivity).photos
    val docFiles get() = (activity as com.zr.securify.MainActivity).docFiles
    val google get() = (activity as com.zr.securify.MainActivity).google
    val sync get() = (activity as com.zr.securify.MainActivity).sync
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

    /** A link dragged from a page or another app, where it is now (root coordinates), or null. */
    var link by mutableStateOf<Offset?>(null)

    /** The dragged link's address, shown under the finger. */
    var linkText by mutableStateOf<String?>(null)

    /** Where the panes' area is on screen (root coordinates), for panes that haven't reported their own place. */
    var area: Rect? = null
    private var fromPane: String? = null
    private var travel = 0f

    /** Where each pane and each strip tab is on screen, kept up to date as they move. */
    val panes = HashMap<String, Rect>()
    val stripTabs = HashMap<String, Pair<String, Rect>>()

    val active get() = tab != null || link != null

    /** Where a pane on screen now is: its own report, or its share of the panes' area. */
    fun paneRect(pane: String): Rect? {
        val m = app.model
        if (pane !in m.panes) return null
        panes[pane]?.takeIf { it.width > 0f && it.height > 0f }?.let { return it }
        val a = area ?: return null
        val f = com.zr.securify.browser.Layouts.rects(m.root)[pane] ?: return null
        return Rect(
            (a.left + a.width * f.left).toFloat(), (a.top + a.height * f.top).toFloat(),
            (a.left + a.width * (f.left + f.width)).toFloat(), (a.top + a.height * (f.top + f.height)).toFloat(),
        )
    }

    /** The pane on screen under a point, with where it is. */
    fun paneAt(point: Offset): Pair<String, Rect>? =
        app.model.panes.firstNotNullOfOrNull { p -> paneRect(p)?.takeIf { it.contains(point) }?.let { p to it } }

    /** Where the thing being dragged is: a tab or a link. */
    val at: Offset get() = link ?: position

    /** Held and moved far enough that it's a drag, not a long press, and not along a tab strip. */
    val moving: Boolean get() = link != null || (tab != null && travel >= 40f && stripTabs.values.none { it.second.contains(position) })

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
            val t = tab
            if (link == null) {
                if (t == null || travel < 40f) return null
                if (stripTabs.values.any { it.second.contains(position) }) return null
            }
            val position = at
            val m = app.model
            // Only panes on screen now: a pane from an earlier split can leave its old place behind.
            val (p, r) = paneAt(position) ?: return null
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
            return if (t != null && m.paneTabs[p] == t.id) null else Spot(p, null)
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

    /** Held, but not moved. */
    val still get() = tab != null && travel < 24f

    /** Ends the drag. Returns true when the tab barely moved (a long-press). */
    fun end(): Boolean {
        val t = tab ?: return false
        val m = app.model
        val still = still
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
        link = null
        linkText = null
    }

    /** A link dragged over the app is at [at] (root coordinates); null when it left. */
    fun hoverLink(at: Offset?, text: String?) {
        link = at
        if (at == null) linkText = null else if (!text.isNullOrBlank()) linkText = text
    }
}
