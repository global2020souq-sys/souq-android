package com.globalsouq.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** AUDIT_REPORT #20: every Set-Cookie line is kept, not only the first one. */
class CookieHeaderTest {
    @Test
    fun `all cookies are sent back without their attributes`() {
        val header = ApiClient.cookieHeaderFrom(listOf(
            "csrftoken=abc; Path=/; SameSite=Lax",
            "gsq_session=xyz; HttpOnly; Secure; Path=/"
        ))
        assertEquals("csrftoken=abc; gsq_session=xyz", header)
    }

    @Test
    fun `single cookie keeps the previous behaviour`() {
        assertEquals("gsq_session=xyz", ApiClient.cookieHeaderFrom(listOf("gsq_session=xyz; HttpOnly")))
    }

    @Test
    fun `deleted and malformed cookies are dropped`() {
        assertEquals("b=2", ApiClient.cookieHeaderFrom(listOf("a=; Max-Age=0", "b=2", "garbage", "=nameless")))
    }

    @Test
    fun `no usable cookie leaves the session unchanged`() {
        assertNull(ApiClient.cookieHeaderFrom(emptyList()))
        assertNull(ApiClient.cookieHeaderFrom(listOf("a=; Max-Age=0")))
    }
}
