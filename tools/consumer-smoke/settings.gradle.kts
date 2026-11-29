pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    plugins {
        id("com.android.library") version "9.2.1"
        id("com.android.application") version "9.2.1"
    }
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "com.android.library" || requested.id.id == "com.android.application") {
                useModule("com.android.tools.build:gradle:${requested.version ?: "9.2.1"}")
            }
        }
    }
}

val sdkRoot = file("../..")

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri(sdkRoot.resolve("build/repo")) }
    }
}

rootProject.name = "qianji-sdk-consumer-smoke"
include(":app")
