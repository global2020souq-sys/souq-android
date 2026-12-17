package com.globalsouq.app

import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.delay
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.content.Intent
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import org.json.JSONArray
import org.json.JSONObject

@Composable
internal fun HomeMarketplace(language: String, isMerchant: Boolean, onNavigate: (Screen) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // ---------- community feed state ----------
    var feedMode by remember { mutableStateOf("following") }
    var feedItems by remember { mutableStateOf(JSONArray()) }
    var loading by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    val likedPosts = remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
    val savedPosts = remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
    var commentPostId by remember { mutableStateOf("") }
    var comments by remember { mutableStateOf(JSONArray()) }
    var commentDraft by remember { mutableStateOf("") }

    // ---------- marketplace state ----------
    var trending by remember { mutableStateOf(JSONArray()) }
    var fresh by remember { mutableStateOf(JSONArray()) }
    var featuredStores by remember { mutableStateOf(JSONArray()) }
    var reelItems by remember { mutableStateOf(JSONArray()) }
    var categoryNames by remember { mutableStateOf(listOf<String>()) }
    var activeCategory by remember { mutableStateOf("") }
    var categoryProducts by remember { mutableStateOf(JSONArray()) }
    var categoryLoading by remember { mutableStateOf(false) }
    var homeLoading by remember { mutableStateOf(true) }
    var homeError by remember { mutableStateOf("") }

    fun parsePosts(body: String): JSONArray {
        val raw = JSONArray(body)
        val out = JSONArray()
        for (i in 0 until raw.length()) {
            val item = raw.optJSONObject(i) ?: continue
            if (item.optString("content_type") != "product") out.put(item)
        }
        return out
    }

    fun loadFeed(mode: String, allowFallback: Boolean) {
        scope.launch {
            loading = true
            status = ""
            val r = withContext(Dispatchers.IO) { if (mode == "following") ApiClient.followingFeed(context) else ApiClient.socialDiscover(context, "trending") }
            loading = false
            if (!r.ok) {
                status = uiText(language, "تعذر تحميل المنشورات", "Could not load posts", "نەتوانرا بابەتەکان باربکرێن")
                return@launch
            }
            val posts = try { parsePosts(r.body) } catch (_: Exception) { null }
            if (posts == null) {
                status = uiText(language, "استجابة غير صالحة من الخادم", "Invalid server response", "وەڵامی سێرڤەر نادروستە")
                return@launch
            }
            if (mode == "following" && posts.length() == 0 && allowFallback) {
                feedMode = "trending"
                loadFeed("trending", false)
                return@launch
            }
            feedItems = posts
            status = if (posts.length() == 0) uiText(language, "لا توجد منشورات بعد. تابع حسابات ومتاجر لتظهر هنا.", "No posts yet. Follow accounts and stores to fill your feed.", "هێشتا بابەت نییە. هەژمار و فرۆشگا بەدوا بکەوە.") else ""
        }
    }

    suspend fun loadHome() {
        homeLoading = true
        homeError = ""
        val categoryResult = withContext(Dispatchers.IO) { ApiClient.marketplaceCategories(context) }
        if (categoryResult.ok) categoryNames = homeCategoryLabels(categoryResult.body)
        val trendingResult = withContext(Dispatchers.IO) { ApiClient.smartSearch(context, "", sort = "best_selling", locale = language) }
        if (trendingResult.ok) {
            trending = homeProductsOf(trendingResult.body)
            featuredStores = runCatching { JSONObject(trendingResult.body).optJSONArray("stores") ?: JSONArray() }.getOrDefault(JSONArray())
        }
        val freshResult = withContext(Dispatchers.IO) { ApiClient.smartSearch(context, "", sort = "newest", locale = language) }
        if (freshResult.ok) {
            fresh = homeProductsOf(freshResult.body)
            if (featuredStores.length() == 0) featuredStores = runCatching { JSONObject(freshResult.body).optJSONArray("stores") ?: JSONArray() }.getOrDefault(JSONArray())
        }
        val reelsResult = withContext(Dispatchers.IO) { ApiClient.reels(context) }
        if (reelsResult.ok) reelItems = homeReelsOf(reelsResult.body)
        homeLoading = false
        if (!trendingResult.ok && !freshResult.ok) {
            homeError = uiText(
                language,
                "تعذر تحميل المنتجات المميزة. تحقق من الاتصال ثم أعد المحاولة.",
                "Could not load featured products. Check your connection and retry.",
                "نەتوانرا بەرهەمە دیارەکان باربکرێن. پەیوەندی بپشکنە و دووبارە هەوڵبدەوە."
            )
        }
    }

    LaunchedEffect(Unit) {
        loadFeed("following", true)
        loadHome()
    }

    val hour = remember { java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) }
    val greeting = when {
        hour < 12 -> uiText(language, "صباح الخير", "Good morning", "بەیانی باش")
        hour < 18 -> uiText(language, "مساء الخير", "Good afternoon", "دوای نیوەڕۆ باش")
        else -> uiText(language, "مساء الخير", "Good evening", "ئێوارە باش")
    }

    val categoryRail = if (categoryNames.isNotEmpty()) categoryNames else homeDefaultCategories(language)

    LazyColumn(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        contentPadding = PaddingValues(top = 2.dp, bottom = 26.dp)
    ) {
        // ---------------- hero ----------------
        item {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp))) {
                SouqGradientHero(
                    title = greeting,
                    subtitle = uiText(
                        language,
                        "آلاف المنتجات من متاجر موثوقة حول العالم، بين يديك.",
                        "Thousands of products from verified stores worldwide.",
                        "هەزاران بەرهەم لە فرۆشگاکانی متمانەپێکراو لە جیهاندا."
                    ),
                    eyebrow = "GLOBAL SOUQ",
                    showLogo = true
                ) {
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.White)
                            .clickable { onNavigate(Screen.SEARCH) }
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(SouqIcons.Search, null, tint = SouqPalette.Petrol, modifier = Modifier.size(20.dp))
                        Text(
                            uiText(language, "ابحث عن منتج أو متجر أو حساب…", "Search products, stores, accounts…", "بگەڕێ بۆ بەرهەم، فرۆشگا یان هەژمار…"),
                            color = SouqPalette.Muted,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(SouqAccentGradient),
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Default.Tune, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            uiText(language, "شحن سريع", "Fast delivery", "گەیاندنی خێرا"),
                            uiText(language, "دفع آمن", "Secure payment", "پارەدانی پارێزراو"),
                            uiText(language, "متاجر موثقة", "Verified stores", "فرۆشگای پشتڕاستکراوە")
                        ).forEach { chip ->
                            Row(
                                Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.12f))
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, null, tint = SouqPalette.Copper, modifier = Modifier.size(13.dp))
                                Text(chip, color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // ---------------- quick actions ----------------
        item {
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    SouqQuickAction(uiText(language, "السلة", "Cart", "سەبەتە"), SouqIcons.Bag, { onNavigate(Screen.CART) }, Modifier.weight(1f))
                    SouqQuickAction(uiText(language, "طلباتي", "Orders", "داواکاری"), Icons.Default.ReceiptLong, { onNavigate(Screen.ORDERS) }, Modifier.weight(1f))
                    SouqQuickAction(uiText(language, "المحادثات", "Chats", "گفتوگۆ"), SouqIcons.Chat, { onNavigate(Screen.CHATS) }, Modifier.weight(1f))
                    SouqQuickAction(uiText(language, "ريلز", "Reels", "ڕیلز"), SouqIcons.Reels, { onNavigate(Screen.REELS) }, Modifier.weight(1f))
                    SouqQuickAction(uiText(language, "المتاجر", "Stores", "فرۆشگا"), SouqIcons.Store, { onNavigate(Screen.STORES) }, Modifier.weight(1f))
                }
            }
        }

        // ---------------- categories ----------------
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SouqSectionBar(
                    title = uiText(language, "تسوّق حسب الفئة", "Shop by category", "بازاڕکردن بەپێی پۆل"),
                    subtitle = uiText(language, "اختر فئة لعرض أفضل ما فيها", "Pick a category to see its best", "پۆلێک هەڵبژێرە"),
                    actionLabel = uiText(language, "عرض الكل", "See all", "بینینی هەموو"),
                    onAction = { onNavigate(Screen.SEARCH) }
                )
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(categoryRail.size) { index ->
                        val name = categoryRail[index]
                        SouqCategoryChip(
                            label = name,
                            icon = homeCategoryIcon(name),
                            selected = activeCategory == name,
                            onClick = {
                                if (activeCategory == name) {
                                    activeCategory = ""
                                    categoryProducts = JSONArray()
                                } else {
                                    activeCategory = name
                                    categoryProducts = JSONArray()
                                    scope.launch {
                                        categoryLoading = true
                                        val r = withContext(Dispatchers.IO) { ApiClient.smartSearch(context, name, locale = language) }
                                        categoryLoading = false
                                        if (r.ok) categoryProducts = homeProductsOf(r.body)
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }

        // ---------------- featured stores circles (like the reference design) ----------------
        if (featuredStores.length() > 0) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SouqSectionBar(
                        title = uiText(language, "متاجر مميزة", "Featured stores", "فرۆشگای دیار"),
                        subtitle = uiText(language, "متاجر موثقة تستحق المتابعة", "Trusted stores worth following", "فرۆشگای پشتڕاستکراو"),
                        actionLabel = uiText(language, "الكل", "All", "هەموو"),
                        onAction = { onNavigate(Screen.STORES) }
                    )
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        items(featuredStores.length()) { index ->
                            val store = featuredStores.optJSONObject(index) ?: JSONObject()
                            val storeName = store.optString("name").ifBlank { uiText(language, "متجر", "Store", "فرۆشگا") }
                            val logoUrl = store.optString("logo_url").takeIf { it.startsWith("http") }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.width(76.dp).clickable { onNavigate(Screen.STORES) }
                            ) {
                                Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                                    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(SouqPalette.Copper, Color(0xFFB07D1F))), CircleShape))
                                    Box(Modifier.fillMaxSize().padding(3.dp).background(MaterialTheme.colorScheme.surface, CircleShape))
                                    Box(Modifier.fillMaxSize().padding(4.dp).clip(CircleShape).background(SouqPalette.Petrol.copy(alpha = 0.10f)), contentAlignment = Alignment.Center) {
                                        if (logoUrl != null) AsyncImage(model = ApiClient.mediaDownloadUrl(context, logoUrl), contentDescription = storeName, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                        else Text(storeName.take(1), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = SouqPalette.PetrolSoft)
                                    }
                                    if (store.optString("verification_status") == "verified") Box(Modifier.align(Alignment.BottomEnd).size(16.dp).clip(CircleShape).background(SouqPalette.Copper).border(2.dp, MaterialTheme.colorScheme.surface, CircleShape), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Check, null, modifier = Modifier.size(9.dp), tint = Color(0xFF071D18))
                                    }
                                }
                                Text(storeName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            }
        }

        if (homeError.isNotBlank()) {
            item {
                Card(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.CloudOff, null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(22.dp))
                        Text(
                            homeError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { scope.launch { loadHome() } }) {
                            Text(uiText(language, "إعادة المحاولة", "Retry", "دووبارە هەوڵبدەوە"), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // ---------------- category results ----------------
        if (activeCategory.isNotBlank()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SouqSectionBar(
                        title = activeCategory,
                        subtitle = uiText(language, "نتائج هذه الفئة", "Results in this category", "ئەنجامەکانی ئەم پۆلە"),
                        actionLabel = uiText(language, "بحث متقدم", "Advanced search", "گەڕانی پێشکەوتوو"),
                        onAction = { onNavigate(Screen.SEARCH) }
                    )
                    if (categoryLoading) {
                        HomeProductSkeletonRow()
                    } else if (categoryProducts.length() == 0) {
                        Text(
                            uiText(language, "لا توجد منتجات في هذه الفئة حالياً.", "No products in this category yet.", "هێشتا بەرهەم لەم پۆلەدا نییە."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        HomeProductRail(categoryProducts, language) { onNavigate(Screen.SEARCH) }
                    }
                }
            }
        }

        // ---------------- trending ----------------
        if (trending.length() > 0 || homeLoading) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SouqSectionBar(
                        title = uiText(language, "الأكثر مبيعاً", "Best sellers", "زۆرترین فرۆشتن"),
                        subtitle = uiText(language, "منتجات يشتريها الناس الآن", "What people are buying now", "ئەوەی خەڵک ئێستا دەیكڕن"),
                        actionLabel = uiText(language, "عرض الكل", "See all", "بینینی هەموو"),
                        onAction = { onNavigate(Screen.SEARCH) }
                    )
                    if (trending.length() == 0) HomeProductSkeletonRow() else HomeProductRail(trending, language) { onNavigate(Screen.SEARCH) }
                }
            }
        }

        // ---------------- picks for you: 2-column product grid (like the reference design) ----------------
        if (trending.length() > 0) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SouqSectionBar(
                        title = uiText(language, "مختارات لك", "Picked for you", "هەڵبژاردە بۆ تۆ"),
                        subtitle = uiText(language, "منتجات من كل المتاجر في شبكة واحدة", "Products from all stores in one grid", "بەرهەم لە هەموو فرۆشگاکان"),
                        actionLabel = uiText(language, "عرض الكل", "See all", "بینینی هەموو"),
                        onAction = { onNavigate(Screen.SEARCH) }
                    )
                    val gridItems = trending
                    (0 until minOf(6, gridItems.length())).chunked(2).forEach { rowIndexes ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            rowIndexes.forEach { index ->
                                val product = gridItems.optJSONObject(index) ?: JSONObject()
                                val title = product.optString("title").ifBlank { uiText(language, "منتج", "Product", "بەرهەم") }
                                val currency = product.optString("currency_code").ifBlank { "USD" }
                                SouqProductCard(
                                    title = title,
                                    storeName = product.optString("store_name"),
                                    priceText = homePriceText(product, currency),
                                    modifier = Modifier.weight(1f),
                                    imageUrl = homeProductImage(product),
                                    rating = product.optString("average_rating").takeIf { it.isNotBlank() && it != "null" && it != "0.0" },
                                    badge = product.optString("badge").takeIf { it.isNotBlank() && it != "null" },
                                    onClick = { onNavigate(Screen.SEARCH) }
                                )
                            }
                            if (rowIndexes.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // ---------------- fresh arrivals ----------------
        if (fresh.length() > 0) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SouqSectionBar(
                        title = uiText(language, "وصل حديثاً", "New arrivals", "نوێ گەیشتوو"),
                        subtitle = uiText(language, "أحدث ما أضافه التجّار", "The latest from sellers", "نوێترین شتی فرۆشیارەکان"),
                        actionLabel = uiText(language, "عرض الكل", "See all", "بینینی هەموو"),
                        onAction = { onNavigate(Screen.SEARCH) }
                    )
                    HomeProductRail(fresh, language) { onNavigate(Screen.SEARCH) }
                }
            }
        }

        // ---------------- reels ----------------
        if (reelItems.length() > 0) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SouqSectionBar(
                        title = uiText(language, "ريلز المتاجر", "Store reels", "ڕیلزی فرۆشگاکان"),
                        subtitle = uiText(language, "شاهد المنتجات بالفيديو", "See products in motion", "بەرهەمەکان بە ڤیدیۆ ببینە"),
                        actionLabel = uiText(language, "الكل", "All", "هەموو"),
                        onAction = { onNavigate(Screen.REELS) }
                    )
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(reelItems.length()) { index ->
                            val reel = reelItems.optJSONObject(index) ?: JSONObject()
                            val thumb = reel.optString("thumbnail_url").takeIf { it.startsWith("http") }
                            val caption = reel.optString("caption").ifBlank { uiText(language, "ريل", "Reel", "ڕیل") }
                            Box(
                                Modifier.width(126.dp).height(184.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(SouqPalette.PetrolDeep)
                                    .clickable { onNavigate(Screen.REELS) }
                            ) {
                                if (thumb != null) {
                                    AsyncImage(
                                        model = thumb,
                                        contentDescription = caption,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                }
                                Box(
                                    Modifier.fillMaxSize().background(
                                        Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)))
                                    )
                                )
                                Box(
                                    Modifier.align(Alignment.Center).size(40.dp)
                                        .background(Color.White.copy(alpha = 0.22f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) { Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(24.dp)) }
                                Text(
                                    caption,
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // ---------------- promo carousel ----------------
        item {
            val circle = androidx.compose.foundation.shape.CircleShape
            val promos = listOf(
                Pair(
                    Triple(
                        SouqIcons.Store,
                        if (isMerchant) uiText(language, "أدر متجرك باحتراف", "Run your store like a pro", "فرۆشگاکەت بە پیشەیی بەڕێوەببە")
                        else uiText(language, "افتح متجرك على GLOBAL SOUQ", "Open your store on GLOBAL SOUQ", "فرۆشگاکەت لە GLOBAL SOUQ بکەرەوە"),
                        uiText(language, "أدوات بيع وتحليلات في مكان واحد.", "Selling tools and analytics in one place.", "ئامرازی فرۆشتن و شیکاری لە یەک شوێن.")
                    ),
                    Screen.MERCHANT_STUDIO
                ),
                Pair(
                    Triple(
                        SouqIcons.Bag,
                        uiText(language, "آلاف المنتجات بين يديك", "Thousands of products at hand", "هەزاران بەرهەم لە دەستدا"),
                        uiText(language, "من متاجر موثوقة حول العالم.", "From verified stores worldwide.", "لە فرۆشگای متمانەپێکراو لە جیهاندا.")
                    ),
                    Screen.SEARCH
                ),
                Pair(
                    Triple(
                        SouqIcons.Reels,
                        uiText(language, "تسوّق بالفيديو", "Shop with video", "بازاڕکردن بە ڤیدیۆ"),
                        uiText(language, "شاهد الريلز واكتشف الجديد.", "Watch reels and find what's new.", "ڕیلز ببینە و نوێ بدۆزەوە.")
                    ),
                    Screen.REELS
                )
            )
            val promoPager = androidx.compose.foundation.pager.rememberPagerState(pageCount = { promos.size })
            LaunchedEffect(Unit) {
                while (true) {
                    delay(4200)
                    promoPager.animateScrollToPage((promoPager.currentPage + 1) % promos.size)
                }
            }
            Box {
                androidx.compose.foundation.pager.HorizontalPager(
                    state = promoPager,
                    modifier = Modifier.fillMaxWidth()
                ) { page ->
                    val (promo, target) = promos[page]
                    val (icon, title, sub) = promo
                    Box(
                        Modifier.fillMaxWidth().height(128.dp)
                            .clip(RoundedCornerShape(26.dp))
                            .background(SouqBrandGradient)
                            .clickable { onNavigate(target) }
                    ) {
                        Box(
                            Modifier.align(Alignment.TopEnd).offset(x = 30.dp, y = (-26).dp).size(110.dp)
                                .background(SouqPalette.Copper.copy(alpha = 0.22f), circle)
                        )
                        Box(
                            Modifier.align(Alignment.BottomStart).offset(x = (-22).dp, y = 22.dp).size(92.dp)
                                .background(Color.White.copy(alpha = 0.07f), circle)
                        )
                        Row(
                            Modifier.fillMaxSize().padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                Modifier.size(50.dp).background(Color.White.copy(alpha = 0.15f), RoundedCornerShape(16.dp)),
                                contentAlignment = Alignment.Center
                            ) { Icon(icon, null, tint = SouqPalette.Copper, modifier = Modifier.size(26.dp)) }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    title,
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    sub,
                                    color = Color.White.copy(alpha = 0.75f),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Box(
                                Modifier.clip(RoundedCornerShape(50)).background(SouqAccentGradient)
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    uiText(language, "اكتشف", "Explore", "دۆزینەوە"),
                                    color = Color(0xFF241A02),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                Row(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    repeat(promos.size) { i ->
                        Box(
                            Modifier.size(width = if (promoPager.currentPage == i) 18.dp else 6.dp, height = 6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (promoPager.currentPage == i) SouqPalette.Copper else Color.White.copy(alpha = 0.4f))
                        )
                    }
                }
            }
        }

        // ---------------- community ----------------
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SouqSectionBar(
                    title = uiText(language, "المجتمع", "Community", "کۆمەڵگا"),
                    subtitle = uiText(language, "منشورات التجّار والمشترين", "Posts from sellers and buyers", "بابەتی فرۆشیار و کڕیار"),
                    actionLabel = uiText(language, "استكشف", "Discover", "دۆزینەوە"),
                    onAction = { onNavigate(Screen.SOCIAL) }
                )
                SouqSegmented(
                    options = listOf(
                        uiText(language, "المتابَعون", "Following", "شوێنکەوتووان"),
                        uiText(language, "لك", "For you", "بۆ تۆ")
                    ),
                    selectedIndex = if (feedMode == "following") 0 else 1,
                    onSelect = { index ->
                        val key = if (index == 0) "following" else "trending"
                        if (feedMode != key) {
                            feedMode = key
                            loadFeed(key, false)
                        }
                    }
                )
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)), color = MaterialTheme.colorScheme.secondary)
            }
        }

        if (feedItems.length() == 0 && !loading && status.isNotBlank()) {
            item {
                SouqEmptyState(
                    Icons.Default.People,
                    uiText(language, "لا منشورات", "No posts", "بابەت نییە"),
                    status
                )
            }
        }

        items(feedItems.length()) { index ->
            val entry = feedItems.optJSONObject(index) ?: JSONObject()
            val postId = entry.optString("id")
            val isReel = entry.optString("content_type") == "reel"
            val author = entry.optString("display_name").ifBlank { entry.optString("username").ifBlank { entry.optString("store_name").ifBlank { "GLOBAL SOUQ" } } }
            val handle = entry.optString("username").ifBlank { entry.optString("store_name") }
            val liked = likedPosts[postId] == true
            val saved = savedPosts[postId] == true
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SouqAvatarInitial(author, 42.dp)
                        Column(Modifier.weight(1f)) {
                            Text(author, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text(
                                if (handle.isNotBlank()) "@$handle" else formatIso(entry.optString("created_at"), "yyyy-MM-dd"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isReel) Box(
                            Modifier.clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("Reels", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                    val text = entry.optString("body").ifBlank { entry.optString("caption") }
                    if (text.isNotBlank()) Text(text, style = MaterialTheme.typography.bodyMedium)
                    if (isReel) {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(SouqPalette.PetrolDeep)
                                .clickable { onNavigate(Screen.REELS) }.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(SouqIcons.Reels, null, tint = SouqPalette.Copper, modifier = Modifier.size(26.dp))
                            Text(
                                uiText(language, "شاهد الفيديو في الريلز", "Watch this video in Reels", "ڤیدیۆکە لە ڕیڵز ببینە"),
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else {
                        val postMedia = entry.optJSONArray("media") ?: JSONArray()
                        (0 until postMedia.length()).forEach { mediaIndex ->
                            val mediaId = postMedia.optString(mediaIndex)
                            if (mediaId.isNotBlank()) Box(Modifier.clip(RoundedCornerShape(18.dp))) { SocialMediaImage(mediaId) }
                        }
                    }
                    if (entry.optString("store_id").isNotBlank() && entry.optString("store_id") != "null") {
                        Row(
                            Modifier.clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                                .clickable { onNavigate(Screen.STORES) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(SouqIcons.Store, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(
                                uiText(language, "متجر مرتبط", "Linked store", "فرۆشگای پەیوەندیدار"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (!isReel && postId.isNotBlank()) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = {
                                val newState = !liked
                                likedPosts[postId] = newState
                                scope.launch { val r = withContext(Dispatchers.IO) { ApiClient.likeSocialPost(context, postId, newState) }; if (!r.ok) likedPosts[postId] = !newState }
                            }) {
                                Icon(
                                    if (liked) SouqIcons.HeartFilled else SouqIcons.Heart,
                                    uiText(language, "إعجاب", "Like", "پەسەند"),
                                    tint = if (liked) Color(0xFFE5484D) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text("${entry.optInt("like_count") + (if (liked) 1 else 0)}", style = MaterialTheme.typography.labelMedium)
                            Spacer(Modifier.width(8.dp))
                            IconButton(onClick = {
                                commentPostId = postId
                                comments = JSONArray()
                                scope.launch { val r = withContext(Dispatchers.IO) { ApiClient.socialPostComments(context, postId) }; if (r.ok) try { comments = JSONArray(r.body) } catch (_: Exception) { } }
                            }) {
                                Icon(SouqIcons.Chat, uiText(language, "تعليقات", "Comments", "لێدوان"), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("${entry.optInt("comment_count")}", style = MaterialTheme.typography.labelMedium)
                            Spacer(Modifier.weight(1f))
                            IconButton(onClick = {
                                val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "GLOBAL SOUQ: " + text.take(140))
                                try { context.startActivity(Intent.createChooser(intent, uiText(language, "مشاركة المنشور", "Share post", "بڵاوکردنەوە"))) } catch (_: Exception) { }
                                scope.launch { withContext(Dispatchers.IO) { ApiClient.shareSocialPost(context, postId) } }
                            }) {
                                Icon(SouqIcons.Share, uiText(language, "مشاركة", "Share", "بڵاوکردنەوە"), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = {
                                val newState = !saved
                                savedPosts[postId] = newState
                                scope.launch { val r = withContext(Dispatchers.IO) { ApiClient.saveSocialPost(context, postId, newState) }; if (!r.ok) savedPosts[postId] = !newState }
                            }) {
                                Icon(
                                    if (saved) SouqIcons.BookmarkFilled else SouqIcons.Bookmark,
                                    uiText(language, "حفظ", "Save", "پاشەکەوت"),
                                    tint = if (saved) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (commentPostId.isNotBlank()) AlertDialog(
        onDismissRequest = { commentPostId = ""; commentDraft = "" },
        shape = RoundedCornerShape(28.dp),
        title = { Text(uiText(language, "التعليقات", "Comments", "لێدوانەکان")) },
        text = {
            Column(Modifier.heightIn(max = 380.dp)) {
                LazyColumn(Modifier.weight(1f, false)) {
                    items(comments.length()) { i ->
                        val c = comments.optJSONObject(i) ?: JSONObject()
                        Column(Modifier.padding(vertical = 6.dp)) {
                            Text(c.optString("display_name").ifBlank { c.optString("username") }.ifBlank { "—" }, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                            Text(c.optString("body"))
                        }
                    }
                }
                if (comments.length() == 0) Text(
                    uiText(language, "كن أول من يعلّق", "Be the first to comment", "یەکەم کەس بە کە لێدوان بدات"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    commentDraft,
                    { commentDraft = it },
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    shape = RoundedCornerShape(16.dp),
                    label = { Text(uiText(language, "اكتب تعليقاً", "Write a comment", "لێدوانێک بنووسە")) }
                )
            }
        },
        confirmButton = {
            TextButton(enabled = commentDraft.isNotBlank(), onClick = {
                scope.launch {
                    val r = withContext(Dispatchers.IO) { ApiClient.commentSocialPost(context, commentPostId, commentDraft.trim()) }
                    if (r.ok) {
                        commentDraft = ""
                        val refreshed = withContext(Dispatchers.IO) { ApiClient.socialPostComments(context, commentPostId) }
                        if (refreshed.ok) try { comments = JSONArray(refreshed.body) } catch (_: Exception) { }
                    }
                }
            }) { Text(uiText(language, "نشر", "Post", "بڵاوکردنەوە")) }
        },
        dismissButton = { TextButton(onClick = { commentPostId = ""; commentDraft = "" }) { Text(uiText(language, "إغلاق", "Close", "داخستن")) } }
    )
}
