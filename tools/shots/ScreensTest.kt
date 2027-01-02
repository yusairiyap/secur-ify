package com.zr.securify

import androidx.compose.runtime.setValue
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import com.zr.securify.core.AppLock
import com.zr.securify.core.BackupData
import com.zr.securify.core.BrowserProfile
import com.zr.securify.core.ProfileList
import com.zr.securify.core.Profiles
import com.zr.securify.core.Shared
import androidx.compose.ui.test.onAllNodesWithText
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.ui.layout.onSizeChanged
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.KeyEvent
import com.zr.securify.browser.Axis
import com.zr.securify.dev.*
import com.zr.securify.ui.*
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.getOrNull
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import androidx.compose.ui.test.performSemanticsAction
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

abstract class ScreensBase {
    lateinit var act: MainActivity
    val app get() = act.app!!
    @get:org.junit.Rule val rule = androidx.compose.ui.test.junit4.createEmptyComposeRule()
    fun idle(ms: Long = 700) {
        rule.mainClock.autoAdvance = false
        // The clock is stepped by hand, and Compose is told about changes itself: without that the
        // pictures lag one step behind.
        repeat(((ms + 99) / 100).toInt()) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(100) }
    }
    fun shot(name: String, wait: Long = 700) {
        idle(wait)
        val v = act.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        File(System.getProperty("shots"), "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) }
        println("SHOT $name ${v.width}x${v.height}")
    }
    /** Like [shot], with the panels and dialogs that have a window of their own, as on a phone. */
    fun shotAll(name: String, wait: Long = 700) {
        idle(wait)
        val g = Class.forName("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null)!!
        @Suppress("UNCHECKED_CAST") val all = g.javaClass.getDeclaredField("mViews").apply { isAccessible = true }.get(g) as List<android.view.View>
        val v = act.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        for (w in all) { val at = IntArray(2); w.getLocationOnScreen(at); c.save(); c.translate(at[0].toFloat(), at[1].toFloat()); w.draw(c); c.restore() }
        File(System.getProperty("shots"), "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }
    fun key(code: Int, meta: Int = 0) {
        val t = android.os.SystemClock.uptimeMillis()
        for (a in listOf(0, 1)) act.dispatchKeyEvent(KeyEvent(t, t, a, code, 0, meta))
        idle()
    }
    /**
     * Android's native side looks its classes up once, on whichever thread needs them first. When that's a thread
     * reading a picture, the look-up fails here and takes the whole run down, so it's done up front.
     */
    @org.junit.Before fun nativeSide() {
        val f = File.createTempFile("warm", ".png"); val b = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) }
        java.io.FileInputStream(f).use { android.graphics.BitmapFactory.decodeFileDescriptor(it.fd) }; b.copyPixelsToBuffer(java.nio.ByteBuffer.allocateDirect(64)); f.delete()
    }
    fun start(devTools: Boolean) {
        act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        app.settings.update { onboarded = true; this.devTools = devTools }
        idle(1500)
        app.ui.closeAll(); idle()
    }
    fun tabs() {
        val m = app.model
        val names = listOf("News today" to "https://www.bbc.test/", "Kotlin docs" to "https://kotlinlang.test/docs", "Weather" to "https://weather.test/", "Recipes for a rainy day" to "https://food.test/r/1", "Maps" to "https://maps.test/")
        for ((t, u) in names) m.newTab(secure = false, url = u).title = t
        m.newTab(secure = true, url = "https://secret.test/").title = "Private thing"
        val g = m.newGroup(m.tabs[2].id, "Work"); m.addToGroup(m.tabs[3].id, g.id)
        m.splitPane(m.focusedPane, Axis.values()[0]); m.newTab(secure = false, url = "https://two.test/").title = "In the other pane"
        idle()
    }
    fun media(n: String, v: Any?) { @Suppress("UNCHECKED_CAST") (com.zr.securify.web.MediaCenter::class.java.getDeclaredField(n + "\$delegate").apply { isAccessible = true }.get(com.zr.securify.web.MediaCenter) as androidx.compose.runtime.MutableState<Any?>).value = v }
    /** A made-up video frame: hills under an evening sky. */
    fun frame() = android.graphics.Bitmap.createBitmap(640, 360, android.graphics.Bitmap.Config.ARGB_8888).also { b ->
        val c = android.graphics.Canvas(b); val p = android.graphics.Paint(1)
        p.shader = android.graphics.LinearGradient(0f, 0f, 0f, 260f, 0xFF27408B.toInt(), 0xFFFF9E6B.toInt(), android.graphics.Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, 640f, 360f, p); p.shader = null
        p.color = 0xFFFFE3A8.toInt(); c.drawCircle(450f, 170f, 42f, p)
        p.color = 0xFF3C5A4A.toInt(); c.drawOval(-120f, 200f, 420f, 520f, p)
        p.color = 0xFF27402F.toInt(); c.drawOval(240f, 230f, 800f, 560f, p)
    }
    fun fill(s: DevSession) {
        fun f(n: String, v: Any?) { @Suppress("UNCHECKED_CAST") (DevSession::class.java.getDeclaredField(n + "\$delegate").apply { isAccessible = true }.get(s) as androidx.compose.runtime.MutableState<Any?>).value = v }
        s.console.clear(); s.network.clear()
        f("state", DevState.ON)
        val html = DomNode(1, 1, "html", "", null); val body = DomNode(2, 1, "body", "", html)
        val div = DomNode(3, 1, "div", "", body).apply { attrs = listOf("class" to "card wide", "id" to "main", "style" to "color:red") }
        val p = DomNode(4, 1, "p", "", div); val t = DomNode(5, 3, "#text", "Hello there", p)
        runCatching { p.children = listOf(t); div.children = listOf(p); body.children = listOf(div); html.children = listOf(body) }
        listOf(html, body, div, p).forEach { it.open = true }
        f("document", html)
        f("picked", div)
        f("rules", Styles.parse(JSONObject("""{"inlineStyle":{"styleSheetId":"i","range":{},"cssProperties":[{"name":"color","value":"#ff0000","range":{}}]},"matchedCSSRules":[{"rule":{"origin":"regular","selectorList":{"text":".card, .wide"},"style":{"styleSheetId":"s","range":{},"cssProperties":[{"name":"color","value":"blue","range":{}},{"name":"width","value":"10px","disabled":true,"range":{}},{"name":"background","value":"rgb(20, 90, 200)","range":{}}]}}}]}"""), listOf("body")))
        f("computed", listOf("color" to "rgb(255, 0, 0)", "display" to "flex", "gap" to "8px"))
        f("box", BoxSizes(listOf(8, 0, 8, 0), listOf(1, 1, 1, 1), listOf(12, 16, 12, 16), 320, 48))
        fun v(t: String, ty: String = "string", id: String? = null) = JsValue(t, ty, "", id)
        s.console.add(LogLine(1, LogLevel.INFO, listOf(v("Page ready in"), v("132", "number")), "app.js:12", emptyList(), 0L))
        s.console.add(LogLine(2, LogLevel.WARNING, listOf(v("This is old and will go away")), "lib.js:4", emptyList(), 0L))
        s.console.add(LogLine(3, LogLevel.ERROR, listOf(v("TypeError: x is not a function")), "app.js:90", listOf("at run (app.js:90)"), 0L))
        s.console.add(LogLine(4, LogLevel.INPUT, listOf(v("document.title")), null, emptyList(), 0L))
        s.console.add(LogLine(5, LogLevel.RESULT, listOf(v("{a: 1, b: \"two\"}", "object", "o1")), null, emptyList(), 0L))
        for (i in 0..7) s.network.add(NetEntry(i.toLong(), "$i", "https://a.test/f$i.js?v=$i", if (i == 3) "POST" else "GET", NetKind.entries[i], 1.0 + i * .1, 0.0).apply { status = if (i == 4) 404 else 200; mime = "text/js"; size = 2000L * i; bodySize = 5000L * i; responded = start + .1; end = start + .3; requestHeaders = listOf("accept" to "*/*"); responseHeaders = listOf("content-type" to "text/js") })
        f("files", listOf(PageFile("f", "https://a.test/", "Document", "text/html"), PageFile("f", "https://cdn.test/lib.js", "Script", "text/javascript")))
        f("stored", Stored(listOf("theme" to "dark"), listOf("step" to "2"), listOf(Cookie("sid", "abc123", ".a.test", "/", "Secure, HttpOnly")), listOf("db"), emptyList(), emptyList()))
        f("report", PageReport(listOf("Loaded in" to "1.2 s", "Requests" to "42"), listOf(Finding(true, "It has a title", ""), Finding(false, "3 pictures have no description", "Screen readers can't tell what they show")), listOf("Language" to "en")))
    }
    fun tour(name: String, all: Boolean) {
        start(true)
        val m = app.model
        val t = m.newTab(secure = false, url = "https://a.test/"); t.title = "A test page"; idle()
        val s = app.dev.show(t)!!; idle(1500)
        shot("$name-failed")
        fill(s)
        for (tool in DevTool.entries) { fill(s); s.tool = tool; shot("$name-$tool") }
        if (all) { app.settings.update { devDock = "bottom" }; fill(s); s.tool = DevTool.ELEMENTS; shot("$name-under"); app.dev.full = true; shot("$name-full") }
        app.showPageMenu(null, null, t, m.focusedPane, androidx.compose.ui.geometry.Offset(200f, 200f), mouse = true); shot("$name-menu"); app.ui.closeAll(); idle()
        app.dev.close(t.id); idle(); check(app.dev.open.isEmpty())
    }

}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreensTestTools : ScreensBase() {
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun tabletTools() = tour("tab", true)
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi") fun phoneTools() = tour("phone", false)

    /** A tall screen, so whole pages of the tools fit in one picture, light and dark. */
    @Test @Config(sdk = [35], qualifiers = "w600dp-h1900dp-port-mdpi")
    fun toolPages() {
        start(true)
        val t = app.model.newTab(secure = false, url = "https://a.test/"); t.title = "A test page"; idle()
        val s = app.dev.show(t)!!; app.dev.full = true; idle(1500)
        for (mode in 1..2) {
            app.settings.update { themeMode = mode }; idle(1500)
            for (tool in DevTool.entries) { fill(s); s.tool = tool; shot("page$mode-$tool") }
        }
    }

    /** Bars hidden by scrolling slide back when a tab opens in the background, and the page you're on stays. */
    private fun backgroundTab(name: String) {
        start(false)
        val m = app.model
        for (bottom in listOf(false, true)) {
            app.settings.update { bottomBar = bottom }
            val t = m.newTab(secure = false, url = "https://a.test/"); t.title = "A test page"; idle()
            app.slide(m.focusedPane).hide(); shot("$name-$bottom-away")
            check(app.barsScrolledAway(m.focusedPane))
            m.newTab(secure = false, url = "https://b.test/", show = false, opener = t.id)
            shot("$name-$bottom-flying", 300); shot("$name-$bottom-landed", 1500)
            check(!app.barsScrolledAway(m.focusedPane)) { "A background tab should bring the bars back" }
            check(m.focusedTab.id == t.id) { "The page you're on should stay" }
        }
    }
    /** Lines of text and a picture on a page, which is blank here, so it can be told from what lies over it. */
    private fun article(id: String, tint: Int) {
        val box = act.window.decorView.findViewWithTag<android.view.ViewGroup>(id) ?: return
        box.addView(object : android.view.View(act) {
            override fun onDraw(c: Canvas) {
                val p = android.graphics.Paint(1); val w = width.toFloat(); c.drawColor(0xFFFFFFFF.toInt())
                p.color = tint; c.drawRoundRect(20f, 24f, w - 20f, 190f, 14f, 14f, p); p.color = 0xFF30343B.toInt(); c.drawRoundRect(20f, 214f, w * 0.7f, 234f, 6f, 6f, p)
                p.color = 0xFFC3C8D0.toInt(); var y = 258f; var n = 0; while (y < height) { c.drawRoundRect(20f, y, w - 20f - (n * 37 % 90), y + 9f, 4f, 4f, p); y += if (++n % 6 == 0) 40f else 20f }
            }
        }, android.widget.FrameLayout.LayoutParams(-1, -1)); box.invalidate()
    }
    /**
     * On a phone, a link opened behind sends a small card from the finger into the counter, which counts only then, and
     * one opened in front opens out from the card, never showing the home page. On a tablet nothing moves over the page:
     * the tab opens at the strip's end, moving no other, and a page in front is there at once.
     */
    private fun linkTab(name: String, strip: Boolean, mode: Int = 1) {
        start(false); app.settings.update { themeMode = mode }; val m = app.model; val t = m.newTab(secure = false, url = "https://a.test/"); t.title = "A test page"; t.arriving = false; idle(6000); app.ui.closeAll(); idle(); article(t.id, 0xFF7FA8F5.toInt())
        fun tap(x: Float, y: Float) { for (a in 0..1) { val n = android.os.SystemClock.uptimeMillis(); act.window.decorView.dispatchTouchEvent(android.view.MotionEvent.obtain(n, n, a, x, y, 0)) } }
        fun frames(n: Int, each: (Int) -> Unit) { for (i in 0 until n) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(16); each(i) } }
        fun texts(x: String) = rule.onAllNodes(androidx.compose.ui.test.hasText(x)).fetchSemanticsNodes()
        val w = act.window.decorView.width; val x = w * 0.3f; val y = 520f; val old = app.drag.stripTabs[t.id]?.second
        tap(x, y); val b = m.newTab(secure = false, url = "https://news.test/story", show = false, opener = t.id)
        val way = ArrayList<androidx.compose.ui.geometry.Offset>(); var air = 0; val wide = ArrayList<Float>()
        frames(60) { i ->
            if (app.flights.flying(b.id)) air = i
            rule.onAllNodes(androidx.compose.ui.test.hasTestTag("flight"), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.let { way += it.boundsInRoot.center }
            app.drag.stripTabs[b.id]?.let { wide += it.second.width }
            if (strip) check(app.drag.stripTabs[t.id]!!.second == old) { "the other tabs should stay where they are" }
            if (i in listOf(4, 8, 12, 16, 22, 28, 34, 40)) shot("link-$name-behind${i / 10}${i % 10}", 0)
        }
        println("LINK $name way ${way.map { "${it.x.toInt()},${it.y.toInt()}" }} air $air wide ${wide.map { it.toInt() }}")
        if (strip) check(way.isEmpty()) { "no card on a tablet" } else check(way.size > 15 && kotlin.math.abs(way.first().x - x) < 8 && kotlin.math.abs(way.first().y - y) < 40) { "should start at the finger: ${way.firstOrNull()} for $x $y" }
        check(way.zipWithNext().all { (p, q) -> (q - p).getDistance() < 80f }) { "no jumps on the way" }; check(m.focusedTab.id == t.id)
        if (strip) { check(air == 0); check(app.drag.stripTabs[b.id]!!.second.width > 90f) }
        else { check(air in 20..45) { "in the air until frame $air" }; check(texts("3").isNotEmpty()) { "counted once it lands" } }
        idle(1500); check(app.flights.list.isEmpty()); shot("link-$name-landed")
        tap(x, y); val f = m.newTab(secure = false, url = "https://shop.test/item", opener = t.id)
        frames(40) { i -> check(texts("Good morning").isEmpty() && texts("Good evening").isEmpty() && texts("Good night").isEmpty() && texts("Good afternoon").isEmpty()) { "home in frame $i" }; if (strip && i == 2) check(m.justOpened == null) { "there at once" }; if (i in listOf(3, 5, 7, 9, 12, 16, 24)) shot("link-$name-front${i / 10}${i % 10}", 0) }
        shot("link-$name-arriving", 400); check(texts("shop.test").isNotEmpty()); article(f.id, 0xFFFFB07C.toInt()); f.arriving = false; idle(900); check(m.justOpened == null); shot("link-$name-open")
        // Two quickly after each other: the last one wins and nothing is left half open.
        tap(x, y); m.newTab(secure = false, url = "https://one.test/", opener = t.id); frames(5) {}; val last = m.newTab(secure = false, url = "https://two.test/", opener = t.id); idle(2000); check(m.focusedTab.id == last.id && m.justOpened == null); shot("link-$name-two")
        // From the + button, the home page itself shows in the card.
        tap(w * 0.6f, 20f); m.newTab(secure = false); frames(24) { i -> if (i in listOf(6, 9)) shot("link-$name-plus$i", 0) }; idle(900); shot("link-$name-plus")
        if (strip) {
            // Once the strip is full the others give way, and one that opens past its end lights that up.
            val widths = ArrayList<Int>()
            repeat(4) { k ->
                m.newTab(secure = false, url = "https://more$k.test/", show = false, opener = t.id)
                frames(24) { i ->
                    val row = m.tabsIn(m.focusedPane).mapNotNull { app.drag.stripTabs[it.id]?.second }.filter { it.width > 1f }
                    check(row.zipWithNext().all { (p, q) -> kotlin.math.abs(q.left - p.right) < 1.5f }) { "side by side in frame $i: $row" }
                    widths += row.first().width.toInt(); if (k == 0 && i in listOf(3, 6, 9, 14)) shot("link-$name-full${i / 10}${i % 10}", 0)
                }
                idle(900)
            }
            println("LINK $name widths $widths"); check(widths.zipWithNext().all { (p, q) -> q <= p && p - q < 14 }) { "they give way smoothly: $widths" }
            repeat(6) { m.newTab(secure = false, url = "https://past$it.test/", show = false, opener = t.id); idle(900) }; shot("link-$name-many")
            m.newTab(secure = false, url = "https://end.test/", show = false, opener = t.id); idle(500); shot("link-$name-end", 0); idle(1500); check(app.flights.lit.isEmpty())
            // Without the strip the counter takes it in, still with no card.
            app.settings.update { tabStrip = false }; idle(900); val had = m.tabs.size
            m.newTab(secure = false, url = "https://none.test/", show = false, opener = t.id); frames(3) {}; check(app.flights.list.isEmpty() && app.flights.lit.isEmpty()); idle(600); check(texts("${had + 1}").isNotEmpty()) { "counted" }; shot("link-$name-nostrip")
        }
    }
    @Test @Config(sdk = [35], qualifiers = "w411dp-h800dp-port-mdpi") fun linkTabDark() = linkTab("dark", false, 2)
    @Test @Config(sdk = [35], qualifiers = "w411dp-h800dp-port-mdpi") fun linkTabPhone() = linkTab("phone", false)
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun linkTabTablet() = linkTab("tablet", true)

    /** How many frames of [ms] change anything on the screen. An animation that never ends counts in every one. */
    private fun stirs(ms: Int): Int {
        var wrote = false; var n = 0; val h = androidx.compose.runtime.snapshots.Snapshot.registerGlobalWriteObserver { wrote = true }
        repeat(ms / 16) { wrote = false; shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(16); if (wrote) n++ }
        h.dispose(); return n
    }
    /** Once a new tab is there nothing keeps moving, and the ring of a page that never finishes stops after a while. */
    private fun rests(name: String) {
        start(false); val m = app.model
        fun done(t: com.zr.securify.browser.BrowserTab) { t.progress = 100; t.arriving = false }
        val t = m.newTab(secure = false, url = "https://a.test/"); idle(200); done(t); idle(6000)
        val before = stirs(3000)
        val front = m.newTab(secure = false, url = "https://front.test/", opener = t.id); idle(200); done(front); val opening = stirs(2000); val opened = stirs(3000)
        val behind = m.newTab(secure = false, url = "https://behind.test/", show = false, opener = front.id); idle(100); done(behind); val flying = stirs(2000); val flown = stirs(3000)
        val stuck = m.newTab(secure = false, url = "https://stuck.test/", show = false, opener = front.id); idle(3000); val loading = stirs(3000); idle(20_000); val still = stirs(3000)
        println("LINK $name frames that change: before $before opening $opening opened $opened behind $flying after $flown loading $loading stuck $still")
        check(opening in 1..100 && opened <= before + 3) { "still after opening: $opened" }; check(flown <= before + 3) { "still after one behind: $flown" }; check(still <= before + 3) { "still with a page that never finishes: $still, ${stuck.progress}" }
    }
    @Test @Config(sdk = [35], qualifiers = "w411dp-h800dp-port-mdpi") fun restsPhone() = rests("phone")
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun restsTablet() = rests("tablet")

    @Test @Config(sdk = [35], qualifiers = "w411dp-h800dp-port-mdpi") fun backgroundTabPhone() = backgroundTab("bg-phone")
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun backgroundTabTablet() = backgroundTab("bg-tablet")

    /** A finger moves the bars with it, and the page under them changes size once on the way out and once after they're back. */
    private fun barsFollow(name: String) {
        start(false); val m = app.model
        for (bottom in listOf(false, true)) {
            app.settings.update { bottomBar = bottom }
            m.newTab(secure = false, url = "https://a.test/").title = "A test page"; idle(1500)
            val s = app.slide(m.focusedPane); fun box() = act.window.decorView.findViewWithTag<android.view.View>(m.focusedTab.id)!!
            val sizes = ArrayList<Int>(); var last = box().height; val short = last; val pad = Canvas(Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888))
            // Nothing is laid out here until something draws it.
            fun look() { idle(100); act.window.decorView.draw(pad); val h = box().height; if (h != last) { last = h; sizes.add(h) } }
            val total = s.top + if (bottom) s.bottom else 0
            check(s.top > 0 && s.allowed)
            var y = 600f; s.down(y); s.scrolled(5, 500, 9000, 0); y -= 5; s.move(y, false, 9000, 8, 0); s.scrolled(5, 505, 9000, 0)
            repeat(4) { y -= s.top / 8f; s.move(y, false, 9000, 8, 0); look(); check(kotlin.math.abs(s.shift()) < 1.5f) }
            shot("$name-$bottom-half", 100)
            check(s.share in 0.45f..0.55f) { "Half way with the finger, but it's ${s.share}" }
            repeat(4) { y -= s.top / 8f; s.move(y, false, 9000, 8, 0); look() }
            s.up(0f, 50, android.os.SystemClock.uptimeMillis()); repeat(5) { look() }; shot("$name-$bottom-gone", 100)
            check(sizes == listOf(short + total)) { "One new size on the way out, not $sizes from $short by $total" }
            app.showBars(m.focusedPane); repeat(12) { look() }; shot("$name-$bottom-back", 100)
            check(sizes == listOf(short + total, short)) { "One new size once they're back, not $sizes" }
        }
    }
    @Test @Config(sdk = [35], qualifiers = "w411dp-h800dp-port-mdpi") fun barsFollowPhone() = barsFollow("bars-phone")
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun barsFollowTablet() = barsFollow("bars-tablet")

    /** Bars hidden by scrolling slide back when a download starts, and stay hidden for news of a running one. */
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi")
    fun downloadShowsBars() {
        start(false)
        val m = app.model
        app.settings.update { barButtons = barButtons + "downloads" }
        val t = m.newTab(secure = false, url = "https://a.test/"); t.title = "A test page"; idle()
        fun news(got: Long) = app.host.emitGlobal("download", mapOf("id" to "d1", "name" to "file.zip", "status" to "running", "received" to got, "total" to 100L))
        app.slide(m.focusedPane).hide(); shot("bars-away")
        news(0); shot("bars-back1", 100); shot("bars-back2", 100); shot("bars-back")
        check(!app.barsScrolledAway(m.focusedPane)) { "A new download should bring the bars back" }
        app.slide(m.focusedPane).hide(); news(40); idle()
        check(app.barsScrolledAway(m.focusedPane)) { "Progress alone should leave the bars alone" }
        app.showBars(m.focusedPane)
        app.host.emitGlobal("download", mapOf("id" to "d1", "name" to "file.zip", "status" to "done", "received" to 100L, "total" to 100L))
        t.mediaCount = 12
        // The tick is timed by the real clock.
        Thread.sleep(1700); idle(3000); m.downloadDoneAt = 0; idle(9000)
        for (dark in 1..2) {
            app.settings.update { themeMode = dark; mediaDot = true }; idle(1500); shot("badge-dot$dark")
            app.settings.update { mediaDot = false }; shot("badge-number$dark")
        }
    }

    /** The panel caught halfway in and out, and the menu's dark mode. */
    fun moving(name: String) {
        start(true)
        val m = app.model
        val t = m.newTab(secure = false, url = "https://a.test/"); t.title = "A test page"; idle()
        val s = app.dev.show(t)!!; shot("$name-in", 100); idle(1500)
        fill(s); shot("$name-open")
        app.dev.close(t.id); shot("$name-out", 100); shot("$name-gone", 1500)
        app.openMenu(m.focusedPane); idle(1500); shot("$name-dark-off"); app.ui.closeAll(); idle()
        fun hasKeys() = MenuItems.forTab(app, m.focusedPane, t) { it() }.any { it.def.id == "shortcuts" }
        check(!hasKeys()); app.settings.setMenuHidden(false, emptySet()); check(hasKeys())
        val item = MenuItems.forTab(app, m.focusedPane, t) { it() }.first { it.def.id == "dark" }
        check(!item.active); item.onTap(); shot("$name-dark-toast"); check(app.settings.themeMode == 2)
        idle(3000); app.openMenu(m.focusedPane); idle(1500); shot("$name-dark-on"); app.ui.closeAll(); idle()
        MenuItems.forTab(app, m.focusedPane, t) { it() }.first { it.def.id == "dark" }.let { check(it.active); it.onTap() }
        check(app.settings.themeMode == 1)
    }
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun tabletMoving() = moving("tm")
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi") fun phoneMoving() = moving("pm")

}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreensTestTabs : ScreensBase() {
    /** Going from tab to tab: the ones used last wait drawn behind, and one whose page is gone opens it only when it's looked at. */
    private fun quickly(name: String) {
        com.zr.securify.ui.TabDraw.room = 4; start(false)
        val t = (1..7).map { i -> app.model.newTab(secure = i == 7, url = "https://site$i.test/").also { it.title = "Site $i"; idle(1500) } }
        fun hold(i: Int) = app.host.tabs[t[i - 1].id] ?: error("no page view $i")
        fun go(i: Int, ms: Long = 1200) { app.model.showTab(t[i - 1].id, app.model.focusedPane); idle(ms) }
        fun inWindow() = (1..7).filter { app.host.tabs[t[it - 1].id]?.frame?.isAttachedToWindow == true }
        check(hold(7).showing && inWindow() == listOf(3, 4, 5, 6, 7)) { "four wait behind the last: ${inWindow()}" }
        check((3..6).all { hold(it).resting && !hold(it).showing && shadowOf(hold(it).webView).wasOnPauseCalled() }) { "asleep" }
        val was = hold(4).frame; val parent = was.parent
        go(4); check(hold(4).showing && hold(4).frame === was && was.parent === parent) { "never left the window" }; check(hold(7).resting && inWindow() == listOf(3, 4, 5, 6, 7)); shot("quick-$name")
        check(shadowOf(hold(4).webView).wasOnResumeCalled())
        // The mouse gets to the page that shows, and to none that waits: a click with it goes to the views themselves,
        // the ones made last first, and tabs 5 to 7 were made after this one.
        val clicked = ArrayList<Int>(); for (i in 3..7) hold(i).frame.setOnGenericMotionListener { _, e -> if (e.actionMasked == android.view.MotionEvent.ACTION_BUTTON_PRESS) clicked += i; e.actionMasked == android.view.MotionEvent.ACTION_BUTTON_PRESS }
        // As a stylus: the simulator keeps no place for a mouse's cursor, and a stylus finds its way to the views the same.
        fun click() {
            val at = IntArray(2); val v = hold(4).frame; v.getLocationInWindow(at); val now = android.os.SystemClock.uptimeMillis()
            val p = android.view.MotionEvent.PointerProperties().apply { id = 0; toolType = android.view.MotionEvent.TOOL_TYPE_MOUSE }; val c = android.view.MotionEvent.PointerCoords().apply { x = at[0] + v.width / 2f; y = at[1] + v.height / 2f; pressure = 1f }
            rule.runOnUiThread { act.dispatchGenericMotionEvent(android.view.MotionEvent.obtain(now, now, android.view.MotionEvent.ACTION_BUTTON_PRESS, 1, arrayOf(p), arrayOf(c), 0, android.view.MotionEvent.BUTTON_PRIMARY, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_STYLUS, 0)) }
        }
        click(); check(clicked == listOf(4)) { "clicked $clicked" }
        go(1); check(hold(1).showing && inWindow() == listOf(1, 4, 5, 6, 7)) { "the one used longest ago went: ${inWindow()}" }
        // Quicker than anything can draw, and back at once.
        for (i in listOf(5, 6, 5, 4, 5)) go(i, 30); idle(3000); check(hold(5).showing && (1..7).count { hold(it).showing } == 1) { "one shows" }
        // Closed while it waits, and gone home.
        app.model.closeTab(t[5].id); idle(900); check(app.host.tabs[t[5].id] == null && hold(5).showing); check(6 !in inWindow())
        // The page engine's process stops: only the page on screen opens again now.
        val gone = Gone()
        for (i in listOf(4, 5, 7)) { val w = hold(i).webView!!; w.webViewClient.onRenderProcessGone(w, gone) }; idle(900)
        check(shadowOf(hold(5).webView).lastLoadedUrl == "https://site5.test/") { "the one on screen: ${shadowOf(hold(5).webView).lastLoadedUrl}" }
        check(shadowOf(hold(4).webView).lastLoadedUrl == null && hold(4).waits) { "not one behind it" }
        go(4); check(shadowOf(hold(4).webView).lastLoadedUrl == "https://site4.test/" && !hold(4).waits) { "opened when looked at" }
        // Memory is short: they leave the window and still come back.
        act.onTrimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND); idle(); check(inWindow() == listOf(4)) { "${inWindow()}" }; go(5); check(hold(5).showing && hold(5).frame.isAttachedToWindow)
        // Moved to another pane while it waits.
        app.model.splitPane(app.model.focusedPane, Axis.values()[0]); idle(1500); val two = app.model.focusedPane; app.model.showTab(t[3].id, two); idle(1500); check(hold(4).showing && hold(5).showing) { "one in each pane" }; shot("quick-panes-$name"); com.zr.securify.ui.TabDraw.room = -1
    }
    class Gone : android.webkit.RenderProcessGoneDetail() { override fun didCrash() = false; override fun rendererPriorityAtExit() = 0 }
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi") fun quickPhone() = quickly("phone")
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun quickTablet() = quickly("tablet")

    /** "Open Play Store?": which app it is, and the tab that only led there going away after. */
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi") fun leaving() {
        start(false); app.settings.update { themeMode = 2 }
        val pm = shadowOf(act.packageManager)
        fun put(pkg: String, name: String, scheme: String) {
            val c = android.content.ComponentName(pkg, "$pkg.Main")
            pm.installPackage(android.content.pm.PackageInfo().apply { packageName = pkg; applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = pkg; this.name = name; nonLocalizedLabel = name } })
            pm.addActivityIfNotPresent(c); pm.addIntentFilterForActivity(c, android.content.IntentFilter(android.content.Intent.ACTION_VIEW).apply { addCategory(android.content.Intent.CATEGORY_DEFAULT); addCategory(android.content.Intent.CATEGORY_BROWSABLE); addDataScheme(scheme) })
            pm.setApplicationIcon(pkg, android.graphics.drawable.ColorDrawable(if (name == "Shop") 0xFFE53935.toInt() else 0xFF43A047.toInt()))
        }
        put("com.android.vending", "Google Play Store", "market"); put("com.shop.android", "Shop", "shop"); put("org.chat", "Chat", "chat"); put("org.talk", "Talk", "share"); put("org.words", "Words", "share")
        fun has(t: String) = rule.onAllNodes(androidx.compose.ui.test.hasText(t)).fetchSemanticsNodes().isNotEmpty()
        fun says(t: String) { for (i in 0 until 60) { idle(100); if (has(t)) return idle(600); Thread.sleep(10) }; error("never said: $t") }
        fun tap(t: String) { rule.runOnUiThread { rule.onAllNodes(androidx.compose.ui.test.hasText(t) and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNodes().last().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!.invoke() }; idle(900) }
        fun leave(t: com.zr.securify.browser.BrowserTab, url: String, tapped: Boolean = true, window: Boolean = false) { app.host.emit(t.id, "external", mapOf("url" to url, "empty" to false, "tapped" to tapped, "window" to window)); idle(200) }
        fun went(): String? = shadowOf(act).nextStartedActivity?.dataString
        while (went() != null) Unit
        val m = app.model; val home = m.newTab(secure = false, url = "https://news.test/"); home.title = "News"; idle()
        // A link that opened a Play page: named, and the tab goes once the store is up.
        val play = m.newTab(secure = false, url = "https://play.google.com/store/apps/details?id=x", opener = home.id); play.title = "Shop"; idle()
        leave(play, "market://details?id=x"); leave(play, "market://details?id=x"); says("Open Google Play Store?"); check(has("From play.google.com. This tab closes after")); shotAll("leave-store")
        check(app.ui.overlays.size == 1) { "asked twice" }; tap("Stay here"); check(m.tabById(play.id) != null && went() == null) { "stayed" }
        leave(play, "market://details?id=x"); says("Open Google Play Store?"); tap("Open"); check(went() == "market://details?id=x"); check(m.tabById(play.id) == null && m.focusedTab.id == home.id) { "back to the page with the link" }
        // The shop's own page, from another app.
        m.openUrl("https://www.shop.com.my/item"); idle(); val shop = m.focusedTab; leave(shop, "shop://item/1"); says("Open Shop?"); shotAll("leave-shop"); tap("Open"); check(m.tabById(shop.id) == null) { "the shop's page is left over" }; check(went() == "shop://item/1")
        // A page being read, with a share button or a number to call, stays.
        val read = m.newTab(secure = false, url = "https://story.test/1", opener = home.id); idle(); leave(read, "chat://send?text=x"); says("Open Chat?"); check(has("From story.test")); shotAll("leave-stays"); tap("Open"); check(m.tabById(read.id) != null) { "the page being read" }; went()
        leave(read, "tel:123", tapped = false); says("Open your phone app?"); tap("Stay here")
        // Sent on by the page itself, so nothing was there to read. A tab opened by hand stays all the same.
        leave(home, "chat://a", tapped = false); says("Open Chat?"); tap("Open"); check(m.tabById(home.id) != null); went()
        leave(read, "chat://a", tapped = false); says("Open Chat?"); tap("Open"); check(m.tabById(read.id) == null); went()
        // Two that can, and none that's known.
        pm.setShouldShowActivityChooser(true); leave(home, "share://x"); says("Open Talk or Words?"); shotAll("leave-two"); tap("Stay here"); leave(home, "odd://x", window = true); says("Open in another app?"); shotAll("leave-unknown"); tap("Stay here"); check(app.ui.overlays.isEmpty())
    }

    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi")
    fun board() {
        start(false); tabs()
        app.openTabs(app.model.focusedPane); idle(2500); shot("board")
        app.settings.update { switcherList = true }; shot("board-list")
        app.settings.update { switcherList = false; tabletSwitcher = false }; shot("board-classic")
        app.settings.update { tabletSwitcher = true }; idle()
        key(KeyEvent.KEYCODE_ESCAPE); check(app.ui.overlays.isEmpty()) { "Escape should close it" }
    }

    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi-keysexposed-qwerty")
    fun search() {
        start(true); tabs(); app.model.closeTab(app.model.tabs[1].id); idle()
        key(KeyEvent.KEYCODE_A, KeyEvent.META_CTRL_ON or KeyEvent.META_SHIFT_ON); idle(2500)
        for (c in listOf(KeyEvent.KEYCODE_T, KeyEvent.KEYCODE_E, KeyEvent.KEYCODE_S)) key(c)
        shot("search"); key(KeyEvent.KEYCODE_DPAD_DOWN); shot("search-down"); key(KeyEvent.KEYCODE_ENTER); idle(1000)
        check(app.ui.overlays.isEmpty()) { "Enter should open the tab" }
        app.settings.update { themeMode = 2 }; app.openTabs(app.model.focusedPane); idle(2500); shot("board-dark")
    }

    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi")
    fun typing() {
        start(true); app.settings.update { themeMode = 2 }
        val t = app.model.focusedTab; app.model.goHome(t); idle()
        app.openSettings(); idle(); shot("settings"); app.ui.closeAll(); idle()
        // Typing on the home page opens the address bar with every letter, however fast.
        val now = android.os.SystemClock.uptimeMillis()
        for (c in listOf(KeyEvent.KEYCODE_N, KeyEvent.KEYCODE_E, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_S)) for (a in listOf(0, 1)) act.dispatchKeyEvent(KeyEvent(now, now, a, c, 0, 0))
        idle(1500); shot("typing")
    }

    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi-keysexposed-qwerty")
    fun phoneSearch() {
        start(false); tabs(); app.model.closeTab(app.model.tabs[1].id); idle()
        app.openTabs(app.model.focusedPane); idle(2500); shot("phone-tabs")
        for (c in listOf(KeyEvent.KEYCODE_T, KeyEvent.KEYCODE_E, KeyEvent.KEYCODE_S)) key(c)
        shot("phone-search"); key(KeyEvent.KEYCODE_DPAD_DOWN); key(KeyEvent.KEYCODE_ENTER); idle(1000)
        check(app.ui.overlays.isEmpty()) { "Enter should open the tab" }
    }

    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi")
    fun settingsTablet() { start(false); app.openSettings(); idle(1500); shot("settings-tablet") }

    @Test @Config(sdk = [35], qualifiers = "w800dp-h1280dp-port-mdpi")
    fun boardTall() { start(false); tabs(); app.openTabs(app.model.focusedPane); shot("board-tall") }

    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi-keysexposed-qwerty")
    fun keys() {
        start(true)
        val m = app.model; val ctrl = KeyEvent.META_CTRL_ON; val shift = KeyEvent.META_SHIFT_ON
        val n = m.tabs.size
        key(KeyEvent.KEYCODE_T, ctrl); check(m.tabs.size == n + 1)
        m.navigate(m.focusedTab, "https://a.test/"); m.focusedTab.title = "A"; idle()
        key(KeyEvent.KEYCODE_W, ctrl); check(m.tabs.size == n) { "close" }
        key(KeyEvent.KEYCODE_T, ctrl or shift); check(m.tabs.size == n + 1 && m.focusedTab.url == "https://a.test/") { "reopen ${m.focusedTab.url}" }
        key(KeyEvent.KEYCODE_1, ctrl); check(m.focusedTab == m.tabs[0]) { "first" }
        key(KeyEvent.KEYCODE_TAB, ctrl); check(m.focusedTab == m.tabs[1]) { "next" }
        key(KeyEvent.KEYCODE_SLASH, ctrl); shot("keys-help"); app.ui.closeAll(); idle(1500)
        key(KeyEvent.KEYCODE_L, ctrl); shot("keys-address"); check(app.ui.overlays.size == 1) { "address" }
        key(KeyEvent.KEYCODE_ESCAPE); idle(); check(app.ui.overlays.isEmpty()) { "escape" }
        key(KeyEvent.KEYCODE_F11); check(m.wholeScreen); key(KeyEvent.KEYCODE_ESCAPE); check(!m.wholeScreen)
        key(KeyEvent.KEYCODE_F12); check(app.dev.of(m.focusedTab) != null) { "f12" }
        key(KeyEvent.KEYCODE_F12); check(app.dev.of(m.focusedTab) == null)
        // Moving a tab between panes keeps both panes with something to show.
        m.splitPane(m.focusedPane, Axis.values()[0]); idle()
        val (a, b) = m.panes
        val moved = m.tabInPane(a); m.assignTab(moved.id, b); idle()
        check(m.ownerOf(moved) == b && m.tabInPane(a) != moved && m.ownerOf(m.tabInPane(a)) == a) { "assign" }
        // Secure tabs are never remembered.
        val before = m.closedTabs.size
        val sec = m.newTab(secure = true, url = "https://x.test/"); m.closeTab(sec.id); check(m.closedTabs.size == before)
    }
}

/** Dragging the line between panes to an edge closes the pane there. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreensTestPanes : ScreensBase() {
    private var downAt = 0L
    private fun touch(what: Int, x: Float, y: Float) {
        val now = android.os.SystemClock.uptimeMillis()
        if (what == android.view.MotionEvent.ACTION_DOWN) downAt = now
        app.activity.window.decorView.dispatchTouchEvent(android.view.MotionEvent.obtain(downAt, now, what, x, y, 0)); idle(16)
    }
    private fun drag(x0: Float, y0: Float, x1: Float, y1: Float) {
        touch(android.view.MotionEvent.ACTION_DOWN, x0, y0)
        for (i in 1..20) touch(android.view.MotionEvent.ACTION_MOVE, x0 + (x1 - x0) * i / 20, y0 + (y1 - y0) * i / 20)
        idle(400)
    }
    private fun up(x: Float, y: Float) { touch(android.view.MotionEvent.ACTION_UP, x, y); idle(1000) }

    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi")
    fun close() {
        start(false); val m = app.model
        for (live in listOf(true, false)) for (mode in 1..2) {
            app.settings.update { liveResize = live; themeMode = mode }
            m.splitPane(m.focusedPane, Axis.HORIZONTAL); idle(1500)
            // Part of the way shows the sign; back again and letting go changes nothing.
            drag(640f, 400f, 1190f, 400f); shot("pane-near-$live$mode", 200)
            touch(android.view.MotionEvent.ACTION_MOVE, 1270f, 400f); shot("pane-ready-$live$mode", 500)
            touch(android.view.MotionEvent.ACTION_MOVE, 640f, 400f); up(640f, 400f)
            check(m.panes.size == 2) { "cancelled" }
            check(kotlin.math.abs((m.root as com.zr.securify.browser.SplitNode).weights.let { it[0] / it.sum() } - 0.5) < 0.03) { "followed the finger back" }
            val left = m.panes.first(); drag(PaneMotion.last[left]!!.right + 5f, 400f, 1272f, 400f); up(1272f, 400f)
            check(m.panes == listOf(left)) { "right ${m.panes} ${(m.root as? com.zr.securify.browser.SplitNode)?.weights}" }
            m.splitPane(m.focusedPane, Axis.HORIZONTAL); idle(1500); val right = m.panes.last()
            drag(PaneMotion.last[m.panes.first()]!!.right + 5f, 400f, 6f, 400f); up(6f, 400f); check(m.panes == listOf(right)) { "left" }
            // Up and down, with two panes on the side that goes.
            for (y in listOf(795f, 5f)) {
                m.splitPane(m.focusedPane, Axis.VERTICAL); idle(1500)
                m.splitPane(if (y > 400f) m.panes.last() else m.panes.first(), Axis.HORIZONTAL); idle(1500)
                val keep = if (y > 400f) m.panes.first() else m.panes.last(); check(m.panes.size == 3)
                val at = PaneMotion.last[if (y > 400f) keep else m.panes.first()]!!.bottom + 5f
                drag(300f, at, 300f, y); if (y > 400f) shot("pane-two-$live$mode", 300); up(300f, y)
                check(m.panes == listOf(keep)) { "$y ${m.panes}" }
            }
        }
    }
}

/** The user's buttons on either side of the address, and moving them there. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreensTestSides : ScreensBase() {
    private fun at(name: String) = rule.onAllNodes(androidx.compose.ui.test.hasContentDescription(name)).fetchSemanticsNodes().last().boundsInRoot
    private fun text(name: String) = rule.onAllNodes(androidx.compose.ui.test.hasText(name)).fetchSemanticsNodes().last().boundsInRoot
    private fun page() { val t = app.model.newTab(secure = false, url = "https://a.test/"); t.title = "A test page"; idle() }
    private fun bar(name: String) {
        start(false); page()
        app.settings.update { barButtons = listOf("reload", "bookmark"); barLeft = listOf("back", "home") }
        for (mode in 1..2) { app.settings.update { themeMode = mode }; shot("sides-$name-$mode", 1200) }
        check(at("Back").right <= at("Home").left + 1 && at("Home").right < text("a.test").left) { "left ${at("Back")} ${at("Home")} ${text("a.test")}" }
        // A phone with the menu up here has room for two buttons; with the bottom bar, there's more.
        if (name != "tablet") {
            check(rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Bookmark this page")).fetchSemanticsNodes().isEmpty()) { "too many" }
            app.settings.update { bottomBar = true; barButtons = listOf("bookmark", "reload") }; shot("sides-$name-bottom", 1200)
        }
        check(at("Bookmark this page").left > text("a.test").right) { "right" }
        app.settings.update { barLeft = emptyList(); themeMode = 1 }; idle(1200)
        // The bottom bar has a home button of its own.
        if (name == "tablet") check(rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Home")).fetchSemanticsNodes().isEmpty()) { "gone" }
        app.settings.update { barLeft = listOf("resetIdentity", "secureToggle"); barButtons = listOf("downloads") }
        app.model.newTab(secure = true, url = "https://b.test/"); shot("sides-$name-secure", 1200)
    }
    @Test @Config(sdk = [35], qualifiers = "w360dp-h640dp-port-xhdpi") fun small() = bar("small")
    @Test @Config(sdk = [35], qualifiers = "w411dp-h640dp-port-xhdpi") fun phone() = bar("phone")
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun tablet() = bar("tablet")

    private fun has(t: String) = rule.onAllNodes(androidx.compose.ui.test.hasText(t)).fetchSemanticsNodes().isNotEmpty()
    private fun click(t: String) { rule.runOnUiThread { rule.onAllNodes(androidx.compose.ui.test.hasText(t) and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNodes().last().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!.invoke() }; idle(900) }
    private fun press(x: Float, y: Float) {
        val p = arrayOf(android.view.MotionEvent.PointerProperties().apply { id = 0; toolType = android.view.MotionEvent.TOOL_TYPE_MOUSE }); val c = arrayOf(android.view.MotionEvent.PointerCoords().apply { this.x = x; this.y = y; pressure = 1f; size = 1f })
        val t = android.os.SystemClock.uptimeMillis()
        for ((a, b) in listOf(0 to android.view.MotionEvent.BUTTON_SECONDARY, 1 to 0)) { app.activity.window.decorView.dispatchTouchEvent(android.view.MotionEvent.obtain(t, android.os.SystemClock.uptimeMillis(), a, 1, p, c, 0, b, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_MOUSE, 0)); idle(50) }; idle(900)
    }
    /** Each button of the toolbar has a menu of its own, on a hold and on a right click. */
    private fun menus(name: String) {
        start(false); page(); val s = app.settings; s.update { barButtons = listOf("reload", "back"); barLeft = emptyList() }; idle(1200)
        // Held, also one that can't be tapped right now.
        for (b in listOf("Reload", "Back")) {
            val label = if (b == "Reload" && rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Reload")).fetchSemanticsNodes().isEmpty()) "Stop" else b
            val spot = at(label).center; touch(0, spot.x, spot.y); idle(900); touch(1, spot.x, spot.y); idle(900); shot("menus-$name-$b")
            check(app.ui.overlays.size == 1 && has("Customize toolbar") && has(if (b == "Reload") "Pull down to refresh" else "No earlier pages")) { "$b: ${app.ui.overlays.size}" }
            // A switch changes at once and the menu stays.
            if (b == "Reload") { val was = s.pullToRefresh; click("Pull down to refresh"); check(s.pullToRefresh != was && has("Customize toolbar")) { "switch" } }
            app.ui.closeAll(); idle(600)
        }
        val r = at("Back").center; press(r.x, r.y); check(has("Customize toolbar") && has("No earlier pages")) { "right click" }; click("Customize toolbar"); check(has("Add a button")) { "editor" }; app.ui.closeAll(); idle(600)
        // The first button and the menu button too.
        val lead = androidx.compose.ui.geometry.Offset(at("Menu").width, at("Menu").center.y); press(lead.x, lead.y); shot("menus-$name-site"); check(has("Site info") && has("Customize toolbar")) { "site" }; app.ui.closeAll(); idle(600)
        touch(0, lead.x, lead.y); idle(900); touch(1, lead.x, lead.y); idle(900); shot("menus-$name-held"); check(app.ui.overlays.size == 1 && has("Site info") && has("Customize toolbar")) { "site held" }; app.ui.closeAll(); idle(600)
        press(at("Menu").center.x, at("Menu").center.y); shot("menus-$name-menu"); check(has("Edit menu") && has("Customize toolbar")) { "menu" }; app.ui.closeAll(); idle(600)
        // Every button there is, on a page and on the home page.
        for (home in listOf(false, true)) { val t = app.model.focusedTab; t.showHome = home; idle()
            for (d in BarButtons.all.map { it.id } + listOf("site", "tabs", "menu")) { app.showButtonMenu(d, app.model.focusedPane, t, androidx.compose.ui.geometry.Offset(r.x, 60f)); if (home || d !in listOf("downloads", "pageMedia", "bookmark", "secureToggle", "dark", "zoom", "tabs", "adblock", "newTab")) idle(500) else shot("menus-$name-all-$d", 900); check(has("Customize toolbar")) { "$d has no menu" }; app.ui.closeAll(); idle(400) } }
        // The bottom bar's.
        if (name == "phone") { app.model.focusedTab.showHome = false; s.update { bottomBar = true }; idle(1200); val m = at("Menu").center; press(m.x, m.y); shot("menus-$name-bottom"); check(has("Customize toolbar")) { "bottom" }; app.ui.closeAll() }
    }
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun menusTablet() = menus("tablet")
    @Test @Config(sdk = [35], qualifiers = "w411dp-h800dp-port-xhdpi") fun menusPhone() = menus("phone")

    private fun hover(stops: List<androidx.compose.ui.geometry.Offset>, look: String? = null, held: () -> Unit = {}) {
        val down = android.os.SystemClock.uptimeMillis(); val p = arrayOf(android.view.MotionEvent.PointerProperties().apply { id = 0; toolType = android.view.MotionEvent.TOOL_TYPE_MOUSE })
        fun e(what: Int, o: androidx.compose.ui.geometry.Offset) { val c = arrayOf(android.view.MotionEvent.PointerCoords().apply { x = o.x; y = o.y; pressure = 1f; size = 1f })
            app.activity.window.decorView.dispatchTouchEvent(android.view.MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), what, 1, p, c, 0, if (what == 1) 0 else android.view.MotionEvent.BUTTON_PRIMARY, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_MOUSE, 0)); idle(16) }
        e(0, stops[0]); for (i in 1 until stops.size) for (k in 1..12) e(2, stops[i - 1] + (stops[i] - stops[i - 1]) * (k / 12f)); idle(600); look?.let { shot(it, 0) }; held(); e(1, stops.last()); idle(900)
    }
    /** The mouse goes here without a button. */
    private fun point(x: Float, y: Float) { val p = arrayOf(android.view.MotionEvent.PointerProperties().apply { id = 0; toolType = android.view.MotionEvent.TOOL_TYPE_MOUSE }); val now = android.os.SystemClock.uptimeMillis()
        val c = arrayOf(android.view.MotionEvent.PointerCoords().apply { this.x = x; this.y = y })
        for (what in listOf(android.view.MotionEvent.ACTION_HOVER_ENTER, android.view.MotionEvent.ACTION_HOVER_MOVE)) app.activity.window.decorView.dispatchGenericMotionEvent(android.view.MotionEvent.obtain(now, now, what, 1, p, c, 0, 0, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_MOUSE, 0)); idle(600) }
    /** A line drawn with the right button held, as the whole app gets it, with [look] taken before it's let go. */
    private fun draw(stops: List<androidx.compose.ui.geometry.Offset>, look: String? = null) {
        val down = android.os.SystemClock.uptimeMillis(); val p = arrayOf(android.view.MotionEvent.PointerProperties().apply { id = 0; toolType = android.view.MotionEvent.TOOL_TYPE_MOUSE })
        fun e(what: Int, at: androidx.compose.ui.geometry.Offset) { val c = arrayOf(android.view.MotionEvent.PointerCoords().apply { x = at.x; y = at.y; pressure = 1f; size = 1f })
            act.dispatchTouchEvent(android.view.MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), what, 1, p, c, 0, if (what == 1) 0 else android.view.MotionEvent.BUTTON_SECONDARY, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_MOUSE, 0)); idle(16) }
        e(0, stops[0]); for (i in 1 until stops.size) for (k in 1..12) e(2, stops[i - 1] + (stops[i] - stops[i - 1]) * (k / 12f)); idle(300); look?.let { shot(it, 0) }; e(1, stops.last()); idle(700)
    }
    private fun o(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(x, y)

    /** The address page: the page it's over and the sites under it have a menu, from a right click or a hold. On the home page the site button isn't a second house. */
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun addressMenus() {
        start(false); page(); app.library.toggleBookmark("Bee", "https://b.test/"); app.settings.update { barLeft = listOf("home") }; idle(1500)
        app.openOmnibox(app.model.focusedTab); idle(1500)
        text("A test page").center.let { press(it.x, it.y) }; shotAll("address-page-menu"); check(has("Open in new tab") && has("Copy address") && has("Open in secure tab") && !has("Open")) { "page" }
        click("Copy address"); idle(600); check((act.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).primaryClip?.getItemAt(0)?.text.toString() == "https://a.test/") { "copied" }
        val b = text("Bee").center; touch(0, b.x, b.y); idle(900); touch(1, b.x, b.y); idle(600); shotAll("address-site-held"); check(has("Open") && has("Edit address") && has("Share")) { "held" }
        val n = app.model.tabs.size; click("Open in new tab"); idle(1500); check(app.model.tabs.size == n + 1 && app.model.tabs.any { it.url == "https://b.test/" } && app.ui.overlays.isEmpty()) { "new tab" }
        app.model.goHome(app.model.focusedTab); idle(1500); shot("address-home-bar"); check(at("Site info").right <= at("Home").left + 1) { "the site button and Home side by side" }
    }

    /** What was searched for before, on the home page's address page. */
    private fun past(name: String) {
        start(false); app.settings.update { showHelp = true }; for (q in listOf("rain boots", "weather tomorrow", "how to fold a map", "green tea")) app.library.addHistory(q, "https://duckduckgo.com/?q=" + q.replace(' ', '+')); app.library.addHistory("News", "https://news.test/")
        for (mode in 1..2) { app.settings.update { themeMode = mode }; app.model.goHome(app.model.focusedTab); idle(900); app.openOmnibox(app.model.focusedTab); idle(1200); shotAll("past-$name-$mode"); check(has("green tea") && has("rain boots")) { "past searches" }; if (mode == 1) { app.ui.closeAll(); idle(900) } }
        val r = text("weather tomorrow").center; press(r.x, r.y); shotAll("past-$name-menu"); check(has("Search again") && has("Remove")) { "menu" }; click("Remove"); idle(900); shotAll("past-$name-removed"); check(!has("weather tomorrow") && has("Undo")) { "removed" }
        rule.runOnUiThread { app.ui.notice!!.actions.single().second() }; idle(600); check(has("weather tomorrow")) { "back" }
        click("rain boots"); idle(1200); check(app.ui.overlays.isEmpty() && "rain" in app.model.focusedTab.url) { app.model.focusedTab.url }
        app.model.newTab(secure = true); idle(900); app.openOmnibox(app.model.focusedTab); idle(1200); check(!has("green tea")) { "none in a secure tab" }
    }
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun pastTablet() = past("tablet")
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-xhdpi") fun pastPhone() = past("phone")

    /** Keys, mouse buttons and lines that do what they're told, and the page where that's set. */
    private fun binds(name: String) {
        start(false); page(); val s = app.settings; s.update { showHelp = true }; idle(900)
        for (mode in 1..2) { s.update { themeMode = mode }; app.openSettings(); idle(1500); if (mode == 1) shotAll("binds-$name-settings"); click("Shortcuts"); idle(900); shotAll("binds-$name-keys-$mode"); click("Mouse"); idle(900); shotAll("binds-$name-mouse-$mode"); click("Gestures"); idle(900); shotAll("binds-$name-lines-$mode"); if (mode == 1) { app.ui.closeAll(); idle(900) } }
        // A line for something else.
        click("Reload"); idle(900); shotAll("binds-$name-pick"); click("Duplicate the tab"); idle(900); shotAll("binds-$name-picked"); check(app.keys.binds.of(Trigger.line("UD")) == Shortcut.DUPLICATE && s.binds.size == 1 && has("Undo")) { s.binds }; click("Reset the gestures"); idle(600); check(s.binds.isEmpty()) { "reset" }
        // New keys, and ones that can't be.
        click("Keyboard"); idle(900); click(Shortcut.RESET.label); idle(900); shotAll("binds-$name-catch"); key(KeyEvent.KEYCODE_A); idle(400); shotAll("binds-$name-refused"); check(has("Hold Ctrl or Alt too, or it can't be typed")) { "refused" }
        key(KeyEvent.KEYCODE_F9); idle(400); shotAll("binds-$name-caught"); check(has("F9")) { "caught" }; click("Use these"); idle(900); check(app.keys.binds.of(Trigger.of(Combo(KeyEvent.KEYCODE_F9))) == Shortcut.RESET && com.zr.securify.data.Settings(com.zr.securify.core.SavedPrefs(act)).apply { load() }.binds == s.binds) { "kept: ${s.binds}" }
        app.ui.closeAll(); idle(900)
    }
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun bindsTablet() = binds("tablet")
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-xhdpi") fun bindsPhone() = binds("phone")

    /** Lines drawn with the right button, a right click that still is one, and the mouse's side buttons. */
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun lines() {
        start(false); page(); app.model.newTab(secure = false, url = "https://b.test/").title = "Second"; idle(900); val m = app.model; val n = m.tabs.size
        for (mode in 1..2) { app.settings.update { themeMode = mode }; draw(listOf(o(700f, 300f), o(705f, 200f), o(if (mode == 1) 520f else 890f, 205f)), "lines-tab-$mode"); check(m.focusedTab.title == if (mode == 1) "A test page" else "Second") { "up and left is the tab before: ${m.focusedTab.title}" } }
        draw(listOf(o(700f, 300f), o(600f, 300f), o(700f, 300f), o(600f, 300f)), "lines-nothing"); check(m.tabs.size == n && app.ui.overlays.isEmpty() && app.mouse.path.isEmpty()) { "nothing" }
        draw(listOf(o(700f, 300f), o(705f, 420f), o(880f, 425f)), "lines-close"); check(m.tabs.size == n - 1) { "down and right closes it" }
        // On the home page a right click that doesn't move still opens a menu, and with the lines off it always does.
        m.goHome(m.focusedTab); idle(1500); fun menu(why: String) { shot("lines-menu"); check(app.ui.overlays.isNotEmpty()) { why }; app.ui.closeAll(); idle(600) }
        val card = text("GitHub").center; draw(listOf(card, card)); menu("a right click")
        app.settings.update { mouseLines = false }; val was = m.tabs.size; draw(listOf(o(700f, 300f), o(705f, 420f), o(880f, 425f))); check(m.tabs.size == was && app.mouse.path.isEmpty()) { "off" }; app.ui.closeAll(); idle(600)
        // The side buttons and the wheel go by what's set.
        app.settings.update { binds = mapOf("m..forward" to "NEW_TAB", "m.s.wheelUp" to "ALL_TABS") }; idle(300)
        val now = android.os.SystemClock.uptimeMillis(); val p = arrayOf(android.view.MotionEvent.PointerProperties().apply { id = 0; toolType = android.view.MotionEvent.TOOL_TYPE_MOUSE })
        fun e(what: Int, button: Int, turn: Float, meta: Int) = android.view.MotionEvent.obtain(now, now, what, 1, p, arrayOf(android.view.MotionEvent.PointerCoords().apply { x = 600f; y = 400f; if (turn != 0f) setAxisValue(android.view.MotionEvent.AXIS_VSCROLL, turn) }), meta, button, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_MOUSE, 0)
        act.dispatchGenericMotionEvent(e(android.view.MotionEvent.ACTION_BUTTON_PRESS, android.view.MotionEvent.BUTTON_FORWARD, 0f, 0).also { org.robolectric.util.ReflectionHelpers.callInstanceMethod<Unit>(it, "setActionButton", org.robolectric.util.ReflectionHelpers.ClassParameter.from(Int::class.javaPrimitiveType, android.view.MotionEvent.BUTTON_FORWARD)) }); idle(900); check(m.tabs.size == was + 1) { "side button" }
        act.dispatchGenericMotionEvent(e(android.view.MotionEvent.ACTION_SCROLL, 0, 1f, KeyEvent.META_SHIFT_ON)); idle(900); check(app.ui.overlays.isNotEmpty()) { "shift and the wheel" }; app.ui.closeAll(); idle(600)
    }

    /** With a folder of the bookmark bar open, the mouse opens the next one just by going there. */
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun barFolders() {
        start(false); page(); app.settings.update { bookmarkBar = "always" }; val l = app.library
        val news = l.addFolder("News"); val work = l.addFolder("Work"); val fun2 = l.addFolder("Recipes"); for ((t, f) in listOf("Morning paper" to news, "Radio" to news, "World" to news, "Plan for the week" to work, "Mail" to work, "Soup" to fun2)) l.toggleBookmark(t, "https://${t.take(3).lowercase()}.test/", f.id)
        l.toggleBookmark("Maps", "https://maps.test/"); idle(1500)
        for (mode in 1..2) { app.settings.update { themeMode = mode }; idle(600)
            val a = text("News").center; touch(0, a.x, a.y); touch(1, a.x, a.y); idle(900); shotAll("barfolders-first-$mode"); check(has("Radio")) { "open" }
            val b = text("Work").center; point(b.x, b.y); shotAll("barfolders-next-$mode"); check(has("Plan for the week") && !has("Radio") && app.ui.overlays.size == 1) { "the next one" }
            val c = text("Recipes").center; point(c.x, c.y); check(has("Soup") && !has("Mail")) { "and the next" }
            // Going into the list, or over a plain bookmark, changes nothing.
            val m = text("Maps").center; point(m.x, m.y); check(has("Soup")) { "a bookmark" }; app.ui.closeAll(); idle(600) }
    }

    /** Several bookmarks and pages picked with the mouse, the keys and a hold, and what's done with them. */
    private fun picks(name: String) {
        start(false); page(); val s = app.settings; s.update { libraryGrid = false }; val l = app.library; val wide = name == "tablet"; val ctrl = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
        val f = l.addFolder("Trips"); for (t in listOf("Ferry", "Hotel", "Museum", "Night train", "Weather")) { l.toggleBookmark(t, "https://${t.take(4).trim().lowercase()}.test/"); l.addHistory(t, "https://${t.take(4).trim().lowercase()}.test/a") }
        app.openLibrary(app.model.focusedTab, 0); idle(1500)
        for (mode in 1..2) { s.update { themeMode = mode }; idle(600); key(KeyEvent.KEYCODE_A, ctrl); idle(600); shotAll("picks-$name-all-$mode"); check(has("6 picked")) { "Ctrl A" }; key(KeyEvent.KEYCODE_ESCAPE); idle(600); check(!has("6 picked") && app.ui.overlays.isNotEmpty()) { "Esc" } }
        // Held, and then a tap adds to it. On a phone the panel is a window of its own.
        fun hold(t: String) { val g = Class.forName("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null)!!
            @Suppress("UNCHECKED_CAST") val top = if (wide) act.window.decorView else (g.javaClass.getDeclaredField("mViews").apply { isAccessible = true }.get(g) as List<android.view.View>).last()
            val at = text(t).center; val now = android.os.SystemClock.uptimeMillis(); for (what in 0..1) { top.dispatchTouchEvent(android.view.MotionEvent.obtain(now, android.os.SystemClock.uptimeMillis(), what, at.x, at.y, 0)); idle(900) } }
        hold("Hotel"); check(has("1 picked")) { "held" }; click("Museum"); check(has("2 picked")) { "tapped" }; shotAll("picks-$name-two")
        tap("Move picked"); idle(900); shotAll("picks-$name-move"); click("Trips"); idle(600); if (has("Move here")) click("Move here"); idle(900); shotAll("picks-$name-moved"); check(l.bookmarksIn(f.id).map { it.title }.toSet() == setOf("Hotel", "Museum")) { l.bookmarks.map { it.title + it.folder } }
        rule.runOnUiThread { app.ui.notice!!.actions.single().second() }; idle(600); check(l.bookmarksIn(f.id).isEmpty() && l.bookmarks.size == 5) { "undone" }
        key(KeyEvent.KEYCODE_A, ctrl); key(KeyEvent.KEYCODE_FORWARD_DEL); idle(900); check(l.bookmarks.isEmpty() && l.folders.isEmpty()) { "deleted" }; shotAll("picks-$name-deleted"); rule.runOnUiThread { app.ui.notice!!.actions.single().second() }; idle(600); check(l.bookmarks.size == 5 && l.folders.size == 1) { "back" }
        app.ui.closeAll(); idle(900); app.openLibrary(app.model.focusedTab, 1); idle(1500); val n = app.model.tabs.size
        hold("Weather"); click("Ferry"); shotAll("picks-$name-history"); tap("Open in new tabs"); idle(900); check(app.model.tabs.size == n + 2 && app.model.focusedTab.title == "A test page") { "behind" }
        app.ui.closeAll(); idle(900); app.openLibrary(app.model.focusedTab, 1); idle(1500); val all = l.history.size; key(KeyEvent.KEYCODE_A, ctrl); key(KeyEvent.KEYCODE_FORWARD_DEL); idle(600); check(l.history.isEmpty()) { "history" }; rule.runOnUiThread { app.ui.notice!!.actions.single().second() }; idle(600); check(l.history.size == all) { "back again" }
        app.ui.closeAll(); idle(600)
    }
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun picksTablet() = picks("tablet")
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-xhdpi") fun picksPhone() = picks("phone")

    /** A tab opened behind comes into view in a full strip, at its end or right beside the one that's open. */
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun stripFollows() {
        start(false); page(); val m = app.model; for (i in 1..16) m.newTab(secure = false, url = "https://t$i.test/").title = "Tab $i"
        idle(1500); m.selectTab(m.tabs[2].id, m.focusedPane); idle(1500); shot("strip-before")
        fun seen(t: String) = rule.onAllNodes(androidx.compose.ui.test.hasText(t)).fetchSemanticsNodes().map { it.boundsInRoot }.any { it.width > 20 && it.top < 60 && it.right < 1230 }
        check(seen("Tab 1") && !seen("Tab 16")) { "a full strip, at its start" }
        m.newTab(secure = false, url = "https://new.test/", show = false, opener = m.focusedTab.id).title = "From a link"; idle(1500); shot("strip-end"); check(seen("From a link") && m.focusedTab.title == "Tab 1") { "at the end" }
        // A copy goes right after its own tab, which is out of view now.
        m.duplicateTab(m.tabs[2].id); m.focusedTab.title = "The copy"; idle(1500); shot("strip-beside"); check(seen("The copy")) { "beside it" }
        // With nothing new, scrolling away stays as it is.
        val w = m.focusedTab; w.title = "Still the copy"; idle(900); check(seen("Still the copy"))
    }

    /** A note that hangs on a part of a page: picking the part, writing it, the list, and what the page is told. */
    private fun pins(name: String) {
        start(false); page(); val s = app.settings; s.update { showHelp = true; barButtons = listOf("notes", "reload") }; val tab = app.model.focusedTab; val book = app.notes
        val picking = NotePins::class.java.getDeclaredField("picking\$delegate").apply { isAccessible = true }.get(app.pins) as androidx.compose.runtime.MutableState<NotePins.Picking?>
        fun part(id: String? = null, field: Boolean = true) { picking.value = NotePins.Picking(tab, id, tab.url); idle(900) }
        val word = """{"k":"part","tag":"input","id":"email","label":"Email address","css":"#email","field":true,"wider":true,"back":false}"""
        for (mode in 1..2) { s.update { themeMode = mode }; part(); shot("pins-$name-pick-$mode"); check(has("Tap a part of the page")) { "asks" }; app.pins.onPart(tab, word); idle(600); shot("pins-$name-part-$mode"); check(has("Email address") && has("Pin")) { "has it" }; if (mode == 1) { key(KeyEvent.KEYCODE_ESCAPE); idle(600); check(app.pins.picking == null && !has("Email address")) { "Esc" } } }
        click("Pin"); idle(1200); shotAll("pins-$name-editor"); check(app.pins.picking == null && box() != null && has("Email address") && has("This page")) { "written for it" }
        type("me@example.com"); click("This page"); idle(600); tap("Back"); idle(900); shotAll("pins-$name-list"); val n = book.list.single(); check(n.pin?.label == "Email address" && n.pin!!.all && n.pin!!.field && n.site == "a.test" && n.body.text == "me@example.com") { "$n" }
        // What the page is told, in the colours of the theme, and nothing with the eye off.
        val told = JSONObject(app.pins.forPage("https://www.a.test/other", 1280)!!); check(told.getString("k") == "pins" && told.getJSONArray("list").getJSONObject(0).let { it.getString("id") == n.id && it.getJSONArray("runs").getJSONObject(0).getString("t") == "me@example.com" } && told.getJSONObject("look").getString("b").length == 7) { "$told" }
        check(app.pins.forPage("https://b.test/", 1280) == null) { "another site" }; tap("Hide pinned notes on pages"); check(!s.notesOnPages && app.pins.forPage("https://a.test/", 1280) == null) { "hidden" }; tap("Show pinned notes on pages")
        tap("More"); shotAll("pins-$name-menu"); check(has("Show on the page") && has("Unpin") && has("Pin somewhere else")) { "menu" }; click("Unpin"); idle(600); check(book.list.single().pin == null) { "unpinned" }; rule.runOnUiThread { app.ui.notice!!.actions.single().second() }; idle(600); check(book.list.single().pin != null) { "back" }
        // From the page: moved, folded up, opened, and gone with a way back.
        app.pins.onPage(mapOf("note" to n.id, "do" to "move", "dx" to 12, "dy" to -30)); app.pins.onPage(mapOf("note" to n.id, "do" to "small", "on" to true)); book.list.single().pin!!.let { check(it.dx == 12 && it.dy == -30 && it.small) { "$it" } }
        app.ui.closeAll(); idle(900); app.pins.onPage(mapOf("note" to n.id, "do" to "edit")); idle(1200); check(box()?.now?.text == "me@example.com") { "edit" }; app.ui.closeAll(); idle(900); check(book.list.single().pin?.dx == 12) { "the editor leaves it where it hangs" }
        app.pins.onPage(mapOf("note" to n.id, "do" to "remove")); idle(600); shot("pins-$name-removed"); check(book.list.isEmpty() && has("Undo")) { "gone" }; rule.runOnUiThread { app.ui.notice!!.actions.single().second() }; idle(600); check(book.list.size == 1)
        // Another note, hung there instead; and another tab ends the picking.
        book.put(com.zr.securify.data.Note("g", "", com.zr.securify.data.NoteText.of("General"), 5, 5)); part("g"); app.pins.onPart(tab, word.replace("}", ",\"secret\":true}")); idle(300); click("Pin"); idle(900); shot("pins-$name-secret"); check(book.note("g")!!.let { it.site == "a.test" && it.pin != null } && has("Notes aren't locked")) { "hung, and told" }
        part(); app.model.newTab(secure = false, url = "https://b.test/"); idle(900); check(app.pins.picking == null) { "another tab" }
    }
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun pinsTablet() = pins("tablet")
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-xhdpi") fun pinsPhone() = pins("phone")

    private fun box(): NoteBox? { val g = Class.forName("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null)!!
        @Suppress("UNCHECKED_CAST") val all = g.javaClass.getDeclaredField("mViews").apply { isAccessible = true }.get(g) as List<android.view.View>
        fun find(v: android.view.View): NoteBox? = v as? NoteBox ?: (v as? android.view.ViewGroup)?.let { p -> (0 until p.childCount).firstNotNullOfOrNull { find(p.getChildAt(it)) } }
        return all.firstNotNullOfOrNull(::find)
    }
    private fun tap(name: String) { rule.runOnUiThread { rule.onAllNodes(androidx.compose.ui.test.hasContentDescription(name) and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNodes().last().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!.invoke() }; idle(600) }
    private val swatch = androidx.compose.ui.test.SemanticsMatcher("a colour") { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.label == "Use this colour" }
    private fun type(t: String) { val b = box()!!; rule.runOnUiThread { for (c in t) b.text.replace(b.selectionStart, b.selectionEnd, c.toString()) }; idle(300) }
    private fun photo(name: String): com.zr.securify.data.NotePic { val f = File(act.filesDir, name); val b = Bitmap.createBitmap(800, 500, Bitmap.Config.ARGB_8888)
        Canvas(b).apply { drawColor(0xFF9FC6E8.toInt()); val p = android.graphics.Paint(1); p.color = 0xFFF7D774.toInt(); drawCircle(620f, 130f, 60f, p); p.color = 0xFF4E8A5B.toInt(); drawCircle(200f, 640f, 360f, p); p.color = 0xFF3C6E49.toInt(); drawCircle(640f, 700f, 380f, p) }
        f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }; return com.zr.securify.data.NotePic(f.path, 800, 500) }

    /** Notes: for the site that's open and general ones, written with looks and a picture, counted on the button, from the toolbar, the menu and the keyboard. */
    private fun notes(name: String) {
        start(false); page(); val s = app.settings; val book = app.notes; val wide = name == "tablet"; s.update { showHelp = true; barButtons = listOf("notes", "reload") }; idle(1200)
        tap("Notes"); idle(900); shotAll("notes-$name-empty"); check(has("No notes here yet") && has("This site") && has("General")) { "empty" }
        check((app.notesCard != null) == wide && app.ui.overlays.size == 1) { "floats on a tablet only" }
        if (wide) { check(app.ui.clear && app.notesCard!!.card.top >= at("Notes").bottom - 4 && app.notesCard!!.card.top < 130) { "under the button: ${app.notesCard!!.card} ${at("Notes")}" } }
        tap("New note"); idle(900); val b = box()!!; check(has("a.test")) { "for this site" }
        // Written with the buttons, the way a person would.
        tap("Text size"); click("Title"); type("Trip ideas"); type("\n"); check(b.look.size == 0) { "after a title it's ordinary again" }
        tap("Bold"); type("Book"); tap("Bold"); type(" the train, "); tap("Text colour"); idle(300)
        rule.onAllNodes(swatch).fetchSemanticsNodes()[3].let { n -> rule.runOnUiThread { n.config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!.invoke() } }; idle(300); type("then pack"); shotAll("notes-$name-colours"); tap("Text colour")
        type("\n"); tap("List"); type("passport\ncharger\n\n"); check(b.text.toString() == "Trip ideas\nBook the train, then pack\n•  passport\n•  charger\n") { b.text }
        rule.runOnUiThread { b.put(listOf(photo("note_a.jpg"))) }; repeat(6) { idle(200); Thread.sleep(50) }
        val n = b.now; val at = n.text.indexOf("Book"); check(n.looks[0].size == 175 && n.looks[at].bold && !n.looks[at + 5].bold && n.looks[n.text.indexOf("then")].color != 0 && n.pics.size == 1) { "${n.runs.map { "${it.from} ${it.look}" }}" }
        rule.runOnUiThread { b.setSelection(at + 5, at + 8) }; tap("Highlight"); rule.onAllNodes(swatch).fetchSemanticsNodes()[0].let { x -> rule.runOnUiThread { x.config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!.invoke() } }; idle(300); tap("Highlight")
        check(b.now.looks[at + 5].back != 0 && b.now.looks[at + 9].back == 0); tap("Undo"); check(b.now.looks[at + 5].back == 0) { "undo" }; tap("Redo"); check(b.now.looks[at + 5].back != 0) { "redo" }
        for (mode in listOf(2, 1)) { s.update { themeMode = mode }; idle(900); val x = box()!!; check(x.now.pics.size == 1 && x.now.looks[0].size == 175 && x.canUndo) { "it's all there in the other colours" }; shotAll("notes-$name-written-$mode"); Thread.sleep(600); shotAll("notes-$name-written-$mode") }
        idle(1200); check(book.count("a.test") == 1 && book.list.single().body == box()!!.now && book.list.single().site == "a.test") { "saved by itself: ${book.list.size}" }
        // The picture's own menu.
        box()!!.let { x -> val i = x.now.text.indexOf(com.zr.securify.data.NoteText.PIC); rule.runOnUiThread { x.onPicture(i, 80f, 120f) }; idle(600); shotAll("notes-$name-picture"); check(has("Full width") && has("Remove") && has("Open")); click("Small"); check(x.now.pics.single().share == 30) }
        tap("Back"); idle(900); check(has("Trip ideas") && has("This site 1")) { "in the list" }; shotAll("notes-$name-list")
        // A general one, started from the list, and one that's left empty.
        click("General"); tap("New note"); idle(900); type("Milk and eggs"); tap("Back"); idle(900); check(book.list.map { it.site }.toSet() == setOf("a.test", "")) { "${book.list.map { it.site }}" }
        tap("New note"); idle(900); tap("Back"); idle(900); check(book.list.size == 2) { "an empty one isn't kept" }
        book.put(com.zr.securify.data.Note("x1", "example.com", com.zr.securify.data.NoteText.of("Order number\nAsk about the blue one"), 5, 5)); idle(600); click("All 3"); idle(900); shotAll("notes-$name-all"); check(has("example.com") && has("Order number") && has("Milk and eggs")) { "all" }
        // Deleting one can be taken back.
        tap("More"); shotAll("notes-$name-menu"); check(has("Delete") && has("Copy text") && has("Move to a.test")) { "menu" }; click("Delete"); check(book.list.size == 2) { "deleted" }; shotAll("notes-$name-deleted"); check(has("Undo")) { "Undo in sight" }; rule.runOnUiThread { app.ui.notice!!.actions.single().second() }; idle(600); check(book.list.size == 3) { "back" }
        // Counted on the button, and gone on another site. The floating one stays and follows along.
        check(rule.onAllNodesWithText("1").fetchSemanticsNodes().isNotEmpty()) { "badge" }
        if (wide) { app.model.navigate(app.model.focusedTab, "https://b.test/"); idle(1200); check(app.notesCard != null && !has("This site 1") && has("This site")) { "follows the page" }; app.model.navigate(app.model.focusedTab, "https://www.a.test/x"); idle(1200); shotAll("notes-$name-badge"); check(has("This site 1")); tap("Notes"); idle(900); check(app.ui.overlays.isEmpty()) { "a second tap" } }
        else { app.ui.closeAll(); idle(900); shotAll("notes-$name-badge") }
        // From the menu, which has the number too, and the button's own menu. Not on the toolbar, the menu button has it.
        s.update { barButtons = listOf("reload"); floatingMenu = true }; idle(900); shot("notes-$name-more"); val m = at("Menu"); check(rule.onAllNodesWithText("1").fetchSemanticsNodes().any { it.boundsInRoot.let { r -> r.left > m.left - 4 && r.right <= m.right + 8 && r.top < m.center.y } }) { "on the menu button" }
        app.openMenu(app.model.focusedPane, o(m.left, m.bottom)); idle(1200); shotAll("notes-$name-in-menu"); click("Notes"); idle(1200); check(app.ui.overlays.size == 1 && app.ui.overlays[0].kind == OverlayKind.SHEET && has("Trip ideas")) { "from the menu" }; shotAll("notes-$name-panel"); app.ui.closeAll(); idle(900)
        key(KeyEvent.KEYCODE_Y, KeyEvent.META_CTRL_ON or KeyEvent.META_SHIFT_ON); idle(900); check(has("Trip ideas")) { "Ctrl Shift Y" }; app.ui.closeAll(); idle(900)
        app.showButtonMenu("notes", app.model.focusedPane, app.model.focusedTab, o(300f, 60f)); idle(900); shotAll("notes-$name-button"); click("New general note"); idle(1200); check(box() != null && has("General")) { "a general one" }; app.ui.closeAll(); idle(900)
        // The next start has them, and the picture nobody uses is let go of.
        val old = File(act.filesDir, "note_old.jpg").apply { writeBytes(ByteArray(9)); setLastModified(5) }; book.tidy(act.filesDir); check(!old.exists() && File(act.filesDir, "note_a.jpg").exists()) { "tidy" }
        check(com.zr.securify.data.NoteBook(app.prefs).list.toList() == book.list.toList()) { "the next start" }
    }
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun notesTablet() = notes("tablet")
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-xhdpi") fun notesPhone() = notes("phone")

    /** Desktop view says it's a computer, but not to a site whose robot check wouldn't believe it, and only that site. */
    private fun robotChecks(own: String) {
        start(false); page(); val t = app.model.focusedTab; app.model.setDesktop(t, true); idle(900); val h = app.host.tabs[t.id]!!
        fun says() = h.webView!!.settings.userAgentString.let { if ("X11" in it) "computer" else if ("Mobile" in it) "phone" else "tablet" }
        fun last() = shadowOf(h.webView!!).lastLoadedUrl
        fun ask(url: String, main: Boolean) = object : android.webkit.WebResourceRequest {
            override fun getUrl() = android.net.Uri.parse(url); override fun isForMainFrame() = main; override fun isRedirect() = false; override fun hasGesture() = false; override fun getMethod() = "GET"; override fun getRequestHeaders() = emptyMap<String, String>()
        }
        fun opens(url: String) { rule.runOnUiThread { h.webView!!.webViewClient.let { it.shouldInterceptRequest(h.webView!!, ask(url, true)); it.onPageStarted(h.webView!!, url, null) } } }
        fun refuses(url: String, vararg more: Pair<String, String>) { opens(url); rule.runOnUiThread { h.webView!!.webViewClient.onReceivedHttpError(h.webView!!, ask(url, true), android.webkit.WebResourceResponse("text/html", "utf-8", 403, "Forbidden", mapOf(*more), java.io.ByteArrayInputStream(ByteArray(0)))) }; idle(300) }
        fun widget() { rule.runOnUiThread { h.webView!!.webViewClient.shouldInterceptRequest(h.webView!!, ask("https://challenges.cloudflare.com/turnstile/v0/api.js", false)) }; idle(300) }
        fun go(url: String) { app.model.navigate(t, url); idle(900) }
        check(says() == "computer") { says() }
        refuses("https://a.test/x"); check(says() == "computer") { "an ordinary refusal" }
        refuses("https://www.shop.test/x?__cf_chl_rt_tk=abc", "cf-mitigated" to "challenge"); check(says() == own && last() == "https://www.shop.test/x") { "${says()} ${last()}" }
        go("https://b.test/"); check(says() == "computer") { "elsewhere: ${says()}" }
        go("https://accounts.google.com/"); check(says() == "phone") { "sign-in: ${says()}" }
        go("https://login.shop.test/"); check(says() == own) { "the whole site: ${says()}" }
        // A check inside a page: at once while it opens, and never under their fingers.
        go("https://forum.test/"); opens("https://forum.test/"); widget(); check(says() == own && last() == "https://forum.test/") { "widget ${says()}" }
        go("https://form.test/"); opens("https://form.test/"); idle(200); rule.runOnUiThread { for (a in 0..1) android.view.MotionEvent.obtain(1, android.os.SystemClock.uptimeMillis(), a, 50f, 50f, 0).let { h.webView!!.dispatchTouchEvent(it) } }
        widget(); check(says() == "computer" && has("Reload")) { "typed in: ${says()}" }; shot("check-$own"); click("Reload"); check(says() == own) { "after a reload: ${says()}" }
        // It goes on asking: then as without desktop view.
        go("https://www.shop.test/x"); repeat(3) { refuses("https://www.shop.test/x", "cf-mitigated" to "challenge") }; check(says() == "phone") { "asked again and again: ${says()}" }
        // A secure tab keeps what it finds to itself, and off and on starts over.
        val s = app.model.newTab(secure = true, url = "https://www.shop.test/x"); idle(1500); check("X11" in app.host.tabs[s.id]!!.webView!!.settings.userAgentString) { "secure" }
        app.model.setDesktop(t, false); idle(900); check(says() == "phone"); app.model.setDesktop(t, true); idle(900); go("https://www.shop.test/x"); check(says() == "computer") { "starts over: ${says()}" }
    }
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun robotChecksTablet() = robotChecks("tablet")
    @Test @Config(sdk = [35], qualifiers = "w411dp-h800dp-port-mdpi") fun robotChecksPhone() = robotChecks("phone")

    /** With the mouse: the toolbar's buttons and the menu's items change places, a menu item has a menu, and the address too. */
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun mouseMoves() {
        start(false); page(); val s = app.settings; s.update { barButtons = listOf("reload", "bookmark", "downloads"); barLeft = emptyList() }; idle(1500)
        val name = if (rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Reload")).fetchSemanticsNodes().isEmpty()) "Stop" else "Reload"
        // Along the right side, over to the left of the address, and a click is still a click.
        hover(listOf(at(name).center, o(at("Downloads").right - 4, at(name).center.y)), "moves-bar"); check(s.barButtons == listOf("bookmark", "downloads", "reload")) { "${s.barButtons}" }
        hover(listOf(at("Bookmark this page").center, o(text("a.test").left - 60, at(name).center.y)), "moves-left"); check(s.barLeft == listOf("bookmark") && s.barButtons == listOf("downloads", "reload")) { "${s.barLeft} ${s.barButtons}" }
        hover(listOf(at("Downloads").center, o(at("Downloads").center.x, 500f))); check(s.barButtons == listOf("downloads", "reload")) { "let go away from the bar" }; check(app.ui.overlays.isEmpty())
        // The address: all of it picked, with its menu.
        text("a.test").center.let { press(it.x, it.y) }; shotAll("address-menu"); check(has("Copy") && has("Paste and go") && has("Edit address") && has("https://a.test/")) { "address" }
        click("Copy"); idle(600); check((act.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).primaryClip?.getItemAt(0)?.text.toString() == "https://a.test/"); app.ui.closeAll(); idle(6000)
        app.openOmnibox(app.model.focusedTab, edit = true); idle(1500); rule.onAllNodes(androidx.compose.ui.test.hasSetTextAction()).fetchSemanticsNodes().first().boundsInRoot.let { press(it.left + 40, it.center.y) }; shotAll("address-field"); check(has("Cut") && has("Paste and go")) { "field" }
        check(rule.onAllNodes(androidx.compose.ui.test.hasSetTextAction()).fetchSemanticsNodes().first().config[androidx.compose.ui.semantics.SemanticsProperties.TextSelectionRange].let { it.min == 0 && it.max > 5 }) { "all of it" }; app.ui.closeAll(); idle(900)
        // The menu.
        fun order(f: Boolean) = s.menuOrderOf(f).let { MenuItems.ordered(it).map { d -> d.id } }
        for (floating in listOf(true, false)) {
            s.update { floatingMenu = floating }; if (floating) app.openMenu(app.model.focusedPane, o(900f, 60f)) else app.ui.launch { app.ui.sheet<Unit> { MenuSheet(app.model.focusedPane) } }; idle(1500); shot("menu-$floating")
            val names = listOf("Bookmarks", "History"); text(names[1]).center.let { press(it.x, it.y) }; shotAll("menu-$floating-item"); check(has("Hide from menu") && has("Edit menu") && has("Keep history")) { "item menu $floating" }
            click("Add to toolbar"); idle(600); check("history" in s.barButtons); s.update { barButtons = barButtons - "history" }; idle(900)
            val a = text(names[0]).center; val b = text(names[1]).center; val was = order(floating)
            hover(listOf(a, if (floating) o(b.x, b.y + 12) else b), "menu-$floating-moves"); val now = order(floating); check(now.indexOf("bookmarks") > now.indexOf("history") && was.indexOf("bookmarks") < was.indexOf("history") && now.size == was.size) { "$was then $now" }
            text("History").center.let { press(it.x, it.y) }; click("Hide from menu"); idle(900); check("history" in s.menuHiddenOf(floating)) { "hidden" }; app.ui.closeAll(); s.setMenuHidden(floating, s.menuHiddenOf(floating) - "history"); idle(900)
        }
    }

    /** Widgets of the title bar or tab strip, moved with the mouse: another place, out to float, and back in. */
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun mouseWidgets() {
        start(false); page(); val k = com.zr.securify.data.ToolWidgetKinds; val s = app.settings
        for (look in listOf("tab", "pill")) {
            s.update { barWidgetLook = look }; app.saveToolWidgets(listOf(k.make("battery", "bar").copy(id = "a"), k.make("clock", "bar").copy(id = "b"), k.make("timer", "bar").copy(id = "c"))); idle(2000); shot("carry-$look")
            fun spot(id: String) = app.barCarry.spots.entries.first { it.key.endsWith("|$id") }.value
            fun ids() = app.toolWidgets.map { it.id + "-" + it.place }
            val a = spot("a"); val c = spot("c"); check(a.left < spot("b").left && spot("b").left < c.left)
            hover(listOf(a.center, o(c.right - 3, a.center.y)), "carry-$look-moves"); check(ids() == listOf("b-bar", "c-bar", "a-bar")) { "${ids()}" }
            hover(listOf(spot("c").center, o(900f, 300f), o(300f, 420f)), "carry-$look-out"); check(ids().toSet() == setOf("b-bar", "a-bar", "c-float")) { "${ids()}" }; shot("carry-$look-floats", 1200)
            val w = app.toolWidgets.first { it.id == "c" }; check(w.x == 0f && w.y in 0.2f..0.8f) { "${w.x} ${w.y}" }
            val face = rule.onAllNodes(androidx.compose.ui.test.hasTestTag("floating-c")).fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.center ?: o(60f, 420f)
            hover(listOf(face, o(500f, 200f), o(1000f, 90f)), "carry-$look-hint") { check(has("Drag it onto the tab bar to put it back")) { "hint" } }
            val now = rule.onAllNodes(androidx.compose.ui.test.hasTestTag("floating-c")).fetchSemanticsNodes().first().boundsInRoot.center
            hover(listOf(now, o(900f, 200f), spot("a").center), "carry-$look-back") { check(has("Let go to put it in the tab bar")) { "over it" } }; check(ids().toSet() == setOf("b-bar", "a-bar", "c-bar")) { "${ids()} from $face" }; shot("carry-$look-in", 900)
        }
    }

    /** Sites left out of the video player, from the menu and in Settings. */
    @Test @Config(sdk = [35], qualifiers = "w800dp-h1500dp-port-mdpi") fun playerOff() {
        start(false); page(); val s = app.settings; s.update { videoControls = true; barButtons = listOf("videoPlayer", "reload"); showHelp = true }; app.model.applyPrefs(); idle(1200); check(s.videoFullOnly && com.zr.securify.web.Prefs.videoFullOnly) { "only full screen at first" }; shot("player-on")
        at("Video player on").center.let { press(it.x, it.y) }; shot("player-menu"); check(has("Only in full screen")); app.ui.closeAll(); idle(600)
        app.togglePlayer(app.model.focusedTab); idle(900); shot("player-off"); check(s.playerOffSites == listOf("a.test") && !app.playerOn("https://m.a.test/x") && "a.test" in com.zr.securify.web.Prefs.playerOff)
        s.update { playerOffSites = playerOffSites + "video.example.com" }; app.ui.launch { app.ui.screen<Unit>(area = com.zr.securify.data.ThemeArea.SETTINGS) { SettingsScreen() } }; idle(1500); click("Browsing"); idle(600); shot("player-settings"); click("Sites left out"); shot("player-sites"); check(has("video.example.com"))
        at("Remove video.example.com"); rule.onNode(androidx.compose.ui.test.hasContentDescription("Remove video.example.com")).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); idle(600); check(s.playerOffSites == listOf("a.test")); app.ui.closeAll(); idle(900)
        app.togglePlayer(app.model.focusedTab); idle(600); check(s.playerOffSites.isEmpty() && com.zr.securify.web.Prefs.playerOff.isEmpty())
    }

    private var downAt = 0L
    private fun touch(what: Int, x: Float, y: Float) {
        val now = android.os.SystemClock.uptimeMillis(); if (what == 0) downAt = now
        app.activity.window.decorView.dispatchTouchEvent(android.view.MotionEvent.obtain(downAt, now, what, x, y, 0)); idle(16)
    }
    private fun carry(from: androidx.compose.ui.geometry.Rect, to: androidx.compose.ui.geometry.Rect, shot: String? = null) {
        val x = from.left + 90f; val y = from.center.y; val end = to.center.y
        touch(0, x, y); idle(900); for (i in 1..12) touch(2, x, y + (end - y) * i / 12)
        if (shot != null) shot(shot, 400); touch(1, x, end); idle(1200)
    }
    @Test @Config(sdk = [35], qualifiers = "w1100dp-h1500dp-port-mdpi")
    fun editor() {
        start(false); page(); val s = app.settings
        app.editTopBar(); shot("sides-editor", 1500)
        fun tap(name: String) { rule.onNode(androidx.compose.ui.test.hasContentDescription(name)).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); idle(900) }
        tap("Move Reload to the left"); check(s.barLeft == listOf("reload") && "reload" !in s.barButtons) { "tap ${s.barLeft} ${s.barButtons}" }
        val address = { rule.onAllNodes(androidx.compose.ui.test.hasText("Address")).fetchSemanticsNodes().map { it.boundsInRoot }.maxBy { it.top } }
        carry(text("Save from page"), address(), "sides-editor-drag")
        check(s.barLeft == listOf("reload", "pageMedia")) { "drag ${s.barLeft} ${s.barButtons}" }
        shot("sides-editor-after", 600)
        carry(address(), text("Secure mode")); check(s.barLeft.size == 3 && s.barLeft.last() == "secureToggle") { "address ${s.barLeft} ${s.barButtons}" }
        tap("Remove Reload"); check("reload" !in s.barLeft + s.barButtons) { "remove" }
        tap("Move Secure mode to the right"); check(s.barButtons.first() == "secureToggle") { "back ${s.barButtons}" }
        tap("Add Home"); check(s.barButtons.last() == "home") { "add" }
        rule.onNode(androidx.compose.ui.test.hasText("Reset")).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); idle(900)
        check(s.barLeft.isEmpty() && s.barButtons == BarButtons.defaults) { "reset" }
    }
}

/** Every toolbar and floating widget, with made-up answers from the web. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreensTestWidgets : ScreensBase() {
    private fun widgets(place: String): List<com.zr.securify.data.ToolWidget> {
        val all = com.zr.securify.data.ToolWidgetKinds.list.filter { it.type !in listOf("speed", "ip", "media") }.mapIndexed { i, k ->
            var w = com.zr.securify.data.ToolWidgetKinds.make(k.type, place).copy(id = "w$i", x = (i % 2).toFloat(), y = (i / 2) / 6f)
            if (k.type == "weather") w = w.with("place", "Kuala Lumpur").with("lat", 3.14).with("lon", 101.69)
            if (k.type == "clock") w = w.with("zone", "Asia/Tokyo")
            if (k.type == "note") w = w.with("note", "Milk, eggs\nCall the bank about the card")
            w
        }
        fun fact(j: String) = WebFacts.Fact(JSONObject(j), System.currentTimeMillis())
        for (w in all) when (w.type) {
            "weather" -> WebFacts.got[weatherUrl(w)] = fact("""{"current":{"temperature_2m":31.4,"weather_code":80,"is_day":1},"daily":{"temperature_2m_max":[33.2],"temperature_2m_min":[24.6],"precipitation_probability_max":[70]}}""")
            "rates" -> WebFacts.got["https://api.frankfurter.dev/v1/latest?base=USD&symbols=EUR"] = fact("""{"rates":{"EUR":0.9132}}""")
        }
        return all
    }
    private fun page() { val t = app.model.newTab(secure = false, url = "https://a.test/"); t.title = "A test page"; t.blocked = 23; t.readShare = 0.42f; idle() }

    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi")
    fun floating() {
        start(false); page()
        val all = widgets("float")
        app.saveToolWidgets(all)
        for (mode in 1..2) { app.settings.update { themeMode = mode }; shot("widgets-float$mode", 2000) }
        val timer = all.first { it.type == "timer" }
        WidgetTimers.tap(app, timer); idle(); check(WidgetTimers.runs[timer.id]?.since != null)
        shot("widgets-timer"); WidgetTimers.tap(app, timer); idle(); check(WidgetTimers.runs[timer.id]?.since == null)
    }

    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi")
    fun toolbar() {
        start(false); page()
        for ((i, some) in widgets("bar").chunked(4).withIndex()) for (look in listOf("tab", "pill")) {
            app.settings.update { barWidgetLook = look }
            app.saveToolWidgets(some); shot("widgets-bar$i-$look", 1200)
        }
    }

    /** Every widget and button order beside a phone's address bar, at the smallest common width too. */
    private fun phoneBar(name: String) {
        start(false); page()
        IpInfo.seen[IpInfo.routeOf(app).first] = IpInfo.Seen("203.0.113.7", "MY", System.currentTimeMillis())
        val kinds = com.zr.securify.data.ToolWidgetKinds
        val all = listOf(kinds.make("speed", "bar"), kinds.make("ip", "bar"), kinds.make("media", "bar")) + widgets("bar")
        app.settings.update { barLead = "home"; bottomBar = true; barButtons = listOf("pageMedia", "bookmark", "downloads", "secureToggle") }
        for (look in listOf("tab", "pill")) for (w in all) {
            app.settings.update { barWidgetLook = look }
            app.saveToolWidgets(listOf(w)); shot("$name-$look-${w.type}", 900)
        }
        app.saveToolWidgets(listOf(all[1])); IpInfo.busy[IpInfo.routeOf(app).first] = true; shot("$name-ipbusy", 900); IpInfo.busy.clear()
        app.saveToolWidgets(listOf(all[0], all[1])); shot("$name-two", 900)
        for ((i, order) in listOf(listOf("reload", "zoom", "bookmark", "secureToggle"), listOf("resetIdentity", "downloads", "back", "forward")).withIndex()) {
            app.settings.update { barButtons = order; themeMode = 2 }; shot("$name-order$i", 900)
        }
        // The home page has nothing to save, so that button leaves its place to the next ones.
        app.settings.update { barButtons = listOf("pageMedia", "bookmark", "downloads", "secureToggle"); themeMode = 1 }
        app.model.newTab(secure = false); shot("$name-home", 1200)
        app.saveToolWidgets(emptyList()); shot("$name-none", 900)
    }
    @Test @Config(sdk = [35], qualifiers = "w360dp-h640dp-port-xhdpi") fun phoneSmall() = phoneBar("bar360")
    @Test @Config(sdk = [35], qualifiers = "w411dp-h640dp-port-xhdpi") fun phoneBig() = phoneBar("bar411")

    /** The settings tiles with something behind each badge. */
    private fun tiles(name: String) {
        start(false); page(); app.model.newTab(secure = false, url = "https://b.test/")
        IpInfo.seen[IpInfo.routeOf(app).first] = IpInfo.Seen("203.0.113.7", "MY", System.currentTimeMillis())
        com.zr.securify.net.AdFilter.blocked.set(1284)
        app.saveToolWidgets(widgets("bar").take(3))
        for (mode in 1..2) {
            app.settings.update { themeMode = mode }
            app.ui.launch { app.ui.screen<Unit> { SettingsScreen() } }; shot("$name-$mode", 1500); app.ui.closeAll(); idle(800)
        }
    }
    /** The switch for the badges, and settings without them. */
    private fun badges(name: String) {
        start(false); page(); app.settings.update { showHelp = true; themeMode = 2 }
        fun has(t: String) = rule.onAllNodes(androidx.compose.ui.test.hasText(t)).fetchSemanticsNodes().isNotEmpty()
        app.ui.launch { app.ui.screen<Unit>(area = com.zr.securify.data.ThemeArea.SETTINGS) { SettingsScreen() } }; idle(1500); check(has("Auto")) { "badges are on at first" }
        rule.runOnUiThread { rule.onAllNodes(androidx.compose.ui.test.hasText("Appearance") and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNodes().last().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!.invoke() }; idle(1200)
        rule.runOnUiThread { rule.onNode(androidx.compose.ui.test.hasText("Show badges")).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick) }; idle(900)
        check(!app.settings.showBadges); shot("badges-$name-switch")
        app.ui.closeAll(); idle(900); app.settings.update { themeMode = 1 }
        app.ui.launch { app.ui.screen<Unit>(area = com.zr.securify.data.ThemeArea.SETTINGS) { SettingsScreen() } }; idle(1500); check(!has("Auto")); shot("badges-$name-off")
        app.settings.update { showBadges = true }; idle(900); check(has("Auto")); app.ui.closeAll(); idle(900)
    }
    @Test @Config(sdk = [35], qualifiers = "w411dp-h1500dp-port-mdpi") fun badgesPhone() = badges("phone")
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h1100dp-land-mdpi") fun badgesTablet() = badges("tablet")

    @Test @Config(sdk = [35], qualifiers = "w411dp-h1200dp-port-xhdpi") fun tilesPhone() = tiles("tiles-phone")
    @Test @Config(sdk = [35], qualifiers = "w1100dp-h850dp-land-mdpi") fun tilesTablet() = tiles("tiles-tablet")

    /** Panels open in a window of their own on phones, which pictures miss, so these use a tablet. */
    @Test @Config(sdk = [35], qualifiers = "w1100dp-h1900dp-port-mdpi")
    fun options() {
        start(false); page()
        val kinds = com.zr.securify.data.ToolWidgetKinds
        val speed = kinds.make("speed", "float").copy(id = "s", y = 0.3f).withColor("cBack", 0xFF11162A.toInt()).withColor("cAccent", 0xFFF2A33A.toInt()).withColor("cSecond", 0xFFE5537A.toInt()).with("style", "bars")
        val ip = kinds.make("ip", "float").copy(id = "f", y = 0.4f).withColor("cBack", 0xFFFFEDF3.toInt())
        IpInfo.seen[IpInfo.routeOf(app).first] = IpInfo.Seen("203.0.113.7", "MY", System.currentTimeMillis())
        val all = widgets("float") + speed + ip
        // Both dark and light backgrounds, to see that text and icons stay readable.
        app.saveToolWidgets(all.mapIndexed { i, w -> if (w.id in listOf("s", "f") || i % 3 == 0) w else w.withColor("cBack", if (i % 3 == 1) 0xFF2C1534.toInt() else 0xFFFFFBE0.toInt()) })
        idle(1500)
        for (i in 0 until 30) { NetMeter.downs.add(20000f + 15000f * kotlin.math.sin(i / 3f)); NetMeter.ups.add(4000f + 3000f * kotlin.math.cos(i / 2f)) }
        shot("widgets-colours")
        for (id in listOf("s", "f") + all.filter { it.type in listOf("weather", "clock", "timer") }.map { it.id }) { app.showWidgetOptions(id); shot("widgets-options-$id", 1500); app.ui.closeAll(); idle() }
        app.editWidgetNote(all.first { it.type == "note" }.id); shot("widgets-note", 1500); app.ui.closeAll(); idle()
        app.addToolWidget(); shot("widgets-add", 1500)
    }
}

/** The now playing widget with a video's picture, its options, and dragging widgets into another order. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreensTestPlaying : ScreensBase() {
    private fun play() {
        val t = app.model.newTab(secure = false, url = "https://a.test/"); t.title = "A test page"
        media("tab", t.id); media("playing", true); media("title", "Evening in the hills"); media("artist", "Demo channel"); media("video", true); media("canNext", true); media("picture", frame()); idle()
    }
    private fun make(place: String) = com.zr.securify.data.ToolWidgetKinds.make("playing", place)
    private fun full(id: String, y: Float) = make("float").copy(id = id, y = y).with("quieter", true).with("louder", true).with("download", true)

    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi")
    fun floating() {
        start(false); play()
        app.saveToolWidgets(listOf(make("float").copy(id = "a", y = 0.1f), full("b", 0.4f).with("cover", "frame"), full("c", 0.75f).with("skip", false).withColor("cBack", 0xFF11162A.toInt()), make("float").copy(id = "d", x = 0f, y = 0.95f).with("title", false).with("skip", false).with("cover", "frame")))
        for (mode in 1..2) { app.settings.update { themeMode = mode }; shot("playing-float$mode", 1800) }
        media("tab", null)
    }

    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi")
    fun toolbar() {
        start(false); play()
        for (look in listOf("tab", "pill")) {
            app.settings.update { barWidgetLook = look }
            app.saveToolWidgets(listOf(com.zr.securify.data.ToolWidgetKinds.make("clock", "bar"), make("bar").with("barButtons", true).with("cover", "frame"))); shot("playing-bar-$look", 1200)
        }
        media("tab", null)
    }

    @Test @Config(sdk = [35], qualifiers = "w1100dp-h900dp-port-mdpi")
    fun options() {
        start(false)
        app.saveToolWidgets(listOf(full("a", 0.2f).with("cover", "frame"))); idle()
        app.showWidgetOptions("a"); shot("playing-options", 1500)
        touch(android.view.MotionEvent.ACTION_DOWN, 700f, 850f); for (i in 1..10) touch(android.view.MotionEvent.ACTION_MOVE, 700f, 850f - i * 45f); touch(android.view.MotionEvent.ACTION_UP, 700f, 400f)
        // The options moved; the pictures show the preview stayed.
        check(rule.onAllNodes(androidx.compose.ui.test.hasScrollAction()).fetchSemanticsNodes().any { (it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange)?.value?.invoke() ?: 0f) > 300f })
        shot("playing-options-scrolled", 1500)
    }

    private var downAt = 0L
    private fun touch(what: Int, x: Float, y: Float) {
        val now = android.os.SystemClock.uptimeMillis()
        if (what == android.view.MotionEvent.ACTION_DOWN) downAt = now
        app.activity.window.decorView.dispatchTouchEvent(android.view.MotionEvent.obtain(downAt, now, what, x, y, 0)); idle(16)
    }

    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi")
    fun order() {
        start(false)
        app.saveToolWidgets(listOf("clock", "battery", "playing", "timer").map { com.zr.securify.data.ToolWidgetKinds.make(it, "bar").copy(id = it) })
        app.ui.launch { app.ui.screen<Unit> { SettingsPageScreen(SettingsPage.WIDGETS) { close() } } }; shot("order-before", 1500)
        fun ids() = app.toolWidgets.map { it.id }
        // By the handle, from the first card to about the third.
        val x = 411f - 16 - 16 - 20; val top = ORDER_TOP
        touch(android.view.MotionEvent.ACTION_DOWN, x, top); for (i in 1..14) touch(android.view.MotionEvent.ACTION_MOVE, x, top + i * 10f)
        shot("order-dragging", 300); touch(android.view.MotionEvent.ACTION_UP, x, top + 140f); idle(1500)
        println("ORDER handle " + ids()); check(ids().first() != "clock")
        // Held anywhere else, without opening it.
        val was = ids()
        touch(android.view.MotionEvent.ACTION_DOWN, 120f, top); idle(700); for (i in 1..14) touch(android.view.MotionEvent.ACTION_MOVE, 120f, top + i * 10f)
        touch(android.view.MotionEvent.ACTION_UP, 120f, top + 140f); idle(1500)
        println("ORDER held " + ids()); check(ids() != was); check(app.ui.overlays.size == 1)
        shot("order-after", 500)
        touch(android.view.MotionEvent.ACTION_DOWN, 120f, top); touch(android.view.MotionEvent.ACTION_UP, 120f, top); idle(500); check(app.ui.overlays.size == 2)
    }
    /** The menu over selected text: only our Translate, and out of sight while translating right away. */
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi")
    fun textMenu() {
        start(false)
        var quiet = false; var gone = 0
        val page = com.zr.securify.web.PageView(act, { listOf(com.zr.securify.web.TextButton(com.zr.securify.web.PageView.TRANSLATE, 0, "Translate") {}) }, { quiet }, { true }) {}
        act.findViewById<android.view.ViewGroup>(android.R.id.content).addView(page, 300, 300); idle()
        val own = object : android.view.ActionMode.Callback {
            override fun onCreateActionMode(m: android.view.ActionMode, menu: android.view.Menu): Boolean { menu.add(0, 1, 1, "Copy"); menu.add(0, 0, 2, "Translate"); return true }
            override fun onPrepareActionMode(m: android.view.ActionMode, menu: android.view.Menu) = false
            override fun onActionItemClicked(m: android.view.ActionMode, i: android.view.MenuItem) = false
            override fun onDestroyActionMode(m: android.view.ActionMode) { gone++ }
        }
        fun seen(m: android.view.ActionMode) = (0 until m.menu.size()).map { m.menu.getItem(it) }.filter { it.isVisible }.map { it.title.toString() }
        val plain = page.startActionMode(own, android.view.ActionMode.TYPE_FLOATING)!!; idle()
        check(seen(plain) == listOf("Translate", "Copy")) { seen(plain) }
        plain.finish(); idle(); check(gone == 1)
        quiet = true
        val hidden = page.startActionMode(own, android.view.ActionMode.TYPE_FLOATING)!!; idle()
        check(seen(hidden).isEmpty()); page.closeTextMenu(); check(gone == 2)
        val later = page.startActionMode(own, android.view.ActionMode.TYPE_FLOATING)!!; page.showTextMenu(); idle()
        check(seen(later) == listOf("Translate", "Copy")); later.finish(); idle(); check(gone == 3) { gone }
    }

    /** One press and release of a mouse button. */
    private fun click(button: Int, x: Float, y: Float) {
        val now = android.os.SystemClock.uptimeMillis()
        val p = android.view.MotionEvent.PointerProperties().apply { id = 0; toolType = android.view.MotionEvent.TOOL_TYPE_MOUSE }
        val c = android.view.MotionEvent.PointerCoords().apply { this.x = x; this.y = y; pressure = 1f; size = 1f }
        for ((what, held) in listOf(android.view.MotionEvent.ACTION_DOWN to button, android.view.MotionEvent.ACTION_UP to 0)) {
            app.activity.window.decorView.dispatchTouchEvent(android.view.MotionEvent.obtain(now, now + 40, what, 1, arrayOf(p), arrayOf(c), 0, held, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_MOUSE, 0)); idle(100)
        }
        idle(600)
    }

    /** A right click on a bookmark only opens its menu, and one beside a page's menu goes to the page. */
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi")
    fun rightClicks() {
        start(false); play(); media("tab", null)
        app.library.toggleBookmark("Bee", "https://b.test/"); idle(1500)
        val tab = app.model.focusedTab; val before = tab.url
        shot("bookmark-bar")
        click(android.view.MotionEvent.BUTTON_SECONDARY, 40f, 120f)
        check(tab.url == before) { "opened ${tab.url}" }; check(app.ui.overlays.size == 1) { app.ui.overlays.size }
        val card = app.ui.overlays.single().card
        check(!card.isEmpty && app.ui.covers(card.center.x, card.center.y, true) && app.ui.covers(1000f, 600f, false) && !app.ui.covers(1000f, 600f, true))
        app.ui.closeAll(); idle()
        app.showPageMenu("https://c.test/", null, tab, app.model.focusedPane, at = androidx.compose.ui.geometry.Offset(300f, 300f), mouse = true); idle()
        app.showPageMenu("https://d.test/", null, tab, app.model.focusedPane, at = androidx.compose.ui.geometry.Offset(700f, 400f), mouse = true); idle()
        check(app.ui.overlays.size == 1 && app.ui.overlays.single().card.left == 700f) { app.ui.overlays.map { it.card } }
        app.ui.closeAll(); idle(); check(!app.ui.covers(1000f, 600f, false))
        click(android.view.MotionEvent.BUTTON_PRIMARY, 40f, 120f); check(tab.url == "https://b.test/") { tab.url }
    }

    /** Widgets like a tab, with colours and pictures that run from line to line and to the screen's edge. */
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi")
    fun blended() {
        start(false); play()
        val kinds = com.zr.securify.data.ToolWidgetKinds
        val clock = kinds.make("clock", "bar"); val battery = kinds.make("battery", "bar")
        val media = make("bar").with("barButtons", true).with("cover", "frame")
        val sets = listOf(
            listOf(clock, media), listOf(clock.withColor("cBack", 0xFF2C1534.toInt()), battery, kinds.make("timer", "bar").withColor("cBack", 0xFFFFE9B8.toInt())),
            listOf(media, clock.withColor("cBack", 0xFF10352F.toInt())),
            listOf(clock.withColor("cBack", 0xFF2B4C9B.toInt()), battery.withColor("cBack", 0xFFB3476B.toInt()), kinds.make("timer", "bar").withColor("cBack", 0xFFFFC46B.toInt())),
        )
        for (mode in 1..2) for ((i, some) in sets.withIndex()) { app.settings.update { themeMode = mode; barWidgetLook = "tab" }; app.saveToolWidgets(some.mapIndexed { n, w -> w.copy(id = "$i$n") }); shot("blend-$mode$i", 1500); if (i < 2) { app.settings.update { barWidgetLines = true }; shot("blend-lines$mode$i", 800); app.settings.update { barWidgetLines = false } } }
        // A slideshow blends too, and keeps its size and its hold menu.
        val pic = java.io.File(app.activity.filesDir, "demo.png").also { f -> f.outputStream().use { frame().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
        val slides = kinds.make("media", "bar").with("slides", SlideConfig(src = listOf(pic.path)).toJson())
        app.saveToolWidgets(listOf(clock.withColor("cBack", 0xFF2B4C9B.toInt()), slides, battery.withColor("cBack", 0xFFB3476B.toInt())).mapIndexed { n, w -> w.copy(id = "m$n") }); shot("blend-loading", 300); repeat(5) { Thread.sleep(300); idle(600) }; shot("blend-slides", 1000)
        media("tab", null)
    }

    /** The menu's edit mode: zoom is its whole line of controls, shown or hidden. */
    @Test @Config(sdk = [35], qualifiers = "w1100dp-h800dp-land-mdpi")
    fun menuEdit() {
        start(false); app.model.newTab(secure = false, url = "https://a.test/"); idle()
        val pane = app.model.focusedPane
        for (mode in 1..2) {
            app.settings.update { themeMode = mode }
            app.ui.launch { app.ui.sheet<Unit> { MenuSheet(pane) } }; shot("menu-$mode-plain", 1500); app.ui.closeAll(); idle(800)
            app.ui.launch { app.ui.sheet<Unit> { MenuSheet(pane, startEditing = true) } }; shot("menu-$mode-edit", 1500)
            fun tap(name: String) { rule.onNode(androidx.compose.ui.test.hasContentDescription(name)).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); idle(900) }
            tap("Hide zoom"); check("zoom" in app.settings.menuHiddenOf(false)); shot("menu-$mode-hidden")
            tap("Show zoom"); check("zoom" !in app.settings.menuHiddenOf(false)); app.ui.closeAll(); idle(800)
        }
        app.settings.setMenuHidden(true, app.settings.menuHiddenOf(true) + "zoom")
        app.ui.launch { app.ui.sheet<Unit> { MenuSheet(pane, startEditing = true, floating = true) } }; shot("menu-floating-hidden", 1500)
    }

    private fun offlineTour(name: String) {
        val O = com.zr.securify.net.Online.State.OFF; val on = com.zr.securify.net.Online.State.ON
        fun net(s: com.zr.securify.net.Online.State) = com.zr.securify.net.Online.set(s)
        start(false); net(on)
        app.saveToolWidgets(listOf(com.zr.securify.data.ToolWidgetKinds.make("ip", "bar"), com.zr.securify.data.ToolWidgetKinds.make("clock", "bar")))
        app.settings.update { themeMode = 1 }; idle()
        net(O); idle(2600); shot("$name-home")
        net(on); idle(900); shot("$name-home-back"); idle(6000); shot("$name-home-after")
        val t = app.model.newTab(secure = false, url = "https://news.test/today"); idle()
        fun fail(kind: com.zr.securify.net.PageProblem.Kind, code: String = "") {
            app.host.emit(t.id, "failed", mapOf("problem" to com.zr.securify.net.PageProblem(kind, "https://news.test/today", code)))
        }
        net(O); idle(2600); shot("$name-notice"); idle(6000)
        for (mode in 1..2) {
            app.settings.update { themeMode = mode }; idle(1500)
            net(O); fail(com.zr.securify.net.PageProblem.Kind.OFFLINE); shot("$name-$mode-offline", 1200)
            check(t.failed != null && !t.retrying)
            if (name == "off-tab") { app.openSiteSheet(t, app.model.focusedPane); shot("$name-$mode-connection", 1500); app.ui.closeAll(); idle(800) }
        }
        // Back online: it tries again by itself, and stays covered until the page can be seen.
        net(on); idle(500); shot("$name-reconnecting", 100); idle(700); check(t.tries == 1) { "tries ${t.tries}" }; check(t.retrying); shot("$name-trying", 100)
        fail(com.zr.securify.net.PageProblem.Kind.SLOW, "ERR_TIMED_OUT"); idle(3500); check(t.tries == 2) { "tries ${t.tries}" }
        app.host.emit(t.id, "visible"); idle(900); check(t.failed == null && t.tries == 0)
        for ((k, c) in listOf("SLOW" to "ERR_TIMED_OUT", "NOT_FOUND" to "ERR_NAME_NOT_RESOLVED", "UNSAFE" to "ERR_CERT_DATE_INVALID", "BLOCKED" to "", "OTHER" to "ERR_CONNECTION_REFUSED", "TOR" to "")) {
            t.failed = null; idle(400); app.settings.update { themeMode = if (k == "UNSAFE" || k == "OTHER") 1 else 2 }
            fail(com.zr.securify.net.PageProblem.Kind.valueOf(k), c); shot("$name-$k", 1200); check(!t.retrying) { "$k retried" }
            if (name == "off-tab" && k == "SLOW") { app.openSiteSheet(t, app.model.focusedPane); shot("$name-connection-failed", 1500); app.ui.closeAll(); idle(800) }
        }
        // A problem met while online turns into the offline page when the connection goes.
        t.failed = null; fail(com.zr.securify.net.PageProblem.Kind.SLOW); idle(300); net(O); idle(500); check(t.failed?.kind == com.zr.securify.net.PageProblem.Kind.OFFLINE)
        net(on)
    }

    /** No internet: the home page's sign, the notice, the error pages, and trying again once it's back. */
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun offlineTablet() = offlineTour("off-tab")
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi") fun offlinePhone() = offlineTour("off-phone")

    /** Tabs in a window's title bar: the widgets stop before the system's buttons, and light up whole under a mouse. */
    @Test @Config(sdk = [35], qualifiers = "w1100dp-h760dp-land-mdpi")
    fun window() {
        start(false); app.model.newTab(secure = false, url = "https://a.test/"); idle()
        val kinds = com.zr.securify.data.ToolWidgetKinds
        fun widget(n: Int, kind: String, back: Int?) = kinds.make(kind, "bar").copy(id = "h$n").let { if (back == null) it else it.withColor("cBack", back) }
        app.saveToolWidgets(listOf(widget(0, "clock", 0xFFFFE3CC.toInt()), widget(1, "battery", 0xFFFFF8D6.toInt()), widget(2, "playing", null)))
        app.settings.update { captionTabs = true; themeMode = 2 }
        val type = android.view.WindowInsets.Type.captionBar()
        val bar = android.view.WindowInsets.Builder().setInsets(type, android.graphics.Insets.of(0, 42, 0, 0)).setVisible(type, true)
            .setBoundingRects(type, listOf(android.graphics.Rect(0, 0, 90, 42), android.graphics.Rect(900, 0, 1100, 42))).build()
        val decor = app.activity.window.decorView
        fun title() { decor.dispatchApplyWindowInsets(bar); idle(400) }
        title(); title(); shot("window", 800)
        fun hover(x: Float) {
            val now = android.os.SystemClock.uptimeMillis()
            val p = android.view.MotionEvent.PointerProperties().apply { id = 0; toolType = android.view.MotionEvent.TOOL_TYPE_MOUSE }
            val c = android.view.MotionEvent.PointerCoords().apply { this.x = x; y = 22f }
            for (what in listOf(android.view.MotionEvent.ACTION_HOVER_ENTER, android.view.MotionEvent.ACTION_HOVER_MOVE)) decor.dispatchGenericMotionEvent(android.view.MotionEvent.obtain(now, now, what, 1, arrayOf(p), arrayOf(c), 0, 0, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_MOUSE, 0))
            idle(600)
        }
        for ((n, x) in listOf("first" to 680f, "middle" to 805f, "last" to 880f)) { hover(x); shot("window-hover-$n", 300) }
        app.settings.update { barWidgetLines = true }; hover(805f); shot("window-hover-lines", 300)
    }

    private companion object { const val ORDER_TOP = 230f }
}

/** Translating held text: the card, the panel, picking a language and the settings page. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreensTestTranslate : ScreensBase() {
    private val around = "It rained all day. The cat ran across the wet street. Nobody saw where it went."
    private fun make(done: Boolean = true): Translation {
        val t = Translation(app, app.model.focusedTab, com.zr.securify.data.HeldText("ran", around, around.indexOf("ran")))
        fun f(n: String, v: Any?) { @Suppress("UNCHECKED_CAST") (Translation::class.java.getDeclaredField(n + "\$delegate").apply { isAccessible = true }.get(t) as androidx.compose.runtime.MutableState<Any?>).value = v }
        if (done) f("answer", com.zr.securify.data.Translated("berlari", "en", "ber-la-ri", listOf("verb" to listOf("berlari", "lari", "menjalankan", "mengalir"), "noun" to listOf("larian", "perjalanan"))))
        else f("busy", true)
        return t
    }
    private fun ready() { start(false); app.settings.update { translateTo = "ms"; translateRecent = "ms,ja" }; val t = app.model.newTab(secure = false, url = "https://a.test/"); t.title = "A test page"; idle() }
    private val at = androidx.compose.ui.geometry.Offset(180f, 300f)

    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi")
    fun card() {
        ready()
        for (mode in 1..2) { app.settings.update { themeMode = mode }; idle(1500); app.translationCard(make(), at); shot("translate-card$mode", 1500); app.ui.closeAll(); idle() }
        // Part way in and part way out, to see that it glides.
        app.translationCard(make(), at); shot("translate-opening", 300); idle(1500); app.ui.closeAll(); shot("translate-closing", 100); idle()
        app.translationCard(make(done = false), at); shot("translate-busy"); app.ui.closeAll(); idle()
    }

    /** Translating right away: the card keeps clear of the selected text and goes along with it. */
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi")
    fun follows() {
        ready(); val tab = app.model.focusedTab
        fun answer(text: String) {
            val t = HeldCard::class.java.getDeclaredField("t").apply { isAccessible = true }.get(HeldCard)
            fun f(n: String, v: Any?) { @Suppress("UNCHECKED_CAST") (Translation::class.java.getDeclaredField(n + "\$delegate").apply { isAccessible = true }.get(t) as androidx.compose.runtime.MutableState<Any?>).value = v }
            f("problem", null); f("busy", false); f("answer", com.zr.securify.data.Translated(text, "en", null)); idle(1200)
        }
        fun hold(text: String, top: Float, bottom: Float) = app.followSelection(tab, com.zr.securify.data.HeldText(text, around, around.indexOf(text)), androidx.compose.ui.geometry.Rect(60f, top, 330f, bottom))
        hold("ran", 200f, 222f); idle(1500); answer("berlari"); shot("translate-follow1")
        val o = app.ui.overlays.single(); check(o.live && app.ui.clear && o.card.top > 222f) { o.card }
        check(!app.ui.covers(200f, 100f, false) && app.ui.covers(o.card.center.x, o.card.center.y, false))
        HeldCard.moving(tab.id); idle(); check(o.ghost); shot("translate-follow-hidden")
        hold("The cat ran across the wet street", 560f, 640f); idle(1500)
        check(app.ui.overlays.single() === o && !o.ghost && o.card.bottom < 560f) { o.card }; answer("Kucing itu berlari melintasi jalan yang basah"); shot("translate-follow2")
        HeldCard.end(tab.id); idle(1000); check(app.ui.overlays.isEmpty())
        hold("ran", 200f, 222f); idle(); check(app.ui.overlays.size == 1); app.model.newTab(secure = false); idle(1000); check(app.ui.overlays.isEmpty())
    }

    @Test @Config(sdk = [35], qualifiers = "w1100dp-h1700dp-port-mdpi")
    fun panels() {
        ready()
        app.translationPanel(make()); shot("translate-panel", 1500); app.ui.closeAll(); idle()
        app.ui.launch { app.pickLanguage("Translate to", "ms") }; shot("translate-languages", 1500); app.ui.closeAll(); idle()
        app.settings.update { showHelp = true; translateBy = "libre" }
        app.ui.launch { app.ui.screen<Unit> { SettingsPageScreen(SettingsPage.TRANSLATE) { close() } } }; shot("translate-settings", 1500)
    }

    /** Descriptions are one short line each, on a phone too. */
    @Test @Config(sdk = [35], qualifiers = "w411dp-h1900dp-port-mdpi")
    fun settingsOnPhone() {
        ready(); app.settings.update { showHelp = true }
        for (p in SettingsPage.entries - SettingsPage.DIAGNOSTICS) { app.ui.launch { app.ui.screen<Unit> { SettingsPageScreen(p) { close() } } }; shot("settings-phone-${p.name.lowercase()}", 1500); app.ui.closeAll(); idle(800) }
    }
}

/** Extensions, scripts, the lock and saved pages, with made-up ones added from files. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreensTestAddons : ScreensBase() {
    private val shelf = com.zr.securify.ext.ExtShelf
    private fun picture(color: Int, round: Boolean): ByteArray {
        val b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        val p = android.graphics.Paint().apply { isAntiAlias = true; this.color = color }
        if (round) c.drawCircle(48f, 48f, 46f, p) else c.drawRoundRect(4f, 4f, 92f, 92f, 24f, 24f, p)
        p.color = -1; if (round) c.drawRect(30f, 42f, 66f, 54f, p) else c.drawCircle(48f, 48f, 18f, p)
        return java.io.ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }
    private fun ready(name: String, about: String, color: Int, more: String): com.zr.securify.ext.ExtShelf.Ready {
        val f = File.createTempFile("demo", ".zip")
        java.util.zip.ZipOutputStream(f.outputStream()).use { z ->
            fun put(n: String, b: ByteArray) { z.putNextEntry(java.util.zip.ZipEntry(n)); z.write(b); z.closeEntry() }
            put("manifest.json", """{"manifest_version":3,"name":"$name","version":"2.4.1","description":"$about","icons":{"96":"i.png"},"action":{"default_popup":"p.html"},"options_page":"o.html"$more}""".toByteArray())
            put("i.png", picture(color, color % 2 == 0)); put("p.html", "x".toByteArray()); put("o.html", "x".toByteArray())
        }
        return shelf.open(f, null, null)
    }
    private val script = "// ==UserScript==\n// @name         Tidy recipes\n// @namespace    demo\n// @version      1.3\n// @description  Hides the long story above a recipe\n// @author       Sam\n// @match        https://*.food.test/*\n// @grant        GM_getValue\n// @grant        GM_xmlhttpRequest\n// @connect      api.food.test\n// ==/UserScript==\n\n(function () {\n    'use strict';\n\n    // Straight to the ingredients\n    const story = document.querySelector('.story');\n    if (story) story.remove();\n    let size = GM_getValue('size', 18);\n    document.body.style.fontSize = size + 'px';\n})();\n"
    private fun begin(dark: Boolean) {
        start(false)
        shelf.exts.clear(); shelf.scripts.clear()
        val f = com.zr.securify.ext.ExtHost::class.java.getDeclaredField("works\$delegate"); f.isAccessible = true; f.set(app.host.ext, lazyOf(true))
        for (r in listOf(
            ready("Word helper", "Explains the word you pick", 0xFF2F6FDE.toInt(), ""","permissions":["storage","notifications"],"host_permissions":["https://words.test/*"]"""),
            ready("Night paper", "Dark pages everywhere", 0xFF7A3FF2.toInt(), ""","host_permissions":["<all_urls>"],"permissions":["tabs"]"""),
            ready("Price watch", "Tells you when a price drops", 0xFF1E9E62.toInt(), ""","permissions":["alarms","nativeMessaging"]"""),
            ready("Tab notes", "A note for every tab", 0xFFE0702A.toInt(), ""),
            ready("Colour picker", "Any colour on the page", 0xFFD33F6A.toInt(), ""),
        )) shelf.add(r)
        shelf.put(script, "https://scripts.test/tidy.user.js", JSONObject())
        app.settings.update { themeMode = if (dark) 2 else 1; showHelp = true }
        val t = app.model.newTab(secure = false, url = "https://www.food.test/soup"); t.title = "Soup"; idle(1500)
        app.host.ext.looks[shelf.exts[2].id] = com.zr.securify.ext.ExtHost.Look().apply { values["text"] = "3" }
        app.ui.dismissNotice()
        shelf.exts.forEach { it.log.clear() }; shelf.scripts.forEach { it.log.clear() }
    }
    private fun wait(name: String, ms: Long = 1500) { idle(ms); shelf.exts.forEach { it.log.clear() }; shelf.scripts.forEach { it.log.clear() }; shot(name); app.ui.closeAll(); idle(900) }
    private fun visit(n: String, dark: Boolean) {
        begin(dark)
        app.openExtensions(); wait("$n-manage")
        app.showAddon(shelf.exts[1]); wait("$n-detail")
        app.showAddon(shelf.scripts[0]); wait("$n-script")
        val r = ready("Sound booster", "Makes quiet videos louder", 0xFF0E8FA8.toInt(), ""","permissions":["cookies","tabCapture"],"host_permissions":["<all_urls>"]""")
        app.ui.launch { app.askToAdd(r) }; wait("$n-ask")
        app.editScript(shelf.scripts[0]); wait("$n-editor")
        app.showAddonMenu(if (n.startsWith("tablet")) androidx.compose.ui.geometry.Rect(700f, 60f, 740f, 100f) else null); wait("$n-menu")
        for (place in listOf("bar", "float")) {
            app.saveToolWidgets(listOf(com.zr.securify.data.ToolWidgetKinds.make("extensions", place).copy(y = 0.5f))); shot("$n-widget-$place", 1200)
        }
        app.showWidgetOptions(app.toolWidgets[0].id); wait("$n-options")
        app.model.focusedTab.url = "https://chromewebstore.google.com/detail/demo/abcdefghijklmnopabcdefghijklmnop"; shot("$n-store")
        app.openSettings(); wait("$n-settings")
        check(app.ui.overlays.isEmpty())
    }
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi") fun phoneLight() = visit("phone", false)
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun tabletDark() = visit("tablet", true)

    /** A page's popup can't draw itself here, so a stand-in is painted over it; its size and place are real. */
    private fun popup(name: String, w: Int, h: Int, beside: Boolean) {
        app.openExtPopup(shelf.exts[0], "p.html", app.model.focusedTab, androidx.compose.ui.geometry.Rect(1150f, 20f, 1180f, 50f)); idle(900); shot("$name-loading", 100)
        val p = app.addons.showing!!
        p.view.foreground = object : android.graphics.drawable.Drawable() {
            override fun draw(c: Canvas) {
                val t = android.graphics.Paint().apply { isAntiAlias = true; textSize = 22f; color = 0xFF222222.toInt() }
                c.drawColor(-1); c.drawText("simmer", 20f, 44f, t); t.textSize = 15f; t.color = 0xFF666666.toInt()
                c.drawText("To cook just below boiling", 20f, 74f, t); t.color = 0xFF2F6FDE.toInt()
                c.drawRoundRect(20f, bounds.height() - 58f, bounds.width() - 20f, bounds.height() - 18f, 12f, 12f, t); t.color = -1; c.drawText("Save word", 40f, bounds.height() - 33f, t)
            }
            override fun setAlpha(a: Int) {}
            override fun setColorFilter(f: android.graphics.ColorFilter?) {}
            @Deprecated("") override fun getOpacity() = android.graphics.PixelFormat.OPAQUE
        }
        p.width = w; p.height = h; idle(1500); shot(name)
        check(app.ui.overlays.any { it.kind == OverlayKind.SCREEN } == !beside) { "$name ${app.ui.overlays.map { it.kind }}" }
        check(!p.closed && p.view.parent != null) { "$name lost its page" }
        app.addons.shut!!(); idle(1200)
        check(p.closed && app.addons.showing == null && app.ui.overlays.isEmpty()) { "$name should be gone" }
    }
    private fun old() { val f = com.zr.securify.ext.ExtHost::class.java.getDeclaredField("works\$delegate"); f.isAccessible = true; f.set(app.host.ext, lazyOf(false)) }
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun popupsTablet() { begin(false); old(); popup("pop-beside", 340, 260, true); popup("pop-big", 700, 720, true) }
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi") fun popupsPhone() {
        begin(false); old(); popup("pop-phone", 340, 260, false)
        // Dragging the bar at the bottom: down for taller, far up to close.
        app.openExtPopup(shelf.exts[0], "p.html", app.model.focusedTab, null); idle(900); val p = app.addons.showing!!; p.width = 340; p.height = 260; idle(1500)
        fun swipe(from: Float, to: Float) {
            val t0 = android.os.SystemClock.uptimeMillis()
            fun at(a: Int, v: Float) { act.window.decorView.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, android.os.SystemClock.uptimeMillis(), a, 205f, v, 0)); idle(100) }
            at(0, from); for (i in 1..10) at(2, from + (to - from) * i / 10); at(1, to); idle(1200)
        }
        val bar = rule.onNode(androidx.compose.ui.test.hasContentDescription("Drag to resize"))
        fun mid() = bar.fetchSemanticsNode().boundsInRoot.center.y
        val was = mid(); swipe(was, was + 250f); check(mid() > was + 180f) { "taller $was ${mid()}" }; shot("pop-taller")
        val now = mid(); swipe(now, 60f); check(p.closed) { "dragged shut" }
    }

    /** What's in a panel is built once, however the ones under it come and go: built again, it plays its opening again. */
    private fun builtOnce(what: String) {
        begin(false)
        var built = 0
        app.openMenu(app.model.focusedPane); idle(1500)
        app.ui.closeAll()
        app.ui.launch { app.ui.sheet<Unit> { androidx.compose.runtime.remember { built++ }; androidx.compose.material3.Text("Second") } }
        idle(2500)
        println("BUILT $what $built times, open: ${app.ui.overlays.size}")
        check(app.ui.overlays.size == 1) { "the menu should be gone" }
        check(built == 1) { "$what: the panel was built $built times" }
    }
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi") fun builtOncePhone() = builtOnce("phone")
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun builtOnceTablet() = builtOnce("tablet")

    /** The whole screen with its sheets, which are windows of their own. */
    private fun sheetShot(name: String) {
        val b = Bitmap.createBitmap(act.window.decorView.width, act.window.decorView.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val shades = android.view.inspector.WindowInspector.getGlobalWindowViews()
        for (v in shades) v.draw(c)
        File(System.getProperty("shots"), "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }

    /** From the menu, Extensions comes up from the bottom like the other panels. */
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi") fun extensionsFromMenu() {
        begin(false)
        app.openMenu(app.model.focusedPane); idle(1500); app.ui.closeAll(); app.showAddonMenu(null, menu = true); idle(1500)
        check(app.ui.overlays.size == 1 && app.ui.overlays[0].kind == com.zr.securify.ui.OverlayKind.SHEET)
        sheetShot("extensions-phone-menu")
    }

    private fun demoPage(w: Int, h: Int, name: String, colour: Int): Bitmap {
        val b = Bitmap.createBitmap(w / 2, h / 2, Bitmap.Config.RGB_565); val c = Canvas(b); c.drawColor(-1); val r = w / 2f
        val p = android.graphics.Paint().apply { isAntiAlias = true; color = colour }; c.drawRect(0f, 0f, r, 60f, p)
        p.color = 0xFF222222.toInt(); p.textSize = 16f; c.drawText(name, 12f, 90f, p); p.color = 0xFFDDDDDD.toInt(); for (i in 0..5) c.drawRect(12f, 110f + i * 40, r - 12, 138f + i * 40, p)
        return b
    }
    /**
     * A back swipe moves the page aside over the earlier one, and letting go carries on from there: at no
     * moment does the page come back, and what showed behind it stays until the earlier page is there.
     */
    private fun backSwipe(name: String, dark: Boolean) {
        begin(dark); val m = app.model; val back = act.onBackPressedDispatcher; val peek = app.backPeek
        val clock = androidx.compose.runtime.BroadcastFrameClock(); val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main.immediate + clock); var ms = 0L
        fun event(p: Float) = androidx.activity.BackEventCompat(10f + p * 300, 400f, p, androidx.activity.BackEventCompat.EDGE_LEFT)
        fun frames(n: Int, each: (Int) -> Unit = {}) { for (i in 0 until n) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); ms += 16; clock.sendFrame(ms * 1_000_000); rule.mainClock.advanceTimeBy(16); each(i) } }
        fun swipe(pic: String? = null) { back.dispatchOnBackStarted(event(0f)); frames(2); for (i in 1..6) { back.dispatchOnBackProgressed(event(i * 0.08f)); frames(1) }; pic?.let { shot("back-$name-$it", 0) } }
        val t = m.newTab(secure = false, url = "https://www.food.test/"); idle(3000); t.arriving = false
        val box = checkNotNull(peek.spots[m.focusedPane]) { "no place for the page" }
        val earlier = demoPage(box.width.toInt(), box.height.toInt(), "All recipes", 0xFF2F6FDE.toInt())
        fun ready() { t.canBack = true; t.homeIndex = null; t.historyIndex = 1; t.showHome = false; idle(300) }
        // Changing one's mind puts the page back.
        ready(); swipe("swipe-plain"); check(peek.pane != null && kotlin.math.abs(peek.away - 0.48f * 0.85f) < 0.01f) { "${peek.away}" }
        back.dispatchOnBackCancelled(); var before = peek.away; frames(40) { check(peek.away <= before + 0.001f); before = peek.away }; check(peek.pane == null && t.backTo == null)
        for (withPicture in listOf(true, false)) for (slides in listOf(true, false)) {
            ready()
            // The simulator has no history to go back in, so the swipe's parts are put together here.
            peek.begin(m.focusedPane, "All recipes" to "https://www.food.test/", if (withPicture) earlier.asImageBitmap() else null, null)
            for (i in 1..6) { peek.follow(i * 0.08f, true); frames(1) }
            val at = "${if (withPicture) "picture" else "icon"}${if (slides) "" else "-late"}"; if (slides) shot("back-$name-$at-0", 0)
            var went = -1; var now = 0; val gone = kotlinx.coroutines.CompletableDeferred<androidx.compose.ui.graphics.ImageBitmap?>(if (slides) demoPage(box.width.toInt(), box.height.toInt(), "Tomato soup", 0xFFD9552B.toInt()).asImageBitmap() else null)
            run { peek.leave(scope, gone) { went = now; t.backShot = if (withPicture) earlier.asImageBitmap() else null; t.backTo = "All recipes" to "https://www.food.test/" } }
            before = peek.away
            frames(40) { i -> now = i; if (peek.pane != null) { check(peek.away >= before - 0.001f) { "the page came back in frame $i" }; before = peek.away } else check(t.backTo != null) { "bare in frame $i" }; if (slides && i in listOf(4, 9)) shot("back-$name-$at-$i", 0) }
            check(if (slides) went in 0..2 else went > 8) { "stepped back in frame $went" }; check(peek.pane == null && peek.away == 0f && peek.leaving == null)
            if (slides) shot("back-$name-$at-cover", 0)
            t.backTo = null; idle(900); check(t.backShot == null) { "the picture should be gone" }
        }
        // Two swipes right after each other: the first still counts.
        var steps = 0; repeat(2) { peek.begin(m.focusedPane, "a" to "https://a.test/", null, null); peek.follow(0.3f, true); peek.leave(scope, null) { steps++ }; frames(2) }; frames(40); check(steps == 2) { "$steps steps" }
        // To the home page: it's there in full once the page is off.
        t.homeIndex = 1; t.historyIndex = 1; swipe("home-0"); back.onBackPressed(); frames(5); shot("back-$name-home-5", 0); frames(16); check(t.showHome && peek.pane == null); shot("back-$name-home-landed", 0); idle(900)
        // To the tab a link came from.
        t.showHome = false; t.homeIndex = null; idle(500)
        val child = m.newTab(secure = false, url = "https://shop.test/item", opener = t.id); idle(1500); child.arriving = false; child.homeIndex = null; child.canBack = false; idle(300); check(m.backKind(child) == "opener") { m.backKind(child) }
        swipe("opener-0"); back.onBackPressed(); frames(60); check(m.focusedTab.id == t.id && m.tabById(child.id) == null && peek.pane == null); idle(1500); check(t.backTo == null); shot("back-$name-opener-landed", 0)
    }
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi") fun backSwipePhone() = backSwipe("phone", false)
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun backSwipeTablet() = backSwipe("tablet", true)

    /** Two quick taps on a line in the menu open its screen once. */
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun doubleTap() {
        begin(false)
        for (gap in listOf(0L, 100L)) for (floating in listOf(true, false)) for (line in listOf("Settings", "Extensions", "Downloads")) {
            app.settings.update { floatingMenu = floating }
            app.openMenu(app.model.focusedPane, androidx.compose.ui.geometry.Offset(1200f, 80f)); idle(1500)
            val all = rule.onAllNodes(androidx.compose.ui.test.hasText(line))
            if (all.fetchSemanticsNodes().isEmpty()) { println("DOUBLE no $line"); app.ui.closeAll(); idle(1200); continue }
            // By hand: the ready-made way waits for ever on this test's clock.
            var up = all.fetchSemanticsNodes().first().parent
            while (up != null && androidx.compose.ui.semantics.SemanticsActions.ScrollBy !in up.config) up = up.parent
            up?.let { l -> val by = all.fetchSemanticsNodes().first().positionInRoot.y - l.boundsInRoot.center.y; rule.runOnUiThread { l.config[androidx.compose.ui.semantics.SemanticsActions.ScrollBy].action?.invoke(0f, by) } }
            idle(1500)
            val n = all.fetchSemanticsNodes().first()
            val at = n.boundsInWindow.center
            repeat(2) {
                val t = android.os.SystemClock.uptimeMillis()
                for (a in 0..1) act.dispatchTouchEvent(android.view.MotionEvent.obtain(t, android.os.SystemClock.uptimeMillis(), a, at.x, at.y, 0))
                if (it == 0 && gap > 0) idle(gap)
            }
            idle(1500)
            check(app.ui.overlays.size == 1) { "at $at $line ($gap $floating) opened ${app.ui.overlays.size} times" }
            println("DOUBLE $line once, $gap $floating"); app.ui.closeAll(); idle(1200)
        }
    }

    /** Scripts from the web can be very long, in lines and in one line. */
    private fun long(name: String, body: String) {
        val s = shelf.put(script.replace("Tidy recipes", name) + body, "https://scripts.test/$name.user.js", JSONObject())
        val from = System.nanoTime(); app.editScript(s); shot("editor-$name", 2500)
        println("EDITOR $name ${(System.nanoTime() - from) / 1_000_000} ms"); app.ui.closeAll(); idle(900)
        app.showAddon(s); idle(900); app.ui.closeAll(); idle(900)
    }
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-xhdpi") fun longLines() { begin(true); long("lines", (1..9000).joinToString("\n") { "    const value$it = document.querySelector('.row-$it'); // number $it" }) }
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-xhdpi") fun oneLine() { begin(true); long("squeezed", "var a=" + "function(x){return x+1},".repeat(12000)) }

    private fun codeBox(): CodeBox {
        fun find(v: android.view.View): CodeBox? = v as? CodeBox ?: (v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it)) } }
        return find(act.window.decorView)!!
    }

    /** Scrolling a long script: every word in sight has its colour, each step is quick, and a flick keeps going. */
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-xxhdpi") fun editorScrolls() {
        begin(false)
        app.editScript(shelf.put(script + (1..9000).joinToString("\n") { "    const value$it = document.querySelector('.row-$it'); // number $it" }, "https://scripts.test/scroll.user.js", JSONObject())); idle(2500)
        val b = codeBox()
        val took = LongArray(400) { val t = System.nanoTime(); b.scrollBy(0, 60); System.nanoTime() - t }.drop(100).sorted()
        println("SCROLL half ${took[took.size / 2] / 1000} us, worst ${took.last() / 1000} us, mean ${took.average().toLong() / 1000} us")
        check(b.text.getSpans(0, b.length(), android.text.style.ForegroundColorSpan::class.java).isEmpty()) { "colours belong in the drawing" }
        check(took[took.size / 2] < 1_000_000) { "a step takes too long" }
        fun finger(vararg at: Pair<Float, Float>) {
            val t = android.os.SystemClock.uptimeMillis()
            at.forEachIndexed { i, (x, y) -> b.dispatchTouchEvent(android.view.MotionEvent.obtain(t, android.os.SystemClock.uptimeMillis(), if (i == 0) 0 else if (i == at.lastIndex) 1 else 2, x, y, 0)); tick(16) }
        }
        val cursor = b.selectionStart; val from = b.scrollY
        finger(300f to 1500f, 300f to 1400f, 300f to 1250f, 300f to 1100f, 300f to 950f, 300f to 950f); val lifted = b.scrollY
        repeat(120) { tick(16); b.computeScroll() }
        println("SCROLL finger moved ${lifted - from}, then went on ${b.scrollY - lifted}")
        check(lifted - from in 300..560 && b.scrollY - lifted > 300) { "no momentum" }
        check(b.selectionStart == cursor) { "scrolling moved the cursor" }
        finger(900f to 700f, 700f to 700f, 400f to 700f, 400f to 700f); repeat(60) { tick(16); b.computeScroll() }
        check(b.scrollX > 200) { "doesn't go sideways" }
        // It stops at the end, and a tap still puts the cursor somewhere.
        b.scrollTo(0, b.layout.height); finger(300f to 1500f, 300f to 900f, 300f to 300f); repeat(60) { tick(16); b.computeScroll() }
        check(b.scrollY <= b.layout.height - b.height + b.paddingTop + b.paddingBottom) { "went past the end" }
        finger(500f to 700f, 500f to 700f); idle(600); check(b.selectionStart != cursor) { "a tap should place the cursor" }
        shot("editor-scrolled")
    }

    /**
     * What a flick through a long script costs on the thread that has to make each frame: scrolling and
     * drawing together, into the same kind of canvas a phone uses. Also how often it draws with nothing going on.
     */
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-night-xhdpi") fun editorDraws() {
        begin(false)
        app.editScript(shelf.put(script + (1..9000).joinToString("\n") { "    const value$it = document.querySelector('.row-$it'); // number $it" }, "https://scripts.test/draw.user.js", JSONObject())); idle(2500)
        val b = codeBox(); val node = android.graphics.RenderNode("frame").apply { setPosition(0, 0, b.width, b.height) }
        fun frame(by: Int): Long { val t = System.nanoTime(); b.scrollBy(0, by); val c = node.beginRecording(); check(c.isHardwareAccelerated); c.translate(-b.scrollX.toFloat(), -b.scrollY.toFloat()); b.draw(c); node.endRecording(); return System.nanoTime() - t }
        repeat(150) { frame(40) }
        for (by in listOf(12, 60, 240)) { val took = LongArray(400) { frame(by) }.sorted(); println("DRAW by $by px: half ${took[200] / 1000} us, 95% ${took[380] / 1000} us, worst ${took.last() / 1000} us, mean ${took.average().toLong() / 1000} us") }
        val still = LongArray(200) { frame(0) }.sorted(); println("DRAW still: half ${still[100] / 1000} us")
        var n = 0; val seen = android.view.ViewTreeObserver.OnDrawListener { n++ }; act.window.decorView.viewTreeObserver.addOnDrawListener(seen)
        repeat(300) { tick(16) }; println("DRAW with nothing going on: $n redraws in 5 s")
        act.window.decorView.viewTreeObserver.removeOnDrawListener(seen)
    }

    /** Time in small steps, to see an animation on its way. */
    private fun tick(ms: Long) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms)); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(ms) }
    private fun film(name: String, frames: Int, step: Int) { for (i in 0 until frames) { repeat(step) { tick(16) }; shot("$name$i", 0) } }

    /** Edit puts the panel away, so the editor isn't behind it. */
    private fun editCloses() {
        begin(false); app.showAddon(shelf.scripts[0]); idle(1500)
        rule.runOnUiThread { rule.onNode(androidx.compose.ui.test.hasText("Edit") and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!.invoke() }
        idle(1500)
        check(app.ui.overlays.map { it.kind } == listOf(com.zr.securify.ui.OverlayKind.SCREEN)) { "still open: ${app.ui.overlays.map { it.kind }}" }
        check(codeBox().isFocused) { "the cursor isn't in the code" }
    }
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi") fun editClosesPhone() = editCloses()
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun editClosesTablet() = editCloses()

    /** The address page grows out of the field that was tapped, and goes back into it. */
    private fun grows(name: String) {
        begin(false); val page = app.model.focusedTab
        app.openOmnibox(page); film("$name-open", 5, 4); idle(500); shot("$name-there")
        app.ui.closeAll(); film("$name-shut", 4, 4); idle(500); check(app.ui.overlays.isEmpty()) { "the address page should be gone" }
        shot("$name-back")
        app.model.newTab(secure = false); idle(1500)
        rule.runOnUiThread { rule.onAllNodes(androidx.compose.ui.test.hasText("Search or type a web address") and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNodes().last().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!.invoke() }
        film("$name-home", 7, 2); idle(500); shot("$name-home-there"); check(app.ui.overlays.size == 1); app.ui.closeAll(); idle(700); check(app.ui.overlays.isEmpty())
    }
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi") fun lookAddressPhone() = grows("address-phone")
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun lookAddressTablet() = grows("address-tablet")

    /** The power widget in its forms, with a battery that goes up and down. */
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-night-mdpi") fun lookPower() {
        begin(false)
        val kinds = com.zr.securify.data.ToolWidgetKinds
        fun give(ma: Int, plugged: Int) {
            shadowOf(act.getSystemService(android.os.BatteryManager::class.java)).setLongProperty(android.os.BatteryManager.BATTERY_PROPERTY_CURRENT_NOW, ma * 1000L)
            @Suppress("DEPRECATION") act.applicationContext.sendStickyBroadcast(android.content.Intent(android.content.Intent.ACTION_BATTERY_CHANGED).putExtra("level", 57).putExtra("scale", 100).putExtra("voltage", 3910).putExtra("temperature", 312).putExtra("plugged", plugged))
        }
        give(-620, 0)
        val p = kinds.make("power", "float").with("every", "1")
        app.saveToolWidgets(listOf(
            p.copy(id = "pb", place = "bar"), p.copy(id = "p1", x = 0.1f, y = 0.55f), p.copy(id = "p2", x = 0.4f, y = 0.55f).with("unit", "watts").with("style", "bars").with("volts", true).with("heat", true),
            p.copy(id = "p3", x = 0.7f, y = 0.55f).with("style", "line").withColor("cBack", 0xFF16281D.toInt()).withColor("cAccent", 0xFF8FE3A2.toInt()),
        ))
        for (i in 0 until 34) { give(-(620 + (260 * kotlin.math.sin(i / 2.5)).toInt()), 0); Thread.sleep(8); idle(1000) }
        shot("power-using"); give(1500, 1); Thread.sleep(20); idle(1000); Thread.sleep(20); idle(1100); shot("power-charging")
        app.showWidgetOptions("p1"); shot("power-options", 1500)
    }

    /** What the address page finds while typing: side by side on a tablet, or one list with either part first. */
    private fun searching(name: String) {
        begin(false)
        for ((t, u) in listOf("Tea shops nearby" to "https://maps.test/tea", "Teak furniture care" to "https://wood.test/teak", "Team calendar" to "https://calendar.test/team", "Iced tea recipes" to "https://food.test/iced-tea", "x" to "https://duckduckgo.com/?q=tea+with+milk", "x" to "https://duckduckgo.com/?q=teapot", "x" to "https://duckduckgo.com/?q=teal+paint")) app.library.addHistory(t, u)
        app.library.toggleBookmark("Teahouse", "https://teahouse.test/")
        val page = app.model.focusedTab
        for (first in listOf("search", "mine")) {
            app.settings.update { suggestFirst = first }
            app.openOmnibox(page); idle(900)
            rule.runOnUiThread { rule.onNode(androidx.compose.ui.test.hasSetTextAction()).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.SetText].action!!.invoke(androidx.compose.ui.text.AnnotatedString("tea")) }
            idle(1200); shot("$name-$first"); app.ui.closeAll(); idle(700)
        }
    }
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi") fun lookSearchingPhone() = searching("searching-phone")
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-night-mdpi") fun lookSearchingTablet() = searching("searching-tablet")

    /** The connection card keeps its height when the answer comes. */
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun connection() {
        begin(false)
        var info by androidx.compose.runtime.mutableStateOf<Map<*, *>?>(null); var high = 0; val seen = ArrayList<Int>()
        app.ui.launch { app.ui.sheet<Unit>(fromLeft = true) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.onSizeChanged { high = it.height; seen += high }) {
            com.zr.securify.ui.RouteCard(info, info == null, false, true, {}, "direct", false, 0, "Google", false, true, true, "food.test", null)
        } } }
        idle(1200); shot("connection-wait"); val before = high; seen.clear()
        info = mapOf("you" to mapOf("ip" to "203.0.113.7", "city" to "Petaling", "country" to "Malaysia", "code" to "MY", "isp" to "Example Mobile"), "site" to mapOf("ip" to "198.51.100.20", "city" to "Singapore", "country" to "Singapore", "code" to "SG", "isp" to "Example Hosting"))
        film("connection-in", 3, 5); idle(600); shot("connection-there")
        println("CONNECTION $before then $high, on the way $seen"); check(kotlin.math.abs(high - before) <= 4) { "jumped from $before to $high" }
    }

    /** Going into a zip, a folder in it, and back out. */
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun zip() {
        begin(false)
        val f = File(act.cacheDir, "holiday.zip")
        java.util.zip.ZipOutputStream(f.outputStream()).use { z -> for (n in listOf("photos/beach.jpg", "photos/hills.jpg", "photos/old/town.jpg", "plan.txt", "tickets.pdf")) { z.putNextEntry(java.util.zip.ZipEntry(n)); z.write(ByteArray(2000)); z.closeEntry() } }
        app.ui.launch { app.ui.sheet<Unit>(area = com.zr.securify.data.ThemeArea.DOWNLOADS) { DownloadsSheet(startArchive = Triple("z", "holiday.zip", f.path)) } }
        for (i in 0..20) { Thread.sleep(50); idle(100) }
        shot("zip-list"); fun back() = rule.runOnUiThread { act.onBackPressedDispatcher.onBackPressed() }
        rule.runOnUiThread { rule.onNode(androidx.compose.ui.test.hasText("photos") and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!.invoke() }
        film("zip-into", 3, 5); idle(600); shot("zip-folder"); back(); idle(800)
        back(); film("zip-out", 3, 5); idle(700); shot("zip-gone"); check(app.ui.overlays.size == 1) { "back should stop at the downloads" }
        back(); idle(1000); check(app.ui.overlays.isEmpty())
    }

    /** The panels that slide up on a phone are windows of their own, which a picture can't catch, so these are taken as side panels. */
    @Test @Config(sdk = [35], qualifiers = "w1000dp-h2100dp-port-mdpi")
    fun panels() {
        begin(false)
        val id = app.saved.fresh(); app.saved.file(id).writeText("x".repeat(420_000)); app.saved.add(id, "https://www.food.test/soup", "Soup for a rainy day")
        app.openSavedPages(app.model.focusedTab); wait("tall-saved")
        app.ui.launch { app.ui.screen<Unit>(area = com.zr.securify.data.ThemeArea.SETTINGS) { SettingsPageScreen(SettingsPage.SECURITY) { close() } } }; wait("tall-security")
        shelf.exts.clear(); shelf.scripts.clear(); app.showAddonMenu(androidx.compose.ui.geometry.Rect(500f, 60f, 540f, 100f)); wait("tall-empty")
    }

    /** The lock over the app, a covered secure tab, the reader and saved pages. */
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi")
    fun lockAndRead() {
        start(false); shelf.exts.clear(); shelf.scripts.clear(); app.settings.update { showHelp = true; themeMode = 1 }
        val t = app.model.newTab(secure = false, url = "https://www.food.test/soup"); t.title = "Soup"; idle()
        app.ui.launch { app.ui.screen<Unit>(area = com.zr.securify.data.ThemeArea.SETTINGS) { SettingsPageScreen(SettingsPage.SECURITY) { close() } } }; wait("lock-settings")
        app.ui.closeAll(); idle()
        val id = app.saved.fresh(); app.saved.file(id).writeText("x".repeat(420_000)); app.saved.add(id, "https://www.food.test/soup", "Soup for a rainy day")
        app.openSavedPages(t); wait("saved")
        val st = app.model.newTab(secure = true, url = "https://secret.test/"); st.title = "Private thing"
        fun lock(n: String, v: Boolean) { val f = com.zr.securify.core.AppLock::class.java.getDeclaredField(n + "\$delegate"); f.isAccessible = true; @Suppress("UNCHECKED_CAST") (f.get(com.zr.securify.core.AppLock) as androidx.compose.runtime.MutableState<Boolean>).value = v }
        app.settings.update { lockSecure = true }; lock("secure", true); shot("lock-secure", 1200)
        app.openTabs(app.model.focusedPane); wait("lock-tabs", 2500)
        // Without a screen lock on the phone there is nothing to ask for, and the app opens.
        shadowOf(act.getSystemService(android.app.KeyguardManager::class.java)).setIsDeviceSecure(true)
        app.settings.update { lockApp = true }; lock("app", true); shot("lock-app", 1200); lock("app", false); lock("secure", false)
    }
}

/** The app's mark, made by tools/icon.py: the launcher icon as Android draws it, and every screen that shows it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreensTestMark : ScreensBase() {
    private fun launcher() {
        val icon = act.getDrawable(R.mipmap.ic_launcher) as android.graphics.drawable.AdaptiveIconDrawable
        val b = Bitmap.createBitmap(1180, 640, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(0xFFEEF0F5.toInt())
        // A launcher cuts the middle 72 of 108 out of the two layers. [r] is the corner, as a share of the size.
        fun draw(x: Float, y: Float, px: Float, r: Float, vararg layers: android.graphics.drawable.Drawable) {
            c.save(); c.translate(x, y); val over = (px / 4).toInt()
            c.clipPath(android.graphics.Path().apply { addRoundRect(0f, 0f, px, px, px * r, px * r, android.graphics.Path.Direction.CW) })
            for (l in layers) { l.setBounds(-over, -over, px.toInt() + over, px.toInt() + over); l.draw(c) }
            c.restore()
        }
        for ((i, r) in listOf(0.5f, 0.3f, 0.08f).withIndex()) draw(20f + i * 300, 20f, 280f, r, icon.background, icon.foreground)
        var x = 920f
        for (px in listOf(108f, 72f, 48f)) { draw(x, 20f, px, 0.5f, icon.background, icon.foreground); draw(x, 160f, px, 0.3f, icon.background, icon.foreground); x += px + 12 }
        for ((i, p) in listOf(0xFFD7E3FF to 0xFF1B4B9B, 0xFF2B3A58 to 0xFFC9DCFF, 0xFFE6DDC8 to 0xFF5B4A1F).withIndex())
            draw(20f + i * 300, 330f, 280f, 0.5f, android.graphics.drawable.ColorDrawable(p.first.toInt()), icon.monochrome!!.mutate().apply { setTint(p.second.toInt()) })
        File(System.getProperty("shots"), "mark-launcher.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }
    private fun tour(name: String) {
        start(false); com.zr.securify.net.Online.set(com.zr.securify.net.Online.State.ON)
        for (dark in listOf(false, true)) {
            val n = "mark-$name-${if (dark) "dark" else "light"}"
            app.settings.update { themeMode = if (dark) 2 else 1 }; shot("$n-home", 1500)
            app.openSettings(); shot("$n-settings", 1500); app.ui.closeAll(); idle()
            app.ui.launch { app.ui.screen<Unit> { AboutPage { close() } } }; shot("$n-about", 1500); app.ui.closeAll(); idle()
            app.openSetupGuide(); shot("$n-welcome", 2500); app.ui.closeAll(); idle()
        }
        app.model.newTab(secure = true); shot("mark-$name-secure", 1500)
        app.openTabs(app.model.focusedPane); shot("mark-$name-tabs", 2000); app.ui.closeAll(); idle()
    }
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-xhdpi") fun phone() { tour("phone"); launcher() }
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun tablet() = tour("tablet")
}

/** Profiles: that each keeps its own things, that a backup brings all of them back, and the screens they are on. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreensTestProfiles : ScreensBase() {
    private fun marks(n: Int, of: String) = org.json.JSONArray((1..n).map { JSONObject().put("t", "$of $it").put("u", "https://$of$it.test/") }).toString()

    /** Personal, with Work and Kids beside it. */
    private fun people() {
        com.zr.securify.net.Online.set(com.zr.securify.net.Online.State.ON)
        for (i in 1..12) app.library.toggleBookmark("Site $i", "https://site$i.test/")
        Profiles.put(act, BrowserProfile("work1", "Work", ProfileList.COLORS[1], "work"))
        Profiles.put(act, BrowserProfile("kids1", "Kids", ProfileList.COLORS[4], "game"))
        Profiles.prefs(act, "work1").edit { putString("bookmarks", marks(34, "work")); putBool("onboarded", true); putInt("themeMode", 2) }
        Profiles.prefs(act, "kids1").edit { putString("bookmarks", marks(5, "kids")); putBool("onboarded", true) }
        idle()
    }

    private fun tour(name: String) {
        start(false); com.zr.securify.net.Online.set(com.zr.securify.net.Online.State.ON)
        app.openSettings(); shot("profiles-$name-alone", 1500); app.ui.closeAll(); idle()
        people()
        for (dark in listOf(false, true)) {
            val n = "profiles-$name-${if (dark) "dark" else "light"}"
            app.settings.update { themeMode = if (dark) 2 else 1 }; idle()
            app.openSettings(); shot("$n-settings", 1500); app.ui.closeAll(); idle()
            app.openProfiles(); shot("$n-page", 2500)
            app.pickProfile(); shotAll("$n-switch", 1500); app.ui.closeAll(); idle()
            app.openProfiles(); idle(1500)
            rule.onAllNodesWithContentDescription("Edit Work").onFirst().performClick(); shotAll("$n-edit", 1500); app.ui.closeAll(); idle()
            val json = BackupData.export(act).json
            app.ui.launch { app.askRestore(json, BackupData.describe(json)!!, found = false) }; shotAll("$n-restore", 1500); app.ui.closeAll(); idle()
            app.ui.launch { app.ui.screen<Unit> { SettingsPageScreen(SettingsPage.BACKUP) { close() } } }; shot("$n-backup", 1500); app.ui.closeAll(); idle()
        }
        // Signed in, with sync on and a second device.
        fun set(on: Any, what: String, type: Class<*>, v: Any?) = on.javaClass.getDeclaredMethod("set$what", type).apply { isAccessible = true }.invoke(on, v)
        set(app.google, "Account", String::class.java, "sam@example.com"); app.google.lastSync = System.currentTimeMillis()
        val devices = listOf(com.zr.securify.core.SyncDevice("a", "Sam's phone", "main", 0, true), com.zr.securify.core.SyncDevice("b", "Living room tablet", "kids1", System.currentTimeMillis() - 420_000, false))
        for (dark in listOf(false, true)) {
            val n = "profiles-$name-${if (dark) "dark" else "light"}"
            app.settings.update { themeMode = if (dark) 2 else 1 }
            app.google.changeSync(false); app.ui.launch { app.ui.screen<Unit> { SettingsPageScreen(SettingsPage.BACKUP) { close() } } }; shot("$n-sync-off", 1500)
            app.google.changeSync(true); set(app.sync, "Devices", List::class.java, devices); shot("$n-sync", 1500); app.ui.closeAll(); idle()
            app.openSettings(); shot("$n-sync-settings", 1500); app.ui.closeAll(); idle()
            app.ui.launch { app.joinSync(null) }; shotAll("$n-sync-ask", 1500); app.ui.closeAll(); idle()
            app.ui.launch { app.joinSync(listOf(BrowserProfile("main", "Sam", ProfileList.COLORS[2], "face"), BrowserProfile("x1", "Study", ProfileList.COLORS[3], "school"))) }; idle(1500)
            rule.onAllNodesWithText("Join").onFirst().performClick(); shotAll("$n-sync-own", 1500); app.ui.closeAll(); idle()
        }
        app.settings.update { showHelp = true; themeMode = 1 }
        com.zr.securify.core.Sharing.start(act, Shared.BOOKMARKS, Profiles.list.map { it.id }); com.zr.securify.core.Sharing.start(act, Shared.HISTORY, Profiles.list.map { it.id }); app.library.reload(); idle()
        app.openProfiles(); shot("profiles-$name-light-share", 2500)
        rule.onAllNodesWithText("Saved pages").onFirst().performClick(); shotAll("profiles-$name-light-share-ask", 1500); app.ui.closeAll(); idle()
        app.settings.update { showHelp = false; themeMode = 2 }
        app.openProfiles(); shot("profiles-$name-dark-share", 2500); app.ui.closeAll(); idle(); app.google.changeSync(false)
        shadowOf(act.getSystemService(android.app.KeyguardManager::class.java)).setIsDeviceSecure(true); app.settings.update { lockApp = true }
        AppLock::class.java.getDeclaredMethod("setApp", Boolean::class.java).apply { isAccessible = true }.invoke(AppLock, true)
        shotAll("profiles-$name-lock", 1500)
        AppLock::class.java.getDeclaredMethod("setApp", Boolean::class.java).apply { isAccessible = true }.invoke(AppLock, false)
    }
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-xhdpi") fun phone() = tour("phone")
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun tablet() = tour("tablet")

    private fun count(id: String) = org.json.JSONArray(Profiles.prefs(act, id).getString("bookmarks") ?: "[]").length()

    /** Sharing puts everyone's together, a backup and an older one keep that right, and stopping leaves each a copy. */
    @Test @Config(sdk = [35]) fun sharing() {
        start(false); people(); val ids = listOf("main", "work1", "kids1"); val share = com.zr.securify.core.Sharing
        fun same(want: List<Int>, why: String) = org.junit.Assert.assertEquals(why, want, ids.map(::count))
        val photo = File(Profiles.dir(act, "work1"), "shortcut_1.png").apply { writeBytes(ByteArray(700) { 5 }) }
        Profiles.prefs(act, "work1").edit { putString("shortcuts", com.zr.securify.data.SiteLink.listToJson(listOf(com.zr.securify.data.SiteLink("Desk", "https://desk.test/", 1, photo.path)))) }
        for ((id, words) in listOf("main" to "mine", "work1" to "at work")) File(Profiles.dir(act, id), "saved").apply {
            mkdirs(); File(this, "p1.mht").writeText(words)
            File(this, "index.json").writeText(com.zr.securify.data.SavedPages.write(listOf(com.zr.securify.data.SavedPage("p1", "https://$id.test/", words, 1, 4))))
        }
        app.saved.reload()
        for (w in Shared.entries) org.junit.Assert.assertTrue("$w", share.start(act, w, ids))
        app.library.reload(); app.saved.reload()
        same(listOf(51, 51, 51), "all see everyone's"); org.junit.Assert.assertEquals(51, app.library.bookmarks.size)
        org.junit.Assert.assertFalse("nothing is left behind", act.getSharedPreferences(Profiles.prefsFile("work1"), 0).contains("flutter.bookmarks")); org.junit.Assert.assertFalse(photo.exists())
        org.junit.Assert.assertEquals(setOf("mine", "at work"), app.saved.list.map { app.saved.file(it.id).readText() }.toSet())
        fun desk(id: String) = com.zr.securify.data.SiteLink.listFromJson(Profiles.prefs(act, id).getString("shortcuts")!!).first { it.title == "Desk" }.icon!!
        org.junit.Assert.assertEquals(700L, File(desk("kids1")).length())
        app.library.toggleBookmark("New", "https://new.test/"); same(listOf(52, 52, 52), "and what's added after")
        // On another tablet with a profile of its own, which gets what's shared and loses nothing.
        val made = BackupData.export(act).json
        org.junit.Assert.assertEquals(listOf(52, 52, 52), BackupData.describe(made)!!.profiles.map { it.bookmarks }); org.junit.Assert.assertEquals(52, BackupData.describe(made)!!.bookmarks)
        for (w in Shared.entries) org.junit.Assert.assertTrue(share.stop(act, w, ids))
        same(listOf(52, 52, 52), "each keeps a copy"); org.junit.Assert.assertEquals(setOf(700L), ids.map { File(desk(it)).length() }.toSet()); org.junit.Assert.assertEquals(3, ids.map(::desk).toSet().size)
        for (id in ids) org.junit.Assert.assertTrue(File(Profiles.dir(act, id), "saved/index.json").isFile)
        Profiles.prefs(act, "work1").edit { putString("bookmarks", "[]") }; same(listOf(52, 0, 52), "apart again")
        Profiles.put(act, BrowserProfile("trip1", "Trip", ProfileList.COLORS[5], "travel")); Profiles.prefs(act, "trip1").edit { putString("bookmarks", marks(3, "trip")) }
        org.junit.Assert.assertTrue(BackupData.import(act, made)); Profiles.load(act)
        org.junit.Assert.assertEquals(Shared.entries.toSet(), Profiles.shared); same(listOf(55, 55, 55), "shared again after a restore, with Trip's own"); org.junit.Assert.assertEquals(55, count("trip1"))
        org.junit.Assert.assertEquals(700L, File(desk("trip1")).length())
        // One from before there were profiles replaces what's shared.
        val old = JSONObject(made).apply { remove("profiles"); remove("open"); remove("shared"); put("version", 2) }
        org.junit.Assert.assertTrue(BackupData.import(act, old.toString())); same(listOf(52, 52, 52), "an old backup")
    }

    /** Drive, as a list in memory, and what went through it. */
    private class PretendDrive : com.zr.securify.core.SyncStore {
        class F(val name: String, var bytes: ByteArray, val made: Long, var n: Int = 0)
        val files = LinkedHashMap<String, F>(); var lists = 0; var gets = 0; val sent = ArrayList<Pair<String, Int>>(); var time = { 0L }
        private fun entry(id: String) = files.getValue(id).let { com.zr.securify.core.SyncStore.Entry(id, it.name, "$id-${it.n}", it.bytes.size.toLong(), it.made) }
        override fun list() = files.keys.map(::entry).also { lists++ }
        override fun get(id: String) = files.getValue(id).bytes.also { gets++ }
        override fun put(name: String, bytes: ByteArray, id: String?): com.zr.securify.core.SyncStore.Entry { sent += name to bytes.size; val to = id ?: "f${files.size + sent.size}"; val f = files.getOrPut(to) { F(name, bytes, time()) }; f.bytes = bytes; f.n++; return entry(to) }
        override fun delete(id: String) { files.remove(id) }
    }

    /** A second phone with its own files, in the same simulator. */
    private class Other(base: android.content.Context, private val home: File) : android.content.ContextWrapper(base) {
        override fun getApplicationContext() = this
        override fun getSharedPreferences(name: String, mode: Int) = super.getSharedPreferences("other_$name", mode)
        override fun deleteSharedPreferences(name: String) = super.deleteSharedPreferences("other_$name")
        override fun getFilesDir() = File(home, "files").apply { mkdirs() }
        override fun getNoBackupFilesDir() = File(home, "none").apply { mkdirs() }
        override fun getCacheDir() = File(home, "cache").apply { mkdirs() }
    }

    /** Two devices that change the same profiles end up the same, whoever goes first, and nothing gets lost. */
    /** How often it syncs: the choices, what the page says, and that opening the app in between leaves the connection alone. */
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi") fun howOften() {
        start(false); app.settings.update { showHelp = true }; val O = com.zr.securify.core.SyncOften.entries
        fun set(on: Any, what: String, type: Class<*>, v: Any?) = on.javaClass.getDeclaredMethod("set$what", type).apply { isAccessible = true }.invoke(on, v)
        fun <T> field(n: String): T = @Suppress("UNCHECKED_CAST") (app.sync.javaClass.getDeclaredField(n).apply { isAccessible = true }.get(app.sync) as T)
        fun has(t: String) = rule.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty()
        app.google.lastSync = System.currentTimeMillis() - 1_200_000; app.google.changeSync(true); set(app.google, "Account", String::class.java, "sam@example.com")
        app.ui.launch { app.ui.screen<Unit> { SettingsPageScreen(SettingsPage.BACKUP) { close() } } }; idle(1500); check(has("How often") && has("Right away")); shot("often-live")
        rule.onAllNodesWithText("How often").onFirst().performClick(); shotAll("often-pick", 1500); rule.onAllNodesWithText("Every hour").onFirst().performClick(); idle(1500)
        check(app.google.often.label == "Every hour") { app.google.often }; check(has("next after")) { "when it's next" }; check(has("Changes follow at the next sync")) { "the switch says so" }; shot("often-hour")
        // Looked at 20 minutes ago: opened again, and used for a while, nothing is tried. A round without a real account fails, so it would show.
        app.sync.stop(); idle(300); app.sync.start(); idle(8_000); check(field<Long>("ran") == 0L && app.sync.problem == null) { "it synced before it was due: ${app.sync.problem}" }
        app.google.changeOften(O.last()); app.google.lastSync = 0; app.sync.paced(); idle(8_000); check(field<Long>("ran") == 0L) { "by hand means by hand" }; shot("often-hand")
        // Leaving with a change writes it down and doesn't go online.
        app.settings.update { themeMode = 2 }; idle(300); app.sync.stop(); for (i in 0 until 20) { idle(100); Thread.sleep(10) }; check(field<Long>("ran") == 0L && !field<Boolean>("unnoted")) { "written down" }
        // Due again: now it tries.
        app.google.changeOften(O[1]); app.google.lastSync = System.currentTimeMillis() - 1_200_000; app.sync.start(); app.sync.paced()
        if (com.zr.securify.net.Online.now == com.zr.securify.net.Online.State.ON) { for (i in 0 until 60) { idle(200); if (field<Long>("ran") > 0L) break; Thread.sleep(20) }; check(field<Long>("ran") > 0L) { "due, but not tried" } }
        app.sync.stop(); app.google.changeSync(false)
    }

    @Test @Config(sdk = [35]) fun syncsTwoDevices() {
        start(false); people()
        val a: android.content.Context = act; val b: android.content.Context = Other(act, File(act.cacheDir, "other").apply { deleteRecursively() })
        val drive = PretendDrive(); var now = System.currentTimeMillis() - 600_000; drive.time = { now }
        fun has(id: String, key: String, on: android.content.Context) = Profiles.prefs(on, id).getString(key)
        fun <T> on(c: android.content.Context, what: () -> T): T { Profiles.load(c); return what().also { Profiles.load(a) } }
        fun round(c: android.content.Context, seen: String? = null): String = on(c) { now += 1000; kotlinx.coroutines.runBlocking { com.zr.securify.core.SyncEngine(c, drive, applied = { if (c === a) app.takeSynced(it) }, clock = { now }).round(seen) } }
        fun both() { round(a); round(b); round(a); round(b) }
        fun marks(c: android.content.Context, id: String) = on(c) { com.zr.securify.data.SiteLink.listFromJson(has(id, "bookmarks", c) ?: "[]").map { it.title } }
        fun add(c: android.content.Context, id: String, title: String) = on(c) { val l = com.zr.securify.data.SiteLink.listFromJson(has(id, "bookmarks", c) ?: "[]"); Profiles.prefs(c, id).edit { putString("bookmarks", com.zr.securify.data.SiteLink.listToJson(l + com.zr.securify.data.SiteLink(title, "https://$title.test/", 5))) } }
        fun <T> same(want: T, got: T, why: String) = org.junit.Assert.assertEquals(why, want, got)

        // One with a picture on its home page and one at a shortcut, the other nearly new.
        val back = File(a.filesDir, "home_1.jpg").apply { writeBytes(ByteArray(900) { 3 }) }
        app.settings.update { homeBackground = back.path; themeMode = 2 }
        val desk = File(Profiles.dir(a, "work1"), "shortcut_1.png").apply { writeBytes(ByteArray(700) { 5 }) }
        Profiles.prefs(a, "work1").edit { putString("shortcuts", com.zr.securify.data.SiteLink.listToJson(listOf(com.zr.securify.data.SiteLink("Desk", "https://desk.test/", 1, desk.path)))); putDouble("homeDim", 0.4) }
        app.library.clearHistory(); for (i in 1..3) app.library.addHistory("Page $i", "https://page$i.test/"); idle()
        on(b) { Profiles.prefs(b, "main").edit { putInt("themeMode", 1); putBool("lockApp", true); putString("history", com.zr.securify.data.SiteLink.listToJson(listOf(com.zr.securify.data.SiteLink("Theirs", "https://theirs.test/", 7)))) } }
        add(b, "main", "OnlyB")
        round(a); round(b)
        same(listOf("main", "work1", "kids1"), on(b) { Profiles.list.map { it.id } }, "the profiles came")
        same(marks(a, "work1"), marks(b, "work1"), "with their bookmarks"); same(34, marks(b, "work1").size, "all of them")
        same(marks(a, "main") + "OnlyB", marks(b, "main"), "its own are added after")
        same(2, on(b) { Profiles.prefs(b, "main").getInt("themeMode") }, "a new device takes over the settings"); same(true, on(b) { Profiles.prefs(b, "main").getBool("lockApp") }, "but keeps its own lock")
        same(0.4, on(b) { Profiles.prefs(b, "work1").getDouble("homeDim") }, "numbers too")
        val there = File(on(b) { has("main", "homeBackground", b)!! }); org.junit.Assert.assertTrue("$there", there.path.startsWith(b.filesDir.path) && there.length() == 900L)
        val icon = File(on(b) { com.zr.securify.data.SiteLink.listFromJson(has("work1", "shortcuts", b)!!).first().icon!! }); org.junit.Assert.assertTrue("$icon", icon.path.startsWith(b.filesDir.path) && icon.length() == 700L)
        same(4, on(b) { com.zr.securify.data.SiteLink.listFromJson(has("main", "history", b)!!).size }, "history is put together")

        // Nothing changed: one question each and nothing sent.
        both(); val quiet = round(a); val n = drive.sent.size; val g = drive.gets; val l = drive.lists
        same(quiet, round(a, quiet), "quiet"); round(b); same(n, drive.sent.size, "nothing to send"); same(g, drive.gets, "nothing to get"); same(l + 2, drive.lists, "one question")

        // Both change the same profile before either hears of it. One of them has it open.
        app.library.toggleBookmark("FromA", "https://froma.test/"); app.library.removeBookmark(app.library.bookmarks.first { it.title == "Site 3" })
        add(b, "main", "FromB"); on(b) { Profiles.prefs(b, "main").edit { putInt("themeMode", 1); putInt("textZoom", 120) } }
        now += 60_000; both()
        same(marks(a, "main"), marks(b, "main"), "the same"); org.junit.Assert.assertTrue(marks(a, "main").containsAll(listOf("FromA", "FromB")) && "Site 3" !in marks(a, "main"))
        same(marks(a, "main"), app.library.bookmarks.map { it.title }, "on the screen at once"); same(1 to 120, app.settings.themeMode to app.settings.textZoom, "settings too"); same("FromA", app.library.bookmarks.first().title, "at the top still")

        // A change made without internet is written down with its time, so a later one elsewhere wins.
        on(b) { Profiles.prefs(b, "work1").edit { putInt("themeMode", 0) }; now += 1000; com.zr.securify.core.SyncEngine(b, drive, clock = { now }).note() }
        Profiles.prefs(a, "work1").edit { putInt("themeMode", 1) }; both(); same(1, on(b) { Profiles.prefs(b, "work1").getInt("themeMode") }, "the later one")

        // Notes: two written at once are both kept, the later change to one wins, and their pictures come along.
        fun notes(c: android.content.Context, id: String) = on(c) { com.zr.securify.data.Note.listFromJson(has(id, "notes", c) ?: "[]")!! }
        fun write(c: android.content.Context, id: String, vararg n: com.zr.securify.data.Note) = on(c) { Profiles.prefs(c, id).edit { putString("notes", com.zr.securify.data.Note.listToJson(notes(c, id).filter { o -> n.none { it.id == o.id } } + n)) } }
        val shot = File(a.filesDir, "note_1.jpg").apply { writeBytes(ByteArray(800) { 9 }) }; val T = com.zr.securify.data.NoteText
        val one = com.zr.securify.data.Note("n1", "a.test", T.of("Red", com.zr.securify.data.NoteLook(bold = true, color = -999)).pictures(3, 3, listOf(com.zr.securify.data.NotePic(shot.path, 8, 5))).now, 5, 5)
        app.notes.put(one); write(b, "main", com.zr.securify.data.Note("n2", "", T.of("From B / with a slash"), 6, 6)); both()
        same(listOf("n1", "n2"), notes(b, "main").map { it.id }, "both notes"); same(notes(a, "main").map { it.body.text }, notes(b, "main").map { it.body.text }, "the same"); same(setOf("n1", "n2"), app.notes.list.map { it.id }.toSet(), "on the screen too")
        notes(b, "main").first().let { n -> same(one.body.looks.take(3), n.body.looks.take(3), "with its looks"); val f = File(n.body.pics.single().path); org.junit.Assert.assertTrue("$f", f.path.startsWith(b.filesDir.path) && f.length() == 800L) }
        write(b, "main", notes(b, "main")[1].copy(body = T.of("Later"), time = 9)); both(); same("Later", app.notes.note("n2")!!.body.text, "changed there"); val calm = drive.sent.size; both(); same(calm, drive.sent.size, "nothing more to send")
        app.notes.remove(app.notes.note("n1")!!); both(); same(listOf("n2"), notes(b, "main").map { it.id }, "gone there too"); same(emptyList<String>(), notes(b, "work1").map { it.id }, "each profile its own")

        // Cleared history stays cleared, and new pages come after it.
        app.library.clearHistory(); both(); same(0, on(b) { com.zr.securify.data.SiteLink.listFromJson(has("main", "history", b)!!).size }, "cleared")

        // Sharing goes along, both ways, and so do a new, a changed and a deleted profile.
        val share = com.zr.securify.core.Sharing; val ids = listOf("main", "work1", "kids1"); val all = ids.flatMap { marks(a, it) }.toSet()
        on(b) { share.start(b, Shared.BOOKMARKS, listOf("work1", "main", "kids1")) }; both()
        same(setOf(Shared.BOOKMARKS), Profiles.shared, "shared here too"); same(all, marks(a, "kids1").toSet(), "all of them, once"); same(marks(a, "main"), marks(b, "main"), "in one order")
        app.library.toggleBookmark("Together", "https://together.test/"); both(); org.junit.Assert.assertTrue("Together" in marks(b, "kids1"))
        share.stop(a, Shared.BOOKMARKS, ids); app.library.reload(); add(a, "work1", "Apart"); both(); same(emptySet<Shared>(), on(b) { Profiles.shared }, "apart there too"); org.junit.Assert.assertTrue("Apart" in marks(b, "work1") && "Apart" !in marks(b, "main") && "Together" in marks(b, "kids1"))
        on(b) { Profiles.put(b, BrowserProfile("trip1", "Trip", ProfileList.COLORS[5], "travel")); Profiles.put(b, BrowserProfile("work1", "Office", ProfileList.COLORS[1], "work")); Profiles.remove(b, "kids1") }; add(b, "trip1", "Beach"); both()
        same(listOf("main", "work1", "trip1"), Profiles.list.map { it.id }, "one gone, one new"); same("Office", Profiles.list[1].name, "renamed"); same(listOf("Beach"), marks(a, "trip1"), "with what it has"); org.junit.Assert.assertTrue(drive.files.values.none { "kids1" in it.name })
        // The one that's open isn't taken away under someone's hands: it comes back for all.
        Profiles.openNext(a, "trip1"); Profiles.load(a); on(b) { Profiles.remove(b, "trip1") }; both(); both(); org.junit.Assert.assertTrue(on(b) { Profiles.list.any { it.id == "trip1" } }); same(listOf("Beach"), marks(b, "trip1"), "with all it had")
        Profiles.openNext(a, "main"); Profiles.load(a)

        // The switches for saved pages and sign-ins go along too, also when the other device was the first to sync without them.
        for (id in listOf("main", "work1")) File(Profiles.dir(b, id), "saved").apply { mkdirs(); File(this, "p1.mht").writeText(id); File(this, "index.json").writeText(com.zr.securify.data.SavedPages.write(listOf(com.zr.securify.data.SavedPage("p1", "https://$id.test/", id, 1, 4)))) }
        both(); same(emptySet<Shared>(), Profiles.shared, "nobody chose yet")
        for (w in listOf(Shared.PAGES, Shared.SIGNINS)) share.start(a, w, Profiles.list.map { it.id }); round(b); both()
        same(setOf(Shared.PAGES, Shared.SIGNINS), Profiles.shared, "still on here"); same(setOf(Shared.PAGES, Shared.SIGNINS), on(b) { Profiles.shared }, "and on there")
        same(2, com.zr.securify.data.SavedPages.read(File(Profiles.sharedDir(b), "saved/index.json").readText()).size, "with the pages it had itself")
        on(b) { for (w in listOf(Shared.PAGES, Shared.SIGNINS)) share.stop(b, w, Profiles.list.map { it.id }) }; both(); same(emptySet<Shared>(), Profiles.shared, "off here too"); same(emptySet<Shared>(), on(b) { Profiles.shared }, "off there")
        org.junit.Assert.assertTrue(com.zr.securify.core.SyncEngine.devices(a).all { now - it.seen < com.zr.securify.core.SyncEngine.SEEN + 60_000 })

        // Two that start at the same moment make two of everything. The next round makes it one.
        for ((id, f) in drive.files.toList()) drive.files["x$id"] = PretendDrive.F(f.name, f.bytes, f.made + 1); add(b, "main", "Late"); both()
        same(drive.files.size, drive.files.values.map { it.name }.toSet().size, "one of each"); same(marks(a, "main"), marks(b, "main"), "and the same"); org.junit.Assert.assertTrue("Late" in marks(a, "main"))
        // Someone emptied the folder: it's filled again and nobody loses anything.
        val before = marks(b, "main"); drive.files.clear(); both(); same(before, marks(b, "main"), "still there"); org.junit.Assert.assertTrue(drive.files.isNotEmpty())
        same(2, com.zr.securify.core.SyncEngine.devices(a).size, "both take part")

        // What a full one weighs.
        for (i in 1..500) app.library.addHistory("A page with a title of ordinary length, number $i", "https://www.example$i.com/articles/2026/a-story-about-something-$i"); idle()
        drive.sent.clear(); val t0 = System.nanoTime(); val s = round(a); val full = (System.nanoTime() - t0) / 1_000_000; val t1 = System.nanoTime(); round(a, s); val idle = (System.nanoTime() - t1) / 1_000
        File(System.getProperty("shots"), "profiles-sync.txt").writeText("sent ${drive.sent}\nfiles ${drive.files.values.map { it.name to it.bytes.size }}\nfull round $full ms, quiet round $idle us\n")

        // A first profile that's someone else's becomes one of its own, with all it had.
        val had = marks(b, "main"); on(b) { val p = Profiles.splitFirst(b); same(had, com.zr.securify.data.SiteLink.listFromJson(has(p.id, "bookmarks", b)!!).map { it.title }, "moved"); same(null, has("main", "bookmarks", b), "empty now"); val f = File(has(p.id, "homeBackground", b)!!); org.junit.Assert.assertTrue("$f", f.length() == 900L && p.id in f.path) }
    }

    @Test @Config(sdk = [35]) fun backupBringsAllBack() {
        start(false); people()
        app.settings.update { themeMode = 1 }; idle()
        val art = File(Profiles.dir(act, "work1"), "home.png").apply { writeBytes(ByteArray(900) { 7 }) }
        Profiles.prefs(act, "work1").edit { putString("homeBackground", art.path) }
        org.junit.Assert.assertNotEquals(act.filesDir, art.parentFile)
        val pic = File(Profiles.dir(act, "work1"), "note_1.jpg").apply { writeBytes(ByteArray(500) { 4 }) }; val written = com.zr.securify.data.Note("n1", "a.test", com.zr.securify.data.NoteText.of("Hi", com.zr.securify.data.NoteLook(italic = true)).pictures(2, 2, listOf(com.zr.securify.data.NotePic(pic.path, 8, 5))).now, 5, 5)
        Profiles.prefs(act, "work1").edit { putString("notes", com.zr.securify.data.Note.listToJson(listOf(written))) }
        val made = BackupData.export(act); org.junit.Assert.assertEquals(0, made.leftOut)
        val info = BackupData.describe(made.json)!!
        org.junit.Assert.assertEquals(listOf("Personal" to 12, "Work" to 34, "Kids" to 5), info.profiles.map { it.profile.name to it.bookmarks })
        // As on another tablet: Work gone, another profile there already, the first one's bookmarks different.
        org.junit.Assert.assertTrue(Profiles.remove(act, "work1")); org.junit.Assert.assertFalse(art.exists())
        org.junit.Assert.assertFalse(Profiles.remove(act, "main"))
        Profiles.put(act, BrowserProfile("trip1", "Trip", ProfileList.COLORS[5], "travel"))
        Profiles.prefs(act, "main").edit { putString("bookmarks", "[]") }
        org.junit.Assert.assertTrue(BackupData.import(act, made.json, "kids1"))
        Profiles.load(act)
        org.junit.Assert.assertEquals(listOf("Personal", "Work", "Kids", "Trip"), Profiles.list.map { it.name })
        org.junit.Assert.assertEquals("kids1", Profiles.openId)
        org.junit.Assert.assertEquals(listOf(12, 34, 5), listOf("main", "work1", "kids1").map(::count))
        org.junit.Assert.assertEquals(2, Profiles.prefs(act, "work1").getInt("themeMode")); org.junit.Assert.assertEquals(1, Profiles.prefs(act, "main").getInt("themeMode"))
        org.junit.Assert.assertEquals(900L, File(Profiles.prefs(act, "work1").getString("homeBackground")!!).length())
        org.junit.Assert.assertTrue(info.summary(), "1 note," in info.summary()); org.junit.Assert.assertEquals(listOf(written), com.zr.securify.data.Note.listFromJson(Profiles.prefs(act, "work1").getString("notes"))); org.junit.Assert.assertEquals(500L, pic.length())
        // One from before there were profiles goes into the open one alone.
        val old = JSONObject(made.json).apply { remove("profiles"); remove("open"); put("version", 2) }.toString()
        org.junit.Assert.assertTrue(BackupData.describe(old)!!.profiles.isEmpty())
        org.junit.Assert.assertTrue(BackupData.import(act, old))
        org.junit.Assert.assertEquals(listOf(12, 34, 12), listOf("main", "work1", "kids1").map(::count))
        org.junit.Assert.assertFalse(BackupData.import(act, "{}"))
        // The next start reads the open profile's files.
        act = Robolectric.buildActivity(MainActivity::class.java).setup().get(); idle(1500)
        org.junit.Assert.assertEquals(12, app.library.bookmarks.size)
        app.library.toggleBookmark("Only here", "https://only.test/"); app.prefs.flush(); idle()
        org.junit.Assert.assertEquals(listOf(12, 13), listOf("main", "kids1").map(::count))
    }
}

/** The pictures in README.md, on made-up pages. tools/readme/make.sh draws the pages, runs this and puts the results together. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreensTestReadme : ScreensBase() {
    private val pages = File(System.getProperty("shots")).resolve("../pages")
    private var size = "phone"
    private fun picture(name: String): Bitmap = android.graphics.BitmapFactory.decodeFile(pages.resolve("$name.png").path)

    /** No WebView here, so a picture of a page stands where the page would be. */
    private fun open(name: String, title: String, secure: Boolean = false): com.zr.securify.browser.BrowserTab {
        val t = app.model.newTab(secure = secure, url = "https://$name.example/"); t.title = title; idle(1500)
        val b = picture("$name-$size")
        t.thumbnail = b.asImageBitmap(); t.favicon = picture("i-$name").asImageBitmap()
        t.failed = null; t.progress = 100; t.blocked = 23; t.readShare = 0.42f; t.revealing = false
        drawn[t.id] = b
        return t
    }
    /** Closes the empty tabs that were there first. */
    private fun alone() { for (t in app.model.tabs.filter { it.showHome }) app.model.closeTab(t.id); idle() }
    private val drawn = HashMap<String, Bitmap>()
    /** Puts the pictures in the panes, which make their page boxes anew as tabs come and go. */
    private fun look(name: String, wait: Long = 2000) {
        idle(wait)
        fun walk(v: android.view.View) {
            if (v !is android.view.ViewGroup) return
            val b = drawn[v.tag as? String]
            if (b != null && v is android.widget.FrameLayout && v.width > 0) {
                v.removeAllViews()
                val i = android.widget.ImageView(act); i.setImageBitmap(b); i.scaleType = android.widget.ImageView.ScaleType.MATRIX
                i.imageMatrix = android.graphics.Matrix().apply { val r = v.width.toFloat() / b.width; setScale(r, r) }
                v.addView(i, android.widget.FrameLayout.LayoutParams(-1, -1))
            } else for (k in 0 until v.childCount) walk(v.getChildAt(k))
        }
        for (t in app.model.tabs) { t.failed = null; t.revealing = false }
        idle(500); walk(act.window.decorView)
        shot(name, 500)
    }
    private fun ready(dark: Boolean, wide: Boolean = false) {
        org.junit.Assume.assumeTrue("tools/readme/make.sh draws the pages first", pages.exists())
        size = if (wide) "pane" else "phone"
        val icons = File(org.robolectric.RuntimeEnvironment.getApplication().filesDir, "site_icons").apply { mkdirs() }
        for (n in sites.keys) pages.resolve("i-$n.png").copyTo(File(icons, "$n.example.png"), true)
        start(false); com.zr.securify.net.Online.set(com.zr.securify.net.Online.State.ON); app.settings.update { themeMode = if (dark) 2 else 1 }
        for (l in app.library.shortcuts.toList()) app.library.removeShortcut(l)
        for ((n, t) in sites) app.library.addShortcut(t, "https://$n.example/")
    }
    private val sites = linkedMapOf("hike" to "Trails", "food" to "Kopi", "city" to "Skylark", "docs" to "Loom", "music" to "Mixtape", "book" to "Library")
    private fun wear(id: String) = app.settings.applyLook(com.zr.securify.data.Looks.all.first { it.id == id })

    @Test @Config(sdk = [35], qualifiers = "w411dp-h860dp-port-xxhdpi")
    fun phone() {
        ready(true)
        app.settings.update { homeBackground = pages.resolve("wall.png").canonicalPath; homeDim = 0.05 }
        // The picture is read on another thread, by the real clock.
        repeat(4) { idle(500); Thread.sleep(400) };  look("readme-home", 2500)
        open("docs", "Weave your first pattern", secure = true); alone()
        com.zr.securify.browser.BrowserModel::class.java.getDeclaredMethod("applyTor", Any::class.java).apply { isAccessible = true }.invoke(app.model, mapOf("status" to "on", "progress" to 100, "ready" to true))
        look("readme-secure", 2000)
        app.settings.update { themeMode = 1 }
        open("hike", "The ridge at sunset"); look("readme-page", 2000)
    }

    @Test @Config(sdk = [35], qualifiers = "w411dp-h860dp-port-xxhdpi")
    fun adBlocking() {
        // Made-up rules in place of the lists the app downloads, there before it starts so it doesn't go looking for them.
        val phone = org.robolectric.RuntimeEnvironment.getApplication()
        val saved = File(phone.filesDir, "filters").apply { mkdirs() }
        for ((n, l) in com.zr.securify.net.AdLists.read(phone).lists().withIndex()) saved.resolve("${l.first}.txt").bufferedWriter().use { w -> for (i in 1..7018) w.write("||ads$n-$i.example^\n") }
        ready(false); com.zr.securify.net.AdFilter.blocked.set(1284); com.zr.securify.net.AdFilter.load(act)
        app.ui.launch { app.ui.screen<Unit> { SettingsPageScreen(SettingsPage.SECURITY) { close() } } }; idle(1500)
        // Downloads that other tests' apps started report here too: stop listening to them.
        com.zr.securify.net.AdFilter.onWork = null
        val work = Class.forName("com.zr.securify.ui.AdWork")
        @Suppress("UNCHECKED_CAST") (work.getDeclaredField("now\$delegate").apply { isAccessible = true }.get(null) as androidx.compose.runtime.MutableState<Any?>).value = null
        repeat(4) { idle(500); Thread.sleep(300) }; look("readme-ads", 1500)
    }

    @Test @Config(sdk = [35], qualifiers = "w411dp-h860dp-port-xxhdpi")
    fun looks() {
        ready(false); app.settings.update { bottomBar = true }
        open("hike", "The ridge at sunset")
        for ((id, dark) in listOf("sakura" to false, "dune" to false, "forest" to true, "lagoon" to false, "plum" to true, "midnight" to true)) {
            app.settings.update { themeMode = if (dark) 2 else 1 }; wear(id); idle(1500); app.openMenu(app.model.focusedPane); look("readme-look-$id", 1800); app.ui.closeAll(); idle(800)
        }
    }

    @Test @Config(sdk = [35], qualifiers = "w411dp-h860dp-port-xxhdpi")
    fun widgets() {
        com.zr.securify.net.AdFilter.blocked.set(1284); ready(true); val t = open("food", "Slow coffee")
        val kinds = com.zr.securify.data.ToolWidgetKinds
        val weather = kinds.make("weather", "float").copy(id = "w", x = 1f, y = 0.1f).with("place", "Kuala Lumpur").with("lat", 3.14).with("lon", 101.69)
        WebFacts.got[weatherUrl(weather)] = WebFacts.Fact(JSONObject("""{"current":{"temperature_2m":31.4,"weather_code":80,"is_day":1},"daily":{"temperature_2m_max":[33.2],"temperature_2m_min":[24.6],"precipitation_probability_max":[70]}}"""), System.currentTimeMillis())
        media("tab", t.id); media("playing", true); media("title", "Evening in the hills"); media("artist", "Demo channel"); media("video", true); media("canNext", true); media("picture", frame())
        app.saveToolWidgets(listOf(
            weather, kinds.make("speed", "float").copy(id = "s", x = 0f, y = 0.2f).withColor("cBack", 0xFF11162A.toInt()).withColor("cAccent", 0xFFF2A33A.toInt()).withColor("cSecond", 0xFFE5537A.toInt()).with("style", "bars"),
            kinds.make("clock", "float").copy(id = "c", x = 1f, y = 0.34f).with("zone", "Asia/Tokyo").withColor("cBack", 0xFFFFEDF3.toInt()),
            kinds.make("blocked", "float").copy(id = "b", x = 0f, y = 0.46f),
            kinds.make("playing", "float").copy(id = "p", x = 1f, y = 0.6f).with("cover", "frame").with("quieter", true).with("louder", true),
        ))
        idle(1200)
        // The meter's own readings are all zero here, so it's stopped and given some.
        fun part(n: String) = NetMeter::class.java.getDeclaredField(n).apply { isAccessible = true }.get(NetMeter)
        (part("job") as kotlinx.coroutines.Job).cancel()
        (part("down\$delegate") as androidx.compose.runtime.MutableFloatState).floatValue = 1840000f; (part("up\$delegate") as androidx.compose.runtime.MutableFloatState).floatValue = 212000f
        NetMeter.downs.clear(); NetMeter.ups.clear()
        for (i in 0 until 30) { NetMeter.downs.add(1200000f + 800000f * kotlin.math.sin(i / 3f)); NetMeter.ups.add(200000f + 150000f * kotlin.math.cos(i / 2f)) }
        look("readme-widgets", 900); media("tab", null)
    }

    @Test @Config(sdk = [35], qualifiers = "w411dp-h860dp-port-xxhdpi")
    fun translate() {
        ready(false); app.settings.update { translateTo = "ja"; translateRecent = "ja,ms" }
        open("hike", "The ridge at sunset")
        val around = "Go late instead. The path is dry by then, the wind drops, and the whole valley turns copper for about twenty minutes."
        val t = Translation(app, app.model.focusedTab, com.zr.securify.data.HeldText("valley", around, around.indexOf("valley")))
        @Suppress("UNCHECKED_CAST") (Translation::class.java.getDeclaredField("answer\$delegate").apply { isAccessible = true }.get(t) as androidx.compose.runtime.MutableState<Any?>).value =
            com.zr.securify.data.Translated("谷", "en", "Tani", listOf("noun" to listOf("谷", "渓谷", "谷間")))
        app.translationCard(t, androidx.compose.ui.geometry.Offset(600f, 1250f)); look("readme-translate", 1800)
    }

    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun tablet() {
        ready(true, wide = true); val m = app.model
        for ((n, t) in sites) app.library.toggleBookmark(t, "https://$n.example/")
        open("city", "Skylark"); open("hike", "The ridge at sunset")
        m.splitPane(m.focusedPane, Axis.HORIZONTAL); idle(1500)
        open("food", "Slow coffee"); open("docs", "Weave your first pattern"); alone(); look("readme-split", 2500)
        app.openTabs(m.focusedPane); look("readme-board", 2500); app.ui.closeAll(); idle(800)
        app.settings.update { themeMode = 1 }; wear("aurora"); idle(1500)
        app.openThemeStudio(); look("readme-studio", 2500); app.ui.closeAll(); idle(800)
    }

    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun tools() {
        ready(true, wide = true); app.settings.update { devTools = true }
        val t = open("hike", "The ridge at sunset"); val s = app.dev.show(t)!!; idle(1500); fill(s); s.tool = DevTool.ELEMENTS; look("readme-dev", 1200)
        app.dev.close(t.id); idle()
    }
}

/** The phone's storage for the downloads tests: Android's document system over a plain folder, with ids like the real one's. */
class PhoneStorage : android.provider.DocumentsProvider() {
    companion object { lateinit var root: File; const val WHO = "com.android.externalstorage.documents" }
    private fun file(id: String) = File(root, id.removePrefix("primary:"))
    private fun id(f: File) = "primary:" + f.relativeTo(root).path
    private val cols = arrayOf("document_id", "_display_name", "mime_type", "_size", "last_modified", "flags")
    private fun android.database.MatrixCursor.put(f: File) = addRow(arrayOf<Any?>(id(f), f.name, if (f.isDirectory) android.provider.DocumentsContract.Document.MIME_TYPE_DIR else getDocumentType(id(f)), f.length(), f.lastModified(), 0xFFFF))
    override fun onCreate() = true
    override fun queryRoots(p: Array<String>?) = android.database.MatrixCursor(arrayOf("root_id"))
    override fun queryDocument(d: String, p: Array<String>?) = android.database.MatrixCursor(cols).apply { val f = file(d); if (!f.exists()) throw java.io.FileNotFoundException(d); put(f) }
    override fun queryChildDocuments(d: String, p: Array<String>?, o: String?) = android.database.MatrixCursor(cols).apply { file(d).listFiles()!!.sorted().forEach { put(it) } }
    override fun getDocumentType(d: String): String = when (d.substringAfterLast('.')) { "jpg" -> "image/jpeg"; "pdf" -> "application/pdf"; "zip" -> "application/zip"; "txt" -> "text/plain"; else -> "application/octet-stream" }
    override fun openDocument(d: String, m: String, c: android.os.CancellationSignal?) = android.os.ParcelFileDescriptor.open(file(d), android.os.ParcelFileDescriptor.parseMode(m))
    override fun isChildDocument(a: String, b: String) = b.startsWith(a)
    private fun free(d: File, n: String): File { var f = File(d, n); var i = 1; while (f.exists()) f = File(d, n.substringBeforeLast('.') + " (${i++})." + n.substringAfterLast('.')); return f }
    override fun createDocument(d: String, mime: String, n: String): String { val f = free(file(d), n); if (mime == android.provider.DocumentsContract.Document.MIME_TYPE_DIR) check(f.mkdir()) else check(f.createNewFile()); return id(f) }
    override fun renameDocument(d: String, n: String): String { val f = file(d); val to = free(f.parentFile!!, n); check(f.renameTo(to)); return id(to) }
    override fun moveDocument(d: String, from: String, to: String): String { val f = file(d); val t = free(file(to), f.name); check(f.renameTo(t)); return id(t) }
    override fun deleteDocument(d: String) { check(file(d).deleteRecursively()) }
}

/** The simulator asks in a way from before Android 8, which the document system refuses; this puts it in today's words. */
class StorageDoor(private val to: PhoneStorage) : android.content.ContentProvider() {
    override fun onCreate() = true
    override fun query(u: android.net.Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?) = to.query(u, p, null as android.os.Bundle?, null)
    override fun getType(u: android.net.Uri) = to.getType(u)
    override fun openFile(u: android.net.Uri, m: String) = to.openFile(u, m)
    override fun openAssetFile(u: android.net.Uri, m: String) = to.openAssetFile(u, m)
    override fun openTypedAssetFile(u: android.net.Uri, m: String, o: android.os.Bundle?) = to.openTypedAssetFile(u, m, o)
    override fun call(m: String, a: String?, e: android.os.Bundle?) = to.call(m, a, e)
    override fun insert(u: android.net.Uri, v: android.content.ContentValues?) = null
    override fun delete(u: android.net.Uri, s: String?, a: Array<String>?) = 0
    override fun update(u: android.net.Uri, v: android.content.ContentValues?, s: String?, a: Array<String>?) = 0
}

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreensTestDownloads : ScreensBase() {
    private val phone by lazy { File(act.cacheDir, "phone").apply { deleteRecursively(); mkdirs() } }
    private val spot get() = File(phone, "Download/secur-ify")
    private fun tree(path: String) = android.provider.DocumentsContract.buildTreeDocumentUri(PhoneStorage.WHO, "primary:$path")
    private fun picture(a: Int, b: Int): ByteArray {
        val m = Bitmap.createBitmap(400, 380, Bitmap.Config.ARGB_8888); val p = android.graphics.Paint(); val c = Canvas(m)
        p.shader = android.graphics.LinearGradient(0f, 0f, 200f, 380f, a, b, android.graphics.Shader.TileMode.CLAMP); c.drawRect(0f, 0f, 400f, 380f, p)
        p.shader = null; p.color = 0x55FFFFFF; c.drawCircle(300f, 90f, 40f, p); p.color = 0x44000000; c.drawPath(android.graphics.Path().apply { moveTo(0f, 380f); lineTo(140f, 190f); lineTo(230f, 290f); lineTo(310f, 220f); lineTo(400f, 380f); close() }, p)
        return java.io.ByteArrayOutputStream().also { m.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    }
    /** The folder is worked on beside the screen, so this gives both their turn. */
    private fun until(what: String, ok: () -> Boolean) { for (i in 0 until 150) { idle(40); if (ok()) return idle(600); Thread.sleep(10) }; error("never happened: $what. On the phone: " + phone.walkTopDown().filter { it.isFile }.map { it.relativeTo(phone).path }.toList()) }
    private fun ask(m: String, vararg a: Pair<String, Any?>): Any? { var r: Any? = null; var done = false; app.ui.launch { r = app.model.native.call(m, mapOf(*a)); done = true }; until(m) { done }; return r }
    private fun names() = (ask("downloads") as List<*>).map { it as Map<*, *> }.associate { "${it["folder"]}/${it["name"]}" to it }

    private fun ready() {
        start(false); app.settings.update { themeMode = 1; showHelp = true; downloadGrid = true }
        PhoneStorage.root = phone; spot.mkdirs()
        // The simulator stops for good when another thread is the first to read a picture from a file.
        File(act.cacheDir, "first.jpg").apply { writeBytes(picture(1, 2)) }.inputStream().use { android.graphics.BitmapFactory.decodeStream(it) }
        val info = android.content.pm.ProviderInfo().apply { authority = PhoneStorage.WHO; exported = true; grantUriPermissions = true; readPermission = "android.permission.MANAGE_DOCUMENTS"; writePermission = readPermission }
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal(PhoneStorage.WHO, StorageDoor(Robolectric.buildContentProvider(PhoneStorage::class.java).create(info).get()).apply { attachInfo(act, android.content.pm.ProviderInfo().apply { authority = PhoneStorage.WHO; exported = true; grantUriPermissions = true }) })
        // Somebody else's files, which only show because the folder was picked.
        File(spot, "Garden/2026").mkdirs(); File(spot, "Garden/Seed list.pdf").writeBytes(ByteArray(84_000)); File(spot, "Garden/2026/Beds.jpg").writeBytes(picture(0xFF2E7D4F.toInt(), 0xFFC7E59A.toInt()))
        File(spot, "Manual.pdf").writeBytes(ByteArray(1_240_000)); File(spot, "Recipes").mkdirs()
        com.zr.securify.web.PhoneFolder.set(act, tree("Download/secur-ify"))
        for ((n, a, b) in listOf(Triple("Lake.jpg", 0xFF2A6FB5, 0xFFF2C38A), Triple("Hills.jpg", 0xFF5B3E8E, 0xFFF08A6B))) app.host.downloads.saveBytes("", n, "image/jpeg", picture(a.toInt(), b.toInt()))
        until("saved") { File(spot, "Lake.jpg").exists() && File(spot, "Hills.jpg").exists() }
        idle(3500)
    }

    private fun texts(t: String) = rule.onAllNodes(androidx.compose.ui.test.hasText(t)).fetchSemanticsNodes()
    private var downAt = 0L
    private fun touch(what: Int, x: Float, y: Float) { val now = android.os.SystemClock.uptimeMillis(); if (what == 0) downAt = now; app.activity.window.decorView.dispatchTouchEvent(android.view.MotionEvent.obtain(downAt, now, what, x, y, 0)); idle(16) }

    /** Pictures that are in a folder more than once: exact ones ticked, ones that look alike not, and only the ticked go. */
    private fun copies(name: String) {
        ready(); val lake = File(spot, "Lake.jpg").readBytes(); File(spot, "Lake (1).jpg").writeBytes(lake); File(spot, "Lake - Copy.jpg").writeBytes(lake); File(spot, "Recipes/Lake.jpg").writeBytes(lake)
        // The same picture, smaller.
        val b = android.graphics.BitmapFactory.decodeByteArray(lake, 0, lake.size); File(spot, "Lake small.jpg").outputStream().use { Bitmap.createScaledBitmap(b, 200, 190, true).compress(Bitmap.CompressFormat.JPEG, 70, it) }
        app.openDownloads(); until("listed") { texts("Garden").isNotEmpty() }; idle(1500)
        fun click(t: String) { rule.runOnUiThread { rule.onAllNodes(androidx.compose.ui.test.hasText(t) and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNodes().last().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!.invoke() }; idle(600) }
        fun tile(t: String) { rule.runOnUiThread { rule.onAllNodes(androidx.compose.ui.test.hasContentDescription(t, substring = true) and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNodes().first().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!.invoke() }; idle(600) }
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("More for this folder")).fetchSemanticsNodes().first().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].let { a -> rule.runOnUiThread { a.action!!.invoke() } }; idle(900); shotAll("copies-$name-menu"); click("Find duplicate pictures")
        for (mode in 1..2) { app.settings.update { themeMode = mode }; until("found") { texts("3 the same").isNotEmpty() }; idle(900); shotAll("copies-$name-found-$mode") }
        check(texts("Goes").size == 2 && texts("Stays").size == 1) { "one stays" }
        // The one that stays can't be ticked as well.
        tile("Lake.jpg, stays"); check(texts("Goes").size == 2) { "one of each stays" }
        click("Look alike too"); until("alike") { texts("4 look alike").isNotEmpty() }; idle(900); shotAll("copies-$name-alike"); check(texts("Goes").size == 2 && texts("Stays").size == 2) { "only ticked when they're the same" }
        click("Folders inside too"); until("deep") { texts("5 look alike").isNotEmpty() }; idle(900); shotAll("copies-$name-deep"); click("Folders inside too"); click("Look alike too"); until("again") { texts("3 the same").isNotEmpty() }
        rule.runOnUiThread { rule.onAllNodes(androidx.compose.ui.test.hasText("Delete 2", substring = true) and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNodes().last().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!.invoke() }; idle(900); shotAll("copies-$name-sure"); check(File(spot, "Lake (1).jpg").exists()) { "asks first" }
        click("Delete"); until("deleted") { !File(spot, "Lake (1).jpg").exists() && !File(spot, "Lake - Copy.jpg").exists() }; idle(900); shotAll("copies-$name-done"); check(File(spot, "Lake.jpg").exists() && File(spot, "Lake small.jpg").exists() && File(spot, "Recipes/Lake.jpg").exists() && texts("Duplicate pictures").isEmpty()) { "only those two" }
        app.ui.closeAll(); idle(600)
    }
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun copiesTablet() = copies("tablet")
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-xhdpi") fun copiesPhone() = copies("phone")

    /** Everything that can be done with folders, on a phone's storage that isn't the app's own. */
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun folders() {
        ready()
        check(names().keys == setOf("/Lake.jpg", "/Hills.jpg", "/Manual.pdf", "Garden/Seed list.pdf", "Garden/2026/Beds.jpg")) { names().keys }
        app.openDownloads(); until("listed") { texts("Garden").isNotEmpty() }; idle(1500); shot("folders-tablet")
        // Held and carried to a folder in the tray.
        val from = texts("Lake.jpg").first().boundsInRoot.center
        touch(0, from.x, from.y); idle(700)
        for (i in 1..8) touch(2, from.x + 4f * i, from.y + 5f * i); idle(700)
        val to = texts("Recipes").last().boundsInRoot.center
        for (i in 1..8) touch(2, from.x + 32 + (to.x - from.x - 32) * i / 8, from.y + 40 + (to.y - from.y - 40) * i / 8); idle(500)
        shot("folders-carry"); touch(1, to.x, to.y)
        until("dropped") { File(spot, "Recipes/Lake.jpg").exists() }
        check(!File(spot, "Lake.jpg").exists() && File(act.filesDir, "downloads/Recipes/Lake.jpg").exists()) { "both copies should have moved" }
        app.ui.closeAll(); idle(900)
        // One that's only on the phone, renamed and moved at once; and a name that's taken.
        val manual = names()["/Manual.pdf"]!!["id"]
        check(ask("downloadMove", "id" to manual, "folder" to "Garden", "name" to "Seed list.pdf") == true); check(File(spot, "Garden/Seed list (1).pdf").exists() && File(spot, "Garden/Seed list.pdf").length() == 84_000L)
        // A folder: renamed with all in it, then into another one, never into itself.
        check(ask("folderMove", "folder" to "Recipes", "to" to "Food") == true); check(File(spot, "Food/Lake.jpg").exists() && File(act.filesDir, "downloads/Food/Lake.jpg").exists())
        check(ask("folderMove", "folder" to "Food", "to" to "Garden/Food") == true); check(File(spot, "Garden/Food/Lake.jpg").exists() && !File(spot, "Food").exists())
        check(ask("folderMove", "folder" to "Garden", "to" to "Garden/Food/Garden") == false)
        check(ask("folderMake", "folder" to "Work/Bills") == true); check(File(spot, "Work/Bills").isDirectory); check("Work/Bills" in (ask("downloadFolders") as List<*>))
        check("Garden/Food/Lake.jpg" in names()) { names().keys }
        // A file with the name of one that's there already keeps both, under one name in both places.
        app.host.downloads.saveBytes("", "Hills.jpg", "image/jpeg", ByteArray(500)); until("saved twice") { File(spot, "Hills (1).jpg").exists() }; check(names().keys.count { it.startsWith("/Hills") } == 2) { names().keys }
        // To another place, with everything in it.
        val before = names().keys; File(phone, "Movies/Mine").mkdirs()
        check(ask("downloadPlaceSet", "tree" to tree("Movies/Mine").toString(), "bring" to true) == 0)
        val now = File(phone, "Movies/Mine"); check(File(now, "Garden/Food/Lake.jpg").length() > 0 && File(now, "Garden/2026/Beds.jpg").length() > 0 && File(now, "Work/Bills").isDirectory)
        check(spot.walkTopDown().none { it.isFile }) { "left behind" }; check(names().keys == before) { "$before became ${names().keys}" }
        check((ask("downloadPlace") as Map<*, *>)["label"] == "Movies/Mine")
        ask("folderDelete", "folder" to "Garden"); check(!File(now, "Garden").exists() && names().keys == setOf("/Hills.jpg", "/Hills (1).jpg")) { names().keys }
        ask("downloadDelete", "id" to names()["/Hills.jpg"]!!["id"]); check(!File(now, "Hills.jpg").exists() && names().size == 1)
        // The folder is gone, like a memory card taken out: the app's own files still show and nothing breaks.
        now.deleteRecursively(); check(names().size == 1)
    }

    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi") fun foldersPhone() {
        ready(); app.settings.update { downloadGrid = false }
        app.openDownloads(); until("listed") { texts("Garden").isNotEmpty() }; idle(1500); shotAll("folders-phone")
        rule.runOnUiThread { rule.onNode(androidx.compose.ui.test.hasText("Garden") and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!.invoke() }
        idle(1200); shotAll("folders-phone-inside"); app.settings.update { themeMode = 2 }; idle(1500); shotAll("folders-phone-dark"); app.settings.update { themeMode = 1 }; idle(1500); check(texts("Seed list.pdf").isNotEmpty() && texts("Manual.pdf").isEmpty())
        app.ui.closeAll(); idle(900); app.ui.launch { app.changeDownloadPlace() }; idle(1500); Thread.sleep(50); idle(1500); shotAll("folders-place")
    }

    private fun click(what: androidx.compose.ui.test.SemanticsMatcher) { rule.runOnUiThread { rule.onAllNodes(what).fetchSemanticsNodes().first { androidx.compose.ui.semantics.SemanticsActions.OnClick in it.config }.config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!.invoke() }; idle(900) }
    private fun named(n: String) = androidx.compose.ui.test.hasContentDescription(n)
    /** Two fingers on the list, moved apart or together. */
    private fun pinch(x: Float, y: Float, apart: Boolean) {
        val t0 = android.os.SystemClock.uptimeMillis()
        val ids = Array(2) { android.view.MotionEvent.PointerProperties().apply { id = it; toolType = android.view.MotionEvent.TOOL_TYPE_FINGER } }
        fun send(what: Int, gap: Float, n: Int = 2) {
            val at = Array(2) { i -> android.view.MotionEvent.PointerCoords().apply { this.x = x; this.y = if (i == 0) y - gap else y + gap; pressure = 1f; size = 1f } }
            app.activity.window.decorView.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, android.os.SystemClock.uptimeMillis(), what, n, ids, at, 0, 0, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_TOUCHSCREEN, 0)); idle(16)
        }
        val (from, to) = if (apart) 60f to 78f else 78f to 60f
        send(0, from, 1); send(5 or (1 shl 8), from); for (i in 1..6) send(2, from + (to - from) * i / 6); send(6 or (1 shl 8), to); send(1, to, 1); idle(700)
    }
    private val disk get() = android.os.Environment.getExternalStorageDirectory()
    private fun fine(w: Int, h: Int): ByteArray { val m = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG); val c = Canvas(m)
        p.shader = android.graphics.LinearGradient(0f, 0f, w * 0.3f, h.toFloat(), 0xFF17395F.toInt(), 0xFFF6B26B.toInt(), android.graphics.Shader.TileMode.CLAMP); c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p); p.shader = null
        p.color = 0xCCFFFFFF.toInt(); p.strokeWidth = 2f; for (i in 0..40) c.drawLine(w / 2f, h * 0.45f, (w / 2 + w * Math.cos(i * Math.PI / 20)).toFloat(), (h * 0.45 + w * Math.sin(i * Math.PI / 20)).toFloat(), p)
        p.color = 0xFF17395F.toInt(); p.textSize = w / 18f; c.drawText("Every line should be crisp", w * 0.12f, h * 0.9f, p)
        return java.io.ByteArrayOutputStream().also { m.compress(Bitmap.CompressFormat.JPEG, 95, it) }.toByteArray() }
    private fun allow() {
        System.setProperty("allFiles", "yes")
        disk.listFiles()?.forEach { it.deleteRecursively() }
        for (d in listOf("DCIM/Camera", "Documents", "Music", "Pictures/Trips/2026")) File(disk, d).mkdirs()
        for ((i, n) in listOf("Bridge.jpg", "Coast.jpg", "Meadow.jpg", "Market.jpg").withIndex()) File(disk, "DCIM/Camera/$n").writeBytes(if (i == 0) fine(2400, 1600) else picture(listOf(0, 0xFF2A6FB5.toInt(), 0xFF2E7D4F.toInt(), 0xFF5B3E8E.toInt())[i], 0xFFF2C38A.toInt()))
        File(disk, "Documents/Rent.txt").writeText("Paid"); File(disk, "Notes.txt").writeText("Milk")
        check(app.host.downloads.files.allowed) { "the simulator didn't take the permission" }
    }
    private fun looked() { for (i in 0 until 12) { idle(200); Thread.sleep(25) } }

    /** From many pictures across to one, made from the file itself, and back. */
    private fun oneByOne(name: String) {
        ready(); app.host.downloads.saveBytes("", "Bridge.jpg", "image/jpeg", fine(2400, 1600)); app.host.downloads.saveBytes("", "Poster.jpg", "image/jpeg", fine(900, 1500)); until("saved") { File(spot, "Poster.jpg").exists() }; idle(3500)
        app.openDownloads(); until("listed") { texts("Garden").isNotEmpty() }; looked(); shotAll("one-$name-grid")
        if (name == "tablet") { val at = texts("Garden").first().boundsInRoot.center; for (i in 0 until 6) if (app.settings.gridCols["downloads"] != 1) pinch(at.x, at.y - 60, true) } else click(named("Show one by one"))
        check(app.settings.gridCols["downloads"] == 1 && app.settings.downloadGrid) { "columns: ${app.settings.gridCols}" }
        looked(); shotAll("one-$name")
        // As many pixels as the tile has on screen, and in its own shape.
        val b = names()["/Poster.jpg"]!!["id"] as String
        val big = app.host.downloads.preview(b, 768, true)!!; check(big.width == 768 && big.height == 1280) { "${big.width}x${big.height}" }
        if (name == "tablet") { val at = texts("Garden").first().boundsInRoot.center; pinch(at.x, at.y + 100, false); check(app.settings.gridCols["downloads"] == 2) { "${app.settings.gridCols}" } }
        else { click(named("Show as list")); check(!app.settings.downloadGrid); click(named("Show as grid")); check(app.settings.downloadGrid && "downloads" !in app.settings.gridCols) }
        app.ui.closeAll(); idle(900)
    }
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-xhdpi") fun oneByOnePhone() = oneByOne("phone")
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun oneByOneTablet() = oneByOne("tablet")

    /** Scrolling past a picture before it loaded, or one failure, must not leave it blank for good. */
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi") fun thumbsComeBack() {
        ready(); var asked = 0; var fail = 0; val pic = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).asImageBitmap()
        val store = ThumbStore { _, _, _ -> asked++; if (fail > 0) { fail--; error("not now") }; kotlinx.coroutines.delay(500); pic }
        repeat(5) { val j = app.ui.scope.launch { store.fetch(app.model.native, "k", 100) }; idle(20); j.cancel(); idle(50) }
        var got: Any? = null; app.ui.scope.launch { got = store.fetch(app.model.native, "k", 100) }; idle(900); check(asked == 6 && got === pic) { "asked $asked, got $got" }
        fail = 1; got = null; app.ui.scope.launch { got = store.fetch(app.model.native, "z", 100) }; idle(300); check(got == null && store.again("z") == 1)
        app.ui.scope.launch { got = store.fetch(app.model.native, "z", 100) }; idle(900); check(got === pic && store.again("z") == null)
        // A picture a server called a plain file.
        app.settings.update { downloadAsk = false }; app.model.applyPrefs()
        app.host.downloads.start("", "data:application/octet-stream;base64," + android.util.Base64.encodeToString(picture(0xFF2A6FB5.toInt(), 0xFFF2C38A.toInt()), android.util.Base64.NO_WRAP), null, "attachment; filename=\"Vague.jpg\"", "application/octet-stream", -1, null)
        until("vague") { names()["/Vague.jpg"]?.get("status") == "done" }; check(names()["/Vague.jpg"]!!["mime"] == "image/jpeg") { names()["/Vague.jpg"].toString() }
        check(app.host.downloads.preview("Vague.jpg", 256, false) != null)
    }

    /** The rest of the phone's files, in the same panel. */
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun filesTablet() {
        System.setProperty("allFiles", "no"); ready(); app.openFiles(); looked(); shotAll("files-ask"); check(texts("Allow").isNotEmpty()); app.ui.closeAll(); idle(900)
        allow(); app.openFiles(); until("listed") { texts("DCIM").isNotEmpty() }; looked(); shotAll("files-tablet")
        click(androidx.compose.ui.test.hasText("DCIM")); until("in") { texts("Camera").isNotEmpty() }; click(androidx.compose.ui.test.hasText("Camera")); until("photos") { texts("Coast.jpg").isNotEmpty() }; looked(); shotAll("files-camera")
        // Held and dropped on a new place in the tray: the folder above.
        val from = texts("Coast.jpg").first().boundsInRoot.center
        touch(0, from.x, from.y); idle(700); for (i in 1..8) touch(2, from.x + 4f * i, from.y + 5f * i); idle(700); shotAll("files-carry")
        val to = texts("DCIM").last().boundsInRoot.center
        for (i in 1..8) touch(2, from.x + 32 + (to.x - from.x - 32) * i / 8, from.y + 40 + (to.y - from.y - 40) * i / 8); idle(500); touch(1, to.x, to.y)
        until("dropped") { File(disk, "DCIM/Coast.jpg").exists() }; check(!File(disk, "DCIM/Camera/Coast.jpg").exists())
        val at = texts("Meadow.jpg").first().boundsInRoot.center; for (i in 0 until 6) if (app.settings.gridCols["downloads"] != 1) pinch(at.x, at.y, true); check(app.settings.gridCols["downloads"] == 1); looked(); shotAll("files-big")
        app.ui.closeAll(); idle(900)
        val d = app.host.downloads; fun id(p: String) = "file:" + File(disk, p).path
        // Between downloads and the phone, both ways.
        check(ask("downloadCopy", "id" to names()["/Lake.jpg"]!!["id"], "folder" to id("Pictures")) == true); check(File(disk, "Pictures/Lake.jpg").length() > 0 && "/Lake.jpg" in names())
        File(disk, "Pictures/Trips/.hidden").writeText("x"); File(disk, "Pictures/Trips/2026/Beach.jpg").writeBytes(picture(1, 2))
        check(ask("downloadMove", "id" to id("Pictures/Trips"), "folder" to "Garden") == true); check(!File(disk, "Pictures/Trips").exists() && "Garden/Trips/2026/Beach.jpg" in names() && File(act.filesDir, "downloads/Garden/Trips/.hidden").exists()) { names().keys }
        // Nothing outside the phone's storage, and never the storage itself.
        check(d.files.of("file:" + act.filesDir.path) == null && d.files.of(id("../../x")) == null); ask("folderDelete", "folder" to "file:" + disk.path); check(File(disk, "Notes.txt").exists())
        ask("folderDelete", "folder" to id("Music")); check(!File(disk, "Music").exists())
        // Kept from the test before, with that one's folders.
        (androidx.core.content.FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as MutableMap<*, *>).clear()
        check(d.contentUri(id("Notes.txt")) != null) { "can't be dragged out" }
    }

    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi") fun filesPhone() {
        ready(); allow(); app.settings.update { themeMode = 2 }; app.openFiles(); until("listed") { texts("DCIM").isNotEmpty() }; looked(); shotAll("files-phone")
        // Copied by opening the folder it should go to.
        click(named("More").let { it and androidx.compose.ui.test.hasClickAction() }); shotAll("files-menu"); click(androidx.compose.ui.test.hasText("Copy")); shotAll("files-held")
        click(androidx.compose.ui.test.hasText("Pictures")); until("in") { texts("Trips").isNotEmpty() }; looked(); shotAll("files-here")
        click(androidx.compose.ui.test.hasText("Copy here")); until("copied") { File(disk, "Pictures/DCIM/Camera/Bridge.jpg").exists() }; check(File(disk, "DCIM/Camera/Bridge.jpg").exists())
        app.ui.closeAll(); idle(900)
        app.openFiles(); until("again") { texts("DCIM").isNotEmpty() }; click(androidx.compose.ui.test.hasText("Notes.txt").let { it and androidx.compose.ui.test.hasClickAction() }.let { androidx.compose.ui.test.hasContentDescription("Show one by one") }); looked(); shotAll("files-one")
    }

    private fun menuOf(file: String) { at(file).let { mouse(it.x, it.y, right) } }
    private fun webp(): ByteArray = java.io.ByteArrayOutputStream().also { android.graphics.BitmapFactory.decodeByteArray(fine(1200, 800), 0, fine(1200, 800).size).compress(Bitmap.CompressFormat.WEBP_LOSSY, 90, it) }.toByteArray()

    /** A picture behind one folder: framed over its own files at the size it will have, kept for that folder alone, and taken away again. */
    private fun folderBack(name: String) {
        ready(); app.host.downloads.saveBytes("", "Bridge.jpg", "image/jpeg", fine(2400, 1600)); until("saved") { File(spot, "Bridge.jpg").exists() }; idle(3500); val s = app.settings
        // Android looks the phone's folders up again for the address of a file.
        (androidx.core.content.FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as MutableMap<*, *>).clear()
        if (name == "tablet") { app.model.newTab(secure = false, url = "https://a.test/").title = "A test page"; s.update { filesPinned = true; dockWidth = 440; gridCols = mapOf("downloads" to 3) }; idle(900) } else s.update { themeMode = 2 }
        app.openDownloads(); until("listed") { texts("Garden").isNotEmpty() && texts("Bridge.jpg").isNotEmpty() }; looked()
        if (name == "tablet") menuOf("Bridge.jpg") else { rule.runOnUiThread { rule.onAllNodes(named("More") and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNodes().minBy { (it.boundsInRoot.center - at("Bridge.jpg")).let { d -> kotlin.math.abs(d.y) + if (d.x < 0) 999f else d.x } }.config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!.invoke() }; idle(900) }
        shotAll("backdrop-$name-menu"); check(hasOne(text("Set as home background")) && hasOne(text("Properties")))
        click(text("Set as folder background")); until("framing") { hasOne(text("Choose another")) }; looked(); shotAll("backdrop-$name-frame"); check(s.folderBacks.isEmpty()) { "not kept yet" }
        val x = if (name == "tablet") 1060f else 200f
        if (name == "tablet") { mouse(x, 300f, turn = 1f); mouse(x, 300f, turn = 1f) }; dragOn(x, 300f, 40f, 30f); slide("Fade", 0.3f); shotAll("backdrop-$name-moved")
        click(text("Save")); looked(); val b = s.folderBacks["dl:/"]!!; check(!b.video && b.fade == 0.3f && File(b.src).exists()) { "$b" }; if (name == "tablet") check(b.scale > 1.05f && (b.x != 0f || b.y != 0f)) { "the wheel zooms" }
        shotAll("backdrop-$name"); check(!hasOne(text("Choose another")))
        // Another folder has none, and a renamed one keeps its own.
        click(text("Garden").let { it and androidx.compose.ui.test.hasClickAction() }); until("in") { texts("Seed list.pdf").isNotEmpty() }; looked(); shotAll("backdrop-$name-other")
        s.update { folderBacks = folderBacks + ("dl:Garden/" to b) }; check(ask("folderMove", "folder" to "Garden", "to" to "Yard") == true); idle(300); check(s.folderBacks.keys == setOf("dl:/", "dl:Yard/")) { "${s.folderBacks.keys}" }
        ask("folderDelete", "folder" to "Yard"); idle(300); check(s.folderBacks.keys == setOf("dl:/") && File(b.src).exists()) { "the other folder still needs it" }
        app.ui.closeAll(); app.dock.close(); idle(900); app.openDownloads(); until("again") { texts("Recipes").isNotEmpty() }; looked()
        click(named("More for this folder")); shotAll("backdrop-$name-more"); click(text("Remove background")); looked(); check(s.folderBacks.isEmpty()); idle(9000); check(!File(b.src).exists()) { "the copy should go" }
        // From the viewer and the menu, to the home page, and back with Undo.
        app.ui.closeAll(); app.dock.close(); s.update { filesPinned = false; dockWidth = 0; gridCols = emptyMap() }; idle(900); val was = s.homeBackground
        val d = app.host.downloads.list().first { it["name"] == "Bridge.jpg" }; app.ui.launch { app.showDownloadViewer(listOf(d), 0) }; idle(1200); looked(); shotAll("backdrop-$name-viewer")
        if (!hasOne(named("Set as home background"))) click(named("More")); shotAll("backdrop-$name-viewer-more"); check(hasOne(text("Properties")) || hasOne(named("Properties"))) { "properties in the viewer" }; click(if (hasOne(text("Set as home background"))) text("Set as home background") else named("Set as home background")); until("home") { s.homeBackground != was && app.ui.notice != null }; check(File(s.homeBackground!!).exists())
        idle(500); shotAll("backdrop-$name-said"); click(text("Undo")); idle(500); check(s.homeBackground == was); app.ui.closeAll(); idle(900)
    }
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun folderBackTablet() = folderBack("tablet")
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-xhdpi") fun folderBackPhone() = folderBack("phone")

    /** A video behind a folder has a part of it picked to loop. Nothing plays here, so it's the card that's looked at. */
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-xhdpi") fun folderBackVideo() {
        ready(); val f = File(act.filesDir, "folder_bg_1.mp4").apply { writeBytes(ByteArray(900)) }
        fun says(key: Int, what: String) = org.robolectric.shadows.ShadowMediaMetadataRetriever.addMetadata(f.path, key, what)
        says(18, "1920"); says(19, "1080"); says(9, "94000")
        app.settings.update { folderBacks = mapOf("dl:/" to com.zr.securify.data.FolderBack(f.path, true)) }
        app.openDownloads(); until("listed") { texts("Garden").isNotEmpty() }; looked(); click(named("More for this folder")); click(text("Adjust background")); until("framing") { hasOne(text("Loop")) }; looked(); shotAll("backdrop-video")
        check(hasOne(text("0:00.0 to 1:34"))) { "its length" }; rule.runOnUiThread { act.onBackPressedDispatcher.onBackPressed(); top().onBackPressed() }; looked()
        // Away to Favourites and back: the video's view stays, unseen, instead of going while the pages move. Then it's let go of.
        fun textures() = windows().flatMap { all(it) }.filterIsInstance<android.view.TextureView>()
        check(textures().size == 1 && textures()[0].alpha > 0.9f) { "playing: ${textures().map { it.alpha }}" }
        fun pill(n: String) = click(named(n) and androidx.compose.ui.test.isSelectable())
        pill("Favourites"); idle(900); check(textures().size == 1 && textures()[0].alpha == 0f) { "waits unseen: ${textures().map { it.alpha }}" }
        pill("Downloads"); idle(1500); check(textures().size == 1 && textures()[0].alpha > 0.9f) { "back at once: ${textures().map { it.alpha }}" }
        pill("Favourites"); idle(4000); check(textures().isEmpty()) { "let go of" }
        app.ui.closeAll(); idle(900)
    }
    private fun windows(): List<android.view.View> {
        val g = Class.forName("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null)!!
        @Suppress("UNCHECKED_CAST") return g.javaClass.getDeclaredField("mViews").apply { isAccessible = true }.get(g) as List<android.view.View>
    }
    private fun all(v: android.view.View): List<android.view.View> = listOf(v) + ((v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).flatMap { all(g.getChildAt(it)) } } ?: emptyList())

    /** What was starred shows first in its folder, and what a file, a folder and several things are. Newer pictures open like any other. */
    private fun details(name: String) {
        ready(); allow(); val s = app.settings
        app.host.downloads.saveBytes("", "Leaf.webp", "application/octet-stream", webp()); until("saved") { File(spot, "Leaf.webp").exists() }; idle(3500); check(names()["/Leaf.webp"]!!["mime"] == "image/webp") { names()["/Leaf.webp"].toString() }
        check(app.host.downloads.preview("Leaf.webp", 256, false) != null) { "no preview" }
        s.update { favFiles = listOf("dl:Manual.pdf", "dl:Recipes/"); downloadGrid = false; if (name == "phone") themeMode = 2 }
        app.openDownloads(); until("listed") { texts("Leaf.webp").isNotEmpty() }; looked(); shotAll("details-$name-favourites")
        fun y(t: String) = texts(t).filter { it.boundsInRoot.top > texts("Recipes").first().boundsInRoot.top }.minOf { it.boundsInRoot.top }
        check(topOf("Recipes")!! < topOf("Garden")!!) { "a starred folder first" }; check(y("Favourites") < y("Manual.pdf") && y("Manual.pdf") < y("Today") && y("Today") < y("Leaf.webp")) { "Favourites ${y("Favourites")} ${y("Manual.pdf")} Today ${y("Today")}" }
        val leaf = app.host.downloads.list().first { it["name"] == "Leaf.webp" }; app.ui.launch { app.showProperties(leaf, "Download/secur-ify") }; until("facts") { hasOne(text("Resolution")) }; looked(); shotAll("details-$name-file"); check(hasOne(text("WEBP picture"))); click(text("Close")); looked()
        click(text("Garden").let { it and androidx.compose.ui.test.hasClickAction() }); until("in") { texts("Seed list.pdf").isNotEmpty() }; looked(); click(named("More for this folder")); click(text("Properties")); idle(900); shotAll("details-$name-folder"); check(hasOne(text("2 files and 1 folder"))) { "what it holds" }; click(text("Close")); looked()
        // The phone's folders are added up only when that's on, and then the total is of everything in them.
        app.ui.closeAll(); idle(900); File(disk, "Documents/Big.bin").writeBytes(ByteArray(3_000_000)); File(disk, "Documents/In here").mkdirs(); File(disk, "Documents/In here/More.bin").writeBytes(ByteArray(2_000_000))
        app.openFiles(); until("phone") { texts("Documents").isNotEmpty() }; looked(); check(!hasOne(text("4.8 MB", true))) { "off at first" }
        s.update { folderSizes = true }; until("added up") { hasOne(text("4.8 MB", true)) }; looked(); shotAll("details-$name-sizes"); app.ui.closeAll(); s.update { folderSizes = false; favFiles = emptyList() }; idle(900)
    }
    private fun text(t: String, part: Boolean) = androidx.compose.ui.test.hasText(t, substring = part)
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun detailsTablet() = details("tablet")
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-xhdpi") fun detailsPhone() = details("phone")

    /** A file that left the panel and is let go over it again: nothing in its own pane, moved in another one, and never brought in as a new one. */
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun dragBack() {
        ready(); val s = app.settings; app.model.newTab(secure = false, url = "https://a.test/").title = "A test page"; s.update { filesPinned = true; dockWidth = 440; gridCols = mapOf("downloads" to 4); shrinkUploads = true; shrinkAlways = true }; idle(900)
        app.host.downloads.saveBytes("", "Bridge.jpg", "image/jpeg", fine(2400, 1600)); until("saved") { File(spot, "Bridge.jpg").exists() }; idle(3500)
        app.openDownloads(); until("listed") { texts("Garden").isNotEmpty() && texts("Bridge.jpg").isNotEmpty() }; looked(); menuOf("Garden"); click(text("Open below")); until("below") { texts("Seed list.pdf").isNotEmpty() }; looked()
        val edge = rule.onAllNodes(named("Drag to resize the panes")).fetchSemanticsNodes().single().boundsInRoot
        // How big it arrives is on what's carried, with Smaller pictures on Always.
        run { val from = at("Bridge.jpg"); val down = android.os.SystemClock.uptimeMillis(); val p = arrayOf(android.view.MotionEvent.PointerProperties().apply { id = 0; toolType = android.view.MotionEvent.TOOL_TYPE_MOUSE })
            fun e(what: Int, x: Float, y: Float) { val c = arrayOf(android.view.MotionEvent.PointerCoords().apply { this.x = x; this.y = y; pressure = 1f; size = 1f }); app.activity.window.decorView.dispatchTouchEvent(android.view.MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), what, 1, p, c, 0, if (what == 1) 0 else android.view.MotionEvent.BUTTON_PRIMARY, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_MOUSE, 0)); idle(16) }
            e(0, from.x, from.y); for (i in 1..6) e(2, from.x + 3f * i, from.y + 4f * i); until("sizes") { hasOne(text("→", true)) }; shotAll("drag-badge"); val n = names().size; e(1, from.x + 18, from.y + 24); looked(); check(names().size == n && !hasOne(text("→", true))) }
        val kept = Class.forName("com.zr.securify.ui.Kept").let { c -> c.getDeclaredField("INSTANCE").apply { isAccessible = true }.get(null) to c }
        fun let(x: Float, y: Float) {
            val id = names()["/Bridge.jpg"]!!["id"] as String; val pane = kept.second.declaredMethods.first { it.name == "getPanes" }.apply { isAccessible = true }.invoke(kept.first) as List<*>; val first = pane.first()!!; val no = first.javaClass.declaredMethods.first { it.name == "getId" }.apply { isAccessible = true }.invoke(first)
            kept.second.declaredMethods.first { it.name == "setOut" }.apply { isAccessible = true }.invoke(kept.first, listOf(id) to no)
            val clip = com.zr.securify.web.OwnFiles.clip("Bridge.jpg", listOf("image/jpeg" to android.net.Uri.parse("content://x/Bridge.jpg")))
            val make = android.view.DragEvent::class.java.declaredMethods.filter { it.name == "obtain" }.maxBy { it.parameterCount }.apply { isAccessible = true }; var f = 0
            val e = make.invoke(null, *make.parameterTypes.map { t -> when (t) { Int::class.java -> if (f++ == 0) android.view.DragEvent.ACTION_DROP else 0; Float::class.java -> when (f++) { 1 -> x; 2 -> y; else -> 0f }; Boolean::class.java -> false; android.content.ClipData::class.java -> clip; android.content.ClipDescription::class.java -> clip.description; else -> null } }.toTypedArray()) as android.view.DragEvent
            rule.runOnUiThread { MainActivity::class.java.getDeclaredMethod("onDrag", android.view.View::class.java, android.view.DragEvent::class.java).apply { isAccessible = true }.invoke(act, act.window.decorView, e) }; looked(); looked()
        }
        val before = names().keys; let(1100f, edge.top - 60); check(names().keys == before && File(spot, "Bridge.jpg").exists()) { "its own pane: ${names().keys}" }
        let(400f, 400f); check(names().keys == before) { "the page that wouldn't take it: ${names().keys}" }
        let(1100f, edge.bottom + 90); until("moved") { File(spot, "Garden/Bridge.jpg").exists() }; check(names().keys == before - "/Bridge.jpg" + "Garden/Bridge.jpg") { "${names().keys}" }; looked(); shotAll("drag-moved")
        app.ui.closeAll(); app.dock.close(); s.update { filesPinned = false; dockWidth = 0; shrinkAlways = false; gridCols = emptyMap() }; idle(900)
    }

    private fun swipe(who: androidx.activity.OnBackPressedDispatcher, far: Float, then: Boolean?) {
        fun e(p: Float) = androidx.activity.BackEventCompat(0f, 400f, p, 0)
        rule.runOnUiThread { who.dispatchOnBackStarted(e(0f)) }; idle(100)
        for (i in 1..5) { rule.runOnUiThread { who.dispatchOnBackProgressed(e(far * i / 5)) }; idle(100) }
        when (then) { true -> rule.runOnUiThread { who.onBackPressed() }; false -> rule.runOnUiThread { who.dispatchOnBackCancelled() }; null -> return }
        looked()
    }
    /** Who hears Back: the topmost window, which on a phone is the sheet's own. */
    private fun top(): androidx.activity.OnBackPressedDispatcher {
        val g = Class.forName("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null)!!
        @Suppress("UNCHECKED_CAST") val all = g.javaClass.getDeclaredField("mViews").apply { isAccessible = true }.get(g) as List<android.view.View>
        fun find(v: android.view.View): androidx.activity.OnBackPressedDispatcherOwner? = v.getTag(androidx.activity.R.id.view_tree_on_back_pressed_dispatcher_owner) as? androidx.activity.OnBackPressedDispatcherOwner ?: (v as? android.view.ViewGroup)?.let { g2 -> (0 until g2.childCount).firstNotNullOfOrNull { find(g2.getChildAt(it)) } }
        return all.reversed().firstNotNullOfOrNull { find(it) }?.onBackPressedDispatcher ?: act.onBackPressedDispatcher
    }
    private fun many() {
        val b = picture(0xFF2A6FB5.toInt(), 0xFFF2C38A.toInt()); for (i in 10..59) File(disk, "DCIM/Camera/Shot $i.jpg").apply { writeBytes(b); setLastModified(1_700_000_000_000 + i * 1000L) }
        for (i in 10..39) File(disk, "Folder $i").mkdirs(); File(disk, "Folder 38/Deep").mkdirs()
        java.util.zip.ZipOutputStream(File(disk, "Folder 38/holiday.zip").outputStream()).use { z -> for (n in listOf("photos/beach.jpg", "plan.txt")) { z.putNextEntry(java.util.zip.ZipEntry(n)); z.write(ByteArray(2000)); z.closeEntry() } }
        File(disk, "Folder 38/List.txt").writeText("x")
        val view = android.content.Intent(android.content.Intent.ACTION_VIEW).addCategory("android.intent.category.DEFAULT")
        val pm = shadowOf(act.packageManager); val c = android.content.ComponentName("com.notes.test", "com.notes.test.Main")
        pm.addActivityIfNotPresent(c); pm.addIntentFilterForActivity(c, android.content.IntentFilter(view.action).apply { addCategory("android.intent.category.DEFAULT"); addDataScheme("content"); addDataType("text/plain") })
        (androidx.core.content.FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as MutableMap<*, *>).clear()
    }
    private fun scrollTo(t: String) { val n = rule.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction()).fetchSemanticsNodes().maxBy { it.size.height }
        rule.runOnUiThread { n.config[androidx.compose.ui.semantics.SemanticsActions.ScrollToIndex].action!!.invoke(n.config[androidx.compose.ui.semantics.SemanticsProperties.IndexForKey].invoke(t)) }; looked() }
    private fun topOf(t: String) = texts(t).firstOrNull()?.boundsInRoot?.top

    /** Back goes one step at a time, follows the finger, and leaves each folder where it was. */
    private fun stepping(name: String) {
        ready(); allow(); many(); if (name == "phone") app.settings.update { themeMode = 2 }; app.openFiles(); until("listed") { texts("DCIM").isNotEmpty() }; looked()
        scrollTo("folder-Folder 38"); val at = topOf("Folder 38")!!; check(texts("DCIM").isEmpty())
        // Never empty on the way in, looked at in every frame.
        rule.runOnUiThread { rule.onAllNodes(androidx.compose.ui.test.hasText("Folder 38") and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNodes().first().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!.invoke() }
        for (i in 0 until 60) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(16); if (i % 4 == 0) Thread.sleep(3); check(texts("Nothing in here yet").isEmpty()) { "empty in frame $i" } }
        looked(); check(texts("Deep").isNotEmpty())
        // Let go too early: nothing changed. All the way: the folder above, where it was.
        swipe(top(), 0.8f, null); shotAll("back-folder-$name", 0); check(texts("Folder 38").size > 1 && texts("Deep").isNotEmpty()) { "both should show" }
        rule.runOnUiThread { top().dispatchOnBackCancelled() }; looked(); check(texts("Deep").isNotEmpty() && texts("Folder 37").isEmpty())
        // Into a zip, a folder in it, and out again.
        click(androidx.compose.ui.test.hasText("holiday.zip")); until("zip") { texts("photos").isNotEmpty() }; click(androidx.compose.ui.test.hasText("photos")); until("in zip") { texts("beach.jpg").isNotEmpty() }
        swipe(top(), 0.8f, true); check(texts("plan.txt").isNotEmpty() && texts("beach.jpg").isEmpty())
        swipe(top(), 0.8f, null); shotAll("back-zip-$name", 0); check(texts("plan.txt").isNotEmpty() && texts("Deep").isNotEmpty()); rule.runOnUiThread { top().dispatchOnBackCancelled() }; looked(); check(texts("plan.txt").isNotEmpty() && texts("Deep").isEmpty())
        swipe(top(), 0.8f, true); check(texts("Deep").isNotEmpty() && texts("plan.txt").isEmpty())
        // Choosing an app lies over the panel, and Back from it finds the panel again.
        click(androidx.compose.ui.test.hasText("List.txt")); until("apps") { texts("Open with").isNotEmpty() }; check(app.ui.overlays.size == 2); looked()
        swipe(top(), 0.8f, null); shotAll("back-apps-$name", 0); rule.runOnUiThread { top().onBackPressed() }; looked(); idle(900); check(app.ui.overlays.size == 1 && texts("Deep").isNotEmpty())
        swipe(top(), 0.8f, true); check(topOf("Folder 38") == at) { "was at $at, now ${topOf("Folder 38")}" }
        // From a picture, back to the folder and the row it was opened from.
        app.ui.closeAll(); idle(900); app.openFiles(); until("listed") { texts("DCIM").isNotEmpty() }; click(androidx.compose.ui.test.hasText("DCIM")); until("in") { texts("Camera").isNotEmpty() }; click(androidx.compose.ui.test.hasText("Camera")); until("photos") { texts("Market.jpg").isNotEmpty() }; looked()
        scrollTo("file:" + File(disk, "DCIM/Camera/Shot 30.jpg").path); val row = topOf("Shot 30.jpg")!!
        click(androidx.compose.ui.test.hasText("Shot 30.jpg")); idle(900); looked(); check(app.ui.overlays.last().kind == OverlayKind.SCREEN) { "no viewer" }
        rule.runOnUiThread { act.onBackPressedDispatcher.onBackPressed() }; looked(); looked()
        check(app.ui.overlays.size == 1 && topOf("Shot 30.jpg") == row) { "was at $row, now ${topOf("Shot 30.jpg")}, ${app.ui.overlays.size} open" }
        swipe(top(), 1f, true); check(texts("Camera").isNotEmpty() && texts("Shot 30.jpg").isEmpty()); swipe(top(), 1f, true); swipe(top(), 1f, true); idle(900); check(app.ui.overlays.isEmpty()) { "the last Back closes the panel" }
    }
    /** A house front seen from below: its walls lean in, for perspective to put right. */
    private fun house(w: Int, h: Int, see: Boolean = false): ByteArray {
        val flat = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(flat); val p = android.graphics.Paint(1); val f = w / 1200f
        fun box(l: Float, t: Float, r: Float, b: Float, ink: Long) { p.color = ink.toInt(); c.drawRect(l * f, t * f, r * f, b * f, p) }
        box(180f, 120f, 1020f, 900f, 0xFFE8C9A0); box(150f, 90f, 1050f, 130f, 0xFF8C5A3C)
        for (row in 0..2) for (col in 0..4) { val x = 240f + col * 150; val y = 180f + row * 215; box(x - 8, y - 8, x + 98, y + 138, 0xFFFFF6E6); box(x, y, x + 90, y + 130, if ((row + col) % 4 == 1) 0xFFFFD98A else 0xFF3F6C8F); box(x + 42, y, x + 48, y + 130, 0xFFFFF6E6); box(x, y + 60, x + 90, y + 66, 0xFFFFF6E6) }
        box(150f, 380f, 1050f, 392f, 0xFFB98A64); box(150f, 595f, 1050f, 607f, 0xFFB98A64)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val o = Canvas(out)
        if (!see) { p.shader = android.graphics.LinearGradient(0f, 0f, 0f, h.toFloat(), 0xFF6FA8DC.toInt(), 0xFFF6E3C5.toInt(), android.graphics.Shader.TileMode.CLAMP); o.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p); p.shader = null; p.color = 0xFF5E7F56.toInt(); o.drawRect(0f, h * 0.93f, w.toFloat(), h.toFloat(), p) }
        val m = android.graphics.Matrix().apply { setValues(com.zr.securify.data.EditMath.perspective(com.zr.securify.data.Geometry(tiltY = 16f, rotate = 3f), w.toFloat(), h.toFloat())) }
        o.drawBitmap(flat, m, android.graphics.Paint(3))
        return java.io.ByteArrayOutputStream().also { out.compress(if (see) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 92, it) }.toByteArray()
    }
    private fun text(t: String) = androidx.compose.ui.test.hasText(t)
    private fun hasOne(m: androidx.compose.ui.test.SemanticsMatcher) = rule.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    private fun slide(title: String, to: Float) { rule.runOnUiThread { rule.onAllNodes(named(title)).fetchSemanticsNodes().first { androidx.compose.ui.semantics.SemanticsActions.SetProgress in it.config }.config[androidx.compose.ui.semantics.SemanticsActions.SetProgress].action!!.invoke(to) }; idle(300) }
    private fun dragOn(x: Float, y: Float, dx: Float, dy: Float) { touch(0, x, y); for (i in 1..6) touch(2, x + dx * i / 6, y + dy * i / 6); touch(1, x + dx, y + dy); idle(300) }
    private fun size(f: File) = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { android.graphics.BitmapFactory.decodeFile(f.path, it) }.let { Triple(it.outWidth, it.outHeight, it.outMimeType) }

    /** The picture editor, from the viewer to a saved file and back, with every tool. */
    private fun editor(name: String) {
        ready(); allow(); val home = File(disk, "DCIM/Camera/House.jpg").apply { writeBytes(house(1200, 960)) }; val before = home.readBytes()
        fun d(f: File) = mapOf("id" to "file:" + f.path, "name" to f.name, "mime" to "image/jpeg", "path" to f.path)
        app.ui.launch { app.showDownloadViewer(listOf(d(home)), 0) }; idle(1500); looked(); shotAll("edit-$name-viewer")
        click(named("Edit")); until("editor") { hasOne(text("Perspective")) && !hasOne(text("Opening")) }; looked(); shotAll("edit-$name-crop")
        val at = rule.onAllNodes(named("Picture")).fetchSemanticsNodes().first().boundsInRoot
        // The whole frame's corner, dragged in; the frame keeps its shape once it has one.
        click(text("4:5")); shotAll("edit-$name-crop45"); click(named("Undo"))
        click(text("Perspective")); idle(500); shotAll("edit-$name-tilt0")
        dragOn(at.center.x, at.center.y, at.width / 8, at.height / 8); shotAll("edit-$name-tilt"); click(named("Undo")); check(!hasOne(text("-7.5°")))
        click(text("Automatic")); click(text("Upright")); until("lined up") { !hasOne(text("Finding straight lines")) }; looked(); shotAll("edit-$name-auto")
        click(text("Tilt")); idle(300); shotAll("edit-$name-auto-tilt")
        click(text("Fill")); shotAll("edit-$name-fill"); click(text("Blur")); shotAll("edit-$name-blur"); click(text("Crop").let { m -> m and androidx.compose.ui.test.hasClickAction() }); idle(300)
        click(text("Perspective")); click(text("Free")); dragOn(at.center.x - 60, at.center.y - 60, 40f, 30f); shotAll("edit-$name-free")
        click(text("Scale")); slide("Stretch wide", 0.2f); shotAll("edit-$name-scale")
        click(text("Adjust")); idle(300); click(text("Auto")); looked(); slide("Exposure", 0.06f); looked(); shotAll("edit-$name-adjust")
        click(text("Looks")); looked(); shotAll("edit-$name-looks"); click(text("Vivid")); looked(); shotAll("edit-$name-look")
        // Leaving asks first.
        rule.runOnUiThread { act.onBackPressedDispatcher.onBackPressed() }; idle(600); check(hasOne(text("Leave without saving?"))); shotAll("edit-$name-leave"); click(text("Keep editing")); idle(400)
        click(text("Save")); idle(600); shotAll("edit-$name-save"); click(text("Save a copy")); val copy = File(home.parentFile, "House_edited.jpg"); until("saved") { copy.exists() && app.ui.overlays.size == 1 }; looked(); shotAll("edit-$name-saved")
        check(home.readBytes().contentEquals(before)) { "the original changed" }; check(size(copy).third == "image/jpeg" && size(copy).first > 200) { size(copy) }
        check(hasOne(text("House_edited.jpg"))) { "the copy should be the one shown" }
        // Turned and put in its own place.
        click(named("Edit")); until("again") { hasOne(text("Perspective")) && !hasOne(text("Opening")) }; val (w, h) = size(copy).let { it.first to it.second }
        click(text("Turn")); click(text("Save")); idle(500); click(text("Replace the original")); idle(500); click(text("Replace")); until("replaced") { size(copy).first == h && app.ui.overlays.size == 1 }; check(size(copy).second == w)
        check(home.parentFile!!.listFiles()!!.none { it.name.endsWith(".part") } && act.cacheDir.listFiles()!!.none { it.name.startsWith("edit-") }) { "something was left behind" }
        looked(); app.ui.closeAll(); idle(900)
    }
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-xhdpi") fun editorPhone() = editor("phone")
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun editorTablet() = editor("tablet")

    /** Saving in the downloads folder, in both of its places; see-through pictures stay see-through; pictures from a page. */
    @Test @Config(sdk = [35], qualifiers = "w360dp-h640dp-port-mdpi") fun editorKeeps() {
        ready(); app.settings.update { themeMode = 2 }
        app.host.downloads.saveBytes("", "Sign.png", "image/png", house(900, 700, see = true)); until("there") { File(spot, "Sign.png").exists() }; idle(3500)
        fun open() { app.ui.launch { app.editFile(app.host.downloads.list().first { it["name"] == "Sign.png" }) }; until("editor") { hasOne(text("Perspective")) && !hasOne(text("Opening")) }; looked() }
        open(); shotAll("edit-small"); click(text("Square")); click(text("Save")); idle(500); click(text("Replace the original")); idle(500); click(text("Replace")); until("replaced") { size(File(spot, "Sign.png")) == Triple(700, 700, "image/png") }
        until("closed") { app.ui.overlays.isEmpty() }; check(File(act.filesDir, "downloads/Sign.png").readBytes().contentEquals(File(spot, "Sign.png").readBytes())) { "the two places differ" }
        val b = android.graphics.BitmapFactory.decodeFile(File(spot, "Sign.png").path); check(b.getPixel(2, 2) ushr 24 == 0 && b.getPixel(350, 350) ushr 24 == 255) { "it was see-through at the edge" }
        open(); click(text("Turn")); click(text("Save")); idle(500); click(text("Save a copy")); until("copy") { File(spot, "Sign_edited.png").exists() && "/Sign_edited.png" in names() }; until("closed") { app.ui.overlays.isEmpty() }
        // One that's only in the phone's folder, and one from a page, whose name says nothing.
        val beds = File(spot, "Garden/2026/Beds.jpg"); app.ui.launch { app.editFile(app.host.downloads.list().first { it["name"] == "Beds.jpg" }) }; until("editor") { hasOne(text("Perspective")) && !hasOne(text("Opening")) }
        click(text("Turn")); click(text("Save")); idle(500); click(text("Replace the original")); idle(500); click(text("Replace")); until("beds") { size(beds).first == 380 && size(beds).second == 400 }; until("closed") { app.ui.overlays.isEmpty() }
        val page = house(300, 240); app.ui.launch { app.editPhoto(com.zr.securify.core.PhotoSource("photo", bytes = page), null) }; until("editor") { hasOne(text("Perspective")) && !hasOne(text("Opening")) }
        click(text("Mirror")); click(text("Save")); idle(500); check(!hasOne(text("Replace the original"))); click(text("Save a copy")); until("from a page") { File(spot, "photo_edited.jpg").exists() }; until("closed") { app.ui.overlays.isEmpty() }
        app.ui.launch { app.editPhoto(com.zr.securify.core.PhotoSource("x.jpg", bytes = ByteArray(50)), null) }; until("no picture") { hasOne(text("Couldn't open this picture")) }; app.ui.closeAll(); idle(900)
    }

    /** The panel pinned beside a page: the page makes room once, and Back is for the side touched last. */
    /** Links that open in a tab behind: switched from the toolbar and from the menu, and both show which it is. */
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-xhdpi") fun linksBehind() {
        ready(); app.settings.update { barButtons = listOf("linksBehind") }; app.model.newTab(secure = false, url = "https://a.test/").title = "A test page"; idle(1500); shotAll("links-off")
        click(named("Open links behind")); idle(500); check(app.settings.linksBehind && com.zr.securify.web.Prefs.linksBehind); shotAll("links-on"); idle(6000)
        click(named("Menu")); idle(900); shotAll("links-menu"); app.ui.closeAll(); idle(600)
        click(named("Open links behind")); idle(500); check(!app.settings.linksBehind && !com.zr.securify.web.Prefs.linksBehind); app.ui.closeAll(); idle(600)
    }

    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun pinned() {
        ready(); allow(); for ((n, a) in listOf("a" to 0xFF2A6FB5, "b" to 0xFF2E7D4F, "c" to 0xFF5B3E8E)) File(disk, "Pictures/Trips/$n.jpg").writeBytes(picture(a.toInt(), 0xFFF2C38A.toInt()))
        val m = app.model; m.newTab(secure = false, url = "https://a.test/").title = "A test page"; idle(1500)
        fun page() = act.window.decorView.findViewWithTag<android.view.View>(m.focusedTab.id)!!.width
        val pad = Canvas(Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888))
        act.window.decorView.draw(pad); val full = page(); app.openDownloads(); until("listed") { texts("Garden").isNotEmpty() }; looked(); shotAll("pin-over"); check(page() == full)
        val sizes = ArrayList<Int>(); fun look(n: Int) = repeat(n) { idle(100); act.window.decorView.draw(pad); page().let { if (it != (sizes.lastOrNull() ?: full)) sizes += it } }
        click(named("Pin beside the page")); look(20); looked(); shotAll("pin-on"); check(app.settings.filesPinned && app.dock.open && app.ui.overlays.isEmpty()); check(sizes.size == 1 && sizes[0] < full - 300) { "one new size, not $sizes from $full" }
        // In a folder: Back is the page's until the panel is touched.
        click(text("Garden")); until("in") { texts("Seed list.pdf").isNotEmpty() }; looked(); check(!app.dock.hasBack)
        dragOn(1100f, 700f, 0f, 2f); check(app.dock.hasBack); rule.runOnUiThread { act.onBackPressedDispatcher.onBackPressed() }; looked(); check(texts("Seed list.pdf").isEmpty() && app.dock.open)
        dragOn(300f, 400f, 0f, 2f); check(!app.dock.hasBack)
        // A picture lies over everything and comes back to the same.
        click(text("Lake.jpg")); idle(900); check(app.ui.overlays.size == 1); app.ui.closeAll(); looked(); check(app.dock.open && texts("Garden").isNotEmpty())
        click(named("Phone")); until("phone") { texts("DCIM").isNotEmpty() }; looked(); shotAll("pin-phone"); app.settings.update { themeMode = 2 }; idle(1500); shotAll("pin-dark"); app.settings.update { themeMode = 1 }; idle(900)
        sizes.clear(); sizes += page(); app.tapDownloads(); look(12); check(!app.dock.open && page() == full && sizes.size == 2) { "$sizes" }; app.tapDownloads(); look(12); check(app.dock.open && app.ui.overlays.isEmpty())
        click(named("Unpin")); look(20); check(!app.settings.filesPinned && !app.dock.open && app.ui.overlays.size == 1 && page() == full); app.ui.closeAll(); idle(900)
    }

    /** The mouse: a button pressed and let go, or the wheel turned by [turn]. */
    private fun mouse(x: Float, y: Float, button: Int = android.view.MotionEvent.BUTTON_PRIMARY, meta: Int = 0, turn: Float = 0f) {
        val now = android.os.SystemClock.uptimeMillis(); val v = app.activity.window.decorView
        val p = arrayOf(android.view.MotionEvent.PointerProperties().apply { id = 0; toolType = android.view.MotionEvent.TOOL_TYPE_MOUSE })
        val c = arrayOf(android.view.MotionEvent.PointerCoords().apply { this.x = x; this.y = y; pressure = 1f; size = 1f; if (turn != 0f) setAxisValue(android.view.MotionEvent.AXIS_VSCROLL, turn) })
        fun e(what: Int, held: Int) = android.view.MotionEvent.obtain(now, android.os.SystemClock.uptimeMillis(), what, 1, p, c, meta, held, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_MOUSE, 0)
        if (turn != 0f) { act.dispatchGenericMotionEvent(e(android.view.MotionEvent.ACTION_SCROLL, 0)); idle(500); return }
        v.dispatchTouchEvent(e(android.view.MotionEvent.ACTION_DOWN, button)); idle(50); v.dispatchTouchEvent(e(android.view.MotionEvent.ACTION_UP, 0)); idle(700)
    }
    private fun at(t: String) = texts(t).first().boundsInRoot.center
    private val right = android.view.MotionEvent.BUTTON_SECONDARY
    private val ctrl = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
    /** Android tells that something in its folders changed. */
    private fun changed() { act.contentResolver.notifyChange(android.provider.MediaStore.Files.getContentUri("external"), null) }

    /** Files beside the page with a mouse and a keyboard: menus, two panes, a picture in one of them, picking and the keys. */
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun panes() {
        ready(); allow(); app.model.newTab(secure = false, url = "https://a.test/").title = "A test page"; app.settings.update { filesPinned = true; dockWidth = 440; gridCols = mapOf("downloads" to 4) }; idle(900)
        app.openDownloads(); until("listed") { texts("Garden").isNotEmpty() }; looked()
        at("Lake.jpg").let { mouse(it.x, it.y, right) }; shotAll("mouse-menu"); check(hasOne(text("View in this pane")) && hasOne(text("Rename")))
        click(text("View in this pane")); looked(); shotAll("mouse-viewer"); check(app.ui.overlays.isEmpty() && texts("Garden").isEmpty() && texts("Lake.jpg").isNotEmpty()) { "the picture should be in the pane" }
        app.dock.hasBack = true; key(KeyEvent.KEYCODE_ESCAPE); looked(); check(texts("Garden").isNotEmpty())
        // A folder opened under the one it's in.
        at("Garden").let { mouse(it.x, it.y, right) }; click(text("Open below")); until("below") { texts("Seed list.pdf").isNotEmpty() }; looked(); shotAll("panes-two")
        check(texts("Lake.jpg").isNotEmpty() && texts("Recipes").isNotEmpty())
        val edge = rule.onAllNodes(named("Drag to resize the panes")).fetchSemanticsNodes().single().boundsInRoot; dragOn(edge.center.x, edge.center.y, 0f, 40f); looked(); shotAll("panes-sized")
        val now = rule.onAllNodes(named("Drag to resize the panes")).fetchSemanticsNodes().single().boundsInRoot; check(now.center.y in edge.center.y + 15..edge.center.y + 42) { "$edge then $now" }
        // What somebody else puts there shows by itself.
        File(spot, "Garden/Aphids.txt").writeText("x"); changed(); until("new file") { texts("Aphids.txt").isNotEmpty() }
        // Carried from one pane to the empty room of the other.
        val from = at("Lake.jpg"); touch(0, from.x, from.y); idle(700); val room = now.bottom + 60
        for (i in 1..8) touch(2, from.x + i, from.y + 5f * i); for (i in 1..8) touch(2, from.x + 8 + (1100f - from.x - 8) * i / 8, from.y + 40 + (room - from.y - 40) * i / 8); idle(400); shotAll("panes-carry"); touch(1, 1100f, room)
        until("dropped") { File(spot, "Garden/Lake.jpg").exists() }; check(!File(spot, "Lake.jpg").exists()); looked()
        // A picture in the lower one leaves the upper one alone.
        click(text("Lake.jpg")); idle(900); check(app.ui.overlays.size == 1); app.ui.closeAll(); looked()
        at("Lake.jpg").let { mouse(it.x, it.y, right) }; click(text("View in this pane")); looked(); shotAll("panes-viewer"); check(texts("Recipes").isNotEmpty() && texts("Seed list.pdf").isEmpty()); key(KeyEvent.KEYCODE_ESCAPE); looked(); check(texts("Seed list.pdf").isNotEmpty())
        click(named("Close this pane")); looked(); check(texts("Seed list.pdf").isEmpty() && texts("Recipes").isNotEmpty())
        // Files and folders picked with Ctrl, then the keys.
        at("Hills.jpg").let { mouse(it.x, it.y, meta = ctrl) }; at("Recipes").let { mouse(it.x, it.y, meta = ctrl) }; check(hasOne(text("2 picked"))); shotAll("mouse-picked"); check(app.ui.overlays.isEmpty())
        key(KeyEvent.KEYCODE_ESCAPE); check(!hasOne(text("2 picked"))); key(KeyEvent.KEYCODE_A, ctrl); check(hasOne(text("4 picked"))) { "all: " + listOf("3 picked", "5 picked", "2 picked").filter { hasOne(text(it)) } }
        key(KeyEvent.KEYCODE_ESCAPE); at("Hills.jpg").let { mouse(it.x, it.y, meta = ctrl) }; at("Recipes").let { mouse(it.x, it.y, meta = ctrl) }; key(KeyEvent.KEYCODE_C, ctrl); check(hasOne(text("2 to copy"))); at("Garden").let { mouse(it.x, it.y) }; looked(); key(KeyEvent.KEYCODE_V, ctrl)
        until("copied") { File(spot, "Garden/Hills.jpg").exists() && File(spot, "Garden/Recipes").isDirectory }; check(File(spot, "Hills.jpg").exists() && File(spot, "Recipes").isDirectory); looked()
        key(KeyEvent.KEYCODE_DEL); looked(); check(texts("Seed list.pdf").isEmpty() && app.model.focusedTab.url == "https://a.test/")
        at("Hills.jpg").let { mouse(it.x, it.y, meta = ctrl) }; key(KeyEvent.KEYCODE_F2); check(app.ui.overlays.size == 1); app.ui.closeAll(); looked()
        at("Recipes").let { mouse(it.x, it.y, meta = ctrl) }; key(KeyEvent.KEYCODE_FORWARD_DEL); check(hasOne(text("Delete 2 files and folders?"))); shotAll("mouse-delete"); click(text("Delete")); until("gone") { !File(spot, "Hills.jpg").exists() && !File(spot, "Recipes").exists() }; looked()
        // Ctrl and the wheel changes the grid, not the page.
        val g = at("Garden"); val zoom = app.settings.gridCols["downloads"]; mouse(g.x, g.y, meta = ctrl, turn = -1f); mouse(g.x, g.y, meta = ctrl, turn = -1f); val more = app.settings.gridCols["downloads"]!!; check(more > (zoom ?: 2)) { "$zoom then $more" }; looked(); shotAll("mouse-grid-small")
        mouse(g.x, g.y, meta = ctrl, turn = 1f); check(app.settings.gridCols["downloads"] == more - 1)
        // As thin as it gets, with panes in it.
        app.settings.update { gridCols = emptyMap(); dockWidth = 150 }; looked(); shotAll("panes-thin"); app.settings.update { downloadGrid = false; themeMode = 2 }; looked(); shotAll("panes-thin-list"); app.settings.update { downloadGrid = true; dockWidth = 220 }; looked(); shotAll("panes-220")
        click(named("More").let { it and androidx.compose.ui.test.hasClickAction() }); shotAll("panes-thin-menu")
        app.ui.closeAll(); app.dock.close(); app.settings.update { filesPinned = false; dockWidth = 0 }; idle(900)
    }

    /** One long press or mouse drag along [stops], let go at the last. */
    private fun haul(stops: List<androidx.compose.ui.geometry.Offset>, mouse: Boolean, look: String? = null) {
        val v = app.activity.window.decorView; val down = android.os.SystemClock.uptimeMillis()
        val p = arrayOf(android.view.MotionEvent.PointerProperties().apply { id = 0; toolType = if (mouse) android.view.MotionEvent.TOOL_TYPE_MOUSE else android.view.MotionEvent.TOOL_TYPE_FINGER })
        fun e(what: Int, o: androidx.compose.ui.geometry.Offset) {
            val c = arrayOf(android.view.MotionEvent.PointerCoords().apply { x = o.x; y = o.y; pressure = 1f; size = 1f })
            v.dispatchTouchEvent(android.view.MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), what, 1, p, c, 0, if (mouse && what != 1) android.view.MotionEvent.BUTTON_PRIMARY else 0, 1f, 1f, 0, 0, if (mouse) android.view.InputDevice.SOURCE_MOUSE else android.view.InputDevice.SOURCE_TOUCHSCREEN, 0)); idle(16)
        }
        e(0, stops[0]); if (!mouse) idle(700)
        for (i in 1 until stops.size) for (k in 1..10) e(2, stops[i - 1] + (stops[i] - stops[i - 1]) * (k / 10f))
        idle(400); look?.let { shotAll(it) }; e(1, stops.last()); idle(500)
    }

    /** The box a mouse draws from an empty spot, with files picked before it, off a file, and past the edge of a long folder. */
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun pickBox() {
        ready(); allow(); many(); app.model.newTab(secure = false, url = "https://a.test/").title = "A test page"; app.settings.update { filesPinned = true; dockWidth = 440; gridCols = mapOf("downloads" to 4) }; idle(900)
        fun o(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(x, y)
        fun count() = (0..70).firstOrNull { hasOne(text("$it picked")) } ?: 0
        app.openDownloads(); until("listed") { texts("Garden").isNotEmpty() && texts("Manual.pdf").isNotEmpty() }; looked()
        // From the room under the files up over two of the three.
        val row = listOf("Lake.jpg", "Hills.jpg", "Manual.pdf").map { at(it) }.sortedBy { it.x }; val under = row[0].y + 60
        haul(listOf(o(row[1].x + 20, under), o(row[0].x, row[0].y - 20)), mouse = true, look = "box-two"); check(count() == 2) { "two: ${count()}" }; shotAll("box-after")
        // Up over everything, folders too, and back again: only what's still in it stays, with what was picked before.
        haul(listOf(o(row[2].x + 20, under), o(row[2].x - 5, row[0].y - 20)), mouse = true); check(count() == 3) { "joined: ${count()}" }
        key(KeyEvent.KEYCODE_ESCAPE); looked(); check(count() == 0)
        haul(listOf(o(row[2].x + 20, under), o(row[0].x, at("Garden").y - 20)), mouse = true, look = "box-all"); check(count() == 5) { "all: ${count()}" }; key(KeyEvent.KEYCODE_ESCAPE); looked()
        haul(listOf(o(row[2].x + 20, under), o(row[0].x, at("Garden").y - 20), o(row[2].x + 10, row[2].y)), mouse = true); check(count() == 1) { "shrunk: ${count()}" }; key(KeyEvent.KEYCODE_ESCAPE); looked()
        // A finger there scrolls as ever, and on a file the mouse carries it.
        haul(listOf(o(row[2].x + 20, under), o(row[0].x, row[0].y)), mouse = false); check(count() == 0) { "a finger draws no box" }
        app.ui.closeAll(); app.dock.close(); idle(900)
        // A long folder: held at the bottom edge it scrolls along, and what went out of view stays picked.
        app.openFiles(); until("places") { texts("DCIM").isNotEmpty() }; click(text("DCIM")); until("in") { texts("Camera").isNotEmpty() }; click(text("Camera")); until("photos") { texts("Shot 59.jpg").isNotEmpty() }; looked()
        val first = texts("Shot 59.jpg").first().boundsInRoot; val left = 1280f - 440f + 8f
        haul(listOf(o(left, first.top - 60), o(1200f, 792f)), mouse = true, look = "box-scrolls"); for (i in 0 until 40) if (count() == 0) mouse(1100f, 400f, turn = 3f); looked(); val some = count(); check(some > 24) { "scrolled along: $some" }; shotAll("box-scrolled")
        app.ui.closeAll(); app.dock.close(); app.settings.update { filesPinned = false; dockWidth = 0 }; idle(900)
    }

    /** Several panes come back as they were left: after closing the panel, and after the app was away. */
    private fun keptPanes(name: String) {
        ready(); allow(); many(); app.openDownloads(); until("listed") { texts("Garden").isNotEmpty() }; looked()
        fun edge() = rule.onAllNodes(named("Drag to resize the panes")).fetchSemanticsNodes().map { it.boundsInRoot.top }
        // One pane alone starts at the top as ever.
        click(text("Garden").let { it and androidx.compose.ui.test.hasClickAction() }); until("in") { texts("Seed list.pdf").isNotEmpty() }; app.ui.closeAll(); idle(900); app.openDownloads(); until("top") { texts("Lake.jpg").isNotEmpty() }; looked(); check(edge().isEmpty())
        click(named("More of Garden").let { m -> if (rule.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()) m else named("More") and androidx.compose.ui.test.hasClickAction() }); click(text("Open below")); until("below") { texts("Seed list.pdf").isNotEmpty() }; looked()
        val was = edge(); check(was.size == 1); shotAll("kept-before-$name")
        app.ui.closeAll(); idle(900); check(edge().isEmpty()); check("Garden" in app.settings.filePanes) { app.settings.filePanes }
        app.openDownloads(); until("back") { texts("Seed list.pdf").isNotEmpty() && texts("Lake.jpg").isNotEmpty() }; looked(); check(edge() == was) { "${edge()} was $was" }; shotAll("kept-after-$name")
        // Asked for the phone's files, the first pane shows them and the other stays.
        app.ui.closeAll(); idle(900); app.openFiles(); until("phone") { texts("DCIM").isNotEmpty() }; looked(); check(texts("Seed list.pdf").isNotEmpty() && edge().size == 1); shotAll("kept-files-$name")
        click(text("DCIM").let { it and androidx.compose.ui.test.hasClickAction() }); until("dcim") { texts("Camera").isNotEmpty() }; app.ui.closeAll(); idle(900)
        // The app was away meanwhile, and one of the folders with it.
        val left = app.settings.filePanes; check("DCIM" in left && "Garden" in left) { left }; File(disk, "DCIM").renameTo(File(disk, "Pictures old"))
        act = Robolectric.buildActivity(MainActivity::class.java).setup().get(); idle(2500); app.ui.closeAll(); idle(); check(app.settings.filePanes == left)
        app.openDownloads(); until("again") { texts("Seed list.pdf").isNotEmpty() && texts("Documents").isNotEmpty() }; looked(); check(edge().size == 1); shotAll("kept-restart-$name")
        // Closed by hand, a pane stays closed.
        click(named("Close this pane")); looked(); check(edge().isEmpty()); app.ui.closeAll(); idle(900); check(app.settings.filePanes.isEmpty()); app.openDownloads(); until("one") { texts("Lake.jpg").isNotEmpty() }; looked(); check(edge().isEmpty()); app.ui.closeAll(); idle(900)
    }
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun keptTablet() = keptPanes("tablet")
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi") fun keptPhone() = keptPanes("phone")

    /** What's above the files stays put while they scroll and while a folder opens or closes, with the buttons for what's picked. */
    private fun sticky(name: String) {
        ready(); allow(); many(); if (name == "phone") app.settings.update { themeMode = 2 }; app.openFiles(); until("listed") { texts("DCIM").isNotEmpty() }; looked()
        // The buttons, the places and the path. Only one of each, however many folders show.
        fun stays() = listOf(named("New folder"), named("Favourites")).map { m -> rule.onAllNodes(m and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNodes().also { check(it.size == 1) { "${it.size} on $name" } }.single().boundsInRoot }
        val was = stays()
        fun into(t: String, look: String? = null) {
            rule.runOnUiThread { rule.onAllNodes(text(t) and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNodes().first().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!.invoke() }
            for (i in 0 until 60) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(16); if (i % 4 == 0) Thread.sleep(3); if (i == 10 && look != null) shotAll("sticky-$look-$name", 0); check(stays() == was) { "moved in frame $i: ${stays()} was $was" } }
            looked()
        }
        into("DCIM", "in"); into("Camera"); until("photos") { texts("Shot 59.jpg").isNotEmpty() }; looked(); check(stays() == was)
        scrollTo("file:" + File(disk, "DCIM/Camera/Shot 30.jpg").path); check(stays() == was && texts("Shot 59.jpg").isEmpty() && texts("Camera").isNotEmpty()) { "scrolled away" }; shotAll("sticky-scrolled-$name")
        // Picked far down the list, and deleted without scrolling back up.
        rule.runOnUiThread { rule.onAllNodes(text("Shot 30.jpg")).fetchSemanticsNodes().first { androidx.compose.ui.semantics.SemanticsActions.OnLongClick in it.config }.config[androidx.compose.ui.semantics.SemanticsActions.OnLongClick].action!!.invoke() }; looked()
        check(hasOne(text("1 picked")) && hasOne(named("Delete picked"))); shotAll("sticky-picked-$name"); click(named("Delete picked")); looked(); shotAll("sticky-delete-$name"); check(hasOne(text("Delete"))) { "it should ask" }
        click(text("Cancel")); looked(); click(named("Stop picking")); looked(); check(stays() == was)
        // Under the finger only the files and the words move, and back again.
        swipe(top(), 0.8f, null); check(stays() == was) { "moved with the finger" }; check(texts("Shot 30.jpg").isNotEmpty()); shotAll("sticky-back-$name", 0)
        rule.runOnUiThread { top().dispatchOnBackCancelled() }; looked(); check(stays() == was && texts("Shot 30.jpg").isNotEmpty())
        swipe(top(), 0.8f, true); check(stays() == was && texts("Shot 30.jpg").isEmpty() && texts("Camera").isNotEmpty()); shotAll("sticky-out-$name")
        app.ui.closeAll(); idle(900)
    }
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun stickyTablet() = sticky("tablet")
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-xhdpi") fun stickyPhone() = sticky("phone")
    /** Held sideways there's less room: only the name and the buttons stay. */
    @Test @Config(sdk = [35], qualifiers = "w800dp-h360dp-land-mdpi") fun stickySideways() {
        ready(); allow(); many(); app.openFiles(); until("listed") { texts("DCIM").isNotEmpty() }; click(text("DCIM")); until("in") { texts("Camera").isNotEmpty() }; click(text("Camera")); idle(1500); looked(); shotAll("sticky-sideways")
        scrollTo("file:" + File(disk, "DCIM/Camera/Shot 30.jpg").path); check(hasOne(named("New folder")) && !hasOne(named("Favourites"))); shotAll("sticky-sideways-scrolled"); app.ui.closeAll(); idle(900)
    }

    /** Several picked files and folders carried together: to a folder, to another pane and out to a page; and the tick on a group. */
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun together() {
        ready(); allow(); app.model.newTab(secure = false, url = "https://a.test/").title = "A test page"; app.settings.update { filesPinned = true; dockWidth = 440; gridCols = mapOf("downloads" to 4) }; idle(900)
        for (n in listOf("One.txt", "Two.txt", "Three.txt")) app.host.downloads.saveBytes("", n, "text/plain", ByteArray(900)); until("three") { File(spot, "Three.txt").exists() }
        app.openDownloads(); until("listed") { texts("Garden").isNotEmpty() && texts("Two.txt").isNotEmpty() }; looked()
        fun pick(t: String) = at(t).let { mouse(it.x, it.y, meta = ctrl) }
        // The tick on a heading: some, all, none.
        check(rule.onAllNodes(named("Pick all of Today")).fetchSemanticsNodes().isEmpty()) { "no tick until something is picked" }
        pick("One.txt"); looked(); shotAll("ticks-some"); click(named("Pick all of Today")); looked(); shotAll("ticks-all")
        val all = names().keys.count { it.startsWith("/") }; check(hasOne(text("$all picked"))) { "all of today should be $all" }
        click(named("Pick all of Today")); looked(); check(!hasOne(text("$all picked")) && rule.onAllNodes(named("Pick all of Today")).fetchSemanticsNodes().isEmpty())
        // Two files, held by finger on one that's picked, dropped on a folder.
        pick("One.txt"); pick("Two.txt"); check(hasOne(text("2 picked")))
        haul(listOf(at("Two.txt"), at("Two.txt") + androidx.compose.ui.geometry.Offset(30f, 30f), at("Recipes")), mouse = false, look = "together-carry")
        until("both in") { File(spot, "Recipes/One.txt").exists() && File(spot, "Recipes/Two.txt").exists() }; check(!File(spot, "One.txt").exists() && File(spot, "Three.txt").exists()); looked(); check(!hasOne(text("2 picked")))
        // A file and a folder, by mouse with no hold, into the folder that's open in the pane below.
        at("Garden").let { mouse(it.x, it.y, right) }; click(text("Open below")); until("below") { texts("Seed list.pdf").isNotEmpty() }; looked()
        pick("Three.txt"); pick("Recipes"); check(hasOne(text("2 picked")))
        val edge = rule.onAllNodes(named("Drag to resize the panes")).fetchSemanticsNodes().single().boundsInRoot
        haul(listOf(at("Recipes"), androidx.compose.ui.geometry.Offset(1100f, edge.bottom + 60)), mouse = true, look = "together-panes")
        until("moved over") { File(spot, "Garden/Three.txt").exists() && File(spot, "Garden/Recipes/One.txt").exists() }; check(!File(spot, "Recipes").exists()); looked()
        // Never into itself: the folder's own pane doesn't light up, and nothing moves.
        haul(listOf(at("Garden"), androidx.compose.ui.geometry.Offset(1100f, edge.bottom + 60)), mouse = true, look = "together-self"); looked(); check(File(spot, "Garden/Recipes/One.txt").exists() && !File(spot, "Garden/Garden").exists())
        click(named("Close this pane")); looked()
        // Out of the panel, onto the page: every picked file goes in one drag.
        pick("Lake.jpg"); pick("Hills.jpg")
        val d = app.host.downloads; val clip = com.zr.securify.web.OwnFiles.clip("2 files", listOf("/Lake.jpg", "/Hills.jpg").map { "image/jpeg" to d.contentUri(names()[it]!!["id"] as String)!! })
        check(clip.itemCount == 2 && com.zr.securify.web.OwnFiles.isOne(clip.description) && com.zr.securify.web.OwnFiles.typeOf(clip, 1) == "image/jpeg")
        haul(listOf(at("Lake.jpg"), androidx.compose.ui.geometry.Offset(300f, 400f)), mouse = true); looked(); shotAll("together-out"); check(File(spot, "Lake.jpg").exists() && File(spot, "Hills.jpg").exists())
        key(KeyEvent.KEYCODE_ESCAPE); looked()
        // The same folder reached as a place on the phone: it knows it's there already.
        val far = "file:" + File(disk, "Download/secur-ify").apply { mkdirs(); File(this, "Garden/2026").mkdirs() }.path
        check(ask("folderPut", "folder" to "Garden", "to" to "$far/Garden/2026", "copy" to false) == false && File(spot, "Garden/Three.txt").exists()) { "a folder went into itself" }
        check(ask("downloadMove", "id" to names()["/Lake.jpg"]!!["id"], "folder" to far) == true && File(spot, "Lake.jpg").exists() && !File(disk, "Download/secur-ify/Lake.jpg").exists()) { "it was there already" }
        check(ask("downloadMove", "id" to "$far/Garden", "folder" to "Garden/2026") == false && File(disk, "Download/secur-ify/Garden/2026").exists()) { "the phone's side went into itself" }
        app.ui.closeAll(); app.dock.close(); app.settings.update { filesPinned = false; dockWidth = 0 }; idle(900)
    }

    /** The same on a phone, where the panel is a window of its own. */
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-xhdpi") fun panesPhone() {
        ready(); app.openDownloads(); until("listed") { texts("Garden").isNotEmpty() }; looked()
        click(named("More").let { it and androidx.compose.ui.test.hasClickAction() }); shotAll("panes-phone-menu"); click(text("Open below")); until("below") { texts("Seed list.pdf").isNotEmpty() }; looked(); shotAll("panes-phone")
        app.settings.update { themeMode = 2 }; looked(); shotAll("panes-phone-dark"); app.ui.closeAll(); idle(900)
    }

    /** The viewer from the keyboard: over the whole screen, in a pane, and in the panel's own window on a phone. */
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun viewKeys() {
        ready(); allow(); many(); app.openFiles(); until("listed") { texts("DCIM").isNotEmpty() }; click(text("DCIM")); until("in") { texts("Camera").isNotEmpty() }; click(text("Camera")); until("photos") { texts("Shot 59.jpg").isNotEmpty() }; looked()
        fun at(): Int = (1..60).firstOrNull { hasOne(text("$it of 54")) } ?: 0
        click(text("Shot 59.jpg")); idle(900); looked(); val first = at(); check(first > 0) { "no viewer" }
        fun press(what: String, code: Int, want: Int, meta: Int = 0) { key(code, meta); looked(); check(at() == want) { "$what: ${at()}, not $want" } }
        press("right", KeyEvent.KEYCODE_DPAD_RIGHT, first + 1); press("page down", KeyEvent.KEYCODE_PAGE_DOWN, first + 2); press("media next", KeyEvent.KEYCODE_MEDIA_NEXT, first + 3); press("left", KeyEvent.KEYCODE_DPAD_LEFT, first + 2); shotAll("keys-next")
        // Quick presses add up.
        for (i in 1..3) for (a in 0..1) act.dispatchKeyEvent(KeyEvent(0, 0, a, KeyEvent.KEYCODE_DPAD_RIGHT, 0)); looked(); check(at() == first + 5) { "three at once: ${at()}" }
        press("end", KeyEvent.KEYCODE_MOVE_END, 54); press("past the end", KeyEvent.KEYCODE_DPAD_RIGHT, 54); press("home", KeyEvent.KEYCODE_MOVE_HOME, 1); press("before the first", KeyEvent.KEYCODE_DPAD_LEFT, 1)
        key(KeyEvent.KEYCODE_EQUALS); key(KeyEvent.KEYCODE_EQUALS); shotAll("keys-zoom"); press("zoomed", KeyEvent.KEYCODE_DPAD_RIGHT, 2); key(KeyEvent.KEYCODE_DPAD_LEFT); key(KeyEvent.KEYCODE_0); key(KeyEvent.KEYCODE_R); looked(); shotAll("keys-turned")
        // Under a sheet the keys aren't the viewer's.
        app.openShortcuts(); looked(); check(hasOne(text("Next picture or video"))); val was = at(); key(KeyEvent.KEYCODE_DPAD_RIGHT); looked(); key(KeyEvent.KEYCODE_ESCAPE); looked(); check(at() == was) { "moved under a sheet" }
        key(KeyEvent.KEYCODE_ESCAPE); looked(); idle(900); check(at() == 0 && texts("Camera").isNotEmpty()) { "Escape closes it" }; app.ui.closeAll(); idle(900)
        // In a pane beside the page, only once it was touched.
        app.model.newTab(secure = false, url = "https://a.test/").title = "A test page"; app.settings.update { filesPinned = true; dockWidth = 440; gridCols = mapOf("downloads" to 4) }; idle(900); app.openDownloads(); until("dock") { texts("Lake.jpg").isNotEmpty() }; looked()
        at("Lake.jpg").let { mouse(it.x, it.y, right) }; click(text("View in this pane")); looked(); fun small() = (1..2).firstOrNull { hasOne(text("$it of 2")) } ?: 0
        val one = small(); check(one > 0) { "not in the pane" }; val go = if (one == 1) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT; val back = if (one == 1) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
        app.dock.hasBack = true; key(go); looked(); check(small() == 3 - one) { "in the pane: ${small()}" }; app.dock.hasBack = false; key(back); looked(); check(small() == 3 - one) { "the page was touched last" }
        app.dock.hasBack = true; key(KeyEvent.KEYCODE_ESCAPE); looked(); check(small() == 0 && texts("Garden").isNotEmpty()); app.dock.close(); app.settings.update { filesPinned = false; dockWidth = 0; gridCols = emptyMap() }; idle(900)
    }
    /** A video's own keys. Nothing plays here, so it's what the viewer says it did. */
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun viewKeysVideo() {
        ready(); rule.runOnUiThread { kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch { app.showViewer(listOf(com.zr.securify.ui.ViewerItem("v", "Clip.mp4", path = "/none/Clip.mp4", video = true), com.zr.securify.ui.ViewerItem("p", "Still.jpg", path = "/none/Still.jpg")), 0) } }; idle(1200); check(hasOne(text("1 of 2"))) { "no viewer" }
        fun says(code: Int, vararg what: String, meta: Int = 0) { for (a in 0..1) act.dispatchKeyEvent(KeyEvent(0, 0, a, code, 0, meta)); idle(200); check(what.any { hasOne(text(it)) }) { "${what.first()} not said" }; idle(1200) }
        says(KeyEvent.KEYCODE_M, "Muted", "Sound on"); says(KeyEvent.KEYCODE_L, "+10s"); says(KeyEvent.KEYCODE_DPAD_LEFT, "-10s", meta = KeyEvent.META_SHIFT_ON); says(KeyEvent.KEYCODE_SPACE, "Playing", "Paused"); check(hasOne(text("1 of 2")))
        key(KeyEvent.KEYCODE_DPAD_RIGHT); looked(); check(hasOne(text("2 of 2"))) { "the next one" }; key(KeyEvent.KEYCODE_SPACE); key(KeyEvent.KEYCODE_ESCAPE); looked(); idle(900); check(!hasOne(text("2 of 2"))) { "Escape closes it" }
    }
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi") fun viewKeysPhone() {
        ready(); app.openDownloads(); until("listed") { texts("Lake.jpg").isNotEmpty() }; looked(); fun small() = (1..2).firstOrNull { hasOne(text("$it of 2")) } ?: 0
        rule.runOnUiThread { rule.onAllNodes(named("More") and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNodes().filter { it.boundsInRoot.top > texts("Today").first().boundsInRoot.top }.first().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!.invoke() }; idle(900); click(text("View in this pane")); looked()
        val one = small(); check(one > 0) { "not in the pane" }; rule.runOnUiThread { app.keys.onFileKey(KeyEvent(KeyEvent.ACTION_DOWN, if (one == 1) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT)) }; looked(); check(small() == 3 - one) { "${small()}" }; app.ui.closeAll(); idle(900)
    }

    /** The wheel in the viewer: bigger where the mouse is, and along the strip of pictures. */
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun wheel() {
        ready(); allow(); for (i in 10..59) File(disk, "DCIM/Camera/Shot $i.jpg").writeBytes(picture(0xFF000000.toInt() or (i * 40503 * 77), 0xFFF2C38A.toInt()))
        app.openFiles(); until("listed") { texts("DCIM").isNotEmpty() }; click(text("DCIM")); until("in") { texts("Camera").isNotEmpty() }; click(text("Camera")); until("photos") { texts("Bridge.jpg").isNotEmpty() || texts("Shot 59.jpg").isNotEmpty() }; looked()
        val one = texts("Bridge.jpg").ifEmpty { texts("Shot 59.jpg") }.first(); mouse(one.boundsInRoot.center.x, one.boundsInRoot.center.y); idle(900); looked(); shotAll("wheel-0"); check(app.ui.overlays.any { it.kind == OverlayKind.SCREEN })
        mouse(400f, 300f, turn = 1f); mouse(400f, 300f, turn = 1f); mouse(400f, 300f, turn = 1f); shotAll("wheel-in"); for (i in 0 until 6) mouse(400f, 300f, turn = -1f); shotAll("wheel-out")
        for (i in 0 until 8) mouse(640f, 760f, turn = -1f); looked(); shotAll("wheel-strip"); mouse(640f, 400f, right); shotAll("wheel-menu"); app.ui.closeAll(); idle(900)
    }

    /** A download shows what it is first, takes another name, and goes to the folder for its kind. */
    private fun asks(name: String) {
        ready(); fun go(n: String, mime: String, body: ByteArray) = rule.runOnUiThread { app.host.downloads.start("", "data:$mime;base64," + android.util.Base64.encodeToString(body, android.util.Base64.NO_WRAP), null, "attachment; filename=\"$n\"", mime, -1, null) }
        go("IMG_2071.jpg", "image/jpeg", fine(1200, 800)); until("asked") { hasOne(text("1200 × 800")) }; looked(); shotAll("ask-$name"); check(!File(spot, "IMG_2071.jpg").exists() && names()["/IMG_2071.jpg"] == null)
        rule.runOnUiThread { rule.onAllNodes(androidx.compose.ui.test.hasSetTextAction()).fetchSemanticsNodes().first().config[androidx.compose.ui.semantics.SemanticsActions.SetText].action!!.invoke(androidx.compose.ui.text.AnnotatedString("Bridge at dawn")) }; idle(300); shotAll("ask-$name-named")
        click(text("Download")); until("saved") { File(spot, "Bridge at dawn.jpg").exists() }; idle(900); check(app.ui.overlays.isEmpty() && app.asks.isEmpty()); check(size(File(spot, "Bridge at dawn.jpg")).first == 1200)
        // The name typed last, with the date and time, once that's ticked.
        go("IMG_2072.jpg", "image/jpeg", fine(900, 600)); until("asked for another") { hasOne(text("900 × 600")) }; check(hasOne(text("IMG_2072.jpg")) && app.settings.lastName == "Bridge at dawn" && !app.settings.nameAgain) { app.settings.lastName }
        click(text("Use the last name")); looked(); shotAll("ask-$name-again"); click(text("Download")); until("saved again") { spot.listFiles()!!.any { Regex("Bridge at dawn \\d{4}-\\d\\d-\\d\\d \\d\\d-\\d\\d-\\d\\d\\.jpg").matches(it.name) } }; idle(900); check(app.settings.nameAgain && app.settings.lastName == "Bridge at dawn")
        app.settings.update { nameAgain = false }
        // Several at once share one panel, and closing it starts none of them.
        go("a.zip", "application/zip", ByteArray(90_000)); go("b.pdf", "application/pdf", ByteArray(3_000)); until("two") { hasOne(text("Download 2 files?")) }; looked(); shotAll("ask-$name-two"); app.ui.closeAll(); looked(); check(app.asks.isEmpty() && names().keys.none { it == "/a.zip" || it == "/b.pdf" })
        // Folders by kind, and no question once that's off.
        app.settings.update { kindSort = true; downloadAsk = false; themeMode = 2 }; app.model.applyPrefs(); go("c.zip", "application/zip", ByteArray(900)); go("d.png", "image/png", picture(1, 2)); until("sorted") { File(spot, "Zip files/c.zip").exists() && File(spot, "Pictures/d.png").exists() }; check(app.ui.overlays.isEmpty() && "Zip files/c.zip" in names()) { names().keys }
        app.settings.update { downloadAsk = true }; app.model.applyPrefs(); go("e.zip", "application/zip", ByteArray(2_400_000)); until("asked again") { hasOne(text("Zip files")) }; looked(); shotAll("ask-$name-dark"); click(text("Download")); until("in its folder") { File(spot, "Zip files/e.zip").exists() }; idle(900)
        check(File(act.filesDir, "downloads").listFiles()!!.none { it.name.endsWith(".part") }) { "something was left behind" }
        app.settings.update { kindSort = false }; app.model.applyPrefs(); app.ui.closeAll(); idle(900)
    }
    /** WebP goes to pages as JPG, with white where it was see-through, unless that's off or it moves. */
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi") fun webpUploads() {
        ready(); val b = Bitmap.createBitmap(60, 40, Bitmap.Config.ARGB_8888); Canvas(b).drawRect(30f, 0f, 60f, 40f, android.graphics.Paint().apply { color = 0xFFCC2020.toInt() })
        val webp = java.io.ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.WEBP_LOSSLESS, 100, it) }.toByteArray(); check(com.zr.securify.web.ToJpg.isWebp(webp))
        app.host.downloads.saveBytes("", "Leaf.webp", "image/webp", webp); app.host.downloads.saveBytes("", "Lake.png", "image/png", house(90, 70, see = true)); until("saved") { File(spot, "Leaf.webp").exists() && File(spot, "Lake.png").exists() }; idle(900)
        (androidx.core.content.FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as MutableMap<*, *>).clear()
        fun sent(jpg: Boolean): List<Pair<String?, ByteArray>> { var r: List<android.net.Uri>? = null; app.host.media.shrinkForUpload(listOf("Leaf.webp", "Lake.png").map { app.host.downloads.contentUri(it)!! }, shrink = false, jpg = jpg) { r = it }; until("ready") { r != null }; return r!!.map { u -> u.lastPathSegment to act.contentResolver.openInputStream(u)!!.use { it.readBytes() } } }
        val (leaf, lake) = sent(true); check(leaf.first!!.endsWith("Leaf.jpg") && leaf.second[0] == 0xFF.toByte() && leaf.second[1] == 0xD8.toByte()) { leaf.first!! }; check(lake.first!!.endsWith("Lake.png"))
        val out = android.graphics.BitmapFactory.decodeByteArray(leaf.second, 0, leaf.second.size); check(out.width == 60 && out.height == 40); val p = out.getPixel(5, 20); check(android.graphics.Color.red(p) > 245 && android.graphics.Color.green(p) > 245 && android.graphics.Color.blue(p) > 245) { Integer.toHexString(p) }; check(android.graphics.Color.red(out.getPixel(50, 20)) > 150)
        check(sent(false)[0].second.contentEquals(webp)) { "it should go as it is" }; check(com.zr.securify.web.Prefs.webpToJpg)
        app.settings.update { webpToJpg = false }; app.model.applyPrefs(); check(!com.zr.securify.web.Prefs.webpToJpg); app.settings.update { webpToJpg = true }; app.model.applyPrefs(); app.ui.closeAll(); idle(900)
    }
    /** Always smaller: a photo, a screenshot that could be see-through but isn't, one that is, and a moving one; and the choice in Settings. */
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-xhdpi") fun smallerUploads() {
        ready(); val up = com.zr.securify.web.UploadPicture
        // Grain, like a camera's: flat colours are smaller as PNG and would rightly be left alone.
        val r = java.util.Random(4); val photo = Bitmap.createBitmap(600, 400, Bitmap.Config.ARGB_8888)
        fun v(b: Int) = (b + r.nextInt(24)).coerceIn(0, 255)
        photo.setPixels(IntArray(600 * 400) { i -> android.graphics.Color.rgb(v(i % 600 / 3), v(i / 600 / 2), v(90)) }, 0, 600, 0, 0, 600, 400)
        fun file(b: Bitmap, f: Bitmap.CompressFormat, q: Int) = java.io.ByteArrayOutputStream().also { b.compress(f, q, it) }.toByteArray()
        val jpg = file(photo, Bitmap.CompressFormat.JPEG, 98); val png = file(photo, Bitmap.CompressFormat.PNG, 100)
        fun jpeg(b: ByteArray) = b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte()
        val low = up.make(jpg, "image/jpeg", true, true, 30)!!; val high = up.make(jpg, "image/jpeg", true, true, 90)!!; check(low.bytes.size < high.bytes.size && high.bytes.size < jpg.size && jpeg(low.bytes)) { "${low.bytes.size} ${high.bytes.size} ${jpg.size}" }
        check(up.make(jpg, "image/jpeg", false, true) == null) { "off leaves it alone" }
        check(up.make(png, "image/png", true, true, 75)?.let { it.end == "jpg" && it.bytes.size < png.size } == true) { "a screenshot is not see-through" }
        photo.setPixel(5, 5, 0); val hole = file(photo, Bitmap.CompressFormat.PNG, 100); check(up.make(hole, "image/png", true, true, 75) == null) { "see-through parts are kept" }; check(up.make(hole, "image/png", true, false, 75)?.end == "webp")
        check(up.make("GIF89a".toByteArray() + ByteArray(90), "image/png", true, true) == null)
        app.ui.launch { app.ui.screen<Unit>(area = com.zr.securify.data.ThemeArea.SETTINGS) { SettingsScreen() } }; idle(1500)
        rule.runOnUiThread { rule.onAllNodes(text("Browsing") and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNodes().last().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!.invoke() }; idle(1200)
        rule.onNode(text("Always")).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.RequestFocus); idle(500); click(text("Always")); idle(600); check(app.settings.shrinkAlways && app.settings.shrinkUploads && com.zr.securify.web.Prefs.shrinkAlways); shotAll("smaller-always")
        click(text("Off") and androidx.compose.ui.test.hasAnySibling(text("Always"))); idle(600); check(!app.settings.shrinkUploads && !app.settings.shrinkAlways)
        app.settings.update { shrinkUploads = true }; app.model.applyPrefs(); app.ui.closeAll(); idle(900)
    }
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-xhdpi") fun asksPhone() = asks("phone")
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun asksTablet() = asks("tablet")

    /** Folders with what's in them on the front, and favourites from both places, which follow what they stand for. */
    private fun fronts(name: String) {
        ready(); allow(); val cam = File(disk, "DCIM/Camera"); File(cam, "House.jpg").writeBytes(house(900, 720)); File(cam, "Bridge.jpg").delete()
        for ((d, n) in listOf("Pictures/Trips" to 1, "Pictures/Family" to 2, "Pictures/Garden" to 3, "Pictures/Work" to 0)) { File(disk, d).mkdirs(); for (i in 0 until n) File(disk, "$d/$i.jpg").writeBytes(picture(listOf(0xFFB5432A, 0xFF2A8AB5, 0xFF7A9E2E)[i].toInt(), 0xFFF2E3A8.toInt())) }
        if (name == "phone") app.settings.update { themeMode = 2 }
        app.openFiles(); until("listed") { texts("DCIM").isNotEmpty() }; looked(); looked(); shotAll("front-$name-root")
        click(text("Pictures")); until("in") { texts("Family").isNotEmpty() }; looked(); looked(); shotAll("front-$name"); app.settings.update { downloadGrid = false }; looked(); shotAll("front-$name-list"); app.settings.update { downloadGrid = true }; idle(900)
        app.settings.update { favFiles = listOf("file:${disk.path}/Pictures/Family/", "file:${cam.path}/House.jpg", "dl:Garden/", "dl:Lake.jpg", "file:${disk.path}/gone.jpg") }
        click(named("Favourites")); until("favourites") { texts("Lake.jpg").isNotEmpty() && texts("Family").isNotEmpty() }; looked(); looked(); shotAll("front-$name-favourites"); check(texts("Garden").isNotEmpty() && texts("House.jpg").isNotEmpty() && texts("gone.jpg").isEmpty())
        // Renamed and moved, they're still favourites; deleted, they're not.
        check(ask("downloadMove", "id" to "file:${cam.path}/House.jpg", "folder" to "file:${disk.path}/Pictures/Family", "name" to "Our house.jpg") == true); check(ask("folderMove", "folder" to "file:${disk.path}/Pictures/Family", "to" to "file:${disk.path}/Pictures/Us") == true)
        check(ask("downloadMove", "id" to names()["/Lake.jpg"]!!["id"], "folder" to "file:${disk.path}/Pictures") == true); ask("folderDelete", "folder" to "Garden"); idle(300)
        val now = app.settings.favFiles; check(now == listOf("file:${disk.path}/Pictures/Us/", "file:${disk.path}/Pictures/Us/Our house.jpg", "file:${disk.path}/Pictures/Lake.jpg", "file:${disk.path}/gone.jpg")) { "$now" }
        looked(); check(texts("Us").isNotEmpty() && texts("Our house.jpg").isNotEmpty() && texts("Garden").isEmpty())
        click(text("Us")); until("opened") { texts("0.jpg").isNotEmpty() && texts("Lake.jpg").isEmpty() }; app.settings.update { favFiles = emptyList() }; click(named("Favourites")); until("none") { texts("No favourites yet").isNotEmpty() }; looked(); shotAll("front-$name-none")
        app.ui.closeAll(); idle(900)
    }
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-xhdpi") fun frontsPhone() = fronts("phone")
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun frontsTablet() = fronts("tablet")

    /** The places are chips that turn into each other on one page, small ones when the panel is, and Back from a favourite goes to the favourites. */
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun places() {
        ready(); allow(); app.settings.update { filesPinned = true; sidePanelWidth = 320; themeMode = 2; favFiles = listOf("file:${disk.path}/DCIM/Camera/", "dl:Garden/") }
        app.openDownloads(); until("listed") { texts("Garden").isNotEmpty() }; looked(); shotAll("place-narrow")
        fun wide(n: String) = rule.onAllNodes(androidx.compose.ui.test.hasContentDescription(n) and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNodes().single().boundsInRoot.width
        for (n in listOf("Downloads", "Phone", "Favourites")) check(wide(n) == 48f) { "$n is ${wide(n)} wide" }
        app.settings.update { sidePanelWidth = 440 }; looked(); check(wide("Downloads") > 100f); check(wide("Phone") == 48f); shotAll("place-wide")
        // One chip opens while the other closes, and there's never a second set of them.
        fun over(to: String, from: String) { val seen = ArrayList<Pair<Float, Float>>(); rule.runOnUiThread { rule.onAllNodes(androidx.compose.ui.test.hasContentDescription(to) and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNodes().single().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!.invoke() }; for (i in 0 until 40) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(16); if (i % 4 == 0) Thread.sleep(5); seen += wide(from) to wide(to); if (i == 7) shotAll("place-$to", 0) }
            check(seen.count { it.second > 52f && it.second < seen.last().second - 4 } >= 2) { "$to: $seen" }; check(seen.last().first == 48f) { "$from stays open: $seen" }; looked() }
        over("Phone", "Downloads"); check(texts("DCIM").isNotEmpty() && texts("Garden").isEmpty()); over("Favourites", "Phone"); check(texts("Camera").isNotEmpty() && texts("Garden").isNotEmpty())
        fun back() { dragOn(1100f, 780f, 0f, 2f); rule.runOnUiThread { act.onBackPressedDispatcher.onBackPressed() }; looked() }
        fun atFavourites() = texts("Camera").isNotEmpty() && texts("Garden").isNotEmpty() && texts("Favourites").isNotEmpty()
        // Straight back to the favourites, from the phone, from Downloads and from deeper in.
        click(text("Camera")); until("camera") { texts("Coast.jpg").isNotEmpty() }; looked(); back(); check(atFavourites()) { "not back at the favourites" }
        click(text("Garden")); until("garden") { texts("Seed list.pdf").isNotEmpty() }; looked(); click(text("2026")); looked(); check(texts("Seed list.pdf").isEmpty()); back(); check(texts("Seed list.pdf").isNotEmpty()); back(); check(atFavourites()) { "not back from Garden" }
        // Gone up by hand, it's an ordinary folder again.
        click(text("Camera")); until("camera") { texts("Coast.jpg").isNotEmpty() }; looked(); click(text("DCIM")); looked(); check(texts("Coast.jpg").isEmpty()); back(); check(texts("Documents").isNotEmpty()) { "should be the phone" }
        // From deep inside to another place, still on the same page.
        click(text("DCIM")); looked(); over("Downloads", "Phone"); check(texts("Garden").isNotEmpty() && texts("Camera").isEmpty()); click(text("Garden")); until("garden") { texts("Seed list.pdf").isNotEmpty() }; looked(); back(); check(texts("Recipes").isNotEmpty())
        app.settings.update { filesPinned = false }; app.ui.closeAll(); idle(900)
    }

    /** Each state of a download has its own icon, drawn here side by side. */
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-xhdpi") fun notificationIcons() {
        start(false); shadowOf(act.application).grantPermissions("android.permission.POST_NOTIFICATIONS")
        val nm = shadowOf(act.getSystemService(android.app.NotificationManager::class.java)); val n = com.zr.securify.web.DownloadNotifier(act) { _, _ -> }
        val b = Bitmap.createBitmap(4 * 120, 230, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(0xFF1B2028.toInt()); val small = HashSet<Int>()
        for ((i, s) in listOf("running", "paused", "done", "failed").withIndex()) {
            n.show("one", "holiday.zip", s, 50, 100, 10, true, null)
            val note = nm.allNotifications.single(); small += note.smallIcon.resId
            c.save(); c.translate(i * 120f + 12, 12f); note.getLargeIcon().loadDrawable(act)!!.apply { setBounds(0, 0, 96, 96); draw(c) }; c.translate(24f, 130f); note.smallIcon.loadDrawable(act)!!.apply { setBounds(0, 0, 48, 48); draw(c) }; c.restore()
        }
        check(small.size == 4) { "$small" }
        File(System.getProperty("shots"), "note-icons.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }

    /**
     * An empty bit of the panel, between the filters and the files, keeps its colour through a step, in and out, but for the moment the shade along the
     * card's edge goes over it. Android's own shadows aren't drawn here, so what those do needs a real screen.
     */
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun stepsDontFlicker() {
        ready(); app.openDownloads(); until("listed") { texts("Garden").isNotEmpty() }; looked()
        val v = act.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); val x = v.width - 14; val y = 252
        fun colour(): Int { v.draw(Canvas(b)); return b.getPixel(x, y) }
        val was = colour()
        fun watch(what: String) { val off = ArrayList<Int>(); for (i in 0 until 45) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(16); if (i % 4 == 0) Thread.sleep(3); if (colour() != was) off += i }; println("OFF $what $off"); check(off.size <= 4 && off.none { it > 24 }) { "$what: another colour in frames $off" } }
        rule.runOnUiThread { rule.onNode(androidx.compose.ui.test.hasText("Garden") and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!.invoke() }; watch("in")
        check(texts("Seed list.pdf").isNotEmpty()); rule.runOnUiThread { act.onBackPressedDispatcher.onBackPressed() }; watch("out")
    }

    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi") fun steppingTablet() = stepping("tablet")
    @Test @Config(sdk = [35], qualifiers = "w411dp-h880dp-port-mdpi") fun steppingPhone() = stepping("phone")

    /** The settings rows for searching and for where downloads go, with their descriptions, on a tall screen so all of them show. */
    @Test @Config(sdk = [35], qualifiers = "w800dp-h1800dp-port-mdpi") fun settingsRowsTablet() = rows("tablet")
    @Test @Config(sdk = [35], qualifiers = "w411dp-h1800dp-port-mdpi") fun settingsRowsPhone() = rows("phone")
    private fun rows(name: String) {
        ready()
        for (page in listOf("Browsing", "Downloads")) {
            app.ui.launch { app.ui.screen<Unit> { SettingsScreen() } }; idle(1500)
            rule.runOnUiThread { rule.onAllNodes(androidx.compose.ui.test.hasText(page) and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNodes().last().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!.invoke() }
            idle(1200); Thread.sleep(50); shotAll("rows-$name-$page"); app.ui.closeAll(); idle(900)
        }
    }
}
