package com.zr.securify.web

/** What a tab tells sites it is. */
enum class Device {
    /** A computer, like Chrome's own desktop site: Linux. */
    COMPUTER,
    /** An Android tablet. True of a tablet, and most sites give it their computer pages. */
    TABLET,
    PHONE,
}

/**
 * Sites that check for robots, in desktop view. Cloudflare's check ("Verify you are human") doesn't support desktop
 * view on a phone or tablet: a touch screen that says it's a computer fails, and is asked again and again. So once a
 * site is seen to check, it's told what this really is, while the page is still laid out as wide as a computer's.
 * Passing the check counts only for who passed it, so the site has to be told the same from then on, all of it.
 *
 * Kept in memory only. After a restart a site is found out again with its first page.
 */
class SiteChecks(private val tablet: Boolean) {
    private class Seen(var device: Device) { var url = ""; val times = ArrayDeque<Long>() }
    private val sites = HashMap<String, Seen>()

    /** What [site] is told in desktop view. */
    @Synchronized fun device(site: String): Device = sites[site]?.device ?: Device.COMPUTER

    /**
     * [site] checks on the page [url], opened while it was told [told]. A tablet that's asked [TRIES] times on one page
     * in a short while isn't believed either, so then it's a phone, as it is without desktop view.
     */
    @Synchronized fun seen(site: String, url: String, told: Device, now: Long) {
        val s = sites.getOrPut(site) { Seen(if (tablet) Device.TABLET else Device.PHONE) }
        // The page of a tab that hadn't heard yet says nothing about the new answer.
        if (told != Device.TABLET || s.device != Device.TABLET) return
        val page = plain(url.substringBefore('#'))
        if (page != s.url) { s.url = page; s.times.clear() }
        s.times.addLast(now)
        while (now - s.times.first() > SPAN) s.times.removeFirst()
        if (s.times.size >= TRIES) { s.device = Device.PHONE; s.times.clear() }
    }

    @Synchronized fun forget() = sites.clear()

    companion object {
        const val TRIES = 3
        const val SPAN = 180_000L

        /** A whole page that's a check: Cloudflare says so in its answer. */
        fun isCheck(headers: Map<String, String>?): Boolean =
            headers?.any { it.key.equals("cf-mitigated", true) && it.value.equals("challenge", true) } == true

        /** A check inside a page (Turnstile), by what the page loads for it. The quiet script many sites carry on every page (`jsd`) isn't one. */
        fun isCheck(host: String?, path: String?): Boolean =
            host.equals("challenges.cloudflare.com", true) && "/turnstile/" in path.orEmpty()

        private val MARKS = Regex("""__cf_chl_[^&#]*&?""")

        /** [url] without the marks a check adds when it opens the page again. */
        fun plain(url: String): String {
            if ("__cf_chl_" !in url) return url
            val spot = url.indexOf('#').takeIf { it >= 0 } ?: url.length
            return url.substring(0, spot).replace(MARKS, "").trimEnd('&', '?') + url.substring(spot)
        }
    }
}
