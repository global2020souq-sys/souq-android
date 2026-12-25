package com.globalsouq.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.net.Uri
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import java.util.concurrent.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.util.UUID

@Composable
fun MarketplaceServicesScreen(language: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var section by remember { mutableStateOf("assistant") }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var used by remember { mutableStateOf(JSONArray()) }
    var auctions by remember { mutableStateOf(JSONArray()) }
    var suggestions by remember { mutableStateOf(JSONArray()) }
    var digest by remember { mutableStateOf(JSONObject()) }
    var identity by remember { mutableStateOf(JSONObject()) }
    var verificationStatus by remember { mutableStateOf(JSONObject()) }
    var follows by remember { mutableStateOf(JSONArray()) }
    var nearby by remember { mutableStateOf(JSONArray()) }
    var opportunities by remember { mutableStateOf(JSONArray()) }

    var usedTitle by remember { mutableStateOf("") }
    var usedCategory by remember { mutableStateOf("electronics") }
    var usedCondition by remember { mutableStateOf("good") }
    var usedPrice by remember { mutableStateOf("") }
    var usedDescription by remember { mutableStateOf("") }
    var usedYears by remember { mutableStateOf("") }
    var usedManufactureYear by remember { mutableStateOf("") }
    var usedDefects by remember { mutableStateOf("") }
    var usedMediaIds by remember { mutableStateOf(JSONArray()) }
    var assistantQuery by remember { mutableStateOf("") }
    var assistantBudget by remember { mutableStateOf("700") }
    var auctionId by remember { mutableStateOf("") }
    var auctionTitle by remember { mutableStateOf("") }
    var auctionUsedId by remember { mutableStateOf("") }
    var auctionStartPrice by remember { mutableStateOf("") }
    var auctionIncrement by remember { mutableStateOf("5") }
    var auctionStartsAt by remember { mutableStateOf(Instant.now().plusSeconds(3600).toString()) }
    var auctionEndsAt by remember { mutableStateOf(Instant.now().plusSeconds(86400).toString()) }
    var bidAmount by remember { mutableStateOf("") }
    var verifyType by remember { mutableStateOf("identity") }
    var evidence by remember { mutableStateOf("") }
    var caseTargetType by remember { mutableStateOf("store") }
    var caseTargetId by remember { mutableStateOf("") }
    var caseType by remember { mutableStateOf("other") }
    var caseDescription by remember { mutableStateOf("") }
    var legalName by remember { mutableStateOf("") }
    var businessStoreName by remember { mutableStateOf("") }
    var businessCountryId by remember { mutableStateOf("") }
    var businessPhone by remember { mutableStateOf("") }
    var businessType by remember { mutableStateOf("retail") }
    var followType by remember { mutableStateOf("category") }
    var followId by remember { mutableStateOf("") }
    var opportunityType by remember { mutableStateOf("collaboration") }
    var opportunityTitle by remember { mutableStateOf("") }
    var opportunityDescription by remember { mutableStateOf("") }
    var opportunityStoreId by remember { mutableStateOf("") }
    var locationConsent by remember { mutableStateOf(false) }

    fun loadAll() {
        scope.launch {
            // Never drop a refresh requested by a successful write. Wait for the active
            // action to release the shared UI busy state, then run one coherent refresh.
            while (busy) delay(40)
            busy = true
            try {
                val results = coroutineScope {
                    listOf(
                        async(Dispatchers.IO) { try { ApiClient.usedListings(context) } catch (cancel: CancellationException) { throw cancel } catch (_: Exception) { null } },
                        async(Dispatchers.IO) { try { ApiClient.auctions(context) } catch (cancel: CancellationException) { throw cancel } catch (_: Exception) { null } },
                        async(Dispatchers.IO) { try { ApiClient.dailyDigest(context) } catch (cancel: CancellationException) { throw cancel } catch (_: Exception) { null } },
                        async(Dispatchers.IO) { try { ApiClient.digitalIdentityCard(context) } catch (cancel: CancellationException) { throw cancel } catch (_: Exception) { null } },
                        async(Dispatchers.IO) { try { ApiClient.interestFollows(context) } catch (cancel: CancellationException) { throw cancel } catch (_: Exception) { null } },
                        async(Dispatchers.IO) { try { ApiClient.opportunities(context) } catch (cancel: CancellationException) { throw cancel } catch (_: Exception) { null } },
                        async(Dispatchers.IO) { try { ApiClient.accountVerificationStatus(context) } catch (cancel: CancellationException) { throw cancel } catch (_: Exception) { null } }
                    ).awaitAll()
                }
                if (results[0]?.ok == true) used = jsonArray(results[0]!!.body) else used = JSONArray()
                if (results[1]?.ok == true) auctions = jsonArray(results[1]!!.body) else auctions = JSONArray()
                if (results[2]?.ok == true) digest = jsonObject(results[2]!!.body) else digest = JSONObject()
                if (results[3]?.ok == true) identity = jsonObject(results[3]!!.body) else identity = JSONObject()
                if (results[4]?.ok == true) follows = jsonArray(results[4]!!.body) else follows = JSONArray()
                if (results[5]?.ok == true) opportunities = jsonArray(results[5]!!.body) else opportunities = JSONArray()
                if (results[6]?.ok == true) verificationStatus = jsonObject(results[6]!!.body) else verificationStatus = JSONObject()
                val sectionNames = listOf("المستعمل", "المزادات", "موجز اليوم", "الهوية الرقمية", "الاهتمامات والمتابعة", "الفرص والعروض", "حالة التوثيق")
                val failedSections = results.mapIndexedNotNull { index, result -> if (result?.ok == true) null else sectionNames[index] }
                status = if (failedSections.isNotEmpty())
                    "تعذر تحميل بعض الأقسام: ${failedSections.joinToString("، ")}. تم عزل أخطاء الأقسام الأخرى؛ أعد المحاولة."
                else "تم تحديث أقسام الخدمات الذكية."
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                status = "تعذر تحديث الخدمات: ${error.message ?: "خطأ اتصال غير معروف"}"
            } finally {
                busy = false
            }
        }
    }
    LaunchedEffect(Unit) {
        // Clear any persisted opt-in left by an older app session or process death.
        try {
            val reset = withContext(Dispatchers.IO) { ApiClient.setLocationConsent(context, false) }
            locationConsent = !reset.ok
            if (!reset.ok) status = "تعذر تأكيد إيقاف موافقة الموقع السابقة؛ راجع إعداد إيقاف الموقع قبل البحث القريب."
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            locationConsent = true
            status = "تعذر الاتصال للتحقق من موافقة الموقع السابقة. استخدم إيقاف موافقة الموقع قبل إجراء بحث قريب."
        }
        loadAll()
    }

    val usedImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            busy = true
            val uploadedIds = mutableListOf<String>()
            val failures = mutableListOf<String>()
            try {
                val availableSlots = (8 - usedMediaIds.length()).coerceAtLeast(0)
                for (uri in uris.take(availableSlots)) {
                    try {
                        val uploaded = withContext(Dispatchers.IO) { ApiClient.uploadMediaResumable(context, uri, "used") }
                        if (uploaded.ok) {
                            val mediaId = try { JSONObject(uploaded.body).getString("media_id") } catch (_: Exception) { "" }
                            if (mediaId.isNotBlank()) uploadedIds += mediaId else failures += "تعذر قراءة معرّف إحدى الصور"
                        } else failures += "فشل رفع صورة: ${uploaded.errorText(language)}"
                    } catch (cancel: CancellationException) { throw cancel } catch (error: Exception) { failures += (error.message ?: "خطأ رفع غير معروف") }
                }
                val next = JSONArray()
                for (i in 0 until usedMediaIds.length()) next.put(usedMediaIds.opt(i))
                uploadedIds.distinct().forEach { next.put(JSONObject().put("media_id", it)) }
                usedMediaIds = next
                val ignored = (uris.size - availableSlots).coerceAtLeast(0)
                status = when {
                    failures.isEmpty() && uploadedIds.isNotEmpty() && ignored == 0 -> "تم رفع ${uploadedIds.size} صورة وإضافتها إلى الإعلان."
                    uploadedIds.isNotEmpty() -> "تم رفع ${uploadedIds.size} صورة؛ تعذر رفع ${failures.size} وتجاوزنا ${ignored} بسبب حد 8 صور. ${failures.firstOrNull().orEmpty()}"
                    ignored > 0 -> "لم نرفع الصور المحددة لأن الإعلان وصل إلى حد 8 صور."
                    else -> failures.firstOrNull() ?: "لم يتم رفع أي صورة."
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                status = "تعذر إكمال رفع الصور: ${error.message ?: "خطأ غير معروف"}"
            } finally { busy = false }
        }
    }

    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        val allowed = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true || grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (allowed) {
            scope.launch {
                busy = true
                try {
                    val result = withContext(Dispatchers.IO) {
                        try {
                            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
                            val nowMillis = System.currentTimeMillis()
                            val loc = lm.getProviders(true).mapNotNull { provider ->
                                try { lm.getLastKnownLocation(provider) } catch (_: SecurityException) { null }
                            }.filter { isFreshLocation(it.time, nowMillis) && areValidCoordinates(it.latitude, it.longitude) }
                                .maxByOrNull { it.time }
                            if (loc == null) null else Pair(loc.latitude, loc.longitude)
                        } catch (cancel: CancellationException) { throw cancel } catch (_: Exception) { null }
                    }
                    if (result == null) {
                        status = "لم يتوفر موقع حديث وصالح خلال آخر خمس دقائق. لم نرسل إحداثيات."
                    } else {
                        val consent = withContext(Dispatchers.IO) { ApiClient.setLocationConsent(context, true) }
                        locationConsent = consent.ok
                        if (!consent.ok) {
                            status = "تعذر تسجيل موافقة الموقع؛ لم نرسل الإحداثيات. ${consent.errorText(language)}"
                        } else {
                            // Consent is persisted server-side. Keep it enabled only while this
                            // explicitly requested nearby lookup is running; revoke in finally.
                            val map = withContext(Dispatchers.IO) { ApiClient.nearbyMap(context, result.first, result.second, 10000) }
                            if (map.ok) {
                                nearby = jsonArray(map.body)
                                status = "تم العثور على ${nearby.length()} موقع قريب."
                            } else {
                                nearby = JSONArray()
                                status = "تعذر تحميل الخريطة: ${map.errorText(language)}"
                            }
                        }
                    }
                } catch (cancel: CancellationException) { throw cancel } catch (error: Exception) {
                    status = "تعذر البحث عن المواقع القريبة: ${error.message}"
                } finally {
                    if (locationConsent) {
                        try {
                            val revoked = withContext(NonCancellable + Dispatchers.IO) { ApiClient.setLocationConsent(context, false) }
                            locationConsent = !revoked.ok
                            if (!revoked.ok) status += " تنبيه خصوصية: تعذر إيقاف موافقة الموقع لدى الخادم؛ استخدم زر إيقاف الموافقة لإعادة المحاولة."
                        } catch (_: Exception) {
                            locationConsent = true
                            status += " تنبيه خصوصية: لم نتمكن من تأكيد إيقاف موافقة الموقع؛ أعد المحاولة من زر إيقاف الموافقة."
                        }
                    }
                    busy = false
                }
            }
        } else {
            // A denied Android permission must not leave a previous server-side consent enabled.
            scope.launch {
                busy = true
                try {
                    val revoked = withContext(NonCancellable + Dispatchers.IO) { ApiClient.setLocationConsent(context, false) }
                    locationConsent = !revoked.ok
                    status = if (revoked.ok) "لم تمنح إذن الموقع؛ لم نرسل إحداثيات وأوقفنا أي موافقة سابقة."
                    else "لم تمنح إذن الموقع، وتعذر إيقاف موافقة سابقة لدى الخادم. أعد المحاولة من زر إيقاف الموافقة."
                } catch (_: Exception) {
                    locationConsent = true
                    status = "لم تمنح إذن الموقع؛ وتعذر تأكيد إيقاف الموافقة السابقة. أعد المحاولة من زر إيقاف الموافقة."
                } finally { busy = false }
            }
        }
    }

    val sections = listOf(
        "assistant" to "مساعد الشراء", "used" to "المنتجات المستعملة",
        "auctions" to "المزادات", "trust" to "الثقة والتوثيق", "identity" to "الهوية الرقمية",
        "digest" to "موجز اليوم", "follows" to "الاهتمامات والمتابعة", "map" to "الخريطة والمنتجات القريبة",
        "opportunities" to "الفرص والعروض"
    )

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 28.dp)) {
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Explore, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(uiText(language, "مركز خدمات GLOBAL SOUQ", "GLOBAL SOUQ service center", "ناوەندی خزمەتگوزاری GLOBAL SOUQ"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    Text("مساعد الشراء والأسواق الذكية والثقة والخدمات المحلية في مكان واحد.", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = { loadAll() }, enabled = !busy) { Icon(Icons.Default.Refresh, null); Text("تحديث") }
                        if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                sections.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        row.forEach { (key, label) ->
                            FilterChip(
                                selected = section == key,
                                onClick = { section = key },
                                label = { Text(label, maxLines = 2) },
                                leadingIcon = { Icon(serviceSectionIcon(key), contentDescription = null, modifier = Modifier.size(18.dp)) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        if (status.isNotBlank()) item { Text(status, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }

        when (section) {
            "assistant" -> {
                item { Text("مساعد الشراء الذكي", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
                item { Text(uiText(language, "يبحث داخل كتالوج GLOBAL SOUQ ويرتب النتائج ضمن ميزانيتك. التوصيات الحالية مبنية على مطابقة الكتالوج وليست محادثة LLM.", "Searches the GLOBAL SOUQ catalog and sorts results within your budget. Current recommendations come from catalog matching, not an LLM chat.", "لە کاتالۆگی GLOBAL SOUQ دەگەڕێت و ئەنجامەکان لە سنووری بودجەکەت ڕیز دەکات. پێشنیارە ئێستاکان لە گونجانی کاتالۆگەوەن، نەک چاتی LLM."), style = MaterialTheme.typography.bodySmall) }
                item {
                    OutlinedTextField(assistantQuery, { assistantQuery = it }, label = { Text(uiText(language, "ماذا تريد شراءه؟ مثال: لابتوب للدراسة والألعاب", "What do you want to buy? Example: a laptop for study and gaming", "دەتەوێت چی بکڕیت؟ نموونە: لاپتۆپ بۆ خوێندن و یاری")) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(assistantBudget, { assistantBudget = it }, label = { Text("الميزانية بالدولار") }, modifier = Modifier.fillMaxWidth())
                    val budgetMinor = parseMinorUnits(assistantBudget)
                    Button(enabled = !busy && assistantQuery.trim().isNotEmpty() && assistantQuery.trim().length <= 120 && budgetMinor != null && budgetMinor >= 0, onClick = { scope.launch {
                        busy = true
                        try {
                            val r = withContext(Dispatchers.IO) { ApiClient.shoppingAssistant(context, assistantQuery.trim(), budgetMinor!!, "USD") }
                            if (r.ok) { suggestions = jsonArray(r.body); status = "نتائج البحث: ${suggestions.length()}" }
                            else { suggestions = JSONArray(); status = "تعذر الحصول على التوصيات: ${r.errorText(language)}" }
                        } catch (cancel: CancellationException) { throw cancel } catch (error: Exception) { suggestions = JSONArray(); status = "تعذر الاتصال بمساعد الشراء: ${error.message}" }
                        finally { busy = false }
                    } }, modifier = Modifier.fillMaxWidth()) { Text(uiText(language, "اعثر على أفضل الخيارات", "Find the best options", "باشترین بژاردەکان بدۆزەرەوە")) }
                }
                items(suggestions.length()) { i -> val p = suggestions.optJSONObject(i) ?: JSONObject(); SimpleDataCard(p.optString("title"), "${p.optString("store_name")} • ${p.optLong("price_minor") / 100.0} ${p.optString("currency")}", p.optString("reason", "ضمن الميزانية ومتوافق مع البحث")) }
            }
            "used" -> {
                item { Text("سوق المنتجات المستعملة", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
                item {
                    OutlinedTextField(usedTitle, { usedTitle = it }, label = { Text("اسم المنتج") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(usedDescription, { usedDescription = it }, label = { Text("وصف المنتج والعيوب") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                    OutlinedTextField(usedCategory, { usedCategory = it }, label = { Text(uiText(language, "الفئة: phones / laptops / electronics / cars / other", "Category: phones / laptops / electronics / cars / other", "پۆل: phones / laptops / electronics / cars / other")) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(usedCondition, { usedCondition = it }, label = { Text(uiText(language, "الحالة: new_like / excellent / good / fair / for_parts", "Condition: new_like / excellent / good / fair / for_parts", "دۆخ: new_like / excellent / good / fair / for_parts")) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(usedYears, { usedYears = it }, label = { Text("سنوات الاستخدام (اختياري)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(usedManufactureYear, { usedManufactureYear = it }, label = { Text("سنة الصنع (اختياري)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(usedDefects, { usedDefects = it }, label = { Text(uiText(language, "العيوب بصيغة JSON array مثال: [\"خدش\"]", "Defects as a JSON array, example: [\"scratch\"]", "کێشەکان بە شێوەی JSON array، نموونە: [\"scratch\"]")) }, modifier = Modifier.fillMaxWidth())
                    OutlinedButton(onClick = { usedImagePicker.launch("image/*") }, enabled = !busy && usedMediaIds.length() < 8, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.AddPhotoAlternate, null); Text("${uiText(language, "إضافة صور للمنتج", "Add product photos", "زیادکردنی وێنە بۆ کاڵا")} (${usedMediaIds.length()}/8)") }
                    OutlinedTextField(usedPrice, { usedPrice = it }, label = { Text("السعر بالدولار") }, modifier = Modifier.fillMaxWidth())
                    val usedPriceMinor = parseMinorUnits(usedPrice)
                    val yearsValue = usedYears.takeIf { it.isNotBlank() }?.toDoubleOrNull()
                    val manufactureValue = usedManufactureYear.takeIf { it.isNotBlank() }?.toIntOrNull()
                    val validUsedCondition = isAllowedUsedCondition(usedCondition)
                    val validUsedCategory = isAllowedUsedCategory(usedCategory)
                    val validUsedYears = isValidUsageYears(yearsValue)
                    val validManufactureYear = isValidManufactureYear(manufactureValue, java.time.Year.now().value)
                    Button(enabled = !busy && isValidBoundedText(usedTitle, 3, 240) && usedPriceMinor != null && usedPriceMinor >= 0 && validUsedCondition && validUsedCategory && validUsedYears && validManufactureYear && usedDescription.length <= 5000 && usedMediaIds.length() <= 8, onClick = { scope.launch {
                        val defectArray = try { if (usedDefects.isBlank()) JSONArray() else JSONArray(usedDefects) } catch (_: Exception) { null }
                        val defectsValid = defectArray != null && (0 until defectArray.length()).all { defectArray.opt(it) is String } &&
                            areValidUsedDefects((0 until defectArray.length()).map { defectArray.optString(it) })
                        if (!defectsValid) { status = "العيوب يجب أن تكون قائمة JSON من نصوص قصيرة وصحيحة." } else {
                            busy = true
                            try {
                                val r = withContext(Dispatchers.IO) { ApiClient.createUsedListing(context, usedTitle.trim(), usedCategory, usedCondition, usedPriceMinor!!, "USD", usedDescription.trim(), yearsValue, manufactureValue, defectArray!!, usedMediaIds) }
                                val listingWasCreated = r.ok || r.body.contains("Listing created but its media references could not be resolved") ||
                                    (r.body.startsWith("Listing ") && r.body.contains(" was created, but media "))
                                status = when {
                                    r.ok -> "تم نشر إعلان المستعمل."
                                    listingWasCreated -> "تم إنشاء الإعلان، لكن تعذر ربط بعض الصور. حدّث القائمة ولا تعاود إرسال الإعلان. التفاصيل: ${r.errorText(language)}"
                                    else -> "تعذر النشر: ${r.errorText(language)}"
                                }
                                if (listingWasCreated) { usedTitle = ""; usedDescription = ""; usedPrice = ""; usedMediaIds = JSONArray(); loadAll() }
                            } catch (cancel: CancellationException) { throw cancel } catch (error: Exception) { status = "تعذر نشر الإعلان: ${error.message}" }
                            finally { busy = false }
                        }
                    } }, modifier = Modifier.fillMaxWidth()) { Text("نشر منتج مستعمل") }
                }
                items(used.length()) { i ->
                    val p = used.optJSONObject(i) ?: JSONObject()
                    Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                        Text(p.optString("title"), fontWeight = FontWeight.Bold)
                        Text("${p.optString("condition_code")} • ${p.optLong("price_minor") / 100.0} ${p.optString("currency")}")
                        Text("${p.optString("category_code")} • ${p.optString("description")}", style = MaterialTheme.typography.bodySmall)
                        val media = p.optJSONArray("media") ?: JSONArray()
                        if (media.length() > 0) UsedListingMedia(media.optJSONObject(0)?.optString("media_id") ?: media.optString(0))
                        val defects = p.optJSONArray("defects") ?: JSONArray()
                        if (defects.length() > 0) Text("${uiText(language, "العيوب", "Defects", "کێشەکان")}: ${(0 until defects.length()).joinToString("، ") { defects.optString(it) }}", style = MaterialTheme.typography.bodySmall)
                    } }
                }
            }
            "auctions" -> {
                item { Text("المزادات", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
                item { Text("تُقبل المزايدات وفق الحد الأدنى والوقت وحماية التكرار من الخادم. يلزم وجود مزاد مرتبط بمنتجك أو إعلانك لإنشاء مزاد.", style = MaterialTheme.typography.bodySmall) }
                item {
                    Text("إنشاء مزاد لإعلان مستعمل تملكه", fontWeight = FontWeight.Bold)
                    OutlinedTextField(auctionTitle, { auctionTitle = it }, label = { Text("عنوان المزاد") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(auctionUsedId, { auctionUsedId = it }, label = { Text("معرّف إعلانك في سوق المستعمل") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(auctionStartPrice, { auctionStartPrice = it }, label = { Text("السعر الابتدائي بالدولار") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(auctionIncrement, { auctionIncrement = it }, label = { Text("أقل زيادة بالدولار") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(auctionStartsAt, { auctionStartsAt = it }, label = { Text(uiText(language, "البداية ISO-8601 UTC", "Start ISO-8601 UTC", "دەستپێک ISO-8601 UTC")) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(auctionEndsAt, { auctionEndsAt = it }, label = { Text(uiText(language, "النهاية ISO-8601 UTC", "End ISO-8601 UTC", "کۆتایی ISO-8601 UTC")) }, modifier = Modifier.fillMaxWidth())
                    val startMinor = parseMinorUnits(auctionStartPrice)
                    val incrementMinor = parseMinorUnits(auctionIncrement)
                    val auctionTimesValid = isValidFutureInstantRange(auctionStartsAt, auctionEndsAt)
                    Button(enabled = !busy && auctionTitle.trim().length in 3..240 && isUuid(auctionUsedId) && startMinor != null && startMinor >= 0 && incrementMinor != null && incrementMinor > 0 && auctionTimesValid, onClick = { scope.launch {
                        busy = true
                        try {
                            val r = withContext(Dispatchers.IO) { ApiClient.createAuction(context, auctionTitle.trim(), startMinor!!, incrementMinor!!, "USD", Instant.parse(auctionStartsAt.trim()).toString(), Instant.parse(auctionEndsAt.trim()).toString(), usedListingId = auctionUsedId.trim()) }
                            status = if (r.ok) "تم إنشاء المزاد." else "تعذر إنشاء المزاد: ${r.errorText(language)}"
                            if (r.ok) { auctionTitle = ""; auctionUsedId = ""; auctionStartPrice = ""; loadAll() }
                        } catch (cancel: CancellationException) { throw cancel } catch (error: Exception) { status = "تحقق من السعر ووقت بداية ونهاية المزاد: ${error.message}" }
                        finally { busy = false }
                    } }, modifier = Modifier.fillMaxWidth()) { Text("إنشاء المزاد") }
                    Divider(Modifier.padding(vertical = 8.dp))
                    OutlinedTextField(auctionId, { auctionId = it }, label = { Text("معرّف المزاد للمزايدة") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(bidAmount, { bidAmount = it }, label = { Text("قيمة المزايدة بالدولار") }, modifier = Modifier.fillMaxWidth())
                    val bidMinor = parseMinorUnits(bidAmount)
                    val selectedAuction = (0 until auctions.length()).mapNotNull { auctions.optJSONObject(it) }
                        .firstOrNull { it.optString("id") == auctionId.trim() }
                    val bidMeetsServerMinimum = selectedAuction != null && bidMinor != null &&
                        isAuctionAcceptingBids(selectedAuction.optString("status"), selectedAuction.optString("starts_at"), selectedAuction.optString("ends_at")) &&
                        isValidAuctionBid(bidMinor, selectedAuction.optLong("current_price_minor", -1L), selectedAuction.optLong("min_increment_minor", -1L))
                    val bidKey = remember(auctionId, bidAmount) { UUID.randomUUID().toString() }
                    if (isUuid(auctionId) && selectedAuction == null) {
                        Text("اختر مزاداً متاحاً من القائمة حتى نتحقق من الحد الأدنى للمزايدة.", style = MaterialTheme.typography.bodySmall)
                    } else if (selectedAuction != null && !isAuctionAcceptingBids(selectedAuction.optString("status"), selectedAuction.optString("starts_at"), selectedAuction.optString("ends_at"))) {
                        Text("هذا المزاد لم يبدأ بعد أو انتهى أو لم يعد يقبل المزايدات.", style = MaterialTheme.typography.bodySmall)
                    } else if (selectedAuction != null && bidMinor != null && !bidMeetsServerMinimum) {
                        Text("المزايدة يجب أن تساوي السعر الحالي مضافاً إليه الحد الأدنى للزيادة على الأقل.", style = MaterialTheme.typography.bodySmall)
                    }
                    Button(enabled = !busy && isUuid(auctionId) && bidMeetsServerMinimum, onClick = { scope.launch {
                        busy = true
                        try {
                            val r = withContext(Dispatchers.IO) { ApiClient.bidAuction(context, auctionId.trim(), bidMinor!!, bidKey) }
                            status = if (r.ok) "تم تسجيل المزايدة." else "رفض الخادم المزايدة: ${r.errorText(language)}"
                            if (r.ok) { bidAmount = ""; loadAll() }
                        } catch (cancel: CancellationException) { throw cancel } catch (error: Exception) { status = "تعذر إرسال المزايدة: ${error.message}" }
                        finally { busy = false }
                    } }, modifier = Modifier.fillMaxWidth()) { Text("تقديم مزايدة") }
                }
                items(auctions.length()) { i -> val a = auctions.optJSONObject(i) ?: JSONObject(); Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) { Text(a.optString("title"), fontWeight = FontWeight.Bold); Text("${uiText(language, "السعر الحالي", "Current price", "نرخی ئێستا")}: ${a.optLong("current_price_minor") / 100.0} ${a.optString("currency")} • ${a.optString("status")}"); Text("${uiText(language, "ينتهي", "Ends", "کۆتایی دێت")}: ${a.optString("ends_at")}"); Text("${a.optInt("top_bid_count")} ${uiText(language, "مزايدات", "bids", "پێشکەش")}"); TextButton(onClick = { auctionId = a.optString("id") }) { Text(uiText(language, "اختيار هذا المزاد", "Choose this auction", "هەڵبژاردنی ئەم پێشبڕکێیە")) } } } }
            }
            "trust" -> {
                item { Text("مركز الثقة والتوثيق", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
                item { Text("طلبات التوثيق تُرسل للمراجعة البشرية. شارة التوثيق لا تُمنح بمجرد إرسال الطلب.", style = MaterialTheme.typography.bodySmall) }
                item { SimpleDataCard("حالة التوثيق الحالية", verificationStatus.optString("status", if (verificationStatus.optBoolean("is_verified")) "approved" else "لا يوجد طلب معتمد"), verificationStatus.optString("reviewer_note")) }
                item { OutlinedTextField(verifyType, { verifyType = it }, label = { Text(uiText(language, "النوع: identity / creator / professional", "Type: identity / creator / professional", "جۆر: identity / creator / professional")) }, modifier = Modifier.fillMaxWidth()); OutlinedTextField(evidence, { evidence = it }, label = { Text(uiText(language, "بيانات الإثبات بصيغة JSON", "Evidence data as JSON", "زانیاری بەڵگە بە شێوەی JSON")) }, modifier = Modifier.fillMaxWidth(), minLines = 3); Button(enabled = !busy && verifyType in setOf("identity", "creator", "professional") && evidence.isNotBlank() && evidence.length <= 12000, onClick = { scope.launch { val parsed = try { JSONObject(evidence) } catch (_: Exception) { null }; if (parsed == null || parsed.length() == 0) { status = uiText(language, "بيانات الإثبات يجب أن تكون كائن JSON غير فارغ.", "Evidence must be a non-empty JSON object.", "بەڵگە دەبێت بژاردەیەکی JSON ی نەبەتاڵ بێت.") } else { busy = true; try { val r = withContext(Dispatchers.IO) { ApiClient.submitVerification(context, verifyType, parsed) }; status = if (r.ok) uiText(language, "تم إرسال طلب التوثيق للمراجعة.", "Verification request sent for review.", "داواکاری پشتڕاستکردنەوە بۆ پێداچوونەوە نێردرا.") else uiText(language, "تعذر إرسال الطلب: ${r.errorText(language)}", "Could not send the request: ${r.errorText(language)}", "ناتوانرێت داواکاری بنێردرێت: ${r.errorText(language)}") } catch (cancel: CancellationException) { throw cancel } catch (error: Exception) { status = uiText(language, "تعذر إرسال طلب التوثيق: ${error.message}", "Could not send the verification request: ${error.message}", "ناتوانرێت داواکاری پشتڕاستکردنەوە بنێردرێت: ${error.message}") } finally { busy = false } } } }, modifier = Modifier.fillMaxWidth()) { Text(uiText(language, "إرسال طلب التوثيق", "Submit verification request", "ناردنی داواکاری پشتڕاستکردنەوە")) } }
                item { Text("فتح نزاع / بلاغ ثقة", fontWeight = FontWeight.Bold) }
                item {
                    OutlinedTextField(caseTargetType, { caseTargetType = it }, label = { Text(uiText(language, "نوع الهدف: user / store / product / order / repair / auction / message", "Target type: user / store / product / order / repair / auction / message", "جۆری ئامانج: user / store / product / order / repair / auction / message")) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(caseTargetId, { caseTargetId = it }, label = { Text(uiText(language, "معرّف الهدف UUID", "Target UUID", "ئامانجی UUID")) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(caseType, { caseType = it }, label = { Text(uiText(language, "نوع الحالة: fraud / counterfeit / non_delivery / payment / harassment / unsafe / other", "Case type: fraud / counterfeit / non_delivery / payment / harassment / unsafe / other", "جۆری کەیس: fraud / counterfeit / non_delivery / payment / harassment / unsafe / other")) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(caseDescription, { caseDescription = it }, label = { Text("شرح المشكلة") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                    Button(enabled = !busy && caseTargetType in setOf("user", "store", "product", "order", "repair", "auction", "message") && isUuid(caseTargetId) && caseType in setOf("fraud", "counterfeit", "non_delivery", "payment", "harassment", "unsafe", "other") && caseDescription.trim().length in 3..3000, onClick = { scope.launch { busy = true; try { val r = withContext(Dispatchers.IO) { ApiClient.submitTrustCase(context, caseTargetType, caseTargetId.trim(), caseType, caseDescription.trim()) }; status = if (r.ok) "تم تسجيل البلاغ وإرساله للمراجعة." else "تعذر تسجيل البلاغ: ${r.errorText(language)}" } catch (cancel: CancellationException) { throw cancel } catch (error: Exception) { status = "تعذر إرسال البلاغ: ${error.message}" } finally { busy = false } } }, modifier = Modifier.fillMaxWidth()) { Text("إرسال بلاغ الثقة") }
                }
                item { Text("طلب الانضمام كتاجر", fontWeight = FontWeight.Bold) }
                item {
                    Text(uiText(language, "طلب التاجر لا يمنح صلاحيات تلقائياً. الإدارة تراجع الطلب من النظام الإداري المستقل GLOBAL SOUQ CONTROL.", "A merchant request grants no automatic powers. The administration reviews requests from the independent GLOBAL SOUQ CONTROL admin system.", "داواکاری بازرگان مۆڵەتی خۆکار نادات. بەڕێوەبردن داواکارییەکە لە سیستەمی بەڕێوەبردنی سەربەخۆی GLOBAL SOUQ CONTROL دەپشکنێت."), style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(legalName, { legalName = it }, label = { Text("الاسم القانوني / اسم صاحب النشاط") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(businessStoreName, { businessStoreName = it }, label = { Text("اسم المتجر المطلوب") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(businessType, { businessType = it }, label = { Text(uiText(language, "نوع المتجر: retail / repair", "Store type: retail / repair", "جۆری فرۆشگا: retail / repair")) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(businessCountryId, { businessCountryId = it }, label = { Text(uiText(language, "معرّف الدولة UUID", "Country UUID", "وڵاتی UUID")) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(businessPhone, { businessPhone = it }, label = { Text(uiText(language, "رقم التواصل بصيغة دولية +34...", "Contact phone in international format +34...", "ژمارەی پەیوەندی بە شێوەی نێودەوڵەتی +34...")) }, modifier = Modifier.fillMaxWidth())
                    Button(enabled = !busy && legalName.trim().length in 2..160 && businessStoreName.trim().length in 2..120 && isUuid(businessCountryId) && businessType in setOf("retail", "repair") && (businessPhone.isBlank() || businessPhone.matches(Regex("^\\+[1-9][0-9]{7,14}$"))), onClick = { scope.launch { busy = true; try { val payload = JSONObject().put("legal_name", legalName.trim()).put("country_id", businessCountryId.trim()).put("store_name", businessStoreName.trim()).put("store_type", businessType.trim()); if (businessPhone.isNotBlank()) payload.put("contact_phone", businessPhone.trim()); val r = withContext(Dispatchers.IO) { ApiClient.submitBusinessApplication(context, payload) }; status = if (r.ok) "تم إرسال طلب التاجر. انتظر مراجعة الإدارة." else "تعذر إرسال طلب التاجر: ${r.errorText(language)}" } catch (cancel: CancellationException) { throw cancel } catch (error: Exception) { status = "تعذر إرسال طلب التاجر: ${error.message}" } finally { busy = false } } }, modifier = Modifier.fillMaxWidth()) { Text("إرسال طلب التحول إلى تاجر") }
                }
            }
            "identity" -> {
                item { Text("بطاقتي الرقمية", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
                item { Button(enabled = !busy, onClick = { scope.launch { busy = true; try { val r = withContext(Dispatchers.IO) { ApiClient.digitalIdentityCard(context) }; if (r.ok) identity = jsonObject(r.body) else status = "تعذر تحديث البطاقة: ${r.errorText(language)}" } catch (cancel: CancellationException) { throw cancel } catch (error: Exception) { status = "تعذر تحديث البطاقة: ${error.message}" } finally { busy = false } } }, modifier = Modifier.fillMaxWidth()) { Text("تحديث البطاقة") } }
                item {
                    val badges = identity.optJSONArray("badges") ?: JSONArray()
                    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) { Column(Modifier.padding(18.dp)) {
                        Text(identity.optString("display_name", identity.optString("username", "مستخدم GLOBAL SOUQ")), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text("@${identity.optString("username")}")
                        Text("${uiText(language, "المتابعون", "Followers", "شوێنکەوتووان")}: ${identity.optInt("followers")} • ${uiText(language, "يتابع", "Following", "شوێنکەوتن")}: ${identity.optInt("following")}")
                        Text("${uiText(language, "الشارات المعتمدة", "Verified badges", "نیشانە پشتڕاستکراوەکان")}: ${badges.length()}")
                        (0 until badges.length()).forEach { i -> Text("✓ ${badges.optJSONObject(i)?.optString("type")} — ${badges.optJSONObject(i)?.optString("status")}") }
                        if (identity.optBoolean("is_private")) Text("هذا الحساب خاص؛ تفاصيل البطاقة محجوبة لغير المصرح لهم.")
                        TextButton(onClick = {
                            val badgeText = (0 until badges.length()).joinToString("، ") { badges.optJSONObject(it)?.optString("type").orEmpty() }
                            val shareText = "GLOBAL SOUQ — ${identity.optString("display_name", identity.optString("username"))} (@${identity.optString("username")})\nالشارات المعتمدة: $badgeText"
                            try { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareText), "مشاركة بطاقة الهوية")) } catch (_: Exception) { status = "تعذرت مشاركة البطاقة." }
                        }) { Icon(Icons.Default.Share, null); Text("مشاركة البطاقة") }
                    } }
                }
            }
            "digest" -> {
                item { Text("موجز اليوم", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
                DigestSection("المنتجات الأكثر مشاهدة", digest.optJSONArray("top_products")) { it.optString("title") to "${it.optInt("views")} مشاهدة" }
                DigestSection("الفيديوهات الرائجة", digest.optJSONArray("trending_reels")) { it.optString("caption") to "${it.optInt("views")} مشاهدة" }
                DigestSection("المتاجر الصاعدة", digest.optJSONArray("rising_stores")) { it.optString("name") to "${it.optInt("views_7d")} مشاهدة خلال 7 أيام" }
                DigestSection("الفرص الجديدة", digest.optJSONArray("opportunities")) { it.optString("title") to it.optString("description") }
            }
            "follows" -> {
                item { Text("المتابعة الذكية", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
                item { Text("يمكن متابعة فئة أو متجر أو شخص. أدخل المعرّف الذي حصلت عليه من صفحة العنصر.", style = MaterialTheme.typography.bodySmall) }
                item { OutlinedTextField(followType, { followType = it }, label = { Text("النوع: category / store / person") }, modifier = Modifier.fillMaxWidth()); OutlinedTextField(followId, { followId = it }, label = { Text("معرّف العنصر UUID") }, modifier = Modifier.fillMaxWidth()); Button(enabled = !busy && followType in setOf("category", "store", "person") && isUuid(followId), onClick = { scope.launch { busy = true; try { val r = withContext(Dispatchers.IO) { ApiClient.followInterest(context, followType, followId.trim(), true) }; status = if (r.ok) uiText(language, "تمت إضافة المتابعة.", "Follow added.", "شوێنکەوتن زیادکرا.") else uiText(language, "تعذرت المتابعة: ${r.errorText(language)}", "Could not follow: ${r.errorText(language)}", "ناتوانرێت شوێنکەوت بکرێت: ${r.errorText(language)}"); if (r.ok) loadAll() } catch (cancel: CancellationException) { throw cancel } catch (error: Exception) { status = uiText(language, "تعذرت المتابعة: ${error.message}", "Could not follow: ${error.message}", "ناتوانرێت شوێنکەوت بکرێت: ${error.message}") } finally { busy = false } } }, modifier = Modifier.fillMaxWidth()) { Text(uiText(language, "متابعة", "Follow", "شوێنکەوتن")) } }
                items(follows.length()) { i ->
                    val f = follows.optJSONObject(i) ?: JSONObject()
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(f.optString("target_type"), fontWeight = FontWeight.Bold)
                                Text(f.optString("target_id"), style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton(enabled = !busy, onClick = {
                                scope.launch {
                                    val type = f.optString("target_type")
                                    val id = f.optString("target_id")
                                    if (type !in setOf("category", "store", "person") || !isUuid(id)) {
                                        status = "بيانات المتابعة غير صالحة؛ لم يتم إرسال الطلب."
                                    } else {
                                        busy = true
                                        try {
                                            val r = withContext(Dispatchers.IO) { ApiClient.followInterest(context, type, id, false) }
                                            status = if (r.ok) "تم إلغاء المتابعة." else "تعذر إلغاء المتابعة: ${r.errorText(language)}"
                                            if (r.ok) loadAll()
                                        } catch (cancel: CancellationException) { throw cancel } catch (error: Exception) { status = "تعذر إلغاء المتابعة: ${error.message}" }
                                        finally { busy = false }
                                    }
                                }
                            }) { Text("إلغاء") }
                        }
                    }
                }
            }
            "map" -> {
                item { Text(uiText(language, "خريطة GLOBAL SOUQ", "GLOBAL SOUQ map", "نەخشەی GLOBAL SOUQ"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
                item { Text("لن نطلب الموقع إلا بعد ضغطك. الإحداثيات تستخدم للبحث القريب ولا تُعرض على ملفك الشخصي.", style = MaterialTheme.typography.bodySmall) }
                if (locationConsent) item { Text("موافقة الموقع مفعّلة مؤقتاً أو تعذر تأكيد إيقافها؛ استخدم زر إيقاف الموافقة إذا استمر التنبيه.", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }
                item { Button(enabled = !busy, onClick = { locationPermission.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)) }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.MyLocation, null); Text("السماح لمرة البحث عن الأماكن القريبة") } }
                item { TextButton(enabled = !busy, onClick = { scope.launch {
                    busy = true
                    try {
                        val r = withContext(Dispatchers.IO) { ApiClient.setLocationConsent(context, false) }
                        if (r.ok) { locationConsent = false; nearby = JSONArray(); status = "تم إيقاف موافقة استخدام الموقع ومسح النتائج." }
                        else status = "تعذر تأكيد إيقاف الموافقة لدى الخادم: ${r.errorText(language)}"
                    } catch (cancel: CancellationException) { throw cancel } catch (error: Exception) { status = "تعذر إيقاف موافقة الموقع: ${error.message}" }
                    finally { busy = false }
                } }) { Text("إيقاف موافقة الموقع ومسح النتائج") } }
                items(nearby.length()) { i -> val p = nearby.optJSONObject(i) ?: JSONObject(); Card(Modifier.fillMaxWidth()) { Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(p.optString("name"), fontWeight = FontWeight.Bold); Text("${p.optString("store_type")} • ${p.optInt("distance_m")} ${uiText(language, "متر", "m", "م")}") }; TextButton(onClick = { val uri = Uri.parse("geo:${p.optDouble("latitude")},${p.optDouble("longitude")}?q=${p.optDouble("latitude")},${p.optDouble("longitude")}(${Uri.encode(p.optString("name"))})"); try { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) } catch (_: Exception) { status = uiText(language, "لا يوجد تطبيق خرائط مثبت.", "No maps app is installed.", "هیچ ئەپێکی نەخشە دانەمەزراوە.") } }) { Text(uiText(language, "افتح الخريطة", "Open map", "کردنی نەخشە")) } } } }
            }
            "opportunities" -> {
                item { Text("مركز الفرص", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
                item { Text("إنشاء فرص المتاجر يتطلب عضوية مالك أو مدير متجر. فرص التعاون لها قواعد مختلفة حسب الخادم.", style = MaterialTheme.typography.bodySmall) }
                item {
                    OutlinedTextField(opportunityType, { opportunityType = it }, label = { Text("merchant_offer / limited_discount / new_arrival / new_service / collaboration") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(opportunityTitle, { opportunityTitle = it }, label = { Text("عنوان الفرصة") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(opportunityDescription, { opportunityDescription = it }, label = { Text("التفاصيل") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                    OutlinedTextField(opportunityStoreId, { opportunityStoreId = it }, label = { Text(uiText(language, "معرّف المتجر UUID (مطلوب للعروض التجارية)", "Store UUID (required for merchant offers)", "فرۆشگای UUID (بۆ پێشنیارە بازرگانییەکان پێویستە)") }, modifier = Modifier.fillMaxWidth())
                    Button(enabled = !busy && opportunityType in setOf("merchant_offer", "limited_discount", "new_arrival", "new_service", "collaboration") && opportunityTitle.trim().length in 3..200 && opportunityDescription.length <= 2000 && (opportunityType == "collaboration" || isUuid(opportunityStoreId)) && (opportunityStoreId.isBlank() || isUuid(opportunityStoreId)), onClick = { scope.launch { busy = true; try { val store = opportunityStoreId.trim().takeIf { it.isNotBlank() }; val r = withContext(Dispatchers.IO) { ApiClient.createOpportunity(context, opportunityType, opportunityTitle.trim(), opportunityDescription.trim(), storeId = store) }; status = if (r.ok) "تم نشر الفرصة." else "رفض الخادم إنشاء الفرصة: ${r.errorText(language)}"; if (r.ok) { opportunityTitle = ""; loadAll() } } catch (cancel: CancellationException) { throw cancel } catch (error: Exception) { status = "تعذر نشر الفرصة: ${error.message}" } finally { busy = false } } }, modifier = Modifier.fillMaxWidth()) { Text("نشر فرصة") }
                }
                items(opportunities.length()) { i -> val o = opportunities.optJSONObject(i) ?: JSONObject(); SimpleDataCard(o.optString("title"), o.optString("opportunity_type"), o.optString("description")) }
            }
        }
    }
}

@Composable private fun UsedListingMedia(mediaId: String) {
    val context = LocalContext.current
    var imageUrl by remember(mediaId) { mutableStateOf("") }
    LaunchedEffect(mediaId) {
        if (mediaId.isNotBlank()) {
            try {
                val signed = withContext(Dispatchers.IO) { ApiClient.signMedia(context, mediaId, true) }
                if (signed.ok) {
                    val payload = JSONObject(signed.body)
                    val path = payload.optString("thumbnail_url").ifBlank { payload.optString("download_url") }
                    if (path.startsWith("https://") || path.startsWith("http://")) imageUrl = path
                    else if (path.startsWith("/")) imageUrl = ApiClient.baseUrl(context).trimEnd('/') + path
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) { imageUrl = "" }
        }
    }
    if (imageUrl.startsWith("http")) AsyncImage(model = imageUrl, contentDescription = "صورة المنتج المستعمل", modifier = Modifier.fillMaxWidth().height(190.dp), contentScale = ContentScale.Crop)
}

@Composable private fun SimpleDataCard(title: String, subtitle: String, detail: String) {
    Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) { Text(title.ifBlank { "عنصر" }, fontWeight = FontWeight.Bold); Text(subtitle, style = MaterialTheme.typography.bodyMedium); if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodySmall) } }
}

private fun LazyListScope.DigestSection(title: String, data: JSONArray?, line: (JSONObject) -> Pair<String, String>) {
    val list = data ?: JSONArray()
    item { Text(title, fontWeight = FontWeight.Bold) }
    items(list.length()) { i -> val obj = list.optJSONObject(i) ?: JSONObject(); val pair = line(obj); SimpleDataCard(pair.first, pair.second, "") }
}

private fun jsonArray(raw: String): JSONArray = try { JSONArray(raw) } catch (_: Exception) { try { JSONObject(raw).optJSONArray("data") ?: JSONArray() } catch (_: Exception) { JSONArray() } }
private fun jsonObject(raw: String): JSONObject = try { JSONObject(raw) } catch (_: Exception) { JSONObject() }


private fun serviceSectionIcon(key: String) = when (key) {
    "assistant" -> Icons.Default.SmartToy
    "used" -> Icons.Default.Recycling
    "auctions" -> Icons.Default.Gavel
    "trust" -> Icons.Default.VerifiedUser
    "identity" -> Icons.Default.Badge
    "digest" -> Icons.Default.Today
    "follows" -> Icons.Default.Favorite
    "map" -> Icons.Default.Place
    "opportunities" -> Icons.Default.LocalOffer
    else -> Icons.Default.Explore
}

