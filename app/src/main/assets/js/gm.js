// What a userscript can use besides the page itself: the GM_ and GM. functions of Tampermonkey.
// C is made by the app: b bridge name, k secret, info, values, texts of resources, rules and more.
function securifyScript(C) {
  'use strict'
  var G = globalThis, J = { s: JSON.stringify, p: JSON.parse }, bridge = G[C.b]
  if (C.b) { try { delete G[C.b] } catch (e) {} }
  var top = true
  try { top = G.top === G } catch (e) { top = false }
  if (!top && !C.frames) return null
  var full = String(location.href), u = full.split('#')[0], h = location.hostname
  var hits = function (l) { return l.some(function (r) { r = new RegExp(r, 'i'); return r.test(u) || r.test(full) }) }
  if (!hits(C.rules) || hits(C.not) || C.off.some(function (s) { return h === s || h.endsWith('.' + s) })) return null
  var post = bridge ? bridge.postMessage.bind(bridge) : function () {}
  var me = Math.random().toString(36).slice(2) + Date.now().toString(36), seq = 0, waiting = new Map()
  var tell = function (m, a) { post(J.s({ k: C.k, c: me, m: m, a: a || [] })) }
  var ask = function (m, a) { return new Promise(function (ok, no) { var n = ++seq; waiting.set(n, { ok: ok, no: no }); post(J.s({ k: C.k, c: me, n: n, m: m, a: a || [] })) }) }
  var values = C.values, watchers = new Map(), menu = new Map(), requests = new Map()
  var has = Object.prototype.hasOwnProperty
  // A copy, so a script that changes what it got doesn't change what's kept.
  var copy = function (v) { return v === undefined ? undefined : J.p(J.s(v)) }
  var changed = function (k, was, now, far) { watchers.forEach(function (w) { if (w.k === k) try { w.f(k, copy(was), copy(now), far) } catch (e) { oops(e) } }) }
  var oops = function (e) { console.error(e); tell('log', ['error', String((e && e.stack) || e)]) }
  if (bridge) bridge.onmessage = function (e) {
    var o
    try { o = J.p(e.data) } catch (x) { return }
    if (o.n) {
      var w = waiting.get(o.n)
      waiting.delete(o.n)
      if (w) { if (o.e !== undefined) w.no(new Error(o.e)); else w.ok(o.r === null ? undefined : o.r) }
    } else if (o.ev === 'values') {
      Object.keys(o.a[0]).forEach(function (k) {
        var c = o.a[0][k], was = values[k]
        if (has.call(c, 'v')) values[k] = c.v; else delete values[k]
        changed(k, was, c.v, true)
      })
    } else if (o.ev === 'menu') { var c = menu.get(o.a[0]); if (c) try { c(new MouseEvent('click')) } catch (x) { oops(x) } }
    else if (o.ev === 'closed') { var t = requests.get('t' + o.a[0]); if (t) t() }
  }
  var set = function (o) {
    var out = {}
    Object.keys(o).forEach(function (k) { var v = copy(o[k]), was = values[k]; if (v === undefined) delete values[k]; else values[k] = v; out[k] = v === undefined ? null : { v: v }; changed(k, was, v, false) })
    return ask('gm.set', [out])
  }
  var getValue = function (k, d) { return has.call(values, k) ? copy(values[k]) : d }
  var setValue = function (k, v) { var o = {}; o[k] = v; set(o) }
  var addStyle = function (css) {
    var s = document.createElement('style')
    s.textContent = css
    ;(document.head || document.documentElement).appendChild(s)
    return s
  }
  var decode = function (data, kind, type) {
    if (kind === 'arraybuffer') return data.buffer
    if (kind === 'blob') return new Blob([data], { type: type })
    if (kind === 'stream') return new Response(data).body
    var c = /charset="?([\w-]+)/i.exec(type), text
    try { text = new TextDecoder(c ? c[1] : 'utf-8').decode(data) } catch (e) { text = new TextDecoder().decode(data) }
    if (kind === 'json') { try { return J.p(text) } catch (e) { return null } }
    if (kind === 'document') return new DOMParser().parseFromString(text, 'text/html')
    return text
  }
  var request = function (d) {
    var dead = false, send = function (t, r) { if (typeof d['on' + t] === 'function') try { d['on' + t](r) } catch (e) { oops(e) } }
    var blank = function (more) { return Object.assign({ finalUrl: d.url, readyState: 4, status: 0, statusText: '', responseHeaders: '', response: null, responseText: '', context: d.context }, more) }
    var done, promise = new Promise(function (ok, no) {
      var body = d.data === undefined || d.data === null ? Promise.resolve(null) : new Response(d.data).blob().then(function (b) {
        return new Promise(function (y) { var r = new FileReader(); r.onload = function () { y({ type: b.type, data: String(r.result).split(',')[1] || '' }) }; r.readAsDataURL(b) })
      })
      var url = new URL(d.url, location.href).href
      var heads = Object.keys(d.headers || {}).map(function (k) { return [k, String(d.headers[k])] })
      done = function (t) { if (dead) return; dead = true; var r = blank({ error: t }); send(t, r); send('loadend', r); no(r) }
      if (d.timeout) setTimeout(function () { done('timeout') }, d.timeout)
      body.then(function (b) {
        if (b && b.type && !heads.some(function (x) { return x[0].toLowerCase() === 'content-type' })) heads.push(['Content-Type', b.type])
        send('loadstart', blank({ readyState: 1 }))
        return ask('gm.fetch', [{ url: url, method: (d.method || 'GET').toUpperCase(), headers: heads, body: b && b.data, cookies: !d.anonymous, redirect: d.redirect || 'follow', user: d.user, password: d.password, cookie: d.cookie }])
      }).then(function (r) {
        if (dead) return
        dead = true
        var s = atob(r.body), a = new Uint8Array(s.length)
        for (var i = 0; i < s.length; i++) a[i] = s.charCodeAt(i)
        var type = d.overrideMimeType || (r.headers.find(function (x) { return x[0].toLowerCase() === 'content-type' }) || [])[1] || ''
        var out = blank({ finalUrl: r.url, status: r.status, statusText: r.reason, responseHeaders: r.headers.map(function (x) { return x[0].toLowerCase() + ': ' + x[1] }).join('\r\n'), response: decode(a, d.responseType, type), loaded: a.length, total: a.length, lengthComputable: true })
        var plain
        Object.defineProperty(out, 'responseText', { enumerable: true, get: function () { return plain === undefined ? (plain = decode(a, '', type)) : plain } })
        Object.defineProperty(out, 'responseXML', { get: function () { return decode(a, 'document', type) } })
        send('progress', out); send('readystatechange', out); send('load', out); send('loadend', out)
        ok(out)
      }, function (e) { if (!dead) { dead = true; var r = blank({ error: e.message, statusText: e.message }); send('error', r); send('loadend', r); no(r) } }).catch(oops)
    })
    promise.abort = function () { done('abort') }
    promise.catch(function () {})
    return promise
  }
  var openTab = function (url, o) {
    var t = { closed: false, onclose: null, close: function () { idp.then(function (id) { tell('gm.close', [id]) }) } }
    var idp = ask('gm.open', [new URL(url, location.href).href, typeof o === 'object' ? !!o.active : o === undefined ? true : !o])
    idp.then(function (id) { requests.set('t' + id, function () { t.closed = true; if (t.onclose) t.onclose() }) })
    return t
  }
  var command = function (name, f, o) {
    var id = (o && typeof o === 'object' && o.id !== undefined) ? o.id : 'c' + ++seq
    menu.set(id, f)
    tell('gm.menu', [id, String(name), o && typeof o === 'object' ? o.title || '' : ''])
    return id
  }
  var note = function (d, t, i, f) {
    if (typeof d !== 'object') d = { text: d, title: t, image: i, onclick: f }
    return ask('gm.note', [{ text: String(d.text || ''), title: String(d.title || C.info.script.name) }]).then(function (hit) { if (hit && d.onclick) d.onclick(); if (d.ondone) d.ondone(!!hit); return !!hit })
  }
  var download = function (d, name) {
    if (typeof d === 'string') d = { url: d, name: name }
    var p = ask('gm.download', [new URL(d.url, location.href).href, d.name || ''])
    p.then(function () { d.onload && d.onload() }, function (e) { d.onerror && d.onerror({ error: e.message }) })
    return { abort: function () {} }
  }
  var clip = function (t) { tell('gm.copy', [String(t)]) }
  var element = function (p, tag, a) {
    if (typeof p === 'string') { a = tag; tag = p; p = document.head || document.documentElement }
    var e = document.createElement(tag)
    Object.keys(a || {}).forEach(function (k) { if (k === 'textContent') e.textContent = a[k]; else e.setAttribute(k, a[k]) })
    p.appendChild(e)
    return e
  }
  var text = function (n) { var r = C.texts[n]; return r ? r.text : null }
  var link = function (n) { var r = C.texts[n]; return r ? 'data:' + r.type + ';base64,' + r.data : null }
  var watch = function (k, f) { var id = 'w' + ++seq; watchers.set(id, { k: k, f: f }); return id }
  var old = {
    GM_getValue: getValue, GM_setValue: setValue, GM_deleteValue: function (k) { setValue(k, undefined) }, GM_listValues: function () { return Object.keys(values) },
    GM_getValues: function (q) { var o = {}; if (Array.isArray(q)) q.forEach(function (k) { if (has.call(values, k)) o[k] = copy(values[k]) }); else Object.keys(q).forEach(function (k) { o[k] = getValue(k, q[k]) }); return o },
    GM_setValues: function (o) { set(o) }, GM_deleteValues: function (l) { var o = {}; l.forEach(function (k) { o[k] = undefined }); set(o) },
    GM_addValueChangeListener: watch, GM_removeValueChangeListener: function (id) { watchers.delete(id) },
    GM_xmlhttpRequest: function (d) { var p = request(d); return { abort: p.abort } }, GM_addStyle: addStyle, GM_addElement: element,
    GM_openInTab: openTab, GM_setClipboard: clip, GM_notification: function (d, t, i, f) { note(d, t, i, f) }, GM_download: download,
    GM_registerMenuCommand: command, GM_unregisterMenuCommand: function (id) { menu.delete(id); tell('gm.unmenu', [id]) },
    GM_getResourceText: text, GM_getResourceURL: link, GM_log: function () { console.log.apply(console, arguments) },
  }
  var aside = function (f) { return function () { try { return Promise.resolve(f.apply(null, arguments)) } catch (e) { return Promise.reject(e) } } }
  var GM = {
    info: C.info, getValue: aside(getValue), setValue: function (k, v) { var o = {}; o[k] = v; return set(o) }, deleteValue: function (k) { var o = {}; o[k] = undefined; return set(o) },
    listValues: aside(old.GM_listValues), getValues: aside(old.GM_getValues), setValues: set, deleteValues: aside(old.GM_deleteValues), addValueChangeListener: aside(watch), removeValueChangeListener: aside(old.GM_removeValueChangeListener),
    xmlHttpRequest: request, addStyle: aside(addStyle), addElement: aside(element), openInTab: aside(openTab), setClipboard: aside(clip), notification: note, download: aside(download),
    registerMenuCommand: aside(command), unregisterMenuCommand: aside(old.GM_unregisterMenuCommand), getResourceText: aside(text), getResourceUrl: aside(link), log: old.GM_log,
  }
  // Only what the script asked for in its header.
  var may = function (n) { return C.grants.indexOf(n) >= 0 || C.grants.indexOf(n.replace('GM_', 'GM.')) >= 0 }
  Object.keys(old).forEach(function (n) { if (!may(n)) old[n] = undefined })
  Object.keys(GM).forEach(function (n) { if (n !== 'info' && C.grants.indexOf('GM.' + n) < 0) delete GM[n] })
  if (bridge) { tell('_hello', ['script', u, top]); G.addEventListener('pagehide', function () { tell('_bye') }) }
  var close = C.grants.indexOf('window.close') >= 0 ? function () { tell('gm.shut') } : G.close.bind(G)
  return {
    old: old, GM: GM, info: C.info, close: close,
    run: function (f) {
      var go = function () { try { f() } catch (e) { oops(e) } }
      if (C.at === 'menu') return command(C.info.script.name, go)
      if (C.at === 'document_start') return document.documentElement ? go() : new MutationObserver(function (_, o) { if (document.documentElement) { o.disconnect(); go() } }).observe(document, { childList: true })
      if (document.readyState !== 'loading') return go()
      if (C.at === 'document_body') {
        var o = new MutationObserver(function () { if (document.body) { o.disconnect(); go() } })
        return o.observe(document, { childList: true, subtree: true })
      }
      document.addEventListener('DOMContentLoaded', C.at === 'document_idle' ? function () { setTimeout(go, 0) } : go, { once: true })
    },
  }
}
