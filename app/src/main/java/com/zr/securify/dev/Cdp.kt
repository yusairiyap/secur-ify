package com.zr.securify.dev

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.random.Random

// The Chrome DevTools Protocol, spoken straight to the WebView. With debugging on, WebView
// listens on a socket inside the phone that only this app (and adb) may connect to, and
// answers the same commands desktop Chrome's own tools send. Nothing goes over the network.

/** A two-way line to the browser engine: a local socket in the app, a TCP one in tests. */
interface DevPipe : Closeable {
    val input: InputStream
    val output: OutputStream
}

class CdpException(message: String) : IOException(message)

/** A page the engine can be asked about. */
class CdpTarget(val id: String, val url: String, val path: String)

object CdpHttp {
    /** The open pages, as the engine lists them. */
    fun targets(open: () -> DevPipe): List<CdpTarget> {
        val list = JSONArray(get(open, "/json/list"))
        return (0 until list.length()).mapNotNull { i ->
            val o = list.getJSONObject(i)
            if (o.optString("type") != "page") return@mapNotNull null
            val id = o.optString("id")
            CdpTarget(id, o.optString("url"), "/devtools/page/$id")
        }
    }

    private fun get(open: () -> DevPipe, path: String): String = open().use { pipe ->
        pipe.output.write("GET $path HTTP/1.1\r\nHost: localhost\r\n\r\n".toByteArray())
        pipe.output.flush()
        val input = BufferedInputStream(pipe.input)
        val head = readHead(input)
        if (!head.startsWith("HTTP/1.1 200")) throw CdpException(head.lineSequence().first())
        val length = header(head, "content-length")?.toIntOrNull() ?: throw CdpException("No length in the answer")
        String(readExactly(input, length), Charsets.UTF_8)
    }

    fun header(head: String, name: String): String? = head.lineSequence()
        .firstOrNull { it.substringBefore(':').trim().equals(name, ignoreCase = true) }?.substringAfter(':')?.trim()

    fun readHead(input: InputStream): String {
        val out = ByteArrayOutputStream()
        var ends = 0
        while (ends < 4) {
            val b = input.read()
            if (b < 0 || out.size() > 65536) throw CdpException("The connection closed")
            out.write(b)
            ends = when {
                b == '\r'.code && ends % 2 == 0 -> ends + 1
                b == '\n'.code && ends % 2 == 1 -> ends + 1
                else -> 0
            }
        }
        return out.toString("ISO-8859-1")
    }

    fun readExactly(input: InputStream, n: Int): ByteArray {
        val out = ByteArray(n)
        var at = 0
        while (at < n) {
            val r = input.read(out, at, n - at)
            if (r < 0) throw CdpException("The connection closed")
            at += r
        }
        return out
    }
}

/**
 * One open conversation about one page. Answers and events are handed over through [post]
 * in the order they came, because the element tree only makes sense in that order.
 */
class CdpConnection(
    private val pipe: DevPipe,
    path: String,
    private val post: (() -> Unit) -> Unit,
    private val onEvent: (String, JSONObject) -> Unit,
    private val onClosed: () -> Unit,
) : Closeable {
    private class Waiting(val answer: CompletableDeferred<JSONObject>, val apply: ((JSONObject) -> Unit)?)

    private val input = BufferedInputStream(pipe.input, 64 * 1024)
    private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "devtools-write").apply { isDaemon = true } }
    private val waiting = ConcurrentHashMap<Int, Waiting>()
    private val seq = AtomicInteger()
    private val inbox = ConcurrentLinkedQueue<JSONObject>()
    private val inboxSize = AtomicInteger()
    private val scheduled = AtomicBoolean()
    private val closed = AtomicBoolean()

    val isOpen get() = !closed.get()

    init {
        try {
            val key = java.util.Base64.getEncoder().encodeToString(Random.nextBytes(16))
            pipe.output.write(
                ("GET $path HTTP/1.1\r\nHost: localhost\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n" +
                    "Sec-WebSocket-Key: $key\r\nSec-WebSocket-Version: 13\r\n\r\n").toByteArray(),
            )
            pipe.output.flush()
            val head = CdpHttp.readHead(input)
            if (!head.startsWith("HTTP/1.1 101")) throw CdpException(head.lineSequence().first())
        } catch (e: IOException) {
            writer.shutdown()
            runCatching { pipe.close() }
            throw e
        }
        thread(isDaemon = true, name = "devtools-read") { read() }
    }

    /**
     * Sends a command and waits for its answer. [apply] runs with the answer before any later
     * event is handed over, for answers that later events build on.
     */
    suspend fun call(method: String, params: JSONObject = JSONObject(), timeout: Long = 15_000, apply: ((JSONObject) -> Unit)? = null): JSONObject {
        val id = seq.incrementAndGet()
        val w = Waiting(CompletableDeferred(), apply)
        waiting[id] = w
        if (!isOpen) {
            waiting.remove(id)
            throw CdpException("The tools aren't connected to this page")
        }
        val text = JSONObject().put("id", id).put("method", method).put("params", params).toString()
        write(0x1, text.toByteArray(Charsets.UTF_8))
        try {
            return withTimeoutOrNull(timeout) { w.answer.await() } ?: throw CdpException("The page took too long to answer")
        } finally {
            waiting.remove(id)
        }
    }

    private fun write(opcode: Int, data: ByteArray) {
        runCatching {
            writer.execute {
                try {
                    pipe.output.write(frame(opcode, data, Random.nextBytes(4)))
                    pipe.output.flush()
                } catch (e: IOException) {
                    close()
                }
            }
        }
    }

    private fun read() {
        try {
            val message = ByteArrayOutputStream()
            while (isOpen) {
                val b0 = one()
                val b1 = one()
                var n = (b1 and 0x7F).toLong()
                if (n == 126L) n = (one().toLong() shl 8) or one().toLong()
                else if (n == 127L) { n = 0; repeat(8) { n = (n shl 8) or one().toLong() } }
                if (n < 0 || n > MAX_MESSAGE || message.size() + n > MAX_MESSAGE) throw CdpException("Too much at once")
                val data = CdpHttp.readExactly(input, n.toInt())
                when (b0 and 0x0F) {
                    0x0, 0x1, 0x2 -> {
                        message.write(data)
                        if (b0 and 0x80 != 0) {
                            val text = message.toString("UTF-8")
                            message.reset()
                            runCatching { JSONObject(text) }.getOrNull()?.let { deliver(it) }
                        }
                    }
                    0x8 -> return
                    0x9 -> write(0xA, data)
                }
            }
        } catch (_: IOException) {
        } finally {
            close()
        }
    }

    private fun one(): Int = input.read().also { if (it < 0) throw CdpException("The connection closed") }

    private fun deliver(o: JSONObject) {
        // A page that never stops logging must not fill the memory; answers always get through.
        if (inboxSize.get() > 20_000 && !o.has("id")) return
        inbox.add(o)
        inboxSize.incrementAndGet()
        if (scheduled.compareAndSet(false, true)) post(::drain)
    }

    /** Hands over what came in, a few milliseconds' worth at a time so the screen stays smooth. */
    private fun drain() {
        val until = System.nanoTime() + 6_000_000
        while (true) {
            val o = inbox.poll() ?: break
            inboxSize.decrementAndGet()
            handle(o)
            if (System.nanoTime() > until) return post(::drain)
        }
        scheduled.set(false)
        if (inbox.isNotEmpty() && scheduled.compareAndSet(false, true)) post(::drain)
    }

    private fun handle(o: JSONObject) {
        if (!o.has("id")) {
            if (isOpen) runCatching { onEvent(o.optString("method"), o.optJSONObject("params") ?: JSONObject()) }
            return
        }
        val w = waiting.remove(o.optInt("id")) ?: return
        val error = o.optJSONObject("error")
        if (error != null) {
            w.answer.completeExceptionally(CdpException(error.optString("message", "It didn't work")))
            return
        }
        val result = o.optJSONObject("result") ?: JSONObject()
        runCatching { w.apply?.invoke(result) }
        w.answer.complete(result)
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        runCatching { pipe.close() }
        writer.shutdown()
        waiting.values.forEach { it.answer.completeExceptionally(CdpException("The tools aren't connected to this page")) }
        waiting.clear()
        post(onClosed)
    }

    companion object {
        private const val MAX_MESSAGE = 64L * 1024 * 1024

        /** One whole WebSocket message. Clients must scramble theirs with a [mask]. */
        fun frame(opcode: Int, data: ByteArray, mask: ByteArray): ByteArray {
            val out = ByteArrayOutputStream(data.size + 14)
            out.write(0x80 or opcode)
            when {
                data.size < 126 -> out.write(0x80 or data.size)
                data.size < 65536 -> { out.write(0x80 or 126); out.write(data.size shr 8); out.write(data.size and 0xFF) }
                else -> {
                    out.write(0x80 or 127)
                    for (s in 56 downTo 0 step 8) out.write(((data.size.toLong() shr s) and 0xFF).toInt())
                }
            }
            out.write(mask)
            for (i in data.indices) out.write(data[i].toInt() xor mask[i and 3].toInt())
            return out.toByteArray()
        }
    }
}
