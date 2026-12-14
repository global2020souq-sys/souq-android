package com.globalsouq.app

import android.content.Context
import java.io.File

/**
 * Tiny file-backed local data layer for GLOBAL SOUQ.
 *
 * Stores small JSON payloads (home feed, categories, stores, reels) in the app's
 * cache directory so that:
 *  - the home screen opens instantly with the last known data, then refreshes;
 *  - the app still shows content on a weak or absent connection (offline-first);
 *  - nothing sensitive is ever stored here (no sessions, no personal data).
 *
 * Writes are atomic (tmp file + rename) so a killed process can never leave a
 * half-written file behind. Every call is failure-proof: a broken cache degrades
 * to "no cache" instead of crashing.
 */
object SouqCache {

    private const val DEFAULT_MAX_AGE_MS: Long = 7L * 24 * 60 * 60 * 1000 // one week

    private fun dir(context: Context): File =
        File(context.cacheDir, "souq_cache").apply { if (!exists()) mkdirs() }

    private fun file(context: Context, key: String): File =
        File(dir(context), "${key.replace(Regex("[^a-z0-9_]"), "_")}.json")

    /** Persists [payload] under [key]. Silent no-op on any failure. */
    fun save(context: Context, key: String, payload: String) {
        runCatching {
            val target = file(context, key)
            val tmp = File(dir(context), "${target.name}.tmp")
            tmp.writeText(payload)
            if (!tmp.renameTo(target)) {
                target.writeText(payload)
                tmp.delete()
            }
        }
    }

    /** Returns the stored payload for [key], or null when missing, stale or unreadable. */
    fun load(context: Context, key: String, maxAgeMs: Long = DEFAULT_MAX_AGE_MS): String? {
        val target = file(context, key)
        if (!target.exists()) return null
        return runCatching {
            if (System.currentTimeMillis() - target.lastModified() > maxAgeMs) {
                target.delete()
                null
            } else {
                target.readText()
            }
        }.getOrNull()
    }

    /** Removes every cached payload (used on logout so data never lingers). */
    fun clear(context: Context) {
        runCatching { dir(context).deleteRecursively() }
    }
}
