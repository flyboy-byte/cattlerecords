package com.flyboybyte.cattlerecords

import androidx.compose.ui.window.Dialog
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.border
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
import java.time.LocalDateTime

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
    // The pop-up after talking: what was just added, and what it heard.
    var added by rememberSaveable { mutableStateOf(listOf<String>()) }
    var heard by rememberSaveable { mutableStateOf("") }
    var fixing by rememberSaveable { mutableStateOf<String?>(null) }
    var fixed by rememberSaveable { mutableStateOf("") }

    fun add() {
        if (text.isBlank()) return
        val task = Task(text = text.trim(), created = LocalDateTime.now().toString())
        write { save(task) }
        text = ""
    }

    Page("To-do list", nav.back) {
        Field("New task", text, { text = it }, onDone = ::add)
        // What he says goes straight onto the list, one line per job.
        MicButton(tidy = true, names = herd.animals.map { it.name }, onHeard = { heard = it }) { said ->
            val now = LocalDateTime.now()
            val tasks = splitTasks(said).mapIndexed { i, line -> Task(text = line, created = now.plusNanos(i * 1_000_000L).toString()) }
            write { tasks.forEach { save(it) } }
            added = tasks.map { it.id }
        }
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
    val fresh = added.mapNotNull { id -> herd.tasks.find { it.id == id } }
    val edit = herd.tasks.find { it.id == fixing }
    if (edit != null) {
        fun saveFix() {
            if (fixed.isNotBlank()) {
                val changed = edit.copy(text = fixed.trim())
                write { save(changed) }
            }
            fixing = null
        }
        Dialog(onDismissRequest = { fixing = null }) {
            Popup("Fix this item") {
                Field("To-do", fixed, { fixed = it }, onDone = ::saveFix)
                // Talking here replaces the line; nothing is saved until he taps Save.
                MicButton(tidy = false, names = herd.animals.map { it.name }, confirm = false) { fixed = it }
                BigButton("Save", primary = true) { saveFix() }
                BigButton("Cancel") { fixing = null }
            }
        }
    } else if (fresh.isNotEmpty()) {
        Dialog(onDismissRequest = { added = emptyList() }) {
            AddedPopup(
                fresh, heard,
                onFix = { fixed = it.text; fixing = it.id },
                onDrop = { task -> write { delete(task) } },
                onUndo = {
                    val gone = fresh
                    write { gone.forEach { delete(it) } }
                    added = emptyList()
                },
                onOk = { added = emptyList() },
            )
        }
    }
    herd.tasks.find { it.id == removing }?.let { task ->
        Confirm("Remove \"${task.text}\"?", "Remove", { removing = null }) {
            write { delete(task) }
            removing = null
        }
    }
}

/** What talking just put on the list, so a wrong or missing job is seen at once. */
@Composable
fun AddedPopup(items: List<Task>, heard: String, onFix: (Task) -> Unit, onDrop: (Task) -> Unit, onUndo: () -> Unit, onOk: () -> Unit) {
    Popup(if (items.size == 1) "Added 1 item" else "Added ${items.size} items") {
        items.forEach { task ->
            Row(Modifier.fillMaxWidth().border(1.dp, Soft, Square).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(task.text, Modifier.weight(1f).padding(vertical = 12.dp), fontSize = 19.sp)
                TextButton({ onFix(task) }, Modifier.heightIn(min = 56.dp).semantics { contentDescription = "Fix ${task.text}" }) {
                    Text("✎", color = Ink, fontSize = 22.sp)
                }
                TextButton({ onDrop(task) }, Modifier.heightIn(min = 56.dp).semantics { contentDescription = "Remove ${task.text}" }) {
                    Text("✕", color = Soft, fontSize = 20.sp)
                }
            }
        }
        Heard(heard)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("Undo", Modifier.weight(1f)) { onUndo() }
            BigButton("OK", Modifier.weight(2f), primary = true) { onOk() }
        }
    }
}

/** Sold and died: off the main list, still in the family tree. */
@Composable
fun PastScreen(herd: Herd, nav: Nav) {
    val gone = herd.animals.filter { it.status != Status.HERE }.sortedWith(byTag)
    Page("Sold cows", nav.back) {
        if (gone.isEmpty()) Body("None yet. Open a cow and look at the bottom of her page.")
        Column {
            gone.forEach { a ->
                val left = herd.eventsFor(a.id).firstOrNull { it.kind == Kind.SOLD || it.kind == Kind.DIED }
                AnimalRow(a, left?.let { it.kind.past + " " + nice(it.date) } ?: "") { nav.go("animal/${a.id}") }
            }
        }
    }
}
