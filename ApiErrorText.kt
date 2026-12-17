package com.globalsouq.app

import org.json.JSONObject

/**
 * Text shown to the person when an API call fails (AUDIT_REPORT #14). Uses the server's JSON
 * error message when it sends one; otherwise a short message for the HTTP status in the UI
 * language. Raw bodies (HTML pages, stack traces, JSON dumps) are never shown.
 */
internal fun authApiErrorMessage(status: Int, body: String, language: String): String {
    val serverMessage = try {
        val root = JSONObject(body)
        listOfNotNull(root.optJSONObject("error")?.optString("message"), root.optString("message"), root.optString("detail"))
            // "detail" can be a list of validation errors; only short plain text is readable.
            .firstOrNull { it.isNotBlank() && it.length <= 300 && !it.trimStart().startsWith("[") && !it.trimStart().startsWith("{") }
    } catch (_: Exception) { null }
    val message = serverMessage ?: when {
        status == 0 -> uiText(language, "تعذر الاتصال بالخادم. تحقق من الإنترنت وحاول مجدداً.", "Could not reach the server. Check your connection and try again.", "پەیوەندی بە سێرڤەرەوە نەکرا. ئینتەرنێت بپشکنە و دووبارە هەوڵ بدەرەوە.")
        status == 401 -> uiText(language, "انتهت الجلسة. سجّل الدخول مجدداً.", "Your session has ended. Please sign in again.", "دانیشتنەکەت کۆتایی هات. دووبارە بچۆ ژوورەوە.")
        status == 403 -> uiText(language, "ليست لديك صلاحية لهذا الإجراء.", "You do not have permission to do this.", "مۆڵەتی ئەم کارەت نییە.")
        status == 404 -> uiText(language, "العنصر غير موجود أو لم يعد متاحاً.", "This item was not found or is no longer available.", "ئەم بابەتە نەدۆزرایەوە یان چیتر بەردەست نییە.")
        status == 409 -> uiText(language, "تعارض مع بيانات حالية. حدّث الصفحة وحاول مجدداً.", "This conflicts with existing data. Refresh and try again.", "لەگەڵ داتای ئێستا ناکۆکە. نوێی بکەرەوە و دووبارە هەوڵ بدەرەوە.")
        status == 413 -> uiText(language, "الملف أو البيانات أكبر من المسموح.", "The file or data is larger than allowed.", "پەڕگە یان داتاکە لە ڕێگەپێدراو گەورەترە.")
        status == 400 || status == 422 -> uiText(language, "بعض البيانات غير صحيحة. راجعها وحاول مجدداً.", "Some details are not valid. Please check them and try again.", "هەندێک زانیاری دروست نییە. پێداچوونەوە بکە و دووبارە هەوڵ بدەرەوە.")
        status == 429 -> uiText(language, "محاولات كثيرة. انتظر قليلاً ثم حاول مجدداً.", "Too many attempts. Please wait a moment and try again.", "هەوڵی زۆر. کەمێک چاوەڕێ بکە و دووبارە هەوڵ بدەرەوە.")
        status >= 500 -> uiText(language, "حدث خطأ في الخادم. حاول لاحقاً.", "Something went wrong on the server. Please try later.", "هەڵەیەک لە سێرڤەر ڕوویدا. دواتر هەوڵ بدەرەوە.")
        else -> uiText(language, "تعذر إكمال الطلب.", "The request could not be completed.", "داواکارییەکە تەواو نەکرا.")
    }
    return if (status > 0) "$message (HTTP $status)" else message
}

internal fun ApiClient.ApiResult.errorText(language: String): String = authApiErrorMessage(status, body, language)
