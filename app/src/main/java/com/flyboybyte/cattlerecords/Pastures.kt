package com.flyboybyte.cattlerecords

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

// Which cows are on which pasture: a list, with a drawn map one tap away (Map.kt).

private fun Herd.pasturesByName() = pastures.sortedBy { it.name.lowercase() }

private fun Herd.taken(name: String, besides: String = "") = pastures.any { it.id != besides && it.name.equals(name, ignoreCase = true) }

@Composable
fun PasturesScreen(herd: Herd, nav: Nav, write: Write) {
    var name by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf("") }
    fun add() {
        val typed = name.trim()
        when {
            typed.isEmpty() -> error = "Type the pasture's name."
            herd.taken(typed) -> error = "You already have $typed."
            else -> {
                val pasture = Pasture(name = typed)
                write { save(pasture) }
                name = ""
                error = ""
            }
        }
    }
    Page("Pastures", nav.back, bottom = {
        if (herd.pastures.isNotEmpty()) BigButton("Move cows", primary = true) { nav.go("move") }
    }) {
        val loose = herd.animals.count { it.status == Status.HERE && herd.pastureOf(it) == null }
        if (herd.pastures.isEmpty()) Body("Name your pastures, then move cows onto them.")
        else BigButton("Map") { nav.go("map") }
        Column {
            herd.pasturesByName().forEach { p ->
                Column(Modifier.fillMaxWidth().clickable { nav.go("pasture/${p.id}") }.testTag("pasture-${p.name}").padding(vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(p.name, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Text(herd.grazing(p), Modifier.weight(1f).padding(start = 10.dp), color = Soft, fontSize = 17.sp)
                        Text("›", color = Soft, fontSize = 28.sp)
                    }
                    val on = herd.on(p)
                    if (on.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        on.take(3).forEach { EarTag(it.label, it.color) }
                        if (on.size > 3) Text("+${on.size - 3}", color = Soft, fontSize = 18.sp)
                    }
                }
                Rule()
            }
        }
        if (loose > 0 && herd.pastures.isNotEmpty()) Body("Not in a pasture: $loose")
        Heading("New pasture")
        Field("Pasture name", name, { name = it; error = "" }, onDone = ::add)
        if (error.isNotEmpty()) Text(error, color = Danger, fontSize = 18.sp)
        BigButton("Add pasture") { add() }
    }
}

/** Ear tags in rows of four; tapping one opens or picks it. */
@Composable
private fun Tags(animals: List<Animal>, picked: Set<String>? = null, onTap: (Animal) -> Unit) {
    animals.chunked(4).forEach { line ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            line.forEach { a ->
                val on = picked == null || a.id in picked
                Box(
                    Modifier.weight(1f).testTag("move-${a.label}").semantics { if (picked != null) selected = on }
                        .clickable(role = Role.Button) { onTap(a) }.alpha(if (on) 1f else 0.3f),
                    contentAlignment = Alignment.Center,
                ) { EarTag(a.label, a.color) }
            }
            repeat(4 - line.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
fun PastureScreen(herd: Herd, id: String, nav: Nav, write: Write) {
    val pasture = herd.pastures.find { it.id == id } ?: return Page("Pasture", nav.back) { Body("It was removed.") }
    var name by rememberSaveable(pasture.name) { mutableStateOf(pasture.name) }
    var error by rememberSaveable { mutableStateOf("") }
    var removing by rememberSaveable { mutableStateOf(false) }
    val on = herd.on(pasture)
    Page(pasture.name, nav.back, bottom = {
        if (on.isNotEmpty()) BigButton("Move these cows", primary = true) { nav.go("move/${pasture.id}") }
    }) {
        val plot = herd.plot(pasture.id)
        val size = plot?.acres?.takeIf { it.isNotBlank() }?.let { "$it acres · " }.orEmpty()
        Body(size + herd.grazing(pasture).let { if (size.isEmpty()) it.replaceFirstChar { c -> c.uppercase() } else it })
        Tags(on) { nav.go("animal/${it.id}") }
        val history = herd.history(pasture)
        if (history.isNotEmpty()) {
            Heading("Grazing history")
            Column { history.take(20).forEach { MoveLine(herd, pasture, it) } }
        }
        Heading("Size and map")
        var acres by rememberSaveable(plot?.acres) { mutableStateOf(plot?.acres.orEmpty()) }
        Field("Acres (if you know)", acres, { acres = it.take(8) }, number = true)
        if (acres.trim() != plot?.acres.orEmpty()) BigButton("Save acres") {
            val next = (plot ?: Plot(id = pasture.id)).copy(acres = acres.trim())
            write { save(next) }
        }
        BigButton(if (plot?.points.isNullOrBlank()) "Draw it on the map" else "Draw it again") { nav.go("map/${pasture.id}") }
        Heading("Change the name")
        Field("Pasture name", name, { name = it; error = "" })
        if (error.isNotEmpty()) Text(error, color = Danger, fontSize = 18.sp)
        if (name.trim() != pasture.name) BigButton("Save name") {
            val typed = name.trim()
            when {
                typed.isEmpty() -> error = "Type the pasture's name."
                herd.taken(typed, pasture.id) -> error = "You already have $typed."
                else -> write { save(pasture.copy(name = typed)) }
            }
        }
        BigButton("Delete this pasture", color = Danger) { removing = true }
    }
    if (removing) Confirm("Delete ${pasture.name}? Its cows stay in your records.", "Delete", { removing = false }) {
        removing = false
        write { remove(pasture) }
        nav.back()
    }
}

/** One line of a pasture's history: who came or went, and for how long it had been grazed or rested. */
@Composable
private fun MoveLine(herd: Herd, pasture: Pasture, move: Move) {
    fun place(id: String) = herd.pastures.find { it.id == id }?.name ?: "a pasture since removed"
    val came = move.toId == pasture.id
    val detail = listOfNotNull(
        when {
            came -> if (move.fromId.isEmpty()) null else "from ${place(move.fromId)}"
            else -> "to ${place(move.toId)}"
        },
        if (came && move.rested > 0) "after ${move.rested} days rest" else null,
        if (!came && move.grazed > 0) "grazed ${move.grazed} days" else null,
    ).joinToString(" · ")
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(margin(move.date), Modifier.width(80.dp), color = Soft, fontSize = 17.sp)
        Column {
            Text("${move.head} head ${if (came) "came in" else "left"}", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            if (detail.isNotEmpty()) Text(detail, color = Soft, fontSize = 17.sp)
        }
    }
    Rule()
}

/** Who, then where. Coming from a pasture, everyone on it is already picked. */
@Composable
fun MoveScreen(herd: Herd, from: String?, nav: Nav, write: Write) {
    val here = herd.animals.filter { it.status == Status.HERE }.sortedWith(byTag)
    val start = herd.pastures.find { it.id == from }
    var picked by rememberSaveable { mutableStateOf(ArrayList(start?.let { herd.on(it) }.orEmpty().map { it.id })) }
    var to by rememberSaveable { mutableStateOf("") }
    var done by remember { mutableStateOf(false) }
    var single by rememberSaveable { mutableStateOf(false) }
    val chosen = picked.toSet()
    val target = herd.pastures.find { it.id == to }
    fun pick(ids: Collection<String>) {
        picked = ArrayList(ids)
    }

    Page("Move cows", nav.back, bottom = {
        val words = when {
            chosen.isEmpty() -> "Pick who is moving"
            target == null -> "Pick where"
            else -> "Move ${chosen.size} to ${target.name}"
        }
        BigButton(words, primary = chosen.isNotEmpty() && target != null) {
            if (!done && chosen.isNotEmpty() && target != null) {
                done = true
                val date = LocalDate.now().toString()
                write { move(chosen, target, date) }
                nav.back()
            }
        }
    }) {
        Heading("1 · Who")
        Groups(herd, here, chosen) { pick(it) }
        // Behind a button so "Where" isn't pushed off the screen by the whole herd.
        Link(if (single) "Hide the ear tags" else "Pick one by one (${chosen.size} picked)") { single = !single }
        if (single) Tags(here, chosen) { pick(if (it.id in chosen) chosen - it.id else chosen + it.id) }
        Heading("2 · Where")
        herd.pasturesByName().filter { it.id != from }.forEach { p -> BigButton(p.name, primary = p.id == to) { to = p.id } }
    }
}
