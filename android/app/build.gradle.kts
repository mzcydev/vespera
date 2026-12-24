plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

fun detectGitBranch(): String {
    val fromEnv = System.getenv("GIT_BRANCH")?.trim()
    if (!fromEnv.isNullOrEmpty()) return fromEnv
    return try {
        val process = ProcessBuilder("git", "rev-parse", "--abbrev-ref", "HEAD")
            .directory(rootProject.projectDir)
            .redirectErrorStream(true)
            .start()
        val out = process.inputStream.bufferedReader().readText().trim()
        if (process.waitFor() == 0 && out.isNotEmpty()) out else "unknown"
    } catch (e: Exception) {
        "unknown"
    }
}

val appBranch = detectGitBranch()
val releaseChannel = (providers.gradleProperty("appChannel").orNull
    ?: System.getenv("RELEASE_CHANNEL"))?.trim()?.takeIf { it.isNotEmpty() } ?: "development"
val appVersionName = (providers.gradleProperty("appVersionName").orNull
    ?: System.getenv("APP_VERSION_NAME"))?.trim()?.takeIf { it.isNotEmpty() } ?: "1.1.0"
val appVersionCode = (providers.gradleProperty("appVersionCode").orNull
    ?: System.getenv("APP_VERSION_CODE"))?.trim()?.toIntOrNull() ?: 101001

android {
    namespace = "com.vespera.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.vespera.app"
        minSdk = 26
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName
        buildConfigField("String", "GIT_BRANCH", "\"$appBranch\"")
        buildConfigField("String", "RELEASE_CHANNEL", "\"$releaseChannel\"")
    }

    // One release key for local builds and GitHub Actions builds.
    // The file is in the private repository so both sides sign with the same key.
    val vesperaKeystore = rootProject.file("vespera-release.jks")
    signingConfigs {
        create("vespera") {
            if (vesperaKeystore.exists()) {
                storeFile = vesperaKeystore
                storePassword = System.getenv("VESPERA_KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() } ?: "android"
                keyAlias = System.getenv("VESPERA_KEY_ALIAS")?.takeIf { it.isNotBlank() } ?: "androiddebugkey"
                keyPassword = System.getenv("VESPERA_KEY_PASSWORD")?.takeIf { it.isNotBlank() } ?: "android"
            }
        }
    }

    buildTypes {
        debug {
            if (vesperaKeystore.exists()) signingConfig = signingConfigs.getByName("vespera")
        }
        release {
            isMinifyEnabled = false
            if (vesperaKeystore.exists()) signingConfig = signingConfigs.getByName("vespera")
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
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:okhttp-sse:4.12.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
