package com.officialdev.eventkiosk // same package as the app

import android.app.Application // the running app
import android.content.Context // to open saved settings
import androidx.test.core.app.ApplicationProvider // gives us the app in tests
import com.officialdev.eventkiosk.data.ServerUrl // the helper that picks the starting address
import org.junit.Assert.assertEquals // "these must be equal"
import org.junit.Assert.assertNull // "this must be empty"
import org.junit.Test // marks a test
import org.junit.runner.RunWith // choose the runner
import org.robolectric.RobolectricTestRunner // runs Android code on a computer
import org.robolectric.annotation.Config // Android version

/** v1.3.2: the built-in default is always Dave's ngrok link, and a phone that saved the old emulator default moves over to it. */
@RunWith(RobolectricTestRunner::class) // use Robolectric
@Config(sdk = [34]) // pretend to be Android 14
class DefaultServerAddressTest { // start of the class
    private val ngrok = "https://waneta-baddish-bebe.ngrok-free.dev" // the address that must be built in
    private val app get() = ApplicationProvider.getApplicationContext<Application>() // the app
    private val prefs get() = app.getSharedPreferences("kiosk", Context.MODE_PRIVATE) // where the server address is saved

    @Test fun builtInDefaultIsDavesNgrokLink() { // the APK's own default
        assertEquals(ngrok, BuildConfig.DEFAULT_SERVER_URL) // comes from android/gradle.properties kioskServerUrl
    } // end of test

    @Test fun helperPicksTheRightStartingAddress() { // the rule itself
        assertEquals(ngrok, ServerUrl.startupServer(null, ngrok)) // nothing saved: built-in
        assertEquals(ngrok, ServerUrl.startupServer("   ", ngrok)) // empty save: built-in
        assertEquals(ngrok, ServerUrl.startupServer("http://10.0.2.2:4000", ngrok)) // old emulator default: built-in
        assertEquals(ngrok, ServerUrl.startupServer("http://10.0.2.2:4000/", ngrok)) // old emulator default with a final "/": built-in
        assertEquals(ngrok, ServerUrl.startupServer("  http://10.0.2.2:4000/ ", ngrok)) // old emulator default with spaces: built-in
        assertEquals("http://192.168.1.23:4000", ServerUrl.startupServer("http://192.168.1.23:4000", ngrok)) // a Wi-Fi address typed on purpose: kept
        assertEquals("http://10.0.2.2:4001", ServerUrl.startupServer("http://10.0.2.2:4001", ngrok)) // a different port is not the old default: kept
    } // end of test

    @Test fun phoneThatSavedTheOldEmulatorDefaultMovesToNgrok() { // updating the app on Dave's phone
        prefs.edit().putString("server", "http://10.0.2.2:4000").commit() // the old default was saved
        val vm = AppViewModel(app) // the app starts
        assertEquals(ngrok, vm.serverUrl) // it uses the ngrok link
        assertEquals(ngrok, vm.defaultServerUrl) // "Use the built-in address" offers the ngrok link
        assertEquals(ngrok, prefs.getString("server", null)) // and the ngrok link is now what's saved
    } // end of test

    @Test fun phoneThatSavedAWifiAddressKeepsIt() { // someone chose their own address
        prefs.edit().putString("server", "http://192.168.1.23:4000").commit() // a Wi-Fi address was saved
        val vm = AppViewModel(app) // the app starts
        assertEquals("http://192.168.1.23:4000", vm.serverUrl) // still the Wi-Fi address
        assertEquals("http://192.168.1.23:4000", prefs.getString("server", null)) // still saved
        vm.resetServer() // tap "Use the built-in address"
        assertEquals(ngrok, vm.serverUrl) // now the ngrok link
        assertEquals(ngrok, prefs.getString("server", null)) // and it's saved
    } // end of test

    @Test fun freshInstallUsesNgrok() { // nothing saved at all
        prefs.edit().remove("server").commit() // no saved address
        val vm = AppViewModel(app) // the app starts
        assertEquals(ngrok, vm.serverUrl) // the ngrok link
        assertNull(prefs.getString("server", null)) // nothing needed saving
    } // end of test
} // end of class
