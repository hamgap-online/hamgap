import java.util.Base64
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.services)
}

// ---- نسخه ----
// عدد پایه از version.properties می‌آید و ورک‌فلو شماره‌ی اجرای خودش را روی آن می‌گذارد،
// پس versionCode هر بیلد یکی بالاتر می‌رود و اپ می‌تواند نسخه‌ی تازه را تشخیص بدهد.
val versionProps = Properties().apply {
    val propsFile = rootProject.file("version.properties")
    if (propsFile.exists()) propsFile.inputStream().use { load(it) }
}
val baseVersionCode = (versionProps.getProperty("versionCode") ?: "19").trim().toIntOrNull() ?: 19
val baseVersionName = (versionProps.getProperty("versionName") ?: "2.7").trim()
val buildNumber = System.getenv("HAMGAP_BUILD_NUMBER")?.trim()?.toIntOrNull() ?: 0
val appVersionCode = baseVersionCode + buildNumber
val appVersionName = if (buildNumber > 0) "$baseVersionName.$buildNumber" else baseVersionName

fun envOr(name: String, fallback: String): String =
    System.getenv(name)?.takeIf { it.isNotBlank() } ?: fallback

// ---- کلید امضا ----
// کلید باید همان کلید قبلی بماند وگرنه اندروید آپدیت را رد می‌کند. اگر فایل در مخزن
// نبود، از سکرت گیت‌هاب (base64) خوانده و در پوشه‌ی build نوشته می‌شود.
val signingKeyFile: File = run {
    val inRepo = file("../ci/hamgap-ci.p12")
    val fromSecret = System.getenv("HAMGAP_KEYSTORE_BASE64")
    if (inRepo.exists()) {
        inRepo
    } else if (!fromSecret.isNullOrBlank()) {
        val target = layout.buildDirectory.file("keys/hamgap-ci.p12").get().asFile
        target.parentFile.mkdirs()
        target.writeBytes(Base64.getDecoder().decode(fromSecret.trim()))
        target
    } else {
        inRepo
    }
}

android {
    namespace = "online.hamgap.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "online.hamgap.app"
        minSdk = 24
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName

        // فقط زبان‌های خود اپ؛ ترجمه‌های کتابخانه‌ها حذف می‌شوند.
        resourceConfigurations += listOf("fa", "en")
    }

    signingConfigs {
        create("ci") {
            storeFile = signingKeyFile
            storeType = "PKCS12"
            storePassword = envOr("HAMGAP_STORE_PASSWORD", "hamgapci")
            keyAlias = envOr("HAMGAP_KEY_ALIAS", "hamgap-ci")
            keyPassword = envOr("HAMGAP_KEY_PASSWORD", "hamgapci")
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("ci")
        }
        release {
            // R8 کد و منابع بی‌استفاده را حذف می‌کند: APK چند برابر سبک‌تر و اجرا سریع‌تر.
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("ci")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources.excludes += setOf(
            "/META-INF/{AL2.0,LGPL2.1}",
            "/META-INF/*.version",
            "/META-INF/DEPENDENCIES",
            "/META-INF/LICENSE*",
            "/META-INF/NOTICE*",
            "DebugProbesKt.bin",
            "kotlin-tooling-metadata.json"
        )
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.messaging)

    implementation(libs.coil.compose)
    implementation(libs.kotlinx.coroutines.play.services)

    // ساخت کد QR پروفایل؛ فقط بخش رمزگذاری، بدون دوربین.
    implementation(libs.zxing.core)

    debugImplementation(libs.androidx.ui.tooling)
}
