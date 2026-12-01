package com.officialdev.eventkiosk // the app's main package

import android.app.Application // the running app (gives us storage)
import android.content.Context // needed to open saved settings
import android.util.Log // writes to the developer log
import androidx.compose.runtime.getValue // read state with "by"
import androidx.compose.runtime.mutableStateListOf // a list the screens watch for changes
import androidx.compose.runtime.mutableIntStateOf // a whole number the screens watch for changes
import androidx.compose.runtime.mutableStateOf // a value the screens watch for changes
import androidx.compose.runtime.setValue // write state with "by"
import androidx.lifecycle.AndroidViewModel // keeps state alive when the phone rotates
import androidx.lifecycle.viewModelScope // background jobs that stop when the app closes
import com.officialdev.eventkiosk.data.Api // talks to the server
import com.officialdev.eventkiosk.data.ApiException // a friendly server error
import com.officialdev.eventkiosk.data.Cart // the guest's tray
import com.officialdev.eventkiosk.data.Event // an event
import com.officialdev.eventkiosk.data.Guest // a guest
import com.officialdev.eventkiosk.data.InviteLink // cleans an invite code from a deep link
import com.officialdev.eventkiosk.data.InviteShare // draws the card and opens the share sheet
import com.officialdev.eventkiosk.data.LiveUpdates // Socket.IO connection
import com.officialdev.eventkiosk.data.MenuItem // a dish or drink
import com.officialdev.eventkiosk.data.Order // an order
import com.officialdev.eventkiosk.data.OrderStatus // the three steps
import com.officialdev.eventkiosk.data.ServerUrl // cleans up server addresses
import com.officialdev.eventkiosk.data.Stats // dashboard numbers
import com.officialdev.eventkiosk.data.User // staff/admin account
import kotlinx.coroutines.CancellationException // "this job was stopped on purpose"
import kotlinx.coroutines.launch // start a background job

/** Every screen the app can show. The back stack is just a list of these. */
sealed interface Screen { // a closed list of screens
    data object EnterCode : Screen // first screen: type your invite code
    data object StaffLogin : Screen // staff/admin sign-in
    data object SignUp : Screen // staff/admin: ask for an account
    data class SignUpSent(val name: String) : Screen // "request sent, wait for approval"
    data object YourSeat : Screen // guest: welcome + table and seat
    data object Menu : Screen // guest: the menu
    data object ConfirmOrder : Screen // guest: check before sending
    data class OrderStatusScreen(val orderId: Int) : Screen // guest: live status of one order
    data object LiveOrders : Screen // staff: the order list
    data class OrderDetail(val orderId: Int) : Screen // staff: one order
    data class OrderResolved(val orderId: Int) : Screen // staff: "done!" moment
    data object Admin : Screen // admin: the tabbed area
    data object AdminStaff : Screen // admin: staff list
} // end of Screen

enum class AdminTab(val label: String) { Home("Home"), Events("Events"), Guests("Guests"), Menu("Menu"), Orders("Orders") } // admin bottom bar tabs

/**
 * Holds all app state and talks to the server.
 * Screens only read this state and call these functions; they never call the server directly.
 */
class AppViewModel(app: Application) : AndroidViewModel(app) { // start of the class

    private val prefs = app.getSharedPreferences("kiosk", Context.MODE_PRIVATE) // small private settings file (only the server address)

    var serverUrl by mutableStateOf(prefs.getString("server", null) ?: BuildConfig.DEFAULT_SERVER_URL) // saved address, or the default
        private set // only this class may change it
    private val api = Api(serverUrl) // the server client
    private val live = LiveUpdates() // the live connection

    val stack = mutableStateListOf<Screen>(Screen.EnterCode) // screens opened so far; the last one is showing
    val screen: Screen get() = stack.last() // the screen on top

    var busy by mutableStateOf(false); private set // true while waiting for the server (shows spinners)
    var message by mutableStateOf<String?>(null); private set // banner text (null = no banner)
    var messageIsError by mutableStateOf(true); private set // dark banner for errors, green for good news
    var liveConnected by mutableStateOf(false); private set // is the live connection up?

    var guest by mutableStateOf<Guest?>(null); private set // signed-in guest (or null)
    var user by mutableStateOf<User?>(null); private set // signed-in staff/admin (or null)

    var menu by mutableStateOf<List<MenuItem>>(emptyList()); private set // guest's menu
    var cart by mutableStateOf(Cart()); private set // guest's tray
    var myOrders by mutableStateOf<List<Order>>(emptyList()); private set // guest's orders

    var orders by mutableStateOf<List<Order>>(emptyList()); private set // staff's order list
    var staffTab by mutableIntStateOf(0) // which staff tab is open (0 New, 1 Handling, 2 Done)

    var adminTab by mutableStateOf(AdminTab.Home) // which admin tab is open
    var stats by mutableStateOf(Stats()); private set // dashboard numbers
    var events by mutableStateOf<List<Event>>(emptyList()); private set // events list
    var guests by mutableStateOf<List<Guest>>(emptyList()); private set // guests list
    var adminMenu by mutableStateOf<List<MenuItem>>(emptyList()); private set // menu (admin view)
    var adminOrders by mutableStateOf<List<Order>>(emptyList()); private set // orders (admin view)
    var adminOrderFilter by mutableStateOf<OrderStatus?>(null) // orders filter (null = all)
    var staffList by mutableStateOf<List<User>>(emptyList()); private set // the team
    var pendingAccounts by mutableStateOf<List<User>>(emptyList()); private set // sign-ups waiting for the main admin
    var adminEventId by mutableStateOf<Int?>(null) // which event the Guests/Menu tabs show

    init { // runs once when the ViewModel is made
        live.onConnectionChanged = { ok -> viewModelScope.launch { liveConnected = ok } } // update the "live" dot (on the main thread)
        live.onOrderNew = { o -> viewModelScope.launch { upsertOrder(o, isNew = true) } } // a new order arrived
        live.onOrderUpdated = { o -> viewModelScope.launch { upsertOrder(o, isNew = false) } } // an order changed
        live.onMenuChanged = { m -> viewModelScope.launch { menuChanged(m) } } // the menu changed
        live.onAccountNew = { a -> viewModelScope.launch { accountRequested(a) } } // someone signed up (main admin only)
        live.onAccountUpdated = { a -> viewModelScope.launch { accountDecided(a) } } // a request was handled (maybe on another phone)
    } // end of init

    // ---------- navigation ----------
    fun go(s: Screen) { stack.add(s) } // open a screen on top
    fun back(): Boolean { // go back one screen
        if (stack.size <= 1) return false // already on the first screen
        stack.removeAt(stack.lastIndex) // drop the top one
        return true // we went back
    } // end of back
    private fun resetTo(s: Screen) { stack.clear(); stack.add(s) } // forget history and show one screen

    fun say(text: String, error: Boolean = true) { message = text; messageIsError = error } // show a banner
    fun dismissMessage() { message = null } // hide the banner

    /** Runs a server call with a spinner, and turns any failure into a human message. */
    private fun work(block: suspend () -> Unit) { // start of work
        viewModelScope.launch { // run in the background
            busy = true // show spinners
            try { block() } catch (e: ApiException) { // the server (or network) said no
                Log.w("EventKiosk", "Server said: ${e.code} ${e.message}") // note for developers (never contains passwords)
                if (e.code == 401 && (guest != null || user != null)) { signOut(); say("Your session ended. Please sign in again.") } // token expired
                else say(e.message ?: "Something went wrong.") // show the server's friendly message
            } catch (e: CancellationException) { // the job was stopped on purpose
                throw e // let it stop properly
            } catch (e: Exception) { // anything we didn't expect
                Log.e("EventKiosk", "Unexpected error", e) // note for developers
                say("Something unexpected happened. Please try again.") // don't crash the app
            } finally { busy = false } // hide spinners no matter what
        } // end of launch
    } // end of work

    val defaultServerUrl: String get() = BuildConfig.DEFAULT_SERVER_URL // the address built into this copy of the app

    fun resetServer() { // "Use the built-in address" in Server settings
        updateServer(defaultServerUrl) // save the address this copy of the app was built with
    } // end of resetServer

    fun updateServer(input: String): Boolean { // saves a new server address
        val url = ServerUrl.normalize(input) ?: return false // clean it up, or refuse
        serverUrl = url // use it now
        api.baseUrl = url // tell the client
        prefs.edit().putString("server", url).apply() // remember it for next time
        say("Server saved. We'll use $url from now on.", error = false) // good news banner
        return true // saved
    } // end of updateServer

    // ---------- sign in / out ----------
    fun openInvite(code: String) { // the guest arrived from a share link (eventkiosk://... or the https invite page)
        val cleaned = InviteLink.normalize(code) // make it XXXX-XXXX, or null if it isn't a real code
        if (cleaned == null) { say("That invite link doesn't look right. Try typing the code on your card."); return } // bad shape
        if (guest?.inviteCode?.equals(cleaned, ignoreCase = true) == true) { // already signed in as this guest
            resetTo(Screen.YourSeat) // just show their seat (no extra sign-in)
            return // done
        } // end of already-signed-in branch
        if (guest != null || user != null) { // someone else (or staff) is signed in on this phone
            live.disconnect() // close their live updates
            api.token = null // forget their token
            guest = null; user = null // nobody signed in, so enterCode can sign the new guest in
            cart = Cart(); menu = emptyList(); myOrders = emptyList(); orders = emptyList() // clear leftover data
            stats = Stats(); guests = emptyList(); adminOrders = emptyList(); staffList = emptyList(); pendingAccounts = emptyList() // clear admin data
        } // end of switch-user branch
        enterCode(cleaned) // the same sign-in the typed-code button uses, then Your Seat
    } // end of openInvite

    fun eventFor(guest: Guest): Event = // the event to put on a share card (from the guest, or the admin's event list)
        guest.event // already attached when the guest signed in
            ?: events.firstOrNull { it.id == guest.eventId } // admin list: look up venue and date
            ?: Event(id = guest.eventId ?: 0, name = guest.eventName ?: "Your event") // name only, if that's all we have

    fun shareInvite(context: Context, guest: Guest) { // "Share invite" on the admin list, or "Share my invite card" on Your Seat
        if (guest.inviteCode.isBlank()) { say("This guest doesn't have a code yet."); return } // shouldn't happen
        try { // drawing or opening the share sheet can fail
            InviteShare.share(context, guest, eventFor(guest), serverUrl) // picture + words + both links
        } catch (e: Exception) { // something went wrong
            Log.e("EventKiosk", "Could not share invite", e) // note for developers
            say("We couldn't open the share menu. Please try again.") // a calm message
        } // end of try/catch
    } // end of shareInvite

    fun enterCode(code: String) { // guest typed their invite code
        if (code.isBlank()) { say("Please type the code on your invite card."); return } // nothing typed
        work { // talk to the server
            val r = api.guestLogin(code.trim()) // check the code
            api.token = r.token // keep the token in memory only
            guest = r.guest // remember the guest
            cart = Cart() // empty tray
            live.connect(serverUrl, r.token) // open live updates
            resetTo(Screen.YourSeat) // show the seat screen
            menu = api.guestMenu() // load the menu in advance
            myOrders = api.myOrders() // and any earlier orders
        } // end of work
    } // end of enterCode

    fun staffSignIn(email: String, password: String) { // staff/admin pressed "Sign in"
        if (email.isBlank() || password.isBlank()) { say("Please enter your email and password."); return } // missing fields
        work { // talk to the server
            val r = api.staffLogin(email.trim(), password) // the password goes to the server once and is never stored
            api.token = r.token // keep the token in memory only
            user = r.user // remember who signed in
            live.connect(serverUrl, r.token) // open live updates
            if (r.user.role == "admin") { // admins go to the dashboard
                resetTo(Screen.Admin); adminTab = AdminTab.Home; loadAdmin(AdminTab.Home) // open Home and load numbers
                if (r.user.isOwner) pendingAccounts = api.pendingAccounts() // the main admin also sees who is waiting
            } else { // staff go to live orders
                resetTo(Screen.LiveOrders); orders = api.staffOrders() // open the list and load it
            } // end of if
        } // end of work
    } // end of staffSignIn

    fun signOut() { // sign out and forget everything
        live.disconnect() // close live updates
        api.token = null // forget the token
        guest = null; user = null // nobody signed in
        cart = Cart(); menu = emptyList(); myOrders = emptyList(); orders = emptyList() // clear guest + staff data
        stats = Stats(); guests = emptyList(); adminOrders = emptyList(); staffList = emptyList(); pendingAccounts = emptyList() // clear admin data
        resetTo(Screen.EnterCode) // back to the first screen
    } // end of signOut

    fun signUp(name: String, email: String, password: String, again: String, role: String) { // "Send request" on the sign-up screen
        val problem = signUpProblem(name, email, password, again) // check on the phone first, for a quick answer
        if (problem != null) { say(problem); return } // explain what to fix
        work { // talk to the server
            api.signUp(name.trim(), email.trim(), password, role) // the server hashes the password and saves the request as "pending"
            stack.removeAll { it == Screen.SignUp } // close the form (the typed password goes with it)
            go(Screen.SignUpSent(name.trim())) // show the "request sent" screen
        } // end of work
    } // end of signUp

    // ---------- guest ----------
    fun refreshMenu() = work { menu = api.guestMenu() } // reload the menu
    fun add(item: MenuItem) { cart = cart.add(item) } // + button
    fun remove(item: MenuItem) { cart = cart.remove(item) } // − button

    fun placeOrder() { // "Place order" pressed
        if (cart.isEmpty) { say("Your tray is empty. Pick something from the menu first."); return } // nothing picked
        work { // talk to the server
            try { // ordering can fail if something just ran out
                val o = api.placeOrder(cart) // send the tray
                cart = Cart() // empty the tray
                myOrders = listOf(o) + myOrders.filter { it.id != o.id } // add it to my orders
                stack.removeAll { it == Screen.ConfirmOrder || it == Screen.Menu } // close Menu and Confirm
                go(Screen.OrderStatusScreen(o.id)) // show the live status
            } catch (e: ApiException) { // the server refused
                if (e.code == 409) { // 409 = something ran out a moment ago
                    menu = api.guestMenu() // get the fresh menu
                    cart = cart.withoutUnavailable(menu) // drop the finished items from the tray
                    if (screen == Screen.ConfirmOrder) back() // go back to the menu so they can choose again
                } // end of 409 branch
                throw e // let work() show the message
            } // end of try/catch
        } // end of work
    } // end of placeOrder

    fun orderById(id: Int): Order? = // finds an order in any of our lists
        myOrders.firstOrNull { it.id == id } ?: orders.firstOrNull { it.id == id } ?: adminOrders.firstOrNull { it.id == id } // first match

    fun refreshMyOrder(id: Int) = work { // reload one of my orders
        val o = api.myOrder(id) // ask the server
        myOrders = myOrders.map { if (it.id == id) o else it }.let { l -> if (l.any { it.id == id }) l else listOf(o) + l } // replace or add
    } // end of refreshMyOrder

    // ---------- staff ----------
    fun refreshOrders() = work { orders = api.staffOrders() } // reload the staff list

    fun takeOrder(id: Int) = work { // "Take order"
        val o = api.takeOrder(id) // tell the server
        upsertOrder(o, false) // update our list
        if (screen !is Screen.OrderDetail) go(Screen.OrderDetail(id)) // open the detail screen
    } // end of takeOrder

    fun resolveOrder(id: Int) = work { // "Mark as resolved"
        val o = api.resolveOrder(id) // tell the server
        upsertOrder(o, false) // update our list
        if (screen is Screen.OrderDetail) stack.removeAt(stack.lastIndex) // close the detail screen
        go(Screen.OrderResolved(id)) // show the "done!" screen
    } // end of resolveOrder

    fun backToOrders() { // "Back to orders"
        stack.removeAll { it is Screen.OrderDetail || it is Screen.OrderResolved } // close detail/resolved screens
        staffTab = 0 // show the New tab
    } // end of backToOrders

    // ---------- live updates from Socket.IO ----------
    private fun upsertOrder(o: Order, isNew: Boolean) { // puts a new/changed order into every list that should have it
        fun merge(list: List<Order>) = // replace it if present, otherwise add it to the top
            if (list.any { it.id == o.id }) list.map { if (it.id == o.id) o else it } else listOf(o) + list // the merge
        if (guest != null && o.guest.id == guest?.id) { // it's my order (guest)
            val before = myOrders.firstOrNull { it.id == o.id }?.orderStatus // its old status
            myOrders = merge(myOrders) // update it
            if (before != null && before != o.orderStatus && o.orderStatus == OrderStatus.RESOLVED) { // it just got delivered
                say("Your order ${o.number} has arrived. Enjoy!", error = false) // happy banner
            } // end of delivered check
        } // end of guest branch
        if (user != null) { // staff or admin
            orders = merge(orders) // update the staff list
            if (user?.role == "admin") { // admin extras
                adminOrders = merge(adminOrders) // orders tab
                stats = stats.copy(latest = merge(stats.latest).take(5)) // latest activity
                if (isNew) refreshStatsQuietly() // update the numbers too
            } // end of admin branch
            if (isNew && user?.role == "staff") { // staff get a friendly ping
                say("New order ${o.number} from Table ${o.guest.table}, Seat ${o.guest.seat}", error = false) // banner
            } // end of staff ping
        } // end of staff branch
    } // end of upsertOrder

    private fun menuChanged(m: MenuItem) { // a menu item changed on the server
        if (menu.any { it.id == m.id } || (guest != null && m.eventId == guest?.event?.id)) { // it's on my menu (guest)
            menu = if (menu.any { it.id == m.id }) menu.map { if (it.id == m.id) m else it } else menu + m // update or add it
            val before = cart // the tray before
            cart = cart.withoutUnavailable(menu) // remove it from the tray if it ran out
            if (before != cart) say("Heads up: ${m.name} just ran out, so we took it off your tray.") // tell them kindly
        } // end of guest branch
        if (adminMenu.any { it.id == m.id }) adminMenu = adminMenu.map { if (it.id == m.id) m else it } // admin list
    } // end of menuChanged

    private fun refreshStatsQuietly() { // reload numbers without spinners or error banners
        viewModelScope.launch { runCatching { stats = api.stats() } } // ignore failures here
    } // end of refreshStatsQuietly

    // ---------- admin ----------
    fun openAdminTab(tab: AdminTab) { adminTab = tab; loadAdmin(tab) } // switch tab and load its data

    fun loadAdmin(tab: AdminTab = adminTab) = work { // loads what a tab needs
        if (events.isEmpty() || tab == AdminTab.Events) events = api.events() // events are needed by several tabs
        if (adminEventId == null) adminEventId = events.firstOrNull()?.id // pick the first event by default
        when (tab) { // tab-specific data
            AdminTab.Home -> { // dashboard
                stats = api.stats() // dashboard numbers
                if (user?.isOwner == true) pendingAccounts = api.pendingAccounts() // and the "waiting to join" nudge
            } // end of Home
            AdminTab.Events -> Unit // already loaded above
            AdminTab.Guests -> guests = api.guests(adminEventId) // guests of the chosen event
            AdminTab.Menu -> adminMenu = api.adminMenu(adminEventId) // menu of the chosen event
            AdminTab.Orders -> adminOrders = api.adminOrders(adminOrderFilter) // orders with the filter
        } // end of when
    } // end of loadAdmin

    fun pickAdminEvent(id: Int) { adminEventId = id; loadAdmin() } // choose an event chip
    fun filterOrders(s: OrderStatus?) { adminOrderFilter = s; loadAdmin(AdminTab.Orders) } // choose a filter

    fun addEvent(name: String, venue: String, date: String, done: () -> Unit) = work { // "Save" on new event
        val e = api.addEvent(name, venue, date) // create it
        events = (events + e).sortedBy { it.date } // add it in date order
        say("${e.name} added. Now add some guests!", error = false) // good news
        done() // close the dialog
    } // end of addEvent

    fun addGuest(name: String, table: String, seat: String, done: () -> Unit) { // "Save" on new guest
        val eventId = adminEventId ?: run { say("Add an event first."); return } // need an event
        val t = table.toIntOrNull(); val s = seat.toIntOrNull() // turn text into numbers
        if (t == null || s == null) { say("Table and seat should be numbers."); return } // not numbers
        work { // talk to the server
            val g = api.addGuest(name, eventId, t, s) // create the guest (server makes the code)
            guests = (guests + g).sortedWith(compareBy({ it.table }, { it.seat })) // add in seat order
            say("${g.firstName}'s invite code is ${g.inviteCode}", error = false) // show the new code
            done() // close the dialog
        } // end of work
    } // end of addGuest

    fun regenerateCode(g: Guest) = work { // "New code"
        val r = api.newCode(g.id) // ask for a fresh code
        guests = guests.map { if (it.id == g.id) it.copy(inviteCode = r.inviteCode) else it } // update the list
        say("New code for ${g.firstName}: ${r.inviteCode}. The old one won't work any more.", error = false) // tell the admin
    } // end of regenerateCode

    fun toggleAvailable(item: MenuItem) = work { // availability switch
        val m = api.setAvailable(item.id, !item.available) // flip it on the server
        adminMenu = adminMenu.map { if (it.id == m.id) m else it } // update the list
    } // end of toggleAvailable

    fun addMenuItem(name: String, description: String, category: String, done: () -> Unit) { // "Save" on new item
        val eventId = adminEventId ?: run { say("Add an event first."); return } // need an event
        work { // talk to the server
            val m = api.addMenuItem(name, description, category, eventId) // create it
            adminMenu = adminMenu + m // add to the list
            say("${m.name} is on the menu.", error = false) // good news
            done() // close the dialog
        } // end of work
    } // end of addMenuItem

    fun openStaff() { // open the Staff screen and load it
        go(Screen.AdminStaff) // show it
        work { // talk to the server
            staffList = api.staffList() // the team
            if (user?.isOwner == true) pendingAccounts = api.pendingAccounts() // and, for the main admin, who's waiting
        } // end of work
    } // end of openStaff

    fun approve(a: User) = work { // "Approve" on a request
        val u = api.approveAccount(a.id) // tell the server
        pendingAccounts = pendingAccounts.filter { it.id != u.id } // take it off the waiting list
        staffList = (staffList.filter { it.id != u.id } + u).sortedWith(compareBy({ !it.isOwner }, { it.role }, { it.name })) // add to the team
        say("${u.firstName} is in! They can sign in now.", error = false) // good news
    } // end of approve

    fun reject(a: User) = work { // "Reject" on a request (after the "are you sure?" box)
        val u = api.rejectAccount(a.id) // tell the server
        pendingAccounts = pendingAccounts.filter { it.id != u.id } // take it off the waiting list
        say("Request from ${u.firstName} turned down.", error = false) // calm confirmation
    } // end of reject

    private fun accountRequested(a: User) { // live: someone just signed up
        if (user?.isOwner != true) return // only the main admin cares (the server only sends it to them anyway)
        pendingAccounts = pendingAccounts.filter { it.id != a.id } + a // add to the end of the waiting list
        say("${a.firstName} wants to join as ${if (a.isAdmin) "an admin" else "staff"}. Check Staff to approve.", error = false) // friendly ping
    } // end of accountRequested

    private fun accountDecided(a: User) { // live: a request was approved/rejected (maybe from another phone)
        pendingAccounts = pendingAccounts.filter { it.id != a.id } // it's no longer waiting
        if (a.status == "approved" && staffList.isNotEmpty() && staffList.none { it.id == a.id }) staffList = staffList + a // show them in the team
    } // end of accountDecided

    fun addStaff(name: String, email: String, password: String, admin: Boolean, done: () -> Unit) = work { // "Save" on new staff
        val u = api.addStaff(name, email, password, if (admin) "admin" else "staff") // the server hashes the password
        staffList = staffList + u // add to the list
        say("${u.name} can now sign in with ${u.email}", error = false) // good news (no password shown)
        done() // close the dialog
    } // end of addStaff

    override fun onCleared() { live.disconnect() } // app closing: close the live connection

    companion object { // checks that don't need the app running (easy to unit test)
        private val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$") // something@something.something

        /** What's wrong with a sign-up form, in plain words, or null if it looks fine. Same password rule as the server. */
        fun signUpProblem(name: String, email: String, password: String, again: String): String? = when { // first problem wins
            name.isBlank() -> "What's your name?" // no name
            !EMAIL.matches(email.trim()) -> "That email doesn't look right." // bad email
            password.length < 10 -> "The password must be at least 10 characters." // too short
            password.length > 200 -> "The password is too long (200 characters max)." // too long
            password.none { it in 'a'..'z' || it in 'A'..'Z' } -> "The password must contain at least one letter." // needs a letter (A-Z, like the server)
            password.none { it in '0'..'9' } -> "The password must contain at least one number." // needs a number (0-9, like the server)
            password != again -> "The two passwords don't match." // typo guard
            else -> null // all good
        } // end of signUpProblem
    } // end of companion
} // end of AppViewModel
