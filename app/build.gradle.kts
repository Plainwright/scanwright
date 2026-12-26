plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization)
}

// Release signing. The key never goes into git: Gradle reads where it is and its passwords from these Gradle
// properties or environment variables. Without PW_KEYSTORE_PATH, assembleRelease builds an unsigned APK, which is
// what contributors and F-Droid build from a clean checkout.
val releaseSigning = listOf("PW_KEYSTORE_PATH", "PW_KEYSTORE_PASS", "PW_KEY_ALIAS", "PW_KEY_PASS").associateWith {
    providers.gradleProperty(it).orElse(providers.environmentVariable(it)).orNull?.takeIf(String::isNotBlank)
}

android {
    namespace = "app.plainwright.scan"
    compileSdk = 36

    defaultConfig {
        // Never change the application ID after the first release.
        applicationId = "app.plainwright.scan"
        minSdk = 28 // Android 9
        targetSdk = 36 // Android 16
        // Raise versionCode by 1 for every release; versionName follows CHANGELOG.md.
        versionCode = 12
        versionName = "0.5.0"

        // Text recognition's native code is built for each kind of processor. Phones and tablets are ARM. The others, x86, are
        // Chromebooks and emulators, nearly all of which run ARM apps too, so they are left out to keep the APK small.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    packaging {
        dex {
            // Compressed in the APK: a download about half as big. The phone unpacks the code once, when it installs the app.
            useLegacyPackaging = true
        }
        jniLibs {
            // Keep the native libraries compressed in the APK: a much smaller download, unpacked once when installed.
            useLegacyPackaging = true
        }
    }

    androidResources {
        localeFilters += listOf("en")
    }

    // Leave out the list of libraries the build would otherwise add to the APK's signing block, encrypted with a key
    // only Google can read. F-Droid asks apps to turn it off.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    signingConfigs {
        val keystore = releaseSigning["PW_KEYSTORE_PATH"]
        if (keystore != null) {
            val missing = releaseSigning.filterValues { it == null }.keys
            if (missing.isNotEmpty()) {
                throw GradleException(
                    "PW_KEYSTORE_PATH is set, so release builds are signed, but these are missing: ${missing.joinToString()}"
                )
            }
            create("release") {
                storeFile = file(keystore)
                storePassword = releaseSigning["PW_KEYSTORE_PASS"]
                keyAlias = releaseSigning["PW_KEY_ALIAS"]
                keyPassword = releaseSigning["PW_KEY_PASS"]
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Unsigned unless the four PW_ settings above are given.
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    jvmToolchain(17)
}

ksp {
    // Keep every database version's layout in git, so later versions can move scans forward safely.
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(project(":common"))

    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    // The list of scans inside a backup file.
    implementation(libs.kotlinx.serialization.json)
    ksp(libs.androidx.room.compiler)
    // CameraX only: no Google Play services, no ML Kit.
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
    // Text recognition: Tesseract and Leptonica, built for Android. Runs on the phone with the English model bundled
    // in assets/tessdata; it asks for no permissions and never downloads anything.
    implementation(libs.tesseract4android)
    // Reading QR codes and barcodes: ZXing, plain Java with no permissions of its own.
    implementation(libs.zxing.core)

    testImplementation(libs.junit)
}
