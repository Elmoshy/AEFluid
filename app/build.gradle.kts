plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.elmoshy.aefluid"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.elmoshy.aefluid"
        minSdk = 26
        targetSdk = 34
        versionCode = 100
        versionName = "1.0.0"
    }

    // The release key never lives in the repo. GitHub Actions decodes it from secrets and passes it in through
    // environment variables. Without them (a fork, a local build) the APK is signed with the debug key instead.
    signingConfigs {
        create("release") {
            val path = System.getenv("AEFLUID_KEYSTORE")
            if (path != null && file(path).exists()) {
                storeFile = file(path)
                storePassword = System.getenv("AEFLUID_STORE_PASSWORD")
                keyAlias = System.getenv("AEFLUID_KEY_ALIAS")
                keyPassword = System.getenv("AEFLUID_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            val release = signingConfigs.getByName("release")
            signingConfig = if (release.storeFile != null) release else signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
// Zero dependencies on purpose: pure Android SDK + OpenGL ES.
