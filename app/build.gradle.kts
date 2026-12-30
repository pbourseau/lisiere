import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Clé de publication, gardée hors du dépôt. Sans elle, l'APK est signé avec la clé de debug de la machine.
val signature = Properties().apply {
    val path = providers.environmentVariable("LISIERE_SIGNATURE").orNull
    val source = if (path != null) file(path) else File(System.getProperty("user.home"), ".lisiere/signature.properties")
    if (source.exists()) source.reader().use { load(it) } else check(path == null) { "Fichier de signature introuvable : $path" }
}

android {
    namespace = "fr.lisiere"
    compileSdk {
        version = release(37) { minorApiLevel = 0 }
    }

    defaultConfig {
        applicationId = "fr.lisiere"
        minSdk = 29
        targetSdk = 37
        versionCode = 10
        versionName = "0.7.0"
    }

    signingConfigs {
        if (!signature.isEmpty) {
            create("publication") {
                storeFile = file(signature.getProperty("storeFile"))
                storePassword = signature.getProperty("password")
                keyAlias = signature.getProperty("keyAlias")
                keyPassword = signature.getProperty("password")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("publication") ?: signingConfigs.getByName("debug")
        }
    }
    androidResources {
        // Android 13 et suivants proposent alors la langue de l'appli dans ses infos.
        generateLocaleConfig = true
    }
    dependenciesInfo {
        // Un bloc chiffré pour Google, que F-Droid refuse.
        includeInApk = false
        includeInBundle = false
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.kotlin.test.junit)
}
