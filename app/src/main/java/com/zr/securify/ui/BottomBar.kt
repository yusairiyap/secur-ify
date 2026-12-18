package com.zr.securify.ui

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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
            .background(App.colors.bar)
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
            IconButton(onClick = { model.native.tab("back", tab.id) }, enabled = tab.canBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
            }
            IconButton(onClick = { model.goHome(tab) }, enabled = !tab.showHome) {
                Icon(if (tab.showHome) Icons.Rounded.Home else Icons.Outlined.Home, "Home")
            }
            Box(
                Modifier
                    .size(56.dp, 40.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(cs.primaryContainer)
                    .combinedClickable(
                        onClickLabel = "New tab",
                        onLongClickLabel = "New secure tab",
                        onClick = { model.newTab(secure = false, pane = paneId) },
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            model.newTab(secure = true, pane = paneId)
                            app.ui.toast("New secure tab")
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Add, "New tab", tint = cs.onPrimaryContainer) }
            TabsButton(paneId, cs.onSurface, fromBottom = true)
            IconButton(onClick = { app.openMenu(paneId) }) {
                Icon(Icons.Rounded.MoreVert, "Menu", tint = cs.onSurface)
            }
        }
    }
}

/** The tab count; opens the tab overview. */
@Composable
fun TabsButton(paneId: String, fg: Color, fromBottom: Boolean = false) {
    val app = LocalApp.current
    val count = app.model.tabs.size
    IconButton(onClick = { app.openTabs(paneId, fromBottom) }) {
        AnimatedContent(
            count,
            transitionSpec = { (scaleIn() + fadeIn()) togetherWith (scaleOut() + fadeOut()) },
            label = "tabs",
        ) { n ->
            Box(
                Modifier.size(24.dp).border(2.dp, fg, RoundedCornerShape(7.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (n > 99) ":)" else "$n",
                    color = fg, fontSize = 12.sp, fontWeight = FontWeight.Bold, lineHeight = 12.sp,
                )
            }
        }
    }
}
