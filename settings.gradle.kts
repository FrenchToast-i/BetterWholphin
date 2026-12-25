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
        // The Kotlin plugin's marker is a tiny pom that the Gradle Plugin Portal can miss on a
        // cold CI cache (the v1.15.0 release failed to resolve `org.jetbrains.kotlin.jvm:2.4.21`
        // there while a local build had it). Maven Central holds the same marker, so it is asked
        // first and the portal stays as the fallback for everything else.
        maven("https://repo1.maven.org/maven2") {
            content {
                includeGroupByRegex("org\\.jetbrains\\.kotlin.*")
            }
        }
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        @Suppress("ktlint:standard:property-naming")
        val WholphinExtensionsUsername: String? by settings
        if (!WholphinExtensionsUsername.isNullOrBlank()) {
            maven("https://maven.pkg.github.com/damontecres/wholphin-extensions") {
                name = "WholphinExtensions"
                credentials(PasswordCredentials::class)
            }
        }
    }
}

rootProject.name = "Wholphin"
include(":app")
include(":wholphin-mpv-stub")
include(":mobile-core")
include(":shared-ui")
include(":mobile")
