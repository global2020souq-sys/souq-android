package com.globalsouq.app

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.ui.draw.clip

import androidx.compose.foundation.layout.size

import androidx.compose.foundation.layout.width

import androidx.compose.foundation.layout.Spacer

import androidx.compose.foundation.layout.Box

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private data class SettingsEntry(
    val id: String, val title: String, val subtitle: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector, val detailKey: String? = null
)

private data class SettingsSection(val title: String, val subtitle: String, val indexes: List<Int>)

@Composable
fun SettingsScreen(
    language: String,
    isMerchant: Boolean,
    onLanguage: (String) -> Unit,
    darkMode: Boolean,
    onDarkModeChange: (Boolean) -> Unit
) {
    var selected by remember { mutableStateOf<SettingsEntry?>(null) }
    BackHandler(enabled = selected != null) { selected = null }
    val entries = remember {
        listOf(
            SettingsEntry("account", "مركز الحساب والمعلومات الشخصية", "معلومات الحساب وإدارته", Icons.Default.AccountCircle),
            SettingsEntry("security", "الأمان وتسجيل الدخول والأجهزة", "حماية الحساب والجلسات", Icons.Default.Security),
            SettingsEntry("privacy", "الخصوصية والتحكم بالتواصل", "الحساب الخاص وطلبات المتابعة", Icons.Default.Lock, "privacy"),
            SettingsEntry("notifications", "الإشعارات والتحكم بها", "تفضيلات التنبيهات", Icons.Default.Notifications),
            SettingsEntry("appearance", "المظهر والوضع الليلي وحجم الخط", "تخصيص شكل التطبيق", Icons.Default.Palette),
            SettingsEntry("language", "اللغة والمنطقة والترجمة", "لغة الواجهة والمنطقة", Icons.Default.Language, "language"),
            SettingsEntry("messages", "الرسائل والمحادثات", "طلبات الرسائل وحالة النشاط والقراءة", Icons.Default.Mail, "messages"),
            SettingsEntry("content", "القصص والمنشورات", "التعليقات والردود والمحفوظات", Icons.Default.PlayCircle, "comments"),
            SettingsEntry("blocked", "الحظر والكتم والكلمات المخفية", "إدارة الحسابات المحظورة", Icons.Default.Block, "blocked"),
            SettingsEntry("merchant", "أدوات التاجر وإدارة المتجر", "طلبات التاجر والمتجر والمنتجات", Icons.Default.Store, "merchant"),
            SettingsEntry("verification", "التوثيق وحالة الحساب", "حالة التوثيق وطلب المراجعة", Icons.Default.Verified, "merchant"),
            SettingsEntry("help", "المساعدة والدعم والإبلاغ عن مشكلة", "الحصول على المساعدة", Icons.Default.SupportAgent),
            SettingsEntry("legal", "الشروط وسياسة الخصوصية", "المستندات والسياسات", Icons.Default.Gavel),
            SettingsEntry("about", "حول GLOBAL SOUQ وإصدار التطبيق", "معلومات التطبيق", Icons.Default.Info)
        )
    }
    // The settings home is a real control centre: six titled sections, each with its own
    // SouqSectionBar, so nothing reads as one long anonymous list of fourteen rows.
    val sections = remember {
        listOf(
            SettingsSection("الحساب والأمان", "بياناتك وحمايتها وخصوصيتك", listOf(0, 1, 2)),
            SettingsSection("التنبيهات", "ما يصلك فوراً وما يبقى صامتاً", listOf(3)),
            SettingsSection("التطبيق والمظهر", "شكل التطبيق ولغته", listOf(4, 5)),
            SettingsSection("المحتوى والتواصل", "الرسائل والتعليقات والحظر", listOf(6, 7, 8)),
            SettingsSection("التاجر والتوثيق", "متجرك وشارة التوثيق", listOf(9, 10)),
            SettingsSection("المساعدة والقوانين", "الدعم والسياسات وعن التطبيق", listOf(11, 12, 13))
        )
    }
    val page = selected
    if (page == null) {
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)) {
            item {
                SouqPageHeader("الإعدادات", "تحكم بتجربتك وخصوصيتك وأمان حسابك.", eyebrow = "GLOBAL SOUQ • ACCOUNT")
            }
            item {
                Card(Modifier.fillMaxWidth(), shape = SouqShapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(68.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(20.dp)).padding(5.dp), contentAlignment = Alignment.Center) { SouqBrandMark(Modifier.fillMaxSize()) }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("GLOBAL SOUQ", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text("مركز التحكم بحسابك وتجربتك", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer) {
                            Text("v${BuildConfig.VERSION_NAME}", Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                    }
                }
            }
            sections.forEach { section ->
                item(key = "section_${section.title}") {
                    SouqSectionBar(section.title, subtitle = section.subtitle)
                }
                items(section.indexes.size, key = { i -> "entry_${section.indexes[i]}" }) { i ->
                    val entry = entries[section.indexes[i]]
                    SettingsEntryRow(entry) { selected = entry }
                }
            }
        }
    } else if (page.detailKey != null) {
        SettingsDetailScreen(language, isMerchant, onLanguage, page.detailKey, page.title) { selected = null }
    } else {
        SettingsInfoPage(page, language, darkMode, onDarkModeChange) { selected = null }
    }
}

@Composable
private fun SettingsInfoPage(
    entry: SettingsEntry,
    language: String,
    darkMode: Boolean,
    onDarkModeChange: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("gsq_settings", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    val apiHost = remember { ApiClient.baseUrl(context).substringAfter("://").substringBefore("/") }
    var loading by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }

    // Account center state
    var username by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var bio by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var birthDate by remember { mutableStateOf("") }
    var preferredLanguage by remember { mutableStateOf(language) }
    var countryId by remember { mutableStateOf("") }
    var cityId by remember { mutableStateOf("") }
    var avatarMediaId by remember { mutableStateOf("") }
    var links by remember { mutableStateOf(JSONObject()) }

    // Security state
    var sessions by remember { mutableStateOf(emptyList<JSONObject>()) }
    var passwordDialog by remember { mutableStateOf(false) }
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var revokeTarget by remember { mutableStateOf<JSONObject?>(null) }

    // Device-local notification display preferences. They are intentionally labelled local;
    // no server-side push preference endpoint exists in this project version.
    var notifyMessages by remember { mutableStateOf(prefs.getBoolean("notify_messages", true)) }
    var notifyFollows by remember { mutableStateOf(prefs.getBoolean("notify_follows", true)) }
    var notifySocial by remember { mutableStateOf(prefs.getBoolean("notify_social", true)) }
    var notifyCommerce by remember { mutableStateOf(prefs.getBoolean("notify_commerce", true)) }

    LaunchedEffect(entry.id) {
        if (entry.id == "account" || entry.id == "security") {
            loading = true
            try {
                val result = withContext(Dispatchers.IO) { ApiClient.profile(context) }
                if (result.ok) try {
                    val p = JSONObject(result.body)
                    username = souqCleanText(p.optString("username"))
                    displayName = souqCleanText(p.optString("display_name"))
                    bio = souqCleanText(p.optString("bio"))
                    email = souqCleanText(p.optString("email"))
                    phone = souqCleanText(p.optString("phone_e164"))
                    birthDate = souqNormalizeBirthDate(p.optString("birth_date"))
                    preferredLanguage = p.optString("preferred_language", language)
                    countryId = p.optString("country_id").takeUnless { it.isBlank() || it == "null" }.orEmpty()
                    cityId = p.optString("city_id").takeUnless { it.isBlank() || it == "null" }.orEmpty()
                    avatarMediaId = p.optString("avatar_media_id").takeUnless { it.isBlank() || it == "null" }.orEmpty()
                    links = p.optJSONObject("links") ?: JSONObject()
                    if (entry.id == "account") status = "تم تحميل معلومات الحساب من الخادم."
                } catch (_: Exception) { status = "تعذر قراءة بيانات الحساب من استجابة الخادم." }
                else status = "تعذر تحميل بيانات الحساب (${result.status})."
                if (entry.id == "security") {
                    val response = withContext(Dispatchers.IO) { ApiClient.deviceSessions(context) }
                    if (response.ok) try {
                        val array = org.json.JSONArray(response.body)
                        sessions = (0 until array.length()).mapNotNull { array.optJSONObject(it) }
                    } catch (_: Exception) { status = "تعذر قراءة جلسات الأجهزة." }
                    else status = "تعذر تحميل جلسات الأجهزة (${response.status})."
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                status = if (entry.id == "security") "تعذر الاتصال بالخادم لتحميل معلومات الأمان والجلسات." else "تعذر الاتصال بالخادم لتحميل معلومات الحساب."
            } finally {
                loading = false
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع") }
            Column(Modifier.weight(1f)) {
                Text(entry.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(entry.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        when (entry.id) {
            "account" -> {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("معلومات الحساب", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(username, { username = it.take(32) }, modifier = Modifier.fillMaxWidth(), label = { Text("اسم المستخدم") }, singleLine = true)
                        OutlinedTextField(displayName, { displayName = it.take(80) }, modifier = Modifier.fillMaxWidth(), label = { Text("الاسم الظاهر") }, singleLine = true)
                        OutlinedTextField(bio, { bio = it.take(500) }, modifier = Modifier.fillMaxWidth(), label = { Text("النبذة الشخصية") }, minLines = 3, supportingText = { Text("${bio.length}/500") })
                        OutlinedTextField(email, {}, modifier = Modifier.fillMaxWidth(), label = { Text("البريد الإلكتروني") }, readOnly = true, singleLine = true)
                        OutlinedTextField(phone, {}, modifier = Modifier.fillMaxWidth(), label = { Text("رقم الهاتف") }, readOnly = true, singleLine = true)
                        OutlinedTextField(birthDate, {}, modifier = Modifier.fillMaxWidth(), label = { Text("تاريخ الميلاد") }, readOnly = true, singleLine = true)
                        Text("تعديل البريد والهاتف وتاريخ الميلاد يحتاج إلى مسار تحقق مستقل؛ لذلك تبقى هذه الحقول للعرض فقط.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Button(enabled = !loading && ProfileSettingsValidation.isValidUsername(username) && ProfileSettingsValidation.isValidDisplayName(displayName) && ProfileSettingsValidation.isValidBio(bio) && birthDate.length == 10, onClick = {
                            scope.launch {
                                loading = true
                                try {
                                val payload = JSONObject()
                                    .put("username", username.trim())
                                    .put("display_name", if (displayName.isBlank()) JSONObject.NULL else displayName.trim())
                                    .put("bio", bio.trim())
                                    .put("birth_date", birthDate)
                                    .put("preferred_language", preferredLanguage.ifBlank { language })
                                    .put("country_id", if (countryId.isBlank() || countryId == "null") JSONObject.NULL else countryId)
                                    .put("city_id", if (cityId.isBlank() || cityId == "null") JSONObject.NULL else cityId)
                                    .put("avatar_media_id", if (avatarMediaId.isBlank() || avatarMediaId == "null") JSONObject.NULL else avatarMediaId)
                                    .put("links", links)
                                val saved = withContext(Dispatchers.IO) { ApiClient.updateProfile(context, payload) }
                                status = if (saved.ok) "تم حفظ معلومات الحساب بنجاح." else "فشل حفظ معلومات الحساب (${saved.status}). تحقق من اسم المستخدم وحاول مجدداً."
                                } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                                catch (_: Exception) { status = "تعذر الاتصال بالخادم لحفظ معلومات الحساب." }
                                finally { loading = false }
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text(if (loading) "جارٍ الحفظ…" else "حفظ معلومات الحساب") }
                    }
                }
                // Account deletion (AUDIT_REPORT #6): UI is ready, ApiClient.deleteAccount waits for the server endpoint.
                var deleteDialog by remember { mutableStateOf(false) }
                var deleteConfirm by remember { mutableStateOf("") }
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("حذف الحساب", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                        SettingsNote("يمكنك طلب حذف حسابك وبياناته. سيُطلب منك التأكيد قبل إرسال الطلب.")
                        OutlinedButton(enabled = !loading, onClick = { deleteConfirm = ""; deleteDialog = true }, modifier = Modifier.fillMaxWidth()) { Text("حذف حسابي", color = MaterialTheme.colorScheme.error) }
                        if (BuildConfig.ACCOUNT_DELETION_URL.isNotBlank()) TextButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.ACCOUNT_DELETION_URL))) } }) { Text("طلب الحذف عبر صفحة الموقع") }
                    }
                }
                if (deleteDialog) AlertDialog(
                    onDismissRequest = { if (!loading) deleteDialog = false },
                    title = { Text("حذف الحساب نهائياً؟") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("لا يمكن التراجع بعد اكتمال الحذف. اكتب «حذف» للتأكيد.")
                            OutlinedTextField(deleteConfirm, { deleteConfirm = it.take(10) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                    },
                    confirmButton = {
                        TextButton(enabled = !loading && deleteConfirm.trim() == "حذف", onClick = {
                            scope.launch {
                                loading = true
                                val result = withContext(Dispatchers.IO) { ApiClient.deleteAccount(context) }
                                loading = false
                                deleteDialog = false
                                if (result.ok) {
                                    ApiClient.clearLocalSession(context)
                                    ApiClient.sessionExpired.tryEmit(Unit) // back to sign-in
                                } else status = when {
                                    result.status == 501 && BuildConfig.ACCOUNT_DELETION_URL.isNotBlank() -> "حذف الحساب من داخل التطبيق غير متاح بعد. استخدم «طلب الحذف عبر صفحة الموقع»."
                                    result.status == 501 -> "حذف الحساب من داخل التطبيق غير متاح بعد. تواصل مع الدعم لطلب الحذف."
                                    else -> "تعذر حذف الحساب (${result.status}). حاول مجدداً."
                                }
                            }
                        }) { Text(if (loading) "جارٍ الإرسال…" else "حذف نهائياً", color = MaterialTheme.colorScheme.error) }
                    },
                    dismissButton = { TextButton(enabled = !loading, onClick = { deleteDialog = false }) { Text("إلغاء") } }
                )
            }
            "security" -> {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("كلمة المرور", fontWeight = FontWeight.Bold)
                        Text("غيّر كلمة المرور باستخدام كلمة المرور الحالية. تغييرها يبطل جلسات الأجهزة الأخرى وفق سياسة الخادم.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Button(onClick = { passwordDialog = true }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Password, null); Spacer(Modifier.width(8.dp)); Text("تغيير كلمة المرور") }
                        HorizontalDivider()
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("الأجهزة والجلسات النشطة", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                            TextButton(enabled = !loading, onClick = { scope.launch {
                                loading = true
                                try {
                                    val r = withContext(Dispatchers.IO) { ApiClient.deviceSessions(context) }
                                    if (r.ok) {
                                        val a = org.json.JSONArray(r.body)
                                        sessions = (0 until a.length()).mapNotNull { a.optJSONObject(it) }
                                        status = "تم تحديث جلسات الأجهزة."
                                    } else status = "تعذر تحديث الجلسات (${r.status})."
                                } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                                catch (_: Exception) { status = "تعذر الاتصال بالخادم لتحديث الجلسات." }
                                finally { loading = false }
                            } }) { Text("تحديث") }
                        }
                        if (sessions.isEmpty()) SettingsNote(if (loading) "جارٍ تحميل الجلسات…" else "لا توجد جلسات أخرى ظاهرة أو تعذر تحميلها.")
                        sessions.forEach { session ->
                            val id = session.optString("session_id")
                            val current = session.optBoolean("is_current")
                            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(if (current) Icons.Default.PhoneAndroid else Icons.Default.Devices, null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(souqCleanText(session.optString("device_name")).ifBlank { "جهاز غير معروف" }, fontWeight = FontWeight.SemiBold)
                                        Text("${uiText(language, "آخر نشاط", "Last active", "دوا چالاک")}: ${souqCleanText(session.optString("last_seen_at")).replace("T", " ").take(19)}", style = MaterialTheme.typography.bodySmall)
                                        if (current) Text("هذه الجلسة الحالية", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                    if (!current && id.isNotBlank()) TextButton(enabled = !loading, onClick = { revokeTarget = session }) { Text("إنهاء") }
                                }
                            }
                        }
                    }
                }
            }
            "notifications" -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                    Box(Modifier.fillMaxWidth().background(SouqBrandGradient).padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Notifications, null, tint = Color(0xFFA78BFA), modifier = Modifier.size(26.dp))
                            }
                            Spacer(Modifier.width(14.dp))
                            Column {
                                Text("مركز الإشعارات", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text("اختر ما يصلك فوراً وما يبقى صامتاً", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                val activeCount = listOf(notifyMessages, notifyFollows, notifySocial, notifyCommerce).count { it }
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f))) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Tune, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("${uiText(language, "الأنشطة المفعّلة", "Active sessions", "چالاکییە چالاکەکان")}: $activeCount ${uiText(language, "من 4", "of 4", "لە 4")}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(if (activeCount == 0) "الإشعارات صامتة" else if (activeCount == 4) "كل شيء مفعّل" else "مفعّل جزئياً", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
                SettingsIconSwitch("الرسائل والمحادثات", "إشعارات الرسائل الجديدة والردود", Icons.Default.Mail, notifyMessages) { notifyMessages = it; prefs.edit().putBoolean("notify_messages", it).apply() }
                SettingsIconSwitch("المتابعة وطلبات المتابعة", "متابعون جدد وطلبات متابعة معلّقة", Icons.Default.GroupAdd, notifyFollows) { notifyFollows = it; prefs.edit().putBoolean("notify_follows", it).apply() }
                SettingsIconSwitch("التفاعل الاجتماعي", "الإعجابات والتعليقات والمنشورات", Icons.Default.Favorite, notifySocial) { notifySocial = it; prefs.edit().putBoolean("notify_social", it).apply() }
                SettingsIconSwitch("الطلبات والعروض", "حالة الطلبات والعروض التجارية", Icons.Default.ShoppingBag, notifyCommerce) { notifyCommerce = it; prefs.edit().putBoolean("notify_commerce", it).apply() }
                SettingsNote("هذه التفضيلات محلية على هذا الجهاز وتتحكم بتصنيف العرض فقط. لا ندّعي أنها توقف إشعارات النظام أو خادم Push؛ مزامنة Push تحتاج خدمة تفضيلات على الخادم.")
            }
            "appearance" -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("وضع العرض", fontWeight = FontWeight.Bold)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AppearancePreviewCard("الوضع الفاتح", selected = !darkMode, dark = false, modifier = Modifier.weight(1f)) { onDarkModeChange(false) }
                            AppearancePreviewCard("الوضع الداكن", selected = darkMode, dark = true, modifier = Modifier.weight(1f)) { onDarkModeChange(true) }
                        }
                        SettingsNote("اضغط على المعاينة لتبديل المظهر فوراً. يُحفظ اختيارك على هذا الجهاز.")
                    }
                }
                SettingsNote("الوضع الداكن يريح العين في الإضاءة المنخفضة ويوفر شحن البطارية على الشاشات AMOLED.")
            }
            "help" -> Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("مركز المساعدة", fontWeight = FontWeight.Bold)
                    SettingsNote("قبل الإبلاغ عن مشكلة: حدّث التطبيق، تحقق من اتصال الإنترنت، ثم أعد المحاولة. لا ترسل كلمة المرور أو رموز التحقق إلى فريق الدعم.")
                    SettingsAction("فشل تسجيل الدخول", "تحقق من اسم المستخدم أو البريد أو الهاتف، ثم استخدم استعادة كلمة المرور.", Icons.Default.Login) { status = "استخدم خيار استعادة كلمة المرور من شاشة تسجيل الدخول." }
                    SettingsAction("مشكلة في الصور أو الفيديو", "تحقق من إذن الصور والميكروفون وحجم الملف والاتصال.", Icons.Default.PermMedia) { status = "يمكنك مراجعة أذونات التطبيق من إعدادات الجهاز." }
                    SettingsAction("مشكلة في الحساب", "راجع بيانات الحساب والأمان والجلسات النشطة.", Icons.Default.ManageAccounts) { status = "افتح مركز الحساب أو الأمان من قائمة الإعدادات." }
                }
            }
            "legal" -> Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("الشروط والخصوصية", fontWeight = FontWeight.Bold)
                    // The policy text is published by the project owner at a fixed URL set at build time (AUDIT_REPORT #7).
                    if (BuildConfig.PRIVACY_POLICY_URL.isNotBlank()) Button(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.PRIVACY_POLICY_URL))) } }, modifier = Modifier.fillMaxWidth()) { Text("عرض سياسة الخصوصية والشروط") }
                    else SettingsNote("لا يحتوي الإصدار الحالي على نصوص قانونية معتمدة قابلة للعرض من الخادم. لن نعرض ملخصاً على أنه بديل عن الشروط الرسمية. يجب نشر نسخ معتمدة من شروط الاستخدام وسياسة الخصوصية قبل إطلاق الخدمة للجمهور.")
                    SettingsNote("إرشادات الخصوصية الحالية: لا تشارك كلمة المرور أو رمز OTP، راجع الحسابات المحظورة، وامنح إذن الموقع عند الحاجة فقط.")
                }
            }
            "about" -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                    Box(Modifier.fillMaxWidth().background(SouqBrandGradient).padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.12f)).padding(4.dp), contentAlignment = Alignment.Center) { SouqBrandMark(Modifier.fillMaxSize()) }
                            Spacer(Modifier.width(14.dp))
                            Column {
                                Text("GLOBAL SOUQ", color = Color.White, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleLarge)
                                Text("سوق عالمي بين يديك", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AboutRow("الإصدار", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                        AboutRow("اللغة", language)
                        AboutRow("بيئة الاتصال", apiHost)
                        HorizontalDivider()
                        Button(onClick = {
                            val text = "GLOBAL SOUQ ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) | Android ${Build.VERSION.RELEASE} | ${Build.MANUFACTURER} ${Build.MODEL}"
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("GLOBAL SOUQ diagnostics", text))
                            status = "تم نسخ معلومات الإصدار والجهاز. لا تتضمن كلمة المرور أو بيانات الجلسة."
                        }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.ContentCopy, null); Spacer(Modifier.width(8.dp)); Text("نسخ معلومات التشخيص") }
                    }
                }
                UpdateCheckCard(language)
                ServerConnectionCard(language)
            }
            else -> Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(entry.icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
                    Text(entry.subtitle, fontWeight = FontWeight.SemiBold)
                    SettingsNote("هذا القسم متاح من شاشة الإعدادات الرئيسية.")
                }
            }
        }
        if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
    }

    if (passwordDialog) AlertDialog(
        onDismissRequest = { if (!loading) { passwordDialog = false; currentPassword = ""; newPassword = ""; confirmPassword = ""; passwordVisible = false } },
        title = { Text("تغيير كلمة المرور") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(currentPassword, { currentPassword = it }, modifier = Modifier.fillMaxWidth(), label = { Text("كلمة المرور الحالية") }, singleLine = true, visualTransformation = if (passwordVisible) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation())
                OutlinedTextField(newPassword, { newPassword = it }, modifier = Modifier.fillMaxWidth(), label = { Text("كلمة المرور الجديدة") }, singleLine = true, visualTransformation = if (passwordVisible) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation())
                OutlinedTextField(confirmPassword, { confirmPassword = it }, modifier = Modifier.fillMaxWidth(), label = { Text("تأكيد كلمة المرور") }, singleLine = true, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
                TextButton(onClick = { passwordVisible = !passwordVisible }) { Text(if (passwordVisible) "إخفاء كلمة المرور" else "إظهار كلمة المرور") }
                SettingsNote("استخدم كلمة مرور قوية من 12 حرفاً على الأقل. لا تشاركها مع أي شخص.")
            }
        },
        confirmButton = { TextButton(enabled = !loading && currentPassword.isNotEmpty() && ProfileSettingsValidation.isValidPassword(newPassword) && newPassword == confirmPassword && newPassword != currentPassword, onClick = { scope.launch {
            loading = true
            try {
                val changed = withContext(Dispatchers.IO) { ApiClient.changePassword(context, currentPassword, newPassword) }
                if (changed.ok) { passwordDialog = false; currentPassword = ""; newPassword = ""; confirmPassword = ""; passwordVisible = false; sessions = sessions.filter { it.optBoolean("is_current") }; status = "تم تغيير كلمة المرور وإبطال جلسات الأجهزة الأخرى وفق الخادم." }
                else status = "فشل تغيير كلمة المرور (${changed.status}). تحقق من كلمة المرور الحالية وسياسة كلمة المرور."
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) { status = "تعذر الاتصال بالخادم لتغيير كلمة المرور." }
            finally { loading = false }
        } }) { Text(if (loading) "جارٍ التغيير…" else "تأكيد التغيير") } },
        dismissButton = { TextButton(enabled = !loading, onClick = { passwordDialog = false; currentPassword = ""; newPassword = ""; confirmPassword = ""; passwordVisible = false }) { Text("إلغاء") } }
    )

    revokeTarget?.let { target ->
        val targetId = target.optString("session_id")
        AlertDialog(
            onDismissRequest = { if (!loading) revokeTarget = null },
            title = { Text("إنهاء جلسة الجهاز؟") },
            text = { Text("سيتم تسجيل خروج هذا الجهاز من حسابك. لن تتأثر الجلسة الحالية.") },
            confirmButton = {
                TextButton(enabled = !loading, onClick = { scope.launch {
                    loading = true
                    try {
                        val result = withContext(Dispatchers.IO) { ApiClient.revokeDeviceSession(context, targetId) }
                        if (result.ok) {
                            sessions = sessions.filterNot { it.optString("session_id") == targetId }
                            status = "تم تسجيل خروج الجهاز المحدد."
                            revokeTarget = null
                        } else status = "تعذر إبطال الجلسة (${result.status})."
                    } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                    catch (_: Exception) { status = "تعذر الاتصال بالخادم لإنهاء الجلسة." }
                    finally { loading = false }
                } }) { Text("إنهاء الجلسة") }
            },
            dismissButton = { TextButton(enabled = !loading, onClick = { revokeTarget = null }) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun SettingsDetailScreen(
    language: String,
    isMerchant: Boolean,
    onLanguage: (String) -> Unit,
    initialSection: String,
    pageTitle: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("gsq_settings", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(initialSection) }
    var secureScreen by remember { mutableStateOf(SouqSecurity.secureScreenEnabled(context)) }
    var privateAccount by remember { mutableStateOf(prefs.getBoolean("privacy_private_account", false)) }
    var messageRequests by remember { mutableStateOf(prefs.getBoolean("message_requests", true)) }
    var activityStatus by remember { mutableStateOf(prefs.getBoolean("activity_status", true)) }
    var readReceipts by remember { mutableStateOf(prefs.getBoolean("read_receipts", true)) }
    var storyReplies by remember { mutableStateOf(prefs.getBoolean("story_replies", true)) }
    var commentsEnabled by remember { mutableStateOf(prefs.getBoolean("comments_enabled", true)) }
    var merchantDialog by remember { mutableStateOf(false) }
    var blockedAccounts by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    var mutedAccounts by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    var followRequests by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    var verificationStatus by remember { mutableStateOf("لا يوجد طلب توثيق سابق.") }
    var creatorFollowerCount by remember { mutableStateOf(0) }
    var creatorEligible by remember { mutableStateOf(false) }
    var creatorInsightsSummary by remember { mutableStateOf("لم يتم تحميل الرؤى بعد.") }
    var channelDialog by remember { mutableStateOf(false) }
    var channelName by remember { mutableStateOf("") }
    var channelDescription by remember { mutableStateOf("") }
    var savedPostsDialog by remember { mutableStateOf(false) }
    var savedPostsSummary by remember { mutableStateOf("لا توجد منشورات محفوظة.") }
    var serverStatus by remember { mutableStateOf("جارٍ مزامنة إعدادات الحساب…") }
    var verificationDialog by remember { mutableStateOf(false) }
    var verificationEvidence by remember { mutableStateOf("") }
    var legalName by remember { mutableStateOf("") }
    var registrationNumber by remember { mutableStateOf("") }
    var taxNumber by remember { mutableStateOf("") }
    var countryId by remember { mutableStateOf("") }
    var countryName by remember { mutableStateOf("اختر الدولة") }
    var storeName by remember { mutableStateOf("") }
    var storeType by remember { mutableStateOf("retail") }
    var contactPhone by remember { mutableStateOf("") }
    var storeTypeMenu by remember { mutableStateOf(false) }
    var serverIsMerchant by remember { mutableStateOf(false) }
    var publishingSummary by remember { mutableStateOf("جارٍ تحميل صلاحيات النشر…") }
    var merchantApplicationStatus by remember { mutableStateOf("none") }
    var merchantStores by remember { mutableStateOf(emptyList<Triple<String, String, String>>()) }
    var catalogCategories by remember { mutableStateOf(emptyList<Triple<String, String, String>>()) }
    var activeStoreId by remember { mutableStateOf("") }
    var productDialog by remember { mutableStateOf(false) }
    var productCategoryId by remember { mutableStateOf("") }
    var productCategorySlug by remember { mutableStateOf("") }
    var productCategoryMenu by remember { mutableStateOf(false) }
    var productTitle by remember { mutableStateOf("") }
    var productSku by remember { mutableStateOf("") }
    var productDescription by remember { mutableStateOf("") }
    var productPrice by remember { mutableStateOf("") }
    var productCurrency by remember { mutableStateOf("") }
    var countriesMenu by remember { mutableStateOf(false) }
    var countries by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    LaunchedEffect(Unit) {
        val publishing = withContext(Dispatchers.IO) { ApiClient.publishingPermissions(context) }
        if (publishing.ok) try {
            val p = JSONObject(publishing.body)
            serverIsMerchant = p.optBoolean("is_merchant", false)
            merchantApplicationStatus = p.optString("merchant_application_status", "none")
            publishingSummary = if (serverIsMerchant) "حساب تاجر معتمد. يمكنك النشر في أقسام الجوالات واللابتوبات وقطع الصيانة." else when (merchantApplicationStatus) {
                "pending" -> "طلب التحويل إلى تاجر قيد المراجعة اليدوية. حسابك يبقى عادياً حتى الموافقة."
                "rejected" -> "تم رفض آخر طلب تاجر. يمكنك التواصل مع إدارة المنصة لمعرفة السبب."
                "needs_information" -> "طلب التاجر يحتاج إلى معلومات إضافية."
                else -> "حساب عادي: يمكنك نشر المنشورات والقصص وReels. نشر المنتجات وإدارة المتجر والقنوات التجارية يتطلب موافقة الإدارة على طلب التاجر."
            }
        } catch (_: Exception) { publishingSummary = "تعذر قراءة صلاحيات النشر من الخادم." }
        else publishingSummary = "تعذر تحميل صلاحيات النشر من الخادم."
        if (serverIsMerchant) {
            val storesResult = withContext(Dispatchers.IO) { ApiClient.myStores(context) }
            if (storesResult.ok) try {
                val arr = org.json.JSONArray(storesResult.body)
                merchantStores = (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { Triple(it.optString("store_id"), souqCleanText(it.optString("name")).ifBlank { "متجر" }, it.optString("approval_status")) } }
                activeStoreId = merchantStores.firstOrNull { it.third == "approved" }?.first.orEmpty()
            } catch (_: Exception) { }
            val categoryResult = withContext(Dispatchers.IO) { ApiClient.marketplaceCategories(context) }
            if (categoryResult.ok) try {
                val arr = org.json.JSONArray(categoryResult.body)
                catalogCategories = (0 until arr.length()).mapNotNull { i ->
                    val item = arr.optJSONObject(i) ?: return@mapNotNull null
                    val slug = item.optString("slug")
                    if (slug !in setOf("phones", "laptops", "repair-parts")) return@mapNotNull null
                    val names = item.optJSONObject("names")
                    val label = names?.optString(language)?.takeIf { !it.isNullOrBlank() } ?: names?.optString("en") ?: names?.optString("ar") ?: slug
                    Triple(item.optString("id"), slug, label)
                }
                if (catalogCategories.isNotEmpty()) { productCategoryId = catalogCategories.first().first; productCategorySlug = catalogCategories.first().second }
            } catch (_: Exception) { }
        }
        // These requests are independent. Launch them together instead of waiting for each
        // network round-trip serially; this substantially reduces settings-screen load time.
        val settingsRequests = coroutineScope {
            val socialTask = async(Dispatchers.IO) { ApiClient.socialSettings(context) }
            val blocksTask = async(Dispatchers.IO) { ApiClient.blockedAccounts(context) }
            val mutesTask = async(Dispatchers.IO) { ApiClient.socialMutes(context) }
            val followsTask = async(Dispatchers.IO) { ApiClient.followRequests(context) }
            val verificationTask = async(Dispatchers.IO) { ApiClient.accountVerificationStatus(context) }
            val entitlementsTask = async(Dispatchers.IO) { ApiClient.creatorEntitlements(context) }
            val insightsTask = async(Dispatchers.IO) { ApiClient.creatorInsights(context) }
            val countriesTask = async(Dispatchers.IO) { ApiClient.countries(context) }
            listOf(
                socialTask.await(), blocksTask.await(), mutesTask.await(), followsTask.await(),
                verificationTask.await(), entitlementsTask.await(), insightsTask.await(), countriesTask.await()
            )
        }
        val social = settingsRequests[0]
        if (social.ok) {
            try {
                val data = JSONObject(social.body)
                privateAccount = data.optBoolean("is_private", false)
                messageRequests = data.optBoolean("allow_message_requests", true)
                activityStatus = data.optBoolean("show_activity_status", true)
                readReceipts = data.optBoolean("read_receipts", true)
                storyReplies = data.optBoolean("allow_story_replies", true)
                commentsEnabled = data.optBoolean("allow_comments", true)
                serverStatus = "تمت مزامنة إعدادات الخصوصية مع الخادم."
            } catch (_: Exception) { serverStatus = "تعذر قراءة إعدادات الخادم." }
        } else serverStatus = "تعذر الاتصال بإعدادات الحساب؛ لن يتم اعتماد تغييرات الخصوصية حتى نجاح المزامنة."
        val blocks = settingsRequests[1]
        if (blocks.ok) try {
            val data = org.json.JSONArray(blocks.body)
            blockedAccounts = (0 until data.length()).mapNotNull { idx -> data.optJSONObject(idx)?.let { it.optString("user_id") to souqCleanText(it.optString("username")).ifBlank { "مستخدم" } } }
        } catch (_: Exception) { serverStatus = "تعذر قراءة قائمة الحسابات المحظورة." }
        val mutes = settingsRequests[2]
        if (mutes.ok) try {
            val data = org.json.JSONArray(mutes.body)
            mutedAccounts = (0 until data.length()).mapNotNull { idx -> data.optJSONObject(idx)?.let { it.optString("user_id") to souqCleanText(it.optString("username")).ifBlank { "مستخدم" } } }
        } catch (_: Exception) { serverStatus = "تعذر قراءة قائمة الحسابات المكتومة." }
        val pendingFollows = settingsRequests[3]
        if (pendingFollows.ok) try {
            val data = org.json.JSONArray(pendingFollows.body)
            followRequests = (0 until data.length()).mapNotNull { idx -> data.optJSONObject(idx)?.let { it.optString("user_id") to souqCleanText(it.optString("username")).ifBlank { "مستخدم" } } }
        } catch (_: Exception) { serverStatus = "تعذر قراءة طلبات المتابعة." }
        val verification = settingsRequests[4]
        if (verification.ok) try {
            val data = JSONObject(verification.body)
            verificationStatus = if (data.optBoolean("is_verified", false)) "حسابك موثّق ✓" else if (data.optString("status").isBlank()) "لا يوجد طلب توثيق سابق." else {
                val note = souqCleanText(data.optString("reviewer_note"))
                if (note.isBlank()) "حالة طلب التوثيق: ${data.optString("status")}." else "حالة طلب التوثيق: ${data.optString("status")}. $note"
            }
        } catch (_: Exception) { verificationStatus = "تعذر قراءة حالة التوثيق." }
        val entitlements = settingsRequests[5]
        if (entitlements.ok) try { JSONObject(entitlements.body).let { creatorFollowerCount = it.optInt("follower_count"); creatorEligible = it.optBoolean("channel_eligible") } } catch (_: Exception) { serverStatus = "تعذر قراءة صلاحيات القنوات." }
        val insights = settingsRequests[6]
        if (insights.ok) try {
            val data = JSONObject(insights.body); val content = data.optJSONArray("content") ?: org.json.JSONArray()
            var views = 0; var likes = 0; var comments = 0; var shares = 0
            for (i in 0 until content.length()) { val item = content.optJSONObject(i) ?: continue; views += item.optInt("views"); likes += item.optInt("likes"); comments += item.optInt("comments"); shares += item.optInt("shares") }
            creatorInsightsSummary = "آخر 30 يوماً: $views مشاهدة، $likes إعجاب، $comments تعليق، $shares مشاركة."
        } catch (_: Exception) { creatorInsightsSummary = "تعذر قراءة بيانات الرؤى." }
        val response = settingsRequests[7]
        if (response.ok) try {
            val data = JSONObject(response.body).optJSONArray("data") ?: org.json.JSONArray()
            countries = (0 until data.length()).mapNotNull { index ->
                val item = data.optJSONObject(index) ?: return@mapNotNull null
                val names = item.optJSONObject("names")
                val label = names?.optString(language)?.takeIf { !it.isNullOrBlank() } ?: names?.optString("en") ?: item.optString("iso2")
                item.optString("id").takeIf { it.isNotBlank() }?.let { it to label }
            }
        } catch (_: Exception) { }
    }
    var merchantStatus by remember { mutableStateOf("") }
    var permissionSummary by remember { mutableStateOf("") }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        val granted = results.filterValues { it }.keys
        val denied = results.filterValues { !it }.keys
        permissionSummary = buildString {
            if (granted.isNotEmpty()) append("تم السماح: ${granted.joinToString { it.substringAfterLast('.') }}. ")
            if (denied.isNotEmpty()) append("لم يتم السماح: ${denied.joinToString { it.substringAfterLast('.') }}")
            if (isEmpty()) append("لم يتم تغيير الأذونات")
        }
    }

    fun save(key: String, value: Boolean) { prefs.edit().putBoolean(key, value).apply() }
    var pendingSocialKeys by remember { mutableStateOf(setOf<String>()) }
    fun applyConfirmedSocialValue(key: String, value: Boolean) {
        save(key, value)
        when (key) {
            "privacy_private_account" -> privateAccount = value
            "message_requests" -> messageRequests = value
            "activity_status" -> activityStatus = value
            "read_receipts" -> readReceipts = value
            "story_replies" -> storyReplies = value
            "comments_enabled" -> commentsEnabled = value
        }
    }
    fun persistSocial(key: String, value: Boolean) {
        if (key in pendingSocialKeys) return
        val serverKey = when (key) {
            "privacy_private_account" -> "is_private"
            "message_requests" -> "allow_message_requests"
            "activity_status" -> "show_activity_status"
            "read_receipts" -> "read_receipts"
            "story_replies" -> "allow_story_replies"
            "comments_enabled" -> "allow_comments"
            else -> key
        }
        pendingSocialKeys = pendingSocialKeys + key
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) { ApiClient.updateSocialSettings(context, JSONObject().put(serverKey, value)) }
                if (result.ok) {
                    serverStatus = "تم حفظ الإعداد على الخادم."
                    applyConfirmedSocialValue(key, value)
                } else {
                    serverStatus = "فشل حفظ الإعداد على الخادم (${result.status}). جارٍ استرجاع القيمة المؤكدة…"
                    val current = withContext(Dispatchers.IO) { ApiClient.socialSettings(context) }
                    if (current.ok) {
                        val data = JSONObject(current.body)
                        val confirmed = when (key) {
                            "privacy_private_account" -> data.optBoolean("is_private", false)
                            "message_requests" -> data.optBoolean("allow_message_requests", true)
                            "activity_status" -> data.optBoolean("show_activity_status", true)
                            "read_receipts" -> data.optBoolean("read_receipts", true)
                            "story_replies" -> data.optBoolean("allow_story_replies", true)
                            "comments_enabled" -> data.optBoolean("allow_comments", true)
                            else -> value
                        }
                        applyConfirmedSocialValue(key, confirmed)
                        serverStatus = "لم يُحفظ التغيير؛ أُعيدت القيمة المؤكدة من الخادم."
                    } else {
                        serverStatus = "فشل الحفظ وتعذر تأكيد القيمة من الخادم. أعد فتح الإعدادات عند توفر الاتصال."
                    }
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // A transport exception is also a failed write: never leave an unconfirmed
                // optimistic value stored locally as if the server accepted it.
                try {
                    val current = withContext(Dispatchers.IO) { ApiClient.socialSettings(context) }
                    if (current.ok) {
                        val data = JSONObject(current.body)
                        val confirmed = when (key) {
                            "privacy_private_account" -> data.optBoolean("is_private", false)
                            "message_requests" -> data.optBoolean("allow_message_requests", true)
                            "activity_status" -> data.optBoolean("show_activity_status", true)
                            "read_receipts" -> data.optBoolean("read_receipts", true)
                            "story_replies" -> data.optBoolean("allow_story_replies", true)
                            "comments_enabled" -> data.optBoolean("allow_comments", true)
                            else -> value
                        }
                        applyConfirmedSocialValue(key, confirmed)
                    }
                } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                catch (_: Exception) { }
                serverStatus = "تعذر الاتصال بالخادم؛ لم يتم تأكيد حفظ الإعداد. تحقق من الحالة قبل المتابعة."
            } finally {
                pendingSocialKeys = pendingSocialKeys - key
            }
        }
    }
    fun toggleSection(id: String) { expanded = if (expanded == id) "" else id }

    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 28.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع") }
                Column(Modifier.weight(1f)) {
                    Text(pageTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("إعدادات GLOBAL SOUQ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Box(Modifier.size(42.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(13.dp)).padding(3.dp), contentAlignment = Alignment.Center) { SouqBrandMark(Modifier.fillMaxSize()) }
            }
        }
        item {
            SettingsGroup("saved", "العناصر المحفوظة", "المنشورات التي تحفظها", Icons.Default.Bookmark, expanded, ::toggleSection) {
                SettingsAction("المنشورات المحفوظة", "عرض المنشورات التي حفظتها", Icons.Default.Bookmark) {
                    scope.launch {
                        val result = withContext(Dispatchers.IO) { ApiClient.savedSocialPosts(context) }
                        if (result.ok) try {
                            val array = org.json.JSONArray(result.body)
                            savedPostsSummary = if (array.length() == 0) "لا توجد منشورات محفوظة." else buildString {
                                for (index in 0 until array.length()) { val item = array.optJSONObject(index) ?: continue; append("• ").append(souqCleanText(item.optString("body")).ifBlank { "منشور يحتوي على وسائط" }).append("\n\n") }
                            }
                            savedPostsDialog = true
                        } catch (_: Exception) { serverStatus = "تعذر قراءة المنشورات المحفوظة." }
                        else serverStatus = "تعذر تحميل المنشورات المحفوظة (${result.status})."
                    }
                }
            }
        }
        item {
            SettingsGroup("privacy", "خصوصية الحساب", "عام أو خاص", Icons.Default.Lock, expanded, ::toggleSection) {
                SettingsSwitch("منع لقطات الشاشة والتسجيل", "يمنع التقاط شاشة التطبيق أو تسجيله بالفيديو، ويخفي معاينته من قائمة التطبيقات الأخيرة", secureScreen) {
                    secureScreen = it
                    SouqSecurity.setSecureScreen(context, it)
                    (context as? android.app.Activity)?.let { activity -> SouqSecurity.applyFlagSecure(activity, it) }
                }
                SettingsSwitch("حساب خاص", "يطبق الخادم الخصوصية على المنشورات والقصص", privateAccount, enabled = "privacy_private_account" !in pendingSocialKeys) {
                    privateAccount = it; persistSocial("privacy_private_account", it)
                }
                SettingsNote("الخصوصية محفوظة في PostgreSQL. الحساب الخاص يحوّل المتابعات الجديدة إلى طلبات موافقة.")
                if (privateAccount) {
                    Text("${uiText(language, "طلبات المتابعة", "Follow requests", "داواکاری بەدواداچوون")} (${followRequests.size})", fontWeight = FontWeight.SemiBold)
                    if (followRequests.isEmpty()) SettingsNote("لا توجد طلبات متابعة معلّقة.")
                    followRequests.forEach { (requesterId, username) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("@$username", Modifier.weight(1f))
                            TextButton(onClick = { scope.launch { val result = withContext(Dispatchers.IO) { ApiClient.reviewFollowRequest(context, requesterId, true) }; if (result.ok) followRequests = followRequests.filterNot { it.first == requesterId } else serverStatus = "تعذر قبول طلب المتابعة." } }) { Text("قبول") }
                            TextButton(onClick = { scope.launch { val result = withContext(Dispatchers.IO) { ApiClient.reviewFollowRequest(context, requesterId, false) }; if (result.ok) followRequests = followRequests.filterNot { it.first == requesterId } else serverStatus = "تعذر رفض طلب المتابعة." } }) { Text("رفض") }
                        }
                    }
                }
            }
        }
        item {
            SettingsGroup("blocked", "الحسابات المحظورة", "إدارة الأشخاص الذين حظرتهم", Icons.Default.Block, expanded, ::toggleSection) {
                if (blockedAccounts.isEmpty()) SettingsNote("لا توجد حسابات محظورة حالياً.")
                blockedAccounts.forEach { (userId, username) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("@$username", Modifier.weight(1f))
                        TextButton(onClick = { scope.launch { val result = withContext(Dispatchers.IO) { ApiClient.unblockAccount(context, userId) }; if (result.ok) blockedAccounts = blockedAccounts.filterNot { it.first == userId } else serverStatus = "تعذر إلغاء الحظر." } }) { Text("إلغاء الحظر") }
                    }
                }
                SettingsNote("قائمة الحظر موحدة ومخزنة على الخادم، وتُزامن مع حماية المحادثات.")
            }
        }
        item {
            SettingsGroup("muted", "الحسابات المكتومة", "إدارة الحسابات التي أخفيت منشوراتها", Icons.Default.VolumeOff, expanded, ::toggleSection) {
                if (mutedAccounts.isEmpty()) SettingsNote("لا توجد حسابات مكتومة حالياً.")
                mutedAccounts.forEach { (userId, username) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("@$username", Modifier.weight(1f))
                        TextButton(onClick = { scope.launch {
                            val result = withContext(Dispatchers.IO) { ApiClient.socialMute(context, userId, false) }
                            if (result.ok) { mutedAccounts = mutedAccounts.filterNot { it.first == userId }; serverStatus = "تم إلغاء كتم الحساب." }
                            else serverStatus = "تعذر إلغاء كتم الحساب (${result.status})."
                        } }) { Text("إلغاء الكتم") }
                    }
                }
            }
        }
        item {
            SettingsGroup("messages", "رسائل وردود القصص", "طلبات المراسلة وحالة النشاط ومؤشرات القراءة", Icons.Default.Mail, expanded, ::toggleSection) {
                SettingsSwitch("طلبات المراسلة", "السماح بعرض طلبات المراسلة", messageRequests, enabled = "message_requests" !in pendingSocialKeys) { messageRequests = it; persistSocial("message_requests", it) }
                SettingsSwitch("عرض حالة النشاط", "إظهار أنك متصل أو آخر ظهور", activityStatus, enabled = "activity_status" !in pendingSocialKeys) { activityStatus = it; persistSocial("activity_status", it) }
                SettingsSwitch("مؤشرات قراءة الرسائل", "إظهار علامة تمت القراءة", readReceipts, enabled = "read_receipts" !in pendingSocialKeys) { readReceipts = it; persistSocial("read_receipts", it) }
                SettingsSwitch("الردود على القصص", "السماح بالرد على القصص", storyReplies, enabled = "story_replies" !in pendingSocialKeys) { storyReplies = it; persistSocial("story_replies", it) }
                SettingsNote("إعداد ردود القصص يطبّق على القصص الفعالة، ويُمنع الرد عند تعطيله أو عند الحظر أو غياب صلاحية مشاهدة القصة.")
            }
        }
        item {
            SettingsGroup("comments", "التعليقات", "التحكم بالتعليقات والتفاعل", Icons.Default.ModeComment, expanded, ::toggleSection) {
                SettingsSwitch("السماح بالتعليقات", "تفضيل إظهار/السماح بالتعليقات", commentsEnabled, enabled = "comments_enabled" !in pendingSocialKeys) { commentsEnabled = it; persistSocial("comments_enabled", it) }
                SettingsNote("يمنع الخادم التعليقات الجديدة على المنشورات عند إيقاف هذا الخيار.")
            }
        }
        item {
            SettingsGroup("permissions", "أذونات الجهاز", "الميكروفون", Icons.Default.PermDeviceInformation, expanded, ::toggleSection) {
                // Only permissions the app declares and uses: microphone for voice messages. Location is asked
                // where it is used. No camera/notification code exists, contacts was never declared, and every
                // picker uses GetContent, which needs no media permission (AUDIT_REPORT #5/#18).
                val requested = listOf(Manifest.permission.RECORD_AUDIO)
                requested.forEach { permission ->
                    val granted = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(permissionLabel(permission), Modifier.weight(1f))
                        Text(if (granted) "مسموح" else "غير مسموح", color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                    }
                }
                Button(onClick = { permissionLauncher.launch(requested.toTypedArray()) }, modifier = Modifier.fillMaxWidth()) { Text("طلب أذونات الجهاز") }
                OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) }, modifier = Modifier.fillMaxWidth()) { Text("فتح إعدادات التطبيق") }
                if (permissionSummary.isNotBlank()) Text(permissionSummary, style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            SettingsGroup("language", "اللغات والترجمة", "سبع لغات: العربية والكردية والإنجليزية والتركية والروسية والفرنسية والألمانية", Icons.Default.Language, expanded, ::toggleSection) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SouqLanguages.all.forEach { langOption ->
                        FilterChip(selected = language == langOption.code, onClick = { onLanguage(langOption.code) }, label = { Text(langOption.label) })
                    }
                }
                SettingsNote("تغيير اللغة يحدّث اتجاه الواجهة تلقائياً. ترجمة محتوى المستخدمين تحتاج خدمة ترجمة منفصلة.")
            }
        }
        item {
            SettingsGroup("merchant", "تبديل الحساب إلى تاجر", "تقديم طلب تفعيل حساب تجاري", Icons.Default.Store, expanded, ::toggleSection) {
                SettingsNote(publishingSummary)
                if (isMerchant || serverIsMerchant) {
                    Text("حسابك مفعّل كتاجر.", fontWeight = FontWeight.SemiBold)
                    SettingsNote("يمكنك النشر في الأقسام الثلاثة: الجوالات، اللابتوبات، وقطع الصيانة. حساب التاجر يحتفظ أيضاً بإمكانية نشر Reels.")
                    Text("متاجرك", fontWeight = FontWeight.SemiBold)
                    if (merchantStores.isEmpty()) SettingsNote("لم يتم تحميل متجرك بعد أو لا يوجد متجر مرتبط بالحساب.")
                    merchantStores.forEach { (storeId, name, status) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(name, Modifier.weight(1f))
                            Text(if (status == "approved") "معتمد" else "قيد المراجعة", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (activeStoreId.isNotBlank()) {
                        Button(onClick = { productDialog = true }, modifier = Modifier.fillMaxWidth()) { Text("إضافة منتج إلى المتجر") }
                        SettingsNote("يتم رفض النشر من الخادم إذا لم يكن المتجر معتمداً أو إذا لم يطابق نوع المنتج أحد الأقسام الثلاثة.")
                    } else SettingsNote("يظهر نشر المنتجات بعد اعتماد المتجر المرتبط بطلب التاجر.")
                } else {
                    Text("يتطلب التحويل إرسال بيانات المحل، ثم يتواصل معك مالك المنصة للتحقق من وجود المحل واعتماد الطلب يدوياً. لا تتحول إلى تاجر بمجرد إرسال الطلب.")
                    Button(onClick = { merchantDialog = true }, modifier = Modifier.fillMaxWidth()) { Text("تقديم طلب التحويل إلى تاجر") }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text("توثيق الحساب", fontWeight = FontWeight.SemiBold)
                SettingsNote(verificationStatus)
                Button(onClick = { verificationDialog = true }, modifier = Modifier.fillMaxWidth()) { Text("تقديم طلب توثيق الحساب") }
                Text("${uiText(language, "المتابعون", "Followers", "شوێنکەوتووان")}: $creatorFollowerCount", style = MaterialTheme.typography.bodyMedium)
                SettingsNote(if (creatorEligible && (isMerchant || serverIsMerchant)) "أصبحت مؤهلاً لميزات القنوات ورؤى الفيديو وفق عدّاد الخادم." else "ميزة القنوات ورؤى الفيديو للتاجر فقط، وتُفتح عند 500 متابع حقيقي. المتبقي: ${maxOf(0, 500-creatorFollowerCount)}.")
                Text("القنوات ورؤى الفيديو", fontWeight = FontWeight.SemiBold)
                if (creatorEligible && (isMerchant || serverIsMerchant)) {
                    Button(onClick = { channelDialog = true }, modifier = Modifier.fillMaxWidth()) { Text("إنشاء قناة") }
                    SettingsNote("${creatorInsightsSummary} يتم احتساب المتابعين من قاعدة البيانات، ويعيد الخادم رفض الإنشاء إذا انخفض العدد عن 500.")
                } else SettingsNote("تُفتح القنوات ورؤى الفيديو عند 500 متابع حقيقي. المتبقي: ${maxOf(0, 500-creatorFollowerCount)}.")
                Text("الأقسام التجارية", fontWeight = FontWeight.SemiBold)
                SettingsNote("الجوالات واللابتوبات تقبل منتجات physical، وقطع الصيانة تقبل repair_part. يتحقق الخادم من القسم ونوع المنتج والمتجر المعتمد.")
                if (merchantStatus.isNotBlank()) Text(merchantStatus, style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    if (serverStatus.isNotBlank()) Text(serverStatus, Modifier.fillMaxWidth().padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

    if (productDialog) {
        AlertDialog(onDismissRequest = { productDialog = false }, title = { Text("إضافة منتج") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    OutlinedButton(onClick = { productCategoryMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(catalogCategories.firstOrNull { it.first == productCategoryId }?.third ?: "اختر القسم")
                    }
                    DropdownMenu(expanded = productCategoryMenu, onDismissRequest = { productCategoryMenu = false }) {
                        catalogCategories.forEach { (id, slug, label) -> DropdownMenuItem(text = { Text(label) }, onClick = { productCategoryId = id; productCategorySlug = slug; productCategoryMenu = false }) }
                    }
                }
                OutlinedTextField(productTitle, { productTitle = it }, label = { Text("اسم المنتج") }, singleLine = true)
                OutlinedTextField(productSku, { productSku = it }, label = { Text("رمز المنتج SKU") }, singleLine = true)
                OutlinedTextField(productDescription, { productDescription = it }, label = { Text("الوصف") }, minLines = 2)
                OutlinedTextField(productPrice, { productPrice = it }, label = { Text("السعر") }, singleLine = true)
                OutlinedTextField(productCurrency, { productCurrency = it.uppercase().take(3) }, label = { Text("رمز العملة مثل EUR") }, singleLine = true)
                SettingsNote(if (productCategorySlug == "repair-parts") "سيتم إنشاء المنتج بنوع repair_part." else "سيتم إنشاء المنتج بنوع physical.")
            } },
            confirmButton = { TextButton(enabled = productCategoryId.isNotBlank() && productTitle.isNotBlank() && productSku.isNotBlank() && productPrice.toBigDecimalOrNull() != null && productCurrency.length == 3,
                onClick = { scope.launch {
                    val decimalPrice = productPrice.toBigDecimalOrNull()
                    if (decimalPrice == null || decimalPrice.scale() > 2 || decimalPrice.signum() < 0) { serverStatus = "السعر غير صالح؛ استخدم رقماً موجباً مع منزلتين عشريتين كحد أقصى."; return@launch }
                    val minor = decimalPrice.movePointRight(2).toLong()
                    val productType = if (productCategorySlug == "repair-parts") "repair_part" else "physical"
                    val result = withContext(Dispatchers.IO) { ApiClient.createMerchantProduct(context, activeStoreId, productCategoryId, productSku.trim(), productTitle.trim(), productDescription.trim(), productType, minor, productCurrency) }
                    serverStatus = if (result.ok) "تم نشر المنتج بنجاح." else "تعذر نشر المنتج: ${result.errorText(language)}"
                    if (result.ok) productDialog = false
                } }) { Text("نشر المنتج") } },
            dismissButton = { TextButton(onClick = { productDialog = false }) { Text("إلغاء") } })
    }

    if (verificationDialog) {
        AlertDialog(onDismissRequest = { verificationDialog = false }, title = { Text("طلب توثيق الحساب") },
            text = { OutlinedTextField(verificationEvidence, { verificationEvidence = it }, label = { Text("معلومات وأدلة التوثيق (لا تضع كلمات مرور)") }, minLines = 3) },
            confirmButton = { TextButton(enabled = verificationEvidence.isNotBlank(), onClick = { scope.launch {
                val result = withContext(Dispatchers.IO) { ApiClient.submitAccountVerification(context, JSONObject().put("description", verificationEvidence.trim())) }
                serverStatus = if (result.ok) "تم إرسال طلب التوثيق وينتظر مراجعة الإدارة." else "تعذر إرسال طلب التوثيق: ${result.errorText(language)}"
                if (result.ok) verificationDialog = false
            } }) { Text("إرسال") } },
            dismissButton = { TextButton(onClick = { verificationDialog = false }) { Text("إلغاء") } })
    }

    if (savedPostsDialog) {
        AlertDialog(onDismissRequest = { savedPostsDialog = false }, title = { Text("المنشورات المحفوظة") },
            text = { Text(savedPostsSummary) }, confirmButton = { TextButton(onClick = { savedPostsDialog = false }) { Text("إغلاق") } })
    }

    if (channelDialog) {
        AlertDialog(onDismissRequest = { channelDialog = false }, title = { Text("إنشاء قناة") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(channelName, { channelName = it }, label = { Text("اسم القناة") }, singleLine = true)
                OutlinedTextField(channelDescription, { channelDescription = it }, label = { Text("وصف القناة") }, minLines = 2)
                Text(uiText(language, "إنشاء القناة متاح للحسابات التي لديها 500 متابع على الأقل.", "Channel creation is available to accounts with at least 500 followers.", "دروستکردنی کەناڵ بۆ ئەو هەژمانە بەردەستە کە لانیکەر 500 شوێنکەوتوویان هەیە."), style = MaterialTheme.typography.bodySmall)
            } },
            confirmButton = { TextButton(enabled = channelName.trim().length >= 2, onClick = { scope.launch {
                val result = withContext(Dispatchers.IO) { ApiClient.createCreatorChannel(context, channelName.trim(), channelDescription.trim()) }
                serverStatus = if (result.ok) "تم إنشاء القناة بنجاح." else "تعذر إنشاء القناة: ${result.errorText(language)}"
                if (result.ok) channelDialog = false
            } }) { Text("إنشاء") } },
            dismissButton = { TextButton(onClick = { channelDialog = false }) { Text("إلغاء") } })
    }

    if (merchantDialog) {
        AlertDialog(
            onDismissRequest = { merchantDialog = false },
            title = { Text("طلب حساب تاجر") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(legalName, { legalName = it }, label = { Text("الاسم القانوني للنشاط") }, singleLine = true)
                    OutlinedTextField(storeName, { storeName = it }, label = { Text("اسم المحل") }, singleLine = true)
                    Box {
                        OutlinedButton(onClick = { storeTypeMenu = true }, modifier = Modifier.fillMaxWidth()) { Text(if (storeType == "repair") "نوع المحل: صيانة" else "نوع المحل: بيع أجهزة") }
                        DropdownMenu(expanded = storeTypeMenu, onDismissRequest = { storeTypeMenu = false }) {
                            DropdownMenuItem(text = { Text("بيع أجهزة (جوالات ولابتوبات)") }, onClick = { storeType = "retail"; storeTypeMenu = false })
                            DropdownMenuItem(text = { Text("محل صيانة (قطع صيانة)") }, onClick = { storeType = "repair"; storeTypeMenu = false })
                        }
                    }
                    OutlinedTextField(contactPhone, { contactPhone = it }, label = { Text("رقم هاتف المحل بصيغة دولية (اختياري)") }, singleLine = true)
                    OutlinedTextField(registrationNumber, { registrationNumber = it }, label = { Text("رقم التسجيل (اختياري)") }, singleLine = true)
                    OutlinedTextField(taxNumber, { taxNumber = it }, label = { Text("الرقم الضريبي (اختياري)") }, singleLine = true)
                    Box {
                        OutlinedButton(onClick = { countriesMenu = true }, modifier = Modifier.fillMaxWidth()) { Text(countryName) }
                        DropdownMenu(expanded = countriesMenu, onDismissRequest = { countriesMenu = false }) {
                            countries.forEach { (id, name) -> DropdownMenuItem(text = { Text(name) }, onClick = { countryId = id; countryName = name; countriesMenu = false }) }
                        }
                    }
                    if (countries.isEmpty()) Text("تعذر تحميل قائمة الدول. تحقق من اتصال الخادم.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(enabled = legalName.isNotBlank() && storeName.isNotBlank() && countryId.isNotBlank(), onClick = {
                    val payload = JSONObject().put("legal_name", legalName.trim()).put("country_id", countryId.trim())
                        .put("store_name", storeName.trim()).put("store_type", storeType)
                    if (contactPhone.isNotBlank()) payload.put("contact_phone", contactPhone.trim())
                    if (registrationNumber.isNotBlank()) payload.put("registration_number", registrationNumber.trim())
                    if (taxNumber.isNotBlank()) payload.put("tax_number", taxNumber.trim())
                    scope.launch {
                        val result = withContext(Dispatchers.IO) { ApiClient.submitBusinessApplication(context, payload) }
                        merchantStatus = if (result.ok) "تم إرسال طلب التاجر. سيتواصل معك مالك المنصة للتحقق من المحل قبل الموافقة." else "تعذر إرسال الطلب: ${result.errorText(language)}"
                        if (result.ok) merchantDialog = false
                    }
                }) { Text("إرسال الطلب") }
            },
            dismissButton = { TextButton(onClick = { merchantDialog = false }) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun SettingsEntryRow(entry: SettingsEntry, onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = SouqShapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) { Icon(entry.icon, null, tint = MaterialTheme.colorScheme.primary) }
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Text(entry.title, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                Text(entry.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SettingsIconSwitch(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    checked: Boolean,
    enabled: Boolean = true,
    onChecked: (Boolean) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChecked, enabled = enabled)
    }
}

@Composable
private fun AppearancePreviewCard(
    title: String,
    selected: Boolean,
    dark: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val edge = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Card(
        modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = if (dark) Color(0xFF10241F) else Color(0xFFFFFDF7)),
        border = BorderStroke(if (selected) 2.dp else 1.dp, edge)
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.fillMaxWidth(0.55f).height(8.dp).clip(RoundedCornerShape(50)).background(if (dark) Color(0xFF8B5CF6) else Color(0xFF2A1B54)))
            Box(Modifier.fillMaxWidth(0.8f).height(6.dp).clip(RoundedCornerShape(50)).background(if (dark) Color(0xFF3B2A75) else Color(0xFFE3E9E2)))
            Box(Modifier.fillMaxWidth(0.4f).height(6.dp).clip(RoundedCornerShape(50)).background(if (dark) Color(0xFF2A5A50) else Color(0xFF8B5CF6)))
            Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = if (dark) Color(0xFFF5F1E6) else Color(0xFF0B1F1A))
        }
    }
}

@Composable
private fun AboutRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(110.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * Update check card: the user points the app at a JSON manifest
 * ({"version_code":..,"version_name":"..","apk_url":"..","notes":".."})
 * hosted anywhere over https, and the app compares it with the installed
 * version. Nothing is fetched until the user presses the button.
 */
/**
 * Server connection card: shows the API address the app talks to, lets the user
 * test it (GET /health/live), and in debug builds lets them point the app at a
 * different server (for example a Termux server on the same phone:
 * http://127.0.0.1:8000). Release builds keep the build-time address.
 */
@Composable
private fun ServerConnectionCard(language: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var serverUrl by remember { mutableStateOf(ApiClient.baseUrl(context)) }
    var editedUrl by remember { mutableStateOf(ApiClient.baseUrl(context)) }
    var checking by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }

    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(uiText(language, "اتصال الخادم", "Server connection", "پەیوەندی سێرڤەر"), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text(serverUrl, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (BuildConfig.DEBUG) {
                OutlinedTextField(
                    editedUrl,
                    { editedUrl = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(uiText(language, "عنوان الخادم", "Server address", "ناونیشانی سێرڤەر")) },
                    singleLine = true,
                    supportingText = { Text(uiText(language, "خادم محلي على نفس الهاتف: http://127.0.0.1:8000 — أو أي عنوان https", "Local server on this phone: http://127.0.0.1:8000 — or any https address", "سێرڤەری ناوخۆیی لەسەر هەمان مۆبایل: http://127.0.0.1:8000 — یان هەر ناونیشانێکی https")) }
                )
                Button(
                    enabled = !checking && editedUrl.trim() != serverUrl,
                    onClick = {
                        val candidate = editedUrl.trim()
                        val saved = ApiClient.saveBaseUrl(context, candidate)
                        status = if (saved) {
                            serverUrl = candidate
                            uiText(language, "تم حفظ عنوان الخادم. أعد تسجيل الدخول إن طلبه التطبيق.", "Server address saved. Sign in again if the app asks.", "ناونیشانی سێرڤەر پاشەکەوتکرا. ئەگەر ئەپ داوای کرد، دووبارە بچۆ ژوورەوە.")
                        } else uiText(language, "عنوان غير صالح. استخدم http://127.0.0.1:منفذ أو http://localhost:منفذ أو https://...", "Invalid address. Use http://127.0.0.1:PORT or http://localhost:PORT or https://...", "ناونیشان دروست نییە. http://127.0.0.1:پۆرت یان http://localhost:پۆرت یان https://... بەکاربهێنە.")
                    }
                ) { Text(uiText(language, "حفظ العنوان", "Save address", "پاشەکەوتکردنی ناونیشان")) }
            }
            Button(
                enabled = !checking,
                onClick = {
                    checking = true; status = ""
                    scope.launch {
                        val result = withContext(Dispatchers.IO) { ApiClient.checkApiHealth(context) }
                        checking = false
                        status = if (result.ok) uiText(language, "الخادم يستجيب بنجاح.", "The server is responding.", "سێرڤەر وەڵام دەداتەوە.") else uiText(language, "الخادم لا يستجيب (${result.status}). تأكد أن الخادم يعمل وأن العنوان صحيح.", "The server is not responding (${result.status}). Check that it is running and the address is right.", "سێرڤەر وەڵام ناداتەوە (${result.status}). دڵنیابە سێرڤەر کار دەکات و ناونیشان دروستە.")
                    }
                }
            ) { if (checking) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp) else Icon(Icons.Default.Wifi, null); Spacer(Modifier.width(6.dp)); Text(uiText(language, "اختبار الاتصال بالخادم", "Test server connection", "تاقیکردنەوەی پەیوەندی سێرڤەر")) }
            if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
        }
    }
}

@Composable
private fun UpdateCheckCard(language: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var manifestUrl by remember { mutableStateOf(UpdateChecker.savedManifestUrl(context)) }
    var checking by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<SouqUpdateInfo?>(null) }
    var result by remember { mutableStateOf("") }
    val installedCode = remember { BuildConfig.VERSION_CODE.toLong() }

    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(uiText(language, "التحديثات", "Updates", "نوێکردنەوەکان"), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                manifestUrl,
                { manifestUrl = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(uiText(language, "رابط ملف التحديث (JSON)", "Update manifest URL (JSON)", "بەستەری فایلی نوێکردنەوە (JSON)")) },
                singleLine = true,
                supportingText = { Text(uiText(language, "ملف JSON على أي رابط https يحمل version_code و version_name و apk_url", "A JSON file on any https link holding version_code, version_name and apk_url", "فایلێکی JSON لەسەر هەر بەستەرێکی https کە version_code و version_name و apk_url هەیە")) }
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    enabled = !checking && manifestUrl.trim().startsWith("https://"),
                    onClick = {
                        val url = manifestUrl.trim()
                        UpdateChecker.saveManifestUrl(context, url)
                        checking = true; result = ""; updateInfo = null
                        scope.launch {
                            val info = withContext(Dispatchers.IO) {
                                UpdateChecker.check(url) { }
                            }
                            checking = false
                            updateInfo = info
                            result = when {
                                info == null -> uiText(language, "تعذر قراءة ملف التحديث من الرابط. تأكد أنه يبدأ بـ https ويحمل version_code صحيحاً.", "Could not read the update manifest from the link. Make sure it starts with https and holds a valid version_code.", "ناتوانرێت فایلی نوێکردنەوە بخوێنرێتەوە لە بەستەر. دڵنیابە بە https دەستپێدەکات و version_code ی دروست هەیە.")
                                UpdateChecker.isUpdateAvailable(installedCode, info) -> uiText(language, "يوجد إصدار أحدث: ${info.versionName} (${info.versionCode}).", "A newer version exists: ${info.versionName} (${info.versionCode}).", "وەشانێکی نوێتر هەیە: ${info.versionName} (${info.versionCode}).")
                                else -> uiText(language, "التطبيق محدّث إلى آخر إصدار معروف (${info.versionName}).", "The app is up to date with the latest known version (${info.versionName}).", "ئەپ نوێکراوەتەوە بۆ دوا وەشانی ناسراو (${info.versionName}).")
                            }
                        }
                    }
                ) { if (checking) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp) else Icon(Icons.Default.SystemUpdateAlt, null); Spacer(Modifier.width(6.dp)); Text(uiText(language, "التحقق من التحديثات", "Check for updates", "پشکنینی نوێکردنەوەکان")) }
            }
            if (result.isNotBlank()) Text(result, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
            updateInfo?.takeIf { UpdateChecker.isUpdateAvailable(installedCode, it) }?.let { info ->
                if (info.notes.isNotBlank()) Text(info.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(
                    enabled = info.apkUrl.startsWith("https://"),
                    onClick = {
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.apkUrl)))
                        } catch (_: Exception) { result = uiText(language, "تعذر فتح رابط التنزيل.", "Could not open the download link.", "ناتوانرێت بەستەری دابەزاندن بکرێتەوە.") }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Icon(Icons.Default.Download, null); Spacer(Modifier.width(6.dp)); Text("${uiText(language, "تنزيل الإصدار", "Download version", "دابەزاندنی وەشان")} ${info.versionName}") }
                if (!info.apkUrl.startsWith("https://")) Text(uiText(language, "ملف التحديث لا يحمل apk_url صالحاً للتنزيل.", "The update manifest has no valid apk_url to download.", "فایلی نوێکردنەوە apk_url ی دروست نییە بۆ دابەزاندن."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun SettingsGroup(id: String, title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, expanded: String, onToggle: (String) -> Unit, content: @Composable ColumnScope.() -> Unit) {
    if (expanded != id) return
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(2.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.Bold); Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            HorizontalDivider(Modifier.padding(vertical = 12.dp)); content()
        }
    }
}

@Composable
private fun SettingsSwitch(title: String, subtitle: String, checked: Boolean, enabled: Boolean = true, onChecked: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.SemiBold); Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Switch(checked = checked, onCheckedChange = onChecked, enabled = enabled)
    }
}

@Composable
private fun SettingsAction(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = MaterialTheme.colorScheme.secondary) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.SemiBold); Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SettingsNote(text: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)).padding(12.dp)) {
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

private fun permissionLabel(permission: String): String = when (permission) {
    Manifest.permission.CAMERA -> "الكاميرا"
    Manifest.permission.READ_CONTACTS -> "جهات الاتصال"
    Manifest.permission.RECORD_AUDIO -> "الميكروفون"
    Manifest.permission.POST_NOTIFICATIONS -> "الإشعارات"
    Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_EXTERNAL_STORAGE -> "الصور"
    Manifest.permission.READ_MEDIA_VIDEO -> "مقاطع الفيديو"
    else -> permission.substringAfterLast('.')
}
