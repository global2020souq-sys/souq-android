package com.globalsouq.app

import androidx.compose.ui.graphics.Color

import androidx.compose.foundation.background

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

@Composable
fun SettingsScreen(
    language: String,
    isMerchant: Boolean,
    onLanguage: (String) -> Unit,
    onOpenSavedReels: () -> Unit,
    darkMode: Boolean,
    onDarkModeChange: (Boolean) -> Unit
) {
    var selected by remember { mutableStateOf<SettingsEntry?>(null) }
    val entries = remember {
        listOf(
            SettingsEntry("account", "مركز الحساب والمعلومات الشخصية", "معلومات الحساب وإدارته", Icons.Default.AccountCircle),
            SettingsEntry("security", "الأمان وتسجيل الدخول والأجهزة", "حماية الحساب والجلسات", Icons.Default.Security),
            SettingsEntry("privacy", "الخصوصية والتحكم بالتواصل", "الحساب الخاص وطلبات المتابعة", Icons.Default.Lock, "privacy"),
            SettingsEntry("notifications", "الإشعارات والتحكم بها", "تفضيلات التنبيهات", Icons.Default.Notifications),
            SettingsEntry("appearance", "المظهر والوضع الليلي وحجم الخط", "تخصيص شكل التطبيق", Icons.Default.Palette),
            SettingsEntry("language", "اللغة والمنطقة والترجمة", "لغة الواجهة والمنطقة", Icons.Default.Language, "language"),
            SettingsEntry("messages", "الرسائل والمحادثات", "طلبات الرسائل وحالة النشاط والقراءة", Icons.Default.Mail, "messages"),
            SettingsEntry("content", "القصص والريلز والمنشورات", "التعليقات والردود والمحفوظات", Icons.Default.PlayCircle, "comments"),
            SettingsEntry("blocked", "الحظر والكتم والكلمات المخفية", "إدارة الحسابات المحظورة", Icons.Default.Block, "blocked"),
            SettingsEntry("merchant", "أدوات التاجر وإدارة المتجر", "طلبات التاجر والمتجر والمنتجات", Icons.Default.Store, "merchant"),
            SettingsEntry("verification", "التوثيق وحالة الحساب", "حالة التوثيق وطلب المراجعة", Icons.Default.Verified, "merchant"),
            SettingsEntry("help", "المساعدة والدعم والإبلاغ عن مشكلة", "الحصول على المساعدة", Icons.Default.SupportAgent),
            SettingsEntry("legal", "الشروط وسياسة الخصوصية", "المستندات والسياسات", Icons.Default.Gavel),
            SettingsEntry("about", "حول GLOBAL SOUQ وإصدار التطبيق", "معلومات التطبيق", Icons.Default.Info)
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
                            Text("الإعدادات والخصوصية", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            items(entries.size) { index ->
                val entry = entries[index]
                Card(Modifier.fillMaxWidth().clickable { selected = entry }, shape = SouqShapes.medium, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(46.dp).background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) { Icon(entry.icon, null, tint = MaterialTheme.colorScheme.primary) }
                        Spacer(Modifier.width(13.dp))
                        Column(Modifier.weight(1f)) { Text(entry.title, fontWeight = FontWeight.SemiBold); Spacer(Modifier.height(3.dp)); Text(entry.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    } else if (page.detailKey != null) {
        SettingsDetailScreen(language, isMerchant, onLanguage, onOpenSavedReels, page.detailKey, page.title) { selected = null }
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
                    username = p.optString("username")
                    displayName = p.optString("display_name")
                    bio = p.optString("bio")
                    email = p.optString("email")
                    phone = p.optString("phone_e164")
                    birthDate = p.optString("birth_date").take(10)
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
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "رجوع") }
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
                                        Text(session.optString("device_name").ifBlank { "جهاز غير معروف" }, fontWeight = FontWeight.SemiBold)
                                        Text("آخر نشاط: ${session.optString("last_seen_at").replace("T", " ").take(19)}", style = MaterialTheme.typography.bodySmall)
                                        if (current) Text("هذه الجلسة الحالية", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                    if (!current && id.isNotBlank()) TextButton(enabled = !loading, onClick = { revokeTarget = session }) { Text("إنهاء") }
                                }
                            }
                        }
                    }
                }
            }
            "notifications" -> Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("تفضيلات عرض الإشعارات", fontWeight = FontWeight.Bold)
                    SettingsSwitch("الرسائل والمحادثات", "إظهار إشعارات الرسائل", notifyMessages) { notifyMessages = it; prefs.edit().putBoolean("notify_messages", it).apply() }
                    SettingsSwitch("المتابعة وطلبات المتابعة", "إظهار إشعارات المتابعين وطلبات المتابعة", notifyFollows) { notifyFollows = it; prefs.edit().putBoolean("notify_follows", it).apply() }
                    SettingsSwitch("التفاعل الاجتماعي", "الإعجابات والتعليقات والمنشورات", notifySocial) { notifySocial = it; prefs.edit().putBoolean("notify_social", it).apply() }
                    SettingsSwitch("الطلبات والعروض", "إشعارات الطلبات والعروض التجارية", notifyCommerce) { notifyCommerce = it; prefs.edit().putBoolean("notify_commerce", it).apply() }
                    SettingsNote("هذه التفضيلات محلية على هذا الجهاز وتتحكم بتصنيف العرض فقط. لا ندّعي أنها توقف إشعارات النظام أو خادم Push؛ مزامنة Push تحتاج خدمة تفضيلات على الخادم.")
                }
            }
            "appearance" -> Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("المظهر", fontWeight = FontWeight.Bold)
                    SettingsSwitch("الوضع الداكن", "تطبيق سمة داكنة على واجهة GLOBAL SOUQ", darkMode, onDarkModeChange)
                    SettingsNote("يُحفظ اختيار المظهر على الجهاز ويُطبّق فوراً على الواجهة.")
                }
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
                    SettingsNote("لا يحتوي الإصدار الحالي على نصوص قانونية معتمدة قابلة للعرض من الخادم. لن نعرض ملخصاً على أنه بديل عن الشروط الرسمية. يجب نشر نسخ معتمدة من شروط الاستخدام وسياسة الخصوصية قبل إطلاق الخدمة للجمهور.")
                    SettingsNote("إرشادات الخصوصية الحالية: لا تشارك كلمة المرور أو رمز OTP، راجع الحسابات المحظورة، وامنح إذن الموقع عند الحاجة فقط.")
                }
            }
            "about" -> Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("GLOBAL SOUQ", fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleLarge)
                    Text("الإصدار ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.bodyMedium)
                    Text("اللغة: $language", style = MaterialTheme.typography.bodySmall)
                    Text("بيئة الاتصال: $apiHost", style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = {
                        val text = "GLOBAL SOUQ ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) | Android ${Build.VERSION.RELEASE} | ${Build.MANUFACTURER} ${Build.MODEL}"
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("GLOBAL SOUQ diagnostics", text))
                        status = "تم نسخ معلومات الإصدار والجهاز. لا تتضمن كلمة المرور أو بيانات الجلسة."
                    }) { Icon(Icons.Default.ContentCopy, null); Spacer(Modifier.width(8.dp)); Text("نسخ معلومات التشخيص") }
                }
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
    onOpenSavedReels: () -> Unit,
    initialSection: String,
    pageTitle: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("gsq_settings", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(initialSection) }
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
                merchantStores = (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { Triple(it.optString("store_id"), it.optString("name"), it.optString("approval_status")) } }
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
                    val label = names?.optString(language)?.takeIf { !it.isNullOrBlank() } ?: names?.optString("ar") ?: slug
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
            blockedAccounts = (0 until data.length()).mapNotNull { idx -> data.optJSONObject(idx)?.let { it.optString("user_id") to it.optString("username") } }
        } catch (_: Exception) { serverStatus = "تعذر قراءة قائمة الحسابات المحظورة." }
        val mutes = settingsRequests[2]
        if (mutes.ok) try {
            val data = org.json.JSONArray(mutes.body)
            mutedAccounts = (0 until data.length()).mapNotNull { idx -> data.optJSONObject(idx)?.let { it.optString("user_id") to it.optString("username") } }
        } catch (_: Exception) { serverStatus = "تعذر قراءة قائمة الحسابات المكتومة." }
        val pendingFollows = settingsRequests[3]
        if (pendingFollows.ok) try {
            val data = org.json.JSONArray(pendingFollows.body)
            followRequests = (0 until data.length()).mapNotNull { idx -> data.optJSONObject(idx)?.let { it.optString("user_id") to it.optString("username") } }
        } catch (_: Exception) { serverStatus = "تعذر قراءة طلبات المتابعة." }
        val verification = settingsRequests[4]
        if (verification.ok) try {
            val data = JSONObject(verification.body)
            verificationStatus = if (data.optBoolean("is_verified", false)) "حسابك موثّق ✓" else if (data.optString("status").isBlank()) "لا يوجد طلب توثيق سابق." else "حالة طلب التوثيق: ${data.optString("status")}. ${data.optString("reviewer_note")}"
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
                IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "رجوع") }
                Column(Modifier.weight(1f)) {
                    Text(pageTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("إعدادات GLOBAL SOUQ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Box(Modifier.size(42.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(13.dp)).padding(3.dp), contentAlignment = Alignment.Center) { SouqBrandMark(Modifier.fillMaxSize()) }
            }
        }
        item {
            SettingsGroup("saved", "العناصر المحفوظة", "المنشورات والريلز التي تحفظها", Icons.Default.Bookmark, expanded, ::toggleSection) {
                SettingsAction("الريلز المحفوظة", "عرض الفيديوهات التي حفظتها", Icons.Default.PlayCircle, onOpenSavedReels)
                SettingsAction("المنشورات المحفوظة", "عرض المنشورات التي حفظتها", Icons.Default.Bookmark) {
                    scope.launch {
                        val result = withContext(Dispatchers.IO) { ApiClient.savedSocialPosts(context) }
                        if (result.ok) try {
                            val array = org.json.JSONArray(result.body)
                            savedPostsSummary = if (array.length() == 0) "لا توجد منشورات محفوظة." else buildString {
                                for (index in 0 until array.length()) { val item = array.optJSONObject(index) ?: continue; append("• ").append(item.optString("body").ifBlank { "منشور يحتوي على وسائط" }).append("\n\n") }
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
                SettingsSwitch("حساب خاص", "يطبق الخادم الخصوصية على المنشورات والريلز والقصص", privateAccount, enabled = "privacy_private_account" !in pendingSocialKeys) {
                    privateAccount = it; persistSocial("privacy_private_account", it)
                }
                SettingsNote("الخصوصية محفوظة في PostgreSQL. الحساب الخاص يحوّل المتابعات الجديدة إلى طلبات موافقة.")
                if (privateAccount) {
                    Text("طلبات المتابعة (${followRequests.size})", fontWeight = FontWeight.SemiBold)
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
                SettingsNote("يمنع الخادم التعليقات الجديدة على المنشورات والريلز عند إيقاف هذا الخيار.")
            }
        }
        item {
            SettingsGroup("permissions", "أذونات الجهاز", "الكاميرا وجهات الاتصال والميكروفون والوسائط والإشعارات", Icons.Default.PermDeviceInformation, expanded, ::toggleSection) {
                val requested = buildList {
                    add(Manifest.permission.CAMERA)
                    add(Manifest.permission.READ_CONTACTS)
                    add(Manifest.permission.RECORD_AUDIO)
                    if (Build.VERSION.SDK_INT >= 33) {
                        add(Manifest.permission.POST_NOTIFICATIONS)
                        add(Manifest.permission.READ_MEDIA_IMAGES)
                        add(Manifest.permission.READ_MEDIA_VIDEO)
                    } else add(Manifest.permission.READ_EXTERNAL_STORAGE)
                }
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
            SettingsGroup("language", "اللغات والترجمة", "العربية والكردية والإنجليزية", Icons.Default.Language, expanded, ::toggleSection) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = language == "ar", onClick = { onLanguage("ar") }, label = { Text("العربية") })
                    FilterChip(selected = language == "ku", onClick = { onLanguage("ku") }, label = { Text("کوردی") })
                    FilterChip(selected = language == "en", onClick = { onLanguage("en") }, label = { Text("English") })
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
                Text("المتابعون: $creatorFollowerCount", style = MaterialTheme.typography.bodyMedium)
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
                    serverStatus = if (result.ok) "تم نشر المنتج بنجاح." else "تعذر نشر المنتج: ${result.body}"
                    if (result.ok) productDialog = false
                } }) { Text("نشر المنتج") } },
            dismissButton = { TextButton(onClick = { productDialog = false }) { Text("إلغاء") } })
    }

    if (verificationDialog) {
        AlertDialog(onDismissRequest = { verificationDialog = false }, title = { Text("طلب توثيق الحساب") },
            text = { OutlinedTextField(verificationEvidence, { verificationEvidence = it }, label = { Text("معلومات وأدلة التوثيق (لا تضع كلمات مرور)") }, minLines = 3) },
            confirmButton = { TextButton(enabled = verificationEvidence.isNotBlank(), onClick = { scope.launch {
                val result = withContext(Dispatchers.IO) { ApiClient.submitAccountVerification(context, JSONObject().put("description", verificationEvidence.trim())) }
                serverStatus = if (result.ok) "تم إرسال طلب التوثيق وينتظر مراجعة الإدارة." else "تعذر إرسال طلب التوثيق: ${result.body}"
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
                Text("إنشاء القناة متاح للحسابات التي لديها 500 متابع على الأقل.", style = MaterialTheme.typography.bodySmall)
            } },
            confirmButton = { TextButton(enabled = channelName.trim().length >= 2, onClick = { scope.launch {
                val result = withContext(Dispatchers.IO) { ApiClient.createCreatorChannel(context, channelName.trim(), channelDescription.trim()) }
                serverStatus = if (result.ok) "تم إنشاء القناة بنجاح." else "تعذر إنشاء القناة: ${result.body}"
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
                        merchantStatus = if (result.ok) "تم إرسال طلب التاجر. سيتواصل معك مالك المنصة للتحقق من المحل قبل الموافقة." else "تعذر إرسال الطلب: ${result.body}"
                        if (result.ok) merchantDialog = false
                    }
                }) { Text("إرسال الطلب") }
            },
            dismissButton = { TextButton(onClick = { merchantDialog = false }) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun SettingsGroup(id: String, title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, expanded: String, onToggle: (String) -> Unit, content: @Composable ColumnScope.() -> Unit) {
    if (expanded != id) return
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.SemiBold); Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                Icon(Icons.Default.Tune, null)
            }
            if (expanded == id) { HorizontalDivider(Modifier.padding(vertical = 10.dp)); content() }
        }
    }
}

@Composable
private fun SettingsSwitch(title: String, subtitle: String, checked: Boolean, enabled: Boolean = true, onChecked: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.Medium); Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Switch(checked = checked, onCheckedChange = onChecked, enabled = enabled)
    }
}

@Composable
private fun SettingsAction(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(10.dp)); Column { Text(title, fontWeight = FontWeight.Medium); Text(subtitle, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun SettingsNote(text: String) { Text(text, Modifier.fillMaxWidth().padding(vertical = 5.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }

private fun permissionLabel(permission: String): String = when (permission) {
    Manifest.permission.CAMERA -> "الكاميرا"
    Manifest.permission.READ_CONTACTS -> "جهات الاتصال"
    Manifest.permission.RECORD_AUDIO -> "الميكروفون"
    Manifest.permission.POST_NOTIFICATIONS -> "الإشعارات"
    Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_EXTERNAL_STORAGE -> "الصور"
    Manifest.permission.READ_MEDIA_VIDEO -> "مقاطع الفيديو"
    else -> permission.substringAfterLast('.')
}
