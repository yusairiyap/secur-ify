package com.zr.securify.ui

import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.UrlUtil
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

// Things the toolbar, menu and home screen do. Kept together so every pane
// behaves the same.

fun AppState.openOmnibox(tab: BrowserTab) = ui.launch {
    model.focusPane(model.paneOfTab(tab.id) ?: model.focusedPane)
    val input = ui.screen<String>(Enter.FADE) {
        OmniboxPage(initial = if (tab.showHome) "" else tab.url, secure = tab.secure)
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

fun AppState.openDownloads(restore: Boolean = false) = ui.launch { ui.sheet<Unit> { DownloadsSheet(restore) } }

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

suspend fun AppState.clearSite(tab: BrowserTab) {
    model.clearSite(tab)
    ui.toast("Cleared cookies, storage and cache for ${UrlUtil.host(tab.url)}")
}

/** What we know about the page, and the privacy switches for it. */
fun AppState.openSiteSheet(tab: BrowserTab) = ui.launch { ui.sheet<Unit> { SiteSheet(tab) } }
