package com.zr.securify.ui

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

enum class SettingsPage { SECURITY, NETWORK, PAGES, LOOK, LAYOUT, WIDGETS, SPEED, TABS, DOWNLOADS, BACKUP, DIAGNOSTICS }

private class Look(val title: String, val icon: ImageVector, val color: Color)

@Composable
private fun lookOf(p: SettingsPage): Look {
    val c = App.colors
    return when (p) {
        SettingsPage.NETWORK -> Look("Network", Icons.Rounded.Public, c.primary)
        SettingsPage.SECURITY -> Look("Security", Icons.Rounded.Shield, c.secondary)
        SettingsPage.PAGES -> Look("Pages", Icons.Rounded.Web, c.tone(1))
        SettingsPage.LOOK -> Look("Look and search", Icons.Rounded.Palette, c.tone(2))
        SettingsPage.LAYOUT -> Look("Toolbar, menu and panes", Icons.Rounded.SpaceDashboard, c.tone(3))
        SettingsPage.WIDGETS -> Look("Widgets", Icons.Rounded.Widgets, c.tone(9))
        SettingsPage.SPEED -> Look("Speed and display", Icons.Rounded.Speed, c.tone(4))
        SettingsPage.TABS -> Look("Tabs and history", Icons.Rounded.Tab, c.tone(5))
        SettingsPage.DOWNLOADS -> Look("Downloads", Icons.Rounded.Download, c.tone(6))
        SettingsPage.BACKUP -> Look("Backup and restore", Icons.Rounded.CloudSync, c.tone(8))
        SettingsPage.DIAGNOSTICS -> Look("Diagnostics", Icons.Rounded.BugReport, c.tone(7))
    }
}

private fun summary(p: SettingsPage, s: Settings, app: AppState): String {
    val b = app.model
    return when (p) {
        SettingsPage.NETWORK -> {
            fun name(m: String) = when (m) { "tor" -> "Tor"; "socks" -> "SOCKS5"; "http" -> "HTTP proxy"; else -> "Direct" }
            "Normal tabs ${name(s.networkMode)} · secure tabs ${name(s.networkSecure)}" +
                if (s.usesTor && b.torReady) " · Tor connected" else ""
        }
        SettingsPage.SECURITY -> listOfNotNull(
            if (s.blockTrackers) "Ads and trackers blocked" else "Ads allowed",
            if (s.blockPopups) "pop-ups blocked" else null,
            if (s.spoofLocationSecure) "secure tabs appear in ${s.locationName}" else "real location",
        ).joinToString(" · ")
        SettingsPage.PAGES -> listOfNotNull(
            if (s.videoControls) "Secur-ify video player" else null,
            if (!s.javaScript) "JavaScript off" else null,
            "text ${s.textZoom}%",
        ).joinToString(" · ")
        SettingsPage.LOOK -> "${
            when (s.themeMode) { 1 -> "Light"; 2 -> "Dark"; else -> "System" }
        } theme · ${Accents.of(s.accent).name} · ${UrlUtil.engineName(s.searchEngine)}"
        SettingsPage.LAYOUT -> if (s.bottomBar) "Bottom navigation bar" else "Toolbar at the top"
        SettingsPage.WIDGETS -> app.toolWidgets.let { l ->
            if (l.isEmpty()) "Network speed, country and IP" else l.mapNotNull { com.zr.securify.data.ToolWidgetKinds.byType(it.type)?.label }.joinToString(" · ")
        }
        SettingsPage.SPEED -> if (s.highRefresh) "Fastest refresh rate" else "Standard refresh rate"
        SettingsPage.TABS -> listOf(
            if (s.restoreTabs) "Tabs reopen" else "Fresh start",
            if (s.history) "history on" else "no history",
        ).joinToString(" · ")
        SettingsPage.DOWNLOADS -> "${s.downloadThreads} ${if (s.downloadThreads == 1) "connection" else "connections"} per file, saved to your phone"
        SettingsPage.BACKUP -> app.google.account?.let { a ->
            if (app.google.lastBackup > 0) "$a · last backup ${backupTime(app.google.lastBackup)}" else a
        } ?: "Sign in with Google to back up and restore"
        SettingsPage.DIAGNOSTICS -> when (val n = Diagnostics.errorCount) {
            0 -> if (Diagnostics.enabled) "No errors logged" else "Log is off"
            1 -> "1 error logged"
            else -> "$n errors logged"
        }
    }
}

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
 * The settings home: one row per category. On a wide screen the list stays on
 * the left and the chosen category opens beside it.
 */
@Composable
fun OverlayScope.SettingsScreen() {
    val app = LocalApp.current
    var open by remember { mutableStateOf<Any>(SettingsPage.entries.first()) }
    BoxWithConstraints(Modifier.fillMaxSize().background(App.colors.surface)) {
        val twoPane = maxWidth >= 720.dp
        if (!twoPane) {
            Column(Modifier.fillMaxSize()) {
                ScreenTopBar("Settings", { close() })
                SettingsList(null) { target ->
                    app.ui.launch { app.ui.screen<Unit> { Box(Modifier.fillMaxSize().background(App.colors.surface)) { PageFor(target) { close() } } } }
                }
            }
        } else {
            val listWidth = (maxWidth * 0.38f).coerceIn(300.dp, 400.dp)
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.width(listWidth).fillMaxHeight()) {
                    ScreenTopBar("Settings", { close() })
                    SettingsList(open) { open = it }
                }
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                AnimatedContent(
                    open,
                    Modifier.weight(1f).fillMaxHeight(),
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(180)) },
                    label = "page",
                ) { target -> PageFor(target, null) }
            }
        }
    }
}

@Composable
private fun SettingsList(selected: Any?, onOpen: (Any) -> Unit) {
    val app = LocalApp.current
    val s = app.settings
    val cs = MaterialTheme.colorScheme
    val side = selected != null
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
        Surface(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp).fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = if (selected == ABOUT) cs.primary.copy(alpha = 0.22f) else cs.primaryContainer,
            onClick = { onOpen(ABOUT) },
        ) {
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                BrandMark(if (side) 44.dp else 52.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("secur-ify", style = MaterialTheme.typography.titleLarge, color = cs.onPrimaryContainer)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "A private browser that forgets on purpose",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onPrimaryContainer.copy(alpha = 0.8f),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Build ${com.zr.securify.BuildConfig.BUILD_NUMBER}",
                        Modifier.clip(RoundedCornerShape(10.dp)).background(cs.onPrimaryContainer.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall, color = cs.onPrimaryContainer,
                    )
                }
                if (!side) Icon(Icons.Rounded.ChevronRight, null, tint = cs.onPrimaryContainer)
            }
        }
        SettingsGroup {
            for (page in SettingsPage.entries) {
                CategoryTile(page, summary(page, s, app), selected == page, !side) { onOpen(page) }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "secur-ify ${com.zr.securify.BuildConfig.GIT_SHA}",
            Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.labelSmall,
            color = cs.outline,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.navigationBarsPadding())
    }
}

@Composable
private fun CategoryTile(page: SettingsPage, summary: String, selected: Boolean, showArrow: Boolean, onTap: () -> Unit) {
    val look = lookOf(page)
    val bg by animateColorAsState(if (selected) look.color.copy(alpha = 0.16f) else Color.Transparent, label = "sel")
    Row(
        Modifier.fillMaxWidth().background(bg).clickable(onClick = onTap).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(look.color), contentAlignment = Alignment.Center) {
            Icon(look.icon, null, Modifier.size(22.dp), tint = Color.White)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(look.title, style = MaterialTheme.typography.bodyLarge, fontWeight = if (selected) FontWeight.Bold else null)
            Text(
                summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (showArrow) Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Rows in one rounded block, the way Android's own settings group them. */
@Composable
fun SettingsGroup(title: String? = null, content: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        if (title != null) {
            Text(
                title, Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelLarge, color = cs.primary,
            )
        }
        // No inner padding, so a highlighted row reaches the rounded edges.
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = cs.surfaceContainerLow) {
            Column { content() }
        }
    }
}

/** A row with an icon, a title, an optional line under it and something at the end. */
@Composable
fun SettingRow(
    icon: ImageVector?,
    title: String,
    subtitle: String? = null,
    onTap: (() -> Unit)? = null,
    below: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth()
            .then(if (onTap != null) Modifier.clickable(onClick = onTap) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(24.dp)) { if (icon != null) Icon(icon, null, tint = cs.onSurfaceVariant) }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = cs.onSurface)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            below?.invoke()
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

@Composable
fun SwitchRow(icon: ImageVector?, title: String, subtitle: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    SettingRow(icon, title, subtitle, onTap = { onChange(!checked) }) {
        Switch(checked, onChange)
    }
}

/** A row of choices where one is picked, like Material's segmented buttons. */
@Composable
fun <T> Segments(options: List<Pair<T, String>>, selected: T, icons: Map<T, ImageVector> = emptyMap(), onPick: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, (value, label) ->
            SegmentedButton(
                selected = value == selected,
                onClick = { onPick(value) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                icon = { icons[value]?.let { Icon(it, null, Modifier.size(18.dp)) } },
            ) { Text(label, maxLines = 1) }
        }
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
        SettingsPage.NETWORK -> SettingsGroup("Each kind of tab has its own way out") {
            Spacer(Modifier.height(8.dp))
            for (secureKind in listOf(false, true)) {
                val current = s.networkFor(secureKind)
                Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (secureKind) Icons.Outlined.Shield else Icons.Rounded.Public, null,
                            tint = if (secureKind) App.colors.secondary else App.colors.primary,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(if (secureKind) "Secure tabs" else "Normal tabs", style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(Modifier.height(8.dp))
                    Segments(
                        listOf("direct" to "Direct", "tor" to "Tor", "socks" to "SOCKS5", "http" to "HTTP"),
                        current,
                        mapOf("direct" to Icons.Rounded.Bolt, "tor" to Icons.Rounded.AltRoute),
                    ) { v -> network { if (secureKind) networkSecure = v else networkMode = v } }
                    Text(
                        when (current) {
                            "tor" -> if (secureKind) "Every secure tab gets its own Tor circuits, so sites see a different IP address in each."
                            else "Every site gets its own Tor circuit. Slower, and some sites ask for captchas."
                            "socks" -> "Goes through your SOCKS5 proxy (for example Orbot). Site names are looked up by the proxy."
                            "http" -> "Goes through your HTTP proxy."
                            else -> "Your own IP address. Site names are looked up with the DNS below."
                        },
                        Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
            }
            if (!Features.multiProfile && s.networkMode != s.networkSecure) {
                Text(
                    "This phone's WebView can't keep secure tabs apart, so every tab uses the safer of the two.",
                    Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.error,
                )
            }
            if (s.usesTor) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (model.torReady) Icons.Rounded.CheckCircle else Icons.Rounded.Sync, null,
                        tint = if (model.torReady) App.colors.secondary else cs.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            when (model.torStatus) {
                                "on" -> "Connected to Tor"
                                "failed" -> "Tor could not connect"
                                "starting" -> "Connecting to Tor (${model.torProgress}%)"
                                else -> "Tor is off"
                            },
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        if (!model.torReady) {
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(progress = { model.torProgress / 100f }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                    TextButton(
                        onClick = {
                            model.newIdentity()
                            ui.toast("New Tor circuits for new connections")
                        },
                        enabled = model.torReady,
                    ) { Text("New IPs") }
                }
                SwitchRow(
                    Icons.Rounded.CallSplit, "Own Tor circuit for each secure tab",
                    "Every secure tab shows sites a different IP. Normal tabs share one per site",
                    s.torPerTab,
                ) { v -> network { torPerTab = v } }
                SettingRow(null, "Change IPs automatically", below = {
                    Spacer(Modifier.height(8.dp))
                    Segments(listOf(0 to "Off", 5 to "5 min", 10 to "10 min", 30 to "30 min"), s.rotateMinutes) { v ->
                        network { rotateMinutes = v }
                    }
                })
            }
            if (s.usesProxy) ProxyForm { network(it) }
            if (s.networkMode == "direct" || s.networkSecure == "direct") {
                SettingRow(Icons.Outlined.Dns, "Encrypted DNS", DnsProviders.all[s.dns]?.first ?: s.dns, onTap = {
                    ui.launch { app.pickDns { network(it) } }
                })
            }
        }
        SettingsPage.SECURITY -> {
            SettingsGroup("Ads and trackers") {
                SwitchRow(
                    Icons.Rounded.Block, "Block ads and trackers",
                    "The same filter lists as Brave and uBlock Origin, with their page fixes. Hides ad boxes on pages too", s.blockTrackers,
                ) { v -> network { blockTrackers = v } }
                if (s.blockTrackers) {
                    AdBlockRows()
                    AdFilterRow()
                    AdAllowRow()
                }
                SwitchRow(Icons.Outlined.WebAssetOff, "Block pop-ups", "Windows a page opens on its own, and known pop-up ads", s.blockPopups) { v -> prefs { blockPopups = v } }
                if (s.blockPopups) {
                    SwitchRow(
                        Icons.Rounded.TouchApp, "Stop pop-ups from page taps",
                        "Tapping plain page content can't open another site in a new tab. Links and buttons still can", s.strictPopups,
                    ) { v -> prefs { strictPopups = v } }
                }
            }
            SettingsGroup("Privacy in every tab") {
                SwitchRow(Icons.Outlined.Cookie, "Block third-party cookies", null, s.blockThirdPartyCookies) { v ->
                    prefs { blockThirdPartyCookies = v }
                }
                SwitchRow(Icons.Rounded.LinkOff, "Remove tracking from links", "Strips utm_, fbclid, gclid and similar", s.stripTrackingParams) { v ->
                    prefs { stripTrackingParams = v }
                }
                SwitchRow(Icons.Rounded.Fingerprint, "Fingerprint noise in normal tabs too", "Secure tabs always have it", s.fingerprintAllTabs) { v ->
                    prefs { fingerprintAllTabs = v }
                }
            }
            SettingsGroup("Secure tabs") {
                SwitchRow(Icons.Outlined.Shield, "New tabs start in secure mode", null, s.newTabsSecure) { v -> s.update { newTabsSecure = v } }
                SwitchRow(
                    Icons.Outlined.VideocamOff, "Turn off WebRTC",
                    "Stops video-call tech from revealing your real IP. Video calls won't work.", s.blockWebRtcSecure,
                ) { v -> prefs { blockWebRtcSecure = v } }
                SwitchRow(Icons.Outlined.Place, "Fake location", "Sites that ask see ${s.locationName}", s.spoofLocationSecure) { v ->
                    prefs { spoofLocationSecure = v }
                }
                if (s.spoofLocationSecure) {
                    SettingRow(
                        Icons.Outlined.TravelExplore, "Pretend to be in",
                        "${s.locationName} (${"%.3f".format(Locale.US, s.latitude)}, ${"%.3f".format(Locale.US, s.longitude)})",
                        onTap = { ui.launch { app.pickPlace { prefs(it) } } },
                    )
                }
                SwitchRow(Icons.Outlined.Https, "HTTPS only", "Upgrades plain http links", s.httpsOnlySecure) { v -> prefs { httpsOnlySecure = v } }
                SwitchRow(
                    Icons.Rounded.Shield, "Use these in normal tabs too",
                    "Normal tabs also skip Safe Browsing lookups, block third-party cookies, turn off WebRTC, use the fake location and HTTPS only. They still keep their history, logins and site data. Applies to new tabs",
                    s.protectAllTabs,
                ) { v -> prefs { protectAllTabs = v } }
            }
            SettingsGroup("Extra blocking") {
                BlocklistRow()
            }
        }
        SettingsPage.PAGES -> {
            SettingsGroup("Browsing") {
                SwitchRow(Icons.Rounded.Refresh, "Pull down to refresh", "Pull down at the top of a page to reload it", s.pullToRefresh) { v ->
                    prefs { pullToRefresh = v }
                }
                SwitchRow(Icons.Outlined.ZoomIn, "Force zoom", "Pinch to zoom on pages that block it", s.forceZoom) { v -> prefs { forceZoom = v } }
                SwitchRow(Icons.Rounded.Javascript, "JavaScript", "Most sites need it. Applies to new tabs.", s.javaScript) { v -> prefs { javaScript = v } }
            }
            SettingsGroup("Display") {
                SwitchRow(Icons.Outlined.DarkMode, "Darken pages in dark mode", "Applies to new tabs", s.darkPages) { v -> prefs { darkPages = v } }
                SettingRow(Icons.Rounded.FormatSize, "Text size ${s.textZoom}%", below = {
                    Slider(
                        value = s.textZoom.toFloat(),
                        onValueChange = { v -> prefs { textZoom = v.toInt() } },
                        valueRange = 50f..200f,
                        steps = 14,
                    )
                })
            }
            SettingsGroup("Videos on pages") {
                SwitchRow(
                    Icons.Rounded.SmartDisplay, "Use Secur-ify web video player",
                    "Videos on pages get the app's player controls, with double tap to skip and snap picture",
                    s.videoControls,
                ) { v -> prefs { videoControls = v } }
                if (s.videoControls) {
                    SwitchRow(
                        Icons.Rounded.Movie, "Seek preview",
                        "Frames on the seek bar. Uses extra data, and works on plain video files only", s.videoPeek,
                    ) { v -> prefs { videoPeek = v } }
                }
            }
            SettingsGroup("Uploading pictures") {
                SwitchRow(Icons.Outlined.PhotoSizeSelectLarge, "Offer smaller uploads", "The picker offers Add smaller, saved again at ${s.uploadQuality}% quality", s.shrinkUploads) { v ->
                    prefs { shrinkUploads = v }
                }
                if (s.shrinkUploads) {
                    SettingRow(null, "Picture quality ${s.uploadQuality}%", below = {
                        Slider(
                            value = s.uploadQuality.toFloat(),
                            onValueChange = { v -> prefs { uploadQuality = v.toInt() } },
                            valueRange = 30f..95f,
                            steps = 12,
                        )
                    })
                }
                SwitchRow(
                    Icons.Outlined.PhotoSizeSelectLarge, "File sizes on picker tiles",
                    "Shows each picture's size on its tile when a page asks for a photo", s.pickerSizes,
                ) { v -> s.update { pickerSizes = v } }
            }
        }
        SettingsPage.LOOK -> SettingsGroup {
            SettingRow(Icons.Outlined.Palette, "Theme", below = {
                Spacer(Modifier.height(8.dp))
                Segments(listOf(0 to "System", 1 to "Light", 2 to "Dark"), s.themeMode) { v -> s.update { themeMode = v } }
            })
            SettingRow(Icons.Outlined.ColorLens, "Accent colour", below = {
                Spacer(Modifier.height(10.dp))
                AccentPicker(s.accent) { i -> prefs { accent = i } }
                Spacer(Modifier.height(4.dp))
            })
            SettingRow(Icons.Rounded.Search, "Search engine", UrlUtil.engineName(s.searchEngine), onTap = { ui.launch { app.pickEngine() } })
            SwitchRow(
                Icons.Rounded.Search, "Search suggestions",
                "Shows popular searches as you type, from your search engine. Never in secure tabs", s.searchSuggestions,
            ) { v -> s.update { searchSuggestions = v } }
            SettingRow(
                Icons.Rounded.Wallpaper, "Home background", if (s.homeBackground == null) "Plain" else "Your photo",
                onTap = { app.showBackgroundSheet() },
            )
            SwitchRow(
                Icons.Rounded.Apps, "Site icons on shortcuts",
                "Loads each home shortcut's icon from the site, over your chosen network", s.siteIcons,
            ) { v -> s.update { siteIcons = v } }
            SettingRow(
                Icons.Outlined.DashboardCustomize, "Home widgets",
                "Hold an empty spot on the home screen, or tap its edit button, to move, resize and add widgets",
                trailing = {
                    TextButton(onClick = { s.update { homeLayout = "" } }, enabled = s.homeLayout.isNotEmpty()) { Text("Reset") }
                },
            )
        }
        SettingsPage.LAYOUT -> {
            SettingsGroup("Toolbar") {
                if (!tablet) {
                    SwitchRow(
                        Icons.Outlined.CallToAction, "Bottom navigation bar",
                        "Back, Home, New tab, your tabs and the menu sit at the bottom, in thumb reach", s.bottomBar,
                    ) { v -> s.update { bottomBar = v } }
                }
                SwitchRow(
                    Icons.Rounded.Swipe, "Swipe the address bar to change tabs",
                    "Swipe left or right for the next tab, down to see them all", s.swipeTabs,
                ) { v -> s.update { swipeTabs = v } }
                SettingRow(
                    Icons.Rounded.Tune, "Top bar buttons",
                    s.barButtons.mapNotNull { BarButtons.byId(it)?.label }.ifEmpty { listOf("None") }.joinToString(", "),
                    onTap = { app.editTopBar() },
                )
                SettingRow(
                    Icons.Rounded.EditNote, "Menu", "Tap the pencil in the menu to move, hide or rename items. The floating menu keeps its own order",
                    trailing = {
                        TextButton(
                            onClick = {
                                s.update { menuOrder = emptyList(); menuHidden = emptySet(); menuLabels = emptyMap(); floatMenuOrder = emptyList(); floatMenuHidden = emptySet(); floatMenuLabels = emptyMap() }
                                ui.toast("Menu is back to how it started")
                            },
                            enabled = s.menuOrder.isNotEmpty() || s.menuHidden.isNotEmpty() || s.menuLabels.isNotEmpty() ||
                                s.floatMenuOrder.isNotEmpty() || s.floatMenuHidden.isNotEmpty() || s.floatMenuLabels.isNotEmpty(),
                        ) { Text("Reset") }
                    },
                )
            }
            SettingsGroup("Menus") {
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
                    Icons.Rounded.Folder, "Save new bookmarks in the last folder",
                    "New bookmarks go to the folder you last moved one into from the Added to bookmarks notice", s.bookmarkLastFolder,
                ) { v -> s.update { bookmarkLastFolder = v } }
                SettingRow(Icons.Rounded.Bookmarks, "Show the bookmark bar", "Under the address bar, like on a computer", below = {
                    Spacer(Modifier.height(8.dp))
                    Segments(listOf("always" to "Always", "tablet" to "Tablets", "off" to "Off"), s.bookmarkBar) { v -> s.update { bookmarkBar = v } }
                })
            }
            SettingsGroup("Split panes") {
                if (tablet) {
                    SwitchRow(
                        Icons.Rounded.Tab, "Tab strip above each pane",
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
                        Icons.Rounded.GridView, "All tabs button in the tab strip",
                        "Turn off if you open all tabs by swiping down on the address bar", s.stripTabsButton,
                    ) { v -> s.update { stripTabsButton = v } }
                }
                SwitchRow(
                    Icons.Outlined.VerticalSplit, "Live resize of split panes",
                    "Off: show an outline while you drag a divider, then resize when you let go. Smoother with heavy pages", s.liveResize,
                ) { v -> s.update { liveResize = v } }
            }
        }
        SettingsPage.SPEED -> SettingsGroup {
            SwitchRow(
                Icons.Rounded.Bolt, "High refresh rate",
                "Keeps the screen at its fastest rate, like 120 Hz, even on a still page. Uses much more battery; when off, Android speeds up only while things move", s.highRefresh,
            ) { v -> s.update { highRefresh = v } }
        }
        SettingsPage.TABS -> SettingsGroup {
            SwitchRow(Icons.Rounded.Tab, "Open links in the background", "A link opened in a new tab waits behind this one", s.newTabsInBackground) { v ->
                prefs { newTabsInBackground = v }
            }
            SwitchRow(Icons.Rounded.Close, "Closing the last tab closes the app", "Off: a fresh tab opens instead", s.lastTabCloses) { v ->
                prefs { lastTabCloses = v }
            }
            SwitchRow(Icons.Rounded.Restore, "Reopen normal tabs on start", "Secure tabs are never reopened", s.restoreTabs) { v ->
                s.update { restoreTabs = v }
            }
            SwitchRow(Icons.Rounded.History, "Save history of normal tabs", null, s.history) { v -> s.update { history = v } }
        }
        SettingsPage.DOWNLOADS -> {
            SettingsGroup {
                SettingRow(
                    Icons.Rounded.DownloadDone, "Saved to your phone",
                    "Every file also lands in Download/secur-ify, where your gallery and file apps see it",
                )
                SettingRow(
                    Icons.Rounded.Speed, "Connections per download",
                    "Big files come down in several parts at once when the site allows it. More is usually faster",
                    below = {
                        androidx.compose.foundation.layout.Row(
                            Modifier.padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            for (n in listOf(1, 2, 4, 8)) {
                                androidx.compose.material3.FilterChip(
                                    s.downloadThreads == n, { prefs { downloadThreads = n } },
                                    { Text(if (n == 1) "1" else "$n") },
                                )
                            }
                        }
                    },
                )
            }
            SettingsGroup("Videos") {
                SwitchRow(
                    Icons.Rounded.VideoLibrary, "Video downloads",
                    "Save videos from pages in the quality you pick. Hold a video, or tap its download button. Protected (DRM) and YouTube videos can't be saved. Applies to pages you open or reload",
                    s.videoDownload,
                ) { v -> prefs { videoDownload = v } }
                if (s.videoDownload) {
                    SwitchRow(
                        Icons.Rounded.Download, "Download button on videos",
                        "A small round button on the top right of each video", s.videoButton,
                    ) { v -> prefs { videoButton = v } }
                    if (s.videoButton) {
                        SwitchRow(
                            Icons.Rounded.Fullscreen, "Button on full-screen videos",
                            "Off hides it while a video fills the screen", s.videoButtonFullscreen,
                        ) { v -> prefs { videoButtonFullscreen = v } }
                    }
                }
            }
            SettingsGroup("Apps that open your files") {
                if (s.openWith.isEmpty()) {
                    SettingRow(
                        Icons.Rounded.Apps, "No default apps yet",
                        "When you open a file, pick an app and turn on Always to open that kind of file with it",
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
                        Icons.Rounded.Apps, fileKindLabel(kind), "Opens in $label",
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
        Icons.Outlined.CloudDownload, "Ad filter lists",
        if (rules == 0) "Not downloaded yet. Tap to get them" else "%,d rules · updated %s".format(rules,
            java.text.SimpleDateFormat("d MMM", Locale.getDefault()).format(java.util.Date(updated))),
        onTap = if (busy) null else ({
            app.ui.launch {
                busy = true
                try {
                    val n = (app.model.native.call("adFilterUpdate") as? Number)?.toInt() ?: 0
                    app.ui.toast("Ad filter lists updated: %,d rules".format(n))
                } catch (_: Exception) {
                    app.ui.toast("Couldn't download the filter lists")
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
        Icons.Outlined.GppBad, "Sites without ad blocking",
        if (n == 0) "None. Use the Ad blocker button in the menu to turn it off for a site" else if (n == 1) "1 site" else "$n sites",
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
        Text("Sites without ad blocking", Modifier.padding(start = 24.dp, end = 24.dp, bottom = 4.dp), style = MaterialTheme.typography.titleLarge)
        Text(
            "Ads, trackers and hiding rules are left alone on these sites and their subdomains. Reload a page to see the change.",
            Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
        )
        for (site in s.adAllowSites) {
            SettingRow(Icons.Outlined.Public, site, trailing = {
                IconButton({ save(s.adAllowSites - site) }) { Icon(Icons.Outlined.DeleteOutline, "Remove $site") }
            })
        }
        SheetRow(Icons.Rounded.Add, "Add a site") {
            app.ui.launch {
                val typed = app.ui.prompt("Site to leave alone", hint = "For example example.com")?.trim() ?: return@launch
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
        Icons.Outlined.CloudDownload, "Extra tracker list (optional)",
        "Most people don't need this: the filter lists above already cover known trackers. Adds a hosts list such as StevenBlack's, kept on your phone",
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
                    app.ui.toast("Tracker list updated: $count sites")
                } catch (_: Exception) {
                    app.ui.toast("Could not download the list")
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
                        app.ui.toast("Using the built-in list only")
                    }
                }) { Icon(Icons.Outlined.DeleteOutline, "Remove downloaded list") }
            }
        },
    )
}

/** Round swatches, one per accent. The app recolours as soon as one is picked. */
@Composable
fun AccentPicker(selected: Int, onPick: (Int) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val cs = MaterialTheme.colorScheme
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Accents.all.forEachIndexed { i, a ->
            val ring by animateColorAsState(if (i == selected) cs.onSurface else Color.Transparent, tween(200), label = "ring")
            Box(
                Modifier.size(42.dp).border(2.dp, ring, CircleShape).padding(3.dp).clip(CircleShape).background(a.gradient)
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPick(i)
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (i == selected) Icon(Icons.Rounded.Check, a.name, Modifier.size(20.dp), tint = Color.White)
            }
        }
    }
}
