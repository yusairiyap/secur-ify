package com.zr.securify.ui

import com.zr.securify.data.ThemeArea
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.securify.core.App
import com.zr.securify.core.isTablet
import kotlin.math.abs

/** Swipes the address bar or bottom bar to the next or previous tab. */
fun AppState.swipeTabs(paneId: String, velocity: Float, haptics: HapticFeedback) {
    if (abs(velocity) < 250) return
    val moved = model.swipeTab(paneId, if (velocity < 0) 1 else -1)
    haptics.performHapticFeedback(if (moved) HapticFeedbackType.TextHandleMove else HapticFeedbackType.LongPress)
}

@Composable
fun bottomBarShown(): Boolean = LocalApp.current.settings.bottomBar && !isTablet()

/**
 * The toolbar at the bottom of the screen on phones, when it's turned on:
 * Back, Home, New tab, tabs and the menu, for the pane in focus.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BottomToolbar() {
    val app = LocalApp.current
    val model = app.model
    val paneId = model.focusedPane
    val tab = model.tabInPane(paneId)
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    Column(
        Modifier
            .fillMaxWidth()
            .areaBackground(ThemeArea.BOTTOM)
            .flings(
                onHorizontal = if (app.settings.swipeTabs) { v -> app.swipeTabs(paneId, v, haptics) } else null,
                onVertical = { v -> if (v < -350) app.openTabs(paneId, fromBottom = true) },
            ),
    ) {
        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
        Row(
            Modifier.fillMaxWidth().height(63.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { model.native.tab("back", tab.id) }, enabled = tab.canBack, onMenu = { app.showButtonMenu("back", paneId, tab, it) }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
            }
            IconButton(onClick = { model.goHome(tab) }, enabled = !tab.showHome, onMenu = { app.showButtonMenu("home", paneId, tab, it) }) {
                Icon(if (tab.showHome) Icons.Rounded.Home else Icons.Outlined.Home, "Home")
            }
            Box(
                Modifier
                    .size(56.dp, 40.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(cs.primaryContainer)
                    .rightHold {
                        model.newTab(secure = !tab.secure, pane = paneId)
                        app.ui.toast(if (!tab.secure) "New secure tab" else "New normal tab")
                    }
                    .combinedClickable(
                        onClickLabel = "New tab",
                        onLongClickLabel = if (tab.secure) "New normal tab" else "New secure tab",
                        // Same mode as the tab you're on; a hold opens the other kind.
                        onClick = { model.newTab(pane = paneId) },
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            val secure = !tab.secure
                            model.newTab(secure = secure, pane = paneId)
                            app.ui.toast(if (secure) "New secure tab" else "New normal tab")
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Add, "New tab", tint = cs.onPrimaryContainer) }
            TabsButton(paneId, cs.onSurface, fromBottom = true)
            var menuAt by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
            Box {
                IconButton(
                    onClick = { app.openMenu(paneId, androidx.compose.ui.geometry.Offset(menuAt.right - 8f, menuAt.top + 6f)) },
                    modifier = Modifier.onGloballyPositioned { menuAt = it.boundsInRoot() },
                    onMenu = { app.showButtonMenu(BarSpot.MENU, paneId, tab, it) },
                ) {
                    Icon(Icons.Rounded.MoreVert, "Menu", tint = cs.onSurface)
                }
                NotesInMenu(tab)
            }
        }
    }
}

/** The tab count; opens the tab overview. */
@Composable
fun TabsButton(paneId: String, fg: Color, fromBottom: Boolean = false) {
    val app = LocalApp.current
    // With split panes each pane counts only its own tabs, the ones its tab list shows.
    // One that's still flying here counts once it lands.
    val count = ((if (app.model.multiPane) app.model.tabsIn(paneId).size else app.model.tabs.size) - app.flights.inAir(paneId.takeIf { app.model.multiPane })).coerceAtLeast(1)
    androidx.compose.runtime.DisposableEffect(paneId) { onDispose { app.flights.counters.remove(paneId) } }
    // The number rolls up or down. A tab that flew here from a link also makes the counter
    // swell and light up for a moment as it takes the tab in.
    val swell = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(1f) }
    val glow = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    val landings = app.flights.landings[paneId] ?: 0
    var seen by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(landings) }
    androidx.compose.runtime.LaunchedEffect(landings) {
        if (landings <= seen) return@LaunchedEffect
        seen = landings
        launch {
            glow.animateTo(1f, androidx.compose.animation.core.tween(90))
            glow.animateTo(0f, androidx.compose.animation.core.tween(600))
        }
        swell.animateTo(1.28f, androidx.compose.animation.core.tween(110, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
        swell.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 380f))
    }
    val accent = App.colors.primary
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    IconButton(
        onClick = { app.openTabs(paneId, fromBottom) },
        modifier = Modifier.onGloballyPositioned { app.flights.counters[paneId] = it.boundsInRoot() },
        // Hold it for a new tab, like Chrome's tab button.
        onLongClick = {
            haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            app.model.newTab(pane = paneId)
        },
        onMenu = { app.showButtonMenu(BarSpot.TABS, paneId, app.model.tabInPane(paneId), it) },
    ) {
        Box(
            Modifier.size(24.dp)
                .graphicsLayer { scaleX = swell.value; scaleY = swell.value }
                .background(accent.copy(alpha = 0.35f * glow.value), RoundedCornerShape(7.dp))
                .border(2.dp, androidx.compose.ui.graphics.lerp(fg, accent, glow.value), RoundedCornerShape(7.dp)),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                count,
                transitionSpec = {
                    val up = targetState > initialState
                    (androidx.compose.animation.slideInVertically { if (up) it else -it } + fadeIn()) togetherWith
                        (androidx.compose.animation.slideOutVertically { if (up) -it else it } + fadeOut())
                },
                label = "tabs",
            ) { n ->
                Text(
                    if (n > 99) ":)" else "$n",
                    color = fg, fontSize = 12.sp, fontWeight = FontWeight.Bold, lineHeight = 12.sp,
                )
            }
        }
    }
}
