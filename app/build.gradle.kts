plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.midotheeng.gambit"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.midotheeng.gambit"
        minSdk = 28
        targetSdk = 35
        versionCode = 5
        versionName = "1.4"
        // Stockfish is shipped for 64-bit ARM phones/tablets only
        ndk { abiFilters += listOf("arm64-v8a") }
    }

    signingConfigs {
        create("gambit") {
            storeFile = file("gambit.keystore")
            storePassword = "gambit1234"
            keyAlias = "gambit"
            keyPassword = "gambit1234"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("gambit")
        }
        debug {
            signingConfig = signingConfigs.getByName("gambit")
        }
    }

    // The engine binary must be extracted to disk so it can be executed
    packaging {
        jniLibs { useLegacyPackaging = true }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
}
