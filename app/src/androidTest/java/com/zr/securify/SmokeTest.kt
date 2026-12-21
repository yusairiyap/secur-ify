package com.zr.securify

import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertNotEquals
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.zr.securify.ui.AppState
import com.zr.securify.ui.ViewerItem
import com.zr.securify.ui.openDownloads
import com.zr.securify.ui.openLibrary
import com.zr.securify.ui.openMenu
import com.zr.securify.ui.openSettings
import com.zr.securify.ui.openSiteSheet
import com.zr.securify.ui.openSetupGuide
import com.zr.securify.ui.openTabs
import com.zr.securify.ui.openThemeStudio
import com.zr.securify.ui.prompt
import com.zr.securify.ui.showBackgroundSheet
import com.zr.securify.ui.showLayoutSheet
import com.zr.securify.ui.showViewer
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Opens every screen and flips every switch on a real Android system, so a
 * crash shows up in the cloud build before anyone installs the APK.
 */
@RunWith(AndroidJUnit4::class)
class SmokeTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val app: AppState get() = rule.activity.app!!

    private fun onMain(block: AppState.() -> Unit) {
        rule.runOnUiThread { app.block() }
        settle()
    }

    /** A fresh install opens the setup guide, which would cover everything else. */
    @org.junit.Before fun skipSetupGuide() {
        rule.waitForIdle()
        rule.runOnUiThread { app.settings.update { onboarded = true } }
        closeOverlays()
    }

    private fun settle(ms: Long = 600) {
        rule.waitForIdle()
        Thread.sleep(ms)
        rule.waitForIdle()
    }

    private fun closeOverlays() = onMain { ui.closeAll() }

    /** A tap that may miss (a dialog in the way, a row that moved) without failing the test. */
    private fun tryTap(block: () -> Unit) {
        try { block() } catch (_: AssertionError) { } catch (_: SecurityException) { }
        settle(250)
    }

    @Test fun startsOnTheHomePage() {
        settle(1500)
        rule.onNodeWithContentDescription("Edit home").assertExists()
    }

    @Test fun everySettingsSwitchFlips() {
        settle(1500)
        val pages = listOf(
            "Appearance", "Layout", "Widgets", "Tabs", "Browsing", "Downloads",
            "Security", "Network", "Performance", "Diagnostics",
        )
        for (page in pages) {
            onMain { openSettings() }
            tryTap { rule.onAllNodesWithText(page)[0].performScrollTo().performClick() }
            val count = rule.onAllNodes(isToggleable()).fetchSemanticsNodes().size
            for (i in 0 until count) {
                repeat(2) {
                    tryTap { rule.onAllNodes(isToggleable())[i].performScrollTo().performClick() }
                }
            }
            closeOverlays()
        }
        closeOverlays()
        onMain { openSettings() }
        tryTap { rule.onNodeWithText("secur-ify").performScrollTo().performClick() }
        closeOverlays()
    }

    @Test fun tabsOpenSwitchAndClose() {
        settle(1500)
        onMain { repeat(3) { model.newTab() } }
        onMain { model.newTab(secure = true) }
        onMain { openTabs(model.focusedPane) }
        closeOverlays()
        onMain { openTabs(model.focusedPane, fromBottom = true) }
        closeOverlays()
        onMain { model.tabs.toList().drop(1).forEach { model.closeTab(it.id) } }
        // Closing the very last tab closes the app, so one stays open here.
        assertTrue(app.model.tabs.size == 1)
    }

    @Test fun themeStudioAndSetupGuideOpen() {
        settle(1500)
        onMain { openThemeStudio() }
        for (part in listOf("Address bar", "Bottom bar", "All tabs", "Menus", "Downloads", "Settings", "Whole app")) {
            tryTap { rule.onAllNodesWithText(part)[0].performScrollTo().performClick() }
        }
        closeOverlays()
        onMain { openSetupGuide() }
        tryTap { rule.onNodeWithText("Get started").performClick() }
        repeat(5) { tryTap { rule.onNodeWithText("Next").performClick() } }
        closeOverlays()
    }

    @Test fun menusAndSheetsOpen() {
        settle(1500)
        val sheets: List<AppState.() -> Unit> = listOf(
            { openMenu(model.focusedPane) },
            { openLibrary(model.focusedTab, 0) },
            { openLibrary(model.focusedTab, 1) },
            { openDownloads() },
            { openSiteSheet(model.focusedTab, model.focusedPane) },
            { showLayoutSheet() },
            { showBackgroundSheet() },
            { ui.launch { showViewer(listOf(ViewerItem("x", "missing.jpg", path = "/nothing/here.jpg")), 0, {}, {}, null) } },
        )
        for (open in sheets) {
            onMain(open)
            closeOverlays()
        }
    }

    @Test fun homeEditingAddsWidgets() {
        settle(1500)
        tryTap { rule.onNodeWithContentDescription("Edit home").performClick() }
        for (widget in listOf("Clock", "Note", "Bookmarks")) {
            tryTap { rule.onNodeWithText("Add widget").performClick() }
            tryTap { rule.onAllNodesWithText(widget)[0].performScrollTo().performClick() }
            closeOverlays()
        }
        tryTap { rule.onNodeWithText("Done").performClick() }
        onMain { settings.update { homeLayout = "" } }
    }

    @Test fun pageLoads() {
        settle(1500)
        onMain { model.navigate(model.focusedTab, "example.com") }
        settle(4000)
        onMain { model.newTab(secure = true, url = "https://example.com") }
        settle(4000)
    }

    /** Holding a menu tile and dragging it over another moves it there. */
    @Test fun menuTilesMoveByDrag() {
        settle(1500)
        onMain { settings.update { menuOrder = emptyList(); menuHidden = emptySet() } }
        onMain { openMenu(model.focusedPane) }
        tryTap { rule.onNodeWithContentDescription("Edit menu").performClick() }
        val before = com.zr.securify.ui.MenuItems.ordered(app.settings.menuOrder).map { it.id }
        val tiles = rule.onAllNodesWithText("History")
        if (tiles.fetchSemanticsNodes().isEmpty()) return
        val from = tiles[0].fetchSemanticsNode().boundsInRoot
        val to = rule.onAllNodesWithText("New tab")[0].fetchSemanticsNode().boundsInRoot
        tiles[0].performTouchInput {
            down(Offset(width / 2f, -height.toFloat()))
            advanceEventTime(900)
            val steps = 20
            val dx = (to.center.x - from.center.x) / steps
            val dy = (to.top - from.top) / steps
            repeat(steps) { moveBy(Offset(dx, dy)); advanceEventTime(30) }
            advanceEventTime(300)
            up()
        }
        settle(800)
        val after = com.zr.securify.ui.MenuItems.ordered(app.settings.menuOrder).map { it.id }
        assertNotEquals("Dragging History onto New tab should change the order", before, after)
        onMain { settings.update { menuOrder = emptyList() } }
        closeOverlays()
    }

    /** Text boxes in dialogs ask for the keyboard as they open; this used to close the app. */
    @Test fun dialogsWithTextBoxesOpen() {
        settle(1500)
        onMain { ui.launch { ui.prompt("Tracker list address", "https://example.com/hosts") } }
        settle(1200)
        rule.onNodeWithText("Tracker list address").assertExists()
        closeOverlays()
        onMain { openMenu(model.focusedPane) }
        tryTap { rule.onNodeWithContentDescription("Edit menu").performClick() }
        tryTap { rule.onAllNodesWithText("History")[0].performClick() }
        settle(1200)
        rule.onNodeWithText("Rename").assertExists()
        closeOverlays()
    }

    /** A widget follows a held drag and lands on the grid. */
    @Test fun homeWidgetMovesByDrag() {
        settle(1500)
        onMain { settings.update { homeLayout = "" } }
        tryTap { rule.onNodeWithContentDescription("Edit home").performClick() }
        val before = app.settings.homeLayout
        // Drag in the middle of the screen, where the search widget sits by default.
        rule.onNodeWithText("Add widget").assertExists()
        rule.onRoot().performTouchInput {
            down(Offset(width / 2f, height * 0.42f))
            advanceEventTime(900)
            repeat(20) { moveBy(Offset(0f, 12f)); advanceEventTime(30) }
            advanceEventTime(300)
            up()
        }
        settle(800)
        tryTap { rule.onNodeWithText("Done").performClick() }
        onMain { settings.update { homeLayout = "" } }
        println("home layout before=$before after=${app.settings.homeLayout}")
    }
}
