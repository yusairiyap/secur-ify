package com.zr.securify.ui

import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.ViewSidebar
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.slideInVertically
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import com.zr.securify.data.Ink
import com.zr.securify.data.ThemeArea
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.GppBad
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CallToAction
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.PhotoSizeSelectLarge
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Https
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VerticalSplit
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material.icons.outlined.WebAssetOff
import androidx.compose.material.icons.rounded.AltRoute
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Javascript
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import com.zr.securify.web.Features
import androidx.compose.material.icons.rounded.SpaceDashboard
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material.icons.rounded.TabUnselected
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Web
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zr.securify.core.Accents
import com.zr.securify.core.App
import com.zr.securify.core.Diagnostics
import com.zr.securify.core.DnsProviders
import com.zr.securify.core.SearchEngines
import com.zr.securify.core.UrlUtil
import com.zr.securify.core.isTablet
import com.zr.securify.data.Places
import com.zr.securify.data.Settings
import kotlinx.coroutines.launch
import java.util.Locale

enum class SettingsPage { LOOK, LAYOUT, WIDGETS, TABS, PAGES, DOWNLOADS, SECURITY, NETWORK, SPEED, BACKUP, DIAGNOSTICS }

private class Look(val title: String, val icon: ImageVector, val color: Color)

@Composable
private fun lookOf(p: SettingsPage): Look {
    val c = App.colors
    return when (p) {
        SettingsPage.NETWORK -> Look("Network", Icons.Rounded.Public, c.primary)
        SettingsPage.SECURITY -> Look("Security", Icons.Rounded.Shield, c.secondary)
        SettingsPage.PAGES -> Look("Browsing", Icons.Rounded.Web, c.tone(1))
        SettingsPage.LOOK -> Look("Appearance", Icons.Rounded.Palette, c.tone(2))
        SettingsPage.LAYOUT -> Look("Layout", Icons.Rounded.SpaceDashboard, c.tone(3))
        SettingsPage.WIDGETS -> Look("Widgets", Icons.Rounded.Widgets, c.tone(9))
        SettingsPage.SPEED -> Look("Performance", Icons.Rounded.Speed, c.tone(4))
        SettingsPage.TABS -> Look("Tabs", Icons.Rounded.Tab, c.tone(5))
        SettingsPage.DOWNLOADS -> Look("Downloads", Icons.Rounded.Download, c.tone(6))
        SettingsPage.BACKUP -> Look("Backup", Icons.Rounded.CloudSync, c.tone(8))
        SettingsPage.DIAGNOSTICS -> Look("Diagnostics", Icons.Rounded.BugReport, c.tone(7))
    }
}

/** The one or two words under a category that say how it's set. */
private fun summary(p: SettingsPage, s: Settings, app: AppState): String = when (p) {
    SettingsPage.NETWORK -> when {
        s.usesTor -> if (app.model.torReady) "Tor connected" else "Tor"
        s.usesProxy -> "Proxy"
        else -> "Direct"
    }
    SettingsPage.SECURITY -> if (s.blockTrackers) "Ads blocked" else "Ads allowed"
    SettingsPage.PAGES -> UrlUtil.engineName(s.searchEngine)
    SettingsPage.LOOK -> when (s.themeMode) { 1 -> "Light"; 2 -> "Dark"; else -> "Automatic" }
    SettingsPage.LAYOUT -> if (s.bottomBar && !app.wideScreen()) "Bottom bar" else "Top bar"
    SettingsPage.WIDGETS -> when (val n = app.toolWidgets.size) { 0 -> "None yet"; 1 -> "1 in use"; else -> "$n in use" }
    SettingsPage.SPEED -> if (s.highRefresh) "Fastest" else "Balanced"
    SettingsPage.TABS -> if (s.restoreTabs) "Reopen on start" else "Fresh start"
    SettingsPage.DOWNLOADS -> "${s.downloadThreads} at once"
    SettingsPage.BACKUP -> when {
        app.google.account == null -> "Not signed in"
        app.google.lastBackup > 0 -> backupTime(app.google.lastBackup)
        else -> "Ready"
    }
    SettingsPage.DIAGNOSTICS -> when (val n = Diagnostics.errorCount) {
        0 -> if (Diagnostics.enabled) "All good" else "Off"
        1 -> "1 error"
        else -> "$n errors"
    }
}

private fun AppState.wideScreen() = activity.resources.configuration.smallestScreenWidthDp >= 600

/** What the settings home can open: a category, or the privacy guide. */
private const val ABOUT = "about"

@Composable
private fun PageFor(target: Any, onBack: (() -> Unit)?) {
    when (target) {
        SettingsPage.DIAGNOSTICS -> DiagnosticsPage(onBack)
        is SettingsPage -> SettingsPageScreen(target, onBack)
        else -> AboutPage(onBack)
    }
}

/** A plain top bar: back arrow (when there is somewhere to go back to) and a title. */
@Composable
fun ScreenTopBar(title: String, onBack: (() -> Unit)?, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).height(64.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
        } else Spacer(Modifier.width(16.dp))
        Text(
            title, Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.titleLarge,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

/**
 * The settings home: a grid of categories on a phone. On a wide screen a list stays
 * on the left and the chosen category opens beside it.
 */
@Composable
fun OverlayScope.SettingsScreen() {
    val app = LocalApp.current
    var open by remember { mutableStateOf<Any>(SettingsPage.entries.first()) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val twoPane = maxWidth >= 720.dp
        if (!twoPane) {
            Column(Modifier.fillMaxSize()) {
                ScreenTopBar("Settings", { close() })
                SettingsGrid { target ->
                    app.ui.launch { app.ui.screen<Unit>(area = ThemeArea.SETTINGS) { PageFor(target) { close() } } }
                }
            }
        } else {
            val listWidth = (maxWidth * 0.34f).coerceIn(280.dp, 360.dp)
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.width(listWidth).fillMaxHeight()) {
                    ScreenTopBar("Settings", { close() })
                    SettingsList(open) { open = it }
                }
                AnimatedContent(
                    open,
                    Modifier.weight(1f).fillMaxHeight(),
                    transitionSpec = {
                        (fadeIn(Motion.fade()) + slideInVertically(Motion.move()) { it / 24 }) togetherWith fadeOut(tween(120))
                    },
                    label = "page",
                ) { target -> PageFor(target, null) }
            }
        }
    }
}

/** The app's name and version; opens the About page. */
@Composable
private fun AboutCard(selected: Boolean, small: Boolean, onTap: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
            .background(if (selected) cs.primary.copy(alpha = 0.3f) else cs.primaryContainer)
            .clickable(onClick = onTap).padding(if (small) 14.dp else 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BrandMark(if (small) 44.dp else 56.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text("secur-ify", style = MaterialTheme.typography.titleLarge, color = cs.onPrimaryContainer)
            Text(
                "Build ${com.zr.securify.BuildConfig.BUILD_NUMBER}",
                style = MaterialTheme.typography.bodySmall, color = cs.onPrimaryContainer.copy(alpha = 0.75f),
            )
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = cs.onPrimaryContainer)
    }
}

@Composable
private fun HoldHint() {
    Text(
        "Hold any setting to see what it does",
        Modifier.fillMaxWidth().padding(16.dp),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
    )
}

/** A phone's settings home: big tiles, two in a row. */
@Composable
private fun SettingsGrid(onOpen: (Any) -> Unit) {
    val app = LocalApp.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AboutCard(false, small = false) { onOpen(ABOUT) }
        val pages = SettingsPage.entries
        for (pair in (pages + null).chunked(2)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (page in pair) {
                    if (page == null) {
                        CategoryCard(Look("Setup guide", Icons.Rounded.AutoAwesome, App.colors.tone(10)), "Run again", Modifier.weight(1f)) { app.openSetupGuide() }
                    } else CategoryCard(lookOf(page), summary(page, app.settings, app), Modifier.weight(1f)) { onOpen(page) }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        HoldHint()
        Spacer(Modifier.navigationBarsPadding())
    }
}

/** Presses in a little and squares up under the finger. */
@Composable
private fun CategoryCard(look: Look, summary: String, modifier: Modifier, onTap: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val corner by animateDpAsState(if (pressed) 16.dp else 28.dp, Motion.lively(), label = "corner")
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, Motion.lively(), label = "press")
    Column(
        modifier.graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(corner.coerceIn(0.dp, 40.dp))).background(App.colors.pill)
            .clickable(touch, androidx.compose.material3.ripple(), onClick = onTap).padding(16.dp),
    ) {
        CategoryIcon(look, 48.dp)
        Spacer(Modifier.height(18.dp))
        Text(look.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CategoryIcon(look: Look, size: androidx.compose.ui.unit.Dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.36f)).background(look.color),
        contentAlignment = Alignment.Center,
    ) {
        Icon(look.icon, null, Modifier.size(size * 0.52f), tint = Color(Ink.on(look.color.toArgb())))
    }
}

/** A wide screen's settings home, beside the open page. */
@Composable
private fun SettingsList(selected: Any?, onOpen: (Any) -> Unit) {
    val app = LocalApp.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        AboutCard(selected == ABOUT, small = true) { onOpen(ABOUT) }
        Spacer(Modifier.height(6.dp))
        for (page in SettingsPage.entries) CategoryRow(lookOf(page), selected == page) { onOpen(page) }
        CategoryRow(Look("Setup guide", Icons.Rounded.AutoAwesome, App.colors.tone(10)), false) { app.openSetupGuide() }
        HoldHint()
        Spacer(Modifier.navigationBarsPadding())
    }
}

@Composable
private fun CategoryRow(look: Look, selected: Boolean, onTap: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) cs.secondaryContainer else Color.Transparent, label = "sel")
    val corner by animateDpAsState(if (selected) 28.dp else 16.dp, Motion.lively(), label = "corner")
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(corner.coerceIn(0.dp, 40.dp))).background(bg)
            .clickable(onClick = onTap).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryIcon(look, 40.dp)
        Spacer(Modifier.width(14.dp))
        Text(
            look.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) cs.onSecondaryContainer else cs.onSurface,
        )
    }
}

/** One settings category. */
@Composable
fun SettingsPageScreen(page: SettingsPage, onBack: (() -> Unit)?) {
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(lookOf(page).title, onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            PageGroups(page)
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

@Composable
private fun PageGroups(page: SettingsPage) {
    val app = LocalApp.current
    val s = app.settings
    val model = app.model
    val ui = app.ui
    val tablet = isTablet()
    val cs = MaterialTheme.colorScheme

    fun prefs(change: Settings.() -> Unit) {
        s.update(change)
        model.applyPrefs()
    }

    fun network(change: Settings.() -> Unit) {
        s.update(change)
        model.applyNetwork()
    }

    when (page) {
        SettingsPage.NETWORK -> SettingsGroup("Connection") {
            for (secureKind in listOf(false, true)) {
                val current = s.networkFor(secureKind)
                SettingRow(
                    if (secureKind) Icons.Outlined.Shield else Icons.Rounded.Public,
                    if (secureKind) "Secure tabs" else "Normal tabs",
                    on = current != "direct",
                    help = when (current) {
                        "tor" -> if (secureKind) "Each secure tab gets its own Tor route, so sites see a different address in each."
                        else "Each site gets its own Tor route. Slower, and some sites ask you to prove you're human."
                        "socks" -> "Everything goes through your SOCKS5 proxy, site names too."
                        "http" -> "Everything goes through your HTTP proxy."
                        else -> "Sites see your own address."
                    },
                    below = {
                        Spacer(Modifier.height(10.dp))
                        Segments(
                            listOf("direct" to "Direct", "tor" to "Tor", "socks" to "SOCKS5", "http" to "HTTP"), current,
                        ) { v -> network { if (secureKind) networkSecure = v else networkMode = v } }
                    },
                )
            }
            if (!Features.multiProfile && s.networkMode != s.networkSecure) {
                SettingsTile { Text("Every tab uses the safer of the two on this phone", style = MaterialTheme.typography.bodyMedium, color = cs.error) }
            }
            if (s.usesTor) {
                SettingRow(
                    if (model.torReady) Icons.Rounded.CheckCircle else Icons.Rounded.Sync,
                    when (model.torStatus) {
                        "on" -> "Tor connected"
                        "failed" -> "Tor couldn't connect"
                        "starting" -> "Connecting to Tor"
                        else -> "Tor is off"
                    },
                    value = if (model.torStatus == "starting") "${model.torProgress}%" else null,
                    on = model.torReady,
                    below = if (model.torStatus != "starting") null else ({
                        WavyProgress(model.torProgress / 100f, Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp))
                    }),
                    trailing = if (!model.torReady) null else ({
                        androidx.compose.material3.FilledTonalButton({
                            model.newIdentity()
                            ui.toast("New addresses ready")
                        }) { Text("New IPs") }
                    }),
                )
                SwitchRow(
                    Icons.Rounded.CallSplit, "New address for each secure tab",
                    "Every secure tab shows sites a different IP. Normal tabs share one per site",
                    s.torPerTab,
                ) { v -> network { torPerTab = v } }
                SettingRow(Icons.Rounded.Autorenew, "Change address every", on = s.rotateMinutes > 0, below = {
                    Spacer(Modifier.height(8.dp))
                    Segments(listOf(0 to "Off", 5 to "5 min", 10 to "10 min", 30 to "30 min"), s.rotateMinutes) { v ->
                        network { rotateMinutes = v }
                    }
                })
            }
            if (s.usesProxy) ProxyForm { network(it) }
            if (s.networkMode == "direct" || s.networkSecure == "direct") {
                SettingRow(Icons.Outlined.Dns, "Encrypted DNS", value = DnsProviders.all[s.dns]?.first ?: s.dns, onTap = {
                    ui.launch { app.pickDns { network(it) } }
                })
            }
        }
        SettingsPage.SECURITY -> {
            SettingsGroup("Blocking") {
                SwitchRow(
                    Icons.Rounded.Block, "Ads and trackers",
                    "The same filter lists as Brave and uBlock Origin, with their page fixes. Hides ad boxes on pages too", s.blockTrackers,
                ) { v -> network { blockTrackers = v } }
                if (s.blockTrackers) {
                    AdBlockRows()
                    AdFilterRow()
                    AdAllowRow()
                }
                SwitchRow(Icons.Outlined.WebAssetOff, "Pop-ups", "Windows a page opens on its own, and known pop-up ads", s.blockPopups) { v -> prefs { blockPopups = v } }
                if (s.blockPopups) {
                    SwitchRow(
                        Icons.Rounded.TouchApp, "Pop-ups from page taps",
                        "Tapping plain page content can't open another site in a new tab. Links and buttons still can", s.strictPopups,
                    ) { v -> prefs { strictPopups = v } }
                }
            }
            SettingsGroup("Every tab") {
                SwitchRow(Icons.Outlined.Cookie, "Block tracking cookies", "Cookies from other sites on the page you're on, used to follow you around", s.blockThirdPartyCookies) { v ->
                    prefs { blockThirdPartyCookies = v }
                }
                SwitchRow(Icons.Rounded.LinkOff, "Clean links", "Takes the tracking bits (utm_, fbclid, gclid) off links you open", s.stripTrackingParams) { v ->
                    prefs { stripTrackingParams = v }
                }
                SwitchRow(Icons.Rounded.Fingerprint, "Fingerprint shield", "Makes your phone harder to recognise in normal tabs. Secure tabs always have it", s.fingerprintAllTabs) { v ->
                    prefs { fingerprintAllTabs = v }
                }
            }
            SettingsGroup("Secure tabs") {
                SwitchRow(Icons.Outlined.Shield, "Start new tabs secure", null, s.newTabsSecure) { v -> s.update { newTabsSecure = v } }
                SwitchRow(
                    Icons.Outlined.VideocamOff, "Hide your real IP in calls",
                    "Turns off WebRTC, which can give away your address. Video calls won't work in secure tabs", s.blockWebRtcSecure,
                ) { v -> prefs { blockWebRtcSecure = v } }
                SwitchRow(Icons.Outlined.Place, "Fake location", "Sites that ask see a place you pick instead of yours", s.spoofLocationSecure) { v ->
                    prefs { spoofLocationSecure = v }
                }
                if (s.spoofLocationSecure) {
                    SettingRow(
                        Icons.Outlined.TravelExplore, "Pretend to be in", value = s.locationName,
                        onTap = { ui.launch { app.pickPlace { prefs(it) } } },
                    )
                }
                SwitchRow(Icons.Outlined.Https, "HTTPS only", "Upgrades plain http links", s.httpsOnlySecure) { v -> prefs { httpsOnlySecure = v } }
                SwitchRow(
                    Icons.Rounded.Shield, "Protect normal tabs too",
                    "Normal tabs also skip Safe Browsing lookups, block third-party cookies, turn off WebRTC, use the fake location and HTTPS only. They still keep their history, logins and site data. Applies to new tabs",
                    s.protectAllTabs,
                ) { v -> prefs { protectAllTabs = v } }
            }
            SettingsGroup("Advanced") { BlocklistRow() }
        }
        SettingsPage.PAGES -> {
            SettingsGroup("Search") {
                SettingRow(Icons.Rounded.Search, "Search engine", value = UrlUtil.engineName(s.searchEngine), onTap = { ui.launch { app.pickEngine() } })
                SwitchRow(
                    Icons.Rounded.AutoAwesome, "Suggestions as you type",
                    "Popular searches from your search engine. Never in secure tabs", s.searchSuggestions,
                ) { v -> s.update { searchSuggestions = v } }
            }
            SettingsGroup("Pages") {
                SwitchRow(Icons.Rounded.Refresh, "Pull down to refresh", "Pull down at the top of a page to reload it", s.pullToRefresh) { v ->
                    prefs { pullToRefresh = v }
                }
                SwitchRow(Icons.Outlined.ZoomIn, "Zoom any page", "Pinch to zoom on pages that block it", s.forceZoom) { v -> prefs { forceZoom = v } }
                SwitchRow(Icons.Rounded.Javascript, "JavaScript", "Most sites need it. Applies to new tabs", s.javaScript) { v -> prefs { javaScript = v } }
            }
            SwitchRow(Icons.Outlined.DarkMode, "Dark pages in dark mode", "Applies to new tabs", s.darkPages) { v -> prefs { darkPages = v } }
                SliderRow(
                    Icons.Rounded.FormatSize, "Text size", s.textZoom.toFloat(), 50f..200f, 14, show = { "${it.toInt()}%" },
                ) { v -> prefs { textZoom = v.toInt() } }
            }
            SettingsGroup("Videos") {
                SwitchRow(
                    Icons.Rounded.SmartDisplay, "Secur-ify player",
                    "Videos on pages get the app's player controls, with double tap to skip and snap picture",
                    s.videoControls,
                ) { v -> prefs { videoControls = v } }
                if (s.videoControls) {
                    SwitchRow(
                        Icons.Rounded.Movie, "Preview while seeking",
                        "Frames on the seek bar. Uses extra data, and works on plain video files only", s.videoPeek,
                    ) { v -> prefs { videoPeek = v } }
                }
            }
            SettingsGroup("Uploads") {
                SwitchRow(Icons.Outlined.PhotoSizeSelectLarge, "Offer smaller pictures", "The picker gets an Add smaller button that shrinks pictures before they go up", s.shrinkUploads) { v ->
                    prefs { shrinkUploads = v }
                }
                if (s.shrinkUploads) {
                    SliderRow(
                        Icons.Rounded.HighQuality, "Smaller picture quality", s.uploadQuality.toFloat(), 30f..95f, 12, show = { "${it.toInt()}%" },
                    ) { v -> prefs { uploadQuality = v.toInt() } }
                }
                SwitchRow(
                    Icons.Rounded.SdStorage, "File sizes in the picker",
                    "Shows each picture's size on its tile when a page asks for a photo", s.pickerSizes,
                ) { v -> s.update { pickerSizes = v } }
            }
        }
        SettingsPage.LOOK -> {
            StudioCard()
            LookCarousel()
            SettingsGroup("Light or dark") {
                SettingsTile { ModeCards(s.themeMode) { v -> s.update { themeMode = v } } }
            }
            SettingsGroup("Accent") {
                SettingsTile {
                    AccentPicker(if (s.accentOwn == null) s.accent else -1) { i -> prefs { accent = i; accentOwn = null } }
                }
            }
            SettingsGroup("Home page") {
                SettingRow(
                    Icons.Rounded.Wallpaper, "Background", value = if (s.homeBackground == null) "Plain" else "Photo",
                    onTap = { app.showBackgroundSheet() },
                )
                SwitchRow(
                    Icons.Rounded.Apps, "Site icons on shortcuts",
                    "Loads each shortcut's icon from its site, over your chosen connection", s.siteIcons,
                ) { v -> s.update { siteIcons = v } }
                SettingRow(
                    Icons.Outlined.DashboardCustomize, "Widgets",
                    help = "Hold an empty spot on the home page to move, resize and add widgets",
                    trailing = {
                        TextButton(onClick = { s.update { homeLayout = "" } }, enabled = s.homeLayout.isNotEmpty()) { Text("Reset") }
                    },
                )
            }
        }
        SettingsPage.LAYOUT -> {
            SettingsGroup("Bars") {
                if (!tablet) {
                    SwitchRow(
                        Icons.Outlined.CallToAction, "Bottom bar",
                        "Back, Home, New tab, your tabs and the menu sit at the bottom, in thumb reach", s.bottomBar,
                    ) { v -> s.update { bottomBar = v } }
                }
                SwitchRow(
                    Icons.Rounded.Swipe, "Swipe the address bar for tabs",
                    "Swipe left or right for the next tab, down to see them all", s.swipeTabs,
                ) { v -> s.update { swipeTabs = v } }
                SettingRow(
                    Icons.Rounded.Tune, "Top bar buttons", value = s.barButtons.count { BarButtons.byId(it) != null }.let { if (it == 0) "None" else "$it" },
                    onTap = { app.editTopBar() },
                )
                SettingRow(
                    Icons.Rounded.EditNote, "Menu order", help = "Tap the pencil in the menu to move, hide or rename items",
                    trailing = {
                        TextButton(
                            onClick = {
                                s.update { menuOrder = emptyList(); menuHidden = emptySet(); menuLabels = emptyMap(); floatMenuOrder = emptyList(); floatMenuHidden = emptySet(); floatMenuLabels = emptyMap() }
                                ui.toast("Menu reset")
                            },
                            enabled = s.menuOrder.isNotEmpty() || s.menuHidden.isNotEmpty() || s.menuLabels.isNotEmpty() ||
                                s.floatMenuOrder.isNotEmpty() || s.floatMenuHidden.isNotEmpty() || s.floatMenuLabels.isNotEmpty(),
                        ) { Text("Reset") }
                    },
                )
            }
            SettingsGroup("Panels and menus") {
                if (tablet) {
                    SwitchRow(
                        Icons.Rounded.ViewSidebar, "Open panels on the right",
                        "Downloads, bookmarks, history and menus open as a pane on the right instead of from the bottom. Drag its left edge to resize it",
                        s.sidePanels,
                    ) { v -> s.update { sidePanels = v } }
                }
                SwitchRow(
                    Icons.Rounded.MoreVert, "Floating page menu",
                    "The menu opens as a small list by the menu button instead of a panel at the bottom", s.floatingMenu,
                ) { v -> s.update { floatingMenu = v } }
                SwitchRow(
                    Icons.Rounded.TouchApp, "Floating hold menu",
                    "Holding a link, picture or video opens a small menu right where you pressed", s.floatingHoldMenu,
                ) { v -> s.update { floatingHoldMenu = v } }
            }
            SettingsGroup("Bookmarks") {
                SwitchRow(
                    Icons.Rounded.Folder, "Remember the last folder",
                    "New bookmarks go into the folder you used last", s.bookmarkLastFolder,
                ) { v -> s.update { bookmarkLastFolder = v } }
                SettingRow(Icons.Rounded.Bookmarks, "Bookmark bar", on = s.bookmarkBar != "off", below = {
                    Spacer(Modifier.height(8.dp))
                    Segments(listOf("always" to "Always", "tablet" to "Tablets", "off" to "Off"), s.bookmarkBar) { v -> s.update { bookmarkBar = v } }
                })
            }
            SettingsGroup("Tabs and panes") {
                if (tablet) {
                    SwitchRow(
                        Icons.Rounded.Tab, "Tab strip",
                        "Chrome-style tabs on tablets. Turn off to use the tab button instead", s.tabStrip,
                    ) { v -> s.update { tabStrip = v } }
                }
                if (android.os.Build.VERSION.SDK_INT >= 35) {
                    SwitchRow(
                        Icons.Rounded.Tab, "Tabs in the window's title bar",
                        "In a desktop window, tabs sit beside the window buttons, like Chrome. Drag an empty part of the bar to move the window",
                        s.captionTabs,
                    ) { v -> s.update { captionTabs = v } }
                }
                SwitchRow(
                    Icons.Rounded.UnfoldLess, "Hide bars while scrolling",
                    "The address bar and bottom bar slide away as you scroll down a page, and come back when you scroll up",
                    s.hideBarsOnScroll,
                ) { v -> s.update { hideBarsOnScroll = v }; if (!v) app.barsAway.clear() }
                if (tablet) {
                    SwitchRow(
                        Icons.Rounded.TabUnselected, "Hide tabs while split",
                        "With more than one pane on screen the tab strips go away, so pages get more room. Swipe down on the address bar for all tabs",
                        s.hideStripInSplit,
                    ) { v -> s.update { hideStripInSplit = v } }
                    SwitchRow(
                        Icons.Rounded.GridView, "All tabs button",
                        "Turn off if you open all tabs by swiping down on the address bar", s.stripTabsButton,
                    ) { v -> s.update { stripTabsButton = v } }
                }
            }
        }
        SettingsPage.SPEED -> {
            SettingsGroup("Motion") {
                SwitchRow(
                    Icons.Rounded.Bolt, "Fastest refresh rate",
                    "Keeps the screen at its top speed, like 120 Hz, even on a still page. Uses much more battery", s.highRefresh,
                ) { v -> s.update { highRefresh = v } }
                SwitchRow(
                    Icons.Outlined.VerticalSplit, "Resize panes live",
                    "Turn off for heavy pages: an outline shows while you drag, and the pages resize when you let go", s.liveResize,
                ) { v -> s.update { liveResize = v } }
            }
            SettingsGroup("Previews") {
                SettingRow(
                    Icons.Rounded.PhotoLibrary, "Picture and video previews",
                    help = "How sharp previews are in downloads and the file picker. Sharper ones use more memory and take a little longer",
                    below = {
                        Spacer(Modifier.height(10.dp))
                        Segments(listOf("light" to "Light", "balanced" to "Balanced", "sharp" to "Sharp"), s.thumbQuality) { v -> s.update { thumbQuality = v } }
                    },
                )
            }
        }
        SettingsPage.TABS -> SettingsGroup {
            SwitchRow(Icons.Rounded.Tab, "Open new tabs in the background", "A link opened in a new tab waits behind this one", s.newTabsInBackground) { v ->
                prefs { newTabsInBackground = v }
            }
            SwitchRow(Icons.Rounded.Close, "Last tab closes the app", "Off: a fresh tab opens instead", s.lastTabCloses) { v ->
                prefs { lastTabCloses = v }
            }
            SwitchRow(Icons.Rounded.Restore, "Reopen tabs on start", "Secure tabs are never reopened", s.restoreTabs) { v ->
                s.update { restoreTabs = v }
            }
            SwitchRow(Icons.Rounded.History, "Keep history", "Only for normal tabs. Secure tabs never keep any", s.history) { v -> s.update { history = v } }
        }
        SettingsPage.DOWNLOADS -> {
            SettingsGroup {
                SettingRow(
                    Icons.Rounded.Speed, "Parts at once",
                    help = "Big files come down in several parts at the same time when the site allows it. More is usually faster",
                    below = {
                        Spacer(Modifier.height(10.dp))
                        Segments(listOf(1 to "1", 2 to "2", 4 to "4", 8 to "8"), s.downloadThreads) { v -> prefs { downloadThreads = v } }
                    },
                )
                SettingRow(
                    Icons.Rounded.DownloadDone, "Saved in", value = "Download/secur-ify",
                    help = "Your gallery and file apps see everything you download there",
                )
            }
            SettingsGroup("Videos") {
                SwitchRow(
                    Icons.Rounded.VideoLibrary, "Save videos",
                    "Hold a video to save it in the quality you pick. Protected and YouTube videos can't be saved",
                    s.videoDownload,
                ) { v -> prefs { videoDownload = v } }
                if (s.videoDownload) {
                    SwitchRow(
                        Icons.Rounded.Download, "Download button on videos",
                        "A small round button on the top right of each video", s.videoButton,
                    ) { v -> prefs { videoButton = v } }
                    if (s.videoButton) {
                        SwitchRow(
                            Icons.Rounded.Fullscreen, "Button in full screen",
                            "Off hides it while a video fills the screen", s.videoButtonFullscreen,
                        ) { v -> prefs { videoButtonFullscreen = v } }
                    }
                }
            }
            SettingsGroup("Open files with") {
                if (s.openWith.isEmpty()) {
                    SettingRow(
                        Icons.Rounded.Apps, "No apps picked yet",
                        help = "When you open a file, pick an app and turn on Always",
                    )
                }
                for ((kind, target) in s.openWith) {
                    val pkg = target.substringBefore('/')
                    val label = remember(pkg) {
                        runCatching {
                            val pm = app.activity.packageManager
                            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                        }.getOrDefault(pkg)
                    }
                    SettingRow(
                        Icons.Rounded.Apps, fileKindLabel(kind), label,
                    ) {
                        IconButton({ s.update { openWith = openWith - kind } }) { Icon(Icons.Rounded.Close, "Stop using $label for these") }
                    }
                }
            }
        }
        SettingsPage.BACKUP -> BackupGroups()
        SettingsPage.WIDGETS -> WidgetGroups()
        SettingsPage.DIAGNOSTICS -> Unit
    }
}

/** A list of choices with a round mark on the current one. Returns the picked key. */
private suspend fun <K> AppState.pickFrom(title: String, entries: List<Pair<K, String>>, current: K?): K? = ui.dialog {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { close() },
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                for ((key, label) in entries) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { close(key) }.padding(vertical = 12.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (key == current) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked, null,
                            Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(label)
                    }
                }
            }
        },
        confirmButton = { TextButton({ close() }) { Text("Cancel") } },
    )
}

private suspend fun AppState.pickDns(save: (Settings.() -> Unit) -> Unit) {
    val key = pickFrom("Encrypted DNS", DnsProviders.all.map { it.key to it.value.first }, settings.dns) ?: return
    if (key == "custom") {
        val url = ui.prompt("DNS over HTTPS address", settings.dnsCustom, hint = "https://example.com/dns-query")?.trim() ?: return
        save { dns = "custom"; dnsCustom = url }
    } else save { dns = key }
}

private suspend fun AppState.pickPlace(save: (Settings.() -> Unit) -> Unit) {
    val options = Places.all.mapIndexed { i, p -> i to p.first } + (-1 to "Custom coordinates")
    val pick = pickFrom("Pretend to be in", options, null) ?: return
    if (pick == -1) {
        val text = ui.prompt("Latitude, longitude", "", hint = "3.139, 101.687") ?: return
        val parts = text.split(",").map { it.trim().toDoubleOrNull() }
        if (parts.size != 2 || parts.any { it == null }) return
        val lat = parts[0]!!
        val lon = parts[1]!!
        if (kotlin.math.abs(lat) > 90 || kotlin.math.abs(lon) > 180) return
        save { locationName = "Custom"; latitude = lat; longitude = lon }
        return
    }
    val p = Places.all[pick]
    save { locationName = p.first; latitude = p.second; longitude = p.third }
}

private suspend fun AppState.pickEngine() {
    val key = pickFrom("Search engine", SearchEngines.all.map { it.key to it.value.first }, settings.searchEngine) ?: return
    settings.update { searchEngine = key }
}

@Composable
private fun ProxyForm(onSave: (Settings.() -> Unit) -> Unit) {
    val app = LocalApp.current
    val s = app.settings
    val focus = LocalFocusManager.current
    var host by remember { mutableStateOf(s.proxyHost) }
    var port by remember { mutableStateOf(if (s.proxyPort == 0) "" else "${s.proxyPort}") }
    var user by remember { mutableStateOf(s.proxyUser) }
    var pass by remember { mutableStateOf(s.proxyPass) }
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(host, { host = it }, Modifier.weight(3f), label = { Text("Host") }, placeholder = { Text("127.0.0.1") }, singleLine = true)
            OutlinedTextField(
                port, { port = it.filter(Char::isDigit) }, Modifier.weight(1.4f), label = { Text("Port") },
                placeholder = { Text("9050") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(user, { user = it }, Modifier.weight(1f), label = { Text("User (optional)") }, singleLine = true)
            OutlinedTextField(
                pass, { pass = it }, Modifier.weight(1f), label = { Text("Password (optional)") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = {
                onSave {
                    proxyHost = host.trim()
                    proxyPort = port.trim().toIntOrNull() ?: 0
                    proxyUser = user
                    proxyPass = pass
                }
                focus.clearFocus()
                app.ui.toast("Proxy saved")
            },
            modifier = Modifier.align(Alignment.End),
        ) { Text("Save proxy") }
    }
}

/** How many ad filter rules are in use, when the lists were fetched, and a button to fetch them again. */
@Composable
private fun AdFilterRow() {
    val app = LocalApp.current
    var busy by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<Map<*, *>?>(null) }
    LaunchedEffect(busy) { if (!busy) info = runCatching { app.model.native.call("adFilterInfo") as? Map<*, *> }.getOrNull() }
    val rules = (info?.get("rules") as? Number)?.toInt() ?: 0
    val updated = (info?.get("updated") as? Number)?.toLong() ?: 0L
    SettingRow(
        Icons.Outlined.CloudDownload, "Update filter lists",
        if (rules == 0) "Tap to download" else "%,d rules · %s".format(rules,
            java.text.SimpleDateFormat("d MMM", Locale.getDefault()).format(java.util.Date(updated))),
        onTap = if (busy) null else ({
            app.ui.launch {
                busy = true
                try {
                    val n = (app.model.native.call("adFilterUpdate") as? Number)?.toInt() ?: 0
                    app.ui.toast("%,d rules ready".format(n))
                } catch (_: Exception) {
                    app.ui.toast("Couldn't update the lists")
                }
                busy = false
            }
        }),
        trailing = { if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) },
    )
}

/** Sites where ad and tracker blocking is off: see them, take one off, or add one. */
@Composable
private fun AdAllowRow() {
    val app = LocalApp.current
    val n = app.settings.adAllowSites.size
    SettingRow(
        Icons.Outlined.GppBad, "Allowed sites", value = if (n == 0) "None" else "$n",
        help = "Sites where ads are left alone. The Ad blocker button in the menu adds one",
        onTap = { app.ui.launch { app.ui.sheet<Unit> { AdAllowSheet() } } },
    )
}

@Composable
private fun OverlayScope.AdAllowSheet() {
    val app = LocalApp.current
    val s = app.settings
    val cs = MaterialTheme.colorScheme
    fun save(list: List<String>) {
        s.update { adAllowSites = list.distinct().sorted() }
        app.model.applyPrefs()
    }
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Text("Allowed sites", Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp), style = MaterialTheme.typography.titleLarge)
        for (site in s.adAllowSites) {
            SettingRow(Icons.Outlined.Public, site, trailing = {
                IconButton({ save(s.adAllowSites - site) }) { Icon(Icons.Outlined.DeleteOutline, "Remove $site") }
            })
        }
        SheetRow(Icons.Rounded.Add, "Add a site") {
            app.ui.launch {
                val typed = app.ui.prompt("Allow ads on", hint = "For example example.com")?.trim() ?: return@launch
                val site = adSiteOf(if (typed.contains("://")) typed else "https://$typed")
                if (site.isNotEmpty()) save(s.adAllowSites + site)
            }
        }
    }
}

@Composable
private fun BlocklistRow() {
    val app = LocalApp.current
    var busy by remember { mutableStateOf(false) }
    SettingRow(
        Icons.Outlined.CloudDownload, "Extra tracker list",
        help = "Most people don't need this. Adds a hosts list, such as StevenBlack's, kept on your phone",
        onTap = if (busy) null else ({
            app.ui.launch {
                val url = app.ui.prompt(
                    "Tracker list address", app.settings.blocklistUrl, hint = "A hosts file or an adblock domain list",
                )?.trim()
                if (url.isNullOrEmpty()) return@launch
                app.settings.update { blocklistUrl = url }
                busy = true
                try {
                    val count = (app.model.native.call("blocklistUpdate", mapOf("url" to url)) as? Number)?.toInt() ?: 0
                    app.ui.toast("%,d trackers added".format(count))
                } catch (_: Exception) {
                    app.ui.toast("Couldn't download the list")
                }
                busy = false
            }
        }),
        trailing = {
            if (busy) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            } else {
                IconButton({
                    app.ui.launch {
                        app.model.native.call("blocklistClear")
                        app.ui.toast("Extra list removed")
                    }
                }) { Icon(Icons.Outlined.DeleteOutline, "Remove downloaded list") }
            }
        },
    )
}

/** Round swatches, one per accent. The picked one squares up, and the app recolours at once. */
@Composable
fun AccentPicker(selected: Int, onPick: (Int) -> Unit) {
    val haptics = LocalHapticFeedback.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Accents.all.forEachIndexed { i, a ->
            val on = i == selected
            val corner by animateDpAsState(if (on) 14.dp else 24.dp, Motion.lively(), label = "corner")
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(corner.coerceIn(0.dp, 24.dp))).background(a.gradient)
                    .clickable(onClickLabel = a.name) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPick(i)
                    },
                contentAlignment = Alignment.Center,
            ) {
                PopVisible(on) { Icon(Icons.Rounded.Check, a.name, Modifier.size(24.dp), tint = Color.White) }
            }
        }
    }
}
