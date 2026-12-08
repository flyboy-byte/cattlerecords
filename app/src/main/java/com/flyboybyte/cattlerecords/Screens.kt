package com.flyboybyte.cattlerecords

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

private fun short(date: LocalDate) = margin(date.toString()).replace("\n", " ")

@Composable
fun EditScreen(herd: Herd, animal: Animal?, nav: Nav, write: Write, milk: Boolean = false) {
    var tag by rememberSaveable { mutableStateOf(animal?.tag ?: "") }
    var color by rememberSaveable { mutableStateOf(animal?.color ?: "Yellow") }
    var name by rememberSaveable { mutableStateOf(animal?.name ?: "") }
    var type by rememberSaveable { mutableStateOf(animal?.type ?: "Cow") }
    var born by rememberSaveable { mutableStateOf(animal?.born ?: "") }
    var milkCow by rememberSaveable { mutableStateOf(animal?.milk ?: milk) }
    var a2 by rememberSaveable { mutableStateOf(animal?.a2 ?: "") }
    var motherId by rememberSaveable { mutableStateOf(animal?.motherId) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf("") }
    var askDuplicate by rememberSaveable { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) } // stops a double tap adding two

    fun store() {
        if (done) return
        done = true
        val saved = (animal ?: Animal(tag = "")).copy(
            tag = tag.trim(), color = color, name = name.trim(), type = type, born = born,
            milk = milkCow && type != "Bull" && type != "Steer", motherId = motherId, a2 = a2,
        )
        val birth = animal?.let(herd::birthOf)
        val sameMother = saved.motherId == animal?.motherId && born.isNotBlank()
        write {
            fix(saved, if (sameMother) birth?.copy(date = born, calfTag = saved.tag) else null, if (sameMother) null else birth)
        }
        if (animal == null) nav.replace("animal/${saved.id}") else nav.back()
    }

    fun trySave() {
        when {
            milkCow && name.isBlank() && tag.isBlank() -> error = "Type her name."
            !milkCow && tag.isBlank() && (animal == null || animal.tag.isNotBlank()) -> error = "Type a tag number."
            tagTaken(herd.animals, tag, color, animal?.id) -> askDuplicate = true
            else -> store()
        }
    }

    Page(
        if (animal != null) "Fix or change" else "Add one",
        nav.back,
        bottom = {
            if (error.isNotBlank()) Banner(error, WarnColor)
            BigButton("Save", primary = true) { trySave() }
        },
    ) {
        TagField("Tag number", tag, { tag = it; error = "" }, autoFocus = animal == null)
        Heading("Tag color")
        ColorBoard(color) { color = it }
        Field("Name (if any)", name, { name = it })
        MicButton(tidy = false, names = herd.animals.map { it.name }) { name = it; error = "" }
        Heading("Type")
        Choices(TYPES, type) { type = it }
        if (type != "Bull" && type != "Steer") Check("Milk cow", milkCow) { milkCow = it }
        if (milkCow && type != "Bull" && type != "Steer") {
            Heading("A2 test")
            Choices(listOf("A2A2", "A1A2", "A1A1", "Not tested"), a2.ifBlank { "Not tested" }) { a2 = if (it == "Not tested") "" else it }
        }
        DateField("Born", born) { born = it }
        val mother = motherId?.let(herd::animal)
        BigButton("Mother: " + (mother?.let(herd::nameOf) ?: "not known") + "  ›") { picking = !picking }
        if (picking) {
            // Never herself or anything descended from her.
            val own = animal?.let { a -> herd.family(a).map { it.first.id }.toSet() } ?: emptySet()
            BigButton("No mother") { motherId = null; picking = false }
            TagBoard(herd.animals.filter { it.female && it.id !in own && it.status == Status.HERE }.sortedWith(byTag)) {
                motherId = it.id
                picking = false
            }
        }
    }
    if (askDuplicate) Confirm("Another ${color.lowercase()} ${tag.trim()} is already in the herd. Save anyway?", "Save", { askDuplicate = false }) {
        askDuplicate = false
        store()
    }
}

@Composable
fun AnimalScreen(herd: Herd, animal: Animal, nav: Nav, write: Write) {
    val events = herd.eventsFor(animal.id)
    val due = dueDate(events)
    val mother = herd.mother(animal)
    val sire = herd.sireOf(animal)
    val calves = herd.calvesOf(animal.id)
    val line = herd.ancestors(animal)
    val lost = events.count { it.kind == Kind.CALVED && it.stillborn }
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf(false) }

    Page(if (animal.named) animal.name else if (animal.tag.isBlank()) "No tag" else "Tag ${animal.tag}", nav.back) {
        val born = if (animal.born.isBlank()) "" else "Born " + nice(animal.born)
        val kind = listOf(if (animal.milk) "Milk " + animal.type.lowercase() else animal.type, animal.sex).filter { it.isNotBlank() }
        Row(verticalAlignment = Alignment.CenterVertically) {
            EarTag(animal.tag.ifBlank { "–" }, animal.color, big = true)
            Column(Modifier.padding(start = 16.dp)) {
                if (animal.name.isNotBlank() && !animal.named) Text(animal.name, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Body(kind.joinToString(" · "))
                if (born.isNotBlank()) Text(born, color = Soft, fontSize = 18.sp)
                if (animal.milk) Text("A2 test: " + animal.a2.ifBlank { "not done" }, color = Soft, fontSize = 18.sp)
            }
        }
        if (mother != null) {
            val from = "From cow ${herd.nameOf(mother)}" + if (sire.isBlank()) "" else " · bull/straw $sire"
            Column {
                Rule()
                Text("$from  ›", Modifier.fillMaxWidth().clickable { nav.go("animal/${mother.id}") }.padding(vertical = 14.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Rule()
            }
        }
        if (animal.status != Status.HERE) Stamp(if (animal.status == Status.SOLD) "Sold" else "Died")
        if (animal.status == Status.HERE) {
            dryOffDate(animal, events)?.let { Banner("Dry off by ${nice(it)}", WarnColor) }
            if (animal.milk && isDry(events)) Banner("Dry (not being milked)", InfoColor)
            if (due != null) Banner("Calf due about ${nice(due)}", InfoColor)
            bullWindow(animal, events, herd.bull, LocalDate.now())?.let { Banner("If bull bred, calves " + describe(it), InfoColor) }
            if (animal.tag.isBlank() && !animal.named) BigButton("Give this calf a tag", primary = true) { nav.go("edit/${animal.id}") }
            // Everything that can happen to her is on this page; the everyday ones are the dark buttons.
            fun route(k: Kind) = if (k == Kind.CALVED) "calf/${animal.id}" else "log/${animal.id}/${k.name}"
            val actions = listOf(Kind.CALVED, Kind.HEAT, Kind.BRED, Kind.NOTE, Kind.PREGNANT, Kind.DRY)
                .filter { it.appliesTo(animal) && (animal.milk || it != Kind.HEAT) }
            actions.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { k ->
                        val label = when {
                            k == Kind.CALVED -> "Calf"
                            k == Kind.BRED && animal.milk -> "AI'd"
                            // Yes or no is asked on the next screen.
                            k == Kind.PREGNANT -> "Preg check"
                            else -> k.button
                        }
                        Action(label, Modifier.weight(1f)) { nav.go(route(k)) }
                    }
                }
            }
        }
        if (line.isNotEmpty()) {
            Heading("Her line, oldest first".takeIf { animal.female } ?: "Mother's line, oldest first")
            FamilyLine(line + animal, animal.id, nav)
        }
        if (calves.isNotEmpty() || lost > 0) {
            val below = herd.family(animal).count { it.second > 1 }
            Heading(
                listOfNotNull(
                    "Calves: ${calves.size}",
                    if (lost > 0) "$lost born dead" else null,
                    if (below > 0) "$below from her calves" else null,
                ).joinToString(" · "),
            )
        }
        calves.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { c ->
                    Column(
                        Modifier.weight(1f).border(1.dp, Line, Square).clickable { nav.go("animal/${c.id}") }.padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        EarTag(c.label, c.color)
                        val gone = if (c.status == Status.HERE) "" else c.status.name.lowercase()
                        val what = gone.ifBlank { c.sex.ifBlank { c.type }.lowercase() }
                        Text(listOf(c.born.take(4), what).filter { it.isNotBlank() }.joinToString(" · "), color = Soft, fontSize = 15.sp, textAlign = TextAlign.Center)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (animal.milk && animal.female) BreedingRecord(animal, events)
        val births = herd.births(animal)
        if (births.isNotEmpty()) {
            Heading("Calving record")
            Table(
                listOf("YEAR", "BORN", "CALF", "DAYS APART"),
                births.map { b ->
                    val what = b.calves.map { c ->
                        listOf(c.tag.ifBlank { "no tag" }, c.sex.take(1)).filter { it.isNotBlank() }.joinToString(" ")
                    } + List(b.dead) { "dead" }
                    listOf(
                        b.date.take(4), margin(b.date).substringBefore("\n"), what.joinToString(", "),
                        b.sinceLast?.toString() ?: "",
                    )
                },
            )
            everyYearSince(births, LocalDate.now().year)?.let { Banner("A calf every year since $it", InfoColor) }
        }
        Heading("History")
        val shown = events.filter { !it.kind.retired }
        if (shown.isEmpty()) Body("Nothing recorded yet.")
        Column { shown.forEach { e -> HistoryCard(if (animal.milk && e.kind == Kind.BRED) "AI'd" else e.kind.past, margin(e.date), details(e)) { removing = e.id } } }
        BigButton("Change name, tag or mother") { nav.go("edit/${animal.id}") }
        // Last on the page, away from the everyday buttons. Each still asks for Save.
        if (animal.status == Status.HERE) {
            Heading("Gone")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Kind.SOLD, Kind.DIED).forEach { k -> BigButton(k.button, Modifier.weight(1f)) { nav.go("log/${animal.id}/${k.name}") } }
            }
        }
        // For mistakes. Sold and Died keep her history; this doesn't.
        Spacer(Modifier.height(24.dp))
        BigButton("Delete this cow", color = Danger) { deleting = true }
    }

    if (deleting) {
        val everywhere = if (Sync.joined) " It is deleted on the other phones too." else ""
        Confirm("Delete ${animal.label} and all its records? You can put it back for $KEEP_DELETED days, under Sold cows.$everywhere", "Delete", { deleting = false }) {
            deleting = false
            val birth = herd.birthOf(animal)
            val today = LocalDate.now().toString()
            write { bin(animal, birth, today) }
            // Back to wherever she was opened from: a milk cow shouldn't land him among the beef cows.
            nav.back()
        }
    }

    events.find { it.id == removing }?.let { e ->
        val note = if (e.kind == Kind.CALVED) " The calf stays in the herd. To fix a calf, open it instead." else ""
        Confirm("Remove this record?$note", "Remove", { removing = null }) {
            val restored = if (e.kind == Kind.SOLD || e.kind == Kind.DIED) animal.copy(status = Status.HERE) else null
            write { remove(e, restored) }
            removing = null
        }
    }
}

/** A milk cow's AI dates laid out: where this pregnancy stands, and how each year went. */
@Composable
private fun BreedingRecord(cow: Animal, events: List<Event>) {
    fun short(iso: String) = margin(iso).replace("\n", " ")
    val due = if (cow.status == Status.HERE) dueDate(events) else null
    if (due != null) {
        val bred = events.filter { it.kind == Kind.BRED }.maxOf { it.date }
        val checked = events.filter { it.kind == Kind.PREGNANT && it.date >= bred }.maxOfOrNull { it.date }
        val dried = events.filter { it.kind == Kind.DRY && it.date >= bred }.maxOfOrNull { it.date }
        Heading("This pregnancy")
        Table(
            listOf("STEP", "DATE", ""),
            listOf(
                listOf("AI'd", short(bred), "done"),
                listOf("Preg check", short(checked ?: LocalDate.parse(bred).plusDays(PREG_CHECK_DAYS).toString()), if (checked != null) "yes" else "to do"),
                listOf("Dry off", short(dried ?: due.minusDays(DRY_DAYS).toString()), if (dried != null) "done" else "to do"),
                listOf("Calf due", short(due.toString()), "coming"),
            ),
        )
    }
    val runs = cycles(events)
    if (runs.isNotEmpty()) {
        Heading("Breeding record")
        Table(
            listOf("YEAR", "STRAW", "TRIES", "CALVED"),
            runs.map { c ->
                // Short words: this is the narrowest column.
                val result = when (c.result) {
                    "pregnant" -> "due"
                    "waiting" -> "not yet"
                    "open" -> "open"
                    else -> margin(c.result).substringBefore("\n")
                }
                listOf(c.first.take(4), c.straw.ifBlank { "–" }, "${c.tries}", result)
            },
        )
    }
}

@Composable
private fun Action(label: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick, modifier.heightIn(min = 72.dp), color = Ink, contentColor = Paper, shape = Square) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, Modifier.padding(horizontal = 2.dp, vertical = 22.dp), fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
fun LogScreen(herd: Herd, animal: Animal, kind: Kind, nav: Nav, write: Write) {
    var date by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var note by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf("") }
    var done by remember { mutableStateOf(false) }
    val check = kind == Kind.PREGNANT // from the cow's page: the answer isn't known yet
    var answer by rememberSaveable { mutableStateOf("") }
    val ai = kind == Kind.BRED && animal.milk
    var straw by rememberSaveable { mutableStateOf("") }

    fun store() {
        if (done) return
        done = true
        val saved = if (check && answer == "Not pregnant") Kind.OPEN else kind
        val event = Event(animalId = animal.id, kind = saved, date = date, note = note.trim(), sire = if (ai) straw.trim() else "")
        val changed = when (kind) {
            Kind.SOLD -> listOf(animal.copy(status = Status.SOLD))
            Kind.DIED -> listOf(animal.copy(status = Status.DIED))
            else -> emptyList()
        }
        write { record(event, changed) }
        nav.back()
    }

    fun trySave() {
        when {
            check && answer.isBlank() -> error = "Tap Pregnant or Not pregnant."
            kind == Kind.NOTE && note.isBlank() -> error = "Type the note."
            else -> store()
        }
    }

    Page(
        "${if (check) "Preg check" else if (kind == Kind.BRED && animal.milk) "AI'd" else kind.button} · ${animal.label}",
        nav.back,
        bottom = {
            if (error.isNotBlank()) Banner(error, WarnColor)
            BigButton("Save", primary = true) { trySave() }
        },
    ) {
        if (check) Choices(listOf("Pregnant", "Not pregnant"), answer) { answer = it; error = "" }
        DateField("Date", date) { date = it }
        if (ai) Field("Straw or bull (if you like)", straw, { straw = it })
        Field("Note", note, { note = it; error = "" }, lines = 3)
        MicButton(tidy = false, names = herd.animals.map { it.name }) { note = (note + " " + it).trim(); error = "" }
    }
}
