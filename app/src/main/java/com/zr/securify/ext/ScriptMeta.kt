package com.zr.securify.ext

import java.security.MessageDigest
import java.util.Locale

/** The block of comments at the top of a userscript that says what it is and where it runs. */
class ScriptMeta(private val all: Map<String, List<String>>, locale: Locale = Locale.getDefault()) {
    private fun one(key: String) = all[key]?.lastOrNull()?.takeIf { it.isNotBlank() }
    private fun many(vararg keys: String) = keys.flatMap { all[it].orEmpty() }.filter { it.isNotBlank() }.distinct()
    private fun local(key: String, l: Locale) = one("$key:${l.toLanguageTag()}") ?: one("$key:${l.language}") ?: one(key)

    val name = local("name", locale) ?: "Script"
    /** The name without translation, which with the namespace tells scripts apart. */
    val plainName = one("name") ?: "Script"
    val space = one("namespace").orEmpty()
    val about = local("description", locale).orEmpty()
    val version = one("version") ?: "0"
    val author = one("author").orEmpty()
    val icon = one("icon64") ?: one("icon") ?: one("iconURL")
    val home = one("homepageURL") ?: one("homepage") ?: one("website") ?: one("supportURL")
    val grants = many("grant").toSet()
    val requires = many("require")
    /** Name to address. */
    val resources: Map<String, String> = many("resource").mapNotNull { r -> r.split(Regex("\\s+"), 2).takeIf { it.size == 2 }?.let { it[0] to it[1].trim() } }.toMap()
    val connects = many("connect").map { it.lowercase() }.toSet()
    val runAt = when (one("run-at")) { "document-start" -> "document_start"; "document-body" -> "document_body"; "document-end" -> "document_end"; "context-menu" -> "menu"; else -> "document_idle" }
    val framesToo = "noframes" !in all
    val updateUrl = one("updateURL") ?: one("downloadURL")
    val downloadUrl = one("downloadURL") ?: one("updateURL")
    /** Kept away from the page's own scripts, when the writer asks for it. */
    val apart = one("inject-into") == "content" || one("sandbox")?.lowercase().let { it == "dom" || it == "isolatedworld" }

    val matches = many("match")
    val includes = many("include")
    val excludes: List<String> = many("exclude").mapNotNull(UrlRules::include) + many("exclude-match").mapNotNull(UrlRules::match)

    /** Every page rule as a regular expression. With none at all, it runs everywhere, as writers expect. */
    val rules: List<String> = (matches.mapNotNull { UrlRules.match(it) ?: UrlRules.include(it) } + includes.mapNotNull(UrlRules::include)).ifEmpty { if (matches.isEmpty() && includes.isEmpty()) listOf("^https?://") else emptyList() }

    val origins: Set<String> = if (includes.isNotEmpty() || matches.isEmpty()) setOf("*") else UrlRules.origins(matches)

    /** The same script in a later version has the same ID. */
    val id: String = MessageDigest.getInstance("SHA-256").digest("$space\n$plainName".toByteArray()).take(8).joinToString("") { "%02x".format(it) }

    /** Where it runs, in a few words. */
    val where: String get() {
        val names = (matches + includes).map { r -> if (r == "*" || r == "<all_urls>") "*" else Regex("://(?:\\*\\.|www\\.)?([^/:]+)").find(r)?.groupValues?.get(1) ?: "*" }.distinct()
        return when {
            names.isEmpty() || names.any { it == "*" } -> "Every site"
            names.size <= 2 -> names.joinToString(", ")
            else -> "${names[0]} and ${names.size - 1} more"
        }
    }

    companion object {
        private val BLOCK = Regex("//[ \\t]*==UserScript==[ \\t]*\\r?\\n([\\s\\S]*?)//[ \\t]*==/UserScript==")

        fun read(code: String, locale: Locale = Locale.getDefault()): ScriptMeta? {
            val block = BLOCK.find(code)?.groupValues?.get(1) ?: return null
            val all = LinkedHashMap<String, MutableList<String>>()
            for (line in block.lines()) {
                val m = Regex("^\\s*//\\s*@([\\w:-]+)(?:\\s+(.*?))?\\s*$").find(line) ?: continue
                all.getOrPut(m.groupValues[1]) { ArrayList() } += m.groupValues[2]
            }
            return ScriptMeta(all, locale)
        }

        /** Links that offer a userscript rather than a page. */
        fun isLink(url: String): Boolean = url.startsWith("http") && url.substringBefore('#').substringBefore('?').endsWith(".user.js", true) && !PAGE.containsMatchIn(url)

        /** Code sites show a file on a page with the same name. */
        private val PAGE = Regex("^https?://(?:www\\.)?(?:github\\.com/[^/]+/[^/]+/(?:blob|blame|edit|commits)/|gitlab\\.com/.*/-/(?:blob|blame)/)")

        fun blank(host: String?): String = """
            // ==UserScript==
            // @name         My script
            // @namespace    secur-ify
            // @version      1.0
            // @description  What it does
            // @match        ${if (host.isNullOrEmpty()) "https://example.com/*" else "*://$host/*"}
            // @grant        none
            // ==/UserScript==

            (function () {
                'use strict';

                // Your code here

            })();
        """.trimIndent() + "\n"
    }
}
