package com.globalsouq.app

internal enum class CartRewriteOutcome { UPDATED, RESTORED, FAILED }

/**
 * Replaces the server cart with [desired] using the only calls the server offers: clear + add.
 * If any step fails, the cart is cleared again and [original] is re-added, so a dropped
 * connection or an out-of-stock line does not leave the cart half-empty.
 * FAILED means even the restore failed and the cart may be missing lines.
 *
 * TODO(server, AUDIT_REPORT #2): replace with PATCH /api/v1/marketplace/cart/items/{product_id}
 *  (set quantity / remove one line in a single call); then this clear-and-rebuild goes away.
 */
internal fun rewriteCartLines(
    original: List<Pair<String, Int>>,
    desired: List<Pair<String, Int>>,
    clear: () -> Boolean,
    add: (productId: String, quantity: Int) -> Boolean
): CartRewriteOutcome {
    if (clear() && desired.all { (productId, quantity) -> add(productId, quantity) }) return CartRewriteOutcome.UPDATED
    // A failed clear may still have emptied the cart server-side, so restore in every failure case.
    val restored = clear() && original.all { (productId, quantity) -> add(productId, quantity) }
    return if (restored) CartRewriteOutcome.RESTORED else CartRewriteOutcome.FAILED
}
