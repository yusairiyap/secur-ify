package com.zr.securify.ui

import androidx.compose.material.icons.rounded.FlipToBack
import com.zr.securify.core.isTablet
import com.zr.securify.data.ThemeArea
import androidx.compose.material.icons.Icons
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPasteGo
import androidx.compose.material.icons.rounded.CopyAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.outlined.GppBad
import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.UrlUtil
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

// Things the toolbar, menu and home screen do. Kept together so every pane
// behaves the same.

/**
 * The address page. [edit] starts with the page's address to change, [typing] with what the keyboard
 * already sent. It grows out of the field at [from], or the pane's own address field.
 */
fun AppState.openOmnibox(tab: BrowserTab, edit: Boolean = false, typing: Boolean = false, from: HomeBar? = null) = ui.launch {
    val pane = model.paneOfTab(tab.id) ?: model.focusedPane
    model.focusPane(pane)
    val input = ui.screen<String>(Enter.GROW, area = ThemeArea.ADDRESS) {
        // Starts empty, like Chrome; the page you're on shows above with share, copy and edit.
        OmniboxPage(
            initial = if (edit && !tab.showHome && tab.url.startsWith("http")) tab.url else "", secure = tab.secure, typing = typing,
            page = if (tab.showHome || !tab.url.startsWith("http")) null else (tab.title.ifBlank { UrlUtil.host(tab.url) } to tab.url),
            // With a page on its way the home page is gone, so it goes back into the toolbar.
            spot = { going -> if (going) pillSpots[pane] else from?.spot ?: pillSpots[pane] }, bar = from,
        )
    }
    if (!input.isNullOrEmpty()) model.navigate(tab, input)
    keys.focusPage(tab)
}

/** Whether something that could be pasted as text was copied. Looking at the text itself would make Android say so. */
internal fun AppState.canPaste(): Boolean = runCatching {
    (activity.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).primaryClipDescription?.hasMimeType("text/*") == true
}.getOrDefault(false)

internal fun AppState.pasted(): String = runCatching {
    (activity.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).primaryClip?.getItemAt(0)?.coerceToText(activity)?.toString()?.trim()
}.getOrNull().orEmpty()

/** A right click on the address: all of it is picked, with what can be done with it. */
internal fun AppState.showAddressMenu(tab: BrowserTab, paneId: String, at: androidx.compose.ui.geometry.Offset) = ui.launch {
    model.focusPane(paneId)
    val page = !tab.showHome && tab.url.isNotEmpty()
    addressPicked = paneId
    try {
        ui.popup<Unit>(at) {
            fun run(act: () -> Unit) { close(); act() }
            FloatingCard(width = 280.dp) {
                FloatingRow(Icons.Rounded.ContentCopy, "Copy", enabled = page) { run { copyText(tab.url, "Address") } }
                FloatingRow(Icons.Rounded.ContentPasteGo, "Paste and go", enabled = canPaste()) { run { pasted().let { if (it.isNotEmpty()) model.navigate(tab, it) } } }
                FloatingRow(Icons.Rounded.Edit, if (page) "Edit address" else "Type an address") { run { openOmnibox(tab, edit = page) } }
                if (page) {
                    FloatingDivider()
                    FloatingRow(Icons.Rounded.CopyAll, "Duplicate tab") { run { model.duplicateTab(tab.id) } }
                    FloatingRow(Icons.Rounded.Share, "Share") { run { model.native.send("share", mapOf("text" to tab.url)) } }
                }
            }
        }
    } finally { if (addressPicked == paneId) addressPicked = null }
}

/**
 * Opens the tab overview. It slides in from the edge the gesture came from:
 * down from the top bar, up from the bottom navigation bar.
 */
fun AppState.openTabs(paneId: String, fromBottom: Boolean = false) = ui.launch {
    if (!ui.clear) return@launch
    // Pictures of the open pages are taken side by side; the overview opens as
    // soon as they're in, or after a short wait at most, and late ones fill in.
    val capture = ui.scope.launch { model.captureThumbnails() }
    withTimeoutOrNull(140) { capture.join() }
    ui.screen<Unit>(if (fromBottom) Enter.BOTTOM else Enter.TOP, area = ThemeArea.SWITCHER) {
        if (isTablet() && settings.tabletSwitcher) TabBoard(paneId) else TabSwitcher(paneId)
    }
}

/** Opens the page menu: a sheet, or a floating menu by the button at [at] when that style is on. */
fun AppState.openMenu(paneId: String, at: androidx.compose.ui.geometry.Offset? = null) = ui.launch {
    model.focusPane(paneId)
    if (settings.floatingMenu && at != null) ui.popup<Unit>(at) { FloatingPageMenu(paneId) }
    else ui.sheet<Unit> { MenuSheet(paneId) }
}

fun AppState.openLibrary(tab: BrowserTab, page: Int) = ui.launch {
    val url = ui.sheet<String>(area = ThemeArea.LIBRARY) { LibraryScreen(page) }
    if (url != null) model.navigate(tab, url)
}

fun AppState.openDownloads(restore: Boolean = false) = ui.launch {
    // Opening Downloads counts as seeing what finished.
    model.downloadsUnseen.clear()
    if (docks()) return@launch dock.show(restore = restore)
    ui.sheet<Unit>(area = ThemeArea.DOWNLOADS) { DownloadsSheet(restore) }
}

/** The Downloads button and shortcut: a second time puts a pinned panel away, which has nothing beside it to tap. */
fun AppState.tapDownloads() { if (dock.open) dock.close() else openDownloads() }

/** Whether the files panel opens beside the pages: when it's pinned and there's room. */
private fun AppState.docks() = settings.filesPinned && activity.resources.configuration.let { minOf(it.screenWidthDp, it.screenHeightDp) >= 600 }

/** The downloads panel, showing the rest of the phone's files. */
fun AppState.openFiles() = ui.launch { if (docks()) dock.show(phoneFirst = true) else ui.sheet<Unit>(area = ThemeArea.DOWNLOADS) { DownloadsSheet(phoneFirst = true) } }

/** Switches between opening tapped links here and in tabs behind the page. */
fun AppState.toggleLinksBehind() {
    settings.update { linksBehind = !linksBehind }
    model.applyPrefs()
    ui.notify(if (settings.linksBehind) "Links open in tabs behind" else "Links open here again", androidx.compose.material.icons.Icons.Rounded.FlipToBack)
}

fun AppState.openSettings() = ui.launch { ui.screen<Unit>(area = ThemeArea.SETTINGS) { SettingsScreen() } }

fun AppState.toggleSecure(tab: BrowserTab) {
    val turningOn = !tab.secure
    model.setSecure(tab, turningOn)
    ui.toast(
        if (turningOn) "Secure mode on"
        else "Secure mode off, data wiped",
    )
}

suspend fun AppState.resetTab(tab: BrowserTab) {
    model.reset(tab)
    ui.notify("New identity ready", Icons.Rounded.GppGood, tone = NoticeTone.GOOD)
}

/** The site part of a page address that ad blocking is turned off for, like "example.com" for "www.example.com". */
fun adSiteOf(url: String): String = com.zr.securify.core.UrlUtil.host(url).lowercase().removePrefix("www.")

fun AppState.adBlockedOn(url: String): Boolean {
    val site = adSiteOf(url)
    if (!settings.blockTrackers) return false
    return settings.adAllowSites.none { site == it || site.endsWith(".$it") }
}

/** Turns ad and tracker blocking off or back on for the tab's site, then reloads it. */
fun AppState.toggleAdBlock(tab: BrowserTab) {
    val site = adSiteOf(tab.url)
    if (site.isEmpty()) return
    if (!settings.blockTrackers) {
        ui.snack("Ad blocking is off everywhere", "Settings") { openSettings() }
        return
    }
    val wasOn = adBlockedOn(tab.url)
    fun apply(off: Boolean) {
        settings.update {
            adAllowSites = if (off) (adAllowSites + site).distinct().sorted()
            else adAllowSites.filter { site != it && !site.endsWith(".$it") }
        }
        model.applyPrefs()
        model.native.tab("reload", tab.id)
    }
    apply(wasOn)
    ui.notify(
        if (wasOn) "Ads allowed on $site" else "Blocking ads on $site",
        if (wasOn) Icons.Outlined.GppBad else Icons.Rounded.GppGood,
        actions = listOf("Undo" to { apply(!wasOn) }),
    )
}

/** Whether secur-ify's own video player works on this page's site, when it's on at all. */
fun AppState.playerOn(url: String): Boolean = !com.zr.securify.web.Prefs.listed(com.zr.securify.core.UrlUtil.host(url).lowercase(), settings.playerOffSites.toSet())

/** Leaves the tab's site out of secur-ify's video player, or takes it back in, then reloads it. */
fun AppState.togglePlayer(tab: BrowserTab) {
    val site = adSiteOf(tab.url)
    if (site.isEmpty()) return
    if (!settings.videoControls) {
        ui.snack("The secur-ify player is off", "Settings") { openSettings(SettingsPage.PAGES) }
        return
    }
    val wasOn = playerOn(tab.url)
    fun apply(out: Boolean) {
        settings.update { playerOffSites = if (out) (playerOffSites + site).distinct().sorted() else playerOffSites.filter { site != it && !site.endsWith(".$it") } }
        model.applyPrefs()
        model.native.tab("reload", tab.id)
    }
    apply(wasOn)
    ui.notify(
        if (wasOn) "$site keeps its own video player" else "The secur-ify player is back on $site",
        if (wasOn) Icons.Rounded.VideocamOff else Icons.Rounded.SmartDisplay,
        actions = listOf("Undo" to { apply(!wasOn) }),
    )
}

suspend fun AppState.clearSite(tab: BrowserTab) {
    model.clearSite(tab)
    ui.toast("${UrlUtil.host(tab.url)} cleared")
}

/**
 * What we know about the page, and the privacy switches for it. Its button is at the start of the
 * address bar, so on a tablet it opens on that side: the left, unless the pane is in the right half.
 */
fun AppState.openSiteSheet(tab: BrowserTab, paneId: String) = ui.launch {
    val at = ui.bars[paneId]?.left ?: 0f
    ui.sheet<Unit>(fromLeft = at < activity.window.decorView.width / 2f) { SiteSheet(tab) }
}

/** Clears the history once they've said so, with everything that remembers a page from it. */
suspend fun AppState.askClearHistory() {
    val shared = com.zr.securify.core.Shared.HISTORY in com.zr.securify.core.Profiles.shared
    if (!ui.confirm("Clear all history?", if (shared) "For every profile, as they share it. Bookmarks stay." else "Bookmarks stay.", yes = "Clear")) return
    library.clearHistory()
    host.tabs.values.forEach { it.forgetShots() }
    com.zr.securify.web.RecentFixes.clear()
    model.closedTabs.clear()
}
