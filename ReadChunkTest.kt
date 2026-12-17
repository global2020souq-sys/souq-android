package com.globalsouq.app

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream

/** AUDIT_REPORT #22: chunk reading when the file length is unknown. */
class ReadChunkTest {
    /** Returns at most one byte per read(), like some content providers. */
    private class TrickleStream(bytes: ByteArray) : InputStream() {
        private val inner = ByteArrayInputStream(bytes)
        override fun read() = inner.read()
        override fun read(b: ByteArray, off: Int, len: Int) = inner.read(b, off, minOf(len, 1))
    }

    @Test
    fun `full chunks then a shorter last chunk then end`() {
        val stream = ByteArrayInputStream(ByteArray(10) { it.toByte() })
        assertArrayEquals(byteArrayOf(0, 1, 2, 3), ApiClient.readChunk(stream, 4))
        assertArrayEquals(byteArrayOf(4, 5, 6, 7), ApiClient.readChunk(stream, 4))
        assertArrayEquals(byteArrayOf(8, 9), ApiClient.readChunk(stream, 4))
        assertNull(ApiClient.readChunk(stream, 4))
    }

    @Test
    fun `slow streams still fill whole chunks`() {
        val stream = TrickleStream(ByteArray(6) { it.toByte() })
        assertArrayEquals(byteArrayOf(0, 1, 2, 3, 4), ApiClient.readChunk(stream, 5))
        assertArrayEquals(byteArrayOf(5), ApiClient.readChunk(stream, 5))
        assertNull(ApiClient.readChunk(stream, 5))
    }
}
