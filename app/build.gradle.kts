import java.util.Properties
import groovy.json.JsonSlurper
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    // the DTOs of Pallino Cloud's API (data/*/remote)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    // the Baseline Profile the :benchmark module generates goes into the release APK (point 13 of docs/PERFORMANCE.md)
    alias(libs.plugins.baselineprofile)
}

// Room writes each schema version here (committed), for migration tests and to review changes
room {
    schemaDirectory("$projectDir/schemas")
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

val pallinoApplicationId = "it.gabrielegroppo.pallino"

// Public client configuration stays outside the repo. Credentials are server-only.
val firebasePath = providers.gradleProperty("firebaseConfig").orNull ?: System.getenv("PALLINO_FIREBASE_CONFIG")
@Suppress("UNCHECKED_CAST")
val firebaseConfig = firebasePath?.let { JsonSlurper().parse(file(it)) as Map<String, Any> }
val projectInfo = firebaseConfig?.get("project_info") as? Map<*, *>
val firebaseClient = (firebaseConfig?.get("client") as? List<*>)?.mapNotNull { it as? Map<*, *> }?.firstOrNull {
    ((it["client_info"] as? Map<*, *>)?.get("android_client_info") as? Map<*, *>)?.get("package_name") == pallinoApplicationId
}
require(firebaseConfig == null || firebaseClient != null) {
    "Firebase configuration must contain the Android app $pallinoApplicationId"
}
fun firebaseValue(value: Any?) = "\"" + (value?.toString() ?: "").replace("\\", "\\\\").replace("\"", "\\\"") + "\""

android {
    namespace = "me.pallino"
    compileSdk = 37

    defaultConfig {
        // The Android identity and Firebase registration share the Pallino package name.
        // only on this branch: the pool installs beside Pallino, as "Pallino pool", with data of its own. To go with
        // res/values/strings.xml's app_name before the branch is merged
        applicationId = "$pallinoApplicationId.pool"
        minSdk = 26
        targetSdk = 36
        versionCode = 36
        // SemVer, set by scripts/release.sh. CI adds its build number as build metadata (-PbuildNumber=…, "+build.N"),
        // so each published APK says which one it is
        versionName = "0.30.0" + (project.findProperty("buildNumber")?.let { "+build.$it" } ?: "")
    }

    flavorDimensions += "push"
    productFlavors {
        create("play") { dimension = "push" }
        create("foss") { dimension = "push" }
    }
    defaultConfig {
        buildConfigField("String", "FIREBASE_PROJECT_ID", firebaseValue(projectInfo?.get("project_id")))
        buildConfigField("String", "FIREBASE_SENDER_ID", firebaseValue(projectInfo?.get("project_number")))
        buildConfigField("String", "FIREBASE_APP_ID", firebaseValue((firebaseClient?.get("client_info") as? Map<*, *>)?.get("mobilesdk_app_id")))
        buildConfigField("String", "FIREBASE_API_KEY", firebaseValue(((firebaseClient?.get("api_key") as? List<*>)?.firstOrNull() as? Map<*, *>)?.get("current_key")))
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
        debug {
            // unit test coverage (JaCoCo) only when asked, -Pcoverage: scripts/sonar.sh
            enableUnitTestCoverage = project.hasProperty("coverage")
            // Pallino Cloud on this computer, as the emulator reaches it (pallino-cloud: docker compose up)
            buildConfigField("String", "CLOUD_URL", "\"http://10.0.2.2:8080\"")
            // its invitation links, as its PUBLIC_URL gives them by default (http://localhost:8080/invite#…)
            manifestPlaceholders["cloudHost"] = "localhost"
            // not a domain the system can verify: the links ask which app opens them
            manifestPlaceholders["cloudLinksVerified"] = "false"
        }
        release {
            // R8: smaller code, and faster to start and to scroll; proguard-rules.pro keeps what is reached by name
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // the same key for every release APK, so each one installs over the one before
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            // the public Pallino Cloud; the sign-in sheet can still point elsewhere (a server of one's own)
            buildConfigField("String", "CLOUD_URL", "\"https://cloud.pallino.me\"")
            manifestPlaceholders["cloudHost"] = "cloud.pallino.me"
            manifestPlaceholders["cloudLinksVerified"] = "true"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
    // the exported schemas, for MigrationTestHelper in the unit tests: Robolectric reads the debug variant's assets
    // (a few KB in the debug APK, none in the release one)
    sourceSets.getByName("debug").assets.srcDir("$projectDir/schemas")
    sourceSets.getByName("test").resources.directories.add("$rootDir/core/contracts")
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.coil.compose)
    implementation(libs.coil.network)
    // its tooling-preview would take all of Compose a version further than the library needs; the app has its own
    implementation(libs.latex.renderer) { exclude(group = "org.jetbrains.compose.ui", module = "ui-tooling-preview") }
    implementation(libs.latex.fonts.katex)
    implementation(platform(libs.compose.bom))
    implementation(libs.litertlm)
    implementation(libs.core.ktx)
    implementation(libs.work.runtime)
    "playImplementation"(platform(libs.firebase.bom))
    "playImplementation"(libs.firebase.messaging)
    "playImplementation"(libs.mlkit.text.recognition)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.viewmodel.ktx)
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.animation)
    implementation(libs.compose.material3)
    // the spaces' icons in the side menu
    implementation(libs.graphics.shapes)
    implementation(libs.room.runtime)
    // installs the Baseline Profile on phones whose store doesn't
    implementation(libs.profileinstaller)
    baselineProfile(project(":benchmark"))
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.compose.ui.tooling.preview)

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.test.core)
    testImplementation(libs.room.testing)
    // gestures in Compose, under Robolectric (SwipeRowTest); the manifest gives the tests an activity to run in
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}

// Robolectric loads the app's classes itself: without this JaCoCo loses their coverage
plugins.withId("jacoco") {
    tasks.withType<Test>().configureEach {
        configure<JacocoTaskExtension> {
            isIncludeNoLocationClasses = true
            excludes = listOf("jdk.internal.*")
        }
    }
}

// what SonarQube reads besides the code: the debug variant, the unit tests' coverage and Android lint
configure<org.sonarqube.gradle.SonarExtension> {
    properties {
        property("sonar.androidVariant", "playDebug")
        property("sonar.coverage.jacoco.xmlReportPaths", layout.buildDirectory.file("reports/coverage/test/debug/report.xml").get().asFile.path)
        property("sonar.androidLint.reportPaths", layout.buildDirectory.file("reports/lint-results-debug.xml").get().asFile.path)
    }
}
