package com.officialdev.eventkiosk.data // this file lives in the "data" part of the app

import android.content.Intent // a message from Android, including a tapped link
import android.net.Uri // an address such as eventkiosk://invite?code=...
import java.time.LocalDate // a calendar day, with no clock time
import java.time.format.TextStyle // "December" rather than "DEC"
import java.util.Locale // UK English so the month names match the invite page

/**
 * Reads and writes guest invite links.
 * We put the invite code itself in the link (not a second token): the code is already a secret,
 * it is already on the card, and "New code" in the admin app then stops both the card and the link.
 */
object InviteLink { // all the helpers in one place

    const val SCHEME = "eventkiosk" // the app's own link type: eventkiosk://...
    const val HOST = "invite" // eventkiosk://invite?code=...
    private val CODE_SHAPE = Regex("^[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}$") // the official XXXX-XXXX shape (no I, L, O, 0 or 1)

    /** Turns "k7qm4xpa" or "k7qm-4xpa" into "K7QM-4XPA", or null if it isn't a real code. */
    fun normalize(raw: String?): String? { // the cleaner
        val s = raw?.trim()?.uppercase()?.replace("\\s+".toRegex(), "") ?: return null // capitals, no spaces
        val dashed = if (s.matches(Regex("^[A-HJ-NP-Z2-9]{8}$"))) "${s.substring(0, 4)}-${s.substring(4)}" else s // add the dash if needed
        return dashed.takeIf { CODE_SHAPE.matches(it) } // only a well-shaped code is accepted
    } // end of normalize

    /** Pulls an invite code out of a link, or returns null if it isn't one of ours. */
    fun parse(uri: Uri?): String? { // read a link
        if (uri == null) return null // nothing to read
        val parts = uri.pathSegments // the bits between slashes, e.g. ["invite", "RVPB-XQMT"]
        val scheme = uri.scheme?.lowercase().orEmpty() // eventkiosk, https, http
        val host = uri.host?.lowercase().orEmpty() // "invite" for the app scheme, or the server name for https
        if (scheme == SCHEME && host == HOST) { // eventkiosk://invite?... or eventkiosk://invite/...
            normalize(uri.getQueryParameter("code"))?.let { return it } // eventkiosk://invite?code=XXXX-XXXX
            if (parts.isNotEmpty()) return normalize(parts[0]) // eventkiosk://invite/RVPB-XQMT
            return null // eventkiosk://invite with no code
        } // end of app-scheme branch
        if (scheme == "https" || scheme == "http") { // a web invite page
            if (parts.size >= 2 && (parts[0] == "invite" || parts[0] == "i")) return normalize(parts[1]) // /invite/CODE or /i/CODE
            if (parts.isNotEmpty() && (parts[0] == "invite" || parts[0] == "i")) return normalize(uri.getQueryParameter("code")) // /invite?code=...
        } // end of https branch
        return null // some other kind of link (we don't treat a random ?code= as an invite)
    } // end of parse

    /** Reads the code from an Android "open this link" intent, or null if it isn't an invite. */
    fun fromIntent(intent: Intent?): String? = parse(intent?.data) // the address is in intent.data

    /** The public web page for this guest, which also opens the app when it is installed. */
    fun httpsUrl(serverUrl: String, code: String): String = // https://.../invite/RVPB-XQMT
        serverUrl.trimEnd('/') + "/invite/" + code // the server address the app already uses (the ngrok link, or Wi-Fi)

    /** The custom-scheme link that opens the app directly, used in the share text as a backup. */
    fun appUrl(code: String): String = "$SCHEME://$HOST?code=$code" // eventkiosk://invite?code=RVPB-XQMT

    /** "2026-12-12" -> "Saturday, 12 December 2026", using the calendar day only (no time zone shift). */
    fun prettyDate(ymd: String): String { // friendly date
        val day = runCatching { LocalDate.parse(ymd.take(10)) }.getOrNull() ?: return ymd // leave odd values alone
        val weekday = day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.UK) // Saturday
        val month = day.month.getDisplayName(TextStyle.FULL, Locale.UK) // December
        return "$weekday, ${day.dayOfMonth} $month ${day.year}" // "Saturday, 12 December 2026"
    } // end of prettyDate

    /** The words that go with the card in WhatsApp (or any other share app). */
    fun shareText( // start of shareText
        guestName: String, // full name
        eventName: String, // the event
        date: String, // already-friendly date, or YYYY-MM-DD (we prettify it)
        venue: String, // where it is (may be empty)
        table: Int, // table number
        seat: Int, // seat number
        code: String, // the invite code
        httpsUrl: String, // the web page / deep link
    ): String { // the message
        val first = guestName.trim().split(" ").firstOrNull().orEmpty() // "Ada"
        val whenWhere = buildString { // date and venue lines
            val pretty = prettyDate(date) // friendly date
            if (pretty.isNotBlank()) append(pretty).append('\n') // the day
            if (venue.isNotBlank()) append(venue).append('\n') // the place
        } // end of whenWhere
        val app = appUrl(code) // the custom-scheme backup
        return """You're invited, $first!

$eventName
${whenWhere}Table $table · Seat $seat

Your invite code is $code.

Open this on your phone to go straight to your seat:
$httpsUrl

If you already have Event Kiosk, this opens it too:
$app""" // a warm, human message with both links (the custom scheme skips the tunnel warning when the app is installed)
    } // end of shareText
} // end of InviteLink
