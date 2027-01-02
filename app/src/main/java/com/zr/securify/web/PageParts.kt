package com.zr.securify.web

/**
 * Parts of the page script in [TabHolder.MOUSE_SCRIPT] that do nothing until they're needed. They share its `send`,
 * `link` and `path`, and the page can't reach them. Test them with tools/shims/pins.cjs.
 */
object PageParts {
    /**
     * The middle button scrolls the page along with the mouse, like in a desktop browser: click once and move, or hold
     * it and let go. A sheet over the page takes the mouse meanwhile, so nothing under it lights up or opens.
     */
    val GLIDE = """
        var glides = false, gliding = null, glidAt = 0;
        function glided(e) { return e.timeStamp - glidAt < 900; }
        function room(n, across) {
          var far = across ? n.scrollWidth - n.clientWidth : n.scrollHeight - n.clientHeight;
          if (far < 2) return false;
          var o = getComputedStyle(n)[across ? 'overflowX' : 'overflowY'];
          return n === (document.scrollingElement || document.documentElement) ? o !== 'hidden' : /auto|scroll|overlay/.test(o);
        }
        function glide(e) {
          if (gliding) { e.preventDefault(); e.stopPropagation(); gliding.stop(); glidAt = e.timeStamp; return; }
          if (!glides || !e.isTrusted || e.ctrlKey || e.shiftKey || e.altKey || link(e)) return;
          var n = path(e)[0], top = document.scrollingElement || document.documentElement, down = null, side = null;
          if (n && n.nodeType !== 1) n = n.parentElement;
          for (; n; n = n.parentElement || (n.getRootNode() instanceof ShadowRoot ? n.getRootNode().host : null)) {
            if (n === top || n === document.body) continue;
            if (!down && room(n, false)) down = n;
            if (!side && room(n, true)) side = n;
          }
          if (!down && room(top, false)) down = top;
          if (!side && room(top, true)) side = top;
          if (!down && !side) return;
          e.preventDefault();
          glidAt = e.timeStamp;
          var k = window.visualViewport ? 1 / visualViewport.scale : 1;
          var host = document.createElement('div'), root = host.attachShadow({ mode: 'closed' }), mark = document.createElement('div');
          host.style.cssText = 'all:initial;position:fixed;inset:0;z-index:2147483647;cursor:all-scroll;touch-action:none';
          mark.style.cssText = 'position:absolute;left:' + e.clientX + 'px;top:' + e.clientY + 'px;width:36px;height:36px;margin:-18px;box-sizing:border-box;border-radius:50%;background:rgba(255,255,255,.92);border:1px solid rgba(0,0,0,.35);box-shadow:0 2px 8px rgba(0,0,0,.3);transform:scale(' + k + ')';
          var ns = 'http://www.w3.org/2000/svg', svg = document.createElementNS(ns, 'svg'), p = document.createElementNS(ns, 'path');
          svg.setAttribute('viewBox', '0 0 34 34'); svg.style.cssText = 'display:block;width:34px;height:34px';
          p.setAttribute('d', 'M17 15a2 2 0 1 0 .01 0z' + (down ? 'M17 4l4.5 5.5h-9zM17 30l4.5-5.5h-9z' : '') + (side ? 'M4 17l5.5 4.5v-9zM30 17l-5.5 4.5v-9z' : ''));
          p.setAttribute('fill', '#333'); svg.appendChild(p); mark.appendChild(svg); root.appendChild(mark);
          document.documentElement.appendChild(host);
          var x = e.clientX, y = e.clientY, sx = x, sy = y, restX = 0, restY = 0, last = 0, began = performance.now(), on = true;
          // Near the middle it rests. Further out it's faster, and more so the further it is.
          function speed(d) { var a = Math.abs(d) / k - 14; return a <= 0 ? 0 : (d < 0 ? -1 : 1) * Math.min(Math.pow(a, 1.4) * 2.4, 9000) * k; }
          function step(t) {
            if (!on) return;
            var dt = last ? Math.min(t - last, 50) / 1000 : 0; last = t;
            restX += speed(x - sx) * dt; restY += speed(y - sy) * dt;
            var ix = Math.trunc(restX), iy = Math.trunc(restY);
            if (iy && down) down.scrollBy({ top: iy, left: 0, behavior: 'instant' });
            if (ix && side) side.scrollBy({ left: ix, top: 0, behavior: 'instant' });
            restX -= ix; restY -= iy;
            requestAnimationFrame(step);
          }
          function move(v) { x = v.clientX; y = v.clientY; }
          function up(v) { if (v.button === 1 && (performance.now() - began > 350 || Math.abs(v.clientX - sx) + Math.abs(v.clientY - sy) > 16)) { glidAt = v.timeStamp; stop(); } }
          function stop() {
            if (!on) return;
            on = false; gliding = null; host.remove();
            window.removeEventListener('pointermove', move, true); window.removeEventListener('pointerup', up, true);
            window.removeEventListener('pointerdown', press, true); window.removeEventListener('keydown', stop, true);
            window.removeEventListener('wheel', stop, true); window.removeEventListener('blur', stop);
          }
          // Any click ends it, and is for nothing else.
          function press(v) { if (v.button === 1) return; v.preventDefault(); v.stopPropagation(); eat('click'); eat('contextmenu'); stop(); }
          function eat(what) {
            function no(v) { v.preventDefault(); v.stopPropagation(); }
            window.addEventListener(what, no, true); setTimeout(function () { window.removeEventListener(what, no, true); }, 400);
          }
          window.addEventListener('pointermove', move, true); window.addEventListener('pointerup', up, true);
          window.addEventListener('pointerdown', press, true); window.addEventListener('keydown', stop, true);
          window.addEventListener('wheel', stop, true); window.addEventListener('blur', stop);
          gliding = { stop: stop };
          requestAnimationFrame(step);
        }
    """.trimIndent()

    /**
     * Notes that hang on parts of the page. The app sends the ones for this page ({k: 'pins'}), and runs the picking
     * of a part ('pick', 'over', 'take', 'grow', 'done'). Each note is drawn in a box of its own that the page can't
     * look into, just above its part, and goes along with it. Nothing is ever filled in without a real tap.
     */
    val PINS = """
        var pinned = [], pinLook = {}, pinWide = 0, pinWatch = null, picking = null;
        var FIELD = 'input:not([type=hidden]),textarea,select,[contenteditable=""],[contenteditable=true],[role=textbox],[role=combobox]';
        function pins(m) {
          if (m.k === 'pins') setPins(m);
          else if (m.k === 'pick') { if (m.look) { pinLook = m.look; pinWide = m.w; } startPick(); }
          else if (m.k === 'over') { if (picking) lookAt(partAt(m.x, m.y)); }
          else if (m.k === 'take') { if (!picking) startPick(); lookAt(partAt(m.x, m.y)); tellPart(); }
          else if (m.k === 'grow') { if (picking && picking.el) { grow(m.by); tellPart(); } }
          else if (m.k === 'done') stopPick();
          else if (m.k === 'show') showPin(m.id);
        }

        // ---- Which part of the page ----
        function words(s) { return (s || '').replace(/\s+/g, ' ').trim().slice(0, 80); }
        function nameOf(el) {
          var l = el.labels && el.labels[0], a = el.getAttribute('aria-labelledby'), by = a && document.getElementById(a.split(' ')[0]);
          var own = el.matches(FIELD) ? '' : words((el.textContent || '').slice(0, 400));
          return words(el.getAttribute('aria-label')) || words(by && by.textContent) || words(l && l.textContent) || words(el.getAttribute('placeholder')) || words(el.getAttribute('alt')) || words(el.getAttribute('title')) || own;
        }
        // An id with a long number or a code in it is most likely made up anew each time.
        function steady(id) { return !!id && id.length < 60 && !/\d{4,}|[0-9a-f]{8,}|^:/i.test(id); }
        function wayTo(el) {
          var out = [];
          for (var n = el; n && n.nodeType === 1 && n !== document.documentElement && out.length < 12; n = n.parentElement) {
            if (steady(n.id)) { out.unshift('#' + CSS.escape(n.id)); return out.join('>'); }
            var i = 1; for (var b = n.previousElementSibling; b; b = b.previousElementSibling) if (b.tagName === n.tagName) i++;
            out.unshift(n.tagName.toLowerCase() + ':nth-of-type(' + i + ')');
          }
          return out.join('>');
        }
        function field(el) {
          if (!el) return null;
          if (el.matches(FIELD)) return el;
          var inside = el.querySelector(FIELD) || (el.shadowRoot && el.shadowRoot.querySelector(FIELD));
          // A whole form isn't one field.
          return inside && el.querySelectorAll(FIELD).length < 2 ? inside : null;
        }
        function describe(el) {
          var f = field(el);
          return { tag: el.tagName.toLowerCase(), id: steady(el.id) ? el.id : '', name: el.getAttribute('name') || '', type: el.getAttribute('type') || '', label: nameOf(el), css: wayTo(el),
            field: !!f, secret: !!f && f.type === 'password' };
        }
        // The part that's most like what was pinned. It may have moved, or be made anew, since.
        function findPart(p) {
          var all = document.getElementsByTagName(p.tag || '*'), direct = null, best = null, top = 0;
          try { direct = p.css ? document.querySelector(p.css) : null; } catch (x) {}
          if (direct && direct.tagName.toLowerCase() !== p.tag) direct = null;
          var most = (p.id ? 6 : 0) + (p.name ? 4 : 0) + (p.label ? 4 : 0) + (p.type ? 1 : 0) + (p.css ? 4 : 0);
          for (var i = 0; i < all.length && i < 5000; i++) {
            var el = all[i], n = 0;
            if (p.id && el.id === p.id) n += 6;
            if (p.name && el.getAttribute('name') === p.name) n += 4;
            if (p.type && el.getAttribute('type') === p.type) n += 1;
            if (el === direct) n += 4;
            if (p.label && (n > 0 || all.length < 400) && nameOf(el) === p.label) n += 4;
            if (n > top) { top = n; best = el; }
          }
          return top >= 4 && top >= most * 0.45 ? best : null;
        }

        // ---- The notes on the page ----
        var PIN_CSS = '.c{position:absolute;left:0;top:0;box-sizing:border-box;min-width:120px;max-width:260px;border-radius:14px;background:var(--b);color:var(--i);border:1px solid var(--l);box-shadow:0 6px 20px rgba(0,0,0,.28);font:14px/1.35 system-ui,sans-serif;user-select:none;-webkit-user-select:none;touch-action:none;cursor:grab;overflow:hidden;transition:opacity .15s}' +
          '.c.m{cursor:grabbing;opacity:.92;box-shadow:0 12px 30px rgba(0,0,0,.4)}.h{display:flex;align-items:center;height:26px;padding:0 2px 0 8px;background:var(--h);color:var(--a)}' +
          '.h span{flex:1;font:600 11px/26px system-ui,sans-serif;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;padding-left:5px}.h button{all:unset;width:28px;height:26px;display:flex;align-items:center;justify-content:center;cursor:pointer;border-radius:8px}.h button:hover{background:var(--l)}' +
          '.t{padding:7px 11px 9px;white-space:pre-wrap;overflow-wrap:anywhere;max-height:7.2em;overflow:hidden}.c.o .t{max-height:60vh;overflow:auto;touch-action:pan-y}.c.f{cursor:pointer}.c.y{box-shadow:0 0 0 2px var(--a),0 6px 20px rgba(0,0,0,.28)}canvas{display:block;max-width:100%;border-radius:8px;margin:4px 0}' +
          '.d{position:absolute;left:0;top:0;width:28px;height:28px;border-radius:50%;background:var(--a);color:var(--b);display:flex;align-items:center;justify-content:center;box-shadow:0 2px 8px rgba(0,0,0,.35);touch-action:none;cursor:pointer}';
        var ICON = {
          note: 'M4 3h16a1 1 0 0 1 1 1v11l-6 6H4a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1zm3 5v2h10V8zm0 4v2h6v-2z', fill: 'M4 5h16v2H4zm0 12h16v2H4zM13 8l4 4-4 4v-3H6v-2h7z',
          edit: 'M4 17.2V20h2.8L17 9.8 14.2 7zM19.7 7a1 1 0 0 0 0-1.4l-1.3-1.3a1 1 0 0 0-1.4 0L15.3 6l2.8 2.8z', hide: 'M5 11h14v2H5z', gone: 'M19 6.4 17.6 5 12 10.6 6.4 5 5 6.4 10.6 12 5 17.6 6.4 19 12 13.4 17.6 19 19 17.6 13.4 12z', yes: 'M9 16.2 4.8 12l-1.4 1.4L9 19 21 7l-1.4-1.4z'
        };
        function icon(k, size) {
          var ns = 'http://www.w3.org/2000/svg', s = document.createElementNS(ns, 'svg'), p = document.createElementNS(ns, 'path');
          s.setAttribute('viewBox', '0 0 24 24'); s.setAttribute('width', size); s.setAttribute('height', size); s.style.cssText = 'flex:none;pointer-events:none';
          p.setAttribute('d', ICON[k]); p.setAttribute('fill', 'currentColor'); s.appendChild(p); return s;
        }
        function make(tag, cls, inside) { var n = document.createElement(tag); if (cls) n.className = cls; for (var i = 2; i < arguments.length; i++) if (arguments[i]) n.append(arguments[i]); return n; }

        function setPins(m) {
          pinLook = m.look; pinWide = m.w;
          var old = pinned;
          pinned = m.list.map(function (d) {
            var key = JSON.stringify([d.runs, d.pin, d.pics, m.look]), had = old.find(function (o) { return o.d.id === d.id; });
            if (had && had.key === key) { old.splice(old.indexOf(had), 1); var was = had.d.small; had.d = d; if (was !== d.small) dress(had); return had; }
            return { d: d, key: key, el: null, host: null, seen: true };
          });
          old.forEach(drop);
          if (!pinned.length) { if (pinWatch) pinWatch.stop(); return; }
          if (!pinWatch) watchPins();
          seekPins();
        }
        function drop(o) { if (o.host) o.host.remove(); o.host = null; if (o.el && pinWatch) pinWatch.leave(o.el); }

        function watchPins() {
          var due = 0, soon = 0;
          function frame() { if (!due) due = requestAnimationFrame(function () { due = 0; placePins(); }); }
          function later() { if (!soon) soon = setTimeout(function () { soon = 0; seekPins(); }, 250); }
          var mo = new MutationObserver(later), io = new IntersectionObserver(function (es) {
            es.forEach(function (e) { pinned.forEach(function (o) { if (o.el === e.target) o.seen = e.isIntersecting; }); }); frame();
          }), ro = new ResizeObserver(frame);
          mo.observe(document.documentElement, { childList: true, subtree: true });
          ro.observe(document.documentElement);
          var tick = setInterval(function () { if (!document.hidden) frame(); }, 700);
          window.addEventListener('scroll', frame, { capture: true, passive: true }); window.addEventListener('resize', frame);
          pinWatch = {
            look: function (el) { io.observe(el); ro.observe(el); }, leave: function (el) { io.unobserve(el); ro.unobserve(el); }, frame: frame,
            stop: function () { mo.disconnect(); io.disconnect(); ro.disconnect(); clearInterval(tick); window.removeEventListener('scroll', frame, true); window.removeEventListener('resize', frame); pinWatch = null; }
          };
        }
        function seekPins() {
          if (!document.body) { document.addEventListener('DOMContentLoaded', seekPins, { once: true }); return; }
          pinned.forEach(function (o) {
            if (o.el && o.el.isConnected) return;
            if (o.el && pinWatch) pinWatch.leave(o.el);
            o.el = findPart(o.d.pin);
            if (o.el) { o.seen = true; if (pinWatch) pinWatch.look(o.el); hang(o); } else if (o.host) { o.host.remove(); o.host = null; }
          });
          placePins();
        }
        function hang(o) {
          if (o.host) o.host.remove();
          var host = document.createElement('div'), root = host.attachShadow({ mode: 'closed' }), sheet = new CSSStyleSheet();
          host.setAttribute('aria-hidden', 'false');
          host.style.cssText = 'all:initial;position:absolute;left:0;top:0;width:0;height:0;z-index:2147483646;visibility:hidden';
          sheet.replaceSync(PIN_CSS); root.adoptedStyleSheets = [sheet];
          // What's done to a note is for the note. Otherwise a tap on it would count as one beside the site's own window, and close it.
          ['pointerdown', 'pointerup', 'mousedown', 'mouseup', 'click', 'dblclick', 'touchstart', 'touchend', 'contextmenu', 'wheel'].forEach(function (k) { host.addEventListener(k, function (e) { e.stopPropagation(); }); });
          // Keeps what has the cursor, which a site's window may not want to lose.
          host.addEventListener('mousedown', function (e) { e.preventDefault(); });
          o.host = host; o.root = root;
          // Over a site's own window it has to be part of that.
          (o.el.closest('dialog[open],[popover]') || document.documentElement).appendChild(host);
          dress(o);
        }
        function dress(o) {
          if (!o.root) return;
          var d = o.d, l = pinLook, can = !!d.pin.field;
          o.host.style.setProperty('--b', l.b); o.host.style.setProperty('--i', l.i); o.host.style.setProperty('--a', l.a); o.host.style.setProperty('--h', l.h); o.host.style.setProperty('--l', l.l);
          while (o.root.firstChild) o.root.firstChild.remove();
          if (d.small) { var dot = make('div', 'd', icon('note', 16)); dot.title = 'Show the note'; o.card = dot; o.root.append(dot); grab(o, dot, function () { d.small = false; dress(o); placePins(); send({ k: 'pin', id: d.id, 'do': 'small', on: false }); }); return; }
          function button(k, title, act) { var b = make('button', '', icon(k, 15)); b.title = title; b.setAttribute('aria-label', title); b.act = act; return b; }
          var head = make('div', 'h', icon(can ? 'fill' : 'note', 14), make('span', '', can ? 'Tap to fill in' : 'Note'),
            button('edit', 'Edit note', function () { send({ k: 'pin', id: d.id, 'do': 'edit' }); }),
            button('hide', 'Hide note', function () { d.small = true; dress(o); placePins(); send({ k: 'pin', id: d.id, 'do': 'small', on: true }); }),
            button('gone', 'Remove note', function () { drop(o); pinned.splice(pinned.indexOf(o), 1); send({ k: 'pin', id: d.id, 'do': 'remove' }); }));
          var text = make('div', 't');
          (d.runs || []).forEach(function (r) {
            if (r.p !== undefined) { text.append(picture(d.pics[r.p])); return; }
            var s = make('span', '', r.t), c = s.style;
            if (r.b) c.fontWeight = '700'; if (r.i) c.fontStyle = 'italic';
            if (r.u || r.s) c.textDecoration = (r.u ? 'underline ' : '') + (r.s ? 'line-through' : '');
            if (r.z) c.fontSize = r.z + 'em'; if (r.c) c.color = r.c; if (r.g) c.backgroundColor = r.g;
            text.append(s);
          });
          var card = make('div', 'c' + (can ? ' f' : ''), head, text);
          o.card = card; o.root.append(card);
          grab(o, card, function (b) {
            if (b) { b.act(); return; }
            if (!can) { card.classList.toggle('o'); placePins(); return; }
            var done = fillIn(o.el, (d.runs || []).map(function (r) { return r.t || ''; }).join('').trim());
            var say = head.querySelector('span'), sign = head.querySelector('svg');
            say.textContent = done ? 'Filled in' : 'Can\u2019t fill this in'; sign.replaceWith(icon(done ? 'yes' : 'fill', 14)); card.classList.add('y');
            setTimeout(function () { say.textContent = 'Tap to fill in'; head.querySelector('svg').replaceWith(icon('fill', 14)); card.classList.remove('y'); }, 1400);
          });
        }
        function picture(b64) {
          var c = document.createElement('canvas');
          try {
            var raw = atob(b64), a = new Uint8Array(raw.length);
            for (var i = 0; i < raw.length; i++) a[i] = raw.charCodeAt(i);
            createImageBitmap(new Blob([a])).then(function (p) { c.width = p.width; c.height = p.height; c.getContext('2d').drawImage(p, 0, 0); if (pinWatch) pinWatch.frame(); });
          } catch (x) {}
          return c;
        }
        // A tap does [act], told which button it was on. Moved, the note comes along and stays there.
        function grab(o, card, act) {
          card.addEventListener('pointerdown', function (e) {
            if (!e.isTrusted || e.button !== 0) return;
            var x = e.clientX, y = e.clientY, dx = o.d.dx || 0, dy = o.d.dy || 0, moved = false, b = e.target.closest && e.target.closest('button');
            // Opened up, its words scroll.
            var scrolls = card.classList.contains('o') && e.target.closest('.t') && e.pointerType !== 'mouse';
            try { if (!scrolls) card.setPointerCapture(e.pointerId); } catch (v) {}
            function move(v) {
              if (v.pointerId !== e.pointerId || scrolls) return;
              if (!moved && Math.abs(v.clientX - x) + Math.abs(v.clientY - y) < 7) return;
              moved = true; card.classList.add('m'); o.d.dx = Math.round(dx + v.clientX - x); o.d.dy = Math.round(dy + v.clientY - y); placePins();
            }
            function end(v) {
              if (v.pointerId !== e.pointerId) return;
              card.removeEventListener('pointermove', move); card.removeEventListener('pointerup', end); card.removeEventListener('pointercancel', end); card.classList.remove('m');
              if (moved) send({ k: 'pin', id: o.d.id, 'do': 'move', dx: o.d.dx, dy: o.d.dy });
              else if (v.type === 'pointerup' && v.isTrusted) act(b || null);
            }
            card.addEventListener('pointermove', move); card.addEventListener('pointerup', end); card.addEventListener('pointercancel', end);
          });
        }
        function placePins() {
          var used = new Map(), wide = document.documentElement.clientWidth;
          // On a page laid out wider than the screen, like a desktop site, they'd be too small to read.
          var k = pinWide > 0 ? Math.min(Math.max(wide / pinWide, 1), 3) : 1;
          pinned.forEach(function (o) {
            if (!o.host || !o.el) return;
            var r = o.el.getBoundingClientRect(), there = o.seen && r.width > 0 && r.height > 0 && (!o.el.checkVisibility || o.el.checkVisibility({ visibilityProperty: true, opacityProperty: true }));
            if (there === (o.host.style.visibility === 'hidden')) o.host.style.visibility = there ? 'visible' : 'hidden';
            if (!there) return;
            var at = o.host.getBoundingClientRect(), w = o.card.offsetWidth * k, h = o.card.offsetHeight * k, gap = 6 * k, up = used.get(o.el) || 0;
            var above = r.top + (stuck(o.el) ? 0 : window.scrollY) - h - gap - up >= 0;
            var x = o.d.small ? r.right - w : r.left, y = above ? r.top - gap - h - up : r.bottom + gap + up;
            used.set(o.el, up + h + gap);
            x = Math.min(Math.max(x + (o.d.dx || 0), 4), Math.max(wide - w - 4, 4)) - at.left; y = y + (o.d.dy || 0) - at.top;
            var t = 'translate(' + x.toFixed(1) + 'px,' + y.toFixed(1) + 'px) scale(' + k.toFixed(3) + ')';
            if (o.t !== t || o.card.style.transform !== t) { o.t = t; o.card.style.transformOrigin = '0 0'; o.card.style.transform = t; }
          });
        }
        // Whether it stays on the screen as the page scrolls.
        function stuck(el) { for (var n = el; n && n !== document.documentElement; n = n.parentElement) { var p = getComputedStyle(n).position; if (p === 'fixed' || p === 'sticky') return true; } return false; }
        function showPin(id) {
          var o = pinned.find(function (p) { return p.d.id === id; });
          if (!o || !o.el) return;
          o.el.scrollIntoView({ block: 'center', behavior: 'smooth' });
          if (o.d.small) { o.d.small = false; dress(o); send({ k: 'pin', id: id, 'do': 'small', on: false }); }
          placePins(); o.card.classList.add('y'); setTimeout(function () { if (o.card) o.card.classList.remove('y'); }, 1800);
        }

        // Typed in as a person would, so the site hears of it and it can be undone. Otherwise set outright.
        function fillIn(el, text) {
          var t = field(el);
          if (!t || t.disabled || t.readOnly || /^(checkbox|radio|button|submit|reset|image|file|range|color)$/i.test(t.tagName === 'INPUT' ? t.type : '')) return false;
          if (t.tagName === 'SELECT') {
            var low = text.toLowerCase(), i = Array.from(t.options).findIndex(function (q) { return q.text.trim().toLowerCase() === low || q.value.toLowerCase() === low; });
            if (i < 0) return false;
            t.selectedIndex = i; t.dispatchEvent(new Event('input', { bubbles: true })); t.dispatchEvent(new Event('change', { bubbles: true })); return true;
          }
          t.focus();
          if (t.value === undefined) { var s = getSelection(), g = document.createRange(); g.selectNodeContents(t); s.removeAllRanges(); s.addRange(g); return document.execCommand('insertText', false, text); }
          if (t.tagName === 'INPUT') text = text.replace(/\s*\n\s*/g, ' ');
          if (t.maxLength > 0) text = text.slice(0, t.maxLength);
          if (t.value === text) return true;
          try { t.select(); document.execCommand('insertText', false, text); } catch (x) {}
          if (t.value !== text) {
            Object.getOwnPropertyDescriptor(t.tagName === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype, 'value').set.call(t, text);
            t.dispatchEvent(new InputEvent('input', { bubbles: true, inputType: 'insertText', data: text }));
          }
          t.dispatchEvent(new Event('change', { bubbles: true }));
          return t.value !== '' || text === '';
        }

        // ---- Picking a part ----
        function partAt(fx, fy) {
          var v = window.visualViewport, x = v ? v.offsetLeft + fx * v.width : fx * innerWidth, y = v ? v.offsetTop + fy * v.height : fy * innerHeight;
          var hosts = pinned.map(function (o) { return o.host; }), all = document.elementsFromPoint(x, y), el = null;
          for (var i = 0; i < all.length && !el; i++) if (hosts.indexOf(all[i]) < 0 && (!picking || all[i] !== picking.host)) el = all[i];
          if (!el || el === document.documentElement || el === document.body) return null;
          var near = el.closest(FIELD + ',button,a[href],label,[role=button],img,video,h1,h2,h3,h4,h5,h6,p,li,td,th') || el;
          return near.tagName === 'LABEL' && near.control ? near.control : near;
        }
        function startPick() {
          stopPick();
          var host = document.createElement('div'), root = host.attachShadow({ mode: 'closed' }), ring = document.createElement('div');
          host.style.cssText = 'all:initial;position:fixed;left:0;top:0;width:0;height:0;z-index:2147483647;pointer-events:none';
          root.append(ring); document.documentElement.append(host);
          picking = { host: host, ring: ring, el: null, from: [] };
          window.addEventListener('scroll', drawPick, { capture: true, passive: true }); window.addEventListener('resize', drawPick);
        }
        function stopPick() { if (!picking) return; picking.host.remove(); picking = null; window.removeEventListener('scroll', drawPick, true); window.removeEventListener('resize', drawPick); }
        function lookAt(el) { if (!picking || !el || picking.el === el) return; picking.el = el; picking.from = []; drawPick(); }
        function drawPick() {
          if (!picking || !picking.el) return;
          var r = picking.el.getBoundingClientRect(), a = pinLook.a || '#3d7bff', k = pinWide > 0 ? Math.min(Math.max(innerWidth / pinWide, 1), 3) : 1;
          picking.ring.style.cssText = 'position:fixed;box-sizing:border-box;left:' + (r.left - 4 * k) + 'px;top:' + (r.top - 4 * k) + 'px;width:' + (r.width + 8 * k) + 'px;height:' + (r.height + 8 * k) + 'px;border:' + 3 * k + 'px solid ' + a + ';border-radius:' + 10 * k + 'px;background:color-mix(in srgb,' + a + ' 18%,transparent);transition:all .12s';
        }
        // Wider goes to what's around it, and back again the way it came.
        function grow(by) {
          var p = picking, r = p.el.getBoundingClientRect();
          if (by < 0) { if (p.from.length) { p.el = p.from.pop(); drawPick(); } return; }
          for (var n = p.el.parentElement; n && n !== document.body && n !== document.documentElement; n = n.parentElement) {
            var q = n.getBoundingClientRect();
            if (Math.abs(q.width - r.width) + Math.abs(q.height - r.height) > 8) { p.from.push(p.el); p.el = n; drawPick(); return; }
          }
        }
        function tellPart() { if (picking && picking.el) { var d = describe(picking.el); d.k = 'part'; d.wider = !!picking.el.parentElement && picking.el.parentElement !== document.body; d.back = picking.from.length > 0; send(d); } }
    """.trimIndent()
}
