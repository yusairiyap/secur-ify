package com.zr.securify.ui

import androidx.compose.material.icons.Icons
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.outlined.GppBad
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.automirrored.rounded.ChromeReaderMode
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.automirrored.outlined.AltRoute
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.CloseFullscreen
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.FindInPage
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.FlipToBack
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.ui.graphics.vector.ImageVector
import com.zr.securify.browser.BrowserTab

/** One entry the page menu can show. [id] is what the saved order uses. */
data class MenuDef(val id: String, val icon: ImageVector, val label: String, val note: String? = null)

/**
 * A menu entry ready to draw for the current tab. [enabled] is false for an item that can't be used right now; it keeps
 * its place so the menu doesn't shuffle. [count] is shown on it as a number.
 */
class MenuEntry(val def: MenuDef, val icon: ImageVector, val label: String, val active: Boolean, val enabled: Boolean = true, val count: Int = 0, val onTap: () -> Unit)

object MenuItems {
    val all = listOf(
        MenuDef("newTab", Icons.Rounded.Add, "New tab"),
        MenuDef("secureTab", Icons.Rounded.Shield, "Secure tab"),
        MenuDef("split", Icons.Rounded.VerticalSplit, "Split"),
        MenuDef("bookmarks", Icons.Outlined.Bookmarks, "Bookmarks"),
        MenuDef("history", Icons.Rounded.History, "History", "Hidden in secure tabs"),
        MenuDef("notes", Icons.AutoMirrored.Rounded.StickyNote2, "Notes", "For this site, and general ones"),
        MenuDef("pageMedia", Icons.Rounded.Download, "Save from page", "Pictures and videos on this page"),
        MenuDef("downloads", DownloadListIcon, "Downloads"),
        MenuDef("files", Icons.Outlined.FolderOpen, "Files", "Pictures and files on this phone"),
        MenuDef("find", Icons.Outlined.FindInPage, "Find in page", "When a page is open"),
        MenuDef("reader", Icons.AutoMirrored.Rounded.ChromeReaderMode, "Reader mode", "When a page is open"),
        MenuDef("savePage", Icons.Rounded.DownloadForOffline, "Save for offline", "When a page is open"),
        MenuDef("savedPages", Icons.Rounded.OfflinePin, "Saved pages"),
        MenuDef("translate", Icons.Rounded.Translate, "Translate", "Type or paste something to translate"),
        MenuDef("share", Icons.Outlined.Share, "Share", "When a page is open"),
        MenuDef("linksBehind", Icons.Rounded.FlipToBack, "Open links behind", "Tapped links wait in a tab behind"),
        MenuDef("desktop", Icons.Outlined.DesktopWindows, "Desktop site"),
        MenuDef("dark", Icons.Outlined.DarkMode, "Dark mode", "Light or dark for the app"),
        MenuDef("zoom", Icons.Rounded.ZoomIn, "Zoom", "When a page is open"),
        MenuDef("identity", Icons.Rounded.CleaningServices, "Clear site data", "New identity in secure tabs"),
        MenuDef("adblock", Icons.Rounded.GppGood, "Ad blocker", "On or off for this site"),
        MenuDef("videoPlayer", Icons.Rounded.SmartDisplay, "Video player", "Leave this site out of the secur-ify player"),
        MenuDef("extensions", Icons.Rounded.Extension, "Extensions"),
        MenuDef("addHome", Icons.Rounded.AddToHomeScreen, "Add to home", "When a page is open"),
        MenuDef("print", Icons.Outlined.Print, "Print or PDF", "When a page is open"),
        MenuDef("layouts", Icons.Outlined.DashboardCustomize, "Pane layouts"),
        MenuDef("closePane", Icons.Outlined.CloseFullscreen, "Close pane", "With more than one pane"),
        MenuDef("lockSecure", Icons.Rounded.Lock, "Lock secure tabs", "When their lock is on in Settings"),
        MenuDef("torCircuits", Icons.AutoMirrored.Outlined.AltRoute, "New Tor circuits", "When Tor is on"),
        MenuDef("devTools", Icons.Rounded.Code, "Developer tools", "When turned on in Settings"),
        MenuDef("shortcuts", Icons.Rounded.Keyboard, "Keyboard shortcuts"),
        MenuDef("profiles", Icons.Outlined.AccountCircle, "Profiles", "Switch to another profile"),
        MenuDef("settings", Icons.Outlined.Settings, "Settings"),
        MenuDef("exit", Icons.Rounded.PowerSettingsNew, "Exit"),
    )

    fun byId(id: String) = all.firstOrNull { it.id == id }

    /** The saved order. Items added in later versions go after the one they follow in [all], not below Exit. */
    fun ordered(saved: List<String>): List<MenuDef> {
        val out = ArrayList<MenuDef>()
        for (id in saved) byId(id)?.let { if (it !in out) out.add(it) }
        all.forEachIndexed { i, d ->
            if (d !in out) out.add(if (i == 0) 0 else out.indexOf(all[i - 1]) + 1, d)
        }
        return out
    }

    /** The items to show right now for [tab] in [paneId], in the user's order. [run] shuts the menu before an action runs. */
    fun forTab(
        app: AppState, paneId: String, tab: BrowserTab,
        floating: Boolean = false,
        includeHidden: Boolean = false,
        run: (() -> Unit) -> Unit,
    ): List<MenuEntry> {
        val model = app.model
        val settings = app.settings
        val hasPage = tab.created && !tab.showHome && !tab.veiled && tab.url.startsWith("http")

        fun build(d: MenuDef): MenuEntry? {
            fun e(icon: ImageVector? = null, label: String? = null, active: Boolean = false, count: Int = 0, action: () -> Unit) =
                MenuEntry(d, icon ?: d.icon, settings.menuLabelsOf(floating)[d.id] ?: label ?: d.label, active, count = count) { run(action) }
            // Shown dimmed in its place, so items never move around as pages open and close.
            fun off(why: String? = null) = MenuEntry(d, d.icon, settings.menuLabelsOf(floating)[d.id] ?: d.label, false, enabled = false) {
                app.ui.toast(why ?: d.note ?: "Not available here")
            }
            return when (d.id) {
                "newTab" -> e { model.newTab(secure = false, pane = paneId) }
                "secureTab" -> e { model.newTab(secure = true, pane = paneId) }
                "split" -> e { app.showSplitPicker(paneId) }
                "layouts" -> e { app.showLayoutSheet() }
                "closePane" -> if (model.multiPane) e { model.closePane(paneId) } else off()
                "find" -> if (hasPage) e { model.openFind(tab) } else off()
                "reader" -> if (hasPage) e(active = app.reader.of(tab) != null) { app.toggleReader(tab) } else off()
                "savePage" -> if (hasPage) e { app.savePage(tab) } else off()
                "savedPages" -> e { app.openSavedPages(tab) }
                "lockSecure" -> if (!settings.lockSecure) null else e(active = com.zr.securify.core.AppLock.secure) { com.zr.securify.core.AppLock.lockSecure(app.activity) }
                "translate" -> e { app.openTranslator(tab) }
                "linksBehind" -> e(active = settings.linksBehind) { app.toggleLinksBehind() }
                "desktop" -> e(active = tab.desktop) { model.setDesktop(tab, !tab.desktop) }
                "dark" -> settings.darkNow.let { dark ->
                    e(active = dark) {
                        val followed = settings.themeMode == 0
                        settings.update { themeMode = if (dark) 1 else 2 }
                        // Choosing one stops it following the phone, so say how to get that back.
                        if (followed) app.ui.toast("Dark mode is ${if (dark) "off" else "on"}. To follow your phone again, pick Automatic in Settings > Appearance")
                    }
                }
                // Drawn as its own line with buttons (ZoomRow), so there is nothing to tap here.
                "zoom" -> MenuEntry(d, d.icon, settings.menuLabelsOf(floating)[d.id] ?: d.label, false, enabled = hasPage) {}
                "addHome" -> if (hasPage) e {
                    app.library.addShortcut(tab.title.ifEmpty { tab.url }, tab.url)
                    app.ui.toast("Added to your home screen")
                } else off()
                "share" -> if (hasPage) e { model.native.send("share", mapOf("text" to tab.url)) } else off()
                "print" -> if (hasPage) e { model.native.tab("print", tab.id) } else off()
                "identity" -> when {
                    !hasPage -> off("When a page is open")
                    tab.secure -> e(label = "New identity") { app.ui.launch { app.resetTab(tab) } }
                    else -> e(icon = Icons.Outlined.DeleteSweep) { app.ui.launch { app.clearSite(tab) } }
                }
                "torCircuits" -> if (settings.usesTor) e {
                    model.newIdentity()
                    app.ui.toast("New Tor circuits for new connections")
                } else off()
                "adblock" -> when {
                    !hasPage -> off("When a page is open")
                    app.adBlockedOn(tab.url) -> e(label = "Ad blocker on", active = true) { app.toggleAdBlock(tab) }
                    else -> e(icon = Icons.Outlined.GppBad, label = "Ad blocker off") { app.toggleAdBlock(tab) }
                }
                "videoPlayer" -> when {
                    !hasPage -> off("When a page is open")
                    settings.videoControls && app.playerOn(tab.url) -> e(label = "Video player on", active = true) { app.togglePlayer(tab) }
                    else -> e(icon = Icons.Rounded.VideocamOff, label = "Video player off") { app.togglePlayer(tab) }
                }
                "extensions" -> e { app.showAddonMenu(null, menu = true) }
                "bookmarks" -> e { app.openLibrary(tab, 0) }
                "history" -> if (tab.secure) off("Secure tabs keep no history") else e { app.openLibrary(tab, 1) }
                "notes" -> e(count = app.notesOn(tab)) { app.openNotes() }
                "downloads" -> e { app.openDownloads() }
                // Android 10 can't let an app see them.
                "files" -> if (android.os.Build.VERSION.SDK_INT < 30) null else e { app.openFiles() }
                "pageMedia" -> if (hasPage) e { app.openPageMedia(tab) } else off("When a page is open")
                "devTools" -> if (!settings.devTools) null else if (hasPage) e(active = app.dev.of(tab) != null) { app.dev.toggle(tab) } else off("When a page is open")
                "shortcuts" -> e { app.openShortcuts() }
                "profiles" -> e { app.pickProfile() }
                "settings" -> e { app.openSettings() }
                "exit" -> e { model.exitApp() }
                else -> null
            }
        }

        return ordered(settings.menuOrderOf(floating)).filter { includeHidden || it.id !in settings.menuHiddenOf(floating) }.mapNotNull { build(it) }
    }
}

/** The downloads list: lines of a list beside a download arrow, so it reads apart from Save from page. */
val DownloadListIcon: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    androidx.compose.ui.graphics.vector.ImageVector.Builder("DownloadList", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            androidx.compose.ui.graphics.vector.PathParser().parsePathString(
                "M3,5h9a1,1 0 0 1 0,2H3a1,1 0 0 1 0,-2z" +
                    "M3,10h7a1,1 0 0 1 0,2H3a1,1 0 0 1 0,-2z" +
                    "M3,15h5a1,1 0 0 1 0,2H3a1,1 0 0 1 0,-2z" +
                    "M17,3a1,1 0 0 1 1,1v8.6l1.8,-1.8a1,1 0 1 1 1.4,1.4l-3.5,3.5a1,1 0 0 1 -1.4,0l-3.5,-3.5a1,1 0 1 1 1.4,-1.4L16,12.6V4a1,1 0 0 1 1,-1z" +
                    "M11,19h12a1,1 0 0 1 0,2H11a1,1 0 0 1 0,-2z",
            ).toNodes(),
            fill = androidx.compose.ui.graphics.SolidColor(androidx.compose.ui.graphics.Color.Black),
        )
    }.build()
}
