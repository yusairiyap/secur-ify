package com.zr.securify.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.FilterCenterFocus
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.SpaceDashboard
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zr.securify.dev.BoxSizes
import com.zr.securify.dev.DevSession
import com.zr.securify.dev.DomNode
import com.zr.securify.dev.DomRow
import com.zr.securify.dev.StyleProp
import com.zr.securify.dev.StyleRule
import com.zr.securify.dev.Styles

/** The page's elements as a tree, with what styles the picked one. */
@Composable
fun DevElements(s: DevSession, wide: Boolean, tall: Boolean) {
    var details by rememberSaveable { mutableStateOf(false) }
    when {
        wide -> Row(Modifier.fillMaxSize()) {
            Tree(s, Modifier.weight(1.25f))
            VerticalDivider()
            Details(s, Modifier.weight(1f))
        }
        tall -> Column(Modifier.fillMaxSize()) {
            Tree(s, Modifier.weight(1f))
            HorizontalDivider()
            Details(s, Modifier.weight(1f))
        }
        else -> Column(Modifier.fillMaxSize()) {
            Row(Modifier.padding(start = 10.dp, end = 10.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SmallChip("Page", !details, icon = Icons.Rounded.AccountTree) { details = false }
                SmallChip("Styles", details, icon = Icons.Rounded.Palette) { details = true }
            }
            if (details) Details(s, Modifier.weight(1f)) else Tree(s, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Tree(s: DevSession, modifier: Modifier) {
    val app = LocalApp.current
    val state = rememberLazyListState()
    var query by remember { mutableStateOf("") }
    val rows = s.rows
    LaunchedEffect(s.reveal) {
        if (s.reveal == 0) return@LaunchedEffect
        val i = s.rows.indexOfFirst { it.node === s.picked && !it.closing }
        if (i >= 0) state.animateScrollToItem((i - 3).coerceAtLeast(0))
    }
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            SmallField(
                query, { query = it; if (it.isEmpty()) s.find("") }, "Text, .class, #id or //path", Modifier.weight(1f), Icons.Rounded.Search,
                onKey = { e -> if (e.key == Key.Enter && e.isShiftPressed) { if (e.type == KeyEventType.KeyDown) s.find(query, -1); true } else false },
            ) { s.find(query) }
            if (s.found.isNotEmpty()) {
                Text(s.found, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelMedium)
                IconButton({ s.find(query, -1) }) { Icon(Icons.Rounded.KeyboardArrowUp, "Previous") }
                IconButton({ s.find(query) }) { Icon(Icons.Rounded.KeyboardArrowDown, "Next") }
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state) {
            items(rows, key = { it.key }) { r -> TreeRow(s, r, onMenu = { at -> app.nodeMenu(s, r.node, at) }) }
        }
        s.picked?.let { PathBar(s, it) }
    }
}

@Composable
private fun TreeRow(s: DevSession, r: DomRow, onMenu: (Offset) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val n = r.node
    val on = n === s.picked && !r.closing
    val c = codeColors()
    Row(
        Modifier.fillMaxWidth().background(if (on) cs.primary.copy(alpha = 0.16f) else Color.Transparent)
            .tapMenu(onTap = { if (on) s.toggle(n) else s.pick(n) }, onMenu = { s.pick(n); onMenu(it) })
            .padding(start = (6 + r.depth.coerceAtMost(14) * 11).dp, end = 8.dp, top = 3.dp, bottom = 3.dp),
    ) {
        val folds = !r.closing && n.hasChildren && n.inlineText == null
        Box(
            Modifier.size(20.dp, 17.dp).then(if (folds) Modifier.clickable { s.toggle(n) } else Modifier),
            contentAlignment = Alignment.Center,
        ) { if (folds) Icon(Icons.Rounded.ExpandMore, if (n.open) "Fold" else "Open", Modifier.size(16.dp).rotate(if (n.open) 0f else -90f), tint = cs.onSurfaceVariant) }
        val text = remember(r.closing, n.attrs, n.value, n.open, n.inlineText, folds, c) {
            buildAnnotatedString {
                fun ink(color: Color, t: String) { pushStyle(SpanStyle(color = color)); append(t); pop() }
                when {
                    r.closing -> ink(c.tag, "</${n.name}>")
                    n.isElement -> {
                        ink(c.tag, "<${n.name}")
                        for ((k, v) in n.attrs) {
                            ink(c.name, " $k")
                            if (v.isNotEmpty()) { ink(c.note, "=\""); ink(c.text, v.take(300)); ink(c.note, "\"") }
                        }
                        ink(c.tag, ">")
                        val t = n.inlineText
                        if (t != null) { append(t.trim()); ink(c.tag, "</${n.name}>") }
                        else if (folds && !n.open) ink(c.note, " … </${n.name}>")
                    }
                    n.type == 3 -> append("\"${n.value.trim().take(600)}\"")
                    n.type == 8 -> ink(c.note, "<!--${n.value.take(300)}-->")
                    n.type == 10 -> ink(c.note, "<!doctype ${n.name}>")
                    else -> ink(c.note, "#${n.label.ifEmpty { n.name.trimStart('#') }}")
                }
            }
        }
        Text(text, style = Mono, color = cs.onSurface, maxLines = if (on) 12 else 3, overflow = TextOverflow.Ellipsis)
    }
}

/** The picked element and everything around it, from the page down. */
@Composable
private fun PathBar(s: DevSession, n: DomNode) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val path = remember(n) { generateSequence(n) { it.parent }.filter { it.isElement }.toList().asReversed() }
    val scroll = rememberScrollState()
    LaunchedEffect(n, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    var at by remember { mutableStateOf(Rect.Zero) }
    Row(Modifier.fillMaxWidth().height(40.dp).background(cs.surfaceContainer), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).horizontalScroll(scroll).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            for (p in path) Text(
                p.selector, Modifier.clip(RoundedCornerShape(8.dp)).background(if (p === n) cs.secondaryContainer else Color.Transparent)
                    .clickable { s.pick(p, show = true) }.padding(horizontal = 7.dp, vertical = 5.dp),
                style = Mono, color = if (p === n) cs.onSecondaryContainer else cs.onSurfaceVariant, maxLines = 1,
            )
        }
        IconButton({ app.nodeMenu(s, n, Offset(at.right, at.top)) }, Modifier.onGloballyPositioned { at = it.boundsInRoot() }) {
            Icon(Icons.Rounded.MoreVert, "What to do with this element")
        }
    }
}

private fun AppState.nodeMenu(s: DevSession, n: DomNode, at: Offset) {
    val el = n.isElement
    devMenu(at, if (el) n.selector else if (n.type == 3) "Text" else n.name, null, listOfNotNull(
        if (n.type == 3 || n.inlineText != null) DevAction(Icons.Rounded.TextFields, "Change the text") {
            val t = if (n.type == 3) n else n.children!!.first()
            ui.launch { ui.askCode(Icons.Rounded.TextFields, "Change the text", t.value)?.let { s.setText(t, it) } }
        } else null,
        if (el) DevAction(Icons.Rounded.Code, "Edit as HTML") {
            ui.launch {
                val html = s.html(n) ?: return@launch
                if (html.length > 100_000) return@launch ui.toast("This part is too big to edit here. Pick something inside it")
                ui.askCode(Icons.Rounded.Code, "Edit as HTML", html)?.let { if (it != html) s.setHtml(n, it) }
            }
        } else null,
        if (el) DevAction(Icons.Rounded.Tag, "Add an attribute") { addAttribute(s, n) } else null,
        if (n.hasChildren) DevAction(Icons.Rounded.UnfoldMore, "Open everything inside") { s.openAll(n) } else null,
        if (el) DevAction(Icons.Rounded.CenterFocusStrong, "Show it on the page") { s.scrollTo(n) } else null,
    ) + null + listOfNotNull(
        DevAction(Icons.Rounded.ContentCopy, if (el) "Copy its HTML" else "Copy the text") {
            ui.launch { copyText(if (el) s.html(n).orEmpty() else n.value, if (el) "HTML" else "Text") }
        },
        if (el) DevAction(Icons.Rounded.ContentCopy, "Copy its selector") { copyText(uniquePath(n), "Selector") } else null,
        if (el) DevAction(Icons.Rounded.VisibilityOff, if (n.attr("style").orEmpty().contains("visibility: hidden")) "Show it again" else "Hide it") {
            val style = n.attr("style").orEmpty()
            val hidden = "visibility: hidden !important;"
            s.setAttribute(n, "style", if (hidden in style) style.replace(hidden, "").trim() else "$style $hidden".trim())
        } else null,
        DevAction(Icons.Rounded.DeleteOutline, "Delete it", danger = true) { s.remove(n) },
    ))
}

private fun AppState.addAttribute(s: DevSession, n: DomNode) = ui.launch {
    val t = ui.prompt("Add an attribute", hint = "name=value", icon = Icons.Rounded.Tag, blankOk = false) ?: return@launch
    s.setAttribute(n, t.substringBefore('=').trim(), t.substringAfter('=', "").trim().trim('"'))
}

/** A selector that finds only this element: up to the nearest id, counting places where it must. */
fun uniquePath(n: DomNode): String {
    val parts = ArrayList<String>()
    var at: DomNode? = n
    while (at != null && at.isElement) {
        val id = at.attr("id")
        if (!id.isNullOrBlank() && id.all { it.isLetterOrDigit() || it == '-' || it == '_' } && !id[0].isDigit()) { parts.add("#$id"); break }
        val same = at.parent?.children.orEmpty().filter { it.isElement && it.name == at!!.name }
        parts.add(if (same.size > 1) "${at.name}:nth-of-type(${same.indexOf(at) + 1})" else at.name)
        at = at.parent
    }
    return parts.asReversed().joinToString(" > ")
}

@Composable
private fun Details(s: DevSession, modifier: Modifier) {
    var page by rememberSaveable { mutableStateOf("Styles") }
    val n = s.picked
    Column(modifier) {
        ChipRow { for ((p, icon) in listOf("Styles" to Icons.Rounded.Palette, "Computed" to Icons.Rounded.Calculate, "Layout" to Icons.Rounded.SpaceDashboard, "Attributes" to Icons.Rounded.Sell)) SmallChip(p, page == p, icon = icon) { page = p } }
        if (n == null) Quiet("Pick an element on the page or in the tree")
        else when (page) {
            "Styles" -> StylesPage(s)
            "Computed" -> ComputedPage(s)
            "Layout" -> DevScroll { BoxPicture(s.box); LayoutFacts(s) }
            else -> AttributesPage(s, n)
        }
    }
}

@Composable
private fun StylesPage(s: DevSession) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize()) {
        ChipRow { for ((f, icon) in listOf("hover" to Icons.Rounded.Mouse, "active" to Icons.Rounded.TouchApp, "focus" to Icons.Rounded.CenterFocusStrong, "focus-within" to Icons.Rounded.FilterCenterFocus, "visited" to Icons.Rounded.History)) SmallChip(":$f", f in s.forced, icon = icon) { s.force(f) } }
        LazyColumn(Modifier.fillMaxSize()) {
            items(s.rules) { r ->
                Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.selector, style = Mono, color = codeColors().tag, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            val from = listOfNotNull(
                                r.inheritedFrom?.let { "From $it" }, r.media,
                                when (r.origin) { "user-agent" -> "The browser's own"; "injected" -> "Added by the browser"; else -> null },
                            )
                            if (from.isNotEmpty()) Text(from.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                        }
                        if (r.editable) IconButton({
                            app.ui.launch { app.ui.prompt("Add a style", hint = "color: red", icon = Icons.Rounded.Add, blankOk = false)?.let { s.editStyle(r, null, it.trim().trimEnd(';') + ";") } }
                        }, Modifier.size(32.dp)) { Icon(Icons.Rounded.Add, "Add a style", Modifier.size(18.dp)) }
                    }
                    for (p in r.shown) StyleLine(s, r, p)
                }
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
            }
            if (s.rules.isEmpty()) item { Quiet("Nothing styles this element") }
        }
    }
}

private val COLOR = Regex("#[0-9a-fA-F]{3,8}\\b|rgba?\\([^)]*\\)")

/** The first colour written in a style, for the little square beside it. */
fun colorIn(value: String): Color? {
    val t = COLOR.find(value)?.value ?: return null
    return runCatching {
        if (t.startsWith("#")) {
            val h = t.drop(1).let { if (it.length <= 4) it.map { c -> "$c$c" }.joinToString("") else it }
            val rgb = h.take(6).toLong(16)
            Color((0xFF000000 or rgb).toInt()).copy(alpha = if (h.length == 8) h.drop(6).toInt(16) / 255f else 1f)
        } else {
            val n = Regex("[\\d.]+%?").findAll(t).map { it.value }.toList()
            fun part(i: Int) = n[i].trimEnd('%').toFloat() / (if (n[i].endsWith('%')) 100f else 255f)
            Color(part(0).coerceIn(0f, 1f), part(1).coerceIn(0f, 1f), part(2).coerceIn(0f, 1f), n.getOrNull(3)?.let { it.trimEnd('%').toFloat() / if (it.endsWith('%')) 100f else 1f }?.coerceIn(0f, 1f) ?: 1f)
        }
    }.getOrNull()
}

@Composable
private fun Swatch(value: String) {
    val color = remember(value) { colorIn(value) } ?: return
    Box(Modifier.padding(end = 6.dp).size(13.dp).clip(RoundedCornerShape(3.dp)).background(Color.White).background(color).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(3.dp)))
}

@Composable
private fun StyleLine(s: DevSession, r: StyleRule, p: StyleProp) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val c = codeColors()
    val dim = p.disabled || p.overridden
    fun edit() = app.ui.launch {
        val now = Styles.line(p, false)
        val t = app.ui.prompt("Change this style", now, icon = Icons.Rounded.Edit, detail = "Leave it empty to take it out") ?: return@launch
        s.editStyle(r, p.index, t.trim().ifEmpty { null }?.let { it.trimEnd(';') + ";" })
    }
    Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(32.dp, 26.dp), contentAlignment = Alignment.Center) {
            if (r.editable) Checkbox(!p.disabled, { s.editStyle(r, p.index, Styles.line(p, off = !p.disabled)) }, Modifier.size(20.dp))
        }
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).tapMenu(onTap = { if (r.editable) edit() else app.copyText(Styles.line(p, false), "Style") }) { app.copyText(Styles.line(p, false), "Style") }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Swatch(p.value)
            Text(
                buildAnnotatedString {
                    val line = if (dim) TextDecoration.LineThrough else null
                    pushStyle(SpanStyle(color = if (dim) cs.onSurfaceVariant.copy(alpha = 0.7f) else c.name, textDecoration = line)); append(p.name); pop()
                    append(": ")
                    pushStyle(SpanStyle(color = if (dim) cs.onSurfaceVariant.copy(alpha = 0.7f) else cs.onSurface, textDecoration = line))
                    append(p.value.take(500)); if (p.important) append(" !important"); pop()
                },
                style = Mono, maxLines = 6, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ComputedPage(s: DevSession) {
    var query by remember { mutableStateOf("") }
    val list = remember(s.computed, query) { s.computed.filter { query.isEmpty() || it.first.contains(query, true) || it.second.contains(query, true) } }
    Column(Modifier.fillMaxSize()) {
        SmallField(query, { query = it }, "Filter", Modifier.fillMaxWidth().padding(horizontal = 10.dp), Icons.Rounded.Search)
        LazyColumn(Modifier.fillMaxSize()) { items(list, key = { it.first }) { (k, v) -> PairRow(k, v, trailing = { Swatch(v) }) } }
    }
}

@Composable
private fun AttributesPage(s: DevSession, n: DomNode) {
    val app = LocalApp.current
    DevScroll {
        for ((k, v) in n.attrs) PairRow(k, v, onTap = {
            app.ui.launch { app.ui.askCode(Icons.Rounded.Edit, k, v)?.let { s.setAttribute(n, k, it) } }
        }) {
            IconButton({ s.setAttribute(n, k, null) }, Modifier.size(32.dp)) { Icon(Icons.Rounded.DeleteOutline, "Take out $k", Modifier.size(18.dp)) }
        }
        if (n.attrs.isEmpty()) Quiet("It has no attributes")
        Box(Modifier.padding(12.dp)) { SmallChip("Add an attribute", false, icon = Icons.Rounded.Add) { app.addAttribute(s, n) } }
    }
}

/** The element's box as nested frames, from its margin in to its content. */
@Composable
private fun BoxPicture(b: BoxSizes?) {
    if (b == null) return Quiet("This element takes up no room on the page")
    @Composable
    fun Layer(name: String, sizes: List<Int>, color: Color, inside: @Composable () -> Unit) {
        val ink = Color(0xFF1F2430)
        Column(Modifier.background(color, RoundedCornerShape(6.dp)).padding(3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, style = MaterialTheme.typography.labelSmall, color = ink)
                Spacer(Modifier.width(8.dp))
                Text("${sizes[0]}", style = Mono, color = ink)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${sizes[3]}", Modifier.padding(horizontal = 6.dp), style = Mono, color = ink)
                inside()
                Text("${sizes[1]}", Modifier.padding(horizontal = 6.dp), style = Mono, color = ink)
            }
            Text("${sizes[2]}", style = Mono, color = ink)
        }
    }
    Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(16.dp), contentAlignment = Alignment.Center) {
        Layer("Margin", b.margin, Color(0xFFF9CC9D)) {
            Layer("Border", b.border, Color(0xFFFFE599)) {
                Layer("Padding", b.padding, Color(0xFFC3DEB7)) {
                    Text("${b.width} × ${b.height}", Modifier.background(Color(0xFF9FC4E7), RoundedCornerShape(4.dp)).padding(horizontal = 14.dp, vertical = 8.dp), style = Mono, color = Color(0xFF1F2430))
                }
            }
        }
    }
}

@Composable
private fun LayoutFacts(s: DevSession) {
    val wanted = setOf("display", "position", "z-index", "flex-direction", "justify-content", "align-items", "gap", "grid-template-columns", "grid-template-rows", "overflow-x", "overflow-y", "float", "box-sizing", "font-family", "font-size", "line-height")
    for ((k, v) in s.computed) if (k in wanted) PairRow(k, v)
}
