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
include(":app")
include(":core")
// Baseline Profile and Macrobenchmark for the app (docs/PERFORMANCE.md, point 13)
include(":benchmark")
