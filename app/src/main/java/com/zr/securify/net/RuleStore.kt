package com.zr.securify.net

import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * The text of every filter list in use, left in its files. The files are mapped, so the
 * phone reads the parts that are needed and can drop them again; none of it counts
 * against the app's own memory. A line is known by one number: where it starts.
 *
 * An updated list is a new file put in the old one's place, so the text here never changes.
 */
internal class RuleText(files: List<File>, extra: String) {
    private val parts = ArrayList<ByteBuffer>()
    private val starts = ArrayList<Int>()
    private var size = 0

    init {
        for (f in files) runCatching {
            FileInputStream(f).use { s -> s.channel.use { c -> add(c.map(FileChannel.MapMode.READ_ONLY, 0, c.size())) } }
        }
        if (extra.isNotBlank()) add(ByteBuffer.wrap(extra.toByteArray()))
    }

    private fun add(b: ByteBuffer) {
        // Lines are numbered with an Int. Two gigabytes of lists is far past what anyone uses.
        if (b.limit() == 0 || size.toLong() + b.limit() > Int.MAX_VALUE) return
        parts.add(b)
        starts.add(size)
        size += b.limit()
    }

    /** Calls [use] with every line and where it starts. */
    fun forEach(use: (line: String, at: Int) -> Unit) {
        val chunk = ByteArray(64 * 1024)
        for ((n, part) in parts.withIndex()) {
            val b = part.duplicate()
            var held = ByteArray(1024)
            var len = 0
            var lineAt = 0
            var read = 0
            fun end(next: Int) {
                if (len > 0) use(String(held, 0, len, Charsets.UTF_8), starts[n] + lineAt)
                len = 0
                lineAt = next
            }
            while (b.hasRemaining()) {
                val got = minOf(chunk.size, b.remaining())
                b.get(chunk, 0, got)
                var from = 0
                for (i in 0..got) {
                    if (i < got && chunk[i] != NEWLINE) continue
                    val more = i - from
                    if (len + more > held.size) held = held.copyOf(maxOf(held.size * 2, len + more))
                    System.arraycopy(chunk, from, held, len, more)
                    len += more
                    if (i < got) end(read + i + 1)
                    from = i + 1
                }
                read += got
            }
            end(read)
        }
    }

    /** The line that starts at [at]. */
    fun line(at: Int): String {
        var n = parts.size - 1
        while (starts[n] > at) n--
        val b = parts[n].duplicate()
        b.position(at - starts[n])
        var out = ByteArray(256)
        var len = 0
        while (b.hasRemaining()) {
            if (len == out.size) out = out.copyOf(out.size * 4)
            val got = minOf(out.size - len, b.remaining())
            b.get(out, len, got)
            for (i in len until len + got) if (out[i] == NEWLINE) return String(out, 0, i, Charsets.UTF_8)
            len += got
        }
        return String(out, 0, len, Charsets.UTF_8)
    }

    private companion object { const val NEWLINE = '\n'.code.toByte() }
}

/**
 * Finds lines by a word, like a site's name, in eight bytes each. It keeps a number made from
 * the word instead of the word, and two words can share one, so check the line really has it.
 */
internal class RuleIndex {
    private var items = LongArray(256)
    private var size = 0

    fun add(key: String, at: Int) {
        if (size == items.size) items = items.copyOf(size + size / 2)
        items[size++] = (key.hashCode().toLong() shl 32) or at.toLong()
    }

    /** Call once everything is added, and before looking anything up. */
    fun seal() {
        items = items.copyOf(size)
        items.sort()
    }

    /** Calls [use] with the start of each line filed under [key], in the lists' order. */
    inline fun forEach(key: String, use: (Int) -> Unit) {
        var i = first(key)
        var last = -1
        while (true) {
            val at = next(i++, key)
            if (at < 0) return
            if (at != last) use(at)
            last = at
        }
    }

    @PublishedApi internal fun first(key: String): Int {
        val from = key.hashCode().toLong() shl 32
        var lo = 0
        var hi = size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (items[mid] < from) lo = mid + 1 else hi = mid
        }
        return lo
    }

    @PublishedApi internal fun next(i: Int, key: String): Int =
        if (i < size && (items[i] shr 32).toInt() == key.hashCode()) items[i].toInt() else -1
}
