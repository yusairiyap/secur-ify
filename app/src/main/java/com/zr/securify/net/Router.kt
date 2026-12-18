package com.zr.securify.net

import java.io.IOException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket

/** Thrown when a host is on the block list; the proxy answers 403. */
class BlockedException(host: String) : IOException("Blocked: $host")

/**
 * Decides how every connection the browser makes leaves the phone:
 * directly (with DNS over HTTPS), through the built-in Tor client, or
 * through a SOCKS5 / HTTP proxy that you supply.
 */
object Router {
    enum class Mode { DIRECT, TOR, SOCKS, HTTP }

    @Volatile var mode = Mode.DIRECT
    @Volatile var resolver: DohResolver? = null
    @Volatile var upstreamHost = ""
    @Volatile var upstreamPort = 0
    @Volatile var upstreamUser = ""
    @Volatile var upstreamPass = ""

    /** Tor only: give each secure tab its own circuits (the tab is named in proxy login). */
    @Volatile var perTab = true

    /** Tor + [perTab]: the browser must name its tab before the proxy forwards anything. */
    val wantsTabLogin: Boolean get() = mode == Mode.TOR && perTab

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
            throw BlockedException(host)
        }
        try {
            return route(host, port, tab, siteOf(host))
        } catch (e: IOException) {
            report(explain(host, e))
            throw e
        }
    }

    private fun explain(host: String, e: IOException): String {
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
        return when (mode) {
            Mode.DIRECT -> direct(host, port)
            Mode.TOR -> {
                val torPort = TorManager.socksPort
                // Kill switch: never fall back to a direct connection.
                if (!TorManager.isReady || torPort <= 0) throw IOException("Tor is not connected yet")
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

    private fun direct(host: String, port: Int): Socket {
        val r = resolver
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
