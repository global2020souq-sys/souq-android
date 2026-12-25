package com.globalsouq.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The local database layer: writes survive, damaged files read empty, logout wipes everything. */
@RunWith(RobolectricTestRunner::class)
class SouqLocalStoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before fun reset() = SouqLocalStore.clearAll(context)
    @After fun cleanup() = SouqLocalStore.clearAll(context)

    @Test
    fun `saved list is read back intact`() {
        val rows = JSONArray().put(JSONObject().put("store_name", "متجر النور").put("unread_count", 3))
        SouqLocalStore.saveList(context, SouqLocalStore.TABLE_CONVERSATIONS, rows)
        val loaded = SouqLocalStore.loadList(context, SouqLocalStore.TABLE_CONVERSATIONS)
        assertEquals(1, loaded.length())
        assertEquals("متجر النور", loaded.optJSONObject(0)?.optString("store_name"))
        assertEquals(3, loaded.optJSONObject(0)?.optInt("unread_count"))
    }

    @Test
    fun `empty list never overwrites a good cached copy`() {
        val rows = JSONArray().put(JSONObject().put("id", "a"))
        SouqLocalStore.saveList(context, SouqLocalStore.TABLE_NOTIFICATIONS, rows)
        SouqLocalStore.saveList(context, SouqLocalStore.TABLE_NOTIFICATIONS, JSONArray())
        assertEquals(1, SouqLocalStore.loadList(context, SouqLocalStore.TABLE_NOTIFICATIONS).length())
    }

    @Test
    fun `missing or damaged table reads as empty instead of crashing`() {
        assertEquals(0, SouqLocalStore.loadList(context, SouqLocalStore.TABLE_HOME_PRODUCTS).length())
        val file = java.io.File(java.io.File(context.filesDir, "localdb"), "corrupt.json")
        file.parentFile?.mkdirs()
        file.writeText("{not valid json")
        assertEquals(0, SouqLocalStore.loadList(context, "corrupt").length())
        assertEquals(0, SouqLocalStore.loadObject(context, "corrupt").length())
    }

    @Test
    fun `ageMinutes reports -1 for missing tables and minutes for saved ones`() {
        assertEquals(-1L, SouqLocalStore.ageMinutes(context, SouqLocalStore.TABLE_CONVERSATIONS))
        SouqLocalStore.saveList(context, SouqLocalStore.TABLE_CONVERSATIONS, JSONArray().put(JSONObject().put("id", "x")))
        val age = SouqLocalStore.ageMinutes(context, SouqLocalStore.TABLE_CONVERSATIONS)
        assertTrue(age >= 0L && age < 2L)
    }

    @Test
    fun `clearAll wipes every table so accounts never share cache`() {
        SouqLocalStore.saveList(context, SouqLocalStore.TABLE_CONVERSATIONS, JSONArray().put(JSONObject().put("id", "x")))
        SouqLocalStore.saveObject(context, SouqLocalStore.TABLE_HOME_CATEGORIES, JSONObject().put("names", JSONArray().put("إلكترونيات")))
        SouqLocalStore.clearAll(context)
        assertEquals(0, SouqLocalStore.loadList(context, SouqLocalStore.TABLE_CONVERSATIONS).length())
        assertEquals(0, SouqLocalStore.loadObject(context, SouqLocalStore.TABLE_HOME_CATEGORIES).length())
    }
}
