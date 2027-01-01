package com.zr.securify.ui

import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.text.Editable
import android.text.InputType
import android.text.Spanned
import android.text.TextPaint
import android.text.TextWatcher
import android.text.style.CharacterStyle
import android.text.style.MetricAffectingSpan
import android.text.style.ReplacementSpan
import android.text.style.SuggestionSpan
import android.util.TypedValue
import android.view.ContentInfo
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.zr.securify.data.Ink
import com.zr.securify.data.NoteLook
import com.zr.securify.data.NotePic
import com.zr.securify.data.NoteSteps
import com.zr.securify.data.NoteText
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/** The colours a note is drawn in: the text, what's behind it, the app's accent and what's picked. */
class NoteColors(val ink: Int, val ground: Int, val accent: Int, val picked: Int) {
    /** A picked colour stays what it is in the note, but is shown so that it can be read, in light and dark. */
    fun color(c: Int, back: Int): Int = if (c == 0) ink(back) else Ink.lift(c, back(back), ink(back))
    fun back(c: Int): Int = if (c == 0) ground else Ink.mix(ground, c, if (Ink.luminance(ground) < 0.2) 0.45f else 0.75f)
    private fun ink(back: Int) = if (back == 0) ink else Ink.on(back(back))
}

/**
 * Where a note is written. Android's own text field rather than Compose's, which can't hold pictures between the words
 * or keep a look while typing. What's in it is a [NoteText]; the field only shows that, so a keyboard that does odd
 * things can't take a colour or a picture along.
 */
@SuppressLint("ViewConstructor", "AppCompatCustomView", "ClickableViewAccessibility")
class NoteBox(context: Context, start: NoteText, private val colors: NoteColors, private val load: (NotePic, Int) -> Bitmap? = ::readPicture) : EditText(context) {
    var now by mutableStateOf(start)
        private set
    /** How what's picked looks, or what's typed next. */
    var look by mutableStateOf(NoteLook.PLAIN)
        private set
    var item by mutableStateOf(false)
        private set
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set
    var onEdit: () -> Unit = {}
    /** Pictures that were pasted or dropped, or came from the keyboard. */
    var onPictures: (List<Uri>) -> Unit = {}
    /** A picture was tapped: which letter it is, and where in the field. */
    var onPicture: (at: Int, x: Float, y: Float) -> Unit = { _, _, _ -> }

    private val steps = NoteSteps(start)
    private val dense = resources.displayMetrics.density
    private val shots = HashMap<String, Bitmap>()
    private val asked = HashSet<String>()
    /** The app itself is changing the text. */
    private var quiet = false
    /** False while Android is still building the field, which already calls back from there. */
    private var made = false
    private var room = 0

    init {
        background = null
        gravity = Gravity.TOP or Gravity.START
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
        imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
        importantForAutofill = IMPORTANT_FOR_AUTOFILL_NO
        // The note is saved by itself, and a long one is too much for Android to keep along with the screen.
        isSaveEnabled = false
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        setLineSpacing(4 * dense, 1f)
        setTextColor(colors.ink)
        setHintTextColor(Ink.mix(colors.ground, colors.ink, 0.5f))
        highlightColor = colors.picked
        textCursorDrawable?.mutate()?.let { it.setTint(colors.accent); textCursorDrawable = it }
        val p = (20 * dense).roundToInt()
        setPadding(p, (6 * dense).roundToInt(), p, p)
        setText(start.text)
        made = true
        paint()
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence, at: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence, at: Int, before: Int, count: Int) {
                if (!quiet) now = now.typed(at, before, s.substring(at, at + count), look)
            }
            override fun afterTextChanged(s: Editable) {
                if (quiet) return
                val at = selectionEnd
                val next = if (at == selectionStart && s.getOrNull(at - 1) == '\n') now.entered(at) else null
                if (next != null) show(next.now, next.from, next.to) else paint()
                done(typing = next == null)
            }
        })
        if (Build.VERSION.SDK_INT >= 31) setOnReceiveContentListener(arrayOf("image/*")) { _, got -> takeIn(got) }
    }

    @androidx.annotation.RequiresApi(31)
    private fun takeIn(got: ContentInfo): ContentInfo? {
        val pics = (0 until got.clip.itemCount).mapNotNull { got.clip.getItemAt(it).uri }
        // Words go on to Android, which puts them in.
        if (pics.isEmpty()) return got
        onPictures(pics)
        return null
    }

    private fun done(typing: Boolean) {
        steps.add(now, selectionEnd.coerceAtLeast(0), typing, System.currentTimeMillis())
        canUndo = steps.canUndo; canRedo = steps.canRedo
        onEdit()
    }

    // ---- Showing what's in it ----

    /** Puts [next] in the field, touching only what's different, with [from] to [to] picked. */
    private fun show(next: NoteText, from: Int, to: Int) {
        val was = now.text
        now = next
        if (was != next.text) {
            val head = was.commonPrefixWith(next.text).length
            val tail = was.substring(head).commonSuffixWith(next.text.substring(head)).length
            quiet = true
            text.replace(head, was.length - tail, next.text, head, next.text.length - tail)
            quiet = false
        }
        paint()
        setSelection(from.coerceIn(0, length()), to.coerceIn(0, length()))
        looked()
    }

    /** Another device changed it while nobody was writing here. */
    fun refresh(next: NoteText) {
        show(next, selectionEnd, selectionEnd)
        done(typing = false)
    }

    /** Gives every stretch its look. One that has it already is left alone, as each change lays its lines out again. */
    private fun paint() {
        val s = text ?: return
        // What was pasted may bring looks of its own.
        for (x in s.getSpans(0, s.length, CharacterStyle::class.java)) if (x !is Drawn && x !is SuggestionSpan && s.getSpanFlags(x) and Spanned.SPAN_COMPOSING == 0) s.removeSpan(x)
        val want = HashMap<Int, NoteText.Run>()
        for (r in now.runs) if (r.look != NoteLook.PLAIN) want[r.from] = r
        for (x in s.getSpans(0, s.length, Drawn::class.java)) {
            val r = want[s.getSpanStart(x)]
            if (r != null && r.to == s.getSpanEnd(x) && r.look == x.look) want.remove(r.from) else s.removeSpan(x)
        }
        for (r in want.values) s.setSpan(r.look.pic?.let { PictureLook(r.look, it) } ?: LetterLook(r.look, colors), r.from, r.to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    override fun onSelectionChanged(from: Int, to: Int) {
        super.onSelectionChanged(from, to)
        if (made && !quiet) looked()
    }

    private fun looked() {
        val a = minOf(selectionStart, selectionEnd).coerceIn(0, now.text.length)
        val b = maxOf(selectionStart, selectionEnd).coerceIn(0, now.text.length)
        // Halfway through a change the field is ahead of the note.
        if (length() != now.text.length) return
        look = if (a == b) now.lookAt(a) else now.shared(a, b)
        item = now.isItem(a)
    }

    // ---- The buttons ----

    private fun span() = minOf(selectionStart, selectionEnd).coerceAtLeast(0) to maxOf(selectionStart, selectionEnd).coerceAtLeast(0)

    /** Changes how what's picked looks, or what's typed from here on. */
    fun change(f: (NoteLook) -> NoteLook) {
        val (a, b) = span()
        requestFocus()
        if (a == b) { look = f(look); return }
        show(now.look(a, b, f), a, b)
        done(typing = false)
    }

    fun list() {
        val (a, b) = span()
        val m = now.list(a, b)
        show(m.now, m.from, m.to)
        done(typing = false)
        requestFocus()
    }

    fun put(pics: List<NotePic>) {
        if (pics.isEmpty()) return
        val (a, b) = span()
        val m = now.pictures(a, b, pics)
        show(m.now, m.from, m.to)
        done(typing = false)
    }

    /** Makes the picture at [at] another size, or takes it out with null. */
    fun picture(at: Int, share: Int?) {
        val pic = now.looks.getOrNull(at)?.pic ?: return
        val one = if (share == null) NoteText() else NoteText("${NoteText.PIC}", listOf(NoteLook(pic = pic.copy(share = share))))
        // Its line goes along with it.
        val gone = if (share == null && now.text.getOrNull(at + 1) == '\n' && (at == 0 || now.text[at - 1] == '\n')) 2 else 1
        show(now.put(at, gone, one), at + one.text.length, at + one.text.length)
        done(typing = false)
    }

    fun undo() { steps.undo()?.let(::stepped) }
    fun redo() { steps.redo()?.let(::stepped) }
    private fun stepped(s: NoteSteps.Step) {
        show(s.now, s.cursor, s.cursor)
        canUndo = steps.canUndo; canRedo = steps.canRedo
        onEdit()
    }

    override fun onKeyDown(code: Int, e: KeyEvent): Boolean {
        if (!e.isCtrlPressed || e.isAltPressed) return super.onKeyDown(code, e)
        when (code) {
            KeyEvent.KEYCODE_B -> change { it.copy(bold = !look.bold) }
            KeyEvent.KEYCODE_I -> change { it.copy(italic = !look.italic) }
            KeyEvent.KEYCODE_U -> change { it.copy(under = !look.under) }
            KeyEvent.KEYCODE_Y -> redo()
            KeyEvent.KEYCODE_Z -> if (e.isShiftPressed) redo() else undo()
            else -> return super.onKeyDown(code, e)
        }
        return true
    }

    // ---- Copying and pasting, with the looks and pictures when it's from a note ----

    override fun onTextContextMenuItem(id: Int): Boolean {
        when (id) {
            android.R.id.undo -> undo()
            android.R.id.redo -> redo()
            android.R.id.copy, android.R.id.cut -> {
                val (a, b) = span()
                copied = now.part(a, b)
                return super.onTextContextMenuItem(id)
            }
            android.R.id.paste, android.R.id.pasteAsPlainText -> {
                val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
                val pics = if (clip?.description?.hasMimeType("image/*") == true) (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri } else emptyList()
                val mine = copied?.takeIf { id == android.R.id.paste && clip?.getItemAt(0)?.text?.toString() == it.text }
                when {
                    pics.isNotEmpty() -> onPictures(pics)
                    mine != null -> { val (a, b) = span(); show(now.put(a, b - a, mine), a + mine.text.length, a + mine.text.length); done(typing = false) }
                    else -> return super.onTextContextMenuItem(android.R.id.pasteAsPlainText)
                }
            }
            else -> return super.onTextContextMenuItem(id)
        }
        return true
    }

    // ---- Pictures ----

    /** The letter that stands for the picture at this spot, or -1. */
    private fun pictureAt(x: Float, y: Float): Int {
        val l = layout ?: return -1
        val py = y - totalPaddingTop
        if (py < 0 || py > l.height) return -1
        val line = l.getLineForVertical(py.toInt())
        for (i in l.getLineStart(line) until l.getLineEnd(line)) {
            val pic = now.looks.getOrNull(i)?.pic ?: continue
            val left = l.getPrimaryHorizontal(i)
            if (x - totalPaddingLeft in left..left + sizeOf(pic).first) return i
        }
        return -1
    }

    private var held = -1

    override fun onTouchEvent(e: MotionEvent): Boolean {
        // A picture has its own menu, and tapping it shouldn't bring up the keyboard.
        if (e.actionMasked == MotionEvent.ACTION_DOWN) held = pictureAt(e.x, e.y)
        if (held < 0) return super.onTouchEvent(e)
        if (e.actionMasked == MotionEvent.ACTION_UP && pictureAt(e.x, e.y) == held) onPicture(held, e.x, e.y)
        if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) held = -1
        return true
    }

    override fun onMeasure(w: Int, h: Int) {
        val wide = MeasureSpec.getSize(w) - totalPaddingLeft - totalPaddingRight
        if (made && wide > 0 && wide != room) {
            room = wide
            // They're as wide as the note, so they're measured again.
            text?.let { s -> for (x in s.getSpans(0, s.length, PictureLook::class.java)) s.removeSpan(x) }
            paint()
        }
        super.onMeasure(w, h)
    }

    private fun sizeOf(p: NotePic): Pair<Int, Int> {
        val most = (if (room > 0) room else (280 * dense).toInt()) * p.share / 100f
        // A small one isn't blown up, and a tall one leaves room for words.
        val k = minOf(most / p.w, 2f * dense.coerceAtLeast(1f), 520 * dense * p.share / 100f / p.h)
        return (p.w * k).roundToInt().coerceAtLeast(1) to (p.h * k).roundToInt().coerceAtLeast(1)
    }

    private fun shot(p: NotePic): Bitmap? = shots[p.path] ?: run {
        if (asked.add(p.path)) reader.execute {
            val b = load(p, maxOf(resources.displayMetrics.widthPixels, 600).coerceAtMost(1600))
            if (b != null) post { shots[p.path] = b; invalidate() }
        }
        null
    }

    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ink.mix(colors.ground, colors.ink, 0.12f) }
    private val smooth = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val round = Path()

    /** What this field gave a stretch of letters, as opposed to what came with a paste. */
    private interface Drawn { val look: NoteLook }

    private class LetterLook(override val look: NoteLook, private val colors: NoteColors) : MetricAffectingSpan(), Drawn {
        override fun updateMeasureState(p: TextPaint) {
            if (look.bold || look.italic) {
                val was = p.typeface ?: Typeface.DEFAULT
                p.typeface = Typeface.create(was, was.style or (if (look.bold) Typeface.BOLD else 0) or (if (look.italic) Typeface.ITALIC else 0))
            }
            if (look.size != 0) p.textSize = p.textSize * look.size / 100f
        }
        override fun updateDrawState(p: TextPaint) {
            updateMeasureState(p)
            if (look.under) p.isUnderlineText = true
            if (look.strike) p.isStrikeThruText = true
            if (look.back != 0) p.bgColor = colors.back(look.back)
            p.color = colors.color(look.color, look.back)
        }
    }

    private inner class PictureLook(override val look: NoteLook, private val pic: NotePic) : ReplacementSpan(), Drawn {
        private val gap = (4 * dense).roundToInt()
        override fun getSize(p: Paint, s: CharSequence?, from: Int, to: Int, fm: Paint.FontMetricsInt?): Int {
            val (w, h) = sizeOf(pic)
            fm?.let { it.ascent = -h - gap; it.top = it.ascent; it.descent = gap; it.bottom = gap }
            return w
        }
        override fun draw(c: Canvas, s: CharSequence?, from: Int, to: Int, x: Float, top: Int, y: Int, bottom: Int, p: Paint) {
            val (w, h) = sizeOf(pic)
            val at = RectF(x, (y - h).toFloat(), x + w, y.toFloat())
            round.rewind()
            round.addRoundRect(at, 12 * dense, 12 * dense, Path.Direction.CW)
            val b = shot(pic)
            c.save()
            c.clipPath(round)
            if (b != null) c.drawBitmap(b, null, at, smooth) else c.drawRect(at, edge)
            c.restore()
        }
    }

    companion object {
        /** What was last copied from a note, with its looks. Used while the clipboard still holds the same words. */
        private var copied: NoteText? = null
        private val reader = Executors.newSingleThreadExecutor()
    }
}

/** The file of [pic], read no bigger than needed for [most] pixels across. */
internal fun readPicture(pic: NotePic, most: Int): Bitmap? = runCatching {
    var n = 1
    while (pic.w / (n * 2) >= most) n *= 2
    BitmapFactory.decodeFile(pic.path, BitmapFactory.Options().apply { inSampleSize = n })
}.getOrNull()
