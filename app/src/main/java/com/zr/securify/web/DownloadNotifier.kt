package com.zr.securify.web

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.zr.securify.R

/**
 * Downloads in the phone's notification shade: progress with Pause and Cancel while
 * a file comes in, and a tap to open it once it's done.
 */
class DownloadNotifier(private val activity: Activity, onAction: (what: String, id: String) -> Unit) {
    companion object {
        private const val ACTION = "com.zr.securify.DOWNLOAD_ACTION"
        private const val RUNNING = "downloads"
        private const val DONE = "downloads_done"
        // One receiver for the whole app, handing taps to the downloads that are open now.
        @Volatile private var handler: ((String, String) -> Unit)? = null
        private var registered = false
    }

    private val app = activity.applicationContext
    private val nm = NotificationManagerCompat.from(app)
    private val last = HashMap<String, Long>()
    private val lastStatus = HashMap<String, String>()
    private var asked = false

    init {
        handler = onAction
        if (Build.VERSION.SDK_INT >= 26) {
            val m = app.getSystemService(NotificationManager::class.java)
            m.createNotificationChannel(NotificationChannel(RUNNING, "Downloads in progress", NotificationManager.IMPORTANCE_LOW))
            m.createNotificationChannel(NotificationChannel(DONE, "Finished downloads", NotificationManager.IMPORTANCE_DEFAULT))
        }
        synchronized(DownloadNotifier::class.java) {
            if (!registered) {
                registered = true
                ContextCompat.registerReceiver(app, object : BroadcastReceiver() {
                    override fun onReceive(c: Context, i: Intent) {
                        val id = i.getStringExtra("id") ?: return
                        val what = i.getStringExtra("what") ?: return
                        handler?.invoke(what, id)
                    }
                }, IntentFilter(ACTION), ContextCompat.RECEIVER_NOT_EXPORTED)
            }
        }
    }

    /** How a download is doing, as a picture: the small one is for the status bar. */
    private enum class Face(val icon: Int, val color: Int) {
        RUNNING(R.drawable.ic_note_download, 0xFF3D7BFF.toInt()),
        PAUSED(R.drawable.ic_note_paused, 0xFFC77A12.toInt()),
        DONE(R.drawable.ic_note_done, 0xFF12916F.toInt()),
        FAILED(R.drawable.ic_note_failed, 0xFFD9432F.toInt()),
    }

    private val pictures = HashMap<Face, Bitmap>()

    /** The icon on a round of its colour. Some phones show the app's own icon in the list and leave the small one out, so it's given as a picture too. */
    private fun picture(f: Face): Bitmap = pictures.getOrPut(f) {
        val px = (48 * app.resources.displayMetrics.density).toInt().coerceAtLeast(48)
        Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also { b ->
            val c = Canvas(b)
            c.drawCircle(px / 2f, px / 2f, px / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = f.color })
            val edge = px / 4
            ContextCompat.getDrawable(app, f.icon)?.apply { setBounds(edge, edge, px - edge, px - edge); draw(c) }
        }
    }

    private fun NotificationCompat.Builder.face(f: Face) = setSmallIcon(f.icon).setColor(f.color).setLargeIcon(picture(f))

    /** Asks once for permission to show notifications (Android 13 and later). */
    fun askPermission() {
        if (asked || Build.VERSION.SDK_INT < 33) return
        asked = true
        if (!allowed()) activity.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 4711)
    }

    private fun allowed() = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun nid(id: String) = id.hashCode()

    private fun action(what: String, id: String, code: Int): PendingIntent = PendingIntent.getBroadcast(
        app, code,
        Intent(ACTION).setPackage(app.packageName).putExtra("id", id).putExtra("what", what),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun openApp(code: Int): PendingIntent? {
        val launch = app.packageManager.getLaunchIntentForPackage(app.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT) ?: return null
        return PendingIntent.getActivity(app, code, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun show(id: String, name: String, status: String, received: Long, total: Long, speed: Long, resumable: Boolean, open: Intent?) {
        if (!allowed()) return
        val n = nid(id)
        val now = SystemClock.uptimeMillis()
        val changed = lastStatus.put(id, status) != status
        // Android drops updates that come too fast, so progress goes out a little over once a second.
        if (status == "running" && !changed && now - (last[id] ?: 0L) < 900) return
        last[id] = now
        val size = com.zr.securify.ui.downloadSize(received, total)
        val info = when {
            status == "paused" -> "Paused · $size"
            status == "done" -> com.zr.securify.ui.fileSize(if (total > 0) total else received)
            else -> "$size · ${com.zr.securify.ui.downloadPace(received, total, speed)}"
        }
        try {
            when (status) {
                "running", "paused" -> {
                    val b = NotificationCompat.Builder(app, RUNNING)
                        .face(if (status == "running") Face.RUNNING else Face.PAUSED)
                        .setContentTitle(name)
                        .setContentText(info)
                        .setOngoing(status == "running")
                        .setOnlyAlertOnce(true)
                        .setSilent(true)
                        .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                        .setContentIntent(openApp(n))
                    if (status == "running") {
                        val pct = if (total > 0) (received * 100 / total).toInt().coerceIn(0, 100) else 0
                        b.setProgress(100, pct, total <= 0)
                        if (resumable) b.addAction(0, "Pause", action("pause", id, n * 4 + 1))
                    } else b.addAction(0, "Carry on", action("resume", id, n * 4 + 2))
                    b.addAction(0, "Cancel", action("cancel", id, n * 4 + 3))
                    nm.notify(n, b.build())
                }
                "done" -> {
                    val tap = open?.let {
                        PendingIntent.getActivity(app, n, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                    } ?: openApp(n)
                    nm.notify(
                        n,
                        NotificationCompat.Builder(app, DONE)
                            .face(Face.DONE)
                            .setContentTitle(name)
                            .setContentText("Downloaded · $info")
                            .setAutoCancel(true)
                            .setContentIntent(tap)
                            .build(),
                    )
                }
                "failed" -> nm.notify(
                    n,
                    NotificationCompat.Builder(app, DONE)
                        .face(Face.FAILED)
                        .setContentTitle(name)
                        .setContentText("Download failed")
                        .setAutoCancel(true)
                        .setContentIntent(openApp(n))
                        .addAction(0, if (resumable) "Carry on" else "Try again", action(if (resumable) "resume" else "retry", id, n * 4 + 2))
                        .build(),
                )
                else -> cancel(id)
            }
        } catch (_: SecurityException) {
        }
    }

    fun cancel(id: String) {
        nm.cancel(nid(id))
        last.remove(id)
        lastStatus.remove(id)
    }
}
