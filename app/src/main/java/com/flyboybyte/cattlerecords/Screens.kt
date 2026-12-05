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

private data class Todo(val animal: Animal, val title: String, val detail: String, val urgent: Boolean = false)

private fun short(date: LocalDate) = margin(date.toString()).replace("\n", " ")

@Composable
fun TodayScreen(herd: Herd, nav: Nav) {
    val today = LocalDate.now()
    val here = herd.animals.filter { it.status == Status.HERE }
    // Most urgent first. A medicine hold stays listed even for an animal already marked gone.
    val todos = herd.animals.mapNotNull { a ->
        holdUntil(herd.eventsFor(a.id), today)?.let { Todo(a, "Don't sell", "Hold through ${short(it)}", true) }
    } + here.mapNotNull { a ->
        dryOffDate(a, herd.eventsFor(a.id))?.takeIf { !it.isAfter(today.plusDays(14)) }
            ?.let { Todo(a, "Dry her off", "By ${short(it)}", it.isBefore(today)) }
    } + here.mapNotNull { a ->
        dueDate(herd.eventsFor(a.id))?.takeIf { !it.isAfter(today.plusDays(30)) }
            ?.let { Todo(a, if (it.isBefore(today)) "Calf overdue" else "Calf coming", "Due ${short(it)}", it.isBefore(today)) }
    } + here.filter { it.tag.isBlank() }.map { a ->
        Todo(a, "Calf needs a tag", herd.mother(a)?.let { "From cow ${herd.nameOf(it)}" } ?: "")
    }
    Page(if (todos.isEmpty()) "Nothing to do" else "Things to do", nav.back) {
        Column {
            todos.forEach { t ->
                LedgerRow(t.animal.label, t.title, listOf(t.detail), t.urgent, t.animal.color) { nav.go("animal/${t.animal.id}") }
            }
        }
    }
}

@Composable
fun EditScreen(herd: Herd, animal: Animal?, nav: Nav, write: Write, milk: Boolean = false) {
    var tag by rememberSaveable { mutableStateOf(animal?.tag ?: "") }
    var color by rememberSaveable { mutableStateOf(animal?.color ?: "Yellow") }
    var name by rememberSaveable { mutableStateOf(animal?.name ?: "") }
    var type by rememberSaveable { mutableStateOf(animal?.type ?: "Cow") }
    var born by rememberSaveable { mutableStateOf(animal?.born ?: "") }
    var milkCow by rememberSaveable { mutableStateOf(animal?.milk ?: milk) }
    var motherId by rememberSaveable { mutableStateOf(animal?.motherId) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf("") }
    var askDuplicate by rememberSaveable { mutableStateOf(false) }
    var askDelete by rememberSaveable { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) } // stops a double tap adding two

    fun store() {
        if (done) return
        done = true
        val saved = (animal ?: Animal(tag = "")).copy(
            tag = tag.trim(), color = color, name = name.trim(), type = type, born = born,
            milk = milkCow && (type == "Cow" || type == "Heifer"), motherId = motherId,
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
            tag.isBlank() && (animal == null || animal.tag.isNotBlank()) -> error = "Type a tag number."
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
        Heading("Type")
        Choices(TYPES, type) { type = it }
        if (type == "Cow" || type == "Heifer") Check("Milk cow", milkCow) { milkCow = it }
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
        if (animal != null) {
            Spacer(Modifier.height(24.dp))
            BigButton("Delete this animal", color = Danger) { askDelete = true }
        }
    }
    if (askDuplicate) Confirm("Another ${color.lowercase()} ${tag.trim()} is already in the herd. Save anyway?", "Save", { askDuplicate = false }) {
        askDuplicate = false
        store()
    }
    if (askDelete && animal != null) {
        Confirm("Delete ${animal.label} and all its records? This cannot be undone.", "Delete", { askDelete = false }) {
            askDelete = false
            val birth = herd.birthOf(animal)
            write { erase(animal, birth) }
            nav.home()
        }
    }
}

@Composable
fun AnimalScreen(herd: Herd, animal: Animal, nav: Nav, write: Write) {
    val events = herd.eventsFor(animal.id)
    val hold = holdUntil(events, LocalDate.now())
    val due = dueDate(events)
    val mother = herd.mother(animal)
    val sire = herd.sireOf(animal)
    val calves = herd.calvesOf(animal.id)
    val line = herd.ancestors(animal)
    val lost = events.count { it.kind == Kind.CALVED && it.stillborn }
    var removing by rememberSaveable { mutableStateOf<String?>(null) }

    Page(if (animal.tag.isBlank()) "No tag" else "Tag ${animal.tag}", nav.back) {
        val born = if (animal.born.isBlank()) "" else "Born " + nice(animal.born)
        val kind = listOf(if (animal.milk) "Milk " + animal.type.lowercase() else animal.type, animal.sex).filter { it.isNotBlank() }
        Row(verticalAlignment = Alignment.CenterVertically) {
            EarTag(animal.label, animal.color, big = true)
            Column(Modifier.padding(start = 16.dp)) {
                if (animal.name.isNotBlank()) Text(animal.name, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Body(kind.joinToString(" · "))
                if (born.isNotBlank()) Text(born, color = Soft, fontSize = 18.sp)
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
        if (hold != null) Stamp("Don't sell until after ${short(hold)}")
        if (animal.status == Status.HERE) {
            dryOffDate(animal, events)?.let { Banner("Dry off by ${nice(it)}", WarnColor) }
            if (animal.milk && isDry(events)) Banner("Dry (not being milked)", InfoColor)
            if (due != null) Banner("Calf due about ${nice(due)}", InfoColor)
            bullWindow(animal, events, herd.bull, LocalDate.now())?.let { Banner("If bull bred, calves " + describe(it), InfoColor) }
            if (animal.tag.isBlank()) BigButton("Give this calf a tag", primary = true) { nav.go("edit/${animal.id}") }
            // The three most used, one tap away; everything else under More.
            val log = "log/${animal.id}/"
            val quick = if (animal.female) listOf("Calf" to "calf/${animal.id}", "Medicine" to log + "TREATED", "Bred" to log + "BRED")
            else listOf("Medicine" to log + "TREATED", "Weigh" to log + "WEIGHED", "Note" to log + "NOTE")
            val actions = quick + ("More" to "pick/${animal.id}")
            actions.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { (label, route) -> Action(label, Modifier.weight(1f)) { nav.go(route) } }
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
        Heading("History")
        if (events.isEmpty()) Body("Nothing recorded yet.")
        Column { events.forEach { e -> HistoryCard(e.kind.past, margin(e.date), details(e)) { removing = e.id } } }
        BigButton("Fix tag, color or mother") { nav.go("edit/${animal.id}") }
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

@Composable
private fun Action(label: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick, modifier.heightIn(min = 72.dp), color = Ink, contentColor = Paper, shape = Square) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, Modifier.padding(horizontal = 2.dp, vertical = 22.dp), fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

/** What happened? Grouped so he reads three short lists instead of one wall of buttons. */
@Composable
fun PickScreen(animal: Animal, nav: Nav) {
    val groups = listOf(
        "Calving and breeding" to listOf(Kind.CALVED, Kind.BRED, Kind.PREGNANT, Kind.OPEN, Kind.DRY),
        "Health" to listOf(Kind.TREATED, Kind.WEIGHED, Kind.NOTE),
        "Gone" to listOf(Kind.SOLD, Kind.DIED),
    )
    Page("What happened? · ${animal.label}", nav.back) {
        groups.forEach { (title, kinds) ->
            val fits = kinds.filter { it.appliesTo(animal) }
            if (fits.isNotEmpty()) Heading(title)
            fits.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Replace, so saving or Back lands on the cow, not on this list.
                    pair.forEach { k ->
                        val route = if (k == Kind.CALVED) "calf/${animal.id}" else "log/${animal.id}/${k.name}"
                        BigButton(k.button, Modifier.weight(1f)) { nav.replace(route) }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun LogScreen(herd: Herd, animal: Animal, kind: Kind, nav: Nav, write: Write) {
    var date by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var medicine by rememberSaveable { mutableStateOf("") }
    var holdDays by rememberSaveable { mutableStateOf("") }
    var weight by rememberSaveable { mutableStateOf("") }
    var price by rememberSaveable { mutableStateOf("") }
    var sire by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf("") }
    var done by remember { mutableStateOf(false) }

    fun store() {
        if (done) return
        done = true
        val event = Event(
            animalId = animal.id, kind = kind, date = date, medicine = medicine.trim(),
            holdDays = holdDays.toIntOrNull() ?: 0, weight = weight.trim(), price = price.trim(),
            note = note.trim(), sire = sire.trim(),
        )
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
            kind == Kind.TREATED && medicine.isBlank() -> error = "Type the medicine."
            kind == Kind.WEIGHED && weight.isBlank() -> error = "Type the weight."
            kind == Kind.NOTE && note.isBlank() -> error = "Type the note."
            else -> store()
        }
    }

    Page(
        "${kind.button} · ${animal.label}",
        nav.back,
        bottom = {
            if (error.isNotBlank()) Banner(error, WarnColor)
            BigButton("Save", primary = true) { trySave() }
        },
    ) {
        DateField("Date", date) { date = it }
        when (kind) {
            Kind.TREATED -> {
                Field("What medicine?", medicine, { medicine = it; error = "" }, autoFocus = true)
                // Tap a medicine used before instead of typing it again.
                herd.events.map { it.medicine }.filter { it.isNotBlank() }.distinct().take(6).forEach { m ->
                    SuggestionChip({ medicine = m; error = "" }, { Text(m, fontSize = 18.sp) })
                }
                Field("Withdrawal days (from the label)", holdDays, { holdDays = it.filter(Char::isDigit).take(4) }, digits = true)
            }
            Kind.WEIGHED -> Field("Weight (lb)", weight, { weight = it.filter(Char::isDigit).take(5); error = "" }, digits = true, autoFocus = true, onDone = ::trySave)
            Kind.BRED -> {
                Field("Which bull or straw? (if AI)", sire, { sire = it })
                herd.events.map { it.sire }.filter { it.isNotBlank() }.distinct().take(6).forEach { used ->
                    SuggestionChip({ sire = used }, { Text(used, fontSize = 18.sp) })
                }
            }
            Kind.SOLD -> Field("Sale price ($)", price, { price = it.filter { c -> c.isDigit() || c == '.' } }, number = true)
            else -> {}
        }
        Field("Note", note, { note = it; error = "" }, lines = 3)
    }
}
