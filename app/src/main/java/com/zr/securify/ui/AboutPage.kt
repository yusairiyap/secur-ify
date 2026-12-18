package com.zr.securify.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zr.securify.core.App

private class Offer(val icon: ImageVector, val color: Color, val title: String, val line: String)

private val offers = listOf(
    Offer(Icons.Rounded.Shield, Color(0xFF19C2A0), "Secure tabs", "Each one starts clean and forgets everything when you reset it"),
    Offer(Icons.Rounded.Hub, Color(0xFF9C5BFF), "Tor built in", "Hide where you are, with fresh circuits whenever you want"),
    Offer(Icons.Rounded.Block, Color(0xFFE5533D), "Tracker blocking", "Ads and trackers are stopped before they load"),
    Offer(Icons.Outlined.Fingerprint, Color(0xFFE0457B), "Fingerprint shield", "Sites see a believable, changing device instead of yours"),
    Offer(Icons.Rounded.Dns, Color(0xFF2F9BD6), "Encrypted DNS", "The sites you look up stay between you and the resolver"),
    Offer(Icons.Rounded.LocationOff, Color(0xFFF2A33A), "Location you choose", "Secure tabs share a place you pick, never your own"),
    Offer(Icons.Rounded.VerticalSplit, Color(0xFF3D7BFF), "Split panes", "Up to four pages side by side on a tablet or a big phone"),
    Offer(Icons.Rounded.Download, Color(0xFF5B8C5A), "Fast downloads", "Several connections at once, with pause and resume"),
    Offer(Icons.Rounded.Dashboard, Color(0xFF7A5CFF), "Your own home", "Widgets, shortcuts and a background photo, laid out your way"),
    Offer(Icons.Rounded.Restore, Color(0xFF7A8499), "Nothing left behind", "No history from secure tabs, and normal history is yours to clear"),
)

/** What secur-ify is and what it does for you, with a link to the full privacy guide. */
@Composable
fun AboutPage(onBack: (() -> Unit)?) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val blocked by produceState(-1) {
        value = runCatching { (app.model.native.call("blockedTotal") as? Number)?.toInt() }.getOrNull() ?: -1
    }
    Column(Modifier.fillMaxSize()) {
    ScreenTopBar("About", onBack)
    LazyVerticalGrid(
        GridCells.Adaptive(300.dp),
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 40.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { Hero() }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat(Modifier.weight(1f), if (blocked >= 0) "%,d".format(blocked) else "...", "trackers stopped", Color(0xFFE5533D))
                Stat(Modifier.weight(1f), "${app.model.tabs.size}", if (app.model.tabs.size == 1) "tab open" else "tabs open", Color(0xFF3D7BFF))
                Stat(
                    Modifier.weight(1f),
                    when (app.settings.networkSecure) { "tor" -> "Tor"; "socks", "http" -> "Proxy"; else -> "Direct" },
                    "secure tabs", Color(0xFF9C5BFF),
                )
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text("What you get", Modifier.padding(start = 4.dp, top = 10.dp, bottom = 2.dp), style = MaterialTheme.typography.titleMedium)
        }
        items(offers) { o -> OfferCard(o) }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Surface(shape = RoundedCornerShape(24.dp), color = cs.surfaceContainerHigh) {
                Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.Policy, null, Modifier.size(36.dp), tint = cs.primary)
                    Spacer(Modifier.height(8.dp))
                    Text("Honest about the limits", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "No browser makes you invisible. The guide explains what each protection does and what it can't do.",
                        style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button({
                        app.ui.launch {
                            app.ui.screen<Unit> { Box(Modifier.fillMaxSize().background(App.colors.surface)) { PrivacyInfoPage { close() } } }
                        }
                    }) { Text("Read the privacy guide") }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(
                "Build ${com.zr.securify.BuildConfig.BUILD_NUMBER} · ${com.zr.securify.BuildConfig.GIT_SHA}",
                Modifier.fillMaxWidth().padding(top = 8.dp),
                style = MaterialTheme.typography.labelSmall, color = cs.outline, textAlign = TextAlign.Center,
            )
        }
    }
    }
}

@Composable
private fun Hero() {
    val c = App.colors
    val spin = rememberInfiniteTransition(label = "hero")
    val shift by spin.animateFloat(0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Reverse), label = "shift")
    val pulse by spin.animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "pulse")
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(
                Brush.linearGradient(
                    listOf(c.primary, c.secondary, c.primary.copy(alpha = 0.8f)),
                    start = Offset(0f, 600f * shift),
                    end = Offset(1200f, 600f * (1 - shift)),
                ),
            )
            .height(220.dp),
    ) {
        // Rings spreading out from the shield.
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2, size.height * 0.4f)
            for (i in 0 until 3) {
                val t = (pulse + i / 3f) % 1f
                drawCircle(
                    Color.White.copy(alpha = (1 - t) * 0.35f),
                    radius = 46.dp.toPx() + t * 110.dp.toPx(),
                    center = center,
                    style = Stroke(2.dp.toPx()),
                )
            }
            // A few soft dots, like a network.
            val dots = listOf(0.12f to 0.2f, 0.85f to 0.15f, 0.2f to 0.75f, 0.9f to 0.7f, 0.6f to 0.88f)
            for ((x, y) in dots) drawCircle(Color.White.copy(alpha = 0.18f), 5.dp.toPx(), Offset(size.width * x, size.height * y))
        }
        Column(Modifier.fillMaxSize().padding(bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
            Box(
                Modifier.size(76.dp).clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Shield, null, Modifier.size(44.dp), tint = Color.White)
            }
            Spacer(Modifier.height(14.dp))
            Text("secur-ify", color = Color.White, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(
                "A private browser that forgets on purpose",
                color = Color.White.copy(alpha = 0.88f), style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun Stat(modifier: Modifier, value: String, label: String, color: Color) {
    Surface(modifier.fillMaxHeight(), shape = RoundedCornerShape(20.dp), color = color.copy(alpha = 0.13f)) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = color, maxLines = 1, textAlign = TextAlign.Center)
            Spacer(Modifier.height(2.dp))
            Text(
                label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center, maxLines = 2,
            )
        }
    }
}

@Composable
private fun OfferCard(o: Offer) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))
                    .background(Brush.linearGradient(listOf(o.color, o.color.copy(alpha = 0.6f)))),
                contentAlignment = Alignment.Center,
            ) { Icon(o.icon, null, Modifier.size(22.dp), tint = Color.White) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(o.title, style = MaterialTheme.typography.titleSmall)
                Text(
                    o.line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    minLines = 2, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
        }
    }
}
