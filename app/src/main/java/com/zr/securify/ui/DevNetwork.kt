package com.zr.securify.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Subject
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zr.securify.browser.BrowserTab
import com.zr.securify.dev.CodeFormat
import com.zr.securify.dev.DevSession
import com.zr.securify.dev.NetEntry
import com.zr.securify.dev.NetExport
import com.zr.securify.dev.NetKind
import com.zr.securify.dev.PageCheck
import com.zr.securify.dev.Throttle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Everything the page asks the network for, and what came back. */
@Composable
fun DevNetwork(tab: BrowserTab, s: DevSession, wide: Boolean) {
    var picked by remember(s) { mutableStateOf<NetEntry?>(null) }
    val e = picked
    if (e != null && !wide) return Request(tab, s, e) { picked = null }
    Row(Modifier.fillMaxSize()) {
        Requests(tab, s, e, Modifier.weight(1f)) { picked = if (picked === it) null else it }
        if (e != null) {
            VerticalDivider()
            Box(Modifier.weight(1.1f)) { Request(tab, s, e) { picked = null } }
        }
    }
}

private fun ms(n: Double?): String = when {
    n == null -> "…"
    n >= 1000 -> String.format(Locale.ROOT, "%.2f s", n / 1000)
    else -> "${Math.round(n)} ms"
}

@Composable
private fun Requests(tab: BrowserTab, s: DevSession, picked: NetEntry?, modifier: Modifier, onPick: (NetEntry) -> Unit) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    var kind by rememberSaveable { mutableStateOf<NetKind?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val list = s.network.filter { (kind == null || it.kind == kind) && matches(it, query) }
    val from = s.network.firstOrNull()?.start ?: 0.0
    val to = s.network.maxOfOrNull { maxOf(it.end, it.start) } ?: 0.0
    Column(modifier) {
        ChipRow {
            IconButton({ s.recording = !s.recording }, Modifier.size(34.dp)) { Icon(Icons.Rounded.RadioButtonChecked, if (s.recording) "Stop recording" else "Record", Modifier.size(18.dp), tint = if (s.recording) cs.error else cs.onSurfaceVariant) }
            IconButton({ s.clearNetwork() }, Modifier.size(34.dp)) { Icon(Icons.Rounded.Block, "Clear", Modifier.size(18.dp)) }
            SmallField(query, { query = it }, "Filter, or status:404", Modifier.width(190.dp), Icons.Rounded.Search)
            SmallChip("All", kind == null, icon = Icons.Rounded.Apps) { kind = null }
            for (k in NetKind.entries) if (kind == k || s.network.any { it.kind == k }) SmallChip(k.label, kind == k, icon = k.icon, iconTint = kindColor(k)) { kind = k }
            SmallChip("Keep", s.keepNetwork, icon = Icons.Rounded.PushPin) { s.keepNetwork = !s.keepNetwork; app.settings.update { devKeep = s.keepNetwork } }
            SmallChip(if (s.throttle == Throttle.NONE) "Speed" else s.throttle.label, s.throttle != Throttle.NONE, icon = Icons.Rounded.Speed) {
                app.ui.launch {
                    app.ui.pick("Network speed", Icons.Rounded.Speed, Throttle.entries.map { t ->
                        Choice(t, t.label, if (t.down > 0) "${Math.round(t.down * 8 / 1000)} kbit/s, ${t.delay} ms wait" else null) { SettingIcon(Icons.Rounded.Speed, t == s.throttle) }
                    }, s.throttle)?.let { s.conditions(throttle = it) }
                }
            }
            IconButton({ app.saveText("network.har", NetExport.har(s.network.toList(), ::iso), json = true) }, Modifier.size(34.dp)) { Icon(Icons.Rounded.Download, "Save as a HAR file", Modifier.size(18.dp)) }
        }
        if (list.isEmpty()) Quiet(if (s.network.isEmpty()) "Nothing yet. Reload the page to see everything it loads" else "Nothing matches", Modifier.weight(1f))
        else LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(list, key = { it.key }) { e -> RequestRow(e, e === picked, from, to, { onPick(e) }) { at -> app.requestMenu(tab, s, e, at) } }
        }
        HorizontalDivider(color = cs.outlineVariant)
        Text(
            buildString {
                append("${list.size}${if (list.size != s.network.size) " of ${s.network.size}" else ""} requests")
                append(" · ${PageCheck.bytes(list.sumOf { it.size })} sent over the network · ${PageCheck.bytes(list.sumOf { it.bodySize })} in all")
                if (to > from) append(" · ${ms((to - from) * 1000)}")
            },
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Plain words look in the address. "status:404", "method:post", "type:json", "host:" and a leading minus narrow it down. */
fun matches(e: NetEntry, query: String): Boolean = query.split(' ').filter { it.isNotBlank() }.all { word ->
    val not = word.length > 1 && word.startsWith("-")
    val w = if (not) word.drop(1) else word
    val v = w.substringAfter(':')
    val hit = when {
        w.startsWith("status:") -> if (v == "failed") e.failed else e.status.toString().startsWith(v)
        w.startsWith("method:") -> e.method.equals(v, true)
        w.startsWith("type:") -> e.mime.contains(v, true)
        w.startsWith("host:") -> e.host.contains(v, true)
        else -> e.url.contains(w, true)
    }
    hit != not
}

private fun iso(at: Double): String = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date((at * 1000).toLong()))

@Composable
internal fun kindColor(k: NetKind): Color {
    val c = codeColors()
    return when (k) {
        NetKind.DOC -> c.text
        NetKind.FETCH, NetKind.WS -> c.number
        NetKind.JS -> c.name
        NetKind.CSS, NetKind.FONT -> c.tag
        NetKind.IMG, NetKind.MEDIA -> goodColor()
        NetKind.OTHER -> c.note
    }
}

@Composable
private fun RequestRow(e: NetEntry, on: Boolean, from: Double, to: Double, onTap: () -> Unit, onMenu: (Offset) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val ink = if (e.failed) cs.error else cs.onSurface
    val bar = kindColor(e.kind)
    Column(
        Modifier.fillMaxWidth().background(if (on) cs.primary.copy(alpha = 0.14f) else Color.Transparent).tapMenu(onTap, onMenu = onMenu)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(e.name.ifEmpty { e.host }, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(8.dp))
            Text(
                when { e.error != null -> e.error!!.take(24); e.status > 0 -> "${e.status}"; else -> "…" },
                style = Mono, color = if (e.failed) cs.error else if (e.status in 300..399) carefulColor() else goodColor(), maxLines = 1,
            )
        }
        Text(
            listOfNotNull(
                e.method.takeIf { it != "GET" }, e.host, e.mime.substringAfter('/').ifEmpty { null } ?: e.kind.label,
                if (e.cached) "from cache" else PageCheck.bytes(e.size), ms(e.millis),
            ).joinToString(" · "),
            style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        // When it ran, on a line that stands for the whole page load.
        Canvas(Modifier.fillMaxWidth().padding(top = 4.dp).height(3.dp)) {
            val all = (to - from).coerceAtLeast(0.001)
            val end = if (e.done) e.end else to
            val x = ((e.start - from) / all * size.width).toFloat()
            val w = ((end - e.start) / all * size.width).toFloat().coerceAtLeast(3f)
            val first = if (e.responded > 0) ((e.responded - e.start) / all * size.width).toFloat().coerceIn(0f, w) else w
            val r = CornerRadius(size.height / 2)
            drawRoundRect(bar.copy(alpha = 0.35f), Offset(x, 0f), Size(w, size.height), r)
            if (w > first) drawRoundRect(bar, Offset(x + first, 0f), Size(w - first, size.height), r)
        }
    }
}

private fun AppState.requestMenu(tab: BrowserTab, s: DevSession, e: NetEntry, at: Offset) {
    val host = "*://${e.host}/*"
    val exact = e.url.substringBefore('#')
    devMenu(at, e.name.ifEmpty { e.host }, e.host, listOfNotNull(
        DevAction(Icons.Rounded.ContentCopy, "Copy the address") { copyText(e.url, "Address") },
        DevAction(Icons.Rounded.ContentCopy, "Copy as cURL") { ui.launch { s.sent(e); copyText(NetExport.curl(e), "Command") } },
        DevAction(Icons.Rounded.ContentCopy, "Copy as fetch") { ui.launch { s.sent(e); copyText(NetExport.fetch(e), "Code") } },
        DevAction(Icons.Rounded.ContentCopy, "Copy the answer") {
            ui.launch { s.body(e)?.let { if (it.base64) ui.toast("It isn't text") else copyText(it.text, "Answer") } ?: ui.toast("The answer is gone. Reload to get it again") }
        },
    ) + null + listOfNotNull(
        if (e.kind == NetKind.FETCH) DevAction(Icons.Rounded.Replay, "Send it again") { s.sendAgain(e) } else null,
        if (e.url.startsWith("http")) DevAction(Icons.Rounded.Tab, "Open in a new tab") { model.newTab(secure = tab.secure, url = e.url, opener = tab.id) } else null,
        if (e.url.startsWith("http")) DevAction(Icons.Rounded.Download, "Download") { model.native.tab("download", tab.id, mapOf("url" to e.url)) } else null,
        (exact in s.blocked).let { b -> DevAction(Icons.Rounded.Block, if (b) "Stop blocking it" else "Block it") { s.block(exact, !b) } },
        (host in s.blocked).let { b -> DevAction(Icons.Rounded.Block, if (b) "Stop blocking ${e.host}" else "Block ${e.host}") { s.block(host, !b) } },
    ))
}

@Composable
private fun Request(tab: BrowserTab, s: DevSession, e: NetEntry, onBack: () -> Unit) {
    val app = LocalApp.current
    val pages = listOfNotNull("Headers", if (e.kind == NetKind.WS) "Messages" else "Answer", if (e.postData != null || '?' in e.url || e.method != "GET") "Sent" else null, "Timing")
    var page by rememberSaveable { mutableStateOf("Headers") }
    var at by remember { mutableStateOf(Rect.Zero) }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to the list") }
            Text(e.name.ifEmpty { e.host }, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            IconButton({ app.requestMenu(tab, s, e, Offset(at.right, at.bottom)) }, Modifier.onGloballyPositioned { at = it.boundsInRoot() }) { Icon(Icons.Rounded.MoreVert, "What to do with this request") }
        }
        ChipRow { for (p in pages) SmallChip(
            p, page == p,
            icon = when (p) {
                "Messages" -> Icons.Rounded.Forum
                "Answer" -> Icons.Rounded.Description
                "Sent" -> Icons.Rounded.Upload
                "Timing" -> Icons.Rounded.Timer
                else -> Icons.Rounded.Subject
            },
        ) { page = p } }
        when (page.takeIf { it in pages } ?: "Headers") {
            "Answer" -> Answer(s, e)
            "Messages" -> LazyColumn(Modifier.fillMaxSize()) {
                items(e.frames) { f ->
                    Row(Modifier.fillMaxWidth().tapMenu(onTap = {}) { app.copyText(f.text, "Message") }.padding(horizontal = 12.dp, vertical = 5.dp)) {
                        Icon(if (f.sent) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward, if (f.sent) "Sent" else "Received", Modifier.size(16.dp), tint = if (f.sent) goodColor() else codeColors().text)
                        Spacer(Modifier.width(8.dp))
                        Text(f.text, style = Mono, maxLines = 8, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (e.frames.isEmpty()) item { Quiet("No messages yet") }
            }
            "Sent" -> {
                val body by produceState(e.postData, e) { value = s.sent(e) }
                val asked = remember(e) { e.url.substringBefore('#').substringAfter('?', "").split('&').filter { it.isNotEmpty() }.map { plain(it.substringBefore('=')) to plain(it.substringAfter('=', "")) } }
                Column(Modifier.fillMaxSize()) {
                    if (asked.isNotEmpty()) Fold("In the address", asked.size, icon = Icons.Rounded.Link) { for ((k, v) in asked) PairRow(k, v) }
                    body?.let { b ->
                        val type = e.requestHeaders.firstOrNull { it.first.equals("content-type", true) }?.second.orEmpty()
                        Box(Modifier.weight(1f)) { CodeView(if (CodeFormat.kindOf("", type) == "json") CodeFormat.pretty(b, "json") else b, CodeFormat.kindOf("", type), "sent.txt") }
                    } ?: if (asked.isEmpty()) Quiet("Nothing was sent with it") else Unit
                }
            }
            "Timing" -> Timing(e)
            else -> DevScroll {
                Fold("About", icon = Icons.Rounded.Info) {
                    PairRow("Address", e.url)
                    PairRow("Method", e.method)
                    if (e.status > 0) PairRow("Status", "${e.status} ${e.statusText}".trim(), if (e.failed) MaterialTheme.colorScheme.error else goodColor())
                    e.error?.let { PairRow("Problem", it, MaterialTheme.colorScheme.error) }
                    if (e.mime.isNotEmpty()) PairRow("Type", e.mime)
                    if (e.protocol.isNotEmpty()) PairRow("Protocol", e.protocol)
                    e.secure?.let { PairRow("Encryption", it) }
                    e.initiator?.takeIf { it.isNotEmpty() }?.let { PairRow("Asked for by", it) }
                }
                Fold("Came back with", e.responseHeaders.size, icon = Icons.Rounded.ArrowDownward) { for ((k, v) in e.responseHeaders) PairRow(k, v) }
                Fold("Sent with", e.requestHeaders.size, icon = Icons.Rounded.ArrowUpward) { for ((k, v) in e.requestHeaders) PairRow(k, v) }
            }
        }
    }
}

private fun plain(t: String) = runCatching { java.net.URLDecoder.decode(t, "UTF-8") }.getOrDefault(t)

@Composable
private fun Answer(s: DevSession, e: NetEntry) {
    val got by produceState<Pair<Boolean, DevSession.Body?>>(false to null, e, e.done) { value = e.done to if (e.done) s.body(e) else null }
    val (ready, body) = got
    when {
        !ready -> if (e.done) LinearProgressIndicator(Modifier.fillMaxWidth()) else Quiet("Still loading")
        body == null || (body.text.isEmpty()) -> Quiet(if (e.failed) "Nothing came back" else "There's nothing to show for this one")
        else -> BodyView(body, e.url, e.mime)
    }
}

/** A file from the page: a picture, text, or just its size. */
@Composable
fun BodyView(body: DevSession.Body, url: String, mime: String) {
    val picture = body.base64 && (mime.startsWith("image/") || mime.isEmpty())
    val image = remember(body) {
        if (!picture) null else runCatching {
            val bytes = android.util.Base64.decode(body.text, android.util.Base64.DEFAULT)
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }
    val name = url.substringBefore('?').trimEnd('/').substringAfterLast('/').ifEmpty { "page.html" }.take(80)
    when {
        image != null -> Column(Modifier.fillMaxSize().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            androidx.compose.foundation.Image(image, null, Modifier.weight(1f).fillMaxWidth(), contentScale = androidx.compose.ui.layout.ContentScale.Inside)
            Text("${image.width} × ${image.height} · ${PageCheck.bytes(body.text.length * 3L / 4)}", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelMedium)
        }
        body.base64 -> Quiet("This isn't text or a picture. It's ${PageCheck.bytes(body.text.length * 3L / 4)}")
        else -> {
            val kind = CodeFormat.kindOf(url, mime)
            CodeView(if (kind == "json") remember(body) { CodeFormat.pretty(body.text, kind) } else body.text, kind, name)
        }
    }
}

@Composable
private fun Timing(e: NetEntry) {
    val t = e.timing
    val steps = buildList {
        fun span(label: String, a: String, b: String) {
            val x = t?.optDouble(a, -1.0) ?: -1.0
            val y = t?.optDouble(b, -1.0) ?: -1.0
            if (x >= 0 && y > x) add(Triple(label, x, y))
        }
        span("Finding the server", "dnsStart", "dnsEnd")
        span("Connecting", "connectStart", "connectEnd")
        span("Securing the line", "sslStart", "sslEnd")
        span("Sending", "sendStart", "sendEnd")
        span("Waiting for an answer", "sendEnd", "receiveHeadersEnd")
        val began = t?.optDouble("requestTime") ?: 0.0
        val heard = t?.optDouble("receiveHeadersEnd", -1.0) ?: -1.0
        if (began > 0 && heard >= 0 && e.done) add(Triple("Downloading", heard, (e.end - began) * 1000))
    }
    val last = steps.maxOfOrNull { it.third }?.coerceAtLeast(0.1) ?: 1.0
    val color = kindColor(e.kind)
    DevScroll {
        for ((label, a, b) in steps) Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
            Row { Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Text(ms(b - a), style = Mono) }
            Canvas(Modifier.fillMaxWidth().padding(top = 4.dp).height(6.dp)) {
                drawRoundRect(color, Offset((a / last * size.width).toFloat(), 0f), Size(((b - a) / last * size.width).toFloat().coerceAtLeast(3f), size.height), CornerRadius(size.height / 2))
            }
        }
        if (steps.isEmpty()) Quiet(if (e.cached) "It came from the cache, so there was nothing to wait for" else "No timing for this one")
        PairRow("In all", ms(e.millis))
    }
}

internal val NetKind.icon: androidx.compose.ui.graphics.vector.ImageVector
    get() = when (this) {
        NetKind.DOC -> Icons.Rounded.Description
        NetKind.FETCH -> Icons.Rounded.SwapVert
        NetKind.JS -> Icons.Rounded.DataObject
        NetKind.CSS -> Icons.Rounded.Palette
        NetKind.IMG -> Icons.Rounded.Image
        NetKind.MEDIA -> Icons.Rounded.Movie
        NetKind.FONT -> Icons.Rounded.TextFields
        NetKind.WS -> Icons.Rounded.Forum
        NetKind.OTHER -> Icons.Rounded.MoreHoriz
    }
