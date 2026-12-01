package com.officialdev.eventkiosk // same package as the app

import android.content.Intent // a tapped-link intent
import android.net.Uri // a link
import com.officialdev.eventkiosk.data.InviteLink // the helper under test
import org.junit.Assert.assertEquals // "these must be equal"
import org.junit.Assert.assertNull // "this must be null"
import org.junit.Assert.assertTrue // "this must be true"
import org.junit.Test // marks a test
import org.junit.runner.RunWith // choose the runner
import org.robolectric.RobolectricTestRunner // Android Uri/Intent on a computer
import org.robolectric.annotation.Config // Android version

/** Checks that we read invite codes out of every kind of link we send, and ignore junk. */
@RunWith(RobolectricTestRunner::class) // use Robolectric
@Config(sdk = [34]) // Android 14
class InviteLinkTest { // start of the class

    @Test fun normalizeAcceptsDashedUndashedAndLowerCase() { // the cleaner
        assertEquals("RVPB-XQMT", InviteLink.normalize("rvpb-xqmt")) // lower case with a dash
        assertEquals("RVPB-XQMT", InviteLink.normalize("  RVPBXQMT  ")) // no dash, extra spaces
        assertNull(InviteLink.normalize("not a code")) // words are not a code
        assertNull(InviteLink.normalize("<script>")) // HTML is not a code
        assertNull(InviteLink.normalize("IIII-IIII")) // I is not used in codes
    } // end of test

    @Test fun parseReadsAppSchemeQueryAndPath() { // eventkiosk://...
        assertEquals("RVPB-XQMT", InviteLink.parse(Uri.parse("eventkiosk://invite?code=rvpb-xqmt"))) // the usual share link
        assertEquals("RVPB-XQMT", InviteLink.parse(Uri.parse("eventkiosk://invite/RVPB-XQMT"))) // the same code in the path
        assertNull(InviteLink.parse(Uri.parse("eventkiosk://invite"))) // no code
        assertNull(InviteLink.parse(Uri.parse("eventkiosk://other?code=RVPB-XQMT"))) // a different host
    } // end of test

    @Test fun parseReadsHttpsInvitePages() { // the public web page
        val page = "https://waneta-baddish-bebe.ngrok-free.dev/invite/RVPB-XQMT" // Dave's tunnel + the code
        assertEquals("RVPB-XQMT", InviteLink.parse(Uri.parse(page))) // https /invite/
        assertEquals("RVPB-XQMT", InviteLink.parse(Uri.parse("https://example.com/i/rvpbxqmt"))) // short /i/ path, no dash
        assertEquals("RVPB-XQMT", InviteLink.parse(Uri.parse("http://127.0.0.1:4000/invite/RVPB-XQMT"))) // local server
        assertNull(InviteLink.parse(Uri.parse("https://example.com/other/RVPB-XQMT"))) // a different path
    } // end of test

    @Test fun fromIntentReadsTheTappedLink() { // Android hands us an ACTION_VIEW intent
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("eventkiosk://invite?code=RVPB-XQMT")) // as if the guest tapped the link
        assertEquals("RVPB-XQMT", InviteLink.fromIntent(intent)) // we get the code
        assertNull(InviteLink.fromIntent(Intent(Intent.ACTION_MAIN))) // a normal app open has no code
        assertNull(InviteLink.fromIntent(null)) // nothing there
    } // end of test

    @Test fun prettyDateAndShareTextAreHumanAndIncludeBothLinks() { // the message
        assertEquals("Saturday, 12 December 2026", InviteLink.prettyDate("2026-12-12")) // Ada's wedding day
        val https = InviteLink.httpsUrl("https://waneta-baddish-bebe.ngrok-free.dev", "RVPB-XQMT") // the web page
        assertEquals("https://waneta-baddish-bebe.ngrok-free.dev/invite/RVPB-XQMT", https) // tidy, no double slash
        val text = InviteLink.shareText( // the WhatsApp words
            guestName = "Ada Johnson", // Ada
            eventName = "Johnson Wedding", // the event
            date = "2026-12-12", // the day
            venue = "Eko Hotel, Victoria Island", // the place
            table = 4, // table
            seat = 3, // seat
            code = "RVPB-XQMT", // the code
            httpsUrl = https, // the web link
        ) // end of shareText
        assertTrue(text, text.startsWith("You're invited, Ada!")) // a warm greeting
        assertTrue(text.contains("Johnson Wedding")) // the event
        assertTrue(text.contains("Saturday, 12 December 2026")) // the friendly date
        assertTrue(text.contains("Eko Hotel, Victoria Island")) // the venue
        assertTrue(text.contains("Table 4 · Seat 3")) // the seat
        assertTrue(text.contains("RVPB-XQMT")) // the code, so they can type it
        assertTrue(text.contains(https)) // the https link (opens the page, then the app)
        assertTrue(text.contains("eventkiosk://invite?code=RVPB-XQMT")) // the custom scheme (skips the tunnel warning when the app is installed)
    } // end of test
} // end of InviteLinkTest
