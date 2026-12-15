import java.util.Properties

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
        versionCode = 19
        versionName = "1.5.0"
    }

    // Release signing comes from outside the repo, so the repo can be public
    // without exposing the key. First match wins:
    //   1. Environment variables (what GitHub Actions uses):
    //      SIGNING_KEYSTORE_PATH, SIGNING_STORE_PASSWORD,
    //      SIGNING_KEY_ALIAS, SIGNING_KEY_PASSWORD
    //   2. An untracked key.properties at the repo root with
    //      storeFile, storePassword, keyAlias, keyPassword
    // With neither, everything falls back to the standard Android debug key,
    // so a fresh clone or fork builds with no setup at all.
    val keyProps = Properties().apply {
        val f = rootProject.file("key.properties")
        if (f.exists()) f.inputStream().use { load(it) }
    }
    fun signingValue(env: String, prop: String): String? =
        System.getenv(env)?.takeIf { it.isNotBlank() }
            ?: keyProps.getProperty(prop)?.takeIf { it.isNotBlank() }

    val releaseStorePath = signingValue("SIGNING_KEYSTORE_PATH", "storeFile")
    val releaseStoreFile = releaseStorePath?.let { rootProject.file(it) }?.takeIf { it.exists() }
    val hasReleaseKey = releaseStoreFile != null &&
        signingValue("SIGNING_STORE_PASSWORD", "storePassword") != null &&
        signingValue("SIGNING_KEY_ALIAS", "keyAlias") != null &&
        signingValue("SIGNING_KEY_PASSWORD", "keyPassword") != null

    if (releaseStorePath != null && !hasReleaseKey) {
        logger.warn(
            "Release signing is partly configured (keystore missing or a value is blank); " +
                "falling back to the debug key."
        )
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = signingValue("SIGNING_STORE_PASSWORD", "storePassword")
                keyAlias = signingValue("SIGNING_KEY_ALIAS", "keyAlias")
                keyPassword = signingValue("SIGNING_KEY_PASSWORD", "keyPassword")
            }
        }
    }

    // With a release key, debug builds use it too, so the rolling debug
    // release and stable releases install in place over each other.
    val appSigning = if (hasReleaseKey) {
        signingConfigs.getByName("release")
    } else {
        signingConfigs.getByName("debug")
    }

    buildTypes {
        debug {
            signingConfig = appSigning
        }
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = appSigning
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
