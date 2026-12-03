plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "health.athletedata.app"
    compileSdk = 35

    defaultConfig {
        // Paket-ID im Play Store (der Code-Namespace bleibt health.athletedata.app)
        applicationId = "app.atmeo"
        minSdk = 26
        targetSdk = 35
        versionCode = 59
        versionName = "3.20.0"
    }

    // Fester Signier-Schlüssel aus Umgebungsvariablen (GitHub-Secrets bzw. lokal) – liegt nie im Repository.
    val keystore = System.getenv("ATMEO_KEYSTORE")?.let { file(it) }?.takeIf { it.exists() }
    signingConfigs {
        if (keystore != null) create("atmeo") {
            storeFile = keystore
            storePassword = System.getenv("ATMEO_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("ATMEO_KEY_ALIAS") ?: "atmeo"
            keyPassword = System.getenv("ATMEO_KEY_PASSWORD") ?: System.getenv("ATMEO_KEYSTORE_PASSWORD")
        }
    }

    buildTypes {
        release {
            // R8: ungenutzten Bibliotheks-Code und -Ressourcen entfernen (kleinere, schnellere App)
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Mit dem atmeo-Schlüssel, falls vorhanden – sonst Debug-Key (nur für lokale Tests).
            signingConfig = signingConfigs.findByName("atmeo") ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { it.systemProperty("roborazzi.test.record", "true") }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.profileinstaller:profileinstaller:1.3.1")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.glance:glance-material3:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.26.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.26.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
