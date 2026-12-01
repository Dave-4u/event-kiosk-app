package com.officialdev.eventkiosk // same package as the app

import com.officialdev.eventkiosk.data.Api // the server client
import com.officialdev.eventkiosk.data.ApiException // its friendly error
import com.officialdev.eventkiosk.data.Cart // the tray
import com.officialdev.eventkiosk.data.MenuItem // a dish
import kotlinx.coroutines.test.runTest // runs "suspend" code in a test
import okhttp3.mockwebserver.MockResponse // a pretend server answer
import okhttp3.mockwebserver.MockWebServer // a pretend server
import org.junit.After // runs after each test
import org.junit.Assert.assertEquals // "these must be equal"
import org.junit.Assert.assertTrue // "this must be true"
import org.junit.Assert.fail // "we should never get here"
import org.junit.Before // runs before each test
import org.junit.Test // marks a test

class ApiTest { // tests the client against a pretend server
    private lateinit var server: MockWebServer // the pretend server
    private lateinit var api: Api // our client

    @Before fun setUp() { // before each test
        server = MockWebServer(); server.start() // start the pretend server
        api = Api(server.url("/").toString()) // point the client at it
    } // end of setUp
    @After fun tearDown() { server.shutdown() } // stop it after each test

    @Test fun guestLoginSendsCodeAndReadsSeat() = runTest { // invite code sign-in
        server.enqueue(MockResponse().setBody( // the answer the server will give
            """{"token":"abc","guest":{"id":1,"name":"Ada Johnson","table":4,"seat":3,"inviteCode":"RVPB-XQMT",""" + // the token and guest
                """"event":{"id":1,"name":"Johnson Wedding","venue":"Eko Hotel","date":"2026-12-12"}}}""" // and their event
        )) // end of enqueue
        val r = api.guestLogin("RVPB-XQMT") // sign in
        assertEquals(4, r.guest.table) // table read
        assertEquals("Ada", r.guest.firstName) // first name works
        val req = server.takeRequest() // what we actually sent
        assertEquals("/api/auth/guest", req.path) // right address
        assertTrue(req.body.readUtf8().contains("RVPB-XQMT")) // the code was sent
    } // end of test

    @Test fun tokenIsSentAndOrderBodyIsRight() = runTest { // ordering
        api.token = "tok" // pretend we're signed in
        server.enqueue(MockResponse().setResponseCode(201).setBody( // the answer
            """{"id":1,"status":"received","guest":{"id":1,"name":"Ada","table":4,"seat":3},"items":[]}""" // a new order
        )) // end of enqueue
        api.placeOrder(Cart().add(MenuItem(1, "Jollof Rice")).add(MenuItem(1, "Jollof Rice"))) // 2 jollof
        val req = server.takeRequest() // what we sent
        assertEquals("Bearer tok", req.getHeader("Authorization")) // token header present
        val body = req.body.readUtf8() // the body text
        assertTrue(body, body.contains(""""menuItemId":1""") && body.contains(""""qty":2""")) // right item and amount
    } // end of test

    @Test fun serverErrorMessageIsShownToPeople() = runTest { // server says no
        server.enqueue(MockResponse().setResponseCode(409).setBody("""{"error":"Sorry, Bottled Water just ran out."}""")) // 409 answer
        try { api.guestMenu(); fail("should throw") } catch (e: ApiException) { // must throw
            assertEquals(409, e.code) // keeps the code
            assertEquals("Sorry, Bottled Water just ran out.", e.message) // keeps the friendly text
        } // end of try/catch
    } // end of test

    @Test fun signUpSendsRoleAndNeverExpectsATokenBack() = runTest { // create account
        server.enqueue(MockResponse().setResponseCode(202).setBody("""{"status":"pending","message":"Thanks! Your request was sent."}""")) // 202 answer
        val r = api.signUp("Chioma Eze", "chioma@kiosk.test", "Waiter2026Ok", "staff") // sign up
        assertEquals("pending", r.status) // waiting
        val req = server.takeRequest() // what we sent
        assertEquals("/api/auth/signup", req.path) // right address
        val body = req.body.readUtf8() // the body text
        assertTrue(body, body.contains(""""role":"staff"""") && body.contains(""""email":"chioma@kiosk.test"""")) // right role and email
    } // end of test

    @Test fun pendingLoginShowsTheWaitingMessage() = runTest { // signed up but not approved yet
        server.enqueue(MockResponse().setResponseCode(403).setBody("""{"error":"Your account is waiting for approval. You can sign in once the main admin approves it.","status":"pending"}""")) // 403
        try { api.staffLogin("chioma@kiosk.test", "Waiter2026Ok"); fail("should throw") } catch (e: ApiException) { // must throw
            assertEquals(403, e.code) // forbidden
            assertTrue(e.message!!.contains("waiting for approval")) // the kind message reaches the screen
        } // end of try/catch
    } // end of test

    @Test fun ownerReadsRequestsAndApproves() = runTest { // the main admin's buttons
        api.token = "owner" // pretend the main admin is signed in
        server.enqueue(MockResponse().setBody("""[{"id":7,"name":"Ifeanyi Obi","email":"ifeanyi@kiosk.test","role":"admin","status":"pending","isOwner":false,"createdAt":"2026-12-01 15:04:10"}]""")) // list
        server.enqueue(MockResponse().setBody("""{"id":7,"name":"Ifeanyi Obi","email":"ifeanyi@kiosk.test","role":"admin","status":"approved","isOwner":false}""")) // approve answer
        val list = api.pendingAccounts() // load requests
        assertEquals("2026-12-01 15:04", list.first().askedOn) // friendly time
        assertTrue(list.first().isAdmin) // asked to be admin
        val u = api.approveAccount(7) // approve
        assertEquals("approved", u.status) // done
        assertEquals("/api/admin/accounts/pending", server.takeRequest().path) // first call
        val second = server.takeRequest() // second call
        assertEquals("/api/admin/accounts/7/approve", second.path) // right address
        assertEquals("POST", second.method) // POST
        assertEquals("Bearer owner", second.getHeader("Authorization")) // token sent
    } // end of test

    @Test fun noServerGivesFriendlyMessage() = runTest { // server is off
        server.shutdown() // turn it off
        try { api.guestMenu(); fail("should throw") } catch (e: ApiException) { // must throw
            assertTrue(e.message!!.contains("can't reach the kiosk server")) // human message
        } // end of try/catch
    } // end of test
} // end of ApiTest
