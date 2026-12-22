package com.zr.securify

import com.zr.securify.dev.CdpConnection
import com.zr.securify.dev.CdpHttp
import com.zr.securify.dev.DevPipe
import com.zr.securify.dev.DevSession
import com.zr.securify.dev.DevState
import com.zr.securify.dev.JsValue
import com.zr.securify.dev.LogLevel
import com.zr.securify.dev.NetKind
import com.zr.securify.dev.Throttle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.net.ServerSocket
import java.net.Socket
import java.nio.file.Files
import java.util.concurrent.Executors
import kotlin.concurrent.thread

/**
 * Runs the developer tools against a real Chromium, which speaks the same protocol as WebView.
 * Needs a browser on this computer: set CHROMIUM to its path. Without one the tests are skipped.
 */
class DevToolsLiveTest {
    private lateinit var chrome: Process
    private lateinit var profile: File
    private lateinit var server: ServerSocket
    private var port = 0
    private val main = Executors.newSingleThreadExecutor { r -> Thread(r).apply { isDaemon = true } }
    private val dispatcher = main.asCoroutineDispatcher()
    private val scope = CoroutineScope(dispatcher)
    private lateinit var side: CdpConnection
    private lateinit var session: DevSession
    private val site get() = "http://127.0.0.1:${server.localPort}/"

    private fun pipe(): DevPipe {
        val s = Socket("127.0.0.1", port)
        return object : DevPipe {
            override val input = s.getInputStream()
            override val output = s.getOutputStream()
            override fun close() = s.close()
        }
    }

    @Before fun start() {
        val path = System.getenv("CHROMIUM")
        assumeTrue("Set CHROMIUM to run this", !path.isNullOrEmpty())
        server = ServerSocket(0)
        thread(isDaemon = true) { while (true) { val c = runCatching { server.accept() }.getOrNull() ?: break; thread(isDaemon = true) { runCatching { serve(c) } } } }
        profile = Files.createTempDirectory("sfdt").toFile()
        // Two tabs with the same address: the session has to find its own.
        chrome = ProcessBuilder(path, "--headless", "--no-sandbox", "--disable-gpu", "--no-proxy-server", "--remote-debugging-port=0", "--user-data-dir=$profile", site)
            .redirectErrorStream(true).redirectOutput(File(profile, "log")).start()
        runBlocking {
            val f = File(profile, "DevToolsActivePort")
            until("Chromium starts") { f.exists() && f.readText().contains('\n') }
            port = f.readLines()[0].toInt()
            pipe().use { p ->
                p.output.write("PUT /json/new?$site HTTP/1.1\r\nHost: localhost\r\n\r\n".toByteArray())
                p.output.flush()
                CdpHttp.readHead(p.input)
            }
            until("both tabs open") { runCatching { CdpHttp.targets(::pipe).count { it.url == site } }.getOrDefault(0) == 2 }
        }
        side = CdpConnection(pipe(), CdpHttp.targets(::pipe).last { it.url == site }.path, { main.execute(it) }, { _, _ -> }, {})
        runBlocking { withTimeoutOrNull(10_000) { while (page("document.readyState") != "complete" || page("location.href") != site) delay(25) } }
        session = DevSession(scope, { main.execute(it) }, ::pipe, { site }, { side.call("Runtime.evaluate", JSONObject().put("expression", it)); true })
    }

    @After fun stop() {
        if (!::chrome.isInitialized) return
        if (::session.isInitialized) session.end()
        if (::side.isInitialized) side.close()
        scope.cancel()
        chrome.destroy()
        chrome.waitFor()
        server.close()
        profile.deleteRecursively()
        main.shutdown()
    }

    private suspend fun until(what: String, test: () -> Boolean) {
        val ok = withTimeoutOrNull(10_000) { while (!test()) delay(25); true }
        assertNotNull("Waited too long until $what", ok)
    }

    private suspend fun ui(what: String, test: () -> Boolean) {
        val ok = withTimeoutOrNull(10_000) { while (!withContext(dispatcher) { test() }) delay(25); true }
        assertNotNull("Waited too long until $what (${session.state} ${session.problem} ${session.message})", ok)
    }

    private suspend fun page(code: String): Any? =
        side.call("Runtime.evaluate", JSONObject().put("expression", code).put("returnByValue", true).put("awaitPromise", true)).getJSONObject("result").opt("value")

    private suspend fun ready() {
        withContext(dispatcher) { session.connect() }
        ui("connected") { session.state == DevState.ON }
    }

    @Test fun findsItsOwnTab() = runBlocking {
        page("window.mine=42")
        ready()
        withContext(dispatcher) { session.run("window.mine") }
        ui("the answer") { session.console.any { it.level == LogLevel.RESULT && it.text == "42" } }
        assertEquals("the marker is gone", "undefined", page("typeof window[Symbol.for('sfdt.tab')]"))
    }

    @Test fun elements() = runBlocking {
        ready()
        withContext(dispatcher) { session.pickAt(0.02f, 0.05f) }
        ui("the title is picked") { session.picked?.attr("id") == "title" }
        ui("styles arrive") { session.rules.any { it.selector == "#title" } && session.computed.isNotEmpty() && session.box != null }
        withContext(dispatcher) {
            assertTrue("the tree opened down to it", session.rows.any { it.node === session.picked })
            assertEquals(listOf(10, 10, 10, 10), session.box!!.padding)
            val general = session.rules.first { it.selector == "h1" }
            assertTrue("a weaker rule is crossed out", general.shown.first { it.name == "color" }.overridden)
        }
        // Edit, switch off, and add a line, each checked in the page.
        val color = "getComputedStyle(document.getElementById('title')).color"
        suspend fun edit(index: Int?, text: String?) = withContext(dispatcher) { session.editStyle(session.rules.first { it.selector == "#title" }, index, text) }.join()
        val at = session.rules.first { it.selector == "#title" }.shown.first { it.name == "color" }
        edit(at.index, "color: rgb(1, 2, 3);")
        assertEquals("rgb(1, 2, 3)", page(color))
        ui("the edit shows") { session.rules.first { it.selector == "#title" }.shown.any { it.value == "rgb(1, 2, 3)" } }
        edit(at.index, com.zr.securify.dev.Styles.line(session.rules.first { it.selector == "#title" }.shown.first { it.name == "color" }, true))
        assertEquals("the weaker rule takes over", "rgb(0, 0, 255)", page(color))
        ui("it shows as off") { session.rules.first { it.selector == "#title" }.shown.any { it.name == "color" && it.disabled } }
        withContext(dispatcher) { session.editStyle(session.rules.first(), null, "opacity: 0.5;") }.join()
        assertEquals("0.5", page("document.getElementById('title').style.opacity"))
        // An inherited rule keeps the lines that don't carry down.
        ui("the parent's rule") { session.rules.any { it.selector == "main" } }
        val up = session.rules.first { it.selector == "main" }
        withContext(dispatcher) { session.editStyle(up, up.shown.first().index, "font-size: 20px;") }.join()
        assertEquals("300px", page("getComputedStyle(document.querySelector('main')).width"))
        // The page changes and the tree follows.
        page("document.getElementById('title').setAttribute('data-x','1');var p=document.createElement('p');p.id='late';document.querySelector('main').prepend(p);1")
        ui("a new attribute") { session.picked?.attr("data-x") == "1" }
        ui("a new element") { session.rows.any { it.node.attr("id") == "late" } }
        withContext(dispatcher) { session.remove(session.rows.first { it.node.attr("id") == "late" }.node) }.join()
        assertEquals(true, page("document.getElementById('late')===null"))
        withContext(dispatcher) { session.find("#deep") }.join()
        ui("the search shows it") { session.picked?.attr("id") == "deep" && session.found == "1 of 1" }
        withContext(dispatcher) { session.run("$0.id") }
        ui("$0 is the picked element") { session.console.any { it.level == LogLevel.RESULT && it.text == "deep" } }
        page("document.querySelector('#shadow').attachShadow({mode:'open'}).innerHTML='<b id=inner>x</b>';1")
        withContext(dispatcher) { session.toggle(session.rows.first { it.node.attr("id") == "shadow" }.node) }
        ui("a shadow root") { session.rows.any { it.node.label == "shadow root" } }
    }

    @Test fun picksBeforeOpening() = runBlocking {
        page(com.zr.securify.dev.PageScripts.keep(0.02f, 0.05f))
        ready()
        ui("the kept element") { session.picked?.attr("id") == "title" }
    }

    @Test fun console() = runBlocking {
        page("console.log('early %d', 5)")
        ready()
        ui("earlier lines come back") { session.console.any { it.text == "early 5" } }
        page("console.warn('careful');for(var i=0;i<3;i++)console.log('same');console.log({a:1,b:[1,2]});setTimeout(function(){missing.thing()},0);1")
        ui("a warning") { session.console.any { it.level == LogLevel.WARNING && it.text == "careful" } }
        ui("repeats are counted") { session.console.any { it.text == "same" && it.times == 3 } }
        ui("the error") { session.console.any { it.level == LogLevel.ERROR && "missing is not defined" in it.text } }
        val o = session.console.flatMap { it.values }.first { it.text.startsWith("{a: 1") }
        val inside: List<Pair<String, JsValue>> = withContext(dispatcher) { session.inside(o.objectId!!) }
        assertEquals("1", inside.first { it.first == "a" }.second.text)
        withContext(dispatcher) { session.run("await Promise.resolve(7)"); session.run("nope()") }
        ui("waits for promises") { session.console.any { it.level == LogLevel.RESULT && it.text == "7" } }
        ui("says what went wrong") { session.console.any { it.level == LogLevel.ERROR && "nope is not defined" in it.text } }
        assertTrue("location" in withContext(dispatcher) { session.complete("window.locat") })
    }

    @Test fun network() = runBlocking {
        ready()
        withContext(dispatcher) { session.reload(false) }
        ui("the page and its files") { session.network.any { it.kind == NetKind.DOC && it.done } && session.network.any { it.name == "app.js" && it.done } }
        page("fetch('/api?x=1',{method:'POST',headers:{'Content-Type':'application/json'},body:'{\"q\":1}'}).then(function(r){return r.text()})")
        ui("a request from a script") { session.network.any { it.name == "api?x=1" && it.done } }
        val e = session.network.first { it.name == "api?x=1" }
        assertEquals(200, e.status)
        assertEquals("""{"ok":true}""", withContext(dispatcher) { session.body(e) }!!.text)
        assertEquals("""{"q":1}""", withContext(dispatcher) { session.sent(e) })
        withContext(dispatcher) { session.block("*api*", true) }.join()
        page("fetch('/api?x=2').catch(function(){return 1})")
        ui("a blocked request") { session.network.any { it.name == "api?x=2" && it.error?.startsWith("Blocked") == true } }
        withContext(dispatcher) { session.block("*api*", false) }.join()
        withContext(dispatcher) { session.conditions(throttle = Throttle.OFFLINE) }.join()
        assertEquals("off", page("fetch('/api?x=3').then(function(){return 'on'},function(){return 'off'})"))
        withContext(dispatcher) { session.resetConditions() }.join()
        assertEquals("on", page("fetch('/api?x=4').then(function(){return 'on'},function(){return 'off'})"))
    }

    @Test fun storageFilesAndChecks() = runBlocking {
        ready()
        page("localStorage.setItem('k','v');document.cookie='c=1';1")
        withContext(dispatcher) { session.loadStorage() }.join()
        assertEquals(listOf("k" to "v"), session.stored!!.local)
        assertEquals("1", session.stored!!.cookies.first { it.name == "c" }.value)
        withContext(dispatcher) { session.setStored(true, "k", "it's \"new\"") }.join()
        assertEquals("it's \"new\"", page("localStorage.getItem('k')"))
        withContext(dispatcher) { session.setCookie(session.stored!!.cookies.first(), "c", "2") }.join()
        assertEquals("c=2", page("document.cookie"))
        ui("the list again") { session.stored!!.cookies.any { it.value == "2" } }
        withContext(dispatcher) { session.dropCookie(session.stored!!.cookies.first()) }.join()
        assertEquals("", page("document.cookie"))
        withContext(dispatcher) { session.loadFiles() }.join()
        val js = session.files.first { it.url.endsWith("app.js") }
        assertTrue("var loaded" in withContext(dispatcher) { session.read(js) }!!.text)
        withContext(dispatcher) { session.check() }.join()
        val r = session.report!!
        assertTrue(r.findings.any { !it.good && it.title == "Pictures without a description" })
        assertTrue(r.info.any { it.first == "Title" && it.second == "Test page" })
    }

    @Test fun conditions() = runBlocking {
        ready()
        withContext(dispatcher) { session.conditions(scheme = "dark", calm = true, vision = "achromatopsia", agent = com.zr.securify.dev.Agent.IPHONE) }.join()
        assertEquals(true, page("matchMedia('(prefers-color-scheme: dark)').matches && matchMedia('(prefers-reduced-motion: reduce)').matches"))
        assertTrue("iPhone" in page("navigator.userAgent").toString())
        withContext(dispatcher) { session.showOutline(true); session.editText(true) }.join()
        assertEquals("on", page("document.designMode"))
        withContext(dispatcher) { session.resetConditions() }.join()
        assertTrue("iPhone" !in page("navigator.userAgent").toString())
        // A lost conversation is picked up again.
        page("location.reload();1")
        ui("loaded again") { session.loads >= 1 }
        ui("the new page's tree") { session.rows.any { it.node.name == "body" } }
    }

    private fun serve(c: Socket) = c.use {
        val input = c.getInputStream().buffered()
        val head = CdpHttp.readHead(input)
        CdpHttp.header(head, "content-length")?.toInt()?.let { n -> CdpHttp.readExactly(input, n) }
        val path = head.lineSequence().first().split(' ')[1].substringBefore('?')
        val (type, body) = when (path) {
            "/" -> "text/html" to HTML
            "/app.js" -> "text/javascript" to "var loaded = true;"
            "/api" -> "application/json" to """{"ok":true}"""
            else -> "image/svg+xml" to """<svg xmlns="http://www.w3.org/2000/svg" width="5" height="5"/>"""
        }
        c.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Type: $type\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body".toByteArray())
        c.getOutputStream().flush()
    }

    private companion object {
        const val HTML = """<!doctype html><html lang="en"><head><title>Test page</title><style>
            body{margin:0} main{font-size:16px;width:300px} h1{color:rgb(0,0,255);margin:0} #title{color:red;padding:10px}
            </style><script src="/app.js"></script></head><body><main><h1 id="title">Hello</h1><img src="/a.svg"><div id="shadow"></div>
            <div><div><div><div><div><i id="deep">deep</i></div></div></div></div></div></main></body></html>"""
    }
}
