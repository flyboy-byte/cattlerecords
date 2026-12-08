package com.flyboybyte.cattlerecords

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.time.LocalDate

// Jobs done on a bunch of cows at once: counting them, and writing the same note on several.

/** Whole groups in one tap; a second tap lets them go. */
@Composable
fun Groups(herd: Herd, here: List<Animal>, chosen: Set<String>, onPick: (Set<String>) -> Unit) {
    val groups = herd.pastures.sortedBy { it.name.lowercase() }.map { "All of ${it.name}" to herd.on(it) } +
        here.groupBy { it.color }.takeIf { it.size > 1 }.orEmpty().map { (color, cows) -> "All ${color.lowercase()}" to cows } +
        listOf("Everyone" to here)
    groups.filter { it.second.isNotEmpty() }.chunked(2).forEach { line ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            line.forEach { (words, cows) ->
                val ids = cows.map { it.id }.toSet()
                val all = chosen.containsAll(ids)
                BigButton("$words · ${cows.size}", Modifier.weight(1f), primary = all) { onPick(if (all) chosen - ids else chosen + ids) }
            }
        }
    }
}

/** Tap each one seen; at the end, who is missing. Nothing is written unless he asks for a to-do. */
@Composable
fun CountScreen(herd: Herd, nav: Nav, write: Write) {
    var where by rememberSaveable { mutableStateOf("") }
    var picked by rememberSaveable { mutableStateOf(ArrayList<String>()) }
    var finished by rememberSaveable { mutableStateOf(false) }
    val pasture = herd.pastures.find { it.id == where }
    val looking = pasture?.let { herd.on(it) } ?: herd.animals.filter { it.status == Status.HERE }.sortedWith(byTag)
    val seen = looking.filter { it.id in picked }.map { it.id }.toSet()
    val missing = looking.filter { it.id !in seen }

    Page("Count the herd", nav.back, bottom = { BigButton("Done counting", primary = true) { finished = true } }) {
        if (herd.pastures.isNotEmpty()) {
            val places = listOf("" to "Everyone") + herd.pastures.sortedBy { it.name.lowercase() }.map { it.id to it.name }
            places.chunked(2).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    line.forEach { (id, words) -> BigButton(words, Modifier.weight(1f), primary = (pasture?.id ?: "") == id) { where = id } }
                }
            }
        }
        Body("Tap each one you see.")
        Banner("${seen.size} seen · ${missing.size} not yet", InfoColor)
        TagBoard(looking, chosen = seen) { picked = ArrayList(if (it.id in picked) picked - it.id else picked + it.id) }
    }

    if (finished) Dialog(onDismissRequest = { finished = false }) {
        Popup(if (missing.isEmpty()) "All ${looking.size} here" else "${missing.size} not seen") {
            val names = missing.joinToString(", ") { herd.nameOf(it) }
            if (missing.isNotEmpty()) {
                Body(names)
                BigButton("Add to the to-do list", primary = true) {
                    val task = Task(text = "Look for $names", created = LocalDate.now().toString())
                    write { save(task) }
                    nav.back()
                }
                BigButton("Close") { nav.back() }
            } else BigButton("OK", primary = true) { nav.back() }
            Link("Keep counting") { finished = false }
        }
    }
}

@Composable
fun NoteManyScreen(herd: Herd, nav: Nav, write: Write) {
    var note by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var picked by rememberSaveable { mutableStateOf(ArrayList<String>()) }
    var done by remember { mutableStateOf(false) }
    val here = herd.animals.filter { it.status == Status.HERE }.sortedWith(byTag)
    val chosen = here.map { it.id }.filter { it in picked }.toSet()

    Page("Note for several", nav.back, bottom = {
        val words = when {
            note.isBlank() -> "Type the note"
            chosen.isEmpty() -> "Pick who it is for"
            else -> "Save for ${chosen.size}"
        }
        val ready = note.isNotBlank() && chosen.isNotEmpty()
        BigButton(words, primary = ready) {
            if (ready && !done) {
                done = true
                val events = chosen.map { Event(animalId = it, kind = Kind.NOTE, date = date, note = note.trim()) }
                write { together { events.forEach { save(it) } } }
                nav.back()
            }
        }
    }) {
        Field("What happened", note, { note = it }, lines = 2)
        MicButton(tidy = false, names = herd.animals.map { it.name }) { note = (note + " " + it).trim() }
        DateField("Date", date) { date = it }
        Heading("Who")
        Groups(herd, here, chosen) { picked = ArrayList(it) }
        Text("${chosen.size} picked", color = Soft, fontSize = 18.sp)
        TagBoard(here, chosen = chosen) { picked = ArrayList(if (it.id in chosen) chosen - it.id else chosen + it.id) }
    }
}
