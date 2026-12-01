plugins { // tools this module uses (versions are set in the top build file)
    id("com.android.application") // this is an Android app
    id("org.jetbrains.kotlin.android") // written in Kotlin
    id("org.jetbrains.kotlin.plugin.compose") // uses Jetpack Compose
    id("org.jetbrains.kotlin.plugin.serialization") // reads/writes JSON
} // end of plugins

android { // Android settings
    namespace = "com.officialdev.eventkiosk" // the code's package name
    compileSdk = 35 // build against Android 15

    defaultConfig { // basic app info
        applicationId = "com.officialdev.eventkiosk" // the app's unique id on a phone
        minSdk = 26 // works on Android 8.0 and newer
        targetSdk = 35 // tested for Android 15 behaviour
        versionCode = 2 // internal version number (must go up for every new APK you share)
        versionName = "1.1.0" // version people see
        // Default server address, set in android/gradle.properties as kioskServerUrl (e.g. your Cloudflare tunnel link).
        // People can still change it in the app (tap "Server settings" on the first screen).
        val serverUrl = (project.findProperty("kioskServerUrl") as String?)?.trim()?.trimEnd('/')?.ifEmpty { null } ?: "http://10.0.2.2:4000" // the property, or the emulator address
        require(serverUrl.startsWith("http://") || serverUrl.startsWith("https://")) { "kioskServerUrl must start with http:// or https:// (got $serverUrl)" } // catch typos at build time
        require(!serverUrl.contains('"') && !serverUrl.contains('\\')) { "kioskServerUrl must not contain quotes or backslashes" } // keep the generated code valid
        buildConfigField("String", "DEFAULT_SERVER_URL", "\"$serverUrl\"") // put that address into the code
        // The https host used in the App Links intent-filter (from kioskServerUrl). Custom-scheme links work even if this is a local address.
        val inviteHost = Regex("^https?://([^/:]+)").find(serverUrl)?.groupValues?.get(1) ?: "localhost" // the host from kioskServerUrl, or localhost
        manifestPlaceholders["inviteLinkHost"] = inviteHost // plugged into AndroidManifest as ${inviteLinkHost}
    } // end of defaultConfig

    buildTypes { // debug and release builds
        release { // the release build
            isMinifyEnabled = false // don't shrink the code (keeps it simple)
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro") // shrink rules, if turned on later
        } // end of release
    } // end of buildTypes
    compileOptions { // Java language level
        sourceCompatibility = JavaVersion.VERSION_17 // write Java 17 style
        targetCompatibility = JavaVersion.VERSION_17 // produce Java 17 bytecode
    } // end of compileOptions
    kotlinOptions { jvmTarget = "17" } // Kotlin also targets Java 17
    buildFeatures { // extra features
        compose = true // turn on Jetpack Compose
        buildConfig = true // create the BuildConfig class (for the server address)
    } // end of buildFeatures
    testOptions { // test settings
        unitTests.isIncludeAndroidResources = true // let tests use fonts, strings, etc.
        unitTests.all { // for every test run
            // Set KIOSK_E2E_URL=http://127.0.0.1:4000 to also run the end-to-end tests against a real server
            it.systemProperty("kioskE2eUrl", System.getenv("KIOSK_E2E_URL") ?: "") // pass the server address to tests (empty = skip E2E)
            it.systemProperty("kioskShotsDir", layout.buildDirectory.dir("e2e-screens").get().asFile.absolutePath) // where screenshots are saved
            it.maxHeapSize = "1g" // give tests 1 GB of memory
        } // end of unitTests.all
    } // end of testOptions
    lint { // code checker settings
        abortOnError = true // a lint error stops the build
        warningsAsErrors = false // warnings are reported but don't stop the build
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi") // skip "a newer version exists" notices
    } // end of lint
} // end of android

dependencies { // libraries the app uses
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01") // one list that keeps all Compose versions in step
    implementation(composeBom) // use that list for the app
    implementation("androidx.core:core-ktx:1.15.0") // Kotlin helpers for Android
    implementation("androidx.activity:activity-compose:1.9.3") // show Compose inside an Activity
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7") // ViewModel support
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7") // lifecycle helpers for Compose
    implementation("androidx.compose.ui:ui") // Compose core
    implementation("androidx.compose.foundation:foundation") // basic building blocks (rows, lists, text fields)
    implementation("androidx.compose.material3:material3") // a few base parts we restyle with our own palette
    implementation("androidx.compose.material:material-icons-core") // simple icons
    implementation("androidx.compose.ui:ui-tooling-preview") // screen previews in Android Studio
    debugImplementation("androidx.compose.ui:ui-tooling") // preview tools (debug only)
    debugImplementation("androidx.compose.ui:ui-test-manifest") // lets UI tests open a blank screen (debug only)

    implementation("com.squareup.okhttp3:okhttp:4.12.0") // talks to the server over HTTP
    implementation("com.google.zxing:core:3.5.3") // draws the QR code on the invite card (encode only, no camera)
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3") // JSON reading/writing
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0") // background work without freezing the screen
    implementation("io.socket:socket.io-client:2.1.1") { // live updates from the server
        exclude(group = "org.json", module = "json") // Android already has org.json
    } // end of socket.io

    testImplementation("junit:junit:4.13.2") // the test framework
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0") // test background work
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0") // a fake server for API tests
    testImplementation("org.robolectric:robolectric:4.14.1") // run Android screens on a computer
    testImplementation(composeBom) // same Compose versions for tests
    testImplementation("androidx.compose.ui:ui-test-junit4") // click/type/check helpers for Compose
} // end of dependencies
