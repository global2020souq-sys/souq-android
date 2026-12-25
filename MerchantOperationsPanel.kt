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

private enum class MerchantOpsTab { APPLICATION, STORE, STAFF, ORDERS }

@Composable
fun MerchantOperationsPanel(language: String, storeId: String, stores: JSONArray, onStoresChanged: () -> Unit) {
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
            message = if (result.ok) uiText(language, "تم تحديث قائمة الموظفين.", "Staff list refreshed.", "لیستی کارمەندان نوێکرایەوە.") else uiText(language, "تعذر تحميل الموظفين: ${result.errorText(language)}", "Could not load staff: ${result.errorText(language)}", "ناتوانرێت کارمەندان بار بکرێن: ${result.errorText(language)}")
            busy = false
        }
    }
    fun loadOrders() {
        scope.launch {
            busy = true
            val result = withContext(Dispatchers.IO) { ApiClient.merchantOrders(context) }
            orders = if (result.ok) try { JSONArray(result.body) } catch (_: Exception) { JSONArray() } else JSONArray()
            message = if (result.ok) uiText(language, "تم تحديث الطلبات.", "Orders refreshed.", "داواکارییەکان نوێکرانەوە.") else uiText(language, "تعذر تحميل الطلبات: ${result.errorText(language)}", "Could not load orders: ${result.errorText(language)}", "ناتوانرێت داواکارییەکان بار بکرێن: ${result.errorText(language)}")
            busy = false
        }
    }

    Card(Modifier.fillMaxWidth(), shape = SouqShapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SouqPageHeader(
                title = uiText(language, "عمليات التاجر", "Merchant operations", "کردارە بازرگانییەکان"),
                subtitle = uiText(language, "إدارة التسجيل والمتاجر والموظفين والطلبات من مساحة واحدة.", "Manage registration, stores, staff and orders from one place.", "بەڕێوەبردنی تۆمارکردن، فرۆشگا، کارمەندان و داواکارییەکان لە یەک شوێن."),
                eyebrow = "MERCHANT OPERATIONS"
            )
            ScrollableTabRow(selectedTabIndex = MerchantOpsTab.values().indexOf(tab), edgePadding = 0.dp, containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.primary) {
                MerchantOpsTab.values().forEach { item ->
                    Tab(selected = tab == item, onClick = { tab = item; message = ""; if (item == MerchantOpsTab.STAFF) loadStaff(); if (item == MerchantOpsTab.ORDERS) loadOrders() }, text = { Text(opsTabTitle(item, language)) })
                }
            }
            when (tab) {
                MerchantOpsTab.APPLICATION -> {
                    SouqSectionHeader(uiText(language, "طلب حساب تجاري", "Business application", "داواکاری هەژماری بازرگانی"), uiText(language, "أرسل بيانات نشاطك لمراجعتها قبل تفعيل صلاحيات التاجر.", "Send your business details for review before merchant powers are activated.", "زانیاری کاروباری خۆت بنێرە بۆ پێداچوونەوە پێش چالاککردنی مۆڵەتی بازرگانی."))
                    OutlinedTextField(legalName, { legalName = it }, Modifier.fillMaxWidth(), label = { Text(uiText(language, "الاسم القانوني للنشاط", "Legal business name", "ناوی یاسایی کاروبار")) }, singleLine = true)
                    OutlinedTextField(registration, { registration = it }, Modifier.fillMaxWidth(), label = { Text(uiText(language, "رقم التسجيل (اختياري)", "Registration number (optional)", "ژمارەی تۆمارکردن (ئارەزوومەندانە)")) }, singleLine = true)
                    OutlinedTextField(taxNumber, { taxNumber = it }, Modifier.fillMaxWidth(), label = { Text(uiText(language, "الرقم الضريبي (اختياري)", "Tax number (optional)", "ژمارەی باج (ئارەزوومەندانە)")) }, singleLine = true)
                    CountryPicker(countries, countryId, uiText(language, "بلد تسجيل النشاط", "Country of registration", "وڵاتی تۆمارکردن")) { countryId = it; newStoreCountryId = it }
                    OutlinedTextField(applicationStoreName, { applicationStoreName = it }, Modifier.fillMaxWidth(), label = { Text(uiText(language, "اسم المتجر المقترح", "Proposed store name", "ناوی فرۆشگای پێشنیارکراو")) }, singleLine = true)
                    StoreTypeSelector(language, applicationStoreType) { applicationStoreType = it }
                    OutlinedTextField(contactPhone, { contactPhone = it }, Modifier.fillMaxWidth(), label = { Text(uiText(language, "هاتف التواصل الدولي", "International contact phone", "ژمارەی پەیوەندی نێودەوڵەتی")) }, singleLine = true)
                    OutlinedTextField(applicantNote, { applicantNote = it }, Modifier.fillMaxWidth(), label = { Text(uiText(language, "ملاحظات إضافية", "Additional notes", "تێبینی زیادە")) }, minLines = 2)
                    Button(enabled = !busy && legalName.trim().length in 2..200 && applicationStoreName.trim().length in 2..160 && isUuidText(countryId) && (contactPhone.isBlank() || contactPhone.matches(Regex("^\\+[1-9][0-9]{6,14}$"))) && applicantNote.length <= 1000, onClick = {
                        scope.launch {
                            busy = true
                            val result = withContext(Dispatchers.IO) { ApiClient.submitMerchantBusinessApplication(context, legalName, registration, taxNumber, countryId, applicationStoreName, applicationStoreType, contactPhone, applicantNote) }
                            message = if (result.ok) uiText(language, "تم إرسال طلب الحساب التجاري بنجاح. رقم الطلب: ${JSONObject(result.body).optString("id")}", "Business application sent. Request id: ${JSONObject(result.body).optString("id")}", "داواکاری هەژماری بازرگانی نێردرا. ژمارەی داواکاری: ${JSONObject(result.body).optString("id")}") else uiText(language, "تعذر تقديم الطلب: ${result.errorText(language)}", "Could not submit the application: ${result.errorText(language)}", "ناتوانرێت داواکاری بنێردرێت: ${result.errorText(language)}")
                            busy = false
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) uiText(language, "جارٍ الإرسال…", "Sending…", "دەنێردرێت…") else uiText(language, "إرسال طلب الحساب التجاري", "Submit business application", "ناردنی داواکاری هەژمار")) }
                }
                MerchantOpsTab.STORE -> {
                    SouqSectionHeader(uiText(language, "إنشاء متجر جديد", "Create a new store", "دروستکردنی فرۆشگای نوێ"), uiText(language, "أنشئ مساحة مستقلة لمنتجاتك ومبيعاتك بعد اعتماد الحساب التجاري.", "Create an independent space for your products and sales after the business account is approved.", "دوای پەسەندکردنی هەژمار، بۆشێکی سەربەخۆ بۆ کاڵا و فرۆشتنی خۆت دروست بکە."))
                    Text(uiText(language, "إنشاء المتجر يتطلب حساب تاجر معتمداً؛ تقديم طلب الحساب التجاري وحده لا يمنح صلاحية الإنشاء.", "Creating a store needs an approved merchant account; submitting the application alone does not grant creation.", "دروستکردنی فرۆشگا هەژماری بازرگانی پەسەندکراو دەوێت؛ ناردنی داواکاری بەتەنها مۆڵەتی دروستکردن نادات."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(newStoreName, { newStoreName = it; if (newStoreSlug.isBlank()) newStoreSlug = slugify(it) }, Modifier.fillMaxWidth(), label = { Text(uiText(language, "اسم المتجر", "Store name", "ناوی فرۆشگا")) }, singleLine = true)
                    OutlinedTextField(newStoreSlug, { newStoreSlug = slugify(it) }, Modifier.fillMaxWidth(), label = { Text(uiText(language, "معرّف المتجر (slug)", "Store slug", "ناسنامەی فرۆشگا (slug)")) }, singleLine = true)
                    StoreTypeSelector(language, newStoreType) { newStoreType = it }
                    CountryPicker(countries, newStoreCountryId, uiText(language, "بلد المتجر", "Store country", "وڵاتی فرۆشگا")) { newStoreCountryId = it }
                    Button(enabled = !busy && newStoreName.trim().length in 2..160 && newStoreSlug.matches(Regex("[a-z0-9]+(?:-[a-z0-9]+)*")) && isUuidText(newStoreCountryId), onClick = {
                        scope.launch {
                            busy = true
                            val result = withContext(Dispatchers.IO) { ApiClient.createMerchantStoreValidated(context, newStoreName, newStoreSlug, newStoreType, newStoreCountryId) }
                            message = if (result.ok) uiText(language, "تم إنشاء المتجر. حدّث قائمة المتاجر لإظهاره.", "Store created. Refresh the store list to show it.", "فرۆشگا دروستکرا. لیستی فرۆشگا نوێ بکەوە بۆ پیشاندانی.") else uiText(language, "تعذر إنشاء المتجر: ${result.errorText(language)}", "Could not create the store: ${result.errorText(language)}", "ناتوانرێت فرۆشگا دروست بکرێت: ${result.errorText(language)}")
                            busy = false
                            if (result.ok) onStoresChanged()
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text(uiText(language, "إنشاء المتجر", "Create store", "دروستکردنی فرۆشگا")) }
                    if (stores.length() > 0) {
                        HorizontalDivider()
                        Text(uiText(language, "متاجري وحالة كل متجر", "My stores and their status", "فرۆشگاکانم و دۆخی هەر یەکێک"), fontWeight = FontWeight.SemiBold)
                        (0 until stores.length()).forEach { index ->
                            val store = stores.optJSONObject(index) ?: JSONObject()
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(10.dp)) {
                                    Text(store.optString("name"), fontWeight = FontWeight.SemiBold)
                                    Text("${store.optString("store_type")} • ${uiText(language, "الموافقة", "Approval", "پەسەندکردن")}: ${store.optString("approval_status")} • ${uiText(language, "التوثيق", "Verification", "پشتڕاستکردنەوە")}: ${store.optString("verification_status")} • ${uiText(language, "الدور", "Role", "ڕۆڵ")}: ${staffRoleLabel(language, store.optString("member_role"))}", style = MaterialTheme.typography.bodySmall)
                                    Text("${store.optString("slug")} • ${store.optString("store_id")}", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
                MerchantOpsTab.STAFF -> {
                    SouqSectionHeader(uiText(language, "فريق المتجر", "Store team", "تیمی فرۆشگا"), uiText(language, "أرسل الدعوات وحدد صلاحيات كل عضو وتابع حالة الدعوات.", "Send invitations, set each member's powers and follow invitation status.", "بانگهێشتنەکان بنێرە، مۆڵەتی هەر ئەندام دیاری بکە و دۆخی بانگهێشتنەکان بەدوابکەوە."))
                    if (storeId.isBlank()) Text(uiText(language, "اختر متجراً معتمداً لإدارة الموظفين.", "Choose an approved store to manage staff.", "فرۆشگایەکی پەسەندکراو هەڵبژێرە بۆ بەڕێوەبردنی کارمەندان.")) else {
                        OutlinedTextField(staffEmail, { staffEmail = it; if (it.isNotBlank()) staffPhone = "" }, Modifier.fillMaxWidth(), label = { Text(uiText(language, "البريد الإلكتروني للموظف", "Staff email", "ئیمەیلی کارمەند")) }, singleLine = true)
                        OutlinedTextField(staffPhone, { staffPhone = it; if (it.isNotBlank()) staffEmail = "" }, Modifier.fillMaxWidth(), label = { Text(uiText(language, "أو الهاتف الدولي", "Or international phone", "یان ژمارەی نێودەوڵەتی")) }, singleLine = true)
                        var roleExpanded by remember { mutableStateOf(false) }
                        Box {
                            OutlinedButton(onClick = { roleExpanded = true }, modifier = Modifier.fillMaxWidth()) { Text("${uiText(language, "الدور", "Role", "ڕۆڵ")}: ${staffRoleLabel(language, staffRole)}") }
                            DropdownMenu(expanded = roleExpanded, onDismissRequest = { roleExpanded = false }) {
                                listOf("manager", "catalog_manager", "inventory_manager", "support").forEach { role -> DropdownMenuItem(text = { Text(staffRoleLabel(language, role)) }, onClick = { staffRole = role; roleExpanded = false }) }
                            }
                        }
                        Button(enabled = !busy && ((staffEmail.matches(Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) && staffPhone.isBlank()) || (staffPhone.matches(Regex("^\\+[1-9][0-9]{6,14}$")) && staffEmail.isBlank())) && storeId.isNotBlank(), onClick = {
                            scope.launch {
                                busy = true
                                val result = withContext(Dispatchers.IO) { ApiClient.inviteMerchantStaff(context, storeId, staffEmail, staffPhone, staffRole) }
                                message = if (result.ok) uiText(language, "تم إنشاء الدعوة. أرسل الرمز التالي للموظف: ${JSONObject(result.body).optString("invitation_token")} — صالح لمدة 7 أيام.", "Invitation created. Send this code to the staff member: ${JSONObject(result.body).optString("invitation_token")} — valid for 7 days.", "بانگهێشتن دروستکرا. ئەم کۆدە بۆ کارمەند بنێرە: ${JSONObject(result.body).optString("invitation_token")} — بۆ ٧ ڕۆژ کاردەکات.") else uiText(language, "تعذر إنشاء الدعوة: ${result.errorText(language)}", "Could not create the invitation: ${result.errorText(language)}", "ناتوانرێت بانگهێشتن دروست بکرێت: ${result.errorText(language)}")
                                staffEmail = ""; staffPhone = ""
                                busy = false
                                loadStaff()
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text(uiText(language, "إرسال دعوة موظف", "Invite staff member", "ناردنی بانگهێشتی کارمەند")) }
                        HorizontalDivider()
                        Text(uiText(language, "قبول دعوة موظف", "Accept staff invitation", "قبولکردنی بانگهێشتی کارمەند"), fontWeight = FontWeight.SemiBold)
                        OutlinedTextField(acceptToken, { acceptToken = it.filter(Char::isLetterOrDigit).take(64) }, Modifier.fillMaxWidth(), label = { Text(uiText(language, "رمز الدعوة – 64 خانة", "Invitation code – 64 chars", "کۆدی بانگهێشتن – ٦٤ پیت")) }, singleLine = true)
                        Button(enabled = !busy && acceptToken.length == 64, onClick = {
                            scope.launch {
                                busy = true
                                val result = withContext(Dispatchers.IO) { ApiClient.acceptMerchantStaffInvite(context, acceptToken) }
                                message = if (result.ok) uiText(language, "تم قبول الدعوة وربط الحساب بالمتجر.", "Invitation accepted and the account is linked to the store.", "بانگهێشتن قبوڵکرا و هەژمار بە فرۆشگا بەسترا.") else uiText(language, "تعذر قبول الدعوة: ${result.errorText(language)}", "Could not accept the invitation: ${result.errorText(language)}", "ناتوانرێت بانگهێشتن قبوڵ بکرێت: ${result.errorText(language)}")
                                if (result.ok) acceptToken = ""
                                busy = false
                                loadStaff()
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text(uiText(language, "قبول الدعوة", "Accept invitation", "قبولکردنی بانگهێشتن")) }
                        HorizontalDivider()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(uiText(language, "أعضاء المتجر والدعوات", "Members and invitations", "ئەندامان و بانگهێشتنەکان"), fontWeight = FontWeight.SemiBold)
                            TextButton(enabled = !busy, onClick = { loadStaff() }) { Text(uiText(language, "تحديث", "Refresh", "نوێکردنەوە")) }
                        }
                        val members = staff.optJSONArray("members") ?: JSONArray()
                        val invitations = staff.optJSONArray("invitations") ?: JSONArray()
                        Text("${uiText(language, "الأعضاء", "Members", "ئەندامان")}: ${members.length()} • ${uiText(language, "الدعوات", "Invitations", "بانگهێشتن")}: ${invitations.length()}", style = MaterialTheme.typography.bodySmall)
                        (0 until members.length()).forEach { index ->
                            val member = members.optJSONObject(index) ?: JSONObject()
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text(member.optString("username"), fontWeight = FontWeight.Medium)
                                    Text("${staffRoleLabel(language, member.optString("role"))} • ${member.optString("email").takeIf { it != "null" } ?: member.optString("phone")}", style = MaterialTheme.typography.bodySmall)
                                }
                                if (member.optString("role") != "owner") TextButton(enabled = !busy, onClick = {
                                    scope.launch { busy = true; val r = withContext(Dispatchers.IO) { ApiClient.revokeMerchantStaff(context, storeId, member.optString("user_id"), false) }; message = if (r.ok) uiText(language, "تمت إزالة العضو.", "Member removed.", "ئەندام لابرا.") else uiText(language, "تعذرت إزالة العضو: ${r.errorText(language)}", "Could not remove the member: ${r.errorText(language)}", "ناتوانرێت ئەندام لاببرێت: ${r.errorText(language)}"); busy = false; loadStaff() }
                                }) { Text(uiText(language, "إزالة", "Remove", "لابردن")) }
                            }
                        }
                        (0 until invitations.length()).forEach { index ->
                            val invite = invitations.optJSONObject(index) ?: JSONObject()
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text(invite.optString("email").takeIf { it != "null" } ?: invite.optString("phone"), fontWeight = FontWeight.Medium)
                                    Text("${staffRoleLabel(language, invite.optString("role"))} • ${invite.optString("status")}", style = MaterialTheme.typography.bodySmall)
                                }
                                if (invite.optString("status") == "pending") TextButton(enabled = !busy, onClick = {
                                    scope.launch { busy = true; val r = withContext(Dispatchers.IO) { ApiClient.revokeMerchantStaff(context, storeId, invite.optString("invitation_id"), true) }; message = if (r.ok) uiText(language, "تم إلغاء الدعوة.", "Invitation cancelled.", "بانگهێشتن هەڵوەشایەوە.") else uiText(language, "تعذر إلغاء الدعوة: ${r.errorText(language)}", "Could not cancel the invitation: ${r.errorText(language)}", "ناتوانرێت بانگهێشتن هەڵبەسرێت: ${r.errorText(language)}"); busy = false; loadStaff() }
                                }) { Text(uiText(language, "إلغاء", "Cancel", "هەڵوەشاندنەوە")) }
                            }
                        }
                    }
                }
                MerchantOpsTab.ORDERS -> {
                    SouqSectionHeader(uiText(language, "الطلبات والمبيعات", "Orders and sales", "داواکاری و فرۆشتن"), uiText(language, "تابع الطلبات وجهّز الشحنات وحدّث حالة التسليم.", "Follow orders, prepare shipments and update delivery status.", "داواکارییەکان بەدوابکەوە، بارەکان ئامادە بکە و دۆخی گەیاندن نوێ بکەوە."))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(uiText(language, "الطلبات المرتبطة بالمتجر المحدد", "Orders linked to the selected store", "داواکارییە بەستراوەکان بە فرۆشگای هەڵبژێردراو"))
                        TextButton(enabled = !busy, onClick = { loadOrders() }) { Text(uiText(language, "تحديث", "Refresh", "نوێکردنەوە")) }
                    }
                    val storeOrders = (0 until orders.length()).mapNotNull { orders.optJSONObject(it) }
                        .filter { it.optString("store_id") == storeId }
                    if (storeId.isBlank()) Text(uiText(language, "اختر متجراً أولاً.", "Choose a store first.", "سەرەتا فرۆشگایەک هەڵبژێرە."))
                    else if (storeOrders.isEmpty()) Text(uiText(language, "لا توجد طلبات لهذا المتجر أو لم يتم تحميلها بعد.", "No orders for this store yet, or they have not loaded.", "هیچ داواکارییەک بۆ ئەم فرۆشگایە نییە یان هێشتا بار نەکراوە."))
                    storeOrders.forEach { order ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("${uiText(language, "طلب", "Order", "داواکاری")} ${order.optString("order_number")} • ${order.optString("status")}", fontWeight = FontWeight.SemiBold)
                                Text("${uiText(language, "الإجمالي", "Total", "کۆی گشتی")}: ${order.optLong("total_minor")} ${order.optString("currency_code")} • ${order.optString("created_at")}", style = MaterialTheme.typography.bodySmall)
                                val items = order.optJSONArray("items") ?: JSONArray()
                                (0 until items.length()).forEach { itemIndex ->
                                    val line = items.optJSONObject(itemIndex) ?: JSONObject()
                                    Text("${line.optString("title")} × ${line.optInt("quantity")}", style = MaterialTheme.typography.bodySmall)
                                }
                                if (order.optString("status") == "paid") OutlinedButton(enabled = !busy, onClick = {
                                    scope.launch { busy = true; val r = withContext(Dispatchers.IO) { ApiClient.updateMerchantOrderStatus(context, order.optString("order_id"), "processing") }; message = if (r.ok) uiText(language, "تم نقل الطلب إلى قيد التجهيز.", "Order moved to processing.", "داواکاری گوازرایەوە بۆ ئامادەکاری.") else uiText(language, "تعذر تحديث الطلب: ${r.errorText(language)}", "Could not update the order: ${r.errorText(language)}", "ناتوانرێت داواکاری نوێ بکرێتەوە: ${r.errorText(language)}"); busy = false; loadOrders() }
                                }) { Text(uiText(language, "بدء تجهيز الطلب", "Start processing", "دەستپێکردنی ئامادەکاری")) }
                                if (order.optString("status") in setOf("paid", "processing", "shipped")) {
                                    OutlinedTextField(carrier, { carrier = it }, Modifier.fillMaxWidth(), label = { Text(uiText(language, "شركة الشحن", "Carrier", "کۆمپانیای گەیاندن")) }, singleLine = true)
                                    OutlinedTextField(trackingNumber, { trackingNumber = it }, Modifier.fillMaxWidth(), label = { Text(uiText(language, "رقم التتبع", "Tracking number", "ژمارەی بەدواداچوون")) }, singleLine = true)
                                    OutlinedTextField(trackingUrl, { trackingUrl = it }, Modifier.fillMaxWidth(), label = { Text(uiText(language, "رابط التتبع HTTPS", "HTTPS tracking URL", "بەستەری بەدواداچوون HTTPS")) }, singleLine = true)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(enabled = !busy && trackingUrl.startsWith("https://"), onClick = {
                                            scope.launch { busy = true; val r = withContext(Dispatchers.IO) { ApiClient.updateMerchantShipment(context, order.optString("order_id"), carrier, trackingNumber, trackingUrl, "label_created") }; message = if (r.ok) { labelCreatedOrderIds = labelCreatedOrderIds + order.optString("order_id"); uiText(language, "تم إنشاء بوليصة الشحن.", "Shipping label created.", "بەڵگەنامەی گەیاندن دروستکرا.") } else uiText(language, "تعذر إنشاء البوليصة: ${r.errorText(language)}", "Could not create the label: ${r.errorText(language)}", "ناتوانرێت بەڵگەنامە دروست بکرێت: ${r.errorText(language)}"); busy = false; loadOrders() }
                                        }) { Text(uiText(language, "إنشاء بوليصة", "Create label", "دروستکردنی بەڵگەنامە")) }
                                        OutlinedButton(enabled = !busy && (order.optString("order_id") in labelCreatedOrderIds || order.optString("status") == "shipped"), onClick = {
                                            scope.launch { busy = true; val r = withContext(Dispatchers.IO) { ApiClient.updateMerchantShipment(context, order.optString("order_id"), carrier, trackingNumber, trackingUrl, "picked_up") }; message = if (r.ok) uiText(language, "تم تحديث الشحنة إلى مستلمة من الناقل.", "Shipment updated to picked up.", "بار نوێکرایەوە بۆ وەرگرتن لە ناقڵ.") else uiText(language, "تعذر تحديث الشحنة: ${r.errorText(language)}", "Could not update the shipment: ${r.errorText(language)}", "ناتوانرێت بار نوێ بکرێتەوە: ${r.errorText(language)}"); busy = false; loadOrders() }
                                        }) { Text(uiText(language, "استلام الناقل", "Picked up", "وەرگرتن لە ناقڵ")) }
                                        OutlinedButton(enabled = !busy && order.optString("status") == "shipped", onClick = {
                                            scope.launch { busy = true; val r = withContext(Dispatchers.IO) { ApiClient.updateMerchantShipment(context, order.optString("order_id"), carrier, trackingNumber, trackingUrl, "in_transit") }; message = if (r.ok) uiText(language, "تم تحديث الشحنة إلى قيد النقل.", "Shipment updated to in transit.", "بار نوێکرایەوە بۆ لە ڕێگادا.") else uiText(language, "تعذر تحديث الشحنة: ${r.errorText(language)}", "Could not update the shipment: ${r.errorText(language)}", "ناتوانرێت بار نوێ بکرێتەوە: ${r.errorText(language)}"); busy = false; loadOrders() }
                                        }) { Text(uiText(language, "قيد النقل", "In transit", "لە ڕێگادا")) }
                                        OutlinedButton(enabled = !busy && order.optString("status") == "shipped", onClick = {
                                            scope.launch { busy = true; val r = withContext(Dispatchers.IO) { ApiClient.updateMerchantShipment(context, order.optString("order_id"), carrier, trackingNumber, trackingUrl, "delivered") }; message = if (r.ok) uiText(language, "تم تأكيد تسليم الطلب.", "Delivery confirmed.", "گەیاندن پشتڕاستکرایەوە.") else uiText(language, "تعذر تأكيد التسليم: ${r.errorText(language)}", "Could not confirm delivery: ${r.errorText(language)}", "ناتوانرێت گەیاندن پشتڕاست بکرێت: ${r.errorText(language)}"); busy = false; loadOrders() }
                                        }) { Text(uiText(language, "تم التسليم", "Delivered", "گەیشت")) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (message.isNotBlank()) Text(message, color = if (message.contains("تعذر") || message.contains("فشل") || message.contains("Could not") || message.contains("ناتوانرێت") || message.contains("سەرکەوتوو نەبوو")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}

private fun opsTabTitle(tab: MerchantOpsTab, language: String): String = when (tab) {
    MerchantOpsTab.APPLICATION -> uiText(language, "طلب حساب تجاري", "Business application", "داواکاری هەژماری بازرگانی")
    MerchantOpsTab.STORE -> uiText(language, "إنشاء متجر", "Create store", "دروستکردنی فرۆشگا")
    MerchantOpsTab.STAFF -> uiText(language, "الموظفون", "Staff", "کارمەندان")
    MerchantOpsTab.ORDERS -> uiText(language, "الطلبات والمبيعات", "Orders & sales", "داواکاری و فرۆشتن")
}

@Composable
private fun StoreTypeSelector(language: String, value: String, onChange: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = value == "retail", onClick = { onChange("retail") }, label = { Text(uiText(language, "تجارة", "Retail", "فرۆشتن")) })
        FilterChip(selected = value == "repair", onClick = { onChange("repair") }, label = { Text(uiText(language, "صيانة", "Repair", "چاککردنەوە")) })
    }
}

private fun isUuidText(value: String): Boolean = try { UUID.fromString(value.trim()); true } catch (_: Exception) { false }
private fun slugify(value: String): String = value.trim().lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(80)
private fun staffRoleLabel(language: String, value: String): String = when (value) {
    "owner" -> uiText(language, "المالك", "Owner", "خاوەن")
    "manager" -> uiText(language, "مدير", "Manager", "بەڕێوەبەر")
    "catalog_manager" -> uiText(language, "مدير الكتالوج", "Catalog manager", "بەڕێوەبەری کاتالۆگ")
    "inventory_manager" -> uiText(language, "مدير المخزون", "Inventory manager", "بەڕێوەبەری کۆگا")
    "support" -> uiText(language, "خدمة العملاء", "Support", "خزمەتگوزاری کڕیواران")
    else -> value
}

@Composable
private fun CountryPicker(countries: JSONArray, selectedId: String, label: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val selected = (0 until countries.length()).mapNotNull { countries.optJSONObject(it) }
        .firstOrNull { it.optString("id") == selectedId }
    val names = selected?.optJSONObject("names")
    val display = names?.optString("ar")?.takeIf { it.isNotBlank() && it != "null" }
        ?: names?.optString("en")?.takeIf { it.isNotBlank() && it != "null" }
        ?: selected?.optString("iso2") ?: label.substringBefore(":").ifBlank { label }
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
