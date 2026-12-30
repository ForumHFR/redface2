pluginManagement {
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
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/") {
            name = "GoogleMavenCentralMirror"
            allowInsecureContinueWhenDisabled = true
        }
        mavenCentral()
        gradlePluginPortal()
    }

    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
        }
    }
}

rootProject.name = "build-logic"
