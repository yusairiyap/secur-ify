package com.zr.securify.net

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.util.Log
import org.torproject.jni.TorService
import kotlin.concurrent.thread

/**
 * Runs the built-in Tor client (tor-android) inside the app.
 *
 * Every site gets its own Tor circuit (IsolateSOCKSAuth + a per-site SOCKS
 * username from [Router]), so different sites see different exit IP addresses,
 * and "new identity" moves every site to fresh circuits.
 */
object TorManager {
    private const val TAG = "TorManager"

    @Volatile var socksPort = 0
        private set
    @Volatile var isReady = false
        private set
    @Volatile var progress = 0
        private set
    @Volatile var status = "off"
        private set

    private var service: TorService? = null
    private var connection: ServiceConnection? = null
    private var lastNewnym = 0L
    /** Called (from any thread) when status or progress changes. */
    val listeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()

    fun start(context: Context) {
        if (connection != null) return
        val app = context.applicationContext
        status = "starting"
        progress = 0
        notifyChange()
        try {
            bind(app)
        } catch (e: Throwable) {
            // Never take the whole app down because Tor can't start.
            Log.e(TAG, "Tor failed to start", e)
            com.zr.securify.Diag.error("tor", "Tor failed to start", e)
            connection?.let { runCatching { app.unbindService(it) } }
            connection = null
            service = null
            status = "failed"
            notifyChange()
            Router.report("Tor couldn't start on this device. Pages stay blocked until you pick another network mode.")
        }
    }

    private fun bind(app: Context) {
        // Our own settings win over tor-android's defaults (SOCKS on 9050, HTTP tunnel on 8118).
        TorService.getTorrc(app).writeText(
            """
            SOCKSPort 127.0.0.1:auto IsolateSOCKSAuth
            HTTPTunnelPort 0
            ClientOnly 1
            AvoidDiskWrites 1
            """.trimIndent() + "\n",
        )
        val conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder) {
                service = (binder as TorService.LocalBinder).service
                startWatch()
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                service = null
                isReady = false
                status = "off"
                notifyChange()
            }
        }
        connection = conn
        app.bindService(Intent(app, TorService::class.java), conn, Context.BIND_AUTO_CREATE)
    }

    fun stop(context: Context) {
        val conn = connection ?: return
        connection = null
        try { context.applicationContext.unbindService(conn) } catch (e: Exception) { Log.w(TAG, e) }
        service = null
        isReady = false
        socksPort = 0
        progress = 0
        status = "off"
        notifyChange()
    }

    /** Asks Tor for new circuits. Tor allows this about once every 10 seconds. */
    fun newIdentity() {
        Router.identityEpoch = System.currentTimeMillis()
        val s = service ?: return
        val now = System.currentTimeMillis()
        if (now - lastNewnym < 10_000) return
        lastNewnym = now
        thread(isDaemon = true, name = "tor-newnym") {
            try { s.torControlConnection?.signal("NEWNYM") } catch (e: Exception) { Log.w(TAG, e) }
        }
    }

    private val watching = java.util.concurrent.atomic.AtomicBoolean(false)

    private fun startWatch() {
        if (!watching.compareAndSet(false, true)) return
        thread(isDaemon = true, name = "tor-watch") { try { watch() } finally { watching.set(false) } }
    }

    /** The internet is back: looks again at a Tor that couldn't connect without it. */
    fun wake() {
        if (connection == null || service == null || isReady) return
        status = "starting"
        notifyChange()
        startWatch()
    }

    private fun watch() {
        val deadline = System.currentTimeMillis() + 180_000
        while (connection != null && System.currentTimeMillis() < deadline) {
            // Nothing to wait for without a connection; [wake] carries on from here.
            if (Online.now == Online.State.OFF) return
            val s = service ?: return
            try {
                if (s.torControlConnection != null) {
                    if (socksPort <= 0) socksPort = s.socksPort
                    val phase = s.getInfo("status/bootstrap-phase") ?: ""
                    Regex("PROGRESS=(\\d+)").find(phase)?.groupValues?.get(1)?.toIntOrNull()?.let {
                        if (it != progress) { progress = it; notifyChange() }
                    }
                    val established = s.getInfo("status/circuit-established")?.trim() == "1"
                    if (established && socksPort > 0) {
                        isReady = true
                        status = "on"
                        progress = 100
                        notifyChange()
                        return
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, e)
            }
            Thread.sleep(700)
        }
        if (!isReady && connection != null) {
            status = "failed"
            notifyChange()
        }
    }

    private fun notifyChange() = listeners.forEach { it() }
}
