package com.zr.securify.ui

import androidx.compose.material.icons.rounded.FlipToBack
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.material.icons.rounded.Circle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.SpaceDashboard
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.BrightnessMedium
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.GppBad
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CallToAction
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.PhotoSizeSelectLarge
import androidx.compose.material.icons.outlined.ZoomIn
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
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Web
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.zr.securify.core.Omni
import androidx.compose.material.icons.rounded.SwapVert
import com.zr.securify.core.Accents
import com.zr.securify.core.App
import com.zr.securify.core.Diagnostics
import com.zr.securify.core.DnsProviders
import com.zr.securify.core.SearchEngines
import com.zr.securify.core.UrlUtil
import com.zr.securify.core.isTablet
import com.zr.securify.data.Languages
import com.zr.securify.data.Places
import com.zr.securify.data.Settings
import kotlinx.coroutines.launch
import java.util.Locale

enum class SettingsPage { LOOK, LAYOUT, WIDGETS, KEYS, EXTENSIONS, TABS, PAGES, TRANSLATE, DOWNLOADS, SECURITY, NETWORK, SPEED, BACKUP, DIAGNOSTICS }

private class Look(val title: String, val icon: ImageVector, val color: Color, val beta: Boolean = false)

@Composable
private fun lookOf(p: SettingsPage): Look {
    val c = App.colors
    return when (p) {
        SettingsPage.NETWORK -> Look("Network", Icons.Rounded.Public, c.tone(0))
        SettingsPage.SECURITY -> Look("Security", Icons.Rounded.Shield, c.tone(-2))
        SettingsPage.PAGES -> Look("Browsing", Icons.Rounded.Web, c.tone(1))
        SettingsPage.LOOK -> Look("Appearance", Icons.Rounded.Palette, c.tone(2))
        SettingsPage.LAYOUT -> Look("Layout", Icons.Rounded.SpaceDashboard, c.tone(3))
        SettingsPage.WIDGETS -> Look("Widgets", Icons.Rounded.Widgets, c.tone(9))
        SettingsPage.KEYS -> Look("Shortcuts", Icons.Rounded.Keyboard, c.tone(12))
        SettingsPage.EXTENSIONS -> Look("Extensions", Icons.Rounded.Extension, c.tone(11), beta = true)
        SettingsPage.TRANSLATE -> Look("Translate", Icons.Rounded.Translate, c.tone(10))
        SettingsPage.SPEED -> Look("Performance", Icons.Rounded.Speed, c.tone(4))
        SettingsPage.TABS -> Look("Tabs", Icons.Rounded.Tab, c.tone(5))
        SettingsPage.DOWNLOADS -> Look("Downloads", Icons.Rounded.Download, c.tone(6))
        SettingsPage.BACKUP -> Look("Sync and backup", Icons.Rounded.CloudSync, c.tone(8))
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
    SettingsPage.LOOK -> themeName(s) ?: "Your own theme"
    SettingsPage.LAYOUT -> if (s.bottomBar && !app.wideScreen()) "Bottom bar" else "Top bar"
    SettingsPage.WIDGETS -> when (val n = app.toolWidgets.size) { 0 -> "None yet"; 1 -> "1 in use"; else -> "$n in use" }
    SettingsPage.KEYS -> when (val n = s.binds.size) { 0 -> "Keys and mouse"; 1 -> "1 changed"; else -> "$n changed" }
    SettingsPage.EXTENSIONS -> { val n = com.zr.securify.ext.ExtShelf.exts.size + com.zr.securify.ext.ExtShelf.scripts.size; if (n == 0) "None yet" else "$n added" }
    SettingsPage.TRANSLATE -> if (s.translateOn) "To ${Languages.name(s.translateTarget)}" else "Off"
    SettingsPage.SPEED -> if (s.highRefresh) "Always fastest" else "Automatic"
    SettingsPage.TABS -> if (s.restoreTabs) "Reopen on start" else "Fresh start"
    SettingsPage.DOWNLOADS -> "${s.downloadThreads} at once"
    SettingsPage.BACKUP -> when {
        app.google.account == null -> "Not signed in"
        app.google.sync -> if (app.sync.problem != null) "Sync is waiting" else if (app.google.lastSync > 0) "Synced ${clockTime(app.activity, app.google.lastSync)}" else "In sync"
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

/** What the settings home can open besides a category. */
private const val ABOUT = "about"
private const val PROFILES = "profiles"

@Composable
private fun PageFor(target: Any, onBack: (() -> Unit)?) {
    when (target) {
        SettingsPage.DIAGNOSTICS -> DiagnosticsPage(onBack)
        is SettingsPage -> SettingsPageScreen(target, onBack)
        PROFILES -> ProfilesPage(onBack)
        else -> AboutPage(onBack)
    }
}

/** A plain top bar: back arrow (when there is somewhere to go back to) and a title. */
@Composable
fun ScreenTopBar(title: String, onBack: (() -> Unit)?, beta: Boolean = false, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.topBars).height(64.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
        } else Spacer(Modifier.width(16.dp))
        Row(Modifier.weight(1f).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (beta) BetaTag(Modifier.padding(start = 10.dp))
        }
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

/** The app's own name and build, in one line under the profile. Opens the About page. */
@Composable
private fun AboutRow(selected: Boolean, onTap: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(if (selected) cs.secondaryContainer else App.colors.pill)
            .clickable(onClick = onTap).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BrandMark(32.dp)
        Spacer(Modifier.width(14.dp))
        Text("secur-ify", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = if (selected) cs.onSecondaryContainer else cs.onSurface)
        Text(
            "Build ${com.zr.securify.BuildConfig.BUILD_NUMBER}",
            style = MaterialTheme.typography.bodySmall, color = if (selected) cs.onSecondaryContainer else cs.onSurfaceVariant,
        )
        Icon(Icons.Rounded.ChevronRight, null, Modifier.padding(start = 4.dp).size(20.dp), tint = cs.onSurfaceVariant)
    }
}

@Composable
private fun HoldHint() {
    if (LocalApp.current.settings.showHelp) return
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
        ProfileCard(false, small = false) { onOpen(PROFILES) }
        AboutRow(false) { onOpen(ABOUT) }
        val pages = SettingsPage.entries
        for (pair in pages.chunked(2)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // An odd one out takes the whole row.
                for (page in pair) CategoryCard(lookOf(page), summary(page, app.settings, app), Modifier.weight(1f), { if (app.settings.showBadges) CategoryBadge(page) }) { onOpen(page) }
            }
        }
        HoldHint()
        Spacer(Modifier.navigationBarsPadding())
    }
}

/** Presses in a little and squares up under the finger. */
@Composable
private fun CategoryCard(look: Look, summary: String, modifier: Modifier, badge: @Composable () -> Unit, onTap: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val corner by animateDpAsState(if (pressed) 16.dp else 28.dp, Motion.lively(), label = "corner")
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, Motion.lively(), label = "press")
    Column(
        modifier.graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(corner.coerceIn(0.dp, 40.dp))).background(App.colors.pill)
            .clickable(touch, androidx.compose.material3.ripple(), onClick = onTap).padding(16.dp),
    ) {
        Row(Modifier.fillMaxWidth()) {
            CategoryIcon(look, 48.dp)
            Spacer(Modifier.weight(1f))
            Box(Modifier.height(28.dp), contentAlignment = Alignment.Center) { badge() }
        }
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(look.title, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (look.beta) BetaTag(Modifier.padding(start = 6.dp))
        }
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
        Icon(look.icon, null, Modifier.size(size * 0.52f), tint = Color(Ink.onAccent(look.color.toArgb())))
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
        ProfileCard(selected == PROFILES, small = true) { onOpen(PROFILES) }
        AboutRow(selected == ABOUT) { onOpen(ABOUT) }
        Spacer(Modifier.height(6.dp))
        for (page in SettingsPage.entries) CategoryRow(lookOf(page), selected == page, { if (app.settings.showBadges) CategoryBadge(page) }) { onOpen(page) }
        HoldHint()
        Spacer(Modifier.navigationBarsPadding())
    }
}

@Composable
private fun CategoryRow(look: Look, selected: Boolean, badge: @Composable () -> Unit, onTap: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    // Fades from its own colour, not from Color.Transparent: that's see-through black, which shows as a
    // grey flash. The shape and the letters stay put, so the tap is one calm change.
    val bg by animateColorAsState(cs.secondaryContainer.copy(alpha = if (selected) 1f else 0f), Motion.fade(), label = "sel")
    val ink by animateColorAsState(if (selected) cs.onSecondaryContainer else cs.onSurface, Motion.fade(), label = "ink")
    Row(
        Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.CircleShape).background(bg)
            .clickable(onClick = onTap).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryIcon(look, 40.dp)
        Spacer(Modifier.width(14.dp))
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text(look.title, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (look.beta) BetaTag(Modifier.padding(start = 8.dp))
        }
        badge()
        Spacer(Modifier.width(6.dp))
    }
}

/** One settings category. */
@Composable
fun SettingsPageScreen(page: SettingsPage, onBack: (() -> Unit)?) {
    Column(Modifier.fillMaxSize()) {
        lookOf(page).let { ScreenTopBar(it.title, onBack, it.beta) }
        // Room for the keyboard, so the proxy's boxes and its Save button can be scrolled above it.
        Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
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
                        "tor" -> if (secureKind) "A different address in every tab"
                        else "Hides your address. Can be slower"
                        "socks" -> "Everything goes through your proxy"
                        "http" -> "Everything goes through your proxy"
                        else -> "Sites see your own address"
                    },
                    below = {
                        Spacer(Modifier.height(10.dp))
                        Segments(
                            listOf("direct" to "Direct", "tor" to "Tor", "socks" to "SOCKS5", "http" to "HTTP"), current,
                        ) { v -> network { if (secureKind) networkSecure = v else networkMode = v } }
                        // Tor and proxies look sites up themselves, so this only matters without them. When secure
                        // tabs can't be told apart, the safer way is used for all, and normal tabs' choice counts.
                        val direct = if (Features.multiProfile) current == "direct" else !secureKind && !s.usesTor && !s.usesProxy
                        AnimatedVisibility(
                            direct,
                            enter = expandVertically(Motion.move()) + fadeIn(Motion.fade()),
                            exit = shrinkVertically(Motion.move()) + fadeOut(Motion.fade()),
                        ) { DnsLine(s.dnsFor(secureKind)) { ui.launch { app.pickDns(secureKind) { network(it) } } } }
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
                    Icons.Rounded.CallSplit, "New address per tab",
                    "Sites can't link your secure tabs",
                    s.torPerTab,
                ) { v -> network { torPerTab = v } }
                SettingRow(Icons.Rounded.Autorenew, "Change address every", on = s.rotateMinutes > 0, help = "Tor picks new routes this often", below = {
                    Spacer(Modifier.height(8.dp))
                    Segments(listOf(0 to "Off", 5 to "5 min", 10 to "10 min", 30 to "30 min"), s.rotateMinutes) { v ->
                        network { rotateMinutes = v }
                    }
                })
            }
            if (s.usesProxy) ProxyForm { network(it) }
        }
        SettingsPage.SECURITY -> {
            SettingsGroup {
                BlockingCard(s.blockTrackers) { v -> network { blockTrackers = v } }
                if (s.blockTrackers) AdBlockRows()
            }
            SettingsGroup("Your rules") {
                if (s.blockTrackers) {
                    MyFiltersRow()
                    AdAllowRow()
                }
                BlocklistRow()
            }
            SettingsGroup("Pop-ups") {
                SwitchRow(Icons.Outlined.WebAssetOff, "Block pop-ups", "Windows a page opens on its own", s.blockPopups) { v -> prefs { blockPopups = v } }
                if (s.blockPopups) {
                    SwitchRow(
                        Icons.Rounded.TouchApp, "Block pop-ups from page taps",
                        "Links and buttons still work", s.strictPopups,
                    ) { v -> prefs { strictPopups = v } }
                }
            }
            SettingsGroup("Every tab") {
                SwitchRow(Icons.Outlined.Cookie, "Block tracking cookies", "Other sites can't follow you around", s.blockThirdPartyCookies) { v ->
                    prefs { blockThirdPartyCookies = v }
                }
                SwitchRow(Icons.Rounded.LinkOff, "Clean links", "Takes tracking codes off links", s.stripTrackingParams) { v ->
                    prefs { stripTrackingParams = v }
                }
                SwitchRow(Icons.Rounded.Fingerprint, "Fingerprint shield", "Always on in secure tabs", s.fingerprintAllTabs) { v ->
                    prefs { fingerprintAllTabs = v }
                }
            }
            LockGroup()
            SettingsGroup("Secure tabs") {
                SwitchRow(Icons.Outlined.Shield, "Start new tabs secure", "New tabs forget all when closed", s.newTabsSecure) { v -> s.update { newTabsSecure = v } }
                SwitchRow(
                    Icons.Outlined.VideocamOff, "Hide your real IP in calls",
                    "Video calls won't work there", s.blockWebRtcSecure,
                ) { v -> prefs { blockWebRtcSecure = v } }
                SwitchRow(Icons.Outlined.Place, "Fake location", "Sites see a place you pick", s.spoofLocationSecure) { v ->
                    prefs { spoofLocationSecure = v }
                }
                if (s.spoofLocationSecure) {
                    SettingRow(
                        Icons.Outlined.TravelExplore, "Pretend to be in", value = s.locationName,
                        help = "What sites see when they ask",
                        art = Places.country(s.locationName)?.let { code -> { FlagBadge(code) } },
                        onTap = { ui.launch { app.pickPlace { prefs(it) } } },
                    )
                }
                SwitchRow(Icons.Outlined.Https, "HTTPS only", "Upgrades plain http links", s.httpsOnlySecure) { v -> prefs { httpsOnlySecure = v } }
                SwitchRow(
                    Icons.Rounded.Shield, "Protect normal tabs too",
                    "New tabs only. History stays",
                    s.protectAllTabs,
                ) { v -> prefs { protectAllTabs = v } }
            }
        }
        SettingsPage.PAGES -> {
            SettingsGroup("Search") {
                SettingRow(Icons.Rounded.Search, "Search engine", help = "For the address bar", value = UrlUtil.engineName(s.searchEngine), art = if (Brands.has(s.searchEngine)) ({ BrandBadge(s.searchEngine) }) else null, onTap = { ui.launch { app.pickEngine() } })
                SwitchRow(
                    Icons.Rounded.AutoAwesome, "Suggestions as you type",
                    "Never in secure tabs", s.searchSuggestions,
                ) { v -> s.update { searchSuggestions = v } }
                SettingRow(
                    Icons.Rounded.SwapVert, "Show first",
                    help = "At the top while you type",
                    below = {
                        Spacer(Modifier.height(10.dp))
                        Segments(
                            listOf(Omni.SEARCH to "Searches", Omni.MINE to "Your sites"), s.suggestFirst,
                            mapOf(Omni.SEARCH to Icons.Rounded.Search, Omni.MINE to Icons.Rounded.Bookmarks),
                        ) { v -> s.update { suggestFirst = v } }
                    },
                )
                if (isTablet()) SwitchRow(
                    Icons.Rounded.VerticalSplit, "Side by side",
                    "Searches and your sites", s.suggestPanes,
                ) { v -> s.update { suggestPanes = v } }
            }
            SettingsGroup("Pages") {
                SwitchRow(Icons.Rounded.Refresh, "Pull down to refresh", "Pull a page down to reload it", s.pullToRefresh) { v ->
                    prefs { pullToRefresh = v }
                }
                SwitchRow(Icons.Outlined.ZoomIn, "Zoom any page", "Pinch, even where a page blocks it", s.forceZoom) { v -> prefs { forceZoom = v } }
                SwitchRow(Icons.Rounded.Javascript, "JavaScript", "Most sites need it. New tabs only", s.javaScript) { v -> prefs { javaScript = v } }
                SwitchRow(Icons.Outlined.DarkMode, "Dark pages in dark mode", "Applies to new tabs", s.darkPages) { v -> prefs { darkPages = v } }
                SliderRow(
                    Icons.Rounded.FormatSize, "Text size", s.textZoom.toFloat(), 50f..200f, 14, help = "How big text is on every page", show = { "${it.toInt()}%" },
                ) { v -> prefs { textZoom = v.toInt() } }
            }
            SettingsGroup("Videos") {
                SwitchRow(
                    Icons.Rounded.SmartDisplay, "Secur-ify player",
                    "Better controls, double tap to skip",
                    s.videoControls,
                ) { v -> prefs { videoControls = v } }
                if (s.videoControls) {
                    SwitchRow(
                        Icons.Rounded.Fullscreen, "Only in full screen",
                        "Pages keep their own player", s.videoFullOnly,
                    ) { v -> prefs { videoFullOnly = v } }
                    PlayerOffRow()
                    SwitchRow(
                        Icons.Rounded.Movie, "Preview while seeking",
                        "Uses extra data. Not on every video", s.videoPeek,
                    ) { v -> prefs { videoPeek = v } }
                }
            }
            SettingsGroup("Uploads") {
                SettingRow(
                    Icons.Outlined.PhotoSizeSelectLarge, "Smaller pictures", help = "Always is also for the ones you drop on a page", below = {
                        Spacer(Modifier.height(8.dp))
                        Segments(listOf("off" to "Off", "ask" to "Ask", "always" to "Always"), if (!s.shrinkUploads) "off" else if (s.shrinkAlways) "always" else "ask") { v ->
                            prefs { shrinkUploads = v != "off"; shrinkAlways = v == "always" }
                        }
                    },
                )
                if (s.shrinkUploads) {
                    SliderRow(
                        Icons.Rounded.HighQuality, "Smaller picture quality", s.uploadQuality.toFloat(), 30f..95f, 12, help = "Lower: smaller files, less detail", show = { "${it.toInt()}%" },
                    ) { v -> prefs { uploadQuality = v.toInt() } }
                }
                SwitchRow(Icons.Rounded.Image, "WebP and AVIF as JPG", "Many sites don't take them. Moving ones go as they are", s.webpToJpg) { v -> prefs { webpToJpg = v } }
                SwitchRow(
                    Icons.Rounded.SdStorage, "File sizes in the picker",
                    "On each picture you can upload", s.pickerSizes,
                ) { v -> s.update { pickerSizes = v } }
            }
            SettingsGroup("Developers") {
                SwitchRow(
                    Icons.Rounded.Code, "Developer tools",
                    "An allowed computer can look in too", s.devTools,
                ) { v -> if (!v) app.dev.closeAll(); prefs { devTools = v } }
                if (s.devTools) SettingRow(Icons.Rounded.VerticalSplit, "Where the tools open", help = "Automatic: beside when there's room", below = {
                    Spacer(Modifier.height(10.dp))
                    Segments(listOf("auto" to "Automatic", "right" to "Beside", "bottom" to "Under"), s.devDock) { v -> s.update { devDock = v } }
                })
            }
        }
        SettingsPage.KEYS -> BindsPage()
        SettingsPage.LOOK -> {
            ThemesTitle()
            LookCarousel()
            SettingsGroup("Colours") {
                SettingRow(Icons.Rounded.BrightnessMedium, "Light or dark", help = "Automatic follows your phone", below = {
                    Spacer(Modifier.height(10.dp))
                    Segments(
                        listOf(0 to "Automatic", 1 to "Light", 2 to "Dark"), s.themeMode,
                        mapOf(0 to Icons.Rounded.BrightnessAuto, 1 to Icons.Rounded.LightMode, 2 to Icons.Rounded.DarkMode),
                    ) { v -> prefs { themeMode = v } }
                })
                SettingRow(Icons.Rounded.Colorize, "Accent", help = "For buttons and switches", below = {
                    Spacer(Modifier.height(12.dp))
                    val side = s.look(App.colors.isDark)
                    AccentPicker(if (side.primary == null) side.accent else -1) { i -> s.pickAccent(i); model.applyPrefs() }
                    Spacer(Modifier.height(4.dp))
                })
            }
            SettingsGroup("Home page") {
                SettingRow(
                    Icons.Rounded.Wallpaper, "Background", help = "Plain, a photo or a slideshow", value = if (s.homeBackground == null) "Plain" else "Photo",
                    onTap = { app.showBackgroundSheet() },
                )
                SwitchRow(
                    Icons.Rounded.Apps, "Site icons on shortcuts",
                    "Loaded from each site", s.siteIcons,
                ) { v -> s.update { siteIcons = v } }
                SettingRow(
                    Icons.Outlined.DashboardCustomize, "Widgets",
                    help = "Hold an empty spot to add",
                    trailing = {
                        TextButton(onClick = { s.update { homeLayout = "" } }, enabled = s.homeLayout.isNotEmpty()) { Text("Reset") }
                    },
                )
            }
            SettingsGroup("Settings pages") {
                SwitchRow(Icons.Outlined.Info, "Show descriptions", "When off, hold a setting to read it", s.showHelp) { v -> s.update { showHelp = v } }
                SwitchRow(Icons.Outlined.Badge, "Show badges", "Live previews beside each page", s.showBadges) { v -> s.update { showBadges = v } }
            }
        }
        SettingsPage.LAYOUT -> {
            SettingsGroup("Bars") {
                if (!tablet) {
                    SwitchRow(
                        Icons.Outlined.CallToAction, "Bottom bar",
                        "Main buttons in thumb reach", s.bottomBar,
                    ) { v -> s.update { bottomBar = v } }
                }
                SwitchRow(
                    Icons.Rounded.Swipe, "Swipe address for tabs",
                    "Sideways: next tab. Down: all tabs", s.swipeTabs,
                ) { v -> s.update { swipeTabs = v } }
                SettingRow(
                    Icons.Rounded.Tune, "Top bar buttons", help = "The buttons beside the address", value = (s.barLeft + s.barButtons).count { BarButtons.byId(it) != null }.let { if (it == 0) "None" else "$it" },
                    onTap = { app.editTopBar() },
                )
                SettingRow(
                    Icons.Rounded.Circle, "Save from page badge", help = "When there's something to save", below = {
                        Spacer(Modifier.height(8.dp))
                        Segments(listOf(true to "Dot", false to "Number"), s.mediaDot) { v -> s.update { mediaDot = v } }
                    },
                )
                SettingRow(
                    Icons.Rounded.EditNote, "Menu order", help = "Change it with the menu's pencil",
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
                        "Off: they open from the bottom",
                        s.sidePanels,
                    ) { v -> s.update { sidePanels = v } }
                }
                SwitchRow(
                    Icons.Rounded.MoreVert, "Floating page menu",
                    "A small list beside the menu button", s.floatingMenu,
                ) { v -> s.update { floatingMenu = v } }
                SwitchRow(
                    Icons.Rounded.TouchApp, "Floating hold menu",
                    "A small menu right where you press", s.floatingHoldMenu,
                ) { v -> s.update { floatingHoldMenu = v } }
            }
            SettingsGroup("Bookmarks") {
                SwitchRow(
                    Icons.Rounded.Folder, "Remember the last folder",
                    "New bookmarks go there", s.bookmarkLastFolder,
                ) { v -> s.update { bookmarkLastFolder = v } }
                SettingRow(Icons.Rounded.Bookmarks, "Bookmark bar", on = s.bookmarkBar != "off", help = "A row under the address bar", below = {
                    Spacer(Modifier.height(8.dp))
                    Segments(listOf("always" to "Always", "tablet" to "Tablets", "off" to "Off"), s.bookmarkBar) { v -> s.update { bookmarkBar = v } }
                })
            }
            SettingsGroup("Tabs and panes") {
                if (tablet) {
                    SwitchRow(
                        Icons.Rounded.Tab, "Tab strip",
                        "Off: a tab button instead", s.tabStrip,
                    ) { v -> s.update { tabStrip = v } }
                }
                if (android.os.Build.VERSION.SDK_INT >= 35) {
                    SwitchRow(
                        Icons.Rounded.Tab, "Tabs in the window's title bar",
                        "For desktop windows, like Chrome",
                        s.captionTabs,
                    ) { v -> s.update { captionTabs = v } }
                }
                SwitchRow(
                    Icons.Rounded.UnfoldLess, "Hide bars while scrolling",
                    "They come back when you scroll up",
                    s.hideBarsOnScroll,
                ) { v -> s.update { hideBarsOnScroll = v } }
                if (tablet) {
                    SwitchRow(
                        Icons.Rounded.SpaceDashboard, "Tablet tab overview",
                        "Off: the same cards as on a phone",
                        s.tabletSwitcher,
                    ) { v -> s.update { tabletSwitcher = v } }
                    SwitchRow(
                        Icons.Rounded.TabUnselected, "Hide tabs while split",
                        "More room for pages",
                        s.hideStripInSplit,
                    ) { v -> s.update { hideStripInSplit = v } }
                    SwitchRow(
                        Icons.Rounded.GridView, "All tabs button",
                        "Off: swipe down on the address bar", s.stripTabsButton,
                    ) { v -> s.update { stripTabsButton = v } }
                }
            }
        }
        SettingsPage.SPEED -> {
            SettingsGroup("Motion") {
                SwitchRow(
                    Icons.Rounded.Bolt, "Always fastest refresh rate",
                    "Uses more battery. Off: automatic", s.highRefresh,
                ) { v -> s.update { highRefresh = v } }
                SwitchRow(
                    Icons.Outlined.VerticalSplit, "Resize panes live",
                    "Turn off if heavy pages stutter", s.liveResize,
                ) { v -> s.update { liveResize = v } }
            }
            SettingsGroup("Previews") {
                SettingRow(
                    Icons.Rounded.PhotoLibrary, "Picture and video previews",
                    help = "Sharper uses more memory",
                    below = {
                        Spacer(Modifier.height(10.dp))
                        Segments(listOf("light" to "Light", "balanced" to "Balanced", "sharp" to "Sharp"), s.thumbQuality) { v -> s.update { thumbQuality = v } }
                    },
                )
            }
        }
        SettingsPage.TABS -> SettingsGroup {
            SwitchRow(Icons.Rounded.Tab, "Open tabs in background", "You stay on the page you were on", s.newTabsInBackground) { v ->
                prefs { newTabsInBackground = v }
            }
            SwitchRow(Icons.Rounded.FlipToBack, "Open links behind", "Tapped links wait in a tab behind", s.linksBehind) { v ->
                prefs { linksBehind = v }
            }
            SwitchRow(Icons.Rounded.Close, "Last tab closes the app", "Off: a fresh tab opens instead", s.lastTabCloses) { v ->
                prefs { lastTabCloses = v }
            }
            SwitchRow(Icons.Rounded.Restore, "Reopen tabs on start", "Secure tabs are never reopened", s.restoreTabs) { v ->
                s.update { restoreTabs = v }
            }
            SwitchRow(Icons.Rounded.History, "Keep history", "Secure tabs never keep any", s.history) { v -> s.update { history = v } }
        }
        SettingsPage.DOWNLOADS -> {
            SettingsGroup {
                SettingRow(
                    Icons.Rounded.Speed, "Parts at once",
                    help = "More is usually faster",
                    below = {
                        Spacer(Modifier.height(10.dp))
                        Segments(listOf(1 to "1", 2 to "2", 4 to "4", 8 to "8"), s.downloadThreads) { v -> prefs { downloadThreads = v } }
                    },
                )
                var place by remember { mutableStateOf("") }
                suspend fun look() { place = (app.model.native.call("downloadPlace") as? Map<*, *>)?.get("label") as? String ?: "" }
                LaunchedEffect(Unit) { look() }
                SettingRow(
                    Icons.Rounded.DownloadDone, "Saved in", value = place.substringAfterLast('/'),
                    help = "Other apps see these",
                    onTap = { ui.launch { if (app.changeDownloadPlace()) look() } },
                )
                SwitchRow(Icons.Rounded.FactCheck, "Ask before each download", "Shows its size and lets you change the name", s.downloadAsk) { v -> prefs { downloadAsk = v } }
            }
            SettingsGroup("Files panel") {
                SwitchRow(Icons.Rounded.DataUsage, "Folder sizes", "Adds up what's in each. Uses more battery", s.folderSizes) { v -> s.update { folderSizes = v } }
            }
            SettingsGroup("Folders by kind") {
                SwitchRow(Icons.Rounded.CreateNewFolder, "A folder for each kind", "Off: all in the downloads folder", s.kindSort) { v -> prefs { kindSort = v } }
                if (s.kindSort) for (k in com.zr.securify.data.FileKind.entries) {
                    val to = s.kindPlaces[k.key] ?: k.folder
                    SettingRow(kindIcon(k), k.label, value = to.ifEmpty { "Downloads" }.substringAfterLast('/'), onTap = {
                        ui.launch { app.pickKindFolder(to)?.let { f -> prefs { kindPlaces = kindPlaces + (k.key to f) } } }
                    })
                }
            }
            SettingsGroup("Videos") {
                SwitchRow(
                    Icons.Rounded.VideoLibrary, "Save videos",
                    "Hold a video. Not on YouTube",
                    s.videoDownload,
                ) { v -> prefs { videoDownload = v } }
                if (s.videoDownload) {
                    SwitchRow(
                        Icons.Rounded.Download, "Download button on videos",
                        "In the top right corner", s.videoButton,
                    ) { v -> prefs { videoButton = v } }
                    if (s.videoButton) {
                        SwitchRow(
                            Icons.Rounded.Fullscreen, "Button in full screen",
                            "Off: hidden in full screen", s.videoButtonFullscreen,
                        ) { v -> prefs { videoButtonFullscreen = v } }
                    }
                }
            }
            SettingsGroup("Open files with") {
                if (s.openWith.isEmpty()) {
                    SettingRow(
                        Icons.Rounded.Apps, "No apps picked yet",
                        help = "Open a file and turn on Always",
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
        SettingsPage.EXTENSIONS -> ExtensionGroups()
        SettingsPage.TRANSLATE -> TranslateGroups()
        SettingsPage.DIAGNOSTICS -> Unit
    }
}

/** Who looks up sites for one kind of tab, inside that kind's own tile. */
@Composable
private fun DnsLine(dns: String, onTap: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(20.dp)).background(cs.surfaceContainerHighest)
            .clickable(onClick = onTap).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (Brands.has(dns)) BrandBadge(dns, 32.dp) else SettingIcon(Icons.Outlined.Dns, size = 32.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Encrypted DNS", style = MaterialTheme.typography.bodyMedium, color = cs.onSurface)
            if (LocalApp.current.settings.showHelp) {
                Text("Hides site look-ups from your network", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(12.dp))
        ValuePill(if (dns == "off") "Off" else DnsProviders.name(dns))
    }
}

private suspend fun AppState.pickDns(secure: Boolean, save: (Settings.() -> Unit) -> Unit) {
    val choices = DnsProviders.all.keys.map { key ->
        Choice(key, DnsProviders.name(key), DnsProviders.note(key)) {
            if (Brands.has(key)) BrandBadge(key) else SettingIcon(if (key == "off") Icons.Rounded.PhoneAndroid else Icons.Rounded.Edit)
        }
    }
    val key = ui.pick(if (secure) "DNS for secure tabs" else "DNS for normal tabs", Icons.Outlined.Dns, choices, settings.dnsFor(secure)) ?: return
    if (key == "custom") {
        val url = ui.prompt("DNS address", settings.dnsCustomFor(secure), hint = "https://example.com/dns-query", icon = Icons.Outlined.Dns)?.trim() ?: return
        save { if (secure) { dnsSecure = "custom"; dnsSecureCustom = url } else { dns = "custom"; dnsCustom = url } }
    } else save { if (secure) dnsSecure = key else dns = key }
}

/** The key of the fake location typed in by hand. */
private const val OWN_PLACE = "Custom"

private suspend fun AppState.pickPlace(save: (Settings.() -> Unit) -> Unit) {
    val now = settings.locationName
    val choices = Places.all.map { (name) ->
        val code = Places.country(name).orEmpty()
        Choice(name, name, IpInfo.countryName(code).takeIf { it != name }) { FlagBadge(code) }
    } + Choice(
        OWN_PLACE, "Somewhere else",
        if (now == OWN_PLACE) "%.3f, %.3f".format(Locale.US, settings.latitude, settings.longitude) else "Latitude and longitude",
    ) { SettingIcon(Icons.Outlined.Place) }
    val pick = ui.pick("Pretend to be in", Icons.Outlined.TravelExplore, choices, now) ?: return
    if (pick == OWN_PLACE) {
        val text = ui.prompt("Latitude, longitude", "", hint = "3.139, 101.687", icon = Icons.Outlined.Place) ?: return
        val parts = text.split(",").map { it.trim().toDoubleOrNull() }
        val lat = parts.getOrNull(0)
        val lon = parts.getOrNull(1)
        if (parts.size != 2 || lat == null || lon == null || kotlin.math.abs(lat) > 90 || kotlin.math.abs(lon) > 180) {
            ui.notify("That isn't a place on the map", tone = NoticeTone.BAD)
            return
        }
        save { locationName = OWN_PLACE; latitude = lat; longitude = lon }
        return
    }
    val p = Places.all.first { it.first == pick }
    save { locationName = p.first; latitude = p.second; longitude = p.third }
}

private suspend fun AppState.pickEngine() {
    val choices = SearchEngines.all.map { (key, engine) -> Choice(key, engine.first) { BrandBadge(key) } }
    val key = ui.pick("Search engine", Icons.Rounded.Search, choices, settings.searchEngine) ?: return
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

/** Sites that keep their own video player: see them, take one off, or add one. */
@Composable
private fun PlayerOffRow() {
    val app = LocalApp.current
    val n = app.settings.playerOffSites.size
    SettingRow(
        Icons.Rounded.VideocamOff, "Sites left out", value = if (n == 0) "None" else "$n",
        help = "They keep their own video player",
        onTap = { app.ui.launch { app.ui.sheet<Unit> { PlayerOffSheet() } } },
    )
}

@Composable
private fun OverlayScope.PlayerOffSheet() {
    val app = LocalApp.current
    val s = app.settings
    fun save(list: List<String>) {
        s.update { playerOffSites = list.distinct().sorted() }
        app.model.applyPrefs()
    }
    Panel(Icons.Rounded.VideocamOff, "Sites left out", if (s.playerOffSites.isEmpty()) "The secur-ify player works on every site" else "These keep their own video player") {
        for (site in s.playerOffSites) {
            SettingRow(null, site, art = { SiteIcon("https://$site", 40.dp, title = site) }, trailing = {
                IconButton({ save(s.playerOffSites - site) }) { Icon(Icons.Outlined.DeleteOutline, "Remove $site") }
            })
        }
        SheetRow(Icons.Rounded.Add, "Add a site") {
            app.ui.launch {
                val typed = app.ui.prompt("Leave out", hint = "example.com", icon = Icons.Rounded.VideocamOff)?.trim() ?: return@launch
                val site = adSiteOf(if (typed.contains("://")) typed else "https://$typed")
                if (site.isNotEmpty()) save(s.playerOffSites + site)
            }
        }
    }
}

/** Sites where ad and tracker blocking is off: see them, take one off, or add one. */
@Composable
private fun AdAllowRow() {
    val app = LocalApp.current
    val n = app.settings.adAllowSites.size
    SettingRow(
        Icons.Outlined.GppBad, "Allowed sites", value = if (n == 0) "None" else "$n",
        help = "Sites that can show ads",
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
    Panel(Icons.Outlined.GppBad, "Allowed sites", if (s.adAllowSites.isEmpty()) "Ads are blocked everywhere" else null) {
        for (site in s.adAllowSites) {
            SettingRow(null, site, art = { SiteIcon("https://$site", 40.dp, title = site) }, trailing = {
                IconButton({ save(s.adAllowSites - site) }) { Icon(Icons.Outlined.DeleteOutline, "Remove $site") }
            })
        }
        SheetRow(Icons.Rounded.Add, "Add a site") {
            app.ui.launch {
                val typed = app.ui.prompt("Allow ads on", hint = "example.com", icon = Icons.Outlined.GppBad)?.trim() ?: return@launch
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
        help = "Most people don't need this",
        onTap = if (busy) null else ({
            app.ui.launch {
                val url = app.ui.prompt(
                    "Tracker list address", app.settings.blocklistUrl, hint = "A hosts file or an adblock domain list", icon = Icons.Outlined.CloudDownload,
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
