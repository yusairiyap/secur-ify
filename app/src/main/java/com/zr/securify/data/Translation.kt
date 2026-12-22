package com.zr.securify.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.BreakIterator
import java.util.Locale

/** The languages to translate between, by the codes Google uses. */
object Languages {
    const val AUTO = "auto"

    val all: List<Pair<String, String>> = listOf(
        "af" to "Afrikaans", "sq" to "Albanian", "am" to "Amharic", "ar" to "Arabic", "hy" to "Armenian", "az" to "Azerbaijani",
        "eu" to "Basque", "be" to "Belarusian", "bn" to "Bengali", "bs" to "Bosnian", "bg" to "Bulgarian", "my" to "Burmese",
        "ca" to "Catalan", "zh-CN" to "Chinese (Simplified)", "zh-TW" to "Chinese (Traditional)", "hr" to "Croatian", "cs" to "Czech",
        "da" to "Danish", "nl" to "Dutch", "en" to "English", "et" to "Estonian", "tl" to "Filipino", "fi" to "Finnish", "fr" to "French",
        "gl" to "Galician", "ka" to "Georgian", "de" to "German", "el" to "Greek", "gu" to "Gujarati", "ha" to "Hausa", "he" to "Hebrew",
        "hi" to "Hindi", "hu" to "Hungarian", "is" to "Icelandic", "id" to "Indonesian", "ga" to "Irish", "it" to "Italian",
        "ja" to "Japanese", "jv" to "Javanese", "kn" to "Kannada", "kk" to "Kazakh", "km" to "Khmer", "ko" to "Korean", "lo" to "Lao",
        "la" to "Latin", "lv" to "Latvian", "lt" to "Lithuanian", "mk" to "Macedonian", "ms" to "Malay", "ml" to "Malayalam",
        "mt" to "Maltese", "mr" to "Marathi", "mn" to "Mongolian", "ne" to "Nepali", "no" to "Norwegian", "ps" to "Pashto",
        "fa" to "Persian", "pl" to "Polish", "pt" to "Portuguese", "pa" to "Punjabi", "ro" to "Romanian", "ru" to "Russian",
        "sr" to "Serbian", "si" to "Sinhala", "sk" to "Slovak", "sl" to "Slovenian", "so" to "Somali", "es" to "Spanish", "su" to "Sundanese",
        "sw" to "Swahili", "sv" to "Swedish", "ta" to "Tamil", "te" to "Telugu", "th" to "Thai", "tr" to "Turkish", "uk" to "Ukrainian",
        "ur" to "Urdu", "uz" to "Uzbek", "vi" to "Vietnamese", "cy" to "Welsh", "xh" to "Xhosa", "yo" to "Yoruba", "zu" to "Zulu",
    )

    fun name(code: String): String = all.firstOrNull { it.first == code }?.second ?: code

    /** A code from a phone or a service, as one of ours: "zh-Hant-TW", "iw" and "in" all have an older or longer form. */
    fun match(tag: String): String? {
        val low = tag.replace('_', '-').lowercase()
        val base = low.substringBefore('-')
        return when {
            low.isEmpty() -> null
            base == "zt" -> "zh-TW"
            base == "zh" -> if ("hant" in low || low.endsWith("-tw") || low.endsWith("-hk") || low.endsWith("-mo")) "zh-TW" else "zh-CN"
            base == "iw" -> "he"
            base == "in" -> "id"
            base == "nb" || base == "nn" -> "no"
            base == "fil" -> "tl"
            base == "jw" -> "jv"
            else -> base.takeIf { b -> all.any { it.first == b } }
        }
    }

    /** The phone's own language. */
    fun phone(locale: Locale = Locale.getDefault()): String = match(locale.toLanguageTag()) ?: "en"

    /** The newest picks first, without repeats. */
    fun recent(saved: String, add: String? = null): List<String> =
        (listOfNotNull(add) + saved.split(',')).filter { c -> all.any { it.first == c } }.distinct().take(5)
}

/**
 * Text held on a page: [text] is what's selected, [around] the paragraph it's in, and [at] where it
 * starts there. All spaces in [around] are single ones.
 */
data class HeldText(val text: String, val around: String = "", val at: Int = 0) {
    val paragraph: String get() = around.trim()

    /** The whole sentences the selection touches. */
    val sentence: String
        get() {
            if (around.isBlank()) return ""
            val length = text.trim().replace(SPACES, " ").length.coerceAtLeast(1)
            val from = at.coerceIn(0, around.length - 1)
            val last = (from + length - 1).coerceIn(from, around.length - 1)
            val it = BreakIterator.getSentenceInstance()
            it.setText(around)
            val end = it.following(last).let { e -> if (e == BreakIterator.DONE) around.length else e }
            val start = if (it.isBoundary(from)) from else it.preceding(from).let { s -> if (s == BreakIterator.DONE) 0 else s }
            return around.substring(start, end).trim()
        }

    /** What there is to choose from, leaving out choices that would be the same text again. */
    fun choices(): List<Pair<String, String>> {
        val picked = text.trim()
        val out = arrayListOf(PICKED to picked)
        for ((key, t) in listOf(SENTENCE to sentence, PARAGRAPH to paragraph)) {
            // Only ever more than what's picked, never less.
            if (t.length > out.last().second.replace(SPACES, " ").length) out.add(key to t)
        }
        return out
    }

    /** The text for [scope], or the nearest smaller choice when there's no such text. */
    fun take(scope: String): Pair<String, String> {
        val c = choices()
        return c.firstOrNull { it.first == scope } ?: if (scope == PICKED) c.first() else c.last()
    }

    companion object {
        const val PICKED = "picked"
        const val SENTENCE = "sentence"
        const val PARAGRAPH = "paragraph"
        private val SPACES = Regex("\\s+")
    }
}

/** A finished translation. [from] is the language it was in, when the service says. */
class Translated(
    val text: String, val from: String?,
    /** How to say it, for languages in another script. */
    val sound: String? = null,
    /** Other meanings of a single word: "noun" to a few words. */
    val meanings: List<Pair<String, List<String>>> = emptyList(),
)

/** What's sent to each translation service, and how its answer is read. */
object TranslateWire {
    const val GOOGLE = "google"
    const val MEMORY = "memory"
    const val LIBRE = "libre"
    const val MOST = 5000

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    fun googleUrl(from: String, to: String) =
        "https://translate.googleapis.com/translate_a/single?client=gtx&sl=${enc(from)}&tl=${enc(to)}&dt=t&dt=bd&dt=rm&dj=1"

    fun googleBody(text: String) = "q=" + enc(text)

    fun readGoogle(raw: String): Translated? {
        val o = JSONObject(raw)
        val parts = o.optJSONArray("sentences")?.objects().orEmpty()
        val text = parts.joinToString("") { it.word("trans") }
        if (text.isBlank()) return null
        return Translated(
            text, Languages.match(o.word("src")),
            sound = parts.joinToString(" ") { it.word("translit") }.trim().ifEmpty { null },
            meanings = o.optJSONArray("dict")?.objects().orEmpty().mapNotNull { d ->
                val terms = d.optJSONArray("terms") ?: return@mapNotNull null
                d.word("pos") to (0 until minOf(terms.length(), 6)).map { terms.optString(it) }
            }.filter { it.second.isNotEmpty() },
        )
    }

    /** MyMemory takes 500 bytes at a time, so longer text goes in pieces, cut between sentences or words. */
    fun memoryParts(text: String, most: Int = 480): List<String> {
        val out = ArrayList<String>()
        var rest = text.trim()
        while (rest.isNotEmpty()) {
            if (rest.toByteArray().size <= most) { out.add(rest); break }
            var end = 0
            var bytes = 0
            while (end < rest.length) {
                val step = Character.charCount(rest.codePointAt(end))
                val size = rest.substring(end, end + step).toByteArray().size
                if (bytes + size > most) break
                bytes += size
                end += step
            }
            val head = rest.substring(0, end)
            val cut = head.indexOfLast { it in ".!?。！？\n" }.takeIf { it > end / 3 } ?: head.lastIndexOf(' ').takeIf { it > end / 3 } ?: (end - 1)
            out.add(rest.substring(0, cut + 1).trim())
            rest = rest.substring(cut + 1).trim()
        }
        return out.filter { it.isNotEmpty() }
    }

    fun memoryUrl(text: String, from: String, to: String): String =
        "https://api.mymemory.translated.net/get?q=${enc(text)}&langpair=${enc((if (from == Languages.AUTO) "Autodetect" else from) + "|" + to)}"

    fun readMemory(raw: String): Translated? {
        val o = JSONObject(raw)
        // Problems come as an ordinary answer, with the reason where the translation should be.
        if (o.optInt("responseStatus", 200) != 200) return null
        val d = o.optJSONObject("responseData") ?: return null
        val text = d.word("translatedText")
        return if (text.isBlank()) null else Translated(text, Languages.match(d.word("detectedLanguage")))
    }

    /** The address to ask at a LibreTranslate server, from what was typed in, or null when it isn't an address. */
    fun libreUrl(server: String): String? {
        val s = server.trim().trimEnd('/').removeSuffix("/translate")
        if (s.isEmpty() || s.any { it.isWhitespace() }) return null
        return (if (s.startsWith("http://") || s.startsWith("https://")) s else "https://$s") + "/translate"
    }

    private fun libreCode(code: String) = when (code) { "zh-CN" -> "zh"; "zh-TW" -> "zt"; "no" -> "nb"; else -> code }

    fun libreBody(text: String, from: String, to: String, key: String): String = JSONObject().apply {
        put("q", text); put("source", libreCode(from)); put("target", libreCode(to)); put("format", "text")
        if (key.isNotBlank()) put("api_key", key.trim())
    }.toString()

    fun readLibre(raw: String): Translated? {
        val o = JSONObject(raw)
        val text = o.word("translatedText")
        return if (text.isBlank()) null else Translated(text, Languages.match(o.optJSONObject("detectedLanguage")?.word("language").orEmpty()))
    }

    /** Which services to try, in order. Your own server is never swapped for another, since it was chosen to keep text there. */
    fun order(chosen: String, backup: Boolean): List<String> = when {
        chosen == LIBRE || !backup -> listOf(chosen)
        chosen == MEMORY -> listOf(MEMORY, GOOGLE)
        else -> listOf(GOOGLE, MEMORY)
    }

    /**
     * Text already in the language it would go to is translated to the [second] one instead; null when it's fine as it is.
     * [same] is when it came back unchanged, because services mix up close languages like Malay and Indonesian.
     */
    fun otherTarget(found: String?, to: String, second: String, same: Boolean = false): String? =
        second.takeIf { it.isNotEmpty() && it != to && (found == to || same) }

    private fun JSONObject.word(key: String): String = if (isNull(key)) "" else optString(key)
    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }
}
