package com.zr.securify.ui

import android.content.res.Configuration
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.zr.securify.browser.BrowserTab
import com.zr.securify.dev.DevTool
import com.zr.securify.ui.Shortcut.*
import kotlinx.coroutines.delay

/** Keyboard shortcuts and the mouse wheel, seen before the page gets them. */
class KeyDesk(private val app: AppState) {
    private val model get() = app.model
    private val ui get() = app.ui

    /** Keys taken on the way down, so the page isn't handed just their release. */
    private val taken = HashSet<Int>()

    /** Letters typed while the address page is still opening. It picks them up once it can type. */
    private var ahead: StringBuilder? = null

    val hasKeyboard: Boolean
        get() = app.activity.resources.configuration.let {
            it.keyboard == Configuration.KEYBOARD_QWERTY && it.hardKeyboardHidden != Configuration.HARDKEYBOARDHIDDEN_YES
        }

    /** What everything is set to right now. */
    val binds: Binds get() = settled.takeIf { it.changed === app.settings.binds } ?: Binds(app.settings.binds).also { settled = it }
    private var settled = Binds()

    /** Takes every press while someone chooses new keys in Settings. */
    var catcher: ((Trigger) -> Unit)? = null

    fun onKey(e: KeyEvent): Boolean {
        if (e.action == KeyEvent.ACTION_UP) return taken.remove(e.keyCode)
        if (e.action != KeyEvent.ACTION_DOWN) return false
        // Android sends the side buttons of a mouse as its Back and Forward keys.
        val side = if (e.isFromSource(InputDevice.SOURCE_MOUSE)) when (e.keyCode) { KeyEvent.KEYCODE_BACK -> Trigger.BACK; KeyEvent.KEYCODE_FORWARD -> Trigger.FORWARD; else -> null } else null
        catcher?.let { catch ->
            if (side == null && (e.keyCode == KeyEvent.KEYCODE_BACK || e.keyCode == KeyEvent.KEYCODE_ESCAPE && e.hasNoModifiers())) return@let
            if (side != null) app.mouse.sideDone(side)
            if (e.repeatCount == 0) catch(side?.let { Trigger(By.MOUSE, it, e.isCtrlPressed, e.isShiftPressed, e.isAltPressed) } ?: Trigger.of(Combo(e.keyCode, e.isCtrlPressed, e.isShiftPressed, e.isAltPressed)))
            taken.add(e.keyCode)
            return true
        }
        if (side != null) {
            val took = app.mouse.onSide(Trigger(By.MOUSE, side, e.isCtrlPressed, e.isShiftPressed, e.isAltPressed))
            if (took) taken.add(e.keyCode) else taken.remove(e.keyCode)
            return took
        }
        val took = down(e)
        if (took) taken.add(e.keyCode) else taken.remove(e.keyCode)
        return took
    }

    /** The files panel, while there is one. */
    var files: FileKeys? = null

    /** A key for the files panel, which may be in a window of its own. */
    private fun forFiles(e: KeyEvent): Boolean {
        val f = files?.takeIf { it.mine() } ?: return false
        if (e.isMetaPressed) return false
        val k = FileKey.of(e.keyCode, e.isCtrlPressed, e.isShiftPressed, e.isAltPressed) ?: return false
        return e.repeatCount > 0 || f.run(k)
    }

    /** The viewers that are open. One can be in each pane of the files panel, and one over the whole screen. */
    val viewers = ArrayList<ViewKeys>()

    private fun forViewer(e: KeyEvent): Boolean {
        if (e.isMetaPressed) return false
        val v = viewers.lastOrNull { it.mine() } ?: return false
        val k = ViewKey.of(e.keyCode, e.isCtrlPressed, e.isShiftPressed, e.isAltPressed) ?: return false
        return e.repeatCount > 0 && !k.repeats || v.run(k)
    }

    /** As [onKey], for the files panel in a window of its own: only what's meant for files. */
    fun onFileKey(e: KeyEvent): Boolean {
        if (e.action == KeyEvent.ACTION_UP) return taken.remove(e.keyCode)
        if (e.action != KeyEvent.ACTION_DOWN) return false
        return (forViewer(e) || forFiles(e)).also { if (it) taken.add(e.keyCode) else taken.remove(e.keyCode) }
    }

    private fun down(e: KeyEvent): Boolean {
        if (forViewer(e) || forFiles(e)) return true
        val covered = ui.overlays.any { !it.closing && !it.stays }
        if (e.keyCode == KeyEvent.KEYCODE_ESCAPE && e.hasNoModifiers()) {
            // Goes back one step, so a page inside Settings closes before Settings does.
            if (covered || ui.overlays.any { !it.closing }) { if (e.repeatCount == 0) app.activity.onBackPressedDispatcher.onBackPressed(); return true }
            return escape()
        }
        if (covered) {
            val a = ahead ?: return false
            val c = letter(e) ?: return false
            a.append(c)
            return true
        }
        // The Windows or search key belongs to Android.
        if (e.isMetaPressed) return false
        val s = binds.of(Combo(e.keyCode, e.isCtrlPressed, e.isShiftPressed, e.isAltPressed))
        if (s != null && (!s.dev || app.settings.devTools)) {
            if (e.repeatCount == 0 || s.repeats) run(s, e.keyCode - KeyEvent.KEYCODE_1)
            return true
        }
        // Typing on the home page goes straight to the address bar.
        val tab = model.focusedTab
        if (tab.showHome && !tab.veiled && app.activity.currentFocus?.onCheckIsTextEditor() != true) {
            val c = letter(e) ?: return false
            if (c == ' ') return false
            ahead = StringBuilder().append(c)
            app.openOmnibox(tab, typing = true)
            return true
        }
        return false
    }

    private fun letter(e: KeyEvent): Char? {
        if (e.isCtrlPressed || e.isAltPressed || e.isMetaPressed) return null
        val c = e.unicodeChar
        return if (c == 0 || c and android.view.KeyCharacterMap.COMBINING_ACCENT != 0 || Character.isISOControl(c)) null else c.toChar()
    }

    /** What was typed so far. From here on the address field takes the keys itself. */
    fun takeAhead(): String = ahead?.toString().orEmpty().also { ahead = null }

    /** Backs out of whatever is going on in the browser. False leaves the key to the page. */
    private fun escape(): Boolean {
        val tab = model.focusedTab
        val dev = app.dev.of(tab)
        when {
            dev?.picking == true -> app.dev.stopPicking(tab.id)
            app.pins.picking != null -> app.pins.stop()
            model.immersive -> model.handleBack()
            tab.findOpen -> { model.closeFind(tab); focusPage(tab) }
            tab.loading && !tab.showHome -> model.native.tab("stop", tab.id)
            else -> return false
        }
        return true
    }

    /** Does [s] in the pane in use. [number] is which tab, for going to one by its place. */
    fun run(s: Shortcut, number: Int = 0) {
        val pane = model.focusedPane
        val tab = model.focusedTab
        // A locked secure tab answers only to what has nothing to do with its page.
        if (tab.veiled && s in setOf(ADDRESS, BACK, HOME, FORWARD, DUPLICATE, SECURE_MODE)) return
        val page = tab.created && !tab.showHome && !tab.veiled
        val native = model.native
        fun show(t: BrowserTab?) { if (t != null) { model.showTab(t.id, pane); focusPage(t) } }
        fun step(by: Int) {
            val list = model.tabsIn(pane)
            if (list.size > 1) show(list[(list.indexOf(tab) + by).mod(list.size)])
        }
        fun pane(by: Int) {
            val list = model.panes
            model.focusPane(list[(list.indexOf(pane) + by).mod(list.size)])
            focusPage(model.focusedTab)
        }
        fun find(forward: Boolean) = when {
            !page -> Unit
            tab.findOpen -> native.tab("findNext", tab.id, mapOf("forward" to forward))
            else -> model.openFind(tab)
        }
        when (s) {
            NEW_TAB -> model.newTab(pane = pane)
            SECURE_TAB -> model.newTab(secure = true, pane = pane)
            NEW_WINDOW -> native.send("newWindow")
            CLOSE_TAB -> { model.closeTab(tab.id); if (model.tabs.isNotEmpty()) focusPage(model.focusedTab) }
            REOPEN -> if (model.reopenClosed(pane) == null) ui.toast("No closed tabs to open again")
            NEXT_TAB -> step(1)
            LAST_TAB -> step(-1)
            PICK_TAB -> show(model.tabsIn(pane).getOrNull(number))
            END_TAB -> show(model.tabsIn(pane).lastOrNull())
            ALL_TABS -> app.openTabs(pane)
            SPLIT -> app.showSplitPicker(pane)
            NEXT_PANE -> pane(1)
            LAST_PANE -> pane(-1)
            ADDRESS -> app.openOmnibox(tab, edit = true)
            BACK -> if (model.canHandleBack) { if (!tab.showHome) model.handleBack() }
            FORWARD -> if (page) native.tab("forward", tab.id)
            HOME -> model.goHome(tab)
            RELOAD -> if (page) native.tab("reload", tab.id)
            FRESH -> if (page) native.tab("hardReload", tab.id)
            FIND -> if (page) model.openFind(tab)
            FIND_NEXT -> find(true)
            FIND_LAST -> find(false)
            ZOOM_IN -> zoom(tab, "zoomIn")
            ZOOM_OUT -> zoom(tab, "zoomOut")
            ZOOM_RESET -> zoom(tab, "zoomReset")
            PRINT -> if (page) native.tab("print", tab.id)
            WHOLE_SCREEN -> model.toggleWholeScreen()
            BOOKMARK -> if (page && tab.url.startsWith("http")) app.toggleBookmarkFor(tab)
            BOOKMARKS -> app.openLibrary(tab, 0)
            HISTORY -> if (tab.secure) ui.toast("Secure tabs keep no history") else app.openLibrary(tab, 1)
            DOWNLOADS -> app.tapDownloads()
            NOTES -> app.openNotes()
            SETTINGS -> app.openSettings()
            HELP -> app.openShortcuts()
            DUPLICATE -> model.duplicateTab(tab.id)
            STOP -> if (page) native.tab("stop", tab.id)
            TOP -> if (page) scroll(tab, "top")
            BOTTOM -> if (page) scroll(tab, "end")
            // The page does this by itself, from the moment the button goes down.
            GLIDE -> Unit
            SCREEN_UP -> if (page) scroll(tab, "up")
            SCREEN_DOWN -> if (page) scroll(tab, "down")
            COPY_ADDRESS -> if (page) app.copyText(tab.url, "Address")
            SHARE -> if (page) native.send("share", mapOf("text" to tab.url))
            READER -> if (page) app.toggleReader(tab)
            TRANSLATE -> app.openTranslator(tab)
            DESKTOP -> { model.setDesktop(tab, !tab.desktop); ui.toast(if (tab.desktop) "Desktop site is on" else "Desktop site is off") }
            SAVE_MEDIA -> if (page) app.openPageMedia(tab)
            SAVE_PAGE -> if (page) app.savePage(tab)
            RESET -> if (page) ui.launch { app.resetTab(tab) } else ui.toast("Open a page first")
            CLEAR_SITE -> if (page) ui.launch { app.clearSite(tab) } else ui.toast("Open a page first")
            CLEAR_HISTORY -> ui.launch { app.askClearHistory() }
            SECURE_MODE -> app.toggleSecure(tab)
            LOCK_SECURE -> if (app.settings.lockSecure) com.zr.securify.core.AppLock.lockSecure(app.activity) else ui.toast("Turn on their lock in Settings first")
            AD_BLOCK -> if (page) app.toggleAdBlock(tab)
            TOR_ROUTE -> if (app.settings.usesTor) { model.newIdentity(); ui.toast("New Tor circuits for new connections") } else ui.toast("Tor is off")
            FILES -> if (android.os.Build.VERSION.SDK_INT >= 30) app.openFiles()
            MENU -> app.openMenu(pane, app.menuSpots[pane]?.let { androidx.compose.ui.geometry.Offset(it.right - 8f, it.bottom - 6f) })
            DEV_TOOLS -> if (page) app.dev.toggle(tab) else ui.toast("Open a page first")
            DEV_PICK -> if (page) app.dev.startPicking(tab)
            DEV_CONSOLE -> if (page) app.dev.toggle(tab, DevTool.CONSOLE)
        }
    }

    private fun zoom(tab: BrowserTab, method: String) {
        if (!tab.created || tab.showHome) return
        ui.launch { (model.native.call(method, mapOf("id" to tab.id)) as? Int)?.let { ui.toast("Text size $it%") } }
    }

    /** With a keyboard, the page takes the keys once it's in front, so arrows and space scroll it. */
    fun focusPage(tab: BrowserTab) {
        if (!hasKeyboard) return
        ui.launch {
            // Its view is only put on screen a frame or two after the tab is picked.
            delay(260)
            if (ui.overlays.isEmpty() && !tab.showHome && tab.created && !tab.findOpen && model.focusedTab === tab) model.native.tab("focus", tab.id)
        }
    }

    private fun scroll(tab: BrowserTab, to: String) { app.host.tabs[tab.id]?.webView?.evaluateJavascript("($SCROLL)('$to')", null) }

    /** When the wheel last did something that isn't meant to run on, like going to the next tab. */
    private var turnedAt = 0L

    /** The wheel with a key or the right button held: Ctrl changes the text size of the page under the mouse. */
    fun onWheel(e: MotionEvent): Boolean {
        if (e.actionMasked != MotionEvent.ACTION_SCROLL || ui.overlays.any { !it.closing }) return false
        fun meta(m: Int) = e.metaState and m != 0
        val right = e.buttonState and MotionEvent.BUTTON_SECONDARY != 0
        val ctrl = meta(KeyEvent.META_CTRL_ON); val shift = meta(KeyEvent.META_SHIFT_ON); val alt = meta(KeyEvent.META_ALT_ON)
        if (!ctrl && !shift && !alt && !right) return false
        // Over the files beside the page it changes the size of their grid.
        val at = androidx.compose.ui.geometry.Offset(e.x, e.y)
        if (app.dock.open && app.dock.at.contains(at)) return false
        // With Shift held, Android turns it sideways.
        val by = e.getAxisValue(MotionEvent.AXIS_VSCROLL).let { if (it == 0f) e.getAxisValue(MotionEvent.AXIS_HSCROLL) else it }
        if (by == 0f) return false
        val what = if (right) { if (by > 0) Trigger.RIGHT_UP else Trigger.RIGHT_DOWN } else if (by > 0) Trigger.WHEEL_UP else Trigger.WHEEL_DOWN
        val s = binds.of(Trigger(By.MOUSE, what, ctrl, shift, alt)) ?: return false
        if (right) app.mouse.wheeled()
        val pane = app.drag.paneAt(at)?.first ?: model.focusedPane
        when (s) {
            ZOOM_IN -> zoom(model.tabInPane(pane), "zoomIn")
            ZOOM_OUT -> zoom(model.tabInPane(pane), "zoomOut")
            ZOOM_RESET -> zoom(model.tabInPane(pane), "zoomReset")
            else -> if (e.eventTime - turnedAt > 180) { turnedAt = e.eventTime; model.focusPane(pane); run(s) }
        }
        return true
    }

    /** The middle button on a page, where there's no link to open. */
    fun onMiddle(tab: BrowserTab, mods: String) {
        val s = binds.of(Trigger(By.MOUSE, Trigger.MIDDLE, 'c' in mods, 's' in mods, 'a' in mods)) ?: return
        model.paneOfTab(tab.id)?.let(model::focusPane)
        run(s)
    }

    private companion object {
        /** Scrolls the page, or the box in it that takes up most of the screen where the page itself doesn't scroll. */
        const val SCROLL = """function (to) {
            var r = document.scrollingElement || document.documentElement, e = r;
            if (r.scrollHeight <= innerHeight + 4) {
                for (var n = document.elementFromPoint(innerWidth / 2, innerHeight / 2); n && n !== document.body; n = n.parentElement)
                    if (n.scrollHeight > n.clientHeight + 4 && /auto|scroll/.test(getComputedStyle(n).overflowY)) { e = n; break; }
            }
            var h = e === r ? innerHeight : e.clientHeight;
            e.scrollTo({ top: to === 'top' ? 0 : to === 'end' ? e.scrollHeight : e.scrollTop + (to === 'up' ? -1 : 1) * h * 0.9, behavior: 'smooth' });
        }"""
    }
}

/** Every keyboard shortcut and mouse line, by what it's for. */
fun AppState.openShortcuts() = ui.launch {
    ui.sheet<Unit> {
        val binds = keys.binds
        Panel(Icons.Rounded.Keyboard, "Shortcuts", actions = { TextButton({ close(); openSettings(SettingsPage.KEYS) }) { Text("Change") } }) {
            val groups = Shortcut.entries.filter { !it.dev || settings.devTools }.groupBy { it.group }.mapValues { (_, l) -> l.mapNotNull { s -> binds.waysTo(s, By.KEYS).firstOrNull()?.let { s.label to it.text } } }
            val mouse = binds.all(By.MOUSE).map { (t, s) -> s.label to t.text } + if (settings.mouseLines) binds.all(By.LINE).map { (t, s) -> s.label to t.text } else emptyList()
            for ((group, list) in groups + ("Mouse" to mouse) + ("Files panel" to FileKey.entries.map { it.label to it.combos.first().text }) + ("Pictures and videos" to ViewKey.entries.map { it.label to it.combos.first().text })) {
                if (list.isEmpty()) continue
                Text(group, Modifier.padding(start = 20.dp, top = 14.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                for ((label, keys) in list) Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, Modifier.weight(1f).padding(end = 12.dp), style = MaterialTheme.typography.bodyLarge)
                    KeyCap(keys)
                }
            }
        }
    }
}

/** Keys, or what's done with the mouse, as on a key. */
@Composable
internal fun KeyCap(text: String, strong: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    Text(
        text,
        Modifier.clip(RoundedCornerShape(8.dp)).background(if (strong) cs.primaryContainer else cs.surfaceContainerHighest).padding(horizontal = 9.dp, vertical = 4.dp),
        style = MaterialTheme.typography.labelMedium, color = if (strong) cs.onPrimaryContainer else cs.onSurface,
    )
}
