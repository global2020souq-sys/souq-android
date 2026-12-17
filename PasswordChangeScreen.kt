package com.globalsouq.app

import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.clip
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun PasswordChangeScreen(language: String, onComplete: () -> Unit) {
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
