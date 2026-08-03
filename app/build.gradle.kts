plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "dev.dillieo.wallpaperbuddy"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.dillieo.wallpaperbuddy"
        minSdk = 26
        targetSdk = 35
        versionCode = 16
        versionName = "1.3.0"
    }

    // Fixed shared signing key so every build — any CI run or local machine —
    // produces installable updates over previous installs. CI runners otherwise
    // regenerate a random debug key per run, which Android rejects as a
    // package conflict on update. Personal-project tradeoff: the keystore is
    // committed to this private repo; rotate it before any store distribution.
    signingConfigs {
        create("shared") {
            storeFile = file("wallpaper-buddy.keystore")
            storePassword = "wallpaper-buddy"
            keyAlias = "wallpaperbuddy"
            keyPassword = "wallpaper-buddy"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("shared")
        }
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("shared")
        }
    }
    compileOptions {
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
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.documentfile)
    implementation(libs.coil.compose)

    testImplementation(libs.junit)
}
