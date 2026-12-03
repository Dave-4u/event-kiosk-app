package com.officialdev.eventkiosk.ui.components // small reusable building blocks for every screen

import androidx.compose.animation.AnimatedVisibility // shows/hides with an animation
import androidx.compose.animation.animateColorAsState // fades smoothly between colours
import androidx.compose.animation.core.animateFloatAsState // smoothly changes a number
import androidx.compose.animation.fadeIn // fade-in effect
import androidx.compose.animation.fadeOut // fade-out effect
import androidx.compose.animation.slideInVertically // slide-in from top/bottom
import androidx.compose.animation.slideOutVertically // slide-out to top/bottom
import androidx.compose.foundation.BorderStroke // a border line
import androidx.compose.foundation.background // paints a background
import androidx.compose.foundation.border // draws a border
import androidx.compose.foundation.clickable // makes something tappable
import androidx.compose.foundation.interaction.MutableInteractionSource // tracks presses
import androidx.compose.foundation.interaction.collectIsPressedAsState // "is it being pressed right now?"
import androidx.compose.foundation.layout.Arrangement // spacing inside rows/columns
import androidx.compose.foundation.layout.Box // stack things on top of each other
import androidx.compose.foundation.layout.Column // put things under each other
import androidx.compose.foundation.layout.ColumnScope // what's allowed inside a Column
import androidx.compose.foundation.layout.PaddingValues // inner spacing values
import androidx.compose.foundation.layout.Row // put things side by side
import androidx.compose.foundation.layout.RowScope // what's allowed inside a Row
import androidx.compose.foundation.layout.Spacer // empty space
import androidx.compose.foundation.layout.fillMaxWidth // full width
import androidx.compose.foundation.layout.height // fixed height
import androidx.compose.foundation.layout.padding // inner spacing
import androidx.compose.foundation.layout.size // fixed size
import androidx.compose.foundation.layout.width // fixed width
import androidx.compose.foundation.shape.CircleShape // a circle
import androidx.compose.foundation.shape.RoundedCornerShape // rounded corners
import androidx.compose.foundation.text.KeyboardOptions // which keyboard to show
import androidx.compose.material.icons.Icons // built-in icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack // back arrow icon
import androidx.compose.material3.CircularProgressIndicator // spinning loader
import androidx.compose.material3.Icon // draws an icon
import androidx.compose.material3.MaterialTheme // our theme (text styles)
import androidx.compose.material3.OutlinedTextField // a text box with a border
import androidx.compose.material3.OutlinedTextFieldDefaults // its colours
import androidx.compose.material3.Surface // a tappable surface
import androidx.compose.material3.Text // draws text
import androidx.compose.runtime.Composable // marks functions that draw UI
import androidx.compose.runtime.getValue // lets us read animated values with "by"
import androidx.compose.runtime.remember // keeps a value between redraws
import androidx.compose.ui.Alignment // centre/start/end
import androidx.compose.ui.Modifier // size, padding, clicks...
import androidx.compose.ui.draw.clip // cut to a shape
import androidx.compose.ui.draw.scale // grow/shrink
import androidx.compose.ui.graphics.Color // a colour
import androidx.compose.ui.graphics.vector.ImageVector // an icon picture
import androidx.compose.ui.semantics.Role // tells screen readers what something is
import androidx.compose.ui.semantics.contentDescription // a label for screen readers
import androidx.compose.ui.semantics.semantics // attach screen-reader info
import androidx.compose.ui.text.font.FontWeight // bold etc.
import androidx.compose.ui.text.input.KeyboardType // number/email keyboards
import androidx.compose.ui.text.input.PasswordVisualTransformation // shows dots instead of letters
import androidx.compose.ui.text.input.VisualTransformation // how typed text is shown
import androidx.compose.ui.text.style.TextAlign // left/centre/right text
import androidx.compose.ui.unit.dp // screen size unit
import com.officialdev.eventkiosk.data.OrderStatus // the three order steps
import androidx.compose.material.icons.filled.DateRange // v1.3: calendar icon inside the date box
import androidx.compose.material3.AlertDialog // v1.3: the shared "are you sure?" box
import androidx.compose.material3.DatePicker // v1.3: the real calendar
import androidx.compose.material3.DatePickerDefaults // v1.3: its colours
import androidx.compose.material3.DatePickerDialog // v1.3: the calendar in a pop-up
import androidx.compose.material3.ExperimentalMaterial3Api // v1.3: the calendar is marked "experimental" in Material 3
import androidx.compose.material3.TextButton // v1.3: OK / Cancel buttons
import androidx.compose.material3.rememberDatePickerState // v1.3: remembers the picked day
import androidx.compose.runtime.mutableStateOf // v1.3: is the calendar open?
import androidx.compose.runtime.setValue // v1.3: write state with "by"
import java.time.Instant // v1.3: turns the calendar's milliseconds into a date
import java.time.LocalDate // v1.3: a plain calendar day like 2027-02-14
import java.time.ZoneOffset // v1.3: the calendar works in UTC, so we read it in UTC (no day shifts)
import java.time.format.DateTimeFormatter // v1.3: "Sun, 14 Feb 2027"
import java.util.Locale // v1.3: English day and month names
import com.officialdev.eventkiosk.ui.theme.Kiosk // our colours

/** White rounded card with a warm thin border — the building block of every screen. */
@Composable // draws UI
fun KioskCard( // start of KioskCard
    modifier: Modifier = Modifier, // extra size/spacing from the caller
    background: Color = Kiosk.Card, // card colour (white by default)
    onClick: (() -> Unit)? = null, // optional tap action
    padding: PaddingValues = PaddingValues(16.dp), // inner spacing
    content: @Composable ColumnScope.() -> Unit, // what goes inside
) { // start of body
    val shape = RoundedCornerShape(18.dp) // soft rounded corners
    Column( // stack the content
        modifier // start from the caller's modifier
            .fillMaxWidth() // full width
            .clip(shape) // round the corners
            .background(background) // paint it
            .border(1.dp, Kiosk.Line, shape) // thin warm border
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier) // tappable only if asked
            .padding(padding), // inner spacing
        content = content, // the inside
    ) // end of Column
} // end of KioskCard

/** Big orange button. Squishes a little when pressed. */
@Composable // draws UI
fun PrimaryButton( // start of PrimaryButton
    text: String, // the label
    onClick: () -> Unit, // what happens on tap
    modifier: Modifier = Modifier, // extra layout from the caller
    enabled: Boolean = true, // can it be tapped?
    loading: Boolean = false, // show a spinner instead of text
) { // start of body
    val source = remember { MutableInteractionSource() } // tracks finger presses
    val pressed by source.collectIsPressedAsState() // true while pressed
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, label = "press") // shrink slightly when pressed
    val bg by animateColorAsState(if (enabled) Kiosk.Orange else Kiosk.Orange.copy(alpha = 0.4f), label = "bg") // pale when disabled
    Box( // the button body
        modifier // caller's modifier
            .fillMaxWidth() // full width
            .height(52.dp) // comfy finger size
            .scale(scale) // the squish
            .clip(RoundedCornerShape(14.dp)) // rounded
            .background(bg) // orange
            .clickable( // tappable
                interactionSource = source, // report presses to "source"
                indication = null, // no grey ripple; we squish instead
                enabled = enabled && !loading, // not while loading
                role = Role.Button, // screen readers say "button"
                onClick = onClick, // the action
            ), // end of clickable
        contentAlignment = Alignment.Center, // centre the label
    ) { // inside the button
        if (loading) { // busy
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp)) // small white spinner
        } else { // normal
            Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge) // white label
        } // end of if
    } // end of Box
} // end of PrimaryButton

/** Quiet outlined button for "Edit", "Back", etc. */
@Composable // draws UI
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) { // start of SecondaryButton
    Box( // the button body
        modifier // caller's modifier
            .fillMaxWidth() // full width
            .height(48.dp) // a bit smaller than the main button
            .clip(RoundedCornerShape(14.dp)) // rounded
            .border(BorderStroke(1.5.dp, Kiosk.Orange), RoundedCornerShape(14.dp)) // orange outline
            .clickable(role = Role.Button, onClick = onClick), // tappable
        contentAlignment = Alignment.Center, // centre the label
    ) { // inside
        Text(text, color = Kiosk.Orange, style = MaterialTheme.typography.labelLarge) // orange label
    } // end of Box
} // end of SecondaryButton

/** Small pill button used inside cards ("Take order", filters). */
@Composable // draws UI
fun PillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, filled: Boolean = true) { // start of PillButton
    Box( // the pill
        modifier // caller's modifier
            .clip(RoundedCornerShape(50)) // fully round ends
            .background(if (filled) Kiosk.Orange else Kiosk.OrangeSoft) // solid or soft
            .clickable(role = Role.Button, onClick = onClick) // tappable
            .padding(horizontal = 14.dp, vertical = 8.dp), // inner spacing
    ) { // inside
        Text(text, color = if (filled) Color.White else Kiosk.Orange, style = MaterialTheme.typography.labelMedium) // label
    } // end of Box
} // end of PillButton

/** Header row: optional back arrow, title, optional subtitle and a slot for buttons on the right. */
@Composable // draws UI
fun ScreenHeader( // start of ScreenHeader
    title: String, // big title
    subtitle: String? = null, // small line under it
    onBack: (() -> Unit)? = null, // show a back arrow if given
    actions: @Composable RowScope.() -> Unit = {}, // buttons on the right
) { // start of body
    Row( // side by side
        Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp, top = 12.dp, bottom = 8.dp), // full width with spacing
        verticalAlignment = Alignment.CenterVertically, // line things up in the middle
    ) { // inside the row
        if (onBack != null) { // a back arrow was asked for
            Box( // round tap area
                Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onBack), // 40dp circle
                contentAlignment = Alignment.Center, // centre the icon
            ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Kiosk.Ink) } // the arrow
        } else { // no back arrow
            Spacer(Modifier.width(8.dp)) // small gap instead
        } // end of if
        Column(Modifier.weight(1f).padding(start = 4.dp)) { // title area takes the remaining space
            Text(title, style = MaterialTheme.typography.titleLarge) // title
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Kiosk.Muted) // subtitle
        } // end of Column
        actions() // the right-hand buttons
    } // end of Row
} // end of ScreenHeader

/** Round soft-orange icon button for headers (refresh, sign out...). */
@Composable // draws UI
fun HeaderIcon(icon: ImageVector, description: String, onClick: () -> Unit) { // start of HeaderIcon
    Box( // round button
        Modifier.size(40.dp).clip(CircleShape).background(Kiosk.OrangeSoft).clickable(onClick = onClick), // 40dp soft circle
        contentAlignment = Alignment.Center, // centre the icon
    ) { Icon(icon, contentDescription = description, tint = Kiosk.Orange, modifier = Modifier.size(20.dp)) } // the icon
} // end of HeaderIcon

/** Coloured chip for an order status. The colour fades when the status changes. */
@Composable // draws UI
fun StatusPill(status: OrderStatus, modifier: Modifier = Modifier) { // start of StatusPill
    val (fg, bg) = when (status) { // pick text + background colours
        OrderStatus.RECEIVED -> Kiosk.Orange to Kiosk.OrangeSoft // orange for new
        OrderStatus.BEING_HANDLED -> Kiosk.Amber to Kiosk.AmberSoft // amber while handled
        OrderStatus.RESOLVED -> Kiosk.Green to Kiosk.GreenSoft // green when done
    } // end of when
    val f by animateColorAsState(fg, label = "pillFg") // fade text colour
    val b by animateColorAsState(bg, label = "pillBg") // fade background colour
    Text( // the chip itself
        status.label, // "Received" etc.
        modifier.clip(RoundedCornerShape(50)).background(b).padding(horizontal = 10.dp, vertical = 4.dp), // pill shape
        color = f, // text colour
        style = MaterialTheme.typography.labelSmall, // small text
    ) // end of Text
} // end of StatusPill

/** − 2 + stepper for menu items. */
@Composable // draws UI
fun QtyStepper(qty: Int, enabled: Boolean, onMinus: () -> Unit, onPlus: () -> Unit, itemName: String) { // start of QtyStepper
    Row(verticalAlignment = Alignment.CenterVertically) { // side by side, centred
        StepCircle("−", "Remove one $itemName", enabled && qty > 0, filled = false, onMinus) // minus button
        Text( // the number
            qty.toString(), // e.g. "2"
            Modifier.width(30.dp), // fixed width so it doesn't jump
            textAlign = TextAlign.Center, // centred
            style = MaterialTheme.typography.titleMedium, // medium bold
            color = if (enabled) Kiosk.Ink else Kiosk.Muted, // grey when disabled
        ) // end of Text
        StepCircle("+", "Add one $itemName", enabled, filled = true, onPlus) // plus button
    } // end of Row
} // end of QtyStepper

@Composable // draws UI
private fun StepCircle(sign: String, description: String, enabled: Boolean, filled: Boolean, onClick: () -> Unit) { // one round +/- button
    val bg = when { // background colour
        !enabled -> Kiosk.Disabled // grey when it can't be used
        filled -> Kiosk.Orange // solid orange for +
        else -> Kiosk.OrangeSoft // soft orange for −
    } // end of when
    Surface( // tappable round surface
        onClick = onClick, // the action
        enabled = enabled, // can it be tapped?
        shape = CircleShape, // a circle
        color = bg, // its colour
        modifier = Modifier.size(32.dp).semantics { contentDescription = description }, // size + screen-reader label
    ) { // inside
        Box(contentAlignment = Alignment.Center) { // centre the sign
            Text( // the sign
                sign, // "+" or "−"
                color = when { !enabled -> Kiosk.Muted; filled -> Color.White; else -> Kiosk.Orange }, // matching text colour
                style = MaterialTheme.typography.titleMedium, // medium size
                fontWeight = FontWeight.Bold, // bold
            ) // end of Text
        } // end of Box
    } // end of Surface
} // end of StepCircle

/** Warm text field with our colours. */
@Composable // draws UI
fun KioskField( // start of KioskField
    value: String, // what's typed
    onChange: (String) -> Unit, // called when they type
    label: String, // label above the text
    modifier: Modifier = Modifier, // extra layout (and test tags)
    placeholder: String = "", // grey hint inside
    password: Boolean = false, // hide the letters?
    keyboard: KeyboardType = KeyboardType.Text, // which keyboard to show
) { // start of body
    OutlinedTextField( // the standard text field, restyled
        value = value, // current text
        onValueChange = onChange, // typing updates it
        label = { Text(label) }, // the label
        placeholder = { if (placeholder.isNotEmpty()) Text(placeholder, color = Kiosk.Muted) }, // the hint
        singleLine = true, // one line only
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None, // dots for passwords
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboard), // keyboard type
        shape = RoundedCornerShape(14.dp), // rounded
        colors = OutlinedTextFieldDefaults.colors( // our colours
            focusedBorderColor = Kiosk.Orange, // orange border while typing
            unfocusedBorderColor = Kiosk.Line, // soft border otherwise
            focusedLabelColor = Kiosk.Orange, // orange label while typing
            cursorColor = Kiosk.Orange, // orange cursor
            focusedContainerColor = Kiosk.Card, // white inside
            unfocusedContainerColor = Kiosk.Card, // white inside
        ), // end of colours
        modifier = modifier.fillMaxWidth(), // full width
    ) // end of OutlinedTextField
} // end of KioskField

/** Friendly message when a list is empty. */
@Composable // draws UI
fun EmptyState(emoji: String, title: String, line: String, modifier: Modifier = Modifier) { // start of EmptyState
    Column( // stack emoji, title and line
        modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 24.dp), // roomy
        horizontalAlignment = Alignment.CenterHorizontally, // centred
    ) { // inside
        Text(emoji, style = MaterialTheme.typography.headlineLarge) // big emoji
        Spacer(Modifier.height(10.dp)) // gap
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) // title
        Spacer(Modifier.height(4.dp)) // gap
        Text(line, style = MaterialTheme.typography.bodyMedium, color = Kiosk.Muted, textAlign = TextAlign.Center) // explanation
    } // end of Column
} // end of EmptyState

/** Little banner that slides in from the top for errors (dark) or good news (green). */
@Composable // draws UI
fun Banner(message: String?, isError: Boolean, onDismiss: () -> Unit) { // start of Banner
    AnimatedVisibility( // animate in/out
        visible = message != null, // show only when there's a message
        enter = slideInVertically { -it } + fadeIn(), // slide down + fade in
        exit = slideOutVertically { -it } + fadeOut(), // slide up + fade out
    ) { // inside
        Row( // message + OK side by side
            Modifier // layout
                .fillMaxWidth() // full width
                .padding(12.dp) // space around
                .clip(RoundedCornerShape(14.dp)) // rounded
                .background(if (isError) Kiosk.Ink else Kiosk.Green) // dark for errors, green for good news
                .clickable(onClick = onDismiss) // tap to close
                .padding(horizontal = 16.dp, vertical = 12.dp), // inner spacing
            verticalAlignment = Alignment.CenterVertically, // centred
            horizontalArrangement = Arrangement.SpaceBetween, // text left, OK right
        ) { // inside the row
            Text(message.orEmpty(), color = Color.White, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f)) // the message
            Text( // the OK label
                "OK", // text
                color = if (isError) Kiosk.OrangeSoft else Color.White, // colour
                style = MaterialTheme.typography.labelMedium, // small bold
                modifier = Modifier.padding(start = 12.dp), // gap from the message
            ) // end of Text
        } // end of Row
    } // end of AnimatedVisibility
} // end of Banner

/** Round initials avatar used in staff and guest lists: "Kemi Okon" -> "KO". */
@Composable // draws UI
fun Initials(name: String, modifier: Modifier = Modifier) { // start of Initials
    val letters = name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() } // first letters of 2 words
    Box( // the circle
        modifier.size(40.dp).clip(CircleShape).background(Kiosk.OrangeSoft), // 40dp soft circle
        contentAlignment = Alignment.Center, // centre the letters
    ) { Text(letters, color = Kiosk.Orange, style = MaterialTheme.typography.labelLarge) } // the letters
} // end of Initials

/** A tab strip (used for New / Being handled / Resolved). The chosen tab turns white. */
@Composable // draws UI
fun KioskTabs(tabs: List<String>, selected: Int, onSelect: (Int) -> Unit) { // start of KioskTabs
    Row( // the strip
        Modifier // layout
            .fillMaxWidth() // full width
            .padding(horizontal = 16.dp) // side margins
            .clip(RoundedCornerShape(14.dp)) // rounded
            .background(Kiosk.OrangeSoft.copy(alpha = 0.6f)) // soft orange track
            .padding(4.dp), // inner spacing
    ) { // inside
        tabs.forEachIndexed { i, label -> // one tab per label
            val active = i == selected // is this the chosen one?
            val bg by animateColorAsState(if (active) Kiosk.Card else Color.Transparent, label = "tab") // fade to white when chosen
            Box( // the tab
                Modifier // layout
                    .weight(1f) // equal widths
                    .clip(RoundedCornerShape(10.dp)) // rounded
                    .background(bg) // white or clear
                    .clickable(role = Role.Tab) { onSelect(i) } // tap to choose
                    .padding(vertical = 10.dp), // height
                contentAlignment = Alignment.Center, // centre the text
            ) { // inside
                Text( // the label
                    label, // e.g. "New (2)"
                    style = MaterialTheme.typography.labelMedium, // small bold
                    color = if (active) Kiosk.Orange else Kiosk.Muted, // orange when chosen
                    maxLines = 1, // never wrap
                ) // end of Text
            } // end of Box
        } // end of forEach
    } // end of Row
} // end of KioskTabs

/** Small heading inside a menu list: "Food · 66" or "Drinks · 56". */
@Composable // draws UI
fun MenuSectionHeader(title: String, count: Int) { // start of MenuSectionHeader
    Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) { // title + count side by side
        Text(title, style = MaterialTheme.typography.titleMedium) // "Food"
        Spacer(Modifier.width(8.dp)) // gap
        Text("$count", style = MaterialTheme.typography.labelMedium, color = Kiosk.Muted) // how many
    } // end of Row
} // end of MenuSectionHeader

/** Little amber "18+" chip next to drinks that contain alcohol. */
@Composable // draws UI
fun AlcoholBadge() { // start of AlcoholBadge
    Box( // the chip
        Modifier.padding(start = 8.dp).clip(RoundedCornerShape(50)).background(Kiosk.AmberSoft).padding(horizontal = 8.dp, vertical = 2.dp), // soft amber pill
    ) { Text("18+", style = MaterialTheme.typography.labelSmall, color = Kiosk.Amber) } // the label
} // end of AlcoholBadge

/** v1.3: helpers to move between the server's "2027-02-14" text and the calendar's milliseconds. Kept apart so tests can check them. */
object DateText { // no state, just conversions
    private val FRIENDLY = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH) // "Sun, 14 Feb 2027"
    fun toMillis(iso: String): Long? = runCatching { LocalDate.parse(iso).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull() // "2027-02-14" -> UTC midnight, or null
    fun fromMillis(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toString() // calendar pick -> "2027-02-14"
    fun friendly(iso: String): String = runCatching { LocalDate.parse(iso).format(FRIENDLY) }.getOrDefault(iso) // "2027-02-14" -> "Sun, 14 Feb 2027"
} // end of DateText

/**
 * v1.3: a date box that opens a real calendar instead of making people type "2027-02-14".
 * value / onChange use the server's yyyy-MM-dd text; the box shows a friendly date.
 */
@OptIn(ExperimentalMaterial3Api::class) // Material 3 still marks the date picker experimental
@Composable // draws UI
fun DateField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier) { // start of DateField
    var open by remember { mutableStateOf(false) } // is the calendar showing?
    Box(modifier.fillMaxWidth()) { // the box plus a tap area on top
        OutlinedTextField( // looks like our other boxes, but you can't type in it
            value = if (value.isBlank()) "" else DateText.friendly(value), // "Sun, 14 Feb 2027", or empty
            onValueChange = {}, // typing is off; the calendar sets it
            readOnly = true, // no keyboard
            label = { Text(label) }, // the label
            placeholder = { Text("Tap to pick a day", color = Kiosk.Muted) }, // the hint
            trailingIcon = { Icon(Icons.Filled.DateRange, contentDescription = null, tint = Kiosk.Orange) }, // calendar icon
            singleLine = true, // one line
            shape = RoundedCornerShape(14.dp), // rounded like the others
            colors = OutlinedTextFieldDefaults.colors( // our colours
                focusedBorderColor = Kiosk.Orange, unfocusedBorderColor = Kiosk.Line, // borders
                focusedLabelColor = Kiosk.Orange, cursorColor = Kiosk.Orange, // label + cursor
                focusedContainerColor = Kiosk.Card, unfocusedContainerColor = Kiosk.Card, // white inside
            ), // end of colours
            modifier = Modifier.fillMaxWidth(), // full width
        ) // end of OutlinedTextField
        Box( // a see-through layer that catches the tap (a read-only box would swallow it)
            Modifier.matchParentSize().clip(RoundedCornerShape(14.dp)) // same size and shape as the box
                .clickable(role = Role.Button) { open = true } // open the calendar
                .semantics { contentDescription = "$label: pick a date" }, // a clear name for tests and screen readers
        ) // end of tap layer
    } // end of Box
    if (open) { // the calendar pop-up
        val state = rememberDatePickerState(initialSelectedDateMillis = DateText.toMillis(value)) // starts on the current value, if any
        val colors = DatePickerDefaults.colors( // cream, orange and charcoal like the rest of the app
            containerColor = Kiosk.Cream, // background
            titleContentColor = Kiosk.Muted, headlineContentColor = Kiosk.Ink, // top texts
            selectedDayContainerColor = Kiosk.Orange, selectedDayContentColor = Color.White, // the picked day
            todayDateBorderColor = Kiosk.Orange, todayContentColor = Kiosk.Orange, // today
            selectedYearContainerColor = Kiosk.Orange, selectedYearContentColor = Color.White, // the picked year
        ) // end of colours
        DatePickerDialog( // the pop-up around the calendar
            onDismissRequest = { open = false }, // tap outside: close, keep the old date
            confirmButton = { // OK
                TextButton(onClick = { state.selectedDateMillis?.let { onChange(DateText.fromMillis(it)) }; open = false }) { // save the picked day
                    Text("OK", color = Kiosk.Orange, fontWeight = FontWeight.SemiBold) // label
                } // end of TextButton
            }, // end of confirm
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel", color = Kiosk.Muted) } }, // Cancel
            colors = colors, // our colours
        ) { DatePicker(state = state, colors = colors) } // the month grid (you can also switch to typing with the pencil)
    } // end of if
} // end of DateField

/** v1.3: the shared "are you sure?" box for deletes, suspensions and role changes. */
@Composable // draws UI
fun ConfirmDialog(title: String, body: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, danger: Boolean = true) { // start of ConfirmDialog
    AlertDialog( // the pop-up
        onDismissRequest = onDismiss, // tap outside = no
        containerColor = Kiosk.Cream, // cream background
        title = { Text(title, style = MaterialTheme.typography.titleLarge) }, // the question
        text = { Text(body, color = Kiosk.Muted) }, // what will happen, in plain words
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirm, color = if (danger) Kiosk.Red else Kiosk.Orange, fontWeight = FontWeight.SemiBold) } }, // yes
        dismissButton = { TextButton(onClick = onDismiss) { Text("Keep it", color = Kiosk.Muted) } }, // no
    ) // end of AlertDialog
} // end of ConfirmDialog

/** v1.3: small chip that shows a complaint is waiting (red) or was sorted (green). */
@Composable // draws UI
fun ComplaintPill(open: Boolean, modifier: Modifier = Modifier) { // start of ComplaintPill
    Text( // the chip
        if (open) "Complaint" else "Sorted", // which word
        modifier.clip(RoundedCornerShape(50)).background(if (open) Kiosk.RedSoft else Kiosk.GreenSoft).padding(horizontal = 10.dp, vertical = 4.dp), // pill shape
        color = if (open) Kiosk.Red else Kiosk.Green, // text colour
        style = MaterialTheme.typography.labelSmall, // small text
    ) // end of Text
} // end of ComplaintPill

/** v1.3: a small text link used for row actions like "Remove" or "Suspend". */
@Composable // draws UI
fun RowAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, danger: Boolean = false) { // start of RowAction
    Text( // the link
        text, // e.g. "Remove"
        style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, // small and firm
        color = if (danger) Kiosk.Red else Kiosk.Orange, // red for destructive, orange otherwise
        modifier = modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 6.dp, vertical = 4.dp), // easy to tap
    ) // end of Text
} // end of RowAction

