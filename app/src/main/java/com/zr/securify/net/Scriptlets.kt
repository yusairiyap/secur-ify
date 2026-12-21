package com.zr.securify.net

import org.json.JSONArray

/**
 * Small page fixes from the filter lists, run before the page's own scripts:
 * uBlock Origin's "scriptlets" (`##+js(...)`, and AdGuard's `#%#//scriptlet(...)`)
 * that stop ad scripts and anti-adblock checks, and the "procedural" hiding
 * rules (`:has-text()`, `:upward()`, `:remove()`, `:style()`) plain CSS can't do.
 *
 * Each site gets one script with just its own fixes. It only runs on that site:
 * the browser is told which addresses it's for.
 */
object Scriptlets {
    /** Short and other names the lists use for the same fixes. */
    private val ALIASES = mapOf(
        "set" to "set-constant", "aopr" to "abort-on-property-read", "aopw" to "abort-on-property-write",
        "acs" to "abort-current-script", "abort-current-inline-script" to "abort-current-script", "acis" to "abort-current-script",
        "aost" to "abort-on-stack-trace", "nostif" to "no-setTimeout-if", "prevent-setTimeout" to "no-setTimeout-if", "setTimeout-defuser" to "no-setTimeout-if",
        "nosiif" to "no-setInterval-if", "prevent-setInterval" to "no-setInterval-if", "setInterval-defuser" to "no-setInterval-if",
        "aeld" to "addEventListener-defuser", "prevent-addEventListener" to "addEventListener-defuser",
        "nowoif" to "no-window-open-if", "window.open-defuser" to "no-window-open-if", "prevent-window-open" to "no-window-open-if",
        "nano-sib" to "adjust-setInterval", "nano-setInterval-booster" to "adjust-setInterval",
        "nano-stb" to "adjust-setTimeout", "nano-setTimeout-booster" to "adjust-setTimeout",
        "ra" to "remove-attr", "rc" to "remove-class", "rmnt" to "remove-node-text", "rpnt" to "remove-node-text",
        "prevent-fetch" to "no-fetch-if", "prevent-xhr" to "no-xhr-if", "noeval-if" to "noeval", "prevent-eval-if" to "noeval",
        "nowebrtc" to "nowebrtc", "nobab" to "nobab", "nofab" to "nofab", "popads-dummy" to "popads-dummy", "popads.net" to "popads-dummy",
        "set-cookie" to "set-cookie", "cookie-remover" to "remove-cookie", "remove-cookie" to "remove-cookie",
        "set-local-storage-item" to "set-local-storage-item", "set-session-storage-item" to "set-session-storage-item",
        "json-prune" to "json-prune", "json-prune-fetch-response" to "json-prune-fetch-response", "json-prune-xhr-response" to "json-prune-xhr-response",
        "set-attr" to "set-attr", "disable-newtab-links" to "disable-newtab-links", "refresh-defuser" to "refresh-defuser",
        "norafif" to "no-requestAnimationFrame-if", "no-requestAnimationFrame-if" to "no-requestAnimationFrame-if",
        "set-constant" to "set-constant", "abort-on-property-read" to "abort-on-property-read", "abort-on-property-write" to "abort-on-property-write",
        "abort-current-script" to "abort-current-script", "abort-on-stack-trace" to "abort-on-stack-trace",
        "no-setTimeout-if" to "no-setTimeout-if", "no-setInterval-if" to "no-setInterval-if", "addEventListener-defuser" to "addEventListener-defuser",
        "no-window-open-if" to "no-window-open-if", "adjust-setInterval" to "adjust-setInterval", "adjust-setTimeout" to "adjust-setTimeout",
        "remove-attr" to "remove-attr", "remove-class" to "remove-class", "remove-node-text" to "remove-node-text",
        "no-fetch-if" to "no-fetch-if", "no-xhr-if" to "no-xhr-if", "noeval" to "noeval",
    )

    /** The name a fix is known by in [LIB], or null for one the app doesn't have. */
    fun canonical(name: String): String? = ALIASES[name.trim().removeSuffix(".js")]

    /**
     * Splits `name, arg, arg` into parts, honouring quotes and `\,` the way
     * uBlock Origin does. Returns null when it can't be read.
     */
    fun splitArgs(raw: String): List<String>? {
        val out = ArrayList<String>()
        var i = 0
        val s = raw.trim()
        while (i <= s.length) {
            while (i < s.length && s[i] == ' ') i++
            if (i >= s.length) { if (out.isNotEmpty() && s.endsWith(",")) out.add(""); break }
            val sb = StringBuilder()
            val q = s[i]
            if (q == '"' || q == '\'' || q == '`') {
                i++
                while (i < s.length && s[i] != q) {
                    if (s[i] == '\\' && i + 1 < s.length) { sb.append(s[i + 1]); i += 2; continue }
                    sb.append(s[i]); i++
                }
                if (i >= s.length) return null
                i++
                while (i < s.length && s[i] != ',') i++
            } else {
                while (i < s.length && s[i] != ',') {
                    if (s[i] == '\\' && i + 1 < s.length && s[i + 1] == ',') { sb.append(','); i += 2; continue }
                    sb.append(s[i]); i++
                }
            }
            out.add(sb.toString().trim())
            i++
        }
        return out
    }

    /**
     * The script for a site: [calls] are (domains, fix name, arguments) and
     * [procedural] are (domains, selector). Domains are checked again in the page,
     * since one site's script also runs on its subdomains.
     */
    fun build(calls: List<Triple<List<String>, String, List<String>>>, procedural: List<Pair<List<String>, String>>): String {
        val c = JSONArray()
        for ((d, n, a) in calls) c.put(JSONArray().put(JSONArray(d)).put(n).put(JSONArray(a)))
        val p = JSONArray()
        for ((d, sel) in procedural) p.put(JSONArray().put(JSONArray(d)).put(sel))
        return "(function(){'use strict';var C=$c,P=$p;$LIB})();"
    }

    // Written for speed of reading, not cleverness: each fix is a plain function.
    private val LIB = """
var H=location.hostname;
function onHost(ds){for(var i=0;i<ds.length;i++){var d=ds[i];if(d.charAt(0)==='~')continue;
 if(d.slice(-2)==='.*'){var b=d.slice(0,-2);var re=new RegExp('(^|\\.)'+b.replace(/[.]/g,'\\.')+'\\.[^.]+(\\.[^.]+)?$');if(re.test(H))return !notHost(ds);}
 else if(H===d||H.slice(-d.length-1)==='.'+d)return !notHost(ds);}return false;}
function notHost(ds){for(var i=0;i<ds.length;i++){var d=ds[i];if(d.charAt(0)!=='~')continue;d=d.slice(1);if(H===d||H.slice(-d.length-1)==='.'+d)return true;}return false;}
function pat(s){if(!s)return null;if(s.length>2&&s.charAt(0)==='/'&&s.lastIndexOf('/')>0){var e=s.lastIndexOf('/');try{return new RegExp(s.slice(1,e),s.slice(e+1).replace(/[^gimsuy]/g,''));}catch(x){return null;}}
 return {test:function(t){return String(t).indexOf(s)!==-1;}};}
function any(s){var p=pat(s);return p?function(t){return p.test(t);}:function(){return true;};}
function val(v){switch(v){case'undefined':return undefined;case'false':return false;case'true':return true;case'null':return null;
 case"''":case'emptyStr':return'';case'noopFunc':return function(){};case'trueFunc':return function(){return true;};case'falseFunc':return function(){return false;};
 case'emptyObj':case'{}':return {};case'emptyArr':case'[]':return [];case'noopThisFunc':return function(){return this;};case'NaN':return NaN;case'Infinity':return Infinity;
 case'-1':return -1;case'yes':return'yes';case'no':return'no';}
 if(/^-?\d+(\.\d+)?$/.test(v)){var n=Number(v);if(Math.abs(n)<=0x7FFF)return n;}return undefined;}
function chain(root,path,fn){var parts=path.split('.');var o=root;
 (function walk(o,i){var k=parts[i];if(i===parts.length-1){fn(o,k);return;}
  var v=o[k];if(v instanceof Object||(v&&typeof v==='object')){walk(v,i+1);return;}
  try{var cur=v;Object.defineProperty(o,k,{configurable:true,get:function(){return cur;},set:function(n){cur=n;if(n instanceof Object){walk(n,i+1);}}});}catch(e){}})(o,0);}
function stack(){try{throw new Error();}catch(e){return e.stack||'';}}
function rnd(){return String.fromCharCode(Date.now()%26+97)+Math.floor(Math.random()*982451653+982451653).toString(36);}
function onReady(f){if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',f,{once:true});else f();}
function watch(f){onReady(f);var t=0;try{new MutationObserver(function(){if(t)return;t=setTimeout(function(){t=0;f();},120);}).observe(document,{childList:true,subtree:true,attributes:true});}catch(e){}}
var F={
'set-constant':function(path,v){if(!path)return;var value=val(v);if(v!=='undefined'&&value===undefined&&v!==undefined)return;
 chain(window,path,function(o,k){try{Object.defineProperty(o,k,{configurable:false,get:function(){return value;},set:function(){}});}catch(e){try{o[k]=value;}catch(x){}}});},
'abort-on-property-read':function(path){if(!path)return;var m=rnd();chain(window,path,function(o,k){try{Object.defineProperty(o,k,{configurable:false,get:function(){throw new ReferenceError(m);},set:function(){}});}catch(e){}});
 window.addEventListener('error',function(e){if(e.message&&e.message.indexOf(m)!==-1)e.preventDefault();});},
'abort-on-property-write':function(path){if(!path)return;var m=rnd();chain(window,path,function(o,k){try{delete o[k];Object.defineProperty(o,k,{configurable:false,get:function(){return undefined;},set:function(){throw new ReferenceError(m);}});}catch(e){}});
 window.addEventListener('error',function(e){if(e.message&&e.message.indexOf(m)!==-1)e.preventDefault();});},
'abort-current-script':function(path,needle){if(!path)return;var test=any(needle);var m=rnd();var me=document.currentScript;
 chain(window,path,function(o,k){var cur=o[k];try{Object.defineProperty(o,k,{configurable:true,
  get:function(){var s=document.currentScript;if(s instanceof HTMLScriptElement&&s!==me&&test(s.src||s.textContent))throw new ReferenceError(m);return cur;},
  set:function(n){var s=document.currentScript;if(s instanceof HTMLScriptElement&&s!==me&&test(s.src||s.textContent))throw new ReferenceError(m);cur=n;}});}catch(e){}});
 window.addEventListener('error',function(e){if(e.message&&e.message.indexOf(m)!==-1)e.preventDefault();});},
'abort-on-stack-trace':function(path,needle){if(!path)return;var test=any(needle);var m=rnd();
 chain(window,path,function(o,k){var cur=o[k];try{Object.defineProperty(o,k,{configurable:true,get:function(){if(test(stack()))throw new ReferenceError(m);return cur;},set:function(n){if(test(stack()))throw new ReferenceError(m);cur=n;}});}catch(e){}});},
'no-setTimeout-if':function(needle,delay){var test=any(needle&&needle.charAt(0)==='!'?needle.slice(1):needle);var not=needle&&needle.charAt(0)==='!';
 var d=delay?parseInt(delay.replace('!',''),10):NaN;var dn=delay&&delay.charAt(0)==='!';var o=window.setTimeout;
 window.setTimeout=new Proxy(o,{apply:function(t,a,args){var s=String(args[0]);var ok=(test(s)!==not)&&(isNaN(d)||((args[1]===d)!==dn));if(ok&&needle!==undefined)return 0;if(ok&&needle===undefined&&delay===undefined)return 0;return Reflect.apply(t,a,args);}});},
'no-setInterval-if':function(needle,delay){var test=any(needle&&needle.charAt(0)==='!'?needle.slice(1):needle);var not=needle&&needle.charAt(0)==='!';
 var d=delay?parseInt(delay.replace('!',''),10):NaN;var dn=delay&&delay.charAt(0)==='!';var o=window.setInterval;
 window.setInterval=new Proxy(o,{apply:function(t,a,args){var s=String(args[0]);var ok=(test(s)!==not)&&(isNaN(d)||((args[1]===d)!==dn));if(ok)return 0;return Reflect.apply(t,a,args);}});},
'no-requestAnimationFrame-if':function(needle){var test=any(needle);var o=window.requestAnimationFrame;if(!o)return;
 window.requestAnimationFrame=new Proxy(o,{apply:function(t,a,args){if(test(String(args[0])))return 0;return Reflect.apply(t,a,args);}});},
'adjust-setTimeout':function(needle,delay,boost){var test=any(needle);var d=delay?parseInt(delay,10):1000;var b=boost?parseFloat(boost):0.05;if(!(b>0))b=0.05;
 window.setTimeout=new Proxy(window.setTimeout,{apply:function(t,a,args){if(test(String(args[0]))&&(isNaN(d)||args[1]===d))args[1]=args[1]*b;return Reflect.apply(t,a,args);}});},
'adjust-setInterval':function(needle,delay,boost){var test=any(needle);var d=delay?parseInt(delay,10):1000;var b=boost?parseFloat(boost):0.05;if(!(b>0))b=0.05;
 window.setInterval=new Proxy(window.setInterval,{apply:function(t,a,args){if(test(String(args[0]))&&(isNaN(d)||args[1]===d))args[1]=args[1]*b;return Reflect.apply(t,a,args);}});},
'addEventListener-defuser':function(type,needle){var tt=any(type),tn=any(needle);var o=EventTarget.prototype.addEventListener;
 EventTarget.prototype.addEventListener=new Proxy(o,{apply:function(t,a,args){var h=args[1];var s='';try{s=String(typeof h==='function'?h:(h&&h.handleEvent));}catch(e){}
  if(tt(String(args[0]))&&tn(s))return;return Reflect.apply(t,a,args);}});},
'no-window-open-if':function(needle){var not=needle&&needle.charAt(0)==='!';var test=any(not?needle.slice(1):needle);
 window.open=new Proxy(window.open,{apply:function(t,a,args){var u=String(args[0]||'');if(test(u)!==not)return null;return Reflect.apply(t,a,args);}});},
'noeval':function(needle){var test=any(needle);window.eval=new Proxy(window.eval,{apply:function(t,a,args){if(test(String(args[0])))return;return Reflect.apply(t,a,args);}});},
'no-fetch-if':function(props){if(!window.fetch)return;var tests=[];(props||'').split(/\s+/).forEach(function(p){if(!p)return;var i=p.indexOf(':');var k=i>0?p.slice(0,i):'url';var v=i>0?p.slice(i+1):p;tests.push([k,pat(v)]);});
 window.fetch=new Proxy(window.fetch,{apply:function(t,a,args){var r=args[0];var o={url:typeof r==='string'?r:(r&&r.url)||String(r),method:(args[1]&&args[1].method)||(r&&r.method)||'GET'};
  var hit=tests.length===0||tests.every(function(x){return x[1]&&x[1].test(String(o[x[0]]||''));});
  if(hit)return Promise.resolve(new Response('',{status:200,statusText:'OK'}));return Reflect.apply(t,a,args);}});},
'no-xhr-if':function(props){var tests=[];(props||'').split(/\s+/).forEach(function(p){if(!p)return;var i=p.indexOf(':');var k=i>0?p.slice(0,i):'url';var v=i>0?p.slice(i+1):p;tests.push([k,pat(v)]);});
 var X=XMLHttpRequest.prototype;var oo=X.open,os=X.send;var flag=new WeakMap();
 X.open=function(m,u){var o={method:m,url:String(u)};if(tests.length===0||tests.every(function(x){return x[1]&&x[1].test(String(o[x[0]]||''));}))flag.set(this,true);return oo.apply(this,arguments);};
 X.send=function(){if(!flag.get(this))return os.apply(this,arguments);var x=this;
  try{Object.defineProperty(x,'readyState',{value:4});Object.defineProperty(x,'status',{value:200});Object.defineProperty(x,'responseText',{value:''});Object.defineProperty(x,'response',{value:''});}catch(e){}
  setTimeout(function(){['readystatechange','load','loadend'].forEach(function(n){try{x.dispatchEvent(new Event(n));}catch(e){}});if(typeof x.onreadystatechange==='function')try{x.onreadystatechange();}catch(e){}if(typeof x.onload==='function')try{x.onload();}catch(e){}},1);};},
'json-prune':function(prune,need){var rm=(prune||'').split(/\s+/).filter(Boolean);var nd=(need||'').split(/\s+/).filter(Boolean);
 function has(o,p){var ks=p.split('.');for(var i=0;i<ks.length;i++){if(o==null||typeof o!=='object')return false;if(ks[i]==='[]'||ks[i]==='*'){return Object.keys(o).some(function(k){return has(o[k],ks.slice(i+1).join('.')||'');});}if(!(ks[i] in o))return false;o=o[ks[i]];}return true;}
 function del(o,p){var ks=p.split('.');(function go(o,i){if(o==null||typeof o!=='object')return;var k=ks[i];if(i===ks.length-1){if(k==='[]'||k==='*'){if(Array.isArray(o))o.length=0;else Object.keys(o).forEach(function(x){delete o[x];});}else delete o[k];return;}
  if(k==='[]'||k==='*'){Object.keys(o).forEach(function(x){go(o[x],i+1);});return;}go(o[k],i+1);})(o,0);}
 window.__sfPrune=window.__sfPrune||[];window.__sfPrune.push(function(o){if(nd.length&&!nd.every(function(p){return has(o,p);}))return o;rm.forEach(function(p){del(o,p);});return o;});
 if(window.__sfPruneOn)return;window.__sfPruneOn=true;
 function run(o){try{window.__sfPrune.forEach(function(f){o=f(o);});}catch(e){}return o;}
 JSON.parse=new Proxy(JSON.parse,{apply:function(t,a,args){return run(Reflect.apply(t,a,args));}});
 Response.prototype.json=new Proxy(Response.prototype.json,{apply:function(t,a,args){return Reflect.apply(t,a,args).then(run);}});},
'json-prune-fetch-response':function(prune,need){F['json-prune'](prune,need);},
'json-prune-xhr-response':function(prune,need){F['json-prune'](prune,need);},
'remove-attr':function(attrs,sel){var as=(attrs||'').split(/\s*\|\s*/).filter(Boolean);if(!as.length)return;sel=sel||as.map(function(a){return'['+a+']';}).join(',');
 watch(function(){try{document.querySelectorAll(sel).forEach(function(e){as.forEach(function(a){e.removeAttribute(a);});});}catch(e){}});},
'remove-class':function(cls,sel){var cs=(cls||'').split(/\s*\|\s*/).filter(Boolean);if(!cs.length)return;sel=sel||cs.map(function(c){return'.'+c;}).join(',');
 watch(function(){try{document.querySelectorAll(sel).forEach(function(e){cs.forEach(function(c){e.classList.remove(c);});});}catch(e){}});},
'set-attr':function(sel,attr,v){if(!sel||!attr)return;watch(function(){try{document.querySelectorAll(sel).forEach(function(e){e.setAttribute(attr,v===undefined?'':v);});}catch(e){}});},
'remove-node-text':function(node,needle){var test=pat(needle);if(!test)return;var n=(node||'').toUpperCase();
 watch(function(){var w=document.createTreeWalker(document.documentElement,NodeFilter.SHOW_ELEMENT|NodeFilter.SHOW_TEXT);var kill=[];
  for(var x=w.nextNode();x;x=w.nextNode()){if((n==='#TEXT'&&x.nodeType===3)||(x.nodeName===n)){if(test.test(x.textContent))kill.push(x);}}kill.forEach(function(k){if(k.nodeType===3)k.textContent='';else k.textContent='';});});},
'set-cookie':function(name,v,path){if(!name)return;var ok=['true','false','yes','no','ok','accept','reject','allow','deny','0','1','','on','off'];if(v!==undefined&&ok.indexOf(String(v).toLowerCase())===-1&&!/^\d+$/.test(v))return;
 document.cookie=encodeURIComponent(name)+'='+encodeURIComponent(v||'')+';path='+(path||'/');},
'remove-cookie':function(needle){var test=any(needle);var go=function(){document.cookie.split(';').forEach(function(c){var k=c.split('=')[0].trim();if(k&&test(k))document.cookie=k+'=;expires=Thu, 01 Jan 1970 00:00:00 GMT;path=/';});};go();window.addEventListener('beforeunload',go);},
'set-local-storage-item':function(k,v){if(!k)return;try{if(v==='${'$'}remove${'$'}')localStorage.removeItem(k);else localStorage.setItem(k,v===undefined?'':v);}catch(e){}},
'set-session-storage-item':function(k,v){if(!k)return;try{if(v==='${'$'}remove${'$'}')sessionStorage.removeItem(k);else sessionStorage.setItem(k,v===undefined?'':v);}catch(e){}},
'nowebrtc':function(){var n=function(){};try{window.RTCPeerConnection=function(){return {close:n,createDataChannel:n,createOffer:n,setRemoteDescription:n,addEventListener:n,removeEventListener:n};};window.webkitRTCPeerConnection=window.RTCPeerConnection;}catch(e){}},
'nobab':function(){var n=function(){};var B=function(){};B.prototype={check:n,emitEvent:n,clearEvent:n,on:function(){return this},onDetected:function(){return this},onNotDetected:function(f){try{f()}catch(e){}return this},setOption:function(){return this}};
 try{Object.defineProperty(window,'BlockAdBlock',{value:B});Object.defineProperty(window,'blockAdBlock',{value:new B()});}catch(e){}},
'nofab':function(){var n=function(){};var B=function(){};B.prototype={check:n,emitEvent:n,clearEvent:n,on:function(){return this},onDetected:function(){return this},onNotDetected:function(f){try{f()}catch(e){}return this},setOption:function(){return this}};
 try{Object.defineProperty(window,'FuckAdBlock',{value:B});Object.defineProperty(window,'fuckAdBlock',{value:new B()});}catch(e){}},
'popads-dummy':function(){try{Object.defineProperty(window,'PopAds',{set:function(){},get:function(){return {};}});Object.defineProperty(window,'popns',{set:function(){},get:function(){return {};}});}catch(e){}},
'disable-newtab-links':function(){document.addEventListener('click',function(e){var a=e.target;while(a&&a.localName!=='a')a=a.parentElement;if(a&&a.target==='_blank'){e.stopPropagation();e.preventDefault();}},true);},
'refresh-defuser':function(){watch(function(){document.querySelectorAll('meta[http-equiv="refresh" i]').forEach(function(m){m.remove();});});}
};
for(var i=0;i<C.length;i++){var c=C[i];if(!onHost(c[0]))continue;var f=F[c[1]];if(f){try{f.apply(null,c[2]);}catch(e){}}}
// Procedural hiding: a CSS part, then steps the page runs.
var OPS=/:(has-text|-abp-contains|contains|upward|remove|style|min-text-length|matches-path|remove-attr|remove-class)\(/;
function parseSel(s){var m=OPS.exec(s);if(!m)return null;var base=s.slice(0,m.index).trim();var rest=s.slice(m.index);var steps=[];
 while(rest.length){var mm=/^:([a-z-]+)\(/.exec(rest);if(!mm){steps.push(['css',rest.trim()]);break;}var name=mm[1];var i=mm[0].length,depth=1,arg='';
  while(i<rest.length&&depth>0){var ch=rest.charAt(i);if(ch==='\\'&&i+1<rest.length){arg+=ch+rest.charAt(i+1);i+=2;continue;}if(ch==='(')depth++;else if(ch===')'){depth--;if(depth===0)break;}arg+=ch;i++;}
  if(depth!==0)return null;steps.push([name,arg]);rest=rest.slice(i+1);var n2=OPS.exec(rest);if(n2&&n2.index>0){steps.push(['css',rest.slice(0,n2.index).trim()]);rest=rest.slice(n2.index);}else if(!n2&&rest.trim()){steps.push(['css',rest.trim()]);break;}}
 return {base:base,steps:steps};}
function textTest(a){if(a.length>1&&a.charAt(0)==='/'&&a.lastIndexOf('/')>0){var e=a.lastIndexOf('/');try{var r=new RegExp(a.slice(1,e),a.slice(e+1));return function(t){return r.test(t);};}catch(x){return function(){return false;};}}
 return function(t){return t.indexOf(a)!==-1;};}
var rules=[];for(var j=0;j<P.length;j++){if(!onHost(P[j][0]))continue;var r=parseSel(P[j][1]);if(r)rules.push(r);}
if(!rules.length)return;
function apply(){for(var k=0;k<rules.length;k++){var r=rules[k];var els;try{els=Array.prototype.slice.call(r.base?document.querySelectorAll(r.base):[document.documentElement]);}catch(e){continue;}
  var act='hide',style='';
  for(var s=0;s<r.steps.length&&els.length;s++){var st=r.steps[s],name=st[0],arg=st[1];
   if(name==='has-text'||name==='-abp-contains'||name==='contains'){var tt=textTest(arg);els=els.filter(function(e){return tt(e.textContent||'');});}
   else if(name==='min-text-length'){var n=parseInt(arg,10);els=els.filter(function(e){return (e.textContent||'').length>=n;});}
   else if(name==='matches-path'){var pt=textTest(arg);if(!pt(location.pathname+location.search))els=[];}
   else if(name==='upward'){var up=parseInt(arg,10);els=els.map(function(e){if(!isNaN(up)){for(var q=0;q<up&&e;q++)e=e.parentElement;return e;}try{return e.parentElement&&e.parentElement.closest(arg);}catch(x){return null;}}).filter(Boolean);}
   else if(name==='css'){var out=[];els.forEach(function(e){try{var sel=/^[>+~]/.test(arg)?':scope '+arg:arg;if(/^[>+~]/.test(arg)||arg.charAt(0)===' ')out=out.concat(Array.prototype.slice.call(e.querySelectorAll(sel)));else if(e.matches(arg))out.push(e);}catch(x){}});els=out;}
   else if(name==='remove'){act='remove';}
   else if(name==='style'){act='style';style=arg;}
   else if(name==='remove-attr'){act='attr';style=arg;}
   else if(name==='remove-class'){act='class';style=arg;}
   else {els=[];}}
  els.forEach(function(e){try{if(act==='remove')e.remove();else if(act==='style')e.style.cssText+=';'+style.replace(/;?\s*$/,'')+(style.indexOf('!important')<0?' !important':'');
   else if(act==='attr')e.removeAttribute(style);else if(act==='class')e.classList.remove(style);else e.style.setProperty('display','none','important');}catch(x){}});}}
watch(apply);
""".trimIndent()
}
