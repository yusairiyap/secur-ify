package com.zr.securify.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.drag
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.testTag
import com.zr.securify.core.isTablet
import androidx.compose.foundation.border
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwipeVertical
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PictureInPicture
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.ViewDay
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.layoutId
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isFinite
import androidx.compose.ui.unit.sp
import com.zr.securify.core.App
import com.zr.securify.core.Accents
import com.zr.securify.data.Ink
import com.zr.securify.data.ToolWidget
import com.zr.securify.data.ToolWidgetKinds
import com.zr.securify.data.WidgetMath
import com.zr.securify.data.WidgetOption
import com.zr.securify.net.Online
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.material.icons.rounded.CloudOff
import com.zr.securify.web.MediaCenter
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
    /** Failures in a row, so it asks less and less often. */
    private val fails = HashMap<String, Int>()

    /** How long to wait after a failure: 15 seconds, doubling up to 8 minutes. */
    fun wait(route: String): Long = WidgetMath.backOff(15_000L, fails[route] ?: 0)

    /** The connection changed, so earlier failures mean nothing. */
    fun forgive(route: String) { fails.remove(route) }

    /** Which route the focused tab takes, and the proxy name its requests log in with. */
    fun routeOf(app: AppState): Pair<String, String> {
        val tab = app.model.focusedTab
        val s = app.settings
        val key = app.host.tabs[tab.id]?.proxyKey ?: if (tab.secure) "pending" else TabHolder.SHARED_KEY
        val mode = s.networkFor(tab.secure)
        return "$mode|$key" to key
    }

    suspend fun refresh(app: AppState, route: String, proxyKey: String) {
        if (busy[route] == true || proxyKey == "pending" || Online.state == Online.State.OFF) return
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
                fails.remove(route)
            } else {
                failed[route] = true
                fails.merge(route, 1, Int::plus)
            }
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

/** Draws [content] in the widget's own colours, or the theme's where it has none. */
@Composable
private fun WidgetPaint(w: ToolWidget, content: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val back = w.color(ToolWidget.BACK)
    // On a background of its own, text and icons from the theme might not show up.
    val ink = w.color(ToolWidget.INK) ?: back?.let(Ink::on)
    val accent = w.color(ToolWidget.ACCENT) ?: if (back != null) Ink.lift(cs.primary.toArgb(), back, Ink.on(back)) else null
    if (ink == null && accent == null) return content()
    val text = ink?.let { Color(it) } ?: cs.onSurface
    val scheme = cs.copy(
        primary = accent?.let { Color(it) } ?: cs.primary,
        onSurface = text,
        onSurfaceVariant = if (ink != null) text.copy(alpha = 0.75f) else cs.onSurfaceVariant,
    )
    MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
        if (ink == null) content()
        else CompositionLocalProvider(LocalContentColor provides text, content = content)
    }
}

/** A widget's face: what it shows, in a rounded pill. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ToolWidgetFace(own: ToolWidget, floating: Boolean, modifier: Modifier = Modifier, bare: Boolean = false, wide: Boolean = false, onTap: (() -> Unit)? = null, onHold: (() -> Unit)? = null, touches: MutableInteractionSource? = null, corner: androidx.compose.ui.unit.Dp = if (floating) 16.dp else 12.dp) {
    val cs = MaterialTheme.colorScheme
    val scale = when (own.text("size", "normal")) { "small" -> 0.85f; "large" -> 1.2f; else -> 1f }
    val shape = RoundedCornerShape(corner)
    // Over a picture, text and icons are light on a dimmed version of it, whatever the widget's colours.
    val cover = playingCover(own)
    val w = if (cover == null) own else own.withColors(mapOf(ToolWidget.INK to 0xFFFFFFFF.toInt(), ToolWidget.ACCENT to 0xFFFFFFFF.toInt()))
    val back = w.color(ToolWidget.BACK)?.let { Color(it) }
    val touch = if (onTap != null || onHold != null) Modifier.rightHold(onHold).combinedClickable(onClick = { onTap?.invoke() }, onLongClick = onHold) else Modifier
    if (bare) {
        // Part of a shared tab-shaped bar, which draws what's behind it (BarBack).
        // The bar lights it up too (BarGlow), told by [touches], so the light has the shape of its background.
        val press = if (onTap != null || onHold != null) Modifier.rightHold(onHold).combinedClickable(touches, null, onClick = { onTap?.invoke() }, onLongClick = onHold) else Modifier
        // The air at the sides can be tapped too. The slideshow is all picture and needs none.
        val air = if (w.type == "media" || LocalFaceRoom.current.isFinite) 0.dp else 4.dp
        Box(modifier.fillMaxHeight().then(press).padding(horizontal = air), contentAlignment = Alignment.Center) { WidgetPaint(w) { FaceOf(w, false, scale, wide, bare = true) } }
        return
    }
    Surface(
        modifier.clip(shape).then(touch),
        shape = shape,
        color = back ?: if (floating) App.colors.sheet.copy(alpha = 0.92f) else cs.surfaceContainerHighest.copy(alpha = 0.7f),
        shadowElevation = if (floating) 10.dp else 0.dp,
        border = if (floating) BorderStroke(0.5.dp, cs.outlineVariant.copy(alpha = 0.7f)) else null,
    ) {
        Box(Modifier.animateContentSize(spring(stiffness = 600f)), contentAlignment = Alignment.Center) {
            cover?.invoke(Modifier.matchParentSize())
            WidgetPaint(w) { FaceOf(w, floating, scale, wide) }
        }
    }
}

@Composable
private fun FaceOf(w: ToolWidget, floating: Boolean, scale: Float, wide: Boolean, bare: Boolean = false) = when (w.type) {
    "speed" -> SpeedFace(w, floating, scale)
    "ip" -> IpFace(w, floating, scale)
    "media" -> MediaFace(w, floating, scale, bare)
    "read" -> ReadFace(w, floating, scale)
    "scroll" -> ScrollFace(w, floating, scale)
    "blocked" -> BlockedFace(w, floating, scale)
    "playing" -> PlayingFace(w, floating, scale, wide)
    "timer" -> TimerFace(w, floating, scale)
    "clock" -> ClockFace(w, floating, scale)
    "weather" -> WeatherFace(w, floating, scale)
    "rates" -> RatesFace(w, floating, scale)
    "data" -> DataFace(w, floating, scale)
    "battery" -> BatteryFace(w, floating, scale)
    "power" -> PowerFace(w, floating, scale)
    "note" -> NoteFace(w, floating, scale)
    "extensions" -> ExtensionsFace(w, floating, scale)
    else -> Unit
}

@Composable
private fun SpeedFace(w: ToolWidget, floating: Boolean, scale: Float) {
    // Only counts while the app is on the screen.
    androidx.lifecycle.compose.LifecycleStartEffect(Unit) {
        NetMeter.acquire()
        onStopOrDispose { NetMeter.release() }
    }
    val cs = MaterialTheme.colorScheme
    val show = w.text("show", "both")
    val bits = w.text("unit", "bytes") == "bits"
    val arrows = w.flag("arrows", true)
    val graph = w.flag("graph", true)
    val downColor = cs.primary
    val upColor = w.color(ToolWidget.SECOND)?.let { Color(it) }
        ?: w.color(ToolWidget.BACK)?.let { Color(Ink.lift(App.colors.secondary.toArgb(), it, Ink.on(it))) } ?: App.colors.secondary
    val style = w.text("style", "fill")
    val room = LocalFaceRoom.current
    if (room.isFinite) {
        // Beside the address bar there may only be room for one number, over its unit and without the graph.
        val each = with(LocalDensity.current) { (11 * scale).sp.toDp() } * 0.62f
        val needs = maxOf(96.dp * scale, each * 9 + 20.dp * scale + (if (arrows) 14.dp else 0.dp) * scale)
        if (needs > room) {
            val up = show == "up"
            val (number, unit) = NetMeter.format(if (up) NetMeter.up else NetMeter.down, bits).split(' ')
            Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (up) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward, null, Modifier.size((14 * scale).dp), tint = if (up) upColor else downColor)
                Spacer(Modifier.width(3.dp))
                Column(Modifier.width(each * 4 + 2.dp)) {
                    val size = (11.5f * scale).sp
                    Text(number, fontSize = size, lineHeight = size, fontWeight = FontWeight.SemiBold, maxLines = 1, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"))
                    Text(unit, fontSize = size * 0.9f, lineHeight = size, color = cs.onSurfaceVariant, maxLines = 1)
                }
            }
            return
        }
    }
    // A fixed width, so the widget doesn't grow and shrink as the numbers change.
    // Large text sizes need more, and the digits are padded, so the numbers still keep one width.
    Box(Modifier.height((if (floating) 44 else 34).dp * scale).widthIn(min = (if (floating) 112 else 96).dp * scale)) {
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
                /** One bar a second. With both on, uploads stand in front of downloads. */
                fun bars(values: List<Float>, color: Color) {
                    val step = size.width / 30f
                    val start = size.width - step * values.size
                    values.forEachIndexed { i, v ->
                        val h = (v / top) * size.height * 0.85f
                        if (h >= 1f) drawRect(color.copy(alpha = 0.28f), Offset(start + i * step, size.height - h), Size(step * 0.7f, h))
                    }
                }
                if (style == "bars") {
                    if (show != "up") bars(downs.toList(), downColor)
                    if (show != "down") bars(ups.toList(), upColor)
                } else {
                    if (show != "up") line(downs.toList(), downColor, style == "fill")
                    if (show != "down") line(ups.toList(), upColor, style == "fill" && show == "up")
                }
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
    // chosen, when the internet comes back, and a little later after a failure, like while Tor is
    // still connecting. It rests while there's no internet or the app is out of sight.
    val owner = LocalLifecycleOwner.current
    val online = Online.state == Online.State.ON
    LaunchedEffect(route, minutes, online) {
        if (!online) return@LaunchedEffect
        IpInfo.forgive(route)
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val old = IpInfo.seen[route]
                val due = old == null || old.at < Online.backAt || (minutes > 0 && System.currentTimeMillis() - old.at > minutes * 60_000L)
                if (due) IpInfo.refresh(app, route, key)
                delay(if (IpInfo.failed[route] == true) IpInfo.wait(route) else if (minutes > 0) 60_000L else Long.MAX_VALUE / 4)
            }
        }
    }
    val text = ((if (floating) 12.5f else 11.5f) * scale).sp
    // Beside the address bar the address goes first, then the country code, down to the flag alone.
    val room = LocalFaceRoom.current
    val ipRoom = if (!room.isFinite) Dp.Infinity else room - 20.dp * scale - (if (w.flag("flag", true)) with(LocalDensity.current) { (17 * scale).sp.toDp() } * 1.4f + 6.dp else 0.dp)
    val each = with(LocalDensity.current) { text.toDp() } * 0.92f * 0.62f
    val showIp = w.flag("ip", true) && (!room.isFinite || each * (seen?.ip?.length ?: 0) <= ipRoom)
    val showCode = w.flag("code", true) && (each * 3 <= ipRoom || !w.flag("flag", true))
    Row(
        Modifier.heightIn(min = (if (floating) 44 else 34).dp * scale).padding(horizontal = (10 * scale).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // An address from before says nothing now.
        if (!online) {
            Icon(Icons.Rounded.CloudOff, "No internet", Modifier.size((16 * scale).dp), tint = cs.onSurfaceVariant)
            if (room.isFinite && room < 100.dp) return@Row
            Spacer(Modifier.width(6.dp))
            Text("Offline", fontSize = text, color = cs.onSurfaceVariant, maxLines = 1)
            return@Row
        }
        val asking = IpInfo.busy[route] == true
        // An answer that takes this long probably isn't coming, and a turning ring uses the battery.
        var slow by remember { mutableStateOf(false) }
        LaunchedEffect(asking) { slow = false; if (asking) { delay(8000); slow = true } }
        val busy = asking && !slow
        // Looking takes the picture's place, so the widget keeps its width.
        val shown by androidx.compose.animation.core.animateFloatAsState(if (busy) 0f else 1f, tween(160), label = "shown")
        @Composable
        fun Spinning(size: Dp, picture: @Composable () -> Unit) = Box(contentAlignment = Alignment.Center) {
            Box(Modifier.graphicsLayer { alpha = shown }) { picture() }
            if (shown < 1f) androidx.compose.material3.CircularProgressIndicator(Modifier.size(size).graphicsLayer { alpha = 1f - shown }, strokeWidth = 2.dp)
        }
        if (seen == null) {
            Spinning((14 * scale).dp) { Icon(Icons.Rounded.Language, null, Modifier.size((16 * scale).dp), tint = cs.onSurfaceVariant) }
            if (room.isFinite && room < 130.dp) return@Row
            Spacer(Modifier.width(6.dp))
            Text(
                when {
                    key == "pending" -> "Opens with the page"
                    slow || IpInfo.failed[route] == true -> "Can't check yet"
                    else -> "Checking…"
                },
                fontSize = text, color = cs.onSurfaceVariant, maxLines = 1,
            )
            return@Row
        }
        val top = buildList {
            if (showCode) add(seen.country)
            if (floating && w.flag("name", false)) add(IpInfo.countryName(seen.country))
        }.joinToString(" · ")
        val words = top.isNotEmpty() || showIp
        if (w.flag("flag", true)) {
            // A flag alone sits in the middle, with the same room on every side.
            Spinning(((if (floating) 18 else 16) * scale).dp) {
                Text(IpInfo.flag(seen.country), fontSize = ((if (floating) 20f else 17f) * scale).sp, lineHeight = ((if (floating) 20f else 17f) * scale).sp)
            }
            if (words) Spacer(Modifier.width(6.dp))
        }
        // With no flag to stand in for, the words dim instead.
        if (words) Column(Modifier.graphicsLayer { alpha = if (w.flag("flag", true)) 1f else 0.4f + 0.6f * shown }) {
            if (top.isNotEmpty()) Text(top, fontSize = text, lineHeight = text, fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (showIp) Text(
                seen.ip, fontSize = text * 0.92f, lineHeight = text, fontFamily = FontFamily.Monospace,
                color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MediaFace(w: ToolWidget, floating: Boolean, scale: Float, bare: Boolean) {
    val config = SlideConfig.parse(w.text("slides", ""))
    val shape = w.text("shape", "wide")
    // Beside the address bar the pictures fill the whole pill.
    val beside = LocalFaceRoom.current.isFinite
    val h = if (beside) ADDRESS_HEIGHT else (if (floating) 110 else 34).dp * scale
    val ratio = when (shape) { "square" -> 1f; "tall" -> 0.75f; else -> if (floating) 1.6f else 2.2f }
    val wide = (h * ratio).coerceAtMost(LocalFaceRoom.current)
    // In the tab-shaped bar the pictures are drawn behind (BarBack), so they can blend into what's beside them.
    if (bare) Box(Modifier.fillMaxHeight().width(wide))
    else SlideShow(
        config,
        Modifier.height(h).width(wide).clip(RoundedCornerShape(if (beside) ADDRESS_HEIGHT / 2 else if (floating) 16.dp else 10.dp)),
        maxWidth = if (floating) 600 else 240,
    )
}

/** What a tap on a widget does: most do the thing they're for; the rest open their options. */
private fun AppState.tapWidget(w: ToolWidget, wide: Boolean = false) {
    when (w.type) {
        "ip" -> {
            val (route, key) = IpInfo.routeOf(this)
            ui.launch { IpInfo.refresh(this@tapWidget, route, key) }
        }
        "read" -> ReadJump.toggle(this)
        "scroll" -> AutoScroll.toggle(this, w)
        "blocked" -> model.focusedTab.let { if (it.showHome) showWidgetOptions(w.id) else openSiteSheet(it, model.focusedPane) }
        "playing" -> {
            val tab = MediaCenter.tab
            when {
                tab == null -> showWidgetOptions(w.id)
                // With a play button of its own, the rest of it goes to the tab.
                (w.place == "float" || wide) && w.flag("play", true) -> model.selectTab(tab, model.paneOfTab(tab) ?: model.focusedPane)
                else -> MediaCenter.command("toggle")
            }
        }
        "timer" -> WidgetTimers.tap(this, w)
        "weather" -> if (w.config["lat"] == null) pickWeatherPlace(w.id) else ui.launch { WebFacts.refresh(this@tapWidget, weatherUrl(w)) }
        "rates" -> changeToolWidget(w.id) { it.with("from", it.text("to", "EUR")).with("to", it.text("from", "USD")) }
        "note" -> editWidgetNote(w.id)
        "extensions" -> showAddonMenu(null)
        else -> showWidgetOptions(w.id)
    }
}

/** Whether a widget in the tab-shaped bar has a colour or picture of its own behind it. */
@Composable
private fun barFilled(w: ToolWidget) = w.type == "media" || w.color(ToolWidget.BACK) != null || playingCover(w) != null

/**
 * The widgets of the tab-shaped bar side by side, with their colours and pictures behind them from
 * top to bottom. Where two meet, one melts into the other: the backgrounds overlap there, so what's
 * between them is a mix of the two and never the bar's own colour. Beside a widget without a
 * background they ease into the bar. With lines between the widgets they stop at the line instead.
 */
@Composable
private fun BarParts(list: List<ToolWidget>, lines: Boolean, part: @Composable RowScope.(Int, ToolWidget, MutableInteractionSource) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val filled = list.map { barFilled(it) }
    val touches = list.map { w -> androidx.compose.runtime.key(w.id) { remember { MutableInteractionSource() } } }
    androidx.compose.ui.layout.Layout(content = {
        list.forEachIndexed { i, w ->
            androidx.compose.runtime.key(w.id) {
                // The one before stays solid under this one while this one fades in over it.
                if (filled[i]) BarBack(w, i, softStart = !lines && i > 0, softEnd = !lines && i < list.lastIndex && !filled[i + 1])
            }
        }
        list.forEachIndexed { i, w ->
            androidx.compose.runtime.key(w.id) { BarGlow(w, i, touches[i], softStart = !lines && i > 0, softEnd = !lines && i < list.lastIndex) }
        }
        list.forEachIndexed { i, w ->
            androidx.compose.runtime.key(w.id) {
                Row(Modifier.layoutId("part").fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) { part(i, w, touches[i]) }
            }
        }
        if (lines) repeat(list.size - 1) { Box(Modifier.layoutId("line").width(1.dp).height(20.dp).background(cs.outlineVariant.copy(alpha = 0.7f))) }
    }) { all, c ->
        var left = c.maxWidth
        val parts = all.filter { it.layoutId == "part" }.map { m ->
            m.measure(c.copy(minWidth = 0, maxWidth = left)).also { if (c.hasBoundedWidth) left = (left - it.width).coerceAtLeast(0) }
        }
        val h = if (c.hasBoundedHeight) c.maxHeight else parts.maxOfOrNull { it.height } ?: 0
        val starts = parts.runningFold(0) { x, p -> x + p.width }
        // How far a background reaches past its own widget, never past the middle of the next.
        val reach = if (lines) 0 else minOf(BAR_BLEND.roundToPx(), (parts.minOfOrNull { it.width } ?: 0) / 2)
        val backs = all.filter { it.layoutId is Int }.map { m ->
            val i = m.layoutId as Int
            val x = if (i > 0) starts[i] - reach else 0
            val end = if (i < parts.lastIndex) starts[i + 1] + reach else starts[i + 1]
            x to m.measure(androidx.compose.ui.unit.Constraints.fixed(end - x, h))
        }
        val rules = all.filter { it.layoutId == "line" }.map { it.measure(androidx.compose.ui.unit.Constraints()) }
        layout(starts.last(), h) {
            backs.forEach { (x, p) -> p.placeRelative(x, 0) }
            parts.forEachIndexed { i, p -> p.placeRelative(starts[i], (h - p.height) / 2) }
            rules.forEachIndexed { i, p -> p.placeRelative(starts[i + 1], (h - p.height) / 2) }
        }
    }
}

/** How far a widget's background in the bar reaches into the next one while they blend. */
private val BAR_BLEND = 20.dp

/** Fades out what's drawn at the sides that are soft. */
private fun Modifier.softSides(softStart: Boolean, softEnd: Boolean): Modifier {
    if (!softStart && !softEnd) return this
    return this.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val wide = (BAR_BLEND.toPx() * 2).coerceAtMost(size.width / 2f)
        // Eased, so neither end of the fade shows as an edge.
        val stops = Array(9) { val t = it / 8f; t to Color.Black.copy(alpha = t * t * (3f - 2f * t)) }
        val turned = layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
        fun fade(onLeft: Boolean) {
            val edge = if (onLeft) 0f else size.width
            val inner = if (onLeft) wide else size.width - wide
            drawRect(Brush.horizontalGradient(*stops, startX = edge, endX = inner), blendMode = BlendMode.DstIn)
        }
        if (softStart) fade(!turned)
        if (softEnd) fade(turned)
    }
}

/**
 * Lights up a widget in the tab-shaped bar while a mouse is over it, it's pressed, or the keyboard
 * is on it. It takes the shape of the widget's background, soft sides and round corners included.
 */
@Composable
private fun BarGlow(w: ToolWidget, at: Int, touches: MutableInteractionSource, softStart: Boolean, softEnd: Boolean) {
    val over by touches.collectIsHoveredAsState()
    val pressed by touches.collectIsPressedAsState()
    val focused by touches.collectIsFocusedAsState()
    val light by animateFloatAsState(if (pressed) 0.2f else if (over || focused) 0.12f else 0f, tween(150), label = "glow")
    val back = w.color(ToolWidget.BACK)
    val ink = when {
        w.type == "media" || playingCover(w) != null -> Color.White
        back != null -> Color(Ink.on(back))
        else -> MaterialTheme.colorScheme.onSurface
    }
    Box(Modifier.layoutId(at)) {
        if (light > 0f) Box(Modifier.matchParentSize().softSides(softStart, softEnd).background(ink.copy(alpha = light)))
    }
}

/** One widget's colour or picture in the tab-shaped bar, fading at the sides that are soft. */
@Composable
private fun BarBack(w: ToolWidget, at: Int, softStart: Boolean, softEnd: Boolean) {
    Box(Modifier.layoutId(at).clipToBounds().softSides(softStart, softEnd)) {
        w.color(ToolWidget.BACK)?.let { Box(Modifier.matchParentSize().background(Color(it))) }
        if (w.type == "media") {
            // Something solid to blend with while a picture is still loading.
            Box(Modifier.matchParentSize().background(MaterialTheme.colorScheme.surfaceContainerHighest))
            SlideShow(SlideConfig.parse(w.text("slides", "")), Modifier.matchParentSize(), maxWidth = 240)
        }
        playingCover(w)?.invoke(Modifier.matchParentSize())
    }
}

/**
 * The toolbar's widgets. With more than one pane only the focused pane shows
 * them, so they don't repeat. [max] is how many fit. [end] sits inside the tab-shaped bar after the
 * last widget and shares its background; it's told a colour that can be read on that, or null.
 * Beside the address bar [room] is what they share: they show less to fit, and are as round as it.
 */
@Composable
fun BarWidgets(paneId: String, max: Int, inStrip: Boolean = false, room: Dp = Dp.Infinity, end: (@Composable (Color?) -> Unit)? = null) {
    val app = LocalApp.current
    val carry = app.barCarry
    val settled = ToolWidgetKinds.fitBar(carry.list, max)
    if (settled.isEmpty()) return
    // While the mouse carries one, the others make room where it would go, or close up when it's out of the bar.
    val moving = carry.widget != null && carry.pane == paneId
    val list = if (!moving) settled else carry.order.mapNotNull { id -> settled.firstOrNull { it.first.id == id } }
    val slack = with(LocalDensity.current) { 18.dp.toPx() }
    val pad = with(LocalDensity.current) { 8.dp.toPx() }
    DisposableEffect(paneId) { onDispose { carry.widgets.remove(paneId) } }
    val coming = carry.floating?.takeIf { carry.into == paneId }
    /** Where each one is, for the mouse, and how it gives way. */
    fun Modifier.spot(id: String) = onGloballyPositioned { carry.spots[carry.key(paneId, id)] = it.wholeBoundsInRoot() }.glides(moving || coming != null).leftBehind(carry.widget == id || coming == id)
    val mine = !app.model.multiPane || app.model.focusedPane == paneId
    val haptics = LocalHapticFeedback.current
    val cs = MaterialTheme.colorScheme
    val tabLook = app.settings.barWidgetLook == "tab"
    val place = if (!room.isFinite) Dp.Infinity else (room - 8.dp - (if (tabLook) 0.dp else 8.dp * (list.size - 1))) / list.sumOf { (if (it.second) 2 else 1).toInt() }
    val round = if (room.isFinite) ADDRESS_HEIGHT / 2 else 12.dp
    @Composable
    fun Sized(wide: Boolean, face: @Composable () -> Unit) = CompositionLocalProvider(LocalFaceRoom provides (if (wide) place * 2 else place), content = face)
    AnimatedVisibility(
        mine,
        Modifier.onGloballyPositioned { if (carry.widget == null) carry.widgets[paneId] = it.boundsInRoot() }.mouseCarry(
            find = { p -> carry.spotAt(paneId, p, settled.map { it.first.id }) },
            start = { id, at -> haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); carry.lift(paneId, id, true, settled.map { it.first.id }, at, carry.widgets[paneId] ?: Rect.Zero) },
            move = { carry.follow(it, slack) },
            end = { dropped ->
                val id = carry.widget
                val area = app.drag.area
                if (dropped && id != null && carry.out && area != null) { carry.float(id, area, pad); carry.drop(false) }
                else carry.drop(dropped)?.let { now -> app.saveToolWidgets(app.toolWidgets.byId(app.toolWidgets.map { it.id }.withOrder(now))) }
            },
        ),
        enter = fadeIn(tween(200)) + scaleIn(tween(200), 0.9f), exit = fadeOut(tween(150)) + scaleOut(tween(150), 0.9f),
    ) {
        if (list.isEmpty()) Box(Modifier.size(1.dp))
        else if (tabLook) {
            // One piece shaped like a tab, in the open tab's colour, blending from widget to widget, or with thin lines between them.
            // Against the screen's edge it runs right into it, without a corner or a gap.
            val shape = if (inStrip) RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp) else RoundedCornerShape(round)
            Row(
                Modifier.padding(horizontal = 4.dp).then(if (inStrip) Modifier.fillMaxHeight() else Modifier.height(ADDRESS_HEIGHT))
                    .clip(shape).background(if (inStrip) App.colors.card else cs.surfaceContainerHigh),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BarParts(list.map { it.first }, app.settings.barWidgetLines) { i, w, touches ->
                    val wide = list[i].second
                    Sized(wide) {
                        ToolWidgetFace(
                            w, floating = false, bare = true, wide = wide, touches = touches, modifier = Modifier.spot(w.id),
                            onTap = { app.tapWidget(w, wide) },
                            onHold = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); app.showWidgetOptions(w.id) },
                        )
                    }
                    if (i == list.lastIndex) end?.invoke(if (playingCover(w) != null) Color.White else w.color(ToolWidget.BACK)?.let { Color(Ink.on(it)) })
                }
            }
        } else {
            Row(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                for ((w, wide) in list) androidx.compose.runtime.key(w.id) {
                    Sized(wide) {
                        ToolWidgetFace(
                            w, floating = false, wide = wide, corner = round,
                            modifier = Modifier.spot(w.id).then(if (room.isFinite) Modifier.height(ADDRESS_HEIGHT) else Modifier),
                            onTap = { app.tapWidget(w, wide) },
                            onHold = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); app.showWidgetOptions(w.id) },
                        )
                    }
                }
            }
        }
    }
}

/** How tall the address bar is. Widgets beside it are the same, so they match. */
internal val ADDRESS_HEIGHT = 42.dp

/** A widget at its smallest beside the address bar, in dp, with the space around it. */
@Composable
internal fun smallestWidget(): Float = 80f * LocalDensity.current.fontScale.coerceIn(1f, 1.3f)

/** How many places the widgets of a [BarPlan] get: one more than there are when a player's buttons fit. */
internal fun AppState.barPlacesIn(plan: com.zr.securify.data.BarPlan): Int {
    val all = barCarry.list.count { it.place == "bar" }
    return if (plan.widgets == all && plan.widgets > 0 && plan.room / (plan.widgets + 1) >= 112f) plan.widgets + 1 else plan.widgets
}

/** How many places the toolbar's widgets take, out of [room]. */
fun AppState.barPlaces(room: Int): Int = ToolWidgetKinds.fitBar(barCarry.list, room).sumOf { (_, wide) -> (if (wide) 2 else 1).toInt() }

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
            val carry = app.barCarry
            val lift by animateFloatAsState(if (!dragging) 1f else if (carry.into != null) 0.86f else 1.06f, spring(stiffness = 600f), label = "lift")
            val alpha = w.text("opacity", "0.85").toFloatOrNull() ?: 0.85f
            val reach = with(density) { 12.dp.toPx() }
            val here = remember { arrayOfNulls<LayoutCoordinates>(1) }
            Box(
                Modifier
                    .offset { IntOffset(x.value.roundToInt(), y.value.roundToInt()) }
                    .onSizeChanged { size = it }
                    .graphicsLayer {
                        scaleX = lift; scaleY = lift
                        this.alpha = if (placed) (if (dragging) 1f else alpha) else 0f
                    }
                    .testTag("floating-${w.id}")
                    .onGloballyPositioned { here[0] = it }
                    .pointerInput(w.id, roomX, roomY) {
                        detectDragGestures(
                            onDragStart = { dragging = true; haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) },
                            onDragEnd = {
                                dragging = false
                                // Let go over the bar, it goes back in there.
                                if (carry.settle(w.id, true)) { haptics.performHapticFeedback(HapticFeedbackType.LongPress); return@detectDragGestures }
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
                            onDragCancel = { dragging = false; carry.settle(w.id, false) },
                        ) { change, amount ->
                            change.consume()
                            here[0]?.takeIf { it.isAttached }?.let { spot ->
                                val finger = spot.localToRoot(change.position)
                                val was = carry.into
                                carry.hover(w.id, finger, spot.boundsInRoot().translate(amount), reach, reach * 8)
                                if (carry.into != null && was == null) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            // While it's moved it can go up over the title bar too, which is above the pages.
                            val above = app.drag.area?.top ?: 0f
                            scope.launch {
                                x.snapTo((x.value + amount.x).coerceIn(pad, pad + roomX))
                                y.snapTo((y.value + amount.y).coerceIn(pad - above, pad + roomY))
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
        // A colour being mixed shows in the preview at once, and is saved when the finger lifts.
        var trying by remember { mutableStateOf<Map<String, Any>?>(null) }
        val w = app.toolWidgets.firstOrNull { it.id == id }?.let { saved -> trying?.let(saved::withColors) ?: saved }
        if (w == null) {
            LaunchedEffect(Unit) { close() }
            return@sheet
        }
        val kind = ToolWidgetKinds.byType(w.type) ?: return@sheet
        val cs = MaterialTheme.colorScheme
        // The widget itself, live, so each change shows at once. It stays put while the options scroll.
        Panel(toolIcon(w.type), kind.label, pinned = {
            Box(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 10.dp).clip(RoundedCornerShape(20.dp))
                    .background(cs.surfaceContainerLow).heightIn(min = 96.dp).padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                CompositionLocalProvider(LocalWidgetSample provides true) {
                    ToolWidgetFace(w, floating = w.place == "float", wide = w.flag("barButtons", false))
                }
            }
        }) {
            SettingsGroup("Where") {
                SettingsTile {
                    Segments(
                        listOf("bar" to "Toolbar", "float" to "Floating"), w.place,
                        icons = mapOf("bar" to Icons.Rounded.ViewDay, "float" to Icons.Rounded.PictureInPicture),
                    ) { v -> app.changeToolWidget(id) { it.copy(place = v) } }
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
            when (w.type) {
                "weather" -> SettingsGroup("Place") {
                    SettingRow(
                        Icons.Rounded.Place, "Place", value = w.text("place", "").ifEmpty { "Choose" }, onTap = { app.pickWeatherPlace(id) },
                        help = "Open-Meteo sees only this place",
                    )
                }
                "note" -> SettingsGroup("Note") {
                    SettingRow(Icons.AutoMirrored.Rounded.StickyNote2, "Write", onTap = { app.editWidgetNote(id) }, help = "Included in backups")
                }
                "playing" -> if (w.text("cover", "color") == "frame" && MediaCenter.isVideo && MediaCenter.tab != null) SettingsGroup("Picture") {
                    SettingRow(Icons.Rounded.Replay, "Take a new picture", onTap = { MediaCenter.command("frame") }, help = "Never from secure tabs")
                }
                "extensions" -> SettingsGroup("Icons") {
                    for (a in com.zr.securify.ext.ExtShelf.exts) SettingRow(null, a.name, art = { AddonIcon(a, 32.dp) }) { AppSwitch(a.pinned) { v -> a.pinned = v; com.zr.securify.ext.ExtShelf.save() } }
                    SettingRow(Icons.Rounded.Extension, "Manage extensions", onTap = { app.openExtensions() }, help = "Add, remove and set up")
                }
                "timer" -> SettingsGroup("Timer") {
                    SettingRow(Icons.Rounded.Replay, "Start over", onTap = { WidgetTimers.reset(id) }, help = "Stops and resets it")
                }
            }
            SettingsGroup("Show") {
                for (o in kind.options + ToolWidgetKinds.common) {
                    if (o.key == "opacity" && w.place != "float") continue
                    if (o.key == "barButtons" && w.place != "bar") continue
                    if (w.type == "timer" && w.text("mode", "down") == "up" && (o.key == "minutes" || o.key == "sound")) continue
                    when (o) {
                        is WidgetOption.Toggle -> SwitchRow(null, o.label, o.about, w.flag(o.key, o.default)) { v ->
                            app.changeToolWidget(id) { it.with(o.key, v) }
                        }
                        is WidgetOption.Choice -> SettingRow(null, o.label, below = {
                            Spacer(Modifier.height(8.dp))
                            Segments(o.choices, w.text(o.key, o.default)) { v ->
                                app.changeToolWidget(id) { it.with(o.key, v) }
                                // Another length or kind of timer starts from the beginning.
                                if (o.key == "mode" || o.key == "minutes") WidgetTimers.reset(id)
                            }
                        })
                        is WidgetOption.Pick -> {
                            val now = w.text(o.key, o.default)
                            SettingRow(null, o.label, value = o.choices.firstOrNull { it.first == now }?.second ?: now, onTap = {
                                app.ui.launch {
                                    val list = o.choices.map { (key, name) ->
                                        Choice(key, name, key.takeIf { w.type == "rates" }) { SettingIcon(toolIcon(w.type)) }
                                    }
                                    app.ui.pick(o.label, toolIcon(w.type), list, now)?.let { v -> app.changeToolWidget(id) { it.with(o.key, v) } }
                                }
                            })
                        }
                    }
                }
            }
            // A slideshow covers its whole widget, so there's nothing to colour.
            if (w.type != "media") WidgetColors(
                w, set = { trying = it.colors },
                commit = { trying?.let { c -> app.changeToolWidget(id) { it.withColors(c) } }; trying = null },
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton({
                    val before = app.toolWidgets
                    app.saveToolWidgets(before.filter { it.id != id })
                    WidgetTimers.reset(id)
                    AutoScroll.stop()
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

/** A widget's own colours, picked the same way as in the theme studio. */
@Composable
private fun WidgetColors(w: ToolWidget, set: (ToolWidget) -> Unit, commit: () -> Unit) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    var mixing by remember(w.id) { mutableStateOf<String?>(null) }
    val back = w.color(ToolWidget.BACK) ?: App.colors.sheet.toArgb()
    val accents = Accents.all.map { it.primary.toArgb() }

    @Composable
    fun Part(title: String, key: String, colors: List<Int>, now: Color, help: String? = null) = SettingRow(null, title, help = help, below = {
        val own = w.color(key)
        Spacer(Modifier.height(10.dp))
        Swatches(
            colors, own, auto = own == null, mixing = mixing == key,
            onAuto = { set(w.withColor(key, null)); mixing = null; commit() },
            onMix = { mixing = if (mixing == key) null else key },
        ) { set(w.withColor(key, it)); commit() }
        Mixer(mixing == key, own ?: now.toArgb(), { set(w.withColor(key, it)) }, commit)
        if (key == ToolWidget.INK && own != null && Ink.contrast(own, back) < 3.0) Text(
            "Hard to read on this background", Modifier.padding(top = 10.dp),
            style = MaterialTheme.typography.labelLarge, color = cs.error,
        )
    })
    val auto = "The first choice follows your theme, and changes with it"
    SettingsGroup("Colours") {
        Part("Background", ToolWidget.BACK, Bases, App.colors.sheet, auto)
        Part("Text", ToolWidget.INK, Inks, cs.onSurface, auto)
        if (w.type == "speed") {
            val show = w.text("show", "both")
            if (show != "up") Part("Download graph and arrow", ToolWidget.ACCENT, accents, cs.primary, auto)
            if (show != "down") Part("Upload graph and arrow", ToolWidget.SECOND, accents, App.colors.secondary, auto)
        } else if (w.type != "ip") Part("Icon", ToolWidget.ACCENT, accents, cs.primary, auto)
    }
    val others = app.toolWidgets.any { it.id != w.id && it.type != "media" && it.colors != w.colors }
    if (w.colors.isNotEmpty() || others) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton({ set(w.withColors(emptyMap())); mixing = null; commit() }, enabled = w.colors.isNotEmpty()) { Text("Follow theme") }
        if (others) TextButton({
            val before = app.toolWidgets
            app.saveToolWidgets(before.map { if (it.type == "media") it else it.withColors(w.colors) })
            app.ui.snack("All widgets match", "Undo") { app.saveToolWidgets(before) }
        }) { Text("Use on all widgets") }
    }
}

internal fun toolIcon(type: String): ImageVector = when (type) {
    "speed" -> Icons.Rounded.Speed
    "media" -> Icons.Outlined.PhotoLibrary
    "extensions" -> Icons.Rounded.Extension
    "read" -> Icons.AutoMirrored.Rounded.MenuBook
    "scroll" -> Icons.Rounded.SwipeVertical
    "blocked" -> Icons.Rounded.Shield
    "playing" -> Icons.Rounded.MusicNote
    "timer" -> Icons.Rounded.Timer
    "clock" -> Icons.Rounded.Schedule
    "weather" -> Icons.Rounded.WbSunny
    "rates" -> Icons.Rounded.CurrencyExchange
    "data" -> Icons.Rounded.DataUsage
    "battery" -> Icons.Rounded.BatteryFull
    "power" -> Icons.Rounded.Bolt
    "note" -> Icons.AutoMirrored.Rounded.StickyNote2
    else -> Icons.Rounded.Language
}

/** Picks a kind of widget to add, then opens its options. */
fun AppState.addToolWidget(place: String? = null) = ui.launch {
    val kinds = ToolWidgetKinds.list.map { k -> Choice(k.type, k.label, k.about) { SettingIcon(toolIcon(k.type)) } }
    val type = ui.pick("Add a widget", Icons.Rounded.Widgets, kinds) ?: return@launch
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
            SettingsTile { Text("None yet", style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant) }
        }
        WidgetOrder(list)
        SettingRow(Icons.Rounded.Add, "Add a widget", onTap = { app.addToolWidget() })
    }
    SettingsGroup("Toolbar look") {
        SettingsTile {
            Segments(listOf("tab" to "Like a tab", "pill" to "Rounded cards"), app.settings.barWidgetLook) { v -> app.settings.update { barWidgetLook = v } }
        }
        if (app.settings.barWidgetLook == "tab") SwitchRow(
            Icons.Rounded.VerticalSplit, "Lines between widgets", "Off: colours blend together",
            app.settings.barWidgetLines,
        ) { v -> app.settings.update { barWidgetLines = v } }
        // Only a desktop window has a title bar.
        if (app.settings.captionTabs && (isTablet() || captionTabsShown())) SliderRow(
            Icons.Rounded.VerticalSplit, "Nearer the window buttons", app.settings.captionNear.toFloat(), 0f..60f, 14,
            help = "For a desktop window's title bar", show = { "${it.toInt()} dp" },
        ) { v -> app.settings.update { captionNear = v.toInt() } }
    }
}

/** The widgets as cards. Drag one by its handle, or hold it anywhere, to change the order they show in. */
@Composable
private fun WidgetOrder(list: List<ToolWidget>) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val reorder = remember { Reorder() }
    val bounds = remember { mutableStateMapOf<String, Rect>() }
    val at = remember { arrayOfNulls<LayoutCoordinates>(1) }
    // Letting go of a held card shouldn't also open it.
    var held by remember { mutableStateOf(false) }
    val many = list.size > 1

    fun root(p: Offset) = at[0]?.takeIf { it.isAttached }?.localToRoot(p)
    fun lift(p: Offset) {
        val r = root(p) ?: return
        val order = app.toolWidgets.map { it.id }
        val id = order.firstOrNull { bounds[it]?.contains(r) == true } ?: return
        if (reorder.start(order, bounds, id, r)) { held = true; haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
    }
    fun move(change: PointerInputChange) {
        if (!reorder.busy) return
        change.consume()
        if (root(change.position)?.let { reorder.move(it) } == true) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    fun over(keep: Boolean) {
        if (!keep) reorder.cancel()
        scope.launch { delay(80); held = false }
        if (keep) scope.launch {
            reorder.drop { f, t ->
                val now = app.toolWidgets.toMutableList()
                if (f in now.indices && t in now.indices) { now.add(t, now.removeAt(f)); app.saveToolWidgets(now) }
            }
        }
    }
    val grip = remember { mutableStateMapOf<String, Rect>() }

    if (many) SettingsTile {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.DragIndicator, null, Modifier.size(20.dp), tint = cs.primary)
            Spacer(Modifier.width(12.dp))
            Text(
                "Drag to change the order. In the toolbar, the top one comes first.",
                style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
            )
        }
    }
    Column(
        Modifier.fillMaxWidth()
            .onGloballyPositioned { at[0] = it }
            // The handle moves its card at once; anywhere else it's held first, so the page can still scroll.
            .pointerInput(many) {
                if (many) awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (root(down.position)?.let { r -> grip.values.any { it.contains(r) } } != true) return@awaitEachGesture
                    val go = awaitVerticalTouchSlopOrCancellation(down.id) { c, _ -> c.consume() } ?: return@awaitEachGesture
                    lift(down.position)
                    move(go)
                    val done = drag(go.id) { move(it) }
                    if (reorder.busy) over(done)
                }
            }
            .pointerInput(many) {
                if (many) detectDragGesturesAfterLongPress(
                    onDragStart = { if (!reorder.busy) lift(it) },
                    onDrag = { change, _ -> move(change) },
                    onDragEnd = { if (reorder.busy) over(true) },
                    onDragCancel = { if (reorder.busy) over(false) },
                )
            },
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        for (w in list) androidx.compose.runtime.key(w.id) {
            val kind = ToolWidgetKinds.byType(w.type)
            val lifted = reorder.isLifted(w.id)
            val shift by rememberShift(reorder, w.id)
            DisposableEffect(w.id) { onDispose { bounds.remove(w.id); grip.remove(w.id) } }
            if (kind != null) Box(
                Modifier.zIndex(if (lifted) 5f else 0f)
                    .onGloballyPositioned { if (!reorder.busy) bounds[w.id] = it.wholeBoundsInRoot() }
                    .graphicsLayer {
                        translationY = if (lifted) reorder.liftedOffset().y else if (reorder.busy) shift.y else 0f
                        val k = if (lifted && !reorder.landing) 1.03f else 1f
                        scaleX = k; scaleY = k
                        shape = RoundedCornerShape(if (lifted) 16.dp else 7.dp)
                        clip = true
                        shadowElevation = if (lifted) 16f else 0f
                    }
                    .background(if (lifted) cs.surfaceContainerHighest else Color.Transparent),
            ) {
                SettingRow(
                    toolIcon(w.type), kind.label, if (w.place == "bar") "Toolbar" else "Floating",
                    onTap = { if (!held) app.showWidgetOptions(w.id) },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ToolWidgetFace(w, floating = false)
                        if (many) {
                            Spacer(Modifier.width(4.dp))
                            Box(
                                Modifier.size(40.dp).onGloballyPositioned { if (!reorder.busy) grip[w.id] = it.wholeBoundsInRoot() },
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Rounded.DragIndicator, "Drag to move", Modifier.size(22.dp), tint = cs.onSurfaceVariant) }
                        }
                    }
                }
            }
        }
    }
}
