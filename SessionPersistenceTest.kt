package com.globalsouq.app

import android.content.SharedPreferences
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** AUDIT_REPORT #1: what persistSession writes, restoreSession must read back from the same store. */
class SessionPersistenceTest {
    @After fun reset() = ApiClient.clearLocalSession()

    @Test
    fun `saved session is restored after the in-memory session is lost`() {
        ApiClient.clearLocalSession()
        ApiClient.restoreSessionFrom(MemoryPrefs(mutableMapOf("session_cookie" to "sid=abc", "current_user_id" to "user-1")))
        val store = MemoryPrefs()
        ApiClient.persistSessionTo(store)

        ApiClient.clearLocalSession() // simulates process death
        assertNull(ApiClient.sessionCookie)
        ApiClient.restoreSessionFrom(store)

        assertEquals("sid=abc", ApiClient.sessionCookie)
        assertEquals("user-1", ApiClient.currentUserId())
    }

    @Test
    fun `wiped session is not restored`() {
        val store = MemoryPrefs(mutableMapOf("session_cookie" to "sid=abc", "current_user_id" to "user-1"))
        ApiClient.wipeSessionIn(store)
        ApiClient.clearLocalSession()
        ApiClient.restoreSessionFrom(store)
        assertNull(ApiClient.sessionCookie)
        assertNull(ApiClient.currentUserId())
    }

    @Test
    fun `missing store keeps the app signed out`() {
        ApiClient.clearLocalSession()
        ApiClient.restoreSessionFrom(null)
        assertNull(ApiClient.sessionCookie)
    }

    /** In-memory stand-in for SharedPreferences (only string values are used by the session). */
    private class MemoryPrefs(val values: MutableMap<String, String?> = mutableMapOf()) : SharedPreferences {
        override fun getString(key: String, defValue: String?) = if (values.containsKey(key)) values[key] else defValue
        override fun contains(key: String) = values.containsKey(key)
        override fun getAll(): MutableMap<String, *> = values.toMutableMap()
        override fun getStringSet(key: String, defValues: MutableSet<String>?) = defValues
        override fun getInt(key: String, defValue: Int) = defValue
        override fun getLong(key: String, defValue: Long) = defValue
        override fun getFloat(key: String, defValue: Float) = defValue
        override fun getBoolean(key: String, defValue: Boolean) = defValue
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            override fun putString(key: String, value: String?) = apply { values[key] = value }
            override fun clear() = apply { values.clear() }
            override fun remove(key: String) = apply { values.remove(key) }
            override fun apply() {}
            override fun commit() = true
            override fun putStringSet(key: String, values: MutableSet<String>?) = this
            override fun putInt(key: String, value: Int) = this
            override fun putLong(key: String, value: Long) = this
            override fun putFloat(key: String, value: Float) = this
            override fun putBoolean(key: String, value: Boolean) = this
        }
    }
}
