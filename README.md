# سوق عالمي (GLOBAL SOUQ) — أندرويد

تطبيق أندرويد للتجارة (Kotlin + Jetpack Compose، Material 3) بهوية بنفسجية ليلية.

## البناء عبر GitHub Actions

1. ارفع كل ملفات المشروع إلى المستودع **بنفس البنية** (المجلدات كما هي):
   `app/…` و `.github/workflows/build.yml` وملفات الجذر.
2. إعدادات المستودع ← **Settings → Secrets and variables → Actions → Variables**:
   أنشئ متغير `GSQ_API_BASE_URL` بقيمة عنوان خادمك (يجب أن يبدأ بـ https).
   **بدون هذا المتغير يفشل البناء عمداً** حتى لا يُبنى تطبيق لا يستطيع الاتصال بأي خادم.
3. البناء يشتغل تلقائياً مع كل رفع إلى `main`، أو يدوياً من **Actions → Build APK → Run workflow**.
4. نزّل الـ APK من **Artifacts** (اسمه فريد لكل تشغيل). ملف الـ APK نفسه اسمه
   `GLOBAL_SOUQ_v19.6_b196.apk` فلا يختلط تنزيل قديم بجديد.

## بناء محلي (اختياري)

```bash
./gradlew :app:assembleDebug -PGSQ_API_BASE_URL="https://your.api.host"
```

## البنية

| المسار | الوصف |
| --- | --- |
| `app/src/main/java/com/globalsouq/app/` | شاشات التطبيق (كل شاشة بملفها) |
| `MainActivity.kt` | نقطة الدخول، الثيم البنفسجي (فاتح/داكن)، شاشات الإعدادات الفرعية |
| `MarketShell.kt` | هيكل التنقل (الرئيسية، المتاجر، المحادثات، الملف الشخصي، الإعدادات) |
| `WelcomeScreen.kt` / `AuthScreen.kt` / `ForgotPasswordScreen.kt` | الترحيب وتسجيل الدخول وإنشاء الحساب |
| `SouqDesignSystem.kt` / `SouqPremium.kt` / `SouqLogo.kt` / `SouqIcons.kt` | نظام التصميم البنفسجي |
| `app/src/main/res/drawable/ic_launcher.xml` | أيقونة التطبيق |
| `.github/workflows/build.yml` | بناء الـ APK على GitHub Actions |

## ملاحظات

- الريلزات حُذفت من التطبيق (تحتاج خادم فيديو حقيقي). تدفقات الفيديو الأخرى باقية.
- الدخول الاجتماعي (Google/Facebook) غير موجود — يحتاج دعم من الخادم.
- سجل التغييرات في [CHANGELOG.md](CHANGELOG.md). الإصدار الحالي: **19.6 (versionCode 196)**.
