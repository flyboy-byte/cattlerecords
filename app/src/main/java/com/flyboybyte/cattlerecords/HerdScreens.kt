package com.flyboybyte.cattlerecords

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Ways of looking at the herd and adding to it. Several on purpose: Logan is picking which to keep.

private val VIEWS = listOf("List", "Tags", "Family", "Years")
private val GROUPS = listOf("Beef", "Milk", "All")

@Composable
fun FindScreen(herd: Herd, nav: Nav) {
    var view by rememberSaveable { mutableStateOf("List") }
    var group by rememberSaveable { mutableStateOf("All") }
    var query by rememberSaveable { mutableStateOf("") }
    var showGone by rememberSaveable { mutableStateOf(false) }
    fun inGroup(a: Animal) = group == "All" || a.milk == (group == "Milk")
    fun matches(a: Animal) = "${a.tag} ${a.name} ${herd.mother(a)?.tag.orEmpty()}".contains(query.trim(), ignoreCase = true)
    val hits = herd.animals
        .filter { (showGone || it.status == Status.HERE) && inGroup(it) && matches(it) }
        .sortedWith(byTag)
    val open: (Animal) -> Unit = { nav.go("animal/${it.id}") }

    Page("Herd", nav.back, tab = "find") {
        Segments(GROUPS, group) { group = it }
        Segments(VIEWS, view) { view = it }
        if (group == "Beef") BigButton("Bull in / out") { nav.go("bull") }
        if (group == "Milk") BigButton("Add a milk cow") { nav.go("add/milk") }
        Field("Tag number or name", query, { query = it }, onDone = { if (hits.size == 1) open(hits[0]) })
        // ponytail: every view draws everything; fine under 50 head, use LazyColumn if the herd grows a lot.
        when (view) {
            "Tags" -> TagGrid(hits, open)
            "Family" -> Families(herd, nav) { family -> family.any { (a, _) -> inGroup(a) && matches(a) } }
            "Years" -> hits.groupBy { it.born.take(4) }.toSortedMap(reverseOrder()).forEach { (year, list) ->
                Heading((if (year.isBlank()) "Birth year not known" else "Born $year") + " · ${list.size}")
                list.forEach { a -> AnimalRow(a) { open(a) } }
            }
            else -> Column {
                hits.forEach { a ->
                    val events = herd.eventsFor(a.id)
                    val state = if (!a.milk) "" else listOfNotNull(
                        if (isDry(events)) "Dry" else null,
                        dueDate(events)?.let { "Due " + nice(it) },
                    ).joinToString(" · ")
                    AnimalRow(a, state) { open(a) }
                }
            }
        }
        if (view != "Family" && hits.isEmpty()) Body("No cattle found.")
        BigButton("Add cattle") { nav.go("addmenu") }
        if (view != "Family") Check("Show sold and dead", showGone) { showGone = it }
    }
}

/** A ruled row of pick-one boxes. */
@Composable
fun Segments(options: List<String>, picked: String, onPick: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().border(2.dp, Ink, Square)) {
        options.forEach { o ->
            Surface(
                onClick = { onPick(o) },
                modifier = Modifier.weight(1f),
                color = if (o == picked) Ink else Paper,
                contentColor = if (o == picked) Paper else Ink,
                shape = RectangleShape,
            ) {
                Text(o, Modifier.padding(vertical = 14.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
        }
    }
}

/** The whole herd at a glance, like a board of ear tags. */
@Composable
private fun TagGrid(animals: List<Animal>, open: (Animal) -> Unit) {
    val herd = LocalHerd.current
    animals.chunked(3).forEach { line ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            line.forEach { a ->
                Surface(onClick = { open(a) }, Modifier.weight(1f), color = Paper, shape = Square, border = BorderStroke(1.dp, Line)) {
                    Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        EarTag(a.label)
                        Text(if (a.milk) "Milk" else a.type, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(herd.mother(a)?.let { "from ${it.asMother}" } ?: " ", color = Soft, fontSize = 15.sp, maxLines = 1)
                    }
                }
            }
            repeat(3 - line.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** Each mother line as one card, calves stepped in under their mother. Sold and dead stay: it is history. */
@Composable
private fun Families(herd: Herd, nav: Nav, show: (List<Pair<Animal, Int>>) -> Boolean) {
    val roots = herd.animals.filter { herd.mother(it) == null }.sortedWith(byTag)
    val (families, alone) = roots.map { herd.family(it) }.partition { it.size > 1 }
    val shown = families.filter(show)
    if (shown.isEmpty()) Body("No families yet. They build up as calves are recorded.")
    shown.forEach { family ->
        val root = family.first().first
        FamilyBox("The ${root.asMother} line", "${family.size} animals · ${family.maxOf { it.second } + 1} generations") {
            family.forEach { (a, depth) -> FamilyRow(a, depth, nav) }
        }
    }
    val rest = alone.filter(show).map { it.first().first }.filter { it.status == Status.HERE }
    if (rest.isNotEmpty()) {
        Heading("No family recorded · ${rest.size}")
        TagGrid(rest) { nav.go("animal/${it.id}") }
    }
}

@Composable
private fun FamilyBox(title: String, note: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().border(2.dp, Ink, Square).padding(10.dp)) {
        if (title.isNotBlank()) {
            Text(title, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Text(note, color = Soft, fontSize = 17.sp)
            Rule()
        }
        content()
    }
}

/** One animal in a family, with a branch drawn back to the row above. */
@Composable
private fun FamilyRow(a: Animal, depth: Int, nav: Nav, bold: Boolean = false) {
    val steps = minOf(depth, 4)
    Row(
        Modifier.fillMaxWidth().drawBehind {
            if (steps > 0) {
                val x = ((steps - 1) * 28 + 14).dp.toPx()
                val middle = size.height / 2
                drawLine(Line, Offset(x, 0f), Offset(x, middle), 3.dp.toPx())
                drawLine(Line, Offset(x, middle), Offset(x + 12.dp.toPx(), middle), 3.dp.toPx())
            }
        }.background(if (bold) InfoColor else Color.Transparent).padding(start = (steps * 28).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).clickable { nav.go("animal/${a.id}") }.heightIn(min = 68.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EarTag(a.label)
            Column(Modifier.padding(start = 10.dp)) {
                Text(a.name.ifBlank { a.type }, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                val gone = if (a.status == Status.HERE) "" else a.status.name.lowercase()
                val note = listOf(a.born.take(4), gone).filter { it.isNotBlank() }.joinToString(" · ")
                if (note.isNotBlank()) Text(note, color = Soft, fontSize = 16.sp)
            }
        }
        if (a.female && a.status == Status.HERE && !bold) {
            Text("+ calf", Modifier.clickable { nav.go("calfof/${a.id}") }.padding(12.dp), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Red)
        }
    }
}

/** Grandmother down to this animal, on one cow's page. */
@Composable
fun FamilyLine(line: List<Animal>, current: String, nav: Nav) {
    FamilyBox("", "") { line.forEachIndexed { depth, a -> FamilyRow(a, depth, nav, bold = a.id == current) } }
}

@Composable
fun AddMenuScreen(nav: Nav) {
    Page("Add cattle", nav.back, tab = "addmenu") {
        BigButton("One animal", primary = true) { nav.replace("add") }
        Body("Tag, type, birth date, mother.")
        BigButton("Several at once", primary = true) { nav.replace("addmany") }
        Body("Type tag after tag, or fill in a run of numbers.")
        Body("For a calf, you can also open its mother and tap Had a calf.")
    }
}

/** Getting a herd in quickly: set what they share once, then tags only. */
@Composable
fun AddManyScreen(herd: Herd, nav: Nav, write: Write) {
    var type by rememberSaveable { mutableStateOf("Cow") }
    var motherTag by rememberSaveable { mutableStateOf("") }
    var born by rememberSaveable { mutableStateOf("") }
    var tag by rememberSaveable { mutableStateOf("") }
    var from by rememberSaveable { mutableStateOf("") }
    var to by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }
    var added by rememberSaveable { mutableStateOf(listOf<String>()) }

    fun add(tags: List<String>) {
        val mother = herd.cowTagged(motherTag)
        if (motherTag.isNotBlank() && mother == null) {
            message = "No cow with tag ${motherTag.trim()}."
            return
        }
        // Never doubles up here: a tag already in the herd is skipped.
        val fresh = tags.filter { !tagTaken(herd.animals, it) && it !in added }
        val skipped = tags.size - fresh.size
        write { addAll(fresh.map { Animal(tag = it, type = type, born = born, motherId = mother?.id) }) }
        added = added + fresh
        message = if (skipped == 0) "" else "$skipped already in the herd, skipped."
        tag = ""
    }

    fun one() {
        if (tag.isNotBlank()) add(listOf(tag.trim()))
    }

    Page(
        "Several at once",
        nav.back,
        bottom = {
            if (message.isNotBlank()) Banner(message, WarnColor)
            BigButton("Done (${added.size} added)", primary = true) { nav.back() }
        },
    ) {
        Heading("They are all")
        Choices(TYPES, type) { type = it }
        TagField("Tag, then Done on the keyboard", tag, { tag = it; message = "" }, onDone = ::one)
        BigButton("Add this tag") { one() }
        if (added.isNotEmpty()) Body("Added: " + added.reversed().joinToString(", "))
        Heading("Or a run of numbers")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { Field("From", from, { from = it.filter(Char::isDigit).take(6) }, digits = true) }
            Box(Modifier.weight(1f)) { Field("To", to, { to = it.filter(Char::isDigit).take(6) }, digits = true) }
        }
        val run = tagRange(from, to)
        BigButton(if (run.isEmpty()) "Add the run" else "Add ${run.size} animals") {
            if (run.isEmpty()) message = "Type a first and last number, up to 100 at once."
            else {
                add(run)
                from = ""
                to = ""
            }
        }
        Heading("Shared by all (optional)")
        DateField("Born", born) { born = it }
        TagField("Mother's tag", motherTag, { motherTag = it; message = "" })
    }
}
