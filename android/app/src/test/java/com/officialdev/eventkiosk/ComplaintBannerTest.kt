package com.officialdev.eventkiosk // same package as the app

import android.app.Application // the running app
import android.content.Context // to open saved settings
import androidx.test.core.app.ApplicationProvider // gives us the app in tests
import com.officialdev.eventkiosk.data.SavedSession // a saved sign-in
import com.officialdev.eventkiosk.data.Sealer // the lock the store uses
import com.officialdev.eventkiosk.data.SessionStore // the saved sign-in store
import com.officialdev.eventkiosk.data.User // an admin account
import okhttp3.mockwebserver.Dispatcher // answers by address
import okhttp3.mockwebserver.MockResponse // one fake answer
import okhttp3.mockwebserver.MockWebServer // a fake server
import okhttp3.mockwebserver.RecordedRequest // what the app asked
import org.junit.After // runs after each test
import org.junit.Assert.assertEquals // "these must be equal"
import org.junit.Before // runs before each test
import org.junit.Test // marks a test
import org.junit.runner.RunWith // choose the runner
import org.robolectric.RobolectricTestRunner // runs Android code on a computer
import org.robolectric.annotation.Config // Android version
import org.robolectric.shadows.ShadowLooper // runs waiting main-thread work

/** v1.3.1 (Dave's bug 2): the pink "complaint waiting" banner must go away as soon as the complaint is sorted. */
@RunWith(RobolectricTestRunner::class) // use Robolectric
@Config(sdk = [34]) // pretend to be Android 14
class ComplaintBannerTest { // start of the class
    private object PlainSealer : Sealer { override fun seal(plain: String) = plain; override fun open(sealed: String) = sealed } // a test-only lock
    private val app get() = ApplicationProvider.getApplicationContext<Application>() // the app
    private lateinit var server: MockWebServer // the fake server
    @Volatile private var open = 1 // how many complaints the "server" says are open

    private fun order(fixed: Boolean) = // order #1 with a complaint, open or sorted
        """{"id":1,"status":"resolved","guest":{"id":1,"name":"Chioma Eze","table":1,"seat":1},"items":[{"menuItemId":1,"name":"Party Jollof Rice","qty":1}],""" + // the order
            """"complaint":{"message":"Cold","status":"${if (fixed) "fixed" else "open"}"${if (fixed) ""","fixedBy":{"id":3,"name":"Kemi Okon"}""" else ""}}}""" // the complaint

    @Before fun setUp() { // before each test
        server = MockWebServer() // a fake server
        server.dispatcher = object : Dispatcher() { // answers by address
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path?.substringBefore("?")) { // which address
                "/api/auth/session" -> MockResponse().setBody("""{"token":"t2","user":{"id":9,"name":"Dave","role":"admin"}}""") // still an admin
                "/api/admin/events" -> MockResponse().setBody("[]") // no events needed
                "/api/admin/stats" -> MockResponse().setBody("""{"openComplaints":$open,"latest":[${order(open == 0)}]}""") // the dashboard
                "/api/staff/orders/1/rectify" -> { open = 0; MockResponse().setBody(order(true)) } // "I've sorted it"
                else -> MockResponse().setResponseCode(404).setBody("""{"error":"Not found"}""") // anything else
            } // end of when
        } // end of dispatcher
        server.start() // start it
        app.getSharedPreferences("kiosk", Context.MODE_PRIVATE).edit().putString("server", server.url("/").toString().trimEnd('/')).commit() // point the app at it
    } // end of setUp

    @After fun tearDown() { server.shutdown() } // stop it

    private fun idleUntil(check: () -> Boolean) { // waits for background work
        val end = System.currentTimeMillis() + 10_000 // up to 10 s
        while (!check() && System.currentTimeMillis() < end) { ShadowLooper.idleMainLooper(); Thread.sleep(20) } // keep going
    } // end of idleUntil

    @Test fun sortingTheComplaintClearsTheBannerAtOnceAndShowsWhoSortedIt() { // the fix
        val prefs = app.getSharedPreferences("kiosk_session_banner", Context.MODE_PRIVATE) // a test settings file
        SessionStore(prefs, PlainSealer).save(SavedSession("t1", user = User(9, "Dave", role = "admin"))) // Dave the admin was signed in
        val vm = AppViewModel(app, SessionStore(prefs, PlainSealer)) // the app opens on the dashboard
        idleUntil { vm.stats.openComplaints == 1 } // the banner shows 1
        assertEquals(1, vm.stats.openComplaints) // one waiting
        vm.rectify(1) // an admin taps "Mark it sorted myself"
        idleUntil { vm.stats.latest.firstOrNull()?.complaint?.status == "fixed" } // the reply arrived
        assertEquals(0, vm.stats.openComplaints) // the banner's count dropped straight away (no refresh tapped)
        assertEquals("Kemi Okon", vm.stats.latest.first().complaint?.fixedBy?.name) // and the row knows who sorted it
    } // end of test
} // end of ComplaintBannerTest
