package com.globalsouq.app

import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.net.Uri
import android.content.Intent
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import org.json.JSONArray
import org.json.JSONObject

@Composable
internal fun SocialHubScreen(language: String) {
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
        if (uri != null) scope.launch { busy=true; val r=withContext(Dispatchers.IO){ApiClient.uploadAndCreateStory(context,uri,"image",visibility=if(privatePost) "followers" else "public")}; busy=false; status=if(r.ok) { refreshStories(); "تم نشر القصة، وستختفي بعد 24 ساعة." } else "تعذر نشر القصة: ${r.errorText(language)}" }
    }
    val videoStoryPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch { busy=true; val r=withContext(Dispatchers.IO){ApiClient.uploadAndCreateStory(context,uri,"video",visibility=if(privatePost) "followers" else "public")}; busy=false; status=if(r.ok) { refreshStories(); "تم نشر فيديو Story، وسيختفي بعد 24 ساعة." } else "تعذر نشر فيديو القصة: ${r.errorText(language)}" }
    }
    val postMediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) scope.launch { busy=true; val lat=latitudeText.toDoubleOrNull(); val lon=longitudeText.toDoubleOrNull(); val r=if((lat==null)!=(lon==null)) ApiClient.ApiResult(false,400,"يجب إدخال خط العرض والطول معاً") else withContext(Dispatchers.IO){ApiClient.uploadAndCreateSocialPost(context,postBody,uris,if(privatePost) "followers" else "public",locationName,lat,lon)}; busy=false; status=if(r.ok) "تم نشر المنشور مع الوسائط." else "تعذر نشر المنشور: ${r.errorText(language)}"; if(r.ok){postBody="";locationName="";latitudeText="";longitudeText=""} }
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
            Button(enabled=!busy && postBody.isNotBlank(),modifier=Modifier.weight(1f),onClick={scope.launch { busy=true; val r=withContext(Dispatchers.IO){ApiClient.createSocialPost(context,postBody,visibility=if(privatePost) "followers" else "public",locationName=locationName)}; busy=false; status=if(r.ok) "تم نشر المنشور." else "تعذر النشر: ${r.errorText(language)}"; if(r.ok){postBody="";locationName="";refreshFeed()} }}) { Text("نشر") }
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
                    "user" -> { Text(result.optString("display_name").ifBlank { result.optString("username") },fontWeight=FontWeight.Bold); Text("@${result.optString("username")} · ${result.optString("account_type")}"); Row { TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.followUser(context,result.optString("user_id"),true)}; status=if(r.ok){val state=JSONObject(r.body);if(state.optString("status")=="requested")"تم إرسال طلب المتابعة." else "تمت المتابعة."}else "تعذرت المتابعة: ${r.errorText(language)}" }}) { Text("متابعة") }; TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.startSocialDirectChat(context,result.optString("user_id"))}; if(r.ok){selectedDirectChatId=JSONObject(r.body).optString("id");val m=withContext(Dispatchers.IO){ApiClient.socialDirectMessages(context,selectedDirectChatId)};if(m.ok)directMessages=JSONArray(m.body);refreshDirectChats()}else status="تعذر بدء المحادثة: ${r.errorText(language)}" }}) { Text("مراسلة") }; TextButton(onClick={memberIds=if(memberIds.isBlank()) result.optString("user_id") else "$memberIds,${result.optString("user_id")}"}) { Text("إضافة للمجموعة") }; TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.socialMute(context,result.optString("user_id"),true)}; status=if(r.ok) "تم كتم الحساب." else "تعذر الكتم." }}) { Text("كتم") }; TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.blockAccount(context,result.optString("user_id"))}; status=if(r.ok) "تم الحظر." else "تعذر الحظر." }}) { Text("حظر") } } }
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
                    (0 until opts.length()).forEach { oi -> val opt=opts.optJSONObject(oi) ?: JSONObject(); Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) { Text("${opt.optString("text")} · ${opt.optInt("votes")} صوت",modifier=Modifier.weight(1f)); TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.voteStoryPoll(context,storyPollData.optString("poll_id"),opt.optString("id"))}; if(r.ok){val p=withContext(Dispatchers.IO){ApiClient.storyPoll(context,selectedStoryId)};if(p.ok)storyPollData=JSONObject(p.body);status="تم تسجيل تصويتك."}else status="تعذر التصويت: ${r.errorText(language)}" }}) { Text(if(storyPollData.optString("my_option_id")==opt.optString("id"))"صوّتّ" else "تصويت") } } }
                    Text("إجمالي الأصوات: ${storyPollData.optInt("total_votes")}",style=MaterialTheme.typography.labelSmall)
                } else {
                    Text(uiText(language,"إنشاء استطلاع لهذه القصة","Create a poll for this Story","ڕاپرسی بۆ ئەم چیرۆکە دروست بکە"),fontWeight=FontWeight.SemiBold)
                    OutlinedTextField(storyPollQuestion,{storyPollQuestion=it},label={Text(uiText(language,"سؤال الاستطلاع","Poll question","پرسیاری ڕاپرسی"))},modifier=Modifier.fillMaxWidth())
                    OutlinedTextField(storyPollOptionsText,{storyPollOptionsText=it},label={Text(uiText(language,"خياران إلى أربعة، افصل بينها بعلامة |","2–4 options, separated by |","٢–٤ هەڵبژاردە، بە | جیا بکەرەوە"))},modifier=Modifier.fillMaxWidth())
                    Button(enabled=storyPollQuestion.length>=3&&storyPollOptionsText.split('|').map{it.trim()}.filter{it.isNotBlank()}.size in 2..4,onClick={scope.launch { val opts=storyPollOptionsText.split('|').map{it.trim()}.filter{it.isNotBlank()}; val r=withContext(Dispatchers.IO){ApiClient.createStoryPoll(context,selectedStoryId,storyPollQuestion,opts)}; if(r.ok){storyPollQuestion="";storyPollOptionsText="";val p=withContext(Dispatchers.IO){ApiClient.storyPoll(context,selectedStoryId)};if(p.ok)storyPollData=JSONObject(p.body);status="تم إنشاء استطلاع القصة."}else status="تعذر إنشاء الاستطلاع: ${r.errorText(language)}" }},modifier=Modifier.fillMaxWidth()) { Text(uiText(language,"إنشاء استطلاع","Create poll","ڕاپرسی دروست بکە")) }
                }
                HorizontalDivider()
                Text(uiText(language,"ربط منتج بالقصة","Link a product to this Story","بەرهەمێک بە چیرۆکەکەوە ببەستە"),fontWeight=FontWeight.SemiBold)
                Row(verticalAlignment=Alignment.CenterVertically) { OutlinedTextField(storyProductSearchQuery,{storyProductSearchQuery=it},label={Text(uiText(language,"ابحث عن منتج","Search products","بەدوای بەرهەمدا بگەڕێ"))},modifier=Modifier.weight(1f)); TextButton(enabled=storyProductSearchQuery.trim().length>=2,onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.smartSearch(context,storyProductSearchQuery.trim(),locale=if(language in listOf("ar","en","ku","ku-Latn"))language else "ar")}; if(r.ok){storyProductSearchResults=JSONObject(r.body).optJSONArray("products") ?: JSONArray();withContext(Dispatchers.IO){ApiClient.saveSearch(context,storyProductSearchQuery.trim(),if(language in listOf("ar","en","ku","ku-Latn"))language else "ar")}} else status="تعذر البحث عن المنتجات: ${r.errorText(language)}" }}) { Text(uiText(language,"بحث","Search","گەڕان")) } }
                (0 until storyProductSearchResults.length()).forEach { pi -> val product=storyProductSearchResults.optJSONObject(pi) ?: JSONObject(); Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) { val media=product.optJSONArray("media") ?: JSONArray(); val imageUrl=media.optJSONObject(0)?.optString("url").orEmpty(); if(imageUrl.startsWith("https://")) AsyncImage(model=imageUrl,contentDescription=product.optString("title"),modifier=Modifier.size(64.dp),contentScale=ContentScale.Crop); Column(Modifier.weight(1f)) { Text(product.optString("title"),fontWeight=FontWeight.SemiBold); Text(product.optString("store_name"),style=MaterialTheme.typography.labelSmall) }; TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.linkStoryProduct(context,selectedStoryId,product.optString("product_id"))}; if(r.ok){storyProductSearchResults=JSONArray();storyProductSearchQuery="";val p=withContext(Dispatchers.IO){ApiClient.storyProducts(context,selectedStoryId)};if(p.ok)storyProductsData=JSONArray(p.body);status="تم ربط المنتج بالقصة."}else status="تعذر ربط المنتج: ${r.errorText(language)}" }}) { Text(uiText(language,"إضافة","Add","زیادکردن")) } } }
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
                        else { OutlinedTextField(storyQuestionAnswerDraft,{storyQuestionAnswerDraft=it},label={Text(uiText(language,"اكتب إجابتك","Write your answer","وەڵامەکەت بنووسە"))},modifier=Modifier.fillMaxWidth()); Button(enabled=storyQuestionAnswerDraft.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.answerStoryQuestion(context,storyQuestionData.optString("question_id"),storyQuestionAnswerDraft)}; if(r.ok){storyQuestionAnswerDraft="";val q=withContext(Dispatchers.IO){ApiClient.storyQuestion(context,selectedStoryId)};if(q.ok&&q.body.trim()!="null")storyQuestionData=JSONObject(q.body);status="تم إرسال إجابتك."}else status="تعذر إرسال الإجابة: ${r.errorText(language)}" }},modifier=Modifier.fillMaxWidth()) { Text(uiText(language,"إرسال الإجابة","Send answer","ناردنی وەڵام")) } }
                    }
                } else if(selectedStoryIsOwner) {
                    OutlinedTextField(storyQuestionText,{storyQuestionText=it},label={Text(uiText(language,"اكتب سؤالاً للمتابعين","Ask your followers","پرسیارێک لە شوێنکەوتووان بکە"))},modifier=Modifier.fillMaxWidth())
                    Button(enabled=storyQuestionText.length>=3,onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.createStoryQuestion(context,selectedStoryId,storyQuestionText)}; if(r.ok){storyQuestionText="";val q=withContext(Dispatchers.IO){ApiClient.storyQuestion(context,selectedStoryId)};if(q.ok&&q.body.trim()!="null")storyQuestionData=JSONObject(q.body);status="تم نشر ملصق السؤال."}else status="تعذر نشر السؤال: ${r.errorText(language)}" }},modifier=Modifier.fillMaxWidth()) { Text(uiText(language,"نشر السؤال","Publish question","بڵاوکردنەوەی پرسیار")) }
                } else Text(uiText(language,"لا يوجد سؤال في هذه القصة حالياً.","This Story has no question sticker yet.","لە ئێستادا پرسیارێک لەم چیرۆکەدا نییە."),style=MaterialTheme.typography.bodySmall)
            } }
        }
        if(selectedStoryId.isNotBlank()) item { Row(verticalAlignment=Alignment.CenterVertically) { OutlinedTextField(storyReplyDraft,{storyReplyDraft=it},label={Text("رد على القصة")},modifier=Modifier.weight(1f)); TextButton(enabled=storyReplyDraft.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.replyToStory(context,selectedStoryId,storyReplyDraft)}; if(r.ok){storyReplyDraft="";status="تم إرسال الرد على القصة."}else status="تعذر إرسال الرد: ${r.errorText(language)}" }}) { Text("إرسال") } } }
        if(directChats.length()>0) item { Text("محادثاتك الخاصة",fontWeight=FontWeight.Bold) }
        items(directChats.length()) { i -> val chat=directChats.optJSONObject(i) ?: JSONObject(); Card(Modifier.fillMaxWidth().clickable { selectedDirectChatId=chat.optString("chat_id");scope.launch { val r=withContext(Dispatchers.IO){ApiClient.socialDirectMessages(context,selectedDirectChatId)}; if(r.ok)directMessages=JSONArray(r.body) else status="تعذر فتح المحادثة." } }) { Column(Modifier.padding(10.dp)) { Text(chat.optString("display_name").ifBlank { chat.optString("username") },fontWeight=FontWeight.Bold); Text(chat.optString("last_message")); Text("غير مقروء: ${chat.optInt("unread_count")}",style=MaterialTheme.typography.labelSmall) } } }
        if(selectedDirectChatId.isNotBlank()) {
            item { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Text("المحادثة الخاصة",fontWeight=FontWeight.Bold); TextButton(onClick={selectedDirectChatId="";directMessages=JSONArray()}) { Text("إغلاق") } } }
            items(directMessages.length()) { i -> val msg=directMessages.optJSONObject(i) ?: JSONObject(); Text("${if(msg.optString("sender_user_id")==ApiClient.currentUserId()) "أنت" else "الطرف الآخر"}: ${msg.optString("body")}") }
            item { Row(verticalAlignment=Alignment.CenterVertically) { OutlinedTextField(directDraft,{directDraft=it},label={Text("رسالة خاصة")},modifier=Modifier.weight(1f)); TextButton(enabled=directDraft.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.sendSocialDirectMessage(context,selectedDirectChatId,directDraft)}; if(r.ok){directDraft="";val refreshed=withContext(Dispatchers.IO){ApiClient.socialDirectMessages(context,selectedDirectChatId)};if(refreshed.ok)directMessages=JSONArray(refreshed.body);refreshDirectChats()}else status="تعذر إرسال الرسالة: ${r.errorText(language)}" }}) { Text("إرسال") } } }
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
        item { Button(enabled=groupName.trim().length>=2,onClick={scope.launch { val ids=memberIds.split(',').map{it.trim()}.filter{it.isNotBlank()}; val r=withContext(Dispatchers.IO){ApiClient.createSocialGroup(context,groupName.trim(),ids)}; status=if(r.ok) "تم إنشاء المجموعة." else "تعذر إنشاء المجموعة: ${r.errorText(language)}"; if(r.ok){groupName="";memberIds="";refreshGroups()} }},modifier=Modifier.fillMaxWidth()) { Text("إنشاء مجموعة") } }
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
