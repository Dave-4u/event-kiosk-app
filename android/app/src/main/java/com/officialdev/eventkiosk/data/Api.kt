package com.officialdev.eventkiosk.data // this file lives in the "data" part of the app

import kotlinx.coroutines.Dispatchers // lets us move network work off the screen thread
import kotlinx.coroutines.withContext // runs a block on another thread and waits for it
import kotlinx.serialization.json.JsonArray // a JSON list
import kotlinx.serialization.json.JsonElement // any JSON value
import kotlinx.serialization.json.JsonObject // a JSON object { ... }
import kotlinx.serialization.json.JsonPrimitive // a plain JSON value (text/number/true/false)
import kotlinx.serialization.json.buildJsonObject // a quick way to make a JSON object
import kotlinx.serialization.json.put // adds a field inside buildJsonObject
import okhttp3.MediaType.Companion.toMediaType // turns "application/json" into a media type
import okhttp3.OkHttpClient // the HTTP client that actually talks to the server
import okhttp3.Request // one HTTP request
import okhttp3.RequestBody.Companion.toRequestBody // turns text into a request body
import java.io.IOException // the error you get when the network fails
import java.util.concurrent.TimeUnit // seconds, milliseconds, etc.

/** An error with a message that is safe to show to people. */
class ApiException( // a failed call, in words people understand
    message: String, // what to show
    val code: Int = 0, // HTTP status (0 = no answer)
    val sessionEnded: Boolean = false, // v1.3.1: true ONLY when our own server clearly said "you're signed out" (not ngrok, a proxy or a web page)
) : Exception(message) // end of ApiException

/** Talks to the Node.js server over HTTP. One function per server address. */
class Api( // start of the class
    var baseUrl: String, // the server address, e.g. http://10.0.2.2:4000
    private val client: OkHttpClient = defaultClient(), // the HTTP client (tests can pass their own)
) { // start of the body
    var token: String? = null // the login token; sent with every request once signed in

    // ---------- sign in ----------
    suspend fun guestLogin(code: String): GuestLogin = // guest signs in with the invite code
        post("/api/auth/guest", buildJsonObject { put("code", code) }) // send { code }

    suspend fun staffLogin(email: String, password: String): StaffLogin = // staff/admin sign in
        post("/api/auth/login", buildJsonObject { put("email", email); put("password", password) }) // sent over the network only, never saved

    suspend fun signUp(name: String, email: String, password: String, role: String): SignUpReply = post( // ask for a staff/admin account
        "/api/auth/signup", // where
        buildJsonObject { put("name", name); put("email", email); put("password", password); put("role", role) } // sent once, never saved on the phone
    ) // end of signUp

    suspend fun session(): SessionReply = get("/api/auth/session") // v1.3: "am I still signed in?" -> who I am now + a fresh token

    // ---------- guest ----------
    suspend fun me(): Guest = get("/api/guest/me") // my seat details
    suspend fun guestMenu(): List<MenuItem> = get("/api/guest/menu") // my event's menu
    suspend fun myOrders(): List<Order> = get("/api/guest/orders") // my orders
    suspend fun myOrder(id: Int): Order = get("/api/guest/orders/$id") // one of my orders
    suspend fun placeOrder(cart: Cart, note: String = ""): Order = post( // send the tray to the kitchen
        "/api/guest/orders", // where
        JsonObject( // the body
            mapOf( // its fields
                "note" to JsonPrimitive(note), // optional note
                "items" to JsonArray(cart.toRequestItems().map { (id, qty) -> // every line in the tray
                    buildJsonObject { put("menuItemId", id); put("qty", qty) } // { menuItemId, qty }
                }), // end of items
            ) // end of fields
        ) // end of body
    ) // end of placeOrder
    suspend fun complain(orderId: Int, message: String): Order = post( // v1.3: "this wasn't right" on a resolved order
        "/api/guest/orders/$orderId/complaint", buildJsonObject { put("message", message) } // where + what they said
    ) // end of complain

    // ---------- staff ----------
    suspend fun staffOrders(status: OrderStatus? = null): List<Order> = // all orders, or one status
        get("/api/staff/orders" + (status?.let { "?status=${it.apiValue}" } ?: "")) // add ?status= when asked
    suspend fun staffOrder(id: Int): Order = get("/api/staff/orders/$id") // one order
    suspend fun takeOrder(id: Int): Order = post("/api/staff/orders/$id/take", JsonObject(emptyMap())) // "I'm on it"
    suspend fun resolveOrder(id: Int): Order = post("/api/staff/orders/$id/resolve", JsonObject(emptyMap())) // "Delivered"
    suspend fun rectify(id: Int): Order = post("/api/staff/orders/$id/rectify", JsonObject(emptyMap())) // v1.3: "I've sorted the complaint"

    // ---------- admin ----------
    suspend fun stats(): Stats = get("/api/admin/stats") // dashboard numbers
    suspend fun events(): List<Event> = get("/api/admin/events") // all events
    suspend fun addEvent(name: String, venue: String, date: String): Event = // create an event
        post("/api/admin/events", buildJsonObject { put("name", name); put("venue", venue); put("date", date) }) // send it
    suspend fun deleteEvent(id: Int) { call("DELETE", "/api/admin/events/$id", null) } // v1.3: remove an event and everything on it
    suspend fun fillDefaultMenu(eventId: Int): FillReply = post("/api/admin/events/$eventId/default-menu", JsonObject(emptyMap())) // v1.3: add the default menu
    suspend fun guests(eventId: Int? = null): List<Guest> = // guests, optionally for one event
        get("/api/admin/guests" + (eventId?.let { "?eventId=$it" } ?: "")) // add ?eventId= when given
    suspend fun addGuest(name: String, eventId: Int, table: Int, seat: Int): Guest = post( // create a guest (server makes the code)
        "/api/admin/guests", // where
        buildJsonObject { put("name", name); put("eventId", eventId); put("table", table); put("seat", seat) } // what
    ) // end of addGuest
    suspend fun newCode(guestId: Int): NewCode = post("/api/admin/guests/$guestId/code", JsonObject(emptyMap())) // fresh invite code
    suspend fun deleteGuest(id: Int) { call("DELETE", "/api/admin/guests/$id", null) } // v1.3: remove a guest and their orders
    suspend fun adminMenu(eventId: Int? = null): List<MenuItem> = // the menu, optionally for one event
        get("/api/admin/menu" + (eventId?.let { "?eventId=$it" } ?: "")) // add ?eventId= when given
    suspend fun addMenuItem(name: String, description: String, category: String, eventId: Int, addToDefaults: Boolean = false): MenuItem = post( // new dish
        "/api/admin/menu", // where
        buildJsonObject { put("name", name); put("description", description); put("category", category); put("eventId", eventId); put("addToDefaults", addToDefaults) } // what (v1.3: plus "also on the default menu")
    ) // end of addMenuItem
    suspend fun setAvailable(id: Int, available: Boolean): MenuItem = // switch an item on/off
        send("PATCH", "/api/admin/menu/$id", buildJsonObject { put("available", available) }) // PATCH = change part of something
    suspend fun adminOrders(status: OrderStatus? = null): List<Order> = // orders with an optional filter
        get("/api/admin/orders" + (status?.let { "?status=${it.apiValue}" } ?: "")) // add ?status= when asked
    suspend fun deleteOrder(id: Int) { call("DELETE", "/api/admin/orders/$id", null) } // v1.3: remove one order
    suspend fun activity(): List<Order> = get("/api/admin/activity") // v1.3: most recently changed orders, with who resolved them
    suspend fun staffList(): List<User> = get("/api/admin/staff") // the team
    suspend fun suspendStaff(id: Int): User = post("/api/admin/staff/$id/suspend", JsonObject(emptyMap())) // v1.3: pause an account
    suspend fun unsuspendStaff(id: Int): User = post("/api/admin/staff/$id/unsuspend", JsonObject(emptyMap())) // v1.3: bring it back
    suspend fun downgradeStaff(id: Int): User = post("/api/admin/staff/$id/downgrade", JsonObject(emptyMap())) // v1.3: main admin only: admin -> staff
    suspend fun deleteStaff(id: Int) { call("DELETE", "/api/admin/staff/$id", null) } // v1.3: remove an account for good
    suspend fun addStaff(name: String, email: String, password: String, role: String): User = post( // new team member
        "/api/admin/staff", // where
        buildJsonObject { put("name", name); put("email", email); put("password", password); put("role", role) } // what
    ) // end of addStaff

    suspend fun pendingAccounts(): List<User> = get("/api/admin/accounts/pending") // sign-ups waiting for the main admin
    suspend fun approveAccount(id: Int): User = post("/api/admin/accounts/$id/approve", JsonObject(emptyMap())) // say yes
    suspend fun rejectAccount(id: Int): User = post("/api/admin/accounts/$id/reject", JsonObject(emptyMap())) // say no

    // ---------- plumbing ----------
    private suspend inline fun <reified T> get(path: String): T = decode(call("GET", path, null)) // GET and read JSON
    private suspend inline fun <reified T> post(path: String, body: JsonElement): T = decode(call("POST", path, body)) // POST and read JSON
    private suspend inline fun <reified T> send(method: String, path: String, body: JsonElement): T = // any other method
        decode(call(method, path, body)) // send and read JSON

    private inline fun <reified T> decode(text: String): T = KioskJson.decodeFromString(text) // JSON text -> Kotlin object

    suspend fun call(method: String, path: String, body: JsonElement?): String = withContext(Dispatchers.IO) { // network on a background thread
        val builder = Request.Builder().url(baseUrl.trimEnd('/') + path) // full address
        token?.let { builder.header("Authorization", "Bearer $it") } // add the login token if we have one
        builder.header("ngrok-skip-browser-warning", "true") // v1.3.1: ask a free ngrok link to never put its "Visit Site" page in front of the app
        val reqBody = body?.toString()?.toRequestBody(JSON) // the JSON body, if any
        builder.method(method, reqBody) // GET/POST/PATCH/DELETE (v1.3 adds DELETE, which has no body)
        try { // the network can fail
            client.newCall(builder.build()).execute().use { res -> // send it and wait for the answer
                val text = res.body?.string().orEmpty() // the answer as text
                if (!res.isSuccessful) { // the server said no (4xx/5xx)
                    val body = runCatching { KioskJson.decodeFromString<ApiErrorBody>(text) }.getOrNull() // our server's JSON, or null for an HTML/proxy page
                    val msg = body?.error // its friendly message
                    val ours = !msg.isNullOrBlank() && res.header("ngrok-error-code") == null // v1.3.1: a real answer from our API, not an ngrok error page
                    throw ApiException( // turn it into our error
                        msg?.takeIf { it.isNotBlank() } ?: "Something went wrong (${res.code}). Please try again.", // message to show
                        res.code, // the status code
                        sessionEnded = ours && (body?.ended == true || res.code == 401), // v1.3.1: sign out only on our own 401 / "ended": true
                    ) // end of throw
                } // end of failure branch
                text // success: hand back the text
            } // end of use
        } catch (e: IOException) { // no network / server off / wrong address
            throw ApiException( // a message people understand
                "We can't reach the kiosk server right now. Check your Wi-Fi, or the server address in settings." // friendly text
            ) // end of throw
        } // end of try/catch
    } // end of call

    companion object { // shared helpers
        private val JSON = "application/json; charset=utf-8".toMediaType() // "this body is JSON"
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder() // the normal HTTP client
            .connectTimeout(8, TimeUnit.SECONDS) // give up connecting after 8 s
            .readTimeout(15, TimeUnit.SECONDS) // give up waiting for an answer after 15 s
            .build() // make it
    } // end of companion
} // end of Api
