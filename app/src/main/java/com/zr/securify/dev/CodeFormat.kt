package com.zr.securify.dev

import org.json.JSONArray
import org.json.JSONObject

/** Makes squeezed code readable. Only for looking at: it never changes what the page runs. */
object CodeFormat {
    fun kindOf(url: String, mime: String): String {
        val m = mime.lowercase()
        val ext = url.substringBefore('?').substringBefore('#').substringAfterLast('.', "").lowercase()
        return when {
            m.contains("json") || ext == "json" -> "json"
            m.contains("javascript") || m.contains("ecmascript") || ext == "js" || ext == "mjs" -> "js"
            m.contains("css") || ext == "css" -> "css"
            m.contains("html") || m.contains("xml") || m.contains("svg") -> "html"
            else -> "text"
        }
    }

    fun pretty(text: String, kind: String): String = when (kind) {
        "json" -> runCatching {
            val t = text.trim()
            if (t.startsWith("[")) JSONArray(t).toString(2) else JSONObject(t).toString(2)
        }.getOrDefault(text)
        "js", "css" -> braces(text, kind == "css")
        else -> text
    }

    /** Breaks lines at braces and semicolons, leaving strings, comments and patterns alone. */
    private fun braces(s: String, css: Boolean): String {
        val out = StringBuilder(s.length + s.length / 4)
        var depth = 0
        var parens = 0
        var i = 0
        var last = ' '
        fun newline() {
            while (out.isNotEmpty() && out.last() == ' ') out.setLength(out.length - 1)
            if (out.isNotEmpty() && out.last() != '\n') out.append('\n')
            repeat(depth.coerceIn(0, 40)) { out.append("  ") }
        }
        fun skipTo(end: Int) {
            out.append(s, i, end)
            i = end
        }
        while (i < s.length) {
            val c = s[i]
            when {
                c == '"' || c == '\'' || (c == '`' && !css) -> { skipTo(quoted(s, i)); last = c; continue }
                c == '/' && i + 1 < s.length && s[i + 1] == '*' -> {
                    val e = s.indexOf("*/", i + 2)
                    skipTo(if (e < 0) s.length else e + 2)
                    continue
                }
                !css && c == '/' && i + 1 < s.length && s[i + 1] == '/' -> {
                    val e = s.indexOf('\n', i)
                    skipTo(if (e < 0) s.length else e)
                    newline()
                    if (i < s.length) i++
                    continue
                }
                !css && c == '/' && (last in "(,=:[!&|?{};+-*%~^<>\n " && !endsWithValue(out)) -> { skipTo(pattern(s, i)); last = '/'; continue }
                c == '\n' || c == '\r' || c == '\t' || c == ' ' -> {
                    // Existing line breaks stay in scripts, where they can end a statement.
                    if (c == '\n' && !css && parens == 0) newline()
                    else if (out.isNotEmpty() && !out.last().isWhitespace()) out.append(' ')
                    i++
                    continue
                }
                c == '(' || c == '[' -> { parens++; out.append(c) }
                c == ')' || c == ']' -> { parens = (parens - 1).coerceAtLeast(0); out.append(c) }
                c == '{' -> {
                    if (out.isNotEmpty() && !out.last().isWhitespace() && out.last() !in "({[!$") out.append(' ')
                    out.append(c)
                    depth++
                    if (i + 1 < s.length && s[i + 1] == '}') { depth--; out.append('}'); i++ } else newline()
                }
                c == '}' -> {
                    depth = (depth - 1).coerceAtLeast(0)
                    newline()
                    out.append(c)
                    val next = s.getOrNull(i + 1)
                    if (next != null && next !in ",;)].(") newline()
                }
                c == ';' -> { out.append(c); if (parens == 0 || (css && depth > 0)) newline() }
                c == ',' -> { out.append(c); if (css && depth == 0 && parens == 0) newline() else if (s.getOrNull(i + 1)?.isWhitespace() == false) out.append(' ') }
                css && c == ':' && depth > 0 -> { out.append(c); if (looksLikeValue(s, i)) out.append(' ') }
                else -> out.append(c)
            }
            last = c
            i++
        }
        return out.toString().lineSequence().map { it.trimEnd() }.joinToString("\n").trim()
    }

    /** In CSS, "a:hover {" and "color:red;" both have a colon; only the second gets a space. */
    private fun looksLikeValue(s: String, at: Int): Boolean {
        for (j in at + 1 until minOf(s.length, at + 400)) when (s[j]) { ';', '}' -> return true; '{' -> return false }
        return true
    }

    /** After a name, number or closing bracket a slash divides; anywhere else it starts a pattern. */
    private fun endsWithValue(out: CharSequence): Boolean {
        val end = out.indexOfLast { !it.isWhitespace() }
        if (end < 0) return false
        val c = out[end]
        if (c == ')' || c == ']') return true
        if (!c.isLetterOrDigit() && c != '_' && c != '$') return false
        var a = end
        while (a >= 0 && (out[a].isLetterOrDigit() || out[a] == '_' || out[a] == '$')) a--
        return out.substring(a + 1, end + 1) !in setOf("return", "typeof", "case", "in", "of", "delete", "void", "throw", "new")
    }

    private fun quoted(s: String, from: Int): Int {
        val q = s[from]
        var j = from + 1
        while (j < s.length) {
            if (s[j] == '\\') { j += 2; continue }
            if (s[j] == q) return j + 1
            if (s[j] == '\n' && q != '`') return j
            j++
        }
        return s.length
    }

    private fun pattern(s: String, from: Int): Int {
        var j = from + 1
        var set = false
        while (j < s.length && s[j] != '\n') {
            when {
                s[j] == '\\' -> { j += 2; continue }
                s[j] == '[' -> set = true
                s[j] == ']' -> set = false
                s[j] == '/' && !set -> return j + 1
            }
            j++
        }
        return from + 1
    }

    /** Lines short enough to draw. One line can be a whole squeezed file. */
    fun lines(text: String, most: Int = 1000): List<String> {
        val out = ArrayList<String>()
        for (l in text.lineSequence()) if (l.length <= most) out.add(l) else out.addAll(l.chunked(most))
        return out
    }

    enum class Ink { PLAIN, WORD, TEXT, NUMBER, NOTE, CALL, NAME }

    private val WORDS = setOf(
        "async", "await", "break", "case", "catch", "class", "const", "continue", "default", "delete", "do", "else", "export", "extends", "false",
        "finally", "for", "from", "function", "if", "import", "in", "instanceof", "let", "new", "null", "of", "return", "static", "super",
        "switch", "this", "throw", "true", "try", "typeof", "undefined", "var", "void", "while", "yield",
    )
    private val TOKEN = Regex("""(//.*|/\*.*?(?:\*/|$)|<!--.*?(?:-->|$))|("(?:[^"\\]|\\.)*"?|'(?:[^'\\]|\\.)*'?|`(?:[^`\\]|\\.)*`?)|(\b\d[\w.%]*|#[0-9a-fA-F]{3,8}\b)|([A-Za-z_$][\w$-]*)""")

    /** Which parts of a line to colour: start, end and how. */
    fun paint(line: String, kind: String): List<Triple<Int, Int, Ink>> {
        if (kind == "text" || line.length > 1000) return emptyList()
        if (kind == "js") return JsPaint.read(line).let { m -> (0 until m.size).map { Triple(m.from(it), m.to(it), m.ink(it)) } }
        val out = ArrayList<Triple<Int, Int, Ink>>()
        for (m in TOKEN.findAll(line)) {
            val ink = when {
                // "https://..." in a stylesheet or page isn't a comment.
                m.groups[1] != null -> if (m.value.startsWith("//") && kind != "js") continue else Ink.NOTE
                m.groups[2] != null -> if (kind == "html" && m.value.startsWith("'")) continue else Ink.TEXT
                m.groups[3] != null -> Ink.NUMBER
                (kind == "js" || kind == "json") && m.value in WORDS -> Ink.WORD
                kind == "html" && m.range.first > 0 && (line[m.range.first - 1] == '<' || line[m.range.first - 1] == '/') -> Ink.WORD
                else -> continue
            }
            out.add(Triple(m.range.first, m.range.last + 1, ink))
        }
        return out
    }
}
