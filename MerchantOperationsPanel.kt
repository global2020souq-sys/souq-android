package com.globalsouq.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private enum class MerchantOpsTab(val title: String) {
    APPLICATION("طلب حساب تجاري"), STORE("إنشاء متجر"), STAFF("الموظفون"), ORDERS("الطلبات والمبيعات")
}

@Composable
fun MerchantOperationsPanel(storeId: String, stores: JSONArray, onStoresChanged: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(MerchantOpsTab.APPLICATION) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var countries by remember { mutableStateOf(JSONArray()) }
    LaunchedEffect(Unit) {
        val result = withContext(Dispatchers.IO) { ApiClient.countries(context) }
        if (result.ok) try { countries = JSONObject(result.body).optJSONArray("data") ?: JSONArray() } catch (_: Exception) { countries = JSONArray() }
    }

    var legalName by remember { mutableStateOf("") }
    var registration by remember { mutableStateOf("") }
    var taxNumber by remember { mutableStateOf("") }
    var countryId by remember { mutableStateOf("") }
    var applicationStoreName by remember { mutableStateOf("") }
    var applicationStoreType by remember { mutableStateOf("retail") }
    var contactPhone by remember { mutableStateOf("") }
    var applicantNote by remember { mutableStateOf("") }

    var newStoreName by remember { mutableStateOf("") }
    var newStoreSlug by remember { mutableStateOf("") }
    var newStoreType by remember { mutableStateOf("retail") }
    var newStoreCountryId by remember { mutableStateOf("") }

    var staff by remember { mutableStateOf(JSONObject()) }
    var staffEmail by remember { mutableStateOf("") }
    var staffPhone by remember { mutableStateOf("") }
    var staffRole by remember { mutableStateOf("catalog_manager") }
    var acceptToken by remember { mutableStateOf("") }

    var orders by remember { mutableStateOf(JSONArray()) }
    var carrier by remember { mutableStateOf("") }
    var trackingNumber by remember { mutableStateOf("") }
    var trackingUrl by remember { mutableStateOf("") }
    var labelCreatedOrderIds by remember { mutableStateOf(setOf<String>()) }

    fun loadStaff() {
        if (storeId.isBlank()) return
        scope.launch {
            busy = true
            val result = withContext(Dispatchers.IO) { ApiClient.merchantStaff(context, storeId) }
            staff = if (result.ok) try { JSONObject(result.body) } catch (_: Exception) { JSONObject() } else JSONObject()
            message = if (result.ok) "تم تحديث قائمة الموظفين." else "تعذر تحميل الموظفين: ${result.errorText("ar")}"
            busy = false
        }
    }
    fun loadOrders() {
        scope.launch {
            busy = true
            val result = withContext(Dispatchers.IO) { ApiClient.merchantOrders(context) }
            orders = if (result.ok) try { JSONArray(result.body) } catch (_: Exception) { JSONArray() } else JSONArray()
            message = if (result.ok) "تم تحديث الطلبات." else "تعذر تحميل الطلبات: ${result.errorText("ar")}"
            busy = false
        }
    }

    Card(Modifier.fillMaxWidth(), shape = SouqShapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SouqPageHeader(
                title = "عمليات التاجر",
                subtitle = "إدارة التسجيل والمتاجر والموظفين والطلبات من مساحة واحدة.",
                eyebrow = "MERCHANT OPERATIONS"
            )
            ScrollableTabRow(selectedTabIndex = MerchantOpsTab.values().indexOf(tab), edgePadding = 0.dp, containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.primary) {
                MerchantOpsTab.values().forEach { item ->
                    Tab(selected = tab == item, onClick = { tab = item; message = ""; if (item == MerchantOpsTab.STAFF) loadStaff(); if (item == MerchantOpsTab.ORDERS) loadOrders() }, text = { Text(item.title) })
                }
            }
            when (tab) {
                MerchantOpsTab.APPLICATION -> {
                    SouqSectionHeader("طلب حساب تجاري", "أرسل بيانات نشاطك لمراجعتها قبل تفعيل صلاحيات التاجر.")
                    OutlinedTextField(legalName, { legalName = it }, Modifier.fillMaxWidth(), label = { Text("الاسم القانوني للنشاط") }, singleLine = true)
                    OutlinedTextField(registration, { registration = it }, Modifier.fillMaxWidth(), label = { Text("رقم التسجيل (اختياري)") }, singleLine = true)
                    OutlinedTextField(taxNumber, { taxNumber = it }, Modifier.fillMaxWidth(), label = { Text("الرقم الضريبي (اختياري)") }, singleLine = true)
                    CountryPicker(countries, countryId, "بلد تسجيل النشاط") { countryId = it; newStoreCountryId = it }
                    OutlinedTextField(applicationStoreName, { applicationStoreName = it }, Modifier.fillMaxWidth(), label = { Text("اسم المتجر المقترح") }, singleLine = true)
                    StoreTypeSelector(applicationStoreType) { applicationStoreType = it }
                    OutlinedTextField(contactPhone, { contactPhone = it }, Modifier.fillMaxWidth(), label = { Text("هاتف التواصل الدولي") }, singleLine = true)
                    OutlinedTextField(applicantNote, { applicantNote = it }, Modifier.fillMaxWidth(), label = { Text("ملاحظات إضافية") }, minLines = 2)
                    Button(enabled = !busy && legalName.trim().length in 2..200 && applicationStoreName.trim().length in 2..160 && isUuidText(countryId) && (contactPhone.isBlank() || contactPhone.matches(Regex("^\\+[1-9][0-9]{6,14}$"))) && applicantNote.length <= 1000, onClick = {
                        scope.launch {
                            busy = true
                            val result = withContext(Dispatchers.IO) { ApiClient.submitMerchantBusinessApplication(context, legalName, registration, taxNumber, countryId, applicationStoreName, applicationStoreType, contactPhone, applicantNote) }
                            message = if (result.ok) "تم إرسال طلب الحساب التجاري بنجاح. رقم الطلب: ${JSONObject(result.body).optString("id")}" else "تعذر تقديم الطلب: ${result.errorText("ar")}"
                            busy = false
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "جارٍ الإرسال…" else "إرسال طلب الحساب التجاري") }
                }
                MerchantOpsTab.STORE -> {
                    SouqSectionHeader("إنشاء متجر جديد", "أنشئ مساحة مستقلة لمنتجاتك ومبيعاتك بعد اعتماد الحساب التجاري.")
                    Text("إنشاء المتجر يتطلب حساب تاجر معتمداً؛ تقديم طلب الحساب التجاري وحده لا يمنح صلاحية الإنشاء.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(newStoreName, { newStoreName = it; if (newStoreSlug.isBlank()) newStoreSlug = slugify(it) }, Modifier.fillMaxWidth(), label = { Text("اسم المتجر") }, singleLine = true)
                    OutlinedTextField(newStoreSlug, { newStoreSlug = slugify(it) }, Modifier.fillMaxWidth(), label = { Text("معرّف المتجر (slug)") }, singleLine = true)
                    StoreTypeSelector(newStoreType) { newStoreType = it }
                    CountryPicker(countries, newStoreCountryId, "بلد المتجر") { newStoreCountryId = it }
                    Button(enabled = !busy && newStoreName.trim().length in 2..160 && newStoreSlug.matches(Regex("[a-z0-9]+(?:-[a-z0-9]+)*")) && isUuidText(newStoreCountryId), onClick = {
                        scope.launch {
                            busy = true
                            val result = withContext(Dispatchers.IO) { ApiClient.createMerchantStoreValidated(context, newStoreName, newStoreSlug, newStoreType, newStoreCountryId) }
                            message = if (result.ok) "تم إنشاء المتجر. حدّث قائمة المتاجر لإظهاره." else "تعذر إنشاء المتجر: ${result.errorText("ar")}"
                            busy = false
                            if (result.ok) onStoresChanged()
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("إنشاء المتجر") }
                    if (stores.length() > 0) {
                        HorizontalDivider()
                        Text("متاجري وحالة كل متجر", fontWeight = FontWeight.SemiBold)
                        (0 until stores.length()).forEach { index ->
                            val store = stores.optJSONObject(index) ?: JSONObject()
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(10.dp)) {
                                    Text(store.optString("name"), fontWeight = FontWeight.SemiBold)
                                    Text("${store.optString("store_type")} • الموافقة: ${store.optString("approval_status")} • التوثيق: ${store.optString("verification_status")} • الدور: ${staffRoleLabel(store.optString("member_role"))}", style = MaterialTheme.typography.bodySmall)
                                    Text("${store.optString("slug")} • ${store.optString("store_id")}", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
                MerchantOpsTab.STAFF -> {
                    SouqSectionHeader("فريق المتجر", "أرسل الدعوات وحدد صلاحيات كل عضو وتابع حالة الدعوات.")
                    if (storeId.isBlank()) Text("اختر متجراً معتمداً لإدارة الموظفين.") else {
                        OutlinedTextField(staffEmail, { staffEmail = it; if (it.isNotBlank()) staffPhone = "" }, Modifier.fillMaxWidth(), label = { Text("البريد الإلكتروني للموظف") }, singleLine = true)
                        OutlinedTextField(staffPhone, { staffPhone = it; if (it.isNotBlank()) staffEmail = "" }, Modifier.fillMaxWidth(), label = { Text("أو الهاتف الدولي") }, singleLine = true)
                        var roleExpanded by remember { mutableStateOf(false) }
                        Box {
                            OutlinedButton(onClick = { roleExpanded = true }, modifier = Modifier.fillMaxWidth()) { Text("الدور: ${staffRoleLabel(staffRole)}") }
                            DropdownMenu(expanded = roleExpanded, onDismissRequest = { roleExpanded = false }) {
                                listOf("manager", "catalog_manager", "inventory_manager", "support").forEach { role -> DropdownMenuItem(text = { Text(staffRoleLabel(role)) }, onClick = { staffRole = role; roleExpanded = false }) }
                            }
                        }
                        Button(enabled = !busy && ((staffEmail.matches(Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) && staffPhone.isBlank()) || (staffPhone.matches(Regex("^\\+[1-9][0-9]{6,14}$")) && staffEmail.isBlank())) && storeId.isNotBlank(), onClick = {
                            scope.launch {
                                busy = true
                                val result = withContext(Dispatchers.IO) { ApiClient.inviteMerchantStaff(context, storeId, staffEmail, staffPhone, staffRole) }
                                message = if (result.ok) "تم إنشاء الدعوة. أرسل الرمز التالي للموظف: ${JSONObject(result.body).optString("invitation_token")} — صالح لمدة 7 أيام." else "تعذر إنشاء الدعوة: ${result.errorText("ar")}"
                                staffEmail = ""; staffPhone = ""
                                busy = false
                                loadStaff()
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("إرسال دعوة موظف") }
                        HorizontalDivider()
                        Text("قبول دعوة موظف", fontWeight = FontWeight.SemiBold)
                        OutlinedTextField(acceptToken, { acceptToken = it.filter(Char::isLetterOrDigit).take(64) }, Modifier.fillMaxWidth(), label = { Text("رمز الدعوة – 64 خانة") }, singleLine = true)
                        Button(enabled = !busy && acceptToken.length == 64, onClick = {
                            scope.launch {
                                busy = true
                                val result = withContext(Dispatchers.IO) { ApiClient.acceptMerchantStaffInvite(context, acceptToken) }
                                message = if (result.ok) "تم قبول الدعوة وربط الحساب بالمتجر." else "تعذر قبول الدعوة: ${result.errorText("ar")}"
                                if (result.ok) acceptToken = ""
                                busy = false
                                loadStaff()
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("قبول الدعوة") }
                        HorizontalDivider()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("أعضاء المتجر والدعوات", fontWeight = FontWeight.SemiBold)
                            TextButton(enabled = !busy, onClick = { loadStaff() }) { Text("تحديث") }
                        }
                        val members = staff.optJSONArray("members") ?: JSONArray()
                        val invitations = staff.optJSONArray("invitations") ?: JSONArray()
                        Text("الأعضاء: ${members.length()} • الدعوات: ${invitations.length()}", style = MaterialTheme.typography.bodySmall)
                        (0 until members.length()).forEach { index ->
                            val member = members.optJSONObject(index) ?: JSONObject()
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text(member.optString("username"), fontWeight = FontWeight.Medium)
                                    Text("${staffRoleLabel(member.optString("role"))} • ${member.optString("email").takeIf { it != "null" } ?: member.optString("phone")}", style = MaterialTheme.typography.bodySmall)
                                }
                                if (member.optString("role") != "owner") TextButton(enabled = !busy, onClick = {
                                    scope.launch { busy = true; val r = withContext(Dispatchers.IO) { ApiClient.revokeMerchantStaff(context, storeId, member.optString("user_id"), false) }; message = if (r.ok) "تمت إزالة العضو." else "تعذرت إزالة العضو: ${r.errorText("ar")}"; busy = false; loadStaff() }
                                }) { Text("إزالة") }
                            }
                        }
                        (0 until invitations.length()).forEach { index ->
                            val invite = invitations.optJSONObject(index) ?: JSONObject()
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text(invite.optString("email").takeIf { it != "null" } ?: invite.optString("phone"), fontWeight = FontWeight.Medium)
                                    Text("${staffRoleLabel(invite.optString("role"))} • ${invite.optString("status")}", style = MaterialTheme.typography.bodySmall)
                                }
                                if (invite.optString("status") == "pending") TextButton(enabled = !busy, onClick = {
                                    scope.launch { busy = true; val r = withContext(Dispatchers.IO) { ApiClient.revokeMerchantStaff(context, storeId, invite.optString("invitation_id"), true) }; message = if (r.ok) "تم إلغاء الدعوة." else "تعذر إلغاء الدعوة: ${r.errorText("ar")}"; busy = false; loadStaff() }
                                }) { Text("إلغاء") }
                            }
                        }
                    }
                }
                MerchantOpsTab.ORDERS -> {
                    SouqSectionHeader("الطلبات والمبيعات", "تابع الطلبات وجهّز الشحنات وحدّث حالة التسليم.")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("الطلبات المرتبطة بالمتجر المحدد")
                        TextButton(enabled = !busy, onClick = { loadOrders() }) { Text("تحديث") }
                    }
                    val storeOrders = (0 until orders.length()).mapNotNull { orders.optJSONObject(it) }
                        .filter { it.optString("store_id") == storeId }
                    if (storeId.isBlank()) Text("اختر متجراً أولاً.")
                    else if (storeOrders.isEmpty()) Text("لا توجد طلبات لهذا المتجر أو لم يتم تحميلها بعد.")
                    storeOrders.forEach { order ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("طلب ${order.optString("order_number")} • ${order.optString("status")}", fontWeight = FontWeight.SemiBold)
                                Text("الإجمالي: ${order.optLong("total_minor")} ${order.optString("currency_code")} • ${order.optString("created_at")}", style = MaterialTheme.typography.bodySmall)
                                val items = order.optJSONArray("items") ?: JSONArray()
                                (0 until items.length()).forEach { itemIndex ->
                                    val line = items.optJSONObject(itemIndex) ?: JSONObject()
                                    Text("${line.optString("title")} × ${line.optInt("quantity")}", style = MaterialTheme.typography.bodySmall)
                                }
                                if (order.optString("status") == "paid") OutlinedButton(enabled = !busy, onClick = {
                                    scope.launch { busy = true; val r = withContext(Dispatchers.IO) { ApiClient.updateMerchantOrderStatus(context, order.optString("order_id"), "processing") }; message = if (r.ok) "تم نقل الطلب إلى قيد التجهيز." else "تعذر تحديث الطلب: ${r.errorText("ar")}"; busy = false; loadOrders() }
                                }) { Text("بدء تجهيز الطلب") }
                                if (order.optString("status") in setOf("paid", "processing", "shipped")) {
                                    OutlinedTextField(carrier, { carrier = it }, Modifier.fillMaxWidth(), label = { Text("شركة الشحن") }, singleLine = true)
                                    OutlinedTextField(trackingNumber, { trackingNumber = it }, Modifier.fillMaxWidth(), label = { Text("رقم التتبع") }, singleLine = true)
                                    OutlinedTextField(trackingUrl, { trackingUrl = it }, Modifier.fillMaxWidth(), label = { Text("رابط التتبع HTTPS") }, singleLine = true)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(enabled = !busy && trackingUrl.startsWith("https://"), onClick = {
                                            scope.launch { busy = true; val r = withContext(Dispatchers.IO) { ApiClient.updateMerchantShipment(context, order.optString("order_id"), carrier, trackingNumber, trackingUrl, "label_created") }; message = if (r.ok) { labelCreatedOrderIds = labelCreatedOrderIds + order.optString("order_id"); "تم إنشاء بوليصة الشحن." } else "تعذر إنشاء البوليصة: ${r.errorText("ar")}"; busy = false; loadOrders() }
                                        }) { Text("إنشاء بوليصة") }
                                        OutlinedButton(enabled = !busy && (order.optString("order_id") in labelCreatedOrderIds || order.optString("status") == "shipped"), onClick = {
                                            scope.launch { busy = true; val r = withContext(Dispatchers.IO) { ApiClient.updateMerchantShipment(context, order.optString("order_id"), carrier, trackingNumber, trackingUrl, "picked_up") }; message = if (r.ok) "تم تحديث الشحنة إلى مستلمة من الناقل." else "تعذر تحديث الشحنة: ${r.errorText("ar")}"; busy = false; loadOrders() }
                                        }) { Text("استلام الناقل") }
                                        OutlinedButton(enabled = !busy && order.optString("status") == "shipped", onClick = {
                                            scope.launch { busy = true; val r = withContext(Dispatchers.IO) { ApiClient.updateMerchantShipment(context, order.optString("order_id"), carrier, trackingNumber, trackingUrl, "in_transit") }; message = if (r.ok) "تم تحديث الشحنة إلى قيد النقل." else "تعذر تحديث الشحنة: ${r.errorText("ar")}"; busy = false; loadOrders() }
                                        }) { Text("قيد النقل") }
                                        OutlinedButton(enabled = !busy && order.optString("status") == "shipped", onClick = {
                                            scope.launch { busy = true; val r = withContext(Dispatchers.IO) { ApiClient.updateMerchantShipment(context, order.optString("order_id"), carrier, trackingNumber, trackingUrl, "delivered") }; message = if (r.ok) "تم تأكيد تسليم الطلب." else "تعذر تأكيد التسليم: ${r.errorText("ar")}"; busy = false; loadOrders() }
                                        }) { Text("تم التسليم") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (message.isNotBlank()) Text(message, color = if (message.contains("تعذر") || message.contains("فشل")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun StoreTypeSelector(value: String, onChange: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = value == "retail", onClick = { onChange("retail") }, label = { Text("تجارة") })
        FilterChip(selected = value == "repair", onClick = { onChange("repair") }, label = { Text("صيانة") })
    }
}

private fun isUuidText(value: String): Boolean = try { UUID.fromString(value.trim()); true } catch (_: Exception) { false }
private fun slugify(value: String): String = value.trim().lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(80)
private fun staffRoleLabel(value: String): String = when (value) {
    "owner" -> "المالك"; "manager" -> "مدير"; "catalog_manager" -> "مدير الكتالوج"; "inventory_manager" -> "مدير المخزون"; "support" -> "خدمة العملاء"; else -> value
}

@Composable
private fun CountryPicker(countries: JSONArray, selectedId: String, label: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val selected = (0 until countries.length()).mapNotNull { countries.optJSONObject(it) }
        .firstOrNull { it.optString("id") == selectedId }
    val names = selected?.optJSONObject("names")
    val display = names?.optString("ar")?.takeIf { it.isNotBlank() && it != "null" }
        ?: names?.optString("en")?.takeIf { it.isNotBlank() && it != "null" }
        ?: selected?.optString("iso2") ?: "اختر البلد"
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) { Text("$label: $display") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            (0 until countries.length()).forEach { index ->
                val country = countries.optJSONObject(index) ?: JSONObject()
                val countryNames = country.optJSONObject("names") ?: JSONObject()
                val title = countryNames.optString("ar").takeIf { it.isNotBlank() && it != "null" }
                    ?: countryNames.optString("en").takeIf { it.isNotBlank() && it != "null" }
                    ?: country.optString("iso2")
                DropdownMenuItem(text = { Text(title) }, onClick = { onSelect(country.optString("id")); expanded = false })
            }
        }
    }
}
