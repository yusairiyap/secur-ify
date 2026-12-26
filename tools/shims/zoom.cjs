// Page zoom in a real Chromium that plays a phone: node tools/shims/zoom.cjs
const fs=require('fs'),path=require('path'),{chromium}=require('playwright');
const src=fs.readFileSync(path.join(__dirname,'../../app/src/main/java/com/zr/securify/web/TabHolder.kt'),'utf8');
const get=n=>src.split('val '+n+' = """')[1].split('""".trimIndent()')[0].trim();
const Z=get('ZOOM_SCRIPT');let bad=0;const ok=(n,c,x)=>{console.log(c?'ok  ':'BAD ',n,JSON.stringify(x));if(!c)bad++};
const body='<style>body{margin:0}#b{width:100px;height:50px;background:red}.p{height:700px;font-size:16px}@media(max-width:350px){#q{color:rgb(1,2,3)}}</style><div id=b></div><p id=q>x</p>'+[...Array(12).keys()].map(i=>`<div class=p id=p${i}>${i} words that wrap</div>`).join('');
const pages={dev:'<meta name=viewport content="width=device-width, initial-scale=1">',dev2:'<meta name=viewport content="width=device-width">',no:'',fixed:'<meta name=viewport content="width=1100">',lock:'<meta name=viewport content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">'};
(async()=>{const br=await chromium.launch();const c=await br.newContext({viewport:{width:411,height:800},isMobile:true,hasTouch:true,deviceScaleFactor:2});
const p=await c.newPage();p.on('pageerror',e=>{console.log('ERR',e.message);bad++});
await p.route('**/*',r=>{const k=new URL(r.request().url()).pathname.slice(1);r.fulfill({contentType:'text/html',body:`<!doctype html><html><head>${pages[k]||''}</head><body>${body}</body></html>`})});
const st=()=>p.evaluate(()=>new Promise(d=>setTimeout(()=>d({w:document.documentElement.clientWidth,s:+visualViewport.scale.toFixed(3),px:+(document.getElementById('b').getBoundingClientRect().width*visualViewport.scale).toFixed(1),n:getComputedStyle(document.getElementById('q')).color,m:[...document.querySelectorAll('meta')].map(x=>x.content)}),250)));
const zoom=(z,w=411)=>p.evaluate(`${Z}(${z},${w},false)`);
for(const k of Object.keys(pages)){await p.goto('http://a.test/'+k);const a=await st();
 for(const z of [1.5,3,.5,1]){await zoom(z);const b=await st();ok(`${k} ${z}`,Math.abs(b.px/a.px-z)<.02&&Math.abs(b.w*z-a.w)<3,[a.px,b.px,b.w,b.s])}}
await p.goto('http://a.test/dev');await zoom(1.5);ok('media query follows',(await st()).n==='rgb(1, 2, 3)','');
await zoom(1);await p.evaluate(()=>scrollTo(0,document.getElementById('p5').offsetTop+100));await zoom(1.5);await st();
ok('place kept',await p.evaluate(()=>Math.abs(document.getElementById('p5').getBoundingClientRect().top+100)<8),await p.evaluate(()=>document.getElementById('p5').getBoundingClientRect().top));
await p.evaluate(()=>{document.querySelector('meta').content='width=device-width, initial-scale=1'});let b=await st();ok('page sets it again',b.w===274,b);
await p.setViewportSize({width:800,height:411});await zoom(1.5,800);b=await st();ok('turned',b.w===533,b);
await p.setViewportSize({width:411,height:800});
// Told at the very start of a page, before its head is there, with and without desktop view.
for(const [n,extra,w] of [['early',"",274],['early desktop',get('DESKTOP_SCRIPT'),733]]){const q=await c.newPage();await q.addInitScript(extra+`;${Z}(1.5,411,false)`);await q.route('**/*',r=>r.fulfill({contentType:'text/html',body:`<!doctype html><html><head>${pages.dev}</head><body>${body}</body></html>`}));await q.goto('http://a.test/x');await q.waitForTimeout(1900);const g=await q.evaluate(()=>[document.documentElement.clientWidth,visualViewport.scale]);ok(n,g[0]===w,g)}
await br.close();console.log(bad?bad+' BAD':'ALL OK');process.exit(bad?1:0)})()
