package com.flyboybyte.cattlerecords

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

// The record book's own versions of the things Android would otherwise draw its way. See docs/DESIGN.md;
// DesignTest fails the build if the stock ones come back.

/** The card every pop-up is drawn on. */
@Composable
fun Popup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(color = Paper, shape = Square, border = BorderStroke(2.dp, Ink)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            DoubleRule()
            content()
        }
    }
}

/** Are you sure? */
@Composable
fun Confirm(question: String, yes: String, onNo: () -> Unit, onYes: () -> Unit) {
    Dialog(onDismissRequest = onNo) {
        Popup("Are you sure?") {
            Body(question)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("Cancel", Modifier.weight(1f)) { onNo() }
                BigButton(yes, Modifier.weight(1f), primary = true) { onYes() }
            }
        }
    }
}

/** A square box with a tick. The row around it does the tapping. */
@Composable
fun TickBox(on: Boolean, enabled: Boolean = true) {
    val ink = if (enabled) Ink else Line
    Box(
        Modifier.size(34.dp).background(if (on) ink else Paper, Square).border(2.dp, ink, Square),
        contentAlignment = Alignment.Center,
    ) { if (on) Text("✓", color = Paper, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
}

/** A small sign to tap, such as ✕. */
@Composable
fun Mark(sign: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.clickable(role = Role.Button, onClick = onClick).sizeIn(minWidth = 56.dp, minHeight = 56.dp), contentAlignment = Alignment.Center) {
        Text(sign, color = Soft, fontSize = 22.sp)
    }
}

/** Words to tap, for the thing most people never need. */
@Composable
fun Link(text: String, onClick: () -> Unit) {
    Text(
        text, Modifier.clickable(role = Role.Button, onClick = onClick).heightIn(min = 56.dp).padding(vertical = 14.dp),
        fontSize = 18.sp, textDecoration = TextDecoration.Underline,
    )
}

private val MONTH = DateTimeFormatter.ofPattern("MMMM yyyy")

/** One month ruled like a calendar page. [day] draws what goes in each square. */
@Composable
fun MonthGrid(month: YearMonth, day: @Composable (Int) -> Unit) {
    Column {
        Row { "SMTWTFS".forEach { Text("$it", Modifier.weight(1f), textAlign = TextAlign.Center, color = Red, fontSize = 15.sp) } }
        val lead = month.atDay(1).dayOfWeek.value % 7
        (List(lead) { 0 } + (1..month.lengthOfMonth())).chunked(7).forEach { week ->
            Row {
                week.forEach { n -> Box(Modifier.weight(1f).height(44.dp).padding(2.dp)) { if (n > 0) day(n) } }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Pick a day that has happened. Tapping the day is the answer. */
@Composable
fun DatePick(value: String, onCancel: () -> Unit, onPick: (String) -> Unit) {
    val today = LocalDate.now()
    val chosen = runCatching { LocalDate.parse(value) }.getOrNull()
    var shown by rememberSaveable { mutableStateOf(YearMonth.from(chosen ?: today).toString()) }
    val month = YearMonth.parse(shown)
    fun go(to: YearMonth) {
        shown = minOf(to, YearMonth.from(today)).toString()
    }
    Dialog(onDismissRequest = onCancel) {
        Popup("Pick a date") {
            // Years too: a cow may have been born long ago.
            listOf(12L to month.year.toString(), 1L to month.format(MONTH).substringBefore(' ')).forEach { (step, words) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val unit = if (step == 12L) "year" else "month"
                    BigButton("‹", Modifier.width(64.dp).testTag("back-$unit")) { go(month.minusMonths(step)) }
                    Text(words, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    BigButton("›", Modifier.width(64.dp).testTag("on-$unit")) { go(month.plusMonths(step)) }
                }
            }
            MonthGrid(month) { n ->
                val date = month.atDay(n)
                val past = !date.isAfter(today)
                Box(
                    Modifier.fillMaxSize().background(if (date == chosen) Ink else Paper, Square)
                        .border(if (date == today) 3.dp else 1.dp, if (date == today) Red else Line, Square)
                        .testTag("day-$date").clickable(enabled = past) { onPick(date.toString()) },
                    contentAlignment = Alignment.Center,
                ) { Text("$n", fontSize = 17.sp, color = if (date == chosen) Paper else if (past) Ink else Line) }
            }
            BigButton("Cancel") { onCancel() }
        }
    }
}

/** Turn the book back a year, or forward again. A null arrow has nowhere to go. */
@Composable
fun YearTurner(words: String, earlier: (() -> Unit)?, later: (() -> Unit)?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(64.dp)) { if (earlier != null) BigButton("‹", Modifier.fillMaxWidth().testTag("year-back"), onClick = earlier) }
        Text(words, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Box(Modifier.width(64.dp)) { if (later != null) BigButton("›", Modifier.fillMaxWidth().testTag("year-on"), onClick = later) }
    }
}

/** A ruled table. The first column says what the row is; the rest line up on the right. */
@Composable
fun Table(head: List<String>, rows: List<List<String>>) = Column {
    @Composable
    fun Cells(cells: List<String>, isHead: Boolean) = Row(
        Modifier.fillMaxWidth().padding(vertical = if (isHead) 4.dp else 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        cells.forEachIndexed { i, words ->
            Text(
                words, Modifier.weight(if (i == 0) 1.4f else 1f), color = if (isHead) Red else Ink, fontWeight = FontWeight.Bold,
                fontSize = if (isHead) 15.sp else 18.sp, textAlign = if (i == 0) TextAlign.Start else TextAlign.End,
            )
        }
    }
    Cells(head, true)
    HorizontalDivider(thickness = 2.dp, color = Ink)
    rows.forEach {
        Cells(it, false)
        Rule()
    }
}

/** The ear tag shapes, each shown on a few tags. */
@Composable
fun TagShapes(picked: String, onPick: (String) -> Unit) {
    TAG_SHAPES.forEach { name ->
        val on = name == picked
        Row(
            Modifier.fillMaxWidth().border(if (on) 4.dp else 1.dp, Ink, Square).semantics { selected = on }
                .clickable(role = Role.RadioButton) { onPick(name) }.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("Yellow", "Red", "Blue").forEach { EarTag("12", it, style = name) }
            Text(if (on) "✓ $name" else name, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** Each color scheme as a little page of itself. */
@Composable
fun Themes(picked: String, onPick: (String) -> Unit) {
    PALETTES.entries.chunked(2).forEach { line ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            line.forEach { (name, p) ->
                val on = name == picked
                Column(
                    Modifier.weight(1f).background(p.paper, Square).border(if (on) 4.dp else 1.dp, p.ink, Square)
                        .semantics { selected = on }.clickable(role = Role.RadioButton) { onPick(name) }.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(if (on) "✓ $name" else name, color = p.ink, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Box(Modifier.fillMaxWidth().height(2.dp).background(p.line))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(p.ink, p.accent, p.info).forEach { Box(Modifier.size(20.dp).background(it, Square).border(1.dp, p.ink, Square)) }
                    }
                }
            }
        }
    }
}
