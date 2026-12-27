package com.zr.securify.data

/** Folders inside the downloads folder, written like "Trips/2026". The downloads folder itself is "". */
object FolderPath {
    /** A name a folder or file can have on any phone, or null when nothing usable is left of it. */
    fun clean(name: String): String? = name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().trimStart('.').trimEnd('.', ' ').take(80).trim()
        .takeIf { it.isNotEmpty() && it.any { c -> c != '_' } }

    fun join(folder: String, name: String) = if (folder.isEmpty()) name else "$folder/$name"
    fun parent(path: String) = path.substringBeforeLast('/', "")
    fun name(path: String) = path.substringAfterLast('/')
    fun isInside(path: String, folder: String) = folder.isEmpty() || path == folder || path.startsWith("$folder/")

    /** Every folder there is: the ones given and the ones around them. */
    fun all(paths: Iterable<String>): List<String> {
        val out = java.util.TreeSet(String.CASE_INSENSITIVE_ORDER)
        for (p in paths) { var at = p; while (at.isNotEmpty()) { out += at; at = parent(at) } }
        return out.toList()
    }

    /** The folders right inside [folder]. */
    fun inside(folder: String, all: List<String>) = all.filter { it.isNotEmpty() && parent(it) == folder }

    /** Where [path] is once [from] is called [to]. */
    fun moved(path: String, from: String, to: String) = if (path == from) to else if (path.startsWith("$from/")) to + path.substring(from.length) else path

    /** A name somebody typed for a file called [was]. Left out by accident, the ending comes back: without it no app would know the file. */
    fun withEnd(typed: String, was: String): String {
        val end = was.substringAfterLast('.', "")
        val has = typed.substringAfterLast('.', "")
        // "Version 2.1" doesn't end in a kind of file.
        return if (end.isEmpty() || has.equals(end, true) || has.length in 1..8 && has.all { it.isLetterOrDigit() } && has.any { it.isLetter() }) typed else "$typed.$end"
    }

    /** [name], or "name (1)" and so on while it's [taken]. */
    fun free(name: String, taken: (String) -> Boolean): String {
        if (!taken(name)) return name
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var i = 1
        while (taken("$base ($i)$ext")) i++
        return "$base ($i)$ext"
    }
}
