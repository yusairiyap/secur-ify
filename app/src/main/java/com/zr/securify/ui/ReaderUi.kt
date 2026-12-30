package com.zr.securify.ui

import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ChromeReaderMode
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FormatLineSpacing
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.TextFormat
import androidx.compose.material.icons.rounded.WidthNormal
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.App
import com.zr.securify.data.Article
import com.zr.securify.data.ReaderLook
import com.zr.securify.data.ReaderPage
import com.zr.securify.data.SavedPages
import org.json.JSONArray
import org.json.JSONTokener
import java.util.Locale

/** The articles tabs are being read as, and the voice reading one aloud. */
@Stable
class Reader(private val app: AppState) {
    private val open = mutableStateMapOf<String, Article>()
    val voice = Narrator(app)

    /** The article a tab shows, or null. Opening another page ends it. */
    fun of(tab: BrowserTab): Article? = open[tab.id]?.takeIf { SavedPages.same(it.url, tab.url) && !tab.showHome }

    fun show(tab: BrowserTab, a: Article) { open[tab.id] = a }
    fun close(tab: BrowserTab) { open.remove(tab.id); voice.hush() }

    private val library by lazy { app.activity.assets.open("js/readability.js").bufferedReader().use { it.readText() } }
    fun script() = ReaderPage.script(library)
}

fun AppState.toggleReader(tab: BrowserTab) {
    if (reader.of(tab) != null) return reader.close(tab)
    val url = tab.url
    val page = host.tabs[tab.id]?.webView ?: return
    page.evaluateJavascript(reader.script()) { answer ->
        val a = ReaderPage.read(answer, url)
        when {
            tab.url != url -> Unit
            a == null -> ui.notify("No article on this page", Icons.AutoMirrored.Rounded.ChromeReaderMode)
            else -> reader.show(tab, a)
        }
    }
}

private fun AppState.readerLook() = settings.let { ReaderLook(it.readerPaper, it.readerFont, it.readerSize, it.readerWidth, it.readerSpacing) }

/** The article over its page. The page stays as it was underneath. */
@Composable
fun ReaderLayer(tab: BrowserTab, behind: Boolean = false) {
    val app = LocalApp.current
    val a = app.reader.of(tab)
    val last = remember(tab.id) { arrayOfNulls<Article>(1) }
    if (a != null) last[0] = a
    AnimatedVisibility(a != null, enter = fadeIn(Motion.fade()) + slideInVertically(Motion.move()) { it / 14 }, exit = fadeOut(Motion.fade()) + slideOutVertically(Motion.move()) { it / 14 }) {
        ReaderFace(tab, last[0] ?: return@AnimatedVisibility, behind)
    }
}

@Composable
private fun ReaderFace(tab: BrowserTab, a: Article, behind: Boolean) {
    val app = LocalApp.current
    val dark = App.colors.isDark
    val look = app.readerLook()
    val voice = app.reader.voice
    val view = remember(a) { arrayOfNulls<WebView>(1) }
    var bar by remember(a) { mutableStateOf(true) }
    BackHandler(app.ui.overlays.isEmpty() && app.model.focusedTab === tab) { app.reader.close(tab) }
    LaunchedEffect(look, dark) { view[0]?.evaluateJavascript(ReaderPage.restyle(look, dark), null) }
    LaunchedEffect(voice.at) { if (voice.article === a && voice.at >= 0) view[0]?.evaluateJavascript(ReaderPage.mark(voice.at), null) }
    DisposableEffect(a) {
        onDispose {
            if (voice.article === a) voice.hush()
            view[0]?.let { (it.parent as? ViewGroup)?.removeView(it); it.destroy() }
            view[0] = null
        }
    }
    Box(Modifier.fillMaxSize().background(Color(android.graphics.Color.parseColor(ReaderPage.colors(look.paper, dark).back)))) {
        val holder = app.host.tabs[tab.id]
        if (holder != null) AndroidView({
            holder.sideView { link -> app.model.newTab(url = link, secure = tab.secure, pane = app.model.paneOfTab(tab.id), opener = tab.id) }.also { wv ->
                view[0] = wv
                wv.setBackgroundColor(android.graphics.Color.TRANSPARENT)
                wv.setOnScrollChangeListener { _, _, y, _, old -> if (y < 40 || y < old - 6) bar = true else if (y > old + 6 && voice.article == null) bar = false }
                wv.loadDataWithBaseURL(a.url, ReaderPage.html(a, look, dark, top = 24, bottom = 110), "text/html", "utf-8", null)
            }
        }, Modifier.fillMaxSize(), update = { it.standAside(behind) })
        AnimatedVisibility(bar, Modifier.align(Alignment.BottomCenter), enter = slideInVertically(Motion.move()) { it } + fadeIn(Motion.fade()), exit = slideOutVertically(Motion.move()) { it } + fadeOut(Motion.fade())) {
            val cs = MaterialTheme.colorScheme
            Surface(Modifier.padding(16.dp), shape = CircleShape, color = cs.surfaceContainerHighest, contentColor = cs.onSurface, shadowElevation = 6.dp) {
                Row(Modifier.padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ app.reader.close(tab) }) { Icon(Icons.Rounded.Close, "Close reader") }
                    Text("${a.minutes} min", Modifier.padding(horizontal = 6.dp), style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                    IconButton({ app.ui.launch { app.ui.sheet<Unit> { ReaderLookPanel() } } }) { Icon(Icons.Rounded.TextFormat, "Text and colours") }
                    val on = voice.article === a
                    IconButton({ if (on) voice.hush() else view[0]?.let { voice.read(a, it) } }) {
                        Icon(if (on) Icons.Rounded.Stop else Icons.Rounded.RecordVoiceOver, if (on) "Stop reading" else "Read aloud", tint = if (on) cs.primary else cs.onSurface)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderLookPanel() {
    val app = LocalApp.current
    val s = app.settings
    val cs = MaterialTheme.colorScheme
    val dark = App.colors.isDark
    Panel(Icons.Rounded.TextFormat, "Reader mode") {
        SettingsGroup {
            SettingRow(Icons.Rounded.Palette, "Paper", below = {
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for ((key, name) in listOf("auto" to "Automatic", "white" to "White", "sepia" to "Sepia", "dark" to "Dark", "black" to "Black")) {
                        val c = ReaderPage.colors(key, dark)
                        val on = s.readerPaper == key
                        Box(
                            Modifier.size(48.dp).clip(CircleShape).background(Color(android.graphics.Color.parseColor(c.back)))
                                .border(if (on) 3.dp else 1.dp, if (on) cs.primary else cs.outlineVariant, CircleShape)
                                .selectable(on, role = Role.RadioButton) { s.update { readerPaper = key } }
                                .semantics { contentDescription = name },
                            contentAlignment = Alignment.Center,
                        ) { Text(if (key == "auto") "A*" else "Aa", color = Color(android.graphics.Color.parseColor(c.ink)), style = MaterialTheme.typography.titleSmall) }
                    }
                }
            })
            SliderRow(Icons.Rounded.FormatSize, "Text size", s.readerSize.toFloat(), 60f..220f, 15, show = { "${it.toInt()}%" }) { v -> s.update { readerSize = v.toInt() } }
            SettingRow(Icons.Rounded.TextFields, "Letters", below = { Room { Segments(listOf("serif" to "Book", "sans" to "Plain", "mono" to "Code"), s.readerFont) { v -> s.update { readerFont = v } } } })
            SettingRow(Icons.Rounded.WidthNormal, "Width", below = { Room { Segments(listOf("narrow" to "Narrow", "normal" to "Normal", "wide" to "Wide"), s.readerWidth) { v -> s.update { readerWidth = v } } } })
            SettingRow(Icons.Rounded.FormatLineSpacing, "Lines", below = { Room { Segments(listOf("tight" to "Close", "normal" to "Normal", "loose" to "Airy"), s.readerSpacing) { v -> s.update { readerSpacing = v } } } })
        }
    }
}

@Composable
private fun Room(content: @Composable () -> Unit) = Column(Modifier.fillMaxWidth()) { Spacer(Modifier.height(10.dp)); content() }

/** Reads an article aloud with the phone's own voice, part by part, and says which part it's at. */
@Stable
class Narrator(private val app: AppState) {
    var article by mutableStateOf<Article?>(null)
        private set
    var at by mutableStateOf(-1)
        private set
    private var engine: TextToSpeech? = null
    private var ready = false

    fun read(a: Article, view: WebView) {
        hush()
        article = a
        view.evaluateJavascript(ReaderPage.PARTS) { raw ->
            val parts = runCatching { JSONArray(JSONTokener(raw).nextValue() as String).let { j -> (0 until j.length()).map { j.optString(it) } } }.getOrDefault(emptyList())
            view.evaluateJavascript(ReaderPage.WHERE) { from ->
                if (article !== a) return@evaluateJavascript
                if (parts.isEmpty()) { article = null; return@evaluateJavascript }
                whenReady(a) { say(a, parts, from?.toIntOrNull() ?: 0) }
            }
        }
    }

    private fun whenReady(a: Article, go: () -> Unit) {
        if (ready) return go()
        engine = TextToSpeech(app.activity) { status ->
            app.activity.runOnUiThread {
                ready = status == TextToSpeech.SUCCESS
                if (!ready) { engine = null; hush(); app.ui.toast("Your phone can't read aloud") }
                else if (article === a) go()
            }
        }
    }

    private fun say(a: Article, parts: List<String>, from: Int) {
        val e = engine ?: return
        if (a.language.isNotEmpty()) {
            val l = Locale.forLanguageTag(a.language)
            if (e.isLanguageAvailable(l) >= TextToSpeech.LANG_AVAILABLE) e.language = l
        }
        val run = System.nanoTime().toString(36)
        e.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) = app.activity.runOnUiThread { if (article === a && id.startsWith(run)) at = id.split(':')[1].toInt() }
            override fun onDone(id: String) = app.activity.runOnUiThread { if (article === a && id == "$run:end") hush() }
            @Deprecated("Android still asks for it") override fun onError(id: String) = app.activity.runOnUiThread { if (article === a && id.startsWith(run)) hush() }
        })
        val most = TextToSpeech.getMaxSpeechInputLength() - 1
        for (i in from until parts.size) for ((n, piece) in ReaderPage.pieces(parts[i], most).withIndex()) e.speak(piece, TextToSpeech.QUEUE_ADD, null, "$run:$i:$n")
        e.playSilentUtterance(10, TextToSpeech.QUEUE_ADD, "$run:end")
    }

    fun hush() {
        article = null
        at = -1
        engine?.stop()
    }

    fun close() { hush(); engine?.shutdown(); engine = null; ready = false }
}
