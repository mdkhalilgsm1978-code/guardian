plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.google.services)
}

android {
    namespace = "com.guardian.parental"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.guardian.parental"
        minSdk = 26
        targetSdk = 35
        versionCode = 15
        versionName = "1.7.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    // Release signing: uses a real keystore when KEYSTORE_PATH/KEYSTORE_PASSWORD/
    // KEY_ALIAS/KEY_PASSWORD are provided (CI secrets); otherwise falls back to
    // the debug key so `assembleRelease` still produces an installable APK for
    // testing. Never ship the debug-signed build to Google Play.
    val keystorePath = System.getenv("KEYSTORE_PATH")
    signingConfigs {
        if (!keystorePath.isNullOrBlank()) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS") ?: "upload"
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            // R8 shrink + obfuscate (v1.4.0). Conservative keeps live in
            // proguard-rules.pro + core/consumer-rules.pro (Firebase,
            // Hilt, WebRTC, Compose, Room). NOTE: the first R8 build
            // must be smoke-tested on a phone (login, pairing, call,
            // folder) before trusting it — see CHANGELOG 1.4.0.
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = if (!keystorePath.isNullOrBlank()) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    lint { abortOnError = false; checkReleaseBuilds = false }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.hilt.android)
    implementation(libs.androidx.hilt.navigation.compose)
    ksp(libs.hilt.compiler)
    testImplementation(libs.junit)
}
