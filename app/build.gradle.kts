plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}
android {
    namespace = "com.teasensei.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.teasensei.app"
        minSdk = 29
        targetSdk = 35
        versionCode = 8
        versionName = "1.4.3"
    }
    val signingPath = System.getenv("TEASENSEI_KEYSTORE")
    if (!signingPath.isNullOrBlank()) {
        signingConfigs.create("teaRelease") {
            storeFile = file(signingPath)
            storePassword = System.getenv("TEASENSEI_STORE_PASSWORD")
            keyAlias = System.getenv("TEASENSEI_KEY_ALIAS") ?: "teasensei"
            keyPassword = System.getenv("TEASENSEI_KEY_PASSWORD")
        }
        buildTypes.getByName("release").signingConfig = signingConfigs.getByName("teaRelease")
    }
    buildFeatures { compose = true; buildConfig = true }
    testOptions { unitTests.isIncludeAndroidResources = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.ui:ui:1.8.2")
    implementation("androidx.compose.foundation:foundation:1.8.2")
    implementation("androidx.compose.material3:material3:1.3.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.0")
    implementation("androidx.room:room-runtime:2.7.1")
    implementation("androidx.room:room-ktx:2.7.1")
    ksp("androidx.room:room-compiler:2.7.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
configurations.configureEach {
    resolutionStrategy.force(
        "org.jetbrains.kotlin:kotlin-stdlib-jdk8:2.1.0",
        "org.jetbrains.kotlin:kotlin-stdlib-jdk7:2.1.0",
        "androidx.core:core:1.16.0",
        "androidx.core:core-ktx:1.16.0",
        "androidx.compose.material:material-icons-core:1.7.8",
        "androidx.compose.material:material-ripple:1.8.2",
        "androidx.tracing:tracing:1.2.0", "androidx.profileinstaller:profileinstaller:1.4.1", "org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2", "org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.10.2", "org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2"
    )
}

