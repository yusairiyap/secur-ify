package com.zr.securify.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max

/** One picture in the viewer: a file on disk, or bytes loaded on demand. */
class ViewerItem(
    val id: String,
    val name: String,
    val path: String? = null,
    val load: (suspend () -> ByteArray?)? = null,
    /** Videos show their first frame with a play badge. */
    val video: Boolean = false,
)

/**
 * Opens the full-screen viewer. Returns the index picked when [pickLabel]
 * is set and the person taps that button, otherwise null.
 */
suspend fun AppState.showViewer(
    items: List<ViewerItem>,
    initial: Int,
    onShare: ((String) -> Unit)? = null,
    onOpenElsewhere: ((String) -> Unit)? = null,
    onDelete: (suspend (String) -> Unit)? = null,
    pickLabel: String? = null,
): Int? = ui.screen(Enter.FADE, transparent = true) {
    ImageViewer(items, initial, onShare, onOpenElsewhere, onDelete, pickLabel)
}

/**
 * Full-screen pictures: swipe between them, pinch or double tap to zoom,
 * drag to pan, and swipe down to close.
 */
@Composable
fun OverlayScope.ImageViewer(
    source: List<ViewerItem>,
    initial: Int,
    onShare: ((String) -> Unit)?,
    onOpenElsewhere: ((String) -> Unit)?,
    onDelete: (suspend (String) -> Unit)?,
    pickLabel: String?,
) {
    val items = remember { mutableStateListOf<ViewerItem>().apply { addAll(source) } }
    val pager = rememberPagerState(initialPage = initial.coerceIn(0, (source.size - 1).coerceAtLeast(0))) { items.size }
    var chrome by remember { mutableStateOf(true) }
    var zoomed by remember { mutableStateOf(false) }
    val drag = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    if (items.isEmpty()) return
    val index = pager.currentPage.coerceIn(0, items.size - 1)
    val item = items[index]
    val fade = (1f - abs(drag.value) / 400f).coerceIn(0f, 1f)

    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = fade))
            .pointerInput(zoomed) {
                if (zoomed) return@pointerInput
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (abs(drag.value) > 120f) close() else scope.launch { drag.animateTo(0f, tween(200)) }
                    },
                    onDragCancel = { scope.launch { drag.animateTo(0f, tween(200)) } },
                ) { change, dy ->
                    change.consume()
                    scope.launch { drag.snapTo(drag.value + dy) }
                }
            },
    ) {
        HorizontalPager(
            pager,
            Modifier.fillMaxSize().graphicsLayer { translationY = drag.value },
            userScrollEnabled = !zoomed,
            key = { items[it].id },
        ) { i ->
            ZoomImage(items[i], onTap = { chrome = !chrome }, onZoomed = { if (i == pager.currentPage) zoomed = it })
        }
        AnimatedVisibility(chrome && drag.value == 0f, enter = fadeIn(tween(180)), exit = fadeOut(tween(180))) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color(0xAA000000), Color.Transparent)))
                        .statusBarsPadding(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton({ close() }) { Icon(Icons.Rounded.Close, "Close", tint = Color.White) }
                    Column(Modifier.weight(1f)) {
                        Text(item.name, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${index + 1} of ${items.size}", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                    }
                    if (onShare != null) IconButton({ onShare(item.id) }) { Icon(Icons.Outlined.Share, "Share", tint = Color.White) }
                    if (onOpenElsewhere != null) {
                        IconButton({ onOpenElsewhere(item.id) }) { Icon(Icons.Rounded.OpenInNew, "Open in another app", tint = Color.White) }
                    }
                    if (onDelete != null) {
                        IconButton({
                            scope.launch {
                                onDelete(item.id)
                                items.remove(item)
                                if (items.isEmpty()) close()
                            }
                        }) { Icon(Icons.Outlined.DeleteOutline, "Delete", tint = Color.White) }
                    }
                }
                Spacer(Modifier.weight(1f))
                if (pickLabel != null) {
                    Button(
                        { close(source.indexOf(item)) },
                        Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).height(52.dp),
                    ) {
                        Icon(Icons.Rounded.Check, null)
                        Spacer(Modifier.size(8.dp))
                        Text(pickLabel)
                    }
                }
            }
        }
    }
}

/** Decodes a picture no bigger than the screen needs, off the main thread. */
private suspend fun decode(item: ViewerItem, maxSide: Int): ImageBitmap? = withContext(Dispatchers.IO) {
    runCatching {
        val bytes = if (item.path == null) item.load?.invoke() ?: return@runCatching null else null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        if (bytes != null) BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds) else BitmapFactory.decodeFile(item.path, bounds)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val bmp = if (bytes != null) BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) else BitmapFactory.decodeFile(item.path, opts)
        bmp?.asImageBitmap()
    }.getOrNull()
}

/** One picture you can pinch, double tap and pan. */
@Composable
private fun ZoomImage(item: ViewerItem, onTap: () -> Unit, onZoomed: (Boolean) -> Unit) {
    var image by remember(item.id) { mutableStateOf<ImageBitmap?>(null) }
    var done by remember(item.id) { mutableStateOf(false) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val scope = rememberCoroutineScope()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val maxSide = with(androidx.compose.ui.platform.LocalDensity.current) { max(maxWidth.toPx(), maxHeight.toPx()).toInt() * 2 }
        LaunchedEffect(item.id) {
            image = decode(item, maxSide.coerceAtLeast(1024))
            done = true
        }
        fun clamp(o: Offset, s: Float): Offset {
            val mx = size.width * (s - 1) / 2f
            val my = size.height * (s - 1) / 2f
            return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
        }
        fun setZoom(s: Float, o: Offset) {
            scale = s
            offset = clamp(o, s)
            onZoomed(s > 1.01f)
        }
        Box(
            Modifier.fillMaxSize()
                .onSizeChanged { size = it }
                .pointerInput(item.id) {
                    detectTapGestures(
                        onTap = { onTap() },
                        onDoubleTap = { tap ->
                            val fromS = scale
                            val fromO = offset
                            val toS = if (scale > 1.01f) 1f else 2.5f
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val toO = if (toS == 1f) Offset.Zero else (center - tap) * (toS - 1)
                            scope.launch {
                                val a = Animatable(0f)
                                a.animateTo(1f, tween(240)) {
                                    val t = value
                                    setZoom(fromS + (toS - fromS) * t, fromO + (toO - fromO) * t)
                                }
                            }
                        },
                    )
                }
                .pointerInput(item.id) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            val fingers = event.changes.count { it.pressed }
                            if (fingers > 1 || scale > 1.01f) {
                                val z = event.calculateZoom()
                                val p = event.calculatePan()
                                val s = (scale * z).coerceIn(1f, 8f)
                                setZoom(s, offset + p)
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
            contentAlignment = Alignment.Center,
        ) {
            val img = image
            when {
                img != null -> Image(img, item.name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                done -> Icon(Icons.Outlined.BrokenImage, null, Modifier.size(56.dp), tint = Color.White.copy(alpha = 0.54f))
                else -> CircularProgressIndicator()
            }
            if (item.video && img != null) {
                Box(Modifier.size(60.dp).clip(CircleShape).background(Color(0x99000000)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.PlayArrow, null, Modifier.size(36.dp), tint = Color.White)
                }
            }
        }
    }
}
