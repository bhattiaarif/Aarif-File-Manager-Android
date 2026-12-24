plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.aarifapps.filemanager"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.aarifapps.filemanager"
        minSdk = 24
        targetSdk = 35
        // Version format 1.26.MMDDN (year 2026, month, day, Nth build of the day)
        versionCode = 1
        versionName = "1.26.12211"
    }

    signingConfigs {
        create("aarif") {
            // Preview signing key: keep this file so every build installs over the previous one
            storeFile = file("../keystore/aarif-filemanager.jks")
            storePassword = "aarif123"
            keyAlias = "aarif"
            keyPassword = "aarif123"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("aarif")
        }
        debug {
            signingConfig = signingConfigs.getByName("aarif")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-video:2.7.0")
}
