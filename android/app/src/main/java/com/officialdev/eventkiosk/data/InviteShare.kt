package com.officialdev.eventkiosk.data // this file lives in the "data" part of the app

import android.app.Activity // a screen; we need this to know whether to add NEW_TASK
import android.content.ClipData // some share apps only show the picture if it is also in clip data
import android.content.Context // the app or the screen that asked to share
import android.content.Intent // the Android share sheet
import androidx.core.content.FileProvider // turns a file in our cache into a safe shareable link
import java.io.File // the PNG we write

/** Writes the invite card to a temporary PNG and opens the Android share sheet (WhatsApp, Messages, Drive...). */
object InviteShare { // start of InviteShare

    /** Draws the card and saves it under the app's cache folder. The file is overwritten if it already exists. */
    fun writeCard(context: Context, guest: Guest, event: Event, serverUrl: String): File { // start of writeCard
        val code = guest.inviteCode // the invite code (also used in the file name)
        val link = InviteLink.httpsUrl(serverUrl, code) // the public page / deep link the QR will point at
        val bmp = InviteCard.render(context, guest, event, link) // paint the card
        val dir = File(context.cacheDir, "invites").also { it.mkdirs() } // a private folder for these pictures
        val file = File(dir, "invite-$code.png") // one file per code
        file.outputStream().use { out -> bmp.compress(BitmapPng, 100, out) } // write a lossless PNG
        return file // the saved picture
    } // end of writeCard

    /** The words that travel with the picture. */
    fun message(guest: Guest, event: Event, serverUrl: String): String = // the WhatsApp text
        InviteLink.shareText( // the humanized message
            guestName = guest.name, // full name
            eventName = event.name, // the event
            date = event.date, // YYYY-MM-DD (prettified inside)
            venue = event.venue, // the place
            table = guest.table, // table
            seat = guest.seat, // seat
            code = guest.inviteCode, // the code
            httpsUrl = InviteLink.httpsUrl(serverUrl, guest.inviteCode), // the web link
        ) // end of shareText

    /** Opens the system share sheet with the card picture and the message (including both links). */
    fun share(context: Context, guest: Guest, event: Event, serverUrl: String) { // start of share
        val file = writeCard(context, guest, event, serverUrl) // save the picture first
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file) // a safe content:// link for other apps
        val text = message(guest, event, serverUrl) // the words
        val send = Intent(Intent.ACTION_SEND).apply { // "share this"
            type = "image/png" // the main thing is the picture
            putExtra(Intent.EXTRA_STREAM, uri) // the card
            putExtra(Intent.EXTRA_TEXT, text) // the words and links (WhatsApp shows these under the picture)
            putExtra(Intent.EXTRA_SUBJECT, "You're invited to ${event.name}") // a subject, for email
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) // the other app may read this one file
            clipData = ClipData.newUri(context.contentResolver, "invite", uri) // some apps need the picture here too
        } // end of send
        val chooser = Intent.createChooser(send, "Share ${guest.firstName}'s invite") // the list of apps (WhatsApp, etc.)
        if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) // needed only when we are not on a screen already
        context.startActivity(chooser) // open the share sheet
    } // end of share

    private val BitmapPng = android.graphics.Bitmap.CompressFormat.PNG // PNG, so the QR stays sharp
} // end of InviteShare
