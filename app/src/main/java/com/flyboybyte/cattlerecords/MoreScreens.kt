package com.flyboybyte.cattlerecords

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import java.time.LocalDate

// Milk cows, bull, expenses.

fun describe(window: Window) =
    window.last?.let { "due ${nice(window.first)} to ${nice(it)}" } ?: "due from ${nice(window.first)} (bull still in)"

@Composable
fun Check(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, onChange)
        Body(text)
    }
}

/** Milk cows to dry off within two weeks, or already late. */
@Composable
fun DryOffList(animals: List<Animal>, herd: Herd, nav: Nav, today: LocalDate) {
    val soon = animals.mapNotNull { a -> dryOffDate(a, herd.eventsFor(a.id))?.let { a to it } }
        .filter { !it.second.isAfter(today.plusDays(14)) }.sortedBy { it.second }
    if (soon.isNotEmpty()) Heading("Dry off")
    soon.forEach { (a, date) -> AnimalRow(a, "Dry off by " + nice(date)) { nav.go("animal/${a.id}") } }
}

@Composable
fun MilkScreen(herd: Herd, nav: Nav) {
    val today = LocalDate.now()
    val cows = herd.animals.filter { it.milk && it.status == Status.HERE }.sortedWith(byTag)
    Page("Milk cows", nav.back) {
        BigButton("Add a milk cow") { nav.go("add/milk") }
        DryOffList(cows, herd, nav, today)
        if (cows.isNotEmpty()) Heading("All milk cows")
        else Body("None yet. Add one, or open a cow, tap Edit and turn on Milk cow.")
        cows.forEach { a ->
            val events = herd.eventsFor(a.id)
            val due = dueDate(events)
            val state = listOfNotNull(
                if (isDry(events)) "Dry" else null,
                due?.let { "Due " + nice(it) },
            ).joinToString(" · ")
            AnimalRow(a, state) { nav.go("animal/${a.id}") }
        }
    }
}

@Composable
fun BullScreen(herd: Herd, nav: Nav, write: Write) {
    val today = LocalDate.now().toString()
    val stints = herd.bull.sortedByDescending { it.dateIn }
    val stillIn = stints.find { it.dateOut.isBlank() }
    var date by rememberSaveable { mutableStateOf(today) }
    var error by rememberSaveable { mutableStateOf("") }
    var removing by rememberSaveable { mutableStateOf<String?>(null) }

    Page("Bull", nav.back) {
        Body(if (stillIn == null) "The bull is not in." else "The bull has been in since ${nice(stillIn.dateIn)}.")
        DateField("Date", date) { date = it; error = "" }
        if (error.isNotBlank()) Banner(error, WarnColor)
        BigButton(if (stillIn == null) "Bull went in" else "Bull came out", primary = true) {
            when {
                stillIn == null -> write { save(BullStint(dateIn = date)) }
                date < stillIn.dateIn -> error = "That is before he went in."
                else -> write { save(stillIn.copy(dateOut = date)) }
            }
        }
        Body("For the beef cows. Milk cows are recorded one at a time with Bred.")
        if (stints.isNotEmpty()) Heading("History")
        stints.forEach { s ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Body("In ${nice(s.dateIn)}" + if (s.dateOut.isBlank()) "" else " · out ${nice(s.dateOut)}")
                    Body("Calves " + describe(window(s)))
                }
                TextButton(onClick = { removing = s.id }) { Text("✕", fontSize = 24.sp) }
            }
            HorizontalDivider()
        }
    }
    stints.find { it.id == removing }?.let { s ->
        Confirm("Remove this bull record?", "Remove", { removing = null }) {
            write { delete(s) }
            removing = null
        }
    }
}

@Composable
fun ExpensesScreen(herd: Herd, nav: Nav, write: Write) {
    var amount by rememberSaveable { mutableStateOf("") }
    var what by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var error by rememberSaveable { mutableStateOf("") }
    var removing by rememberSaveable { mutableStateOf<String?>(null) }

    Page("Expenses", nav.back) {
        Field("Amount ($)", amount, { amount = it; error = "" }, number = true)
        Field("What for?", what, { what = it; error = "" })
        DateField("Date", date) { date = it }
        if (error.isNotBlank()) Banner(error, WarnColor)
        BigButton("Add expense", primary = true) {
            val cents = parseCents(amount)
            when {
                cents == null -> error = "Type the amount, like 45 or 45.50."
                what.isBlank() -> error = "Type what it was for."
                else -> {
                    val expense = Expense(date = date, cents = cents, what = what.trim())
                    write { save(expense) }
                    amount = ""
                    what = ""
                }
            }
        }
        herd.expenses.groupBy { it.date.take(4) }.toSortedMap(reverseOrder()).forEach { (year, list) ->
            Heading("$year total: ${money(list.sumOf { it.cents })}")
            list.sortedByDescending { it.date }.forEach { e ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Body("${money(e.cents)} · ${e.what}")
                        Body(nice(e.date))
                    }
                    TextButton(onClick = { removing = e.id }) { Text("✕", fontSize = 24.sp) }
                }
                HorizontalDivider()
            }
        }
    }
    herd.expenses.find { it.id == removing }?.let { e ->
        Confirm("Remove ${money(e.cents)} for ${e.what}?", "Remove", { removing = null }) {
            write { delete(e) }
            removing = null
        }
    }
}
