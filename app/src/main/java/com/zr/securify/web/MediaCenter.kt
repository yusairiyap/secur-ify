package com.zr.securify.web

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.webkit.JavaScriptReplyProxy
import org.json.JSONObject

/**
 * Audio and video playing on a page, in the phone's notification shade and on
 * the lock screen, the way other browsers show it: play and pause, 10 seconds
 * back and forward, next and previous when the site has them, and a seek bar.
 * While something plays, a media service keeps secur-ify running so it carries
 * on when you leave the app.
 *
 * Only real media counts: it has to make sound and be longer than a couple of
 * seconds, so muted previews and short sound effects never show.
 */
object MediaCenter {
    const val BRIDGE = "__sfmd"
    private const val CHANNEL = "media"
    internal const val NOTIFICATION = 7301

    private val main = Handler(Looper.getMainLooper())
    private var app: Context? = null
    private var session: MediaSession? = null

    /** The tab whose media the notification shows, or null. */
    var tab by mutableStateOf<String?>(null)
        private set
    private var reply: JavaScriptReplyProxy? = null
    var playing by mutableStateOf(false)
        private set
    private var title by mutableStateOf("")
    private var artist by mutableStateOf("")
    private var video by mutableStateOf(false)
    private var secure by mutableStateOf(false)

    /** What's playing and who by, for the notification and the widget. A secure tab's title stays private. */
    val shownTitle: String
        get() = when {
            secure -> "Playing in a secure tab"
            title.isNotEmpty() -> title
            else -> if (video) "Video" else "Audio"
        }
    val shownArtist: String get() = if (secure) "" else artist
    private var position = 0L
    private var duration = -1L
    private var rate = 1f
    var canNext by mutableStateOf(false)
        private set
    private var canPrev = false
    private var icon: Bitmap? = null

    /** One frame of the video, or the picture the site gives for it. A secure tab never has one. */
    var picture by mutableStateOf<Bitmap?>(null)
        private set
    val isVideo: Boolean get() = video

    /** Told when a tab no longer holds the media, so its page can rest. */
    var onLetGo: ((String) -> Unit)? = null
    private var onInfo: ((String) -> Unit)? = null
    private var pausedAt = 0L
    private val giveUp = Runnable { if (!playing) stop() }

    fun init(context: Context) {
        app = context.applicationContext
        if (Build.VERSION.SDK_INT >= 26) {
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Media playing", NotificationManager.IMPORTANCE_LOW).apply {
                    setShowBadge(false)
                },
            )
        }
    }

    /** A page sent news about its media. Runs on the main thread. */
    fun onMessage(holder: TabHolder, data: String?, from: JavaScriptReplyProxy) {
        data ?: return
        val o = try { JSONObject(data) } catch (_: Exception) { return }
        when (o.optString("state")) {
            "playing", "paused" -> {
                val isPlaying = o.optString("state") == "playing"
                // Another tab only takes over by starting to play.
                if (tab != null && tab != holder.id && !isPlaying) return
                val before = tab
                if (before != holder.id) picture = null
                tab = holder.id
                if (before != null && before != holder.id) onLetGo?.invoke(before)
                reply = from
                playing = isPlaying
                title = o.optString("title").trim()
                artist = o.optString("artist").trim()
                video = o.optBoolean("video")
                secure = holder.secure
                position = o.optLong("pos")
                duration = o.optLong("dur", -1)
                rate = o.optDouble("rate", 1.0).toFloat()
                canNext = o.optBoolean("next")
                canPrev = o.optBoolean("prev")
                icon = holder.icon
                main.removeCallbacks(giveUp)
                if (!playing) {
                    pausedAt = SystemClock.elapsedRealtime()
                    // Put away after ten minutes paused, like other players.
                    main.postDelayed(giveUp, 10 * 60_000L)
                }
                show()
            }
            "ended", "stopped" -> if (tab == holder.id) stop()
            "frame" -> if (tab == holder.id && !holder.secure) holder.videoPicture(o) { b ->
                if (tab == holder.id) { picture = b; show() }
            }
            "info" -> if (tab == holder.id) {
                val f = onInfo
                onInfo = null
                o.optJSONObject("info")?.let { f?.invoke(it.toString()) }
            }
        }
    }

    /** Asks the page about the video that's playing, for downloading it. */
    fun info(then: (String) -> Unit) {
        onInfo = then
        send("info")
    }

    /**
     * True while the tab's media plays or waits paused, so its page stays awake when it's out of
     * sight. Paused counts too: a page that was put to sleep refuses to play again until it's touched.
     */
    fun holds(tabId: String) = tab == tabId

    /** The tab closed or its page went away. */
    fun tabGone(tabId: String) {
        if (tab == tabId) stop()
    }

    /** A button in the notification, on the lock screen, or on headphones. */
    fun command(what: String) {
        when (what) {
            "toggle" -> send(if (playing) "pause" else "play")
            "close" -> {
                send("pause")
                stop()
            }
            else -> send(what)
        }
    }

    private fun send(what: String) {
        val r = reply ?: return
        main.post { runCatching { r.postMessage(what) } }
    }

    fun stop() {
        main.removeCallbacks(giveUp)
        val before = tab
        tab = null
        reply = null
        playing = false
        icon = null
        picture = null
        onInfo = null
        if (before != null) onLetGo?.invoke(before)
        session?.isActive = false
        val c = app ?: return
        c.stopService(Intent(c, MediaPlaybackService::class.java))
        c.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION)
    }

    private fun session(c: Context): MediaSession {
        session?.let { return it }
        val s = MediaSession(c, "secur-ify")
        s.setCallback(object : MediaSession.Callback() {
            override fun onPlay() = command("play")
            override fun onPause() = command("pause")
            override fun onStop() = command("close")
            override fun onSkipToNext() = command("next")
            override fun onSkipToPrevious() = command("prev")
            override fun onFastForward() = command("fwd")
            override fun onRewind() = command("back")
            override fun onSeekTo(pos: Long) = command("seek:$pos")
        })
        session = s
        return s
    }

    private fun show() {
        val c = app ?: return
        val s = session(c)
        val name = shownTitle
        val by = shownArtist.ifEmpty { "secur-ify" }
        s.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, name)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, by)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, if (duration > 0) duration else -1)
                .apply {
                    // Android draws the whole media card over this picture; which key it reads differs by phone.
                    if (!secure) (picture ?: icon)?.let {
                        putBitmap(MediaMetadata.METADATA_KEY_ART, it)
                        putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it)
                    }
                }
                .build(),
        )
        var actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_STOP or PlaybackState.ACTION_REWIND or PlaybackState.ACTION_FAST_FORWARD
        if (duration > 0) actions = actions or PlaybackState.ACTION_SEEK_TO
        if (canNext) actions = actions or PlaybackState.ACTION_SKIP_TO_NEXT
        if (canPrev) actions = actions or PlaybackState.ACTION_SKIP_TO_PREVIOUS
        s.setPlaybackState(
            PlaybackState.Builder()
                .setActions(actions)
                .setState(
                    if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    position, if (playing) rate else 0f, SystemClock.elapsedRealtime(),
                )
                .build(),
        )
        s.isActive = true
        val n = build(c, s, name, by)
        pending = n
        val intent = Intent(c, MediaPlaybackService::class.java)
        try {
            c.startService(intent)
        } catch (_: Exception) {
            // Not allowed from the background; the service already running shows it below.
        }
        MediaPlaybackService.current?.post(n) ?: runCatching {
            c.getSystemService(NotificationManager::class.java).notify(NOTIFICATION, n)
        }
    }

    /** The notification to show when the service starts. */
    @Volatile internal var pending: Notification? = null

    private fun button(c: Context, what: String, code: Int): PendingIntent = PendingIntent.getService(
        c, code,
        Intent(c, MediaPlaybackService::class.java).setAction(MediaPlaybackService.ACTION).putExtra("what", what),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun build(c: Context, s: MediaSession, name: String, by: String): Notification {
        val open = c.packageManager.getLaunchIntentForPackage(c.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            ?.let { PendingIntent.getActivity(c, 7302, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) }
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, CHANNEL) else @Suppress("DEPRECATION") Notification.Builder(c)
        fun act(icon: Int, label: String, what: String, code: Int) =
            Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(c, icon), label, button(c, what, code)).build()
        b.setSmallIcon(if (playing) com.zr.securify.R.drawable.ic_note_play else com.zr.securify.R.drawable.ic_note_paused)
            .setContentTitle(name)
            .setContentText(by)
            .setContentIntent(open)
            .setDeleteIntent(button(c, "close", 7310))
            .setOngoing(playing)
            .setShowWhen(false)
            .setVisibility(if (secure) Notification.VISIBILITY_PRIVATE else Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
        if (secure) {
            b.setPublicVersion(
                (if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, CHANNEL) else @Suppress("DEPRECATION") Notification.Builder(c))
                    .setSmallIcon(com.zr.securify.R.drawable.ic_note_play)
                    .setContentTitle("Playing in a secure tab")
                    .build(),
            )
        } else (picture ?: icon)?.let { b.setLargeIcon(it) }
        val compact = ArrayList<Int>()
        var i = 0
        if (canPrev) { b.addAction(act(android.R.drawable.ic_media_previous, "Previous", "prev", 7311)); i++ }
        b.addAction(act(android.R.drawable.ic_media_rew, "Back 10 seconds", "back", 7312)); compact += i; i++
        b.addAction(
            if (playing) act(android.R.drawable.ic_media_pause, "Pause", "pause", 7313)
            else act(android.R.drawable.ic_media_play, "Play", "play", 7313),
        ); compact += i; i++
        b.addAction(act(android.R.drawable.ic_media_ff, "Forward 10 seconds", "fwd", 7314)); compact += i; i++
        if (canNext) { b.addAction(act(android.R.drawable.ic_media_next, "Next", "next", 7315)); i++ }
        b.addAction(act(android.R.drawable.ic_menu_close_clear_cancel, "Close", "close", 7316))
        b.setStyle(Notification.MediaStyle().setMediaSession(s.sessionToken).setShowActionsInCompactView(*compact.toIntArray()))
        return b.build()
    }

    /** Runs in every page and frame: tells the app about real media playing, and takes its buttons. */
    val SCRIPT = """
        (function(){
          var bridge = window.__sfmd; if (!bridge) return;
          try { delete window.__sfmd; } catch (e) {}
          var cur = null, last = '', handlers = {};
          // Keeps the page's own next and previous buttons, for the notification.
          try {
            var ms = navigator.mediaSession;
            if (ms && ms.setActionHandler) {
              var set = ms.setActionHandler.bind(ms);
              ms.setActionHandler = function (a, h) { handlers[a] = h; try { return set(a, h); } catch (e) {} };
            }
          } catch (e) {}
          // While real media plays, the page is told it's still on screen, so sites
          // that pause when you switch apps keep playing in the background.
          try {
            var proto = Document.prototype;
            var hid = Object.getOwnPropertyDescriptor(proto, 'hidden');
            var vis = Object.getOwnPropertyDescriptor(proto, 'visibilityState');
            if (hid && hid.get) Object.defineProperty(proto, 'hidden', { configurable: true, get: function () { return (cur && !cur.paused) ? false : hid.get.call(this); } });
            if (vis && vis.get) Object.defineProperty(proto, 'visibilityState', { configurable: true, get: function () { return (cur && !cur.paused) ? 'visible' : vis.get.call(this); } });
            window.addEventListener('visibilitychange', function (e) { if (cur && !cur.paused) e.stopImmediatePropagation(); }, true);
          } catch (e) {}
          function real(m) {
            return m && !m.muted && m.volume > 0 && m.readyState >= 1 && (m.duration > 3 || m.duration === Infinity);
          }
          function send(m, state) {
            var md = null; try { md = navigator.mediaSession && navigator.mediaSession.metadata; } catch (e) {}
            var o = {
              state: state,
              title: (md && md.title) || document.title || '',
              artist: (md && md.artist) || location.hostname || '',
              video: m ? m.tagName === 'VIDEO' : false,
              pos: m ? Math.floor((m.currentTime || 0) * 1000) : 0,
              dur: m && isFinite(m.duration) ? Math.floor(m.duration * 1000) : -1,
              rate: m ? (m.playbackRate || 1) : 1,
              next: !!handlers.nexttrack, prev: !!handlers.previoustrack
            };
            var s = JSON.stringify(o);
            if (s === last) return;
            last = s;
            try { bridge.postMessage(s); } catch (e) {}
          }
          // One picture of the video, for the notification and the widget: taken once a video starts,
          // a moment in, and again a little later while it's still black.
          var shotOf = '';
          function shotKey(m) { return (m.currentSrc || '') + '|' + Math.floor(m.duration || 0); }
          function shoot(m, again) {
            if (!m || m.tagName !== 'VIDEO') return;
            var k = shotKey(m);
            if (!again && k === shotOf) return;
            shotOf = k;
            setTimeout(function () { grab(m, k, 0); }, again ? 0 : 1200);
          }
          function grab(m, k, n) {
            if (cur !== m || shotKey(m) !== k) return;
            function retry() { setTimeout(function () { grab(m, k, n + 1); }, 2500); }
            var vw = m.videoWidth, vh = m.videoHeight;
            if ((!vw || !vh || m.readyState < 2) && n < 4) return retry();
            try {
              if (!vw || !vh || m.mediaKeys) throw 0;
              var s = document.createElement('canvas'), g = s.getContext('2d');
              s.width = 16; s.height = 9; g.drawImage(m, 0, 0, 16, 9);
              var d = g.getImageData(0, 0, 16, 9).data, sum = 0;
              for (var i = 0; i < d.length; i += 4) sum += d[i] + d[i + 1] + d[i + 2];
              if (sum / (d.length / 4 * 3) < 14 && n < 4) return retry();
              var f = Math.min(1, 640 / Math.max(vw, vh)), c = document.createElement('canvas');
              c.width = Math.max(1, Math.round(vw * f)); c.height = Math.max(1, Math.round(vh * f));
              c.getContext('2d').drawImage(m, 0, 0, c.width, c.height);
              bridge.postMessage(JSON.stringify({ state: 'frame', data: c.toDataURL('image/jpeg', 0.8) }));
            } catch (e) {
              // A video from another site, whose picture pages may not read. The app looks for another one.
              var art = m.poster || '', r = m.getBoundingClientRect();
              try { var a = navigator.mediaSession.metadata.artwork; if (a && a.length) art = a[a.length - 1].src || art; } catch (x) {}
              try { bridge.postMessage(JSON.stringify({ state: 'frame', art: art, screen: window.top === window && !m.mediaKeys,
                x: r.left, y: r.top, w: r.width, h: r.height, dpr: window.devicePixelRatio || 1 })); } catch (x) {}
            }
          }
          function about(m) {
            var s = [];
            function add(u) { if (u && s.indexOf(u) < 0) s.push(u); }
            add(m.currentSrc); add(m.src);
            m.querySelectorAll('source').forEach(function (e) { add(e.src); });
            return { sources: s, poster: m.poster || '', w: m.videoWidth || 0, h: m.videoHeight || 0,
              title: (document.title || '').slice(0, 120), page: location.href, prot: !!m.mediaKeys, dur: isFinite(m.duration) ? m.duration : 0 };
          }
          function on(type, f) { document.addEventListener(type, function (e) { var m = e.target; if (m instanceof HTMLMediaElement) f(m); }, true); }
          on('playing', function (m) { if (real(m)) { cur = m; send(m, 'playing'); shoot(m); } });
          on('play', function (m) { if (real(m)) { cur = m; send(m, 'playing'); } });
          on('pause', function (m) { if (m === cur) send(m, 'paused'); });
          on('seeked', function (m) { if (m === cur) send(m, m.paused ? 'paused' : 'playing'); });
          on('ratechange', function (m) { if (m === cur) send(m, m.paused ? 'paused' : 'playing'); });
          on('durationchange', function (m) { if (m === cur || (!m.paused && real(m))) { cur = m; send(m, m.paused ? 'paused' : 'playing'); } });
          on('volumechange', function (m) {
            if (m === cur && !real(m)) { cur = null; send(m, 'stopped'); }
            else if (!m.paused && real(m)) { cur = m; send(m, 'playing'); shoot(m); }
          });
          on('ended', function (m) { if (m === cur && !handlers.nexttrack) { cur = null; send(m, 'ended'); } });
          // Players empty the same video between one clip and the next, so only a longer gap is the end.
          on('emptied', function (m) {
            if (m === cur) setTimeout(function () { if (cur === m && m.paused && m.readyState < 1) { cur = null; send(m, 'ended'); } }, 6000);
          });
          window.addEventListener('pagehide', function () { if (cur) { cur = null; send(null, 'ended'); } });
          bridge.onmessage = function (ev) {
            var c = String(ev.data || ''), m = cur;
            if (c === 'next' || c === 'prev') {
              var h = handlers[c === 'next' ? 'nexttrack' : 'previoustrack'];
              if (h) try { h({ action: c === 'next' ? 'nexttrack' : 'previoustrack' }); } catch (e) {}
              // Without a previous one, back to the start, like other players.
              else if (c === 'prev' && m) try { m.currentTime = 0; } catch (e) {}
              return;
            }
            if (!m) return;
            try {
              if (c === 'play') { var p = m.play(); if (p && p.catch) p.catch(function () {}); }
              else if (c === 'pause') m.pause();
              else if (c === 'frame') shoot(m, true);
              else if (c === 'info') bridge.postMessage(JSON.stringify({ state: 'info', info: about(m) }));
              else if (c === 'back') m.currentTime = Math.max(0, m.currentTime - 10);
              else if (c === 'fwd') m.currentTime = Math.min(isFinite(m.duration) ? m.duration : 1e12, m.currentTime + 10);
              else if (c.indexOf('seek:') === 0) m.currentTime = parseInt(c.substr(5), 10) / 1000;
            } catch (e) {}
          };
        })();
    """.trimIndent()
}

/**
 * Keeps secur-ify running while page media plays, showing [MediaCenter]'s
 * notification. Its buttons come back here.
 */
class MediaPlaybackService : Service() {
    companion object {
        const val ACTION = "com.zr.securify.MEDIA"
        @Volatile var current: MediaPlaybackService? = null
            private set
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        current = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION) intent.getStringExtra("what")?.let { MediaCenter.command(it) }
        val n = MediaCenter.pending
        if (n == null || MediaCenter.tab == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        post(n)
        return START_NOT_STICKY
    }

    /** Shows [n]; while something plays the service stays in the foreground so Android keeps it running. */
    fun post(n: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(MediaCenter.NOTIFICATION, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            else startForeground(MediaCenter.NOTIFICATION, n)
        } catch (_: Exception) {
            // Android can refuse from the background; the notification still shows.
            runCatching { getSystemService(NotificationManager::class.java).notify(MediaCenter.NOTIFICATION, n) }
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Swiping secur-ify away closes its pages, so the music stops with it.
        MediaCenter.stop()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        current = null
        super.onDestroy()
    }
}
