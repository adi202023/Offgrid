plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.novarise.offgridstudio"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.novarise.offgridstudio"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    // One APK per phone CPU, so each carries one copy of the native engines: arm64-v8a for phones of the last
    // ~6 years (Offgrid-Studio.apk), armeabi-v7a for older 32-bit phones (Offgrid-Studio-32bit.apk). One build makes both.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = false
        }
    }

    // The speech models (assets/models/*.onnx) are left compressed in the APK: sherpa-onnx reads them into memory
    // either way, so compressing them saves ~35 MB of download and storage at the cost of a moment's unpacking.
    packaging {
        // sherpa-onnx's JNI library needs only onnxruntime; its C and C++ API libraries are for other apps
        jniLibs.excludes += listOf("**/libsherpa-onnx-c-api.so", "**/libsherpa-onnx-cxx-api.so")
        // Native libraries compressed in the APK (unpacked once at install) — roughly halves their share of the download
        jniLibs.useLegacyPackaging = true
    }

    buildTypes {
        release {
            // R8: drops the parts of Compose, CameraX, ML Kit etc. that the app never calls (rules in proguard-rules.pro)
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.all { t ->
            // optional: a raw recording from a real phone, for PhoneRecordingTest
            listOf("mic.pcm", "mic.order", "mic.times").forEach { k -> (project.findProperty(k) as String?)?.let { t.systemProperty(k, it) } }
            t.testLogging { showStandardStreams = true }
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.03")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.navigation:navigation-compose:2.8.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.fragment:fragment-ktx:1.8.3")
    implementation("androidx.biometric:biometric:1.1.0")

    val camerax = "1.3.4"
    implementation("androidx.camera:camera-core:$camerax")
    implementation("androidx.camera:camera-camera2:$camerax")
    implementation("androidx.camera:camera-lifecycle:$camerax")
    implementation("androidx.camera:camera-view:$camerax")

    // On-device text reading: models are bundled inside the APK, no download, no internet
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("com.google.mlkit:text-recognition-devanagari:16.0.1")
    // Kannada text: ML Kit has no Kannada model, Tesseract does (kan.traineddata ships in assets/tessdata)
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.8.0")

    // Offline speech in English, Hindi and Kannada with models inside the APK (assets/models): sherpa-onnx, Apache-2.0
    implementation(files("libs/sherpa-onnx-2.0.4.aar"))
    // signs the copy made by "Install as separate app" (com.android.apksig from the SDK build-tools)
    implementation(files("libs/apksig.jar"))

    // draws the QR code of a published page, offline (Apache-2.0)
    implementation("com.google.zxing:core:3.5.3")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.8.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
