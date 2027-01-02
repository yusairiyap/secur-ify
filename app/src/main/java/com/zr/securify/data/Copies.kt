package com.zr.securify.data

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Finds pictures that are there more than once. Reading them is left to whoever asks, so this only compares. */
object Copies {
    class Pic(val id: String, val name: String, val folder: String, val size: Long, val time: Long, val starred: Boolean = false)

    /**
     * How a picture looks, small enough to compare thousands: where it gets lighter and darker ([bits]), the colours of
     * sixteen parts of it ([tones]), and its real size.
     */
    class Look(val bits: Long, val tones: IntArray, val w: Int, val h: Int)

    /** Pictures that are the same, the one to keep first. [extra] are exact copies of one that stays; the others only look alike. */
    class Group(val pics: List<Pic>, val extra: Set<String>) {
        val exact get() = extra.size == pics.size - 1
    }

    /** What's left of a name once "(1)", "- Copy" and the like are off, which tells the first one from the ones after it. */
    private val AGAIN = Regex("""([ _-]*\(\d+\)|[ _-]+copy([ _-]*\d+)?|^copy of .*)$""", RegexOption.IGNORE_CASE)
    fun isNamedCopy(name: String) = AGAIN.containsMatchIn(name.substringBeforeLast('.').trim())

    /** Which of several exact copies stays: a favourite, then the one without "(1)" in its name, then the oldest. */
    private val first = compareBy<Pic>({ !it.starred }, { isNamedCopy(it.name) }, { it.time }, { it.name.length }, { it.id })

    /**
     * [print] reads a file whole and answers with something only the same file has. It's only asked of files that are as
     * big as another one. [look] is asked of every picture, or of none when it's null. Either may answer null for one
     * that can't be read, which then is no copy of anything.
     */
    fun find(pics: List<Pic>, print: (Pic) -> String?, look: ((Pic) -> Look?)?): List<Group> {
        val sets = pics.filter { it.size > 0 }.groupBy { it.size }.values.flatMap { same ->
            if (same.size < 2) listOf(same)
            else same.map { it to print(it) }.groupBy { (p, key) -> key ?: ("?" + p.id) }.values.map { g -> g.map { it.first }.sortedWith(first) }
        }
        fun exact(s: List<Pic>) = Group(s, s.drop(1).mapTo(HashSet()) { it.id })
        if (look == null) return sets.filter { it.size > 1 }.map(::exact).sortedWith(order)
        // One of each set speaks for all of it.
        class Like(val sets: ArrayList<List<Pic>>, val look: Look)
        val likes = ArrayList<Like>()
        val alone = ArrayList<List<Pic>>()
        for (s in sets) {
            val l = look(s[0])
            if (l == null) { alone += s; continue }
            // Compared with the first of each group and not with the last, or a row of photos would chain into one.
            val with = likes.firstOrNull { alike(it.look, l) }
            if (with != null) with.sets += s else likes += Like(arrayListOf(s), l)
        }
        val looks = HashMap<String, Look>()
        fun sizeOf(p: Pic) = looks.getOrPut(p.id) { look(p) ?: Look(0, IntArray(0), 0, 0) }.let { it.w.toLong() * it.h }
        return (likes.filter { it.sets.sumOf { s -> s.size } > 1 }.map { g ->
            if (g.sets.size == 1) exact(g.sets[0])
            else {
                // The biggest picture is the best one to keep.
                val best = g.sets.map { Triple(it, sizeOf(it[0]), it[0]) }.sortedWith(compareBy({ !it.third.starred }, { -it.second }, { -it.third.size }, { it.third.time })).map { it.first }
                Group(best.flatten(), best.flatMapTo(HashSet()) { s -> s.drop(1).map { it.id } })
            }
        } + alone.filter { it.size > 1 }.map(::exact)).sortedWith(order)
    }

    /** What frees the most is on top, exact copies before ones that only look alike. */
    private val order = compareBy<Group>({ !it.exact }, { g -> -g.pics.drop(1).sumOf { it.size } }, { it.pics[0].name })

    fun alike(a: Look, b: Look): Boolean {
        if (java.lang.Long.bitCount(a.bits xor b.bits) > 5) return false
        val ra = a.w / max(1, a.h).toFloat()
        val rb = b.w / max(1, b.h).toFloat()
        if (abs(ra - rb) > 0.03f * min(ra, rb)) return false
        var off = 0
        for (i in a.tones.indices) { val d = abs(a.tones[i] - b.tones[i]); if (d > 40) return false; off += d }
        return off <= 9 * a.tones.size
    }

    /** Reads how a picture looks from its [pixels], [w] wide and [h] high. [realW] and [realH] are its own size. */
    fun lookOf(pixels: IntArray, w: Int, h: Int, realW: Int, realH: Int): Look {
        // What's see-through counts as white, or its hidden colours would be compared.
        fun part(c: Int, shift: Int): Int { val a = c ushr 24; return ((c shr shift and 255) * a + 255 * (255 - a)) / 255 }
        fun mean(x0: Int, y0: Int, x1: Int, y1: Int, of: (Int) -> Int): Int {
            var sum = 0L; var n = 0
            for (y in y0 until max(y0 + 1, y1)) for (x in x0 until max(x0 + 1, x1)) { sum += of(pixels[min(y, h - 1) * w + min(x, w - 1)]); n++ }
            return (sum / n).toInt()
        }
        val grey = { c: Int -> (part(c, 16) * 30 + part(c, 8) * 59 + part(c, 0) * 11) / 100 }
        val g = Array(8) { y -> IntArray(9) { x -> mean(x * w / 9, y * h / 8, (x + 1) * w / 9, (y + 1) * h / 8, grey) } }
        var bits = 0L
        // A step that's hardly there is as good as none, or noise in a clear sky would count.
        for (y in 0..7) for (x in 0..7) bits = bits shl 1 or (if (g[y][x] > g[y][x + 1] + 2) 1L else 0L)
        val tones = IntArray(48) { i ->
            val x = i / 3 % 4; val y = i / 12
            mean(x * w / 4, y * h / 4, (x + 1) * w / 4, (y + 1) * h / 4) { c -> part(c, 16 - 8 * (i % 3)) }
        }
        return Look(bits, tones, realW, realH)
    }
}
