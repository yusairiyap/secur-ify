package com.zr.securify.web

import org.json.JSONObject

/**
 * JavaScript injected at document start (before any page script) in every
 * frame. It follows Brave's approach: "farble" (add tiny, stable noise to)
 * APIs that fingerprinting scripts read, with a seed that changes per tab
 * identity and per site, so the same tab looks different on every site and
 * after every reset; and normalise or remove APIs that only identify you.
 */
object PrivacyScript {
    data class Options(
        val seed: Int,
        val fingerprint: Boolean,
        val blockWebRtc: Boolean,
        val spoofLocation: Boolean,
        val latitude: Double,
        val longitude: Double,
        val cores: Int,
    )

    fun build(o: Options): String {
        val json = JSONObject()
            .put("seed", o.seed)
            .put("fp", o.fingerprint)
            .put("webrtc", o.blockWebRtc)
            .put("cores", o.cores)
        if (o.spoofLocation) {
            json.put("geo", JSONObject().put("lat", o.latitude).put("lng", o.longitude))
        }
        return SCRIPT.replace("__OPTIONS__", json.toString())
    }

    private const val SCRIPT = """
(function () {
  'use strict';
  if (window.__securify) return;
  try { Object.defineProperty(window, '__securify', { value: true }); } catch (e) { return; }
  var O = __OPTIONS__;

  // Seed per tab identity and per site (last two host labels), like Brave.
  var host = (location.hostname || '').split('.');
  var site = host.slice(-2).join('.');
  var S = O.seed >>> 0;
  for (var i = 0; i < site.length; i++) S = Math.imul(S ^ site.charCodeAt(i), 16777619) >>> 0;
  function noise(n) {
    var t = (S ^ Math.imul(n + 1, 2654435761)) >>> 0;
    t = Math.imul(t ^ (t >>> 16), 0x45d9f3b) >>> 0;
    t = Math.imul(t ^ (t >>> 16), 0x45d9f3b) >>> 0;
    return (t ^ (t >>> 16)) >>> 0;
  }

  // Wrapped functions still print as native code.
  var nativeText = new WeakMap();
  var fnToString = Function.prototype.toString;
  function toStringPatched() {
    return nativeText.has(this) ? nativeText.get(this) : fnToString.call(this);
  }
  nativeText.set(toStringPatched, fnToString.call(fnToString));
  try {
    Object.defineProperty(Function.prototype, 'toString', { value: toStringPatched, configurable: true, writable: true });
  } catch (e) {}
  function wrap(proto, name, make) {
    if (!proto) return;
    var orig = proto[name];
    if (typeof orig !== 'function') return;
    var fn = make(orig);
    nativeText.set(fn, fnToString.call(orig));
    try { Object.defineProperty(proto, name, { value: fn, configurable: true, writable: true }); } catch (e) {}
  }
  function getter(obj, name, get) {
    if (!obj) return;
    try {
      var g = function () { return get(); };
      nativeText.set(g, 'function get ' + name + '() { [native code] }');
      Object.defineProperty(obj, name, { get: g, configurable: true });
    } catch (e) {}
  }

  // Privacy signals sent to every site.
  getter(Navigator.prototype, 'globalPrivacyControl', function () { return true; });
  getter(Navigator.prototype, 'doNotTrack', function () { return '1'; });

  if (O.fp) {
    // Canvas: flip the lowest bit of about 1 in 32 pixels when a page reads pixels back.
    var C2D = window.CanvasRenderingContext2D && CanvasRenderingContext2D.prototype;
    var origGetImageData = C2D && C2D.getImageData;
    function farble(img) {
      var d = img.data;
      for (var p = 0; p < d.length; p += 4) {
        var n = noise(p >> 2);
        if ((n & 31) === 0) { var c = (n >>> 5) % 3; d[p + c] = d[p + c] ^ 1; }
      }
      return img;
    }
    wrap(C2D, 'getImageData', function (o) {
      return function () { return farble(o.apply(this, arguments)); };
    });
    function farbledCopy(canvas) {
      var w = canvas.width, h = canvas.height;
      if (!origGetImageData || !w || !h || w * h > 4194304) return null;
      var ctx = null;
      try { ctx = canvas.getContext('2d'); } catch (e) { return null; }
      if (!ctx) return null;
      var copy = document.createElement('canvas');
      copy.width = w; copy.height = h;
      copy.getContext('2d').putImageData(farble(origGetImageData.call(ctx, 0, 0, w, h)), 0, 0);
      return copy;
    }
    var CANVAS = window.HTMLCanvasElement && HTMLCanvasElement.prototype;
    ['toDataURL', 'toBlob'].forEach(function (name) {
      wrap(CANVAS, name, function (o) {
        return function () {
          var copy = null;
          try { copy = farbledCopy(this); } catch (e) {}
          return o.apply(copy || this, arguments);
        };
      });
    });

    // WebGL: hide the real GPU name and farble pixels read back.
    [window.WebGLRenderingContext, window.WebGL2RenderingContext].forEach(function (GL) {
      if (!GL) return;
      wrap(GL.prototype, 'getParameter', function (o) {
        return function (p) {
          if (p === 37445) return 'Google Inc.';
          if (p === 37446) return 'ANGLE (Google, Vulkan, Generic)';
          return o.apply(this, arguments);
        };
      });
      wrap(GL.prototype, 'readPixels', function (o) {
        return function () {
          var r = o.apply(this, arguments);
          var px = arguments[6];
          if (px && px.length) {
            for (var p = 0; p < px.length; p += 4) { if ((noise(p >> 2) & 63) === 0) px[p] = px[p] ^ 1; }
          }
          return r;
        };
      });
    });

    // Audio: tiny inaudible noise on rendered samples.
    if (window.AudioBuffer) {
      var done = new WeakSet();
      wrap(AudioBuffer.prototype, 'getChannelData', function (o) {
        return function () {
          var data = o.apply(this, arguments);
          if (!done.has(data)) {
            done.add(data);
            for (var p = 0; p < data.length; p += 97) data[p] += ((noise(p) % 1000) - 500) * 1e-9;
          }
          return data;
        };
      });
    }
    if (window.AnalyserNode) {
      wrap(AnalyserNode.prototype, 'getFloatFrequencyData', function (o) {
        return function (arr) {
          var r = o.apply(this, arguments);
          for (var p = 0; p < arr.length; p += 7) arr[p] += ((noise(p) % 100) - 50) * 1e-4;
          return r;
        };
      });
    }

    // Common values instead of device-specific ones.
    var N = Navigator.prototype;
    getter(N, 'hardwareConcurrency', function () { return O.cores; });
    getter(N, 'deviceMemory', function () { return 8; });
    getter(N, 'languages', function () { return ['en-US', 'en']; });
    getter(N, 'language', function () { return 'en-US'; });
    getter(N, 'connection', function () { return undefined; });
    try { delete N.getBattery; } catch (e) {}
    if (window.MediaDevices) {
      wrap(MediaDevices.prototype, 'enumerateDevices', function () {
        return function () { return Promise.resolve([]); };
      });
    }
  }

  // WebRTC can reveal your real IP address even through a proxy or Tor.
  if (O.webrtc) {
    ['RTCPeerConnection', 'webkitRTCPeerConnection', 'RTCDataChannel', 'RTCIceCandidate',
     'RTCSessionDescription', 'RTCRtpSender', 'RTCRtpReceiver'].forEach(function (n) {
      try { delete window[n]; } catch (e) {}
      try { Object.defineProperty(window, n, { value: undefined, configurable: true }); } catch (e) {}
    });
  }

  // Location: always answer with the chosen place (plus a few metres of jitter).
  if (O.geo && window.Geolocation) {
    var jitter = ((noise(7) % 1000) - 500) / 2e6;
    function position() {
      var coords = {
        latitude: O.geo.lat + jitter, longitude: O.geo.lng - jitter, accuracy: 20,
        altitude: null, altitudeAccuracy: null, heading: null, speed: null
      };
      return { coords: coords, timestamp: Date.now() };
    }
    var watchId = 1;
    wrap(Geolocation.prototype, 'getCurrentPosition', function () {
      return function (ok) { if (ok) setTimeout(function () { ok(position()); }, 150); };
    });
    wrap(Geolocation.prototype, 'watchPosition', function () {
      return function (ok) { var id = watchId++; if (ok) setTimeout(function () { ok(position()); }, 150); return id; };
    });
    wrap(Geolocation.prototype, 'clearWatch', function () { return function () {}; });
    if (navigator.permissions && window.Permissions) {
      wrap(Permissions.prototype, 'query', function (o) {
        return function (desc) {
          if (desc && desc.name === 'geolocation') {
            return Promise.resolve({ state: 'granted', status: 'granted', onchange: null });
          }
          return o.apply(this, arguments);
        };
      });
    }
  }
})();
"""
}
