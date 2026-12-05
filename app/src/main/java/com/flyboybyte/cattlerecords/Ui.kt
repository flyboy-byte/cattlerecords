package com.flyboybyte.cattlerecords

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
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

// High contrast, big targets: used outdoors by someone who doesn't want to hunt.
val Green = Color(0xFF1F4D2B)
val Paper = Color(0xFFF1EFE8)
val Ink = Color(0xFF161616)
val Soft = Color(0xFF55594F)
val Line = Color(0xFFD8D5CA)
val TagYellow = Color(0xFFFFD23F)
val WarnColor = Color(0xFFFFE08A)
val InfoColor = Color(0xFFD7EAD9)
val Danger = Color(0xFF9B1C1C)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    // Every slot Material might use is set, so no default purple shows through.
    val colors = lightColorScheme(
        primary = Green, onPrimary = Color.White, primaryContainer = InfoColor, onPrimaryContainer = Ink,
        secondary = Green, onSecondary = Color.White, secondaryContainer = InfoColor, onSecondaryContainer = Ink,
        tertiary = Green, background = Paper, onBackground = Ink, surface = Paper, onSurface = Ink,
        surfaceVariant = Color.White, onSurfaceVariant = Soft, outline = Soft, outlineVariant = Line,
        surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color.White,
        surfaceContainerHigh = Color.White, surfaceContainerHighest = Color.White,
    )
    MaterialTheme(colorScheme = colors) { Surface(Modifier.fillMaxSize(), content = content) }
}

private val nice = DateTimeFormatter.ofPattern("MMM d, yyyy")
fun nice(date: LocalDate): String = date.format(nice)
fun nice(iso: String): String = runCatching { nice(LocalDate.parse(iso)) }.getOrDefault(iso)

private val tabs = listOf(
    Triple("home", "Home", R.drawable.tab_home),
    Triple("find", "Cows", R.drawable.tab_cows),
    Triple("milk", "Milk", R.drawable.tab_milk),
    Triple("bull", "Bull", R.drawable.tab_bull),
    Triple("expenses", "Money", R.drawable.tab_money),
)

/** Lets a Page switch tabs without every screen passing it along. */
val LocalTab = staticCompositionLocalOf<(String) -> Unit> { {} }

/** A green title bar, a scrolling body, and the tab bar on the five main screens. */
@Composable
fun Page(title: String, back: (() -> Unit)? = null, tab: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val switch = LocalTab.current
    Column(Modifier.fillMaxSize().imePadding()) {
        Row(
            Modifier.fillMaxWidth().background(Green).statusBarsPadding().heightIn(min = 68.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (back != null && tab == null) {
                TextButton(onClick = back, Modifier.heightIn(min = 56.dp)) {
                    Text("‹ Back", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
            }
            Text(
                title, Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold,
            )
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .then(if (tab == null) Modifier.navigationBarsPadding() else Modifier).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
        if (tab != null) {
            NavigationBar(containerColor = Color.White) {
                tabs.forEach { (route, label, icon) ->
                    NavigationBarItem(
                        selected = tab == route,
                        onClick = { switch(route) },
                        icon = { Icon(painterResource(icon), contentDescription = null) },
                        label = { Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1) },
                    )
                }
            }
        }
    }
}

@Composable
fun Heading(text: String) = Text(text, Modifier.padding(top = 8.dp), color = Soft, fontSize = 18.sp, fontWeight = FontWeight.Bold)

@Composable
fun Body(text: String) = Text(text, fontSize = 18.sp)

@Composable
fun BigButton(
    text: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    primary: Boolean = false,
    color: Color = Green,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = if (primary) 72.dp else 64.dp),
        shape = RoundedCornerShape(16.dp),
        border = if (primary) null else BorderStroke(1.dp, Line),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (primary) color else Color.White,
            contentColor = if (primary) Color.White else color,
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
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White)
            .toggleable(checked, role = Role.Switch, onValueChange = onChange).heightIn(min = 64.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f), fontSize = 19.sp)
        Switch(checked, null)
    }
}

/** The tag number drawn like the ear tag it is. */
@Composable
fun EarTag(text: String, big: Boolean = false) {
    Box(
        Modifier.widthIn(min = if (big) 112.dp else 80.dp, max = 160.dp)
            .background(TagYellow, RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 22.dp, bottomEnd = 22.dp))
            .padding(horizontal = 10.dp, vertical = if (big) 18.dp else 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Ink, fontSize = if (big) 32.sp else 22.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center) }
}

@Composable
fun Banner(text: String, color: Color) {
    Surface(Modifier.fillMaxWidth(), color = color, shape = RoundedCornerShape(10.dp)) {
        Text(text, Modifier.padding(14.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

/** So every row can say which cow an animal came from. */
val LocalHerd = staticCompositionLocalOf { Herd() }

@Composable
fun AnimalRow(animal: Animal, extra: String = "", onClick: () -> Unit) {
    val status = if (animal.status == Status.HERE) "" else animal.status.name.lowercase()
    val kind = if (animal.milk) "Milk " + animal.type.lowercase() else animal.type
    Card(onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White, contentColor = Ink)) {
        Row(Modifier.heightIn(min = 80.dp).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            EarTag(animal.label)
            Column(Modifier.padding(start = 14.dp)) {
                Text(listOf(animal.name, kind, status).filter { it.isNotBlank() }.joinToString(" · "), fontSize = 19.sp, fontWeight = FontWeight.Bold)
                LocalHerd.current.mother(animal)?.let { Text("From cow ${it.asMother}", color = Soft, fontSize = 17.sp) }
                if (extra.isNotBlank()) Text(extra, color = Green, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit, number: Boolean = false, lines: Int = 1) {
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(),
        label = { Text(label) },
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Color.White, unfocusedContainerColor = Color.White, unfocusedBorderColor = Line,
        ),
        singleLine = lines == 1,
        minLines = lines,
        textStyle = LocalTextStyle.current.copy(fontSize = 20.sp),
        keyboardOptions = KeyboardOptions(
            keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text,
            capitalization = KeyboardCapitalization.Sentences,
        ),
    )
}

/** Dates can't be in the future. An empty value means "not known". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, value: String, onChange: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).clickable { open = true }
            .heightIn(min = 64.dp).padding(horizontal = 16.dp),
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

/** One history line with a remove button. */
@Composable
fun HistoryCard(title: String, vararg lines: String, onRemove: () -> Unit) {
    Surface(color = Color.White, shape = RoundedCornerShape(16.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                lines.filter { it.isNotBlank() }.forEach { Text(it, color = Soft, fontSize = 17.sp) }
            }
            TextButton(onClick = onRemove, Modifier.heightIn(min = 56.dp)) { Text("✕", color = Soft, fontSize = 20.sp) }
        }
    }
}
