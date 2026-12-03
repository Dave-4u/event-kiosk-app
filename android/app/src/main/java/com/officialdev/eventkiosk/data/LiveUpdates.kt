package com.officialdev.eventkiosk.data // this file lives in the "data" part of the app

import io.socket.client.IO // Socket.IO connection options
import io.socket.client.Socket // one live connection

/**
 * Keeps one Socket.IO connection open to the server.
 * The server pushes "order:new", "order:updated", "menu:changed" and (to the main admin only) "account:new" / "account:updated".
 */
class LiveUpdates { // start of the class
    private var socket: Socket? = null // the open connection (null when signed out)

    var onOrderNew: (Order) -> Unit = {} // called when a new order arrives (staff)
    var onOrderUpdated: (Order) -> Unit = {} // called when an order changes status
    var onMenuChanged: (MenuItem) -> Unit = {} // called when a menu item is switched on/off or added
    var onAccountNew: (User) -> Unit = {} // called when someone signs up (main admin only)
    var onAccountUpdated: (User) -> Unit = {} // called when a sign-up is approved or rejected (main admin only)
    var onConnectionChanged: (Boolean) -> Unit = {} // called with true/false when we connect/disconnect
    var onOrdersRemoved: (List<Int>) -> Unit = {} // v1.3: an admin deleted orders (or the guest/event they belonged to)
    var onSessionEnded: (String) -> Unit = {} // v1.3: this account was suspended/deleted, or this guest removed or given a new code
    var onSessionChanged: () -> Unit = {} // v1.3: this admin was made regular staff

    fun connect(baseUrl: String, token: String) { // opens the live connection
        disconnect() // close any old one first
        val opts = IO.Options.builder() // connection settings
            .setAuth(mapOf("token" to token)) // send our login token; the server refuses us without it
            .setReconnection(true) // if Wi-Fi drops, keep trying to reconnect
            .build() // make the settings
        val s = IO.socket(baseUrl, opts) // create the connection (not open yet)
        s.on(Socket.EVENT_CONNECT) { onConnectionChanged(true) } // connected
        s.on(Socket.EVENT_DISCONNECT) { onConnectionChanged(false) } // lost connection
        s.on("order:new") { args -> parse<Order>(args)?.let(onOrderNew) } // new order pushed by the server
        s.on("order:updated") { args -> parse<Order>(args)?.let(onOrderUpdated) } // order status changed
        s.on("menu:changed") { args -> parse<MenuItem>(args)?.let(onMenuChanged) } // menu changed
        s.on("account:new") { args -> parse<User>(args)?.let(onAccountNew) } // a new sign-up request
        s.on("account:updated") { args -> parse<User>(args)?.let(onAccountUpdated) } // a request was approved/rejected
        s.on("orders:removed") { args -> parse<RemovedIds>(args)?.let { onOrdersRemoved(it.ids) } } // v1.3: orders deleted by an admin
        s.on("session:ended") { args -> onSessionEnded(parse<SessionEnded>(args)?.reason.orEmpty()) } // v1.3: sign this phone out
        s.on("session:changed") { onSessionChanged() } // v1.3: my role changed; reload who I am
        s.connect() // open it
        socket = s // remember it
    } // end of connect

    fun disconnect() { // closes the live connection
        socket?.off() // stop listening to events
        socket?.disconnect() // close it
        socket = null // forget it
    } // end of disconnect

    private inline fun <reified T> parse(args: Array<Any?>): T? = // turns a pushed message into a Kotlin object
        runCatching { KioskJson.decodeFromString<T>(args.first().toString()) }.getOrNull() // null if it looks wrong
} // end of LiveUpdates
