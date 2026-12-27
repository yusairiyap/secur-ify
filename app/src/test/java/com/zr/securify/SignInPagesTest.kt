package com.zr.securify

import com.zr.securify.web.SignInPages
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SignInPagesTest {
    @Test fun `google's sign-in pages are asked for as a phone`() {
        for (h in listOf("accounts.google.com", "Accounts.Google.com", "accounts.google.de", "accounts.google.co.uk", "accounts.google.com.my", "accounts.youtube.com"))
            assertTrue(h, SignInPages.asPhone(h))
    }

    @Test fun `everything else keeps desktop view`() {
        for (h in listOf(null, "", "google.com", "www.google.com", "mail.google.com", "myaccount.google.com", "accounts.google.com.evil.test", "accounts.google.evil", "notaccounts.google.com", "accounts-google.com", "www.youtube.com"))
            assertFalse("$h", SignInPages.asPhone(h))
    }
}
