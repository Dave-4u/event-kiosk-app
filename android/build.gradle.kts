plugins { // tools used by the app module, with fixed versions
    id("com.android.application") version "8.7.3" apply false // builds Android apps
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false // compiles Kotlin for Android
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false // Jetpack Compose compiler
    id("org.jetbrains.kotlin.plugin.serialization") version "2.0.21" apply false // turns JSON into Kotlin classes
} // end of plugins
