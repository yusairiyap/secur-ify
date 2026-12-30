package com.zr.securify

import com.zr.securify.core.OtherApps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OtherAppsTest {
    private val store = listOf("com.android.vending")

    @Test fun aPageOfTheAppsOwnIsLeftOver() {
        assertTrue(OtherApps.leftOver("google.com", false, true, 600_000, "market", store))
        assertTrue(OtherApps.leftOver("lazada.com.my", false, true, 600_000, "lazada", listOf("com.lazada.android")))
        assertTrue(OtherApps.leftOver("shopee.com.my", false, true, 600_000, "https", listOf("com.shopee.my")))
    }

    @Test fun aPageBeingReadStays() {
        assertFalse(OtherApps.leftOver("news.test", false, true, 5_000, "whatsapp", listOf("com.whatsapp")))
        assertFalse(OtherApps.leftOver("news.test", false, true, 5_000, "market", store))
        // An ad that sets off by itself long after.
        assertFalse(OtherApps.leftOver("news.test", false, false, 60_000, "market", store))
        assertFalse(OtherApps.leftOver("news.test", false, false, 1_000, "tel", emptyList()))
        // Names too short to go by.
        assertFalse(OtherApps.leftOver("x.com", false, true, 1_000, "fox", listOf("com.fox")))
    }

    @Test fun aTabOnItsWayIsLeftOver() {
        assertTrue(OtherApps.leftOver("", true, false, 600_000, "tel", emptyList()))
        assertTrue(OtherApps.leftOver("go.test", false, false, 2_000, "whatsapp", listOf("com.whatsapp")))
    }

    @Test fun names() {
        assertEquals("Talk or Words", OtherApps.listed(listOf("Talk", "Words", "Talk")))
        assertEquals("A, B or another app", OtherApps.listed(listOf("A", "B", "C", "D")))
        assertEquals("Play Store", OtherApps.usualName("https", "com.android.vending"))
        assertEquals("your mail app", OtherApps.usualName("mailto", null))
        assertNull(OtherApps.usualName("odd", null))
    }
}
