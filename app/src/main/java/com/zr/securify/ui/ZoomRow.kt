package com.zr.securify.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zr.securify.browser.BrowserTab
import com.zr.securify.web.TabHolder
import kotlinx.coroutines.launch

/**
 * Zoom as one line of the page menu: minus, the size now, plus. The menu stays
 * open so you can watch the page change, and tapping the size puts it back to
 * the one in Settings.
 *
 * With [onRename] it only shows itself, for the menu's edit mode: a tap on the name renames it, and the buttons rest.
 */
@Composable
fun ZoomRow(entry: MenuEntry, tab: BrowserTab, modifier: Modifier = Modifier, onRename: (() -> Unit)? = null) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val usual = app.settings.textZoom
    var percent by remember(tab.id) { mutableStateOf(usual) }
    fun zoom(method: String) {
        scope.launch { (app.model.native.call(method, mapOf("id" to tab.id)) as? Int)?.let { percent = it } }
    }
    LaunchedEffect(tab.id, entry.enabled) { if (entry.enabled) zoom("zoomLevel") }
    val on = entry.enabled || onRename != null
    val dim = cs.onSurface.copy(alpha = 0.38f)
    Row(
        modifier.fillMaxWidth().heightIn(min = 44.dp).padding(start = 18.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(entry.icon, null, Modifier.size(20.dp), tint = if (on) cs.onSurfaceVariant else dim)
        Spacer(Modifier.width(14.dp))
        Text(
            entry.label, Modifier.weight(1f).then(if (onRename == null) Modifier else Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClickLabel = "Rename", onClick = onRename)), color = if (on) cs.onSurface else dim,
            maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge.let { if (onRename == null) it else it.copy(textDecoration = TextDecoration.Underline) },
        )
        @Composable
        fun Step(icon: ImageVector, name: String, method: String, more: Boolean) {
            if (onRename != null) Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { Icon(icon, null, tint = cs.onSurface) }
            else IconButton({ zoom(method) }, Modifier.size(40.dp), enabled = on && more) { Icon(icon, name) }
        }
        Step(Icons.Rounded.Remove, "Zoom out", "zoomOut", percent > TabHolder.ZOOM_STEPS.first())
        val ink by animateColorAsState(if (!on) dim else if (percent != usual) cs.primary else cs.onSurface, label = "ink")
        Box(
            Modifier.widthIn(min = 56.dp).clip(CircleShape)
                .clickable(enabled = on && onRename == null, onClickLabel = "Reset zoom") { zoom("zoomReset") }
                .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            // The number rolls the way the page goes: up for bigger, down for smaller.
            AnimatedContent(
                percent, label = "zoom",
                transitionSpec = {
                    val way = if (targetState > initialState) 1 else -1
                    (slideInVertically { it * way / 2 } + fadeIn()) togetherWith (slideOutVertically { -it * way / 2 } + fadeOut())
                },
            ) { Text("$it%", color = ink, maxLines = 1, style = MaterialTheme.typography.labelLarge) }
        }
        Step(Icons.Rounded.Add, "Zoom in", "zoomIn", percent < TabHolder.ZOOM_STEPS.last())
    }
}
