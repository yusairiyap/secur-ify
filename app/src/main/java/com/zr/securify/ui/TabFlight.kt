package com.zr.securify.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.UrlUtil
import kotlin.math.roundToInt

/** Tabs opened in the background, each shown flying into the tab counter. */
@Stable
class TabFlights {
    val list = mutableStateListOf<Pair<Long, BrowserTab>>()
    private var seq = 0L
    /** Where the tab counter sits on screen, if it's showing. */
    var target by mutableStateOf<Rect?>(null)

    fun launch(tab: BrowserTab) {
        list.add(++seq to tab)
    }
}

/**
 * A small card for the new tab rises from the middle of the screen, shrinks and
 * drops into the tab counter, which then bounces and counts up.
 */
@Composable
fun TabFlightLayer(flights: TabFlights) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        for ((id, tab) in flights.list.toList()) key(id) {
            Flight(tab, Offset(w / 2f, h * 0.45f), flights.target?.center ?: Offset(w - 60f, 60f)) {
                flights.list.removeAll { it.first == id }
            }
        }
    }
}

@Composable
private fun Flight(tab: BrowserTab, from: Offset, to: Offset, done: () -> Unit) {
    val t = remember { Animatable(0f) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(Unit) {
        t.animateTo(1f, tween(720, easing = FastOutSlowInEasing))
        done()
    }
    val density = LocalDensity.current
    val lift = with(density) { 40.dp.toPx() }
    Box(
        Modifier
            .onSizeChanged { size = it }
            .offset {
                val p = t.value
                // A gentle arc: up a little first, then across and into the counter.
                val x = from.x + (to.x - from.x) * p
                val y = from.y + (to.y - from.y) * p - lift * 4f * p * (1f - p)
                IntOffset((x - size.width / 2f).roundToInt(), (y - size.height / 2f).roundToInt())
            }
            .graphicsLayer {
                val p = t.value
                val k = if (p < 0.15f) 0.8f + p / 0.15f * 0.2f else 1f - (p - 0.15f) / 0.85f * 0.85f
                scaleX = k
                scaleY = k
                alpha = if (p > 0.85f) (1f - p) / 0.15f else 1f
            },
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 8.dp,
        ) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp).widthIn(max = 240.dp), verticalAlignment = Alignment.CenterVertically) {
                SiteIcon(tab.shownUrl, 22.dp, title = tab.shownTitle)
                Spacer(Modifier.width(10.dp))
                Text(
                    tab.shownTitle.ifEmpty { UrlUtil.host(tab.shownUrl).ifEmpty { "New tab" } },
                    maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
