package com.zr.securify.web

import android.content.Context
import android.graphics.Rect
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.webkit.WebView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout

/** A button of the app's own in the menu over selected text. [order] 0 comes before the page's own buttons. */
class TextButton(val id: Int, val order: Int, val label: String, val onTap: () -> Unit)

/**
 * The page. The menu over selected text also gets the app's own [buttons]. [onTextMenu] runs each
 * time that menu opens for a new selection.
 */
class PageView(
    context: Context, private val buttons: () -> List<TextButton>, private val onTextMenu: () -> Unit,
) : WebView(context) {
    private var textMenu: ActionMode? = null

    override fun startActionMode(callback: ActionMode.Callback, type: Int): ActionMode? {
        if (type != ActionMode.TYPE_FLOATING) return super.startActionMode(callback, type)
        val mode = super.startActionMode(WithButtons(callback, buttons()), type)
        textMenu = mode
        if (mode != null) onTextMenu()
        return mode
    }

    /** Puts the menu over selected text away. The page lets go of the selection too. */
    fun closeTextMenu() {
        textMenu?.finish()
        textMenu = null
    }

    private inner class WithButtons(private val own: ActionMode.Callback, private val extra: List<TextButton>) : ActionMode.Callback2() {
        override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
            val ok = own.onCreateActionMode(mode, menu)
            add(menu)
            return ok
        }

        override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
            val changed = own.onPrepareActionMode(mode, menu)
            // The page's own menu is emptied and filled again whenever the selection changes.
            return add(menu) || changed
        }

        private fun add(menu: Menu): Boolean {
            val missing = extra.filter { menu.findItem(it.id) == null }
            for (b in missing) menu.add(Menu.NONE, b.id, b.order, b.label).setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
            return missing.isNotEmpty()
        }

        override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
            val b = extra.firstOrNull { it.id == item.itemId } ?: return own.onActionItemClicked(mode, item)
            b.onTap()
            return true
        }

        override fun onDestroyActionMode(mode: ActionMode) {
            if (textMenu === mode) textMenu = null
            own.onDestroyActionMode(mode)
        }

        override fun onGetContentRect(mode: ActionMode, view: View, outRect: Rect) {
            if (own is ActionMode.Callback2) own.onGetContentRect(mode, view, outRect) else super.onGetContentRect(mode, view, outRect)
        }
    }

    companion object {
        const val INSPECT = 0x5F1D
        const val TRANSLATE = 0x5F1E
    }
}

/** Pull to refresh for fingers only: dragging down with a mouse selects text. */
class PullRefresh(context: Context, private val busy: () -> Boolean) : SwipeRefreshLayout(context) {
    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (busy() || ev.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE) return false
        return super.onInterceptTouchEvent(ev)
    }
}
