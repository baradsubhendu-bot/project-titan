pluginManagement {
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

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "ProjectTitan"

include(":app")
include(":core:common")
include(":core:security")
include(":core:database")
include(":core:ai")
include(":core:voice")
include(":core:memory")
include(":core:planner")
include(":core:commands")
include(":core:research")
include(":core:pilot")
include(":core:vision")
include(":core:notifications")
include(":core:companion")
