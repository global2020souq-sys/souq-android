package com.globalsouq.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun `parses a complete manifest`() {
        val info = UpdateChecker.parseManifest(
            """{"version_code":202,"version_name":"20.2","apk_url":"https://example.com/app.apk","notes":"إصلاحات"}"""
        )
        assertTrue(info != null)
        assertEquals(202L, info!!.versionCode)
        assertEquals("20.2", info.versionName)
        assertEquals("https://example.com/app.apk", info.apkUrl)
        assertEquals("إصلاحات", info.notes)
    }

    @Test
    fun `parses a manifest with only version_code`() {
        val info = UpdateChecker.parseManifest("""{"version_code":203}""")
        assertTrue(info != null)
        assertEquals(203L, info!!.versionCode)
        assertEquals("203", info.versionName)
        assertEquals("", info.apkUrl)
        assertEquals("", info.notes)
    }

    @Test
    fun `rejects missing or invalid version_code`() {
        assertNull(UpdateChecker.parseManifest("""{"version_name":"20.2"}"""))
        assertNull(UpdateChecker.parseManifest("""{"version_code":0}"""))
        assertNull(UpdateChecker.parseManifest("""{"version_code":-5}"""))
        assertNull(UpdateChecker.parseManifest("""{"version_code":"not-a-number"}"""))
    }

    @Test
    fun `rejects broken json`() {
        assertNull(UpdateChecker.parseManifest("not json at all"))
        assertNull(UpdateChecker.parseManifest(""))
    }

    @Test
    fun `update available only when manifest code is higher`() {
        val info = UpdateChecker.parseManifest("""{"version_code":202,"version_name":"20.2"}""")
        assertTrue(UpdateChecker.isUpdateAvailable(201L, info))
        assertFalse(UpdateChecker.isUpdateAvailable(202L, info))
        assertFalse(UpdateChecker.isUpdateAvailable(203L, info))
        // No manifest at all is never an update.
        assertFalse(UpdateChecker.isUpdateAvailable(201L, null))
    }
}
