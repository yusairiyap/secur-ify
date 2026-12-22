package com.zr.securify.core

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.zr.securify.Diag
import com.zr.securify.data.Settings
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * The lock on the whole app and the one on secure tabs. It asks for the phone's own
 * fingerprint, face or screen lock: secur-ify never sees or keeps any of them. One lock for
 * every window of the app, and it stays open when Android makes a window again (like turning the phone).
 */
object AppLock {
    /** The whole app is behind the lock screen. */
    var app by mutableStateOf(false)
        private set

    /** Secure tabs are covered and their names are hidden. */
    var secure by mutableStateOf(false)
        private set

    /** Android's own question is showing. */
    var asking by mutableStateOf(false)
        private set

    private var started = false
    private var windows = 0
    private var leftAt = 0L

    /** Whether the phone has a screen lock to ask for at all. */
    fun ready(context: Context): Boolean = context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    /** The app starts: anything that has a lock starts locked. */
    fun start(context: Context, s: Settings) {
        if (started) return
        started = true
        lock(context, s)
    }

    fun lock(context: Context, s: Settings) {
        val can = ready(context)
        app = s.lockApp && can
        secure = s.lockSecure && can
    }

    /** Locks only the secure tabs, from the menu. */
    fun lockSecure(context: Context) { if (ready(context)) secure = true }

    /** A window of the app came to the front. */
    fun shown(context: Context, s: Settings) {
        if (windows++ > 0) return
        val at = leftAt
        leftAt = 0
        // The phone's PIN screen can cover the app; coming back from it isn't leaving.
        if (!asking && LockRules.over(at, SystemClock.elapsedRealtime(), s.lockAfter)) lock(context, s)
    }

    fun hidden() {
        windows = (windows - 1).coerceAtLeast(0)
        if (windows == 0 && !asking) leftAt = SystemClock.elapsedRealtime()
    }

    /** Asks for the phone's lock. True when it's them. */
    suspend fun ask(activity: Activity, title: String): Boolean {
        if (!ready(activity)) return true
        if (asking) return false
        asking = true
        val ok = try {
            suspendCancellableCoroutine { c ->
                val stop = CancellationSignal()
                c.invokeOnCancellation { stop.cancel() }
                val b = BiometricPrompt.Builder(activity).setTitle(title)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                } else @Suppress("DEPRECATION") b.setDeviceCredentialAllowed(true)
                // One look or touch is enough, without another tap to confirm.
                b.setConfirmationRequired(false)
                b.build().authenticate(stop, activity.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) { if (c.isActive) c.resume(true) }
                    override fun onAuthenticationError(code: Int, why: CharSequence?) { if (c.isActive) c.resume(false) }
                })
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Diag.error("lock", "Couldn't ask for the screen lock", e)
            false
        } finally {
            asking = false
            // Time spent on the question isn't time away.
            if (windows == 0) leftAt = SystemClock.elapsedRealtime()
        }
        return ok
    }

    /** Opens the app. The same person is there, so secure tabs open too. */
    suspend fun openApp(activity: Activity) { if (app && ask(activity, "Unlock secur-ify")) { app = false; secure = false } }

    suspend fun openSecure(activity: Activity): Boolean {
        if (secure && ask(activity, "Unlock secure tabs")) secure = false
        return !secure
    }

    /** A lock was turned off in Settings. */
    fun follow(s: Settings) {
        if (!s.lockApp) app = false
        if (!s.lockSecure) secure = false
    }
}

object LockRules {
    /** The choices for how long you can be away, in seconds. */
    val waits = listOf(0 to "At once", 60 to "1 min", 300 to "5 min", 1800 to "30 min")

    /** Whether being away since [left] is long enough to lock again. Zero means it never left. */
    fun over(left: Long, now: Long, wait: Int): Boolean = left > 0 && now - left >= wait * 1000L

    /** Whether the screen may not be captured: always, or only while a secure tab shows. */
    fun hides(mode: String, secureShowing: Boolean): Boolean = mode == "always" || (mode == "secure" && secureShowing)
}
