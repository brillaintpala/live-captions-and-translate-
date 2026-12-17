import java.io.File

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.voxlive.captions"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.voxlive.captions"
        minSdk = 26
        targetSdk = 35
        versionCode = 8
        versionName = "1.7.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    androidResources {
        localeFilters += listOf("en")
        noCompress += listOf("onnx", "bin", "ort", "tflite")
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a")
            isUniversalApk = false
        }
    }

    val keystorePath = System.getenv("VOXLIVE_KEYSTORE_PATH")
    val keystorePassword = System.getenv("VOXLIVE_KEYSTORE_PASSWORD")
    val keyAliasName = System.getenv("VOXLIVE_KEY_ALIAS")
    val keyPasswordValue = System.getenv("VOXLIVE_KEY_PASSWORD")
    val hasReleaseKeystore = !keystorePath.isNullOrBlank() &&
        File(keystorePath).exists() &&
        !keystorePassword.isNullOrBlank() &&
        !keyAliasName.isNullOrBlank() &&
        !keyPasswordValue.isNullOrBlank()

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = File(keystorePath!!)
                storePassword = keystorePassword
                keyAlias = keyAliasName
                keyPassword = keyPasswordValue
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/DEPENDENCIES"
        }
        jniLibs {
            pickFirsts += listOf(
                "lib/arm64-v8a/libjnidispatch.so",
                "lib/armeabi-v7a/libjnidispatch.so",
                "lib/x86/libjnidispatch.so",
                "lib/x86_64/libjnidispatch.so"
            )
        }
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs.nio)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)

    // Free on-device AI: Google ML Kit Translation (59 offline languages) & Language ID (100+ languages)
    implementation(libs.mlkit.translate)
    implementation(libs.mlkit.language.id)

    // Free offline streaming PCM ASR (enables zero-beep Mic + Android 10+ internal app audio capture)
    implementation(libs.vosk.android)
    implementation("net.java.dev.jna:jna:5.18.1@aar")

    // NewPipeExtractor (GPL-3.0) + OkHttp + Media3 ExoPlayer:
    // Direct YouTube/SoundCloud/PeerTube stream & caption extraction — NO screen capture or mic needed!
    implementation(libs.newpipe.extractor)
    implementation(libs.okhttp)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.ui)

    // Powerhouse Studio AI & Video Engine (downloaded into app/libs/ by CI):
    // - sherpa-onnx v1.13.8 (16KB page aligned, full espeak-ng dataDir + Supertonic-3): On-device Neural TTS
    // - ffmpeg-kit-full 8.1.9 LTS (16KB page aligned, SDK 35, LGPL): Trim non-lecture parts, mux AI dubs & extract audio
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.aar"))))
    implementation("com.arthenica:smart-exception-java:0.2.1")

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.org.json)

    debugImplementation(libs.androidx.ui.tooling)
}
