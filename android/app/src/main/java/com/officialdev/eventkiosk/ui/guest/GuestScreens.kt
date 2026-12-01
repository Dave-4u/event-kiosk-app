package com.officialdev.eventkiosk.ui.guest // the guest's screens

import androidx.compose.animation.AnimatedContent // animate when content changes
import androidx.compose.animation.animateColorAsState // fade between colours
import androidx.compose.animation.core.RepeatMode // back-and-forth animation
import androidx.compose.animation.core.animateFloat // animate a number forever
import androidx.compose.animation.core.infiniteRepeatable // repeat forever
import androidx.compose.animation.core.rememberInfiniteTransition // a never-ending animation
import androidx.compose.animation.core.tween // a timed animation
import androidx.compose.animation.fadeIn // fade in
import androidx.compose.animation.fadeOut // fade out
import androidx.compose.animation.togetherWith // combine enter + exit
import androidx.compose.foundation.background // paint a background
import androidx.compose.foundation.clickable // tappable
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
import androidx.compose.foundation.layout.width // fixed width
import androidx.compose.foundation.lazy.LazyColumn // a scrolling list
import androidx.compose.foundation.lazy.items // list items
import androidx.compose.foundation.shape.CircleShape // circle
import androidx.compose.foundation.shape.RoundedCornerShape // rounded corners
import androidx.compose.material.icons.Icons // built-in icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp // sign-out icon
import androidx.compose.material.icons.filled.Refresh // refresh icon
import androidx.compose.material.icons.filled.Settings // settings icon
import androidx.compose.material3.AlertDialog // a pop-up box
import androidx.compose.material3.Icon // draws an icon
import androidx.compose.material3.MaterialTheme // text styles
import androidx.compose.material3.Text // draws text
import androidx.compose.material3.TextButton // a plain text button
import androidx.compose.runtime.Composable // marks functions that draw UI
import androidx.compose.runtime.getValue // read state with "by"
import androidx.compose.runtime.mutableStateOf // a value the screen watches
import androidx.compose.runtime.remember // keep a value between redraws
import androidx.compose.runtime.saveable.rememberSaveable // keep a value even after rotation
import androidx.compose.runtime.setValue // write state with "by"
import androidx.compose.ui.Alignment // centre/start/end
import androidx.compose.ui.platform.LocalContext // the screen, needed to open the share sheet
import androidx.compose.ui.Modifier // size, padding...
import androidx.compose.ui.draw.alpha // see-through
import androidx.compose.ui.draw.clip // cut to a shape
import androidx.compose.ui.draw.scale // grow/shrink
import androidx.compose.ui.platform.testTag // a name tests can find
import androidx.compose.ui.text.font.FontWeight // bold etc.
import androidx.compose.ui.unit.dp // screen size unit
import com.officialdev.eventkiosk.AppViewModel // the app's brain
import com.officialdev.eventkiosk.Screen // screen names
import com.officialdev.eventkiosk.data.Cart // the tray
import com.officialdev.eventkiosk.data.Guest // a guest
import com.officialdev.eventkiosk.data.MenuItem // a dish
import com.officialdev.eventkiosk.data.Order // an order
import com.officialdev.eventkiosk.data.OrderStatus // the three steps
import com.officialdev.eventkiosk.ui.components.AlcoholBadge // the small 18+ chip
import com.officialdev.eventkiosk.ui.components.MenuSectionHeader // Food / Drinks headings
import com.officialdev.eventkiosk.ui.components.EmptyState // friendly empty message
import com.officialdev.eventkiosk.ui.components.HeaderIcon // round header button
import com.officialdev.eventkiosk.ui.components.KioskCard // rounded card
import com.officialdev.eventkiosk.ui.components.KioskField // text box
import com.officialdev.eventkiosk.ui.components.PrimaryButton // big orange button
import com.officialdev.eventkiosk.ui.components.QtyStepper // − n + control
import com.officialdev.eventkiosk.ui.components.ScreenHeader // header row
import com.officialdev.eventkiosk.ui.components.SecondaryButton // outlined button
import com.officialdev.eventkiosk.ui.components.StatusPill // status chip
import com.officialdev.eventkiosk.ui.theme.Kiosk // our colours

// ---------------------------------------------------------------- Enter Invite Code
@Composable // draws UI
fun EnterCodeScreen(vm: AppViewModel) { // the very first screen
    var code by rememberSaveable { mutableStateOf("") } // what the guest typed (kept on rotation)
    var showServer by remember { mutableStateOf(false) } // is the server dialog open?
    Column(Modifier.fillMaxSize().padding(24.dp)) { // the page
        Row(verticalAlignment = Alignment.CenterVertically) { // little brand line
            Box(Modifier.size(10.dp).clip(CircleShape).background(Kiosk.Orange)) // orange dot
            Spacer(Modifier.width(8.dp)) // gap
            Text("Event Kiosk", style = MaterialTheme.typography.labelLarge, color = Kiosk.Orange) // app name
        } // end of Row
        Spacer(Modifier.height(48.dp)) // big gap
        Text("Welcome!", style = MaterialTheme.typography.headlineLarge) // greeting
        Spacer(Modifier.height(6.dp)) // gap
        Text( // friendly instruction
            "So glad you came. Type the code on your invite card and we'll find your seat.", // the words
            style = MaterialTheme.typography.bodyLarge, color = Kiosk.Muted, // soft grey
        ) // end of Text
        Spacer(Modifier.height(28.dp)) // gap
        KioskField( // the code box
            value = code, // current text
            onChange = { code = it.uppercase().take(14) }, // capitals, max 14 characters
            label = "Invite code", // label
            placeholder = "e.g. K7QM-4XPA", // example
            modifier = Modifier.testTag("codeField"), // name for tests
        ) // end of KioskField
        Spacer(Modifier.height(16.dp)) // gap
        PrimaryButton("Continue", onClick = { vm.enterCode(code) }, loading = vm.busy) // check the code
        Spacer(Modifier.height(10.dp)) // gap
        Text( // helpful hint
            "Lost your card? Any of the hosts can look up your code for you.", // the words
            style = MaterialTheme.typography.bodySmall, color = Kiosk.Muted, // small grey
        ) // end of Text
        Spacer(Modifier.weight(1f)) // push the rest to the bottom
        KioskCard(onClick = { vm.go(Screen.StaffLogin) }) { // card that opens staff login
            Text("Working at this event?", style = MaterialTheme.typography.titleMedium) // title
            Text("Catering staff and admins sign in here →", style = MaterialTheme.typography.bodyMedium, color = Kiosk.Orange) // link
        } // end of KioskCard
        Spacer(Modifier.height(12.dp)) // gap
        Row( // small settings link
            Modifier.fillMaxWidth().clickable { showServer = true }.padding(8.dp), // tappable
            horizontalArrangement = Arrangement.Center, // centred
            verticalAlignment = Alignment.CenterVertically, // centred
        ) { // inside
            Icon(Icons.Filled.Settings, null, tint = Kiosk.Muted, modifier = Modifier.size(14.dp)) // gear icon
            Spacer(Modifier.width(6.dp)) // gap
            Text("Server settings", style = MaterialTheme.typography.labelSmall, color = Kiosk.Muted) // label
        } // end of Row
    } // end of Column
    if (showServer) ServerDialog(vm) { showServer = false } // the pop-up, when open
} // end of EnterCodeScreen

@Composable // draws UI
fun ServerDialog(vm: AppViewModel, onClose: () -> Unit) { // pop-up to change the server address
    var url by remember { mutableStateOf(vm.serverUrl) } // starts with the current address
    var bad by remember { mutableStateOf(false) } // show an error line?
    AlertDialog( // the pop-up
        onDismissRequest = onClose, // tapping outside closes it
        containerColor = Kiosk.Cream, // cream background
        title = { Text("Where's the server?", style = MaterialTheme.typography.titleLarge) }, // title
        text = { // body
            Column { // stack
                Text( // help text
                    "From anywhere: the tunnel link, like https://word-word-word.trycloudflare.com\nSame Wi-Fi: your computer's address, like http://192.168.0.5:4000", // examples
                    style = MaterialTheme.typography.bodySmall, color = Kiosk.Muted, // small grey
                ) // end of Text
                Spacer(Modifier.height(12.dp)) // gap
                KioskField(url, { url = it; bad = false }, "Server address", Modifier.testTag("serverField")) // the box
                if (bad) Text("That address doesn't look right.", color = Kiosk.Red, style = MaterialTheme.typography.bodySmall) // error line
                if (url.trim() != vm.defaultServerUrl) { // only offer this when it would change something
                    Spacer(Modifier.height(8.dp)) // gap
                    Text( // small link back to the address built into the app
                        "Use the built-in address (${vm.defaultServerUrl})", // shows which one
                        style = MaterialTheme.typography.labelSmall, color = Kiosk.Orange, // orange = tappable
                        modifier = Modifier.clickable { vm.resetServer(); onClose() }, // save it and close
                    ) // end of Text
                } // end of reset link
            } // end of Column
        }, // end of body
        confirmButton = { // Save
            TextButton(onClick = { if (vm.updateServer(url)) onClose() else bad = true }) { // save or show error
                Text("Save", color = Kiosk.Orange, fontWeight = FontWeight.SemiBold) // label
            } // end of TextButton
        }, // end of confirm
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel", color = Kiosk.Muted) } }, // Cancel
    ) // end of AlertDialog
} // end of ServerDialog

// ---------------------------------------------------------------- Your Seat
@Composable // draws UI
fun YourSeatScreen(vm: AppViewModel) { // welcome + seat
    val g = vm.guest ?: return // no guest signed in: draw nothing
    Column(Modifier.fillMaxSize().padding(24.dp)) { // the page
        Row(verticalAlignment = Alignment.CenterVertically) { // top line
            Text("Your seat", style = MaterialTheme.typography.labelLarge, color = Kiosk.Orange, modifier = Modifier.weight(1f)) // label
            HeaderIcon(Icons.AutoMirrored.Filled.ExitToApp, "Sign out") { vm.signOut() } // sign out
        } // end of Row
        Spacer(Modifier.height(24.dp)) // gap
        Text("Welcome, ${g.firstName}!", style = MaterialTheme.typography.headlineLarge) // "Welcome, Ada!"
        Text("Your seat's ready. Make yourself at home.", style = MaterialTheme.typography.bodyLarge, color = Kiosk.Muted) // warm line
        Spacer(Modifier.height(24.dp)) // gap
        SeatCard(g) // event + table + seat
        Spacer(Modifier.height(16.dp)) // gap
        val active = vm.myOrders.firstOrNull { it.orderStatus != OrderStatus.RESOLVED } // an order still on its way?
        if (active != null) { // yes
            KioskCard(onClick = { vm.go(Screen.OrderStatusScreen(active.id)) }, background = Kiosk.OrangeSoft) { // tap to follow it
                Row(verticalAlignment = Alignment.CenterVertically) { // side by side
                    Column(Modifier.weight(1f)) { // text
                        Text("Order ${active.number} is on its way", style = MaterialTheme.typography.titleMedium) // title
                        Text("Tap to follow it live", style = MaterialTheme.typography.bodySmall, color = Kiosk.Muted) // hint
                    } // end of Column
                    StatusPill(active.orderStatus) // its status
                } // end of Row
            } // end of KioskCard
        } // end of if
        Spacer(Modifier.weight(1f)) // push the buttons down
        val context = LocalContext.current // this screen, so we can open the share sheet
        SecondaryButton("Share my invite card", onClick = { vm.shareInvite(context, g) }) // the guest can re-send or save their own card
        Spacer(Modifier.height(10.dp)) // gap
        PrimaryButton("See the menu", onClick = { vm.go(Screen.Menu) }) // open the menu
    } // end of Column
} // end of YourSeatScreen

@Composable // draws UI
private fun SeatCard(g: Guest) { // card with event name, venue, table and seat
    KioskCard { // white card
        Text(g.event?.name ?: "Your event", style = MaterialTheme.typography.titleLarge) // event name
        g.event?.venue?.takeIf { it.isNotBlank() }?.let { // venue, if we have one
            Text(it, style = MaterialTheme.typography.bodyMedium, color = Kiosk.Muted) // venue line
        } // end of let
        Spacer(Modifier.height(16.dp)) // gap
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) { // two boxes side by side
            BigNumber("Table", g.table, Modifier.weight(1f)) // table box
            BigNumber("Seat", g.seat, Modifier.weight(1f)) // seat box
        } // end of Row
    } // end of KioskCard
} // end of SeatCard

@Composable // draws UI
private fun BigNumber(label: String, value: Int, modifier: Modifier) { // a box with a big orange number
    Column( // stack label + number
        modifier.clip(RoundedCornerShape(14.dp)).background(Kiosk.Cream).padding(vertical = 16.dp), // cream rounded box
        horizontalAlignment = Alignment.CenterHorizontally, // centred
    ) { // inside
        Text(label, style = MaterialTheme.typography.labelMedium, color = Kiosk.Muted) // "Table"
        Text(value.toString(), style = MaterialTheme.typography.headlineLarge, color = Kiosk.Orange) // "4"
    } // end of Column
} // end of BigNumber

// ---------------------------------------------------------------- Menu
@Composable // draws UI
fun MenuScreen(vm: AppViewModel) { // the menu page
    Column(Modifier.fillMaxSize()) { // the page
        ScreenHeader("Menu", "Tap + to add. We'll bring it to your seat.", onBack = { vm.back() }) { // header
            HeaderIcon(Icons.Filled.Refresh, "Refresh menu") { vm.refreshMenu() } // refresh button
        } // end of header
        MenuList(vm.menu, vm.cart, onAdd = vm::add, onRemove = vm::remove, modifier = Modifier.weight(1f)) // the list
        Box(Modifier.padding(16.dp)) { // bottom button area
            PrimaryButton( // review button
                if (vm.cart.isEmpty) "Pick something tasty" else "Review order (${vm.cart.totalItems})", // label changes with the tray
                onClick = { vm.go(Screen.ConfirmOrder) }, // open Confirm
                enabled = !vm.cart.isEmpty, // only when something is picked
            ) // end of PrimaryButton
        } // end of Box
    } // end of Column
} // end of MenuScreen

/** The list on its own, so tests can draw it without the ViewModel. */
@Composable // draws UI
fun MenuList( // start of MenuList
    menu: List<MenuItem>, // the items
    cart: Cart, // the tray (for the numbers)
    onAdd: (MenuItem) -> Unit, // + pressed
    onRemove: (MenuItem) -> Unit, // − pressed
    modifier: Modifier = Modifier, // layout from the caller
) { // start of body
    if (menu.isEmpty()) { // nothing to show yet
        EmptyState("🍽️", "The menu is on its way", "The kitchen hasn't posted tonight's menu yet. Tap refresh in a moment.", modifier) // friendly
        return // stop here
    } // end of if
    val food = menu.filter { it.category != "drink" } // dishes (anything that isn't a drink)
    val drinks = menu.filter { it.category == "drink" } // drinks
    LazyColumn(modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { // scrolling list
        if (food.isNotEmpty()) item(key = "h-food") { MenuSectionHeader("Food", food.size) } // "Food · 66" heading
        items(food, key = { it.id }) { item -> // one row per dish
            MenuRow(item, cart.qty(item.id), { onAdd(item) }, { onRemove(item) }) // the row
        } // end of food items
        if (drinks.isNotEmpty()) item(key = "h-drinks") { MenuSectionHeader("Drinks", drinks.size) } // "Drinks · 56" heading
        items(drinks, key = { it.id }) { item -> // one row per drink
            MenuRow(item, cart.qty(item.id), { onAdd(item) }, { onRemove(item) }) // the row
        } // end of drink items
    } // end of LazyColumn
} // end of MenuList

@Composable // draws UI
private fun MenuRow(item: MenuItem, qty: Int, onAdd: () -> Unit, onRemove: () -> Unit) { // one menu row
    val bg by animateColorAsState( // card colour fades when it changes
        when { !item.available -> Kiosk.Disabled; qty > 0 -> Kiosk.OrangeSoft.copy(alpha = 0.45f); else -> Kiosk.Card }, // grey / picked / normal
        label = "menuRow", // debug name
    ) // end of animateColorAsState
    KioskCard(background = bg, modifier = Modifier.testTag("menu-${item.id}")) { // the card
        Row(verticalAlignment = Alignment.CenterVertically) { // side by side
            Column(Modifier.weight(1f).alpha(if (item.available) 1f else 0.55f)) { // name + line (faded if unavailable)
                Row(verticalAlignment = Alignment.CenterVertically) { // name + optional 18+ badge
                    Text(item.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f, fill = false)) // name
                    if (item.isAlcoholic) AlcoholBadge() // small "18+" chip for drinks with alcohol
                } // end of Row
                Text( // description or "sorry" line
                    if (item.available) item.cleanDescription else "Finished for now — sorry!", // which text (without the "Alcoholic (18+)" prefix)
                    style = MaterialTheme.typography.bodySmall, // small
                    color = Kiosk.Muted, // grey
                ) // end of Text
            } // end of Column
            if (item.available) { // can be ordered
                QtyStepper(qty, true, onRemove, onAdd, item.name) // − n +
            } else { // finished
                Text("Unavailable", style = MaterialTheme.typography.labelSmall, color = Kiosk.Muted) // no buttons at all
            } // end of if
        } // end of Row
    } // end of KioskCard
} // end of MenuRow

// ---------------------------------------------------------------- Confirm Order
@Composable // draws UI
fun ConfirmOrderScreen(vm: AppViewModel) { // check before sending
    val g = vm.guest ?: return // no guest: draw nothing
    val lines = vm.cart.lines(vm.menu) // what's in the tray
    Column(Modifier.fillMaxSize()) { // the page
        ScreenHeader("Confirm order", "Have a quick look before we send it", onBack = { vm.back() }) // header
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) { // middle part
            KioskCard { // the order card
                Text("Your order", style = MaterialTheme.typography.titleMedium) // title
                Spacer(Modifier.height(10.dp)) // gap
                lines.forEach { (item, qty) -> // each line
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) { // name left, amount right
                        Text(item.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f)) // name
                        Text("× $qty", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold) // amount
                    } // end of Row
                } // end of forEach
                if (lines.isEmpty()) Text("Nothing here yet.", color = Kiosk.Muted) // empty tray
            } // end of KioskCard
            Spacer(Modifier.height(12.dp)) // gap
            KioskCard(background = Kiosk.Cream) { // where it goes
                Text("Bringing it to", style = MaterialTheme.typography.labelMedium, color = Kiosk.Muted) // label
                Text("Table ${g.table} · Seat ${g.seat}", style = MaterialTheme.typography.titleMedium) // seat
            } // end of KioskCard
        } // end of middle
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { // buttons
            SecondaryButton("Edit", onClick = { vm.back() }) // back to the menu
            PrimaryButton("Place order", onClick = { vm.placeOrder() }, loading = vm.busy, enabled = lines.isNotEmpty()) // send it
        } // end of buttons
    } // end of Column
} // end of ConfirmOrderScreen

// ---------------------------------------------------------------- Order Status
@Composable // draws UI
fun OrderStatusScreen(vm: AppViewModel, orderId: Int) { // live status of one order
    val order = vm.orderById(orderId) // find it
    Column(Modifier.fillMaxSize()) { // the page
        ScreenHeader("Order status", order?.let { "Order ${it.number} · ${it.timeLabel}" }, onBack = { vm.back() }) { // header
            HeaderIcon(Icons.Filled.Refresh, "Refresh") { vm.refreshMyOrder(orderId) } // manual refresh (rarely needed)
        } // end of header
        if (order == null) { // not loaded yet
            EmptyState("🔎", "Looking for your order…", "Give us a second.") // friendly wait
            return@Column // stop here
        } // end of if
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) { // middle part
            StatusTimeline(order) // the 3 steps
            Spacer(Modifier.height(16.dp)) // gap
            KioskCard { // what they ordered
                Text("What you ordered", style = MaterialTheme.typography.titleMedium) // title
                Spacer(Modifier.height(6.dp)) // gap
                order.items.forEach { // each line
                    Text("${it.qty} × ${it.name}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp)) // "2 × Jollof Rice"
                } // end of forEach
            } // end of KioskCard
            Spacer(Modifier.height(12.dp)) // gap
            Row(verticalAlignment = Alignment.CenterVertically) { // live indicator
                Box(Modifier.size(8.dp).clip(CircleShape).background(if (vm.liveConnected) Kiosk.Green else Kiosk.Muted)) // green = live
                Spacer(Modifier.width(6.dp)) // gap
                Text( // explanation
                    if (vm.liveConnected) "Live — this page updates by itself" else "Reconnecting… tap refresh if it takes long", // which text
                    style = MaterialTheme.typography.bodySmall, color = Kiosk.Muted, // small grey
                ) // end of Text
            } // end of Row
        } // end of middle
        Box(Modifier.padding(16.dp)) { // bottom button
            PrimaryButton( // button
                if (order.orderStatus == OrderStatus.RESOLVED) "Order something else" else "Back to menu", // label
                onClick = { vm.back(); vm.go(Screen.Menu) }, // open the menu
            ) // end of PrimaryButton
        } // end of Box
    } // end of Column
} // end of OrderStatusScreen

@Composable // draws UI
fun StatusTimeline(order: Order) { // the Received → Being handled → Resolved card
    val current = order.orderStatus // where the order is now
    KioskCard { // white card
        AnimatedContent(current, transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(300)) }, label = "headline") { s -> // fade the headline on change
            Column { // headline + line
                Text( // headline
                    when (s) { // friendly words per step
                        OrderStatus.RECEIVED -> "Got it, ${order.guest.name.split(" ").first()}!" // step 1
                        OrderStatus.BEING_HANDLED -> "On its way to you" // step 2
                        OrderStatus.RESOLVED -> "Enjoy your meal! 🎉" // step 3
                    }, // end of when
                    style = MaterialTheme.typography.titleLarge, // big
                ) // end of Text
                Text(s.guestLine, style = MaterialTheme.typography.bodyMedium, color = Kiosk.Muted) // explanation
            } // end of Column
        } // end of AnimatedContent
        Spacer(Modifier.height(16.dp)) // gap
        OrderStatus.entries.forEach { step -> // draw each of the 3 steps
            val done = step.step <= current.step // reached already?
            val isNow = step == current && current != OrderStatus.RESOLVED // the step happening now
            val dot by animateColorAsState(if (done) Kiosk.Orange else Kiosk.Line, tween(500), label = "dot") // dot fades to orange
            val pulse = rememberInfiniteTransition(label = "pulse") // a forever animation
            val s by pulse.animateFloat(1f, if (isNow) 1.35f else 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "s") // the current dot gently pulses
            Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { // one step line
                Box(Modifier.size(16.dp).scale(s).clip(CircleShape).background(dot)) // the dot
                Spacer(Modifier.width(12.dp)) // gap
                Text( // step name
                    step.label, // e.g. "Received"
                    style = MaterialTheme.typography.titleMedium, // medium
                    color = if (done) Kiosk.Ink else Kiosk.Muted, // dark when reached
                    modifier = Modifier.weight(1f), // take the space
                ) // end of Text
                if (step == current) StatusPill(step) // chip on the current step
            } // end of Row
        } // end of forEach
    } // end of KioskCard
} // end of StatusTimeline
