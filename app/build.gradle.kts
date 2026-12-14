plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.services)
}

android {
    namespace = "online.hamgap.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "online.hamgap.app"
        minSdk = 24
        targetSdk = 35
        versionCode = 16
        versionName = "2.4"

        // فقط زبان‌های خود اپ؛ ترجمه‌های کتابخانه‌ها حذف می‌شوند.
        resourceConfigurations += listOf("fa", "en")
    }

    signingConfigs {
        create("ci") {
            storeFile = file("../ci/hamgap-ci.p12")
            storeType = "PKCS12"
            storePassword = "hamgapci"
            keyAlias = "hamgap-ci"
            keyPassword = "hamgapci"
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

    implementation(libs.coil.compose)
    implementation(libs.kotlinx.coroutines.play.services)

    // ساخت کد QR پروفایل؛ فقط بخش رمزگذاری، بدون دوربین.
    implementation(libs.zxing.core)

    debugImplementation(libs.androidx.ui.tooling)
}
