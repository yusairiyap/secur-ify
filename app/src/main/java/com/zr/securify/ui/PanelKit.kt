package com.zr.securify.ui

import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// What downloads, bookmarks, history and the other panels share, so they all look alike.

/**
 * A panel's name, a few words about it, and its buttons. When [face] changes, the picture and the name fade into
 * the next ones; any other change shows at once. A [plain] one has no picture, for where the name needs the room.
 * With [words] the name and what's about it are drawn by those instead, as [HeaderName] and [HeaderDetail].
 */
@Composable
fun PanelHeader(icon: ImageVector, title: String, detail: String? = null, modifier: Modifier = Modifier, lead: (@Composable () -> Unit)? = null, face: Any = Unit, plain: Boolean = false, words: (@Composable () -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        // No change of size: the room for the name differs with the buttons, and it would slide about while it fades.
        val turn = androidx.compose.animation.ContentTransform(fadeIn(Motion.fade()), fadeOut(Motion.fade()), sizeTransform = null)
        if (!plain) {
            if (lead != null) lead() else AnimatedContent(face to icon, transitionSpec = { turn }, contentKey = { it.first }, label = "face") { SettingIcon(it.second, on = true, size = 44.dp) }
            Spacer(Modifier.width(14.dp))
        }
        if (words != null) Box(Modifier.weight(1f)) { words() }
        else AnimatedContent(Triple(face, title, detail), Modifier.weight(1f), transitionSpec = { turn }, contentAlignment = Alignment.CenterStart, contentKey = { it.first }, label = "name") { (_, name, about) ->
            Column(Modifier.fillMaxWidth()) {
                HeaderName(name, plain)
                if (!about.isNullOrEmpty()) HeaderDetail(about)
            }
        }
        actions()
    }
}

@Composable
fun HeaderName(name: String, plain: Boolean = false) =
    Text(name, style = if (plain) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
fun HeaderDetail(about: String) =
    Text(about, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)

/**
 * A whole panel: its header stays put while [content] scrolls under it. As a pane beside the page
 * it fills the full height; from the bottom it's as tall as it needs to be. [canScroll] pauses
 * scrolling during a drag, and [scroll] is off when the content scrolls by itself.
 */
@Composable
fun Panel(
    icon: ImageVector, title: String, detail: String? = null,
    lead: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    footer: (@Composable () -> Unit)? = null,
    /** Stays in place above the content while that scrolls, like a preview of what's being changed. */
    pinned: (@Composable () -> Unit)? = null,
    scroll: Boolean = true, canScroll: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val side = LocalSidePanel.current
    val most = (LocalConfiguration.current.screenHeightDp * 0.86f).dp
    Column(if (side) Modifier.fillMaxSize() else Modifier.fillMaxWidth().heightIn(max = most)) {
        PanelHeader(icon, title, detail, Modifier.padding(horizontal = 20.dp), lead, actions = actions)
        Spacer(Modifier.height(10.dp))
        // On a phone held sideways it would leave no room for the rest, so there it scrolls along.
        val roomy = LocalConfiguration.current.screenHeightDp >= 480
        if (roomy) pinned?.invoke()
        Column(
            Modifier.fillMaxWidth().weight(1f, fill = side)
                .then(if (scroll) Modifier.verticalScroll(rememberScrollState(), enabled = canScroll) else Modifier)
                .padding(bottom = if (footer == null) 20.dp else 4.dp),
        ) {
            if (!roomy) pinned?.invoke()
            content()
        }
        footer?.invoke()
    }
}

/** Marks something that's still being worked on. */
@Composable
fun BetaTag(modifier: Modifier = Modifier) = Text(
    "Beta", modifier.clip(androidx.compose.foundation.shape.CircleShape).background(MaterialTheme.colorScheme.tertiaryContainer).padding(horizontal = 8.dp, vertical = 2.dp),
    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onTertiaryContainer, maxLines = 1,
)

/** Material 3 Expressive's soft cookie: a circle with rounded bumps. */
val CookieShape = GenericShape { size, _ ->
    val r = size.minDimension / 2
    var deg = 0
    while (deg < 360) {
        val a = deg * PI / 180
        val rr = r * (0.94 + 0.06 * cos(a * 9))
        val x = size.width / 2 + (rr * cos(a)).toFloat()
        val y = size.height / 2 + (rr * sin(a)).toFloat()
        if (deg == 0) moveTo(x, y) else lineTo(x, y)
        deg += 3
    }
    close()
}

/** What an empty panel shows: a picture and a couple of words. */
@Composable
fun EmptyState(icon: ImageVector, title: String, hint: String? = null, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val pop = remember { Animatable(0.6f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, Motion.lively()) }
    Column(modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value; rotationZ = (1f - pop.value) * -60f }
                .size(112.dp).clip(CookieShape).background(cs.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(48.dp), tint = cs.onSecondaryContainer) }
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (hint != null) {
            Spacer(Modifier.height(4.dp))
            Text(hint, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

/** A filter as a picture and a number. Only the picked one spells out its name, unless there's no room ([named] off). */
@Composable
fun FilterPill(icon: ImageVector, label: String, count: Int?, picked: Boolean, named: Boolean = true, onPick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val back by animateColorAsState(if (picked) cs.primary else cs.surfaceContainerHighest, Motion.fade(), label = "pillBack")
    val ink by animateColorAsState(if (picked) cs.onPrimary else cs.onSurfaceVariant, Motion.fade(), label = "pillInk")
    val corner by animateDpAsState(if (picked) 20.dp else 12.dp, Motion.lively(), label = "pillShape")
    Row(
        Modifier.height(40.dp).clip(RoundedCornerShape(corner.coerceIn(0.dp, 20.dp))).background(back)
            .clickable(role = Role.Tab, onClick = onPick)
            .semantics { contentDescription = label; selected = picked }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = ink)
        AnimatedVisibility(picked && named, enter = expandHorizontally(Motion.move()) + fadeIn(), exit = shrinkHorizontally(Motion.move()) + fadeOut()) {
            Text(label, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1)
        }
        if (count != null) Text("$count", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge, color = ink.copy(alpha = 0.75f), maxLines = 1)
    }
}
