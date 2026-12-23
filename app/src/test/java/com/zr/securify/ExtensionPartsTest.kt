package com.zr.securify

import com.zr.securify.ext.Crx
import com.zr.securify.ext.ExtManifest
import com.zr.securify.ext.ExtProblem
import com.zr.securify.ext.NetRules
import com.zr.securify.ext.ScriptMeta
import com.zr.securify.ext.UrlRules
import com.zr.securify.net.AdFilter
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ExtensionPartsTest {
    private fun matches(pattern: String, url: String) = UrlRules.hits(listOfNotNull(UrlRules.match(pattern)), url)
    private fun includes(rule: String, url: String) = UrlRules.hits(listOfNotNull(UrlRules.include(rule)), url)

    @Test fun matchPatterns() {
        assertTrue(matches("<all_urls>", "https://a.example/x"))
        assertTrue(matches("*://*.example.com/*", "https://example.com/"))
        assertTrue(matches("*://*.example.com/*", "http://a.b.example.com:8080/x?y#z"))
        assertFalse(matches("*://*.example.com/*", "https://notexample.com/"))
        // The site name in a path or before an @ must not count.
        assertFalse(matches("*://*.example.com/*", "https://evil.test/example.com/"))
        assertFalse(matches("*://*.example.com/*", "https://evil.test?.example.com/"))
        assertFalse(matches("https://example.com/*", "http://example.com/"))
        assertTrue(matches("https://example.com/a*c", "https://example.com/abc#frag"))
        assertFalse(matches("https://example.com/a", "https://example.com/ab"))
        assertNull(UrlRules.match("file:///*"))
        assertNull(UrlRules.match("chrome://settings/*"))
    }

    @Test fun userscriptIncludes() {
        assertTrue(includes("http*://www.example.com/watch*", "https://www.example.com/watch?v=1"))
        assertTrue(includes("/^https:\\/\\/ex.mple\\.com\\//", "https://example.com/x"))
        assertTrue(includes("https://www.google.tld/*", "https://www.google.co.uk/search"))
        assertNull(UrlRules.include("/([/"))
    }

    @Test fun originsKeepScriptsOffOtherSites() {
        assertEquals(setOf("https://example.com", "https://*.example.com", "http://example.com", "http://*.example.com"), UrlRules.origins(listOf("*://*.example.com/*")))
        assertEquals(setOf("https://a.test"), UrlRules.origins(listOf("https://a.test/x/*")))
        assertEquals(setOf("*"), UrlRules.origins(listOf("https://a.test/*", "*://*/*")))
    }

    @Test fun storeLinks() {
        val id = "abcdefghijklmnopabcdefghijklmnop"
        assertEquals(id, Crx.storeId("https://chromewebstore.google.com/detail/some-name/$id?hl=en"))
        assertEquals(id, Crx.storeId("https://chrome.google.com/webstore/detail/$id"))
        assertEquals(id, Crx.storeId("https://microsoftedge.microsoft.com/addons/detail/name/$id"))
        assertNull(Crx.storeId("https://evil.test/chromewebstore.google.com/detail/x/$id"))
        assertEquals(id, Crx.idIn(" $id "))
        assertNull(Crx.idIn("hello"))
    }

    @Test fun versions() {
        assertTrue(Crx.compare("1.10", "1.9") > 0)
        assertEquals(0, Crx.compare("1.0", "1.0.0"))
        assertTrue(Crx.compare("2.0", "2.0-beta") > 0)
        assertTrue(Crx.compare("2024.1.2", "2024.1.10") < 0)
    }

    private fun zip(vararg files: Pair<String, String>) = ByteArrayOutputStream().also { b ->
        ZipOutputStream(b).use { z -> for ((n, t) in files) { z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() } }
    }.toByteArray()

    private fun le(n: Int) = ByteArray(4) { (n shr (8 * it)).toByte() }
    private fun field(n: Int, b: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        fun num(v: Int) { var x = v; while (x > 127) { out.write(x and 127 or 128); x = x ushr 7 }; out.write(x) }
        num(n shl 3 or 2); num(b.size); out.write(b)
        return out.toByteArray()
    }

    /** A file signed the way Chrome's store does it. */
    private fun crx(zip: ByteArray): Pair<String, ByteArray> {
        val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val hash = java.security.MessageDigest.getInstance("SHA-256").digest(pair.public.encoded).copyOf(16)
        val signed = field(1, hash)
        val sign = Signature.getInstance("SHA256withRSA").run {
            initSign(pair.private); update("CRX3 SignedData\u0000".toByteArray()); update(le(signed.size)); update(signed); update(zip); sign()
        }
        val header = field(2, field(1, pair.public.encoded) + field(2, sign)) + field(10000, signed)
        return Crx.idOf(pair.public.encoded) to "Cr24".toByteArray() + le(3) + le(header.size) + header + zip
    }

    private fun temp(b: ByteArray) = File.createTempFile("ext", ".crx").apply { writeBytes(b); deleteOnExit() }

    @Test fun signedFileOpensAndChangedOneDoesNot() {
        val (id, bytes) = crx(zip("manifest.json" to "{\"name\":\"T\",\"version\":\"1\"}", "a/b.js" to "1"))
        val f = temp(bytes)
        val head = Crx.check(f, id)
        assertEquals(id, head.id)
        val dir = Files.createTempDirectory("ext").toFile()
        Crx.unpack(f, head.zipAt, dir)
        assertEquals("1", File(dir, "a/b.js").readText())
        assertThrows(ExtProblem::class.java) { Crx.check(f, "a".repeat(32)) }
        bytes[bytes.size - 30] = (bytes[bytes.size - 30] + 1).toByte()
        assertThrows(ExtProblem::class.java) { Crx.check(temp(bytes), id) }
        assertThrows(ExtProblem::class.java) { Crx.check(temp("<html>".toByteArray() + ByteArray(20))) }
        // A plain zip proves nothing, so it can't stand in for a store download.
        assertThrows(ExtProblem::class.java) { Crx.check(temp(zip("manifest.json" to "{}")), id) }
    }

    @Test fun zipCannotWriteOutsideItsFolder() {
        val dir = Files.createTempDirectory("ext").toFile()
        val f = temp(zip("../evil.js" to "x"))
        assertThrows(ExtProblem::class.java) { Crx.unpack(f, 0, dir) }
        assertFalse(File(dir.parentFile, "evil.js").exists())
    }

    @Test fun manifestInTheirLanguage() {
        val dir = Files.createTempDirectory("ext").toFile()
        File(dir, "_locales/en").mkdirs(); File(dir, "_locales/ms").mkdirs()
        File(dir, "_locales/en/messages.json").writeText("""{"n":{"message":"Hello"},"d":{"message":"By ${'$'}WHO${'$'}","placeholders":{"who":{"content":"me"}}}}""")
        File(dir, "_locales/ms/messages.json").writeText("""{"n":{"message":"Hai"}}""")
        File(dir, "manifest.json").writeText(
            """{"manifest_version":3,"name":"__MSG_n__","description":"__MSG_d__","version":"1.2","default_locale":"en",
            "action":{"default_popup":"/pop.html"},"icons":{"16":"a.png","128":"b.png"},"permissions":["storage","tabs"],"host_permissions":["https://*.site.test/*"],
            "background":{"service_worker":"sw.js","type":"module"},"content_scripts":[{"matches":["https://x.test/*"],"js":["c.js"],"run_at":"document_start"}],
            "web_accessible_resources":[{"resources":["img/*"],"matches":["https://x.test/*"]}]}""",
        )
        val m = ExtManifest.load(dir, Locale.forLanguageTag("ms-MY")).first
        assertEquals("Hai", m.name)
        assertEquals("By me", m.about)
        assertEquals("pop.html", m.popup)
        assertEquals("b.png", m.icon)
        assertTrue(m.workerModule && !m.stays && m.version3)
        assertEquals("document_start", m.scripts.single().runAt)
        assertEquals(listOf("Read and change site.test, x.test", "See the pages in your tabs"), m.asks().map { it.words })
        assertTrue(UrlRules.hits(m.shared.single().files, "img/a.png"))
        File(dir, "manifest.json").writeText("""{"name":"x","version":"1","theme":{}}""")
        assertThrows(ExtProblem::class.java) { ExtManifest.load(dir) }
    }

    @Test fun scriptHeader() {
        val m = ScriptMeta.read(
            """
            // ==UserScript==
            // @name        Dark
            // @name:ms     Gelap
            // @namespace   test
            // @version     1.2
            // @match       https://*.site.test/*
            // @exclude     *://*/login*
            // @require     https://cdn.test/a.js
            // @resource    css https://cdn.test/a.css
            // @grant       GM_getValue
            // @grant       GM.xmlHttpRequest
            // @connect     API.test
            // @run-at      document-start
            // @noframes
            // ==/UserScript==
            alert(1)
            """.trimIndent(), Locale.forLanguageTag("ms"),
        )!!
        assertEquals("Gelap", m.name)
        assertEquals("site.test", m.where)
        assertEquals(mapOf("css" to "https://cdn.test/a.css"), m.resources)
        assertEquals(setOf("api.test"), m.connects)
        assertEquals("document_start", m.runAt)
        assertFalse(m.framesToo)
        assertTrue(UrlRules.hits(m.rules, "https://a.site.test/x"))
        assertTrue(UrlRules.hits(m.excludes, "https://a.site.test/login?x"))
        assertNull(ScriptMeta.read("alert(1)"))
        assertNotNull(ScriptMeta.read(ScriptMeta.blank("a.test")))
        assertTrue(ScriptMeta.isLink("https://x.test/a.user.js?v=2"))
        assertFalse(ScriptMeta.isLink("https://x.test/?q=a.user.js"))
    }

    @Test fun blockRules() {
        val r = NetRules()
        assertTrue(r.put("s", JSONArray("""[
            {"id":1,"action":{"type":"block"},"condition":{"urlFilter":"||ads.test^"}},
            {"id":2,"action":{"type":"allow"},"condition":{"urlFilter":"||ads.test/ok"}},
            {"id":3,"priority":2,"action":{"type":"block"},"condition":{"urlFilter":"tracker","resourceTypes":["script"],"initiatorDomains":["news.test"]}}]""")))
        fun b(url: String, host: String, page: String = "p.test", kind: Int = AdFilter.T_IMAGE) = r.blocks(url, host, page, kind)
        assertTrue(b("https://x.ads.test/a.png", "x.ads.test"))
        assertFalse(b("https://notads.test/a.png", "notads.test"))
        assertFalse(b("https://ads.test/ok.png", "ads.test"))
        assertTrue(b("https://c.test/Tracker.js", "c.test", "www.news.test", AdFilter.T_SCRIPT))
        assertFalse(b("https://c.test/tracker.png", "c.test", "www.news.test"))
        assertFalse(r.put("big", JSONArray(List(NetRules.MOST + 1) { org.json.JSONObject() })))
    }
}
