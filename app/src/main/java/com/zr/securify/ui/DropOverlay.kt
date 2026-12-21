package com.zr.securify.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.OpenInBrowser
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Drop hints for a dragged tab or link, drawn once over all the panes: the part
 * of a pane the drop would take lights up and slides as the finger moves, small
 * markers at the pane's edges show the other choices, and the dragged tab or
 * link follows the finger.
 */
@Composable
fun DropOverlay() {
    val app = LocalApp.current
    val model = app.model
    val drag = app.drag
    val density = LocalDensity.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxSize().zIndex(5f).onGloballyPositioned { origin = it.positionInRoot(); drag.area = it.boundsInRoot() }) {
        if (!drag.active) return@Box
        val spot = drag.spot
        val at = drag.at
        // The page part of the pane under the finger, in this overlay's own coordinates.
        fun pageOf(pane: String): Rect? {
            val r = drag.paneRect(pane) ?: return null
            val top = (app.ui.bars[pane]?.bottom ?: r.top).coerceIn(r.top, r.bottom)
            return Rect(r.left, top, r.right, r.bottom).translate(-origin)
        }
        val target: Rect? = spot?.let { s ->
            val p = pageOf(s.pane) ?: return@let null
            when (s.side) {
                SplitSide.LEFT -> Rect(p.left, p.top, p.center.x, p.bottom)
                SplitSide.RIGHT -> Rect(p.center.x, p.top, p.right, p.bottom)
                SplitSide.TOP -> Rect(p.left, p.top, p.right, p.center.y)
                SplitSide.BOTTOM -> Rect(p.left, p.center.y, p.right, p.bottom)
                null -> p
            }
        }
        // The lit area slides between places on a spring; it starts where it first shows.
        val l = remember { Animatable(0f) }
        val t = remember { Animatable(0f) }
        val r = remember { Animatable(0f) }
        val b = remember { Animatable(0f) }
        var placed by remember { mutableStateOf(false) }
        LaunchedEffect(target) {
            val x = target ?: return@LaunchedEffect
            if (!placed) {
                l.snapTo(x.left); t.snapTo(x.top); r.snapTo(x.right); b.snapTo(x.bottom)
                placed = true
                return@LaunchedEffect
            }
            val spec = spring<Float>(dampingRatio = 0.8f, stiffness = 600f)
            launch { l.animateTo(x.left, spec) }
            launch { t.animateTo(x.top, spec) }
            launch { r.animateTo(x.right, spec) }
            b.animateTo(x.bottom, spec)
        }
        val lit by animateFloatAsState(if (target != null) 1f else 0f, tween(160), label = "lit")
        val cs = MaterialTheme.colorScheme
        if (lit > 0.01f && placed) {
            val pad = with(density) { 8.dp.toPx() }
            Box(
                Modifier
                    .offset { IntOffset((l.value + pad).roundToInt(), (t.value + pad).roundToInt()) }
                    .size(
                        with(density) { (r.value - l.value - pad * 2).coerceAtLeast(0f).toDp() },
                        with(density) { (b.value - t.value - pad * 2).coerceAtLeast(0f).toDp() },
                    )
                    .graphicsLayer { alpha = lit; val s = 0.97f + 0.03f * lit; scaleX = s; scaleY = s }
                    .clip(RoundedCornerShape(20.dp))
                    .background(cs.primary.copy(alpha = 0.18f))
                    .border(3.dp, cs.primary, RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center,
            ) {
                val s = spot
                val names = com.zr.securify.browser.Layouts.positionNames(model.root)
                val label = when {
                    s == null -> ""
                    s.side != null -> "New pane " + when (s.side) {
                        SplitSide.LEFT -> "on the left"; SplitSide.RIGHT -> "on the right"; SplitSide.TOP -> "on top"; else -> "below"
                    }
                    drag.link != null -> "Open in " + (names[s.pane]?.ifBlank { null }?.let { "the $it pane" } ?: "this pane")
                    else -> "Show tab here"
                }
                if (label.isNotEmpty()) Surface(shape = RoundedCornerShape(16.dp), color = cs.primary, shadowElevation = 6.dp) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(s?.side?.icon ?: Icons.Rounded.OpenInBrowser, null, Modifier.size(18.dp), tint = cs.onPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text(label, color = cs.onPrimary, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            }
        }
        // Markers at the edges of the pane under the finger: where else it can go.
        if (drag.moving && model.canSplit) {
            val pane = drag.paneAt(at)?.first
            val page = pane?.let { pageOf(it) }
            if (page != null) for (side in SplitSide.values()) {
                val on = spot?.pane == pane && spot?.side == side
                val grow by animateFloatAsState(if (on) 1.15f else 1f, spring(dampingRatio = 0.55f, stiffness = 500f), label = "edge")
                val bg by animateColorAsState(if (on) cs.primary else cs.surfaceContainerHighest.copy(alpha = 0.92f), tween(140), label = "edgeBg")
                val size = with(density) { 40.dp.toPx() }
                val margin = with(density) { 12.dp.toPx() }
                val c = when (side) {
                    SplitSide.LEFT -> Offset(page.left + margin + size / 2, page.center.y)
                    SplitSide.RIGHT -> Offset(page.right - margin - size / 2, page.center.y)
                    SplitSide.TOP -> Offset(page.center.x, page.top + margin + size / 2)
                    SplitSide.BOTTOM -> Offset(page.center.x, page.bottom - margin - size / 2)
                }
                Box(
                    Modifier
                        .offset { IntOffset((c.x - size / 2).roundToInt(), (c.y - size / 2).roundToInt()) }
                        .size(40.dp)
                        .graphicsLayer { scaleX = grow; scaleY = grow }
                        .shadow(6.dp, RoundedCornerShape(14.dp))
                        .clip(RoundedCornerShape(14.dp))
                        .background(bg),
                    contentAlignment = Alignment.Center,
                ) { Icon(side.icon, "New pane on the ${side.label.lowercase()}", Modifier.size(20.dp), tint = if (on) cs.onPrimary else cs.primary) }
            }
        }
        // What's being dragged, under the finger.
        val tab = drag.tab
        val link = drag.linkText
        if (tab != null || link != null) {
            val p = at - origin
            Surface(
                shape = MaterialTheme.shapes.large,
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .offset { IntOffset(p.x.roundToInt() - 40, p.y.roundToInt() - 70) }
                    .widthIn(max = 240.dp),
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (tab != null) SiteIcon(tab.url, image = tab.favicon, title = tab.label, lookUp = false)
                    else Icon(Icons.Rounded.Link, null, Modifier.size(20.dp), tint = cs.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(tab?.label ?: link.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

/**
 * A link (or text) dropped at the place the drag last reported: on a pane's
 * edge it opens in a new pane on that side, anywhere else on a pane it opens
 * as a new tab there. Text that isn't a link, dropped on a page away from the
 * edges, is left to the page (a text box takes it). Returns true when taken.
 */
fun AppState.dropLink(text: String, inPage: Boolean): Boolean {
    val s = drag.spot
    val isLink = !text.contains(Regex("\\s")) && (text.startsWith("http://") || text.startsWith("https://"))
    if (!isLink && inPage && s?.side == null) return false
    val pane = s?.pane ?: model.focusedPane
    val secure = model.tabInPane(pane).secure
    val side = s?.side
    if (side != null && model.canSplit) {
        val t = model.newTab(url = text, secure = secure, pane = pane, show = false)
        model.moveTabToNewPane(t.id, pane, side.axis, side.before)
    } else {
        model.newTab(url = text, secure = secure, pane = pane)
    }
    return true
}

/**
 * A bookmark or home shortcut dragged out of its own place: when the finger
 * is over another pane, outside [ownArea] (the bar it came from), or within
 * [band] pixels of an edge of its own pane's page, the pane hints show and a
 * drop there opens it with [dropLink]. Returns whether that's where it is now.
 */
fun AppState.hoverPaneDrop(finger: Offset, label: String, ownPane: String?, ownArea: Rect?, band: Float): Boolean {
    val hit = drag.paneAt(finger)
    val on = hit != null && (model.canSplit || model.panes.size > 1) && run {
        val (p, r) = hit
        when {
            p != ownPane -> true
            ownArea != null -> !ownArea.contains(finger)
            !model.canSplit -> false
            else -> {
                val top = (ui.bars[p]?.bottom ?: r.top).coerceIn(r.top, r.bottom)
                finger.x - r.left < band || r.right - finger.x < band || r.bottom - finger.y < band || (finger.y > top && finger.y - top < band)
            }
        }
    }
    if (on) drag.hoverLink(finger, label) else if (drag.tab == null) drag.hoverLink(null, null)
    return on
}
