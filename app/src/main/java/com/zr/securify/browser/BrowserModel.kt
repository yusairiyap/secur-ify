package com.zr.securify.browser

import android.graphics.BitmapFactory
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.zr.securify.core.UrlUtil
import com.zr.securify.data.Library
import com.zr.securify.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The whole browser window: tabs, which tab each pane shows, the pane layout,
 * Tor status. Pages themselves live natively; this keeps the plan.
 */
@Stable
class BrowserModel(
    val native: NativeBrowser,
    val settings: Settings,
    val library: Library,
    private val scope: CoroutineScope,
) {
    val tabs = mutableStateListOf<BrowserTab>()

    /** Tab groups in the tab overview. Their tabs sit next to each other in [tabs]. */
    val groups = mutableStateListOf<TabGroup>()
    private var groupSeq = 0

    /** Which tab each pane shows (pane id to tab id). */
    val paneTabs = mutableStateMapOf<String, String>()

    /** Which pane's tab strip each tab belongs to. A tab on screen always belongs to the pane showing it. */
    private val owner = mutableStateMapOf<String, String>()

    var root by mutableStateOf<LayoutNode>(PaneNode("p1"))
        private set

    /** Bumped when pane sizes change inside the same layout tree. */
    var layoutTick by mutableIntStateOf(0)
        private set
    var focusedPane by mutableStateOf("p1")
        private set

    var features: Map<String, Any?> = emptyMap()
        private set
    var torStatus by mutableStateOf("off")
        private set
    var torProgress by mutableIntStateOf(0)
        private set
    var torReady by mutableStateOf(false)
        private set

    /** A page's video is filling the screen. */
    var fullscreen by mutableStateOf(false)
        private set

    // A channel keeps what arrives before the screen starts listening.
    private val ui = Channel<Map<String, Any?>>(capacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Things the screen shows as dialogs, sheets or messages. */
    val events: Flow<Map<String, Any?>> = ui.receiveAsFlow()

    /** Each download's latest state, by id, for the downloads sheet. */
    val downloadUpdates = mutableStateMapOf<String, Map<String, Any?>>()

    private var paneSeq = 1
    private var tabSeq = 0
    private var rotate: Job? = null

    init {
        val first = BrowserTab(newTabId(), settings.newTabsSecure)
        tabs.add(first)
        paneTabs["p1"] = first.id
        native.host.listener = { tabId, type, data -> onEvent(tabId, type, data) }
    }

    private fun newTabId() = System.nanoTime().toString(36) + (tabSeq++)

    private fun newPaneId() = "p${++paneSeq}"

    fun toast(text: String) {
        ui.trySend(mapOf("type" to "toast", "text" to text))
    }

    // ---- Lookups --------------------------------------------------------------

    fun tabById(id: String?): BrowserTab? = id?.let { i -> tabs.firstOrNull { it.id == i } }

    fun tabInPane(paneId: String): BrowserTab = tabById(paneTabs[paneId]) ?: tabs.first()

    val focusedTab: BrowserTab get() = tabInPane(focusedPane)

    val panes: List<String> get() = root.panes

    fun paneOfTab(tabId: String): String? = paneTabs.entries.firstOrNull { it.value == tabId }?.key

    val multiPane get() = panes.size > 1

    /** The pane whose tab strip lists [tab]. */
    fun ownerOf(tab: BrowserTab): String {
        paneOfTab(tab.id)?.let { return it }
        val o = owner[tab.id]
        if (o != null && paneTabs.containsKey(o)) return o
        return panes.first()
    }

    /** The tabs in [paneId]'s tab strip, in tab order. */
    fun tabsIn(paneId: String): List<BrowserTab> = tabs.filter { ownerOf(it) == paneId }

    val hasSecureTabs get() = tabs.any { it.secure }

    // ---- Start ----------------------------------------------------------------

    suspend fun init() {
        @Suppress("UNCHECKED_CAST")
        val res = native.call("init", mapOf("prefs" to settings.prefsMap, "network" to settings.networkMap))
            as? Map<String, Any?> ?: return
        @Suppress("UNCHECKED_CAST")
        features = (res["features"] as? Map<String, Any?>) ?: emptyMap()
        applyTor(res["tor"])
        val initial = res["initialUrl"] as? String
        val firstWindow = res["firstWindow"] == true
        if (firstWindow && settings.restoreTabs && library.openTabs.isNotEmpty()) {
            if (library.lastStartUnfinished) {
                toast(
                    "secur-ify didn't finish starting last time, so your tabs weren't reopened. " +
                        "They're in History, and Settings > Diagnostics shows what happened.",
                )
            } else {
                restore(library.openTabs)
            }
        }
        if (!initial.isNullOrEmpty()) openUrl(initial)
        setupRotation()
    }

    private fun restore(urls: List<String>) {
        val first = tabs.first()
        urls.forEachIndexed { i, url ->
            val tab = if (i == 0) first else BrowserTab(newTabId())
            tab.url = url
            tab.title = UrlUtil.host(url)
            tab.showHome = false
            tab.secure = false
            if (i > 0) tabs.add(tab)
        }
    }

    // ---- Tabs -----------------------------------------------------------------

    /** Creates the native WebView for [tab] if it doesn't have one yet. */
    fun ensureCreated(tab: BrowserTab) {
        if (tab.created) return
        tab.created = true
        native.send(
            "createTab",
            mapOf("id" to tab.id, "secure" to tab.secure, "desktop" to tab.desktop, "url" to tab.url),
        )
    }

    fun navigate(tab: BrowserTab, input: String, fromHome: Boolean = true) {
        val url = UrlUtil.fromInput(input, settings.searchTemplate)
        if (url.isEmpty()) return
        // Opened from the home page the person was looking at: Back from this page goes home.
        if (fromHome && tab.showHome) {
            tab.markFrom = if (tab.created) tab.historyIndex else -1
            tab.homeBefore = false
        }
        // From the home page, home stays on top until the new page is ready, so the
        // last page this tab showed never flashes up first.
        if (tab.showHome) tab.revealing = true
        tab.showHome = false
        tab.url = url
        tab.progress = 5
        if (!tab.created) ensureCreated(tab) else native.tab("load", tab.id, mapOf("url" to url))
    }

    fun newTab(secure: Boolean? = null, url: String? = null, pane: String? = null, show: Boolean = true, opener: String? = null): BrowserTab {
        val tab = BrowserTab(newTabId(), secure ?: settings.newTabsSecure)
        tab.openerId = opener
        val target = pane ?: focusedPane
        // New tabs go at the end of their pane, the way Chrome adds them.
        val at = tabs.indexOfLast { ownerOf(it) == target }
        tabs.add(if (at < 0) tabs.size else at + 1, tab)
        owner[tab.id] = target
        if (!url.isNullOrEmpty()) tab.url = url
        if (show) showTab(tab.id, target) else onBackgroundTab?.invoke(tab)
        if (!url.isNullOrEmpty()) navigate(tab, url, fromHome = false)
        return tab
    }

    /** Opens a link that came from outside (another app, a drop, a new window). */
    fun openUrl(url: String) {
        val tab = focusedTab
        if (tab.showHome && !tab.created) navigate(tab, url) else newTab(url = url)
    }

    /**
     * Shows [tabId] in [paneId] and moves it into that pane's tab strip. If
     * another pane was showing it, that pane shows its next tab instead.
     */
    fun showTab(tabId: String, paneId: String) {
        val tab = tabById(tabId) ?: return
        val other = paneOfTab(tabId)
        val previous = paneTabs[paneId]
        if (other != null && other != paneId) {
            paneTabs[other] = (unshownTab(tabs.indexOf(tab), other) ?: addHiddenTab(tab.secure, other)).id
        }
        if (previous != null && previous != tabId) owner[previous] = paneId
        paneTabs[paneId] = tabId
        owner[tabId] = paneId
        focusedPane = paneId
    }

    fun focusPane(paneId: String) {
        if (focusedPane != paneId) focusedPane = paneId
    }

    /** Called when a tab opens without being shown, so the screen can show it arriving. */
    var onBackgroundTab: ((BrowserTab) -> Unit)? = null

    /** Called when the only tab is closed, so the app can close too. */
    var onLastTabClosed: (() -> Unit)? = null

    fun closeTab(tabId: String) {
        val tab = tabById(tabId) ?: return
        val onlyTab = tabs.size == 1 && !multiPane
        // Closing the last tab of a split pane closes the pane too.
        val ownerPane = ownerOf(tab)
        val lastInPane = multiPane && tabsIn(ownerPane).size == 1
        if (tab.created) native.send("closeTab", mapOf("id" to tabId))
        val index = tabs.indexOf(tab)
        tabs.remove(tab)
        pruneGroups()
        if (tabs.isEmpty()) tabs.add(BrowserTab(newTabId(), settings.newTabsSecure))
        owner.remove(tabId)
        if (lastInPane && ownerPane in panes) {
            closePane(ownerPane)
            saveOpenTabs()
            return
        }
        for (pane in paneTabs.keys.toList()) {
            if (paneTabs[pane] == tabId) {
                paneTabs[pane] = (unshownTab(index, pane) ?: addHiddenTab(tab.secure, pane)).id
            }
        }
        saveOpenTabs()
        if (onlyTab) onLastTabClosed?.invoke()
    }

    fun closeAllTabs() {
        for (t in tabs.toList()) if (t.created) native.send("closeTab", mapOf("id" to t.id))
        tabs.clear()
        groups.clear()
        paneTabs.clear()
        owner.clear()
        root = PaneNode("p1")
        focusedPane = "p1"
        val fresh = BrowserTab(newTabId(), settings.newTabsSecure)
        tabs.add(fresh)
        paneTabs["p1"] = fresh.id
        saveOpenTabs()
    }

    /** Moves [tabId] to [toIndex] in the tab order (the tablet tab strip's drag). */
    fun moveTab(tabId: String, toIndex: Int) {
        val tab = tabById(tabId) ?: return
        val from = tabs.indexOf(tab)
        val to = toIndex.coerceIn(0, tabs.size - 1)
        if (from == to) return
        tabs.removeAt(from)
        tabs.add(to, tab)
        saveOpenTabs()
    }

    /** Live reorder from the tab overview: [tabId] takes [targetId]'s place and joins its group. */
    fun moveTabTo(tabId: String, targetId: String) {
        val tab = tabById(tabId) ?: return
        val target = tabById(targetId) ?: return
        if (tab === target) return
        val from = tabs.indexOf(tab)
        val to = tabs.indexOf(target)
        val sameGroup = tab.groupId == target.groupId
        tabs.removeAt(from)
        tabs.add(to, tab)
        tab.groupId = target.groupId
        if (!sameGroup) pruneGroups()
        saveOpenTabs()
    }

    fun groupById(id: String?): TabGroup? = id?.let { i -> groups.firstOrNull { it.id == i } }

    fun tabsInGroup(groupId: String): List<BrowserTab> = tabs.filter { it.groupId == groupId }

    /** Starts a new group holding [tabId]. */
    fun newGroup(tabId: String, name: String? = null): TabGroup {
        val used = groups.map { it.color }.toSet()
        var color = 0
        while (color in used && color < TabGroup.colors.size - 1) color++
        val group = TabGroup("g${++groupSeq}", name ?: "Group ${groups.size + 1}", color)
        groups.add(group)
        addToGroup(tabId, group.id)
        return group
    }

    /** Puts [tabId] at the end of [groupId], next to the group's other tabs. */
    fun addToGroup(tabId: String, groupId: String) {
        val tab = tabById(tabId) ?: return
        if (groupById(groupId) == null) return
        tab.groupId = groupId
        tabs.remove(tab)
        val last = tabs.indexOfLast { it.groupId == groupId }
        tabs.add(if (last < 0) tabs.size else last + 1, tab)
        pruneGroups()
        saveOpenTabs()
    }

    /** Takes [tabId] out of its group; it moves just after the group. */
    fun removeFromGroup(tabId: String) {
        val tab = tabById(tabId) ?: return
        val groupId = tab.groupId ?: return
        tab.groupId = null
        tabs.remove(tab)
        val last = tabs.indexOfLast { it.groupId == groupId }
        tabs.add(if (last < 0) tabs.size else last + 1, tab)
        pruneGroups()
        saveOpenTabs()
    }

    fun updateGroup(groupId: String, name: String? = null, color: Int? = null, collapsed: Boolean? = null) {
        val g = groupById(groupId) ?: return
        if (!name.isNullOrBlank()) g.name = name.trim()
        if (color != null) g.color = color
        if (collapsed != null) g.collapsed = collapsed
    }

    /** Keeps the tabs, drops the group. */
    fun ungroup(groupId: String) {
        tabs.forEach { if (it.groupId == groupId) it.groupId = null }
        groups.removeAll { it.id == groupId }
    }

    fun closeGroup(groupId: String) {
        tabsInGroup(groupId).forEach { closeTab(it.id) }
        groups.removeAll { it.id == groupId }
    }

    /** Opens a new tab at the end of [groupId] and shows it in [pane]. */
    fun newTabInGroup(groupId: String, pane: String): BrowserTab {
        val tab = newTab(pane = pane)
        addToGroup(tab.id, groupId)
        return tab
    }

    /** Drops groups with no tabs left. */
    private fun pruneGroups() {
        groups.removeAll { g -> tabs.none { it.groupId == g.id } }
    }

    /** Opens a copy of [tabId] right after it, in the same mode, and shows it. */
    fun duplicateTab(tabId: String): BrowserTab? {
        val source = tabById(tabId) ?: return null
        val tab = BrowserTab(newTabId(), source.secure).apply {
            desktop = source.desktop
            groupId = source.groupId
        }
        tabs.add(tabs.indexOf(source) + 1, tab)
        showTab(tab.id, ownerOf(source))
        if (!source.showHome && source.url.isNotEmpty()) navigate(tab, source.url)
        saveOpenTabs()
        return tab
    }

    /** Closes every tab in [paneId]'s strip except [tabId]. */
    fun closeOtherTabs(tabId: String, paneId: String) {
        tabsIn(paneId).filter { it.id != tabId }.forEach { closeTab(it.id) }
    }

    /**
     * Shows the next ([dir] 1) or previous ([dir] -1) tab of [paneId]'s strip,
     * skipping tabs other panes show. Returns false at either end.
     */
    fun swipeTab(paneId: String, dir: Int): Boolean {
        val list = tabsIn(paneId)
        val i = list.indexOfFirst { it.id == paneTabs[paneId] }
        if (i < 0) return false
        val shown = paneTabs.values.toSet()
        var j = i + dir
        while (j >= 0 && j < list.size) {
            if (list[j].id !in shown) {
                showTab(list[j].id, paneId)
                return true
            }
            j += dir
        }
        return false
    }

    /** Tapping a tab in [paneId]'s strip shows it there. */
    fun selectTab(tabId: String, paneId: String) {
        if (paneTabs[paneId] == tabId) focusPane(paneId) else showTab(tabId, paneId)
    }

    /** A tab that no pane shows, closest to [near]; only from [pane]'s strip when given. */
    private fun unshownTab(near: Int = 0, pane: String? = null): BrowserTab? {
        val shown = paneTabs.values.toSet()
        return tabs.filter { it.id !in shown && (pane == null || ownerOf(it) == pane) }
            .minByOrNull { kotlin.math.abs(tabs.indexOf(it) - near) }
    }

    private fun addHiddenTab(secure: Boolean, pane: String? = null): BrowserTab {
        val tab = BrowserTab(newTabId(), secure)
        tabs.add(tab)
        if (pane != null) owner[tab.id] = pane
        return tab
    }

    fun goHome(tab: BrowserTab) {
        tab.homeBefore = false
        tab.revealing = false
        tab.backTo = null
        tab.showHome = true
    }

    fun setSecure(tab: BrowserTab, secure: Boolean) {
        if (tab.secure == secure) return
        tab.secure = secure
        tab.favicon = null
        tab.blocked = 0
        if (tab.created) native.tab("setSecure", tab.id, mapOf("secure" to secure))
        saveOpenTabs()
    }

    /**
     * Secure tab: new identity (all its data gone, new fingerprint, new Tor
     * circuit). Normal tab: this site's data gone. Then the page reloads.
     */
    suspend fun reset(tab: BrowserTab) {
        if (!tab.created) return
        native.call("reset", mapOf("id" to tab.id, "reload" to true))
        tab.blocked = 0
    }

    suspend fun clearSite(tab: BrowserTab) {
        if (!tab.created) return
        native.call("clearSite", mapOf("id" to tab.id))
    }

    fun setDesktop(tab: BrowserTab, desktop: Boolean) {
        tab.desktop = desktop
        if (tab.created) native.tab("setDesktop", tab.id, mapOf("desktop" to desktop))
    }

    /**
     * Whether Back has something to do inside the browser (close find, go back
     * a page, leave the home screen). When it doesn't, Back leaves the app with
     * Android's own predictive animation.
     */
    val canHandleBack: Boolean
        get() {
            if (fullscreen) return true
            val tab = focusedTab
            if (tab.findOpen) return true
            if (tab.showHome) {
                if (!tab.created || tab.url.isEmpty()) return openerOf(tab) != null
                if (tab.homeBefore) return tab.canBack || openerOf(tab) != null
                return true
            }
            return true
        }

    fun handleBack(): Boolean {
        if (fullscreen) {
            native.send("exitFullscreen")
            return true
        }
        val tab = focusedTab
        if (tab.findOpen) {
            closeFind(tab)
            return true
        }
        if (tab.showHome) {
            if (tab.created && tab.url.isNotEmpty()) {
                if (tab.homeBefore) {
                    // Home came before the page opened from it: Back goes to the page before home.
                    if (tab.canBack) {
                        tab.homeBefore = false
                        tab.homeIndex = null
                        tab.showHome = false
                        native.tab("back", tab.id)
                        return true
                    }
                    return backToOpener(tab)
                }
                tab.showHome = false
                return true
            }
            return backToOpener(tab)
        }
        when (backKind(tab)) {
            "home" -> {
                goHome(tab)
                tab.homeBefore = tab.homeIndex != null
            }
            "history" -> native.tab("back", tab.id)
            "opener" -> backToOpener(tab)
        }
        return true
    }

    fun openerOf(tab: BrowserTab): BrowserTab? = tab.openerId?.let { tabById(it) }?.takeIf { it.id != tab.id }

    /**
     * Where Back on a page goes: "home" for the page opened from the home page,
     * "history" for an earlier page, "opener" for the tab a link came from.
     */
    fun backKind(tab: BrowserTab): String {
        val h = tab.homeIndex
        return when {
            h != null && tab.historyIndex in 0..h -> "home"
            tab.canBack -> "history"
            openerOf(tab) != null -> "opener"
            else -> "home"
        }
    }

    /** Closes [tab] and shows the tab that opened it, the way Chrome does. */
    private fun backToOpener(tab: BrowserTab): Boolean {
        val opener = openerOf(tab) ?: return false
        val pane = paneOfTab(tab.id) ?: ownerOf(tab)
        closeTab(tab.id)
        showTab(opener.id, pane)
        return true
    }

    fun openFind(tab: BrowserTab) {
        tab.findOpen = true
        tab.findActive = 0
        tab.findCount = 0
    }

    fun closeFind(tab: BrowserTab) {
        tab.findOpen = false
        native.tab("clearFind", tab.id)
    }

    /**
     * Small pictures of the open pages for the tab switcher, taken side by
     * side; each card updates when its picture arrives.
     */
    /** Keeps a small picture of a normal tab's page for bookmarks and history. */
    fun snapPage(tab: BrowserTab) {
        val url = tab.url
        scope.launch {
            kotlinx.coroutines.delay(1500)
            if (tab.secure || tab.url != url || tab.showHome || paneOfTab(tab.id) == null) return@launch
            val bytes = withTimeoutOrNull(800) { native.call("capture", mapOf("id" to tab.id)) } as? ByteArray ?: return@launch
            com.zr.securify.data.PageShots.save(url, bytes)
        }
    }

    suspend fun captureThumbnails() {
        val jobs = panes.map { tabInPane(it) }.filter { it.created && !it.showHome }.distinct().map { tab ->
            scope.async {
                val bytes = withTimeoutOrNull(600) { native.call("capture", mapOf("id" to tab.id)) } as? ByteArray
                if (bytes != null) decode(bytes)?.let { tab.thumbnail = it }
            }
        }
        jobs.awaitAll()
    }

    // ---- Panes ----------------------------------------------------------------

    /** Splits [paneId] in two along [axis]; the new pane shows a new tab. */
    fun splitPane(paneId: String, axis: Axis, url: String? = null, secure: Boolean? = null, before: Boolean = false) {
        if (panes.size >= MAX_PANES) return
        val newPane = newPaneId()
        val source = tabInPane(paneId)
        val tab = addHiddenTab(secure ?: source.secure, newPane)
        root = Layouts.split(root, paneId, newPane, axis, before)
        layoutTick++
        paneTabs[newPane] = tab.id
        focusedPane = newPane
        if (url != null) navigate(tab, url)
    }

    /** Moves [tabId] into a new pane beside [fromPane]; [fromPane] shows its next tab instead. */
    fun moveTabToNewPane(tabId: String, fromPane: String, axis: Axis, before: Boolean = false) {
        if (panes.size >= MAX_PANES || tabById(tabId) == null || fromPane !in panes) return
        val newPane = newPaneId()
        root = Layouts.split(root, fromPane, newPane, axis, before)
        layoutTick++
        showTab(tabId, newPane)
    }

    val canSplit get() = panes.size < MAX_PANES

    fun closePane(paneId: String) {
        if (!multiPane) return
        root = Layouts.remove(root, paneId)
        layoutTick++
        paneTabs.remove(paneId)
        if (focusedPane == paneId) focusedPane = panes.first()
        // Its tabs join the strip of the pane that's now focused.
        for ((k, v) in owner.toMap()) if (v == paneId) owner[k] = focusedPane
    }

    fun applyPreset(preset: LayoutPreset) {
        val ids = panes.toMutableList()
        while (ids.size < preset.count) ids.add(newPaneId())
        val keep = ids.take(preset.count)
        ids.drop(preset.count).forEach { paneTabs.remove(it) }
        for (id in keep) {
            if (!paneTabs.containsKey(id)) paneTabs[id] = addHiddenTab(settings.newTabsSecure, id).id
        }
        root = Layouts.build(preset, keep)
        layoutTick++
        if (focusedPane !in keep) focusedPane = keep.first()
        for ((k, v) in owner.toMap()) if (v !in keep) owner[k] = focusedPane
    }

    fun evenOutPanes() {
        Layouts.even(root)
        layoutTick++
    }

    /** Moves a divider (see [Layouts.resize]) and redraws the panes. */
    fun resizeSplit(node: SplitNode, i: Int, fraction: Double) {
        Layouts.resize(node, i, fraction)
        layoutTick++
    }

    fun evenSplit(node: SplitNode) {
        for (i in node.weights.indices) node.weights[i] = 1.0
        layoutTick++
    }

    // ---- Settings and network -------------------------------------------------

    fun applyPrefs() = native.send("setPrefs", settings.prefsMap)

    fun applyNetwork() {
        scope.launch {
            applyTor(native.call("setNetwork", settings.networkMap))
            setupRotation()
        }
    }

    fun newIdentity() = native.send("newIdentity")

    private fun setupRotation() {
        rotate?.cancel()
        rotate = null
        val minutes = settings.rotateMinutes
        if (settings.usesTor && minutes > 0) {
            rotate = scope.launch {
                while (isActive) {
                    delay(minutes * 60_000L)
                    newIdentity()
                }
            }
        }
    }

    private fun applyTor(state: Any?) {
        val m = state as? Map<*, *> ?: return
        torStatus = m["status"] as? String ?: torStatus
        torProgress = (m["progress"] as? Number)?.toInt() ?: torProgress
        torReady = m["ready"] == true
    }

    private fun saveOpenTabs() {
        library.saveOpenTabs(tabs.filter { !it.secure && it.url.startsWith("http") }.map { it.url })
    }

    // ---- Events from the native side ------------------------------------------

    private fun onEvent(tabId: String, type: String, e: Map<String, Any?>) {
        val tab = tabById(tabId)
        when (type) {
            "fullscreen" -> fullscreen = e["on"] == true
            "pageStarted" -> tab?.apply {
                url = e["url"] as? String ?: url
                progress = 10
                blocked = 0
                favicon = null
            }
            "progress" -> tab?.apply { progress = (e["value"] as? Number)?.toInt() ?: 100 }
            "visible" -> tab?.apply { revealing = false; backTo = null }
            "title" -> tab?.apply { title = e["title"] as? String ?: "" }
            "favicon" -> tab?.apply { favicon = (e["bytes"] as? ByteArray)?.let { decode(it) } }
            "nav", "pageFinished" -> tab?.apply {
                url = e["url"] as? String ?: url
                title = e["title"] as? String ?: title
                canBack = e["canBack"] == true
                canForward = e["canForward"] == true
                (e["index"] as? Number)?.toInt()?.let { i ->
                    historyIndex = i
                    val from = markFrom
                    if (from != null && i > from) {
                        homeIndex = i
                        markFrom = null
                    }
                    // Going back past the page opened from home forgets that mark.
                    homeIndex?.let { h -> if (i < h && !showHome) homeIndex = null }
                }
                if (type == "pageFinished") {
                    progress = 100
                    revealing = false
                    backTo = null
                    if (!secure && settings.history) {
                        library.addHistory(title, url)
                        snapPage(this)
                    }
                    saveOpenTabs()
                }
            }
            "blocked" -> tab?.apply { blocked = (e["count"] as? Number)?.toInt() ?: blocked }
            "find" -> tab?.apply {
                findActive = (e["active"] as? Number)?.toInt() ?: 0
                findCount = (e["count"] as? Number)?.toInt() ?: 0
            }
            "newTab" -> {
                val pane = tab?.let { paneOfTab(it.id) }
                newTab(url = e["url"] as? String, secure = e["secure"] == true, pane = pane ?: focusedPane, show = !settings.newTabsInBackground, opener = tab?.id)
            }
            "openUrl" -> (e["url"] as? String)?.let { openUrl(it) }
            "tor" -> applyTor(e)
            else -> {
                if (type == "download") (e["id"] as? String)?.let { downloadUpdates[it] = e }
                ui.trySend(e + mapOf("type" to type, "tab" to tabId))
            }
        }
    }

    /** Closes every window, ends Tor and the app's process. Secure tabs are wiped as they close. */
    fun exitApp() {
        saveOpenTabs()
        native.send("exit")
    }

    fun dispose() {
        rotate?.cancel()
        native.host.listener = null
    }

    companion object {
        const val MAX_PANES = 8

        fun decode(bytes: ByteArray): ImageBitmap? =
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
    }
}
