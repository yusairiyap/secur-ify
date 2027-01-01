package com.zr.securify.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.FlipToBack
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Numbers
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.SwipeDown
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.UrlUtil
import com.zr.securify.core.isTablet
import com.zr.securify.data.Settings
import com.zr.securify.data.ThemeArea

// The menus of the toolbar's buttons: hold one, or right click it. Each has what belongs to that button and the
// settings it goes by, and ends with the way to the toolbar's own settings.

/** Buttons that aren't in [BarButtons] but have a menu too. */
object BarSpot {
    const val SITE = "site"
    const val TABS = "tabs"
    const val MENU = "menu"
}

/** A page before or after this one in a tab's history, [by] steps away. */
private class PastPage(val by: Int, val title: String, val url: String)

/** Opens the menu of the toolbar button [id] at [at]. */
fun AppState.showButtonMenu(id: String, paneId: String, tab: BrowserTab, at: Offset) = ui.launch {
    model.focusPane(paneId)
    val past = if ((id != "back" && id != "forward") || tab.showHome || !tab.created) emptyList()
    else (model.native.call("pastPages", mapOf("id" to tab.id, "forward" to (id == "forward"))) as? List<*>).orEmpty().mapNotNull { m ->
        (m as? Map<*, *>)?.let { PastPage(it["by"] as Int, it["title"] as String, it["url"] as String) }
    }
    ui.popup<Unit>(at) { FloatingCard(width = 320.dp) { ButtonMenu(id, paneId, tab, past) { close(); it() } } }
}

/** Opens one page of Settings by itself. */
fun AppState.openSettings(page: SettingsPage) = ui.launch { ui.screen<Unit>(area = ThemeArea.SETTINGS) { SettingsPageScreen(page) { close() } } }

/**
 * What belongs to the item [id] of the page menu, for a right click on it. [floating] says which of the two menus it's in,
 * and [edit] opens that one's editor. It ends with what can be done with the item itself.
 */
@Composable
internal fun MenuItemMenu(id: String, paneId: String, tab: BrowserTab, floating: Boolean, run: (() -> Unit) -> Unit, done: () -> Unit, edit: () -> Unit) {
    val app = LocalApp.current
    val s = app.settings
    // Its width is set, since a menu would otherwise ask how wide each line wants to be, and some can't tell.
    androidx.compose.foundation.layout.Column(Modifier.width(300.dp)) {
        ButtonMenu(id, paneId, tab, emptyList(), run = run, ends = {
            val inBar = id in s.barLeft + s.barButtons
            FloatingRow(if (inBar) Icons.Rounded.RemoveCircleOutline else Icons.Rounded.AddCircleOutline, if (inBar) "Remove from toolbar" else "Add to toolbar") {
                s.update { if (inBar) { barLeft = barLeft - id; barButtons = barButtons - id } else barButtons = barButtons + id }
                done()
            }
            // The way to Settings stays, or there would be no way back to it here.
            if (id != "settings") FloatingRow(Icons.Rounded.VisibilityOff, "Hide from menu") {
                val was = s.menuHiddenOf(floating)
                s.setMenuHidden(floating, was + id)
                done()
                app.ui.snack("${MenuItems.byId(id)?.label ?: "It"} is hidden", "Undo") { s.setMenuHidden(floating, was) }
            }
            FloatingRow(Icons.Outlined.Edit, "Edit menu") { edit() }
        })
    }
}

@Composable
private fun ButtonMenu(id: String, paneId: String, tab: BrowserTab, past: List<PastPage>, ends: (@Composable () -> Unit)? = null, run: (() -> Unit) -> Unit) {
    val app = LocalApp.current
    val model = app.model
    val s = app.settings
    val entries = MenuItems.forTab(app, paneId, tab, includeHidden = true, run = run)
    val page = !tab.showHome && tab.url.startsWith("http")

    /** Something from the page menu, as it is there. */
    @Composable
    fun entry(of: String) { entries.firstOrNull { it.def.id == of }?.let { FloatingRow(it.icon, it.label, active = it.active, enabled = it.enabled, onClick = it.onTap) } }
    @Composable
    fun act(icon: ImageVector, label: String, enabled: Boolean = true, hint: String? = null, go: () -> Unit) = FloatingRow(icon, label, hint, enabled = enabled) { run(go) }
    fun prefs(change: Settings.() -> Unit) { s.update(change); model.applyPrefs() }
    /** Stays open, so the change can be seen and taken back. */
    @Composable
    fun switch(icon: ImageVector, label: String, on: Boolean, change: Settings.(Boolean) -> Unit) = SwitchLine(icon, label, on) { prefs { change(!on) } }
    @Composable
    fun settings(label: String, page: SettingsPage) = act(Icons.Outlined.Settings, "$label settings") { app.openSettings(page) }
    @Composable
    fun askFirst() = switch(Icons.Rounded.FactCheck, "Ask before downloads", s.downloadAsk) { downloadAsk = it }
    @Composable
    fun bookmarkBar() = bookmarkBarShown().let { on ->
        val wide = isTablet()
        switch(Icons.Rounded.Bookmarks, "Bookmark bar", on) { bookmarkBar = if (!it) "off" else if (wide) "tablet" else "always" }
    }

    FloatingHeader(
        when (id) {
            BarSpot.SITE -> if (page) UrlUtil.host(tab.url) else "First button"
            BarSpot.TABS -> "Tabs"
            BarSpot.MENU -> "Menu"
            else -> BarButtons.byId(id)?.label ?: "Button"
        },
    )
    when (id) {
        BarSpot.SITE -> {
            act(Icons.Outlined.Info, "Site info") { app.openSiteSheet(tab, paneId) }
            act(Icons.Rounded.ContentCopy, "Copy address", page) { app.copyText(tab.url, "Address") }
            entry("share")
            entry("adblock")
            Text("What this button does", Modifier.padding(start = 18.dp, top = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) { Segments(BarButtons.leads, s.barLead) { v -> s.update { barLead = v } } }
        }
        "secureToggle" -> {
            FloatingRow(Icons.Rounded.Shield, if (tab.secure) "Turn off secure mode" else "Turn on secure mode", active = tab.secure) { run { app.toggleSecure(tab) } }
            entry("secureTab")
            entry("lockSecure")
            switch(Icons.Rounded.Tab, "Start new tabs secure", s.newTabsSecure) { newTabsSecure = it }
            settings("Security", SettingsPage.SECURITY)
        }
        "reload" -> {
            act(if (tab.loading) Icons.Rounded.Close else Icons.Rounded.Refresh, if (tab.loading) "Stop" else "Reload", page) { model.native.tab(if (tab.loading) "stop" else "reload", tab.id) }
            act(Icons.Rounded.Refresh, "Reload everything", page, "Without what was saved from before") { model.native.tab("hardReload", tab.id) }
            entry("identity")
            SwitchLine(MenuItems.byId("desktop")!!.icon, "Desktop site", tab.desktop) { model.setDesktop(tab, !tab.desktop) }
            switch(Icons.Rounded.SwipeDown, "Pull down to refresh", s.pullToRefresh) { pullToRefresh = it }
            settings("Browsing", SettingsPage.PAGES)
        }
        "resetIdentity", "identity" -> { entry("identity"); if (s.usesTor) entry("torCircuits"); settings("Security", SettingsPage.SECURITY) }
        "back", "forward" -> {
            for (p in past) FloatingRow(null, p.title.ifBlank { UrlUtil.host(p.url) }, UrlUtil.host(p.url), leading = { SiteIcon(p.url, 20.dp, title = p.title, lookUp = false) }) { run { model.native.tab("goBy", tab.id, mapOf("by" to p.by)) } }
            if (past.isEmpty()) act(Icons.Rounded.History, if (id == "back") "No earlier pages" else "No later pages", enabled = false) {}
            FloatingDivider()
            entry("history")
        }
        "home" -> {
            act(Icons.Rounded.Home, "Home", !tab.showHome) { model.goHome(tab) }
            act(Icons.Rounded.Wallpaper, "Home background") { app.showBackgroundSheet() }
            settings("Appearance", SettingsPage.LOOK)
        }
        "bookmark", "bookmarks" -> {
            val saved = if (page) app.library.bookmarks.firstOrNull { it.url == tab.url } else null
            act(if (saved != null) Icons.Rounded.BookmarkRemove else Icons.Rounded.StarOutline, if (saved != null) "Remove bookmark" else "Bookmark this page", page) { app.toggleBookmarkFor(tab) }
            if (saved != null) act(Icons.Outlined.Edit, "Edit bookmark") { app.ui.launch { app.editBookmark(saved) } }
            entry("bookmarks")
            bookmarkBar()
            switch(Icons.Rounded.Folder, "Remember last folder", s.bookmarkLastFolder) { bookmarkLastFolder = it }
        }
        "downloads", "files" -> {
            entry("downloads")
            entry("files")
            if (isTablet()) SwitchLine(Icons.Rounded.PushPin, "Pin beside the page", s.filesPinned) { if (app.dock.open) app.dock.pin(!s.filesPinned) else s.update { filesPinned = !filesPinned } }
            askFirst()
            settings("Download", SettingsPage.DOWNLOADS)
        }
        "notes" -> {
            val site = app.noteSite(tab)
            act(Icons.Rounded.EditNote, if (site.isEmpty()) "New note" else "New note for this site") { app.openNotes(new = site) }
            if (site.isNotEmpty()) act(Icons.Rounded.EditNote, "New general note") { app.openNotes(new = "") }
            entry("notes")
        }
        "pageMedia" -> {
            entry("pageMedia")
            switch(Icons.Rounded.Numbers, "Show how many", !s.mediaDot) { mediaDot = !it }
            askFirst()
            settings("Download", SettingsPage.DOWNLOADS)
        }
        "savePage", "savedPages" -> { entry("savePage"); entry("savedPages") }
        "zoom" -> {
            entries.firstOrNull { it.def.id == "zoom" }?.let { ZoomRow(it, tab) }
            switch(Icons.Outlined.ZoomIn, "Zoom any page", s.forceZoom) { forceZoom = it }
            settings("Browsing", SettingsPage.PAGES)
        }
        "translate" -> { entry("translate"); settings("Translate", SettingsPage.TRANSLATE) }
        "newTab", "secureTab", "linksBehind", BarSpot.TABS -> {
            entry("newTab")
            entry("secureTab")
            if (id == BarSpot.TABS) act(Icons.Rounded.GridView, "All tabs") { app.openTabs(paneId) }
            switch(Icons.Rounded.FlipToBack, "Open links behind", s.linksBehind) { linksBehind = it }
            switch(Icons.Rounded.Tab, "Open tabs behind", s.newTabsInBackground) { newTabsInBackground = it }
            settings("Tab", SettingsPage.TABS)
        }
        "desktop" -> { SwitchLine(MenuItems.byId("desktop")!!.icon, "Desktop site", tab.desktop) { model.setDesktop(tab, !tab.desktop) }; settings("Browsing", SettingsPage.PAGES) }
        "dark" -> {
            Box(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) { Segments(listOf(0 to "Auto", 1 to "Light", 2 to "Dark"), s.themeMode) { v -> s.update { themeMode = v } } }
            switch(MenuItems.byId("dark")!!.icon, "Dark pages too", s.darkPages) { darkPages = it }
            settings("Appearance", SettingsPage.LOOK)
        }
        "adblock" -> {
            entry("adblock")
            SwitchLine(Icons.Rounded.Block, "On for all sites", s.blockTrackers) { s.update { blockTrackers = !blockTrackers }; model.applyNetwork() }
            settings("Security", SettingsPage.SECURITY)
        }
        "videoPlayer" -> {
            entry("videoPlayer")
            switch(Icons.Rounded.SmartDisplay, "On for all other sites", s.videoControls) { videoControls = it }
            if (s.videoControls) switch(Icons.Rounded.Fullscreen, "Only in full screen", s.videoFullOnly) { videoFullOnly = it }
            settings("Browsing", SettingsPage.PAGES)
        }
        "extensions" -> { entry("extensions"); act(Icons.Rounded.Extension, "Manage extensions") { app.openExtensions() } }
        "history" -> { entry("history"); switch(Icons.Rounded.History, "Keep history", s.history) { history = it }; settings("Tab", SettingsPage.TABS) }
        "split", "layouts", "closePane" -> { entry("split"); entry("layouts"); entry("closePane") }
        "torCircuits" -> { entry("torCircuits"); settings("Network", SettingsPage.NETWORK) }
        "lockSecure" -> { entry("lockSecure"); settings("Security", SettingsPage.SECURITY) }
        "profiles" -> { entry("profiles"); act(Icons.Rounded.ManageAccounts, "Manage profiles") { app.openProfiles() } }
        "settings" -> { entry("settings"); settings("Layout", SettingsPage.LAYOUT) }
        BarSpot.MENU -> {
            switch(Icons.Rounded.MoreVert, "Floating page menu", s.floatingMenu) { floatingMenu = it }
            act(Icons.Outlined.Edit, "Edit menu") { app.ui.launch { app.ui.sheet<Unit> { MenuSheet(paneId, startEditing = true, floating = s.floatingMenu) } } }
            entry("settings")
        }
        else -> entry(id)
    }
    FloatingDivider()
    if (ends != null) ends() else FloatingRow(Icons.Rounded.Tune, "Customize toolbar") { run { app.editTopBar() } }
}

/** A line of a floating menu that's on or off. */
@Composable
private fun SwitchLine(icon: ImageVector, label: String, on: Boolean, onTap: () -> Unit) = FloatingRow(
    icon, label, onClick = onTap,
    trailing = { Box(Modifier.graphicsLayer { scaleX = 0.8f; scaleY = 0.8f; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0.5f) }) { AppSwitch(on, null) } },
)
