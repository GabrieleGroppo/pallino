pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "Pallino"
// the Kotlin rules Android and the web are both built with
include(":core")
// the Android app
include(":app")
project(":app").projectDir = file("android/app")
// Baseline Profile and Macrobenchmark for the app (docs/PERFORMANCE.md, point 13)
include(":benchmark")
project(":benchmark").projectDir = file("android/benchmark")
