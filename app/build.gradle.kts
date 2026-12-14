plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "vn.dongho"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig { applicationId = "vn.dongho"; minSdk = 26; targetSdk = 36; versionCode = 8; versionName = "3.1" }
    signingConfigs { getByName("debug") { storeFile = file("k.jks"); storePassword = "android123"; keyAlias = "k"; keyPassword = "android123" } }
    buildFeatures { compose = true }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.11.01"))
    implementation("androidx.compose.material3:material3:1.5.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.13.0")
}
