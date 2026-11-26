plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Version comes from the git tag when built by GitHub Actions (e.g. tag v0.0.2 -> "0.0.2").
val appVersionName: String = (project.findProperty("appVersionName") as String?) ?: "0.0.1"
val appVersionCode: Int = appVersionName.split(".").map { it.toIntOrNull() ?: 0 }
    .let { (it.getOrElse(0) { 0 } * 10000) + (it.getOrElse(1) { 0 } * 100) + it.getOrElse(2) { 0 } }
    .coerceAtLeast(1)

// The repo the in-app "Check for update" button looks at.
val updateRepo: String = (project.findProperty("updateRepo") as String?) ?: "FeverDraem/KeywordAlert"

android {
    namespace = "com.feverdraem.keywordalert"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.feverdraem.keywordalert"
        minSdk = 29
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName
        buildConfigField("String", "UPDATE_REPO", "\"$updateRepo\"")
    }

    signingConfigs {
        create("release") {
            // Keystore lives in the repo but is useless without the password,
            // which is stored as the KEYSTORE_PASSWORD secret on GitHub.
            val pw = System.getenv("KEYSTORE_PASSWORD")
            storeFile = rootProject.file("signing/release.p12")
            storeType = "pkcs12"
            storePassword = pw
            keyAlias = "keywordalert"
            keyPassword = pw
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }

    buildFeatures { buildConfig = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
}
