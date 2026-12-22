package com.zr.securify.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.UrlUtil
import com.zr.securify.net.Online
import com.zr.securify.net.PageProblem
import com.zr.securify.net.PageProblem.Kind
import kotlinx.coroutines.delay

/** Short words for having no internet. */
internal fun offWord() = if (Online.state == Online.State.LIMITED) "No internet" else "You're offline"

private class Words(val icon: ImageVector, val title: String, val hint: String)

private fun wordsFor(p: PageProblem, tries: Int): Words = when (p.kind) {
    Kind.OFFLINE -> when {
        Online.state != Online.State.ON -> Words(Icons.Rounded.CloudOff, offWord(), "Opens by itself once you're back")
        tries < PageProblem.TRIES -> Words(Icons.Rounded.Sync, "Reconnecting", "This page opens in a moment")
        else -> Words(Icons.Rounded.CloudOff, "No internet", "Check your connection or VPN")
    }
    Kind.SLOW -> Words(Icons.Rounded.HourglassEmpty, "This site isn't answering", "It may be busy or down")
    Kind.NOT_FOUND -> Words(Icons.Rounded.SearchOff, "Can't find this site", "Check the address for typos")
    Kind.TOR -> Words(Icons.Rounded.VpnLock, "Tor is still connecting", "Opens by itself once it's ready")
    Kind.BLOCKED -> Words(Icons.Rounded.Block, "This site is blocked", "It's on one of your block lists")
    Kind.UNSAFE -> Words(Icons.Rounded.GppBad, "This site isn't safe to open", "Its security certificate is wrong")
    Kind.OTHER -> Words(Icons.Rounded.LinkOff, "Can't open this page", "Something went wrong on the way")
}

/**
 * The app's own page for one that can't be opened. It covers WebView's plain one, and stays until
 * the page is ready to be seen. Only tabs on screen try again by themselves, the others when shown.
 */
@Composable
fun FailedPage(tab: BrowserTab) {
    val app = LocalApp.current
    val problem = tab.failed
    val last = remember(tab.id) { arrayOfNulls<PageProblem>(1) }
    if (problem != null) last[0] = problem
    if (problem != null && !tab.showHome) KeepTrying(tab, problem)
    AnimatedVisibility(problem != null, enter = EnterTransition.None, exit = fadeOut(tween(260))) {
        val p = last[0] ?: return@AnimatedVisibility
        val cs = MaterialTheme.colorScheme
        val away = tab.retrying && UrlUtil.host(tab.url) != UrlUtil.host(p.url)
        // Solid from the first frame, so WebView's own page never shows through; what's on it glides in.
        BoxWithConstraints(Modifier.fillMaxSize().background(cs.surface).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}, contentAlignment = Alignment.Center) {
            val small = maxHeight < 380.dp
            if (away) CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp)
            else Column(
                Modifier.verticalScroll(rememberScrollState()).fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AnimatedContent(
                    wordsFor(p, tab.tries), contentKey = { it.title }, label = "problem",
                    transitionSpec = { (fadeIn(tween(240)) + slideInVertically(tween(300)) { it / 10 }) togetherWith fadeOut(tween(140)) },
                ) { w -> Picture(w, p, small) }
                Spacer(Modifier.height(if (small) 12.dp else 24.dp))
                Choices(app, tab, p)
            }
        }
    }
}

/** Tries the page again when the connection is back, a few times in a row because a VPN or Tor needs a moment longer. */
@Composable
private fun KeepTrying(tab: BrowserTab, p: PageProblem) {
    val app = LocalApp.current
    val net = Online.state
    val torReady = app.model.torReady
    LaunchedEffect(tab.id, net, p, tab.retrying, torReady) {
        if (tab.retrying) {
            // A page that never comes to anything, like one that turned into a download.
            delay(45_000)
            tab.retrying = false
            return@LaunchedEffect
        }
        if (net != Online.State.ON) {
            tab.tries = 0
            if (p.kind.passing && p.kind != Kind.OFFLINE) tab.failed = p.copy(kind = Kind.OFFLINE)
            return@LaunchedEffect
        }
        val again = p.kind == Kind.OFFLINE || (p.kind == Kind.TOR && torReady) || (p.kind.passing && tab.tries > 0)
        if (!again || tab.tries >= PageProblem.TRIES) return@LaunchedEffect
        delay(longArrayOf(800, 3000, 8000, 20_000)[tab.tries])
        tab.tries++
        app.tryAgain(tab)
    }
}

fun AppState.tryAgain(tab: BrowserTab) {
    tab.retrying = true
    model.native.tab("reload", tab.id)
}

@Composable
private fun Picture(w: Words, p: PageProblem, small: Boolean) {
    val cs = MaterialTheme.colorScheme
    val pop = remember { Animatable(0.6f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, Motion.lively()) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value; rotationZ = (1f - pop.value) * -60f }
                .size(if (small) 64.dp else 120.dp).clip(CookieShape)
                .background(if (p.kind == Kind.UNSAFE) cs.errorContainer else cs.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(w.icon, null, Modifier.size(if (small) 28.dp else 52.dp), tint = if (p.kind == Kind.UNSAFE) cs.onErrorContainer else cs.onSecondaryContainer) }
        Spacer(Modifier.height(if (small) 10.dp else 24.dp))
        Text(w.title, color = cs.onSurface, style = if (small) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(w.hint, color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(if (small) 8.dp else 16.dp))
        Row(
            Modifier.widthIn(max = 420.dp).background(cs.surfaceContainerHigh, CircleShape).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SiteIcon(p.url, 18.dp, lookUp = false)
            Spacer(Modifier.width(8.dp))
            Text(UrlUtil.host(p.url).ifEmpty { p.url }, Modifier.weight(1f, fill = false), color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
        }
        if (p.code.isNotEmpty() && p.kind != Kind.OFFLINE && !small) {
            Spacer(Modifier.height(8.dp))
            Text(p.code, color = cs.onSurfaceVariant.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choices(app: AppState, tab: BrowserTab, p: PageProblem) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({ tab.tries = 0; app.tryAgain(tab) }, Modifier.heightIn(min = 48.dp), enabled = !tab.retrying) {
            Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                if (tab.retrying) CircularProgressIndicator(Modifier.size(18.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
                else Icon(Icons.Rounded.Refresh, null, Modifier.size(20.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text("Try again")
        }
        val kept = app.saved.find(p.url)
        if (kept != null) FilledTonalButton({ app.openSavedPage(kept) }, Modifier.heightIn(min = 48.dp)) {
            Icon(Icons.Rounded.OfflinePin, null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Saved copy")
        } else if (p.kind == Kind.OFFLINE) FilledTonalButton({ app.openDownloads() }, Modifier.heightIn(min = 48.dp)) {
            Icon(Icons.Rounded.Download, null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Downloads")
        }
    }
}

/** Says when the internet goes and when it's back, unless what's on screen already does. */
@Composable
fun OnlineWatcher() {
    val app = LocalApp.current
    val on = Online.state == Online.State.ON
    var gone by remember { mutableStateOf(false) }
    LaunchedEffect(on) {
        val quiet = { app.model.focusedTab.let { it.showHome || it.failed != null } }
        if (on) {
            if (gone && !quiet()) app.ui.notify("Back online", Icons.Rounded.CloudDone, tone = NoticeTone.GOOD)
            gone = false
        } else {
            // Going from Wi-Fi to mobile data leaves a short gap that isn't worth a message.
            delay(2000)
            gone = true
            if (!quiet()) app.ui.notify(offWord(), Icons.Rounded.CloudOff, actions = listOf("Downloads" to { app.openDownloads(); Unit }))
        }
    }
}

/** On the home page: a small sign while there's no internet, and for a moment once it's back. */
@Composable
fun OnlineChip(modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val on = Online.state == Online.State.ON
    // Null shows nothing; false is offline, true is just back.
    var says by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(on) {
        if (!on) {
            delay(1500)
            says = false
        } else if (says == false) {
            says = true
            delay(4000)
            says = null
        }
    }
    val shown = remember { arrayOf(false) }
    says?.let { shown[0] = it }
    AnimatedVisibility(
        says != null, modifier,
        enter = slideInVertically(tween(300)) { it } + fadeIn(tween(220)),
        exit = slideOutVertically(tween(260)) { it } + fadeOut(tween(200)),
    ) {
        val cs = MaterialTheme.colorScheme
        AnimatedContent(says ?: shown[0], label = "online", transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) }) { back ->
            Surface(
                Modifier.padding(12.dp).clip(CircleShape).clickable(enabled = !back, onClickLabel = "Open downloads") { app.openDownloads() },
                shape = CircleShape, color = if (back) cs.primaryContainer else cs.surfaceContainerHighest,
                contentColor = if (back) cs.onPrimaryContainer else cs.onSurface,
            ) {
                Row(Modifier.heightIn(min = 40.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (back) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (back) "Back online" else offWord(), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    if (!back) {
                        Spacer(Modifier.width(12.dp))
                        Icon(Icons.Rounded.Download, null, Modifier.size(18.dp), tint = cs.primary)
                        Spacer(Modifier.width(4.dp))
                        Text("Downloads", color = cs.primary, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            }
        }
    }
}
