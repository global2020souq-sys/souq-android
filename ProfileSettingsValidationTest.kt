package com.globalsouq.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Profile edit rules: what the server accepts, the client must pre-check identically. */
class ProfileSettingsValidationTest {

    @Test
    fun `usernames follow the server rules`() {
        assertTrue(ProfileSettingsValidation.isValidUsername("ahmad_shop"))
        assertTrue(ProfileSettingsValidation.isValidUsername("A1b2c3"))
        assertTrue(ProfileSettingsValidation.isValidUsername("أحمد")) // any letters, latin or not
        assertFalse(ProfileSettingsValidation.isValidUsername(""))
        assertFalse(ProfileSettingsValidation.isValidUsername("ab")) // too short
        assertFalse(ProfileSettingsValidation.isValidUsername("has space"))
        assertFalse(ProfileSettingsValidation.isValidUsername("bad-char!"))
    }

    @Test
    fun `display name is optional but bounded`() {
        assertTrue(ProfileSettingsValidation.isValidDisplayName(""))
        assertTrue(ProfileSettingsValidation.isValidDisplayName("أحمد العلي"))
        assertTrue(ProfileSettingsValidation.isValidDisplayName(" ".repeat(2))) // blank counts as cleared
        assertFalse(ProfileSettingsValidation.isValidDisplayName("x".repeat(81)))
    }

    @Test
    fun `bio is bounded at 500 characters`() {
        assertTrue(ProfileSettingsValidation.isValidBio(""))
        assertTrue(ProfileSettingsValidation.isValidBio("ب".repeat(500)))
        assertFalse(ProfileSettingsValidation.isValidBio("ب".repeat(501)))
    }

    @Test
    fun `social links must be https with a host and no embedded credentials`() {
        assertTrue(ProfileSettingsValidation.isValidSocialUrl("https://instagram.com/souq.user"))
        assertTrue(ProfileSettingsValidation.isValidSocialUrl("https://www.tiktok.com/@souq"))
        assertTrue(ProfileSettingsValidation.isValidSocialUrl("https://example.com/page"))
        assertFalse(ProfileSettingsValidation.isValidSocialUrl("http://instagram.com/souq")) // no http
        assertFalse(ProfileSettingsValidation.isValidSocialUrl(""))
        assertFalse(ProfileSettingsValidation.isValidSocialUrl("instagram.com/souq")) // no scheme
        assertFalse(ProfileSettingsValidation.isValidSocialUrl("https://user:pass@example.com")) // embedded credentials
    }

    @Test
    fun `passwords are bounded by byte length, not character classes`() {
        assertTrue(ProfileSettingsValidation.isValidPassword("Str0ng!passw")) // 12 bytes
        assertTrue(ProfileSettingsValidation.isValidPassword("alllowercase1!")) // 14 bytes, no class rules
        assertTrue(ProfileSettingsValidation.isValidPassword("NoDigits!here")) // 13 bytes
        assertFalse(ProfileSettingsValidation.isValidPassword("short"))
        assertFalse(ProfileSettingsValidation.isValidPassword("x".repeat(129)))
    }
}
