package com.zr.securify.ext

import android.annotation.SuppressLint
import android.os.Message
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.HttpAuthHandler
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.webkit.ProfileStore
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.zr.securify.net.Blocklist
import com.zr.securify.web.Features
import com.zr.securify.web.TabHolder
import com.zr.securify.web.UserAgents
import java.io.ByteArrayInputStream

/** One of an extension's own pages: its popup, its options, or the hidden one it runs in the background. */
@SuppressLint("SetJavaScriptEnabled")
class ExtPage(private val host: ExtHost, val ext: Ext, val path: String, val background: Boolean = false) {
    /** How big the page says it is, in dp. Zero until it says. */
    var width by mutableStateOf(0)
    var height by mutableStateOf(0)
    var onClose: (() -> Unit)? = null
    var closed = false
        private set

    val view: WebView = WebView(host.browser.activity).also { wv ->
        // Away from the cookies and storage of pages.
        if (Features.multiProfile) { val jar = com.zr.securify.core.Profiles.part(PROFILE); ProfileStore.getInstance().getOrCreateProfile(jar); WebViewCompat.setProfile(wv, jar) }
        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            @Suppress("DEPRECATION") databaseEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            setSupportMultipleWindows(true)
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            userAgentString = UserAgents.build(host.browser.activity, false)
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) WebSettingsCompat.setRequestedWithHeaderOriginAllowList(wv.settings, emptySet())
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, false)
        host.ownPage(wv, ext, this)
        wv.webViewClient = Client()
        wv.webChromeClient = Chrome()
    }

    fun load() = view.loadUrl(ExtFiles.origin(ext.id) + "/" + path)

    fun close() {
        if (closed) return
        closed = true
        host.gone(this)
        (view.parent as? ViewGroup)?.removeView(view)
        view.stopLoading()
        // It may be this very page that asked for it, and WebView has to finish with it first.
        android.os.Handler(android.os.Looper.getMainLooper()).post { view.destroy() }
    }

    private inner class Client : WebViewClient() {
        override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? {
            val at = r.url.host
            val owner = ExtFiles.owner(at)
            if (owner != null) return if (owner == ext.id) ExtFiles.answer(ext, r.url.path.orEmpty().trimStart('/'), own = true) else ExtFiles.none()
            return if (Blocklist.isBlocked(at)) WebResourceResponse("text/plain", "utf-8", 403, "Blocked", emptyMap(), ByteArrayInputStream(ByteArray(0))) else null
        }

        /** A link to a site leaves for a tab; only its own pages open in here. */
        override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
            if (!r.isForMainFrame || ExtFiles.owner(r.url.host) == ext.id) return false
            if (r.url.scheme == "http" || r.url.scheme == "https") host.world?.open(r.url.toString(), secure = false, show = true)
            return true
        }

        override fun onReceivedHttpAuthRequest(v: WebView, handler: HttpAuthHandler, at: String?, realm: String?) {
            if ((at.orEmpty().startsWith("127.0.0.1") || at.orEmpty().startsWith("localhost")) && realm == TabHolder.PROXY_REALM) handler.proceed(TabHolder.SHARED_KEY, "x") else handler.cancel()
        }

        override fun onRenderProcessGone(v: WebView, detail: RenderProcessGoneDetail): Boolean {
            ext.note("Its page stopped working")
            onClose?.invoke()
            close()
            return true
        }
    }

    private inner class Chrome : WebChromeClient() {
        override fun onConsoleMessage(m: ConsoleMessage): Boolean {
            if (m.messageLevel() == ConsoleMessage.MessageLevel.ERROR) ext.note(m.message())
            return true
        }

        override fun onCreateWindow(v: WebView, dialog: Boolean, tapped: Boolean, result: Message): Boolean {
            // The address is only known once a view tries to open it.
            val taker = WebView(host.browser.activity)
            taker.webViewClient = object : WebViewClient() {
                // Without this the whole app is closed when page processes stop.
                override fun onRenderProcessGone(x: WebView, detail: RenderProcessGoneDetail): Boolean { x.destroy(); return true }


                override fun shouldOverrideUrlLoading(x: WebView, r: WebResourceRequest): Boolean {
                    host.openFor(ext, r.url.toString(), true)
                    x.post { x.destroy() }
                    return true
                }
            }
            (result.obj as WebView.WebViewTransport).webView = taker
            result.sendToTarget()
            return true
        }

        override fun onShowFileChooser(v: WebView, done: ValueCallback<Array<android.net.Uri>>, p: FileChooserParams): Boolean = host.browser.showFileChooser(done, p)
        override fun onCloseWindow(v: WebView) { onClose?.invoke() }
    }

    companion object { const val PROFILE = "extensions" }
}
