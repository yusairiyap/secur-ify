package com.zr.securify.net

import android.util.Base64

/**
 * Harmless stand-ins served in place of blocked ad scripts and files, the way
 * uBlock Origin's "redirect" rules do: a page that waits for its ad script to
 * load gets one that does nothing, so it doesn't break or nag.
 */
object AdStubs {
    class Stub(val mime: String, val body: ByteArray)

    private fun js(code: String) = Stub("application/javascript", code.toByteArray())
    private val NOOP_JS = js("(function(){})();")
    private val GIF = Stub("image/gif", Base64.decode("R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7", Base64.DEFAULT))
    private val PNG = Stub("image/png", Base64.decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==", Base64.DEFAULT))
    private val TEXT = Stub("text/plain", ByteArray(0))
    private val HTML = Stub("text/html", "<!DOCTYPE html><html><head></head><body></body></html>".toByteArray())

    private val NAMED: Map<String, Stub> = mapOf(
        "noopjs" to NOOP_JS, "noop.js" to NOOP_JS, "abp-resource:blank-js" to NOOP_JS, "blank-js" to NOOP_JS,
        "nooptext" to TEXT, "noop.txt" to TEXT, "empty" to TEXT, "noopcss" to Stub("text/css", ByteArray(0)), "noop.css" to Stub("text/css", ByteArray(0)),
        "noopframe" to HTML, "noop.html" to HTML, "blank-html" to HTML,
        "1x1.gif" to GIF, "1x1-transparent.gif" to GIF, "1x1-transparent-gif" to GIF,
        "2x2.png" to PNG, "2x2-transparent.png" to PNG, "3x2.png" to PNG, "3x2-transparent.png" to PNG,
        "32x32.png" to PNG, "32x32-transparent.png" to PNG,
        "noopmp3-0.1s" to Stub("audio/mpeg", ByteArray(0)), "noop-0.1s.mp3" to Stub("audio/mpeg", ByteArray(0)),
        "noopmp4-1s" to Stub("video/mp4", ByteArray(0)), "noop-1s.mp4" to Stub("video/mp4", ByteArray(0)), "mp4" to Stub("video/mp4", ByteArray(0)),
        "google-analytics_analytics.js" to js(
            "(function(){var n=function(){};var w=window;var ga=function(){var a=arguments,l=a.length;if(l===0)return;" +
                "var f=a[l-1];if(f&&typeof f==='object'&&typeof f.hitCallback==='function'){try{f.hitCallback()}catch(e){}}" +
                "else if(typeof f==='function'){try{f({get:n,set:n,send:n})}catch(e){}}};" +
                "ga.create=function(){return {get:n,set:n,send:n}};ga.getByName=function(){return null};ga.getAll=function(){return []};" +
                "ga.remove=n;ga.loaded=true;w[w.GoogleAnalyticsObject||'ga']=ga;" +
                "var dl=w.dataLayer;if(dl&&typeof dl.push==='function'){var p=dl.push;}" +
                "})();",
        ),
        "google-analytics_ga.js" to js(
            "(function(){var n=function(){};var g={_trackPageview:n,_trackEvent:n,_setAccount:n,_setDomainName:n,_trackSocial:n,_setCustomVar:n};" +
                "var q={push:function(a){if(typeof a==='function'){try{a()}catch(e){}}}};" +
                "window._gat={_getTracker:function(){return g},_createTracker:function(){return g}};window._gaq=q;})();",
        ),
        "googletagmanager_gtm.js" to js(
            "(function(){var w=window;var dl=w.dataLayer;if(!dl||typeof dl.push!=='function'){return;}" +
                "var cb=function(o){if(o&&typeof o.eventCallback==='function'){try{setTimeout(o.eventCallback,1)}catch(e){}}};" +
                "for(var i=0;i<dl.length;i++)cb(dl[i]);var p=dl.push;dl.push=function(o){cb(o);return p.apply(this,arguments)};" +
                "w.ga=w.ga||function(){};w.google_tag_manager=w.google_tag_manager||{};})();",
        ),
        "googletagservices_gpt.js" to js(
            "(function(){var n=function(){};var self=function(){return this};" +
                "var slot={addService:self,clearCategoryExclusions:self,clearTargeting:self,defineSizeMapping:self,get:n,getAdUnitPath:function(){return ''}," +
                "getAttributeKeys:function(){return []},getCategoryExclusions:function(){return []},getDomId:function(){return ''},getSlotElementId:function(){return ''}," +
                "getSlotId:self,getTargeting:function(){return []},getTargetingKeys:function(){return []},set:self,setCategoryExclusion:self,setClickUrl:self," +
                "setCollapseEmptyDiv:self,setTargeting:self,updateTargetingFromMap:self,getResponseInformation:function(){return null},setConfig:self};" +
                "var pa={addEventListener:self,removeEventListener:self,clear:n,clearCategoryExclusions:self,clearTagForChildDirectedTreatment:self," +
                "clearTargeting:self,collapseEmptyDivs:self,defineOutOfPagePassback:function(){return slot},definePassback:function(){return slot}," +
                "disableInitialLoad:n,display:n,enableAsyncRendering:n,enableLazyLoad:n,enableSingleRequest:n,enableSyncRendering:n,enableVideoAds:n," +
                "get:n,getAttributeKeys:function(){return []},getTargeting:function(){return []},getTargetingKeys:function(){return []},getSlots:function(){return []}," +
                "refresh:n,set:self,setCategoryExclusion:self,setCentering:n,setCookieOptions:self,setForceSafeFrame:self,setLocation:self," +
                "setPrivacySettings:self,setPublisherProvidedId:self,setRequestNonPersonalizedAds:self,setSafeFrameConfig:self," +
                "setTagForChildDirectedTreatment:self,setTargeting:self,setVideoContent:self,updateCorrelator:n};" +
                "var cmd=(window.googletag&&window.googletag.cmd)||[];var run=function(f){try{f()}catch(e){}};" +
                "var gt={apiReady:true,cmd:{push:function(f){run(f);return 1}},companionAds:function(){return {addEventListener:self,enableSyncLoading:n,setRefreshUnfilledSlots:n}}," +
                "content:function(){return {addEventListener:self,setContent:n}},defineOutOfPageSlot:function(){return slot},defineSlot:function(){return slot}," +
                "destroySlots:n,disablePublisherConsole:n,display:n,enableServices:n,getVersion:function(){return ''},openConsole:n,pubads:function(){return pa}," +
                "pubadsReady:true,setAdIframeTitle:n,sizeMapping:function(){return {addSize:self,build:function(){return []}}},setConfig:n,getConfig:n," +
                "enums:{OutOfPageFormat:{}}};window.googletag=gt;cmd.forEach(run);})();",
        ),
        "googlesyndication_adsbygoogle.js" to js(
            "(function(){var a={push:function(){},loaded:true,length:0};var o=window.adsbygoogle;window.adsbygoogle=a;" +
                "try{document.querySelectorAll('ins.adsbygoogle').forEach(function(e){e.setAttribute('data-adsbygoogle-status','done')})}catch(e){}})();",
        ),
        "amazon_apstag.js" to js(
            "(function(){var n=function(){};window.apstag={fetchBids:function(c,cb){if(typeof cb==='function'){try{cb([])}catch(e){}}},init:n,setDisplayBids:n,targetingKeys:function(){return []}};})();",
        ),
        "scorecardresearch_beacon.js" to js("(function(){window.COMSCORE={purge:function(){window._comscore=[]},beacon:function(){}};})();"),
        "outbrain-widget.js" to js(
            "(function(){var n=function(){};window.OBR={extern:{video:{getVideoRecs:n,videoClicked:n},callClick:n,closeCard:n,getCountOfRecs:n," +
                "getStat:n,imageError:n,manualVideoClicked:n,onOdbReturn:n,onVideoRecsReturn:n,refreshSpecificWidget:n,refreshWidget:n,reloadWidget:n," +
                "researchWidget:n,returnedError:n,returnedHtmlData:n,returnedIrdData:n,returnedJsonData:n,scrollLoad:n,showDescription:n," +
                "showRecInIframe:n,userClick:n,videoAvailable:n}};})();",
        ),
        "doubleclick_instream_ad_status.js" to js("window.google_ad_status=1;"),
        "prebid-ads.js" to js("window.canRunAds=true;window.isAdBlockActive=false;"),
        "fuckadblock.js-3.2.0" to js(
            "(function(){var F=function(){};F.prototype.check=function(){return true};F.prototype.clearEvent=function(){};F.prototype.emitEvent=function(){};" +
                "F.prototype.on=function(a,f){if(!a&&typeof f==='function'){try{f()}catch(e){}}return this};F.prototype.onDetected=function(){return this};" +
                "F.prototype.onNotDetected=function(f){try{f()}catch(e){}return this};F.prototype.setOption=function(){return this};" +
                "window.FuckAdBlock=window.BlockAdBlock=F;window.fuckAdBlock=window.blockAdBlock=new F();})();",
        ),
        "nofab.js" to js("(function(){})();"),
        "popads.js" to js("(function(){Object.defineProperty(window,'PopAds',{get:function(){throw new ReferenceError()}});})();"),
        "ampproject_v0.js" to NOOP_JS,
        "google-ima.js" to NOOP_JS,
        "nobab.js" to NOOP_JS,
        "click2load.html" to HTML,
    )

    /** The stand-in for [name] (an empty name picks one by the kind of request). */
    fun forName(name: String, kind: Int): Stub {
        NAMED[name]?.let { return it }
        return when {
            name.endsWith(".js") || kind == AdFilter.T_SCRIPT -> NOOP_JS
            name.endsWith(".gif") -> GIF
            name.endsWith(".png") || kind == AdFilter.T_IMAGE -> PNG
            kind == AdFilter.T_FRAME -> HTML
            else -> TEXT
        }
    }
}
