package com.zr.securify.ui

import androidx.compose.material.icons.rounded.Download
import androidx.compose.animation.core.animateFloat
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RemoveCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.ui.unit.sp
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.App
import kotlinx.coroutines.launch

/** A button the top bar can show after the address bar. */
data class BarDef(val id: String, val icon: ImageVector, val label: String)

object BarButtons {
    private val own = listOf(
        BarDef("secureToggle", Icons.Rounded.Shield, "Secure mode"),
        BarDef("reload", Icons.Rounded.Refresh, "Reload"),
        BarDef("resetIdentity", Icons.Rounded.CleaningServices, "Reset identity (secure tabs)"),
        BarDef("back", Icons.AutoMirrored.Rounded.ArrowBack, "Back"),
        BarDef("forward", Icons.AutoMirrored.Rounded.ArrowForward, "Forward"),
        BarDef("home", Icons.Rounded.Home, "Home"),
        BarDef("bookmark", Icons.Rounded.StarOutline, "Bookmark"),
    )

    /** Every button: the bar's own ones, then anything from the menu. */
    val all: List<BarDef> = own + MenuItems.all.filter { m -> own.none { it.id == m.id } }.map { BarDef(it.id, it.icon, it.label) }

    val defaults = listOf("secureToggle", "reload", "resetIdentity", "pageMedia")

    fun byId(id: String) = all.firstOrNull { it.id == id }

    /** The choices for the button before the address bar. */
    val leads = listOf(
        "site" to "Site info",
        "home" to "Home",
        "back" to "Back",
    )
}

/** Grows in when a button joins the bar. */
@Composable
fun PopIn(content: @Composable () -> Unit) {
    val a = remember { Animatable(0.4f) }
    LaunchedEffect(Unit) { a.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 500f)) }
    Box(Modifier.graphicsLayer { scaleX = a.value; scaleY = a.value; alpha = ((a.value - 0.4f) / 0.6f).coerceIn(0f, 1f) }) { content() }
}

/** One of the user's buttons in the top bar, or nothing when it has no use right now. */
@Composable
fun BarButton(id: String, paneId: String, tab: BrowserTab, fg: Color, reset: @Composable () -> Unit) {
    val app = LocalApp.current
    val model = app.model
    val cs = MaterialTheme.colorScheme
    when (id) {
        "secureToggle" -> IconButton(onClick = { app.toggleSecure(tab) }) {
            Box {
                Icon(
                    if (tab.secure) Icons.Rounded.Shield else Icons.Outlined.Shield,
                    if (tab.secure) "Turn off secure mode" else "Turn on secure mode",
                    tint = if (tab.secure) App.colors.secondary else cs.primary,
                )
                // A small tick shows secure mode is on.
                androidx.compose.animation.AnimatedVisibility(
                    tab.secure,
                    Modifier.align(Alignment.BottomEnd).offset(x = 4.dp, y = 3.dp),
                    enter = androidx.compose.animation.scaleIn() + androidx.compose.animation.fadeIn(),
                    exit = androidx.compose.animation.scaleOut() + androidx.compose.animation.fadeOut(),
                ) {
                    Box(
                        Modifier.size(13.dp).clip(androidx.compose.foundation.shape.CircleShape).background(cs.surface).padding(1.5.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape).background(App.colors.secondary),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Check, null, Modifier.size(9.dp), tint = cs.surface) }
                }
            }
        }
        // Only in secure tabs with a page open; reload has its own button now.
        "resetIdentity" -> if (tab.secure && tab.created && !tab.showHome) reset()
        "reload" -> when {
            !tab.showHome -> IconButton(onClick = { model.native.tab(if (tab.loading) "stop" else "reload", tab.id) }) {
                Icon(
                    if (tab.loading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                    if (tab.loading) "Stop" else "Reload", tint = fg,
                )
            }
        }
        "back" -> IconButton(onClick = { model.native.tab("back", tab.id) }, enabled = tab.canBack && !tab.showHome) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = fg.copy(alpha = if (tab.canBack && !tab.showHome) 1f else 0.38f))
        }
        "forward" -> IconButton(onClick = { model.native.tab("forward", tab.id) }, enabled = tab.canForward && !tab.showHome) {
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Forward", tint = fg.copy(alpha = if (tab.canForward && !tab.showHome) 1f else 0.38f))
        }
        "bookmark" -> {
            // A star to add or remove this page from bookmarks, like other browsers.
            val lib = app.library
            val page = !tab.showHome && tab.url.startsWith("http")
            val marked = page && lib.isBookmarked(tab.url)
            IconButton(
                onClick = { app.toggleBookmarkFor(tab) },
                enabled = page,
            ) {
                Icon(
                    if (marked) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    if (marked) "Remove bookmark" else "Bookmark this page",
                    tint = if (marked) cs.primary else fg.copy(alpha = if (page) 1f else 0.38f),
                )
            }
        }
        "home" -> IconButton(onClick = { model.goHome(tab) }, enabled = !tab.showHome) {
            Icon(Icons.Rounded.Home, "Home", tint = fg.copy(alpha = if (!tab.showHome) 1f else 0.38f))
        }
        "downloads" -> DownloadsBarButton(fg) { app.openDownloads() }
        else -> {
            val entry = MenuItems.forTab(app, paneId, tab, includeHidden = true) { it() }.firstOrNull { it.def.id == id && it.enabled } ?: return
            val count = if (id == "pageMedia") tab.mediaCount else 0
            // The badge sits beside the button, not inside it, so the button's round edge doesn't cut it.
            Box {
                IconButton(onClick = entry.onTap) {
                    Icon(entry.icon, entry.label, tint = if (entry.active) cs.primary else fg)
                }
                if (count > 0) Box(
                    Modifier.align(Alignment.TopEnd).offset(x = (-2).dp, y = 4.dp)
                        .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(9.dp))
                        .background(cs.primary)
                        .padding(horizontal = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (count > 99) "99+" else count.toString(),
                        color = cs.onPrimary, fontSize = 10.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        style = androidx.compose.ui.text.TextStyle(
                            platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                            lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                                androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                                androidx.compose.ui.text.style.LineHeightStyle.Trim.Both,
                            ),
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Pick the top bar's buttons, their order and what the left button does. */
fun AppState.editTopBar() = ui.launch { ui.sheet<Unit> { TopBarEditor() } }

@Composable
private fun TopBarEditor() {
    val app = LocalApp.current
    val s = app.settings
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val chosen = s.barButtons.filter { BarButtons.byId(it) != null }
    val others = BarButtons.all.filter { it.id !in chosen }
    val reorder = remember { Reorder() }
    val bounds = remember { mutableStateMapOf<String, Rect>() }
    val listAt = remember { arrayOfNulls<LayoutCoordinates>(1) }

    fun root(p: Offset) = listAt[0]?.takeIf { it.isAttached }?.localToRoot(p)

    Column(Modifier.fillMaxWidth().heightIn(max = 640.dp).verticalScroll(rememberScrollState(), enabled = !reorder.busy).padding(bottom = 12.dp)) {
        Text("Top bar", Modifier.padding(horizontal = 20.dp, vertical = 8.dp), style = MaterialTheme.typography.titleLarge)

        // What the bar will look like.
        Row(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(56.dp).clip(RoundedCornerShape(18.dp))
                .background(App.colors.bar).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Icon(
                    when (s.barLead) { "home" -> Icons.Rounded.Home; "back" -> Icons.AutoMirrored.Rounded.ArrowBack; else -> Icons.Outlined.Info },
                    null, tint = cs.onSurface,
                )
            }
            Row(
                Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(18.dp)).background(App.colors.pill).padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, null, Modifier.size(16.dp), tint = cs.onSurfaceVariant)
                Spacer(Modifier.width(6.dp))
                Text("Address", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, maxLines = 1)
            }
            Row(Modifier.animateContentSize(spring(dampingRatio = 0.8f, stiffness = 500f))) {
                for (id in chosen) key(id) {
                    PopIn {
                        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                            Icon(BarButtons.byId(id)!!.icon, null, Modifier.size(22.dp), tint = cs.onSurface)
                        }
                    }
                }
            }
            if (!s.bottomBar) Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.MoreVert, null, tint = cs.onSurfaceVariant) }
        }
        Text(
            "On a narrow screen, buttons that don't fit are left out, starting from the end.",
            Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
        )

        SettingsGroup("Button before the address") {
            Box(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                Segments(BarButtons.leads, s.barLead) { v -> s.update { barLead = v } }
            }
        }

        SettingsGroup("In the bar") {
            if (chosen.isEmpty()) {
                Text("No buttons. Add some below.", Modifier.padding(16.dp), color = cs.onSurfaceVariant)
            }
            Column(
                Modifier.fillMaxWidth()
                    .onGloballyPositioned { listAt[0] = it }
                    .pointerInput(Unit) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { p ->
                                val r = root(p) ?: return@detectDragGesturesAfterLongPress
                                val order = s.barButtons.filter { BarButtons.byId(it) != null }
                                val id = order.firstOrNull { bounds[it]?.contains(r) == true } ?: return@detectDragGesturesAfterLongPress
                                if (reorder.start(order, bounds, id, r)) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDrag = { change, _ ->
                                if (!reorder.busy) return@detectDragGesturesAfterLongPress
                                change.consume()
                                val r = root(change.position) ?: return@detectDragGesturesAfterLongPress
                                if (reorder.move(r)) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            onDragEnd = {
                                scope.launch {
                                    reorder.drop { f, t ->
                                        val list = s.barButtons.filter { BarButtons.byId(it) != null }.toMutableList()
                                        if (f in list.indices && t in list.indices) {
                                            list.add(t, list.removeAt(f))
                                            s.update { barButtons = list }
                                        }
                                    }
                                }
                            },
                            onDragCancel = { reorder.cancel() },
                        )
                    },
            ) {
                for (id in chosen) key(id) {
                    val def = BarButtons.byId(id)!!
                    val lifted = reorder.isLifted(id)
                    val shift by rememberShift(reorder, id)
                    EditRow(
                        def, added = true,
                        modifier = Modifier
                            .zIndex(if (lifted) 5f else 0f)
                            .onGloballyPositioned { if (!reorder.busy) bounds[id] = it.wholeBoundsInRoot() }
                            .graphicsLayer {
                                val t = if (lifted) reorder.liftedOffset() else if (reorder.busy) shift else Offset.Zero
                                translationX = 0f
                                translationY = t.y
                                val k = if (lifted && !reorder.landing) 1.03f else 1f
                                scaleX = k
                                scaleY = k
                                shadowElevation = if (lifted) 16f else 0f
                            }
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (lifted) cs.surfaceContainerHighest else Color.Transparent),
                    ) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        s.update { barButtons = barButtons - id }
                    }
                }
            }
        }

        SettingsGroup("Add a button") {
            for (def in others) key(def.id) {
                EditRow(def, added = false, modifier = Modifier) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    s.update { barButtons = barButtons + def.id }
                }
            }
        }

        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End) {
            TextButton(
                onClick = { s.update { barButtons = BarButtons.defaults; barLead = "site" } },
                enabled = s.barButtons != BarButtons.defaults || s.barLead != "site",
            ) { Text("Reset") }
        }
    }
}

@Composable
private fun EditRow(def: BarDef, added: Boolean, modifier: Modifier, onToggle: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (added) Icon(Icons.Rounded.DragIndicator, "Hold to move", Modifier.size(20.dp), tint = cs.onSurfaceVariant)
        else Spacer(Modifier.width(20.dp))
        Spacer(Modifier.width(12.dp))
        Icon(def.icon, null, Modifier.size(22.dp), tint = cs.onSurface)
        Spacer(Modifier.width(14.dp))
        Text(def.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(20.dp)).clickable(onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            if (added) Icon(Icons.Rounded.RemoveCircle, "Remove ${def.label}", tint = cs.error)
            else Icon(Icons.Rounded.AddCircle, "Add ${def.label}", tint = cs.primary)
        }
    }
}


/**
 * The downloads button. While files download, a ring around it fills with
 * their progress (or turns when the size isn't known) and a count shows how
 * many are going when there's more than one. When one finishes, a green tick
 * pops in for a moment, then a green count of finished files you haven't
 * looked at yet stays until you open Downloads.
 */
@Composable
fun DownloadsBarButton(fg: Color, onClick: () -> Unit) {
    val model = LocalApp.current.model
    val cs = MaterialTheme.colorScheme
    val good = App.colors.secondary
    val active = model.activeDownloads
    val count = active.size
    val known = active.values.filter { it.second > 0 }
    val progress = if (known.isEmpty()) null else known.sumOf { it.first }.toFloat() / known.sumOf { it.second }.coerceAtLeast(1)
    val busy = count > 0
    val unseen = model.downloadsUnseen.size
    // The tick shows for a moment after each finished download.
    var ticking by remember { mutableStateOf(false) }
    LaunchedEffect(model.downloadDoneAt) {
        if (model.downloadDoneAt == 0L) return@LaunchedEffect
        ticking = true
        kotlinx.coroutines.delay(1600)
        ticking = false
    }
    val ring by androidx.compose.animation.core.animateFloatAsState(
        if (busy || ticking) 1f else 0f, androidx.compose.animation.core.tween(220), label = "ring",
    )
    val shown by androidx.compose.animation.core.animateFloatAsState(
        if (ticking && !busy) 1f else progress ?: 0f, androidx.compose.animation.core.tween(400), label = "progress",
    )
    val spin = androidx.compose.animation.core.rememberInfiniteTransition(label = "spin")
    val turn by spin.animateFloat(
        0f, 360f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1100, easing = androidx.compose.animation.core.LinearEasing)),
        label = "turn",
    )
    val ringColor by androidx.compose.animation.animateColorAsState(if (ticking && !busy) good else cs.primary, androidx.compose.animation.core.tween(220), label = "ringColor")
    Box {
        IconButton(
            onClick = onClick,
            tip = when {
                busy -> "Downloads, $count going"
                unseen > 0 -> "Downloads, $unseen new"
                else -> "Downloads"
            },
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (ring > 0.01f) {
                    val track = ringColor.copy(alpha = 0.18f * ring)
                    val tint = ringColor.copy(alpha = ring)
                    androidx.compose.foundation.Canvas(Modifier.size(34.dp)) {
                        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(2.5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        drawCircle(track, style = stroke)
                        if (progress != null || (ticking && !busy)) drawArc(tint, -90f, 360f * shown, false, style = stroke)
                        else drawArc(tint, turn - 90f, 90f, false, style = stroke)
                    }
                }
                androidx.compose.animation.AnimatedContent(
                    when {
                        busy -> 1
                        ticking -> 2
                        else -> 0
                    },
                    transitionSpec = {
                        (androidx.compose.animation.scaleIn(androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 500f), 0.6f) + androidx.compose.animation.fadeIn()) togetherWith
                            (androidx.compose.animation.scaleOut(targetScale = 0.6f) + androidx.compose.animation.fadeOut())
                    },
                    label = "dlIcon",
                ) { state ->
                    when (state) {
                        1 -> Icon(Icons.Rounded.Download, "Downloads", Modifier.size(18.dp), tint = cs.primary)
                        2 -> Icon(Icons.Rounded.Check, "Download finished", Modifier.size(20.dp), tint = good)
                        else -> Icon(DownloadListIcon, "Downloads", Modifier.size(24.dp), tint = fg)
                    }
                }
            }
        }
        // While downloading: how many are going (when more than one). After: how many finished that you haven't seen.
        val badge = when {
            busy && count > 1 -> count
            !busy && !ticking && unseen > 0 -> -unseen
            else -> 0
        }
        androidx.compose.animation.AnimatedVisibility(
            badge != 0,
            Modifier.align(Alignment.TopEnd).offset(x = (-2).dp, y = 4.dp),
            enter = androidx.compose.animation.scaleIn(androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 500f)) + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.scaleOut() + androidx.compose.animation.fadeOut(),
        ) {
            val done = badge < 0
            val n = kotlin.math.abs(badge).coerceAtLeast(1)
            Box(
                Modifier.defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(9.dp))
                    .background(if (done) good else cs.primary).padding(horizontal = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (n > 99) "99+" else n.toString(),
                    color = if (done) Color.White else cs.onPrimary, fontSize = 10.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1,
                )
            }
        }
    }
}
