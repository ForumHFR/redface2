pluginManagement {
    repositories {
        google()
        // Le miroir évite les 429 en CI. Gradle consulte Central si les métadonnées manquent (404).
        // Une panne du miroir (5xx, délai dépassé, hôte inconnu) bloque la résolution. Retirer les quatre déclarations.
        maven("https://maven-central.storage-download.googleapis.com/maven2/") { name = "GoogleMavenCentralMirror" }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/") { name = "GoogleMavenCentralMirror" }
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
