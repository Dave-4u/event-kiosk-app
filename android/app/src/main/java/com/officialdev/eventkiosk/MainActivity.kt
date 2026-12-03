package com.officialdev.eventkiosk // the app's main package

import android.content.Intent // a tapped invite link arrives as one of these
import android.os.Bundle // saved screen state from Android
import androidx.activity.ComponentActivity // the base for a Compose screen
import androidx.activity.compose.BackHandler // catches the phone's back button
import androidx.activity.compose.setContent // puts Compose UI on the screen
import androidx.activity.enableEdgeToEdge // lets our cream colour go behind the status bar
import androidx.activity.viewModels // gets the ViewModel that survives rotation
import androidx.compose.animation.AnimatedContent // animates between screens
import androidx.compose.animation.fadeIn // fade in
import androidx.compose.animation.fadeOut // fade out
import androidx.compose.animation.slideInHorizontally // slide in sideways
import androidx.compose.animation.togetherWith // combine enter + exit animations
import androidx.compose.foundation.background // paint a background
import androidx.compose.foundation.layout.Box // stack things
import androidx.compose.foundation.layout.fillMaxSize // full screen
import androidx.compose.foundation.layout.safeDrawingPadding // keep clear of the status bar and keyboard
import androidx.compose.runtime.Composable // marks functions that draw UI
import androidx.compose.runtime.LaunchedEffect // run something when a value changes
import androidx.compose.ui.Alignment // top/centre/bottom
import androidx.compose.ui.Modifier // size, padding...
import com.officialdev.eventkiosk.data.InviteLink // reads the invite code out of a deep link
import com.officialdev.eventkiosk.ui.admin.AdminActivityScreen // v1.3: admin Activity
import com.officialdev.eventkiosk.ui.admin.AdminOrderScreen // v1.3: admin order detail
import com.officialdev.eventkiosk.ui.admin.AdminScreen // admin area
import com.officialdev.eventkiosk.ui.admin.AdminStaffScreen // admin staff list
import com.officialdev.eventkiosk.ui.components.Banner // the message banner
import com.officialdev.eventkiosk.ui.guest.ConfirmOrderScreen // guest confirm
import com.officialdev.eventkiosk.ui.guest.EnterCodeScreen // first screen
import com.officialdev.eventkiosk.ui.guest.MenuScreen // guest menu
import com.officialdev.eventkiosk.ui.guest.OrderStatusScreen // guest live status
import com.officialdev.eventkiosk.ui.guest.YourSeatScreen // guest seat
import com.officialdev.eventkiosk.ui.staff.LiveOrdersScreen // staff list
import com.officialdev.eventkiosk.ui.staff.OrderDetailScreen // staff detail
import com.officialdev.eventkiosk.ui.staff.OrderResolvedScreen // staff done
import com.officialdev.eventkiosk.ui.staff.SignUpScreen // ask for a staff/admin account
import com.officialdev.eventkiosk.ui.staff.SignUpSentScreen // "request sent" screen
import com.officialdev.eventkiosk.ui.staff.StaffLoginScreen // staff login
import com.officialdev.eventkiosk.ui.theme.Kiosk // our colours
import com.officialdev.eventkiosk.ui.theme.KioskTheme // our theme
import kotlinx.coroutines.delay // wait a bit

class MainActivity : ComponentActivity() { // the one and only Android screen; Compose draws everything inside it
    private val vm: AppViewModel by viewModels() // the app's brain, kept alive across rotations

    override fun onCreate(savedInstanceState: Bundle?) { // Android calls this when the app opens
        super.onCreate(savedInstanceState) // let Android do its part
        enableEdgeToEdge() // draw behind the system bars
        setContent { KioskTheme { KioskApp(vm) } } // show our app in our theme
        openInviteFrom(intent) // if we were opened from an invite link, sign the guest in
    } // end of onCreate

    override fun onResume() { // v1.3.1: the app came back to the front (or just opened)
        super.onResume() // let Android do its part
        vm.onAppResumed() // retry an unanswered sign-in check, and refresh the admin numbers
    } // end of onResume

    override fun onNewIntent(intent: Intent) { // the app was already open and someone tapped an invite link
        super.onNewIntent(intent) // let Android do its part
        setIntent(intent) // remember this as the current intent
        openInviteFrom(intent) // sign the guest in (or take them to their seat if they already are)
    } // end of onNewIntent

    private fun openInviteFrom(intent: Intent?) { // pull a code out of a link and hand it to the app's brain
        val code = InviteLink.fromIntent(intent) ?: return // not an invite link: do nothing
        vm.openInvite(code) // check the code and go to Your Seat
    } // end of openInviteFrom
} // end of MainActivity

@Composable // draws UI
fun KioskApp(vm: AppViewModel) { // picks which screen to show
    BackHandler(enabled = vm.stack.size > 1) { vm.back() } // phone back button goes back one screen
    LaunchedEffect(vm.message) { if (vm.message != null) { delay(4000); vm.dismissMessage() } } // banners close by themselves after 4 s

    Box(Modifier.fillMaxSize().background(Kiosk.Cream).safeDrawingPadding()) { // cream page, clear of system bars
        AnimatedContent( // animate when the screen changes
            targetState = vm.screen, // the screen on top of the stack
            transitionSpec = { (slideInHorizontally { it / 6 } + fadeIn()) togetherWith fadeOut() }, // gentle slide + fade
            label = "screens", // name for debugging tools
        ) { s -> // s = the screen to draw
            when (s) { // one line per screen
                Screen.EnterCode -> EnterCodeScreen(vm) // first screen
                Screen.StaffLogin -> StaffLoginScreen(vm) // staff login
                Screen.SignUp -> SignUpScreen(vm) // create an account
                is Screen.SignUpSent -> SignUpSentScreen(vm, s.name) // waiting for approval
                Screen.YourSeat -> YourSeatScreen(vm) // guest seat
                Screen.Menu -> MenuScreen(vm) // guest menu
                Screen.ConfirmOrder -> ConfirmOrderScreen(vm) // guest confirm
                is Screen.OrderStatusScreen -> OrderStatusScreen(vm, s.orderId) // guest live status
                Screen.LiveOrders -> LiveOrdersScreen(vm) // staff list
                is Screen.OrderDetail -> OrderDetailScreen(vm, s.orderId) // staff detail
                is Screen.OrderResolved -> OrderResolvedScreen(vm, s.orderId) // staff done
                Screen.Admin -> AdminScreen(vm) // admin area
                Screen.AdminStaff -> AdminStaffScreen(vm) // admin staff
                Screen.AdminActivity -> AdminActivityScreen(vm) // v1.3: who took and resolved each order
                is Screen.AdminOrder -> AdminOrderScreen(vm, s.orderId) // v1.3: one order in full, with Delete
            } // end of when
        } // end of AnimatedContent
        Box(Modifier.align(Alignment.TopCenter)) { // banner sits at the top
            Banner(vm.message, vm.messageIsError) { vm.dismissMessage() } // tap to close
        } // end of banner box
    } // end of page box
} // end of KioskApp
