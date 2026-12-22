package com.zr.securify.dev

import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

enum class DevTool(val label: String) {
    ELEMENTS("Elements"), CONSOLE("Console"), NETWORK("Network"), DEVICE("Device"), FILES("Sources"), STORAGE("Storage"), CHECK("Page check"),
}

enum class DevState { CONNECTING, ON, FAILED, OFF }

/**
 * The developer tools for one tab: a conversation with its page, and everything learned from
 * it as Compose state. It only exists while the tools are open, because listening to every
 * request and message costs the page speed and memory.
 */
@Stable
class DevSession(
    private val scope: CoroutineScope,
    private val post: (() -> Unit) -> Unit,
    private val open: () -> DevPipe,
    /** The page's address now, to look at the likeliest page first. */
    private val address: () -> String,
    /** Runs a script in this very tab, outside the protocol, so its page can be told from the others. False when the page runs no scripts. */
    private val mark: suspend (String) -> Boolean,
) {
    var state by mutableStateOf(DevState.CONNECTING)
        private set
    var problem by mutableStateOf("")
        private set
    var tool by mutableStateOf(DevTool.ELEMENTS)
    private var connection: CdpConnection? = null
    private var connecting: Job? = null
    private var ended = false
    private var retries = 0

    // ---- Connecting ----

    fun connect() {
        if (ended) return
        connecting?.cancel()
        val old = connection
        connection = null
        old?.close()
        state = DevState.CONNECTING
        connecting = scope.launch {
            try {
                val c = find() ?: throw CdpException("This page couldn't be found")
                connection = c
                start()
                state = DevState.ON
                retries = 0
                takePicked()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val c = connection
                connection = null
                c?.close()
                problem = if (e is CdpException) e.message.orEmpty() else "The tools couldn't connect to this page. Try again, or reload the page first."
                state = DevState.FAILED
            }
        }
    }

    /** Opens the page that belongs to this tab: the engine lists every tab's, some with the same address. */
    private suspend fun find(): CdpConnection? {
        val marker = "t" + System.nanoTime().toString(36)
        var marked = mark(PageScripts.tag(marker))
        try {
            repeat(3) { round ->
                if (round > 0) delay(300)
                val here = address()
                if (round > 0 && !marked) marked = mark(PageScripts.tag(marker))
                // The engine can take a moment to start listening.
                val targets = try {
                    withContext(Dispatchers.IO) { CdpHttp.targets(open) }.sortedByDescending { it.url == here }
                } catch (e: java.io.IOException) {
                    if (round == 2) throw e else return@repeat
                }
                for (t in targets) {
                    val c = try {
                        withContext(Dispatchers.IO) {
                            var made: CdpConnection? = null
                            CdpConnection(open(), t.path, post, ::onEvent) { onClosed(made) }.also { made = it }
                        }
                    } catch (e: java.io.IOException) {
                        continue
                    }
                    val mine = try {
                        c.call("Runtime.evaluate", JSONObject().put("expression", PageScripts.isTagged(marker)).put("returnByValue", true), 2500)
                            .optJSONObject("result")?.optBoolean("value") == true
                    } catch (e: CancellationException) {
                        c.close()
                        throw e
                    } catch (e: Exception) {
                        false
                    }
                    // With scripts off nothing can be marked, so the address has to do.
                    if (mine || (!marked && round == 2 && t.url == here)) return c
                    c.close()
                }
            }
            return null
        } finally {
            runCatching { mark(PageScripts.untag()) }
        }
    }

    private fun onClosed(c: CdpConnection?) {
        if (c == null || c !== connection || ended) return
        connection = null
        // The page's process ended or its tab was rebuilt; the new page is found the same way.
        if (retries++ < 3) scope.launch { delay(500L * retries); connect() }
        else { problem = "The page closed the connection"; state = DevState.FAILED }
    }

    fun end() {
        ended = true
        connecting?.cancel()
        connection?.close()
        connection = null
        state = DevState.OFF
    }

    private suspend fun start() {
        clearPage()
        call("Page.enable")
        mainFrame = call("Page.getFrameTree").getJSONObject("frameTree").getJSONObject("frame").optString("id")
        call("DOM.enable")
        call("CSS.enable")
        quiet("Overlay.enable")
        call("Runtime.enable")
        quiet("Log.enable")
        call("Network.enable", JSONObject().put("maxTotalBufferSize", 40_000_000).put("maxResourceBufferSize", 8_000_000))
        loadTree()
        applyConditions()
        applySwitches()
    }

    private suspend fun call(method: String, params: JSONObject = JSONObject(), timeout: Long = 15_000, apply: ((JSONObject) -> Unit)? = null): JSONObject =
        (connection ?: throw CdpException("The tools aren't connected to this page")).call(method, params, timeout, apply)

    /** For extras an older WebView may not have. */
    private suspend fun quiet(method: String, params: JSONObject = JSONObject()): JSONObject? = try {
        call(method, params, 6000)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private fun go(block: suspend CoroutineScope.() -> Unit) = scope.launch {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            note(e.message ?: "It didn't work")
        }
    }

    /** A short message for the panel, like a style that couldn't be changed. */
    var message by mutableStateOf<String?>(null)
    private fun note(text: String) { message = text }

    private fun clearPage() {
        nodes.clear()
        document = null
        picked = null
        rules = emptyList()
        computed = emptyList()
        box = null
        console.clear()
        network.clear()
        byRequest.clear()
        files = emptyList()
        stored = null
        report = null
    }

    // ---- Events ----

    private var mainFrame = ""

    private fun onEvent(method: String, p: JSONObject) {
        when (method) {
            "DOM.documentUpdated" -> go { loadTree() }
            "DOM.setChildNodes" -> nodes[p.optInt("parentId")]?.let { n -> n.children = readAll(p.optJSONArray("nodes"), n); n.loaded = true; n.childCount = n.children!!.size }
            "DOM.childNodeInserted" -> nodes[p.optInt("parentNodeId")]?.let { parent ->
                if (!parent.loaded) { parent.childCount++; return }
                val fresh = read(p.getJSONObject("node"), parent)
                val list = parent.children.orEmpty().filter { it.id != fresh.id }
                val at = list.indexOfFirst { it.id == p.optInt("previousNodeId") } + 1
                parent.children = list.toMutableList().apply { add(at, fresh) }
                parent.childCount = parent.children!!.size
            }
            "DOM.childNodeRemoved" -> nodes[p.optInt("parentNodeId")]?.let { parent ->
                val id = p.optInt("nodeId")
                parent.children = parent.children?.filter { it.id != id }
                parent.childCount = parent.children?.size ?: 0
                forget(id)
            }
            "DOM.childNodeCountUpdated" -> nodes[p.optInt("nodeId")]?.let { it.childCount = p.optInt("childNodeCount") }
            "DOM.attributeModified" -> nodes[p.optInt("nodeId")]?.let { n ->
                val name = p.optString("name")
                val pair = name to p.optString("value")
                n.attrs = if (n.attrs.any { it.first == name }) n.attrs.map { if (it.first == name) pair else it } else n.attrs + pair
                if (n === picked) refreshStylesSoon()
            }
            "DOM.attributeRemoved" -> nodes[p.optInt("nodeId")]?.let { n -> n.attrs = n.attrs.filter { it.first != p.optString("name") }; if (n === picked) refreshStylesSoon() }
            "DOM.characterDataModified" -> nodes[p.optInt("nodeId")]?.let { it.value = p.optString("characterData") }
            "DOM.shadowRootPushed" -> nodes[p.optInt("hostId")]?.let { h ->
                val root = read(p.getJSONObject("root"), h, "shadow root")
                h.children = listOf(root) + h.children.orEmpty()
                h.childCount++
            }
            "CSS.styleSheetChanged", "CSS.mediaQueryResultChanged" -> refreshStylesSoon()
            "Runtime.consoleAPICalled" -> onConsole(p)
            "Runtime.exceptionThrown" -> onException(p.getJSONObject("exceptionDetails"), p.optDouble("timestamp"))
            "Runtime.executionContextsCleared" -> if (state == DevState.ON && !keepLog) clearConsole(false)
            "Log.entryAdded" -> onLog(p.getJSONObject("entry"))
            "Page.frameNavigated" -> if (p.getJSONObject("frame").optString("parentId").isEmpty()) {
                mainFrame = p.getJSONObject("frame").optString("id")
                files = emptyList()
                stored = null
                report = null
                typing = false
                navigations++
            }
            "Page.loadEventFired" -> { loads++; if (outline) go { evaluate(PageScripts.outline(true)) } }
            else -> if (method.startsWith("Network.")) onNetwork(method.substring(8), p)
        }
    }

    /** Goes up on every new page, and once more when it has loaded, for panels that read it again. */
    var navigations by mutableIntStateOf(0)
        private set
    var loads by mutableIntStateOf(0)
        private set

    // ---- Elements ----

    private val nodes = HashMap<Int, DomNode>()
    var document by mutableStateOf<DomNode?>(null)
        private set
    var picked by mutableStateOf<DomNode?>(null)
        private set
    var rules by mutableStateOf<List<StyleRule>>(emptyList())
        private set
    var computed by mutableStateOf<List<Pair<String, String>>>(emptyList())
        private set
    var box by mutableStateOf<BoxSizes?>(null)
        private set
    /** Goes up when a pick from the page should be scrolled to. */
    var reveal by mutableIntStateOf(0)
        private set
    /** Taps on the page pick an element instead of using it. */
    var picking by mutableStateOf(false)
    var forced by mutableStateOf<Set<String>>(emptySet())
        private set

    /** The drawn tree, opened parts only. */
    val rows: List<DomRow> by derivedStateOf {
        val out = ArrayList<DomRow>()
        fun add(n: DomNode, depth: Int) {
            out.add(DomRow(n, depth, false))
            if (!n.open || n.inlineText != null) return
            val kids = n.children ?: return
            if (kids.isEmpty()) return
            kids.forEach { add(it, depth + 1) }
            if (n.isElement) out.add(DomRow(n, depth, true))
        }
        document?.children?.forEach { add(it, 0) }
        out
    }

    private fun read(o: JSONObject, parent: DomNode?, label: String = ""): DomNode {
        val type = o.optInt("nodeType")
        val n = DomNode(o.optInt("nodeId"), type, o.optString("localName").ifEmpty { o.optString("nodeName").lowercase() }, o.optString("nodeValue"), parent, label)
        n.attrs = DomNode.attrsOf(o.optJSONArray("attributes"))
        n.childCount = o.optInt("childNodeCount")
        nodes[n.id] = n
        val extra = ArrayList<DomNode>()
        o.optJSONArray("shadowRoots")?.let { a -> for (i in 0 until a.length()) extra.add(read(a.getJSONObject(i), n, "shadow root")) }
        o.optJSONObject("contentDocument")?.let { extra.add(read(it, n, "page in a frame")) }
        val kids = o.optJSONArray("children")
        if (kids != null) n.children = extra + readAll(kids, n)
        else if (n.childCount == 0 || extra.isNotEmpty()) n.children = extra
        n.loaded = kids != null || n.childCount == 0
        if (n.loaded) n.childCount = n.children!!.size
        return n
    }

    private fun readAll(a: JSONArray?, parent: DomNode): List<DomNode> {
        // Shadow roots and frames were already read; the engine only sends the plain children here.
        val kept = parent.children.orEmpty().filter { it.label.isNotEmpty() }
        return kept + if (a == null) emptyList() else (0 until a.length()).map { read(a.getJSONObject(it), parent) }
    }

    private fun forget(id: Int) {
        val n = nodes.remove(id) ?: return
        if (picked === n) picked = null
        n.children?.forEach { forget(it.id) }
    }

    private suspend fun loadTree() {
        call("DOM.getDocument", JSONObject().put("depth", 3)) { r ->
            nodes.clear()
            picked = null
            rules = emptyList()
            computed = emptyList()
            box = null
            forced = emptySet()
            document = read(r.getJSONObject("root"), null).also { d ->
                d.children?.forEach { html -> html.open = true; html.children?.firstOrNull { it.name == "body" }?.open = true }
            }
        }
    }

    fun toggle(n: DomNode) {
        n.open = !n.open
        if (n.open && !n.loaded) go { call("DOM.requestChildNodes", JSONObject().put("nodeId", n.id).put("depth", 2)) }
    }

    fun openAll(n: DomNode) = go {
        call("DOM.requestChildNodes", JSONObject().put("nodeId", n.id).put("depth", 6))
        fun all(x: DomNode, left: Int) { x.open = true; if (left > 0) x.children?.forEach { all(it, left - 1) } }
        all(n, 6)
    }

    fun pick(n: DomNode, show: Boolean = false) {
        val target = if (n.isElement) n else n.parent ?: return
        picked = target
        forced = emptySet()
        if (show) {
            var up = target.parent
            while (up != null) { up.open = true; up = up.parent }
            reveal++
        }
        go { call("DOM.setInspectedNode", JSONObject().put("nodeId", target.id)) }
        highlight(target)
        refreshStyles()
    }

    /** Collects the element someone chose from the page's menu before the tools were open. */
    fun takePicked() = go { pickObject(PageScripts.TAKE) }

    /** Picks what's at a spot of the page, given as shares of its width and height. */
    fun pickAt(fx: Float, fy: Float) {
        picking = false
        tool = DevTool.ELEMENTS
        go { pickObject(PageScripts.at(fx, fy)) }
    }

    private suspend fun pickObject(script: String) {
        val r = call("Runtime.evaluate", JSONObject().put("expression", script).put("objectGroup", "pick")).optJSONObject("result") ?: return
        val id = r.optString("objectId")
        if (id.isEmpty() || r.optString("subtype") != "node") return
        var found = 0
        call("DOM.requestNode", JSONObject().put("objectId", id)) { found = it.optInt("nodeId") }
        nodes[found]?.let { pick(it, show = true) }
        quiet("Runtime.releaseObjectGroup", JSONObject().put("objectGroup", "pick"))
    }

    private var hovering: Job? = null

    /** Lights up what's under the finger or mouse while picking. */
    fun hoverAt(fx: Float, fy: Float) {
        if (hovering?.isActive == true) return
        hovering = scope.launch {
            val r = quiet("Runtime.evaluate", JSONObject().put("expression", PageScripts.at(fx, fy)).put("objectGroup", "hover"))?.optJSONObject("result")
            val id = r?.optString("objectId").orEmpty()
            if (id.isNotEmpty()) quiet("Overlay.highlightNode", JSONObject().put("highlightConfig", HIGHLIGHT).put("objectId", id))
            quiet("Runtime.releaseObjectGroup", JSONObject().put("objectGroup", "hover"))
        }
    }

    fun highlight(n: DomNode?) {
        scope.launch {
            if (n == null || !n.isElement) quiet("Overlay.hideHighlight")
            else quiet("Overlay.highlightNode", JSONObject().put("highlightConfig", HIGHLIGHT).put("nodeId", n.id))
        }
    }

    private var refreshing: Job? = null
    private fun refreshStylesSoon() {
        if (picked == null || refreshing?.isActive == true) return
        refreshing = scope.launch { delay(150); readStyles() }
    }

    fun refreshStyles() {
        refreshing?.cancel()
        refreshing = scope.launch { readStyles() }
    }

    private suspend fun readStyles() {
        val n = picked ?: return
        val id = JSONObject().put("nodeId", n.id)
        val ups = generateSequence(n.parent) { it.parent }.filter { it.isElement }.map { it.selector }.toList()
        val matched = quiet("CSS.getMatchedStylesForNode", id)
        val all = quiet("CSS.getComputedStyleForNode", id)?.optJSONArray("computedStyle")
        val b = quiet("DOM.getBoxModel", id)?.optJSONObject("model")
        if (picked !== n) return
        rules = matched?.let { Styles.parse(it, ups) }.orEmpty()
        computed = if (all == null) emptyList() else (0 until all.length()).map { i -> all.getJSONObject(i).let { it.optString("name") to it.optString("value") } }.sortedBy { it.first }
        box = b?.let(::readBox)
    }

    private fun readBox(m: JSONObject): BoxSizes {
        // Each quad is the four corners, clockwise from the top left.
        fun q(k: String) = m.getJSONArray(k).let { a -> DoubleArray(8) { i -> a.optDouble(i) } }
        fun gap(o: DoubleArray, i: DoubleArray) = listOf(i[1] - o[1], o[2] - i[2], o[5] - i[5], i[0] - o[0]).map { Math.round(it).toInt() }
        val c = q("content"); val p = q("padding"); val b = q("border"); val g = q("margin")
        return BoxSizes(gap(g, b), gap(b, p), gap(p, c), Math.round(c[2] - c[0]).toInt(), Math.round(c[5] - c[1]).toInt())
    }

    /** Changes one line of a rule: [edit] is its new text, null takes it out, and a null [index] adds a line. */
    fun editStyle(rule: StyleRule, index: Int?, edit: String?) = go {
        val change = JSONObject().put("styleSheetId", rule.sheetId ?: return@go).put("range", rule.range ?: return@go).put("text", Styles.rewrite(rule, index, edit))
        call("CSS.setStyleTexts", JSONObject().put("edits", JSONArray().put(change)))
        refreshStyles()
    }

    /** Pretends the mouse is over the element, or that it's pressed or focused. */
    fun force(name: String) = go {
        val n = picked ?: return@go
        forced = if (name in forced) forced - name else forced + name
        call("CSS.forcePseudoState", JSONObject().put("nodeId", n.id).put("forcedPseudoClasses", JSONArray(forced.toList())))
        refreshStyles()
    }

    fun setAttribute(n: DomNode, name: String, value: String?) = go {
        val p = JSONObject().put("nodeId", n.id).put("name", name)
        if (value == null) call("DOM.removeAttribute", p) else call("DOM.setAttributeValue", p.put("value", value))
    }

    fun setText(n: DomNode, value: String) = go { call("DOM.setNodeValue", JSONObject().put("nodeId", n.id).put("value", value)) }
    fun remove(n: DomNode) = go { call("DOM.removeNode", JSONObject().put("nodeId", n.id)) }
    fun setHtml(n: DomNode, html: String) = go { call("DOM.setOuterHTML", JSONObject().put("nodeId", n.id).put("outerHTML", html)) }
    suspend fun html(n: DomNode): String? = quiet("DOM.getOuterHTML", JSONObject().put("nodeId", n.id))?.optString("outerHTML")
    fun scrollTo(n: DomNode) = go { call("DOM.scrollIntoViewIfNeeded", JSONObject().put("nodeId", n.id)); highlight(n) }

    var found by mutableStateOf("")
        private set
    private var foundAt = -1
    private var foundFor = ""

    /** Finds text, a selector or an XPath in the tree, and steps to the next match each time. */
    fun find(query: String, step: Int = 1) = go {
        if (query.isBlank()) { found = ""; foundFor = ""; return@go }
        val r = call("DOM.performSearch", JSONObject().put("query", query))
        val id = r.optString("searchId")
        val n = r.optInt("resultCount")
        if (n == 0) found = "None" else {
            foundAt = if (foundFor != query) 0 else Math.floorMod(foundAt + step, n)
            foundFor = query
            found = "${foundAt + 1} of $n"
            val ids = call("DOM.getSearchResults", JSONObject().put("searchId", id).put("fromIndex", foundAt).put("toIndex", foundAt + 1)).optJSONArray("nodeIds")
            nodes[ids?.optInt(0) ?: 0]?.let { pick(it, show = true); scrollTo(if (it.isElement) it else it.parent ?: it) }
        }
        quiet("DOM.discardSearchResults", JSONObject().put("searchId", id))
    }

    // ---- Console ----

    val console = mutableStateListOf<LogLine>()
    var keepLog by mutableStateOf(false)
    private var lineKey = 0L
    /** What was typed before, oldest first. */
    val typed = ArrayList<String>()

    private fun addLine(level: LogLevel, values: List<JsValue>, source: String? = null, stack: List<String> = emptyList(), time: Long = System.currentTimeMillis()) {
        val last = console.lastOrNull()
        val line = LogLine(++lineKey, level, values, source, stack, time)
        if (last != null && level != LogLevel.INPUT && level != LogLevel.RESULT && last.level == level && last.text == line.text && last.source == source && values.all { it.objectId == null }) {
            last.times++
            return
        }
        console.add(line)
        if (console.size > MOST_LINES) console.removeRange(0, console.size - MOST_LINES + 100)
    }

    private fun onConsole(p: JSONObject) {
        val type = p.optString("type")
        if (type == "clear") return clearConsole(false)
        if (type == "endGroup") return
        val a = p.optJSONArray("args") ?: JSONArray()
        var values = Logs.format((0 until a.length()).map { JsValue.of(a.getJSONObject(it)) })
        if (type == "assert") values = listOf(JsValue("Assertion failed:", "string", "", null)) + values
        if (type == "trace" && values.isEmpty()) values = listOf(JsValue("Trace", "string", "", null))
        val stack = p.optJSONObject("stackTrace")?.optJSONArray("callFrames")
        val level = when (type) { "error", "assert" -> LogLevel.ERROR; "warning" -> LogLevel.WARNING; "debug" -> LogLevel.VERBOSE; else -> LogLevel.INFO }
        val frames = frames(stack)
        addLine(level, values, frames.firstOrNull()?.substringAfter(" at "), if (level == LogLevel.ERROR || type == "trace") frames else emptyList(), p.optDouble("timestamp").toLong())
    }

    private fun frames(a: JSONArray?): List<String> = if (a == null) emptyList() else (0 until a.length()).map { i ->
        val f = a.getJSONObject(i)
        val file = f.optString("url").substringBefore('?').substringAfterLast('/').ifEmpty { "page" }
        "${f.optString("functionName").ifEmpty { "(anonymous)" }} at $file:${f.optInt("lineNumber") + 1}"
    }

    private fun onException(d: JSONObject, time: Double) {
        val e = d.optJSONObject("exception")
        val text = e?.optString("description")?.ifEmpty { null } ?: e?.let { JsValue.of(it).text }.orEmpty()
        val head = d.optString("text")
        val value = JsValue(if (text.isEmpty()) head else "$head ${text.lineSequence().first()}", "string", "error", null)
        val file = d.optString("url").substringBefore('?').substringAfterLast('/')
        addLine(LogLevel.ERROR, listOf(value), if (file.isEmpty()) null else "$file:${d.optInt("lineNumber") + 1}", frames(d.optJSONObject("stackTrace")?.optJSONArray("callFrames")), time.toLong())
    }

    private fun onLog(e: JSONObject) {
        val level = when (e.optString("level")) { "error" -> LogLevel.ERROR; "warning" -> LogLevel.WARNING; "verbose" -> LogLevel.VERBOSE; else -> LogLevel.INFO }
        val url = e.optString("url")
        addLine(level, listOf(JsValue(e.optString("text"), "string", "", null)), url.ifEmpty { null }?.let { it.substringBefore('?').substringAfterLast('/').ifEmpty { it } }, time = e.optDouble("timestamp").toLong())
    }

    fun clearConsole(tellPage: Boolean = true) {
        console.clear()
        if (tellPage) scope.launch { quiet("Runtime.discardConsoleEntries"); quiet("Log.clear") }
    }

    /** Runs what was typed, with the console's own helpers like $0 for the picked element. */
    fun run(code: String) {
        if (code.isBlank()) return
        typed.remove(code)
        typed.add(code)
        addLine(LogLevel.INPUT, listOf(JsValue(code, "string", "", null)))
        go {
            val r = try {
                call(
                    "Runtime.evaluate",
                    JSONObject().put("expression", code).put("includeCommandLineAPI", true).put("replMode", true).put("awaitPromise", true)
                        .put("generatePreview", true).put("userGesture", true).put("objectGroup", "console"), 60_000,
                )
            } catch (e: CdpException) {
                addLine(LogLevel.ERROR, listOf(JsValue(e.message.orEmpty(), "string", "", null)))
                return@go
            }
            val bad = r.optJSONObject("exceptionDetails")
            if (bad != null) onException(bad, System.currentTimeMillis().toDouble())
            else addLine(LogLevel.RESULT, listOf(JsValue.of(r.getJSONObject("result"))))
        }
    }

    /** What's inside an object, for opening it in the console. */
    suspend fun inside(objectId: String): List<Pair<String, JsValue>> {
        val r = quiet("Runtime.getProperties", JSONObject().put("objectId", objectId).put("ownProperties", true).put("generatePreview", true)) ?: return emptyList()
        val out = ArrayList<Pair<String, JsValue>>()
        val a = r.optJSONArray("result") ?: JSONArray()
        for (i in 0 until minOf(a.length(), 300)) {
            val p = a.getJSONObject(i)
            val v = p.optJSONObject("value")
            out.add(p.optString("name") to if (v != null) JsValue.of(v) else JsValue("(worked out when read)", "accessor", "", null))
        }
        val hidden = r.optJSONArray("internalProperties") ?: JSONArray()
        for (i in 0 until hidden.length()) hidden.getJSONObject(i).let { p -> p.optJSONObject("value")?.let { out.add("[[${p.optString("name").trim('[', ']')}]]" to JsValue.of(it)) } }
        return out
    }

    /** Names that could finish what's being typed. */
    suspend fun complete(code: String): List<String> {
        val word = Regex("""([\w$]+(?:\.[\w$]+)*\.)?([\w$]*)$""").find(code) ?: return emptyList()
        val base = word.groupValues[1].trimEnd('.')
        val start = word.groupValues[2]
        if (base.isEmpty() && start.length < 2) return emptyList()
        // Only plain names joined by dots are looked at, so nothing runs while you type.
        val script = "(function(o){var s=new Set();for(var p=o,i=0;p!=null&&i<8;p=Object.getPrototypeOf(Object(p)),i++)Object.getOwnPropertyNames(Object(p)).forEach(function(n){s.add(n)});return JSON.stringify(Array.from(s))})(${base.ifEmpty { "window" }})"
        val r = quiet("Runtime.evaluate", JSONObject().put("expression", script).put("returnByValue", true).put("throwOnSideEffect", true).put("silent", true).put("timeout", 300))
        val list = r?.optJSONObject("result")?.optString("value")?.let { runCatching { JSONArray(it) }.getOrNull() } ?: return emptyList()
        return (0 until list.length()).map { list.optString(it) }
            .filter { it.startsWith(start) && it != start && it.all { c -> c.isLetterOrDigit() || c == '_' || c == '$' } }
            .sortedWith(compareBy({ it.length }, { it })).take(12).map { it.substring(start.length).let { rest -> start + rest } }
    }

    private suspend fun evaluate(code: String, wait: Boolean = false): String? =
        quiet("Runtime.evaluate", JSONObject().put("expression", code).put("returnByValue", true).put("awaitPromise", wait))?.optJSONObject("result")?.opt("value")?.toString()

    // ---- Network ----

    val network = mutableStateListOf<NetEntry>()
    private val byRequest = HashMap<String, NetEntry>()
    private var netKey = 0L
    var keepNetwork by mutableStateOf(false)
    var recording by mutableStateOf(true)

    private fun pairs(o: JSONObject?): List<Pair<String, String>> =
        o?.keys()?.asSequence()?.map { it to o.optString(it) }?.sortedBy { it.first.lowercase() }?.toList().orEmpty()

    private fun onNetwork(event: String, p: JSONObject) {
        val id = p.optString("requestId")
        when (event) {
            "requestWillBeSent" -> {
                val r = p.getJSONObject("request")
                val time = p.optDouble("timestamp")
                p.optJSONObject("redirectResponse")?.let { back ->
                    // The same request goes on to a new address; the old one is finished.
                    byRequest[id]?.let { answered(it, back, time); it.end = time; it.size = back.optLong("encodedDataLength") }
                }
                val page = p.optString("type") == "Document" && p.optString("frameId") == mainFrame && !p.has("redirectResponse")
                if (page && !keepNetwork && recording) clearNetwork()
                if (!recording) return
                val e = NetEntry(++netKey, id, r.optString("url") + r.optString("urlFragment"), r.optString("method"), NetKind.of(p.optString("type")), time, p.optDouble("wallTime"))
                e.requestHeaders = pairs(r.optJSONObject("headers"))
                e.postData = r.optString("postData").ifEmpty { null }
                e.initiator = p.optJSONObject("initiator")?.let { i ->
                    val from = i.optString("url").ifEmpty { frames(i.optJSONObject("stack")?.optJSONArray("callFrames")).firstOrNull().orEmpty() }
                    listOf(i.optString("type"), from).filter { it.isNotEmpty() }.joinToString(": ")
                }
                put(id, e)
            }
            "requestWillBeSentExtraInfo" -> byRequest[id]?.let { it.requestHeaders = pairs(p.optJSONObject("headers")) }
            "responseReceivedExtraInfo" -> byRequest[id]?.let { it.responseHeaders = pairs(p.optJSONObject("headers")) }
            "responseReceived" -> byRequest[id]?.let { answered(it, p.getJSONObject("response"), p.optDouble("timestamp")) }
            "requestServedFromCache" -> byRequest[id]?.cached = true
            "dataReceived" -> byRequest[id]?.let { it.bodySize += p.optLong("dataLength"); it.size += p.optLong("encodedDataLength") }
            "loadingFinished" -> byRequest[id]?.let { it.end = p.optDouble("timestamp"); p.optLong("encodedDataLength").let { n -> if (n > 0) it.size = n } }
            "loadingFailed" -> byRequest[id]?.let {
                it.end = p.optDouble("timestamp")
                it.error = when {
                    p.optString("blockedReason").isNotEmpty() -> "Blocked: ${p.optString("blockedReason")}"
                    p.optBoolean("canceled") -> "Cancelled"
                    else -> p.optString("errorText").removePrefix("net::").ifEmpty { "Failed" }
                }
            }
            "webSocketCreated" -> if (recording) put(id, NetEntry(++netKey, id, p.optString("url"), "WS", NetKind.WS, lastTime(), System.currentTimeMillis() / 1000.0))
            "webSocketHandshakeResponseReceived" -> byRequest[id]?.let { e -> p.optJSONObject("response")?.let { e.status = it.optInt("status"); e.statusText = it.optString("statusText"); e.responseHeaders = pairs(it.optJSONObject("headers")) } }
            "webSocketFrameSent", "webSocketFrameReceived" -> byRequest[id]?.let { e ->
                val f = p.optJSONObject("response") ?: return
                val text = f.optString("payloadData")
                e.bodySize += text.length
                e.frames = (e.frames + WsFrame(event.endsWith("Sent"), if (f.optInt("opcode") == 2) "Binary, ${text.length * 3 / 4} bytes" else text.take(20_000), p.optDouble("timestamp"))).takeLast(300)
            }
            "webSocketFrameError" -> byRequest[id]?.error = p.optString("errorMessage")
            "webSocketClosed" -> byRequest[id]?.end = p.optDouble("timestamp")
        }
    }

    private fun lastTime() = network.lastOrNull()?.let { maxOf(it.start, it.end) } ?: 0.0

    private fun put(id: String, e: NetEntry) {
        byRequest[id] = e
        network.add(e)
        if (network.size > MOST_REQUESTS) {
            network.subList(0, 200).toList().forEach { old -> if (byRequest[old.requestId] === old) byRequest.remove(old.requestId) }
            network.removeRange(0, 200)
        }
    }

    private fun answered(e: NetEntry, r: JSONObject, time: Double) {
        e.status = r.optInt("status")
        e.statusText = r.optString("statusText")
        e.mime = r.optString("mimeType")
        if (e.responseHeaders.isEmpty()) e.responseHeaders = pairs(r.optJSONObject("headers"))
        e.protocol = r.optString("protocol")
        e.address = r.optString("remoteIPAddress")
        e.cached = e.cached || r.optBoolean("fromDiskCache") || r.optBoolean("fromServiceWorker") || r.optBoolean("fromPrefetchCache")
        e.secure = r.optJSONObject("securityDetails")?.let { "${it.optString("protocol")}, from ${it.optString("issuer")}" }
        e.timing = r.optJSONObject("timing")
        e.responded = time
    }

    fun clearNetwork() {
        network.clear()
        byRequest.clear()
    }

    class Body(val text: String, val base64: Boolean)

    suspend fun body(e: NetEntry): Body? = quiet("Network.getResponseBody", JSONObject().put("requestId", e.requestId))
        ?.let { Body(it.optString("body"), it.optBoolean("base64Encoded")) }

    suspend fun sent(e: NetEntry): String? = e.postData
        ?: quiet("Network.getRequestPostData", JSONObject().put("requestId", e.requestId))?.optString("postData")?.ifEmpty { null }?.also { e.postData = it }

    fun sendAgain(e: NetEntry) = go { call("Network.replayXHR", JSONObject().put("requestId", e.requestId)) }

    var blocked by mutableStateOf<List<String>>(emptyList())
        private set

    fun block(pattern: String, on: Boolean): Job {
        blocked = if (on) (blocked + pattern).distinct() else blocked - pattern
        return go { call("Network.setBlockedURLs", JSONObject().put("urls", JSONArray(blocked))) }
    }

    // ---- Files ----

    var files by mutableStateOf<List<PageFile>>(emptyList())
        private set

    fun loadFiles() = go {
        val out = ArrayList<PageFile>()
        fun add(t: JSONObject) {
            val f = t.getJSONObject("frame")
            out.add(PageFile(f.optString("id"), f.optString("url"), "Document", f.optString("mimeType")))
            t.optJSONArray("resources")?.let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let { out.add(PageFile(f.optString("id"), it.optString("url"), it.optString("type"), it.optString("mimeType"))) } }
            t.optJSONArray("childFrames")?.let { a -> for (i in 0 until a.length()) add(a.getJSONObject(i)) }
        }
        add(call("Page.getResourceTree").getJSONObject("frameTree"))
        files = out.distinctBy { it.frameId + it.url }
    }

    suspend fun read(f: PageFile): Body? = quiet("Page.getResourceContent", JSONObject().put("frameId", f.frameId).put("url", f.url))
        ?.let { Body(it.optString("content"), it.optBoolean("base64Encoded")) }

    // ---- Storage ----

    var stored by mutableStateOf<Stored?>(null)
        private set

    fun loadStorage() = go {
        val o = JSONObject(evaluate(PageScripts.STORAGE, wait = true) ?: "{}")
        fun two(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { i -> a.getJSONArray(i).let { it.optString(0) to it.optString(1) } } }.orEmpty()
        fun one(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()
        val c = quiet("Network.getCookies")?.optJSONArray("cookies") ?: JSONArray()
        val cookies = (0 until c.length()).map { i ->
            val k = c.getJSONObject(i)
            val notes = listOfNotNull(
                if (k.optBoolean("httpOnly")) "HttpOnly" else null, if (k.optBoolean("secure")) "Secure" else null,
                k.optString("sameSite").ifEmpty { null }?.let { "SameSite $it" }, if (k.optBoolean("session")) "Until closed" else null,
            )
            Cookie(k.optString("name"), k.optString("value"), k.optString("domain"), k.optString("path"), notes.joinToString(", "))
        }
        stored = Stored(two("local"), two("session"), cookies, one("db"), one("caches"), one("sw"))
    }

    private fun change(script: String) = go { evaluate(script, wait = true); loadStorage() }
    private fun shop(local: Boolean) = if (local) "localStorage" else "sessionStorage"

    fun setStored(local: Boolean, key: String, value: String?) = change(
        if (value == null) "${shop(local)}.removeItem(${JSONObject.quote(key)})" else "${shop(local)}.setItem(${JSONObject.quote(key)},${JSONObject.quote(value)})",
    )
    fun clearStored(local: Boolean) = change("${shop(local)}.clear()")
    fun dropDatabase(name: String) = change("new Promise(function(r){var q=indexedDB.deleteDatabase(${JSONObject.quote(name)});q.onsuccess=q.onerror=q.onblocked=function(){r(0)}})")
    fun dropCache(name: String) = change("caches.delete(${JSONObject.quote(name)})")
    fun dropWorker(scopeUrl: String) = change("navigator.serviceWorker.getRegistrations().then(function(l){return Promise.all(l.filter(function(r){return r.scope===${JSONObject.quote(scopeUrl)}}).map(function(r){return r.unregister()}))})")

    fun setCookie(c: Cookie?, name: String, value: String) = go {
        val p = JSONObject().put("name", name).put("value", value)
        if (c == null) p.put("url", address()) else {
            p.put("domain", c.domain).put("path", c.path).put("secure", "Secure" in c.notes).put("httpOnly", "HttpOnly" in c.notes)
            Regex("SameSite (\\w+)").find(c.notes)?.let { p.put("sameSite", it.groupValues[1]) }
        }
        call("Network.setCookie", p)
        loadStorage()
    }
    fun dropCookie(c: Cookie) = go { call("Network.deleteCookies", JSONObject().put("name", c.name).put("domain", c.domain).put("path", c.path)); loadStorage() }

    // ---- Test conditions ----

    var throttle by mutableStateOf(Throttle.NONE)
        private set
    var agent by mutableStateOf(Agent.OWN)
        private set
    var slow by mutableIntStateOf(1)
        private set
    /** "", "light" or "dark". */
    var scheme by mutableStateOf("")
        private set
    var calm by mutableStateOf(false)
        private set
    var print by mutableStateOf(false)
        private set
    var noCache by mutableStateOf(false)
        private set
    var noScripts by mutableStateOf(false)
        private set
    /** How the page looks to someone who sees colours differently: the engine's own names. */
    var vision by mutableStateOf("none")
        private set
    var outline by mutableStateOf(false)
        private set
    var paint by mutableStateOf(false)
        private set
    var shifts by mutableStateOf(false)
        private set
    var typing by mutableStateOf(false)
        private set

    val changed get() = throttle != Throttle.NONE || agent != Agent.OWN || slow != 1 || scheme.isNotEmpty() || calm || print || noCache || noScripts || vision != "none"

    fun conditions(
        throttle: Throttle = this.throttle, agent: Agent = this.agent, slow: Int = this.slow, scheme: String = this.scheme, calm: Boolean = this.calm,
        print: Boolean = this.print, noCache: Boolean = this.noCache, noScripts: Boolean = this.noScripts, vision: String = this.vision,
    ): Job {
        this.throttle = throttle; this.agent = agent; this.slow = slow; this.scheme = scheme; this.calm = calm
        this.print = print; this.noCache = noCache; this.noScripts = noScripts; this.vision = vision
        return go { applyConditions() }
    }

    fun resetConditions() = conditions(Throttle.NONE, Agent.OWN, 1, "", false, false, false, false, "none")

    /** Conditions last as long as the conversation, so a new one gets them all again. */
    private suspend fun applyConditions() {
        val t = throttle
        quiet(
            "Network.emulateNetworkConditions",
            JSONObject().put("offline", t == Throttle.OFFLINE).put("latency", t.delay).put("downloadThroughput", t.down).put("uploadThroughput", t.up),
        )
        quiet("Network.setCacheDisabled", JSONObject().put("cacheDisabled", noCache))
        if (agent != Agent.OWN || agentSet) {
            quiet("Emulation.setUserAgentOverride", JSONObject().put("userAgent", agent.text).put("platform", agent.platform))
            agentSet = agent != Agent.OWN
        }
        quiet("Emulation.setCPUThrottlingRate", JSONObject().put("rate", slow))
        quiet("Emulation.setScriptExecutionDisabled", JSONObject().put("value", noScripts))
        quiet("Emulation.setEmulatedVisionDeficiency", JSONObject().put("type", vision))
        val features = JSONArray()
            .put(JSONObject().put("name", "prefers-color-scheme").put("value", scheme))
            .put(JSONObject().put("name", "prefers-reduced-motion").put("value", if (calm) "reduce" else ""))
        quiet("Emulation.setEmulatedMedia", JSONObject().put("media", if (print) "print" else "").put("features", features))
        if (blocked.isNotEmpty()) quiet("Network.setBlockedURLs", JSONObject().put("urls", JSONArray(blocked)))
    }
    private var agentSet = false

    private suspend fun applySwitches() {
        if (paint) quiet("Overlay.setShowPaintRects", JSONObject().put("result", true))
        if (shifts) quiet("Overlay.setShowLayoutShiftRegions", JSONObject().put("result", true))
        if (outline) evaluate(PageScripts.outline(true))
    }

    fun showOutline(on: Boolean) { outline = on; go { evaluate(PageScripts.outline(on)) } }
    fun showPaint(on: Boolean) { paint = on; go { call("Overlay.setShowPaintRects", JSONObject().put("result", on)) } }
    fun showShifts(on: Boolean) { shifts = on; go { call("Overlay.setShowLayoutShiftRegions", JSONObject().put("result", on)) } }
    /** Lets you type straight into the page's text. */
    fun editText(on: Boolean): Job { typing = on; return go { evaluate("${PageScripts.EDIT_TEXT}='${if (on) "on" else "off"}'") } }

    fun reload(fresh: Boolean) = go { call("Page.reload", JSONObject().put("ignoreCache", fresh)) }

    // ---- Page check ----

    var report by mutableStateOf<PageReport?>(null)
        private set
    var checking by mutableStateOf(false)
        private set

    fun check() = go {
        checking = true
        try {
            report = PageCheck.read(JSONObject(evaluate(PageScripts.REPORT, wait = true) ?: throw CdpException("The page didn't answer")))
        } finally {
            checking = false
        }
    }

    companion object {
        private const val MOST_LINES = 1000
        private const val MOST_REQUESTS = 1500

        private fun rgba(r: Int, g: Int, b: Int, a: Double) = JSONObject().put("r", r).put("g", g).put("b", b).put("a", a)
        private val HIGHLIGHT get() = JSONObject().put("showInfo", true).put("showStyles", false)
            .put("contentColor", rgba(111, 168, 220, .66)).put("paddingColor", rgba(147, 196, 125, .55))
            .put("borderColor", rgba(255, 229, 153, .66)).put("marginColor", rgba(246, 178, 107, .66))
    }
}

object PageCheck {
    private fun ms(o: JSONObject, k: String): String = if (o.isNull(k) || !o.has(k)) "Not seen" else o.optDouble(k).let { if (it >= 1000) String.format(java.util.Locale.ROOT, "%.2f s", it / 1000) else "${Math.round(it)} ms" }
    fun bytes(n: Long): String = when {
        n >= 1_000_000 -> String.format(java.util.Locale.ROOT, "%.1f MB", n / 1e6)
        n >= 1000 -> String.format(java.util.Locale.ROOT, "%.1f kB", n / 1e3)
        else -> "$n B"
    }

    fun read(o: JSONObject): PageReport {
        val f = ArrayList<Finding>()
        fun test(good: Boolean, yes: String, no: String, detail: String) = f.add(Finding(good, if (good) yes else no, if (good) "" else detail))
        fun some(k: String) = o.optInt(k)
        if (!o.isNull("lcp")) test(o.optDouble("lcp") <= 2500, "Main content shows quickly", "Main content is slow to show", "It took ${ms(o, "lcp")}. Aim for 2.5 s or less")
        test(o.optDouble("cls") <= 0.1, "The page holds still while loading", "Things jump around while loading", "The layout moved by ${String.format(java.util.Locale.ROOT, "%.2f", o.optDouble("cls"))}. Aim for 0.1 or less")
        test(o.optDouble("busy") <= 200, "The page answers taps quickly", "Scripts keep the page busy", "Taps could wait up to ${ms(o, "busy")} in all")
        test(o.optBoolean("https"), "Sent over https", "Sent without encryption", "Anyone on the network can read this page")
        if (some("http") > 0) test(false, "", "Some files come without encryption", "${some("http")} loaded over http")
        test(o.optString("title").isNotBlank(), "Has a title", "No title", "Tabs and search results have nothing to show")
        test(o.optString("description").isNotBlank(), "Has a description", "No description", "Search results pick their own text")
        test(o.optString("viewport").isNotBlank(), "Made for phones", "Not made for phones", "There's no viewport tag, so phones show it zoomed out")
        test(!o.optBoolean("wide"), "Fits the screen's width", "Wider than the screen", "Something sticks out to the side")
        test(o.optString("lang").isNotBlank(), "Says its language", "Doesn't say its language", "Screen readers may use the wrong voice")
        test(some("alt") == 0, "Pictures have descriptions", "Pictures without a description", "${some("alt")} have no alt text")
        test(some("names") == 0, "Links and buttons have names", "Links or buttons without a name", "${some("names")} say nothing to screen readers")
        test(some("fields") == 0, "Form fields have labels", "Form fields without a label", "${some("fields")} have none")
        test(some("h1") == 1, "One main heading", if (some("h1") == 0) "No main heading" else "More than one main heading", "Pages usually have one h1. This has ${some("h1")}")
        test(some("twice") == 0, "Every id is used once", "Some ids are used twice", "${some("twice")} repeats")
        test(some("blank") == 0, "Every picture loaded", "Some pictures didn't load", "${some("blank")} are broken")
        test(some("large") == 0, "Pictures are a sensible size", "Pictures are bigger than needed", "${some("large")} are over twice the size they're shown at")
        if (o.optBoolean("quirks")) test(false, "", "Drawn in old-browser mode", "There's no doctype at the top")
        val numbers = listOf(
            "Main content" to ms(o, "lcp"), "First content" to ms(o, "fcp"), "Layout shift" to String.format(java.util.Locale.ROOT, "%.3f", o.optDouble("cls")),
            "Server answered" to ms(o, "ttfb"), "Page ready" to ms(o, "ready"), "Fully loaded" to ms(o, "load"),
            "Requests" to "${some("requests")}", "Downloaded" to bytes(o.optLong("bytes")), "Elements" to "${some("nodes")}",
            "Script memory" to o.optLong("heap").let { if (it <= 0) "Unknown" else bytes(it) },
        )
        val info = listOf(
            "Title" to "title", "Description" to "description", "Language" to "lang", "Viewport" to "viewport", "Main address" to "canonical", "Robots" to "robots",
            "Shared title" to "ogTitle", "Shared picture" to "ogImage", "Theme colour" to "theme", "Text encoding" to "charset", "Page size" to "size", "Pixel ratio" to "dpr",
            "Stylesheets" to "sheets", "Scripts" to "scripts",
        ).map { (label, k) -> label to o.opt(k)?.toString().orEmpty() }.filter { it.second.isNotBlank() }
        return PageReport(numbers, f.sortedBy { it.good }, info)
    }
}
