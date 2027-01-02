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
          var on = false, button = false, full = false, prot = false, ctl = false, only = false, peek = false;
          function post(o) { try { bridge.postMessage(JSON.stringify(o)); } catch (e) {} }
          try {
            if (navigator.requestMediaKeySystemAccess) {
              var rk = navigator.requestMediaKeySystemAccess.bind(navigator);
              navigator.requestMediaKeySystemAccess = function () { prot = true; return rk.apply(null, arguments); };
            }
          } catch (e) {}
          // ---- Full screen inside a pane --------------------------------------------
          // With split panes, a page's full screen fills only its own pane, so the
          // panes beside it keep playing. The page asks as usual; we answer here.
          var split = false, fake = null, fullStyle = null;
          var EP = Element.prototype, DP = Document.prototype;
          var origReq = EP.requestFullscreen, origWReq = EP.webkitRequestFullscreen;
          var origExit = DP.exitFullscreen, origWExit = DP.webkitExitFullscreen;
          function desc(n) { try { return Object.getOwnPropertyDescriptor(DP, n); } catch (e) { return null; } }
          var dFs = desc('fullscreenElement'), dWFs = desc('webkitFullscreenElement'), dWIs = desc('webkitIsFullScreen'), dIs = desc('fullscreen');
          function realFs() {
            try { return (dFs && dFs.get && dFs.get.call(document)) || (dWFs && dWFs.get && dWFs.get.call(document)) || null; } catch (e) { return null; }
          }
          function fire(el) {
            ['fullscreenchange', 'webkitfullscreenchange'].forEach(function (n) {
              try { document.dispatchEvent(new Event(n, { bubbles: true })); } catch (e) {}
              try { if (el) el.dispatchEvent(new Event(n, { bubbles: true })); } catch (e) {}
            });
          }
          function addFullStyle() {
            if (fullStyle) return;
            fullStyle = document.createElement('style');
            fullStyle.textContent =
              '[data-sf-full]{position:fixed!important;left:0!important;top:0!important;right:auto!important;bottom:auto!important;width:100vw!important;height:100vh!important;' +
              'max-width:none!important;max-height:none!important;min-width:0!important;min-height:0!important;margin:0!important;padding:0!important;border:0!important;' +
              'border-radius:0!important;z-index:2147483646!important;background:#000!important;transform:none!important;box-sizing:border-box!important}' +
              '[data-sf-full] video,video[data-sf-full]{object-fit:contain!important}[data-sf-full] video{width:100%!important;height:100%!important;max-height:none!important}' +
              '[data-sf-anc]{transform:none!important;filter:none!important;perspective:none!important;contain:none!important;will-change:auto!important;z-index:2147483646!important}' +
              'html[data-sf-page],html[data-sf-page] body{overflow:hidden!important}';
            (document.head || document.documentElement).appendChild(fullStyle);
          }
          function fakeOn(el, tell) {
            if (!el || fake === el) return;
            if (fake) fakeOff(false);
            addFullStyle();
            fake = el;
            el.setAttribute('data-sf-full', '');
            for (var a = el.parentElement; a && a !== document.documentElement; a = a.parentElement) a.setAttribute('data-sf-anc', '');
            document.documentElement.setAttribute('data-sf-page', '');
            fire(el);
            if (tell) post({ kind: 'paneFull', on: true, frame: window !== window.top });
            setTimeout(function () { try { scan(); } catch (e) {} }, 50);
          }
          function fakeOff(tell) {
            var el = fake;
            if (!el) return;
            fake = null;
            el.removeAttribute('data-sf-full');
            var marked = document.querySelectorAll('[data-sf-anc]');
            for (var i = 0; i < marked.length; i++) marked[i].removeAttribute('data-sf-anc');
            document.documentElement.removeAttribute('data-sf-page');
            fire(el);
            if (tell) post({ kind: 'paneFull', on: false });
            setTimeout(function () { try { scan(); } catch (e) {} }, 50);
          }
          function wantsPane() { return split && !realFs(); }
          EP.requestFullscreen = function () {
            if (wantsPane()) { fakeOn(this, true); return Promise.resolve(); }
            return origReq ? origReq.apply(this, arguments) : Promise.reject(new Error('no fullscreen'));
          };
          if (origWReq) EP.webkitRequestFullscreen = function () {
            if (wantsPane()) { fakeOn(this, true); return; }
            return origWReq.apply(this, arguments);
          };
          DP.exitFullscreen = function () {
            if (fake) { fakeOff(true); return Promise.resolve(); }
            return origExit ? origExit.apply(this, arguments) : Promise.resolve();
          };
          if (origWExit) DP.webkitExitFullscreen = function () {
            if (fake) { fakeOff(true); return; }
            return origWExit.apply(this, arguments);
          };
          try {
            Object.defineProperty(document, 'fullscreenElement', { configurable: true, get: function () { return fake || realFs(); } });
            Object.defineProperty(document, 'webkitFullscreenElement', { configurable: true, get: function () { return fake || realFs(); } });
            Object.defineProperty(document, 'webkitIsFullScreen', { configurable: true, get: function () { return !!(fake || realFs()); } });
            Object.defineProperty(document, 'fullscreen', { configurable: true, get: function () { return !!(fake || realFs()); } });
          } catch (e) {}
          /** For a pane that follows another into full screen: its biggest video, or the frame that holds one. */
          function pickTarget() {
            var best = null, area = 0, i, r, a;
            function seen(r) { return Math.max(0, Math.min(r.right, innerWidth) - Math.max(r.left, 0)) * Math.max(0, Math.min(r.bottom, innerHeight) - Math.max(r.top, 0)); }
            var vs = document.querySelectorAll('video');
            for (i = 0; i < vs.length; i++) { r = vs[i].getBoundingClientRect(); a = seen(r); if (r.width >= 120 && a > area) { area = a; best = vs[i]; } }
            var fs = document.querySelectorAll('iframe');
            for (i = 0; i < fs.length; i++) { r = fs[i].getBoundingClientRect(); a = seen(r) * 0.9; if (r.width >= 200 && r.height >= 120 && a > area) { area = a; best = fs[i]; } }
            if (best && best.tagName === 'VIDEO') {
              // The player box around the video, so its own buttons come along.
              var vr = best.getBoundingClientRect(), p = best.parentElement, n = 0;
              while (p && p !== document.body && n < 4) {
                var pr = p.getBoundingClientRect();
                if (pr.width > vr.width * 1.15 + 20 || pr.height > vr.height * 1.3 + 40) break;
                best = p; p = p.parentElement; n++;
              }
            }
            return best;
          }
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
            // A right click on our own player opens its menu, where the download is too.
            if (!on || (e.target === host && e.pointerType === 'mouse')) return;
            var v = findVideo(e.target, e.clientX, e.clientY);
            if (!v) return;
            var o = info(v); o.kind = 'hold'; post(o);
          }, true);

          var host = null, root = null, items = [], pending = 0, scanSoon = 0;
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
          var CSS = '.sf-l{position:fixed;left:0;top:0;display:none;box-sizing:border-box;pointer-events:auto;touch-action:pan-x pan-y;font:500 12px system-ui,-apple-system,Roboto,sans-serif;color:#fff;-webkit-tap-highlight-color:transparent;user-select:none;-webkit-user-select:none;overflow:hidden}' +
            '.sf-l *{box-sizing:border-box}' +
            '.sf-l button{all:unset;display:flex;align-items:center;justify-content:center;width:42px;height:42px;flex:none;border-radius:21px;cursor:pointer}' +
            '.sf-l button:active{background:rgba(255,255,255,.16)}' +
            '.sf-bar{position:absolute;left:8px;right:8px;bottom:12px;margin:0 auto;max-width:1200px;display:flex;align-items:center;gap:2px;padding:6px;border-radius:24px;background:rgba(28,28,34,.85);border:.5px solid rgba(255,255,255,.12);backdrop-filter:blur(14px);-webkit-backdrop-filter:blur(14px);opacity:0;transform:translateY(10px);transition:opacity .2s,transform .2s;pointer-events:none}' +
            '.sf-on .sf-bar{opacity:1;transform:none;pointer-events:auto}' +
            '.sf-t{flex:none;padding:0 4px;font-weight:600;font-variant-numeric:tabular-nums}.sf-d{flex:none;padding:0 4px;color:rgba(255,255,255,.7);font-variant-numeric:tabular-nums}' +
            '.sf-strip{position:relative;flex:1;min-width:40px;height:40px;border-radius:10px;overflow:hidden;background:rgba(255,255,255,.2);touch-action:none;cursor:pointer}' +
            '.sf-frames{position:absolute;left:0;top:0;right:0;bottom:0;display:flex}.sf-frames canvas{flex:1;width:10%;height:100%;object-fit:cover;display:block;background:rgba(255,255,255,.08)}' +
            '.sf-fill{position:absolute;left:0;top:0;bottom:0;width:0;background:rgba(168,199,250,.28)}' +
            '.sf-knob{position:absolute;top:0;bottom:0;left:0;width:4px;margin-left:-2px;border-radius:2px;background:#fff;box-shadow:0 0 4px rgba(0,0,0,.5)}' +
            '.sf-hint{position:absolute;left:50%;top:50%;display:flex;align-items:center;gap:10px;padding:14px 20px;border-radius:22px;background:rgba(28,28,34,.85);font-weight:700;font-size:16px;opacity:0;transform:translate(-50%,-50%) scale(.8);transition:opacity .22s,transform .22s;pointer-events:none;white-space:nowrap}' +
            '.sf-hint.sf-go{opacity:1;transform:translate(-50%,-50%) scale(1);transition:opacity .16s,transform .25s cubic-bezier(.3,1.6,.5,1)}' +
            '.sf-big{position:absolute;left:50%;top:50%;width:64px;height:64px;margin:-32px 0 0 -32px;border-radius:32px;display:flex;align-items:center;justify-content:center;background:rgba(28,28,34,.7);opacity:0;transition:opacity .2s;pointer-events:none}' +
            '.sf-paused .sf-big{opacity:1}.sf-paused.sf-hinting .sf-big{opacity:0}' +
            '.sf-prev{position:absolute;bottom:68px;left:0;width:168px;display:none;flex-direction:column;align-items:center;gap:4px;pointer-events:none}' +
            '.sf-prev canvas{width:168px;height:94px;border-radius:14px;border:1px solid rgba(255,255,255,.6);background:#000;display:block}' +
            '.sf-prev.sf-notime canvas{display:none}' +
            '.sf-prev span{padding:2px 8px;border-radius:8px;background:rgba(28,28,34,.85);font-weight:600}' +
            '.sf-menu{position:absolute;z-index:1;left:0;bottom:72px;width:236px;max-height:70%;overflow-y:auto;padding:6px;border-radius:20px;background:rgba(40,40,48,.97);border:.5px solid rgba(255,255,255,.12);box-shadow:0 6px 24px rgba(0,0,0,.45);display:none}' +
            '.sf-menu.sf-go{display:block}' +
            '.sf-row{display:flex;align-items:center;gap:14px;padding:10px 12px;border-radius:14px;font-size:14px;cursor:pointer}.sf-row:active{background:rgba(255,255,255,.1)}' +
            '.sf-row svg{flex:none;opacity:.9}.sf-lb{flex:1;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.sf-tr{flex:none;color:rgba(255,255,255,.62);font-variant-numeric:tabular-nums}' +
            '.sf-tr svg{display:block}.sf-sep{height:1px;margin:4px 10px;background:rgba(255,255,255,.12)}' +
            '.sf-head{display:flex;align-items:center;gap:10px;padding:6px 8px 8px;font-weight:700;font-size:14px;cursor:pointer}' +
            '.sf-sub{display:none}.sf-menu.sf-subon .sf-main{display:none}.sf-menu.sf-subon .sf-sub{display:block}' +
            '.sf-off{visibility:hidden}' +
            '.sf-flash{position:absolute;left:0;top:0;right:0;bottom:0;background:#fff;opacity:0;pointer-events:none;transition:opacity .35s}.sf-flash.sf-go{opacity:.7;transition:none}' +
            // Looks like the download button over a video, in the other top corner. The "all:unset" above needs beating.
            '.sf-l .sf-back{position:absolute!important;top:8px!important;left:8px!important;width:38px!important;height:38px!important;border-radius:19px!important;' +
              'background:rgba(18,18,24,.62)!important;backdrop-filter:blur(10px);-webkit-backdrop-filter:blur(10px);box-shadow:0 2px 10px rgba(0,0,0,.35)!important;' +
              'border:1px solid rgba(255,255,255,.22)!important;display:none!important}' +
            '.sf-site{background:transparent!important;pointer-events:none!important}.sf-site>*{display:none!important}.sf-l.sf-site>.sf-back{display:flex!important;pointer-events:auto}' +
            '.sf-l.sf-held{touch-action:none}.sf-l.sf-zoomed{cursor:grab}.sf-l.sf-zoomed.sf-pan{cursor:grabbing}' +
            '.sf-l .sf-zp{position:absolute!important;top:12px!important;left:50%!important;transform:translateX(-50%);width:auto!important;height:36px!important;padding:0 12px 0 14px!important;gap:8px;border-radius:18px!important;background:rgba(28,28,34,.85)!important;font-weight:700!important;font-size:14px!important;color:#fff!important;font-variant-numeric:tabular-nums;opacity:0;pointer-events:none;transition:opacity .2s}' +
            '.sf-l.sf-zoomed.sf-on .sf-zp,.sf-l.sf-zoomed.sf-zooming .sf-zp{opacity:1;pointer-events:auto}' +
            '.sf-mi{display:none}.sf-narrow .sf-mi,.sf-all .sf-mi{display:block}.sf-menu.sf-all{max-height:calc(100% - 16px)}.sf-narrow .sf-snap,.sf-narrow .sf-mute,.sf-narrow .sf-dl{display:none}' +
            '.sf-small .sf-d{display:none}.sf-small .sf-bar{left:6px;right:6px;bottom:6px}';
          function svg(p, s) { s = s || 24; return '<svg viewBox="0 0 24 24" width="' + s + '" height="' + s + '" fill="#fff"><path d="' + p + '"/></svg>'; }
          var P = {
            play: 'M8 5.14v13.72a1 1 0 0 0 1.52.85l10.6-6.86a1 1 0 0 0 0-1.7L9.52 4.29A1 1 0 0 0 8 5.14z',
            pause: 'M7 5h3a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H7a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1zm7 0h3a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1h-3a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z',
            vol: 'M3 10v4a1 1 0 0 0 1 1h3l4.3 3.6A1 1 0 0 0 13 18V6a1 1 0 0 0-1.7-.7L7 9H4a1 1 0 0 0-1 1zm13.5 2A4.5 4.5 0 0 0 14 8v8a4.5 4.5 0 0 0 2.5-4zM14 3.2v2.1a7 7 0 0 1 0 13.4v2.1a9 9 0 0 0 0-17.6z',
            mute: 'M3 10v4a1 1 0 0 0 1 1h3l4.3 3.6A1 1 0 0 0 13 18V6a1 1 0 0 0-1.7-.7L7 9H4a1 1 0 0 0-1 1zm13.6-1.4L15.2 10l2 2-2 2 1.4 1.4 2-2 2 2 1.4-1.4-2-2 2-2-1.4-1.4-2 2z',
            snap: 'M9 3 7.2 5H4a2 2 0 0 0-2 2v11a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V7a2 2 0 0 0-2-2h-3.2L15 3H9zm3 4.5a5 5 0 1 1 0 10 5 5 0 0 1 0-10zm0 2a3 3 0 1 0 0 6 3 3 0 0 0 0-6z',
            dl: 'M12 3a1 1 0 0 1 1 1v8.59l2.3-2.3a1 1 0 1 1 1.4 1.42l-4 4a1 1 0 0 1-1.4 0l-4-4a1 1 0 1 1 1.4-1.42l2.3 2.3V4a1 1 0 0 1 1-1zM5 18a1 1 0 0 1 1 1h12a1 1 0 1 1 0 2H6a2 2 0 0 1-2-2 1 1 0 0 1 1-1z',
            fs: 'M4 9V5a1 1 0 0 1 1-1h4v2H6v3H4zm11-5h4a1 1 0 0 1 1 1v4h-2V6h-3V4zM6 15v3h3v2H5a1 1 0 0 1-1-1v-4h2zm12 0h2v4a1 1 0 0 1-1 1h-4v-2h3v-3z',
            unfs: 'M7 4h2v4a1 1 0 0 1-1 1H4V7h3V4zm8 0h2v3h3v2h-4a1 1 0 0 1-1-1V4zM4 15h4a1 1 0 0 1 1 1v4H7v-3H4v-2zm11 1a1 1 0 0 1 1-1h4v2h-3v3h-2v-4z',
            more: 'M6 10a2 2 0 1 0 0 4 2 2 0 0 0 0-4zm6 0a2 2 0 1 0 0 4 2 2 0 0 0 0-4zm6 0a2 2 0 1 0 0 4 2 2 0 0 0 0-4z',
            fwd: 'M18 13a6 6 0 1 1-6-6v3l4-4-4-4v3a8 8 0 1 0 8 8h-2z',
            back: 'M6 13a6 6 0 1 0 6-6v3L8 6l4-4v3a8 8 0 1 1-8 8h2z',
            speed: 'M20.38 8.57l-1.23 1.85a8 8 0 0 1-.22 7.58H5.07A8 8 0 0 1 15.58 6.85l1.85-1.23A10 10 0 0 0 3.35 19a2 2 0 0 0 1.72 1h13.85a2 2 0 0 0 1.74-1 10 10 0 0 0-.27-10.44zm-9.79 6.84a2 2 0 0 0 2.83 0l5.66-8.49-8.49 5.66a2 2 0 0 0 0 2.83z',
            loop: 'M7 7h10v3l4-4-4-4v3H5v6h2V7zm10 10H7v-3l-4 4 4 4v-3h12v-6h-2v4z',
            zoom: 'M15.5 14h-.79l-.28-.27A6.47 6.47 0 0 0 16 9.5 6.5 6.5 0 1 0 9.5 16a6.47 6.47 0 0 0 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0a4.5 4.5 0 1 1 0-9 4.5 4.5 0 0 1 0 9zM10 7H9v2H7v1h2v2h1v-2h2V9h-2z',
            close: 'M19 6.41 17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z',
            check: 'M9 16.17 4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z',
            chev: 'M10 6 8.59 7.41 13.17 12l-4.58 4.59L10 18l6-6z',
            arrowBack: 'M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z',
            site: 'M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20zm-1 17.93A8 8 0 0 1 4 12c0-.62.08-1.21.21-1.79L9 15v1a2 2 0 0 0 2 2v1.93zm6.9-2.54A2 2 0 0 0 16 16h-1v-3a1 1 0 0 0-1-1H8v-2h2a1 1 0 0 0 1-1V7h2a2 2 0 0 0 2-2v-.41a7.98 7.98 0 0 1 2.9 12.8z'
          };
          function fmt(t) {
            if (!isFinite(t) || t < 0) t = 0;
            t = Math.floor(t);
            var h = Math.floor(t / 3600), m = Math.floor(t % 3600 / 60), s = t % 60;
            return (h ? h + ':' + (m < 10 ? '0' : '') : '') + m + ':' + (s < 10 ? '0' : '') + s;
          }
          function fsEl() { return document.fullscreenElement || document.webkitFullscreenElement; }
          /** What fills the screen right now holds this video, or is it. */
          function fills(v) { var f = fsEl(); return !!f && (f === v || f.contains(v)); }
          /** Where a video is on the screen, as if it wasn't zoomed. */
          function boxOf(v) {
            var r = v.getBoundingClientRect(), z = v.__sfZoom;
            if (!z || z.s === 1) return r;
            var w = r.width / z.s, h = r.height / z.s, x = r.left + r.width / 2 - z.x * w - w / 2, y = r.top + r.height / 2 - z.y * h - h / 2;
            return { left: x, top: y, right: x + w, bottom: y + h, width: w, height: h };
          }
          var snapWait = null, hideStyle = null;
          function addHideStyle() {
            if (hideStyle) return;
            hideStyle = document.createElement('style');
            hideStyle.textContent = '[data-sf-hide]{opacity:0!important;pointer-events:none!important}';
            (document.head || document.documentElement).appendChild(hideStyle);
          }
          var fsVideo = null, fsStyle = null;
          function toggleFull(v) {
            if (v.__sfZoom) v.__sfZoom.reset();
            if (fsEl()) { try { (document.exitFullscreen || document.webkitExitFullscreen).call(document); } catch (e) {} return; }
            var p = v.parentElement || v, req = p.requestFullscreen || p.webkitRequestFullscreen;
            if (!req) return;
            fsVideo = v; fsStyle = v.getAttribute('style');
            try { var pr = req.call(p); if (pr && pr.catch) pr.catch(function () {}); } catch (e) {}
          }
          function fullChanged() {
            items.forEach(function (it) { if (it.v.__sfZoom) it.v.__sfZoom.reset(); });
            if (!fsVideo) return;
            if (fsEl()) {
              fsVideo.style.setProperty('width', '100%', 'important');
              fsVideo.style.setProperty('height', '100%', 'important');
              fsVideo.style.setProperty('object-fit', 'contain', 'important');
            } else {
              if (fsStyle == null) fsVideo.removeAttribute('style'); else fsVideo.setAttribute('style', fsStyle);
              fsVideo = null;
            }
          }
          /**
           * Our own controls over a page's video, drawn like the app's player: a floating bar
           * with a frame strip timeline, a frame preview while you drag, and a hint in the middle.
           */
          function skin(v) {
            var L = document.createElement('div');
            L.className = 'sf-l';
            var strip = '';
            for (var i = 0; i < 10; i++) strip += '<canvas width="64" height="36"></canvas>';
            L.innerHTML = '<div class="sf-flash"></div><div class="sf-big">' + svg(P.play, 34) + '</div>' +
              '<div class="sf-hint"><span class="sf-hi"></span><b></b></div>' +
              '<div class="sf-prev"><canvas width="320" height="180"></canvas><span>0:00</span></div>' +
              // The menu: grouped rows with icons; speed opens its own small list.
              '<div class="sf-menu"><div class="sf-main">' +
              '<div class="sf-mi"><div class="sf-row" data-a="mute"><span class="sf-ic"></span><span class="sf-lb">Mute</span></div>' +
              '<div class="sf-row" data-a="snap">' + svg(P.snap, 20) + '<span class="sf-lb">Snap picture</span></div>' +
              '<div class="sf-row" data-a="dl">' + svg(P.dl, 20) + '<span class="sf-lb">Download video</span></div><div class="sf-sep"></div></div>' +
              '<div class="sf-row" data-a="speed">' + svg(P.speed, 20) + '<span class="sf-lb">Speed</span><span class="sf-tr sf-rate">1×</span>' + svg(P.chev, 18) + '</div>' +
              '<div class="sf-row" data-a="zoom">' + svg(P.zoom, 20) + '<span class="sf-lb">Zoom</span><span class="sf-tr sf-zm">Off</span></div>' +
              '<div class="sf-row" data-a="loop">' + svg(P.loop, 20) + '<span class="sf-lb">Loop</span><span class="sf-tr sf-loopck">' + svg(P.check, 18) + '</span></div>' +
              '<div class="sf-sep"></div>' +
              '<div class="sf-row" data-a="site">' + svg(P.site, 20) + '<span class="sf-lb">Show site player</span></div></div>' +
              '<div class="sf-sub"><div class="sf-head" data-a="main">' + svg(P.arrowBack, 20) + '<span>Speed</span></div>' +
              [0.25, 0.5, 0.75, 1, 1.25, 1.5, 1.75, 2].map(function (r) {
                return '<div class="sf-row" data-a="rate" data-s="' + r + '"><span class="sf-tr sf-ck">' + svg(P.check, 18) + '</span><span class="sf-lb">' + (r === 1 ? 'Normal' : r + '×') + '</span></div>';
              }).join('') + '</div></div><button class="sf-zp" aria-label="Show the whole picture"><span></span>' + svg(P.close, 16) + '</button><button class="sf-back" aria-label="Use Secur-ify controls">' + svg(P.play, 20) + '</button>' +
              '<div class="sf-bar"><button class="sf-play" aria-label="Play"></button><span class="sf-t">0:00</span>' +
              '<div class="sf-strip"><div class="sf-frames">' + strip + '</div><div class="sf-fill"></div><div class="sf-knob"></div></div>' +
              '<span class="sf-d">0:00</span>' +
              '<button class="sf-snap" aria-label="Snap picture">' + svg(P.snap, 22) + '</button>' +
              '<button class="sf-mute" aria-label="Mute"></button>' +
              '<button class="sf-dl" aria-label="Download video">' + svg(P.dl, 22) + '</button>' +
              '<button class="sf-fs" aria-label="Full screen"></button>' +
              '<button class="sf-more" aria-label="More">' + svg(P.more, 22) + '</button></div>';
            root.appendChild(L);
            function q(c) { return L.querySelector(c); }
            var play = q('.sf-play'), cur = q('.sf-t'), dur = q('.sf-d'), stripEl = q('.sf-strip'), fill = q('.sf-fill'), knob = q('.sf-knob'),
              frames = L.querySelectorAll('.sf-frames canvas'), mute = q('.sf-mute'), snapB = q('.sf-snap'), dl = q('.sf-dl'),
              full = q('.sf-fs'), moreB = q('.sf-more'), menu = q('.sf-menu'), hint = q('.sf-hint'), prev = q('.sf-prev'),
              prevC = prev.querySelector('canvas'), prevT = prev.querySelector('span'), flash = q('.sf-flash');
            var drawn = '', shownRate = -1;
            q('.sf-big').innerHTML = svg(P.play, 34);
            var hideT = 0, hintT = 0, tapT = 0, lastTap = 0, lastZone = 9, scrub = -1, sx = 0, sy = 0, seekAt = 0;
            var pv = null, pvSrc = '', framesDone = false, wantPrev = -1, busy = false, frameQ = [];
            function show() {
              L.classList.add('sf-on');
              clearTimeout(hideT);
              if (!v.paused && scrub < 0) hideT = setTimeout(hide, 3000);
            }
            // A mouse over the video brings the bar up, and it goes again once the mouse rests or leaves. Browsers also
            // tell of moves when only what's under the mouse changed, as when the bar goes, so the place has to differ.
            var mx = -1, my = -1;
            L.addEventListener('pointermove', function (e) {
              if (site || e.pointerType !== 'mouse' || (e.clientX === mx && e.clientY === my)) return;
              mx = e.clientX; my = e.clientY;
              show();
            });
            L.addEventListener('pointerleave', function (e) {
              if (site || e.pointerType !== 'mouse' || v.paused || scrub >= 0) return;
              clearTimeout(hideT); hideT = setTimeout(hide, 400);
            });
            // ---- Zoom: pinch, the wheel or the menu, and drag what's bigger than its place ----
            // The video itself is made bigger and cut off at its own edges, so the page around it stays as it is.
            // Its place is kept in shares of its size, which also fits once that changes. "scale" and "translate" go
            // on top of what the site does with "transform".
            var Z = { s: 1, x: 0, y: 0, reset: function () { cancelAnimationFrame(zAnim); zAnim = 0; zLeft = 0; zoomSet(1, 0, 0); } };
            v.__sfZoom = Z;
            var zWas = null, zOff = null, zAnim = 0, zLeft = 0, zAt = null, zT = 0;
            var Z_PROPS = ['scale', 'translate', 'clip-path', 'transition'];
            function zoomSet(s, x, y) {
              if (s < 1.01) { s = 1; x = 0; y = 0; }
              if (s === 1 && !zWas) return;
              if (!zWas) {
                zWas = Z_PROPS.map(function (p) { return [p, v.style.getPropertyValue(p), v.style.getPropertyPriority(p)]; });
                v.style.setProperty('transition', 'none', 'important');
                // How far its middle is from the spot it grows from, which a site can move: seen from what twice the size does.
                var a = v.getBoundingClientRect(); v.style.setProperty('scale', '2', 'important'); var b = v.getBoundingClientRect();
                zOff = { x: (b.left + b.right - a.left - a.right) / 2, y: (b.top + b.bottom - a.top - a.bottom) / 2 };
                v.style.setProperty('scale', '1', 'important');
              }
              var r = boxOf(v), m = (s - 1) / 2;
              x = Math.max(-m, Math.min(m, x)); y = Math.max(-m, Math.min(m, y));
              Z.s = s; Z.x = x; Z.y = y;
              if (s === 1) {
                zWas.forEach(function (p) { v.style.removeProperty(p[0]); if (p[1]) v.style.setProperty(p[0], p[1], p[2]); });
                zWas = null;
              } else {
                var cut = function (n) { return (Math.max(0, n) / s * 100).toFixed(3) + '%'; };
                v.style.setProperty('scale', String(s), 'important');
                v.style.setProperty('translate', (x * r.width + (1 - s) * zOff.x).toFixed(2) + 'px ' + (y * r.height + (1 - s) * zOff.y).toFixed(2) + 'px', 'important');
                v.style.setProperty('clip-path', 'inset(' + cut(m - y) + ' ' + cut(m + x) + ' ' + cut(m + y) + ' ' + cut(m - x) + ')', 'important');
              }
              var text = Math.round(s * 100) + '%';
              L.classList.toggle('sf-zoomed', s > 1); q('.sf-zp span').textContent = text; q('.sf-zm').textContent = s > 1 ? text : 'Off';
              held();
              L.classList.add('sf-zooming'); clearTimeout(zT); zT = setTimeout(function () { L.classList.remove('sf-zooming'); }, 1200);
            }
            /** While it's zoomed or fills the screen, every finger on it is for it, and none scrolls the page or pulls it down. */
            function held() {
              L.classList.toggle('sf-held', Z.s > 1 || fills(v));
              host.toggleAttribute('data-sf-zoomed', items.some(function (it) { return it.v.__sfZoom && it.v.__sfZoom.s > 1; }));
            }
            /** [by] times as big around a spot on the screen, moved along by [dx] and [dy]. */
            function zoomBy(by, px, py, dx, dy) {
              var r = boxOf(v), s = Math.max(1, Math.min(8, Z.s * by)), k = s / Z.s;
              var cx = (px - r.left) / r.width - 0.5, cy = (py - r.top) / r.height - 0.5;
              zoomSet(s < 1.01 && by <= 1 ? 1 : Math.max(s, 1.011), Z.x * k + cx * (1 - k) + dx / r.width, Z.y * k + cy * (1 - k) + dy / r.height);
            }
            /** Smoothly, [by] times as big or small in all. Turned on while it goes, the wheel adds to it. */
            function glideBy(by, px, py) {
              zLeft += Math.log(by); zAt = [px, py];
              if (zAnim) return;
              var last = performance.now();
              zAnim = requestAnimationFrame(function step(t) {
                var part = zLeft * (1 - Math.exp(-Math.min(50, Math.max(1, t - last)) / 60)); last = t;
                if (Math.abs(zLeft) < 0.004) part = zLeft;
                zLeft -= part;
                // At either end there's nothing left to do.
                if ((Z.s >= 8 && part > 0) || (Z.s === 1 && part < 0)) zLeft = part = 0;
                if (part) zoomBy(Math.exp(part), zAt[0], zAt[1], 0, 0);
                zAnim = zLeft ? requestAnimationFrame(step) : 0;
              });
            }
            function wholeAgain() { var r = boxOf(v); glideBy(1 / (Z.s * 1.02), r.left + r.width / 2, r.top + r.height / 2); }
            v.addEventListener('emptied', Z.reset);
            q('.sf-zp').addEventListener('click', function () { wholeAgain(); show(); });
            // With the page around it, the wheel is for the page until the picture is zoomed.
            L.addEventListener('wheel', function (e) {
              if (site || e.ctrlKey || (e.target.closest && e.target.closest('.sf-menu')) || !(Z.s > 1 || fills(v)) || !e.deltaY) return;
              e.preventDefault(); e.stopPropagation();
              glideBy(Math.exp(-Math.max(-1, Math.min(1, e.deltaY / (e.deltaMode ? 3 : 100))) * 0.2), e.clientX, e.clientY);
              show();
            }, { passive: false });
            /** The fingers on it, or the mouse's button, and whether they did more than tap. */
            var tips = new Map(), pinched = false, dragged = false;
            function onPicture(e) { return !site && !(e.target.closest && (e.target.closest('.sf-bar') || e.target.closest('.sf-menu') || e.target.closest('.sf-zp'))); }
            function middle() {
              var a = Array.from(tips.values()), x = 0, y = 0;
              a.forEach(function (p) { x += p.x / a.length; y += p.y / a.length; });
              return { x: x, y: y, far: a.length < 2 ? 0 : Math.hypot(a[0].x - a[1].x, a[0].y - a[1].y) };
            }
            L.addEventListener('pointerdown', function (e) {
              if (e.button > 0 || !onPicture(e)) return;
              if (e.isPrimary) { tips.clear(); pinched = dragged = false; }
              tips.set(e.pointerId, { x: e.clientX, y: e.clientY });
              if (tips.size > 1) { pinched = true; clearTimeout(tapT); zLeft = 0; }
              try { L.setPointerCapture(e.pointerId); } catch (x) {}
            });
            L.addEventListener('pointermove', function (e) {
              var p = tips.get(e.pointerId);
              if (!p) return;
              if (tips.size === 1 && !pinched && !dragged) {
                if (Z.s === 1 || Math.hypot(e.clientX - p.x, e.clientY - p.y) < 8) return;
                dragged = true; L.classList.add('sf-pan');
              }
              var was = middle(); p.x = e.clientX; p.y = e.clientY; var now = middle();
              if (Z.s === 1 && tips.size < 2) return;
              zoomBy(was.far > 10 && now.far > 10 ? now.far / was.far : 1, now.x, now.y, now.x - was.x, now.y - was.y);
            });
            function lift(e) { tips.delete(e.pointerId); if (!tips.size) L.classList.remove('sf-pan'); }
            L.addEventListener('pointercancel', lift);
            // Two fingers never scroll or zoom the page from here.
            ['touchstart', 'touchmove'].forEach(function (n) { L.addEventListener(n, function (e) { if (e.touches.length > 1 && !site && e.cancelable) e.preventDefault(); }, { passive: false }); });
            function hide() { if (scrub < 0 && !menu.classList.contains('sf-go')) L.classList.remove('sf-on'); }
            function showHint(p, text) {
              q('.sf-hi').innerHTML = svg(p, 24);
              hint.querySelector('b').textContent = text;
              hint.classList.add('sf-go');
              L.classList.add('sf-hinting');
              clearTimeout(hintT);
              hintT = setTimeout(function () { hint.classList.remove('sf-go'); L.classList.remove('sf-hinting'); }, 700);
            }
            function frac() {
              var d = v.duration;
              if (scrub >= 0) return scrub;
              return isFinite(d) && d > 0 ? Math.min(1, v.currentTime / d) : 0;
            }
            function update() {
              var d = v.duration;
              // Runs on every time update, so the buttons are only redrawn when they change.
              var muted = v.muted || v.volume === 0;
              var key = (v.paused ? 1 : 0) + ',' + (muted ? 1 : 0) + ',' + (fsEl() ? 1 : 0) + ',' + (on ? 1 : 0) + ',' + (v.loop ? 1 : 0);
              if (key !== drawn) {
                drawn = key;
                L.classList.toggle('sf-paused', v.paused);
                play.innerHTML = svg(v.paused ? P.play : P.pause, 24);
                mute.innerHTML = svg(muted ? P.mute : P.vol, 22);
                full.innerHTML = svg(fsEl() ? P.unfs : P.fs, 22);
                dl.style.display = on ? '' : 'none';
                q('.sf-row[data-a=dl]').style.display = on ? '' : 'none';
                var mr = q('.sf-row[data-a=mute]');
                mr.querySelector('.sf-ic').innerHTML = svg(muted ? P.vol : P.mute, 20);
                mr.querySelector('.sf-lb').textContent = muted ? 'Sound on' : 'Mute';
                q('.sf-loopck').classList.toggle('sf-off', !v.loop);
              }
              if (v.playbackRate !== shownRate) {
                shownRate = v.playbackRate;
                q('.sf-rate').textContent = shownRate === 1 ? 'Normal' : shownRate + '×';
                var cks = L.querySelectorAll('.sf-sub .sf-row');
                for (var ci = 0; ci < cks.length; ci++) cks[ci].querySelector('.sf-ck').classList.toggle('sf-off', parseFloat(cks[ci].getAttribute('data-s')) !== shownRate);
              }
              if (scrub < 0) cur.textContent = fmt(v.currentTime);
              dur.textContent = isFinite(d) ? fmt(d) : 'Live';
              var f = frac() * 100;
              fill.style.width = f + '%';
              knob.style.left = f + '%';
              if (!framesDone) startFrames();
            }
            ['play', 'pause', 'timeupdate', 'durationchange', 'volumechange', 'loadedmetadata', 'seeked', 'ratechange'].forEach(function (n) {
              v.addEventListener(n, function () { update(); if (n === 'play' || n === 'pause') show(); });
            });
            function toggle() { try { if (v.paused) { if (v.ended) v.currentTime = 0; var p = v.play(); if (p && p.catch) p.catch(function () {}); } else v.pause(); } catch (e) {} }
            function jump(d) {
              var t = v.currentTime + d;
              if (isFinite(v.duration)) t = Math.min(t, v.duration - 0.1);
              v.currentTime = Math.max(0, t);
              showHint(d > 0 ? P.fwd : P.back, (d > 0 ? '+' : '') + d + 's');
            }
            // Frames for the strip and the drag preview come from a second, silent copy of the
            // video, so they show only for plain video files (not streams) and only when turned on.
            function source() { var s = v.currentSrc || ''; return /^https?:/.test(s) ? s : ''; }
            function startFrames() {
              if (!peek || pv) return;
              var src = source(), d = v.duration;
              if (!src || !isFinite(d) || d <= 0) return;
              pv = document.createElement('video');
              pv.muted = true; pv.preload = 'auto'; pv.playsInline = true; pvSrc = src;
              pv.addEventListener('seeked', drawNext);
              pv.addEventListener('loadeddata', function () { pump(); });
              pv.src = src;
              for (var i = 0; i < 10; i++) frameQ.push(i);
            }
            function pump() {
              if (!pv || busy || pv.readyState < 1) return;
              var d = v.duration;
              if (!isFinite(d) || d <= 0) return;
              if (wantPrev >= 0) { busy = 'p'; pv.__p = wantPrev; wantPrev = -1; try { pv.currentTime = pv.__p; } catch (e) { busy = false; } return; }
              if (frameQ.length) { var i = frameQ.shift(); busy = 'f' + i; try { pv.currentTime = d * (2 * i + 1) / 20; } catch (e) { busy = false; } return; }
              framesDone = true;
            }
            function drawNext() {
              try {
                if (busy === 'p') prevC.getContext('2d').drawImage(pv, 0, 0, prevC.width, prevC.height);
                else if (busy) { var c = frames[+busy.slice(1)]; c.getContext('2d').drawImage(pv, 0, 0, c.width, c.height); }
              } catch (e) {}
              busy = false;
              pump();
            }
            function scrubAt(clientX, done) {
              var r = stripEl.getBoundingClientRect(), d = v.duration;
              var f = Math.max(0, Math.min(1, (clientX - r.left) / Math.max(1, r.width)));
              scrub = done ? -1 : f;
              if (isFinite(d) && d > 0) {
                var now = Date.now();
                if (done || now - seekAt > 90) { seekAt = now; v.currentTime = f * d; }
                cur.textContent = fmt(f * d);
                prevT.textContent = fmt(f * d);
                if (!done) {
                  var lr = L.getBoundingClientRect();
                  var x = r.left - lr.left + f * r.width;
                  prev.style.left = Math.max(8, Math.min(lr.width - 176, x - 84)) + 'px';
                  prev.style.display = 'flex';
                  prev.classList.toggle('sf-notime', !pv);
                  if (pv) { wantPrev = f * d; pump(); }
                }
              }
              fill.style.width = f * 100 + '%';
              knob.style.left = f * 100 + '%';
              if (done) prev.style.display = 'none';
              show();
            }
            function stop(e) { e.stopPropagation(); }
            ['pointerdown', 'mousedown', 'click', 'dblclick'].forEach(function (n) { L.addEventListener(n, stop); });
            L.addEventListener('touchstart', stop, { passive: true });
            L.addEventListener('pointerdown', function (e) { sx = e.clientX; sy = e.clientY; });
            L.addEventListener('pointerup', function (e) {
              if (e.button > 0) return;
              lift(e);
              if (pinched || dragged) return;
              if (e.target.closest && e.target.closest('.sf-zp')) return;
              if (e.target.closest && (e.target.closest('.sf-bar') || e.target.closest('.sf-menu')) && L.classList.contains('sf-on')) return;
              if (menu.classList.contains('sf-go')) { menu.classList.remove('sf-go'); show(); return; }
              if (Math.abs(e.clientX - sx) > 12 || Math.abs(e.clientY - sy) > 12) return;
              var r = L.getBoundingClientRect(), fx = (e.clientX - r.left) / Math.max(1, r.width), now = Date.now();
              var zone = fx < 0.34 ? -1 : (fx > 0.66 ? 1 : 0);
              if (zone !== 0 && zone === lastZone && now - lastTap < 320) {
                clearTimeout(tapT); lastTap = now; jump(zone * 10); return;
              }
              lastZone = zone; lastTap = now;
              if (zone === 0) { toggle(); show(); }
              else tapT = setTimeout(function () { if (L.classList.contains('sf-on')) hide(); else show(); }, 320);
            });
            L.addEventListener('contextmenu', function (e) {
              e.stopPropagation();
              if (e.pointerType === 'mouse') {
                e.preventDefault();
                if (site || (e.target.closest && e.target.closest('.sf-menu'))) return;
                var lr = L.getBoundingClientRect();
                openMenu({ x: e.clientX - lr.left, y: e.clientY - lr.top });
                return;
              }
              if (!on) return;
              e.preventDefault();
              var o = info(v); o.kind = 'hold'; post(o);
            });
            stripEl.addEventListener('pointerdown', function (e) {
              if (e.button > 0) return;
              e.stopPropagation();
              try { stripEl.setPointerCapture(e.pointerId); } catch (x) {}
              scrubAt(e.clientX, false);
            });
            stripEl.addEventListener('pointermove', function (e) { if (scrub >= 0) scrubAt(e.clientX, false); });
            stripEl.addEventListener('pointerup', function (e) { if (scrub >= 0) scrubAt(e.clientX, true); });
            stripEl.addEventListener('pointercancel', function () { scrub = -1; prev.style.display = 'none'; update(); });
            play.addEventListener('click', function () { toggle(); show(); });
            mute.addEventListener('click', function () {
              var m = !(v.muted || v.volume === 0);
              v.muted = m; if (!m && v.volume === 0) v.volume = 1;
              showHint(m ? P.mute : P.vol, m ? 'Muted' : 'Sound on');
              show();
            });
            full.addEventListener('click', function () { toggleFull(v); show(); });
            dl.addEventListener('click', function () { var o = info(v); o.kind = 'tap'; post(o); show(); });
            // Where the menu was asked for with a right click, or nothing when it's the button's.
            var spot = null;
            function putMenu() {
              var lr = L.getBoundingClientRect(), br = moreB.getBoundingClientRect(), mw = menu.offsetWidth || 180, mh = menu.offsetHeight;
              // At the mouse, or right above the button, kept inside the video.
              menu.style.left = Math.max(8, Math.min(lr.width - mw - 8, spot ? spot.x : br.right - lr.left - mw)) + 'px';
              menu.style.top = spot ? Math.max(8, Math.min(lr.height - mh - 8, spot.y)) + 'px' : 'auto';
              menu.style.bottom = spot ? 'auto' : Math.max(8, lr.bottom - br.top + 8) + 'px';
            }
            function openMenu(at) {
              spot = at;
              menu.classList.remove('sf-subon');
              // By the mouse it has everything, also what's on the bar.
              menu.classList.toggle('sf-all', !!at);
              menu.classList.add('sf-go');
              putMenu(); show();
            }
            moreB.addEventListener('click', function () {
              if (menu.classList.contains('sf-go') && !spot) { menu.classList.remove('sf-go', 'sf-subon'); show(); }
              else openMenu(null);
            });
            menu.addEventListener('click', function (e) {
              var row = e.target.closest ? e.target.closest('[data-a]') : null;
              if (!row) return;
              var a = row.getAttribute('data-a');
              if (a === 'speed') { menu.classList.add('sf-subon'); putMenu(); show(); return; }
              if (a === 'main') { menu.classList.remove('sf-subon'); putMenu(); show(); return; }
              menu.classList.remove('sf-go', 'sf-subon');
              if (a === 'site') { siteMode(true); return; }
              // On a narrow video these buttons live in this menu instead of the bar.
              if (a === 'mute' || a === 'snap' || a === 'dl') { (a === 'mute' ? mute : a === 'snap' ? snapB : dl).click(); return; }
              if (a === 'zoom') {
                var zr = boxOf(v), lr = L.getBoundingClientRect();
                if (Z.s > 1) wholeAgain();
                else glideBy(2, spot ? lr.left + spot.x : zr.left + zr.width / 2, spot ? lr.top + spot.y : zr.top + zr.height / 2);
              } else if (a === 'loop') { v.loop = !v.loop; showHint(P.loop, v.loop ? 'Loop on' : 'Loop off'); }
              else if (a === 'rate') { var r = parseFloat(row.getAttribute('data-s')); v.playbackRate = r; showHint(P.speed, r === 1 ? 'Normal speed' : r + '×'); }
              update(); show();
            });
            snapB.addEventListener('click', function () {
              show();
              if (prot || v.mediaKeys) { post({ kind: 'snapFail', why: 'drm' }); return; }
              try {
                var w = v.videoWidth, h = v.videoHeight;
                if (!w || !h) throw 0;
                var c = document.createElement('canvas');
                c.width = w; c.height = h;
                c.getContext('2d').drawImage(v, 0, 0, w, h);
                var data = c.toDataURL('image/jpeg', 0.92);
                post({ kind: 'snap', data: data, title: (document.title || '').slice(0, 80), t: v.currentTime });
                flash.classList.add('sf-go');
                setTimeout(function () { flash.classList.remove('sf-go'); }, 60);
                showHint(P.snap, 'Picture saved');
              } catch (e) {
                // The page can't read video from another site, so the app copies the screen at the video instead.
                var r = boxOf(v), vw = v.videoWidth, vh = v.videoHeight, x = r.left, y = r.top, w = r.width, h = r.height;
                if (vw && vh && Z.s === 1) {
                  var k = Math.min(r.width / vw, r.height / vh);
                  w = vw * k; h = vh * k; x = r.left + (r.width - w) / 2; y = r.top + (r.height - h) / 2;
                }
                L.style.visibility = 'hidden';
                var back = setTimeout(function () { L.style.visibility = ''; }, 1500);
                snapWait = function (ok) {
                  clearTimeout(back);
                  L.style.visibility = '';
                  if (ok) {
                    flash.classList.add('sf-go');
                    setTimeout(function () { flash.classList.remove('sf-go'); }, 60);
                    showHint(P.snap, 'Picture saved');
                  }
                };
                post({ kind: 'snapScreen', x: x, y: y, w: w, h: h, dpr: window.devicePixelRatio || 1,
                  title: (document.title || '').slice(0, 80), t: v.currentTime });
              }
            });
            // The site's own player buttons sit on top of the video; they're hidden while ours show.
            var site = false, hidden = [];
            function hideSite() {
              if (site) return;
              var r = boxOf(v);
              if (!r.width || !r.height) return;
              var a = v, steps = 0;
              while (a.parentElement && steps < 6) {
                var p = a.parentElement, pr = p.getBoundingClientRect();
                // Only containers about the size of the video: the player, not the page.
                if (pr.width > r.width * 1.25 + 40 || pr.height > r.height * 1.35 + 80) break;
                for (var i = 0; i < p.children.length; i++) {
                  var c = p.children[i];
                  if (c === a || c.hasAttribute('data-sf-hide') || c.tagName === 'SF-VIDEO-TOOLS') continue;
                  var cr = c.getBoundingClientRect();
                  if (!cr.width || !cr.height) continue;
                  var ox = Math.min(cr.right, r.right) - Math.max(cr.left, r.left), oy = Math.min(cr.bottom, r.bottom) - Math.max(cr.top, r.top);
                  if (ox > 0 && oy > 0) { c.setAttribute('data-sf-hide', ''); hidden.push(c); }
                }
                a = p; steps++;
              }
            }
            function showSite() {
              for (var i = 0; i < hidden.length; i++) { try { hidden[i].removeAttribute('data-sf-hide'); } catch (e) {} }
              hidden = [];
            }
            function siteMode(on2) {
              site = on2;
              Z.reset();
              L.classList.toggle('sf-site', on2);
              if (on2) { showSite(); if (v.__sfControls) v.controls = true; }
              else { if (v.__sfControls) v.controls = false; hideSite(); update(); show(); }
            }
            q('.sf-back').addEventListener('click', function () { siteMode(false); });
            update();
            return {
              el: L,
              fits: function (r) {
                if (!(r.width >= 200 && r.height >= 110)) return false;
                // Muted looping clips without controls are decoration, not something to watch.
                if (v.muted && v.loop && !v.controls && !L.__used && !fills(v)) return false;
                return true;
              },
              place: function (r) {
                L.style.transform = 'translate(' + Math.round(r.left) + 'px,' + Math.round(r.top) + 'px)';
                L.style.width = Math.round(r.width) + 'px';
                L.style.height = Math.round(r.height) + 'px';
                // Narrow videos keep play, times, the timeline, full screen and the menu on the
                // bar; the other buttons move into the menu so the timeline stays usable.
                L.classList.toggle('sf-narrow', r.width < 640);
                L.classList.toggle('sf-small', r.width < 380);
                if (!site) hideSite();
                held();
                if (L.style.display !== 'block') {
                  L.style.display = 'block';
                  L.__used = true;
                  // The page's own controls would sit under ours, so they go away while ours are on.
                  if (v.controls && !site) { v.controls = false; v.__sfControls = true; }
                  update();
                  if (v.paused) show();
                }
              },
              hide: function () {
                if (L.style.display === 'none') return;
                L.style.display = 'none';
                Z.reset();
                menu.classList.remove('sf-go', 'sf-subon');
                showSite();
                if (v.__sfControls) { v.controls = true; v.__sfControls = false; }
              },
              remove: function () { Z.reset(); held(); try { L.remove(); } catch (e) {} showSite(); if (v.__sfControls) v.controls = true; if (pv) { try { pv.removeAttribute('src'); pv.load(); } catch (e) {} } }
            };
          }
          function place() {
            pending = 0;
            var inFull = !!(document.fullscreenElement || document.webkitFullscreenElement);
            for (var i = 0; i < items.length; i++) {
              var it = items[i], r = boxOf(it.v);
              var seen = it.v.isConnected && r.bottom > 40 && r.top < innerHeight - 40 && r.right > 40 && r.left < innerWidth;
              var skinned = false, ours = ctl && (!only || fills(it.v));
              // Made when it's first needed, so a page of videos that never fill the screen costs nothing.
              if (ours && seen && !it.s) it.s = skin(it.v);
              if (it.s) {
                if (ours && seen && it.s.fits(r)) { it.s.place(r); skinned = true; } else it.s.hide();
              }
              if (it.b) {
                var show = seen && !skinned && r.width >= 120 && r.height >= 68 && !(inFull && !full);
                if (show) {
                  var x = Math.min(r.right, innerWidth) - 46, y = Math.max(r.top, 0) + 8;
                  it.b.style.transform = 'translate(' + Math.round(x) + 'px,' + Math.round(y) + 'px)';
                  it.b.style.display = 'flex';
                } else {
                  it.b.style.display = 'none';
                }
              }
            }
          }
          function schedule() { if (!pending && items.length) pending = requestAnimationFrame(place); }
          function scan() {
            if (!host) return;
            var fs = document.fullscreenElement || document.webkitFullscreenElement;
            var parent = fs && fs.tagName !== 'VIDEO' ? fs : document.documentElement;
            if (host.parentNode !== parent) { try { parent.appendChild(host); } catch (e) {} }
            // A site that fills the screen with the bare video leaves no room beside it: nothing goes over that
            // but what Android draws on top of everything, which a popover is.
            try {
              var bare = ctl && !!fs && fs.tagName === 'VIDEO' && !!host.showPopover;
              if (bare && !host.hasAttribute('popover')) { host.setAttribute('popover', 'manual'); host.showPopover(); }
              else if (!bare && host.hasAttribute('popover')) { host.hidePopover(); host.removeAttribute('popover'); }
            } catch (e) {}
            var vs = document.querySelectorAll('video');
            items = items.filter(function (it) {
              if (it.v.isConnected) return true;
              try { if (it.b) it.b.remove(); } catch (e) {}
              if (it.s) it.s.remove();
              return false;
            });
            for (var i = 0; i < vs.length; i++) {
              var known = false;
              for (var k = 0; k < items.length; k++) if (items[k].v === vs[i]) { known = true; break; }
              if (!known) items.push({ v: vs[i], b: (on && button) ? make(vs[i]) : null, s: null });
            }
            schedule();
          }
          function start() {
            // The app can answer before the page has anything in it.
            if (!document.documentElement) { document.addEventListener('DOMContentLoaded', start); return; }
            if (ctl) addHideStyle();
            if (host) return;
            host = document.createElement('sf-video-tools');
            host.style.cssText = 'all:initial;position:fixed;left:0;top:0;width:0;height:0;z-index:2147483647;pointer-events:none;';
            root = host.attachShadow({ mode: 'closed' });
            var st = document.createElement('style');
            st.textContent = CSS;
            root.appendChild(st);
            document.documentElement.appendChild(host);
            window.addEventListener('scroll', schedule, true);
            window.addEventListener('resize', schedule, true);
            document.addEventListener('fullscreenchange', function () { fullChanged(); scan(); });
            document.addEventListener('webkitfullscreenchange', function () { fullChanged(); scan(); });
            if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', scan);
            scan();
            // Looks again only when the page adds or removes something, a moment later.
            new MutationObserver(function () { if (!scanSoon) scanSoon = setTimeout(function () { scanSoon = 0; scan(); }, 400); })
              .observe(document.documentElement, { childList: true, subtree: true });
          }
          bridge.onmessage = function (ev) {
            try {
              var o = JSON.parse(ev.data);
              if (o.snapDone !== undefined) { if (snapWait) { var f = snapWait; snapWait = null; f(!!o.snapDone); } return; }
              if (o.split !== undefined && o.on === undefined) { split = !!o.split; if (!split && fake) fakeOff(true); return; }
              if (o.paneFull !== undefined) {
                if (!o.paneFull) fakeOff(false);
                else if (!fake && window === window.top) fakeOn(pickTarget(), false);
                return;
              }
              on = !!o.on; button = !!o.button; full = !!o.full; ctl = !!o.ctl; only = !!o.only; peek = !!o.peek; split = !!o.split;
              if ((on && button) || ctl) start();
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
     * Ad hiding: asks the app for the site's hiding rules, then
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
