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

rootProject.name = "screen-time-control"

include(":app")
include(":core:common")
include(":core:data")
include(":core:database")
include(":core:domain")
include(":core:ui")
include(":feature:apps")
include(":feature:sites")
include(":feature:blocking")
include(":feature:statistics")
include(":feature:settings")