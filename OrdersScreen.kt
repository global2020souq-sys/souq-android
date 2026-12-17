package com.globalsouq.app

import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal fun orderGroup(status: String): String = when (status) {
    "delivered", "completed" -> "done"
    "cancelled", "canceled", "refunded", "failed", "rejected" -> "cancelled"
    else -> "active"
}

internal fun orderStepIndex(status: String): Int = when (status) {
    "pending", "pending_payment", "created", "placed" -> 0
    "confirmed", "paid", "processing", "packed" -> 1
    "shipped", "in_transit", "out_for_delivery" -> 2
    "delivered", "completed" -> 3
    else -> -1
}

@Composable
internal fun OrderTimeline(status: String, language: String) {
    val step = orderStepIndex(status)
    if (step < 0) return
    val labels = listOf(
        uiText(language, "تم الطلب", "Placed", "داواکرا"),
        uiText(language, "قيد التجهيز", "Processing", "ئامادەدەکرێت"),
        uiText(language, "تم الشحن", "Shipped", "نێردرا"),
        uiText(language, "تم التسليم", "Delivered", "گەیشت")
    )
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        labels.forEachIndexed { index, label ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).height(3.dp).background(if (index == 0) Color.Transparent else if (index <= step) cs.primary else cs.surfaceVariant))
                    Box(Modifier.size(22.dp).background(if (index <= step) cs.primary else cs.surfaceVariant, androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
                        if (index <= step) Icon(Icons.Default.Check, null, tint = cs.onPrimary, modifier = Modifier.size(14.dp))
                    }
                    Box(Modifier.weight(1f).height(3.dp).background(if (index == labels.lastIndex) Color.Transparent else if (index < step) cs.primary else cs.surfaceVariant))
                }
                Text(label, style = MaterialTheme.typography.labelSmall, color = if (index <= step) cs.primary else cs.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun orderStatusStyle(status: String, language: String): Pair<String, Color> = when (status) {
    "pending", "pending_payment", "created", "placed" -> uiText(language, "بانتظار التأكيد", "Pending", "چاوەڕێی پشتڕاستکردنەوە") to MaterialTheme.colorScheme.secondary
    "confirmed", "paid", "processing", "packed" -> uiText(language, "قيد التجهيز", "Processing", "ئامادەدەکرێت") to MaterialTheme.colorScheme.primary
    "shipped", "in_transit", "out_for_delivery" -> uiText(language, "تم الشحن", "Shipped", "نێردرا") to MaterialTheme.colorScheme.primary
    "delivered", "completed" -> uiText(language, "تم التسليم", "Delivered", "گەیشت") to Color(0xFF2E7D32)
    "cancelled", "canceled", "refunded", "failed", "rejected" -> uiText(language, "ملغي", "Cancelled", "هەڵوەشێنرایەوە") to MaterialTheme.colorScheme.tertiary
    else -> status.ifBlank { "—" } to MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
internal fun OrdersScreen(language: String, onNavigate: (Screen) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var orders by remember { mutableStateOf(JSONArray()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("all") }
    var reviewOrder by remember { mutableStateOf<JSONObject?>(null) }
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    suspend fun load() {
        loading = true
        error = ""
        try {
            val result = withContext(Dispatchers.IO) { ApiClient.ordersView(context) }
            if (result.ok) orders = try { JSONArray(result.body) } catch (_: Exception) { JSONArray() }
            else error = authApiErrorMessage(result.status, result.body, language)
        } catch (_: Exception) {
            error = uiText(language, "تحقق من الاتصال بالخادم ثم أعد المحاولة", "Check the server connection and try again", "پەیوەندی بە سێرڤەرەوە بپشکنە و دووبارە هەوڵبدەوە")
        }
        loading = false
    }
    LaunchedEffect(Unit) { load() }
    when {
        loading && orders.length() == 0 -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        error.isNotBlank() -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            SouqEmptyState(Icons.Default.ReceiptLong, uiText(language, "تعذر تحميل الطلبات", "Could not load orders", "نەتوانرا داواکارییەکان باربکرێن"), error)
            Button(onClick = { scope.launch { load() } }) { Text(uiText(language, "إعادة المحاولة", "Retry", "دووبارە هەوڵبدەوە")) }
        }
        orders.length() == 0 -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            SouqEmptyState(Icons.Default.ReceiptLong, uiText(language, "لا توجد طلبات بعد", "No orders yet", "هێشتا داواکاری نییە"), uiText(language, "طلباتك وحالة الشحن ستظهر هنا", "Your orders and shipping status will appear here", "داواکارییەکانت و دۆخی گەیاندن لێرە دەردەکەون"))
            Button(onClick = { onNavigate(Screen.STORES) }) { Text(uiText(language, "تصفّح المتاجر", "Browse stores", "گەڕان بە فرۆشگاکان")) }
        }
        else -> {
        val shown = (0 until orders.length()).map { orders.optJSONObject(it) ?: JSONObject() }.filter { filter == "all" || orderGroup(it.optString("status")) == filter }
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
            item {
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("all" to uiText(language, "الكل", "All", "هەموو"), "active" to uiText(language, "قيد التنفيذ", "In progress", "لە جێبەجێکردندا"), "done" to uiText(language, "مكتملة", "Completed", "تەواوبوو"), "cancelled" to uiText(language, "ملغية", "Cancelled", "هەڵوەشاوە"))) { (key, label) ->
                        FilterChip(selected = filter == key, onClick = { filter = key }, label = { Text(label) })
                    }
                    item { AssistChip(onClick = { scope.launch { load() } }, label = { Text(uiText(language, "تحديث", "Refresh", "نوێکردنەوە")) }, leadingIcon = { Icon(Icons.Default.Refresh, null, Modifier.size(16.dp)) }) }
                }
            }
            if (shown.isEmpty()) item { SouqEmptyState(Icons.Default.ReceiptLong, uiText(language, "لا طلبات ضمن هذا التصنيف", "No orders in this filter", "هیچ داواکارییەک لەم پۆلەدا نییە"), "") }
            items(shown.size) { idx ->
                val order = shown[idx]
                val (statusLabel, statusColor) = orderStatusStyle(order.optString("status"), language)
                val total = runCatching { java.math.BigDecimal.valueOf(order.optLong("total_minor")).movePointLeft(2).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString() }.getOrDefault("—")
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(2.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                val orderLabel = order.optString("order_number").ifBlank { order.optString("order_id").take(8) }
                                Text("#" + orderLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { clipboard.setText(androidx.compose.ui.text.AnnotatedString(orderLabel)); android.widget.Toast.makeText(context, uiText(language, "تم نسخ رقم الطلب", "Order number copied", "ژمارەی داواکاری کۆپی کرا"), android.widget.Toast.LENGTH_SHORT).show() })
                                Text(formatIso(order.optString("created_at"), "yyyy-MM-dd HH:mm"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Box(Modifier.clip(RoundedCornerShape(50)).background(statusColor.copy(alpha = 0.15f)).padding(horizontal = 12.dp, vertical = 5.dp)) {
                                Text(statusLabel, color = statusColor, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                        OrderTimeline(order.optString("status"), language)
                        val lines = order.optJSONArray("items") ?: JSONArray()
                        (0 until minOf(lines.length(), 4)).forEach { k ->
                            val line = lines.optJSONObject(k) ?: JSONObject()
                            Text("${line.optInt("quantity")} × ${line.optString("title")}", style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                        }
                        if (lines.length() > 4) Text("+${lines.length() - 4}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        HorizontalDivider()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(uiText(language, "الإجمالي", "Total", "کۆی گشتی"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("$total ${order.optString("currency_code")}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                        }
                        if (orderGroup(order.optString("status")) == "done") OutlinedButton(onClick = { reviewOrder = order }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                            Icon(Icons.Default.Star, null, Modifier.size(18.dp), tint = SouqPalette.Copper)
                            Spacer(Modifier.width(8.dp))
                            Text(uiText(language, "قيّم المتجر", "Rate the store", "هەڵسەنگاندنی فرۆشگا"))
                        }
                    }
                }
            }
        }
        }
    }
    val reviewTarget = reviewOrder
    if (reviewTarget != null) {
        var ratings by remember(reviewTarget) { mutableStateOf(listOf(5, 5, 5, 5, 5)) }
        var comment by remember(reviewTarget) { mutableStateOf("") }
        var sending by remember(reviewTarget) { mutableStateOf(false) }
        var reviewMessage by remember(reviewTarget) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!sending) reviewOrder = null },
            shape = RoundedCornerShape(28.dp),
            title = { Text(uiText(language, "قيّم تجربتك", "Rate your experience", "ئەزموونەکەت هەڵبسەنگێنە")) },
            text = {
                Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val criteria = listOf(
                        uiText(language, "جودة المنتج", "Product quality", "کوالیتی بەرهەم"),
                        uiText(language, "مطابقة الوصف", "Matches description", "هاوتایی وەسف"),
                        uiText(language, "سرعة التوصيل", "Delivery speed", "خێرایی گەیاندن"),
                        uiText(language, "التواصل", "Communication", "پەیوەندی"),
                        uiText(language, "خدمة ما بعد البيع", "After-sales service", "خزمەتگوزاری دوای فرۆشتن")
                    )
                    criteria.forEachIndexed { i, label ->
                        Column {
                            Text(label, style = MaterialTheme.typography.labelLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                (1..5).forEach { star ->
                                    Icon(Icons.Default.Star, contentDescription = "$star", tint = if (star <= ratings[i]) SouqPalette.Copper else MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.size(36.dp).clickable { ratings = ratings.toMutableList().also { it[i] = star } })
                                }
                            }
                        }
                    }
                    OutlinedTextField(comment, { comment = it.take(500) }, modifier = Modifier.fillMaxWidth(), minLines = 2, shape = RoundedCornerShape(16.dp), label = { Text(uiText(language, "تعليقك (اختياري)", "Your comment (optional)", "تێبینیەکەت (ئارەزوومەندانە)")) })
                    if (reviewMessage.isNotBlank()) Text(reviewMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
                }
            },
            confirmButton = {
                TextButton(enabled = !sending, onClick = {
                    scope.launch {
                        sending = true
                        val r = withContext(Dispatchers.IO) { ApiClient.submitStoreReview(context, reviewTarget.optString("order_id"), ratings[0], ratings[1], ratings[2], ratings[3], ratings[4], comment.trim()) }
                        sending = false
                        if (r.ok) {
                            reviewOrder = null
                            android.widget.Toast.makeText(context, uiText(language, "شكراً لتقييمك", "Thanks for your review", "سوپاس بۆ هەڵسەنگاندنەکەت"), android.widget.Toast.LENGTH_SHORT).show()
                        } else reviewMessage = authApiErrorMessage(r.status, r.body, language)
                    }
                }) { Text(if (sending) "…" else uiText(language, "إرسال", "Submit", "ناردن"), fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(enabled = !sending, onClick = { reviewOrder = null }) { Text(uiText(language, "إلغاء", "Cancel", "هەڵوەشاندنەوە")) } }
        )
    }
}
