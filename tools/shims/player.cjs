// The video player's page script in a real Chrome, about 30 s: CHROMIUM=google-chrome xvfb-run -a node tools/shims/player.cjs
// It needs a screen, a made-up one will do, since Chrome without one refuses to fill it.
// Talks to Chrome by itself (Node 22 or later), so there's nothing to install.
const fs = require('fs'), os = require('os'), path = require('path'), http = require('http'), { spawn } = require('child_process')
const src = fs.readFileSync(path.join(__dirname, '../../app/src/main/java/com/zr/securify/web/VideoScript.kt'), 'utf8')
const SCRIPT = src.split('SCRIPT = """')[1].split('""".trimIndent()')[0].replace(/\$\{'\$'\}/g, '$')
  // What goes wrong is kept quiet on a real page, and said here.
  .replace(/catch \(e\) \{\}(\s*\};\s*post\(\{ kind: 'hello')/, 'catch (e) { setTimeout(() => { throw e }) }$1')
const wait = ms => new Promise(r => setTimeout(r, ms))
let bad = 0
const ok = (name, yes, x) => { console.log(yes ? 'ok  ' : 'BAD ', name, yes ? '' : JSON.stringify(x)); if (!yes) bad++ }

// A video that plays a drawing, with the page's own controls. The app's answer to "hello" comes from the address.
const page = `<!doctype html><style>body{margin:0}#box{width:640px;height:360px;background:#000}video{width:640px;height:360px}</style>
<canvas id=c width=64 height=36 hidden></canvas><div id=box><video id=v controls></video></div><script>
c.getContext('2d').fillRect(0,0,9,9); v.srcObject = c.captureStream(5); setInterval(() => c.getContext('2d').fillRect(0,0,9,9), 100)</script>`
const before = `(() => { const a = Element.prototype.attachShadow; Element.prototype.attachShadow = function (o) { return window.__root = a.call(this, { ...o, mode: 'open' }) }
  const b = window.__sfvd = { postMessage(m) { if (JSON.parse(m).kind === 'hold') window.__held = (window.__held || 0) + 1; if (JSON.parse(m).kind === 'hello') setTimeout(() => b.onmessage({ data: decodeURIComponent(location.search.slice(1)) }), 0) } } })();` + SCRIPT
const look = `new Promise(d => setTimeout(() => { const r = window.__root, v = document.getElementById('v'), f = document.fullscreenElement
  const skins = r ? [...r.children].filter(e => e.classList.contains('sf-l')) : []
  d({ made: skins.length, seen: skins.filter(e => e.style.display !== 'none' && e.getBoundingClientRect().width > 100).length, controls: v.controls, full: f ? f.id : '', over: !!r && r.host.matches(':popover-open') }) }, 700))`

;(async () => {
  const server = http.createServer((q, r) => { r.setHeader('content-type', 'text/html'); r.end(page) }).listen(0)
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'player-'))
  const chrome = spawn(process.env.CHROMIUM || 'google-chrome', ['--no-sandbox', '--no-first-run', '--remote-debugging-port=0', '--user-data-dir=' + dir, '--window-size=1000,800', 'about:blank'], { stdio: 'ignore' })
  let port; for (let i = 0; i < 300 && !port; i++) { await wait(100); try { port = fs.readFileSync(path.join(dir, 'DevToolsActivePort'), 'utf8').split('\n')[0] } catch (e) {} }
  const tab = (await (await fetch(`http://127.0.0.1:${port}/json`)).json()).find(t => t.type === 'page')
  const ws = new WebSocket(tab.webSocketDebuggerUrl); await new Promise(r => { ws.onopen = r })
  let n = 0; const open = {}
  ws.onmessage = e => { const m = JSON.parse(e.data); if (m.id) open[m.id](m); else if (m.method === 'Runtime.exceptionThrown') ok('no error on the page', false, m.params.exceptionDetails.exception?.description) }
  const ask = (method, params = {}) => new Promise(r => { open[++n] = r; ws.send(JSON.stringify({ id: n, method, params })) })
  const run = async code => { const r = await ask('Runtime.evaluate', { expression: code, awaitPromise: true, returnByValue: true, userGesture: true }); if (r.result.exceptionDetails) throw Error(JSON.stringify(r.result.exceptionDetails)); return r.result.result.value }
  await ask('Runtime.enable'); await ask('Page.enable'); await ask('Page.addScriptToEvaluateOnNewDocument', { source: before })
  const go = async told => { await ask('Page.bringToFront'); await ask('Page.navigate', { url: `http://127.0.0.1:${server.address().port}/?${encodeURIComponent(JSON.stringify({ on: false, button: false, full: false, peek: false, split: false, ...told }))}` }); await wait(900) }
  const full = id => run(`document.getElementById('${id}').requestFullscreen().then(() => 1)`), back = () => run('document.exitFullscreen().then(() => 1)')

  await go({ ctl: true, only: true })
  let s = await run(look); ok('only in full screen: the page keeps its own player', s.made === 0 && s.controls, s)
  await full('box'); s = await run(look); ok('filling the screen it is ours', s.seen === 1 && !s.controls && s.full === 'box', s)
  await back(); s = await run(look); ok('and the page has its own back', s.seen === 0 && s.controls && s.full === '', s)
  await full('v'); s = await run(look); ok('over a bare video too', s.seen === 1 && s.over && s.full === 'v', s)
  await back(); s = await run(look); ok('gone again', s.seen === 0 && !s.over && s.controls, s)
  await go({ ctl: true, only: false }); s = await run(look); ok('everywhere: ours on the page as well', s.seen === 1 && !s.controls, s)
  await full('box'); await back(); s = await run(look); ok('and it stays after full screen', s.seen === 1 && !s.controls, s)
  // The site's own player, from our menu, leaves one round button to come back by: the download button's twin, top left.
  // Both are 38 px inside a 1 px edge.
  s = await run(`new Promise(d => { const r = window.__root, L = [...r.children].find(e => e.classList.contains('sf-l')); L.querySelector('[data-a="site"]').click()
    setTimeout(() => { const b = L.querySelector('.sf-back'), k = b.getBoundingClientRect(), v = document.getElementById('v').getBoundingClientRect(), c = getComputedStyle(b)
      d({ w: k.width, h: k.height, x: k.left - v.left, y: k.top - v.top, round: c.borderRadius, back: c.backgroundColor, line: c.borderTopWidth, icon: b.querySelector('svg').getAttribute('width'), controls: document.getElementById('v').controls }) }, 300) })`)
  ok('the way back from the site player looks like the download button', s.w === 40 && s.h === 40 && s.x === 8 && s.y === 8 && s.round === '19px' && s.back === 'rgba(18, 18, 24, 0.62)' && s.line === '1px' && s.icon === '20' && s.controls, s)
  s = await run(`new Promise(d => { window.__root.querySelector('.sf-l .sf-back').click(); setTimeout(() => d({ controls: document.getElementById('v').controls }), 300) })`); ok('and it brings ours back', !s.controls, s)
  // Pictures to look at, with SHOTS=folder.
  const shot = async name => process.env.SHOTS && fs.writeFileSync(path.join(process.env.SHOTS, name + '.png'), Buffer.from((await ask('Page.captureScreenshot')).result.data, 'base64'))
  // With a mouse: the bar comes up while it moves and goes when it rests or leaves, and a right click opens the menu there.
  const mouse = (type, x, y, more = {}) => ask('Input.dispatchMouseEvent', { type, x, y, ...more })
  const click = async (x, y, button, buttons) => { await mouse('mousePressed', x, y, { button, buttons, clickCount: 1 }); await mouse('mouseReleased', x, y, { button, buttons: 0, clickCount: 1 }); await wait(250) }
  const skin = () => run(`(() => { const r = window.__root, L = [...r.children].find(e => e.classList.contains('sf-l')), m = L.querySelector('.sf-menu'), k = m.getBoundingClientRect(), v = document.getElementById('v'), b = v.getBoundingClientRect()
    const last = [...m.querySelectorAll('.sf-main .sf-row')].pop(), lr = last.getBoundingClientRect(), on = r.elementFromPoint(lr.left + lr.width / 2, lr.top + lr.height / 2)
    return { free: !!on && last.contains(on), bar: L.classList.contains('sf-on'), menu: m.classList.contains('sf-go'), x: Math.round(k.left - b.left), y: Math.round(k.top - b.top), low: Math.round(b.bottom - k.bottom), far: Math.round(b.right - k.right), paused: v.paused, held: window.__held || 0,
      rows: [...m.querySelectorAll('.sf-main .sf-row')].filter(e => e.offsetHeight).map(e => e.dataset.a).join() } })()`)
  await go({ ctl: true, only: false, on: true }); await run('v.muted = true; v.play().then(() => 1)'); await mouse('mouseMoved', 800, 600); await wait(3600)
  s = await skin(); ok('playing by itself the bar is away', !s.bar && !s.paused, s)
  await mouse('mouseMoved', 300, 150); await wait(150); s = await skin(); ok('a mouse over the video brings it up', s.bar, s)
  await wait(2000); await mouse('mouseMoved', 320, 160); await wait(2000); s = await skin(); ok('it stays while the mouse moves now and then', s.bar, s)
  await wait(1800); s = await skin(); ok('and goes when the mouse rests', !s.bar, s)
  await wait(1200); s = await skin(); ok('and stays away', !s.bar, s)
  await mouse('mouseMoved', 200, 100); await wait(150); await mouse('mouseMoved', 800, 600); await wait(900); s = await skin(); ok('leaving the video puts it away sooner', !s.bar, s)
  await mouse('mouseMoved', 200, 20); await click(200, 20, 'right', 2); s = await skin(); await shot('player-right-click')
  ok('a right click opens the menu at the mouse, and the video plays on', s.menu && s.x === 200 && s.y === 20 && !s.paused && s.held === 0 && s.rows === 'mute,snap,dl,speed,zoom,loop,site', s)
  await click(620, 340, 'right', 2); s = await skin(); ok('near the corner it stays inside', s.menu && s.far >= 8 && s.low >= 8 && s.x >= 8 && s.y >= 8, s)
  await wait(3400); s = await skin(); ok('it waits for a choice', s.menu, s)
  await click(20, 180, 'left', 1); s = await skin(); ok('a click beside it closes it', !s.menu && !s.paused, s)
  await full('box'); await wait(700); await mouse('mouseMoved', 300, 300); await click(300, 300, 'right', 2); s = await skin(); ok('in full screen too', s.menu && s.bar, s); ok('over the bar, so each row can be clicked', s.free, s); await shot('player-right-click-full'); await back()
  // Zoom. The video grows inside its own place, which our controls and the page around it keep.
  const zoom = () => run(`(() => { const r = window.__root, L = [...r.children].find(e => e.classList.contains('sf-l')), v = document.getElementById('v'), b = v.getBoundingClientRect(), k = L.getBoundingClientRect(), z = v.__sfZoom, p = L.querySelector('.sf-zp')
    const n = s => Math.round(s), c = (v.style.clipPath.match(/[\d.]+/g) || []).map(Number), vis = c.length ? { x: b.left + b.width * (c[3] ?? c[1] ?? c[0]) / 100, y: b.top + b.height * c[0] / 100, r: b.right - b.width * (c[1] ?? c[0]) / 100, b: b.bottom - b.height * (c[2] ?? c[0]) / 100 } : { x: b.left, y: b.top, r: b.right, b: b.bottom }
    return { s: +z.s.toFixed(2), x: +z.x.toFixed(3), y: +z.y.toFixed(3), skin: [k.left, k.top, k.width, k.height].map(n).join(), seen: [vis.x, vis.y, vis.r, vis.b].map(n).join(), box: [b.left, b.top, b.width, b.height].map(n), style: v.getAttribute('style'), pill: getComputedStyle(p).opacity > 0.5 ? p.textContent : '', paused: v.paused, held: L.classList.contains('sf-held'), top: scrollY } })()`)
  const wheel = (x, y, d) => ask('Input.dispatchMouseEvent', { type: 'mouseWheel', x, y, deltaX: 0, deltaY: d })
  const touch = (type, ...p) => ask('Input.dispatchTouchEvent', { type, touchPoints: p.map(([x, y], id) => ({ x, y, id })) })
  await go({ ctl: true, only: false, on: true }); await run('document.body.style.height = "3000px"; v.style.opacity = "1"; v.muted = true; v.play().then(() => 1)'); await wait(200)
  s = await zoom(); const plain = s.style
  await mouse('mouseMoved', 300, 150); await wheel(300, 150, 100); await wait(500); s = await zoom(); ok('on a page the wheel scrolls the page', s.s === 1 && s.top > 50 && s.style === plain, s); await run('scrollTo(0, 0)'); await wait(200)
  await click(160, 90, 'right', 2); await run(`[...window.__root.children].find(e => e.classList.contains('sf-l')).querySelector('.sf-row[data-a=zoom]').click()`); await wait(900); s = await zoom(); await shot('player-zoomed')
  ok('the menu zooms to 200% at the mouse, inside its own place', s.s === 2 && Math.abs(s.x - 0.25) < 0.01 && Math.abs(s.y - 0.25) < 0.01 && s.skin === '0,0,640,360' && s.seen === '0,0,640,360' && /200%/.test(s.pill) && !s.paused, s)
  await wheel(160, 90, -100); await wait(600); s = await zoom(); ok('then the wheel zooms on, and the page stays', s.s > 2.3 && s.s < 2.6 && s.top === 0 && s.seen === '0,0,640,360', s)
  const was = s; await mouse('mouseMoved', 300, 150); await mouse('mousePressed', 300, 150, { button: 'left', buttons: 1, clickCount: 1 }); for (const i of [10, 30, 60]) await mouse('mouseMoved', 300 - i, 150 - i / 2, { button: 'left', buttons: 1 }); await mouse('mouseReleased', 240, 120, { button: 'left', clickCount: 1 }); await wait(400); s = await zoom()
  ok('a drag moves the picture, and is no click', Math.abs((was.x - s.x) * 640 - 60) < 3 && Math.abs((was.y - s.y) * 360 - 30) < 3 && !s.paused && s.seen === '0,0,640,360', { was, s })
  for (const i of [1, 2, 3, 4, 5]) { await mouse('mouseMoved', 600, 300); await mouse('mousePressed', 600, 300, { button: 'left', buttons: 1, clickCount: 1 }); await mouse('mouseMoved', 300, 200, { button: 'left', buttons: 1 }); await mouse('mouseMoved', 40, 40, { button: 'left', buttons: 1 }); await mouse('mouseReleased', 40, 40, { button: 'left', clickCount: 1 }) }
  s = await zoom(); ok('and stops at its edge', Math.abs(s.x + (s.s - 1) / 2) < 0.01 && Math.abs(s.y + (s.s - 1) / 2) < 0.01 && s.seen === '0,0,640,360', s)
  for (let i = 0; i < 9; i++) await wheel(320, 180, 100); await wait(900); s = await zoom(); ok('turned back, it is as it was', s.s === 1 && s.style === plain && !s.pill, { s, plain })
  // Two fingers on the page, and one that moves it.
  await ask('Emulation.setTouchEmulationEnabled', { enabled: true, maxTouchPoints: 5 })
  const pinch = async () => { await touch('touchStart', [300, 180], [340, 180]); for (let i = 1; i <= 8; i++) { await touch('touchMove', [300 - i * 10, 180], [340 + i * 10, 180]); await wait(16) } await touch('touchEnd'); await wait(500) }
  await pinch(); s = await zoom(); ok('a pinch zooms the video and not the page', s.s > 4 && s.s < 5.2 && s.top === 0 && s.held && await run('visualViewport.scale') === 1 && !s.paused, s)
  const old = s; await touch('touchStart', [300, 180]); for (let i = 1; i <= 8; i++) { await touch('touchMove', [300, 180 + i * 10]); await wait(16) } await touch('touchEnd'); await wait(500); s = await zoom(); ok('one finger moves it, and the page stays', Math.abs((s.y - old.y) * 360 - 80) < 12 && s.top === 0 && !s.paused, { old, s })
  await run(`[...window.__root.children].find(e => e.classList.contains('sf-l')).querySelector('.sf-zp').click()`); await wait(900); s = await zoom(); ok('the whole picture again with one tap', s.s === 1 && s.style === plain, s)
  await touch('touchStart', [300, 300]); for (let i = 1; i <= 8; i++) { await touch('touchMove', [300, 300 - i * 20]); await wait(16) } await touch('touchEnd'); await wait(500); s = await zoom(); ok('and one finger scrolls the page again', s.top > 60 && !s.held, s); await run('scrollTo(0, 0)')
  // A site that centres its video with a transform of its own, and the full screen.
  await run(`v.style.cssText = 'position:absolute;left:50%;top:50%;transform:translate(-50%,-50%);width:640px;height:360px'; box.style.position = 'relative'; dispatchEvent(new Event('resize'))`); await wait(300); await pinch(); s = await zoom(); ok('with the site\'s own transform too', s.s > 4 && s.skin === '0,0,640,360' && s.seen === '0,0,640,360', s)
  await full('box'); await wait(600); s = await zoom(); ok('full screen starts with the whole picture', s.s === 1 && s.held, s); await mouse('mouseMoved', 400, 300); await wheel(400, 300, -100); await wait(600); s = await zoom(); ok('and there the wheel zooms right away', s.s > 1.15 && s.s < 1.3, s); await back(); await wait(500); s = await zoom(); ok('back on the page it is whole', s.s === 1 && !s.held, s)
  await full('v'); await wait(500); await pinch(); s = await zoom(); ok('a bare video in full screen zooms too', s.s > 4, s); await shot('player-zoomed-full'); await back(); await ask('Emulation.setTouchEmulationEnabled', { enabled: false })
  await go({ ctl: false, only: true }); await full('box'); s = await run(look); ok('a site that is left out', s.made === 0 && s.controls, s)
  ws.close(); chrome.kill(); server.close(); await wait(300); fs.rmSync(dir, { recursive: true, force: true })
  console.log(bad ? bad + ' BAD' : 'ALL OK'); process.exit(bad ? 1 : 0)
})().catch(e => { console.error(e); process.exit(1) })
