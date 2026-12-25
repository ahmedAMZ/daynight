import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The version lives in ONE place: version.properties (project root).
val versionProps = Properties().apply {
    rootProject.file("version.properties").inputStream().use { load(it) }
}
val appVersionName: String = versionProps.getProperty("VERSION_NAME").trim()
val appVersionCode: Int = versionProps.getProperty("VERSION_CODE").trim().toInt()

android {
    namespace = "com.dualwallpaper.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.daynight.app"
        minSdk = 31
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName
        // "owner/repo" whose GitHub Releases feed the in-app updater (set by GitHub Actions).
        val repo = System.getenv("GITHUB_REPOSITORY") ?: ""
        buildConfigField("String", "GITHUB_REPO", "\"$repo\"")
    }

    // One fixed keystore for debug AND release so every update installs over the old one.
    signingConfigs {
        create("shared") {
            storeFile = file("keystore/dualwallpaper.jks")
            storePassword = "dualwallpaper"
            keyAlias = "dualwallpaper"
            keyPassword = "dualwallpaper"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("shared")
        }
        release {
            signingConfig = signingConfigs.getByName("shared")
            isMinifyEnabled = false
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
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("com.google.android.material:material:1.12.0")
}
