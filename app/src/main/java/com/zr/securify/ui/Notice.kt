package com.zr.securify.ui

import com.zr.securify.data.ThemeArea
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.FilledTonalButton
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.zr.securify.core.App
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Messages drop in just below the address bar of the pane you are using,
 * like a small card. Swipe one up to put it away; hold it to keep it.
 */
@Composable
fun NoticeHost(ui: Ui) {
    val app = LocalApp.current
    val density = LocalDensity.current
    val bar = ui.bars[app.model.focusedPane] ?: ui.bars.values.firstOrNull()
    // Keeps the last message on screen while it slides away.
    val held = remember { arrayOfNulls<Notice>(1) }
    val current = ui.notice
    if (current != null) held[0] = current
    val last = held[0]

    // A pane that's gliding to a new place can sit a little off screen for a moment.
    val top = (with(density) { bar?.bottom?.toDp() } ?: 0.dp).coerceAtLeast(0.dp)
    val left = (with(density) { bar?.left?.toDp() } ?: 0.dp).coerceAtLeast(0.dp)
    val width = with(density) { bar?.width?.toDp() }
    Box(
        Modifier.fillMaxSize().then(if (bar == null) Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 56.dp) else Modifier),
    ) {
        Box(
            Modifier
                .padding(top = top + 8.dp, start = left)
                .then(if (width != null) Modifier.width(width) else Modifier.fillMaxWidth())
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            AnimatedVisibility(
                current != null,
                enter = slideInVertically(spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)) { -it } + fadeIn(tween(160)),
                exit = slideOutVertically(tween(220)) { -it / 2 } + fadeOut(tween(180)),
            ) {
                AnimatedContent(
                    last,
                    contentKey = { it?.key },
                    // A plain crossfade that keeps the card's size steady, so a new message
                    // doesn't make the card jump or flicker.
                    transitionSpec = {
                        (fadeIn(tween(200, delayMillis = 60)) togetherWith fadeOut(tween(100))) using
                            androidx.compose.animation.SizeTransform(clip = false)
                    },
                    label = "notice",
                ) { n -> if (n != null) ThemedArea(ThemeArea.NOTICE) { NoticeCard(ui, n) } }
            }
        }
    }
}

@Composable
internal fun NoticeCard(ui: Ui, n: Notice) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val drag = remember(n.key) { Animatable(0f) }
    val dl = n.download?.let { app.model.downloadUpdates[it] }
    val icon = n.icon ?: when {
        n.download != null -> Icons.Rounded.Download
        n.tone == NoticeTone.GOOD -> Icons.Rounded.CheckCircle
        n.tone == NoticeTone.BAD -> Icons.Rounded.ErrorOutline
        else -> Icons.Rounded.Info
    }
    // Round for news, squarer for things that went wrong, so the shape says it too.
    val back = when (n.tone) {
        NoticeTone.BAD -> cs.errorContainer
        NoticeTone.GOOD -> cs.primary
        else -> cs.primaryContainer
    }
    val ink = when (n.tone) {
        NoticeTone.BAD -> cs.onErrorContainer
        NoticeTone.GOOD -> cs.onPrimary
        else -> cs.onPrimaryContainer
    }
    val running = dl != null && (dl["status"] as? String ?: "running") != "done"
    val pop = remember(n.key) { Animatable(0.5f) }
    LaunchedEffect(n.key) { pop.animateTo(1f, Motion.lively()) }
    Surface(
        Modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .offset { IntOffset(0, drag.value.roundToInt()) }
            .then(if (drag.value != 0f) Modifier.graphicsLayer { alpha = 1f - (-drag.value / 300f).coerceIn(0f, 0.8f) } else Modifier)
            .shadow(12.dp, RoundedCornerShape(28.dp), ambientColor = Color.Black.copy(alpha = 0.22f), spotColor = Color.Black.copy(alpha = 0.3f))
            .semantics { liveRegion = LiveRegionMode.Polite }
            // Tapping anywhere on the card does its first button's action (Downloads while a
            // file comes in, Open once it's done), so the small label needn't be hit.
            .clip(RoundedCornerShape(28.dp))
            .then(
                if (n.actions.isEmpty()) Modifier
                else Modifier.clickable(onClickLabel = n.actions.first().first) {
                    ui.dismissNotice()
                    n.actions.first().second()
                },
            )
            .pointerInput(n.key) {
                detectVerticalDragGestures(
                    onDragStart = { ui.holdNotice(true) },
                    onDragEnd = {
                        scope.launch {
                            if (drag.value < -40f) {
                                drag.animateTo(-400f, tween(160))
                                ui.dismissNotice()
                            } else {
                                drag.animateTo(0f, spring(dampingRatio = 0.6f))
                                ui.holdNotice(false)
                            }
                        }
                    },
                    onDragCancel = { scope.launch { drag.animateTo(0f) }; ui.holdNotice(false) },
                ) { change, dy ->
                    change.consume()
                    scope.launch { drag.snapTo((drag.value + dy).coerceAtMost(24f)) }
                }
            },
        shape = RoundedCornerShape(28.dp),
        color = App.colors.sheet,
        contentColor = cs.onSurface,
    ) {
        Box(Modifier.areaBackground(ThemeArea.NOTICE)) {
            Row(
                Modifier.heightIn(min = 64.dp).padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    if (running) {
                        val received = (dl!!["received"] as? Number)?.toLong() ?: 0L
                        val total = (dl["total"] as? Number)?.toLong() ?: 0L
                        WavyRing(
                            if (total > 0) (received.toFloat() / total).coerceIn(0f, 1f) else null,
                            Modifier.fillMaxSize(), moving = dl["status"] == "running" || dl["status"] == null,
                        )
                        Icon(icon, null, Modifier.size(20.dp), tint = cs.primary)
                    } else Box(
                        Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }.size(40.dp)
                            .clip(if (n.tone == NoticeTone.BAD) RoundedCornerShape(12.dp) else if (n.tone == NoticeTone.GOOD) CookieShape else CircleShape)
                            .background(back),
                        contentAlignment = Alignment.Center,
                    ) { Icon(icon, null, Modifier.size(22.dp), tint = ink) }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    // Progress only while it's still coming; a finished one says its size.
                    val detail = if (running) downloadInfo(dl!!) else n.detail
                    Text(
                        n.text, maxLines = if (detail == null) 2 else 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    if (!detail.isNullOrEmpty()) Text(
                        detail, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                    )
                }
                // The first button stands out; any other is quiet.
                n.actions.asReversed().forEachIndexed { i, (label, act) ->
                    Spacer(Modifier.width(4.dp))
                    val press = { ui.dismissNotice(); act() }
                    val room = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp)
                    if (i == n.actions.lastIndex) FilledTonalButton(press, contentPadding = room) { Text(label, maxLines = 1) }
                    else TextButton(press, contentPadding = room) { Text(label, maxLines = 1) }
                }
            }
        }
    }
}

/** "3.1 MB of 7.4 MB", or just what has come in while the full size isn't known. */
fun downloadSize(received: Long, total: Long): String =
    if (total > 0) "${fileSize(received)} of ${fileSize(total)}" else fileSize(received)

/** "1.2 MB/s · 4 s left". */
fun downloadPace(received: Long, total: Long, speed: Long): String {
    if (speed <= 0) return "Starting"
    val pace = "${fileSize(speed)}/s"
    if (total <= received) return pace
    val secs = (total - received) / speed
    return pace + " · " + when {
        secs < 60 -> "$secs s left"
        secs < 3600 -> "${secs / 60} min left"
        else -> "${secs / 3600} h ${(secs % 3600) / 60} min left"
    }
}

/** "42% · 1.2 MB/s · 4 s left" for a message about a file on its way in. */
private fun downloadInfo(d: Map<String, Any?>): String {
    val received = (d["received"] as? Number)?.toLong() ?: 0L
    val total = (d["total"] as? Number)?.toLong() ?: 0L
    val speed = (d["speed"] as? Number)?.toLong() ?: 0L
    val far = if (total > 0) "${received * 100 / total}%" else fileSize(received)
    return when (d["status"]) {
        "paused" -> "$far · Paused"
        "failed" -> "Failed"
        else -> "$far · ${downloadPace(received, total, speed)}"
    }
}

/** The browser's message, on a bottom sheet: that's a window of its own over it, and Undo has to be in reach. */
@Composable
internal fun BoxScope.SheetNotice() {
    val ui = LocalApp.current.ui
    val n = ui.notice
    val held = remember { arrayOfNulls<Notice>(1) }
    if (n != null) held[0] = n
    androidx.compose.animation.AnimatedVisibility(n != null, Modifier.align(Alignment.TopCenter).padding(horizontal = 12.dp), enter = fadeIn(Motion.fade()), exit = fadeOut(Motion.fade())) {
        held[0]?.let { ThemedArea(ThemeArea.NOTICE) { NoticeCard(ui, it) } }
    }
}
