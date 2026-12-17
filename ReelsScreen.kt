package com.globalsouq.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.DisposableEffect
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.net.Uri
import android.content.Intent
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

@Composable
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class) // ExoPlayer media-source setup is media3 @UnstableApi
internal fun ColumnScope.ReelsExperience(reels: JSONArray, apiMessage: String, onNavigate: (Screen) -> Unit, onRefresh: () -> Unit) {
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
                                        TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.addToCart(context,linkedProduct.optString("product_id"),productPrice.optString("currency_code"),1)};if(r.ok){uploadMessage=uiText(language, "أُضيف المنتج إلى السلة؛ يمكنك إتمام الطلب الآن.", "Added to cart — you can complete your order now.", "زیادکرا بۆ سەبەتە؛ ئێستا دەتوانیت داواکاری تەواو بکەیت.");onNavigate(Screen.CART)}else uploadMessage=uiText(language, "تعذرت الإضافة إلى السلة: ${r.errorText(language)}", "Could not add to cart: ${r.errorText(language)}", "نەتوانرا زیاد بکرێت بۆ سەبەتە: ${r.errorText(language)}") }}){Text(uiText(language, "أضف للسلة واشترِ", "Add to cart", "زیادکردن بۆ سەبەتە"),color=MaterialTheme.colorScheme.primary)}
                                        TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.startConversation(context,linkedProduct.optString("store_id"),uiText(language, "استفسار عن ${linkedProduct.optString("title")}", "Inquiry about ${linkedProduct.optString("title")}", "پرسیار دەربارەی ${linkedProduct.optString("title")}"))};if(r.ok)onNavigate(Screen.CHATS)else uploadMessage=uiText(language, "تعذرت مراسلة التاجر: ${r.errorText(language)}", "Could not message the seller: ${r.errorText(language)}", "نەتوانرا پەیام بۆ فرۆشیار بنێردرێت: ${r.errorText(language)}") }}){Text(uiText(language, "مراسلة التاجر", "Message seller", "پەیام بۆ فرۆشیار"),color=MaterialTheme.colorScheme.primary)}
                                    }
                                    TextButton(onClick={scope.launch { val r=withContext(Dispatchers.IO){ApiClient.createPriceAlert(context,linkedProduct.optString("product_id"),productPrice.optString("currency_code"))};uploadMessage=if(r.ok)uiText(language, "سننبهك عند انخفاض السعر.", "We will alert you when the price drops.", "ئاگادارت دەکەینەوە کاتێک نرخ کەم بێت.") else uiText(language, "تعذر تفعيل تنبيه السعر: ${r.errorText(language)}", "Could not enable the price alert: ${r.errorText(language)}", "نەتوانرا ئاگادارکردنەوەی نرخ چالاک بکرێت: ${r.errorText(language)}") }}){Text(uiText(language, "نبّهني عند انخفاض السعر", "Alert me on price drop", "ئاگادارم بکەرەوە بە کەمبوونی نرخ"),color=MaterialTheme.colorScheme.primary)}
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
                    if (!videoResult.ok) { uploadMessage = uiText(language, "فشل رفع الفيديو: ${videoResult.errorText(language)}", "Video upload failed: ${videoResult.errorText(language)}", "بارکردنی ڤیدیۆ سەرکەوتوو نەبوو: ${videoResult.errorText(language)}"); uploading = false; return@launch }
                    val videoJson = try { JSONObject(videoResult.body) } catch (_: Exception) { JSONObject() }
                    var coverUrl: String? = videoJson.optString("thumbnail_url").takeIf { it.isNotBlank() && it != "null" }
                    val selectedCover = coverUri
                    if (selectedCover != null) {
                        uploadMessage = uiText(language, "جارٍ رفع صورة الغلاف...", "Uploading cover image...", "بارکردنی وێنەی بەرگ...")
                        val coverResult = withContext(Dispatchers.IO) { ApiClient.uploadReelMedia(context, selectedCover, "image") }
                        if (!coverResult.ok) { uploadMessage = uiText(language, "تم رفع الفيديو لكن فشل الغلاف: ${coverResult.errorText(language)}", "Video uploaded but the cover failed: ${coverResult.errorText(language)}", "ڤیدیۆ بارکرا بەڵام بەرگ سەرکەوتوو نەبوو: ${coverResult.errorText(language)}"); uploading = false; return@launch }
                        val coverJson = JSONObject(coverResult.body)
                        coverUrl = coverJson.optString("thumbnail_url").takeIf { it.isNotBlank() && it != "null" } ?: coverJson.optString("url").takeIf { it.isNotBlank() }
                    }
                    val duration = withContext(Dispatchers.IO) {
                        val retriever = MediaMetadataRetriever()
                        try { retriever.setDataSource(context, selectedVideo); (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) } catch (_: Exception) { 0L } finally { try { retriever.release() } catch (_: Exception) {} }
                    }
                    if (duration !in 1000L..180000L) { uploadMessage = uiText(language, "مدة الفيديو يجب أن تكون بين ثانية و3 دقائق.", "Video length must be between 1 second and 3 minutes.", "درێژی ڤیدیۆ دەبێت لە نێوان ١ چرکە و ٣ خولەک بێت."); uploading = false; return@launch }
                    val created = withContext(Dispatchers.IO) { ApiClient.createReel(context, videoJson.optString("url"), coverUrl, caption, duration, storeId=selectedStoreId.takeIf { it.isNotBlank() }, topicTags=Regex("#([A-Za-z0-9_]{2,32})").findAll(caption).map { it.groupValues[1].lowercase() }.distinct().take(12).toList()) }
                    uploadMessage = if (created.ok) uiText(language, "تم نشر الفيديو بنجاح", "Video published successfully", "ڤیدیۆ بە سەرکەوتوویی بڵاوکرایەوە") else uiText(language, "فشل نشر الفيديو: ${created.errorText(language)}", "Could not publish the video: ${created.errorText(language)}", "نەتوانرا ڤیدیۆ بڵاو بکرێتەوە: ${created.errorText(language)}")
                    if (created.ok) {
                        val newReelId=try{JSONObject(created.body).optString("id")}catch(_:Exception){""}
                        if(newReelId.isNotBlank() && selectedReelProductId.isNotBlank()){
                            val linked=withContext(Dispatchers.IO){ApiClient.linkReelProduct(context,newReelId,selectedReelProductId,reelProductCurrency)}
                            uploadMessage=if(linked.ok) uiText(language, "تم نشر الفيديو وربط المنتج به؛ يمكن الشراء من داخل الفيديو.", "Video published and product linked — buyers can purchase from the video.", "ڤیدیۆ بڵاوکرایەوە و بەرهەم پەیوەست کرا؛ دەتوانرێت لە ناو ڤیدیۆکە بکڕدرێت.") else uiText(language, "نُشر الفيديو لكن تعذر ربط المنتج: ${linked.errorText(language)}", "Video published but linking the product failed: ${linked.errorText(language)}", "ڤیدیۆ بڵاوکرایەوە بەڵام بەستنەوەی بەرهەم سەرکەوتوو نەبوو: ${linked.errorText(language)}")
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
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class) // ExoPlayer media-source setup is media3 @UnstableApi
internal fun StoreReelsDialog(title: String, reels: JSONArray, onDismiss: () -> Unit) {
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
