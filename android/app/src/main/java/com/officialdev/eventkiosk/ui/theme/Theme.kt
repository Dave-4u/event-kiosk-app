package com.officialdev.eventkiosk.ui.theme // the look and feel of the app

import androidx.compose.foundation.shape.RoundedCornerShape // rounded corners
import androidx.compose.material3.MaterialTheme // the theme container
import androidx.compose.material3.Shapes // corner sizes for the theme
import androidx.compose.material3.Typography // text sizes for the theme
import androidx.compose.material3.lightColorScheme // a light set of colours
import androidx.compose.runtime.Composable // marks functions that draw UI
import androidx.compose.ui.graphics.Color // a colour
import androidx.compose.ui.text.TextStyle // one text style
import androidx.compose.ui.text.font.Font // one font file
import androidx.compose.ui.text.font.FontFamily // a group of font files
import androidx.compose.ui.text.font.FontWeight // regular / bold etc.
import androidx.compose.ui.unit.dp // screen size unit
import androidx.compose.ui.unit.sp // text size unit
import com.officialdev.eventkiosk.R // the app's resources (fonts)

/** Colours taken straight from the Figma blueprint. */
object Kiosk { // all our colours in one place
    val Cream = Color(0xFFFFF8F0)      // page background (#FFF8F0)
    val Orange = Color(0xFFE8590C)     // buttons and highlights (#E8590C)
    val OrangeSoft = Color(0xFFFDE6D8) // soft orange for chips and selected rows
    val Ink = Color(0xFF2B2B2B)        // main text (#2B2B2B)
    val Muted = Color(0xFF7A7068)      // helper text
    val Card = Color(0xFFFFFFFF)       // white cards
    val Line = Color(0xFFF0E4D8)       // thin card borders
    val Disabled = Color(0xFFEDE8E3)   // greyed-out menu items
    val Green = Color(0xFF2F9E44)      // "resolved" and good news
    val GreenSoft = Color(0xFFE3F5E6)  // soft green chip
    val Amber = Color(0xFFF08C00)      // "being handled"
    val AmberSoft = Color(0xFFFFF0D6)  // soft amber chip
    val Red = Color(0xFFC92A2A)        // errors
    val RedSoft = Color(0xFFFBE4E4)    // v1.3: soft red behind complaint cards and the Delete chip
} // end of Kiosk

val Inter = FontFamily( // the Inter font, bundled in res/font
    Font(R.font.inter_regular, FontWeight.Normal), // normal text
    Font(R.font.inter_medium, FontWeight.Medium), // slightly heavier
    Font(R.font.inter_semibold, FontWeight.SemiBold), // titles and buttons
    Font(R.font.inter_bold, FontWeight.Bold), // big headings
) // end of Inter

private fun style(size: Int, weight: FontWeight, line: Int = size + 6) = // makes a text style quickly
    TextStyle(fontFamily = Inter, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, color = Kiosk.Ink) // Inter, dark text

private val KioskType = Typography( // every text size the app uses
    headlineLarge = style(28, FontWeight.Bold, 34), // "Welcome!"
    headlineMedium = style(24, FontWeight.Bold, 30), // big headings
    titleLarge = style(20, FontWeight.SemiBold), // screen titles
    titleMedium = style(16, FontWeight.SemiBold), // card titles
    bodyLarge = style(16, FontWeight.Normal, 22), // normal reading text
    bodyMedium = style(14, FontWeight.Normal, 20), // smaller text
    bodySmall = style(12, FontWeight.Normal, 16), // helper lines
    labelLarge = style(15, FontWeight.SemiBold), // button text
    labelMedium = style(13, FontWeight.Medium), // tabs and chips
    labelSmall = style(11, FontWeight.Medium), // tiny labels
) // end of KioskType

@Composable // draws UI
fun KioskTheme(content: @Composable () -> Unit) { // wraps every screen in our look
    MaterialTheme( // the standard theme container, filled with OUR choices
        colorScheme = lightColorScheme( // colours
            primary = Kiosk.Orange, // main colour
            onPrimary = Color.White, // text on orange
            background = Kiosk.Cream, // page background
            surface = Kiosk.Card, // cards and dialogs
            onSurface = Kiosk.Ink, // text on cards
            onBackground = Kiosk.Ink, // text on the page
            outline = Kiosk.Line, // borders
            error = Kiosk.Red, // errors
        ), // end of colours
        typography = KioskType, // text sizes
        shapes = Shapes( // corner sizes
            small = RoundedCornerShape(10.dp), // small things
            medium = RoundedCornerShape(16.dp), // cards
            large = RoundedCornerShape(22.dp), // dialogs
        ), // end of shapes
        content = content, // the screen inside
    ) // end of MaterialTheme
} // end of KioskTheme
