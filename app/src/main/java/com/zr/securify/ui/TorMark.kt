package com.zr.securify.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.zr.securify.core.App

/** Tor's own purple, a little lighter on dark screens. */
@Composable
fun torPurple(): Color = if (App.colors.isDark) Color(0xFFB98BE0) else Color(0xFF7D4698)

/** Where Tor stands for the address bar, or null when Tor isn't in use. */
enum class TorLook { CONNECTING, READY, FAILED }

@Composable
fun torLook(secure: Boolean? = null): TorLook? {
    val app = LocalApp.current
    val s = app.settings
    if (if (secure == null) !s.usesTor else s.networkFor(secure) != "tor") return null
    val m = app.model
    return when {
        m.torReady -> TorLook.READY
        m.torStatus == "failed" -> TorLook.FAILED
        else -> TorLook.CONNECTING
    }
}

/**
 * How far Tor has got while it connects, eased so the bar glides instead of
 * jumping; null once it is connected or when Tor isn't in use.
 */
@Composable
fun torConnectingProgress(secure: Boolean? = null): Float? {
    val look = torLook(secure)
    val target = LocalApp.current.model.torProgress / 100f
    val progress by animateFloatAsState(target, tween(700), label = "torProgress")
    return if (look == TorLook.CONNECTING) progress.coerceIn(0.04f, 1f) else null
}

/**
 * Drawn over the site icon beside the address bar: a turning ring that fills
 * up while Tor connects, then a small Tor badge once it is connected.
 */
@Composable
fun BoxScope.TorMark(secure: Boolean? = null) {
    val look = torLook(secure) ?: return
    val purple = torPurple()
    val error = MaterialTheme.colorScheme.error
    val connecting = look == TorLook.CONNECTING
    // Without a connection there's nothing going on, and a turning ring would only use the battery.
    val turning = connecting && com.zr.securify.net.Online.state == com.zr.securify.net.Online.State.ON
    val progress = torConnectingProgress(secure) ?: 1f
    val ringAlpha by animateFloatAsState(if (turning) 1f else 0f, tween(450), label = "torRing")
    // Pops in when the connection is made.
    val badgeScale by animateFloatAsState(
        if (connecting) 0.7f else 1f,
        spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMediumLow),
        label = "torBadge",
    )
    // Keeps turning while the ring fades out.
    val spinning = turning || ringAlpha > 0f

    val label = when (look) {
        TorLook.READY -> "Connected to Tor"
        TorLook.FAILED -> "Tor could not connect"
        TorLook.CONNECTING -> "Connecting to Tor"
    }
    Box(Modifier.matchParentSize().semantics { contentDescription = label }) {
        if (spinning) {
            val turn = rememberInfiniteTransition(label = "torTurn")
            val angle by turn.animateFloat(0f, 360f, infiniteRepeatable(tween(1300, easing = LinearEasing)), label = "torAngle")
            val pulse by turn.animateFloat(0.45f, 1f, infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "torPulse")
            Canvas(Modifier.fillMaxSize().padding(4.dp).alpha(ringAlpha)) {
                val w = 2.5.dp.toPx()
                drawCircle(purple.copy(alpha = 0.18f), radius = size.minDimension / 2 - w / 2, style = Stroke(w))
                rotate(angle) {
                    drawArc(
                        purple, -90f, maxOf(36f, progress * 360f), false,
                        topLeft = androidx.compose.ui.geometry.Offset(w / 2, w / 2),
                        size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
                        style = Stroke(w, cap = StrokeCap.Round),
                    )
                }
            }
            if (connecting) TorBadge(purple.copy(alpha = pulse), badgeScale, failed = false)
        }
        else if (connecting) TorBadge(purple.copy(alpha = 0.6f), badgeScale, failed = false)
        if (!connecting) TorBadge(if (look == TorLook.FAILED) error else purple, badgeScale, failed = look == TorLook.FAILED)
    }
}

@Composable
private fun BoxScope.TorBadge(color: Color, scale: Float, failed: Boolean) {
    val ring = MaterialTheme.colorScheme.surface
    Box(
        Modifier.align(Alignment.BottomEnd).offset((-5).dp, (-5).dp).scale(scale)
            .size(16.dp).background(color, CircleShape).border(1.5.dp, ring, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (failed) {
            Icon(Icons.Rounded.PriorityHigh, null, Modifier.size(11.dp), tint = Color.White)
        } else {
            // Tor's onion: rings inside rings.
            Canvas(Modifier.size(10.dp)) {
                val w = 1.2.dp.toPx()
                drawCircle(Color.White, radius = size.minDimension / 2 - w / 2, style = Stroke(w))
                drawCircle(Color.White, radius = size.minDimension / 3.4f, style = Stroke(w))
                drawCircle(Color.White, radius = size.minDimension / 9f)
            }
        }
    }
}

/** Says once when Tor finishes connecting, or can't. */
@Composable
fun TorWatcher() {
    val app = LocalApp.current
    val look = torLook()
    var last by remember { mutableStateOf(look) }
    LaunchedEffect(look) {
        if (last == TorLook.CONNECTING && look == TorLook.READY) app.ui.notify("Connected to Tor", tone = NoticeTone.GOOD)
        if (last == TorLook.CONNECTING && look == TorLook.FAILED) app.ui.notify("Tor couldn't connect", tone = NoticeTone.BAD)
        last = look
    }
}
