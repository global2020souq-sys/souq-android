package com.globalsouq.app

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * In-app update check.
 *
 * The app fetches a small JSON manifest from a URL the user sets in
 * Settings -> About -> Updates and compares its version_code with the
 * installed one. The manifest can be hosted anywhere (the API server,
 * GitHub Pages, any static host):
 *
 *   {
 *     "version_code": 202,
 *     "version_name": "20.2",
 *     "apk_url": "https://.../GLOBAL_SOUQ_v20.2_b202.apk",
 *     "notes": "ما الجديد في هذا الإصدار"
 *   }
 *
 * No endpoint on the project's API server is required, and a missing or
 * broken manifest is never an error the user sees as a crash: it is a
 * status message.
 */
data class SouqUpdateInfo(
    val versionCode: Long,
    val versionName: String,
    val apkUrl: String,
    val notes: String
)

object UpdateChecker {

    const val PREFS_NAME = "gsq_settings"
    const val PREF_MANIFEST_URL = "update_manifest_url"

    /** Pure parsing, no Android dependency: unit-testable on the JVM. */
    fun parseManifest(body: String): SouqUpdateInfo? = try {
        val json = JSONObject(body)
        val code = json.optLong("version_code", -1L)
        if (code <= 0L) null
        else SouqUpdateInfo(
            versionCode = code,
            versionName = json.optString("version_name").ifBlank { code.toString() },
            apkUrl = json.optString("apk_url").takeUnless { it.isBlank() || it == "null" }.orEmpty(),
            notes = json.optString("notes").takeUnless { it.isBlank() || it == "null" }.orEmpty()
        )
    } catch (_: Exception) {
        null
    }

    fun isUpdateAvailable(installedVersionCode: Long, info: SouqUpdateInfo?): Boolean =
        info != null && info.versionCode > installedVersionCode

    /**
     * Fetches and parses the manifest. Returns the parsed info, or null when the
     * URL is blank, unreachable, or holds anything unparsable. HTTP status is
     * surfaced through [onHttpStatus] so the caller can show a precise message.
     */
    fun check(manifestUrl: String, onHttpStatus: (Int) -> Unit = {}): SouqUpdateInfo? {
        if (manifestUrl.isBlank()) return null
        if (!manifestUrl.startsWith("https://")) return null
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(manifestUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 10_000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Cache-Control", "no-cache")
            }
            val status = connection.responseCode
            onHttpStatus(status)
            if (status !in 200..299) null
            else connection.inputStream.use { stream ->
                stream.bufferedReader().use { reader -> parseManifest(reader.readText()) }
            }
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    fun savedManifestUrl(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(PREF_MANIFEST_URL, "").orEmpty()

    fun saveManifestUrl(context: Context, value: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(PREF_MANIFEST_URL, value.trim()).apply()
    }
}
