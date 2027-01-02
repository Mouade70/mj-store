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
            // rustls-platform-verifier (Prism core TLS check) is not on Maven Central;
            // it ships from the rustls project's own maven archive, same as Prism's app.
            // In the local-maven environment it is pre-fetched there instead.
            exclusiveContent {
                forRepository {
                    maven("https://github.com/rustls/rustls-platform-verifier/raw/maven-archive/android-release-support/maven/")
                }
                filter { includeGroup("org.rustls") }
            }
            google(); mavenCentral()
            // libadb-android + spake2 (built-in wireless ADB) only ship on JitPack
            maven("https://jitpack.io") { content { includeGroupByRegex("com\\.github\\.MuntashirAkon.*") } }
        }
    }
}
rootProject.name = "MJ-Store"
include(":app")
