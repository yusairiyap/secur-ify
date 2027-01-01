package com.zr.securify.data

/** What sort of file something is, for the folder it goes to. [folder] is the one each gets until another is picked. */
enum class FileKind(val key: String, val label: String, val folder: String) {
    PICTURES("pictures", "Pictures", "Pictures"),
    VIDEOS("videos", "Videos", "Videos"),
    MUSIC("music", "Music and sounds", "Music"),
    DOCUMENTS("documents", "Documents", "Documents"),
    ZIPS("zips", "Zip files", "Zip files"),
    APPS("apps", "Apps", "Apps"),
    OTHER("other", "Everything else", ""),
    ;

    companion object {
        private val byEnd = mapOf(
            PICTURES to "jpg jpeg png gif webp bmp svg heic heif avif avifs tif tiff ico raw dng psd",
            VIDEOS to "mp4 mkv webm mov avi m4v 3gp ts flv wmv mpg mpeg",
            MUSIC to "mp3 m4a aac flac wav ogg oga opus mid midi amr wma aiff",
            DOCUMENTS to "pdf doc docx odt rtf txt md xls xlsx ods csv tsv ppt pptx odp epub mobi azw3 log json xml html htm ics vcf",
            ZIPS to "zip rar 7z tar gz tgz bz2 xz zst cbz cbr iso",
            APPS to "apk apks xapk apkm aab exe msi dmg deb rpm appimage",
        ).flatMap { (kind, ends) -> ends.split(' ').map { it to kind } }.toMap()

        /** Newer kinds of picture that some phones have no type for, by the end of the name. Null for any other. */
        fun typeOf(name: String): String? = when (name.substringAfterLast('.', "").lowercase()) {
            "webp" -> "image/webp"
            "avif", "avifs" -> "image/avif"
            "heic" -> "image/heic"
            "heif" -> "image/heif"
            else -> null
        }

        /** The name says it best: servers often call everything the same. */
        fun of(name: String, mime: String): FileKind {
            byEnd[name.substringAfterLast('.', "").lowercase()]?.let { return it }
            val m = mime.substringBefore(';').trim().lowercase()
            return when {
                m.startsWith("image/") -> PICTURES
                m.startsWith("video/") -> VIDEOS
                m.startsWith("audio/") -> MUSIC
                "android.package" in m -> APPS
                "zip" in m || "compressed" in m || "x-tar" in m || "x-rar" in m -> ZIPS
                m.startsWith("text/") || "pdf" in m || "document" in m || "msword" in m || "sheet" in m || "excel" in m || "presentation" in m || "powerpoint" in m || "epub" in m -> DOCUMENTS
                else -> OTHER
            }
        }

        /** The folder for each kind as the app uses them: what was picked, or the usual one. Nothing at all while it's off. */
        fun folders(on: Boolean, picked: Map<String, String>): Map<String, String> =
            if (!on) emptyMap() else entries.associate { it.key to (picked[it.key] ?: it.folder) }.filterValues { it.isNotEmpty() }
    }
}
