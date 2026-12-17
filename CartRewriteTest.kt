package com.globalsouq.app

import org.junit.Assert.assertEquals
import org.junit.Test

/** AUDIT_REPORT #2: a failed cart edit must put the original lines back. */
class CartRewriteTest {
    /** Fake server cart; [failAddOf] makes adding that product fail once. */
    private class FakeCart(lines: List<Pair<String, Int>>, var failAddOf: String? = null, var failClears: Int = 0) {
        val lines = lines.toMutableList()
        fun clear(): Boolean { if (failClears > 0) { failClears--; return false }; lines.clear(); return true }
        fun add(id: String, qty: Int): Boolean {
            if (id == failAddOf) { failAddOf = null; return false }
            lines += id to qty; return true
        }
    }

    private val original = listOf("a" to 1, "b" to 2)

    @Test
    fun `successful edit writes the desired lines`() {
        val cart = FakeCart(original)
        val outcome = rewriteCartLines(original, listOf("a" to 1, "b" to 3), cart::clear, cart::add)
        assertEquals(CartRewriteOutcome.UPDATED, outcome)
        assertEquals(listOf("a" to 1, "b" to 3), cart.lines)
    }

    @Test
    fun `add failure mid-way restores the original lines`() {
        val cart = FakeCart(original, failAddOf = "b")
        val outcome = rewriteCartLines(original, listOf("a" to 1, "b" to 3), cart::clear, cart::add)
        assertEquals(CartRewriteOutcome.RESTORED, outcome)
        assertEquals(original, cart.lines)
    }

    @Test
    fun `clear failure still leaves the original lines`() {
        val cart = FakeCart(original, failClears = 1)
        val outcome = rewriteCartLines(original, listOf("a" to 1), cart::clear, cart::add)
        assertEquals(CartRewriteOutcome.RESTORED, outcome)
        assertEquals(original, cart.lines)
    }

    @Test
    fun `restore failure is reported`() {
        val cart = FakeCart(original, failClears = 2)
        val outcome = rewriteCartLines(original, listOf("a" to 1), cart::clear, cart::add)
        assertEquals(CartRewriteOutcome.FAILED, outcome)
    }
}
