package com.flyboybyte.cattlerecords

import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

// The record book: warm paper, ink, ruled lines. Text is kept dark and heavy so it still reads outdoors.
val Paper: Color get() = Settings.palette.paper
val Ink: Color get() = Settings.palette.ink
val Soft: Color get() = Settings.palette.soft
val Line: Color get() = Settings.palette.line
val Red: Color get() = Settings.palette.accent
val TagYellow = Color(0xFFE9B949)
val WarnColor = Color(0xFFF6E2A8)
val InfoColor: Color get() = Settings.palette.info
val Danger = Color(0xFFA02818)
val Square = RoundedCornerShape(4.dp)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    // Every slot Material might use is set, so no default purple shows through.
    val colors = lightColorScheme(
        primary = Ink, onPrimary = Paper, primaryContainer = InfoColor, onPrimaryContainer = Ink,
        secondary = Ink, onSecondary = Paper, secondaryContainer = TagYellow, onSecondaryContainer = Ink,
        tertiary = Red, background = Paper, onBackground = Ink, surface = Paper, onSurface = Ink,
        surfaceVariant = Paper, onSurfaceVariant = Soft, outline = Ink, outlineVariant = Line,
        surfaceContainerLowest = Paper, surfaceContainerLow = Paper, surfaceContainer = Paper,
        surfaceContainerHigh = Paper, surfaceContainerHighest = Paper,
    )
    val base = Typography()
    fun TextStyle.serif() = copy(fontFamily = FontFamily.Serif)
    val type = Typography(
        displayLarge = base.displayLarge.serif(), headlineLarge = base.headlineLarge.serif(),
        headlineMedium = base.headlineMedium.serif(), titleLarge = base.titleLarge.serif(),
        titleMedium = base.titleMedium.serif(), bodyLarge = base.bodyLarge.serif(), bodyMedium = base.bodyMedium.serif(),
        labelLarge = base.labelLarge.serif(), labelMedium = base.labelMedium.serif(), bodySmall = base.bodySmall.serif(),
    )
    val density = LocalDensity.current
    val text = if (Settings.bigText) Density(density.density, density.fontScale * 1.15f) else density
    CompositionLocalProvider(LocalDensity provides text) {
        MaterialTheme(colorScheme = colors, typography = type) { Surface(Modifier.fillMaxSize(), content = content) }
    }
}

/** A plain ruled line, and the double rule under a page title. */
@Composable
fun Rule() = HorizontalDivider(thickness = 1.dp, color = Line)

@Composable
fun DoubleRule() = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    HorizontalDivider(thickness = 1.dp, color = Soft)
    HorizontalDivider(thickness = 1.dp, color = Soft)
}

private val nice = DateTimeFormatter.ofPattern("MMM d, yyyy")
fun nice(date: LocalDate): String = date.format(nice)
fun nice(iso: String): String = runCatching { nice(LocalDate.parse(iso)) }.getOrDefault(iso)

/** A big title over a double rule and a scrolling body. */
@Composable
fun Page(
    title: String,
    back: (() -> Unit)? = null,
    /** Stays put above the keyboard: the Save button. */
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
    /** Up beside the title: adding cows. */
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 18.dp, end = 18.dp, top = 8.dp)) {
            if (back != null) {
                Text(
                    "‹ Back",
                    Modifier.clickable(onClick = back).padding(top = 8.dp, bottom = 8.dp, end = 32.dp),
                    fontSize = 21.sp, fontWeight = FontWeight.Bold,
                )
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold)
                action?.invoke()
            }
            DoubleRule()
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .then(if (bottom == null) Modifier.navigationBarsPadding() else Modifier).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
        if (bottom != null) {
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                content = bottom,
            )
        }
    }
}

@Composable
fun Heading(text: String) = Text(
    text.uppercase(), Modifier.padding(top = 10.dp),
    color = Red, fontSize = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
)

@Composable
fun Body(text: String) = Text(text, fontSize = 19.sp)

@Composable
fun BigButton(
    text: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    primary: Boolean = false,
    color: Color = Ink,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = if (primary) 72.dp else 64.dp),
        shape = Square,
        border = BorderStroke(2.dp, color),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (primary) color else Paper,
            contentColor = if (primary) Paper else color,
        ),
    ) { Text(text, fontSize = if (primary) 22.sp else 19.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
}

/** Side-by-side choices; the picked one is solid green. */
@Composable
fun Choices(options: List<String>, picked: String, onPick: (String) -> Unit) {
    options.chunked(3).forEach { line ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            line.forEach { o -> BigButton(o, Modifier.weight(1f).height(72.dp), primary = o == picked) { onPick(o) } }
            repeat(3 - line.size) { if (options.size > 3) Spacer(Modifier.weight(1f)) }
        }
    }
}

/** A yes/no as one big tappable row. */
@Composable
fun Check(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Column {
        Row(
            Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange).heightIn(min = 64.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text, Modifier.weight(1f), fontSize = 20.sp)
            Switch(checked, null)
        }
        Rule()
    }
}

private val TAG_PAINT = mapOf(
    "Yellow" to Color(0xFFE9B949), "Orange" to Color(0xFFE07B2C), "Red" to Color(0xFFA8392B), "Pink" to Color(0xFFE9A0B0),
    "Purple" to Color(0xFF6D4C86), "Blue" to Color(0xFF3D6D9E), "Green" to Color(0xFF4F7D40), "White" to Color(0xFFFFFFFF),
    "Black" to Color(0xFF141414), "Brown" to Color(0xFF6E4A2A),
)
private val DARK_TAGS = setOf("Red", "Purple", "Blue", "Green", "Black", "Brown")

fun tagPaint(color: String) = TAG_PAINT[color] ?: TagYellow
fun tagInk(color: String) = if (color in DARK_TAGS) Color.White else Ink

/** The tag number drawn like the ear tag it is, in the tag's real color. */
@Composable
fun EarTag(text: String, color: String = "Yellow", big: Boolean = false, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(topStart = 9.dp, topEnd = 9.dp, bottomStart = if (big) 40.dp else 22.dp, bottomEnd = if (big) 40.dp else 22.dp)
    Column(
        modifier.widthIn(min = if (big) 108.dp else 68.dp, max = 160.dp).heightIn(min = if (big) 100.dp else 54.dp)
            .background(tagPaint(color), shape).border(2.dp, Ink, shape).padding(horizontal = 8.dp, vertical = 4.dp)
            .semantics(mergeDescendants = true) { contentDescription = "$color tag $text" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(if (big) 14.dp else 8.dp).background(Paper, CircleShape).border(2.dp, Ink, CircleShape))
        Text(
            text, color = tagInk(color), fontFamily = FontFamily.SansSerif, fontSize = if (big) 36.sp else 21.sp,
            fontWeight = FontWeight.Black, textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun Banner(text: String, color: Color) {
    Surface(Modifier.fillMaxWidth(), color = color, shape = Square, border = BorderStroke(1.dp, Line)) {
        Text(text, Modifier.padding(14.dp), fontSize = 19.sp, fontWeight = FontWeight.Bold)
    }
}

/** A rubber stamp: for the one thing he must not miss. */
@Composable
fun Stamp(text: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).rotate(-1f).border(3.dp, Danger, Square).padding(14.dp)) {
        Text(
            text.uppercase(), Modifier.fillMaxWidth(), color = Danger, fontSize = 20.sp,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        )
    }
}

/** One ruled line in the book: tag, what, and an arrow. */
@Composable
fun LedgerRow(tag: String, title: String, lines: List<String>, urgent: Boolean = false, color: String = "Yellow", onClick: () -> Unit) {
    Column {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 80.dp).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EarTag(tag, color)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(title, color = if (urgent) Danger else Ink, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                lines.filter { it.isNotBlank() }.forEach { Text(it, color = Soft, fontSize = 18.sp) }
            }
            Text("›", color = Soft, fontSize = 28.sp)
        }
        Rule()
    }
}

@Composable
fun AnimalRow(animal: Animal, extra: String = "", onClick: () -> Unit) {
    val status = if (animal.status == Status.HERE) "" else animal.status.name.lowercase()
    val kind = if (animal.milk) "Milk " + animal.type.lowercase() else animal.type
    val mother = LocalHerd.current.let { h -> h.mother(animal)?.let { "From cow ${h.nameOf(it)}" } }.orEmpty()
    LedgerRow(
        animal.label, listOf(if (animal.named) animal.tag else animal.name, kind, status).filter { it.isNotBlank() }.joinToString(" · "),
        listOf(mother, extra), color = animal.color, onClick = onClick,
    )
}

/** So every row can say which cow an animal came from. */
val LocalHerd = staticCompositionLocalOf { Herd() }

/**
 * A text box that drives the keyboard: Next moves down, Done runs [onDone], and the box can open
 * the keyboard by itself.
 */
@Composable
fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    number: Boolean = false,
    lines: Int = 1,
    digits: Boolean = false,
    autoFocus: Boolean = false,
    onDone: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val focus = remember { FocusRequester() }
    val manager = LocalFocusManager.current
    if (autoFocus) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth().focusRequester(focus),
        label = { Text(label) },
        shape = Square,
        colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Soft, focusedBorderColor = Ink),
        singleLine = lines == 1,
        minLines = lines,
        textStyle = LocalTextStyle.current.copy(fontSize = 22.sp),
        trailingIcon = trailing,
        keyboardOptions = KeyboardOptions(
            keyboardType = when {
                digits -> KeyboardType.Number
                number -> KeyboardType.Decimal
                else -> KeyboardType.Text
            },
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = when {
                lines > 1 -> ImeAction.Default
                onDone != null -> ImeAction.Done
                else -> ImeAction.Next
            },
        ),
        keyboardActions = KeyboardActions(
            onNext = { manager.moveFocus(FocusDirection.Down) },
            onDone = {
                if (onDone != null) onDone() else manager.clearFocus()
            },
        ),
    )
}

/** Tags are nearly always numbers, so the number pad comes up; ABC switches for the odd lettered one. */
@Composable
fun TagField(label: String, value: String, onChange: (String) -> Unit, autoFocus: Boolean = false, onDone: (() -> Unit)? = null) {
    var letters by rememberSaveable { mutableStateOf(value.any { !it.isDigit() }) }
    Field(label, value, onChange, digits = !letters, autoFocus = autoFocus, onDone = onDone) {
        TextButton(onClick = { letters = !letters }) { Text(if (letters) "123" else "ABC", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
    }
}

/** Dates can't be in the future. An empty value means "not known". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, value: String, onChange: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().border(1.dp, Soft, Square).clickable { open = true }.heightIn(min = 64.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), color = Soft, fontSize = 18.sp)
        Text(if (value.isBlank()) "Not set  ›" else nice(value) + "  ›", fontSize = 19.sp, fontWeight = FontWeight.Bold)
    }
    if (!open) return
    fun millis(d: LocalDate) = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val latest = millis(LocalDate.now())
    val state = rememberDatePickerState(
        initialSelectedDateMillis = value.ifBlank { null }?.let { millis(LocalDate.parse(it)) },
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= latest
        },
    )
    DatePickerDialog(
        onDismissRequest = { open = false },
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let {
                    onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString())
                }
                open = false
            }) { Text("OK", fontSize = 20.sp) }
        },
        dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel", fontSize = 20.sp) } },
    ) { DatePicker(state) }
}

@Composable
fun Confirm(question: String, yes: String, onNo: () -> Unit, onYes: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNo,
        text = { Text(question, fontSize = 20.sp) },
        confirmButton = { TextButton(onClick = onYes) { Text(yes, fontSize = 20.sp) } },
        dismissButton = { TextButton(onClick = onNo) { Text("Cancel", fontSize = 20.sp) } },
    )
}

/** One history entry, date in the margin like a ledger. */
@Composable
fun HistoryCard(title: String, date: String, detail: String = "", onRemove: () -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (date.isNotBlank()) Text(date, Modifier.width(80.dp), color = Soft, fontSize = 17.sp)
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                if (detail.isNotBlank()) Text(detail, color = Soft, fontSize = 18.sp)
            }
            TextButton(onClick = onRemove, Modifier.heightIn(min = 56.dp)) { Text("✕", color = Soft, fontSize = 20.sp) }
        }
        Rule()
    }
}

/** "Dec 3", with the year underneath only when it isn't this year. */
fun margin(iso: String): String = runCatching {
    val d = LocalDate.parse(iso)
    d.format(DateTimeFormatter.ofPattern(if (d.year == LocalDate.now().year) "MMM d" else "MMM d\nyyyy"))
}.getOrDefault(iso)

/** The three places, always at the bottom: [here] is "home", "milk" or "more". */
@Composable
fun Tabs(here: String, nav: Nav) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("home" to "Beef cows", "milk" to "Milk cows", "more" to "More").forEach { (route, words) ->
            val on = route == here
            Box(
                Modifier.weight(1f).heightIn(min = 64.dp).testTag("tab-$route")
                    .background(if (on) Ink else Paper, Square).border(2.dp, Ink, Square)
                    .selectable(on, role = Role.Tab) {
                        if (!on) {
                            // Back from a tab always lands on the herd, never walks through old tabs.
                            nav.home()
                            if (route != "home") nav.go(route)
                        }
                    }.padding(horizontal = 4.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(words, color = if (on) Paper else Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
        }
    }
}

/** The small button beside a title. */
@Composable
fun AddButton(onClick: () -> Unit) = BigButton("+ Add", Modifier.testTag("add"), primary = true, color = Red, onClick = onClick)

/** The heading over one color's cows. */
@Composable
fun ColorStack(color: String, count: Int, shut: Boolean, onClick: () -> Unit) {
    Column(Modifier.testTag("stack-$color")) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).background(InfoColor).heightIn(min = 60.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(30.dp).background(TAG_PAINT[color] ?: Ink, Square).border(2.dp, Ink, Square))
            Text("$color · $count", Modifier.weight(1f).padding(start = 12.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(if (shut) "Show ▸" else "Hide ▾", fontSize = 18.sp, color = Soft)
        }
        HorizontalDivider(thickness = 2.dp, color = Ink)
    }
}
