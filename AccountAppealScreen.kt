package com.globalsouq.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable
internal fun AccountAppealScreen(onBack: () -> Unit) {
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
            } else message = "فشل رفع الدليل (${uploaded.status}): ${uploaded.errorText("ar")}"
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
                else message = "تعذر فتح الطعن (${r.status}): ${r.errorText("ar")}"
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
                    else message = "تعذر إرسال الطعن (${r.status}): ${r.errorText("ar")}"
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("إرسال الطعن للمراجعة") }
        }
        Text(message, style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = onBack) { Text("العودة لتسجيل الدخول") }
    }
}
