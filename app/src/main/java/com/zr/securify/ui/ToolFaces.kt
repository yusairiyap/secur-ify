package com.zr.securify.ui

import android.media.AudioManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import com.zr.securify.data.ToolWidgetKinds
import android.animation.ObjectAnimator
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.RingtoneManager
import android.os.BatteryManager
import android.os.SystemClock
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwipeVertical
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isFinite
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.zr.securify.data.DataTally
import com.zr.securify.data.ToolWidget
import com.zr.securify.data.PowerSense
import com.zr.securify.data.WidgetMath
import com.zr.securify.net.AdFilter
import com.zr.securify.net.Blocklist
import com.zr.securify.net.LocalProxy
import com.zr.securify.net.Online
import com.zr.securify.web.MediaCenter
import com.zr.securify.web.TabHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URLEncoder
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** The shape most widgets share: something small at the start, then one or two short lines. */
@Composable
private fun LineFace(
    floating: Boolean, scale: Float, top: String, bottom: String? = null,
    /** The narrowest the words get, so numbers that change don't push the widgets beside them. */
    least: Int = 0,
    after: (@Composable () -> Unit)? = null,
    /** Brief wording for a narrow toolbar: null when [top] is brief already, empty when the icon says enough. */
    short: String? = null,
    shortBottom: String? = null,
    /** Words that still help when they're cut short, like a title. */
    cut: Boolean = false,
    lead: @Composable () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val text = ((if (floating) 12.5f else 11.5f) * scale).sp
    val room = LocalFaceRoom.current
    if (room.isFinite) {
        SmallFace(room, scale, text, top, bottom, short ?: top, if (short == null && shortBottom == null) null else shortBottom, cut, after, lead)
        return
    }
    Row(
        Modifier.heightIn(min = (if (floating) 44 else 34).dp * scale).padding(horizontal = (10 * scale).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        lead()
        Spacer(Modifier.width((7 * scale).dp))
        Column(Modifier.widthIn(min = least.dp * scale, max = (if (floating) 180 else 92).dp * scale)) {
            // Digits all as wide as each other, so a running clock keeps still.
            Text(top, fontSize = text, lineHeight = text * 1.1f, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"))
            if (!bottom.isNullOrEmpty()) Text(
                bottom, fontSize = text * 0.9f, lineHeight = text * 1.1f, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            )
        }
        after?.invoke()
    }
}

/** How wide a widget may get beside the address bar; without a limit elsewhere. */
internal val LocalFaceRoom = androidx.compose.runtime.compositionLocalOf { Dp.Infinity }

/** A widget beside the address bar: the most it can show in [room], with the same text size throughout. */
@Composable
private fun SmallFace(
    room: Dp, scale: Float, text: androidx.compose.ui.unit.TextUnit, top: String, bottom: String?, short: String, shortBottom: String?, cut: Boolean,
    after: (@Composable () -> Unit)?, lead: @Composable () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum", fontSize = text, lineHeight = text * 1.1f)
    val strong = style.copy(fontWeight = FontWeight.SemiBold)
    fun wide(s: String?, st: androidx.compose.ui.text.TextStyle) =
        if (s.isNullOrEmpty()) 0f else with(density) { measurer.measure(s, st, maxLines = 1).size.width.toDp().value + 1f }
    val most = 92f * scale
    val second = style.copy(fontSize = text * 0.9f)
    val icon = 20f * scale + 4f
    val pad = 8f
    // The player's buttons have places of their own, so the words only get what those leave.
    val left = room.value - pad * 2 - (if (after != null) 96f * scale else 0f)
    val fit = com.zr.securify.data.FaceFit.pick(
        left, icon, wide(top, strong).coerceAtMost(most), wide(bottom, second).coerceAtMost(most), wide(short, strong), wide(shortBottom, second),
    )
    val trimmed = cut && !fit.words && left - icon >= 40f
    Row(Modifier.padding(horizontal = pad.dp), verticalAlignment = Alignment.CenterVertically) {
        if (fit.icon) lead()
        if (fit.words || trimmed) {
            if (fit.icon) Spacer(Modifier.width(4.dp))
            Column(
                Modifier.widthIn(max = if (trimmed) (left - icon).dp else most.dp),
                horizontalAlignment = if (fit.icon) Alignment.Start else Alignment.CenterHorizontally,
            ) {
                Text(if (fit.short && !trimmed) short else top, style = strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val under = if (trimmed) bottom else if (!fit.second) null else if (fit.short) shortBottom else bottom
                if (!under.isNullOrEmpty()) Text(under, style = second, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        after?.invoke()
    }
}

@Composable
private fun FaceIcon(icon: ImageVector, scale: Float, tint: Color = MaterialTheme.colorScheme.primary) =
    Icon(icon, null, Modifier.size((18 * scale).dp), tint = tint)

@Composable
private fun FaceRing(share: Float, scale: Float) = CircularProgressIndicator(
    progress = { share.coerceIn(0f, 1f) }, modifier = Modifier.size((20 * scale).dp), strokeWidth = (3 * scale).dp,
    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f), gapSize = 0.dp,
)

// ---- Reading ----

/** Counts words, and characters of languages written without spaces, about two to a word. */
private const val COUNT_WORDS = """(function(){try{
  var e=document.querySelector('article')||document.querySelector('main')||document.body;
  var t=((e&&e.innerText)||'').slice(0,400000);
  var c=(t.match(/[\u3040-\u30ff\u3400-\u9fff]/g)||[]).length;
  return Math.round((t.match(/[^\s\u3040-\u30ff\u3400-\u9fff]+/g)||[]).length+c/2);
}catch(e){return 0}})()"""

@Composable
internal fun ReadFace(w: ToolWidget, floating: Boolean, scale: Float) {
    val app = LocalApp.current
    val tab = app.model.focusedTab
    val minutes = w.flag("minutes", true)
    var words by remember(tab.id, tab.url) { mutableIntStateOf(0) }
    LaunchedEffect(tab.id, tab.url, tab.loading, tab.showHome, minutes) {
        if (!minutes || tab.loading || tab.showHome) return@LaunchedEffect
        // Pages often fill in their text just after they finish loading.
        delay(800)
        app.host.tabs[tab.id]?.webView?.evaluateJavascript(COUNT_WORDS) { words = it?.toDoubleOrNull()?.toInt() ?: 0 }
    }
    val share = if (tab.showHome) 0f else tab.readShare
    val left = WidgetMath.minutesLeft(words, share)
    LineFace(
        floating, scale, "${(share * 100).roundToInt()}%",
        // Very short pages have no reading time worth telling.
        if (!minutes || tab.showHome || words < 60) null else if (share >= 0.99f) "Finished" else "$left min left",
        least = 34, shortBottom = if (!minutes || tab.showHome || words < 60 || share >= 0.99f) null else "$left min",
    ) { FaceRing(share, scale) }
}

/** Tap for the top of the page, and again to go back to where you were. */
internal object ReadJump {
    private var from: Triple<String, String, Int>? = null

    fun toggle(app: AppState) {
        val tab = app.model.focusedTab
        val wv = app.host.tabs[tab.id]?.webView ?: return
        if (tab.showHome) return
        val back = from?.takeIf { it.first == tab.id && it.second == tab.url }?.third
        val to = if (wv.scrollY > 0) { from = Triple(tab.id, tab.url, wv.scrollY); 0 } else back ?: return
        AutoScroll.stop()
        ObjectAnimator.ofInt(wv, "scrollY", to).setDuration(350).start()
    }
}

/** Moves the page down slowly, one tab at a time, until its end, another tab or a tap. */
internal object AutoScroll {
    /** The tab being scrolled, or null. */
    var tab by mutableStateOf<String?>(null)
        private set
    /** Which widget started it, so only that one's speed counts. */
    var widget: String? = null
        private set
    /** In dp a second. */
    var speed = 45f
    private var job: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + AndroidUiDispatcher.Main)

    fun stop() {
        job?.cancel()
        job = null
        tab = null
    }

    fun toggle(app: AppState, w: ToolWidget) {
        if (tab != null) return stop()
        val t = app.model.focusedTab
        val wv = app.host.tabs[t.id]?.webView
        if (t.showHome || wv == null) return app.ui.toast("Open a page first")
        if (!wv.canScrollVertically(1)) return app.ui.toast("There's nothing more to scroll here")
        speed = w.text("speed", "45").toFloatOrNull() ?: 45f
        widget = w.id
        tab = t.id
        val density = wv.resources.displayMetrics.density
        job = scope.launch {
            val view = app.activity.window.decorView
            // Reading without touching would otherwise let the screen turn off.
            view.keepScreenOn = true
            try {
                var last = withFrameNanos { it }
                var part = 0f
                while (
                    app.model.focusedTab.id == t.id && !t.showHome && !app.model.fullscreen &&
                    app.activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) &&
                    app.host.tabs[t.id]?.webView === wv
                ) {
                    val now = withFrameNanos { it }
                    // A slow frame moves a little, never a jump.
                    part += speed * density * ((now - last) / 1e9f).coerceIn(0f, 0.1f)
                    last = now
                    val whole = part.toInt()
                    if (whole > 0) {
                        part -= whole
                        if (!wv.canScrollVertically(1)) break
                        wv.scrollBy(0, whole)
                    }
                }
            } finally {
                view.keepScreenOn = false
                // A newer run may already have taken over.
                if (job === coroutineContext[Job]) { job = null; tab = null }
            }
        }
    }
}

@Composable
internal fun ScrollFace(w: ToolWidget, floating: Boolean, scale: Float) {
    val on = AutoScroll.tab != null
    val speed = w.text("speed", "45")
    // Changing the speed counts straight away, while it runs.
    SideEffect { if (AutoScroll.widget == w.id) AutoScroll.speed = speed.toFloatOrNull() ?: 45f }
    LineFace(floating, scale, if (on) "Scrolling" else "Auto scroll", when (speed) { "20" -> "Slow"; "90" -> "Fast"; else -> "Normal" }, least = 60, short = "") {
        FaceIcon(if (on) Icons.Rounded.Pause else Icons.Rounded.SwipeVertical, scale)
    }
}

// ---- This page ----

@Composable
internal fun BlockedFace(w: ToolWidget, floating: Boolean, scale: Float) {
    val tab = LocalApp.current.model.focusedTab
    val here = if (tab.showHome) 0 else tab.blocked
    // Plain counters, so they're read again whenever the page's own count moves.
    val total = remember(tab.id, tab.blocked, tab.loading) { Blocklist.blockedCount.get() + AdFilter.blocked.get() }
    LineFace(floating, scale, "$here blocked", if (w.flag("total", true)) String.format(Locale.US, "%,d in total", total) else null, short = "$here") {
        FaceIcon(Icons.Rounded.Shield, scale)
    }
}

/** On while a widget is only a preview, so one with nothing to show yet uses an example. */
internal val LocalWidgetSample = staticCompositionLocalOf { false }

/** What a now playing widget has behind it: the video's picture, dimmed. Null when it's just its colour. */
@Composable
internal fun playingCover(w: ToolWidget): (@Composable (Modifier) -> Unit)? {
    if (w.type != "playing" || w.text("cover", "color") != "frame") return null
    val picture = MediaCenter.picture
    val sample = MediaCenter.tab == null && LocalWidgetSample.current
    if (picture == null && !sample) return null
    return { modifier ->
        if (picture != null) Image(remember(picture) { picture.asImageBitmap() }, null, modifier, contentScale = ContentScale.Crop)
        else Box(modifier.background(Brush.linearGradient(listOf(Color(0xFF3B6EA8), Color(0xFFB3589A), Color(0xFFE79A5B)))))
        Box(modifier.background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.42f), Color.Black.copy(alpha = 0.62f)))))
    }
}

@Composable
internal fun PlayingFace(w: ToolWidget, floating: Boolean, scale: Float, wide: Boolean) {
    val cs = MaterialTheme.colorScheme
    val sample = MediaCenter.tab == null && LocalWidgetSample.current
    if (MediaCenter.tab == null && !sample) {
        LineFace(floating, scale, "Not playing", short = "") { FaceIcon(Icons.Rounded.MusicNote, scale, cs.onSurfaceVariant) }
        return
    }
    val playing = MediaCenter.playing
    val titled = w.flag("title", true)
    val title = if (sample) "Song or video" else MediaCenter.shownTitle
    val artist = if (sample) "Who it's by" else MediaCenter.shownArtist
    val state = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow
    val buttons = ToolWidgetKinds.playingButtons(w)
    if (!floating) {
        val some = if (wide) ToolWidgetKinds.fewButtons(buttons, if (titled) 3 else 6) else emptyList()
        if (some.isNotEmpty() && !titled) {
            Row(Modifier.heightIn(min = 34.dp * scale).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                for (b in some) PlayingButton(b, 32.dp * scale)
            }
            return
        }
        LineFace(
            false, scale, if (titled) title else if (playing) "Playing" else "Paused", artist.takeIf { titled }, short = "", cut = titled,
            after = if (some.isEmpty()) null else ({ for (b in some) PlayingButton(b, 32.dp * scale) }),
        ) { FaceIcon(if (some.isEmpty()) state else Icons.Rounded.MusicNote, scale) }
        return
    }
    // The title, then the player buttons, then volume and download when they're on.
    val main = buttons.filter { it !in listOf("quieter", "louder", "download") }
    val more = buttons - main.toSet()
    Column(
        Modifier.width(IntrinsicSize.Max).widthIn(min = if (titled) 176.dp * scale else 0.dp).padding(horizontal = (8 * scale).dp, vertical = (6 * scale).dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (titled || buttons.isEmpty()) Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            FaceIcon(Icons.Rounded.MusicNote, scale)
            Spacer(Modifier.width((8 * scale).dp))
            Column(Modifier.widthIn(max = 190.dp * scale)) {
                Text(title, fontSize = (13 * scale).sp, lineHeight = (16 * scale).sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (artist.isNotEmpty()) Text(artist, fontSize = (11.5f * scale).sp, lineHeight = (14 * scale).sp, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (main.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
            for (b in main) PlayingButton(b, 40.dp * scale, strong = b == "toggle")
        }
        if (more.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) { for (b in more) PlayingButton(b, 40.dp * scale) }
    }
}

@Composable
private fun PlayingButton(what: String, size: Dp, strong: Boolean = false) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val playing = MediaCenter.playing
    val sample = LocalWidgetSample.current
    val (icon, label) = when (what) {
        "prev" -> Icons.Rounded.SkipPrevious to "Previous"
        "back" -> Icons.Rounded.Replay10 to "10 seconds back"
        "toggle" -> if (playing) Icons.Rounded.Pause to "Pause" else Icons.Rounded.PlayArrow to "Play"
        "fwd" -> Icons.Rounded.Forward10 to "10 seconds forward"
        "next" -> Icons.Rounded.SkipNext to "Next"
        "quieter" -> Icons.AutoMirrored.Rounded.VolumeDown to "Volume down"
        "louder" -> Icons.AutoMirrored.Rounded.VolumeUp to "Volume up"
        else -> Icons.Rounded.Download to "Download"
    }
    val on = MediaCenter.tab == null || when (what) { "next" -> MediaCenter.canNext; "download" -> MediaCenter.isVideo; else -> true }
    IconButton(
        { if (!sample) app.playingCommand(what) },
        Modifier.size(size).then(if (strong) Modifier.padding(2.dp).background(cs.primary.copy(alpha = 0.18f), CircleShape) else Modifier),
        enabled = on,
    ) { Icon(icon, label, Modifier.size(size * 0.56f), tint = (if (strong) cs.primary else cs.onSurface).copy(alpha = if (on) 1f else 0.38f)) }
}

private fun AppState.playingCommand(what: String) {
    when (what) {
        "quieter", "louder" -> activity.getSystemService(AudioManager::class.java).adjustStreamVolume(
            AudioManager.STREAM_MUSIC, if (what == "louder") AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI,
        )
        "download" -> {
            val tab = model.tabs.firstOrNull { it.id == MediaCenter.tab } ?: return
            MediaCenter.info { downloadVideo(tab, it) }
        }
        else -> MediaCenter.command(what)
    }
}

// ---- Time ----

/** The timers behind timer widgets. They carry on while their widget is out of sight. */
internal object WidgetTimers {
    class Run(val since: Long?, val kept: Long, val done: Boolean = false) {
        fun elapsed(now: Long) = kept + (since?.let { (now - it).coerceAtLeast(0) } ?: 0)
    }

    val runs = mutableStateMapOf<String, Run>()
    private val jobs = HashMap<String, Job>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** How long a countdown is, or null for a stopwatch. */
    fun length(w: ToolWidget): Long? =
        if (w.text("mode", "down") == "up") null else (w.text("minutes", "25").toLongOrNull() ?: 25L) * 60_000

    fun reset(id: String) {
        jobs.remove(id)?.cancel()
        runs.remove(id)
    }

    /** Start, pause, carry on; after it has ended, back to the beginning. */
    fun tap(app: AppState, w: ToolWidget) {
        val now = SystemClock.elapsedRealtime()
        val run = runs[w.id]
        jobs.remove(w.id)?.cancel()
        when {
            run?.done == true -> runs.remove(w.id)
            run?.since != null -> runs[w.id] = Run(null, run.elapsed(now))
            else -> {
                val going = Run(now, run?.kept ?: 0)
                runs[w.id] = going
                val length = length(w) ?: return
                jobs[w.id] = scope.launch {
                    while (true) {
                        val left = length - going.elapsed(SystemClock.elapsedRealtime())
                        if (left <= 0) break
                        // Short waits, because a long one stands still while the phone sleeps.
                        delay(left.coerceAtMost(1000))
                    }
                    jobs.remove(w.id)
                    runs[w.id] = Run(null, length, done = true)
                    app.ui.notify("Time's up", Icons.Rounded.Timer, long = true, detail = "${length / 60_000} minutes")
                    if (app.toolWidgets.firstOrNull { it.id == w.id }?.flag("sound", true) == true) runCatching {
                        RingtoneManager.getRingtone(app.activity, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.play()
                    }
                }
            }
        }
    }
}

@Composable
internal fun TimerFace(w: ToolWidget, floating: Boolean, scale: Float) {
    val run = WidgetTimers.runs[w.id]
    val length = WidgetTimers.length(w)
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(run) {
        now = SystemClock.elapsedRealtime()
        while (run?.since != null) {
            // Wakes just after each whole second of the timer.
            delay(1005 - run.elapsed(now) % 1000)
            now = SystemClock.elapsedRealtime()
        }
    }
    val gone = run?.elapsed(now) ?: 0
    // Rounded up, so a countdown starts on its full length and ends on 0:00.
    val seconds = if (length != null) ((length - gone).coerceAtLeast(0) + 999) / 1000 else gone / 1000
    val state = when {
        run?.done == true -> "Time's up"
        run?.since != null -> if (length != null) "left" else "running"
        run != null -> "Paused"
        else -> "Tap to start"
    }
    LineFace(floating, scale, WidgetMath.clock(seconds), state, least = 58, short = WidgetMath.clock(seconds), after = if (floating && run != null) ({
        Spacer(Modifier.width(4.dp))
        IconButton({ WidgetTimers.reset(w.id) }, Modifier.size((40 * scale).dp)) { Icon(Icons.Rounded.Replay, "Start over", Modifier.size((20 * scale).dp)) }
    }) else null) {
        if (length != null && run != null) FaceRing(1f - gone.toFloat() / length, scale) else FaceIcon(Icons.Rounded.Timer, scale)
    }
}

@Composable
internal fun ClockFace(w: ToolWidget, floating: Boolean, scale: Float) {
    val context = LocalContext.current
    val place = w.text("zone", "")
    val seconds = w.flag("seconds", false)
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(seconds) {
        val step = if (seconds) 1000L else 60_000L
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = System.currentTimeMillis()
                delay(step - now % step + 5)
            }
        }
    }
    val full = when (w.text("hours", "phone")) { "12" -> false; "24" -> true; else -> android.text.format.DateFormat.is24HourFormat(context) }
    val zone = runCatching { ZoneId.of(place) }.getOrNull() ?: ZoneId.systemDefault()
    val time = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(now), zone)
    val pattern = (if (full) "HH:mm" else "h:mm") + (if (seconds) ":ss" else "") + (if (full) "" else " a")
    val city = if (place.isEmpty()) null else com.zr.securify.data.ToolWidgetKinds.zoneName(place)
    val date = if (w.flag("date", true)) time.format(DateTimeFormatter.ofPattern(if (city != null) "EEE" else "EEE d MMM")) else null
    LineFace(floating, scale, time.format(DateTimeFormatter.ofPattern(pattern)), listOfNotNull(city, date).joinToString(" · "),
        short = time.format(DateTimeFormatter.ofPattern(if (full) "HH:mm" else "h:mm")), shortBottom = if (full) null else time.format(DateTimeFormatter.ofPattern("a")),
    ) {
        FaceIcon(Icons.Rounded.Schedule, scale)
    }
}

// ---- From the web ----

/** Small answers from web services, kept by address so two widgets asking the same thing ask once. */
internal object WebFacts {
    class Fact(val data: JSONObject, val at: Long)

    val got = mutableStateMapOf<String, Fact>()
    val failed = mutableStateMapOf<String, Boolean>()
    private val busy = HashSet<String>()
    private val fails = HashMap<String, Int>()

    /** A minute after a failure, doubling up to about half an hour. */
    fun wait(url: String): Long = WidgetMath.backOff(60_000L, fails[url] ?: 0)

    fun forgive(url: String) { fails.remove(url) }

    /** Asks on the route normal tabs use. */
    suspend fun ask(app: AppState, url: String): JSONObject? = withContext(Dispatchers.IO) {
        runCatching { JSONObject(app.host.downloads.ask(url, TabHolder.SHARED_KEY)) }.getOrNull()
    }

    suspend fun refresh(app: AppState, url: String) {
        if (!busy.add(url)) return
        try {
            val data = ask(app, url)
            if (data != null) { got[url] = Fact(data, System.currentTimeMillis()); failed.remove(url); fails.remove(url) } else { failed[url] = true; fails.merge(url, 1, Int::plus) }
        } finally {
            busy.remove(url)
        }
    }
}

/** The answer at [url], asked again after [minutes] while the app is on screen, and sooner after a failure. */
@Composable
private fun rememberFact(url: String?, minutes: Int): JSONObject? {
    val app = LocalApp.current
    val owner = LocalLifecycleOwner.current
    val online = Online.state == Online.State.ON
    LaunchedEffect(url, minutes, online) {
        if (url == null || !online) return@LaunchedEffect
        WebFacts.forgive(url)
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val age = WebFacts.got[url]?.let { System.currentTimeMillis() - it.at } ?: Long.MAX_VALUE
                val wait = minutes * 60_000L
                if (age >= wait) WebFacts.refresh(app, url)
                delay(if (WebFacts.failed[url] == true) WebFacts.wait(url) else if (age >= wait) wait else wait - age)
            }
        }
    }
    return url?.let { WebFacts.got[it]?.data }
}

internal fun weatherUrl(w: ToolWidget): String =
    "https://api.open-meteo.com/v1/forecast?latitude=${w.number("lat", 0.0)}&longitude=${w.number("lon", 0.0)}" +
        "&current=temperature_2m,weather_code,is_day&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
        "&timezone=auto&forecast_days=1&temperature_unit=${w.text("unit", "celsius")}"

@Composable
internal fun WeatherFace(w: ToolWidget, floating: Boolean, scale: Float) {
    val cs = MaterialTheme.colorScheme
    val url = if (w.config["lat"] == null) null else weatherUrl(w)
    val now = rememberFact(url, 30)?.optJSONObject("current")
    if (url == null || now == null) {
        val words = when { url == null -> "Choose a place"; Online.state != Online.State.ON -> "Offline"; WebFacts.failed[url] == true -> "Can't check yet"; else -> "Checking…" }
        LineFace(floating, scale, words, short = "") { FaceIcon(if (url == null) Icons.Rounded.Place else Icons.Rounded.WbSunny, scale, cs.onSurfaceVariant) }
        return
    }
    val (picture, words) = WidgetMath.weather(now.optInt("weather_code", -1), now.optInt("is_day", 1) == 1)
    val day = WebFacts.got[url]?.data?.optJSONObject("daily")
    fun first(key: String): Int? = day?.optJSONArray(key)?.optDouble(0)?.takeIf { !it.isNaN() }?.roundToInt()
    val place = w.text("place", "")
    val more = if (floating && w.flag("range", true)) listOfNotNull(
        first("temperature_2m_max")?.let { "↑$it°" }, first("temperature_2m_min")?.let { "↓$it°" }, first("precipitation_probability_max")?.let { "💧$it%" },
    ).joinToString(" ") else ""
    val degrees = now.optDouble("temperature_2m").takeIf { !it.isNaN() }?.roundToInt()?.let { "$it°" } ?: "–"
    LineFace(floating, scale, if (floating) "$degrees $words · $place" else "$degrees $words", more.ifEmpty { if (floating) null else place }, short = degrees) {
        Text(picture, fontSize = ((if (floating) 20f else 17f) * scale).sp, lineHeight = ((if (floating) 20f else 17f) * scale).sp)
    }
}

/** Asks for a town and finds where it is, letting them choose when several share the name. */
internal fun AppState.pickWeatherPlace(id: String) = ui.launch {
    val name = ui.prompt("Weather for", hint = "Town or city", ok = "Find", icon = Icons.Rounded.Search, blankOk = false)?.trim() ?: return@launch
    val answer = WebFacts.ask(this@pickWeatherPlace, "https://geocoding-api.open-meteo.com/v1/search?name=${URLEncoder.encode(name, "UTF-8")}&count=8&format=json")
        ?: return@launch ui.toast("Couldn't look that up. Check your connection and try again")
    val found = answer.optJSONArray("results")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty()
    if (found.isEmpty()) return@launch ui.toast("No place called $name")
    val at = if (found.size == 1) 0 else ui.pick("Which one?", Icons.Rounded.Place, found.mapIndexed { i, p ->
        val where = listOf(p.optString("admin1"), p.optString("country")).filter { it.isNotEmpty() }.joinToString(", ")
        Choice(i, p.optString("name"), where) { FlagBadge(p.optString("country_code").uppercase()) }
    }) ?: return@launch
    val p = found[at]
    changeToolWidget(id) { it.with("place", p.optString("name")).with("lat", p.optDouble("latitude", 0.0)).with("lon", p.optDouble("longitude", 0.0)) }
}

@Composable
internal fun RatesFace(w: ToolWidget, floating: Boolean, scale: Float) {
    val from = w.text("from", "USD")
    val to = w.text("to", "EUR")
    val url = if (from == to) null else "https://api.frankfurter.dev/v1/latest?base=$from&symbols=$to"
    val rate = if (url == null) 1.0 else rememberFact(url, 180)?.optJSONObject("rates")?.optDouble(to)?.takeIf { !it.isNaN() }
    val value = when {
        rate != null -> "${WidgetMath.rate(rate)} $to"
        Online.state != Online.State.ON -> "Offline"
        WebFacts.failed[url] == true -> "Can't check yet"
        else -> "Checking…"
    }
    val brief = rate?.let { WidgetMath.rate(it).let { r -> if (it >= 0.1 && it < 1000) String.format(Locale.US, "%.2f", it) else r } }
    LineFace(floating, scale, value, "1 $from", short = brief ?: "", shortBottom = to) { FaceIcon(Icons.Rounded.CurrencyExchange, scale) }
}

// ---- The phone ----

/** Adds up what the app's own proxy carries. Kept out of the settings file, so it isn't backed up to another phone. */
internal object DataMeter {
    var tally by mutableStateOf(DataTally())
        private set
    private var mark = 0L
    private var loaded = false

    fun tick(context: Context) {
        val sp = context.getSharedPreferences("data_meter", Context.MODE_PRIVATE)
        if (!loaded) {
            loaded = true
            tally = DataTally(sp.getString("day", "").orEmpty(), sp.getLong("today", 0), sp.getLong("month", 0))
        }
        val now = LocalProxy.carried.get()
        val day = LocalDate.now().toString()
        if (now == mark && day == tally.day) return
        tally = tally.add(now - mark, day)
        mark = now
        sp.edit().putString("day", tally.day).putLong("today", tally.today).putLong("month", tally.month).apply()
    }
}

@Composable
internal fun DataFace(w: ToolWidget, floating: Boolean, scale: Float) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(Unit) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) { DataMeter.tick(context); delay(3000) }
        }
    }
    val month = w.text("span", "today") == "month"
    val used = WidgetMath.size(if (month) DataMeter.tally.month else DataMeter.tally.today)
    LineFace(floating, scale, used, if (month) "This month" else "Today", least = 50, short = used.substringBefore(' '), shortBottom = used.substringAfter(' ')) {
        FaceIcon(Icons.Rounded.DataUsage, scale)
    }
}

@Composable
internal fun BatteryFace(w: ToolWidget, floating: Boolean, scale: Float) {
    val context = LocalContext.current
    var news by remember { mutableStateOf<Intent?>(null) }
    // Android tells about each change, so nothing has to keep looking.
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { news = i }
        }
        news = context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        onDispose { context.unregisterReceiver(receiver) }
    }
    val level = news?.let { it.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / it.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1) }
    val charging = (news?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
    val heat = news?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)?.takeIf { it > 0 && w.flag("heat", false) }
    val low = level != null && level <= 15 && !charging
    LineFace(
        floating, scale, level?.let { "$it%" } ?: "–",
        listOfNotNull("Plugged in".takeIf { charging }, heat?.let { "${(it / 10f).roundToInt()}°C" }).joinToString(" · "),
    ) {
        FaceIcon(
            if (charging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryFull, scale,
            if (low) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        )
    }
}

/** One look at the battery. */
internal class PowerReading(val milliamps: Int?, val volts: Float, val heat: Int, val plugged: Boolean)

/** What the battery gives or takes, asked only while a widget shows it. */
internal object PowerMeter {
    /** The last readings of each widget, for its graph. */
    val past = mutableStateMapOf<String, List<Float>>()
    const val KEEP = 30
    private var sense: PowerSense? = null

    suspend fun read(context: Context): PowerReading = withContext(Dispatchers.Default) {
        val news = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val plugged = (news?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        val raw = context.getSystemService(BatteryManager::class.java).getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val sp = context.getSharedPreferences("power_meter", Context.MODE_PRIVATE)
        val before = sense ?: PowerSense(sp.getBoolean("micro", false), sp.getBoolean("flipped", false))
        val now = if (raw == Long.MIN_VALUE || raw == Int.MIN_VALUE.toLong()) before else before.learn(raw, plugged)
        if (now != before) sp.edit().putBoolean("micro", now.micro).putBoolean("flipped", now.flipped).apply()
        sense = now
        // Nearly every phone gives thousandths of a volt; a few give whole volts.
        val volts = (news?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0).let { if (it > 100) it / 1000f else it.toFloat() }
        PowerReading(now.milliamps(raw), volts, news?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0, plugged)
    }
}

@Composable
internal fun PowerFace(w: ToolWidget, floating: Boolean, scale: Float) {
    val context = LocalContext.current.applicationContext
    val owner = LocalLifecycleOwner.current
    val cs = MaterialTheme.colorScheme
    var now by remember { mutableStateOf<PowerReading?>(null) }
    val every = (w.text("every", "3").toLongOrNull() ?: 3L).coerceIn(1, 60)
    LaunchedEffect(every, w.id) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val r = PowerMeter.read(context)
                now = r
                r.milliamps?.let { PowerMeter.past[w.id] = (PowerMeter.past[w.id].orEmpty() + it.toFloat()).takeLast(PowerMeter.KEEP) }
                delay(every * 1000)
            }
        }
    }
    val r = now
    val amps = r?.milliamps
    val watts = w.text("unit", "amps") == "watts"
    val top = if (amps == null) "–" else PowerSense.words(amps, r.volts, watts)
    val into = amps != null && amps > 0
    val bottom = listOfNotNull(
        when { !w.flag("words", true) || r == null -> null; amps == null -> "Not told"; into -> "Charging"; else -> "Using" },
        r?.volts?.takeIf { it > 0f && w.flag("volts", false) }?.let { String.format(Locale.US, "%.2f V", it) },
        r?.heat?.takeIf { it > 0 && w.flag("heat", false) }?.let { "${(it / 10f).roundToInt()}°C" },
    ).joinToString(" · ")
    Box {
        if (w.flag("graph", true) && !LocalFaceRoom.current.isFinite) PowerGraph(PowerMeter.past[w.id].orEmpty(), w.text("style", "fill"), cs.primary, Modifier.matchParentSize())
        LineFace(floating, scale, top, bottom, least = 58, short = top.substringBefore(' '), shortBottom = top.substringAfter(' ', "")) {
            FaceIcon(if (into) Icons.Rounded.BatteryChargingFull else Icons.Rounded.Bolt, scale)
        }
    }
}

/** How much was used or taken in lately, the newest on the right. */
@Composable
private fun PowerGraph(past: List<Float>, style: String, color: Color, modifier: Modifier) = androidx.compose.foundation.Canvas(modifier) {
    val values = past.map { kotlin.math.abs(it) }
    val top = (values.maxOrNull() ?: 0f).coerceAtLeast(100f)
    fun y(v: Float) = size.height * (1f - v / top * 0.8f)
    if (style == "bars") {
        val step = size.width / PowerMeter.KEEP
        val start = size.width - step * values.size
        values.forEachIndexed { i, v -> drawRect(color.copy(alpha = 0.24f), androidx.compose.ui.geometry.Offset(start + i * step, y(v)), androidx.compose.ui.geometry.Size(step * 0.7f, size.height - y(v))) }
        return@Canvas
    }
    if (values.size < 2) return@Canvas
    val step = size.width / (PowerMeter.KEEP - 1)
    val start = size.width - step * (values.size - 1)
    val line = androidx.compose.ui.graphics.Path()
    values.forEachIndexed { i, v -> if (i == 0) line.moveTo(start, y(v)) else line.lineTo(start + i * step, y(v)) }
    if (style == "fill") drawPath(androidx.compose.ui.graphics.Path().apply { addPath(line); lineTo(size.width, size.height); lineTo(start, size.height); close() }, color.copy(alpha = 0.16f))
    drawPath(line, color.copy(alpha = 0.55f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
}

// ---- Note ----

@Composable
internal fun NoteFace(w: ToolWidget, floating: Boolean, scale: Float) {
    val text = w.text("note", "").trim()
    if (!floating || text.isEmpty()) {
        LineFace(floating, scale, text.lineSequence().first().ifEmpty { "Write a note" }, short = "", cut = text.isNotEmpty()) { FaceIcon(Icons.AutoMirrored.Rounded.StickyNote2, scale) }
        return
    }
    val size = (12.5f * scale).sp
    Row(Modifier.padding(horizontal = (12 * scale).dp, vertical = (10 * scale).dp)) {
        FaceIcon(Icons.AutoMirrored.Rounded.StickyNote2, scale)
        Spacer(Modifier.width((8 * scale).dp))
        Text(text, Modifier.widthIn(max = 200.dp * scale), fontSize = size, lineHeight = size * 1.35f, maxLines = 8, overflow = TextOverflow.Ellipsis)
    }
}

internal fun AppState.editWidgetNote(id: String) = ui.launch {
    val before = toolWidgets.firstOrNull { it.id == id }?.text("note", "") ?: return@launch
    val text = ui.dialog<String> {
        var value by remember { mutableStateOf(before) }
        AskCard(Icons.AutoMirrored.Rounded.StickyNote2, "Quick note", yes = "Save", onYes = { close(value) }, onNo = { close(null) }) {
            OutlinedTextField(
                value, { value = it.take(4000) }, Modifier.fillMaxWidth(), minLines = 4, maxLines = 10,
                shape = RoundedCornerShape(18.dp), placeholder = { Text("Write anything") },
            )
        }
    } ?: return@launch
    changeToolWidget(id) { it.with("note", text) }
}
