package com.globalsouq.app

import android.app.Activity
import android.content.Context
import android.view.WindowManager

/**
 * Device-side security helpers.
 *
 * FLAG_SECURE: when enabled, Android blocks screenshots, screen recording and
 * the app thumbnail in the recents screen for every screen of the app. The
 * preference lives in gsq_settings and is applied at activity start and
 * immediately when the user toggles it in Settings -> Privacy.
 */
object SouqSecurity {

    const val PREF_SECURE_SCREEN = "secure_screen"
    private const val PREFS_NAME = "gsq_settings"

    fun secureScreenEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(PREF_SECURE_SCREEN, false)

    fun setSecureScreen(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(PREF_SECURE_SCREEN, enabled).apply()
    }

    fun applyFlagSecure(activity: Activity?, enabled: Boolean) {
        if (activity == null) return
        if (enabled) {
            activity.window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}
