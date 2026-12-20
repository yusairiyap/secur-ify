package com.zr.securify.core

import java.io.File
import java.nio.charset.Charset
import java.util.zip.ZipFile

/** Reads zip and RAR files: what's inside, and one file taken out at a time. */
object Archives {
    class Entry(val path: String, val size: Long, val dir: Boolean, val locked: Boolean)

    /** A reason the archive can't be opened, worded for the person. */
    class Problem(message: String) : Exception(message)

    private fun isRar(file: File) = file.name.lowercase().endsWith(".rar") ||
        runCatching { file.inputStream().use { s -> val b = ByteArray(4); s.read(b); String(b, Charsets.ISO_8859_1) == "Rar!" } }.getOrDefault(false)

    private fun clean(p: String) = p.replace('\\', '/').trimStart('/')

    private fun openZip(file: File): ZipFile =
        try { ZipFile(file, Charsets.UTF_8) } catch (e: IllegalArgumentException) { ZipFile(file, Charset.forName("IBM437")) }

    fun list(file: File): List<Entry> {
        if (isRar(file)) {
            try {
                com.github.junrar.Archive(file).use { a ->
                    return a.fileHeaders.map { h -> Entry(clean(h.fileName), h.fullUnpackSize, h.isDirectory, h.isEncrypted) }
                }
            } catch (e: com.github.junrar.exception.UnsupportedRarV5Exception) {
                throw Problem("This RAR file uses the newer RAR 5 format, which secur-ify can't open yet. Open it in another app.")
            } catch (e: Problem) {
                throw e
            } catch (e: Exception) {
                throw Problem("This RAR file couldn't be read. It may be damaged or locked with a password.")
            }
        }
        try {
            openZip(file).use { z ->
                return z.entries().toList().map { e -> Entry(clean(e.name), e.size.coerceAtLeast(0), e.isDirectory, false) }
            }
        } catch (e: Exception) {
            throw Problem("This zip file couldn't be read. It may be damaged.")
        }
    }

    /** Takes [path] out of [file] into [out]. */
    fun extract(file: File, path: String, out: File) {
        out.parentFile?.mkdirs()
        if (isRar(file)) {
            com.github.junrar.Archive(file).use { a ->
                val h = a.fileHeaders.firstOrNull { clean(it.fileName) == path } ?: throw Problem("That file isn't in the archive any more")
                if (h.isEncrypted) throw Problem("This file is locked with a password")
                out.outputStream().use { a.extractFile(h, it) }
            }
            return
        }
        openZip(file).use { z ->
            val e = z.entries().toList().firstOrNull { clean(it.name) == path } ?: throw Problem("That file isn't in the archive any more")
            try {
                z.getInputStream(e).use { input -> out.outputStream().use { input.copyTo(it) } }
            } catch (x: java.util.zip.ZipException) {
                throw Problem("This file couldn't be taken out. It may be locked with a password")
            }
        }
    }
}
