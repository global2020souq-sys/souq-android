package com.globalsouq.app

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONObject
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.ByteArrayOutputStream
import java.io.InputStream
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.IOException
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import kotlinx.coroutines.flow.MutableSharedFlow

/** Minimal same-origin API client. The session cookie is kept in memory and persisted in EncryptedSharedPreferences (gsq_session). */
object ApiClient {
    data class ApiResult(val ok: Boolean, val status: Int, val body: String) { val code: Int get() = status }

    /** HTTP 2xx is not enough for BoolResponse endpoints: the database may return success=false. */
    private fun requireBooleanSuccess(result: ApiResult): ApiResult {
        if (!result.ok) return result
        return try {
            val response = JSONObject(result.body)
            if (response.has("success") && response.optBoolean("success")) result
            else ApiResult(false, if (response.has("success")) 409 else 502,
                if (response.has("success")) "The server did not apply the requested change." else "Invalid boolean response from server.")
        } catch (_: Exception) { ApiResult(false, 502, "Invalid boolean response from server.") }
    }
    /** Validate endpoints that return an IdResponse instead of a Boolean result. */
    private fun requireIdResponse(result: ApiResult): ApiResult {
        if (!result.ok) return result
        return try {
            val id = JSONObject(result.body).optString("id")
            java.util.UUID.fromString(id)
            result
        } catch (_: Exception) { ApiResult(false, 502, "Invalid identifier response from server.") }
    }

    /** Inventory movement responses must carry the ledger identity and resulting balance. */
    private fun requireInventoryMovementResponse(result: ApiResult): ApiResult {
        if (!result.ok) return result
        return try {
            val response = JSONObject(result.body)
            java.util.UUID.fromString(response.getString("movement_id"))
            if (!response.has("quantity_on_hand") || !response.has("quantity_reserved") || !response.has("was_applied"))
                throw IllegalArgumentException("Incomplete inventory response")
            response.getLong("quantity_on_hand")
            response.getLong("quantity_reserved")
            response.getBoolean("was_applied")
            result
        } catch (_: Exception) { ApiResult(false, 502, "Invalid inventory movement response from server.") }
    }
    @Volatile internal var sessionCookie: String? = null
        private set
    @Volatile private var currentUserIdValue: String? = null
    fun currentUserId(): String? = currentUserIdValue

    // Encrypted on-disk session: the cookie survives process death so the person
    // does not have to sign in again on every app start. Nothing is stored in
    // plain text; a failure to open the encrypted store falls back to memory only.
    private const val SESSION_PREFS = "gsq_session"
    private val sessionRestoreLock = Any()
    @Volatile private var sessionRestored = false

    private fun sessionPrefs(context: Context): SharedPreferences? = try {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            SESSION_PREFS,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (_: Exception) { null }

    private fun restoreSession(context: Context) {
        if (sessionRestored) return
        synchronized(sessionRestoreLock) {
            if (sessionRestored) return
            // Read through the same encrypted store persistSession writes to: the plain
            // view of this file only holds encrypted key names, so it never finds the cookie.
            restoreSessionFrom(sessionPrefs(context))
            sessionRestored = true
        }
    }

    internal fun restoreSessionFrom(prefs: SharedPreferences?) {
        try {
            val savedCookie = prefs?.getString("session_cookie", null)
            val savedUser = prefs?.getString("current_user_id", null)
            if (sessionCookie.isNullOrBlank() && !savedCookie.isNullOrBlank()) sessionCookie = savedCookie
            if (currentUserIdValue.isNullOrBlank() && !savedUser.isNullOrBlank()) currentUserIdValue = savedUser
        } catch (_: Exception) { }
    }

    private fun persistSession(context: Context) = persistSessionTo(sessionPrefs(context))

    internal fun persistSessionTo(prefs: SharedPreferences?) {
        try {
            prefs?.edit()
                ?.putString("session_cookie", sessionCookie)
                ?.putString("current_user_id", currentUserIdValue)
                ?.apply()
        } catch (_: Exception) { }
    }

    private fun wipePersistedSession(context: Context) {
        // Encrypted clear() keeps the store's keysets; the plain file is only the fallback
        // when the encrypted store cannot be opened, so nothing stale survives either way.
        wipeSessionIn(sessionPrefs(context) ?: context.getSharedPreferences(SESSION_PREFS, Context.MODE_PRIVATE))
    }

    internal fun wipeSessionIn(prefs: SharedPreferences) {
        try { prefs.edit().clear().apply() } catch (_: Exception) { }
    }

    /**
     * The last delivery address, kept in the same encrypted store as the session (AUDIT_REPORT #25),
     * so it is also wiped on sign-out. If the encrypted store cannot be opened, nothing is saved.
     */
    fun savedCheckoutAddress(context: Context): String {
        // The old plain-text copy is deleted, not migrated: it may belong to an earlier account on this device.
        try { context.getSharedPreferences("gsq_checkout", Context.MODE_PRIVATE).edit().remove("address").apply() } catch (_: Exception) { }
        return try { sessionPrefs(context)?.getString("checkout_address", null).orEmpty() } catch (_: Exception) { "" }
    }

    fun saveCheckoutAddress(context: Context, address: String) {
        try { sessionPrefs(context)?.edit()?.putString("checkout_address", address)?.apply() } catch (_: Exception) { }
    }

    /** True when a saved session can be restored without asking the user to sign in again. */
    fun hasSession(context: Context): Boolean {
        restoreSession(context)
        return !sessionCookie.isNullOrBlank()
    }

    /** Turns a media download path into a full URL the image loader can use. */
    fun mediaDownloadUrl(context: Context, path: String): String =
        if (path.startsWith("https://") || path.startsWith("http://")) path else baseUrl(context) + path
    // pingInterval keeps WebSockets alive through NAT/proxies and surfaces dead links as onFailure (AUDIT_REPORT #12).
    private val realtimeClient = OkHttpClient.Builder().retryOnConnectionFailure(true).pingInterval(25, java.util.concurrent.TimeUnit.SECONDS).build()

    fun baseUrl(context: Context): String {
        // Release builds always use the URL fixed at build time; the override is a debug tool only.
        val saved = if (BuildConfig.DEBUG) context.getSharedPreferences("gsq_settings", Context.MODE_PRIVATE).getString("api_base_url", null) else null
        return (saved ?: BuildConfig.API_BASE_URL).trim().trimEnd('/')
    }

    fun saveBaseUrl(context: Context, value: String): Boolean {
        if (!BuildConfig.DEBUG) return false
        val candidate = value.trim().trimEnd('/')
        // Allow http:// only for local development (emulator / same network)
        // Production traffic must use TLS. Cleartext is restricted to loopback and
        // the Android emulator host bridge, which are explicitly allowed by the
        // app's network_security_config.xml.
        val parsed = Uri.parse(candidate)
        val localHttp = candidate.startsWith("http://127.0.0.1:") ||
            candidate.startsWith("http://localhost:") ||
            candidate.startsWith("http://10.0.2.2:")
        val validScheme = candidate.startsWith("https://") || localHttp
        val valid = validScheme && !parsed.host.isNullOrBlank() &&
            parsed.userInfo == null && parsed.query == null && parsed.fragment == null &&
            candidate.none { it.isWhitespace() || it.isISOControl() }
        if (!valid || candidate.contains("@")) return false
        if (baseUrl(context) != candidate) { sessionCookie = null; currentUserIdValue = null; wipePersistedSession(context) }
        context.getSharedPreferences("gsq_settings", Context.MODE_PRIVATE).edit().putString("api_base_url", candidate).apply()
        return true
    }

    fun checkApiHealth(context: Context): ApiResult = request(context, "GET", "/health/live")

    fun login(context: Context, identifier: String, password: String): ApiResult = request(
        context, "POST", "/api/v1/auth/login",
        JSONObject().put("identifier", identifier).put("password", password).put("device_name", "GLOBAL SOUQ Android").toString(),
        captureCookie = true
    )

    fun register(context: Context, username: String, identifier: String, password: String, birthDate: String): ApiResult {
        val payload = JSONObject().put("username", username).put("password", password).put("birth_date", birthDate).put("device_name", "GLOBAL SOUQ Android")
        if (identifier.contains("@")) payload.put("email", identifier) else payload.put("phone", identifier)
        return request(context, "POST", "/api/v1/auth/register", payload.toString())
    }

    fun verifyOtp(context: Context, challengeId: String, purpose: String, otp: String): ApiResult = request(
        context, "POST", "/api/v1/auth/otp/verify",
        JSONObject().put("challenge_id", challengeId).put("purpose", purpose).put("otp", otp).toString()
    )
    fun forgotPassword(context: Context, identifier: String): ApiResult = request(
        context, "POST", "/api/v1/auth/password/forgot",
        JSONObject().put("identifier", identifier.trim()).toString()
    )
    fun resetPassword(context: Context, challengeId: String, otp: String, newPassword: String): ApiResult = request(
        context, "POST", "/api/v1/auth/password/reset",
        JSONObject().put("challenge_id", challengeId).put("otp", otp).put("new_password", newPassword).toString()
    )

    fun countries(context: Context): ApiResult = request(context, "GET", "/api/v1/world/countries")
    fun cities(context: Context, countryId: String): ApiResult = request(context, "GET", "/api/v1/world/countries/$countryId/cities")
    fun profile(context: Context): ApiResult = request(context, "GET", "/api/v1/auth/profile")
    fun publicProfile(context: Context, username: String): ApiResult = request(context, "GET", "/api/v1/auth/public/${java.net.URLEncoder.encode(username, "UTF-8")}")
    fun followUser(context: Context, userId: String, follow: Boolean): ApiResult = request(context, "POST", "/api/v1/marketplace/social/follow", JSONObject().put("user_id", userId).put("follow", follow).toString())
    fun userFollowList(context: Context, userId: String, kind: String): ApiResult = request(context, "GET", "/api/v1/marketplace/social/followers?user_id=${java.net.URLEncoder.encode(userId, "UTF-8")}&kind=${java.net.URLEncoder.encode(kind, "UTF-8")}")
    fun userFollowRequests(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/social/follow-requests")
    fun reviewUserFollowRequest(context: Context, requesterId: String, approve: Boolean): ApiResult = request(context, "POST", "/api/v1/marketplace/social/follow-requests", JSONObject().put("requester_user_id", requesterId).put("approve", approve).toString())
    fun followingFeed(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/social/following-feed?limit=40")
    fun requestAppealAccess(context: Context, identifier: String, password: String): ApiResult = request(context, "POST", "/api/v1/auth/appeals/access", JSONObject().put("identifier", identifier).put("password", password).toString())
    fun submitAppeal(context: Context, token: String, selfieMediaId: String, identityMediaId: String, note: String): ApiResult = request(context, "POST", "/api/v1/auth/appeals/submit", JSONObject().put("appeal_token", token).put("selfie_media_id", selfieMediaId).put("identity_media_id", identityMediaId).put("note", note).toString())
    fun uploadAppealEvidence(context: Context, uri: Uri, token: String): ApiResult {
        val mime = context.contentResolver.getType(uri) ?: return ApiResult(false, 415, "Unknown image type")
        if (mime !in setOf("image/jpeg", "image/png", "image/webp")) return ApiResult(false, 415, "Appeal evidence must be JPEG, PNG or WebP")
        val size = context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        if (size == 0L || size > 10L * 1024 * 1024) return ApiResult(false, 413, "Each appeal image must be 10 MiB or smaller")
        return uploadMediaResumable(context, uri, "general", declaredMime = mime, appealToken = token)
    }
    fun updateProfile(context: Context, payload: JSONObject): ApiResult = request(context, "PUT", "/api/v1/auth/profile", payload.toString())
    fun changePassword(context: Context, current: String, next: String): ApiResult = request(context, "POST", "/api/v1/auth/password/change", JSONObject().put("current_password", current).put("new_password", next).toString())
    fun deviceSessions(context: Context): ApiResult = request(context, "GET", "/api/v1/auth/sessions")
    fun revokeDeviceSession(context: Context, sessionId: String): ApiResult = request(context, "POST", "/api/v1/auth/sessions/revoke", JSONObject().put("session_id", sessionId).toString())
    fun uploadProfileAvatar(context: Context, uri: Uri): ApiResult = uploadMediaResumable(context, uri, "general")

    fun ordersView(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/orders")
    fun cartView(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/cart")
    fun clearCart(context: Context): ApiResult = request(context, "DELETE", "/api/v1/marketplace/cart/items", "{}")
    fun addToCart(context: Context, productId: String, currency: String, quantity: Int = 1): ApiResult = request(context, "POST", "/api/v1/marketplace/cart/items", JSONObject().put("product_id", productId).put("currency", currency.uppercase()).put("quantity", quantity).toString())
    fun checkout(context: Context, address: JSONObject, note: String = "", couponCode: String = "", shippingQuoteId: String? = null, idempotencyKey: String = java.util.UUID.randomUUID().toString()): ApiResult {
        // No shipping_minor: shipping is priced by the server, never by the client (AUDIT_REPORT #21).
        val payload = JSONObject().put("address", address).put("note", note).put("idempotency_key", idempotencyKey)
        if (couponCode.isNotBlank()) payload.put("coupon_code", couponCode.trim().uppercase())
        if (!shippingQuoteId.isNullOrBlank()) payload.put("shipping_quote_id", shippingQuoteId)
        return request(context, "POST", "/api/v1/marketplace/checkout", payload.toString())
    }

    fun submitBusinessApplication(context: Context, payload: JSONObject): ApiResult = request(
        context, "POST", "/api/v1/marketplace/stores/business-application", payload.toString()
    )
    fun publishingPermissions(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/account/publishing-permissions")
    fun myStores(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/stores/mine")
    fun publicStore(context: Context, storeId: String): ApiResult = request(context, "GET", "/api/v1/marketplace/stores/$storeId/public")
    fun publicProduct(context: Context, productId: String): ApiResult = request(context, "GET", "/api/v1/marketplace/products/$productId")
    fun linkReelProduct(context: Context, reelId: String, productId: String, currency: String): ApiResult = request(context, "POST", "/api/v1/marketplace/reels/products", JSONObject().put("reel_id", reelId).put("product_id", productId).put("currency", currency.uppercase()).toString())
    fun compareProducts(context: Context, productIds: List<String>, currency: String = "USD"): ApiResult = request(context, "GET", "/api/v1/marketplace/products/compare?ids=${java.net.URLEncoder.encode(productIds.joinToString(","), "UTF-8")}&currency=${currency.uppercase()}")
    fun createPriceAlert(context: Context, productId: String, currency: String): ApiResult = request(context, "POST", "/api/v1/marketplace/products/price-alerts", JSONObject().put("product_id", productId).put("currency", currency.uppercase()).toString())
    fun removePriceAlert(context: Context, productId: String, currency: String): ApiResult = request(context, "DELETE", "/api/v1/marketplace/products/price-alerts", JSONObject().put("product_id", productId).put("currency", currency.uppercase()).toString())
    fun priceAlerts(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/products/price-alerts")
    fun nearbyProducts(context: Context, latitude: Double, longitude: Double, radiusKm: Int): ApiResult = request(context, "POST", "/api/v1/marketplace/products/nearby", JSONObject().put("latitude", latitude).put("longitude", longitude).put("radius_km", radiusKm).put("limit", 50).toString())
    fun localDiscovery(context: Context, latitude: Double, longitude: Double, radiusKm: Int): ApiResult = request(context, "POST", "/api/v1/marketplace/local/discovery", JSONObject().put("latitude", latitude).put("longitude", longitude).put("radius_km", radiusKm).put("limit", 50).toString())
    fun storeReviews(context: Context, storeId: String): ApiResult = request(context, "GET", "/api/v1/marketplace/stores/reviews?store_id=$storeId")
    fun submitStoreReview(context: Context, orderId: String, quality: Int, match: Int, delivery: Int, communication: Int, afterSales: Int, body: String): ApiResult = request(context, "POST", "/api/v1/marketplace/stores/reviews", JSONObject().put("order_id", orderId).put("product_quality", quality).put("description_match", match).put("delivery_speed", delivery).put("communication", communication).put("after_sales", afterSales).put("body", body).toString())
    fun updateStoreBasics(context: Context, storeId: String, name: String, description: String, address: String, countryId: String? = null, cityId: String? = null, latitude: Double? = null, longitude: Double? = null): ApiResult = requireBooleanSuccess(request(
        context, "PUT", "/api/v1/marketplace/stores/$storeId",
        JSONObject().put("name", name).put("description", description).put("address", address)
            .put("country_id", countryId).put("city_id", cityId).put("latitude", latitude).put("longitude", longitude).toString()
    ))

    fun marketplaceCategories(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/categories")
    fun createMerchantStore(context: Context, name: String, slug: String, storeType: String, countryId: String): ApiResult = request(
        context, "POST", "/api/v1/marketplace/stores",
        JSONObject().put("name", name).put("slug", slug).put("store_type", storeType).put("country_id", countryId).toString()
    )
    fun submitMerchantBusinessApplication(context: Context, legalName: String, registrationNumber: String?, taxNumber: String?, countryId: String, storeName: String, storeType: String, contactPhone: String?, note: String?): ApiResult = requireIdResponse(request(
        context, "POST", "/api/v1/marketplace/stores/business-application",
        JSONObject().put("legal_name", legalName.trim()).put("registration_number", registrationNumber?.trim()?.takeIf { it.isNotBlank() })
            .put("tax_number", taxNumber?.trim()?.takeIf { it.isNotBlank() }).put("country_id", countryId.trim())
            .put("store_name", storeName.trim()).put("store_type", storeType)
            .put("contact_phone", contactPhone?.trim()?.takeIf { it.isNotBlank() }).put("applicant_note", note?.trim()?.takeIf { it.isNotBlank() }).toString()
    ))
    fun createMerchantStoreValidated(context: Context, name: String, slug: String, storeType: String, countryId: String): ApiResult = requireIdResponse(createMerchantStore(context, name.trim(), slug.trim().lowercase(), storeType, countryId.trim()))
    fun merchantOrders(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/orders")
    fun updateMerchantOrderStatus(context: Context, orderId: String, status: String): ApiResult = requireBooleanSuccess(request(context, "POST", "/api/v1/marketplace/orders/status", JSONObject().put("order_id", orderId).put("status", status).toString()))
    fun updateMerchantShipment(context: Context, orderId: String, carrier: String?, trackingNumber: String?, trackingUrl: String?, status: String): ApiResult = requireBooleanSuccess(request(context, "POST", "/api/v1/marketplace/orders/shipment", JSONObject().put("order_id", orderId).put("carrier", carrier?.trim()?.takeIf { it.isNotBlank() }).put("tracking_number", trackingNumber?.trim()?.takeIf { it.isNotBlank() }).put("tracking_url", trackingUrl?.trim()?.takeIf { it.isNotBlank() }).put("status", status).toString()))
    fun merchantStaff(context: Context, storeId: String): ApiResult = request(context, "GET", "/api/v1/marketplace/stores/$storeId/staff")
    fun inviteMerchantStaff(context: Context, storeId: String, email: String?, phone: String?, role: String): ApiResult {
        val result = request(context, "POST", "/api/v1/marketplace/stores/staff/invite", JSONObject().put("store_id", storeId).put("email", email?.trim()?.takeIf { it.isNotBlank() }).put("phone", phone?.trim()?.takeIf { it.isNotBlank() }).put("role", role).toString())
        if (!result.ok) return result
        return try { val obj = JSONObject(result.body); java.util.UUID.fromString(obj.getString("id")); if (obj.optString("invitation_token").length != 64) throw IllegalArgumentException(); result } catch (_: Exception) { ApiResult(false, 502, "Invalid staff invitation response") }
    }
    fun acceptMerchantStaffInvite(context: Context, token: String): ApiResult = requireIdResponse(request(context, "POST", "/api/v1/marketplace/stores/staff/accept", JSONObject().put("invitation_token", token.trim()).toString()))
    fun revokeMerchantStaff(context: Context, storeId: String, targetId: String, invitation: Boolean): ApiResult = requireBooleanSuccess(request(context, "POST", "/api/v1/marketplace/stores/staff/revoke", JSONObject().put("store_id", storeId).put("target_id", targetId).put("invitation", invitation).toString()))
    fun createMerchantProduct(context: Context, storeId: String, categoryId: String, sku: String, title: String, description: String, productType: String, priceMinor: Long, currency: String): ApiResult = requireIdResponse(request(
        context, "POST", "/api/v1/marketplace/products",
        JSONObject().put("store_id", storeId).put("category_id", if (categoryId.isBlank()) JSONObject.NULL else categoryId).put("sku", sku).put("title", title)
            .put("description", description).put("product_type", productType).put("attributes", JSONObject())
            .put("price_minor", priceMinor).put("currency", currency).put("visibility", "public").toString()
    ))

    fun updateMerchantStoreProfile(context: Context, storeId: String, logoMediaId: String? = null, coverMediaId: String? = null, contactPhone: String? = null, openingHours: JSONObject = JSONObject(), socialLinks: JSONObject = JSONObject(), categories: JSONArray = JSONArray()): ApiResult = requireBooleanSuccess(request(
        context, "PUT", "/api/v1/marketplace/stores/$storeId/merchant-profile",
        JSONObject().put("logo_media_id", logoMediaId).put("cover_media_id", coverMediaId).put("contact_phone", contactPhone)
            .put("opening_hours", openingHours).put("social_links", socialLinks).put("categories", categories).toString()
    ))
    fun uploadStoreProfileImage(context: Context, storeId: String, uri: Uri, isCover: Boolean): ApiResult {
        val uploaded = uploadMediaResumable(context, uri, "general")
        if (!uploaded.ok) return uploaded
        val mediaId = try { JSONObject(uploaded.body).getString("media_id") } catch (_: Exception) { return ApiResult(false, 500, "Invalid media upload response") }
        return requireBooleanSuccess(request(context, "POST", "/api/v1/marketplace/stores/$storeId/media", JSONObject().put("media_id", mediaId).put("slot", if (isCover) "cover" else "logo").toString()))
    }
    fun merchantProducts(context: Context, storeId: String, limit: Int = 50, offset: Int = 0): ApiResult = request(context, "GET", "/api/v1/marketplace/stores/$storeId/products?limit=$limit&offset=$offset")
    fun updateMerchantProduct(context: Context, productId: String, title: String, description: String, categoryId: String?, attributes: JSONObject = JSONObject(), status: String = "active"): ApiResult {
        val payload = JSONObject().put("title", title.trim()).put("description", description).put("category_id", categoryId).put("attributes", attributes).put("status", status)
        return requireBooleanSuccess(request(context, "PUT", "/api/v1/marketplace/products/$productId", payload.toString()))
    }
    fun merchantDashboard(context: Context, storeId: String): ApiResult =
        merchantDashboard(context, storeId, null, null)

    /** Loads a bounded analytics window. ISO-8601 timestamps are URL-encoded so '+' offsets remain intact. */
    fun merchantDashboard(context: Context, storeId: String, from: String?, to: String?): ApiResult {
        if (from.isNullOrBlank() || to.isNullOrBlank()) {
            return request(context, "GET", "/api/v1/marketplace/stores/$storeId/dashboard")
        }
        val query = "?from=${Uri.encode(from)}&to=${Uri.encode(to)}"
        return request(context, "GET", "/api/v1/marketplace/stores/$storeId/dashboard$query")
    }
    fun merchantCoupons(context: Context, storeId: String): ApiResult = request(context, "GET", "/api/v1/marketplace/stores/$storeId/coupons")
    fun createMerchantCoupon(context: Context, storeId: String, code: String, title: String, discountType: String, discountValue: Long, currency: String, startsAt: String, endsAt: String, usageLimit: Long?): ApiResult {
        val body = JSONObject().put("store_id", storeId).put("code", code).put("title", title).put("discount_type", discountType)
            .put("discount_value", discountValue).put("minimum_order_minor", 0).put("starts_at", startsAt).put("ends_at", endsAt).put("per_user_limit", 1)
        if (discountType == "fixed") body.put("currency_code", currency)
        if (usageLimit != null) body.put("usage_limit", usageLimit)
        return requireIdResponse(request(context, "POST", "/api/v1/marketplace/stores/$storeId/coupons", body.toString()))
    }
    fun setMerchantCouponStatus(context: Context, couponId: String, status: String): ApiResult = requireBooleanSuccess(request(context, "POST", "/api/v1/marketplace/stores/coupons/status", JSONObject().put("coupon_id", couponId).put("status", status).toString()))
    fun merchantPromotions(context: Context, storeId: String): ApiResult = request(context, "GET", "/api/v1/marketplace/stores/$storeId/promotions")
    fun setMerchantPromotionStatus(context: Context, promotionId: String, status: String): ApiResult = requireBooleanSuccess(request(context, "POST", "/api/v1/marketplace/stores/promotions/status", JSONObject().put("promotion_id", promotionId).put("status", status).toString()))
    fun createMerchantPromotion(context: Context, storeId: String, title: String, description: String, promotionType: String, startsAt: String, endsAt: String, productId: String? = null): ApiResult {
        val body = JSONObject().put("store_id", storeId).put("title", title).put("description", description).put("promotion_type", promotionType).put("starts_at", startsAt).put("ends_at", endsAt)
        if (!productId.isNullOrBlank()) body.put("product_id", productId)
        return requireIdResponse(request(context, "POST", "/api/v1/marketplace/stores/$storeId/promotions", body.toString()))
    }
    fun featureMerchantProduct(context: Context, storeId: String, productId: String, featured: Boolean, sortOrder: Int = 0): ApiResult = requireBooleanSuccess(request(
        context, "POST", "/api/v1/marketplace/stores/featured-products", JSONObject().put("store_id", storeId).put("product_id", productId).put("featured", featured).put("sort_order", sortOrder).toString()
    ))
    fun archiveMerchantProduct(context: Context, productId: String): ApiResult = requireBooleanSuccess(request(context, "DELETE", "/api/v1/marketplace/products/$productId"))
    fun updateMerchantProductPrice(context: Context, productId: String, amountMinor: Long, currency: String, visibility: String = "public"): ApiResult = requireIdResponse(request(context, "POST", "/api/v1/marketplace/products/prices", JSONObject().put("product_id", productId).put("amount_minor", amountMinor).put("currency", currency).put("visibility", visibility).toString()))
    fun setMerchantProductStatus(context: Context, productId: String, status: String): ApiResult {
        if (status !in setOf("active", "paused")) return ApiResult(false, 400, "Unsupported product status")
        return requireBooleanSuccess(request(context, "PUT", "/api/v1/marketplace/products/$productId/status", JSONObject().put("status", status).toString()))
    }

    fun adjustMerchantInventory(context: Context, productId: String, quantityDelta: Long, movementType: String = if (quantityDelta > 0) "receipt" else "adjustment", note: String = "Stock update", idempotencyKey: String = java.util.UUID.randomUUID().toString()): ApiResult = requireInventoryMovementResponse(request(context, "POST", "/api/v1/marketplace/inventory/movements", JSONObject().put("product_id", productId).put("quantity_delta", quantityDelta).put("movement_type", movementType).put("idempotency_key", idempotencyKey).put("note", note).toString()))
    fun recordStoreView(context: Context, storeId: String): ApiResult = request(context, "POST", "/api/v1/marketplace/stores/$storeId/view", "{}")
    fun recordProductView(context: Context, productId: String): ApiResult = request(context, "POST", "/api/v1/marketplace/products/$productId/view", "{}")
    fun merchantQuickReplies(context: Context, storeId: String): ApiResult = request(context, "GET", "/api/v1/marketplace/stores/$storeId/quick-replies")
    fun saveMerchantQuickReply(context: Context, storeId: String, title: String, body: String): ApiResult = requireIdResponse(request(context, "POST", "/api/v1/marketplace/stores/$storeId/quick-replies", JSONObject().put("store_id", storeId).put("title", title).put("body", body).toString()))
    fun merchantCustomerTags(context: Context, storeId: String): ApiResult = request(context, "GET", "/api/v1/marketplace/stores/customer-tags?store_id=${java.net.URLEncoder.encode(storeId, "UTF-8")}")
    fun tagMerchantCustomer(context: Context, storeId: String, customerId: String, tag: String, note: String = "", remove: Boolean = false): ApiResult = requireBooleanSuccess(request(context, "POST", "/api/v1/marketplace/stores/customer-tags", JSONObject().put("store_id", storeId).put("customer_user_id", customerId).put("tag", tag).put("note", note).put("remove", remove).toString()))

    fun me(context: Context): ApiResult {
        val result = request(context, "GET", "/api/v1/auth/me")
        if (result.ok) try { currentUserIdValue = JSONObject(result.body).optString("user_id").takeIf { it.isNotBlank() } } catch (_: Exception) { }
        return result
    }
    fun smartSearch(context: Context, query: String, minPrice: String = "", maxPrice: String = "", minRating: String = "", inStock: Boolean? = null, sort: String = "newest", locale: String = "ar", country: String = "", city: String = "", currency: String = "USD"): ApiResult {
        val params = mutableListOf("q=${java.net.URLEncoder.encode(query, "UTF-8")}", "locale=$locale", "sort=$sort", "currency=${currency.uppercase()}")
        val minMinor = if (minPrice.isBlank()) null else minPrice.toBigDecimalOrNull()?.movePointRight(2)?.toBigInteger()?.toString() ?: return ApiResult(false, 400, "Invalid minimum price")
        val maxMinor = if (maxPrice.isBlank()) null else maxPrice.toBigDecimalOrNull()?.movePointRight(2)?.toBigInteger()?.toString() ?: return ApiResult(false, 400, "Invalid maximum price")
        if (minMinor != null) params += "min_price=$minMinor"
        if (maxMinor != null) params += "max_price=$maxMinor"
        if (minRating.isNotBlank()) params += "min_rating=${java.net.URLEncoder.encode(minRating, "UTF-8")}"
        if (inStock != null) params += "in_stock=$inStock"
        if (country.isNotBlank()) params += "country_name=${java.net.URLEncoder.encode(country, "UTF-8")}"
        if (city.isNotBlank()) params += "city_name=${java.net.URLEncoder.encode(city, "UTF-8")}"
        return request(context, "GET", "/api/v1/marketplace/search?${params.joinToString("&")}")
    }
    fun searchSuggestions(context: Context, query: String, locale: String): ApiResult = request(context, "GET", "/api/v1/marketplace/search/suggestions?q=${java.net.URLEncoder.encode(query, "UTF-8")}&locale=$locale")
    fun searchHistory(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/search/history")
    fun clearSearchHistory(context: Context): ApiResult = request(context, "DELETE", "/api/v1/marketplace/search/history")
    fun attachMedia(context: Context, mediaId: String, targetType: String, targetId: String): ApiResult = request(context, "POST", "/api/v1/marketplace/media/attach", JSONObject().put("media_id", mediaId).put("target_type", targetType).put("target_id", targetId).toString())
    fun uploadProductMedia(context: Context, productId: String, uri: Uri): ApiResult {
        val uploaded = uploadMediaResumable(context, uri, "product")
        if (!uploaded.ok) return uploaded
        val mediaId = try { JSONObject(uploaded.body).getString("media_id") } catch (_: Exception) { return ApiResult(false, 500, "Invalid media upload response") }
        val mediaKind = if ((context.contentResolver.getType(uri) ?: "").startsWith("video/")) "video" else "image"
        val metadata = requireIdResponse(request(context, "POST", "/api/v1/marketplace/products/media", JSONObject().put("product_id", productId).put("media_id", mediaId).put("media_type", mediaKind).put("sort_order", 0).toString()))
        return if (metadata.ok) uploaded else metadata
    }
    fun signMedia(context: Context, mediaId: String, includeThumbnail: Boolean = true): ApiResult = request(context, "GET", "/api/v1/marketplace/media/$mediaId/sign?thumbnail=$includeThumbnail")
    fun saveSearch(context: Context, query: String, locale: String): ApiResult = request(context, "POST", "/api/v1/marketplace/search/history", JSONObject().put("query", query).put("locale", locale).toString())

    /** Chunked upload. Pass the returned upload_id back after a network interruption to resume. */
    /** Reads up to [wanted] bytes. Null = the stream was already at its end; a shorter array only at the end. */
    internal fun readChunk(stream: InputStream, wanted: Int): ByteArray? {
        val chunk = ByteArray(wanted)
        var offset = 0
        while (offset < wanted) { val count = stream.read(chunk, offset, wanted - offset); if (count < 0) break; offset += count }
        return when (offset) { 0 -> null; wanted -> chunk; else -> chunk.copyOf(offset) }
    }

    fun uploadMediaResumable(context: Context, uri: Uri, purpose: String, resumeUploadId: String? = null, declaredMime: String? = null, appealToken: String? = null): ApiResult {
        val root = baseUrl(context)
        val cookie = sessionCookie
        if (cookie.isNullOrBlank() && appealToken.isNullOrBlank()) return ApiResult(false, 401, "Sign in or restricted appeal access is required")
        val uploadHeaders = buildMap { if (appealToken.isNullOrBlank() && !cookie.isNullOrBlank()) put("Cookie", cookie); if (!appealToken.isNullOrBlank()) put("X-GSQ-Appeal-Token", appealToken) }
        try { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
        val uploadPrefs = context.getSharedPreferences("gsq_media_upload_sessions", Context.MODE_PRIVATE)
        val uploadPreferenceKey = "${if (appealToken.isNullOrBlank()) purpose else "appeal"}:${uri}"
        val storedUploadId = resumeUploadId ?: uploadPrefs.getString(uploadPreferenceKey, null)
        return try {
            val mime = declaredMime ?: context.contentResolver.getType(uri) ?: "application/octet-stream"
            val name = context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
            } ?: "upload.bin"
            val size = context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
            // size < 0 = unknown length (common with some content:// providers). Reject only known-invalid sizes.
            if (size == 0L || size > 500L * 1024 * 1024) return ApiResult(false, 413, "File size is invalid or exceeds 500 MiB")
            if (purpose == "chat" && size > 25L * 1024 * 1024) return ApiResult(false, 413, "Chat attachments are limited to 25 MiB")
            if (mime.startsWith("image/") && size > 25L * 1024 * 1024) return ApiResult(false, 413, "Images are limited to 25 MiB before optimization")
            val session = if (storedUploadId.isNullOrBlank()) {
                request(context, "POST", "/api/v1/marketplace/media/uploads", JSONObject().put("purpose", purpose).put("file_name", name).put("mime_type", mime).put("size_bytes", size).toString(), extraHeaders = uploadHeaders)
            } else request(context, "GET", "/api/v1/marketplace/media/uploads/$storedUploadId", extraHeaders = uploadHeaders)
            if (!session.ok) {
                if (!storedUploadId.isNullOrBlank() && session.status in setOf(403, 404, 409)) {
                    // The saved session is stale (server restarted, session expired or the
                    // file changed). Drop it and start a fresh upload once, so the person
                    // does not have to tap again after a 409.
                    uploadPrefs.edit().remove(uploadPreferenceKey).apply()
                    return uploadMediaResumable(context, uri, purpose, resumeUploadId = null, declaredMime = declaredMime, appealToken = appealToken)
                }
                return session
            }
            val info = JSONObject(session.body)
            if (info.optString("status") == "completed") {
                val completed = request(context, "POST", "/api/v1/marketplace/media/uploads/$storedUploadId/complete", "{}", extraHeaders = uploadHeaders)
                if (completed.ok) uploadPrefs.edit().remove(uploadPreferenceKey).apply()
                return completed
            }
            if (!storedUploadId.isNullOrBlank() && (info.optLong("expected_size", -1L) != size || info.optString("mime_type") != mime)) {
                // Same stale-session case: the file no longer matches what was saved, so
                // restart the upload cleanly instead of failing with 409.
                uploadPrefs.edit().remove(uploadPreferenceKey).apply()
                return uploadMediaResumable(context, uri, purpose, resumeUploadId = null, declaredMime = declaredMime, appealToken = appealToken)
            }
            val uploadId = info.optString("upload_id", storedUploadId.orEmpty())
            uploadPrefs.edit().putString(uploadPreferenceKey, uploadId).apply()
            val chunkSize = info.optInt("chunk_size", 512 * 1024)
            val expectedChunks = info.optInt("expected_chunks", if (size > 0L) ((size + chunkSize - 1) / chunkSize).toInt() else 0)
            var index = info.optInt("received_chunks", 0)
            val input = context.contentResolver.openInputStream(uri) ?: return ApiResult(false, 400, "Could not open selected file")
            input.use { stream ->
                var skip = index.toLong() * chunkSize
                while (skip > 0) { val count = stream.skip(skip); if (count <= 0) { if (stream.read() < 0) break else skip-- } else skip -= count }
                // Unknown length (size = -1): read until the stream ends; the last chunk may be shorter (AUDIT_REPORT #22).
                val unknownSize = size < 0L
                while (unknownSize || index < expectedChunks) {
                    val remaining = if (size > 0L) (size - index.toLong() * chunkSize).toInt().coerceAtLeast(0) else chunkSize
                    val wanted = minOf(chunkSize, remaining)
                    if (wanted <= 0) break
                    val chunk = readChunk(stream, wanted)
                    if (chunk == null && unknownSize) break
                    if (chunk == null || (chunk.size != wanted && !unknownSize)) return ApiResult(false, 400, JSONObject().put("upload_id", uploadId).put("next_chunk_index", index).put("error", "Selected file changed or ended early").toString())
                    val requestBuilder = Request.Builder().url("$root/api/v1/marketplace/media/uploads/$uploadId/chunks/$index")
                    uploadHeaders.forEach { (key, value) -> requestBuilder.header(key, value) }
                    val request = requestBuilder.put(chunk.toRequestBody("application/octet-stream".toMediaTypeOrNull())).build()
                    // A chunk that fails on a flaky connection is retried (network errors,
                    // 5xx, 429) instead of aborting the whole upload.
                    var chunkStatus = 0
                    var chunkBody = ""
                    var attempt = 0
                    while (true) {
                        try {
                            realtimeClient.newCall(request).execute().use { response ->
                                chunkStatus = response.code
                                chunkBody = response.body?.string().orEmpty()
                            }
                        } catch (_: IOException) { chunkStatus = 0; chunkBody = "network error" }
                        if (chunkStatus in 200..299) break
                        val retryable = chunkStatus == 0 || chunkStatus >= 500 || chunkStatus == 429
                        attempt++
                        if (!retryable || attempt >= 3) break
                        try { Thread.sleep(400L * attempt) } catch (_: InterruptedException) { }
                    }
                    if (chunkStatus !in 200..299) return ApiResult(false, chunkStatus, JSONObject().put("upload_id", uploadId).put("next_chunk_index", index).put("error", chunkBody).toString())
                    index++
                    if (unknownSize && chunk.size < wanted) break
                }
            }
            val completed = request(context, "POST", "/api/v1/marketplace/media/uploads/$uploadId/complete", "{}", extraHeaders = uploadHeaders)
            if (completed.ok) uploadPrefs.edit().remove(uploadPreferenceKey).apply()
            completed
        } catch (error: Exception) { ApiResult(false, 0, error.message ?: "Resumable media upload failed") }
    }

    fun reels(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/reels?limit=20")
    fun createReel(context: Context, videoUrl: String, thumbnailUrl: String?, caption: String, durationMs: Long, storeId: String? = null, topicTags: List<String> = emptyList()): ApiResult {
        val tags = org.json.JSONArray().apply { topicTags.take(12).forEach { put(it) } }
        val json = JSONObject().put("video_url", videoUrl).put("thumbnail_url", thumbnailUrl).put("caption", caption).put("duration_ms", durationMs.toInt()).put("visibility", "public").put("topic_tags", tags)
        if (!storeId.isNullOrBlank()) json.put("store_id", storeId)
        return request(context, "POST", "/api/v1/marketplace/reels", json.toString())
    }

    fun uploadReelMedia(context: Context, uri: Uri, kind: String): ApiResult {
        val mime = context.contentResolver.getType(uri) ?: return ApiResult(false, 415, "Unknown media type")
        val allowed = if (kind == "video") setOf("video/mp4", "video/webm") else setOf("image/jpeg", "image/png", "image/webp")
        if (mime !in allowed) return ApiResult(false, 415, "Unsupported $kind format")
        val uploaded = uploadMediaResumable(context, uri, "reel")
        if (!uploaded.ok) return uploaded
        return try {
            val data = JSONObject(uploaded.body)
            val mediaId = data.getString("media_id")
            val canonical = "https://media.globalsouq.invalid/api/v1/marketplace/media/$mediaId"
            ApiResult(true, uploaded.status, JSONObject().put("media_id", mediaId).put("kind", kind)
                .put("mime_type", mime).put("size_bytes", data.optLong("stored_size_bytes"))
                .put("url", canonical).put("thumbnail_url", if (data.optBoolean("thumbnail_available")) "$canonical/thumbnail" else JSONObject.NULL).toString())
        } catch (_: Exception) { ApiResult(false, 500, "Invalid resumable media response") }
    }

    fun resolveReelMediaUrl(context: Context, value: String): String {
        val root = baseUrl(context)
        return if (value.startsWith("https://media.globalsouq.invalid/")) root + value.substringAfter("https://media.globalsouq.invalid") else value
    }

    fun reelMediaHeaders(context: Context, url: String): Map<String, String> {
        val root = baseUrl(context)
        val privateMediaPrefix = "$root/api/v1/marketplace/reels/media/"
        val cookie = sessionCookie
        return if (cookie != null && url.startsWith(privateMediaPrefix)) mapOf("Cookie" to cookie) else emptyMap()
    }

    fun followReelCreator(context: Context, userId: String, follow: Boolean): ApiResult = request(context, "POST", "/api/v1/marketplace/reels/follow", JSONObject().put("user_id", userId).put("follow", follow).toString())
    fun saveReel(context: Context, reelId: String, save: Boolean): ApiResult = request(context, "POST", "/api/v1/marketplace/reels/save", JSONObject().put("reel_id", reelId).put("save", save).toString())
    fun shareReel(context: Context, reelId: String): ApiResult = request(context, "POST", "/api/v1/marketplace/reels/share", JSONObject().put("reel_id", reelId).toString())
    fun reportReel(context: Context, reelId: String, reason: String): ApiResult = request(context, "POST", "/api/v1/marketplace/reels/report", JSONObject().put("reel_id", reelId).put("reason_code", reason).toString())
    fun replyReelComment(context: Context, reelId: String, parentId: String?, body: String): ApiResult {
        val json = JSONObject().put("reel_id", reelId).put("body", body)
        if (!parentId.isNullOrBlank()) json.put("parent_comment_id", parentId)
        return request(context, "POST", "/api/v1/marketplace/reels/comments/reply", json.toString())
    }
    fun storeReels(context: Context, storeId: String): ApiResult = request(context, "GET", "/api/v1/marketplace/stores/$storeId/reels?limit=30")
    fun savedReels(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/reels/saved?limit=50")
    // Account privacy and safety controls are stored and enforced by PostgreSQL.
    fun socialSettings(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/account/settings")
    fun updateSocialSettings(context: Context, settings: JSONObject): ApiResult = request(context, "PUT", "/api/v1/marketplace/account/settings", JSONObject().put("settings", settings).toString())
    fun blockedAccounts(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/account/blocks")
    fun blockAccount(context: Context, userId: String): ApiResult = request(context, "POST", "/api/v1/marketplace/account/blocks", JSONObject().put("user_id", userId).toString())
    fun unblockAccount(context: Context, userId: String): ApiResult = request(context, "POST", "/api/v1/marketplace/account/blocks/remove", JSONObject().put("user_id", userId).toString())
    fun submitAccountVerification(context: Context, evidence: JSONObject): ApiResult = request(context, "POST", "/api/v1/marketplace/account/verification", JSONObject().put("evidence", evidence).toString())
    fun accountVerificationStatus(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/account/verification")
    fun creatorEntitlements(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/account/creator-entitlements")
    fun followRequests(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/social/follow-requests")
    fun reviewFollowRequest(context: Context, requesterId: String, approve: Boolean): ApiResult = request(context, "POST", "/api/v1/marketplace/social/follow-requests", JSONObject().put("requester_user_id", requesterId).put("approve", approve).toString())
    fun reelComments(context: Context, reelId: String): ApiResult = request(context, "GET", "/api/v1/marketplace/reels/comments?reel_id=$reelId&limit=50")
    fun creatorInsights(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/creator/insights")
    fun creatorChannels(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/channels")
    fun createCreatorChannel(context: Context, name: String, description: String): ApiResult = request(context, "POST", "/api/v1/marketplace/channels", JSONObject().put("name", name).put("description", description).toString())
    fun joinCreatorChannel(context: Context, channelId: String, join: Boolean): ApiResult = request(context, "POST", "/api/v1/marketplace/channels/join", JSONObject().put("channel_id", channelId).put("join", join).toString())
    fun creatorChannelFeed(context: Context, channelId: String): ApiResult = request(context, "GET", "/api/v1/marketplace/channels/feed?channel_id=$channelId")
    fun createSocialPost(context: Context, body: String, mediaIds: org.json.JSONArray = org.json.JSONArray(), visibility: String = "public", locationName: String = "", latitude: Double? = null, longitude: Double? = null): ApiResult {
        val payload = JSONObject().put("body", body).put("media", mediaIds).put("visibility", visibility)
        if (locationName.isNotBlank()) payload.put("location_name", locationName)
        if (latitude != null && longitude != null) { payload.put("latitude", latitude); payload.put("longitude", longitude) }
        return request(context, "POST", "/api/v1/marketplace/social/posts", payload.toString())
    }
    fun uploadAndCreateSocialPost(context: Context, body: String, mediaUris: List<Uri>, visibility: String = "public", locationName: String = "", latitude: Double? = null, longitude: Double? = null): ApiResult {
        val ids = org.json.JSONArray()
        for (uri in mediaUris.take(10)) {
            val uploaded = uploadMediaResumable(context, uri, "general")
            if (!uploaded.ok) return uploaded
            val id = try { JSONObject(uploaded.body).getString("media_id") } catch (_: Exception) { return ApiResult(false, 500, "Invalid media upload response") }
            ids.put(id)
        }
        return createSocialPost(context, body, ids, visibility, locationName, latitude, longitude)
    }
    fun socialPosts(context: Context, ownerUserId: String? = null): ApiResult = request(context, "GET", "/api/v1/marketplace/social/posts" + (ownerUserId?.let { "?owner_user_id=$it" } ?: ""))
    fun viewSocialPost(context: Context, postId: String): ApiResult = request(context, "POST", "/api/v1/marketplace/social/posts/view", JSONObject().put("post_id", postId).toString())
    fun likeSocialPost(context: Context, postId: String, like: Boolean): ApiResult = request(context, "POST", "/api/v1/marketplace/social/posts/like", JSONObject().put("post_id", postId).put("like", like).toString())
    fun commentSocialPost(context: Context, postId: String, body: String): ApiResult = request(context, "POST", "/api/v1/marketplace/social/posts/comments", JSONObject().put("post_id", postId).put("body", body).toString())
    fun socialPostComments(context: Context, postId: String): ApiResult = request(context, "GET", "/api/v1/marketplace/social/posts/comments?post_id=$postId&limit=50")
    fun saveSocialPost(context: Context, postId: String, save: Boolean): ApiResult = request(context, "POST", "/api/v1/marketplace/social/posts/save", JSONObject().put("post_id", postId).put("save", save).toString())
    fun savedSocialPosts(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/social/posts/saved")
    fun shareSocialPost(context: Context, postId: String): ApiResult = request(context, "POST", "/api/v1/marketplace/social/posts/share", JSONObject().put("post_id", postId).toString())
    fun replySocialPostComment(context: Context, postId: String, parentCommentId: String, body: String): ApiResult = request(context, "POST", "/api/v1/marketplace/social/posts/comments/reply", JSONObject().put("post_id", postId).put("parent_comment_id", parentCommentId).put("body", body).toString())
    fun socialSearch(context: Context, query: String): ApiResult = request(context, "GET", "/api/v1/marketplace/social/search?q=${java.net.URLEncoder.encode(query, "UTF-8")}&limit=40")
    fun socialHashtagFeed(context: Context, tag: String): ApiResult = request(context, "GET", "/api/v1/marketplace/social/hashtags?tag=${java.net.URLEncoder.encode(tag, "UTF-8")}&limit=40")
    fun socialDiscover(context: Context, mode: String): ApiResult = request(context, "GET", "/api/v1/marketplace/social/discover?mode=${java.net.URLEncoder.encode(mode, "UTF-8")}&limit=40")
    fun socialInterests(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/social/interests")
    fun setSocialInterest(context: Context, category: String, enabled: Boolean): ApiResult = request(context, "POST", "/api/v1/marketplace/social/interests/set", JSONObject().put("category", category).put("enabled", enabled).toString())
    fun socialDailyChallenges(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/social/challenges/today")
    fun creatorProfile(context: Context, userId: String): ApiResult = request(context, "GET", "/api/v1/marketplace/social/creator-profile?user_id=$userId")
    fun updateCreatorProfile(context: Context, name: String, category: String, bio: String, website: String, contactEmail: String, isPublic: Boolean): ApiResult = request(context, "PUT", "/api/v1/marketplace/social/creator-profile", JSONObject().put("creator_name", name).put("category", category).put("creator_bio", bio).put("website_url", if (website.isBlank()) JSONObject.NULL else website).put("contact_email", if (contactEmail.isBlank()) JSONObject.NULL else contactEmail).put("is_public", isPublic).toString())
    fun setReelRemixPermission(context: Context, reelId: String, allow: Boolean): ApiResult = request(context, "POST", "/api/v1/marketplace/social/reels/remix-permission", JSONObject().put("reel_id", reelId).put("allow", allow).toString())
    fun createReelRemix(context: Context, sourceReelId: String, videoUrl: String, thumbnailUrl: String, caption: String, durationMs: Int): ApiResult = request(context, "POST", "/api/v1/marketplace/social/reels/remix", JSONObject().put("source_reel_id", sourceReelId).put("video_url", videoUrl).put("thumbnail_url", thumbnailUrl.ifBlank { JSONObject.NULL }).put("caption", caption).put("duration_ms", durationMs).put("visibility", "public").toString())
    fun uploadAndCreateReelRemix(context: Context, uri: Uri, sourceReelId: String, caption: String, durationMs: Int): ApiResult {
        val uploaded = uploadReelMedia(context, uri, "video")
        if (!uploaded.ok) return uploaded
        val data = try { JSONObject(uploaded.body) } catch (_: Exception) { return ApiResult(false, 500, "Invalid Reel upload response") }
        return createReelRemix(context, sourceReelId, data.optString("url"), "", caption, durationMs)
    }
    fun invitePostCollaborator(context: Context, postId: String, userId: String): ApiResult = request(context, "POST", "/api/v1/marketplace/social/collaborations/invite", JSONObject().put("post_id", postId).put("user_id", userId).toString())
    fun reviewPostCollaborator(context: Context, postId: String, accept: Boolean): ApiResult = request(context, "POST", "/api/v1/marketplace/social/collaborations/review", JSONObject().put("post_id", postId).put("accept", accept).toString())
    fun postCollaborations(context: Context, postId: String? = null): ApiResult = request(context, "GET", "/api/v1/marketplace/social/collaborations" + (postId?.let { "?post_id=$it" } ?: ""))
    fun savedCollections(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/social/collections")
    fun createSavedCollection(context: Context, name: String): ApiResult = request(context, "POST", "/api/v1/marketplace/social/collections", JSONObject().put("name", name).toString())
    fun setSavedCollectionItem(context: Context, collectionId: String, postId: String, add: Boolean): ApiResult = request(context, "POST", "/api/v1/marketplace/social/collections/items", JSONObject().put("collection_id", collectionId).put("post_id", postId).put("add", add).toString())
    fun setSavedCollectionReel(context: Context, collectionId: String, reelId: String, add: Boolean): ApiResult = request(context, "POST", "/api/v1/marketplace/social/collections/reels", JSONObject().put("collection_id", collectionId).put("reel_id", reelId).put("add", add).toString())
    fun savedCollectionFeed(context: Context, collectionId: String): ApiResult = request(context, "GET", "/api/v1/marketplace/social/collections/feed?collection_id=$collectionId")
    fun socialEvents(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/social/events")
    fun createSocialEvent(context: Context, title: String, description: String, location: String, startsAt: String, endsAt: String): ApiResult = request(context, "POST", "/api/v1/marketplace/social/events", JSONObject().put("title", title).put("description", description).put("location_name", location.ifBlank { JSONObject.NULL }).put("starts_at", startsAt).put("ends_at", endsAt).put("visibility", "public").toString())
    fun rsvpSocialEvent(context: Context, eventId: String, response: String): ApiResult = request(context, "POST", "/api/v1/marketplace/social/events/rsvp", JSONObject().put("event_id", eventId).put("response", response).toString())
    // V4.5.0: specialized communities, room moderation and video-to-video replies.
    fun socialCommunities(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/social/communities")
    fun createSocialCommunity(context: Context, category: String, slug: String, name: String, description: String, visibility: String = "public"): ApiResult = request(context, "POST", "/api/v1/marketplace/social/communities", JSONObject().put("category_code", category).put("slug", slug).put("name", name).put("description", description).put("visibility", visibility).toString())
    fun joinSocialCommunity(context: Context, communityId: String, join: Boolean): ApiResult = request(context, "POST", "/api/v1/marketplace/social/communities/join", JSONObject().put("community_id", communityId).put("join", join).toString())
    fun postSocialCommunity(context: Context, communityId: String, body: String): ApiResult = request(context, "POST", "/api/v1/marketplace/social/communities/posts", JSONObject().put("community_id", communityId).put("body", body).put("media", org.json.JSONArray()).toString())
    fun socialCommunityFeed(context: Context, communityId: String): ApiResult = request(context, "GET", "/api/v1/marketplace/social/communities/feed?community_id=$communityId&limit=50")
    fun socialAudioRooms(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/social/audio-rooms")
    fun createSocialAudioRoom(context: Context, title: String, topic: String, visibility: String = "public", communityId: String? = null): ApiResult { val p=JSONObject().put("title",title).put("topic",topic).put("visibility",visibility); if(!communityId.isNullOrBlank())p.put("community_id",communityId); return request(context,"POST","/api/v1/marketplace/social/audio-rooms",p.toString()) }
    fun joinSocialAudioRoom(context: Context, roomId: String, requestSpeaker: Boolean = false): ApiResult = request(context, "POST", "/api/v1/marketplace/social/audio-rooms/join", JSONObject().put("room_id",roomId).put("request_speaker",requestSpeaker).toString())
    fun promoteSocialAudioParticipant(context: Context, roomId: String, userId: String, role: String): ApiResult = request(context, "POST", "/api/v1/marketplace/social/audio-rooms/promote", JSONObject().put("room_id",roomId).put("user_id",userId).put("role",role).toString())
    fun linkVideoReply(context: Context, parentReelId: String, replyReelId: String): ApiResult = request(context, "POST", "/api/v1/marketplace/social/reels/video-replies", JSONObject().put("parent_reel_id",parentReelId).put("reply_reel_id",replyReelId).toString())
    fun videoReplies(context: Context, reelId: String): ApiResult = request(context, "GET", "/api/v1/marketplace/social/reels/video-replies?reel_id=$reelId")
    fun communityChannels(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/social/community-channels")
    fun createCommunityChannel(context: Context, name: String, description: String, postingMode: String = "admins"): ApiResult = request(context, "POST", "/api/v1/marketplace/social/community-channels", JSONObject().put("name", name).put("description", description).put("visibility", "public").put("posting_mode", postingMode).toString())
    fun joinCommunityChannel(context: Context, channelId: String, join: Boolean): ApiResult = request(context, "POST", "/api/v1/marketplace/social/community-channels/join", JSONObject().put("channel_id", channelId).put("join", join).toString())
    fun postCommunityChannel(context: Context, channelId: String, body: String): ApiResult = request(context, "POST", "/api/v1/marketplace/social/community-channels/posts", JSONObject().put("channel_id", channelId).put("body", body).put("media", org.json.JSONArray()).toString())
    fun communityChannelFeed(context: Context, channelId: String): ApiResult = request(context, "GET", "/api/v1/marketplace/social/community-channels/feed?channel_id=$channelId&limit=50")
    fun socialLives(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/social/live")
    fun createSocialLive(context: Context, title: String, description: String): ApiResult = request(context, "POST", "/api/v1/marketplace/social/live", JSONObject().put("title", title).put("description", description).put("visibility", "public").toString())
    fun startSocialLive(context: Context, liveId: String): ApiResult = request(context, "POST", "/api/v1/marketplace/social/live/start", JSONObject().put("live_id", liveId).toString())
    fun endSocialLive(context: Context, liveId: String): ApiResult = request(context, "POST", "/api/v1/marketplace/social/live/end", JSONObject().put("live_id", liveId).toString())
    fun joinSocialLive(context: Context, liveId: String, join: Boolean): ApiResult = request(context, "POST", "/api/v1/marketplace/social/live/join", JSONObject().put("live_id", liveId).put("join", join).toString())
    fun socialLiveComments(context: Context, liveId: String): ApiResult = request(context, "GET", "/api/v1/marketplace/social/live/comments?live_id=$liveId")
    fun sendSocialLiveComment(context: Context, liveId: String, body: String): ApiResult = request(context, "POST", "/api/v1/marketplace/social/live/comments", JSONObject().put("live_id", liveId).put("body", body).toString())
    fun socialMemories(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/social/memories")
    fun socialActivity(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/social/activity")
    fun socialMute(context: Context, userId: String, mute: Boolean): ApiResult = request(context, "POST", "/api/v1/marketplace/social/mutes", JSONObject().put("user_id", userId).put("mute", mute).toString())
    fun socialMutes(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/social/mutes")
    fun createSocialGroup(context: Context, name: String, memberIds: List<String>): ApiResult {
        val members = org.json.JSONArray(); memberIds.filter { it.isNotBlank() }.distinct().forEach { members.put(it) }
        return request(context, "POST", "/api/v1/marketplace/social/groups", JSONObject().put("name", name).put("member_user_ids", members).toString())
    }
    fun socialGroups(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/social/groups")
    fun sendSocialGroupMessage(context: Context, groupId: String, body: String): ApiResult = request(context, "POST", "/api/v1/marketplace/social/groups/messages", JSONObject().put("group_id", groupId).put("body", body).toString())
    fun socialGroupMessages(context: Context, groupId: String): ApiResult = request(context, "GET", "/api/v1/marketplace/social/groups/messages?group_id=$groupId&limit=100")
    fun startSocialDirectChat(context: Context, targetUserId: String): ApiResult = request(context, "POST", "/api/v1/marketplace/social/direct-chats", JSONObject().put("target_user_id", targetUserId).toString())
    fun socialDirectChats(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/social/direct-chats")
    fun sendSocialDirectMessage(context: Context, chatId: String, body: String): ApiResult = request(context, "POST", "/api/v1/marketplace/social/direct-chats/messages", JSONObject().put("chat_id", chatId).put("body", body).toString())
    fun socialDirectMessages(context: Context, chatId: String): ApiResult = request(context, "GET", "/api/v1/marketplace/social/direct-chats/messages?chat_id=$chatId&limit=100")
    fun createStory(context: Context, signedMediaUrl: String, mediaKind: String, caption: String = "", visibility: String = "public", allowReplies: Boolean = true): ApiResult = request(context, "POST", "/api/v1/marketplace/stories", JSONObject().put("media_url", signedMediaUrl).put("media_kind", mediaKind).put("caption", caption).put("visibility", visibility).put("allow_replies", allowReplies).toString())
    fun uploadAndCreateStory(context: Context, uri: Uri, mediaKind: String, caption: String = "", visibility: String = "public", allowReplies: Boolean = true): ApiResult {
        val uploaded = uploadMediaResumable(context, uri, "general")
        if (!uploaded.ok) return uploaded
        val mediaId = try { JSONObject(uploaded.body).getString("media_id") } catch (_: Exception) { return ApiResult(false, 500, "Invalid media upload response") }
        val signed = signMedia(context, mediaId, includeThumbnail = false)
        if (!signed.ok) return signed
        val url = try { JSONObject(signed.body).getString("download_url") } catch (_: Exception) { return ApiResult(false, 500, "Invalid signed media response") }
        return createStory(context, url, mediaKind, caption, visibility, allowReplies)
    }
    fun stories(context: Context, ownerUserId: String? = null): ApiResult = request(context, "GET", "/api/v1/marketplace/stories" + (ownerUserId?.let { "?owner_user_id=$it" } ?: ""))
    fun viewStory(context: Context, storyId: String): ApiResult = request(context, "POST", "/api/v1/marketplace/stories/view", JSONObject().put("story_id", storyId).toString())
    fun storyReplies(context: Context, storyId: String): ApiResult = request(context, "GET", "/api/v1/marketplace/stories/replies?story_id=$storyId")
    fun storyViewers(context: Context, storyId: String): ApiResult = request(context, "GET", "/api/v1/marketplace/stories/viewers?story_id=$storyId")
    fun replyToStory(context: Context, storyId: String, body: String): ApiResult = request(context, "POST", "/api/v1/marketplace/stories/reply", JSONObject().put("story_id", storyId).put("body", body).toString())
    fun createStoryPoll(context: Context, storyId: String, question: String, options: List<String>): ApiResult {
        val values = org.json.JSONArray(); options.forEach { values.put(it) }
        return request(context, "POST", "/api/v1/marketplace/stories/polls", JSONObject().put("story_id", storyId).put("question", question).put("options", values).toString())
    }
    fun storyPoll(context: Context, storyId: String): ApiResult = request(context, "GET", "/api/v1/marketplace/stories/polls?story_id=$storyId")
    fun voteStoryPoll(context: Context, pollId: String, optionId: String): ApiResult = request(context, "POST", "/api/v1/marketplace/stories/polls/vote", JSONObject().put("poll_id", pollId).put("option_id", optionId).toString())
    fun linkStoryProduct(context: Context, storyId: String, productId: String): ApiResult = request(context, "POST", "/api/v1/marketplace/stories/products", JSONObject().put("story_id", storyId).put("product_id", productId).toString())
    fun storyProducts(context: Context, storyId: String): ApiResult = request(context, "GET", "/api/v1/marketplace/stories/products?story_id=$storyId")
    fun reactToStory(context: Context, storyId: String, reaction: String, remove: Boolean = false): ApiResult = request(context, "POST", "/api/v1/marketplace/stories/reactions", JSONObject().put("story_id", storyId).put("reaction", reaction).put("remove", remove).toString())
    fun createStoryQuestion(context: Context, storyId: String, question: String): ApiResult = request(context, "POST", "/api/v1/marketplace/stories/questions", JSONObject().put("story_id", storyId).put("question", question).toString())
    fun storyQuestion(context: Context, storyId: String): ApiResult = request(context, "GET", "/api/v1/marketplace/stories/questions?story_id=$storyId")
    fun answerStoryQuestion(context: Context, questionId: String, answer: String): ApiResult = request(context, "POST", "/api/v1/marketplace/stories/questions/answer", JSONObject().put("question_id", questionId).put("answer", answer).toString())

    fun conversations(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/conversations/list")
    fun messages(context: Context, conversationId: String): ApiResult = request(context, "GET", "/api/v1/marketplace/conversations/messages?conversation_id=$conversationId")

    fun sendMessage(context: Context, conversationId: String, body: String, attachmentUrl: String? = null,
                    messageKind: String = "text", attachmentMime: String? = null, attachmentSize: Long? = null,
                    replyToMessageId: String? = null): ApiResult {
        val json = JSONObject().put("conversation_id", conversationId).put("body", body).put("message_kind", messageKind)
        if (!attachmentUrl.isNullOrBlank()) json.put("attachment_url", attachmentUrl)
        if (!attachmentMime.isNullOrBlank()) json.put("attachment_mime", attachmentMime)
        if (attachmentSize != null) json.put("attachment_size_bytes", attachmentSize)
        if (!replyToMessageId.isNullOrBlank()) json.put("reply_to_message_id", replyToMessageId)
        return request(context, "POST", "/api/v1/marketplace/conversations/messages", json.toString())
    }

    fun connectChat(context: Context, conversationId: String, listener: WebSocketListener): WebSocket? {
        restoreSession(context)
        val root = baseUrl(context)
        if (root.isBlank()) return null
        val wsRoot = root.replaceFirst("https://", "wss://").replaceFirst("http://", "ws://")
        val builder = Request.Builder().url("$wsRoot/api/v1/marketplace/conversations/$conversationId/ws")
            .header("User-Agent", "GLOBAL-SOUQ-Android")
        sessionCookie?.let { builder.header("Cookie", it) }
        return realtimeClient.newWebSocket(builder.build(), listener)
    }

    fun connectLive(context: Context, liveId: String, listener: WebSocketListener): WebSocket? {
        restoreSession(context)
        val root = baseUrl(context)
        if (root.isBlank()) return null
        val wsRoot = root.replaceFirst("https://", "wss://").replaceFirst("http://", "ws://")
        val builder = Request.Builder().url("$wsRoot/api/v1/marketplace/social/live/$liveId/ws")
            .header("User-Agent", "GLOBAL-SOUQ-Android")
        sessionCookie?.let { builder.header("Cookie", it) }
        return realtimeClient.newWebSocket(builder.build(), listener)
    }

    fun uploadChatMedia(context: Context, conversationId: String, uri: Uri): ApiResult = uploadAndAttachChatMedia(context, conversationId, uri)

    fun uploadChatMediaFile(context: Context, conversationId: String, file: File, mime: String): ApiResult =
        uploadAndAttachChatMedia(context, conversationId, Uri.fromFile(file), mime)

    private fun uploadAndAttachChatMedia(context: Context, conversationId: String, uri: Uri, declaredMime: String? = null): ApiResult {
        val mime = declaredMime ?: context.contentResolver.getType(uri) ?: return ApiResult(false, 415, "Unknown media type")
        val uploaded = uploadMediaResumable(context, uri, "chat", declaredMime = declaredMime)
        if (!uploaded.ok) return uploaded
        return try {
            val data = JSONObject(uploaded.body)
            val mediaId = data.getString("media_id")
            val attached = attachMedia(context, mediaId, "chat", conversationId)
            if (!attached.ok) return attached
            val kind = when { mime.startsWith("image/") -> "image"; mime.startsWith("video/") -> "video"; mime.startsWith("audio/") -> "audio"; else -> "file" }
            val canonical = "https://media.globalsouq.invalid/api/v1/marketplace/media/$mediaId"
            ApiResult(true, uploaded.status, JSONObject().put("media_id", mediaId).put("conversation_id", conversationId)
                .put("url", canonical).put("mime_type", mime).put("message_kind", kind)
                .put("size_bytes", data.optLong("stored_size_bytes")).toString())
        } catch (_: Exception) { ApiResult(false, 500, "Invalid resumable chat media response") }
    }

    fun downloadChatMedia(context: Context, mediaUrl: String, mime: String): File? {
        val root = baseUrl(context)
        val cookie = sessionCookie ?: return null
        return try {
            val requestUrl = if (mediaUrl.startsWith("https://media.globalsouq.invalid/api/v1/marketplace/media/")) {
                val mediaId = mediaUrl.substringAfterLast('/').substringBefore('?')
                val signed = signMedia(context, mediaId, includeThumbnail = false)
                if (!signed.ok) return null
                root + JSONObject(signed.body).getString("download_url")
            } else if (mediaUrl.startsWith("/api/v1/marketplace/conversations/media/")) root + mediaUrl else return null
            val request = Request.Builder().url(requestUrl).header("Cookie", cookie).get().build()
            realtimeClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val folder = File(context.cacheDir, "chat-media").apply { mkdirs() }
                val suffix = when { mime.startsWith("image/") -> ".img"; mime.startsWith("video/") -> ".mp4"; mime.startsWith("audio/") -> ".m4a"; mime == "application/pdf" -> ".pdf"; else -> ".bin" }
                val file = File(folder, "attachment_${System.currentTimeMillis()}$suffix")
                val body = response.body ?: return null
                if (body.contentLength() > 25L * 1024 * 1024) return null
                // Stream straight to disk with a hard cap: a large or lying
                // response can never fill the device's memory.
                var written = 0L
                val buf = ByteArray(64 * 1024)
                file.outputStream().use { out ->
                    val input = body.byteStream()
                    while (true) {
                        val n = input.read(buf)
                        if (n == -1) break
                        written += n
                        if (written > 25L * 1024 * 1024) {
                            out.close()
                            file.delete()
                            return null
                        }
                        out.write(buf, 0, n)
                    }
                }
                file
            }
        } catch (_: Exception) { null }
    }

    fun editMessage(context: Context, messageId: String, body: String): ApiResult = request(context, "POST", "/api/v1/marketplace/conversations/messages/edit", JSONObject().put("message_id", messageId).put("body", body).toString())
    fun deleteMessage(context: Context, messageId: String): ApiResult = request(context, "POST", "/api/v1/marketplace/conversations/messages/delete", JSONObject().put("message_id", messageId).toString())
    fun blockChatUser(context: Context, conversationId: String, targetUserId: String, blocked: Boolean): ApiResult = request(context, "POST", "/api/v1/marketplace/conversations/block", JSONObject().put("conversation_id", conversationId).put("target_user_id", targetUserId).put("blocked", blocked).toString())
    fun chatBlockStatus(context: Context, conversationId: String, targetUserId: String): ApiResult = request(context, "GET", "/api/v1/marketplace/conversations/block/status?conversation_id=$conversationId&target_user_id=$targetUserId")
    fun reportChatMessage(context: Context, conversationId: String, messageId: String, reason: String, description: String = ""): ApiResult = request(context, "POST", "/api/v1/marketplace/conversations/reports", JSONObject().put("conversation_id", conversationId).put("message_id", messageId).put("reason_code", reason).put("description", description).toString())
    fun reportTarget(context: Context, targetType: String, targetId: String, reason: String, description: String = ""): ApiResult = request(context, "POST", "/api/v1/marketplace/reports", JSONObject().put("target_type", targetType).put("target_id", targetId).put("reason_code", reason).put("description", description).toString())
    fun chatPresence(context: Context, conversationId: String): ApiResult = request(context, "GET", "/api/v1/marketplace/conversations/$conversationId/presence")
    fun notifications(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/notifications")
    fun markNotificationRead(context: Context, notificationId: String): ApiResult = request(context, "POST", "/api/v1/marketplace/notifications/read", JSONObject().put("notification_id", notificationId).toString())

    fun startConversation(context: Context, storeId: String, subject: String? = null): ApiResult {
        val json = JSONObject().put("store_id", storeId)
        if (!subject.isNullOrBlank()) json.put("subject", subject)
        return request(context, "POST", "/api/v1/marketplace/conversations", json.toString())
    }

    fun likeReel(context: Context, reelId: String, like: Boolean): ApiResult = request(
        context, "POST", "/api/v1/marketplace/reels/like", JSONObject().put("reel_id", reelId).put("like", like).toString()
    )
    fun viewReel(context: Context, reelId: String): ApiResult = request(
        context, "POST", "/api/v1/marketplace/reels/views", JSONObject().put("reel_id", reelId).toString()
    )
    fun commentReel(context: Context, reelId: String, body: String): ApiResult = request(
        context, "POST", "/api/v1/marketplace/reels/comments", JSONObject().put("reel_id", reelId).put("body", body).toString()
    )

    fun logout(context: Context): ApiResult {
        val result = request(context, "POST", "/api/v1/auth/logout", "{}")
        sessionCookie = null
        currentUserIdValue = null
        wipePersistedSession(context)
        return result
    }

    /**
     * Builds the Cookie header from every Set-Cookie line, like a browser would. getHeaderField()
     * returned only one line, so with two cookies (e.g. CSRF + session) the wrong one could be kept.
     * Cookies being deleted (empty value) are dropped; the last value wins for a repeated name.
     */
    internal fun cookieHeaderFrom(setCookieLines: List<String>): String? {
        val cookies = LinkedHashMap<String, String>()
        for (line in setCookieLines) {
            val pair = line.substringBefore(';').trim()
            val name = pair.substringBefore('=', "").trim()
            if (name.isEmpty()) continue
            if (pair.substringAfter('=').isEmpty()) cookies.remove(name) else cookies[name] = pair
        }
        return cookies.values.joinToString("; ").ifEmpty { null }
    }

    /** Fires when the server rejects the saved session (HTTP 401); the UI sends the person to LOGIN. */
    val sessionExpired = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /**
     * In-app account deletion (Google Play requirement, AUDIT_REPORT #6). The UI is ready; the server is not.
     * TODO(server): the backend has no account-deletion endpoint yet. When it exists (with re-authentication
     *  and whatever grace period the owner decides), call it here with request(...) and return its result.
     *  The settings screen already wipes the local session and returns to sign-in on success.
     */
    fun deleteAccount(@Suppress("UNUSED_PARAMETER") context: Context): ApiResult =
        ApiResult(false, 501, "Account deletion is not available on the server yet.")

    /** Wipes the in-memory session even when the server could not be reached. */
    fun clearLocalSession(context: Context? = null) {
        sessionCookie = null
        currentUserIdValue = null
        if (context != null) {
            wipePersistedSession(context)
            // The local database caches server data only, but it belongs to the signed-in
            // account: wipe it on sign-out so one account never sees another's cache.
            SouqLocalStore.clearAll(context)
        }
    }

    private fun readLimited(input: InputStream, maxBytes: Int = 25 * 1024 * 1024): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(32 * 1024)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > maxBytes) throw IllegalStateException("Downloaded attachment exceeds the 25 MiB limit")
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private fun request(context: Context, method: String, path: String, body: String? = null, captureCookie: Boolean = false, extraHeaders: Map<String, String> = emptyMap()): ApiResult {
        // GET calls are safe to repeat, so a dropped connection gets one automatic retry.
        val attempts = if (method == "GET") 2 else 1
        var last: ApiResult? = null
        repeat(attempts) { attempt ->
            val result = doRequest(context, method, path, body, captureCookie, extraHeaders)
            if (result.ok || result.status != 0 || attempt == attempts - 1) return result
            last = result
            try { Thread.sleep(300L) } catch (_: InterruptedException) { }
        }
        return last ?: doRequest(context, method, path, body, captureCookie, extraHeaders)
    }

    private fun doRequest(context: Context, method: String, path: String, body: String? = null, captureCookie: Boolean = false, extraHeaders: Map<String, String> = emptyMap()): ApiResult {
        restoreSession(context)
        val root = baseUrl(context)
        if (root.isBlank()) return ApiResult(false, 0, "Set the GLOBAL SOUQ API base URL first.")
        val sentCookie = if (extraHeaders.containsKey("X-GSQ-Appeal-Token")) null else sessionCookie
        return try {
            val connection = (URL(root + path).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                instanceFollowRedirects = false
                connectTimeout = 10000
                readTimeout = 15000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "GLOBAL-SOUQ-Android")
                sentCookie?.let { setRequestProperty("Cookie", it) }
                extraHeaders.forEach { (key, value) -> setRequestProperty(key, value) }
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }
            }
            if (captureCookie) {
                val setCookies = connection.headerFields.entries.filter { it.key.equals("Set-Cookie", ignoreCase = true) }.flatMap { it.value }
                cookieHeaderFrom(setCookies)?.let { sessionCookie = it }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (captureCookie && status in 200..299) try { currentUserIdValue = JSONObject(response).optString("user_id").takeIf { it.isNotBlank() } } catch (_: Exception) { }
            // Persist after the user id is parsed, so the saved session holds the new user, not the previous one.
            if (captureCookie) persistSession(context)
            // Only a 401 for the cookie still in use ends the session: a login with a wrong password,
            // an anonymous call, or a late reply to an older session must not sign the person out.
            if (status == 401 && !captureCookie && sentCookie != null && sentCookie == sessionCookie) {
                clearLocalSession(context)
                sessionExpired.tryEmit(Unit)
            }
            connection.disconnect()
            ApiResult(status in 200..299, status, response)
        } catch (error: Exception) {
            ApiResult(false, 0, error.message ?: "Network request failed")
        }
    }

    // GLOBAL SOUQ V4.6.0 domain APIs
    fun repairProviders(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/repair/providers")
    fun repairRequests(context: Context, storeId: String? = null): ApiResult = request(context, "GET", "/api/v1/marketplace/repair/requests" + (storeId?.let { "?store_id=$it" } ?: ""))
    fun createRepairRequest(context: Context, storeId: String, deviceType: String, faultCode: String, description: String, currency: String, brand: String = "", model: String = "", appointmentAt: String? = null): ApiResult {
        val payload = JSONObject().put("store_id", storeId).put("device_type", deviceType).put("fault_code", faultCode).put("fault_description", description).put("currency", currency.uppercase())
        if (brand.isNotBlank()) payload.put("device_brand", brand.trim())
        if (model.isNotBlank()) payload.put("device_model", model.trim())
        if (!appointmentAt.isNullOrBlank()) payload.put("appointment_at", appointmentAt.trim())
        return request(context, "POST", "/api/v1/marketplace/repair/requests", payload.toString())
    }
    fun updateRepairStatus(context: Context, requestId: String, status: String, note: String? = null, estimateMinMinor: Long? = null, estimateMaxMinor: Long? = null, customerApprovedEstimate: Boolean? = null): ApiResult { val p=JSONObject().put("request_id",requestId).put("status",status).put("note",note); if(estimateMinMinor!=null)p.put("estimate_min_minor",estimateMinMinor); if(estimateMaxMinor!=null)p.put("estimate_max_minor",estimateMaxMinor); if(customerApprovedEstimate!=null)p.put("customer_approved_estimate",customerApprovedEstimate); return request(context,"POST","/api/v1/marketplace/repair/requests/status",p.toString()) }
    fun usedListings(context: Context, category: String? = null): ApiResult = request(context, "GET", "/api/v1/marketplace/used" + (category?.let { "?category_code=$it" } ?: ""))
    fun createUsedListing(context: Context, title: String, category: String, condition: String, priceMinor: Long, currency: String, description: String = "", usageYears: Double? = null, manufactureYear: Int? = null, defects: org.json.JSONArray = org.json.JSONArray(), media: org.json.JSONArray = org.json.JSONArray()): ApiResult {
        val payload = JSONObject().put("title", title).put("description", description).put("category_code", category).put("condition_code", condition).put("price_minor", priceMinor).put("currency", currency.uppercase()).put("defects", defects).put("media", media)
        if (usageYears != null) payload.put("usage_years", usageYears)
        if (manufactureYear != null) payload.put("manufacture_year", manufactureYear)
        val created = request(context, "POST", "/api/v1/marketplace/used", payload.toString())
        if (!created.ok || media.length() == 0) return created
        val listingId = try { JSONObject(created.body).getString("id") } catch (_: Exception) { return ApiResult(false, 502, "Listing created but its media references could not be resolved") }
        for (index in 0 until media.length()) {
            val item = media.opt(index)
            val mediaId = when (item) { is String -> item; is JSONObject -> item.optString("media_id"); else -> "" }
            if (mediaId.isBlank()) continue
            val attached = attachMedia(context, mediaId, "used", listingId)
            if (!attached.ok) return ApiResult(false, attached.status, "Listing $listingId was created, but media $mediaId could not be attached: ${attached.body}")
        }
        return created
    }
    fun auctions(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/auctions")
    fun createAuction(context: Context, title: String, startingPriceMinor: Long, minIncrementMinor: Long, currency: String, startsAt: String, endsAt: String, productId: String? = null, usedListingId: String? = null, description: String = "", reservePriceMinor: Long? = null): ApiResult {
        val p = JSONObject().put("title", title).put("description", description).put("starting_price_minor", startingPriceMinor).put("min_increment_minor", minIncrementMinor).put("currency", currency.uppercase()).put("starts_at", startsAt).put("ends_at", endsAt)
        if (productId != null) p.put("product_id", productId)
        if (usedListingId != null) p.put("used_listing_id", usedListingId)
        if (reservePriceMinor != null) p.put("reserve_price_minor", reservePriceMinor)
        return request(context, "POST", "/api/v1/marketplace/auctions", p.toString())
    }
    fun bidAuction(context: Context, auctionId: String, amountMinor: Long, idempotencyKey: String): ApiResult = request(context, "POST", "/api/v1/marketplace/auctions/bids", JSONObject().put("auction_id",auctionId).put("amount_minor",amountMinor).put("idempotency_key",idempotencyKey).toString())
    fun shoppingAssistant(context: Context, query: String, budgetMinor: Long, currency: String): ApiResult = request(context, "GET", "/api/v1/marketplace/shopping-assistant/recommendations?query=${java.net.URLEncoder.encode(query, "UTF-8")}&budget_minor=$budgetMinor&currency=$currency")
    fun submitVerification(context: Context, type: String, evidence: JSONObject): ApiResult = request(context, "POST", "/api/v1/marketplace/trust/verification", JSONObject().put("verification_type",type).put("evidence",evidence).toString())
    fun submitTrustCase(context: Context, targetType: String, targetId: String, caseType: String, description: String): ApiResult = request(context, "POST", "/api/v1/marketplace/trust/cases", JSONObject().put("target_type",targetType).put("target_id",targetId).put("case_type",caseType).put("description",description).toString())
    fun digitalIdentityCard(context: Context, userId: String? = null): ApiResult = request(context, "GET", "/api/v1/marketplace/identity-card" + (userId?.let { "?user_id=$it" } ?: ""))
    fun dailyDigest(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/daily-digest")
    fun interestFollows(context: Context): ApiResult = request(context, "GET", "/api/v1/marketplace/interests/follows")
    fun followInterest(context: Context, targetType: String, targetId: String, follow: Boolean): ApiResult = request(context, "POST", "/api/v1/marketplace/interests/follows", JSONObject().put("target_type",targetType).put("target_id",targetId).put("follow",follow).toString())
    fun setLocationConsent(context: Context, enabled: Boolean): ApiResult = request(context, "POST", "/api/v1/marketplace/nearby/location-consent", JSONObject().put("enabled",enabled).toString())
    fun nearbyMap(context: Context, latitude: Double, longitude: Double, radiusMeters: Int = 10000): ApiResult = request(context, "POST", "/api/v1/marketplace/nearby/map", JSONObject().put("latitude",latitude).put("longitude",longitude).put("radius_meters",radiusMeters).toString())
    fun opportunities(context: Context, type: String? = null): ApiResult = request(context, "GET", "/api/v1/marketplace/opportunities" + (type?.let { "?opportunity_type=$it" } ?: ""))
    fun createOpportunity(context: Context, type: String, title: String, description: String, storeId: String? = null, targetUrl: String? = null): ApiResult { val p=JSONObject().put("opportunity_type",type).put("title",title).put("description",description); if(storeId!=null)p.put("store_id",storeId); if(targetUrl!=null)p.put("target_url",targetUrl); return request(context,"POST","/api/v1/marketplace/opportunities",p.toString()) }
}
