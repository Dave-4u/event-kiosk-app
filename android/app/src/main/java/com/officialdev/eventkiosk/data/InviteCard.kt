package com.officialdev.eventkiosk.data // this file lives in the "data" part of the app

import android.content.Context // needed to load our Inter fonts
import android.graphics.Bitmap // the finished picture
import android.graphics.Canvas // we draw the card onto this
import android.graphics.Paint // colour, size and style for drawing
import android.graphics.RectF // a rounded rectangle
import android.graphics.Typeface // a font
import android.text.Layout // how wrapped text is aligned
import android.text.StaticLayout // wraps a long event name onto more than one line
import android.text.TextPaint // a Paint that StaticLayout can use
import androidx.core.content.res.ResourcesCompat // loads a font from res/font
import com.google.zxing.BarcodeFormat // "this is a QR code"
import com.google.zxing.EncodeHintType // QR options (margin, quality)
import com.google.zxing.qrcode.QRCodeWriter // makes the QR pattern
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel // how much damage a QR can take
import com.officialdev.eventkiosk.R // our fonts

/**
 * Draws a warm invite card picture (cream, orange, Inter) that can be shared on WhatsApp.
 * It is drawn with Canvas, not Compose, so we can save it as a PNG without putting it on a screen first.
 */
object InviteCard { // the painter

    const val WIDTH = 1080 // a size that looks sharp in WhatsApp (portrait)
    const val HEIGHT = 1860 // tall enough for the name, seat, code, QR and a little air at the bottom

    private const val CREAM = 0xFFFFF8F0.toInt() // page background, same as the app
    private const val ORANGE = 0xFFE8590C.toInt() // buttons and highlights
    private const val INK = 0xFF2B2B2B.toInt() // main text
    private const val MUTED = 0xFF7A7068.toInt() // helper text
    private const val WHITE = 0xFFFFFFFF.toInt() // the inner card
    private const val SOFT = 0xFFFDE6D8.toInt() // the code chip
    private const val LINE = 0xFFF0E4D8.toInt() // a warm thin border

    /** Paints the card and returns the finished picture. [link] is what the QR code points at (the https invite page). */
    fun render(context: Context, guest: Guest, event: Event, link: String): Bitmap { // start of render
        val bmp = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888) // an empty picture
        val c = Canvas(bmp) // we draw on this
        val regular = font(context, R.font.inter_regular, Typeface.NORMAL) // body text
        val medium = font(context, R.font.inter_medium, Typeface.NORMAL) // slightly heavier
        val semibold = font(context, R.font.inter_semibold, Typeface.BOLD) // titles
        val bold = font(context, R.font.inter_bold, Typeface.BOLD) // the guest's name
        c.drawColor(CREAM) // fill the whole picture with cream
        val banner = paint(ORANGE) // the orange top bar
        c.drawRoundRect(RectF(0f, -40f, WIDTH.toFloat(), 220f), 0f, 0f, banner) // a solid orange header (the top is square)
        val brand = text(WHITE, 36f, semibold) // "Event Kiosk" in white
        c.drawText("Event Kiosk", 80f, 130f, brand) // left of the header
        val invited = text(ORANGE, 36f, medium) // a small orange line
        c.drawText("You're invited", 80f, 310f, invited) // just under the header
        val namePaint = text(INK, 72f, bold) // the guest's name, big
        val name = guest.name.trim().ifBlank { "Guest" } // a fallback, just in case
        val nameY = drawCentered(c, name, 360f, WIDTH - 160, namePaint) // may wrap if the name is long
        val card = paint(WHITE) // the white inner card
        val stroke = paint(LINE).apply { style = Paint.Style.STROKE; strokeWidth = 4f } // its warm border
        val cardRect = RectF(60f, nameY + 40f, WIDTH - 60f, HEIGHT - 80f) // leaves a cream margin
        c.drawRoundRect(cardRect, 48f, 48f, card) // white fill
        c.drawRoundRect(cardRect, 48f, 48f, stroke) // border
        var y = cardRect.top + 70f // we write down the card from here
        val eventPaint = text(INK, 48f, semibold) // the event title
        y = drawCentered(c, event.name, y, WIDTH - 200, eventPaint) + 16f // event name, wrapped if long
        val date = InviteLink.prettyDate(event.date) // "Saturday, 12 December 2026"
        if (date.isNotBlank()) { // some events might not have a date
            c.drawText(date, WIDTH / 2f, y + 50f, text(MUTED, 32f, regular).centered()) // the day, centred
            y += 90f // move down
        } // end of date
        if (event.venue.isNotBlank()) { // venue, if we have one
            y = drawCentered(c, event.venue, y, WIDTH - 200, text(MUTED, 30f, regular)) + 10f // the place (centred by StaticLayout)
        } // end of venue
        y += 24f // a little air
        val boxW = 260f // width of a Table / Seat box
        val boxH = 150f // height of those boxes
        val gap = 36f // space between the two boxes
        val left = WIDTH / 2f - boxW - gap / 2f // table box starts here
        drawSeatBox(c, left, y, boxW, boxH, "TABLE", guest.table.toString(), regular, bold) // table
        drawSeatBox(c, left + boxW + gap, y, boxW, boxH, "SEAT", guest.seat.toString(), regular, bold) // seat
        y += boxH + 40f // under the boxes
        val codeBg = paint(SOFT) // the soft-orange code chip
        val codeRect = RectF(160f, y, WIDTH - 160f, y + 150f) // a wide rounded chip
        c.drawRoundRect(codeRect, 28f, 28f, codeBg) // paint it
        c.drawText("YOUR INVITE CODE", WIDTH / 2f, y + 55f, text(MUTED, 22f, medium).centered()) // the small label
        c.drawText(guest.inviteCode, WIDTH / 2f, y + 115f, text(ORANGE, 52f, bold).centered()) // RVPB-XQMT
        y = codeRect.bottom + 36f // under the chip
        val qrSize = 300 // the QR is 300 x 300 pixels
        val qr = qrBitmap(link, qrSize, INK, WHITE) // dark on white, pointing at the https page
        c.drawBitmap(qr, (WIDTH - qrSize) / 2f, y, null) // centred
        y += qrSize + 48f // under the QR
        c.drawText("Scan or open the link to go straight to your seat", WIDTH / 2f, y, text(MUTED, 26f, regular).centered()) // a quiet hint
        return bmp // the finished card
    } // end of render

    private fun drawSeatBox( // a cream rounded box with a label and a big orange number
        c: Canvas, // where to draw
        x: Float, // left
        y: Float, // top
        w: Float, // width
        h: Float, // height
        label: String, // "TABLE" or "SEAT"
        value: String, // "4"
        regular: Typeface, // the label font
        bold: Typeface, // the number font
    ) { // start of drawSeatBox
        c.drawRoundRect(RectF(x, y, x + w, y + h), 24f, 24f, paint(CREAM)) // cream box
        c.drawText(label, x + w / 2f, y + 48f, text(MUTED, 22f, regular).centered()) // the label
        c.drawText(value, x + w / 2f, y + 120f, text(ORANGE, 64f, bold).centered()) // the number
    } // end of drawSeatBox

    private fun drawCentered( // writes text centred, wrapping onto more lines if it is too wide; returns the y under the last line
        c: Canvas, // where to draw
        text: String, // the words
        y: Float, // the top of the first line
        width: Int, // how wide the text may be
        paint: TextPaint, // font and colour
    ): Float { // the y just under the text
        paint.textAlign = Paint.Align.LEFT // StaticLayout does its own alignment
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width) // wrap at "width"
            .setAlignment(Layout.Alignment.ALIGN_CENTER) // centre each line
            .setIncludePad(false) // no extra font padding
            .build() // make it
        c.save() // remember the canvas position
        c.translate(((WIDTH - width) / 2f), y) // move to a block centred in the card
        layout.draw(c) // write the lines
        c.restore() // put the canvas back
        return y + layout.height // just under the last line
    } // end of drawCentered

    private fun qrBitmap(text: String, size: Int, dark: Int, light: Int): Bitmap { // a QR picture of the invite link
        val hints = mapOf( // QR options
            EncodeHintType.MARGIN to 1, // a thin white border, so it still scans on a cream card
            EncodeHintType.CHARACTER_SET to "UTF-8", // the link is plain ASCII, but this is the safe default
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, // can take a little wear from compression
        ) // end of hints
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, hints) // the pattern
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888) // an empty picture
        val pixels = IntArray(size * size) // one colour per pixel
        for (y in 0 until size) { // each row
            for (x in 0 until size) { // each column
                pixels[y * size + x] = if (matrix.get(x, y)) dark else light // black-ish or white
            } // end of x
        } // end of y
        bmp.setPixels(pixels, 0, size, 0, 0, size, size) // paint them all at once
        return bmp // the QR
    } // end of qrBitmap

    private fun font(context: Context, id: Int, fallbackStyle: Int): Typeface = // load Inter, or a system font if that fails (tests)
        ResourcesCompat.getFont(context, id) ?: Typeface.create(Typeface.SANS_SERIF, fallbackStyle) // Inter, or sans-serif

    private fun paint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color } // a fill paint in that colour

    private fun text(color: Int, size: Float, typeface: Typeface) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { // a text paint
        this.color = color // the colour
        textSize = size // the size in pixels (the card is 1080 wide, so 32 is a comfortable body size)
        this.typeface = typeface // Inter
    } // end of text

    private fun TextPaint.centered() = apply { textAlign = Paint.Align.CENTER } // centre on the x we pass to drawText
} // end of InviteCard
