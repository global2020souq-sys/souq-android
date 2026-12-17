package com.globalsouq.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.clip
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.lifecycleScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import org.json.JSONObject

/** Render structured backend errors instead of dumping raw JSON into the auth UI. */
internal enum class Screen(val labelAr: String, val labelEn: String, val labelKu: String) {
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
        // Read the saved session (disk + Keystore) off the main thread before building the UI (AUDIT_REPORT #23).
        lifecycleScope.launch {
            val signedIn = withContext(Dispatchers.IO) { ApiClient.hasSession(applicationContext) }
            setContent { GlobalSouqApp(signedIn) }
        }
    }
}

@Composable
internal fun GlobalSouqApp(signedIn: Boolean) {
    val appContext = LocalContext.current
    val appPrefs = remember { appContext.getSharedPreferences("gsq_settings", android.content.Context.MODE_PRIVATE) }
    var language by remember { mutableStateOf(appPrefs.getString("language", "ar") ?: "ar") }
    var darkMode by remember { mutableStateOf(appPrefs.getBoolean("dark_mode", false)) }
    // Navigation state survives configuration changes (rotation) and process recreation.
    // A saved encrypted session puts the person straight into the app instead of the welcome screen.
    var screen by rememberSaveable { mutableStateOf(if (signedIn) Screen.HOME else Screen.WELCOME) }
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
            appContext.getSharedPreferences("gsq_auth_ui", android.content.Context.MODE_PRIVATE).edit().putBoolean("just_verified", false).apply()
            backStack.clear()
            screen = Screen.LOGIN
            loggingOut = false
            android.widget.Toast.makeText(appContext, uiText(language, "تم تسجيل الخروج", "Signed out", "چوویتە دەرەوە"), android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    // ApiClient already wiped the rejected session; leave the app for the sign-in screen.
    LaunchedEffect(Unit) {
        ApiClient.sessionExpired.collect {
            if (screen == Screen.LOGIN || loggingOut) return@collect
            backStack.clear()
            screen = Screen.LOGIN
            android.widget.Toast.makeText(appContext, uiText(language, "انتهت جلستك، سجّل الدخول مجدداً", "Your session has ended. Please sign in again.", "دانیشتنەکەت کۆتایی هات، دووبارە بچۆ ژوورەوە"), android.widget.Toast.LENGTH_LONG).show()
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
internal fun SouqBrandMark(modifier: Modifier = Modifier, showRing: Boolean = true, animated: Boolean = false) {
    SouqLogo3D(modifier = modifier, animated = animated, showTile = false)
}

internal fun formatIso(iso: String, pattern: String): String =
    runCatching { java.time.OffsetDateTime.parse(iso).atZoneSameInstant(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern(pattern)) }
        .getOrDefault(iso.take(16).replace('T', ' '))

internal fun formatMinor(minor: Long): String =
    runCatching { java.math.BigDecimal.valueOf(minor).movePointLeft(2).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString() }.getOrDefault(minor.toString())

@Composable
internal fun PremiumCategoryCard(modifier: Modifier, title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, onClick: () -> Unit) {
    Card(modifier.heightIn(min=132.dp).clickable(onClick=onClick),shape=RoundedCornerShape(22.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface),elevation=CardDefaults.cardElevation(defaultElevation=2.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(46.dp).background(MaterialTheme.colorScheme.primaryContainer,RoundedCornerShape(15.dp)),contentAlignment=Alignment.Center){Icon(icon,null,tint=MaterialTheme.colorScheme.onPrimaryContainer,modifier=Modifier.size(27.dp))}
            Text(title,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
            Text(subtitle,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun QuickActionCard(modifier: Modifier, title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, onClick: () -> Unit) {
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
internal fun SocialMediaImage(mediaId: String) {
    val context = LocalContext.current
    var imageUrl by remember(mediaId) { mutableStateOf("") }
    LaunchedEffect(mediaId) {
        val result = withContext(Dispatchers.IO) { ApiClient.signMedia(context, mediaId, false) }
        if (result.ok) try { imageUrl = ApiClient.mediaDownloadUrl(context, JSONObject(result.body).optString("download_url")) } catch (_: Exception) { imageUrl = "" }
    }
    if (imageUrl.startsWith("http")) AsyncImage(model=imageUrl,contentDescription="وسائط اجتماعية",modifier=Modifier.fillMaxWidth().heightIn(max=320.dp),contentScale=ContentScale.Crop)
}

@Composable
internal fun CategoryTile(modifier: Modifier, title: String, emoji: String, description: String, onClick: () -> Unit) {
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
internal fun FeatureList(language: String, features: List<String>) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) { items(features) { feature -> Card(Modifier.fillMaxWidth()) { Text(feature, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge) } } }
}
