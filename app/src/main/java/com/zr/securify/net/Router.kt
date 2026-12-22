package com.zr.securify.net

import java.io.IOException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket

/** Thrown when a host is on the block list; the proxy answers 403. */
class BlockedException(host: String) : IOException("Blocked: $host")

/** Thrown at once when the phone isn't connected to anything, instead of waiting for a VPN that leads nowhere. */
class OfflineException : IOException("No connection")

class TorWaitException : IOException("Tor is not connected yet")

/**
 * Decides how every connection the browser makes leaves the phone:
 * directly (with DNS over HTTPS), through the built-in Tor client, or
 * through a SOCKS5 / HTTP proxy that you supply.
 */
object Router {
    enum class Mode { DIRECT, TOR, SOCKS, HTTP }

    /** How normal tabs (and the app's own requests) go out. */
    @Volatile var mode = Mode.DIRECT

    /** How secure tabs go out; each secure tab logs in with its own profile name. */
    @Volatile var secureMode = Mode.TOR

    /** False when this WebView can't give secure tabs their own profile, so they can't be told apart. */
    @Volatile var canTellTabs = true

    /** Encrypted DNS for tabs that go out directly, or null for the phone's own. */
    @Volatile var resolver: DohResolver? = null

    /** The same for secure tabs. It's the same object as [resolver] when both use one service. */
    @Volatile var secureResolver: DohResolver? = null
    @Volatile var upstreamHost = ""
    @Volatile var upstreamPort = 0
    @Volatile var upstreamUser = ""
    @Volatile var upstreamPass = ""

    /** Tor only: give each secure tab its own circuits (the tab is named in proxy login). */
    @Volatile var perTab = true

    /** Tor + [perTab], or different routes or DNS for secure tabs: the browser must name its tab before the proxy forwards anything. */
    val wantsTabLogin: Boolean
        get() = (canTellTabs && (secureMode != mode || (mode == Mode.DIRECT && secureResolver !== resolver))) || ((mode == Mode.TOR || secureMode == Mode.TOR) && perTab)

    /** Any tab uses Tor. */
    val usesTor: Boolean get() = mode == Mode.TOR || secureMode == Mode.TOR

    /** Secure tabs log in with their profile name ("sec_..."); everything else is a normal tab. */
    fun isSecure(tab: String?): Boolean = tab != null && tab.startsWith("sec_")

    /**
     * The way [tab] goes out. When secure tabs can't be told apart, the stricter
     * of the two (Tor, then a proxy) is used for everything.
     */
    fun modeFor(tab: String?): Mode {
        if (!canTellTabs) return listOf(mode, secureMode).maxBy { rank(it) }
        return if (isSecure(tab)) secureMode else mode
    }

    /** Who looks up names for [tab] when it goes out directly. */
    fun resolverFor(tab: String?): DohResolver? = if (canTellTabs && isSecure(tab)) secureResolver else resolver

    private fun rank(m: Mode) = when (m) { Mode.TOR -> 3; Mode.SOCKS -> 2; Mode.HTTP -> 1; Mode.DIRECT -> 0 }

    /**
     * Bumped on every "new identity". With Tor, each value of this, combined
     * with the site, gets its own circuit, so its own exit IP address.
     */
    @Volatile var identityEpoch = System.currentTimeMillis()

    /** Gets a short, readable message when a connection can't be made (shown as a toast). */
    @Volatile var onProblem: ((String) -> Unit)? = null
    private val lastReported = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** Reports [message] at most once every 20 seconds. */
    fun report(message: String) {
        // With no connection everything fails, and the app says that itself.
        if (Online.now == Online.State.OFF) return
        val now = System.currentTimeMillis()
        // The same problem with a new local port is still the same problem.
        val key = message.replace(Regex("port \\d+"), "port")
        val last = lastReported[key] ?: 0L
        if (now - last < 60_000) return
        lastReported[key] = now
        android.util.Log.w("Router", message)
        com.zr.securify.Diag.log("warning", "network", message)
        onProblem?.invoke(message)
    }

    /** [tab] is the tab's proxy login name, or null when the browser sent none. */
    fun open(host: String, port: Int, tab: String? = null): Socket {
        if (Blocklist.isBlocked(host)) {
            Blocklist.blockedCount.incrementAndGet()
            throw BlockedException(host).also { note(host, it) }
        }
        try {
            if (Online.now == Online.State.OFF && !nearby(host)) throw OfflineException()
            return route(host, port, tab, siteOf(host))
        } catch (e: IOException) {
            note(host, e)
            // Pages that can't be reached only show a message when you ask for them,
            // and a site that's down isn't the app's problem, so it isn't logged.
            if (com.zr.securify.web.Prefs.showNetErrors) report(explain(host, e, modeFor(tab)))
            throw e
        }
    }

    /** An address on the phone or right beside it, which a hotspot reaches without internet. */
    fun nearby(host: String): Boolean {
        if (host == "localhost" || host.endsWith(".local")) return true
        val a = DohResolver.literal(host) ?: return false
        return a.isLoopbackAddress || a.isSiteLocalAddress || a.isLinkLocalAddress
    }

    private val problems = object : LinkedHashMap<String, Pair<PageProblem.Kind, Long>>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<PageProblem.Kind, Long>>) = size > 40
    }

    private fun note(host: String, e: IOException) {
        val kind = when (e) {
            is BlockedException -> PageProblem.Kind.BLOCKED
            is TorWaitException -> PageProblem.Kind.TOR
            is OfflineException, is NoLookupException -> PageProblem.Kind.OFFLINE
            is java.net.UnknownHostException -> PageProblem.Kind.NOT_FOUND
            is java.net.SocketTimeoutException -> PageProblem.Kind.SLOW
            else -> PageProblem.Kind.OTHER
        }
        synchronized(problems) { problems.remove(host); problems[host] = kind to System.currentTimeMillis() }
    }

    /** What went wrong with [host] a moment ago. WebView only learns that the proxy said no. */
    fun problemWith(host: String?): PageProblem.Kind? {
        val (kind, at) = synchronized(problems) { problems[host ?: return null] } ?: return null
        return kind.takeIf { System.currentTimeMillis() - at < 15_000 }
    }

    private fun explain(host: String, e: IOException, mode: Mode): String {
        val why = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
        return when (mode) {
            Mode.TOR -> if (!TorManager.isReady) {
                "Tor is still connecting (${TorManager.progress}%). Pages load once it's ready."
            } else {
                "Tor couldn't reach $host: $why"
            }
            Mode.SOCKS -> "Your SOCKS5 proxy at $upstreamHost:$upstreamPort didn't work: $why"
            Mode.HTTP -> "Your HTTP proxy at $upstreamHost:$upstreamPort didn't work: $why"
            Mode.DIRECT -> if (e is java.net.UnknownHostException) {
                "Couldn't find $host. Check the address or your connection."
            } else {
                when (e) {
                    is java.net.SocketTimeoutException -> "Couldn't reach $host: it didn't answer in time"
                    is java.net.ConnectException -> "Couldn't connect to $host"
                    else -> "Couldn't reach $host: $why"
                }
            }
        }
    }

    /**
     * Opens a connection to [host]. With Tor, connections that share the tab
     * name and [site] share a circuit; any other pair gets its own exit IP.
     */
    private fun route(host: String, port: Int, tab: String?, site: String): Socket {
        val socket = connect(host, port, tab, site)
        Online.worked()
        if (modeFor(tab) == Mode.DIRECT) resolverFor(tab)?.connected(host)
        return socket
    }

    private fun connect(host: String, port: Int, tab: String?, site: String): Socket {
        return when (modeFor(tab)) {
            Mode.DIRECT -> direct(host, port, resolverFor(tab))
            Mode.TOR -> {
                val torPort = TorManager.socksPort
                // Kill switch: never fall back to a direct connection.
                if (!TorManager.isReady || torPort <= 0) throw TorWaitException()
                val who = if (perTab) tab ?: "shared" else "shared"
                socks5("127.0.0.1", torPort, host, port, "securify-$identityEpoch-$who-$site", "x")
            }
            Mode.SOCKS -> socks5(upstreamHost, upstreamPort, host, port, upstreamUser, upstreamPass)
            Mode.HTTP -> httpConnect(host, port)
        }
    }

    /**
     * GETs a small HTTPS resource the same way [pageHost]'s page in [tab] is
     * routed (same Tor circuit), so "your IP" matches what that site sees.
     */
    fun fetch(url: String, pageHost: String, tab: String?): String {
        val u = java.net.URI(url)
        val host = u.host ?: throw IOException("Bad address")
        val port = if (u.port > 0) u.port else 443
        if (Online.now == Online.State.OFF) throw OfflineException()
        val raw = route(host, port, tab, siteOf(pageHost.ifEmpty { host }))
        raw.soTimeout = 20000
        val factory = javax.net.ssl.SSLSocketFactory.getDefault() as javax.net.ssl.SSLSocketFactory
        val ssl = factory.createSocket(raw, host, port, true) as javax.net.ssl.SSLSocket
        ssl.use {
            it.startHandshake()
            if (!javax.net.ssl.HttpsURLConnection.getDefaultHostnameVerifier().verify(host, it.session)) {
                throw IOException("Certificate doesn't match $host")
            }
            val path = (u.rawPath?.ifEmpty { "/" } ?: "/") + (u.rawQuery?.let { q -> "?$q" } ?: "")
            it.outputStream.write(
                ("GET $path HTTP/1.0\r\nHost: $host\r\nAccept: application/json, application/dns-json\r\n" +
                    "User-Agent: secur-ify\r\nConnection: close\r\n\r\n").toByteArray(),
            )
            it.outputStream.flush()
            val text = String(it.inputStream.readBytes(), Charsets.UTF_8)
            val status = text.substringBefore("\r\n").split(' ').getOrNull(1)
            if (status != "200") throw IOException("$host answered ${status ?: "nothing"}")
            return text.substringAfter("\r\n\r\n")
        }
    }

    /** Rough registrable domain ("news.example.co.uk" -> "example.co.uk"). */
    fun siteOf(host: String): String {
        val labels = host.lowercase().trimEnd('.').split('.')
        if (labels.size <= 2) return labels.joinToString(".")
        val secondLevel = labels[labels.size - 2]
        val shortSecond = secondLevel.length <= 3 && labels.last().length == 2
        val take = if (shortSecond) 3 else 2
        return labels.takeLast(take).joinToString(".")
    }

    private fun direct(host: String, port: Int, r: DohResolver?): Socket {
        val addresses = if (r != null) r.resolve(host) else java.net.InetAddress.getAllByName(host).toList()
        var last: IOException? = null
        for (address in addresses.take(4)) {
            val socket = Socket()
            try {
                socket.connect(InetSocketAddress(address, port), 15000)
                socket.tcpNoDelay = true
                return socket
            } catch (e: IOException) {
                last = e
                socket.close()
            }
        }
        throw last ?: IOException("Cannot connect to $host")
    }

    private fun socks5(
        proxyHost: String, proxyPort: Int, host: String, port: Int, user: String, pass: String,
    ): Socket {
        if (proxyHost.isEmpty() || proxyPort <= 0) throw IOException("No SOCKS proxy set")
        val socket = Socket()
        try {
            socket.connect(InetSocketAddress(proxyHost, proxyPort), 20000)
            socket.tcpNoDelay = true
            socket.soTimeout = 60000
            val out = socket.getOutputStream()
            val input = socket.getInputStream()
            val useAuth = user.isNotEmpty()
            out.write(if (useAuth) byteArrayOf(5, 1, 2) else byteArrayOf(5, 1, 0))
            out.flush()
            val greeting = readN(input, 2)
            if (greeting[0].toInt() != 5) throw IOException("Not a SOCKS5 proxy")
            when (greeting[1].toInt() and 0xFF) {
                0 -> {}
                2 -> {
                    val u = user.toByteArray()
                    val p = pass.toByteArray()
                    out.write(byteArrayOf(1, u.size.toByte()) + u + byteArrayOf(p.size.toByte()) + p)
                    out.flush()
                    val auth = readN(input, 2)
                    if (auth[1].toInt() != 0) throw IOException("SOCKS login refused")
                }
                else -> throw IOException("SOCKS proxy wants an unsupported login")
            }
            // Send the host NAME so the proxy (or Tor exit) does the DNS lookup.
            val name = host.toByteArray()
            out.write(byteArrayOf(5, 1, 0, 3, name.size.toByte()) + name +
                byteArrayOf((port shr 8).toByte(), (port and 0xFF).toByte()))
            out.flush()
            val reply = readN(input, 4)
            if (reply[1].toInt() != 0) throw IOException("SOCKS connect failed (${reply[1]})")
            when (reply[3].toInt()) {
                1 -> readN(input, 4 + 2)
                4 -> readN(input, 16 + 2)
                3 -> readN(input, (readN(input, 1)[0].toInt() and 0xFF) + 2)
            }
            socket.soTimeout = 0
            return socket
        } catch (e: IOException) {
            socket.close()
            throw e
        }
    }

    private fun httpConnect(host: String, port: Int): Socket {
        if (upstreamHost.isEmpty() || upstreamPort <= 0) throw IOException("No HTTP proxy set")
        val socket = Socket()
        try {
            socket.connect(InetSocketAddress(upstreamHost, upstreamPort), 20000)
            socket.soTimeout = 60000
            val sb = StringBuilder("CONNECT $host:$port HTTP/1.1\r\nHost: $host:$port\r\n")
            if (upstreamUser.isNotEmpty()) {
                val token = android.util.Base64.encodeToString(
                    "$upstreamUser:$upstreamPass".toByteArray(), android.util.Base64.NO_WRAP,
                )
                sb.append("Proxy-Authorization: Basic $token\r\n")
            }
            sb.append("\r\n")
            socket.getOutputStream().write(sb.toString().toByteArray())
            val head = String(LocalProxy.readHead(socket.getInputStream()) ?: ByteArray(0), Charsets.ISO_8859_1)
            val status = head.substringBefore("\r\n").split(' ').getOrNull(1)
            if (status != "200") throw IOException("HTTP proxy refused: ${head.substringBefore("\r\n")}")
            socket.soTimeout = 0
            return socket
        } catch (e: IOException) {
            socket.close()
            throw e
        }
    }

    private fun readN(input: InputStream, n: Int): ByteArray {
        val buf = ByteArray(n)
        var read = 0
        while (read < n) {
            val r = input.read(buf, read, n - read)
            if (r < 0) throw IOException("Proxy closed the connection")
            read += r
        }
        return buf
    }
}
