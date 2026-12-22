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

/** The page. With the developer tools on, the menu over selected text gets an Inspect button. */
class PageView(context: Context, private val inspect: () -> Unit) : WebView(context) {
    override fun startActionMode(callback: ActionMode.Callback, type: Int): ActionMode? =
        super.startActionMode(if (Prefs.devTools && type == ActionMode.TYPE_FLOATING) WithInspect(callback, inspect) else callback, type)

    private class WithInspect(private val own: ActionMode.Callback, private val inspect: () -> Unit) : ActionMode.Callback2() {
        override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
            val ok = own.onCreateActionMode(mode, menu)
            add(menu)
            return ok
        }

        override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
            val changed = own.onPrepareActionMode(mode, menu)
            // The page's own menu is emptied and filled again whenever the selection changes.
            if (menu.findItem(INSPECT) == null) { add(menu); return true }
            return changed
        }

        private fun add(menu: Menu) {
            menu.add(Menu.NONE, INSPECT, 200, "Inspect")
        }

        override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
            if (item.itemId != INSPECT) return own.onActionItemClicked(mode, item)
            inspect()
            mode.finish()
            return true
        }

        override fun onDestroyActionMode(mode: ActionMode) = own.onDestroyActionMode(mode)

        override fun onGetContentRect(mode: ActionMode, view: View, outRect: Rect) {
            if (own is ActionMode.Callback2) own.onGetContentRect(mode, view, outRect) else super.onGetContentRect(mode, view, outRect)
        }
    }

    private companion object {
        const val INSPECT = 0x5F1D
    }
}

/** Pull to refresh for fingers only: dragging down with a mouse selects text. */
class PullRefresh(context: Context, private val busy: () -> Boolean) : SwipeRefreshLayout(context) {
    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (busy() || ev.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE) return false
        return super.onInterceptTouchEvent(ev)
    }
}
