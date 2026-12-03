package com.officialdev.eventkiosk // same package as the app

import android.app.Application // the running app
import android.content.Context // to open saved settings
import androidx.test.core.app.ApplicationProvider // gives us the app in tests
import com.officialdev.eventkiosk.data.Guest // a guest's seat details
import com.officialdev.eventkiosk.data.SavedSession // what we keep on the phone
import com.officialdev.eventkiosk.data.Sealer // the lock the store uses
import com.officialdev.eventkiosk.data.SessionStore // the store we test
import com.officialdev.eventkiosk.data.User // a staff account
import com.officialdev.eventkiosk.ui.components.DateText // the date helpers behind the calendar
import okhttp3.mockwebserver.MockResponse // one fake answer
import okhttp3.mockwebserver.MockWebServer // a fake server
import org.junit.After // runs after each test
import org.junit.Assert.assertEquals // "these must be equal"
import org.junit.Assert.assertNull // "this must be empty"
import org.junit.Before // runs before each test
import org.junit.Test // marks a test
import org.junit.runner.RunWith // choose the runner
import org.robolectric.RobolectricTestRunner // runs Android code on a computer
import org.robolectric.annotation.Config // Android version
import org.robolectric.shadows.ShadowLooper // runs waiting main-thread work

/**
 * v1.3: "stay signed in until I sign out". Robolectric has no real Android Keystore, so these tests give the store a
 * simple stand-in lock (it just reverses the text). On a phone the real KeystoreSealer (AES-256-GCM) is used instead.
 */
@RunWith(RobolectricTestRunner::class) // use Robolectric
@Config(sdk = [34]) // pretend to be Android 14
class SessionPersistenceTest { // start of the class
    private object ReverseSealer : Sealer { // a stand-in lock for tests only
        override fun seal(plain: String) = "sealed:" + plain.reversed() // "lock" = reverse it
        override fun open(sealed: String) = if (sealed.startsWith("sealed:")) sealed.removePrefix("sealed:").reversed() else null // "unlock", or null if it was changed
    } // end of ReverseSealer
    private object BrokenSealer : Sealer { // like a phone with no working Keystore
        override fun seal(plain: String): String? = null // can't lock
        override fun open(sealed: String): String? = null // can't unlock
    } // end of BrokenSealer

    private val app get() = ApplicationProvider.getApplicationContext<Application>() // the app
    private fun prefs() = app.getSharedPreferences("kiosk_session_test", Context.MODE_PRIVATE) // the test's settings file (same file every time = "after a restart")
    private val kemi = User(2, "Kemi Okon", "staff@kiosk.test", "staff") // a staff account
    private val ada = Guest(1, "Ada Johnson", 4, 3, "RVPB-XQMT") // a guest
    private lateinit var server: MockWebServer // the fake server

    @Before fun setUp() { // before each test
        prefs().edit().clear().commit() // start with nothing saved
        server = MockWebServer().also { it.start() } // start the fake server
        app.getSharedPreferences("kiosk", Context.MODE_PRIVATE).edit().putString("server", server.url("/").toString().trimEnd('/')).commit() // point the app at it
    } // end of setUp

    @After fun tearDown() { server.shutdown() } // stop the fake server

    @Test fun aSavedSignInIsStillThereForANewStoreOnTheSameFile() { // like the app being killed and opened again
        SessionStore(prefs(), ReverseSealer).save(SavedSession("tok-1", user = kemi)) // save with one store...
        val again = SessionStore(prefs(), ReverseSealer).load() // ...read with a brand new one (new process)
        assertEquals("tok-1", again?.token) // same token
        assertEquals("Kemi Okon", again?.user?.name) // same person
        assertEquals(false, prefs().getString("session", "")!!.contains("tok-1")) // the file never holds the plain token
    } // end of test

    @Test fun signOutForgetsIt() { // Sign out = gone
        val store = SessionStore(prefs(), ReverseSealer) // a store
        store.save(SavedSession("tok-1", guest = ada)) // save Ada
        store.clear() // sign out
        assertNull(SessionStore(prefs(), ReverseSealer).load()) // nothing left, even for a new store
    } // end of test

    @Test fun withNoWorkingKeystoreTheSignInStillSurvives() { // v1.3.1: Dave's bug: a phone where the Keystore fails
        val store = SessionStore(prefs(), BrokenSealer) // the lock can't lock
        store.save(SavedSession("tok-1", user = kemi)) // sign in
        assertEquals("plain", store.lastSaveMode) // it fell back to the private file
        assertEquals("tok-1", SessionStore(prefs(), BrokenSealer).load()?.token) // and a "restarted app" still finds it
    } // end of test

    @Test fun aLockThatSealsButCantOpenFallsBackToo() { // v1.3.1: a Keystore that locks but can't unlock (seen on some phones)
        val halfBroken = object : Sealer { override fun seal(plain: String) = "x"; override fun open(sealed: String): String? = null } // locks, never unlocks
        val store = SessionStore(prefs(), halfBroken) // the store
        store.save(SavedSession("tok-2", guest = ada)) // sign in
        assertEquals("plain", store.lastSaveMode) // the double-check caught it
        assertEquals("Ada Johnson", SessionStore(prefs(), halfBroken).load()?.guest?.name) // still signed in after a restart
    } // end of test

    @Test fun aSaveThatCantBeUnlockedRightNowIsKeptForNextTime() { // v1.3.1: a Keystore hiccup at start-up must not delete the sign-in
        prefs().edit().putString("session", "locked:garbage").commit() // something we can't unlock right now
        assertNull(SessionStore(prefs(), ReverseSealer).load()) // shows the first screen for now...
        assertEquals("locked:garbage", prefs().getString("session", null)) // ...but nothing was deleted
    } // end of test

    @Test fun theRealKeystoreSealerCodeLocksAndUnlocksAndSavesTheIvLength() { // v1.3.1: the real cipher code, with a plain AES key instead of the Keystore
        val key = javax.crypto.KeyGenerator.getInstance("AES").apply { init(256) }.generateKey() // a normal AES-256 key (Robolectric has no Android Keystore)
        val sealer = com.officialdev.eventkiosk.data.KeystoreSealer(keyProvider = { key }) // the real sealer code
        val locked = sealer.seal("""{"token":"t"}""")!! // lock some JSON
        assertEquals(true, locked.startsWith("v2.")) // the 1.3.1 layout
        val bytes = android.util.Base64.decode(locked.removePrefix("v2."), android.util.Base64.NO_WRAP) // look inside
        assertEquals(12, bytes[0].toInt()) // the IV length is saved in front
        assertEquals("""{"token":"t"}""", sealer.open(locked)) // and it unlocks again
        val tampered = "v2." + android.util.Base64.encodeToString(bytes.also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() }, android.util.Base64.NO_WRAP) // change one byte
        assertNull(sealer.open(tampered)) // GCM notices and refuses
        val store = SessionStore(prefs(), sealer) // the store with the real sealer code
        store.save(SavedSession("tok-3", user = kemi)) // sign in
        assertEquals("locked", store.lastSaveMode) // locked, not plain
        assertEquals("tok-3", SessionStore(prefs(), sealer).load()?.token) // and found again after a "restart"
    } // end of test

    @Test fun aSaveFromApp130IsStillRead() { // v1.3.1: updating the app must not sign anyone out
        val key = javax.crypto.KeyGenerator.getInstance("AES").apply { init(256) }.generateKey() // the same key 1.3.0 made
        val c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding").apply { init(javax.crypto.Cipher.ENCRYPT_MODE, key) } // how 1.3.0 locked it
        val json = """{"token":"old","user":{"id":2,"name":"Kemi Okon","role":"staff"}}""" // a 1.3.0 save
        val old = android.util.Base64.encodeToString(c.iv + c.doFinal(json.toByteArray()), android.util.Base64.NO_WRAP) // 12-byte IV in front, no marker
        prefs().edit().putString("session", old).commit() // as 1.3.0 left it on the phone
        val loaded = SessionStore(prefs(), com.officialdev.eventkiosk.data.KeystoreSealer(keyProvider = { key })).load() // 1.3.1 reads it
        assertEquals("old", loaded?.token) // still signed in
    } // end of test

    @Test fun aKeystoreThatThrowsFallsBackInsteadOfLosingTheSignIn() { // v1.3.1: e.g. "alias exists but is not a readable secret key"
        val sealer = com.officialdev.eventkiosk.data.KeystoreSealer(keyProvider = { throw IllegalStateException("Keystore broken") }) // every call fails
        val store = SessionStore(prefs(), sealer) // the store
        store.save(SavedSession("tok-4", user = kemi)) // sign in
        assertEquals("plain", store.lastSaveMode) // fell back
        assertEquals("tok-4", SessionStore(prefs(), sealer).load()?.token) // still there after a restart
    } // end of test

    private fun idleUntil(check: () -> Boolean) { // waits for background work in the view model
        val end = System.currentTimeMillis() + 10_000 // up to 10 seconds
        while (!check() && System.currentTimeMillis() < end) { ShadowLooper.idleMainLooper(); Thread.sleep(20) } // keep running main-thread work
        ShadowLooper.idleMainLooper() // one last time
    } // end of idleUntil

    @Test fun aRestartedAppOpensStraightOnTheStaffScreenAndRenewsTheToken() { // process death -> back where you were
        val store = SessionStore(prefs(), ReverseSealer) // the phone's saved sign-in
        store.save(SavedSession("old-token", user = kemi)) // Kemi was signed in before the app was killed
        server.enqueue(MockResponse().setBody("""{"token":"new-token","user":{"id":2,"name":"Kemi Okon","email":"staff@kiosk.test","role":"staff"}}""")) // GET /api/auth/session
        server.enqueue(MockResponse().setBody("[]")) // GET /api/staff/orders
        val vm = AppViewModel(app, SessionStore(prefs(), ReverseSealer)) // a brand new app process
        assertEquals(Screen.LiveOrders, vm.screen) // straight back to Live orders, no sign-in screen
        assertEquals("Kemi Okon", vm.user?.name) // as Kemi
        idleUntil { SessionStore(prefs(), ReverseSealer).load()?.token == "new-token" } // wait for the server check
        val first = server.takeRequest() // the first thing the app asked
        assertEquals("/api/auth/session", first.path) // "am I still signed in?"
        assertEquals("Bearer old-token", first.getHeader("Authorization")) // with the saved token
        assertEquals("new-token", SessionStore(prefs(), ReverseSealer).load()?.token) // the renewed token was saved
    } // end of test

    @Test fun aGuestComesBackToTheirSeatAfterARestart() { // same for guests
        SessionStore(prefs(), ReverseSealer).save(SavedSession("g-token", guest = ada)) // Ada was signed in
        server.enqueue(MockResponse().setBody("""{"token":"g-token-2","guest":{"id":1,"name":"Ada Johnson","table":4,"seat":3,"inviteCode":"RVPB-XQMT"}}""")) // session
        server.enqueue(MockResponse().setBody("[]")) // menu
        server.enqueue(MockResponse().setBody("[]")) // orders
        val vm = AppViewModel(app, SessionStore(prefs(), ReverseSealer)) // new process
        assertEquals(Screen.YourSeat, vm.screen) // her seat
        assertEquals("Ada Johnson", vm.guest?.name) // as Ada
    } // end of test

    @Test fun ifTheServerSaysTheSessionEndedTheAppSignsOutAndForgetsIt() { // suspended, deleted or a new invite code
        SessionStore(prefs(), ReverseSealer).save(SavedSession("old-token", user = kemi)) // saved sign-in
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"Your session has ended. Please sign in again.","ended":true}""")) // the server says no
        val vm = AppViewModel(app, SessionStore(prefs(), ReverseSealer)) // new process
        idleUntil { vm.user == null } // wait for the check
        assertEquals(Screen.EnterCode, vm.screen) // back to the first screen
        assertNull(SessionStore(prefs(), ReverseSealer).load()) // and nothing saved any more
    } // end of test

    @Test fun noNetworkKeepsYouSignedIn() { // a venue with patchy Wi-Fi must not sign people out
        SessionStore(prefs(), ReverseSealer).save(SavedSession("old-token", user = kemi)) // saved sign-in
        server.shutdown() // the server can't be reached
        val vm = AppViewModel(app, SessionStore(prefs(), ReverseSealer)) // new process
        repeat(20) { ShadowLooper.idleMainLooper(); Thread.sleep(50) } // give the check time to fail
        assertEquals(Screen.LiveOrders, vm.screen) // still on Live orders
        assertEquals("old-token", SessionStore(prefs(), ReverseSealer).load()?.token) // still saved
        server = MockWebServer().also { it.start() } // a fresh one so tearDown has something to stop
    } // end of test

    private fun restartWith(reply: MockResponse): AppViewModel { // Kemi was signed in; the app restarts and the session check gets [reply]
        SessionStore(prefs(), ReverseSealer).save(SavedSession("old-token", user = kemi)) // saved sign-in
        server.enqueue(reply) // what the "server" (or ngrok, or a proxy) answers
        val vm = AppViewModel(app, SessionStore(prefs(), ReverseSealer)) // new process
        idleUntil { server.requestCount >= 1 } // the check was sent
        repeat(10) { ShadowLooper.idleMainLooper(); Thread.sleep(30) } // let the answer be handled
        return vm // hand it back
    } // end of restartWith

    @Test fun anNgrokOrProxyHtmlPageWith401DoesNotSignOut() { // v1.3.1: not our server talking
        val vm = restartWith(MockResponse().setResponseCode(401).setHeader("Content-Type", "text/html").setBody("<html>Visit Site</html>")) // an HTML 401
        assertEquals(Screen.LiveOrders, vm.screen) // still on Live orders
        assertEquals("old-token", SessionStore(prefs(), ReverseSealer).load()?.token) // still saved
    } // end of test

    @Test fun anNgrokErrorWithJsonDoesNotSignOut() { // v1.3.1: ngrok marks its own errors with an "ngrok-error-code" header
        val vm = restartWith(MockResponse().setResponseCode(403).setHeader("ngrok-error-code", "ERR_NGROK_123").setBody("""{"error":"ngrok says no"}""")) // ngrok's error
        assertEquals(Screen.LiveOrders, vm.screen) // still signed in
        assertEquals("old-token", SessionStore(prefs(), ReverseSealer).load()?.token) // still saved
    } // end of test

    @Test fun anOlderServerWithoutTheSessionRouteDoesNotSignOut() { // v1.3.1: a server that wasn't updated answers 404
        val vm = restartWith(MockResponse().setResponseCode(404).setBody("""{"error":"Not found"}""")) // no such route
        assertEquals(Screen.LiveOrders, vm.screen) // still signed in
        assertEquals("old-token", SessionStore(prefs(), ReverseSealer).load()?.token) // still saved
    } // end of test

    @Test fun ourOwn403OnTheCheckDoesNotSignOut() { // v1.3.1: 403 means "not allowed to do this", not "signed out"
        val vm = restartWith(MockResponse().setResponseCode(403).setBody("""{"error":"Sorry, you don't have access to this."}""")) // a forbidden answer
        assertEquals(Screen.LiveOrders, vm.screen) // still signed in
    } // end of test

    @Test fun ourOwnExpired401SignsOut() { // v1.3.1: our server's JSON 401 is a real "sign in again"
        val vm = restartWith(MockResponse().setResponseCode(401).setBody("""{"error":"Your session has expired. Please sign in again."}""")) // expired token
        idleUntil { vm.user == null } // wait
        assertEquals(Screen.EnterCode, vm.screen) // back to the first screen
        assertNull(SessionStore(prefs(), ReverseSealer).load()) // forgotten
    } // end of test

    @Test fun calendarDatesDoNotShiftADay() { // the date picker works in UTC milliseconds
        val ms = DateText.toMillis("2027-02-14")!! // a day -> milliseconds
        assertEquals("2027-02-14", DateText.fromMillis(ms)) // and back, same day
        assertEquals("Sun, 14 Feb 2027", DateText.friendly("2027-02-14")) // the friendly label
        assertNull(DateText.toMillis("14/02/2027")) // a wrongly typed date is refused
    } // end of test
} // end of SessionPersistenceTest
