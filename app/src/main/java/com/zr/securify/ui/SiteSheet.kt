package com.zr.securify.ui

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.AltRoute
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TabletAndroid
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
    LaunchedEffect(asks) {
        loading = true
        info = runCatching {
            model.native.call("connectionInfo", mapOf("id" to tab.id, "url" to if (hasPage) tab.url else ""))
        }.getOrNull() as? Map<*, *>
        loading = false
    }
    val https = UrlUtil.isHttps(tab.url)
    val host = UrlUtil.host(tab.url)

    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 12.dp)) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (tab.showHome) BrandMark(36.dp, tab.secure) else SiteIcon(tab.url, 36.dp, tab.favicon, tab.title)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (tab.showHome) tab.label else host, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (tab.secure) {
                        Icon(Icons.Rounded.Shield, null, Modifier.size(14.dp), tint = App.colors.secondary)
                        Spacer(Modifier.width(4.dp))
                    }
                    val line = (if (tab.secure) "Secure tab" else "Normal tab") +
                        (if (hasPage) "  ·  ${tab.blocked} trackers blocked" else "")
                    Text(line, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                }
            }
        }
        Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp)) {
            RouteCard(
                info = info,
                loading = loading,
                onRefresh = { asks++ },
                mode = s.networkFor(tab.secure),
                torReady = model.torReady,
                torProgress = model.torProgress,
                dnsName = if (s.dohUrl.isEmpty()) null else (DnsProviders.all[s.dns]?.first?.substringBefore('(')?.trim() ?: "encrypted DNS"),
                secureTab = tab.secure,
                hasPage = hasPage,
                https = https,
                host = host,
                siteIcon = if (hasPage) ({ SiteIcon(tab.url, 22.dp, tab.favicon, tab.title) }) else null,
            )
        }
        SwitchRow(Icons.Outlined.Shield, "Secure mode", "Own storage, fingerprint noise, no WebRTC, fake location", tab.secure) {
            close()
            app.toggleSecure(tab)
        }
        if (hasPage) {
            SettingRow(
                if (tab.secure) Icons.Rounded.CleaningServices else Icons.Outlined.DeleteSweep,
                if (tab.secure) "New identity" else "Clear this site's data",
                if (tab.secure) "Wipes everything in this tab and reloads as someone new" else "Cookies, storage and cache for $host",
                onTap = {
                    close()
                    app.ui.launch { if (tab.secure) app.resetTab(tab) else app.clearSite(tab) }
                },
            )
        }
        Text(
            "Places come from ipwho.is, asked the same way this page loads, only when you open this sheet.",
            Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
    }
}

/** You, then the address sites see, then the site's server, drawn top to bottom. */
@Composable
private fun RouteCard(
    info: Map<*, *>?,
    loading: Boolean,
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
    val routeColor = if (tor) App.colors.secondary else App.colors.primary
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
            IconButton(onRefresh, enabled = !loading) {
                if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Icon(Icons.Rounded.Refresh, "Look up again", Modifier.size(20.dp))
            }
        }
        Node({ Icon(Icons.Rounded.TabletAndroid, null, tint = cs.onSurface) }, "This device", lines = listOf(if (secureTab) "Secure tab" else "Normal tab"))
        Hop(routeColor, routeLabel, if (tor) Icons.Rounded.AltRoute else Icons.Rounded.Bolt)
        Place(you, "Sites see you as", loading, { Icon(Icons.Rounded.Public, null, tint = routeColor) })
        if (hasPage) {
            Hop(
                if (https) App.colors.secondary else Color(0xFFFF9800),
                if (https) "Encrypted (HTTPS)" else "Not encrypted",
                if (https) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
            )
            Place(site, host, loading, siteIcon ?: { Icon(Icons.Rounded.Dns, null) }, server = true)
        }
    }
}

@Composable
private fun Place(data: Map<*, *>?, title: String, loading: Boolean, fallback: @Composable () -> Unit, server: Boolean = false) {
    if (data == null) {
        Node(fallback, title, lines = listOf(if (loading) "Looking up…" else "Not available"), faded = true)
        return
    }
    val error = data["error"] as? String
    if (error != null) {
        Node(fallback, title, lines = listOf(error), faded = true)
        return
    }
    val ip = data["ip"] as? String ?: ""
    val code = data["code"] as? String ?: ""
    val country = (data["country"] as? String)?.trim()
    val city = (data["city"] as? String)?.trim()
    val isp = (data["isp"] as? String)?.trim()
    val where = listOfNotNull(
        city?.takeIf { it.isNotEmpty() },
        country?.takeIf { it.isNotEmpty() } ?: code.takeIf { it.isNotEmpty() },
    ).joinToString(", ")
    Node(
        if (code.length == 2) ({ Text(flag(code), fontSize = 26.sp) }) else fallback,
        title,
        ip = ip,
        lines = listOfNotNull(
            where.takeIf { it.isNotEmpty() },
            isp?.takeIf { it.isNotEmpty() }?.let { if (server) "Hosted by $it" else it },
        ),
    )
}

private fun flag(code: String): String {
    val sb = StringBuilder()
    for (c in code.uppercase()) sb.appendCodePoint(0x1F1E6 + (c.code - 'A'.code))
    return sb.toString()
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Node(badge: @Composable () -> Unit, title: String, ip: String? = null, lines: List<String> = emptyList(), faded: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    val app = LocalApp.current
    val clipboard = LocalClipboardManager.current
    Row {
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(cs.surface).border(1.dp, cs.outlineVariant, CircleShape),
            contentAlignment = Alignment.Center,
        ) { badge() }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(top = 2.dp, end = 8.dp)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.5.sp, color = cs.onSurfaceVariant, fontWeight = FontWeight.Medium)
            if (!ip.isNullOrEmpty()) {
                Text(
                    ip,
                    Modifier.combinedClickable(onClick = {}, onLongClick = {
                        clipboard.setText(AnnotatedString(ip))
                        app.ui.toast("Copied $ip")
                    }),
                    fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.2.sp,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                )
            }
            for (l in lines) {
                Text(l, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, color = if (faded) cs.onSurfaceVariant else cs.onSurface)
            }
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
