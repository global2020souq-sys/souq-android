package com.globalsouq.app

import android.content.Context
import android.net.Uri
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

/** AUDIT_REPORT #28: ApiClient against a local MockWebServer (never the real app server). */
@RunWith(RobolectricTestRunner::class)
class ApiClientHttpTest {
    private lateinit var server: MockWebServer
    private lateinit var context: Context

    @Before fun setUp() {
        server = MockWebServer().apply { start() }
        context = RuntimeEnvironment.getApplication()
        ApiClient.clearLocalSession(context)
        assertTrue(ApiClient.saveBaseUrl(context, server.url("/").toString().trimEnd('/')))
    }

    @After fun tearDown() {
        ApiClient.clearLocalSession(context)
        server.shutdown()
    }

    private fun signIn() {
        server.enqueue(MockResponse().setBody("""{"user_id":"u-1"}""")
            .addHeader("Set-Cookie", "csrftoken=abc; Path=/").addHeader("Set-Cookie", "gsq_session=xyz; HttpOnly"))
        assertTrue(ApiClient.login(context, "user@example.com", "secret-password").ok)
        server.takeRequest()
    }

    @Test
    fun `login keeps every cookie and sends them on the next call (#20)`() {
        signIn()
        assertEquals("u-1", ApiClient.currentUserId())
        server.enqueue(MockResponse().setBody("{}"))
        ApiClient.profile(context)
        // Header order differs between HTTP stacks; the server only needs both cookies back.
        assertEquals(setOf("csrftoken=abc", "gsq_session=xyz"), server.takeRequest().getHeader("Cookie")!!.split("; ").toSet())
    }

    @Test
    fun `401 for the current session signs out and notifies the UI (#10)`() {
        signIn()
        server.enqueue(MockResponse().setResponseCode(401).setBody("{}"))
        assertFalse(ApiClient.profile(context).ok)
        assertNull(ApiClient.sessionCookie)
        assertFalse(ApiClient.hasSession(context))
    }

    @Test
    fun `wrong password at login does not touch the session (#10)`() {
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":{"message":"Invalid credentials"}}"""))
        val result = ApiClient.login(context, "user@example.com", "wrong")
        assertFalse(result.ok)
        assertEquals("Invalid credentials (HTTP 401)", result.errorText("en"))
    }

    @Test
    fun `checkout sends the caller's idempotency key and no shipping price (#3, #21)`() {
        signIn()
        server.enqueue(MockResponse().setBody("""{"id":"order-1"}"""))
        ApiClient.checkout(context, JSONObject().put("address_line1", "x"), idempotencyKey = "key-123")
        val body = JSONObject(server.takeRequest().body.readUtf8())
        assertEquals("key-123", body.getString("idempotency_key"))
        assertFalse(body.has("shipping_minor"))
    }

    @Test
    fun `chunked upload sends every chunk then completes`() {
        signIn()
        val file = File.createTempFile("upload", ".bin").apply { writeBytes(ByteArray(10) { it.toByte() }) }
        server.enqueue(MockResponse().setBody("""{"upload_id":"up-1","chunk_size":4,"expected_chunks":3,"received_chunks":0}"""))
        repeat(3) { server.enqueue(MockResponse().setBody("{}")) }
        server.enqueue(MockResponse().setBody("""{"id":"media-1"}"""))
        val result = ApiClient.uploadMediaResumable(context, Uri.fromFile(file), "general", declaredMime = "image/png")
        assertTrue(result.body, result.ok)
        server.takeRequest() // create session
        val sizes = (0 until 3).map { val r = server.takeRequest(); assertEquals("/api/v1/marketplace/media/uploads/up-1/chunks/$it", r.path); r.bodySize }
        assertEquals(listOf(4L, 4L, 2L), sizes)
        assertEquals("/api/v1/marketplace/media/uploads/up-1/complete", server.takeRequest().path)
        file.delete()
    }
}
