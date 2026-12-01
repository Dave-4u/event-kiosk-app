pluginManagement { // where Gradle finds its plugins
    repositories { // the plugin shops, in order
        google() // Google's shop (Android plugin)
        mavenCentral() // the main public Java/Kotlin shop
        gradlePluginPortal() // Gradle's own plugin shop
    } // end of repositories
} // end of pluginManagement
dependencyResolutionManagement { // where libraries for the app come from
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS) // only allow the shops listed here
    repositories { // the library shops
        google() // AndroidX and Compose libraries
        mavenCentral() // OkHttp, Socket.IO, etc.
    } // end of repositories
} // end of dependencyResolutionManagement
rootProject.name = "EventKiosk" // the project's name
include(":app") // the one module: the app folder
