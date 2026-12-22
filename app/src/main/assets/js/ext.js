// The chrome.* functions an extension calls, for the parts a WebView can give it. Each call goes to
// the app (ExtHost) over a message bridge that only the extension's own scripts can reach.
// C is made by the app: b bridge name, k secret, id, kind (content, page, background), and more.
function securifyExt(C) {
  'use strict'
  var G = globalThis, J = { s: JSON.stringify, p: JSON.parse }, bridge = G[C.b]
  // Without a world of its own the page could see the bridge, so it's taken away before the page starts.
  if (C.open) { try { delete G[C.b] } catch (e) {} }
  if (!bridge) return null
  var top = true
  try { top = G.top === G } catch (e) { top = false }
  var here = function () { return String(location.href).split('#')[0] }
  var hits = function (list, u) { return list.some(function (r) { return new RegExp(r).test(u) }) }
  var fits = function (m, u) {
    if (!top && !m.f) return false
    return hits(m.m, u) && !hits(m.x, u) && (!m.g.length || hits(m.g, u)) && !hits(m.y, u)
  }
  if (C.kind === 'content') {
    var h = location.hostname
    if (C.off.some(function (s) { return h === s || h.endsWith('.' + s) })) return null
    if (!/^https?:$/.test(location.protocol) && location.href !== 'about:blank' && location.href !== 'about:srcdoc') return null
    if (!(C.bare && top) && !C.scripts.some(function (m) { return fits(m, here()) })) return null
  }
  var post = bridge.postMessage.bind(bridge), me = Math.random().toString(36).slice(2) + Date.now().toString(36)
  var seq = 0, waiting = new Map(), events = {}, ports = new Map(), lastError
  var tell = function (m, a) { post(J.s({ k: C.k, c: me, m: m, a: a || [] })) }
  var ask = function (m, a) {
    return new Promise(function (ok, no) {
      var n = ++seq
      waiting.set(n, { ok: ok, no: no })
      post(J.s({ k: C.k, c: me, n: n, m: m, a: a || [] }))
    })
  }
  // Chrome's two ways to answer: a function given last, or a promise.
  var call = function (m, a, shape) {
    a = Array.prototype.slice.call(a)
    var done = typeof a[a.length - 1] === 'function' ? a.pop() : null
    while (a.length && a[a.length - 1] === undefined) a.pop()
    var p = ask(m, a)
    if (shape) p = p.then(shape)
    if (!done) return p
    p.then(function (v) { done(v) }, function (e) {
      lastError = { message: e.message }
      try { done() } finally { lastError = undefined }
    }).catch(oops)
  }
  var way = function (m, shape) { return function () { return call(m, arguments, shape) } }
  var oops = function (e) {
    console.error(e)
    tell('log', ['error', String((e && e.stack) || e)])
  }
  function Ev(name) {
    var L = []
    return {
      addListener: function (f) {
        if (typeof f !== 'function' || L.some(function (x) { return x.f === f })) return
        L.push({ f: f, o: arguments[1] })
        if (L.length === 1 && name) tell('listen', [name])
      },
      removeListener: function (f) { L = L.filter(function (x) { return x.f !== f }) },
      hasListener: function (f) { return L.some(function (x) { return x.f === f }) },
      hasListeners: function () { return L.length > 0 },
      addRules: function () {}, removeRules: function () {}, getRules: function () {},
      _all: function () { return L.slice() },
      _fire: function () {
        var a = arguments
        L.slice().forEach(function (x) { try { x.f.apply(null, a) } catch (e) { oops(e) } })
      },
    }
  }
  var on = function (name) { return events[name] || (events[name] = Ev(name)) }

  // ---- Messages and ports ----
  function answer(name, q, msg, sender) {
    var done = false, later = false, L = on(name)._all()
    var give = function (v) {
      if (done) return
      done = true
      tell('_answer', [q, v === undefined ? { none: true, heard: true } : { v: v }])
    }
    L.forEach(function (x) {
      try {
        var r = x.f(msg, sender, give)
        if (r === true) later = true
        else if (r && typeof r.then === 'function') {
          later = true
          r.then(give, function (e) { if (!done) { done = true; tell('_answer', [q, { e: String((e && e.message) || e) }]) } })
        }
      } catch (e) { oops(e) }
    })
    if (!done && !later) { done = true; tell('_answer', [q, { none: true, heard: L.length > 0 }]) }
  }
  function Port(id, name, sender) {
    var open = true
    var p = {
      name: name, sender: sender, onMessage: Ev(), onDisconnect: Ev(),
      postMessage: function (m) {
        if (!open) throw new Error('Attempting to use a disconnected port object')
        tell('port.post', [id, m === undefined ? null : m])
      },
      disconnect: function () { if (open) { open = false; ports.delete(id); tell('port.close', [id]) } },
      _shut: function (why) {
        if (!open) return
        open = false
        ports.delete(id)
        if (why) lastError = { message: why }
        try { p.onDisconnect._fire(p) } finally { lastError = undefined }
      },
    }
    ports.set(id, p)
    return p
  }
  bridge.onmessage = function (e) {
    var o
    try { o = J.p(e.data) } catch (x) { return }
    if (o.n) {
      var w = waiting.get(o.n)
      waiting.delete(o.n)
      if (w) { if (o.e !== undefined) w.no(new Error(o.e)); else w.ok(o.r === null ? undefined : o.r) }
    } else if (o.q) answer(o.ev, o.q, o.a[0], o.a[1])
    else if (o.port) {
      var p = ports.get(o.port)
      if (o.open) on(o.open)._fire(Port(o.port, o.name, o.sender))
      else if (p && o.shut) p._shut(o.why)
      else if (p) p.onMessage._fire(o.msg, p)
    } else if (o.door) {
      // Lets the app run one function here, on pages where the extension has no world of its own.
      var key = o.key
      Object.defineProperty(G, o.door, { configurable: true, value: function (k, f) { if (k !== key) return; delete G[o.door]; run(o.job, f) } })
      tell('_door', [o.job])
    } else if (o.ev) {
      if (o.ev === 'storage.onChanged') {
        on('storage.onChanged')._fire(o.a[0], o.a[1])
        areas[o.a[1]] && areas[o.a[1]].onChanged._fire(o.a[0], o.a[1])
      } else on(o.ev)._fire.apply(null, o.a)
    } else if (o.css !== undefined) style(o.key, o.css, o.off)
  }
  function run(job, f) {
    var fail = function (e) { tell('_ran', [job, null, String((e && e.message) || e)]) }
    try {
      Promise.resolve(f(chrome, chrome)).then(function (v) { tell('_ran', [job, v === undefined ? null : v]) }).catch(fail)
    } catch (e) { fail(e) }
  }
  // Style sheets made in code work on pages that forbid <style>.
  var sheets = {}
  function style(key, css, off) {
    var d = document
    if (sheets[key]) { d.adoptedStyleSheets = d.adoptedStyleSheets.filter(function (s) { return s !== sheets[key] }); delete sheets[key] }
    if (off) return
    var s = new CSSStyleSheet()
    s.replaceSync(css)
    sheets[key] = s
    d.adoptedStyleSheets = d.adoptedStyleSheets.concat(s)
  }

  // ---- chrome.* ----
  var words, manifest
  var base = 'https://' + C.id + '.ext.invalid/'
  var getURL = function (p) { return base + String(p === undefined ? '' : p).replace(/^\//, '') }
  function message(name, subs) {
    words = words || J.p(C.words)
    name = String(name).toLowerCase()
    if (name === '@@extension_id') return C.id
    if (name === '@@ui_locale') return C.lang.replace('-', '_')
    if (name === '@@bidi_dir') return C.rtl ? 'rtl' : 'ltr'
    if (name === '@@bidi_reversed_dir') return C.rtl ? 'ltr' : 'rtl'
    var m = words[name]
    if (!m) return ''
    var list = subs === undefined || subs === null ? [] : Array.isArray(subs) ? subs : [subs]
    var put = function (t) { return t.replace(/\$(\d)/g, function (_, n) { var v = list[n - 1]; return v === undefined ? '' : String(v) }) }
    var holes = {}
    Object.keys(m.placeholders || {}).forEach(function (k) { holes[k.toLowerCase()] = m.placeholders[k].content || '' })
    return m.message.split('$$').map(function (t) {
      return put(t.replace(/\$([a-z0-9_@]+)\$/gi, function (all, k) { var v = holes[k.toLowerCase()]; return v === undefined ? all : v }))
    }).join('$')
  }
  function area(name) {
    var clean = function (o) { return J.p(J.s(o)) }
    return {
      get: function (keys, cb) {
        if (typeof keys === 'function') { cb = keys; keys = null }
        var defaults = keys && typeof keys === 'object' && !Array.isArray(keys) ? keys : null
        var names = keys === null || keys === undefined ? null : defaults ? Object.keys(defaults) : [].concat(keys)
        var a = [name, names]
        if (cb) a.push(cb)
        return call('storage.get', a, function (v) { return defaults ? Object.assign({}, defaults, v) : v || {} })
      },
      getKeys: function (cb) { return call('storage.get', [name, null].concat(cb || []), function (v) { return Object.keys(v || {}) }) },
      set: function (o, cb) { return call('storage.set', [name, clean(o)].concat(cb || [])) },
      remove: function (k, cb) { return call('storage.remove', [name, [].concat(k)].concat(cb || [])) },
      clear: function (cb) { return call('storage.clear', [name].concat(cb || [])) },
      getBytesInUse: function (k, cb) { if (typeof k === 'function') cb = k; return call('storage.size', [name].concat(cb || [])) },
      setAccessLevel: function (o, cb) { if (cb) cb(); return Promise.resolve() },
      onChanged: Ev(), QUOTA_BYTES: 10485760, QUOTA_BYTES_PER_ITEM: 10485760, MAX_ITEMS: 100000,
      MAX_WRITE_OPERATIONS_PER_HOUR: 1e6, MAX_WRITE_OPERATIONS_PER_MINUTE: 1e4,
    }
  }
  var areas = { local: area('local'), sync: area('sync'), session: area('session'), managed: area('managed') }
  var send = function () {
    var a = Array.prototype.slice.call(arguments), cb = typeof a[a.length - 1] === 'function' ? a.pop() : null
    // An ID may come first, for another extension; there's only ever this one.
    if (a.length > 1 && (typeof a[0] === 'string' || a[0] === null || a[0] === undefined) && !(a.length === 2 && isOptions(a[1]))) a.shift()
    return call('runtime.send', [a[0] === undefined ? null : a[0]].concat(cb || []))
  }
  var isOptions = function (o) { return o && typeof o === 'object' && Object.keys(o).every(function (k) { return k === 'includeTlsChannelId' }) }
  var connect = function (a, b) {
    var info = (typeof a === 'object' && a) || b || {}
    var id = me + ':' + ++seq
    var p = Port(id, info.name || '')
    tell('port.open', [id, info.name || '', null, null])
    return p
  }
  var chrome = {
    runtime: {
      id: C.id, getURL: getURL, sendMessage: send, connect: connect,
      getManifest: function () { return J.p(manifest || (manifest = C.manifest)) },
      onMessage: on('runtime.onMessage'), onConnect: on('runtime.onConnect'),
      get lastError() { return lastError },
      PlatformOs: { ANDROID: 'android', LINUX: 'linux', MAC: 'mac', WIN: 'win', CROS: 'cros' },
      PlatformArch: { ARM: 'arm', ARM64: 'arm64', X86_32: 'x86-32', X86_64: 'x86-64' },
      OnInstalledReason: { INSTALL: 'install', UPDATE: 'update', CHROME_UPDATE: 'chrome_update', SHARED_MODULE_UPDATE: 'shared_module_update' },
      ContextType: { TAB: 'TAB', POPUP: 'POPUP', BACKGROUND: 'BACKGROUND', OFFSCREEN_DOCUMENT: 'OFFSCREEN_DOCUMENT', SIDE_PANEL: 'SIDE_PANEL' },
    },
    i18n: {
      getMessage: message, getUILanguage: function () { return C.lang },
      getAcceptLanguages: function (cb) { var v = [C.lang]; if (cb) cb(v); return Promise.resolve(v) },
      detectLanguage: function (t, cb) { var v = { isReliable: false, languages: [] }; if (cb) cb(v); return Promise.resolve(v) },
    },
    storage: { local: areas.local, sync: areas.sync, session: areas.session, managed: areas.managed, onChanged: on('storage.onChanged'), AccessLevel: { TRUSTED_CONTEXTS: 'TRUSTED_CONTEXTS', TRUSTED_AND_UNTRUSTED_CONTEXTS: 'TRUSTED_AND_UNTRUSTED_CONTEXTS' } },
    extension: { getURL: getURL, inIncognitoContext: !!C.secure, sendMessage: send, connect: connect, onMessage: on('runtime.onMessage'), onConnect: on('runtime.onConnect') },
  }
  if (C.kind !== 'content') pageParts()

  function group(ns, ways, evs, more) {
    var o = chrome[ns] || (chrome[ns] = {})
    ways.forEach(function (w) { o[w] = way(ns + '.' + w) })
    ;(evs || []).forEach(function (e) { o[e] = on(ns + '.' + e) })
    return Object.assign(o, more || {})
  }
  // What only the extension's own pages get, as in Chrome.
  function pageParts() {
    var has = function (p) { return C.perms.indexOf(p) >= 0 }
    group('runtime', ['openOptionsPage', 'getPlatformInfo', 'reload', 'setUninstallURL', 'getContexts'], ['onInstalled', 'onStartup', 'onSuspend', 'onSuspendCanceled', 'onUpdateAvailable', 'onMessageExternal', 'onConnectExternal', 'onUserScriptMessage'], {
      getBackgroundPage: function (cb) { cb && cb(C.kind === 'background' ? G : null) },
      requestUpdateCheck: function (cb) { cb && cb('no_update'); return Promise.resolve({ status: 'no_update' }) },
    })
    chrome.extension.getBackgroundPage = function () { return C.kind === 'background' ? G : null }
    chrome.extension.getViews = function () { return [G] }
    chrome.extension.isAllowedIncognitoAccess = function (cb) { cb && cb(C.inSecure); return Promise.resolve(C.inSecure) }
    chrome.extension.isAllowedFileSchemeAccess = function (cb) { cb && cb(false); return Promise.resolve(false) }
    var tabs = group('tabs', ['query', 'get', 'getCurrent', 'create', 'update', 'remove', 'reload', 'duplicate', 'goBack', 'goForward', 'captureVisibleTab', 'getZoom', 'setZoom', 'detectLanguage', 'move', 'highlight', 'group', 'ungroup', 'discard'],
      ['onCreated', 'onUpdated', 'onActivated', 'onRemoved', 'onMoved', 'onReplaced', 'onHighlighted', 'onAttached', 'onDetached', 'onZoomChange'], { TAB_ID_NONE: -1, TAB_INDEX_NONE: -1, TabStatus: { LOADING: 'loading', COMPLETE: 'complete', UNLOADED: 'unloaded' } })
    tabs.sendMessage = function (id, msg, o, cb) { if (typeof o === 'function') { cb = o; o = null } return call('tabs.send', [id, msg === undefined ? null : msg, o || null].concat(cb || [])) }
    tabs.connect = function (tab, info) {
      info = info || {}
      var id = me + ':' + ++seq, p = Port(id, info.name || '')
      tell('port.open', [id, info.name || '', tab, info.frameId === undefined ? null : info.frameId])
      return p
    }
    var inject = function (kind) {
      return function (tab, d, cb) {
        if (typeof tab !== 'number') { cb = d; d = tab; tab = null }
        return call('scripting.old', [kind, tab, d].concat(cb || []))
      }
    }
    if (!C.v3) { tabs.executeScript = inject('js'); tabs.insertCSS = inject('css'); tabs.removeCSS = inject('nocss') }
    if (has('scripting')) group('scripting', ['insertCSS', 'removeCSS', 'registerContentScripts', 'unregisterContentScripts', 'getRegisteredContentScripts', 'updateContentScripts'], [], {
      executeScript: function (d, cb) {
        d = Object.assign({}, d)
        var f = d.func || d.function
        if (f) { d.func = String(f); delete d.function }
        if (d.args) d.args = J.p(J.s(d.args))
        return call('scripting.executeScript', [d].concat(cb || []))
      }, ExecutionWorld: { ISOLATED: 'ISOLATED', MAIN: 'MAIN', USER_SCRIPT: 'USER_SCRIPT' }, StyleOrigin: { AUTHOR: 'AUTHOR', USER: 'USER' },
    })
    var button = function (ns) {
      return group(ns, ['setBadgeText', 'getBadgeText', 'setBadgeBackgroundColor', 'getBadgeBackgroundColor', 'setBadgeTextColor', 'getBadgeTextColor', 'setTitle', 'getTitle', 'setPopup', 'getPopup', 'enable', 'disable', 'isEnabled', 'openPopup', 'getUserSettings', 'show', 'hide'], ['onClicked', 'onUserSettingsChanged'], {
        // Pictures drawn in code are sent as a PNG.
        setIcon: function (d, cb) {
          d = Object.assign({}, d)
          var i = d.imageData
          if (i && !(i instanceof ImageData)) { var k = Object.keys(i).sort(function (a, b) { return b - a })[0]; i = i[k] }
          if (i) { var c = document.createElement('canvas'); c.width = i.width; c.height = i.height; c.getContext('2d').putImageData(i, 0, 0); d.data = c.toDataURL(); delete d.imageData }
          return call(ns + '.setIcon', [d].concat(cb || []))
        },
      })
    }
    if (C.v3) button('action')
    else { chrome.browserAction = button('action'); chrome.pageAction = chrome.browserAction; delete chrome.action }
    group('windows', ['get', 'getCurrent', 'getLastFocused', 'getAll', 'create', 'update', 'remove'], ['onCreated', 'onRemoved', 'onFocusChanged', 'onBoundsChanged'], { WINDOW_ID_NONE: -1, WINDOW_ID_CURRENT: -2, WindowType: { NORMAL: 'normal', POPUP: 'popup' }, WindowState: { NORMAL: 'normal' } })
    group('permissions', ['contains', 'getAll', 'request', 'remove'], ['onAdded', 'onRemoved'])
    group('management', ['getSelf'], [])
    group('commands', ['getAll'], ['onCommand'])
    if (has('alarms')) group('alarms', ['get', 'getAll', 'clear', 'clearAll'], ['onAlarm'], { create: function (n, o, cb) { if (typeof n === 'object') { cb = o; o = n; n = '' } return call('alarms.create', [n, o].concat(cb || [])) } })
    if (has('contextMenus') || has('menus')) {
      var menus = group('contextMenus', ['remove', 'removeAll'], ['onClicked'], {
        ContextType: {}, ItemType: { NORMAL: 'normal', CHECKBOX: 'checkbox', RADIO: 'radio', SEPARATOR: 'separator' }, ACTION_MENU_TOP_LEVEL_LIMIT: 6,
        create: function (o, cb) {
          o = Object.assign({}, o)
          if (o.id === undefined) o.id = 'm' + ++seq
          if (o.onclick) { clicks[o.id] = o.onclick; delete o.onclick }
          ask('contextMenus.create', [o]).then(function () { cb && cb() }, function (e) { lastError = { message: e.message }; try { cb && cb() } finally { lastError = undefined } })
          return o.id
        },
        update: function (id, o, cb) { o = Object.assign({}, o); if (o.onclick) { clicks[id] = o.onclick; delete o.onclick } return call('contextMenus.update', [id, o].concat(cb || [])) },
      })
      var clicks = {}
      menus.onClicked.addListener(function (i, t) { if (clicks[i.menuItemId]) clicks[i.menuItemId](i, t) })
      ;['all', 'page', 'selection', 'link', 'editable', 'image', 'video', 'audio', 'action'].forEach(function (t) { menus.ContextType[t.toUpperCase()] = t })
      chrome.menus = menus
    }
    if (has('notifications')) group('notifications', ['clear', 'getAll', 'update'], ['onClicked', 'onClosed', 'onButtonClicked', 'onPermissionLevelChanged'], {
      create: function (id, o, cb) { if (typeof id !== 'string') { cb = o; o = id; id = 'n' + ++seq } return call('notifications.create', [id, o].concat(cb || [])) },
      getPermissionLevel: function (cb) { cb && cb('granted'); return Promise.resolve('granted') },
    })
    if (has('cookies')) group('cookies', ['get', 'getAll', 'set', 'remove', 'getAllCookieStores'], ['onChanged'], { SameSiteStatus: { NO_RESTRICTION: 'no_restriction', LAX: 'lax', STRICT: 'strict', UNSPECIFIED: 'unspecified' } })
    if (has('webNavigation')) group('webNavigation', ['getFrame', 'getAllFrames'], ['onBeforeNavigate', 'onCommitted', 'onDOMContentLoaded', 'onCompleted', 'onErrorOccurred', 'onHistoryStateUpdated', 'onReferenceFragmentUpdated', 'onCreatedNavigationTarget', 'onTabReplaced'])
    // Never told of anything, but asking to be must not break the extension.
    if (has('webRequest')) group('webRequest', ['handlerBehaviorChanged'], ['onBeforeRequest', 'onBeforeSendHeaders', 'onSendHeaders', 'onHeadersReceived', 'onAuthRequired', 'onResponseStarted', 'onBeforeRedirect', 'onCompleted', 'onErrorOccurred', 'onActionIgnored'], { ResourceType: {}, OnBeforeSendHeadersOptions: {}, OnHeadersReceivedOptions: {}, OnBeforeRequestOptions: {}, MAX_HANDLER_BEHAVIOR_CHANGED_CALLS_PER_10_MINUTES: 20 })
    if (has('declarativeNetRequest') || has('declarativeNetRequestWithHostAccess')) group('declarativeNetRequest', ['updateDynamicRules', 'getDynamicRules', 'updateSessionRules', 'getSessionRules', 'updateEnabledRulesets', 'getEnabledRulesets', 'getAvailableStaticRuleCount', 'isRegexSupported', 'setExtensionActionOptions', 'getMatchedRules', 'updateStaticRules', 'getDisabledRuleIds'], ['onRuleMatchedDebug'], {
      MAX_NUMBER_OF_DYNAMIC_AND_SESSION_RULES: 5000, MAX_NUMBER_OF_DYNAMIC_RULES: 5000, MAX_NUMBER_OF_SESSION_RULES: 5000, MAX_NUMBER_OF_REGEX_RULES: 1000, GUARANTEED_MINIMUM_STATIC_RULES: 5000, DYNAMIC_RULESET_ID: '_dynamic', SESSION_RULESET_ID: '_session',
      RuleActionType: { BLOCK: 'block', REDIRECT: 'redirect', ALLOW: 'allow', UPGRADE_SCHEME: 'upgradeScheme', MODIFY_HEADERS: 'modifyHeaders', ALLOW_ALL_REQUESTS: 'allowAllRequests' },
      ResourceType: { MAIN_FRAME: 'main_frame', SUB_FRAME: 'sub_frame', STYLESHEET: 'stylesheet', SCRIPT: 'script', IMAGE: 'image', FONT: 'font', OBJECT: 'object', XMLHTTPREQUEST: 'xmlhttprequest', PING: 'ping', MEDIA: 'media', WEBSOCKET: 'websocket', OTHER: 'other' }, HeaderOperation: { APPEND: 'append', SET: 'set', REMOVE: 'remove' },
    })
    if (has('downloads')) group('downloads', ['download', 'search', 'open', 'show', 'erase', 'cancel', 'pause', 'resume'], ['onCreated', 'onChanged', 'onErased', 'onDeterminingFilename'])
    if (has('history')) group('history', ['search', 'getVisits', 'addUrl', 'deleteUrl', 'deleteAll'], ['onVisited', 'onVisitRemoved'])
    if (has('bookmarks')) group('bookmarks', ['getTree', 'search', 'get', 'getChildren', 'create', 'remove', 'getRecent'], ['onCreated', 'onRemoved', 'onChanged', 'onMoved'])
    if (has('idle')) group('idle', [], ['onStateChanged'], { queryState: function (n, cb) { cb && cb('active'); return Promise.resolve('active') }, setDetectionInterval: function () {} })
    if (has('sidePanel')) group('sidePanel', ['open', 'close', 'setOptions', 'getOptions', 'setPanelBehavior', 'getPanelBehavior'], ['onOpened', 'onClosed'])
    if (has('offscreen')) {
      var frame = null
      chrome.offscreen = {
        Reason: new Proxy({}, { get: function (_, k) { return k } }),
        createDocument: function (o, cb) {
          var p = new Promise(function (ok, no) {
            if (frame) return no(new Error('Only a single offscreen document may be created.'))
            frame = document.createElement('iframe')
            frame.onload = function () { ok() }
            frame.src = getURL(String(o.url).replace(base, ''))
            document.documentElement.appendChild(frame)
          })
          if (cb) p.then(function () { cb() }, function (e) { lastError = { message: e.message }; cb(); lastError = undefined })
          return p
        },
        closeDocument: function (cb) { if (frame) frame.remove(); frame = null; if (cb) cb(); return Promise.resolve() },
        hasDocument: function (cb) { if (cb) cb(!!frame); return Promise.resolve(!!frame) },
      }
    }
    // Chrome lets extension pages reach the sites they have access to; a plain page may not, so the app asks for them.
    if (!C.noNet) netParts()
    // Files an extension page makes itself, like exported settings.
    var saves = function (a) {
      if (!a.hasAttribute('download') || !/^(blob|data):/.test(a.href)) return false
      G.fetch.call(G, a.href).then(function (r) { return r.blob() }).then(b64).then(function (b) { tell('page.save', [a.download || 'file', b.type, b.data]) }).catch(oops)
      return true
    }
    if (G.HTMLAnchorElement) {
      var click = HTMLAnchorElement.prototype.click
      HTMLAnchorElement.prototype.click = function () { if (!saves(this)) return click.call(this) }
      G.addEventListener('click', function (e) { var a = e.target && e.target.closest && e.target.closest('a[download]'); if (a && saves(a)) e.preventDefault() }, true)
    }
    if (C.kind === 'background') workerParts()
    if (C.kind === 'page' && top) popupParts()
  }
  function b64(blob) {
    return new Promise(function (ok, no) {
      var r = new FileReader()
      r.onload = function () { ok({ type: blob.type, data: String(r.result).split(',')[1] || '' }) }
      r.onerror = function () { no(r.error) }
      r.readAsDataURL(blob)
    })
  }
  function bytes(s) { var b = atob(s), a = new Uint8Array(b.length); for (var i = 0; i < b.length; i++) a[i] = b.charCodeAt(i); return a }
  function netParts() {
    var far = function (u) { return /^https?:/.test(u) && u.indexOf(base) !== 0 && hits(C.hosts, u.split('#')[0]) }
    var plain = G.fetch.bind(G)
    var native = function (q) {
      return ask('net.fetch', [q]).then(function (r) { r.bytes = bytes(r.body); return r })
    }
    G.fetch = function (input, init) {
      var req
      try { req = new Request(input, init) } catch (e) { return Promise.reject(e) }
      if (!far(req.url)) return plain(input, init)
      var signal = (init && init.signal) || (input && input.signal)
      if (signal && signal.aborted) return Promise.reject(signal.reason)
      var body = req.method === 'GET' || req.method === 'HEAD' ? Promise.resolve(null) : req.blob().then(function (b) { return b.size ? b64(b) : null })
      var go = body.then(function (b) {
        return native({ url: req.url, method: req.method, headers: Array.from(req.headers), body: b && b.data, cookies: req.credentials !== 'omit', redirect: req.redirect, cache: req.cache })
      }).then(function (r) {
        var empty = r.status === 204 || r.status === 205 || r.status === 304 || req.method === 'HEAD'
        var a = new Response(empty ? null : r.bytes, { status: r.status < 200 ? 200 : r.status, statusText: r.reason, headers: r.headers.filter(function (h) { try { new Headers([h]); return true } catch (e) { return false } }) })
        Object.defineProperty(a, 'url', { value: r.url })
        Object.defineProperty(a, 'redirected', { value: r.url !== req.url })
        return a
      }, function (e) { throw new TypeError('Failed to fetch: ' + e.message) })
      if (!signal) return go
      return Promise.race([go, new Promise(function (_, no) { signal.addEventListener('abort', function () { no(signal.reason) }) })])
    }
    var Old = G.XMLHttpRequest
    if (!Old) return
    var STATES = { UNSENT: 0, OPENED: 1, HEADERS_RECEIVED: 2, LOADING: 3, DONE: 4 }
    // One that turns into an ordinary request when the address is the extension's own.
    G.XMLHttpRequest = class XMLHttpRequest extends EventTarget {
      constructor() {
        super()
        Object.assign(this, { readyState: 0, status: 0, statusText: '', response: '', responseURL: '', responseType: '', timeout: 0, withCredentials: false, upload: new EventTarget() })
        this._h = []; this._mime = null; this._bytes = null; this._run = 0
        ;['readystatechange', 'load', 'loadend', 'loadstart', 'progress', 'error', 'abort', 'timeout'].forEach((t) => { this['on' + t] = null; this.addEventListener(t, (e) => { if (typeof this['on' + t] === 'function') this['on' + t](e) }) })
      }
      _to(s) { this.readyState = s; this.dispatchEvent(new Event('readystatechange')) }
      _say(t) { this.dispatchEvent(new ProgressEvent(t, { lengthComputable: !!this._bytes, loaded: this._bytes ? this._bytes.length : 0, total: this._bytes ? this._bytes.length : 0 })) }
      open(method, url, async) { this._q = { method: String(method).toUpperCase(), url: new URL(url, location.href).href }; this._sync = async === false; this._h = []; this._to(1) }
      setRequestHeader(k, v) { this._h.push([k, String(v)]) }
      overrideMimeType(m) { this._mime = m }
      getAllResponseHeaders() { return (this._rh || []).map((h) => h[0].toLowerCase() + ': ' + h[1]).join('\r\n') + (this._rh ? '\r\n' : '') }
      getResponseHeader(k) { var v = (this._rh || []).filter((h) => h[0].toLowerCase() === String(k).toLowerCase()).map((h) => h[1]); return v.length ? v.join(', ') : null }
      get responseText() { return typeof this.response === 'string' ? this.response : '' }
      get responseXML() { return this.responseType === 'document' ? this.response : null }
      abort() { this._run++; if (this.readyState > 1 && this.readyState < 4) { this._to(4); this._say('abort'); this._say('loadend') } this.readyState = 0 }
      send(body) {
        var run = ++this._run
        if (this._sync || !far(this._q.url)) return this._near(body)
        this._say('loadstart')
        var q = Object.assign({ headers: this._h.slice(), cookies: this.withCredentials, redirect: 'follow' }, this._q)
        var ready = body === undefined || body === null ? Promise.resolve(null) : new Response(body).blob().then((b) => { if (b.type && !q.headers.some((h) => h[0].toLowerCase() === 'content-type')) q.headers.push(['Content-Type', b.type]); return b64(b) })
        if (this.timeout) setTimeout(() => { if (run === this._run && this.readyState < 4) { this._run++; this._to(4); this._say('timeout'); this._say('loadend') } }, this.timeout)
        ready.then((b) => { q.body = b && b.data; return native(q) }).then((r) => { if (run === this._run) this._got(r.status, r.reason, r.url, r.headers, r.bytes) }, () => {
          if (run !== this._run) return
          this._to(4); this._say('error'); this._say('loadend')
        })
      }
      _near(body) {
        var x = new Old()
        x.open(this._q.method, this._q.url, !this._sync)
        this._h.forEach((h) => x.setRequestHeader(h[0], h[1]))
        if (this._sync) {
          // A sync request may not ask for bytes, so it comes as plain letters, one for each byte.
          x.overrideMimeType('text/plain; charset=x-user-defined')
          x.send(body)
          var a = Uint8Array.from(x.responseText, (c) => c.charCodeAt(0) & 255)
          return this._got(x.status, x.statusText, x.responseURL, this._read(x), a)
        }
        x.responseType = 'arraybuffer'
        x.onload = () => this._got(x.status, x.statusText, x.responseURL, this._read(x), new Uint8Array(x.response))
        x.onerror = () => { this._to(4); this._say('error'); this._say('loadend') }
        x.send(body)
      }
      _read(x) { return x.getAllResponseHeaders().trim().split(/[\r\n]+/).filter(Boolean).map((l) => { var i = l.indexOf(':'); return [l.slice(0, i), l.slice(i + 1).trim()] }) }
      _got(status, reason, url, headers, data) {
        this.status = status; this.statusText = reason; this.responseURL = url; this._rh = headers; this._bytes = data
        this._to(2)
        var type = this._mime || this.getResponseHeader('content-type') || ''
        this.response = decode(data, this.responseType, type)
        this._to(3); this._say('progress'); this._to(4); this._say('load'); this._say('loadend')
      }
    }
    Object.assign(G.XMLHttpRequest, STATES)
    Object.assign(G.XMLHttpRequest.prototype, STATES)
  }
  function decode(data, kind, type) {
    if (kind === 'arraybuffer') return data.buffer
    if (kind === 'blob') return new Blob([data], { type: type })
    var set = /charset="?([\w-]+)/i.exec(type), text
    try { text = new TextDecoder(set ? set[1] : 'utf-8').decode(data) } catch (e) { text = new TextDecoder().decode(data) }
    if (kind === 'json') { try { return J.p(text) } catch (e) { return null } }
    if (kind === 'document') return new DOMParser().parseFromString(text, /xml/.test(type) && !/html/.test(type) ? 'text/xml' : 'text/html')
    return text
  }
  // A background worker runs in a hidden page here, so what a worker has and a page doesn't is added.
  function workerParts() {
    G.importScripts = function () {
      Array.prototype.forEach.call(arguments, function (u) {
        var x = new XMLHttpRequest()
        x.open('GET', new URL(u, C.script ? getURL(C.script) : location.href).href, false)
        x.send()
        if (x.status !== 200) throw new Error("importScripts couldn't load " + u)
        ;(0, eval)(x.responseText + '\n//# sourceURL=' + u)
      })
    }
    if (C.script) {
      G.skipWaiting = function () { return Promise.resolve() }
      G.clients = { claim: function () { return Promise.resolve() }, matchAll: function () { return Promise.resolve([]) }, openWindow: function (u) { return ask('tabs.create', [{ url: u }]) } }
      try { Object.defineProperty(G, 'registration', { value: { scope: base, active: { state: 'activated' }, showNotification: function (t, o) { return ask('notifications.create', ['n' + ++seq, Object.assign({ title: t, message: (o && o.body) || '' })]) } } }) } catch (e) {}
      G.addEventListener('load', function () {
        ;['install', 'activate'].forEach(function (t) { var e = new Event(t); e.waitUntil = function () {}; G.dispatchEvent(e) })
      })
    }
    G.addEventListener('load', function () { setTimeout(function () { tell('_ready') }, 0) })
  }
  // Tells the app how big the page wants to be, the way Chrome fits a popup to its page.
  function popupParts() {
    G.close = function () { tell('page.close') }
    G.addEventListener('DOMContentLoaded', function () {
      var said = ''
      var look = function () {
        var d = document.documentElement, b = document.body
        if (!b) return
        var bs = getComputedStyle(b), r = b.getBoundingClientRect()
        var w = Math.ceil(Math.max(r.width + parseFloat(bs.marginLeft) + parseFloat(bs.marginRight), b.scrollWidth))
        var hh = Math.ceil(Math.max(r.height + parseFloat(bs.marginTop) + parseFloat(bs.marginBottom), b.scrollHeight, d.offsetHeight))
        if (d.scrollWidth > innerWidth) w = Math.max(w, d.scrollWidth)
        var s = w + 'x' + hh
        if (s !== said) { said = s; tell('page.size', [w, hh]) }
      }
      new ResizeObserver(look).observe(document.body)
      new MutationObserver(function () { requestAnimationFrame(look) }).observe(document.documentElement, { childList: true, subtree: true, attributes: true })
      look()
      setTimeout(look, 300)
    })
  }
  if (C.kind !== 'content') {
    G.addEventListener('error', function (e) { tell('log', ['error', (e.message || 'Error') + (e.filename ? ' (' + e.filename.replace(base, '') + ':' + e.lineno + ')' : '')]) })
    G.addEventListener('unhandledrejection', function (e) { tell('log', ['error', String((e.reason && e.reason.stack) || e.reason)]) })
  }
  G.addEventListener('pagehide', function () { tell('_bye') })
  tell('_hello', [C.kind, here(), top])
  if (!C.open || C.kind !== 'content') {
    try { Object.defineProperty(G, 'chrome', { value: chrome, configurable: true, writable: true, enumerable: true }) } catch (e) { G.chrome = chrome }
    G.browser = chrome
    if (C.kind === 'content') Object.defineProperty(G, C.b + '_run', { value: run })
  }
  var late = function (at, f) {
    var go = function () { try { f() } catch (e) { oops(e) } }
    if (at === 'document_start') return go()
    if (document.readyState !== 'loading') return go()
    if (at === 'document_body') {
      var o = new MutationObserver(function () { if (document.body) { o.disconnect(); go() } })
      if (document.body) return go()
      return o.observe(document, { childList: true, subtree: true })
    }
    document.addEventListener('DOMContentLoaded', at === 'document_idle' ? function () { setTimeout(go, 0) } : go, { once: true })
  }
  return {
    // Runs one entry of content_scripts here if it's for this frame.
    run: function (i, css, f) {
      var m = C.scripts[i]
      if (!fits(m, here())) return
      if (css) style('own' + i, css)
      if (f) late(m.at, function () { f.call(G, chrome, chrome) })
    },
  }
}
