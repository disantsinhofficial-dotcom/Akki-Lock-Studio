pluginManagement {
  repositories {
    google {
      content {
        includeGroupByRegex("com\\.android.*")
        includeGroupByRegex("com\\.google.*")
        includeGroupByRegex("androidx.*")
      }
    }
    // Mirror Maven Central for Kotlin/Compose plugin marker resolution in CI.
    maven {
      url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
    }
    mavenCentral()
    gradlePluginPortal()
  }
}

// CI and local builds provide the required JDK explicitly; no toolchain auto-resolver is needed.

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    // Google-hosted Maven Central mirror reduces transient Maven Central HTTP 429 failures in CI.
    maven {
      url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
    }
    mavenCentral()
  }
}

rootProject.name = "Akki Lock Studio"

include(":app")
