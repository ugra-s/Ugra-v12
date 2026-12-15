plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.gif2sticker.app"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.ugra.gifstudio12"
        minSdk = 33
        ndk { abiFilters += "arm64-v8a" }
        targetSdk = 34
        versionCode = 37
        versionName = "28.7-release-preview"
    }
    signingConfigs {
        getByName("debug") {
            val explicitKey = System.getenv("UGRA_SIGNING_KEY_PATH")
            if (!explicitKey.isNullOrBlank()) {
                storeFile = file(explicitKey)
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }
    buildTypes {
        getByName("release") {
            isDebuggable = false
            // Retain the installed certificate for in-place upgrades during testing.
            signingConfig = signingConfigs.getByName("debug")
            // Keep optimization unchanged to isolate the release-build change.
            isMinifyEnabled = false
            isShrinkResources = false
        }
    }
    packaging { jniLibs { useLegacyPackaging = true; keepDebugSymbols += "**/libgifffmpeg.so" } }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.11.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("io.github.kyant0:backdrop:1.0.6")
    implementation("io.github.kyant0:shapes:1.2.0")
}
