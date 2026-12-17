package com.globalsouq.app

import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

@Composable
internal fun CartCheckoutScreen(language: String, onNavigate: (Screen) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cart by remember { mutableStateOf(JSONObject()) }
    var countries by remember { mutableStateOf(JSONArray()) }
    var countryId by remember { mutableStateOf("") }
    var countryName by remember { mutableStateOf("اختر الدولة") }
    var recipient by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var addressLine by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var couponCode by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    // Explicit outcome state instead of status.startsWith("تم") (AUDIT_REPORT #15).
    var successStatus by remember { mutableStateOf("") }
    var orderCreatedStatus by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var countryExpanded by remember { mutableStateOf(false) }
    // One key per payment attempt: a retry after a lost reply reuses it so the server
    // returns the same order instead of creating a second one. New key only after success.
    var checkoutKey by rememberSaveable { mutableStateOf(java.util.UUID.randomUUID().toString()) }
    fun reloadCart() { scope.launch { val r = withContext(Dispatchers.IO) { ApiClient.cartView(context) }; if (r.ok) try { cart = JSONObject(r.body) } catch (_: Exception) { status = uiText(language, "بيانات السلة غير صالحة", "The cart data is not valid", "زانیاری سەبەتە نادروستە")} else status = uiText(language, "تعذر تحميل السلة: ", "Could not load the cart: ", "نەتوانرا سەبەتە باربکرێت: ") + r.errorText(language) } }
    // The server only offers "add" and "clear", so editing a line = clear the cart and re-add the wanted lines
    // (rewriteCartLines restores the original lines on failure; TODO(server) for a single-line endpoint is there).
    fun rewriteCart(changedProductId: String, newQuantity: Int) {
        if (busy) return
        scope.launch {
            busy = true
            // Confirm the cart's current lines from the server before clearing anything; they are what a failure restores.
            val fresh = withContext(Dispatchers.IO) { ApiClient.cartView(context) }
            val serverCart = if (fresh.ok) try { JSONObject(fresh.body) } catch (_: Exception) { null } else null
            if (serverCart == null) {
                status = uiText(language, "تعذر تعديل السلة الآن؛ لم يتغير شيء. حاول مجدداً.", "Could not update the cart right now; nothing was changed. Please try again.", "ئێستا نەتوانرا سەبەتە نوێ بکرێتەوە؛ هیچ نەگۆڕا. دووبارە هەوڵ بدەرەوە.")
                busy = false
                return@launch
            }
            val current = serverCart.optJSONArray("items") ?: JSONArray()
            val cartCurrency = serverCart.optString("currency_code", "EUR")
            val original = (0 until current.length()).mapNotNull { k ->
                val line = current.optJSONObject(k) ?: return@mapNotNull null
                line.optString("product_id") to line.optInt("quantity")
            }.filter { (productId, qty) -> productId.isNotBlank() && qty > 0 }
            val desired = original.mapNotNull { (productId, qty) ->
                val wanted = if (productId == changedProductId) newQuantity else qty
                if (wanted <= 0) null else productId to wanted
            }
            val outcome = withContext(Dispatchers.IO) {
                rewriteCartLines(original, desired,
                    clear = { ApiClient.clearCart(context).ok },
                    add = { productId, qty -> ApiClient.addToCart(context, productId, cartCurrency, qty).ok })
            }
            status = when (outcome) {
                CartRewriteOutcome.UPDATED -> ""
                CartRewriteOutcome.RESTORED -> uiText(language, "تعذر تعديل السلة؛ أعدناها كما كانت.", "Could not update the cart; it was put back as it was.", "نەتوانرا سەبەتە نوێ بکرێتەوە؛ وەک خۆی گەڕێندرایەوە.")
                CartRewriteOutcome.FAILED -> uiText(language, "تعذر تعديل السلة وقد تكون ناقصة؛ راجع محتوياتها.", "Could not update the cart and it may be missing items; please review it.", "نەتوانرا سەبەتە نوێ بکرێتەوە و لەوانەیە ناتەواو بێت؛ پێداچوونەوەی بکە.")
            }
            busy = false
            reloadCart()
        }
    }
    LaunchedEffect(Unit) {
        reloadCart()
        addressLine = withContext(Dispatchers.IO) { ApiClient.savedCheckoutAddress(context) }
        val p = withContext(Dispatchers.IO) { ApiClient.profile(context) }
        if (p.ok) try { val profile = JSONObject(p.body); recipient = profile.optString("display_name").takeIf { it.isNotBlank() && it != "null" } ?: profile.optString("username"); phone = profile.optString("phone_e164").takeIf { it != "null" } ?: ""; countryId = profile.optString("country_id").takeIf { it != "null" } ?: "" } catch (_: Exception) { }
        val c = withContext(Dispatchers.IO) { ApiClient.countries(context) }
        if (c.ok) try { countries = JSONObject(c.body).optJSONArray("data") ?: JSONArray(); if (countryId.isBlank() && countries.length() > 0) countryId = countries.optJSONObject(0)?.optString("id") ?: ""; val selected = (0 until countries.length()).mapNotNull { countries.optJSONObject(it) }.firstOrNull { it.optString("id") == countryId }; if (selected != null) { val names = selected.optJSONObject("names") ?: JSONObject(); countryName = names.optString(language).takeIf { it.isNotBlank() } ?: names.optString("en") } } catch (_: Exception) { }
    }
    val items = cart.optJSONArray("items") ?: JSONArray()
    val currency = cart.optString("currency_code", "EUR")
    val subtotal = (0 until items.length()).sumOf { items.optJSONObject(it)?.optLong("line_total_minor") ?: 0L }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (items.length() == 0) {
            SouqEmptyState(SouqIcons.Bag, uiText(language, "السلة فارغة", "Your cart is empty", "سەبەتەکەت بەتاڵە"), uiText(language, "افتح المتاجر وأضف المنتجات التي تريدها", "Browse stores and add what you like", "فرۆشگاکان بکەرەوە و بەرهەمی دڵخواز زیاد بکە"))
            Button(onClick = { onNavigate(Screen.STORES) }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text(uiText(language, "تصفّح المتاجر", "Browse stores", "گەڕان بە فرۆشگاکان")) }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SouqAvatarInitial(cart.optString("store_name"), 40.dp)
                Column(Modifier.weight(1f)) {
                    Text(cart.optString("store_name"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(uiText(language, "${items.length()} منتجات في السلة", "${items.length()} items in your cart", "${items.length()} بەرهەم لە سەبەتەکەت"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            (0 until items.length()).forEach { idx ->
                val item = items.optJSONObject(idx) ?: JSONObject()
                val lineQty = item.optInt("quantity")
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(2.dp)) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(item.optString("title"), fontWeight = FontWeight.SemiBold, maxLines = 2)
                            Text("${formatMinor(item.optLong("price_minor"))} ${item.optString("currency_code")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { rewriteCart(item.optString("product_id"), lineQty - 1) }, enabled = !busy && lineQty > 1, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.Remove, uiText(language, "إنقاص", "Decrease", "کەمکردنەوە"), Modifier.size(18.dp)) }
                                Text("$lineQty", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.widthIn(min = 24.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                IconButton(onClick = { rewriteCart(item.optString("product_id"), minOf(lineQty + 1, 1000)) }, enabled = !busy && lineQty < 1000, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.Add, uiText(language, "زيادة", "Increase", "زیادکردن"), Modifier.size(18.dp)) }
                            }
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${formatMinor(item.optLong("line_total_minor"))} $currency", fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                            IconButton(onClick = { rewriteCart(item.optString("product_id"), 0) }, enabled = !busy, modifier = Modifier.size(34.dp)) { Icon(Icons.Default.DeleteOutline, uiText(language, "حذف المنتج", "Remove item", "سڕینەوەی بەرهەم"), tint = MaterialTheme.colorScheme.tertiary) }
                        }
                    }
                }
            }
        }
        if (items.length() > 0) {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(uiText(language, "المجموع قبل الخصم", "Subtotal before discount", "کۆی پێش داشکاندن"))
                        Text("${formatMinor(subtotal)} $currency", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                    }
                    Text(uiText(language, "السلة تقبل منتجات متجر واحد في كل طلب حالياً.", "One store per order for now.", "لە هەر داواکارییەکدا تەنها بەرهەمی یەک فرۆشگا."), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            TextButton(enabled = !busy, onClick = { scope.launch { busy = true; val r = withContext(Dispatchers.IO) { ApiClient.clearCart(context) }; busy = false; status = if (r.ok) uiText(language, "تم إفراغ السلة", "Cart cleared", "سەبەتە بەتاڵکرا") else uiText(language, "تعذر إفراغ السلة", "Could not clear the cart", "نەتوانرا سەبەتە بەتاڵ بکرێت"); if (r.ok) successStatus = status; if (r.ok) reloadCart() } }) { Text(uiText(language, "إفراغ السلة", "Clear cart", "بەتاڵکردنی سەبەتە")) }
            HorizontalDivider()
            SouqSectionHeader(uiText(language, "بيانات التوصيل", "Delivery details", "زانیاری گەیاندن"), uiText(language, "أين نرسل طلبك؟", "Where should we send your order?", "بۆ کوێ داواکارییەکەت بنێرین؟"))
            OutlinedTextField(recipient, { recipient = it }, Modifier.fillMaxWidth(), label = { Text(uiText(language, "اسم المستلم", "Recipient name", "ناوی وەرگر")) }, leadingIcon = { Icon(SouqIcons.Profile, null) }, singleLine = true, shape = RoundedCornerShape(16.dp))
            OutlinedTextField(phone, { phone = it }, Modifier.fillMaxWidth(), label = { Text(uiText(language, "رقم الهاتف الدولي +34...", "International phone +34...", "ژمارەی نێودەوڵەتی +34...")) }, singleLine = true, shape = RoundedCornerShape(16.dp),
                isError = phone.isNotBlank() && !phone.matches(Regex("^\\+[1-9][0-9]{6,14}$")),
                supportingText = if (phone.isNotBlank() && !phone.matches(Regex("^\\+[1-9][0-9]{6,14}$"))) ({ Text(uiText(language, "الصيغة الصحيحة: +34600000000", "Correct format: +34600000000", "شێوازی دروست: +34600000000")) }) else null)
            Box {
                OutlinedButton(onClick = { countryExpanded = true }, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(16.dp)) { Text(countryName) }
                DropdownMenu(countryExpanded, onDismissRequest = { countryExpanded = false }) {
                    (0 until countries.length()).forEach { idx -> val country = countries.optJSONObject(idx) ?: JSONObject(); val names = country.optJSONObject("names") ?: JSONObject(); val label = names.optString(language).takeIf { it.isNotBlank() } ?: names.optString("en"); DropdownMenuItem(text = { Text(label) }, onClick = { countryId = country.optString("id"); countryName = label; countryExpanded = false }) }
                }
            }
            OutlinedTextField(addressLine, { addressLine = it }, Modifier.fillMaxWidth(), label = { Text(uiText(language, "العنوان بالتفصيل", "Full address", "ناونیشانی تەواو")) }, minLines = 2, shape = RoundedCornerShape(16.dp))
            OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text(uiText(language, "ملاحظة للمتجر (اختياري)", "Note to the store (optional)", "تێبینی بۆ فرۆشگا (ئارەزوومەندانە)")) }, shape = RoundedCornerShape(16.dp))
            SouqSectionHeader(uiText(language, "كوبون الخصم", "Discount coupon", "کوپۆنی داشکاندن"), uiText(language, "يُطبّق عند تأكيد الطلب", "Applied when you confirm the order", "کاتی دووپاتکردنەوەی داواکاری جێبەجێ دەکرێت"))
            OutlinedTextField(couponCode, { couponCode = it.uppercase().filter { c -> c in 'A'..'Z' || c in '0'..'9' || c == '_' || c == '-' }.take(40) }, Modifier.fillMaxWidth(), label = { Text(uiText(language, "أدخل رمز الكوبون", "Enter coupon code", "کۆدی کوپۆن بنووسە")) }, singleLine = true, shape = RoundedCornerShape(16.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.secondaryContainer).padding(12.dp)) { Text(uiText(language, "الشحن غير مفعّل حالياً؛ الطلب سيُنشأ بانتظار تهيئة مزود الدفع والشحن.", "Shipping is not active yet; the order will be created and wait for payment and shipping setup.", "گەیاندن هێشتا چالاک نییە؛ داواکاری دروست دەکرێت و چاوەڕێی ڕێکخستنی پارەدان و گەیاندن دەکات."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer) }
            val missingFields = buildList {
                if (recipient.isBlank()) add(uiText(language, "اسم المستلم", "recipient", "ناوی وەرگر"))
                if (!phone.matches(Regex("^\\+[1-9][0-9]{6,14}$"))) add(uiText(language, "رقم الهاتف", "phone", "ژمارەی تەلەفۆن"))
                if (countryId.isBlank()) add(uiText(language, "الدولة", "country", "وڵات"))
                if (addressLine.isBlank()) add(uiText(language, "العنوان", "address", "ناونیشان"))
            }
            if (missingFields.isNotEmpty()) Text(uiText(language, "أكمل: ", "Complete: ", "تەواوی بکە: ") + missingFields.joinToString("، "), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
            Button(enabled = !busy && recipient.isNotBlank() && phone.matches(Regex("^\\+[1-9][0-9]{6,14}$")) && countryId.isNotBlank() && addressLine.isNotBlank(), onClick = {
                scope.launch {
                    busy = true
                    val address = JSONObject().put("recipient_name", recipient.trim()).put("phone_e164", phone.trim()).put("country_id", countryId).put("address_line1", addressLine.trim())
                    val result = withContext(Dispatchers.IO) { ApiClient.checkout(context, address, note, couponCode, idempotencyKey = checkoutKey) }
                    busy = false
                    if (result.ok) checkoutKey = java.util.UUID.randomUUID().toString()
                    if (result.ok) { val orderId = try { JSONObject(result.body).optString("id") } catch (_: Exception) { "" }; val savedAddress = addressLine.trim(); scope.launch(Dispatchers.IO) { ApiClient.saveCheckoutAddress(context, savedAddress) }; status = uiText(language, "تم إنشاء الطلب $orderId. حالته بانتظار الدفع، والدفع الإلكتروني لم يُفعّل بعد.", "Order $orderId created. It is awaiting payment; online payment is not active yet.", "داواکاری $orderId دروستکرا. چاوەڕێی پارەدانە؛ پارەدانی ئۆنلاین هێشتا چالاک نییە.").also { successStatus = it; orderCreatedStatus = it }; couponCode = ""; reloadCart() }
                    else { status = uiText(language, "لم يكتمل الطلب: ", "The order was not completed: ", "داواکارییەکە تەواو نەبوو: ") + result.errorText(language) }
                }
            }, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(18.dp)) { if (busy) { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary); Spacer(Modifier.width(10.dp)) }; Text(if (busy) "…" else uiText(language, "تأكيد الطلب", "Confirm order", "دووپاتکردنەوەی داواکاری") + " • ${formatMinor(subtotal)} $currency", fontWeight = FontWeight.Bold) }
        }
        if (status.isNotBlank()) Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (status == successStatus) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer).padding(12.dp)) {
            Text(status, style = MaterialTheme.typography.bodySmall, color = if (status == successStatus) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onTertiaryContainer)
        }
        if (status.isNotBlank() && status == orderCreatedStatus) Button(onClick = { onNavigate(Screen.ORDERS) }, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp)) { Text(uiText(language, "عرض طلباتي", "View my orders", "بینینی داواکارییەکانم"), fontWeight = FontWeight.Bold) }
    }
}
