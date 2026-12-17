package com.globalsouq.app

import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

/** Horizontal product carousel used by the home page sections. */
@Composable
internal fun HomeProductRail(items: JSONArray, language: String, onOpen: () -> Unit) {
    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(items.length()) { index ->
            val product = items.optJSONObject(index) ?: JSONObject()
            val title = product.optString("title").ifBlank { uiText(language, "منتج", "Product", "بەرهەم") }
            val store = product.optString("store_name")
            val currency = product.optString("currency_code").ifBlank { "USD" }
            val price = homePriceText(product, currency)
            val rating = product.optString("average_rating").takeIf { it.isNotBlank() && it != "null" && it != "0.0" }
            val badge = product.optString("badge").takeIf { it.isNotBlank() && it != "null" }
            SouqProductCard(
                title = title,
                storeName = store,
                priceText = price,
                modifier = Modifier.width(172.dp),
                imageUrl = homeProductImage(product),
                rating = rating,
                badge = badge,
                onClick = onOpen
            )
        }
    }
}

/** Lightweight shimmer-style placeholder shown while the first product page loads. */
@Composable
internal fun HomeProductSkeletonRow() {
    val base = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(3) {
            Column(
                Modifier.width(172.dp).clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surface).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(16.dp)).background(base))
                Box(Modifier.fillMaxWidth(0.85f).height(12.dp).clip(RoundedCornerShape(6.dp)).background(base))
                Box(Modifier.fillMaxWidth(0.55f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(base))
                Box(Modifier.fillMaxWidth(0.4f).height(14.dp).clip(RoundedCornerShape(6.dp)).background(base))
            }
        }
    }
}

/** Extracts a product array from any of the shapes the API may return. */
internal fun homeProductsOf(body: String): JSONArray = runCatching {
    val trimmed = body.trim()
    if (trimmed.startsWith("[")) JSONArray(trimmed)
    else {
        val obj = JSONObject(trimmed)
        obj.optJSONArray("products") ?: obj.optJSONArray("items") ?: obj.optJSONArray("results") ?: JSONArray()
    }
}.getOrDefault(JSONArray())

/** Extracts the reels array from the reels endpoint payload. */
internal fun homeReelsOf(body: String): JSONArray = runCatching {
    val trimmed = body.trim()
    if (trimmed.startsWith("[")) JSONArray(trimmed)
    else {
        val obj = JSONObject(trimmed)
        obj.optJSONArray("reels") ?: obj.optJSONArray("items") ?: obj.optJSONArray("data") ?: JSONArray()
    }
}.getOrDefault(JSONArray())

/** Reads category labels defensively; falls back to an empty list. */
internal fun homeCategoryLabels(body: String): List<String> = runCatching {
    val trimmed = body.trim()
    val array = if (trimmed.startsWith("[")) JSONArray(trimmed) else {
        val obj = JSONObject(trimmed)
        obj.optJSONArray("categories") ?: obj.optJSONArray("items") ?: obj.optJSONArray("data") ?: JSONArray()
    }
    (0 until array.length()).mapNotNull { index ->
        val item = array.optJSONObject(index) ?: return@mapNotNull null
        item.optString("name").ifBlank { item.optString("label") }.ifBlank { item.optString("title") }.ifBlank { item.optString("slug") }.takeIf { it.isNotBlank() }
    }.distinct().take(12)
}.getOrDefault(emptyList())

/** Curated category rail used until the server returns its own taxonomy. */
internal fun homeDefaultCategories(language: String): List<String> = listOf(
    uiText(language, "إلكترونيات", "Electronics", "ئەلیکترۆنی"),
    uiText(language, "أزياء", "Fashion", "جلوبەرگ"),
    uiText(language, "منزل", "Home", "ماڵ"),
    uiText(language, "جمال", "Beauty", "جوانی"),
    uiText(language, "رياضة", "Sports", "وەرزش"),
    uiText(language, "سيارات", "Cars", "ئۆتۆمبێل"),
    uiText(language, "كتب", "Books", "کتێب"),
    uiText(language, "أطفال", "Kids", "منداڵان")
)

/** Maps a category label to a representative icon. */
internal fun homeCategoryIcon(label: String): androidx.compose.ui.graphics.vector.ImageVector {
    val key = label.lowercase()
    return when {
        key.contains("elect") || key.contains("إلكتر") || key.contains("ئەلیکتر") || key.contains("phone") || key.contains("هاتف") -> Icons.Default.Devices
        key.contains("fashion") || key.contains("أزياء") || key.contains("جلوب") || key.contains("cloth") || key.contains("ملابس") -> Icons.Default.Checkroom
        key.contains("home") || key.contains("منزل") || key.contains("ماڵ") || key.contains("furnit") || key.contains("أثاث") -> Icons.Default.Chair
        key.contains("beauty") || key.contains("جمال") || key.contains("جوانی") || key.contains("cosmet") -> Icons.Default.Spa
        key.contains("sport") || key.contains("رياض") || key.contains("وەرزش") -> Icons.Default.SportsSoccer
        key.contains("car") || key.contains("سيار") || key.contains("ئۆتۆ") -> Icons.Default.DirectionsCar
        key.contains("book") || key.contains("كتب") || key.contains("کتێب") -> Icons.Default.MenuBook
        key.contains("kid") || key.contains("أطفال") || key.contains("منداڵ") || key.contains("toy") -> Icons.Default.Toys
        key.contains("pet") || key.contains("حيوان") -> Icons.Default.Pets
        key.contains("food") || key.contains("طعام") || key.contains("غذ") -> Icons.Default.Restaurant
        else -> Icons.Default.Category
    }
}

/** Best-effort image URL for a product payload. */
internal fun homeProductImage(product: JSONObject): String? {
    val direct = product.optString("image_url").ifBlank { product.optString("thumbnail_url") }.ifBlank { product.optString("media_url") }
    if (direct.startsWith("http")) return direct
    val media = product.optJSONArray("media") ?: return null
    for (i in 0 until media.length()) {
        val value = media.optString(i)
        if (value.startsWith("http")) return value
    }
    return null
}

/** Formats a minor-unit price with its currency code. */
internal fun homePriceText(product: JSONObject, currency: String): String {
    val minor = product.optLong("price_minor", -1L)
    if (minor < 0) {
        val raw = product.optString("price")
        return if (raw.isBlank() || raw == "null") "—" else "$raw $currency"
    }
    return "${formatMinor(minor)} $currency"
}
