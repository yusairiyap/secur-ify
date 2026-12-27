package com.zr.securify.web

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Size
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors

/**
 * Reads the phone's pictures and videos for secur-ify's own picker: albums,
 * the items in one album, and thumbnails. Everything runs off the main
 * thread and answers on it.
 */
class MediaLibrary(private val activity: Activity) {
    private val work = Executors.newFixedThreadPool(3)
    private val main = Handler(Looper.getMainLooper())

    /** "full", "partial" (Android 14 "selected photos only") or "none". */
    fun access(): String {
        fun has(p: String) = ContextCompat.checkSelfPermission(activity, p) == PackageManager.PERMISSION_GRANTED
        return when {
            Build.VERSION.SDK_INT >= 33 && (has(Manifest.permission.READ_MEDIA_IMAGES) || has(Manifest.permission.READ_MEDIA_VIDEO)) -> "full"
            Build.VERSION.SDK_INT >= 34 && has(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> "partial"
            Build.VERSION.SDK_INT < 33 && has(Manifest.permission.READ_EXTERNAL_STORAGE) -> "full"
            else -> "none"
        }
    }

    fun permissions(): List<String> = when {
        Build.VERSION.SDK_INT >= 34 -> listOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        )
        Build.VERSION.SDK_INT >= 33 -> listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        else -> listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    private val filesUri: Uri = MediaStore.Files.getContentUri("external")

    private fun selection(images: Boolean, videos: Boolean, bucket: String?): Pair<String, Array<String>> {
        val types = buildList {
            if (images) add(MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString())
            if (videos) add(MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString())
        }.ifEmpty { listOf(MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString()) }
        var sel = "${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (${types.joinToString(",") { "?" }})"
        val args = types.toMutableList()
        if (bucket != null) {
            sel += " AND ${MediaStore.MediaColumns.BUCKET_ID} = ?"
            args += bucket
        }
        return sel to args.toTypedArray()
    }

    private fun itemUri(id: Long, mediaType: Int): Uri =
        if (mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO) {
            ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
        } else {
            ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
        }

    /** Albums, newest first: id, name, count and the newest item as cover. */
    fun albums(images: Boolean, videos: Boolean, done: (List<Map<String, Any?>>) -> Unit) = work.execute {
        val out = LinkedHashMap<String, HashMap<String, Any?>>()
        try {
            val (sel, args) = selection(images, videos, null)
            activity.contentResolver.query(
                filesUri,
                arrayOf(
                    MediaStore.Files.FileColumns._ID,
                    MediaStore.Files.FileColumns.MEDIA_TYPE,
                    MediaStore.MediaColumns.BUCKET_ID,
                    MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
                ),
                sel, args, "${MediaStore.MediaColumns.DATE_MODIFIED} DESC",
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val typeCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MEDIA_TYPE)
                val bucketCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.BUCKET_ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                while (c.moveToNext()) {
                    val bucket = c.getString(bucketCol) ?: continue
                    val album = out.getOrPut(bucket) {
                        hashMapOf(
                            "id" to bucket,
                            "name" to (c.getString(nameCol) ?: "Other"),
                            "count" to 0,
                            "cover" to itemUri(c.getLong(idCol), c.getInt(typeCol)).toString(),
                        )
                    }
                    album["count"] = (album["count"] as Int) + 1
                }
            }
        } catch (_: Exception) {
        }
        val list = out.values.toList()
        main.post { done(list) }
    }

    /** One page of items, newest first, from one album or all of them. */
    fun items(
        images: Boolean,
        videos: Boolean,
        bucket: String?,
        offset: Int,
        limit: Int,
        done: (List<Map<String, Any?>>) -> Unit,
    ) = work.execute {
        val out = ArrayList<Map<String, Any?>>()
        try {
            val (sel, args) = selection(images, videos, bucket)
            activity.contentResolver.query(
                filesUri,
                arrayOf(
                    MediaStore.Files.FileColumns._ID,
                    MediaStore.Files.FileColumns.MEDIA_TYPE,
                    MediaStore.MediaColumns.DISPLAY_NAME,
                    MediaStore.MediaColumns.MIME_TYPE,
                    MediaStore.MediaColumns.SIZE,
                    MediaStore.MediaColumns.DATE_MODIFIED,
                    MediaStore.MediaColumns.WIDTH,
                    MediaStore.MediaColumns.HEIGHT,
                    MediaStore.MediaColumns.DURATION,
                ),
                sel, args, "${MediaStore.MediaColumns.DATE_MODIFIED} DESC",
            )?.use { c ->
                if (offset > 0 && !c.moveToPosition(offset - 1)) return@use
                var n = 0
                while (n < limit && c.moveToNext()) {
                    val type = c.getInt(1)
                    out += mapOf(
                        "uri" to itemUri(c.getLong(0), type).toString(),
                        "video" to (type == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO),
                        "name" to c.getString(2),
                        "mime" to c.getString(3),
                        "size" to c.getLong(4),
                        "time" to c.getLong(5) * 1000,
                        "w" to c.getInt(6),
                        "h" to c.getInt(7),
                        "duration" to c.getLong(8),
                    )
                    n++
                }
            }
        } catch (_: Exception) {
        }
        main.post { done(out) }
    }

    /** A JPEG of [uri] no bigger than [size] pixels a side, or null. */
    fun thumbnail(uri: String, size: Int, done: (ByteArray?) -> Unit) = work.execute {
        val u = Uri.parse(uri)
        val bmp = try {
            activity.contentResolver.loadThumbnail(u, Size(size, size), null)
        } catch (_: Exception) {
            // Some files (and some phones) have no ready thumbnail: decode a small copy instead.
            decodeSmall(u, size)
        }
        val bytes = bmp?.let {
            try {
                ByteArrayOutputStream().use { out ->
                    it.compress(Bitmap.CompressFormat.JPEG, 90, out)
                    out.toByteArray()
                }
            } catch (_: Exception) {
                null
            } finally {
                it.recycle()
            }
        }
        main.post { done(bytes) }
    }

    private fun decodeSmall(u: Uri, size: Int): Bitmap? = try {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(activity.contentResolver, u)) { decoder, info, _ ->
            val w = info.size.width
            val h = info.size.height
            val k = (size.toFloat() / minOf(w, h)).coerceAtMost(1f)
            decoder.setTargetSize((w * k).toInt().coerceAtLeast(1), (h * k).toInt().coerceAtLeast(1))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } catch (_: Exception) {
        null
    }

    /**
     * Pictures picked for a page, saved again at the quality set in Settings so
     * they upload smaller. GIFs, videos and anything that wouldn't get smaller
     * go as they are. With [jpg], WebP pictures go as JPG.
     */
    fun shrinkForUpload(uris: List<Uri>, shrink: Boolean = Prefs.shrinkUploads, jpg: Boolean = Prefs.webpToJpg, done: (List<Uri>) -> Unit) {
        if (!shrink && !jpg || uris.isEmpty()) return done(uris)
        work.execute {
            val dir = File(activity.cacheDir, "shared").apply { mkdirs() }
            val old = System.currentTimeMillis() - 3_600_000
            dir.listFiles()?.forEach { if (it.name.startsWith("upload_") && it.lastModified() < old) it.delete() }
            val out = uris.map { u -> (if (shrink) runCatching { shrink(u, dir, jpg) }.getOrNull() else null) ?: (if (jpg) runCatching { asJpg(u, dir) }.getOrNull() else null) ?: u }
            main.post { done(out) }
        }
    }

    private fun asJpg(u: Uri, dir: File): Uri? {
        val cr = activity.contentResolver
        val head = ByteArray(WebpToJpg.HEAD)
        cr.openInputStream(u)?.use { it.read(head) } ?: return null
        if (!WebpToJpg.isWebp(head) || WebpToJpg.moves(head)) return null
        val made = WebpToJpg.make(cr.openInputStream(u)?.use { it.readBytes() } ?: return null) ?: return null
        val file = File(dir, "upload_${System.nanoTime()}_${cleanName(u)}.jpg")
        file.writeBytes(made)
        return FileProvider.getUriForFile(activity, activity.packageName + ".files", file)
    }

    private fun cleanName(u: Uri) = (queryName(u) ?: "picture").substringBeforeLast('.').replace(Regex("[^A-Za-z0-9._ -]"), "_").take(60)

    private fun shrink(u: Uri, dir: File, jpg: Boolean): Uri? {
        val cr = activity.contentResolver
        val mime = cr.getType(u) ?: return null
        if (!mime.startsWith("image/") || mime == "image/gif" || mime == "image/svg+xml") return null
        val originalSize = runCatching { cr.openAssetFileDescriptor(u, "r")?.use { it.length } }.getOrNull() ?: -1L
        var alpha = false
        var bmp = ImageDecoder.decodeBitmap(ImageDecoder.createSource(cr, u)) { decoder, info, _ ->
            val long = maxOf(info.size.width, info.size.height)
            if (long > 4096) {
                val k = 4096f / long
                decoder.setTargetSize((info.size.width * k).toInt(), (info.size.height * k).toInt())
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        alpha = bmp.hasAlpha() && mime == "image/png"
        // It would become a WebP, which is what isn't wanted then.
        if (alpha && jpg) { bmp.recycle(); return null }
        if (!alpha) bmp = WebpToJpg.onWhite(bmp)
        val base = cleanName(u)
        val file = File(dir, "upload_${System.nanoTime()}_$base." + if (alpha) "webp" else "jpg")
        try {
            file.outputStream().use {
                @Suppress("DEPRECATION")
                bmp.compress(if (alpha) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.JPEG, Prefs.uploadQuality.coerceIn(10, 100), it)
            }
        } finally {
            bmp.recycle()
        }
        if (originalSize > 0 && file.length() >= originalSize) {
            file.delete()
            return null
        }
        return FileProvider.getUriForFile(activity, activity.packageName + ".files", file)
    }

    private fun queryName(u: Uri): String? = try {
        activity.contentResolver.query(u, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    } catch (_: Exception) {
        null
    }
}
