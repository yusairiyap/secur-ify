package com.zr.securify.core

import android.app.Activity
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.PixelCopy
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.hypot

private const val SPREAD_MS = 560

/**
 * Shows [content] in [next], and makes a change of theme look smooth: a picture of the old look stays
 * on top while a circle opens in it from the last tap. The screens change colour only once, so it
 * runs just as well with heavy pages open.
 */
@Composable
internal fun ThemeChange(next: BaseTheme, content: @Composable (BaseTheme) -> Unit) {
    val activity = LocalContext.current as? Activity
    var shown by remember { mutableStateOf(next) }
    var old by remember { mutableStateOf<ImageBitmap?>(null) }
    val spread = remember { Animatable(0f) }
    // Where the last tap was, and when. Plain numbers: nothing needs redrawing when they change.
    val tap = remember { floatArrayOf(0f, 0f) }
    val tapAt = remember { longArrayOf(0L) }
    LaunchedEffect(next) {
        if (next === shown) return@LaunchedEffect
        val picture = activity?.let { photograph(it) }
        if (picture == null) {
            old = null
            shown = next
            return@LaunchedEffect
        }
        if (SystemClock.uptimeMillis() - tapAt[0] > 1500) {
            // Not from a tap, like the phone turning dark in the evening: it comes down from the top.
            tap[0] = picture.width / 2f
            tap[1] = 0f
        }
        spread.snapTo(0f)
        old = picture
        shown = next
        // The first frame in the new colours is the slow one, so it's drawn before anything moves.
        withFrameNanos { }
        withFrameNanos { }
        spread.animateTo(1f, tween(SPREAD_MS, easing = FastOutSlowInEasing))
        old = null
    }
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull() ?: continue
                    tap[0] = c.position.x
                    tap[1] = c.position.y
                    tapAt[0] = SystemClock.uptimeMillis()
                }
            }
        },
    ) {
        content(shown)
        old?.let { picture ->
            val hole = remember { Path() }
            Canvas(Modifier.fillMaxSize()) {
                val at = Offset(tap[0], tap[1])
                val far = maxOf(
                    hypot(at.x, at.y), hypot(size.width - at.x, at.y),
                    hypot(at.x, size.height - at.y), hypot(size.width - at.x, size.height - at.y),
                )
                hole.rewind()
                hole.addOval(Rect(at, far * spread.value))
                clipPath(hole, ClipOp.Difference) { drawImage(picture) }
            }
        }
    }
}

/** What the app's window shows right now, web pages too, or null when it can't be read in time. */
private suspend fun photograph(activity: Activity): ImageBitmap? {
    val view = activity.window.peekDecorView() ?: return null
    if (view.width <= 0 || view.height <= 0 || !view.isAttachedToWindow) return null
    val bitmap = runCatching { Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888) }.getOrNull() ?: return null
    val ok = withTimeoutOrNull(250) {
        suspendCancellableCoroutine { wait ->
            runCatching {
                PixelCopy.request(activity.window, bitmap, { r -> if (wait.isActive) wait.resume(r == PixelCopy.SUCCESS) }, Handler(Looper.getMainLooper()))
            }.onFailure { if (wait.isActive) wait.resume(false) }
        }
    }
    return if (ok == true) bitmap.asImageBitmap() else null
}
