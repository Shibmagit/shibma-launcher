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

rootProject.name = "ShibmaLauncher"
include(
    ":app",
    ":core:design",
    ":core:system",
    ":feature:home",
    ":feature:studio",
    ":feature:store",
    ":feature:devicentre",
    ":feature:remote"
)
