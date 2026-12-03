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

    @Test fun bigNigerianMenuScrollsHasFiveSectionsAndMarksAlcohol() { // v1.3: ~120 items in the five sections, like the default menu
        val food = (1..35).map { MenuItem(it, if (it == 1) "Egusi Soup" else "Dish $it", "Tasty dish number $it") } // 35 food dishes
        val protein = (201..213).map { MenuItem(it, if (it == 201) "Suya" else "Grill $it", "From the grill", category = "protein") } // 13 proteins
        val chops = (301..318).map { MenuItem(it, if (it == 301) "Puff-Puff" else "Snack $it", "Bite-size", category = "small_chops") } // 18 small chops
        val soft = (401..428).map { MenuItem(it, if (it == 401) "Zobo" else "Soft $it", "Chilled", category = "soft_drink") } // 28 soft drinks
        val alcohol = (501..528).map { id -> // 28 alcoholic drinks
            MenuItem(id, when (id) { 501 -> "Star Lager"; 528 -> "Chivita Sangria"; else -> "Spirit $id" }, // a few real names
                if (id == 501) "Alcoholic (18+). Cold Star lager, 60cl." else "Alcoholic (18+). Cold", category = "alcohol") // every one carries the 18+ label
        } // end of alcohol
        var cart by mutableStateOf(Cart()) // a tray the screen updates
        rule.setContent { KioskTheme { MenuList(food + protein + chops + soft + alcohol, cart, { cart = cart.add(it) }, { cart = cart.remove(it) }, Modifier.testTag("menuList")) } } // draw it
        listOf("food", "protein", "small_chops", "soft_drink", "alcohol").forEach { rule.onNodeWithTag("jump-$it").assertExists() } // one jump chip per section
        rule.onNodeWithText("35").assertIsDisplayed() // the Food heading's count is at the top
        listOf("Protein", "Small chops & snacks", "Soft drinks", "Alcoholic drinks").forEach { title -> // every other heading is further down the same page
            rule.onNodeWithTag("menuScroll").performScrollToNode(hasText(title)) // scroll to it
            rule.onAllNodesWithText(title).assertCountEquals(2) // the heading itself plus its jump chip
        } // end of headings
        rule.onNodeWithTag("menuScroll").performScrollToNode(hasText("Star Lager")) // the first beer
        rule.onNodeWithText("Cold Star lager, 60cl.").assertIsDisplayed() // description without the label...
        rule.onNodeWithTag("menuScroll").performScrollToNode(hasText("Zobo")) // back up to a soft drink
        rule.onNodeWithTag("menu-401").assertExists() // Zobo is on the same page as the beer
        rule.onNodeWithTag("menuScroll").performScrollToNode(hasText("Chivita Sangria")) // all the way to the last item
        rule.onNodeWithContentDescription("Add one Chivita Sangria").performClick() // add it
        rule.waitForIdle() // let the screen catch up
        assertEquals(1, cart.qty(528)) // it's in the tray
    } // end of test

    @Test fun oldServerDrinkCategoryStillSplitsIntoSoftAndAlcohol() { // v1.3: a server before 1.3 sends "drink"
        assertEquals(com.officialdev.eventkiosk.data.MenuSection.SOFT_DRINK, MenuItem(1, "Zobo", "Chilled", category = "drink").section) // no label = soft drink
        assertEquals(com.officialdev.eventkiosk.data.MenuSection.ALCOHOL, MenuItem(2, "Star", "Alcoholic (18+). Beer", category = "drink").section) // label = alcoholic
        assertEquals(com.officialdev.eventkiosk.data.MenuSection.FOOD, MenuItem(3, "Rice", "", category = "something-new").section) // anything unknown = food
    } // end of test
} // end of MenuListUiTest
