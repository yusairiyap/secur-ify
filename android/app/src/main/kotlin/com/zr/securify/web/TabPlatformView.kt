package com.zr.securify.web

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import io.flutter.plugin.common.StandardMessageCodec
import io.flutter.plugin.platform.PlatformView
import io.flutter.plugin.platform.PlatformViewFactory

/**
 * Shows a tab inside a Flutter pane. The tab's WebView lives in [TabHolder],
 * so moving a tab to another pane only moves its frame; the page keeps running.
 */
class TabViewFactory(private val host: BrowserHost) : PlatformViewFactory(StandardMessageCodec.INSTANCE) {
    override fun create(context: Context, viewId: Int, args: Any?): PlatformView {
        val id = (args as? Map<*, *>)?.get("id") as? String
        return TabPlatformView(host, id, context)
    }
}

class TabPlatformView(host: BrowserHost, id: String?, context: Context) : PlatformView {
    private val tab = id?.let { host.tabs[it] }
    private val view: View

    init {
        if (tab != null) {
            (tab.frame.parent as? ViewGroup)?.removeView(tab.frame)
            tab.owner = this
            tab.attached()
            view = tab.frame
        } else {
            view = FrameLayout(context)
        }
    }

    override fun getView(): View = view

    override fun dispose() {
        if (tab != null && tab.owner === this) {
            tab.owner = null
            tab.detached()
        }
    }
}
