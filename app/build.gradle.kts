plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val repository: String = providers.environmentVariable("GITHUB_REPOSITORY").orNull
    ?: providers.gradleProperty("omega.repository").getOrElse("")
val keystorePath: String? = providers.environmentVariable("OMEGA_KEYSTORE").orNull?.takeIf { it.isNotBlank() }
val updateTest: String? = providers.environmentVariable("OMEGA_UPDATE_TEST").orNull?.takeIf { it.isNotBlank() }

android {
    namespace = "com.omega.live"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.omega.live"
        minSdk = 26
        targetSdk = 36
        versionCode = providers.environmentVariable("GITHUB_RUN_NUMBER").orNull?.toInt() ?: 1
        versionName = "1.0.$versionCode"
        buildConfigField("String", "REPOSITORY", "\"$repository\"")
        // Where updates come from. Only the emulator test points this at a server of its own.
        buildConfigField("String", "UPDATE_API", "\"${updateTest ?: "https://api.github.com/repos/$repository"}\"")
        buildConfigField("String", "UPDATE_DOWNLOADS", "\"${updateTest ?: "https://github.com/$repository/releases/download"}/\"")
        manifestPlaceholders["cleartext"] = updateTest != null
    }

    signingConfigs {
        if (keystorePath != null) {
            create("own") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("OMEGA_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("OMEGA_KEY_ALIAS")
                keyPassword = System.getenv("OMEGA_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("own") ?: signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // The app ships with the same data/ folder that the workflow maintains, so it works offline at first start.
    sourceSets["main"].assets.srcDir(rootProject.file("data"))

    // Tests read the real theme files.
    testOptions.unitTests.all { it.systemProperty("omega.data", rootProject.file("data").path) }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.glance.appwidget)
    implementation(libs.androidx.work)
    implementation(libs.coroutines.android)
    implementation(libs.coil.compose)

    testImplementation(libs.junit)
    testImplementation(libs.json)
}
