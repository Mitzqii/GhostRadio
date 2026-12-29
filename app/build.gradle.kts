plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.mitz.ghostradio"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.mitz.ghostradio"
        minSdk = 29
        targetSdk = 34
        versionCode = 11
        versionName = "1.4.1"
    }

    // Chave fixa compartilhada (a mesma do HEX·CORE): cada build novo atualiza por cima.
    signingConfigs {
        create("hex") {
            storeFile = file("hexcore.keystore")
            storePassword = "hexcore7k"
            keyAlias = "hexcore"
            keyPassword = "hexcore7k"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("hex")
        }
        debug {
            signingConfig = signingConfigs.getByName("hex")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}
