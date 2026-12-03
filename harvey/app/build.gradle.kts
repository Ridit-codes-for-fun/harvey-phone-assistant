import java.util.Properties
import java.io.FileInputStream

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) load(FileInputStream(f))
}

android {
    namespace = "com.harvey.assistant"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.harvey.assistant"
        minSdk = 29          // Android 10+ (Nord 2T ships Android 14, but keep some headroom)
        targetSdk = 34       // Android 14
        versionCode = 1
        versionName = "0.1.0"

        buildConfigField(
            "String",
            "GEMINI_API_KEY",
            "\"${localProps.getProperty("GEMINI_API_KEY", "")}\""
        )
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }

    // sherpa-onnx ships native .so libraries per ABI; the Nord 2T (Snapdragon) is arm64-v8a.
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
    ndkVersion = "26.1.10909125"
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.lifecycle:lifecycle-service:2.8.4")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")

    // HTTP client for the Gemini REST API
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.json:json:20240303")

    // sherpa-onnx Kotlin/JNI bindings for on-device KWS.
    // Published artifact id/version changes over time -- verify current coordinates at
    // https://k2-fsa.github.io/sherpa/onnx/kotlin-api/ before building. As of writing,
    // sherpa-onnx does not always publish to Maven Central for every release; if resolution
    // fails, follow docs/BUILD.md's fallback of pulling the .aar from the GitHub release
    // and placing it in app/libs/ as a flatDir dependency instead.
    implementation("com.k2fsa.sherpa.onnx:sherpa-onnx-android:1.10.30")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
