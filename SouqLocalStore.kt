package com.globalsouq.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * SouqLocalStore — the app's local database layer.
 *
 * Small, dependency-free tables kept as JSON files inside the app's private
 * storage (filesDir/localdb). Writes are atomic (temp file + rename) so a
 * killed process can never leave a half-written table, and reads never throw:
 * a damaged or missing table just reads as empty.
 *
 * Purpose: the last known conversations, notifications and home data stay
 * visible when the network is down, instead of an empty screen. Everything in
 * here is a cache of server data only — no passwords, no session material —
 * and it is wiped on sign-out (ApiClient.clearLocalSession).
 */
object SouqLocalStore {
    /** Known tables. Keep the names short and stable: they are file names. */
    const val TABLE_CONVERSATIONS = "conversations"
    const val TABLE_NOTIFICATIONS = "notifications"
    const val TABLE_HOME_PRODUCTS = "home_products"
    const val TABLE_HOME_CATEGORIES = "home_categories"

    private const val MAX_AGE_MS = 24L * 60 * 60 * 1000 // one day: older copies stop being served

    private fun tableFile(context: Context, table: String): File {
        val safeTable = table.filter { it.isLetterOrDigit() || it == '_' }.ifBlank { "table" }
        return File(File(context.filesDir, "localdb"), "$safeTable.json")
    }

    private fun writeAtomic(target: File, content: String) {
        try {
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.writeText(content, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                // rename can fail across some filesystems; fall back to a direct write
                target.writeText(content, Charsets.UTF_8)
                tmp.delete()
            }
        } catch (_: Exception) { }
    }

    /** Saves a JSON array (a table's rows). Replaces the previous content. */
    fun saveList(context: Context, table: String, data: JSONArray) {
        if (data.length() == 0) return // never overwrite good cache with an empty reply
        val envelope = JSONObject()
            .put("saved_at", System.currentTimeMillis())
            .put("rows", data)
        writeAtomic(tableFile(context, table), envelope.toString())
    }

    /** Saves a JSON object (a single-row table, e.g. the home payload). */
    fun saveObject(context: Context, table: String, data: JSONObject) {
        if (data.length() == 0) return
        val envelope = JSONObject()
            .put("saved_at", System.currentTimeMillis())
            .put("row", data)
        writeAtomic(tableFile(context, table), envelope.toString())
    }

    /** Reads a table's rows; empty when missing, damaged or older than one day. */
    fun loadList(context: Context, table: String): JSONArray {
        val file = tableFile(context, table)
        return try {
            if (!file.exists()) return JSONArray()
            val envelope = JSONObject(file.readText(Charsets.UTF_8))
            val savedAt = envelope.optLong("saved_at", 0L)
            if (savedAt <= 0L || System.currentTimeMillis() - savedAt > MAX_AGE_MS) return JSONArray()
            envelope.optJSONArray("rows") ?: JSONArray()
        } catch (_: Exception) { JSONArray() }
    }

    /** Reads a single-row table; empty object when missing, damaged or stale. */
    fun loadObject(context: Context, table: String): JSONObject {
        val file = tableFile(context, table)
        return try {
            if (!file.exists()) return JSONObject()
            val envelope = JSONObject(file.readText(Charsets.UTF_8))
            val savedAt = envelope.optLong("saved_at", 0L)
            if (savedAt <= 0L || System.currentTimeMillis() - savedAt > MAX_AGE_MS) return JSONObject()
            envelope.optJSONObject("row") ?: JSONObject()
        } catch (_: Exception) { JSONObject() }
    }

    /** Minutes since the table was last written, or -1 when there is no copy. */
    fun ageMinutes(context: Context, table: String): Long = try {
        val file = tableFile(context, table)
        if (!file.exists()) -1L
        else {
            val savedAt = JSONObject(file.readText(Charsets.UTF_8)).optLong("saved_at", 0L)
            if (savedAt <= 0L) -1L else (System.currentTimeMillis() - savedAt) / 60000L
        }
    } catch (_: Exception) { -1L }

    /** Wipes every table. Called on sign-out so one account never sees another's cache. */
    fun clearAll(context: Context) {
        try {
            val dir = File(context.filesDir, "localdb")
            dir.listFiles()?.forEach { it.delete() }
        } catch (_: Exception) { }
    }
}
