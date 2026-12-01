package com.officialdev.eventkiosk.ui.admin // the admin's screens

import androidx.compose.foundation.background // paint a background
import androidx.compose.foundation.clickable // tappable
import androidx.compose.foundation.horizontalScroll // sideways scrolling
import androidx.compose.foundation.layout.Arrangement // spacing
import androidx.compose.foundation.layout.Box // stack things
import androidx.compose.foundation.layout.Column // things under each other
import androidx.compose.foundation.layout.PaddingValues // inner spacing values
import androidx.compose.foundation.layout.Row // things side by side
import androidx.compose.foundation.layout.Spacer // empty space
import androidx.compose.foundation.layout.fillMaxSize // full screen
import androidx.compose.foundation.layout.fillMaxWidth // full width
import androidx.compose.foundation.layout.height // fixed height
import androidx.compose.foundation.layout.navigationBarsPadding // keep clear of the phone's nav bar
import androidx.compose.foundation.layout.padding // inner spacing
import androidx.compose.foundation.layout.size // fixed size
import androidx.compose.foundation.layout.width // fixed width
import androidx.compose.foundation.lazy.LazyColumn // scrolling list
import androidx.compose.foundation.lazy.items // list items
import androidx.compose.foundation.rememberScrollState // remembers scroll position
import androidx.compose.foundation.shape.CircleShape // circle
import androidx.compose.foundation.shape.RoundedCornerShape // rounded corners
import androidx.compose.material.icons.Icons // built-in icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp // sign-out icon
import androidx.compose.material.icons.automirrored.filled.List // list icon (Menu tab)
import androidx.compose.material.icons.filled.Add // plus icon
import androidx.compose.material.icons.filled.DateRange // calendar icon (Events tab)
import androidx.compose.material.icons.filled.Face // person face icon (Staff)
import androidx.compose.material.icons.filled.Home // house icon (Home tab)
import androidx.compose.material.icons.filled.Person // person icon (Guests tab)
import androidx.compose.material.icons.filled.Refresh // refresh icon
import androidx.compose.material.icons.filled.ShoppingCart // cart icon (Orders tab)
import androidx.compose.material3.AlertDialog // pop-up box
import androidx.compose.material3.Icon // draws an icon
import androidx.compose.material3.MaterialTheme // text styles
import androidx.compose.material3.Switch // on/off switch
import androidx.compose.material3.SwitchDefaults // switch colours
import androidx.compose.material3.Text // draws text
import androidx.compose.material3.TextButton // plain text button
import androidx.compose.runtime.Composable // marks functions that draw UI
import androidx.compose.runtime.getValue // read state with "by"
import androidx.compose.runtime.mutableStateOf // a value the screen watches
import androidx.compose.runtime.remember // keep a value between redraws
import androidx.compose.runtime.setValue // write state with "by"
import androidx.compose.ui.Alignment // centre/start/end
import androidx.compose.ui.platform.LocalContext // the screen, needed to open the share sheet
import androidx.compose.ui.Modifier // size, padding...
import androidx.compose.ui.draw.clip // cut to a shape
import androidx.compose.ui.semantics.contentDescription // a label for tests and screen readers
import androidx.compose.ui.semantics.semantics // attach that label
import androidx.compose.ui.graphics.Color // a colour
import androidx.compose.ui.graphics.vector.ImageVector // an icon picture
import androidx.compose.ui.platform.testTag // a name tests can find
import androidx.compose.ui.semantics.Role // tells screen readers what something is
import androidx.compose.ui.text.font.FontWeight // bold etc.
import androidx.compose.ui.text.input.KeyboardType // number/email keyboards
import androidx.compose.ui.unit.dp // screen size unit
import com.officialdev.eventkiosk.AdminTab // the 5 tabs
import com.officialdev.eventkiosk.AppViewModel // the app's brain
import com.officialdev.eventkiosk.data.Order // an order
import com.officialdev.eventkiosk.data.OrderStatus // the three steps
import com.officialdev.eventkiosk.data.User // a staff/admin account (or a sign-up request)
import com.officialdev.eventkiosk.ui.components.AlcoholBadge // the small 18+ chip
import com.officialdev.eventkiosk.ui.components.EmptyState // friendly empty message
import com.officialdev.eventkiosk.ui.components.MenuSectionHeader // Food / Drinks headings
import com.officialdev.eventkiosk.ui.components.HeaderIcon // round header button
import com.officialdev.eventkiosk.ui.components.Initials // initials circle
import com.officialdev.eventkiosk.ui.components.KioskCard // rounded card
import com.officialdev.eventkiosk.ui.components.KioskField // text box
import com.officialdev.eventkiosk.ui.components.PillButton // pill button
import com.officialdev.eventkiosk.ui.components.PrimaryButton // big orange button
import com.officialdev.eventkiosk.ui.components.ScreenHeader // header row
import com.officialdev.eventkiosk.ui.components.StatusPill // status chip
import com.officialdev.eventkiosk.ui.theme.Kiosk // our colours

/** Admin home with the bottom bar: Home / Events / Guests / Menu / Orders. */
@Composable // draws UI
fun AdminScreen(vm: AppViewModel) { // the admin area
    Column(Modifier.fillMaxSize()) { // page
        Box(Modifier.weight(1f)) { // the chosen tab fills the space above the bar
            when (vm.adminTab) { // which tab
                AdminTab.Home -> DashboardTab(vm) // dashboard
                AdminTab.Events -> EventsTab(vm) // events
                AdminTab.Guests -> GuestsTab(vm) // guests & codes
                AdminTab.Menu -> MenuTab(vm) // menu
                AdminTab.Orders -> OrdersTab(vm) // orders
            } // end of when
        } // end of Box
        BottomBar(vm.adminTab) { vm.openAdminTab(it) } // the bottom bar
    } // end of Column
} // end of AdminScreen

private fun AdminTab.icon(): ImageVector = when (this) { // the icon for each tab
    AdminTab.Home -> Icons.Filled.Home // house
    AdminTab.Events -> Icons.Filled.DateRange // calendar
    AdminTab.Guests -> Icons.Filled.Person // person
    AdminTab.Menu -> Icons.AutoMirrored.Filled.List // list
    AdminTab.Orders -> Icons.Filled.ShoppingCart // cart
} // end of icon

@Composable // draws UI
private fun BottomBar(selected: AdminTab, onSelect: (AdminTab) -> Unit) { // our own bottom bar (not the stock one)
    Row( // five tabs side by side
        Modifier.fillMaxWidth().background(Kiosk.Card).navigationBarsPadding().padding(vertical = 6.dp), // white bar
        horizontalArrangement = Arrangement.SpaceEvenly, // equal spacing
    ) { // inside
        AdminTab.entries.forEach { tab -> // each tab
            val active = tab == selected // is it chosen?
            Column( // icon + label
                Modifier // layout
                    .weight(1f) // equal width
                    .clip(RoundedCornerShape(12.dp)) // rounded tap area
                    .clickable(role = Role.Tab) { onSelect(tab) } // tap to open
                    .padding(vertical = 6.dp), // height
                horizontalAlignment = Alignment.CenterHorizontally, // centred
            ) { // inside
                Box( // soft pill behind the chosen icon
                    Modifier.clip(RoundedCornerShape(50)).background(if (active) Kiosk.OrangeSoft else Color.Transparent) // pill
                        .padding(horizontal = 14.dp, vertical = 4.dp), // its size
                ) { // inside
                    Icon(tab.icon(), null, tint = if (active) Kiosk.Orange else Kiosk.Muted, modifier = Modifier.size(20.dp)) // icon
                } // end of Box
                Text(tab.label, style = MaterialTheme.typography.labelSmall, color = if (active) Kiosk.Orange else Kiosk.Muted) // label
            } // end of Column
        } // end of forEach
    } // end of Row
} // end of BottomBar

/** Little row to switch which event you're looking at (Guests and Menu tabs). */
@Composable // draws UI
private fun EventPicker(vm: AppViewModel) { // event chips
    if (vm.events.size < 2) return // only one event: no need to choose
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp)) { // scroll sideways
        vm.events.forEach { e -> // each event
            PillButton(e.name, { vm.pickAdminEvent(e.id) }, filled = e.id == vm.adminEventId) // filled = chosen
            Spacer(Modifier.width(8.dp)) // gap
        } // end of forEach
    } // end of Row
} // end of EventPicker

// ---------------------------------------------------------------- Dashboard
@Composable // draws UI
private fun DashboardTab(vm: AppViewModel) { // numbers + latest activity
    val s = vm.stats // the numbers
    LazyColumn(Modifier.fillMaxSize()) { // scrolling page
        item { // header
            ScreenHeader("Dashboard", "Hello ${vm.user?.name?.substringBefore(" (") ?: ""} — here's tonight so far") { // greeting
                HeaderIcon(Icons.Filled.Face, "Staff") { vm.openStaff() } // open Staff
                Spacer(Modifier.width(8.dp)) // gap
                HeaderIcon(Icons.AutoMirrored.Filled.ExitToApp, "Sign out") { vm.signOut() } // sign out
            } // end of header
        } // end of item
        if (vm.user?.isOwner == true && vm.pendingAccounts.isNotEmpty()) { // the main admin has people waiting
            item { // a warm nudge card
                val n = vm.pendingAccounts.size // how many
                Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp)) { // spacing
                    KioskCard(background = Kiosk.AmberSoft, onClick = { vm.openStaff() }, modifier = Modifier.testTag("pendingNudge")) { // tap to review
                        Text( // headline
                            if (n == 1) "${vm.pendingAccounts.first().firstName} is waiting to join" else "$n people are waiting to join", // one or many
                            style = MaterialTheme.typography.titleMedium, // title size
                        ) // end of Text
                        Text("Tap to approve or turn down →", style = MaterialTheme.typography.bodyMedium, color = Kiosk.Orange) // link
                    } // end of KioskCard
                } // end of Box
            } // end of item
        } // end of nudge
        item { // the four stat cards
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { // two rows
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { // first row
                    StatCard("Guests", s.guests, Modifier.weight(1f)) // guests
                    StatCard("Orders today", s.ordersToday, Modifier.weight(1f)) // orders today
                } // end of Row
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { // second row
                    StatCard("Pending", s.pending, Modifier.weight(1f), Kiosk.Amber) // pending (amber)
                    StatCard("Resolved", s.resolved, Modifier.weight(1f), Kiosk.Green) // resolved (green)
                } // end of Row
            } // end of Column
        } // end of item
        item { // section title
            Text("Latest activity", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp, 20.dp, 16.dp, 8.dp)) // title
        } // end of item
        if (s.latest.isEmpty()) { // no orders yet
            item { EmptyState("🌙", "All calm", "No orders yet. They'll show up here the moment guests start ordering.") } // friendly
        } // end of if
        items(s.latest, key = { it.id }) { o -> // each recent order
            Box(Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) { OrderRow(o) } // its row
        } // end of items
    } // end of LazyColumn
} // end of DashboardTab

@Composable // draws UI
private fun StatCard(label: String, value: Int, modifier: Modifier, color: Color = Kiosk.Orange) { // one number card
    KioskCard(modifier) { // white card
        Text(value.toString(), style = MaterialTheme.typography.headlineLarge, color = color) // the big number
        Text(label, style = MaterialTheme.typography.bodySmall, color = Kiosk.Muted) // what it means
    } // end of KioskCard
} // end of StatCard

@Composable // draws UI
private fun OrderRow(o: Order) { // one order line (dashboard and Orders tab)
    KioskCard(padding = PaddingValues(14.dp)) { // card
        Row(verticalAlignment = Alignment.CenterVertically) { // side by side
            Column(Modifier.weight(1f)) { // text
                Text("${o.number} · Table ${o.guest.table}, Seat ${o.guest.seat}", style = MaterialTheme.typography.titleMedium) // where
                Text( // who + what
                    "${o.guest.name} · ${o.items.joinToString { "${it.qty}× ${it.name}" }}", // text
                    style = MaterialTheme.typography.bodySmall, color = Kiosk.Muted, maxLines = 2, // small grey
                ) // end of Text
            } // end of Column
            Spacer(Modifier.width(8.dp)) // gap
            Column(horizontalAlignment = Alignment.End) { // right side
                StatusPill(o.orderStatus) // status
                Text(o.timeLabel, style = MaterialTheme.typography.labelSmall, color = Kiosk.Muted) // time
            } // end of Column
        } // end of Row
    } // end of KioskCard
} // end of OrderRow

// ---------------------------------------------------------------- Events
@Composable // draws UI
private fun EventsTab(vm: AppViewModel) { // list + add
    var adding by remember { mutableStateOf(false) } // is the "new event" dialog open?
    Column(Modifier.fillMaxSize()) { // page
        ScreenHeader("Events", "${vm.events.size} on the calendar") { // header
            HeaderIcon(Icons.Filled.Add, "Add event") { adding = true } // open dialog
        } // end of header
        if (vm.events.isEmpty()) EmptyState("📅", "No events yet", "Tap + to add your first one.") // empty
        LazyColumn(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { // list
            items(vm.events, key = { it.id }) { e -> // each event
                KioskCard { // card
                    Row(verticalAlignment = Alignment.CenterVertically) { // side by side
                        Column(Modifier.weight(1f)) { // text
                            Text(e.name, style = MaterialTheme.typography.titleMedium) // name
                            Text( // date · venue
                                listOf(e.date, e.venue).filter { it.isNotBlank() }.joinToString(" · "), // text
                                style = MaterialTheme.typography.bodySmall, color = Kiosk.Muted, // small grey
                            ) // end of Text
                        } // end of Column
                        Text("${e.guestCount} guests", style = MaterialTheme.typography.labelMedium, color = Kiosk.Orange) // count
                    } // end of Row
                } // end of KioskCard
            } // end of items
        } // end of LazyColumn
    } // end of page
    if (adding) { // the dialog
        var name by remember { mutableStateOf("") } // typed name
        var venue by remember { mutableStateOf("") } // typed venue
        var date by remember { mutableStateOf("") } // typed date
        FormDialog("New event", onClose = { adding = false }, onSave = { vm.addEvent(name, venue, date) { adding = false } }) { // save closes it
            KioskField(name, { name = it }, "Event name", placeholder = "Adebayo Wedding") // name box
            KioskField(venue, { venue = it }, "Venue", placeholder = "Eko Hotel, Lagos") // venue box
            KioskField(date, { date = it }, "Date", placeholder = "2026-12-24") // date box
        } // end of FormDialog
    } // end of if
} // end of EventsTab

// ---------------------------------------------------------------- Guests & Codes
@Composable // draws UI
private fun GuestsTab(vm: AppViewModel) { // guest list with codes
    var adding by remember { mutableStateOf(false) } // is the "new guest" dialog open?
    Column(Modifier.fillMaxSize()) { // page
        ScreenHeader("Guests & codes", "Share each code with its guest") { // header
            HeaderIcon(Icons.Filled.Refresh, "Refresh") { vm.loadAdmin() } // refresh
        } // end of header
        EventPicker(vm) // choose event
        LazyColumn( // list
            Modifier.weight(1f).padding(horizontal = 16.dp), // fills the middle
            verticalArrangement = Arrangement.spacedBy(10.dp), // gaps
        ) { // inside
            if (vm.guests.isEmpty()) item { EmptyState("🪑", "No guests yet", "Add a guest and we'll make their invite code.") } // empty
            items(vm.guests, key = { it.id }) { g -> // each guest
                val context = LocalContext.current // this screen, so we can open the share sheet
                KioskCard(padding = PaddingValues(14.dp)) { // card
                    Row(verticalAlignment = Alignment.CenterVertically) { // side by side
                        Initials(g.name) // initials circle
                        Spacer(Modifier.width(12.dp)) // gap
                        Column(Modifier.weight(1f)) { // text
                            Text(g.name, style = MaterialTheme.typography.titleMedium) // name
                            Text("Table ${g.table} · Seat ${g.seat}", style = MaterialTheme.typography.bodySmall, color = Kiosk.Muted) // seat
                        } // end of Column
                        Column(horizontalAlignment = Alignment.End) { // code side
                            Text( // the code chip
                                g.inviteCode, // e.g. RVPB-XQMT
                                Modifier.clip(RoundedCornerShape(8.dp)).background(Kiosk.OrangeSoft).padding(horizontal = 8.dp, vertical = 3.dp), // chip look
                                style = MaterialTheme.typography.labelMedium, color = Kiosk.Orange, fontWeight = FontWeight.Bold, // bold orange
                            ) // end of Text
                            Text( // "New code" link
                                "New code", style = MaterialTheme.typography.labelSmall, color = Kiosk.Muted, // small grey
                                modifier = Modifier.clickable { vm.regenerateCode(g) }.padding(top = 4.dp), // tap for a fresh code
                            ) // end of Text
                        } // end of Column
                    } // end of Row
                    Text( // "Share invite" sits under the row, so the card stays tidy
                        "Share invite", // the label
                        style = MaterialTheme.typography.labelMedium, color = Kiosk.Orange, fontWeight = FontWeight.SemiBold, // orange, like a button
                        modifier = Modifier // start of modifier
                            .padding(top = 10.dp) // a little air under the row
                            .clickable { vm.shareInvite(context, g) } // open the share sheet with the card, the words and the link
                            .semantics { contentDescription = "Share invite for ${g.name}" }, // a clear name for tests and screen readers
                    ) // end of Text
                } // end of KioskCard
            } // end of items
        } // end of LazyColumn
        Box(Modifier.padding(16.dp)) { PrimaryButton("Add guest & generate code", onClick = { adding = true }) } // open dialog
    } // end of page
    if (adding) { // the dialog
        var name by remember { mutableStateOf("") } // typed name
        var table by remember { mutableStateOf("") } // typed table
        var seat by remember { mutableStateOf("") } // typed seat
        val eventName = vm.events.firstOrNull { it.id == vm.adminEventId }?.name ?: "" // chosen event's name
        FormDialog("New guest for $eventName", onClose = { adding = false }, onSave = { vm.addGuest(name, table, seat) { adding = false } }) { // save closes it
            KioskField(name, { name = it }, "Full name", placeholder = "Ngozi Eze") // name box
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { // table + seat side by side
                KioskField(table, { table = it.filter(Char::isDigit) }, "Table", Modifier.weight(1f), keyboard = KeyboardType.Number) // digits only
                KioskField(seat, { seat = it.filter(Char::isDigit) }, "Seat", Modifier.weight(1f), keyboard = KeyboardType.Number) // digits only
            } // end of Row
        } // end of FormDialog
    } // end of if
} // end of GuestsTab

// ---------------------------------------------------------------- Menu
@Composable // draws UI
private fun MenuTab(vm: AppViewModel) { // menu with on/off switches
    var adding by remember { mutableStateOf(false) } // is the "new item" dialog open?
    Column(Modifier.fillMaxSize()) { // page
        ScreenHeader("Menu", "Switch off anything that runs out") { // header
            HeaderIcon(Icons.Filled.Refresh, "Refresh") { vm.loadAdmin() } // refresh
        } // end of header
        EventPicker(vm) // choose event
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { // list
            if (vm.adminMenu.isEmpty()) item { EmptyState("🥘", "Empty menu", "Add the first dish for this event.") } // empty
            vm.adminMenu.forEachIndexed { i, m -> // each item, with a heading where the category changes
                if (i == 0 || vm.adminMenu[i - 1].category != m.category) { // first item of Food or of Drinks
                    val n = vm.adminMenu.count { it.category == m.category } // how many in this section
                    item(key = "h-${m.category}-$i") { MenuSectionHeader(if (m.category == "drink") "Drinks" else "Food", n) } // the heading
                } // end of heading
                item(key = m.id) { // the item's card
                KioskCard(background = if (m.available) Kiosk.Card else Kiosk.Disabled) { // grey when off
                    Row(verticalAlignment = Alignment.CenterVertically) { // side by side
                        Column(Modifier.weight(1f)) { // text
                            Row(verticalAlignment = Alignment.CenterVertically) { // name + optional 18+ badge
                                Text(m.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f, fill = false)) // name
                                if (m.isAlcoholic) AlcoholBadge() // small "18+" chip
                            } // end of Row
                            Text( // explanation
                                if (m.available) "Available" else "Unavailable — guests see it greyed out", // which text
                                style = MaterialTheme.typography.bodySmall, color = Kiosk.Muted, // small grey
                            ) // end of Text
                        } // end of Column
                        Switch( // on/off
                            checked = m.available, // current state
                            onCheckedChange = { vm.toggleAvailable(m) }, // flip it
                            colors = SwitchDefaults.colors(checkedTrackColor = Kiosk.Orange, uncheckedTrackColor = Kiosk.Line), // our colours
                        ) // end of Switch
                    } // end of Row
                } // end of KioskCard
                } // end of item
            } // end of forEachIndexed
        } // end of LazyColumn
        Box(Modifier.padding(16.dp)) { PrimaryButton("Add item", onClick = { adding = true }) } // open dialog
    } // end of page
    if (adding) { // the dialog
        var name by remember { mutableStateOf("") } // typed name
        var desc by remember { mutableStateOf("") } // typed description
        var drink by remember { mutableStateOf(false) } // is it a drink?
        FormDialog("New menu item", onClose = { adding = false }, // the dialog
            onSave = { vm.addMenuItem(name, desc, if (drink) "drink" else "food") { adding = false } }) { // save closes it
            KioskField(name, { name = it }, "Name", placeholder = "Asun") // name box
            KioskField(desc, { desc = it }, "Short description", placeholder = "Spicy grilled goat meat") // description box
            Row(verticalAlignment = Alignment.CenterVertically) { // drink switch row
                Text("It's a drink", Modifier.weight(1f)) // label
                Switch(drink, { drink = it }, colors = SwitchDefaults.colors(checkedTrackColor = Kiosk.Orange)) // switch
            } // end of Row
        } // end of FormDialog
    } // end of if
} // end of MenuTab

// ---------------------------------------------------------------- Orders
@Composable // draws UI
private fun OrdersTab(vm: AppViewModel) { // filterable order list
    val filters = listOf<Pair<String, OrderStatus?>>("All" to null) + OrderStatus.entries.map { it.label to it } // All + 3 statuses
    Column(Modifier.fillMaxSize()) { // page
        ScreenHeader("Orders", "${vm.adminOrders.size} shown") { // header
            HeaderIcon(Icons.Filled.Refresh, "Refresh") { vm.loadAdmin() } // refresh
        } // end of header
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp)) { // filter chips
            filters.forEach { (label, s) -> // each filter
                PillButton(label, { vm.filterOrders(s) }, filled = vm.adminOrderFilter == s) // filled = chosen
                Spacer(Modifier.width(8.dp)) // gap
            } // end of forEach
        } // end of Row
        val shown = vm.adminOrders.filter { vm.adminOrderFilter == null || it.orderStatus == vm.adminOrderFilter } // apply filter (live updates too)
        LazyColumn(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { // list
            if (shown.isEmpty()) item { EmptyState("🧾", "No orders here", "Try another filter, or wait for guests to order.") } // empty
            items(shown, key = { it.id }) { OrderRow(it) } // each order
        } // end of LazyColumn
    } // end of page
} // end of OrdersTab

// ---------------------------------------------------------------- Staff
@Composable // draws UI
fun AdminStaffScreen(vm: AppViewModel) { // sign-up requests (main admin) + team list + add
    var adding by remember { mutableStateOf(false) } // is the "new staff" dialog open?
    var rejecting by remember { mutableStateOf<User?>(null) } // which request is waiting for "are you sure?"
    val isOwner = vm.user?.isOwner == true // only the main admin approves
    Column(Modifier.fillMaxSize()) { // page
        ScreenHeader("Staff", "Who's working the event", onBack = { vm.back() }) // header
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { // list
            if (isOwner) { // requests section, main admin only
                item { SectionTitle("Waiting for approval (${vm.pendingAccounts.size})") } // section title with count
                if (vm.pendingAccounts.isEmpty()) { // nobody waiting
                    item { // calm empty note
                        Text( // the words
                            "No requests right now. When someone taps \"Create account\", they'll show up here.", // the words
                            style = MaterialTheme.typography.bodySmall, color = Kiosk.Muted, // small grey
                        ) // end of Text
                    } // end of item
                } // end of empty
                items(vm.pendingAccounts, key = { "p${it.id}" }) { a -> RequestCard(a, onApprove = { vm.approve(a) }, onReject = { rejecting = a }) } // each request
                item { SectionTitle("The team") } // next section title
            } // end of requests section
            items(vm.staffList, key = { it.id }) { u -> // each person
                KioskCard(padding = PaddingValues(14.dp)) { // card
                    Row(verticalAlignment = Alignment.CenterVertically) { // side by side
                        Initials(u.name) // initials
                        Spacer(Modifier.width(12.dp)) // gap
                        Column(Modifier.weight(1f)) { // text
                            Text(u.name, style = MaterialTheme.typography.titleMedium) // name
                            Text(u.email, style = MaterialTheme.typography.bodySmall, color = Kiosk.Muted) // email (never a password)
                        } // end of Column
                        Box(Modifier.size(8.dp).clip(CircleShape).background(if (u.role == "admin") Kiosk.Orange else Kiosk.Green)) // role dot
                        Spacer(Modifier.width(6.dp)) // gap
                        Text(roleLabel(u), style = MaterialTheme.typography.labelSmall, color = Kiosk.Muted) // role
                    } // end of Row
                } // end of KioskCard
            } // end of items
        } // end of LazyColumn
        Box(Modifier.padding(16.dp)) { PrimaryButton("Add staff", onClick = { adding = true }) } // open dialog
    } // end of page
    if (adding) { // the dialog
        var name by remember { mutableStateOf("") } // typed name
        var email by remember { mutableStateOf("") } // typed email
        var pass by remember { mutableStateOf("") } // typed starting password (memory only)
        var admin by remember { mutableStateOf(false) } // make admin?
        FormDialog("New team member", onClose = { adding = false }, onSave = { vm.addStaff(name, email, pass, admin) { adding = false } }) { // save closes it
            KioskField(name, { name = it }, "Name", placeholder = "Musa Ali") // name box
            KioskField(email, { email = it }, "Email", keyboard = KeyboardType.Email) // email box
            KioskField(pass, { pass = it }, "Starting password (8+ characters)", password = true) // password box (dots)
            if (isOwner) { // only the main admin can create another admin
                Row(verticalAlignment = Alignment.CenterVertically) { // admin switch row
                    Text("Make them an admin", Modifier.weight(1f)) // label
                    Switch(admin, { admin = it }, colors = SwitchDefaults.colors(checkedTrackColor = Kiosk.Orange)) // switch
                } // end of Row
            } // end of owner-only switch
        } // end of FormDialog
    } // end of if
    rejecting?.let { a -> // the "are you sure?" box for Reject
        AlertDialog( // the pop-up
            onDismissRequest = { rejecting = null }, // tap outside = keep the request
            containerColor = Kiosk.Cream, // cream background
            title = { Text("Turn down ${a.firstName}?", style = MaterialTheme.typography.titleLarge) }, // title
            text = { Text("${a.name} won't be able to sign in with this account.", color = Kiosk.Muted) }, // what it means
            confirmButton = { TextButton(onClick = { vm.reject(a); rejecting = null }) { Text("Turn down", color = Kiosk.Red, fontWeight = FontWeight.SemiBold) } }, // yes
            dismissButton = { TextButton(onClick = { rejecting = null }) { Text("Keep waiting", color = Kiosk.Muted) } }, // no
        ) // end of AlertDialog
    } // end of let
} // end of AdminStaffScreen

private fun roleLabel(u: User): String = when { // the little label on the right of a team card
    u.isOwner -> "Main admin" // the owner
    u.role == "admin" -> "Admin" // other admins
    else -> "Staff" // everyone else
} // end of roleLabel

@Composable // draws UI
private fun SectionTitle(text: String) { // small heading inside the Staff list
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)) // title
} // end of SectionTitle

@Composable // draws UI
private fun RequestCard(a: User, onApprove: () -> Unit, onReject: () -> Unit) { // one sign-up request with its two buttons
    KioskCard(padding = PaddingValues(14.dp), modifier = Modifier.testTag("request-${a.id}")) { // card
        Row(verticalAlignment = Alignment.CenterVertically) { // side by side
            Initials(a.name) // initials
            Spacer(Modifier.width(12.dp)) // gap
            Column(Modifier.weight(1f)) { // text
                Text(a.name, style = MaterialTheme.typography.titleMedium) // name
                Text(a.email, style = MaterialTheme.typography.bodySmall, color = Kiosk.Muted) // email
                Text( // what they asked for, and when
                    "Wants to be ${if (a.isAdmin) "an admin" else "staff"}" + if (a.askedOn.isNotEmpty()) " · ${a.askedOn}" else "", // e.g. "Wants to be staff · 2026-12-01 15:04"
                    style = MaterialTheme.typography.labelSmall, color = if (a.isAdmin) Kiosk.Orange else Kiosk.Muted, // admin requests stand out
                ) // end of Text
            } // end of Column
        } // end of Row
        Spacer(Modifier.height(12.dp)) // gap
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { // the two buttons
            PillButton("Approve", onApprove, Modifier.testTag("approve-${a.id}")) // yes (solid orange)
            PillButton("Reject", onReject, Modifier.testTag("reject-${a.id}"), filled = false) // no (soft)
        } // end of Row
    } // end of KioskCard
} // end of RequestCard

@Composable // draws UI
private fun FormDialog(title: String, onClose: () -> Unit, onSave: () -> Unit, fields: @Composable () -> Unit) { // shared pop-up form
    AlertDialog( // the pop-up
        onDismissRequest = onClose, // tap outside to close
        containerColor = Kiosk.Cream, // cream background
        title = { Text(title, style = MaterialTheme.typography.titleLarge) }, // title
        text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { fields() } }, // the fields
        confirmButton = { TextButton(onClick = onSave) { Text("Save", color = Kiosk.Orange, fontWeight = FontWeight.SemiBold) } }, // Save
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel", color = Kiosk.Muted) } }, // Cancel
    ) // end of AlertDialog
} // end of FormDialog
