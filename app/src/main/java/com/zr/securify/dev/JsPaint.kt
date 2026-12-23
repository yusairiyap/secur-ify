package com.zr.securify.dev

import com.zr.securify.dev.CodeFormat.Ink

/**
 * Finds what to colour in JavaScript, reading the whole text once from the start, so comments and
 * template texts that go on for many lines come out right. Answers in flat triples (start, end, ink)
 * in order, because a long script has a hundred thousand of them.
 */
object JsPaint {
    private val WORDS = setOf(
        "async", "await", "break", "case", "catch", "class", "const", "continue", "debugger", "default", "delete", "do", "else", "export", "extends",
        "finally", "for", "from", "function", "get", "if", "import", "in", "instanceof", "let", "new", "of", "return", "set", "static", "super",
        "switch", "this", "throw", "try", "typeof", "var", "void", "while", "with", "yield",
    )
    private val VALUES = setOf("true", "false", "null", "undefined", "NaN", "Infinity")
    /** After these a slash starts a pattern; after any other name it divides. */
    private val BEFORE_PATTERN = setOf("return", "typeof", "case", "in", "of", "delete", "void", "throw", "new", "else", "do", "instanceof", "await", "yield")
    private val INKS = Ink.entries

    class Marks(private val all: IntArray, val size: Int) {
        fun from(i: Int) = all[i * 3]
        fun to(i: Int) = all[i * 3 + 1]
        fun ink(i: Int): Ink = INKS[all[i * 3 + 2]]

        /** The first one that ends after [at]. */
        fun after(at: Int): Int {
            var lo = 0
            var hi = size
            while (lo < hi) { val mid = (lo + hi) ushr 1; if (to(mid) <= at) lo = mid + 1 else hi = mid }
            return lo
        }

        /** The same marks after [out] characters at [at] became [into], until the code is read again. */
        fun moved(at: Int, out: Int, into: Int): Marks {
            val by = into - out
            if (by == 0) return this
            val next = all.copyOf(size * 3)
            for (i in after(at) until size) {
                if (from(i) >= at) next[i * 3] = (from(i) + by).coerceAtLeast(at)
                next[i * 3 + 1] = (to(i) + by).coerceAtLeast(next[i * 3])
            }
            return Marks(next, size)
        }
    }

    fun read(s: String): Marks {
        var out = IntArray(256)
        var n = 0
        fun put(a: Int, b: Int, ink: Ink) {
            if (b <= a) return
            if (n * 3 + 3 > out.size) out = out.copyOf(out.size * 2)
            out[n * 3] = a; out[n * 3 + 1] = b; out[n * 3 + 2] = ink.ordinal; n++
        }
        // How deep in brackets each open ${ of a template is, to know which } ends it.
        val holes = ArrayList<Int>()
        var depth = 0
        var pattern = true
        var i = 0

        fun template(start: Int): Int {
            var k = start
            while (k < s.length) when {
                s[k] == '\\' -> k += 2
                s[k] == '`' -> return k + 1
                s[k] == '$' && s.getOrNull(k + 1) == '{' -> { holes += depth; return k }
                else -> k++
            }
            return s.length
        }

        while (i < s.length) {
            val c = s[i]
            val next = s.getOrNull(i + 1)
            when {
                c.isWhitespace() -> i++
                c == '/' && next == '/' -> {
                    val end = s.indexOf('\n', i).let { if (it < 0) s.length else it }
                    // The lines at the top that say what a userscript is: the word after @ stands out.
                    var k = i + 2
                    while (k < end && s[k] == ' ') k++
                    if (k < end && s[k] == '@') {
                        var w = k + 1
                        while (w < end && !s[w].isWhitespace()) w++
                        put(i, k, Ink.NOTE); put(k, w, Ink.WORD); put(w, end, Ink.TEXT)
                    } else put(i, end, Ink.NOTE)
                    i = end
                }
                c == '/' && next == '*' -> { val e = s.indexOf("*/", i + 2).let { if (it < 0) s.length else it + 2 }; put(i, e, Ink.NOTE); i = e }
                c == '"' || c == '\'' -> {
                    var k = i + 1
                    while (k < s.length && s[k] != c && s[k] != '\n') k += if (s[k] == '\\') 2 else 1
                    k = minOf(s.length, if (k < s.length && s[k] == c) k + 1 else k)
                    put(i, k, Ink.TEXT); i = k; pattern = false
                }
                c == '`' -> { val e = minOf(template(i + 1), s.length); put(i, e, Ink.TEXT); i = e; pattern = false }
                c == '$' && next == '{' && holes.lastOrNull() == depth -> { put(i, i + 2, Ink.WORD); depth++; i += 2; pattern = true }
                c == '{' -> { depth++; i++; pattern = true }
                c == '}' -> {
                    depth--
                    if (holes.lastOrNull() == depth) {
                        holes.removeAt(holes.lastIndex)
                        put(i, i + 1, Ink.WORD)
                        val e = minOf(template(i + 1), s.length)
                        put(i + 1, e, Ink.TEXT)
                        i = e; pattern = false
                    } else { i++; pattern = true }
                }
                c == '/' && pattern -> {
                    var k = i + 1
                    var set = false
                    while (k < s.length && s[k] != '\n' && (set || s[k] != '/')) { if (s[k] == '[') set = true else if (s[k] == ']') set = false; k += if (s[k] == '\\') 2 else 1 }
                    if (k < s.length && s[k] == '/') { k++; while (k < s.length && s[k].isLetter()) k++; put(i, k, Ink.NUMBER); i = k; pattern = false } else i++
                }
                c.isDigit() -> {
                    var k = i + 1
                    while (k < s.length && (s[k].isLetterOrDigit() || s[k] == '.' || s[k] == '_')) k++
                    put(i, k, Ink.NUMBER); i = k; pattern = false
                }
                c.isLetter() || c == '_' || c == '$' || c == '#' -> {
                    var k = i + 1
                    while (k < s.length && (s[k].isLetterOrDigit() || s[k] == '_' || s[k] == '$')) k++
                    val w = s.substring(i, k)
                    var a = k
                    while (a < s.length && s[a] == ' ') a++
                    val dot = i > 0 && s[i - 1] == '.' && s.getOrNull(i - 2) != '.'
                    when {
                        !dot && w in WORDS && s.getOrNull(a) != ':' -> put(i, k, Ink.WORD)
                        !dot && w in VALUES -> put(i, k, Ink.NUMBER)
                        s.getOrNull(a) == '(' -> put(i, k, Ink.CALL)
                        s.getOrNull(a) == ':' || w[0].isUpperCase() -> put(i, k, Ink.NAME)
                    }
                    pattern = !dot && w in BEFORE_PATTERN
                    i = k
                }
                else -> { pattern = c != ')' && c != ']'; i++ }
            }
        }
        return Marks(out, n)
    }
}
