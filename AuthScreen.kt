package com.globalsouq.app

import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.io.File
import androidx.compose.foundation.layout.*
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.animation.animateContentSize
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.net.Uri
import org.json.JSONObject

/** Keep client-side registration validation aligned with backend/database contracts. */
internal fun isValidRegistrationUsername(value: String): Boolean {
    val length = value.codePointCount(0, value.length)
    return length in 3..32 && value.all { it.isLetterOrDigit() || it == '_' || it == '.' || it == '-' }
}

internal fun isValidRegistrationEmail(value: String): Boolean {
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

internal fun isValidRegistrationPhone(e164: String): Boolean =
    e164.length in 8..16 && e164.startsWith('+') && e164.getOrNull(1)?.let { it in '1'..'9' } == true &&
        e164.drop(1).all { it in '0'..'9' }

internal fun isValidRegistrationBirthDate(value: String, today: LocalDate = LocalDate.now()): Boolean {
    val date = try { LocalDate.parse(value) } catch (_: DateTimeParseException) { return false }
    return !date.isBefore(LocalDate.of(1900, 1, 1)) && !date.isAfter(today.minusYears(14))
}

internal fun isValidRegistrationPassword(value: String): Boolean {
    val byteLength = value.toByteArray(Charsets.UTF_8).size
    return byteLength in 12..128 && '\u0000' !in value
}

internal fun passwordStrength(p: String): Int {
    var score = 0
    if (p.length >= 12) score++
    if (p.any { it.isUpperCase() } && p.any { it.isLowerCase() }) score++
    if (p.any { it.isDigit() }) score++
    if (p.any { !it.isLetterOrDigit() }) score++
    return score
}

@Composable
internal fun AuthScreen(screen: Screen, language: String, onNavigate: (Screen) -> Unit, onLanguage: (String) -> Unit) {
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
    var rememberMe by remember { mutableStateOf(prefs.getBoolean("remember_me", true)) }
    var agreedTerms by remember { mutableStateOf(false) }
    var apiUrl by remember { mutableStateOf(ApiClient.baseUrl(context)) }
    var apiConnectionMessage by remember { mutableStateOf("") }
    // Success is tracked explicitly (AUDIT_REPORT #15): translated messages no longer start with "تم".
    var successMessage by remember { mutableStateOf("") }
    BackHandler { if (!isLogin && challengeId.isNotBlank()) { challengeId = ""; otpCode = ""; statusMessage = "" } else if (!isLogin && stage > 0) stage-- else onNavigate(Screen.WELCOME) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val shake = remember { androidx.compose.animation.core.Animatable(0f) }
    val lastIdentifier = remember(isLogin) { prefs.getString("last_identifier", "").orEmpty() }
    LaunchedEffect(statusMessage) {
        if (statusMessage.isNotBlank() && statusMessage != successMessage) {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            repeat(3) { shake.animateTo(10f, androidx.compose.animation.core.tween(45)); shake.animateTo(-10f, androidx.compose.animation.core.tween(45)) }
            shake.animateTo(0f, androidx.compose.animation.core.tween(45))
        }
    }
    val countries = listOf("+1" to "US/CA", "+20" to "EG", "+44" to "UK", "+49" to "DE", "+90" to "TR", "+962" to "JO", "+964" to "IQ", "+965" to "KW", "+966" to "SA", "+971" to "AE", "+972" to "PS", "+973" to "BH", "+974" to "QA", "+961" to "LB", "+963" to "SY", "+212" to "MA", "+216" to "TN", "+213" to "DZ", "+218" to "LY", "+34" to "ES", "+33" to "FR")
    LaunchedEffect(isLogin) {
        identifier = if (isLogin && prefs.getBoolean("remember_me", true)) prefs.getString("last_identifier", "").orEmpty() else ""
        password = ""; confirmPassword = ""; stage = 0; statusMessage = ""; challengeId = ""; otpCode = ""; failedAttempts = 0
        if (isLogin && prefs.getBoolean("just_verified", false)) {
            statusMessage = uiText(language, "تم توثيق حسابك. سجّل الدخول الآن.", "Your account is verified. Sign in now.", "هەژمارەکەت پشتڕاستکرایەوە. ئێستا بچۆ ژوورەوە.").also { successMessage = it }
            prefs.edit().putBoolean("just_verified", false).apply()
        }
    }
    val title = when (language) {
        "en" -> if (isLogin) "Welcome back" else "Create your account"
        "ku" -> if (isLogin) "بەخێربێیتەوە" else "هەژمار دروست بکە"
        "ar" -> if (isLogin) "أهلاً بعودتك" else "إنشاء حساب جديد"
        else -> if (isLogin) "Welcome back" else "Create your account"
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
            try {
                val result = withContext(Dispatchers.IO) { ApiClient.login(context, identifier.trim(), password) }
                if (result.ok) {
                    if (rememberMe) prefs.edit().putString("last_identifier", identifier.trim()).apply()
                    else prefs.edit().remove("last_identifier").apply()
                    statusMessage = uiText(language, "تم تسجيل الدخول بنجاح.", "Signed in successfully.", "بە سەرکەوتوویی چوویتە ژوورەوە.").also { successMessage = it }
                    val mustChange = try { JSONObject(result.body).optBoolean("must_change_password", false) } catch (_: Exception) { false }
                    onNavigate(if (mustChange) Screen.PASSWORD_CHANGE else Screen.HOME)
                } else {
                    failedAttempts++
                    statusMessage = uiText(language, "تعذر تسجيل الدخول: ", "Could not sign in: ", "نەتوانرا بچیتە ژوورەوە: ") + authApiErrorMessage(result.status, result.body, language)
                }
            } finally {
                // The button must never stay disabled after an unexpected error.
                loading = false
            }
        }
    }
    fun doRegister() {
        if (loading) return
        if (!isValidRegistrationPassword(password)) { statusMessage = uiText(language, "كلمة المرور يجب أن تكون 12–128 بايتاً، وفق متطلبات الأمان.", "The password must be 12–128 bytes long, as the security rules require.", "وشەی نهێنی دەبێت 12–128 بایت بێت، بەپێی مەرجەکانی ئاسایش."); return }
        scope.launch {
            loading = true
            try {
                val result = withContext(Dispatchers.IO) { ApiClient.register(context, username.trim(), normalizedIdentifier, password, birthDate.trim()) }
                statusMessage = if (result.ok) uiText(language, "تم إنشاء الحساب. أدخل رمز التحقق المرسل إليك.", "Account created. Enter the verification code we sent you.", "هەژمار دروستکرا. ئەو کۆدەی بۆت نێردرا بنووسە.").also { successMessage = it }
                    else uiText(language, "تعذر إنشاء الحساب: ", "Could not create the account: ", "نەتوانرا هەژمار دروست بکرێت: ") + authApiErrorMessage(result.status, result.body, language)
                if (result.ok) try { val response = JSONObject(result.body); challengeId = response.optString("challenge_id"); otpCode = if (BuildConfig.DEBUG) response.optString("development_otp") else "" } catch (_: Exception) { challengeId = "" }
            } finally {
                loading = false
            }
        }
    }
    fun doVerify() {
        if (loading || otpCode.length != 6) return
        scope.launch {
            loading = true
            try {
                val purpose = if (contactMethod == "email") "verify_email" else "verify_phone"
                val verified = withContext(Dispatchers.IO) { ApiClient.verifyOtp(context, challengeId, purpose, otpCode) }
                statusMessage = if (verified.ok) uiText(language, "تم توثيق الحساب. يمكنك تسجيل الدخول الآن.", "Account verified. You can sign in now.", "هەژمار پشتڕاستکرایەوە. ئێستا دەتوانیت بچیتە ژوورەوە.").also { successMessage = it }
                    else uiText(language, "فشل التحقق: ", "Verification failed: ", "پشتڕاستکردنەوە سەرکەوتوو نەبوو: ") + authApiErrorMessage(verified.status, verified.body, language)
                if (verified.ok) {
                    prefs.edit().putString("last_identifier", normalizedIdentifier).putBoolean("just_verified", true).apply()
                    challengeId = ""; otpCode = ""
                    onNavigate(Screen.LOGIN)
                }
            } finally {
                loading = false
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
                // Debug only: in release a changed API URL could send passwords to a fake server.
                if (BuildConfig.DEBUG) SouqHeroIconButton(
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
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { rememberMe = !rememberMe; prefs.edit().putBoolean("remember_me", rememberMe).apply() }) {
                                Checkbox(checked = rememberMe, onCheckedChange = { rememberMe = it; prefs.edit().putBoolean("remember_me", it).apply() })
                                Text(uiText(language, "تذكرني", "Remember me", "بیرم بهێنێ"), style = MaterialTheme.typography.labelLarge)
                            }
                            Spacer(Modifier.weight(1f))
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
                                if (!valid) statusMessage = if (contactMethod == "email") uiText(language, "أدخل بريداً إلكترونياً صالحاً.", "Enter a valid email address.", "ئیمەیڵێکی دروست بنووسە.") else uiText(language, "أدخل رقم هاتف صحيحاً مع رمز الدولة.", "Enter a valid phone number with its country code.", "ژمارەی تەلەفۆنی دروست لەگەڵ کۆدی وڵات بنووسە.")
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
                                    !isValidRegistrationBirthDate(birthDate) -> statusMessage = uiText(language, "أدخل تاريخاً صحيحاً، ويجب أن يكون عمرك 14 سنة على الأقل.", "Enter a valid date; you must be at least 14 years old.", "بەروارێکی دروست بنووسە؛ دەبێت لانیکەم 14 ساڵ بیت.")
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
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = agreedTerms, onCheckedChange = { agreedTerms = it })
                            Text(
                                uiText(language, "أوافق على الشروط والأحكام وسياسة الخصوصية.", "I agree to the Terms of Use and Privacy Policy.", "ڕازیم بە مەرجەکانی بەکارهێنان و سیاسەتی تایبەتمەندیمان."),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (BuildConfig.PRIVACY_POLICY_URL.isNotBlank()) {
                            val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
                            TextButton(onClick = { runCatching { uriHandler.openUri(BuildConfig.PRIVACY_POLICY_URL) } }) {
                                Text(uiText(language, "قراءة سياسة الخصوصية والشروط", "Read the Privacy Policy and Terms", "خوێندنەوەی سیاسەتی تایبەتمەندی و مەرجەکان"), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        SouqPrimaryButton(
                            label = uiText(language, "إنشاء الحساب", "Create account", "هەژمار دروست بکە"),
                            onClick = { doRegister() },
                            enabled = password.isNotEmpty() && password == confirmPassword && agreedTerms,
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
                        success = statusMessage.isNotBlank() && statusMessage == successMessage,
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
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SouqLanguages.all.map { it.code to it.label }.forEach { (code, label) ->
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
