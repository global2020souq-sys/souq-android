plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// API base URL: set -PGSQ_API_BASE_URL=https://... for a real server. When it is
// not set the build defaults to a local server on the same device (Termux:
// http://127.0.0.1:8000), which the app's debug network config allows and which
// the user can change at runtime from Settings -> About -> Server connection.
val configuredApiBaseUrl = providers.gradleProperty("GSQ_API_BASE_URL").orElse("http://127.0.0.1:8000").get()
    .replace("\\", "\\\\").replace("\"", "\\\"")
// Public pages set per build (no legal text lives in the app), e.g. -PGSQ_PRIVACY_POLICY_URL=https://...
fun publicPageUrl(name: String) = providers.gradleProperty(name).orElse("").get()
    .replace("\\", "\\\\").replace("\"", "\\\"")

android {
    namespace = "com.globalsouq.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.globalsouq.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 208
        versionName = "20.8"
        buildConfigField("String", "API_BASE_URL", "\"$configuredApiBaseUrl\"")
        buildConfigField("String", "PRIVACY_POLICY_URL", "\"${publicPageUrl("GSQ_PRIVACY_POLICY_URL")}\"") // AUDIT_REPORT #7
        buildConfigField("String", "ACCOUNT_DELETION_URL", "\"${publicPageUrl("GSQ_ACCOUNT_DELETION_URL")}\"") // AUDIT_REPORT #6 (web deletion page required by Play)
    }
    applicationVariants.all {
        outputs.all {
            val outputImpl = this as com.android.build.gradle.internal.api.BaseVariantOutputImpl
            outputImpl.outputFileName = "GLOBAL_SOUQ_v${versionName}_b${versionCode}.apk"
        }
    }
    signingConfigs {
        // Debug-only key with Android's well-known default passwords. Never hand a debug APK
        // to users: anyone with this key can sign an "update" for it. Releases use the
        // separate release key (AUDIT_REPORT #4/#16).
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        // Release key comes only from environment variables (CI secrets or the local shell).
        // No keystore, alias or password is ever written to the project (AUDIT_REPORT #4).
        val releaseStoreFile = System.getenv("GSQ_RELEASE_STORE_FILE")
        if (!releaseStoreFile.isNullOrBlank()) create("release") {
            storeFile = file(releaseStoreFile)
            storePassword = System.getenv("GSQ_RELEASE_STORE_PASSWORD")
            keyAlias = System.getenv("GSQ_RELEASE_KEY_ALIAS")
            keyPassword = System.getenv("GSQ_RELEASE_KEY_PASSWORD")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Without the GSQ_RELEASE_* variables the release output is unsigned (fine for a local check,
            // not uploadable to Google Play).
            signingConfig = signingConfigs.findByName("release")
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

// AUDIT_REPORT #17: a release build must point at a real HTTPS API. Without this check a missing
// GSQ_API_BASE_URL silently produced an APK that only works against the emulator host.
val releaseApiBaseUrl = configuredApiBaseUrl
tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    doFirst {
        check(releaseApiBaseUrl.startsWith("https://")) {
            "Release builds need the production API: pass -PGSQ_API_BASE_URL=https://<api host> (got \"$releaseApiBaseUrl\")."
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // shortcut: alpha release, and EncryptedSharedPreferences is deprecated upstream. Kept on purpose
    // (AUDIT_REPORT #19): the session and delivery address depend on it. Upgrade path when it is replaced:
    // Android Keystore + DataStore, with a one-time migration of gsq_session.
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    // Test-only (AUDIT_REPORT #28, approved): real org.json on the JVM, a local HTTP server, and an Android runtime.
    testImplementation("org.json:json:20240303")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("org.robolectric:robolectric:4.16.1")
}
