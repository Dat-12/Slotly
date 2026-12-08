pluginManagement {
    plugins {
        id("org.jetbrains.kotlin.jvm") version "2.0.20"
        id("org.jetbrains.kotlin.android") version "2.0.20"
        id("com.android.application") version "8.5.2"
    }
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
rootProject.name = "Slotly"
include(":core", ":app")
