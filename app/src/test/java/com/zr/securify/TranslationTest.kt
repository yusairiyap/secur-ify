package com.zr.securify

import com.zr.securify.data.HeldText
import com.zr.securify.data.Languages
import com.zr.securify.data.TranslateWire
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class TranslationTest {
    private val page = "It rained all day. The cat sat by the window. Nobody came."

    @Test fun findsTheSentenceAroundAWord() {
        assertEquals("The cat sat by the window.", HeldText("cat", page, page.indexOf("cat")).sentence)
        assertEquals("It rained all day.", HeldText("It", page, 0).sentence)
        assertEquals("The cat sat by the window.", HeldText("The", page, page.indexOf("The")).sentence)
        assertEquals("Nobody came.", HeldText("came", page, page.indexOf("came")).sentence)
        assertEquals("It rained all day. The cat sat by the window.", HeldText("day. The", page, page.indexOf("day")).sentence)
        assertEquals("", HeldText("cat").sentence)
    }

    @Test fun choicesOnlyOfferMoreText() {
        val word = HeldText("cat", page, page.indexOf("cat"))
        assertEquals(listOf("picked", "sentence", "paragraph"), word.choices().map { it.first })
        assertEquals(listOf("picked"), HeldText("cat").choices().map { it.first })
        assertEquals(listOf("picked"), HeldText(page, page, 0).choices().map { it.first })
        assertEquals("picked" to "cat", HeldText("cat").take("paragraph"))
        assertEquals("picked", word.take("picked").first)
        // A wrong place must not crash.
        assertTrue(HeldText("cat", page, 9999).sentence.isNotEmpty())
    }

    @Test fun matchesLanguageCodes() {
        assertEquals("zh-TW", Languages.match("zh-Hant-TW"))
        assertEquals("zh-CN", Languages.match("zh"))
        assertEquals("id", Languages.match("in_ID"))
        assertEquals("ms", Languages.phone(Locale.forLanguageTag("ms-MY")))
        assertEquals("en", Languages.phone(Locale.forLanguageTag("qq")))
        assertEquals(listOf("ja", "ms"), Languages.recent("ms,ja,nonsense,ms", "ja"))
        assertEquals(Languages.all.size, Languages.all.map { it.first }.distinct().size)
    }

    @Test fun readsGoogle() {
        val t = TranslateWire.readGoogle("""{"sentences":[{"trans":"Selamat pagi. ","orig":"Good morning. "},{"trans":"Apa khabar?","orig":"How are you?"},{"translit":"abc"}],"dict":[{"pos":"noun","terms":["a","b"]}],"src":"en"}""")!!
        assertEquals("Selamat pagi. Apa khabar?", t.text)
        assertEquals("en", t.from)
        assertEquals("abc", t.sound)
        assertEquals(listOf("noun" to listOf("a", "b")), t.meanings)
        assertNull(TranslateWire.readGoogle("{}"))
    }

    @Test fun readsTheOthers() {
        assertEquals("Helo", TranslateWire.readMemory("""{"responseData":{"translatedText":"Helo","detectedLanguage":"en-GB"},"responseStatus":200}""")!!.text)
        assertNull(TranslateWire.readMemory("""{"responseData":{"translatedText":"INVALID LANGUAGE PAIR"},"responseStatus":"403"}"""))
        assertEquals("fr", TranslateWire.readLibre("""{"translatedText":"Hi","detectedLanguage":{"language":"fr","confidence":90}}""")!!.from)
        assertNull(TranslateWire.readLibre("""{"error":"no"}"""))
        assertEquals("https://t.test/translate", TranslateWire.libreUrl(" t.test/ "))
        assertEquals("http://10.0.0.2:5000/translate", TranslateWire.libreUrl("http://10.0.0.2:5000/translate"))
        assertNull(TranslateWire.libreUrl("not an address"))
        assertEquals("zh", JSONObject(TranslateWire.libreBody("a", "auto", "zh-CN", "")).getString("target"))
    }

    @Test fun longTextGoesInPieces() {
        for (text in listOf("Some words here. ".repeat(100), "汉字".repeat(600), "x".repeat(2000), "😀".repeat(400))) {
            val parts = TranslateWire.memoryParts(text)
            assertTrue(parts.all { it.toByteArray().size <= 480 })
            assertEquals(text.filterNot { it.isWhitespace() }, parts.joinToString("").filterNot { it.isWhitespace() })
        }
    }

    @Test fun picksServiceAndTarget() {
        assertEquals(listOf("libre"), TranslateWire.order("libre", true))
        assertEquals(listOf("google", "memory"), TranslateWire.order("google", true))
        assertEquals(listOf("google"), TranslateWire.order("google", false))
        assertEquals("en", TranslateWire.otherTarget("ms", "ms", "en"))
        assertNull(TranslateWire.otherTarget("en", "ms", "en"))
        assertEquals("en", TranslateWire.otherTarget("id", "ms", "en", same = true))
        assertNull(TranslateWire.otherTarget("id", "ms", "", same = true))
        assertNull(TranslateWire.otherTarget("en", "en", "en"))
    }
}
