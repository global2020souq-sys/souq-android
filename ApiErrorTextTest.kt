package com.globalsouq.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** AUDIT_REPORT #14/#28: users see the server's message or a localized fallback, never a raw body. */
class ApiErrorTextTest {
    @Test
    fun `server JSON error message is used`() {
        assertEquals("Out of stock (HTTP 409)", authApiErrorMessage(409, """{"error":{"code":"stock","message":"Out of stock"}}""", "en"))
        assertEquals("Bad coupon (HTTP 400)", authApiErrorMessage(400, """{"detail":"Bad coupon"}""", "en"))
    }

    @Test
    fun `html and validation lists fall back to the status message`() {
        val html = authApiErrorMessage(502, "<html><body>Bad Gateway</body></html>", "en")
        assertFalse(html.contains("<html>"))
        assertEquals("Something went wrong on the server. Please try later. (HTTP 502)", html)
        val list = authApiErrorMessage(422, """{"detail":[{"loc":["body","x"],"msg":"field required"}]}""", "en")
        assertEquals("Some details are not valid. Please check them and try again. (HTTP 422)", list)
    }

    @Test
    fun `network failure is localized and has no HTTP suffix`() {
        val ar = authApiErrorMessage(0, "java.net.UnknownHostException: Unable to resolve host", "ar")
        assertTrue(ar.startsWith("تعذر الاتصال بالخادم"))
        assertFalse(ar.contains("Unknown"))
        assertEquals("Could not reach the server. Check your connection and try again.", ApiClient.ApiResult(false, 0, "timeout").errorText("en"))
    }
}
