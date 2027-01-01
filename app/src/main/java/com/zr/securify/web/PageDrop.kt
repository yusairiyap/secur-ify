package com.zr.securify.web

import android.content.ClipData
import android.content.ClipDescription
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.provider.OpenableColumns
import android.util.Base64
import android.view.DragAndDropPermissions
import android.view.DragEvent
import android.webkit.WebView
import org.json.JSONObject
import kotlin.concurrent.thread

/** Files dragged out of the app's own panel, which a page of the app knows as such. */
object OwnFiles {
    private const val MARK = "com.zr.securify.files"

    /** The [files], each with its type, as something to drag. */
    fun clip(label: String, files: List<Pair<String, Uri>>): ClipData =
        ClipData(label, Array(files.size) { files[it].first }, ClipData.Item(files[0].second)).apply {
            for (f in files.drop(1)) addItem(ClipData.Item(f.second))
            description.extras = PersistableBundle().apply { putBoolean(MARK, true) }
        }

    fun isOne(what: ClipDescription?) = what?.extras?.getBoolean(MARK) == true

    /** The type of the [i]th file. Other apps may give one for all, or only a kind like "image" with a star. */
    fun typeOf(clip: ClipData, i: Int): String? =
        clip.description.takeIf { it.mimeTypeCount == clip.itemCount }?.getMimeType(i)?.takeIf { '*' !in it }
}

/**
 * Pictures and files dragged in from another app onto a page. The page gets
 * them the way a desktop browser gives them: a drop event with the files in
 * it, or straight into the file box under your finger. If the page takes
 * neither, the files are saved to Downloads instead. Text and links are left to
 * the WebView itself.
 */
/** Marks a link drag that started on one of the app's own pages. */
class LinkDrag(val url: String)

class PageDrop(private val host: BrowserHost, private val webView: WebView) {
    private val main = Handler(Looper.getMainLooper())
    private var fileDrag = false

    fun onDrag(event: DragEvent): Boolean {
        if (event.action == DragEvent.ACTION_DRAG_STARTED) {
            fileDrag = isFileDrag(event)
        }
        // Text and links: the app shows where a drop would go, and takes links
        // dropped onto a pane's edge or onto another pane. Anything else (false)
        // is left to the WebView itself, like text dropped into a text box.
        if (!fileDrag) {
            val where = IntArray(2)
            webView.getLocationInWindow(where)
            return host.linkDrag?.invoke(event, where[0] + event.x, where[1] + event.y, true) ?: false
        }
        return when (event.action) {
            DragEvent.ACTION_DROP -> {
                drop(event)
                true
            }
            DragEvent.ACTION_DRAG_ENDED -> {
                fileDrag = false
                true
            }
            else -> true
        }
    }

    private fun isFileDrag(event: DragEvent): Boolean {
        val desc = event.clipDescription ?: return false
        if (OwnFiles.isOne(desc)) return true
        for (i in 0 until desc.mimeTypeCount) {
            val mime = desc.getMimeType(i)
            if (mime !in TEXT_TYPES && !mime.startsWith("text/")) return true
        }
        return false
    }

    /** [was] is the type of the file itself, which is what's kept when the page doesn't take it. */
    private class Dropped(val uri: Uri, val name: String, val mime: String, val bytes: ByteArray?, val was: String = mime)

    private fun drop(event: DragEvent) {
        val clip = event.clipData ?: return
        val uris = ArrayList<Pair<Uri, String?>>()
        for (i in 0 until clip.itemCount) {
            val uri = clip.getItemAt(i).uri ?: continue
            if (uri.scheme != "content" && uri.scheme != "file") continue
            uris += uri to OwnFiles.typeOf(clip, i)
        }
        if (uris.isEmpty()) return
        val own = OwnFiles.isOne(clip.description)
        val permissions: DragAndDropPermissions? = host.activity.requestDragAndDropPermissions(event)
        // Physical pixels inside the WebView; the page script turns them into CSS pixels.
        val x = event.x
        val y = event.y
        val resolver = host.activity.contentResolver
        thread(name = "page-drop") {
            var total = 0L
            val files = uris.map { (uri, mime) ->
                var name = uri.lastPathSegment?.substringAfterLast('/') ?: "dropped"
                var size = 0L
                try {
                    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                        if (!c.moveToFirst()) return@use
                        c.getColumnIndex(OpenableColumns.DISPLAY_NAME).let { if (it >= 0 && !c.isNull(it)) name = c.getString(it) }
                        c.getColumnIndex(OpenableColumns.SIZE).let { if (it >= 0 && !c.isNull(it)) size = c.getLong(it) }
                    }
                } catch (_: Exception) {}
                val type = mime ?: resolver.getType(uri) ?: "application/octet-stream"
                val bytes = if (size > MAX_BYTES) null else try {
                    resolver.openInputStream(uri)?.use { it.readBytes() }
                } catch (_: Exception) {
                    null
                }
                val made = bytes?.let { runCatching { UploadPicture.make(it, type, Prefs.shrinkUploads && Prefs.shrinkAlways, Prefs.webpToJpg) }.getOrNull() }
                // By what goes up. One that's too big leaves the room to the others.
                val fits = total + (made?.bytes ?: bytes ?: ByteArray(0)).size <= MAX_BYTES
                if (fits) total += (made?.bytes ?: bytes)?.size ?: 0
                if (made != null) Dropped(uri, ToJpg.nameOf(name, made.end), made.type, made.bytes.takeIf { fits }, type) else Dropped(uri, name, type, bytes.takeIf { fits })
            }
            main.post { deliver(files, x, y, permissions, own) }
        }
    }

    private fun deliver(files: List<Dropped>, x: Float, y: Float, permissions: DragAndDropPermissions?, own: Boolean) {
        val ready = files.filter { it.bytes != null }
        if (ready.isEmpty() || webView.parent == null) {
            if (own) { permissions?.release(); say("${if (files.size == 1) "This file is" else "These files are"} too big to drop on a page") }
            else saveToFiles(files, permissions, "Saved")
            return
        }
        val id = "d" + System.nanoTime()
        webView.evaluateJavascript("(window.__sfDrop=window.__sfDrop||{})['$id']=[];", null)
        for (f in ready) {
            val meta = JSONObject().put("name", f.name).put("type", f.mime).toString()
            webView.evaluateJavascript("window.__sfDrop['$id'].push({meta:$meta,parts:[]});", null)
            val bytes = f.bytes!!
            var off = 0
            while (off < bytes.size) {
                val len = minOf(CHUNK, bytes.size - off)
                val b64 = Base64.encodeToString(bytes, off, len, Base64.NO_WRAP)
                webView.evaluateJavascript("(function(l){l[l.length-1].parts.push('$b64')})(window.__sfDrop['$id']);", null)
                off += len
            }
        }
        webView.evaluateJavascript(enterScript(id, x, y), null)
        // Give the page a moment to show its drop area, then drop onto what's there now.
        main.postDelayed({
            webView.evaluateJavascript(dropScript(id, x, y)) { result ->
                val r = result?.trim('"') ?: ""
                val left = files.size - ready.size
                if (r == "page" || r == "input" || r == "one") {
                    permissions?.release()
                    if (r == "one") say("This page takes one file here, so it got ${ready[0].name}")
                    else if (left > 0) say(if (left == 1) "1 file was too big to drop on a page" else "$left files were too big to drop on a page")
                } else if (own) {
                    // They're in the panel already, so there's nothing to save.
                    permissions?.release()
                    say("This page doesn't take dropped files")
                } else {
                    saveToFiles(files, permissions, "This page doesn't take dropped files. Saved")
                }
            }
        }, 150)
    }

    private fun say(text: String) = host.emitGlobal("toast", mapOf("text" to text))

    private fun saveToFiles(files: List<Dropped>, permissions: DragAndDropPermissions?, lead: String) {
        thread(name = "page-drop-save") {
            val names = files.mapNotNull { host.downloads.importUri(it.uri, it.was) }
            permissions?.release()
            if (names.isEmpty()) return@thread
            val what = if (names.size == 1) names[0] else "${names.size} files"
            say("$lead $what to Downloads")
        }
    }

    private fun point(x: Float, y: Float) = """
        var r=window.devicePixelRatio||1,v=window.visualViewport,s=v?v.scale:1;
        var cx=(v?v.offsetLeft:0)+$x/r/s, cy=(v?v.offsetTop:0)+$y/r/s;
        function hit(){var el=document.elementFromPoint(cx,cy)||document.body||document.documentElement,X=cx,Y=cy;
          while(el&&el.tagName==='IFRAME'){try{var d=el.contentDocument;if(!d)break;var b=el.getBoundingClientRect();X-=b.left;Y-=b.top;var i=d.elementFromPoint(X,Y);if(!i)break;el=i;}catch(e){break;}}
          return {el:el,x:X,y:Y};}
        function files(id){var l=window.__sfDrop&&window.__sfDrop[id];if(!l)return null;var dt=new DataTransfer();
          l.forEach(function(f){var parts=f.parts.map(function(p){var s=atob(p),a=new Uint8Array(s.length);for(var i=0;i<s.length;i++)a[i]=s.charCodeAt(i);return a;});
            dt.items.add(new File(parts,f.meta.name,{type:f.meta.type}));});return dt;}
        function fire(t,type,dt){var e=new DragEvent(type,{bubbles:true,cancelable:true,composed:true,clientX:t.x,clientY:t.y,dataTransfer:dt});return t.el.dispatchEvent(e);}
    """.trimIndent()

    private fun enterScript(id: String, x: Float, y: Float) = """
        (function(){${point(x, y)}
          var dt=files('$id');if(!dt)return;window.__sfDrop['$id'].dt=dt;
          var t=hit();fire(t,'dragenter',dt);fire(t,'dragover',dt);})();
    """.trimIndent()

    private fun dropScript(id: String, x: Float, y: Float) = """
        (function(){${point(x, y)}
          var l=window.__sfDrop&&window.__sfDrop['$id'];if(!l||!l.dt)return 'none';var dt=l.dt;delete window.__sfDrop['$id'];
          var t=hit();fire(t,'dragenter',dt);fire(t,'dragover',dt);
          if(!fire(t,'drop',dt))return 'page';
          var el=t.el,inp=null;
          if(el.tagName==='INPUT'&&el.type==='file')inp=el;
          else if(el.closest){var lab=el.closest('label');if(lab&&lab.control&&lab.control.type==='file')inp=lab.control;}
          if(inp){var one=dt.files.length>1&&!inp.multiple;if(one){var d=new DataTransfer();d.items.add(dt.files[0]);dt=d;}inp.files=dt.files;inp.dispatchEvent(new Event('input',{bubbles:true}));inp.dispatchEvent(new Event('change',{bubbles:true}));return one?'one':'input';}
          return 'no';})();
    """.trimIndent()

    companion object {
        private val TEXT_TYPES = setOf("text/plain", "text/html", "text/uri-list", "text/vnd.android.intent")
        private const val CHUNK = 384 * 1024
        private const val MAX_BYTES = 40L * 1024 * 1024
    }
}
