package com.zr.securify

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * A small error log kept in the app's own storage. The Diagnostics page in
 * settings reads it, so problems can be copied and reported. Holds no page
 * contents, only what went wrong and where.
 */
object Diag {
    @Volatile private var file: File? = null
    @Volatile var enabled = true
    private var installed = false

    fun init(context: Context) {
        file = File(context.filesDir, "diag-native.log")
        if (installed) return
        installed = true
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            write("error", "crash", "App closed by an error on ${thread.name}: $e", e.stackTraceToString().take(4000), force = true)
            previous?.uncaughtException(thread, e)
        }
    }

    /** A drag and drop record, always kept so it can be checked on the phone. */
    fun drag(message: String, detail: String? = null) = write("info", "drag", message, detail, force = true)

    fun log(level: String, source: String, message: String, detail: String? = null) =
        write(level, source, message, detail, force = false)

    fun error(source: String, message: String, e: Throwable? = null) =
        write("error", source, message + (e?.let { ": $it" } ?: ""), e?.stackTraceToString()?.take(3000), force = false)

    @Synchronized
    private fun write(level: String, source: String, message: String, detail: String?, force: Boolean) {
        if (!enabled && !force) return
        val f = file ?: return
        try {
            if (f.length() > 256_000) f.writeText("")
            val line = JSONObject()
                .put("t", System.currentTimeMillis())
                .put("l", level)
                .put("s", source)
                .put("m", message)
            if (detail != null) line.put("d", detail)
            f.appendText(line.toString() + "\n")
        } catch (_: Exception) {
        }
    }

    /** Everything logged since the last call, one JSON object per line. */
    @Synchronized
    fun take(): String {
        val f = file ?: return ""
        return try {
            val text = if (f.exists()) f.readText() else ""
            f.writeText("")
            text
        } catch (_: Exception) {
            ""
        }
    }
}
