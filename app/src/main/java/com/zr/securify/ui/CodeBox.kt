package com.zr.securify.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.Editable
import android.text.InputType
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.ViewConfiguration
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.OverScroller
import androidx.compose.ui.graphics.toArgb
import com.zr.securify.dev.CodeFormat.Ink
import com.zr.securify.dev.JsPaint
import com.zr.securify.ext.CodeEdit
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Where code is typed. Android's own text field rather than Compose's, because it lays out only the
 * lines that change: a script of thousands of lines froze the app in the other one. Only the lines on
 * screen are coloured, for the same reason.
 */
@SuppressLint("ViewConstructor", "AppCompatCustomView", "ClickableViewAccessibility")
class CodeBox(context: Context, start: String, private val colors: CodeColors, ink: Int, cursor: Int, private val soft: Int, private val gutter: Int, picked: Int) : EditText(context) {
    /** Called after each change. */
    var onEdit: () -> Unit = {}
    /** Ctrl + S and Ctrl + F. */
    var onSave: () -> Unit = {}
    var onFind: () -> Unit = {}
    val edits = CodeEdit.Edits()

    private class Mine(color: Int) : ForegroundColorSpan(color)
    private val digits = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.MONOSPACE; textAlign = Paint.Align.RIGHT; color = soft }
    private val side = Paint().apply { color = gutter }
    private var marks = JsPaint.Marks(IntArray(0), 0)
    private var lines = IntArray(1)
    private var version = 0
    /** Which part has its colours, and for which [version] of them. */
    private var paintedAt = -1
    private var paintedFrom = 0
    private var paintedTo = 0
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
        if (Build.VERSION.SDK_INT >= 29) textCursorDrawable = GradientDrawable().apply { setColor(cursor); setSize((2 * resources.displayMetrics.density).toInt(), 0) }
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
            reader.execute { val m = JsPaint.read(now); post { if (v == version && length() == now.length) { marks = m; version++; colour() } } }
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
        colour()
    }

    /**
     * Colours the lines in sight and a little beyond. Only what's new gets a colour and only what's
     * far away loses it: Android goes through every colour there is each time one is added or taken
     * away, so doing them all again for every line that scrolled by made scrolling stutter.
     */
    private fun colour() {
        val l = layout ?: return
        val s = text ?: return
        fun from(y: Int) = l.getLineStart(l.getLineForVertical(y.coerceAtLeast(0)))
        fun to(y: Int) = l.getLineEnd(l.getLineForVertical(y))
        if (paintedAt == version && from(scrollY - height / 8) >= paintedFrom && to(scrollY + height + height / 8) <= paintedTo) return
        paintedAt = version
        // A few lines at a time, so no single step is slow.
        paintedFrom = from(scrollY - height / 8 - 3 * lineHeight)
        paintedTo = to(scrollY + height + height / 8 + 3 * lineHeight)
        val old = HashMap<Int, Mine>()
        for (x in s.getSpans(0, s.length, Mine::class.java)) old.put(s.getSpanStart(x), x)?.let(s::removeSpan)
        var i = marks.after(paintedFrom)
        var n = 0
        while (i < marks.size && marks.from(i) < paintedTo && n++ < 4000) {
            val c = colors.of(marks.ink(i)).toArgb()
            val at = marks.from(i)
            val to = marks.to(i).coerceAtMost(s.length)
            i++
            val was = old[at]
            if (was != null && was.foregroundColor == c && s.getSpanEnd(was) == to) { old.remove(at); continue }
            if (at < to) s.setSpan(Mine(c), at, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        old.values.forEach(s::removeSpan)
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
        if (made) colour()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // The keyboard came up: the line being typed stays in sight.
        if (made && h < oldh && isFocused) post { bringPointIntoView(selectionEnd) }
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        if (made) colour()
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val l = layout ?: return
        val x = scrollX.toFloat()
        val wide = paddingLeft - 8 * resources.displayMetrics.density
        c.drawRect(x, scrollY.toFloat(), x + wide, scrollY + height.toFloat(), side)
        for (i in l.getLineForVertical(scrollY)..l.getLineForVertical(scrollY + height)) {
            // A folded line has its number only once.
            val n = lines.binarySearch(l.getLineStart(i))
            if (n >= 0) c.drawText("${n + 1}", x + wide - 5 * resources.displayMetrics.density, (l.getLineBaseline(i) + totalPaddingTop).toFloat(), digits)
        }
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

    companion object { private val reader = Executors.newSingleThreadExecutor() }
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
