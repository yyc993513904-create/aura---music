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
        applicationId = "com.taka.aurora.drift"
        minSdk = 35
        targetSdk = 35
        versionCode = 14
        versionName = "2.0.13"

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

    val debugSpotifyClientId = ""
    val debugExperimentalSources = false
    buildTypes {
        debug {
            isDebuggable = false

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
    // Keep the release player and assets. Ship no debug commands or test fixtures.
    sourceSets["debug"].java.setSrcDirs(listOf("src/release/java"))
    sourceSets["main"].assets.setSrcDirs(listOf("src/main/assets","src/sky/assets"))
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    packaging { jniLibs.useLegacyPackaging = true }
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

// Never ship a player that will fail on entry to the nebula.
val checkTideKernel by tasks.registering {
    val kernel = layout.projectDirectory.file("src/main/jniLibs/arm64-v8a/libtide90.so")
    doLast {
        check(kernel.asFile.isFile && kernel.asFile.length() > 0) {
            "Missing libtide90.so. Set ANDROID_NDK_HOME and run bun tools/build-native.ts first."
        }
    }
}
tasks.named("preBuild") { dependsOn(checkTideKernel) }
