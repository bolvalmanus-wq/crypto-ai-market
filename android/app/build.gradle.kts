plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.pocketcandle.ai"
    compileSdk = 35
    defaultConfig {
        // Separate package avoids INSTALL_FAILED_UPDATE_INCOMPATIBLE when V1's
        // ephemeral GitHub Actions debug key differs from this build's key.
        applicationId = "com.pocketcandle.ai.v2"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "2.0.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
