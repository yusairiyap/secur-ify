package com.zr.securify.browser

import com.zr.securify.core.Diagnostics
import com.zr.securify.web.BrowserHost
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Talks to the native browser ([BrowserHost]) for the Compose screens. */
class NativeBrowser(val host: BrowserHost) {

    /** Runs [method] and waits for its answer. Errors are logged and answered with null. */
    suspend fun call(method: String, args: Any? = null): Any? = suspendCancellableCoroutine { cont ->
        host.call(method, args, object : BrowserHost.Result {
            override fun success(value: Any?) {
                if (cont.isActive) cont.resume(value)
            }

            override fun error(code: String, message: String?, details: Any?) {
                Diagnostics.warning("native", "$method: ${message ?: code}")
                if (cont.isActive) cont.resume(null)
            }

            override fun notImplemented() {
                if (cont.isActive) cont.resume(null)
            }
        })
    }

    /** Runs [method] without waiting for an answer. */
    fun send(method: String, args: Any? = null) {
        host.call(method, args, object : BrowserHost.Result {
            override fun success(value: Any?) {}
            override fun error(code: String, message: String?, details: Any?) {
                Diagnostics.warning("native", "$method: ${message ?: code}")
            }
            override fun notImplemented() {}
        })
    }

    fun tab(method: String, id: String, args: Map<String, Any?> = emptyMap()) = send(method, mapOf("id" to id) + args)
}
