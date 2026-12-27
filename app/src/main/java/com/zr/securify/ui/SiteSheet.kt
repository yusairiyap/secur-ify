package com.zr.securify.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.AltRoute
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Close
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.rounded.Lock
import com.zr.securify.net.Online
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TabletAndroid
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.App
import com.zr.securify.core.DnsProviders
import com.zr.securify.core.UrlUtil

/**
 * The site sheet: a picture of how this tab reaches the site (you, the address
 * sites see, the site's server, each with its country), then the tab's privacy
 * controls.
 */
@Composable
fun OverlayScope.SiteSheet(tab: BrowserTab) {
    val app = LocalApp.current
    val model = app.model
    val s = app.settings
    val cs = MaterialTheme.colorScheme
    val hasPage = tab.created && !tab.showHome && tab.url.startsWith("http")
    var info by remember { mutableStateOf<Map<*, *>?>(null) }
    var loading by remember { mutableStateOf(true) }
    var asks by remember { mutableIntStateOf(0) }
    // Looks again by itself when the internet comes back.
    val online = Online.state == Online.State.ON
    LaunchedEffect(asks, online) {
        if (!online) {
            info = null
            loading = false
            return@LaunchedEffect
        }
        loading = true
        info = runCatching {
            model.native.call("connectionInfo", mapOf("id" to tab.id, "url" to if (hasPage) tab.url else ""))
        }.getOrNull() as? Map<*, *>
        loading = false
    }
    val https = UrlUtil.isHttps(tab.url)
    val host = UrlUtil.host(tab.url)

    Panel(
        Icons.Rounded.Public, if (tab.showHome) tab.label else host,
        (if (tab.secure) "Secure tab" else "Normal tab") + (if (hasPage) "  ·  ${tab.blocked} trackers blocked" else ""),
        lead = { if (tab.showHome) BrandMark(44.dp, tab.secure) else SiteIcon(tab.url, 44.dp, tab.favicon, tab.title) },
    ) {
        Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp)) {
            RouteCard(
                info = info,
                loading = loading,
                offline = !online,
                reached = online && tab.failed == null,
                onRefresh = { asks++ },
                mode = s.networkFor(tab.secure),
                torReady = model.torReady,
                torProgress = model.torProgress,
                dnsName = if (s.dohUrl(tab.secure).isEmpty()) null else DnsProviders.name(s.dnsFor(tab.secure)),
                secureTab = tab.secure,
                hasPage = hasPage,
                https = https,
                host = host,
                siteIcon = if (hasPage) ({ SiteIcon(tab.url, 22.dp, tab.favicon, tab.title) }) else null,
            )
        }
        SwitchRow(Icons.Outlined.Shield, "Secure mode", "Own storage, harder to track", tab.secure) {
            close()
            app.toggleSecure(tab)
        }
        if (hasPage) {
            SettingRow(
                if (tab.secure) Icons.Rounded.CleaningServices else Icons.Outlined.DeleteSweep,
                if (tab.secure) "New identity" else "Clear this site's data",
                help = if (tab.secure) "Wipes this tab and starts again" else "Cookies, storage and cache",
                onTap = {
                    close()
                    app.ui.launch { if (tab.secure) app.resetTab(tab) else app.clearSite(tab) }
                },
            )
        }
    }
}

/** You, then the address sites see, then the site's server, drawn top to bottom. */
@Composable
internal fun RouteCard(
    info: Map<*, *>?,
    loading: Boolean,
    offline: Boolean,
    /** The page itself came through. */
    reached: Boolean,
    onRefresh: () -> Unit,
    mode: String,
    torReady: Boolean,
    torProgress: Int,
    dnsName: String?,
    secureTab: Boolean,
    hasPage: Boolean,
    https: Boolean,
    host: String,
    siteIcon: (@Composable () -> Unit)?,
) {
    val cs = MaterialTheme.colorScheme
    val tor = mode == "tor"
    val perTab = info?.get("perTab") == true
    val routeColor = if (offline) cs.outline else if (tor) App.colors.secondary else App.colors.primary
    val routeLabel = when (mode) {
        "tor" -> if (!torReady) "Tor connecting ($torProgress%)" else if (perTab) "Tor · own circuit for this tab" else "Tor · own circuit for this site"
        "socks" -> "Your SOCKS5 proxy"
        "http" -> "Your HTTP proxy"
        else -> if (dnsName == null) "Direct · phone DNS" else "Direct · $dnsName"
    }
    val you = info?.get("you") as? Map<*, *>
    val site = info?.get("site") as? Map<*, *>
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(routeColor.copy(alpha = if (App.colors.isDark) 0.16f else 0.10f), cs.surfaceContainerHigh)))
            .border(1.dp, routeColor.copy(alpha = 0.35f), shape)
            .padding(start = 14.dp, top = 10.dp, end = 6.dp, bottom = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Hub, null, Modifier.size(18.dp), tint = routeColor)
            Spacer(Modifier.width(8.dp))
            Text("Connection", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            if (offline) Icon(Icons.Rounded.CloudOff, null, Modifier.padding(14.dp).size(20.dp), tint = cs.onSurfaceVariant)
            else IconButton(onRefresh, enabled = !loading) {
                Crossfade(loading, animationSpec = Motion.fade(), label = "look") { busy ->
                    Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                        if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Rounded.Refresh, "Look up again", Modifier.size(20.dp))
                    }
                }
            }
        }
        Node({ Icon(Icons.Rounded.TabletAndroid, null, tint = cs.onSurface) }, "This device", Facts(lines = listOf(if (secureTab) "Secure tab" else "Normal tab")))
        if (offline) BrokenHop(offWord())
        else Hop(routeColor, routeLabel, if (tor) Icons.Rounded.AltRoute else Icons.Rounded.Bolt)
        Place(you, if (offline) "Internet" else "Sites see you as", loading, offline, { Icon(Icons.Rounded.Public, null, tint = routeColor) })
        if (hasPage) {
            if (offline) BrokenHop(null, beyond = true)
            else if (!reached) BrokenHop(null)
            else Hop(
                if (https) App.colors.secondary else Color(0xFFFF9800),
                if (https) "Encrypted (HTTPS)" else "Not encrypted",
                if (https) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
            )
            Place(site, host, loading, offline, siteIcon ?: { Icon(Icons.Rounded.Dns, null) }, server = true)
        }
    }
}

/** What's said about a place under its name. [waiting] holds room for it while it's looked up. */
private data class Facts(val ip: String = "", val lines: List<String> = emptyList(), val faded: Boolean = false, val waiting: Boolean = false)

@Composable
private fun Place(data: Map<*, *>?, title: String, loading: Boolean, offline: Boolean, fallback: @Composable () -> Unit, server: Boolean = false) {
    fun word(key: String) = (data?.get(key) as? String)?.trim().orEmpty()
    val error = data?.get("error") as? String
    val code = if (error == null) word("code") else ""
    val facts = when {
        // Past the break there's nothing to say, so it only fades.
        data == null && offline -> Facts()
        data == null -> if (loading) Facts(waiting = true) else Facts(lines = listOf("Not available"), faded = true)
        error != null -> Facts(lines = listOf(error), faded = true)
        else -> Facts(
            word("ip"),
            listOf(
                listOf(word("city"), word("country").ifEmpty { code }).filter { it.isNotEmpty() }.joinToString(", "),
                word("isp").let { if (server && it.isNotEmpty()) "Hosted by $it" else it },
            ).filter { it.isNotEmpty() },
        )
    }
    Node(
        {
            // The flag pops in where the plain icon was.
            AnimatedContent(
                code, transitionSpec = { (fadeIn(tween(240)) + scaleIn(Motion.lively(), 0.5f)) togetherWith fadeOut(tween(120)) },
                contentAlignment = Alignment.Center, label = "flag",
            ) { if (it.length == 2) Text(flag(it), fontSize = 26.sp) else fallback() }
        },
        title, facts, away = data == null && offline,
    )
}

private fun flag(code: String): String {
    val sb = StringBuilder()
    for (c in code.uppercase()) sb.appendCodePoint(0x1F1E6 + (c.code - 'A'.code))
    return sb.toString()
}

@Composable
private fun Node(badge: @Composable () -> Unit, title: String, facts: Facts, away: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.alpha(if (away) 0.5f else 1f), verticalAlignment = if (facts == Facts()) Alignment.CenterVertically else Alignment.Top) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(cs.surface).border(1.dp, cs.outlineVariant, CircleShape),
            contentAlignment = Alignment.Center,
        ) { badge() }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(top = 2.dp, end = 8.dp)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.5.sp, color = cs.onSurfaceVariant, fontWeight = FontWeight.Medium)
            // The room is there from the start, so the panel doesn't jump when the answer comes.
            AnimatedContent(
                facts,
                transitionSpec = { (fadeIn(tween(300, 60)) togetherWith fadeOut(tween(140))) using SizeTransform(clip = false) { _, _ -> tween(260, easing = FastOutSlowInEasing) } },
                label = "facts",
            ) { f -> Column(Modifier.fillMaxWidth()) { if (f.waiting) Waiting() else Said(f) } }
        }
    }
}

private val IpStyle = androidx.compose.ui.text.TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.2.sp, fontFeatureSettings = "tnum")

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Said(f: Facts) {
    val cs = MaterialTheme.colorScheme
    val app = LocalApp.current
    val clipboard = LocalClipboardManager.current
    if (f.ip.isNotEmpty()) Text(
        f.ip,
        Modifier.rightHold {
            clipboard.setText(AnnotatedString(f.ip))
            app.ui.toast("Copied ${f.ip}")
        }.combinedClickable(onClick = {}, onLongClick = {
            clipboard.setText(AnnotatedString(f.ip))
            app.ui.toast("Copied ${f.ip}")
        }),
        style = IpStyle,
    )
    for (l in f.lines) Text(l, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, color = if (f.faded) cs.onSurfaceVariant else cs.onSurface)
}

/** Soft bars as tall as the lines to come: an address, a place and a company. */
@Composable
private fun Waiting() {
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val glow by rememberInfiniteTransition(label = "waiting").animateFloat(0.10f, 0.24f, infiniteRepeatable(tween(750), RepeatMode.Reverse), label = "glow")
    @Composable
    fun Bar(share: Float, thick: Dp, style: androidx.compose.ui.text.TextStyle?) = Text(
        " ",
        Modifier.fillMaxWidth(share).drawBehind {
            val h = thick.toPx()
            drawRoundRect(ink.copy(alpha = glow), Offset(0f, (size.height - h) / 2), Size(size.width, h), CornerRadius(h / 2))
        }.semantics { contentDescription = "Looking up" },
        style = style ?: androidx.compose.material3.LocalTextStyle.current, fontSize = if (style == null) 13.sp else style.fontSize,
    )
    Bar(0.55f, 15.dp, IpStyle)
    Bar(0.42f, 10.dp, null)
    Bar(0.68f, 10.dp, null)
}

/**
 * The line between two places where nothing gets through: it stops at a cross. [beyond] the break
 * it's only dots.
 */
@Composable
private fun BrokenHop(label: String?, beyond: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.height(40.dp).semantics { if (label == null) contentDescription = "Not connected" }, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(44.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
            val line = cs.outline
            Canvas(Modifier.fillMaxSize()) {
                val x = size.width / 2
                val w = 3.dp.toPx()
                if (beyond) {
                    for (i in 0..3) drawCircle(line.copy(alpha = 0.5f), w / 2, Offset(x, size.height * (i + 0.5f) / 4))
                } else {
                    val end = 8.dp.toPx()
                    drawLine(line, Offset(x, w), Offset(x, end), w, StrokeCap.Round)
                    drawLine(line, Offset(x, size.height - end), Offset(x, size.height - w), w, StrokeCap.Round)
                }
            }
            if (!beyond) Icon(Icons.Rounded.Close, null, Modifier.size(18.dp), tint = cs.error)
        }
        if (label != null) {
            Spacer(Modifier.width(12.dp))
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = cs.error)
        }
    }
}

/** The line between two places, with what the hop is. */
@Composable
private fun Hop(color: Color, label: String, icon: ImageVector) {
    Row(Modifier.height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(44.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
            Box(
                Modifier.width(3.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp))
                    .background(Brush.verticalGradient(listOf(color.copy(alpha = 0.25f), color, color.copy(alpha = 0.25f)))),
            )
        }
        Spacer(Modifier.width(12.dp))
        Row(
            Modifier.clip(RoundedCornerShape(20.dp)).background(color.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, Modifier.size(14.dp), tint = color)
            Spacer(Modifier.width(6.dp))
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = color)
        }
    }
}
