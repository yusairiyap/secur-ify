package com.zr.securify.core

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * Android's own file picker, for saving and opening a file the person
 * chooses (like a bookmarks file). Needs no permission. Made when the
 * activity is created.
 */
class DocFiles(private val activity: ComponentActivity) {
    private var waitSave: CancellableContinuation<Uri?>? = null
    private var waitOpen: CancellableContinuation<Uri?>? = null
    private val saver = activity.registerForActivityResult(ActivityResultContracts.CreateDocument("text/html")) { uri ->
        waitSave?.let { if (it.isActive) it.resume(uri) }
        waitSave = null
    }
    private val jsonSaver = activity.registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        waitSave?.let { if (it.isActive) it.resume(uri) }
        waitSave = null
    }
    private val opener = activity.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        waitOpen?.let { if (it.isActive) it.resume(uri) }
        waitOpen = null
    }

    private val folders = activity.registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        waitOpen?.let { if (it.isActive) it.resume(uri) }
        waitOpen = null
    }

    /** Lets the person pick a folder and allow the app to use it, starting at [at]. Null if they don't. */
    suspend fun pickFolder(at: Uri?): Uri? = suspendCancellableCoroutine { c ->
        waitOpen?.let { if (it.isActive) it.resume(null) }
        waitOpen = c
        try { folders.launch(at) } catch (e: android.content.ActivityNotFoundException) { waitOpen = null; c.resume(null) }
    }

    /** Asks where to save [name], then writes [text] there. Returns false if nothing was saved. */
    suspend fun save(name: String, text: String, json: Boolean = false): Boolean {
        val uri = suspendCancellableCoroutine<Uri?> { c ->
            waitSave?.let { if (it.isActive) it.resume(null) }
            waitSave = c
            (if (json) jsonSaver else saver).launch(name)
        } ?: return false
        return withContext(Dispatchers.IO) {
            runCatching {
                activity.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) } != null
            }.getOrDefault(false)
        }
    }

    /** Lets the person pick a file and returns its text, or null if none was picked or it couldn't be read. */
    suspend fun openText(vararg types: String, maxBytes: Int = 20 shl 20): String? {
        val uri = suspendCancellableCoroutine<Uri?> { c ->
            waitOpen?.let { if (it.isActive) it.resume(null) }
            waitOpen = c
            opener.launch(arrayOf(*types))
        } ?: return null
        return withContext(Dispatchers.IO) {
            runCatching {
                activity.contentResolver.openInputStream(uri)?.use { input ->
                    val bytes = input.readNBytesCompat(maxBytes)
                    String(bytes, Charsets.UTF_8)
                }
            }.getOrNull()
        }
    }

    /** Lets the person pick a file and returns a copy to read and delete, or null. */
    suspend fun openFile(vararg types: String, maxBytes: Long = 150L shl 20): java.io.File? {
        val uri = suspendCancellableCoroutine<Uri?> { c ->
            waitOpen?.let { if (it.isActive) it.resume(null) }
            waitOpen = c
            opener.launch(arrayOf(*types))
        } ?: return null
        return withContext(Dispatchers.IO) {
            val f = java.io.File.createTempFile("picked", null, activity.cacheDir)
            runCatching {
                activity.contentResolver.openInputStream(uri)!!.use { i ->
                    f.outputStream().use { o ->
                        val part = ByteArray(64 * 1024)
                        var all = 0L
                        while (true) {
                            val n = i.read(part)
                            if (n < 0) break
                            all += n
                            if (all > maxBytes) error("Too big")
                            o.write(part, 0, n)
                        }
                    }
                }
                f
            }.getOrElse { f.delete(); null }
        }
    }

    private fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        while (out.size() < max) {
            val n = read(buf, 0, minOf(buf.size, max - out.size()))
            if (n < 0) break
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }
}
