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

/** Milk cows, kept apart from the beef herd. All about AI: three taps per cow, and the dates that follow. */
@Composable
fun MilkScreen(herd: Herd, nav: Nav) {
    val today = LocalDate.now()
    val cows = herd.animals.filter { it.milk && it.status == Status.HERE }
        .sortedWith(compareBy<Animal> { it.label.lowercase() }.then(byTag))
    val coming = milkDates(herd, today)
    var calendar by rememberSaveable { mutableStateOf(false) }

    Page("Milk cows", nav.back, bottom = { BigButton("+ Add milk cows") { nav.go("addmilk") } }) {
        if (cows.isEmpty()) {
            Body("None yet. Add them here, or open a cow, fix her details and turn on Milk cow.")
            return@Page
        }
        Choices(listOf("Cows", "Calendar"), if (calendar) "Calendar" else "Cows") { calendar = it == "Calendar" }
        if (calendar) {
            Calendar(herd, coming, nav, today)
        } else {
            cows.forEach { cow -> MilkCow(herd, cow, coming.filter { it.animal.id == cow.id }, today, nav) }
        }
    }
}

private fun day(date: LocalDate) = date.format(DateTimeFormatter.ofPattern("MMM d"))

@Composable
private fun MilkCow(herd: Herd, cow: Animal, dates: List<MilkDate>, today: LocalDate, nav: Nav) {
    val events = herd.eventsFor(cow.id)
    Column(Modifier.fillMaxWidth().border(2.dp, Ink, Square).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().clickable { nav.go("animal/${cow.id}") }, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    cow.label + if (cow.named && cow.tag.isNotBlank()) "  ·  ${cow.tag}" else "",
                    fontSize = 26.sp, fontWeight = FontWeight.Bold,
                )
                // The next thing first; if nothing is coming, say what happened last.
                val next = dates.firstOrNull()
                val last = events.firstOrNull { it.kind == Kind.HEAT || it.kind == Kind.BRED || it.kind == Kind.CALVED }
                Text(
                    next?.let { "${it.what} ${day(it.date)}" }
                        ?: last?.let { "${it.kind.past} ${day(LocalDate.parse(it.date))}" } ?: "Nothing recorded yet",
                    fontSize = 19.sp, fontWeight = FontWeight.Bold,
                    color = if (next != null && next.date.isBefore(today)) Danger else Ink,
                )
                val extra = listOfNotNull(
                    if (isDry(events)) "Dry" else null,
                    dates.find { it.what == "Calf due" && it != next }?.let { "Calf due ${day(it.date)}" },
                    holdUntil(events, today)?.let { "Don't sell until after ${day(it)}" },
                ).joinToString(" · ")
                if (extra.isNotBlank()) Text(extra, color = Soft, fontSize = 16.sp)
            }
            Text("›", fontSize = 24.sp)
        }
        if (dates.any { it.what == "Preg check" && !it.date.isAfter(today) }) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BigButton("Pregnant", Modifier.weight(1f)) { nav.go("log/${cow.id}/PREGNANT") }
                BigButton("Not pregnant", Modifier.weight(1f)) { nav.go("log/${cow.id}/OPEN") }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Heat" to "log/${cow.id}/HEAT", "AI'd" to "log/${cow.id}/BRED", "Calved" to "calf/${cow.id}").forEach { (label, route) ->
                Surface(
                    { nav.go(route) }, Modifier.weight(1f).height(56.dp).testTag("$label-${cow.tag}"),
                    color = Ink, contentColor = Paper, shape = Square,
                ) { Box(contentAlignment = Alignment.Center) { Text(label, fontSize = 20.sp, fontWeight = FontWeight.Bold) } }
            }
        }
    }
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
        if (error.isNotBlank()) Banner(error, WarnColor)
        BigButton("Add her", primary = true) { add() }
        if (cows.isNotEmpty()) Heading("Milk cows: ${cows.size}")
        cows.forEach { Body(it.label + if (it.named && it.tag.isNotBlank()) "  ·  ${it.tag}" else "") }
    }
}
