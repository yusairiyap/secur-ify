package com.zr.securify

import com.zr.securify.web.Device
import com.zr.securify.web.SiteChecks
import com.zr.securify.web.UserAgents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SiteChecksTest {
    private val page = "https://shop.test/a?x=1"

    @Test fun `a site is a computer's until it checks`() {
        val c = SiteChecks(tablet = true)
        assertEquals(Device.COMPUTER, c.device("shop.test"))
        c.seen("shop.test", page, Device.COMPUTER, 0)
        assertEquals(Device.TABLET, c.device("shop.test"))
        assertEquals(Device.COMPUTER, c.device("other.test"))
        c.forget()
        assertEquals(Device.COMPUTER, c.device("shop.test"))
    }

    @Test fun `a phone says so at once`() {
        val c = SiteChecks(tablet = false)
        c.seen("shop.test", page, Device.COMPUTER, 0)
        assertEquals(Device.PHONE, c.device("shop.test"))
        repeat(5) { c.seen("shop.test", page, Device.PHONE, it * 1000L) }
        assertEquals(Device.PHONE, c.device("shop.test"))
    }

    @Test fun `a tablet that's asked over and over is a phone`() {
        val c = SiteChecks(tablet = true)
        c.seen("shop.test", page, Device.COMPUTER, 0)
        // Other tabs that still go by the old answer don't count.
        repeat(5) { c.seen("shop.test", page, Device.COMPUTER, 10) }
        c.seen("shop.test", page, Device.TABLET, 1000)
        c.seen("shop.test", "$page&__cf_chl_rt_tk=abc-1.2", Device.TABLET, 9000)
        assertEquals(Device.TABLET, c.device("shop.test"))
        c.seen("shop.test", "$page&__cf_chl_tk=def", Device.TABLET, 20_000)
        assertEquals(Device.PHONE, c.device("shop.test"))
    }

    @Test fun `going about a site that checks now and then changes nothing`() {
        val c = SiteChecks(tablet = true)
        c.seen("shop.test", page, Device.COMPUTER, 0)
        for (i in 1..9) c.seen("shop.test", "https://shop.test/p$i", Device.TABLET, i * 1000L)
        for (i in 1..9) c.seen("shop.test", page, Device.TABLET, i * 100_000L)
        assertEquals(Device.TABLET, c.device("shop.test"))
    }

    @Test fun `only real checks count`() {
        assertTrue(SiteChecks.isCheck(mapOf("Server" to "cloudflare", "Cf-Mitigated" to "challenge")))
        assertFalse(SiteChecks.isCheck(mapOf("Server" to "cloudflare")))
        assertFalse(SiteChecks.isCheck(null))
        assertTrue(SiteChecks.isCheck("challenges.cloudflare.com", "/turnstile/v0/api.js"))
        assertTrue(SiteChecks.isCheck("challenges.cloudflare.com", "/cdn-cgi/challenge-platform/h/b/turnstile/f/av0/rch/x"))
        assertFalse(SiteChecks.isCheck("shop.test", "/cdn-cgi/challenge-platform/scripts/jsd/main.js"))
        assertFalse(SiteChecks.isCheck("shop.test", "/turnstile/gates.js"))
        assertFalse(SiteChecks.isCheck(null, null))
    }

    @Test fun `the check's marks go from the address`() {
        assertEquals("https://a.test/", SiteChecks.plain("https://a.test/?__cf_chl_rt_tk=x.y-1"))
        assertEquals("https://a.test/?q=1", SiteChecks.plain("https://a.test/?q=1&__cf_chl_tk=x"))
        assertEquals("https://a.test/?q=1#/shop", SiteChecks.plain("https://a.test/?__cf_chl_f_tk=x&q=1#/shop"))
        assertEquals("https://a.test/#/shop", SiteChecks.plain("https://a.test/#/shop"))
        assertEquals("https://a.test/?", SiteChecks.plain("https://a.test/?"))
    }

    @Test fun `only a phone is called mobile, and only a computer isn't Android`() {
        val (pc, tablet, phone) = listOf(Device.COMPUTER, Device.TABLET, Device.PHONE).map { UserAgents.build("159", it) }
        assertTrue("Linux x86_64" in pc && "Android" !in pc && "Mobile" !in pc)
        assertTrue("Android" in tablet && "Mobile" !in tablet)
        assertTrue("Android" in phone && "Mobile" in phone)
        assertTrue(listOf(pc, tablet, phone).all { "Chrome/159.0.0.0" in it })
    }
}
