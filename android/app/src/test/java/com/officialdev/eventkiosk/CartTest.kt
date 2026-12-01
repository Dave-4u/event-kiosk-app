package com.officialdev.eventkiosk // same package as the app, so tests can see its code

import com.officialdev.eventkiosk.data.Cart // the tray we are testing
import com.officialdev.eventkiosk.data.MenuItem // menu items to put in it
import org.junit.Assert.assertEquals // "these must be equal"
import org.junit.Assert.assertTrue // "this must be true"
import org.junit.Test // marks a test

class CartTest { // tests for the guest's tray
    private val jollof = MenuItem(1, "Jollof Rice") // an available food
    private val chapman = MenuItem(4, "Chapman", category = "drink") // an available drink
    private val water = MenuItem(5, "Bottled Water", available = false) // an unavailable drink

    @Test fun addAndRemoveChangeQuantity() { // + and − work
        val c = Cart().add(jollof).add(jollof).add(chapman).remove(jollof) // 2 jollof, 1 chapman, minus 1 jollof
        assertEquals(1, c.qty(1)) // 1 jollof left
        assertEquals(1, c.qty(4)) // 1 chapman
        assertEquals(2, c.totalItems) // 2 things in total
    } // end of test

    @Test fun unavailableItemCannotBeAdded() { // finished items are blocked
        val c = Cart().add(water) // try to add water
        assertTrue(c.isEmpty) // still empty
    } // end of test

    @Test fun removingBelowZeroDoesNothing() { // − on nothing is safe
        assertTrue(Cart().remove(jollof).isEmpty) // still empty
        assertEquals(emptyMap<Int, Int>(), Cart().add(jollof).remove(jollof).quantities) // the item disappears at zero
    } // end of test

    @Test fun quantityIsCappedAtTwenty() { // same limit as the server
        var c = Cart() // empty tray
        repeat(25) { c = c.add(jollof) } // press + 25 times
        assertEquals(Cart.MAX_PER_ITEM, c.qty(1)) // stops at 20
    } // end of test

    @Test fun linesFollowMenuOrderAndDropRunOutItems() { // Confirm screen order + live run-outs
        val c = Cart().add(chapman).add(jollof) // added in reverse order
        val menu = listOf(jollof, chapman) // menu order
        assertEquals(listOf("Jollof Rice", "Chapman"), c.lines(menu).map { it.first.name }) // shown in menu order
        val ranOut = c.withoutUnavailable(listOf(jollof, chapman.copy(available = false))) // chapman runs out
        assertEquals(listOf(1 to 1), ranOut.toRequestItems()) // only jollof remains
    } // end of test
} // end of CartTest
