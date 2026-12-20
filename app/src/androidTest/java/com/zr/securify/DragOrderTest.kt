package com.zr.securify

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.zr.securify.ui.AppState
import com.zr.securify.ui.MenuItems
import com.zr.securify.ui.openMenu
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A tile dragged onto another tile's place lands in exactly that place, in the
 * menu editor and in the home shortcuts.
 */
@RunWith(AndroidJUnit4::class)
class DragOrderTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val app: AppState get() = rule.activity.app!!

    private fun settle(ms: Long = 600) {
        rule.waitForIdle()
        Thread.sleep(ms)
        rule.waitForIdle()
    }

    private fun onMain(block: AppState.() -> Unit) {
        rule.runOnUiThread { app.block() }
        settle()
    }

    /** Holds the finger on [from], then slides it to [to], both in root pixels. */
    private fun drag(from: Offset, to: Offset) {
        rule.onRoot().performTouchInput {
            down(from)
            advanceEventTime(900)
            val steps = 24
            val d = (to - from) / steps.toFloat()
            repeat(steps) { moveBy(d); advanceEventTime(30) }
            advanceEventTime(400)
            up()
        }
        settle(1200)
    }

    /**
     * Holds the finger on the tile labelled [fromText] and slides it onto [toText].
     * Sent through the tile's own node, so it also works inside a sheet's window.
     */
    private fun dragText(fromText: String, toText: String) {
        // Only the tiles inside the editor, so a tab named the same on a tablet's strip is never picked.
        fun inGrid(text: String) = rule.onAllNodes(hasText(text) and hasAnyAncestor(hasTestTag("menuEditGrid")))[0]
        println("matches for $toText: ${rule.onAllNodesWithText(toText).fetchSemanticsNodes().size}")
        val src = inGrid(fromText)
        val from = src.fetchSemanticsNode().boundsInRoot
        val to = inGrid(toText).fetchSemanticsNode().boundsInRoot.center
        src.performTouchInput {
            down(center)
            advanceEventTime(900)
            val steps = 24
            val d = (to - from.center) / steps.toFloat()
            repeat(steps) { moveBy(d); advanceEventTime(30) }
            advanceEventTime(400)
            up()
        }
        settle(1200)
    }

    private fun centreOf(text: String): Offset =
        rule.onAllNodesWithText(text)[0].fetchSemanticsNode().boundsInRoot.center

    @Test fun menuTileLandsWhereDropped() {
        settle(1500)
        onMain { settings.update { menuOrder = emptyList(); menuHidden = emptySet(); menuLabels = emptyMap() } }
        onMain { openMenu(model.focusedPane) }
        rule.onNodeWithContentDescription("Edit menu").performClick()
        settle(800)
        val visible = MenuItems.ordered(emptyList()).map { it.id }
        // History (index 4) onto Secure tab (index 1), then Pane layouts onto Split.
        dragText("History", "Secure tab")
        var order = MenuItems.ordered(app.settings.menuOrder).map { it.id }
        println("menu after first drag: $order")
        assertEquals("History should take Secure tab's place", 1, order.indexOf("history"))
        val splitAt = order.indexOf("split")
        dragText("Pane layouts", "Split")
        order = MenuItems.ordered(app.settings.menuOrder).map { it.id }
        println("menu after second drag: $order (from $visible)")
        assertEquals("Pane layouts should take Split's place", splitAt, order.indexOf("layouts"))
        onMain { settings.update { menuOrder = emptyList() }; ui.closeAll() }
    }

    @Test fun shortcutLandsWhereDropped() {
        settle(1500)
        val links = app.library.shortcuts.toList()
        if (links.size < 5) return
        val a = links[0]
        val b = links[3]
        drag(centreOf(a.title), centreOf(b.title))
        var order = app.library.shortcuts.map { it.title }
        println("shortcuts after first drag: $order")
        assertEquals("${a.title} should take ${b.title}'s place", 3, order.indexOf(a.title))
        val c = app.library.shortcuts[4]
        val d = app.library.shortcuts[1]
        drag(centreOf(c.title), centreOf(d.title))
        order = app.library.shortcuts.map { it.title }
        println("shortcuts after second drag: $order")
        assertEquals("${c.title} should take ${d.title}'s place", 1, order.indexOf(c.title))
    }
}
