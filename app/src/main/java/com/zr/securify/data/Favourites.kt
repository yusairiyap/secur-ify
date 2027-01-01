package com.zr.securify.data

/**
 * Favourite files and folders, as a list with the newest first. Each goes by its place: "dl:Trips/Lake.jpg"
 * in the downloads folder, or "file:/storage/..." elsewhere on the phone. A folder has a "/" at the end.
 */
object Favourites {
    const val DOWNLOADS = "dl:"

    fun isFolder(f: String) = f.endsWith("/")
    fun folder(place: String) = place.trimEnd('/') + "/"
    fun toggle(all: List<String>, f: String) = if (f in all) all - f else listOf(f) + all

    /** The list after [from] went to [to], or was deleted when that's null. What's inside a folder goes with it. */
    fun moved(all: List<String>, from: String, to: String?): List<String> {
        val dir = folder(from)
        return all.mapNotNull { f ->
            when {
                f == from -> to
                f.startsWith(dir) -> to?.let { folder(it) + f.substring(dir.length) }
                else -> f
            }
        }.distinct()
    }
}
