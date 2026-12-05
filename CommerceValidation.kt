package com.globalsouq.app

import java.math.RoundingMode
import java.time.Instant
import java.util.UUID

/** Pure input validation shared by Smart Services UI and local regression tests. */
internal fun parseMinorUnits(raw: String): Long? = try {
    val value = raw.trim().toBigDecimal()
    if (value.scale() > 2) null
    else value.setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact()
} catch (_: Exception) { null }

internal fun isUuid(raw: String): Boolean = try {
    UUID.fromString(raw.trim()).toString() == raw.trim().lowercase()
} catch (_: Exception) { false }

internal fun isValidFutureInstantRange(starts: String, ends: String, now: Instant = Instant.now()): Boolean = try {
    val start = Instant.parse(starts.trim())
    val end = Instant.parse(ends.trim())
    !start.isBefore(now) && end.isAfter(start)
} catch (_: Exception) { false }

/** Reject future timestamps, zero timestamps, and stale cached locations. */
internal fun isFreshLocation(timestampMillis: Long, nowMillis: Long, maxAgeMillis: Long = 300_000L): Boolean =
    timestampMillis > 0L && nowMillis >= timestampMillis && nowMillis - timestampMillis <= maxAgeMillis

internal fun areValidCoordinates(latitude: Double, longitude: Double): Boolean =
    latitude.isFinite() && longitude.isFinite() && latitude in -90.0..90.0 && longitude in -180.0..180.0

internal fun isAllowedUsedCondition(value: String): Boolean =
    value in setOf("new_like", "excellent", "good", "fair", "for_parts")

internal fun isAllowedUsedCategory(value: String): Boolean =
    value in setOf("phones", "laptops", "electronics", "cars", "other")


/** Validate an auction bid against the displayed price and required increment. */
internal fun isValidAuctionBid(amountMinor: Long, currentPriceMinor: Long, minIncrementMinor: Long): Boolean =
    amountMinor > 0L && currentPriceMinor >= 0L && minIncrementMinor > 0L &&
        currentPriceMinor <= Long.MAX_VALUE - minIncrementMinor && amountMinor >= currentPriceMinor + minIncrementMinor

/** ISO-4217-style three-letter currency guard used before building commerce requests. */
internal fun isValidCurrencyCode(value: String): Boolean = value.matches(Regex("^[A-Z]{3}$"))

/** Avoid accepting malformed or whitespace-only user-facing descriptions. */
internal fun isValidBoundedText(value: String, minLength: Int, maxLength: Int): Boolean =
    minLength >= 0 && maxLength >= minLength && value.trim().length in minLength..maxLength

/** Used-listing years must be finite and within the database constraint. */
internal fun isValidUsageYears(value: Double?): Boolean =
    value == null || (value.isFinite() && value in 0.0..100.0)

/** A manufacture year is optional, but when supplied must fit SMALLINT and not be implausibly future-dated. */
internal fun isValidManufactureYear(value: Int?, currentYear: Int): Boolean =
    value == null || (value in 1900..(currentYear + 1) && value <= Short.MAX_VALUE.toInt())


/** Validate the defects array before it is serialized to JSON or stored by the API. */
internal fun areValidUsedDefects(values: List<String>, maxItems: Int = 20): Boolean =
    maxItems >= 0 && values.size <= maxItems && values.all { it.isNotBlank() && it.trim().length <= 200 }

/** A bid is offered only while the auction is scheduled/live and inside its time window. */
internal fun isAuctionAcceptingBids(
    status: String,
    startsAt: String,
    endsAt: String,
    now: Instant = Instant.now()
): Boolean = try {
    val start = Instant.parse(startsAt.trim())
    val end = Instant.parse(endsAt.trim())
    status in setOf("scheduled", "live") && !now.isBefore(start) && now.isBefore(end)
} catch (_: Exception) { false }

/** Avoid creating opportunities with invalid dates or malformed optional HTTPS targets. */
internal fun isValidOpportunityWindow(startsAt: String?, endsAt: String?): Boolean = try {
    if (startsAt.isNullOrBlank() || endsAt.isNullOrBlank()) true
    else Instant.parse(endsAt.trim()).isAfter(Instant.parse(startsAt.trim()))
} catch (_: Exception) { false }

internal fun isValidHttpsTarget(value: String?): Boolean =
    value.isNullOrBlank() || (value.trim().startsWith("https://", ignoreCase = true) &&
        runCatching { java.net.URI(value.trim()).let { it.host != null && it.userInfo == null } }.getOrDefault(false))
