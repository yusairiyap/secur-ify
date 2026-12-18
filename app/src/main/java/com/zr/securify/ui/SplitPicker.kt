package com.zr.securify.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.East
import androidx.compose.material.icons.rounded.North
import androidx.compose.material.icons.rounded.South
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.material.icons.rounded.West
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zr.securify.browser.Axis
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class SplitSide(val label: String, val icon: ImageVector) {
    LEFT("Left", Icons.Rounded.West),
    RIGHT("Right", Icons.Rounded.East),
    TOP("Top", Icons.Rounded.North),
    BOTTOM("Bottom", Icons.Rounded.South);

    val axis get() = if (this == LEFT || this == RIGHT) Axis.HORIZONTAL else Axis.VERTICAL
    val before get() = this == LEFT || this == TOP
}

/**
 * Covers the screen with four zones. Tapping one opens a new pane on that
 * side of [paneId], showing [url] if given.
 */
fun AppState.showSplitPicker(paneId: String, url: String? = null, secure: Boolean? = null) {
    if (!model.canSplit) {
        ui.toast("You already have the most panes this screen can hold")
        return
    }
    ui.launch {
        val side = ui.screen<SplitSide>(Enter.FADE, transparent = true) { SplitPicker() } ?: return@launch
        model.splitPane(paneId, side.axis, url = url, secure = secure, before = side.before)
    }
}

@Composable
private fun OverlayScope.SplitPicker() {
    var hot by remember { mutableStateOf<SplitSide?>(null) }
    val scope = rememberCoroutineScope()
    fun pick(side: SplitSide) {
        hot = side
        scope.launch {
            delay(140)
            close(side)
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(remember { MutableInteractionSource() }, null) { close(null) }
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(12.dp),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val band = (maxHeight * 0.22f).coerceIn(96.dp, 180.dp)
            val side = (maxWidth * 0.26f).coerceIn(88.dp, 220.dp)
            val gap = 10.dp
            val middle = maxHeight - band * 2 - gap * 2
            Zone(SplitSide.TOP, hot, Modifier.fillMaxWidth().height(band)) { pick(it) }
            Zone(SplitSide.BOTTOM, hot, Modifier.fillMaxWidth().height(band).align(Alignment.BottomCenter)) { pick(it) }
            Zone(SplitSide.LEFT, hot, Modifier.offset(y = band + gap).size(side, middle)) { pick(it) }
            Zone(SplitSide.RIGHT, hot, Modifier.align(Alignment.TopEnd).offset(y = band + gap).size(side, middle)) { pick(it) }
            Column(
                Modifier.align(Alignment.Center).padding(horizontal = side + gap),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Rounded.VerticalSplit, null, Modifier.size(36.dp), tint = Color.White.copy(alpha = 0.9f))
                Spacer(Modifier.height(10.dp))
                Text("Where should the new pane go?", textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium, color = Color.White)
                Spacer(Modifier.height(4.dp))
                Text("Tap a side, or tap here to cancel", textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))
            }
        }
    }
}

@Composable
private fun Zone(side: SplitSide, hot: SplitSide?, modifier: Modifier, onPick: (SplitSide) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val isHot = hot == side
    val bg by animateColorAsState(if (isHot) cs.primary else cs.primaryContainer.copy(alpha = 0.88f), tween(140), label = "zone")
    val fg = if (isHot) cs.onPrimary else cs.onPrimaryContainer
    Box(
        modifier
            .clip(RoundedCornerShape(28.dp))
            .background(bg)
            .border(2.dp, cs.primary.copy(alpha = if (isHot) 1f else 0.5f), RoundedCornerShape(28.dp))
            .semantics { contentDescription = "New pane on the ${side.label.lowercase()}" }
            .clickable { onPick(side) },
        contentAlignment = Alignment.Center,
    ) {
        if (side.axis == Axis.HORIZONTAL) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(side.icon, null, tint = fg)
                Text(side.label, style = MaterialTheme.typography.labelLarge, color = fg)
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(side.icon, null, tint = fg)
                Text(side.label, style = MaterialTheme.typography.labelLarge, color = fg)
            }
        }
    }
}
