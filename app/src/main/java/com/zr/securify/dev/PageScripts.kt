package com.zr.securify.dev

import org.json.JSONObject

/** Small scripts the tools run in the page. */
object PageScripts {
    /** Where a picked element waits for the tools to collect it. */
    private const val SPOT = "Symbol.for('sfdt.pick')"
    private const val TAG = "Symbol.for('sfdt.tab')"

    fun tag(marker: String) = "window[$TAG]=${JSONObject.quote(marker)};0"
    fun untag() = "delete window[$TAG];0"
    fun isTagged(marker: String) = "window[$TAG]===${JSONObject.quote(marker)}"

    /** The deepest element at a spot given as shares of the page's view, looking inside frames and components. */
    fun at(fx: Float, fy: Float) = """
        (function(){
          var v = window.visualViewport;
          var x = v ? v.offsetLeft + $fx * v.width : $fx * innerWidth, y = v ? v.offsetTop + $fy * v.height : $fy * innerHeight;
          var d = document, el = null;
          for (var i = 0; i < 20; i++) {
            var e = d.elementFromPoint(x, y);
            if (!e || e === el) break;
            el = e;
            if (e.shadowRoot) { d = e.shadowRoot; continue; }
            if (e.tagName === 'IFRAME') {
              try { var r = e.getBoundingClientRect(), c = e.contentDocument; if (c) { x -= r.left + e.clientLeft; y -= r.top + e.clientTop; d = c; continue; } } catch (_) {}
            }
            break;
          }
          return el || document.body;
        })()
    """.trimIndent()

    /** Remembers the element at a spot until the tools have opened. */
    fun keep(fx: Float, fy: Float) = "window[$SPOT]=${at(fx, fy)};0"
    const val TAKE = "(function(){var k=$SPOT,e=window[k];delete window[k];return e||null})()"

    val STORAGE = """
        (async function(){
          function all(s){ var o=[]; try { for (var i=0;i<s().length;i++){ var k=s().key(i); o.push([k, String(s().getItem(k)).slice(0,20000)]); } } catch(e){} return o; }
          function soon(p){ return Promise.race([Promise.resolve(p), new Promise(function(r){ setTimeout(function(){ r([]); }, 1500); })]).catch(function(){ return []; }); }
          var db=[], ca=[], sw=[];
          try { db=(await soon(indexedDB.databases())).map(function(d){ return d.name; }); } catch(e){}
          try { ca=await soon(caches.keys()); } catch(e){}
          try { sw=(await soon(navigator.serviceWorker.getRegistrations())).map(function(r){ return r.scope; }); } catch(e){}
          return JSON.stringify({local:all(function(){return localStorage}), session:all(function(){return sessionStorage}), db:db, caches:ca, sw:sw});
        })()
    """.trimIndent()

    /** Loading times, sizes and common mistakes, worked out from what the page already knows. */
    val REPORT = """
        (async function(){
          function seen(type){ return new Promise(function(done){ var got=[]; try { var o=new PerformanceObserver(function(l){ got=got.concat(l.getEntries()); }); o.observe({type:type, buffered:true}); setTimeout(function(){ got=got.concat(o.takeRecords()); o.disconnect(); done(got); }, 250); } catch(e){ done(got); } }); }
          var r = await Promise.all([seen('largest-contentful-paint'), seen('layout-shift'), seen('longtask')]);
          var nav = performance.getEntriesByType('navigation')[0] || {}, fcp = performance.getEntriesByName('first-contentful-paint')[0];
          var lcp = r[0].length ? r[0][r[0].length-1].startTime : null, cls = 0, worst = 0, first = 0, prev = 0;
          r[1].forEach(function(e){ if (e.hadRecentInput) return; if (worst && e.startTime-prev<1000 && e.startTime-first<5000) worst+=e.value; else { worst=e.value; first=e.startTime; } prev=e.startTime; cls=Math.max(cls,worst); });
          var res = performance.getEntriesByType('resource'), q = function(s){ return Array.from(document.querySelectorAll(s)); };
          var meta = function(n){ var m=document.querySelector('meta[name="'+n+'"],meta[property="'+n+'"]'); return m ? (m.content||'') : ''; };
          var named = function(e){ return (e.getAttribute('aria-label')||e.getAttribute('aria-labelledby')||e.getAttribute('title')||e.textContent||'').trim() || e.querySelector('img[alt]:not([alt=""]),svg title'); };
          var ids = {}, twice = 0; q('[id]').forEach(function(e){ if (ids[e.id]===1) twice++; ids[e.id]=(ids[e.id]||0)+1; });
          var fields = q('input:not([type=hidden]):not([type=submit]):not([type=button]):not([type=image]),select,textarea').filter(function(e){ return !(e.labels&&e.labels.length)&&!e.getAttribute('aria-label')&&!e.getAttribute('aria-labelledby')&&!e.title; }).length;
          return JSON.stringify({
            ttfb: nav.responseStart||0, fcp: fcp?fcp.startTime:null, lcp: lcp, cls: cls, ready: nav.domContentLoadedEventEnd||0, load: nav.loadEventEnd||0,
            busy: r[2].reduce(function(a,e){ return a+Math.max(0,e.duration-50); },0),
            requests: res.length+1, bytes: res.reduce(function(a,e){ return a+(e.transferSize||0); }, nav.transferSize||0),
            nodes: document.getElementsByTagName('*').length, heap: performance.memory?performance.memory.usedJSHeapSize:0,
            title: document.title, description: meta('description'), viewport: meta('viewport'), lang: document.documentElement.lang, charset: document.characterSet,
            canonical: (document.querySelector('link[rel=canonical]')||{}).href||'', robots: meta('robots'), ogTitle: meta('og:title'), ogImage: meta('og:image'), theme: meta('theme-color'),
            quirks: document.compatMode!=='CSS1Compat', https: location.protocol==='https:', http: res.filter(function(e){ return e.name.indexOf('http://')===0; }).length,
            h1: q('h1').length, alt: q('img:not([alt])').length, names: q('button,a[href]').filter(function(e){ return !named(e); }).length, fields: fields, twice: twice,
            blank: q('img').filter(function(e){ return e.complete&&e.currentSrc&&!e.naturalWidth; }).length,
            large: q('img').filter(function(e){ return e.naturalWidth>e.clientWidth*devicePixelRatio*2&&e.clientWidth>0&&e.naturalWidth>800; }).length,
            wide: document.documentElement.scrollWidth>document.documentElement.clientWidth+1,
            size: innerWidth+' x '+innerHeight, dpr: devicePixelRatio, sheets: document.styleSheets.length, scripts: document.scripts.length
          });
        })()
    """.trimIndent()

    const val EDIT_TEXT = "document.designMode"

    /** An outline round every box, or none again. */
    fun outline(on: Boolean) = if (on) {
        "(function(){var s=document.createElement('style');s.id='sfdt-outline';s.textContent='*{outline:1px solid rgba(61,123,255,.55)!important}*:hover{outline-color:rgba(229,83,122,.9)!important}';document.documentElement.appendChild(s)})()"
    } else "(function(){var s=document.getElementById('sfdt-outline');if(s)s.remove()})()"
}
