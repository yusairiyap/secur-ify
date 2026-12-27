package com.zr.securify.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material.icons.rounded.Javascript
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isFinite
import androidx.compose.ui.unit.sp
import com.zr.securify.data.ThemeArea
import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.App
import com.zr.securify.core.UrlUtil
import com.zr.securify.data.Ink
import com.zr.securify.ext.Addon
import com.zr.securify.ext.Crx
import com.zr.securify.ext.Ext
import com.zr.securify.ext.ExtShelf
import com.zr.securify.ext.ScriptMeta
import com.zr.securify.ext.UserScript
import java.text.DateFormat
import java.util.Date

const val CHROME_STORE = "https://chromewebstore.google.com/category/extensions"
const val SCRIPT_SITE = "https://greasyfork.org/scripts"

/** An extension's picture as its button shows it on [tab], or a script's letter. */
@Composable
fun AddonIcon(a: Addon, size: Dp, tab: BrowserTab? = null) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val picture: ImageBitmap? = if (a is Ext) app.host.ext.picture(a, tab?.id) else a.icon
    val tint = if (a.on) 1f else 0.4f
    if (picture != null) Image(picture, null, Modifier.size(size).clip(RoundedCornerShape(size * 0.2f)).alpha(tint))
    else Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(if (a is Ext) cs.secondaryContainer else cs.tertiaryContainer).alpha(tint), contentAlignment = Alignment.Center) {
        Text(a.name.trim().take(1).uppercase(), fontSize = (size.value * 0.5f).sp, lineHeight = (size.value * 0.6f).sp, fontWeight = FontWeight.Bold, color = if (a is Ext) cs.onSecondaryContainer else cs.onTertiaryContainer)
    }
}

/** An extension's button with its number on it. [onTap] gets where it is, for what opens beside it. */
@Composable
fun AddonButton(a: Addon, size: Dp, tab: BrowserTab, touch: Dp = size + 8.dp, badge: Boolean = true, onHold: (() -> Unit)? = null, onTap: (Rect) -> Unit) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    var at by remember { mutableStateOf(Rect.Zero) }
    val text = if (badge && a is Ext && a.on) app.host.ext.badge(a, tab.id) else ""
    val dim = a is Ext && !app.host.ext.enabled(a, tab.id) || !app.host.ext.runs(a, tab.secure)
    Box(
        // The light under a finger is round by itself; clipping here would cut the number off.
        Modifier.size(touch).onGloballyPositioned { at = it.boundsInWindow() }.rightHold(onHold ?: { app.showAddon(a) })
            .combinedClickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, androidx.compose.material3.ripple(bounded = false, radius = touch / 2), role = Role.Button, onLongClick = onHold ?: { app.showAddon(a) }, onClick = { onTap(at) })
            .semantics { contentDescription = a.name + if (text.isEmpty()) "" else ", $text" },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.alpha(if (dim) 0.4f else 1f)) { AddonIcon(a, size, tab) }
        if (text.isNotEmpty()) {
            val back = (a as? Ext)?.let { app.host.ext.badgeColor(it, tab.id) }?.let { Color(it).copy(alpha = 1f) } ?: cs.primary
            Text(
                text, Modifier.align(Alignment.BottomEnd).clip(RoundedCornerShape(5.dp)).background(back).padding(horizontal = 3.dp),
                fontSize = 9.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, color = if (back == cs.primary) cs.onPrimary else Color(Ink.on(back.toArgbInt())),
            )
        }
    }
}

private fun Color.toArgbInt() = android.graphics.Color.argb(alpha, red, green, blue)

/** Settings > Extensions. */
fun AppState.openExtensions() = ui.launch {
    addons.shut?.invoke()
    ui.screen<Unit>(area = ThemeArea.SETTINGS) { SettingsPageScreen(SettingsPage.EXTENSIONS) { close() } }
}

private fun AppState.openSite(url: String) { ui.closeAll(); model.newTab(url = url, secure = false) }

/** Settings > Extensions: everything added, and where to get more. */
@Composable
fun ExtensionGroups() {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val a = app.addons
    if (!app.host.ext.works) SettingsGroup { SettingRow(Icons.Rounded.ReportProblem, "Update Android System WebView", help = "This phone's version is too old") }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BigWay(Icons.Rounded.Storefront, "Chrome store", Modifier.weight(1f)) { app.openSite(CHROME_STORE) }
        BigWay(Icons.Rounded.Search, "Find scripts", Modifier.weight(1f)) { app.openSite(SCRIPT_SITE) }
        BigWay(Icons.Rounded.FileOpen, "From a file", Modifier.weight(1f)) { a.addFile() }
    }
    SettingsGroup { SettingRow(Icons.Rounded.Science, "Some may not work yet", help = "Both extensions and scripts") }
    if (ExtShelf.missing.isNotEmpty()) SettingsGroup("From your backup") {
        for ((id, name) in ExtShelf.missing.toList()) SettingRow(Icons.Rounded.CloudDownload, name, onTap = { a.add(id, edge = false) }, help = "Tap to download it again") {
            if (id in a.busy) Busy() else IconButton({ ExtShelf.forget(id) }) { Icon(Icons.Outlined.DeleteOutline, "Forget $name", tint = cs.onSurfaceVariant) }
        }
    }
    SettingsGroup("Extensions") {
        if (ExtShelf.exts.isEmpty()) SettingsTile { Text("None yet", style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant) }
        for (e in ExtShelf.exts.toList()) androidx.compose.runtime.key(e.id) { AddonRow(e) }
    }
    SettingsGroup("Scripts") {
        for (s in ExtShelf.scripts.toList()) androidx.compose.runtime.key(s.id) { AddonRow(s) }
        SettingRow(Icons.Rounded.Add, "Write a script", onTap = { app.editScript(null) }, help = "Starts with this page's address")
    }
    if (!ExtShelf.empty) SettingsGroup {
        SettingRow(
            Icons.Rounded.Update, "Check for updates", onTap = { a.update() }, help = "Also checks once a day",
            value = if (a.checking || ExtShelf.checked == 0L) null else DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(ExtShelf.checked)),
            trailing = if (a.checking) ({ Busy() }) else null,
        )
    }
}

@Composable
private fun Busy() = CircularProgressIndicator(Modifier.padding(horizontal = 12.dp).size(22.dp), strokeWidth = 2.5.dp)

@Composable
private fun BigWay(icon: ImageVector, label: String, modifier: Modifier, onTap: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier.clip(RoundedCornerShape(24.dp)).background(cs.primaryContainer).clickable(role = Role.Button, onClick = onTap).padding(horizontal = 6.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(26.dp), tint = cs.onPrimaryContainer)
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = cs.onPrimaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

@Composable
private fun AddonRow(x: Addon) {
    val app = LocalApp.current
    val trouble = x.id in app.addons.waiting
    SettingRow(
        null, x.name, onTap = { app.showAddon(x) },
        subtitle = if (trouble) "Update wants your OK" else if (x is UserScript) x.meta.where else null,
        help = if (x is Ext) x.about.ifEmpty { null }?.let { if (it.length > 90) it.take(88).trimEnd() + "…" else it } else null,
        art = { AddonIcon(x, 40.dp) },
    ) { AppSwitch(x.on) { app.addons.turn(x, it) } }
}

/** Everything about one extension or script, and what can be changed. */
fun AppState.showAddon(x: Addon) {
    addons.shut?.invoke()
    ui.closePopups()
    ui.launch { ui.sheet<Unit>(area = ThemeArea.SETTINGS) { AddonPanel(x) } }
}

@Composable
private fun OverlayScope.AddonPanel(first: Addon) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    @Suppress("UNUSED_VARIABLE") val fresh = ExtShelf.stamp
    // An update puts a newer one in its place while this is open.
    val x = (if (first is Ext) ExtShelf.ext(first.id) else ExtShelf.script(first.id)) ?: first
    val tab = app.model.focusedTab
    val site = if (tab.showHome || tab.veiled || !tab.url.startsWith("http")) "" else UrlUtil.host(tab.url)
    val a = app.addons
    Panel(Icons.Rounded.Extension, x.name, "Version ${x.version}", lead = { AddonIcon(x, 44.dp) }, actions = { AppSwitch(x.on) { a.turn(x, it) } }) {
        if (x.about.isNotEmpty()) Text(x.about, Modifier.padding(horizontal = 28.dp, vertical = 4.dp), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
        if (x is Ext || x is UserScript) SettingsGroup {
            if (x is Ext) {
                SettingRow(Icons.Rounded.TouchApp, "Open", onTap = { close(); app.tapAddon(x, null) }, help = "Same as tapping its icon")
                x.manifest.options?.let { p -> SettingRow(Icons.Rounded.Tune, "Its settings", onTap = { app.openExtPage(x, p) }, help = "The page it brings along") }
            } else if (x is UserScript) {
                SettingRow(Icons.Rounded.Code, "Edit", onTap = { close(); app.editScript(x) }, value = if (x.edited) "Changed" else null, help = "Your changes stop its updates")
                SettingRow(Icons.Outlined.Public, "Runs on", value = x.meta.where, help = "The @match lines decide this")
            }
        }
        SettingsGroup("Where") {
            if (site.isNotEmpty()) SwitchRow(Icons.Outlined.Public, "On $site", "Off: it leaves this site alone", !x.offOn(tab.url)) { on ->
                a.change(x) { x.off = if (on) x.off.filterNot { site == it || site.endsWith(".$it") } else x.off + site }
            }
            SwitchRow(Icons.Rounded.Shield, "In secure tabs", if (x is Ext) "Its own traffic doesn't use Tor" else "It could tell who you are", x.secure) { v -> a.change(x) { x.secure = v } }
            SwitchRow(Icons.Rounded.Widgets, "In the widget", "Its icon in the extensions widget", x.pinned) { v -> x.pinned = v; ExtShelf.save() }
        }
        val asks = if (x is Ext) x.manifest.asks().map { it.words to it.strong } else (x as UserScript).let { scriptAsks(it.meta) }
        if (asks.isNotEmpty()) SettingsGroup("It can") { SettingsTile { AskLines(asks) } }
        if (x is UserScript && x.allowed.isNotEmpty()) SettingsGroup("You let it use") {
            for (h in x.allowed.sorted()) SettingRow(Icons.Outlined.Public, h) { IconButton({ x.allowed = x.allowed - h; ExtShelf.save() }) { Icon(Icons.Rounded.LinkOff, "Stop $h", tint = cs.onSurfaceVariant) } }
        }
        val gaps = if (x is Ext) x.manifest.gaps() + (if (x.bigLists) listOf("Its long block lists are left to secur-ify") else emptyList()) else emptyList()
        if (gaps.isNotEmpty()) SettingsGroup("Not in secur-ify") { SettingsTile { AskLines(gaps.map { it to false }, Icons.Outlined.Info) } }
        if (x.log.isNotEmpty()) SettingsGroup("Problems") {
            SettingsTile {
                for (l in x.log.take(5)) Text(l, Modifier.fillMaxWidth().clickable { app.copyText(l, "Message") }.padding(vertical = 4.dp), style = Mono, maxLines = 4, overflow = TextOverflow.Ellipsis)
                TextButton({ x.log.clear() }) { Text("Clear") }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton({ app.ui.launch { if (a.remove(x)) close() } }) {
                Icon(Icons.Outlined.DeleteOutline, null, Modifier.size(18.dp), tint = cs.error)
                Spacer(Modifier.width(6.dp))
                Text("Remove", color = cs.error)
            }
            if (x.id in a.waiting) Button({ a.update() }) { Text("Update") } else TextButton({ close() }) { Text("Done") }
        }
    }
}

@Composable
private fun AskLines(list: List<Pair<String, Boolean>>, plain: ImageVector = Icons.Rounded.Check) {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for ((words, strong) in list) Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (strong) Icons.Rounded.Visibility else plain, null, Modifier.size(20.dp), tint = if (strong) carefulColor() else cs.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Text(words, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private fun scriptAsks(m: ScriptMeta): List<Pair<String, Boolean>> = buildList {
    add((if (m.where == "Every site") "Read and change every page you open" else "Read and change ${m.where}") to true)
    if (m.grants.any { it.endsWith("xmlhttpRequest", true) }) add("Send and get data" + (m.connects.filter { it != "*" && it != "self" }.take(2).joinToString(", ").let { if (it.isEmpty()) "" else " from $it" }) to true)
    if (m.grants.any { it.endsWith("setClipboard") }) add("Copy things for you" to false)
    if (m.grants.any { it.endsWith("openInTab") }) add("Open tabs" to false)
    if (m.grants.any { it.endsWith("download", true) }) add("Download files" to false)
}

/** Shows what an extension wants before it's added. */
suspend fun AppState.askToAdd(r: ExtShelf.Ready): Boolean {
    val old = ExtShelf.ext(r.id)
    return addSheet(
        r.manifest.name, "Version ${r.manifest.version}", r.manifest.about, r.icon, r.manifest.asks().map { it.words to it.strong }, r.manifest.gaps(),
        when { old != null -> "Update"; else -> "Add" }, if (r.store == null) "From a file, so nobody checked it" else null, null,
    )
}

suspend fun AppState.askToAdd(code: String, m: ScriptMeta, old: UserScript?): Boolean =
    addSheet(m.name, listOf("Version ${m.version}", m.author).filter { it.isNotBlank() }.joinToString(" · "), m.about, null, scriptAsks(m), emptyList(), if (old != null) "Update" else "Add", if (old?.edited == true) "This replaces your changes" else null, code)

private suspend fun AppState.addSheet(name: String, detail: String, about: String, icon: ImageBitmap?, asks: List<Pair<String, Boolean>>, gaps: List<String>, yes: String, warn: String?, code: String?): Boolean =
    ui.sheet<Boolean>(area = ThemeArea.SETTINGS) {
        val app = LocalApp.current
        val cs = MaterialTheme.colorScheme
        Panel(
            Icons.Rounded.Extension, name, detail,
            lead = { if (icon != null) Image(icon, null, Modifier.size(44.dp).clip(RoundedCornerShape(10.dp))) else SettingIcon(if (code != null) Icons.Rounded.Javascript else Icons.Rounded.Extension, on = true, size = 44.dp) },
            actions = { BetaTag() },
            footer = {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                    if (code != null) TextButton({ app.ui.launch { app.ui.sheet<Unit> { Column(Modifier.fillMaxHeight(panelShare(0.9f))) { CodeView(code, "js", "script.user.js") } } } }) { Text("See the code") }
                    Spacer(Modifier.weight(1f))
                    TextButton({ close(false) }) { Text("Cancel") }
                    Button({ close(true) }) { Text(yes) }
                }
            },
        ) {
            if (about.isNotEmpty()) Text(about, Modifier.padding(horizontal = 28.dp, vertical = 4.dp), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, maxLines = 5, overflow = TextOverflow.Ellipsis)
            if (warn != null) SettingsGroup { SettingRow(Icons.Rounded.ReportProblem, warn) }
            if (asks.isNotEmpty()) SettingsGroup("It can") { SettingsTile { AskLines(asks) } }
            if (gaps.isNotEmpty()) SettingsGroup("Not in secur-ify") { SettingsTile { AskLines(gaps.map { it to false }, Icons.Outlined.Info) } }
        }
    } == true

/** On a store's page for an extension, or a script's own address: a button that adds it. */
@Composable
fun StoreButton(tab: BrowserTab, modifier: Modifier) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val id = remember(tab.url) { Crx.storeId(tab.url) }
    val script = remember(tab.url) { ScriptMeta.isLink(tab.url) }
    if (tab.showHome || id == null && !script) return
    val have = id?.let { ExtShelf.ext(it) }
    val busy = (id ?: tab.url) in app.addons.busy
    Surface(
        onClick = { if (!busy) { if (have != null) app.showAddon(have) else if (id != null) app.addons.add(id, Crx.fromEdge(tab.url), tab) else app.addons.addScript(tab.url, tab) } },
        modifier = modifier.padding(20.dp), shape = CircleShape, color = if (have != null) cs.secondaryContainer else cs.primary, contentColor = if (have != null) cs.onSecondaryContainer else cs.onPrimary, shadowElevation = 8.dp,
    ) {
        Row(Modifier.height(56.dp).padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp, color = cs.onPrimary)
            else Icon(if (have != null) Icons.Rounded.Check else if (script) Icons.Rounded.Javascript else Icons.Rounded.Extension, null)
            Spacer(Modifier.width(12.dp))
            AnimatedContent(if (have != null) "Added" else if (busy) "Getting it" else "Add to secur-ify", label = "add") { Text(it, style = MaterialTheme.typography.titleMedium) }
        }
    }
}

/** Everything that can be tapped here: extensions as big icons, then this page's scripts and their commands. */
fun AppState.showAddonMenu(at: Rect?, menu: Boolean = false) {
    addons.shut?.invoke()
    ui.closePopups()
    val tablet = minOf(activity.resources.configuration.screenWidthDp, activity.resources.configuration.screenHeightDp) >= 600
    ui.launch {
        if (tablet) ui.popup<Unit>(under(at)) {
            Surface(Modifier.width(300.dp), shape = RoundedCornerShape(22.dp), color = App.colors.sheet, shadowElevation = 14.dp) {
                Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()).padding(vertical = 10.dp)) { AddonMenu(at) }
            }
        }
        // From the menu it takes the menu's place at the bottom, like Bookmarks and Downloads do.
        else if (menu) ui.sheet<Unit> { Panel(Icons.Rounded.Extension, "Extensions", actions = { BetaTag() }) { AddonMenu(null) } }
        else ui.screen<Unit>(Enter.FADE, transparent = true) {
            val rows = (ExtShelf.exts.size + 3) / 4
            val scripts = ExtShelf.scripts.count { app(this@showAddonMenu, it) } + host.ext.menus[model.focusedTab.id].orEmpty().size
            SlideDown({ SettingIcon(Icons.Rounded.Extension, on = true, size = 32.dp) }, "Extensions", body = (if (ExtShelf.empty) 330 else 64 + rows.coerceAtLeast(if (scripts == 0) 1 else 0) * 100 + scripts * 60).dp, actions = { BetaTag(Modifier.padding(end = 12.dp)) }) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { AddonMenu(null) }
            }
        }
    }
}

private fun app(s: AppState, u: UserScript) = s.addons.where(s.model.focusedTab, u)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OverlayScope.AddonMenu(at: Rect?) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val tab = app.model.focusedTab
    if (ExtShelf.empty) EmptyState(Icons.Rounded.Extension, "No extensions yet", "Get them from the Chrome store", Modifier.offset(y = (-16).dp))
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 10.dp), maxItemsInEachRow = 4) {
        for (e in ExtShelf.exts) Column(
            Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).rightHold { close(); app.showAddon(e) }.combinedClickable(role = Role.Button, onLongClick = { close(); app.showAddon(e) }, onClick = { close(); app.tapAddon(e, at) }).padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AddonButton(e, 40.dp, tab, 52.dp, onHold = { close(); app.showAddon(e) }) { close(); app.tapAddon(e, at ?: it) }
            Text(e.name, Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelSmall, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
        // Keeps a short last row in line with the ones above.
        repeat((4 - ExtShelf.exts.size % 4) % 4) { Spacer(Modifier.weight(1f)) }
    }
    val commands = app.host.ext.menus[tab.id].orEmpty()
    for (s in ExtShelf.scripts) {
        if (!app.addons.where(tab, s) && !(s.on.not() && com.zr.securify.ext.UrlRules.hits(s.meta.rules, tab.url))) continue
        Row(Modifier.fillMaxWidth().clickable { close(); app.showAddon(s) }.heightIn(min = 56.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            AddonIcon(s, 32.dp)
            Spacer(Modifier.width(14.dp))
            Text(s.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            AppSwitch(s.on) { app.addons.turn(s, it) }
        }
        for (c in commands.filter { it.script === s }) Row(
            Modifier.fillMaxWidth().clickable { close(); app.host.ext.run(c) }.heightIn(min = 44.dp).padding(start = 66.dp, end = 20.dp), verticalAlignment = Alignment.CenterVertically,
        ) { Text(c.name, style = MaterialTheme.typography.bodyMedium, color = cs.primary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton({ close(); app.openSite(CHROME_STORE) }) { Icon(Icons.Rounded.Storefront, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Chrome store") }
        TextButton({ close(); app.openExtensions() }) { Icon(Icons.Rounded.Settings, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Manage") }
    }
}

/** The extensions widget: as many icons as fit, each opening its own popup, and a puzzle piece for all of them. */
@Composable
internal fun ExtensionsFace(w: com.zr.securify.data.ToolWidget, floating: Boolean, scale: Float) {
    val app = LocalApp.current
    val tab = app.model.focusedTab
    val cs = MaterialTheme.colorScheme
    val room = LocalFaceRoom.current
    val list = ExtShelf.exts.filter { it.pinned && it.on } + ExtShelf.scripts.filter { it.pinned && it.on && app.host.ext.menus[tab.id].orEmpty().any { c -> c.script === it } }
    val icon = (if (floating) 28 else 22).dp * scale
    val each = icon + (if (floating) 10 else 8).dp
    // The puzzle piece keeps its place, since it's the way to the ones that don't fit.
    val fit = if (room.isFinite) ((room - 8.dp - each) / each).toInt().coerceIn(0, 6) else if (floating) 6 else 4
    var at by remember { mutableStateOf(Rect.Zero) }
    Row(Modifier.heightIn(min = (if (floating) 44 else 34).dp * scale).padding(horizontal = 4.dp).onGloballyPositioned { at = it.boundsInWindow() }, verticalAlignment = Alignment.CenterVertically) {
        for (a in list.take(fit)) androidx.compose.runtime.key(a.id) {
            AddonButton(a, icon, tab, each, w.flag("badge", true)) { r -> if (a is Ext) app.tapAddon(a, r) else app.showAddonMenu(at) }
        }
        Box(Modifier.size(each).clip(CircleShape).clickable(role = Role.Button) { app.showAddonMenu(at) }, contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Extension, "All extensions", Modifier.size(icon * 0.86f), tint = cs.primary)
        }
        if (list.isEmpty() && !room.isFinite) Text("Extensions", Modifier.padding(end = 6.dp), style = MaterialTheme.typography.labelMedium)
    }
}
