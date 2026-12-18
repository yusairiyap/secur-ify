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
                val bmp = resolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
                } ?: return@runCatching null
                val scale = maxSide.toFloat() / max(bmp.width, bmp.height)
                val sized = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
                val file = File(activity.filesDir, "${prefix}_${System.currentTimeMillis()}.${if (png) "png" else "jpg"}")
                FileOutputStream(file).use { out ->
                    sized.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 88, out)
                }
                file.absolutePath
            }.getOrNull()
        }
    }
}
