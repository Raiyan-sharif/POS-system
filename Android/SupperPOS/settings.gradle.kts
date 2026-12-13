pluginManagement {
    includeBuild("build-logic")
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "SupperPOS"

include(":app")

include(":core:core-common")
include(":core:core-model")
include(":core:core-database")
include(":core:core-datastore")
include(":core:core-network")
include(":core:core-data")
include(":core:core-sync")
include(":core:core-printing")
include(":core:core-designsystem")
include(":core:core-ui")
include(":core:core-testing")

include(":feature:feature-auth")
include(":feature:feature-onboarding")
include(":feature:feature-dashboard")
include(":feature:feature-sales")
include(":feature:feature-products")
include(":feature:feature-inventory")
include(":feature:feature-purchases")
include(":feature:feature-customers")
include(":feature:feature-expenses")
include(":feature:feature-reports")
include(":feature:feature-staff")
include(":feature:feature-settings")
include(":feature:feature-restaurant")
