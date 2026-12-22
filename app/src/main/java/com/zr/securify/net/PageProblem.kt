package com.zr.securify.net

/** Why a page couldn't be opened, for the app's own error page. */
data class PageProblem(val kind: Kind, val url: String, val code: String = "") {
    /** [passing]: the connection may be to blame, so it's worth another try when that changes. */
    enum class Kind(val passing: Boolean) {
        OFFLINE(true), SLOW(true), NOT_FOUND(true), OTHER(true), TOR(false), BLOCKED(false), UNSAFE(false)
    }

    companion object {
        /** How many times a page tries again by itself after the connection is back. */
        const val TRIES = 4

        /**
         * Works out what went wrong from WebView's [error] number and [detail] ("net::ERR_…"), the
         * connection, and what the app's own proxy ran into ([route]), which WebView can't tell.
         * Null when nothing did: the page was only stopped.
         */
        fun of(url: String, error: Int, detail: String, net: Online.State, route: Kind?): PageProblem? {
            val code = Regex("ERR_[A-Z0-9_]+").find(detail)?.value.orEmpty()
            if (code == "ERR_ABORTED") return null
            // WebView's numbers are rough: a proxy that can't connect gets the same one as a failed
            // security check (-11). So the number only counts when there's no name.
            val number = if (code.isEmpty()) error else 0
            val kind = when {
                route == Kind.BLOCKED || code.startsWith("ERR_BLOCKED_BY") -> Kind.BLOCKED
                code.startsWith("ERR_CERT") || code.startsWith("ERR_SSL_PINNED") || number == -11 -> Kind.UNSAFE
                net != Online.State.ON -> Kind.OFFLINE
                route != null -> route
                code == "ERR_INTERNET_DISCONNECTED" || code == "ERR_NETWORK_CHANGED" -> Kind.OFFLINE
                code == "ERR_NAME_NOT_RESOLVED" || number == -2 -> Kind.NOT_FOUND
                code == "ERR_TIMED_OUT" || code == "ERR_CONNECTION_TIMED_OUT" || number == -8 -> Kind.SLOW
                else -> Kind.OTHER
            }
            return PageProblem(kind, url, code)
        }
    }
}
