package com.globalsouq.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable
internal fun ForgotPasswordScreen(language: String, onBack: () -> Unit) {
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
                        otp = if (BuildConfig.DEBUG) response.optString("development_otp", "").filter { it in '0'..'9' }.take(6) else "" // never auto-fill OTP in release, even if the server leaks it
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
