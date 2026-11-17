// AGP 9 compiles Kotlin by itself, with its own Kotlin version unless the build asks for a newer one
buildscript {
    dependencies {
        classpath(libs.kotlin.gradle.plugin)
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.baselineprofile) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
    // static analysis on a local SonarQube: scripts/sonar.sh
    alias(libs.plugins.sonarqube)
}

sonar {
    properties {
        property("sonar.projectKey", "pallino")
        property("sonar.projectName", "Pallino")
        property("sonar.host.url", System.getenv("SONAR_HOST_URL") ?: "http://127.0.0.1:9000")
    }
}
