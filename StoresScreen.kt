package com.globalsouq.app

import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.net.Uri
import android.content.Intent
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.common.MediaItem
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.media3.ui.PlayerView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONArray
import org.json.JSONObject

@Composable
internal fun StoreDirectoryScreen(language: String, onNavigate: (Screen) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var stores by remember { mutableStateOf(JSONArray()) }
    var selectedStoreId by remember { mutableStateOf("") }
    var storeProfile by remember { mutableStateOf(JSONObject()) }
    var selectedProduct by remember { mutableStateOf(JSONObject()) }
    var productQty by remember { mutableIntStateOf(1) }
    var productQuery by remember { mutableStateOf("") }
    var productSort by remember { mutableStateOf("default") }
    LaunchedEffect(selectedProduct.optString("product_id")) { productQty = 1 }
    BackHandler(enabled = selectedStoreId.isNotBlank()) { if (selectedProduct.length() > 0) selectedProduct = JSONObject() else { selectedStoreId = ""; storeProfile = JSONObject(); selectedProduct = JSONObject() } }
    var storeReviewData by remember { mutableStateOf(JSONObject()) }
    var status by remember { mutableStateOf("") }
    var storesFoundStatus by remember { mutableStateOf("") } // explicit empty-result state (AUDIT_REPORT #15)
    var busy by remember { mutableStateOf(false) }
    var storeActionsExpanded by remember { mutableStateOf(false) }
    var storeReportOpen by remember { mutableStateOf(false) }
    var storeReportReason by remember { mutableStateOf("fraud") }
    var storeReportDescription by remember { mutableStateOf("") }
    LaunchedEffect(selectedStoreId) {
        if (selectedStoreId.isNotBlank()) {
            storeReviewData = JSONObject()
            try {
                val requestedStoreId = selectedStoreId
                val reviewResult = withContext(Dispatchers.IO) { ApiClient.storeReviews(context, requestedStoreId) }
                if (selectedStoreId == requestedStoreId && reviewResult.ok) {
                    try { storeReviewData = JSONObject(reviewResult.body) }
                    catch (_: Exception) { storeReviewData = JSONObject() }
                }
            } catch (_: Exception) { storeReviewData = JSONObject() }
        } else storeReviewData = JSONObject()
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SouqPageHeader("المتاجر المعتمدة", "اعثر على تجار موثوقين وتصفّح منتجاتهم", eyebrow = "STORES")
        // شريط الثقة: يشرح لماذا هذه المتاجر موثوقة
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(SouqBrandGradient).padding(horizontal = 16.dp, vertical = 13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                    Icon(SouqIcons.Store, null, Modifier.size(21.dp), tint = Color(0xFFA78BFA))
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("تجار موثوقون ومُتحقق منهم", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                    Text("كل متجر يُراجَع قبل الاعتماد، وتقييمات الشراء موثّقة", color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        val runSearch: (String) -> Unit = { term ->
            val trimmed = term.trim()
            if (!busy && trimmed.length >= 2) {
                scope.launch {
                    busy = true
                    selectedStoreId = ""
                    storeProfile = JSONObject()
                    selectedProduct = JSONObject()
                    stores = JSONArray()
                    status = "جارٍ البحث عن المتاجر..."
                    try {
                        val result = withContext(Dispatchers.IO) { ApiClient.smartSearch(context, trimmed, locale = language) }
                        if (result.ok) {
                            try {
                                stores = JSONObject(result.body).optJSONArray("stores") ?: JSONArray()
                                status = uiText(language, "تم العثور على ${stores.length()} متجراً", "Found ${stores.length()} stores", "${stores.length()} فرۆشگا دۆزرایەوە").also { storesFoundStatus = it }
                            } catch (_: Exception) {
                                stores = JSONArray()
                                status = "استجابة البحث غير صالحة؛ حاول مرة أخرى."
                            }
                        } else status = "تعذر البحث (${result.code}): ${result.errorText(language)}"
                    } catch (_: Exception) {
                        status = "تعذر الاتصال بالخادم أثناء البحث عن المتاجر."
                    } finally { busy = false }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                query, { query = it },
                Modifier.weight(1f),
                placeholder = { Text("ابحث عن متجر أو منتج") },
                shape = RoundedCornerShape(18.dp),
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { runSearch(query) }),
                leadingIcon = { Icon(SouqIcons.Search, null) },
                trailingIcon = { if (query.isNotBlank()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, "مسح البحث", Modifier.size(18.dp)) } }
            )
            Button(
                enabled = !busy && query.trim().length >= 2,
                onClick = { runSearch(query) },
                modifier = Modifier.height(56.dp),
                shape = RoundedCornerShape(18.dp)
            ) { Text("بحث", fontWeight = FontWeight.Bold) }
        }
        if (selectedStoreId.isBlank()) androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf("إلكترونيات", "أزياء", "عطور", "إكسسوارات", "منزل", "جمال")) { term ->
                SuggestionChip(onClick = { query = term; runSearch(term) }, label = { Text(term, fontWeight = FontWeight.SemiBold) }, shape = RoundedCornerShape(50))
            }
        }
        if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        if (busy && selectedStoreId.isBlank()) {
            // هياكل تحميل بدل شاشة فارغة أثناء البحث
            repeat(3) {
                Box(Modifier.fillMaxWidth().height(84.dp).clip(RoundedCornerShape(20.dp)).background(SouqPalette.LightStone.copy(alpha = 0.55f))) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(SouqPalette.Muted.copy(alpha = 0.25f)))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.size(width = 150.dp, height = 14.dp).clip(RoundedCornerShape(7.dp)).background(SouqPalette.Muted.copy(alpha = 0.25f)))
                            Box(Modifier.size(width = 220.dp, height = 10.dp).clip(RoundedCornerShape(5.dp)).background(SouqPalette.Muted.copy(alpha = 0.18f)))
                        }
                    }
                }
            }
        }
        if (!busy && selectedStoreId.isBlank() && stores.length() == 0 && status.isNotBlank() && status == storesFoundStatus) {
            // حالة فارغة أنيقة عند عدم وجود نتائج
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)).padding(vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(64.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                    Icon(SouqIcons.Search, null, Modifier.size(30.dp), tint = MaterialTheme.colorScheme.primary)
                }
                Text("لا توجد متاجر مطابقة", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Text("جرّب كلمة أقصر أو تصفّح الاقتراحات بالأعلى", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (selectedStoreId.isBlank()) {
            (0 until stores.length()).forEach { idx ->
                val store = stores.optJSONObject(idx) ?: JSONObject()
                Card(Modifier.fillMaxWidth().clickable {
                    val storeId = store.optString("store_id").takeIf { it.isNotBlank() && it != "null" }
                    if (storeId == null) {
                        status = "تعذر فتح المتجر لأن معرّف المتجر غير موجود في نتيجة البحث."
                    } else {
                        selectedStoreId = storeId
                        scope.launch {
                            busy = true
                            try {
                                val r = withContext(Dispatchers.IO) { ApiClient.publicStore(context, storeId) }
                                if (r.ok) {
                                    try { storeProfile = JSONObject(r.body) }
                                    catch (_: Exception) { selectedStoreId = ""; status = "بيانات المتجر غير صالحة؛ أعد المحاولة." }
                                } else {
                                    selectedStoreId = ""
                                    status = "تعذر فتح المتجر (${r.code}): ${r.errorText(language)}"
                                }
                            } catch (_: Exception) {
                                selectedStoreId = ""
                                status = "تعذر الاتصال بالخادم أثناء فتح المتجر."
                            } finally { busy = false }
                        }
                    }
                }, shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box {
                            SouqAvatarInitial(store.optString("name"), 54.dp)
                            if (store.optString("verification_status") == "verified") {
                                Box(Modifier.align(Alignment.BottomEnd).size(18.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Check, null, Modifier.size(11.dp), tint = Color.White)
                                }
                            }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(store.optString("name"), fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                                if (store.optString("verification_status") == "verified") {
                                    Box(Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)).padding(horizontal = 8.dp, vertical = 2.dp)) {
                                        Text("موثّق", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            Text(store.optString("description"), maxLines = 2, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(SouqIcons.Bag, null, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary)
                                Text("${store.optInt("product_count")} ${uiText(language, "منتج", "products", "کاڵا")}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
                    }
                }
            }
        } else {
            TextButton(onClick = { selectedStoreId = ""; storeProfile = JSONObject(); selectedProduct = JSONObject() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(uiText(language, "العودة إلى المتاجر", "Back to stores", "گەڕانەوە بۆ فرۆشگاکان")) }
            Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
                Text(storeProfile.optString("name"), modifier=Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Box {
                    IconButton(onClick={storeActionsExpanded=true}) { Icon(Icons.Default.MoreVert,contentDescription="خيارات المتجر") }
                    DropdownMenu(expanded=storeActionsExpanded,onDismissRequest={storeActionsExpanded=false}) {
                        DropdownMenuItem(text={Text("إبلاغ عن المتجر")},leadingIcon={Icon(Icons.Default.Flag,null)},onClick={storeActionsExpanded=false;storeReportReason="fraud";storeReportDescription="";storeReportOpen=true})
                        DropdownMenuItem(text={Text("نسخ اسم المتجر")},leadingIcon={Icon(Icons.Default.ContentCopy,null)},onClick={storeActionsExpanded=false;val clipboard=context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager;clipboard.setPrimaryClip(android.content.ClipData.newPlainText("store",storeProfile.optString("name")));status="تم نسخ اسم المتجر."})
                    }
                }
            }
            val cover = storeProfile.optString("cover_url")
            if (cover.startsWith("https://")) AsyncImage(model = ApiClient.resolveReelMediaUrl(context, cover), contentDescription = "غلاف المتجر", modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp).clip(RoundedCornerShape(22.dp)), contentScale = ContentScale.Crop)
            val logo = storeProfile.optString("logo_url")
            if (logo.startsWith("https://")) AsyncImage(model = ApiClient.resolveReelMediaUrl(context, logo), contentDescription = "شعار المتجر", modifier = Modifier.size(88.dp).clip(RoundedCornerShape(24.dp)), contentScale = ContentScale.Crop)
            Text(storeProfile.optString("description"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val verified = storeProfile.optString("verification_status") == "verified"
                val merchantBadge = storeProfile.optBoolean("merchant_badge")
                Box(Modifier.clip(RoundedCornerShape(50)).background(if (merchantBadge) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 12.dp, vertical = 5.dp)) { Text(if (merchantBadge) "✓ تاجر معتمد" else "متجر", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold) }
                Box(Modifier.clip(RoundedCornerShape(50)).background(if (verified) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer).padding(horizontal = 12.dp, vertical = 5.dp)) { Text(if (verified) "موثّق" else "غير موثّق", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold) }
            }
            val reviewSummary=storeReviewData.optJSONObject("summary")?:JSONObject()
            if(reviewSummary.optInt("review_count")>0) {
                Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(22.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.secondaryContainer)) {
                    Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                        Text("⭐ ${reviewSummary.optString("overall")} / 5 • ${reviewSummary.optInt("review_count")} ${uiText(language, "تقييم", "reviews", "هەڵسەنگاندن")}",fontWeight=FontWeight.Bold)
                        Text("${reviewSummary.optInt("verified_count")} ${uiText(language, "عملية شراء موثقة", "verified purchases", "کڕینی پشتڕاستکراو")}",style=MaterialTheme.typography.labelSmall)
                        Text("${uiText(language, "جودة المنتج", "Product quality", "جۆری کاڵا")} ${reviewSummary.optString("product_quality")} • ${uiText(language, "مطابقة الوصف", "Description match", "گونجانی وەسف")} ${reviewSummary.optString("description_match")}",style=MaterialTheme.typography.bodySmall)
                        Text("${uiText(language, "سرعة التوصيل", "Delivery speed", "خێرایی گەیاندن")} ${reviewSummary.optString("delivery_speed")} • ${uiText(language, "التعامل", "Communication", "پەیوەندی")} ${reviewSummary.optString("communication")} • ${uiText(language, "ما بعد البيع", "After sales", "دوای فرۆشتن")} ${reviewSummary.optString("after_sales")}",style=MaterialTheme.typography.bodySmall)
                    }
                }
                val recentReviews=storeReviewData.optJSONArray("reviews")?:JSONArray()
                (0 until minOf(recentReviews.length(),3)).forEach { reviewIndex -> val review=recentReviews.optJSONObject(reviewIndex)?:JSONObject(); Text("✓ ${uiText(language, "شراء موثق", "Verified purchase", "کڕینی پشتڕاستکراو")} • ${uiText(language, "الجودة", "Quality", "جۆری")}: ${review.optInt("product_quality")}/5 • ${uiText(language, "التوصيل", "Delivery", "گەیاندن")}: ${review.optInt("delivery_speed")}/5",style=MaterialTheme.typography.labelSmall); if(review.optString("body").isNotBlank()&&review.optString("body")!="null") Text(review.optString("body"),style=MaterialTheme.typography.bodySmall) }
            } else Text("لا توجد تقييمات موثقة لهذا المتجر بعد.",style=MaterialTheme.typography.bodySmall)

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(storeProfile.optLong("follower_count").toString() to uiText(language, "متابع", "Followers", "شوێنکەوتوو"), storeProfile.optInt("product_count").toString() to uiText(language, "منتج", "Products", "بەرهەم")).forEach { (value, label) ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (storeProfile.optString("contact_phone").isNotBlank() && storeProfile.optString("contact_phone") != "null") Text("${uiText(language, "التواصل", "Contact", "پەیوەندی")}: ${storeProfile.optString("contact_phone")}")
            if (storeProfile.optString("address").isNotBlank() && storeProfile.optString("address") != "null") Text("${uiText(language, "العنوان", "Address", "ناونیشان")}: ${storeProfile.optString("address")}")
            Button(enabled = !busy && selectedStoreId.isNotBlank(), onClick = { scope.launch {
                busy = true
                try {
                    val r = withContext(Dispatchers.IO) { ApiClient.startConversation(context, selectedStoreId, "استفسار عن المتجر") }
                    if (r.ok) onNavigate(Screen.CHATS) else status = "تعذر بدء محادثة مع المتجر (${r.code}): ${r.errorText(language)}"
                } catch (_: Exception) { status = "تعذر الاتصال بالخادم لبدء المحادثة." }
                finally { busy = false }
            } }, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp)) { Icon(SouqIcons.Chat, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text(if (busy) "جارٍ التنفيذ..." else uiText(language, "مراسلة المتجر", "Message store", "نامە بنێرە بۆ فرۆشگا"), fontWeight = FontWeight.Bold) }
            val hours = storeProfile.optJSONObject("opening_hours") ?: JSONObject()
            if (hours.length() > 0) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(uiText(language, "أوقات العمل", "Opening hours", "کاتی کار"), fontWeight = FontWeight.Bold)
                hours.keys().forEach { key -> Text("$key: ${hours.optString(key)}", style = MaterialTheme.typography.bodySmall) }
            }
            val links = storeProfile.optJSONObject("social_links") ?: JSONObject()
            (listOf("instagram", "tiktok", "facebook", "youtube", "website")).forEach { key -> val link = links.optString(key); if (link.startsWith("https://")) Text(key.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) } catch (_: Exception) { } }) }
            val promotions = storeProfile.optJSONArray("active_promotions") ?: JSONArray()
            if (promotions.length() > 0) {
                Text("العروض الحالية", fontWeight = FontWeight.Bold)
                (0 until promotions.length()).forEach { idx -> val item = promotions.optJSONObject(idx) ?: JSONObject(); Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) { Text(item.optString("title"), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onTertiaryContainer); Text(item.optString("description"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer); Text(item.optString("promotion_type"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.7f)) } } }
            }
            val coupons = storeProfile.optJSONArray("active_coupons") ?: JSONArray()
            if (coupons.length() > 0) {
                Text("كوبونات الخصم", fontWeight = FontWeight.Bold)
                (0 until coupons.length()).forEach { idx -> val item = coupons.optJSONObject(idx) ?: JSONObject(); Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.secondaryContainer).padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Text(item.optString("code"), fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.secondary); Text("${item.optString("title")} — ${item.optLong("discount_value")} ${item.optString("discount_type")}", style = MaterialTheme.typography.bodySmall) } }
            }
            SouqSectionHeader(uiText(language, "منتجات المتجر", "Store products", "بەرهەمەکانی فرۆشگا"), uiText(language, "اضغط على المنتج لعرض التفاصيل", "Tap a product to see details", "کرتە بکە لەسەر بەرهەم بۆ وردەکاری"))
            val products = storeProfile.optJSONArray("products") ?: JSONArray()
            if (products.length() > 3) {
                OutlinedTextField(productQuery, { productQuery = it }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(16.dp), leadingIcon = { Icon(SouqIcons.Search, null) }, label = { Text(uiText(language, "ابحث داخل المتجر", "Search in this store", "لەناو فرۆشگا بگەڕێ")) })
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("default" to uiText(language, "الافتراضي", "Default", "بنەڕەتی"), "low" to uiText(language, "الأرخص", "Lowest price", "هەرزانترین"), "high" to uiText(language, "الأغلى", "Highest price", "گرانترین"))) { (key, label) ->
                        FilterChip(selected = productSort == key, onClick = { productSort = key }, label = { Text(label) })
                    }
                }
            }
            val shownProducts = (0 until products.length()).map { products.optJSONObject(it) ?: JSONObject() }
                .filter { productQuery.isBlank() || it.optString("title").contains(productQuery, ignoreCase = true) }
                .let { list -> when (productSort) { "low" -> list.sortedBy { it.optLong("price_minor") }; "high" -> list.sortedByDescending { it.optLong("price_minor") }; else -> list } }
            if (shownProducts.isEmpty() && products.length() > 0) Text(uiText(language, "لا نتائج مطابقة لبحثك", "No matching products", "هیچ ئەنجامێک نییە"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            shownProducts.forEachIndexed { idx, product ->
                Card(Modifier.fillMaxWidth().clickable(enabled = !busy) {
                    val productId = product.optString("product_id").takeIf { it.isNotBlank() && it != "null" }
                    if (productId == null) status = "تعذر فتح المنتج: معرّف المنتج غير موجود."
                    else scope.launch {
                        busy = true
                        status = "جارٍ تحميل المنتج..."
                        try {
                            val r = withContext(Dispatchers.IO) { ApiClient.publicProduct(context, productId) }
                            if (r.ok) {
                                try { selectedProduct = JSONObject(r.body); status = "" }
                                catch (_: Exception) { selectedProduct = JSONObject(); status = "بيانات المنتج غير صالحة؛ حاول مرة أخرى." }
                            } else status = "تعذر فتح المنتج (${r.code}): ${r.errorText(language)}"
                        } catch (_: Exception) { status = "تعذر الاتصال بالخادم أثناء فتح المنتج." }
                        finally { busy = false }
                    }
                }, shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(2.dp)) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(product.optString("title"), fontWeight = FontWeight.SemiBold, maxLines = 2)
                            Text("${uiText(language, "المتوفر", "In stock", "بەردەست")}: ${product.optLong("quantity_available")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("${formatMinor(product.optLong("price_minor"))} ${product.optString("currency_code")}", fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            if (selectedProduct.length() > 0) {
                HorizontalDivider()
                Text(selectedProduct.optString("title"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(selectedProduct.optString("description"))
                val media = selectedProduct.optJSONArray("media") ?: JSONArray()
                (0 until media.length()).forEach { idx -> val m = media.optJSONObject(idx) ?: JSONObject(); val url = m.optString("url"); if (m.optString("media_type") == "image" && url.startsWith("https://")) AsyncImage(model = ApiClient.resolveReelMediaUrl(context, m.optString("thumbnail_url").takeIf { it.startsWith("https://") } ?: url), contentDescription = m.optString("alt_text"), modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp).clip(RoundedCornerShape(20.dp)), contentScale = ContentScale.Fit) else if (url.startsWith("https://")) ProductVideoPreview(url) }
                val price = selectedProduct.optJSONObject("price") ?: JSONObject()
                Text("${formatMinor(price.optLong("amount_minor"))} ${price.optString("currency_code")}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                val maxQty = selectedProduct.optLong("quantity_available", 10L).let { if (it <= 0L) 10L else minOf(it, 10L) }.toInt().coerceAtLeast(1)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(uiText(language, "الكمية", "Quantity", "ژمارە"), fontWeight = FontWeight.SemiBold)
                    Row(Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(enabled = productQty > 1, onClick = { productQty-- }) { Text("−", style = MaterialTheme.typography.titleLarge) }
                        Text("$productQty", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                        IconButton(enabled = productQty < maxQty, onClick = { productQty++ }) { Text("+", style = MaterialTheme.typography.titleLarge) }
                    }
                }
                Button(enabled = !busy && price.optString("currency_code").length == 3, onClick = { scope.launch { busy = true; val r = withContext(Dispatchers.IO) { ApiClient.addToCart(context, selectedProduct.optString("product_id"), price.optString("currency_code"), productQty) }; busy = false; if (r.ok) onNavigate(Screen.CART) else status = "تعذر إضافة المنتج للسلة: ${r.errorText(language)}" } }, modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(18.dp)) { Icon(SouqIcons.Bag, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text(uiText(language, "أضف إلى السلة", "Add to cart", "زیادکردن بۆ سەبەتە") + " • ${formatMinor(price.optLong("amount_minor") * productQty)} ${price.optString("currency_code")}", fontWeight = FontWeight.Bold) }
            }
        }
        if (storeReportOpen) AlertDialog(
            onDismissRequest={storeReportOpen=false},
            title={Text("الإبلاغ عن المتجر")},
            text={Column(Modifier.heightIn(max=420.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text(uiText(language, "اختر سبب البلاغ. تتم مراجعة البلاغ من فريق GLOBAL SOUQ.", "Choose a report reason. GLOBAL SOUQ's team reviews every report.", "هۆکاری ڕاپۆرت هەڵبژێرە. تیمی GLOBAL SOUQ ڕاپۆرتەکە دەپشکنێت."))
                val reasons=listOf("fraud" to "احتيال أو محاولة سرقة", "fake_account" to "متجر وهمي أو هوية مزيفة", "counterfeit" to "بيع منتجات مقلدة", "prohibited_goods" to "عرض منتجات ممنوعة", "misleading_info" to "معلومات أو أسعار مضللة", "harassment" to "إساءة أو سلوك غير مهني", "unsafe_content" to "محتوى أو منتجات غير آمنة", "policy_violation" to "مخالفة سياسات المنصة", "other" to "سبب آخر")
                reasons.forEach { (code,label) -> Row(Modifier.fillMaxWidth().clickable { storeReportReason=code },verticalAlignment=Alignment.CenterVertically) { RadioButton(selected=storeReportReason==code,onClick={storeReportReason=code});Text(label) } }
                OutlinedTextField(value=storeReportDescription,onValueChange={storeReportDescription=it.take(1000)},modifier=Modifier.fillMaxWidth(),label={Text("تفاصيل إضافية (اختياري)")},minLines=2)
            }},
            confirmButton={TextButton(enabled=!busy,onClick={scope.launch { busy=true; val r=withContext(Dispatchers.IO){ApiClient.reportTarget(context,"store",selectedStoreId,storeReportReason,storeReportDescription)};busy=false;storeReportOpen=false;status=if(r.ok) "تم إرسال بلاغ المتجر إلى فريق المراجعة." else "تعذر إرسال البلاغ: ${r.errorText(language)}" }}){Text("إرسال البلاغ")}},
            dismissButton={TextButton(onClick={storeReportOpen=false}){Text("إلغاء")}}
        )
    }
}

@Composable
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class) // ExoPlayer media-source setup is media3 @UnstableApi
internal fun ProductVideoPreview(url: String) {
    val context = LocalContext.current
    val resolved = remember(url) { ApiClient.resolveReelMediaUrl(context, url) }
    val player = remember(resolved) {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultHttpDataSource.Factory().setDefaultRequestProperties(ApiClient.reelMediaHeaders(context, resolved))))
            .build().apply { setMediaItem(MediaItem.fromUri(resolved)); playWhenReady = false; prepare() }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    AndroidView(factory = { PlayerView(it).apply { this.player = player; useController = true; resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT } }, update = { it.player = player }, modifier = Modifier.fillMaxWidth().height(240.dp))
}
