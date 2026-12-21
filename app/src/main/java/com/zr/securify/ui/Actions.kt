package com.zr.securify.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.outlined.GppBad
import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.UrlUtil
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

// Things the toolbar, menu and home screen do. Kept together so every pane
// behaves the same.

fun AppState.openOmnibox(tab: BrowserTab) = ui.launch {
    model.focusPane(model.paneOfTab(tab.id) ?: model.focusedPane)
    val input = ui.screen<String>(Enter.FADE) {
        // Starts empty, like Chrome; the page you're on shows above with share, copy and edit.
        OmniboxPage(
            initial = "", secure = tab.secure,
            page = if (tab.showHome || !tab.url.startsWith("http")) null else (tab.title.ifBlank { UrlUtil.host(tab.url) } to tab.url),
        )
    }
    if (!input.isNullOrEmpty()) model.navigate(tab, input)
}

/**
 * Opens the tab overview. It slides in from the edge the gesture came from:
 * down from the top bar, up from the bottom navigation bar.
 */
fun AppState.openTabs(paneId: String, fromBottom: Boolean = false) = ui.launch {
    if (ui.overlays.isNotEmpty()) return@launch
    // Pictures of the open pages are taken side by side; the overview opens as
    // soon as they're in, or after a short wait at most, and late ones fill in.
    val capture = ui.scope.launch { model.captureThumbnails() }
    withTimeoutOrNull(140) { capture.join() }
    ui.screen<Unit>(if (fromBottom) Enter.BOTTOM else Enter.TOP) { TabSwitcher(paneId) }
}

/** Opens the page menu: a sheet, or a floating menu by the button at [at] when that style is on. */
fun AppState.openMenu(paneId: String, at: androidx.compose.ui.geometry.Offset? = null) = ui.launch {
    model.focusPane(paneId)
    if (settings.floatingMenu && at != null) ui.popup<Unit>(at) { FloatingPageMenu(paneId) }
    else ui.sheet<Unit> { MenuSheet(paneId) }
}

fun AppState.openLibrary(tab: BrowserTab, page: Int) = ui.launch {
    val url = ui.sheet<String> { LibraryScreen(page) }
    if (url != null) model.navigate(tab, url)
}

fun AppState.openDownloads(restore: Boolean = false) = ui.launch {
    // Opening Downloads counts as seeing what finished.
    model.downloadsUnseen.clear()
    ui.sheet<Unit> { DownloadsSheet(restore) }
}

fun AppState.openSettings() = ui.launch { ui.screen<Unit> { SettingsScreen() } }

fun AppState.toggleSecure(tab: BrowserTab) {
    val turningOn = !tab.secure
    model.setSecure(tab, turningOn)
    ui.toast(
        if (turningOn) "Secure mode on: this tab now has its own storage and identity"
        else "Secure mode off: the secure data was wiped",
    )
}

suspend fun AppState.resetTab(tab: BrowserTab) {
    model.reset(tab)
    ui.toast(
        if (settings.networkFor(tab.secure) == "tor") "New identity: data wiped, new fingerprint and new Tor exit IP"
        else "New identity: data wiped and new fingerprint",
    )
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
        ui.toast("Ad blocking is off for every site. Turn it on in Settings, Security")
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
        if (wasOn) "Ad blocking off for $site" else "Ad blocking on for $site",
        if (wasOn) Icons.Outlined.GppBad else Icons.Rounded.GppGood,
        actions = listOf("Undo" to { apply(!wasOn) }),
    )
}

suspend fun AppState.clearSite(tab: BrowserTab) {
    model.clearSite(tab)
    ui.toast("Cleared cookies, storage and cache for ${UrlUtil.host(tab.url)}")
}

/** What we know about the page, and the privacy switches for it. */
fun AppState.openSiteSheet(tab: BrowserTab) = ui.launch { ui.sheet<Unit> { SiteSheet(tab) } }
