package com.globalsouq.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.delay
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import org.json.JSONArray
import org.json.JSONObject

@Composable
internal fun SocialPlatformStudioScreen(language: String) {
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

    fun load(modeValue: String = mode) { scope.launch { busy = true; val r = withContext(Dispatchers.IO) { ApiClient.socialDiscover(context, modeValue) }; busy = false; if (r.ok) try { discover = JSONArray(r.body); status = when(modeValue) { "for_you" -> "محتوى مقترح حسب تفاعلاتك."; "trending" -> "المحتوى الأكثر تفاعلاً خلال آخر 24 ساعة."; else -> "محتوى عام لا يخالف إعدادات الخصوصية." } } catch (_: Exception) { status = "استجابة الاستكشاف غير صالحة." } else status = "تعذر تحميل الاستكشاف: ${r.errorText(language)}" } }
    fun refreshCollections() { scope.launch { val r=withContext(Dispatchers.IO){ApiClient.savedCollections(context)}; if(r.ok) collections=JSONArray(r.body) else status="تعذر تحميل المجموعات المحفوظة." } }
    fun refreshEvents() { scope.launch { val r=withContext(Dispatchers.IO){ApiClient.socialEvents(context)}; if(r.ok) events=JSONArray(r.body) else status="تعذر تحميل الفعاليات." } }
    fun refreshChannels() { scope.launch { val r=withContext(Dispatchers.IO){ApiClient.communityChannels(context)}; if(r.ok) channels=JSONArray(r.body) else status="تعذر تحميل قنوات المجتمع."; val b=withContext(Dispatchers.IO){ApiClient.creatorChannels(context)}; if(b.ok) broadcastChannels=JSONArray(b.body) } }
    fun refreshLives() { scope.launch { val r=withContext(Dispatchers.IO){ApiClient.socialLives(context)}; if(r.ok) lives=JSONArray(r.body) else status="تعذر تحميل البثوث." } }
    fun refreshMemories() { scope.launch { val r=withContext(Dispatchers.IO){ApiClient.socialMemories(context)}; if(r.ok) memories=JSONArray(r.body) else status="تعذر تحميل الذكريات." } }
    fun refreshInterests() { scope.launch { val r=withContext(Dispatchers.IO){ApiClient.socialInterests(context)}; if(r.ok) interests=JSONArray(r.body) else status="تعذر تحميل اهتماماتك." } }
    fun refreshChallenges() { scope.launch { val r=withContext(Dispatchers.IO){ApiClient.socialDailyChallenges(context)}; if(r.ok) dailyChallenges=JSONObject(r.body) else status="تعذر تحميل تحديات اليوم." } }
    val remixVideoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch { val duration=remixDurationText.toIntOrNull(); if(duration==null || duration !in 1000..180000) { status="مدة الفيديو يجب أن تكون بين 1000 و180000 مللي ثانية." } else { busy=true; val r=withContext(Dispatchers.IO){ApiClient.uploadAndCreateReelRemix(context,uri,remixId.trim(),remixCaption,duration)}; busy=false; status=if(r.ok)"تم نشر Remix وربطه بالفيديو الأصلي." else "تعذر إنشاء Remix: ${r.errorText(language)}" } }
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
                        Button(modifier=Modifier.weight(1f),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.addToCart(context,item.optString("product_id"),item.optString("currency"),1)}; status=if(r.ok)uiText(language,"أضيف المنتج إلى السلة.","Added to cart.","بەرهەمەکە زیاد کرا بۆ سەبەتە.") else "تعذر الإضافة إلى السلة: ${r.errorText(language)}" }}) { Text(uiText(language,"أضف للسلة","Add to cart","زیادکردن بۆ سەبەتە")) }
                    }
                } }
            } else {
                Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) { Text("@${item.optString("username")} · ${item.optString("content_type")}",fontWeight=FontWeight.Bold); Text(item.optString("body",item.optString("caption"))); Text("إعجابات ${item.optInt("like_count")} · تعليقات ${item.optInt("comment_count")}",style=MaterialTheme.typography.labelSmall) } }
            }
        }

        item { HorizontalDivider(); Text("Creator Profile · ملف صانع المحتوى",fontWeight=FontWeight.Bold) }
        item { OutlinedTextField(creatorUserId,{creatorUserId=it},label={Text("معرّف الحساب UUID")},modifier=Modifier.fillMaxWidth()) }
        item { Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) { Button(enabled=creatorUserId.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.creatorProfile(context,creatorUserId.trim())}; if(r.ok)creatorProfile=JSONObject(r.body) else status="تعذر فتح ملف صانع المحتوى: ${r.errorText(language)}" }}) { Text("عرض الملف") }; TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.postCollaborations(context)}; if(r.ok)collaborations=JSONArray(r.body) }}) { Text("دعوات التعاون") } } }
        if (creatorProfile.length()>0) item { Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(10.dp)) { Text(creatorProfile.optString("creator_name"),fontWeight=FontWeight.Bold); Text("@${creatorProfile.optString("username")} · ${creatorProfile.optString("category")}"); Text(creatorProfile.optString("creator_bio")); Text("متابعون ${creatorProfile.optInt("followers_count")} · منشورات ${creatorProfile.optInt("posts_count")} · Reels ${creatorProfile.optInt("reels_count")}") } } }
        item { OutlinedTextField(creatorName,{creatorName=it},label={Text("اسم صانع المحتوى")},modifier=Modifier.fillMaxWidth()) }
        item { OutlinedTextField(creatorCategory,{creatorCategory=it},label={Text("التصنيف")},modifier=Modifier.fillMaxWidth()) }
        item { OutlinedTextField(creatorBio,{creatorBio=it},label={Text("نبذة صانع المحتوى")},modifier=Modifier.fillMaxWidth(),minLines=2) }
        item { OutlinedTextField(creatorWebsite,{creatorWebsite=it},label={Text("موقع HTTPS اختياري")},modifier=Modifier.fillMaxWidth()) }
        item { OutlinedTextField(creatorEmail,{creatorEmail=it},label={Text("بريد تواصل اختياري")},modifier=Modifier.fillMaxWidth()) }
        item { Button(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.updateCreatorProfile(context,creatorName,creatorCategory,creatorBio,creatorWebsite,creatorEmail,true)}; status=if(r.ok)"تم حفظ ملف صانع المحتوى." else "تعذر الحفظ: ${r.errorText(language)}" }},modifier=Modifier.fillMaxWidth()) { Text("حفظ ملف صانع المحتوى") } }

        item { HorizontalDivider(); Text("Reels Remix · إعادة استخدام الفيديو بإذن صاحبه",fontWeight=FontWeight.Bold) }
        item { OutlinedTextField(remixId,{remixId=it},label={Text("معرّف Reel الخاص بك")},modifier=Modifier.fillMaxWidth()) }
        item { Row(verticalAlignment=Alignment.CenterVertically) { Checkbox(remixAllowed,{remixAllowed=it}); Text("السماح للآخرين بعمل Remix") } }
        item { Button(enabled=remixId.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.setReelRemixPermission(context,remixId.trim(),remixAllowed)}; status=if(r.ok)"تم تحديث إذن Remix." else "تعذر تحديث الإذن: ${r.errorText(language)}" }},modifier=Modifier.fillMaxWidth()) { Text("حفظ إذن Remix") } }
        item { OutlinedTextField(remixCaption,{remixCaption=it},label={Text("وصف فيديو Remix")},modifier=Modifier.fillMaxWidth()) }
        item { OutlinedTextField(remixDurationText,{remixDurationText=it.filter(Char::isDigit)},label={Text("مدة الفيديو بالمللي ثانية (1000–180000)")},modifier=Modifier.fillMaxWidth()) }
        item { Button(enabled=!busy&&remixId.isNotBlank(),onClick={remixVideoPicker.launch("video/*")},modifier=Modifier.fillMaxWidth()) { Text(if(busy)"جارٍ رفع الفيديو..." else "اختيار فيديو ونشر Remix") } }

        item { HorizontalDivider(); Text("Collaborative Posts · المنشورات المشتركة",fontWeight=FontWeight.Bold) }
        item { OutlinedTextField(postId,{postId=it},label={Text("معرّف المنشور")},modifier=Modifier.fillMaxWidth()) }
        item { OutlinedTextField(collaboratorId,{collaboratorId=it},label={Text("معرّف الحساب المدعو UUID")},modifier=Modifier.fillMaxWidth()) }
        item { Button(enabled=postId.isNotBlank()&&collaboratorId.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.invitePostCollaborator(context,postId.trim(),collaboratorId.trim())}; status=if(r.ok)"تم إرسال دعوة المنشور المشترك." else "تعذر إرسال الدعوة: ${r.errorText(language)}" }},modifier=Modifier.fillMaxWidth()) { Text("دعوة للتعاون") } }
        items(collaborations.length()) { i -> val c=collaborations.optJSONObject(i) ?: JSONObject(); Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Text("@${c.optString("username")} · ${c.optString("status")}"); if(c.optString("status")=="pending" && c.optString("invited_by_user_id")!=ApiClient.currentUserId()) { Row { TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.reviewPostCollaborator(context,c.optString("post_id"),true)}; status=if(r.ok)"تم قبول التعاون." else "تعذر قبول الدعوة." }}) { Text("قبول") }; TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.reviewPostCollaborator(context,c.optString("post_id"),false)}; status=if(r.ok)"تم رفض التعاون." else "تعذر رفض الدعوة." }}) { Text("رفض") } } } } }

        item { HorizontalDivider(); Text("Saved Collections · مجموعات المحفوظات",fontWeight=FontWeight.Bold) }
        item { OutlinedTextField(collectionName,{collectionName=it},label={Text("اسم المجموعة")},modifier=Modifier.fillMaxWidth()) }
        item { Button(enabled=collectionName.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.createSavedCollection(context,collectionName.trim())}; status=if(r.ok){collectionName="";refreshCollections();"تم إنشاء مجموعة المحفوظات."} else "تعذر إنشاء المجموعة: ${r.errorText(language)}" }},modifier=Modifier.fillMaxWidth()) { Text("إنشاء مجموعة") } }
        items(collections.length()) { i -> val c=collections.optJSONObject(i) ?: JSONObject(); Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Text("${c.optString("name")} (${c.optInt("item_count")})"); TextButton(onClick={selectedCollectionId=c.optString("id");scope.launch { val r=withContext(Dispatchers.IO){ApiClient.savedCollectionFeed(context,selectedCollectionId)}; if(r.ok)collectionFeed=JSONArray(r.body) else status="تعذر فتح المجموعة." }}) { Text("فتح") } } }
        item { OutlinedTextField(collectionPostId,{collectionPostId=it},label={Text("معرّف منشور لإضافته")},modifier=Modifier.fillMaxWidth()) }
        item { Button(enabled=selectedCollectionId.isNotBlank()&&collectionPostId.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.setSavedCollectionItem(context,selectedCollectionId,collectionPostId.trim(),true)}; status=if(r.ok)"تمت إضافة المنشور للمجموعة." else "تعذرت الإضافة: ${r.errorText(language)}" }},modifier=Modifier.fillMaxWidth()) { Text("إضافة إلى المجموعة المحددة") } }
        item { OutlinedTextField(collectionReelId,{collectionReelId=it},label={Text("معرّف Reel لإضافته")},modifier=Modifier.fillMaxWidth()) }
        item { Button(enabled=selectedCollectionId.isNotBlank()&&collectionReelId.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.setSavedCollectionReel(context,selectedCollectionId,collectionReelId.trim(),true)}; status=if(r.ok)"تمت إضافة Reel للمجموعة." else "تعذرت إضافة Reel: ${r.errorText(language)}" }},modifier=Modifier.fillMaxWidth()) { Text("إضافة Reel إلى المجموعة المحددة") } }
        items(collectionFeed.length()) { i -> val p=collectionFeed.optJSONObject(i) ?: JSONObject(); Text(p.optString("body")) }

        item { HorizontalDivider(); Text("Events · الفعاليات",fontWeight=FontWeight.Bold) }
        item { OutlinedTextField(eventTitle,{eventTitle=it},label={Text("عنوان الفعالية")},modifier=Modifier.fillMaxWidth()) }
        item { OutlinedTextField(eventDescription,{eventDescription=it},label={Text("الوصف")},modifier=Modifier.fillMaxWidth()) }
        item { OutlinedTextField(eventLocation,{eventLocation=it},label={Text("المكان")},modifier=Modifier.fillMaxWidth()) }
        item { OutlinedTextField(eventStart,{eventStart=it},label={Text("البداية ISO-8601 مع المنطقة الزمنية")},modifier=Modifier.fillMaxWidth()) }
        item { OutlinedTextField(eventEnd,{eventEnd=it},label={Text("النهاية ISO-8601 مع المنطقة الزمنية")},modifier=Modifier.fillMaxWidth()) }
        item { Button(enabled=eventTitle.length>=3&&eventStart.isNotBlank()&&eventEnd.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.createSocialEvent(context,eventTitle,eventDescription,eventLocation,eventStart,eventEnd)}; status=if(r.ok){eventTitle="";refreshEvents();"تم إنشاء الفعالية."} else "تعذر إنشاء الفعالية: ${r.errorText(language)}" }},modifier=Modifier.fillMaxWidth()) { Text("إنشاء فعالية") } }
        items(events.length()) { i -> val e=events.optJSONObject(i) ?: JSONObject(); Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Column(Modifier.weight(1f)) { Text(e.optString("title"),fontWeight=FontWeight.Bold); Text("${e.optString("starts_at")} · ${e.optString("location_name")}",style=MaterialTheme.typography.labelSmall) }; TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.rsvpSocialEvent(context,e.optString("id"),"going")}; status=if(r.ok)"تم تسجيل حضورك." else "تعذر تسجيل الحضور." }}) { Text("سأحضر") } } }

        item { HorizontalDivider(); Text("Group Channels · قنوات المجتمع",fontWeight=FontWeight.Bold) }
        item { OutlinedTextField(channelName,{channelName=it},label={Text("اسم القناة")},modifier=Modifier.fillMaxWidth()) }
        item { OutlinedTextField(channelDescription,{channelDescription=it},label={Text("وصف القناة")},modifier=Modifier.fillMaxWidth()) }
        item { Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) { FilterChip(selected=channelPostingMode=="admins",onClick={channelPostingMode="admins"},label={Text("النشر للمشرفين")}); FilterChip(selected=channelPostingMode=="members",onClick={channelPostingMode="members"},label={Text("النشر للأعضاء")}) } }
        item { Button(enabled=channelName.length>=2,onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.createCommunityChannel(context,channelName,channelDescription,channelPostingMode)}; status=if(r.ok){channelName="";refreshChannels();"تم إنشاء قناة المجتمع."} else "تعذر إنشاء القناة: ${r.errorText(language)}" }},modifier=Modifier.fillMaxWidth()) { Text("إنشاء قناة مجتمع") } }
        items(channels.length()) { i -> val c=channels.optJSONObject(i) ?: JSONObject(); Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Text("${c.optString("name")} · ${c.optInt("member_count")} أعضاء"); TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.joinCommunityChannel(context,c.optString("id"),!c.optBoolean("joined"))}; status=if(r.ok){refreshChannels();"تم تحديث عضوية القناة."} else "تعذر الانضمام: ${r.errorText(language)}" }}) { Text(if(c.optBoolean("joined"))"مغادرة" else "انضمام") } } }
        item { OutlinedTextField(selectedChannelId,{selectedChannelId=it},label={Text("معرّف قناة للنشر")},modifier=Modifier.fillMaxWidth()) }
        item { OutlinedTextField(channelPostDraft,{channelPostDraft=it},label={Text("منشور القناة")},modifier=Modifier.fillMaxWidth()) }
        item { Button(enabled=selectedChannelId.isNotBlank()&&channelPostDraft.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.postCommunityChannel(context,selectedChannelId,channelPostDraft)}; status=if(r.ok){channelPostDraft="";"تم نشر رسالة القناة."} else "تعذر النشر: ${r.errorText(language)}" }},modifier=Modifier.fillMaxWidth()) { Text("نشر في القناة") } }
        item { OutlinedButton(enabled=selectedChannelId.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.communityChannelFeed(context,selectedChannelId)}; if(r.ok)channelFeed=JSONArray(r.body) else status="تعذر فتح موجز القناة." }},modifier=Modifier.fillMaxWidth()) { Text("فتح موجز القناة المحددة") } }
        items(channelFeed.length()) { i -> val p=channelFeed.optJSONObject(i) ?: JSONObject(); Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(10.dp)) { Text("@${p.optString("username")}",fontWeight=FontWeight.Bold); Text(p.optString("body")) } } }
        item { Text("Broadcast Channels · قنوات البث الحالية",fontWeight=FontWeight.Bold) }
        items(broadcastChannels.length()) { i -> val c=broadcastChannels.optJSONObject(i) ?: JSONObject(); Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Text("${c.optString("name")} · ${c.optInt("member_count")} مشترك"); TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.joinCreatorChannel(context,c.optString("id"),!c.optBoolean("joined"))}; status=if(r.ok)"تم تحديث اشتراك قناة البث." else "تعذر تحديث الاشتراك: ${r.errorText(language)}";refreshChannels() }}) { Text(if(c.optBoolean("joined"))"إلغاء الاشتراك" else "اشتراك") } } }

        item { HorizontalDivider(); Text("Live Streaming · البث المباشر",fontWeight=FontWeight.Bold) }
        item { OutlinedTextField(liveTitle,{liveTitle=it},label={Text("عنوان البث")},modifier=Modifier.fillMaxWidth()) }
        item { Button(enabled=liveTitle.length>=3,onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.createSocialLive(context,liveTitle,"")}; status=if(r.ok){liveTitle="";refreshLives();"تم إنشاء جلسة بث مجدولة. يلزم ربط مزود بث لتشغيل الفيديو."} else "تعذر إنشاء جلسة البث: ${r.errorText(language)}" }},modifier=Modifier.fillMaxWidth()) { Text("إنشاء جلسة بث") } }
        items(lives.length()) { i -> val l=lives.optJSONObject(i) ?: JSONObject(); Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Column(Modifier.weight(1f)) { Text(l.optString("title"),fontWeight=FontWeight.Bold); Text("${l.optString("status")} · ${l.optString("transport_provider")}",style=MaterialTheme.typography.labelSmall) }; TextButton(onClick={selectedLiveId=l.optString("id");scope.launch { val r=withContext(Dispatchers.IO){ApiClient.joinSocialLive(context,selectedLiveId,true)}; status=if(r.ok)"انضممت إلى جلسة البث." else "تعذر الانضمام: ${r.errorText(language)}"; val c=withContext(Dispatchers.IO){ApiClient.socialLiveComments(context,selectedLiveId)};if(c.ok)liveComments=JSONArray(c.body) }}) { Text("انضمام") } } }
        item { OutlinedTextField(selectedLiveId,{selectedLiveId=it},label={Text("معرّف جلسة البث")},modifier=Modifier.fillMaxWidth()) }
        item { Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) { OutlinedButton(enabled=selectedLiveId.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.startSocialLive(context,selectedLiveId)}; status=if(r.ok)"بدأ البث." else "لم يبدأ البث: يلزم إعداد مزود فيديو SFU/RTMP أولاً. ${r.errorText(language)}" }},modifier=Modifier.weight(1f)) { Text("بدء البث") }; OutlinedButton(enabled=selectedLiveId.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.endSocialLive(context,selectedLiveId)}; status=if(r.ok)"انتهى البث." else "تعذر إنهاء البث: ${r.errorText(language)}" }},modifier=Modifier.weight(1f)) { Text("إنهاء البث") } } }
        item { OutlinedTextField(liveComment,{liveComment=it},label={Text("تعليق مباشر")},modifier=Modifier.fillMaxWidth()) }
        item { Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) { Button(enabled=selectedLiveId.isNotBlank()&&liveComment.isNotBlank(),onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.sendSocialLiveComment(context,selectedLiveId,liveComment)}; status=if(r.ok){liveComment="";val c=withContext(Dispatchers.IO){ApiClient.socialLiveComments(context,selectedLiveId)};if(c.ok)liveComments=JSONArray(c.body);"تم إرسال التعليق."} else "تعذر إرسال التعليق: ${r.errorText(language)}" }}) { Text("إرسال تعليق") }; TextButton(onClick={scope.launch { val c=withContext(Dispatchers.IO){ApiClient.socialLiveComments(context,selectedLiveId)};if(c.ok)liveComments=JSONArray(c.body) }}) { Text("تحديث التعليقات") } } }
        items(liveComments.length()) { i -> val c=liveComments.optJSONObject(i) ?: JSONObject(); Text("@${c.optString("username")}: ${c.optString("body")}") }
        item { Text("حالة البث: إدارة الجلسات والتعليقات وإشارات WebRTC مهيأة؛ بث الفيديو الفعلي لا يبدأ قبل إعداد مزود SFU/RTMP وربط مفاتيحه وعميل الفيديو.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error) }

        item { HorizontalDivider(); Text("Memories · ذكرياتك في مثل هذا اليوم",fontWeight=FontWeight.Bold) }
        item { OutlinedButton(onClick={refreshMemories()},modifier=Modifier.fillMaxWidth()) { Text("تحديث الذكريات") } }
        items(memories.length()) { i -> val m=memories.optJSONObject(i) ?: JSONObject(); Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(10.dp)) { Text("${m.optInt("years_ago")} سنة مضت · ${m.optString("content_type")}",fontWeight=FontWeight.Bold); Text(m.optString("body",m.optString("caption"))); Text(m.optString("original_created_at"),style=MaterialTheme.typography.labelSmall) } } }
        item { Text(status,style=MaterialTheme.typography.bodySmall) }
    }
}
