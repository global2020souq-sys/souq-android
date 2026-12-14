# GLOBAL SOUQ (Android)

سوق عالمي — تطبيق أندرويد للتجارة (Kotlin + Jetpack Compose، Material 3).

## البناء

البناء يتم تلقائياً عبر GitHub Actions عند كل رفع (push) إلى `main`، أو يدوياً من
تبويب **Actions → Build APK → Run workflow**.

1. ارفع كل ملفات هذا المشروع إلى المستودع بنفس البنية (المجلدات كما هي).
2. في إعدادات المستودع: **Settings → Secrets and variables → Actions → Variables**،
   أنشئ متغيراً باسم `GSQ_API_BASE_URL` وقيمته عنوان الخادم الحقيقي (HTTPS).
   بدونها يبني الـ APK على عنوان المحاكي `http://10.0.2.2:8000` مع تحذير.
3. بعد انتهاء البناء، نزّل الـ APK من **Artifacts** باسم `GLOBAL_SOUQ_apk_r<رقم التشغيل>`.
4. اسم ملف الـ APK نفسه يحمل الإصدار: `GLOBAL_SOUQ_v<versionName>_b<versionCode>.apk`.

## بناء محلي (اختياري)

```bash
./gradlew :app:assembleDebug -PGSQ_API_BASE_URL="https://your.api.host"
```

## البنية

| المسار | الوصف |
| --- | --- |
| `app/src/main/java/com/globalsouq/app/MainActivity.kt` | كل الشاشات (الرئيسية، الملف الشخصي، البحث، Reels، التجارة…) |
| `app/src/main/java/com/globalsouq/app/SouqCache.kt` | طبقة بيانات محلية (كاش ملفي للصفحة الرئيسية، يعمل دون اتصال) |
| `app/src/main/java/com/globalsouq/app/ApiClient.kt` | طبقة الشبكة (OkHttp + WebSocket + جلسة مشفّرة) |
| `SouqDesignSystem.kt` / `SouqPremium.kt` / `SouqLogo.kt` / `SouqIcons.kt` | نظام التصميم (أخضر زمردي + ذهبي) |
| `.github/workflows/build.yml` | بناء الـ APK على GitHub Actions |

## الإصدارات

سجل التغييرات في [CHANGELOG.md](CHANGELOG.md). الإصدار الحالي: **19.7 (versionCode 197)**.
