package com.zr.securify

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.zr.securify.ui.AppState
import com.zr.securify.ui.editShortcut
import com.zr.securify.ui.openDownloads
import com.zr.securify.ui.openLibrary
import com.zr.securify.ui.openMenu
import com.zr.securify.ui.openOmnibox
import com.zr.securify.ui.openSettings
import com.zr.securify.ui.openSiteSheet
import com.zr.securify.ui.openTabs
import com.zr.securify.ui.showBackgroundSheet
import com.zr.securify.ui.showLayoutSheet
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Walks every screen in dark and light theme and saves a screenshot of each
 * to /data/local/tmp/shots, which the build uploads for checking by eye.
 */
@RunWith(AndroidJUnit4::class)
class ScreenshotTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val app: AppState get() = rule.activity.app!!
    private var n = 0
    private var theme = ""

    private fun settle(ms: Long = 900) {
        rule.waitForIdle()
        Thread.sleep(ms)
        rule.waitForIdle()
    }

    private fun onMain(block: AppState.() -> Unit) {
        rule.runOnUiThread { app.block() }
        settle()
    }

    private fun shell(cmd: String) {
        val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(cmd)
        android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes() }
    }

    private fun shot(name: String) {
        settle()
        n++
        shell("mkdir -p /data/local/tmp/shots")
        shell("screencap -p /data/local/tmp/shots/$theme-${"%02d".format(n)}-$name.png")
    }

    private fun tryTap(block: () -> Unit) {
        try { block() } catch (_: AssertionError) { } catch (_: IllegalStateException) { }
        settle(500)
    }

    private fun close() = onMain { ui.closeAll() }

    @Test(timeout = 15 * 60_000) fun everyScreen() {
        settle(2000)
        for ((mode, label) in listOf(2 to "dark", 1 to "light")) {
            theme = label
            n = 0
            onMain { settings.update { themeMode = mode } }
            shot("home")

            tryTap { rule.onNodeWithContentDescription("Edit home").performClick() }
            shot("home-editing")
            tryTap { rule.onNodeWithText("Add widget").performClick() }
            shot("add-widget")
            tryTap { rule.onAllNodesWithText("Clock")[0].performClick() }
            tryTap { rule.onNodeWithText("Add widget").performClick() }
            tryTap { rule.onAllNodesWithText("Bookmarks")[0].performScrollTo().performClick() }
            shot("home-with-widgets")
            tryTap { rule.onNodeWithText("Done").performClick() }
            shot("home-done")
            onMain { settings.update { homeLayout = "" } }

            onMain { openMenu(model.focusedPane) }
            shot("menu")
            tryTap { rule.onNodeWithContentDescription("Edit menu").performClick() }
            shot("menu-edit")
            close()

            onMain { editShortcut(null) }
            shot("shortcut-dialog")
            close()

            onMain { openOmnibox(model.focusedTab) }
            shot("omnibox")
            close()

            onMain { repeat(3) { model.newTab(show = false) }; model.newTab(secure = true, show = false) }
            onMain { openTabs(model.focusedPane) }
            shot("tabs")
            close()

            onMain { openSettings() }
            shot("settings")
            val pages = listOf(
                "Security", "Network", "Pages", "Look and search", "Toolbar, menu and panes",
                "Speed and display", "Tabs and history", "Downloads", "Diagnostics",
            )
            for (page in pages) {
                close()
                onMain { openSettings() }
                tryTap { rule.onAllNodesWithText(page)[0].performScrollTo().performClick() }
                shot("settings-" + page.lowercase().replace(Regex("[^a-z]+"), "-"))
            }
            close()
            onMain { openSettings() }
            tryTap { rule.onNodeWithText("What each protection does", substring = true).performScrollTo().performClick() }
            shot("privacy-guide")
            close()

            onMain { openLibrary(model.focusedTab, 0) }
            shot("bookmarks")
            close()
            onMain { openLibrary(model.focusedTab, 1) }
            shot("history")
            close()
            onMain { openDownloads() }
            shot("downloads")
            close()
            onMain { showLayoutSheet() }
            shot("layouts")
            close()
            onMain { showBackgroundSheet() }
            shot("background")
            close()

            onMain { model.navigate(model.focusedTab, "example.com") }
            settle(4000)
            shot("page")
            onMain { openSiteSheet(model.focusedTab, model.focusedPane) }
            settle(2000)
            shot("site-sheet")
            close()
            onMain { openMenu(model.focusedPane) }
            shot("menu-on-page")
            close()
            onMain { model.tabs.toList().drop(1).forEach { model.closeTab(it.id) }; model.goHome(model.focusedTab) }
        }
    }
}
