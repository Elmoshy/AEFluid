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
        versionCode = 10
        versionName = "0.7.0"
    }

    // One fixed key for every build, so a new APK installs over the old one and keeps your saved presets.
    // Hobby-grade on purpose (password is in the repo). Move it to GitHub Secrets before any store release.
    signingConfigs {
        create("release") {
            storeFile = file("aefluid.keystore")
            storePassword = "aefluid123"
            keyAlias = "aefluid"
            keyPassword = "aefluid123"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
// Zero dependencies on purpose: pure Android SDK + OpenGL ES.
