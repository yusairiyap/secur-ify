package com.zr.securify.ui

import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.horizontalScroll
import android.graphics.BitmapFactory
import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.App
import androidx.lifecycle.repeatOnLifecycle
import com.zr.securify.data.HomeItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Text on the home background: white with a soft shadow over a photo. */
fun homeText(onBg: Color, shadow: Boolean, size: TextUnit = TextUnit.Unspecified, weight: FontWeight? = null) = TextStyle(
    color = onBg,
    fontSize = size,
    fontWeight = weight,
    lineHeight = if (size == TextUnit.Unspecified) TextUnit.Unspecified else size * 1.1f,
    shadow = if (shadow) Shadow(Color(0x73000000), blurRadius = 12f) else null,
)

/** A rounded panel for widgets that hold a list or a picture. */
@Composable
fun HomeCard(modifier: Modifier = Modifier, padding: PaddingValues = PaddingValues(12.dp), color: Color? = null, content: @Composable () -> Unit) {
    val dark = App.colors.isDark
    Box(
        modifier.fillMaxSize()
            .shadow(6.dp, RoundedCornerShape(22.dp), ambientColor = Color(0x1F000000), spotColor = Color(0x1F000000))
            .clip(RoundedCornerShape(22.dp))
            .background(color ?: if (dark) Color(0xE6232733) else Color(0xF2FFFFFF))
            .padding(padding),
    ) { content() }
}

/** Fits a block into its box by shrinking it, never growing it. */
@Composable
private fun ScaleDown(content: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content, Modifier.fillMaxSize()) { measurables, c ->
        val p = measurables.first().measure(androidx.compose.ui.unit.Constraints())
        val s = min(1f, min(c.maxWidth.toFloat() / p.width.coerceAtLeast(1), c.maxHeight.toFloat() / p.height.coerceAtLeast(1)))
        layout(c.maxWidth, c.maxHeight) {
            p.placeWithLayer((c.maxWidth - p.width) / 2, (c.maxHeight - p.height) / 2) {
                scaleX = s; scaleY = s
            }
        }
    }
}

fun greeting(): String {
    val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
        h < 5 -> "Good night"
        h < 12 -> "Good morning"
        h < 18 -> "Good afternoon"
        else -> "Good evening"
    }
}

@Composable
fun GreetingView(tab: BrowserTab, onBg: Color, shadow: Boolean) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight * 2.6f
        val mark = @Composable { BrandMark(min(56f, maxHeight.value * 0.5f).dp, tab.secure) }
        val title = @Composable { Text(if (tab.secure) "Secure tab" else greeting(), style = homeText(onBg, shadow, 24.sp, FontWeight.Bold)) }
        ScaleDown {
            if (wide && maxHeight < 110.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    mark()
                    Spacer(Modifier.width(12.dp))
                    title()
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    mark()
                    Spacer(Modifier.height(10.dp))
                    title()
                }
            }
        }
    }
}

private val days = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
private val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

@Composable
fun ClockView(item: HomeItem, onBg: Color, shadow: Boolean) {
    val analog = item.text("style") == "analog"
    val seconds = item.flag("seconds") || analog
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // Stands still while the app is out of sight, and is right again as it comes back.
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(seconds) {
        owner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                val t = System.currentTimeMillis()
                now = t
                delay(if (seconds) 1000 - t % 1000 else 60_000 - t % 60_000)
            }
        }
    }
    val cal = Calendar.getInstance().apply { timeInMillis = now }
    val date = "${days[cal.get(Calendar.DAY_OF_WEEK) - 1]}, ${cal.get(Calendar.DAY_OF_MONTH)} ${months[cal.get(Calendar.MONTH)]}"
    val accent = MaterialTheme.colorScheme.primary
    if (analog) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val side = min(maxWidth.value, maxHeight.value - 22f).coerceIn(40f, 400f).dp
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Canvas(Modifier.size(side)) {
                    val c = center
                    val r = size.minDimension / 2
                    drawCircle(onBg.copy(alpha = 0.08f), r, c)
                    drawCircle(onBg.copy(alpha = 0.3f), r - 1, c, style = Stroke(1.5.dp.toPx()))
                    for (i in 0 until 12) {
                        val a = i * PI / 6
                        val dir = Offset(sin(a).toFloat(), -cos(a).toFloat())
                        drawLine(
                            onBg.copy(alpha = 0.6f), c + dir * (r - (if (i % 3 == 0) 16 else 11).dp.toPx()), c + dir * (r - 6.dp.toPx()),
                            strokeWidth = (if (i % 3 == 0) 3f else 1.5f).dp.toPx(), cap = StrokeCap.Round,
                        )
                    }
                    fun hand(turns: Double, length: Float, width: Float, col: Color) {
                        val a = turns * 2 * PI
                        drawLine(col, c, c + Offset(sin(a).toFloat(), -cos(a).toFloat()) * length, strokeWidth = width.dp.toPx(), cap = StrokeCap.Round)
                    }
                    val s = cal.get(Calendar.SECOND) / 60.0
                    val m = (cal.get(Calendar.MINUTE) + s) / 60.0
                    val h = ((cal.get(Calendar.HOUR_OF_DAY) % 12) + m) / 12.0
                    hand(h, r * 0.5f, 5f, onBg)
                    hand(m, r * 0.75f, 3.5f, onBg)
                    hand(s, r * 0.82f, 1.5f, accent)
                    drawCircle(accent, 4.dp.toPx(), c)
                }
                Spacer(Modifier.height(4.dp))
                Text(date, maxLines = 1, style = homeText(onBg.copy(alpha = 0.85f), shadow, 12.sp))
            }
        }
        return
    }
    val h24 = DateFormat.is24HourFormat(LocalContext.current)
    val hour24 = cal.get(Calendar.HOUR_OF_DAY)
    val hour = if (h24) hour24 else if (hour24 % 12 == 0) 12 else hour24 % 12
    val hh = if (h24) hour.toString().padStart(2, '0') else "$hour"
    val mm = cal.get(Calendar.MINUTE).toString().padStart(2, '0')
    val ss = cal.get(Calendar.SECOND).toString().padStart(2, '0')
    ScaleDown {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$hh:$mm", Modifier.alignByBaseline(), style = homeText(onBg, shadow, 64.sp, FontWeight.Light).copy(fontFeatureSettings = "tnum"))
                if (item.flag("seconds")) Text(":$ss", Modifier.alignByBaseline(), style = homeText(onBg.copy(alpha = 0.7f), shadow, 28.sp, FontWeight.Light))
                if (!h24) Text(if (hour24 < 12) "AM" else "PM", Modifier.alignByBaseline().padding(start = 6.dp), style = homeText(onBg.copy(alpha = 0.8f), shadow, 18.sp))
            }
            Text(date, style = homeText(onBg.copy(alpha = 0.85f), shadow, 16.sp))
        }
    }
}

@Composable
fun SearchView(tab: BrowserTab) {
    val app = LocalApp.current
    val dark = App.colors.isDark
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val h = min(56f, maxHeight.value).dp
        val face = if (dark) Color(0xFF232733) else Color.White
        val hint = if (tab.secure) "Search without a trace" else "Search or type a web address"
        val spot = remember { arrayOfNulls<androidx.compose.ui.geometry.Rect>(1) }
        Surface(
            onClick = { app.openOmnibox(tab, from = spot[0]?.let { HomeBar(it, face, hint, tab.id) }) },
            // While the address page is open, this bar is up there.
            modifier = Modifier.fillMaxWidth().height(h).graphicsLayer { alpha = if (app.barAway == tab.id) 0f else 1f }.onGloballyPositioned { spot[0] = androidx.compose.ui.geometry.Rect(it.positionInRoot(), it.size.toSize()) },
            color = face,
            shape = RoundedCornerShape(h / 2),
            shadowElevation = 6.dp,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(18.dp))
                Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Text(
                    hint,
                    Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(18.dp))
            }
        }
    }
}

/** A picture from a file, decoded no wider than the screen, off the main thread. */
@Composable
fun rememberFileImage(path: String?, maxWidth: Int): ImageBitmap? {
    val key = path?.let { ImageMemo.key(it, maxWidth) }
    val img by produceState(key?.let { ImageMemo.get(it) }, path, maxWidth) {
        if (key != null) ImageMemo.get(key)?.let { value = it; return@produceState }
        value = if (path == null) null else withContext(Dispatchers.IO) {
            runCatching {
                val f = File(path)
                if (!f.exists()) return@runCatching null
                val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, b)
                var sample = 1
                while (b.outWidth / (sample * 2) >= maxWidth) sample *= 2
                com.zr.securify.core.Upright.decode({ f.inputStream() }) {
                    BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
                }?.asImageBitmap()
            }.getOrNull()?.also { if (key != null) ImageMemo.put(key, it) }
        }
    }
    return img
}

@Composable
fun PhotoView(item: HomeItem, onPick: () -> Unit) {
    val path = item.text("path")
    val width = with(LocalDensity.current) { (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp.toPx()).toInt() }
    val img = rememberFileImage(path, width)
    if (path == null || (img == null && !File(path).exists())) {
        HomeCard {
            Column(
                Modifier.fillMaxSize().clickable(onClick = onPick),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Outlined.AddPhotoAlternate, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(6.dp))
                Text("Choose a photo", textAlign = TextAlign.Center)
            }
        }
        return
    }
    HomeCard(padding = PaddingValues(0.dp)) {
        if (img != null) Image(img, null, Modifier.fillMaxSize().turned((item.number("turn") ?: 0.0).toInt()), contentScale = ContentScale.Crop)
    }
}

val noteTints = listOf(Color(0xFFFFE7A3), Color(0xFFCDEBFF), Color(0xFFD7F5DF), Color(0xFFFFD6E0), Color(0xFFE6DCFF))

@Composable
fun NoteView(item: HomeItem, onEdit: () -> Unit) {
    val text = item.text("text") ?: ""
    val tint = noteTints[((item.number("tint") ?: 0.0).toInt()) % noteTints.size]
    HomeCard(color = tint) {
        Box(Modifier.fillMaxSize().clickable(onClick = onEdit).verticalScroll(rememberScrollState())) {
            Text(
                text.ifEmpty { "Tap to write a note" },
                color = if (text.isEmpty()) Color(0x73000000) else Color(0xDE000000),
                fontSize = 15.sp, lineHeight = 20.sp,
            )
        }
    }
}

@Composable
fun BookmarksView(tab: BrowserTab) {
    val app = LocalApp.current
    val marks = app.library.bookmarks
    HomeCard(padding = PaddingValues(start = 4.dp, top = 10.dp, end = 4.dp, bottom = 4.dp)) {
        Column {
            Text("Bookmarks", Modifier.padding(start = 10.dp, end = 10.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall)
            if (marks.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No bookmarks yet", textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                }
            } else {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    for (m in marks.take(20)) {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).otherClicks({ app.openBehind(m.url) }).clickable { app.model.navigate(tab, m.url) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SiteIcon(m.url, 22.dp, title = m.title)
                            Spacer(Modifier.width(12.dp))
                            Text(m.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatusView(tab: BrowserTab, onNaturalHeight: (Int) -> Unit = {}) {
    val app = LocalApp.current
    val s = app.settings
    val model = app.model
    val cs = MaterialTheme.colorScheme
    val network = when (s.networkFor(tab.secure)) {
        "tor" -> if (model.torReady) "Tor: new IP per site" else "Tor: connecting ${model.torProgress}%"
        "socks", "http" -> "Your proxy"
        else -> if (s.dohUrl(tab.secure).isEmpty()) "Phone DNS" else "Encrypted DNS"
    }
    val chips = buildList<Pair<ImageVector, String>> {
        add(Icons.Rounded.Public to network)
        if (s.blockTrackers) add(Icons.Rounded.Block to "Trackers blocked")
        if (s.blockThirdPartyCookies) add(Icons.Outlined.Cookie to "Third-party cookies off")
        if (tab.secure || s.fingerprintAllTabs) add(Icons.Rounded.Fingerprint to "Fingerprint noise")
        if (tab.secure) add(Icons.Outlined.Inventory2 to "Own storage")
        if (tab.secure && s.blockWebRtcSecure) add(Icons.Outlined.VideocamOff to "WebRTC off")
        if (tab.secure && s.spoofLocationSecure) add(Icons.Outlined.Place to "Location: ${s.locationName}")
    }
    @Composable
    fun Chip(icon: ImageVector, label: String) {
        Row(
            Modifier.clip(RoundedCornerShape(14.dp)).background(cs.surfaceContainerHighest).padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, Modifier.size(14.dp), tint = cs.onSurfaceVariant)
            Spacer(Modifier.width(5.dp))
            Text(label, color = cs.onSurface, fontSize = 12.sp, maxLines = 1, softWrap = false)
        }
    }
    HomeCard(padding = PaddingValues(0.dp)) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
            // The height the chips take when they wrap onto several lines. When the
            // widget is made smaller than that, they go on one line that scrolls sideways,
            // centred with even space above and below.
            var fullHeight by remember { mutableIntStateOf(0) }
            val pad = with(LocalDensity.current) { 24.dp.roundToPx() }
            val room = constraints.maxHeight - pad
            val oneLine = constraints.hasBoundedHeight && fullHeight > 0 && fullHeight > room
            Column(
                Modifier.fillMaxSize().then(if (oneLine) Modifier else Modifier.verticalScroll(rememberScrollState()))
                    .padding(if (oneLine) PaddingValues(horizontal = 12.dp, vertical = 4.dp) else PaddingValues(12.dp)),
                verticalArrangement = if (oneLine) Arrangement.Center else Arrangement.Top,
            ) {
                Column(Modifier.onSizeChanged { if (!oneLine) { fullHeight = it.height; onNaturalHeight(it.height) } }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (tab.secure) Icons.Rounded.Shield else Icons.Outlined.Shield, null, Modifier.size(20.dp), tint = cs.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (tab.secure) "Secure mode is on" else "Protection is on",
                            style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(if (oneLine) 8.dp else 10.dp))
                    if (oneLine) {
                        val scroll = rememberScrollState()
                        val fade = with(LocalDensity.current) { 18.dp.toPx() }
                        Row(
                            Modifier.fillMaxWidth()
                                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                .drawWithContent {
                                    drawContent()
                                    val w = size.width
                                    val left = (scroll.value / fade).coerceIn(0f, 1f)
                                    val right = ((scroll.maxValue - scroll.value) / fade).coerceIn(0f, 1f)
                                    drawRect(
                                        Brush.horizontalGradient(
                                            0f to Color.Black.copy(alpha = 1f - left),
                                            (fade / w).coerceAtMost(0.5f) to Color.Black,
                                            (1f - fade / w).coerceAtLeast(0.5f) to Color.Black,
                                            1f to Color.Black.copy(alpha = 1f - right),
                                        ),
                                        blendMode = BlendMode.DstIn,
                                    )
                                }
                                .horizontalScroll(scroll),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            for ((icon, label) in chips) Chip(icon, label)
                        }
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            for ((icon, label) in chips) Chip(icon, label)
                        }
                    }
                }
            }
        }
    }
}
