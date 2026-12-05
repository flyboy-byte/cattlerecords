package com.flyboybyte.cattlerecords

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

// Bull, the to-do list and past cows.

fun describe(window: Window) =
    window.last?.let { "due ${nice(window.first)} to ${nice(it)}" } ?: "due from ${nice(window.first)} (bull still in)"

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
            val out = if (s.dateOut.isBlank()) "Still in" else "Out ${nice(s.dateOut)}"
            HistoryCard("In ${nice(s.dateIn)}", "", "$out\nCalves " + describe(window(s))) { removing = s.id }
        }
    }
    stints.find { it.id == removing }?.let { s ->
        Confirm("Remove this bull record?", "Remove", { removing = null }) {
            write { delete(s) }
            removing = null
        }
    }
}

/** His own tasks. Cow dates are on the calendar, not here. */
@Composable
fun TodoScreen(herd: Herd, nav: Nav, write: Write) {
    var text by rememberSaveable { mutableStateOf("") }
    var removing by rememberSaveable { mutableStateOf<String?>(null) }

    fun add() {
        if (text.isBlank()) return
        val task = Task(text = text.trim(), created = LocalDate.now().toString())
        write { save(task) }
        text = ""
    }

    Page("To-do list", nav.back) {
        Field("New task", text, { text = it }, onDone = ::add)
        MicButton(tidy = true, names = herd.animals.map { it.name }) { said -> text = (text + " " + said).trim() }
        BigButton("Add", primary = true) { add() }
        Column {
            // Open ones first, oldest on top; finished ones sink to the bottom.
            herd.tasks.sortedWith(compareBy<Task> { it.done }.thenBy { it.created }).forEach { task ->
                Row(Modifier.fillMaxWidth().heightIn(min = 68.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f).toggleable(task.done, role = Role.Checkbox) { done ->
                            val changed = task.copy(done = done)
                            write { save(changed) }
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(task.done, null)
                        Text(
                            task.text, Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp),
                            fontSize = 21.sp, color = if (task.done) Soft else Ink,
                            textDecoration = if (task.done) TextDecoration.LineThrough else null,
                        )
                    }
                    TextButton(onClick = { removing = task.id }, Modifier.heightIn(min = 56.dp)) { Text("✕", color = Soft, fontSize = 20.sp) }
                }
                Rule()
            }
        }
    }
    herd.tasks.find { it.id == removing }?.let { task ->
        Confirm("Remove \"${task.text}\"?", "Remove", { removing = null }) {
            write { delete(task) }
            removing = null
        }
    }
}

/** Sold and died: off the main list, still in the family tree. */
@Composable
fun PastScreen(herd: Herd, nav: Nav) {
    val gone = herd.animals.filter { it.status != Status.HERE }.sortedWith(byTag)
    Page("Past cows", nav.back) {
        if (gone.isEmpty()) Body("None yet. Open a cow, tap More, then Sold or Died.")
        Column {
            gone.forEach { a ->
                val left = herd.eventsFor(a.id).firstOrNull { it.kind == Kind.SOLD || it.kind == Kind.DIED }
                AnimalRow(a, left?.let { it.kind.past + " " + nice(it.date) } ?: "") { nav.go("animal/${a.id}") }
            }
        }
    }
}
