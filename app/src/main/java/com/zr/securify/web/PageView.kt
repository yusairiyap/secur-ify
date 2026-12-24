package com.zr.securify.web

import android.content.Context
import android.graphics.Rect
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.webkit.WebView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.zr.securify.browser.BarSlide

/** A button of the app's own in the menu over selected text. [order] 0 comes before the page's own buttons. */
class TextButton(val id: Int, val order: Int, val label: String, val onTap: () -> Unit)

/** Spots the Translate that other apps and the phone add to the menu over selected text. */
object OtherTranslate {
    private val words = listOf(
        "translat", "terjemah", "翻译", "翻譯", "翻訳", "번역", "traduc", "traduz", "tradui", "übersetz", "перев", "перекла", "vertaal", "vertal",
        "çevir", "dịch", "แปล", "ترجم", "अनुवाद", "tłumacz", "översätt", "oversæt", "oversett", "käännä", "přelož", "fordít", "μετάφρ", "isalin", "תרגם", "תרגום",
    )

    fun named(label: CharSequence?): Boolean {
        val t = label?.toString()?.lowercase(java.util.Locale.ROOT) ?: return false
        return words.any { it in t }
    }
}

/**
 * The page. The menu over selected text also gets the app's own [buttons]. [onTextMenu] runs each
 * time that menu opens for a new selection. While [quiet], the menu stays out of sight until
 * [showTextMenu]. [awake] keeps the page running when it's out of sight, for media.
 */
class PageView(
    context: Context, private val buttons: () -> List<TextButton>, private val quiet: () -> Boolean,
    private val awake: () -> Boolean, private val onTextMenu: () -> Unit,
) : WebView(context) {
    private var textMenu: ActionMode? = null

    override fun startActionMode(callback: ActionMode.Callback, type: Int): ActionMode? {
        if (type != ActionMode.TYPE_FLOATING) return super.startActionMode(callback, type)
        val own = WithButtons(callback, buttons())
        val mode = if (quiet()) QuietMode(own) else super.startActionMode(own, type)
        textMenu = mode
        if (mode != null) onTextMenu()
        return mode
    }

    private fun startReal(callback: ActionMode.Callback): ActionMode? = super.startActionMode(callback, ActionMode.TYPE_FLOATING)

    /** Text is selected, with its menu kept out of sight. */
    val quietly: Boolean get() = (textMenu as? QuietMode)?.waiting == true

    /** Brings out the menu that was kept out of sight. */
    fun showTextMenu() { (textMenu as? QuietMode)?.show() }

    override fun onWindowVisibilityChanged(visibility: Int) =
        // A page told it's hidden pauses its video, and won't start it again without a touch.
        super.onWindowVisibilityChanged(if (visibility != View.VISIBLE && awake()) View.VISIBLE else visibility)

    /**
     * Stands in for the menu while text is translated right away. The page needs a menu to keep the
     * text selected, but the real one would flash up just before the translation.
     */
    private inner class QuietMode(private val callback: WithButtons) : ActionMode() {
        private var real: ActionMode? = null
        private var over = false
        private val items by lazy { android.widget.PopupMenu(context, this@PageView).menu }

        val waiting get() = !over && real == null

        fun show() {
            if (over || real != null) return
            real = startReal(callback)
        }

        override fun finish() {
            if (over) return
            over = true
            // The real one tells the page itself.
            real?.finish() ?: callback.onDestroyActionMode(this)
        }

        /** True when [mode] is the menu this one brought out. */
        fun owns(mode: ActionMode) = mode === real
        fun ended() { over = true }

        override fun invalidate() { real?.invalidate() }
        override fun invalidateContentRect() { real?.invalidateContentRect() }
        override fun hide(duration: Long) { real?.hide(duration) }
        override fun onWindowFocusChanged(hasWindowFocus: Boolean) { real?.onWindowFocusChanged(hasWindowFocus) }
        override fun getMenu(): Menu = real?.menu ?: items
        override fun getMenuInflater(): android.view.MenuInflater = android.view.MenuInflater(context)
        override fun getTitle(): CharSequence? = null
        override fun getSubtitle(): CharSequence? = null
        override fun getCustomView(): View? = null
        override fun setTitle(title: CharSequence?) {}
        override fun setTitle(resId: Int) {}
        override fun setSubtitle(subtitle: CharSequence?) {}
        override fun setSubtitle(resId: Int) {}
        override fun setCustomView(view: View?) {}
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
            var changed = missing.isNotEmpty()
            // With our Translate there, the one from the phone or another app would be a second one.
            if (extra.any { it.id == TRANSLATE }) for (i in 0 until menu.size()) {
                val item = menu.getItem(i)
                if (item.itemId != TRANSLATE && item.isVisible && (OtherTranslate.named(item.title) || item.intent?.action == android.content.Intent.ACTION_TRANSLATE)) {
                    item.isVisible = false
                    changed = true
                }
            }
            return changed
        }

        override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
            val b = extra.firstOrNull { it.id == item.itemId } ?: return own.onActionItemClicked(mode, item)
            b.onTap()
            return true
        }

        override fun onDestroyActionMode(mode: ActionMode) {
            val q = textMenu as? QuietMode
            if (q != null && q.owns(mode)) { q.ended(); textMenu = null }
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

/**
 * Pull to refresh for fingers only: dragging down with a mouse selects text. Every touch on the
 * page comes through here first, so this is also where a finger moves the bars over the [page].
 */
class PullRefresh(
    context: Context, private val slide: () -> BarSlide?, private val page: () -> WebView?, private val busy: () -> Boolean,
) : SwipeRefreshLayout(context) {
    private var speed: VelocityTracker? = null
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val slowest = ViewConfiguration.get(context).scaledMinimumFlingVelocity
    private val fastest = ViewConfiguration.get(context).scaledMaximumFlingVelocity.toFloat()

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val wv = page()
        val s = slide()
        if (wv == null || s == null || busy() || ev.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE) return super.dispatchTouchEvent(ev)
        val flick = follow(s, wv, ev)
        // The bars may be a frame behind the finger. The page is told where the finger is on it with
        // the bars where they should be, or what the bars took would come and go as small jumps.
        val by = s.shift() / scaleY
        ev.offsetLocation(0f, by)
        try {
            return super.dispatchTouchEvent(ev)
        } finally {
            ev.offsetLocation(0f, -by)
            if (flick != 0) wv.post { if (page() === wv) wv.flingScroll(0, flick) }
        }
    }

    private fun follow(s: BarSlide, wv: WebView, ev: MotionEvent): Int {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> { speed?.recycle(); speed = VelocityTracker.obtain(); s.down(ev.rawY) }
            MotionEvent.ACTION_MOVE -> s.move(ev.rawY, !wv.canScrollVertically(-1), wv.pageBelow(), slop, ev.eventTime)
            // Two fingers zoom, and the bars leave that alone.
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> { s.up(0f, slowest, ev.eventTime); speed?.recycle(); speed = null }
        }
        val v = speed ?: return 0
        // Measured on the screen, since the page moves too.
        val off = ev.rawY - ev.y
        ev.offsetLocation(0f, off); v.addMovement(ev); ev.offsetLocation(0f, -off)
        if (ev.actionMasked != MotionEvent.ACTION_UP) return 0
        v.computeCurrentVelocity(1000, fastest)
        val y = v.yVelocity
        val flick = s.up(if (kotlin.math.abs(y) > kotlin.math.abs(v.xVelocity)) y else 0f, slowest, ev.eventTime)
        v.recycle(); speed = null
        return flick
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (busy() || ev.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE) return false
        return super.onInterceptTouchEvent(ev)
    }
}

/** How much of the page is below what shows. */
@Suppress("DEPRECATION")
internal fun WebView.pageBelow(): Int = if (!canScrollVertically(1)) 0 else (contentHeight * scale - scrollY - height).toInt().coerceAtLeast(1)
