package com.zr.securify.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import com.zr.securify.core.colors
import com.zr.securify.core.DnsProviders
import com.zr.securify.core.SavedPrefs
import com.zr.securify.core.SearchEngines
import org.json.JSONObject

/**
 * Which menu items are hidden, as saved. Items in [OFF] start hidden, also for someone whose menu was
 * saved before they existed, so it's showing one of those that gets saved, with a + before its name.
 */
object MenuHiding {
    val OFF = setOf("shortcuts", "translate", "videoPlayer")

    fun read(saved: Set<String>): Set<String> = saved.filterNot { it.startsWith("+") }.toSet() + OFF.filter { "+$it" !in saved }

    fun write(hidden: Set<String>): Set<String> = (hidden - OFF) + OFF.filter { it !in hidden }.map { "+$it" }
}

/**
 * Every setting, saved where the Flutter version kept them (same keys), so an
 * update keeps them. Values the native browser needs go to it through
 * [prefsMap] and [networkMap]. Each field is Compose state, so screens redraw
 * when it changes.
 */
class Settings(private val sp: SavedPrefs) {
    var themeMode by mutableStateOf<Int>(0)
    var pullToRefresh by mutableStateOf<Boolean>(true)
    var searchEngine by mutableStateOf<String>("duckduckgo")
    var homeBackground by mutableStateOf<String?>(null)
    var homeDim by mutableStateOf<Double>(0.25)
    var restoreTabs by mutableStateOf<Boolean>(true)
    /** Closing the only tab closes the app; off opens a fresh tab instead. */
    var lastTabCloses by mutableStateOf<Boolean>(true)
    /** Links opened in a new tab stay behind the one you're reading. */
    var newTabsInBackground by mutableStateOf<Boolean>(false)
    /** A tap on a link opens it in a tab behind the page, until it's switched off again. */
    var linksBehind by mutableStateOf<Boolean>(false)
    var tabStrip by mutableStateOf<Boolean>(true)
    /** In a desktop window, tabs in the title bar, like Chrome. */
    var captionTabs by mutableStateOf<Boolean>(true)
    var liveResize by mutableStateOf<Boolean>(true)
    var fastPages by mutableStateOf<Boolean>(true)
    var highRefresh by mutableStateOf<Boolean>(false)
    var bottomBar by mutableStateOf<Boolean>(false)
    var swipeTabs by mutableStateOf<Boolean>(true)
    var homeLayout by mutableStateOf<String>("")
    /** Live widgets in the toolbar or floating over pages, as JSON. */
    var toolWidgets by mutableStateOf<String>("")
    /** The home background as a slideshow (JSON of its pictures and timing), used when [homeBgSlidesOn]. */
    var homeBgSlides by mutableStateOf<String>("")
    var homeBgSlidesOn by mutableStateOf<Boolean>(false)
    /** Desktop site for every tab, like Chrome's setting. */
    var desktopSite by mutableStateOf<Boolean>(false)
    /** Toolbar widgets: "tab" for one tab-shaped piece, "pill" for separate rounded cards. */
    var barWidgetLook by mutableStateOf<String>("tab")
    /** Thin lines between toolbar widgets that look like a tab. */
    var barWidgetLines by mutableStateOf<Boolean>(false)
    /** Hides the tab strips while more than one pane is on screen, for more page. */
    var hideStripInSplit by mutableStateOf<Boolean>(false)
    /** The bars slide away while you scroll down a page and come back when you scroll up. */
    var hideBarsOnScroll by mutableStateOf<Boolean>(true)
    /** The All tabs button at the end of the tab strip. */
    var stripTabsButton by mutableStateOf<Boolean>(true)
    /** The home screen on tablets and wide windows, which has more room across. */
    var homeLayoutWide by mutableStateOf<String>("")
    var siteIcons by mutableStateOf<Boolean>(true)
    var menuOrder by mutableStateOf<List<String>>(emptyList())
    /** The buttons after the address bar, in order. */
    var barButtons by mutableStateOf<List<String>>(listOf("secureToggle", "reload", "resetIdentity", "pageMedia"))
    /** The user's buttons on the left of the address bar, after the first one, in order. */
    var barLeft by mutableStateOf<List<String>>(emptyList())
    /** What the button before the address bar does: site, home or back. */
    var barLead by mutableStateOf("site")

    /** Save from page shows just a dot when there's something to save, or how many when this is off. */
    var mediaDot by mutableStateOf<Boolean>(true)
    var menuHidden by mutableStateOf<Set<String>>(emptySet())
    var menuLabels by mutableStateOf<Map<String, String>>(emptyMap())
    var menuHintSeen by mutableStateOf<Boolean>(false)
    var downloadSort by mutableStateOf<String>("newest")
    /** The files panel stays beside the pages instead of over them. Tablets only. */
    var filesPinned by mutableStateOf<Boolean>(false)
    /** Favourite files and folders, as in [Favourites]. */
    var favFiles by mutableStateOf<List<String>>(emptyList())
    var downloadGrid by mutableStateOf<Boolean>(true)
    var libraryGrid by mutableStateOf<Boolean>(true)
    var searchSuggestions by mutableStateOf<Boolean>(true)
    /** What the address page lists first while typing: "search" or "mine". */
    var suggestFirst by mutableStateOf<String>("search")
    /** Tablets: searches and your own sites side by side on the address page. */
    var suggestPanes by mutableStateOf<Boolean>(true)
    var torPerTab by mutableStateOf<Boolean>(true)
    var newTabsSecure by mutableStateOf<Boolean>(false)
    var history by mutableStateOf<Boolean>(true)
    var networkMode by mutableStateOf<String>("direct")
    var networkSecure by mutableStateOf<String>("tor")
    var dns by mutableStateOf<String>("cloudflare")
    var dnsCustom by mutableStateOf<String>("")
    /** The same two for secure tabs, used while those connect directly. */
    var dnsSecure by mutableStateOf<String>("cloudflare")
    var dnsSecureCustom by mutableStateOf<String>("")
    var proxyHost by mutableStateOf<String>("")
    var proxyPort by mutableStateOf<Int>(0)
    var proxyUser by mutableStateOf<String>("")
    var proxyPass by mutableStateOf<String>("")
    var rotateMinutes by mutableStateOf<Int>(10)
    var blockTrackers by mutableStateOf<Boolean>(true)
    var blocklistUrl by mutableStateOf<String>("https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts")
    var javaScript by mutableStateOf<Boolean>(true)
    var blockThirdPartyCookies by mutableStateOf<Boolean>(true)
    var stripTrackingParams by mutableStateOf<Boolean>(true)
    var blockPopups by mutableStateOf<Boolean>(true)
    var saveToPhone by mutableStateOf<Boolean>(true)
    /** Pictures you upload can be made smaller first, at [uploadQuality] percent. */
    var shrinkUploads by mutableStateOf<Boolean>(true)
    /** With [shrinkUploads]: always, without asking, and also when you drop them on a page. */
    var shrinkAlways by mutableStateOf<Boolean>(false)
    /** WebP and AVIF pictures go to pages as JPG, which more of them take. */
    var webpToJpg by mutableStateOf<Boolean>(true)
    var uploadQuality by mutableStateOf<Int>(75)
    /** Lets you zoom on pages that try to stop it. */
    var forceZoom by mutableStateOf<Boolean>(false)
    /** Messages when a page can't be reached. Off unless you want them. */
    var showNetErrors by mutableStateOf<Boolean>(false)
    /** How many connections a big download uses at once. */
    var downloadThreads by mutableStateOf<Int>(4)
    /** Shows each download's details before it starts. */
    var downloadAsk by mutableStateOf<Boolean>(true)
    /** Gives a download the last name that was typed, with the date and time after it. */
    var nameAgain by mutableStateOf<Boolean>(false)
    var lastName by mutableStateOf<String>("")
    /** The panes the files panel was left with, when there were several. */
    var filePanes by mutableStateOf<String>("")
    /** Puts each kind of file in a folder of its own, and the folders picked for them, by [FileKind.key]. */
    var kindSort by mutableStateOf<Boolean>(false)
    var kindPlaces by mutableStateOf<Map<String, String>>(emptyMap())
    /** File type (like "application/pdf") to the app that always opens it, as "package/class". */
    var openWith by mutableStateOf<Map<String, String>>(emptyMap())
    var darkPages by mutableStateOf<Boolean>(false)
    var textZoom by mutableStateOf<Int>(100)
    var fingerprintAllTabs by mutableStateOf<Boolean>(true)
    var blockWebRtcSecure by mutableStateOf<Boolean>(true)
    var spoofLocationSecure by mutableStateOf<Boolean>(true)
    var httpsOnlySecure by mutableStateOf<Boolean>(true)
    var latitude by mutableStateOf<Double>(51.5072)
    var longitude by mutableStateOf<Double>(-0.1276)
    /** Lets you save videos from pages: a button on each video and "Download video" when you hold one. Off at first. */
    var videoDownload by mutableStateOf<Boolean>(false)
    /** The round download button on videos, when [videoDownload] is on. */
    var videoButton by mutableStateOf<Boolean>(true)
    /** The page menu opens as a small floating menu by the button instead of a sheet at the bottom. */
    var floatingMenu by mutableStateOf<Boolean>(false)
    /** The floating page menu keeps its own order, hidden items and names. */
    var floatMenuOrder by mutableStateOf<List<String>>(emptyList())
    var floatMenuHidden by mutableStateOf<Set<String>>(emptySet())
    var floatMenuLabels by mutableStateOf<Map<String, String>>(emptyMap())
    /** The video download button also shows while a video fills the screen. */
    var videoButtonFullscreen by mutableStateOf<Boolean>(false)
    var videoControls by mutableStateOf<Boolean>(false)
    /** With [videoControls]: only while a video fills the screen. The site keeps its own player on the page. */
    var videoFullOnly by mutableStateOf<Boolean>(true)
    /** Sites that always keep their own video player. */
    var playerOffSites by mutableStateOf<List<String>>(emptyList())
    /** How much nearer the title bar's tabs and widgets go to the window's buttons than Android asks, in dp. */
    var captionNear by mutableStateOf<Int>(52)
    /** What keys, mouse buttons and mouse lines do, where that was changed. See [com.zr.securify.ui.Binds]. */
    var binds by mutableStateOf<Map<String, String>>(emptyMap())
    /** Drawing a line with the right mouse button held does something, and the line shows. */
    var mouseLines by mutableStateOf<Boolean>(true)
    var mouseTrail by mutableStateOf<Boolean>(true)
    /** Notes that hang on parts of a page show there. */
    var notesOnPages by mutableStateOf<Boolean>(true)
    /** Folders in a list say how big they are. Off at first, since it goes through everything inside them. */
    var folderSizes by mutableStateOf<Boolean>(false)
    /** The picture or video behind a folder of the files panel, by its address. */
    var folderBacks by mutableStateOf<Map<String, FolderBack>>(emptyMap())
    /** Sites where ad and tracker blocking is turned off. */
    var adAllowSites by mutableStateOf<List<String>>(emptyList())
    /** Columns picked by pinching, per panel. */
    var gridCols by mutableStateOf<Map<String, Int>>(emptyMap())
    var pickerSizes by mutableStateOf<Boolean>(false)
    var videoPeek by mutableStateOf<Boolean>(false)
    /** Normal tabs get every secure-tab protection too, but keep their history, logins and storage. */
    var protectAllTabs by mutableStateOf<Boolean>(false)
    /** Stops new windows that open when you tap plain page content and go to another site. */
    var strictPopups by mutableStateOf<Boolean>(true)
    /** New bookmarks go into the folder you last put one in. */
    var bookmarkLastFolder by mutableStateOf<Boolean>(false)
    var lastBookmarkFolder by mutableStateOf<String>("")
    /** How the home background photo is zoomed and moved: scale and offset as parts of the screen. */
    var homeBgScale by mutableStateOf<Double>(1.0)
    var homeBgX by mutableStateOf<Double>(0.0)
    var homeBgY by mutableStateOf<Double>(0.0)
    /** Holding a link, picture or video opens a small floating menu where you pressed. */
    var floatingHoldMenu by mutableStateOf<Boolean>(false)
    /** The bookmark bar under the address bar: "always", "tablet" or "off". */
    var bookmarkBar by mutableStateOf<String>("tablet")
    var locationName by mutableStateOf<String>("London")
    /** The theme in use, in its light and its dark version. */
    var lightLook by mutableStateOf<LookSide>(LookSide())
    var darkLook by mutableStateOf<LookSide>(LookSide())
    /** Themes the person saved. */
    var savedLooks by mutableStateOf<List<ThemeLook>>(emptyList())
    /** On tablets, panels open as a pane on the right instead of a sheet from the bottom. */
    var sidePanels by mutableStateOf<Boolean>(true)
    /** Developer tools for pages: Inspect in the menus, and a panel beside the page. Off unless asked for. */
    var devTools by mutableStateOf<Boolean>(false)

    // Translating held text.
    /** What holding text does: "button" or "auto". */
    var translateHold by mutableStateOf("button")
    /** How much of the text to start with: "picked", "sentence" or "paragraph". */
    var translateStart by mutableStateOf("picked")
    /** "card" floats by the text, "panel" opens at the side or bottom. */
    var translateOpen by mutableStateOf("card")
    var translateFrom by mutableStateOf("auto")
    /** Empty follows the phone's language. */
    var translateTo by mutableStateOf("")
    /** Used when text is already in [translateTo]; empty for none. */
    var translateSecond by mutableStateOf("en")
    /** "google", "memory" (MyMemory) or "libre" (your own LibreTranslate). */
    var translateBy by mutableStateOf("google")
    var translateServer by mutableStateOf("")
    var translateKey by mutableStateOf("")
    var translateSize by mutableStateOf("normal")
    /** The last languages picked, newest first. */
    var translateRecent by mutableStateOf("")
    var translateOn by mutableStateOf(true)
    var translateBackup by mutableStateOf(true)
    var translateOriginal by mutableStateOf(true)
    var translateMeanings by mutableStateOf(true)
    var translateSound by mutableStateOf(true)
    var translateSpeak by mutableStateOf(true)
    var translateRemember by mutableStateOf(true)
    var translateSecure by mutableStateOf(true)
    /** Where the developer tools sit: "auto", "right" or "bottom". */
    var devDock by mutableStateOf<String>("auto")
    /** How much of the pane they take, in percent. */
    var devShare by mutableStateOf<Int>(50)
    /** The developer tools' console and network lists carry on when a new page opens. */
    var devKeep by mutableStateOf<Boolean>(false)
    /** On tablets, all tabs open as a board with every pane side by side and a search box. */
    var tabletSwitcher by mutableStateOf<Boolean>(true)
    /** That board shows tabs as lines instead of cards. */
    var switcherList by mutableStateOf<Boolean>(false)
    /** Every setting says what it does, instead of only while it's held. */
    var readerPaper by mutableStateOf<String>("auto")
    var readerFont by mutableStateOf<String>("serif")
    var readerSize by mutableStateOf<Int>(100)
    var readerWidth by mutableStateOf<String>("normal")
    var readerSpacing by mutableStateOf<String>("normal")
    /** The whole app asks for the phone's screen lock when it opens. */
    var lockApp by mutableStateOf<Boolean>(false)
    /** Secure tabs are covered until the phone's screen lock is given. */
    var lockSecure by mutableStateOf<Boolean>(false)
    /** Seconds you can be away before it locks again. */
    var lockAfter by mutableStateOf<Int>(60)
    /** When screenshots and the recent apps picture are blocked: off, secure (a secure tab shows) or always. */
    var hideScreen by mutableStateOf<String>("secure")
    var showHelp by mutableStateOf<Boolean>(false)
    /** The small live pictures beside each settings page's name. */
    var showBadges by mutableStateOf<Boolean>(true)
    /** The right pane's width in dp, as last dragged. */
    var sidePanelWidth by mutableStateOf<Int>(SIDE_PANEL_WIDTH)
    /** The width of the files pinned beside the page. 0 is the same as [sidePanelWidth]. */
    var dockWidth by mutableStateOf<Int>(0)
    /** How sharp picture and video previews are: "light", "balanced" or "sharp". */
    var thumbQuality by mutableStateOf<String>("balanced")
    /** The setup guide has been seen (or skipped). */
    var onboarded by mutableStateOf<Boolean>(false)

    fun look(dark: Boolean) = if (dark) darkLook else lightLook

    /** Whether the app is dark right now, for code outside the screens. */
    val darkNow: Boolean
        get() = when (themeMode) {
            1 -> false
            2 -> true
            else -> android.content.res.Resources.getSystem().configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES
        }

    /** Everything about how the app looks right now, as a theme. */
    fun currentLook(id: String = "", name: String = "") = ThemeLook(id, name, lightLook, darkLook)

    /** Puts a theme on. Light or dark stays as it was, since every theme has both. */
    fun applyLook(l: ThemeLook) = update {
        lightLook = l.light
        darkLook = l.dark
    }

    /** One of the app's own accents, for light and dark. */
    fun pickAccent(index: Int) = update {
        lightLook = lightLook.copy(accent = index, primary = null, secondary = null)
        darkLook = darkLook.copy(accent = index, primary = null, secondary = null)
    }

    val searchTemplate: String
        get() = SearchEngines.all[searchEngine]?.second ?: SearchEngines.all.getValue("duckduckgo").second

    /** The language text is translated to. */
    val translateTarget: String get() = translateTo.ifEmpty { Languages.phone() }

    /** The encrypted DNS service picked for secure or normal tabs. */
    fun dnsFor(secure: Boolean): String = if (secure) dnsSecure else dns

    fun dnsCustomFor(secure: Boolean): String = if (secure) dnsSecureCustom else dnsCustom

    /** That service's address, or empty for the phone's own DNS. */
    fun dohUrl(secure: Boolean): String = dnsFor(secure).let { key ->
        if (key == "custom") dnsCustomFor(secure).trim() else DnsProviders.all[key]?.second.orEmpty()
    }

    val prefsMap: Map<String, Any?>
        get() = mapOf(
            "javaScript" to javaScript,
            "pullToRefresh" to pullToRefresh,
            "accentColor" to look(darkNow).colors.primary.toArgb(),
            "fingerprintAllTabs" to fingerprintAllTabs,
            "blockWebRtcSecure" to blockWebRtcSecure,
            "spoofLocationSecure" to spoofLocationSecure,
            "latitude" to latitude,
            "longitude" to longitude,
            "blockThirdPartyCookies" to blockThirdPartyCookies,
            "stripTrackingParams" to stripTrackingParams,
            "httpsOnlySecure" to httpsOnlySecure,
            "textZoom" to textZoom,
            "darkPages" to darkPages,
            "blockPopups" to blockPopups,
            "shrinkUploads" to shrinkUploads,
            "shrinkAlways" to shrinkAlways,
            "webpToJpg" to webpToJpg,
            "uploadQuality" to uploadQuality,
            "forceZoom" to forceZoom,
            "linksBehind" to linksBehind,
            "middleGlide" to (com.zr.securify.ui.Binds(binds).of(com.zr.securify.ui.Trigger(com.zr.securify.ui.By.MOUSE, com.zr.securify.ui.Trigger.MIDDLE)) == com.zr.securify.ui.Shortcut.GLIDE),
            "showNetErrors" to showNetErrors,
            "saveToPhone" to true,
            "downloadThreads" to downloadThreads,
            "downloadAsk" to downloadAsk,
            "kindFolders" to FileKind.folders(kindSort, kindPlaces),
            "videoDownload" to videoDownload,
            "videoButton" to videoButton,
            "videoButtonFullscreen" to videoButtonFullscreen,
            "videoControls" to videoControls,
            "adAllow" to adAllowSites,
            "videoFullOnly" to videoFullOnly,
            "playerOff" to playerOffSites,
            "videoPeek" to videoPeek,
            "protectAllTabs" to protectAllTabs,
            "strictPopups" to strictPopups,
            "devTools" to devTools,
            "translate" to if (translateOn) translateHold else "off",
            "translateSecure" to translateSecure,
        )

    /** The page menu's order, hidden items and names: the floating menu's or the panel's. */
    fun menuOrderOf(floating: Boolean) = if (floating) floatMenuOrder else menuOrder
    fun menuHiddenOf(floating: Boolean) = MenuHiding.read(if (floating) floatMenuHidden else menuHidden)
    fun menuLabelsOf(floating: Boolean) = if (floating) floatMenuLabels else menuLabels

    fun setMenuOrder(floating: Boolean, v: List<String>) = update { if (floating) floatMenuOrder = v else menuOrder = v }
    fun setMenuHidden(floating: Boolean, v: Set<String>) = MenuHiding.write(v).let { update { if (floating) floatMenuHidden = it else menuHidden = it } }
    fun setMenuLabels(floating: Boolean, v: Map<String, String>) = update { if (floating) floatMenuLabels = v else menuLabels = v }

    /** The network for normal or secure tabs: "direct", "tor", "socks" or "http". */
    fun networkFor(secure: Boolean): String = if (secure) networkSecure else networkMode

    /** Some tabs go through Tor. */
    val usesTor: Boolean get() = networkMode == "tor" || networkSecure == "tor"

    /** Some tabs go through your own proxy. */
    val usesProxy: Boolean get() = networkMode in setOf("socks", "http") || networkSecure in setOf("socks", "http")

    val networkMap: Map<String, Any?>
        get() = mapOf(
            "mode" to networkMode,
            "secureMode" to networkSecure,
            "doh" to dohUrl(false),
            "dohSecure" to dohUrl(true),
            "host" to proxyHost,
            "port" to proxyPort,
            "user" to proxyUser,
            "pass" to proxyPass,
            "blocklist" to blockTrackers,
            "perTab" to torPerTab,
        )

    fun load() {
        // Every read is type-safe: a value an older version saved with another
        // type is skipped and the default kept.
        sp.getInt("themeMode")?.let { themeMode = it }
        sp.getBool("pullToRefresh")?.let { pullToRefresh = it }
        sp.getString("searchEngine")?.let { searchEngine = it }
        homeBackground = sp.getString("homeBackground")
        sp.getDouble("homeDim")?.let { homeDim = it }
        sp.getBool("restoreTabs")?.let { restoreTabs = it }
        sp.getBool("lastTabCloses")?.let { lastTabCloses = it }
        sp.getBool("newTabsInBackground")?.let { newTabsInBackground = it }
        sp.getBool("tabStrip")?.let { tabStrip = it }
        sp.getBool("liveResize")?.let { liveResize = it }
        sp.getBool("fastPages")?.let { fastPages = it }
        // Holding the screen at its fastest rate all the time was the biggest drain on the
        // battery, so it starts off for everyone once; Android still speeds up while scrolling.
        if (sp.getBool("refreshAdaptive") == true) sp.getBool("highRefresh")?.let { highRefresh = it }
        else sp.edit { putBool("refreshAdaptive", true); putBool("highRefresh", false) }
        sp.getBool("bottomBar")?.let { bottomBar = it }
        sp.getBool("swipeTabs")?.let { swipeTabs = it }
        sp.getString("homeLayout")?.let { homeLayout = it }
        sp.getString("toolWidgets")?.let { toolWidgets = it }
        sp.getString("homeBgSlides")?.let { homeBgSlides = it }
        sp.getBool("homeBgSlidesOn")?.let { homeBgSlidesOn = it }
        sp.getBool("desktopSite")?.let { desktopSite = it }
        sp.getString("barWidgetLook")?.takeIf { it == "tab" || it == "pill" }?.let { barWidgetLook = it }
        sp.getBool("barWidgetLines")?.let { barWidgetLines = it }
        sp.getBool("hideStripInSplit")?.let { hideStripInSplit = it }
        sp.getBool("hideBarsOnScroll")?.let { hideBarsOnScroll = it }
        sp.getBool("stripTabsButton")?.let { stripTabsButton = it }
        sp.getString("homeLayoutWide")?.let { homeLayoutWide = it }
        sp.getBool("siteIcons")?.let { siteIcons = it }
        sp.getStringList("menuOrder")?.let { menuOrder = it }
        sp.getStringList("barButtons")?.let { barButtons = it }
        sp.getStringList("barLeft")?.let { barLeft = it }
        // The "Save from page" button joins the top bar once, for people who had their own buttons before it existed.
        if (sp.getBool("pageMediaAdded") != true && "pageMedia" !in barButtons + barLeft) {
            val at = barButtons.indexOf("reload").takeIf { it >= 0 }?.plus(1) ?: barButtons.size
            barButtons = barButtons.toMutableList().apply { add(at, "pageMedia") }
        }
        // It sits after reload (reset identity in secure tabs), moved once for builds that put it before.
        if (sp.getBool("pageMediaMoved") != true) {
            val r = barButtons.indexOf("reload")
            val m = barButtons.indexOf("pageMedia")
            if (r >= 0 && m >= 0 && m == r - 1) barButtons = barButtons.toMutableList().apply { removeAt(m); add(r, "pageMedia") }
        }
        // Reset identity used to live in the reload slot in secure tabs; it gets its own button, right after reload.
        if (sp.getBool("resetSplit") != true && "resetIdentity" !in barButtons + barLeft) {
            val r = barButtons.indexOf("reload")
            if (r >= 0) barButtons = barButtons.toMutableList().apply { add(r + 1, "resetIdentity") }
        }
        sp.getString("barLead")?.let { barLead = it }
        sp.getBool("mediaDot")?.let { mediaDot = it }
        sp.getStringList("menuHidden")?.let { menuHidden = it.toSet() }
        sp.getString("menuLabels")?.let { raw -> runCatching { val o = JSONObject(raw); menuLabels = o.keys().asSequence().associateWith { o.optString(it) } } }
        sp.getBool("menuHintSeen")?.let { menuHintSeen = it }
        sp.getString("downloadSort")?.let { downloadSort = it }
        sp.getBool("filesPinned")?.let { filesPinned = it }
        sp.getStringList("favFiles")?.let { favFiles = it }
        sp.getBool("downloadGrid")?.let { downloadGrid = it }
        sp.getBool("libraryGrid")?.let { libraryGrid = it }
        sp.getBool("searchSuggestions")?.let { searchSuggestions = it }
        sp.getString("suggestFirst")?.let { suggestFirst = it }
        sp.getBool("suggestPanes")?.let { suggestPanes = it }
        sp.getBool("torPerTab")?.let { torPerTab = it }
        sp.getBool("newTabsSecure")?.let { newTabsSecure = it }
        // "history" was also the key of the history list, so this setting moved.
        (sp.getBool("keepHistory") ?: sp.getBool("history"))?.let { history = it }
        sp.getString("networkMode")?.let { networkMode = it }
        sp.getString("networkSecure")?.let { networkSecure = it }
        sp.getString("dns")?.let { dns = it }
        sp.getString("dnsCustom")?.let { dnsCustom = it }
        // Both kinds of tab shared one choice before, so secure tabs start with that one.
        dnsSecure = sp.getString("dnsSecure") ?: dns
        dnsSecureCustom = sp.getString("dnsSecureCustom") ?: dnsCustom
        sp.getString("proxyHost")?.let { proxyHost = it }
        sp.getInt("proxyPort")?.let { proxyPort = it }
        sp.getString("proxyUser")?.let { proxyUser = it }
        sp.getString("proxyPass")?.let { proxyPass = it }
        sp.getInt("rotateMinutes")?.let { rotateMinutes = it }
        sp.getBool("blockTrackers")?.let { blockTrackers = it }
        sp.getString("blocklistUrl")?.let { blocklistUrl = it }
        sp.getBool("javaScript")?.let { javaScript = it }
        sp.getBool("blockThirdPartyCookies")?.let { blockThirdPartyCookies = it }
        sp.getBool("stripTrackingParams")?.let { stripTrackingParams = it }
        sp.getBool("blockPopups")?.let { blockPopups = it }
        sp.getBool("saveToPhone")?.let { saveToPhone = it }
        sp.getBool("shrinkUploads")?.let { shrinkUploads = it }
        sp.getBool("shrinkAlways")?.let { shrinkAlways = it }
        sp.getBool("webpToJpg")?.let { webpToJpg = it }
        sp.getInt("uploadQuality")?.let { uploadQuality = it }
        sp.getBool("linksBehind")?.let { linksBehind = it }
        sp.getBool("forceZoom")?.let { forceZoom = it }
        // Turned off once when it moved to Diagnostics.
        if (sp.getBool("netErrorsMoved") == true) sp.getBool("showNetErrors")?.let { showNetErrors = it }
        sp.getInt("downloadThreads")?.let { downloadThreads = it }
        sp.getBool("downloadAsk")?.let { downloadAsk = it }
        sp.getBool("nameAgain")?.let { nameAgain = it }
        sp.getString("lastName")?.let { lastName = it }
        sp.getString("filePanes")?.let { filePanes = it }
        sp.getBool("kindSort")?.let { kindSort = it }
        sp.getString("kindPlaces")?.let { raw -> runCatching { val o = JSONObject(raw); kindPlaces = o.keys().asSequence().associateWith { o.optString(it) } } }
        sp.getString("openWith")?.let { raw -> runCatching { val o = JSONObject(raw); openWith = o.keys().asSequence().associateWith { o.optString(it) } } }
        sp.getBool("darkPages")?.let { darkPages = it }
        sp.getInt("textZoom")?.let { textZoom = it }
        sp.getBool("fingerprintAllTabs")?.let { fingerprintAllTabs = it }
        sp.getBool("blockWebRtcSecure")?.let { blockWebRtcSecure = it }
        sp.getBool("spoofLocationSecure")?.let { spoofLocationSecure = it }
        sp.getBool("httpsOnlySecure")?.let { httpsOnlySecure = it }
        sp.getDouble("latitude")?.let { latitude = it }
        sp.getDouble("longitude")?.let { longitude = it }
        sp.getString("locationName")?.let { locationName = it }
        sp.getBool("videoDownload")?.let { videoDownload = it }
        sp.getBool("videoButton")?.let { videoButton = it }
        sp.getBool("floatingMenu")?.let { floatingMenu = it }
        sp.getStringList("floatMenuOrder")?.let { floatMenuOrder = it }
        sp.getStringList("floatMenuHidden")?.let { floatMenuHidden = it.toSet() }
        sp.getString("floatMenuLabels")?.let { raw -> runCatching { val o = JSONObject(raw); floatMenuLabels = o.keys().asSequence().associateWith { o.optString(it) } } }
        sp.getBool("videoButtonFullscreen")?.let { videoButtonFullscreen = it }
        sp.getBool("videoControls")?.let { videoControls = it }
        sp.getBool("captionTabs2")?.let { captionTabs = it }
        sp.getStringList("adAllowSites")?.let { adAllowSites = it }
        sp.getBool("videoFullOnly")?.let { videoFullOnly = it }
        sp.getStringList("playerOffSites")?.let { playerOffSites = it }
        sp.getInt("captionNear")?.let { captionNear = it }
        sp.getString("binds")?.let { raw -> runCatching { val o = JSONObject(raw); binds = o.keys().asSequence().associateWith { o.optString(it) } } }
        sp.getBool("mouseLines")?.let { mouseLines = it }
        sp.getBool("mouseTrail")?.let { mouseTrail = it }
        sp.getBool("notesOnPages")?.let { notesOnPages = it }
        sp.getBool("folderSizes")?.let { folderSizes = it }
        sp.getString("folderBacks")?.let { folderBacks = FolderBack.decode(it) }
        sp.getString("gridCols")?.let { raw -> runCatching { val o = JSONObject(raw); gridCols = o.keys().asSequence().associateWith { o.optInt(it) } } }
        sp.getBool("pickerSizes")?.let { pickerSizes = it }
        sp.getBool("videoPeek")?.let { videoPeek = it }
        sp.getBool("protectAllTabs")?.let { protectAllTabs = it }
        sp.getBool("strictPopups")?.let { strictPopups = it }
        sp.getBool("bookmarkLastFolder")?.let { bookmarkLastFolder = it }
        sp.getString("lastBookmarkFolder")?.let { lastBookmarkFolder = it }
        sp.getDouble("homeBgScale")?.let { homeBgScale = it }
        sp.getDouble("homeBgX")?.let { homeBgX = it }
        sp.getDouble("homeBgY")?.let { homeBgY = it }
        sp.getBool("floatingHoldMenu")?.let { floatingHoldMenu = it }
        sp.getString("bookmarkBar")?.takeIf { it in setOf("always", "tablet", "off") }?.let { bookmarkBar = it }
        themeMode = themeMode.coerceIn(0, 2)
        fun side(key: String) = sp.getString(key)?.let { raw -> runCatching { LookSide.fromJson(JSONObject(raw)) }.getOrNull() }
        if (sp.contains("areaStyles") || sp.contains("accent")) {
            // Saved, or backed up, before themes had a light and a dark version.
            val own = sp.getStringList("accentOwn")?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 2 }
            val areas = sp.getString("areaStyles")?.let { raw -> runCatching { LookSide.decodeAreas(JSONObject(raw)) }.getOrNull() }.orEmpty()
            val one = LookSide(if (own == null) sp.getInt("accent") ?: 0 else 0, own?.get(0), own?.get(1), areas)
            val both = ThemeLook.ofOne(one, themeMode)
            lightLook = both.light
            darkLook = both.dark
        } else {
            side("lookLight")?.let { lightLook = it }
            side("lookDark")?.let { darkLook = it }
        }
        sp.getString("savedLooks")?.let { savedLooks = ThemeLook.decodeList(it) }
        sp.getBool("sidePanels")?.let { sidePanels = it }
        sp.getBool("devTools")?.let { devTools = it }
        sp.getString("translateHold")?.let { translateHold = it }
        sp.getString("translateStart")?.let { translateStart = it }
        sp.getString("translateOpen")?.let { translateOpen = it }
        sp.getString("translateFrom")?.let { translateFrom = it }
        sp.getString("translateTo")?.let { translateTo = it }
        sp.getString("translateSecond")?.let { translateSecond = it }
        sp.getString("translateBy")?.let { translateBy = it }
        sp.getString("translateServer")?.let { translateServer = it }
        sp.getString("translateKey")?.let { translateKey = it }
        sp.getString("translateSize")?.let { translateSize = it }
        sp.getString("translateRecent")?.let { translateRecent = it }
        sp.getBool("translateOn")?.let { translateOn = it }
        sp.getBool("translateBackup")?.let { translateBackup = it }
        sp.getBool("translateOriginal")?.let { translateOriginal = it }
        sp.getBool("translateMeanings")?.let { translateMeanings = it }
        sp.getBool("translateSound")?.let { translateSound = it }
        sp.getBool("translateSpeak")?.let { translateSpeak = it }
        sp.getBool("translateRemember")?.let { translateRemember = it }
        sp.getBool("translateSecure")?.let { translateSecure = it }
        sp.getString("devDock")?.takeIf { it in listOf("auto", "right", "bottom") }?.let { devDock = it }
        sp.getInt("devShare")?.let { devShare = it.coerceIn(20, 85) }
        sp.getBool("devKeep")?.let { devKeep = it }
        sp.getBool("tabletSwitcher")?.let { tabletSwitcher = it }
        sp.getBool("switcherList")?.let { switcherList = it }
        sp.getString("readerPaper")?.let { readerPaper = it }
        sp.getString("readerFont")?.let { readerFont = it }
        sp.getInt("readerSize")?.let { readerSize = it }
        sp.getString("readerWidth")?.let { readerWidth = it }
        sp.getString("readerSpacing")?.let { readerSpacing = it }
        sp.getBool("lockApp")?.let { lockApp = it }
        sp.getBool("lockSecure")?.let { lockSecure = it }
        sp.getInt("lockAfter")?.let { lockAfter = it }
        sp.getString("hideScreen")?.let { hideScreen = it }
        sp.getBool("showHelp")?.let { showHelp = it }
        sp.getBool("showBadges")?.let { showBadges = it }
        sp.getInt("sidePanelWidth")?.let { sidePanelWidth = it }
        sp.getInt("dockWidth")?.let { dockWidth = it }
        sp.getString("thumbQuality")?.takeIf { it in THUMB_QUALITIES }?.let { thumbQuality = it }
        // The guide is for new people: anyone with saved settings already knows their way around.
        onboarded = sp.getBool("onboarded") ?: sp.contains("themeMode")
    }

    /** Changes settings and saves them: `settings.update { javaScript = false }`. */
    fun update(change: Settings.() -> Unit) {
        change()
        save()
    }

    fun save() {
        sp.edit {
            putInt("themeMode", themeMode)
            putBool("pullToRefresh", pullToRefresh)
            putString("searchEngine", searchEngine)
            homeBackground.let { if (it == null) remove("homeBackground") else putString("homeBackground", it) }
            putDouble("homeDim", homeDim)
            putBool("restoreTabs", restoreTabs)
            putBool("lastTabCloses", lastTabCloses)
            putBool("newTabsInBackground", newTabsInBackground)
            putBool("tabStrip", tabStrip)
            putBool("liveResize", liveResize)
            putBool("fastPages", fastPages)
            putBool("highRefresh", highRefresh)
            putBool("bottomBar", bottomBar)
            putBool("swipeTabs", swipeTabs)
            putString("homeLayout", homeLayout)
            putString("toolWidgets", toolWidgets)
            putString("homeBgSlides", homeBgSlides)
            putBool("homeBgSlidesOn", homeBgSlidesOn)
            putBool("desktopSite", desktopSite)
            putString("barWidgetLook", barWidgetLook)
            putBool("barWidgetLines", barWidgetLines)
            putBool("hideStripInSplit", hideStripInSplit)
            putBool("hideBarsOnScroll", hideBarsOnScroll)
            putBool("stripTabsButton", stripTabsButton)
            putString("homeLayoutWide", homeLayoutWide)
            putBool("siteIcons", siteIcons)
            putStringList("menuOrder", menuOrder)
            putStringList("barButtons", barButtons)
            putStringList("barLeft", barLeft)
            putBool("pageMediaAdded", true)
            putBool("pageMediaMoved", true)
            putBool("resetSplit", true)
            putString("barLead", barLead)
            putBool("mediaDot", mediaDot)
            putStringList("menuHidden", menuHidden.toList())
            putString("menuLabels", JSONObject(menuLabels).toString())
            putBool("menuHintSeen", menuHintSeen)
            putString("downloadSort", downloadSort)
            putBool("filesPinned", filesPinned)
            putStringList("favFiles", favFiles)
            putBool("downloadGrid", downloadGrid)
            putBool("libraryGrid", libraryGrid)
            putBool("searchSuggestions", searchSuggestions)
            putString("suggestFirst", suggestFirst)
            putBool("suggestPanes", suggestPanes)
            putBool("torPerTab", torPerTab)
            putBool("newTabsSecure", newTabsSecure)
            putBool("keepHistory", history)
            putString("networkMode", networkMode)
            putString("networkSecure", networkSecure)
            putString("dns", dns)
            putString("dnsCustom", dnsCustom)
            putString("dnsSecure", dnsSecure)
            putString("dnsSecureCustom", dnsSecureCustom)
            putString("proxyHost", proxyHost)
            putInt("proxyPort", proxyPort)
            putString("proxyUser", proxyUser)
            putString("proxyPass", proxyPass)
            putInt("rotateMinutes", rotateMinutes)
            putBool("blockTrackers", blockTrackers)
            putString("blocklistUrl", blocklistUrl)
            putBool("javaScript", javaScript)
            putBool("blockThirdPartyCookies", blockThirdPartyCookies)
            putBool("stripTrackingParams", stripTrackingParams)
            putBool("blockPopups", blockPopups)
            putBool("saveToPhone", saveToPhone)
            putBool("shrinkUploads", shrinkUploads)
            putBool("shrinkAlways", shrinkAlways)
            putBool("webpToJpg", webpToJpg)
            putInt("uploadQuality", uploadQuality)
            putBool("linksBehind", linksBehind)
            putBool("forceZoom", forceZoom)
            putBool("showNetErrors", showNetErrors)
            putBool("netErrorsMoved", true)
            putInt("downloadThreads", downloadThreads)
            putBool("downloadAsk", downloadAsk)
            putBool("nameAgain", nameAgain)
            putString("lastName", lastName)
            putString("filePanes", filePanes)
            putBool("kindSort", kindSort)
            putString("kindPlaces", JSONObject(kindPlaces).toString())
            putString("openWith", JSONObject(openWith).toString())
            putBool("darkPages", darkPages)
            putInt("textZoom", textZoom)
            putBool("fingerprintAllTabs", fingerprintAllTabs)
            putBool("blockWebRtcSecure", blockWebRtcSecure)
            putBool("spoofLocationSecure", spoofLocationSecure)
            putBool("httpsOnlySecure", httpsOnlySecure)
            putDouble("latitude", latitude)
            putDouble("longitude", longitude)
            putString("locationName", locationName)
            putBool("videoDownload", videoDownload)
            putBool("videoButton", videoButton)
            putBool("floatingMenu", floatingMenu)
            putStringList("floatMenuOrder", floatMenuOrder)
            putStringList("floatMenuHidden", floatMenuHidden.toList())
            putString("floatMenuLabels", JSONObject(floatMenuLabels).toString())
            putBool("videoButtonFullscreen", videoButtonFullscreen)
            putBool("videoControls", videoControls)
            putBool("captionTabs2", captionTabs)
            putStringList("adAllowSites", adAllowSites)
            putBool("videoFullOnly", videoFullOnly)
            putStringList("playerOffSites", playerOffSites)
            putInt("captionNear", captionNear)
            putString("binds", JSONObject(binds).toString())
            putBool("mouseLines", mouseLines)
            putBool("mouseTrail", mouseTrail)
            putBool("notesOnPages", notesOnPages)
            putBool("folderSizes", folderSizes)
            putString("folderBacks", FolderBack.encode(folderBacks))
            putString("gridCols", JSONObject(gridCols).toString())
            putBool("pickerSizes", pickerSizes)
            putBool("videoPeek", videoPeek)
            putBool("protectAllTabs", protectAllTabs)
            putBool("strictPopups", strictPopups)
            putBool("bookmarkLastFolder", bookmarkLastFolder)
            putString("lastBookmarkFolder", lastBookmarkFolder)
            putDouble("homeBgScale", homeBgScale)
            putDouble("homeBgX", homeBgX)
            putDouble("homeBgY", homeBgY)
            putBool("floatingHoldMenu", floatingHoldMenu)
            putString("bookmarkBar", bookmarkBar)
            putString("lookLight", lightLook.toJson().toString())
            putString("lookDark", darkLook.toJson().toString())
            for (old in listOf("accent", "accentOwn", "areaStyles")) remove(old)
            putString("savedLooks", ThemeLook.encodeList(savedLooks))
            putBool("sidePanels", sidePanels)
            putBool("devTools", devTools)
            putString("translateHold", translateHold)
            putString("translateStart", translateStart)
            putString("translateOpen", translateOpen)
            putString("translateFrom", translateFrom)
            putString("translateTo", translateTo)
            putString("translateSecond", translateSecond)
            putString("translateBy", translateBy)
            putString("translateServer", translateServer)
            putString("translateKey", translateKey)
            putString("translateSize", translateSize)
            putString("translateRecent", translateRecent)
            putBool("translateOn", translateOn)
            putBool("translateBackup", translateBackup)
            putBool("translateOriginal", translateOriginal)
            putBool("translateMeanings", translateMeanings)
            putBool("translateSound", translateSound)
            putBool("translateSpeak", translateSpeak)
            putBool("translateRemember", translateRemember)
            putBool("translateSecure", translateSecure)
            putString("devDock", devDock)
            putInt("devShare", devShare)
            putBool("devKeep", devKeep)
            putBool("tabletSwitcher", tabletSwitcher)
            putBool("switcherList", switcherList)
            putString("readerPaper", readerPaper)
            putString("readerFont", readerFont)
            putInt("readerSize", readerSize)
            putString("readerWidth", readerWidth)
            putString("readerSpacing", readerSpacing)
            putBool("lockApp", lockApp)
            putBool("lockSecure", lockSecure)
            putInt("lockAfter", lockAfter)
            putString("hideScreen", hideScreen)
            putBool("showHelp", showHelp)
            putBool("showBadges", showBadges)
            putInt("sidePanelWidth", sidePanelWidth)
            putInt("dockWidth", dockWidth)
            putString("thumbQuality", thumbQuality)
            putBool("onboarded", onboarded)
        }
    }
}

/** The right pane's width before anyone drags it, in dp. */
const val SIDE_PANEL_WIDTH = 440

val THUMB_QUALITIES = listOf("light", "balanced", "sharp")

/** Cities you can pretend to be in when a secure tab's site asks for your location. */
object Places {
    val all = listOf(
        Triple("London", 51.5072, -0.1276),
        Triple("New York", 40.7128, -74.0060),
        Triple("Frankfurt", 50.1109, 8.6821),
        Triple("Amsterdam", 52.3676, 4.9041),
        Triple("Tokyo", 35.6762, 139.6503),
        Triple("Singapore", 1.3521, 103.8198),
        Triple("Sydney", -33.8688, 151.2093),
        Triple("Sao Paulo", -23.5558, -46.6396),
        Triple("Toronto", 43.6532, -79.3832),
    )

    /** Each place's country, for its flag. */
    private val countries = mapOf(
        "London" to "GB", "New York" to "US", "Frankfurt" to "DE", "Amsterdam" to "NL", "Tokyo" to "JP",
        "Singapore" to "SG", "Sydney" to "AU", "Sao Paulo" to "BR", "Toronto" to "CA",
    )

    fun country(place: String): String? = countries[place]
}
