package com.zr.securify

import com.zr.securify.dev.CdpConnection
import com.zr.securify.dev.CodeFormat
import com.zr.securify.dev.DomNode
import com.zr.securify.dev.JsValue
import com.zr.securify.dev.Logs
import com.zr.securify.dev.NetEntry
import com.zr.securify.dev.NetExport
import com.zr.securify.dev.NetKind
import com.zr.securify.dev.Styles
import com.zr.securify.ui.colorIn
import com.zr.securify.ui.matches
import com.zr.securify.ui.uniquePath
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The parts of the developer tools that work without a page. DevToolsLiveTest talks to a real one. */
class DevToolsTest {
    @Test
    fun framesCarryTheirLengthAndMask() {
        val mask = byteArrayOf(1, 2, 3, 4)
        val small = CdpConnection.frame(1, "hello".toByteArray(), mask)
        assertEquals(0x81.toByte(), small[0])
        assertEquals((0x80 or 5).toByte(), small[1])
        assertArrayEquals(mask, small.copyOfRange(2, 6))
        assertEquals("hello", String(ByteArray(5) { (small[6 + it].toInt() xor mask[it and 3].toInt()).toByte() }))
        val middle = CdpConnection.frame(1, ByteArray(300), mask)
        assertEquals(126, middle[1].toInt() and 0x7F)
        assertEquals(300, (middle[2].toInt() and 0xFF shl 8) or (middle[3].toInt() and 0xFF))
        val big = CdpConnection.frame(1, ByteArray(70_000), mask)
        assertEquals(127, big[1].toInt() and 0x7F)
        assertEquals(70_000 + 14, big.size)
    }

    private val rules = JSONObject(
        """{
        "inlineStyle":{"styleSheetId":"i","range":{},"cssProperties":[{"name":"color","value":"red","range":{}}]},
        "matchedCSSRules":[{"rule":{"origin":"regular","selectorList":{"text":".a"},"style":{"styleSheetId":"s","range":{},"cssProperties":[
          {"name":"color","value":"blue","range":{}},
          {"name":"margin","value":"4px !important","important":true,"range":{}},
          {"name":"margin-top","value":"4px"},
          {"name":"width","value":"10px","disabled":true,"range":{}}]}}}],
        "inherited":[{"matchedCSSRules":[{"rule":{"origin":"regular","selectorList":{"text":"body"},"style":{"styleSheetId":"s","range":{},"cssProperties":[
          {"name":"font-size","value":"12px","range":{}},
          {"name":"padding","value":"9px","range":{}}]}}}]}]}""",
    )

    @Test
    fun strongerRulesBeatWeakerOnes() {
        val r = Styles.parse(rules, listOf("body"))
        assertEquals(listOf("element.style", ".a", "body"), r.map { it.selector })
        assertFalse(r[0].props[0].overridden)
        assertTrue(r[1].props.first { it.name == "color" }.overridden)
        assertEquals("4px", r[1].props.first { it.name == "margin" }.value)
        // The pieces of a shorthand weren't written by anyone.
        assertNull(r[1].props.firstOrNull { it.name == "margin-top" })
        assertEquals("body", r[2].inheritedFrom)
    }

    @Test
    fun editingARuleKeepsItsOtherLines() {
        val r = Styles.parse(rules, listOf("body"))
        val a = Styles.rewrite(r[1], 0, "color: green;")
        assertTrue("color: green;" in a && "margin: 4px !important;" in a && "/* width: 10px; */" in a && "blue" !in a)
        assertFalse("margin" in Styles.rewrite(r[1], 1, null))
        // A line that doesn't carry down isn't shown, but must survive an edit.
        assertEquals(listOf("font-size"), r[2].shown.map { it.name })
        assertTrue("padding: 9px;" in Styles.rewrite(r[2], null, "color: red;"))
    }

    @Test
    fun consoleMarkersAreFilledIn() {
        fun s(t: String) = JsValue(t, "string", "", null)
        fun text(vararg v: JsValue) = Logs.format(v.toList()).joinToString(" ") { it.text }
        assertEquals("Hi Ann, 3 left", text(s("%cHi %s, %d left"), s("color:red"), s("Ann"), JsValue("3.7", "number", "", null)))
        assertEquals("100% done", text(s("100%% done"), s("")).trim())
        assertEquals("50% off x", text(s("50% off"), s("x")))
        assertEquals("%s", text(s("%s")))
    }

    private fun entry(url: String, method: String = "GET", status: Int = 200) =
        NetEntry(1, "r", url, method, NetKind.FETCH, 1.0, 1000.0).apply { this.status = status; end = 1.5; mime = "application/json" }

    @Test
    fun requestsCanBeCopied() {
        val e = entry("https://a.test/x?q=it's", "POST").apply { requestHeaders = listOf(":path" to "/x", "Content-Type" to "text/plain"); postData = "a'b" }
        val curl = NetExport.curl(e)
        assertTrue("'https://a.test/x?q=it'\\''s'" in curl && "--data-raw 'a'\\''b'" in curl && ":path" !in curl)
        assertTrue(NetExport.fetch(e).startsWith("fetch(\"https://a.test/x?q=it's\""))
        val har = JSONObject(NetExport.har(listOf(e)) { "t" }).getJSONObject("log").getJSONArray("entries").getJSONObject(0)
        assertEquals("a'b", har.getJSONObject("request").getJSONObject("postData").getString("text"))
        assertEquals(500.0, har.getDouble("time"), 0.01)
    }

    @Test
    fun requestsAreFiltered() {
        val e = entry("https://cdn.test/app.js", status = 404)
        assertTrue(matches(e, "") && matches(e, "app") && matches(e, "status:4") && matches(e, "host:cdn method:get type:json"))
        assertFalse(matches(e, "-app") || matches(e, "status:200") || matches(e, "app other"))
        assertTrue(matches(e, "-other"))
    }

    @Test
    fun codeIsSpreadOut() {
        assertEquals(4, CodeFormat.pretty("{\"a\":1,\"b\":2}", "json").lines().size)
        val js = CodeFormat.pretty("function f(){var a=\"x;{\";return a}", "js")
        assertTrue(js.lines().size >= 4 && "\"x;{\"" in js)
        assertEquals("not json", CodeFormat.pretty("not json", "json"))
        assertEquals("css", CodeFormat.kindOf("https://a.test/s.css?v=1", ""))
        assertEquals(listOf("ab", "cd", "e"), CodeFormat.lines("abcde", 2))
    }

    @Test
    fun aSelectorFindsOneElement() {
        fun node(name: String, parent: DomNode?, id: String? = null) = DomNode(name.hashCode(), 1, name, "", parent).apply { if (id != null) attrs = listOf("id" to id) }
        val body = node("body", null)
        val list = node("ul", body, "menu")
        val a = node("li", list); val b = node("li", list)
        list.children = listOf(a, b)
        assertEquals("#menu > li:nth-of-type(2)", uniquePath(b))
        // An id that would need escaping isn't used.
        val odd = node("div", body, "1:x")
        body.children = listOf(list, odd)
        assertEquals("body > div", uniquePath(odd))
    }

    @Test
    fun coloursAreRead() {
        assertEquals(0xFFFF0000.toInt(), argb("#f00"))
        assertEquals(0xFF112233.toInt(), argb("1px solid #112233"))
        assertEquals(0x80, (argb("#11223380")!! ushr 24))
        assertEquals(0xFF0A141E.toInt(), argb("rgb(10, 20, 30)"))
        assertNull(colorIn("block"))
        assertNull(colorIn("rgb(1)"))
    }

    private fun argb(v: String): Int? = colorIn(v)?.let { c ->
        fun b(x: Float) = Math.round(x * 255)
        (b(c.alpha) shl 24) or (b(c.red) shl 16) or (b(c.green) shl 8) or b(c.blue)
    }
}
