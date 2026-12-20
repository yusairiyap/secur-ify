package com.zr.securify.web

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import com.zr.securify.net.LocalProxy
import org.json.JSONObject
import org.w3c.dom.Element
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.URL
import java.nio.ByteBuffer
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.Future
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.ceil

/**
 * Finds the files behind a video on a page and saves the one picked.
 *
 * How browsers that save videos do it, and how this does too: the address in
 * the <video> tag (and its <source> tags) when it's a plain file, plus the
 * stream lists the page's player loaded, caught as the tab fetched them: HLS
 * (.m3u8) lists each quality with its size and bit rate, DASH (.mpd) lists
 * each picture and sound track. A stream is saved part by part and joined
 * into one MP4 (or WebM) file with Android's own muxer, without re-encoding.
 *
 * Videos protected with DRM (Widevine and the like, seen as encrypted media
 * on the page or keys in the stream list), encrypted streams, live streams
 * and YouTube's signed links are not saved: this never works around a site's
 * protection.
 */
class VideoGrab(
    private val dl: Downloads,
    private val ua: String?,
    private val cookieFor: (String) -> String?,
    private val proxyKey: String,
) {
    /** A video the site protects, or one that can't be saved for a reason worth telling. */
    class Refused(message: String) : Exception(message)

    /** One quality you can pick. */
    data class Choice(
        /** "file" (one plain file), "hls" or "dash". */
        val kind: String,
        /** The file, the HLS quality's own list, or the DASH manifest. */
        val url: String,
        val label: String,
        val detail: String,
        val height: Int = 0,
        val bandwidth: Long = 0,
        val size: Long = 0,
        /** HLS: the separate sound track's list, when the picture has none. */
        val audio: String? = null,
        /** DASH: the picture and sound tracks' ids. */
        val videoRep: String? = null,
        val audioRep: String? = null,
        val ext: String = "mp4",
        val referer: String? = null,
    ) {
        val webm get() = ext == "webm"

        fun toMap(): Map<String, Any?> = mapOf(
            "kind" to kind, "url" to url, "label" to label, "detail" to detail, "height" to height,
            "bandwidth" to bandwidth, "size" to size, "audio" to audio, "videoRep" to videoRep,
            "audioRep" to audioRep, "ext" to ext, "referer" to referer,
        )

        companion object {
            fun fromMap(m: Map<*, *>) = Choice(
                kind = m["kind"] as? String ?: "file",
                url = m["url"] as? String ?: "",
                label = m["label"] as? String ?: "",
                detail = m["detail"] as? String ?: "",
                height = (m["height"] as? Number)?.toInt() ?: 0,
                bandwidth = (m["bandwidth"] as? Number)?.toLong() ?: 0,
                size = (m["size"] as? Number)?.toLong() ?: 0,
                audio = m["audio"] as? String,
                videoRep = m["videoRep"] as? String,
                audioRep = m["audioRep"] as? String,
                ext = m["ext"] as? String ?: "mp4",
                referer = m["referer"] as? String,
            )
        }
    }

    private class Part(val url: String, val range: String? = null)

    // ---- Finding the qualities --------------------------------------------------------

    /**
     * The qualities for the video described by [info] (from the page script),
     * using the media addresses the tab loaded ([sniffed], newest first).
     */
    fun options(info: String, sniffed: List<String>, page: String): Map<String, Any?> {
        val o = JSONObject(info)
        val frame = o.optString("page").ifBlank { page }
        val title = o.optString("title").ifBlank { "video" }
        val sources = ArrayList<String>()
        o.optJSONArray("sources")?.let { a -> for (i in 0 until a.length()) a.optString(i).takeIf { it.startsWith("http") }?.let { sources.add(it) } }

        if (isYouTube(page) || isYouTube(frame) || sources.any { isYouTube(it) }) {
            return refused("YouTube protects its videos with signed links that keep changing, so secur-ify doesn't save them. You can still watch them here.")
        }
        if (o.optBoolean("prot")) {
            return refused("This video uses DRM copy protection, so it can't be saved.")
        }

        val candidates = LinkedHashSet<String>()
        candidates.addAll(sources)
        // Stream lists the player loaded come before loose files, newest first.
        sniffed.filter { kindOf(it) != "file" }.forEach { candidates.add(it) }
        sniffed.filter { kindOf(it) == "file" }.forEach { candidates.add(it) }
        val list = candidates.filter { !isYouTube(it) }.take(10)

        val choices = ArrayList<Choice>()
        var refusedWhy: String? = null
        val elementHeight = o.optInt("h", 0)
        for (c in list) {
            try {
                when (kindOf(c)) {
                    "hls" -> choices += hls(c, frame, elementHeight)
                    "dash" -> choices += dash(c, frame)
                    else -> file(c, frame, if (c in sources) elementHeight else 0)?.let { choices += it }
                }
            } catch (e: Refused) {
                if (refusedWhy == null) refusedWhy = e.message
            } catch (_: Exception) {
            }
            if (choices.size >= 16) break
        }
        val unique = choices.distinctBy { listOf(it.kind, it.url, it.videoRep, it.audio) }
            .sortedWith(compareByDescending<Choice> { it.height }.thenByDescending { it.bandwidth }.thenByDescending { it.size })
        if (unique.isEmpty()) {
            return refused(
                refusedWhy ?: "secur-ify couldn't find this video's file yet. Play it for a few seconds, then try again.",
                protected = refusedWhy != null,
            )
        }
        return mapOf("title" to title, "choices" to unique.map { it.toMap() })
    }

    private fun refused(text: String, protected: Boolean = true) = mapOf("error" to text, "protected" to protected)

    private fun isYouTube(url: String): Boolean {
        val h = runCatching { URL(url).host.lowercase() }.getOrDefault("")
        return listOf("youtube.com", "youtu.be", "youtube-nocookie.com", "googlevideo.com").any { h == it || h.endsWith(".$it") }
    }

    private fun kindOf(url: String): String {
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        return when {
            path.endsWith(".m3u8") || path.endsWith(".m3u") -> "hls"
            path.endsWith(".mpd") -> "dash"
            url.contains("format=m3u8", true) || url.contains(".m3u8?", true) -> "hls"
            else -> "file"
        }
    }

    private fun text(url: String, referer: String?): String {
        val conn = dl.open(url, ua, cookieFor(url), referer, proxyKey)
        return try {
            conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > 12 * 1024 * 1024) throw java.io.IOException("list too big")
                }
                out.toString("UTF-8")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun bytes(part: Part, referer: String?): ByteArray {
        var last: Exception? = null
        repeat(4) { attempt ->
            try {
                val conn = dl.open(part.url, ua, cookieFor(part.url), referer, proxyKey, part.range)
                try {
                    return conn.inputStream.use { it.readBytes() }
                } finally {
                    conn.disconnect()
                }
            } catch (e: Exception) {
                last = e
                Thread.sleep(600L * (attempt + 1))
            }
        }
        throw last ?: java.io.IOException("part failed")
    }

    /** A plain video file: its size and type, from the first byte. */
    private fun file(url: String, referer: String, height: Int): Choice? {
        val conn = dl.open(url, ua, cookieFor(url), referer, proxyKey, "bytes=0-0")
        val type = conn.contentType?.substringBefore(';')?.trim()?.lowercase() ?: ""
        val total = conn.getHeaderField("Content-Range")?.substringAfterLast('/')?.toLongOrNull()
            ?: conn.contentLengthLong.takeIf { conn.responseCode == 200 } ?: 0L
        conn.disconnect()
        if (type.startsWith("text/") || type.contains("json") || type.contains("xml") || type.startsWith("image/")) return null
        if (type.contains("mpegurl")) return null
        val ext = when {
            type.contains("webm") || url.substringBefore('?').endsWith(".webm", true) -> "webm"
            type.contains("quicktime") || url.substringBefore('?').endsWith(".mov", true) -> "mov"
            type.contains("matroska") || url.substringBefore('?').endsWith(".mkv", true) -> "mkv"
            else -> "mp4"
        }
        val label = if (height > 0) "${height}p" else "Original"
        val detail = listOfNotNull(ext.uppercase() + " file", total.takeIf { it > 0 }?.let { sizeText(it) }).joinToString(" · ")
        return Choice("file", url, label, detail, height, 0, total, ext = ext, referer = referer)
    }

    // ---- HLS ----------------------------------------------------------------------------

    private fun attrs(line: String): Map<String, String> {
        val out = HashMap<String, String>()
        val body = line.substringAfter(':')
        Regex("([A-Z0-9-]+)=(\"[^\"]*\"|[^,]*)").findAll(body).forEach { m ->
            out[m.groupValues[1]] = m.groupValues[2].trim('"')
        }
        return out
    }

    private fun checkMediaList(body: String) {
        for (line in body.lineSequence()) {
            if (line.startsWith("#EXT-X-KEY") || line.startsWith("#EXT-X-SESSION-KEY")) {
                val method = attrs(line)["METHOD"] ?: "NONE"
                if (method != "NONE") {
                    throw Refused(
                        if (method.startsWith("SAMPLE-AES")) "This video uses DRM copy protection, so it can't be saved."
                        else "This video stream is encrypted, so secur-ify doesn't save it.",
                    )
                }
            }
        }
        if (!body.contains("#EXT-X-ENDLIST")) throw Refused("This is a live stream. Only finished videos can be saved.")
    }

    private fun hls(url: String, referer: String, elementHeight: Int): List<Choice> {
        val body = text(url, referer)
        if (!body.trimStart().startsWith("#EXTM3U")) throw java.io.IOException("not a stream list")
        val base = URL(url)
        if (!body.contains("#EXT-X-STREAM-INF")) {
            checkMediaList(body)
            val parts = body.lineSequence().count { it.isNotBlank() && !it.startsWith("#") }
            val seconds = body.lineSequence().filter { it.startsWith("#EXTINF:") }
                .sumOf { it.substringAfter(':').substringBefore(',').toDoubleOrNull() ?: 0.0 }
            val label = if (elementHeight > 0) "${elementHeight}p" else "Original"
            return listOf(Choice("hls", url, label, "Stream · $parts parts · ${timeText(seconds)}", elementHeight, referer = referer))
        }
        for (line in body.lineSequence()) {
            if (line.startsWith("#EXT-X-SESSION-KEY")) {
                val method = attrs(line)["METHOD"] ?: "NONE"
                if (method != "NONE") throw Refused("This video uses DRM copy protection, so it can't be saved.")
            }
        }
        val audioGroups = HashMap<String, String>()
        val lines = body.lines()
        for (line in lines) {
            if (line.startsWith("#EXT-X-MEDIA:")) {
                val a = attrs(line)
                if (a["TYPE"] == "AUDIO" && a["URI"] != null) {
                    val g = a["GROUP-ID"] ?: continue
                    if (g !in audioGroups || a["DEFAULT"] == "YES") audioGroups[g] = URL(base, a["URI"]).toString()
                }
            }
        }
        class Variant(val url: String, val bandwidth: Long, val height: Int, val audio: String?)
        val variants = ArrayList<Variant>()
        for (i in lines.indices) {
            val line = lines[i]
            if (!line.startsWith("#EXT-X-STREAM-INF")) continue
            val a = attrs(line)
            val uri = lines.drop(i + 1).firstOrNull { it.isNotBlank() && !it.startsWith("#") } ?: continue
            val h = a["RESOLUTION"]?.substringAfter('x')?.toIntOrNull() ?: 0
            val bw = (a["AVERAGE-BANDWIDTH"] ?: a["BANDWIDTH"])?.toLongOrNull() ?: 0
            variants += Variant(URL(base, uri.trim()).toString(), bw, h, a["AUDIO"]?.let { audioGroups[it] })
        }
        if (variants.isEmpty()) return emptyList()
        // One look at the best quality's own list says whether it's encrypted or live.
        val best = variants.maxByOrNull { it.height * 100_000_000L + it.bandwidth }!!
        checkMediaList(text(best.url, referer))
        return variants.distinctBy { it.url }.map { v ->
            val label = if (v.height > 0) "${v.height}p" else if (v.bandwidth > 0) "${v.bandwidth / 1000} kbps" else "Original"
            Choice("hls", v.url, label, "Stream · ${rateText(v.bandwidth)}", v.height, v.bandwidth, audio = v.audio, referer = referer)
        }
    }

    /** The init part (if any) and every part of one HLS quality, in order. */
    private fun hlsParts(url: String, referer: String?): Pair<Part?, List<Part>> {
        val body = text(url, referer)
        checkMediaList(body)
        val base = URL(url)
        var init: Part? = null
        val parts = ArrayList<Part>()
        var pendingRange: String? = null
        var nextOffset = 0L
        var lastUri: String? = null
        for (raw in body.lineSequence()) {
            val line = raw.trim()
            when {
                line.startsWith("#EXT-X-MAP:") -> {
                    val a = attrs(line)
                    val u = a["URI"] ?: continue
                    val r = a["BYTERANGE"]?.let { br ->
                        val len = br.substringBefore('@').toLong()
                        val off = br.substringAfter('@', "0").toLong()
                        "bytes=$off-${off + len - 1}"
                    }
                    if (init == null) init = Part(URL(base, u).toString(), r)
                }
                line.startsWith("#EXT-X-BYTERANGE:") -> {
                    val v = line.substringAfter(':')
                    val len = v.substringBefore('@').toLong()
                    val off = if ('@' in v) v.substringAfter('@').toLong() else nextOffset
                    pendingRange = "bytes=$off-${off + len - 1}"
                    nextOffset = off + len
                }
                line.isNotEmpty() && !line.startsWith("#") -> {
                    val u = URL(base, line).toString()
                    if (pendingRange == null && u != lastUri) nextOffset = 0
                    parts += Part(u, pendingRange)
                    pendingRange = null
                    lastUri = u
                }
            }
        }
        return init to parts
    }

    // ---- DASH ---------------------------------------------------------------------------

    private fun Element.kids(name: String): List<Element> {
        val out = ArrayList<Element>()
        val nodes = childNodes
        for (i in 0 until nodes.length) {
            val n = nodes.item(i)
            if (n is Element && n.tagName.substringAfter(':') == name) out += n
        }
        return out
    }

    private fun Element.kid(name: String) = kids(name).firstOrNull()
    private fun Element.attr(name: String): String? = getAttribute(name).takeIf { it.isNotEmpty() }

    private fun hasProtection(e: Element): Boolean {
        val all = e.getElementsByTagName("*")
        for (i in 0 until all.length) {
            val n = all.item(i) as? Element ?: continue
            if (n.tagName.substringAfter(':') == "ContentProtection") return true
        }
        return false
    }

    private fun seconds(iso: String?): Double {
        if (iso.isNullOrBlank()) return 0.0
        val m = Regex("P(?:(\\d+)D)?T?(?:(\\d+)H)?(?:(\\d+)M)?(?:([\\d.]+)S)?").find(iso) ?: return 0.0
        val (d, h, mi, s) = m.destructured
        return (d.toDoubleOrNull() ?: 0.0) * 86400 + (h.toDoubleOrNull() ?: 0.0) * 3600 + (mi.toDoubleOrNull() ?: 0.0) * 60 + (s.toDoubleOrNull() ?: 0.0)
    }

    private class Track(
        val id: String, val video: Boolean, val bandwidth: Long, val height: Int, val mime: String,
        val rep: Element, val set: Element, val period: Element,
    )

    private class Manifest(val root: Element, val url: String, val duration: Double, val tracks: List<Track>)

    private fun readManifest(url: String, referer: String?): Manifest {
        val body = text(url, referer)
        val f = DocumentBuilderFactory.newInstance()
        f.isNamespaceAware = false
        val root = f.newDocumentBuilder().parse(body.byteInputStream()).documentElement
        if (hasProtection(root)) throw Refused("This video uses DRM copy protection, so it can't be saved.")
        if (root.attr("type") == "dynamic") throw Refused("This is a live stream. Only finished videos can be saved.")
        val period = root.kid("Period") ?: throw java.io.IOException("no period")
        val duration = seconds(root.attr("mediaPresentationDuration")).takeIf { it > 0 } ?: seconds(period.attr("duration"))
        val tracks = ArrayList<Track>()
        for (set in period.kids("AdaptationSet")) {
            for (rep in set.kids("Representation")) {
                val mime = rep.attr("mimeType") ?: set.attr("mimeType") ?: ""
                val type = set.attr("contentType") ?: mime.substringBefore('/')
                val video = type == "video" || (rep.attr("height") ?: set.attr("height")) != null && type != "audio"
                val audio = type == "audio"
                if (!video && !audio) continue
                tracks += Track(
                    rep.attr("id") ?: "", video,
                    rep.attr("bandwidth")?.toLongOrNull() ?: 0,
                    (rep.attr("height") ?: set.attr("height"))?.toIntOrNull() ?: 0,
                    mime, rep, set, period,
                )
            }
        }
        return Manifest(root, url, duration, tracks)
    }

    private fun dash(url: String, referer: String): List<Choice> {
        val m = readManifest(url, referer)
        val videos = m.tracks.filter { it.video }
        if (videos.isEmpty()) return emptyList()
        val audios = m.tracks.filter { !it.video }
        return videos.distinctBy { it.id }.map { v ->
            val webm = v.mime.contains("webm")
            val audio = audios.filter { it.mime.contains("webm") == webm }.maxByOrNull { it.bandwidth }
                ?: audios.maxByOrNull { it.bandwidth }
            val total = ((v.bandwidth + (audio?.bandwidth ?: 0)) * m.duration / 8).toLong()
            val label = if (v.height > 0) "${v.height}p" else "${v.bandwidth / 1000} kbps"
            val detail = listOfNotNull("Stream", rateText(v.bandwidth), total.takeIf { it > 0 }?.let { "about ${sizeText(it)}" }).joinToString(" · ")
            Choice(
                "dash", url, label, detail, v.height, v.bandwidth, total,
                videoRep = v.id, audioRep = audio?.id,
                ext = if (webm && (audio == null || audio.mime.contains("webm"))) "webm" else "mp4",
                referer = referer,
            )
        }
    }

    /** Every part of one DASH track, in order, with its init part first. */
    private fun dashParts(m: Manifest, t: Track): List<Part> {
        var base = URL(m.url)
        for (e in listOf(m.root, t.period, t.set, t.rep)) e.kid("BaseURL")?.textContent?.trim()?.takeIf { it.isNotEmpty() }?.let { base = URL(base, it) }
        val tpl = t.rep.kid("SegmentTemplate") ?: t.set.kid("SegmentTemplate")
        val setTpl = t.set.kid("SegmentTemplate")
        fun ta(name: String): String? = tpl?.attr(name) ?: setTpl?.attr(name)
        fun fill(s: String, number: Long?, time: Long?): String {
            var out = s.replace("$$", "\u0000")
            out = out.replace("\$RepresentationID\$", t.id).replace("\$Bandwidth\$", t.bandwidth.toString())
            out = Regex("\\$(Number|Time)(%0(\\d+)d)?\\$").replace(out) { mr ->
                val v = if (mr.groupValues[1] == "Number") number else time
                val width = mr.groupValues[3].toIntOrNull() ?: 0
                (v ?: 0).toString().padStart(width, '0')
            }
            return out.replace("\u0000", "$")
        }
        val parts = ArrayList<Part>()
        if (tpl != null) {
            ta("initialization")?.let { parts += Part(URL(base, fill(it, null, null)).toString()) }
            val media = ta("media") ?: throw java.io.IOException("no media template")
            val timescale = ta("timescale")?.toLongOrNull() ?: 1L
            val start = ta("startNumber")?.toLongOrNull() ?: 1L
            val timeline = (tpl.kid("SegmentTimeline") ?: setTpl?.kid("SegmentTimeline"))?.kids("S")
            if (timeline != null && timeline.isNotEmpty()) {
                var time = 0L
                var number = start
                val end = (m.duration * timescale).toLong()
                for ((i, sEl) in timeline.withIndex()) {
                    sEl.attr("t")?.toLongOrNull()?.let { time = it }
                    val d = sEl.attr("d")?.toLongOrNull() ?: continue
                    var r = sEl.attr("r")?.toLongOrNull() ?: 0L
                    if (r < 0) {
                        val until = timeline.getOrNull(i + 1)?.attr("t")?.toLongOrNull() ?: end
                        r = ((until - time + d - 1) / d - 1).coerceAtLeast(0)
                    }
                    for (k in 0..r) {
                        parts += Part(URL(base, fill(media, number, time)).toString())
                        time += d
                        number++
                    }
                }
            } else {
                val d = ta("duration")?.toLongOrNull() ?: throw java.io.IOException("no part length")
                val count = ceil(m.duration * timescale / d).toLong().coerceIn(1, 100_000)
                for (k in 0 until count) parts += Part(URL(base, fill(media, start + k, k * d)).toString())
            }
            return parts
        }
        val list = t.rep.kid("SegmentList") ?: t.set.kid("SegmentList")
        if (list != null) {
            list.kid("Initialization")?.let { i ->
                val src = i.attr("sourceURL")
                parts += Part(if (src != null) URL(base, src).toString() else base.toString(), i.attr("range")?.let { "bytes=$it" })
            }
            for (su in list.kids("SegmentURL")) {
                val src = su.attr("media")
                parts += Part(if (src != null) URL(base, src).toString() else base.toString(), su.attr("mediaRange")?.let { "bytes=$it" })
            }
            return parts
        }
        // One file for the whole track.
        return listOf(Part(base.toString()))
    }

    // ---- Saving -------------------------------------------------------------------------

    /**
     * Saves [choice] into [out]: fetches every part (a few at once, written in
     * order), then joins picture and sound into one file. Calls [stop] often so
     * a cancel takes effect, and [progress] with the bytes so far and a guess
     * at the total.
     */
    fun download(choice: Choice, out: File, dir: File, stop: () -> Unit, progress: (Long, Long) -> Unit) {
        val referer = choice.referer
        val (videoParts, audioParts) = when (choice.kind) {
            "hls" -> {
                val (init, parts) = hlsParts(choice.url, referer)
                val v = listOfNotNull(init) + parts
                val a = choice.audio?.let { au -> hlsParts(au, referer).let { (i, p) -> listOfNotNull(i) + p } }
                v to a
            }
            "dash" -> {
                val m = readManifest(choice.url, referer)
                val v = m.tracks.firstOrNull { it.video && it.id == choice.videoRep } ?: throw java.io.IOException("track gone")
                val a = choice.audioRep?.let { id -> m.tracks.firstOrNull { !it.video && it.id == id } }
                dashParts(m, v) to a?.let { dashParts(m, it) }
            }
            else -> throw java.io.IOException("not a stream")
        }
        val tag = System.nanoTime().toString(36)
        val vFile = File(dir, ".v-$tag.part")
        val aFile = audioParts?.let { File(dir, ".a-$tag.part") }
        val count = videoParts.size + (audioParts?.size ?: 0)
        var doneParts = 0
        var got = 0L
        try {
            fun fetchAll(parts: List<Part>, into: File) {
                val pool = Executors.newFixedThreadPool(4)
                try {
                    FileOutputStream(into).use { fos ->
                        val window = ArrayDeque<Future<ByteArray>>()
                        var next = 0
                        while (next < parts.size || window.isNotEmpty()) {
                            while (window.size < 6 && next < parts.size) {
                                val p = parts[next++]
                                window.addLast(pool.submit(Callable {
                                    LocalProxy.loginName.set(proxyKey)
                                    try { bytes(p, referer) } finally { LocalProxy.loginName.remove() }
                                }))
                            }
                            stop()
                            val data = window.removeFirst().get()
                            fos.write(data)
                            got += data.size
                            doneParts++
                            progress(got, if (doneParts >= 3) got * count / doneParts else 0L)
                        }
                    }
                } finally {
                    pool.shutdownNow()
                }
            }
            fetchAll(videoParts, vFile)
            if (aFile != null && audioParts != null) fetchAll(audioParts, aFile)
            stop()
            out.delete()
            val joined = runCatching { mux(vFile, aFile, out, choice.webm) }.getOrElse {
                com.zr.securify.Diag.error("video", "Joining the video's parts failed", it as? Exception ?: Exception(it))
                false
            }
            if (!joined) {
                if (aFile != null) throw java.io.IOException("Couldn't join picture and sound")
                // A single stream plays as it is (MPEG-TS or fragmented MP4).
                out.delete()
                if (!vFile.renameTo(out)) vFile.copyTo(out, overwrite = true)
            }
        } finally {
            vFile.delete()
            aFile?.delete()
        }
    }

    /** Puts the picture track (and the sound, from either file) into one file, without re-encoding. */
    private fun mux(video: File, audio: File?, out: File, webm: Boolean): Boolean {
        val sources = ArrayList<MediaExtractor>()
        val muxer = MediaMuxer(out.path, if (webm) MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM else MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var started = false
        try {
            // extractor -> (its track -> muxer track)
            val maps = ArrayList<Pair<MediaExtractor, Map<Int, Int>>>()
            var maxInput = 1 shl 20
            fun take(file: File, wantVideo: Boolean, wantAudio: Boolean) {
                val ex = MediaExtractor()
                ex.setDataSource(file.path)
                sources += ex
                val map = HashMap<Int, Int>()
                var tookVideo = false
                var tookAudio = false
                for (i in 0 until ex.trackCount) {
                    val f = ex.getTrackFormat(i)
                    val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                    val isVideo = mime.startsWith("video/")
                    val isAudio = mime.startsWith("audio/")
                    if ((isVideo && wantVideo && !tookVideo) || (isAudio && wantAudio && !tookAudio)) {
                        ex.selectTrack(i)
                        map[i] = muxer.addTrack(f)
                        if (f.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) maxInput = maxOf(maxInput, f.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                        if (isVideo) tookVideo = true else tookAudio = true
                    }
                }
                if (map.isNotEmpty()) maps += ex to map
            }
            take(video, wantVideo = true, wantAudio = audio == null)
            if (audio != null) take(audio, wantVideo = false, wantAudio = true)
            if (maps.none { (_, m) -> m.isNotEmpty() }) return false
            // Every track starts from the earliest moment, so picture and sound stay together.
            val base = maps.minOf { (ex, _) -> ex.sampleTime.coerceAtLeast(0) }
            muxer.start()
            started = true
            val buf = ByteBuffer.allocateDirect(maxOf(maxInput, 4 shl 20))
            val info = MediaCodec.BufferInfo()
            for ((ex, map) in maps) {
                while (true) {
                    buf.clear()
                    val size = ex.readSampleData(buf, 0)
                    if (size < 0) break
                    val track = map[ex.sampleTrackIndex]
                    if (track != null) {
                        val flags = if (ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                        info.set(0, size, (ex.sampleTime - base).coerceAtLeast(0), flags)
                        muxer.writeSampleData(track, buf, info)
                    }
                    if (!ex.advance()) break
                }
            }
            muxer.stop()
            return true
        } catch (e: Exception) {
            com.zr.securify.Diag.error("video", "Muxing failed", e)
            return false
        } finally {
            sources.forEach { runCatching { it.release() } }
            runCatching { if (started) muxer.release() else muxer.release() }
        }
    }

    companion object {
        fun sizeText(bytes: Long): String = when {
            bytes >= 1L shl 30 -> "%.1f GB".format(bytes / (1L shl 30).toDouble())
            bytes >= 1L shl 20 -> "%.0f MB".format(bytes / (1L shl 20).toDouble())
            else -> "%.0f KB".format(bytes / 1024.0)
        }

        fun rateText(bps: Long): String = when {
            bps <= 0 -> "unknown bit rate"
            bps >= 1_000_000 -> "%.1f Mbps".format(bps / 1_000_000.0)
            else -> "${bps / 1000} kbps"
        }

        fun timeText(sec: Double): String {
            val s = sec.toLong()
            return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
        }
    }
}
