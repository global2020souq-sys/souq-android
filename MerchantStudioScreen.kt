package com.globalsouq.app

import java.time.LocalDate
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal suspend fun runMerchantRequest(block: () -> ApiClient.ApiResult): ApiClient.ApiResult = withContext(Dispatchers.IO) {
    try { block() }
    catch (cancelled: CancellationException) { throw cancelled }
    catch (error: Exception) { ApiClient.ApiResult(false, 0, error.message ?: "تعذر تنفيذ طلب التاجر") }
}

internal enum class MerchantStudioSection(val title: String) { OVERVIEW("نظرة عامة"), PROFILE("الملف التجاري"), CATALOG("المنتجات والمخزون"), MARKETING("التسويق والعملاء"), OPERATIONS("العمليات") }

@Composable
internal fun MerchantStudioScreen(language: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val english = language == "en"
    var activeStudioSection by remember { mutableStateOf(MerchantStudioSection.OVERVIEW) }
    var activeMarketingTab by remember { mutableStateOf("coupons") }
    var stores by remember { mutableStateOf(JSONArray()) }
    var storeId by remember { mutableStateOf("") }
    var storeProfile by remember { mutableStateOf(JSONObject()) }
    var dashboard by remember { mutableStateOf(JSONObject()) }
    var dashboardLoading by remember { mutableStateOf(false) }
    var dashboardError by remember { mutableStateOf("") }
    var storeRefreshJob by remember { mutableStateOf<Job?>(null) }
    var storeLoadGeneration by remember { mutableStateOf(0) }
    var loadedStoreId by remember { mutableStateOf("") }
    var analyticsPeriodDays by remember { mutableIntStateOf(30) }
    var coupons by remember { mutableStateOf(JSONArray()) }
    var promotions by remember { mutableStateOf(JSONArray()) }
    var quickReplies by remember { mutableStateOf(JSONArray()) }
    var customerTags by remember { mutableStateOf(JSONArray()) }
    var merchantProducts by remember { mutableStateOf(JSONArray()) }
    var merchantProductTotalCount by remember { mutableIntStateOf(0) }
    var merchantPermissions by remember { mutableStateOf(JSONObject()) }
    var merchantProductsLoadingMore by remember { mutableStateOf(false) }
    var selectedProductId by remember { mutableStateOf("") }
    var selectedProductAttributes by remember { mutableStateOf(JSONObject()) }
    var archiveTargetProductId by remember { mutableStateOf("") }
    var archiveTargetProductTitle by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var storeName by remember { mutableStateOf("") }
    var storeDescription by remember { mutableStateOf("") }
    var storeAddress by remember { mutableStateOf("") }
    var latitudeText by remember { mutableStateOf("") }
    var longitudeText by remember { mutableStateOf("") }
    var openingHoursText by remember { mutableStateOf("{}") }
    var categoriesText by remember { mutableStateOf("") }
    var instagram by remember { mutableStateOf("") }
    var website by remember { mutableStateOf("") }
    var tiktok by remember { mutableStateOf("") }
    var facebook by remember { mutableStateOf("") }
    var couponCode by remember { mutableStateOf("") }
    var couponTitle by remember { mutableStateOf("") }
    var couponValue by remember { mutableStateOf("10") }
    var couponUsageLimit by remember { mutableStateOf("") }
    var couponStartDate by remember { mutableStateOf(java.time.LocalDate.now().toString()) }
    var couponEndDate by remember { mutableStateOf(java.time.LocalDate.now().plusDays(30).toString()) }
    var couponType by remember { mutableStateOf("percent") }
    var promotionTitle by remember { mutableStateOf("") }
    var promotionDescription by remember { mutableStateOf("") }
    var promotionStartDate by remember { mutableStateOf(java.time.LocalDate.now().toString()) }
    var promotionEndDate by remember { mutableStateOf(java.time.LocalDate.now().plusDays(14).toString()) }
    var promotionType by remember { mutableStateOf("limited_offer") }
    var productSku by remember { mutableStateOf("") }
    var productTitle by remember { mutableStateOf("") }
    var productDescription by remember { mutableStateOf("") }
    var productPrice by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf("EUR") }
    var productType by remember { mutableStateOf("physical") }
    var catalogSections by remember { mutableStateOf(JSONArray()) }
    var selectedCategoryId by remember { mutableStateOf("") }
    var selectedCategoryName by remember { mutableStateOf("اختر قسم المنتج") }
    var newProductId by remember { mutableStateOf("") }
    var newProductStatus by remember { mutableStateOf("active") }
    var stockDelta by remember { mutableStateOf("1") }
    var stockOperationKey by remember { mutableStateOf("") }
    var quickTitle by remember { mutableStateOf("") }
    var quickBody by remember { mutableStateOf("") }
    var customerId by remember { mutableStateOf("") }
    var customerTag by remember { mutableStateOf("") }
    var customerTagNote by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun refreshStore(id: String, periodDays: Int = analyticsPeriodDays) {
        storeRefreshJob?.cancel()
        storeLoadGeneration += 1
        val generation = storeLoadGeneration
        storeRefreshJob = scope.launch {
            // Clear data from the previously selected store before showing the new store.
            // This prevents a brief cross-store display while the parallel requests are in flight.
            if (loadedStoreId != id) {
                loadedStoreId = id
                storeProfile = JSONObject()
                dashboard = JSONObject()
                coupons = JSONArray()
                promotions = JSONArray()
                quickReplies = JSONArray()
                customerTags = JSONArray()
                merchantProducts = JSONArray()
                merchantProductTotalCount = 0
                merchantPermissions = JSONObject()
                merchantProductsLoadingMore = false
                selectedProductId = ""
                selectedProductAttributes = JSONObject()
                newProductId = ""
                productSku = ""; productTitle = ""; productDescription = ""; productPrice = ""
                dashboardError = ""
            }
            dashboardLoading = true
            // Do not display figures from the previous date window as if they belonged to this refresh.
            dashboard = JSONObject()
            dashboardError = ""
            status = ""
            try {
            // Fetch independent merchant resources concurrently to reduce dashboard wait time.
            val results = coroutineScope {
                val profile = async(Dispatchers.IO) { ApiClient.publicStore(context, id) }
                val periodEnd = java.time.Instant.now()
                val periodStart = periodEnd.minus(java.time.Duration.ofDays(periodDays.toLong()))
                val analytics = async(Dispatchers.IO) {
                    ApiClient.merchantDashboard(context, id, periodStart.toString(), periodEnd.toString())
                }
                val couponList = async(Dispatchers.IO) { ApiClient.merchantCoupons(context, id) }
                val promotionList = async(Dispatchers.IO) { ApiClient.merchantPromotions(context, id) }
                val replies = async(Dispatchers.IO) { ApiClient.merchantQuickReplies(context, id) }
                val tags = async(Dispatchers.IO) { ApiClient.merchantCustomerTags(context, id) }
                val products = async(Dispatchers.IO) { ApiClient.merchantProducts(context, id, 50, 0) }
                listOf(profile.await(), analytics.await(), couponList.await(), promotionList.await(), replies.await(), tags.await(), products.await())
            }
            // Ignore late responses from a previously selected store.
            if (storeId != id || storeLoadGeneration != generation) return@launch
            val profileResult = results[0]
            if (profileResult.ok) try {
                storeProfile = JSONObject(profileResult.body)
                phone = storeProfile.optString("contact_phone").takeUnless { it == "null" } ?: ""
                storeName = storeProfile.optString("name")
                storeDescription = storeProfile.optString("description")
                storeAddress = storeProfile.optString("address").takeUnless { it == "null" } ?: ""
                latitudeText = if (storeProfile.isNull("latitude")) "" else storeProfile.optString("latitude")
                longitudeText = if (storeProfile.isNull("longitude")) "" else storeProfile.optString("longitude")
                openingHoursText = (storeProfile.optJSONObject("opening_hours") ?: JSONObject()).toString()
                val cats = storeProfile.optJSONArray("categories") ?: JSONArray()
                categoriesText = (0 until cats.length()).map { cats.optString(it) }.joinToString(", ")
                val links = storeProfile.optJSONObject("social_links") ?: JSONObject()
                instagram = links.optString("instagram").takeUnless { it == "null" } ?: ""
                website = links.optString("website").takeUnless { it == "null" } ?: ""
                tiktok = links.optString("tiktok").takeUnless { it == "null" } ?: ""
                facebook = links.optString("facebook").takeUnless { it == "null" } ?: ""
            } catch (_: Exception) { status = "تعذر قراءة بيانات المتجر" }
            else status = "تعذر تحميل بيانات المتجر (${profileResult.status})"
            val analytics = results[1]
            if (analytics.ok) try { dashboard = JSONObject(analytics.body); dashboardError = "" }
            catch (_: Exception) { dashboard = JSONObject(); dashboardError = "استجابة الإحصائيات غير صالحة." }
            else { dashboard = JSONObject(); dashboardError = "تعذر تحميل الإحصائيات (${analytics.status}). اسحب للتحديث أو أعد المحاولة." }
            coupons = if (results[2].ok) try { JSONArray(results[2].body) } catch (_: Exception) { status = "تعذر قراءة قائمة الكوبونات"; JSONArray() } else JSONArray()
            promotions = if (results[3].ok) try { JSONArray(results[3].body) } catch (_: Exception) { status = "تعذر قراءة قائمة العروض"; JSONArray() } else JSONArray()
            quickReplies = if (results[4].ok) try { JSONArray(results[4].body) } catch (_: Exception) { status = "تعذر قراءة الردود السريعة"; JSONArray() } else JSONArray()
            customerTags = if (results[5].ok) try { JSONArray(results[5].body) } catch (_: Exception) { status = "تعذر قراءة تصنيفات العملاء"; JSONArray() } else JSONArray()
            merchantProducts = if (results[6].ok) try { JSONObject(results[6].body).let { merchantProductTotalCount = it.optInt("total_count").coerceAtLeast(0); merchantPermissions = it.optJSONObject("permissions") ?: JSONObject(); it.optJSONArray("items") ?: JSONArray() } } catch (_: Exception) { merchantProductTotalCount = 0; merchantPermissions = JSONObject(); status = "تعذر قراءة كتالوج المنتجات"; JSONArray() } else { merchantProductTotalCount = 0; merchantPermissions = JSONObject(); status = "تعذر تحميل كتالوج المنتجات (${results[6].status})"; JSONArray() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (storeId == id && storeLoadGeneration == generation) {
                    dashboardError = "حدث خطأ أثناء تحميل بيانات المتجر. تحقق من الاتصال ثم أعد المحاولة."
                    status = "تعذر تحديث لوحة التاجر."
                }
            } finally {
                if (storeId == id && storeLoadGeneration == generation) dashboardLoading = false
            }
        }
    }
    LaunchedEffect(Unit) {
        val permissionResult = withContext(Dispatchers.IO) { ApiClient.publishingPermissions(context) }
        if (permissionResult.ok) try { catalogSections = JSONObject(permissionResult.body).optJSONArray("catalog_sections") ?: JSONArray() } catch (_: Exception) { }
        val result = withContext(Dispatchers.IO) { ApiClient.myStores(context) }
        if (result.ok) {
            try {
                stores = JSONArray(result.body)
                val first = (0 until stores.length()).mapNotNull { stores.optJSONObject(it) }.firstOrNull { it.optString("approval_status") == "approved" }
                if (first != null) { storeId = first.optString("store_id"); refreshStore(storeId) }
                else status = "لا يوجد متجر معتمد مرتبط بحسابك حالياً."
            } catch (_: Exception) { status = "استجابة المتاجر غير صالحة" }
        } else status = "تعذر تحميل المتاجر: ${result.errorText(language)}"
    }
    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && storeId.isNotBlank()) scope.launch { busy = true; val r = runMerchantRequest { ApiClient.uploadStoreProfileImage(context, storeId, uri, false) }; busy = false; status = if (r.ok) "تم تحديث شعار المتجر" else "فشل رفع الشعار: ${r.errorText(language)}"; if (r.ok) refreshStore(storeId) }
    }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && storeId.isNotBlank()) scope.launch { busy = true; val r = runMerchantRequest { ApiClient.uploadStoreProfileImage(context, storeId, uri, true) }; busy = false; status = if (r.ok) "تم تحديث غلاف المتجر" else "فشل رفع الغلاف: ${r.errorText(language)}"; if (r.ok) refreshStore(storeId) }
    }
    val productMediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && selectedProductId.isNotBlank()) scope.launch {
            val mime = context.contentResolver.getType(uri).orEmpty()
            if (mime.isNotBlank() && !mime.startsWith("image/") && !mime.startsWith("video/")) { status = "اختر صورة أو فيديو فقط."; return@launch }
            busy = true
            val r = runMerchantRequest { ApiClient.uploadProductMedia(context, selectedProductId, uri) }
            busy = false
            status = if (r.ok) "تمت إضافة وسائط المنتج" else "فشل رفع وسائط المنتج: ${r.errorText(language)}"
            if (r.ok) refreshStore(storeId)
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SouqPageHeader(
            title = if (english) "Merchant Studio" else "مساحة إدارة التاجر",
            subtitle = if (english) "Manage your store, products, customers and operations in one place." else "كل أدوات متجرك في مساحة منظمة وواضحة، من المنتجات إلى العملاء والطلبات.",
            eyebrow = "GLOBAL SOUQ • MERCHANT"
        )
        ScrollableTabRow(selectedTabIndex = MerchantStudioSection.values().indexOf(activeStudioSection), edgePadding = 0.dp, containerColor = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.primary) {
            MerchantStudioSection.values().forEach { section -> Tab(selected = activeStudioSection == section, onClick = { activeStudioSection = section }, text = { Text(section.title, maxLines = 1) }) }
        }
        if (activeStudioSection == MerchantStudioSection.OPERATIONS) {
            MerchantOperationsPanel(storeId = storeId, stores = stores, onStoresChanged = {
                scope.launch {
                    val latest = withContext(Dispatchers.IO) { ApiClient.myStores(context) }
                    if (latest.ok) try {
                        stores = JSONArray(latest.body)
                        if (storeId.isBlank()) {
                            val approved = (0 until stores.length()).mapNotNull { stores.optJSONObject(it) }.firstOrNull { it.optString("approval_status") == "approved" }
                            if (approved != null) { storeId = approved.optString("store_id"); refreshStore(storeId) }
                        }
                    } catch (_: Exception) { status = "تعذر تحديث قائمة المتاجر" }
                }
            })
            if (status.isNotBlank()) Text(status, color = MaterialTheme.colorScheme.primary)
            return@Column
        }
        if (stores.length() > 1) {
            var expanded by remember { mutableStateOf(false) }
            Box {
                OutlinedButton(onClick = { expanded = true }) { Text(stores.optJSONObject((0 until stores.length()).firstOrNull { stores.optJSONObject(it)?.optString("store_id") == storeId } ?: 0)?.optString("name") ?: "اختر متجراً") }
                DropdownMenu(expanded, onDismissRequest = { expanded = false }) { (0 until stores.length()).forEach { idx -> val store = stores.optJSONObject(idx) ?: JSONObject(); if (store.optString("approval_status") == "approved") DropdownMenuItem(text = { Text(store.optString("name")) }, onClick = { storeId = store.optString("store_id"); expanded = false; scope.launch { refreshStore(storeId) } }) } }
            }
        }
        if (storeId.isBlank()) {
            SouqInfoCard {
                Text("لا يوجد متجر معتمد محدد", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("افتح تبويب العمليات لتقديم طلب حساب تجاري أو إنشاء متجر جديد بعد اعتماد الحساب.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(onClick = { activeStudioSection = MerchantStudioSection.OPERATIONS }) { Text("الانتقال إلى عمليات التاجر") }
            }
            return@Column
        }
        SouqInfoCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(42.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) { Icon(Icons.Default.Storefront, null, tint = MaterialTheme.colorScheme.primary) }
                Column(Modifier.weight(1f)) {
                    Text(storeProfile.optString("name", "المتجر"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("لوحة المتجر المحدد", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { refreshStore(storeId) }) { Text("تحديث") }
            }
        }
        if (activeStudioSection == MerchantStudioSection.OVERVIEW) {
        Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
            Text("معاينة الملف التجاري العام", fontWeight = FontWeight.Bold)
            Text("${if (storeProfile.optBoolean("merchant_badge")) "✓ تاجر معتمد" else "قيد اعتماد المتجر"} • ${if (storeProfile.optString("verification_status") == "verified") "حساب المتجر موثّق" else "غير موثّق"}")
            Text(storeProfile.optString("description").takeIf { it.isNotBlank() && it != "null" } ?: "لا يوجد وصف منشور للمتجر.", style = MaterialTheme.typography.bodySmall)
            Text("العنوان: ${storeProfile.optString("address").takeIf { it.isNotBlank() && it != "null" } ?: "غير محدد"}", style = MaterialTheme.typography.bodySmall)
            Text("التواصل: ${storeProfile.optString("contact_phone").takeIf { it.isNotBlank() && it != "null" } ?: "غير محدد"}", style = MaterialTheme.typography.bodySmall)
            val publicCategories = storeProfile.optJSONArray("categories") ?: JSONArray()
            Text("التصنيفات: ${(0 until publicCategories.length()).joinToString("، ") { publicCategories.optString(it) }.ifBlank { "غير محددة" }}", style = MaterialTheme.typography.bodySmall)
            val publicLinks = storeProfile.optJSONObject("social_links") ?: JSONObject()
            val visibleLinks = listOf("instagram", "tiktok", "facebook", "website").filter { publicLinks.optString(it).startsWith("https://") }
            Text("روابط المتجر: ${visibleLinks.joinToString(" • ").ifBlank { "غير مضافة" }}", style = MaterialTheme.typography.bodySmall)
            Text("${storeProfile.optLong("follower_count")} متابع • ${storeProfile.optLong("product_count")} منتج")
            Text("${(storeProfile.optJSONArray("active_promotions") ?: JSONArray()).length()} عروض نشطة • ${(storeProfile.optJSONArray("active_coupons") ?: JSONArray()).length()} كوبونات متاحة")
            Text("معرّف المتجر: $storeId", style = MaterialTheme.typography.bodySmall)
        } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = !busy && merchantPermissions.optBoolean("can_manage_profile"), onClick = { logoPicker.launch("image/*") }) { Text("رفع الشعار") }
            OutlinedButton(enabled = !busy && merchantPermissions.optBoolean("can_manage_profile"), onClick = { coverPicker.launch("image/*") }) { Text("رفع الغلاف") }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("تحليلات أداء المتجر", fontWeight = FontWeight.Bold)
                    Text("الفترة: آخر $analyticsPeriodDays يوماً • البيانات من الخادم", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(enabled = !dashboardLoading, onClick = { refreshStore(storeId) }) { Text(if (dashboardLoading) "جارٍ التحديث…" else "تحديث") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(7, 30, 90).forEach { days ->
                    FilterChip(
                        selected = analyticsPeriodDays == days,
                        enabled = !dashboardLoading,
                        onClick = { if (analyticsPeriodDays != days) { analyticsPeriodDays = days; refreshStore(storeId, days) } },
                        label = { Text("$days يوم") }
                    )
                }
            }
            Text("قد تختلف الأرقام حسب تسجيل المشاهدات وحالة الطلبات ومزامنة الأحداث.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (dashboardLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (dashboardError.isNotBlank()) {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Column(Modifier.padding(12.dp)) {
                    Text(dashboardError, color = MaterialTheme.colorScheme.onErrorContainer)
                    TextButton(onClick = { refreshStore(storeId) }) { Text("إعادة المحاولة") }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MerchantMetric("زيارات المتجر", dashboard.optLong("profile_views").coerceAtLeast(0).toString(), Modifier.weight(1f))
            MerchantMetric("إجمالي المتابعين", dashboard.optLong("followers").coerceAtLeast(0).toString(), Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MerchantMetric("مشاهدات المنتجات", dashboard.optLong("product_views").coerceAtLeast(0).toString(), Modifier.weight(1f))
            MerchantMetric("مشاهدات Reels", dashboard.optLong("reel_views").coerceAtLeast(0).toString(), Modifier.weight(1f))
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("نمو الجمهور والتفاعل", fontWeight = FontWeight.SemiBold)
                Text("متابعات جديدة خلال الفترة: ${dashboard.optLong("new_followers", dashboard.optLong("follower_growth")).coerceAtLeast(0)}")
                val engagement = dashboard.optJSONObject("engagement") ?: JSONObject()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MerchantMetric("الإعجابات", engagement.optLong("likes").coerceAtLeast(0).toString(), Modifier.weight(1f))
                    MerchantMetric("التعليقات", engagement.optLong("comments").coerceAtLeast(0).toString(), Modifier.weight(1f))
                    MerchantMetric("المشاركات", engagement.optLong("shares").coerceAtLeast(0).toString(), Modifier.weight(1f))
                }
            }
        }
        val topPosts = dashboard.optJSONArray("top_posts") ?: JSONArray()
        Text("أفضل المحتوى أداءً", fontWeight = FontWeight.Bold)
        Text("يعرض المنشورات وReels فقط، مرتبة حسب إجمالي التفاعلات المسجلة.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (topPosts.length() == 0) {
            Text("لا توجد تفاعلات مسجلة على المنشورات أو Reels خلال هذه الفترة.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            (0 until minOf(topPosts.length(), 5)).forEach { idx ->
                val item = topPosts.optJSONObject(idx) ?: JSONObject()
                val typeLabel = when (item.optString("content_type")) {
                    "reel" -> "Reel"
                    "post" -> "منشور"
                    else -> item.optString("content_type").ifBlank { "محتوى" }
                }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp)) {
                        Text(typeLabel, fontWeight = FontWeight.SemiBold)
                        Text("${item.optLong("views").coerceAtLeast(0)} مشاهدة • ${item.optLong("likes").coerceAtLeast(0)} إعجاب • ${item.optLong("comments").coerceAtLeast(0)} تعليق • ${item.optLong("shares").coerceAtLeast(0)} مشاركة", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        Text("المنتجات الأعلى أداءً", fontWeight = FontWeight.Bold)
        val topProducts = dashboard.optJSONArray("top_products") ?: JSONArray()
        if (topProducts.length() == 0) Text("لا توجد مشاهدات أو مبيعات مسجلة لمنتجات نشطة خلال هذه الفترة.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        (0 until minOf(topProducts.length(), 5)).forEach { idx ->
            val item = topProducts.optJSONObject(idx) ?: JSONObject()
            val productId = item.optString("product_id")
            val isFeatured = item.optBoolean("featured")
            Card(Modifier.fillMaxWidth()) { Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(item.optString("title", "منتج بدون اسم"), fontWeight = FontWeight.SemiBold)
                    Text("مشاهدات ${item.optLong("views").coerceAtLeast(0)} • مبيعات ${item.optLong("sold_quantity").coerceAtLeast(0)}", style = MaterialTheme.typography.bodySmall)
                }
                val pinnedCount = storeProfile.optJSONArray("featured_products")?.length() ?: 0
                TextButton(enabled = !busy && merchantPermissions.optBoolean("can_edit_catalog") && productId.isNotBlank() && (isFeatured || pinnedCount < 12), onClick = {
                    scope.launch {
                        busy = true
                        val sortOrder = if (isFeatured) idx else pinnedCount
                        val r = runMerchantRequest { ApiClient.featureMerchantProduct(context, storeId, productId, !isFeatured, sortOrder) }
                        busy = false
                        status = if (r.ok) if (isFeatured) "تم إلغاء تمييز المنتج" else "تم تثبيت المنتج في واجهة المتجر" else "تعذر تحديث التمييز: ${r.errorText(language)}"
                        if (r.ok) refreshStore(storeId)
                    }
                }) { Text(if (isFeatured) "إلغاء التمييز" else "تمييز") }
            } }
        }
        val featuredProducts = storeProfile.optJSONArray("featured_products") ?: JSONArray()
        Text("المنتجات المثبتة في واجهة المتجر (${featuredProducts.length()}/12)", fontWeight = FontWeight.Bold)
        if (featuredProducts.length() == 0) Text("لم تثبّت منتجات بعد. يمكنك تمييز منتج من قائمة الأعلى أداءً.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        (0 until featuredProducts.length()).forEach { idx ->
            val item = featuredProducts.optJSONObject(idx) ?: JSONObject()
            val productId = item.optString("product_id")
            Card(Modifier.fillMaxWidth()) { Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(item.optString("title", "منتج"), Modifier.weight(1f), fontWeight = FontWeight.Medium)
                TextButton(enabled = !busy && merchantPermissions.optBoolean("can_edit_catalog") && productId.isNotBlank(), onClick = {
                    scope.launch {
                        busy = true
                        val r = runMerchantRequest { ApiClient.featureMerchantProduct(context, storeId, productId, false, idx) }
                        busy = false
                        status = if (r.ok) "تمت إزالة المنتج من الواجهة المميزة" else "تعذر إلغاء التمييز: ${r.errorText(language)}"
                        if (r.ok) refreshStore(storeId)
                    }
                }) { Text("إزالة") }
            } }
        }
        val topSelling = dashboard.optJSONArray("top_selling_products") ?: JSONArray()
        Text("الأكثر مبيعاً", fontWeight = FontWeight.Bold)
        if (topSelling.length() == 0) Text("لا توجد مبيعات مكتملة ضمن الفترة المحددة.", style = MaterialTheme.typography.bodySmall)
        (0 until minOf(topSelling.length(), 5)).forEach { idx -> val item = topSelling.optJSONObject(idx) ?: JSONObject(); Text("${item.optString("title")} — ${item.optLong("sold_quantity")} قطعة") }
        } // OVERVIEW
        if (activeStudioSection == MerchantStudioSection.PROFILE) {
        HorizontalDivider()
        Text("الملف التجاري", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("حدّث بيانات المتجر التي تظهر للعملاء. يتم التحقق من البيانات قبل إرسالها للخادم.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(storeName, { storeName = it }, Modifier.fillMaxWidth(), label = { Text("اسم النشاط التجاري") }, singleLine = true)
        OutlinedTextField(storeDescription, { storeDescription = it }, Modifier.fillMaxWidth(), label = { Text("وصف المتجر") }, minLines = 2, supportingText = { Text("حتى 4000 حرف") })
        OutlinedTextField(storeAddress, { storeAddress = it }, Modifier.fillMaxWidth(), label = { Text("عنوان المتجر") })
        OutlinedTextField(latitudeText, { latitudeText = it.filter { c -> c.isDigit() || c == '.' || c == '-' } }, Modifier.fillMaxWidth(), label = { Text("خط العرض Latitude (اختياري)") }, singleLine = true)
        OutlinedTextField(longitudeText, { longitudeText = it.filter { c -> c.isDigit() || c == '.' || c == '-' } }, Modifier.fillMaxWidth(), label = { Text("خط الطول Longitude (اختياري)") }, singleLine = true)
        OutlinedTextField(phone, { phone = it.filter { c -> c.isDigit() || c == '+' }.take(16) }, Modifier.fillMaxWidth(), label = { Text("رقم التواصل الدولي (+34600111222)") }, supportingText = { Text("صيغة E.164 مطلوبة من الخادم") }, singleLine = true)
        OutlinedTextField(categoriesText, { categoriesText = it }, Modifier.fillMaxWidth(), label = { Text("التصنيفات، افصل بينها بفاصلة") }, supportingText = { Text("حتى 12 تصنيفاً، وكل تصنيف من 2 إلى 50 حرفاً") })
        OutlinedTextField(instagram, { instagram = it.trim() }, Modifier.fillMaxWidth(), label = { Text("رابط Instagram (HTTPS)") }, singleLine = true)
        OutlinedTextField(website, { website = it.trim() }, Modifier.fillMaxWidth(), label = { Text("رابط الموقع الإلكتروني (HTTPS)") }, singleLine = true)
        OutlinedTextField(tiktok, { tiktok = it.trim() }, Modifier.fillMaxWidth(), label = { Text("رابط TikTok (HTTPS)") }, singleLine = true)
        OutlinedTextField(facebook, { facebook = it.trim() }, Modifier.fillMaxWidth(), label = { Text("رابط Facebook (HTTPS)") }, singleLine = true)
        OutlinedTextField(openingHoursText, { openingHoursText = it }, Modifier.fillMaxWidth(), label = { Text("أوقات العمل بصيغة JSON") }, minLines = 3, supportingText = { Text("يجب أن تكون كائن JSON صالحاً، وبحد أقصى 8KB") })
        Button(enabled = !busy && merchantPermissions.optBoolean("can_manage_profile"), onClick = {
            scope.launch {
                val invalid = when {
                    !isValidMerchantStoreName(storeName) -> "اسم النشاط التجاري يجب أن يكون بين حرفين و120 حرفاً."
                    !isValidMerchantStoreDescription(storeDescription) -> "وصف المتجر يتجاوز الحد المسموح."
                    !isValidMerchantStoreAddress(storeAddress) -> "عنوان المتجر طويل جداً."
                    !isValidMerchantContactPhone(phone) -> "رقم التواصل يجب أن يكون بصيغة دولية مثل +34600111222."
                    !areValidMerchantCoordinates(latitudeText, longitudeText) -> "أدخل خطي العرض والطول معاً وبقيم جغرافية صحيحة."
                    !areValidMerchantCategories(categoriesText) -> "التصنيفات غير صحيحة: تحقق من العدد وعدم التكرار وطول كل تصنيف."
                    !isValidMerchantHttpsUrl(instagram) || !isValidMerchantHttpsUrl(website) || !isValidMerchantHttpsUrl(tiktok) || !isValidMerchantHttpsUrl(facebook) -> "روابط التواصل يجب أن تكون روابط HTTPS صالحة دون بيانات دخول."
                    else -> ""
                }
                if (invalid.isNotBlank()) { status = invalid; return@launch }
                val hours = try { JSONObject(openingHoursText) } catch (_: Exception) { null }
                if (hours == null || hours.toString().toByteArray(Charsets.UTF_8).size > 8000) { status = "أوقات العمل يجب أن تكون كائن JSON صالحاً وألا تتجاوز 8KB."; return@launch }
                val links = JSONObject((storeProfile.optJSONObject("social_links") ?: JSONObject()).toString())
                listOf("instagram" to instagram, "website" to website, "tiktok" to tiktok, "facebook" to facebook).forEach { (key, value) -> if (value.isBlank()) links.remove(key) else links.put(key, value.trim()) }
                val categories = JSONArray()
                categoriesText.split(',').map(String::trim).filter(String::isNotBlank).forEach { categories.put(it) }
                val latitude = latitudeText.trim().takeIf(String::isNotBlank)?.toDoubleOrNull()
                val longitude = longitudeText.trim().takeIf(String::isNotBlank)?.toDoubleOrNull()
                busy = true
                val basics = runMerchantRequest {
                    ApiClient.updateStoreBasics(context, storeId, storeName.trim(), storeDescription.trim(), storeAddress.trim(),
                        storeProfile.optString("country_id").takeIf { it.isNotBlank() && it != "null" },
                        storeProfile.optString("city_id").takeIf { it.isNotBlank() && it != "null" }, latitude, longitude)
                }
                if (!basics.ok) {
                    busy = false
                    status = "فشل حفظ الاسم والوصف والعنوان والموقع: ${basics.errorText(language)}"
                    return@launch
                }
                val profileResult = runMerchantRequest {
                    ApiClient.updateMerchantStoreProfile(context, storeId,
                        storeProfile.optString("logo_media_id").takeIf { it.isNotBlank() && it != "null" },
                        storeProfile.optString("cover_media_id").takeIf { it.isNotBlank() && it != "null" },
                        phone.trim().ifBlank { null }, hours, links, categories)
                }
                busy = false
                if (profileResult.ok) status = "تم حفظ بيانات المتجر والملف التجاري بنجاح."
                else status = "تم حفظ البيانات الأساسية، لكن تعذر حفظ الهاتف والتصنيفات والروابط وأوقات العمل: ${profileResult.errorText(language)}"
                refreshStore(storeId)
            }
        }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "جارٍ الحفظ…" else "حفظ بيانات المتجر") }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = !busy && merchantPermissions.optBoolean("can_manage_profile"), onClick = { logoPicker.launch("image/*") }, modifier = Modifier.weight(1f)) { Text("رفع شعار المتجر") }
            OutlinedButton(enabled = !busy && merchantPermissions.optBoolean("can_manage_profile"), onClick = { coverPicker.launch("image/*") }, modifier = Modifier.weight(1f)) { Text("رفع صورة الغلاف") }
        }
        Text("حالة الصور: ${if (storeProfile.optString("logo_media_id").isNotBlank() && storeProfile.optString("logo_media_id") != "null") "الشعار مرفوع" else "لا يوجد شعار"} • ${if (storeProfile.optString("cover_media_id").isNotBlank() && storeProfile.optString("cover_media_id") != "null") "الغلاف مرفوع" else "لا توجد صورة غلاف"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        } // PROFILE
        if (activeStudioSection == MerchantStudioSection.CATALOG) {
        HorizontalDivider()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text("كتالوج المنتجات", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("${merchantProducts.length()} من $merchantProductTotalCount منتج • يشمل النشط والمتوقف والمسودات والمؤرشف", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(enabled = !busy && !dashboardLoading, onClick = { refreshStore(storeId) }) { Text("تحديث القائمة") }
        }
        if (merchantProducts.length() == 0) {
            Text("لا توجد منتجات أو تعذر تحميل القائمة. استخدم التحديث أو أضف منتجاً جديداً.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        (0 until merchantProducts.length()).forEach { idx ->
            val item = merchantProducts.optJSONObject(idx) ?: JSONObject()
            val id = item.optString("product_id")
            val price = item.optJSONObject("price") ?: JSONObject()
            val inventory = item.optJSONObject("inventory") ?: JSONObject()
            val productStatus = item.optString("product_status", "draft")
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(item.optString("title", "منتج بدون اسم"), fontWeight = FontWeight.SemiBold)
                            Text("SKU: ${item.optString("sku")} • ${item.optString("product_type")}", style = MaterialTheme.typography.bodySmall)
                        }
                        Text(when (productStatus) { "active" -> "نشط"; "paused" -> "متوقف"; "archived" -> "مؤرشف"; else -> "مسودة" }, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                    }
                    Text("السعر: ${if (price.has("amount_minor")) "${price.optLong("amount_minor") / 100.0} ${price.optString("currency_code")}" else "غير محدد"} • المخزون المتاح: ${inventory.optLong("quantity_available").coerceAtLeast(0)} • الوسائط: ${(item.optJSONArray("media") ?: JSONArray()).length()}", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (merchantPermissions.optBoolean("can_edit_catalog")) TextButton(enabled = !busy && id.isNotBlank(), onClick = {
                            selectedProductId = id
                            selectedProductAttributes = item.optJSONObject("attributes")?.let { JSONObject(it.toString()) } ?: JSONObject()
                            newProductId = id
                            stockOperationKey = ""
                            productSku = item.optString("sku")
                            productTitle = item.optString("title")
                            productDescription = item.optString("description")
                            selectedCategoryId = item.optString("category_id").takeUnless { it == "null" } ?: ""
                            selectedCategoryName = (0 until catalogSections.length()).mapNotNull { catalogSections.optJSONObject(it) }.firstOrNull { it.optString("category_id") == selectedCategoryId }?.let { section -> section.optJSONObject("names")?.optString(language)?.takeIf(String::isNotBlank) ?: section.optString("slug") } ?: "القسم الحالي"
                            productType = item.optString("product_type", "physical")
                            productPrice = if (price.has("amount_minor")) java.math.BigDecimal.valueOf(price.optLong("amount_minor"), 2).toPlainString() else ""
                            currency = price.optString("currency_code", "EUR").ifBlank { "EUR" }
                            newProductStatus = productStatus
                            status = "تم تحميل بيانات المنتج للتعديل."
                        }) { Text("تعديل") }
                        if (merchantPermissions.optBoolean("can_manage_inventory") && item.optString("product_type") != "service") TextButton(enabled = !busy && id.isNotBlank(), onClick = { selectedProductId = id; newProductId = id; productType = item.optString("product_type"); stockOperationKey = ""; status = "إدارة مخزون: ${item.optString("title")}" }) { Text("المخزون") }
                        if (productStatus != "archived" && merchantPermissions.optBoolean("can_edit_catalog")) {
                            TextButton(enabled = !busy && id.isNotBlank(), onClick = {
                                scope.launch {
                                    busy = true
                                    val next = if (productStatus == "active") "paused" else "active"
                                    val result = runMerchantRequest { ApiClient.setMerchantProductStatus(context, id, next) }
                                    busy = false
                                    status = if (result.ok) if (next == "active") "تمت إعادة تفعيل المنتج" else "تم إيقاف المنتج مؤقتاً" else "تعذر تغيير حالة المنتج: ${result.errorText(language)}"
                                    if (result.ok) { if (selectedProductId == id) newProductStatus = next; refreshStore(storeId) }
                                }
                            }) { Text(if (productStatus == "active") "إيقاف" else "تفعيل") }
                            TextButton(enabled = !busy && id.isNotBlank(), onClick = { archiveTargetProductId = id; archiveTargetProductTitle = item.optString("title") }) { Text("أرشفة") }
                        }
                    }
                }
            }
        }
        if (merchantProducts.length() < merchantProductTotalCount) {
            OutlinedButton(enabled = !busy && !merchantProductsLoadingMore, onClick = {
                scope.launch {
                    merchantProductsLoadingMore = true
                    try {
                        val next = runMerchantRequest { ApiClient.merchantProducts(context, storeId, 50, merchantProducts.length()) }
                        if (next.ok) {
                            val page = JSONObject(next.body).optJSONArray("items") ?: JSONArray()
                            val combined = JSONArray()
                            for (i in 0 until merchantProducts.length()) combined.put(merchantProducts.optJSONObject(i))
                            for (i in 0 until page.length()) combined.put(page.optJSONObject(i))
                            merchantProducts = combined
                        } else status = "تعذر تحميل المزيد من المنتجات: ${next.errorText(language)}"
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { status = "حدث خطأ أثناء تحميل المزيد من المنتجات." }
                    finally { merchantProductsLoadingMore = false }
                }
            }, modifier = Modifier.fillMaxWidth()) { Text(if (merchantProductsLoadingMore) "جارٍ التحميل…" else "تحميل المزيد من المنتجات") }
        }
        if ((selectedProductId.isNotBlank() && (merchantPermissions.optBoolean("can_edit_catalog") || merchantPermissions.optBoolean("can_manage_inventory"))) || (selectedProductId.isBlank() && merchantPermissions.optBoolean("can_create_products"))) {
        var categoryExpanded by remember { mutableStateOf(false) }
        Text(if (selectedProductId.isBlank()) "إضافة منتج" else "تعديل المنتج المحدد", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Box {
            OutlinedButton(enabled = selectedProductId.isBlank() || merchantPermissions.optBoolean("can_edit_catalog"), onClick = { categoryExpanded = true }, modifier = Modifier.fillMaxWidth()) { Text(selectedCategoryName) }
            DropdownMenu(categoryExpanded, onDismissRequest = { categoryExpanded = false }) {
                (0 until catalogSections.length()).forEach { idx ->
                    val section = catalogSections.optJSONObject(idx) ?: JSONObject()
                    val names = section.optJSONObject("names") ?: JSONObject()
                    val label = names.optString(language).takeIf { it.isNotBlank() } ?: section.optString("slug")
                    DropdownMenuItem(text = { Text(label) }, onClick = { selectedCategoryId = section.optString("category_id"); selectedCategoryName = label; productType = section.optString("product_type", "physical"); categoryExpanded = false })
                }
            }
        }
        OutlinedTextField(productSku, { productSku = it }, Modifier.fillMaxWidth(), label = { Text("رمز SKU") }, enabled = selectedProductId.isBlank(), supportingText = { if (selectedProductId.isNotBlank()) Text("لا يدعم الخادم تغيير SKU بعد إنشاء المنتج") })
        OutlinedTextField(productTitle, { productTitle = it }, Modifier.fillMaxWidth(), label = { Text("اسم المنتج") }, enabled = selectedProductId.isBlank() || merchantPermissions.optBoolean("can_edit_catalog"))
        OutlinedTextField(productDescription, { productDescription = it }, Modifier.fillMaxWidth(), label = { Text("وصف المنتج") }, minLines = 2, enabled = selectedProductId.isBlank() || merchantPermissions.optBoolean("can_edit_catalog"))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = productType == "physical", enabled = false, onClick = {}, label = { Text("مادي") })
            FilterChip(selected = productType == "repair_part", enabled = false, onClick = {}, label = { Text("قطعة صيانة") })
        }
        if (selectedProductId.isNotBlank()) Text("نوع المنتج وSKU ثابتان بعد الإنشاء في واجهة API الحالية.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(productPrice, { productPrice = it }, Modifier.fillMaxWidth(), label = { Text("السعر (حتى منزلتين عشريتين)") }, enabled = selectedProductId.isBlank() || merchantPermissions.optBoolean("can_manage_prices"), singleLine = true)
        OutlinedTextField(currency, { currency = it.uppercase().filter(Char::isLetter).take(3) }, Modifier.fillMaxWidth(), label = { Text("رمز العملة ISO (مثلاً EUR أو USD)") }, singleLine = true)
        Button(enabled = !busy && merchantPermissions.optBoolean("can_edit_catalog") && isUuid(selectedCategoryId) && isValidMerchantProductTitle(productTitle) && isValidMerchantProductDescription(productDescription) && isValidMerchantProductType(productType) && ((selectedProductId.isNotBlank() && !merchantPermissions.optBoolean("can_manage_prices")) || (isValidMerchantProductPrice(productPrice) && isValidCurrencyCode(currency))) && (selectedProductId.isNotBlank() || (merchantPermissions.optBoolean("can_create_products") && isValidMerchantProductSku(productSku))), onClick = {
            scope.launch {
                val canWritePrice = selectedProductId.isBlank() || merchantPermissions.optBoolean("can_manage_prices")
                val minor = if (canWritePrice) parseMinorUnits(productPrice) else null
                if (canWritePrice && (minor == null || minor < 0L || !isValidCurrencyCode(currency))) { status = "السعر أو العملة غير صالحين. استخدم منزلتين عشريتين كحد أقصى."; return@launch }
                busy = true
                if (selectedProductId.isBlank()) {
                    val result = runMerchantRequest { ApiClient.createMerchantProduct(context, storeId, selectedCategoryId, productSku.trim(), productTitle.trim(), productDescription.trim(), productType, minor ?: 0L, currency) }
                    busy = false
                    if (result.ok) {
                        val createdId = try { JSONObject(result.body).optString("id") } catch (_: Exception) { "" }
                        selectedProductId = createdId
                        newProductId = createdId
                        newProductStatus = "active"
                        status = if (createdId.isNotBlank()) "تم إنشاء المنتج. يمكنك الآن إضافة الصور والفيديو وتعديل المخزون." else "تم إنشاء المنتج لكن تعذر قراءة معرّفه؛ حدّث قائمة المنتجات."
                        refreshStore(storeId)
                    } else status = "فشل إنشاء المنتج. تحقق من عدم تكرار SKU وصحة القسم والسعر: ${result.errorText(language)}"
                } else {
                    val details = runMerchantRequest { ApiClient.updateMerchantProduct(context, selectedProductId, productTitle, productDescription, selectedCategoryId.takeIf { it.isNotBlank() }, selectedProductAttributes, newProductStatus) }
                    if (!details.ok) {
                        busy = false
                        status = "تعذر حفظ تفاصيل المنتج: ${details.errorText(language)}"
                        return@launch
                    }
                    val priceResult = if (merchantPermissions.optBoolean("can_manage_prices") && minor != null) runMerchantRequest { ApiClient.updateMerchantProductPrice(context, selectedProductId, minor, currency) } else ApiClient.ApiResult(true, 200, "price update not requested")
                    busy = false
                    status = if (priceResult.ok) "تم حفظ تفاصيل المنتج${if (merchantPermissions.optBoolean("can_manage_prices")) " والسعر" else ""}." else "تم حفظ تفاصيل المنتج، لكن تعذر تحديث السعر: ${priceResult.errorText(language)}"
                    refreshStore(storeId)
                }
            }
        }, modifier = Modifier.fillMaxWidth()) { Text(if (selectedProductId.isBlank()) "إنشاء المنتج" else "حفظ تعديلات المنتج") }
        if (selectedProductId.isNotBlank()) {
            Text("معرّف المنتج: $selectedProductId", style = MaterialTheme.typography.bodySmall)
            if (merchantPermissions.optBoolean("can_edit_catalog")) OutlinedButton(enabled = !busy, onClick = { productMediaPicker.launch("*/*") }, modifier = Modifier.fillMaxWidth()) { Text("إضافة صورة أو فيديو للمنتج") }
            if (merchantPermissions.optBoolean("can_manage_inventory") && productType != "service") {
            OutlinedTextField(stockDelta, { val next = it.filter { c -> c == '-' || c.isDigit() }.take(19); if (next != stockDelta) stockOperationKey = ""; stockDelta = next }, Modifier.fillMaxWidth(), label = { Text("تعديل المخزون (موجب للإضافة وسالب للتخفيض)") }, singleLine = true)
            OutlinedButton(enabled = !busy && (stockDelta.toLongOrNull() ?: 0L) != 0L, onClick = {
                scope.launch {
                    val delta = stockDelta.toLongOrNull() ?: return@launch
                    busy = true
                    if (stockOperationKey.isBlank()) stockOperationKey = java.util.UUID.randomUUID().toString()
                    val requestKey = stockOperationKey
                    val result = runMerchantRequest { ApiClient.adjustMerchantInventory(context, selectedProductId, delta, note = "Merchant Studio stock adjustment", idempotencyKey = requestKey) }
                    busy = false
                    status = if (result.ok) {
                        val movement = JSONObject(result.body)
                        if (movement.optBoolean("was_applied", true)) "تم تحديث المخزون. الكمية المتاحة الآن: ${movement.optLong("quantity_on_hand") - movement.optLong("quantity_reserved")}" else "هذه العملية سبق تنفيذها. الكمية الحالية: ${movement.optLong("quantity_on_hand") - movement.optLong("quantity_reserved")}"
                    } else "تعذر تأكيد تحديث المخزون. أعد المحاولة بنفس العملية دون تغيير الكمية: ${result.errorText(language)}"
                    if (result.ok) { stockDelta = "1"; stockOperationKey = ""; refreshStore(storeId) }
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("تحديث المخزون") }
            } else if (productType == "service") Text("هذا المنتج من نوع خدمة ولا يحتاج إلى إدارة مخزون.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else Text("لا تملك صلاحية إدارة المخزون لهذا المتجر.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(enabled = !busy, onClick = { selectedProductId = ""; selectedProductAttributes = JSONObject(); newProductId = ""; productSku = ""; productTitle = ""; productDescription = ""; productPrice = ""; stockDelta = "1"; stockOperationKey = ""; status = "تم إغلاق محرر المنتج." }, modifier = Modifier.fillMaxWidth()) { Text("إغلاق محرر المنتج") }
        }
        if (archiveTargetProductId.isNotBlank()) AlertDialog(
            onDismissRequest = { archiveTargetProductId = ""; archiveTargetProductTitle = "" },
            title = { Text("أرشفة المنتج؟") },
            text = { Text("سيتم إخفاء «$archiveTargetProductTitle» من العرض العام، مع الاحتفاظ بسجله وبياناته.") },
            confirmButton = { TextButton(enabled = !busy, onClick = {
                val target = archiveTargetProductId
                scope.launch {
                    busy = true
                    val result = runMerchantRequest { ApiClient.archiveMerchantProduct(context, target) }
                    busy = false
                    status = if (result.ok) "تمت أرشفة المنتج." else "تعذرت أرشفة المنتج: ${result.errorText(language)}"
                    if (result.ok) {
                        if (selectedProductId == target) { selectedProductId = ""; selectedProductAttributes = JSONObject(); newProductId = ""; stockOperationKey = "" }
                        refreshStore(storeId)
                    }
                    archiveTargetProductId = ""; archiveTargetProductTitle = ""
                }
            }) { Text("تأكيد الأرشفة") } },
            dismissButton = { TextButton(onClick = { archiveTargetProductId = ""; archiveTargetProductTitle = "" }) { Text("إلغاء") } }
        )
        } else if (selectedProductId.isBlank()) {
            Text("ليس لديك صلاحية إنشاء منتجات لهذا المتجر. تواصل مع مالك المتجر أو المدير.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        } // CATALOG
        if (activeStudioSection == MerchantStudioSection.MARKETING) {
        ScrollableTabRow(
            selectedTabIndex = listOf("coupons", "promotions", "replies", "customers").indexOf(activeMarketingTab),
            edgePadding = 0.dp,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.primary
        ) {
            listOf("coupons" to "الكوبونات", "promotions" to "العروض", "replies" to "الردود السريعة", "customers" to "العملاء").forEach { item ->
                Tab(selected = activeMarketingTab == item.first, onClick = { activeMarketingTab = item.first }, text = { Text(item.second, maxLines = 1) })
            }
        }
        if (activeMarketingTab == "coupons") {
        SouqSectionHeader("كوبونات الخصم", "أنشئ أكواداً ترويجية وتابع الاستخدام والصلاحية.")
        OutlinedTextField(couponCode, { couponCode = it.uppercase().filter { c -> c in 'A'..'Z' || c in '0'..'9' || c == '_' || c == '-' }.take(40) }, Modifier.fillMaxWidth(), label = { Text("رمز الكوبون") })
        OutlinedTextField(couponTitle, { couponTitle = it }, Modifier.fillMaxWidth(), label = { Text("اسم العرض") })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { FilterChip(selected = couponType == "percent", onClick = { couponType = "percent" }, label = { Text("نسبة مئوية") }); FilterChip(selected = couponType == "fixed", onClick = { couponType = "fixed" }, label = { Text("مبلغ ثابت") }) }
        OutlinedTextField(couponValue, { couponValue = it.filter(Char::isDigit).take(9) }, Modifier.fillMaxWidth(), label = { Text(if (couponType == "percent") "نسبة الخصم (1–90%)" else "قيمة الخصم بأصغر وحدة للعملة (EUR: 500 = €5.00)") })
        if (couponType == "fixed") Text("عملة المتجر: $currency", style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(couponUsageLimit, { couponUsageLimit = it.filter(Char::isDigit).take(9) }, Modifier.fillMaxWidth(), label = { Text("حد الاستخدام الكلي (فارغ = بلا حد)") })
        SouqDateField(couponStartDate, { couponStartDate = it }, "بداية الصلاحية", Modifier.fillMaxWidth(), yearRange = java.time.Year.now().value..(java.time.Year.now().value + 10))
        SouqDateField(couponEndDate, { couponEndDate = it }, "نهاية الصلاحية", Modifier.fillMaxWidth(), yearRange = java.time.Year.now().value..(java.time.Year.now().value + 10))
        val couponDatesValid = runCatching { java.time.LocalDate.parse(couponStartDate).isBefore(java.time.LocalDate.parse(couponEndDate)) }.getOrDefault(false)
        Button(enabled = !busy && couponCode.length >= 3 && couponTitle.trim().length >= 2 && (couponType != "fixed" || currency.matches(Regex("[A-Z]{3}"))) && (couponValue.toLongOrNull() ?: 0L) > 0 && (couponType != "percent" || (couponValue.toLongOrNull() ?: 0L) <= 90L) && (couponUsageLimit.isBlank() || (couponUsageLimit.toLongOrNull() ?: 0L) > 0) && couponDatesValid, onClick = {
            scope.launch {
                busy = true
                val startDate = java.time.LocalDate.parse(couponStartDate).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toString()
                val endDate = java.time.LocalDate.parse(couponEndDate).plusDays(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toString()
                val r = runMerchantRequest { ApiClient.createMerchantCoupon(context, storeId, couponCode, couponTitle.trim(), couponType, couponValue.toLong(), currency, startDate, endDate, couponUsageLimit.toLongOrNull()) }
                busy = false; status = if (r.ok) "تم إنشاء الكوبون" else "فشل إنشاء الكوبون: ${r.errorText(language)}"
                if (r.ok) { couponCode = ""; couponTitle = ""; couponUsageLimit = ""; val c = runMerchantRequest { ApiClient.merchantCoupons(context, storeId) }; if (c.ok) coupons = JSONArray(c.body) }
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("إنشاء كوبون") }
        (0 until coupons.length()).forEach { idx ->
            val c = coupons.optJSONObject(idx) ?: JSONObject()
            val discountLabel = if (c.optString("discount_type") == "percent") "${c.optLong("discount_value")}%" else "${c.optLong("discount_value")} ${c.optString("currency_code")} (minor)"
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("${c.optString("code")} — ${c.optString("title")}", fontWeight = FontWeight.SemiBold); Text("$discountLabel • ${c.optString("status")} • الاستخدامات ${c.optLong("used_count")}${if (c.isNull("usage_limit")) "" else "/${c.optLong("usage_limit")}"}", style = MaterialTheme.typography.bodySmall); Text("${c.optString("starts_at").take(10)} → ${c.optString("ends_at").take(10)}", style = MaterialTheme.typography.labelSmall) }
                if (c.optString("status") != "expired") TextButton(onClick = { scope.launch { val next = if (c.optString("status") == "paused") "active" else "paused"; val r = runMerchantRequest { ApiClient.setMerchantCouponStatus(context, c.optString("id"), next) }; status = if (r.ok) "تم تحديث حالة الكوبون" else "تعذر تحديث الكوبون"; refreshStore(storeId) } }) { Text(if (c.optString("status") == "paused") "إعادة تفعيل" else "إيقاف") }
            }
        }
        } // coupons
        if (activeMarketingTab == "promotions") {
        SouqSectionHeader("العروض والإعلانات التجارية", "أدر الحملات والعروض الموسمية والمنتجات الجديدة.")
        OutlinedTextField(promotionTitle, { promotionTitle = it }, Modifier.fillMaxWidth(), label = { Text("عنوان العرض") })
        OutlinedTextField(promotionDescription, { promotionDescription = it }, Modifier.fillMaxWidth(), label = { Text("وصف العرض أو الإعلان") }, minLines = 2)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("limited_offer" to "عرض محدود", "seasonal_sale" to "موسمي", "new_arrival" to "منتج جديد").forEach { (value, label) -> FilterChip(selected = promotionType == value, onClick = { promotionType = value }, label = { Text(label) }) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("store_opening" to "افتتاح متجر", "stock_update" to "تحديث المخزون", "announcement" to "إعلان").forEach { (value, label) -> FilterChip(selected = promotionType == value, onClick = { promotionType = value }, label = { Text(label) }) }
        }
        SouqDateField(promotionStartDate, { promotionStartDate = it }, "بداية العرض", Modifier.fillMaxWidth(), yearRange = java.time.Year.now().value..(java.time.Year.now().value + 10))
        SouqDateField(promotionEndDate, { promotionEndDate = it }, "نهاية العرض", Modifier.fillMaxWidth(), yearRange = java.time.Year.now().value..(java.time.Year.now().value + 10))
        val promotionDatesValid = runCatching { java.time.LocalDate.parse(promotionStartDate).isBefore(java.time.LocalDate.parse(promotionEndDate)) }.getOrDefault(false)
        Button(enabled = !busy && promotionTitle.trim().length >= 2 && promotionDescription.length <= 1000 && promotionDatesValid, onClick = {
            scope.launch {
                busy = true
                val startDate = java.time.LocalDate.parse(promotionStartDate).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toString()
                val endDate = java.time.LocalDate.parse(promotionEndDate).plusDays(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toString()
                val r = runMerchantRequest { ApiClient.createMerchantPromotion(context, storeId, promotionTitle.trim(), promotionDescription.trim(), promotionType, startDate, endDate) }
                busy = false; status = if (r.ok) "تم نشر العرض" else "فشل إنشاء العرض: ${r.errorText(language)}"
                if (r.ok) { promotionTitle = ""; promotionDescription = ""; val p = runMerchantRequest { ApiClient.merchantPromotions(context, storeId) }; if (p.ok) promotions = JSONArray(p.body) }
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("إنشاء العرض") }
        (0 until promotions.length()).forEach { idx ->
            val p = promotions.optJSONObject(idx) ?: JSONObject()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(p.optString("title"), fontWeight = FontWeight.SemiBold); Text("${p.optString("promotion_type")} • ${p.optString("status")} • ${p.optString("starts_at").take(10)} → ${p.optString("ends_at").take(10)}", style = MaterialTheme.typography.bodySmall); if (p.optString("description").isNotBlank() && p.optString("description") != "null") Text(p.optString("description"), style = MaterialTheme.typography.bodySmall) }
                if (p.optString("status") != "ended") TextButton(onClick = { scope.launch { val next = if (p.optString("status") == "paused") "active" else "paused"; val r = runMerchantRequest { ApiClient.setMerchantPromotionStatus(context, p.optString("id"), next) }; status = if (r.ok) "تم تحديث حالة العرض" else "تعذر تحديث حالة العرض"; refreshStore(storeId) } }) { Text(if (p.optString("status") == "paused") "إعادة تفعيل" else "إيقاف") }
            }
        }
        } // promotions
        if (activeMarketingTab == "replies") {
        SouqSectionHeader("الردود السريعة للعملاء", "احفظ الرسائل المتكررة لتسريع خدمة العملاء.")
        OutlinedTextField(quickTitle, { quickTitle = it }, Modifier.fillMaxWidth(), label = { Text("عنوان الرد") })
        OutlinedTextField(quickBody, { quickBody = it }, Modifier.fillMaxWidth(), label = { Text("نص الرد") }, minLines = 2)
        Button(enabled = !busy && quickTitle.trim().length >= 2 && quickTitle.length <= 80 && quickBody.isNotBlank() && quickBody.length <= 1200, onClick = { scope.launch { busy = true; val r = runMerchantRequest { ApiClient.saveMerchantQuickReply(context, storeId, quickTitle.trim(), quickBody.trim()) }; busy = false; status = if (r.ok) "تم حفظ الرد السريع أو تحديثه" else "تعذر حفظ الرد: ${r.errorText(language)}"; if (r.ok) { quickTitle = ""; quickBody = ""; val q = runMerchantRequest { ApiClient.merchantQuickReplies(context, storeId) }; if (q.ok) quickReplies = JSONArray(q.body) } } }, modifier = Modifier.fillMaxWidth()) { Text("حفظ الرد السريع") }
        (0 until quickReplies.length()).forEach { idx -> val q = quickReplies.optJSONObject(idx) ?: JSONObject(); Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(10.dp)) { Text(q.optString("title"), fontWeight = FontWeight.SemiBold); Text(q.optString("body")); TextButton(onClick = { quickTitle = q.optString("title"); quickBody = q.optString("body") }) { Text("استرجاع للتعديل والنسخ") } } } }
        } // replies
        if (activeMarketingTab == "customers") {
        SouqSectionHeader("تصنيف العملاء", "نظّم علاقاتك بالعملاء باستخدام وسوم وملاحظات داخلية.")
        OutlinedTextField(customerId, { customerId = it }, Modifier.fillMaxWidth(), label = { Text("معرّف العميل") })
        OutlinedTextField(customerTag, { customerTag = it.lowercase().filter { c -> c in 'a'..'z' || c in '0'..'9' || c == '_' || c == '-' }.take(40) }, Modifier.fillMaxWidth(), label = { Text("التصنيف (مثلاً vip)") })
        OutlinedTextField(customerTagNote, { customerTagNote = it.take(500) }, Modifier.fillMaxWidth(), label = { Text("ملاحظة عن العميل (اختياري)") })
        Button(enabled = !busy && customerId.isNotBlank() && customerTag.length >= 2, onClick = { scope.launch { busy = true; val r = runMerchantRequest { ApiClient.tagMerchantCustomer(context, storeId, customerId.trim(), customerTag, customerTagNote.trim()) }; busy = false; status = if (r.ok) "تم تصنيف العميل" else "تعذر تصنيف العميل: ${r.errorText(language)}"; if (r.ok) refreshStore(storeId) } }, modifier = Modifier.fillMaxWidth()) { Text("حفظ تصنيف العميل") }
        (0 until customerTags.length()).forEach { idx -> val tag = customerTags.optJSONObject(idx) ?: JSONObject(); Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(10.dp)) { Text("@${tag.optString("username")} — ${tag.optString("tag")}", fontWeight = FontWeight.SemiBold); if (tag.optString("note").isNotBlank() && tag.optString("note") != "null") Text(tag.optString("note")); TextButton(onClick = { scope.launch { val r = runMerchantRequest { ApiClient.tagMerchantCustomer(context, storeId, tag.optString("customer_user_id"), tag.optString("tag"), tag.optString("note"), true) }; status = if (r.ok) "تم حذف التصنيف" else "تعذر حذف التصنيف"; if (r.ok) refreshStore(storeId) } }) { Text("إزالة التصنيف") } } } }
        } // customers
        } // MARKETING
        if (status.isNotBlank()) Text(status, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
internal fun MerchantMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier, shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(
            Modifier.fillMaxWidth().defaultMinSize(minHeight = 88.dp).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f))
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}
