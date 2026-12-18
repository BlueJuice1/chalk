import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Release signing comes from environment variables (CI) or keystore.properties (local).
// Neither is committed to the repository.
val keystoreProps = Properties().apply {
    val f = listOf(
        rootProject.file("keystore.properties"),
        File(System.getProperty("user.home"), "chalk-signing/keystore.properties"),
    ).firstOrNull { it.exists() }
    f?.inputStream()?.use { load(it) }
}
fun signingValue(env: String, prop: String): String? =
    System.getenv(env) ?: keystoreProps.getProperty(prop)

android {
    namespace = "app.chalk.timer"
    compileSdk = 35
    buildToolsVersion = "35.0.1"

    defaultConfig {
        applicationId = "app.chalk.timer"
        minSdk = 26
        targetSdk = 35
        versionCode = (System.getenv("CHALK_VERSION_CODE") ?: "1").toInt()
        versionName = System.getenv("CHALK_VERSION_NAME") ?: "1.0.0"
        buildConfigField("String", "REPO", "\"BlueJuice1/chalk\"")
    }

    signingConfigs {
        create("release") {
            val storePath = signingValue("CHALK_KEYSTORE_PATH", "storeFile")
            if (storePath != null) {
                storeFile = file(storePath)
                storePassword = signingValue("CHALK_KEYSTORE_PASSWORD", "storePassword")
                keyAlias = signingValue("CHALK_KEY_ALIAS", "keyAlias")
                keyPassword = signingValue("CHALK_KEY_PASSWORD", "keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // Sign local test builds with the release key too, so a GitHub release can update them.
            val release = signingConfigs.getByName("release")
            if (release.storeFile != null) signingConfig = release
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            val release = signingConfigs.getByName("release")
            if (release.storeFile != null) signingConfig = release
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Keep the build reproducible and free of Google Play dependency metadata.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    // Video mode: record yourself with the clock burned into the video. All on the phone, nothing uploaded.
    val camerax = "1.4.1"
    implementation("androidx.camera:camera-camera2:$camerax")
    implementation("androidx.camera:camera-lifecycle:$camerax")
    implementation("androidx.camera:camera-video:$camerax")
    implementation("androidx.camera:camera-view:$camerax")
    implementation("androidx.camera:camera-effects:$camerax")

    testImplementation("junit:junit:4.13.2")
}
