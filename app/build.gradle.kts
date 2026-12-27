
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.aistudiopro.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.aistudiopro.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "0.6.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("com.squareup:gifencoder:0.10.1")
    // Bundled on-device image-labeling model; no paid API key or image upload.
    implementation("com.google.mlkit:image-labeling:17.0.9")
}
