package com.globalsouq.app

import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.delay
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

@Composable
internal fun SmartSearchExperience(language: String, initialQuery: String = "") {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val locale = when (language) { "en" -> "en"; "ku" -> "ku"; else -> "ar" }
    var query by remember(initialQuery) { mutableStateOf(initialQuery) }
    var minPrice by remember { mutableStateOf("") }
    var maxPrice by remember { mutableStateOf("") }
    var minRating by remember { mutableStateOf("") }
    var country by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var onlyAvailable by remember { mutableStateOf(false) }
    var sort by remember { mutableStateOf("newest") }
    var suggestions by remember { mutableStateOf(JSONArray()) }
    var history by remember { mutableStateOf(JSONArray()) }
    var products by remember { mutableStateOf(JSONArray()) }
    var stores by remember { mutableStateOf(JSONArray()) }
    var status by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var showFilters by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }

    fun runSearch() {
        val minValue = minPrice.toBigDecimalOrNull()
        val maxValue = maxPrice.toBigDecimalOrNull()
        val ratingValue = minRating.toBigDecimalOrNull()
        failed = true
        if (minPrice.isNotBlank() && minValue == null) {
            status = uiText(language, "أدخل قيمة صحيحة للحد الأدنى للسعر.", "Enter a valid minimum price.", "نرخێکی دروست بۆ کەمترین نرخ بنووسە.")
            return
        }
        if (maxPrice.isNotBlank() && maxValue == null) {
            status = uiText(language, "أدخل قيمة صحيحة للحد الأعلى للسعر.", "Enter a valid maximum price.", "نرخێکی دروست بۆ زۆرترین نرخ بنووسە.")
            return
        }
        if (minValue != null && minValue.signum() < 0 || maxValue != null && maxValue.signum() < 0 || minValue != null && maxValue != null && minValue > maxValue) {
            status = uiText(
                language,
                "نطاق السعر غير صحيح؛ يجب أن يكون الحد الأدنى أقل من أو مساوياً للحد الأعلى.",
                "Invalid price range: the minimum must be lower than or equal to the maximum.",
                "مەودای نرخ هەڵەیە: دەبێت کەمترین نرخ کەمتر یان یەکسان بێت لەگەڵ زۆرترین."
            )
            return
        }
        if (minRating.isNotBlank() && (ratingValue == null || ratingValue < java.math.BigDecimal.ZERO || ratingValue > java.math.BigDecimal("5"))) {
            status = uiText(language, "أقل تقييم يجب أن يكون رقماً بين 0 و5.", "The minimum rating must be a number between 0 and 5.", "کەمترین هەڵسەنگاندن دەبێت ژمارەیەک بێت لە نێوان 0 و 5.")
            return
        }
        scope.launch {
            loading = true
            searched = true
            status = ""
            failed = false
            try {
                val result = withContext(Dispatchers.IO) {
                    ApiClient.smartSearch(context, query.trim(), minPrice, maxPrice, minRating, if (onlyAvailable) true else null, sort, locale, country.trim(), city.trim())
                }
                if (result.ok) {
                    try {
                        val data = JSONObject(result.body)
                        products = data.optJSONArray("products") ?: JSONArray()
                        stores = data.optJSONArray("stores") ?: JSONArray()
                        status = if (products.length() == 0 && stores.length() == 0) {
                            uiText(language, "لا توجد نتائج مطابقة لبحثك.", "No results matched your search.", "هیچ ئەنجامێک نەدۆزرایەوە.")
                        } else {
                            uiText(
                                language,
                                "${products.length()} منتجات • ${stores.length()} متاجر",
                                "${products.length()} products • ${stores.length()} stores",
                                "${products.length()} بەرهەم • ${stores.length()} فرۆشگا"
                            )
                        }
                        if (query.isNotBlank()) withContext(Dispatchers.IO) { ApiClient.saveSearch(context, query.trim(), locale) }
                    } catch (_: Exception) {
                        products = JSONArray(); stores = JSONArray()
                        failed = true
                        status = uiText(language, "تعذر قراءة نتائج البحث؛ حاول مرة أخرى.", "Could not read the search results. Please try again.", "نەتوانرا ئەنجامەکان بخوێنرێنەوە؛ تکایە دووبارە هەوڵ بدە.")
                    }
                } else {
                    failed = true
                    status = uiText(
                        language,
                        "فشل البحث (${result.code}).",
                        "Search failed (${result.code}).",
                        "گەڕان سەرکەوتوو نەبوو (${result.code})."
                    )
                }
            } catch (_: Exception) {
                failed = true
                status = uiText(
                    language,
                    "تعذر الاتصال بالخادم. تحقق من اتصال الإنترنت وعنوان API ثم أعد المحاولة.",
                    "Could not reach the server. Check your connection and the API address, then try again.",
                    "نەتوانرا پەیوەندی بە سێرڤەر بکرێت. پەیوەندی ئینتەرنێت و ناونیشانی API بپشکنە و دووبارە هەوڵ بدە."
                )
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(initialQuery) {
        if (initialQuery.isNotBlank()) {
            kotlinx.coroutines.delay(180)
            runSearch()
        }
    }
    LaunchedEffect(query) {
        if (query.trim().length >= 2) {
            kotlinx.coroutines.delay(300)
            try {
                val requestedQuery = query.trim()
                val result = withContext(Dispatchers.IO) { ApiClient.searchSuggestions(context, requestedQuery, locale) }
                if (query.trim() == requestedQuery) {
                    if (result.ok) try { suggestions = JSONArray(result.body) } catch (_: Exception) { suggestions = JSONArray() }
                    else suggestions = JSONArray()
                }
            } catch (_: Exception) { suggestions = JSONArray() }
        } else suggestions = JSONArray()
    }
    LaunchedEffect(Unit) {
        try {
            val result = withContext(Dispatchers.IO) { ApiClient.searchHistory(context) }
            if (result.ok) try { history = JSONArray(result.body) } catch (_: Exception) { history = JSONArray() }
        } catch (_: Exception) { history = JSONArray() }
    }

    val sortOptions = listOf(
        "newest" to uiText(language, "الأحدث", "Newest", "نوێترین"),
        "price_asc" to uiText(language, "الأقل سعراً", "Price: low to high", "نرخ: کەم بۆ زۆر"),
        "price_desc" to uiText(language, "الأعلى سعراً", "Price: high to low", "نرخ: زۆر بۆ کەم"),
        "best_selling" to uiText(language, "الأكثر مبيعاً", "Best selling", "زۆرترین فرۆشتن"),
        "rating" to uiText(language, "الأعلى تقييماً", "Top rated", "بەرزترین هەڵسەنگاندن")
    )

    Column(
        Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SouqTextField(
            value = query,
            onValueChange = { query = it },
            label = uiText(language, "ابحث عن المنتجات والمتاجر", "Search products and stores", "گەڕان بۆ بەرهەم و فرۆشگا"),
            modifier = Modifier.fillMaxWidth(),
            leadingIcon = SouqIcons.Search,
            trailing = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = ""; suggestions = JSONArray() }) {
                        Icon(Icons.Default.Close, contentDescription = uiText(language, "مسح", "Clear", "پاککردنەوە"), modifier = Modifier.size(18.dp))
                    }
                }
            },
            imeAction = androidx.compose.ui.text.input.ImeAction.Search,
            onDone = { runSearch() }
        )

        if (loading) {
            LinearProgressIndicator(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)))
        }

        if (suggestions.length() > 0) {
            androidx.compose.foundation.lazy.LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(minOf(suggestions.length(), 8)) { idx ->
                    val item = suggestions.optJSONObject(idx) ?: JSONObject()
                    AssistChip(
                        onClick = {
                            when (item.optString("type")) {
                                "country" -> { country = item.optString("label"); query = "" }
                                "city" -> {
                                    val parts = item.optString("label").split(" · ")
                                    city = parts.firstOrNull().orEmpty()
                                    if (parts.size > 1) country = parts.last()
                                    query = ""
                                }
                                else -> query = item.optString("label")
                            }
                            runSearch()
                        },
                        label = { Text(item.optString("label"), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = showFilters,
                onClick = { showFilters = !showFilters },
                label = { Text(uiText(language, "تصفية متقدمة", "Advanced filters", "فلتەری پێشکەوتوو")) },
                leadingIcon = { Icon(Icons.Default.Tune, null, modifier = Modifier.size(16.dp)) }
            )
            Spacer(Modifier.weight(1f))
            if (minPrice.isNotBlank() || maxPrice.isNotBlank() || minRating.isNotBlank() || country.isNotBlank() || city.isNotBlank() || onlyAvailable) {
                TextButton(onClick = {
                    minPrice = ""; maxPrice = ""; minRating = ""; country = ""; city = ""; onlyAvailable = false
                }) {
                    Text(uiText(language, "إعادة ضبط", "Reset", "ڕێکخستنەوە"), style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        if (showFilters) {
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = minPrice,
                            onValueChange = { minPrice = it.filter { ch -> ch.isDigit() || ch == '.' }.take(12) },
                            modifier = Modifier.weight(1f),
                            label = { Text(uiText(language, "أقل سعر", "Min price", "کەمترین نرخ")) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )
                        OutlinedTextField(
                            value = maxPrice,
                            onValueChange = { maxPrice = it.filter { ch -> ch.isDigit() || ch == '.' }.take(12) },
                            modifier = Modifier.weight(1f),
                            label = { Text(uiText(language, "أعلى سعر", "Max price", "زۆرترین نرخ")) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = minRating,
                            onValueChange = { minRating = it.filter { ch -> ch.isDigit() || ch == '.' }.take(3) },
                            modifier = Modifier.weight(1f),
                            label = { Text(uiText(language, "أقل تقييم 0–5", "Min rating 0–5", "کەمترین هەڵسەنگاندن 0–5")) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = onlyAvailable, onCheckedChange = { onlyAvailable = it })
                            Text(uiText(language, "متوفر فقط", "In stock only", "تەنها بەردەست"), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = country,
                            onValueChange = { country = it },
                            modifier = Modifier.weight(1f),
                            label = { Text(uiText(language, "البلد", "Country", "وڵات")) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )
                        OutlinedTextField(
                            value = city,
                            onValueChange = { city = it },
                            modifier = Modifier.weight(1f),
                            label = { Text(uiText(language, "المدينة", "City", "شار")) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )
                    }
                }
            }
        }

        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(sortOptions.size) { idx ->
                val (key, label) = sortOptions[idx]
                FilterChip(selected = sort == key, onClick = { sort = key }, label = { Text(label, maxLines = 1) })
            }
        }

        SouqPrimaryButton(
            label = if (loading) uiText(language, "جارٍ البحث...", "Searching...", "گەڕان...") else uiText(language, "بحث وتطبيق الفلاتر", "Search with filters", "گەڕان و جێبەجێکردنی فلتەر"),
            onClick = { runSearch() },
            modifier = Modifier.fillMaxWidth(),
            enabled = !loading,
            loading = loading,
            icon = SouqIcons.Search
        )

        if (status.isNotBlank()) {
            SouqStatusStrip(status, success = !failed)
        }

        if (products.length() == 0 && stores.length() == 0 && history.length() > 0) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        uiText(language, "عمليات البحث الأخيرة", "Recent searches", "گەڕانەکانی ئەم دواییە"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    TextButton(onClick = {
                        scope.launch {
                            val cleared = withContext(Dispatchers.IO) { ApiClient.clearSearchHistory(context) }
                            if (cleared.ok) history = JSONArray()
                        }
                    }) {
                        Text(uiText(language, "مسح السجل", "Clear history", "سڕینەوەی مێژوو"), style = MaterialTheme.typography.labelMedium)
                    }
                }
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(minOf(history.length(), 8)) { idx ->
                        val term = history.optJSONObject(idx)?.optString("query").orEmpty()
                        if (term.isNotBlank()) {
                            AssistChip(onClick = { query = term; runSearch() }, label = { Text(term, maxLines = 1) })
                        }
                    }
                }
            }
        }

        LazyColumn(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 20.dp)
        ) {
            if (products.length() > 0) {
                item {
                    SouqSectionBar(
                        title = uiText(language, "المنتجات", "Products", "بەرهەمەکان"),
                        subtitle = uiText(language, "${products.length()} نتيجة", "${products.length()} results", "${products.length()} ئەنجام")
                    )
                }
                items((products.length() + 1) / 2) { rowIdx ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (col in 0..1) {
                            val idx = rowIdx * 2 + col
                            if (idx < products.length()) {
                                val item = products.optJSONObject(idx) ?: JSONObject()
                                val amount = runCatching {
                                    java.math.BigDecimal(item.optString("price_minor", "0"))
                                        .movePointLeft(2).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString()
                                }.getOrDefault("—")
                                SouqProductCard(
                                    title = item.optString("title"),
                                    storeName = item.optString("store_name"),
                                    priceText = "$amount ${item.optString("currency_code")}",
                                    modifier = Modifier.weight(1f),
                                    imageUrl = homeProductImage(item),
                                    rating = item.optString("average_rating"),
                                    badge = if (!item.isNull("available_quantity") && item.optLong("available_quantity") <= 0)
                                        uiText(language, "نفدت", "Sold out", "تەواو بوو") else null,
                                    onClick = {}
                                )
                            } else {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            if (stores.length() > 0) {
                item {
                    SouqSectionBar(
                        title = uiText(language, "المتاجر", "Stores", "فرۆشگاکان"),
                        subtitle = uiText(language, "${stores.length()} متجر", "${stores.length()} stores", "${stores.length()} فرۆشگا")
                    )
                }
                items(stores.length()) { idx ->
                    val item = stores.optJSONObject(idx) ?: JSONObject()
                    Card(
                        Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            SouqAvatarInitial(item.optString("name"), 46.dp)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    item.optString("name"),
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    uiText(
                                        language,
                                        "متجر • ${item.optInt("product_count")} منتجات",
                                        "Store • ${item.optInt("product_count")} products",
                                        "فرۆشگا • ${item.optInt("product_count")} بەرهەم"
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            val verified = item.optString("verification_status")
                            if (verified.isNotBlank() && verified != "unverified") {
                                Icon(Icons.Default.Verified, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
            if (searched && !loading && products.length() == 0 && stores.length() == 0 && !failed) {
                item {
                    SouqEmptyState(
                        icon = SouqIcons.Search,
                        title = uiText(language, "لا توجد نتائج مطابقة", "No matching results", "هیچ ئەنجامێکی گونجاو نییە"),
                        subtitle = uiText(language, "جرّب كلمات أخرى أو خفّف الفلاتر", "Try different words or fewer filters", "وشەی تر تاقی بکەرەوە یان فلتەر کەم بکە")
                    )
                }
            }
        }
    }
}
