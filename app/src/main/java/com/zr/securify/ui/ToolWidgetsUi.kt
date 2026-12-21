package com.zr.securify.ui

import android.net.TrafficStats
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PictureInPicture
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.ViewDay
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.securify.core.App
import com.zr.securify.data.ToolWidget
import com.zr.securify.data.ToolWidgetKinds
import com.zr.securify.data.WidgetOption
import com.zr.securify.web.TabHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.math.roundToInt

/** How fast secur-ify is moving data, read once a second only while a speed widget shows. */
object NetMeter {
    var down by mutableFloatStateOf(0f)
        private set
    var up by mutableFloatStateOf(0f)
        private set
    val downs: SnapshotStateList<Float> = androidx.compose.runtime.mutableStateListOf()
    val ups: SnapshotStateList<Float> = androidx.compose.runtime.mutableStateListOf()
    private const val KEEP = 30
    private var users = 0
    private var job: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun acquire() {
        users++
        if (job?.isActive == true) return
        job = scope.launch {
            val uid = android.os.Process.myUid()
            var rx = TrafficStats.getUidRxBytes(uid)
            var tx = TrafficStats.getUidTxBytes(uid)
            var at = android.os.SystemClock.elapsedRealtime()
            while (isActive) {
                delay(1000)
                val nrx = TrafficStats.getUidRxBytes(uid)
                val ntx = TrafficStats.getUidTxBytes(uid)
                val now = android.os.SystemClock.elapsedRealtime()
                val secs = ((now - at) / 1000f).coerceAtLeast(0.2f)
                if (nrx >= 0 && rx >= 0) down = ((nrx - rx).coerceAtLeast(0) / secs)
                if (ntx >= 0 && tx >= 0) up = ((ntx - tx).coerceAtLeast(0) / secs)
                rx = nrx; tx = ntx; at = now
                downs.add(down); ups.add(up)
                while (downs.size > KEEP) downs.removeAt(0)
                while (ups.size > KEEP) ups.removeAt(0)
            }
        }
    }

    fun release() {
        users = (users - 1).coerceAtLeast(0)
        if (users == 0) {
            job?.cancel()
            job = null
            down = 0f
            up = 0f
        }
    }

    /** "1.2 MB/s" or, in bits, "9.6 Mbps". */
    fun format(bytesPerSec: Float, bits: Boolean): String {
        val v = if (bits) bytesPerSec * 8 else bytesPerSec
        val k = if (bits) 1000f else 1024f
        val unit = if (bits) listOf("bps", "Kbps", "Mbps", "Gbps") else listOf("B/s", "KB/s", "MB/s", "GB/s")
        var x = v
        var i = 0
        while (x >= k && i < unit.size - 1) { x /= k; i++ }
        val num = when {
            i == 0 -> x.roundToInt().toString()
            x < 10 -> String.format(java.util.Locale.US, "%.1f", x)
            else -> x.roundToInt().toString()
        }
        return "$num ${unit[i]}"
    }
}

/** The country and IP address sites see, per way out of the phone (direct, Tor, a proxy, each secure tab). */
object IpInfo {
    class Seen(val ip: String, val country: String, val at: Long)

    val seen = mutableStateMapOf<String, Seen>()
    val busy = mutableStateMapOf<String, Boolean>()
    val failed = mutableStateMapOf<String, Boolean>()

    /** Which route the focused tab takes, and the proxy name its requests log in with. */
    fun routeOf(app: AppState): Pair<String, String> {
        val tab = app.model.focusedTab
        val s = app.settings
        val key = app.host.tabs[tab.id]?.proxyKey ?: if (tab.secure) "pending" else TabHolder.SHARED_KEY
        val mode = s.networkFor(tab.secure)
        return "$mode|$key" to key
    }

    suspend fun refresh(app: AppState, route: String, proxyKey: String) {
        if (busy[route] == true || proxyKey == "pending") return
        busy[route] = true
        try {
            val got = withContext(Dispatchers.IO) {
                // ipwho.is first, the same place list as the site sheet, so the two agree.
                // Place lists differ for some addresses; country.is is only the backup.
                fun ask(url: String, read: (JSONObject) -> Seen?): Seen? = runCatching {
                    val c = app.host.downloads.open(url, null, null, null, proxyKey)
                    try { read(JSONObject(c.inputStream.bufferedReader().use { it.readText() })) } finally { c.disconnect() }
                }.getOrNull()?.takeIf { it.ip.isNotBlank() }
                ask("https://ipwho.is/") { j ->
                    if (!j.optBoolean("success", true)) null
                    else Seen(j.optString("ip"), j.optString("country_code").uppercase(), System.currentTimeMillis())
                } ?: ask("https://api.country.is/") { j ->
                    Seen(j.optString("ip"), j.optString("country").uppercase(), System.currentTimeMillis())
                }
            }
            if (got != null && got.ip.isNotBlank()) {
                seen[route] = got
                failed.remove(route)
            } else failed[route] = true
        } finally {
            busy.remove(route)
        }
    }

    /** A country's flag from its two-letter code. */
    fun flag(code: String): String {
        if (code.length != 2 || !code.all { it in 'A'..'Z' }) return "🌐"
        return String(Character.toChars(0x1F1E6 + (code[0] - 'A'))) + String(Character.toChars(0x1F1E6 + (code[1] - 'A')))
    }

    fun countryName(code: String): String =
        runCatching { java.util.Locale("", code).displayCountry }.getOrNull()?.takeIf { it.isNotBlank() } ?: code
}

/** The widgets from settings. */
val AppState.toolWidgets: List<ToolWidget> get() = ToolWidget.parse(settings.toolWidgets)

fun AppState.saveToolWidgets(list: List<ToolWidget>) = settings.update { toolWidgets = ToolWidget.encode(list) }

fun AppState.changeToolWidget(id: String, change: (ToolWidget) -> ToolWidget) =
    saveToolWidgets(toolWidgets.map { if (it.id == id) change(it) else it })

/** A widget's face: what it shows, in a rounded pill. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ToolWidgetFace(w: ToolWidget, floating: Boolean, modifier: Modifier = Modifier, bare: Boolean = false, onTap: (() -> Unit)? = null, onHold: (() -> Unit)? = null) {
    val cs = MaterialTheme.colorScheme
    val scale = when (w.text("size", "normal")) { "small" -> 0.85f; "large" -> 1.2f; else -> 1f }
    val shape = RoundedCornerShape((if (floating) 16 else 12).dp)
    if (bare) {
        // Part of a shared tab-shaped bar: no card of its own.
        Box(
            modifier.clip(shape).then(
                if (onTap != null || onHold != null) Modifier.combinedClickable(onClick = { onTap?.invoke() }, onLongClick = onHold) else Modifier,
            ),
        ) {
            when (w.type) {
                "speed" -> SpeedFace(w, false, scale)
                "ip" -> IpFace(w, false, scale)
                "media" -> MediaFace(w, false, scale)
            }
        }
        return
    }
    Surface(
        modifier.clip(shape).then(
            if (onTap != null || onHold != null) Modifier.combinedClickable(onClick = { onTap?.invoke() }, onLongClick = onHold) else Modifier,
        ),
        shape = shape,
        color = if (floating) App.colors.sheet.copy(alpha = 0.92f) else cs.surfaceContainerHighest.copy(alpha = 0.7f),
        shadowElevation = if (floating) 10.dp else 0.dp,
        border = if (floating) BorderStroke(0.5.dp, cs.outlineVariant.copy(alpha = 0.7f)) else null,
    ) {
        Box(Modifier.animateContentSize(spring(stiffness = 600f))) {
            when (w.type) {
                "speed" -> SpeedFace(w, floating, scale)
                "ip" -> IpFace(w, floating, scale)
                "media" -> MediaFace(w, floating, scale)
            }
        }
    }
}

@Composable
private fun SpeedFace(w: ToolWidget, floating: Boolean, scale: Float) {
    DisposableEffect(Unit) {
        NetMeter.acquire()
        onDispose { NetMeter.release() }
    }
    val cs = MaterialTheme.colorScheme
    val show = w.text("show", "both")
    val bits = w.text("unit", "bytes") == "bits"
    val arrows = w.flag("arrows", true)
    val graph = w.flag("graph", true)
    val downColor = cs.primary
    val upColor = App.colors.secondary
    // A fixed width, so the widget doesn't grow and shrink as the numbers change.
    Box(Modifier.height((if (floating) 44 else 34).dp * scale).width((if (floating) 112 else 96).dp * scale)) {
        if (graph) {
            val downs = NetMeter.downs
            val ups = NetMeter.ups
            Canvas(Modifier.matchParentSize()) {
                val top = (downs.maxOrNull() ?: 0f).coerceAtLeast(ups.maxOrNull() ?: 0f).coerceAtLeast(1024f)
                fun line(values: List<Float>, color: Color, fill: Boolean) {
                    if (values.size < 2) return
                    val step = size.width / 29f
                    val start = size.width - step * (values.size - 1)
                    val p = Path()
                    values.forEachIndexed { i, v ->
                        val x = start + i * step
                        val y = size.height - (v / top) * size.height * 0.85f
                        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                    }
                    if (fill) {
                        val f = Path().apply { addPath(p); lineTo(size.width, size.height); lineTo(start, size.height); close() }
                        drawPath(f, color.copy(alpha = 0.16f))
                    }
                    drawPath(p, color.copy(alpha = 0.55f), style = Stroke(1.5.dp.toPx()))
                }
                if (show != "up") line(downs.toList(), downColor, true)
                if (show != "down") line(ups.toList(), upColor, show == "up")
            }
        }
        Column(
            Modifier.align(Alignment.CenterStart).padding(horizontal = (10 * scale).dp),
            verticalArrangement = Arrangement.Center,
        ) {
            val size = ((if (floating) 12.5f else 11f) * scale).sp
            @Composable
            fun Line(icon: ImageVector, value: Float, tint: Color) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (arrows) Icon(icon, null, Modifier.size((11 * scale).dp), tint = tint)
                    if (arrows) Spacer(Modifier.width(3.dp))
                    Text(NetMeter.format(value, bits).padStart(9, '\u2007'), fontSize = size, lineHeight = size, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace, maxLines = 1)
                }
            }
            if (show != "up") Line(Icons.Rounded.ArrowDownward, NetMeter.down, downColor)
            if (show != "down") Line(Icons.Rounded.ArrowUpward, NetMeter.up, upColor)
        }
    }
}

@Composable
private fun IpFace(w: ToolWidget, floating: Boolean, scale: Float) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val (route, key) = IpInfo.routeOf(app)
    val seen = IpInfo.seen[route]
    val minutes = w.text("refresh", "15").toIntOrNull() ?: 15
    // Looks again when the route changes (another tab, Tor on, a new identity), on a timer if
    // chosen, and a little later after a failure, like while Tor is still connecting.
    LaunchedEffect(route, minutes) {
        while (true) {
            val old = IpInfo.seen[route]
            val due = old == null || (minutes > 0 && System.currentTimeMillis() - old.at > minutes * 60_000L)
            if (due) IpInfo.refresh(app, route, key)
            delay(if (IpInfo.failed[route] == true) 15_000L else if (minutes > 0) 60_000L else Long.MAX_VALUE / 4)
        }
    }
    val text = ((if (floating) 12.5f else 11.5f) * scale).sp
    Row(
        Modifier.heightIn(min = (if (floating) 44 else 34).dp * scale).padding(horizontal = (10 * scale).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (seen == null) {
            Icon(Icons.Rounded.Language, null, Modifier.size((16 * scale).dp), tint = cs.onSurfaceVariant)
            Spacer(Modifier.width(6.dp))
            Text(
                when {
                    key == "pending" -> "Opens with the page"
                    IpInfo.failed[route] == true -> "Can't check yet"
                    else -> "Checking…"
                },
                fontSize = text, color = cs.onSurfaceVariant, maxLines = 1,
            )
            return@Row
        }
        val top = buildList {
            if (w.flag("code", true)) add(seen.country)
            if (floating && w.flag("name", false)) add(IpInfo.countryName(seen.country))
        }.joinToString(" · ")
        val words = top.isNotEmpty() || w.flag("ip", true)
        if (w.flag("flag", true)) {
            // A flag alone sits in the middle, with the same room on every side.
            Text(IpInfo.flag(seen.country), fontSize = ((if (floating) 20f else 17f) * scale).sp, lineHeight = ((if (floating) 20f else 17f) * scale).sp)
            if (words) Spacer(Modifier.width(6.dp))
        }
        if (words) Column {
            if (top.isNotEmpty()) Text(top, fontSize = text, lineHeight = text, fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (w.flag("ip", true)) Text(
                seen.ip, fontSize = text * 0.92f, lineHeight = text, fontFamily = FontFamily.Monospace,
                color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (IpInfo.busy[route] == true) {
            Spacer(Modifier.width(6.dp))
            androidx.compose.material3.CircularProgressIndicator(Modifier.size(10.dp), strokeWidth = 1.5.dp)
        }
    }
}

@Composable
private fun MediaFace(w: ToolWidget, floating: Boolean, scale: Float) {
    val config = SlideConfig.parse(w.text("slides", ""))
    val shape = w.text("shape", "wide")
    val h = (if (floating) 110 else 34).dp * scale
    val ratio = when (shape) { "square" -> 1f; "tall" -> 0.75f; else -> if (floating) 1.6f else 2.2f }
    SlideShow(
        config,
        Modifier.height(h).width(h * ratio).clip(RoundedCornerShape((if (floating) 16 else 10).dp)),
        maxWidth = if (floating) 600 else 240,
    )
}

/** What a tap on a widget does: the IP widget looks again; others open their options. */
private fun AppState.tapWidget(w: ToolWidget) {
    if (w.type == "ip") {
        val (route, key) = IpInfo.routeOf(this)
        ui.launch { IpInfo.refresh(this@tapWidget, route, key) }
    } else showWidgetOptions(w.id)
}

/**
 * The toolbar's widgets. With more than one pane only the focused pane shows
 * them, so they don't repeat. [max] is how many fit.
 */
@Composable
fun BarWidgets(paneId: String, max: Int, inStrip: Boolean = false) {
    val app = LocalApp.current
    val list = app.toolWidgets.filter { it.place == "bar" }.take(max)
    if (list.isEmpty()) return
    val mine = !app.model.multiPane || app.model.focusedPane == paneId
    val haptics = LocalHapticFeedback.current
    val cs = MaterialTheme.colorScheme
    val tabLook = app.settings.barWidgetLook == "tab"
    AnimatedVisibility(mine, enter = fadeIn(tween(200)) + scaleIn(tween(200), 0.9f), exit = fadeOut(tween(150)) + scaleOut(tween(150), 0.9f)) {
        if (tabLook) {
            // One piece shaped like a tab, in the open tab's colour, with thin lines between widgets.
            val shape = if (inStrip) RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp) else RoundedCornerShape(12.dp)
            Row(
                Modifier.padding(horizontal = 4.dp).then(if (inStrip) Modifier.fillMaxHeight() else Modifier.height(40.dp))
                    .clip(shape).background(if (inStrip) App.colors.bar else cs.surfaceContainerHigh).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                list.forEachIndexed { i, w ->
                    androidx.compose.runtime.key(w.id) {
                        if (i > 0) Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(20.dp).background(cs.outlineVariant.copy(alpha = 0.7f)))
                        ToolWidgetFace(
                            w, floating = false, bare = true,
                            onTap = { app.tapWidget(w) },
                            onHold = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); app.showWidgetOptions(w.id) },
                        )
                    }
                }
            }
        } else {
            Row(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                for (w in list) androidx.compose.runtime.key(w.id) {
                    ToolWidgetFace(
                        w, floating = false,
                        onTap = { app.tapWidget(w) },
                        onHold = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); app.showWidgetOptions(w.id) },
                    )
                }
            }
        }
    }
}

/** How many toolbar widgets a toolbar this wide has room for, after its own buttons. */
fun barWidgetRoom(width: androidx.compose.ui.unit.Dp): Int = (width / 112.dp).toInt().coerceIn(0, 4)

/**
 * Floating widgets over the pages. Drag one to move it; it settles against the
 * nearest side. Hold it for its options.
 */
@Composable
fun FloatingWidgetLayer() {
    val app = LocalApp.current
    val list = app.toolWidgets.filter { it.place == "float" }
    if (list.isEmpty() || app.model.fullscreen) return
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val areaW = constraints.maxWidth.toFloat()
        val areaH = constraints.maxHeight.toFloat()
        val pad = with(density) { 8.dp.toPx() }
        for (w in list) androidx.compose.runtime.key(w.id) {
            var size by remember { mutableStateOf(IntSize.Zero) }
            val scope = rememberCoroutineScope()
            val x = remember { Animatable(0f) }
            val y = remember { Animatable(0f) }
            var placed by remember { mutableStateOf(false) }
            var dragging by remember { mutableStateOf(false) }
            val roomX = (areaW - size.width - pad * 2).coerceAtLeast(0f)
            val roomY = (areaH - size.height - pad * 2).coerceAtLeast(0f)
            LaunchedEffect(w.x, w.y, size, areaW, areaH) {
                if (size == IntSize.Zero || dragging) return@LaunchedEffect
                val tx = pad + roomX * w.x
                val ty = pad + roomY * w.y
                if (!placed) { x.snapTo(tx); y.snapTo(ty); placed = true }
                else { launch { x.animateTo(tx, spring(dampingRatio = 0.75f, stiffness = 500f)) }; y.animateTo(ty, spring(dampingRatio = 0.75f, stiffness = 500f)) }
            }
            val lift by animateFloatAsState(if (dragging) 1.06f else 1f, spring(stiffness = 600f), label = "lift")
            val alpha = w.text("opacity", "0.85").toFloatOrNull() ?: 0.85f
            Box(
                Modifier
                    .offset { IntOffset(x.value.roundToInt(), y.value.roundToInt()) }
                    .onSizeChanged { size = it }
                    .graphicsLayer {
                        scaleX = lift; scaleY = lift
                        this.alpha = if (placed) (if (dragging) 1f else alpha) else 0f
                    }
                    .pointerInput(w.id, roomX, roomY) {
                        detectDragGestures(
                            onDragStart = { dragging = true; haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) },
                            onDragEnd = {
                                dragging = false
                                var fx = if (roomX > 0) ((x.value - pad) / roomX).coerceIn(0f, 1f) else 0f
                                val fy = if (roomY > 0) ((y.value - pad) / roomY).coerceIn(0f, 1f) else 0f
                                // Settles against the nearer side, like a chat bubble.
                                fx = if (fx < 0.5f) 0f else 1f
                                scope.launch {
                                    launch { x.animateTo(pad + roomX * fx, spring(dampingRatio = 0.7f, stiffness = 400f)) }
                                    y.animateTo(pad + roomY * fy, spring(dampingRatio = 0.7f, stiffness = 400f))
                                }
                                app.changeToolWidget(w.id) { it.copy(x = fx, y = fy) }
                            },
                            onDragCancel = { dragging = false },
                        ) { change, amount ->
                            change.consume()
                            scope.launch {
                                x.snapTo((x.value + amount.x).coerceIn(pad, pad + roomX))
                                y.snapTo((y.value + amount.y).coerceIn(pad, pad + roomY))
                            }
                        }
                    },
            ) {
                ToolWidgetFace(
                    w, floating = true,
                    onTap = { app.tapWidget(w) },
                    onHold = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); app.showWidgetOptions(w.id) },
                )
            }
        }
    }
}

/** A widget's options, changed live while you watch its preview. */
fun AppState.showWidgetOptions(id: String) = ui.launch {
    ui.sheet<Unit> {
        val app = LocalApp.current
        val w = app.toolWidgets.firstOrNull { it.id == id }
        if (w == null) {
            LaunchedEffect(Unit) { close() }
            return@sheet
        }
        val kind = ToolWidgetKinds.byType(w.type) ?: return@sheet
        val cs = MaterialTheme.colorScheme
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            DialogHeader(kind.label, kind.about, when (w.type) { "speed" -> Icons.Rounded.Speed; "media" -> Icons.Outlined.PhotoLibrary; else -> Icons.Rounded.Language })
            // The widget itself, live, so each change shows at once.
            Box(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp).clip(RoundedCornerShape(20.dp))
                    .background(cs.surfaceContainerLow).heightIn(min = 96.dp),
                contentAlignment = Alignment.Center,
            ) { ToolWidgetFace(w, floating = w.place == "float") }
            SettingsGroup("Where") {
                Column(Modifier.padding(16.dp)) {
                    Segments(
                        listOf("bar" to "Toolbar", "float" to "Floating"), w.place,
                        icons = mapOf("bar" to Icons.Rounded.ViewDay, "float" to Icons.Rounded.PictureInPicture),
                    ) { v -> app.changeToolWidget(id) { it.copy(place = v) } }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (w.place == "bar") "In the tab strip on tablets, or by the address bar. Hold it for these options."
                        else "Over the page. Drag it anywhere; it settles against the nearer side. Hold it for these options.",
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                    )
                }
            }
            if (w.type == "media") {
                val shape = w.text("shape", "wide")
                SlideSettings(
                    SlideConfig.parse(w.text("slides", "")),
                    aspect = when (shape) { "square" -> 1f; "tall" -> 0.75f; else -> 1.8f },
                    background = false,
                ) { c -> app.changeToolWidget(id) { it.with("slides", c.toJson()) } }
            }
            SettingsGroup("Show") {
                for (o in kind.options + ToolWidgetKinds.common) {
                    if (o.key == "opacity" && w.place != "float") continue
                    when (o) {
                        is WidgetOption.Toggle -> SwitchRow(null, o.label, o.about, w.flag(o.key, o.default)) { v ->
                            app.changeToolWidget(id) { it.with(o.key, v) }
                        }
                        is WidgetOption.Choice -> SettingRow(null, o.label, below = {
                            Spacer(Modifier.height(8.dp))
                            Segments(o.choices, w.text(o.key, o.default)) { v -> app.changeToolWidget(id) { it.with(o.key, v) } }
                        })
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton({
                    val before = app.toolWidgets
                    app.saveToolWidgets(before.filter { it.id != id })
                    close()
                    app.ui.snack("Removed ${kind.label}", "Undo") { app.saveToolWidgets(before) }
                }) {
                    Icon(Icons.Outlined.DeleteOutline, null, Modifier.size(18.dp), tint = cs.error)
                    Spacer(Modifier.width(6.dp))
                    Text("Remove", color = cs.error)
                }
                TextButton({ close() }) { Text("Done") }
            }
        }
    }
}

/** Picks a kind of widget to add, then opens its options. */
fun AppState.addToolWidget(place: String? = null) = ui.launch {
    val type = ui.dialog<String> {
        val cs = MaterialTheme.colorScheme
        DialogCard(420.dp) {
            DialogHeader("Add a widget", "Live info over the browser", Icons.Rounded.Widgets)
            Spacer(Modifier.height(12.dp))
            for (k in ToolWidgetKinds.list) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp).clip(RoundedCornerShape(18.dp))
                        .background(cs.surfaceContainerHigh).clickable { close(k.type) }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(when (k.type) { "speed" -> Icons.Rounded.Speed; "media" -> Icons.Outlined.PhotoLibrary; else -> Icons.Rounded.Language }, null, tint = cs.primary)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(k.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(k.about, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = cs.onSurfaceVariant)
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton({ close(null) }) { Text("Cancel") }
            }
        }
    } ?: return@launch
    val w = ToolWidgetKinds.make(type, place ?: if (isTabletNow()) "bar" else "float")
    saveToolWidgets(toolWidgets + w)
    showWidgetOptions(w.id)
}

private fun AppState.isTabletNow(): Boolean = activity.resources.configuration.smallestScreenWidthDp >= 600

/** Settings > Widgets. */
@Composable
fun WidgetGroups() {
    val app = LocalApp.current
    val list = app.toolWidgets
    val cs = MaterialTheme.colorScheme
    SettingsGroup("Your widgets") {
        if (list.isEmpty()) {
            Text(
                "None yet. Add a network speed meter, or your country and IP address, to the toolbar or floating over pages.",
                Modifier.padding(20.dp), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
            )
        }
        for (w in list) androidx.compose.runtime.key(w.id) {
            val kind = ToolWidgetKinds.byType(w.type)
            if (kind != null) Row(
                Modifier.fillMaxWidth().clickable { app.showWidgetOptions(w.id) }.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(kind.label, style = MaterialTheme.typography.bodyLarge)
                    Text(if (w.place == "bar") "In the toolbar" else "Floating over pages", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                }
                ToolWidgetFace(w, floating = false)
                Spacer(Modifier.width(8.dp))
                Icon(Icons.Rounded.ChevronRight, null, tint = cs.onSurfaceVariant)
            }
        }
        SettingRow(Icons.Rounded.Add, "Add a widget", "Network speed, country and IP, or a slideshow", onTap = { app.addToolWidget() })
    }
    SettingsGroup("Toolbar look") {
        SettingRow(null, "How toolbar widgets look", "In the tab strip or title bar, and by the address bar", below = {
            Spacer(Modifier.height(8.dp))
            Segments(listOf("tab" to "Like a tab", "pill" to "Rounded cards"), app.settings.barWidgetLook) { v -> app.settings.update { barWidgetLook = v } }
        })
    }
    SettingsGroup {
        Text(
            "The IP widget asks ipwho.is (the same place list as the site sheet), over the same route as the tab you're on (Tor, a proxy or direct). " +
                "With Tor each site gets its own exit, so other sites may see a different address. The speed meter reads only secur-ify's own traffic.",
            Modifier.padding(20.dp), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
        )
    }
}
