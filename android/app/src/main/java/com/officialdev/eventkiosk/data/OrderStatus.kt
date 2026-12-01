package com.officialdev.eventkiosk.data // this file lives in the "data" part of the app

/** The three steps every order goes through, with the words people see. */
enum class OrderStatus(val apiValue: String, val label: String, val guestLine: String) { // each step has 3 texts
    RECEIVED("received", "Received", "The kitchen has your order."), // step 1: just placed
    BEING_HANDLED("being_handled", "Being handled", "Someone is bringing it to your table."), // step 2: a staff member took it
    RESOLVED("resolved", "Resolved", "Delivered. Enjoy!"); // step 3: delivered

    val step: Int get() = ordinal // 0, 1 or 2, handy for "is this step done yet?"

    companion object { // helpers that belong to the type itself
        fun from(value: String): OrderStatus = // turns the server's text into a step
            entries.firstOrNull { it.apiValue == value } ?: RECEIVED // unknown text counts as "received"
    } // end of companion
} // end of OrderStatus
