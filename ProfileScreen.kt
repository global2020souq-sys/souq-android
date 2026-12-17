package com.globalsouq.app

import androidx.compose.foundation.layout.*
import androidx.compose.animation.AnimatedContent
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
            Button(onClick = onAction, shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = SouqPalette.Copper, contentColor = Color(0xFF071D18))) {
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

@Composable
internal fun ProfileReelCell(reel: JSONObject, modifier: Modifier = Modifier, onClick: () -> Unit = {}) {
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
