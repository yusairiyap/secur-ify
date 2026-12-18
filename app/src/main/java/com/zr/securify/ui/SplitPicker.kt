package com.zr.securify.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.rounded.Add
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import com.zr.securify.browser.BrowserTab
import com.zr.securify.browser.FRect
import com.zr.securify.browser.Layouts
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
 * side of [paneId], showing [url] if given. A small map in the middle shows
 * where the new pane will appear before it opens.
 */
fun AppState.showSplitPicker(paneId: String, url: String? = null, secure: Boolean? = null) {
    if (!model.canSplit) {
        ui.toast("You already have the most panes this screen can hold")
        return
    }
    ui.launch {
        val side = ui.screen<Any>(Enter.FADE, transparent = true) { SplitPicker(paneId, null) } as? SplitSide ?: return@launch
        model.splitPane(paneId, side.axis, url = url, secure = secure, before = side.before)
    }
}

/**
 * Moves [tab] to another pane: tap a pane on the map, or a side to open a new
 * pane there. The same picker as Split screen in the menu.
 */
fun AppState.showMovePicker(tab: BrowserTab, fromPane: String) {
    if (!model.canSplit && !model.multiPane) return
    ui.launch {
        when (val pick = ui.screen<Any>(Enter.FADE, transparent = true) { SplitPicker(fromPane, tab) }) {
            is SplitSide -> model.moveTabToNewPane(tab.id, fromPane, pick.axis, pick.before)
            is String -> model.showTab(tab.id, pick)
            else -> {}
        }
    }
}

private const val PREVIEW = "preview"

@Composable
private fun OverlayScope.SplitPicker(paneId: String, moving: BrowserTab?) {
    val app = LocalApp.current
    val model = app.model
    var hot by remember { mutableStateOf<SplitSide?>(null) }
    var hotPane by remember { mutableStateOf<String?>(null) }
    var picked by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val canSplit = model.canSplit
    val canMove = moving != null && model.multiPane
    val names = remember { Layouts.positionNames(model.root) }

    fun pick(side: SplitSide) {
        if (picked) return
        picked = true
        hot = side
        scope.launch {
            delay(380)
            close(side)
        }
    }
    fun pickPane(id: String) {
        if (picked) return
        picked = true
        hotPane = id
        scope.launch {
            delay(260)
            close(id)
        }
    }
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)) }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = enter.value }
            .background(Color.Black.copy(alpha = 0.6f))
            .clickable(remember { MutableInteractionSource() }, null) { close(null) }
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(12.dp),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val fullW = maxWidth
            val fullH = maxHeight
            val band = (maxHeight * 0.18f).coerceIn(80.dp, 150.dp)
            val side = (maxWidth * 0.2f).coerceIn(76.dp, 180.dp)
            val gap = 10.dp
            val middle = maxHeight - band * 2 - gap * 2
            val ratio = maxWidth / maxHeight
            if (canSplit) {
                for (s in SplitSide.entries) {
                    val m = when (s) {
                        SplitSide.TOP -> Modifier.fillMaxWidth().height(band)
                        SplitSide.BOTTOM -> Modifier.fillMaxWidth().height(band).align(Alignment.BottomCenter)
                        SplitSide.LEFT -> Modifier.offset(y = band + gap).size(side, middle)
                        SplitSide.RIGHT -> Modifier.align(Alignment.TopEnd).offset(y = band + gap).size(side, middle)
                    }
                    val slide = when (s) {
                        SplitSide.TOP -> Offset(0f, -1f); SplitSide.BOTTOM -> Offset(0f, 1f)
                        SplitSide.LEFT -> Offset(-1f, 0f); SplitSide.RIGHT -> Offset(1f, 0f)
                    }
                    Zone(
                        s, hot,
                        m.graphicsLayer {
                            translationX = slide.x * (1f - enter.value) * 80f
                            translationY = slide.y * (1f - enter.value) * 80f
                        },
                        onHover = { if (!picked) hot = it },
                    ) { pick(it) }
                }
            }
            Column(
                Modifier.align(Alignment.Center).padding(horizontal = if (canSplit) side + gap else 0.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val availW = fullW - (if (canSplit) (side + gap) * 2 else 0.dp) - 16.dp
                val availH = (if (canSplit) middle else fullH) * 0.62f
                var mapW = availW
                var mapH = mapW / ratio
                if (mapH > availH) { mapH = availH; mapW = mapH * ratio }
                LayoutMap(
                    paneId, moving, hot, hotPane, canMove, names,
                    Modifier.size(mapW, mapH).graphicsLayer {
                        val k = 0.85f + 0.15f * enter.value
                        scaleX = k; scaleY = k
                    },
                    onPane = { pickPane(it) },
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    when {
                        hotPane != null -> "Showing it in the ${names[hotPane]?.lowercase() ?: "pane"} pane"
                        hot != null -> "New pane on the ${hot?.label?.lowercase()}"
                        moving != null && canMove && canSplit -> "Tap a pane to move this tab there, or a side for a new pane"
                        moving != null && canMove -> "Tap a pane to move this tab there"
                        else -> "Where should the new pane go?"
                    },
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Press and hold a side to see it first. Tap outside to cancel.",
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.7f),
                )
            }
        }
    }
}

/**
 * A small picture of the panes as they are now. While a side is held it
 * plays the split, so the new pane grows out of the pane you started from.
 */
@Composable
private fun LayoutMap(
    paneId: String,
    moving: BrowserTab?,
    hot: SplitSide?,
    hotPane: String?,
    canMove: Boolean,
    names: Map<String, String>,
    modifier: Modifier,
    onPane: (String) -> Unit,
) {
    val app = LocalApp.current
    val model = app.model
    val cs = MaterialTheme.colorScheme
    val base = remember { Layouts.rects(model.root) }
    val source = base[paneId] ?: FRect(0.0, 0.0, 1.0, 1.0)
    var lastSide by remember { mutableStateOf<SplitSide?>(null) }
    if (hot != null) lastSide = hot
    val target = remember(hot) {
        hot?.let { Layouts.rects(Layouts.split(Layouts.copy(model.root), paneId, PREVIEW, it.axis, it.before)) } ?: base
    }
    // The new pane starts as a thin line on the held side of the source pane.
    fun seed(side: SplitSide?): FRect = when (side) {
        SplitSide.LEFT -> FRect(source.left, source.top, 0.0, source.height)
        SplitSide.RIGHT -> FRect(source.left + source.width, source.top, 0.0, source.height)
        SplitSide.TOP -> FRect(source.left, source.top, source.width, 0.0)
        SplitSide.BOTTOM, null -> FRect(source.left, source.top + source.height, source.width, 0.0)
    }
    var from by remember { mutableStateOf(base) }
    val shownRef = remember { arrayOf(base) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(target) {
        from = shownRef[0]
        progress.snapTo(0f)
        progress.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow))
    }
    val p = progress.value
    val ids = (target.keys + from.keys).distinct()
    val shown = ids.associateWith { id ->
        val a = from[id] ?: seed(lastSide)
        val b = target[id] ?: seed(lastSide)
        lerpRect(a, b, p)
    }
    shownRef[0] = shown

    BoxWithConstraints(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(cs.surface.copy(alpha = 0.95f))
            .border(1.dp, cs.outlineVariant, RoundedCornerShape(18.dp))
            .padding(5.dp),
    ) {
        val w = maxWidth
        val h = maxHeight
        for (id in ids) {
            val r = shown[id] ?: continue
            if (r.width < 0.004 || r.height < 0.004) continue
            val isPreview = id == PREVIEW
            val isSource = id == paneId
            val isHotPane = id == hotPane
            val bg = when {
                isPreview -> cs.primary
                isHotPane -> cs.primary
                isSource -> cs.secondaryContainer
                else -> cs.surfaceContainerHighest
            }
            val fg = when {
                isPreview || isHotPane -> cs.onPrimary
                isSource -> cs.onSecondaryContainer
                else -> cs.onSurfaceVariant
            }
            val label = when {
                isPreview -> "New pane"
                isSource && moving != null -> "Now here"
                isSource -> "This pane"
                else -> names[id] ?: "Pane"
            }
            val tappable = canMove && !isSource && !isPreview
            Box(
                Modifier
                    .offset(w * r.left.toFloat(), h * r.top.toFloat())
                    .size(w * r.width.toFloat(), h * r.height.toFloat())
                    .padding(3.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(bg)
                    .then(
                        if (tappable) Modifier.border(2.dp, cs.primary.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                            .clickable { onPane(id) } else Modifier,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                val tab = if (isPreview || model.tabById(model.paneTabs[id]) == null) null else model.tabInPane(id)
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(4.dp)) {
                    if (isPreview) Icon(Icons.Rounded.Add, null, Modifier.size(18.dp), tint = fg)
                    else if (tab != null) SiteIcon(tab.url, 16.dp, tab.favicon, tab.title)
                    Text(
                        label,
                        style = MaterialTheme.typography.labelSmall,
                        color = fg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

private fun lerpRect(a: FRect, b: FRect, t: Float): FRect {
    fun l(x: Double, y: Double) = x + (y - x) * t
    return FRect(l(a.left, b.left), l(a.top, b.top), l(a.width, b.width), l(a.height, b.height))
}

@Composable
private fun Zone(side: SplitSide, hot: SplitSide?, modifier: Modifier, onHover: (SplitSide?) -> Unit, onPick: (SplitSide) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val isHot = hot == side
    val bg by animateColorAsState(if (isHot) cs.primary else cs.primaryContainer.copy(alpha = 0.88f), tween(140), label = "zone")
    val scale by animateFloatAsState(if (isHot) 1.03f else 1f, spring(dampingRatio = 0.6f), label = "zoneScale")
    val fg = if (isHot) cs.onPrimary else cs.onPrimaryContainer
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(28.dp))
            .background(bg)
            .border(2.dp, cs.primary.copy(alpha = if (isHot) 1f else 0.5f), RoundedCornerShape(28.dp))
            .semantics { contentDescription = "New pane on the ${side.label.lowercase()}" }
            .pointerInput(side) {
                detectTapGestures(
                    onPress = {
                        onHover(side)
                        if (!tryAwaitRelease()) onHover(null)
                    },
                    onTap = { onPick(side) },
                )
            },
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
