package com.flyboybyte.cattlerecords

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/** Milk cows, kept apart from the beef herd, in the same ruled lines: open one for her taps and history. */
@Composable
fun MilkScreen(herd: Herd, nav: Nav) {
    val today = LocalDate.now()
    val cows = herd.animals.filter { it.milk && it.status == Status.HERE }
        .sortedWith(compareBy<Animal> { it.label.lowercase() }.then(byTag))
    val coming = milkDates(herd, today)
    var open by rememberSaveable { mutableStateOf(listOf<String>()) }

    Page("Milk cows", bottom = { Tabs("milk", nav) }, action = { AddButton { nav.go("addmilk") } }) {
        if (cows.isEmpty()) {
            Body("None yet. Add them here, or open a cow, fix her details and turn on Milk cow.")
            return@Page
        }
        val due = cows.count { dueDate(herd.eventsFor(it.id)) != null }
        Text("${cows.size} cows · $due with a due date", color = Soft, fontSize = 20.sp)
        Column {
            Row(Modifier.fillMaxWidth()) {
                Text("MILK COW", Modifier.weight(1f), color = Red, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("CALF DUE", color = Red, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            HorizontalDivider(thickness = 2.dp, color = Ink)
            cows.forEach { cow ->
                MilkCow(herd, cow, coming.filter { it.animal.id == cow.id }, today, cow.id in open, nav) {
                    open = if (cow.id in open) open - cow.id else open + cow.id
                }
            }
        }
    }
}

private fun day(date: LocalDate) = date.format(DateTimeFormatter.ofPattern("MMM d"))
private fun day(iso: String) = margin(iso).replace("\n", " ")

/** Where she is now, in a few words. */
private fun standing(events: List<Event>): String {
    val bred = events.filter { it.kind == Kind.BRED }.maxOfOrNull { it.date }
    if (isDry(events)) return "Dry"
    if (dueDate(events) != null && events.any { it.kind == Kind.PREGNANT && it.date >= bred!! }) return "Pregnant"
    val last = events.firstOrNull { it.kind in listOf(Kind.HEAT, Kind.BRED, Kind.CALVED, Kind.OPEN) } ?: return "Nothing yet"
    val what = when (last.kind) {
        Kind.HEAT -> "In heat"
        Kind.BRED -> "AI'd"
        Kind.OPEN -> "Not pregnant"
        else -> "Calved"
    }
    return "$what ${day(last.date)}"
}

@Composable
private fun MilkCow(
    herd: Herd, cow: Animal, dates: List<MilkDate>, today: LocalDate, isOpen: Boolean, nav: Nav, toggle: () -> Unit,
) {
    val events = herd.eventsFor(cow.id)
    val due = dueDate(events)
    val next = dates.firstOrNull { it.what != "Calf due" }
    Row(
        Modifier.fillMaxWidth().testTag("milk-${cow.label}").background(if (isOpen) InfoColor else Paper)
            .clickable(onClick = toggle).heightIn(min = 72.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (isOpen) "▾" else "▸", Modifier.width(30.dp), fontSize = 24.sp, textAlign = TextAlign.Center)
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(cow.label, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            val tag = if (cow.named && cow.tag.isNotBlank()) "tag ${cow.tag}" else null
            Text(listOfNotNull(standing(events), tag, cow.a2.ifBlank { null }).joinToString(" · "), color = Soft, fontSize = 16.sp)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(due?.let(::day) ?: "—", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = if (due != null && due.isBefore(today)) Danger else Ink)
            next?.let {
                Text("${it.what.lowercase()} ${day(it.date)}", fontSize = 14.sp, color = if (it.date.isBefore(today)) Danger else Soft)
            }
        }
    }
    Rule()
    if (!isOpen) return
    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (dates.any { it.what == "Preg check" && !it.date.isAfter(today) }) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BigButton("Pregnant", Modifier.weight(1f)) { nav.go("log/${cow.id}/PREGNANT") }
                BigButton("Not pregnant", Modifier.weight(1f)) { nav.go("log/${cow.id}/OPEN") }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Heat" to "log/${cow.id}/HEAT", "AI'd" to "log/${cow.id}/BRED", "Calved" to "calf/${cow.id}").forEach { (label, route) ->
                Surface(
                    { nav.go(route) }, Modifier.weight(1f).height(56.dp).testTag("$label-${cow.label}"),
                    color = Ink, contentColor = Paper, shape = Square,
                ) { Box(contentAlignment = Alignment.Center) { Text(label, fontSize = 20.sp, fontWeight = FontWeight.Bold) } }
            }
        }
        Column {
            events.filter { !it.kind.retired }.take(5).forEach { e ->
                Row(Modifier.fillMaxWidth().padding(start = 30.dp, top = 8.dp, bottom = 8.dp)) {
                    Text((if (e.kind == Kind.BRED) "AI'd" else e.kind.past) + if (e.calfTag.isBlank()) "" else " · calf ${e.calfTag}", Modifier.weight(1f), fontSize = 18.sp)
                    Text(day(e.date), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                Rule()
            }
        }
        BigButton("Her page: A2 test, name, notes  ›") { nav.go("animal/${cow.id}") }
    }
}

/** Cow dates: what happened and what is coming. */
@Composable
fun CalendarScreen(herd: Herd, nav: Nav) {
    val today = LocalDate.now()
    Page("Calendar", nav.back) { Calendar(herd, milkDates(herd, today), nav, today) }
}

/** A month at a time: what happened and what is coming. Marked days are listed underneath. */
@Composable
private fun Calendar(herd: Herd, coming: List<MilkDate>, nav: Nav, today: LocalDate) {
    var shown by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    val month = YearMonth.parse(shown)
    val milk = herd.animals.filter { it.milk && it.status == Status.HERE }.associateBy { it.id }
    val happened = herd.events.filter { it.animalId in milk && it.kind in listOf(Kind.HEAT, Kind.BRED, Kind.CALVED) }
        .map { MilkDate(LocalDate.parse(it.date), milk.getValue(it.animalId), it.kind.past) }
    val late = coming.filter { it.date.isBefore(today) }
    val inMonth = (happened + coming.filter { !it.date.isBefore(today) }).filter { YearMonth.from(it.date) == month }.sortedBy { it.date }
    val ahead = coming.filter { !it.date.isBefore(today) && YearMonth.from(it.date) == month }.map { it.date.dayOfMonth }.toSet()
    val past = inMonth.map { it.date.dayOfMonth }.toSet() - ahead

    @Composable
    fun line(d: MilkDate, red: Boolean = false) {
        LedgerRow(d.animal.label, d.what, listOf(day(d.date)), red, d.animal.color) { nav.go("animal/${d.animal.id}") }
    }

    if (late.isNotEmpty()) {
        Heading("Overdue")
        Column { late.forEach { line(it, red = true) } }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        BigButton("‹", Modifier.width(64.dp)) { shown = month.minusMonths(1).toString() }
        Text(
            month.format(DateTimeFormatter.ofPattern("MMMM yyyy")), Modifier.weight(1f),
            textAlign = TextAlign.Center, fontSize = 22.sp, fontWeight = FontWeight.Bold,
        )
        BigButton("›", Modifier.width(64.dp)) { shown = month.plusMonths(1).toString() }
    }
    Column {
        Row { "SMTWTFS".forEach { Text("$it", Modifier.weight(1f), textAlign = TextAlign.Center, color = Red, fontSize = 15.sp) } }
        val lead = month.atDay(1).dayOfWeek.value % 7
        (List(lead) { 0 } + (1..month.lengthOfMonth())).chunked(7).forEach { week ->
            Row {
                week.forEach { n ->
                    val isToday = n > 0 && month.atDay(n) == today
                    Box(
                        Modifier.weight(1f).height(42.dp).padding(2.dp)
                            .background(if (n in ahead) Ink else if (n in past) InfoColor else Paper, Square)
                            .border(if (isToday) 3.dp else 0.dp, if (isToday) Red else Paper, Square),
                        contentAlignment = Alignment.Center,
                    ) { if (n > 0) Text("$n", fontSize = 17.sp, color = if (n in ahead) Paper else Ink) }
                }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    if (inMonth.isEmpty()) Body("Nothing this month.")
    Column { inMonth.forEach { line(it) } }
}

/** Milk cows have names, so type a name, add, type the next. */
@Composable
fun AddMilkScreen(herd: Herd, nav: Nav, write: Write) {
    var name by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf("") }
    val cows = herd.animals.filter { it.milk && it.status == Status.HERE }.sortedBy { it.label.lowercase() }

    fun add() {
        val typed = name.trim()
        when {
            typed.isEmpty() -> error = "Type her name."
            cows.any { it.name.equals(typed, ignoreCase = true) } -> error = "You already have $typed."
            else -> {
                val cow = Animal(tag = "", name = typed, milk = true)
                write { save(cow) }
                name = ""
                error = ""
            }
        }
    }

    Page("Add milk cows", nav.back, bottom = { BigButton("Done") { nav.back() } }) {
        Field("Her name", name, { name = it; error = "" }, autoFocus = true, onDone = ::add)
        MicButton(tidy = false, names = herd.animals.map { it.name }) { name = it; error = "" }
        if (error.isNotBlank()) Banner(error, WarnColor)
        BigButton("Add her", primary = true) { add() }
        if (cows.isNotEmpty()) Heading("Milk cows: ${cows.size}")
        cows.forEach { Body(it.label + if (it.named && it.tag.isNotBlank()) "  ·  ${it.tag}" else "") }
    }
}
