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

rootProject.name = "PastaPlayer"
// The PC version: the same app, for Windows (and Linux and Mac).
include(":desktop")
// The phone app and the TV app (a second screen for the other two). Both take the Android SDK, so
// -Ppastaplayer.pc leaves them out and the PC version builds without it (build-mac.command does that).
if (!providers.gradleProperty("pastaplayer.pc").isPresent) include(":app", ":tv")
