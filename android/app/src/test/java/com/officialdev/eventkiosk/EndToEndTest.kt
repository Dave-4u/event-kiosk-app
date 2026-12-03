package com.officialdev.eventkiosk // same package as the app

import android.app.Application // the running app
import android.content.Context // to open saved settings
import android.graphics.Bitmap // a picture in memory
import android.graphics.Canvas // something to draw a picture on
import androidx.activity.ComponentActivity // a blank screen to host our UI
import androidx.compose.ui.test.ExperimentalTestApi // allows the newer wait helpers
import androidx.compose.ui.test.assertIsDisplayed // "this must be on screen"
import androidx.compose.ui.test.hasContentDescription // match by screen-reader label
import androidx.compose.ui.test.hasText // match by text
import androidx.compose.ui.test.junit4.createAndroidComposeRule // draws our UI inside a real Activity
import androidx.compose.ui.test.onAllNodesWithText // find all by text
import androidx.compose.ui.test.onNodeWithContentDescription // find one by label
import androidx.compose.ui.test.onNodeWithTag // find one by test tag
import androidx.compose.ui.test.onNodeWithText // find one by text
import androidx.compose.ui.test.performClick // tap
import androidx.compose.ui.test.performTextInput // type
import androidx.test.core.app.ApplicationProvider // gives us the app in tests
import com.officialdev.eventkiosk.ui.theme.KioskTheme // our theme
import okhttp3.MediaType.Companion.toMediaType // "application/json"
import okhttp3.OkHttpClient // HTTP client (acts as "another phone")
import okhttp3.Request // one request
import okhttp3.RequestBody.Companion.toRequestBody // text -> request body
import org.json.JSONObject // read JSON answers
import org.junit.Assert.assertEquals // "these must be equal"
import org.junit.Assume.assumeTrue // skip the test if a condition is false
import org.junit.Before // runs before each test
import org.junit.FixMethodOrder // run tests in name order
import org.junit.Rule // a JUnit rule
import org.junit.Test // marks a test
import org.junit.runner.RunWith // choose the runner
import org.junit.runners.MethodSorters // sort order options
import org.robolectric.RobolectricTestRunner // runs Android code on a computer
import org.robolectric.annotation.Config // Android version + screen size
import org.robolectric.annotation.GraphicsMode // real drawing, so screenshots look right
import org.robolectric.shadows.ShadowLooper // lets us run waiting main-thread work
import java.io.File // files for screenshots

/**
 * End-to-end: the real app screens + the real Node.js server + the real MySQL database.
 * Runs only when KIOSK_E2E_URL is set (see scripts/e2e-android.sh). Saves screenshots too.
 */
@OptIn(ExperimentalTestApi::class) // we use waitUntilAtLeastOneExists
@RunWith(RobolectricTestRunner::class) // use Robolectric
@GraphicsMode(GraphicsMode.Mode.NATIVE) // draw for real (needed for screenshots)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi") // Android 14, 360 x 800 phone like the Figma frames
@FixMethodOrder(MethodSorters.NAME_ASCENDING) // a_, b_, c_ order: guest, then staff, then admin
class EndToEndTest { // start of the class
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>() // a real screen to draw on

    private val url = System.getProperty("kioskE2eUrl").orEmpty() // the server address (empty = skip)
    private val shots = File(System.getProperty("kioskShotsDir") ?: "build/e2e-screens") // where screenshots go
    private val http = OkHttpClient() // our "second phone"
    private lateinit var vm: AppViewModel // the app's brain for this test

    @Before fun setUp() { // before each test
        org.robolectric.shadows.ShadowLog.stream = System.out // show app logs in the test output
        assumeTrue("Set KIOSK_E2E_URL to run end-to-end tests", url.isNotEmpty()) // skip if no server
        val app = ApplicationProvider.getApplicationContext<Application>() // the app
        app.getSharedPreferences("kiosk", Context.MODE_PRIVATE).edit().putString("server", url).commit() // point it at the test server
        vm = AppViewModel(app) // a fresh brain
        rule.setContent { KioskTheme { KioskApp(vm) } } // show the real app
    } // end of setUp

    private fun waitText(text: String, timeout: Long = 15_000) = // wait until some text is on screen
        rule.waitUntilAtLeastOneExists(hasText(text, substring = true), timeout) // up to 15 s

    private fun waitVm(timeout: Long = 10_000, check: () -> Boolean) = // wait until the app's state is right
        rule.waitUntil(timeout) { ShadowLooper.idleMainLooper(); check() } // run pending main-thread work each time (Robolectric needs that)

    private fun shot(name: String) { // saves a screenshot
        rule.waitForIdle() // let the screen settle
        Thread.sleep(400) // let small animations finish
        rule.mainClock.advanceTimeBy(1000) // move animation time forward
        shots.mkdirs() // make the folder
        val view = rule.activity.window.decorView // the whole window
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888) // empty picture of the same size
        rule.runOnUiThread { view.draw(Canvas(bmp)) } // draw the window into it
        File(shots, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } // save as PNG
    } // end of shot

    private fun api(method: String, path: String, body: String?, token: String? = null): JSONObject { // calls the server like another phone
        val b = Request.Builder().url(url + path) // the address
        token?.let { b.header("Authorization", "Bearer $it") } // the token, if any
        b.method(method, body?.toRequestBody("application/json".toMediaType())) // method + body
        http.newCall(b.build()).execute().use { r -> // send it
            val t = r.body!!.string() // the answer
            check(r.isSuccessful) { "$path -> ${r.code} $t" } // fail loudly if it didn't work
            return JSONObject(t) // hand back the JSON
        } // end of use
    } // end of api
    private fun staffToken() = api("POST", "/api/auth/login", """{"email":"staff@kiosk.test","password":"Staff@Kiosk2026"}""").getString("token") // Kemi's token
    private fun guestToken(code: String) = api("POST", "/api/auth/guest", """{"code":"$code"}""").getString("token") // a guest's token

    @Test fun a_guestOrdersAndWatchesStatusChangeLive() { // the guest journey
        shot("01-enter-invite-code") // first screen
        rule.onNodeWithTag("codeField").performTextInput("rvpb-xqmt") // Ada types her code in small letters
        rule.onNodeWithText("Continue").performClick() // tap Continue
        waitText("Welcome, Ada!") // seat screen
        rule.onNodeWithText("Table").assertExists() // shows the table
        shot("02-your-seat") // screenshot

        rule.onNodeWithText("See the menu").performClick() // open the menu
        waitText("Jollof Rice") // menu loaded
        rule.onNodeWithText("Finished for now — sorry!").assertExists() // Bottled Water greyed out
        rule.onNodeWithContentDescription("Add one Jollof Rice").performClick() // + jollof
        rule.onNodeWithContentDescription("Add one Jollof Rice").performClick() // + jollof
        rule.onNodeWithContentDescription("Add one Chapman").performClick() // + chapman
        rule.waitUntilAtLeastOneExists(hasText("Review order (3)")) // button counts 3
        assertEquals(0, rule.onAllNodesWithText("Add one Bottled Water").fetchSemanticsNodes().size) // no + for water
        shot("03-menu") // screenshot

        rule.onNodeWithText("Review order (3)").performClick() // open Confirm
        waitText("Confirm order") // Confirm screen
        rule.onNodeWithText("Table 4 · Seat 3").assertExists() // shows where it's going
        shot("04-confirm-order") // screenshot
        rule.onNodeWithText("Edit").performClick() // Edit goes back to the menu
        waitText("Review order (3)") // the tray is still there
        rule.onNodeWithText("Review order (3)").performClick() // back to Confirm
        waitText("Place order") // ready
        rule.onNodeWithText("Place order").performClick() // send it

        waitText("Got it, Ada!") // status screen: received
        waitVm { vm.liveConnected } // live connection is up
        shot("05-order-status-received") // screenshot

        val orderId = vm.myOrders.first().id // the order we just placed
        val staff = staffToken() // a staff member on another phone
        api("POST", "/api/staff/orders/$orderId/take", "{}", staff) // they take it
        waitText("On its way to you") // arrived live over Socket.IO, nobody tapped refresh
        shot("06-order-status-being-handled") // screenshot
        api("POST", "/api/staff/orders/$orderId/resolve", "{}", staff) // they deliver it
        waitText("Enjoy your meal!") // arrived live
        shot("07-order-status-resolved") // screenshot

        // v1.3: the resolved order stays on Ada's page, and she can complain to the person who resolved it
        rule.onNodeWithTag("complainButton").performClick() // "Tell us what happened"
        rule.onNodeWithTag("complaintField").performTextInput("The jollof came cold") // her words
        rule.onNodeWithTag("sendComplaint").performClick() // send it
        waitText("We've passed it on") // confirmation on her screen
        waitText("Kemi resolved this order") // and it names who will come back
        shot("07b-guest-complained") // screenshot
        api("POST", "/api/staff/orders/$orderId/rectify", "{}", staff) // Kemi (who resolved it) sorts it on her phone
        waitText("put it right after you told us") // arrived live
        vm.back() // back to Ada's seat page
        waitText("Your orders") // the list of her orders
        rule.onNodeWithTag("myOrder-$orderId").assertExists() // the resolved order is still there
        assertEquals(0, rule.onAllNodesWithText("Share my invite card").fetchSemanticsNodes().size) // v1.3: no share card on the guest's own page
        assertEquals(0, rule.onAllNodesWithText("Your seat").fetchSemanticsNodes().size) // v1.3: no "Your seat" heading
        shot("07c-guest-orders-stay") // screenshot
    } // end of test

    @Test fun b_staffSeesNewOrderLiveTakesAndResolvesIt() { // the staff journey
        rule.onNodeWithText("Catering staff and admins sign in here →").performClick() // open staff login
        waitText("Event Kiosk Staff") // login screen
        rule.onNodeWithTag("email").performTextInput("staff@kiosk.test") // type email
        rule.onNodeWithTag("password").performTextInput("Staff@Kiosk2026") // type password
        shot("08-staff-login") // screenshot (password shows as dots)
        rule.onNodeWithText("Sign in").performClick() // sign in
        waitText("Live orders") // list screen

        val emeka = guestToken("DSJE-8WM4") // Emeka on his own phone
        api("POST", "/api/guest/orders", """{"items":[{"menuItemId":3,"qty":2},{"menuItemId":4,"qty":2}]}""", emeka) // he orders
        waitText("Table 4, Seat 4") // it popped up live, no refresh
        waitText("New order") // with a friendly banner
        shot("09-live-orders") // screenshot

        rule.onNodeWithText("Take order").performClick() // take it
        waitText("Mark as resolved") // detail screen
        shot("10-order-detail") // screenshot
        rule.onNodeWithText("Mark as resolved").performClick() // deliver it
        waitText("resolved", 15_000) // resolved screen
        waitText("Back to orders") // with its button
        shot("11-order-resolved") // screenshot
        rule.onNodeWithText("Back to orders").performClick() // back
        waitText("Live orders") // list again
    } // end of test

    @Test fun c_adminScreens() { // the admin journey
        rule.onNodeWithText("Catering staff and admins sign in here →").performClick() // open login
        waitText("Event Kiosk Staff") // login screen
        rule.onNodeWithTag("email").performTextInput("admin@kiosk.test") // admin email
        rule.onNodeWithTag("password").performTextInput("Admin@Kiosk2026") // admin password
        rule.onNodeWithText("Sign in").performClick() // sign in
        waitText("Dashboard") // dashboard
        waitText("Orders today") // stat cards
        waitVm { vm.stats.latest.isNotEmpty() } // numbers loaded
        shot("12-admin-dashboard") // screenshot

        rule.onNode(hasText("Events") and !hasText("calendar", substring = true)).performClick() // Events tab
        waitText("on the calendar") // events screen
        waitText("Johnson Wedding") // list loaded
        shot("13-admin-events") // screenshot

        rule.onNodeWithText("Guests").performClick() // Guests tab
        waitText("RVPB-XQMT") // Ada's code shown
        shot("14-admin-guests-codes") // screenshot

        rule.onNodeWithText("Menu").performClick() // Menu tab
        waitText("Switch off anything that runs out") // menu screen
        waitText("Bottled Water") // list loaded
        shot("15-admin-menu") // screenshot

        rule.onNodeWithText("Orders").performClick() // Orders tab
        waitText("shown") // orders screen
        waitVm { vm.adminOrders.size >= 2 } // both orders loaded
        shot("16-admin-orders") // screenshot

        rule.onNodeWithText("Home").performClick() // back Home
        waitText("Dashboard") // dashboard
        rule.onNode(hasContentDescription("Staff")).performClick() // Staff button
        waitText("Kemi Okon") // staff list loaded
        shot("17-admin-staff") // screenshot
    } // end of test

    @Test fun d_newPersonSignsUpAndMustWaitForApproval() { // the sign-up journey
        waitText("Working at this event?") // first screen
        rule.onNodeWithText("Catering staff and admins sign in here", substring = true).performClick() // open staff login
        rule.onNodeWithTag("createAccount").performClick() // "Create account"
        waitText("Join the team") // sign-up screen
        rule.onNodeWithTag("roleStaff").performClick() // joining as staff
        rule.onNodeWithTag("suName").performTextInput("Chioma Eze") // name
        rule.onNodeWithTag("suEmail").performTextInput(NEW_EMAIL) // email
        rule.onNodeWithTag("suPassword").performTextInput(NEW_PASSWORD) // password (shows as dots)
        rule.onNodeWithTag("suAgain").performTextInput(NEW_PASSWORD) // again
        shot("18-create-account") // screenshot
        rule.onNodeWithText("Send request").performClick() // send it
        waitText("Request sent, Chioma!") // the waiting screen
        shot("19-request-sent") // screenshot
        rule.onNodeWithTag("backToSignIn").performClick() // back to sign in
        rule.onNodeWithTag("email").performTextInput(NEW_EMAIL) // type the new email
        rule.onNodeWithTag("password").performTextInput(NEW_PASSWORD) // and the right password
        rule.onNodeWithText("Sign in").performClick() // try to sign in
        waitText("waiting for approval") // kind "not yet" banner
        shot("20-waiting-for-approval") // screenshot
        assertEquals(null, vm.user) // not signed in
    } // end of test

    @Test fun e_mainAdminApprovesTheRequestLive() { // the owner's side
        waitText("Working at this event?") // first screen
        rule.onNodeWithText("Catering staff and admins sign in here", substring = true).performClick() // open staff login
        rule.onNodeWithTag("email").performTextInput("admin@kiosk.test") // the demo main admin
        rule.onNodeWithTag("password").performTextInput("Admin@Kiosk2026") // demo password (from seed.sql)
        rule.onNodeWithText("Sign in").performClick() // sign in
        waitText("is waiting to join") // the nudge card on the dashboard
        shot("21-admin-waiting-nudge") // screenshot
        rule.onNodeWithTag("pendingNudge").performClick() // open Staff
        waitText("Waiting for approval (1)") // the requests section
        shot("22-admin-requests") // screenshot
        val id = vm.pendingAccounts.first { it.email == NEW_EMAIL }.id // the request's id
        rule.onNodeWithTag("approve-$id").performClick() // Approve
        waitVm { vm.pendingAccounts.isEmpty() && vm.staffList.any { it.email == NEW_EMAIL } } // moved to the team
        shot("23-admin-approved") // screenshot
        val login = api("POST", "/api/auth/login", """{"email":"$NEW_EMAIL","password":"$NEW_PASSWORD"}""") // the new person signs in
        assertEquals("staff", login.getJSONObject("user").getString("role")) // as staff
    } // end of test

    @Test fun f_guestOpensInviteLinkAndLandsOnSeat() { // a tapped invite link signs the guest in
        waitText("Welcome!") // first screen
        vm.openInvite("RVPB-XQMT") // as if they tapped eventkiosk://invite?code=RVPB-XQMT
        waitText("Welcome, Ada!") // Your Seat, already signed in
        assertEquals(0, rule.onAllNodesWithText("Share my invite card").fetchSemanticsNodes().size) // v1.3: the share card is admin-only now
        shot("24-opened-from-invite-link") // screenshot
    } // end of test

    private fun adminSignIn() { // signs the demo main admin in through the real screens
        rule.onNodeWithText("Catering staff and admins sign in here", substring = true).performClick() // open staff login
        rule.onNodeWithTag("email").performTextInput("admin@kiosk.test") // the demo main admin
        rule.onNodeWithTag("password").performTextInput("Admin@Kiosk2026") // demo password (from seed.sql)
        rule.onNodeWithText("Sign in").performClick() // sign in
        waitText("Dashboard") // in
    } // end of adminSignIn

    @Test fun g_adminActivityShowsWhoResolvedEachOrder() { // v1.3 item 9
        adminSignIn() // sign in
        rule.onNodeWithTag("openActivity").performClick() // "See all →"
        waitText("Who took and who resolved each order") // the Activity screen
        waitVm { vm.activity.isNotEmpty() } // loaded
        waitText("Resolved by Kemi Okon") // the orders resolved in a_ and b_ name Kemi
        shot("25-admin-activity") // screenshot
    } // end of test

    @Test fun h_newEventGetsTheDefaultMenuAndCanBeDeleted() { // v1.3 items 4, 5 and 6
        adminSignIn() // sign in
        var done = false // set when the event is saved
        rule.runOnUiThread { vm.addEvent("Test Party", "Lekki", "2027-02-14") { done = true } } // what the dialog's Save does (the date comes from the calendar)
        waitVm { done } // saved
        val ev = vm.events.first { it.name == "Test Party" } // the new event
        val admin = api("POST", "/api/auth/login", """{"email":"admin@kiosk.test","password":"Admin@Kiosk2026"}""").getString("token") // the admin's token
        val menu = org.json.JSONArray(rawGet("/api/admin/menu?eventId=${ev.id}", admin)) // its menu, straight from the server
        assertEquals(true, menu.length() >= 100) // it started with the default menu
        rule.runOnUiThread { vm.deleteEvent(ev) } // what the bin + "Delete event" does
        waitVm { vm.events.none { it.id == ev.id } } // gone from the list
        assertEquals(0, org.json.JSONArray(rawGet("/api/admin/events", admin)).let { a -> (0 until a.length()).count { a.getJSONObject(it).getInt("id") == ev.id } }) // and from the database
    } // end of test

    @Test fun i_signInSurvivesTheAppBeingKilled() { // v1.3 item 1, against the real server
        val store = com.officialdev.eventkiosk.data.SessionStore(ApplicationProvider.getApplicationContext<Application>().getSharedPreferences("e2e_session", Context.MODE_PRIVATE), TestSealer) // a store with a test lock (no Keystore in Robolectric)
        store.clear() // start clean
        val first = AppViewModel(ApplicationProvider.getApplicationContext(), store) // the first app process
        rule.runOnUiThread { first.enterCode("RVPB-XQMT") } // Ada signs in
        waitVm { first.guest != null } // in
        val second = AppViewModel(ApplicationProvider.getApplicationContext(), store) // the app was killed and opened again
        assertEquals(Screen.YourSeat, second.screen) // straight to her seat
        assertEquals("Ada Johnson", second.guest?.name) // as Ada
        waitVm { store.load()?.token != null && second.myOrders.isNotEmpty() } // the server agreed and sent her orders
        rule.runOnUiThread { second.signOut() } // Sign out
        assertEquals(null, store.load()) // forgotten
    } // end of test

    @Test fun j_dashboardComplaintBannerFollowsLiveUpdates() { // v1.3.1 (Dave's bug 2): no refresh needed
        val emeka = guestToken("DSJE-8WM4") // Emeka on his own phone
        val placed = api("POST", "/api/guest/orders", """{"items":[{"menuItemId":1,"qty":1}]}""", emeka) // he orders
        val id = placed.getInt("id") // its number
        val staff = staffToken() // Kemi on her phone
        api("POST", "/api/staff/orders/$id/take", "{}", staff) // she takes it
        api("POST", "/api/staff/orders/$id/resolve", "{}", staff) // and resolves it (1.3 saves her as the resolver)
        adminSignIn() // Dave opens the dashboard
        waitVm { vm.stats.latest.any { it.id == id } } // the order is in Latest activity
        val before = vm.stats.openComplaints // complaints already waiting (normally 0)
        api("POST", "/api/guest/orders/$id/complaint", """{"message":"It was cold"}""", emeka) // Emeka complains on his phone
        waitVm { vm.stats.openComplaints == before + 1 } // the count went up live
        rule.waitUntilAtLeastOneExists(hasTestTagCompat("complaintBanner"), 10_000) // and the pink banner is on screen
        shot("26-dashboard-complaint-live") // screenshot
        api("POST", "/api/staff/orders/$id/rectify", "{}", staff) // Kemi sorts it on her phone
        waitVm { vm.stats.openComplaints == before } // the count went back down live, nobody tapped refresh
        waitVm { vm.stats.latest.first { it.id == id }.complaint?.fixedBy?.name == "Kemi Okon" } // the row knows who sorted it
        waitText("Sorted by Kemi Okon") // and says so on screen
        assertEquals("Kemi Okon", vm.stats.latest.first { it.id == id }.resolvedBy?.name) // a 1.3 resolve always records the resolver
        if (before == 0) assertEquals(0, rule.onAllNodes(hasTestTagCompat("complaintBanner")).fetchSemanticsNodes().size) // banner gone
        shot("27-dashboard-complaint-sorted") // screenshot
    } // end of test

    private fun hasTestTagCompat(tag: String) = androidx.compose.ui.test.hasTestTag(tag) // finds a node by its test tag

    private object TestSealer : com.officialdev.eventkiosk.data.Sealer { // a stand-in lock for tests only
        override fun seal(plain: String) = plain.reversed() // "lock"
        override fun open(sealed: String) = sealed.reversed() // "unlock"
    } // end of TestSealer

    private fun rawGet(path: String, token: String): String = // GET that returns the raw text (for JSON lists)
        http.newCall(Request.Builder().url(url + path).header("Authorization", "Bearer $token").build()).execute().use { it.body!!.string() } // send and read

    companion object { // shared by the sign-up tests above
        private val NEW_EMAIL = "chioma.${System.currentTimeMillis()}@kiosk.test" // a fresh email every run
        private const val NEW_PASSWORD = "Waiter2026Ok" // a test-only password for the made-up person
    } // end of companion
} // end of EndToEndTest
