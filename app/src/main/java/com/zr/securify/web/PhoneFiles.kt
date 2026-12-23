package com.zr.securify.web

import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.Settings
import com.zr.securify.data.FileWork
import java.io.File

/**
 * The files on the phone and its memory card, for the file browser. Android lets an app see them only
 * after the person allows it on a page of the phone's settings, which is asked for when the browser is
 * first used. A file goes by the id "file:" and its path, so what works for a download works for it too.
 */
class PhoneFiles(private val context: Context) {
    /** Android 10 has no such permission, so there the browser isn't offered. */
    val possible get() = Build.VERSION.SDK_INT >= 30
    val allowed get() = Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager()

    /** The phone's storage and the memory cards in it: path and name. */
    fun places(): List<Map<String, Any?>> {
        if (Build.VERSION.SDK_INT < 30) return emptyList()
        val found = context.getSystemService(StorageManager::class.java).storageVolumes
            .filter { it.state == Environment.MEDIA_MOUNTED }
            .mapNotNull { v -> v.directory?.let { mapOf("path" to it.path, "name" to if (v.isPrimary) MAIN else v.getDescription(context), "card" to !v.isPrimary) } }
        return found.ifEmpty { listOf(mapOf("path" to Environment.getExternalStorageDirectory().path, "name" to MAIN, "card" to false)) }
    }

    fun askIntents(): List<Intent> = if (Build.VERSION.SDK_INT < 30) emptyList() else listOf(
        Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.fromParts("package", context.packageName, null)),
        Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
    )

    /** The file an id or folder address stands for, or null when it isn't one of these or not on the phone's storage. */
    fun of(id: String): File? {
        if (!isOne(id) || !allowed) return null
        val f = File(id.removePrefix(MARK))
        return f.takeIf { places().any { p -> FileWork.isInside(f, File(p["path"] as String)) } }
    }

    /** Lets the gallery and other apps know what came and went. */
    fun tell(vararg files: File?) {
        val paths = files.filterNotNull().flatMap { f -> if (f.isDirectory) f.walkTopDown().filter { it.isFile }.take(2000).map { it.path }.toList() else listOf(f.path) }
        if (paths.isNotEmpty()) MediaScannerConnection.scanFile(context, paths.toTypedArray(), null, null)
    }

    companion object {
        const val MARK = "file:"
        const val MAIN = "Phone"
        fun isOne(id: String) = id.startsWith(MARK)
        fun idOf(f: File) = MARK + f.path
    }
}
