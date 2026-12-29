pluginManagement {
    includeBuild("build-logic")

    repositories {
        google()
        // Google's mirror of Maven Central avoids the 429s that CI gets from Central (#1842). Central
        // stays next in line: for what the mirror lacks, and for everything when the mirror is down
        // (allowInsecureContinueWhenDisabled; without it, an outage would fail the build).
        maven("https://maven-central.storage-download.googleapis.com/maven2/") {
            name = "GoogleMavenCentralMirror"
            allowInsecureContinueWhenDisabled = true
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)

    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/") {
            name = "GoogleMavenCentralMirror"
            allowInsecureContinueWhenDisabled = true
        }
        mavenCentral()
    }
}

rootProject.name = "redface2"

include(":app")

include(":core:model")
include(":core:domain")
include(":core:data")
include(":core:network")
include(":core:parser")
include(":core:database")
include(":core:ui")
include(":core:extension")

include(":feature:flags")
include(":feature:forum")
include(":feature:topic")
include(":feature:editor")
include(":feature:messages")
include(":feature:auth")
include(":feature:search")
include(":feature:settings")
include(":feature:profile")

// Phase 4 — modules extension gardés visibles mais hors bootstrap v1.
// include(":feature:bookmarks")
// include(":feature:blacklist")
// include(":feature:qualitay")
// include(":feature:redflag")
// include(":feature:colortag")
// include(":feature:imagehost")
// include(":feature:gifpicker")
// include(":feature:stats")
