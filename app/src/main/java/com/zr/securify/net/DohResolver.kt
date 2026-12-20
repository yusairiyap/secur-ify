package com.zr.securify.net

import android.util.Base64
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

/**
 * DNS over HTTPS (RFC 8484, wire format), so the network operator only sees
 * an encrypted connection to the DNS provider instead of every site name.
 *
 * Works with any standard DoH server (Cloudflare, Quad9, Mullvad, AdGuard,
 * Google, NextDNS, your own). The provider's own host name is looked up once
 * with the system resolver to bootstrap the connection.
 */
class DohResolver(private val endpoint: String) {

    private data class Entry(val addresses: List<InetAddress>, val expiresAt: Long)

    private val cache = ConcurrentHashMap<String, Entry>()

    /** Called when the DoH server can't be reached and the phone's DNS is used instead. */
    @Volatile var onUnreachable: ((Exception) -> Unit)? = null

    fun resolve(host: String): List<InetAddress> {
        literal(host)?.let { return listOf(it) }
        val key = host.lowercase()
        val now = System.currentTimeMillis()
        cache[key]?.let { if (it.expiresAt > now) return it.addresses }

        val (addresses, ttl) = try {
            query(key, TYPE_A).let { a ->
                if (a.first.isNotEmpty()) a else query(key, TYPE_AAAA)
            }
        } catch (e: java.io.IOException) {
            // The DoH server can't be reached (some VPNs and ad blockers block
            // known DoH servers). Use the phone's DNS so pages still load, and
            // say so once in a while.
            onUnreachable?.invoke(e)
            val system = InetAddress.getAllByName(host).toList()
            Pair(system, 60)
        }
        if (addresses.isEmpty()) throw java.net.UnknownHostException("DoH: no address for $host")
        val seconds = ttl.coerceIn(30, 600)
        cache[key] = Entry(addresses, now + seconds * 1000L)
        return addresses
    }

    fun clear() = cache.clear()

    private fun query(host: String, type: Int): Pair<List<InetAddress>, Int> {
        val packet = buildQuery(host, type)
        val encoded = Base64.encodeToString(packet, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        val separator = if (endpoint.contains('?')) '&' else '?'
        val connection = URL("$endpoint${separator}dns=$encoded").openConnection() as HttpURLConnection
        connection.connectTimeout = 8000
        connection.readTimeout = 8000
        connection.setRequestProperty("Accept", "application/dns-message")
        connection.useCaches = false
        try {
            val code = connection.responseCode
            if (code != 200) throw java.io.IOException("DNS server answered HTTP $code")
            val body = connection.inputStream.use { it.readBytes() }
            return parseAnswer(body, type)
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val TYPE_A = 1
        const val TYPE_AAAA = 28

        /** Returns an address without any lookup when [host] is already an IP literal. */
        fun literal(host: String): InetAddress? {
            val h = host.removePrefix("[").removeSuffix("]")
            val isV4 = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$").matches(h)
            val isV6 = h.contains(':') && Regex("^[0-9a-fA-F:.]+$").matches(h)
            return if (isV4 || isV6) InetAddress.getByName(h) else null
        }

        fun buildQuery(host: String, type: Int): ByteArray {
            val out = ByteArrayOutputStream()
            val id = Random.nextInt(0, 0xFFFF)
            out.write(id shr 8); out.write(id and 0xFF)
            out.write(0x01); out.write(0x00) // recursion desired
            out.write(0); out.write(1)       // QDCOUNT = 1
            repeat(6) { out.write(0) }       // AN, NS, AR counts
            for (label in host.trimEnd('.').split('.')) {
                val bytes = label.toByteArray(Charsets.UTF_8)
                out.write(bytes.size)
                out.write(bytes)
            }
            out.write(0)
            out.write(type shr 8); out.write(type and 0xFF)
            out.write(0); out.write(1) // class IN
            return out.toByteArray()
        }

        /** Parses the answer section and returns the addresses of [type] and the lowest TTL. */
        fun parseAnswer(msg: ByteArray, type: Int): Pair<List<InetAddress>, Int> {
            fun u16(i: Int) = ((msg[i].toInt() and 0xFF) shl 8) or (msg[i + 1].toInt() and 0xFF)
            fun u32(i: Int) = (u16(i).toLong() shl 16) or u16(i + 2).toLong()
            fun skipName(start: Int): Int {
                var i = start
                while (i < msg.size) {
                    val len = msg[i].toInt() and 0xFF
                    if (len == 0) return i + 1
                    if (len and 0xC0 == 0xC0) return i + 2
                    i += len + 1
                }
                return i
            }
            if (msg.size < 12) return Pair(emptyList(), 60)
            val qd = u16(4)
            val an = u16(6)
            var i = 12
            repeat(qd) { i = skipName(i) + 4 }
            val result = mutableListOf<InetAddress>()
            var ttl = Int.MAX_VALUE
            repeat(an) {
                if (i >= msg.size) return@repeat
                i = skipName(i)
                if (i + 10 > msg.size) return@repeat
                val rType = u16(i)
                val rTtl = u32(i + 4)
                val rdLen = u16(i + 8)
                val rData = i + 10
                if (rType == type && rData + rdLen <= msg.size &&
                    ((type == TYPE_A && rdLen == 4) || (type == TYPE_AAAA && rdLen == 16))
                ) {
                    result.add(InetAddress.getByAddress(msg.copyOfRange(rData, rData + rdLen)))
                    ttl = minOf(ttl, rTtl.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                }
                i = rData + rdLen
            }
            return Pair(result, if (ttl == Int.MAX_VALUE) 60 else ttl)
        }
    }
}
