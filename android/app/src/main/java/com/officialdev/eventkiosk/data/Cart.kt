package com.officialdev.eventkiosk.data // this file lives in the "data" part of the app

/**
 * The guest's tray before they place the order.
 * It never changes in place: every change returns a new Cart, which keeps screen updates simple.
 */
data class Cart(val quantities: Map<Int, Int> = emptyMap()) { // menu item id -> how many

    fun qty(itemId: Int): Int = quantities[itemId] ?: 0 // how many of this item (0 if none)

    fun add(item: MenuItem): Cart { // adds one of an item
        if (!item.available) return this // can't add something that has run out
        val now = qty(item.id) // how many we have now
        if (now >= MAX_PER_ITEM) return this // stop at the limit
        return copy(quantities = quantities + (item.id to now + 1)) // a new cart with one more
    } // end of add

    fun remove(item: MenuItem): Cart { // takes one away
        val now = qty(item.id) // how many we have now
        return when { // three cases
            now <= 0 -> this // nothing to remove
            now == 1 -> copy(quantities = quantities - item.id) // the last one: drop the item completely
            else -> copy(quantities = quantities + (item.id to now - 1)) // one fewer
        } // end of when
    } // end of remove

    val totalItems: Int get() = quantities.values.sum() // total number of things in the tray
    val isEmpty: Boolean get() = totalItems == 0 // true when nothing is picked

    fun lines(menu: List<MenuItem>): List<Pair<MenuItem, Int>> = // the tray in menu order, for the Confirm screen
        menu.filter { qty(it.id) > 0 }.map { it to qty(it.id) } // only items we picked, with their amounts

    fun withoutUnavailable(menu: List<MenuItem>): Cart { // removes anything the kitchen just switched off
        val off = menu.filter { !it.available }.map { it.id }.toSet() // ids that are now unavailable
        return copy(quantities = quantities.filterKeys { it !in off }) // keep the rest
    } // end of withoutUnavailable

    fun toRequestItems(): List<Pair<Int, Int>> = quantities.filterValues { it > 0 }.map { it.key to it.value } // (id, qty) pairs to send

    companion object { const val MAX_PER_ITEM = 20 } // same limit as the server
} // end of Cart
