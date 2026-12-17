import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

fun localProp(key: String, envKey: String): String =
    localProps.getProperty(key)?.trim()?.takeIf { it.isNotEmpty() }
        ?: System.getenv(envKey)?.trim()?.takeIf { it.isNotEmpty() }
        ?: ""

android {
    namespace = "com.taka.auravinyl"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.taka.auravinyl"
        minSdk = 35
        targetSdk = 35
        versionCode = 13
        versionName = "1.2.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters.add("arm64-v8a") }
    }

    val releaseKeystore = rootProject.file("keystore/aura-release.jks")
    val releaseStorePass = localProp("aura.storePassword", "AURA_STORE_PASS")
    val releaseKeyAlias = localProp("aura.keyAlias", "AURA_KEY_ALIAS")
    val releaseKeyPass = localProp("aura.keyPassword", "AURA_KEY_PASS")
    val hasLocalReleaseSigning =
        releaseKeystore.exists() && releaseStorePass.isNotEmpty() && releaseKeyAlias.isNotEmpty() && releaseKeyPass.isNotEmpty()

    signingConfigs {
        if (hasLocalReleaseSigning) {
            create("release") {
                storeFile = releaseKeystore
                storePassword = releaseStorePass
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPass
            }
        }
    }

    val debugSpotifyClientId = localProp("aura.spotifyClientId", "AURA_SPOTIFY_CLIENT_ID")
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")

    val debugExperimentalSources = localProp("aura.experimentalSources", "AURA_EXPERIMENTAL_SOURCES")
        .equals("true", ignoreCase = true)

    buildTypes {
        debug {
            buildConfigField("String", "DEFAULT_SPOTIFY_CLIENT_ID", "\"$debugSpotifyClientId\"")
            buildConfigField("boolean", "ENABLE_EXPERIMENTAL_SOURCES", debugExperimentalSources.toString())
        }
        release {
            buildConfigField("String", "DEFAULT_SPOTIFY_CLIENT_ID", "\"\"")
            buildConfigField("boolean", "ENABLE_EXPERIMENTAL_SOURCES", "false")
            isMinifyEnabled = false
            if (hasLocalReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(platform(libs.spatial.bom))
    implementation(libs.spatial.core)
    implementation(libs.spatial.ui.platform)
    implementation(libs.spatial.ui.foundation)
    implementation(libs.spatial.ui.design)
    implementation(libs.spatial.ui.sense)
    implementation(libs.spatial.ui.tracking)
    debugImplementation(libs.androidx.ui.tooling)
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.appcompat)
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("com.google.zxing:core:3.5.3")
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    debugImplementation(libs.androidx.ui.tooling.preview)
}

configurations.all {
    resolutionStrategy {
        exclude("androidx.compose.ui", "ui")
        exclude("androidx.compose.ui", "ui-graphics")
        exclude("androidx.compose.ui", "ui-text")
        exclude("androidx.compose.foundation", "foundation")
    }
}
