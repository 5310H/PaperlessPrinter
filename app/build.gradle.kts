plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val playStoreSigning = listOf(
    "PLAY_UPLOAD_STORE_FILE",
    "PLAY_UPLOAD_STORE_PASSWORD",
    "PLAY_UPLOAD_KEY_ALIAS",
    "PLAY_UPLOAD_KEY_PASSWORD",
).associateWith { providers.environmentVariable(it).orNull }
val hasPlayStoreSigning = playStoreSigning.values.all { !it.isNullOrBlank() }

android {
    namespace = "com.trahreg.paperlessprinter"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.trahreg.paperlessprinter"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        buildConfig = true
    }

    if (hasPlayStoreSigning) {
        signingConfigs {
            create("playStore") {
                storeFile = file(playStoreSigning.getValue("PLAY_UPLOAD_STORE_FILE")!!)
                storePassword = playStoreSigning.getValue("PLAY_UPLOAD_STORE_PASSWORD")
                keyAlias = playStoreSigning.getValue("PLAY_UPLOAD_KEY_ALIAS")
                keyPassword = playStoreSigning.getValue("PLAY_UPLOAD_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("release") {
            if (hasPlayStoreSigning) signingConfig = signingConfigs.getByName("playStore")
        }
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
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    testImplementation("junit:junit:4.13.2")
}
