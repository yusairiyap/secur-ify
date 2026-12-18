package com.zr.securify.net

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicLong

/**
 * Blocks requests to known ad, tracker and fingerprinting hosts.
 * A host is blocked when it equals a listed domain or is a subdomain of one.
 * A small list is built in; a bigger hosts-format list can be downloaded.
 */
object Blocklist {
    @Volatile var enabled = true
    private val builtIn: Set<String> = BUILT_IN.trim().split(Regex("\\s+")).toHashSet()
    @Volatile private var extra: Set<String> = emptySet()
    val blockedCount = AtomicLong(0)

    private fun file(context: Context) = File(context.filesDir, "blocklist.txt")

    fun load(context: Context) {
        val f = file(context)
        if (f.exists()) extra = parse(f.readText())
    }

    val extraSize: Int get() = extra.size

    /** Downloads a hosts file or a plain domain list and keeps it for next time. */
    fun update(context: Context, url: String): Int {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15000
        connection.readTimeout = 30000
        val text = try {
            if (connection.responseCode != 200) throw java.io.IOException("HTTP ${connection.responseCode}")
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
        val parsed = parse(text)
        if (parsed.isEmpty()) throw java.io.IOException("No domains found in that list")
        file(context).writeText(parsed.joinToString("\n"))
        extra = parsed
        return parsed.size
    }

    fun clearExtra(context: Context) {
        file(context).delete()
        extra = emptySet()
    }

    fun parse(text: String): Set<String> {
        val out = HashSet<String>()
        for (raw in text.lineSequence()) {
            val line = raw.substringBefore('#').trim()
            if (line.isEmpty()) continue
            val parts = line.split(Regex("\\s+"))
            // "0.0.0.0 host", "127.0.0.1 host" or just "host"; also "||host^" (adblock).
            var host = if (parts.size >= 2) parts[1] else parts[0]
            host = host.removePrefix("||").removeSuffix("^").lowercase()
            if (host.isEmpty() || host == "localhost" || host == "0.0.0.0" ||
                host.startsWith("localhost.") || !host.contains('.') || host.contains('/')
            ) continue
            out.add(host)
        }
        return out
    }

    fun isBlocked(host: String?): Boolean {
        if (!enabled || host.isNullOrEmpty()) return false
        var h = host.lowercase().trimEnd('.')
        while (true) {
            if (h in builtIn || h in extra) return true
            val dot = h.indexOf('.')
            if (dot < 0 || dot == h.length - 1) return false
            h = h.substring(dot + 1)
            if (!h.contains('.')) return false
        }
    }

    private const val BUILT_IN = """
        improving.duckduckgo.com doubleclick.net googlesyndication.com googleadservices.com google-analytics.com
        googletagmanager.com googletagservices.com adservice.google.com pagead2.googlesyndication.com
        ssl.google-analytics.com app-measurement.com firebase-settings.crashlytics.com
        connect.facebook.net an.facebook.com pixel.facebook.com
        amazon-adsystem.com aax.amazon-adsystem.com adnxs.com adnxs-simple.com criteo.com criteo.net
        taboola.com outbrain.com outbrainimg.com scorecardresearch.com quantserve.com quantcount.com
        hotjar.com hotjar.io mixpanel.com api-js.mixpanel.com segment.io cdn.segment.com api.segment.io
        amplitude.com api2.amplitude.com fullstory.com mouseflow.com crazyegg.com luckyorange.com
        clarity.ms bat.bing.com ads.linkedin.com px.ads.linkedin.com snap.licdn.com
        analytics.tiktok.com ads.tiktok.com business-api.tiktok.com tr.snapchat.com sc-static.net
        ads-twitter.com analytics.twitter.com static.ads-twitter.com ads-api.twitter.com
        pubmatic.com rubiconproject.com openx.net casalemedia.com adsrvr.org bidswitch.net
        smartadserver.com moatads.com doubleverify.com adsafeprotected.com teads.tv media.net
        zedo.com chartbeat.com chartbeat.net krxd.net bluekai.com demdex.net omtrdc.net
        everesttech.net rlcdn.com agkn.com mathtag.com tapad.com id5-sync.com liadm.com
        crwdcntrl.net exelator.com adform.net mc.yandex.ru an.yandex.ru appsflyer.com
        adjust.com kochava.com branch.io fpjs.io fpcdn.io openfpcdn.io fingerprint.com
        js.hs-analytics.net track.hubspot.com static.cloudflareinsights.com statcounter.com
        histats.com addthis.com sharethis.com popads.net propellerads.com adcash.com
        exoclick.com trafficjunky.net juicyads.com bam.nr-data.net js-agent.newrelic.com
        yieldmo.com sharethrough.com 3lift.com triplelift.com indexww.com lijit.com sovrn.com
        33across.com gumgum.com undertone.com spotxchange.com spotx.tv springserve.com
        adroll.com advertising.com adtechus.com yahoo-analytics.com analytics.yahoo.com
        sb.scorecardresearch.com cdn.mxpnl.com heapanalytics.com heap.io inspectlet.com
        smartlook.com logrocket.io lr-ingest.io quantummetric.com contentsquare.net
        clicktale.net glassboxdigital.io decibelinsight.net kissmetrics.com woopra.com
        optimizely.com cdn.optimizely.com permutive.com permutive.app onetrust.io
        adsymptotic.com zemanta.com revcontent.com mgid.com yieldlove.com prebid.org
        """
}
