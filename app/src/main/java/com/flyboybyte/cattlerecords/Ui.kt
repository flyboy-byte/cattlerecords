package com.flyboybyte.cattlerecords

import androidx.compose.foundation.BorderStroke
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
val Paper = Color(0xFFF6F4EE)
val WarnColor = Color(0xFFFFE08A)
val InfoColor = Color(0xFFD7EAD9)
val Danger = Color(0xFF9B1C1C)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val colors = lightColorScheme(
        primary = Green, onPrimary = Color.White, background = Paper, onBackground = Color(0xFF161616),
        surface = Paper, onSurface = Color(0xFF161616),
    )
    MaterialTheme(colorScheme = colors) { Surface(Modifier.fillMaxSize(), content = content) }
}

private val nice = DateTimeFormatter.ofPattern("MMM d, yyyy")
fun nice(date: LocalDate): String = date.format(nice)
fun nice(iso: String): String = runCatching { nice(LocalDate.parse(iso)) }.getOrDefault(iso)

/** A scrolling screen with an optional Back button and a title. */
@Composable
fun Page(title: String, back: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (back != null) TextButton(onClick = back) { Text("‹ Back", fontSize = 20.sp, fontWeight = FontWeight.Bold) }
        Text(title, fontSize = 32.sp, fontWeight = FontWeight.Bold, lineHeight = 38.sp)
        content()
    }
}

@Composable
fun Heading(text: String) = Text(text, Modifier.padding(top = 12.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold)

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
        modifier = modifier.heightIn(min = if (primary) 80.dp else 68.dp),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(3.dp, color),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (primary) color else Color.White,
            contentColor = if (primary) Color.White else color,
        ),
    ) { Text(text, fontSize = if (primary) 22.sp else 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
}

@Composable
fun Banner(text: String, color: Color) {
    Surface(Modifier.fillMaxWidth(), color = color, shape = RoundedCornerShape(10.dp)) {
        Text(text, Modifier.padding(14.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun AnimalRow(animal: Animal, extra: String = "", onClick: () -> Unit) {
    OutlinedCard(onClick, Modifier.fillMaxWidth(), colors = CardDefaults.outlinedCardColors(containerColor = Color.White)) {
        Row(Modifier.heightIn(min = 72.dp).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(animal.label, Modifier.widthIn(min = 72.dp, max = 160.dp).padding(end = 12.dp), fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Column {
                val status = if (animal.status == Status.HERE) "" else animal.status.name.lowercase()
                Body(listOf(animal.name, animal.type, status).filter { it.isNotBlank() }.joinToString(" · "))
                if (extra.isNotBlank()) Text(extra, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit, number: Boolean = false, lines: Int = 1) {
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(),
        label = { Text(label) },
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
    BigButton(label + ": " + if (value.isBlank()) "not set" else nice(value)) { open = true }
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
