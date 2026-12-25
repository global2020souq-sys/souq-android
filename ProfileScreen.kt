package com.globalsouq.app

import androidx.compose.foundation.layout.*
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.clip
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.net.Uri
import android.content.Intent
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import org.json.JSONArray
import org.json.JSONObject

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
internal fun ProfileScreen(language: String, isMerchant: Boolean, onNavigate: (Screen) -> Unit) {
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
    // أقسام الملف الشخصي: المنشورات / المتابعون / يتابع، مع انتقال متحرك بينها.
    var profileTab by remember { mutableStateOf("posts") }
    var editOpen by remember { mutableStateOf(false) }
    val ownPostsList = remember(ownPublicSnapshot) { ownPublicSnapshot?.optJSONArray("posts") ?: JSONArray() }
    val totalLikes = remember(ownPublicSnapshot) {
        var sum = 0
        for (i in 0 until (ownPublicSnapshot?.optJSONArray("posts")?.length() ?: 0)) sum += ownPublicSnapshot?.optJSONArray("posts")?.optJSONObject(i)?.optInt("like_count") ?: 0
        sum
    }
    var ownFollowKind by remember { mutableStateOf("") }
    fun loadOwnFollowList(kind: String) {
        scope.launch {
            loading = true
            val result = withContext(Dispatchers.IO) { ApiClient.userFollowList(context, profileUserId, kind) }
            loading = false
            if (result.ok) try {
                ownFollowList = JSONArray(result.body)
                ownFollowKind = kind
                ownFollowListTitle = if (kind == "followers") uiText(language, "المتابعون", "Followers", "شوێنکەوتووان") else uiText(language, "الحسابات التي تتابعها", "Following", "ئەوانەی دەیانشوێنی")
            } catch (_: Exception) { status = "استجابة القائمة غير صالحة." } else status = "تعذر تحميل القائمة (${result.status})."
        }
    }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement=Arrangement.spacedBy(10.dp)) {
        if (status.isNotBlank()) item {
            Text(status, Modifier.fillMaxWidth().background(SouqPalette.Petrol.copy(alpha = 0.08f), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // رأس جديد بأسلوب التصميم المرجعي: أزرار علوية، صورة بالمنتصف بإطار بنفسجي، إحصاءات بأيقونات.
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { avatarPicker.launch("image/*") }, enabled = !loading) {
                        Icon(Icons.Default.AddAPhoto, uiText(language, "تغيير الصورة", "Change photo", "گۆڕینی وێنە"), tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = { val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager; clipboard.setPrimaryClip(android.content.ClipData.newPlainText("profile", "@${username.ifBlank { "username" }}")); status = "تم نسخ اسم المستخدم، شاركه ليتوصلك المتابعات." }) {
                        Icon(Icons.Default.Share, uiText(language, "مشاركة الملف", "Share profile", "پرۆفایل بڵاو بکە"), tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = { onNavigate(Screen.SETTINGS) }) {
                        Icon(Icons.Default.Settings, uiText(language, "الإعدادات", "Settings", "ڕێکخستنەکان"), tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Box(Modifier.size(118.dp).clickable(enabled = !loading) { avatarPicker.launch("image/*") }, contentAlignment = Alignment.Center) {
                    Box(Modifier.fillMaxSize().background(Brush.sweepGradient(listOf(SouqPalette.Copper, SouqPalette.PetrolSoft, Color(0xFF6D28D9), SouqPalette.Copper)), CircleShape))
                    Box(Modifier.fillMaxSize().padding(4.dp).background(MaterialTheme.colorScheme.surface, CircleShape))
                    if (avatarPreviewUrl != null) AsyncImage(model=avatarPreviewUrl,contentDescription="صورة الملف الشخصي",modifier=Modifier.fillMaxSize().padding(6.dp).clip(CircleShape),contentScale=ContentScale.Crop)
                    else Box(Modifier.fillMaxSize().padding(6.dp).clip(CircleShape).background(SouqPalette.Petrol.copy(alpha = 0.10f)),contentAlignment=Alignment.Center) { Icon(Icons.Default.Person, null, modifier=Modifier.size(44.dp), tint=SouqPalette.PetrolSoft) }
                    Box(Modifier.align(Alignment.BottomEnd).size(28.dp).clip(CircleShape).background(SouqAccentGradient).border(2.dp, MaterialTheme.colorScheme.surface, CircleShape), contentAlignment=Alignment.Center) { Icon(Icons.Default.AddAPhoto, null, modifier=Modifier.size(14.dp), tint=Color.White) }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(displayName.ifBlank { username.ifBlank { "GLOBAL SOUQ" } }, style=MaterialTheme.typography.titleLarge, fontWeight=FontWeight.Bold, color=MaterialTheme.colorScheme.onSurface, maxLines=1, overflow=TextOverflow.Ellipsis)
                        if (isMerchant) Icon(Icons.Default.Verified, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    }
                    Text("@${username.ifBlank { "username" }}", color=SouqPalette.Muted, style=MaterialTheme.typography.bodyMedium, fontWeight=FontWeight.SemiBold)
                    if (bio.isNotBlank()) Text(bio, style=MaterialTheme.typography.bodySmall, color=MaterialTheme.colorScheme.onSurfaceVariant, maxLines=3, textAlign = TextAlign.Center)
                }
                // شريط الإحصاءات: إعجابات / متابعون / يتابع، بأيقونات وفواصل، والمتابعون واليتابعون قابلان للفتح.
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)).padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(SouqIcons.Heart, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Text("$totalLikes", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface)
                        }
                        Text(uiText(language, "إعجاب", "Likes", "پەسەند"), style = MaterialTheme.typography.labelSmall, color = SouqPalette.Muted)
                    }
                    Box(Modifier.width(1.dp).height(34.dp).background(MaterialTheme.colorScheme.outlineVariant))
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.clickable(enabled = profileUserId.isNotBlank() && !loading) { profileTab = "followers"; loadOwnFollowList("followers") }) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(Icons.Default.Person, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(profileFollowerCount, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface)
                        }
                        Text(uiText(language, "متابعون", "Followers", "شوێنکەوتووان"), style = MaterialTheme.typography.labelSmall, color = SouqPalette.Muted)
                    }
                    Box(Modifier.width(1.dp).height(34.dp).background(MaterialTheme.colorScheme.outlineVariant))
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.clickable(enabled = profileUserId.isNotBlank() && !loading) { profileTab = "following"; loadOwnFollowList("following") }) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(Icons.Default.Group, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(profileFollowingCount, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface)
                        }
                        Text(uiText(language, "يتابع", "Following", "شوێنکەوتووانە"), style = MaterialTheme.typography.labelSmall, color = SouqPalette.Muted)
                    }
                }
                // زر تعديل الملف الشخصي بعرض كامل بتدرج بنفسجي.
                Box(Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(16.dp)).background(SouqAccentGradient).clickable { editOpen = !editOpen }, contentAlignment = Alignment.Center) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Edit, null, Modifier.size(17.dp), tint = Color.White)
                        Text(uiText(language, "تعديل الملف الشخصي", "Edit profile", "دەستکاریکردنی پرۆفایل"), color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        // لافتة الحساب المميز: تفتح قسم الخدمات الذكية الحقيقي.
        item {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(SouqBrandGradient).clickable { onNavigate(Screen.COMMERCE_TOOLS) }.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Default.WorkspacePremium, null, tint = Color(0xFFF5C542), modifier = Modifier.size(26.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(uiText(language, "حساب مميز", "Premium account", "هەژماری تایبەت"), color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                    Text(uiText(language, "استكشف المميزات والخدمات الذكية", "Explore premium features and smart services", "کەشف بکە بۆ تایبەتمەندی و خزمەتگوزاری زیرەک"), color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall)
                }
                Row(Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.16f)).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(uiText(language, "عرض المميزات", "View features", "بینینی تایبەتمەندی"), color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    Icon(Icons.Default.ChevronRight, null, Modifier.size(14.dp), tint = Color.White)
                }
            }
        }
        // شرائح الأقسام مع انتقال متحرك من قسم إلى قسم.
        item {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    Triple("posts", uiText(language, "المنشورات", "Posts", "بابەتەکان"), Icons.Default.GridOn),
                    Triple("followers", uiText(language, "المتابعون", "Followers", "شوێنکەوتووان"), Icons.Default.Person),
                    Triple("following", uiText(language, "اليتابعون", "Following", "شوێنکەوتووانە"), Icons.Default.Group)
                ).forEach { (key, label, icon) ->
                    val selected = profileTab == key
                    Row(Modifier.clip(RoundedCornerShape(50)).background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)).clickable {
                        if (profileTab != key) {
                            profileTab = key
                            if (key != "posts" && ownFollowKind != key) loadOwnFollowList(key)
                        }
                    }.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(icon, null, Modifier.size(15.dp), tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item {
            AnimatedContent(targetState = profileTab, label = "profile-tabs", transitionSpec = {
                val forward = targetState != "posts" && initialState == "posts" || (initialState == "followers" && targetState == "following")
                val enter = slideInHorizontally(initialOffsetX = { w -> if (forward) w / 6 else -w / 6 }, animationSpec = tween(280)) + fadeIn(animationSpec = tween(240))
                val exit = slideOutHorizontally(targetOffsetX = { w -> if (forward) -w / 8 else w / 8 }, animationSpec = tween(200)) + fadeOut(animationSpec = tween(160))
                (enter togetherWith exit).using(SizeTransform(clip = false))
            }) { tab ->
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (tab) {
                        "posts" -> {
                            val socialLinks = listOf("Instagram" to instagram, "TikTok" to tiktok, "Facebook" to facebook, "YouTube" to youtube, "Website" to website, (if (!SouqLanguages.isRtl(language)) "Other link" else "رابط إضافي") to otherLink).filter { it.second.isNotBlank() && ProfileSettingsValidation.isValidSocialUrl(it.second) }
                            if (socialLinks.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                socialLinks.forEach { (label, url) -> AssistChip(onClick = { try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) { status = "تعذر فتح الرابط الاجتماعي." } }, label = { Text(label) }, leadingIcon = { Icon(Icons.Default.OpenInNew, null) }) }
                            }
                            if (ownPostsList.length() == 0) {
                                ProfileGridEmpty(
                                    uiText(language,"لا منشورات بعد","No posts yet","هێشتا بابەت نییە"),
                                    uiText(language,"شارك أول منشور ليظهر هنا في شبكة ملفك الشخصي.","Share your first post and it will appear in your profile grid.","یەکەم بابەتت بڵاو بکەوە بۆ ئەوەی لێرە دەربکەوێت."),
                                    uiText(language,"إنشاء منشور","Create post","بابەتێک دروست بکە"),
                                    Icons.Default.CameraAlt
                                ) { onNavigate(Screen.SOCIAL) }
                            } else {
                                (0 until ownPostsList.length()).chunked(3).forEach { rowIndexes ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        rowIndexes.forEach { index -> ProfilePostCell(ownPostsList.optJSONObject(index) ?: JSONObject(), Modifier.weight(1f)) { onNavigate(Screen.SOCIAL) } }
                                        repeat(3 - rowIndexes.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            }
                        }
                        else -> {
                            val list = ownFollowList
                            if (list == null) {
                                Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.5.dp, color = MaterialTheme.colorScheme.primary) }
                            } else {
                                Text(ownFollowListTitle, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                                if (list.length() == 0) Text(uiText(language, "لا توجد حسابات في هذه القائمة.", "No accounts in this list.", "هیچ هەژمارێک لەم لیستەدا نییە."), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                else (0 until list.length()).forEach { index ->
                                    val person = list.optJSONObject(index) ?: JSONObject()
                                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        SouqAvatarInitial(souqCleanText(person.optString("display_name")).ifBlank { souqCleanText(person.optString("username")).ifBlank { "S" } }, 40.dp)
                                        Column(Modifier.weight(1f)) { Text(souqCleanText(person.optString("display_name")).ifBlank { souqCleanText(person.optString("username")) }, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyMedium); Text("@${souqCleanText(person.optString("username"))}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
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
                                                    profileTab = "posts"
                                                } else publicStatus = "الملف غير متاح أو خاص."
                                            } catch (_: Exception) { publicStatus = "تعذر فتح الملف الشخصي." }
                                            finally { loading = false }
                                        } }) { Text(uiText(language, "عرض", "View", "بینین")) }
                                    }
                                    if (index < list.length() - 1) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                }
                            }
                        }
                    }
                }
            }
        }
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
                                                    } else followRequestsStatus = "تعذر رفض الطلب: ${response.errorText(language)}"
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
                                                    } else followRequestsStatus = "تعذر قبول الطلب: ${response.errorText(language)}"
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
        if (editOpen) item { SouqSectionBar(title=uiText(language,"تعديل الهوية","Edit your identity","دەستکاریکردنی ناسنامە"), subtitle=uiText(language,"اسمك وصورتك ومكانك كما يراها الآخرون.","Your name, photo and location as others see them.","ناو و وێنە و شوێنت وەک ئەوانی تر دەیبینن.")) }
        if (editOpen) item {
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
        if (editOpen) item { SouqSectionBar(title=uiText(language,"روابط الحسابات","Social links","بەستەرە کۆمەڵایەتییەکان"), subtitle=uiText(language,"اربط حساباتك ليظهر زر متابعة واحد في ملفك.","Link your accounts so one button shows on your profile.","هەژمەکانت ببەستەوە بۆ ئەوەی دوگمەیەک لە پرۆفایلت دەربکەوێت.")) }
        if (editOpen) item {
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
        if (editOpen) item { Button(enabled=!loading && ProfileSettingsValidation.isValidUsername(username) && ProfileSettingsValidation.isValidDisplayName(displayName) && (birthDate.isBlank() || birthDate.length==10) && ProfileSettingsValidation.isValidBio(bio),onClick={
            val linkValues = listOf("instagram" to instagram,"tiktok" to tiktok,"facebook" to facebook,"youtube" to youtube,"website" to website,"other" to otherLink)
            val invalidLink = linkValues.firstOrNull { (_, value) -> value.isNotBlank() && !ProfileSettingsValidation.isValidSocialUrl(value) }
            if (invalidLink != null) { status = "الرابط ${invalidLink.first} غير صالح. استخدم رابط HTTPS كاملاً بدون مسافات." }
            else {
                val links=JSONObject(); linkValues.filter { it.second.isNotBlank() }.forEach { (k,v) -> links.put(k,JSONObject().put("url",v.trim())) }
                val payload=JSONObject().put("username",username.trim()).put("display_name",if(displayName.isBlank()) JSONObject.NULL else displayName.trim()).put("bio",bio.trim()).put("birth_date",if(birthDate.isBlank()) JSONObject.NULL else birthDate).put("preferred_language",language).put("country_id",if(countryId.isBlank()) JSONObject.NULL else countryId).put("city_id",if(cityId.isBlank()) JSONObject.NULL else cityId).put("avatar_media_id",if(avatarMediaId.isBlank()) JSONObject.NULL else avatarMediaId).put("links",links)
                scope.launch { loading=true; try { val r=withContext(Dispatchers.IO){ApiClient.updateProfile(context,payload)}; if(r.ok) { publicLookupUsername=username.trim(); val refreshed=withContext(Dispatchers.IO){ApiClient.publicProfile(context,username.trim())}; if(refreshed.ok) try { val snapshot=JSONObject(refreshed.body); ownPublicSnapshot=snapshot; profilePostCount=snapshot.optInt("posts_count").toString(); profileFollowerCount=snapshot.optInt("followers_count").toString(); profileFollowingCount=snapshot.optInt("following_count").toString() } catch (_:Exception) { }; status="تم حفظ الملف الشخصي وتحديث معاينة المنشورات والمتابعين." } else status="فشل الحفظ (${r.status}). تحقق من البيانات وحاول مجدداً." } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled } catch (_:Exception) { status="تعذر الاتصال بالخادم لحفظ الملف الشخصي." } finally { loading=false } }
            }
        },modifier=Modifier.fillMaxWidth().height(52.dp),shape=RoundedCornerShape(16.dp),colors=ButtonDefaults.buttonColors(containerColor=SouqPalette.Copper,contentColor=Color(0xFF160D33))) { Icon(Icons.Default.SaveAs,null); Spacer(Modifier.width(8.dp)); Text(if(loading) uiText(language,"جارٍ الحفظ…","Saving…","پاشەکەوت دەکرێت…") else uiText(language,"حفظ التعديلات","Save changes","گۆڕانکارییەکان پاشەکەوت بکە"),fontWeight=FontWeight.Bold) } }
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
                        }
                    }
                }
            }
            if (p.optString("user_id") != ApiClient.currentUserId()) item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(enabled=!loading,onClick={ scope.launch { loading=true; val following=p.optBoolean("is_followed_by_viewer"); val pending=p.optBoolean("follow_request_pending"); val r=withContext(Dispatchers.IO){ApiClient.followUser(context,p.optString("user_id"),!(following||pending))}; loading=false; if(r.ok) { val state=JSONObject(r.body); p.put("is_followed_by_viewer",state.optBoolean("is_following")); p.put("follow_request_pending",state.optBoolean("request_pending")); publicStatus=when(state.optString("status")){"following"->"أصبحت تتابع هذا الحساب.";"requested"->"تم إرسال طلب المتابعة.";else->"تم إلغاء المتابعة أو الطلب."}; if(state.optBoolean("is_following") && !following) p.put("followers_count",p.optInt("followers_count")+1) else if(!state.optBoolean("is_following") && following) p.put("followers_count",maxOf(0,p.optInt("followers_count")-1)) } else publicStatus="تعذرت عملية المتابعة: ${r.errorText(language)}" } }, modifier=Modifier.weight(1f)) { Text(when { p.optBoolean("is_followed_by_viewer")->"إلغاء المتابعة"; p.optBoolean("follow_request_pending")->"إلغاء طلب المتابعة"; else->"متابعة" }) }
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
                confirmButton={ TextButton(enabled=!loading,onClick={ scope.launch { loading=true; val r=withContext(Dispatchers.IO){ApiClient.reportTarget(context,"user",p.optString("user_id"),accountReportReason,accountReportDescription)}; loading=false; accountReportOpen=false; accountReportStatus=if(r.ok) "تم إرسال البلاغ بنجاح. شكراً لمساعدتنا في الحفاظ على أمان GLOBAL SOUQ." else "تعذر إرسال البلاغ: ${r.errorText(language)}"; publicStatus=accountReportStatus } }) { Text("إرسال البلاغ") } },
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
        item { Text(publicStatus,style=MaterialTheme.typography.bodySmall) }
        item { Text(status,style=MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
internal fun ProfileStat(label: String, value: String) {
    Column(horizontalAlignment=Alignment.CenterHorizontally) { Text(value,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.ExtraBold); Text(label,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }
}

@Composable
internal fun ProfileGridEmpty(title: String, subtitle: String, actionLabel: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onAction: () -> Unit) {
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
            Button(onClick = onAction, shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = SouqPalette.Copper, contentColor = Color(0xFF160D33))) {
                Text(actionLabel, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Instagram-style tappable header stat (posts / followers / following). */
@Composable
internal fun ProfileHeaderStat(count: String, label: String, enabled: Boolean = true, onClick: (() -> Unit)? = null) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(enabled = enabled && onClick != null) { onClick?.invoke() }.padding(horizontal = 6.dp, vertical = 4.dp)) {
        Text(count, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface)
        Text(label, style = MaterialTheme.typography.labelSmall, color = SouqPalette.Muted)
    }
}

@Composable
internal fun ProfilePostCell(post: JSONObject, modifier: Modifier = Modifier, onClick: () -> Unit = {}) {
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

