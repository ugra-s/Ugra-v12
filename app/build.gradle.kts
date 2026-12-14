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
        versionCode = 29
        versionName = "2.0-debug"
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
    packaging { jniLibs { useLegacyPackaging = true; keepDebugSymbols += "**/libgifffmpeg.so" } }
    buildFeatures { compose = true }
    testOptions.unitTests.isIncludeAndroidResources = true
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    testImplementation(platform("androidx.compose:compose-bom:2025.11.00"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16")
    implementation(platform("androidx.compose:compose-bom:2025.11.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("io.github.kyant0:backdrop:1.0.6")
    implementation("io.github.kyant0:shapes:1.2.0")
}
