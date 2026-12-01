package com.officialdev.eventkiosk // same package as the app

import androidx.compose.runtime.getValue // read state with "by"
import androidx.compose.runtime.mutableStateOf // a value the screen watches
import androidx.compose.runtime.setValue // write state with "by"
import androidx.compose.ui.test.assertCountEquals // "there must be N of these"
import androidx.compose.ui.test.assertIsDisplayed // "this must be on screen"
import androidx.compose.ui.test.junit4.createComposeRule // draws Compose UI in a test
import androidx.compose.ui.test.onAllNodesWithContentDescription // find all by screen-reader label
import androidx.compose.ui.test.onNodeWithContentDescription // find one by screen-reader label
import androidx.compose.ui.test.onNodeWithText // find by text
import androidx.compose.ui.test.performClick // tap it
import com.officialdev.eventkiosk.data.Cart // the tray
import com.officialdev.eventkiosk.data.MenuItem // a dish
import com.officialdev.eventkiosk.data.Order // an order
import com.officialdev.eventkiosk.data.OrderGuest // who ordered
import com.officialdev.eventkiosk.ui.guest.MenuList // the menu list we test
import com.officialdev.eventkiosk.ui.guest.StatusTimeline // the status card we test
import com.officialdev.eventkiosk.ui.theme.KioskTheme // our theme
import org.junit.Assert.assertEquals // "these must be equal"
import org.junit.Rule // a JUnit rule
import org.junit.Test // marks a test
import org.junit.runner.RunWith // choose the test runner
import org.robolectric.RobolectricTestRunner // runs Android code on a normal computer
import org.robolectric.annotation.Config // Android version for the test

/** Draws real Compose screens on the computer (Robolectric) — no phone needed. */
@RunWith(RobolectricTestRunner::class) // use Robolectric
@Config(sdk = [34]) // pretend to be Android 14
class MenuListUiTest { // UI tests
    @get:Rule val rule = createComposeRule() // gives us a screen to draw on

    private val menu = listOf( // a small menu
        MenuItem(1, "Jollof Rice", "Smoky party jollof"), // available
        MenuItem(4, "Chapman", "Chilled"), // available
        MenuItem(5, "Bottled Water", "75cl", available = false), // unavailable
    ) // end of menu

    @Test fun unavailableItemIsGreyedAndHasNoPlusButton() { // greyed-out rule
        rule.setContent { KioskTheme { MenuList(menu, Cart(), {}, {}) } } // draw the list
        rule.onNodeWithText("Bottled Water").assertIsDisplayed() // water is shown
        rule.onNodeWithText("Unavailable").assertIsDisplayed() // marked unavailable
        rule.onNodeWithText("Finished for now — sorry!").assertIsDisplayed() // with a kind line
        rule.onAllNodesWithContentDescription("Add one Bottled Water").assertCountEquals(0) // no + button for it
        rule.onAllNodesWithContentDescription("Add one Jollof Rice").assertCountEquals(1) // but jollof has one
    } // end of test

    @Test fun tappingPlusAddsToTray() { // + and − buttons
        var cart by mutableStateOf(Cart()) // a tray the screen updates
        rule.setContent { KioskTheme { MenuList(menu, cart, { cart = cart.add(it) }, { cart = cart.remove(it) }) } } // draw it
        rule.onNodeWithContentDescription("Add one Jollof Rice").performClick() // +
        rule.onNodeWithContentDescription("Add one Jollof Rice").performClick() // +
        rule.onNodeWithContentDescription("Remove one Jollof Rice").performClick() // −
        rule.waitForIdle() // let the screen catch up
        assertEquals(1, cart.qty(1)) // 1 jollof
    } // end of test

    @Test fun statusScreenShowsFriendlyResolvedMessage() { // resolved wording
        val o = Order(id = 3, status = "resolved", guest = OrderGuest(1, "Ada Johnson", 4, 3)) // a resolved order
        rule.setContent { KioskTheme { StatusTimeline(o) } } // draw the status card
        rule.onNodeWithText("Enjoy your meal! 🎉").assertIsDisplayed() // happy headline
        rule.onNodeWithText("Delivered. Enjoy!").assertIsDisplayed() // and line
    } // end of test
} // end of MenuListUiTest
