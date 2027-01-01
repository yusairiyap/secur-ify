package com.zr.securify.ui

import android.media.MediaMetadataRetriever
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.zr.securify.core.LocalBaseTheme
import com.zr.securify.core.backOf
import com.zr.securify.data.FolderBack
import com.zr.securify.data.ThemeArea
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.pow

/** How big a video shows, turned the way it's meant to be seen, and how long it is in milliseconds. */
internal class VideoShape(val width: Int, val height: Int, val length: Long)

@Composable
internal fun rememberVideoShape(path: String): VideoShape? {
    val shape by produceState<VideoShape?>(null, path) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val r = MediaMetadataRetriever()
                try {
                    r.setDataSource(path)
                    fun num(key: Int) = r.extractMetadata(key)?.toLongOrNull() ?: 0L
                    val w = num(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toInt()
                    val h = num(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).toInt()
                    val turned = num(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 != 0L
                    VideoShape(if (turned) h else w, if (turned) w else h, num(MediaMetadataRetriever.METADATA_KEY_DURATION)).takeIf { w > 0 && h > 0 }
                } finally { r.release() }
            }.getOrNull()
        }
    }
    return shape
}

/** The picture or video behind a folder's files, as [back] frames it, with the panel's own colour over it. */
@Composable
internal fun FolderBackdrop(back: FolderBack, playing: Boolean, modifier: Modifier = Modifier) {
    val over = LocalBaseTheme.current.backOf(ThemeArea.DOWNLOADS)
    if (!back.video) {
        val image = rememberThemeImage(back.src) ?: return
        Box(modifier.drawBehind { drawFramed(image, back.framing); drawRect(over, alpha = back.fade) })
        return
    }
    val shape = rememberVideoShape(back.src) ?: return
    BoxWithConstraints(modifier.clipToBounds().drawWithContent { drawContent(); drawRect(over, alpha = back.fade) }, contentAlignment = Alignment.Center) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        if (w <= 0f || h <= 0f) return@BoxWithConstraints
        // Laid out as big as it has to be to fill the pane, then zoomed and moved while it's drawn.
        val plain = frameOf(shape.width, shape.height, w, h, back.framing.copy(scale = 1f, x = 0f, y = 0f))
        val set = frameOf(shape.width, shape.height, w, h, back.framing)
        val size = with(LocalDensity.current) { plain.width.toDp() to plain.height.toDp() }
        VideoLoop(
            back.src, back.from, back.to, playing,
            Modifier.requiredSize(size.first, size.second).graphicsLayer { scaleX = back.scale; scaleY = back.scale; translationX = set.slackX * back.x; translationY = set.slackY * back.y },
        )
    }
}

/**
 * The background of the folder that's open in a pane. It fades in once the pane has arrived there: on the
 * way the pages are solid, and it would jump out from under them.
 */
@Composable
internal fun PaneBackdrop(at: String, back: FolderBack?, framing: Boolean, playing: Boolean, modifier: Modifier = Modifier) {
    if (back == null) return
    androidx.compose.runtime.key(at) {
        val seen = remember { Animatable(if (framing) 1f else 0f) }
        LaunchedEffect(Unit) { if (seen.value < 1f) { delay(280); seen.animateTo(1f, tween(260)) } }
        FolderBackdrop(back, playing, modifier.graphicsLayer { alpha = seen.value })
    }
}

/**
 * Framing a folder's background right where it shows, over its own files: what you see is how it will be, at the
 * pane's real size. Drag to move it, pinch or turn the wheel to zoom.
 */
@Composable
internal fun FrameBack(back: FolderBack, low: Boolean, onChange: (FolderBack) -> Unit, onOther: () -> Unit, onCancel: () -> Unit, onSave: () -> Unit) {
    val now by rememberUpdatedState(back)
    val change by rememberUpdatedState(onChange)
    val cs = MaterialTheme.colorScheme
    val video = if (back.video) rememberVideoShape(back.src) else null
    val picture = if (back.video) null else rememberThemeImage(back.src)
    val size by rememberUpdatedState(video?.let { it.width to it.height } ?: picture?.let { it.width to it.height })
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val (iw, ih) = size ?: return@detectTransformGestures
                    change(now.framed(now.framing.nudged(zoom, pan.x, pan.y, iw, ih, this.size.width.toFloat(), this.size.height.toFloat())))
                }
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent()
                        val turn = e.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                        val (iw, ih) = size ?: (0 to 0)
                        if (e.type == PointerEventType.Scroll && turn != 0f && iw > 0) {
                            e.changes.forEach { it.consume() }
                            change(now.framed(now.framing.nudged(1.1f.pow(-turn), 0f, 0f, iw, ih, this.size.width.toFloat(), this.size.height.toFloat())))
                        }
                    }
                }
            },
    ) {
        Surface(
            // What's done on the card is for the card, not for the picture under it.
            Modifier.align(Alignment.BottomCenter).padding(if (low) 8.dp else 12.dp).widthIn(max = 460.dp).fillMaxWidth().heightIn(max = maxHeight * 0.62f).pointerInput(Unit) { detectTransformGestures { _, _, _, _ -> } },
            shape = RoundedCornerShape(24.dp), color = cs.surfaceContainerHigh, shadowElevation = 8.dp,
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 12.dp)) {
                Text("Drag to move it, pinch or scroll to zoom", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                Line("Fade", "${(back.fade * 100).toInt()}%") { Slider(back.fade, { onChange(back.copy(fade = it)) }, Modifier.semantics { contentDescription = "Fade" }, valueRange = 0f..FolderBack.MOST_FADE) }
                if (back.video) {
                    // The video starts over at each change, so it waits until the thumb rests.
                    var part by remember(back.src) { mutableStateOf(back.from..back.to) }
                    LaunchedEffect(part) { if (part != now.from..now.to) { delay(220); change(now.copy(from = part.start, to = part.endInclusive)) } }
                    val long = video?.length ?: 0L
                    Line("Loop", if (long > 0) "${clock(long * part.start)} to ${clock(long * part.endInclusive)}" else "") {
                        // At least half a second, or there would be nothing to see.
                        val least = if (long > 0) (500f / long).coerceIn(0.02f, 1f) else 0.02f
                        RangeSlider(part, { r -> if (r.endInclusive - r.start >= least) part = r }, Modifier.semantics { contentDescription = "The part that loops" })
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onOther) { Text("Choose another") }
                    Spacer(Modifier.weight(1f))
                    TextButton(onCancel) { Text("Cancel") }
                    Button(onSave) { Text("Save") }
                }
            }
        }
    }
}

@Composable
private fun Line(name: String, value: String, control: @Composable () -> Unit) {
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth()) {
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
        Text(value, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.primary)
    }
    control()
}

/** Milliseconds as 1:05, or 0:07.5 while it's short enough for that to matter. */
internal fun clock(ms: Float): String {
    val tenths = (ms / 100).toLong().coerceAtLeast(0)
    val s = tenths / 10
    val h = s / 3600
    val rest = "%02d".format(s % 60) + if (s < 60) ".${tenths % 10}" else ""
    return if (h > 0) "$h:%02d:$rest".format(s / 60 % 60) else "${s / 60}:$rest"
}

/** Something that can go behind the home page or a folder: a file, by its content address and path, or what [load] brings. */
internal class BackSource(val name: String, val video: Boolean, val uri: android.net.Uri?, val path: String?, val size: Long, val load: (suspend () -> ByteArray?)? = null)

/** A video bigger than this isn't copied: it stays where it is, and is gone as a background when it's deleted there. */
private const val BIG_VIDEO = 150L * 1024 * 1024

/** The app's own copy of it, or null when it can't be read. */
private suspend fun AppState.keepBack(from: BackSource, stem: String, longest: Int): String? {
    if (from.video && from.size > BIG_VIDEO && from.path != null) return from.path
    val end = from.name.substringAfterLast('.', "").lowercase().takeIf { MediaSources.isVideo("x.$it") } ?: "mp4"
    from.uri?.let { return photos.keep(it, stem, longest, from.video, end) }
    val bytes = from.load?.invoke() ?: return null
    return withContext(Dispatchers.IO) {
        val temp = File(activity.cacheDir, "$stem.tmp")
        try { temp.writeBytes(bytes); photos.keep(android.net.Uri.fromFile(temp), stem, longest, from.video, end) } finally { temp.delete() }
    }
}

/** Only what the app copied for itself is ever deleted, never the person's own file. */
private fun AppState.dropCopy(path: String) {
    val f = File(path)
    if (f.parentFile == com.zr.securify.core.Profiles.dir(activity) && f.name.startsWith("folder_bg")) runCatching { f.delete() }
}

/** Puts [back] behind the folder at [at], or takes its background away. Copies nothing needs any more go too. */
internal fun AppState.setFolderBack(at: String, back: FolderBack?) {
    val old = settings.folderBacks[at]
    settings.update { folderBacks = if (back == null) folderBacks - at else folderBacks + (at to back) }
    if (old != null && settings.folderBacks.values.none { it.src == old.src }) dropCopy(old.src)
}

/** After a folder was moved or deleted. */
internal fun AppState.folderBacksMoved(from: String, to: String?) {
    val was = settings.folderBacks
    val now = FolderBack.moved(was, from, to)
    if (now == was) return
    settings.update { folderBacks = now }
    for (gone in was.values.map { it.src } - now.values.map { it.src }.toSet()) dropCopy(gone)
}

/** What a folder's background would be with this file, not saved yet. */
internal suspend fun AppState.folderBackOf(from: BackSource): FolderBack? = keepBack(from, "folder_bg_${System.currentTimeMillis()}", 2560)?.let { FolderBack(it, from.video) }

/** A photo or video picked for a folder, not saved yet. */
internal suspend fun AppState.pickFolderBack(): FolderBack? = photos.pickOneAndKeep("folder_bg", 2560)?.let { FolderBack(it, !it.endsWith(".jpg")) }

/** Lets go of a copy made by the two above that wasn't wanted after all. */
internal fun AppState.forgetFolderBack(back: FolderBack) { if (settings.folderBacks.values.none { it.src == back.src }) dropCopy(back.src) }

/** Makes a picture, or a silent looping video, the background of the home page. */
internal suspend fun AppState.setHomeBack(from: BackSource) {
    val path = keepBack(from, "home_bg_${System.currentTimeMillis()}", 2560)
    if (path == null) { ui.notify("Couldn't read this ${if (from.video) "video" else "picture"}", tone = NoticeTone.BAD); return }
    val s = settings
    val photo = s.homeBackground
    val slides = s.homeBgSlides
    val sliding = s.homeBgSlidesOn
    val frame = Triple(s.homeBgScale, s.homeBgX, s.homeBgY)
    s.update {
        homeBgSlidesOn = from.video
        if (from.video) homeBgSlides = SlideConfig(src = listOf(path), every = 0, shuffle = false, perTab = false).toJson()
        else { homeBackground = path; homeBgScale = 1.0; homeBgX = 0.0; homeBgY = 0.0 }
    }
    fun mine(p: String) = File(p).let { it.parentFile == com.zr.securify.core.Profiles.dir(activity) && it.name.startsWith("home_bg") }
    var back = false
    ui.notify("Set as home background", Icons.Outlined.PhotoLibrary, tone = NoticeTone.GOOD, actions = buildList {
        if (from.video) add("Adjust" to { showBackgroundSlides() })
        add("Undo" to {
            back = true
            s.update { homeBackground = photo; homeBgSlides = slides; homeBgSlidesOn = sliding; homeBgScale = frame.first; homeBgX = frame.second; homeBgY = frame.third }
            if (mine(path)) runCatching { File(path).delete() }
        })
    })
    // The photo it replaced is kept for as long as it can be brought back.
    if (!from.video && photo != null && photo != path) ui.launch { delay(8000); if (!back && s.homeBackground != photo && mine(photo)) runCatching { File(photo).delete() } }
}
