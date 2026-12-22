package com.zr.securify.core

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import com.zr.securify.Diag
import java.io.File
import kotlin.concurrent.thread

/**
 * Asks Android why the app closed last time. A freeze, a full memory or a fault inside the page engine
 * ends the app from outside, so it can't write that down itself.
 */
object LastExit {
    fun look(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val app = context.applicationContext
        thread(name = "last-exit") {
            runCatching {
                val mark = File(app.filesDir, "last-exit")
                val seen = runCatching { mark.readText().toLong() }.getOrDefault(0L)
                val all = app.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(app.packageName, 0, 8)
                for (e in all.filter { it.timestamp > seen }.sortedBy { it.timestamp }) {
                    val why = words(e.reason) ?: continue
                    val trace = if (e.reason == ApplicationExitInfo.REASON_ANR || e.reason == ApplicationExitInfo.REASON_CRASH_NATIVE) runCatching { e.traceInputStream?.use { it.readBytes() } }.getOrNull() else null
                    val about = "${e.processName}, ${e.pss / 1024} MB, ${java.util.Date(e.timestamp)}. ${e.description.orEmpty()}"
                    Diag.error("crash", "$why\n$about" + (trace?.let { "\n" + gist(it, e.reason == ApplicationExitInfo.REASON_ANR) } ?: ""))
                }
                all.maxOfOrNull { it.timestamp }?.let { mark.writeText("$it") }
            }
        }
    }

    private fun words(reason: Int): String? = when (reason) {
        ApplicationExitInfo.REASON_ANR -> "Android closed the app because it stopped answering"
        ApplicationExitInfo.REASON_CRASH -> "The app closed because of an error"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "The app closed because of a fault in the page engine or another built-in part"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "Android closed the app to free memory"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "Android closed the app for using too much"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "The app couldn't start"
        else -> null
    }

    /**
     * The useful lines of a long report. For a freeze, what the main thread was doing. A fault's report
     * isn't text and holds pieces of memory, so only names of code and the reason are taken from it.
     */
    fun gist(report: ByteArray, frozen: Boolean): String {
        val text = String(report, Charsets.ISO_8859_1)
        if (frozen) return text.substringAfter("\"main\"", "").lineSequence().map { it.trim() }.filter { it.startsWith("at ") || it.startsWith("native: ") }.take(30).joinToString("\n")
        return Regex("[\\x20-\\x7e]{6,300}").findAll(text).map { it.value }
            .filter { CODE.containsMatchIn(it) }.distinct().take(40).joinToString("\n")
    }

    private val CODE = Regex("^SIG[A-Z]+$|Check failed|FATAL|\\.so$|^_Z|^Java_|^art_|^(?:android|androidx|org\\.chromium|com\\.zr)\\.[\\w.$]+$|::\\w+")
}
