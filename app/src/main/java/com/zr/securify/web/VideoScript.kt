package com.zr.securify.web

/**
 * Runs in every page and frame. When video downloads are on, it puts a small
 * round download button on the top right of each video on screen, and tells
 * the app when you hold a video. It also notes when the page plays protected
 * (DRM) media, so the app can say so instead of trying to save it.
 */
object VideoScript {
    val SCRIPT = """
        (function(){
          var bridge = window.__sfvd; if (!bridge) return;
          try { delete window.__sfvd; } catch (e) {}
          var on = false, button = false, full = false, prot = false;
          function post(o) { try { bridge.postMessage(JSON.stringify(o)); } catch (e) {} }
          try {
            if (navigator.requestMediaKeySystemAccess) {
              var rk = navigator.requestMediaKeySystemAccess.bind(navigator);
              navigator.requestMediaKeySystemAccess = function () { prot = true; return rk.apply(null, arguments); };
            }
          } catch (e) {}
          function info(v) {
            var s = [];
            try {
              if (v.currentSrc) s.push(v.currentSrc);
              if (v.src && s.indexOf(v.src) < 0) s.push(v.src);
              var ss = v.querySelectorAll('source');
              for (var i = 0; i < ss.length; i++) if (ss[i].src && s.indexOf(ss[i].src) < 0) s.push(ss[i].src);
            } catch (e) {}
            return { sources: s, poster: v.poster || '', w: v.videoWidth || 0, h: v.videoHeight || 0,
              title: (document.title || '').slice(0, 120), page: location.href,
              prot: prot || !!v.mediaKeys, dur: isFinite(v.duration) ? v.duration : 0 };
          }
          function findVideo(t, x, y) {
            var v = t && t.closest ? t.closest('video') : null;
            if (v) return v;
            try {
              var els = document.elementsFromPoint(x, y);
              for (var i = 0; i < els.length; i++) if (els[i].tagName === 'VIDEO') return els[i];
            } catch (e) {}
            return null;
          }
          window.addEventListener('contextmenu', function (e) {
            if (!on) return;
            var v = findVideo(e.target, e.clientX, e.clientY);
            if (!v) return;
            var o = info(v); o.kind = 'hold'; post(o);
          }, true);

          var host = null, root = null, items = [], pending = 0;
          var ICON = '<svg viewBox="0 0 24 24" width="20" height="20" fill="#fff"><path d="M12 3a1 1 0 0 1 1 1v8.59l2.3-2.3a1 1 0 1 1 1.4 1.42l-4 4a1 1 0 0 1-1.4 0l-4-4a1 1 0 1 1 1.4-1.42l2.3 2.3V4a1 1 0 0 1 1-1zM5 18a1 1 0 0 1 1 1h12a1 1 0 1 1 0 2H6a2 2 0 0 1-2-2 1 1 0 0 1 1-1z"/></svg>';
          function make(v) {
            var b = document.createElement('button');
            b.setAttribute('aria-label', 'Download video');
            b.innerHTML = ICON;
            b.style.cssText = 'all:initial;position:fixed;left:0;top:0;width:38px;height:38px;border-radius:19px;' +
              'display:none;align-items:center;justify-content:center;background:rgba(18,18,24,.62);' +
              'backdrop-filter:blur(10px);-webkit-backdrop-filter:blur(10px);box-shadow:0 2px 10px rgba(0,0,0,.35);' +
              'border:1px solid rgba(255,255,255,.22);cursor:pointer;pointer-events:auto;touch-action:manipulation;';
            function stop(e) { e.stopPropagation(); }
            b.addEventListener('pointerdown', stop, true);
            b.addEventListener('touchstart', stop, { capture: true, passive: true });
            b.addEventListener('click', function (e) {
              e.preventDefault(); e.stopPropagation();
              var o = info(v); o.kind = 'tap'; post(o);
            }, true);
            root.appendChild(b);
            return b;
          }
          function place() {
            pending = 0;
            var fsEl = document.fullscreenElement || document.webkitFullscreenElement;
            if (host) host.style.display = (fsEl && !full) ? 'none' : 'block';
            for (var i = 0; i < items.length; i++) {
              var it = items[i], r = it.v.getBoundingClientRect();
              var show = it.v.isConnected && r.width >= 120 && r.height >= 68 && r.bottom > 40 && r.top < innerHeight - 40 &&
                r.right > 40 && r.left < innerWidth;
              if (show) {
                var x = Math.min(r.right, innerWidth) - 46, y = Math.max(r.top, 0) + 8;
                it.b.style.transform = 'translate(' + Math.round(x) + 'px,' + Math.round(y) + 'px)';
                it.b.style.display = 'flex';
              } else {
                it.b.style.display = 'none';
              }
            }
          }
          function schedule() { if (!pending) pending = requestAnimationFrame(place); }
          function scan() {
            if (!host) return;
            var fs = document.fullscreenElement || document.webkitFullscreenElement;
            var parent = fs && fs.tagName !== 'VIDEO' ? fs : document.documentElement;
            if (host.parentNode !== parent) { try { parent.appendChild(host); } catch (e) {} }
            var vs = document.querySelectorAll('video');
            items = items.filter(function (it) {
              if (it.v.isConnected) return true;
              try { it.b.remove(); } catch (e) {}
              return false;
            });
            for (var i = 0; i < vs.length; i++) {
              var known = false;
              for (var k = 0; k < items.length; k++) if (items[k].v === vs[i]) { known = true; break; }
              if (!known) items.push({ v: vs[i], b: make(vs[i]) });
            }
            schedule();
          }
          function start() {
            if (host) return;
            if (!document.documentElement) { document.addEventListener('DOMContentLoaded', start); return; }
            host = document.createElement('sf-video-tools');
            host.style.cssText = 'all:initial;position:fixed;left:0;top:0;width:0;height:0;z-index:2147483647;pointer-events:none;';
            root = host.attachShadow({ mode: 'closed' });
            document.documentElement.appendChild(host);
            window.addEventListener('scroll', schedule, true);
            window.addEventListener('resize', schedule, true);
            document.addEventListener('fullscreenchange', scan);
            document.addEventListener('webkitfullscreenchange', scan);
            if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', scan);
            scan();
            setInterval(scan, 1200);
          }
          bridge.onmessage = function (ev) {
            try {
              var o = JSON.parse(ev.data);
              on = !!o.on; button = !!o.button; full = !!o.full;
              if (on && button) start();
            } catch (e) {}
          };
          post({ kind: 'hello' });
        })();
    """.trimIndent()

    /**
     * Run on demand in the page: every picture of a useful size (photos, not
     * icons) and every video, as JSON text.
     */
    val COLLECT = """
        (function(){
          var out = [], seen = {};
          function add(o) { if (!o.url || seen[o.url]) return; seen[o.url] = 1; out.push(o); }
          function abs(u) { try { return new URL(u, location.href).href; } catch (e) { return ''; } }
          var imgs = document.images;
          for (var i = 0; i < imgs.length && out.length < 300; i++) {
            var im = imgs[i], u = im.currentSrc || im.src || '';
            if (!/^(https?|data):/i.test(u)) continue;
            var w = im.naturalWidth || 0, h = im.naturalHeight || 0;
            if (w && h && (w < 160 || h < 160)) continue;
            if (!w) { var r = im.getBoundingClientRect(); if (r.width < 120 || r.height < 120) continue; }
            if (/^data:/i.test(u) && u.length > 2000000) continue;
            add({ kind: 'image', url: u, w: w, h: h, alt: (im.alt || '').slice(0, 80) });
          }
          var og = document.querySelector('meta[property="og:image"], meta[name="og:image"]');
          if (og && og.content) add({ kind: 'image', url: abs(og.content), w: 0, h: 0, alt: 'Page picture' });
          var big = document.querySelectorAll('div, section, figure, a, span');
          var checked = 0;
          for (var k = 0; k < big.length && checked < 400; k++) {
            var el = big[k], r2 = el.getBoundingClientRect();
            if (r2.width < 200 || r2.height < 150) continue;
            checked++;
            var bg = getComputedStyle(el).backgroundImage || '';
            var m = bg.match(/url\(["']?([^"')]+)["']?\)/);
            if (m && !/^data:image\/svg/i.test(m[1])) add({ kind: 'image', url: abs(m[1]), w: Math.round(r2.width), h: Math.round(r2.height), alt: 'Background picture' });
          }
          var vs = document.querySelectorAll('video');
          for (var j = 0; j < vs.length; j++) {
            var v = vs[j], s = [];
            if (v.currentSrc) s.push(v.currentSrc);
            if (v.src && s.indexOf(v.src) < 0) s.push(v.src);
            var ss = v.querySelectorAll('source');
            for (var q = 0; q < ss.length; q++) if (ss[q].src && s.indexOf(ss[q].src) < 0) s.push(ss[q].src);
            var info = { sources: s, poster: v.poster || '', w: v.videoWidth || 0, h: v.videoHeight || 0,
              title: (document.title || '').slice(0, 120), page: location.href, prot: !!v.mediaKeys, dur: isFinite(v.duration) ? v.duration : 0 };
            add({ kind: 'video', url: s[0] || ('video:' + j), poster: v.poster || '', w: info.w, h: info.h, dur: info.dur, info: JSON.stringify(info) });
          }
          return JSON.stringify(out);
        })();
    """.trimIndent()

    /**
     * Ad hiding, like Brave's: asks the app for the site's hiding rules, then
     * for the general ones matching the classes and ids the page uses, as
     * they appear. Also tells the app whether a tap was on a real link or
     * button, so pop-ups opened by tapping plain page content can be stopped.
     */
    val ADS = """
        (function(){
          var bridge = window.__sfad; if (!bridge) return;
          try { delete window.__sfad; } catch (e) {}
          function post(o) { try { bridge.postMessage(JSON.stringify(o)); } catch (e) {} }
          function put(css) {
            if (!css) return;
            var s = document.createElement('style');
            s.textContent = css;
            (document.head || document.documentElement).appendChild(s);
          }
          bridge.onmessage = function (ev) { put(ev.data); };
          post({ k: 'site', h: location.hostname });
          var sent = {}, pend = [], timer = 0;
          function flush() {
            timer = 0;
            if (!pend.length) return;
            var b = pend.splice(0, 1500);
            post({ k: 'keys', h: location.hostname, keys: b });
            if (pend.length) timer = setTimeout(flush, 40);
          }
          function schedule() { if (!timer) timer = setTimeout(flush, 80); }
          function scanEl(el) {
            if (el.id && typeof el.id === 'string') { var k = 'i:' + el.id; if (!sent[k]) { sent[k] = 1; pend.push(k); } }
            var cl = el.classList;
            if (cl) for (var i = 0; i < cl.length; i++) { var k2 = 'c:' + cl[i]; if (!sent[k2]) { sent[k2] = 1; pend.push(k2); } }
          }
          function scanTree(n) {
            if (!n || n.nodeType !== 1) return;
            scanEl(n);
            var all = n.querySelectorAll('[id],[class]');
            for (var i = 0; i < all.length; i++) scanEl(all[i]);
          }
          function start() {
            scanTree(document.documentElement);
            schedule();
            new MutationObserver(function (ms) {
              for (var i = 0; i < ms.length; i++) {
                var m = ms[i];
                if (m.type === 'attributes') scanEl(m.target);
                else for (var j = 0; j < m.addedNodes.length; j++) scanTree(m.addedNodes[j]);
              }
              schedule();
            }).observe(document.documentElement, { childList: true, subtree: true, attributes: true, attributeFilter: ['class', 'id'] });
          }
          if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start); else start();
          window.addEventListener('click', function (e) {
            var t = e.target;
            var real = t && t.closest && t.closest('a[href],button,input[type=submit],input[type=button],[role=button],[role=link],select,label,summary');
            post({ k: 'tap', real: !!real });
          }, true);
        })();
    """.trimIndent()
}
