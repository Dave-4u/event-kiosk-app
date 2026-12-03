package com.officialdev.eventkiosk.data // this file lives in the "data" part of the app

import kotlinx.serialization.Serializable // marks classes that can be turned into/from JSON
import kotlinx.serialization.json.Json // the JSON reader/writer

/** One shared JSON reader. It ignores extra fields, so a newer server never breaks the app. */
val KioskJson = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true } // forgiving settings

@Serializable // can be read from JSON
data class Event( // an event such as "Johnson Wedding"
    val id: Int, // its number in the database
    val name: String, // its name
    val venue: String = "", // where it happens
    val date: String = "", // the day, like "2026-12-12"
    val guestCount: Int = 0, // how many guests (admin list only)
    val menuCount: Int = 0, // v1.3: how many default dishes a brand-new event got (only sent when it's created)
) // end of Event

@Serializable // can be read from JSON
data class Guest( // a guest and their seat
    val id: Int, // their number in the database
    val name: String, // full name
    val table: Int, // table number
    val seat: Int, // seat number
    val inviteCode: String = "", // the code on their card
    val event: Event? = null, // their event (sent when the guest signs in)
    val eventId: Int? = null, // their event id (admin list)
    val eventName: String? = null, // their event name (admin list)
) { // start of extra helpers
    val firstName: String get() = name.trim().split(" ").firstOrNull().orEmpty() // "Ada Johnson" -> "Ada", for friendly greetings
} // end of Guest

@Serializable // can be read from JSON
data class MenuItem( // one dish or drink
    val id: Int, // its number
    val name: String, // e.g. "Jollof Rice"
    val description: String = "", // a short line about it
    val category: String = "food", // v1.3: "food", "protein", "small_chops", "soft_drink" or "alcohol" (older servers sent "drink")
    val available: Boolean = true, // false = greyed out, can't be ordered
    val eventId: Int? = null, // which event's menu (admin only)
) { // start of extra helpers
    val isAlcoholic: Boolean get() = description.startsWith(ALCOHOL_PREFIX) // drinks marked "Alcoholic (18+)." get an 18+ badge
    val cleanDescription: String get() = description.removePrefix(ALCOHOL_PREFIX).trim() // the description without that label (the badge shows it)
    val section: MenuSection get() = MenuSection.of(category, isAlcoholic) // v1.3: which of the 5 menu sections it sits in

    companion object { // shared values
        const val ALCOHOL_PREFIX = "Alcoholic (18+)." // how the server's Nigerian menu marks alcohol (the database has no tag column)
    } // end of companion
} // end of MenuItem

/** v1.3: the five sections of the menu page, in the order guests see them. */
enum class MenuSection(val apiValue: String, val label: String) { // each section: the server's name + the heading people see
    FOOD("food", "Food"), // rice, soups, swallows, sides
    PROTEIN("protein", "Protein"), // suya, asun, peppered chicken, fish...
    SMALL_CHOPS("small_chops", "Small chops & snacks"), // puff-puff, samosa, meat pie, desserts
    SOFT_DRINK("soft_drink", "Soft drinks"), // soft drinks, juices, water, zobo, chapman
    ALCOHOL("alcohol", "Alcoholic drinks"); // beer, wine, spirits, cocktails (18+)

    val isDrink: Boolean get() = this == SOFT_DRINK || this == ALCOHOL // handy for the "18+" hint and the add-item form

    companion object { // helpers that belong to the type
        fun of(category: String, alcoholic: Boolean = false): MenuSection = // turns the server's text into a section
            entries.firstOrNull { it.apiValue == category } // one of the five names
                ?: if (category == "drink") (if (alcoholic) ALCOHOL else SOFT_DRINK) else FOOD // an older server's "drink"/"food"
    } // end of companion
} // end of MenuSection

@Serializable // can be read from JSON
data class OrderLine(val menuItemId: Int, val name: String, val qty: Int) // one line in an order: "2 x Jollof Rice"

@Serializable // can be read from JSON
data class Person(val id: Int? = null, val name: String = "") // a staff member's public details (no email, no password); v1.3: id is empty if the account was deleted later

@Serializable // can be read from JSON
data class OrderGuest(val id: Int, val name: String, val table: Int, val seat: Int) // who ordered and where to deliver

@Serializable // can be read from JSON
data class Complaint( // v1.3: a guest saying a resolved order wasn't right
    val message: String = "", // what they said
    val status: String = "open", // "open" (waiting for staff) or "fixed" (sorted)
    val at: String? = null, // when they said it
    val fixedBy: Person? = null, // who sorted it
    val fixedAt: String? = null, // when it was sorted
) { // start of extra helpers
    val isOpen: Boolean get() = status == "open" // still waiting for someone
} // end of Complaint

@Serializable // can be read from JSON
data class Order( // one order
    val id: Int, // order number
    val eventId: Int = 0, // which event
    val status: String, // "received", "being_handled" or "resolved"
    val note: String = "", // optional note
    val createdAt: String = "", // when it was placed, "2026-12-12 21:05:33"
    val updatedAt: String = "", // when it last changed
    val handledBy: Person? = null, // who took it (null until someone does)
    val guest: OrderGuest, // who and where
    val items: List<OrderLine> = emptyList(), // what they ordered
    val resolvedBy: Person? = null, // v1.3: who marked it resolved (empty for orders resolved before v1.3)
    val resolvedAt: String? = null, // v1.3: when it was marked resolved
    val complaint: Complaint? = null, // v1.3: the guest's complaint, if any
) { // start of extra helpers
    val hasOpenComplaint: Boolean get() = complaint?.isOpen == true // v1.3: a complaint is waiting for staff
    val resolvedLabel: String get() = resolvedBy?.name?.takeIf { it.isNotBlank() } ?: "Not recorded" // v1.3: older orders never saved who resolved them
    val orderStatus: OrderStatus get() = OrderStatus.from(status) // the status as a friendly enum
    val itemCount: Int get() = items.sumOf { it.qty } // total number of things
    val timeLabel: String get() = if (createdAt.length >= 16) createdAt.substring(11, 16) else createdAt // "21:05"
    val number: String get() = "#%03d".format(id) // 7 -> "#007"
} // end of Order

@Serializable // can be read from JSON
data class User( // a staff or admin account (never a password)
    val id: Int, // their number in the database
    val name: String, // their name
    val email: String = "", // their sign-in email
    val role: String, // "staff" or "admin"
    val isOwner: Boolean = false, // true only for the main admin, who approves sign-ups
    val status: String = "approved", // "pending", "approved" or "rejected"
    val createdAt: String = "", // when they signed up, like "2026-12-01 15:04:10"
) { // start of extra helpers
    val isAdmin: Boolean get() = role == "admin" // quick check used by the screens
    val isSuspended: Boolean get() = status == "suspended" // v1.3: paused by an admin; can't sign in
    val firstName: String get() = name.trim().split(" ").firstOrNull().orEmpty() // "Chioma Eze" -> "Chioma"
    val askedOn: String get() = if (createdAt.length >= 16) createdAt.substring(0, 16) else createdAt // "2026-12-01 15:04"
} // end of User

@Serializable // can be read from JSON
data class SignUpReply(val status: String = "pending", val message: String = "") // what the server says after "Create account"

@Serializable // can be read from JSON
data class Stats( // the admin dashboard numbers
    val guests: Int = 0, // how many guests
    val ordersToday: Int = 0, // orders placed today
    val pending: Int = 0, // not yet resolved
    val resolved: Int = 0, // finished
    val openComplaints: Int = 0, // v1.3: complaints still waiting for staff
    val latest: List<Order> = emptyList(), // the newest orders
) // end of Stats

@Serializable // can be read from JSON
data class GuestLogin(val token: String, val guest: Guest) // what the server sends after a good invite code

@Serializable // can be read from JSON
data class StaffLogin(val token: String, val user: User) // what the server sends after a good staff login

@Serializable // can be read from JSON
data class ApiErrorBody(val error: String = "", val ended: Boolean = false) // the server's error shape: { "error": "...", "ended": true } (v1.3.1 reads "ended")

@Serializable // can be read from JSON
data class NewCode(val id: Int, val inviteCode: String) // a guest's fresh invite code

@Serializable // can be read from JSON
data class SessionReply(val token: String, val user: User? = null, val guest: Guest? = null) // v1.3: GET /api/auth/session: who you are now + a fresh token

@Serializable // can be read from JSON
data class FillReply(val added: Int = 0) // v1.3: how many default dishes were added to an event

@Serializable // can be read from JSON
data class RemovedIds(val ids: List<Int> = emptyList()) // v1.3: the live "orders:removed" message

@Serializable // can be read from JSON
data class SessionEnded(val reason: String = "") // v1.3: the live "session:ended" message

