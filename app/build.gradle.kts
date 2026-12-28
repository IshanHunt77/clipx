plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.clipsave.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.ishanhunt77.clipx"
        minSdk = 29
        targetSdk = 36
        versionCode = System.getenv("CLIPX_VERSION_CODE")?.toInt() ?: 1
        versionName = System.getenv("CLIPX_VERSION_NAME") ?: "dev"
    }
    // The signing key lives outside the repo; CI gets it from GitHub secrets.
    val keystore = System.getenv("CLIPX_KEYSTORE")
    signingConfigs {
        if (keystore != null) create("release") {
            storeFile = file(keystore)
            storePassword = System.getenv("CLIPX_KEYSTORE_PASSWORD")
            keyAlias = "clipx"
            keyPassword = System.getenv("CLIPX_KEYSTORE_PASSWORD")
        }
    }
    buildTypes {
        release { signingConfig = signingConfigs.findByName("release") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    // One APK per CPU type: the bundled download engine is large.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = false
        }
    }
    // The engine runs its bundled binaries from disk, so they must be extracted on install.
    packaging { jniLibs.useLegacyPackaging = true }
}

dependencies {
    implementation("io.github.junkfood02.youtubedl-android:library:0.18.1")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    testImplementation("junit:junit:4.13.2")
}
