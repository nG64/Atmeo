plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Android-Bibliotheken für Robolectric (SDK 34 für die Tests, 35 als Standard ohne @Config)
// Zwei getrennte Konfigurationen, sonst nimmt Gradle bei zwei Versionen desselben Moduls nur die neueste.
val robolectricSdk34: Configuration by configurations.creating { isTransitive = false }
val robolectricSdk35: Configuration by configurations.creating { isTransitive = false }
val robolectricDir = layout.buildDirectory.dir("robolectric-jars")
val copyRobolectricJars by tasks.registering(Copy::class) {
    from(robolectricSdk34, robolectricSdk35)
    into(robolectricDir)
}

// „Was ist neu“: releases.json wird als Asset mitgeliefert (eine Quelle für GitHub-Releases und die App)
val whatsNewDir = layout.buildDirectory.dir("generated/whatsnew")
val copyWhatsNew by tasks.registering(Copy::class) {
    from(rootProject.file("releases/releases.json"))
    into(whatsNewDir)
}
tasks.named("preBuild") { dependsOn(copyWhatsNew) }

android {
    namespace = "health.athletedata.app"
    compileSdk = 36

    defaultConfig {
        // Paket-ID (der Code-Namespace bleibt health.athletedata.app)
        applicationId = "app.atmeo"
        minSdk = 26
        targetSdk = 36
        versionCode = 124
        versionName = "3.59.2"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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

    // Eine Variante: „github“ (APK von GitHub, lädt neue Versionen selbst von GitHub und lässt sie von Android installieren).
    // Der Name bleibt, damit Aufgaben und Pfade (z. B. assembleGithubRelease) gleich bleiben.
    flavorDimensions += "store"
    productFlavors {
        create("github") { dimension = "store" }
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
    sourceSets["main"].assets.srcDir(whatsNewDir)
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("roborazzi.test.record", "true")
            // Screenshot-Tests zeichnen große Bilder – 512 MB Standard reichen nicht immer
            it.maxHeapSize = "2g"
            // Robolectric lädt seine Android-Bibliothek nicht selbst aus dem Netz, sondern nimmt die von Gradle
            // (mit Wiederholungen und Cache in GitHub Actions) – siehe robolectricSdk34/35 unten.
            it.dependsOn(copyRobolectricJars)
            it.systemProperty("robolectric.offline", "true")
            it.systemProperty("robolectric.dependency.dir", robolectricDir.get().asFile.absolutePath)
        }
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
    // Nur für den Video-Test im Emulator (siehe .github/workflows/video.yml)
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    robolectricSdk34("org.robolectric:android-all-instrumented:14-robolectric-10818077-i7")
    robolectricSdk35("org.robolectric:android-all-instrumented:15-robolectric-12650502-i7")
}
