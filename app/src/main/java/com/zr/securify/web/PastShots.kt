package com.zr.securify.web

/** A page as it was when it was tapped. */
class TapShot(val tab: String, val at: Int, val time: Long, val shot: android.graphics.Bitmap)

/**
 * What earlier pages looked like, for going back. One limit for all tabs together: a picture is a
 * megabyte or two, so a few for each of many tabs would add up. The ones not used longest go first.
 */
class PastShots<T>(private val most: Int) {
    private data class Spot(val tab: String, val at: Int)

    private val kept = LinkedHashMap<Spot, Pair<String, T>>(16, 0.75f, true)
    val size get() = kept.size

    /** [at] is the page's place in the tab's history. */
    fun put(tab: String, at: Int, url: String, shot: T) {
        kept[Spot(tab, at)] = url to shot
        while (kept.size > most) kept.remove(kept.keys.first())
    }

    /** Only when the page there is still the one the picture is of. */
    fun get(tab: String, at: Int, url: String?): T? = kept[Spot(tab, at)]?.takeIf { it.first == url }?.second

    fun drop(tab: String, at: Int) { kept.remove(Spot(tab, at)) }

    fun forget(tab: String) { kept.keys.removeAll { it.tab == tab } }

    fun clear() = kept.clear()
}
