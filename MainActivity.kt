package com.globalsouq.app

import android.os.Bundle
import android.location.LocationManager
import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.io.File
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.DisposableEffect
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.res.painterResource
import kotlinx.coroutines.delay
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import androidx.compose.ui.unit.sp
import android.net.Uri
import android.content.Intent
import androidx.core.content.FileProvider
import android.media.MediaMetadataRetriever
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.layout.ContentScale
import androidx.media3.ui.PlayerView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONArray
import org.json.JSONObject

@Suppress("DEPRECATION")
private fun createChatAudioRecorder(context: android.content.Context): MediaRecorder =
    if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()

/** Keep client-side registration validation aligned with backend/database contracts. */
private fun isValidRegistrationUsername(value: String): Boolean {
    val length = value.codePointCount(0, value.length)
    return length in 3..32 && value.all { it.isLetterOrDigit() || it == '_' || it == '.' || it == '-' }
}

private fun isValidRegistrationEmail(value: String): Boolean {
    val email = value.trim()
    if (email.length !in 3..254 || email.any { it.isWhitespace() || it.isISOControl() }) return false
    val parts = email.split('@')
    if (parts.size != 2) return false
    val local = parts[0]
    val domain = parts[1]
    return local.isNotEmpty() && local.length <= 64 && domain.contains('.') &&
        !domain.startsWith('.') && !domain.endsWith('.') &&
        domain.split('.').all { it.isNotEmpty() }
}

private fun isValidRegistrationPhone(e164: String): Boolean =
    e164.length in 8..16 && e164.startsWith('+') && e164.getOrNull(1)?.let { it in '1'..'9' } == true &&
        e164.drop(1).all { it in '0'..'9' }

private fun isValidRegistrationBirthDate(value: String, today: LocalDate = LocalDate.now()): Boolean {
    val date = try { LocalDate.parse(value) } catch (_: DateTimeParseException) { return false }
    return !date.isBefore(LocalDate.of(1900, 1, 1)) && !date.isAfter(today.minusYears(14))
}

private fun isValidRegistrationPassword(value: String): Boolean {
    val byteLength = value.toByteArray(Charsets.UTF_8).size
    return byteLength in 12..128 && '\u0000' !in value
}

/** Render structured backend errors instead of dumping raw JSON into the auth UI. */
private fun authApiErrorMessage(status: Int, body: String, language: String): String {
    val detail = try {
        val root = JSONObject(body)
        val error = root.optJSONObject("error")
        error?.optString("message")?.takeIf { it.isNotBlank() }
            ?: root.optString("message").takeIf { it.isNotBlank() }
            ?: root.optString("detail").takeIf { it.isNotBlank() }
    } catch (_: Exception) { null }
    val message = detail ?: body.trim().takeIf { it.isNotBlank() }
        ?: if (status == 0) "تعذر الاتصال بالخادم. تحقق من عنوان API والإنترنت." else "استجابة غير متوقعة من الخادم."
    return if (status > 0) "$message (HTTP $status)" else message
}

private enum class Screen(val labelAr: String, val labelEn: String, val labelKu: String) {
    WELCOME("الترحيب", "Welcome", "بەخێربێیت"),
    LOGIN("تسجيل الدخول", "Sign in", "چوونەژوورەوە"),
    REGISTER("إنشاء حساب", "Create account", "دروستکردنی هەژمار"),
    FORGOT_PASSWORD("استعادة كلمة المرور", "Forgot password", "وشەی نهێنی لەبیرچوو"),
    HOME("الرئيسية", "Home", "سەرەتا"),
    FOLLOWING("المتابَعون", "Following", "شوێنکەوتووان"),
    SOCIAL("المجتمع", "Community", "کۆمەڵگا"),
    SOCIAL_STUDIO("استكشاف وصنّاع المحتوى", "Discover & Creators", "دۆزینەوە و دروستکەرانی ناوەڕۆک"),
    SEARCH("البحث", "Search", "گەڕان"),
    STORES("المتاجر", "Stores", "فرۆشگا"),
    CART("السلة", "Cart", "سەبەتە"),
    PRODUCTS("المنتجات", "Products", "بەرهەمەکان"),
    CHATS("المحادثات", "Chats", "چاتەکان"),
    REELS("رليز", "Reels", "ڕیلز"),
    ORDERS("الطلبات", "Orders", "داواکارییەکان"),
    PROFILE("الملف الشخصي", "Profile", "پرۆفایل"),
    SETTINGS("الإعدادات", "Settings", "ڕێکخستنەکان"),
    REPAIR_PARTS("قطع الصيانة", "Repair parts", "پارچەکانی چاککردن"),
    COMMERCE_TOOLS("الخدمات الذكية", "Smart services", "خزمەتگوزارییە زیرەکەکان"),
    ADVANCED_SERVICES("الصيانة والمستعمل والمزادات", "Repair, used & auctions", "چاککردنەوە و بەکارهاتوو و مزاد"),
    MERCHANT_STUDIO("إدارة المتجر", "Merchant studio", "بەڕێوەبردنی فرۆشگا"),
    NOTIFICATIONS("الإشعارات", "Notifications", "ئاگادارکردنەوەکان"),
    PASSWORD_CHANGE("تغيير كلمة المرور", "Change password", "گۆڕینی وشەی نهێنی"),
    APPEAL("طعن الحساب", "Account appeal", "تانەی هەژمار")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { GlobalSouqApp() }
    }
}

@Composable
private fun GlobalSouqApp() {
    val appContext = LocalContext.current
    val appPrefs = remember { appContext.getSharedPreferences("gsq_settings", android.content.Context.MODE_PRIVATE) }
    var language by remember { mutableStateOf(appPrefs.getString("language", "ar") ?: "ar") }
    var darkMode by remember { mutableStateOf(appPrefs.getBoolean("dark_mode", false)) }
    var screen by remember { mutableStateOf(Screen.WELCOME) }
    val rtl = language != "en"
    val direction = if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    val souqColors = lightColorScheme(
        primary = Color(0xFF123B3A),       // Dark petrol
        onPrimary = Color(0xFFF4F1EA),
        secondary = Color(0xFFB98255),     // Copper
        onSecondary = Color(0xFF171A19),
        tertiary = Color(0xFFB98255),
        background = Color(0xFFF4F1EA),    // Ivory
        surface = Color(0xFFFFFEFC),
        surfaceVariant = Color(0xFFE8E4DA),
        onSurface = Color(0xFF171A19),     // Charcoal
        onSurfaceVariant = Color(0xFF626963),
        primaryContainer = Color(0xFFDCE7E2),
        onPrimaryContainer = Color(0xFF123B3A),
        secondaryContainer = Color(0xFFF0E2D5),
        onSecondaryContainer = Color(0xFF573B29),
        outline = Color(0xFFB8B7AE)
    )
    val souqDarkColors = darkColorScheme(
        primary = Color(0xFF9BC8BE),
        onPrimary = Color(0xFF082522),
        secondary = Color(0xFFE0B58F),
        onSecondary = Color(0xFF2C1B0E),
        tertiary = Color(0xFFE0B58F),
        background = Color(0xFF101817),
        surface = Color(0xFF182321),
        surfaceVariant = Color(0xFF263431),
        onSurface = Color(0xFFE8EFEC),
        onSurfaceVariant = Color(0xFFB2C0BA),
        primaryContainer = Color(0xFF24433D),
        onPrimaryContainer = Color(0xFFD8EEE7),
        secondaryContainer = Color(0xFF4A382A),
        onSecondaryContainer = Color(0xFFFFE7D2),
        outline = Color(0xFF65756F)
    )
    MaterialTheme(
        colorScheme = if (darkMode) souqDarkColors else souqColors,
        shapes = SouqShapes,
        typography = SouqTypography
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides direction) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                if (screen == Screen.WELCOME) {
                    WelcomeScreen(language, onNavigate = { screen = it }, onLanguage = { language = it; appPrefs.edit().putString("language", it).apply() })
                } else if (screen == Screen.LOGIN || screen == Screen.REGISTER) {
                    AuthScreen(screen, language, onNavigate = { screen = it }, onLanguage = { language = it; appPrefs.edit().putString("language", it).apply() })
                } else if (screen == Screen.FORGOT_PASSWORD) {
                    ForgotPasswordScreen(language, onBack = { screen = Screen.LOGIN })
                } else if (screen == Screen.PASSWORD_CHANGE) {
                    PasswordChangeScreen(language, onComplete = { screen = Screen.HOME })
                } else if (screen == Screen.APPEAL) {
                    AccountAppealScreen(onBack = { screen = Screen.LOGIN })
                } else {
                    MarketShell(screen, language, onNavigate = { screen = it }, onLanguage = { language = it; appPrefs.edit().putString("language", it).apply() }, darkMode = darkMode, onDarkModeChange = { darkMode = it; appPrefs.edit().putBoolean("dark_mode", it).apply() })
                }
            }
        }
    }
}

@Composable
private fun PasswordChangeScreen(language: String, onComplete: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("يجب تغيير كلمة المرور قبل استخدام التطبيق.") }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("تحديث كلمة المرور", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("لأمان حسابك، يجب تغيير كلمة المرور كل 90 يوماً. أدخل كلمة المرور الحالية أولاً.")
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(current, { current = it }, label = { Text("كلمة المرور الحالية") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        OutlinedTextField(next, { next = it }, label = { Text("كلمة المرور الجديدة") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        OutlinedTextField(confirm, { confirm = it }, label = { Text("تأكيد كلمة المرور الجديدة") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        Button(enabled = !busy && current.isNotBlank() && next.length >= 12 && next == confirm, onClick = {
            scope.launch { busy = true; val r = withContext(Dispatchers.IO) { ApiClient.changePassword(context, current, next) }; busy = false; if (r.ok) onComplete() else message = "تعذر تغيير كلمة المرور (${r.status}). تأكد من كلمة المرور الحالية." }
        }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "جارٍ الحفظ…" else "تغيير كلمة المرور") }
        Text(message, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun AccountAppealScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var identifier by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var selfieId by remember { mutableStateOf("") }
    var identityId by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("أدخل بيانات الحساب المعلّق لفتح جلسة طعن محدودة.") }
    var pickingSelfie by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            val uploaded = withContext(Dispatchers.IO) { ApiClient.uploadAppealEvidence(context, uri, token) }
            busy = false
            if (uploaded.ok) {
                val id = try { JSONObject(uploaded.body).getString("media_id") } catch (_: Exception) { "" }
                if (id.isNotBlank()) { if (pickingSelfie) selfieId = id else identityId = id }
                message = if (id.isNotBlank()) "تم رفع الدليل بشكل خاص." else "استجابة رفع غير صالحة."
            } else message = "فشل رفع الدليل (${uploaded.status}): ${uploaded.body}"
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("تقديم طعن على إيقاف الحساب", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("يُسمح فقط للحساب المعلّق بعد التحقق من كلمة المرور. رمز الطعن مؤقت ومحدود برفع صورتين فقط، ولا يفتح بقية التطبيق.")
        OutlinedTextField(identifier, { identifier = it }, label = { Text("اسم المستخدم أو البريد أو الهاتف") }, modifier = Modifier.fillMaxWidth(), enabled = token.isBlank())
        OutlinedTextField(password, { password = it }, label = { Text("كلمة المرور") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), enabled = token.isBlank())
        Button(enabled = !busy && token.isBlank() && identifier.isNotBlank() && password.isNotBlank(), onClick = {
            scope.launch { busy = true; val r = withContext(Dispatchers.IO) { ApiClient.requestAppealAccess(context, identifier.trim(), password) }; busy = false
                if (r.ok) { token = JSONObject(r.body).optString("appeal_token"); password = ""; message = "تم فتح جلسة الطعن لمدة 30 دقيقة. ارفع السيلفي وصورة الهوية." }
                else message = "تعذر فتح الطعن (${r.status}): ${r.body}"
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("التحقق وبدء الطعن") }
        if (token.isNotBlank()) {
            Text(if (selfieId.isBlank()) "السيلفي: لم يتم الرفع" else "السيلفي: تم الرفع")
            Button(enabled = !busy && selfieId.isBlank(), onClick = { pickingSelfie = true; picker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) { Text("رفع صورة سيلفي") }
            Text(if (identityId.isBlank()) "الهوية: لم يتم الرفع" else "الهوية: تم الرفع")
            Button(enabled = !busy && identityId.isBlank(), onClick = { pickingSelfie = false; picker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) { Text("رفع صورة الهوية") }
            OutlinedTextField(note, { note = it.take(2000) }, label = { Text("شرح الطعن (اختياري)") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
            Button(enabled = !busy && selfieId.isNotBlank() && identityId.isNotBlank(), onClick = {
                scope.launch { busy = true; val r = withContext(Dispatchers.IO) { ApiClient.submitAppeal(context, token, selfieId, identityId, note) }; busy = false
                    if (r.ok) { token = ""; selfieId = ""; identityId = ""; message = "تم إرسال الطعن للإدارة بنجاح. لا يمكن استخدام الرمز مرة أخرى." }
                    else message = "تعذر إرسال الطعن (${r.status}): ${r.body}"
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("إرسال الطعن للمراجعة") }
        }
        Text(message, style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = onBack) { Text("العودة لتسجيل الدخول") }
    }
}

@Composable
private fun ProfileScreen(language: String, onNavigate: (Screen) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var username by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var bio by remember { mutableStateOf("") }
    var birthDate by remember { mutableStateOf("") }
    var countryId by remember { mutableStateOf("") }
    var cityId by remember { mutableStateOf("") }
    var countryLabel by remember { mutableStateOf("") }
    var cityLabel by remember { mutableStateOf("") }
    var instagram by remember { mutableStateOf("") }
    var tiktok by remember { mutableStateOf("") }
    var facebook by remember { mutableStateOf("") }
    var youtube by remember { mutableStateOf("") }
    var otherLink by remember { mutableStateOf("") }
    var website by remember { mutableStateOf("") }
    var avatarMediaId by remember { mutableStateOf("") }
    var avatarPreviewUrl by remember { mutableStateOf<String?>(null) }
    var profilePostCount by remember { mutableStateOf("0") }
    var profileReelCount by remember { mutableStateOf("0") }
    var profileFollowerCount by remember { mutableStateOf("0") }
    var profileFollowingCount by remember { mutableStateOf("0") }
    var profileUserId by remember { mutableStateOf("") }
    var ownFollowList by remember { mutableStateOf<JSONArray?>(null) }
    var ownPublicSnapshot by remember { mutableStateOf<JSONObject?>(null) }
    var ownFollowListTitle by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("جارٍ تحميل الملف الشخصي…") }
    var publicProfile by remember { mutableStateOf<JSONObject?>(null) }
    var publicLookupUsername by remember { mutableStateOf("") }
    var publicStatus by remember { mutableStateOf("") }
    var publicFollowList by remember { mutableStateOf<JSONArray?>(null) }
    var publicFollowListTitle by remember { mutableStateOf("") }
    var incomingFollowRequests by remember { mutableStateOf(JSONArray()) }
    var followRequestsExpanded by remember { mutableStateOf(false) }
    var followRequestsStatus by remember { mutableStateOf("") }
    var profileActionsExpanded by remember { mutableStateOf(false) }
    var accountReportOpen by remember { mutableStateOf(false) }
    var accountReportReason by remember { mutableStateOf("spam") }
    var accountReportDescription by remember { mutableStateOf("") }
    var accountReportStatus by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var countries by remember { mutableStateOf(listOf<Pair<String,String>>()) }
    var cities by remember { mutableStateOf(listOf<Pair<String,String>>()) }
    var countryMenu by remember { mutableStateOf(false) }
    var cityMenu by remember { mutableStateOf(false) }
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            loading = true
            try {
                val uploaded = withContext(Dispatchers.IO) { ApiClient.uploadProfileAvatar(context, uri) }
                if (uploaded.ok) {
                    val uploadedId = try { JSONObject(uploaded.body).optString("media_id") } catch (_: Exception) { "" }
                    if (uploadedId.isBlank() || uploadedId == "null") status = "رفع الصورة لم يرجع معرّف وسائط صالحاً."
                    else {
                        val signed = withContext(Dispatchers.IO) { ApiClient.signMedia(context, uploadedId, false) }
                        if (signed.ok) {
                            val path = JSONObject(signed.body).optString("download_url")
                            if (path.isNotBlank()) { avatarMediaId = uploadedId; avatarPreviewUrl = if (path.startsWith("https://") || path.startsWith("http://")) path else ApiClient.baseUrl(context) + path; status = "تم رفع الصورة؛ احفظ الملف لتثبيتها." }
                            else status = "تم رفع الصورة لكن رابط المعاينة غير صالح. أعد المحاولة."
                        } else status = "تم رفع الصورة لكن تعذر إنشاء رابط المعاينة (${signed.status})."
                    }
                } else status = "فشل رفع الصورة (${uploaded.status})."
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) { status = "حدث خطأ أثناء رفع الصورة. تحقق من الاتصال وحاول مجدداً." }
            finally { loading = false }
        }
    }
    LaunchedEffect(Unit) {
        val result = withContext(Dispatchers.IO) { ApiClient.profile(context) }
        if (result.ok) try {
            val p = JSONObject(result.body)
            profileUserId=p.optString("user_id"); username=p.optString("username"); publicLookupUsername=username; displayName=p.optString("display_name"); bio=p.optString("bio"); birthDate=p.optString("birth_date")
            countryId=p.optString("country_id").takeUnless { it.isBlank() || it == "null" }.orEmpty(); cityId=p.optString("city_id").takeUnless { it.isBlank() || it == "null" }.orEmpty(); avatarMediaId=p.optString("avatar_media_id").takeUnless { it.isBlank() || it == "null" }.orEmpty()
            if(avatarMediaId.isNotBlank()) { val signed=withContext(Dispatchers.IO) { ApiClient.signMedia(context,avatarMediaId,false) }; if(signed.ok) { val path=JSONObject(signed.body).optString("download_url"); if(path.isNotBlank()) avatarPreviewUrl=if(path.startsWith("https://") || path.startsWith("http://")) path else ApiClient.baseUrl(context)+path } }
            val links=p.optJSONObject("links") ?: JSONObject()
            instagram=links.optJSONObject("instagram")?.optString("url").orEmpty(); tiktok=links.optJSONObject("tiktok")?.optString("url").orEmpty()
            facebook=links.optJSONObject("facebook")?.optString("url").orEmpty(); youtube=links.optJSONObject("youtube")?.optString("url").orEmpty(); otherLink=links.optJSONObject("other")?.optString("url").orEmpty(); website=links.optJSONObject("website")?.optString("url").orEmpty()
            status="تم تحميل بيانات الملف الشخصي من الخادم."
            if (username.isNotBlank()) {
                val publicStats = withContext(Dispatchers.IO) { ApiClient.publicProfile(context, username) }
                if (publicStats.ok) try {
                    val stats = JSONObject(publicStats.body)
                    ownPublicSnapshot = stats
                    profilePostCount = stats.optInt("posts_count").toString()
                    profileReelCount = stats.optInt("reels_count").toString()
                    profileFollowerCount = stats.optInt("followers_count").toString()
                    profileFollowingCount = stats.optInt("following_count").toString()
                } catch (_: Exception) { }
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) { status="تعذر قراءة بيانات الملف الشخصي." } else status="تعذر تحميل الملف الشخصي: ${result.status}"
        // Load private-account follow requests from the authenticated social graph.
        val requestsResult = withContext(Dispatchers.IO) { ApiClient.userFollowRequests(context) }
        if (requestsResult.ok) try { incomingFollowRequests = JSONArray(requestsResult.body) } catch (_: Exception) { followRequestsStatus = "تعذر قراءة طلبات المتابعة." }
        else if (requestsResult.status != 404) followRequestsStatus = "تعذر تحميل طلبات المتابعة حالياً."
        val c = withContext(Dispatchers.IO) { ApiClient.countries(context) }
        if (c.ok) try { val a=JSONObject(c.body).optJSONArray("data") ?: JSONArray(); countries=(0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { it.optString("id") to (it.optJSONObject("names")?.optString(language)?.takeIf { it.isNotBlank() } ?: it.optJSONObject("names")?.optString("en").orEmpty()) } } } catch (_: Exception) { }
        if (countryId.isNotBlank()) { val cr=withContext(Dispatchers.IO) { ApiClient.cities(context,countryId) }; if (cr.ok) try { val a=JSONObject(cr.body).optJSONArray("data") ?: JSONArray(); cities=(0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { it.optString("id") to (it.optJSONObject("names")?.optString(language)?.takeIf { it.isNotBlank() } ?: it.optJSONObject("names")?.optString("en").orEmpty()) } } } catch (_: Exception) { } }
        countryLabel=countries.firstOrNull { it.first==countryId }?.second.orEmpty(); cityLabel=cities.firstOrNull { it.first==cityId }?.second.orEmpty()
    }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement=Arrangement.spacedBy(10.dp)) {
        item {
            Card(Modifier.fillMaxWidth(), shape=RoundedCornerShape(26.dp), colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.size(94.dp).background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary)), RoundedCornerShape(50.dp)).padding(3.dp)) {
                            if (avatarPreviewUrl != null) AsyncImage(model=avatarPreviewUrl,contentDescription="صورة الملف الشخصي",modifier=Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface,RoundedCornerShape(50.dp)).padding(2.dp),contentScale=ContentScale.Crop)
                            else Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant,RoundedCornerShape(50.dp)),contentAlignment=Alignment.Center) { Icon(Icons.Default.Person, null, modifier=Modifier.size(42.dp), tint=MaterialTheme.colorScheme.primary) }
                        }
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(displayName.ifBlank { username.ifBlank { "GLOBAL SOUQ" } }, style=MaterialTheme.typography.titleLarge, fontWeight=FontWeight.ExtraBold)
                            Text("@${username.ifBlank { "username" }}", color=MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                bio.ifBlank { uiText(language,"أضف نبذة تعرّف الآخرين بك وباهتماماتك.","Add a bio so people can learn about you and your interests.","پوختەیەک زیاد بکە بۆ ناساندنی خۆت و ئارەزووەکانت.") },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceEvenly) {
                        ProfileStat(uiText(language,"منشورات","Posts","بابەتەکان"), profilePostCount)
                        ProfileStat("Reels", profileReelCount)
                        ProfileStat(uiText(language,"متابعون","Followers","شوێنکەوتووان"), profileFollowerCount)
                        ProfileStat(uiText(language,"يتابع","Following","شوێنکەوتووانە"), profileFollowingCount)
                    }
                    OutlinedButton(onClick={ avatarPicker.launch("image/*") }, enabled=!loading, modifier=Modifier.fillMaxWidth(), shape=RoundedCornerShape(14.dp)) {
                        Icon(Icons.Default.AddAPhoto,null); Spacer(Modifier.width(8.dp)); Text(uiText(language,"تغيير صورة الملف الشخصي","Change profile photo","گۆڕینی وێنەی پرۆفایل"))
                    }
                }
            }
        }
        item {
            val socialLinks = listOf("Instagram" to instagram, "TikTok" to tiktok, "Facebook" to facebook, "YouTube" to youtube, "Website" to website, (if (language == "en") "Other link" else "رابط إضافي") to otherLink).filter { it.second.isNotBlank() && ProfileSettingsValidation.isValidSocialUrl(it.second) }
            if (socialLinks.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                socialLinks.forEach { (label, url) -> AssistChip(onClick = { try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) { status = "تعذر فتح الرابط الاجتماعي." } }, label = { Text(label) }, leadingIcon = { Icon(Icons.Default.OpenInNew, null) }) }
            }
        }
        item { Text(uiText(language,"مساحتك الشخصية","Your space","شوێنی تایبەتی تۆ"), style=MaterialTheme.typography.titleLarge, fontWeight=FontWeight.Bold); Text(uiText(language,"ملف واحد يجمع منشوراتك ومقاطعك وحضورك على المنصات الاجتماعية.","One profile for your posts, videos and social presence.","یەک پرۆفایل بۆ بابەت و ڤیدیۆ و ئامادەبوونت لە تۆڕە کۆمەڵایەتییەکان."), color=MaterialTheme.colorScheme.onSurfaceVariant) }
        item { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            QuickActionCard(Modifier.weight(1f),uiText(language,"منشوراتي","My posts","بابەتەکانم"),Icons.Default.GridOn,MaterialTheme.colorScheme.primaryContainer){onNavigate(Screen.SOCIAL)}
            QuickActionCard(Modifier.weight(1f),"Reels",Icons.Default.PlayCircle,MaterialTheme.colorScheme.tertiaryContainer){onNavigate(Screen.REELS)}
            QuickActionCard(Modifier.weight(1f),uiText(language,"الإعدادات","Settings","ڕێکخستنەکان"),Icons.Default.Settings,MaterialTheme.colorScheme.secondaryContainer){onNavigate(Screen.SETTINGS)}
        } }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(modifier = Modifier.weight(1f), enabled = !loading && profileUserId.isNotBlank(), onClick = { scope.launch {
                    loading = true
                    val result = withContext(Dispatchers.IO) { ApiClient.userFollowList(context, profileUserId, "followers") }
                    loading = false
                    if (result.ok) try { ownFollowList = JSONArray(result.body); ownFollowListTitle = "المتابعون" } catch (_: Exception) { status = "استجابة قائمة المتابعين غير صالحة." } else status = "تعذر تحميل المتابعين (${result.status})."
                } }) { Text("المتابعون · $profileFollowerCount") }
                OutlinedButton(modifier = Modifier.weight(1f), enabled = !loading && profileUserId.isNotBlank(), onClick = { scope.launch {
                    loading = true
                    val result = withContext(Dispatchers.IO) { ApiClient.userFollowList(context, profileUserId, "following") }
                    loading = false
                    if (result.ok) try { ownFollowList = JSONArray(result.body); ownFollowListTitle = "الحسابات التي تتابعها" } catch (_: Exception) { status = "استجابة قائمة المتابَعين غير صالحة." } else status = "تعذر تحميل الحسابات التي تتابعها (${result.status})."
                } }) { Text("يتابع · $profileFollowingCount") }
            }
        }
        ownPublicSnapshot?.let { snapshot ->
            val ownPosts = snapshot.optJSONArray("posts") ?: JSONArray()
            val ownReels = snapshot.optJSONArray("reels") ?: JSONArray()
            if (ownPosts.length() > 0) item {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) { Text("منشوراتي", Modifier.weight(1f), fontWeight = FontWeight.Bold); TextButton(onClick = { onNavigate(Screen.SOCIAL) }) { Text("عرض الكل") } }
                        (0 until minOf(3, ownPosts.length())).forEach { index ->
                            val post = ownPosts.optJSONObject(index) ?: JSONObject()
                            Text(post.optString("body").ifBlank { "منشور يحتوي على وسائط" }, style = MaterialTheme.typography.bodyMedium, maxLines = 4)
                            val media = post.optJSONArray("media") ?: JSONArray()
                            if (media.length() > 0) SocialMediaImage(media.optString(0))
                            Text(post.optString("created_at").replace("T", " ").take(16), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (index < minOf(3, ownPosts.length()) - 1) HorizontalDivider()
                        }
                    }
                }
            }
            if (ownReels.length() > 0) item {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) { Text("Reels الخاصة بي", Modifier.weight(1f), fontWeight = FontWeight.Bold); TextButton(onClick = { onNavigate(Screen.REELS) }) { Text("عرض الكل") } }
                        (0 until minOf(3, ownReels.length())).forEach { index ->
                            val reel = ownReels.optJSONObject(index) ?: JSONObject()
                            val thumbnail = reel.optString("thumbnail_url")
                            if (thumbnail.startsWith("https://")) AsyncImage(model = thumbnail, contentDescription = "Reel thumbnail", modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp), contentScale = ContentScale.Crop)
                            Text(reel.optString("caption").ifBlank { "مقطع Reels" }, style = MaterialTheme.typography.bodyMedium, maxLines = 3)
                            Text("${reel.optInt("view_count")} مشاهدة", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (index < minOf(3, ownReels.length()) - 1) HorizontalDivider()
                        }
                    }
                }
            }
        }
        ownFollowList?.let { list -> item {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Text(ownFollowListTitle, Modifier.weight(1f), fontWeight = FontWeight.Bold); TextButton(onClick = { ownFollowList = null }) { Text("إغلاق") } }
                    if (list.length() == 0) Text("لا توجد حسابات في هذه القائمة.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else (0 until list.length()).forEach { index ->
                        val person = list.optJSONObject(index) ?: JSONObject()
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) { Text(person.optString("display_name").ifBlank { person.optString("username") }, fontWeight = FontWeight.Medium); Text("@${person.optString("username")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            TextButton(enabled = person.optString("username").isNotBlank() && !loading, onClick = { scope.launch {
                                val targetUsername = person.optString("username").trim()
                                loading = true
                                try {
                                    val result = withContext(Dispatchers.IO) { ApiClient.publicProfile(context, targetUsername) }
                                    if (result.ok) {
                                        publicProfile = JSONObject(result.body)
                                        publicLookupUsername = targetUsername
                                        val avatarPath = publicProfile?.optString("avatar_download_url").orEmpty()
                                        val fallbackAvatar = publicProfile?.optString("avatar_url").orEmpty()
                                        if (avatarPath.isNotBlank()) publicProfile?.put("_avatar_url", if (avatarPath.startsWith("https://")) avatarPath else ApiClient.baseUrl(context) + avatarPath)
                                        else if (fallbackAvatar.startsWith("https://")) publicProfile?.put("_avatar_url", fallbackAvatar)
                                        publicStatus = "تم تحميل صفحة @${targetUsername}."
                                        ownFollowList = null
                                    } else publicStatus = "الملف غير متاح أو خاص."
                                } catch (_: Exception) { publicStatus = "تعذر فتح الملف الشخصي." }
                                finally { loading = false }
                            } }) { Text("عرض") }
                        }
                    }
                }
            }
        } }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f))
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("طلبات المتابعة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("راجع الحسابات التي تريد متابعة ملفك الخاص.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        SuggestionChip(onClick = { followRequestsExpanded = !followRequestsExpanded }, label = { Text("${incomingFollowRequests.length()} طلب") })
                    }
                    AnimatedContent(targetState = followRequestsExpanded, label = "follow_requests_expand") { expanded ->
                        if (expanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (incomingFollowRequests.length() == 0) {
                                    Text("لا توجد طلبات متابعة معلّقة حالياً.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                } else {
                                    (0 until incomingFollowRequests.length()).forEach { index ->
                                        val requester = incomingFollowRequests.optJSONObject(index) ?: JSONObject()
                                        val requesterId = requester.optString("user_id")
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text(requester.optString("display_name").takeIf { it.isNotBlank() && it != "null" } ?: requester.optString("username"), fontWeight = FontWeight.SemiBold)
                                                Text("@${requester.optString("username")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            TextButton(enabled = !loading && requesterId.isNotBlank(), onClick = {
                                                scope.launch {
                                                    loading = true
                                                    val response = withContext(Dispatchers.IO) { ApiClient.reviewUserFollowRequest(context, requesterId, false) }
                                                    loading = false
                                                    if (response.ok) {
                                                        incomingFollowRequests = JSONArray().apply { for (i in 0 until incomingFollowRequests.length()) { val item = incomingFollowRequests.optJSONObject(i) ?: JSONObject(); if (item.optString("user_id") != requesterId) put(item) } }
                                                        followRequestsStatus = "تم رفض طلب المتابعة."
                                                    } else followRequestsStatus = "تعذر رفض الطلب: ${response.body}"
                                                }
                                            }) { Text("رفض") }
                                            Button(enabled = !loading && requesterId.isNotBlank(), onClick = {
                                                scope.launch {
                                                    loading = true
                                                    val response = withContext(Dispatchers.IO) { ApiClient.reviewUserFollowRequest(context, requesterId, true) }
                                                    loading = false
                                                    if (response.ok) {
                                                        incomingFollowRequests = JSONArray().apply { for (i in 0 until incomingFollowRequests.length()) { val item = incomingFollowRequests.optJSONObject(i) ?: JSONObject(); if (item.optString("user_id") != requesterId) put(item) } }
                                                        profileFollowerCount = (profileFollowerCount.toIntOrNull()?.plus(1) ?: 1).toString()
                                                        followRequestsStatus = "تم قبول طلب المتابعة."
                                                    } else followRequestsStatus = "تعذر قبول الطلب: ${response.body}"
                                                }
                                            }) { Text("قبول") }
                                        }
                                        if (index < incomingFollowRequests.length() - 1) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    }
                                }
                            }
                        } else {
                            Text("افتح لمراجعة الطلبات وقبولها أو رفضها بأمان.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (followRequestsStatus.isNotBlank()) Text(followRequestsStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                }
            }
        }
        item { Text(uiText(language,"تعديل الهوية","Edit your identity","دەستکاریکردنی ناسنامە"), style=MaterialTheme.typography.titleLarge, fontWeight=FontWeight.Bold) }
        item { OutlinedTextField(username,{username=it},label={Text(uiText(language,"اسم المستخدم","Username","ناوی بەکارهێنەر"))},modifier=Modifier.fillMaxWidth()) }
        item { OutlinedTextField(displayName,{displayName=it},label={Text(uiText(language,"الاسم","Display name","ناوی پیشاندان"))},modifier=Modifier.fillMaxWidth()) }
        item { OutlinedTextField(bio,{bio=it},label={Text(uiText(language,"السيرة الذاتية","Bio","دەربارەی من"))},modifier=Modifier.fillMaxWidth(),minLines=3) }
        item { OutlinedTextField(birthDate,{birthDate=it.take(10)},label={Text(uiText(language,"تاريخ الميلاد YYYY-MM-DD","Birth date YYYY-MM-DD","بەرواری لەدایکبوون YYYY-MM-DD"))},modifier=Modifier.fillMaxWidth(),readOnly=birthDate.isNotBlank(),supportingText={Text("لا يمكن تغيير تاريخ الميلاد بعد تأكيده إلا عبر الدعم")}) }
        item { Box { OutlinedButton(onClick={countryMenu=true},modifier=Modifier.fillMaxWidth()) { Text(if(countryLabel.isBlank()) "اختر الدولة" else countryLabel) }; DropdownMenu(expanded=countryMenu,onDismissRequest={countryMenu=false}) { countries.forEach { (id,label) -> DropdownMenuItem(text={Text(label)},onClick={ countryId=id; countryLabel=label; cityId=""; cityLabel=""; countryMenu=false; scope.launch { val r=withContext(Dispatchers.IO){ApiClient.cities(context,id)}; if(r.ok) try { val a=JSONObject(r.body).optJSONArray("data") ?: JSONArray(); cities=(0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { it.optString("id") to (it.optJSONObject("names")?.optString(language)?.takeIf { it.isNotBlank() } ?: it.optJSONObject("names")?.optString("en").orEmpty()) } } } catch (_:Exception){} } }) } } } }
        item { Box { OutlinedButton(onClick={cityMenu=true},modifier=Modifier.fillMaxWidth(),enabled=countryId.isNotBlank()) { Text(if(cityLabel.isBlank()) "اختر المدينة / المنطقة" else cityLabel) }; DropdownMenu(expanded=cityMenu,onDismissRequest={cityMenu=false}) { cities.forEach { (id,label) -> DropdownMenuItem(text={Text(label)},onClick={cityId=id;cityLabel=label;cityMenu=false}) } } } }
        item { Text(uiText(language,"روابط الحسابات","Social links","بەستەرە کۆمەڵایەتییەکان"),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold) }
        item { OutlinedTextField(instagram,{instagram=it},label={Text("Instagram URL")},modifier=Modifier.fillMaxWidth()) }
        item { OutlinedTextField(tiktok,{tiktok=it},label={Text("TikTok URL")},modifier=Modifier.fillMaxWidth()) }
        item { OutlinedTextField(facebook,{facebook=it},label={Text("Facebook URL")},modifier=Modifier.fillMaxWidth(), leadingIcon={Icon(Icons.Default.Groups,null)}) }
        item { OutlinedTextField(youtube,{youtube=it},label={Text("YouTube URL")},modifier=Modifier.fillMaxWidth(), leadingIcon={Icon(Icons.Default.PlayCircle,null)}) }
        item { OutlinedTextField(website,{website=it},label={Text("Website URL")},modifier=Modifier.fillMaxWidth(), leadingIcon={Icon(Icons.Default.Language,null)}) }
        item { OutlinedTextField(otherLink,{otherLink=it},label={Text(uiText(language,"رابط اجتماعي إضافي HTTPS","Additional social URL (HTTPS)","بەستەری کۆمەڵایەتی زیادە HTTPS"))},modifier=Modifier.fillMaxWidth(), leadingIcon={Icon(Icons.Default.Link,null)}) }
        item { Text(uiText(language,"يمكن ربط Instagram وTikTok وFacebook وYouTube وموقعك ورابط إضافي. يجب أن تبدأ الروابط بـ HTTPS.","Connect Instagram, TikTok, Facebook, YouTube, your website and one extra link. All links must use HTTPS.","دەتوانیت Instagram وTikTok وFacebook وYouTube و ماڵپەڕ و بەستەرێکی تر ببەستیتەوە. هەموو بەستەرەکان دەبێت HTTPS بن."),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }
        item { Button(enabled=!loading && ProfileSettingsValidation.isValidUsername(username) && ProfileSettingsValidation.isValidDisplayName(displayName) && birthDate.length==10 && ProfileSettingsValidation.isValidBio(bio),onClick={
            val linkValues = listOf("instagram" to instagram,"tiktok" to tiktok,"facebook" to facebook,"youtube" to youtube,"website" to website,"other" to otherLink)
            val invalidLink = linkValues.firstOrNull { (_, value) -> value.isNotBlank() && !ProfileSettingsValidation.isValidSocialUrl(value) }
            if (invalidLink != null) { status = "الرابط ${invalidLink.first} غير صالح. استخدم رابط HTTPS كاملاً بدون مسافات." }
            else {
                val links=JSONObject(); linkValues.filter { it.second.isNotBlank() }.forEach { (k,v) -> links.put(k,JSONObject().put("url",v.trim())) }
                val payload=JSONObject().put("username",username.trim()).put("display_name",if(displayName.isBlank()) JSONObject.NULL else displayName.trim()).put("bio",bio.trim()).put("birth_date",birthDate).put("preferred_language",language).put("country_id",if(countryId.isBlank()) JSONObject.NULL else countryId).put("city_id",if(cityId.isBlank()) JSONObject.NULL else cityId).put("avatar_media_id",if(avatarMediaId.isBlank()) JSONObject.NULL else avatarMediaId).put("links",links)
                scope.launch { loading=true; try { val r=withContext(Dispatchers.IO){ApiClient.updateProfile(context,payload)}; if(r.ok) { publicLookupUsername=username.trim(); val refreshed=withContext(Dispatchers.IO){ApiClient.publicProfile(context,username.trim())}; if(refreshed.ok) try { val snapshot=JSONObject(refreshed.body); ownPublicSnapshot=snapshot; profilePostCount=snapshot.optInt("posts_count").toString(); profileReelCount=snapshot.optInt("reels_count").toString(); profileFollowerCount=snapshot.optInt("followers_count").toString(); profileFollowingCount=snapshot.optInt("following_count").toString() } catch (_:Exception) { }; status="تم حفظ الملف الشخصي وتحديث معاينة المنشورات والمتابعين." } else status="فشل الحفظ (${r.status}). تحقق من البيانات وحاول مجدداً." } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled } catch (_:Exception) { status="تعذر الاتصال بالخادم لحفظ الملف الشخصي." } finally { loading=false } }
            }
        },modifier=Modifier.fillMaxWidth()) { Text(if(loading) uiText(language,"جارٍ الحفظ…","Saving…","پاشەکەوت دەکرێت…") else uiText(language,"حفظ التعديلات","Save changes","گۆڕانکارییەکان پاشەکەوت بکە")) } }
        item { Text(uiText(language,"عرض صفحة عامة","Preview a public profile","پیشاندانی پرۆفایلی گشتی"),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold) }
        item { OutlinedTextField(publicLookupUsername,{publicLookupUsername=it},label={Text(uiText(language,"اسم المستخدم للحساب","Profile username","ناوی بەکارهێنەری پرۆفایل"))},modifier=Modifier.fillMaxWidth()) }
        item { Button(enabled=!loading && publicLookupUsername.isNotBlank(),onClick={ scope.launch { loading=true; val r=withContext(Dispatchers.IO){ApiClient.publicProfile(context,publicLookupUsername.trim())}; loading=false; if(r.ok) try { publicProfile=JSONObject(r.body); publicStatus="تم تحميل الصفحة العامة."; val avatarPath=publicProfile?.optString("avatar_download_url").orEmpty(); val fallbackAvatar=publicProfile?.optString("avatar_url").orEmpty(); if(avatarPath.isNotBlank()) publicProfile?.put("_avatar_url",if(avatarPath.startsWith("https://") || avatarPath.startsWith("http://")) avatarPath else ApiClient.baseUrl(context)+avatarPath) else if(fallbackAvatar.startsWith("https://")) publicProfile?.put("_avatar_url",fallbackAvatar) } catch (_:Exception) { publicStatus="تعذر قراءة بيانات الصفحة العامة." } else { publicProfile=null; publicStatus="الصفحة غير متاحة أو الحساب خاص." } } },modifier=Modifier.fillMaxWidth()) { Text(uiText(language,"عرض الصفحة العامة","View public profile","پرۆفایلی گشتی ببینە")) } }
        publicProfile?.let { p ->
            item {
                Card(Modifier.fillMaxWidth(), shape=RoundedCornerShape(24.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement=Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            p.optString("_avatar_url").takeIf { it.isNotBlank() }?.let { AsyncImage(model=it,contentDescription="الصورة العامة",modifier=Modifier.size(82.dp).background(MaterialTheme.colorScheme.surfaceVariant,RoundedCornerShape(50.dp)),contentScale=ContentScale.Crop) }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) { Text(p.optString("display_name").ifBlank { p.optString("username") },style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold); Text("@${p.optString("username")}",color=MaterialTheme.colorScheme.onSurfaceVariant); Text(p.optString("bio"),style=MaterialTheme.typography.bodySmall) }
                        }
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
                            ProfileStat(uiText(language,"منشورات","Posts","بابەتەکان"),p.optInt("posts_count").toString())
                            ProfileStat(uiText(language,"متابعون","Followers","شوێنکەوتووان"),p.optInt("followers_count").toString())
                            ProfileStat("Reels",p.optInt("reels_count").toString())
                        }
                    }
                }
            }
            if (p.optString("user_id") != ApiClient.currentUserId()) item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(enabled=!loading,onClick={ scope.launch { loading=true; val following=p.optBoolean("is_followed_by_viewer"); val pending=p.optBoolean("follow_request_pending"); val r=withContext(Dispatchers.IO){ApiClient.followUser(context,p.optString("user_id"),!(following||pending))}; loading=false; if(r.ok) { val state=JSONObject(r.body); p.put("is_followed_by_viewer",state.optBoolean("is_following")); p.put("follow_request_pending",state.optBoolean("request_pending")); publicStatus=when(state.optString("status")){"following"->"أصبحت تتابع هذا الحساب.";"requested"->"تم إرسال طلب المتابعة.";else->"تم إلغاء المتابعة أو الطلب."}; if(state.optBoolean("is_following") && !following) p.put("followers_count",p.optInt("followers_count")+1) else if(!state.optBoolean("is_following") && following) p.put("followers_count",maxOf(0,p.optInt("followers_count")-1)) } else publicStatus="تعذرت عملية المتابعة: ${r.body}" } }, modifier=Modifier.weight(1f)) { Text(when { p.optBoolean("is_followed_by_viewer")->"إلغاء المتابعة"; p.optBoolean("follow_request_pending")->"إلغاء طلب المتابعة"; else->"متابعة" }) }
                Box {
                    IconButton(onClick={ profileActionsExpanded = true }) { Icon(Icons.Default.MoreVert, contentDescription="خيارات الحساب") }
                    DropdownMenu(expanded=profileActionsExpanded, onDismissRequest={profileActionsExpanded=false}) {
                        DropdownMenuItem(text={Text("إبلاغ عن الحساب")}, leadingIcon={Icon(Icons.Default.Flag,null)}, onClick={profileActionsExpanded=false; accountReportReason="spam"; accountReportDescription=""; accountReportOpen=true})
                        DropdownMenuItem(text={Text("كتم الحساب")}, leadingIcon={Icon(Icons.Default.VolumeOff,null)}, onClick={profileActionsExpanded=false; scope.launch { val r=withContext(Dispatchers.IO){ApiClient.socialMute(context,p.optString("user_id"),true)}; publicStatus=if(r.ok) "تم كتم الحساب من خلاصتك." else "تعذر كتم الحساب." }})
                        DropdownMenuItem(text={Text("حظر الحساب")}, leadingIcon={Icon(Icons.Default.Block,null)}, onClick={profileActionsExpanded=false; scope.launch { val r=withContext(Dispatchers.IO){ApiClient.blockAccount(context,p.optString("user_id"))}; publicStatus=if(r.ok) "تم حظر الحساب ولن يظهر لك محتواه." else "تعذر حظر الحساب." }})
                        DropdownMenuItem(text={Text("نسخ اسم المستخدم")}, leadingIcon={Icon(Icons.Default.ContentCopy,null)}, onClick={profileActionsExpanded=false; val clipboard=context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager; clipboard.setPrimaryClip(android.content.ClipData.newPlainText("username", "@${p.optString("username")}")); publicStatus="تم نسخ اسم المستخدم."})
                    }
                }
            } }
            if (accountReportOpen) item { AlertDialog(
                onDismissRequest={accountReportOpen=false},
                title={Text("الإبلاغ عن الحساب")},
                text={ Column(Modifier.heightIn(max=420.dp).verticalScroll(rememberScrollState()), verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text("اختر السبب الأقرب للمخالفة. سيصل البلاغ إلى فريق المراجعة.")
                    val reasons=listOf("spam" to "رسائل أو نشاط مزعج ومتكرر", "fake_account" to "حساب مزيف أو ينتحل شخصية", "impersonation" to "انتحال شخصية شخص أو جهة", "harassment" to "مضايقة أو تنمّر", "hate_speech" to "خطاب كراهية أو تمييز", "violence" to "تهديد أو محتوى عنيف", "fraud" to "احتيال أو محاولة سرقة", "inappropriate_profile" to "محتوى غير مناسب في الملف", "intellectual_property" to "انتهاك حقوق الملكية", "underage" to "اشتباه بأن صاحب الحساب دون السن المسموح", "other" to "سبب آخر")
                    reasons.forEach { (code,label) -> Row(Modifier.fillMaxWidth().clickable { accountReportReason=code }, verticalAlignment=Alignment.CenterVertically) { RadioButton(selected=accountReportReason==code,onClick={accountReportReason=code}); Text(label) } }
                    OutlinedTextField(value=accountReportDescription,onValueChange={accountReportDescription=it.take(1000)},modifier=Modifier.fillMaxWidth(),label={Text("تفاصيل إضافية (اختياري)")},minLines=2)
                } },
                confirmButton={ TextButton(enabled=!loading,onClick={ scope.launch { loading=true; val r=withContext(Dispatchers.IO){ApiClient.reportTarget(context,"user",p.optString("user_id"),accountReportReason,accountReportDescription)}; loading=false; accountReportOpen=false; accountReportStatus=if(r.ok) "تم إرسال البلاغ بنجاح. شكراً لمساعدتنا في الحفاظ على أمان GLOBAL SOUQ." else "تعذر إرسال البلاغ: ${r.body}"; publicStatus=accountReportStatus } }) { Text("إرسال البلاغ") } },
                dismissButton={TextButton(onClick={accountReportOpen=false}){Text("إلغاء")}}
            ) }
            item { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) { OutlinedButton(modifier=Modifier.weight(1f),onClick={ scope.launch { val r=withContext(Dispatchers.IO){ApiClient.userFollowList(context,p.optString("user_id"),"followers")}; if(r.ok){publicFollowList=JSONArray(r.body);publicFollowListTitle="المتابعون"}else publicStatus="تعذر تحميل المتابعين" } }) { Text("المتابعون (${p.optInt("followers_count")})") }; OutlinedButton(modifier=Modifier.weight(1f),onClick={ scope.launch { val r=withContext(Dispatchers.IO){ApiClient.userFollowList(context,p.optString("user_id"),"following")}; if(r.ok){publicFollowList=JSONArray(r.body);publicFollowListTitle="يتابع"}else publicStatus="تعذر تحميل قائمة المتابَعين" } }) { Text("يتابع (${p.optInt("following_count")})") } } }
            publicFollowList?.let { list -> item { Text(publicFollowListTitle,fontWeight=FontWeight.Bold); if(list.length()==0) Text("القائمة فارغة أو غير متاحة بسبب الخصوصية.") else (0 until list.length()).forEach { idx -> val person=list.optJSONObject(idx) ?: JSONObject(); Text("${person.optString("display_name").ifBlank { person.optString("username") }}  @${person.optString("username")}",modifier=Modifier.padding(vertical=3.dp)) } } }
            item {
                val profileLinks=p.optJSONObject("links") ?: JSONObject()
                val linkLabels=mapOf("instagram" to "Instagram","tiktok" to "TikTok","facebook" to "Facebook","youtube" to "YouTube","website" to "Website","other" to uiText(language,"رابط إضافي","Other link","بەستەری تر"))
                if(profileLinks.length()>0) {
                    Text("تابع الحساب على المنصات",fontWeight=FontWeight.Bold)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        profileLinks.keys().asSequence().forEach { key ->
                            val url=profileLinks.optJSONObject(key)?.optString("url").orEmpty()
                            if(url.startsWith("https://")) AssistChip(onClick={ try { context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url))) } catch (_:Exception) { publicStatus="تعذر فتح الرابط." } },label={Text(linkLabels[key] ?: key)},leadingIcon={Icon(Icons.Default.OpenInNew,null)})
                        }
                    }
                }
            }
            item { Text("المنشورات العامة",fontWeight=FontWeight.Bold); val posts=p.optJSONArray("posts") ?: JSONArray(); if(posts.length()==0) Text("لا توجد منشورات عامة.") else (0 until posts.length()).forEach { i -> val post=posts.optJSONObject(i) ?: JSONObject(); Column(Modifier.fillMaxWidth().padding(vertical=6.dp)) { Text(post.optString("body")); val media=post.optJSONArray("media") ?: JSONArray(); (0 until media.length()).forEach { mediaIndex -> SocialMediaImage(media.optString(mediaIndex)) } } } }
            item {
                val profileReels = p.optJSONArray("reels") ?: JSONArray()
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Reels", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("${profileReels.length()} مقطع", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (profileReels.length() == 0) {
                    Text("لا توجد مقاطع Reels متاحة للعرض.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        for (start in 0 until profileReels.length() step 3) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                for (column in 0..2) {
                                    val index = start + column
                                    if (index < profileReels.length()) {
                                        val reel = profileReels.optJSONObject(index) ?: JSONObject()
                                        val thumbnail = reel.optString("thumbnail_url").takeIf { it.isNotBlank() && it != "null" }
                                            ?: reel.optString("video_url")
                                        Box(Modifier.weight(1f).aspectRatio(0.72f).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))) {
                                            if (thumbnail.isNotBlank()) AsyncImage(
                                                model = ApiClient.resolveReelMediaUrl(context, thumbnail),
                                                contentDescription = "معاينة Reels",
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop
                                            )
                                            Box(Modifier.align(Alignment.BottomStart).padding(6.dp).background(Color.Black.copy(alpha = .58f), RoundedCornerShape(8.dp)).padding(horizontal = 7.dp, vertical = 3.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(14.dp)); Text(reel.optLong("view_count").toString(), color = Color.White, style = MaterialTheme.typography.labelSmall) }
                                            }
                                        }
                                    } else Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Text(publicStatus,style=MaterialTheme.typography.bodySmall) }
        item { Text(status,style=MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun WelcomeScreen(language: String, onNavigate: (Screen) -> Unit, onLanguage: (String) -> Unit) {
    var secondsRemaining by remember { mutableIntStateOf(20) }
    var logoVisible by remember { mutableStateOf(false) }
    val logoScale by animateFloatAsState(
        targetValue = if (logoVisible) 1f else 0.84f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 170f),
        label = "welcome-logo-scale"
    )

    // Use a monotonic deadline so scheduling delays do not extend the 20-second intro.
    // The timer is scoped to this screen and cannot trigger a second navigation.
    LaunchedEffect(Unit) {
        logoVisible = true
        val deadline = SystemClock.elapsedRealtime() + 20_000L
        while (true) {
            val remainingMillis = (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            secondsRemaining = ((remainingMillis + 999L) / 1_000L).toInt()
            if (remainingMillis == 0L) break
            delay(minOf(250L, remainingMillis))
        }
        secondsRemaining = 0
        onNavigate(Screen.LOGIN)
    }

    val welcomeTitle = when (language) {
        "en" -> "Welcome to GLOBAL SOUQ"
        "ku" -> "بەخێربێیت بۆ GLOBAL SOUQ"
        else -> "أهلاً بك في GLOBAL SOUQ"
    }
    val welcomeSubtitle = when (language) {
        "en" -> "Your world, your marketplace. Discover, shop and connect without borders."
        "ku" -> "جیهانی تایبەتی تۆ؛ بازاڕ بکە، بدۆزەرەوە و پەیوەندی بکە بەبێ سنوور."
        else -> "عالمك الخاص؛ اكتشف وتسوق وتواصل، وافتح لنفسك آفاقاً بلا حدود."
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 28.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onLanguage("ar") }) {
                Text("العربية", color = if (language == "ar") MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = { onLanguage("en") }) {
                Text("EN", color = if (language == "en") MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = { onLanguage("ku") }) {
                Text("کوردی", color = if (language == "ku") MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Image(
                painter = painterResource(R.drawable.global_souq_globe),
                contentDescription = "GLOBAL SOUQ globe and golden arrow logo",
                modifier = Modifier.size(258.dp).graphicsLayer(scaleX = logoScale, scaleY = logoScale, alpha = logoScale),
                contentScale = ContentScale.Fit
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "GLOBAL SOUQ",
                fontSize = 30.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 1.15.sp
            )
            Spacer(Modifier.height(13.dp))
            Box(Modifier.width(58.dp).height(3.dp).background(MaterialTheme.colorScheme.secondary, RoundedCornerShape(8.dp)))
            Spacer(Modifier.height(22.dp))
            Text(
                welcomeTitle,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(10.dp))
            Text(
                welcomeSubtitle,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 27.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }

        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            LinearProgressIndicator(
                progress = secondsRemaining / 20f,
                modifier = Modifier.fillMaxWidth().height(4.dp),
                color = MaterialTheme.colorScheme.secondary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            Text(
                when (language) {
                    "en" -> "Taking you to sign in in $secondsRemaining seconds"
                    "ku" -> "لە $secondsRemaining چرکەدا دەچیتە چوونەژوورەوە"
                    else -> "سيتم نقلك إلى تسجيل الدخول خلال $secondsRemaining ثانية"
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

@Composable
internal fun SouqBrandMark(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.global_souq_globe),
        contentDescription = "GLOBAL SOUQ",
        modifier = modifier,
        contentScale = ContentScale.Fit
    )
}

@Composable
private fun AuthScreen(screen: Screen, language: String, onNavigate: (Screen) -> Unit, onLanguage: (String) -> Unit) {
    val isLogin = screen == Screen.LOGIN
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var identifier by remember { mutableStateOf("") }
    var contactMethod by remember { mutableStateOf("email") }
    var countryCode by remember { mutableStateOf("+966") }
    var countryMenu by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var birthDate by remember { mutableStateOf("") }
    var stage by remember { mutableIntStateOf(0) }
    var statusMessage by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var challengeId by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }
    var showApiSettings by remember { mutableStateOf(false) }
    var apiUrl by remember { mutableStateOf(ApiClient.baseUrl(context)) }
    var apiConnectionMessage by remember { mutableStateOf("") }
    val countries = listOf("+1" to "US/CA", "+20" to "EG", "+44" to "UK", "+49" to "DE", "+90" to "TR", "+962" to "JO", "+964" to "IQ", "+965" to "KW", "+966" to "SA", "+971" to "AE", "+972" to "PS", "+973" to "BH", "+974" to "QA", "+961" to "LB", "+963" to "SY", "+212" to "MA", "+216" to "TN", "+213" to "DZ", "+218" to "LY", "+34" to "ES", "+33" to "FR")
    val title = when (language) {
        "en" -> if (isLogin) "Welcome back" else "Create your account"
        "ku" -> if (isLogin) "بەخێربێیتەوە" else "هەژمار دروست بکە"
        else -> if (isLogin) "أهلاً بعودتك" else "إنشاء حساب جديد"
    }
    val normalizedIdentifier = if (!isLogin && contactMethod == "phone") countryCode + identifier.filter { it in '0'..'9' }.trimStart('0') else identifier.trim()
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
            TextButton(onClick = { if (!isLogin && stage > 0) stage-- else onNavigate(Screen.WELCOME) }) {
                Icon(Icons.Default.ArrowBack, null); Spacer(Modifier.width(5.dp)); Text(if (language == "en") "Back" else "رجوع")
            }
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.size(78.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(24.dp)), contentAlignment = Alignment.Center) {
            SouqBrandMark(Modifier.fillMaxSize().padding(17.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text("GLOBAL SOUQ", fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary, letterSpacing = 1.sp)
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Text(if (isLogin) { if (language == "en") "Sign in securely to continue" else "سجّل الدخول بأمان للمتابعة" } else { if (language == "en") "A few simple steps to join the community" else "خطوات بسيطة لإنشاء حسابك" }, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(20.dp))
        if (!isLogin) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf("وسيلة التواصل", "بياناتك", "كلمة المرور").forEachIndexed { index, label ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth().height(4.dp).background(if (index <= stage) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp)))
                        Text(if (language == "en") listOf("Contact", "Details", "Password")[index] else label, fontSize = 10.sp, color = if (index == stage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(2.dp)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                if (isLogin) {
                    OutlinedTextField(identifier, { identifier = it }, label = { Text(if (language == "en") "Username, email or phone number" else "اسم المستخدم أو البريد الإلكتروني أو رقم الهاتف") }, leadingIcon = { Icon(Icons.Default.AlternateEmail, null, tint = MaterialTheme.colorScheme.primary) }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(14.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(if (language == "en") "Password" else "كلمة المرور") },
                        leadingIcon = { Icon(Icons.Default.Lock, null, tint = MaterialTheme.colorScheme.primary) },
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (passwordVisible) "إخفاء كلمة المرور" else "إظهار كلمة المرور",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp)
                    )
                    TextButton(onClick = { onNavigate(Screen.FORGOT_PASSWORD) }, modifier = Modifier.align(Alignment.End)) { Text(if (language == "en") "Forgot password?" else "نسيت كلمة المرور؟", color = MaterialTheme.colorScheme.secondary) }
                    Button(enabled = !loading, onClick = {
                        if (identifier.isBlank() || password.isBlank()) statusMessage = if (language == "en") "Enter your login details." else "أدخل بيانات تسجيل الدخول."
                        else scope.launch {
                            loading = true
                            val result = withContext(Dispatchers.IO) { ApiClient.login(context, identifier.trim(), password) }
                            loading = false
                            statusMessage = if (result.ok) "تم تسجيل الدخول بنجاح." else "تعذر تسجيل الدخول: ${authApiErrorMessage(result.status, result.body, language)}"
                            if (result.ok) {
                                val mustChange = try { JSONObject(result.body).optBoolean("must_change_password", false) } catch (_: Exception) { false }
                                onNavigate(if (mustChange) Screen.PASSWORD_CHANGE else Screen.HOME)
                            }
                        }
                    }, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)) { Text(if (loading) "جارٍ الاتصال…" else if (language == "en") "Sign in" else "تسجيل الدخول", fontWeight = FontWeight.Bold) }
                    TextButton(onClick = { apiUrl = ApiClient.baseUrl(context); apiConnectionMessage = ""; showApiSettings = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (language == "en") "Configure / test server connection" else "إعداد اتصال الخادم أو اختباره", color = MaterialTheme.colorScheme.secondary)
                    }
                } else if (stage == 0) {
                    Text(if (language == "en") "Choose how we can reach you" else "اختر طريقة التسجيل", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = contactMethod == "email", onClick = { contactMethod = "email"; identifier = "" }, label = { Text("البريد الإلكتروني") }, leadingIcon = { Icon(Icons.Default.Email, null) })
                        FilterChip(selected = contactMethod == "phone", onClick = { contactMethod = "phone"; identifier = "" }, label = { Text("رقم الهاتف") }, leadingIcon = { Icon(Icons.Default.Phone, null) })
                    }
                    if (contactMethod == "phone") {
                        Box {
                            OutlinedButton(onClick = { countryMenu = true }, modifier = Modifier.fillMaxWidth()) { Text("رمز الدولة: $countryCode  ▾") }
                            DropdownMenu(expanded = countryMenu, onDismissRequest = { countryMenu = false }) {
                                countries.forEach { (code, country) -> DropdownMenuItem(text = { Text("$country  $code") }, onClick = { countryCode = code; countryMenu = false }) }
                            }
                        }
                    }
                    OutlinedTextField(identifier, { identifier = it }, label = { Text(if (contactMethod == "email") "البريد الإلكتروني" else "رقم الهاتف") }, leadingIcon = { Icon(if (contactMethod == "email") Icons.Default.Email else Icons.Default.Phone, null) }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(14.dp))
                    Button(enabled = identifier.isNotBlank() && !loading, onClick = {
                        val valid = if (contactMethod == "email") isValidRegistrationEmail(identifier)
                            else isValidRegistrationPhone(normalizedIdentifier)
                        if (!valid) statusMessage = if (contactMethod == "email")
                            "أدخل بريداً إلكترونياً صالحاً." else "أدخل رقم هاتف صحيحاً مع رمز الدولة."
                        else { statusMessage = ""; stage = 1 }
                    }, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp)) { Text("متابعة") }
                } else if (stage == 1) {
                    Text("بيانات الحساب", fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(username, { username = it.filter { c -> c.isLetterOrDigit() || c == '_' || c == '.' || c == '-' }.take(32) }, label = { Text("اسم المستخدم") }, leadingIcon = { Icon(Icons.Default.PersonOutline, null) }, supportingText = { Text("3–32 حرفاً أو رقماً، ويسمح بالنقطة والشرطة والشرطة السفلية") }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(14.dp))
                    OutlinedTextField(birthDate, { birthDate = it.filter { c -> c.isDigit() || c == '-' }.take(10) }, label = { Text("تاريخ الميلاد (YYYY-MM-DD)") }, supportingText = { Text("يجب أن يكون عمرك 14 سنة على الأقل") }, leadingIcon = { Icon(Icons.Default.CalendarMonth, null) }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(14.dp))
                    Button(enabled = username.isNotBlank() && birthDate.isNotBlank() && !loading, onClick = {
                        when {
                            !isValidRegistrationUsername(username) -> statusMessage = "اسم المستخدم يجب أن يكون بين 3 و32 حرفاً، ويسمح بالحروف والأرقام والنقطة والشرطة."
                            !isValidRegistrationBirthDate(birthDate) -> statusMessage = "أدخل تاريخاً صحيحاً، ويجب أن يكون عمرك 14 سنة على الأقل."
                            else -> { stage = 2; statusMessage = "" }
                        }
                    }, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp)) { Text("متابعة") }
                } else {
                    Text("أنشئ كلمة مرور قوية", fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("كلمة المرور") },
                        leadingIcon = { Icon(Icons.Default.Lock, null) },
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = "إظهار أو إخفاء كلمة المرور")
                            }
                        },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(14.dp)
                    )
                    Button(enabled = !loading && password.isNotEmpty(), onClick = {
                        if (!isValidRegistrationPassword(password)) statusMessage = "كلمة المرور يجب أن تكون 12–128 بايتاً، وفق متطلبات الأمان."
                        else scope.launch {
                            loading = true
                            val result = withContext(Dispatchers.IO) { ApiClient.register(context, username.trim(), normalizedIdentifier, password, birthDate.trim()) }
                            loading = false
                            statusMessage = if (result.ok) "تم إنشاء الحساب. أدخل رمز التحقق المرسل إليك." else "تعذر إنشاء الحساب: ${authApiErrorMessage(result.status, result.body, language)}"
                            if (result.ok) try { val response = JSONObject(result.body); challengeId = response.optString("challenge_id"); otpCode = response.optString("development_otp") } catch (_: Exception) { challengeId = "" }
                        }
                    }, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp)) { Text(if (loading) "جارٍ إنشاء الحساب…" else "إنشاء الحساب", fontWeight = FontWeight.Bold) }
                }
                if (statusMessage.isNotBlank()) Text(statusMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                if (challengeId.isNotBlank()) {
                    OutlinedTextField(otpCode, { otpCode = it.filter(Char::isDigit).take(6) }, label = { Text("رمز التحقق") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Button(enabled = otpCode.length == 6 && !loading, onClick = {
                        scope.launch {
                            loading = true
                            val purpose = if (contactMethod == "email") "verify_email" else "verify_phone"
                            val verified = withContext(Dispatchers.IO) { ApiClient.verifyOtp(context, challengeId, purpose, otpCode) }
                            loading = false
                            statusMessage = if (verified.ok) "تم توثيق الحساب. يمكنك تسجيل الدخول الآن." else "فشل التحقق: ${authApiErrorMessage(verified.status, verified.body, language)}"
                            if (verified.ok) { challengeId = ""; otpCode = ""; onNavigate(Screen.LOGIN) }
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("تأكيد الرمز") }
                }
            }
        }
        if (showApiSettings) {
            AlertDialog(
                onDismissRequest = { if (!loading) showApiSettings = false },
                title = { Text(if (language == "en") "Server connection" else "اتصال الخادم") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(if (language == "en") "Enter the deployed API origin (HTTPS). For local Android Emulator testing use http://10.0.2.2:8080." else "أدخل عنوان API المنشور (HTTPS). لاختبار محاكي Android المحلي استخدم http://10.0.2.2:8080.")
                        OutlinedTextField(
                            value = apiUrl,
                            onValueChange = { apiUrl = it },
                            label = { Text("API Base URL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (apiConnectionMessage.isNotBlank()) Text(apiConnectionMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                    }
                },
                confirmButton = {
                    TextButton(enabled = !loading, onClick = {
                        if (!ApiClient.saveBaseUrl(context, apiUrl)) {
                            apiConnectionMessage = if (language == "en") "Use a valid HTTPS URL, or the local emulator/loopback address." else "استخدم رابط HTTPS صالحاً أو عنوان المحاكي/الاتصال المحلي المسموح." 
                        } else {
                            scope.launch {
                                loading = true
                                val result = withContext(Dispatchers.IO) { ApiClient.checkApiHealth(context) }
                                loading = false
                                apiConnectionMessage = if (result.ok) {
                                    showApiSettings = false
                                    if (language == "en") "Server connection successful." else "تم الاتصال بالخادم بنجاح."
                                } else "تعذر الاتصال: ${authApiErrorMessage(result.status, result.body, language)}"
                            }
                        }
                    }) { Text(if (loading) "جارٍ الاختبار…" else if (language == "en") "Save & test" else "حفظ واختبار") }
                },
                dismissButton = { TextButton(onClick = { showApiSettings = false }) { Text(if (language == "en") "Cancel" else "إلغاء") } }
            )
        }
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = { passwordVisible = false; onNavigate(if (isLogin) Screen.REGISTER else Screen.LOGIN) }) {
            Text(if (isLogin) "إنشاء حساب جديد" else "لديك حساب بالفعل؟ تسجيل الدخول", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
        }
        if (isLogin) TextButton(onClick = { onNavigate(Screen.APPEAL) }) { Text("حسابي معلّق؟ قدّم طعناً أمنياً", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onLanguage("ar") }) { Text("العربية") }
            TextButton(onClick = { onLanguage("en") }) { Text("English") }
            TextButton(onClick = { onLanguage("ku") }) { Text("کوردی") }
        }
    }
}

@Composable
private fun ForgotPasswordScreen(language: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var identifier by remember { mutableStateOf("") }
    var challengeId by remember { mutableStateOf("") }
    var otp by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    val awaitingCode = challengeId.isNotBlank()

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(Modifier.size(76.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(24.dp)), contentAlignment = Alignment.Center) {
            SouqBrandMark(Modifier.fillMaxSize().padding(17.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text("استعادة كلمة المرور", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text(
            if (awaitingCode) "أدخل رمز الاستعادة المرسل إلى وسيلة التواصل المسجلة، ثم اختر كلمة مرور جديدة."
            else "أدخل البريد الإلكتروني أو رقم الهاتف المرتبط بحسابك. إذا كان الحساب ووسيلة التواصل صالحين فسنرسل رمز استعادة.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(18.dp))
        if (!awaitingCode) {
            OutlinedTextField(
                value = identifier, onValueChange = { identifier = it },
                label = { Text("البريد الإلكتروني أو رقم الهاتف أو اسم المستخدم") },
                modifier = Modifier.fillMaxWidth(), singleLine = true
            )
            Spacer(Modifier.height(12.dp))
            Button(enabled = identifier.isNotBlank() && !loading, onClick = {
                scope.launch {
                    loading = true
                    val result = withContext(Dispatchers.IO) { ApiClient.forgotPassword(context, identifier.trim()) }
                    loading = false
                    if (result.ok) {
                        val response = try { JSONObject(result.body) } catch (_: Exception) { JSONObject() }
                        challengeId = response.optString("challenge_id", "")
                        otp = response.optString("development_otp", "").filter { it in '0'..'9' }.take(6)
                        status = if (challengeId.isNotBlank()) "إذا كان الحساب موجوداً، فقد أُرسل رمز الاستعادة إلى وسيلة التواصل الموثقة." else "تعذر بدء عملية الاستعادة. حاول لاحقاً."
                    } else status = "تعذر طلب الاستعادة (${result.status}). تحقق من الاتصال وحاول مجدداً."
                }
            }, modifier = Modifier.fillMaxWidth()) { Text(if (loading) "جارٍ إرسال الطلب…" else "إرسال رمز الاستعادة") }
        } else {
            OutlinedTextField(
                value = otp, onValueChange = { otp = it.filter { c -> c in '0'..'9' }.take(6) },
                label = { Text("رمز التحقق المكوّن من 6 أرقام") }, modifier = Modifier.fillMaxWidth(), singleLine = true
            )
            OutlinedTextField(
                value = newPassword, onValueChange = { newPassword = it },
                label = { Text("كلمة المرور الجديدة") }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = { IconButton(onClick = { passwordVisible = !passwordVisible }) { Icon(if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = "إظهار أو إخفاء كلمة المرور") } }
            )
            OutlinedTextField(
                value = confirmPassword, onValueChange = { confirmPassword = it },
                label = { Text("تأكيد كلمة المرور الجديدة") }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                visualTransformation = PasswordVisualTransformation()
            )
            Spacer(Modifier.height(12.dp))
            Button(enabled = !loading && otp.length == 6 && newPassword.isNotEmpty() && confirmPassword.isNotEmpty(), onClick = {
                when {
                    !isValidRegistrationPassword(newPassword) -> status = "كلمة المرور يجب أن تكون 12–128 بايتاً."
                    newPassword != confirmPassword -> status = "كلمتا المرور غير متطابقتين."
                    else -> scope.launch {
                        loading = true
                        val result = withContext(Dispatchers.IO) { ApiClient.resetPassword(context, challengeId, otp, newPassword) }
                        loading = false
                        if (result.ok) {
                            status = "تم تغيير كلمة المرور وإبطال الجلسات السابقة. يمكنك تسجيل الدخول الآن."
                            challengeId = ""
                            otp = ""
                            newPassword = ""
                            confirmPassword = ""
                        } else status = "تعذر تغيير كلمة المرور (${result.status}). قد يكون الرمز غير صحيح أو منتهي الصلاحية."
                    }
                }
            }, modifier = Modifier.fillMaxWidth()) { Text(if (loading) "جارٍ تحديث كلمة المرور…" else "تأكيد كلمة المرور الجديدة") }
        }
        if (status.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
        }
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = onBack, enabled = !loading) { Text("العودة لتسجيل الدخول") }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MarketShell(screen: Screen, language: String, onNavigate: (Screen) -> Unit, onLanguage: (String) -> Unit, darkMode: Boolean, onDarkModeChange: (Boolean) -> Unit) {
    val tabs = listOf(Screen.HOME, Screen.STORES, Screen.REELS, Screen.CHATS, Screen.PROFILE)
    var isMerchant by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var notificationsOpen by remember { mutableStateOf(false) }
    var profileLoaded by remember { mutableStateOf(false) }
    val roleContext = LocalContext.current
    LaunchedEffect(Unit) {
        if (!profileLoaded) {
            val profile = withContext(Dispatchers.IO) { ApiClient.me(roleContext) }
            if (profile.ok) try {
                val json = JSONObject(profile.body)
                val roles = json.optJSONArray("roles")
                isMerchant = json.optString("account_type") == "business" || (0 until (roles?.length() ?: 0)).any { roles?.optString(it) == "merchant" }
            } catch (_: Exception) { }
            profileLoaded = true
        }
    }
    Scaffold(bottomBar = {
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary,
            tonalElevation = 2.dp,
            windowInsets = NavigationBarDefaults.windowInsets
        ) { tabs.forEach { item ->
            val label = when (language) { "en" -> item.labelEn; "ku" -> item.labelKu; else -> item.labelAr }
            val selected = screen == item
            val iconScale by animateFloatAsState(
                targetValue = if (selected) 1.10f else 1.0f,
                animationSpec = spring(dampingRatio = 0.58f, stiffness = 360f),
                label = "navigation-icon-scale-${item.name}"
            )
            val iconRotation by animateFloatAsState(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.68f, stiffness = 500f),
                label = "navigation-icon-rotation-${item.name}"
            )
            val iconTint by androidx.compose.animation.animateColorAsState(
                targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                animationSpec = androidx.compose.animation.core.tween(220),
                label = "navigation-icon-tint-${item.name}"
            )
            NavigationBarItem(
                selected = selected,
                onClick = { if (!selected) onNavigate(item) },
                icon = {
                    Icon(
                        iconFor(item),
                        contentDescription = label,
                        modifier = Modifier.graphicsLayer { scaleX = iconScale; scaleY = iconScale; rotationZ = iconRotation },
                        tint = iconTint
                    )
                },
                label = { Text(label, maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        } }
    }) { padding ->
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        var apiMessage by remember { mutableStateOf("") }
        var chatList by remember { mutableStateOf(JSONArray()) }
        var chatMessages by remember { mutableStateOf(JSONArray()) }
        var chatPresence by remember { mutableStateOf(JSONArray()) }
        var chatNotifications by remember { mutableStateOf(JSONArray()) }
        var notificationStatus by remember { mutableStateOf("") }
        var notificationsRefreshing by remember { mutableStateOf(false) }
        val notificationRefreshMutex = remember { Mutex() }
        val notificationsMarkingIds = remember { mutableStateSetOf<String>() }
        suspend fun refreshNotifications(showFailure: Boolean = false) {
            // Serialize refreshes instead of dropping a trigger while another request is in flight.
            notificationRefreshMutex.withLock {
                notificationsRefreshing = true
                try {
                    val result = withContext(Dispatchers.IO) { ApiClient.notifications(context) }
                    if (result.ok) {
                        val parsed = JSONArray(result.body)
                        chatNotifications = parsed
                        notificationStatus = ""
                    } else if (showFailure) {
                        notificationStatus = "تعذر تحديث الإشعارات (${result.status})."
                    }
                } catch (_: Exception) {
                    if (showFailure) notificationStatus = "تعذر قراءة الإشعارات من الخادم."
                } finally {
                    notificationsRefreshing = false
                }
            }
        }
        suspend fun markNotificationReadSafely(notification: JSONObject) {
            val notificationId = notification.optString("id").takeIf { it.isNotBlank() && it != "null" }
            if (notificationId == null) {
                notificationStatus = "تعذر تحديد الإشعار: المعرّف غير صالح."
                return
            }
            if (!notificationsMarkingIds.add(notificationId)) return
            try {
                val marked = withContext(Dispatchers.IO) { ApiClient.markNotificationRead(context, notificationId) }
                if (!marked.ok) {
                    notificationStatus = "تعذر تحديد الإشعار كمقروء (${marked.status})."
                    return
                }
                val accepted = try { JSONObject(marked.body).optBoolean("success") } catch (_: Exception) { false }
                if (accepted) refreshNotifications(showFailure = true)
                else notificationStatus = "هذا الإشعار غير متاح أو لا تملك صلاحية تعديله."
            } catch (_: Exception) {
                notificationStatus = "تعذر الاتصال بالخادم لتحديث حالة الإشعار."
            } finally {
                notificationsMarkingIds.remove(notificationId)
            }
        }
        val lifecycleOwner = LocalLifecycleOwner.current
        var appInForeground by remember(lifecycleOwner) {
            mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
        }
        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> appInForeground = true
                    Lifecycle.Event.ON_STOP -> appInForeground = false
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
        // Refresh on foreground entry and poll only while the app is visible.
        LaunchedEffect(appInForeground, screen) {
            if (appInForeground) {
                refreshNotifications(showFailure = true)
                while (true) {
                    delay(30_000)
                    refreshNotifications(showFailure = notificationsOpen)
                }
            }
        }
        LaunchedEffect(notificationsOpen) {
            if (notificationsOpen) refreshNotifications(showFailure = true)
        }
        val notificationPrefs = remember(context) { context.getSharedPreferences("gsq_settings", android.content.Context.MODE_PRIVATE) }
        val visibleNotifications = (0 until chatNotifications.length()).mapNotNull { chatNotifications.optJSONObject(it) }.filter { notification ->
            when (notification.optString("type")) {
                "new_message", "direct_message", "group_message" -> notificationPrefs.getBoolean("notify_messages", true)
                "new_follower", "follow_request", "follow_request_accepted" -> notificationPrefs.getBoolean("notify_follows", true)
                "order_created", "new_store_order", "shipment_update", "business_application_review", "store_review", "store_verification_review", "new_order", "order_update", "promotion", "offer" -> notificationPrefs.getBoolean("notify_commerce", true)
                else -> notificationPrefs.getBoolean("notify_social", true)
            }
        }
        val unreadNotificationCount = visibleNotifications.count { n -> n.optString("read_at").isBlank() || n.optString("read_at") == "null" }
        var typingStatus by remember { mutableStateOf("") }
        var editingMessageId by remember { mutableStateOf<String?>(null) }
        var editingDraft by remember { mutableStateOf("") }
        var reelsList by remember { mutableStateOf(JSONArray()) }
        var selectedConversationId by remember { mutableStateOf<String?>(null) }
        var chatTargetUserId by remember { mutableStateOf<String?>(null) }
        var chatUserBlocked by remember { mutableStateOf(false) }
        var messageDraft by remember { mutableStateOf("") }
        var reelCommentDraft by remember { mutableStateOf("") }
        var chatWebSocket by remember { mutableStateOf<WebSocket?>(null) }
        var voiceRecorder by remember { mutableStateOf<MediaRecorder?>(null) }
        var voiceFile by remember { mutableStateOf<File?>(null) }
        var isRecordingVoice by remember { mutableStateOf(false) }
        var replyTargetId by remember { mutableStateOf<String?>(null) }
        var selectedMessageMenuId by remember { mutableStateOf<String?>(null) }
        var chatReportDialogOpen by remember { mutableStateOf(false) }
        var chatReportMessageId by remember { mutableStateOf("") }
        var chatReportReason by remember { mutableStateOf("spam") }
        var chatReportDescription by remember { mutableStateOf("") }
        val attachmentPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            val conversationId = selectedConversationId
            if (uri != null && conversationId != null) scope.launch {
                apiMessage = "جارٍ رفع المرفق..."
                val uploaded = withContext(Dispatchers.IO) { ApiClient.uploadChatMedia(context, conversationId, uri) }
                if (uploaded.ok) {
                    try {
                        val media = JSONObject(uploaded.body)
                        val sent = withContext(Dispatchers.IO) { ApiClient.sendMessage(context, conversationId, "", media.getString("url"), media.getString("message_kind"), media.getString("mime_type"), media.getLong("size_bytes"), replyTargetId) }
                        if (sent.ok) { replyTargetId = null; val refreshed = withContext(Dispatchers.IO) { ApiClient.messages(context, conversationId) }; if (refreshed.ok) chatMessages = JSONArray(refreshed.body); apiMessage = "تم إرسال المرفق" } else apiMessage = "فشل إرسال المرفق: ${sent.body}"
                    } catch (error: Exception) { apiMessage = "استجابة رفع غير صالحة" }
                } else apiMessage = "فشل رفع الملف: ${uploaded.body}"
            }
        }
        val audioPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                var recorder: MediaRecorder? = null
                try {
                    val file = File(context.cacheDir, "gsq_voice_${System.currentTimeMillis()}.m4a")
                    val activeRecorder = createChatAudioRecorder(context)
                    recorder = activeRecorder
                    activeRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
                    activeRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    activeRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    activeRecorder.setAudioSamplingRate(44100)
                    activeRecorder.setAudioEncodingBitRate(96000)
                    activeRecorder.setOutputFile(file.absolutePath)
                    activeRecorder.prepare(); activeRecorder.start()
                    voiceRecorder = activeRecorder; voiceFile = file; isRecordingVoice = true; apiMessage = "جارٍ تسجيل الرسالة الصوتية..."
                } catch (error: Exception) { recorder?.release(); voiceRecorder = null; isRecordingVoice = false; apiMessage = "تعذر بدء التسجيل" }
            } else apiMessage = "يجب السماح باستخدام الميكروفون لتسجيل رسالة صوتية"
        }
        fun startVoiceRecording() {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                var recorder: MediaRecorder? = null
                try {
                    val file = File(context.cacheDir, "gsq_voice_${System.currentTimeMillis()}.m4a")
                    val activeRecorder = createChatAudioRecorder(context)
                    recorder = activeRecorder
                    activeRecorder.setAudioSource(MediaRecorder.AudioSource.MIC); activeRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    activeRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC); activeRecorder.setAudioSamplingRate(44100); activeRecorder.setAudioEncodingBitRate(96000)
                    activeRecorder.setOutputFile(file.absolutePath); activeRecorder.prepare(); activeRecorder.start()
                    voiceRecorder = activeRecorder; voiceFile = file; isRecordingVoice = true; apiMessage = "جارٍ تسجيل الرسالة الصوتية..."
                } catch (error: Exception) { recorder?.release(); voiceRecorder = null; isRecordingVoice = false; apiMessage = "تعذر بدء التسجيل" }
            } else audioPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
        fun stopAndSendVoice() {
            val conversationId = selectedConversationId ?: return
            val file = voiceFile ?: return
            var recordingValid = true
            try { voiceRecorder?.stop() } catch (_: Exception) { recordingValid = false; apiMessage = "التسجيل قصير جداً أو تعذر حفظه" }
            voiceRecorder?.release(); voiceRecorder = null; isRecordingVoice = false; voiceFile = null
            if (!recordingValid) { file.delete(); return }
            scope.launch {
                val uploaded = withContext(Dispatchers.IO) { ApiClient.uploadChatMediaFile(context, conversationId, file, "audio/mp4") }
                if (uploaded.ok) {
                    try {
                        val media = JSONObject(uploaded.body)
                        val sent = withContext(Dispatchers.IO) { ApiClient.sendMessage(context, conversationId, "", media.getString("url"), "audio", "audio/mp4", media.getLong("size_bytes"), replyTargetId) }
                        if (sent.ok) { replyTargetId = null; val refreshed = withContext(Dispatchers.IO) { ApiClient.messages(context, conversationId) }; if (refreshed.ok) chatMessages = JSONArray(refreshed.body); apiMessage = "تم إرسال الرسالة الصوتية" } else apiMessage = "فشل إرسال الرسالة الصوتية"
                    } catch (_: Exception) { apiMessage = "استجابة رفع الصوت غير صالحة" }
                } else apiMessage = "فشل رفع الرسالة الصوتية: ${uploaded.body}"
                file.delete()
            }
        }
        LaunchedEffect(screen, selectedConversationId, chatTargetUserId) {
            if (screen == Screen.CHATS) {
                val result = withContext(Dispatchers.IO) {
                    if (selectedConversationId == null) ApiClient.conversations(context) else ApiClient.messages(context, selectedConversationId!!)
                }
                apiMessage = if (result.ok) "متصل بالخادم" else "تعذر الاتصال (${result.status}): ${result.body}"
                if (result.ok) try { if (selectedConversationId == null) chatList = JSONArray(result.body) else chatMessages = JSONArray(result.body) } catch (_: Exception) { apiMessage = "استجابة المحادثات غير صالحة" }
                if (selectedConversationId != null) {
                    val presence = withContext(Dispatchers.IO) { ApiClient.chatPresence(context, selectedConversationId!!) }
                    if (presence.ok) try { chatPresence = JSONArray(presence.body) } catch (_: Exception) { chatPresence = JSONArray() }
                    val target = chatTargetUserId
                    if (target != null) {
                        val blockStatus = withContext(Dispatchers.IO) { ApiClient.chatBlockStatus(context, selectedConversationId!!, target) }
                        if (blockStatus.ok) try { chatUserBlocked = JSONObject(blockStatus.body).optBoolean("blocked") } catch (_: Exception) { }
                    }
                }
                refreshNotifications(showFailure = false)
            } else if (screen == Screen.REELS) {
                val result = withContext(Dispatchers.IO) { ApiClient.reels(context) }
                apiMessage = if (result.ok) "متصل بالخادم" else "تعذر الاتصال (${result.status}): ${result.body}"
                if (result.ok) try { reelsList = JSONArray(result.body) } catch (_: Exception) { apiMessage = "استجابة Reels غير صالحة" }
            }
        }
        DisposableEffect(screen, selectedConversationId) {
            val conversationId = selectedConversationId
            if (screen == Screen.CHATS && conversationId != null) {
                chatWebSocket = ApiClient.connectChat(context, conversationId, object : WebSocketListener() {
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        scope.launch {
                            try {
                                val event = JSONObject(text)
                                if (event.optString("type") == "typing.changed" && event.optString("user_id") != ApiClient.currentUserId()) {
                                    typingStatus = if (event.optBoolean("typing")) "الطرف الآخر يكتب الآن..." else ""
                                }
                            } catch (_: Exception) { }
                            val refreshed = withContext(Dispatchers.IO) { ApiClient.messages(context, conversationId) }
                            if (refreshed.ok) chatMessages = JSONArray(refreshed.body)
                            val presence = withContext(Dispatchers.IO) { ApiClient.chatPresence(context, conversationId) }
                            if (presence.ok) chatPresence = JSONArray(presence.body)
                            refreshNotifications(showFailure = false)
                        }
                    }
                })
            }
            onDispose { chatWebSocket?.close(1000, "Chat screen closed"); chatWebSocket = null; try { voiceRecorder?.stop() } catch (_: Exception) {}; voiceRecorder?.release(); voiceRecorder = null; voiceFile?.delete(); voiceFile = null; isRecordingVoice = false }
        }
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp, vertical = 10.dp)) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(Modifier.fillMaxWidth().padding(bottom=4.dp), horizontalArrangement = Arrangement.Start, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Default.Menu, contentDescription = uiText(language,"فتح القائمة الجانبية","Open side navigation","کردنەوەی لیستی لاوەکی"), modifier=Modifier.size(28.dp))
                    }
                    if (menuExpanded) androidx.compose.ui.window.Dialog(onDismissRequest = { menuExpanded = false }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
                        val drawerIsRtl = language != "en"
                        CompositionLocalProvider(LocalLayoutDirection provides if (drawerIsRtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                            Box(Modifier.fillMaxSize(), contentAlignment = if (drawerIsRtl) Alignment.CenterEnd else Alignment.CenterStart) {
                                // Logical end maps to the drawer's inner edge in both RTL and LTR layouts.
                                val drawerShape = RoundedCornerShape(topEnd=22.dp,bottomEnd=22.dp)
                                Surface(Modifier.fillMaxHeight().fillMaxWidth(0.88f), shape=drawerShape, tonalElevation=8.dp) {
                                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement=Arrangement.spacedBy(4.dp)) {
                                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                                            Text("GLOBAL SOUQ",Modifier.weight(1f),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.ExtraBold,color=MaterialTheme.colorScheme.primary)
                                            IconButton(onClick={menuExpanded=false}) { Icon(Icons.Default.Close,contentDescription=uiText(language,"إغلاق القائمة","Close menu","داخستنی لیست")) }
                                        }
                                        HorizontalDivider(Modifier.padding(vertical=8.dp))
                                        @Composable fun menuEntry(label:String, icon: androidx.compose.ui.graphics.vector.ImageVector, destination:Screen) {
                                            NavigationDrawerItem(label={Text(label)},selected=screen==destination,icon={Icon(icon,null)},onClick={menuExpanded=false;onNavigate(destination)},modifier=Modifier.fillMaxWidth())
                                        }
                                        menuEntry(uiText(language,"الإعدادات","Settings","ڕێکخستنەکان"),Icons.Default.Settings,Screen.SETTINGS)
                                        menuEntry(uiText(language,"خلاصة المتابَعين","Following feed","خۆراکی شوێنکەوتووان"),Icons.Default.People,Screen.FOLLOWING)
                                        menuEntry(uiText(language,"الاستكشاف والمقترحات","Discover & suggestions","دۆزینەوە و پێشنیارەکان"),Icons.Default.Explore,Screen.SOCIAL_STUDIO)
                                        menuEntry(uiText(language,"المجتمع","Community","کۆمەڵگا"),Icons.Default.Groups,Screen.SOCIAL)
                                        menuEntry(uiText(language,"الخدمات الذكية","Smart services","خزمەتگوزارییە زیرەکەکان"),Icons.Default.AutoAwesome,Screen.COMMERCE_TOOLS)
                                        menuEntry(uiText(language,"الصيانة والمستعمل والمزادات","Repair, used & auctions","چاککردنەوە و بەکارهاتوو و مزاد"),Icons.Default.Build,Screen.ADVANCED_SERVICES)
                                        menuEntry(uiText(language,"طلباتي","My orders","داواکارییەکانم"),Icons.Default.ReceiptLong,Screen.ORDERS)
                                        menuEntry(uiText(language,"سلة المشتريات","Shopping cart","سەبەتەی کڕین"),Icons.Default.ShoppingCart,Screen.CART)
                                        menuEntry(uiText(language,"ملفي الشخصي","My profile","پرۆفایلەکەم"),Icons.Default.Person,Screen.PROFILE)
                                        HorizontalDivider(Modifier.padding(vertical=8.dp))
                                        menuEntry(uiText(language,"التسجيل التجاري وإدارة المتجر","Merchant registration & studio","تۆمارکردنی بازرگانی و بەڕێوەبردنی فرۆشگا"),Icons.Default.Store,Screen.MERCHANT_STUDIO)
                                        if(isMerchant) menuEntry(uiText(language,"قسم الصيانة","Repair center","بەشی چاککردنەوە"),Icons.Default.Build,Screen.REPAIR_PARTS)
                                    }
                                }
                            }
                        }
                    }
                    IconButton(onClick = { notificationsOpen = true }) {
                        Box {
                            Icon(Icons.Default.Notifications, contentDescription = uiText(language,"الإشعارات","Notifications","ئاگادارکردنەوەکان"), modifier=Modifier.size(25.dp))
                            if(unreadNotificationCount>0) Text(if(unreadNotificationCount>99) "99+" else unreadNotificationCount.toString(), modifier=Modifier.align(Alignment.TopEnd).background(Color(0xFFD9435A),RoundedCornerShape(50.dp)).padding(horizontal=4.dp, vertical=1.dp), color=Color.White, fontSize=9.sp, fontWeight=FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Column(horizontalAlignment=Alignment.End) {
                        Text("GLOBAL SOUQ", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color=MaterialTheme.colorScheme.primary)
                        Text(if(language=="en") "Shop · Connect · Share" else if(language=="ku") "بازرگانی · پەیوەندی · هاوبەشی" else "تسوّق · تواصل · شارك", style=MaterialTheme.typography.labelSmall, color=MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (chatReportDialogOpen) AlertDialog(
                onDismissRequest={chatReportDialogOpen=false},
                title={Text("الإبلاغ عن الرسالة")},
                text={ Column(Modifier.heightIn(max=420.dp).verticalScroll(rememberScrollState()), verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text("حدد سبب البلاغ. لن يتم إشعار الطرف الآخر بهوية المُبلّغ.")
                    val reasons=listOf("spam" to "رسائل مزعجة أو إعلانات متكررة", "harassment" to "تحرش أو مضايقة أو تنمّر", "fraud" to "احتيال أو طلب أموال مشبوه", "unsafe_content" to "تهديد أو محتوى غير آمن", "other" to "سبب آخر")
                    reasons.forEach { (code,label) -> Row(Modifier.fillMaxWidth().clickable { chatReportReason=code },verticalAlignment=Alignment.CenterVertically) { RadioButton(selected=chatReportReason==code,onClick={chatReportReason=code});Text(label) } }
                    OutlinedTextField(value=chatReportDescription,onValueChange={chatReportDescription=it.take(1000)},modifier=Modifier.fillMaxWidth(),label={Text("تفاصيل إضافية (اختياري)")},minLines=2)
                } },
                confirmButton={TextButton(onClick={scope.launch { val conversationId=selectedConversationId; if(conversationId==null){chatReportDialogOpen=false;return@launch}; val result=withContext(Dispatchers.IO){ApiClient.reportChatMessage(context,conversationId,chatReportMessageId,chatReportReason,chatReportDescription)};chatReportDialogOpen=false;apiMessage=if(result.ok) "تم إرسال البلاغ إلى فريق المراجعة." else "تعذر إرسال البلاغ: ${result.body}" }}){Text("إرسال البلاغ")}},
                dismissButton={TextButton(onClick={chatReportDialogOpen=false}){Text("إلغاء")}}
            )
            if (notificationsOpen) AlertDialog(onDismissRequest = { notificationsOpen = false }, title = {
                Row(verticalAlignment=Alignment.CenterVertically) { Icon(Icons.Default.Notifications,null,tint=MaterialTheme.colorScheme.primary); Spacer(Modifier.width(8.dp)); Column(Modifier.weight(1f)) { Text(uiText(language,"النشاط والإشعارات","Activity & notifications","چالاکی و ئاگادارکردنەوەکان"),fontWeight=FontWeight.Bold); Text(uiText(language,"$unreadNotificationCount غير مقروء","$unreadNotificationCount unread","$unreadNotificationCount نەخوێندراوە"),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }; TextButton(enabled=!notificationsRefreshing,onClick={scope.launch { refreshNotifications(showFailure=true) }}) { if (notificationsRefreshing) CircularProgressIndicator(Modifier.size(16.dp),strokeWidth=2.dp) else Icon(Icons.Default.Refresh,null); Spacer(Modifier.width(4.dp)); Text(uiText(language,"تحديث","Refresh","نوێکردنەوە")) } }
            }, text = {
                Column(Modifier.heightIn(max=460.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(9.dp)) {
                    if (notificationStatus.isNotBlank()) Text(notificationStatus, style=MaterialTheme.typography.bodySmall, color=MaterialTheme.colorScheme.secondary)
                    if (visibleNotifications.isEmpty()) Column(Modifier.fillMaxWidth().padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally) { Icon(Icons.Default.Notifications,null,modifier=Modifier.size(38.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant); Text(uiText(language,"لا توجد إشعارات ظاهرة وفق تفضيلاتك.","No notifications match your preferences","هیچ ئاگادارکردنەوەیەک لەگەڵ هەڵبژاردەکانت ناگونجێت.")) }
                    visibleNotifications.forEach { notification ->
                        val unread=notification.optString("read_at").isBlank() || notification.optString("read_at")=="null"
                        val kind=notification.optString("type")
                        val activityIcon=when(kind) {
                            "new_follower","follow_request","follow_request_accepted" -> Icons.Default.PersonAdd
                            "new_message","direct_message","group_message" -> Icons.Default.Chat
                            else -> Icons.Default.Notifications
                        }
                        Card(Modifier.fillMaxWidth(), colors=CardDefaults.cardColors(containerColor=if(unread) MaterialTheme.colorScheme.primaryContainer.copy(alpha=.42f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha=.48f)), shape=RoundedCornerShape(16.dp)) {
                            Row(Modifier.fillMaxWidth().padding(11.dp),verticalAlignment=Alignment.Top) {
                                Box(Modifier.size(42.dp).background(MaterialTheme.colorScheme.surface,RoundedCornerShape(50.dp)),contentAlignment=Alignment.Center) { Icon(activityIcon,null,tint=MaterialTheme.colorScheme.primary) }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                    Text(notification.optString("title"),fontWeight=FontWeight.Bold)
                                    Text(notification.optString("body"),style=MaterialTheme.typography.bodySmall)
                                    val notificationId = notification.optString("id")
                                    if(unread) TextButton(enabled=notificationId.isNotBlank() && notificationId!="null" && notificationId !in notificationsMarkingIds, contentPadding=PaddingValues(0.dp),onClick={ scope.launch { markNotificationReadSafely(notification) } }) {
                                        if (notificationId in notificationsMarkingIds) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth=2.dp)
                                        else Text(uiText(language,"تحديد كمقروء","Mark as read","وەک خوێندراوە دیاری بکە"))
                                    }
                                }
                                if(unread) Box(Modifier.padding(top=7.dp).size(8.dp).background(MaterialTheme.colorScheme.primary,RoundedCornerShape(50.dp)))
                            }
                        }
                    }
                }
            }, confirmButton = { TextButton(onClick = { notificationsOpen = false }) { Text(uiText(language,"إغلاق","Close","داخستن")) } })
            Spacer(Modifier.height(12.dp))
            val title = when (language) { "en" -> screen.labelEn; "ku" -> screen.labelKu; else -> screen.labelAr }
            if (screen != Screen.HOME) Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            val isRtlLayout = LocalLayoutDirection.current == LayoutDirection.Rtl
            AnimatedContent(
                targetState = screen,
                transitionSpec = {
                    val forward = (targetState.ordinal >= initialState.ordinal) xor isRtlLayout
                    val enter = slideInHorizontally(initialOffsetX = { width -> if (forward) width / 5 else -width / 5 }, animationSpec = androidx.compose.animation.core.tween(300, easing = androidx.compose.animation.core.FastOutSlowInEasing)) + fadeIn(animationSpec = androidx.compose.animation.core.tween(260)) + scaleIn(initialScale = 0.965f, animationSpec = androidx.compose.animation.core.tween(300, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                    val exit = slideOutHorizontally(targetOffsetX = { width -> if (forward) -width / 7 else width / 7 }, animationSpec = androidx.compose.animation.core.tween(220, easing = androidx.compose.animation.core.FastOutLinearInEasing)) + fadeOut(animationSpec = androidx.compose.animation.core.tween(180)) + scaleOut(targetScale = 0.985f, animationSpec = androidx.compose.animation.core.tween(220))
                    (enter togetherWith exit).using(SizeTransform(clip = false))
                },
                label = "global-souq-screen-transition"
            ) { activeScreen ->
            when (activeScreen) {
                Screen.HOME -> HomeMarketplace(language, isMerchant, onNavigate)
                Screen.FOLLOWING -> FollowingFeedScreen(language)
                Screen.SOCIAL -> SocialHubScreen(language)
                Screen.SOCIAL_STUDIO -> SocialPlatformStudioScreen(language)
                Screen.SEARCH -> SmartSearchExperience(language)
                Screen.COMMERCE_TOOLS -> CommerceToolsScreen(language, onNavigate)
                Screen.STORES -> StoreDirectoryScreen(language, onNavigate)
                Screen.CART -> CartCheckoutScreen(language)
                Screen.PRODUCTS -> SmartSearchExperience(language)
                Screen.CHATS -> {
                    Text("دردشة المستخدم والتاجر", style = MaterialTheme.typography.titleMedium)
                    Text(apiMessage, style = MaterialTheme.typography.bodySmall)
                    val unreadChatNotifications = (0 until chatNotifications.length()).mapNotNull { chatNotifications.optJSONObject(it) }.filter { it.optString("type") in setOf("new_message", "direct_message", "group_message") && (it.optString("read_at").isBlank() || it.optString("read_at") == "null") }
                    if (unreadChatNotifications.isNotEmpty()) {
                        Text("إشعارات رسائل جديدة: ${unreadChatNotifications.size}", style = MaterialTheme.typography.labelMedium)
                        unreadChatNotifications.take(3).forEach { notification ->
                            TextButton(onClick = { scope.launch { markNotificationReadSafely(notification) } }) {
                                Text("${notification.optString("title")}: ${notification.optString("body")}")
                            }
                        }
                    }
                    if (selectedConversationId != null) {
                        val onlineCount = (0 until chatPresence.length()).count { chatPresence.optJSONObject(it)?.optBoolean("is_online") == true }
                        val lastSeen = (0 until chatPresence.length()).mapNotNull { chatPresence.optJSONObject(it) }.filter { !it.optBoolean("is_online") }.map { it.optString("last_seen_at") }.filter { it.isNotBlank() && it != "null" }.maxOrNull().orEmpty()
                        Text("متصل الآن: $onlineCount  •  آخر ظهور: ${if (lastSeen.isBlank()) "غير متاح" else lastSeen}  •  $typingStatus", style = MaterialTheme.typography.labelSmall)
                    }
                    if (selectedConversationId == null) {
                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(chatList.length()) { index ->
                                val item = chatList.optJSONObject(index) ?: JSONObject()
                                Card(Modifier.fillMaxWidth().clickable {
                                    selectedConversationId = item.optString("conversation_id").takeIf { it.isNotBlank() }
                                    val me = ApiClient.currentUserId()
                                    chatTargetUserId = if (me == item.optString("buyer_user_id")) item.optString("store_owner_user_id").takeIf { it.isNotBlank() } else item.optString("buyer_user_id").takeIf { it.isNotBlank() }
                                    chatUserBlocked = false
                                }) {
                                    Column(Modifier.padding(14.dp)) {
                                        Text(item.optString("store_name", "متجر"), fontWeight = FontWeight.Bold)
                                        Text(item.optString("subject", "محادثة جديدة"))
                                        Text("رسائل غير مقروءة: ${item.optInt("unread_count", 0)}", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { selectedConversationId = null; chatMessages = JSONArray(); chatPresence = JSONArray(); chatTargetUserId = null }) { Text("رجوع") }
                            TextButton(enabled = chatTargetUserId != null, onClick = {
                                val conversationId = selectedConversationId ?: return@TextButton
                                val target = chatTargetUserId ?: return@TextButton
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) { ApiClient.blockChatUser(context, conversationId, target, !chatUserBlocked) }
                                    if (result.ok) { chatUserBlocked = !chatUserBlocked; apiMessage = if (chatUserBlocked) "تم حظر الطرف الآخر" else "تم إلغاء الحظر" } else apiMessage = "تعذر تغيير حالة الحظر"
                                }
                            }) { Text(if (chatUserBlocked) "إلغاء الحظر" else "حظر الطرف الآخر") }
                        }
                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(chatMessages.length()) { index ->
                                val message = chatMessages.optJSONObject(index) ?: JSONObject()
                                val messageId = message.optString("id")
                                val isOwnMessage = message.optString("sender_user_id") == ApiClient.currentUserId()
                                Box(Modifier.fillMaxWidth()) {
                                    Card(Modifier.fillMaxWidth().combinedClickable(onClick={}, onLongClick={ selectedMessageMenuId=messageId })) { Column(Modifier.padding(12.dp)) {
                                        if (message.optString("reply_to_message_id").isNotBlank()) Text("رد على رسالة", style = MaterialTheme.typography.labelSmall)
                                        Text(if (message.optString("deleted_at").let { it.isNotBlank() && it != "null" }) "تم حذف هذه الرسالة" else message.optString("body"))
                                        if (message.optString("attachment_url").isNotBlank()) {
                                            Text("مرفق: ${message.optString("attachment_kind")}", style = MaterialTheme.typography.bodySmall)
                                            TextButton(onClick = {
                                                val mediaUrl = message.optString("attachment_url")
                                                val mime = message.optString("attachment_mime", "application/octet-stream")
                                                scope.launch {
                                                    val file = withContext(Dispatchers.IO) { ApiClient.downloadChatMedia(context, mediaUrl, mime) }
                                                    if (file != null) {
                                                        val contentUri = FileProvider.getUriForFile(context, "com.globalsouq.app.fileprovider", file)
                                                        val view = Intent(Intent.ACTION_VIEW).setDataAndType(contentUri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                        try { context.startActivity(Intent.createChooser(view, "فتح المرفق")) } catch (_: Exception) { apiMessage = "لا يوجد تطبيق لفتح هذا النوع من الملفات" }
                                                    } else apiMessage = "تعذر تنزيل المرفق"
                                                }
                                            }) { Text("تنزيل وفتح") }
                                        }
                                        Text(if (message.optString("read_at").isNotBlank() && message.optString("read_at")!="null") "مقروء ✓✓" else "تم الإرسال ✓", style = MaterialTheme.typography.labelSmall)
                                        Text("اضغط مطولاً لعرض خيارات الرسالة", style=MaterialTheme.typography.labelSmall, color=MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(message.optString("created_at"), style = MaterialTheme.typography.labelSmall)
                                    } }
                                    DropdownMenu(expanded=selectedMessageMenuId==messageId,onDismissRequest={selectedMessageMenuId=null}) {
                                        DropdownMenuItem(text={Text("رد على الرسالة")},leadingIcon={Icon(Icons.Default.Reply,null)},onClick={selectedMessageMenuId=null;replyTargetId=messageId})
                                        DropdownMenuItem(text={Text("نسخ النص")},leadingIcon={Icon(Icons.Default.ContentCopy,null)},onClick={selectedMessageMenuId=null;val clipboard=context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager;clipboard.setPrimaryClip(android.content.ClipData.newPlainText("message",message.optString("body")));apiMessage="تم نسخ الرسالة."})
                                        if (isOwnMessage) {
                                            DropdownMenuItem(text={Text("تعديل الرسالة")},leadingIcon={Icon(Icons.Default.Edit,null)},onClick={selectedMessageMenuId=null;editingMessageId=messageId;editingDraft=message.optString("body")})
                                            DropdownMenuItem(text={Text("حذف الرسالة")},leadingIcon={Icon(Icons.Default.Delete,null)},onClick={selectedMessageMenuId=null;scope.launch { val result=withContext(Dispatchers.IO){ApiClient.deleteMessage(context,messageId)};if(result.ok){val refreshed=withContext(Dispatchers.IO){ApiClient.messages(context,selectedConversationId!!)};if(refreshed.ok)chatMessages=JSONArray(refreshed.body)}else apiMessage="لا يمكن حذف الرسالة: ${result.body}" }})
                                        } else {
                                            DropdownMenuItem(text={Text("إبلاغ عن الرسالة")},leadingIcon={Icon(Icons.Default.Flag,null)},onClick={selectedMessageMenuId=null;chatReportMessageId=messageId;chatReportReason="spam";chatReportDescription="";chatReportDialogOpen=true})
                                        }
                                    }
                                }
                            }
                        }
                        if (replyTargetId != null) TextButton(onClick = { replyTargetId = null }) { Text("إلغاء الرد") }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(value = messageDraft, onValueChange = { messageDraft = it; chatWebSocket?.send(JSONObject().put("type", "typing").put("typing", true).toString()) }, modifier = Modifier.weight(1f), label = { Text("اكتب رسالة") })
                            TextButton(onClick = { attachmentPicker.launch("*/*") }) { Text("إرفاق") }
                            TextButton(onClick = { if (isRecordingVoice) stopAndSendVoice() else startVoiceRecording() }) { Text(if (isRecordingVoice) "إيقاف وإرسال الصوت" else "🎙 صوت") }
                            Button(enabled = messageDraft.isNotBlank(), onClick = {
                                val conversationId = selectedConversationId ?: return@Button
                                val text = messageDraft
                                scope.launch { val sent = withContext(Dispatchers.IO) { ApiClient.sendMessage(context, conversationId, text, replyToMessageId = replyTargetId) }; if (sent.ok) { chatWebSocket?.send(JSONObject().put("type", "typing").put("typing", false).toString()); messageDraft = ""; replyTargetId = null; val refreshed = withContext(Dispatchers.IO) { ApiClient.messages(context, conversationId) }; if (refreshed.ok) chatMessages = JSONArray(refreshed.body) } else apiMessage = "فشل إرسال الرسالة: ${sent.body}" }
                            }) { Text("إرسال") }
                        }
                    }
                }
                Screen.REELS -> ReelsExperience(reelsList, apiMessage, onNavigate) {
                    scope.launch { val refreshed = withContext(Dispatchers.IO) { ApiClient.reels(context) }; if (refreshed.ok) try { reelsList = JSONArray(refreshed.body) } catch (_: Exception) { apiMessage = "استجابة Reels غير صالحة" } }
                }
                Screen.ORDERS -> FeatureList(language, listOf("Cart", "Checkout", "Order history", "Shipping tracking", "Payment status"))
                Screen.PROFILE -> ProfileScreen(language, onNavigate)
                Screen.MERCHANT_STUDIO -> MerchantStudioScreen(language)
                Screen.REPAIR_PARTS -> SmartSearchExperience(language, if(language=="en") "mobile repair parts" else if(language=="ku") "پارچەکانی چاککردن" else "قطع صيانة الموبايل")
                Screen.ADVANCED_SERVICES -> MarketplaceServicesScreen(language)
                Screen.NOTIFICATIONS -> FeatureList(language, listOf("الإشعارات الجديدة", "إشعارات الطلبات", "إشعارات الرسائل"))
                Screen.SETTINGS -> SettingsScreen(language, isMerchant, onLanguage = onLanguage, onOpenSavedReels = { onNavigate(Screen.REELS) }, darkMode = darkMode, onDarkModeChange = onDarkModeChange)
                else -> FeatureList(language, listOf("Marketplace preview"))
            }
            }
            Spacer(Modifier.height(8.dp)); Text("API-connected social screens; other marketplace modules are being integrated.", style = MaterialTheme.typography.bodySmall)
        }
        if (editingMessageId != null) {
            AlertDialog(
                onDismissRequest = { editingMessageId = null },
                title = { Text("تعديل الرسالة") },
                text = { OutlinedTextField(value = editingDraft, onValueChange = { editingDraft = it }, label = { Text("نص الرسالة") }) },
                confirmButton = { TextButton(onClick = {
                    val id = editingMessageId ?: return@TextButton
                    scope.launch {
                        val result = withContext(Dispatchers.IO) { ApiClient.editMessage(context, id, editingDraft) }
                        if (result.ok) { val refreshed = withContext(Dispatchers.IO) { ApiClient.messages(context, selectedConversationId!!) }; if (refreshed.ok) chatMessages = JSONArray(refreshed.body); editingMessageId = null }
                        else apiMessage = "لا يمكن تعديل الرسالة: ${result.body}"
                    }
                }) { Text("حفظ") } },
                dismissButton = { TextButton(onClick = { editingMessageId = null }) { Text("إلغاء") } }
            )
        }
    }
}

@Composable
private fun SmartSearchExperience(language: String, initialQuery: String = "") {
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
    var loading by remember { mutableStateOf(false) }
    fun runSearch() {
        val minValue = minPrice.toBigDecimalOrNull()
        val maxValue = maxPrice.toBigDecimalOrNull()
        val ratingValue = minRating.toBigDecimalOrNull()
        if (minPrice.isNotBlank() && minValue == null) { status = "أدخل قيمة صحيحة للحد الأدنى للسعر."; return }
        if (maxPrice.isNotBlank() && maxValue == null) { status = "أدخل قيمة صحيحة للحد الأعلى للسعر."; return }
        if (minValue != null && minValue.signum() < 0 || maxValue != null && maxValue.signum() < 0 || minValue != null && maxValue != null && minValue > maxValue) {
            status = "نطاق السعر غير صحيح؛ يجب أن يكون الحد الأدنى أقل من أو مساوياً للحد الأعلى."; return
        }
        if (minRating.isNotBlank() && (ratingValue == null || ratingValue < java.math.BigDecimal.ZERO || ratingValue > java.math.BigDecimal("5"))) {
            status = "أقل تقييم يجب أن يكون رقماً بين 0 و5."; return
        }
        scope.launch {
            loading = true
            status = ""
            try {
                val result = withContext(Dispatchers.IO) { ApiClient.smartSearch(context, query.trim(), minPrice, maxPrice, minRating, if (onlyAvailable) true else null, sort, locale, country.trim(), city.trim()) }
                if (result.ok) {
                    try {
                        val data = JSONObject(result.body)
                        products = data.optJSONArray("products") ?: JSONArray()
                        stores = data.optJSONArray("stores") ?: JSONArray()
                        status = "${products.length()} منتجات • ${stores.length()} متاجر"
                        if (query.isNotBlank()) withContext(Dispatchers.IO) { ApiClient.saveSearch(context, query.trim(), locale) }
                    } catch (_: Exception) { products = JSONArray(); stores = JSONArray(); status = "تعذر قراءة نتائج البحث؛ حاول مرة أخرى." }
                } else status = "فشل البحث (${result.code}): ${result.body}"
            } catch (_: Exception) {
                status = "تعذر الاتصال بالخادم. تحقق من اتصال الإنترنت وعنوان API ثم أعد المحاولة."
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
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp)) {
        OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(if (language == "en") "Search products and stores" else if (language == "ku") "گەڕان بۆ بەرهەم و فرۆشگا" else "ابحث عن المنتجات والمتاجر") },
            trailingIcon = { IconButton(onClick = { runSearch() }) { Icon(Icons.Default.Search, contentDescription = "بحث") } })
        if (suggestions.length() > 0) {
            androidx.compose.foundation.lazy.LazyRow(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(minOf(suggestions.length(), 8)) { idx ->
                    val item = suggestions.optJSONObject(idx) ?: JSONObject()
                    AssistChip(onClick = { when(item.optString("type")){ "country" -> { country = item.optString("label"); query = "" }; "city" -> { val parts=item.optString("label").split(" · "); city=parts.firstOrNull().orEmpty(); if(parts.size>1) country=parts.last(); query="" }; else -> query=item.optString("label") }; runSearch() }, label = { Text(item.optString("label"), maxLines = 1) })
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = minPrice, onValueChange = { minPrice = it.filter { ch -> ch.isDigit() || ch == '.' }.take(12) }, modifier = Modifier.weight(1f), label = { Text("أقل سعر") }, singleLine = true)
            OutlinedTextField(value = maxPrice, onValueChange = { maxPrice = it.filter { ch -> ch.isDigit() || ch == '.' }.take(12) }, modifier = Modifier.weight(1f), label = { Text("أعلى سعر") }, singleLine = true)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = minRating, onValueChange = { minRating = it.filter { ch -> ch.isDigit() || ch == '.' }.take(3) }, modifier = Modifier.weight(1f), label = { Text("أقل تقييم 0–5") }, singleLine = true)
            Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(checked = onlyAvailable, onCheckedChange = { onlyAvailable = it }); Text("متوفر فقط") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = country, onValueChange = { country = it }, modifier = Modifier.weight(1f), label = { Text("البلد") }, singleLine = true)
            OutlinedTextField(value = city, onValueChange = { city = it }, modifier = Modifier.weight(1f), label = { Text("المدينة") }, singleLine = true)
        }
        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            items(listOf("newest" to "الأحدث", "price_asc" to "الأقل سعراً", "price_desc" to "الأعلى سعراً", "best_selling" to "الأكثر مبيعاً", "rating" to "الأعلى تقييماً")) { (key, label) ->
                FilterChip(selected = sort == key, onClick = { sort = key }, label = { Text(label, maxLines = 1) })
            }
        }
        Button(onClick = { runSearch() }, modifier = Modifier.fillMaxWidth(), enabled = !loading) { Text(if (loading) "جارٍ البحث..." else "بحث وتطبيق الفلاتر") }
        if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall)
        if (products.length() == 0 && stores.length() == 0 && history.length() > 0) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("عمليات البحث الأخيرة", fontWeight = FontWeight.SemiBold)
                TextButton(onClick = { scope.launch { val cleared=withContext(Dispatchers.IO){ApiClient.clearSearchHistory(context)}; if(cleared.ok) history=JSONArray() } }) { Text("مسح السجل") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (0 until minOf(history.length(), 5)).forEach { idx ->
                    val term = history.optJSONObject(idx)?.optString("query").orEmpty()
                    if (term.isNotBlank()) AssistChip(onClick = { query = term; runSearch() }, label = { Text(term, maxLines = 1) })
                }
            }
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(products.length()) { idx ->
                val item = products.optJSONObject(idx) ?: JSONObject()
                Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                    Text(item.optString("title"), fontWeight = FontWeight.Bold)
                    val amount = runCatching { java.math.BigDecimal(item.optString("price_minor", "0")).movePointLeft(2).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString() }.getOrDefault("—")
                    Text("${item.optString("store_name")} • $amount ${item.optString("currency_code")}")
                    Text("التقييم ${item.optString("average_rating")} (${item.optInt("review_count")}) • مبيعات ${item.optLong("units_sold")}", style = MaterialTheme.typography.bodySmall)
                    Text(if (item.isNull("available_quantity")) "خدمة" else "المتوفر: ${item.optLong("available_quantity")}", style = MaterialTheme.typography.bodySmall)
                } }
            }
            items(stores.length()) { idx ->
                val item = stores.optJSONObject(idx) ?: JSONObject()
                Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                    Text(item.optString("name"), fontWeight = FontWeight.Bold)
                    Text("متجر • ${item.optInt("product_count")} منتجات • ${item.optString("verification_status")}", style = MaterialTheme.typography.bodySmall)
                } }
            }
        }
    }
}

@Composable
private fun ColumnScope.ReelsExperience(reels: JSONArray, apiMessage: String, onNavigate: (Screen) -> Unit, onRefresh: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pageCount = reels.length()
    val pagerState = rememberPagerState(pageCount = { pageCount.coerceAtLeast(1) })
    var caption by remember { mutableStateOf("") }
    var videoUri by remember { mutableStateOf<Uri?>(null) }
    var coverUri by remember { mutableStateOf<Uri?>(null) }
    var uploadMessage by remember { mutableStateOf("") }
    var uploading by remember { mutableStateOf(false) }
    var commentsFor by remember { mutableStateOf<String?>(null) }
    var comments by remember { mutableStateOf(JSONArray()) }
    var commentDraft by remember { mutableStateOf("") }
    var replyParentId by remember { mutableStateOf<String?>(null) }
    var storeReels by remember { mutableStateOf<JSONArray?>(null) }
    var storeTitle by remember { mutableStateOf("") }
    var myStores by remember { mutableStateOf(JSONArray()) }
    var selectedStoreId by remember { mutableStateOf("") }
    var storeMenuExpanded by remember { mutableStateOf(false) }
    var reelProductQuery by remember { mutableStateOf("") }
    var reelProductResults by remember { mutableStateOf(JSONArray()) }
    var selectedReelProductId by remember { mutableStateOf("") }
    var selectedReelProductTitle by remember { mutableStateOf("") }
    var reelProductCurrency by remember { mutableStateOf("USD") }
    LaunchedEffect(Unit) {
        val result = withContext(Dispatchers.IO) { ApiClient.myStores(context) }
        if (result.ok) try { myStores = JSONArray(result.body) } catch (_: Exception) { }
    }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> videoUri = uri }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> coverUri = uri }

    Column(Modifier.fillMaxWidth().weight(1f)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("رليز GLOBAL SOUQ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row {
                TextButton(onClick = { videoPicker.launch("video/*") }) { Text("اختيار فيديو") }
                TextButton(onClick = { coverPicker.launch("image/*") }) { Text("الغلاف") }
                TextButton(onClick = { scope.launch { val result = withContext(Dispatchers.IO) { ApiClient.savedReels(context) }; if (result.ok) { storeReels = JSONArray(result.body); storeTitle = "الفيديوهات المحفوظة" } else uploadMessage = "تعذر تحميل المحفوظات" } }) { Text("المحفوظات") }
            }
        }
        OutlinedTextField(value = caption, onValueChange = { caption = it.take(2200) }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("وصف الفيديو") })
        OutlinedTextField(value=reelProductQuery,onValueChange={reelProductQuery=it},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text("اربط منتجاً بالفيديو (اختياري)")},placeholder={Text("ابحث عن المنتج الذي يظهر في الفيديو")})
        OutlinedTextField(value=reelProductCurrency,onValueChange={reelProductCurrency=it.filter(Char::isLetter).uppercase().take(3)},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text("عملة المنتج (ISO، مثال EUR أو USD)")})
        Row(verticalAlignment=Alignment.CenterVertically) {
            TextButton(enabled=reelProductQuery.trim().length>=2,onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.smartSearch(context,reelProductQuery.trim(),locale="ar",currency=reelProductCurrency)}; if(r.ok)try{reelProductResults=JSONObject(r.body).optJSONArray("products")?:JSONArray()}catch(_:Exception){uploadMessage="استجابة البحث غير صالحة"}else uploadMessage="تعذر البحث عن المنتج" }}) { Text("بحث عن منتج") }
            if(selectedReelProductId.isNotBlank()) Text("تم اختيار: $selectedReelProductTitle",style=MaterialTheme.typography.labelSmall)
        }
        val ownedStoreIds=(0 until myStores.length()).mapNotNull{myStores.optJSONObject(it)?.takeIf{store->store.optString("member_role") in setOf("owner","manager","catalog_manager")}?.optString("store_id")}.toSet()
        val visibleReelProducts=(0 until reelProductResults.length()).mapNotNull{reelProductResults.optJSONObject(it)}.filter{product->val store=product.optString("store_id");if(selectedStoreId.isNotBlank())store==selectedStoreId else store in ownedStoreIds}.take(4)
        visibleReelProducts.forEach { product -> Row(Modifier.fillMaxWidth().clickable { selectedReelProductId=product.optString("product_id"); selectedReelProductTitle=product.optString("title"); reelProductResults=JSONArray() }.padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically){ Text(product.optString("title"),modifier=Modifier.weight(1f),style=MaterialTheme.typography.bodySmall); TextButton(onClick={selectedReelProductId=product.optString("product_id");selectedReelProductTitle=product.optString("title");reelProductResults=JSONArray()}){Text("اختيار")} } }
        if(reelProductResults.length()>0&&visibleReelProducts.isEmpty())Text("لا توجد نتائج من متجرك الذي اخترته أو من متاجرك التي تملك صلاحية إدارتها.",style=MaterialTheme.typography.labelSmall)
        if(selectedReelProductId.isNotBlank()) TextButton(onClick={selectedReelProductId="";selectedReelProductTitle=""}){Text("إزالة المنتج المرتبط")}

        Box {
            TextButton(onClick = { storeMenuExpanded = true }) { Text(if (selectedStoreId.isBlank()) "النشر على الحساب الشخصي ▾" else "النشر على المتجر المحدد ▾") }
            DropdownMenu(expanded = storeMenuExpanded, onDismissRequest = { storeMenuExpanded = false }) {
                DropdownMenuItem(text = { Text("حساب شخصي") }, onClick = { selectedStoreId = ""; storeMenuExpanded = false })
                (0 until myStores.length()).forEach { index ->
                    val store = myStores.optJSONObject(index) ?: JSONObject()
                    if (store.optString("approval_status") == "approved" && store.optString("member_role") in setOf("owner", "manager", "catalog_manager")) {
                        DropdownMenuItem(text = { Text(store.optString("name")) }, onClick = { selectedStoreId = store.optString("store_id"); storeMenuExpanded = false })
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (videoUri == null) "لم يتم اختيار فيديو" else "تم اختيار الفيديو", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
            TextButton(enabled = videoUri != null && !uploading, onClick = {
                val selectedVideo = videoUri ?: return@TextButton
                scope.launch {
                    uploading = true; uploadMessage = "جارٍ رفع الفيديو..."
                    val videoResult = withContext(Dispatchers.IO) { ApiClient.uploadReelMedia(context, selectedVideo, "video") }
                    if (!videoResult.ok) { uploadMessage = "فشل رفع الفيديو: ${videoResult.body}"; uploading = false; return@launch }
                    val videoJson = try { JSONObject(videoResult.body) } catch (_: Exception) { JSONObject() }
                    var coverUrl: String? = videoJson.optString("thumbnail_url").takeIf { it.isNotBlank() && it != "null" }
                    val selectedCover = coverUri
                    if (selectedCover != null) {
                        uploadMessage = "جارٍ رفع صورة الغلاف..."
                        val coverResult = withContext(Dispatchers.IO) { ApiClient.uploadReelMedia(context, selectedCover, "image") }
                        if (!coverResult.ok) { uploadMessage = "تم رفع الفيديو لكن فشل الغلاف: ${coverResult.body}"; uploading = false; return@launch }
                        val coverJson = JSONObject(coverResult.body)
                        coverUrl = coverJson.optString("thumbnail_url").takeIf { it.isNotBlank() && it != "null" } ?: coverJson.optString("url").takeIf { it.isNotBlank() }
                    }
                    val duration = withContext(Dispatchers.IO) {
                        val retriever = MediaMetadataRetriever()
                        try { retriever.setDataSource(context, selectedVideo); (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) } catch (_: Exception) { 0L } finally { try { retriever.release() } catch (_: Exception) {} }
                    }
                    if (duration !in 1000L..180000L) { uploadMessage = "مدة الفيديو يجب أن تكون بين ثانية و3 دقائق."; uploading = false; return@launch }
                    val created = withContext(Dispatchers.IO) { ApiClient.createReel(context, videoJson.optString("url"), coverUrl, caption, duration, storeId=selectedStoreId.takeIf { it.isNotBlank() }, topicTags=Regex("#([A-Za-z0-9_]{2,32})").findAll(caption).map { it.groupValues[1].lowercase() }.distinct().take(12).toList()) }
                    uploadMessage = if (created.ok) "تم نشر الفيديو بنجاح" else "فشل نشر الفيديو: ${created.body}"
                    if (created.ok) {
                        val newReelId=try{JSONObject(created.body).optString("id")}catch(_:Exception){""}
                        if(newReelId.isNotBlank() && selectedReelProductId.isNotBlank()){
                            val linked=withContext(Dispatchers.IO){ApiClient.linkReelProduct(context,newReelId,selectedReelProductId,reelProductCurrency)}
                            uploadMessage=if(linked.ok) "تم نشر الفيديو وربط المنتج به؛ يمكن الشراء من داخل الفيديو." else "نُشر الفيديو لكن تعذر ربط المنتج: ${linked.body}"
                        }
                        caption = ""; videoUri = null; coverUri = null; selectedReelProductId="";selectedReelProductTitle="";reelProductQuery=""; onRefresh()
                    }
                    uploading = false
                }
            }) { Text(if (uploading) "جارٍ النشر…" else "نشر") }
        }
        if (uploadMessage.isNotBlank()) Text(uploadMessage, style = MaterialTheme.typography.labelSmall)
        if (apiMessage.isNotBlank() && pageCount == 0) Text(apiMessage, style = MaterialTheme.typography.bodySmall)
        if (pageCount == 0) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { Text("لا توجد فيديوهات بعد. اختر فيديو وابدأ النشر.") }
        } else {
            VerticalPager(state = pagerState, modifier = Modifier.fillMaxWidth().weight(1f), beyondViewportPageCount = 1) { page ->
                val reel = reels.optJSONObject(page) ?: JSONObject()
                val reelId = reel.optString("id")
                val videoUrl = ApiClient.resolveReelMediaUrl(context, reel.optString("video_url"))
                val isCurrent = pagerState.currentPage == page
                val lifecycleOwner = LocalLifecycleOwner.current
                var firstFrameRendered by remember(reelId) { mutableStateOf(false) }
                val player = remember(reelId, videoUrl) {
                    ExoPlayer.Builder(context).setMediaSourceFactory(DefaultMediaSourceFactory(DefaultHttpDataSource.Factory().setDefaultRequestProperties(ApiClient.reelMediaHeaders(context, videoUrl)))).build().apply { setMediaItem(MediaItem.fromUri(videoUrl)); repeatMode = Player.REPEAT_MODE_ONE; playWhenReady = false; prepare() }
                }
                DisposableEffect(player) {
                    val listener = object : Player.Listener { override fun onRenderedFirstFrame() { firstFrameRendered = true } }
                    player.addListener(listener)
                    onDispose { player.removeListener(listener) }
                }
                DisposableEffect(player, isCurrent) {
                    player.playWhenReady = isCurrent
                    if (isCurrent) player.play() else player.pause()
                    onDispose { if (!isCurrent) player.pause() }
                }
                DisposableEffect(player, lifecycleOwner, isCurrent) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_PAUSE) player.pause()
                        if (event == Lifecycle.Event.ON_RESUME && isCurrent) player.play()
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }
                DisposableEffect(player) { onDispose { player.release() } }
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    AndroidView(factory = { viewContext -> PlayerView(viewContext).apply { this.player = player; useController = false; resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM } }, update = { it.player = player }, modifier = Modifier.fillMaxSize())
                    val thumbnail = reel.optString("thumbnail_url").takeIf { it.startsWith("https://") }
                    if (!firstFrameRendered && thumbnail != null) AsyncImage(model = ImageRequest.Builder(context).data(ApiClient.resolveReelMediaUrl(context, thumbnail)).headers(okhttp3.Headers.Builder().apply { ApiClient.reelMediaHeaders(context, ApiClient.resolveReelMediaUrl(context, thumbnail)).forEach { (key, value) -> add(key, value) } }.build()).build(), contentDescription = "غلاف الفيديو", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))).padding(14.dp)) {
                        Text(reel.optString("caption"), color = Color.White, style = MaterialTheme.typography.bodyLarge)
                        Text("مشاهدات ${reel.optLong("view_count")}  •  إعجابات ${reel.optLong("like_count")}", color = Color.White, style = MaterialTheme.typography.labelSmall)
                        val linkedProduct=reel.optJSONObject("linked_product")
                        if(linkedProduct!=null){
                            val productPrice=linkedProduct.optJSONObject("price")?:JSONObject()
                            var showProductDetails by remember(reelId){mutableStateOf(false)}
                            val linkedMedia=linkedProduct.optJSONArray("media")?:JSONArray()
                            Card(colors=CardDefaults.cardColors(containerColor=Color(0xEFFFFFFF)),shape=RoundedCornerShape(16.dp),modifier=Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(10.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                                    if(linkedMedia.length()>0){val imageUrl=linkedMedia.optJSONObject(0)?.optString("url").orEmpty();if(imageUrl.startsWith("https://"))AsyncImage(model=imageUrl,contentDescription=linkedProduct.optString("title"),modifier=Modifier.fillMaxWidth().height(92.dp),contentScale=ContentScale.Crop)}
                                    Text("🛍 ${linkedProduct.optString("title")}",fontWeight=FontWeight.Bold,color=Color(0xFF172033),maxLines=1)
                                    Text("${linkedProduct.optString("store_name")}  •  ${productPrice.optLong("amount_minor")} ${productPrice.optString("currency_code")}",style=MaterialTheme.typography.labelSmall,color=Color(0xFF344054))
                                    TextButton(onClick={showProductDetails=!showProductDetails}){Text(if(showProductDetails)"إخفاء المواصفات والصور" else "عرض المواصفات والصور",color=MaterialTheme.colorScheme.primary)}
                                    if(showProductDetails){Text(linkedProduct.optString("description"),color=Color(0xFF344054),style=MaterialTheme.typography.bodySmall);val attrs=linkedProduct.optJSONObject("attributes")?:JSONObject();attrs.keys().forEach{key->Text("$key: ${attrs.opt(key)}",color=Color(0xFF344054),style=MaterialTheme.typography.labelSmall)};Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){(0 until linkedMedia.length()).forEach{idx->val mediaUrl=linkedMedia.optJSONObject(idx)?.optString("url").orEmpty();if(mediaUrl.startsWith("https://"))AsyncImage(model=mediaUrl,contentDescription=linkedProduct.optString("title"),modifier=Modifier.size(86.dp),contentScale=ContentScale.Crop)}}}
                                    Row(horizontalArrangement=Arrangement.spacedBy(2.dp)) {
                                        TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.addToCart(context,linkedProduct.optString("product_id"),productPrice.optString("currency_code"),1)};if(r.ok){uploadMessage="أُضيف المنتج إلى السلة؛ يمكنك إتمام الطلب الآن.";onNavigate(Screen.CART)}else uploadMessage="تعذرت الإضافة إلى السلة: ${r.body}" }}){Text("أضف للسلة واشترِ",color=MaterialTheme.colorScheme.primary)}
                                        TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.startConversation(context,linkedProduct.optString("store_id"),"استفسار عن ${linkedProduct.optString("title")}")};if(r.ok)onNavigate(Screen.CHATS)else uploadMessage="تعذرت مراسلة التاجر: ${r.body}" }}){Text("مراسلة التاجر",color=MaterialTheme.colorScheme.primary)}
                                    }
                                    TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.createPriceAlert(context,linkedProduct.optString("product_id"),productPrice.optString("currency_code"))};uploadMessage=if(r.ok)"سننبهك عند انخفاض السعر." else "تعذر تفعيل تنبيه السعر: ${r.body}" }}){Text("🔔 نبّهني عند انخفاض السعر",color=MaterialTheme.colorScheme.primary)}
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { scope.launch { withContext(Dispatchers.IO) { ApiClient.likeReel(context, reelId, !reel.optBoolean("liked_by_me")) }; onRefresh() } }) { Text(if (reel.optBoolean("liked_by_me")) "♥ أعجبني" else "♡ إعجاب", color = Color.White) }
                            TextButton(onClick = { scope.launch { withContext(Dispatchers.IO) { ApiClient.saveReel(context, reelId, !reel.optBoolean("saved_by_me")) }; onRefresh() } }) { Text(if (reel.optBoolean("saved_by_me")) "★ محفوظ" else "☆ حفظ", color = Color.White) }
                            TextButton(onClick = { scope.launch { val result = withContext(Dispatchers.IO) { ApiClient.followReelCreator(context, reel.optString("owner_user_id"), !reel.optBoolean("following_creator")) }; uploadMessage = if (result.ok) "تم تحديث المتابعة" else "تعذرت المتابعة"; onRefresh() } }) { Text(if (reel.optBoolean("following_creator")) "متابَع" else "متابعة", color = Color.White) }
                        }
                        Row {
                            TextButton(onClick = {
                                scope.launch { val result = withContext(Dispatchers.IO) { ApiClient.reelComments(context, reelId) }; if (result.ok) { comments = JSONArray(result.body); commentsFor = reelId } else uploadMessage = "تعذر تحميل التعليقات" }
                            }) { Text("تعليقات (${reel.optLong("comment_count")})", color = Color.White) }
                            TextButton(onClick = {
                                val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "شاهد هذا الفيديو على GLOBAL SOUQ: $videoUrl")
                                try { context.startActivity(Intent.createChooser(intent, "مشاركة الفيديو")); scope.launch { withContext(Dispatchers.IO) { ApiClient.shareReel(context, reelId) } } } catch (_: Exception) { uploadMessage = "تعذرت المشاركة" }
                            }) { Text("مشاركة", color = Color.White) }
                            TextButton(onClick = { scope.launch { val result = withContext(Dispatchers.IO) { ApiClient.reportReel(context, reelId, "other") }; uploadMessage = if (result.ok) "تم إرسال البلاغ" else "تعذر إرسال البلاغ" } }) { Text("إبلاغ", color = Color.White) }
                        }
                        val storeId = reel.optString("store_id").takeIf { it.isNotBlank() && it != "null" }
                        if (storeId != null) TextButton(onClick = { scope.launch { val result = withContext(Dispatchers.IO) { ApiClient.storeReels(context, storeId) }; if (result.ok) { storeReels = JSONArray(result.body); storeTitle = "فيديوهات المتجر" } else uploadMessage = "تعذر تحميل فيديوهات المتجر" } }) { Text("فيديوهات هذا المتجر", color = Color.White) }
                    }
                }
                LaunchedEffect(isCurrent, reelId) { if (isCurrent) withContext(Dispatchers.IO) { ApiClient.viewReel(context, reelId) } }
            }
        }
    }
    if (commentsFor != null) AlertDialog(onDismissRequest = { commentsFor = null }, title = { Text("التعليقات والردود") }, text = {
        Column {
            LazyColumn(Modifier.heightIn(max = 300.dp)) { items(comments.length()) { index -> val item = comments.optJSONObject(index) ?: JSONObject(); Text("${item.optString("body")}  •  ${item.optString("created_at")}", modifier = Modifier.padding(vertical = 5.dp)); TextButton(onClick = { replyParentId = item.optString("id"); commentDraft = "@${item.optString("user_id")} " }) { Text("رد") } } }
            OutlinedTextField(value = commentDraft, onValueChange = { commentDraft = it }, label = { Text("اكتب تعليقاً أو رداً") })
        }
    }, confirmButton = { TextButton(onClick = { val id = commentsFor ?: return@TextButton; scope.launch { val result = withContext(Dispatchers.IO) { ApiClient.replyReelComment(context, id, replyParentId, commentDraft) }; if (result.ok) { commentDraft = ""; replyParentId = null; val refreshed = withContext(Dispatchers.IO) { ApiClient.reelComments(context, id) }; if (refreshed.ok) comments = JSONArray(refreshed.body) } else uploadMessage = "تعذر نشر التعليق" } }) { Text("نشر") } }, dismissButton = { TextButton(onClick = { commentsFor = null }) { Text("إغلاق") } })
    if (storeReels != null) StoreReelsDialog(storeTitle, storeReels!!, onDismiss = { storeReels = null })
}

@Composable
private fun StoreReelsDialog(title: String, reels: JSONArray, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val pager = rememberPagerState(pageCount = { reels.length().coerceAtLeast(1) })
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxWidth().fillMaxHeight(0.92f), shape = RoundedCornerShape(18.dp), color = Color.Black) {
            Column {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = onDismiss) { Text("إغلاق") }
                }
                if (reels.length() == 0) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Text("لا توجد فيديوهات لهذا المتجر", color = Color.White) }
                else VerticalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth()) { page ->
                    val item = reels.optJSONObject(page) ?: JSONObject()
                    val url = ApiClient.resolveReelMediaUrl(context, item.optString("video_url"))
                    val current = pager.currentPage == page
                    val lifecycleOwner = LocalLifecycleOwner.current
                    val player = remember(item.optString("id"), url) { ExoPlayer.Builder(context).setMediaSourceFactory(DefaultMediaSourceFactory(DefaultHttpDataSource.Factory().setDefaultRequestProperties(ApiClient.reelMediaHeaders(context, url)))).build().apply { setMediaItem(MediaItem.fromUri(url)); repeatMode = Player.REPEAT_MODE_ONE; prepare() } }
                    DisposableEffect(player, current) { if (current) player.play() else player.pause(); onDispose { if (!current) player.pause() } }
                    DisposableEffect(player, lifecycleOwner, current) {
                        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) player.pause() else if (event == Lifecycle.Event.ON_RESUME && current) player.play() }
                        lifecycleOwner.lifecycle.addObserver(observer)
                        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                    }
                    DisposableEffect(player) { onDispose { player.release() } }
                    Box(Modifier.fillMaxSize()) {
                        AndroidView(factory = { PlayerView(it).apply { this.player = player; useController = false; resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM } }, update = { it.player = player }, modifier = Modifier.fillMaxSize())
                        Text(item.optString("caption"), Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Color(0xAA000000)).padding(16.dp), color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun CommerceToolsScreen(language: String, onNavigate: (Screen) -> Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var latitude by remember { mutableStateOf("") }
    var longitude by remember { mutableStateOf("") }
    var radius by remember { mutableStateOf("25") }
    var nearby by remember { mutableStateOf(JSONArray()) }
    var nearbyStores by remember { mutableStateOf(JSONArray()) }
    var nearbyRepairs by remember { mutableStateOf(JSONArray()) }
    var localOffers by remember { mutableStateOf(JSONArray()) }
    var query by remember { mutableStateOf("") }
    var searchCurrency by remember { mutableStateOf("USD") }
    var results by remember { mutableStateOf(JSONArray()) }
    val selected=remember { mutableStateListOf<String>() }
    var compared by remember { mutableStateOf(JSONArray()) }
    var alerts by remember { mutableStateOf(JSONArray()) }
    var storeId by remember { mutableStateOf("") }
    var storeReviews by remember { mutableStateOf(JSONObject()) }
    var deliveredOrders by remember { mutableStateOf(JSONArray()) }
    var orderId by remember { mutableStateOf("") }
    var quality by remember { mutableStateOf("5") }
    var match by remember { mutableStateOf("5") }
    var delivery by remember { mutableStateOf("5") }
    var communication by remember { mutableStateOf("5") }
    var afterSales by remember { mutableStateOf("5") }
    var reviewBody by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun loadAlerts(){scope.launch{val r=withContext(Dispatchers.IO){ApiClient.priceAlerts(context)};if(r.ok)try{alerts=JSONArray(r.body)}catch(_:Exception){}}}
    fun readLastLocation(){
        try {
            val lm=context.getSystemService(android.content.Context.LOCATION_SERVICE) as LocationManager
            val location=if(ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED) lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)?:lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) else lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            if(location!=null){latitude=location.latitude.toString();longitude=location.longitude.toString();status="تم تحديد موقع الجهاز محلياً. لن نخزن إحداثياتك في الملف الشخصي."}else status="لم يتوفر موقع حديث؛ أدخل الإحداثيات يدوياً أو فعّل GPS ثم أعد المحاولة."
        }catch(_:SecurityException){status="لم يتم منح إذن الموقع."}catch(_:Exception){status="تعذر قراءة الموقع من الجهاز."}
    }
    val locationPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){grants->if(grants[Manifest.permission.ACCESS_FINE_LOCATION]==true||grants[Manifest.permission.ACCESS_COARSE_LOCATION]==true)readLastLocation()else status="رفضت إذن الموقع؛ يمكنك إدخال الإحداثيات يدوياً."}
    LaunchedEffect(Unit){
        loadAlerts()
        val ordersResult=withContext(Dispatchers.IO){ApiClient.ordersView(context)}
        if(ordersResult.ok)try{deliveredOrders=JSONArray(ordersResult.body)}catch(_:Exception){}
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(20.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer)) { Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){Text(uiText(language,"اكتشف حولك بخصوصية","Discover nearby, privately","ب نهێنی لە دەوروبەرت بدۆزەرەوە"),fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleLarge);Text(uiText(language,"الموقع يستخدم لطلب البحث فقط ولا يُنشر على ملفك الشخصي.","Your coordinates are used only for this search and are not published on your profile.","شوێنەکەت تەنها بۆ گەڕان بەکاردێت و لە پرۆفایلت بڵاو ناکرێتەوە."),style=MaterialTheme.typography.bodySmall)} }
        Text(uiText(language,"المنتجات القريبة منك","Products near you","بەرهەمەکانی نزیکت"),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedTextField(value=latitude,onValueChange={latitude=it},modifier=Modifier.weight(1f),label={Text("Latitude")},singleLine=true);OutlinedTextField(value=longitude,onValueChange={longitude=it},modifier=Modifier.weight(1f),label={Text("Longitude")},singleLine=true)}
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedTextField(value=radius,onValueChange={radius=it.filter(Char::isDigit).take(3)},modifier=Modifier.weight(1f),label={Text(uiText(language,"النطاق بالكيلومتر","Radius (km)","مەودا بە کیلۆمەتر"))},singleLine=true);TextButton(onClick={locationPermission.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.ACCESS_FINE_LOCATION))}){Text(uiText(language,"تحديد موقعي","Use my location","شوێنی من"))};Button(enabled=!busy&&latitude.toDoubleOrNull()!=null&&longitude.toDoubleOrNull()!=null,onClick={scope.launch{busy=true;val selectedRadius=radius.toIntOrNull()?.coerceIn(1,200)?:25;val r=withContext(Dispatchers.IO){ApiClient.nearbyProducts(context,latitude.toDouble(),longitude.toDouble(),selectedRadius)};val local=withContext(Dispatchers.IO){ApiClient.localDiscovery(context,latitude.toDouble(),longitude.toDouble(),selectedRadius)};busy=false;if(r.ok)try{nearby=JSONArray(r.body);status="تم العثور على ${nearby.length()} منتج قريب."}catch(_:Exception){status="استجابة المنتجات القريبة غير صالحة."}else status="تعذر البحث: ${r.body}";if(local.ok)try{val data=JSONObject(local.body);nearbyStores=data.optJSONArray("stores")?:JSONArray();nearbyRepairs=data.optJSONArray("repair_services")?:JSONArray();localOffers=data.optJSONArray("local_offers")?:JSONArray()}catch(_:Exception){status="تعذر قراءة المتاجر والخدمات والعروض المحلية."}}}){Text(uiText(language,"بحث","Search","گەڕان"))}}
        (0 until nearby.length()).forEach{idx->val item=nearby.optJSONObject(idx)?:JSONObject();Card(Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp)){val nearbyImage=item.optString("media_url");if(nearbyImage.startsWith("https://"))AsyncImage(model=nearbyImage,contentDescription=item.optString("title"),modifier=Modifier.fillMaxWidth().height(130.dp),contentScale=ContentScale.Crop);Text(item.optString("title"),fontWeight=FontWeight.Bold);Text("${item.optString("store_name")} • ${item.optString("distance_km")} km • ${item.optLong("price_minor")} ${item.optString("currency_code")}",style=MaterialTheme.typography.bodySmall);Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){TextButton(onClick={scope.launch{val r=withContext(Dispatchers.IO){ApiClient.addToCart(context,item.optString("product_id"),item.optString("currency_code"),1)};if(r.ok)onNavigate(Screen.CART)else status="تعذرت إضافة المنتج للسلة: ${r.body}"}}){Text("أضف للسلة")};TextButton(onClick={scope.launch{val r=withContext(Dispatchers.IO){ApiClient.createPriceAlert(context,item.optString("product_id"),item.optString("currency_code"))};status=if(r.ok)"تم تفعيل تنبيه انخفاض السعر." else "تعذر تفعيل التنبيه: ${r.body}";loadAlerts()}}){Text("نبّهني عند انخفاض السعر")}}}}}
        if(nearbyStores.length()>0){Text("المتاجر القريبة",fontWeight=FontWeight.Bold);(0 until nearbyStores.length()).forEach{idx->val store=nearbyStores.optJSONObject(idx)?:JSONObject();Card(Modifier.fillMaxWidth()){Row(Modifier.padding(10.dp),verticalAlignment=Alignment.CenterVertically){Icon(Icons.Default.Store,null,tint=MaterialTheme.colorScheme.primary);Spacer(Modifier.width(8.dp));Column(Modifier.weight(1f)){Text(store.optString("name"),fontWeight=FontWeight.SemiBold);Text("${store.optString("store_type")} • ${store.optString("distance_km")} km • ${store.optString("verification_status")}",style=MaterialTheme.typography.bodySmall)};TextButton(onClick={scope.launch{val r=withContext(Dispatchers.IO){ApiClient.startConversation(context,store.optString("store_id"),"استفسار عن متجر قريب")};if(r.ok)onNavigate(Screen.CHATS)else status="تعذرت مراسلة المتجر: ${r.body}"}}){Text("مراسلة")}}}}}
        if(nearbyRepairs.length()>0){Text("خدمات الصيانة القريبة",fontWeight=FontWeight.Bold);(0 until nearbyRepairs.length()).forEach{idx->val repair=nearbyRepairs.optJSONObject(idx)?:JSONObject();Card(Modifier.fillMaxWidth()){Row(Modifier.padding(10.dp),verticalAlignment=Alignment.CenterVertically){Icon(Icons.Default.Build,null,tint=MaterialTheme.colorScheme.secondary);Spacer(Modifier.width(8.dp));Column(Modifier.weight(1f)){Text(repair.optString("name"),fontWeight=FontWeight.SemiBold);Text("${repair.optString("store_type")} • ${repair.optString("distance_km")} km",style=MaterialTheme.typography.bodySmall)};TextButton(onClick={scope.launch{val r=withContext(Dispatchers.IO){ApiClient.startConversation(context,repair.optString("store_id"),"طلب خدمة صيانة")};if(r.ok)onNavigate(Screen.CHATS)else status="تعذرت مراسلة مركز الصيانة: ${r.body}"}}){Text("طلب خدمة")}}}}}
        if(localOffers.length()>0){Text("العروض المحلية",fontWeight=FontWeight.Bold);(0 until localOffers.length()).forEach{idx->val offer=localOffers.optJSONObject(idx)?:JSONObject();Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.tertiaryContainer)){Column(Modifier.padding(12.dp)){Text(offer.optString("title"),fontWeight=FontWeight.Bold);Text("${offer.optString("store_name")} • ${offer.optString("distance_km")} km",style=MaterialTheme.typography.labelSmall);Text(offer.optString("description"),style=MaterialTheme.typography.bodySmall);if(offer.optString("product_title").isNotBlank()&&offer.optString("product_title")!="null")Text("المنتج: ${offer.optString("product_title")}",style=MaterialTheme.typography.bodySmall);TextButton(onClick={scope.launch{val productId=offer.optString("product_id");if(productId.isNotBlank()&&productId!="null"){val p=withContext(Dispatchers.IO){ApiClient.publicProduct(context,productId)};if(p.ok){val product=JSONObject(p.body);val price=product.optJSONObject("price")?:JSONObject();val add=withContext(Dispatchers.IO){ApiClient.addToCart(context,productId,price.optString("currency_code"),1)};if(add.ok)onNavigate(Screen.CART)else status="تعذرت إضافة المنتج من العرض: ${add.body}"}else status="المنتج لم يعد متاحاً."}else{val chat=withContext(Dispatchers.IO){ApiClient.startConversation(context,offer.optString("store_id"),"استفسار عن عرض محلي")};if(chat.ok)onNavigate(Screen.CHATS)else status="تعذرت مراسلة المتجر."}}}){Text(if(offer.optString("product_id").isNotBlank()&&offer.optString("product_id")!="null")"أضف المنتج للسلة" else "استفسر عن العرض")}}}}}

        HorizontalDivider()
        Text(uiText(language,"مقارنة المنتجات","Compare products","بەراوردی بەرهەمەکان"),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
        OutlinedTextField(value=query,onValueChange={query=it},modifier=Modifier.fillMaxWidth(),label={Text(uiText(language,"ابحث عن منتج","Search products","بەدوای بەرهەمدا بگەڕێ"))},singleLine=true)
        OutlinedTextField(value=searchCurrency,onValueChange={searchCurrency=it.filter(Char::isLetter).uppercase().take(3)},modifier=Modifier.fillMaxWidth(),label={Text("عملة البحث (EUR / USD / GBP)")},singleLine=true)
        Button(enabled=query.trim().length>=2&&searchCurrency.length==3,onClick={scope.launch{val r=withContext(Dispatchers.IO){ApiClient.smartSearch(context,query.trim(),locale=language,currency=searchCurrency)};if(r.ok)try{results=JSONObject(r.body).optJSONArray("products")?:JSONArray();status="اختر منتجين أو ثلاثة للمقارنة."}catch(_:Exception){status="نتائج البحث غير صالحة."}else status="تعذر البحث عن المنتجات."}},modifier=Modifier.fillMaxWidth()){Text("بحث")}
        (0 until results.length()).forEach{idx->val item=results.optJSONObject(idx)?:JSONObject();val id=item.optString("product_id");val checked=id in selected;Card(Modifier.fillMaxWidth().clickable{if(checked)selected.remove(id)else if(selected.size<3)selected.add(id)else status="يمكن مقارنة ثلاثة منتجات كحد أقصى."}){Row(Modifier.padding(10.dp),verticalAlignment=Alignment.CenterVertically){Checkbox(checked=checked,onCheckedChange={if(it&&selected.size<3)selected.add(id)else selected.remove(id)});Column(Modifier.weight(1f)){Text(item.optString("title"),fontWeight=FontWeight.SemiBold);Text("${item.optLong("price_minor")} ${item.optString("currency_code")} • ${item.optString("store_name")}",style=MaterialTheme.typography.bodySmall)};TextButton(onClick={scope.launch{val r=withContext(Dispatchers.IO){ApiClient.createPriceAlert(context,id,item.optString("currency_code"))};status=if(r.ok)"تم تفعيل تنبيه السعر." else "تعذر تفعيل التنبيه: ${r.body}";loadAlerts()}}){Text("تنبيه السعر")}}}}
        Button(enabled=selected.size in 2..3,onClick={scope.launch{val r=withContext(Dispatchers.IO){ApiClient.compareProducts(context,selected.toList(),searchCurrency)};if(r.ok)try{compared=JSONArray(r.body);status="تم تحميل المقارنة."}catch(_:Exception){status="تعذر قراءة المقارنة."}else status="تعذر المقارنة: ${r.body}"}},modifier=Modifier.fillMaxWidth()){Text("قارن المنتجات المحددة (${selected.size})")}
        if(compared.length()>0){
            Text("نتيجة المقارنة",fontWeight=FontWeight.Bold)
            val compareItems=(0 until compared.length()).mapNotNull{compared.optJSONObject(it)}
            val cheapest=compareItems.minByOrNull{it.optLong("price_minor",Long.MAX_VALUE)}
            val bestRated=compareItems.maxByOrNull{it.optDouble("average_rating",0.0)}
            Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.tertiaryContainer)){Column(Modifier.padding(12.dp)){Text("مؤشرات سريعة",fontWeight=FontWeight.Bold);Text("الأقل سعراً: ${cheapest?.optString("title").orEmpty()}");Text("الأعلى تقييماً: ${bestRated?.optString("title").orEmpty()}");Text("هذه مؤشرات للمساعدة وليست حكماً نهائياً؛ راجع المواصفات واحتياجك.",style=MaterialTheme.typography.labelSmall)}}
            val attributeKeys=compareItems.flatMap{p->val a=p.optJSONObject("attributes")?:JSONObject();a.keys().asSequence().toList()}.toSet().sorted()
            if(attributeKeys.isNotEmpty()){Text("فروقات المواصفات",fontWeight=FontWeight.SemiBold);attributeKeys.forEach{key->val values=compareItems.map{p->(p.optJSONObject("attributes")?:JSONObject()).optString(key,"—")};val differs=values.distinct().size>1;Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=if(differs)MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant)){Column(Modifier.padding(10.dp)){Text(key,fontWeight=FontWeight.Bold);compareItems.forEachIndexed{idx,p->Text("${p.optString("title")}: ${values[idx]}",style=MaterialTheme.typography.bodySmall)}}}}}
            (0 until compared.length()).forEach{idx->val p=compared.optJSONObject(idx)?:JSONObject();Card(Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp)){val productMedia=p.optJSONArray("media")?:JSONArray();val firstImage=productMedia.optString(0);if(firstImage.startsWith("https://"))AsyncImage(model=firstImage,contentDescription=p.optString("title"),modifier=Modifier.fillMaxWidth().height(130.dp),contentScale=ContentScale.Crop);Text(p.optString("title"),fontWeight=FontWeight.Bold);Text("${p.optLong("price_minor")} ${p.optString("currency_code")} • ${p.optString("store_name")}");Text("${p.optString("description")}",style=MaterialTheme.typography.bodySmall);val attrs=p.optJSONObject("attributes")?:JSONObject();attrs.keys().forEach{key->Text("$key: ${attrs.opt(key)}",style=MaterialTheme.typography.bodySmall)};Text("التقييم ${p.optString("average_rating")} (${p.optInt("review_count")} مراجعة)",style=MaterialTheme.typography.labelSmall)}}}
        }
        HorizontalDivider()
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween,modifier=Modifier.fillMaxWidth()){Text("تنبيهات انخفاض الأسعار",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold);TextButton(onClick={loadAlerts()}){Text("تحديث")}}
        (0 until alerts.length()).forEach{idx->val a=alerts.optJSONObject(idx)?:JSONObject();Card(Modifier.fillMaxWidth()){Row(Modifier.padding(10.dp),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(a.optString("title"),fontWeight=FontWeight.SemiBold);Text("السعر الحالي: ${a.optString("current_price_minor")} ${a.optString("currency_code")}",style=MaterialTheme.typography.bodySmall);Text(if(a.optBoolean("active"))"التنبيه نشط" else "التنبيه متوقف",style=MaterialTheme.typography.labelSmall)};TextButton(onClick={scope.launch{val r=withContext(Dispatchers.IO){ApiClient.removePriceAlert(context,a.optString("product_id"),a.optString("currency_code"))};status=if(r.ok)"تم إيقاف التنبيه." else "تعذر إيقاف التنبيه.";loadAlerts()}}){Text("إيقاف")}}}}
        HorizontalDivider()
        Text("تقييم موثوق للتاجر",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
        OutlinedTextField(value=storeId,onValueChange={storeId=it},modifier=Modifier.fillMaxWidth(),label={Text("معرّف المتجر Store ID")},singleLine=true)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Button(enabled=storeId.isNotBlank(),onClick={scope.launch{val r=withContext(Dispatchers.IO){ApiClient.storeReviews(context,storeId.trim())};if(r.ok)try{storeReviews=JSONObject(r.body)}catch(_:Exception){status="تعذر قراءة التقييمات."}else status="تعذر تحميل التقييمات."}}){Text("عرض التقييمات")};TextButton(onClick={storeReviews=JSONObject()}){Text("مسح")}}
        if(storeReviews.length()>0){val summary=storeReviews.optJSONObject("summary")?:JSONObject();Text("التقييم العام ${summary.optString("overall")} من 5 • ${summary.optInt("review_count")} تقييم • موثّق ${summary.optInt("verified_count")}");listOf("product_quality" to "جودة المنتج","description_match" to "مطابقة الوصف","delivery_speed" to "سرعة التوصيل","communication" to "التعامل","after_sales" to "خدمة ما بعد البيع").forEach{(key,label)->Text("$label: ${summary.optString(key)} / 5",style=MaterialTheme.typography.bodySmall)}}
        Text("إضافة تقييم بعد استلام طلبك",fontWeight=FontWeight.SemiBold)
        Text("طلباتك المستلمة والمؤهلة للتقييم",style=MaterialTheme.typography.labelMedium)
        (0 until deliveredOrders.length()).mapNotNull{deliveredOrders.optJSONObject(it)}.filter{it.optString("status")=="delivered"}.take(8).forEach{order->TextButton(onClick={orderId=order.optString("order_id");storeId=order.optString("store_id")},modifier=Modifier.fillMaxWidth()){Text("طلب ${order.optString("order_number")} • ${order.optString("order_id").take(8)} • اختر للتقييم")}}
        OutlinedTextField(value=orderId,onValueChange={orderId=it},modifier=Modifier.fillMaxWidth(),label={Text("رقم الطلب Order ID")},singleLine=true)
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){OutlinedTextField(value=quality,onValueChange={quality=it.filter(Char::isDigit).take(1)},modifier=Modifier.weight(1f),label={Text("الجودة 1-5")});OutlinedTextField(value=match,onValueChange={match=it.filter(Char::isDigit).take(1)},modifier=Modifier.weight(1f),label={Text("الوصف")});OutlinedTextField(value=delivery,onValueChange={delivery=it.filter(Char::isDigit).take(1)},modifier=Modifier.weight(1f),label={Text("التوصيل")})}
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){OutlinedTextField(value=communication,onValueChange={communication=it.filter(Char::isDigit).take(1)},modifier=Modifier.weight(1f),label={Text("التعامل")});OutlinedTextField(value=afterSales,onValueChange={afterSales=it.filter(Char::isDigit).take(1)},modifier=Modifier.weight(1f),label={Text("ما بعد البيع")})}
        OutlinedTextField(value=reviewBody,onValueChange={reviewBody=it.take(2000)},modifier=Modifier.fillMaxWidth(),label={Text("اكتب تجربتك (اختياري)")},minLines=2)
        Button(enabled=orderId.isNotBlank()&&listOf(quality,match,delivery,communication,afterSales).all{value->value.toIntOrNull()?.let{it in 1..5}==true},onClick={scope.launch{val r=withContext(Dispatchers.IO){ApiClient.submitStoreReview(context,orderId.trim(),quality.toInt(),match.toInt(),delivery.toInt(),communication.toInt(),afterSales.toInt(),reviewBody)};status=if(r.ok)"شكراً! تم إرسال تقييمك الموثق." else "لم يُقبل التقييم؛ تأكد أن الطلب مكتمل ومستلم: ${r.body}";if(r.ok){orderId="";reviewBody=""}}},modifier=Modifier.fillMaxWidth()){Text("إرسال التقييم الموثق")}
        if(status.isNotBlank())Text(status,color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun HomeMarketplace(language: String, isMerchant: Boolean, onNavigate: (Screen) -> Unit) {
    val isEnglish = language == "en"
    val title = when(language) { "en" -> "Discover your next favorite"; "ku" -> "دۆزینەوەی داهاتووت"; else -> "اكتشف كل ما تحتاجه" }
    val subtitle = when(language) { "en" -> "A smarter place to shop, connect and create."; "ku" -> "شوێنێکی زیرەک بۆ کڕین و پەیوەندی."; else -> "سوق ذكي يجمع التسوق والتواصل وصنّاع المحتوى." }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement=Arrangement.spacedBy(15.dp), contentPadding=PaddingValues(bottom=22.dp)) {
        item {
            SouqBrandHero(
                title = title,
                subtitle = subtitle,
                actionLabel = uiText(language, "ابدأ الاستكشاف", "Explore products", "گەڕان دەست پێ بکە"),
                onAction = { onNavigate(Screen.SEARCH) }
            )
        }
        item {
            OutlinedCard(Modifier.fillMaxWidth().clickable { onNavigate(Screen.SEARCH) },shape=RoundedCornerShape(18.dp),colors=CardDefaults.outlinedCardColors(containerColor=MaterialTheme.colorScheme.surface)) {
                Row(Modifier.padding(horizontal=16.dp,vertical=15.dp),verticalAlignment=Alignment.CenterVertically) { Icon(Icons.Default.Search,null,tint=MaterialTheme.colorScheme.primary); Spacer(Modifier.width(12.dp)); Text(uiText(language,"ابحث عن المنتجات أو المتاجر…","Search products or stores…","بگەڕێ بۆ بەرهەم یان فرۆشگا…"),color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.weight(1f)); Icon(Icons.Default.Tune,null,tint=MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        item { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) { Text(uiText(language,"تسوّق حسب القسم","Shop by category","بەپێی بەشەکان بکڕە"),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold); TextButton(onClick={onNavigate(Screen.PRODUCTS)}) { Text(uiText(language,"عرض الكل","View all","هەمووی ببینە")) } } }
        item {
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(11.dp)) {
                PremiumCategoryCard(Modifier.weight(1f),uiText(language,"المتاجر","Stores","فرۆشگا"),uiText(language,"تجار ومتاجر موثوقة","Trusted sellers","فرۆشیاری متمانەپێکراو"),Icons.Default.Store,MaterialTheme.colorScheme.secondaryContainer){onNavigate(Screen.STORES)}
                PremiumCategoryCard(Modifier.weight(1f),uiText(language,"استكشاف","Discover","دۆزینەوە"),uiText(language,"أشخاص ومحتوى رائج","People & trends","کەسایەتی و ناوەڕۆکی باو"),Icons.Default.Explore,MaterialTheme.colorScheme.primaryContainer){onNavigate(Screen.SOCIAL_STUDIO)}
            }
        }
        if(isMerchant) item {
            Card(Modifier.fillMaxWidth().clickable { onNavigate(Screen.REPAIR_PARTS) },shape=RoundedCornerShape(20.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.secondaryContainer)) {
                Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically) { Box(Modifier.size(48.dp).background(MaterialTheme.colorScheme.secondary.copy(alpha=.14f),RoundedCornerShape(15.dp)),contentAlignment=Alignment.Center){Icon(Icons.Default.Build,null,tint=MaterialTheme.colorScheme.secondary,modifier=Modifier.size(27.dp))}; Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)){Text(uiText(language,"قسم الصيانة","Repair center","بەشی چاککردنەوە"),fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleMedium);Text(uiText(language,"قطع غيار وأدوات ومستلزمات الورش","Parts, tools and workshop supplies","پارچە و ئامراز و پێداویستییەکانی کارگە"),style=MaterialTheme.typography.bodySmall)}; Icon(Icons.Default.ChevronRight,null) }
            }
        }
        item {
            Card(Modifier.fillMaxWidth().clickable { onNavigate(Screen.COMMERCE_TOOLS) },shape=RoundedCornerShape(20.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer)) {
                Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically) { Icon(Icons.Default.Explore,null,tint=MaterialTheme.colorScheme.primary,modifier=Modifier.size(30.dp)); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)){Text(uiText(language,"اكتشف المنتجات القريبة وقارن الأسعار","Nearby products & smart comparison","بەرهەمی نزیک و بەراوردی نرخ"),fontWeight=FontWeight.Bold); Text(uiText(language,"قارن حتى 3 منتجات وتابع انخفاض السعر","Compare up to 3 products and track price drops","تا ٣ بەرهەم بەراورد بکە و دابەزینی نرخ بپشکنە"),style=MaterialTheme.typography.bodySmall)}; Icon(Icons.Default.ChevronRight,null) }
            }
        }
        item { Text(uiText(language,"مساحتك الاجتماعية","Your social space","شوێنی کۆمەڵایەتی تۆ"),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold) }
        item {
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                QuickActionCard(Modifier.weight(1f),uiText(language,"الدردشة","Messages","چات"),Icons.Default.Chat,MaterialTheme.colorScheme.primaryContainer){onNavigate(Screen.CHATS)}
                QuickActionCard(Modifier.weight(1f),"Reels",Icons.Default.PlayCircle,MaterialTheme.colorScheme.tertiaryContainer){onNavigate(Screen.REELS)}
                QuickActionCard(Modifier.weight(1f),uiText(language,"المجتمع","Community","کۆمەڵگا"),Icons.Default.Groups,MaterialTheme.colorScheme.secondaryContainer){onNavigate(Screen.SOCIAL)}
            }
        }
        item {
            Card(Modifier.fillMaxWidth().clickable { onNavigate(Screen.SOCIAL_STUDIO) },shape=RoundedCornerShape(20.dp)) {
                Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically) { Icon(Icons.Default.AutoAwesome,null,tint=MaterialTheme.colorScheme.tertiary,modifier=Modifier.size(28.dp)); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)){Text(uiText(language,"مقترحات تناسبك","Picked for you","پێشنیارە تایبەتەکانت"),fontWeight=FontWeight.Bold);Text(uiText(language,"اكتشف صنّاع محتوى ومتاجر وأفكاراً جديدة","Discover creators, stores and fresh ideas","دروستکەری ناوەڕۆک و فرۆشگا و بیرۆکەی نوێ بدۆزەرەوە"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}; Icon(Icons.Default.ArrowForward,null) }
            }
        }
        item { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) { OutlinedButton(onClick={onNavigate(Screen.FOLLOWING)},modifier=Modifier.weight(1f)){Icon(Icons.Default.People,null);Spacer(Modifier.width(5.dp));Text(uiText(language,"المتابَعون","Following","شوێنکەوتووان"))} ; OutlinedButton(onClick={onNavigate(Screen.CART)},modifier=Modifier.weight(1f)){Icon(Icons.Default.ShoppingCart,null);Spacer(Modifier.width(5.dp));Text(uiText(language,"السلة","Cart","سەبەتە"))} } }
    }
}

@Composable
private fun PremiumCategoryCard(modifier: Modifier, title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, onClick: () -> Unit) {
    Card(modifier.heightIn(min=132.dp).clickable(onClick=onClick),shape=RoundedCornerShape(22.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface),elevation=CardDefaults.cardElevation(defaultElevation=2.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(46.dp).background(tint,RoundedCornerShape(15.dp)),contentAlignment=Alignment.Center){Icon(icon,null,tint=MaterialTheme.colorScheme.primary,modifier=Modifier.size(27.dp))}
            Text(title,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
            Text(subtitle,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun QuickActionCard(modifier: Modifier, title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, onClick: () -> Unit) {
    Card(modifier.clickable(onClick=onClick),shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=tint)) {
        Column(Modifier.fillMaxWidth().padding(vertical=14.dp,horizontal=8.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(7.dp)) { Icon(icon,null,modifier=Modifier.size(25.dp),tint=MaterialTheme.colorScheme.primary); Text(title,style=MaterialTheme.typography.labelMedium,fontWeight=FontWeight.SemiBold,maxLines=1) }
    }
}

private fun uiText(language: String, arabic: String, english: String, kurdish: String = arabic): String = when(language) {
    "en" -> english
    "ku" -> kurdish
    else -> arabic
}

@Composable
private fun ProfileStat(label: String, value: String) {
    Column(horizontalAlignment=Alignment.CenterHorizontally) { Text(value,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.ExtraBold); Text(label,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }
}

@Composable
private fun StoreDirectoryScreen(language: String, onNavigate: (Screen) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var stores by remember { mutableStateOf(JSONArray()) }
    var selectedStoreId by remember { mutableStateOf("") }
    var storeProfile by remember { mutableStateOf(JSONObject()) }
    var selectedProduct by remember { mutableStateOf(JSONObject()) }
    var storeReviewData by remember { mutableStateOf(JSONObject()) }
    var status by remember { mutableStateOf("") }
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
        Text("اكتشف المتاجر المعتمدة", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(query, { query = it }, Modifier.weight(1f), label = { Text("ابحث عن متجر أو منتج") })
            TextButton(enabled = !busy && query.trim().length >= 2, onClick = {
                scope.launch {
                    busy = true
                    selectedStoreId = ""
                    storeProfile = JSONObject()
                    selectedProduct = JSONObject()
                    stores = JSONArray()
                    status = "جارٍ البحث عن المتاجر..."
                    try {
                        val result = withContext(Dispatchers.IO) { ApiClient.smartSearch(context, query.trim(), locale = language) }
                        if (result.ok) {
                            try {
                                stores = JSONObject(result.body).optJSONArray("stores") ?: JSONArray()
                                status = "تم العثور على ${stores.length()} متجراً"
                            } catch (_: Exception) {
                                stores = JSONArray()
                                status = "استجابة البحث غير صالحة؛ حاول مرة أخرى."
                            }
                        } else status = "تعذر البحث (${result.code}): ${result.body}"
                    } catch (_: Exception) {
                        status = "تعذر الاتصال بالخادم أثناء البحث عن المتاجر."
                    } finally { busy = false }
                }
            }) { Text("بحث") }
        }
        if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall)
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
                                    status = "تعذر فتح المتجر (${r.code}): ${r.body}"
                                }
                            } catch (_: Exception) {
                                selectedStoreId = ""
                                status = "تعذر الاتصال بالخادم أثناء فتح المتجر."
                            } finally { busy = false }
                        }
                    }
                }) {
                    Column(Modifier.padding(12.dp)) {
                        Text(store.optString("name"), fontWeight = FontWeight.Bold)
                        Text(store.optString("description"), maxLines = 2)
                        Text("${store.optInt("product_count")} منتج • ${store.optString("verification_status")}", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        } else {
            TextButton(onClick = { selectedStoreId = ""; storeProfile = JSONObject(); selectedProduct = JSONObject() }) { Text("← العودة إلى المتاجر") }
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
            if (cover.startsWith("https://")) AsyncImage(model = ApiClient.resolveReelMediaUrl(context, cover), contentDescription = "غلاف المتجر", modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp), contentScale = ContentScale.Crop)
            val logo = storeProfile.optString("logo_url")
            if (logo.startsWith("https://")) AsyncImage(model = ApiClient.resolveReelMediaUrl(context, logo), contentDescription = "شعار المتجر", modifier = Modifier.size(88.dp), contentScale = ContentScale.Crop)
            Text(storeProfile.optString("description"))
            Text("${if (storeProfile.optBoolean("merchant_badge")) "✓ تاجر معتمد" else "متجر"} • ${if (storeProfile.optString("verification_status") == "verified") "موثّق" else "غير موثّق"}")
            val reviewSummary=storeReviewData.optJSONObject("summary")?:JSONObject()
            if(reviewSummary.optInt("review_count")>0) {
                Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.secondaryContainer)) {
                    Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                        Text("⭐ ${reviewSummary.optString("overall")} / 5 • ${reviewSummary.optInt("review_count")} تقييم",fontWeight=FontWeight.Bold)
                        Text("${reviewSummary.optInt("verified_count")} عملية شراء موثقة",style=MaterialTheme.typography.labelSmall)
                        Text("جودة المنتج ${reviewSummary.optString("product_quality")} • مطابقة الوصف ${reviewSummary.optString("description_match")}",style=MaterialTheme.typography.bodySmall)
                        Text("سرعة التوصيل ${reviewSummary.optString("delivery_speed")} • التعامل ${reviewSummary.optString("communication")} • ما بعد البيع ${reviewSummary.optString("after_sales")}",style=MaterialTheme.typography.bodySmall)
                    }
                }
                val recentReviews=storeReviewData.optJSONArray("reviews")?:JSONArray()
                (0 until minOf(recentReviews.length(),3)).forEach { reviewIndex -> val review=recentReviews.optJSONObject(reviewIndex)?:JSONObject(); Text("✓ شراء موثق • الجودة ${review.optInt("product_quality")}/5 • التوصيل ${review.optInt("delivery_speed")}/5",style=MaterialTheme.typography.labelSmall); if(review.optString("body").isNotBlank()&&review.optString("body")!="null") Text(review.optString("body"),style=MaterialTheme.typography.bodySmall) }
            } else Text("لا توجد تقييمات موثقة لهذا المتجر بعد.",style=MaterialTheme.typography.bodySmall)

            Text("${storeProfile.optLong("follower_count")} متابع • ${storeProfile.optInt("product_count")} منتج")
            if (storeProfile.optString("contact_phone").isNotBlank() && storeProfile.optString("contact_phone") != "null") Text("التواصل: ${storeProfile.optString("contact_phone")}")
            if (storeProfile.optString("address").isNotBlank() && storeProfile.optString("address") != "null") Text("العنوان: ${storeProfile.optString("address")}")
            Button(enabled = !busy && selectedStoreId.isNotBlank(), onClick = { scope.launch {
                busy = true
                try {
                    val r = withContext(Dispatchers.IO) { ApiClient.startConversation(context, selectedStoreId, "استفسار عن المتجر") }
                    if (r.ok) onNavigate(Screen.CHATS) else status = "تعذر بدء محادثة مع المتجر (${r.code}): ${r.body}"
                } catch (_: Exception) { status = "تعذر الاتصال بالخادم لبدء المحادثة." }
                finally { busy = false }
            } }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "جارٍ التنفيذ..." else "مراسلة المتجر") }
            Text("أوقات العمل: ${(storeProfile.optJSONObject("opening_hours") ?: JSONObject()).toString()}", style = MaterialTheme.typography.bodySmall)
            val links = storeProfile.optJSONObject("social_links") ?: JSONObject()
            (listOf("instagram", "tiktok", "facebook", "youtube", "website")).forEach { key -> if (links.optString(key).startsWith("https://")) Text("$key: ${links.optString(key)}", style = MaterialTheme.typography.bodySmall) }
            val promotions = storeProfile.optJSONArray("active_promotions") ?: JSONArray()
            if (promotions.length() > 0) {
                Text("العروض الحالية", fontWeight = FontWeight.Bold)
                (0 until promotions.length()).forEach { idx -> val item = promotions.optJSONObject(idx) ?: JSONObject(); Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(10.dp)) { Text(item.optString("title"), fontWeight = FontWeight.SemiBold); Text(item.optString("description")); Text(item.optString("promotion_type"), style = MaterialTheme.typography.labelSmall) } } }
            }
            val coupons = storeProfile.optJSONArray("active_coupons") ?: JSONArray()
            if (coupons.length() > 0) {
                Text("كوبونات الخصم", fontWeight = FontWeight.Bold)
                (0 until coupons.length()).forEach { idx -> val item = coupons.optJSONObject(idx) ?: JSONObject(); Text("${item.optString("code")} — ${item.optString("title")} — ${item.optLong("discount_value")} ${item.optString("discount_type")}") }
            }
            Text("منتجات المتجر", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            val products = storeProfile.optJSONArray("products") ?: JSONArray()
            (0 until products.length()).forEach { idx ->
                val product = products.optJSONObject(idx) ?: JSONObject()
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
                            } else status = "تعذر فتح المنتج (${r.code}): ${r.body}"
                        } catch (_: Exception) { status = "تعذر الاتصال بالخادم أثناء فتح المنتج." }
                        finally { busy = false }
                    }
                }) { Column(Modifier.padding(10.dp)) { Text(product.optString("title"), fontWeight = FontWeight.SemiBold); Text("${product.optLong("price_minor")} ${product.optString("currency_code")} • المتوفر ${product.optLong("quantity_available")}", style = MaterialTheme.typography.bodySmall) } }
            }
            if (selectedProduct.length() > 0) {
                HorizontalDivider()
                Text(selectedProduct.optString("title"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(selectedProduct.optString("description"))
                val media = selectedProduct.optJSONArray("media") ?: JSONArray()
                (0 until media.length()).forEach { idx -> val m = media.optJSONObject(idx) ?: JSONObject(); val url = m.optString("url"); if (m.optString("media_type") == "image" && url.startsWith("https://")) AsyncImage(model = ApiClient.resolveReelMediaUrl(context, m.optString("thumbnail_url").takeIf { it.startsWith("https://") } ?: url), contentDescription = m.optString("alt_text"), modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp), contentScale = ContentScale.Fit) else if (url.startsWith("https://")) ProductVideoPreview(url) }
                val price = selectedProduct.optJSONObject("price") ?: JSONObject()
                Text("السعر: ${price.optLong("amount_minor")} ${price.optString("currency_code")}")
                Button(enabled = !busy && price.optString("currency_code").length == 3, onClick = { scope.launch { busy = true; val r = withContext(Dispatchers.IO) { ApiClient.addToCart(context, selectedProduct.optString("product_id"), price.optString("currency_code"), 1) }; busy = false; if (r.ok) onNavigate(Screen.CART) else status = "تعذر إضافة المنتج للسلة: ${r.body}" } }, modifier = Modifier.fillMaxWidth()) { Text("أضف إلى السلة") }
            }
        }
        if (storeReportOpen) AlertDialog(
            onDismissRequest={storeReportOpen=false},
            title={Text("الإبلاغ عن المتجر")},
            text={Column(Modifier.heightIn(max=420.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("اختر سبب البلاغ. تتم مراجعة البلاغ من فريق GLOBAL SOUQ.")
                val reasons=listOf("fraud" to "احتيال أو محاولة سرقة", "fake_account" to "متجر وهمي أو هوية مزيفة", "counterfeit" to "بيع منتجات مقلدة", "prohibited_goods" to "عرض منتجات ممنوعة", "misleading_info" to "معلومات أو أسعار مضللة", "harassment" to "إساءة أو سلوك غير مهني", "unsafe_content" to "محتوى أو منتجات غير آمنة", "policy_violation" to "مخالفة سياسات المنصة", "other" to "سبب آخر")
                reasons.forEach { (code,label) -> Row(Modifier.fillMaxWidth().clickable { storeReportReason=code },verticalAlignment=Alignment.CenterVertically) { RadioButton(selected=storeReportReason==code,onClick={storeReportReason=code});Text(label) } }
                OutlinedTextField(value=storeReportDescription,onValueChange={storeReportDescription=it.take(1000)},modifier=Modifier.fillMaxWidth(),label={Text("تفاصيل إضافية (اختياري)")},minLines=2)
            }},
            confirmButton={TextButton(enabled=!busy,onClick={scope.launch { busy=true; val r=withContext(Dispatchers.IO){ApiClient.reportTarget(context,"store",selectedStoreId,storeReportReason,storeReportDescription)};busy=false;storeReportOpen=false;status=if(r.ok) "تم إرسال بلاغ المتجر إلى فريق المراجعة." else "تعذر إرسال البلاغ: ${r.body}" }}){Text("إرسال البلاغ")}},
            dismissButton={TextButton(onClick={storeReportOpen=false}){Text("إلغاء")}}
        )
    }
}

@Composable
private fun CartCheckoutScreen(language: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cart by remember { mutableStateOf(JSONObject()) }
    var countries by remember { mutableStateOf(JSONArray()) }
    var countryId by remember { mutableStateOf("") }
    var countryName by remember { mutableStateOf("اختر الدولة") }
    var recipient by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var addressLine by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var couponCode by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var countryExpanded by remember { mutableStateOf(false) }
    fun reloadCart() { scope.launch { val r = withContext(Dispatchers.IO) { ApiClient.cartView(context) }; if (r.ok) try { cart = JSONObject(r.body) } catch (_: Exception) { status = "بيانات السلة غير صالحة" } else status = "تعذر تحميل السلة: ${r.body}" } }
    LaunchedEffect(Unit) {
        reloadCart()
        val p = withContext(Dispatchers.IO) { ApiClient.profile(context) }
        if (p.ok) try { val profile = JSONObject(p.body); recipient = profile.optString("display_name").takeIf { it.isNotBlank() && it != "null" } ?: profile.optString("username"); phone = profile.optString("phone_e164").takeIf { it != "null" } ?: ""; countryId = profile.optString("country_id").takeIf { it != "null" } ?: "" } catch (_: Exception) { }
        val c = withContext(Dispatchers.IO) { ApiClient.countries(context) }
        if (c.ok) try { countries = JSONObject(c.body).optJSONArray("data") ?: JSONArray(); if (countryId.isBlank() && countries.length() > 0) countryId = countries.optJSONObject(0)?.optString("id") ?: ""; val selected = (0 until countries.length()).mapNotNull { countries.optJSONObject(it) }.firstOrNull { it.optString("id") == countryId }; if (selected != null) { val names = selected.optJSONObject("names") ?: JSONObject(); countryName = names.optString(language).takeIf { it.isNotBlank() } ?: names.optString("en") } } catch (_: Exception) { }
    }
    val items = cart.optJSONArray("items") ?: JSONArray()
    val currency = cart.optString("currency_code", "EUR")
    val subtotal = (0 until items.length()).sumOf { items.optJSONObject(it)?.optLong("line_total_minor") ?: 0L }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("سلة التسوق", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        if (items.length() == 0) Text("السلة فارغة. افتح المتاجر وأضف المنتجات التي تريدها.")
        (0 until items.length()).forEach { idx -> val item = items.optJSONObject(idx) ?: JSONObject(); Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(10.dp)) { Text(item.optString("title"), fontWeight = FontWeight.SemiBold); Text("${item.optInt("quantity")} × ${item.optLong("price_minor")} ${item.optString("currency_code")}") } } }
        if (items.length() > 0) {
            Text("المتجر: ${cart.optString("store_name")}", fontWeight = FontWeight.SemiBold)
            Text("المجموع قبل الخصم: $subtotal $currency", fontWeight = FontWeight.Bold)
            Text("السلة تقبل منتجات متجر واحد في كل طلب حالياً.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(enabled = !busy, onClick = { scope.launch { busy = true; val r = withContext(Dispatchers.IO) { ApiClient.clearCart(context) }; busy = false; status = if (r.ok) "تم إفراغ السلة" else "تعذر إفراغ السلة"; if (r.ok) reloadCart() } }) { Text("إفراغ السلة") }
            HorizontalDivider()
            Text("بيانات التوصيل", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            OutlinedTextField(recipient, { recipient = it }, Modifier.fillMaxWidth(), label = { Text("اسم المستلم") })
            OutlinedTextField(phone, { phone = it }, Modifier.fillMaxWidth(), label = { Text("رقم الهاتف الدولي +34...") })
            Box {
                OutlinedButton(onClick = { countryExpanded = true }, modifier = Modifier.fillMaxWidth()) { Text(countryName) }
                DropdownMenu(countryExpanded, onDismissRequest = { countryExpanded = false }) {
                    (0 until countries.length()).forEach { idx -> val country = countries.optJSONObject(idx) ?: JSONObject(); val names = country.optJSONObject("names") ?: JSONObject(); val label = names.optString(language).takeIf { it.isNotBlank() } ?: names.optString("en"); DropdownMenuItem(text = { Text(label) }, onClick = { countryId = country.optString("id"); countryName = label; countryExpanded = false }) }
                }
            }
            OutlinedTextField(addressLine, { addressLine = it }, Modifier.fillMaxWidth(), label = { Text("العنوان بالتفصيل") }, minLines = 2)
            OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text("ملاحظة للمتجر (اختياري)") })
            Text("كوبون الخصم", fontWeight = FontWeight.Bold)
            OutlinedTextField(couponCode, { couponCode = it.uppercase().filter { c -> c in 'A'..'Z' || c in '0'..'9' || c == '_' || c == '-' }.take(40) }, Modifier.fillMaxWidth(), label = { Text("أدخل رمز الكوبون") })
            Text("الشحن غير مفعّل حالياً؛ الطلب سيُنشأ بانتظار تهيئة مزود الدفع والشحن.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(enabled = !busy && recipient.isNotBlank() && phone.matches(Regex("^\\+[1-9][0-9]{6,14}$")) && countryId.isNotBlank() && addressLine.isNotBlank(), onClick = {
                scope.launch {
                    busy = true
                    val address = JSONObject().put("recipient_name", recipient.trim()).put("phone_e164", phone.trim()).put("country_id", countryId).put("address_line1", addressLine.trim())
                    val result = withContext(Dispatchers.IO) { ApiClient.checkout(context, address, note, couponCode) }
                    busy = false
                    if (result.ok) { val orderId = try { JSONObject(result.body).optString("id") } catch (_: Exception) { "" }; status = "تم إنشاء الطلب $orderId. حالته بانتظار الدفع، والدفع الإلكتروني لم يُفعّل بعد."; couponCode = ""; reloadCart() }
                    else status = "لم يكتمل الطلب: ${result.body}"
                }
            }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "جارٍ إنشاء الطلب..." else "تأكيد الطلب وتطبيق الكوبون") }
        }
        if (status.isNotBlank()) Text(status, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun ProductVideoPreview(url: String) {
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

private suspend fun runMerchantRequest(block: () -> ApiClient.ApiResult): ApiClient.ApiResult = withContext(Dispatchers.IO) {
    try { block() }
    catch (cancelled: CancellationException) { throw cancelled }
    catch (error: Exception) { ApiClient.ApiResult(false, 0, error.message ?: "تعذر تنفيذ طلب التاجر") }
}

private enum class MerchantStudioSection(val title: String) { OVERVIEW("نظرة عامة"), PROFILE("الملف التجاري"), CATALOG("المنتجات والمخزون"), MARKETING("التسويق والعملاء"), OPERATIONS("العمليات") }

private fun MerchantStudioScreen(language: String) {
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
        } else status = "تعذر تحميل المتاجر: ${result.body}"
    }
    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && storeId.isNotBlank()) scope.launch { busy = true; val r = runMerchantRequest { ApiClient.uploadStoreProfileImage(context, storeId, uri, false) }; busy = false; status = if (r.ok) "تم تحديث شعار المتجر" else "فشل رفع الشعار: ${r.body}"; if (r.ok) refreshStore(storeId) }
    }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && storeId.isNotBlank()) scope.launch { busy = true; val r = runMerchantRequest { ApiClient.uploadStoreProfileImage(context, storeId, uri, true) }; busy = false; status = if (r.ok) "تم تحديث غلاف المتجر" else "فشل رفع الغلاف: ${r.body}"; if (r.ok) refreshStore(storeId) }
    }
    val productMediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && selectedProductId.isNotBlank()) scope.launch {
            val mime = context.contentResolver.getType(uri).orEmpty()
            if (mime.isNotBlank() && !mime.startsWith("image/") && !mime.startsWith("video/")) { status = "اختر صورة أو فيديو فقط."; return@launch }
            busy = true
            val r = runMerchantRequest { ApiClient.uploadProductMedia(context, selectedProductId, uri) }
            busy = false
            status = if (r.ok) "تمت إضافة وسائط المنتج" else "فشل رفع وسائط المنتج: ${r.body}"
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
                        status = if (r.ok) if (isFeatured) "تم إلغاء تمييز المنتج" else "تم تثبيت المنتج في واجهة المتجر" else "تعذر تحديث التمييز: ${r.body}"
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
                        status = if (r.ok) "تمت إزالة المنتج من الواجهة المميزة" else "تعذر إلغاء التمييز: ${r.body}"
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
                    status = "فشل حفظ الاسم والوصف والعنوان والموقع: ${basics.body}"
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
                else status = "تم حفظ البيانات الأساسية، لكن تعذر حفظ الهاتف والتصنيفات والروابط وأوقات العمل: ${profileResult.body}"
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
                                    status = if (result.ok) if (next == "active") "تمت إعادة تفعيل المنتج" else "تم إيقاف المنتج مؤقتاً" else "تعذر تغيير حالة المنتج: ${result.body}"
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
                        } else status = "تعذر تحميل المزيد من المنتجات: ${next.body}"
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
                    } else status = "فشل إنشاء المنتج. تحقق من عدم تكرار SKU وصحة القسم والسعر: ${result.body}"
                } else {
                    val details = runMerchantRequest { ApiClient.updateMerchantProduct(context, selectedProductId, productTitle, productDescription, selectedCategoryId.takeIf { it.isNotBlank() }, selectedProductAttributes, newProductStatus) }
                    if (!details.ok) {
                        busy = false
                        status = "تعذر حفظ تفاصيل المنتج: ${details.body}"
                        return@launch
                    }
                    val priceResult = if (merchantPermissions.optBoolean("can_manage_prices") && minor != null) runMerchantRequest { ApiClient.updateMerchantProductPrice(context, selectedProductId, minor, currency) } else ApiClient.ApiResult(true, 200, "price update not requested")
                    busy = false
                    status = if (priceResult.ok) "تم حفظ تفاصيل المنتج${if (merchantPermissions.optBoolean("can_manage_prices")) " والسعر" else ""}." else "تم حفظ تفاصيل المنتج، لكن تعذر تحديث السعر: ${priceResult.body}"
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
                    } else "تعذر تأكيد تحديث المخزون. أعد المحاولة بنفس العملية دون تغيير الكمية: ${result.body}"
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
                    status = if (result.ok) "تمت أرشفة المنتج." else "تعذرت أرشفة المنتج: ${result.body}"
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
        OutlinedTextField(couponStartDate, { couponStartDate = it }, Modifier.fillMaxWidth(), label = { Text("بداية الصلاحية (YYYY-MM-DD)") })
        OutlinedTextField(couponEndDate, { couponEndDate = it }, Modifier.fillMaxWidth(), label = { Text("نهاية الصلاحية (YYYY-MM-DD)") })
        val couponDatesValid = runCatching { java.time.LocalDate.parse(couponStartDate).isBefore(java.time.LocalDate.parse(couponEndDate)) }.getOrDefault(false)
        Button(enabled = !busy && couponCode.length >= 3 && couponTitle.trim().length >= 2 && (couponType != "fixed" || currency.matches(Regex("[A-Z]{3}"))) && (couponValue.toLongOrNull() ?: 0L) > 0 && (couponType != "percent" || (couponValue.toLongOrNull() ?: 0L) <= 90L) && (couponUsageLimit.isBlank() || (couponUsageLimit.toLongOrNull() ?: 0L) > 0) && couponDatesValid, onClick = {
            scope.launch {
                busy = true
                val startDate = java.time.LocalDate.parse(couponStartDate).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toString()
                val endDate = java.time.LocalDate.parse(couponEndDate).plusDays(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toString()
                val r = runMerchantRequest { ApiClient.createMerchantCoupon(context, storeId, couponCode, couponTitle.trim(), couponType, couponValue.toLong(), currency, startDate, endDate, couponUsageLimit.toLongOrNull()) }
                busy = false; status = if (r.ok) "تم إنشاء الكوبون" else "فشل إنشاء الكوبون: ${r.body}"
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
        OutlinedTextField(promotionStartDate, { promotionStartDate = it }, Modifier.fillMaxWidth(), label = { Text("بداية العرض (YYYY-MM-DD)") })
        OutlinedTextField(promotionEndDate, { promotionEndDate = it }, Modifier.fillMaxWidth(), label = { Text("نهاية العرض (YYYY-MM-DD)") })
        val promotionDatesValid = runCatching { java.time.LocalDate.parse(promotionStartDate).isBefore(java.time.LocalDate.parse(promotionEndDate)) }.getOrDefault(false)
        Button(enabled = !busy && promotionTitle.trim().length >= 2 && promotionDescription.length <= 1000 && promotionDatesValid, onClick = {
            scope.launch {
                busy = true
                val startDate = java.time.LocalDate.parse(promotionStartDate).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toString()
                val endDate = java.time.LocalDate.parse(promotionEndDate).plusDays(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toString()
                val r = runMerchantRequest { ApiClient.createMerchantPromotion(context, storeId, promotionTitle.trim(), promotionDescription.trim(), promotionType, startDate, endDate) }
                busy = false; status = if (r.ok) "تم نشر العرض" else "فشل إنشاء العرض: ${r.body}"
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
        Button(enabled = !busy && quickTitle.trim().length >= 2 && quickTitle.length <= 80 && quickBody.isNotBlank() && quickBody.length <= 1200, onClick = { scope.launch { busy = true; val r = runMerchantRequest { ApiClient.saveMerchantQuickReply(context, storeId, quickTitle.trim(), quickBody.trim()) }; busy = false; status = if (r.ok) "تم حفظ الرد السريع أو تحديثه" else "تعذر حفظ الرد: ${r.body}"; if (r.ok) { quickTitle = ""; quickBody = ""; val q = runMerchantRequest { ApiClient.merchantQuickReplies(context, storeId) }; if (q.ok) quickReplies = JSONArray(q.body) } } }, modifier = Modifier.fillMaxWidth()) { Text("حفظ الرد السريع") }
        (0 until quickReplies.length()).forEach { idx -> val q = quickReplies.optJSONObject(idx) ?: JSONObject(); Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(10.dp)) { Text(q.optString("title"), fontWeight = FontWeight.SemiBold); Text(q.optString("body")); TextButton(onClick = { quickTitle = q.optString("title"); quickBody = q.optString("body") }) { Text("استرجاع للتعديل والنسخ") } } } }
        } // replies
        if (activeMarketingTab == "customers") {
        SouqSectionHeader("تصنيف العملاء", "نظّم علاقاتك بالعملاء باستخدام وسوم وملاحظات داخلية.")
        OutlinedTextField(customerId, { customerId = it }, Modifier.fillMaxWidth(), label = { Text("معرّف العميل") })
        OutlinedTextField(customerTag, { customerTag = it.lowercase().filter { c -> c in 'a'..'z' || c in '0'..'9' || c == '_' || c == '-' }.take(40) }, Modifier.fillMaxWidth(), label = { Text("التصنيف (مثلاً vip)") })
        OutlinedTextField(customerTagNote, { customerTagNote = it.take(500) }, Modifier.fillMaxWidth(), label = { Text("ملاحظة عن العميل (اختياري)") })
        Button(enabled = !busy && customerId.isNotBlank() && customerTag.length >= 2, onClick = { scope.launch { busy = true; val r = runMerchantRequest { ApiClient.tagMerchantCustomer(context, storeId, customerId.trim(), customerTag, customerTagNote.trim()) }; busy = false; status = if (r.ok) "تم تصنيف العميل" else "تعذر تصنيف العميل: ${r.body}"; if (r.ok) refreshStore(storeId) } }, modifier = Modifier.fillMaxWidth()) { Text("حفظ تصنيف العميل") }
        (0 until customerTags.length()).forEach { idx -> val tag = customerTags.optJSONObject(idx) ?: JSONObject(); Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(10.dp)) { Text("@${tag.optString("username")} — ${tag.optString("tag")}", fontWeight = FontWeight.SemiBold); if (tag.optString("note").isNotBlank() && tag.optString("note") != "null") Text(tag.optString("note")); TextButton(onClick = { scope.launch { val r = runMerchantRequest { ApiClient.tagMerchantCustomer(context, storeId, tag.optString("customer_user_id"), tag.optString("tag"), tag.optString("note"), true) }; status = if (r.ok) "تم حذف التصنيف" else "تعذر حذف التصنيف"; if (r.ok) refreshStore(storeId) } }) { Text("إزالة التصنيف") } } } }
        } // customers
        } // MARKETING
        if (status.isNotBlank()) Text(status, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun MerchantMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(
            Modifier.fillMaxWidth().defaultMinSize(minHeight = 82.dp).padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}

@Composable
private fun FollowingFeedScreen(language: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var feedItems by remember { mutableStateOf(JSONArray()) }
    var status by remember { mutableStateOf("جارٍ تحميل منشورات الحسابات التي تتابعها…") }
    var loading by remember { mutableStateOf(false) }
    fun refresh() { scope.launch { loading=true; val r=withContext(Dispatchers.IO){ApiClient.followingFeed(context)}; loading=false; if(r.ok) { try { feedItems=JSONArray(r.body); status=if(feedItems.length()==0) "لا توجد منشورات بعد. ابدأ بمتابعة المستخدمين والتجار." else "أحدث منشورات وReels للحسابات التي تتابعها." } catch (_:Exception) { status="استجابة الخلاصة غير صالحة." } } else status="تعذر تحميل الخلاصة (${r.status})." } }
    LaunchedEffect(Unit) { refresh() }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().pointerInput(loading) {
            var pulled = 0f
            detectVerticalDragGestures(
                onVerticalDrag = { _, delta -> if (delta > 0) pulled += delta },
                onDragEnd = { if (pulled > 64f && !loading) refresh(); pulled = 0f },
                onDragCancel = { pulled = 0f }
            )
        },horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
            Column {
                Text(uiText(language,"منشورات المتابَعين","Following feed","بابەتەکانی شوێنکەوتووان"),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                Text(uiText(language,"اسحب للأسفل لتحديث الجديد","Pull down to refresh","بۆ نوێکردنەوە بۆ خوارەوە ڕابکێشە"),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(enabled=!loading,onClick={refresh()}) { if(loading) CircularProgressIndicator(Modifier.size(20.dp),strokeWidth=2.dp) else Icon(Icons.Default.Refresh,contentDescription=uiText(language,"تحديث الخلاصة","Refresh feed","نوێکردنەوەی خۆراک")) }
        }
        Text(status,style=MaterialTheme.typography.bodySmall)
        LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            items(feedItems.length()) { index ->
                val entry=feedItems.optJSONObject(index) ?: JSONObject()
                Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp)) {
                    Text(entry.optString("display_name").ifBlank { entry.optString("username") }.ifBlank { "حساب" },fontWeight=FontWeight.Bold)
                    Text("@${entry.optString("username")} · ${if(entry.optString("content_type")=="reel") "Reel" else "منشور"}",style=MaterialTheme.typography.labelSmall)
                    if(entry.optString("content_type")=="reel") {
                        val videoUrl=ApiClient.resolveReelMediaUrl(context,entry.optString("video_url"))
                        if (videoUrl.startsWith("https://")) {
                            val player=remember(videoUrl) { ExoPlayer.Builder(context).setMediaSourceFactory(DefaultMediaSourceFactory(DefaultHttpDataSource.Factory().setDefaultRequestProperties(ApiClient.reelMediaHeaders(context,videoUrl)))).build().apply { setMediaItem(MediaItem.fromUri(videoUrl)); playWhenReady=false; prepare() } }
                            DisposableEffect(player) { onDispose { player.release() } }
                            AndroidView(factory={ viewContext -> PlayerView(viewContext).apply { this.player=player; useController=true; resizeMode=AspectRatioFrameLayout.RESIZE_MODE_FIT } },update={it.player=player},modifier=Modifier.fillMaxWidth().height(280.dp))
                        } else Text("الفيديو غير متاح حالياً.")
                        Text(entry.optString("caption").ifBlank { "فيديو جديد" })
                    } else {
                        Text(entry.optString("body"))
                        val postMedia=entry.optJSONArray("media") ?: JSONArray()
                        (0 until postMedia.length()).forEach { mediaIndex ->
                            val mediaId=postMedia.optString(mediaIndex)
                            if(mediaId.isNotBlank()) SocialMediaImage(mediaId)
                        }
                    }
                    if(entry.optString("store_id").isNotBlank() && entry.optString("store_id")!="null") Text("محتوى مرتبط بمتجر تاجر",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
                    Text("${entry.optInt("like_count")} إعجاب · ${entry.optInt("comment_count")} تعليق",style=MaterialTheme.typography.labelSmall)
                } }
            }
        }
    }
}

@Composable
private fun SocialMediaImage(mediaId: String) {
    val context = LocalContext.current
    var imageUrl by remember(mediaId) { mutableStateOf("") }
    LaunchedEffect(mediaId) {
        val result = withContext(Dispatchers.IO) { ApiClient.signMedia(context, mediaId, false) }
        if (result.ok) try { imageUrl = ApiClient.baseUrl(context) + JSONObject(result.body).optString("download_url") } catch (_: Exception) { imageUrl = "" }
    }
    if (imageUrl.startsWith("http")) AsyncImage(model=imageUrl,contentDescription="وسائط اجتماعية",modifier=Modifier.fillMaxWidth().heightIn(max=320.dp),contentScale=ContentScale.Crop)
}

@Composable
private fun SocialPlatformStudioScreen(language: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf("for_you") }
    var discover by remember { mutableStateOf(JSONArray()) }
    var interests by remember { mutableStateOf(JSONArray()) }
    var dailyChallenges by remember { mutableStateOf(JSONObject()) }
    var creatorUserId by remember { mutableStateOf("") }
    var creatorName by remember { mutableStateOf("") }
    var creatorCategory by remember { mutableStateOf("") }
    var creatorBio by remember { mutableStateOf("") }
    var creatorWebsite by remember { mutableStateOf("") }
    var creatorEmail by remember { mutableStateOf("") }
    var creatorProfile by remember { mutableStateOf(JSONObject()) }
    var remixId by remember { mutableStateOf("") }
    var remixAllowed by remember { mutableStateOf(false) }
    var remixDurationText by remember { mutableStateOf("30000") }
    var remixCaption by remember { mutableStateOf("") }
    var postId by remember { mutableStateOf("") }
    var collaboratorId by remember { mutableStateOf("") }
    var collaborations by remember { mutableStateOf(JSONArray()) }
    var collectionName by remember { mutableStateOf("") }
    var collections by remember { mutableStateOf(JSONArray()) }
    var selectedCollectionId by remember { mutableStateOf("") }
    var collectionPostId by remember { mutableStateOf("") }
    var collectionReelId by remember { mutableStateOf("") }
    var collectionFeed by remember { mutableStateOf(JSONArray()) }
    var eventTitle by remember { mutableStateOf("") }
    var eventDescription by remember { mutableStateOf("") }
    var eventLocation by remember { mutableStateOf("") }
    var eventStart by remember { mutableStateOf("") }
    var eventEnd by remember { mutableStateOf("") }
    var events by remember { mutableStateOf(JSONArray()) }
    var channelName by remember { mutableStateOf("") }
    var channelDescription by remember { mutableStateOf("") }
    var channelPostingMode by remember { mutableStateOf("admins") }
    var channels by remember { mutableStateOf(JSONArray()) }
    var selectedChannelId by remember { mutableStateOf("") }
    var channelPostDraft by remember { mutableStateOf("") }
    var channelFeed by remember { mutableStateOf(JSONArray()) }
    var broadcastChannels by remember { mutableStateOf(JSONArray()) }
    var liveTitle by remember { mutableStateOf("") }
    var lives by remember { mutableStateOf(JSONArray()) }
    var selectedLiveId by remember { mutableStateOf("") }
    var liveComment by remember { mutableStateOf("") }
    var liveComments by remember { mutableStateOf(JSONArray()) }
    var memories by remember { mutableStateOf(JSONArray()) }
    var status by remember { mutableStateOf("اكتشف المحتوى والأدوات الاجتماعية المتقدمة.") }
    var busy by remember { mutableStateOf(false) }
    var liveWebSocket by remember { mutableStateOf<WebSocket?>(null) }

    fun load(modeValue: String = mode) { scope.launch { busy = true; val r = withContext(Dispatchers.IO) { ApiClient.socialDiscover(context, modeValue) }; busy = false; if (r.ok) try { discover = JSONArray(r.body); status = when(modeValue) { "for_you" -> "محتوى مقترح حسب تفاعلاتك."; "trending" -> "المحتوى الأكثر تفاعلاً خلال آخر 24 ساعة."; else -> "محتوى عام لا يخالف إعدادات الخصوصية." } } catch (_: Exception) { status = "استجابة الاستكشاف غير صالحة." } else status = "تعذر تحميل الاستكشاف: ${r.body}" } }
    fun refreshCollections() { scope.launch { val r=withContext(Dispatchers.IO){ApiClient.savedCollections(context)}; if(r.ok) collections=JSONArray(r.body) else status="تعذر تحميل المجموعات المحفوظة." } }
    fun refreshEvents() { scope.launch { val r=withContext(Dispatchers.IO){ApiClient.socialEvents(context)}; if(r.ok) events=JSONArray(r.body) else status="تعذر تحميل الفعاليات." } }
    fun refreshChannels() { scope.launch { val r=withContext(Dispatchers.IO){ApiClient.communityChannels(context)}; if(r.ok) channels=JSONArray(r.body) else status="تعذر تحميل قنوات المجتمع."; val b=withContext(Dispatchers.IO){ApiClient.creatorChannels(context)}; if(b.ok) broadcastChannels=JSONArray(b.body) } }
    fun refreshLives() { scope.launch { val r=withContext(Dispatchers.IO){ApiClient.socialLives(context)}; if(r.ok) lives=JSONArray(r.body) else status="تعذر تحميل البثوث." } }
    fun refreshMemories() { scope.launch { val r=withContext(Dispatchers.IO){ApiClient.socialMemories(context)}; if(r.ok) memories=JSONArray(r.body) else status="تعذر تحميل الذكريات." } }
    fun refreshInterests() { scope.launch { val r=withContext(Dispatchers.IO){ApiClient.socialInterests(context)}; if(r.ok) interests=JSONArray(r.body) else status="تعذر تحميل اهتماماتك." } }
    fun refreshChallenges() { scope.launch { val r=withContext(Dispatchers.IO){ApiClient.socialDailyChallenges(context)}; if(r.ok) dailyChallenges=JSONObject(r.body) else status="تعذر تحميل تحديات اليوم." } }
    val remixVideoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch { val duration=remixDurationText.toIntOrNull(); if(duration==null || duration !in 1000..180000) { status="مدة الفيديو يجب أن تكون بين 1000 و180000 مللي ثانية." } else { busy=true; val r=withContext(Dispatchers.IO){ApiClient.uploadAndCreateReelRemix(context,uri,remixId.trim(),remixCaption,duration)}; busy=false; status=if(r.ok)"تم نشر Remix وربطه بالفيديو الأصلي." else "تعذر إنشاء Remix: ${r.body}" } }
    }
    LaunchedEffect(Unit) { load("for_you"); refreshInterests(); refreshChallenges(); refreshCollections(); refreshEvents(); refreshChannels(); refreshLives(); refreshMemories() }
    LaunchedEffect(selectedLiveId) { if(selectedLiveId.isNotBlank()) { while(true) { kotlinx.coroutines.delay(8000); val c=withContext(Dispatchers.IO){ApiClient.socialLiveComments(context,selectedLiveId)}; if(c.ok) liveComments=JSONArray(c.body) } } }
    DisposableEffect(selectedLiveId) {
        if (selectedLiveId.isNotBlank()) {
            liveWebSocket = ApiClient.connectLive(context, selectedLiveId, object : WebSocketListener() {
                override fun onMessage(webSocket: WebSocket, text: String) {
                    try { val event=JSONObject(text); if(event.optString("type")=="live.comment") scope.launch { val c=withContext(Dispatchers.IO){ApiClient.socialLiveComments(context,selectedLiveId)}; if(c.ok) liveComments=JSONArray(c.body) } } catch (_:Exception) { }
                }
            })
        }
        onDispose { liveWebSocket?.close(1000,"Live view closed"); liveWebSocket=null }
    }

    LazyColumn(Modifier.fillMaxSize().padding(14.dp), verticalArrangement=Arrangement.spacedBy(10.dp)) {
        item { Text(uiText(language,"اكتشاف GLOBAL SOUQ","GLOBAL SOUQ Discovery","دۆزینەوەی GLOBAL SOUQ"), style=MaterialTheme.typography.headlineSmall, fontWeight=FontWeight.Bold); Text("For You · Explore · Trending", style=MaterialTheme.typography.bodySmall) }
        item { Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(22.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer)) { Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) { Text(uiText(language,"خلاصتك الذكية","Your intelligent feed","خۆراکی زیرەکت"),fontWeight=FontWeight.Bold); Icon(Icons.Default.AutoAwesome,null) }; Text(uiText(language,"نتعلم من مشاهداتك وإعجاباتك وبحثك والمنتجات التي تتصفحها والحسابات التي تتابعها. يمكنك تعديل اهتماماتك بأي وقت.","We learn from views, likes, searches, product browsing and accounts you follow. You can adjust interests anytime.","لە بینین و حەزکردن و گەڕان و بەرهەم و هەژمارە شوێنکەوتووەکانت فێر دەبین. هەر کاتێک دەتوانیت ئارەزووەکانت بگۆڕیت."),style=MaterialTheme.typography.bodySmall) } } }
        item { Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) { listOf("for_you" to "For You", "explore" to "Explore", "trending" to "Trending").forEach { (key,label) -> FilterChip(selected=mode==key,onClick={mode=key;load(key)},label={Text(label)}) } } }
        item { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) { Text(uiText(language,"اهتماماتك","Your interests","ئارەزووەکانت"),fontWeight=FontWeight.Bold); TextButton(onClick={refreshInterests()}) { Text(uiText(language,"تحديث","Refresh","نوێکردنەوە")) } } }
        item { Column(verticalArrangement=Arrangement.spacedBy(7.dp)) { val labels=mapOf("phones" to Triple("الهواتف","Phones","مۆبایل"),"laptops" to Triple("اللابتوبات","Laptops","لەپتۆپ"),"gaming" to Triple("الألعاب","Gaming","یاری"),"cars" to Triple("السيارات","Cars","ئۆتۆمبێل"),"fashion" to Triple("الموضة","Fashion","مۆد"),"home" to Triple("المنزل","Home","ماڵ"),"beauty" to Triple("الجمال","Beauty","جوانی"),"sports" to Triple("الرياضة","Sports","وەرزش"),"technology" to Triple("التقنية","Technology","تەکنەلۆژیا"),"education" to Triple("التعليم","Education","خوێندن"),"food" to Triple("الطعام","Food","خواردن"),"travel" to Triple("السفر","Travel","گەشت"),"services" to Triple("الخدمات","Services","خزمەتگوزاری"),"repair" to Triple("الصيانة","Repair","چاککردنەوە")); (0 until interests.length() step 3).forEach { start -> Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) { for (idx in start until minOf(start+3,interests.length())) { val obj=interests.optJSONObject(idx) ?: JSONObject(); val code=obj.optString("category"); val selected=obj.optBoolean("selected"); val label=labels[code] ?: Triple(code,code,code); FilterChip(selected=selected,onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.setSocialInterest(context,code,!selected)}; if(r.ok){refreshInterests();load("for_you")} else status="تعذر تحديث الاهتمام." }},label={Text("${if(language=="en")label.second else if(language=="ku"||language=="ku-Latn")label.third else label.first} · ${obj.optDouble("score").toInt()}")}) } } } } }
        item { Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(20.dp)) { Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) { Text(uiText(language,"تحديات اليوم","Daily challenges","ئەرکەکانی ئەمڕۆ"),fontWeight=FontWeight.Bold); Text("⭐ ${dailyChallenges.optLong("total_points")} pts") }; Text(uiText(language,"أنجز نشاطات بسيطة واكسب نقاطاً وشارات. التقدم محسوب من نشاطك الفعلي.","Complete small activities to earn points and badges. Progress is based on real activity.","چالاکییە سادەکان تەواو بکە و خاڵ و نیشانە بەدەستبهێنە."),style=MaterialTheme.typography.bodySmall); val challengeItems=dailyChallenges.optJSONArray("challenges") ?: JSONArray(); (0 until challengeItems.length()).forEach { ci -> val ch=challengeItems.optJSONObject(ci) ?: JSONObject(); val title=when(language){"en"->ch.optString("title_en");"ku","ku-Latn"->ch.optString("title_ku");else->ch.optString("title_ar")}; val progress=ch.optInt("progress"); val target=ch.optInt("target",1).coerceAtLeast(1); Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Text(title,fontWeight=FontWeight.Medium); Text("$progress/$target · +${ch.optInt("reward_points")}⭐",style=MaterialTheme.typography.labelSmall) }; LinearProgressIndicator(progress={progress.toFloat()/target.toFloat()},modifier=Modifier.fillMaxWidth()); }; TextButton(onClick={refreshChallenges()}) { Text(uiText(language,"تحديث التحديات","Refresh challenges","نوێکردنەوەی ئەرکەکان")) }; val earnedBadges=dailyChallenges.optJSONArray("badges") ?: JSONArray(); if(earnedBadges.length()>0){ Text(uiText(language,"الشارات المكتسبة","Earned badges","نیشانە بەدەستهاتووەکان"),fontWeight=FontWeight.Bold); Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){ (0 until earnedBadges.length()).forEach { bi -> val badge=earnedBadges.optJSONObject(bi) ?: JSONObject(); val badgeTitle=when(language){"en"->badge.optString("title_en");"ku","ku-Latn"->badge.optString("title_ku");else->badge.optString("title_ar")}; AssistChip(onClick={},label={Text("🏅 $badgeTitle")}) } } } } } }
        item { OutlinedButton(onClick={ { load() } }, enabled=!busy, modifier=Modifier.fillMaxWidth()) { Text("تحديث المحتوى") } }
        items(discover.length()) { i ->
            val item=discover.optJSONObject(i) ?: JSONObject()
            if(item.optString("content_type")=="product") {
                Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(20.dp)) { Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween,modifier=Modifier.fillMaxWidth()) { Text(uiText(language,"اقتراح يناسب اهتماماتك","Picked for your interests","پێشنیارێک بۆ ئارەزووەکانت"),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary); Icon(Icons.Default.LocalMall,null) }
                    val productImage=item.optString("image_url")
                    if(productImage.startsWith("https://")) AsyncImage(model=productImage,contentDescription=item.optString("title"),modifier=Modifier.fillMaxWidth().height(176.dp),contentScale=ContentScale.Crop)
                    Text(item.optString("title"),fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleMedium)
                    Text(item.optString("store_name"),style=MaterialTheme.typography.bodySmall)
                    Text(item.optString("body"),style=MaterialTheme.typography.bodySmall,maxLines=3)
                    Text("${item.optString("price_amount",item.optString("price_minor"))} ${item.optString("currency")}",fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(modifier=Modifier.weight(1f),onClick={scope.launch { val viewed=withContext(Dispatchers.IO){ApiClient.recordProductView(context,item.optString("product_id"))}; val detail=withContext(Dispatchers.IO){ApiClient.publicProduct(context,item.optString("product_id"))}; status=if(viewed.ok&&detail.ok)uiText(language,"تم فتح المنتج وتسجيل اهتمامك به.","Product opened and interest recorded.","بەرهەمەکە کرایەوە و ئارەزووەکەت تۆمار کرا.") else "تعذر فتح المنتج." }}) { Text(uiText(language,"عرض المنتج","View product","بینینی بەرهەم")) }
                        Button(modifier=Modifier.weight(1f),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.addToCart(context,item.optString("product_id"),item.optString("currency"),1)}; status=if(r.ok)uiText(language,"أضيف المنتج إلى السلة.","Added to cart.","بەرهەمەکە زیاد کرا بۆ سەبەتە.") else "تعذر الإضافة إلى السلة: ${r.body}" }}) { Text(uiText(language,"أضف للسلة","Add to cart","زیادکردن بۆ سەبەتە")) }
                    }
                } }
            } else {
                Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) { Text("@${item.optString("username")} · ${item.optString("content_type")}",fontWeight=FontWeight.Bold); Text(item.optString("body",item.optString("caption"))); Text("إعجابات ${item.optInt("like_count")} · تعليقات ${item.optInt("comment_count")}",style=MaterialTheme.typography.labelSmall) } }
            }
        }

        item { HorizontalDivider(); Text("Creator Profile · ملف صانع المحتوى",fontWeight=FontWeight.Bold) }
        item { OutlinedTextField(creatorUserId,{creatorUserId=it},label={Text("معرّف الحساب UUID")},modifier=Modifier.fillMaxWidth()) }
        item { Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) { Button(enabled=creatorUserId.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.creatorProfile(context,creatorUserId.trim())}; if(r.ok)creatorProfile=JSONObject(r.body) else status="تعذر فتح ملف صانع المحتوى: ${r.body}" }}) { Text("عرض الملف") }; TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.postCollaborations(context)}; if(r.ok)collaborations=JSONArray(r.body) }}) { Text("دعوات التعاون") } } }
        if (creatorProfile.length()>0) item { Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(10.dp)) { Text(creatorProfile.optString("creator_name"),fontWeight=FontWeight.Bold); Text("@${creatorProfile.optString("username")} · ${creatorProfile.optString("category")}"); Text(creatorProfile.optString("creator_bio")); Text("متابعون ${creatorProfile.optInt("followers_count")} · منشورات ${creatorProfile.optInt("posts_count")} · Reels ${creatorProfile.optInt("reels_count")}") } } }
        item { OutlinedTextField(creatorName,{creatorName=it},label={Text("اسم صانع المحتوى")},modifier=Modifier.fillMaxWidth()) }
        item { OutlinedTextField(creatorCategory,{creatorCategory=it},label={Text("التصنيف")},modifier=Modifier.fillMaxWidth()) }
        item { OutlinedTextField(creatorBio,{creatorBio=it},label={Text("نبذة صانع المحتوى")},modifier=Modifier.fillMaxWidth(),minLines=2) }
        item { OutlinedTextField(creatorWebsite,{creatorWebsite=it},label={Text("موقع HTTPS اختياري")},modifier=Modifier.fillMaxWidth()) }
        item { OutlinedTextField(creatorEmail,{creatorEmail=it},label={Text("بريد تواصل اختياري")},modifier=Modifier.fillMaxWidth()) }
        item { Button(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.updateCreatorProfile(context,creatorName,creatorCategory,creatorBio,creatorWebsite,creatorEmail,true)}; status=if(r.ok)"تم حفظ ملف صانع المحتوى." else "تعذر الحفظ: ${r.body}" }},modifier=Modifier.fillMaxWidth()) { Text("حفظ ملف صانع المحتوى") } }

        item { HorizontalDivider(); Text("Reels Remix · إعادة استخدام الفيديو بإذن صاحبه",fontWeight=FontWeight.Bold) }
        item { OutlinedTextField(remixId,{remixId=it},label={Text("معرّف Reel الخاص بك")},modifier=Modifier.fillMaxWidth()) }
        item { Row(verticalAlignment=Alignment.CenterVertically) { Checkbox(remixAllowed,{remixAllowed=it}); Text("السماح للآخرين بعمل Remix") } }
        item { Button(enabled=remixId.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.setReelRemixPermission(context,remixId.trim(),remixAllowed)}; status=if(r.ok)"تم تحديث إذن Remix." else "تعذر تحديث الإذن: ${r.body}" }},modifier=Modifier.fillMaxWidth()) { Text("حفظ إذن Remix") } }
        item { OutlinedTextField(remixCaption,{remixCaption=it},label={Text("وصف فيديو Remix")},modifier=Modifier.fillMaxWidth()) }
        item { OutlinedTextField(remixDurationText,{remixDurationText=it.filter(Char::isDigit)},label={Text("مدة الفيديو بالمللي ثانية (1000–180000)")},modifier=Modifier.fillMaxWidth()) }
        item { Button(enabled=!busy&&remixId.isNotBlank(),onClick={remixVideoPicker.launch("video/*")},modifier=Modifier.fillMaxWidth()) { Text(if(busy)"جارٍ رفع الفيديو..." else "اختيار فيديو ونشر Remix") } }

        item { HorizontalDivider(); Text("Collaborative Posts · المنشورات المشتركة",fontWeight=FontWeight.Bold) }
        item { OutlinedTextField(postId,{postId=it},label={Text("معرّف المنشور")},modifier=Modifier.fillMaxWidth()) }
        item { OutlinedTextField(collaboratorId,{collaboratorId=it},label={Text("معرّف الحساب المدعو UUID")},modifier=Modifier.fillMaxWidth()) }
        item { Button(enabled=postId.isNotBlank()&&collaboratorId.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.invitePostCollaborator(context,postId.trim(),collaboratorId.trim())}; status=if(r.ok)"تم إرسال دعوة المنشور المشترك." else "تعذر إرسال الدعوة: ${r.body}" }},modifier=Modifier.fillMaxWidth()) { Text("دعوة للتعاون") } }
        items(collaborations.length()) { i -> val c=collaborations.optJSONObject(i) ?: JSONObject(); Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Text("@${c.optString("username")} · ${c.optString("status")}"); if(c.optString("status")=="pending" && c.optString("invited_by_user_id")!=ApiClient.currentUserId()) { Row { TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.reviewPostCollaborator(context,c.optString("post_id"),true)}; status=if(r.ok)"تم قبول التعاون." else "تعذر قبول الدعوة." }}) { Text("قبول") }; TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.reviewPostCollaborator(context,c.optString("post_id"),false)}; status=if(r.ok)"تم رفض التعاون." else "تعذر رفض الدعوة." }}) { Text("رفض") } } } } }

        item { HorizontalDivider(); Text("Saved Collections · مجموعات المحفوظات",fontWeight=FontWeight.Bold) }
        item { OutlinedTextField(collectionName,{collectionName=it},label={Text("اسم المجموعة")},modifier=Modifier.fillMaxWidth()) }
        item { Button(enabled=collectionName.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.createSavedCollection(context,collectionName.trim())}; status=if(r.ok){collectionName="";refreshCollections();"تم إنشاء مجموعة المحفوظات."} else "تعذر إنشاء المجموعة: ${r.body}" }},modifier=Modifier.fillMaxWidth()) { Text("إنشاء مجموعة") } }
        items(collections.length()) { i -> val c=collections.optJSONObject(i) ?: JSONObject(); Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Text("${c.optString("name")} (${c.optInt("item_count")})"); TextButton(onClick={selectedCollectionId=c.optString("id");scope.launch { val r=withContext(Dispatchers.IO){ApiClient.savedCollectionFeed(context,selectedCollectionId)}; if(r.ok)collectionFeed=JSONArray(r.body) else status="تعذر فتح المجموعة." }}) { Text("فتح") } } }
        item { OutlinedTextField(collectionPostId,{collectionPostId=it},label={Text("معرّف منشور لإضافته")},modifier=Modifier.fillMaxWidth()) }
        item { Button(enabled=selectedCollectionId.isNotBlank()&&collectionPostId.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.setSavedCollectionItem(context,selectedCollectionId,collectionPostId.trim(),true)}; status=if(r.ok)"تمت إضافة المنشور للمجموعة." else "تعذرت الإضافة: ${r.body}" }},modifier=Modifier.fillMaxWidth()) { Text("إضافة إلى المجموعة المحددة") } }
        item { OutlinedTextField(collectionReelId,{collectionReelId=it},label={Text("معرّف Reel لإضافته")},modifier=Modifier.fillMaxWidth()) }
        item { Button(enabled=selectedCollectionId.isNotBlank()&&collectionReelId.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.setSavedCollectionReel(context,selectedCollectionId,collectionReelId.trim(),true)}; status=if(r.ok)"تمت إضافة Reel للمجموعة." else "تعذرت إضافة Reel: ${r.body}" }},modifier=Modifier.fillMaxWidth()) { Text("إضافة Reel إلى المجموعة المحددة") } }
        items(collectionFeed.length()) { i -> val p=collectionFeed.optJSONObject(i) ?: JSONObject(); Text(p.optString("body")) }

        item { HorizontalDivider(); Text("Events · الفعاليات",fontWeight=FontWeight.Bold) }
        item { OutlinedTextField(eventTitle,{eventTitle=it},label={Text("عنوان الفعالية")},modifier=Modifier.fillMaxWidth()) }
        item { OutlinedTextField(eventDescription,{eventDescription=it},label={Text("الوصف")},modifier=Modifier.fillMaxWidth()) }
        item { OutlinedTextField(eventLocation,{eventLocation=it},label={Text("المكان")},modifier=Modifier.fillMaxWidth()) }
        item { OutlinedTextField(eventStart,{eventStart=it},label={Text("البداية ISO-8601 مع المنطقة الزمنية")},modifier=Modifier.fillMaxWidth()) }
        item { OutlinedTextField(eventEnd,{eventEnd=it},label={Text("النهاية ISO-8601 مع المنطقة الزمنية")},modifier=Modifier.fillMaxWidth()) }
        item { Button(enabled=eventTitle.length>=3&&eventStart.isNotBlank()&&eventEnd.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.createSocialEvent(context,eventTitle,eventDescription,eventLocation,eventStart,eventEnd)}; status=if(r.ok){eventTitle="";refreshEvents();"تم إنشاء الفعالية."} else "تعذر إنشاء الفعالية: ${r.body}" }},modifier=Modifier.fillMaxWidth()) { Text("إنشاء فعالية") } }
        items(events.length()) { i -> val e=events.optJSONObject(i) ?: JSONObject(); Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Column(Modifier.weight(1f)) { Text(e.optString("title"),fontWeight=FontWeight.Bold); Text("${e.optString("starts_at")} · ${e.optString("location_name")}",style=MaterialTheme.typography.labelSmall) }; TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.rsvpSocialEvent(context,e.optString("id"),"going")}; status=if(r.ok)"تم تسجيل حضورك." else "تعذر تسجيل الحضور." }}) { Text("سأحضر") } } }

        item { HorizontalDivider(); Text("Group Channels · قنوات المجتمع",fontWeight=FontWeight.Bold) }
        item { OutlinedTextField(channelName,{channelName=it},label={Text("اسم القناة")},modifier=Modifier.fillMaxWidth()) }
        item { OutlinedTextField(channelDescription,{channelDescription=it},label={Text("وصف القناة")},modifier=Modifier.fillMaxWidth()) }
        item { Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) { FilterChip(selected=channelPostingMode=="admins",onClick={channelPostingMode="admins"},label={Text("النشر للمشرفين")}); FilterChip(selected=channelPostingMode=="members",onClick={channelPostingMode="members"},label={Text("النشر للأعضاء")}) } }
        item { Button(enabled=channelName.length>=2,onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.createCommunityChannel(context,channelName,channelDescription,channelPostingMode)}; status=if(r.ok){channelName="";refreshChannels();"تم إنشاء قناة المجتمع."} else "تعذر إنشاء القناة: ${r.body}" }},modifier=Modifier.fillMaxWidth()) { Text("إنشاء قناة مجتمع") } }
        items(channels.length()) { i -> val c=channels.optJSONObject(i) ?: JSONObject(); Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Text("${c.optString("name")} · ${c.optInt("member_count")} أعضاء"); TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.joinCommunityChannel(context,c.optString("id"),!c.optBoolean("joined"))}; status=if(r.ok){refreshChannels();"تم تحديث عضوية القناة."} else "تعذر الانضمام: ${r.body}" }}) { Text(if(c.optBoolean("joined"))"مغادرة" else "انضمام") } } }
        item { OutlinedTextField(selectedChannelId,{selectedChannelId=it},label={Text("معرّف قناة للنشر")},modifier=Modifier.fillMaxWidth()) }
        item { OutlinedTextField(channelPostDraft,{channelPostDraft=it},label={Text("منشور القناة")},modifier=Modifier.fillMaxWidth()) }
        item { Button(enabled=selectedChannelId.isNotBlank()&&channelPostDraft.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.postCommunityChannel(context,selectedChannelId,channelPostDraft)}; status=if(r.ok){channelPostDraft="";"تم نشر رسالة القناة."} else "تعذر النشر: ${r.body}" }},modifier=Modifier.fillMaxWidth()) { Text("نشر في القناة") } }
        item { OutlinedButton(enabled=selectedChannelId.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.communityChannelFeed(context,selectedChannelId)}; if(r.ok)channelFeed=JSONArray(r.body) else status="تعذر فتح موجز القناة." }},modifier=Modifier.fillMaxWidth()) { Text("فتح موجز القناة المحددة") } }
        items(channelFeed.length()) { i -> val p=channelFeed.optJSONObject(i) ?: JSONObject(); Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(10.dp)) { Text("@${p.optString("username")}",fontWeight=FontWeight.Bold); Text(p.optString("body")) } } }
        item { Text("Broadcast Channels · قنوات البث الحالية",fontWeight=FontWeight.Bold) }
        items(broadcastChannels.length()) { i -> val c=broadcastChannels.optJSONObject(i) ?: JSONObject(); Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Text("${c.optString("name")} · ${c.optInt("member_count")} مشترك"); TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.joinCreatorChannel(context,c.optString("id"),!c.optBoolean("joined"))}; status=if(r.ok)"تم تحديث اشتراك قناة البث." else "تعذر تحديث الاشتراك: ${r.body}";refreshChannels() }}) { Text(if(c.optBoolean("joined"))"إلغاء الاشتراك" else "اشتراك") } } }

        item { HorizontalDivider(); Text("Live Streaming · البث المباشر",fontWeight=FontWeight.Bold) }
        item { OutlinedTextField(liveTitle,{liveTitle=it},label={Text("عنوان البث")},modifier=Modifier.fillMaxWidth()) }
        item { Button(enabled=liveTitle.length>=3,onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.createSocialLive(context,liveTitle,"")}; status=if(r.ok){liveTitle="";refreshLives();"تم إنشاء جلسة بث مجدولة. يلزم ربط مزود بث لتشغيل الفيديو."} else "تعذر إنشاء جلسة البث: ${r.body}" }},modifier=Modifier.fillMaxWidth()) { Text("إنشاء جلسة بث") } }
        items(lives.length()) { i -> val l=lives.optJSONObject(i) ?: JSONObject(); Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Column(Modifier.weight(1f)) { Text(l.optString("title"),fontWeight=FontWeight.Bold); Text("${l.optString("status")} · ${l.optString("transport_provider")}",style=MaterialTheme.typography.labelSmall) }; TextButton(onClick={selectedLiveId=l.optString("id");scope.launch { val r=withContext(Dispatchers.IO){ApiClient.joinSocialLive(context,selectedLiveId,true)}; status=if(r.ok)"انضممت إلى جلسة البث." else "تعذر الانضمام: ${r.body}"; val c=withContext(Dispatchers.IO){ApiClient.socialLiveComments(context,selectedLiveId)};if(c.ok)liveComments=JSONArray(c.body) }}) { Text("انضمام") } } }
        item { OutlinedTextField(selectedLiveId,{selectedLiveId=it},label={Text("معرّف جلسة البث")},modifier=Modifier.fillMaxWidth()) }
        item { Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) { OutlinedButton(enabled=selectedLiveId.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.startSocialLive(context,selectedLiveId)}; status=if(r.ok)"بدأ البث." else "لم يبدأ البث: يلزم إعداد مزود فيديو SFU/RTMP أولاً. ${r.body}" }},modifier=Modifier.weight(1f)) { Text("بدء البث") }; OutlinedButton(enabled=selectedLiveId.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.endSocialLive(context,selectedLiveId)}; status=if(r.ok)"انتهى البث." else "تعذر إنهاء البث: ${r.body}" }},modifier=Modifier.weight(1f)) { Text("إنهاء البث") } } }
        item { OutlinedTextField(liveComment,{liveComment=it},label={Text("تعليق مباشر")},modifier=Modifier.fillMaxWidth()) }
        item { Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) { Button(enabled=selectedLiveId.isNotBlank()&&liveComment.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.sendSocialLiveComment(context,selectedLiveId,liveComment)}; status=if(r.ok){liveComment="";val c=withContext(Dispatchers.IO){ApiClient.socialLiveComments(context,selectedLiveId)};if(c.ok)liveComments=JSONArray(c.body);"تم إرسال التعليق."} else "تعذر إرسال التعليق: ${r.body}" }}) { Text("إرسال تعليق") }; TextButton(onClick={scope.launch { val c=withContext(Dispatchers.IO){ApiClient.socialLiveComments(context,selectedLiveId)};if(c.ok)liveComments=JSONArray(c.body) }}) { Text("تحديث التعليقات") } } }
        items(liveComments.length()) { i -> val c=liveComments.optJSONObject(i) ?: JSONObject(); Text("@${c.optString("username")}: ${c.optString("body")}") }
        item { Text("حالة البث: إدارة الجلسات والتعليقات وإشارات WebRTC مهيأة؛ بث الفيديو الفعلي لا يبدأ قبل إعداد مزود SFU/RTMP وربط مفاتيحه وعميل الفيديو.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error) }

        item { HorizontalDivider(); Text("Memories · ذكرياتك في مثل هذا اليوم",fontWeight=FontWeight.Bold) }
        item { OutlinedButton(onClick={refreshMemories()},modifier=Modifier.fillMaxWidth()) { Text("تحديث الذكريات") } }
        items(memories.length()) { i -> val m=memories.optJSONObject(i) ?: JSONObject(); Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(10.dp)) { Text("${m.optInt("years_ago")} سنة مضت · ${m.optString("content_type")}",fontWeight=FontWeight.Bold); Text(m.optString("body",m.optString("caption"))); Text(m.optString("original_created_at"),style=MaterialTheme.typography.labelSmall) } } }
        item { Text(status,style=MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun SocialHubScreen(language: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var postBody by remember { mutableStateOf("") }
    var locationName by remember { mutableStateOf("") }
    var latitudeText by remember { mutableStateOf("") }
    var longitudeText by remember { mutableStateOf("") }
    var privatePost by remember { mutableStateOf(false) }
    var searchText by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf(JSONArray()) }
    var hashtagFeed by remember { mutableStateOf(JSONArray()) }
    var selectedHashtag by remember { mutableStateOf("") }
    var feed by remember { mutableStateOf(JSONArray()) }
    var stories by remember { mutableStateOf(JSONArray()) }
    var selectedStoryId by remember { mutableStateOf("") }
    var storyReplyDraft by remember { mutableStateOf("") }
    var storyPollData by remember { mutableStateOf(JSONObject()) }
    var storyPollQuestion by remember { mutableStateOf("") }
    var storyPollOptionsText by remember { mutableStateOf("") }
    var storyProductSearchQuery by remember { mutableStateOf("") }
    var storyProductSearchResults by remember { mutableStateOf(JSONArray()) }
    var storyProductsData by remember { mutableStateOf(JSONArray()) }
    var storyQuestionData by remember { mutableStateOf(JSONObject()) }
    var storyQuestionText by remember { mutableStateOf("") }
    var storyQuestionAnswerDraft by remember { mutableStateOf("") }
    var selectedStoryIsOwner by remember { mutableStateOf(false) }
    var directChats by remember { mutableStateOf(JSONArray()) }
    var selectedDirectChatId by remember { mutableStateOf("") }
    var directMessages by remember { mutableStateOf(JSONArray()) }
    var directDraft by remember { mutableStateOf("") }
    var savedPosts by remember { mutableStateOf(JSONArray()) }
    var activity by remember { mutableStateOf(JSONArray()) }
    var mutedUsers by remember { mutableStateOf(JSONArray()) }
    var groups by remember { mutableStateOf(JSONArray()) }
    var groupName by remember { mutableStateOf("") }
    var memberIds by remember { mutableStateOf("") }
    var selectedGroupId by remember { mutableStateOf("") }
    var selectedGroupName by remember { mutableStateOf("") }
    var groupMessages by remember { mutableStateOf(JSONArray()) }
    var groupDraft by remember { mutableStateOf("") }
    var commentPostId by remember { mutableStateOf("") }
    var comments by remember { mutableStateOf(JSONArray()) }
    var commentDraft by remember { mutableStateOf("") }
    var replyToCommentId by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("منصة التواصل الاجتماعي") }
    var busy by remember { mutableStateOf(false) }
    fun refreshStories() { scope.launch { val r=withContext(Dispatchers.IO){ApiClient.stories(context)}; if(r.ok) stories=JSONArray(r.body) else status="تعذر تحميل القصص." } }
    val storyPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch { busy=true; val r=withContext(Dispatchers.IO){ApiClient.uploadAndCreateStory(context,uri,"image",visibility=if(privatePost) "followers" else "public")}; busy=false; status=if(r.ok) { refreshStories(); "تم نشر القصة، وستختفي بعد 24 ساعة." } else "تعذر نشر القصة: ${r.body}" }
    }
    val videoStoryPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch { busy=true; val r=withContext(Dispatchers.IO){ApiClient.uploadAndCreateStory(context,uri,"video",visibility=if(privatePost) "followers" else "public")}; busy=false; status=if(r.ok) { refreshStories(); "تم نشر فيديو Story، وسيختفي بعد 24 ساعة." } else "تعذر نشر فيديو القصة: ${r.body}" }
    }
    val postMediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) scope.launch { busy=true; val lat=latitudeText.toDoubleOrNull(); val lon=longitudeText.toDoubleOrNull(); val r=if((lat==null)!=(lon==null)) ApiClient.ApiResult(false,400,"يجب إدخال خط العرض والطول معاً") else withContext(Dispatchers.IO){ApiClient.uploadAndCreateSocialPost(context,postBody,uris,if(privatePost) "followers" else "public",locationName,lat,lon)}; busy=false; status=if(r.ok) "تم نشر المنشور مع الوسائط." else "تعذر نشر المنشور: ${r.body}"; if(r.ok){postBody="";locationName="";latitudeText="";longitudeText=""} }
    }
    fun refreshFeed() { scope.launch { busy=true; val r=withContext(Dispatchers.IO){ApiClient.followingFeed(context)}; busy=false; if(r.ok) try { feed=JSONArray(r.body); status="تم تحديث منشورات المتابَعين." } catch (_:Exception) { status="تعذر قراءة الخلاصة." } else status="تعذر تحميل الخلاصة (${r.status})." } }
    fun refreshGroups() { scope.launch { val r=withContext(Dispatchers.IO){ApiClient.socialGroups(context)}; if(r.ok) try { groups=JSONArray(r.body) } catch (_:Exception) { status="استجابة المجموعات غير صالحة." } else status="تعذر تحميل المجموعات." } }
    fun refreshDirectChats() { scope.launch { val r=withContext(Dispatchers.IO){ApiClient.socialDirectChats(context)}; if(r.ok) try { directChats=JSONArray(r.body) } catch (_:Exception) { status="استجابة المحادثات الخاصة غير صالحة." } else status="تعذر تحميل المحادثات الخاصة." } }
    fun refreshMutes() { scope.launch { val r=withContext(Dispatchers.IO){ApiClient.socialMutes(context)}; if(r.ok) try { mutedUsers=JSONArray(r.body) } catch (_:Exception) { } } }
    LaunchedEffect(Unit) { refreshFeed(); refreshStories(); refreshGroups(); refreshMutes(); refreshDirectChats() }
    LazyColumn(Modifier.fillMaxSize().padding(14.dp), verticalArrangement=Arrangement.spacedBy(10.dp)) {
        item { Text("المجتمع والتواصل",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold); Text("منشورات، قصص، مجموعات، بحث ونشاط اجتماعي، مع الوسوم والإشارات.",style=MaterialTheme.typography.bodySmall) }
        item { OutlinedTextField(postBody,{postBody=it},label={Text("ماذا تريد أن تنشر؟ استخدم #وسم و@اسم مستخدم")},modifier=Modifier.fillMaxWidth(),minLines=3,maxLines=6) }
        item { OutlinedTextField(locationName,{locationName=it.take(120)},label={Text("الموقع (اختياري)")},modifier=Modifier.fillMaxWidth()) }
        item { Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) { OutlinedTextField(latitudeText,{latitudeText=it},label={Text("خط العرض (اختياري)")},modifier=Modifier.weight(1f)); OutlinedTextField(longitudeText,{longitudeText=it},label={Text("خط الطول (اختياري)")},modifier=Modifier.weight(1f)) } }
        item { Row(verticalAlignment=Alignment.CenterVertically) { Checkbox(checked=privatePost,onCheckedChange={privatePost=it}); Text("للمتابعين فقط") } }
        item { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Button(enabled=!busy && postBody.isNotBlank(),modifier=Modifier.weight(1f),onClick={scope.launch { busy=true; val r=withContext(Dispatchers.IO){ApiClient.createSocialPost(context,postBody,visibility=if(privatePost) "followers" else "public",locationName=locationName)}; busy=false; status=if(r.ok) "تم نشر المنشور." else "تعذر النشر: ${r.body}"; if(r.ok){postBody="";locationName="";refreshFeed()} }}) { Text("نشر") }
            OutlinedButton(enabled=!busy,onClick={postMediaPicker.launch("image/*")},modifier=Modifier.weight(1f)) { Text("صور") }
            OutlinedButton(enabled=!busy,onClick={storyPicker.launch("image/*")},modifier=Modifier.weight(1f)) { Text("Story صورة") }
            OutlinedButton(enabled=!busy,onClick={videoStoryPicker.launch("video/*")},modifier=Modifier.weight(1f)) { Text("Story فيديو") }
        } }
        item { Text(status,style=MaterialTheme.typography.bodySmall) }
        item { Text("اكتشاف الأشخاص والمنشورات والوسوم",fontWeight=FontWeight.Bold) }
        item { Row(verticalAlignment=Alignment.CenterVertically) { OutlinedTextField(searchText,{searchText=it},label={Text("ابحث عن شخص أو منشور أو #وسم")},modifier=Modifier.weight(1f)); TextButton(enabled=searchText.trim().length>=2,onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.socialSearch(context,searchText.trim())}; if(r.ok){searchResults=JSONArray(r.body);withContext(Dispatchers.IO){ApiClient.saveSearch(context,searchText.trim(),if(language in listOf("ar","en","ku","ku-Latn"))language else "ar")}} else status="فشل البحث." }}) { Text("بحث") } } }
        items(searchResults.length()) { index ->
            val result=searchResults.optJSONObject(index) ?: JSONObject()
            Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(10.dp)) {
                when(result.optString("type")) {
                    "user" -> { Text(result.optString("display_name").ifBlank { result.optString("username") },fontWeight=FontWeight.Bold); Text("@${result.optString("username")} · ${result.optString("account_type")}"); Row { TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.followUser(context,result.optString("user_id"),true)}; status=if(r.ok){val state=JSONObject(r.body);if(state.optString("status")=="requested")"تم إرسال طلب المتابعة." else "تمت المتابعة."}else "تعذرت المتابعة: ${r.body}" }}) { Text("متابعة") }; TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.startSocialDirectChat(context,result.optString("user_id"))}; if(r.ok){selectedDirectChatId=JSONObject(r.body).optString("id");val m=withContext(Dispatchers.IO){ApiClient.socialDirectMessages(context,selectedDirectChatId)};if(m.ok)directMessages=JSONArray(m.body);refreshDirectChats()}else status="تعذر بدء المحادثة: ${r.body}" }}) { Text("مراسلة") }; TextButton(onClick={memberIds=if(memberIds.isBlank()) result.optString("user_id") else "$memberIds,${result.optString("user_id")}"}) { Text("إضافة للمجموعة") }; TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.socialMute(context,result.optString("user_id"),true)}; status=if(r.ok) "تم كتم الحساب." else "تعذر الكتم." }}) { Text("كتم") }; TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.blockAccount(context,result.optString("user_id"))}; status=if(r.ok) "تم الحظر." else "تعذر الحظر." }}) { Text("حظر") } } }
                    "post" -> { Text("@${result.optString("username")}",fontWeight=FontWeight.Bold); Text(result.optString("body")); Text(result.optString("location_name")) }
                    "hashtag" -> TextButton(onClick={selectedHashtag=result.optString("hashtag");scope.launch { val r=withContext(Dispatchers.IO){ApiClient.socialHashtagFeed(context,selectedHashtag)}; if(r.ok)hashtagFeed=JSONArray(r.body) else status="تعذر فتح الوسم." }}) { Text("#${result.optString("hashtag")} · ${result.optInt("post_count")} منشور") }
                    else -> Unit
                }
            } }
        }
        if(selectedHashtag.isNotBlank()) {
            item { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Text("منشورات #$selectedHashtag",fontWeight=FontWeight.Bold); TextButton(onClick={selectedHashtag="";hashtagFeed=JSONArray()}) { Text("إغلاق") } } }
            items(hashtagFeed.length()) { i -> val p=hashtagFeed.optJSONObject(i) ?: JSONObject(); Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(10.dp)) { Text("@${p.optString("username")}",fontWeight=FontWeight.Bold); Text(p.optString("body")); val media=p.optJSONArray("media") ?: JSONArray(); (0 until media.length()).forEach { idx -> SocialMediaImage(media.optString(idx)) } } } }
        }
        item { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick={refreshStories()},modifier=Modifier.weight(1f)) { Text("عرض Stories") }
            OutlinedButton(onClick={refreshDirectChats()},modifier=Modifier.weight(1f)) { Text("المحادثات الخاصة") }
        } }
        items(stories.length()) { i ->
            val story=stories.optJSONObject(i) ?: JSONObject()
            Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(10.dp)) {
                Text("قصة · ${story.optString("caption")}",fontWeight=FontWeight.Bold)
                val storyMediaId=story.optString("media_id")
                if(storyMediaId.isNotBlank() && storyMediaId!="null" && story.optString("media_kind")!="video") SocialMediaImage(storyMediaId)
                Text("تنتهي: ${story.optString("expires_at")}",style=MaterialTheme.typography.labelSmall)
                Row {
                    TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.viewStory(context,story.optString("id"))}; status=if(r.ok) "تم تسجيل مشاهدة القصة." else "القصة غير متاحة." }}) { Text("مشاهدة") }
                    if(story.optString("media_kind")=="video" && storyMediaId.isNotBlank()) TextButton(onClick={scope.launch { val signed=withContext(Dispatchers.IO){ApiClient.signMedia(context,storyMediaId,false)}; if(signed.ok) try { val url=ApiClient.baseUrl(context)+JSONObject(signed.body).optString("download_url"); context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url))) } catch (_:Exception) { status="تعذر تشغيل الفيديو." } else status="تعذر الوصول إلى الفيديو." }}) { Text("تشغيل الفيديو") }
                    TextButton(onClick={selectedStoryId=story.optString("id");selectedStoryIsOwner=story.optString("owner_user_id")==ApiClient.currentUserId();storyPollData=JSONObject();storyProductsData=JSONArray();storyQuestionData=JSONObject();scope.launch { val q=withContext(Dispatchers.IO){ApiClient.storyQuestion(context,selectedStoryId)};storyQuestionData=if(q.ok&&q.body.trim()!="null")JSONObject(q.body) else JSONObject() }}) { Text("رد") }
                    TextButton(onClick={selectedStoryId=story.optString("id");selectedStoryIsOwner=story.optString("owner_user_id")==ApiClient.currentUserId();storyPollData=JSONObject();storyProductsData=JSONArray();storyQuestionData=JSONObject();scope.launch { val p=withContext(Dispatchers.IO){ApiClient.storyPoll(context,selectedStoryId)}; storyPollData=if(p.ok&&p.body.trim()!="null") JSONObject(p.body) else JSONObject(); val products=withContext(Dispatchers.IO){ApiClient.storyProducts(context,selectedStoryId)}; if(products.ok)storyProductsData=JSONArray(products.body); val q=withContext(Dispatchers.IO){ApiClient.storyQuestion(context,selectedStoryId)};storyQuestionData=if(q.ok&&q.body.trim()!="null")JSONObject(q.body) else JSONObject() }}) { Text("تصويت / سؤال / منتج") }
                    TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.reactToStory(context,story.optString("id"),"love")}; status=if(r.ok)"أرسلت تفاعلك ❤️" else "تعذر التفاعل." }}) { Text("❤️") }
                }
            } }
        }
        if(selectedStoryId.isNotBlank()) item {
            Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(18.dp)) { Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text(uiText(language,"تفاعلات القصة والميزات التفاعلية","Story interactions","کارلێکەکانی چیرۆک"),fontWeight=FontWeight.Bold)
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) { listOf("like" to "👍","love" to "❤️","laugh" to "😂","wow" to "😮","sad" to "😢","fire" to "🔥").forEach { (code,emoji) -> TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.reactToStory(context,selectedStoryId,code)}; status=if(r.ok)"تم تسجيل التفاعل $emoji" else "تعذر تسجيل التفاعل." }}) { Text(emoji) } } }
                OutlinedButton(onClick={scope.launch { val p=withContext(Dispatchers.IO){ApiClient.storyPoll(context,selectedStoryId)}; storyPollData=if(p.ok&&p.body.trim()!="null")JSONObject(p.body) else JSONObject(); val products=withContext(Dispatchers.IO){ApiClient.storyProducts(context,selectedStoryId)}; if(products.ok)storyProductsData=JSONArray(products.body); val q=withContext(Dispatchers.IO){ApiClient.storyQuestion(context,selectedStoryId)};storyQuestionData=if(q.ok&&q.body.trim()!="null")JSONObject(q.body) else JSONObject() }},modifier=Modifier.fillMaxWidth()) { Text(uiText(language,"تحديث التصويت والمنتجات المرتبطة","Refresh poll and linked products","نوێکردنەوەی ڕاپرسی و بەرهەمە بەستراوەکان")) }
                if(storyPollData.has("poll_id")) {
                    Text(storyPollData.optString("question"),fontWeight=FontWeight.SemiBold)
                    val opts=storyPollData.optJSONArray("options") ?: JSONArray()
                    (0 until opts.length()).forEach { oi -> val opt=opts.optJSONObject(oi) ?: JSONObject(); Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) { Text("${opt.optString("text")} · ${opt.optInt("votes")} صوت",modifier=Modifier.weight(1f)); TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.voteStoryPoll(context,storyPollData.optString("poll_id"),opt.optString("id"))}; if(r.ok){val p=withContext(Dispatchers.IO){ApiClient.storyPoll(context,selectedStoryId)};if(p.ok)storyPollData=JSONObject(p.body);status="تم تسجيل تصويتك."}else status="تعذر التصويت: ${r.body}" }}) { Text(if(storyPollData.optString("my_option_id")==opt.optString("id"))"صوّتّ" else "تصويت") } } }
                    Text("إجمالي الأصوات: ${storyPollData.optInt("total_votes")}",style=MaterialTheme.typography.labelSmall)
                } else {
                    Text(uiText(language,"إنشاء استطلاع لهذه القصة","Create a poll for this Story","ڕاپرسی بۆ ئەم چیرۆکە دروست بکە"),fontWeight=FontWeight.SemiBold)
                    OutlinedTextField(storyPollQuestion,{storyPollQuestion=it},label={Text(uiText(language,"سؤال الاستطلاع","Poll question","پرسیاری ڕاپرسی"))},modifier=Modifier.fillMaxWidth())
                    OutlinedTextField(storyPollOptionsText,{storyPollOptionsText=it},label={Text(uiText(language,"خياران إلى أربعة، افصل بينها بعلامة |","2–4 options, separated by |","٢–٤ هەڵبژاردە، بە | جیا بکەرەوە"))},modifier=Modifier.fillMaxWidth())
                    Button(enabled=storyPollQuestion.length>=3&&storyPollOptionsText.split('|').map{it.trim()}.filter{it.isNotBlank()}.size in 2..4,onClick={scope.launch { val opts=storyPollOptionsText.split('|').map{it.trim()}.filter{it.isNotBlank()}; val r=withContext(Dispatchers.IO){ApiClient.createStoryPoll(context,selectedStoryId,storyPollQuestion,opts)}; if(r.ok){storyPollQuestion="";storyPollOptionsText="";val p=withContext(Dispatchers.IO){ApiClient.storyPoll(context,selectedStoryId)};if(p.ok)storyPollData=JSONObject(p.body);status="تم إنشاء استطلاع القصة."}else status="تعذر إنشاء الاستطلاع: ${r.body}" }},modifier=Modifier.fillMaxWidth()) { Text(uiText(language,"إنشاء استطلاع","Create poll","ڕاپرسی دروست بکە")) }
                }
                HorizontalDivider()
                Text(uiText(language,"ربط منتج بالقصة","Link a product to this Story","بەرهەمێک بە چیرۆکەکەوە ببەستە"),fontWeight=FontWeight.SemiBold)
                Row(verticalAlignment=Alignment.CenterVertically) { OutlinedTextField(storyProductSearchQuery,{storyProductSearchQuery=it},label={Text(uiText(language,"ابحث عن منتج","Search products","بەدوای بەرهەمدا بگەڕێ"))},modifier=Modifier.weight(1f)); TextButton(enabled=storyProductSearchQuery.trim().length>=2,onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.smartSearch(context,storyProductSearchQuery.trim(),locale=if(language in listOf("ar","en","ku","ku-Latn"))language else "ar")}; if(r.ok){storyProductSearchResults=JSONObject(r.body).optJSONArray("products") ?: JSONArray();withContext(Dispatchers.IO){ApiClient.saveSearch(context,storyProductSearchQuery.trim(),if(language in listOf("ar","en","ku","ku-Latn"))language else "ar")}} else status="تعذر البحث عن المنتجات: ${r.body}" }}) { Text(uiText(language,"بحث","Search","گەڕان")) } }
                (0 until storyProductSearchResults.length()).forEach { pi -> val product=storyProductSearchResults.optJSONObject(pi) ?: JSONObject(); Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) { val media=product.optJSONArray("media") ?: JSONArray(); val imageUrl=media.optJSONObject(0)?.optString("url").orEmpty(); if(imageUrl.startsWith("https://")) AsyncImage(model=imageUrl,contentDescription=product.optString("title"),modifier=Modifier.size(64.dp),contentScale=ContentScale.Crop); Column(Modifier.weight(1f)) { Text(product.optString("title"),fontWeight=FontWeight.SemiBold); Text(product.optString("store_name"),style=MaterialTheme.typography.labelSmall) }; TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.linkStoryProduct(context,selectedStoryId,product.optString("product_id"))}; if(r.ok){storyProductSearchResults=JSONArray();storyProductSearchQuery="";val p=withContext(Dispatchers.IO){ApiClient.storyProducts(context,selectedStoryId)};if(p.ok)storyProductsData=JSONArray(p.body);status="تم ربط المنتج بالقصة."}else status="تعذر ربط المنتج: ${r.body}" }}) { Text(uiText(language,"إضافة","Add","زیادکردن")) } } }
                (0 until storyProductsData.length()).forEach { pi -> val product=storyProductsData.optJSONObject(pi) ?: JSONObject(); val amount=product.optString("price_amount"); val priceLabel=if(amount.isBlank()||amount=="null")uiText(language,"السعر عند التواصل مع التاجر","Ask seller for price","نرخ لە فرۆشیار بپرسە") else "$amount ${product.optString("currency")}"; Column(verticalArrangement=Arrangement.spacedBy(4.dp)) { val imageUrl=product.optString("image_url"); if(imageUrl.startsWith("https://")) AsyncImage(model=imageUrl,contentDescription=product.optString("title"),modifier=Modifier.fillMaxWidth().height(110.dp),contentScale=ContentScale.Crop); Text("🛍 ${product.optString("title")} · ${product.optString("store_name")} · $priceLabel",style=MaterialTheme.typography.bodySmall) } }
                HorizontalDivider()
                Text(uiText(language,"ملصق الأسئلة","Question sticker","پرسەی چیرۆک"),fontWeight=FontWeight.SemiBold)
                if(storyQuestionData.has("question_id")) {
                    Text(storyQuestionData.optString("question"),fontWeight=FontWeight.Medium)
                    if(selectedStoryIsOwner) {
                        val answers=storyQuestionData.optJSONArray("answers") ?: JSONArray()
                        if(answers.length()==0) Text(uiText(language,"بانتظار إجابات المتابعين.","Waiting for replies.","چاوەڕێی وەڵامی شوێنکەوتووانە."),style=MaterialTheme.typography.bodySmall)
                        (0 until answers.length()).forEach { ai -> val answer=answers.optJSONObject(ai) ?: JSONObject(); Text("${answer.optString("display_name")} (@${answer.optString("username")}): ${answer.optString("answer")}",style=MaterialTheme.typography.bodySmall) }
                    } else {
                        val myAnswer=storyQuestionData.optString("my_answer")
                        if(myAnswer.isNotBlank()&&myAnswer!="null") Text(uiText(language,"إجابتك: ","Your answer: ","وەڵامی تۆ: ")+myAnswer)
                        else { OutlinedTextField(storyQuestionAnswerDraft,{storyQuestionAnswerDraft=it},label={Text(uiText(language,"اكتب إجابتك","Write your answer","وەڵامەکەت بنووسە"))},modifier=Modifier.fillMaxWidth()); Button(enabled=storyQuestionAnswerDraft.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.answerStoryQuestion(context,storyQuestionData.optString("question_id"),storyQuestionAnswerDraft)}; if(r.ok){storyQuestionAnswerDraft="";val q=withContext(Dispatchers.IO){ApiClient.storyQuestion(context,selectedStoryId)};if(q.ok&&q.body.trim()!="null")storyQuestionData=JSONObject(q.body);status="تم إرسال إجابتك."}else status="تعذر إرسال الإجابة: ${r.body}" }},modifier=Modifier.fillMaxWidth()) { Text(uiText(language,"إرسال الإجابة","Send answer","ناردنی وەڵام")) } }
                    }
                } else if(selectedStoryIsOwner) {
                    OutlinedTextField(storyQuestionText,{storyQuestionText=it},label={Text(uiText(language,"اكتب سؤالاً للمتابعين","Ask your followers","پرسیارێک لە شوێنکەوتووان بکە"))},modifier=Modifier.fillMaxWidth())
                    Button(enabled=storyQuestionText.length>=3,onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.createStoryQuestion(context,selectedStoryId,storyQuestionText)}; if(r.ok){storyQuestionText="";val q=withContext(Dispatchers.IO){ApiClient.storyQuestion(context,selectedStoryId)};if(q.ok&&q.body.trim()!="null")storyQuestionData=JSONObject(q.body);status="تم نشر ملصق السؤال."}else status="تعذر نشر السؤال: ${r.body}" }},modifier=Modifier.fillMaxWidth()) { Text(uiText(language,"نشر السؤال","Publish question","بڵاوکردنەوەی پرسیار")) }
                } else Text(uiText(language,"لا يوجد سؤال في هذه القصة حالياً.","This Story has no question sticker yet.","لە ئێستادا پرسیارێک لەم چیرۆکەدا نییە."),style=MaterialTheme.typography.bodySmall)
            } }
        }
        if(selectedStoryId.isNotBlank()) item { Row(verticalAlignment=Alignment.CenterVertically) { OutlinedTextField(storyReplyDraft,{storyReplyDraft=it},label={Text("رد على القصة")},modifier=Modifier.weight(1f)); TextButton(enabled=storyReplyDraft.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.replyToStory(context,selectedStoryId,storyReplyDraft)}; if(r.ok){storyReplyDraft="";status="تم إرسال الرد على القصة."}else status="تعذر إرسال الرد: ${r.body}" }}) { Text("إرسال") } } }
        if(directChats.length()>0) item { Text("محادثاتك الخاصة",fontWeight=FontWeight.Bold) }
        items(directChats.length()) { i -> val chat=directChats.optJSONObject(i) ?: JSONObject(); Card(Modifier.fillMaxWidth().clickable { selectedDirectChatId=chat.optString("chat_id");scope.launch { val r=withContext(Dispatchers.IO){ApiClient.socialDirectMessages(context,selectedDirectChatId)}; if(r.ok)directMessages=JSONArray(r.body) else status="تعذر فتح المحادثة." } }) { Column(Modifier.padding(10.dp)) { Text(chat.optString("display_name").ifBlank { chat.optString("username") },fontWeight=FontWeight.Bold); Text(chat.optString("last_message")); Text("غير مقروء: ${chat.optInt("unread_count")}",style=MaterialTheme.typography.labelSmall) } } }
        if(selectedDirectChatId.isNotBlank()) {
            item { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Text("المحادثة الخاصة",fontWeight=FontWeight.Bold); TextButton(onClick={selectedDirectChatId="";directMessages=JSONArray()}) { Text("إغلاق") } } }
            items(directMessages.length()) { i -> val msg=directMessages.optJSONObject(i) ?: JSONObject(); Text("${if(msg.optString("sender_user_id")==ApiClient.currentUserId()) "أنت" else "الطرف الآخر"}: ${msg.optString("body")}") }
            item { Row(verticalAlignment=Alignment.CenterVertically) { OutlinedTextField(directDraft,{directDraft=it},label={Text("رسالة خاصة")},modifier=Modifier.weight(1f)); TextButton(enabled=directDraft.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.sendSocialDirectMessage(context,selectedDirectChatId,directDraft)}; if(r.ok){directDraft="";val refreshed=withContext(Dispatchers.IO){ApiClient.socialDirectMessages(context,selectedDirectChatId)};if(refreshed.ok)directMessages=JSONArray(refreshed.body);refreshDirectChats()}else status="تعذر إرسال الرسالة: ${r.body}" }}) { Text("إرسال") } } }
        }
        item { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick={refreshFeed()},modifier=Modifier.weight(1f)) { Text("تحديث الخلاصة") }
            OutlinedButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.savedSocialPosts(context)}; if(r.ok) savedPosts=JSONArray(r.body) else status="تعذر تحميل المحفوظات." }},modifier=Modifier.weight(1f)) { Text("المحفوظات") }
            OutlinedButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.socialActivity(context)}; if(r.ok) activity=JSONArray(r.body) else status="تعذر تحميل النشاط." }},modifier=Modifier.weight(1f)) { Text("النشاط") }
        } }
        if(savedPosts.length()>0) item { Text("المنشورات المحفوظة",fontWeight=FontWeight.Bold); (0 until savedPosts.length()).forEach { i -> Text(savedPosts.optJSONObject(i)?.optString("body").orEmpty(),modifier=Modifier.padding(vertical=3.dp)) } }
        if(activity.length()>0) item { Text("نشاط حسابك",fontWeight=FontWeight.Bold); (0 until activity.length()).forEach { i -> val e=activity.optJSONObject(i) ?: JSONObject(); Text("${e.optString("display_name").ifBlank { e.optString("username") }} · ${e.optString("event_type")} · ${e.optString("content_type")}") } }
        item { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Text("المكتومون",fontWeight=FontWeight.Bold); TextButton(onClick={refreshMutes()}) { Text("تحديث") } } }
        items(mutedUsers.length()) { i -> val u=mutedUsers.optJSONObject(i) ?: JSONObject(); Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) { Text("@${u.optString("username")}",modifier=Modifier.weight(1f)); TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.socialMute(context,u.optString("user_id"),false)}; if(r.ok) refreshMutes() }}) { Text("إلغاء الكتم") } } }
        item { Text("المجموعات",fontWeight=FontWeight.Bold) }
        item { OutlinedTextField(groupName,{groupName=it},label={Text("اسم المجموعة")},modifier=Modifier.fillMaxWidth()) }
        item { OutlinedTextField(memberIds,{memberIds=it},label={Text("معرّفات الأعضاء مفصولة بفواصل")},modifier=Modifier.fillMaxWidth()) }
        item { Button(enabled=groupName.trim().length>=2,onClick={scope.launch { val ids=memberIds.split(',').map{it.trim()}.filter{it.isNotBlank()}; val r=withContext(Dispatchers.IO){ApiClient.createSocialGroup(context,groupName.trim(),ids)}; status=if(r.ok) "تم إنشاء المجموعة." else "تعذر إنشاء المجموعة: ${r.body}"; if(r.ok){groupName="";memberIds="";refreshGroups()} }},modifier=Modifier.fillMaxWidth()) { Text("إنشاء مجموعة") } }
        items(groups.length()) { i -> val g=groups.optJSONObject(i) ?: JSONObject(); Card(Modifier.fillMaxWidth().clickable { selectedGroupId=g.optString("group_id");selectedGroupName=g.optString("name");scope.launch { val r=withContext(Dispatchers.IO){ApiClient.socialGroupMessages(context,selectedGroupId)}; if(r.ok) groupMessages=JSONArray(r.body) else status="تعذر فتح المجموعة." } }) { Column(Modifier.padding(12.dp)) { Text(g.optString("name"),fontWeight=FontWeight.Bold); Text("${g.optInt("member_count")} أعضاء · ${g.optString("last_message")}") } } }
        if(selectedGroupId.isNotBlank()) {
            item { Text("مجموعة: $selectedGroupName",fontWeight=FontWeight.Bold); TextButton(onClick={selectedGroupId="";groupMessages=JSONArray()}) { Text("إغلاق المجموعة") } }
            items(groupMessages.length()) { i -> val m=groupMessages.optJSONObject(i) ?: JSONObject(); Text("@${m.optString("username")}: ${m.optString("body")}") }
            item { Row { OutlinedTextField(groupDraft,{groupDraft=it},label={Text("رسالة المجموعة")},modifier=Modifier.weight(1f)); TextButton(enabled=groupDraft.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.sendSocialGroupMessage(context,selectedGroupId,groupDraft)}; if(r.ok){groupDraft="";val refreshed=withContext(Dispatchers.IO){ApiClient.socialGroupMessages(context,selectedGroupId)};if(refreshed.ok)groupMessages=JSONArray(refreshed.body)}else status="تعذر إرسال الرسالة." }}) { Text("إرسال") } } }
        }
        item { Text("خلاصة المتابَعين",fontWeight=FontWeight.Bold) }
        items(feed.length()) { i ->
            val item=feed.optJSONObject(i) ?: JSONObject()
            Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                Text(item.optString("display_name").ifBlank { item.optString("username") }.ifBlank { "حساب" },fontWeight=FontWeight.Bold)
                Text("@${item.optString("username")} · ${if(item.optString("content_type")=="reel") "Reel" else "منشور"}",style=MaterialTheme.typography.labelSmall)
                Text(item.optString("body",item.optString("caption")))
                if(item.optString("content_type")=="post") {
                    val media=item.optJSONArray("media") ?: JSONArray()
                    (0 until media.length()).forEach { mediaIndex -> val mediaId=media.optString(mediaIndex); if(mediaId.isNotBlank()) SocialMediaImage(mediaId) }
                } else {
                    val thumb=item.optString("thumbnail_url")
                    if(thumb.startsWith("https://")) AsyncImage(model=ApiClient.resolveReelMediaUrl(context,thumb),contentDescription="غلاف Reel",modifier=Modifier.fillMaxWidth().heightIn(max=220.dp),contentScale=ContentScale.Crop)
                }
                if(item.optString("location_name").isNotBlank()) Text("📍 ${item.optString("location_name")}",style=MaterialTheme.typography.labelSmall)
                Text("${item.optInt("like_count")} إعجاب · ${item.optInt("comment_count")} تعليق",style=MaterialTheme.typography.labelSmall)
                if(item.optString("content_type")=="post") Row {
                    TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.likeSocialPost(context,item.optString("id"),true)}; if(r.ok) refreshFeed() }}) { Text("إعجاب") }
                    TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.saveSocialPost(context,item.optString("id"),true)}; status=if(r.ok) "تم حفظ المنشور." else "تعذر الحفظ." }}) { Text("حفظ") }
                    TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.shareSocialPost(context,item.optString("id"))}; if(r.ok){ val intent=Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,item.optString("body")); try { context.startActivity(Intent.createChooser(intent,"مشاركة المنشور")); status="تم تجهيز مشاركة المنشور." } catch (_:Exception) { status="تم تسجيل المشاركة." } } else status="تعذرت المشاركة." }}) { Text("مشاركة") }
                    TextButton(onClick={commentPostId=item.optString("id");scope.launch { val r=withContext(Dispatchers.IO){ApiClient.socialPostComments(context,commentPostId)};if(r.ok)comments=JSONArray(r.body) }}) { Text("تعليقات") }
                }
            } }
        }
    }
    if(commentPostId.isNotBlank()) AlertDialog(onDismissRequest={commentPostId="";replyToCommentId=""},title={Text("التعليقات والردود")},text={Column(Modifier.heightIn(max=360.dp)) {
        LazyColumn(Modifier.weight(1f,false)) { items(comments.length()) { i -> val c=comments.optJSONObject(i) ?: JSONObject(); Column(Modifier.padding(vertical=4.dp)) { Text(c.optString("body")); TextButton(onClick={replyToCommentId=c.optString("id")}) { Text("رد على هذا التعليق") } } } }
        if(replyToCommentId.isNotBlank()) Text("الرد على تعليق محدد")
        OutlinedTextField(commentDraft,{commentDraft=it},label={Text("اكتب تعليقاً أو رداً")})
    }},confirmButton={TextButton(enabled=commentDraft.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){if(replyToCommentId.isBlank())ApiClient.commentSocialPost(context,commentPostId,commentDraft) else ApiClient.replySocialPostComment(context,commentPostId,replyToCommentId,commentDraft)}; if(r.ok){commentDraft="";replyToCommentId="";val refreshed=withContext(Dispatchers.IO){ApiClient.socialPostComments(context,commentPostId)};if(refreshed.ok)comments=JSONArray(refreshed.body)}else status="تعذر نشر التعليق أو الرد." }}) { Text("نشر") }},dismissButton={TextButton(onClick={commentPostId="";replyToCommentId=""}){Text("إغلاق")}})
}

@Composable
private fun CategoryTile(modifier: Modifier, title: String, emoji: String, description: String, onClick: () -> Unit) {
    Card(modifier.clickable(onClick = onClick), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(emoji, fontSize = 34.sp)
            Spacer(Modifier.height(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun FeatureList(language: String, features: List<String>) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) { items(features) { feature -> Card(Modifier.fillMaxWidth()) { Text(feature, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge) } } }
}

@Composable
private fun iconFor(screen: Screen) = when (screen) {
    Screen.HOME -> Icons.Default.Home
    Screen.FOLLOWING -> Icons.Default.People
    Screen.SEARCH -> Icons.Default.Search
    Screen.STORES -> Icons.Default.Store
    Screen.ORDERS -> Icons.Default.ReceiptLong
    Screen.PROFILE -> Icons.Default.Person
    Screen.REELS -> Icons.Default.PlayCircle
    Screen.COMMERCE_TOOLS -> Icons.Default.Explore
    Screen.ADVANCED_SERVICES -> Icons.Default.Build
    Screen.CHATS -> Icons.Default.Chat
    else -> Icons.Default.Menu
}
