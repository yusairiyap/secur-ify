package com.zr.securify.core

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.math.max

/**
 * Android's photo picker, for the home background, Photo widgets and
 * shortcut pictures. Needs no permission. Made when the activity is created.
 */
class Photos(private val activity: ComponentActivity) {
    private var waiting: CancellableContinuation<Uri?>? = null
    private val launcher = activity.registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        waiting?.let { if (it.isActive) it.resume(uri) }
        waiting = null
    }

    private var waitingMany: CancellableContinuation<List<Uri>>? = null
    private val many = activity.registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { uris ->
        waitingMany?.let { if (it.isActive) it.resume(uris) }
        waitingMany = null
    }
    private var waitingTree: CancellableContinuation<Uri?>? = null
    private val tree = activity.registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        waitingTree?.let { if (it.isActive) it.resume(uri) }
        waitingTree = null
    }

    /**
     * Lets the person pick up to 50 photos (and videos, when [videos]), and keeps a
     * copy of each in the app: photos no bigger than [maxSide], videos as they are.
     * Returns the copies' paths.
     */
    suspend fun pickManyAndKeep(prefix: String, maxSide: Int, videos: Boolean): List<String> {
        val uris = suspendCancellableCoroutine<List<Uri>> { c ->
            waitingMany?.let { if (it.isActive) it.resume(emptyList()) }
            waitingMany = c
            many.launch(PickVisualMediaRequest(if (videos) ActivityResultContracts.PickVisualMedia.ImageAndVideo else ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        if (uris.isEmpty()) return emptyList()
        return withContext(Dispatchers.IO) {
            uris.mapIndexedNotNull { i, uri ->
                runCatching {
                    val resolver = activity.contentResolver
                    val type = resolver.getType(uri).orEmpty()
                    if (type.startsWith("video/")) {
                        val ext = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(type) ?: "mp4"
                        val file = File(Profiles.dir(activity), "${prefix}_${System.currentTimeMillis()}_$i.$ext")
                        resolver.openInputStream(uri)?.use { input -> FileOutputStream(file).use { input.copyTo(it) } }
                        file.absolutePath
                    } else keepImage(uri, "${prefix}_${System.currentTimeMillis()}_$i", maxSide)
                }.getOrNull()
            }
        }
    }

    /**
     * Lets the person pick a folder and keeps permission to read it, so a
     * slideshow can show what's in it later. Returns its address.
     */
    suspend fun pickFolder(): Uri? {
        val uri = suspendCancellableCoroutine<Uri?> { c ->
            waitingTree?.let { if (it.isActive) it.resume(null) }
            waitingTree = c
            tree.launch(null)
        } ?: return null
        runCatching { activity.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        return uri
    }

    /**
     * Keeps a copy of a file the app already has, like a download, for a background: a picture no bigger than
     * [maxSide], a video as it is. [stem] is what the copy is called, without its ending. Null when it can't be read.
     */
    suspend fun keep(uri: Uri, stem: String, maxSide: Int, video: Boolean, end: String = "mp4"): String? = withContext(Dispatchers.IO) {
        runCatching {
            if (!video) return@runCatching keepImage(uri, stem, maxSide)
            val file = File(Profiles.dir(activity), "$stem.$end")
            val ok = runCatching { activity.contentResolver.openInputStream(uri)?.use { input -> FileOutputStream(file).use { input.copyTo(it) } } }.getOrNull() != null
            if (ok) file.absolutePath else { file.delete(); null }
        }.getOrNull()
    }

    /** Lets the person pick one photo or video and keeps a copy of it. */
    suspend fun pickOneAndKeep(prefix: String, maxSide: Int): String? {
        val uri = suspendCancellableCoroutine<Uri?> { c ->
            waiting?.let { if (it.isActive) it.resume(null) }
            waiting = c
            launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
        } ?: return null
        val type = activity.contentResolver.getType(uri).orEmpty()
        return keep(uri, "${prefix}_${System.currentTimeMillis()}", maxSide, type.startsWith("video/"), android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(type) ?: "mp4")
    }

    /** See-through parts turn black in a JPG, which hides a drawing or a logo in black. */
    private fun Bitmap.onWhite(): Bitmap = if (!hasAlpha()) this else Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { b ->
        android.graphics.Canvas(b).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(this@onWhite, 0f, 0f, null) }
    }

    /** Pictures for a note: the app's own copies of [uris], or of what they pick now. */
    suspend fun forNote(uris: List<Uri>? = null): List<com.zr.securify.data.NotePic> {
        val stem = com.zr.securify.data.NoteBook.PIC_NAME
        val files = if (uris == null) pickManyAndKeep(stem.dropLast(1), NOTE_SIDE, videos = false)
        else uris.mapIndexedNotNull { i, u -> keep(u, "$stem${System.currentTimeMillis()}_$i", NOTE_SIDE, video = false) }
        return withContext(Dispatchers.IO) {
            files.mapNotNull { f ->
                val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(f, b)
                if (b.outWidth > 0) com.zr.securify.data.NotePic(f, b.outWidth, b.outHeight) else null
            }
        }
    }

    private fun keepImage(uri: Uri, name: String, maxSide: Int): String? {
        val resolver = activity.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val bmp = Upright.decode({ resolver.openInputStream(uri) }) {
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
        }.orNewer({ resolver.openInputStream(uri)?.use { it.readBytes() } }, maxSide) ?: return null
        val scale = maxSide.toFloat() / max(bmp.width, bmp.height)
        val sized = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
        val file = File(Profiles.dir(activity), "$name.jpg")
        FileOutputStream(file).use { out -> (if (name.startsWith(com.zr.securify.data.NoteBook.PIC_NAME)) sized.onWhite() else sized).compress(Bitmap.CompressFormat.JPEG, 88, out) }
        return file.absolutePath
    }

    /**
     * Lets the person pick a photo, then keeps a copy in the app no wider or
     * taller than [maxSide]. Returns the copy's path, or null if none was picked.
     */
    suspend fun pickAndKeep(prefix: String, maxSide: Int, png: Boolean = false): String? {
        val uri = suspendCancellableCoroutine<Uri?> { c ->
            waiting?.let { if (it.isActive) it.resume(null) }
            waiting = c
            launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } ?: return null
        return withContext(Dispatchers.IO) {
            runCatching {
                val resolver = activity.contentResolver
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
                val bmp = Upright.decode({ resolver.openInputStream(uri) }) {
                    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
                }.orNewer({ resolver.openInputStream(uri)?.use { it.readBytes() } }, maxSide) ?: return@runCatching null
                val scale = maxSide.toFloat() / max(bmp.width, bmp.height)
                val sized = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
                val file = File(if (prefix == "shortcut") Profiles.dirOf(activity, Shared.SHORTCUTS) else Profiles.dir(activity), "${prefix}_${System.currentTimeMillis()}.${if (png) "png" else "jpg"}")
                FileOutputStream(file).use { out ->
                    sized.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 88, out)
                }
                file.absolutePath
            }.getOrNull()
        }
    }

    private companion object {
        /** Sharp on a tablet, and small enough to sync and back up. */
        const val NOTE_SIDE = 1600
    }
}
