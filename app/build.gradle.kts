plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.pockethelper.local"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.pockethelper.local.v040"
        minSdk = 26
        targetSdk = 35
        versionCode = 5
        versionName = "0.4.0-ai"
    }

    // Keep Java and Kotlin bytecode targets aligned; Kotlin 2.x validates this.
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(17)
}
