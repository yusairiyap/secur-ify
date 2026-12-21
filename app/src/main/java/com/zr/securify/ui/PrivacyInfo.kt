package com.zr.securify.ui

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material.icons.outlined.VpnLock
import androidx.compose.material.icons.rounded.AltRoute
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.securify.core.App

private class Protection(val icon: ImageVector, val title: String, val does: String, val limits: String)

private val protections = listOf(
    Protection(
        Icons.Outlined.Inventory2,
        "Own storage per secure tab",
        "Each secure tab has its own cookies, local storage, cache, service workers and saved site permissions. " +
            "Sites in it can't see anything from your other tabs. The broom wipes it and starts fresh.",
        "Needs a recent Android System WebView (it supports separate profiles). On an older WebView, secure tabs " +
            "share storage and the broom wipes everything instead. The empty profile folder is removed the next time the app starts.",
    ),
    Protection(
        Icons.Rounded.Fingerprint,
        "Fingerprint noise",
        "Canvas, WebGL and audio readings get tiny random changes that differ per site and per identity. " +
            "The phone model is hidden, and the graphics card, CPU cores, memory, battery and media devices are hidden or made generic.",
        "Pages can still measure screen size, fonts and timing. Background workers and OffscreenCanvas aren't covered. " +
            "Your time zone is your real one.",
    ),
    Protection(
        Icons.Rounded.AltRoute,
        "Tor (changing IP)",
        "All traffic goes through Tor, which is built in. Each site gets its own circuit, so sites see different IPs " +
            "and can't link you by IP. The broom, the \"New IPs\" button and the timer give new ones. Site names are looked up inside Tor.",
        "It's for the whole app, not per tab (Android only allows one proxy for all web pages). Slower, and some sites block Tor " +
            "or show captchas. This is not the Tor Browser: your browser itself looks different from Tor Browser users.",
    ),
    Protection(
        Icons.Outlined.Dns,
        "Encrypted DNS",
        "In Direct mode, site names are looked up over HTTPS with the provider you pick, so your network can't see or change them.",
        "Your network still sees which IP addresses you connect to and, usually, the site name during the encrypted handshake. " +
            "The DNS provider's own name is looked up once with your phone's DNS. If a VPN or ad blocker blocks the provider, pages fall back to your phone's DNS and you're told.",
    ),
    Protection(
        Icons.Outlined.VpnLock,
        "Your own proxy or VPN",
        "SOCKS5 or HTTP proxy mode sends everything through a proxy you run or pay for. A free option is Orbot in proxy mode.",
        "secur-ify doesn't include a VPN service. For WireGuard, use your provider's app; secur-ify then goes through it like every other app.",
    ),
    Protection(
        Icons.Rounded.Block,
        "Tracker blocking",
        "Blocks well-known trackers, ads and fingerprinting scripts, and you can download a bigger free list (for example StevenBlack hosts).",
        "It works by site name, so trackers served from the site's own domain still load.",
    ),
    Protection(
        Icons.Outlined.VideocamOff,
        "WebRTC off",
        "Removes WebRTC in secure tabs so it can't reveal your real IP behind Tor or a proxy.",
        "Video calls in the browser don't work in secure tabs while it's on.",
    ),
    Protection(
        Icons.Outlined.Place,
        "Fake location",
        "In secure tabs, sites that ask for your location get the city you picked, with a little random drift. Your real location is never shared there.",
        "Your IP address can still hint where you are, unless you use Tor or a proxy.",
    ),
    Protection(
        Icons.Rounded.LinkOff,
        "Clean links and headers",
        "Removes utm_ and click-id tracking from links, sends Global Privacy Control and Do Not Track, hides which app you're using, " +
            "and blocks third-party cookies.",
        "Sites can ignore Global Privacy Control and Do Not Track.",
    ),
)

/** Plain words on what each protection does, and where it stops. */
@Composable
fun PrivacyInfoPage(onBack: (() -> Unit)?) {
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar("Privacy guide", onBack)
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(protections) { p ->
                // Closed, it's just a name. Tapping opens what it does and where it stops.
                var open by androidx.compose.runtime.saveable.rememberSaveable(p.title) { androidx.compose.runtime.mutableStateOf(false) }
                Surface(
                    onClick = { open = !open }, modifier =
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(26.dp),
                    color = App.colors.pill,
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SettingIcon(p.icon, open)
                            Spacer(Modifier.width(14.dp))
                            Text(p.title, style = MaterialTheme.typography.titleMedium)
                        }
                        androidx.compose.animation.AnimatedVisibility(open) {
                            Column(Modifier.padding(top = 12.dp, start = 4.dp, end = 4.dp, bottom = 4.dp)) {
                                InfoLine(Icons.Outlined.CheckCircleOutline, App.colors.secondary, p.does)
                                Spacer(Modifier.height(8.dp))
                                InfoLine(Icons.Outlined.Info, Color(0xFFFF9800), p.limits)
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.navigationBarsPadding()) }
        }
    }
}

@Composable
private fun InfoLine(icon: ImageVector, color: Color, text: String) {
    Row {
        Icon(icon, null, Modifier.size(18.dp), tint = color)
        Spacer(Modifier.width(8.dp))
        Text(text, lineHeight = 19.sp, style = MaterialTheme.typography.bodyMedium)
    }
}
