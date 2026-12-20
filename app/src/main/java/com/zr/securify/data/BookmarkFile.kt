package com.zr.securify.data

/**
 * The bookmarks file every browser reads and writes (the old Netscape HTML
 * format): folders are <DT><H3> headings followed by a <DL> list, and each
 * bookmark is a <DT><A HREF> link. Chrome, Firefox, Edge, Safari and Brave
 * all export and import this.
 */
object BookmarkFile {
    sealed class Node {
        class Link(val title: String, val url: String, val time: Long?) : Node()
        class Folder(val name: String, val children: List<Node>) : Node()
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun unesc(s: String) = s
        .replace(Regex("&#(\\d+);")) { m -> m.groupValues[1].toIntOrNull()?.let { String(Character.toChars(it)) } ?: m.value }
        .replace(Regex("&#x([0-9a-fA-F]+);")) { m -> m.groupValues[1].toIntOrNull(16)?.let { String(Character.toChars(it)) } ?: m.value }
        .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&nbsp;", " ").replace("&amp;", "&")

    fun write(root: Node.Folder): String {
        val sb = StringBuilder()
        sb.append("<!DOCTYPE NETSCAPE-Bookmark-file-1>\n")
        sb.append("<!-- This is an automatically generated file. It will be read and overwritten. DO NOT EDIT! -->\n")
        sb.append("<META HTTP-EQUIV=\"Content-Type\" CONTENT=\"text/html; charset=UTF-8\">\n")
        sb.append("<TITLE>Bookmarks</TITLE>\n<H1>Bookmarks</H1>\n")
        fun list(f: Node.Folder, depth: Int) {
            val pad = "    ".repeat(depth)
            sb.append(pad).append("<DL><p>\n")
            for (c in f.children) when (c) {
                is Node.Link -> {
                    sb.append(pad).append("    <DT><A HREF=\"").append(esc(c.url)).append('"')
                    if (c.time != null && c.time > 0) sb.append(" ADD_DATE=\"").append(c.time / 1000).append('"')
                    sb.append('>').append(esc(c.title)).append("</A>\n")
                }
                is Node.Folder -> {
                    sb.append(pad).append("    <DT><H3>").append(esc(c.name)).append("</H3>\n")
                    list(c, depth + 1)
                }
            }
            sb.append(pad).append("</DL><p>\n")
        }
        list(root, 0)
        return sb.toString()
    }

    private val token = Regex(
        "<\\s*(dl)\\b[^>]*>|<\\s*/\\s*(dl)\\s*>|<\\s*h3\\b[^>]*>(.*?)<\\s*/\\s*h3\\s*>|<\\s*a\\b([^>]*)>(.*?)<\\s*/\\s*a\\s*>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val href = Regex("\\bhref\\s*=\\s*(\"([^\"]*)\"|'([^']*)'|([^\\s>]+))", RegexOption.IGNORE_CASE)
    private val addDate = Regex("\\badd_date\\s*=\\s*\"?(\\d+)", RegexOption.IGNORE_CASE)
    private val tags = Regex("<[^>]*>")

    /**
     * Reads a bookmarks file. Only web links are kept. The browser's own top
     * folders (like "Bookmarks bar") come back as folders, so nothing is lost.
     */
    fun read(html: String): Node.Folder {
        class Building(val name: String) { val children = ArrayList<Node>() }
        val stack = ArrayList<Building>()
        val root = Building("")
        stack += root
        var pendingName: String? = null
        var sawFirstList = false
        for (m in token.findAll(html)) {
            when {
                m.groups[1] != null -> {
                    // The first list is the top level itself.
                    if (!sawFirstList && pendingName == null) { sawFirstList = true; continue }
                    sawFirstList = true
                    stack += Building(pendingName ?: "Imported")
                    pendingName = null
                }
                m.groups[2] != null -> {
                    if (stack.size > 1) {
                        val done = stack.removeAt(stack.size - 1)
                        stack.last().children += Node.Folder(done.name, done.children)
                    }
                }
                m.groups[3] != null -> pendingName = unesc(tags.replace(m.groupValues[3], "")).trim()
                m.groups[4] != null -> {
                    val attrs = m.groupValues[4]
                    val h = href.find(attrs)?.let { it.groupValues[2].ifEmpty { it.groupValues[3] }.ifEmpty { it.groupValues[4] } }
                        ?.let { unesc(it).trim() } ?: continue
                    if (!h.startsWith("http://", true) && !h.startsWith("https://", true)) continue
                    val time = addDate.find(attrs)?.groupValues?.get(1)?.toLongOrNull()?.let { if (it < 100_000_000_000L) it * 1000 else it }
                    stack.last().children += Node.Link(unesc(tags.replace(m.groupValues[5], "")).trim(), h, time)
                }
            }
        }
        // A file that never closed its lists.
        while (stack.size > 1) {
            val done = stack.removeAt(stack.size - 1)
            stack.last().children += Node.Folder(done.name, done.children)
        }
        return Node.Folder("", root.children)
    }

    fun count(f: Node.Folder): Int = f.children.sumOf { if (it is Node.Folder) count(it) else 1 }
}
