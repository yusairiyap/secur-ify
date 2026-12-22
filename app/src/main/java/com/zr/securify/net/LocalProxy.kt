package com.zr.securify.net

import android.util.Log
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.util.concurrent.Executors
import kotlin.concurrent.thread

/**
 * A tiny HTTP proxy on 127.0.0.1 that every WebView in the app is pointed at
 * (through androidx.webkit ProxyController). It lets secur-ify pick the route
 * for each connection (see [Router]): DNS over HTTPS, Tor, or your own proxy,
 * and block tracker hosts even for service workers and beacons.
 */
object LocalProxy {
    private const val TAG = "LocalProxy"
    private var server: ServerSocket? = null
    private val pool = Executors.newCachedThreadPool { r -> Thread(r, "proxy-conn").apply { isDaemon = true } }

    val port: Int get() = server?.localPort ?: 0

    /** Bytes carried to and from the internet since the app started, for the data used widget. */
    val carried = java.util.concurrent.atomic.AtomicLong(0)

    /** The tab name a download thread logs in to this proxy with (Tor per tab). */
    val loginName = ThreadLocal<String?>()

    @Synchronized
    fun start(): Int {
        server?.let { if (!it.isClosed) return it.localPort }
        // Downloads use HttpURLConnection, which asks this when the proxy wants a login.
        java.net.Authenticator.setDefault(object : java.net.Authenticator() {
            override fun getPasswordAuthentication(): java.net.PasswordAuthentication? {
                if (requestorType != RequestorType.PROXY || requestingPrompt != "secur-ify") return null
                return java.net.PasswordAuthentication(loginName.get() ?: "shared", "x".toCharArray())
            }
        })
        val s = ServerSocket(0, 256, InetAddress.getByName("127.0.0.1"))
        server = s
        thread(isDaemon = true, name = "proxy-accept") {
            while (!s.isClosed) {
                val client = try { s.accept() } catch (e: IOException) { break }
                pool.execute { handle(client) }
            }
        }
        return s.localPort
    }

    @Synchronized
    fun stop() {
        server?.close()
        server = null
    }

    private fun handle(client: Socket) {
        try {
            client.tcpNoDelay = true
            client.soTimeout = 30000
            val input = BufferedInputStream(client.getInputStream(), 16384)
            val out = client.getOutputStream()
            // Tor per tab: each WebView logs in to this proxy with its tab's name
            // (see TabHolder), which picks that tab's own Tor circuits. The login
            // is asked for on the same connection, because Android's own HTTP
            // client (used for downloads) answers on the socket it already has.
            var lines: List<String>
            var tab: String?
            var asks = 0
            while (true) {
                val headBytes = readHead(input) ?: return client.close()
                lines = String(headBytes, Charsets.ISO_8859_1).split("\r\n")
                tab = tabFrom(lines)
                if (tab != null || !Router.wantsTabLogin) break
                if (++asks > 2) return askForLogin(client, out, keepOpen = false)
                askForLogin(client, out, keepOpen = true)
            }
            val requestLine = lines[0].split(' ')
            if (requestLine.size < 3) return client.close()
            val method = requestLine[0]
            val target = requestLine[1]
            val version = requestLine[2]

            val upstream: Socket
            if (method.equals("CONNECT", ignoreCase = true)) {
                val (host, port) = splitHostPort(target, 443)
                upstream = try { Router.open(host, port, tab) } catch (e: IOException) {
                    return fail(client, out, e)
                }
                out.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray())
                out.flush()
            } else {
                val uri = try { URI(target) } catch (e: Exception) { return client.close() }
                val host = uri.host ?: return client.close()
                val port = if (uri.port > 0) uri.port else 80
                upstream = try { Router.open(host, port, tab) } catch (e: IOException) {
                    return fail(client, out, e, plain = true)
                }
                val path = (uri.rawPath?.ifEmpty { "/" } ?: "/") + (uri.rawQuery?.let { "?$it" } ?: "")
                val rebuilt = StringBuilder("$method $path $version\r\n")
                for (line in lines.drop(1)) {
                    if (line.isEmpty()) continue
                    val name = line.substringBefore(':').trim().lowercase()
                    if (name == "proxy-connection" || name == "proxy-authorization" ||
                        name == "connection" || name == "keep-alive"
                    ) continue
                    rebuilt.append(line).append("\r\n")
                }
                // One request per connection keeps the routing simple and correct.
                rebuilt.append("Connection: close\r\n\r\n")
                upstream.getOutputStream().write(rebuilt.toString().toByteArray(Charsets.ISO_8859_1))
                upstream.getOutputStream().flush()
            }
            client.soTimeout = 0
            relay(input, client, upstream)
        } catch (e: Exception) {
            Log.d(TAG, "connection ended: $e")
            try { client.close() } catch (_: IOException) {}
        }
    }

    /** The tab name from a `Proxy-Authorization: Basic` header, if any. */
    private fun tabFrom(lines: List<String>): String? {
        for (line in lines.drop(1)) {
            if (!line.startsWith("proxy-authorization:", ignoreCase = true)) continue
            val value = line.substringAfter(':').trim()
            if (!value.startsWith("Basic ", ignoreCase = true)) return null
            val decoded = try {
                String(android.util.Base64.decode(value.substring(6).trim(), android.util.Base64.DEFAULT), Charsets.UTF_8)
            } catch (e: IllegalArgumentException) {
                return null
            }
            return decoded.substringBefore(':').filter { it.isLetterOrDigit() || it == '_' || it == '-' }
                .take(80).ifEmpty { null }
        }
        return null
    }

    private fun askForLogin(client: Socket, out: OutputStream, keepOpen: Boolean) {
        try {
            out.write(
                ("HTTP/1.1 407 Proxy Authentication Required\r\n" +
                    "Proxy-Authenticate: Basic realm=\"secur-ify\"\r\n" +
                    "Content-Length: 0\r\n" +
                    (if (keepOpen) "Proxy-Connection: keep-alive\r\n\r\n" else "Connection: close\r\n\r\n")).toByteArray(),
            )
            out.flush()
        } catch (_: IOException) {}
        if (!keepOpen) client.close()
    }

    /** The login header a download or icon fetch sends up front, so no 407 round trip is needed. */
    fun loginHeader(name: String?): String =
        "Basic " + android.util.Base64.encodeToString("${name ?: "shared"}:x".toByteArray(), android.util.Base64.NO_WRAP)

    /** Said to WebView with a [plain] http page that failed, which it would otherwise show as an empty page. */
    const val PROBLEM = "X-Securify-Problem"

    private fun fail(client: Socket, out: OutputStream, e: IOException, plain: Boolean = false) {
        val status = if (e is BlockedException) "403 Blocked" else "502 Bad Gateway"
        try {
            out.write("HTTP/1.1 $status\r\n${if (plain) "$PROBLEM: 1\r\n" else ""}Content-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
            out.flush()
        } catch (_: IOException) {}
        client.close()
    }

    private fun relay(clientIn: InputStream, client: Socket, upstream: Socket) {
        val down = thread(isDaemon = true, name = "proxy-down") {
            copy(upstream.getInputStream(), client.getOutputStream())
            try { client.shutdownOutput() } catch (_: IOException) {}
        }
        copy(clientIn, upstream.getOutputStream())
        try { upstream.shutdownOutput() } catch (_: IOException) {}
        down.join(120_000)
        try { upstream.close() } catch (_: IOException) {}
        try { client.close() } catch (_: IOException) {}
    }

    private fun copy(input: InputStream, output: OutputStream) {
        val buf = ByteArray(16384)
        try {
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                carried.addAndGet(n.toLong())
                output.write(buf, 0, n)
                output.flush()
            }
        } catch (_: IOException) {
        }
    }

    fun splitHostPort(target: String, defaultPort: Int): Pair<String, Int> {
        if (target.startsWith("[")) {
            val end = target.indexOf(']')
            val host = target.substring(1, end)
            val port = target.substring(end + 1).removePrefix(":").toIntOrNull() ?: defaultPort
            return Pair(host, port)
        }
        val colon = target.lastIndexOf(':')
        return if (colon > 0) {
            Pair(target.substring(0, colon), target.substring(colon + 1).toIntOrNull() ?: defaultPort)
        } else {
            Pair(target, defaultPort)
        }
    }

    /** Reads bytes up to and including the blank line that ends an HTTP head. */
    fun readHead(input: InputStream): ByteArray? {
        val out = ByteArrayOutputStream()
        var state = 0
        while (out.size() < 65536) {
            val b = input.read()
            if (b < 0) return null
            out.write(b)
            state = when {
                b == '\r'.code && (state == 0 || state == 2) -> state + 1
                b == '\n'.code && (state == 1 || state == 3) -> state + 1
                else -> 0
            }
            if (state == 4) return out.toByteArray()
        }
        return null
    }
}
