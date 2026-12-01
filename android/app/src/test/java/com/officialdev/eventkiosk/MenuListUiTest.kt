package com.officialdev.eventkiosk // same package as the app

import androidx.compose.runtime.getValue // read state with "by"
import androidx.compose.runtime.mutableStateOf // a value the screen watches
import androidx.compose.runtime.setValue // write state with "by"
import androidx.compose.ui.Modifier // size, padding, test tags
import androidx.compose.ui.platform.testTag // a name tests can find
import androidx.compose.ui.test.hasText // match by text
import androidx.compose.ui.test.onAllNodesWithText // find all by text
import androidx.compose.ui.test.onNodeWithTag // find one by test tag
import androidx.compose.ui.test.performScrollToNode // scroll a list until something shows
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

    @Test fun bigNigerianMenuScrollsHasSectionsAndMarksAlcohol() { // ~120 items like "npm run db:add:nigerian" adds
        val food = (1..66).map { MenuItem(it, if (it == 1) "Egusi Soup" else "Dish $it", "Tasty dish number $it") } // 66 dishes
        val drinks = (101..156).map { id -> // 56 drinks
            when (id) { // a few real ones
                101 -> MenuItem(id, "Zobo", "Chilled hibiscus drink.", category = "drink") // non-alcoholic
                120 -> MenuItem(id, "Star Lager", "Alcoholic (18+). Cold Star lager, 60cl.", category = "drink") // alcoholic
                else -> MenuItem(id, if (id == 156) "Virgin Mojito" else "Drink $id", "Cold drink", category = "drink") // the rest
            } // end of when
        } // end of drinks
        var cart by mutableStateOf(Cart()) // a tray the screen updates
        rule.setContent { KioskTheme { MenuList(food + drinks, cart, { cart = cart.add(it) }, { cart = cart.remove(it) }, Modifier.testTag("menuList")) } } // draw it
        rule.onNodeWithText("Food").assertIsDisplayed() // Food heading at the top
        rule.onNodeWithText("66").assertIsDisplayed() // with its count
        rule.onNodeWithTag("menuList").performScrollToNode(hasText("Drinks")) // scroll down to the Drinks heading
        rule.onNodeWithText("Drinks").assertIsDisplayed() // it's there, after all the food
        rule.onNodeWithTag("menuList").performScrollToNode(hasText("Star Lager")) // keep going to the beer
        rule.onNodeWithText("Cold Star lager, 60cl.").assertIsDisplayed() // description without the label...
        rule.onAllNodesWithText("18+").assertCountEquals(1) // ...and one 18+ badge instead (Zobo has none)
        rule.onNodeWithTag("menuList").performScrollToNode(hasText("Virgin Mojito")) // all the way to the last item
        rule.onNodeWithContentDescription("Add one Virgin Mojito").performClick() // add it
        rule.waitForIdle() // let the screen catch up
        assertEquals(1, cart.qty(156)) // it's in the tray
    } // end of test
} // end of MenuListUiTest
