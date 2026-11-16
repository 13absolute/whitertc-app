pluginManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "whitertc-app"

dependencyResolutionManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        mavenLocal()
        maven("https://jitpack.io")
    }
}

include(":app:androidApp")
include(":app:shared")
include(":desktopApp")
include(":daemon")

val coreDir = file("../whitertc-core")
if (coreDir.exists()) {
    includeBuild(coreDir) {
        dependencySubstitution {
            substitute(module("com.github.13absolute.whitertc-core:core")).using(project(":core"))
        }
    }
}
