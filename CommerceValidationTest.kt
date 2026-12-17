package com.globalsouq.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * Unit tests for the pure validation helpers in CommerceValidation.kt.
 * These functions are pure (no Android dependencies), so they run on the JVM
 * with `./gradlew :app:testDebugUnitTest` and in CI.
 */
class CommerceValidationTest {

    // ---- parseMinorUnits ----

    @Test
    fun `whole amount converts to minor units`() {
        assertEquals(1000L, parseMinorUnits("10"))
    }

    @Test
    fun `decimal amounts convert to minor units`() {
        assertEquals(1050L, parseMinorUnits("10.5"))
        assertEquals(1055L, parseMinorUnits("10.55"))
    }

    @Test
    fun `more than two decimal places is rejected`() {
        assertEquals(null, parseMinorUnits("10.555"))
    }

    @Test
    fun `non numeric and empty input is rejected`() {
        assertEquals(null, parseMinorUnits("abc"))
        assertEquals(null, parseMinorUnits(""))
    }

    // ---- isUuid ----

    @Test
    fun `lowercase uuid is accepted`() {
        assertTrue(isUuid("123e4567-e89b-12d3-a456-426614174000"))
    }

    @Test
    fun `uppercase uuid is canonicalized and accepted`() {
        assertTrue(isUuid("123E4567-E89B-12D3-A456-426614174000"))
    }

    @Test
    fun `malformed uuid is rejected`() {
        assertFalse(isUuid("not-a-uuid"))
    }

    // ---- isValidFutureInstantRange ----

    @Test
    fun `future window with end after start is accepted`() {
        assertTrue(
            isValidFutureInstantRange(
                "2030-01-01T00:00:00Z",
                "2030-02-01T00:00:00Z"
            )
        )
    }

    @Test
    fun `start in the past is rejected`() {
        assertFalse(
            isValidFutureInstantRange(
                "2020-01-01T00:00:00Z",
                "2030-02-01T00:00:00Z"
            )
        )
    }

    @Test
    fun `end before start is rejected`() {
        assertFalse(
            isValidFutureInstantRange(
                "2030-02-01T00:00:00Z",
                "2030-01-01T00:00:00Z"
            )
        )
    }

    @Test
    fun `unparseable timestamps are rejected`() {
        assertFalse(isValidFutureInstantRange("yesterday", "tomorrow"))
    }

    // ---- isFreshLocation ----

    @Test
    fun `recent timestamp is fresh`() {
        assertTrue(isFreshLocation(timestampMillis = 999_000L, nowMillis = 1_000_000L))
    }

    @Test
    fun `stale timestamp is not fresh`() {
        assertFalse(isFreshLocation(timestampMillis = 100_000L, nowMillis = 1_000_000L))
    }

    @Test
    fun `future timestamp is not fresh`() {
        assertFalse(isFreshLocation(timestampMillis = 1_500_000L, nowMillis = 1_000_000L))
    }

    @Test
    fun `zero timestamp is not fresh`() {
        assertFalse(isFreshLocation(timestampMillis = 0L, nowMillis = 1_000_000L))
    }

    // ---- areValidCoordinates ----

    @Test
    fun `valid coordinates are accepted`() {
        assertTrue(areValidCoordinates(33.5138, 36.2765))
    }

    @Test
    fun `out of range latitude or longitude is rejected`() {
        assertFalse(areValidCoordinates(91.0, 0.0))
        assertFalse(areValidCoordinates(0.0, 181.0))
    }

    @Test
    fun `non finite coordinates are rejected`() {
        assertFalse(areValidCoordinates(Double.NaN, 0.0))
        assertFalse(areValidCoordinates(0.0, Double.POSITIVE_INFINITY))
    }

    // ---- allowed value sets ----

    @Test
    fun `known used conditions are accepted`() {
        assertTrue(isAllowedUsedCondition("excellent"))
        assertTrue(isAllowedUsedCondition("for_parts"))
    }

    @Test
    fun `unknown used condition is rejected`() {
        assertFalse(isAllowedUsedCondition("junk"))
    }

    @Test
    fun `known used categories are accepted`() {
        assertTrue(isAllowedUsedCategory("phones"))
    }

    @Test
    fun `unknown used category is rejected`() {
        assertFalse(isAllowedUsedCategory("furniture"))
    }

    // ---- isValidAuctionBid ----

    @Test
    fun `bid at exactly current plus increment is accepted`() {
        assertTrue(isValidAuctionBid(amountMinor = 1050L, currentPriceMinor = 1000L, minIncrementMinor = 50L))
    }

    @Test
    fun `bid below current plus increment is rejected`() {
        assertFalse(isValidAuctionBid(amountMinor = 1049L, currentPriceMinor = 1000L, minIncrementMinor = 50L))
    }

    @Test
    fun `zero or negative bid is rejected`() {
        assertFalse(isValidAuctionBid(amountMinor = 0L, currentPriceMinor = 1000L, minIncrementMinor = 50L))
    }

    @Test
    fun `bid arithmetic that would overflow is rejected`() {
        assertFalse(
            isValidAuctionBid(
                amountMinor = Long.MAX_VALUE,
                currentPriceMinor = Long.MAX_VALUE - 10L,
                minIncrementMinor = 20L
            )
        )
    }

    // ---- isValidCurrencyCode ----

    @Test
    fun `three letter uppercase currency is accepted`() {
        assertTrue(isValidCurrencyCode("USD"))
    }

    @Test
    fun `lowercase or wrong length currency is rejected`() {
        assertFalse(isValidCurrencyCode("usd"))
        assertFalse(isValidCurrencyCode("USDX"))
        assertFalse(isValidCurrencyCode("US"))
    }

    // ---- isValidBoundedText ----

    @Test
    fun `text inside bounds is accepted`() {
        assertTrue(isValidBoundedText("hello", 1, 10))
    }

    @Test
    fun `whitespace only text is rejected`() {
        assertFalse(isValidBoundedText("   ", 1, 10))
    }

    @Test
    fun `text longer than the bound is rejected`() {
        assertFalse(isValidBoundedText("0123456789x", 1, 10))
    }

    @Test
    fun `inverted bounds are rejected`() {
        assertFalse(isValidBoundedText("hello", 5, 1))
    }

    // ---- isValidUsageYears ----

    @Test
    fun `null usage years is optional and accepted`() {
        assertTrue(isValidUsageYears(null))
    }

    @Test
    fun `plausible usage years are accepted`() {
        assertTrue(isValidUsageYears(5.0))
    }

    @Test
    fun `implausible or non finite usage years are rejected`() {
        assertFalse(isValidUsageYears(150.0))
        assertFalse(isValidUsageYears(Double.NaN))
    }

    // ---- isValidManufactureYear ----

    @Test
    fun `null manufacture year is optional and accepted`() {
        assertTrue(isValidManufactureYear(null, currentYear = 2026))
    }

    @Test
    fun `current and next year are accepted`() {
        assertTrue(isValidManufactureYear(2026, currentYear = 2026))
        assertTrue(isValidManufactureYear(2027, currentYear = 2026))
    }

    @Test
    fun `future or ancient years are rejected`() {
        assertFalse(isValidManufactureYear(2028, currentYear = 2026))
        assertFalse(isValidManufactureYear(1899, currentYear = 2026))
    }

    // ---- areValidUsedDefects ----

    @Test
    fun `short list of non blank defects is accepted`() {
        assertTrue(areValidUsedDefects(listOf("scratched screen", "battery replaced")))
    }

    @Test
    fun `list over the item cap is rejected`() {
        assertFalse(areValidUsedDefects(List(21) { "defect" }))
    }

    @Test
    fun `blank defect entry is rejected`() {
        assertFalse(areValidUsedDefects(listOf("a", "   ")))
    }

    // ---- isAuctionAcceptingBids ----

    @Test
    fun `live auction inside its window accepts bids`() {
        val now = Instant.now()
        val past = now.minusSeconds(3600).toString()
        val future = now.plusSeconds(3600).toString()
        assertTrue(isAuctionAcceptingBids("live", past, future))
    }

    @Test
    fun `ended auction does not accept bids`() {
        val now = Instant.now()
        val past = now.minusSeconds(3600).toString()
        assertFalse(isAuctionAcceptingBids("ended", past, past))
    }

    @Test
    fun `scheduled auction that has not started does not accept bids`() {
        val now = Instant.now()
        val future = now.plusSeconds(3600).toString()
        assertFalse(isAuctionAcceptingBids("scheduled", future, future))
    }

    // ---- isValidOpportunityWindow ----

    @Test
    fun `missing window is optional and accepted`() {
        assertTrue(isValidOpportunityWindow(null, null))
        assertTrue(isValidOpportunityWindow("", ""))
    }

    @Test
    fun `end after start is accepted`() {
        assertTrue(isValidOpportunityWindow("2026-01-01T00:00:00Z", "2026-02-01T00:00:00Z"))
    }

    @Test
    fun `opportunity window end before start is rejected`() {
        assertFalse(isValidOpportunityWindow("2026-02-01T00:00:00Z", "2026-01-01T00:00:00Z"))
    }

    // ---- isValidHttpsTarget ----

    @Test
    fun `missing target is optional and accepted`() {
        assertTrue(isValidHttpsTarget(null))
        assertTrue(isValidHttpsTarget(""))
    }

    @Test
    fun `https target is accepted`() {
        assertTrue(isValidHttpsTarget("https://example.com/page"))
    }

    @Test
    fun `plain http target is rejected`() {
        assertFalse(isValidHttpsTarget("http://example.com/page"))
    }

    @Test
    fun `target with embedded credentials is rejected`() {
        assertFalse(isValidHttpsTarget("https://user@example.com/page"))
    }
}
