package com.zr.securify.data

import org.json.JSONObject

/**
 * The picture or video behind one folder of the files panel: [src] is the app's own copy of it. It fills the
 * pane, [scale] times bigger, moved by [x] and [y] (from -1 to 1, edge to edge). A video goes round from
 * [from] to [to], as parts of its length. [fade] is how much of the panel's own colour lies over it, so names
 * stay easy to read.
 */
data class FolderBack(
    val src: String, val video: Boolean = false, val scale: Float = 1f, val x: Float = 0f, val y: Float = 0f,
    val from: Float = 0f, val to: Float = 1f, val fade: Float = 0.45f,
) {
    /** How it's framed, as the themes' pictures are. */
    val framing get() = AreaStyle(image = src, scale = scale, x = x, y = y, shade = 0f)

    fun framed(s: AreaStyle) = copy(scale = s.scale, x = s.x, y = s.y)

    private fun toJson() = JSONObject().put("src", src).put("video", video).put("scale", scale.toDouble()).put("x", x.toDouble()).put("y", y.toDouble())
        .put("from", from.toDouble()).put("to", to.toDouble()).put("fade", fade.toDouble())

    companion object {
        /** The most of the panel's colour that can lie over it. More would hide it. */
        const val MOST_FADE = 0.9f

        fun encode(all: Map<String, FolderBack>): String = JSONObject().apply { for ((at, b) in all) put(at, b.toJson()) }.toString()

        fun decode(text: String): Map<String, FolderBack> = runCatching {
            val all = JSONObject(text)
            all.keys().asSequence().mapNotNull { at -> all.optJSONObject(at)?.let(::read)?.let { at to it } }.toMap()
        }.getOrDefault(emptyMap())

        private fun read(o: JSONObject): FolderBack? {
            val src = o.optString("src").ifEmpty { return null }
            fun part(key: String, or: Double, range: ClosedFloatingPointRange<Float>) = o.optDouble(key, or).let { if (it.isNaN()) or else it }.toFloat().coerceIn(range)
            val from = part("from", 0.0, 0f..0.98f)
            return FolderBack(
                src, o.optBoolean("video"), part("scale", 1.0, 1f..AreaStyle.MAX_SCALE), part("x", 0.0, -1f..1f), part("y", 0.0, -1f..1f),
                from, part("to", 1.0, 0f..1f).coerceAtLeast(from + 0.02f), part("fade", 0.45, 0f..MOST_FADE),
            )
        }

        /** The backgrounds after the folder [was] went to [to], or was deleted when that's null. The ones inside it go along. */
        fun moved(all: Map<String, FolderBack>, was: String, to: String?): Map<String, FolderBack> {
            if (all.isEmpty()) return all
            val dir = Favourites.folder(was)
            return all.entries.mapNotNull { (at, b) -> if (!at.startsWith(dir)) at to b else to?.let { Favourites.folder(it) + at.substring(dir.length) to b } }.toMap()
        }
    }
}
