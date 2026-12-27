package com.zr.securify.data

import java.io.File

/**
 * What the file browser does to files on the phone. Everything here touches the disk, so it's never
 * used on the main thread. Nothing is ever written over: a taken name gets a number.
 */
object FileWork {
    class Listing(val files: List<File>, val folders: List<File>)

    /** What's right inside [folder], or null when Android keeps it closed. Names with a dot in front are the phone's own business. */
    fun list(folder: File): Listing? {
        val all = folder.listFiles()?.filter { !it.name.startsWith(".") } ?: return null
        val (dirs, files) = all.partition { it.isDirectory }
        return Listing(files, dirs.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }))
    }

    /**
     * The newest few files in [folder] that [fits], for the pictures on a folder. When it has none itself, like
     * DCIM, the folders in it are looked at. Doesn't go far: a folder can hold thousands.
     */
    fun peek(folder: File, fits: (File) -> Boolean, most: Int = 4): List<File> {
        var level = listOf(folder)
        repeat(3) {
            val inside = level.mapNotNull { d -> d.listFiles()?.filter { !it.name.startsWith(".") } }.flatten()
            // Asking each file for its date is slow, and cameras put the date in the name.
            val some = inside.filter { fits(it) && it.isFile }.sortedByDescending { it.name }.take(300)
            if (some.isNotEmpty()) return some.map { it to it.lastModified() }.sortedByDescending { it.second }.take(most).map { it.first }
            level = inside.filter { it.isDirectory }.take(12)
        }
        return emptyList()
    }

    /** Whether [f] is [folder] or somewhere in it. Phones don't tell capitals apart. */
    fun isInside(f: File, folder: File): Boolean {
        val a = f.canonicalFile.path.lowercase()
        val b = folder.canonicalFile.path.lowercase()
        return a == b || a.startsWith("$b/")
    }

    /** A free place in [folder] for something called [name]. */
    fun spot(folder: File, name: String): File = File(folder, FolderPath.free(name) { File(folder, it).exists() })

    /** Copies a file or a whole folder into [folder]. Answers with the copy, or null when it couldn't, leaving no half of it behind. */
    fun copy(from: File, folder: File, name: String = from.name): File? {
        // A folder copied into itself would never end.
        if (from.isDirectory && isInside(folder, from)) return null
        if (!folder.isDirectory && !folder.mkdirs()) return null
        val to = spot(folder, name)
        val ok = runCatching {
            if (from.isDirectory) from.copyRecursively(to) { _, e -> throw e }
            else { from.copyTo(to); to.length() == from.length() }
        }.getOrDefault(false)
        if (!ok) { to.deleteRecursively(); return null }
        // The date is what the list is sorted by, so it stays the picture's own.
        if (to.isFile) to.setLastModified(from.lastModified())
        return to
    }

    /** Moves or renames a file or folder. Answers with where it is now, or null when it couldn't be moved. */
    fun move(from: File, folder: File, name: String = from.name): File? {
        if (!from.exists()) return null
        val plain = File(folder, name)
        if (plain.path == from.path) return from
        if (from.isDirectory && isInside(folder, from)) return null
        if (!folder.isDirectory && !folder.mkdirs()) return null
        // Only its own capitals changing isn't in its own way.
        val to = if (from.parentFile == folder && from.name.equals(name, true)) plain else spot(folder, name)
        if (from.renameTo(to)) return to
        // To or from a memory card there is no moving, only copying. The first one goes once the second is whole.
        val made = copy(from, folder, name) ?: return null
        if (from.isDirectory) from.deleteRecursively() else from.delete()
        return made
    }

    fun delete(f: File): Boolean = if (f.isDirectory) f.deleteRecursively() else f.delete()
}
