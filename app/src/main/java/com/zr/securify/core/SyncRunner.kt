package com.zr.securify.core

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.zr.securify.Diag
import com.zr.securify.net.Online
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** How often a device syncs. Each time wakes its connection, so less often is lighter on the battery. */
enum class SyncOften(val key: String, val label: String, val gap: Long) {
    LIVE("live", "Right away", 0),
    QUARTER("15m", "Every 15 minutes", 15 * 60_000L),
    HOUR("1h", "Every hour", 60 * 60_000L),
    SIX("6h", "Every 6 hours", 6 * 60 * 60_000L),
    HAND("hand", "Only when I tap Sync now", Long.MAX_VALUE),
    ;

    /** How long until the next one, counted from the [last]. 0 when it's due. */
    fun rest(last: Long, now: Long): Long = when {
        this == HAND -> Long.MAX_VALUE
        // Never yet, or the clock was put back.
        last <= 0 || last > now -> 0
        else -> (last + gap - now).coerceAtLeast(0)
    }

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: LIVE
    }
}

/**
 * Keeps this device and the others the same while secur-ify is on the screen. Google Drive can only
 * tell a web server about a change, not a phone, so this asks: every few seconds while the person is
 * busy here, less when they aren't or on mobile data, and not at all once the app is left. Asking is one small request.
 * With another [SyncOften] picked it leaves the connection alone until that long after the last time.
 */
class SyncRunner(private val context: Context, private val google: GoogleBackup, private val applied: (Set<String>) -> Unit) {
    /** What's in the way, in words for the person, or null. */
    var problem by mutableStateOf<String?>(null)
        private set
    /** A round is moving something. */
    var working by mutableStateOf(false)
        private set
    var devices by mutableStateOf(emptyList<SyncDevice>())
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val one = Mutex()
    private var loop: Job? = null
    /** When the next round is due because of a change here, or 0. */
    private var due = 0L
    private var dirty = true
    /** Something changed here that isn't written down with its time yet. */
    private var unnoted = true
    private var seen: String? = null
    private var ran = 0L
    private var whole = 0L
    private var touched = 0L
    private var failed = 0
    /** Set while a round writes: that isn't a change to tell the others about. */
    private var writing = false

    private val watch = SharedPreferences.OnSharedPreferenceChangeListener { _, raw ->
        val key = raw?.removePrefix(SavedPrefs.PREFIX) ?: return@OnSharedPreferenceChangeListener
        if (writing || !SyncEngine.synced(key) || key == "open") return@OnSharedPreferenceChangeListener
        dirty = true; unnoted = true
        val now = SystemClock.elapsedRealtime()
        // Pages follow each other quickly, and nobody waits for the last one on another device.
        // A note is saved over and over while it's written.
        val at = if (key == "history" || key == "notes") maxOf(now + 5_000, ran + (if (metered) SLOW else 30_000)) else maxOf(now + 2_000, ran + 6_000)
        due = if (due == 0L) at else minOf(due, at)
    }
    private var watched = emptyList<SharedPreferences>()

    private val on get() = google.sync && google.account != null

    /** The person is using the app. */
    fun touch() { touched = SystemClock.elapsedRealtime() }

    /** The app is on the screen. Also called after sync was turned on. */
    fun start() {
        if (!on || loop?.isActive == true) return
        touch()
        if (watched.isEmpty()) watched = listOf(
            context.getSharedPreferences(Profiles.prefsFile(), Context.MODE_PRIVATE), Profiles.sharedPrefs(context),
            context.getSharedPreferences(Profiles.part("adfilter"), Context.MODE_PRIVATE), context.getSharedPreferences("profiles", Context.MODE_PRIVATE),
        ).onEach { it.registerOnSharedPreferenceChangeListener(watch) }
        loop = scope.launch {
            devices = withContext(Dispatchers.IO) { SyncEngine.devices(context) }
            // The first page comes first.
            delay(1_500)
            while (on) {
                val rest = google.often.rest(google.lastSync, System.currentTimeMillis())
                if (rest > 0) { delay(rest.coerceAtMost(60_000)); continue }
                if (Online.now == Online.State.ON) round() else delay(5_000)
                val from = SystemClock.elapsedRealtime()
                while (on) {
                    if (google.often != SyncOften.LIVE && failed == 0) break
                    delay(1_000)
                    val now = SystemClock.elapsedRealtime()
                    if (Online.now != Online.State.ON) { failed = 0; continue }
                    if (if (failed > 0) now - from > minOf(15_000L shl (failed - 1).coerceAtMost(5), 300_000L) else (due in 1..now || now - from >= QUICK && now - from >= every(now))) break
                }
            }
        }
    }

    /** Another [SyncOften] was picked: goes by that from now on. */
    fun paced() {
        if (one.isLocked) return
        loop?.cancel(); loop = null
        start()
    }

    private fun every(now: Long): Long =
        pace(now - touched < 90_000, context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true, metered)

    /** On mobile data, or a hotspot that counts as it. */
    private val metered get() = context.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered == true

    /** The app was left: what changed goes out once more, or is written down for when it's back. */
    fun stop() {
        // A round that's cut short here starts over below.
        val busy = one.isLocked
        loop?.cancel(); loop = null
        if (!on) return
        google.keepLastSync()
        if (!dirty && !busy) return
        scope.launch {
            if (Online.now == Online.State.ON && (busy || google.often == SyncOften.LIVE)) withTimeoutOrNull(20_000) { round() }
            else if (unnoted) one.withLock { unnoted = false; withContext(Dispatchers.IO) { runCatching { engine(NOTHING).note() } } }
        }
    }

    /** For good: the window is gone. */
    fun close() {
        watched.forEach { it.unregisterOnSharedPreferenceChangeListener(watch) }
        watched = emptyList()
        loop?.cancel()
    }

    /** Forgets what the last round found, so the next one looks at everything. */
    fun again() { seen = null; dirty = true; failed = 0; problem = null }

    private fun engine(store: SyncStore) = SyncEngine(
        context, store,
        main = { block -> withContext(Dispatchers.Main) { writing = true; try { block() } finally { writing = false } } },
        applied = applied,
        thrifty = metered,
    )

    /** One round now. Returns whether it worked; [problem] says why not. */
    suspend fun round(interactive: Boolean = false): Boolean = one.withLock {
        // Now and then a whole round, so the others can see when this one was last here.
        val was = seen.takeIf { !dirty && SystemClock.elapsedRealtime() - whole < SyncEngine.SEEN }
        dirty = false; due = 0
        try {
            // Only shown when there's something to it, or the page would flicker every few seconds.
            val show = scope.launch { delay(600); working = true }
            try {
                seen = google.synced(interactive) { store -> engine(store).round(was) }
                if (was == null) whole = SystemClock.elapsedRealtime()
                devices = withContext(Dispatchers.IO) { SyncEngine.devices(context) }
            } finally { show.cancel(); working = false }
            google.lastSync = System.currentTimeMillis()
            // Or the app opening again after Android closed it would sync before it's due.
            if (google.often != SyncOften.LIVE) google.keepLastSync()
            problem = null; failed = 0
            true
        } catch (e: kotlinx.coroutines.CancellationException) {
            dirty = true
            throw e
        } catch (e: Throwable) {
            dirty = true; failed++
            if (failed == 1) Diag.log("warn", "sync", "Sync failed: ${e.javaClass.simpleName} ${e.message}")
            problem = when (e) {
                is GoogleBackup.Failure -> e.message
                is SyncDoc.Newer -> "Another device has a newer secur-ify. Update this one to keep syncing."
                is java.io.IOException -> "Google Drive can't be reached"
                else -> "Something went wrong. It tries again by itself."
            }
            false
        } finally {
            ran = SystemClock.elapsedRealtime()
        }
    }

    companion object {
        private const val QUICK = 12_000L
        private const val SLOW = 60_000L

        /** How long between two looks. Each one wakes the phone's mobile connection, which then stays awake for a while. */
        fun pace(busy: Boolean, saver: Boolean, metered: Boolean): Long = if (busy && !saver && !metered) QUICK else SLOW
    }

    private object NOTHING : SyncStore {
        override fun list() = emptyList<SyncStore.Entry>()
        override fun get(id: String) = error("offline")
        override fun put(name: String, bytes: ByteArray, id: String?) = error("offline")
        override fun delete(id: String) = error("offline")
    }
}
