package com.globalsouq.app

import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.common.MediaItem
import androidx.media3.ui.PlayerView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONArray
import org.json.JSONObject

@Composable
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class) // ExoPlayer media-source setup is media3 @UnstableApi
internal fun FollowingFeedScreen(language: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var feedItems by remember { mutableStateOf(JSONArray()) }
    var status by remember { mutableStateOf("جارٍ تحميل منشورات الحسابات التي تتابعها…") }
    var loading by remember { mutableStateOf(false) }
    fun refresh() { scope.launch { loading=true; val r=withContext(Dispatchers.IO){ApiClient.followingFeed(context)}; loading=false; if(r.ok) { try { feedItems=JSONArray(r.body); status=if(feedItems.length()==0) "لا توجد منشورات بعد. ابدأ بمتابعة المستخدمين والتجار." else "أحدث منشورات وReels للحسابات التي تتابعها." } catch (_:Exception) { status="استجابة الخلاصة غير صالحة." } } else status="تعذر تحميل الخلاصة (${r.status})." } }
    LaunchedEffect(Unit) { refresh() }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().pointerInput(loading) {
            var pulled = 0f
            detectVerticalDragGestures(
                onVerticalDrag = { _, delta -> if (delta > 0) pulled += delta },
                onDragEnd = { if (pulled > 64f && !loading) refresh(); pulled = 0f },
                onDragCancel = { pulled = 0f }
            )
        },horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
            Column {
                Text(uiText(language,"منشورات المتابَعين","Following feed","بابەتەکانی شوێنکەوتووان"),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                Text(uiText(language,"اسحب للأسفل لتحديث الجديد","Pull down to refresh","بۆ نوێکردنەوە بۆ خوارەوە ڕابکێشە"),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(enabled=!loading,onClick={refresh()}) { if(loading) CircularProgressIndicator(Modifier.size(20.dp),strokeWidth=2.dp) else Icon(Icons.Default.Refresh,contentDescription=uiText(language,"تحديث الخلاصة","Refresh feed","نوێکردنەوەی خۆراک")) }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (feedItems.length() == 0 && !loading) SouqEmptyState(Icons.Default.People, uiText(language,"لا توجد منشورات بعد","No posts yet","هێشتا بابەت نییە"), status) else Text(status,style=MaterialTheme.typography.bodySmall)
        LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            items(feedItems.length()) { index ->
                val entry=feedItems.optJSONObject(index) ?: JSONObject()
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(2.dp)) { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val authorName = entry.optString("display_name").ifBlank { entry.optString("username") }.ifBlank { "حساب" }
                        val isReelEntry = entry.optString("content_type") == "reel"
                        SouqAvatarInitial(authorName, 40.dp)
                        Column(Modifier.weight(1f)) {
                            Text(authorName, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text("@${entry.optString("username")}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Box(Modifier.clip(RoundedCornerShape(50)).background(if (isReelEntry) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 10.dp, vertical = 4.dp)) { Text(if (isReelEntry) "Reel" else "منشور", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold) }
                    }
                    if(entry.optString("content_type")=="reel") {
                        val videoUrl=ApiClient.resolveReelMediaUrl(context,entry.optString("video_url"))
                        if (videoUrl.startsWith("https://")) {
                            val player=remember(videoUrl) { ExoPlayer.Builder(context).setMediaSourceFactory(DefaultMediaSourceFactory(DefaultHttpDataSource.Factory().setDefaultRequestProperties(ApiClient.reelMediaHeaders(context,videoUrl)))).build().apply { setMediaItem(MediaItem.fromUri(videoUrl)); playWhenReady=false; prepare() } }
                            DisposableEffect(player) { onDispose { player.release() } }
                            AndroidView(factory={ viewContext -> PlayerView(viewContext).apply { this.player=player; useController=true; resizeMode=AspectRatioFrameLayout.RESIZE_MODE_FIT } },update={it.player=player},modifier=Modifier.fillMaxWidth().height(280.dp))
                        } else Text("الفيديو غير متاح حالياً.")
                        Text(entry.optString("caption").ifBlank { "فيديو جديد" })
                    } else {
                        Text(entry.optString("body"))
                        val postMedia=entry.optJSONArray("media") ?: JSONArray()
                        (0 until postMedia.length()).forEach { mediaIndex ->
                            val mediaId=postMedia.optString(mediaIndex)
                            if(mediaId.isNotBlank()) SocialMediaImage(mediaId)
                        }
                    }
                    if(entry.optString("store_id").isNotBlank() && entry.optString("store_id")!="null") Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Icon(SouqIcons.Store, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary); Text("محتوى مرتبط بمتجر تاجر", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) }
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { Icon(SouqIcons.Heart, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant); Text("${entry.optInt("like_count")}", style = MaterialTheme.typography.labelMedium) }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { Icon(SouqIcons.Chat, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant); Text("${entry.optInt("comment_count")}", style = MaterialTheme.typography.labelMedium) }
                    }
                } }
            }
        }
    }
}
