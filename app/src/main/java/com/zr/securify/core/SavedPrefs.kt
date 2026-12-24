package com.zr.securify.core

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import org.json.JSONArray
import java.io.ByteArrayInputStream
import java.io.ObjectInputStream

/**
 * The app's saved settings, bookmarks and tabs. Kept in the same file and the
 * same format the Flutter version used (its shared_preferences plugin), so
 * updating to this version keeps everything.
 *
 * Every read is type-safe: a key saved with another type by an older version
 * is skipped and the default kept, never a crash.
 */
class SavedPrefs(private val sp: SharedPreferences) {

    /** The first profile's, which also keep what all profiles share. */
    constructor(context: Context) : this(context.getSharedPreferences(FILE, Context.MODE_PRIVATE))

    private fun k(key: String) = PREFIX + key

    fun contains(key: String) = sp.contains(k(key))

    /** The raw value, decoded: Boolean, Long, Double, String or List<String>. */
    fun get(key: String): Any? = decode(sp.all[k(key)])

    fun getBool(key: String): Boolean? = get(key) as? Boolean

    fun getString(key: String): String? = get(key) as? String

    fun getInt(key: String): Int? = when (val v = get(key)) {
        is Long -> v.toInt()
        is Int -> v
        else -> null
    }

    fun getLong(key: String): Long? = when (val v = get(key)) {
        is Long -> v
        is Int -> v.toLong()
        else -> null
    }

    fun getDouble(key: String): Double? = when (val v = get(key)) {
        is Double -> v
        is Long -> v.toDouble()
        is Int -> v.toDouble()
        is Float -> v.toDouble()
        else -> null
    }

    @Suppress("UNCHECKED_CAST")
    fun getStringList(key: String): List<String>? = (get(key) as? List<*>)?.mapNotNull { it as? String }

    /** Waits until what was saved is on the phone, for right before the app stops. */
    fun flush() { sp.edit().commit() }

    fun edit(block: Editor.() -> Unit) {
        val e = Editor(sp.edit())
        e.block()
        e.raw.apply()
    }

    inner class Editor(val raw: SharedPreferences.Editor) {
        fun putBool(key: String, v: Boolean) { raw.putBoolean(k(key), v) }
        fun putString(key: String, v: String) { raw.putString(k(key), v) }
        fun putInt(key: String, v: Int) { raw.putLong(k(key), v.toLong()) }
        fun putLong(key: String, v: Long) { raw.putLong(k(key), v) }
        fun putDouble(key: String, v: Double) { raw.putString(k(key), DOUBLE_PREFIX + v.toString()) }
        fun putStringList(key: String, v: List<String>) {
            raw.putString(k(key), JSON_LIST_PREFIX + JSONArray(v).toString())
        }
        fun remove(key: String) { raw.remove(k(key)) }
    }

    companion object {
        const val FILE = "FlutterSharedPreferences"
        const val PREFIX = "flutter."
        const val DOUBLE_PREFIX = "VGhpcyBpcyB0aGUgcHJlZml4IGZvciBEb3VibGUu"
        const val LIST_PREFIX = "VGhpcyBpcyB0aGUgcHJlZml4IGZvciBhIGxpc3Qu"
        const val JSON_LIST_PREFIX = "$LIST_PREFIX!"

        /** Turns a value as Flutter stored it into a plain Kotlin value. */
        fun decode(raw: Any?): Any? {
            if (raw !is String) return raw
            return when {
                raw.startsWith(JSON_LIST_PREFIX) -> try {
                    val arr = JSONArray(raw.substring(JSON_LIST_PREFIX.length))
                    List(arr.length()) { arr.optString(it) }
                } catch (_: Exception) {
                    null
                }
                raw.startsWith(LIST_PREFIX) -> decodeOldList(raw.substring(LIST_PREFIX.length))
                raw.startsWith(DOUBLE_PREFIX) -> raw.substring(DOUBLE_PREFIX.length).toDoubleOrNull()
                else -> raw
            }
        }

        /** Older plugin versions kept lists as a base64 Java-serialized ArrayList. */
        private fun decodeOldList(text: String): List<String>? = try {
            val bytes = Base64.decode(text, Base64.DEFAULT)
            ObjectInputStream(ByteArrayInputStream(bytes)).use { stream ->
                (stream.readObject() as? List<*>)?.mapNotNull { it as? String }
            }
        } catch (_: Throwable) {
            null
        }
    }
}
