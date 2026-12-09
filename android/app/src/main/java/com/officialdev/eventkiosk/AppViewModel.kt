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
import com.officialdev.eventkiosk.data.SavedSession // v1.3: the sign-in we keep on the phone
import com.officialdev.eventkiosk.data.ServerUrl // cleans up server addresses
import com.officialdev.eventkiosk.data.SessionStore // v1.3: keeps people signed in after the app is closed
import com.officialdev.eventkiosk.data.Stats // dashboard numbers
import com.officialdev.eventkiosk.data.User // staff/admin account
import kotlinx.coroutines.CancellationException // "this job was stopped on purpose"
import kotlinx.coroutines.delay // v1.3.1: wait a little before retrying a session check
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
    data object AdminActivity : Screen // v1.3: admin: who took and who resolved each order
    data class AdminOrder(val orderId: Int) : Screen // v1.3: admin: one order in full, with Delete
} // end of Screen

enum class AdminTab(val label: String) { Home("Home"), Events("Events"), Guests("Guests"), Menu("Menu"), Orders("Orders") } // admin bottom bar tabs

/**
 * Holds all app state and talks to the server.
 * Screens only read this state and call these functions; they never call the server directly.
 */
class AppViewModel @JvmOverloads constructor( // start of the class (@JvmOverloads keeps the one-argument constructor Android needs)
    app: Application, // the running app
    private val session: SessionStore = SessionStore.forApp(app), // v1.3: the saved sign-in (tests can pass their own)
) : AndroidViewModel(app) { // a ViewModel that knows the app

    private val prefs = app.getSharedPreferences("kiosk", Context.MODE_PRIVATE) // small private settings file (only the server address)

    private val savedServer = prefs.getString("server", null) // v1.3.2: what this phone saved before, if anything
    private val startServer = ServerUrl.startupServer(savedServer, BuildConfig.DEFAULT_SERVER_URL) // v1.3.2: saved address, unless it's the old emulator default; then the built-in ngrok address

    init { // v1.3.2: runs before the class's other init, so it's ready before anything talks to the server
        if (ServerUrl.isOldEmulatorDefault(savedServer) && savedServer != startServer) { // the phone had saved the old emulator default
            prefs.edit().putString("server", startServer).apply() // remember the built-in ngrok address instead
        } // end of old-default check
    } // end of init (server address)

    var serverUrl by mutableStateOf(startServer) // the address we start with (see startServer above)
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
    var activity by mutableStateOf<List<Order>>(emptyList()); private set // v1.3: the Activity list (newest change first)

    private var sessionCheckPending = false // v1.3.1: true while the last check had no clear answer
    private var sessionRetries = 0 // v1.3.1: how many quiet retries we've done in a row (declared before init so they're ready when restoreSession runs)

    init { // runs once when the ViewModel is made
        live.onConnectionChanged = { ok -> viewModelScope.launch { liveConnected = ok } } // update the "live" dot (on the main thread)
        live.onOrderNew = { o -> viewModelScope.launch { upsertOrder(o, isNew = true) } } // a new order arrived
        live.onOrderUpdated = { o -> viewModelScope.launch { upsertOrder(o, isNew = false) } } // an order changed
        live.onMenuChanged = { m -> viewModelScope.launch { menuChanged(m) } } // the menu changed
        live.onAccountNew = { a -> viewModelScope.launch { accountRequested(a) } } // someone signed up (main admin only)
        live.onAccountUpdated = { a -> viewModelScope.launch { accountDecided(a) } } // a request was handled (maybe on another phone)
        live.onOrdersRemoved = { ids -> viewModelScope.launch { ordersRemoved(ids) } } // v1.3: an admin deleted orders
        live.onSessionEnded = { why -> viewModelScope.launch { sessionEnded(why) } } // v1.3: suspended / deleted / removed / new code
        live.onSessionChanged = { viewModelScope.launch { checkSession() } } // v1.3: my role changed: ask the server who I am now
        restoreSession() // v1.3: if someone was signed in before the app closed, put them straight back
    } // end of init

    // ---------- v1.3: staying signed in ----------
    /** Puts the saved sign-in back on screen at once (even with no network), then checks it with the server. */
    private fun restoreSession() { // runs once, when the app (re)starts
        val saved = session.load() ?: return // nobody was signed in: show the first screen as usual
        api.token = saved.token // use the saved token
        when { // who was it?
            saved.guest != null -> { guest = saved.guest; resetTo(Screen.YourSeat) } // a guest: back to their seat
            saved.user != null -> { // staff or admin
                user = saved.user // their details
                if (saved.user.isAdmin) { resetTo(Screen.Admin); adminTab = AdminTab.Home } else resetTo(Screen.LiveOrders) // their home screen
            } // end of staff branch
            else -> { session.clear(); api.token = null; return } // a broken save: forget it
        } // end of when
        checkSession(firstLoad = true) // now make sure the server still agrees, and load fresh data
    } // end of restoreSession

    /** Asks the server "am I still signed in?". Yes -> fresh token + data. No -> sign out. No network -> stay as we are. */
    fun checkSession(firstLoad: Boolean = false) { // also called when an admin changes my role
        if (api.token == null) return // not signed in
        viewModelScope.launch { // in the background
            try { // the server or network may say no
                val r = api.session() // who am I now?
                api.token = r.token // the renewed token (another 30 days)
                val wasAdmin = user?.isAdmin == true // remember the old role
                when { // which kind of sign-in
                    r.guest != null -> { // a guest
                        guest = r.guest // fresh seat details
                        session.save(SavedSession(r.token, guest = r.guest)) // save the renewed sign-in
                        live.connect(serverUrl, r.token) // live updates with the new token
                        menu = api.guestMenu() // fresh menu
                        myOrders = api.myOrders() // and orders (resolved ones too)
                    } // end of guest
                    r.user != null -> { // staff or admin
                        user = r.user // fresh details (maybe a new role)
                        session.save(SavedSession(r.token, user = r.user)) // save the renewed sign-in
                        live.connect(serverUrl, r.token) // live updates with the new token (joins the right rooms)
                        if (r.user.isAdmin) { // an admin
                            if (!wasAdmin) { resetTo(Screen.Admin); adminTab = AdminTab.Home } // newly an admin: open the admin screens (a restore already did)
                            loadAdmin(AdminTab.Home) // dashboard numbers
                        } else { // staff
                            if (wasAdmin) { // an admin was just made regular staff
                                resetTo(Screen.LiveOrders) // switch to the staff screens
                                say("You're now signed in as staff. The main admin changed your role.", error = false) // explain kindly
                            } // end of downgrade
                            orders = api.staffOrders() // the order list
                        } // end of staff
                    } // end of staff/admin
                } // end of when
                sessionCheckPending = false // v1.3.1: checked; no retry needed
                sessionRetries = 0 // start counting afresh next time
            } catch (e: ApiException) { // the server (or network) said no
                if (e.sessionEnded) { // v1.3.1: our own server clearly said this sign-in is over (401 / "ended": true)
                    Log.i("EventKiosk", "Server ended the session (${e.code})") // note why (no token)
                    sessionEnded(e.message ?: "Your session ended. Please sign in again.") // sign out and say why
                } else { // ngrok page, proxy, server restarting, no Wi-Fi, an older server without /api/auth/session...
                    Log.w("EventKiosk", "Session check didn't get a clear answer (${e.code}); keeping the saved sign-in") // keep it
                    retrySessionCheckLater() // try again in a little while
                } // end of if
            } catch (e: CancellationException) { throw e } // stopped on purpose
            catch (e: Exception) { // e.g. an HTML page where JSON was expected
                Log.w("EventKiosk", "Session check got an odd answer; keeping the saved sign-in: ${e.javaClass.simpleName}") // keep it
                retrySessionCheckLater() // try again in a little while
            } // end of catch
        } // end of launch
    } // end of checkSession

    private fun retrySessionCheckLater() { // v1.3.1: quiet retries: after 5 s, 15 s, 45 s, then on the next app resume
        sessionCheckPending = true // remember to check again
        if (sessionRetries >= 3) return // stop the timer; onAppResumed() will try again
        val wait = 5_000L * Math.pow(3.0, sessionRetries.toDouble()).toLong() // 5 s, 15 s, 45 s
        sessionRetries++ // count this one
        viewModelScope.launch { delay(wait); if (sessionCheckPending && api.token != null) checkSession() } // try again if still needed
    } // end of retrySessionCheckLater

    /** v1.3.1: the app came back to the front. Retry a session check that didn't get an answer, and refresh the dashboard numbers. */
    fun onAppResumed() { // called from MainActivity.onResume
        if (api.token == null) return // nobody signed in
        if (sessionCheckPending) { sessionRetries = 0; checkSession() } // try the check again now
        else if (user?.isAdmin == true && screen == Screen.Admin) refreshStatsQuietly() // complaint banner and counts may have changed while away
    } // end of onAppResumed

    private fun sessionEnded(reason: String) { // v1.3: the server ended this sign-in (suspended, deleted, removed, new code)
        if (guest == null && user == null) return // already signed out
        signOut() // forget everything on this phone
        say(reason.ifBlank { "Your session ended. Please sign in again." }) // tell them why
    } // end of sessionEnded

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
                if (e.sessionEnded && (guest != null || user != null)) { signOut(); say(e.message ?: "Your session ended. Please sign in again.") } // v1.3.1: only when OUR server says so, not ngrok/proxy noise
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
            session.clear() // v1.3: and the saved sign-in (the new guest's is saved after their code is checked)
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
            api.token = r.token // use the token for every request
            session.save(SavedSession(r.token, guest = r.guest)) // v1.3: remember the sign-in (locked with a Keystore key) so closing the app doesn't sign them out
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
            api.token = r.token // use the token for every request
            session.save(SavedSession(r.token, user = r.user)) // v1.3: remember the sign-in (never the password) until they tap Sign out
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
        session.clear() // v1.3: forget the saved sign-in too, so the next app start shows the first screen
        guest = null; user = null // nobody signed in
        cart = Cart(); menu = emptyList(); myOrders = emptyList(); orders = emptyList() // clear guest + staff data
        stats = Stats(); guests = emptyList(); adminOrders = emptyList(); staffList = emptyList(); pendingAccounts = emptyList() // clear admin data
        activity = emptyList(); adminMenu = emptyList(); events = emptyList(); adminEventId = null // v1.3: clear the rest of the admin data too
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

    fun complain(orderId: Int, message: String, done: () -> Unit) { // v1.3: "Not right? Tell us" on a resolved order
        if (message.isBlank()) { say("Tell us what went wrong, in a few words."); return } // nothing typed
        work { // talk to the server
            val o = api.complain(orderId, message.trim()) // send it; the staff member who resolved it sees it straight away
            myOrders = myOrders.map { if (it.id == o.id) o else it } // show it as "complaint sent"
            val who = o.resolvedBy?.name?.split(" ")?.firstOrNull()?.takeIf { it.isNotBlank() } // the resolver's first name, if known
            say(if (who != null) "Thanks for telling us. $who has been asked to put it right." else "Thanks for telling us. The team has been asked to put it right.", error = false) // reassure them
            done() // close the box
        } // end of work
    } // end of complain

    // ---------- staff ----------
    fun refreshOrders() = work { orders = api.staffOrders() } // reload the staff list

    fun rectify(id: Int) = work { // v1.3: "I've sorted it" on a complaint
        val o = api.rectify(id) // tell the server (it checks I'm the resolver, or an admin)
        upsertOrder(o, false) // update every list (v1.3.1: this also takes the complaint off the dashboard banner)
        activity = activity.map { if (it.id == o.id) o else it } // and Activity
        say("Thanks! ${o.guest.name.split(" ").first()} can see it's been sorted.", error = false) // good news
    } // end of rectify

    /** v1.3: open complaints this person should act on: their own, or any if they're an admin or the resolver is unknown. */
    val myComplaints: List<Order> get() = orders.filter { o -> // from the staff order list
        o.hasOpenComplaint && (user?.isAdmin == true || o.resolvedBy?.id == null || o.resolvedBy.id == user?.id) // mine to sort
    } // end of myComplaints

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
            val wasOpen = myOrders.firstOrNull { it.id == o.id }?.hasOpenComplaint == true // v1.3: was a complaint waiting?
            myOrders = merge(myOrders) // update it
            if (before != null && before != o.orderStatus && o.orderStatus == OrderStatus.RESOLVED) { // it just got delivered
                say("Your order ${o.number} has arrived. Enjoy!", error = false) // happy banner
            } // end of delivered check
            if (wasOpen && o.complaint?.status == "fixed") { // v1.3: staff just sorted their complaint
                say("${o.complaint.fixedBy?.name?.split(" ")?.first() ?: "The team"} has sorted your complaint on ${o.number}.", error = false) // let them know
            } // end of fixed check
        } // end of guest branch
        if (user != null) { // staff or admin
            val known = orders.firstOrNull { it.id == o.id } ?: adminOrders.firstOrNull { it.id == o.id } // v1.3.1: the copy we had before, from any list
                ?: stats.latest.firstOrNull { it.id == o.id } ?: activity.firstOrNull { it.id == o.id } // (the dashboard or Activity may be the only place it is)
            val wasOpen = known?.hasOpenComplaint // v1.3.1: was a complaint waiting before? (null = we didn't have this order)
            val hadComplaint = orders.firstOrNull { it.id == o.id }?.hasOpenComplaint == true // v1.3: did we already know about a complaint?
            orders = merge(orders) // update the staff list
            if (!hadComplaint && o.hasOpenComplaint && myComplaints.any { it.id == o.id }) { // v1.3: a new complaint for ME to sort
                say("${o.guest.name.split(" ").first()} at Table ${o.guest.table} says ${o.number} wasn't right: \"${o.complaint?.message}\"") // red banner so it's noticed
            } // end of complaint ping
            if (wasOpen == true && !o.hasOpenComplaint && message?.contains(o.number) == true && message?.contains("wasn't right") == true) message = null // v1.3.1: that complaint is sorted, so hide its old red banner
            if (activity.any { it.id == o.id }) activity = listOf(o) + activity.filter { it.id != o.id } // v1.3: Activity: most recent change on top
            if (user?.role == "admin") { // admin extras
                adminOrders = merge(adminOrders) // orders tab
                val delta = when { // v1.3.1: how the open-complaint count changes because of this update
                    wasOpen == false && o.hasOpenComplaint -> 1 // a complaint was just made
                    wasOpen == true && !o.hasOpenComplaint -> -1 // a complaint was just sorted
                    else -> 0 // no change we can be sure of
                } // end of when
                stats = stats.copy( // update the dashboard at once, no refresh button needed
                    latest = merge(stats.latest).take(5), // latest activity
                    openComplaints = (stats.openComplaints + delta).coerceAtLeast(0), // v1.3.1: the pink banner follows straight away
                ) // end of copy
                val complaintChanged = delta != 0 || (wasOpen == null && o.complaint != null) // v1.3.1: changed, or an order we didn't have with a complaint
                if (isNew || complaintChanged) refreshStatsQuietly() // then confirm the exact numbers from the server, quietly
            } // end of admin branch
            if (isNew && user?.role == "staff") { // staff get a friendly ping
                say("New order ${o.number} from Table ${o.guest.table}, Seat ${o.guest.seat}", error = false) // banner
            } // end of staff ping
        } // end of staff branch
    } // end of upsertOrder

    private fun ordersRemoved(ids: List<Int>) { // v1.3: an admin deleted orders: drop them from every list
        val gone = ids.toSet() // quick lookup
        myOrders = myOrders.filter { it.id !in gone } // guest
        orders = orders.filter { it.id !in gone } // staff
        adminOrders = adminOrders.filter { it.id !in gone } // admin Orders tab
        activity = activity.filter { it.id !in gone } // admin Activity
        stats = stats.copy(latest = stats.latest.filter { it.id !in gone }) // dashboard
        val top = screen // the screen showing now
        val openId = when (top) { is Screen.OrderStatusScreen -> top.orderId; is Screen.OrderDetail -> top.orderId; is Screen.AdminOrder -> top.orderId; else -> null } // an order screen?
        if (openId != null && openId in gone) { back(); say("That order was removed by an admin.") } // close it kindly
        if (user?.isAdmin == true) refreshStatsQuietly() // numbers change too
    } // end of ordersRemoved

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

    fun addEvent(name: String, venue: String, date: String, done: () -> Unit) { // "Save" on new event
        if (date.isBlank()) { say("Pick the event's date from the calendar."); return } // v1.3: the date comes from the calendar
        work { // talk to the server
            val e = api.addEvent(name, venue, date) // create it (v1.3: the server copies the default menu onto it)
            events = (events + e).sortedBy { it.date } // add it in date order
            adminEventId = e.id // v1.3: so the Guests and Menu tabs open on the new event
            say( // good news
                if (e.menuCount > 0) "${e.name} added with the default menu (${e.menuCount} items). Switch off anything you don't have in Menu." // v1.3
                else "${e.name} added. Now add some guests!", // the default menu was empty
                error = false, // green
            ) // end of say
            done() // close the dialog
        } // end of work
    } // end of addEvent

    fun deleteEvent(e: Event) = work { // v1.3: remove an event and everything on it (after "are you sure?")
        api.deleteEvent(e.id) // the server deletes its order lines, orders, guests and menu in one go
        events = events.filter { it.id != e.id } // off the list
        if (adminEventId == e.id) { adminEventId = events.firstOrNull()?.id; guests = emptyList(); adminMenu = emptyList() } // pick another event
        say("${e.name} and everything on it has been deleted.", error = false) // confirm
    } // end of deleteEvent

    fun fillDefaultMenu() { // v1.3: "Add the default menu" on an event whose menu is empty
        val eventId = adminEventId ?: run { say("Add an event first."); return } // need an event
        work { // talk to the server
            val r = api.fillDefaultMenu(eventId) // copy what's missing
            adminMenu = api.adminMenu(eventId) // reload the menu
            say(if (r.added > 0) "Added ${r.added} items. Switch off anything you don't have." else "This menu already has everything from the default menu.", error = false) // result
        } // end of work
    } // end of fillDefaultMenu

    fun deleteGuest(g: Guest) = work { // v1.3: remove a guest and their orders (after "are you sure?")
        api.deleteGuest(g.id) // the server deletes their orders too and signs their phone out
        guests = guests.filter { it.id != g.id } // off the list
        events = events.map { if (it.id == g.eventId) it.copy(guestCount = (it.guestCount - 1).coerceAtLeast(0)) else it } // fix the count
        say("${g.name} has been removed. Their code won't work any more.", error = false) // confirm
    } // end of deleteGuest

    fun deleteOrder(o: Order) = work { // v1.3: remove one order (after "are you sure?")
        api.deleteOrder(o.id) // gone from the database
        ordersRemoved(listOf(o.id)) // and from every list on this phone (closes its screen too)
        say("Order ${o.number} deleted.", error = false) // confirm
    } // end of deleteOrder

    fun openActivity() { go(Screen.AdminActivity); loadActivity() } // v1.3: open Activity and load it
    fun loadActivity() = work { activity = api.activity() } // v1.3: most recently changed orders first
    fun openAdminOrder(id: Int) { go(Screen.AdminOrder(id)) } // v1.3: one order in full
    fun adminOrderById(id: Int): Order? = // v1.3: find an order in any admin list
        activity.firstOrNull { it.id == id } ?: adminOrders.firstOrNull { it.id == id } ?: stats.latest.firstOrNull { it.id == id } ?: orderById(id) // first match

    // v1.3: staff controls. The server checks every rule again; the app only hides buttons that would be refused.
    fun suspendStaff(u: User) = work { replaceStaff(api.suspendStaff(u.id)); say("${u.firstName} is suspended and has been signed out.", error = false) } // pause
    fun unsuspendStaff(u: User) = work { replaceStaff(api.unsuspendStaff(u.id)); say("${u.firstName} can sign in again.", error = false) } // bring back
    fun downgradeStaff(u: User) = work { replaceStaff(api.downgradeStaff(u.id)); say("${u.firstName} is now regular staff.", error = false) } // admin -> staff
    fun deleteStaff(u: User) = work { // remove for good
        api.deleteStaff(u.id) // gone from the database (their name stays on orders they resolved)
        staffList = staffList.filter { it.id != u.id } // off the list
        say("${u.name}'s account has been deleted.", error = false) // confirm
    } // end of deleteStaff
    private fun replaceStaff(u: User) { staffList = staffList.map { if (it.id == u.id) u else it } } // put the updated person back in the list

    /** v1.3: what the signed-in admin may do to this person (mirrors the server's rules, so we don't show buttons that would fail). */
    fun canManage(u: User): Boolean { // true = show the buttons
        val me = user ?: return false // not signed in
        if (!me.isAdmin || u.isOwner || u.id == me.id) return false // only admins; never the main admin; never yourself
        return !u.isAdmin || me.isOwner // admins can manage staff; only the main admin can manage other admins
    } // end of canManage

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

    fun addMenuItem(name: String, description: String, category: String, addToDefaults: Boolean, done: () -> Unit) { // "Save" on new item (v1.3: section + default-menu switch)
        val eventId = adminEventId ?: run { say("Add an event first."); return } // need an event
        work { // talk to the server
            val m = api.addMenuItem(name, description, category, eventId, addToDefaults) // create it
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
