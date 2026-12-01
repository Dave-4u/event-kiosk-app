package com.officialdev.eventkiosk // same package as the app

import android.app.Application // the running app
import androidx.test.core.app.ApplicationProvider // gives us the app in tests
import com.officialdev.eventkiosk.data.Event // an event
import com.officialdev.eventkiosk.data.Guest // a guest
import com.officialdev.eventkiosk.data.InviteCard // the painter under test
import com.officialdev.eventkiosk.data.InviteShare // writes the PNG
import org.junit.Assert.assertEquals // "these must be equal"
import org.junit.Assert.assertTrue // "this must be true"
import org.junit.Test // marks a test
import org.junit.runner.RunWith // choose the runner
import org.robolectric.RobolectricTestRunner // Android graphics on a computer
import org.robolectric.annotation.Config // Android version
import org.robolectric.annotation.GraphicsMode // real drawing, so the PNG looks right
import java.io.File // where we save the sample card

/** Draws a real invite card and checks it isn't a blank picture. Also saves a sample PNG for the docs. */
@RunWith(RobolectricTestRunner::class) // use Robolectric
@GraphicsMode(GraphicsMode.Mode.NATIVE) // draw for real
@Config(sdk = [34]) // Android 14
class InviteCardTest { // start of the class

    private val ada = Guest( // Ada, as on the demo invite
        id = 1, // her id
        name = "Ada Johnson", // full name
        table = 4, // table
        seat = 3, // seat
        inviteCode = "RVPB-XQMT", // her code
        event = Event(1, "Johnson Wedding", "Eko Hotel, Victoria Island", "2026-12-12"), // her event
    ) // end of ada
    private val event = ada.event!! // the event, for the card
    private val link = "https://waneta-baddish-bebe.ngrok-free.dev/invite/RVPB-XQMT" // the QR points at this

    @Test fun renderMakesAFullColourCardAndSavesASample() { // the picture
        val ctx = ApplicationProvider.getApplicationContext<Application>() // the app (for fonts)
        val bmp = InviteCard.render(ctx, ada, event, link) // paint the card
        assertEquals(InviteCard.WIDTH, bmp.width) // the agreed width
        assertEquals(InviteCard.HEIGHT, bmp.height) // the agreed height
        val colours = HashSet<Int>() // distinct pixel colours
        var i = 0 // step through a grid so we don't inspect every pixel
        while (i < bmp.width) { // columns
            var j = 0 // rows
            while (j < bmp.height) { // each sample
                colours.add(bmp.getPixel(i, j)) // remember the colour
                j += 20 // skip a few pixels
            } // end of rows
            i += 20 // skip a few pixels
        } // end of columns
        assertTrue("card should use several colours, got ${colours.size}", colours.size >= 5) // not a blank or single-colour image
        val docs = File("/workspace/event-kiosk-app/docs/screenshots") // the repo's screenshot folder
        docs.mkdirs() // just in case
        val out = File(docs, "invite-card-ada.png") // the sample we show Dave
        out.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } // save it
        assertTrue("sample card should be a real file", out.length() > 10_000) // a blank PNG would be tiny
    } // end of test

    @Test fun writeCardSavesAPngInTheCacheFolder() { // the file we hand to the share sheet
        val ctx = ApplicationProvider.getApplicationContext<Application>() // the app
        val file = InviteShare.writeCard(ctx, ada, event, "https://waneta-baddish-bebe.ngrok-free.dev") // save it
        assertTrue(file.exists()) // the file is there
        assertTrue(file.name.contains("RVPB-XQMT")) // named after the code
        assertTrue(file.length() > 10_000) // a real picture, not an empty file
        val text = InviteShare.message(ada, event, "https://waneta-baddish-bebe.ngrok-free.dev") // the words that go with it
        assertTrue(text.contains("You're invited, Ada!")) // the greeting
        assertTrue(text.contains("/invite/RVPB-XQMT")) // the https link
        assertTrue(text.contains("eventkiosk://invite?code=RVPB-XQMT")) // and the custom-scheme link
    } // end of test
} // end of InviteCardTest
