package com.zr.securify

import com.zr.securify.core.LockRules
import com.zr.securify.data.Article
import com.zr.securify.data.ReaderLook
import com.zr.securify.data.ReaderPage
import com.zr.securify.data.SavedPage
import com.zr.securify.data.SavedPages
import com.zr.securify.ext.CodeEdit
import com.zr.securify.ext.CodeEdit.At
import com.zr.securify.ext.ExtBuild
import com.zr.securify.ext.StoreUpdates
import com.zr.securify.ext.UrlRules
import com.zr.securify.ext.UserScript
import com.zr.securify.ext.ScriptMeta
import com.zr.securify.ui.PopupRoom
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class AddonsTest {
    @Test fun lockWaits() {
        assertFalse(LockRules.over(0, 1_000_000, 0))
        assertTrue(LockRules.over(1000, 1000, 0))
        assertFalse(LockRules.over(1000, 60_999, 60))
        assertTrue(LockRules.over(1000, 61_000, 60))
    }

    @Test fun screenHidden() {
        assertTrue(LockRules.hides("always", false))
        assertTrue(LockRules.hides("secure", true))
        assertFalse(LockRules.hides("secure", false))
        assertFalse(LockRules.hides("off", true))
    }

    private fun article(html: String): Article? = ReaderPage.read(JSONObject.quote(JSONObject().put("title", "A <b> title").put("html", html).put("size", html.length).put("words", 160).toString()), "https://a.test/x")

    @Test fun readerPageRunsNothing() {
        val a = article("<p>" + "Hello there. ".repeat(80) + "</p><script>bad()</script>") ?: return fail("Not read")
        val page = ReaderPage.html(a, ReaderLook(), dark = false, top = 1, bottom = 2)
        assertTrue("default-src 'none'" in page && "script-src" !in page)
        assertTrue(page.indexOf("Content-Security-Policy") < page.indexOf("<main>"))
        assertTrue("A &lt;b&gt; title" in page)
    }

    @Test fun readerNothingToRead() { assertNull(ReaderPage.read("null", "https://a.test/")); assertNull(ReaderPage.read(null, "https://a.test/")) }

    @Test fun spokenPieces() {
        val text = "One sentence here. ".repeat(50).trim()
        val parts = ReaderPage.pieces(text, 100)
        assertTrue(parts.all { it.length <= 100 && it.endsWith(".") })
        assertEquals(text, parts.joinToString(" "))
        assertEquals("x".repeat(250), ReaderPage.pieces("x".repeat(250), 100).joinToString(""))
    }

    @Test fun savedList() {
        val l = listOf(SavedPage("p1", "https://a.test/", "A \"quote\"", 5, 9))
        val back = SavedPages.read(SavedPages.write(l)).single()
        assertEquals("A \"quote\"", back.title); assertEquals(9L, back.size)
        // An ID is part of a file name, so nothing that could point elsewhere gets in.
        assertTrue(SavedPages.read("""[{"id":"../x","url":"u"}]""").isEmpty())
        assertTrue(SavedPages.read("oops").isEmpty())
        assertTrue(SavedPages.same("https://a.test/x/#top", "https://a.test/x"))
    }

    @Test fun editorIndents() {
        assertEquals(At("if (a) {\n    ", 13), CodeEdit.indent(At("if (a) {", 8), At("if (a) {\n", 9)))
        assertEquals(At("f({\n    \n})", 8), CodeEdit.indent(At("f({})", 3), At("f({\n})", 4)))
        assertEquals(At("  a\n  ", 6), CodeEdit.indent(At("  a", 3), At("  a\n", 4)))
        assertEquals(At("\nab", 1), CodeEdit.indent(At("ab", 0), At("\nab", 1)))
        assertEquals(At("ax", 2), CodeEdit.indent(At("a", 1), At("ax", 2)))
    }

    @Test fun editorPutsAndFinds() {
        assertEquals(At("a(b)c", 2, 3), CodeEdit.wrap(At("abc", 1, 2), "(", ")"))
        assertEquals(At("a;c", 2), CodeEdit.put(At("abc", 2, 1), ";"))
        assertEquals(4, CodeEdit.find("one One", "one", 1))
        assertEquals(0, CodeEdit.find("one One", "one", 5))
        assertEquals(4, CodeEdit.find("one One", "one", 0, back = true))
        assertEquals(0, CodeEdit.find("one One", "one", 4, back = true))
        assertNull(CodeEdit.find("one", "two", 0))
    }

    @Test fun editsUndone() {
        val e = CodeEdit.Edits()
        var t = StringBuilder("ab")
        fun type(at: Int, out: String, into: String, now: Long, join: Boolean = false) { t.replace(at, at + out.length, into); e.add(at, out, into, now, join) }
        type(2, "", "c", 1000); type(2, "c", "cd", 1100) // a keyboard putting the word back with one more letter
        type(4, "", "\n", 1200); type(5, "", "    ", 1200, join = true)
        assertEquals("abcd\n    ", t.toString())
        val back = { e.undo { t.replace(it.at, it.at + it.into.length, it.out) } }
        val again = { e.redo { t.replace(it.at, it.at + it.out.length, it.into) } }
        back(); assertEquals("abcd", t.toString()); back(); assertEquals("ab", t.toString()); assertFalse(e.canUndo)
        again(); assertEquals("abcd", t.toString()); again(); assertEquals("abcd\n    ", t.toString()); assertFalse(e.canRedo)
        assertArrayEquals(intArrayOf(0, 2, 3), CodeEdit.starts("a\n\nb")); assertEquals(3, CodeEdit.longest("a\nbcd\n"))
    }

    @Test fun codeColours() {
        fun of(code: String) = com.zr.securify.dev.JsPaint.read(code).let { m -> (0 until m.size).map { code.substring(m.from(it), m.to(it)) to m.ink(it).name } }
        assertEquals(listOf("// " to "NOTE", "@match" to "WORD", " x" to "TEXT"), of("// @match x"))
        assertEquals(listOf("const" to "WORD", "/a[/]\"/g" to "NUMBER", "'x'" to "TEXT"), of("const a = b / c, d = /a[/]\"/g + 'x'"))
        assertEquals(listOf("/* 'a\nb */" to "NOTE", "go" to "CALL", "null" to "NUMBER"), of("/* 'a\nb */ go(null)"))
        assertEquals(listOf("`a " to "TEXT", "\${" to "WORD", "x" to "CALL", "}" to "WORD", " b\n`" to "TEXT", "if" to "WORD"), of("`a \${x({})} b\n`; if"))
        for (odd in listOf("'", "`\${", "/", "\\", "`\\", "'\\", "}}}", "/*", "/[")) of(odd)
    }

    @Test fun scriptLinks() {
        assertTrue(ScriptMeta.isLink("https://update.greasyfork.org/scripts/1/A%20b.user.js"))
        assertTrue(ScriptMeta.isLink("https://raw.githubusercontent.com/a/b/main/c.user.js?x=1"))
        assertFalse("a page about it", ScriptMeta.isLink("https://github.com/a/b/blob/main/c.user.js"))
    }

    @Test fun exitReports() {
        val anr = "\"other\" x\n  at a.b(C)\n\"main\" prio=5\n  | group\n  at com.zr.X.y(X.kt:1)\n  at android.os.Looper.loop(L)\n"
        assertTrue(com.zr.securify.core.LastExit.gist(anr.toByteArray(), true).startsWith("at com.zr.X.y"))
        // Built like Android builds it: tag, length, content.
        fun num(n: Int, v: Int): ByteArray { var x = v; val o = ArrayList<Byte>(); o += (n shl 3 and 127 or if (n > 15) 128 else 0).toByte(); if (n > 15) o += (n shr 4).toByte(); while (x > 127) { o += (x and 127 or 128).toByte(); x = x shr 7 }; o += x.toByte(); return o.toByteArray() }
        fun put(n: Int, b: ByteArray): ByteArray { val head = num(n, b.size); head[0] = (head[0].toInt() or 2).toByte(); return head + b }
        fun put(n: Int, s: String) = put(n, s.toByteArray())
        fun frame(f: String, file: String) = put(4, num(1, 300) + put(4, f) + put(6, file))
        fun thread(id: Int, name: String, frames: ByteArray) = put(16, num(1, id) + put(2, num(1, id) + put(2, name) + put(5, "my secret memory") + frames))
        val fault = num(5, 700) + num(6, 700) + put(10, num(1, 11) + put(2, "SIGSEGV") + put(4, "SEGV_MAPERR") + num(8, 1) + num(9, 16)) +
            thread(701, "other", frame("sleep", "/x/libc.so")) + thread(700, "zr.securify", frame("", "/y/libwebviewchromium.so") + frame("run", "/x/libart.so"))
        assertEquals("SIGSEGV SEGV_MAPERR at 0x10\nThread: zr.securify (main)\n#0 libwebviewchromium.so +0x12c\n#1 libart.so run", com.zr.securify.core.LastExit.gist(fault, false))
        assertTrue(com.zr.securify.core.LastExit.gist(byteArrayOf(82, 127), false).startsWith("The report couldn't be read"))
    }

    @Test fun storeAnswers() {
        val id = "abcdefghijklmnopabcdefghijklmnop"
        val xml = """<?xml version="1.0"?><gupdate><app appid="$id" status="ok"><updatecheck codebase="https://x/y.crx" status="ok" version="1.2.3"/></app><app appid="${id.reversed()}" status="ok"><updatecheck status="noupdate"/></app></gupdate>"""
        assertEquals(mapOf(id to "1.2.3"), StoreUpdates.read(xml))
        assertTrue("x=id%3D$id%26v%3D1.0%26uc" in StoreUpdates.url(mapOf(id to "1.0"), "140", false))
    }

    @Test fun popupPlaces() {
        assertTrue("a phone slides", PopupRoom.slides(411, 880))
        assertFalse(PopupRoom.slides(1280, 800))
        val (w, h) = PopupRoom.most(1280, 800)
        assertTrue("the page stays in sight", w <= 1280 / 2 && h < 800 * 3 / 4)
        assertEquals(1f, PopupRoom.shrink(300, 411)); assertEquals(0.5f, PopupRoom.shrink(800, 400)); assertEquals(0.5f, PopupRoom.shrink(2000, 400))
    }

    /** What the app puts in a page for a script and an extension, run in a real browser. */
    @Test fun runsInABrowser() {
        val chromium = System.getenv("CHROMIUM") ?: ""
        assumeTrue(chromium.isNotEmpty())
        val js = File("src/main/assets/js").takeIf { it.isDirectory } ?: File("app/src/main/assets/js")
        val code = "// ==UserScript==\n// @name T\n// @match file:///*\n// @include *\n// @grant GM_getValue\n// @grant GM_addStyle\n// @require https://lib.test/a.js\n// ==/UserScript==\nGM_addStyle('p{color:red}');document.title=[GM_getValue('n'),lib(),typeof GM_openInTab,GM_info.script.name,this===window,unsafeWindow===window].join()// end"
        val s = UserScript("id", File("x")).also { it.code = code; it.meta = ScriptMeta.read(code)!! }
        val bridge = ExtBuild.Bridge("_b", "k")
        val first = ExtBuild.script(File(js, "gm.js").readText(), s, bridge, JSONObject().put("n", "</script>\u2028ok"), JSONObject().put("https://lib.test/a.js", JSONObject().put("text", "function lib(){return 7}// no new line")))
        val any = com.zr.securify.ext.ExtManifest.script(JSONObject("""{"matches":["<all_urls>"],"js":["a.js"],"run_at":"document_end"}"""))
        val main = ExtBuild.main(any, emptyList(), "document.title+='main'")
        val dir = File.createTempFile("page", "").also { it.delete(); it.mkdirs() }
        try {
            File(dir, "gm.js").writeText(first)
            File(dir, "main.js").writeText(main)
            File(dir, "p.html").writeText("<!doctype html><script>window._b={postMessage:function(s){}}</script><script src=gm.js></script><script src=main.js></script><body><p>x</p>")
            val p = ProcessBuilder(chromium, "--headless", "--no-sandbox", "--disable-gpu", "--virtual-time-budget=2000", "--user-data-dir=" + File(dir, "u").path, "--dump-dom", File(dir, "p.html").toURI().toString()).redirectError(ProcessBuilder.Redirect.to(File("/dev/null"))).start()
            val out = p.inputStream.bufferedReader().readText()
            val title = Regex("<title>([\\s\\S]*?)</title>").find(out)?.groupValues?.get(1)
            assertEquals("&lt;/script&gt;\u2028ok,7,undefined,T,true,true", title)
            assertTrue("<style>p{color:red}</style>" in out)
            assertTrue(UrlRules.hits(any.matches, "https://a.test/"))
        } finally { dir.deleteRecursively() }
    }

    @Test fun `closed in the background for memory is no crash`() {
        val low = android.app.ApplicationExitInfo.REASON_LOW_MEMORY
        assertTrue(com.zr.securify.core.LastExit.wasBehind(low, 400)) // cached
        assertFalse(com.zr.securify.core.LastExit.wasBehind(low, 100)) // on screen
        assertFalse(com.zr.securify.core.LastExit.wasBehind(low, 125)) // playing
        assertFalse(com.zr.securify.core.LastExit.wasBehind(android.app.ApplicationExitInfo.REASON_ANR, 400))
    }

    @Test fun `a crash is put down to the build that ran then`() {
        val b = listOf(com.zr.securify.core.LastExit.AppBuild("aaa/171", 100), com.zr.securify.core.LastExit.AppBuild("bbb/172", 200))
        fun at(t: Long) = com.zr.securify.core.LastExit.whichBuild(b, t)
        assertEquals("Build: an older one, before bbb/172 was put on", at(50))
        assertEquals("Build: aaa/171, before bbb/172 was put on", at(150))
        assertEquals("Build: bbb/172, the one running now", at(250))
    }
}
