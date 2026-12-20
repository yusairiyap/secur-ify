package com.zr.securify.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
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

    /** A back swipe in progress that will step back in a page's history. */
    val backPeek = BackPeek()
    val flights = TabFlights()

    /** Android's photo picker. */
    val photos get() = (activity as com.zr.securify.MainActivity).photos
    val docFiles get() = (activity as com.zr.securify.MainActivity).docFiles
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

    /** The pane under the finger that would take the tab, if any. */
    val hoverPane: String?
        get() {
            val t = tab ?: return null
            val p = panes.entries.firstOrNull { it.value.contains(position) }?.key ?: return null
            return if (app.model.paneTabs[p] == t.id) null else p
        }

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
                hoverPane?.let { m.showTab(t.id, it) }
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
