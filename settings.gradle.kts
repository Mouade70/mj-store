pluginManagement {
    repositories {
        // Optional pre-fetched local repository (used in restricted-network build environments)
        val localMaven = java.io.File(rootDir, "../.local-maven")
        if (localMaven.isDirectory) maven { url = localMaven.toURI() } else { google(); mavenCentral(); gradlePluginPortal() }
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        val localMaven = java.io.File(rootDir, "../.local-maven")
        if (localMaven.isDirectory) maven { url = localMaven.toURI() } else {
            google(); mavenCentral()
            // libadb-android + spake2 (built-in wireless ADB) only ship on JitPack
            maven("https://jitpack.io") { content { includeGroupByRegex("com\\.github\\.MuntashirAkon.*") } }
        }
    }
}
rootProject.name = "MJ-Store"
include(":app")
