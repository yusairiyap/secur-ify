package com.zr.securify

import android.content.SharedPreferences
import com.zr.securify.core.SavedPrefs

/** Saved settings that are only in memory, for tests of what's built on them. */
fun FakePrefs() = SavedPrefs(object : SharedPreferences {
    private val all = HashMap<String, Any?>()
    override fun getAll() = all
    override fun contains(key: String) = key in all
    @Suppress("UNCHECKED_CAST") private fun <T> read(key: String, or: T) = if (key in all) all[key] as T else or
    override fun getString(key: String, or: String?) = read(key, or)
    override fun getStringSet(key: String, or: MutableSet<String>?) = read(key, or)
    override fun getInt(key: String, or: Int) = read(key, or)
    override fun getLong(key: String, or: Long) = read(key, or)
    override fun getFloat(key: String, or: Float) = read(key, or)
    override fun getBoolean(key: String, or: Boolean) = read(key, or)
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private fun set(key: String, v: Any?): SharedPreferences.Editor { all[key] = v; return this }
        override fun putString(key: String, v: String?) = set(key, v)
        override fun putStringSet(key: String, v: MutableSet<String>?) = set(key, v)
        override fun putInt(key: String, v: Int) = set(key, v)
        override fun putLong(key: String, v: Long) = set(key, v)
        override fun putFloat(key: String, v: Float) = set(key, v)
        override fun putBoolean(key: String, v: Boolean) = set(key, v)
        override fun remove(key: String): SharedPreferences.Editor { all.remove(key); return this }
        override fun clear(): SharedPreferences.Editor { all.clear(); return this }
        override fun commit() = true
        override fun apply() {}
    }
})
