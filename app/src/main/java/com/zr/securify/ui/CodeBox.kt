package com.zr.securify.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RenderNode
import android.graphics.Typeface
import android.os.SystemClock
import android.text.Editable
import android.text.InputType
import android.text.Layout
import android.text.TextPaint
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.ViewConfiguration
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.OverScroller
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.toArgb
import com.zr.securify.dev.CodeFormat.Ink
import com.zr.securify.dev.JsPaint
import com.zr.securify.ext.CodeEdit
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Where code is typed. Android's own text field rather than Compose's, because it lays out only the
 * lines that change: a script of thousands of lines froze the app in the other one. It draws the code
 * itself (see [onDraw]): giving Android each word's colour made it lay down whole blocks of text again
 * for every line that scrolled in, too slow for a smooth flick.
 */
@SuppressLint("ViewConstructor", "AppCompatCustomView", "ClickableViewAccessibility")
class CodeBox(context: Context, start: String, private val colors: CodeColors, private val ink: Int, cursor: Int, private val soft: Int, private val gutter: Int, picked: Int) : EditText(context) {
    /** Called after each change. */
    var onEdit: () -> Unit = {}
    /** Ctrl + S and Ctrl + F. */
    var onSave: () -> Unit = {}
    var onFind: () -> Unit = {}
    val edits = CodeEdit.Edits()

    private val digits = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.MONOSPACE; textAlign = Paint.Align.RIGHT; color = soft }
    private val side = Paint().apply { color = gutter }
    private val caret = Paint().apply { color = cursor }
    private val chosen = Paint().apply { color = picked }
    private var marks = JsPaint.Marks(IntArray(0), 0)
    private var lines = IntArray(1)
    private var version = 0
    /** [LINES] lines of code and their numbers, drawn earlier. */
    private class Piece(val code: RenderNode, val numbers: RenderNode)
    private val pieces = HashMap<Int, Piece>()
    private val pen = TextPaint()
    private var chars = CharArray(256)
    private val shape = Path()
    private var widest = 0f
    private val sideways = CodeEdit.longest(start) <= 2000
    /** The app itself is changing the text, for undo or the next line's indent. */
    private var quiet = false
    private var made = false

    init {
        background = null
        gravity = Gravity.TOP or Gravity.START
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
        importantForAutofill = IMPORTANT_FOR_AUTOFILL_NO
        // Android would try to keep the whole script when the app goes away, which is too much for it and closes the app.
        isSaveEnabled = false
        typeface = Typeface.MONOSPACE
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setLineSpacing(0f, 1.2f)
        setTextColor(ink)
        highlightColor = picked
        digits.textSize = textSize * 0.9f
        // A squeezed script is one endless line, which can only be shown folded.
        setHorizontallyScrolling(sideways)
        isVerticalScrollBarEnabled = true
        setText(start)
        made = true
        look(start)
        addTextChangedListener(object : TextWatcher {
            private var out = ""
            override fun beforeTextChanged(s: CharSequence, at: Int, count: Int, after: Int) { out = s.substring(at, at + count) }
            override fun onTextChanged(s: CharSequence, at: Int, before: Int, count: Int) {
                // Until the code is read again, its colours move along with what's typed.
                marks = marks.moved(at, before, count)
                fresh()
                if (!quiet) edits.add(at, out, s.substring(at, at + count), System.currentTimeMillis())
            }
            override fun afterTextChanged(s: Editable) {
                val step = edits.last
                if (!quiet && step != null && step.into == "\n" && step.out.isEmpty() && selectionStart == step.at + 1) indent(s, step.at)
                again()
                onEdit()
            }
        })
        setSelection(0)
    }

    private fun indent(s: Editable, at: Int) {
        val now = s.toString()
        val a = CodeEdit.indent(CodeEdit.At(now.removeRange(at, at + 1), at), CodeEdit.At(now, at + 1))
        if (a.text.length == now.length) return
        val more = a.text.substring(at + 1, at + 1 + a.text.length - now.length)
        quiet = true
        s.insert(at + 1, more)
        quiet = false
        edits.add(at + 1, "", more, System.currentTimeMillis(), join = true)
        setSelection(a.from)
    }

    // ---- Changing it from the buttons ----

    fun put(f: (CodeEdit.At) -> CodeEdit.At, typed: String) {
        val lo = minOf(selectionStart, selectionEnd).coerceAtLeast(0)
        val hi = maxOf(selectionStart, selectionEnd).coerceAtLeast(0)
        // Only the part that changes is worked on, not the whole script.
        val a = f(CodeEdit.At(text.substring(lo, hi), 0, hi - lo))
        if (a.text.isEmpty() && typed.isEmpty()) return
        text.replace(lo, hi, a.text)
        setSelection(lo + a.from, lo + a.to)
        requestFocus()
    }

    private fun apply(at: Int, out: Int, into: String) {
        quiet = true
        text.replace(at, at + out, into)
        quiet = false
        setSelection((at + into.length).coerceAtMost(text.length))
        onEdit()
    }

    fun undo() = edits.undo { apply(it.at, it.into.length, it.out) }
    fun redo() = edits.redo { apply(it.at, it.out.length, it.into) }

    /** Selects the next (or previous) [query]. False when it's nowhere. */
    fun find(query: String, back: Boolean): Boolean {
        val i = CodeEdit.find(text.toString(), query, if (back) minOf(selectionStart, selectionEnd) else maxOf(selectionStart, selectionEnd), back) ?: return false
        requestFocus()
        setSelection(i, i + query.length)
        return true
    }

    // ---- Colours and line numbers ----

    private var due: Runnable? = null

    /** Reads the code again: at once when it's short, else beside the typing, a moment after it stops. */
    private fun again() {
        due?.let(::removeCallbacks)
        if (length() < 40_000) return look(text.toString())
        lines = CodeEdit.starts(text)
        measure()
        due = Runnable {
            val now = text.toString()
            val v = version
            reader.execute { val m = JsPaint.read(now); post { if (v == version && length() == now.length) { marks = m; version++; fresh() } } }
        }.also { postDelayed(it, 180) }
    }

    private fun look(now: String) {
        marks = JsPaint.read(now)
        lines = CodeEdit.starts(now)
        measure()
        version++
        val wide = digits.measureText("0".repeat(lines.size.toString().length.coerceAtLeast(2)))
        val pad = (wide + 18 * resources.displayMetrics.density).toInt()
        val d = (8 * resources.displayMetrics.density).toInt()
        if (paddingLeft != pad) setPadding(pad, d, d, d)
        fresh()
    }

    // ---- Drawing: a few lines at a time are drawn once and kept, so scrolling only moves them ----

    private fun fresh() {
        pieces.clear()
        invalidate()
    }

    private fun piece(l: Layout, n: Int): Piece = pieces.getOrPut(n) {
        val first = n * LINES
        val last = minOf(first + LINES, l.lineCount) - 1
        val top = l.getLineTop(first)
        val high = l.getLineBottom(last) - top
        fun drawn(name: String, wide: Int, draw: (Canvas, Int) -> Unit) = RenderNode(name).apply {
            setPosition(0, top, wide, top + high)
            // Tall letters may reach past their line.
            clipToBounds = false
            val c = beginRecording(wide, high)
            c.translate(0f, -top.toFloat())
            try { for (i in first..last) draw(c, i) } finally { endRecording() }
        }
        Piece(
            drawn("code", (widest.toInt() + 1).coerceAtLeast(width).coerceAtLeast(1)) { c, i -> line(c, l, i) },
            drawn("numbers", paddingLeft.coerceAtLeast(1)) { c, i -> number(c, l, i) },
        )
    }

    /** One line in its colours, each part where [Layout] puts it, so the cursor and picked text fit. */
    private fun line(c: Canvas, l: Layout, i: Int) {
        val s = text ?: return
        val from = l.getLineStart(i)
        var to = l.getLineEnd(i).coerceAtMost(s.length)
        if (to > from && s[to - 1] == '\n') to--
        val n = to - from
        if (n <= 0) return
        if (chars.size < n) chars = CharArray(n * 2)
        TextUtils.getChars(s, from, to, chars, 0)
        val y = l.getLineBaseline(i).toFloat()
        pen.color = ink
        // Hebrew and Arabic change the order of what's around them, so that line is left to Android, in one colour.
        for (k in 0 until n) if (chars[k] in '\u0590'..'\u08FF' || chars[k] in '\uFB1D'..'\uFDFF' || chars[k] in '\uFE70'..'\uFEFE') {
            c.drawText(chars, 0, n, l.getLineLeft(i), y, pen)
            return
        }
        var x = 0f
        fun part(a: Int, b: Int, color: Int) {
            pen.color = color
            var at = a
            while (at < b) {
                // Android's own tab stops, which are 20 pixels apart.
                if (chars[at] == '\t') { x = ((x + 20f) / 20f).toInt() * 20f; at++; continue }
                var end = at
                while (end < b && chars[end] != '\t') end++
                c.drawText(chars, at, end - at, x, y, pen)
                x += pen.measureText(chars, at, end - at)
                at = end
            }
        }
        var at = 0
        var m = marks.after(from)
        while (m < marks.size && marks.from(m) < to) {
            val a = (marks.from(m) - from).coerceIn(at, n)
            val b = (marks.to(m) - from).coerceIn(a, n)
            part(at, a, ink)
            part(a, b, colors.of(marks.ink(m)).takeIf { it.isSpecified }?.toArgb() ?: ink)
            at = b
            m++
        }
        part(at, n, ink)
    }

    private fun number(c: Canvas, l: Layout, i: Int) {
        // A folded line has its number only once.
        val n = lines.binarySearch(l.getLineStart(i))
        if (n >= 0) c.drawText("${n + 1}", paddingLeft - 13 * resources.displayMetrics.density, l.getLineBaseline(i).toFloat(), digits)
    }

    private var still = 0L

    override fun onSelectionChanged(from: Int, to: Int) {
        super.onSelectionChanged(from, to)
        // The cursor shows right away where it went. Android's own blinking goes on asking for a new drawing.
        still = SystemClock.uptimeMillis()
    }

    /**
     * In place of Android's drawing, not on top of it. Its text field still does the typing, picking and
     * handles, and tells when the cursor blinks.
     */
    override fun onDraw(c: Canvas) {
        val l = layout ?: return super.onDraw(c)
        val down = totalPaddingTop
        val first = l.getLineForVertical(scrollY - down)
        val last = l.getLineForVertical(scrollY + height - down)
        val edge = paddingLeft - 8 * resources.displayMetrics.density
        val lo = minOf(selectionStart, selectionEnd)
        val hi = maxOf(selectionStart, selectionEnd)
        pen.set(paint)

        c.save()
        c.clipRect(scrollX + edge, scrollY.toFloat(), (scrollX + width).toFloat(), (scrollY + height).toFloat())
        c.translate(totalPaddingLeft.toFloat(), down.toFloat())
        if (hi > lo) {
            // Only the part in sight: with everything picked, the rest would be thousands of lines.
            val a = lo.coerceAtLeast(l.getLineStart(first))
            val b = hi.coerceAtMost(l.getLineEnd(last))
            if (b > a) { l.getSelectionPath(a, b, shape); c.drawPath(shape, chosen) }
        }
        val kept = c.isHardwareAccelerated
        if (kept) for (n in first / LINES..last / LINES) c.drawRenderNode(piece(l, n).code) else for (i in first..last) line(c, l, i)
        // What the keyboard is still making up its mind about has a line under it.
        val making = BaseInputConnection.getComposingSpanStart(text)
        val made = BaseInputConnection.getComposingSpanEnd(text)
        if (making in 0 until made) {
            val i = l.getLineForOffset(making)
            val y = l.getLineBaseline(i) + 3 * resources.displayMetrics.density
            c.drawRect(l.getPrimaryHorizontal(making), y, l.getPrimaryHorizontal(made.coerceAtMost(l.getLineVisibleEnd(i))), y + resources.displayMetrics.density, caret)
        }
        if (lo == hi && lo >= 0 && isFocused && hasWindowFocus() && (SystemClock.uptimeMillis() - still) % 1000 < 500) {
            val i = l.getLineForOffset(lo)
            if (i in first..last) l.getPrimaryHorizontal(lo).let { x -> c.drawRect(x, l.getLineTop(i).toFloat(), x + 2 * resources.displayMetrics.density, l.getLineBottom(i).toFloat(), caret) }
        }
        c.restore()

        c.save()
        c.translate(scrollX.toFloat(), 0f)
        c.clipRect(0f, scrollY.toFloat(), edge, (scrollY + height).toFloat())
        c.drawRect(0f, scrollY.toFloat(), edge, (scrollY + height).toFloat(), side)
        c.translate(0f, down.toFloat())
        if (kept) for (n in first / LINES..last / LINES) c.drawRenderNode(piece(l, n).numbers) else for (i in first..last) number(c, l, i)
        c.restore()
        if (pieces.size > 24) pieces.keys.retainAll { it in first / LINES - 6..last / LINES + 6 }
    }

    // ---- Scrolling: Android's text field stops dead when the finger lifts, so this one does it itself ----

    private enum class Drag { NONE, CAUGHT, UP, SIDE }

    private val flick = OverScroller(context)
    private val sizes = ViewConfiguration.get(context)
    private var speed: VelocityTracker? = null
    private var drag = Drag.NONE
    private var finger = 0
    private var lastX = 0f
    private var lastY = 0f

    private fun mostX() = if (layout == null || !sideways) 0 else (widest + totalPaddingLeft + 48 * resources.displayMetrics.density - width).toInt().coerceAtLeast(scrollX).coerceAtLeast(0)
    private fun mostY() = ((layout?.height ?: 0) + totalPaddingTop + totalPaddingBottom - height).coerceAtLeast(0)

    override fun onTouchEvent(e: MotionEvent): Boolean {
        // A mouse picks text by dragging, and has its wheel to scroll.
        if (e.isFromSource(InputDevice.SOURCE_MOUSE)) return super.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // Touching it while it still moves only stops it, and doesn't put the cursor there.
                drag = if (flick.isFinished) Drag.NONE else Drag.CAUGHT
                flick.forceFinished(true)
                finger = e.getPointerId(0)
                lastX = e.x
                lastY = e.y
                speed?.recycle()
                speed = VelocityTracker.obtain()
            }
            MotionEvent.ACTION_POINTER_UP -> if (e.getPointerId(e.actionIndex) == finger) {
                val other = if (e.actionIndex == 0) 1 else 0
                finger = e.getPointerId(other)
                lastX = e.getX(other)
                lastY = e.getY(other)
            }
            MotionEvent.ACTION_MOVE -> e.findPointerIndex(finger).takeIf { it >= 0 }?.let { p ->
                val dx = lastX - e.getX(p)
                val dy = lastY - e.getY(p)
                // Held for a while first, a finger is picking text.
                val quick = drag == Drag.CAUGHT || e.eventTime - e.downTime < ViewConfiguration.getLongPressTimeout()
                if ((drag == Drag.NONE || drag == Drag.CAUGHT) && quick && maxOf(abs(dx), abs(dy)) > sizes.scaledTouchSlop) {
                    if (drag == Drag.NONE) MotionEvent.obtain(e).let { it.action = MotionEvent.ACTION_CANCEL; super.onTouchEvent(it); it.recycle() }
                    drag = if (abs(dx) > abs(dy) && mostX() > 0) Drag.SIDE else Drag.UP
                    lastX = e.getX(p)
                    lastY = e.getY(p)
                } else if (drag == Drag.UP) { scrollTo(scrollX, (scrollY + dy.roundToInt()).coerceIn(0, mostY())); lastY = e.getY(p) }
                else if (drag == Drag.SIDE) { scrollTo((scrollX + dx.roundToInt()).coerceIn(0, mostX()), scrollY); lastX = e.getX(p) }
            }
        }
        speed?.addMovement(e)
        val mine = drag != Drag.NONE
        if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) {
            val v = speed
            if (v != null && e.actionMasked == MotionEvent.ACTION_UP && (drag == Drag.UP || drag == Drag.SIDE)) {
                v.computeCurrentVelocity(1000, sizes.scaledMaximumFlingVelocity.toFloat())
                val go = -(if (drag == Drag.UP) v.getYVelocity(finger) else v.getXVelocity(finger)).toInt()
                if (abs(go) > sizes.scaledMinimumFlingVelocity) {
                    if (drag == Drag.UP) flick.fling(scrollX, scrollY, 0, go, scrollX, scrollX, 0, mostY()) else flick.fling(scrollX, scrollY, go, 0, 0, mostX(), scrollY, scrollY)
                    postInvalidateOnAnimation()
                }
            }
            v?.recycle()
            speed = null
            drag = Drag.NONE
        }
        return if (mine) true else super.onTouchEvent(e)
    }

    override fun computeScroll() {
        super.computeScroll()
        if (!flick.computeScrollOffset()) return
        scrollTo(flick.currX, flick.currY.coerceIn(0, mostY()))
        postInvalidateOnAnimation()
    }

    /** The longest line, which is how far it goes sideways. */
    private fun measure() {
        val s = text ?: return
        var at = 0
        var most = -1
        for (i in lines.indices) { val n = (if (i + 1 < lines.size) lines[i + 1] else s.length) - lines[i]; if (n > most) { most = n; at = i } }
        widest = if (sideways && most > 0) paint.measureText(s, lines[at], lines[at] + most) else 0f
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        if (made && changed) fresh()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // The keyboard came up: the line being typed stays in sight.
        if (made && h < oldh && isFocused) post { bringPointIntoView(selectionEnd) }
    }

    override fun onKeyDown(code: Int, e: KeyEvent): Boolean {
        when {
            code == KeyEvent.KEYCODE_TAB && !e.isCtrlPressed -> put({ CodeEdit.put(it, "    ") }, "    ")
            !e.isCtrlPressed -> return super.onKeyDown(code, e)
            code == KeyEvent.KEYCODE_S -> onSave()
            code == KeyEvent.KEYCODE_F -> onFind()
            code == KeyEvent.KEYCODE_Y || code == KeyEvent.KEYCODE_Z && e.isShiftPressed -> redo()
            code == KeyEvent.KEYCODE_Z -> undo()
            else -> return super.onKeyDown(code, e)
        }
        return true
    }

    companion object {
        private const val LINES = 16
        private val reader = Executors.newSingleThreadExecutor()
    }
}

internal fun CodeColors.of(ink: Ink) = when (ink) {
    Ink.WORD -> tag
    Ink.TEXT -> text
    Ink.NUMBER -> number
    Ink.NOTE -> note
    Ink.CALL -> call
    Ink.NAME -> name
    Ink.PLAIN -> androidx.compose.ui.graphics.Color.Unspecified
}
