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

rootProject.name = "ProjectBKeyboard"
include(":core:vietnamese", ":core:suggest", ":core:network", ":core:data", ":keyboard", ":app", ":tools:dictbuilder", ":tools:emojidata")
