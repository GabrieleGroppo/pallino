plugins {
    alias(libs.plugins.android.test)
    alias(libs.plugins.baselineprofile)
}

/**
 * The app's Baseline Profile and Macrobenchmarks (docs/PERFORMANCE.md, point 13), run on a phone or the emulator with
 * the heavy notes of demo/pallino-heavy.json imported: see BENCHMARK.md in this folder.
 */
android {
    namespace = "com.gabriele.pallino.benchmark"
    compileSdk = 36

    defaultConfig {
        minSdk = 28
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // the emulator is where these run here: its numbers compare builds, not phones
        testInstrumentationRunnerArguments["androidx.benchmark.suppressErrors"] = "EMULATOR,LOW-BATTERY"
    }

    // the app's flavours: the Play one, with Firebase, is the one published
    flavorDimensions += "push"
    productFlavors {
        create("play") { dimension = "push" }
        create("foss") { dimension = "push" }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    targetProjectPath = ":app"
    experimentalProperties["android.experimental.self-instrumenting"] = true
}

baselineProfile {
    // the emulator or the phone adb sees
    useConnectedDevices = true
}

dependencies {
    implementation(libs.androidx.junit)
    implementation(libs.uiautomator)
    implementation(libs.benchmark.macro.junit4)
}
