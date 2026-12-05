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

// Which cows are on which pasture. A list, no map (owner's pick, 2026-12-05).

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
        Body(herd.grazing(pasture).replaceFirstChar { it.uppercase() })
        Tags(on) { nav.go("animal/${it.id}") }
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
        // Whole groups in one tap; a second tap lets them go.
        val groups = herd.pasturesByName().map { "All of ${it.name}" to herd.on(it) } +
            here.groupBy { it.color }.takeIf { it.size > 1 }.orEmpty().map { (color, cows) -> "All ${color.lowercase()}" to cows } +
            listOf("Everyone" to here)
        groups.filter { it.second.isNotEmpty() }.chunked(2).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                line.forEach { (words, cows) ->
                    val ids = cows.map { it.id }.toSet()
                    val all = chosen.containsAll(ids)
                    BigButton("$words · ${cows.size}", Modifier.weight(1f), primary = all) { pick(if (all) chosen - ids else chosen + ids) }
                }
            }
        }
        // Behind a button so "Where" isn't pushed off the screen by the whole herd.
        Link(if (single) "Hide the ear tags" else "Pick one by one (${chosen.size} picked)") { single = !single }
        if (single) Tags(here, chosen) { pick(if (it.id in chosen) chosen - it.id else chosen + it.id) }
        Heading("2 · Where")
        herd.pasturesByName().filter { it.id != from }.forEach { p -> BigButton(p.name, primary = p.id == to) { to = p.id } }
    }
}
