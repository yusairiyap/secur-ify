package com.zr.securify.browser

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap

/**
 * One tab as the screens see it. The page itself lives in a native WebView,
 * created the first time the tab opens a page.
 */
@Stable
class BrowserTab(val id: String, secure: Boolean = false) {
    var secure by mutableStateOf(secure)
    var desktop by mutableStateOf(false)
    var created by mutableStateOf(false)
    /** Reopened from the last time the app ran: its first load comes from the saved copy, so it shows at once. */
    var reopened = false
    var showHome by mutableStateOf(true)
    /** Where this tab is in its page history (0 is the first page). */
    var historyIndex by mutableIntStateOf(-1)
    /** The history entry that was opened from the home page: Back there goes home. */
    var homeIndex: Int? = null
    /** Waiting to learn which history entry the page opened from home becomes. */
    var markFrom: Int? = null
    /** Home was reached by going back from [homeIndex], so Back again goes further back. */
    var homeBefore = false
    /** The tab a link opened this one from: Back with no history returns there. */
    var openerId: String? = null
    /** Opened by a link in another app. */
    var fromOutside = false

    /** When the tab was made, so a tab that only opened to download a file can close again soon after. */
    val openedAt: Long = System.currentTimeMillis()
    /** Leaving the home page for a link: home stays on top until the new page can be drawn. */
    var revealing by mutableStateOf(false)
    /** Just opened from a link: the site's name stands in for the page until that can be drawn. */
    var arriving by mutableStateOf(false)
    /** Its page is being opened again, after the app or the page engine started anew. */
    var waking by mutableStateOf(false)
    /** Stepping back in history: a cover shows the earlier page loading, like Chrome. */
    var backTo by mutableStateOf<Pair<String, String>?>(null)
    /** What that page looked like, when a picture was taken as it was left. */
    var backShot by mutableStateOf<ImageBitmap?>(null)

    var url by mutableStateOf("")
    var title by mutableStateOf("")
    var progress by mutableIntStateOf(100)
    var canBack by mutableStateOf(false)
    var canForward by mutableStateOf(false)
    var favicon by mutableStateOf<ImageBitmap?>(null)
    var thumbnail by mutableStateOf<ImageBitmap?>(null)
    var blocked by mutableIntStateOf(0)
    /** How far down the page is scrolled, 0 to 1. Starts at 0 for each page. */
    var readShare by mutableFloatStateOf(0f)
    /** Pictures and videos found on the page, shown as a badge on the Save from page button. */
    var mediaCount by mutableIntStateOf(0)

    /** The tab group this tab is in, if any. */
    var groupId by mutableStateOf<String?>(null)

    var findOpen by mutableStateOf(false)
    var findActive by mutableIntStateOf(0)
    var findCount by mutableIntStateOf(0)

    /** Set while the page couldn't be opened: the app's own error page covers it. */
    var failed by mutableStateOf<com.zr.securify.net.PageProblem?>(null)
    /** The failed page is being tried again. */
    var retrying by mutableStateOf(false)
    /** Times it has tried again by itself since the connection came back. */
    var tries by mutableIntStateOf(0)

    val loading get() = progress < 100

    /** A locked secure tab: its page is covered, and nothing may say what it is. */
    val veiled: Boolean get() = secure && com.zr.securify.core.AppLock.secure

    // What lists and strips of tabs may show of it.
    val shownUrl: String get() = if (veiled) "" else url
    val shownTitle: String get() = if (veiled) "" else title
    val shownIcon: ImageBitmap? get() = if (veiled) null else favicon
    val shownThumb: ImageBitmap? get() = if (veiled) null else thumbnail

    val label: String
        get() = if (veiled || showHome || url.isEmpty()) {
            if (secure) "Secure tab" else "New tab"
        } else {
            title.ifEmpty { url }
        }
}

/** A named, coloured set of tabs in the tab overview. */
@Stable
class TabGroup(val id: String, name: String, color: Int) {
    var name by mutableStateOf(name)
    var color by mutableIntStateOf(color)
    var collapsed by mutableStateOf(false)

    val value: Color get() = colors[color % colors.size]

    companion object {
        val colors = listOf(
            Color(0xFF3D7BFF), Color(0xFF19C2A0), Color(0xFFF2A33A), Color(0xFFE5537A),
            Color(0xFF8B5CF6), Color(0xFF22A6D6), Color(0xFF6BBF4E), Color(0xFF8A8F99),
        )
        val colorNames = listOf("Blue", "Teal", "Orange", "Pink", "Purple", "Sky", "Green", "Grey")
    }
}
