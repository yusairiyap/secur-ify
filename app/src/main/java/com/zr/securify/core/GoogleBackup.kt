package com.zr.securify.core

import androidx.activity.ComponentActivity
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.coroutines.resume

/**
 * Backs up settings, bookmarks and history to the person's own Google Drive,
 * in the app's private Drive folder (appDataFolder): only secur-ify can see the
 * file there, and it doesn't show among their Drive files. Signing in uses
 * Google Play services, so the app never sees the Google password.
 *
 * Made when the activity is created (it registers for the consent screen's result).
 */
class GoogleBackup(private val activity: ComponentActivity, private val prefs: SavedPrefs) {
    /** The signed-in Google account's address, or null. */
    var account by mutableStateOf(prefs.getString(KEY_ACCOUNT))
        private set

    /** When the last backup was made from this phone (ms), or 0. */
    var lastBackup by mutableStateOf(prefs.getLong(KEY_LAST) ?: 0L)
        private set

    /** Back up by itself once a day when the app opens. */
    var auto by mutableStateOf(prefs.getBool(KEY_AUTO) ?: false)
        private set

    /** Something is going on: signing in, backing up or restoring. */
    var busy by mutableStateOf<String?>(null)

    private var waitConsent: CancellableContinuation<String?>? = null
    private val consent = activity.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        val token = runCatching {
            Identity.getAuthorizationClient(activity).getAuthorizationResultFromIntent(r.data).accessToken
        }.getOrNull()
        waitConsent?.let { if (it.isActive) it.resume(token) }
        waitConsent = null
    }

    class Failure(message: String) : Exception(message)

    fun changeAuto(on: Boolean) {
        auto = on
        prefs.edit { putBool(KEY_AUTO, on) }
    }

    /**
     * Gets a Drive key. The first time (or with [interactive]) Google shows its
     * account picker and asks the person to allow secur-ify's backup folder.
     */
    private suspend fun token(interactive: Boolean): String {
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(SCOPE_APPDATA), Scope(SCOPE_EMAIL)))
            .build()
        val result: AuthorizationResult = try {
            Identity.getAuthorizationClient(activity).authorize(request).awaitTask()
        } catch (e: Exception) {
            throw Failure(explain(e))
        }
        if (!result.hasResolution()) return result.accessToken ?: throw Failure("Google didn't give a sign-in key. Try again.")
        if (!interactive) throw Failure("Google wants you to sign in again. Open Settings > Backup and tap Sign in.")
        val pending = result.pendingIntent ?: throw Failure("Google sign-in couldn't start.")
        val token = suspendCancellableCoroutine<String?> { c ->
            waitConsent?.let { if (it.isActive) it.resume(null) }
            waitConsent = c
            consent.launch(IntentSenderRequest.Builder(pending.intentSender).build())
        }
        return token ?: throw Failure("Sign-in was cancelled")
    }

    /** Signs in, shows Google's account picker if needed, and remembers the account. */
    suspend fun signIn(): String {
        val t = token(interactive = true)
        val email = withContext(Dispatchers.IO) {
            val (code, body) = http("GET", "https://www.googleapis.com/oauth2/v3/userinfo", t)
            if (code !in 200..299) null else runCatching { JSONObject(body).optString("email") }.getOrNull()
        }?.takeIf { it.isNotEmpty() } ?: "Google account"
        account = email
        prefs.edit { putString(KEY_ACCOUNT, email) }
        return email
    }

    /** Forgets the account on this phone. The backup stays in their Drive. */
    suspend fun signOut() {
        val old = runCatching { token(interactive = false) }.getOrNull()
        if (old != null) withContext(Dispatchers.IO) {
            runCatching { com.google.android.gms.auth.GoogleAuthUtil.clearToken(activity, old) }
            // Takes back secur-ify's access, so the next sign-in asks for the account again.
            runCatching { http("POST", "https://oauth2.googleapis.com/revoke?token=" + URLEncoder.encode(old, "UTF-8"), null, ByteArray(0), "application/x-www-form-urlencoded") }
        }
        account = null
        prefs.edit { remove(KEY_ACCOUNT) }
    }

    /** What's in Drive now: when it was made and on which device, or null when there's none. */
    class Remote(val id: String, val info: BackupData.Info, val json: String)

    /** Uploads [json] as the one backup file, replacing the last one. */
    suspend fun upload(json: String, interactive: Boolean) {
        withToken(interactive) { t ->
            val id = findFile(t)
            val bytes = json.toByteArray(Charsets.UTF_8)
            val (code, body) = if (id == null) {
                val boundary = "sf" + System.nanoTime()
                val meta = JSONObject().put("name", FILE_NAME).put("parents", org.json.JSONArray().put("appDataFolder")).toString()
                val multipart = buildString {
                    append("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$meta\r\n")
                    append("--$boundary\r\nContent-Type: application/json\r\n\r\n")
                }.toByteArray() + bytes + "\r\n--$boundary--\r\n".toByteArray()
                http("POST", "$UPLOAD/files?uploadType=multipart", t, multipart, "multipart/related; boundary=$boundary")
            } else {
                // HttpURLConnection can't send PATCH, so Google's method override is used.
                http("POST", "$UPLOAD/files/$id?uploadType=media", t, bytes, "application/json", override = "PATCH")
            }
            check(code, body)
        }
        lastBackup = System.currentTimeMillis()
        prefs.edit { putLong(KEY_LAST, lastBackup) }
    }

    /** Downloads the backup from Drive, or null when there isn't one yet. */
    suspend fun download(interactive: Boolean): Remote? = withToken(interactive) { t ->
        val id = findFile(t) ?: return@withToken null
        val (code, body) = http("GET", "$API/files/$id?alt=media", t)
        check(code, body)
        val info = BackupData.describe(body) ?: throw Failure("The backup in Google Drive couldn't be read")
        Remote(id, info, body)
    }

    /** Runs [block] with a key, trying once more with a fresh key if Google says the old one ran out. */
    private suspend fun <T> withToken(interactive: Boolean, block: (String) -> T): T {
        val first = token(interactive)
        return try {
            withContext(Dispatchers.IO) { block(first) }
        } catch (e: Expired) {
            withContext(Dispatchers.IO) { runCatching { com.google.android.gms.auth.GoogleAuthUtil.clearToken(activity, first) } }
            val again = token(interactive)
            withContext(Dispatchers.IO) { block(again) }
        }
    }

    private class Expired : Exception()

    private fun findFile(t: String): String? {
        val q = URLEncoder.encode("name='$FILE_NAME'", "UTF-8")
        val (code, body) = http("GET", "$API/files?spaces=appDataFolder&q=$q&fields=files(id,modifiedTime)&orderBy=modifiedTime%20desc", t)
        check(code, body)
        val files = JSONObject(body).optJSONArray("files") ?: return null
        return if (files.length() == 0) null else files.getJSONObject(0).optString("id").takeIf { it.isNotEmpty() }
    }

    private fun check(code: Int, body: String) {
        if (code in 200..299) return
        if (code == 401) throw Expired()
        val reason = runCatching {
            val err = JSONObject(body).optJSONObject("error")
            err?.optJSONArray("errors")?.optJSONObject(0)?.optString("reason") ?: err?.optString("status")
        }.getOrNull().orEmpty()
        throw Failure(
            when {
                reason.contains("accessNotConfigured", true) || reason.contains("SERVICE_DISABLED", true) ->
                    "The Google Drive API isn't turned on for secur-ify's Google Cloud project yet"
                code == 403 && reason.contains("storageQuota", true) -> "Your Google Drive is full"
                code == 403 -> "Google said no ($reason). Try signing in again."
                else -> "Google Drive answered $code${if (reason.isNotEmpty()) " ($reason)" else ""}"
            },
        )
    }

    private fun explain(e: Exception): String {
        val code = (e as? ApiException)?.statusCode
        return when (code) {
            CommonStatusCodes.DEVELOPER_ERROR ->
                "Google sign-in isn't set up for secur-ify yet. It needs an Android OAuth client in Google Cloud for this app."
            CommonStatusCodes.NETWORK_ERROR -> "No connection to Google. Check your internet and try again."
            CommonStatusCodes.CANCELED, 16 -> "Sign-in was cancelled"
            CommonStatusCodes.SIGN_IN_REQUIRED -> "Sign in to a Google account on this phone first"
            null -> e.message ?: "Google sign-in failed"
            else -> "Google sign-in failed (code $code)"
        }
    }

    companion object {
        const val SCOPE_APPDATA = "https://www.googleapis.com/auth/drive.appdata"
        const val SCOPE_EMAIL = "email"
        const val FILE_NAME = "securify-backup.json"
        private const val API = "https://www.googleapis.com/drive/v3"
        private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3"
        const val KEY_ACCOUNT = "googleAccount"
        const val KEY_LAST = "backupLast"
        const val KEY_AUTO = "backupAuto"

        /** One request straight to Google (not through Tor or a proxy). Returns the code and the text it sent back. */
        fun http(method: String, url: String, token: String?, body: ByteArray? = null, type: String? = null, override: String? = null): Pair<Int, String> {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.requestMethod = method
                c.connectTimeout = 20_000
                c.readTimeout = 30_000
                if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
                if (override != null) c.setRequestProperty("X-HTTP-Method-Override", override)
                if (body != null) {
                    c.doOutput = true
                    if (type != null) c.setRequestProperty("Content-Type", type)
                    c.setFixedLengthStreamingMode(body.size)
                    c.outputStream.use { it.write(body) }
                }
                val code = c.responseCode
                val stream = if (code in 200..299) c.inputStream else c.errorStream
                val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
                return code to text
            } finally {
                c.disconnect()
            }
        }
    }
}

private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { c ->
    addOnSuccessListener { if (c.isActive) c.resume(it) }
    addOnFailureListener { e -> if (c.isActive) c.resumeWith(Result.failure(e)) }
    addOnCanceledListener { if (c.isActive) c.resumeWith(Result.failure(java.util.concurrent.CancellationException("cancelled"))) }
}
