import java.util.Properties

plugins {
    id("com.android.application")
}

// Optional: keystore.properties next to this file (git-ignored) signs release builds.
// storeFile, storePassword, keyAlias, keyPassword
val keystoreProperties = rootProject.file("keystore.properties")
val hasKeystore = keystoreProperties.exists()
val keystore = Properties().apply {
    if (hasKeystore) keystoreProperties.inputStream().use { load(it) }
}

android {
    namespace = "com.github.smolvivek.uhf"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.github.smolvivek.uhf"
        minSdk = 21
        targetSdk = 34
        versionCode = 4
        versionName = "0.4.0"
    }

    signingConfigs {
        if (hasKeystore) {
            create("release") {
                storeFile = rootProject.file(keystore.getProperty("storeFile"))
                storePassword = keystore.getProperty("storePassword")
                keyAlias = keystore.getProperty("keyAlias")
                keyPassword = keystore.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (hasKeystore) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }

    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    // Playback only: ExoPlayer for HLS and MP4. YouTube and iframe sources use the WebView.
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")
}
