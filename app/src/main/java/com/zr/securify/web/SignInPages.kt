package com.zr.securify.web

/**
 * Google's sign-in refuses a phone that says it's a computer ("This browser or app may not be secure"),
 * so its pages are asked for as a phone even in desktop view.
 */
object SignInPages {
    private val HOSTS = Regex("""accounts\.(google\.(com|[a-z]{2}|com?\.[a-z]{2})|youtube\.com)""")

    fun asPhone(host: String?): Boolean = host != null && HOSTS.matches(host.lowercase())
}
