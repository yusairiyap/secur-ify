package com.zr.securify.web

/** Reads the text being held on a page, for translating. */
internal object HeldScript {
    /**
     * The selected text and the paragraph it's in, also inside frames of the same site. Null when
     * nothing is selected. Password boxes are never read.
     */
    val SELECTED = """
        (function(){
          function norm(t){ return t.replace(/\s+/g, ' '); }
          var vv = window.visualViewport, VW = vv ? vv.width : innerWidth, VH = vv ? vv.height : innerHeight;
          // Where the selection shows, as shares of the page's view.
          function place(b, ox, oy){
            var l = b.left + ox - (vv ? vv.offsetLeft : 0), t = b.top + oy - (vv ? vv.offsetTop : 0);
            return b.width || b.height ? [l / VW, t / VH, (l + b.width) / VW, (t + b.height) / VH] : null;
          }
          function look(w, ox, oy){
            try {
              var d = w.document, a = d.activeElement;
              var box = !!(a && /^(TEXTAREA|INPUT)$/.test(a.tagName));
              if (box && a.type === 'password') return null;
              if (box) {
                var q = '';
                try { q = a.value.slice(a.selectionStart, a.selectionEnd); } catch (e) {}
                if (q.trim()) return { text: q.slice(0, 5000), around: '', at: 0, editable: true };
              }
              var s = w.getSelection(), t = s ? String(s) : '';
              if (t.trim() && s.rangeCount) {
                var r = s.getRangeAt(0), n = r.commonAncestorContainer;
                if (n.nodeType !== 1) n = n.parentElement;
                while (n && n.parentElement && n !== d.body && /^(inline|contents)/.test(w.getComputedStyle(n).display)) n = n.parentElement;
                var around = '', at = 0;
                if (n && n !== d.body && n !== d.documentElement) {
                  var b = d.createRange();
                  b.selectNodeContents(n);
                  b.setEnd(r.startContainer, r.startOffset);
                  at = norm(b.toString()).length;
                  around = norm(n.textContent);
                  if (around.length > 5000) { var o = Math.max(0, at - 1500); around = around.slice(o, o + 5000); at -= o; }
                }
                return { text: t.slice(0, 5000), around: around, at: at, editable: !!(a && a.isContentEditable), box: place(r.getBoundingClientRect(), ox, oy) };
              }
              for (var i = 0; i < w.frames.length; i++) {
                var b = null;
                try { b = w.frames[i].frameElement.getBoundingClientRect(); } catch (e) {}
                var f = b && look(w.frames[i], ox + b.left, oy + b.top);
                if (f) return f;
              }
            } catch (e) {}
            return null;
          }
          return look(window, 0, 0);
        })()
    """.trimIndent()

    /** The words of the link at a spot, given as shares of the page's view. */
    fun link(fx: Float, fy: Float) = """
        (function(){
          var v = window.visualViewport, w = v ? v.width : innerWidth, h = v ? v.height : innerHeight;
          var e = document.elementFromPoint($fx * w + (v ? v.offsetLeft : 0), $fy * h + (v ? v.offsetTop : 0));
          var a = e && e.closest ? e.closest('a') : null, t = '';
          if (a) t = a.innerText || '';
          if (!t.trim() && a) { var m = a.querySelector('img[alt]'); t = a.getAttribute('aria-label') || a.title || (m ? m.alt : ''); }
          return t.trim() ? { text: t.trim().slice(0, 5000), around: '', at: 0, editable: false } : null;
        })()
    """.trimIndent()
}
