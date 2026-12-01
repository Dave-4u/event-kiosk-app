package com.officialdev.eventkiosk.ui.staff // the staff/admin sign-up screens

import androidx.compose.foundation.background // paint a background
import androidx.compose.foundation.border // thin outline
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
import androidx.compose.foundation.rememberScrollState // remembers scroll position
import androidx.compose.foundation.shape.CircleShape // circle
import androidx.compose.foundation.shape.RoundedCornerShape // rounded corners
import androidx.compose.foundation.verticalScroll // scroll up and down (small phones + keyboard)
import androidx.compose.material3.MaterialTheme // text styles
import androidx.compose.material3.Text // draws text
import androidx.compose.runtime.Composable // marks functions that draw UI
import androidx.compose.runtime.getValue // read state with "by"
import androidx.compose.runtime.mutableStateOf // a value the screen watches
import androidx.compose.runtime.remember // keep a value between redraws
import androidx.compose.runtime.saveable.rememberSaveable // keep a value after rotation
import androidx.compose.runtime.setValue // write state with "by"
import androidx.compose.ui.Alignment // centre/start/end
import androidx.compose.ui.Modifier // size, padding...
import androidx.compose.ui.draw.clip // cut to a shape
import androidx.compose.ui.platform.testTag // a name tests can find
import androidx.compose.ui.semantics.Role // tells screen readers what something is
import androidx.compose.ui.text.input.KeyboardType // email keyboard
import androidx.compose.ui.text.style.TextAlign // text alignment
import androidx.compose.ui.unit.dp // screen size unit
import com.officialdev.eventkiosk.AppViewModel // the app's brain
import com.officialdev.eventkiosk.ui.components.KioskCard // rounded card
import com.officialdev.eventkiosk.ui.components.KioskField // text box
import com.officialdev.eventkiosk.ui.components.PrimaryButton // big orange button
import com.officialdev.eventkiosk.ui.components.ScreenHeader // header row
import com.officialdev.eventkiosk.ui.components.SecondaryButton // outlined button
import com.officialdev.eventkiosk.ui.theme.Kiosk // our colours

// ---------------------------------------------------------------- Sign up
@Composable // draws UI
fun SignUpScreen(vm: AppViewModel) { // staff and admins ask for an account here
    var name by rememberSaveable { mutableStateOf("") } // typed name (kept on rotation)
    var email by rememberSaveable { mutableStateOf("") } // typed email (kept on rotation)
    var password by remember { mutableStateOf("") } // typed password: memory only, never saved
    var again by remember { mutableStateOf("") } // password typed a second time: memory only
    var role by rememberSaveable { mutableStateOf("staff") } // what they're asking to be ("staff" or "admin")
    Column(Modifier.fillMaxSize()) { // the page
        ScreenHeader("Create account", onBack = { vm.back() }) // header with back arrow
        Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp)) { // the form (scrolls when the keyboard is up)
            Text("Join the team", style = MaterialTheme.typography.headlineMedium) // heading
            Text( // warm line that explains what happens
                "Fill this in and the main admin gets your request straight away. Once they say yes, you can sign in.", // the words
                style = MaterialTheme.typography.bodyMedium, color = Kiosk.Muted, // grey
            ) // end of Text
            Spacer(Modifier.height(20.dp)) // gap
            Text("I'm joining as", style = MaterialTheme.typography.labelLarge) // role question
            Spacer(Modifier.height(8.dp)) // gap
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { // the two choices side by side
                RoleChoice("Staff", "Take and deliver orders", role == "staff", Modifier.weight(1f).testTag("roleStaff")) { role = "staff" } // staff card
                RoleChoice("Admin", "Run events, menu & guests", role == "admin", Modifier.weight(1f).testTag("roleAdmin")) { role = "admin" } // admin card
            } // end of Row
            Spacer(Modifier.height(16.dp)) // gap
            KioskField(name, { name = it }, "Your name", Modifier.testTag("suName"), placeholder = "Chioma Eze") // name box
            Spacer(Modifier.height(12.dp)) // gap
            KioskField(email, { email = it }, "Email", Modifier.testTag("suEmail"), placeholder = "you@example.com", keyboard = KeyboardType.Email) // email box
            Spacer(Modifier.height(12.dp)) // gap
            KioskField(password, { password = it }, "Password (10+ characters, letters and numbers)", Modifier.testTag("suPassword"), password = true) // password box (dots)
            Spacer(Modifier.height(12.dp)) // gap
            KioskField(again, { again = it }, "Type the password again", Modifier.testTag("suAgain"), password = true) // second password box (dots)
            Spacer(Modifier.height(20.dp)) // gap
            PrimaryButton("Send request", onClick = { vm.signUp(name, email, password, again, role) }, loading = vm.busy) // send it
            Spacer(Modifier.height(10.dp)) // gap
            Text( // reassurance about the password
                "Your password goes straight to the server, where it's scrambled (hashed). Nobody, not even the admin, can read it.", // the words
                style = MaterialTheme.typography.bodySmall, color = Kiosk.Muted, // small grey
            ) // end of Text
        } // end of form
    } // end of page
} // end of SignUpScreen

@Composable // draws UI
private fun RoleChoice(title: String, line: String, chosen: Boolean, modifier: Modifier, onPick: () -> Unit) { // one tappable role card
    val shape = RoundedCornerShape(16.dp) // soft corners
    Column( // title + line
        modifier // caller's layout (weight, test tag)
            .clip(shape) // round the corners
            .background(if (chosen) Kiosk.OrangeSoft else Kiosk.Card) // soft orange when chosen
            .border(if (chosen) 1.5.dp else 1.dp, if (chosen) Kiosk.Orange else Kiosk.Line, shape) // orange outline when chosen
            .clickable(role = Role.RadioButton, onClick = onPick) // tap to choose; screen readers say "radio button"
            .padding(14.dp), // inner spacing
    ) { // inside
        Row(verticalAlignment = Alignment.CenterVertically) { // dot + title
            Box(Modifier.size(10.dp).clip(CircleShape).background(if (chosen) Kiosk.Orange else Kiosk.Line)) // filled dot when chosen
            Spacer(Modifier.size(8.dp)) // gap
            Text(title, style = MaterialTheme.typography.titleMedium, color = if (chosen) Kiosk.Orange else Kiosk.Ink) // "Staff" or "Admin"
        } // end of Row
        Spacer(Modifier.height(4.dp)) // gap
        Text(line, style = MaterialTheme.typography.bodySmall, color = Kiosk.Muted) // what that role does
    } // end of Column
} // end of RoleChoice

// ---------------------------------------------------------------- Request sent
@Composable // draws UI
fun SignUpSentScreen(vm: AppViewModel, name: String) { // "we got it, now wait" screen
    val first = name.trim().split(" ").firstOrNull().orEmpty() // "Chioma Eze" -> "Chioma"
    Column( // the page
        Modifier.fillMaxSize().padding(24.dp), // full screen with margins
        horizontalAlignment = Alignment.CenterHorizontally, // centred
        verticalArrangement = Arrangement.Center, // in the middle of the screen
    ) { // inside
        Box( // big soft circle with an hourglass
            Modifier.size(96.dp).clip(CircleShape).background(Kiosk.AmberSoft), // amber = "waiting"
            contentAlignment = Alignment.Center, // centre the emoji
        ) { Text("⏳", style = MaterialTheme.typography.headlineLarge) } // the hourglass
        Spacer(Modifier.height(20.dp)) // gap
        Text("Request sent, $first!", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center) // heading
        Spacer(Modifier.height(8.dp)) // gap
        Text( // what happens next, in plain words
            "The main admin has been told. As soon as they approve you, sign in with the email and password you just chose.", // the words
            style = MaterialTheme.typography.bodyLarge, color = Kiosk.Muted, textAlign = TextAlign.Center, // soft grey, centred
        ) // end of Text
        Spacer(Modifier.height(20.dp)) // gap
        KioskCard(background = Kiosk.Cream) { // small tip card
            Text("Tip", style = MaterialTheme.typography.labelLarge, color = Kiosk.Orange) // label
            Text( // the tip
                "If it's taking a while, just give the main admin a quick call or message.", // the words
                style = MaterialTheme.typography.bodyMedium, // normal text
            ) // end of Text
        } // end of KioskCard
        Spacer(Modifier.height(28.dp)) // gap
        PrimaryButton("Back to sign in", onClick = { vm.back() }, modifier = Modifier.testTag("backToSignIn")) // back to the login screen
        Spacer(Modifier.height(10.dp)) // gap
        SecondaryButton("Go to the welcome screen", onClick = { while (vm.back()) Unit }, modifier = Modifier.fillMaxWidth()) // all the way back
    } // end of Column
} // end of SignUpSentScreen
