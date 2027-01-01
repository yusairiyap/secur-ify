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
        val steps = Steps.start(app)
        val builds = runCatching { note(app) }.getOrDefault(emptyList())
        thread(name = "last-exit") {
            runCatching {
                val mark = File(app.filesDir, "last-exit")
                val seen = runCatching { mark.readText().toLong() }.getOrDefault(0L)
                val all = app.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(app.packageName, 0, 8)
                val newest = all.maxOfOrNull { it.timestamp }
                for (e in all.filter { it.timestamp > seen }.sortedBy { it.timestamp }) {
                    val why = words(e.reason) ?: continue
                    val behind = wasBehind(e.reason, e.importance)
                    val trace = if (e.reason == ApplicationExitInfo.REASON_ANR || e.reason == ApplicationExitInfo.REASON_CRASH_NATIVE) runCatching { e.traceInputStream?.use { it.readBytes() } }.getOrNull() else null
                    // Android often leaves the memory out.
                    val size = maxOf(e.pss, e.rss) / 1024
                    val about = "${e.processName}, ${if (size > 0) "$size MB, " else ""}${java.util.Date(e.timestamp)}. ${e.description.orEmpty()}"
                    Diag.log(if (behind) "info" else "error", if (behind) "closed" else "crash", "${if (behind) BEHIND else why}\n$about\n${whichBuild(builds, e.timestamp)}" + (trace?.let { "\n" + gist(it, e.reason == ApplicationExitInfo.REASON_ANR) } ?: "") + "\nPage engine: ${engine()}" + if (e.timestamp == newest && steps.isNotEmpty()) "\nJust before:\n$steps" else "")
                }
                all.maxOfOrNull { it.timestamp }?.let { mark.writeText("$it") }
            }
        }
    }

    /** One build of the app, and when it was put on. */
    class AppBuild(val name: String, val since: Long)

    /** Writes down which build runs from when, and answers with the last few, oldest first. */
    private fun note(app: Context): List<AppBuild> {
        val info = app.packageManager.getPackageInfo(app.packageName, 0)
        val f = File(app.filesDir, "builds")
        val had = if (f.exists()) f.readLines().mapNotNull { l -> l.split(' ').takeIf { it.size == 2 }?.let { p -> p[1].toLongOrNull()?.let { AppBuild(p[0], it) } } } else emptyList()
        val name = "${info.versionName}/${info.longVersionCode}".replace(' ', '_')
        if (had.lastOrNull()?.name == name) return had
        return (had + AppBuild(name, info.lastUpdateTime)).takeLast(8).also { all -> f.writeText(all.joinToString("\n") { "${it.name} ${it.since}" }) }
    }

    /** Says which build closed at [time]. A report often shows only after an update, and then isn't about the new build. */
    fun whichBuild(builds: List<AppBuild>, time: Long): String {
        val now = builds.lastOrNull() ?: return "Build: unknown"
        val then = builds.lastOrNull { it.since <= time }
        return if (then === now) "Build: ${now.name}, the one running now" else "Build: ${then?.name ?: "an older one"}, before ${now.name} was put on"
    }

    private const val BEHIND = "Android closed the app to free memory while you weren't using it. That's normal, and your tabs come back"

    /** Whether Android only took the memory of an app that wasn't being used. Playing media or being on screen counts as used. */
    fun wasBehind(reason: Int, importance: Int) =
        reason == ApplicationExitInfo.REASON_LOW_MEMORY && importance > ActivityManager.RunningAppProcessInfo.IMPORTANCE_PERCEPTIBLE

    private fun words(reason: Int): String? = when (reason) {
        ApplicationExitInfo.REASON_ANR -> "Android closed the app because it stopped answering"
        ApplicationExitInfo.REASON_CRASH -> "The app closed because of an error"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "The app closed because of a fault in the page engine or another built-in part"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "Android closed the app to free memory"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "Android closed the app for using too much"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "The app couldn't start"
        else -> null
    }

    private fun engine() = runCatching { android.webkit.WebView.getCurrentWebViewPackage()?.let { "${it.packageName} ${it.versionName}" } }.getOrNull() ?: "unknown"

    /** The useful lines of a long report: for a freeze, what the main thread was doing; for a fault, where it was. */
    fun gist(report: ByteArray, frozen: Boolean): String {
        if (!frozen) return runCatching { Tombstone.read(report) }.getOrElse { "The report couldn't be read: $it" }
        return String(report, Charsets.ISO_8859_1).substringAfter("\"main\"", "").lineSequence().map { it.trim() }.filter { it.startsWith("at ") || it.startsWith("native: ") }.take(30).joinToString("\n")
    }
}

/**
 * Android's report of a fault, which is a protocol buffer (tombstone.proto in Android's source). It holds
 * every thread and pieces of memory; only the reason and the steps of the thread that failed are taken.
 */
object Tombstone {
    private class Field(val number: Int, val value: Long, val bytes: ByteArray?) { val text get() = String(bytes ?: ByteArray(0)) }

    private fun fields(b: ByteArray): List<Field> {
        val out = ArrayList<Field>()
        var i = 0
        fun number(): Long { var v = 0L; var s = 0; while (true) { val x = b[i++].toInt(); v = v or ((x and 127).toLong() shl s); if (x >= 0) return v; s += 7 } }
        while (i < b.size) {
            val tag = number()
            val n = (tag ushr 3).toInt()
            when ((tag and 7).toInt()) {
                0 -> out += Field(n, number(), null)
                1 -> { i += 8; out += Field(n, 0, null) }
                2 -> { val size = number().toInt(); require(size >= 0 && size <= b.size - i); out += Field(n, 0, b.copyOfRange(i, i + size)); i += size }
                5 -> { i += 4; out += Field(n, 0, null) }
                else -> error("odd field")
            }
        }
        return out
    }

    fun read(report: ByteArray): String {
        val all = fields(report)
        fun one(l: List<Field>, n: Int) = l.firstOrNull { it.number == n }
        val out = ArrayList<String>()
        one(all, 10)?.bytes?.let { fields(it) }?.let { s ->
            out += "${one(s, 2)?.text ?: "Signal ${one(s, 1)?.value}"} ${one(s, 4)?.text.orEmpty()}" + if (one(s, 8)?.value == 1L) " at 0x" + java.lang.Long.toHexString(one(s, 9)?.value ?: 0) else ""
        }
        one(all, 14)?.text?.takeIf { it.isNotBlank() }?.let { out += "Said: " + it.take(300) }
        for (c in all.filter { it.number == 15 }) c.bytes?.let { fields(it) }?.let { one(it, 1) }?.let { out += "Likely: " + it.text.take(300) }
        val failed = one(all, 6)?.value
        for (t in all.filter { it.number == 16 }) {
            val pair = fields(t.bytes ?: continue)
            if (one(pair, 1)?.value != failed) continue
            val thread = fields(one(pair, 2)?.bytes ?: continue)
            out += "Thread: ${one(thread, 2)?.text}" + if (failed == one(all, 5)?.value) " (main)" else ""
            for ((i, f) in thread.filter { it.number == 4 }.take(40).withIndex()) {
                val s = fields(f.bytes ?: continue)
                out += "#$i ${one(s, 6)?.text.orEmpty().substringAfterLast('/')} ${one(s, 4)?.text?.takeIf { it.isNotEmpty() }?.take(160) ?: ("+0x" + java.lang.Long.toHexString(one(s, 1)?.value ?: 0))}"
            }
        }
        return out.joinToString("\n")
    }
}

/**
 * The last few things the app did with pages and extensions, kept on disk because a fault leaves no time to
 * write. Never holds addresses, and nothing about what a secure tab shows.
 */
object Steps {
    private var file: File? = null
    private val last = ArrayDeque<String>()

    /** Begins a new list, and answers with the one from before. */
    @Synchronized
    fun start(context: Context): String {
        val f = File(context.filesDir, "last-steps")
        file = f
        return runCatching { f.readText() }.getOrDefault("").also { runCatching { f.delete() } }
    }

    @Synchronized
    fun add(what: String) {
        val f = file ?: return
        last += java.text.SimpleDateFormat("HH:mm:ss.SSS", java.util.Locale.US).format(java.util.Date()) + " " + what
        while (last.size > 12) last.removeFirst()
        runCatching { f.writeText(last.joinToString("\n")) }
    }
}
