// Notes on a page and scrolling with the middle button, in a real Chrome, about 30 s: CHROMIUM=google-chrome xvfb-run -a node tools/shims/pins.cjs
// Talks to Chrome by itself (Node 22 or later), so there's nothing to install. SHOTS=folder keeps pictures.
const fs = require('fs'), os = require('os'), path = require('path'), http = require('http'), { spawn } = require('child_process')
const at = f => fs.readFileSync(path.join(__dirname, '../../app/src/main/java/com/zr/securify/web', f), 'utf8')
const part = n => at('PageParts.kt').split(`val ${n} = """`)[1].split('""".trimIndent()')[0]
const SCRIPT = at('TabHolder.kt').split('val MOUSE_SCRIPT = """')[1].split('""".trimIndent()')[0].replace(/\$\{PageParts\.(\w+)\}/g, (_, n) => part(n))
const wait = ms => new Promise(r => setTimeout(r, ms))
let bad = 0
const ok = (name, yes, x) => { console.log(yes ? 'ok  ' : 'BAD ', name, yes ? '' : JSON.stringify(x)); if (!yes) bad++ }

const page = `<!doctype html><meta name=viewport content="width=device-width"><style>body{margin:0;font:16px sans-serif}main{padding:110px 40px 1800px}input,textarea{display:block;width:240px;height:36px;margin:0 0 84px;box-sizing:border-box}
#box{width:300px;height:120px;overflow:auto;border:1px solid}#box div{height:900px;width:900px}</style><main>
<label for=m>Email</label><input id=m name=email type=email placeholder="you@example.com"><input id=pw type=password aria-label="Password">
<textarea name=about></textarea><select id=s><option>Choose<option value=my>Malaysia<option value=sg>Singapore</select>
<section id=card style="margin-top:100px;width:400px;padding:20px;background:#eee"><h2>Delivery</h2><p>Arrives on Friday</p></section><div id=box><div>Scrolls</div></div><a id=l href="/other">A link</a></main>
<script>window.heard=[];const M=document.getElementById('m');M.addEventListener('input',e=>heard.push('input:'+e.target.value));M.addEventListener('change',()=>heard.push('change'));document.addEventListener('click',()=>heard.push('click'));
// The site puts the value back unless it heard of it, as many do.
setInterval(()=>{if(M.value&&!heard.some(h=>h==='input:'+M.value))M.value=''},50)</script>`
const before = `(() => { const a = Element.prototype.attachShadow; window.__roots = []; Element.prototype.attachShadow = function (o) { const r = a.call(this, { ...o, mode: 'open' }); __roots.push(r); return r }
  window.__said = []; window.__sfms = { postMessage(m) { m = JSON.parse(m); __said.push(m); if (m.k === 'hello') { const b = this; window.__tell = d => b.onmessage({ data: typeof d === 'string' ? d : JSON.stringify(d) }); __tell('m1') } } } })();` + SCRIPT
const look = { b: '#fff8e1', i: '#222222', a: '#8a5a00', h: '#f3e3b8', l: '#d9cba6' }

;(async () => {
  const server = http.createServer((q, r) => { r.setHeader('content-type', 'text/html'); r.end(page) }).listen(0)
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'pins-'))
  const chrome = spawn(process.env.CHROMIUM || 'google-chrome', ['--no-sandbox', '--no-first-run', '--remote-debugging-port=0', '--user-data-dir=' + dir, '--window-size=1000,900', 'about:blank'], { stdio: 'ignore' })
  let port; for (let i = 0; i < 300 && !port; i++) { await wait(100); try { port = fs.readFileSync(path.join(dir, 'DevToolsActivePort'), 'utf8').split('\n')[0] } catch (e) {} }
  const tab = (await (await fetch(`http://127.0.0.1:${port}/json`)).json()).find(t => t.type === 'page')
  const ws = new WebSocket(tab.webSocketDebuggerUrl); await new Promise(r => { ws.onopen = r })
  let n = 0; const open = {}
  ws.onmessage = e => { const m = JSON.parse(e.data); if (m.id) open[m.id](m); else if (m.method === 'Runtime.exceptionThrown') ok('no error on the page', false, m.params.exceptionDetails.exception?.description) }
  const ask = (method, params = {}) => new Promise(r => { open[++n] = r; ws.send(JSON.stringify({ id: n, method, params })) })
  const run = async code => { const r = await ask('Runtime.evaluate', { expression: code, awaitPromise: true, returnByValue: true, userGesture: true }); if (r.result.exceptionDetails) throw Error(JSON.stringify(r.result.exceptionDetails)); return r.result.result.value }
  await ask('Runtime.enable'); await ask('Page.enable'); await ask('Page.addScriptToEvaluateOnNewDocument', { source: before })
  const go = async () => { await ask('Page.bringToFront'); await ask('Page.navigate', { url: `http://127.0.0.1:${server.address().port}/` }); await wait(700) }
  const tell = d => run(`__tell(${JSON.stringify(d)})`), said = k => run(`(() => { const r = __said.filter(m => m.k === '${k}'); __said = __said.filter(m => m.k !== '${k}'); return r })()`)
  const shot = async name => process.env.SHOTS && fs.writeFileSync(path.join(process.env.SHOTS, name + '.png'), Buffer.from((await ask('Page.captureScreenshot')).result.data, 'base64'))
  const mouse = (type, x, y, more = {}) => ask('Input.dispatchMouseEvent', { type, x, y, ...more })
  const click = async (x, y, button = 'left', buttons = 1) => { await mouse('mouseMoved', x, y); await mouse('mousePressed', x, y, { button, buttons, clickCount: 1 }); await mouse('mouseReleased', x, y, { button, buttons: 0, clickCount: 1 }); await wait(200) }
  const rect = s => run(`(() => { const r = document.querySelector('${s}').getBoundingClientRect(); return { x: r.left, y: r.top, w: r.width, h: r.height, b: r.bottom, r: r.right } })()`)
  // Every note that shows, with its card and its buttons.
  const notes = () => run(`[...document.querySelectorAll('*')].filter(e => e.shadowRoot && e.shadowRoot.querySelector('.c,.d') && getComputedStyle(e).visibility === 'visible').map(e => { const c = e.shadowRoot.querySelector('.c,.d'), r = c.getBoundingClientRect(), t = c.querySelector('.t')
    return { x: r.left, y: r.top, w: r.width, h: r.height, b: r.bottom, dot: c.className === 'd', text: t ? t.textContent : '', say: (c.querySelector('.h span') || {}).textContent, pics: c.querySelectorAll('canvas').length, bold: t ? [...t.children].filter(s => s.style.fontWeight === '700').map(s => s.textContent).join() : '',
      b3: [...c.querySelectorAll('button')].map(b => { const k = b.getBoundingClientRect(); return { t: b.title, x: k.left + k.width / 2, y: k.top + k.height / 2 } }) } })`)
  const pick = async s => { await run(`document.querySelector('${s}').scrollIntoView({ block: 'nearest' })`); await wait(50); await tell({ k: 'pick' }); const r = await rect(s), v = await run('[innerWidth, innerHeight]'); await tell({ k: 'take', x: (r.x + r.w / 2) / v[0], y: (r.y + Math.min(r.h / 2, 20)) / v[1] }); return (await said('part')).pop() || {} }
  const put = (list, w = 0) => tell({ k: 'pins', look, w, list: list.map(l => ({ pics: [], small: false, dx: 0, dy: 0, ...l })) })

  await go()
  // Picking.
  let p = await pick('#m'); ok('a box to type in is known by its label', p && p.field && !p.secret && p.label === 'Email' && p.id === 'm' && p.name === 'email' && !p.back, p); await shot('pins-picking')
  const email = p
  p = await pick('#pw'); ok('a password box says so', p.field && p.secret, p)
  p = await pick('#card h2'); ok('a heading is no field', p.tag === 'h2' && !p.field && p.label === 'Delivery' && p.wider, p)
  await tell({ k: 'grow', by: 1 }); p = (await said('part')).pop(); ok('wider takes the card around it', p.id === 'card' && p.back, p); const card = p
  await tell({ k: 'grow', by: -1 }); p = (await said('part')).pop(); ok('and back', p.tag === 'h2' && !p.back, p)
  await tell({ k: 'done' }); ok('nothing of it stays', await run(`![...document.documentElement.children].some(e => e.shadowRoot)`))

  await run('scrollTo(0, 0)')
  // Showing, filling in, moving, hiding, removing.
  await put([{ id: 'n1', runs: [{ t: 'me@', b: 1 }, { t: 'example.com' }], pin: email }, { id: 'n2', runs: [{ t: 'Ask for the gate code' }, { p: 0 }], pics: ['iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg=='], pin: card }]); await wait(300)
  let s = await notes(), m = await rect('#m'), k = await rect('#card')
  ok('each sits just above its part', s.length === 2 && Math.abs(s[0].b + 6 - m.y) < 2 && Math.abs(s[0].x - m.x) < 2 && Math.abs(s[1].b + 6 - k.y) < 2 && s[0].bold === 'me@' && s[1].pics === 1 && s[0].say === 'Tap to fill in' && s[1].say === 'Note', { s, m, k }); await shot('pins-shown')
  await run('scrollTo(0, 120)'); await wait(200); s = await notes(); m = await rect('#m'); ok('and goes along as the page scrolls', Math.abs(s[0].b + 6 - m.y) < 2, { s, m }); await run('scrollTo(0, 0)'); await wait(200)
  s = await notes(); await run('heard.length = 0'); await click(s[0].x + 40, s[0].b - 10); await wait(200)
  s = { value: await run('m.value'), heard: await run('heard'), say: (await notes())[0].say }; ok('a tap fills it in, and the site hears that and nothing else', s.value === 'me@example.com' && s.heard.includes('input:me@example.com') && s.heard.includes('change') && !s.heard.includes('click') && s.say === 'Filled in', s); await shot('pins-filled')
  ok('the page can\'t do it itself', await run(`(() => { m.value = ''; const c = [...document.querySelectorAll('*')].find(e => e.shadowRoot && e.shadowRoot.querySelector('.c')).shadowRoot.querySelector('.c'); for (const t of ['pointerdown', 'pointerup']) c.dispatchEvent(new PointerEvent(t, { bubbles: true, button: 0, pointerId: 1 })); return m.value === '' })()`))
  s = (await notes())[0]; await mouse('mouseMoved', s.x + 40, s.b - 10); await mouse('mousePressed', s.x + 40, s.b - 10, { button: 'left', buttons: 1, clickCount: 1 }); for (const i of [20, 60, 100]) await mouse('mouseMoved', s.x + 40 + i, s.b - 10 - i / 2, { buttons: 1, button: 'left' }); await mouse('mouseReleased', s.x + 140, s.b - 60, { button: 'left', clickCount: 1 }); await wait(200)
  let d = (await said('pin')), t = (await notes())[0]; ok('dragged, it stays there and the app knows', d.length === 1 && d[0].do === 'move' && d[0].dx === 100 && d[0].dy === -50 && Math.abs(t.x - s.x - 100) < 2 && Math.abs(t.y - s.y + 50) < 2 && await run('m.value') === '', { d, s, t })
  const hit = async (i, title) => { const b = (await notes())[i].b3.find(b => b.t === title); await click(b.x, b.y) }
  await hit(0, 'Edit note'); d = await said('pin'); ok('edit opens it in the app', d.length === 1 && d[0].do === 'edit' && d[0].id === 'n1', d)
  await hit(0, 'Hide note'); d = await said('pin'); s = await notes(); ok('hidden, a dot is left', d[0].do === 'small' && d[0].on && s[0].dot && s[0].w === 28, { d, s }); await shot('pins-hidden')
  await click(s[0].x + 14, s[0].y + 14); d = await said('pin'); s = await notes(); ok('a tap on the dot brings it back', d[0].on === false && !s[0].dot, { d, s })
  await hit(1, 'Remove note'); d = await said('pin'); s = await notes(); ok('removed', d[0].do === 'remove' && d[0].id === 'n2' && s.length === 1, { d, s })
  // The page makes the box anew, as many do, and later puts it in another place.
  await run(`(() => { const o = m, c = o.cloneNode(); o.replaceWith(c); window.m2 = c })()`); await wait(700); s = await notes(); m = await rect('#m'); ok('it finds its part again when the page makes it anew', s.length === 1 && Math.abs(s[0].x - 100 - m.x) < 2, { s, m })
  await run(`(() => { const w = document.createElement('div'); w.style.padding = '300px 0 0 90px'; m2.id = ''; document.querySelector('main').append(w); w.append(m2) })()`); await wait(700); await run('m2.scrollIntoView({block:"center"})'); await wait(300); s = await notes(); m = await run(`(r => ({ x: r.left, y: r.top }))(m2.getBoundingClientRect())`); ok('and when it moved and lost its id', s.length === 1 && Math.abs(s[0].b + 50 + 6 - m.y) < 2, { s, m })
  await run('m2.remove()'); await wait(700); s = await notes(); ok('with its part gone, the note is too', s.length === 0, s)
  // Loaded anew: a list to choose from, a big box, and a word that isn't on the list.
  await go(); await run('scrollTo(0, 260)')
  const S = await pick('#s'), A = await pick('textarea'); await tell({ k: 'done' })
  await put([{ id: 'a', runs: [{ t: 'Singapore' }], pin: S }, { id: 'b', runs: [{ t: 'one\ntwo' }], pin: A }]); await wait(300)
  s = await notes(); for (const i of [0, 1]) { s = await notes(); await click(s[i].x + 30, s[i].b - 10) }
  s = await run(`[s.value, document.querySelector('textarea').value]`); ok('a list and a big box fill in too', s[0] === 'sg' && s[1] === 'one\ntwo', s)
  await put([{ id: 'a', runs: [{ t: 'Nowhere' }], pin: S }]); await wait(300); s = (await notes())[0]; await click(s.x + 30, s.b - 10); s = [(await notes())[0].say, await run('s.value')]; ok('and says when it can\'t', /^Can.t/.test(s[0]) && s[1] === 'sg', s)
  await put([]); await wait(200); ok('none left', (await notes()).length === 0)

  // The middle button.
  await go(); await run('__said = []')
  const top = () => run('Math.round(scrollY)')
  await click(700, 300, 'middle', 4); await mouse('mouseMoved', 700, 420); await wait(700); let y = await top(); ok('clicked and moved down, the page scrolls down', y > 150, y); await shot('pins-glide')
  await mouse('mouseMoved', 700, 305); await wait(150); y = await top(); await wait(400); ok('at rest near the middle', await top() === y, y)
  await mouse('mouseMoved', 700, 200); await wait(400); let z = await top(); ok('and up', z < y, { y, z })
  await run('heard.length = 0'); await click(60, 300); y = await top(); await wait(300); ok('a click ends it, and does nothing else', await top() === y && !(await run('heard')).includes('click'), { y })
  await run('scrollTo(0, 0)'); await mouse('mouseMoved', 700, 300); await mouse('mousePressed', 700, 300, { button: 'middle', buttons: 4, clickCount: 1 }); await mouse('mouseMoved', 700, 450, { buttons: 4, button: 'middle' }); await wait(500); await mouse('mouseReleased', 700, 450, { button: 'middle', clickCount: 1 }); await wait(100); y = await top(); await wait(300); ok('held down, it stops when let go', y > 80 && await top() === y, y)
  ok('the app isn\'t told of a middle click that scrolled', (await said('mid')).length === 0)
  await run(`document.querySelector('#box').scrollIntoView({block:'center'})`); await wait(200); k = await rect('#box'); y = await top(); await click(k.x + 100, k.y + 50, 'middle', 4); await mouse('mouseMoved', k.x + 180, k.y + 130); await wait(500); s = await run(`(b => [b.scrollLeft, b.scrollTop])(document.querySelector('#box'))`); ok('a box on the page scrolls by itself, both ways', s[0] > 30 && s[1] > 30 && await top() === y, { s, y }); await ask('Input.dispatchKeyEvent', { type: 'keyDown', key: 'Escape', code: 'Escape' }); await wait(200)
  await run(`document.querySelector('#l').scrollIntoView({block:'center'})`); await wait(900); k = await rect('#l'); await click(k.x + 10, k.y + 8, 'middle', 4); d = await said('open'); ok('on a link it opens it behind', d.length === 1 && d[0].back === true && /other$/.test(d[0].link), d)
  await tell('m0'); await click(700, 300, 'middle', 4); d = await said('mid'); ok('switched off, the app hears of it', d.length === 1, d)
  ws.close(); chrome.kill(); server.close(); await wait(300); fs.rmSync(dir, { recursive: true, force: true })
  console.log(bad ? bad + ' BAD' : 'ALL OK'); process.exit(bad ? 1 : 0)
})().catch(e => { console.error(e); process.exit(1) })
