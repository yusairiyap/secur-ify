package com.zr.securify.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.MotionPhotosOff
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.InvertColorsOff
import androidx.compose.material.icons.rounded.FilterBAndW
import androidx.compose.material.icons.rounded.BorderAll
import androidx.compose.material.icons.rounded.FormatPaint
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material.icons.rounded.CodeOff
import androidx.compose.material.icons.rounded.DevicesFold
import androidx.compose.material.icons.rounded.TabletMac
import androidx.compose.material.icons.rounded.TabletAndroid
import androidx.compose.material.icons.rounded.LaptopMac
import androidx.compose.material.icons.rounded.PhoneIphone
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.LaptopWindows
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.SignalCellularAlt2Bar
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.zr.securify.dev.DeviceSize
import com.zr.securify.dev.NetKind
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zr.securify.browser.BrowserTab
import com.zr.securify.dev.Agent
import com.zr.securify.dev.DEVICES
import com.zr.securify.dev.DevSession
import com.zr.securify.dev.PageFile
import com.zr.securify.dev.Throttle

// The smaller pages of the developer tools: screen sizes and test conditions, files, storage, checks.

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(content: @Composable () -> Unit) = FlowRow(
    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
) { content() }

/** Lays the page out for other screens, and makes it live with slower or stranger conditions. */
@Composable
fun DevDevice(tab: BrowserTab, s: DevSession) {
    val app = LocalApp.current
    val now = app.dev.sizes[tab.id]
    fun set(t: TestSize?) = app.dev.setSize(tab.id, t)
    DevScroll {
        Fold("Screen size", icon = Icons.Rounded.AspectRatio, actions = {
            if (now != null) {
                IconButton({ set(now.turned) }) { Icon(Icons.Rounded.ScreenRotation, "Turn it", Modifier.size(19.dp)) }
                IconButton({ set(null) }) { Icon(Icons.Rounded.RestartAlt, "Back to the pane's own size", Modifier.size(19.dp)) }
            }
        }) {
            var w by remember(now) { mutableStateOf(now?.width?.toString().orEmpty()) }
            var h by remember(now) { mutableStateOf(now?.height?.toString().orEmpty()) }
            fun apply() {
                val x = w.toIntOrNull() ?: return
                val y = h.toIntOrNull() ?: return
                // Bigger than this and the phone runs out of memory drawing it.
                set(TestSize("Your size", x.coerceIn(200, 2560), y.coerceIn(200, 2560)))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                SmallField(w, { v -> w = v.filter { it.isDigit() }.take(4) }, "Width", Modifier.width(92.dp), number = true, action = ImeAction.Next)
                Text("×", Modifier.padding(horizontal = 8.dp))
                SmallField(h, { v -> h = v.filter { it.isDigit() }.take(4) }, "Height", Modifier.width(92.dp), number = true, action = ImeAction.Done) { apply() }
                IconButton({ apply() }) { Icon(Icons.Rounded.Check, "Use this size") }
            }
            Chips {
                SmallChip("Fill the pane", now == null, icon = Icons.Rounded.FitScreen) { set(null) }
                for (d in DEVICES) SmallChip("${d.name}  ${d.width} × ${d.height}", now?.name == d.name, icon = d.icon) { set(TestSize(d.name, d.width, d.height)) }
            }
            Text(
                "The page is really laid out at this size, then shrunk to fit",
                Modifier.padding(horizontal = 14.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Fold("What sites think you use", icon = Icons.Rounded.Badge) {
            Chips { for (a in Agent.entries) SmallChip(a.label, s.agent == a, icon = a.icon) { s.conditions(agent = a); s.reload(false) } }
        }
        Fold("Speed", icon = Icons.Rounded.Speed) {
            Chips { for (t in Throttle.entries) SmallChip(t.label, s.throttle == t, icon = t.icon) { s.conditions(throttle = t) } }
            Chips { for (n in listOf(1, 2, 4, 6, 20)) SmallChip(if (n == 1) "Full power" else "$n times slower", s.slow == n, icon = if (n == 1) Icons.Rounded.Bolt else Icons.Rounded.HourglassBottom) { s.conditions(slow = n) } }
        }
        Fold("How it looks", icon = Icons.Rounded.Palette) {
            Chips {
                for ((k, label, icon) in listOf(
                    Triple("", "Own theme", Icons.Rounded.BrightnessAuto), Triple("light", "Light", Icons.Rounded.LightMode), Triple("dark", "Dark", Icons.Rounded.DarkMode),
                )) SmallChip(label, s.scheme == k, icon = icon) { s.conditions(scheme = k) }
                SmallChip("Less movement", s.calm, icon = Icons.Rounded.MotionPhotosOff) { s.conditions(calm = !s.calm) }
                SmallChip("As printed", s.print, icon = Icons.Rounded.Print) { s.conditions(print = !s.print) }
            }
            Chips {
                // The missing colour is shown on its own icon, in shades that read on light and dark chips.
                for ((k, label, icon) in listOf(
                    Triple("none", "Full colour", Icons.Rounded.Palette to null), Triple("blurredVision", "Blurred", Icons.Rounded.BlurOn to null),
                    Triple("protanopia", "No red", Icons.Rounded.InvertColorsOff to Color(0xFFE5484D)), Triple("deuteranopia", "No green", Icons.Rounded.InvertColorsOff to Color(0xFF30A46C)),
                    Triple("tritanopia", "No blue", Icons.Rounded.InvertColorsOff to Color(0xFF3E7BFA)), Triple("achromatopsia", "No colour", Icons.Rounded.FilterBAndW to null),
                ))
                    SmallChip(label, s.vision == k, icon = icon.first, iconTint = icon.second) { s.conditions(vision = k) }
            }
        }
        Fold("Show on the page", icon = Icons.Rounded.Visibility) {
            Chips {
                SmallChip("Every box", s.outline, icon = Icons.Rounded.BorderAll) { s.showOutline(!s.outline) }
                SmallChip("What gets redrawn", s.paint, icon = Icons.Rounded.FormatPaint) { s.showPaint(!s.paint) }
                SmallChip("What jumps around", s.shifts, icon = Icons.Rounded.OpenWith) { s.showShifts(!s.shifts) }
            }
        }
        Fold("Try things", icon = Icons.Rounded.Science) {
            Chips {
                SmallChip("Type on the page", s.typing, icon = Icons.Rounded.Keyboard) { s.editText(!s.typing) }
                SmallChip("No cache", s.noCache, icon = Icons.Rounded.LayersClear) { s.conditions(noCache = !s.noCache) }
                SmallChip("No scripts", s.noScripts, icon = Icons.Rounded.CodeOff) { s.conditions(noScripts = !s.noScripts); s.reload(false) }
            }
        }
        if (s.changed) Box(Modifier.padding(14.dp)) { SmallChip("Put everything back", false, icon = Icons.Rounded.RestartAlt) { s.resetConditions(); s.reload(false) } }
    }
}

private val DeviceSize.icon: ImageVector
    get() = when {
        "Fold" in name -> Icons.Rounded.DevicesFold
        "iPad" in name -> Icons.Rounded.TabletMac
        "Tab" in name -> Icons.Rounded.TabletAndroid
        "aptop" in name -> Icons.Rounded.LaptopMac
        "iPhone" in name -> Icons.Rounded.PhoneIphone
        else -> Icons.Rounded.PhoneAndroid
    }

private val Agent.icon: ImageVector
    get() = when (this) {
        Agent.OWN -> Icons.Rounded.Verified
        Agent.CHROME_DESKTOP -> Icons.Rounded.DesktopWindows
        Agent.SAFARI_MAC -> Icons.Rounded.LaptopMac
        Agent.IPHONE -> Icons.Rounded.PhoneIphone
        Agent.FIREFOX -> Icons.Rounded.LaptopWindows
        Agent.GOOGLEBOT -> Icons.Rounded.SmartToy
    }

private val Throttle.icon: ImageVector
    get() = when (this) {
        Throttle.NONE -> Icons.Rounded.Speed
        Throttle.FAST_4G -> Icons.Rounded.SignalCellularAlt
        Throttle.SLOW_4G -> Icons.Rounded.SignalCellularAlt2Bar
        Throttle.SLOW_3G -> Icons.Rounded.NetworkCheck
        Throttle.OFFLINE -> Icons.Rounded.WifiOff
    }

/** The files the page is made of. */
@Composable
fun DevFiles(s: DevSession, wide: Boolean) {
    LaunchedEffect(s.navigations, s.loads) { s.loadFiles() }
    var picked by remember(s.navigations) { mutableStateOf<PageFile?>(null) }
    val f = picked
    if (f != null && !wide) return FilePage(s, f) { picked = null }
    Row(Modifier.fillMaxSize()) {
        FileList(s, f, Modifier.weight(1f)) { picked = it }
        if (f != null) {
            VerticalDivider()
            Box(Modifier.weight(1.8f)) { FilePage(s, f) { picked = null } }
        }
    }
}

@Composable
private fun FileList(s: DevSession, picked: PageFile?, modifier: Modifier, onPick: (PageFile) -> Unit) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    var query by rememberSaveable { mutableStateOf("") }
    val groups = remember(s.files, query) {
        s.files.filter { query.isEmpty() || it.url.contains(query, true) }.groupBy { com.zr.securify.core.UrlUtil.host(it.url).ifEmpty { "This page" } }
    }
    Column(modifier) {
        Row(Modifier.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            SmallField(query, { query = it }, "Find a file", Modifier.weight(1f), Icons.Rounded.Search)
            IconButton({ s.loadFiles() }) { Icon(Icons.Rounded.Refresh, "Look again", Modifier.size(20.dp)) }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            for ((host, list) in groups) {
                item { Text(host, Modifier.padding(start = 12.dp, top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall, color = cs.primary) }
                items(list) { f ->
                    Row(Modifier.fillMaxWidth().tapMenu(onTap = { onPick(f) }) { app.copyText(f.url, "Address") }.padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        val kind = NetKind.of(f.type)
                        Icon(kind.icon, null, Modifier.size(20.dp), tint = kindColor(kind))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                f.url.substringBefore('?').trimEnd('/').substringAfterLast('/').ifEmpty { f.url }.take(100), style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (f === picked) cs.primary else cs.onSurface,
                            )
                            Text(f.type, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                        }
                    }
                }
            }
            if (groups.isEmpty()) item { Quiet("No files found") }
        }
    }
}

@Composable
private fun FilePage(s: DevSession, f: PageFile, onBack: () -> Unit) {
    val got by produceState<Pair<Boolean, DevSession.Body?>>(false to null, f) { value = false to null; value = true to s.read(f) }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to the files") }
            Text(f.url, Modifier.weight(1f).padding(end = 12.dp), style = Mono, maxLines = 1, overflow = TextOverflow.StartEllipsis)
        }
        val (ready, body) = got
        when {
            !ready -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 3.dp) }
            body == null -> Quiet("This file can't be read any more. Reload the page and try again")
            else -> BodyView(body, f.url, f.mime)
        }
    }
}

/** What the page keeps on the phone, to read, change or throw away. */
@Composable
fun DevStorage(s: DevSession) {
    val app = LocalApp.current
    LaunchedEffect(s.navigations, s.loads) { s.loadStorage() }
    var query by rememberSaveable { mutableStateOf("") }
    val st = s.stored
    fun hit(a: String, b: String) = query.isEmpty() || a.contains(query, true) || b.contains(query, true)
    @Composable
    fun Bin(what: String, onTap: () -> Unit) = IconButton(onTap, Modifier.size(32.dp)) { Icon(Icons.Rounded.DeleteOutline, "Delete $what", Modifier.size(18.dp)) }
    @Composable
    fun Shop(title: String, local: Boolean, list: List<Pair<String, String>>) = Fold(title, list.size, icon = if (local) Icons.Rounded.SdStorage else Icons.Rounded.Timer, actions = {
        IconButton({
            app.ui.launch {
                val k = app.ui.prompt("Name", icon = Icons.Rounded.Add, blankOk = false, ok = "Next") ?: return@launch
                val v = app.ui.askCode(Icons.Rounded.Add, k, "") ?: return@launch
                s.setStored(local, k, v)
            }
        }, Modifier.size(34.dp)) { Icon(Icons.Rounded.Add, "Add", Modifier.size(18.dp)) }
        if (list.isNotEmpty()) IconButton({
            app.ui.launch { if (app.ui.confirm("Clear all of it?", yes = "Clear", icon = Icons.Rounded.DeleteOutline)) s.clearStored(local) }
        }, Modifier.size(34.dp)) { Icon(Icons.Rounded.DeleteOutline, "Clear", Modifier.size(18.dp)) }
    }) {
        for ((k, v) in list) if (hit(k, v)) PairRow(k, v, most = 3, onTap = {
            app.ui.launch { app.ui.askCode(Icons.Rounded.Edit, k, v)?.let { if (it != v) s.setStored(local, k, it) } }
        }) { Bin(k) { s.setStored(local, k, null) } }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            SmallField(query, { query = it }, "Filter", Modifier.weight(1f), Icons.Rounded.Search)
            IconButton({ s.loadStorage() }) { Icon(Icons.Rounded.Refresh, "Look again", Modifier.size(20.dp)) }
        }
        if (st == null) Quiet("Looking") else DevScroll {
            Fold("Cookies", st.cookies.size, icon = Icons.Rounded.Cookie, actions = {
                IconButton({
                    app.ui.launch {
                        val t = app.ui.prompt("Add a cookie", hint = "name=value", icon = Icons.Rounded.Add, blankOk = false) ?: return@launch
                        s.setCookie(null, t.substringBefore('=').trim(), t.substringAfter('=', "").trim())
                    }
                }, Modifier.size(34.dp)) { Icon(Icons.Rounded.Add, "Add a cookie", Modifier.size(18.dp)) }
            }) {
                for (c in st.cookies) if (hit(c.name, c.value)) Column {
                    PairRow(c.name, c.value, most = 3, onTap = {
                        app.ui.launch { app.ui.askCode(Icons.Rounded.Edit, c.name, c.value, detail = "${c.domain}${c.path}")?.let { if (it != c.value) s.setCookie(c, c.name, it) } }
                    }) { Bin(c.name) { s.dropCookie(c) } }
                    Text(
                        listOf(c.domain + c.path, c.notes).filter { it.isNotEmpty() }.joinToString(" · "), Modifier.padding(start = 14.dp, bottom = 4.dp),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Shop("Local storage", true, st.local)
            Shop("Session storage", false, st.session)
            if (st.databases.isNotEmpty()) Fold("Databases", st.databases.size, icon = Icons.Rounded.Storage) { for (d in st.databases) PairRow(d, "") { Bin(d) { s.dropDatabase(d) } } }
            if (st.caches.isNotEmpty()) Fold("Saved files", st.caches.size, icon = Icons.Rounded.Folder) { for (d in st.caches) PairRow(d, "") { Bin(d) { s.dropCache(d) } } }
            if (st.workers.isNotEmpty()) Fold("Service workers", st.workers.size, icon = Icons.Rounded.Settings) { for (d in st.workers) PairRow(d, "") { Bin(d) { s.dropWorker(d) } } }
        }
    }
}

/** How quickly the page loaded, and common mistakes in how it's made. */
@Composable
fun DevCheck(s: DevSession) {
    val app = LocalApp.current
    val r = s.report
    LaunchedEffect(s) { if (s.report == null && !s.checking) s.check() }
    if (r == null) return Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
        if (s.checking) CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp) else Button({ s.check() }) { Text("Check this page") }
    }
    val bad = r.findings.count { !it.good }
    DevScroll {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (bad == 0) "Nothing to fix" else if (bad == 1) "1 thing to look at" else "$bad things to look at", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            IconButton({
                app.copyText((r.numbers + r.info).joinToString("\n") { "${it.first}: ${it.second}" } + "\n\n" + r.findings.joinToString("\n") { (if (it.good) "OK: " else "Look at: ") + it.title + (if (it.detail.isEmpty()) "" else ". " + it.detail) }, "Report")
            }) { Icon(Icons.Rounded.ContentCopy, "Copy the report", Modifier.size(20.dp)) }
            IconButton({ s.check() }) { Icon(Icons.Rounded.Refresh, "Check again", Modifier.size(20.dp)) }
        }
        Fold("Speed and size", icon = Icons.Rounded.Speed) { for ((k, v) in r.numbers) PairRow(k, v) }
        Fold("Checks", r.findings.size, icon = Icons.Rounded.Checklist) {
            for (f in r.findings) Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (f.good) Icons.Rounded.Check else Icons.Rounded.WarningAmber, if (f.good) "Good" else "Look at this", Modifier.size(18.dp), tint = if (f.good) goodColor() else carefulColor())
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(f.title, style = MaterialTheme.typography.bodyMedium)
                    if (f.detail.isNotEmpty()) Text(f.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Fold("About the page", icon = Icons.Rounded.Info) { for ((k, v) in r.info) PairRow(k, v) }
    }
}
