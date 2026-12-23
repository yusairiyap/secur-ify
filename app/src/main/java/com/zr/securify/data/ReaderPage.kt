package com.zr.securify.data

import org.json.JSONObject
import org.json.JSONTokener

/** An article taken out of a page, without the page around it. */
class Article(
    val url: String, val title: String, val by: String, val site: String,
    val html: String, val language: String, val rightToLeft: Boolean, val words: Int,
) {
    /** At about 220 words a minute, and never nothing. */
    val minutes: Int get() = ((words + 110) / 220).coerceAtLeast(1)
}

/** How reader mode looks. */
data class ReaderLook(val paper: String = "auto", val font: String = "serif", val size: Int = 100, val width: String = "normal", val spacing: String = "normal")

/** Takes the article out of a page, and writes the plain page it's read on. */
object ReaderPage {
    /** Runs in the page: Mozilla's Readability works on a copy, so the page itself never changes. */
    fun script(readability: String): String = "(function(){try{$readability\n" +
        "var a=new Readability(document.cloneNode(true),{charThreshold:250}).parse();if(!a||!a.content)return null;" +
        "return JSON.stringify({title:a.title||document.title,by:a.byline||'',site:a.siteName||'',html:a.content,lang:a.lang||'',rtl:a.dir==='rtl'," +
        "words:(a.textContent||'').trim().split(/\\s+/).length,size:(a.textContent||'').trim().length})}catch(e){return null}})()"

    /** Reads what [script] answered, as WebView hands it over: text inside text. Null when there's no article. */
    fun read(answer: String?, url: String): Article? {
        val text = runCatching { JSONTokener(answer ?: return null).nextValue() as? String }.getOrNull() ?: return null
        val o = runCatching { JSONObject(text) }.getOrNull() ?: return null
        val html = o.optString("html")
        if (html.isBlank() || o.optInt("size") < 140) return null
        // Languages with no spaces have few "words", so count their letters.
        val words = maxOf(o.optInt("words"), o.optInt("size") / 7)
        return Article(url, o.optString("title").trim(), o.optString("by").trim().take(120), o.optString("site").trim(), html, o.optString("lang"), o.optBoolean("rtl"), words)
    }

    class Colors(val back: String, val ink: String, val soft: String, val link: String)

    fun colors(paper: String, dark: Boolean): Colors = when (if (paper == "auto") (if (dark) "dark" else "white") else paper) {
        "sepia" -> Colors("#f6ecd9", "#4a3a26", "#7d6a50", "#8a4b14")
        "dark" -> Colors("#1b1c1f", "#d9dadd", "#9b9ea5", "#9cc4ff")
        "black" -> Colors("#000000", "#c9cacd", "#8b8e95", "#8fb8f5")
        else -> Colors("#ffffff", "#24262b", "#666a73", "#1a4fb4")
    }

    /** The look as values on the page, so a change shows at once without losing the place. */
    fun vars(l: ReaderLook, dark: Boolean): Map<String, String> {
        val c = colors(l.paper, dark)
        return linkedMapOf(
            "--back" to c.back, "--ink" to c.ink, "--soft" to c.soft, "--link" to c.link,
            "--font" to when (l.font) { "sans" -> "sans-serif"; "mono" -> "monospace"; else -> "serif" },
            "--size" to "${(18 * l.size.coerceIn(60, 220) / 100f)}px",
            "--wide" to when (l.width) { "narrow" -> "30em"; "wide" -> "56em"; else -> "40em" },
            "--line" to when (l.spacing) { "tight" -> "1.45"; "loose" -> "1.95"; else -> "1.68" },
        )
    }

    fun restyle(l: ReaderLook, dark: Boolean): String =
        vars(l, dark).entries.joinToString("") { (k, v) -> "document.documentElement.style.setProperty('$k','$v');" }

    fun escape(s: String): String = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    /**
     * The whole page. Its rule for the browser comes first: no scripts, frames or forms, whatever the
     * article brought along. [top] and [bottom] keep it clear of the app's own buttons.
     */
    fun html(a: Article, l: ReaderLook, dark: Boolean, top: Int, bottom: Int): String = buildString {
        append("<!doctype html><html lang=\"").append(escape(a.language)).append("\" dir=\"").append(if (a.rightToLeft) "rtl" else "auto").append("\" style=\"")
        for ((k, v) in vars(l, dark)) append(k).append(':').append(v).append(';')
        append("\"><head><meta charset=\"utf-8\"><meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; img-src http: https: data:; media-src http: https:; style-src 'unsafe-inline'\">")
        append("<meta name=\"referrer\" content=\"origin\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>").append(escape(a.title)).append("</title><style>")
        append(CSS.replace("TOP", "$top").replace("BOTTOM", "$bottom"))
        append("</style></head><body><main><header><h1>").append(escape(a.title)).append("</h1><p class=\"by\">")
        append(escape(listOf(a.by, a.site.ifEmpty { com.zr.securify.core.UrlUtil.host(a.url) }).filter { it.isNotEmpty() }.distinct().joinToString(" · ")))
        append("</p></header>").append(a.html).append("</main></body></html>")
    }

    private const val CSS = "html{background:var(--back);color:var(--ink);font:var(--size)/var(--line) var(--font);-webkit-text-size-adjust:none;transition:background .2s,color .2s}" +
        "body{margin:0}main{max-width:var(--wide);margin:0 auto;padding:TOPpx 22px BOTTOMpx;overflow-wrap:break-word}" +
        "h1,h2,h3,h4{line-height:1.25;margin:1.5em 0 .5em}header h1{font-size:1.6em;margin:0 0 .35em}.by{color:var(--soft);font-size:.8em;margin:0 0 1.8em}" +
        "a{color:var(--link);text-underline-offset:.15em}img,video,svg,picture{max-width:100%;height:auto;border-radius:12px}figure{margin:1.4em 0}" +
        "figcaption{color:var(--soft);font-size:.8em;margin-top:.5em}blockquote{margin:1.3em 0;padding:.1em 1.1em;border-inline-start:3px solid var(--link);color:var(--soft)}" +
        "pre{overflow:auto;padding:1em;border-radius:12px;background:color-mix(in srgb,var(--ink) 8%,transparent);font-size:.85em}code{font-family:monospace;font-size:.92em}" +
        "table{display:block;overflow:auto;border-collapse:collapse;max-width:100%}td,th{border:1px solid color-mix(in srgb,var(--ink) 20%,transparent);padding:.4em .6em}" +
        "hr{border:0;border-top:1px solid color-mix(in srgb,var(--ink) 20%,transparent)}.sfsay{background:color-mix(in srgb,var(--link) 22%,transparent);border-radius:8px;box-shadow:0 0 0 6px color-mix(in srgb,var(--link) 22%,transparent)}"

    /** The parts read aloud, in order: innermost blocks only, so nothing is said twice. */
    const val PARTS = "(function(){var q='h1,h2,h3,h4,h5,h6,p,li,blockquote,figcaption,td,pre,div';window.__say=[].filter.call(document.querySelectorAll('main '+q.split(',').join(',main ')),function(e){" +
        "return e.innerText&&e.innerText.trim().length>1&&!e.querySelector(q)});return JSON.stringify(window.__say.map(function(e){return e.innerText.trim()}))})()"

    fun mark(i: Int) = "(function(){var o=document.querySelector('.sfsay');if(o)o.classList.remove('sfsay');var e=(window.__say||[])[$i];if(e){e.classList.add('sfsay');e.scrollIntoView({block:'center',behavior:'smooth'})}})()"

    /** The first part on screen, to start reading aloud from where they are. */
    const val WHERE = "(function(){var s=window.__say||[];for(var i=0;i<s.length;i++)if(s[i].getBoundingClientRect().bottom>90)return i;return 0})()"

    /** Cuts text the voice can't take in one go, at the ends of sentences where it can. */
    fun pieces(text: String, most: Int): List<String> {
        val out = ArrayList<String>()
        var rest = text.trim()
        while (rest.length > most) {
            val cut = rest.lastIndexOfAny(charArrayOf('.', '!', '?', '。', ';', ','), most - 1).takeIf { it > most / 3 } ?: rest.lastIndexOf(' ', most - 1).takeIf { it > most / 3 } ?: (most - 1)
            out += rest.substring(0, cut + 1).trim()
            rest = rest.substring(cut + 1).trim()
        }
        if (rest.isNotEmpty()) out += rest
        return out
    }
}
