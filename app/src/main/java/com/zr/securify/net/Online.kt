package com.zr.securify.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Whether the phone can reach the internet, told by Android as it changes, so nothing polls.
 *
 * It looks at the Wi-Fi, mobile or cable connection itself and not at a VPN on top of it: a VPN
 * stays "connected" when the Wi-Fi under it is gone.
 */
object Online {
    enum class State {
        /** Working, as far as anyone knows. */
        ON,
        /** Connected to something that has no internet, like a router with its line down. */
        LIMITED,
        /** Not connected to anything. */
        OFF,
    }

    /** One connection: [works] when Android has checked it reaches the internet, [signIn] when it wants a login page first. */
    data class Link(val works: Boolean, val signIn: Boolean = false)

    var state by mutableStateOf(State.ON)
        private set
    /** When the internet last came back, so answers from before can be asked again. */
    var backAt by mutableLongStateOf(0L)
        private set
    /** The same as [state], for other threads. */
    @Volatile var now = State.ON
        private set

    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val links = HashMap<Network, Link>()
    private var manager: ConnectivityManager? = null
    /** Something got through although Android's own check didn't, as when a filter blocks that check. */
    private var reached = false
    private var doubted = 0L

    fun judge(links: Collection<Link>, reached: Boolean): State = when {
        links.isEmpty() -> State.OFF
        links.any { it.works } -> State.ON
        reached && links.none { it.signIn } -> State.ON
        else -> State.LIMITED
    }

    /** Called on the main thread. Does nothing the second time. */
    @Suppress("DEPRECATION")
    fun start(context: Context) {
        if (manager != null) return
        val m = context.applicationContext.getSystemService(ConnectivityManager::class.java) ?: return
        manager = m
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                val link = linkOf(caps)
                if (links.put(network, link) == link) return
                update()
            }

            override fun onLost(network: Network) {
                links.remove(network)
                reached = false
                update()
            }
        }
        // Without a first look, starting with no connection at all would never be noticed: nothing calls back then.
        var unknown = false
        runCatching {
            for (n in m.allNetworks) {
                val caps = m.getNetworkCapabilities(n)
                if (caps == null) unknown = true
                else if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) links[n] = linkOf(caps)
            }
        }.onFailure { unknown = true }
        // A plain request leaves VPNs out.
        val listening = runCatching {
            m.registerNetworkCallback(NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), callback, main)
        }.isSuccess
        if (listening && !(unknown && links.isEmpty())) update()
    }

    private fun linkOf(caps: NetworkCapabilities) = Link(
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL),
    )

    private fun update() = set(judge(links.values, reached))

    internal fun set(to: State) {
        if (to == now) return
        now = to
        state = to
        if (to == State.ON) {
            backAt = System.currentTimeMillis()
            TorManager.wake()
        }
    }

    /** A connection to a real server was made. From any thread. */
    fun worked() {
        if (now == State.LIMITED) main.post { if (!reached) { reached = true; update() } }
    }

    /** A page couldn't be reached: asks Android to check the connection again. */
    fun doubt() {
        val m = manager ?: return
        val at = SystemClock.elapsedRealtime()
        if (now == State.OFF || (doubted > 0 && at - doubted < 10_000)) return
        doubted = at
        reached = false
        for (n in links.keys.toList()) runCatching { m.reportNetworkConnectivity(n, false) }
    }
}
