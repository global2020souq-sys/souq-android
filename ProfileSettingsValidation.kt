package com.globalsouq.app

import java.net.URI
import java.nio.charset.StandardCharsets

/** Pure validation shared by profile editing and account settings. */
internal object ProfileSettingsValidation {
    fun isValidUsername(value: String): Boolean {
        val normalized = value.trim()
        return normalized.length in 3..32 && normalized.all { it.isLetterOrDigit() || it == '_' || it == '.' || it == '-' }
    }

    fun isValidDisplayName(value: String): Boolean = value.isBlank() || value.trim().length in 1..80

    fun isValidBio(value: String): Boolean = value.length <= 500

    fun isValidSocialUrl(value: String): Boolean {
        val candidate = value.trim()
        if (candidate.isEmpty() || candidate.length > 2048 || candidate.any { it.isWhitespace() || it.isISOControl() }) return false
        return try {
            val uri = URI(candidate)
            uri.scheme.equals("https", ignoreCase = true) &&
                !uri.host.isNullOrBlank() &&
                uri.rawUserInfo == null &&
                uri.fragment?.contains('\n') != true
        } catch (_: Exception) {
            false
        }
    }

    fun isValidPassword(value: String): Boolean {
        val bytes = value.toByteArray(StandardCharsets.UTF_8).size
        return bytes in 12..128 && '\u0000' !in value
    }
}
