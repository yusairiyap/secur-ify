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
          var on = false, button = false, full = false, prot = false, ctl = false, peek = false;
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
          var CSS = '.sf-l{position:fixed;left:0;top:0;display:none;box-sizing:border-box;pointer-events:auto;touch-action:pan-x pan-y pinch-zoom;font:500 12px system-ui,sans-serif;color:#fff;-webkit-tap-highlight-color:transparent;user-select:none;-webkit-user-select:none;overflow:hidden}' +
            '.sf-l button{all:unset;display:flex;align-items:center;justify-content:center;width:34px;height:34px;flex:none;border-radius:17px;cursor:pointer}' +
            '.sf-l button:active{background:rgba(255,255,255,.2)}' +
            '.sf-mid{position:absolute;left:0;top:0;right:0;bottom:0;display:flex;align-items:center;justify-content:center;pointer-events:none;opacity:0;transition:opacity .2s}' +
            '.sf-big{width:62px!important;height:62px!important;border-radius:31px!important;background:rgba(18,18,24,.55);backdrop-filter:blur(8px);-webkit-backdrop-filter:blur(8px)}' +
            '.sf-bar{position:absolute;left:0;right:0;bottom:0;padding:24px 6px 4px;background:linear-gradient(rgba(0,0,0,0),rgba(0,0,0,.75));opacity:0;transform:translateY(8px);transition:opacity .2s,transform .2s;pointer-events:none}' +
            '.sf-on .sf-bar,.sf-on .sf-mid,.sf-paused .sf-mid{opacity:1;transform:none}' +
            '.sf-on .sf-bar{pointer-events:auto}' +
            '.sf-row{display:flex;align-items:center;gap:1px}' +
            '.sf-t,.sf-d{flex:none;min-width:36px;text-align:center;font-variant-numeric:tabular-nums;text-shadow:0 1px 2px #000}' +
            '.sf-seek{flex:1;min-width:30px;accent-color:#8ab4ff;height:22px;margin:0 4px;cursor:pointer}' +
            '.sf-rip{position:absolute;top:0;bottom:0;width:36%;display:flex;align-items:center;justify-content:center;font:700 15px system-ui,sans-serif;opacity:0;transition:opacity .3s;pointer-events:none;background:rgba(255,255,255,.14)}' +
            '.sf-rl{left:0;border-radius:0 50% 50% 0/0 50% 50% 0}.sf-rr{right:0;border-radius:50% 0 0 50%/50% 0 0 50%}' +
            '.sf-rip.sf-go{opacity:1;transition:none}' +
            '.sf-peek{position:absolute;bottom:44px;left:0;display:none;flex-direction:column;align-items:center;transform:translateX(-50%);pointer-events:none}' +
            '.sf-peek video{width:160px;height:90px;object-fit:cover;border-radius:8px;border:2px solid #fff;background:#000;display:block;margin-bottom:4px}' +
            '.sf-peek span{background:rgba(0,0,0,.72);padding:2px 7px;border-radius:7px}' +
            '.sf-flash{position:absolute;left:0;top:0;right:0;bottom:0;background:#fff;opacity:0;pointer-events:none;transition:opacity .35s}' +
            '.sf-flash.sf-go{opacity:.7;transition:none}' +
            '.sf-small .sf-t,.sf-small .sf-d,.sf-small .sf-snap{display:none}';
          function svg(p) { return '<svg viewBox="0 0 24 24" width="22" height="22" fill="#fff"><path d="' + p + '"/></svg>'; }
          var I = {
            play: svg('M8 5.14v13.72a1 1 0 0 0 1.52.85l10.6-6.86a1 1 0 0 0 0-1.7L9.52 4.29A1 1 0 0 0 8 5.14z'),
            pause: svg('M7 5h3a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H7a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1zm7 0h3a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1h-3a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z'),
            vol: svg('M3 10v4a1 1 0 0 0 1 1h3l4.3 3.6A1 1 0 0 0 13 18V6a1 1 0 0 0-1.7-.7L7 9H4a1 1 0 0 0-1 1zm13.5 2A4.5 4.5 0 0 0 14 8v8a4.5 4.5 0 0 0 2.5-4zM14 3.2v2.1a7 7 0 0 1 0 13.4v2.1a9 9 0 0 0 0-17.6z'),
            mute: svg('M3 10v4a1 1 0 0 0 1 1h3l4.3 3.6A1 1 0 0 0 13 18V6a1 1 0 0 0-1.7-.7L7 9H4a1 1 0 0 0-1 1zm13.6-1.4L15.2 10l2 2-2 2 1.4 1.4 2-2 2 2 1.4-1.4-2-2 2-2-1.4-1.4-2 2z'),
            snap: svg('M9 3 7.2 5H4a2 2 0 0 0-2 2v11a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V7a2 2 0 0 0-2-2h-3.2L15 3H9zm3 4.5a5 5 0 1 1 0 10 5 5 0 0 1 0-10zm0 2a3 3 0 1 0 0 6 3 3 0 0 0 0-6z'),
            dl: svg('M12 3a1 1 0 0 1 1 1v8.59l2.3-2.3a1 1 0 1 1 1.4 1.42l-4 4a1 1 0 0 1-1.4 0l-4-4a1 1 0 1 1 1.4-1.42l2.3 2.3V4a1 1 0 0 1 1-1zM5 18a1 1 0 0 1 1 1h12a1 1 0 1 1 0 2H6a2 2 0 0 1-2-2 1 1 0 0 1 1-1z'),
            fs: svg('M4 9V5a1 1 0 0 1 1-1h4v2H6v3H4zm11-5h4a1 1 0 0 1 1 1v4h-2V6h-3V4zM6 15v3h3v2H5a1 1 0 0 1-1-1v-4h2zm12 0h2v4a1 1 0 0 1-1 1h-4v-2h3v-3z'),
            unfs: svg('M7 4h2v4a1 1 0 0 1-1 1H4V7h3V4zm8 0h2v3h3v2h-4a1 1 0 0 1-1-1V4zM4 15h4a1 1 0 0 1 1 1v4H7v-3H4v-2zm11 1a1 1 0 0 1 1-1h4v2h-3v3h-2v-4z')
          };
          function fmt(t) {
            if (!isFinite(t) || t < 0) t = 0;
            t = Math.floor(t);
            var h = Math.floor(t / 3600), m = Math.floor(t % 3600 / 60), s = t % 60;
            return (h ? h + ':' + (m < 10 ? '0' : '') : '') + m + ':' + (s < 10 ? '0' : '') + s;
          }
          function fsEl() { return document.fullscreenElement || document.webkitFullscreenElement; }
          var fsVideo = null, fsStyle = null;
          function toggleFull(v) {
            if (fsEl()) { try { (document.exitFullscreen || document.webkitExitFullscreen).call(document); } catch (e) {} return; }
            var p = v.parentElement || v, req = p.requestFullscreen || p.webkitRequestFullscreen;
            if (!req) return;
            fsVideo = v; fsStyle = v.getAttribute('style');
            try { var pr = req.call(p); if (pr && pr.catch) pr.catch(function () {}); } catch (e) {}
          }
          function fullChanged() {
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
          /** Our own controls over a page's video: tap the middle to play or pause, double tap a side to skip 10 seconds. */
          function skin(v) {
            var L = document.createElement('div');
            L.className = 'sf-l';
            L.innerHTML = '<div class="sf-flash"></div><div class="sf-rip sf-rl"></div><div class="sf-rip sf-rr"></div>' +
              '<div class="sf-mid"><button class="sf-big" tabindex="-1"></button></div>' +
              '<div class="sf-bar"><div class="sf-peek"></div><div class="sf-row">' +
              '<button class="sf-play" aria-label="Play"></button><span class="sf-t">0:00</span>' +
              '<input class="sf-seek" type="range" min="0" max="1000" step="1" value="0" aria-label="Seek">' +
              '<span class="sf-d">0:00</span><button class="sf-mute" aria-label="Mute"></button>' +
              '<button class="sf-snap" aria-label="Snap picture">' + I.snap + '</button>' +
              '<button class="sf-dl" aria-label="Download video">' + I.dl + '</button>' +
              '<button class="sf-fs" aria-label="Full screen"></button></div></div>';
            root.appendChild(L);
            function q(c) { return L.querySelector(c); }
            var big = q('.sf-big'), play = q('.sf-play'), cur = q('.sf-t'), dur = q('.sf-d'), seek = q('.sf-seek'),
              mute = q('.sf-mute'), snapB = q('.sf-snap'), dl = q('.sf-dl'), full = q('.sf-fs'), peekBox = q('.sf-peek'),
              ripL = q('.sf-rl'), ripR = q('.sf-rr'), flash = q('.sf-flash');
            var hideT = 0, tapT = 0, lastTap = 0, lastZone = 9, acc = 0, accT = 0, scrubbing = false, sx = 0, sy = 0, pv = null, pvAt = 0;
            function show() {
              L.classList.add('sf-on');
              clearTimeout(hideT);
              if (!v.paused) hideT = setTimeout(hide, 3000);
            }
            function hide() { if (!scrubbing) L.classList.remove('sf-on'); }
            function update() {
              var d = v.duration;
              L.classList.toggle('sf-paused', v.paused);
              play.innerHTML = v.paused ? I.play : I.pause;
              big.innerHTML = v.paused ? I.play : I.pause;
              mute.innerHTML = (v.muted || v.volume === 0) ? I.mute : I.vol;
              full.innerHTML = fsEl() ? I.unfs : I.fs;
              dl.style.display = on ? '' : 'none';
              cur.textContent = fmt(v.currentTime);
              dur.textContent = isFinite(d) ? fmt(d) : 'Live';
              if (!scrubbing && isFinite(d) && d > 0) seek.value = Math.round(v.currentTime / d * 1000);
            }
            ['play', 'pause', 'timeupdate', 'durationchange', 'volumechange', 'loadedmetadata', 'seeked'].forEach(function (n) {
              v.addEventListener(n, function () { update(); if (n === 'play' || n === 'pause') show(); });
            });
            function toggle() { try { if (v.paused) { var p = v.play(); if (p && p.catch) p.catch(function () {}); } else v.pause(); } catch (e) {} }
            function skip(d) {
              var now = Date.now();
              acc = (now - accT < 900 && (acc > 0) === (d > 0)) ? acc + d : d;
              accT = now;
              var t = v.currentTime + d;
              if (isFinite(v.duration)) t = Math.min(t, v.duration - 0.1);
              v.currentTime = Math.max(0, t);
              var r = d < 0 ? ripL : ripR;
              r.textContent = (acc > 0 ? '+' : '\u2212') + Math.abs(acc) + 's';
              r.classList.add('sf-go');
              clearTimeout(r.__t);
              r.__t = setTimeout(function () { r.classList.remove('sf-go'); }, 450);
            }
            function stop(e) { e.stopPropagation(); }
            ['pointerdown', 'mousedown', 'click', 'dblclick'].forEach(function (n) { L.addEventListener(n, stop); });
            L.addEventListener('touchstart', stop, { passive: true });
            L.addEventListener('pointerdown', function (e) { sx = e.clientX; sy = e.clientY; });
            L.addEventListener('pointerup', function (e) {
              if (e.target.closest && e.target.closest('.sf-bar') && L.classList.contains('sf-on')) return;
              if (Math.abs(e.clientX - sx) > 12 || Math.abs(e.clientY - sy) > 12) return;
              var r = L.getBoundingClientRect(), fx = (e.clientX - r.left) / Math.max(1, r.width), now = Date.now();
              var zone = fx < 0.34 ? -1 : (fx > 0.66 ? 1 : 0);
              if (zone !== 0 && zone === lastZone && now - lastTap < 320) {
                clearTimeout(tapT); lastTap = now; skip(zone * 10); return;
              }
              lastZone = zone; lastTap = now;
              if (zone === 0) { toggle(); show(); }
              else tapT = setTimeout(function () { if (L.classList.contains('sf-on')) hide(); else show(); }, 320);
            });
            L.addEventListener('contextmenu', function (e) {
              e.stopPropagation();
              if (!on) return;
              e.preventDefault();
              var o = info(v); o.kind = 'hold'; post(o);
            });
            play.addEventListener('click', function () { toggle(); show(); });
            mute.addEventListener('click', function () { v.muted = !(v.muted || v.volume === 0); if (!v.muted && v.volume === 0) v.volume = 1; show(); });
            full.addEventListener('click', function () { toggleFull(v); show(); });
            dl.addEventListener('click', function () { var o = info(v); o.kind = 'tap'; post(o); show(); });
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
              } catch (e) { post({ kind: 'snapFail', why: 'blocked' }); }
            });
            function peekAt(frac) {
              var d = v.duration;
              if (!isFinite(d) || d <= 0) return;
              var t = frac * d;
              peekBox.style.display = 'flex';
              var sr = seek.getBoundingClientRect(), br = peekBox.parentNode.getBoundingClientRect();
              var x = sr.left - br.left + frac * sr.width;
              x = Math.max(86, Math.min(br.width - 86, x));
              peekBox.style.left = x + 'px';
              var src = v.currentSrc || '';
              if (peek && /^https?:/.test(src)) {
                if (!pv || pv.__src !== src) {
                  pv = document.createElement('video');
                  pv.muted = true; pv.preload = 'auto'; pv.playsInline = true; pv.src = src; pv.__src = src;
                  peekBox.innerHTML = ''; peekBox.appendChild(pv); peekBox.appendChild(document.createElement('span'));
                }
                var now = Date.now();
                if (now - pvAt > 120) { pvAt = now; try { pv.currentTime = t; } catch (e) {} }
              } else if (!peekBox.lastChild || peekBox.firstChild.tagName !== 'SPAN') {
                peekBox.innerHTML = '<span></span>';
              }
              peekBox.lastChild.textContent = fmt(t);
            }
            seek.addEventListener('pointerdown', function (e) { e.stopPropagation(); scrubbing = true; show(); });
            seek.addEventListener('input', function () { scrubbing = true; peekAt(seek.value / 1000); cur.textContent = fmt(seek.value / 1000 * (v.duration || 0)); show(); });
            seek.addEventListener('change', function () {
              var d = v.duration;
              if (isFinite(d) && d > 0) v.currentTime = seek.value / 1000 * d;
              scrubbing = false;
              peekBox.style.display = 'none';
              show();
            });
            update();
            return {
              el: L,
              fits: function (r) {
                if (!(r.width >= 200 && r.height >= 110)) return false;
                // Muted looping clips without controls are decoration, not something to watch.
                if (v.muted && v.loop && !v.controls && !L.__used) return false;
                return true;
              },
              place: function (r) {
                L.style.transform = 'translate(' + Math.round(r.left) + 'px,' + Math.round(r.top) + 'px)';
                L.style.width = Math.round(r.width) + 'px';
                L.style.height = Math.round(r.height) + 'px';
                L.classList.toggle('sf-small', r.width < 340);
                if (L.style.display !== 'block') {
                  L.style.display = 'block';
                  L.__used = true;
                  // The page's own controls would sit under ours, so they go away while ours are on.
                  if (v.controls) { v.controls = false; v.__sfControls = true; }
                  update();
                  if (v.paused) show();
                }
              },
              hide: function () { L.style.display = 'none'; },
              remove: function () { try { L.remove(); } catch (e) {} if (v.__sfControls) v.controls = true; }
            };
          }
          function place() {
            pending = 0;
            var inFull = !!(document.fullscreenElement || document.webkitFullscreenElement);
            for (var i = 0; i < items.length; i++) {
              var it = items[i], r = it.v.getBoundingClientRect();
              var seen = it.v.isConnected && r.bottom > 40 && r.top < innerHeight - 40 && r.right > 40 && r.left < innerWidth;
              var skinned = false;
              if (it.s) {
                if (seen && it.s.fits(r)) { it.s.place(r); skinned = true; } else it.s.hide();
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
          function schedule() { if (!pending) pending = requestAnimationFrame(place); }
          function scan() {
            if (!host) return;
            var fs = document.fullscreenElement || document.webkitFullscreenElement;
            var parent = fs && fs.tagName !== 'VIDEO' ? fs : document.documentElement;
            if (host.parentNode !== parent) { try { parent.appendChild(host); } catch (e) {} }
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
              if (!known) items.push({ v: vs[i], b: (on && button) ? make(vs[i]) : null, s: ctl ? skin(vs[i]) : null });
            }
            schedule();
          }
          function start() {
            if (host) return;
            if (!document.documentElement) { document.addEventListener('DOMContentLoaded', start); return; }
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
            setInterval(scan, 1200);
          }
          bridge.onmessage = function (ev) {
            try {
              var o = JSON.parse(ev.data);
              on = !!o.on; button = !!o.button; full = !!o.full; ctl = !!o.ctl; peek = !!o.peek;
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
