package com.zr.securify.web

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.os.ParcelFileDescriptor
import java.util.Locale

/** What the properties of a file say about what's in it. Each fact is left out when the file doesn't tell. Slow. */
class FileFacts(private val context: Context) {
    fun read(f: Seen): List<Pair<String, String>> = buildList {
        fun say(name: String, what: String?) { if (!what.isNullOrBlank()) add(name to what) }
        val mime = f.mime
        when {
            mime.startsWith("image/") -> {
                Previews(context).sizeOf(f)?.let { (w, h) -> say("Resolution", resolution(w, h)) }
                photo(f, ::say)
            }
            mime.startsWith("video/") || mime.startsWith("audio/") -> media(f, ::say)
            mime.contains("pdf") || f.name.endsWith(".pdf", true) -> say("Pages", pages(f)?.toString())
        }
    }

    private fun photo(f: Seen, say: (String, String?) -> Unit) = runCatching {
        (if (f.file != null) f.file.inputStream() else context.contentResolver.openInputStream(f.uri))?.use { s ->
            val e = ExifInterface(s)
            say("Taken", e.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)?.let(::taken))
            say("Camera", camera(e.getAttribute(ExifInterface.TAG_MAKE), e.getAttribute(ExifInterface.TAG_MODEL)))
        }
    }

    private fun media(f: Seen, say: (String, String?) -> Unit) = runCatching {
        val r = MediaMetadataRetriever()
        try {
            if (f.file != null) r.setDataSource(f.file.path) else r.setDataSource(context, f.uri)
            fun num(key: Int) = r.extractMetadata(key)?.toFloatOrNull() ?: 0f
            val w = num(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toInt()
            val h = num(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).toInt()
            val turned = num(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION).toInt() % 180 != 0
            if (w > 0 && h > 0) say("Resolution", if (turned) resolution(h, w) else resolution(w, h))
            num(MediaMetadataRetriever.METADATA_KEY_DURATION).toLong().takeIf { it > 0 }?.let { say("Length", length(it)) }
            val (rate, codecs) = tracks(f)
            if (w > 0) say("Frame rate", rate?.let { "$it a second" })
            num(MediaMetadataRetriever.METADATA_KEY_BITRATE).toLong().takeIf { it > 0 }?.let { say("Bit rate", bits(it)) }
            say("Made with", codecs)
            say("Title", r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE))
            say("Artist", r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST))
            say("Album", r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM))
        } finally { r.release() }
    }

    /** Pictures a second, and how its picture and sound are packed. */
    private fun tracks(f: Seen): Pair<Int?, String?> = runCatching {
        val x = MediaExtractor()
        try {
            if (f.file != null) x.setDataSource(f.file.path) else x.setDataSource(context, f.uri, null)
            val all = (0 until x.trackCount).map(x::getTrackFormat)
            val rate = all.firstNotNullOfOrNull { t -> if (t.containsKey(MediaFormat.KEY_FRAME_RATE)) runCatching { t.getInteger(MediaFormat.KEY_FRAME_RATE) }.getOrNull() else null }
            rate to all.mapNotNull { it.getString(MediaFormat.KEY_MIME)?.let(::codec) }.distinct().joinToString(" and ").ifEmpty { null }
        } finally { x.release() }
    }.getOrDefault(null to null)

    private fun pages(f: Seen): Int? = runCatching {
        (if (f.file != null) ParcelFileDescriptor.open(f.file, ParcelFileDescriptor.MODE_READ_ONLY) else context.contentResolver.openFileDescriptor(f.uri, "r"))
            ?.use { fd -> PdfRenderer(fd).use { it.pageCount } }
    }.getOrNull()

    companion object {
        /** "4032 × 3024 (12.2 MP)". Small ones have no megapixels worth telling. */
        fun resolution(w: Int, h: Int): String {
            val mp = w.toLong() * h / 1_000_000.0
            return "$w × $h" + if (mp >= 0.5) " (${String.format(Locale.US, "%.1f", mp).removeSuffix(".0")} MP)" else ""
        }

        fun length(ms: Long): String {
            val s = (ms + 500) / 1000
            return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
        }

        fun bits(perSecond: Long): String =
            if (perSecond >= 1_000_000) String.format(Locale.US, "%.1f Mbps", perSecond / 1_000_000.0) else "${perSecond / 1000} kbps"

        /** "2026:12:31 18:05:09" from a photo, as "2026-12-31 18:05". */
        fun taken(raw: String): String? =
            Regex("(\\d{4}):(\\d{2}):(\\d{2}) (\\d{2}):(\\d{2}).*").matchEntire(raw.trim())?.destructured?.let { (y, m, d, h, min) -> if (y == "0000") null else "$y-$m-$d $h:$min" }

        /** Many cameras put the maker in the name of the model too. */
        fun camera(make: String?, model: String?): String? {
            val a = make?.trim().orEmpty()
            val b = model?.trim().orEmpty()
            return (if (b.isEmpty()) a else if (a.isEmpty() || b.startsWith(a.substringBefore(' '), true)) b else "$a $b").ifEmpty { null }
        }

        fun codec(mime: String): String = when (mime.substringAfter('/')) {
            "avc" -> "H.264"
            "hevc" -> "H.265"
            "av01" -> "AV1"
            "x-vnd.on2.vp9" -> "VP9"
            "x-vnd.on2.vp8" -> "VP8"
            "mp4a-latm" -> "AAC"
            "mpeg" -> "MP3"
            "raw" -> "PCM"
            else -> mime.substringAfter('/').uppercase(Locale.US)
        }
    }
}
