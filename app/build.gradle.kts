import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

/**
 * The release key, kept out of the repo: in CI from the environment (GitHub secrets, see build-apk.yml), on this
 * PC from ~/.android/pallino-release.properties. Without it, release builds are signed with the debug key.
 */
val releaseKey: Map<String, String>? = System.getenv("PALLINO_KEYSTORE")?.let { store ->
    val password = System.getenv("PALLINO_KEYSTORE_PASSWORD").orEmpty()
    mapOf("storeFile" to store, "storePassword" to password, "keyAlias" to (System.getenv("PALLINO_KEY_ALIAS") ?: "pallino"), "keyPassword" to password)
} ?: File(System.getProperty("user.home"), ".android/pallino-release.properties").takeIf { it.isFile }?.let { f ->
    val p = Properties().apply { f.inputStream().use { load(it) } }
    p.stringPropertyNames().associateWith { p.getProperty(it) }
}

android {
    namespace = "com.gabriele.taskapp"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.gabriele.taskapp"
        minSdk = 26
        targetSdk = 35
        versionCode = 18
        // CI adds its build number (-PbuildNumber=…), so each published APK says which one it is
        versionName = "0.14-beta" + (project.findProperty("buildNumber")?.let { " (build $it)" } ?: "")
    }

    signingConfigs {
        if (releaseKey != null) {
            create("release") {
                storeFile = file(releaseKey.getValue("storeFile"))
                storePassword = releaseKey.getValue("storePassword")
                keyAlias = releaseKey.getValue("keyAlias")
                keyPassword = releaseKey.getValue("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // the same key for every release APK, so each one installs over the one before
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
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
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.06.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.compose.ui:ui-tooling-preview")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
}
