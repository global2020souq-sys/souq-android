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
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.animation.animateContentSize
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
    // Navigation state survives configuration changes (rotation) and process recreation.
    // A saved encrypted session puts the person straight into the app instead of the welcome screen.
    var screen by rememberSaveable { mutableStateOf(if (ApiClient.hasSession(appContext)) Screen.HOME else Screen.WELCOME) }
    val backStack = rememberSaveable(
        saver = Saver<androidx.compose.runtime.snapshots.SnapshotStateList<Screen>, ArrayList<Screen>>(
            save = { ArrayList(it) },
            restore = { saved -> mutableStateListOf<Screen>().apply { addAll(saved) } }
        )
    ) { mutableStateListOf<Screen>() }
    val logoutScope = rememberCoroutineScope()
    fun navigateTo(target: Screen) {
        if (target == screen) return
        when {
            target == Screen.WELCOME || target == Screen.LOGIN || target == Screen.REGISTER || target == Screen.HOME -> backStack.clear()
            target == Screen.STORES || target == Screen.REELS || target == Screen.CHATS || target == Screen.PROFILE -> { backStack.clear(); backStack.add(Screen.HOME) }
            else -> backStack.add(screen)
        }
        screen = target
    }
    fun navigateBack() { screen = if (backStack.isNotEmpty()) backStack.removeAt(backStack.lastIndex) else Screen.HOME }
    var loggingOut by remember { mutableStateOf(false) }
    fun performLogout() {
        if (loggingOut) return
        loggingOut = true
        logoutScope.launch {
            kotlinx.coroutines.withTimeoutOrNull(5000L) { withContext(Dispatchers.IO) { runCatching { ApiClient.logout(appContext) } } }
            ApiClient.clearLocalSession(appContext)
            SouqCache.clear(appContext)
            appContext.getSharedPreferences("gsq_auth_ui", android.content.Context.MODE_PRIVATE).edit().putBoolean("just_verified", false).apply()
            backStack.clear()
            screen = Screen.LOGIN
            loggingOut = false
            android.widget.Toast.makeText(appContext, uiText(language, "تم تسجيل الخروج", "Signed out", "چوویتە دەرەوە"), android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    val rtl = language != "en"
    val direction = if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    val souqColors = lightColorScheme(
        primary = Color(0xFF0E3B33), onPrimary = Color(0xFFFFFDF7),
        primaryContainer = Color(0xFFDCEFE7), onPrimaryContainer = Color(0xFF06231D),
        secondary = Color(0xFFC08A1E), onSecondary = Color(0xFF241A02),
        secondaryContainer = Color(0xFFF7E9C6), onSecondaryContainer = Color(0xFF5F430A),
        tertiary = Color(0xFF1F6F5E), onTertiary = Color(0xFFFFFDF7),
        tertiaryContainer = Color(0xFFD5EDE4), onTertiaryContainer = Color(0xFF06231D),
        background = Color(0xFFF6F4EA), onBackground = Color(0xFF0B1F1A),
        surface = Color(0xFFFFFDF6), onSurface = Color(0xFF0B1F1A),
        surfaceVariant = Color(0xFFE7EDE4), onSurfaceVariant = Color(0xFF5C6B60),
        surfaceContainerLowest = Color(0xFFFFFDF6), surfaceContainerLow = Color(0xFFFAF8EF),
        surfaceContainer = Color(0xFFF6F4EA), surfaceContainerHigh = Color(0xFFE7EDE4), surfaceContainerHighest = Color(0xFFFFFDF6),
        outline = Color(0xFFA8B5A8), outlineVariant = Color(0xFFDCE4DA)
    )
    val souqDarkColors = darkColorScheme(
        primary = Color(0xFFE9C46A), onPrimary = Color(0xFF241A02),
        primaryContainer = Color(0xFF3D2F0A), onPrimaryContainer = Color(0xFFF7E9C6),
        secondary = Color(0xFF7FD8BC), onSecondary = Color(0xFF04211A),
        secondaryContainer = Color(0xFF14453A), onSecondaryContainer = Color(0xFFD7F3E9),
        tertiary = Color(0xFFD6C7A8), onTertiary = Color(0xFF0B1F1A),
        tertiaryContainer = Color(0xFF1D4A40), onTertiaryContainer = Color(0xFFF5F1E6),
        background = Color(0xFF0A1411), onBackground = Color(0xFFF5F1E6),
        surface = Color(0xFF10201B), onSurface = Color(0xFFF5F1E6),
        surfaceVariant = Color(0xFF1B332C), onSurfaceVariant = Color(0xFFA9BCB0),
        outline = Color(0xFF6E837A), outlineVariant = Color(0xFF24382F)
    )
    MaterialTheme(
        colorScheme = if (darkMode) souqDarkColors else souqColors,
        shapes = SouqShapes,
        typography = SouqTypography
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides direction) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                BackHandler(enabled = screen == Screen.FORGOT_PASSWORD || screen == Screen.APPEAL) { screen = Screen.LOGIN }
                if (screen == Screen.WELCOME) {
                    WelcomeScreen(language, onNavigate = { navigateTo(it) }, onLanguage = { language = it; appPrefs.edit().putString("language", it).apply() })
                } else if (screen == Screen.LOGIN || screen == Screen.REGISTER) {
                    AuthScreen(screen, language, onNavigate = { navigateTo(it) }, onLanguage = { language = it; appPrefs.edit().putString("language", it).apply() })
                } else if (screen == Screen.FORGOT_PASSWORD) {
                    ForgotPasswordScreen(language, onBack = { screen = Screen.LOGIN })
                } else if (screen == Screen.PASSWORD_CHANGE) {
                    PasswordChangeScreen(language, onComplete = { screen = Screen.HOME })
                } else if (screen == Screen.APPEAL) {
                    AccountAppealScreen(onBack = { screen = Screen.LOGIN })
                } else {
                    MarketShell(screen, language, onNavigate = { navigateTo(it) }, onBack = { navigateBack() }, onLogout = { performLogout() }, onLanguage = { language = it; appPrefs.edit().putString("language", it).apply() }, darkMode = darkMode, onDarkModeChange = { darkMode = it; appPrefs.edit().putBoolean("dark_mode", it).apply() })
                }
                if (loggingOut) Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(onClick = {}), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(color = Color.White)
                        Text(uiText(language, "جارٍ تسجيل الخروج…", "Signing out…", "دەچیتە دەرەوە…"), color = Color.White, fontWeight = FontWeight.Bold)
                    }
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
    var message by remember { mutableStateOf("") }
    var success by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val score = passwordStrength(next)
    val matches = confirm.isNotEmpty() && confirm == next
    val canSubmit = !busy && current.isNotBlank() && next.length >= 12 && matches

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp))) {
            SouqGradientHero(
                title = uiText(language, "تحديث كلمة المرور", "Update your password", "نوێکردنەوەی وشەی نهێنی"),
                subtitle = uiText(
                    language,
                    "لأمان حسابك، يُنصح بتغيير كلمة المرور كل 90 يوماً.",
                    "For your security, change your password every 90 days.",
                    "بۆ پاراستنی هەژمارەکەت، وشەی نهێنی هەر ٩٠ ڕۆژ بگۆڕە."
                ),
                eyebrow = uiText(language, "الأمان", "SECURITY", "ئاسایش"),
                showLogo = false
            ) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.12f)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Lock, null, tint = SouqPalette.Copper, modifier = Modifier.size(18.dp))
                    Text(
                        uiText(
                            language,
                            "أدخل كلمة المرور الحالية أولاً ثم اختر كلمة مرور جديدة قوية.",
                            "Enter your current password first, then choose a strong new one.",
                            "سەرەتا وشەی نهێنی ئێستا بنووسە، پاشان یەکێکی بەهێز هەڵبژێرە."
                        ),
                        color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }

        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SouqTextField(
                    value = current,
                    onValueChange = { current = it; message = "" },
                    label = uiText(language, "كلمة المرور الحالية", "Current password", "وشەی نهێنی ئێستا"),
                    leadingIcon = Icons.Default.Lock,
                    isPassword = true,
                    imeAction = androidx.compose.ui.text.input.ImeAction.Next
                )
                SouqTextField(
                    value = next,
                    onValueChange = { next = it; message = "" },
                    label = uiText(language, "كلمة المرور الجديدة", "New password", "وشەی نهێنی نوێ"),
                    leadingIcon = Icons.Default.Key,
                    isPassword = true,
                    state = if (next.isEmpty()) null else score >= 3,
                    imeAction = androidx.compose.ui.text.input.ImeAction.Next
                )
                SouqPasswordMeter(
                    score = score,
                    caption = when {
                        next.isEmpty() -> uiText(language, "استخدم 12 حرفاً على الأقل مع أرقام ورموز.", "Use at least 12 characters with numbers and symbols.", "لانیکەم ١٢ پیت لەگەڵ ژمارە و هێما بەکاربهێنە.")
                        score <= 1 -> uiText(language, "ضعيفة جداً", "Very weak", "زۆر لاواز")
                        score == 2 -> uiText(language, "ضعيفة", "Weak", "لاواز")
                        score == 3 -> uiText(language, "جيدة", "Good", "باش")
                        else -> uiText(language, "قوية", "Strong", "بەهێز")
                    }
                )
                SouqTextField(
                    value = confirm,
                    onValueChange = { confirm = it; message = "" },
                    label = uiText(language, "تأكيد كلمة المرور الجديدة", "Confirm new password", "دووپاتکردنەوەی وشەی نهێنی نوێ"),
                    leadingIcon = Icons.Default.LockReset,
                    isPassword = true,
                    state = if (confirm.isEmpty()) null else matches,
                    supportingText = if (confirm.isNotEmpty() && !matches) uiText(language, "كلمتا المرور غير متطابقتين", "Passwords do not match", "وشەکان وەک یەک نین") else null,
                    imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                    onDone = {
                        if (canSubmit) scope.launch {
                            busy = true
                            val r = withContext(Dispatchers.IO) { ApiClient.changePassword(context, current, next) }
                            busy = false
                            if (r.ok) {
                                success = true
                                message = uiText(language, "تم تغيير كلمة المرور بنجاح.", "Password changed successfully.", "وشەی نهێنی بە سەرکەوتوویی گۆڕدرا.")
                                onComplete()
                            } else {
                                success = false
                                message = uiText(
                                    language,
                                    "تعذر تغيير كلمة المرور (${r.status}). تأكد من كلمة المرور الحالية.",
                                    "Could not change the password (${r.status}). Check your current password.",
                                    "نەتوانرا وشەی نهێنی بگۆڕدرێت (${r.status}). وشەی نهێنی ئێستا بپشکنە."
                                )
                            }
                        }
                    }
                )
                SouqPrimaryButton(
                    label = uiText(language, "تغيير كلمة المرور", "Change password", "گۆڕینی وشەی نهێنی"),
                    onClick = {
                        scope.launch {
                            busy = true
                            val r = withContext(Dispatchers.IO) { ApiClient.changePassword(context, current, next) }
                            busy = false
                            if (r.ok) {
                                success = true
                                message = uiText(language, "تم تغيير كلمة المرور بنجاح.", "Password changed successfully.", "وشەی نهێنی بە سەرکەوتوویی گۆڕدرا.")
                                onComplete()
                            } else {
                                success = false
                                message = uiText(
                                    language,
                                    "تعذر تغيير كلمة المرور (${r.status}). تأكد من كلمة المرور الحالية.",
                                    "Could not change the password (${r.status}). Check your current password.",
                                    "نەتوانرا وشەی نهێنی بگۆڕدرێت (${r.status}). وشەی نهێنی ئێستا بپشکنە."
                                )
                            }
                        }
                    },
                    enabled = canSubmit,
                    loading = busy,
                    icon = Icons.Default.LockReset
                )
                SouqStatusStrip(message = message, success = success, modifier = Modifier.animateContentSize())
            }
        }
        SouqTrustRow(
            items = listOf(
                uiText(language, "تشفير كامل", "End-to-end encrypted", "شفری تەواو"),
                uiText(language, "لا نشارك بياناتك", "We never share your data", "داتاکانت هاوبەش ناکەین"),
                uiText(language, "دعم 24/7", "24/7 support", "پشتگیری ٢٤/٧")
            )
        )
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

/** Cleans a server string: "null", blank or whitespace becomes an empty string. */
internal fun souqCleanText(raw: String?): String =
    raw?.takeIf { it.isNotBlank() && it != "null" }?.trim().orEmpty()

/**
 * The backend sends the birth date in more than one shape ("2000-10-10", "[2000,10,10]",
 * "[2000,284]" = year + day of year). Normalize everything to yyyy-MM-dd, or "" if unusable.
 */
internal fun souqNormalizeBirthDate(raw: String?): String {
    val value = souqCleanText(raw)
    if (value.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) return value
    val numbers = Regex("\\d+").findAll(value).mapNotNull { it.value.toIntOrNull() }.toList()
    return when {
        numbers.size >= 3 && numbers[0] in 1920..2100 && numbers[1] in 1..12 && numbers[2] in 1..31 ->
            String.format("%04d-%02d-%02d", numbers[0], numbers[1], numbers[2])
        numbers.size == 2 && numbers[0] in 1920..2100 && numbers[1] in 1..366 ->
            try { java.time.Year.of(numbers[0]).atDay(numbers[1]).toString() } catch (_: Exception) { "" }
        else -> ""
    }
}

@Composable
private fun ProfileScreen(language: String, isMerchant: Boolean, onNavigate: (Screen) -> Unit) {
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
    var profileTab by remember { mutableStateOf(0) }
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
                            if (path.isNotBlank()) { avatarMediaId = uploadedId; avatarPreviewUrl = ApiClient.mediaDownloadUrl(context, path); status = "تم رفع الصورة؛ احفظ الملف لتثبيتها." }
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
            profileUserId=souqCleanText(p.optString("user_id")); username=souqCleanText(p.optString("username")); publicLookupUsername=username; displayName=souqCleanText(p.optString("display_name")); bio=souqCleanText(p.optString("bio")); birthDate=souqNormalizeBirthDate(p.optString("birth_date"))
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
        if (status.isNotBlank()) item {
            Text(status, Modifier.fillMaxWidth().background(SouqPalette.Petrol.copy(alpha = 0.08f), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp), style = MaterialTheme.typography.bodySmall, color = SouqPalette.PetrolSoft)
        }
        // Instagram-style flat header in the app's own emerald + gold identity.
        item {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(84.dp).clickable(enabled = !loading) { avatarPicker.launch("image/*") }, contentAlignment = Alignment.Center) {
                        Box(Modifier.fillMaxSize().background(Brush.sweepGradient(listOf(SouqPalette.Copper, SouqPalette.PetrolSoft, Color(0xFFB07D1F), SouqPalette.Copper)), CircleShape))
                        Box(Modifier.fillMaxSize().padding(3.dp).background(MaterialTheme.colorScheme.surface, CircleShape))
                        if (avatarPreviewUrl != null) AsyncImage(model=avatarPreviewUrl,contentDescription="صورة الملف الشخصي",modifier=Modifier.fillMaxSize().padding(5.dp).clip(CircleShape),contentScale=ContentScale.Crop)
                        else Box(Modifier.fillMaxSize().padding(5.dp).clip(CircleShape).background(SouqPalette.Petrol.copy(alpha = 0.10f)),contentAlignment=Alignment.Center) { Icon(Icons.Default.Person, null, modifier=Modifier.size(34.dp), tint=SouqPalette.PetrolSoft) }
                        Box(Modifier.align(Alignment.BottomEnd).size(24.dp).clip(CircleShape).background(SouqPalette.Copper).border(2.dp, MaterialTheme.colorScheme.surface, CircleShape), contentAlignment=Alignment.Center) { Icon(Icons.Default.AddAPhoto, null, modifier=Modifier.size(13.dp), tint=Color(0xFF071D18)) }
                    }
                    Spacer(Modifier.width(12.dp))
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceEvenly) {
                        ProfileHeaderStat(profilePostCount, uiText(language,"منشورات","Posts","بابەتەکان"))
                        ProfileHeaderStat(profileFollowerCount, uiText(language,"متابعون","Followers","شوێنکەوتووان"), enabled = profileUserId.isNotBlank() && !loading) {
                            scope.launch {
                                loading = true
                                val result = withContext(Dispatchers.IO) { ApiClient.userFollowList(context, profileUserId, "followers") }
                                loading = false
                                if (result.ok) try { ownFollowList = JSONArray(result.body); ownFollowListTitle = "المتابعون" } catch (_: Exception) { status = "استجابة قائمة المتابعين غير صالحة." } else status = "تعذر تحميل المتابعين (${result.status})."
                            }
                        }
                        ProfileHeaderStat(profileFollowingCount, uiText(language,"يتابع","Following","شوێنکەوتووانە"), enabled = profileUserId.isNotBlank() && !loading) {
                            scope.launch {
                                loading = true
                                val result = withContext(Dispatchers.IO) { ApiClient.userFollowList(context, profileUserId, "following") }
                                loading = false
                                if (result.ok) try { ownFollowList = JSONArray(result.body); ownFollowListTitle = "الحسابات التي تتابعها" } catch (_: Exception) { status = "استجابة قائمة المتابَعين غير صالحة." } else status = "تعذر تحميل الحسابات التي تتابعها (${result.status})."
                            }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(displayName.ifBlank { username.ifBlank { "GLOBAL SOUQ" } }, style=MaterialTheme.typography.titleMedium, fontWeight=FontWeight.Bold, color=MaterialTheme.colorScheme.onSurface, maxLines=1, overflow=TextOverflow.Ellipsis)
                        if (isMerchant) Box(Modifier.clip(RoundedCornerShape(50)).background(SouqPalette.Copper.copy(alpha = 0.16f)).border(1.dp, SouqPalette.Copper.copy(alpha = 0.5f), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp)) {
                            Text(uiText(language,"تاجر موثوق","Verified merchant","فرۆشیاری پشتڕاستکراو"), color=Color(0xFF8A6212), style=MaterialTheme.typography.labelSmall, fontWeight=FontWeight.Bold)
                        }
                    }
                    Text("@${username.ifBlank { "username" }}", color=SouqPalette.Muted, style=MaterialTheme.typography.bodySmall, fontWeight=FontWeight.SemiBold)
                    if (bio.isNotBlank()) Text(bio, style=MaterialTheme.typography.bodySmall, color=MaterialTheme.colorScheme.onSurface, maxLines=4)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick={ avatarPicker.launch("image/*") }, enabled=!loading, modifier=Modifier.weight(1f).height(44.dp), shape=RoundedCornerShape(12.dp)) {
                        Icon(Icons.Default.AddAPhoto, null, modifier=Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text(uiText(language,"تغيير الصورة","Change photo","گۆڕینی وێنە"), fontWeight=FontWeight.SemiBold, style=MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(onClick={ val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager; clipboard.setPrimaryClip(android.content.ClipData.newPlainText("profile", "@${username.ifBlank { "username" }}")); status = "تم نسخ اسم المستخدم، شاركه ليتوصلك المتابعات." }, modifier=Modifier.weight(1f).height(44.dp), shape=RoundedCornerShape(12.dp)) {
                        Icon(Icons.Default.Share, null, modifier=Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text(uiText(language,"مشاركة الملف","Share profile","پرۆفایل بڵاو بکە"), fontWeight=FontWeight.SemiBold, style=MaterialTheme.typography.labelLarge)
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
        // Instagram-style content tabs, in the app's own identity: Posts and Reels with live counts.
        // Instagram-style icon tabs: grid for posts, reels icon for Reels, full-width underline.
        item {
            Column {
                Row(Modifier.fillMaxWidth()) {
                    listOf(Icons.Default.GridOn to 0, SouqIcons.Reels to 1).forEach { (tabIcon, tabIndex) ->
                        Box(Modifier.weight(1f).clickable { profileTab = tabIndex }.padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                            Icon(tabIcon, null, tint = if (profileTab == tabIndex) SouqPalette.Petrol else SouqPalette.Muted, modifier = Modifier.size(22.dp))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().height(2.dp)) {
                    Box(Modifier.weight(1f).background(if (profileTab == 0) SouqPalette.Petrol else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)))
                    Box(Modifier.weight(1f).background(if (profileTab == 1) SouqPalette.Petrol else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)))
                }
            }
        }
        ownPublicSnapshot?.let { snapshot ->
            val ownPosts = snapshot.optJSONArray("posts") ?: JSONArray()
            val ownReels = snapshot.optJSONArray("reels") ?: JSONArray()
            if (profileTab == 0) {
                if (ownPosts.length() == 0) item {
                    ProfileGridEmpty(
                        uiText(language,"لا منشورات بعد","No posts yet","هێشتا بابەت نییە"),
                        uiText(language,"شارك أول منشور ليظهر هنا في شبكة ملفك الشخصي.","Share your first post and it will appear in your profile grid.","یەکەم بابەتت بڵاو بکەوە بۆ ئەوەی لێرە دەربکەوێت."),
                        uiText(language,"إنشاء منشور","Create post","بابەتێک دروست بکە"),
                        Icons.Default.CameraAlt
                    ) { onNavigate(Screen.SOCIAL) }
                } else (0 until ownPosts.length()).chunked(3).forEach { rowIndexes ->
                    item(key = "own_posts_${rowIndexes.first()}") {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            rowIndexes.forEach { index -> ProfilePostCell(ownPosts.optJSONObject(index) ?: JSONObject(), Modifier.weight(1f)) { onNavigate(Screen.SOCIAL) } }
                            repeat(3 - rowIndexes.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            } else {
                if (ownReels.length() == 0) item {
                    ProfileGridEmpty(
                        uiText(language,"لا مقاطع Reels بعد","No Reels yet","هێشتا ڤیدیۆ نییە"),
                        uiText(language,"انشر أول مقطع ليظهر هنا في شبكة Reels.","Publish your first Reel and it will appear in your Reels grid.","یەکەم ڤیدیۆت بڵاو بکەوە بۆ ئەوەی لێرە دەربکەوێت."),
                        uiText(language,"إنشاء Reel","Create Reel","ڤیدیۆیەک دروست بکە"),
                        SouqIcons.Reels
                    ) { onNavigate(Screen.REELS) }
                } else (0 until ownReels.length()).chunked(3).forEach { rowIndexes ->
                    item(key = "own_reels_${rowIndexes.first()}") {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            rowIndexes.forEach { index -> ProfileReelCell(ownReels.optJSONObject(index) ?: JSONObject(), Modifier.weight(1f)) { onNavigate(Screen.REELS) } }
                            repeat(3 - rowIndexes.size) { Spacer(Modifier.weight(1f)) }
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
                            Column(Modifier.weight(1f)) { Text(souqCleanText(person.optString("display_name")).ifBlank { souqCleanText(person.optString("username")) }, fontWeight = FontWeight.Medium); Text("@${souqCleanText(person.optString("username"))}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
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
        item { SouqSectionBar(title=uiText(language,"طلبات المتابعة","Follow requests","داواکارییەکانی شوێنکەوتن"), subtitle=uiText(language,"راجع الحسابات التي تريد متابعة ملفك الخاص.","Review accounts that want to follow you.","پێداچوونەوە بۆ ئەو هەژمانەی دەتەوێت شوێنت بکەون.")) }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(uiText(language,"طلبات في الانتظار","Pending requests","داواکاری چاوەڕوان"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
        item { SouqSectionBar(title=uiText(language,"تعديل الهوية","Edit your identity","دەستکاریکردنی ناسنامە"), subtitle=uiText(language,"اسمك وصورتك ومكانك كما يراها الآخرون.","Your name, photo and location as others see them.","ناو و وێنە و شوێنت وەک ئەوانی تر دەیبینن.")) }
        item {
            Card(Modifier.fillMaxWidth(), shape=RoundedCornerShape(22.dp), colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface), elevation=CardDefaults.cardElevation(defaultElevation=1.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(username,{username=it},label={Text(uiText(language,"اسم المستخدم","Username","ناوی بەکارهێنەر"))},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(14.dp),singleLine=true,leadingIcon={Icon(Icons.Default.AlternateEmail,null)})
                    OutlinedTextField(displayName,{displayName=it},label={Text(uiText(language,"الاسم","Display name","ناوی پیشاندان"))},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(14.dp),singleLine=true,leadingIcon={Icon(Icons.Default.Badge,null)})
                    OutlinedTextField(bio,{bio=it},label={Text(uiText(language,"السيرة الذاتية","Bio","دەربارەی من"))},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(14.dp),minLines=3,leadingIcon={Icon(Icons.Default.Notes,null)})
                    SouqDateField(birthDate,{birthDate=it},uiText(language,"تاريخ الميلاد","Birth date","بەرواری لەدایکبوون"),Modifier.fillMaxWidth(),supportingText="لا يمكن تغيير تاريخ الميلاد بعد تأكيده إلا عبر الدعم",readOnly=birthDate.isNotBlank(),yearRange=1920..(java.time.Year.now().value-14),initialYearMillis=946684800000L)
                    Box { OutlinedButton(onClick={countryMenu=true},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(14.dp)) { Icon(Icons.Default.Public,null); Spacer(Modifier.width(8.dp)); Text(if(countryLabel.isBlank()) uiText(language,"اختر الدولة","Choose country","وڵانت هەڵبژێرە") else countryLabel) }; DropdownMenu(expanded=countryMenu,onDismissRequest={countryMenu=false}) { countries.forEach { (id,label) -> DropdownMenuItem(text={Text(label)},onClick={ countryId=id; countryLabel=label; cityId=""; cityLabel=""; countryMenu=false; scope.launch { val r=withContext(Dispatchers.IO){ApiClient.cities(context,id)}; if(r.ok) try { val a=JSONObject(r.body).optJSONArray("data") ?: JSONArray(); cities=(0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { it.optString("id") to (it.optJSONObject("names")?.optString(language)?.takeIf { it.isNotBlank() } ?: it.optJSONObject("names")?.optString("en").orEmpty()) } } } catch (_:Exception){} } }) } } }
                    Box { OutlinedButton(onClick={cityMenu=true},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(14.dp),enabled=countryId.isNotBlank()) { Icon(Icons.Default.LocationCity,null); Spacer(Modifier.width(8.dp)); Text(if(cityLabel.isBlank()) uiText(language,"اختر المدينة / المنطقة","Choose city / region","شار ی ناوچە هەڵبژێرە") else cityLabel) }; DropdownMenu(expanded=cityMenu,onDismissRequest={cityMenu=false}) { cities.forEach { (id,label) -> DropdownMenuItem(text={Text(label)},onClick={cityId=id;cityLabel=label;cityMenu=false}) } } }
                }
            }
        }
        item { SouqSectionBar(title=uiText(language,"روابط الحسابات","Social links","بەستەرە کۆمەڵایەتییەکان"), subtitle=uiText(language,"اربط حساباتك ليظهر زر متابعة واحد في ملفك.","Link your accounts so one button shows on your profile.","هەژمەکانت ببەستەوە بۆ ئەوەی دوگمەیەک لە پرۆفایلت دەربکەوێت.")) }
        item {
            Card(Modifier.fillMaxWidth(), shape=RoundedCornerShape(22.dp), colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface), elevation=CardDefaults.cardElevation(defaultElevation=1.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(instagram,{instagram=it},label={Text("Instagram URL")},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(14.dp),singleLine=true,leadingIcon={Icon(Icons.Default.PhotoCamera,null)})
                    OutlinedTextField(tiktok,{tiktok=it},label={Text("TikTok URL")},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(14.dp),singleLine=true,leadingIcon={Icon(Icons.Default.MusicVideo,null)})
                    OutlinedTextField(facebook,{facebook=it},label={Text("Facebook URL")},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(14.dp),singleLine=true,leadingIcon={Icon(Icons.Default.Groups,null)})
                    OutlinedTextField(youtube,{youtube=it},label={Text("YouTube URL")},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(14.dp),singleLine=true,leadingIcon={Icon(Icons.Default.PlayCircle,null)})
                    OutlinedTextField(website,{website=it},label={Text("Website URL")},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(14.dp),singleLine=true,leadingIcon={Icon(Icons.Default.Language,null)})
                    OutlinedTextField(otherLink,{otherLink=it},label={Text(uiText(language,"رابط اجتماعي إضافي HTTPS","Additional social URL (HTTPS)","بەستەری کۆمەڵایەتی زیادە HTTPS"))},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(14.dp),singleLine=true,leadingIcon={Icon(Icons.Default.Link,null)})
                    Text(uiText(language,"يمكن ربط Instagram وTikTok وFacebook وYouTube وموقعك ورابط إضافي. يجب أن تبدأ الروابط بـ HTTPS.","Connect Instagram, TikTok, Facebook, YouTube, your website and one extra link. All links must use HTTPS.","دەتوانیت Instagram وTikTok وFacebook وYouTube و ماڵپەڕ و بەستەرێکی تر ببەستیتەوە. هەموو بەستەرەکان دەبێت HTTPS بن."),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item { Button(enabled=!loading && ProfileSettingsValidation.isValidUsername(username) && ProfileSettingsValidation.isValidDisplayName(displayName) && (birthDate.isBlank() || birthDate.length==10) && ProfileSettingsValidation.isValidBio(bio),onClick={
            val linkValues = listOf("instagram" to instagram,"tiktok" to tiktok,"facebook" to facebook,"youtube" to youtube,"website" to website,"other" to otherLink)
            val invalidLink = linkValues.firstOrNull { (_, value) -> value.isNotBlank() && !ProfileSettingsValidation.isValidSocialUrl(value) }
            if (invalidLink != null) { status = "الرابط ${invalidLink.first} غير صالح. استخدم رابط HTTPS كاملاً بدون مسافات." }
            else {
                val links=JSONObject(); linkValues.filter { it.second.isNotBlank() }.forEach { (k,v) -> links.put(k,JSONObject().put("url",v.trim())) }
                val payload=JSONObject().put("username",username.trim()).put("display_name",if(displayName.isBlank()) JSONObject.NULL else displayName.trim()).put("bio",bio.trim()).put("birth_date",if(birthDate.isBlank()) JSONObject.NULL else birthDate).put("preferred_language",language).put("country_id",if(countryId.isBlank()) JSONObject.NULL else countryId).put("city_id",if(cityId.isBlank()) JSONObject.NULL else cityId).put("avatar_media_id",if(avatarMediaId.isBlank()) JSONObject.NULL else avatarMediaId).put("links",links)
                scope.launch { loading=true; try { val r=withContext(Dispatchers.IO){ApiClient.updateProfile(context,payload)}; if(r.ok) { publicLookupUsername=username.trim(); val refreshed=withContext(Dispatchers.IO){ApiClient.publicProfile(context,username.trim())}; if(refreshed.ok) try { val snapshot=JSONObject(refreshed.body); ownPublicSnapshot=snapshot; profilePostCount=snapshot.optInt("posts_count").toString(); profileReelCount=snapshot.optInt("reels_count").toString(); profileFollowerCount=snapshot.optInt("followers_count").toString(); profileFollowingCount=snapshot.optInt("following_count").toString() } catch (_:Exception) { }; status="تم حفظ الملف الشخصي وتحديث معاينة المنشورات والمتابعين." } else status="فشل الحفظ (${r.status}). تحقق من البيانات وحاول مجدداً." } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled } catch (_:Exception) { status="تعذر الاتصال بالخادم لحفظ الملف الشخصي." } finally { loading=false } }
            }
        },modifier=Modifier.fillMaxWidth().height(52.dp),shape=RoundedCornerShape(16.dp),colors=ButtonDefaults.buttonColors(containerColor=SouqPalette.Copper,contentColor=Color(0xFF071D18))) { Icon(Icons.Default.SaveAs,null); Spacer(Modifier.width(8.dp)); Text(if(loading) uiText(language,"جارٍ الحفظ…","Saving…","پاشەکەوت دەکرێت…") else uiText(language,"حفظ التعديلات","Save changes","گۆڕانکارییەکان پاشەکەوت بکە"),fontWeight=FontWeight.Bold) } }
        item { SouqSectionBar(title=uiText(language,"عرض صفحة عامة","Preview a public profile","پیشاندانی پرۆفایلی گشتی"), subtitle=uiText(language,"اكتب اسم مستخدم لعرض صفحته كما يراها الزوار.","Type a username to see their page as visitors do.","ناوی بەکارهێنەرێک بنووسە بۆ بینینی پەڕەکەی.")) }
        item { OutlinedTextField(publicLookupUsername,{publicLookupUsername=it},label={Text(uiText(language,"اسم المستخدم للحساب","Profile username","ناوی بەکارهێنەری پرۆفایل"))},modifier=Modifier.fillMaxWidth()) }
        item { Button(enabled=!loading && publicLookupUsername.isNotBlank(),onClick={ scope.launch { loading=true; val r=withContext(Dispatchers.IO){ApiClient.publicProfile(context,publicLookupUsername.trim())}; loading=false; if(r.ok) try { publicProfile=JSONObject(r.body); publicStatus="تم تحميل الصفحة العامة."; val avatarPath=publicProfile?.optString("avatar_download_url").orEmpty(); val fallbackAvatar=publicProfile?.optString("avatar_url").orEmpty(); if(avatarPath.isNotBlank()) publicProfile?.put("_avatar_url",if(avatarPath.startsWith("https://") || avatarPath.startsWith("http://")) avatarPath else ApiClient.baseUrl(context)+avatarPath) else if(fallbackAvatar.startsWith("https://")) publicProfile?.put("_avatar_url",fallbackAvatar) } catch (_:Exception) { publicStatus="تعذر قراءة بيانات الصفحة العامة." } else { publicProfile=null; publicStatus="الصفحة غير متاحة أو الحساب خاص." } } },modifier=Modifier.fillMaxWidth()) { Text(uiText(language,"عرض الصفحة العامة","View public profile","پرۆفایلی گشتی ببینە")) } }
        publicProfile?.let { p ->
            item {
                Card(Modifier.fillMaxWidth(), shape=RoundedCornerShape(24.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement=Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            p.optString("_avatar_url").takeIf { it.isNotBlank() }?.let { AsyncImage(model=it,contentDescription="الصورة العامة",modifier=Modifier.size(82.dp).background(MaterialTheme.colorScheme.surfaceVariant,RoundedCornerShape(50.dp)),contentScale=ContentScale.Crop) }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) { Text(souqCleanText(p.optString("display_name")).ifBlank { souqCleanText(p.optString("username")) },style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold); Text("@${souqCleanText(p.optString("username"))}",color=MaterialTheme.colorScheme.onSurfaceVariant); Text(souqCleanText(p.optString("bio")),style=MaterialTheme.typography.bodySmall) }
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
            publicFollowList?.let { list -> item { Text(publicFollowListTitle,fontWeight=FontWeight.Bold); if(list.length()==0) Text("القائمة فارغة أو غير متاحة بسبب الخصوصية.") else (0 until list.length()).forEach { idx -> val person=list.optJSONObject(idx) ?: JSONObject(); Text("${souqCleanText(person.optString("display_name")).ifBlank { souqCleanText(person.optString("username")) }}  @${souqCleanText(person.optString("username"))}",modifier=Modifier.padding(vertical=3.dp)) } } }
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
            item { Text("المنشورات العامة",fontWeight=FontWeight.Bold); val posts=p.optJSONArray("posts") ?: JSONArray(); if(posts.length()==0) Text("لا توجد منشورات عامة.") else (0 until posts.length()).forEach { i -> val post=posts.optJSONObject(i) ?: JSONObject(); Column(Modifier.fillMaxWidth().padding(vertical=6.dp)) { Text(souqCleanText(post.optString("body"))); val media=post.optJSONArray("media") ?: JSONArray(); (0 until media.length()).forEach { mediaIndex -> SocialMediaImage(media.optString(mediaIndex)) } } } }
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
    var logoVisible by remember { mutableStateOf(false) }
    val logoScale by animateFloatAsState(
        targetValue = if (logoVisible) 1f else 0.84f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 170f),
        label = "welcome-logo-scale"
    )
    LaunchedEffect(Unit) { logoVisible = true }
    // Slow breathing copper halo behind the brand mark.
    val glowPulse by rememberInfiniteTransition(label = "welcome-glow").animateFloat(
        initialValue = 0.13f,
        targetValue = 0.28f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
        label = "welcome-glow-alpha"
    )
    val circle = androidx.compose.foundation.shape.CircleShape
    val slides = listOf(
        Triple(SouqIcons.Store, uiText(language, "تسوّق من متاجر موثوقة", "Shop from trusted stores", "لە فرۆشگای متمانەپێکراو بکڕە"), uiText(language, "اكتشف منتجات من تجار حول العالم بأسعار واضحة.", "Discover products from sellers around the world.", "بەرهەم لە فرۆشیارانی هەموو جیهان بدۆزەرەوە.")),
        Triple(SouqIcons.Chat, uiText(language, "تواصل مباشرة مع التاجر", "Chat directly with sellers", "راستەوخۆ لەگەڵ فرۆشیار قسە بکە"), uiText(language, "اسأل عن أي تفصيل قبل أن تشتري.", "Ask anything before you buy.", "پێش کڕین هەر پرسیارێک بکە.")),
        Triple(SouqIcons.Reels, uiText(language, "شاهد وشارك", "Watch and share", "ببینە و هاوبەش بکە"), uiText(language, "فيديوهات قصيرة ومجتمع نشط حول ما تحب.", "Short videos and a lively community around what you love.", "ڤیدیۆی کورت و کۆمەڵگایەکی چالاک."))
    )
    val pagerState = rememberPagerState(pageCount = { slides.size })
    LaunchedEffect(pagerState.currentPage) {
        delay(3800)
        pagerState.animateScrollToPage((pagerState.currentPage + 1) % slides.size)
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF05241F), SouqPalette.PetrolDeep, SouqPalette.Petrol, SouqPalette.PetrolSoft)))) {
        // Decorative field: copper discs, thin rings and a diagonal sheen.
        Box(Modifier.align(Alignment.TopEnd).offset(x = 70.dp, y = (-50).dp).size(240.dp).background(SouqPalette.Copper.copy(alpha = 0.20f), circle))
        Box(Modifier.align(Alignment.BottomStart).offset(x = (-60).dp, y = 60.dp).size(200.dp).background(Color.White.copy(alpha = 0.06f), circle))
        Box(Modifier.align(Alignment.TopStart).offset(x = (-36).dp, y = 150.dp).size(84.dp).border(2.dp, SouqPalette.Copper.copy(alpha = 0.30f), circle))
        Box(Modifier.align(Alignment.BottomEnd).offset(x = 30.dp, y = (-130).dp).size(56.dp).border(2.dp, Color.White.copy(alpha = 0.25f), circle))
        Box(
            Modifier.matchParentSize().graphicsLayer { rotationZ = -18f }
                .background(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.05f), Color.Transparent)))
        )
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                listOf("ar" to "العربية", "en" to "EN", "ku" to "کوردی").forEach { (code, label) ->
                    Box(
                        Modifier.padding(start = 6.dp).clip(RoundedCornerShape(50))
                            .background(if (language == code) SouqPalette.Copper else Color.White.copy(alpha = 0.10f))
                            .border(1.dp, if (language == code) Color.Transparent else Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                            .clickable { onLanguage(code) }.padding(horizontal = 14.dp, vertical = 7.dp)
                    ) { Text(label, color = if (language == code) SouqPalette.PetrolDeep else Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold) }
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(contentAlignment = Alignment.Center) {
                Box(Modifier.size(238.dp).background(SouqPalette.Copper.copy(alpha = glowPulse), circle))
                Box(Modifier.size(208.dp).border(1.5.dp, SouqPalette.Copper.copy(alpha = 0.45f), circle))
                SouqBrandMark(
                    modifier = Modifier
                        .size(190.dp)
                        .graphicsLayer(scaleX = logoScale, scaleY = logoScale, alpha = logoScale),
                    animated = true
                )
            }
            Spacer(Modifier.height(6.dp))
            Text("GLOBAL SOUQ", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, letterSpacing = 1.15.sp)
            Spacer(Modifier.height(8.dp))
            Box(Modifier.width(64.dp).height(3.dp).background(SouqPalette.Copper, RoundedCornerShape(8.dp)))
            androidx.compose.foundation.pager.HorizontalPager(state = pagerState, modifier = Modifier.fillMaxWidth().weight(1f)) { page ->
                val (slideIcon, slideTitle, slideText) = slides[page]
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(104.dp).background(Color.White.copy(alpha = 0.10f), circle)
                            .border(1.dp, Color.White.copy(alpha = 0.18f), circle),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(Modifier.size(76.dp).background(Brush.linearGradient(listOf(SouqPalette.Copper, Color(0xFFF2CC7B))), circle), contentAlignment = Alignment.Center) {
                            Icon(slideIcon, contentDescription = null, tint = SouqPalette.PetrolDeep, modifier = Modifier.size(38.dp))
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Text(slideTitle, style = MaterialTheme.typography.headlineSmall, color = Color.White, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    Text(slideText, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.8f), lineHeight = 26.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                repeat(slides.size) { index ->
                    val selected = pagerState.currentPage == index
                    Box(Modifier.padding(horizontal = 3.dp).height(8.dp).width(if (selected) 26.dp else 8.dp).background(if (selected) SouqPalette.Copper else Color.White.copy(alpha = 0.35f), RoundedCornerShape(50)))
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(
                "GLOBAL SOUQ  ·  v${BuildConfig.VERSION_NAME}",
                color = Color.White.copy(alpha = 0.7f),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Gold gradient CTA with a light band along its top edge.
                Box(
                    Modifier.fillMaxWidth().height(56.dp)
                        .graphicsLayer { shadowElevation = 18f; shape = RoundedCornerShape(18.dp); clip = true }
                        .clip(RoundedCornerShape(18.dp))
                        .background(Brush.linearGradient(listOf(SouqPalette.Copper, Color(0xFFF2CC7B))))
                        .clickable { onNavigate(Screen.LOGIN) },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier.fillMaxWidth().height(24.dp).align(Alignment.TopCenter)
                            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.25f), Color.Transparent)))
                    )
                    Text(uiText(language, "تسجيل الدخول", "Sign in", "چوونەژوورەوە"), color = SouqPalette.PetrolDeep, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                }
                OutlinedButton(
                    onClick = { onNavigate(Screen.REGISTER) },
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(18.dp),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, Color.White.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) { Text(uiText(language, "إنشاء حساب جديد", "Create account", "هەژمار دروست بکە"), fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
internal fun SouqBrandMark(modifier: Modifier = Modifier, showRing: Boolean = true, animated: Boolean = false) {
    SouqLogo3D(modifier = modifier, animated = animated, showTile = false)
}

private fun passwordStrength(p: String): Int {
    var score = 0
    if (p.length >= 12) score++
    if (p.any { it.isUpperCase() } && p.any { it.isLowerCase() }) score++
    if (p.any { it.isDigit() }) score++
    if (p.any { !it.isLetterOrDigit() }) score++
    return score
}

@Composable
private fun AuthScreen(screen: Screen, language: String, onNavigate: (Screen) -> Unit, onLanguage: (String) -> Unit) {
    val isLogin = screen == Screen.LOGIN
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("gsq_auth_ui", android.content.Context.MODE_PRIVATE) }
    val circle = androidx.compose.foundation.shape.CircleShape
    var identifier by remember { mutableStateOf("") }
    var contactMethod by remember { mutableStateOf("email") }
    var countryCode by remember { mutableStateOf("+966") }
    var countryMenu by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var birthDate by remember { mutableStateOf("") }
    var stage by remember { mutableIntStateOf(0) }
    var statusMessage by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var challengeId by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }
    var failedAttempts by remember { mutableIntStateOf(0) }
    var showApiSettings by remember { mutableStateOf(false) }
    var apiUrl by remember { mutableStateOf(ApiClient.baseUrl(context)) }
    var apiConnectionMessage by remember { mutableStateOf("") }
    BackHandler { if (!isLogin && challengeId.isNotBlank()) { challengeId = ""; otpCode = ""; statusMessage = "" } else if (!isLogin && stage > 0) stage-- else onNavigate(Screen.WELCOME) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val shake = remember { androidx.compose.animation.core.Animatable(0f) }
    val lastIdentifier = remember(isLogin) { prefs.getString("last_identifier", "").orEmpty() }
    LaunchedEffect(statusMessage) {
        if (statusMessage.isNotBlank() && !statusMessage.startsWith("تم")) {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            repeat(3) { shake.animateTo(10f, androidx.compose.animation.core.tween(45)); shake.animateTo(-10f, androidx.compose.animation.core.tween(45)) }
            shake.animateTo(0f, androidx.compose.animation.core.tween(45))
        }
    }
    val countries = listOf("+1" to "US/CA", "+20" to "EG", "+44" to "UK", "+49" to "DE", "+90" to "TR", "+962" to "JO", "+964" to "IQ", "+965" to "KW", "+966" to "SA", "+971" to "AE", "+972" to "PS", "+973" to "BH", "+974" to "QA", "+961" to "LB", "+963" to "SY", "+212" to "MA", "+216" to "TN", "+213" to "DZ", "+218" to "LY", "+34" to "ES", "+33" to "FR")
    LaunchedEffect(isLogin) {
        identifier = if (isLogin) prefs.getString("last_identifier", "").orEmpty() else ""
        password = ""; confirmPassword = ""; stage = 0; statusMessage = ""; challengeId = ""; otpCode = ""; failedAttempts = 0
        if (isLogin && prefs.getBoolean("just_verified", false)) {
            statusMessage = uiText(language, "تم توثيق حسابك. سجّل الدخول الآن.", "Your account is verified. Sign in now.", "هەژمارەکەت پشتڕاستکرایەوە. ئێستا بچۆ ژوورەوە.")
            prefs.edit().putBoolean("just_verified", false).apply()
        }
    }
    val title = when (language) {
        "en" -> if (isLogin) "Welcome back" else "Create your account"
        "ku" -> if (isLogin) "بەخێربێیتەوە" else "هەژمار دروست بکە"
        else -> if (isLogin) "أهلاً بعودتك" else "إنشاء حساب جديد"
    }
    val subtitle = uiText(
        language,
        if (isLogin) "سجّل الدخول بأمان لمتابعة التسوق والتواصل" else "خطوات بسيطة لتصبح جزءاً من مجتمع GLOBAL SOUQ",
        if (isLogin) "Sign in securely to keep shopping and connecting" else "A few simple steps to join the GLOBAL SOUQ community",
        if (isLogin) "بە ئارامی بچۆ ژوورەوە بۆ بەردەوامبوون لە بازاڕکردن" else "چەند هەنگاوێکی سادە بۆ بوون بە ئەندامی GLOBAL SOUQ"
    )
    val normalizedIdentifier = if (!isLogin && contactMethod == "phone") countryCode + identifier.filter { it in '0'..'9' }.trimStart('0') else identifier.trim()
    fun doLogin() {
        if (loading) return
        if (identifier.isBlank() || password.isBlank()) { statusMessage = uiText(language, "أدخل بيانات تسجيل الدخول.", "Enter your login details.", "زانیاری چوونەژوورەوە بنووسە."); return }
        scope.launch {
            loading = true
            val result = withContext(Dispatchers.IO) { ApiClient.login(context, identifier.trim(), password) }
            loading = false
            if (result.ok) {
                prefs.edit().putString("last_identifier", identifier.trim()).apply()
                statusMessage = "تم تسجيل الدخول بنجاح."
                val mustChange = try { JSONObject(result.body).optBoolean("must_change_password", false) } catch (_: Exception) { false }
                onNavigate(if (mustChange) Screen.PASSWORD_CHANGE else Screen.HOME)
            } else {
                failedAttempts++
                statusMessage = "تعذر تسجيل الدخول: ${authApiErrorMessage(result.status, result.body, language)}"
            }
        }
    }
    fun doRegister() {
        if (loading) return
        if (!isValidRegistrationPassword(password)) { statusMessage = "كلمة المرور يجب أن تكون 12–128 بايتاً، وفق متطلبات الأمان."; return }
        scope.launch {
            loading = true
            val result = withContext(Dispatchers.IO) { ApiClient.register(context, username.trim(), normalizedIdentifier, password, birthDate.trim()) }
            loading = false
            statusMessage = if (result.ok) "تم إنشاء الحساب. أدخل رمز التحقق المرسل إليك." else "تعذر إنشاء الحساب: ${authApiErrorMessage(result.status, result.body, language)}"
            if (result.ok) try { val response = JSONObject(result.body); challengeId = response.optString("challenge_id"); otpCode = response.optString("development_otp") } catch (_: Exception) { challengeId = "" }
        }
    }
    fun doVerify() {
        if (loading || otpCode.length != 6) return
        scope.launch {
            loading = true
            val purpose = if (contactMethod == "email") "verify_email" else "verify_phone"
            val verified = withContext(Dispatchers.IO) { ApiClient.verifyOtp(context, challengeId, purpose, otpCode) }
            loading = false
            statusMessage = if (verified.ok) "تم توثيق الحساب. يمكنك تسجيل الدخول الآن." else "فشل التحقق: ${authApiErrorMessage(verified.status, verified.body, language)}"
            if (verified.ok) {
                prefs.edit().putString("last_identifier", normalizedIdentifier).putBoolean("just_verified", true).apply()
                challengeId = ""; otpCode = ""
                onNavigate(Screen.LOGIN)
            }
        }
    }

    val stepLabels = listOf(
        uiText(language, "التواصل", "Contact", "پەیوەندی"),
        uiText(language, "بياناتك", "Details", "زانیاری"),
        uiText(language, "الأمان", "Security", "ئاسایش"),
        uiText(language, "التحقق", "Verify", "دڵنیابوونەوە")
    )
    val currentStep = if (!isLogin && challengeId.isNotBlank()) 3 else stage

    Column(
        Modifier.fillMaxSize()
            .background(
                // Warm brand wash at the top fading into the page background.
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.30f),
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .verticalScroll(rememberScrollState())
    ) {
        SouqGradientHero(
            title = title,
            subtitle = subtitle,
            eyebrow = "GLOBAL SOUQ",
            leading = {
                SouqHeroIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    label = uiText(language, "رجوع", "Back", "گەڕانەوە"),
                    onClick = {
                        if (!isLogin && challengeId.isNotBlank()) { challengeId = ""; otpCode = ""; statusMessage = "" }
                        else if (!isLogin && stage > 0) stage--
                        else onNavigate(Screen.WELCOME)
                    }
                )
            },
            trailing = {
                SouqHeroIconButton(
                    icon = Icons.Default.Settings,
                    label = uiText(language, "إعدادات الخادم", "Server settings", "ڕێکخستنی سێرڤەر"),
                    onClick = { apiUrl = ApiClient.baseUrl(context); apiConnectionMessage = ""; showApiSettings = true }
                )
            }
        )
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 16.dp, bottom = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SouqSegmented(
                options = listOf(
                    uiText(language, "تسجيل الدخول", "Sign in", "چوونەژوورەوە"),
                    uiText(language, "حساب جديد", "New account", "هەژماری نوێ")
                ),
                selectedIndex = if (isLogin) 0 else 1,
                onSelect = { index ->
                    val wantLogin = index == 0
                    if (wantLogin != isLogin) {
                        passwordVisible = false
                        statusMessage = ""
                        onNavigate(if (wantLogin) Screen.LOGIN else Screen.REGISTER)
                    }
                }
            )
            if (!isLogin) {
                SouqStepRail(labels = stepLabels, currentStep = currentStep)
            }
            Card(
                Modifier.fillMaxWidth().animateContentSize().graphicsLayer { translationX = shake.value },
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
                border = androidx.compose.foundation.BorderStroke(
                    1.5.dp,
                    Brush.linearGradient(listOf(Color(0xFFE9C46A), MaterialTheme.colorScheme.outlineVariant, Color(0xFFE9C46A)))
                )
            ) {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (!isLogin && challengeId.isBlank()) {
                        val stageIcon = when (stage) { 0 -> Icons.Default.AlternateEmail; 1 -> Icons.Default.PersonOutline; else -> Icons.Default.Security }
                        val stageTitle = when (stage) {
                            0 -> uiText(language, "كيف تريد التسجيل؟", "How would you like to sign up?", "چۆن دەتەوێت تۆمار بیت؟")
                            1 -> uiText(language, "بيانات الحساب", "Account details", "زانیاری هەژمار")
                            else -> uiText(language, "أنشئ كلمة مرور قوية", "Create a strong password", "وشەی نهێنییەکی بەهێز دروست بکە")
                        }
                        val stageHint = when (stage) {
                            0 -> uiText(language, "نستخدمه لتأكيد هويتك وحماية حسابك.", "We use it to verify you and protect your account.", "بۆ پشتڕاستکردنەوەی ناسنامەت و پاراستنی هەژمارەکەت بەکاری دەهێنین.")
                            1 -> uiText(language, "اختر اسماً يعرفك به الآخرون.", "Pick a name others will know you by.", "ناوێک هەڵبژێرە کە خەڵک پێی بتناسن.")
                            else -> uiText(language, "كلمة مرورك لا يراها أحد، حتى فريق GLOBAL SOUQ.", "Nobody sees your password, not even the GLOBAL SOUQ team.", "کەس وشەی نهێنیت نابینێت، تەنانەت تیمی GLOBAL SOUQیش.")
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.size(46.dp).background(MaterialTheme.colorScheme.primaryContainer, circle), contentAlignment = Alignment.Center) {
                                Icon(stageIcon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(stageTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(stageHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    if (isLogin) {
                        if (lastIdentifier.isNotBlank() && identifier == lastIdentifier && password.isEmpty()) {
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)).padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                SouqAvatarInitial(lastIdentifier.trimStart('@'), 42.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(uiText(language, "مرحباً بعودتك", "Welcome back", "بەخێربێیتەوە"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(lastIdentifier, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                }
                                TextButton(onClick = { identifier = ""; prefs.edit().remove("last_identifier").apply() }) {
                                    Text(uiText(language, "ليس أنت؟", "Not you?", "تۆ نیت؟"), style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                        val idIcon = when {
                            identifier.contains('@') -> Icons.Default.Email
                            identifier.trim().firstOrNull()?.let { it == '+' || it.isDigit() } == true -> Icons.Default.Phone
                            else -> Icons.Default.AlternateEmail
                        }
                        SouqTextField(
                            value = identifier,
                            onValueChange = { identifier = it },
                            label = uiText(language, "اسم المستخدم أو البريد أو رقم الهاتف", "Username, email or phone", "ناوی بەکارهێنەر، ئیمەیڵ یان ژمارە"),
                            leadingIcon = idIcon,
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Text,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Next
                        )
                        SouqTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = uiText(language, "كلمة المرور", "Password", "وشەی نهێنی"),
                            leadingIcon = Icons.Default.Lock,
                            isPassword = true,
                            passwordVisible = passwordVisible,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                            onDone = { doLogin() },
                            trailing = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(
                                        if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = uiText(language, "إظهار أو إخفاء كلمة المرور", "Show or hide password", "پیشاندان یان شاردنەوەی وشەی نهێنی"),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { onNavigate(Screen.FORGOT_PASSWORD) }) {
                                Text(
                                    uiText(language, "نسيت كلمة المرور؟", "Forgot password?", "وشەی نهێنیت لەبیرچووە؟"),
                                    color = if (failedAttempts >= 3) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                                    fontWeight = if (failedAttempts >= 3) FontWeight.Bold else FontWeight.Medium,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                        if (failedAttempts >= 3) {
                            SouqHintCard(
                                icon = Icons.Default.SupportAgent,
                                title = uiText(language, "تواجه صعوبة؟", "Having trouble?", "کێشەت هەیە؟"),
                                body = uiText(
                                    language,
                                    "جرّب «نسيت كلمة المرور»، أو تحقق من اتصال الخادم من أيقونة الإعدادات أعلى الشاشة.",
                                    "Try \u201cForgot password\u201d, or check the server connection from the settings icon above.",
                                    "«وشەی نهێنیت لەبیرچووە» تاقی بکەرەوە یان پەیوەندی سێرڤەر بپشکنە."
                                )
                            )
                        }
                        SouqPrimaryButton(
                            label = uiText(language, "تسجيل الدخول", "Sign in", "چوونەژوورەوە"),
                            onClick = { doLogin() },
                            enabled = identifier.isNotBlank() && password.isNotBlank(),
                            loading = loading,
                            icon = Icons.Default.Login
                        )
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                        ) {
                            Icon(Icons.Default.Lock, null, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                uiText(language, "كلمة مرورك تُخزَّن مشفّرة ولا يراها أحد.", "Your password is stored encrypted and nobody can read it.", "وشەی نهێنیت بە شێوەی کۆدکراو پارێزراوە."),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.weight(1f).height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                            Text(uiText(language, "أو", "or", "یان"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Box(Modifier.weight(1f).height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                        }
                        SouqGhostButton(
                            label = uiText(language, "إنشاء حساب جديد", "Create a new account", "هەژماری نوێ دروست بکە"),
                            onClick = { statusMessage = ""; onNavigate(Screen.REGISTER) },
                            icon = Icons.Default.PersonAdd
                        )
                    } else if (challengeId.isNotBlank()) {
                        Box(
                            Modifier.size(66.dp).background(MaterialTheme.colorScheme.primaryContainer, circle).align(Alignment.CenterHorizontally),
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Default.MarkEmailRead, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp)) }
                        Text(
                            uiText(language, "أدخل رمز التحقق", "Enter the verification code", "کۆدی دڵنیابوونەوە بنووسە"),
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
                        Text(
                            uiText(language, "أرسلنا رمزاً من 6 أرقام إلى $normalizedIdentifier", "We sent a 6-digit code to $normalizedIdentifier", "کۆدێکی ٦ ژمارەییمان نارد بۆ $normalizedIdentifier"),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth()
                        )
                        SouqOtpInput(otpCode, { otpCode = it }, onDone = { doVerify() })
                        SouqPrimaryButton(
                            label = uiText(language, "تأكيد الرمز", "Verify code", "دووپاتکردنەوەی کۆد"),
                            onClick = { doVerify() },
                            enabled = otpCode.length == 6,
                            loading = loading,
                            icon = Icons.Default.VerifiedUser
                        )
                        SouqGhostButton(
                            label = uiText(language, "تعديل البيانات", "Edit my details", "دەستکاریکردنی زانیاری"),
                            onClick = { challengeId = ""; otpCode = ""; statusMessage = ""; stage = 0 },
                            icon = Icons.AutoMirrored.Filled.ArrowBack
                        )
                    } else if (stage == 0) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            listOf("email" to Icons.Default.Email, "phone" to Icons.Default.Phone).forEach { (method, methodIcon) ->
                                val selected = contactMethod == method
                                Column(
                                    Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                                        .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                        .border(1.5.dp, if (selected) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(18.dp))
                                        .clickable { contactMethod = method; identifier = "" }.padding(14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(methodIcon, null, tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
                                    Text(
                                        if (method == "email") uiText(language, "البريد الإلكتروني", "Email", "ئیمەیڵ") else uiText(language, "رقم الهاتف", "Phone", "ژمارەی مۆبایل"),
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                        if (contactMethod == "phone") {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                                Box {
                                    Column(Modifier.width(116.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Text(uiText(language, "رمز الدولة", "Country", "کۆدی وڵات"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp))
                                        Box(
                                            Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(18.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                                                .clickable { countryMenu = true },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(countryCode, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyLarge)
                                                Icon(Icons.Default.ArrowDropDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                    DropdownMenu(expanded = countryMenu, onDismissRequest = { countryMenu = false }) {
                                        countries.forEach { (code, country) ->
                                            DropdownMenuItem(text = { Text("$country  $code") }, onClick = { countryCode = code; countryMenu = false })
                                        }
                                    }
                                }
                                SouqTextField(
                                    value = identifier,
                                    onValueChange = { identifier = it },
                                    label = uiText(language, "رقم الهاتف", "Phone number", "ژمارەی مۆبایل"),
                                    modifier = Modifier.weight(1f),
                                    leadingIcon = Icons.Default.Phone,
                                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone,
                                    imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                                    state = if (identifier.isNotBlank()) isValidRegistrationPhone(normalizedIdentifier) else null,
                                    supportingText = if (identifier.isNotBlank()) uiText(language, "سنرسل الرمز إلى: $normalizedIdentifier", "We will send the code to: $normalizedIdentifier", "کۆدەکە دەنێرین بۆ: $normalizedIdentifier") else null
                                )
                            }
                        } else {
                            SouqTextField(
                                value = identifier,
                                onValueChange = { identifier = it },
                                label = uiText(language, "البريد الإلكتروني", "Email address", "ئیمەیڵ"),
                                leadingIcon = Icons.Default.Email,
                                keyboardType = androidx.compose.ui.text.input.KeyboardType.Email,
                                imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                                state = if (identifier.length > 4) isValidRegistrationEmail(identifier) else null,
                                supportingText = uiText(language, "سنرسل لك رمز تحقق على هذه الوسيلة.", "We will send you a verification code here.", "کۆدی دڵنیابوونەوە بۆ ئێرە دەنێرین.")
                            )
                        }
                        SouqPrimaryButton(
                            label = uiText(language, "متابعة", "Continue", "بەردەوامبە"),
                            onClick = {
                                val valid = if (contactMethod == "email") isValidRegistrationEmail(identifier) else isValidRegistrationPhone(normalizedIdentifier)
                                if (!valid) statusMessage = if (contactMethod == "email") "أدخل بريداً إلكترونياً صالحاً." else "أدخل رقم هاتف صحيحاً مع رمز الدولة."
                                else { statusMessage = ""; stage = 1 }
                            },
                            enabled = identifier.isNotBlank(),
                            icon = Icons.AutoMirrored.Filled.ArrowForward
                        )
                    } else if (stage == 1) {
                        SouqTextField(
                            value = username,
                            onValueChange = { username = it.filter { c -> c.isLetterOrDigit() || c == '_' || c == '.' || c == '-' }.take(32) },
                            label = uiText(language, "اسم المستخدم", "Username", "ناوی بەکارهێنەر"),
                            leadingIcon = Icons.Default.PersonOutline,
                            state = if (username.isBlank()) null else isValidRegistrationUsername(username),
                            supportingText = uiText(language, "من 3 إلى 32: أحرف وأرقام و . _ -", "3 to 32: letters, numbers and . _ -", "٣ بۆ ٣٢: پیت و ژمارە و . _ -")
                        )
                        val suggestionBase = identifier.substringBefore('@').filter { it.isLetterOrDigit() }.lowercase().take(20)
                        if (username.isBlank() && contactMethod == "email" && suggestionBase.length >= 3) {
                            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(listOf(suggestionBase, "${suggestionBase}_${(identifier.hashCode() and 0x3ff) % 90 + 10}", "${suggestionBase}.${(identifier.hashCode() and 0xfff) % 900 + 100}")) { suggestion ->
                                    AssistChip(onClick = { username = suggestion }, label = { Text(suggestion) })
                                }
                            }
                        }
                        SouqDateField(
                            birthDate, { birthDate = it },
                            uiText(language, "تاريخ الميلاد", "Birth date", "بەرواری لەدایکبوون"),
                            Modifier.fillMaxWidth(),
                            supportingText = (runCatching { java.time.Period.between(java.time.LocalDate.parse(birthDate), java.time.LocalDate.now()).years }.getOrNull()?.let { uiText(language, "العمر: $it سنة", "Age: $it", "تەمەن: $it ساڵ") } ?: uiText(language, "يجب أن يكون عمرك 14 سنة على الأقل", "You must be at least 14 years old", "دەبێت لانیکەم ١٤ ساڵ بیت")),
                            yearRange = 1920..(java.time.Year.now().value - 14),
                            initialYearMillis = 946684800000L
                        )
                        SouqPrimaryButton(
                            label = uiText(language, "متابعة", "Continue", "بەردەوامبە"),
                            onClick = {
                                when {
                                    !isValidRegistrationUsername(username) -> statusMessage = "اسم المستخدم يجب أن يكون بين 3 و32 حرفاً، ويسمح بالحروف والأرقام والنقطة والشرطة."
                                    !isValidRegistrationBirthDate(birthDate) -> statusMessage = "أدخل تاريخاً صحيحاً، ويجب أن يكون عمرك 14 سنة على الأقل."
                                    else -> { stage = 2; statusMessage = "" }
                                }
                            },
                            enabled = username.isNotBlank() && birthDate.isNotBlank(),
                            icon = Icons.AutoMirrored.Filled.ArrowForward
                        )
                        SouqGhostButton(
                            label = uiText(language, "رجوع", "Back", "گەڕانەوە"),
                            onClick = { stage = 0; statusMessage = "" },
                            icon = Icons.AutoMirrored.Filled.ArrowBack
                        )
                    } else {
                        SouqTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = uiText(language, "كلمة المرور", "Password", "وشەی نهێنی"),
                            leadingIcon = Icons.Default.Lock,
                            isPassword = true,
                            passwordVisible = passwordVisible,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Next,
                            trailing = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(
                                        if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = uiText(language, "إظهار أو إخفاء كلمة المرور", "Show or hide password", "پیشاندان یان شاردنەوەی وشەی نهێنی"),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        )
                        val strength = passwordStrength(password)
                        SouqPasswordMeter(
                            score = strength,
                            caption = if (password.isEmpty()) "" else when {
                                strength <= 1 -> uiText(language, "قوة كلمة المرور: ضعيفة", "Password strength: weak", "هێزی وشەی نهێنی: لاواز")
                                strength == 2 -> uiText(language, "قوة كلمة المرور: متوسطة", "Password strength: fair", "هێزی وشەی نهێنی: مامناوەند")
                                strength == 3 -> uiText(language, "قوة كلمة المرور: جيدة", "Password strength: good", "هێزی وشەی نهێنی: باش")
                                else -> uiText(language, "قوة كلمة المرور: قوية", "Password strength: strong", "هێزی وشەی نهێنی: بەهێز")
                            }
                        )
                        val rules = listOf(
                            uiText(language, "12 حرفاً على الأقل (إلزامي)", "At least 12 characters (required)", "لانیکەم ١٢ پیت (پێویستە)") to (password.length >= 12),
                            uiText(language, "حروف كبيرة وصغيرة", "Upper and lower case letters", "پیتی گەورە و بچووک") to (password.any { it.isUpperCase() } && password.any { it.isLowerCase() }),
                            uiText(language, "رقم واحد على الأقل", "At least one number", "لانیکەم یەک ژمارە") to password.any { it.isDigit() },
                            uiText(language, "رمز خاص مثل ! أو @", "A special character like ! or @", "هێمایەکی تایبەت وەک ! یان @") to password.any { !it.isLetterOrDigit() }
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            rules.forEach { (ruleText, ruleOk) ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(
                                        if (ruleOk) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked, null,
                                        Modifier.size(17.dp),
                                        tint = if (ruleOk) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        ruleText,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (ruleOk) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        SouqTextField(
                            value = confirmPassword,
                            onValueChange = { confirmPassword = it },
                            label = uiText(language, "تأكيد كلمة المرور", "Confirm password", "دووپاتکردنەوەی وشەی نهێنی"),
                            leadingIcon = Icons.Default.Lock,
                            isPassword = true,
                            passwordVisible = passwordVisible,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                            onDone = { if (password.isNotEmpty() && password == confirmPassword) doRegister() },
                            state = if (confirmPassword.isEmpty()) null else confirmPassword == password,
                            supportingText = if (confirmPassword.isNotEmpty() && confirmPassword != password) uiText(language, "كلمتا المرور غير متطابقتين", "Passwords do not match", "وشەکان وەک یەک نین") else null
                        )
                        Text(
                            uiText(language, "بإنشاء الحساب فأنت توافق على شروط الاستخدام وسياسة الخصوصية.", "By creating an account you agree to the Terms of Use and Privacy Policy.", "بە دروستکردنی هەژمار ڕازیت بە مەرجەکانی بەکارهێنان و سیاسەتی تایبەتمەندیمان."),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SouqPrimaryButton(
                            label = uiText(language, "إنشاء الحساب", "Create account", "هەژمار دروست بکە"),
                            onClick = { doRegister() },
                            enabled = password.isNotEmpty() && password == confirmPassword,
                            loading = loading,
                            icon = Icons.Default.HowToReg
                        )
                        SouqGhostButton(
                            label = uiText(language, "رجوع", "Back", "گەڕانەوە"),
                            onClick = { stage = 1; statusMessage = "" },
                            icon = Icons.AutoMirrored.Filled.ArrowBack
                        )
                    }

                    SouqStatusStrip(
                        message = statusMessage,
                        success = statusMessage.startsWith("تم"),
                        modifier = Modifier.animateContentSize()
                    )
                }
            }
            SouqTrustRow(
                items = listOf(
                    uiText(language, "تشفير كامل", "Encrypted", "کۆدکراو"),
                    uiText(language, "بائعون موثوقون", "Verified sellers", "فرۆشیاری متمانەپێکراو"),
                    uiText(language, "دعم 24/7", "24/7 support", "پشتگیری ٢٤/٧")
                )
            )
            if (isLogin) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .clickable { onNavigate(Screen.APPEAL) }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(Modifier.size(34.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), circle), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Security, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    }
                    Text(
                        uiText(language, "حسابي معلّق؟ قدّم طعناً أمنياً", "Account suspended? File a security appeal", "هەژمارەکەم ڕاگیراوە؟ سکاڵای ئاسایشی بنێرە"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ar" to "العربية", "en" to "English", "ku" to "کوردی").forEach { (code, label) ->
                    Box(
                        Modifier.clip(RoundedCornerShape(50))
                            .background(if (language == code) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { onLanguage(code) }.padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            label,
                            color = if (language == code) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
    if (showApiSettings) {
        AlertDialog(
            onDismissRequest = { if (!loading) showApiSettings = false },
            title = { Text(uiText(language, "اتصال الخادم", "Server connection", "پەیوەندی سێرڤەر")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        uiText(
                            language,
                            "أدخل عنوان API المنشور (HTTPS). لاختبار محاكي Android المحلي استخدم http://10.0.2.2:8080.",
                            "Enter the deployed API origin (HTTPS). For local Android Emulator testing use http://10.0.2.2:8080.",
                            "ناونیشانی API بنووسە (HTTPS). بۆ تاقیکردنەوەی ئیمۆلەیتەر http://10.0.2.2:8080 بەکاربهێنە."
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )
                    SouqTextField(value = apiUrl, onValueChange = { apiUrl = it }, label = "API Base URL", keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri)
                    if (apiConnectionMessage.isNotBlank()) Text(apiConnectionMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                }
            },
            confirmButton = {
                TextButton(enabled = !loading, onClick = {
                    if (!ApiClient.saveBaseUrl(context, apiUrl)) {
                        apiConnectionMessage = uiText(language, "استخدم رابط HTTPS صالحاً أو عنوان المحاكي/الاتصال المحلي المسموح.", "Use a valid HTTPS URL, or the local emulator/loopback address.", "بەستەرێکی HTTPS یان ناونیشانی ئیمۆلەیتەر بەکاربهێنە.")
                    } else {
                        scope.launch {
                            loading = true
                            val result = withContext(Dispatchers.IO) { ApiClient.checkApiHealth(context) }
                            loading = false
                            apiConnectionMessage = if (result.ok) {
                                showApiSettings = false
                                uiText(language, "تم الاتصال بالخادم بنجاح.", "Server connection successful.", "پەیوەندی سێرڤەر سەرکەوتوو بوو.")
                            } else "تعذر الاتصال: ${authApiErrorMessage(result.status, result.body, language)}"
                        }
                    }
                }) { Text(if (loading) uiText(language, "جارٍ الاختبار…", "Testing…", "تاقیکردنەوە…") else uiText(language, "حفظ واختبار", "Save & test", "پاشەکەوت و تاقیکردنەوە")) }
            },
            dismissButton = { TextButton(onClick = { showApiSettings = false }) { Text(uiText(language, "إلغاء", "Cancel", "هەڵوەشاندنەوە")) } }
        )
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
private fun MarketShell(screen: Screen, language: String, onNavigate: (Screen) -> Unit, onBack: () -> Unit, onLogout: () -> Unit, onLanguage: (String) -> Unit, darkMode: Boolean, onDarkModeChange: (Boolean) -> Unit) {
    val tabs = listOf(Screen.HOME, Screen.STORES, Screen.REELS, Screen.CHATS, Screen.PROFILE)
    var isMerchant by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var tabResetKey by remember { mutableStateOf(0) }
    var logoutConfirm by remember { mutableStateOf(false) }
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
        SouqBottomBar(tabs.map { item ->
            SouqNavItem(
                label = when (language) { "en" -> item.labelEn; "ku" -> item.labelKu; else -> item.labelAr },
                icon = souqIconFor(item),
                selected = screen == item,
                onClick = { if (screen != item) onNavigate(item) else tabResetKey++ }
            )
        })
    }) { padding ->
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        var lastBackPress by remember { mutableStateOf(0L) }
        BackHandler(enabled = screen != Screen.HOME) { onBack() }
        BackHandler(enabled = screen == Screen.HOME) {
            val now = System.currentTimeMillis()
            if (now - lastBackPress < 2000L) (context as? android.app.Activity)?.finish()
            else { lastBackPress = now; android.widget.Toast.makeText(context, uiText(language, "اضغط مرة أخرى للخروج", "Press back again to exit", "جارێکی تر دابگرە بۆ دەرچوون"), android.widget.Toast.LENGTH_SHORT).show() }
        }
        var apiMessage by remember { mutableStateOf("") }
        var chatList by remember { mutableStateOf(JSONArray()) }
        var chatMessages by remember { mutableStateOf(JSONArray()) }
        var chatPresence by remember { mutableStateOf(JSONArray()) }
        var chatNotifications by remember { mutableStateOf(JSONArray()) }
        var notificationStatus by remember { mutableStateOf("") }
        var notificationsRefreshing by remember { mutableStateOf(false) }
        val notificationRefreshMutex = remember { Mutex() }
        val notificationsMarkingIds = remember { StateStringSet() }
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
                // Capture the conversation id once: the state can be cleared while a
                // request is in flight, and a bare `!!` would crash in that window.
                val conversationId = selectedConversationId
                val result = withContext(Dispatchers.IO) {
                    if (conversationId == null) ApiClient.conversations(context) else ApiClient.messages(context, conversationId)
                }
                apiMessage = if (result.ok) "متصل بالخادم" else "تعذر الاتصال (${result.status}): ${result.body}"
                if (result.ok) try { if (conversationId == null) chatList = JSONArray(result.body) else chatMessages = JSONArray(result.body) } catch (_: Exception) { apiMessage = "استجابة المحادثات غير صالحة" }
                if (conversationId != null) {
                    val presence = withContext(Dispatchers.IO) { ApiClient.chatPresence(context, conversationId) }
                    if (presence.ok) try { chatPresence = JSONArray(presence.body) } catch (_: Exception) { chatPresence = JSONArray() }
                    val target = chatTargetUserId
                    if (target != null) {
                        val blockStatus = withContext(Dispatchers.IO) { ApiClient.chatBlockStatus(context, conversationId, target) }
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
                            if (refreshed.ok) {
                                try { chatMessages = JSONArray(refreshed.body) } catch (_: Exception) { /* keep previous data */ }
                            }
                            val presence = withContext(Dispatchers.IO) { ApiClient.chatPresence(context, conversationId) }
                            if (presence.ok) {
                                try { chatPresence = JSONArray(presence.body) } catch (_: Exception) { /* keep previous data */ }
                            }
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
                    if (screen != Screen.HOME && screen !in tabs) {
                        Box(Modifier.size(42.dp).clip(androidx.compose.foundation.shape.CircleShape).background(MaterialTheme.colorScheme.primaryContainer).clickable { onBack() }, contentAlignment = Alignment.Center) {
                            Icon(if (language != "en") Icons.AutoMirrored.Filled.ArrowForward else Icons.AutoMirrored.Filled.ArrowBack, contentDescription = uiText(language, "رجوع", "Back", "گەڕانەوە"), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Default.Menu, contentDescription = uiText(language,"فتح القائمة الجانبية","Open side navigation","کردنەوەی لیستی لاوەکی"), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
                    }
                    if (logoutConfirm) AlertDialog(
                        onDismissRequest = { logoutConfirm = false }, shape = RoundedCornerShape(28.dp),
                        title = { Text(uiText(language, "تسجيل الخروج", "Sign out", "چوونەدەرەوە")) },
                        text = { Text(uiText(language, "هل تريد تسجيل الخروج من حسابك؟", "Do you want to sign out of your account?", "دەتەوێت لە هەژمارەکەت بچیتە دەرەوە؟")) },
                        confirmButton = { TextButton(onClick = { logoutConfirm = false; onLogout() }) { Text(uiText(language, "خروج", "Sign out", "دەرچوون"), color = MaterialTheme.colorScheme.tertiary, fontWeight = FontWeight.Bold) } },
                        dismissButton = { TextButton(onClick = { logoutConfirm = false }) { Text(uiText(language, "إلغاء", "Cancel", "هەڵوەشاندنەوە")) } }
                    )
                    if (menuExpanded) androidx.compose.ui.window.Dialog(onDismissRequest = { menuExpanded = false }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
                        val drawerIsRtl = language != "en"
                        CompositionLocalProvider(LocalLayoutDirection provides if (drawerIsRtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                            Box(Modifier.fillMaxSize(), contentAlignment = if (drawerIsRtl) Alignment.CenterEnd else Alignment.CenterStart) {
                                // Logical end maps to the drawer's inner edge in both RTL and LTR layouts.
                                val drawerShape = RoundedCornerShape(topEnd=22.dp,bottomEnd=22.dp)
                                Surface(Modifier.fillMaxHeight().fillMaxWidth(0.88f), shape=drawerShape, tonalElevation=8.dp) {
                                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement=Arrangement.spacedBy(4.dp)) {
                                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(SouqPalette.PetrolDeep, SouqPalette.Petrol, SouqPalette.PetrolSoft)))) {
                                            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                Box(Modifier.size(46.dp).background(Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) { SouqBrandMark(Modifier.fillMaxSize().padding(8.dp)) }
                                                Column(Modifier.weight(1f)) {
                                                    Text("GLOBAL SOUQ", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                                                    Text(uiText(language, "تسوّق · تواصل · شارك", "Shop · Connect · Share", "بازرگانی · پەیوەندی · هاوبەشی"), color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall)
                                                }
                                                IconButton(onClick = { menuExpanded = false }) { Icon(Icons.Default.Close, contentDescription = uiText(language,"إغلاق القائمة","Close menu","داخستنی لیست"), tint = Color.White) }
                                            }
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        @Composable fun menuEntry(label:String, icon: androidx.compose.ui.graphics.vector.ImageVector, destination:Screen) {
                                            NavigationDrawerItem(label={Text(label)},selected=screen==destination,icon={Icon(icon,null)},onClick={menuExpanded=false;onNavigate(destination)},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(16.dp),colors=NavigationDrawerItemDefaults.colors(selectedContainerColor=MaterialTheme.colorScheme.primaryContainer,unselectedContainerColor=Color.Transparent))
                                        }
                                        @Composable fun menuSection(text:String) { Text(text,Modifier.padding(start=12.dp,top=12.dp,bottom=2.dp),style=MaterialTheme.typography.labelMedium,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.secondary) }
                                        menuSection(uiText(language,"التسوّق","Shopping","کڕین"))
                                        menuEntry(uiText(language,"طلباتي","My orders","داواکارییەکانم"),Icons.Default.ReceiptLong,Screen.ORDERS)
                                        menuEntry(uiText(language,"سلة المشتريات","Shopping cart","سەبەتەی کڕین"),SouqIcons.Bag,Screen.CART)
                                        menuEntry(uiText(language,"الخدمات الذكية","Smart services","خزمەتگوزارییە زیرەکەکان"),Icons.Default.AutoAwesome,Screen.COMMERCE_TOOLS)
                                        menuEntry(uiText(language,"الصيانة والمستعمل والمزادات","Repair, used & auctions","چاککردنەوە و بەکارهاتوو و مزاد"),Icons.Default.Build,Screen.ADVANCED_SERVICES)
                                        menuSection(uiText(language,"المجتمع","Community","کۆمەڵگا"))
                                        menuEntry(uiText(language,"خلاصة المتابَعين","Following feed","خۆراکی شوێنکەوتووان"),Icons.Default.People,Screen.FOLLOWING)
                                        menuEntry(uiText(language,"الاستكشاف والمقترحات","Discover & suggestions","دۆزینەوە و پێشنیارەکان"),Icons.Default.Explore,Screen.SOCIAL_STUDIO)
                                        menuEntry(uiText(language,"المجتمع","Community","کۆمەڵگا"),Icons.Default.Groups,Screen.SOCIAL)
                                        menuSection(uiText(language,"حسابي","My account","هەژمارەکەم"))
                                        menuEntry(uiText(language,"ملفي الشخصي","My profile","پرۆفایلەکەم"),SouqIcons.Profile,Screen.PROFILE)
                                        menuEntry(uiText(language,"الإعدادات","Settings","ڕێکخستنەکان"),Icons.Default.Settings,Screen.SETTINGS)
                                        menuEntry(if (isMerchant) uiText(language,"إدارة المتجر","Store management","بەڕێوەبردنی فرۆشگا") else uiText(language,"افتح متجرك على GLOBAL SOUQ","Open your store","فرۆشگای خۆت بکەرەوە"),SouqIcons.Store,Screen.MERCHANT_STUDIO)
                                        if(isMerchant) menuEntry(uiText(language,"قسم الصيانة","Repair center","بەشی چاککردنەوە"),Icons.Default.Build,Screen.REPAIR_PARTS)
                                        HorizontalDivider(Modifier.padding(vertical = 8.dp))
                                        NavigationDrawerItem(
                                            label = { Text(uiText(language, "تسجيل الخروج", "Sign out", "چوونەدەرەوە"), color = MaterialTheme.colorScheme.tertiary, fontWeight = FontWeight.Bold) },
                                            selected = false,
                                            icon = { Icon(Icons.AutoMirrored.Filled.Logout, null, tint = MaterialTheme.colorScheme.tertiary) },
                                            onClick = { menuExpanded = false; logoutConfirm = true },
                                            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)
                                        )
                                        Text("GLOBAL SOUQ v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 12.dp, top = 8.dp))
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.width(2.dp))
                    Box {
                        IconButton(onClick = { notificationsOpen = true }) {
                            Icon(Icons.Default.Notifications, contentDescription = uiText(language,"الإشعارات","Notifications","ئاگادارکردنەوەکان"), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(25.dp))
                        }
                        if (unreadNotificationCount > 0) Box(Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = 2.dp)) { SouqBadge(unreadNotificationCount) }
                    }
                    Spacer(Modifier.weight(1f))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text("GLOBAL SOUQ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                            Text(if(language=="en") "Shop · Connect · Share" else if(language=="ku") "بازرگانی · پەیوەندی · هاوبەشی" else "تسوّق · تواصل · شارك", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) { SouqBrandMark(Modifier.fillMaxSize().padding(7.dp)) }
                    }
                }
            }
            if (chatReportDialogOpen) AlertDialog(
                shape = RoundedCornerShape(28.dp),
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
            if (notificationsOpen) AlertDialog(onDismissRequest = { notificationsOpen = false }, shape = RoundedCornerShape(28.dp), title = {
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
            if (screen != Screen.HOME) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).background(MaterialTheme.colorScheme.surfaceVariant).clickable { onBack() }, contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = uiText(language, "رجوع", "Back", "گەڕانەوە"), modifier = Modifier.size(22.dp))
                }
                Column { Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold); Spacer(Modifier.height(6.dp)); Box(Modifier.width(40.dp).height(4.dp).background(SouqPalette.Copper, RoundedCornerShape(4.dp))) }
            }
            Spacer(Modifier.height(8.dp))
            val isRtlLayout = LocalLayoutDirection.current == LayoutDirection.Rtl
            androidx.compose.runtime.key(tabResetKey) {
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
                Screen.CART -> CartCheckoutScreen(language, onNavigate)
                Screen.PRODUCTS -> SmartSearchExperience(language)
                Screen.CHATS -> {
                    BackHandler(enabled = selectedConversationId != null) { selectedConversationId = null; chatMessages = JSONArray(); chatPresence = JSONArray(); chatTargetUserId = null }
                    SouqSectionHeader("المحادثات", "تواصل مباشرة مع التجار والمشترين")
                    if (apiMessage.isNotBlank()) Text(apiMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                    val unreadChatNotifications = (0 until chatNotifications.length()).mapNotNull { chatNotifications.optJSONObject(it) }.filter { it.optString("type") in setOf("new_message", "direct_message", "group_message") && (it.optString("read_at").isBlank() || it.optString("read_at") == "null") }
                    if (unreadChatNotifications.isNotEmpty()) {
                        Row(
                            Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.primaryContainer)
                                .clickable { unreadChatNotifications.take(3).forEach { n -> scope.launch { markNotificationReadSafely(n) } } }.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(SouqIcons.Chat, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(uiText(language, "لديك ${unreadChatNotifications.size} رسائل جديدة — اضغط لتحديدها كمقروءة", "You have ${unreadChatNotifications.size} new messages — tap to mark as read", "${unreadChatNotifications.size} نامەی نوێت هەیە — بکلیک بکە بۆ دیاریکردن وەک خوێندراوە"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                    if (selectedConversationId != null) {
                        val presenceItems = (0 until chatPresence.length()).mapNotNull { chatPresence.optJSONObject(it) }
                        val onlineCount = presenceItems.count { it.optBoolean("is_online") }
                        val lastSeenRaw = presenceItems.filter { !it.optBoolean("is_online") }.map { it.optString("last_seen_at") }.firstOrNull { it.isNotBlank() && it != "null" }.orEmpty()
                        val activeChat = (0 until chatList.length()).mapNotNull { chatList.optJSONObject(it) }.firstOrNull { it.optString("conversation_id") == selectedConversationId }
                        val chatName = activeChat?.optString("store_name").orEmpty().ifBlank { uiText(language, "محادثة", "Chat", "گفتوگۆ") }
                        var chatMenuOpen by remember { mutableStateOf(false) }
                        val presenceText = when {
                            typingStatus.isNotBlank() -> typingStatus
                            onlineCount > 0 -> uiText(language, "متصل الآن", "Online", "ئێستا ئۆنلاینە")
                            lastSeenRaw.isNotBlank() -> uiText(language, "آخر ظهور ", "Last seen ", "دوایین بینین ") + formatIso(lastSeenRaw, "yyyy-MM-dd HH:mm")
                            else -> ""
                        }
                        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            IconButton(onClick = { selectedConversationId = null; chatMessages = JSONArray(); chatPresence = JSONArray(); chatTargetUserId = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = uiText(language, "رجوع", "Back", "گەڕانەوە")) }
                            Box {
                                SouqAvatarInitial(chatName, 44.dp)
                                if (onlineCount > 0) Box(Modifier.align(Alignment.BottomEnd).size(14.dp).background(MaterialTheme.colorScheme.background, androidx.compose.foundation.shape.CircleShape).padding(2.dp).background(Color(0xFF2E7D32), androidx.compose.foundation.shape.CircleShape))
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(chatName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                                if (presenceText.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    if (onlineCount > 0 && typingStatus.isBlank()) Box(Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(Color(0xFF2E7D32)))
                                    Text(presenceText, style = MaterialTheme.typography.labelSmall, color = if (onlineCount > 0 || typingStatus.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = if (typingStatus.isNotBlank()) FontWeight.Bold else FontWeight.Normal)
                                }
                            }
                            Box {
                                IconButton(onClick = { chatMenuOpen = true }) { Icon(Icons.Default.MoreVert, contentDescription = uiText(language, "المزيد", "More", "زیاتر")) }
                                DropdownMenu(expanded = chatMenuOpen, onDismissRequest = { chatMenuOpen = false }) {
                                    DropdownMenuItem(
                                        text = { Text(if (chatUserBlocked) uiText(language, "إلغاء الحظر", "Unblock", "لابردنی بلۆک") else uiText(language, "حظر الطرف الآخر", "Block the other person", "بلۆککردن")) },
                                        enabled = chatTargetUserId != null,
                                        onClick = {
                                            chatMenuOpen = false
                                            val conversationId = selectedConversationId ?: return@DropdownMenuItem
                                            val target = chatTargetUserId ?: return@DropdownMenuItem
                                            scope.launch {
                                                val result = withContext(Dispatchers.IO) { ApiClient.blockChatUser(context, conversationId, target, !chatUserBlocked) }
                                                if (result.ok) { chatUserBlocked = !chatUserBlocked; apiMessage = if (chatUserBlocked) "تم حظر الطرف الآخر" else "تم إلغاء الحظر" } else apiMessage = "تعذر تغيير حالة الحظر"
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                    if (selectedConversationId == null) {
                        if (chatList.length() == 0) {
                            // حالة فارغة بمعاينة محادثة حقيقية بدل أيقونة جافة
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
                                Column(Modifier.fillMaxWidth(0.9f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                                        SouqAvatarInitial(uiText(language, "تاجر", "Seller", "فرۆشیار"), 34.dp)
                                        Box(Modifier.clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 4.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 12.dp, vertical = 8.dp)) {
                                            Text(uiText(language, "مرحباً، هل المنتج متوفر؟", "Hi, is the product available?", "سڵاو، ئایا بەرهەم بەردەستە؟"), style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom, modifier = Modifier.fillMaxWidth()) {
                                        Spacer(Modifier.weight(1f))
                                        Box(Modifier.clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 16.dp)).background(SouqBrandGradient).padding(horizontal = 12.dp, vertical = 8.dp)) {
                                            Text(uiText(language, "أهلاً! نعم متوفر، وصل حديثاً", "Hello! Yes, it just arrived", "بەڵێ، بەردەستە و نوێ گەیشتووە"), style = MaterialTheme.typography.bodySmall, color = Color.White)
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                                        SouqAvatarInitial(uiText(language, "تاجر", "Seller", "فرۆشیار"), 34.dp)
                                        Box(Modifier.clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 4.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 12.dp, vertical = 8.dp)) {
                                            Text(uiText(language, "ممتاز، سأطلب الآن", "Great, I will order now", "باشە، ئێستا داوا دەکەم"), style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                                Text(uiText(language, "محادثات فورية مع التجار", "Instant chats with sellers", "گفتوگۆی خێرا لەگەڵ فرۆشیاران"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                Text(uiText(language, "اسأل عن المنتج، تفاوض على السعر، واتفق على التوصيل… كل شيء من داخل التطبيق", "Ask about the product, negotiate, and agree on delivery — all inside the app", "پرسیار لە بەرهەم بکە، نرخ قسە بکە، و گەیاندن ڕێکبخە… هەمووی لە ناو ئەپەکە"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(
                                        uiText(language, "رسائل صوتية", "Voice messages", "نامەی دەنگی"),
                                        uiText(language, "مرفقات", "Attachments", "هاوپێچ"),
                                        uiText(language, "ردود سريعة", "Quick replies", "وەڵامی خێرا")
                                    ).forEach { chip ->
                                        Box(Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)).padding(horizontal = 12.dp, vertical = 6.dp)) {
                                            Text(chip, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(chatList.length()) { index ->
                                val item = chatList.optJSONObject(index) ?: JSONObject()
                                Card(Modifier.fillMaxWidth().clickable {
                                    selectedConversationId = item.optString("conversation_id").takeIf { it.isNotBlank() }
                                    val me = ApiClient.currentUserId()
                                    chatTargetUserId = if (me == item.optString("buyer_user_id")) item.optString("store_owner_user_id").takeIf { it.isNotBlank() } else item.optString("buyer_user_id").takeIf { it.isNotBlank() }
                                    chatUserBlocked = false
                                }, shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Box {
                                            SouqAvatarInitial(item.optString("store_name", "متجر"), 48.dp)
                                            if (item.optInt("unread_count", 0) > 0) Box(Modifier.align(Alignment.TopEnd).size(12.dp).clip(RoundedCornerShape(50)).background(SouqPalette.Copper).border(2.dp, MaterialTheme.colorScheme.surface, RoundedCornerShape(50)))
                                        }
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(item.optString("store_name", "متجر"), fontWeight = FontWeight.Bold, maxLines = 1)
                                            Text(item.optString("subject", "محادثة جديدة"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                        }
                                        val unreadCount = item.optInt("unread_count", 0)
                                        if (unreadCount > 0) Box(Modifier.clip(RoundedCornerShape(50)).background(SouqPalette.Copper).padding(horizontal = 9.dp, vertical = 3.dp)) {
                                            Text("$unreadCount", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        val chatListState = androidx.compose.foundation.lazy.rememberLazyListState()
                        LaunchedEffect(chatMessages.length()) { if (chatMessages.length() > 0) chatListState.animateScrollToItem(chatMessages.length() - 1) }
                        if (chatMessages.length() == 0) SouqEmptyState(SouqIcons.Chat, uiText(language, "ابدأ المحادثة", "Start the conversation", "گفتوگۆکە دەست پێ بکە"), uiText(language, "اكتب رسالتك الأولى أو اختر سؤالاً سريعاً", "Write your first message or pick a quick question", "یەکەم نامەت بنووسە یان پرسیارێکی خێرا هەڵبژێرە"))
                        LazyColumn(Modifier.weight(1f), state = chatListState, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(chatMessages.length()) { index ->
                                val message = chatMessages.optJSONObject(index) ?: JSONObject()
                                val messageId = message.optString("id")
                                val isOwnMessage = message.optString("sender_user_id") == ApiClient.currentUserId()
                                Column(Modifier.fillMaxWidth()) {
                                val dayKey = formatIso(message.optString("created_at"), "yyyy-MM-dd")
                                val previousDayKey = if (index > 0) formatIso(chatMessages.optJSONObject(index - 1)?.optString("created_at").orEmpty(), "yyyy-MM-dd") else ""
                                if (dayKey != previousDayKey) Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                                    Box(Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 12.dp, vertical = 4.dp)) { Text(dayKey, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                }
                                Box(Modifier.fillMaxWidth()) {
                                    Card(Modifier.fillMaxWidth(0.84f).align(if (isOwnMessage) Alignment.CenterEnd else Alignment.CenterStart).combinedClickable(onClick={}, onLongClick={ selectedMessageMenuId=messageId }), shape = if (isOwnMessage) RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp) else RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 4.dp, bottomEnd = 18.dp), colors = CardDefaults.cardColors(containerColor = if (isOwnMessage) SouqPalette.Petrol else MaterialTheme.colorScheme.surfaceVariant)) { Column(Modifier.padding(12.dp)) {
                                        if (message.optString("reply_to_message_id").isNotBlank()) Text("↩ " + uiText(language, "رد على رسالة", "Reply", "وەڵام"), style = MaterialTheme.typography.labelSmall, color = if (isOwnMessage) Color(0xFFF2C14E) else MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                        val messageDeleted = message.optString("deleted_at").let { it.isNotBlank() && it != "null" }
                                        Text(if (messageDeleted) "تم حذف هذه الرسالة" else message.optString("body"), fontStyle = if (messageDeleted) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal, color = if (messageDeleted) (if (isOwnMessage) Color.White.copy(alpha = 0.6f) else MaterialTheme.colorScheme.onSurfaceVariant) else if (isOwnMessage) Color.White else Color.Unspecified)
                                        if (message.optString("attachment_url").isNotBlank()) {
                                            Text("مرفق: ${message.optString("attachment_kind")}", style = MaterialTheme.typography.bodySmall, color = if (isOwnMessage) Color.White.copy(alpha = 0.8f) else Color.Unspecified)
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
                                            }) { Icon(Icons.Default.AttachFile, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text(uiText(language, "تنزيل وفتح", "Download & open", "داگرتن و کردنەوە")) }
                                        }
                                        val messageRead = message.optString("read_at").isNotBlank() && message.optString("read_at") != "null"
                                        Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(formatIso(message.optString("created_at"), "HH:mm"), style = MaterialTheme.typography.labelSmall, color = if (isOwnMessage) Color.White.copy(alpha = 0.65f) else MaterialTheme.colorScheme.onSurfaceVariant)
                                            if (isOwnMessage) Text(if (messageRead) "✓✓" else "✓", style = MaterialTheme.typography.labelSmall, color = if (messageRead) Color(0xFFF2C14E) else Color.White.copy(alpha = 0.65f))
                                        }
                                    } }
                                    DropdownMenu(expanded=selectedMessageMenuId==messageId,onDismissRequest={selectedMessageMenuId=null}) {
                                        DropdownMenuItem(text={Text("رد على الرسالة")},leadingIcon={Icon(Icons.Default.Reply,null)},onClick={selectedMessageMenuId=null;replyTargetId=messageId})
                                        DropdownMenuItem(text={Text("نسخ النص")},leadingIcon={Icon(Icons.Default.ContentCopy,null)},onClick={selectedMessageMenuId=null;val clipboard=context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager;clipboard.setPrimaryClip(android.content.ClipData.newPlainText("message",message.optString("body")));apiMessage="تم نسخ الرسالة."})
                                        if (isOwnMessage) {
                                            DropdownMenuItem(text={Text("تعديل الرسالة")},leadingIcon={Icon(Icons.Default.Edit,null)},onClick={selectedMessageMenuId=null;editingMessageId=messageId;editingDraft=message.optString("body")})
                                            DropdownMenuItem(text={Text("حذف الرسالة")},leadingIcon={Icon(Icons.Default.Delete,null)},onClick={selectedMessageMenuId=null;scope.launch { val conversationId=selectedConversationId ?: return@launch; val result=withContext(Dispatchers.IO){ApiClient.deleteMessage(context,messageId)};if(result.ok){val refreshed=withContext(Dispatchers.IO){ApiClient.messages(context,conversationId)};if(refreshed.ok)chatMessages=JSONArray(refreshed.body)}else apiMessage="لا يمكن حذف الرسالة: ${result.body}" }})
                                        } else {
                                            DropdownMenuItem(text={Text("إبلاغ عن الرسالة")},leadingIcon={Icon(Icons.Default.Flag,null)},onClick={selectedMessageMenuId=null;chatReportMessageId=messageId;chatReportReason="spam";chatReportDescription="";chatReportDialogOpen=true})
                                        }
                                    }
                                }
                                }
                            }
                        }
                        if (messageDraft.isBlank() && chatMessages.length() <= 1) androidx.compose.foundation.lazy.LazyRow(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf(uiText(language, "هل المنتج متوفر؟", "Is it available?", "ئایا بەردەستە؟"), uiText(language, "كم تكلفة الشحن؟", "What is the shipping cost?", "نرخی گەیاندن چەندە؟"), uiText(language, "هل يوجد خصم؟", "Any discount?", "داشکاندن هەیە؟"))) { suggestion ->
                                AssistChip(onClick = { messageDraft = suggestion }, label = { Text(suggestion) })
                            }
                        }
                        if (replyTargetId != null) Row(Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.secondaryContainer).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(uiText(language, "الرد على رسالة", "Replying to a message", "وەڵامدانەوەی نامە"), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
                            IconButton(onClick = { replyTargetId = null }) { Icon(Icons.Default.Close, contentDescription = uiText(language, "إلغاء الرد", "Cancel reply", "هەڵوەشاندنەوە")) }
                        }
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(30.dp)).background(MaterialTheme.colorScheme.surface).padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(onClick = { attachmentPicker.launch("*/*") }) { Icon(Icons.Default.AttachFile, contentDescription = uiText(language, "إرفاق", "Attach", "هاوپێچ")) }
                            OutlinedTextField(value = messageDraft, onValueChange = { messageDraft = it; chatWebSocket?.send(JSONObject().put("type", "typing").put("typing", true).toString()) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(24.dp), maxLines = 4,
                                placeholder = { Text(if (isRecordingVoice) uiText(language, "جارٍ التسجيل…", "Recording…", "تۆمار دەکرێت…") else uiText(language, "اكتب رسالة", "Write a message", "نامەیەک بنووسە")) })
                            IconButton(onClick = { if (isRecordingVoice) stopAndSendVoice() else startVoiceRecording() }) {
                                Icon(if (isRecordingVoice) Icons.Default.Stop else Icons.Default.Mic, contentDescription = uiText(language, "رسالة صوتية", "Voice message", "نامەی دەنگی"), tint = if (isRecordingVoice) MaterialTheme.colorScheme.tertiary else LocalContentColor.current)
                            }
                            Box(
                                Modifier.size(46.dp).clip(androidx.compose.foundation.shape.CircleShape).background(if (messageDraft.isNotBlank()) SouqPalette.Copper else MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable(enabled = messageDraft.isNotBlank()) {
                                        val conversationId = selectedConversationId ?: return@clickable
                                        val text = messageDraft
                                        scope.launch { val sent = withContext(Dispatchers.IO) { ApiClient.sendMessage(context, conversationId, text, replyToMessageId = replyTargetId) }; if (sent.ok) { chatWebSocket?.send(JSONObject().put("type", "typing").put("typing", false).toString()); messageDraft = ""; replyTargetId = null; val refreshed = withContext(Dispatchers.IO) { ApiClient.messages(context, conversationId) }; if (refreshed.ok) chatMessages = JSONArray(refreshed.body) } else apiMessage = "فشل إرسال الرسالة: ${sent.body}" }
                                    },
                                contentAlignment = Alignment.Center
                            ) { Icon(Icons.Default.Send, contentDescription = uiText(language, "إرسال", "Send", "ناردن"), tint = if (messageDraft.isNotBlank()) Color.White else MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                }
                Screen.REELS -> ReelsExperience(reelsList, apiMessage, onNavigate) {
                    scope.launch { val refreshed = withContext(Dispatchers.IO) { ApiClient.reels(context) }; if (refreshed.ok) try { reelsList = JSONArray(refreshed.body) } catch (_: Exception) { apiMessage = "استجابة Reels غير صالحة" } }
                }
                Screen.ORDERS -> OrdersScreen(language, onNavigate)
                Screen.PROFILE -> ProfileScreen(language, isMerchant, onNavigate)
                Screen.MERCHANT_STUDIO -> MerchantStudioScreen(language)
                Screen.REPAIR_PARTS -> SmartSearchExperience(language, if(language=="en") "mobile repair parts" else if(language=="ku") "پارچەکانی چاککردن" else "قطع صيانة الموبايل")
                Screen.ADVANCED_SERVICES -> MarketplaceServicesScreen(language)
                Screen.NOTIFICATIONS -> SouqEmptyState(Icons.Default.Notifications, uiText(language, "الإشعارات", "Notifications", "ئاگادارکردنەوەکان"), uiText(language, "افتح أيقونة الجرس بالأعلى لعرض نشاطك", "Tap the bell at the top to see your activity", "کرتە لە زەنگەکە بکە لە سەرەوە"))
                Screen.SETTINGS -> SettingsScreen(language, isMerchant, onLanguage = onLanguage, onOpenSavedReels = { onNavigate(Screen.REELS) }, darkMode = darkMode, onDarkModeChange = onDarkModeChange)
                else -> SouqEmptyState(Icons.Default.AutoAwesome, uiText(language, "قريباً", "Coming soon", "بەم زووانە"), uiText(language, "هذه الميزة قيد التطوير", "This feature is being built", "ئەم تایبەتمەندییە لە ژێر دروستکردندایە"))
            }
            }
            }
        }
        if (editingMessageId != null) {
            AlertDialog(
                shape = RoundedCornerShape(28.dp),
                onDismissRequest = { editingMessageId = null },
                title = { Text("تعديل الرسالة") },
                text = { OutlinedTextField(value = editingDraft, onValueChange = { editingDraft = it }, label = { Text("نص الرسالة") }) },
                confirmButton = { TextButton(onClick = {
                    val id = editingMessageId ?: return@TextButton
                    scope.launch {
                        val conversationId = selectedConversationId ?: return@launch
                        val result = withContext(Dispatchers.IO) { ApiClient.editMessage(context, id, editingDraft) }
                        if (result.ok) { val refreshed = withContext(Dispatchers.IO) { ApiClient.messages(context, conversationId) }; if (refreshed.ok) chatMessages = JSONArray(refreshed.body); editingMessageId = null }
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

@Composable
private fun ColumnScope.ReelsExperience(reels: JSONArray, apiMessage: String, onNavigate: (Screen) -> Unit, onRefresh: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val language = context.getSharedPreferences("gsq_settings", android.content.Context.MODE_PRIVATE).getString("language", "ar") ?: "ar"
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

    var composerOpen by remember { mutableStateOf(false) }
    val isSeller = (0 until myStores.length()).any { idx -> myStores.optJSONObject(idx)?.optString("member_role").orEmpty() in setOf("owner", "manager", "catalog_manager") }
    Box(Modifier.fillMaxWidth().weight(1f)) {
        if (apiMessage.isNotBlank() && pageCount == 0) Text(apiMessage, style = MaterialTheme.typography.bodySmall)
        if (pageCount == 0) {
            val reelsLanguage = LocalContext.current.getSharedPreferences("gsq_settings", android.content.Context.MODE_PRIVATE).getString("language", "ar") ?: "ar"
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(horizontal = 28.dp)) {
                    // بطاقات ريلز مكدّسة: معاينة بصرية لشكل القسم قبل أول فيديو
                    Box(Modifier.size(width = 168.dp, height = 224.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = -9f; translationX = -16f }.clip(RoundedCornerShape(26.dp)).background(SouqPalette.PetrolSoft.copy(alpha = 0.45f)))
                        Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = 9f; translationX = 16f }.clip(RoundedCornerShape(26.dp)).background(SouqPalette.Petrol.copy(alpha = 0.75f)))
                        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(26.dp)).background(SouqBrandGradient).border(1.dp, Color(0xFFF2C14E).copy(alpha = 0.35f), RoundedCornerShape(26.dp)), contentAlignment = Alignment.Center) {
                            Box(Modifier.size(66.dp).clip(CircleShape).background(SouqAccentGradient), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.PlayArrow, null, Modifier.size(36.dp), tint = SouqPalette.PetrolDeep)
                            }
                            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Box(Modifier.size(width = 92.dp, height = 9.dp).clip(RoundedCornerShape(5.dp)).background(Color.White.copy(alpha = 0.55f)))
                                Box(Modifier.size(width = 58.dp, height = 7.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFFF2C14E).copy(alpha = 0.7f)))
                            }
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(uiText(reelsLanguage, "رليز GLOBAL SOUQ", "GLOBAL SOUQ Reels", "ڕیڵزی GLOBAL SOUQ"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        Text(uiText(reelsLanguage, "فيديوهات قصيرة من التجار… شاهد، اربط منتجاتك، ودع الزبون يشتري من داخل الفيديو.", "Short videos from sellers — watch, link your products, and let buyers shop inside the video.", "ڤیدیۆ کورتی فرۆشیاران… ببینە، بەرهەمەکانت ببەستەوە، و کڕەر لە ناو ڤیدیۆکە دەکڕێت."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                    Button(onClick = { composerOpen = true }, shape = RoundedCornerShape(50), contentPadding = PaddingValues(horizontal = 26.dp, vertical = 14.dp)) {
                        Icon(SouqIcons.Plus, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(uiText(reelsLanguage, "انشر فيديوك الأول", "Publish your first video", "بڵاوی یەکەم ڤیدیۆت بکەرەوە"), fontWeight = FontWeight.Bold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            uiText(reelsLanguage, "شراء من الفيديو", "Shop in-video", "کڕین لە ڤیدیۆ"),
                            uiText(reelsLanguage, "ربط منتجاتك", "Link products", "بەستنەوەی بەرهەم"),
                            uiText(reelsLanguage, "وصول أوسع", "Wider reach", "گەیشتنی فراوانتر")
                        ).forEach { chip ->
                            Box(Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)).padding(horizontal = 12.dp, vertical = 6.dp)) {
                                Text(chip, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    TextButton(onClick = { scope.launch { val result = withContext(Dispatchers.IO) { ApiClient.savedReels(context) }; if (result.ok) { storeReels = JSONArray(result.body); storeTitle = uiText(reelsLanguage, "الفيديوهات المحفوظة", "Saved videos", "ڤیدیۆ پاشەکەوتکراوەکان") } else uploadMessage = uiText(reelsLanguage, "تعذر تحميل المحفوظات", "Could not load saved items", "نەتوانرا پاشەکەوتکراوەکان بار بکرێن") } }) {
                        Icon(SouqIcons.Bookmark, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(uiText(reelsLanguage, "الفيديوهات المحفوظة", "Saved videos", "ڤیدیۆ پاشەکەوتکراوەکان"))
                    }
                }
            }
        } else {
            VerticalPager(state = pagerState, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1) { page ->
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
                    if (!firstFrameRendered && thumbnail != null) AsyncImage(model = ImageRequest.Builder(context).data(ApiClient.resolveReelMediaUrl(context, thumbnail)).headers(okhttp3.Headers.Builder().apply { ApiClient.reelMediaHeaders(context, ApiClient.resolveReelMediaUrl(context, thumbnail)).forEach { (key, value) -> add(key, value) } }.build()).build(), contentDescription = uiText(language, "غلاف الفيديو", "Video cover", "بەرگی ڤیدیۆ"), contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))).padding(start = 14.dp, end = 76.dp, top = 14.dp, bottom = 14.dp)) {
                        Text(reel.optString("caption"), color = Color.White, style = MaterialTheme.typography.bodyLarge)
                        Text(uiText(language, "مشاهدات ${reel.optLong("view_count")}  •  إعجابات ${reel.optLong("like_count")}", "${reel.optLong("view_count")} views  •  ${reel.optLong("like_count")} likes", "${reel.optLong("view_count")} بینین  •  ${reel.optLong("like_count")} بەدڵبوون"), color = Color.White, style = MaterialTheme.typography.labelSmall)
                        val linkedProduct=reel.optJSONObject("linked_product")
                        if(linkedProduct!=null){
                            val productPrice=linkedProduct.optJSONObject("price")?:JSONObject()
                            var showProductDetails by remember(reelId){mutableStateOf(false)}
                            val linkedMedia=linkedProduct.optJSONArray("media")?:JSONArray()
                            Card(colors=CardDefaults.cardColors(containerColor=Color(0xEFFFFFFF)),shape=RoundedCornerShape(16.dp),modifier=Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(10.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                                    if(linkedMedia.length()>0){val imageUrl=linkedMedia.optJSONObject(0)?.optString("url").orEmpty();if(imageUrl.startsWith("https://"))AsyncImage(model=imageUrl,contentDescription=linkedProduct.optString("title"),modifier=Modifier.fillMaxWidth().height(92.dp),contentScale=ContentScale.Crop)}
                                    Text(linkedProduct.optString("title"),fontWeight=FontWeight.Bold,color=Color(0xFF172033),maxLines=1)
                                    Text("${linkedProduct.optString("store_name")}  •  ${productPrice.optLong("amount_minor")} ${productPrice.optString("currency_code")}",style=MaterialTheme.typography.labelSmall,color=Color(0xFF344054))
                                    TextButton(onClick={showProductDetails=!showProductDetails}){Text(if(showProductDetails)uiText(language, "إخفاء المواصفات والصور", "Hide details and photos", "شاردنەوەی وردەکاری و وێنەکان") else uiText(language, "عرض المواصفات والصور", "Show details and photos", "پیشاندانی وردەکاری و وێنەکان"),color=MaterialTheme.colorScheme.primary)}
                                    if(showProductDetails){Text(linkedProduct.optString("description"),color=Color(0xFF344054),style=MaterialTheme.typography.bodySmall);val attrs=linkedProduct.optJSONObject("attributes")?:JSONObject();attrs.keys().forEach{key->Text("$key: ${attrs.opt(key)}",color=Color(0xFF344054),style=MaterialTheme.typography.labelSmall)};Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){(0 until linkedMedia.length()).forEach{idx->val mediaUrl=linkedMedia.optJSONObject(idx)?.optString("url").orEmpty();if(mediaUrl.startsWith("https://"))AsyncImage(model=mediaUrl,contentDescription=linkedProduct.optString("title"),modifier=Modifier.size(86.dp),contentScale=ContentScale.Crop)}}}
                                    Row(horizontalArrangement=Arrangement.spacedBy(2.dp)) {
                                        TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.addToCart(context,linkedProduct.optString("product_id"),productPrice.optString("currency_code"),1)};if(r.ok){uploadMessage=uiText(language, "أُضيف المنتج إلى السلة؛ يمكنك إتمام الطلب الآن.", "Added to cart — you can complete your order now.", "زیادکرا بۆ سەبەتە؛ ئێستا دەتوانیت داواکاری تەواو بکەیت.");onNavigate(Screen.CART)}else uploadMessage=uiText(language, "تعذرت الإضافة إلى السلة: ${r.body}", "Could not add to cart: ${r.body}", "نەتوانرا زیاد بکرێت بۆ سەبەتە: ${r.body}") }}){Text(uiText(language, "أضف للسلة واشترِ", "Add to cart", "زیادکردن بۆ سەبەتە"),color=MaterialTheme.colorScheme.primary)}
                                        TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.startConversation(context,linkedProduct.optString("store_id"),uiText(language, "استفسار عن ${linkedProduct.optString("title")}", "Inquiry about ${linkedProduct.optString("title")}", "پرسیار دەربارەی ${linkedProduct.optString("title")}"))};if(r.ok)onNavigate(Screen.CHATS)else uploadMessage=uiText(language, "تعذرت مراسلة التاجر: ${r.body}", "Could not message the seller: ${r.body}", "نەتوانرا پەیام بۆ فرۆشیار بنێردرێت: ${r.body}") }}){Text(uiText(language, "مراسلة التاجر", "Message seller", "پەیام بۆ فرۆشیار"),color=MaterialTheme.colorScheme.primary)}
                                    }
                                    TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.createPriceAlert(context,linkedProduct.optString("product_id"),productPrice.optString("currency_code"))};uploadMessage=if(r.ok)uiText(language, "سننبهك عند انخفاض السعر.", "We will alert you when the price drops.", "ئاگادارت دەکەینەوە کاتێک نرخ کەم بێت.") else uiText(language, "تعذر تفعيل تنبيه السعر: ${r.body}", "Could not enable the price alert: ${r.body}", "نەتوانرا ئاگادارکردنەوەی نرخ چالاک بکرێت: ${r.body}") }}){Text(uiText(language, "نبّهني عند انخفاض السعر", "Alert me on price drop", "ئاگادارم بکەرەوە بە کەمبوونی نرخ"),color=MaterialTheme.colorScheme.primary)}
                                }
                            }
                        }
                        val creatorFollowed = reel.optBoolean("following_creator")
                        Box(
                            Modifier.padding(top = 8.dp).clip(RoundedCornerShape(50)).background(if (creatorFollowed) Color(0x33FFFFFF) else SouqPalette.Copper)
                                .clickable { scope.launch { val result = withContext(Dispatchers.IO) { ApiClient.followReelCreator(context, reel.optString("owner_user_id"), !reel.optBoolean("following_creator")) }; uploadMessage = if (result.ok) uiText(language, "تم تحديث المتابعة", "Follow updated", "شوێنکەوتن نوێکرایەوە") else uiText(language, "تعذرت المتابعة", "Could not follow", "نەتوانرا شوێن بکەویت"); onRefresh() } }
                        ) { Text(if (creatorFollowed) uiText(language, "متابَع", "Following", "شوێنکەوتوو") else uiText(language, "متابعة", "Follow", "شوێنکەوتن"), color = Color.White, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) }
                        if (uploadMessage.isNotBlank()) Text(uploadMessage, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                    }
                    Column(
                        Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val liked = reel.optBoolean("liked_by_me")
                        val savedByMe = reel.optBoolean("saved_by_me")
                        SouqReelAction(if (liked) SouqIcons.HeartFilled else SouqIcons.Heart, reel.optLong("like_count").toString(), onClick = { scope.launch { withContext(Dispatchers.IO) { ApiClient.likeReel(context, reelId, !reel.optBoolean("liked_by_me")) }; onRefresh() } }, tint = if (liked) Color(0xFFFF4D6D) else Color.White)
                        SouqReelAction(SouqIcons.Chat, reel.optLong("comment_count").toString(), onClick = { scope.launch { val result = withContext(Dispatchers.IO) { ApiClient.reelComments(context, reelId) }; if (result.ok) { comments = JSONArray(result.body); commentsFor = reelId } else uploadMessage = uiText(language, "تعذر تحميل التعليقات", "Could not load comments", "نەتوانرا لێدوانەکان بار بکرێن") } })
                        SouqReelAction(if (savedByMe) SouqIcons.BookmarkFilled else SouqIcons.Bookmark, "", onClick = { scope.launch { withContext(Dispatchers.IO) { ApiClient.saveReel(context, reelId, !reel.optBoolean("saved_by_me")) }; onRefresh() } }, tint = if (savedByMe) SouqPalette.Copper else Color.White)
                        SouqReelAction(SouqIcons.Share, "", onClick = {
                            val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, uiText(language, "شاهد هذا الفيديو على GLOBAL SOUQ: $videoUrl", "Watch this video on GLOBAL SOUQ: $videoUrl", "ئەم ڤیدیۆیە ببینە لە GLOBAL SOUQ: $videoUrl"))
                            try { context.startActivity(Intent.createChooser(intent, uiText(language, "مشاركة الفيديو", "Share video", "هاوبەشکردنی ڤیدیۆ"))); scope.launch { withContext(Dispatchers.IO) { ApiClient.shareReel(context, reelId) } } } catch (_: Exception) { uploadMessage = uiText(language, "تعذرت المشاركة", "Could not share", "نەتوانرا هاوبەش بکرێت") }
                        })
                        val railStoreId = reel.optString("store_id").takeIf { it.isNotBlank() && it != "null" }
                        if (railStoreId != null) SouqReelAction(SouqIcons.Store, "", onClick = { scope.launch { val result = withContext(Dispatchers.IO) { ApiClient.storeReels(context, railStoreId) }; if (result.ok) { storeReels = JSONArray(result.body); storeTitle = uiText(language, "فيديوهات المتجر", "Store videos", "ڤیدیۆکانی فرۆشگا") } else uploadMessage = uiText(language, "تعذر تحميل فيديوهات المتجر", "Could not load store videos", "نەتوانرا ڤیدیۆکانی فرۆشگا بار بکرێن") } })
                        SouqReelAction(SouqIcons.Flag, "", onClick = { scope.launch { val result = withContext(Dispatchers.IO) { ApiClient.reportReel(context, reelId, "other") }; uploadMessage = if (result.ok) uiText(language, "تم إرسال البلاغ", "Report submitted", "ڕاپۆرت نێردرا") else uiText(language, "تعذر إرسال البلاغ", "Could not submit the report", "نەتوانرا ڕاپۆرت بنێردرێت") } })
                    }
                }
                LaunchedEffect(isCurrent, reelId) { if (isCurrent) withContext(Dispatchers.IO) { ApiClient.viewReel(context, reelId) } }
            }
        }
        if (pageCount > 0) Row(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(width = 4.dp, height = 22.dp).clip(RoundedCornerShape(50)).background(SouqAccentGradient))
                Text("Reels", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SouqReelAction(SouqIcons.Bookmark, "", onClick = { scope.launch { val result = withContext(Dispatchers.IO) { ApiClient.savedReels(context) }; if (result.ok) { storeReels = JSONArray(result.body); storeTitle = uiText(language, "الفيديوهات المحفوظة", "Saved videos", "ڤیدیۆ پاشەکەوتکراوەکان") } else uploadMessage = uiText(language, "تعذر تحميل المحفوظات", "Could not load saved items", "نەتوانرا پاشەکەوتکراوەکان بار بکرێن") } })
                SouqReelAction(SouqIcons.Plus, "", onClick = { composerOpen = true })
            }
        }
    }
    if (composerOpen) androidx.compose.ui.window.Dialog(onDismissRequest = { composerOpen = false }) {
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().heightIn(max = 600.dp).verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(width = 4.dp, height = 32.dp).clip(RoundedCornerShape(50)).background(SouqAccentGradient))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(uiText(language, "نشر فيديو جديد", "Publish a new video", "بڵاوکردنەوەی ڤیدیۆی نوێ"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(uiText(language, "مدة الفيديو من ثانية إلى 3 دقائق", "Video length: 1 second to 3 minutes", "درێژی ڤیدیۆ لە ١ چرکە بۆ ٣ خولەک"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)).border(1.dp, if (videoUri != null) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(16.dp)).clickable { videoPicker.launch("video/*") }.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(SouqIcons.Reels, null, Modifier.size(20.dp), tint = if (videoUri != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    Column {
                        Text(uiText(language, "اختيار فيديو", "Pick video", "هەڵبژاردنی ڤیدیۆ"), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                        Text(if (videoUri == null) uiText(language, "لم يُختبر بعد", "Not selected yet", "هێشتا هەڵنەبژێردرا") else uiText(language, "تم الاختيار ✓", "Selected ✓", "هەڵبژێردرا ✓"), style = MaterialTheme.typography.labelSmall, color = if (videoUri != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Box(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)).border(1.dp, if (coverUri != null) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(16.dp)).clickable { coverPicker.launch("image/*") }.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Image, null, Modifier.size(20.dp), tint = if (coverUri != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    Column {
                        Text(uiText(language, "صورة الغلاف", "Cover image", "وێنەی بەرگ"), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                        Text(if (coverUri == null) uiText(language, "اختيارية", "Optional", "ئارەزوومەندانە") else uiText(language, "تم الاختيار ✓", "Selected ✓", "هەڵبژێردرا ✓"), style = MaterialTheme.typography.labelSmall, color = if (coverUri != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        OutlinedTextField(value = caption, onValueChange = { caption = it.take(2200) }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text(uiText(language, "وصف الفيديو", "Video caption", "وەسفی ڤیدیۆ")) })
        if (isSeller) {
        OutlinedTextField(value=reelProductQuery,onValueChange={reelProductQuery=it},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text(uiText(language, "اربط منتجاً بالفيديو (اختياري)", "Link a product to the video (optional)", "بەرهەمێک بە ڤیدیۆکەوە ببەستە (ئارەزوومەندانە)"))},placeholder={Text(uiText(language, "ابحث عن المنتج الذي يظهر في الفيديو", "Search for the product shown in the video", "بگەڕێ بۆ ئەو بەرهەمەی لە ڤیدیۆکەدا دەردەکەوێت"))})
        OutlinedTextField(value=reelProductCurrency,onValueChange={reelProductCurrency=it.filter(Char::isLetter).uppercase().take(3)},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text(uiText(language, "عملة المنتج (ISO، مثال EUR أو USD)", "Product currency (ISO, e.g. EUR or USD)", "دراوی بەرهەم (ISO، بۆ نموونە EUR یان USD)"))})
        Row(verticalAlignment=Alignment.CenterVertically) {
            TextButton(enabled=reelProductQuery.trim().length>=2,onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.smartSearch(context,reelProductQuery.trim(),locale="ar",currency=reelProductCurrency)}; if(r.ok)try{reelProductResults=JSONObject(r.body).optJSONArray("products")?:JSONArray()}catch(_:Exception){uploadMessage=uiText(language, "استجابة البحث غير صالحة", "Invalid search response", "وەڵامی گەڕان نادروستە")}else uploadMessage=uiText(language, "تعذر البحث عن المنتج", "Could not search for the product", "نەتوانرا بگەڕێیت بۆ بەرهەم") }}) { Text(uiText(language, "بحث عن منتج", "Find product", "گەڕان بۆ بەرهەم")) }
            if(selectedReelProductId.isNotBlank()) Text(uiText(language, "تم اختيار: $selectedReelProductTitle", "Selected: $selectedReelProductTitle", "هەڵبژێردرا: $selectedReelProductTitle"),style=MaterialTheme.typography.labelSmall)
        }
        val ownedStoreIds=(0 until myStores.length()).mapNotNull{myStores.optJSONObject(it)?.takeIf{store->store.optString("member_role") in setOf("owner","manager","catalog_manager")}?.optString("store_id")}.toSet()
        val visibleReelProducts=(0 until reelProductResults.length()).mapNotNull{reelProductResults.optJSONObject(it)}.filter{product->val store=product.optString("store_id");if(selectedStoreId.isNotBlank())store==selectedStoreId else store in ownedStoreIds}.take(4)
        visibleReelProducts.forEach { product -> Row(Modifier.fillMaxWidth().clickable { selectedReelProductId=product.optString("product_id"); selectedReelProductTitle=product.optString("title"); reelProductResults=JSONArray() }.padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically){ Text(product.optString("title"),modifier=Modifier.weight(1f),style=MaterialTheme.typography.bodySmall); TextButton(onClick={selectedReelProductId=product.optString("product_id");selectedReelProductTitle=product.optString("title");reelProductResults=JSONArray()}){Text(uiText(language, "اختيار", "Select", "هەڵبژاردن"))} } }
        if(reelProductResults.length()>0&&visibleReelProducts.isEmpty())Text(uiText(language, "لا توجد نتائج من متجرك الذي اخترته أو من متاجرك التي تملك صلاحية إدارتها.", "No results from the selected store or from stores you manage.", "هیچ ئەنجامێک نییە لەو فرۆشگایەی هەڵتبژاردووە یان لەو فرۆشگانەی بەڕێوەی دەبەیت."),style=MaterialTheme.typography.labelSmall)
        if(selectedReelProductId.isNotBlank()) TextButton(onClick={selectedReelProductId="";selectedReelProductTitle=""}){Text(uiText(language, "إزالة المنتج المرتبط", "Remove linked product", "لابردنی بەرهەمی بەستراو"))}

        Box {
            TextButton(onClick = { storeMenuExpanded = true }) { Text(if (selectedStoreId.isBlank()) uiText(language, "النشر على الحساب الشخصي ▾", "Publish to personal account ▾", "بڵاوکردنەوە لە هەژماری کەسی ▾") else uiText(language, "النشر على المتجر المحدد ▾", "Publish to selected store ▾", "بڵاوکردنەوە لە فرۆشگای دیاریکراو ▾")) }
            DropdownMenu(expanded = storeMenuExpanded, onDismissRequest = { storeMenuExpanded = false }) {
                DropdownMenuItem(text = { Text(uiText(language, "حساب شخصي", "Personal account", "هەژماری کەسی")) }, onClick = { selectedStoreId = ""; storeMenuExpanded = false })
                (0 until myStores.length()).forEach { index ->
                    val store = myStores.optJSONObject(index) ?: JSONObject()
                    if (store.optString("approval_status") == "approved" && store.optString("member_role") in setOf("owner", "manager", "catalog_manager")) {
                        DropdownMenuItem(text = { Text(store.optString("name")) }, onClick = { selectedStoreId = store.optString("store_id"); storeMenuExpanded = false })
                    }
                }
            }
        }
        }
        Button(enabled = videoUri != null && !uploading, onClick = {
                val selectedVideo = videoUri ?: return@Button
                scope.launch {
                    uploading = true; uploadMessage = uiText(language, "جارٍ رفع الفيديو...", "Uploading video...", "بارکردنی ڤیدیۆ...")
                    val videoResult = withContext(Dispatchers.IO) { ApiClient.uploadReelMedia(context, selectedVideo, "video") }
                    if (!videoResult.ok) { uploadMessage = uiText(language, "فشل رفع الفيديو: ${videoResult.body}", "Video upload failed: ${videoResult.body}", "بارکردنی ڤیدیۆ سەرکەوتوو نەبوو: ${videoResult.body}"); uploading = false; return@launch }
                    val videoJson = try { JSONObject(videoResult.body) } catch (_: Exception) { JSONObject() }
                    var coverUrl: String? = videoJson.optString("thumbnail_url").takeIf { it.isNotBlank() && it != "null" }
                    val selectedCover = coverUri
                    if (selectedCover != null) {
                        uploadMessage = uiText(language, "جارٍ رفع صورة الغلاف...", "Uploading cover image...", "بارکردنی وێنەی بەرگ...")
                        val coverResult = withContext(Dispatchers.IO) { ApiClient.uploadReelMedia(context, selectedCover, "image") }
                        if (!coverResult.ok) { uploadMessage = uiText(language, "تم رفع الفيديو لكن فشل الغلاف: ${coverResult.body}", "Video uploaded but the cover failed: ${coverResult.body}", "ڤیدیۆ بارکرا بەڵام بەرگ سەرکەوتوو نەبوو: ${coverResult.body}"); uploading = false; return@launch }
                        val coverJson = JSONObject(coverResult.body)
                        coverUrl = coverJson.optString("thumbnail_url").takeIf { it.isNotBlank() && it != "null" } ?: coverJson.optString("url").takeIf { it.isNotBlank() }
                    }
                    val duration = withContext(Dispatchers.IO) {
                        val retriever = MediaMetadataRetriever()
                        try { retriever.setDataSource(context, selectedVideo); (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) } catch (_: Exception) { 0L } finally { try { retriever.release() } catch (_: Exception) {} }
                    }
                    if (duration !in 1000L..180000L) { uploadMessage = uiText(language, "مدة الفيديو يجب أن تكون بين ثانية و3 دقائق.", "Video length must be between 1 second and 3 minutes.", "درێژی ڤیدیۆ دەبێت لە نێوان ١ چرکە و ٣ خولەک بێت."); uploading = false; return@launch }
                    val created = withContext(Dispatchers.IO) { ApiClient.createReel(context, videoJson.optString("url"), coverUrl, caption, duration, storeId=selectedStoreId.takeIf { it.isNotBlank() }, topicTags=Regex("#([A-Za-z0-9_]{2,32})").findAll(caption).map { it.groupValues[1].lowercase() }.distinct().take(12).toList()) }
                    uploadMessage = if (created.ok) uiText(language, "تم نشر الفيديو بنجاح", "Video published successfully", "ڤیدیۆ بە سەرکەوتوویی بڵاوکرایەوە") else uiText(language, "فشل نشر الفيديو: ${created.body}", "Could not publish the video: ${created.body}", "نەتوانرا ڤیدیۆ بڵاو بکرێتەوە: ${created.body}")
                    if (created.ok) {
                        val newReelId=try{JSONObject(created.body).optString("id")}catch(_:Exception){""}
                        if(newReelId.isNotBlank() && selectedReelProductId.isNotBlank()){
                            val linked=withContext(Dispatchers.IO){ApiClient.linkReelProduct(context,newReelId,selectedReelProductId,reelProductCurrency)}
                            uploadMessage=if(linked.ok) uiText(language, "تم نشر الفيديو وربط المنتج به؛ يمكن الشراء من داخل الفيديو.", "Video published and product linked — buyers can purchase from the video.", "ڤیدیۆ بڵاوکرایەوە و بەرهەم پەیوەست کرا؛ دەتوانرێت لە ناو ڤیدیۆکە بکڕدرێت.") else uiText(language, "نُشر الفيديو لكن تعذر ربط المنتج: ${linked.body}", "Video published but linking the product failed: ${linked.body}", "ڤیدیۆ بڵاوکرایەوە بەڵام بەستنەوەی بەرهەم سەرکەوتوو نەبوو: ${linked.body}")
                        }
                        caption = ""; videoUri = null; coverUri = null; selectedReelProductId="";selectedReelProductTitle="";reelProductQuery=""; onRefresh()
                    }
                    uploading = false
                }
        }, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp)) {
            if (uploading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            Spacer(Modifier.width(8.dp))
            Text(if (uploading) uiText(language, "جارٍ النشر…", "Publishing…", "بڵاوکردنەوە...") else uiText(language, "نشر الفيديو", "Publish video", "بڵاوکردنەوەی ڤیدیۆ"), fontWeight = FontWeight.Bold)
        }
        if (uploadMessage.isNotBlank()) Text(uploadMessage, style = MaterialTheme.typography.labelSmall)
                TextButton(onClick = { composerOpen = false }) { Text(uiText(language, "إغلاق", "Close", "داخستن")) }
            }
        }
    }
    if (commentsFor != null) AlertDialog(shape = RoundedCornerShape(28.dp), onDismissRequest = { commentsFor = null }, title = { val language = LocalContext.current.getSharedPreferences("gsq_settings", android.content.Context.MODE_PRIVATE).getString("language", "ar") ?: "ar"; Text(uiText(language, "التعليقات والردود", "Comments and replies", "لێدوان و وەڵامەکان")) }, text = {
        Column {
            LazyColumn(Modifier.heightIn(max = 300.dp)) { items(comments.length()) { index -> val item = comments.optJSONObject(index) ?: JSONObject(); Text("${item.optString("body")}  •  ${item.optString("created_at")}", modifier = Modifier.padding(vertical = 5.dp)); TextButton(onClick = { replyParentId = item.optString("id"); commentDraft = "@${item.optString("user_id")} " }) { Text(uiText(language, "رد", "Reply", "وەڵام")) } } }
            OutlinedTextField(value = commentDraft, onValueChange = { commentDraft = it }, label = { Text(uiText(language, "اكتب تعليقاً أو رداً", "Write a comment or reply", "لێدوان یان وەڵام بنووسە")) })
        }
    }, confirmButton = { TextButton(onClick = { val id = commentsFor ?: return@TextButton; scope.launch { val result = withContext(Dispatchers.IO) { ApiClient.replyReelComment(context, id, replyParentId, commentDraft) }; if (result.ok) { commentDraft = ""; replyParentId = null; val refreshed = withContext(Dispatchers.IO) { ApiClient.reelComments(context, id) }; if (refreshed.ok) comments = JSONArray(refreshed.body) } else uploadMessage = uiText(language, "تعذر نشر التعليق", "Could not post the comment", "نەتوانرا لێدوان بڵاو بکرێتەوە") } }) { Text(uiText(language, "نشر", "Publish", "بڵاوکردنەوە")) } }, dismissButton = { TextButton(onClick = { commentsFor = null }) { Text(uiText(language, "إغلاق", "Close", "داخستن")) } })
    storeReels?.let { StoreReelsDialog(storeTitle, it, onDismiss = { storeReels = null }) }
}

@Composable
private fun StoreReelsDialog(title: String, reels: JSONArray, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val language = context.getSharedPreferences("gsq_settings", android.content.Context.MODE_PRIVATE).getString("language", "ar") ?: "ar"
    val pager = rememberPagerState(pageCount = { reels.length().coerceAtLeast(1) })
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxWidth().fillMaxHeight(0.92f), shape = RoundedCornerShape(18.dp), color = Color.Black) {
            Column {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = onDismiss) { Text(uiText(language, "إغلاق", "Close", "داخستن"), color = Color.White) }
                }
                if (reels.length() == 0) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Text(uiText(language, "لا توجد فيديوهات لهذا المتجر", "No videos for this store", "هیچ ڤیدیۆیک بۆ ئەم فرۆشگایە نییە"), color = Color.White) }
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
            if(location!=null){latitude=location.latitude.toString();longitude=location.longitude.toString();status=uiText(language, "تم تحديد موقع الجهاز محلياً. لن نخزن إحداثياتك في الملف الشخصي.", "Device location detected locally. Your coordinates are never stored on your profile.", "شوێنی ئامێر بە شێوەی خۆجێیی دیاریکرا. هەرگیز کۆئۆردیناتەکانت لە پرۆفایلەکەت پاشەکەوت ناکرێن.")}else status=uiText(language, "لم يتوفر موقع حديث؛ أدخل الإحداثيات يدوياً أو فعّل GPS ثم أعد المحاولة.", "No recent location available. Enter coordinates manually or enable GPS and try again.", "هیچ شوێنێکی نوێ بەردەست نییە. کۆئۆردیناتەکان بە دەستی بنووسە یان GPS چالاک بکە و دووبارە هەوڵ بدە.")
        }catch(_:SecurityException){status=uiText(language, "لم يتم منح إذن الموقع.", "Location permission was not granted.", "مۆڵەتی شوێن نەدرا.")}catch(_:Exception){status=uiText(language, "تعذر قراءة الموقع من الجهاز.", "Could not read the location from the device.", "نەتوانرا شوێن لە ئامێرەکە بخوێنرێتەوە.")}
    }
    val locationPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){grants->if(grants[Manifest.permission.ACCESS_FINE_LOCATION]==true||grants[Manifest.permission.ACCESS_COARSE_LOCATION]==true)readLastLocation()else status=uiText(language, "رفضت إذن الموقع؛ يمكنك إدخال الإحداثيات يدوياً.", "Location permission denied — you can enter coordinates manually.", "مۆڵەتی شوێن ڕەتکرایەوە؛ دەتوانیت کۆئۆردیناتەکان بە دەستی بنووسیت.")}
    LaunchedEffect(Unit){
        loadAlerts()
        val ordersResult=withContext(Dispatchers.IO){ApiClient.ordersView(context)}
        if(ordersResult.ok)try{deliveredOrders=JSONArray(ordersResult.body)}catch(_:Exception){}
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(20.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer)) { Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){Text(uiText(language,"اكتشف حولك بخصوصية","Discover nearby, privately","ب نهێنی لە دەوروبەرت بدۆزەرەوە"),fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleLarge);Text(uiText(language,"الموقع يستخدم لطلب البحث فقط ولا يُنشر على ملفك الشخصي.","Your coordinates are used only for this search and are not published on your profile.","شوێنەکەت تەنها بۆ گەڕان بەکاردێت و لە پرۆفایلت بڵاو ناکرێتەوە."),style=MaterialTheme.typography.bodySmall)} }
        Text(uiText(language,"المنتجات القريبة منك","Products near you","بەرهەمەکانی نزیکت"),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedTextField(value=latitude,onValueChange={latitude=it},modifier=Modifier.weight(1f),label={Text("Latitude")},singleLine=true);OutlinedTextField(value=longitude,onValueChange={longitude=it},modifier=Modifier.weight(1f),label={Text("Longitude")},singleLine=true)}
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedTextField(value=radius,onValueChange={radius=it.filter(Char::isDigit).take(3)},modifier=Modifier.weight(1f),label={Text(uiText(language,"النطاق بالكيلومتر","Radius (km)","مەودا بە کیلۆمەتر"))},singleLine=true);TextButton(onClick={locationPermission.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.ACCESS_FINE_LOCATION))}){Text(uiText(language,"تحديد موقعي","Use my location","شوێنی من"))};Button(enabled=!busy&&latitude.toDoubleOrNull()!=null&&longitude.toDoubleOrNull()!=null,onClick={scope.launch{busy=true;val selectedRadius=radius.toIntOrNull()?.coerceIn(1,200)?:25;val r=withContext(Dispatchers.IO){ApiClient.nearbyProducts(context,latitude.toDouble(),longitude.toDouble(),selectedRadius)};val local=withContext(Dispatchers.IO){ApiClient.localDiscovery(context,latitude.toDouble(),longitude.toDouble(),selectedRadius)};busy=false;if(r.ok)try{nearby=JSONArray(r.body);status=uiText(language, "تم العثور على ${nearby.length()} منتج قريب.", "Found ${nearby.length()} nearby products.", "${nearby.length()} بەرهەمی نزیک دۆزرایەوە.")}catch(_:Exception){status=uiText(language, "استجابة المنتجات القريبة غير صالحة.", "Invalid nearby products response.", "وەڵامی بەرهەمە نزیکەکان نادروستە.")}else status=uiText(language, "تعذر البحث: ${r.body}", "Search failed: ${r.body}", "گەڕان سەرکەوتوو نەبوو: ${r.body}");if(local.ok)try{val data=JSONObject(local.body);nearbyStores=data.optJSONArray("stores")?:JSONArray();nearbyRepairs=data.optJSONArray("repair_services")?:JSONArray();localOffers=data.optJSONArray("local_offers")?:JSONArray()}catch(_:Exception){status=uiText(language, "تعذر قراءة المتاجر والخدمات والعروض المحلية.", "Could not read nearby stores, services and local offers.", "نەتوانرا فرۆشگا و خزمەتگوزاری و پێشکەشکردنە خۆجێییەکان بخوێنرێنەوە.")}}}){Text(uiText(language,"بحث","Search","گەڕان"))}}
        (0 until nearby.length()).forEach{idx->val item=nearby.optJSONObject(idx)?:JSONObject();Card(Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp)){val nearbyImage=item.optString("media_url");if(nearbyImage.startsWith("https://"))AsyncImage(model=nearbyImage,contentDescription=item.optString("title"),modifier=Modifier.fillMaxWidth().height(130.dp),contentScale=ContentScale.Crop);Text(item.optString("title"),fontWeight=FontWeight.Bold);Text("${item.optString("store_name")} • ${item.optString("distance_km")} km • ${item.optLong("price_minor")} ${item.optString("currency_code")}",style=MaterialTheme.typography.bodySmall);Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){TextButton(onClick={scope.launch{val r=withContext(Dispatchers.IO){ApiClient.addToCart(context,item.optString("product_id"),item.optString("currency_code"),1)};if(r.ok)onNavigate(Screen.CART)else status=uiText(language, "تعذرت إضافة المنتج للسلة: ${r.body}", "Could not add the product to cart: ${r.body}", "نەتوانرا بەرهەم زیاد بکرێت بۆ سەبەتە: ${r.body}")}}){Text(uiText(language, "أضف للسلة", "Add to cart", "زیادکردن بۆ سەبەتە"))};TextButton(onClick={scope.launch{val r=withContext(Dispatchers.IO){ApiClient.createPriceAlert(context,item.optString("product_id"),item.optString("currency_code"))};status=if(r.ok)uiText(language, "تم تفعيل تنبيه انخفاض السعر.", "Price-drop alert enabled.", "ئاگادارکردنەوەی کەمبوونی نرخ چالاک کرا.") else uiText(language, "تعذر تفعيل التنبيه: ${r.body}", "Could not enable the alert: ${r.body}", "نەتوانرا ئاگادارکردنەوە چالاک بکرێت: ${r.body}");loadAlerts()}}){Text(uiText(language, "نبّهني عند انخفاض السعر", "Alert me on price drop", "ئاگادارم بکەرەوە بە کەمبوونی نرخ"))}}}}}
        if(nearbyStores.length()>0){Text(uiText(language, "المتاجر القريبة", "Nearby stores", "فرۆشگاکانی نزیک"),fontWeight=FontWeight.Bold);(0 until nearbyStores.length()).forEach{idx->val store=nearbyStores.optJSONObject(idx)?:JSONObject();Card(Modifier.fillMaxWidth()){Row(Modifier.padding(10.dp),verticalAlignment=Alignment.CenterVertically){Icon(Icons.Default.Store,null,tint=MaterialTheme.colorScheme.primary);Spacer(Modifier.width(8.dp));Column(Modifier.weight(1f)){Text(store.optString("name"),fontWeight=FontWeight.SemiBold);Text("${store.optString("store_type")} • ${store.optString("distance_km")} km • ${store.optString("verification_status")}",style=MaterialTheme.typography.bodySmall)};TextButton(onClick={scope.launch{val r=withContext(Dispatchers.IO){ApiClient.startConversation(context,store.optString("store_id"),uiText(language, "استفسار عن متجر قريب", "Inquiry about a nearby store", "پرسیار دەربارەی فرۆشگایەکی نزیک"))};if(r.ok)onNavigate(Screen.CHATS)else status=uiText(language, "تعذرت مراسلة المتجر: ${r.body}", "Could not message the store: ${r.body}", "نەتوانرا پەیام بۆ فرۆشگا بنێردرێت: ${r.body}")}}){Text(uiText(language, "مراسلة", "Message", "پەیام"))}}}}}
        if(nearbyRepairs.length()>0){Text(uiText(language, "خدمات الصيانة القريبة", "Nearby repair services", "خزمەتگوزاری چاککردنی نزیک"),fontWeight=FontWeight.Bold);(0 until nearbyRepairs.length()).forEach{idx->val repair=nearbyRepairs.optJSONObject(idx)?:JSONObject();Card(Modifier.fillMaxWidth()){Row(Modifier.padding(10.dp),verticalAlignment=Alignment.CenterVertically){Icon(Icons.Default.Build,null,tint=MaterialTheme.colorScheme.secondary);Spacer(Modifier.width(8.dp));Column(Modifier.weight(1f)){Text(repair.optString("name"),fontWeight=FontWeight.SemiBold);Text("${repair.optString("store_type")} • ${repair.optString("distance_km")} km",style=MaterialTheme.typography.bodySmall)};TextButton(onClick={scope.launch{val r=withContext(Dispatchers.IO){ApiClient.startConversation(context,repair.optString("store_id"),uiText(language, "طلب خدمة صيانة", "Repair service request", "داواکاری خزمەتگوزاری چاککردن"))};if(r.ok)onNavigate(Screen.CHATS)else status=uiText(language, "تعذرت مراسلة مركز الصيانة: ${r.body}", "Could not message the repair centre: ${r.body}", "نەتوانرا پەیام بۆ ناوەندی چاککردن بنێردرێت: ${r.body}")}}){Text(uiText(language, "طلب خدمة", "Request service", "داواکاری خزمەتگوزاری"))}}}}}
        if(localOffers.length()>0){Text(uiText(language, "العروض المحلية", "Local offers", "پێشکەشکردنە خۆجێییەکان"),fontWeight=FontWeight.Bold);(0 until localOffers.length()).forEach{idx->val offer=localOffers.optJSONObject(idx)?:JSONObject();Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.tertiaryContainer)){Column(Modifier.padding(12.dp)){Text(offer.optString("title"),fontWeight=FontWeight.Bold);Text("${offer.optString("store_name")} • ${offer.optString("distance_km")} km",style=MaterialTheme.typography.labelSmall);Text(offer.optString("description"),style=MaterialTheme.typography.bodySmall);if(offer.optString("product_title").isNotBlank()&&offer.optString("product_title")!="null")Text(uiText(language, "المنتج: ${offer.optString("product_title")}", "Product: ${offer.optString("product_title")}", "بەرهەم: ${offer.optString("product_title")}"),style=MaterialTheme.typography.bodySmall);TextButton(onClick={scope.launch{val productId=offer.optString("product_id");if(productId.isNotBlank()&&productId!="null"){val p=withContext(Dispatchers.IO){ApiClient.publicProduct(context,productId)};if(p.ok){val product=JSONObject(p.body);val price=product.optJSONObject("price")?:JSONObject();val add=withContext(Dispatchers.IO){ApiClient.addToCart(context,productId,price.optString("currency_code"),1)};if(add.ok)onNavigate(Screen.CART)else status=uiText(language, "تعذرت إضافة المنتج من العرض: ${add.body}", "Could not add the offer product: ${add.body}", "نەتوانرا بەرهەمی پێشکەشکردن زیاد بکرێت: ${add.body}")}else status=uiText(language, "المنتج لم يعد متاحاً.", "The product is no longer available.", "بەرهەم چیتر بەردەست نییە.")}else{val chat=withContext(Dispatchers.IO){ApiClient.startConversation(context,offer.optString("store_id"),uiText(language, "استفسار عن عرض محلي", "Inquiry about a local offer", "پرسیار دەربارەی پێشکەشکردنێکی خۆجێیی"))};if(chat.ok)onNavigate(Screen.CHATS)else status=uiText(language, "تعذرت مراسلة المتجر.", "Could not message the store.", "نەتوانرا پەیام بۆ فرۆشگا بنێردرێت.")}}}){Text(if(offer.optString("product_id").isNotBlank()&&offer.optString("product_id")!="null")uiText(language, "أضف المنتج للسلة", "Add product to cart", "زیادکردنی بەرهەم بۆ سەبەتە") else uiText(language, "استفسر عن العرض", "Ask about the offer", "پرسیار لەبارەی پێشکەشکردنەکە"))}}}}}

        HorizontalDivider()
        Text(uiText(language,"مقارنة المنتجات","Compare products","بەراوردی بەرهەمەکان"),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
        OutlinedTextField(value=query,onValueChange={query=it},modifier=Modifier.fillMaxWidth(),label={Text(uiText(language,"ابحث عن منتج","Search products","بەدوای بەرهەمدا بگەڕێ"))},singleLine=true)
        OutlinedTextField(value=searchCurrency,onValueChange={searchCurrency=it.filter(Char::isLetter).uppercase().take(3)},modifier=Modifier.fillMaxWidth(),label={Text(uiText(language, "عملة البحث (EUR / USD / GBP)", "Search currency (EUR / USD / GBP)", "دراوی گەڕان (EUR / USD / GBP)"))},singleLine=true)
        Button(enabled=query.trim().length>=2&&searchCurrency.length==3,onClick={scope.launch{val r=withContext(Dispatchers.IO){ApiClient.smartSearch(context,query.trim(),locale=language,currency=searchCurrency)};if(r.ok)try{results=JSONObject(r.body).optJSONArray("products")?:JSONArray();status=uiText(language, "اختر منتجين أو ثلاثة للمقارنة.", "Select two or three products to compare.", "دوو یان سێ بەرهەم هەڵبژێرە بۆ بەراوردکردن.")}catch(_:Exception){status=uiText(language, "نتائج البحث غير صالحة.", "Invalid search results.", "ئەنجامەکانی گەڕان نادروستن.")}else status=uiText(language, "تعذر البحث عن المنتجات.", "Could not search for products.", "نەتوانرا بگەڕێیت بۆ بەرهەمەکان.")}},modifier=Modifier.fillMaxWidth()){Text(uiText(language, "بحث", "Search", "گەڕان"))}
        (0 until results.length()).forEach{idx->val item=results.optJSONObject(idx)?:JSONObject();val id=item.optString("product_id");val checked=id in selected;Card(Modifier.fillMaxWidth().clickable{if(checked)selected.remove(id)else if(selected.size<3)selected.add(id)else status=uiText(language, "يمكن مقارنة ثلاثة منتجات كحد أقصى.", "You can compare up to three products.", "دەتوانیت زۆرترین سێ بەرهەم بەراورد بکەیت.")}){Row(Modifier.padding(10.dp),verticalAlignment=Alignment.CenterVertically){Checkbox(checked=checked,onCheckedChange={if(it&&selected.size<3)selected.add(id)else selected.remove(id)});Column(Modifier.weight(1f)){Text(item.optString("title"),fontWeight=FontWeight.SemiBold);Text("${item.optLong("price_minor")} ${item.optString("currency_code")} • ${item.optString("store_name")}",style=MaterialTheme.typography.bodySmall)};TextButton(onClick={scope.launch{val r=withContext(Dispatchers.IO){ApiClient.createPriceAlert(context,id,item.optString("currency_code"))};status=if(r.ok)uiText(language, "تم تفعيل تنبيه السعر.", "Price alert enabled.", "ئاگادارکردنەوەی نرخ چالاک کرا.") else uiText(language, "تعذر تفعيل التنبيه: ${r.body}", "Could not enable the alert: ${r.body}", "نەتوانرا ئاگادارکردنەوە چالاک بکرێت: ${r.body}");loadAlerts()}}){Text(uiText(language, "تنبيه السعر", "Price alert", "ئاگادارکردنەوەی نرخ"))}}}}
        Button(enabled=selected.size in 2..3,onClick={scope.launch{val r=withContext(Dispatchers.IO){ApiClient.compareProducts(context,selected.toList(),searchCurrency)};if(r.ok)try{compared=JSONArray(r.body);status=uiText(language, "تم تحميل المقارنة.", "Comparison loaded.", "بەراورد بارکرا.")}catch(_:Exception){status=uiText(language, "تعذر قراءة المقارنة.", "Could not read the comparison.", "نەتوانرا بەراورد بخوێنرێتەوە.")}else status=uiText(language, "تعذر المقارنة: ${r.body}", "Comparison failed: ${r.body}", "بەراورد سەرکەوتوو نەبوو: ${r.body}")}},modifier=Modifier.fillMaxWidth()){Text(uiText(language, "قارن المنتجات المحددة (${selected.size})", "Compare selected products (${selected.size})", "بەراوردکردنی بەرهەمە هەڵبژێردراوەکان (${selected.size})"))}
        if(compared.length()>0){
            Text(uiText(language, "نتيجة المقارنة", "Comparison result", "ئەنجامی بەراورد"),fontWeight=FontWeight.Bold)
            val compareItems=(0 until compared.length()).mapNotNull{compared.optJSONObject(it)}
            val cheapest=compareItems.minByOrNull{it.optLong("price_minor",Long.MAX_VALUE)}
            val bestRated=compareItems.maxByOrNull{it.optDouble("average_rating",0.0)}
            Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.tertiaryContainer)){Column(Modifier.padding(12.dp)){Text(uiText(language, "مؤشرات سريعة", "Quick insights", "پێشاندەرە خێراکان"),fontWeight=FontWeight.Bold);Text(uiText(language, "الأقل سعراً: ${cheapest?.optString("title").orEmpty()}", "Lowest price: ${cheapest?.optString("title").orEmpty()}", "کەمترین نرخ: ${cheapest?.optString("title").orEmpty()}"));Text(uiText(language, "الأعلى تقييماً: ${bestRated?.optString("title").orEmpty()}", "Top rated: ${bestRated?.optString("title").orEmpty()}", "بەرزترین هەڵسەنگاندن: ${bestRated?.optString("title").orEmpty()}"));Text(uiText(language, "هذه مؤشرات للمساعدة وليست حكماً نهائياً؛ راجع المواصفات واحتياجك.", "These are guidance signals only, not a final verdict — check the specs against your needs.", "ئەمانە تەنها نیشانەی یارمەتیدەرن، بڕیاری کۆتایی نین؛ تایبەتمەندییەکان بەپێی پێویستی خۆت بپشکنە."),style=MaterialTheme.typography.labelSmall)}}
            val attributeKeys=compareItems.flatMap{p->val a=p.optJSONObject("attributes")?:JSONObject();a.keys().asSequence().toList()}.toSet().sorted()
            if(attributeKeys.isNotEmpty()){Text(uiText(language, "فروقات المواصفات", "Specification differences", "جیاوازی تایبەتمەندییەکان"),fontWeight=FontWeight.SemiBold);attributeKeys.forEach{key->val values=compareItems.map{p->(p.optJSONObject("attributes")?:JSONObject()).optString(key,"—")};val differs=values.distinct().size>1;Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=if(differs)MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant)){Column(Modifier.padding(10.dp)){Text(key,fontWeight=FontWeight.Bold);compareItems.forEachIndexed{idx,p->Text("${p.optString("title")}: ${values[idx]}",style=MaterialTheme.typography.bodySmall)}}}}}
            (0 until compared.length()).forEach{idx->val p=compared.optJSONObject(idx)?:JSONObject();Card(Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp)){val productMedia=p.optJSONArray("media")?:JSONArray();val firstImage=productMedia.optString(0);if(firstImage.startsWith("https://"))AsyncImage(model=firstImage,contentDescription=p.optString("title"),modifier=Modifier.fillMaxWidth().height(130.dp),contentScale=ContentScale.Crop);Text(p.optString("title"),fontWeight=FontWeight.Bold);Text("${p.optLong("price_minor")} ${p.optString("currency_code")} • ${p.optString("store_name")}");Text("${p.optString("description")}",style=MaterialTheme.typography.bodySmall);val attrs=p.optJSONObject("attributes")?:JSONObject();attrs.keys().forEach{key->Text("$key: ${attrs.opt(key)}",style=MaterialTheme.typography.bodySmall)};Text(uiText(language, "التقييم ${p.optString("average_rating")} (${p.optInt("review_count")} مراجعة)", "Rating ${p.optString("average_rating")} (${p.optInt("review_count")} reviews)", "هەڵسەنگاندن ${p.optString("average_rating")} (${p.optInt("review_count")} هەڵسەنگاندن)"),style=MaterialTheme.typography.labelSmall)}}}
        }
        HorizontalDivider()
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween,modifier=Modifier.fillMaxWidth()){Text(uiText(language, "تنبيهات انخفاض الأسعار", "Price-drop alerts", "ئاگادارکردنەوەی کەمبوونی نرخ"),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold);TextButton(onClick={loadAlerts()}){Text(uiText(language, "تحديث", "Refresh", "نوێکردنەوە"))}}
        (0 until alerts.length()).forEach{idx->val a=alerts.optJSONObject(idx)?:JSONObject();Card(Modifier.fillMaxWidth()){Row(Modifier.padding(10.dp),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(a.optString("title"),fontWeight=FontWeight.SemiBold);Text(uiText(language, "السعر الحالي: ${a.optString("current_price_minor")} ${a.optString("currency_code")}", "Current price: ${a.optString("current_price_minor")} ${a.optString("currency_code")}", "نرخی ئێستا: ${a.optString("current_price_minor")} ${a.optString("currency_code")}"),style=MaterialTheme.typography.bodySmall);Text(if(a.optBoolean("active"))uiText(language, "التنبيه نشط", "Alert active", "ئاگادارکردنەوە چالاکە") else uiText(language, "التنبيه متوقف", "Alert paused", "ئاگادارکردنەوە ڕاگیراوە"),style=MaterialTheme.typography.labelSmall)};TextButton(onClick={scope.launch{val r=withContext(Dispatchers.IO){ApiClient.removePriceAlert(context,a.optString("product_id"),a.optString("currency_code"))};status=if(r.ok)uiText(language, "تم إيقاف التنبيه.", "Alert stopped.", "ئاگادارکردنەوە ڕاگیرا.") else uiText(language, "تعذر إيقاف التنبيه.", "Could not stop the alert.", "نەتوانرا ئاگادارکردنەوە ڕابگیرێت.");loadAlerts()}}){Text(uiText(language, "إيقاف", "Stop", "ڕاگرتن"))}}}}
        HorizontalDivider()
        Text(uiText(language, "تقييم موثوق للتاجر", "Verified seller reviews", "هەڵسەنگاندنی متمانەپێکراوی فرۆشیار"),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
        OutlinedTextField(value=storeId,onValueChange={storeId=it},modifier=Modifier.fillMaxWidth(),label={Text(uiText(language, "معرّف المتجر Store ID", "Store ID", "ناسنامەی فرۆشگا Store ID"))},singleLine=true)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Button(enabled=storeId.isNotBlank(),onClick={scope.launch{val r=withContext(Dispatchers.IO){ApiClient.storeReviews(context,storeId.trim())};if(r.ok)try{storeReviews=JSONObject(r.body)}catch(_:Exception){status=uiText(language, "تعذر قراءة التقييمات.", "Could not read the reviews.", "نەتوانرا هەڵسەنگاندنەکان بخوێنرێنەوە.")}else status=uiText(language, "تعذر تحميل التقييمات.", "Could not load the reviews.", "نەتوانرا هەڵسەنگاندنەکان بار بکرێن.")}}){Text(uiText(language, "عرض التقييمات", "View reviews", "بینینی هەڵسەنگاندنەکان"))};TextButton(onClick={storeReviews=JSONObject()}){Text(uiText(language, "مسح", "Clear", "پاککردنەوە"))}}
        if(storeReviews.length()>0){val summary=storeReviews.optJSONObject("summary")?:JSONObject();Text(uiText(language, "التقييم العام ${summary.optString("overall")} من 5 • ${summary.optInt("review_count")} تقييم • موثّق ${summary.optInt("verified_count")}", "Overall ${summary.optString("overall")} of 5 • ${summary.optInt("review_count")} reviews • ${summary.optInt("verified_count")} verified", "گشتی ${summary.optString("overall")} لە 5 • ${summary.optInt("review_count")} هەڵسەنگاندن • ${summary.optInt("verified_count")} پشتڕاستکراوە"));listOf("product_quality" to uiText(language, "جودة المنتج", "Product quality", "کوالیتی بەرهەم"),"description_match" to uiText(language, "مطابقة الوصف", "Description match", "گونجاوی وەسف"),"delivery_speed" to uiText(language, "سرعة التوصيل", "Delivery speed", "خێرایی گەیاندن"),"communication" to uiText(language, "التعامل", "Communication", "پەیوەندی"),"after_sales" to uiText(language, "خدمة ما بعد البيع", "After-sales service", "خزمەتگوزاری پاش فرۆشتن")).forEach{(key,label)->Text("$label: ${summary.optString(key)} / 5",style=MaterialTheme.typography.bodySmall)}}
        Text(uiText(language, "إضافة تقييم بعد استلام طلبك", "Add a review after receiving your order", "هەڵسەنگاندن زیاد بکە دوای وەرگرتنی داواکارییەکەت"),fontWeight=FontWeight.SemiBold)
        Text(uiText(language, "طلباتك المستلمة والمؤهلة للتقييم", "Delivered orders eligible for review", "داواکارییە گەیەندراوەکان کە شایستەی هەڵسەنگاندنن"),style=MaterialTheme.typography.labelMedium)
        (0 until deliveredOrders.length()).mapNotNull{deliveredOrders.optJSONObject(it)}.filter{it.optString("status")=="delivered"}.take(8).forEach{order->TextButton(onClick={orderId=order.optString("order_id");storeId=order.optString("store_id")},modifier=Modifier.fillMaxWidth()){Text(uiText(language, "طلب ${order.optString("order_number")} • ${order.optString("order_id").take(8)} • اختر للتقييم", "Order ${order.optString("order_number")} • ${order.optString("order_id").take(8)} • select to review", "داواکاری ${order.optString("order_number")} • ${order.optString("order_id").take(8)} • هەڵبژێرە بۆ هەڵسەنگاندن"))}}
        OutlinedTextField(value=orderId,onValueChange={orderId=it},modifier=Modifier.fillMaxWidth(),label={Text(uiText(language, "رقم الطلب Order ID", "Order ID", "ژمارەی داواکاری Order ID"))},singleLine=true)
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){OutlinedTextField(value=quality,onValueChange={quality=it.filter(Char::isDigit).take(1)},modifier=Modifier.weight(1f),label={Text(uiText(language, "الجودة 1-5", "Quality 1-5", "کوالیتی 1-5"))});OutlinedTextField(value=match,onValueChange={match=it.filter(Char::isDigit).take(1)},modifier=Modifier.weight(1f),label={Text(uiText(language, "الوصف", "Description", "وەسف"))});OutlinedTextField(value=delivery,onValueChange={delivery=it.filter(Char::isDigit).take(1)},modifier=Modifier.weight(1f),label={Text(uiText(language, "التوصيل", "Delivery", "گەیاندن"))})}
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){OutlinedTextField(value=communication,onValueChange={communication=it.filter(Char::isDigit).take(1)},modifier=Modifier.weight(1f),label={Text(uiText(language, "التعامل", "Communication", "پەیوەندی"))});OutlinedTextField(value=afterSales,onValueChange={afterSales=it.filter(Char::isDigit).take(1)},modifier=Modifier.weight(1f),label={Text(uiText(language, "ما بعد البيع", "After-sales", "پاش فرۆشتن"))})}
        OutlinedTextField(value=reviewBody,onValueChange={reviewBody=it.take(2000)},modifier=Modifier.fillMaxWidth(),label={Text(uiText(language, "اكتب تجربتك (اختياري)", "Write your experience (optional)", "ئەزموونی خۆت بنووسە (ئارەزوومەندانە)"))},minLines=2)
        Button(enabled=orderId.isNotBlank()&&listOf(quality,match,delivery,communication,afterSales).all{value->value.toIntOrNull()?.let{it in 1..5}==true},onClick={scope.launch{val r=withContext(Dispatchers.IO){ApiClient.submitStoreReview(context,orderId.trim(),quality.toInt(),match.toInt(),delivery.toInt(),communication.toInt(),afterSales.toInt(),reviewBody)};status=if(r.ok)uiText(language, "شكراً! تم إرسال تقييمك الموثق.", "Thank you! Your verified review was submitted.", "سوپاس! هەڵسەنگاندنی متمانەپێکراوت نێردرا.") else uiText(language, "لم يُقبل التقييم؛ تأكد أن الطلب مكتمل ومستلم: ${r.body}", "The review was rejected. Make sure the order is completed and delivered: ${r.body}", "هەڵسەنگاندنەکە پەسەند نەکرا؛ دڵنیابە داواکارییەکە تەواو و گەیەندراوە: ${r.body}");if(r.ok){orderId="";reviewBody=""}}},modifier=Modifier.fillMaxWidth()){Text(uiText(language, "إرسال التقييم الموثق", "Submit verified review", "ناردنی هەڵسەنگاندنی متمانەپێکراو"))}
        if(status.isNotBlank())Text(status,color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.bodySmall)
    }
}

private fun formatIso(iso: String, pattern: String): String =
    runCatching { java.time.OffsetDateTime.parse(iso).atZoneSameInstant(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern(pattern)) }
        .getOrDefault(iso.take(16).replace('T', ' '))

private fun formatMinor(minor: Long): String =
    runCatching { java.math.BigDecimal.valueOf(minor).movePointLeft(2).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString() }.getOrDefault(minor.toString())

private fun orderGroup(status: String): String = when (status) {
    "delivered", "completed" -> "done"
    "cancelled", "canceled", "refunded", "failed", "rejected" -> "cancelled"
    else -> "active"
}

private fun orderStepIndex(status: String): Int = when (status) {
    "pending", "pending_payment", "created", "placed" -> 0
    "confirmed", "paid", "processing", "packed" -> 1
    "shipped", "in_transit", "out_for_delivery" -> 2
    "delivered", "completed" -> 3
    else -> -1
}

@Composable
private fun OrderTimeline(status: String, language: String) {
    val step = orderStepIndex(status)
    if (step < 0) return
    val labels = listOf(
        uiText(language, "تم الطلب", "Placed", "داواکرا"),
        uiText(language, "قيد التجهيز", "Processing", "ئامادەدەکرێت"),
        uiText(language, "تم الشحن", "Shipped", "نێردرا"),
        uiText(language, "تم التسليم", "Delivered", "گەیشت")
    )
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        labels.forEachIndexed { index, label ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).height(3.dp).background(if (index == 0) Color.Transparent else if (index <= step) cs.primary else cs.surfaceVariant))
                    Box(Modifier.size(22.dp).background(if (index <= step) cs.primary else cs.surfaceVariant, androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
                        if (index <= step) Icon(Icons.Default.Check, null, tint = cs.onPrimary, modifier = Modifier.size(14.dp))
                    }
                    Box(Modifier.weight(1f).height(3.dp).background(if (index == labels.lastIndex) Color.Transparent else if (index < step) cs.primary else cs.surfaceVariant))
                }
                Text(label, style = MaterialTheme.typography.labelSmall, color = if (index <= step) cs.primary else cs.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

@Composable
private fun orderStatusStyle(status: String, language: String): Pair<String, Color> = when (status) {
    "pending", "pending_payment", "created", "placed" -> uiText(language, "بانتظار التأكيد", "Pending", "چاوەڕێی پشتڕاستکردنەوە") to MaterialTheme.colorScheme.secondary
    "confirmed", "paid", "processing", "packed" -> uiText(language, "قيد التجهيز", "Processing", "ئامادەدەکرێت") to MaterialTheme.colorScheme.primary
    "shipped", "in_transit", "out_for_delivery" -> uiText(language, "تم الشحن", "Shipped", "نێردرا") to MaterialTheme.colorScheme.primary
    "delivered", "completed" -> uiText(language, "تم التسليم", "Delivered", "گەیشت") to Color(0xFF2E7D32)
    "cancelled", "canceled", "refunded", "failed", "rejected" -> uiText(language, "ملغي", "Cancelled", "هەڵوەشێنرایەوە") to MaterialTheme.colorScheme.tertiary
    else -> status.ifBlank { "—" } to MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
private fun OrdersScreen(language: String, onNavigate: (Screen) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var orders by remember { mutableStateOf(JSONArray()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("all") }
    var reviewOrder by remember { mutableStateOf<JSONObject?>(null) }
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    suspend fun load() {
        loading = true
        error = ""
        try {
            val result = withContext(Dispatchers.IO) { ApiClient.ordersView(context) }
            if (result.ok) orders = try { JSONArray(result.body) } catch (_: Exception) { JSONArray() }
            else error = authApiErrorMessage(result.status, result.body, language)
        } catch (_: Exception) {
            error = uiText(language, "تحقق من الاتصال بالخادم ثم أعد المحاولة", "Check the server connection and try again", "پەیوەندی بە سێرڤەرەوە بپشکنە و دووبارە هەوڵبدەوە")
        }
        loading = false
    }
    LaunchedEffect(Unit) { load() }
    when {
        loading && orders.length() == 0 -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        error.isNotBlank() -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            SouqEmptyState(Icons.Default.ReceiptLong, uiText(language, "تعذر تحميل الطلبات", "Could not load orders", "نەتوانرا داواکارییەکان باربکرێن"), error)
            Button(onClick = { scope.launch { load() } }) { Text(uiText(language, "إعادة المحاولة", "Retry", "دووبارە هەوڵبدەوە")) }
        }
        orders.length() == 0 -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            SouqEmptyState(Icons.Default.ReceiptLong, uiText(language, "لا توجد طلبات بعد", "No orders yet", "هێشتا داواکاری نییە"), uiText(language, "طلباتك وحالة الشحن ستظهر هنا", "Your orders and shipping status will appear here", "داواکارییەکانت و دۆخی گەیاندن لێرە دەردەکەون"))
            Button(onClick = { onNavigate(Screen.STORES) }) { Text(uiText(language, "تصفّح المتاجر", "Browse stores", "گەڕان بە فرۆشگاکان")) }
        }
        else -> {
        val shown = (0 until orders.length()).map { orders.optJSONObject(it) ?: JSONObject() }.filter { filter == "all" || orderGroup(it.optString("status")) == filter }
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
            item {
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("all" to uiText(language, "الكل", "All", "هەموو"), "active" to uiText(language, "قيد التنفيذ", "In progress", "لە جێبەجێکردندا"), "done" to uiText(language, "مكتملة", "Completed", "تەواوبوو"), "cancelled" to uiText(language, "ملغية", "Cancelled", "هەڵوەشاوە"))) { (key, label) ->
                        FilterChip(selected = filter == key, onClick = { filter = key }, label = { Text(label) })
                    }
                    item { AssistChip(onClick = { scope.launch { load() } }, label = { Text(uiText(language, "تحديث", "Refresh", "نوێکردنەوە")) }, leadingIcon = { Icon(Icons.Default.Refresh, null, Modifier.size(16.dp)) }) }
                }
            }
            if (shown.isEmpty()) item { SouqEmptyState(Icons.Default.ReceiptLong, uiText(language, "لا طلبات ضمن هذا التصنيف", "No orders in this filter", "هیچ داواکارییەک لەم پۆلەدا نییە"), "") }
            items(shown.size) { idx ->
                val order = shown[idx]
                val (statusLabel, statusColor) = orderStatusStyle(order.optString("status"), language)
                val total = runCatching { java.math.BigDecimal.valueOf(order.optLong("total_minor")).movePointLeft(2).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString() }.getOrDefault("—")
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(2.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                val orderLabel = order.optString("order_number").ifBlank { order.optString("order_id").take(8) }
                                Text("#" + orderLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { clipboard.setText(androidx.compose.ui.text.AnnotatedString(orderLabel)); android.widget.Toast.makeText(context, uiText(language, "تم نسخ رقم الطلب", "Order number copied", "ژمارەی داواکاری کۆپی کرا"), android.widget.Toast.LENGTH_SHORT).show() })
                                Text(formatIso(order.optString("created_at"), "yyyy-MM-dd HH:mm"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Box(Modifier.clip(RoundedCornerShape(50)).background(statusColor.copy(alpha = 0.15f)).padding(horizontal = 12.dp, vertical = 5.dp)) {
                                Text(statusLabel, color = statusColor, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                        OrderTimeline(order.optString("status"), language)
                        val lines = order.optJSONArray("items") ?: JSONArray()
                        (0 until minOf(lines.length(), 4)).forEach { k ->
                            val line = lines.optJSONObject(k) ?: JSONObject()
                            Text("${line.optInt("quantity")} × ${line.optString("title")}", style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                        }
                        if (lines.length() > 4) Text("+${lines.length() - 4}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        HorizontalDivider()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(uiText(language, "الإجمالي", "Total", "کۆی گشتی"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("$total ${order.optString("currency_code")}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                        }
                        if (orderGroup(order.optString("status")) == "done") OutlinedButton(onClick = { reviewOrder = order }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                            Icon(Icons.Default.Star, null, Modifier.size(18.dp), tint = SouqPalette.Copper)
                            Spacer(Modifier.width(8.dp))
                            Text(uiText(language, "قيّم المتجر", "Rate the store", "هەڵسەنگاندنی فرۆشگا"))
                        }
                    }
                }
            }
        }
        }
    }
    val reviewTarget = reviewOrder
    if (reviewTarget != null) {
        var ratings by remember(reviewTarget) { mutableStateOf(listOf(5, 5, 5, 5, 5)) }
        var comment by remember(reviewTarget) { mutableStateOf("") }
        var sending by remember(reviewTarget) { mutableStateOf(false) }
        var reviewMessage by remember(reviewTarget) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!sending) reviewOrder = null },
            shape = RoundedCornerShape(28.dp),
            title = { Text(uiText(language, "قيّم تجربتك", "Rate your experience", "ئەزموونەکەت هەڵبسەنگێنە")) },
            text = {
                Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val criteria = listOf(
                        uiText(language, "جودة المنتج", "Product quality", "کوالیتی بەرهەم"),
                        uiText(language, "مطابقة الوصف", "Matches description", "هاوتایی وەسف"),
                        uiText(language, "سرعة التوصيل", "Delivery speed", "خێرایی گەیاندن"),
                        uiText(language, "التواصل", "Communication", "پەیوەندی"),
                        uiText(language, "خدمة ما بعد البيع", "After-sales service", "خزمەتگوزاری دوای فرۆشتن")
                    )
                    criteria.forEachIndexed { i, label ->
                        Column {
                            Text(label, style = MaterialTheme.typography.labelLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                (1..5).forEach { star ->
                                    Icon(Icons.Default.Star, contentDescription = "$star", tint = if (star <= ratings[i]) SouqPalette.Copper else MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.size(36.dp).clickable { ratings = ratings.toMutableList().also { it[i] = star } })
                                }
                            }
                        }
                    }
                    OutlinedTextField(comment, { comment = it.take(500) }, modifier = Modifier.fillMaxWidth(), minLines = 2, shape = RoundedCornerShape(16.dp), label = { Text(uiText(language, "تعليقك (اختياري)", "Your comment (optional)", "تێبینیەکەت (ئارەزوومەندانە)")) })
                    if (reviewMessage.isNotBlank()) Text(reviewMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
                }
            },
            confirmButton = {
                TextButton(enabled = !sending, onClick = {
                    scope.launch {
                        sending = true
                        val r = withContext(Dispatchers.IO) { ApiClient.submitStoreReview(context, reviewTarget.optString("order_id"), ratings[0], ratings[1], ratings[2], ratings[3], ratings[4], comment.trim()) }
                        sending = false
                        if (r.ok) {
                            reviewOrder = null
                            android.widget.Toast.makeText(context, uiText(language, "شكراً لتقييمك", "Thanks for your review", "سوپاس بۆ هەڵسەنگاندنەکەت"), android.widget.Toast.LENGTH_SHORT).show()
                        } else reviewMessage = authApiErrorMessage(r.status, r.body, language)
                    }
                }) { Text(if (sending) "…" else uiText(language, "إرسال", "Submit", "ناردن"), fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(enabled = !sending, onClick = { reviewOrder = null }) { Text(uiText(language, "إلغاء", "Cancel", "هەڵوەشاندنەوە")) } }
        )
    }
}

@Composable
private fun HomeMarketplace(language: String, isMerchant: Boolean, onNavigate: (Screen) -> Unit) {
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

    // ---------- marketplace state (seeded from the local cache for instant, offline-friendly start) ----------
    var trending by remember { mutableStateOf(runCatching { JSONArray(SouqCache.load(context, "home_trending") ?: "[]") }.getOrDefault(JSONArray())) }
    var fresh by remember { mutableStateOf(runCatching { JSONArray(SouqCache.load(context, "home_fresh") ?: "[]") }.getOrDefault(JSONArray())) }
    var featuredStores by remember { mutableStateOf(runCatching { JSONArray(SouqCache.load(context, "home_stores") ?: "[]") }.getOrDefault(JSONArray())) }
    var reelItems by remember { mutableStateOf(runCatching { JSONArray(SouqCache.load(context, "home_reels") ?: "[]") }.getOrDefault(JSONArray())) }
    var categoryNames by remember { mutableStateOf(SouqCache.load(context, "home_categories")?.let { cached -> runCatching { homeCategoryLabels(cached) }.getOrNull() } ?: listOf<String>()) }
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
        if (categoryResult.ok) {
            categoryNames = homeCategoryLabels(categoryResult.body)
            SouqCache.save(context, "home_categories", categoryResult.body)
        }
        val trendingResult = withContext(Dispatchers.IO) { ApiClient.smartSearch(context, "", sort = "best_selling", locale = language) }
        if (trendingResult.ok) {
            trending = homeProductsOf(trendingResult.body)
            featuredStores = runCatching { JSONObject(trendingResult.body).optJSONArray("stores") ?: JSONArray() }.getOrDefault(JSONArray())
            SouqCache.save(context, "home_trending", trending.toString())
            SouqCache.save(context, "home_stores", featuredStores.toString())
        }
        val freshResult = withContext(Dispatchers.IO) { ApiClient.smartSearch(context, "", sort = "newest", locale = language) }
        if (freshResult.ok) {
            fresh = homeProductsOf(freshResult.body)
            if (featuredStores.length() == 0) featuredStores = runCatching { JSONObject(freshResult.body).optJSONArray("stores") ?: JSONArray() }.getOrDefault(JSONArray())
            SouqCache.save(context, "home_fresh", fresh.toString())
            SouqCache.save(context, "home_stores", featuredStores.toString())
        }
        val reelsResult = withContext(Dispatchers.IO) { ApiClient.reels(context) }
        if (reelsResult.ok) {
            reelItems = homeReelsOf(reelsResult.body)
            SouqCache.save(context, "home_reels", reelItems.toString())
        }
        homeLoading = false
        // With a local cache in place, only show the error card when there is nothing at all to show.
        if (!trendingResult.ok && !freshResult.ok && trending.length() == 0 && fresh.length() == 0) {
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

/** Horizontal product carousel used by the home page sections. */
@Composable
private fun HomeProductRail(items: JSONArray, language: String, onOpen: () -> Unit) {
    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(items.length()) { index ->
            val product = items.optJSONObject(index) ?: JSONObject()
            val title = product.optString("title").ifBlank { uiText(language, "منتج", "Product", "بەرهەم") }
            val store = product.optString("store_name")
            val currency = product.optString("currency_code").ifBlank { "USD" }
            val price = homePriceText(product, currency)
            val rating = product.optString("average_rating").takeIf { it.isNotBlank() && it != "null" && it != "0.0" }
            val badge = product.optString("badge").takeIf { it.isNotBlank() && it != "null" }
            SouqProductCard(
                title = title,
                storeName = store,
                priceText = price,
                modifier = Modifier.width(172.dp),
                imageUrl = homeProductImage(product),
                rating = rating,
                badge = badge,
                onClick = onOpen
            )
        }
    }
}

/** Lightweight shimmer-style placeholder shown while the first product page loads. */
@Composable
private fun HomeProductSkeletonRow() {
    val base = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(3) {
            Column(
                Modifier.width(172.dp).clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surface).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(16.dp)).background(base))
                Box(Modifier.fillMaxWidth(0.85f).height(12.dp).clip(RoundedCornerShape(6.dp)).background(base))
                Box(Modifier.fillMaxWidth(0.55f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(base))
                Box(Modifier.fillMaxWidth(0.4f).height(14.dp).clip(RoundedCornerShape(6.dp)).background(base))
            }
        }
    }
}

/** Extracts a product array from any of the shapes the API may return. */
private fun homeProductsOf(body: String): JSONArray = runCatching {
    val trimmed = body.trim()
    if (trimmed.startsWith("[")) JSONArray(trimmed)
    else {
        val obj = JSONObject(trimmed)
        obj.optJSONArray("products") ?: obj.optJSONArray("items") ?: obj.optJSONArray("results") ?: JSONArray()
    }
}.getOrDefault(JSONArray())

/** Extracts the reels array from the reels endpoint payload. */
private fun homeReelsOf(body: String): JSONArray = runCatching {
    val trimmed = body.trim()
    if (trimmed.startsWith("[")) JSONArray(trimmed)
    else {
        val obj = JSONObject(trimmed)
        obj.optJSONArray("reels") ?: obj.optJSONArray("items") ?: obj.optJSONArray("data") ?: JSONArray()
    }
}.getOrDefault(JSONArray())

/** Reads category labels defensively; falls back to an empty list. */
private fun homeCategoryLabels(body: String): List<String> = runCatching {
    val trimmed = body.trim()
    val array = if (trimmed.startsWith("[")) JSONArray(trimmed) else {
        val obj = JSONObject(trimmed)
        obj.optJSONArray("categories") ?: obj.optJSONArray("items") ?: obj.optJSONArray("data") ?: JSONArray()
    }
    (0 until array.length()).mapNotNull { index ->
        val item = array.optJSONObject(index) ?: return@mapNotNull null
        item.optString("name").ifBlank { item.optString("label") }.ifBlank { item.optString("title") }.ifBlank { item.optString("slug") }.takeIf { it.isNotBlank() }
    }.distinct().take(12)
}.getOrDefault(emptyList())

/** Curated category rail used until the server returns its own taxonomy. */
private fun homeDefaultCategories(language: String): List<String> = listOf(
    uiText(language, "إلكترونيات", "Electronics", "ئەلیکترۆنی"),
    uiText(language, "أزياء", "Fashion", "جلوبەرگ"),
    uiText(language, "منزل", "Home", "ماڵ"),
    uiText(language, "جمال", "Beauty", "جوانی"),
    uiText(language, "رياضة", "Sports", "وەرزش"),
    uiText(language, "سيارات", "Cars", "ئۆتۆمبێل"),
    uiText(language, "كتب", "Books", "کتێب"),
    uiText(language, "أطفال", "Kids", "منداڵان")
)

/** Maps a category label to a representative icon. */
private fun homeCategoryIcon(label: String): androidx.compose.ui.graphics.vector.ImageVector {
    val key = label.lowercase()
    return when {
        key.contains("elect") || key.contains("إلكتر") || key.contains("ئەلیکتر") || key.contains("phone") || key.contains("هاتف") -> Icons.Default.Devices
        key.contains("fashion") || key.contains("أزياء") || key.contains("جلوب") || key.contains("cloth") || key.contains("ملابس") -> Icons.Default.Checkroom
        key.contains("home") || key.contains("منزل") || key.contains("ماڵ") || key.contains("furnit") || key.contains("أثاث") -> Icons.Default.Chair
        key.contains("beauty") || key.contains("جمال") || key.contains("جوانی") || key.contains("cosmet") -> Icons.Default.Spa
        key.contains("sport") || key.contains("رياض") || key.contains("وەرزش") -> Icons.Default.SportsSoccer
        key.contains("car") || key.contains("سيار") || key.contains("ئۆتۆ") -> Icons.Default.DirectionsCar
        key.contains("book") || key.contains("كتب") || key.contains("کتێب") -> Icons.Default.MenuBook
        key.contains("kid") || key.contains("أطفال") || key.contains("منداڵ") || key.contains("toy") -> Icons.Default.Toys
        key.contains("pet") || key.contains("حيوان") -> Icons.Default.Pets
        key.contains("food") || key.contains("طعام") || key.contains("غذ") -> Icons.Default.Restaurant
        else -> Icons.Default.Category
    }
}

/** Best-effort image URL for a product payload. */
private fun homeProductImage(product: JSONObject): String? {
    val direct = product.optString("image_url").ifBlank { product.optString("thumbnail_url") }.ifBlank { product.optString("media_url") }
    if (direct.startsWith("http")) return direct
    val media = product.optJSONArray("media") ?: return null
    for (i in 0 until media.length()) {
        val value = media.optString(i)
        if (value.startsWith("http")) return value
    }
    return null
}

/** Formats a minor-unit price with its currency code. */
private fun homePriceText(product: JSONObject, currency: String): String {
    val minor = product.optLong("price_minor", -1L)
    if (minor < 0) {
        val raw = product.optString("price")
        return if (raw.isBlank() || raw == "null") "—" else "$raw $currency"
    }
    return "${formatMinor(minor)} $currency"
}

@Composable
private fun PremiumCategoryCard(modifier: Modifier, title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, onClick: () -> Unit) {
    Card(modifier.heightIn(min=132.dp).clickable(onClick=onClick),shape=RoundedCornerShape(22.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface),elevation=CardDefaults.cardElevation(defaultElevation=2.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(46.dp).background(MaterialTheme.colorScheme.primaryContainer,RoundedCornerShape(15.dp)),contentAlignment=Alignment.Center){Icon(icon,null,tint=MaterialTheme.colorScheme.onPrimaryContainer,modifier=Modifier.size(27.dp))}
            Text(title,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
            Text(subtitle,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun QuickActionCard(modifier: Modifier, title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, onClick: () -> Unit) {
    Card(modifier.clickable(onClick=onClick),shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
        Column(Modifier.fillMaxWidth().padding(vertical=14.dp,horizontal=8.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(7.dp)) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primaryContainer),contentAlignment=Alignment.Center){
                Icon(icon,null,modifier=Modifier.size(22.dp),tint=MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Text(title,style=MaterialTheme.typography.labelMedium,fontWeight=FontWeight.SemiBold,maxLines=1,color=MaterialTheme.colorScheme.onSurface)
        }
    }
}

internal fun uiText(language: String, arabic: String, english: String, kurdish: String = arabic): String = when(language) {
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
    var productQty by remember { mutableIntStateOf(1) }
    var productQuery by remember { mutableStateOf("") }
    var productSort by remember { mutableStateOf("default") }
    LaunchedEffect(selectedProduct.optString("product_id")) { productQty = 1 }
    BackHandler(enabled = selectedStoreId.isNotBlank()) { if (selectedProduct.length() > 0) selectedProduct = JSONObject() else { selectedStoreId = ""; storeProfile = JSONObject(); selectedProduct = JSONObject() } }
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
        SouqPageHeader("المتاجر المعتمدة", "اعثر على تجار موثوقين وتصفّح منتجاتهم", eyebrow = "STORES")
        // شريط الثقة: يشرح لماذا هذه المتاجر موثوقة
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(SouqBrandGradient).padding(horizontal = 16.dp, vertical = 13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                    Icon(SouqIcons.Store, null, Modifier.size(21.dp), tint = Color(0xFFF2C14E))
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
        if (!busy && selectedStoreId.isBlank() && stores.length() == 0 && status.startsWith("تم العثور على 0")) {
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
                                    status = "تعذر فتح المتجر (${r.code}): ${r.body}"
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
                                Text("${store.optInt("product_count")} منتج", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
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
                        Text("⭐ ${reviewSummary.optString("overall")} / 5 • ${reviewSummary.optInt("review_count")} تقييم",fontWeight=FontWeight.Bold)
                        Text("${reviewSummary.optInt("verified_count")} عملية شراء موثقة",style=MaterialTheme.typography.labelSmall)
                        Text("جودة المنتج ${reviewSummary.optString("product_quality")} • مطابقة الوصف ${reviewSummary.optString("description_match")}",style=MaterialTheme.typography.bodySmall)
                        Text("سرعة التوصيل ${reviewSummary.optString("delivery_speed")} • التعامل ${reviewSummary.optString("communication")} • ما بعد البيع ${reviewSummary.optString("after_sales")}",style=MaterialTheme.typography.bodySmall)
                    }
                }
                val recentReviews=storeReviewData.optJSONArray("reviews")?:JSONArray()
                (0 until minOf(recentReviews.length(),3)).forEach { reviewIndex -> val review=recentReviews.optJSONObject(reviewIndex)?:JSONObject(); Text("✓ شراء موثق • الجودة ${review.optInt("product_quality")}/5 • التوصيل ${review.optInt("delivery_speed")}/5",style=MaterialTheme.typography.labelSmall); if(review.optString("body").isNotBlank()&&review.optString("body")!="null") Text(review.optString("body"),style=MaterialTheme.typography.bodySmall) }
            } else Text("لا توجد تقييمات موثقة لهذا المتجر بعد.",style=MaterialTheme.typography.bodySmall)

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(storeProfile.optLong("follower_count").toString() to uiText(language, "متابع", "Followers", "شوێنکەوتوو"), storeProfile.optInt("product_count").toString() to uiText(language, "منتج", "Products", "بەرهەم")).forEach { (value, label) ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (storeProfile.optString("contact_phone").isNotBlank() && storeProfile.optString("contact_phone") != "null") Text("التواصل: ${storeProfile.optString("contact_phone")}")
            if (storeProfile.optString("address").isNotBlank() && storeProfile.optString("address") != "null") Text("العنوان: ${storeProfile.optString("address")}")
            Button(enabled = !busy && selectedStoreId.isNotBlank(), onClick = { scope.launch {
                busy = true
                try {
                    val r = withContext(Dispatchers.IO) { ApiClient.startConversation(context, selectedStoreId, "استفسار عن المتجر") }
                    if (r.ok) onNavigate(Screen.CHATS) else status = "تعذر بدء محادثة مع المتجر (${r.code}): ${r.body}"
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
                            } else status = "تعذر فتح المنتج (${r.code}): ${r.body}"
                        } catch (_: Exception) { status = "تعذر الاتصال بالخادم أثناء فتح المنتج." }
                        finally { busy = false }
                    }
                }, shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(2.dp)) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(product.optString("title"), fontWeight = FontWeight.SemiBold, maxLines = 2)
                            Text("المتوفر ${product.optLong("quantity_available")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                Button(enabled = !busy && price.optString("currency_code").length == 3, onClick = { scope.launch { busy = true; val r = withContext(Dispatchers.IO) { ApiClient.addToCart(context, selectedProduct.optString("product_id"), price.optString("currency_code"), productQty) }; busy = false; if (r.ok) onNavigate(Screen.CART) else status = "تعذر إضافة المنتج للسلة: ${r.body}" } }, modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(18.dp)) { Icon(SouqIcons.Bag, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text(uiText(language, "أضف إلى السلة", "Add to cart", "زیادکردن بۆ سەبەتە") + " • ${formatMinor(price.optLong("amount_minor") * productQty)} ${price.optString("currency_code")}", fontWeight = FontWeight.Bold) }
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
private fun CartCheckoutScreen(language: String, onNavigate: (Screen) -> Unit) {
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
    val checkoutPrefs = remember { context.getSharedPreferences("gsq_checkout", android.content.Context.MODE_PRIVATE) }
    fun reloadCart() { scope.launch { val r = withContext(Dispatchers.IO) { ApiClient.cartView(context) }; if (r.ok) try { cart = JSONObject(r.body) } catch (_: Exception) { status = "بيانات السلة غير صالحة" } else status = "تعذر تحميل السلة: ${r.body}" } }
    // The server only offers "add" and "clear", so editing a line = clear the cart and re-add the wanted lines.
    fun rewriteCart(changedIndex: Int, newQuantity: Int) {
        if (busy) return
        scope.launch {
            busy = true
            val current = cart.optJSONArray("items") ?: JSONArray()
            val cartCurrency = cart.optString("currency_code", "EUR")
            val desired = (0 until current.length()).mapNotNull { k ->
                val line = current.optJSONObject(k) ?: return@mapNotNull null
                val qty = if (k == changedIndex) newQuantity else line.optInt("quantity")
                if (qty <= 0) null else line.optString("product_id") to qty
            }
            var failed = false
            withContext(Dispatchers.IO) {
                if (!ApiClient.clearCart(context).ok) failed = true
                else for ((productId, qty) in desired) { if (!ApiClient.addToCart(context, productId, cartCurrency, qty).ok) { failed = true; break } }
                Unit
            }
            status = if (failed) uiText(language, "تعذر تعديل السلة؛ راجع محتوياتها.", "Could not update the cart; please review it.", "نەتوانرا سەبەتە نوێ بکرێتەوە؛ پێداچوونەوەی بکە.") else ""
            busy = false
            reloadCart()
        }
    }
    LaunchedEffect(Unit) {
        reloadCart()
        addressLine = checkoutPrefs.getString("address", "").orEmpty()
        val p = withContext(Dispatchers.IO) { ApiClient.profile(context) }
        if (p.ok) try { val profile = JSONObject(p.body); recipient = profile.optString("display_name").takeIf { it.isNotBlank() && it != "null" } ?: profile.optString("username"); phone = profile.optString("phone_e164").takeIf { it != "null" } ?: ""; countryId = profile.optString("country_id").takeIf { it != "null" } ?: "" } catch (_: Exception) { }
        val c = withContext(Dispatchers.IO) { ApiClient.countries(context) }
        if (c.ok) try { countries = JSONObject(c.body).optJSONArray("data") ?: JSONArray(); if (countryId.isBlank() && countries.length() > 0) countryId = countries.optJSONObject(0)?.optString("id") ?: ""; val selected = (0 until countries.length()).mapNotNull { countries.optJSONObject(it) }.firstOrNull { it.optString("id") == countryId }; if (selected != null) { val names = selected.optJSONObject("names") ?: JSONObject(); countryName = names.optString(language).takeIf { it.isNotBlank() } ?: names.optString("en") } } catch (_: Exception) { }
    }
    val items = cart.optJSONArray("items") ?: JSONArray()
    val currency = cart.optString("currency_code", "EUR")
    val subtotal = (0 until items.length()).sumOf { items.optJSONObject(it)?.optLong("line_total_minor") ?: 0L }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (items.length() == 0) {
            SouqEmptyState(SouqIcons.Bag, uiText(language, "السلة فارغة", "Your cart is empty", "سەبەتەکەت بەتاڵە"), uiText(language, "افتح المتاجر وأضف المنتجات التي تريدها", "Browse stores and add what you like", "فرۆشگاکان بکەرەوە و بەرهەمی دڵخواز زیاد بکە"))
            Button(onClick = { onNavigate(Screen.STORES) }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text(uiText(language, "تصفّح المتاجر", "Browse stores", "گەڕان بە فرۆشگاکان")) }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SouqAvatarInitial(cart.optString("store_name"), 40.dp)
                Column(Modifier.weight(1f)) {
                    Text(cart.optString("store_name"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(uiText(language, "${items.length()} منتجات في السلة", "${items.length()} items in your cart", "${items.length()} بەرهەم لە سەبەتەکەت"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            (0 until items.length()).forEach { idx ->
                val item = items.optJSONObject(idx) ?: JSONObject()
                val lineQty = item.optInt("quantity")
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(2.dp)) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(item.optString("title"), fontWeight = FontWeight.SemiBold, maxLines = 2)
                            Text("${formatMinor(item.optLong("price_minor"))} ${item.optString("currency_code")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { rewriteCart(idx, lineQty - 1) }, enabled = !busy && lineQty > 1, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.Remove, uiText(language, "إنقاص", "Decrease", "کەمکردنەوە"), Modifier.size(18.dp)) }
                                Text("$lineQty", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.widthIn(min = 24.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                IconButton(onClick = { rewriteCart(idx, minOf(lineQty + 1, 1000)) }, enabled = !busy && lineQty < 1000, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.Add, uiText(language, "زيادة", "Increase", "زیادکردن"), Modifier.size(18.dp)) }
                            }
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${formatMinor(item.optLong("line_total_minor"))} $currency", fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                            IconButton(onClick = { rewriteCart(idx, 0) }, enabled = !busy, modifier = Modifier.size(34.dp)) { Icon(Icons.Default.DeleteOutline, uiText(language, "حذف المنتج", "Remove item", "سڕینەوەی بەرهەم"), tint = MaterialTheme.colorScheme.tertiary) }
                        }
                    }
                }
            }
        }
        if (items.length() > 0) {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(uiText(language, "المجموع قبل الخصم", "Subtotal before discount", "کۆی پێش داشکاندن"))
                        Text("${formatMinor(subtotal)} $currency", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                    }
                    Text(uiText(language, "السلة تقبل منتجات متجر واحد في كل طلب حالياً.", "One store per order for now.", "لە هەر داواکارییەکدا تەنها بەرهەمی یەک فرۆشگا."), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            TextButton(enabled = !busy, onClick = { scope.launch { busy = true; val r = withContext(Dispatchers.IO) { ApiClient.clearCart(context) }; busy = false; status = if (r.ok) "تم إفراغ السلة" else "تعذر إفراغ السلة"; if (r.ok) reloadCart() } }) { Text(uiText(language, "إفراغ السلة", "Clear cart", "بەتاڵکردنی سەبەتە")) }
            HorizontalDivider()
            SouqSectionHeader(uiText(language, "بيانات التوصيل", "Delivery details", "زانیاری گەیاندن"), uiText(language, "أين نرسل طلبك؟", "Where should we send your order?", "بۆ کوێ داواکارییەکەت بنێرین؟"))
            OutlinedTextField(recipient, { recipient = it }, Modifier.fillMaxWidth(), label = { Text(uiText(language, "اسم المستلم", "Recipient name", "ناوی وەرگر")) }, leadingIcon = { Icon(SouqIcons.Profile, null) }, singleLine = true, shape = RoundedCornerShape(16.dp))
            OutlinedTextField(phone, { phone = it }, Modifier.fillMaxWidth(), label = { Text(uiText(language, "رقم الهاتف الدولي +34...", "International phone +34...", "ژمارەی نێودەوڵەتی +34...")) }, singleLine = true, shape = RoundedCornerShape(16.dp),
                isError = phone.isNotBlank() && !phone.matches(Regex("^\\+[1-9][0-9]{6,14}$")),
                supportingText = if (phone.isNotBlank() && !phone.matches(Regex("^\\+[1-9][0-9]{6,14}$"))) ({ Text(uiText(language, "الصيغة الصحيحة: +34600000000", "Correct format: +34600000000", "شێوازی دروست: +34600000000")) }) else null)
            Box {
                OutlinedButton(onClick = { countryExpanded = true }, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(16.dp)) { Text(countryName) }
                DropdownMenu(countryExpanded, onDismissRequest = { countryExpanded = false }) {
                    (0 until countries.length()).forEach { idx -> val country = countries.optJSONObject(idx) ?: JSONObject(); val names = country.optJSONObject("names") ?: JSONObject(); val label = names.optString(language).takeIf { it.isNotBlank() } ?: names.optString("en"); DropdownMenuItem(text = { Text(label) }, onClick = { countryId = country.optString("id"); countryName = label; countryExpanded = false }) }
                }
            }
            OutlinedTextField(addressLine, { addressLine = it }, Modifier.fillMaxWidth(), label = { Text(uiText(language, "العنوان بالتفصيل", "Full address", "ناونیشانی تەواو")) }, minLines = 2, shape = RoundedCornerShape(16.dp))
            OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text(uiText(language, "ملاحظة للمتجر (اختياري)", "Note to the store (optional)", "تێبینی بۆ فرۆشگا (ئارەزوومەندانە)")) }, shape = RoundedCornerShape(16.dp))
            SouqSectionHeader(uiText(language, "كوبون الخصم", "Discount coupon", "کوپۆنی داشکاندن"), uiText(language, "يُطبّق عند تأكيد الطلب", "Applied when you confirm the order", "کاتی دووپاتکردنەوەی داواکاری جێبەجێ دەکرێت"))
            OutlinedTextField(couponCode, { couponCode = it.uppercase().filter { c -> c in 'A'..'Z' || c in '0'..'9' || c == '_' || c == '-' }.take(40) }, Modifier.fillMaxWidth(), label = { Text(uiText(language, "أدخل رمز الكوبون", "Enter coupon code", "کۆدی کوپۆن بنووسە")) }, singleLine = true, shape = RoundedCornerShape(16.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.secondaryContainer).padding(12.dp)) { Text(uiText(language, "الشحن غير مفعّل حالياً؛ الطلب سيُنشأ بانتظار تهيئة مزود الدفع والشحن.", "Shipping is not active yet; the order will be created and wait for payment and shipping setup.", "گەیاندن هێشتا چالاک نییە؛ داواکاری دروست دەکرێت و چاوەڕێی ڕێکخستنی پارەدان و گەیاندن دەکات."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer) }
            val missingFields = buildList {
                if (recipient.isBlank()) add(uiText(language, "اسم المستلم", "recipient", "ناوی وەرگر"))
                if (!phone.matches(Regex("^\\+[1-9][0-9]{6,14}$"))) add(uiText(language, "رقم الهاتف", "phone", "ژمارەی تەلەفۆن"))
                if (countryId.isBlank()) add(uiText(language, "الدولة", "country", "وڵات"))
                if (addressLine.isBlank()) add(uiText(language, "العنوان", "address", "ناونیشان"))
            }
            if (missingFields.isNotEmpty()) Text(uiText(language, "أكمل: ", "Complete: ", "تەواوی بکە: ") + missingFields.joinToString("، "), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
            Button(enabled = !busy && recipient.isNotBlank() && phone.matches(Regex("^\\+[1-9][0-9]{6,14}$")) && countryId.isNotBlank() && addressLine.isNotBlank(), onClick = {
                scope.launch {
                    busy = true
                    val address = JSONObject().put("recipient_name", recipient.trim()).put("phone_e164", phone.trim()).put("country_id", countryId).put("address_line1", addressLine.trim())
                    val result = withContext(Dispatchers.IO) { ApiClient.checkout(context, address, note, couponCode) }
                    busy = false
                    if (result.ok) { val orderId = try { JSONObject(result.body).optString("id") } catch (_: Exception) { "" }; checkoutPrefs.edit().putString("address", addressLine.trim()).apply(); status = "تم إنشاء الطلب $orderId. حالته بانتظار الدفع، والدفع الإلكتروني لم يُفعّل بعد."; couponCode = ""; reloadCart() }
                    else status = "لم يكتمل الطلب: ${result.body}"
                }
            }, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(18.dp)) { if (busy) { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary); Spacer(Modifier.width(10.dp)) }; Text(if (busy) "…" else uiText(language, "تأكيد الطلب", "Confirm order", "دووپاتکردنەوەی داواکاری") + " • ${formatMinor(subtotal)} $currency", fontWeight = FontWeight.Bold) }
        }
        if (status.isNotBlank()) Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (status.startsWith("تم")) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer).padding(12.dp)) {
            Text(status, style = MaterialTheme.typography.bodySmall, color = if (status.startsWith("تم")) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onTertiaryContainer)
        }
        if (status.startsWith("تم إنشاء الطلب")) Button(onClick = { onNavigate(Screen.ORDERS) }, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp)) { Text(uiText(language, "عرض طلباتي", "View my orders", "بینینی داواکارییەکانم"), fontWeight = FontWeight.Bold) }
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

@Composable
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
        SouqDateField(couponStartDate, { couponStartDate = it }, "بداية الصلاحية", Modifier.fillMaxWidth(), yearRange = java.time.Year.now().value..(java.time.Year.now().value + 10))
        SouqDateField(couponEndDate, { couponEndDate = it }, "نهاية الصلاحية", Modifier.fillMaxWidth(), yearRange = java.time.Year.now().value..(java.time.Year.now().value + 10))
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
        SouqDateField(promotionStartDate, { promotionStartDate = it }, "بداية العرض", Modifier.fillMaxWidth(), yearRange = java.time.Year.now().value..(java.time.Year.now().value + 10))
        SouqDateField(promotionEndDate, { promotionEndDate = it }, "نهاية العرض", Modifier.fillMaxWidth(), yearRange = java.time.Year.now().value..(java.time.Year.now().value + 10))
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
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (feedItems.length() == 0 && !loading) SouqEmptyState(Icons.Default.People, uiText(language,"لا توجد منشورات بعد","No posts yet","هێشتا بابەت نییە"), status) else Text(status,style=MaterialTheme.typography.bodySmall)
        LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            items(feedItems.length()) { index ->
                val entry=feedItems.optJSONObject(index) ?: JSONObject()
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(2.dp)) { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val authorName = entry.optString("display_name").ifBlank { entry.optString("username") }.ifBlank { "حساب" }
                        val isReelEntry = entry.optString("content_type") == "reel"
                        SouqAvatarInitial(authorName, 40.dp)
                        Column(Modifier.weight(1f)) {
                            Text(authorName, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text("@${entry.optString("username")}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Box(Modifier.clip(RoundedCornerShape(50)).background(if (isReelEntry) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 10.dp, vertical = 4.dp)) { Text(if (isReelEntry) "Reel" else "منشور", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold) }
                    }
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
                    if(entry.optString("store_id").isNotBlank() && entry.optString("store_id")!="null") Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Icon(SouqIcons.Store, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary); Text("محتوى مرتبط بمتجر تاجر", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) }
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { Icon(SouqIcons.Heart, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant); Text("${entry.optInt("like_count")}", style = MaterialTheme.typography.labelMedium) }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { Icon(SouqIcons.Chat, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant); Text("${entry.optInt("comment_count")}", style = MaterialTheme.typography.labelMedium) }
                    }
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
        if (result.ok) try { imageUrl = ApiClient.mediaDownloadUrl(context, JSONObject(result.body).optString("download_url")) } catch (_: Exception) { imageUrl = "" }
    }
    if (imageUrl.startsWith("http")) AsyncImage(model=imageUrl,contentDescription="وسائط اجتماعية",modifier=Modifier.fillMaxWidth().heightIn(max=320.dp),contentScale=ContentScale.Crop)
}

@Composable
private fun ProfileGridEmpty(title: String, subtitle: String, actionLabel: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onAction: () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 30.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(64.dp).background(SouqPalette.Copper.copy(alpha = 0.14f), RoundedCornerShape(32.dp)).border(1.dp, SouqPalette.Copper.copy(alpha = 0.35f), RoundedCornerShape(32.dp)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = SouqPalette.Copper, modifier = Modifier.size(30.dp))
            }
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Button(onClick = onAction, shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = SouqPalette.Copper, contentColor = Color(0xFF071D18))) {
                Text(actionLabel, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
/** Instagram-style tappable header stat (posts / followers / following). */
@Composable
private fun ProfileHeaderStat(count: String, label: String, enabled: Boolean = true, onClick: (() -> Unit)? = null) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(enabled = enabled && onClick != null) { onClick?.invoke() }.padding(horizontal = 6.dp, vertical = 4.dp)) {
        Text(count, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface)
        Text(label, style = MaterialTheme.typography.labelSmall, color = SouqPalette.Muted)
    }
}

private fun ProfilePostCell(post: JSONObject, modifier: Modifier = Modifier, onClick: () -> Unit = {}) {
    val context = LocalContext.current
    val media = post.optJSONArray("media") ?: JSONArray()
    val firstMedia = if (media.length() > 0) media.optString(0) else ""
    var imageUrl by remember(firstMedia) { mutableStateOf("") }
    LaunchedEffect(firstMedia) {
        if (firstMedia.isBlank() || firstMedia == "null") return@LaunchedEffect
        val result = withContext(Dispatchers.IO) { ApiClient.signMedia(context, firstMedia, false) }
        if (result.ok) try { imageUrl = ApiClient.mediaDownloadUrl(context, JSONObject(result.body).optString("download_url")) } catch (_: Exception) { }
    }
    val body = souqCleanText(post.optString("body"))
    Box(modifier.aspectRatio(1f).clip(RoundedCornerShape(14.dp)).clickable { onClick() }) {
        Box(Modifier.fillMaxSize().background(SouqPalette.PetrolDeep))
        if (imageUrl.startsWith("http")) AsyncImage(model = imageUrl, contentDescription = "منشور", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(SouqPalette.Petrol, SouqPalette.PetrolSoft))), contentAlignment = Alignment.Center) {
            Text(body.ifBlank { "…" }, color = SouqPalette.Ivory, style = MaterialTheme.typography.bodySmall, maxLines = 4, textAlign = TextAlign.Center, modifier = Modifier.padding(8.dp))
        }
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC071D18)))).padding(horizontal = 8.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Icon(SouqIcons.Heart, null, Modifier.size(13.dp), tint = Color.White)
                    Text("${post.optInt("like_count")}", color = Color.White, style = MaterialTheme.typography.labelSmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Icon(SouqIcons.Chat, null, Modifier.size(13.dp), tint = Color.White)
                    Text("${post.optInt("comment_count")}", color = Color.White, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun ProfileReelCell(reel: JSONObject, modifier: Modifier = Modifier, onClick: () -> Unit = {}) {
    val thumbnail = reel.optString("thumbnail_url")
    Box(modifier.aspectRatio(1f).clip(RoundedCornerShape(14.dp)).clickable { onClick() }) {
        Box(Modifier.fillMaxSize().background(SouqPalette.PetrolDeep))
        if (thumbnail.startsWith("https://")) AsyncImage(model = thumbnail, contentDescription = "Reel", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(SouqPalette.Petrol, SouqPalette.PetrolSoft))), contentAlignment = Alignment.Center) {
            Icon(SouqIcons.Reels, null, tint = SouqPalette.Copper, modifier = Modifier.size(28.dp))
        }
        Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.PlayArrow, null, tint = Color.White.copy(alpha = 0.92f), modifier = Modifier.size(30.dp))
        }
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC071D18)))).padding(horizontal = 8.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Icon(Icons.Default.Visibility, null, Modifier.size(13.dp), tint = Color.White)
                Text("${reel.optInt("view_count")}", color = Color.White, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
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
    var showCoords by remember { mutableStateOf(false) }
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
        item { SouqSectionHeader("المجتمع والتواصل", "منشورات، قصص، مجموعات، بحث ونشاط اجتماعي، مع الوسوم والإشارات.") }
        item { OutlinedTextField(postBody,{postBody=it},label={Text("ماذا تريد أن تنشر؟ استخدم #وسم و@اسم مستخدم")},modifier=Modifier.fillMaxWidth(),minLines=3,maxLines=6,shape=RoundedCornerShape(20.dp)) }
        item { OutlinedTextField(locationName,{locationName=it.take(120)},label={Text("الموقع (اختياري)")},modifier=Modifier.fillMaxWidth(),singleLine=true,shape=RoundedCornerShape(16.dp)) }
        item { TextButton(onClick={showCoords=!showCoords}) { Text(if (showCoords) "إخفاء الإحداثيات" else "إضافة إحداثيات الموقع (اختياري)") } }
        if (showCoords) item { Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) { OutlinedTextField(latitudeText,{latitudeText=it},label={Text("خط العرض (اختياري)")},modifier=Modifier.weight(1f)); OutlinedTextField(longitudeText,{longitudeText=it},label={Text("خط الطول (اختياري)")},modifier=Modifier.weight(1f)) } }
        item { Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha=0.5f)).padding(horizontal=14.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("للمتابعين فقط",fontWeight=FontWeight.SemiBold); Text("لن يرى المنشور إلا من يتابعك",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }
            Switch(checked=privatePost,onCheckedChange={privatePost=it})
        } }
        item { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Button(enabled=!busy && postBody.isNotBlank(),modifier=Modifier.weight(1f),onClick={scope.launch { busy=true; val r=withContext(Dispatchers.IO){ApiClient.createSocialPost(context,postBody,visibility=if(privatePost) "followers" else "public",locationName=locationName)}; busy=false; status=if(r.ok) "تم نشر المنشور." else "تعذر النشر: ${r.body}"; if(r.ok){postBody="";locationName="";refreshFeed()} }}) { Text("نشر") }
            OutlinedButton(enabled=!busy,onClick={postMediaPicker.launch("image/*")},modifier=Modifier.weight(1f),shape=RoundedCornerShape(14.dp)) { Text(uiText(language,"صور","Photos","وێنە")) }
            OutlinedButton(enabled=!busy,onClick={storyPicker.launch("image/*")},modifier=Modifier.weight(1f),shape=RoundedCornerShape(14.dp)) { Text(uiText(language,"قصة صورة","Photo story","ستۆری وێنە")) }
            OutlinedButton(enabled=!busy,onClick={videoStoryPicker.launch("video/*")},modifier=Modifier.weight(1f),shape=RoundedCornerShape(14.dp)) { Text(uiText(language,"قصة فيديو","Video story","ستۆری ڤیدیۆ")) }
        } }
        item { Text(status,style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary) }
        item { SouqSectionHeader("اكتشاف الأشخاص والمنشورات والوسوم", "ابحث عن حسابات ومنشورات ووسوم") }
        item { Row(verticalAlignment=Alignment.CenterVertically) { OutlinedTextField(searchText,{searchText=it},label={Text("ابحث عن شخص أو منشور أو #وسم")},modifier=Modifier.weight(1f)); TextButton(enabled=searchText.trim().length>=2,onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.socialSearch(context,searchText.trim())}; if(r.ok){searchResults=JSONArray(r.body);withContext(Dispatchers.IO){ApiClient.saveSearch(context,searchText.trim(),if(language in listOf("ar","en","ku","ku-Latn"))language else "ar")}} else status="فشل البحث." }}) { Text("بحث") } } }
        items(searchResults.length()) { index ->
            val result=searchResults.optJSONObject(index) ?: JSONObject()
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(2.dp)) { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
            items(hashtagFeed.length()) { i -> val p=hashtagFeed.optJSONObject(i) ?: JSONObject(); Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(2.dp)) { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { Text("@${p.optString("username")}",fontWeight=FontWeight.Bold); Text(p.optString("body")); val media=p.optJSONArray("media") ?: JSONArray(); (0 until media.length()).forEach { idx -> SocialMediaImage(media.optString(idx)) } } } }
        }
        item { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick={refreshStories()},modifier=Modifier.weight(1f)) { Text("عرض Stories") }
            OutlinedButton(onClick={refreshDirectChats()},modifier=Modifier.weight(1f)) { Text("المحادثات الخاصة") }
        } }
        items(stories.length()) { i ->
            val story=stories.optJSONObject(i) ?: JSONObject()
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(2.dp)) { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(2.dp)) { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
    if(commentPostId.isNotBlank()) AlertDialog(onDismissRequest={commentPostId="";replyToCommentId=""},title={Text(uiText(language, "التعليقات والردود", "Comments and replies", "لێدوان و وەڵامەکان"))},text={Column(Modifier.heightIn(max=360.dp)) {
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
private fun souqIconFor(screen: Screen): androidx.compose.ui.graphics.vector.ImageVector = when (screen) {
    Screen.HOME -> SouqIcons.Home
    Screen.STORES -> SouqIcons.Store
    Screen.REELS -> SouqIcons.Reels
    Screen.CHATS -> SouqIcons.Chat
    Screen.PROFILE -> SouqIcons.Profile
    Screen.SEARCH -> SouqIcons.Search
    Screen.CART -> SouqIcons.Bag
    else -> iconFor(screen)
}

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

/** Observable "set" of ids (Compose has no mutableStateSetOf). */
private class StateStringSet {
    private val map = mutableStateMapOf<String, Boolean>()
    fun add(id: String): Boolean { if (map.containsKey(id)) return false; map[id] = true; return true }
    fun remove(id: String) { map.remove(id) }
    operator fun contains(id: String): Boolean = map.containsKey(id)
}
