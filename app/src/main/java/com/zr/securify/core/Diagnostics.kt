package com.zr.securify.core

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/** One line of the diagnostic log. */
data class DiagEntry(
    val time: Long,
    /** `error`, `warning` or `info`. */
    val level: String,
    /** Where it happened: app, startup, native, tor, network, page... */
    val source: String,
    val message: String,
    val detail: String? = null,
) {
    val isError get() = level == "error"

    fun toJson(): String = JSONObject().apply {
        put("t", time)
        put("l", level)
        put("s", source)
        put("m", message)
        if (detail != null) put("d", detail)
    }.toString()

    fun asText(): String {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date(time))
        val head = "$stamp ${level.uppercase()} [$source] $message"
        return if (detail.isNullOrEmpty()) head else "$head\n$detail"
    }

    companion object {
        fun fromJson(line: String): DiagEntry? = try {
            val o = JSONObject(line)
            DiagEntry(
                time = o.optLong("t", 0),
                level = o.optString("l", "info").let { if (it == "warn") "warning" else it },
                source = o.optString("s", "app"),
                message = o.optString("m", ""),
                detail = if (o.has("d") && !o.isNull("d")) o.optString("d") else null,
            )
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * The app's own diagnostic log: errors and, if you turn it on, each step of
 * starting up. Kept on the phone in the app's private storage, shown in
 * Settings > Diagnostics, and never sent anywhere.
 */
object Diagnostics {
    private const val MAX = 600
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val started = SystemClock.elapsedRealtime()

    val entries = mutableStateListOf<DiagEntry>()
    var enabled by mutableStateOf(true)
        private set
    var detailed by mutableStateOf(false)
        private set

    private var file: File? = null
    private var prefs: SavedPrefs? = null

    /** Milliseconds since the app process started this run. */
    val sinceStart: Long get() = SystemClock.elapsedRealtime() - started

    fun load(context: Context, prefs: SavedPrefs) {
        this.prefs = prefs
        enabled = prefs.getBool("diagEnabled") ?: true
        detailed = prefs.getBool("diagDetailed") ?: false
        val f = File(context.filesDir, "diagnostics.log")
        // A new window in the same run (after changing profile, for one) already has the lines.
        if (f == file) return
        file = f
        entries.clear()
        try {
            if (f.exists()) {
                val lines = f.readLines()
                lines.drop(maxOf(0, lines.size - MAX)).mapNotNullTo(entries) { DiagEntry.fromJson(it) }
                if (lines.size > MAX) rewrite()
            }
        } catch (_: Exception) {
        }
    }

    fun error(source: String, error: Throwable) {
        val stack = error.stackTrace.take(12).joinToString("\n") { "  at $it" }
        log("error", source, error.toString(), stack.ifEmpty { null })
    }

    fun error(source: String, message: String, detail: String? = null) = log("error", source, message, detail)

    fun warning(source: String, message: String, detail: String? = null) = log("warning", source, message, detail)

    /** A step worth knowing about only when the detailed log is on. */
    fun step(source: String, message: String) {
        if (detailed) log("info", source, message)
    }

    fun log(level: String, source: String, message: String, detail: String? = null) {
        if (!enabled) return
        val e = DiagEntry(System.currentTimeMillis(), level, source, message, detail)
        onMain { add(e) }
    }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }

    private fun add(e: DiagEntry) {
        entries.add(e)
        if (entries.size > MAX) entries.removeRange(0, entries.size - MAX)
        val f = file ?: return
        val line = e.toJson() + "\n"
        io.execute { runCatching { f.appendText(line) } }
    }

    /** Pulls in what the Android side logged (crashes, Tor, downloads...). */
    fun importNative(text: String) {
        if (text.isBlank()) return
        val imported = text.lines().filter { it.isNotBlank() }.mapNotNull { DiagEntry.fromJson(it) }
        if (imported.isEmpty()) return
        onMain {
            imported.forEach { add(it) }
            val sorted = entries.sortedBy { it.time }
            entries.clear()
            entries.addAll(sorted)
        }
    }

    private fun rewrite() {
        val f = file ?: return
        val text = entries.joinToString("") { it.toJson() + "\n" }
        io.execute { runCatching { f.writeText(text) } }
    }

    fun clear() {
        entries.clear()
        rewrite()
    }

    fun turnOn(on: Boolean) {
        enabled = on
        prefs?.edit { putBool("diagEnabled", on) }
        com.zr.securify.Diag.enabled = on
    }

    fun showDetail(on: Boolean) {
        detailed = on
        prefs?.edit { putBool("diagDetailed", on) }
    }

    val errorCount: Int get() = entries.count { it.isError }

    /** The log as plain text, newest last, ready to paste into a message. */
    fun exportText(errorsOnly: Boolean = false, about: Map<String, String> = emptyMap()): String {
        val b = StringBuilder("secur-ify diagnostic log\n")
        about.forEach { (k, v) -> b.append("$k: $v\n") }
        b.append("Exported: ${Date()}\n\n")
        entries.filter { !errorsOnly || it.isError }.forEach { b.append(it.asText()).append('\n') }
        return b.toString()
    }
}
