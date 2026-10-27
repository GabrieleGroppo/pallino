plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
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
