package com.zr.securify.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.view.TextureView
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
    return null
}

/** Mute stays on while moving between videos, until switched off. */
private var sessionMuted = false

private const val DRAG_DISMISS = 1
private const val DRAG_SEEK = 2
private const val DRAG_VOLUME = 3
private const val DRAG_BRIGHTNESS = 4

private val speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
private val bar = Color(0xD91C1C22)
private val onBar = Color.White
private val mutedText = Color.White.copy(alpha = 0.7f)

fun formatTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

private fun uriOf(item: ViewerItem): Uri {
    val m = item.media ?: item.path ?: ""
    return if (m.startsWith("content:") || m.startsWith("file:")) Uri.parse(m) else Uri.fromFile(File(m))
}

/**
 * The video player, the same way zrGallery's works: pinch to zoom, swipe
 * across to seek, up or down on the right for volume and on the left for
 * brightness, down in the middle to close, double tap the sides to jump 10
 * seconds, a film strip timeline with a frame preview, mute, loop and speed.
 */
@Composable
fun VideoPlayer(
    item: ViewerItem,
    zoom: MediaZoomState,
    active: Boolean,
    chromeVisible: Boolean,
    onToggleChrome: () -> Unit,
    onLockChanged: (Boolean) -> Unit,
    onDismissDrag: (Float) -> Unit,
    onDismissEnd: (Float) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var player by remember { mutableStateOf<ExoPlayer?>(null) }
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    // Read only while drawing the timeline, so moving it every frame skips recomposition.
    val smooth = remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var loop by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    var muted by remember { mutableStateOf(sessionMuted) }
    var hint by remember { mutableStateOf<Pair<ImageVector, String>?>(null) }
    var hintId by remember { mutableLongStateOf(0L) }
    var lastHint by remember { mutableStateOf<Pair<ImageVector, String>?>(null) }
    var zoomed by remember { mutableStateOf(false) }
    var still by remember { mutableStateOf<ImageBitmap?>(null) }
    var scrub by remember { mutableStateOf<Float?>(null) }
    var stripAt by remember { mutableStateOf(Rect.Zero) }
    var rowAt by remember { mutableStateOf(Rect.Zero) }
    var menu by remember { mutableStateOf(false) }
    val activity = ctx.findActivity()
    val audio = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    fun showHint(icon: ImageVector, text: String) { hint = icon to text; lastHint = icon to text; hintId++ }
    LaunchedEffect(hintId) { if (hint != null) { delay(700); hint = null } }
    fun lock() = onLockChanged(zoomed || playing)

    LaunchedEffect(item.id) {
        still = decodeViewerItem(ctx, item, 1280)
    }
    LaunchedEffect(Unit) {
        if (player == null) {
            player = ExoPlayer.Builder(ctx).build().apply {
                setMediaItem(MediaItem.fromUri(uriOf(item)))
                repeatMode = Player.REPEAT_MODE_OFF
                volume = if (sessionMuted) 0f else 1f
                playWhenReady = false
                prepare()
            }
        }
    }
    // Plays once this page has settled on screen; pauses when another one does.
    LaunchedEffect(active, player) {
        val pl = player ?: return@LaunchedEffect
        if (active) {
            muted = sessionMuted
            pl.volume = if (muted) 0f else 1f
            if (pl.playbackState == Player.STATE_ENDED) pl.seekTo(0)
            pl.play()
        } else {
            pl.pause()
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            player?.release()
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } }
        }
    }
    val p = player
    val onScreen by rememberUpdatedState(active)
    DisposableEffect(p) {
        if (p == null) return@DisposableEffect onDispose {}
        val l = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
                if (isPlaying) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else if (onScreen) activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                lock()
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (p.duration > 0) duration = p.duration
            }
        }
        p.addListener(l)
        onDispose { p.removeListener(l) }
    }
    LaunchedEffect(p) {
        var lastText = 0L
        while (isActive && p != null) {
            if (p.isPlaying) withFrameNanos { } else delay(120)
            val now = p.currentPosition
            smooth.longValue = now
            if (p.duration > 0 && duration != p.duration) duration = p.duration
            val clock = android.os.SystemClock.uptimeMillis()
            if (clock - lastText >= 250 || !p.isPlaying) { position = now; lastText = clock }
        }
    }

    fun jump(sec: Int) {
        val pl = player ?: return
        pl.seekTo((pl.currentPosition + sec * 1000L).coerceIn(0L, duration.coerceAtLeast(0L)))
        showHint(if (sec > 0) Icons.Rounded.Forward10 else Icons.Rounded.Replay10, "${if (sec > 0) "+" else ""}${sec}s")
    }
    fun setMute(m: Boolean) {
        muted = m; sessionMuted = m; player?.volume = if (m) 0f else 1f
        showHint(if (m) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, if (m) "Muted" else "Sound on")
    }

    var seekTarget by remember { mutableLongStateOf(0L) }
    var level by remember { mutableFloatStateOf(0.5f) }
    val playingNow by rememberUpdatedState(playing)
    val handler = remember {
        object : DragHandler {
            override fun classify(start: Offset, horizontal: Boolean, size: Size): Int {
                if (player == null) return if (horizontal) 0 else DRAG_DISMISS
                // While paused, a swipe across goes to the next item; while playing it seeks.
                if (horizontal) return if (playingNow) DRAG_SEEK else 0
                val x = start.x / size.width
                return when {
                    x > 0.65f -> { level = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC); DRAG_VOLUME }
                    x < 0.35f -> { level = activity?.window?.attributes?.screenBrightness?.takeIf { it >= 0 } ?: 0.5f; DRAG_BRIGHTNESS }
                    else -> DRAG_DISMISS
                }
            }
            override fun drag(kind: Int, total: Offset, delta: Offset) {
                val h = zoom.size.height.coerceAtLeast(1f)
                val w = zoom.size.width.coerceAtLeast(1f)
                when (kind) {
                    DRAG_DISMISS -> onDismissDrag(total.y)
                    DRAG_SEEK -> {
                        val range = if (duration < 90_000) duration else 90_000L
                        val d = (total.x / w * range).toLong()
                        seekTarget = ((player?.currentPosition ?: 0L) + d).coerceIn(0L, duration.coerceAtLeast(0L))
                        showHint(if (d >= 0) Icons.Rounded.FastForward else Icons.Rounded.FastRewind, "${formatTime(seekTarget)} / ${formatTime(duration)}")
                    }
                    DRAG_VOLUME -> {
                        level = (level - delta.y / (h * 0.7f)).coerceIn(0f, 1f)
                        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        audio.setStreamVolume(AudioManager.STREAM_MUSIC, (level * max).roundToInt(), 0)
                        showHint(if (level == 0f) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, "${(level * 100).roundToInt()}%")
                    }
                    DRAG_BRIGHTNESS -> {
                        level = (level - delta.y / (h * 0.7f)).coerceIn(0.02f, 1f)
                        activity?.window?.let { win -> win.attributes = win.attributes.apply { screenBrightness = level } }
                        showHint(Icons.Rounded.Brightness6, "${(level * 100).roundToInt()}%")
                    }
                }
            }
            override fun end(kind: Int, velocityY: Float) {
                if (kind == DRAG_SEEK) player?.seekTo(seekTarget)
                if (kind == DRAG_DISMISS) onDismissEnd(velocityY)
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize()
                .zoomGestures(zoom, scope, handler) { zoomed = it; lock() }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { onToggleChrome() },
                        onDoubleTap = { at ->
                            val x = at.x / size.width
                            if (zoom.zoomed || x in 0.33f..0.67f) scope.launch { zoom.toggle(at, 2.2f); zoomed = zoom.zoomed; lock() }
                            else jump(if (x < 0.33f) -10 else 10)
                        },
                    )
                },
        ) {
            Box(Modifier.fillMaxSize().zoomLayer(zoom)) {
                still?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                if (p != null) VideoSurface(p, Modifier.fillMaxSize())
            }
        }
        AnimatedVisibility(
            hint != null,
            Modifier.align(Alignment.Center),
            enter = fadeIn(tween(160)) + scaleIn(spring(dampingRatio = 0.7f, stiffness = 700f), initialScale = 0.8f),
            exit = fadeOut(tween(220)) + scaleOut(tween(220), targetScale = 0.9f),
        ) {
            val (icon, text) = hint ?: lastHint ?: return@AnimatedVisibility
            Row(
                Modifier.clip(RoundedCornerShape(22.dp)).background(bar).padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, null, tint = onBar)
                Spacer(Modifier.width(10.dp))
                Text(text, color = onBar, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }
        AnimatedVisibility(
            chromeVisible && p != null,
            Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(), exit = fadeOut(),
        ) {
            Box(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(start = 12.dp, end = 12.dp, bottom = 18.dp)
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                        .onGloballyPositioned { rowAt = it.boundsInParent() }
                        .clip(RoundedCornerShape(24.dp))
                        .background(bar)
                        .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(24.dp))
                        .padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton({
                        val pl = player ?: return@IconButton
                        if (pl.isPlaying) pl.pause() else { if (pl.playbackState == Player.STATE_ENDED) pl.seekTo(0); pl.play() }
                    }, Modifier.size(42.dp)) {
                        Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Play", tint = onBar)
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(formatTime(position), color = onBar, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp))
                    FilmScrubber(
                        item, { smooth.longValue }, duration,
                        Modifier.weight(1f).height(40.dp).onGloballyPositioned { stripAt = it.boundsInParent() },
                        onScrub = { scrub = it },
                    ) { player?.seekTo(it) }
                    Spacer(Modifier.width(8.dp))
                    Text(formatTime(duration), color = mutedText, fontSize = 12.sp)
                    Spacer(Modifier.width(2.dp))
                    IconButton({ setMute(!muted) }, Modifier.size(40.dp)) {
                        Icon(if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, if (muted) "Sound on" else "Mute", tint = onBar)
                    }
                    Box {
                        IconButton({ menu = true }, Modifier.size(40.dp)) { Icon(Icons.Rounded.MoreHoriz, "More", tint = onBar) }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(
                                { Text(if (loop) "Loop is on" else "Loop") },
                                {
                                    menu = false
                                    loop = !loop
                                    player?.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                                    showHint(if (loop) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, if (loop) "Loop on" else "Loop off")
                                },
                                leadingIcon = { Icon(if (loop) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, null) },
                            )
                            for (sp in speeds) {
                                val label = "${sp}x".replace(".0x", "x")
                                DropdownMenuItem(
                                    { Text(if (sp == speed) "Speed $label (now)" else "Speed $label") },
                                    {
                                        menu = false
                                        speed = sp
                                        player?.playbackParameters = PlaybackParameters(sp)
                                        showHint(Icons.Rounded.Speed, label)
                                    },
                                    leadingIcon = { Icon(Icons.Rounded.Speed, null) },
                                )
                            }
                        }
                    }
                }
                // A frame from the spot under your finger, above the timeline while you scrub.
                val f = scrub
                if (f != null && stripAt.width > 0f) {
                    ScrubPreview(
                        item, (f * duration).toLong(), Modifier.align(Alignment.TopStart),
                        centerX = rowAt.left + with(LocalDensity.current) { 6.dp.toPx() } + stripAt.left + stripAt.width * f,
                        bottomY = rowAt.top,
                    )
                }
            }
        }
    }
}

/** The video picture, sized to its own shape inside the box. */
@Composable
private fun VideoSurface(player: Player, modifier: Modifier = Modifier) {
    var video by remember(player) { mutableStateOf(player.videoSize) }
    var drawn by remember(player) { mutableStateOf(false) }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) { video = videoSize }
            override fun onRenderedFirstFrame() { drawn = true }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }
    BoxWithConstraints(modifier.clipToBounds(), contentAlignment = Alignment.Center) {
        val vw = video.width * video.pixelWidthHeightRatio
        val vh = video.height.toFloat()
        val bw = constraints.maxWidth.toFloat()
        val bh = constraints.maxHeight.toFloat()
        val ratio = if (vw > 0 && vh > 0) vw / vh else bw / bh.coerceAtLeast(1f)
        val boxRatio = bw / bh.coerceAtLeast(1f)
        val (w, h) = if (ratio > boxRatio) bw to bw / ratio else bh * ratio to bh
        val d = LocalDensity.current
        AndroidView(
            factory = { c -> TextureView(c).also { player.setVideoTextureView(it) } },
            update = { player.setVideoTextureView(it) },
            onRelease = { player.clearVideoTextureView(it) },
            // Never fully clear, so the surface is still made and drawn.
            modifier = with(d) { Modifier.requiredSize(w.toDp(), h.toDp()) }.graphicsLayer { alpha = if (drawn) 1f else 0.02f },
        )
    }
}

/** Frames of the last few videos, so the strip doesn't load again each time it shows. */
private val filmCache = object : LinkedHashMap<String, androidx.compose.runtime.snapshots.SnapshotStateList<ImageBitmap?>>(4, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, androidx.compose.runtime.snapshots.SnapshotStateList<ImageBitmap?>>?) = size > 3
}

private fun retrieverFor(ctx: Context, item: ViewerItem): MediaMetadataRetriever {
    val r = MediaMetadataRetriever()
    val m = item.media ?: item.path ?: ""
    if (m.startsWith("content:")) r.setDataSource(ctx, Uri.parse(m)) else r.setDataSource(m)
    return r
}

/** A slim strip of the video's frames that works as its timeline. Drag or tap to scrub. */
@Composable
private fun FilmScrubber(
    item: ViewerItem,
    position: () -> Long,
    duration: Long,
    modifier: Modifier = Modifier,
    onScrub: (Float?) -> Unit,
    onSeek: (Long) -> Unit,
) {
    val ctx = LocalContext.current
    val frames = remember(item.id) {
        filmCache.getOrPut(item.id) { mutableStateListOf<ImageBitmap?>().apply { repeat(10) { add(null) } } }
    }
    LaunchedEffect(item.id) {
        if (frames.none { it == null }) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            try {
                val r = retrieverFor(ctx, item)
                val total = (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L).coerceAtLeast(1)
                for (i in 0 until 10) {
                    if (frames[i] != null) continue
                    val t = total * (2 * i + 1) / 20
                    val b = r.getScaledFrameAtTime(t * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 160, 160)
                    if (b != null) withContext(Dispatchers.Main) { frames[i] = b.asImageBitmap() }
                }
                r.release()
            } catch (_: Exception) {}
        }
    }
    var scrub by remember { mutableStateOf<Float?>(null) }
    val accent = MaterialTheme.colorScheme.primary
    BoxWithConstraints(
        modifier.clip(RoundedCornerShape(10.dp))
            .pointerInput(duration) {
                detectTapGestures { onSeek((it.x / size.width * duration).toLong().coerceIn(0, duration.coerceAtLeast(0))) }
            }
            .pointerInput(duration) {
                detectHorizontalDragGestures(
                    onDragStart = { scrub = (it.x / size.width).coerceIn(0f, 1f); onScrub(scrub) },
                    onDragEnd = { scrub = null; onScrub(null) },
                    onDragCancel = { scrub = null; onScrub(null) },
                ) { c, _ ->
                    c.consume()
                    val f = (c.position.x / size.width).coerceIn(0f, 1f)
                    scrub = f
                    onScrub(f)
                    onSeek((f * duration).toLong())
                }
            },
    ) {
        Row(Modifier.fillMaxSize()) {
            frames.forEach { f ->
                Box(Modifier.weight(1f).fillMaxHeight().background(Color(0x33FFFFFF))) {
                    if (f != null) Image(f, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
            }
        }
        fun frac() = (scrub ?: if (duration > 0) position().toFloat() / duration else 0f).coerceIn(0f, 1f)
        val tint = accent.copy(alpha = 0.28f)
        Box(Modifier.fillMaxSize().drawBehind { drawRect(tint, size = size.copy(width = size.width * frac())) })
        Box(
            Modifier.offset { IntOffset((constraints.maxWidth * frac()).roundToInt() - 2.dp.roundToPx(), 0) }.width(4.dp).fillMaxHeight()
                .background(Color.White, RoundedCornerShape(2.dp)),
        )
    }
}

/** A bigger frame and the time, floating above the timeline where your finger is. */
@Composable
private fun ScrubPreview(item: ViewerItem, at: Long, modifier: Modifier, centerX: Float, bottomY: Float) {
    val ctx = LocalContext.current
    var frame by remember(item.id) { mutableStateOf<ImageBitmap?>(null) }
    val retriever = remember(item.id) { runCatching { retrieverFor(ctx, item) }.getOrNull() }
    DisposableEffect(retriever) { onDispose { runCatching { retriever?.release() } } }
    // Each step of about a third of a second gets its own frame; a newer one replaces an older one still loading.
    val step = at / 333
    LaunchedEffect(step) {
        delay(30)
        val r = retriever ?: return@LaunchedEffect
        val b = withContext(Dispatchers.IO) {
            runCatching { r.getScaledFrameAtTime(at * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 320, 320) }.getOrNull()
        }
        if (b != null) frame = b.asImageBitmap()
    }
    val d = LocalDensity.current
    val w = with(d) { 168.dp.toPx() }
    val h = with(d) { 132.dp.toPx() }
    Column(
        modifier
            .offset { IntOffset((centerX - w / 2).roundToInt().coerceAtLeast(8), (bottomY - h).roundToInt()) }
            .width(168.dp),
    ) {
        Box(
            Modifier.fillMaxWidth().height(94.dp).clip(RoundedCornerShape(14.dp)).background(Color.Black)
                .border(1.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            frame?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            formatTime(at), Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(8.dp)).background(bar)
                .padding(horizontal = 8.dp, vertical = 2.dp),
            color = onBar, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
        )
    }
}
