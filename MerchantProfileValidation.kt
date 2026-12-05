package com.globalsouq.app

import java.net.URI

/** Strict client-side guards mirroring the merchant profile and catalogue contracts. */
internal fun isValidMerchantStoreName(value: String): Boolean = value.trim().length in 2..120
internal fun isValidMerchantStoreDescription(value: String): Boolean = value.length <= 4000
internal fun isValidMerchantStoreAddress(value: String): Boolean = value.length <= 300
internal fun isValidMerchantContactPhone(value: String): Boolean =
    value.isBlank() || value.trim().matches(Regex("^\\+[1-9][0-9]{6,14}$"))

internal fun isValidMerchantHttpsUrl(value: String): Boolean {
    if (value.isBlank()) return true
    if (value.length > 2048 || value.any { it.isWhitespace() || it.isISOControl() }) return false
    return runCatching {
        val uri = URI(value.trim())
        uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank() &&
            uri.userInfo == null && (uri.port == -1 || uri.port in 1..65535)
    }.getOrDefault(false)
}

internal fun areValidMerchantCoordinates(latitude: String, longitude: String): Boolean {
    if (latitude.isBlank() && longitude.isBlank()) return true
    if (latitude.isBlank() || longitude.isBlank()) return false
    val lat = latitude.trim().toDoubleOrNull() ?: return false
    val lon = longitude.trim().toDoubleOrNull() ?: return false
    return lat.isFinite() && lon.isFinite() && lat in -90.0..90.0 && lon in -180.0..180.0
}

internal fun areValidMerchantCategories(raw: String): Boolean {
    if (raw.isBlank()) return true
    val values = raw.split(',').map(String::trim)
    return values.size <= 12 && values.all { it.length in 2..50 } &&
        values.map { it.lowercase() }.distinct().size == values.size
}

internal fun isValidMerchantProductSku(value: String): Boolean =
    value.trim().length in 1..80 && value.none { it.isISOControl() }
internal fun isValidMerchantProductTitle(value: String): Boolean = value.trim().length in 2..240
internal fun isValidMerchantProductDescription(value: String): Boolean = value.length <= 10000
internal fun isValidMerchantProductType(value: String): Boolean = value in setOf("physical", "service", "repair_part")
internal fun isValidMerchantProductPrice(value: String): Boolean = parseMinorUnits(value)?.let { it >= 0L } == true
