package com.zr.securify

import com.zr.securify.net.DohResolver
import com.zr.securify.net.Router
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class RouterTest {
    @After fun reset() {
        Router.mode = Router.Mode.DIRECT
        Router.secureMode = Router.Mode.TOR
        Router.canTellTabs = true
        Router.resolver = null
        Router.secureResolver = null
    }

    @Test fun eachKindOfTabUsesItsOwnDns() {
        val normal = DohResolver("https://one.example/dns-query")
        val secure = DohResolver("https://two.example/dns-query")
        Router.mode = Router.Mode.DIRECT
        Router.secureMode = Router.Mode.DIRECT
        Router.resolver = normal
        Router.secureResolver = secure
        assertSame(normal, Router.resolverFor("tab1"))
        assertSame(normal, Router.resolverFor(null))
        assertSame(secure, Router.resolverFor("sec_1"))
        // Tabs have to name themselves, or a secure tab would get the normal one's DNS.
        assertTrue(Router.wantsTabLogin)

        Router.secureResolver = normal
        assertFalse(Router.wantsTabLogin)

        Router.secureResolver = secure
        Router.canTellTabs = false
        assertSame(normal, Router.resolverFor("sec_1"))
        assertFalse(Router.wantsTabLogin)
    }
}
