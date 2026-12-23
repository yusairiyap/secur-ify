// Runs assets/js/ext.js and gm.js in a real Chromium against a stand-in for the app, about 5 s.
// Usage: node tools/shims/test.cjs
const fs = require('fs'), path = require('path'), assert = require('assert')
const { chromium } = require('playwright')
const JS = path.join(__dirname, '../../app/src/main/assets/js')
const ext = fs.readFileSync(path.join(JS, 'ext.js'), 'utf8'), gm = fs.readFileSync(path.join(JS, 'gm.js'), 'utf8')
const ID = 'abcdefghijklmnopabcdefghijklmnop', HOME = `https://${ID}.ext.invalid/`

const base = { b: '_br', k: 'key', id: ID, open: true, bare: false, off: ['off.test'], scripts: [], words: JSON.stringify({ hello: { message: 'Hi $WHO$, $$5', placeholders: { who: { content: '$1' } } } }), manifest: '{"name":"T","manifest_version":3}', lang: 'en-MY', rtl: false, secure: false, inSecure: false, perms: ['scripting', 'alarms', 'contextMenus', 'storage'], hosts: ['^https://api\\.test/'], v3: true, script: null }
let failed = 0, ran = 0
const check = (name, got, want) => { ran++; try { assert.deepStrictEqual(got, want); console.log('ok   ' + name) } catch (e) { failed++; console.log('FAIL ' + name + '\n  got  ' + JSON.stringify(got) + '\n  want ' + JSON.stringify(want)) } }

;(async () => {
  const browser = await chromium.launch({ args: ['--no-sandbox'] })
  const context = await browser.newContext()
  const files = { 'popup.html': '<!doctype html><body style="width:300px;height:200px;margin:0">x</body>', 'data.json': '{"own":1}', 'helper.js': 'globalThis.helped = 7' }
  await context.route('**/*', r => {
    const u = new URL(r.request().url())
    if (u.origin + '/' === HOME) { const f = files[u.pathname.slice(1)]; return f ? r.fulfill({ body: f, contentType: u.pathname.endsWith('html') ? 'text/html' : u.pathname.endsWith('js') ? 'text/javascript' : 'application/json' }) : r.fulfill({ status: 404, body: '' }) }
    return r.fulfill({ body: '<!doctype html><title>p</title><body><p id=a>text</p></body>', contentType: 'text/html' })
  })
  // The app's side: remembers what it was told, answers what has an answer.
  const store = {}, heard = [], pages = {}
  const open = async (name, url, script) => {
    const p = await context.newPage()
    p.on('pageerror', e => console.log('  page error in ' + name + ': ' + e.message))
    const say = o => p.evaluate(o => window.__in(o), o)
    pages[name] = { p, say }
    await p.exposeFunction('__out', async raw => {
      const m = JSON.parse(raw)
      heard.push([name, m.m, m.a])
      const re = r => m.n && say({ n: m.n, r: r === undefined ? null : r }), no = e => say({ n: m.n, e })
      if (m.k !== 'key') return heard.push([name, 'BAD KEY'])
      if (m.m === 'storage.get') { const o = {}; for (const k of m.a[1] || Object.keys(store)) if (k in store) o[k] = store[k]; return re(o) }
      if (m.m === 'storage.set') { Object.assign(store, m.a[1]); return re() }
      if (m.m === 'runtime.send' || m.m === 'tabs.send') { const to = m.m === 'tabs.send' ? 'content' : 'page'; if (to === name) return no('nobody'); pages[to].wait = m.n; pages[to].from = say; return pages[to].say({ q: 'q' + m.n, ev: 'runtime.onMessage', a: [m.m === 'tabs.send' ? m.a[1] : m.a[0], { id: ID }] }) }
      if (m.m === '_answer') { const n = +m.a[0].slice(1), r = m.a[1], back = pages[name].from; return back(r.e ? { n, e: r.e } : { n, r: r.v === undefined ? null : r.v }) }
      if (m.m === 'port.open') return pages.page.say({ port: m.a[0], open: 'runtime.onConnect', name: m.a[1], sender: {} })
      if (m.m === 'port.post') return pages[name === 'page' ? 'content' : 'page'].say({ port: m.a[0], msg: m.a[1] })
      if (m.m === 'port.close') return pages[name === 'page' ? 'content' : 'page'].say({ port: m.a[0], shut: true })
      if (m.m === 'net.fetch' || m.m === 'gm.fetch') { const q = m.a[0]; if (q.url.includes('fail')) return no('gone'); return re({ status: 201, reason: 'Made', url: q.url, headers: [['Content-Type', 'application/json'], ['X-Q', q.method]], body: Buffer.from(JSON.stringify({ sent: q.body && Buffer.from(q.body, 'base64').toString(), m: q.method, é: 'ü' })).toString('base64') }) }
      if (m.m === '_door') return p.evaluate(([d]) => { window[d.door](d.key, function (chrome) { return chrome.runtime.id.length + (function (a) { return a })(2) }) }, [pages[name].door])
      if (m.m === 'tabs.get') return no('No tab with id: 9.')
      if (m.m === 'gm.open') return re('t1')
      re(null)
    })
    await p.addInitScript(`{ const b = { onmessage: null, postMessage: s => window.__out(s) }; window._br = b; window.__in = o => b.onmessage({ data: JSON.stringify(o) }) }`)
    await p.addInitScript(script)
    await p.goto(url)
    return p
  }

  // An extension's page.
  const page = await open('page', HOME + 'popup.html', `(function(){${ext}\nsecurifyExt(${JSON.stringify({ ...base, kind: 'page' })})})();`)
  check('bridge is hidden', await page.evaluate(() => typeof window._br), 'undefined')
  check('words with holes', await page.evaluate(() => chrome.i18n.getMessage('Hello', ['Ana'])), 'Hi Ana, $5')
  check('getURL', await page.evaluate(() => chrome.runtime.getURL('/a.png')), HOME + 'a.png')
  check('storage with defaults', await page.evaluate(async () => { await chrome.storage.local.set({ a: { b: [1] } }); return chrome.storage.local.get({ a: 0, c: 5 }) }), { a: { b: [1] }, c: 5 })
  check('storage with a callback', await page.evaluate(() => new Promise(y => chrome.storage.sync.get('a', y))), { a: { b: [1] } })
  check('lastError', await page.evaluate(() => new Promise(y => chrome.tabs.get(9, t => y([t === undefined, chrome.runtime.lastError.message])))), [true, 'No tab with id: 9.'])
  check('lastError is gone after', await page.evaluate(() => chrome.runtime.lastError === undefined), true)
  check('promise fails', await page.evaluate(() => chrome.tabs.get(9).catch(e => e.message)), 'No tab with id: 9.')
  check('fetch goes through the app', await page.evaluate(async () => { const r = await fetch('https://api.test/x', { method: 'POST', body: 'hé' }); return [r.status, r.url, r.headers.get('x-q'), await r.json()] }), [201, 'https://api.test/x', 'POST', { sent: 'hé', m: 'POST', é: 'ü' }])
  check('fetch fails like a browser', await page.evaluate(() => fetch('https://api.test/fail').catch(e => e.name)), 'TypeError')
  check('own files stay local', await page.evaluate(async () => (await fetch('data.json')).json()), { own: 1 })
  check('XMLHttpRequest far', await page.evaluate(() => new Promise(y => { const x = new XMLHttpRequest(); x.open('PUT', 'https://api.test/y'); x.responseType = 'json'; x.onload = () => y([x.status, x.readyState, x.response.sent, x.getResponseHeader('X-Q')]); x.send('body') })), [201, 4, 'body', 'PUT'])
  check('XMLHttpRequest own, waiting', await page.evaluate(() => { const x = new XMLHttpRequest(); x.open('GET', 'data.json', false); x.send(); return [x.status, x.responseText] }), [200, '{"own":1}'])
  await page.waitForTimeout(400)
  check('popup size', heard.filter(h => h[1] === 'page.size').pop()?.[2], [300, 200])
  check('only what it may use', await page.evaluate(() => [typeof chrome.scripting, typeof chrome.cookies, typeof chrome.browserAction, typeof chrome.action]), ['object', 'undefined', 'undefined', 'object'])
  check('menu lines', await page.evaluate(() => chrome.contextMenus.create({ id: 'x', title: 'T' })), 'x')

  // Its content script on a site.
  const rule = [{ m: ['^https://site\\.test/'], x: [], g: [], y: [], f: false, at: 'document_end' }]
  const put = (css, js) => `(function(){${ext}\nvar X=securifyExt(${JSON.stringify({ ...base, kind: 'content', scripts: rule })});if(!X)return;X.run(0,${JSON.stringify(css)},function(chrome,browser){${js}})})();`
  const site = await open('content', 'https://site.test/a', put('#a{color:rgb(1,2,3)}', 'window.__x=chrome;window.__saw=document.getElementById("a").textContent;chrome.runtime.onMessage.addListener(function(m,s,r){setTimeout(function(){r({got:m})},5);return true})'))
  check('content script runs late', await site.evaluate(() => window.__saw), 'text')
  check('its style sheet works', await site.evaluate(() => getComputedStyle(document.getElementById('a')).color), 'rgb(1, 2, 3)')
  check('chrome is not on the page', await site.evaluate(() => [typeof (window.chrome || {}).storage, typeof window._br]), ['undefined', 'undefined'])
  check('no page calls for scripts', await site.evaluate(() => typeof __x.tabs), 'undefined')
  await page.evaluate(() => { chrome.runtime.onMessage.addListener((m, s, r) => { if (m.now) r(m.now + 1); else return Promise.resolve('late') }) })
  check('message answered at once', await site.evaluate(() => __x.runtime.sendMessage({ now: 1 })), 2)
  check('message answered by promise', await site.evaluate(() => __x.runtime.sendMessage({ x: 1 })), 'late')
  check('message to a tab, answered later', await page.evaluate(() => chrome.tabs.sendMessage(1, 'hey')), { got: 'hey' })
  await page.evaluate(() => { chrome.runtime.onConnect.addListener(p => p.onMessage.addListener(m => p.postMessage([p.name, m]))) })
  check('port there and back', await site.evaluate(() => new Promise(y => { const p = __x.runtime.connect({ name: 'n' }); p.onMessage.addListener(m => { p.disconnect(); y(m) }); p.postMessage(5) })), ['n', 5])
  pages.content.door = { door: '_d', key: 'q', job: 'j1' }
  await pages.content.say(pages.content.door)
  await site.waitForTimeout(100)
  check('code run on tap', heard.filter(h => h[1] === '_ran').pop()?.[2], ['j1', 34])
  check('its door closes', await site.evaluate(() => typeof window._d), 'undefined')

  // Not where it doesn't belong.
  const other = await open('other', 'https://other.test/', put(null, 'window.__ran=1'))
  check('not on other sites', await other.evaluate(() => typeof window.__ran), 'undefined')

  // A background worker.
  const bg = await open('bg', HOME + 'popup.html', `(function(){${ext}\nsecurifyExt(${JSON.stringify({ ...base, kind: 'background', script: 'worker/w.js' })})})();`)
  check('importScripts', await bg.evaluate(() => { importScripts('/helper.js'); return globalThis.helped }), 7)
  check('it says when it is ready', heard.some(h => h[0] === 'bg' && h[1] === '_ready'), true)

  // A userscript.
  const facts = { b: '_br', k: 'key', rules: ['^https://site\\.test/'], not: [], off: [], frames: true, at: 'document_idle', grants: ['GM_getValue', 'GM_setValue', 'GM_xmlhttpRequest', 'GM.xmlHttpRequest', 'GM_addStyle', 'GM_registerMenuCommand', 'GM_getResourceText', 'GM_addValueChangeListener'], info: { script: { name: 'S', version: '2' } }, values: { n: { deep: 1 } }, texts: { r: { text: 'res', type: 'text/plain', data: 'cmVz' } } }
  const us = await open('gm', 'https://site.test/b', `(function(){${gm}\nvar X=securifyScript(${JSON.stringify(facts)});if(!X)return;X.run(function(){window.__gm=X})})();`)
  await us.waitForFunction(() => window.__gm)
  check('values', await us.evaluate(() => { const g = __gm.old; g.GM_getValue('n').deep = 9; g.GM_setValue('m', [2]); return [g.GM_getValue('n'), g.GM_getValue('m'), g.GM_getValue('no', 'd')] }), [{ deep: 1 }, [2], 'd'])
  check('values reach the app', heard.filter(h => h[1] === 'gm.set').pop()[2], [{ m: { v: [2] } }])
  check('request with callbacks', await us.evaluate(() => new Promise(y => __gm.old.GM_xmlhttpRequest({ url: 'https://api.test/', method: 'post', data: 'q=1', onload: r => y([r.status, JSON.parse(r.responseText).sent, r.responseHeaders.includes('x-q: POST')]) }))), [201, 'q=1', true])
  check('request with a promise fails', await us.evaluate(() => __gm.GM.xmlHttpRequest({ url: 'https://api.test/fail' }).catch(e => e.error)), 'gone')
  check('only what it asked for', await us.evaluate(() => [typeof __gm.old.GM_openInTab, typeof __gm.GM.openInTab]), ['undefined', 'undefined'])
  check('resource', await us.evaluate(() => __gm.old.GM_getResourceText('r')), 'res')
  await us.evaluate(() => { __gm.old.GM_registerMenuCommand('Go', () => { window.__went = 1 }); __gm.old.GM_addValueChangeListener('n', (k, a, b, far) => { window.__chg = [k, a, b, far] }) })
  const line = heard.filter(h => h[1] === 'gm.menu').pop()[2]
  await pages.gm.say({ ev: 'menu', a: [line[0]] })
  await pages.gm.say({ ev: 'values', a: [{ n: { v: 3 } }] })
  check('menu command', await us.evaluate(() => window.__went), 1)
  check('value changed in another tab', await us.evaluate(() => window.__chg), ['n', { deep: 1 }, 3, true])
  check('nobody else spoke', heard.filter(h => h[1] === 'BAD KEY').length, 0)
  const errors = heard.filter(h => h[1] === 'log')
  check('no errors logged', errors.map(e => e[2]), [])
  await browser.close()
  console.log(failed ? `${failed} of ${ran} failed` : `All ${ran} passed`)
  process.exit(failed ? 1 : 0)
})()
