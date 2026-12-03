package com.officialdev.eventkiosk // same package as the app

import android.app.Application // the running app
import android.content.Context // to open saved settings
import androidx.activity.ComponentActivity // a blank screen to host our UI
import androidx.compose.ui.test.ExperimentalTestApi // allows waitUntil helpers
import androidx.compose.ui.test.assertIsDisplayed // "this must be on screen"
import androidx.compose.ui.test.junit4.createAndroidComposeRule // draws our UI inside a real Activity
import androidx.compose.ui.test.onNodeWithText // find by text
import androidx.compose.ui.test.onAllNodesWithText // v1.3: count nodes with some text
import androidx.compose.ui.test.assertCountEquals // v1.3: "there must be exactly N"
import androidx.test.core.app.ApplicationProvider // gives us the app in tests
import com.officialdev.eventkiosk.ui.theme.KioskTheme // our theme
import okhttp3.mockwebserver.MockResponse // a pretend server answer
import okhttp3.mockwebserver.MockWebServer // a pretend server
import org.junit.After // runs after the test
import org.junit.Assert.assertEquals // "these must be equal"
import org.junit.Assert.assertNull // "this must be null"
import org.junit.Before // runs before the test
import org.junit.Rule // a JUnit rule
import org.junit.Test // marks a test
import org.junit.runner.RunWith // choose the runner
import org.robolectric.RobolectricTestRunner // runs Android code on a computer
import org.robolectric.annotation.Config // Android version + screen size

/**
 * The guest taps an invite link: we sign them in with their code and take them to Your Seat.
 * The server is a pretend one, so this test always runs (it doesn't need the real database).
 */
@OptIn(ExperimentalTestApi::class) // waitUntil
@RunWith(RobolectricTestRunner::class) // use Robolectric
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi") // a phone-sized screen
class InviteDeepLinkTest { // start of the class
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>() // a real screen to draw on

    private lateinit var server: MockWebServer // the pretend kiosk server
    private lateinit var vm: AppViewModel // the app's brain

    @Before fun setUp() { // before the test
        server = MockWebServer() // a fake server
        server.start() // start it
        val app = ApplicationProvider.getApplicationContext<Application>() // the app
        app.getSharedPreferences("kiosk", Context.MODE_PRIVATE).edit().putString("server", server.url("/").toString().trimEnd('/')).commit() // point the app at it
        vm = AppViewModel(app) // a fresh brain
        rule.setContent { KioskTheme { KioskApp(vm) } } // show the real app (starts on "Welcome!")
    } // end of setUp

    @After fun tearDown() { server.shutdown() } // stop the fake server

    private fun enqueueLogin() { // the three answers enterCode expects after a good code
        server.enqueue(MockResponse().setBody( // POST /api/auth/guest
            """{"token":"guest-token","guest":{"id":1,"name":"Ada Johnson","table":4,"seat":3,"inviteCode":"RVPB-XQMT",""" + // token + Ada
                """"event":{"id":1,"name":"Johnson Wedding","venue":"Eko Hotel, Victoria Island","date":"2026-12-12"}}}""" // her event
        )) // end of login
        server.enqueue(MockResponse().setBody("[]")) // GET /api/guest/menu
        server.enqueue(MockResponse().setBody("[]")) // GET /api/guest/orders
    } // end of enqueueLogin

    private fun waitUntilGuest(timeout: Long = 10_000) = // wait until sign-in has finished
        rule.waitUntil(timeout) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); vm.guest != null } // run main-thread work each time

    @Test fun openingAnInviteLinkSignsTheGuestInAndShowsTheirSeat() { // the happy path
        rule.onNodeWithText("Welcome!").assertIsDisplayed() // we start on the code screen
        enqueueLogin() // the server will accept Ada's code
        vm.openInvite("rvpb-xqmt") // as if MainActivity had read eventkiosk://invite?code=rvpb-xqmt
        waitUntilGuest() // wait for the server
        assertEquals("Ada Johnson", vm.guest?.name) // we signed Ada in
        assertEquals(Screen.YourSeat, vm.screen) // and took her to her seat
        rule.onNodeWithText("Welcome, Ada!").assertIsDisplayed() // the greeting is on screen
        rule.onAllNodesWithText("Share my invite card").assertCountEquals(0) // v1.3: the guest's own screen has no share card any more (admins share invites)
        rule.onAllNodesWithText("Your seat").assertCountEquals(0) // v1.3: the "Your seat" heading is gone too
        rule.onNodeWithText("Table").assertIsDisplayed() // her table
    } // end of test

    @Test fun openingTheSameLinkAgainJustShowsTheSeat() { // already signed in as Ada
        enqueueLogin() // first sign-in
        vm.openInvite("RVPB-XQMT") // first time
        waitUntilGuest() // wait
        rule.waitUntil(10_000) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); server.requestCount >= 3 } // login + menu + orders have finished
        val before = server.requestCount // how many times we talked to the server
        vm.openInvite("RVPB-XQMT") // the same link again
        rule.waitForIdle() // let the UI settle
        org.robolectric.shadows.ShadowLooper.idleMainLooper() // finish any leftover work
        assertEquals(before, server.requestCount) // we did not sign in a second time
        assertEquals(Screen.YourSeat, vm.screen) // still (or back) on Your Seat
        rule.onNodeWithText("Welcome, Ada!").assertIsDisplayed() // still Ada
    } // end of test

    @Test fun aBrokenInviteLinkStaysOnTheCodeScreenWithAFriendlyMessage() { // sad path
        vm.openInvite("not-a-real-code") // a link that isn't a code
        rule.waitForIdle() // let the banner show
        assertNull(vm.guest) // nobody signed in
        assertEquals(Screen.EnterCode, vm.screen) // still on the first screen
        rule.onNodeWithText("That invite link doesn't look right. Try typing the code on your card.").assertIsDisplayed() // the banner
    } // end of test
} // end of InviteDeepLinkTest
