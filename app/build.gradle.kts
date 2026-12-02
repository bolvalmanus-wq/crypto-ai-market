plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.pockethelper.local"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.pockethelper.local.v030"
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "0.3.0-test"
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
