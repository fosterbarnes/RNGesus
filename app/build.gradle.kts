plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties: Map<String, String> =
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && it.contains("=") }
            .associate { line ->
                val (key, value) = line.split("=", limit = 2)
                key.trim() to value.trim()
            }
    } else {
        emptyMap()
    }

android {
    namespace = "com.fosterbarnes.rngesus"
    compileSdk = 36

    val versionFile = rootProject.file(".version/version")
    val appVersionName = versionFile.readText().trim().ifEmpty {
        error("Missing or empty .version/version")
    }

    val versionCodeFile = rootProject.file(".version/code")
    val appVersionCode = versionCodeFile.readText().trim().toIntOrNull()
        ?: error("Missing or non-integer .version/code")

    defaultConfig {
        applicationId = "com.fosterbarnes.rngesus"
        minSdk = 26
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName
    }

    signingConfigs {
        create("release") {
            val storePath = keystoreProperties["storeFile"]
            if (storePath != null) {
                val keystoreFile = rootProject.file(storePath)
                if (keystoreFile.isFile) {
                    storeFile = keystoreFile
                    storePassword = keystoreProperties.getValue("storePassword")
                    keyAlias = keystoreProperties.getValue("keyAlias")
                    keyPassword = keystoreProperties.getValue("keyPassword")
                }
            }
        }
    }

    buildTypes {
        release {
            val releaseSigning = signingConfigs.getByName("release")
            if (releaseSigning.storeFile?.isFile == true) {
                signingConfig = releaseSigning
            }
            isMinifyEnabled = true
            isShrinkResources = true
            // Avoid INSTALL_BASELINE_PROFILE_FAILED when sideloading release APKs
            // (common on emulators). Play Store AAB installs are unaffected.
            installation {
                enableBaselineProfile = false
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)

    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.colorpicker)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}
