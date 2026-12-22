package com.zr.securify

import com.zr.securify.data.WidgetMath
import com.zr.securify.net.DohResolver
import com.zr.securify.net.OfflineException
import com.zr.securify.net.Online
import com.zr.securify.net.Online.Link
import com.zr.securify.net.Online.State
import com.zr.securify.net.PageProblem
import com.zr.securify.net.PageProblem.Kind
import com.zr.securify.net.Router
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineTest {
    @After fun reset() { Online.set(State.ON); Router.resolver = null }

    @Test fun theConnectionIsJudgedByWhatIsUnderAVpn() {
        assertEquals(State.OFF, Online.judge(emptyList(), false))
        assertEquals(State.OFF, Online.judge(emptyList(), true))
        assertEquals(State.LIMITED, Online.judge(listOf(Link(false)), false))
        assertEquals(State.ON, Online.judge(listOf(Link(false), Link(true)), false))
        // Android's own check can be blocked while everything works.
        assertEquals(State.ON, Online.judge(listOf(Link(false)), true))
        // A login page answers for every site, so an answer proves nothing.
        assertEquals(State.LIMITED, Online.judge(listOf(Link(false, signIn = true)), true))
    }

    private fun kind(detail: String, net: State = State.ON, route: Kind? = null, error: Int = -1) =
        PageProblem.of("https://a.test/", error, detail, net, route)?.kind

    @Test fun eachProblemGetsItsOwnPage() {
        assertEquals(Kind.SLOW, kind("net::ERR_TIMED_OUT"))
        assertEquals(Kind.OFFLINE, kind("net::ERR_TIMED_OUT", State.OFF))
        assertEquals(Kind.OFFLINE, kind("net::ERR_TUNNEL_CONNECTION_FAILED", State.LIMITED))
        assertEquals(Kind.NOT_FOUND, kind("net::ERR_TUNNEL_CONNECTION_FAILED", route = Kind.NOT_FOUND))
        assertEquals(Kind.NOT_FOUND, kind("net::ERR_NAME_NOT_RESOLVED"))
        assertEquals(Kind.OFFLINE, kind("net::ERR_INTERNET_DISCONNECTED"))
        assertEquals(Kind.OTHER, kind("net::ERR_CONNECTION_REFUSED"))
        // These have nothing to do with the connection.
        assertEquals(Kind.UNSAFE, kind("net::ERR_CERT_DATE_INVALID", State.OFF))
        assertEquals(Kind.UNSAFE, kind("", error = -11))
        assertEquals(Kind.BLOCKED, kind("net::ERR_TUNNEL_CONNECTION_FAILED", State.OFF, Kind.BLOCKED))
        // What WebView really sends when the proxy can't connect: the number of a failed security check.
        assertEquals(Kind.OFFLINE, kind("net::ERR_TUNNEL_CONNECTION_FAILED", State.OFF, Kind.OFFLINE, -11))
        assertEquals(Kind.OFFLINE, kind("net::ERR_TUNNEL_CONNECTION_FAILED", State.LIMITED, error = -11))
        assertEquals(Kind.SLOW, kind("net::ERR_TUNNEL_CONNECTION_FAILED", route = Kind.SLOW, error = -11))
        assertEquals(Kind.OTHER, kind("net::ERR_TUNNEL_CONNECTION_FAILED", error = -11))
        assertEquals(Kind.OFFLINE, kind("net::ERR_SSL_PROTOCOL_ERROR", State.OFF, error = -11))
        // Stopped by the user, or it became a download.
        assertNull(kind("net::ERR_ABORTED"))
    }

    @Test fun waitsGrowAfterEachFailure() {
        assertEquals(listOf(15L, 15L, 30L, 60L, 120L, 240L, 480L, 480L), (0..7).map { WidgetMath.backOff(15, it) })
    }

    @Test fun offlineFailsAtOnceExceptNearby() {
        Online.set(State.OFF)
        assertThrows(OfflineException::class.java) { Router.open("example.test", 443) }
        assertThrows(OfflineException::class.java) { Router.fetch("https://example.test/", "", null) }
        assertEquals(Kind.OFFLINE, Router.problemWith("example.test"))
        assertNull(Router.problemWith("other.test"))
        java.net.ServerSocket(0).use { s -> Router.open("127.0.0.1", s.localPort).close() }
        assertTrue(Router.nearby("192.168.1.1"))
        assertFalse(Router.nearby("8.8.8.8"))
        assertFalse(Router.nearby("example.com"))
    }

    @Test fun blockedDnsIsOnlySaidWhenTheRestWorks() {
        var said = 0
        // Nothing listens here, so the encrypted DNS server is out of reach.
        val r = DohResolver("https://127.0.0.1:1/dns-query").apply { onUnreachable = { said++ } }
        Router.resolver = r
        r.resolve("localhost")
        r.clear()
        r.resolve("localhost")
        assertEquals("looking up alone proves nothing", 0, said)
        java.net.ServerSocket(0).use { s -> Router.open("localhost", s.localPort).close() }
        assertEquals(1, said)
    }
}
