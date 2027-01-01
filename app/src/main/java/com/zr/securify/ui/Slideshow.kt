package com.zr.securify.ui

import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.provider.DocumentsContract
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import com.zr.securify.data.AreaStyle
import kotlin.math.roundToInt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.zr.securify.core.orNewer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * What a slideshow shows and how: photos and videos kept in the app, and
 * folders on the phone ("tree:" addresses), changing every [every] seconds
 * (0: never on its own), in order or shuffled. [zoom], [ox] and [oy] frame
 * every picture the same way; videos play only the part from [segA] to [segB]
 * (shares of each video's length), over and over, without sound.
 */
data class SlideConfig(
    val src: List<String> = emptyList(),
    val every: Int = 8,
    val shuffle: Boolean = true,
    val zoom: Float = 1f,
    val ox: Float = 0f,
    val oy: Float = 0f,
    val segA: Float = 0f,
    val segB: Float = 1f,
    /** Backgrounds only: each new tab starts on a different picture. */
    val perTab: Boolean = true,
    /** Turns every picture and video by this many degrees (0, 90, 180 or 270). */
    val rotate: Int = 0,
    /** Extra turns for single sources (a picture, a video or a whole folder), by source. */
    val turns: Map<String, Int> = emptyMap(),
    /** Backgrounds only: the one picture kept on every new tab, or null to keep changing. */
    val pin: String? = null,
) {
    /** How far a source is turned, all told. */
    fun turnOf(src: String): Int = ((rotate + (turns[src] ?: 0)) % 360 + 360) % 360

    /** The same, turned a quarter more: one source, or all of them when [src] is null. */
    fun turned(src: String?): SlideConfig =
        if (src == null) copy(rotate = (rotate + 90) % 360)
        else copy(turns = (turns + (src to ((turns[src] ?: 0) + 90) % 360)).filterValues { it != 0 })

    fun toJson(): String = JSONObject()
        .put("src", JSONArray(src)).put("every", every).put("shuffle", shuffle)
        .put("zoom", zoom.toDouble()).put("ox", ox.toDouble()).put("oy", oy.toDouble())
        .put("segA", segA.toDouble()).put("segB", segB.toDouble()).put("perTab", perTab)
        .put("rotate", rotate).put("turns", JSONObject(turns as Map<*, *>))
        .apply { if (pin != null) put("pin", pin) }
        .toString()

    companion object {
        fun parse(raw: String?): SlideConfig = runCatching {
            if (raw.isNullOrBlank()) return SlideConfig()
            val o = JSONObject(raw)
            val a = o.optJSONArray("src") ?: JSONArray()
            SlideConfig(
                (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() },
                o.optInt("every", 8).coerceIn(0, 3600), o.optBoolean("shuffle", true),
                o.optDouble("zoom", 1.0).toFloat().coerceIn(1f, 5f),
                o.optDouble("ox", 0.0).toFloat(), o.optDouble("oy", 0.0).toFloat(),
                o.optDouble("segA", 0.0).toFloat().coerceIn(0f, 1f), o.optDouble("segB", 1.0).toFloat().coerceIn(0f, 1f),
                o.optBoolean("perTab", true),
                (o.optInt("rotate", 0) / 90 * 90).mod(360),
                o.optJSONObject("turns")?.let { t -> t.keys().asSequence().associateWith { (t.optInt(it) / 90 * 90).mod(360) }.filterValues { it != 0 } } ?: emptyMap(),
                o.optString("pin", "").ifEmpty { null },
            )
        }.getOrDefault(SlideConfig())
    }
}

/** Turns picked sources into the pictures and videos to show. */
object MediaSources {
    private val videoExt = setOf("mp4", "webm", "mkv", "3gp", "mov", "m4v")
    private val imageExt = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif")
    private val cache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, List<String>>>()

    /** A source's pictures and videos as last listed, without looking again; null for a folder not listed yet. */
    fun known(s: String): List<String>? = if (!isFolder(s)) listOf(s) else cache[s]?.second

    fun isVideo(ref: String): Boolean = ref.startsWith("video:") || ref.substringAfterLast('.', "").lowercase() in videoExt

    /** A plain file or content address, without the "video:" or "image:" mark folders' items carry. */
    fun address(ref: String): String = ref.removePrefix("video:").removePrefix("image:")

    fun isFolder(src: String) = src.startsWith("tree:")

    /** Every picture and video, folders opened (and the folders inside them, one level down). */
    suspend fun expand(context: android.content.Context, src: List<String>): List<String> = withContext(Dispatchers.IO) {
        src.flatMap { s ->
            if (!isFolder(s)) return@flatMap if (File(s).exists()) listOf(s) else emptyList()
            cache[s]?.takeIf { System.currentTimeMillis() - it.first < 5 * 60_000 }?.let { return@flatMap it.second }
            val found = runCatching { listTree(context, Uri.parse(s.removePrefix("tree:"))) }.getOrDefault(emptyList())
            cache[s] = System.currentTimeMillis() to found
            found
        }
    }

    private fun listTree(context: android.content.Context, tree: Uri): List<String> {
        val out = ArrayList<String>()
        fun walk(docId: String, depth: Int) {
            val kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
            context.contentResolver.query(
                kids,
                arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null, null, null,
            )?.use { c ->
                while (c.moveToNext() && out.size < 500) {
                    val id = c.getString(0) ?: continue
                    val mime = c.getString(1).orEmpty()
                    val name = c.getString(2).orEmpty().lowercase()
                    val uri = DocumentsContract.buildDocumentUriUsingTree(tree, id).toString()
                    when {
                        mime == DocumentsContract.Document.MIME_TYPE_DIR -> if (depth < 1) walk(id, depth + 1)
                        mime.startsWith("video/") || name.substringAfterLast('.', "") in videoExt -> out += "video:$uri"
                        mime.startsWith("image/") || name.substringAfterLast('.', "") in imageExt -> out += "image:$uri"
                    }
                }
            }
        }
        walk(DocumentsContract.getTreeDocumentId(tree), 0)
        return out.sorted()
    }

    /** A folder's name for the list of sources. */
    fun folderName(context: android.content.Context, src: String): String = runCatching {
        val tree = Uri.parse(src.removePrefix("tree:"))
        val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        context.contentResolver.query(doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: "Folder"
}

/** A picture from a file or a content address, no wider than [maxWidth]. */
@Composable
fun rememberSlideImage(ref: String, maxWidth: Int): ImageBitmap? {
    val context = LocalContext.current
    val key = ImageMemo.key(ref, maxWidth)
    val img by produceState(ImageMemo.get(key), ref, maxWidth) {
        ImageMemo.get(key)?.let { value = it; return@produceState }
        value = withContext(Dispatchers.IO) { decodeSlide(context, ref, maxWidth) }
    }
    return img
}

/** Decodes a slideshow picture the right way up and keeps it in [ImageMemo]. */
fun decodeSlide(context: android.content.Context, ref: String, maxWidth: Int): ImageBitmap? {
    val key = ImageMemo.key(ref, maxWidth)
    ImageMemo.get(key)?.let { return it }
    return run {
        run {
            runCatching {
                val a = MediaSources.address(ref)
                fun open() = if (a.startsWith("content:")) context.contentResolver.openInputStream(Uri.parse(a)) else File(a).inputStream()
                val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                open()?.use { BitmapFactory.decodeStream(it, null, b) }
                var sample = 1
                while (b.outWidth / (sample * 2) >= maxWidth.coerceAtLeast(64)) sample *= 2
                com.zr.securify.core.Upright.decode({ open() }) {
                    open()?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
                }.orNewer({ open()?.use { it.readBytes() } }, maxWidth.coerceAtLeast(64) * 2)?.asImageBitmap()
            }.getOrNull()?.also { ImageMemo.put(key, it) }
        }
    }
}

/**
 * Plays [config]: each picture or video fades into the next. [seed] picks
 * where it starts, so two tabs with different seeds start on different pictures.
 * [playing] false holds the current one (a video stays on its first frame).
 */
@Composable
fun SlideShow(
    config: SlideConfig, modifier: Modifier = Modifier, seed: Any? = null, maxWidth: Int = 1440, playing: Boolean = true, fade: Int = 900,
    onShow: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    // Each picture or video with the source it came from, so a turned folder turns all of it.
    // Starts from what's already known, so a new tab shows its picture without a blank moment.
    val known = remember(config.src) { config.src.flatMap { s -> MediaSources.known(s).orEmpty().map { it to s } } }
    var loaded by remember(config.src) { mutableStateOf(false) }
    val all by produceState(known, config.src) {
        value = config.src.flatMap { s -> MediaSources.expand(context, listOf(s)).map { it to s } }
        loaded = true
    }
    // A pinned picture stays put on every tab.
    val items = all.firstOrNull { it.first == config.pin }?.let { listOf(it) } ?: all
    if (items.isEmpty()) {
        if (!loaded) { Box(modifier); return }
        Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.PhotoLibrary, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val order = remember(items, config.shuffle, seed) {
        if (config.shuffle) items.shuffled(java.util.Random((seed?.hashCode() ?: 0).toLong() xor items.hashCode().toLong())) else items
    }
    var index by remember(order) { mutableIntStateOf(if (seed != null && !config.shuffle) (seed.hashCode() and 0x7fffffff) % order.size else 0) }
    LaunchedEffect(order, config.every, playing) {
        if (config.every <= 0 || order.size < 2 || !playing) return@LaunchedEffect
        while (true) {
            delay(config.every * 1000L)
            index = (index + 1) % order.size
        }
    }
    val showing = order.getOrNull(index) ?: order.first()
    val shown by rememberUpdatedState(onShow)
    LaunchedEffect(showing.first) { shown?.invoke(showing.first) }
    // The next picture is read ahead, so it's ready when its turn comes.
    LaunchedEffect(index, order) {
        val next = order.getOrNull((index + 1) % order.size)?.first ?: return@LaunchedEffect
        if (!MediaSources.isVideo(next)) withContext(Dispatchers.IO) { decodeSlide(context, next, maxWidth) }
    }
    Box(modifier.clipToBounds()) {
        Crossfade(showing, Modifier.fillMaxSize(), animationSpec = tween(fade), label = "slide") { (ref, from) ->
            val turn = config.turnOf(from)
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    scaleX = config.zoom; scaleY = config.zoom
                    translationX = config.ox * size.width; translationY = config.oy * size.height
                },
            ) {
                if (MediaSources.isVideo(ref)) VideoLoop(ref, config.segA, config.segB, playing, Modifier.fillMaxSize().turned(turn))
                else {
                    val img = rememberSlideImage(ref, maxWidth)
                    // Fades in when it has to load; one already in memory shows at once.
                    Crossfade(img, Modifier.fillMaxSize(), animationSpec = tween(350), label = "slideLoad") { pic ->
                        if (pic != null) Image(pic, null, Modifier.fillMaxSize().turned(turn), contentScale = ContentScale.Crop)
                    }
                }
            }
        }
    }
}

/**
 * Turns content by [degrees] and still fills the box: for a quarter turn it's
 * laid out tall where the box is wide (and the other way), then turned.
 */
fun Modifier.turned(degrees: Int): Modifier {
    val d = ((degrees % 360) + 360) % 360
    if (d == 0) return this
    if (d == 180) return graphicsLayer { rotationZ = 180f }
    return this
        .layout { m, c ->
            if (!c.hasBoundedWidth || !c.hasBoundedHeight) {
                val p = m.measure(c)
                return@layout layout(p.width, p.height) { p.place(0, 0) }
            }
            val w = c.maxWidth
            val h = c.maxHeight
            val p = m.measure(Constraints.fixed(h, w))
            layout(w, h) { p.place((w - h) / 2, (h - w) / 2) }
        }
        .graphicsLayer { rotationZ = d.toFloat() }
}

/**
 * A silent video playing [segA]..[segB] of its length over and over, filling its box as [style] frames it. Framing
 * and [alpha] are left to the video's own view: layers of Compose stacked around a view that's redrawn for every
 * frame and then goes away have brought Android's drawing down. The view stays when [ref] changes, for the same reason.
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoLoop(ref: String, segA: Float, segB: Float, playing: Boolean, modifier: Modifier, style: AreaStyle = AreaStyle(), alpha: () -> Float = { 1f }) {
    val context = LocalContext.current
    val address = MediaSources.address(ref)
    val whole = segA <= 0f && segB >= 1f
    // Nothing until it's known, so it isn't started twice. All of it needs no length.
    val length by produceState<Long?>(null, address, whole) {
        value = null
        value = if (whole) 0L else withContext(Dispatchers.IO) {
            runCatching {
                val r = android.media.MediaMetadataRetriever()
                try {
                    if (address.startsWith("content:")) r.setDataSource(context, Uri.parse(address)) else r.setDataSource(address)
                    r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                } finally { r.release() }
            }.getOrDefault(0L)
        }
    }
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
        }
    }
    LaunchedEffect(player, address, length, segA, segB) {
        val length = length ?: return@LaunchedEffect
        val uri = if (address.startsWith("content:")) Uri.parse(address) else Uri.fromFile(File(address))
        val b = MediaItem.Builder().setUri(uri)
        if (length > 0 && (segA > 0f || segB < 1f)) {
            val a = (length * segA.coerceIn(0f, 1f)).toLong()
            val e = (length * segB.coerceIn(0f, 1f)).toLong().coerceAtLeast(a + 500)
            b.setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs(a).setEndPositionMs(e).build())
        }
        player.setMediaItem(b.build())
        player.prepare()
    }
    val play by rememberUpdatedState(playing)
    LaunchedEffect(playing) { player.playWhenReady = playing }
    // Stops while the app is in the background, to save battery.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, player) {
        val o = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_STOP -> player.playWhenReady = false
                Lifecycle.Event.ON_START -> player.playWhenReady = play
                else -> {}
            }
        }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o); player.release() }
    }
    val framed by rememberUpdatedState(style)
    AndroidView(
        factory = { c ->
            TextureView(c).also { tv ->
                player.setVideoTextureView(tv)
                player.addListener(object : Player.Listener {
                    override fun onVideoSizeChanged(videoSize: VideoSize) = tv.fit(videoSize, framed)
                })
                tv.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> tv.fit(player.videoSize, framed) }
            }
        },
        modifier = modifier,
        update = { tv ->
            tv.alpha = alpha()
            tv.fit(player.videoSize, style)
        },
        onRelease = { player.clearVideoTextureView(it) },
    )
}

/** Fills the view like a cropped picture instead of stretching, zoomed and moved by [style]. */
private fun TextureView.fit(v: VideoSize, style: AreaStyle) {
    val vw = width.toFloat(); val vh = height.toFloat()
    if (vw <= 0 || vh <= 0 || v.width <= 0 || v.height <= 0) return
    val at = frameOf((v.width * v.pixelWidthHeightRatio).roundToInt().coerceAtLeast(1), v.height, vw, vh, style)
    setTransform(Matrix().apply { setScale(at.width / vw, at.height / vh); postTranslate(at.left, at.top) })
}

/**
 * The settings of a slideshow: what's in it, how often it changes, the
 * framing (drag and pinch the preview) and which part of the videos plays.
 * [aspect] is the shape of where it shows, for the preview.
 */
@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
fun SlideSettings(config: SlideConfig, aspect: Float, background: Boolean, onChange: (SlideConfig) -> Unit) {
    val app = LocalApp.current
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val latest by rememberUpdatedState(config)
    Column {
        // The preview: drag to move, pinch to zoom.
        // Kept short (a tall phone screen would fill the sheet), in the shape of where it shows.
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).heightIn(max = 240.dp)
                .wrapContentWidth().aspectRatio(aspect.coerceIn(0.4f, 4f), matchHeightConstraintsFirst = aspect < 1f)
                .clip(RoundedCornerShape(18.dp)).border(1.dp, cs.outlineVariant, RoundedCornerShape(18.dp))
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val c = latest
                        val z = (c.zoom * zoom).coerceIn(1f, 5f)
                        val limit = (z - 1f) / 2f
                        onChange(
                            c.copy(
                                zoom = z,
                                ox = (c.ox + pan.x / size.width).coerceIn(-limit, limit),
                                oy = (c.oy + pan.y / size.height).coerceIn(-limit, limit),
                            ),
                        )
                    }
                },
        ) {
            SlideShow(config, Modifier.fillMaxSize(), fade = 400)
            Text(
                "Drag to move, pinch to zoom",
                Modifier.align(Alignment.BottomCenter).padding(8.dp).clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 10.dp, vertical = 4.dp),
                color = Color.White, style = MaterialTheme.typography.labelSmall,
            )
        }
        Spacer(Modifier.height(10.dp))
        // What's in it.
        LazyRow(
            Modifier.fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(config.src, key = { it }) { src ->
                Box(Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(cs.surfaceContainerHighest)) {
                    when {
                        MediaSources.isFolder(src) -> Column(Modifier.fillMaxSize().padding(6.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.Folder, null, tint = cs.primary)
                            val name by produceState("Folder", src) { value = withContext(Dispatchers.IO) { MediaSources.folderName(context, src) } }
                            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
                        }
                        MediaSources.isVideo(src) -> Icon(Icons.Rounded.Movie, null, Modifier.align(Alignment.Center).graphicsLayer { rotationZ = config.turnOf(src).toFloat() }, tint = cs.primary)
                        else -> rememberSlideImage(src, 160)?.let { Image(it, null, Modifier.fillMaxSize().turned(config.turnOf(src)), contentScale = ContentScale.Crop) }
                    }
                    // Turns this one a quarter, for a picture or video that shows sideways.
                    Box(
                        Modifier.align(Alignment.BottomStart).padding(3.dp).size(22.dp).clip(RoundedCornerShape(11.dp))
                            .background(Color.Black.copy(alpha = 0.55f)).clickable { onChange(latest.turned(src)) },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.RotateRight, "Turn", Modifier.size(15.dp), tint = Color.White) }
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(3.dp).size(20.dp).clip(RoundedCornerShape(10.dp))
                            .background(Color.Black.copy(alpha = 0.55f)).clickable { onChange(latest.copy(src = latest.src - src)) },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Close, "Remove", Modifier.size(14.dp), tint = Color.White) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton({
                app.ui.launch {
                    val got = app.photos.pickManyAndKeep(if (background) "home_bg" else "slide", if (background) 2560 else 1440, videos = true)
                    if (got.isNotEmpty()) onChange(latest.copy(src = latest.src + got))
                }
            }) {
                Icon(Icons.Outlined.PhotoLibrary, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add photos and videos")
            }
            TextButton({
                app.ui.launch {
                    val tree = app.photos.pickFolder() ?: return@launch
                    val src = "tree:$tree"
                    if (src !in latest.src) onChange(latest.copy(src = latest.src + src))
                }
            }) {
                Icon(Icons.Rounded.Folder, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add a folder")
            }
        }
        SettingsGroup("Turn") {
            SettingRow(null, "Turn everything", below = {
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for ((v, label) in listOf(0 to "Upright", 90 to "Right", 180 to "Upside down", 270 to "Left")) {
                        FilterChip(
                            selected = config.rotate == v,
                            onClick = { onChange(latest.copy(rotate = v)) },
                            label = { Text(label) },
                            leadingIcon = { Icon(Icons.Rounded.RotateRight, null, Modifier.size(16.dp).graphicsLayer { rotationZ = v.toFloat() }) },
                        )
                    }
                }
            })
        }
        SettingsGroup("Changes") {
            SettingRow(null, "Next picture", below = {
                Spacer(Modifier.height(8.dp))
                // Chips that wrap, so every choice reads in full on a phone.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for ((v, label) in listOf(0 to "Never", 5 to "Every 5 s", 15 to "Every 15 s", 60 to "Every minute", 300 to "Every 5 min")) {
                        FilterChip(
                            selected = config.every == v,
                            onClick = { onChange(latest.copy(every = v)) },
                            label = { Text(label) },
                            leadingIcon = if (config.every == v) ({ Icon(Icons.Rounded.Check, null, Modifier.size(16.dp)) }) else null,
                        )
                    }
                }
            })
            SwitchRow(Icons.Rounded.Shuffle, "Shuffle", null, config.shuffle) { v -> onChange(latest.copy(shuffle = v)) }
            if (background) SwitchRow(
                Icons.Outlined.PhotoLibrary, "New picture on each new tab",
                null, config.perTab,
            ) { v -> onChange(latest.copy(perTab = v)) }
        }
        if (config.src.any { MediaSources.isVideo(it) || MediaSources.isFolder(it) }) {
            SettingsGroup("Part of each video to play") {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                    Text(
                        "${(config.segA * 100).toInt()}% to ${(config.segB * 100).toInt()}%",
                        style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                    )
                    RangeSlider(
                        config.segA..config.segB,
                        { r -> if (r.endInclusive - r.start >= 0.05f) onChange(latest.copy(segA = r.start, segB = r.endInclusive)) },
                    )
                }
            }
        }
        if (config.zoom != 1f || config.ox != 0f || config.oy != 0f) {
            TextButton({ onChange(latest.copy(zoom = 1f, ox = 0f, oy = 0f)) }, Modifier.padding(horizontal = 12.dp)) { Text("Reset zoom and position") }
        }
    }
}
