package com.officialdev.eventkiosk.ui.staff // the catering staff's screens

import androidx.compose.animation.animateContentSize // grow/shrink smoothly
import androidx.compose.animation.core.Spring // bouncy animation settings
import androidx.compose.animation.core.animateFloatAsState // animate a number
import androidx.compose.animation.core.spring // a spring animation
import androidx.compose.foundation.background // paint a background
import androidx.compose.foundation.rememberScrollState // v1.3: remembers scroll position
import androidx.compose.foundation.verticalScroll // v1.3: lets the detail screen scroll
import androidx.compose.foundation.layout.Arrangement // spacing
import androidx.compose.foundation.layout.Box // stack things
import androidx.compose.foundation.layout.Column // things under each other
import androidx.compose.foundation.layout.Row // things side by side
import androidx.compose.foundation.layout.Spacer // empty space
import androidx.compose.foundation.layout.fillMaxSize // full screen
import androidx.compose.foundation.layout.fillMaxWidth // full width
import androidx.compose.foundation.layout.height // fixed height
import androidx.compose.foundation.layout.padding // inner spacing
import androidx.compose.foundation.layout.size // fixed size
import androidx.compose.foundation.lazy.LazyColumn // scrolling list
import androidx.compose.foundation.lazy.items // list items
import androidx.compose.foundation.shape.CircleShape // circle
import androidx.compose.material.icons.Icons // built-in icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp // sign-out icon
import androidx.compose.material.icons.filled.Check // tick icon
import androidx.compose.material.icons.filled.Refresh // refresh icon
import androidx.compose.material3.Icon // draws an icon
import androidx.compose.material3.MaterialTheme // text styles
import androidx.compose.material3.Text // draws text
import androidx.compose.runtime.Composable // marks functions that draw UI
import androidx.compose.runtime.LaunchedEffect // run once when shown
import androidx.compose.runtime.getValue // read state with "by"
import androidx.compose.runtime.mutableStateOf // a value the screen watches
import androidx.compose.runtime.remember // keep a value between redraws
import androidx.compose.runtime.saveable.rememberSaveable // keep a value after rotation
import androidx.compose.runtime.setValue // write state with "by"
import androidx.compose.ui.Alignment // centre/start/end
import androidx.compose.ui.Modifier // size, padding...
import androidx.compose.ui.draw.clip // cut to a shape
import androidx.compose.ui.draw.scale // grow/shrink
import androidx.compose.ui.graphics.Color // a colour
import androidx.compose.ui.platform.testTag // a name tests can find
import androidx.compose.ui.text.font.FontWeight // bold etc.
import androidx.compose.ui.text.input.KeyboardType // email keyboard
import androidx.compose.ui.text.style.TextAlign // text alignment
import androidx.compose.ui.unit.dp // screen size unit
import com.officialdev.eventkiosk.AppViewModel // the app's brain
import com.officialdev.eventkiosk.Screen // screen names
import com.officialdev.eventkiosk.data.Order // an order
import com.officialdev.eventkiosk.data.OrderStatus // the three steps
import com.officialdev.eventkiosk.ui.components.EmptyState // friendly empty message
import com.officialdev.eventkiosk.ui.components.HeaderIcon // round header button
import com.officialdev.eventkiosk.ui.components.KioskCard // rounded card
import com.officialdev.eventkiosk.ui.components.KioskField // text box
import com.officialdev.eventkiosk.ui.components.KioskTabs // tab strip
import com.officialdev.eventkiosk.ui.components.PillButton // small pill button
import com.officialdev.eventkiosk.ui.components.PrimaryButton // big orange button
import com.officialdev.eventkiosk.ui.components.ScreenHeader // header row
import com.officialdev.eventkiosk.ui.components.StatusPill // status chip
import com.officialdev.eventkiosk.ui.components.ComplaintPill // v1.3: Complaint / Sorted chip
import com.officialdev.eventkiosk.ui.theme.Kiosk // our colours

// ---------------------------------------------------------------- Staff Login
@Composable // draws UI
fun StaffLoginScreen(vm: AppViewModel) { // staff and admin sign in here
    var email by rememberSaveable { mutableStateOf("") } // typed email (kept on rotation)
    var password by remember { mutableStateOf("") } // typed password: memory only, never saved to disk or the rotation bundle
    Column(Modifier.fillMaxSize()) { // the page
        ScreenHeader("Staff login", onBack = { vm.back() }) // header with back arrow
        Column(Modifier.padding(24.dp)) { // the form
            Text("Event Kiosk Staff", style = MaterialTheme.typography.headlineMedium) // heading
            Text( // warm line
                "Good to have you on the team tonight. Sign in to see orders as they come in.", // the words
                style = MaterialTheme.typography.bodyMedium, color = Kiosk.Muted, // grey
            ) // end of Text
            Spacer(Modifier.height(24.dp)) // gap
            KioskField(email, { email = it }, "Email", Modifier.testTag("email"), placeholder = "you@kiosk.test", keyboard = KeyboardType.Email) // email box
            Spacer(Modifier.height(12.dp)) // gap
            KioskField(password, { password = it }, "Password", Modifier.testTag("password"), password = true) // password box (dots)
            Spacer(Modifier.height(20.dp)) // gap
            PrimaryButton("Sign in", onClick = { vm.staffSignIn(email, password) }, loading = vm.busy) // sign in
            Spacer(Modifier.height(10.dp)) // gap
            Text("Admins use this same screen.", style = MaterialTheme.typography.bodySmall, color = Kiosk.Muted) // hint
            Spacer(Modifier.height(28.dp)) // gap
            KioskCard(onClick = { vm.go(Screen.SignUp) }, modifier = Modifier.testTag("createAccount")) { // card that opens sign-up
                Text("New to the team?", style = MaterialTheme.typography.titleMedium) // title
                Text("Create an account → the main admin will approve it", style = MaterialTheme.typography.bodyMedium, color = Kiosk.Orange) // link
            } // end of KioskCard
        } // end of form
    } // end of page
} // end of StaffLoginScreen

// ---------------------------------------------------------------- Live Orders
private val tabs = listOf(OrderStatus.RECEIVED, OrderStatus.BEING_HANDLED, OrderStatus.RESOLVED) // the three tabs in order

@Composable // draws UI
fun LiveOrdersScreen(vm: AppViewModel) { // the staff's main list
    val tab = tabs[vm.staffTab] // the chosen tab's status
    val list = vm.orders.filter { it.orderStatus == tab } // orders for that tab
    val counts = tabs.map { s -> vm.orders.count { it.orderStatus == s } } // how many in each tab
    Column(Modifier.fillMaxSize()) { // the page
        ScreenHeader( // header
            "Live orders", // title
            "Hi ${vm.user?.name?.split(" ")?.first() ?: ""} · " + if (vm.liveConnected) "live" else "reconnecting…", // greeting + live state
        ) { // right-hand buttons
            HeaderIcon(Icons.Filled.Refresh, "Refresh") { vm.refreshOrders() } // refresh
            Spacer(Modifier.size(8.dp)) // gap
            HeaderIcon(Icons.AutoMirrored.Filled.ExitToApp, "Sign out") { vm.signOut() } // sign out
        } // end of header
        KioskTabs( // the tab strip
            listOf("New (${counts[0]})", "Handling (${counts[1]})", "Done (${counts[2]})"), // labels with counts
            vm.staffTab, // chosen tab
        ) { vm.staffTab = it } // change tab
        Spacer(Modifier.height(12.dp)) // gap
        vm.myComplaints.forEach { c -> // v1.3: complaints this person should sort sit on top of every tab, in soft red
            Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp)) { // spacing
                KioskCard(background = Kiosk.RedSoft, onClick = { vm.go(Screen.OrderDetail(c.id)) }, modifier = Modifier.testTag("complaint-${c.id}")) { // tap to open it
                    Text("${c.guest.name.split(" ").first()} at Table ${c.guest.table}, Seat ${c.guest.seat} needs you", style = MaterialTheme.typography.titleMedium) // who and where
                    Text("\"${c.complaint?.message}\" · order ${c.number}", style = MaterialTheme.typography.bodyMedium) // what they said
                    Text("Tap to see it, then mark it sorted →", style = MaterialTheme.typography.bodySmall, color = Kiosk.Red) // what to do
                } // end of KioskCard
            } // end of Box
        } // end of complaints
        if (list.isEmpty()) { // nothing in this tab
            when (tab) { // a kind message per tab
                OrderStatus.RECEIVED -> EmptyState("☕", "No orders yet", "The kitchen's quiet for now. New orders will pop up here by themselves.") // New
                OrderStatus.BEING_HANDLED -> EmptyState("🙌", "Nothing in progress", "Take an order from the New tab to get started.") // Handling
                OrderStatus.RESOLVED -> EmptyState("✨", "Nothing delivered yet", "Orders you finish will show up here.") // Done
            } // end of when
        } else { // there are orders
            LazyColumn( // scrolling list
                Modifier.padding(horizontal = 16.dp), // side margins
                verticalArrangement = Arrangement.spacedBy(10.dp), // gaps between cards
            ) { // inside
                items(list, key = { it.id }) { o -> OrderCard(o, vm) } // one card per order
                item { Spacer(Modifier.height(16.dp)) } // space at the bottom
            } // end of LazyColumn
        } // end of if
    } // end of page
} // end of LiveOrdersScreen

@Composable // draws UI
private fun OrderCard(o: Order, vm: AppViewModel) { // one order in the list
    KioskCard(onClick = { vm.go(Screen.OrderDetail(o.id)) }, modifier = Modifier.animateContentSize()) { // tap to open
        Row(verticalAlignment = Alignment.CenterVertically) { // top line
            Column(Modifier.weight(1f)) { // text
                Text("${o.number} · Table ${o.guest.table}, Seat ${o.guest.seat}", style = MaterialTheme.typography.titleMedium) // where
                Text("${o.guest.name} · ${o.timeLabel}", style = MaterialTheme.typography.bodySmall, color = Kiosk.Muted) // who + when
            } // end of Column
            Column(horizontalAlignment = Alignment.End) { // chips on the right
                StatusPill(o.orderStatus) // status chip
                o.complaint?.let { Spacer(Modifier.height(4.dp)); ComplaintPill(it.isOpen) } // v1.3: complaint chip, if any
            } // end of Column
        } // end of Row
        Spacer(Modifier.height(8.dp)) // gap
        Text(o.items.joinToString(", ") { "${it.qty}× ${it.name}" }, style = MaterialTheme.typography.bodyMedium) // what
        if (o.orderStatus == OrderStatus.RESOLVED && o.resolvedBy != null) { // v1.3: on the Done tab, say who delivered it
            Text("Resolved by ${o.resolvedLabel}", style = MaterialTheme.typography.bodySmall, color = Kiosk.Muted) // e.g. "Resolved by Kemi Okon"
        } // end of resolver line
        if (o.orderStatus != OrderStatus.RESOLVED) { // still to do
            Spacer(Modifier.height(10.dp)) // gap
            Row(verticalAlignment = Alignment.CenterVertically) { // bottom line
                Text( // who has it
                    o.handledBy?.let { "With ${it.name}" } ?: "Waiting for someone", // text
                    style = MaterialTheme.typography.bodySmall, color = Kiosk.Muted, modifier = Modifier.weight(1f), // small grey
                ) // end of Text
                if (o.orderStatus == OrderStatus.RECEIVED) PillButton("Take order", { vm.takeOrder(o.id) }) // take it
                else PillButton("Open", { vm.go(Screen.OrderDetail(o.id)) }, filled = false) // open it
            } // end of Row
        } // end of if
    } // end of KioskCard
} // end of OrderCard

// ---------------------------------------------------------------- Order Detail
@Composable // draws UI
fun OrderDetailScreen(vm: AppViewModel, orderId: Int) { // one order in full
    val o = vm.orderById(orderId) // find it
    Column(Modifier.fillMaxSize()) { // the page
        ScreenHeader("Order detail", o?.let { "${it.number} · placed ${it.timeLabel}" }, onBack = { vm.back() }) // header
        if (o == null) { EmptyState("🔎", "Order not found", "It may have been cleared. Go back and refresh."); return@Column } // missing
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) { // middle part (v1.3: scrolls, room for the complaint)
            KioskCard(background = Kiosk.OrangeSoft) { // where to go, big and clear
                Text("Take it to", style = MaterialTheme.typography.labelMedium, color = Kiosk.Muted) // label
                Text("Table ${o.guest.table} · Seat ${o.guest.seat}", style = MaterialTheme.typography.headlineMedium) // table + seat
                Text("for ${o.guest.name}", style = MaterialTheme.typography.bodyMedium) // guest name
            } // end of KioskCard
            Spacer(Modifier.height(12.dp)) // gap
            KioskCard { // the items
                Row(verticalAlignment = Alignment.CenterVertically) { // title line
                    Text("Items (${o.itemCount})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f)) // count
                    StatusPill(o.orderStatus) // status
                } // end of Row
                Spacer(Modifier.height(8.dp)) // gap
                o.items.forEach { // each line
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) { // name left, amount right
                        Text(it.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f)) // name
                        Text("× ${it.qty}", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold) // amount
                    } // end of Row
                } // end of forEach
                if (o.note.isNotBlank()) Text("Note: ${o.note}", style = MaterialTheme.typography.bodySmall, color = Kiosk.Muted) // note
            } // end of KioskCard
            o.handledBy?.let { // if someone took it
                Spacer(Modifier.height(10.dp)) // gap
                Text(if (o.orderStatus == OrderStatus.RESOLVED) "Taken by ${it.name}" else "Being handled by ${it.name}", style = MaterialTheme.typography.bodySmall, color = Kiosk.Muted) // who
            } // end of let
            if (o.orderStatus == OrderStatus.RESOLVED && o.resolvedBy != null) { // v1.3: who resolved it
                Text("Resolved by ${o.resolvedLabel}", style = MaterialTheme.typography.bodySmall, color = Kiosk.Muted) // e.g. "Resolved by Kemi Okon"
            } // end of resolver line
            o.complaint?.let { c -> // v1.3: the guest's complaint, if any
                Spacer(Modifier.height(12.dp)) // gap
                KioskCard(background = if (c.isOpen) Kiosk.RedSoft else Kiosk.GreenSoft) { // red while waiting, green once sorted
                    Text(if (c.isOpen) "The guest says it wasn't right" else "Complaint sorted", style = MaterialTheme.typography.titleMedium) // headline
                    Text("\"${c.message}\"", style = MaterialTheme.typography.bodyMedium) // their words
                    if (!c.isOpen) Text("Sorted by ${c.fixedBy?.name ?: "the team"}", style = MaterialTheme.typography.bodySmall, color = Kiosk.Muted) // who fixed it
                } // end of KioskCard
            } // end of complaint
        } // end of middle
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { // bottom action
            when (o.orderStatus) { // the right button for the step
                OrderStatus.RECEIVED -> PrimaryButton("Take order", { vm.takeOrder(o.id) }, loading = vm.busy) // step 1
                OrderStatus.BEING_HANDLED -> PrimaryButton("Mark as resolved", { vm.resolveOrder(o.id) }, loading = vm.busy) // step 2
                OrderStatus.RESOLVED -> when { // step 3
                    o.hasOpenComplaint && vm.myComplaints.any { it.id == o.id } -> // v1.3: a complaint that's mine to sort
                        PrimaryButton("I've sorted it", { vm.rectify(o.id) }, loading = vm.busy) // tell the guest it's fixed
                    o.hasOpenComplaint -> Text( // someone else's complaint
                        "${o.resolvedBy?.name?.split(" ")?.first() ?: "The resolver"} will sort this one.", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = Kiosk.Muted, // grey note
                    ) // end of Text
                    else -> Text( // all good
                        "All done here. Nice work!", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = Kiosk.Green, // green note
                    ) // end of Text
                } // end of when
            } // end of when
        } // end of bottom
    } // end of page
} // end of OrderDetailScreen

// ---------------------------------------------------------------- Order Resolved
@Composable // draws UI
fun OrderResolvedScreen(vm: AppViewModel, orderId: Int) { // the small "done!" celebration
    val o = vm.orderById(orderId) // the order
    var shown by remember { mutableStateOf(false) } // starts hidden so the tick can pop in
    LaunchedEffect(Unit) { shown = true } // as soon as the screen opens, show it
    val pop by animateFloatAsState( // the tick's size
        if (shown) 1f else 0.3f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow), label = "pop", // bouncy grow
    ) // end of animateFloatAsState
    Column( // the page
        Modifier.fillMaxSize().padding(24.dp), // full screen
        horizontalAlignment = Alignment.CenterHorizontally, // centred
        verticalArrangement = Arrangement.Center, // middle of the screen
    ) { // inside
        Box( // orange circle
            Modifier.size(112.dp).scale(pop).clip(CircleShape).background(Kiosk.Orange), // pops in
            contentAlignment = Alignment.Center, // centre the tick
        ) { Icon(Icons.Filled.Check, contentDescription = "Resolved", tint = Color.White, modifier = Modifier.size(64.dp)) } // white tick
        Spacer(Modifier.height(24.dp)) // gap
        Text("Order ${o?.number ?: ""} resolved", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center) // heading
        Spacer(Modifier.height(6.dp)) // gap
        Text( // warm line
            o?.let { "Table ${it.guest.table}, Seat ${it.guest.seat} is sorted. ${it.guest.name.split(" ").first()} can see it on their phone." } // with names
                ?: "Nicely done.", // fallback
            style = MaterialTheme.typography.bodyLarge, color = Kiosk.Muted, textAlign = TextAlign.Center, // grey centred
        ) // end of Text
        Spacer(Modifier.height(40.dp)) // gap
        PrimaryButton("Back to orders", onClick = { vm.backToOrders() }) // back to the list
    } // end of page
} // end of OrderResolvedScreen
