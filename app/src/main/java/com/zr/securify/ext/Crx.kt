package com.zr.securify.ext

import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.zip.ZipInputStream

/** Why an extension can't be added, in words for the person. */
class ExtProblem(message: String) : Exception(message)

/**
 * Chrome's extension file: a header with a signature, then a zip. An extension's ID is made from the
 * key that signed it, so checking both proves the file is the one the ID stands for.
 */
object Crx {
    private const val MOST_FILES = 20_000
    private const val MOST_BYTES = 250L shl 20

    private val STORE = Regex("^https?://(?:chromewebstore\\.google\\.com/(?:detail|webstore/detail)|chrome\\.google\\.com/webstore/detail|microsoftedge\\.microsoft\\.com/addons/detail)/(?:[^/?#]*/)?([a-p]{32})(?:[/?#].*)?$")

    /** The extension a store page is about, or null. */
    fun storeId(url: String): String? = STORE.find(url)?.groupValues?.get(1)

    /** An ID from a store link, or typed in on its own. */
    fun idIn(text: String): String? = storeId(text.trim()) ?: text.trim().takeIf { it.matches(Regex("[a-p]{32}")) }

    fun fromEdge(url: String): Boolean = url.contains("//microsoftedge.microsoft.com/")

    fun downloadUrl(id: String, chrome: String, edge: Boolean = false): String =
        if (edge) "https://edge.microsoft.com/extensionwebstorebase/v1/crx?response=redirect&prod=chromiumcrx&prodchannel=&x=id%3D$id%26installsource%3Dondemand%26uc"
        else "https://clients2.google.com/service/update2/crx?response=redirect&os=linux&arch=arm64&os_arch=arm64&nacl_arch=arm&prod=chromiumcrx&prodchannel=unknown&prodversion=$chrome.0.0.0&acceptformat=crx2,crx3&x=id%3D$id%26uc"

    fun idOf(key: ByteArray): String = letters(MessageDigest.getInstance("SHA-256").digest(key).copyOf(16))

    private fun letters(id: ByteArray): String = buildString { for (b in id) { append('a' + ((b.toInt() shr 4) and 15)); append('a' + (b.toInt() and 15)) } }

    /** What's inside [file]: its proven ID (null for a plain zip) and where its zip starts. */
    class Head(val id: String?, val zipAt: Long)

    fun check(file: File, want: String? = null): Head {
        val head = FileInputStream(file).use { s ->
            val magic = s.take(4)
            if (magic.size == 4 && magic[0] == 'P'.code.toByte() && magic[1] == 'K'.code.toByte()) {
                if (want != null) throw ExtProblem("The store sent something unexpected")
                return Head(null, 0)
            }
            if (!magic.contentEquals("Cr24".toByteArray())) throw ExtProblem("This isn't an extension file")
            when (int(s.take(4))) {
                3 -> crx3(file, s)
                2 -> crx2(file, s)
                else -> throw ExtProblem("This extension file is of an unknown kind")
            }
        }
        if (want != null && head.id != want) throw ExtProblem("The file isn't the extension you picked")
        return head
    }

    private fun crx3(file: File, s: InputStream): Head {
        val length = int(s.take(4))
        if (length <= 0 || length > 1 shl 20) throw ExtProblem("The extension file is damaged")
        val header = fields(s.take(length))
        val signed = header.firstOrNull { it.first == 10000 }?.second ?: throw ExtProblem("The extension file isn't signed")
        val id = fields(signed).firstOrNull { it.first == 1 }?.second?.takeIf { it.size == 16 } ?: throw ExtProblem("The extension file isn't signed")
        val zipAt = 12L + length
        // The one made with the key the ID comes from. Others, like the store's own, may be there too.
        for ((algorithm, field) in listOf("SHA256withRSA" to 2, "SHA256withECDSA" to 3)) for ((n, proof) in header) {
            if (n != field) continue
            val parts = fields(proof)
            val key = parts.firstOrNull { it.first == 1 }?.second ?: continue
            if (idOf(key) != letters(id)) continue
            val sign = parts.firstOrNull { it.first == 2 }?.second ?: continue
            val v = Signature.getInstance(algorithm)
            v.initVerify(KeyFactory.getInstance(if (field == 2) "RSA" else "EC").generatePublic(X509EncodedKeySpec(key)))
            v.update("CRX3 SignedData\u0000".toByteArray())
            v.update(bytes(signed.size))
            v.update(signed)
            feed(file, zipAt, v)
            if (!v.verify(sign)) throw ExtProblem("The extension file was changed on the way")
            return Head(letters(id), zipAt)
        }
        throw ExtProblem("The extension file isn't signed by its maker")
    }

    private fun crx2(file: File, s: InputStream): Head {
        val keySize = int(s.take(4))
        val signSize = int(s.take(4))
        if (keySize !in 1..65536 || signSize !in 1..65536) throw ExtProblem("The extension file is damaged")
        val key = s.take(keySize)
        val sign = s.take(signSize)
        val zipAt = 16L + keySize + signSize
        val v = Signature.getInstance("SHA1withRSA")
        v.initVerify(KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(key)))
        feed(file, zipAt, v)
        if (!v.verify(sign)) throw ExtProblem("The extension file was changed on the way")
        return Head(idOf(key), zipAt)
    }

    private fun feed(file: File, from: Long, v: Signature) = FileInputStream(file).use { s ->
        s.channel.position(from)
        val part = ByteArray(64 * 1024)
        while (true) { val n = s.read(part); if (n < 0) break; v.update(part, 0, n) }
    }

    private fun InputStream.take(n: Int): ByteArray {
        val out = ByteArray(n)
        var at = 0
        while (at < n) { val r = read(out, at, n - at); if (r < 0) throw ExtProblem("The extension file is cut short"); at += r }
        return out
    }

    private fun int(b: ByteArray): Int = (b[0].toInt() and 255) or ((b[1].toInt() and 255) shl 8) or ((b[2].toInt() and 255) shl 16) or ((b[3].toInt() and 255) shl 24)
    private fun bytes(n: Int) = ByteArray(4) { (n shr (8 * it)).toByte() }

    /** The byte fields of a protobuf message, which is all the header uses. */
    private fun fields(b: ByteArray): List<Pair<Int, ByteArray>> {
        val out = ArrayList<Pair<Int, ByteArray>>()
        var at = 0
        fun number(): Long {
            var v = 0L
            var shift = 0
            while (true) {
                if (at >= b.size || shift > 63) throw ExtProblem("The extension file is damaged")
                val x = b[at++].toInt()
                v = v or ((x and 127).toLong() shl shift)
                if (x and 128 == 0) return v
                shift += 7
            }
        }
        while (at < b.size) {
            val tag = number()
            when ((tag and 7).toInt()) {
                0 -> number()
                1 -> at += 8
                5 -> at += 4
                2 -> {
                    val n = number()
                    if (n < 0 || n > b.size - at) throw ExtProblem("The extension file is damaged")
                    out += (tag shr 3).toInt() to b.copyOfRange(at, at + n.toInt())
                    at += n.toInt()
                }
                else -> throw ExtProblem("The extension file is damaged")
            }
        }
        return out
    }

    /** Unpacks the zip into [dir]. Names that point outside it are refused. */
    fun unpack(file: File, zipAt: Long, dir: File) {
        val root = dir.canonicalPath + File.separator
        var files = 0
        var total = 0L
        FileInputStream(file).use { raw ->
            raw.channel.position(zipAt)
            val zip = ZipInputStream(BufferedInputStream(raw, 64 * 1024))
            val part = ByteArray(64 * 1024)
            while (true) {
                val e = zip.nextEntry ?: break
                val name = e.name.replace('\\', '/')
                val to = File(dir, name)
                if (!(to.canonicalPath + File.separator).startsWith(root)) throw ExtProblem("The extension file isn't safe to open")
                if (e.isDirectory || name.startsWith("_metadata/")) continue
                if (++files > MOST_FILES) throw ExtProblem("This extension is too big")
                to.parentFile?.mkdirs()
                to.outputStream().use { o ->
                    while (true) {
                        val n = zip.read(part)
                        if (n < 0) break
                        total += n
                        if (total > MOST_BYTES) throw ExtProblem("This extension is too big")
                        o.write(part, 0, n)
                    }
                }
            }
        }
        if (files == 0) throw ExtProblem("The extension file is empty")
    }

    /** Which of two versions like "1.10.2" is newer: above zero when [a] is. */
    fun compare(a: String, b: String): Int {
        val x = a.trim().removePrefix("v").split('.', '-', '_', '+')
        val y = b.trim().removePrefix("v").split('.', '-', '_', '+')
        for (i in 0 until maxOf(x.size, y.size)) {
            val p = x.getOrElse(i) { "0" }
            val q = y.getOrElse(i) { "0" }
            val m = p.toLongOrNull()
            val n = q.toLongOrNull()
            val c = when {
                m != null && n != null -> m.compareTo(n)
                // "beta" comes before the number it leads up to.
                m != null -> 1
                n != null -> -1
                else -> p.compareTo(q)
            }
            if (c != 0) return c
        }
        return 0
    }
}
