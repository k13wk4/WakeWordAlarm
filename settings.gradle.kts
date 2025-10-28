// Файл: settings.gradle.kts

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    plugins {
        // Эта строка - ключ к решению. Она учит Gradle скачивать JDK.
        id("org.gradle.toolchains.foojay-resolver-foojay") version "0.8.0"
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "WakeWordAlarm"
include(":app")