package com.zr.securify.ui

import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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

    val top = with(density) { bar?.bottom?.toDp() } ?: 0.dp
    val left = with(density) { bar?.left?.toDp() } ?: 0.dp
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
                ) { n -> if (n != null) NoticeCard(ui, n) }
            }
        }
    }
}

@Composable
private fun NoticeCard(ui: Ui, n: Notice) {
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
    val badge = when (n.tone) {
        NoticeTone.BAD -> androidx.compose.ui.graphics.SolidColor(cs.error)
        else -> App.colors.brandGradient
    }
    Surface(
        Modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .offset { IntOffset(0, drag.value.roundToInt()) }
            .then(if (drag.value != 0f) Modifier.graphicsLayer { alpha = 1f - (-drag.value / 300f).coerceIn(0f, 0.8f) } else Modifier)
            .shadow(12.dp, RoundedCornerShape(22.dp), ambientColor = Color.Black.copy(alpha = 0.22f), spotColor = Color.Black.copy(alpha = 0.3f))
            .semantics { liveRegion = LiveRegionMode.Polite }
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
        shape = RoundedCornerShape(22.dp),
        // A card in the app's own theme: white with a shadow in light mode, raised grey in dark.
        color = if (App.colors.isDark) cs.surfaceContainerHigh else cs.surfaceContainerLowest,
        contentColor = cs.onSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, cs.outlineVariant.copy(alpha = if (App.colors.isDark) 0.25f else 0.5f)),
    ) {
        Column(Modifier.padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    if (dl != null) DownloadRing(dl)
                    Box(Modifier.size(if (dl != null) 30.dp else 36.dp).clip(CircleShape).background(badge), contentAlignment = Alignment.Center) {
                        Icon(icon, null, Modifier.size(if (dl != null) 17.dp else 20.dp), tint = Color.White)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    n.text, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (n.actions.size == 1) {
                    val (label, act) = n.actions[0]
                    TextButton({ ui.dismissNotice(); act() }, colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = cs.primary)) { Text(label) }
                }
            }
            if (dl != null) DownloadLine(dl)
            if (n.actions.size > 1) {
                Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.End) {
                    for ((label, act) in n.actions) {
                        TextButton({ ui.dismissNotice(); act() }, colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = cs.primary)) { Text(label) }
                    }
                }
            }
        }
    }
}

/** The same round progress ring as the downloads list, around the message's icon. */
@Composable
private fun DownloadRing(d: Map<String, Any?>) {
    val cs = MaterialTheme.colorScheme
    val received = (d["received"] as? Number)?.toLong() ?: 0L
    val total = (d["total"] as? Number)?.toLong() ?: 0L
    val status = d["status"] as? String ?: "running"
    val value = if (total > 0) (received.toFloat() / total).coerceIn(0f, 1f) else null
    val shown by animateFloatAsState(value ?: 0f, tween(300), label = "ring")
    if (status == "running" && value == null) {
        CircularProgressIndicator(Modifier.size(40.dp), color = cs.primary, strokeWidth = 3.dp, trackColor = cs.primary.copy(alpha = 0.18f))
    } else {
        CircularProgressIndicator(
            { if (status == "done") 1f else shown }, Modifier.size(40.dp),
            color = cs.primary, strokeWidth = 3.dp, trackColor = cs.primary.copy(alpha = 0.18f), gapSize = 0.dp,
        )
    }
}

/** Progress, size and speed of a running download, inside a notice. */
@Composable
private fun DownloadLine(d: Map<String, Any?>) {
    val cs = MaterialTheme.colorScheme
    val received = (d["received"] as? Number)?.toLong() ?: 0L
    val total = (d["total"] as? Number)?.toLong() ?: 0L
    val speed = (d["speed"] as? Number)?.toLong() ?: 0L
    val status = d["status"] as? String ?: "running"
    val value = if (total > 0) (received.toFloat() / total).coerceIn(0f, 1f) else null
    Column(Modifier.padding(start = 52.dp, end = 8.dp, top = 2.dp)) {
        Spacer(Modifier.height(4.dp))
        Text(
            downloadInfo(status, received, total, speed),
            style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1,
        )
    }
}

/** "42% · 3.1 MB of 7.4 MB · 1.2 MB/s · 4 s left", and the like. */
fun downloadInfo(status: String, received: Long, total: Long, speed: Long): String {
    val parts = mutableListOf<String>()
    when (status) {
        "paused" -> parts += "Paused"
        "done" -> parts += "Done"
        "failed" -> parts += "Failed"
    }
    if (total > 0) {
        if (status != "done") parts += "${(received * 100 / total).toInt()}%"
        parts += "${fileSize(received)} of ${fileSize(total)}"
    } else parts += fileSize(received)
    if (status == "running" && speed > 0) {
        parts += "${fileSize(speed)}/s"
        if (total > received) {
            val secs = (total - received) / speed
            parts += when {
                secs < 60 -> "$secs s left"
                secs < 3600 -> "${secs / 60} min left"
                else -> "${secs / 3600} h ${(secs % 3600) / 60} min left"
            }
        }
    }
    return parts.joinToString(" · ")
}
