package com.globalsouq.app

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import java.io.File
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.*
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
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
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.delay
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import android.content.Intent
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject

@Suppress("DEPRECATION")
internal fun createChatAudioRecorder(context: android.content.Context): MediaRecorder =
    if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MarketShell(screen: Screen, language: String, onNavigate: (Screen) -> Unit, onBack: () -> Unit, onLogout: () -> Unit, onLanguage: (String) -> Unit, darkMode: Boolean, onDarkModeChange: (Boolean) -> Unit) {
    // Right-to-left visual order: profile, chats, [+], market, home — like the new reference design.
    val tabs = listOf(Screen.PROFILE, Screen.CHATS, Screen.STORES, Screen.HOME)
    var isMerchant by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var tabResetKey by remember { mutableStateOf(0) }
    var logoutConfirm by remember { mutableStateOf(false) }
    var notificationsOpen by remember { mutableStateOf(false) }
    var profileLoaded by remember { mutableStateOf(false) }
    val roleContext = LocalContext.current
    LaunchedEffect(Unit) {
        if (!profileLoaded) {
            val profile = withContext(Dispatchers.IO) { ApiClient.me(roleContext) }
            if (profile.ok) try {
                val json = JSONObject(profile.body)
                val roles = json.optJSONArray("roles")
                isMerchant = json.optString("account_type") == "business" || (0 until (roles?.length() ?: 0)).any { roles?.optString(it) == "merchant" }
            } catch (_: Exception) { }
            profileLoaded = true
        }
    }
    Scaffold(bottomBar = {
        SouqBottomBar(
            items = tabs.map { item ->
                SouqNavItem(
                    label = when (language) { "en" -> item.labelEn; "ku" -> item.labelKu; "ar" -> item.labelAr; else -> item.labelEn },
                    icon = souqIconFor(item),
                    selected = screen == item,
                    onClick = { if (screen != item) onNavigate(item) else tabResetKey++ }
                )
            },
            centerAction = { onNavigate(Screen.SOCIAL) },
            centerLabel = uiText(language, "إنشاء", "Create", "دروستکردن")
        )
    }) { padding ->
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        var lastBackPress by remember { mutableStateOf(0L) }
        BackHandler(enabled = screen != Screen.HOME) { onBack() }
        BackHandler(enabled = screen == Screen.HOME) {
            val now = System.currentTimeMillis()
            if (now - lastBackPress < 2000L) (context as? android.app.Activity)?.finish()
            else { lastBackPress = now; android.widget.Toast.makeText(context, uiText(language, "اضغط مرة أخرى للخروج", "Press back again to exit", "جارێکی تر دابگرە بۆ دەرچوون"), android.widget.Toast.LENGTH_SHORT).show() }
        }
        var apiMessage by remember { mutableStateOf("") }
        var chatList by remember { mutableStateOf(JSONArray()) }
        var chatMessages by remember { mutableStateOf(JSONArray()) }
        var chatPresence by remember { mutableStateOf(JSONArray()) }
        var chatNotifications by remember { mutableStateOf(JSONArray()) }
        var notificationStatus by remember { mutableStateOf("") }
        var notificationsRefreshing by remember { mutableStateOf(false) }
        val notificationRefreshMutex = remember { Mutex() }
        val notificationsMarkingIds = remember { StateStringSet() }
        suspend fun refreshNotifications(showFailure: Boolean = false) {
            // Serialize refreshes instead of dropping a trigger while another request is in flight.
            notificationRefreshMutex.withLock {
                notificationsRefreshing = true
                try {
                    val result = withContext(Dispatchers.IO) { ApiClient.notifications(context) }
                    if (result.ok) {
                        val parsed = JSONArray(result.body)
                        chatNotifications = parsed
                        // Keep the local database copy fresh for offline viewing.
                        if (parsed.length() > 0) SouqLocalStore.saveList(context, SouqLocalStore.TABLE_NOTIFICATIONS, parsed)
                        notificationStatus = ""
                    } else {
                        // No connection: serve the last saved copy from the local database.
                        if (chatNotifications.length() == 0) {
                            val cached = SouqLocalStore.loadList(context, SouqLocalStore.TABLE_NOTIFICATIONS)
                            if (cached.length() > 0) { chatNotifications = cached; notificationStatus = "عرض نسخة محفوظة من الإشعارات (لا يوجد اتصال)." }
                            else if (showFailure) notificationStatus = uiText(language, "تعذر تحديث الإشعارات (${result.status}).", "Could not update notifications (${result.status}).", "نوێکردنەوەی ئاگادارکردنەوەکان سەرکەوتوو نەبوو (${result.status}).")
                        } else if (showFailure) {
                            notificationStatus = uiText(language, "تعذر تحديث الإشعارات (${result.status}).", "Could not update notifications (${result.status}).", "نوێکردنەوەی ئاگادارکردنەوەکان سەرکەوتوو نەبوو (${result.status}).")
                        }
                    }
                } catch (_: Exception) {
                    if (showFailure) notificationStatus = "تعذر قراءة الإشعارات من الخادم."
                } finally {
                    notificationsRefreshing = false
                }
            }
        }
        suspend fun markNotificationReadSafely(notification: JSONObject) {
            val notificationId = notification.optString("id").takeIf { it.isNotBlank() && it != "null" }
            if (notificationId == null) {
                notificationStatus = uiText(language, "تعذر تحديد الإشعار: المعرّف غير صالح.", "Could not identify the notification: invalid id.", "ناتوانرێت ئاگادارکردنەوە دیاری بکرێت: ناسنامە دروست نییە.")
                return
            }
            if (!notificationsMarkingIds.add(notificationId)) return
            try {
                val marked = withContext(Dispatchers.IO) { ApiClient.markNotificationRead(context, notificationId) }
                if (!marked.ok) {
                    notificationStatus = uiText(language, "تعذر تحديد الإشعار كمقروء (${marked.status}).", "Could not mark the notification as read (${marked.status}).", "ناتوانرێت ئاگادارکردنەوە وەک خوێندراو دیاری بکرێت (${marked.status}).")
                    return
                }
                val accepted = try { JSONObject(marked.body).optBoolean("success") } catch (_: Exception) { false }
                if (accepted) refreshNotifications(showFailure = true)
                else notificationStatus = "هذا الإشعار غير متاح أو لا تملك صلاحية تعديله."
            } catch (_: Exception) {
                notificationStatus = "تعذر الاتصال بالخادم لتحديث حالة الإشعار."
            } finally {
                notificationsMarkingIds.remove(notificationId)
            }
        }
        val lifecycleOwner = LocalLifecycleOwner.current
        var appInForeground by remember(lifecycleOwner) {
            mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
        }
        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> appInForeground = true
                    Lifecycle.Event.ON_STOP -> appInForeground = false
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
        // Refresh on foreground entry and poll only while the app is visible. Not keyed on `screen`:
        // that restarted the request and the 30 s timer on every navigation (AUDIT_REPORT #13).
        LaunchedEffect(appInForeground) {
            if (appInForeground) {
                refreshNotifications(showFailure = true)
                while (true) {
                    delay(30_000)
                    refreshNotifications(showFailure = notificationsOpen)
                }
            }
        }
        LaunchedEffect(notificationsOpen) {
            if (notificationsOpen) refreshNotifications(showFailure = true)
        }
        val notificationPrefs = remember(context) { context.getSharedPreferences("gsq_settings", android.content.Context.MODE_PRIVATE) }
        val visibleNotifications = (0 until chatNotifications.length()).mapNotNull { chatNotifications.optJSONObject(it) }.filter { notification ->
            when (notification.optString("type")) {
                "new_message", "direct_message", "group_message" -> notificationPrefs.getBoolean("notify_messages", true)
                "new_follower", "follow_request", "follow_request_accepted" -> notificationPrefs.getBoolean("notify_follows", true)
                "order_created", "new_store_order", "shipment_update", "business_application_review", "store_review", "store_verification_review", "new_order", "order_update", "promotion", "offer" -> notificationPrefs.getBoolean("notify_commerce", true)
                else -> notificationPrefs.getBoolean("notify_social", true)
            }
        }
        val unreadNotificationCount = visibleNotifications.count { n -> n.optString("read_at").isBlank() || n.optString("read_at") == "null" }
        var typingStatus by remember { mutableStateOf("") }
        var editingMessageId by remember { mutableStateOf<String?>(null) }
        var editingDraft by remember { mutableStateOf("") }
        var selectedConversationId by remember { mutableStateOf<String?>(null) }
        var chatSearchQuery by remember { mutableStateOf("") }
        var chatListFilter by remember { mutableStateOf("all") } // all | unread
        var chatTargetUserId by remember { mutableStateOf<String?>(null) }
        var chatUserBlocked by remember { mutableStateOf(false) }
        var messageDraft by remember { mutableStateOf("") }
        var chatWebSocket by remember { mutableStateOf<WebSocket?>(null) }
        var voiceRecorder by remember { mutableStateOf<MediaRecorder?>(null) }
        var voiceFile by remember { mutableStateOf<File?>(null) }
        var isRecordingVoice by remember { mutableStateOf(false) }
        var replyTargetId by remember { mutableStateOf<String?>(null) }
        var selectedMessageMenuId by remember { mutableStateOf<String?>(null) }
        var chatReportDialogOpen by remember { mutableStateOf(false) }
        var chatReportMessageId by remember { mutableStateOf("") }
        var chatReportReason by remember { mutableStateOf("spam") }
        var chatReportDescription by remember { mutableStateOf("") }
        val attachmentPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            val conversationId = selectedConversationId
            if (uri != null && conversationId != null) scope.launch {
                apiMessage = "جارٍ رفع المرفق..."
                val uploaded = withContext(Dispatchers.IO) { ApiClient.uploadChatMedia(context, conversationId, uri) }
                if (uploaded.ok) {
                    try {
                        val media = JSONObject(uploaded.body)
                        val sent = withContext(Dispatchers.IO) { ApiClient.sendMessage(context, conversationId, "", media.getString("url"), media.getString("message_kind"), media.getString("mime_type"), media.getLong("size_bytes"), replyTargetId) }
                        if (sent.ok) { replyTargetId = null; val refreshed = withContext(Dispatchers.IO) { ApiClient.messages(context, conversationId) }; if (refreshed.ok) chatMessages = JSONArray(refreshed.body); apiMessage = uiText(language, "تم إرسال المرفق", "Attachment sent", "هاوپێچەکە نێردرا") } else apiMessage = uiText(language, "فشل إرسال المرفق: ${sent.errorText(language)}", "Failed to send attachment: ${sent.errorText(language)}", "ناردنی هاوپێچ سەرکەوتوو نەبوو: ${sent.errorText(language)}")
                    } catch (error: Exception) { apiMessage = "استجابة رفع غير صالحة" }
                } else apiMessage = uiText(language, "فشل رفع الملف: ${uploaded.errorText(language)}", "Failed to upload file: ${uploaded.errorText(language)}", "بارکردنی فایل سەرکەوتوو نەبوو: ${uploaded.errorText(language)}")
            }
        }
        val audioPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                var recorder: MediaRecorder? = null
                try {
                    val file = File(context.cacheDir, "gsq_voice_${System.currentTimeMillis()}.m4a")
                    val activeRecorder = createChatAudioRecorder(context)
                    recorder = activeRecorder
                    activeRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
                    activeRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    activeRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    activeRecorder.setAudioSamplingRate(44100)
                    activeRecorder.setAudioEncodingBitRate(96000)
                    activeRecorder.setOutputFile(file.absolutePath)
                    activeRecorder.prepare(); activeRecorder.start()
                    voiceRecorder = activeRecorder; voiceFile = file; isRecordingVoice = true; apiMessage = uiText(language, "جارٍ تسجيل الرسالة الصوتية...", "Recording voice message...", "تۆمارکردنی دەنگ دەستپێکردووە...")
                } catch (error: Exception) { recorder?.release(); voiceRecorder = null; isRecordingVoice = false; apiMessage = uiText(language, "تعذر بدء التسجيل", "Could not start recording", "تۆمارکردن دەستپێ نەکرا") }
            } else apiMessage = "يجب السماح باستخدام الميكروفون لتسجيل رسالة صوتية"
        }
        fun startVoiceRecording() {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                var recorder: MediaRecorder? = null
                try {
                    val file = File(context.cacheDir, "gsq_voice_${System.currentTimeMillis()}.m4a")
                    val activeRecorder = createChatAudioRecorder(context)
                    recorder = activeRecorder
                    activeRecorder.setAudioSource(MediaRecorder.AudioSource.MIC); activeRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    activeRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC); activeRecorder.setAudioSamplingRate(44100); activeRecorder.setAudioEncodingBitRate(96000)
                    activeRecorder.setOutputFile(file.absolutePath); activeRecorder.prepare(); activeRecorder.start()
                    voiceRecorder = activeRecorder; voiceFile = file; isRecordingVoice = true; apiMessage = uiText(language, "جارٍ تسجيل الرسالة الصوتية...", "Recording voice message...", "تۆمارکردنی دەنگ دەستپێکردووە...")
                } catch (error: Exception) { recorder?.release(); voiceRecorder = null; isRecordingVoice = false; apiMessage = uiText(language, "تعذر بدء التسجيل", "Could not start recording", "تۆمارکردن دەستپێ نەکرا") }
            } else audioPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
        fun stopAndSendVoice() {
            val conversationId = selectedConversationId ?: return
            val file = voiceFile ?: return
            var recordingValid = true
            try { voiceRecorder?.stop() } catch (_: Exception) { recordingValid = false; apiMessage = uiText(language, "التسجيل قصير جداً أو تعذر حفظه", "Recording too short or could not be saved", "تۆمارکردن زۆر کورتە یان پاشەکەوت نەکرا") }
            voiceRecorder?.release(); voiceRecorder = null; isRecordingVoice = false; voiceFile = null
            if (!recordingValid) { file.delete(); return }
            scope.launch {
                val uploaded = withContext(Dispatchers.IO) { ApiClient.uploadChatMediaFile(context, conversationId, file, "audio/mp4") }
                if (uploaded.ok) {
                    try {
                        val media = JSONObject(uploaded.body)
                        val sent = withContext(Dispatchers.IO) { ApiClient.sendMessage(context, conversationId, "", media.getString("url"), "audio", "audio/mp4", media.getLong("size_bytes"), replyTargetId) }
                        if (sent.ok) { replyTargetId = null; val refreshed = withContext(Dispatchers.IO) { ApiClient.messages(context, conversationId) }; if (refreshed.ok) chatMessages = JSONArray(refreshed.body); apiMessage = uiText(language, "تم إرسال الرسالة الصوتية", "Voice message sent", "پەیامی دەنگی نێردرا") } else apiMessage = uiText(language, "فشل إرسال الرسالة الصوتية", "Failed to send voice message", "ناردنی پەیامی دەنگی سەرکەوتوو نەبوو")
                    } catch (_: Exception) { apiMessage = "استجابة رفع الصوت غير صالحة" }
                } else apiMessage = uiText(language, "فشل رفع الرسالة الصوتية: ${uploaded.errorText(language)}", "Failed to upload voice message: ${uploaded.errorText(language)}", "بارکردنی پەیامی دەنگی سەرکەوتوو نەبوو: ${uploaded.errorText(language)}")
                file.delete()
            }
        }
        LaunchedEffect(screen, selectedConversationId, chatTargetUserId) {
            if (screen == Screen.CHATS) {
                // Capture the conversation id once: the state can be cleared while a
                // request is in flight, and a bare `!!` would crash in that window.
                val conversationId = selectedConversationId
                val result = withContext(Dispatchers.IO) {
                    if (conversationId == null) ApiClient.conversations(context) else ApiClient.messages(context, conversationId)
                }
                apiMessage = if (result.ok) uiText(language, "متصل بالخادم", "Connected to server", "پەیوەست بە سێرڤەر") else uiText(language, "تعذر الاتصال (${result.status}): ${result.errorText(language)}", "Connection failed (${result.status}): ${result.errorText(language)}", "پەیوەندی نەکرا (${result.status}): ${result.errorText(language)}")
                if (result.ok) try {
                    if (conversationId == null) {
                        chatList = JSONArray(result.body)
                        // Refresh the local database copy of conversations for offline use.
                        if (chatList.length() > 0) SouqLocalStore.saveList(context, SouqLocalStore.TABLE_CONVERSATIONS, chatList)
                    } else chatMessages = JSONArray(result.body)
                } catch (_: Exception) { apiMessage = "استجابة المحادثات غير صالحة" }
                else if (conversationId == null && chatList.length() == 0) {
                    // Offline: show the last saved conversations from the local database.
                    val cached = withContext(Dispatchers.IO) { SouqLocalStore.loadList(context, SouqLocalStore.TABLE_CONVERSATIONS) }
                    if (cached.length() > 0) { chatList = cached; apiMessage = "عرض نسخة محفوظة من المحادثات (لا يوجد اتصال)." }
                }
                if (conversationId != null) {
                    val presence = withContext(Dispatchers.IO) { ApiClient.chatPresence(context, conversationId) }
                    if (presence.ok) try { chatPresence = JSONArray(presence.body) } catch (_: Exception) { chatPresence = JSONArray() }
                    val target = chatTargetUserId
                    if (target != null) {
                        val blockStatus = withContext(Dispatchers.IO) { ApiClient.chatBlockStatus(context, conversationId, target) }
                        if (blockStatus.ok) try { chatUserBlocked = JSONObject(blockStatus.body).optBoolean("blocked") } catch (_: Exception) { }
                    }
                }
            }
        }
        DisposableEffect(screen, selectedConversationId) {
            val conversationId = selectedConversationId
            var disposed = false
            var reconnectAttempt = 0
            if (screen == Screen.CHATS && conversationId != null) {
                chatWebSocket = ApiClient.connectChat(context, conversationId, object : WebSocketListener() {
                    // A dropped socket (network change, server restart) is reopened with backoff while this chat
                    // stays open, then messages are re-fetched to catch up on anything missed (AUDIT_REPORT #12).
                    private fun reconnectLater(webSocket: WebSocket) {
                        val listener = this
                        scope.launch {
                            if (disposed || webSocket !== chatWebSocket) return@launch
                            delay(minOf(30_000L, 1_000L shl reconnectAttempt.coerceAtMost(5)))
                            reconnectAttempt++
                            if (disposed || webSocket !== chatWebSocket) return@launch
                            chatWebSocket = ApiClient.connectChat(context, conversationId, listener)
                            val refreshed = withContext(Dispatchers.IO) { ApiClient.messages(context, conversationId) }
                            if (refreshed.ok && !disposed) try { chatMessages = JSONArray(refreshed.body) } catch (_: Exception) { }
                        }
                    }
                    override fun onOpen(webSocket: WebSocket, response: okhttp3.Response) { scope.launch { reconnectAttempt = 0 } }
                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: okhttp3.Response?) = reconnectLater(webSocket)
                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = reconnectLater(webSocket)
                    // Typing events only update the indicator. Other events trigger one debounced refresh of
                    // messages + presence, so a burst of events costs 2 requests instead of 3 per event, and
                    // notifications stay on their own 30 s poll (AUDIT_REPORT #11).
                    private var refreshJob: Job? = null
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        scope.launch {
                            val event = try { JSONObject(text) } catch (_: Exception) { null }
                            if (event?.optString("type") == "typing.changed") {
                                if (event.optString("user_id") != ApiClient.currentUserId()) typingStatus = if (event.optBoolean("typing")) uiText(language, "الطرف الآخر يكتب الآن...", "The other side is typing...", "ئەوی تر دەنووسێت...") else ""
                                return@launch
                            }
                            refreshJob?.cancel()
                            refreshJob = scope.launch {
                                delay(400)
                                val refreshed = withContext(Dispatchers.IO) { ApiClient.messages(context, conversationId) }
                                if (refreshed.ok && !disposed) {
                                    try { chatMessages = JSONArray(refreshed.body) } catch (_: Exception) { /* keep previous data */ }
                                }
                                val presence = withContext(Dispatchers.IO) { ApiClient.chatPresence(context, conversationId) }
                                if (presence.ok && !disposed) {
                                    try { chatPresence = JSONArray(presence.body) } catch (_: Exception) { /* keep previous data */ }
                                }
                            }
                        }
                    }
                })
            }
            onDispose { disposed = true; chatWebSocket?.close(1000, "Chat screen closed"); chatWebSocket = null; try { voiceRecorder?.stop() } catch (_: Exception) {}; voiceRecorder?.release(); voiceRecorder = null; voiceFile?.delete(); voiceFile = null; isRecordingVoice = false }
        }
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp, vertical = 10.dp)) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(Modifier.fillMaxWidth().padding(bottom=4.dp), horizontalArrangement = Arrangement.Start, verticalAlignment = Alignment.CenterVertically) {
                    if (screen != Screen.HOME && screen !in tabs) {
                        Box(Modifier.size(42.dp).clip(androidx.compose.foundation.shape.CircleShape).background(MaterialTheme.colorScheme.primaryContainer).clickable { onBack() }, contentAlignment = Alignment.Center) {
                            Icon(if (SouqLanguages.isRtl(language)) Icons.AutoMirrored.Filled.ArrowForward else Icons.AutoMirrored.Filled.ArrowBack, contentDescription = uiText(language, "رجوع", "Back", "گەڕانەوە"), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Default.Menu, contentDescription = uiText(language,"فتح القائمة الجانبية","Open side navigation","کردنەوەی لیستی لاوەکی"), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
                    }
                    if (logoutConfirm) AlertDialog(
                        onDismissRequest = { logoutConfirm = false }, shape = RoundedCornerShape(28.dp),
                        title = { Text(uiText(language, "تسجيل الخروج", "Sign out", "چوونەدەرەوە")) },
                        text = { Text(uiText(language, "هل تريد تسجيل الخروج من حسابك؟", "Do you want to sign out of your account?", "دەتەوێت لە هەژمارەکەت بچیتە دەرەوە؟")) },
                        confirmButton = { TextButton(onClick = { logoutConfirm = false; onLogout() }) { Text(uiText(language, "خروج", "Sign out", "دەرچوون"), color = MaterialTheme.colorScheme.tertiary, fontWeight = FontWeight.Bold) } },
                        dismissButton = { TextButton(onClick = { logoutConfirm = false }) { Text(uiText(language, "إلغاء", "Cancel", "هەڵوەشاندنەوە")) } }
                    )
                    if (menuExpanded) androidx.compose.ui.window.Dialog(onDismissRequest = { menuExpanded = false }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
                        val drawerIsRtl = SouqLanguages.isRtl(language)
                        CompositionLocalProvider(LocalLayoutDirection provides if (drawerIsRtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                            Box(Modifier.fillMaxSize(), contentAlignment = if (drawerIsRtl) Alignment.CenterEnd else Alignment.CenterStart) {
                                // Logical end maps to the drawer's inner edge in both RTL and LTR layouts.
                                val drawerShape = RoundedCornerShape(topEnd=22.dp,bottomEnd=22.dp)
                                Surface(Modifier.fillMaxHeight().fillMaxWidth(0.88f), shape=drawerShape, tonalElevation=8.dp) {
                                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement=Arrangement.spacedBy(4.dp)) {
                                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(SouqPalette.PetrolDeep, SouqPalette.Petrol, SouqPalette.PetrolSoft)))) {
                                            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                Box(Modifier.size(46.dp).background(Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) { SouqBrandMark(Modifier.fillMaxSize().padding(8.dp)) }
                                                Column(Modifier.weight(1f)) {
                                                    Text("GLOBAL SOUQ", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                                                    Text(uiText(language, "تسوّق · تواصل · شارك", "Shop · Connect · Share", "بازرگانی · پەیوەندی · هاوبەشی"), color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall)
                                                }
                                                IconButton(onClick = { menuExpanded = false }) { Icon(Icons.Default.Close, contentDescription = uiText(language,"إغلاق القائمة","Close menu","داخستنی لیست"), tint = Color.White) }
                                            }
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        @Composable fun menuEntry(label:String, icon: androidx.compose.ui.graphics.vector.ImageVector, destination:Screen) {
                                            NavigationDrawerItem(label={Text(label)},selected=screen==destination,icon={Icon(icon,null)},onClick={menuExpanded=false;onNavigate(destination)},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(16.dp),colors=NavigationDrawerItemDefaults.colors(selectedContainerColor=MaterialTheme.colorScheme.primaryContainer,unselectedContainerColor=Color.Transparent))
                                        }
                                        @Composable fun menuSection(text:String) { Text(text,Modifier.padding(start=12.dp,top=12.dp,bottom=2.dp),style=MaterialTheme.typography.labelMedium,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.secondary) }
                                        menuSection(uiText(language,"التسوّق","Shopping","کڕین"))
                                        menuEntry(uiText(language,"طلباتي","My orders","داواکارییەکانم"),Icons.Default.ReceiptLong,Screen.ORDERS)
                                        menuEntry(uiText(language,"سلة المشتريات","Shopping cart","سەبەتەی کڕین"),SouqIcons.Bag,Screen.CART)
                                        menuEntry(uiText(language,"الخدمات الذكية","Smart services","خزمەتگوزارییە زیرەکەکان"),Icons.Default.AutoAwesome,Screen.COMMERCE_TOOLS)
                                        menuEntry(uiText(language,"الصيانة والمستعمل والمزادات","Repair, used & auctions","چاککردنەوە و بەکارهاتوو و مزاد"),Icons.Default.Build,Screen.ADVANCED_SERVICES)
                                        menuSection(uiText(language,"المجتمع","Community","کۆمەڵگا"))
                                        menuEntry(uiText(language,"خلاصة المتابَعين","Following feed","خۆراکی شوێنکەوتووان"),Icons.Default.People,Screen.FOLLOWING)
                                        menuEntry(uiText(language,"الاستكشاف والمقترحات","Discover & suggestions","دۆزینەوە و پێشنیارەکان"),Icons.Default.Explore,Screen.SOCIAL_STUDIO)
                                        menuEntry(uiText(language,"المجتمع","Community","کۆمەڵگا"),Icons.Default.Groups,Screen.SOCIAL)
                                        menuSection(uiText(language,"حسابي","My account","هەژمارەکەم"))
                                        menuEntry(uiText(language,"ملفي الشخصي","My profile","پرۆفایلەکەم"),SouqIcons.Profile,Screen.PROFILE)
                                        menuEntry(uiText(language,"الإعدادات","Settings","ڕێکخستنەکان"),Icons.Default.Settings,Screen.SETTINGS)
                                        menuEntry(if (isMerchant) uiText(language,"إدارة المتجر","Store management","بەڕێوەبردنی فرۆشگا") else uiText(language,"افتح متجرك على GLOBAL SOUQ","Open your store","فرۆشگای خۆت بکەرەوە"),SouqIcons.Store,Screen.MERCHANT_STUDIO)
                                        if(isMerchant) menuEntry(uiText(language,"قسم الصيانة","Repair center","بەشی چاککردنەوە"),Icons.Default.Build,Screen.REPAIR_PARTS)
                                        HorizontalDivider(Modifier.padding(vertical = 8.dp))
                                        menuSection(uiText(language,"اللغة","Language","زمان"))
                                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            SouqLanguages.all.forEach { langOption ->
                                                FilterChip(selected = language == langOption.code, onClick = { onLanguage(langOption.code) }, label = { Text(langOption.label) })
                                            }
                                        }
                                        HorizontalDivider(Modifier.padding(vertical = 8.dp))
                                        NavigationDrawerItem(
                                            label = { Text(uiText(language, "تسجيل الخروج", "Sign out", "چوونەدەرەوە"), color = MaterialTheme.colorScheme.tertiary, fontWeight = FontWeight.Bold) },
                                            selected = false,
                                            icon = { Icon(Icons.AutoMirrored.Filled.Logout, null, tint = MaterialTheme.colorScheme.tertiary) },
                                            onClick = { menuExpanded = false; logoutConfirm = true },
                                            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)
                                        )
                                        Text("GLOBAL SOUQ v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 12.dp, top = 8.dp))
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.width(2.dp))
                    Box {
                        IconButton(onClick = { notificationsOpen = true }) {
                            Icon(Icons.Default.Notifications, contentDescription = uiText(language,"الإشعارات","Notifications","ئاگادارکردنەوەکان"), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(25.dp))
                        }
                        if (unreadNotificationCount > 0) Box(Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = 2.dp)) { SouqBadge(unreadNotificationCount) }
                    }
                    Spacer(Modifier.weight(1f))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text("GLOBAL SOUQ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                            Text(if(SouqLanguages.isRtl(language)) (if(language=="ku") "بازرگانی · پەیوەندی · هاوبەشی" else "تسوّق · تواصل · شارك") else "Shop · Connect · Share", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) { SouqBrandMark(Modifier.fillMaxSize().padding(7.dp)) }
                    }
                }
            }
            if (chatReportDialogOpen) AlertDialog(
                shape = RoundedCornerShape(28.dp),
                onDismissRequest={chatReportDialogOpen=false},
                title={Text(uiText(language, "الإبلاغ عن الرسالة", "Report message", "ڕاپۆرتکردنی پەیام"))},
                text={ Column(Modifier.heightIn(max=420.dp).verticalScroll(rememberScrollState()), verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text(uiText(language, "حدد سبب البلاغ. لن يتم إشعار الطرف الآخر بهوية المُبلّغ.", "Choose a reason. The other side is never told who reported.", "هۆکاری ڕاپۆرت هەڵبژێرە. ناسنامەی ڕاپۆرتکەر بۆ ئەوی تر نانێردرێت."))
                    val reasons=listOf("spam" to uiText(language, "رسائل مزعجة أو إعلانات متكررة", "Spam or repeated ads", "پەیامی بێزارکەر یان ڕیکلامی دووبارە"), "harassment" to uiText(language, "تحرش أو مضايقة أو تنمّر", "Harassment or bullying", "گوزارشت یان ئازاردن"), "fraud" to uiText(language, "احتيال أو طلب أموال مشبوه", "Fraud or suspicious money requests", "فێڵبازی یان داواکردنی پاری گومانلەبوو"), "unsafe_content" to uiText(language, "تهديد أو محتوى غير آمن", "Threats or unsafe content", "ھەڕەشە یان ناوەڕۆکی نەخۆپارێز"), "other" to uiText(language, "سبب آخر", "Other", "هۆکاری تر"))
                    reasons.forEach { (code,label) -> Row(Modifier.fillMaxWidth().clickable { chatReportReason=code },verticalAlignment=Alignment.CenterVertically) { RadioButton(selected=chatReportReason==code,onClick={chatReportReason=code});Text(label) } }
                    OutlinedTextField(value=chatReportDescription,onValueChange={chatReportDescription=it.take(1000)},modifier=Modifier.fillMaxWidth(),label={Text("تفاصيل إضافية (اختياري)")},minLines=2)
                } },
                confirmButton={TextButton(onClick={scope.launch { val conversationId=selectedConversationId; if(conversationId==null){chatReportDialogOpen=false;return@launch}; val result=withContext(Dispatchers.IO){ApiClient.reportChatMessage(context,conversationId,chatReportMessageId,chatReportReason,chatReportDescription)};chatReportDialogOpen=false;apiMessage=if(result.ok) uiText(language, "تم إرسال البلاغ إلى فريق المراجعة.", "Report sent to the review team.", "ڕاپۆرت بۆ تیمی پێداچوونەوە نێردرا.") else uiText(language, "تعذر إرسال البلاغ: ${result.errorText(language)}", "Failed to send report: ${result.errorText(language)}", "ناردنی ڕاپۆرت سەرکەوتوو نەبوو: ${result.errorText(language)}") }}){Text(uiText(language, "إرسال البلاغ", "Send report", "ناردنی ڕاپۆرت"))}},
                dismissButton={TextButton(onClick={chatReportDialogOpen=false}){Text("إلغاء")}}
            )
            if (notificationsOpen) AlertDialog(onDismissRequest = { notificationsOpen = false }, shape = RoundedCornerShape(28.dp), title = {
                Row(verticalAlignment=Alignment.CenterVertically) { Icon(Icons.Default.Notifications,null,tint=MaterialTheme.colorScheme.primary); Spacer(Modifier.width(8.dp)); Column(Modifier.weight(1f)) { Text(uiText(language,"النشاط والإشعارات","Activity & notifications","چالاکی و ئاگادارکردنەوەکان"),fontWeight=FontWeight.Bold); Text(uiText(language,"$unreadNotificationCount غير مقروء","$unreadNotificationCount unread","$unreadNotificationCount نەخوێندراوە"),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }; TextButton(enabled=!notificationsRefreshing,onClick={scope.launch { refreshNotifications(showFailure=true) }}) { if (notificationsRefreshing) CircularProgressIndicator(Modifier.size(16.dp),strokeWidth=2.dp) else Icon(Icons.Default.Refresh,null); Spacer(Modifier.width(4.dp)); Text(uiText(language,"تحديث","Refresh","نوێکردنەوە")) } }
            }, text = {
                Column(Modifier.heightIn(max=460.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(9.dp)) {
                    if (notificationStatus.isNotBlank()) Text(notificationStatus, style=MaterialTheme.typography.bodySmall, color=MaterialTheme.colorScheme.secondary)
                    if (visibleNotifications.isEmpty()) Column(Modifier.fillMaxWidth().padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally) { Icon(Icons.Default.Notifications,null,modifier=Modifier.size(38.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant); Text(uiText(language,"لا توجد إشعارات ظاهرة وفق تفضيلاتك.","No notifications match your preferences","هیچ ئاگادارکردنەوەیەک لەگەڵ هەڵبژاردەکانت ناگونجێت.")) }
                    visibleNotifications.forEach { notification ->
                        val unread=notification.optString("read_at").isBlank() || notification.optString("read_at")=="null"
                        val kind=notification.optString("type")
                        val activityIcon=when(kind) {
                            "new_follower","follow_request","follow_request_accepted" -> Icons.Default.PersonAdd
                            "new_message","direct_message","group_message" -> Icons.Default.Chat
                            else -> Icons.Default.Notifications
                        }
                        Card(Modifier.fillMaxWidth(), colors=CardDefaults.cardColors(containerColor=if(unread) MaterialTheme.colorScheme.primaryContainer.copy(alpha=.42f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha=.48f)), shape=RoundedCornerShape(16.dp)) {
                            Row(Modifier.fillMaxWidth().padding(11.dp),verticalAlignment=Alignment.Top) {
                                Box(Modifier.size(42.dp).background(MaterialTheme.colorScheme.surface,RoundedCornerShape(50.dp)),contentAlignment=Alignment.Center) { Icon(activityIcon,null,tint=MaterialTheme.colorScheme.primary) }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                    Text(notification.optString("title"),fontWeight=FontWeight.Bold)
                                    Text(notification.optString("body"),style=MaterialTheme.typography.bodySmall)
                                    val notificationId = notification.optString("id")
                                    if(unread) TextButton(enabled=notificationId.isNotBlank() && notificationId!="null" && notificationId !in notificationsMarkingIds, contentPadding=PaddingValues(0.dp),onClick={ scope.launch { markNotificationReadSafely(notification) } }) {
                                        if (notificationId in notificationsMarkingIds) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth=2.dp)
                                        else Text(uiText(language,"تحديد كمقروء","Mark as read","وەک خوێندراوە دیاری بکە"))
                                    }
                                }
                                if(unread) Box(Modifier.padding(top=7.dp).size(8.dp).background(MaterialTheme.colorScheme.primary,RoundedCornerShape(50.dp)))
                            }
                        }
                    }
                }
            }, confirmButton = { TextButton(onClick = { notificationsOpen = false }) { Text(uiText(language,"إغلاق","Close","داخستن")) } })
            Spacer(Modifier.height(12.dp))
            val title = when (language) { "en" -> screen.labelEn; "ku" -> screen.labelKu; "ar" -> screen.labelAr; else -> screen.labelEn }
            if (screen != Screen.HOME) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                // Sub-screens already have the back button in the header above; only tabs need this one (AUDIT_REPORT #29).
                if (screen in tabs) Box(Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).background(MaterialTheme.colorScheme.surfaceVariant).clickable { onBack() }, contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = uiText(language, "رجوع", "Back", "گەڕانەوە"), modifier = Modifier.size(22.dp))
                }
                Column { Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold); Spacer(Modifier.height(6.dp)); Box(Modifier.width(40.dp).height(4.dp).background(SouqPalette.Copper, RoundedCornerShape(4.dp))) }
            }
            Spacer(Modifier.height(8.dp))
            val isRtlLayout = LocalLayoutDirection.current == LayoutDirection.Rtl
            androidx.compose.runtime.key(tabResetKey) {
            AnimatedContent(
                targetState = screen,
                transitionSpec = {
                    val forward = (targetState.ordinal >= initialState.ordinal) xor isRtlLayout
                    val enter = slideInHorizontally(initialOffsetX = { width -> if (forward) width / 5 else -width / 5 }, animationSpec = androidx.compose.animation.core.tween(300, easing = androidx.compose.animation.core.FastOutSlowInEasing)) + fadeIn(animationSpec = androidx.compose.animation.core.tween(260)) + scaleIn(initialScale = 0.965f, animationSpec = androidx.compose.animation.core.tween(300, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                    val exit = slideOutHorizontally(targetOffsetX = { width -> if (forward) -width / 7 else width / 7 }, animationSpec = androidx.compose.animation.core.tween(220, easing = androidx.compose.animation.core.FastOutLinearInEasing)) + fadeOut(animationSpec = androidx.compose.animation.core.tween(180)) + scaleOut(targetScale = 0.985f, animationSpec = androidx.compose.animation.core.tween(220))
                    (enter togetherWith exit).using(SizeTransform(clip = false))
                },
                label = "global-souq-screen-transition"
            ) { activeScreen ->
            when (activeScreen) {
                Screen.HOME -> HomeMarketplace(language, isMerchant, onNavigate)
                Screen.FOLLOWING -> FollowingFeedScreen(language)
                Screen.SOCIAL -> SocialHubScreen(language)
                Screen.SOCIAL_STUDIO -> SocialPlatformStudioScreen(language)
                Screen.SEARCH -> SmartSearchExperience(language)
                Screen.COMMERCE_TOOLS -> CommerceToolsScreen(language, onNavigate)
                Screen.STORES -> StoreDirectoryScreen(language, onNavigate)
                Screen.CART -> CartCheckoutScreen(language, onNavigate)
                Screen.PRODUCTS -> SmartSearchExperience(language)
                Screen.CHATS -> {
                    BackHandler(enabled = selectedConversationId != null) { selectedConversationId = null; chatMessages = JSONArray(); chatPresence = JSONArray(); chatTargetUserId = null }
                    SouqSectionHeader(uiText(language, "المحادثات", "Chats", "چات"), uiText(language, "تواصل مباشرة مع التجار والمشترين", "Talk directly with merchants and buyers", "پەیوەندی ڕاستەوخۆ لەگەڵ بازرگان و کڕیواران"))
                    if (apiMessage.isNotBlank()) Text(apiMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                    val unreadChatNotifications = (0 until chatNotifications.length()).mapNotNull { chatNotifications.optJSONObject(it) }.filter { it.optString("type") in setOf("new_message", "direct_message", "group_message") && (it.optString("read_at").isBlank() || it.optString("read_at") == "null") }
                    if (unreadChatNotifications.isNotEmpty()) {
                        Row(
                            Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.primaryContainer)
                                .clickable { unreadChatNotifications.take(3).forEach { n -> scope.launch { markNotificationReadSafely(n) } } }.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(SouqIcons.Chat, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(uiText(language, "لديك ${unreadChatNotifications.size} رسائل جديدة — اضغط لتحديدها كمقروءة", "You have ${unreadChatNotifications.size} new messages — tap to mark as read", "${unreadChatNotifications.size} نامەی نوێت هەیە — بکلیک بکە بۆ دیاریکردن وەک خوێندراوە"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                    if (selectedConversationId != null) {
                        val presenceItems = (0 until chatPresence.length()).mapNotNull { chatPresence.optJSONObject(it) }
                        val onlineCount = presenceItems.count { it.optBoolean("is_online") }
                        val lastSeenRaw = presenceItems.filter { !it.optBoolean("is_online") }.map { it.optString("last_seen_at") }.firstOrNull { it.isNotBlank() && it != "null" }.orEmpty()
                        val activeChat = (0 until chatList.length()).mapNotNull { chatList.optJSONObject(it) }.firstOrNull { it.optString("conversation_id") == selectedConversationId }
                        val chatName = activeChat?.optString("store_name").orEmpty().ifBlank { uiText(language, "محادثة", "Chat", "گفتوگۆ") }
                        var chatMenuOpen by remember { mutableStateOf(false) }
                        val presenceText = when {
                            typingStatus.isNotBlank() -> typingStatus
                            onlineCount > 0 -> uiText(language, "متصل الآن", "Online", "ئێستا ئۆنلاینە")
                            lastSeenRaw.isNotBlank() -> uiText(language, "آخر ظهور ", "Last seen ", "دوایین بینین ") + formatIso(lastSeenRaw, "yyyy-MM-dd HH:mm")
                            else -> ""
                        }
                        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            IconButton(onClick = { selectedConversationId = null; chatMessages = JSONArray(); chatPresence = JSONArray(); chatTargetUserId = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = uiText(language, "رجوع", "Back", "گەڕانەوە")) }
                            Box {
                                SouqAvatarInitial(chatName, 44.dp)
                                if (onlineCount > 0) Box(Modifier.align(Alignment.BottomEnd).size(14.dp).background(MaterialTheme.colorScheme.background, androidx.compose.foundation.shape.CircleShape).padding(2.dp).background(Color(0xFF2E7D32), androidx.compose.foundation.shape.CircleShape))
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(chatName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                                if (presenceText.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    if (onlineCount > 0 && typingStatus.isBlank()) Box(Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(Color(0xFF2E7D32)))
                                    Text(presenceText, style = MaterialTheme.typography.labelSmall, color = if (onlineCount > 0 || typingStatus.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = if (typingStatus.isNotBlank()) FontWeight.Bold else FontWeight.Normal)
                                }
                            }
                            Box {
                                IconButton(onClick = { chatMenuOpen = true }) { Icon(Icons.Default.MoreVert, contentDescription = uiText(language, "المزيد", "More", "زیاتر")) }
                                DropdownMenu(expanded = chatMenuOpen, onDismissRequest = { chatMenuOpen = false }) {
                                    DropdownMenuItem(
                                        text = { Text(if (chatUserBlocked) uiText(language, "إلغاء الحظر", "Unblock", "لابردنی بلۆک") else uiText(language, "حظر الطرف الآخر", "Block the other person", "بلۆککردن")) },
                                        enabled = chatTargetUserId != null,
                                        onClick = {
                                            chatMenuOpen = false
                                            val conversationId = selectedConversationId ?: return@DropdownMenuItem
                                            val target = chatTargetUserId ?: return@DropdownMenuItem
                                            scope.launch {
                                                val result = withContext(Dispatchers.IO) { ApiClient.blockChatUser(context, conversationId, target, !chatUserBlocked) }
                                                if (result.ok) { chatUserBlocked = !chatUserBlocked; apiMessage = if (chatUserBlocked) "تم حظر الطرف الآخر" else "تم إلغاء الحظر" } else apiMessage = "تعذر تغيير حالة الحظر"
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                    if (selectedConversationId == null) {
                        // بحث + تصفية حقيقيان فوق القائمة: الكل / غير المقروءة، مع انتقال متحرك بين القسمين.
                        OutlinedTextField(
                            value = chatSearchQuery,
                            onValueChange = { chatSearchQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            singleLine = true,
                            leadingIcon = { Icon(SouqIcons.Search, null, tint = MaterialTheme.colorScheme.primary) },
                            placeholder = { Text(uiText(language, "ابحث في المحادثات…", "Search chats…", "گەڕان لە گفتوگۆکان…"), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        )
                        Spacer(Modifier.height(8.dp))
                        val allChats = (0 until chatList.length()).mapNotNull { chatList.optJSONObject(it) }
                        val unreadTotal = allChats.count { it.optInt("unread_count", 0) > 0 }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                Triple("all", uiText(language, "الكل", "All", "هەموو"), allChats.size),
                                Triple("unread", uiText(language, "غير المقروءة", "Unread", "نەخوێندراوە"), unreadTotal)
                            ).forEach { (key, label, count) ->
                                val selected = chatListFilter == key
                                Box(
                                    Modifier.clip(RoundedCornerShape(50))
                                        .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                        .clickable { chatListFilter = key }
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text("$label  $count", style = MaterialTheme.typography.labelMedium, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        val shownChats = allChats
                            .filter { item ->
                                val query = chatSearchQuery.trim()
                                (query.isBlank() || item.optString("store_name").contains(query, ignoreCase = true) || item.optString("subject").contains(query, ignoreCase = true)) &&
                                    (chatListFilter == "all" || item.optInt("unread_count", 0) > 0)
                            }
                            .sortedByDescending { it.optInt("unread_count", 0) }
                        AnimatedContent(targetState = chatListFilter to shownChats.isEmpty(), label = "chat-list-filter", transitionSpec = {
                            val enter = fadeIn(animationSpec = tween(220)) + slideInHorizontally(initialOffsetX = { it / 8 }, animationSpec = tween(260))
                            val exit = fadeOut(animationSpec = tween(160))
                            (enter togetherWith exit).using(SizeTransform(clip = false))
                        }) { (_, emptyResult) ->
                            if (emptyResult) {
                                if (chatList.length() == 0) {
                                    // حالة فارغة بمعاينة محادثة حقيقية بدل أيقونة جافة
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
                                        Column(Modifier.fillMaxWidth(0.9f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                                                SouqAvatarInitial(uiText(language, "تاجر", "Seller", "فرۆشیار"), 34.dp)
                                                Box(Modifier.clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 4.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 12.dp, vertical = 8.dp)) {
                                                    Text(uiText(language, "مرحباً، هل المنتج متوفر؟", "Hi, is the product available?", "سڵاو، ئایا بەرهەم بەردەستە؟"), style = MaterialTheme.typography.bodySmall)
                                                }
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom, modifier = Modifier.fillMaxWidth()) {
                                                Spacer(Modifier.weight(1f))
                                                Box(Modifier.clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 16.dp)).background(SouqBrandGradient).padding(horizontal = 12.dp, vertical = 8.dp)) {
                                                    Text(uiText(language, "أهلاً! نعم متوفر، وصل حديثاً", "Hello! Yes, it just arrived", "بەڵێ، بەردەستە و نوێ گەیشتووە"), style = MaterialTheme.typography.bodySmall, color = Color.White)
                                                }
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                                                SouqAvatarInitial(uiText(language, "تاجر", "Seller", "فرۆشیار"), 34.dp)
                                                Box(Modifier.clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 4.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 12.dp, vertical = 8.dp)) {
                                                    Text(uiText(language, "ممتاز، سأطلب الآن", "Great, I will order now", "باشە، ئێستا داوا دەکەم"), style = MaterialTheme.typography.bodySmall)
                                                }
                                            }
                                        }
                                        Text(uiText(language, "محادثات فورية مع التجار", "Instant chats with sellers", "گفتوگۆی خێرا لەگەڵ فرۆشیاران"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                        Text(uiText(language, "اسأل عن المنتج، تفاوض على السعر، واتفق على التوصيل… كل شيء من داخل التطبيق", "Ask about the product, negotiate, and agree on delivery — all inside the app", "پرسیار لە بەرهەم بکە، نرخ قسە بکە، و گەیاندن ڕێکبخە… هەمووی لە ناو ئەپەکە"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            listOf(
                                                uiText(language, "رسائل صوتية", "Voice messages", "نامەی دەنگی"),
                                                uiText(language, "مرفقات", "Attachments", "هاوپێچ"),
                                                uiText(language, "ردود سريعة", "Quick replies", "وەڵامی خێرا")
                                            ).forEach { chip ->
                                                Box(Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)).padding(horizontal = 12.dp, vertical = 6.dp)) {
                                                    Text(chip, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Column(Modifier.fillMaxWidth().padding(vertical = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(SouqIcons.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(34.dp))
                                        Spacer(Modifier.height(8.dp))
                                        Text(uiText(language, "لا محادثات مطابقة", "No matching chats", "هیچ گفتوگۆیەکی گونجاو نییە"), fontWeight = FontWeight.Bold)
                                    }
                                }
                            } else {
                                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(shownChats.size) { index ->
                                        val item = shownChats[index]
                                        val chatTitle = item.optString("store_name").ifBlank { uiText(language, "متجر", "Store", "فرۆشگا") }
                                        val unreadCount = item.optInt("unread_count", 0)
                                        val lastTimeRaw = item.optString("last_message_at").takeIf { it.isNotBlank() && it != "null" } ?: item.optString("created_at")
                                        val lastTime = if (lastTimeRaw.isNotBlank() && lastTimeRaw != "null") formatIso(lastTimeRaw, if (lastTimeRaw.startsWith(java.time.LocalDate.now().toString())) "HH:mm" else "MM/dd") else ""
                                        Card(Modifier.fillMaxWidth().clickable {
                                            selectedConversationId = item.optString("conversation_id").takeIf { it.isNotBlank() }
                                            val me = ApiClient.currentUserId()
                                            chatTargetUserId = if (me == item.optString("buyer_user_id")) item.optString("store_owner_user_id").takeIf { it.isNotBlank() } else item.optString("buyer_user_id").takeIf { it.isNotBlank() }
                                            chatUserBlocked = false
                                        }, shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                Box {
                                                    Box(Modifier.size(52.dp).background(Brush.linearGradient(listOf(SouqPalette.Copper, Color(0xFF6D28D9))), CircleShape), contentAlignment = Alignment.Center) {
                                                        Box(Modifier.fillMaxSize().padding(2.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) {
                                                            SouqAvatarInitial(chatTitle, 48.dp)
                                                        }
                                                    }
                                                    if (unreadCount > 0) Box(Modifier.align(Alignment.TopEnd).size(12.dp).clip(RoundedCornerShape(50)).background(SouqPalette.Copper).border(2.dp, MaterialTheme.colorScheme.surface, RoundedCornerShape(50)))
                                                }
                                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                    Text(chatTitle, fontWeight = FontWeight.Bold, maxLines = 1)
                                                    Text(item.optString("subject", "محادثة جديدة"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                                }
                                                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                                    if (lastTime.isNotBlank()) Text(lastTime, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    if (unreadCount > 0) Box(Modifier.clip(RoundedCornerShape(50)).background(SouqPalette.Copper).padding(horizontal = 9.dp, vertical = 3.dp)) {
                                                        Text("$unreadCount", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        val chatListState = androidx.compose.foundation.lazy.rememberLazyListState()
                        LaunchedEffect(chatMessages.length()) { if (chatMessages.length() > 0) chatListState.animateScrollToItem(chatMessages.length() - 1) }
                        if (chatMessages.length() == 0) SouqEmptyState(SouqIcons.Chat, uiText(language, "ابدأ المحادثة", "Start the conversation", "گفتوگۆکە دەست پێ بکە"), uiText(language, "اكتب رسالتك الأولى أو اختر سؤالاً سريعاً", "Write your first message or pick a quick question", "یەکەم نامەت بنووسە یان پرسیارێکی خێرا هەڵبژێرە"))
                        LazyColumn(Modifier.weight(1f), state = chatListState, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(chatMessages.length()) { index ->
                                val message = chatMessages.optJSONObject(index) ?: JSONObject()
                                val messageId = message.optString("id")
                                val isOwnMessage = message.optString("sender_user_id") == ApiClient.currentUserId()
                                Column(Modifier.fillMaxWidth()) {
                                val dayKey = formatIso(message.optString("created_at"), "yyyy-MM-dd")
                                val previousDayKey = if (index > 0) formatIso(chatMessages.optJSONObject(index - 1)?.optString("created_at").orEmpty(), "yyyy-MM-dd") else ""
                                if (dayKey != previousDayKey) Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                                    Box(Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 12.dp, vertical = 4.dp)) { Text(dayKey, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                }
                                Box(Modifier.fillMaxWidth()) {
                                    Card(Modifier.fillMaxWidth(0.84f).align(if (isOwnMessage) Alignment.CenterEnd else Alignment.CenterStart).combinedClickable(onClick={}, onLongClick={ selectedMessageMenuId=messageId }), shape = if (isOwnMessage) RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp) else RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 4.dp, bottomEnd = 18.dp), colors = CardDefaults.cardColors(containerColor = if (isOwnMessage) SouqPalette.Petrol else MaterialTheme.colorScheme.surfaceVariant)) { Column(Modifier.padding(12.dp)) {
                                        if (message.optString("reply_to_message_id").isNotBlank()) Text("↩ " + uiText(language, "رد على رسالة", "Reply", "وەڵام"), style = MaterialTheme.typography.labelSmall, color = if (isOwnMessage) Color(0xFFA78BFA) else MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                        val messageDeleted = message.optString("deleted_at").let { it.isNotBlank() && it != "null" }
                                        Text(if (messageDeleted) "تم حذف هذه الرسالة" else message.optString("body"), fontStyle = if (messageDeleted) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal, color = if (messageDeleted) (if (isOwnMessage) Color.White.copy(alpha = 0.6f) else MaterialTheme.colorScheme.onSurfaceVariant) else if (isOwnMessage) Color.White else Color.Unspecified)
                                        if (message.optString("attachment_url").isNotBlank()) {
                                            Text("مرفق: ${message.optString("attachment_kind")}", style = MaterialTheme.typography.bodySmall, color = if (isOwnMessage) Color.White.copy(alpha = 0.8f) else Color.Unspecified)
                                            TextButton(onClick = {
                                                val mediaUrl = message.optString("attachment_url")
                                                val mime = message.optString("attachment_mime", "application/octet-stream")
                                                scope.launch {
                                                    val file = withContext(Dispatchers.IO) { ApiClient.downloadChatMedia(context, mediaUrl, mime) }
                                                    if (file != null) {
                                                        val contentUri = FileProvider.getUriForFile(context, "com.globalsouq.app.fileprovider", file)
                                                        val view = Intent(Intent.ACTION_VIEW).setDataAndType(contentUri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                        try { context.startActivity(Intent.createChooser(view, "فتح المرفق")) } catch (_: Exception) { apiMessage = "لا يوجد تطبيق لفتح هذا النوع من الملفات" }
                                                    } else apiMessage = "تعذر تنزيل المرفق"
                                                }
                                            }) { Icon(Icons.Default.AttachFile, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text(uiText(language, "تنزيل وفتح", "Download & open", "داگرتن و کردنەوە")) }
                                        }
                                        val messageRead = message.optString("read_at").isNotBlank() && message.optString("read_at") != "null"
                                        Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(formatIso(message.optString("created_at"), "HH:mm"), style = MaterialTheme.typography.labelSmall, color = if (isOwnMessage) Color.White.copy(alpha = 0.65f) else MaterialTheme.colorScheme.onSurfaceVariant)
                                            if (isOwnMessage) Text(if (messageRead) "✓✓" else "✓", style = MaterialTheme.typography.labelSmall, color = if (messageRead) Color(0xFFA78BFA) else Color.White.copy(alpha = 0.65f))
                                        }
                                    } }
                                    DropdownMenu(expanded=selectedMessageMenuId==messageId,onDismissRequest={selectedMessageMenuId=null}) {
                                        DropdownMenuItem(text={Text("رد على الرسالة")},leadingIcon={Icon(Icons.Default.Reply,null)},onClick={selectedMessageMenuId=null;replyTargetId=messageId})
                                        DropdownMenuItem(text={Text("نسخ النص")},leadingIcon={Icon(Icons.Default.ContentCopy,null)},onClick={selectedMessageMenuId=null;val clipboard=context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager;clipboard.setPrimaryClip(android.content.ClipData.newPlainText("message",message.optString("body")));apiMessage="تم نسخ الرسالة."})
                                        if (isOwnMessage) {
                                            DropdownMenuItem(text={Text("تعديل الرسالة")},leadingIcon={Icon(Icons.Default.Edit,null)},onClick={selectedMessageMenuId=null;editingMessageId=messageId;editingDraft=message.optString("body")})
                                            DropdownMenuItem(text={Text("حذف الرسالة")},leadingIcon={Icon(Icons.Default.Delete,null)},onClick={selectedMessageMenuId=null;scope.launch { val conversationId=selectedConversationId ?: return@launch; val result=withContext(Dispatchers.IO){ApiClient.deleteMessage(context,messageId)};if(result.ok){val refreshed=withContext(Dispatchers.IO){ApiClient.messages(context,conversationId)};if(refreshed.ok)chatMessages=JSONArray(refreshed.body)}else apiMessage="لا يمكن حذف الرسالة: ${result.errorText(language)}" }})
                                        } else {
                                            DropdownMenuItem(text={Text("إبلاغ عن الرسالة")},leadingIcon={Icon(Icons.Default.Flag,null)},onClick={selectedMessageMenuId=null;chatReportMessageId=messageId;chatReportReason="spam";chatReportDescription="";chatReportDialogOpen=true})
                                        }
                                    }
                                }
                                }
                            }
                        }
                        if (messageDraft.isBlank() && chatMessages.length() <= 1) androidx.compose.foundation.lazy.LazyRow(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf(uiText(language, "هل المنتج متوفر؟", "Is it available?", "ئایا بەردەستە؟"), uiText(language, "كم تكلفة الشحن؟", "What is the shipping cost?", "نرخی گەیاندن چەندە؟"), uiText(language, "هل يوجد خصم؟", "Any discount?", "داشکاندن هەیە؟"))) { suggestion ->
                                AssistChip(onClick = { messageDraft = suggestion }, label = { Text(suggestion) })
                            }
                        }
                        if (replyTargetId != null) Row(Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.secondaryContainer).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(uiText(language, "الرد على رسالة", "Replying to a message", "وەڵامدانەوەی نامە"), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
                            IconButton(onClick = { replyTargetId = null }) { Icon(Icons.Default.Close, contentDescription = uiText(language, "إلغاء الرد", "Cancel reply", "هەڵوەشاندنەوە")) }
                        }
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(30.dp)).background(MaterialTheme.colorScheme.surface).padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(onClick = { attachmentPicker.launch("*/*") }) { Icon(Icons.Default.AttachFile, contentDescription = uiText(language, "إرفاق", "Attach", "هاوپێچ")) }
                            OutlinedTextField(value = messageDraft, onValueChange = { messageDraft = it; chatWebSocket?.send(JSONObject().put("type", "typing").put("typing", true).toString()) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(24.dp), maxLines = 4,
                                placeholder = { Text(if (isRecordingVoice) uiText(language, "جارٍ التسجيل…", "Recording…", "تۆمار دەکرێت…") else uiText(language, "اكتب رسالة", "Write a message", "نامەیەک بنووسە")) })
                            IconButton(onClick = { if (isRecordingVoice) stopAndSendVoice() else startVoiceRecording() }) {
                                Icon(if (isRecordingVoice) Icons.Default.Stop else Icons.Default.Mic, contentDescription = uiText(language, "رسالة صوتية", "Voice message", "نامەی دەنگی"), tint = if (isRecordingVoice) MaterialTheme.colorScheme.tertiary else LocalContentColor.current)
                            }
                            Box(
                                Modifier.size(46.dp).clip(androidx.compose.foundation.shape.CircleShape).background(if (messageDraft.isNotBlank()) SouqPalette.Copper else MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable(enabled = messageDraft.isNotBlank()) {
                                        val conversationId = selectedConversationId ?: return@clickable
                                        val text = messageDraft
                                        scope.launch { val sent = withContext(Dispatchers.IO) { ApiClient.sendMessage(context, conversationId, text, replyToMessageId = replyTargetId) }; if (sent.ok) { chatWebSocket?.send(JSONObject().put("type", "typing").put("typing", false).toString()); messageDraft = ""; replyTargetId = null; val refreshed = withContext(Dispatchers.IO) { ApiClient.messages(context, conversationId) }; if (refreshed.ok) chatMessages = JSONArray(refreshed.body) } else apiMessage = "فشل إرسال الرسالة: ${sent.errorText(language)}" }
                                    },
                                contentAlignment = Alignment.Center
                            ) { Icon(Icons.Default.Send, contentDescription = uiText(language, "إرسال", "Send", "ناردن"), tint = if (messageDraft.isNotBlank()) Color.White else MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                }
                Screen.ORDERS -> OrdersScreen(language, onNavigate)
                Screen.PROFILE -> ProfileScreen(language, isMerchant, onNavigate)
                Screen.MERCHANT_STUDIO -> MerchantStudioScreen(language)
                Screen.REPAIR_PARTS -> SmartSearchExperience(language, if(language=="ku") "پارچەکانی چاککردن" else if(language=="ar") "قطع صيانة الموبايل" else "mobile repair parts")
                Screen.ADVANCED_SERVICES -> MarketplaceServicesScreen(language)
                Screen.NOTIFICATIONS -> SouqEmptyState(Icons.Default.Notifications, uiText(language, "الإشعارات", "Notifications", "ئاگادارکردنەوەکان"), uiText(language, "افتح أيقونة الجرس بالأعلى لعرض نشاطك", "Tap the bell at the top to see your activity", "کرتە لە زەنگەکە بکە لە سەرەوە"))
                Screen.SETTINGS -> SettingsScreen(language, isMerchant, onLanguage = onLanguage, darkMode = darkMode, onDarkModeChange = onDarkModeChange)
                else -> SouqEmptyState(Icons.Default.AutoAwesome, uiText(language, "قريباً", "Coming soon", "بەم زووانە"), uiText(language, "هذه الميزة قيد التطوير", "This feature is being built", "ئەم تایبەتمەندییە لە ژێر دروستکردندایە"))
            }
            }
            }
        }
        if (editingMessageId != null) {
            AlertDialog(
                shape = RoundedCornerShape(28.dp),
                onDismissRequest = { editingMessageId = null },
                title = { Text("تعديل الرسالة") },
                text = { OutlinedTextField(value = editingDraft, onValueChange = { editingDraft = it }, label = { Text("نص الرسالة") }) },
                confirmButton = { TextButton(onClick = {
                    val id = editingMessageId ?: return@TextButton
                    scope.launch {
                        val conversationId = selectedConversationId ?: return@launch
                        val result = withContext(Dispatchers.IO) { ApiClient.editMessage(context, id, editingDraft) }
                        if (result.ok) { val refreshed = withContext(Dispatchers.IO) { ApiClient.messages(context, conversationId) }; if (refreshed.ok) chatMessages = JSONArray(refreshed.body); editingMessageId = null }
                        else apiMessage = "لا يمكن تعديل الرسالة: ${result.errorText(language)}"
                    }
                }) { Text("حفظ") } },
                dismissButton = { TextButton(onClick = { editingMessageId = null }) { Text("إلغاء") } }
            )
        }
    }
}

@Composable
internal fun souqIconFor(screen: Screen): androidx.compose.ui.graphics.vector.ImageVector = when (screen) {
    Screen.HOME -> SouqIcons.Home
    Screen.STORES -> SouqIcons.Store
    Screen.CHATS -> SouqIcons.Chat
    Screen.PROFILE -> SouqIcons.Profile
    Screen.SEARCH -> SouqIcons.Search
    Screen.CART -> SouqIcons.Bag
    else -> iconFor(screen)
}

internal fun iconFor(screen: Screen) = when (screen) {
    Screen.HOME -> Icons.Default.Home
    Screen.FOLLOWING -> Icons.Default.People
    Screen.SEARCH -> Icons.Default.Search
    Screen.STORES -> Icons.Default.Store
    Screen.ORDERS -> Icons.Default.ReceiptLong
    Screen.PROFILE -> Icons.Default.Person
    Screen.COMMERCE_TOOLS -> Icons.Default.Explore
    Screen.ADVANCED_SERVICES -> Icons.Default.Build
    Screen.CHATS -> Icons.Default.Chat
    else -> Icons.Default.Menu
}

/** Observable "set" of ids (Compose has no mutableStateSetOf). */
internal class StateStringSet {
    private val map = mutableStateMapOf<String, Boolean>()
    fun add(id: String): Boolean { if (map.containsKey(id)) return false; map[id] = true; return true }
    fun remove(id: String) { map.remove(id) }
    operator fun contains(id: String): Boolean = map.containsKey(id)
}
