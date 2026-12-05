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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

// Cow records: the herd as a family tree, getting it in, matching calves, and adding this year's calf.

private fun day(iso: String) = margin(iso).replace("\n", " ")

/** The main screen. One line per mama cow; open one like a folder to see who came from her. */
@Composable
fun RecordsScreen(herd: Herd, nav: Nav) {
    val today = LocalDate.now()
    val year = today.year
    var query by rememberSaveable { mutableStateOf("") }
    var open by rememberSaveable { mutableStateOf(listOf<String>()) }
    var others by rememberSaveable { mutableStateOf(false) }
    val mamas = herd.mamas(year)
    val calved = mamas.count { herd.calving(it, year) != null }
    val held = herd.animals.filter { holdUntil(herd.eventsFor(it.id), today) != null }.map { it.id }.toSet()
    val rest = herd.animals.filter { it.status == Status.HERE && it !in mamas && herd.mother(it) !in mamas }.sortedWith(byTag)
    fun toggle(path: String) {
        open = if (path in open) open - path else open + path
    }

    if (herd.animals.isEmpty()) {
        Page("Cow Records") {
            Body("No cows yet.")
            BigButton("Add my herd", primary = true) { nav.go("import") }
            BigButton("More") { nav.go("more") }
        }
        return
    }

    Page(
        "Cow Records",
        bottom = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("+ Add cows", Modifier.weight(1f), primary = true) { nav.go("import") }
                BigButton("More", Modifier.weight(1f)) { nav.go("more") }
            }
        },
    ) {
        Text("$year · $calved of ${mamas.size} calved", color = Soft, fontSize = 20.sp)
        if (held.isNotEmpty()) {
            Text(
                "Don't sell: ${held.size} on medicine hold  ›",
                Modifier.fillMaxWidth().clickable { nav.go("today") }.padding(vertical = 6.dp),
                color = Danger, fontSize = 20.sp, fontWeight = FontWeight.Bold,
            )
        }
        TagField("Find tag number", query, { query = it })
        if (query.isNotBlank()) {
            // Everything, including sold and dead.
            val hits = herd.animals.filter { "${it.tag} ${it.name}".contains(query.trim(), ignoreCase = true) }.sortedWith(byTag)
            if (hits.isEmpty()) Body("No cattle found.")
            Column { hits.forEach { a -> AnimalRow(a, a.color + " tag") { nav.go("animal/${a.id}") } } }
            return@Page
        }
        Column {
            Row(Modifier.fillMaxWidth()) {
                Text("COW", Modifier.weight(1f), color = Red, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("CALF BORN", color = Red, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            HorizontalDivider(thickness = 2.dp, color = Ink)

            @Composable
            fun Line(a: Animal, depth: Int, path: String, seen: Set<String>) {
                val calves = herd.calvesOf(a.id).filter { it.id !in seen }
                val isOpen = path in open
                TreeRow(
                    herd, a, depth, held = a.id in held,
                    twist = if (calves.isEmpty()) "" else if (isOpen) "▾" else "▸",
                    onRow = { if (calves.isEmpty()) nav.go("animal/${a.id}") else toggle(path) },
                    onTag = { nav.go("animal/${a.id}") },
                ) {
                    if (depth == 0) {
                        val had = herd.calving(a, year)
                        if (had == null) {
                            Text(
                                "+ calf",
                                Modifier.testTag("calf-${a.color}-${a.tag}").border(2.dp, Red, Square).clickable { nav.go("calf/${a.id}") }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                color = Red, fontSize = 19.sp, fontWeight = FontWeight.Bold,
                            )
                        } else {
                            val what = had.calves.map { it.label } + List(had.dead) { "dead" }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(day(had.date), fontSize = 19.sp, fontWeight = FontWeight.Bold)
                                Text(what.joinToString(", "), color = Soft, fontSize = 16.sp)
                            }
                        }
                    } else if (a.born.isNotBlank()) {
                        Text(day(a.born), fontSize = 17.sp, textAlign = TextAlign.End)
                    }
                }
                if (isOpen) {
                    calves.asReversed().forEach { Line(it, depth + 1, "$path/${it.id}", seen + a.id) }
                    // Twins, or a second try after a mistake.
                    if (depth == 0 && herd.calving(a, year) != null) {
                        Text(
                            "+ another calf for ${herd.nameOf(a)}",
                            Modifier.fillMaxWidth().clickable { nav.go("calf/${a.id}") }.padding(start = 56.dp, top = 12.dp, bottom = 12.dp),
                            color = Red, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                        )
                        Rule()
                    }
                }
            }

            mamas.forEach { Line(it, 0, it.id, emptySet()) }
            if (rest.isNotEmpty()) {
                Text(
                    (if (others) "▾" else "▸") + " Steers, bulls and others · ${rest.size}",
                    Modifier.fillMaxWidth().clickable { others = !others }.padding(vertical = 16.dp),
                    fontSize = 19.sp, fontWeight = FontWeight.Bold,
                )
                if (others) rest.forEach { Line(it, 1, "other/${it.id}", emptySet()) }
            }
        }
    }
}

@Composable
private fun TreeRow(
    herd: Herd, a: Animal, depth: Int, held: Boolean, twist: String,
    onRow: () -> Unit, onTag: () -> Unit, end: @Composable () -> Unit,
) {
    val steps = minOf(depth, 3)
    val gone = a.status != Status.HERE
    Column(Modifier.alpha(if (gone) 0.5f else 1f)) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onRow).drawBehind {
                for (i in 0 until steps) {
                    val x = (i * 22 + 11).dp.toPx()
                    drawLine(Line, Offset(x, 0f), Offset(x, size.height), 3.dp.toPx())
                }
            }.padding(start = (steps * 22).dp).heightIn(min = 68.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(twist, Modifier.width(30.dp), fontSize = 24.sp, textAlign = TextAlign.Center)
            EarTag(a.label, a.color, modifier = Modifier.testTag("tag-${a.color}-${a.tag}").clickable(onClick = onTag))
            val calves = herd.calvesOf(a.id).size
            val info = listOfNotNull(
                if (held) "don't sell" else null,
                if (gone) a.status.name.lowercase() else null,
                if (a.milk) "milk" else null,
                if (depth > 0 && a.sex.isNotBlank()) a.sex.lowercase() else null,
                if (calves > 0) "$calves ${if (calves == 1) "calf" else "calves"}" else null,
            ).joinToString(" · ")
            Text(info, Modifier.weight(1f).padding(horizontal = 8.dp), color = if (held) Danger else Soft, fontSize = 16.sp)
            end()
        }
        Rule()
    }
}

/** Ear tags in a grid, for picking by sight. */
@Composable
fun TagBoard(animals: List<Animal>, faded: Set<String> = emptySet(), chosen: Set<String> = emptySet(), onPick: (Animal) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        animals.chunked(4).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                line.forEach { a ->
                    Box(
                        Modifier.weight(1f).testTag("pick-${a.color}-${a.tag}")
                            .border(if (a.id in chosen) 4.dp else 0.dp, if (a.id in chosen) Ink else Paper, Square)
                            .alpha(if (a.id in faded) 0.25f else 1f).clickable { onPick(a) }.padding(4.dp),
                        contentAlignment = Alignment.Center,
                    ) { EarTag(a.label, a.color, modifier = Modifier.fillMaxWidth()) }
                }
                repeat(4 - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** The ten tag colors, named so they can't be mistaken. */
@Composable
fun ColorBoard(picked: String, onPick: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TAG_COLORS.chunked(5).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                line.forEach { color ->
                    Box(
                        Modifier.weight(1f).height(56.dp).background(tagPaint(color), Square)
                            .border(if (color == picked) 5.dp else 1.dp, Ink, Square).clickable { onPick(color) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(color, color = tagInk(color), fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** Seeding the herd: a color and a run of numbers, then switch off the ones that aren't there. */
@Composable
fun ImportScreen(herd: Herd, nav: Nav, write: Write) {
    var color by rememberSaveable { mutableStateOf("Yellow") }
    var type by rememberSaveable { mutableStateOf("Cow") }
    var from by rememberSaveable { mutableStateOf("") }
    var to by rememberSaveable { mutableStateOf("") }
    var checking by rememberSaveable { mutableStateOf(false) }
    var off by rememberSaveable { mutableStateOf(listOf<String>()) }
    var error by rememberSaveable { mutableStateOf("") }
    var done by remember { mutableStateOf(false) }
    val run = tagRange(from, to)
    val there = run.filter { tagTaken(herd.animals, it, color) }.toSet()
    val adding = run.filter { it !in there && it !in off }

    if (!checking) {
        fun show() {
            if (run.isEmpty()) error = "Type a first and last number, up to $MAX_IMPORT at once."
            else {
                off = emptyList()
                checking = true
            }
        }
        Page(
            "Add cows",
            nav.back,
            bottom = {
                if (error.isNotBlank()) Banner(error, WarnColor)
                BigButton(if (run.isEmpty()) "Show the numbers" else "Show ${run.size} numbers", primary = true) { show() }
            },
        ) {
            Heading("Tag color")
            ColorBoard(color) { color = it }
            Heading("Tag numbers")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { Field("From", from, { from = it.filter(Char::isDigit).take(6); error = "" }, digits = true) }
                Box(Modifier.weight(1f)) { Field("To", to, { to = it.filter(Char::isDigit).take(6); error = "" }, digits = true, onDone = ::show) }
            }
            Heading("They are")
            Choices(listOf("Cow", "Heifer", "Steer", "Bull"), type) { type = it }
            BigButton("Add just one animal") { nav.go("add") }
        }
    } else {
        Page(
            "Check the list",
            back = { checking = false },
            bottom = {
                BigButton("Add ${adding.size}", primary = true) {
                    if (!done && adding.isNotEmpty()) {
                        done = true
                        val animals = adding.map { Animal(tag = it, color = color, type = type) }
                        write { addAll(animals) }
                        nav.replace("match")
                    }
                }
            },
        ) {
            Body("$color ${run.first()} to ${run.last()}. Switch off any you don't have.")
            Column {
                run.forEach { number ->
                    val already = number in there
                    val on = !already && number !in off
                    Row(
                        Modifier.fillMaxWidth().testTag("row-$number")
                            .clickable(enabled = !already) { off = if (on) off + number else off - number }
                            .heightIn(min = 64.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        EarTag(number, color, modifier = Modifier.alpha(if (on) 1f else 0.35f))
                        Text(
                            if (already) "already in" else if (on) "" else "not in the herd",
                            Modifier.weight(1f).padding(start = 12.dp), color = Soft, fontSize = 18.sp,
                        )
                        Switch(on, null, enabled = !already)
                    }
                    Rule()
                }
            }
        }
    }
}

/** Tap a mother, then tap her calves. Each tap is saved at once; tap again to take it back. */
@Composable
fun MatchScreen(herd: Herd, nav: Nav, write: Write) {
    var momId by rememberSaveable { mutableStateOf<String?>(null) }
    var tapped by rememberSaveable { mutableStateOf(listOf<String>()) }
    val here = herd.animals.filter { it.status == Status.HERE }.sortedWith(byTag)
    val mom = momId?.let(herd::animal)
    val matched = here.count { herd.mother(it) != null }

    fun toggle(child: Animal, mother: Animal) {
        val changed = child.copy(motherId = if (child.motherId == mother.id) null else mother.id)
        // A calf moved off its mother takes its birth record with it, so her history stays true.
        val birth = herd.birthOf(child)
        write { fix(changed, null, birth) }
    }

    if (mom == null) {
        Page("Match calves", nav.back, bottom = { BigButton("Done for now", primary = true) { nav.home() } }) {
            Body("$matched of ${here.size} have a mother.")
            Heading("Tap a mother")
            TagBoard(here.filter { it.female }) {
                momId = it.id
                tapped = emptyList()
            }
        }
        return
    }
    val children = herd.calvesOf(mom.id)
    val line = herd.ancestors(mom).map { it.id }.toSet()
    // Her own mother and grandmothers can't also be her calves.
    val choices = here.filter { it.id != mom.id && it.id !in line }
    Page(
        "Match calves",
        back = { momId = null },
        bottom = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("Undo", Modifier.weight(1f)) {
                    val last = tapped.lastOrNull()?.let(herd::animal)
                    if (last != null) {
                        toggle(last, mom)
                        tapped = tapped.dropLast(1)
                    }
                }
                BigButton("Next mother", Modifier.weight(2f), primary = true) { momId = null }
            }
        },
    ) {
        Row(Modifier.fillMaxWidth().border(2.dp, Ink, Square).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            EarTag(mom.label, mom.color, big = true)
            Text("is the mother of…", Modifier.padding(start = 14.dp), fontSize = 20.sp)
        }
        Body(if (children.isEmpty()) "Tap tags below." else children.joinToString(", ") { herd.nameOf(it) })
        // Calves already matched to another cow are faded; fix those from the calf itself.
        val taken = choices.filter { it.motherId != null && it.motherId != mom.id && herd.mother(it) != null }.map { it.id }.toSet()
        TagBoard(choices, faded = taken, chosen = children.map { it.id }.toSet()) {
            if (it.id !in taken) {
                toggle(it, mom)
                tapped = if (it.motherId == mom.id) tapped - it.id else tapped + it.id
            }
        }
    }
}

/** This year's calf in a few taps: number, heifer or steer, save. The date is already today. */
@Composable
fun CalfScreen(herd: Herd, mother: Animal, nav: Nav, write: Write) {
    // Start on the color of the last calf born, which is usually this year's color.
    val usual = herd.animals.filter { it.motherId != null && it.born.isNotBlank() }.maxByOrNull { it.born }?.color ?: mother.color
    var color by rememberSaveable { mutableStateOf(usual) }
    var tag by rememberSaveable { mutableStateOf("") }
    var sex by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var dead by rememberSaveable { mutableStateOf(false) }
    var later by rememberSaveable { mutableStateOf(false) }
    var colors by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf("") }
    var askDuplicate by rememberSaveable { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }

    fun store() {
        if (done) return
        done = true
        val number = if (dead || later) "" else tag
        val calf = if (dead) null else Animal(tag = number, color = color, type = "Calf", sex = sex, born = date, motherId = mother.id)
        val event = Event(animalId = mother.id, kind = Kind.CALVED, date = date, calfTag = number, stillborn = dead)
        val grown = if (mother.type == "Cow") null else mother.copy(type = "Cow")
        write { record(event, listOfNotNull(calf, grown)) }
        nav.back()
    }

    fun trySave() {
        when {
            !dead && !later && tag.isBlank() -> error = "Type the calf's number."
            !dead && sex.isBlank() -> error = "Tap Heifer or Steer."
            !dead && !later && tagTaken(herd.animals, tag, color) -> askDuplicate = true
            else -> store()
        }
    }

    Page(
        "Calf for ${herd.nameOf(mother)}",
        nav.back,
        bottom = {
            if (error.isNotBlank()) Banner(error, WarnColor)
            if (!dead && !later) {
                Keypad(
                    onDigit = { if (tag.length < 6) tag += it; error = "" },
                    onErase = { tag = tag.dropLast(1) },
                    onSave = ::trySave,
                )
            } else BigButton("Save", primary = true) { trySave() }
        },
    ) {
        if (!dead) {
            if (!later) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EarTag(tag.ifBlank { "?" }, color, big = true)
                    BigButton("$color tag  ›", Modifier.padding(start = 16.dp).weight(1f)) { colors = !colors }
                }
                if (colors) ColorBoard(color) { color = it; colors = false }
            }
            Choices(listOf("Heifer", "Steer"), sex) { sex = it; error = "" }
        }
        DateField("Born", date) { date = it }
        if (!dead) Check("Tag it later", later) { later = it; error = "" }
        Check("Born dead", dead) { dead = it; error = "" }
    }
    if (askDuplicate) Confirm("A ${color.lowercase()} $tag is already in the herd. Save anyway?", "Save", { askDuplicate = false }) {
        askDuplicate = false
        store()
    }
}

/** Our own number pad: big, always in the same place, with Save on it. */
@Composable
private fun Keypad(onDigit: (String) -> Unit, onErase: () -> Unit, onSave: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("⌫", "0", "Save")).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                line.forEach { key ->
                    val save = key == "Save"
                    Surface(
                        onClick = { if (save) onSave() else if (key == "⌫") onErase() else onDigit(key) },
                        modifier = Modifier.weight(1f).height(56.dp).testTag("key-$key"),
                        color = if (save) Ink else Paper, contentColor = if (save) Paper else Ink,
                        shape = Square, border = androidx.compose.foundation.BorderStroke(2.dp, Ink),
                    ) {
                        Box(contentAlignment = Alignment.Center) { Text(key, fontSize = if (save) 21.sp else 26.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}

/** Everything that matters less than tags and dates. */
@Composable
fun MoreScreen(herd: Herd, nav: Nav) {
    Page("More", nav.back) {
        BigButton("Match calves to mothers") { nav.go("match") }
        BigButton("Things to do") { nav.go("today") }
        BigButton("Milk cows (${herd.animals.count { it.milk && it.status == Status.HERE }})") { nav.go("milk") }
        BigButton("Bull") { nav.go("bull") }
        BigButton("Money spent") { nav.go("expenses") }
    }
}

@Composable
fun MilkScreen(herd: Herd, nav: Nav) {
    val cows = herd.animals.filter { it.milk && it.status == Status.HERE }.sortedWith(byTag)
    Page("Milk cows", nav.back) {
        BigButton("Add a milk cow") { nav.go("add/milk") }
        if (cows.isEmpty()) Body("None yet. Open a cow, fix her details and turn on Milk cow.")
        Column {
            cows.forEach { a ->
                val events = herd.eventsFor(a.id)
                val state = listOfNotNull(
                    if (isDry(events)) "Dry" else null,
                    dryOffDate(a, events)?.let { "Dry off by " + nice(it) },
                    dueDate(events)?.let { "Due " + nice(it) },
                ).joinToString(" · ")
                AnimalRow(a, state) { nav.go("animal/${a.id}") }
            }
        }
    }
}

/** Grandmother down to this animal, on one cow's page. */
@Composable
fun FamilyLine(line: List<Animal>, current: String, nav: Nav) {
    val herd = LocalHerd.current
    Column(Modifier.fillMaxWidth().border(2.dp, Ink, Square).padding(horizontal = 6.dp)) {
        line.forEachIndexed { depth, a ->
            Box(Modifier.background(if (a.id == current) InfoColor else Paper)) {
                TreeRow(herd, a, depth, held = false, twist = "", onRow = { nav.go("animal/${a.id}") }, onTag = { nav.go("animal/${a.id}") }) {
                    if (a.born.isNotBlank()) Text(day(a.born), fontSize = 17.sp)
                }
            }
        }
    }
}
