pluginManagement {
    repositories {
        google()
        // Google-hosted Maven Central mirror reduces failures from Maven Central rate limits.
        maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2") }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // Keep the mirror before Maven Central so Gradle can fall back if Central returns HTTP 429.
        maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2") }
        mavenCentral()
    }
}
rootProject.name = "Mira"
include(":app")
